package dev.mascwa.pulse.data.worldstate

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * What the World State owner console shows from the engine's `v1.manifest.json` (PLAN.md, Phase 1: "an
 * owner console skeleton that reads v1.manifest.json").
 *
 * ⚠️ **Read as a JSON tree, leniently, on purpose.** The payload types live in the engine until Phase 3
 * moves them into `:core:worldstate`, where the app and the desktop will share one definition. Until
 * then this reads only the fields the console shows. A field an older engine never wrote is null or
 * empty here, never a crash, and a field a newer engine adds is ignored.
 *
 * ⚠️ A job or probe named twice is shown once, the first time. The console keys its lists by name, and
 * a repeated key in a lazy list throws, which would turn one bad manifest into a crash.
 */
data class ConsoleManifest(
    val environment: String?,
    val generatedAt: Instant?,
    /** "OK" or "DEGRADED", as the engine wrote it. */
    val health: String?,
    val commit: String?,
    val runNumber: Long?,
    /** The payloads this run published beside the manifest, by file name. */
    val payloads: List<String>,
    val budget: Budget?,
    val probes: List<Probe>,
    val jobs: List<Job>,
    val state: State?,
    /** Phase 2's pipeline: the gate's day, model use, live stories and the review queue. Null from older engines. */
    val pipeline: Pipeline? = null,
) {
    data class Pipeline(
        val gateVerdicts: Long?,
        val gatePassed: Long?,
        /** Null below 50 verdicts, when the engine does not judge the rate. */
        val gateInBand: Boolean?,
        val band: List<Double>,
        val requestsToday: Long?,
        val ceiling: Long?,
        val storiesLive: Long?,
        val reviewOpen: Long?,
        val review: List<Review>,
    )

    /** One open task in the owner's review queue: a held draft, or a story waiting for corroboration. */
    data class Review(val kind: String?, val clusterId: String, val headline: String, val reason: String?, val createdAt: Instant?) {
        val key: String get() = "$kind:$clusterId"
    }

    data class Budget(val state: String?, val spentUsdToday: Double?, val alertUsdPerDay: Double?, val stopUsdPerDay: Double?)

    data class Probe(val name: String, val outcome: String?, val detail: String?)

    data class Job(
        val name: String,
        val status: String?,
        val startedAt: Instant?,
        val counts: Map<String, Long>,
        val note: String?,
        val failuresInARow: Int,
    ) {
        /** 12.8: three failed runs in a row is when the owner is alerted. */
        val alert: Boolean get() = failuresInARow >= ALERT_FAILURES
    }

    data class State(
        val releaseTag: String?,
        val restoredFrom: String?,
        val articles: Long?,
        val clusters: Long?,
        val savedBytes: Long?,
        val snapshot: String?,
    )

    /** How long ago the engine wrote this, or null when it did not say. Never negative. */
    fun age(now: Instant): Duration? = generatedAt?.let { Duration.between(it, now).takeIf { d -> !d.isNegative } ?: Duration.ZERO }

    companion object {
        const val ALERT_FAILURES = 3

        /** The manifest in [text], or null when [text] is not a JSON object at all. */
        fun parse(text: String): ConsoleManifest? {
            val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
            val engine = root.obj("engine")
            return ConsoleManifest(
                environment = root.str("environment"),
                generatedAt = root.instant("generated_at"),
                health = root.str("health"),
                commit = engine?.str("commit"),
                runNumber = engine?.long("run_number"),
                payloads = root.strings("payloads"),
                budget = root.obj("budget")?.let {
                    Budget(it.str("state"), it.double("spent_usd_today"), it.double("alert_usd_per_day"), it.double("stop_usd_per_day"))
                },
                probes = root.objects("probes").mapNotNull { p -> p.str("name")?.let { Probe(it, p.str("outcome"), p.str("detail")) } }
                    .distinctBy { it.name },
                jobs = root.objects("jobs").mapNotNull { j ->
                    val name = j.str("name") ?: return@mapNotNull null
                    Job(
                        name = name,
                        status = j.str("status"),
                        startedAt = j.instant("started_at"),
                        counts = j.obj("counts")?.entries
                            ?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.longOrNull?.let { k to it } }
                            ?.toMap().orEmpty(),
                        note = j.str("note"),
                        failuresInARow = j.int("failures_in_a_row") ?: 0,
                    )
                }.distinctBy { it.name },
                state = root.obj("state")?.let {
                    State(it.str("release_tag"), it.str("restored_from"), it.long("articles"), it.long("clusters"),
                        it.long("saved_bytes"), it.str("snapshot"))
                },
                pipeline = root.obj("pipeline")?.let { p ->
                    val gate = p.obj("gate")
                    val models = p.obj("models")
                    Pipeline(
                        gateVerdicts = gate?.long("verdicts_24h"), gatePassed = gate?.long("passed_24h"), gateInBand = gate?.bool("in_band"),
                        band = (gate?.get("band") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull }.orEmpty(),
                        requestsToday = models?.long("requests_today"), ceiling = models?.long("ceiling"),
                        storiesLive = p.long("stories_live"), reviewOpen = p.long("review_open"),
                        // Keyed by kind and cluster in the console's list: a task named twice is shown once.
                        review = p.objects("review").mapNotNull { r ->
                            val cluster = r.str("cluster_id") ?: return@mapNotNull null
                            Review(r.str("kind"), cluster, r.str("headline") ?: "(no headline)", r.str("reason"), r.instant("created_at"))
                        }.distinctBy { it.key },
                    )
                },
            )
        }

        /** "1.4 MB": what the console says of a size. */
        fun size(bytes: Long): String = when {
            bytes >= 1_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
            bytes >= 1_000 -> String.format(Locale.US, "%.0f kB", bytes / 1_000.0)
            else -> "$bytes B"
        }

        /** "3 min ago", "5 h ago", "2 d ago": the console's own short form. */
        fun ago(age: Duration): String = when {
            age.toMinutes() < 1 -> "just now"
            age.toHours() < 1 -> "${age.toMinutes()} min ago"
            age.toDays() < 2 -> "${age.toHours()} h ago"
            else -> "${age.toDays()} d ago"
        }

        /** "stored 180 · files 8": a job's counts, in the order the engine sorted them. */
        fun counts(counts: Map<String, Long>): String = counts.entries.joinToString(" · ") { "${it.key} ${it.value}" }

    }
}

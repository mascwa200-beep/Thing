package dev.mascwa.pulse.data.worldstate

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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
        /** The gate's pass rate by UTC day, oldest first (PIP-11). The last is today, which is not over. Empty from an older engine. */
        val days: List<GateDay> = emptyList(),
        /** For how many whole days in a row, up to yesterday, the rate stood outside the band. */
        val daysOutsideBand: Int = 0,
    ) {
        /** 12.8: the owner is alerted when the pass rate is outside the band for three days. */
        val gateAlert: Boolean get() = daysOutsideBand >= ALERT_DAYS

        /** Whether [rate] is outside the band, as far as the manifest gives one. */
        fun outside(rate: Double): Boolean = band.size == 2 && (rate < band[0] || rate > band[1])
    }

    /** One UTC day of the gate: the clusters it judged, each once, and how many of them it passed. */
    data class GateDay(val date: String, val clusters: Long, val passed: Long) {
        /** The day's pass rate, or null when the gate judged nothing that day. */
        val rate: Double? get() = if (clusters > 0) passed.toDouble() / clusters else null

        /** "17 Dec": the day as the chart names it. A date that cannot be read is shown as written. */
        val label: String get() = runCatching { LocalDate.parse(date).format(DAY_LABEL) }.getOrDefault(date)
    }

    /**
     * One open task in the owner's review queue: a held draft, or a story waiting for corroboration. With its
     * [sources] (PIP-34): the held cluster's reports, the strongest first, of which the cluster holds [sourcesTotal].
     */
    data class Review(
        val kind: String?, val clusterId: String, val headline: String, val reason: String?, val createdAt: Instant?,
        val sources: List<ReviewSource> = emptyList(), val sourcesTotal: Int = 0,
    ) {
        val key: String get() = "$kind:$clusterId"

        /** How many of the cluster's reports the manifest does not list. */
        val sourcesNotShown: Int get() = (sourcesTotal - sources.size).coerceAtLeast(0)
    }

    /** One report of a held cluster: its outlet, its tier, its headline and its link. */
    data class ReviewSource(val outlet: String, val tier: String?, val title: String, val url: String) {
        /** A Tier 1 outlet or an official source: what corroboration and verification ask for. */
        val strong: Boolean get() = tier == "PRIMARY" || tier == "TIER_1"

        val tierLabel: String
            get() = when (tier) {
                "PRIMARY" -> "OFFICIAL"
                "TIER_1" -> "TIER 1"
                "TIER_2" -> "TIER 2"
                "TIER_3" -> "TIER 3"
                else -> "?"
            }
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

        /** 12.8: the gate's pass rate outside the band for this many days is an alert. */
        const val ALERT_DAYS = 3

        private val DAY_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.US)

        /**
         * The top of the chart's scale: the band's upper end or the highest day, whichever is more, so that
         * neither is cut off. Never nothing, so a chart of empty days divides by no zero.
         */
        fun chartTop(days: List<GateDay>, band: List<Double>): Double =
            maxOf(band.getOrNull(1) ?: 0.0, days.mapNotNull { it.rate }.maxOrNull() ?: 0.0, 0.01)

        /** "6.4%": a rate as the console writes it. */
        fun percent(rate: Double): String = String.format(Locale.US, "%.1f%%", rate * 100)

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
                            Review(
                                r.str("kind"), cluster, r.str("headline") ?: "(no headline)", r.str("reason"), r.instant("created_at"),
                                // A report without a link cannot be opened, so it is not listed; one listed twice is shown once.
                                sources = r.objects("sources").mapNotNull { s ->
                                    val url = s.str("url") ?: return@mapNotNull null
                                    ReviewSource(s.str("outlet") ?: "?", s.str("tier"), s.str("title") ?: "(no headline)", url)
                                }.distinctBy { it.url },
                                sourcesTotal = r.int("sources_total") ?: 0,
                            )
                        }.distinctBy { it.key },
                        days = gate?.objects("days").orEmpty().mapNotNull { d ->
                            val date = d.str("date") ?: return@mapNotNull null
                            GateDay(date, d.long("clusters") ?: 0L, d.long("passed") ?: 0L)
                        }.distinctBy { it.date },
                        daysOutsideBand = gate?.int("days_outside_band") ?: 0,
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

package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** A list of strings at [path], skipping B.3's `"..."` placeholders. Absent is empty. */
fun EffectiveConfig.strings(vararg path: String): List<String> =
    (at(*path) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull }
        .map { it.trim() }.filter { it.isNotEmpty() && it != "..." }

/** A whole number at [path], or [default] when the configuration does not say. */
fun EffectiveConfig.intOr(default: Int, vararg path: String): Int =
    (at(*path) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.toInt() ?: default

/** An object of string lists at [path] (`pipeline.queries`, `pipeline.tiers`). */
fun EffectiveConfig.listsByKey(vararg path: String): Map<String, List<String>> =
    (at(*path) as? JsonObject).orEmpty().mapValues { (key, _) -> strings(*path, key) }

fun SourceRules.Companion.from(config: EffectiveConfig): SourceRules = SourceRules(
    tiers = config.listsByKey("pipeline", "tiers").filterKeys { it in TIERS },
    opinionSegments = config.strings("pipeline", "opinion_segments").map { it.lowercase() }.toSet(),
    wirePatterns = config.strings("pipeline", "wire_patterns"),
)

/** What a source's terms let the engine do with what it finds there (§9.2, 15.5), from `sources.<name>.license`. */
fun EffectiveConfig.licenseFor(source: String): String =
    (at("sources", source, "license") as? JsonPrimitive)?.contentOrNull?.takeIf { it in LICENSES } ?: "DISPLAY_LINK_ONLY"

private val LICENSES = setOf("DISPLAY_LINK_ONLY", "TEXT_PROCESSING_ALLOWED", "IMAGE_DISPLAY_ALLOWED")

/** Shared by both ingest jobs: the clock rounded to the minute, and the window a query may read back over. */
private fun window(context: JobContext, cursor: Instant?): Pair<Instant, Instant> {
    val now = context.now().truncatedTo(ChronoUnit.MINUTES)
    val config = context.config
    val first = Duration.ofHours(config.intOr(3, "pipeline", "first_window_hours").toLong())
    val back = Duration.ofHours(config.intOr(24, "pipeline", "max_backfill_hours").toLong())
    val start = maxOf(cursor ?: now.minus(first), now.minus(back))
    return start to now
}

/**
 * `ingest_news` for GDELT DOC 2.0 (§9.2, §12.4): every query set, read since its cursor.
 *
 * A request that GDELT caps at `gdelt_max_records` is counted as `capped`: the window was busier than one
 * request returns, and what lay beyond the cap is not fetched. That is the price of asking politely
 * (one request every five seconds, SRC-01), and the count says when it was paid.
 *
 * The job fails only when every request failed, which is what "the source returned errors" means for
 * 12.8's six-hour alert; some requests failing is counted, and the cursors of those queries stay put so
 * the next run reads the same window again.
 */
class GdeltIngest(
    private val http: Transport,
    private val sleep: (Long) -> Unit,
    private val userAgent: String,
) : Job {
    override fun run(context: JobContext): JobResult {
        val config = context.config
        if (!config.boolean("sources", "gdelt", "enabled", default = true)) {
            return JobResult(skipped = "GDELT is switched off in the configuration (sources.gdelt.enabled).")
        }
        val queries = GdeltQuery.build(
            config.listsByKey("pipeline", "queries"),
            (config.at("pipeline", "gdelt_filter") as? JsonPrimitive)?.contentOrNull.orEmpty(),
            config.intOr(7, "pipeline", "gdelt_phrases_per_request"),
        )
        if (queries.isEmpty()) return JobResult(skipped = "There are no query sets in pipeline.queries.")
        val gapMs = maxOf(5_000L, (config.double("pipeline", "gdelt_min_seconds_between_requests") * 1000).toLong()) + 500
        val client = GdeltClient(http, Pacer(context.clock, sleep, gapMs), sleep, userAgent, log = context.log)
        val writer = ArticleWriter(context.store, SourceRules.from(config), config.strings("pipeline", "tracking_params"),
            config::licenseFor, context.clock)
        val cursors = Cursors(context.store, context.clock)
        val maxRequests = config.intOr(40, "pipeline", "gdelt_max_requests_per_run")
        val maxRecords = config.intOr(75, "pipeline", "gdelt_max_records").coerceIn(1, 250)

        val counts = sortedMapOf<String, Long>()
        fun add(key: String, n: Long = 1) { counts[key] = (counts[key] ?: 0) + n }
        var lastError: String? = null
        // The queries read longest ago go first, so a run cut short by its budget or deadline never
        // starves the same ones every hour.
        val ordered = queries.sortedBy { cursors.get("gdelt", it.key) ?: Instant.EPOCH }
        for (q in ordered) {
            if ((counts["requests"] ?: 0) >= maxRequests || context.expired()) {
                add("deferred")
                continue
            }
            val (start, end) = window(context, cursors.get("gdelt", q.key))
            if (!end.isAfter(start)) continue
            add("requests")
            when (val fetch = client.artList(q.text, start, end, maxRecords, "GDELT ${q.key}")) {
                is Fetch.Ok -> {
                    add("seen", fetch.candidates.size.toLong())
                    if (fetch.capped) add("capped")
                    var stored = 0
                    context.store.transaction {
                        for (c in fetch.candidates) {
                            val outcome = writer.write(c)
                            if (outcome == ArticleWriter.Outcome.STORED) stored++
                            add(outcome.name.lowercase())
                        }
                        cursors.set("gdelt", q.key, end)
                    }
                    context.log("GDELT ${q.key}: ${fetch.candidates.size} articles" +
                        (if (fetch.capped) " (the cap)" else "") + ", $stored new, $start to $end")
                }
                is Fetch.Failed -> {
                    add("failed")
                    lastError = fetch.detail
                    context.log("GDELT ${q.key} failed: ${fetch.detail}")
                }
            }
        }
        val requests = counts["requests"] ?: 0
        if (requests > 0 && counts["failed"] == requests) {
            error("Every GDELT request failed. The last said: $lastError")
        }
        return JobResult(counts)
    }
}

/**
 * `ingest_news` for the Guardian Open Platform (§9.2, SRC-02). Off until its terms have been read for what
 * may be republished publicly (F-02), and skipped, saying so, without a key.
 */
class GuardianIngest(
    private val http: Transport,
    private val env: Map<String, String>,
    private val sleep: (Long) -> Unit,
    private val userAgent: String,
) : Job {
    override fun run(context: JobContext): JobResult {
        val config = context.config
        if (!config.boolean("sources", "guardian", "enabled", default = false)) {
            return JobResult(skipped = "The Guardian is switched off in the configuration (sources.guardian.enabled).")
        }
        val key = env["GUARDIAN_API_KEY"]?.takeIf { it.isNotBlank() }
            ?: return JobResult(skipped = "GUARDIAN_API_KEY is not set, so the Guardian was not read.")
        val client = GuardianClient(http, Pacer(context.clock, sleep, 1_000L), key, userAgent)
        val writer = ArticleWriter(context.store, SourceRules.from(config), config.strings("pipeline", "tracking_params"),
            config::licenseFor, context.clock)
        val cursors = Cursors(context.store, context.clock)
        val (start, end) = window(context, cursors.get("guardian", "search"))
        if (!end.isAfter(start)) return JobResult(skipped = "Nothing new since the last read.")
        val fetch = client.since(start, config.strings("pipeline", "guardian_sections"), config.intOr(3, "pipeline", "guardian_max_pages"))
        if (fetch is Fetch.Failed) error(fetch.detail)
        fetch as Fetch.Ok
        val counts = sortedMapOf("requests" to fetch.pages.toLong(), "seen" to fetch.candidates.size.toLong())
        if (fetch.capped) counts["capped"] = 1
        context.store.transaction {
            for (c in fetch.candidates) {
                val k = writer.write(c).name.lowercase()
                counts[k] = (counts[k] ?: 0) + 1
            }
            cursors.set("guardian", "search", end)
        }
        return JobResult(counts)
    }
}

/**
 * What the state file holds, in a few lines for the run's log: enough to see whether collection is sane
 * (the tiers, the languages, which outlets dominate) without opening the file. Headlines only (F-02).
 */
object IngestSummary {
    fun lines(store: Store, newest: Int = 8): List<String> {
        val total = store.long("SELECT COUNT(*) FROM source_article")
        if (total == 0L) return listOf("The state file holds no articles yet.")
        fun pairs(sql: String, vararg args: Any?) = store.query(sql, *args) { "${it.getString(1)} ${it.getLong(2)}" }.joinToString(", ")
        val outlets = store.long("SELECT COUNT(DISTINCT outlet_domain) FROM source_article")
        val opinion = store.long("SELECT COUNT(*) FROM source_article WHERE is_opinion = 1")
        val wire = store.long("SELECT COUNT(*) FROM source_article WHERE wire_attribution IS NOT NULL")
        return buildList {
            add("The state file holds ${count(total, "article")} from ${count(outlets, "outlet")}.")
            add("By tier: ${pairs("SELECT tier, COUNT(*) FROM source_article GROUP BY tier ORDER BY tier")}. " +
                "Opinion: $opinion. Wire-attributed (the wire's own site included): $wire.")
            add("Vectors: ${store.long("SELECT COUNT(*) FROM source_article WHERE embedding IS NOT NULL")} of $total.")
            add("Languages: ${pairs("SELECT COALESCE(language, '?'), COUNT(*) AS n FROM source_article GROUP BY 1 ORDER BY n DESC, 1 LIMIT 6")}.")
            add("Busiest outlets: ${pairs("SELECT outlet_domain, COUNT(*) AS n FROM source_article GROUP BY 1 ORDER BY n DESC, 1 LIMIT 10")}.")
            add("Newest:")
            addAll(store.query("SELECT outlet_domain, title FROM source_article ORDER BY published_at DESC, canonical_url LIMIT ?", newest) {
                "  ${it.getString(1)}: ${it.getString(2)}"
            })
        }
    }

    private fun count(n: Long, one: String) = "$n ${if (n == 1L) one else one + "s"}"
}

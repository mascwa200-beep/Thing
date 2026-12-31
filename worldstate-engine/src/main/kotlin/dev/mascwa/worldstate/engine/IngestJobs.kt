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
 * `ingest_news` for GDELT (§9.2, §12.4, DEV-07): GDELT's 15-minute GKG files since the cursor, oldest
 * first, keeping the articles whose headline matches a keyword group (`pipeline.queries`).
 *
 * Each file's articles and the cursor's move are written in one transaction, so a run cut short leaves
 * the cursor at the last file fully written, and a re-run adds nothing (ARC-05). A quarter hour GDELT
 * published no file for is passed. The newest file can be listed a moment before it is served, so its
 * absence is left for the next run, which passes it if a later file is listed by then. Any other
 * failure stops the run at that file, which the next run reads again. The job fails only when nothing it tried worked, which is what "the source returned
 * errors" means for 12.8's six-hour alert.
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
        val matcher = HeadlineMatcher(config.listsByKey("pipeline", "queries"))
        if (matcher.isEmpty) return JobResult(skipped = "There are no query sets in pipeline.queries.")
        val gapMs = maxOf(5_000L, (config.double("pipeline", "gdelt_min_seconds_between_requests") * 1000).toLong()) + 500
        val feed = GdeltFeed(http, Pacer(context.clock, sleep, gapMs), sleep, userAgent, log = context.log)
        val tracking = config.strings("pipeline", "tracking_params")
        val writer = ArticleWriter(context.store, SourceRules.from(config), tracking, config::licenseFor, context.clock)
        val cursors = Cursors(context.store, context.clock)
        val maxFiles = config.intOr(12, "pipeline", "gdelt_max_files_per_run").coerceAtLeast(1)

        val newest = when (val listed = feed.newest()) {
            is GdeltFeed.Newest.Ok -> listed.file
            is GdeltFeed.Newest.Failed -> error(listed.detail)
        }
        val slots = GdeltFeed.slots(
            cursors.get("gdelt", CURSOR), newest.slot,
            Duration.ofHours(config.intOr(3, "pipeline", "first_window_hours").toLong()),
            Duration.ofHours(config.intOr(24, "pipeline", "max_backfill_hours").toLong()),
        )

        val counts = sortedMapOf<String, Long>()
        fun add(key: String, n: Long = 1) {
            if (n > 0) counts[key] = (counts[key] ?: 0) + n
        }
        var tried = 0
        var worked = 0
        var lastError: String? = null
        for (slot in slots) {
            if (tried >= maxFiles || context.expired()) break
            tried++
            val label = "GDELT ${GdeltFeed.stamp(slot)}"
            val read = feed.read(slot, newest.takeIf { it.slot == slot })
            if (read is GdeltFeed.Read.Missing) {
                worked++
                if (slot == newest.slot) {
                    // Measured on a runner: the list named the 12:45 file at 12:44, and the file answered
                    // 404 at once. The cursor stays, so the next run reads it.
                    add("pending")
                    context.log("$label: listed but not served yet; the next run reads it.")
                    break
                }
                add("missing")
                context.store.transaction { cursors.set("gdelt", CURSOR, slot) }
                context.log("$label: no file; GDELT published none for this quarter hour.")
                continue
            }
            if (read !is GdeltFeed.Read.Ok) {
                val detail = (read as GdeltFeed.Read.Failed).detail
                lastError = detail
                add("failed")
                context.log("$label failed: $detail")
                break
            }
            worked++
            add("files")
            add("rows", read.rows.size.toLong())
            add("malformed", read.malformed.toLong())
            add("not_web", read.notWeb.toLong())
            add("untitled", read.untitled.toLong())
            var matched = 0
            var stored = 0
            context.store.transaction {
                for (row in read.rows) {
                    val domain = CanonicalUrl.of(row.url, tracking)?.let { CanonicalUrl.domain(it) }
                    val headline = domain?.let { ArticleWriter.headline(row.title, it) }
                    if (headline == null || !matcher.matches(headline)) continue
                    matched++
                    val outcome = writer.write(
                        Candidate(
                            url = row.url, title = row.title, lead = null, outletName = null, language = "en",
                            country = null, publishedAt = row.published ?: row.seen, byline = null,
                            sourceApi = "gdelt", tone = row.tone,
                        ),
                    )
                    if (outcome == ArticleWriter.Outcome.STORED) stored++
                    add(outcome.name.lowercase())
                }
                cursors.set("gdelt", CURSOR, slot)
            }
            add("matched", matched.toLong())
            val rows = read.rows.size
            context.log("$label: $rows ${if (rows == 1) "row" else "rows"} read, $matched matched, $stored new")
        }
        add("deferred", (slots.size - tried).toLong())
        if (tried > 0 && worked == 0) error("Every GDELT file failed. The last said: $lastError")
        return JobResult(counts)
    }

    companion object {
        /** The cursor's key: the last quarter hour whose file has been read. */
        const val CURSOR = "gkg"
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

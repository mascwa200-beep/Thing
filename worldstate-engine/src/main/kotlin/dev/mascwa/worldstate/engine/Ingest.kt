package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/** One article as a source describes it, before it is normalised and stored (PIP-03). */
data class Candidate(
    val url: String,
    val title: String,
    val lead: String?,
    val outletName: String?,
    val language: String?,
    val country: String?,
    val publishedAt: Instant?,
    val byline: String?,
    val sourceApi: String,
    val opinionHint: Boolean = false,
)

/**
 * Turns a [Candidate] into a `source_article` row (DAT-01, PIP-03), or recognises it as one already held.
 *
 * The row's ID is derived from the canonical URL, so the same article found twice — by two queries, by
 * two sources, or by a re-run — is one row (ARC-05).
 *
 * F-02: what is stored is a headline, a link and a short excerpt. A lead longer than [LEAD_CHARS] is cut
 * at a word boundary; nothing longer is ever written.
 */
class ArticleWriter(
    private val store: Store,
    private val rules: SourceRules,
    private val trackingParams: List<String>,
    private val licenseFor: (String) -> String,
    private val clock: Clock,
) {
    enum class Outcome { STORED, DUPLICATE, REJECTED }

    fun write(c: Candidate): Outcome {
        val canonical = CanonicalUrl.of(c.url, trackingParams) ?: return Outcome.REJECTED
        val title = clean(c.title)?.take(TITLE_CHARS) ?: return Outcome.REJECTED
        val lead = clean(c.lead)?.let { excerpt(it) }
        val domain = CanonicalUrl.domain(canonical)
        val id = idFor(canonical)
        if (store.long("SELECT COUNT(*) FROM source_article WHERE id = ?", id) > 0) {
            // A second source may know the lead the first did not (GDELT has none). Fill it in, but only
            // while the article is unclustered: a clustered article was compared by its old text.
            if (lead != null) {
                store.execute(
                    "UPDATE source_article SET lead = ?, simhash = ?, embedding = NULL WHERE id = ? AND lead IS NULL " +
                        "AND id NOT IN (SELECT source_article_id FROM cluster_member)",
                    lead, SimHash.of(ComparableText.of(title, lead, domain, c.outletName)), id,
                )
            }
            return Outcome.DUPLICATE
        }
        store.execute(
            """
            INSERT INTO source_article (id, canonical_url, url, outlet_domain, outlet_name, title, lead, language,
              country, published_at, fetched_at, source_api, license, tier, simhash, is_opinion, wire_attribution)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            id, canonical, c.url.trim(), domain, c.outletName, title, lead, c.language,
            c.country?.uppercase()?.takeIf { it.length == 2 }, c.publishedAt?.let { Utc.format(it) },
            Utc.format(Instant.now(clock)), c.sourceApi, licenseFor(c.sourceApi), rules.tier(domain),
            SimHash.of(ComparableText.of(title, lead, domain, c.outletName)),
            c.opinionHint || rules.isOpinion(canonical),
            rules.wireAttribution(domain, title, lead, c.byline),
        )
        return Outcome.STORED
    }

    companion object {
        const val TITLE_CHARS = 400
        const val LEAD_CHARS = 300

        fun idFor(canonical: String): String = UUID.nameUUIDFromBytes(canonical.toByteArray(Charsets.UTF_8)).toString()

        /** Markup and entities out, whitespace collapsed; null when nothing is left. */
        fun clean(text: String?): String? {
            if (text == null) return null
            val s = TAG.replace(text, " ")
                .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
                .replace(Regex("\\s+"), " ").trim()
            return s.ifEmpty { null }
        }

        /** At most [LEAD_CHARS] characters, cut at a word boundary with an ellipsis. */
        fun excerpt(text: String): String {
            if (text.length <= LEAD_CHARS) return text
            val cut = text.take(LEAD_CHARS - 1)
            val space = cut.lastIndexOf(' ')
            return (if (space > LEAD_CHARS / 2) cut.substring(0, space) else cut).trimEnd(',', ';', ':', ' ') + "…"
        }

        private val TAG = Regex("<[^>]*>")
    }
}

/** How far each query has been read (DEV-03: hourly runs that catch up). */
class Cursors(private val store: Store, private val clock: Clock) {
    fun get(source: String, key: String): Instant? =
        store.string("SELECT covered_until FROM ingest_cursor WHERE source = ? AND query_key = ?", source, key)?.let { Utc.parse(it) }

    fun set(source: String, key: String, until: Instant) {
        store.execute(
            "INSERT INTO ingest_cursor (source, query_key, covered_until, updated_at) VALUES (?, ?, ?, ?) " +
                "ON CONFLICT (source, query_key) DO UPDATE SET covered_until = excluded.covered_until, updated_at = excluded.updated_at",
            source, key, Utc.format(until), Utc.format(Instant.now(clock)),
        )
    }
}

/**
 * Waits between requests so a source is never asked more often than it allows. GDELT asks for one
 * request every five seconds at most (§9.2, SRC-01); the gap is measured from the end of one request
 * to the start of the next.
 */
class Pacer(private val clock: Clock, private val sleep: (Long) -> Unit, private val gapMs: Long) {
    private var last: Instant? = null
    fun pace() {
        last?.let { prev ->
            val wait = gapMs - Duration.between(prev, Instant.now(clock)).toMillis()
            if (wait > 0) sleep(wait)
        }
    }
    fun done() {
        last = Instant.now(clock)
    }
}

/** What one request to a source came back with. */
sealed class Fetch {
    data class Ok(val candidates: List<Candidate>, val capped: Boolean = false, val pages: Int = 1) : Fetch()
    data class Failed(val detail: String, val status: Int? = null) : Fetch()
}

/**
 * GDELT DOC 2.0 in ArtList mode (§9.2, SRC-01): JSON, newest first, between two times.
 *
 * GDELT answers a malformed or over-long query with a plain-text sentence and status 200, so a 200 is not
 * taken as success until the body parses as the expected object.
 */
class GdeltClient(
    private val http: Transport,
    private val pacer: Pacer,
    private val sleep: (Long) -> Unit,
    private val userAgent: String,
    private val endpoint: String = "https://api.gdeltproject.org/api/v2/doc/doc",
    private val log: (String) -> Unit = {},
) {
    fun artList(query: String, start: Instant, end: Instant, maxRecords: Int, label: String = "GDELT"): Fetch {
        val url = endpoint + "?query=" + enc(query) + "&mode=ArtList&format=json&sort=DateDesc" +
            "&maxrecords=$maxRecords&startdatetime=${STAMP.format(start)}&enddatetime=${STAMP.format(end)}"
        val tried = withBackoff(label) { http.send(HttpCall("GET", url, mapOf("User-Agent" to userAgent))) }
        val answer = tried.answer
            ?: return Fetch.Failed("GDELT did not answer after ${tried.tries} tries; the last: ${tried.error}")
        if (!answer.ok) return Fetch.Failed("GDELT answered ${answer.status}: ${excerpt(answer.text(), null, 160)}", answer.status)
        val text = answer.text().trim()
        if (text.isEmpty() || text == "{}") return Fetch.Ok(emptyList())
        val root = runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrNull()
            ?: return Fetch.Failed("GDELT answered with something that is not JSON: ${excerpt(text, null, 160)}", answer.status)
        val articles = (root["articles"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::candidate) }
        return Fetch.Ok(articles, capped = articles.size >= maxRecords)
    }

    private fun candidate(o: JsonObject): Candidate? {
        val url = o.str("url") ?: return null
        val title = o.str("title") ?: return null
        return Candidate(
            url = url,
            title = title,
            lead = null,
            outletName = null,
            language = Languages.iso639(o.str("language")),
            country = Countries.iso2(o.str("sourcecountry")),
            publishedAt = o.str("seendate")?.let { runCatching { SEEN.parse(it, Instant::from) }.getOrNull() },
            byline = null,
            sourceApi = "gdelt",
        )
    }

    private class Tried(val answer: HttpAnswer?, val tries: Int, val error: String?)

    /**
     * Up to three tries: a 429, a 5xx or a broken connection waits and tries again (§12.4: 3, backoff).
     * Every try is logged with its status, size and time, which is how a slow or refusing GDELT shows.
     */
    private fun withBackoff(label: String, send: () -> HttpAnswer): Tried {
        val waits = BACKOFF_MS.iterator()
        var tries = 0
        while (true) {
            pacer.pace()
            tries++
            val started = System.nanoTime()
            var error: String? = null
            val answer = try {
                send()
            } catch (e: Exception) {
                error = excerpt("${e::class.simpleName}: ${e.message ?: "no message"}", null, 160)
                null
            } finally {
                pacer.done()
            }
            val ms = (System.nanoTime() - started) / 1_000_000
            log("$label try $tries: ${answer?.let { "${it.status}, ${it.body.size} bytes" } ?: error} in $ms ms")
            val retry = answer == null || answer.status == 429 || answer.status >= 500
            if (!retry || !waits.hasNext()) return Tried(answer, tries, error)
            sleep(waits.next())
        }
    }

    companion object {
        val BACKOFF_MS = listOf(10_000L, 30_000L)
        private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC)
        private val SEEN: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
        private fun enc(s: String) = URLEncoder.encode(s, Charsets.UTF_8).replace("+", "%20")
    }
}

/**
 * The Guardian Open Platform's content search (§9.2, SRC-02): newest first, the configured sections,
 * headline, standfirst and byline. The body is never asked for: Phase 1 does not read article text, and
 * F-02 forbids storing it.
 *
 * ⚠️ The key travels in the query string, as the API requires. It is never put in a log line or an
 * error: every body quoted back goes through [excerpt] with the key redacted.
 */
class GuardianClient(
    private val http: Transport,
    private val pacer: Pacer,
    private val key: String,
    private val userAgent: String,
    private val endpoint: String = "https://content.guardianapis.com/search",
) {
    fun since(from: Instant, sections: List<String>, maxPages: Int, pageSize: Int = 50): Fetch {
        val out = ArrayList<Candidate>()
        var page = 1
        var pages = 1
        while (page <= minOf(pages, maxPages)) {
            val url = endpoint + "?api-key=" + enc(key) + "&order-by=newest&use-date=published" +
                "&from-date=" + enc(Utc.format(from)) + "&page-size=$pageSize&page=$page" +
                "&show-fields=headline,trailText,byline" +
                (if (sections.isEmpty()) "" else "&section=" + enc(sections.joinToString("|")))
            pacer.pace()
            val answer = try {
                http.send(HttpCall("GET", url, mapOf("User-Agent" to userAgent)))
            } catch (e: Exception) {
                return Fetch.Failed("The Guardian did not answer: ${e::class.simpleName}")
            } finally {
                pacer.done()
            }
            if (!answer.ok) return Fetch.Failed("The Guardian answered ${answer.status}: ${excerpt(answer.text(), key, 160)}", answer.status)
            val response = runCatching { (Json.parseToJsonElement(answer.text()) as JsonObject)["response"] as JsonObject }.getOrNull()
                ?: return Fetch.Failed("The Guardian answered with something that is not its JSON.", answer.status)
            if (response.str("status") != "ok") return Fetch.Failed("The Guardian said: ${excerpt(response.str("message") ?: "not ok", key, 160)}")
            pages = (response["pages"] as? JsonPrimitive)?.intOrNull ?: 1
            (response["results"] as? JsonArray).orEmpty().mapNotNullTo(out) { (it as? JsonObject)?.let(::candidate) }
            page++
        }
        return Fetch.Ok(out, capped = pages > maxPages, pages = page - 1)
    }

    private fun candidate(o: JsonObject): Candidate? {
        if (o.str("type") != "article") return null
        val fields = o["fields"] as? JsonObject
        val url = o.str("webUrl") ?: return null
        return Candidate(
            url = url,
            title = fields?.str("headline") ?: o.str("webTitle") ?: return null,
            lead = fields?.str("trailText"),
            outletName = "The Guardian",
            language = "en",
            country = null,
            publishedAt = o.str("webPublicationDate")?.let { runCatching { Instant.parse(it) }.getOrNull() },
            byline = fields?.str("byline"),
            sourceApi = "guardian",
            opinionHint = o.str("pillarId") == "pillar/opinion" || o.str("sectionId") == "commentisfree",
        )
    }

    private fun enc(s: String) = URLEncoder.encode(s, Charsets.UTF_8)
}

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }

/**
 * A GDELT query set split into requests short enough for GDELT to accept, each with a stable key for its
 * cursor. The key hashes the request's own text, so editing one system's phrases resets only the cursors
 * of the requests that changed.
 */
data class GdeltQuery(val system: String, val text: String) {
    val key: String = system + ":" + sha1(text).take(10)

    companion object {
        /** OR-joined phrases, at most [maxPhrases] to a request, with [filter] (e.g. `sourcelang:english`) after. */
        fun build(queries: Map<String, List<String>>, filter: String, maxPhrases: Int): List<GdeltQuery> =
            queries.toSortedMap().flatMap { (system, phrases) ->
                phrases.map { it.trim() }.filter { it.isNotEmpty() && it != "..." }.distinct()
                    .chunked(maxPhrases)
                    .map { chunk ->
                        val terms = chunk.map { if (it.contains(' ') || it.contains('-')) "\"$it\"" else it }
                        val core = if (terms.size == 1) terms.single() else terms.joinToString(" OR ", "(", ")")
                        GdeltQuery(system, listOf(core, filter.trim()).filter { it.isNotEmpty() }.joinToString(" "))
                    }
            }

        private fun sha1(s: String): String =
            MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}

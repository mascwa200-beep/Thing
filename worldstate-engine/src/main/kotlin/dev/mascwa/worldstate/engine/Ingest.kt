package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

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
    /** GDELT's tone score for the article (§9.2), where the source gives one. */
    val tone: Double? = null,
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
        // The outlet, not the host: an outlet's edition in another language is stored as the outlet ([SourceRules.outlet]).
        val domain = rules.outlet(CanonicalUrl.domain(canonical))
        val title = headline(c.title, domain)?.take(TITLE_CHARS) ?: return Outcome.REJECTED
        val lead = clean(c.lead)?.let { excerpt(it) }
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
              country, published_at, fetched_at, source_api, license, tier, simhash, is_opinion, wire_attribution, tone)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            id, canonical, c.url.trim(), domain, c.outletName, title, lead, c.language,
            c.country?.uppercase()?.takeIf { it.length == 2 }, c.publishedAt?.let { Utc.format(it) },
            Utc.format(Instant.now(clock)), c.sourceApi, licenseFor(c.sourceApi), rules.tier(domain),
            SimHash.of(ComparableText.of(title, lead, domain, c.outletName)),
            c.opinionHint || rules.isOpinion(canonical),
            rules.wireAttribution(domain, title, lead, c.byline),
            c.tone?.takeIf { it.isFinite() },
        )
        return Outcome.STORED
    }

    companion object {
        const val TITLE_CHARS = 400
        const val LEAD_CHARS = 300

        fun idFor(canonical: String): String = UUID.nameUUIDFromBytes(canonical.toByteArray(Charsets.UTF_8)).toString()

        /**
         * Markup out, entities decoded, whitespace collapsed; null when nothing is left.
         *
         * Entities are decoded in one pass, numeric ones included: GDELT writes `&#x2013;` and `&#xA3;`,
         * and `&amp;lt;` must become `&lt;`, not `<`. Every kind of space, the no-break space included,
         * collapses to one.
         */
        fun clean(text: String?): String? {
            if (text == null) return null
            val s = ENTITY.replace(TAG.replace(text, " ")) { m -> decode(m.groupValues[1]) ?: m.value }
                .replace(SPACE, " ").trim()
            return s.ifEmpty { null }
        }

        /**
         * A headline as stored: [clean]ed, then without the outlet's own name where the outlet appends it
         * ("… | Somerset County Gazette"), so syndicated copies differ by their text alone, for SimHash,
         * the vectors and the display. Null when nothing is left.
         */
        fun headline(raw: String?, domain: String): String? = clean(raw)?.let { withoutOutlet(it, domain) }

        /**
         * [title] cut at the first ` | `, ` - `, ` – `, ` — ` or ` : ` whose segment names the outlet at
         * [domain]. In letters and digits only, the segment is the domain's [mainLabel], or "the" and the
         * label, or (four characters or more) a part of the label. The last segment may also be a longer
         * name holding a label of six characters or more, in at most six words ("Brent & Kilburn Times" on
         * kilburntimes.co.uk): outlets put their names at the end, and earlier in a headline such a
         * segment can be the headline itself. The first segment is never cut, and a title that would be
         * left shorter than three characters is kept whole.
         */
        fun withoutOutlet(title: String, domain: String): String {
            val label = mainLabel(domain)
            if (label.isEmpty()) return title
            for (m in SEPARATOR.findAll(title)) {
                val rest = title.substring(m.range.last + 1)
                val next = SEPARATOR.find(rest)
                val raw = next?.let { rest.substring(0, it.range.first) } ?: rest
                val segment = alphanumeric(raw)
                val names = segment == label || segment == "the$label" || (segment.length >= 4 && segment in label) ||
                    (next == null && label.length >= 6 && label in segment && raw.trim().split(WORDS).size <= 6)
                if (names) {
                    val kept = title.substring(0, m.range.first).trim()
                    return if (kept.length >= 3) kept else title
                }
            }
            return title
        }

        /** The name in a domain: `somersetcountygazette` for somersetcountygazette.co.uk, `sky` for news.sky.com. */
        fun mainLabel(domain: String): String {
            val parts = domain.lowercase(Locale.ROOT).removePrefix("www.").split('.').filter { it.isNotEmpty() }
            val name = when {
                parts.size >= 3 && parts.last().length == 2 && parts[parts.size - 2] in SECOND_LEVEL -> parts[parts.size - 3]
                parts.size >= 2 -> parts[parts.size - 2]
                else -> parts.firstOrNull().orEmpty()
            }
            return alphanumeric(name)
        }

        private fun alphanumeric(s: String): String = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

        private fun decode(name: String): String? = when {
            name.startsWith("#x", ignoreCase = true) -> name.substring(2).toIntOrNull(16)?.let(::codePoint)
            name.startsWith("#") -> name.substring(1).toIntOrNull()?.let(::codePoint)
            else -> NAMED[name]
        }

        private fun codePoint(cp: Int): String? =
            if (cp in 1..0x10FFFF && cp !in 0xD800..0xDFFF) String(Character.toChars(cp)) else null

        private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")
        private val ENTITY = Regex("&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|amp|lt|gt|quot|apos|nbsp);")
        private val SPACE = Regex("[\\s\\p{Z}]+")
        private val WORDS = Regex("\\s+")
        private val SEPARATOR = Regex("\\s+[|\\-–—:]\\s+")
        private val SECOND_LEVEL = setOf("co", "com", "net", "org", "gov", "ac", "edu", "ne", "or", "go", "gob", "nic", "info", "biz", "ltd", "plc", "nom", "web", "mil")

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
 * GDELT's own files (DEV-07). Every quarter hour GDELT publishes one zipped GKG 2.1 file holding every
 * English article its crawler read in that quarter hour, with its address, headline, publish time and
 * tone. Discovery reads these rather than the DOC 2.0 search API, which refuses GitHub's runners.
 *
 * They are static files, four an hour, but they are still asked for politely: SRC-01's gap between
 * requests, and three tries with backoff. Every try is logged with its status, size and time.
 */
class GdeltFeed(
    private val http: Transport,
    private val pacer: Pacer,
    private val sleep: (Long) -> Unit,
    private val userAgent: String,
    private val base: String = BASE,
    private val log: (String) -> Unit = {},
    /**
     * Whether this reads GDELT's translated feed (U-28): the articles in other languages, each with GDELT's own
     * English reading of its themes and names. Its file list and its files have their own names.
     */
    private val translated: Boolean = false,
) {
    /** One quarter hour's GKG file as `lastupdate.txt` names it. */
    data class Listed(val slot: Instant, val size: Long?, val md5: String?)

    /**
     * One article as a GKG row describes it. [seen] is the quarter hour GDELT read it in.
     *
     * A row of the translated feed also has its [language], as GDELT codes it ("deu"), and what GDELT read in it
     * after translating it: [metadata], the themes as words with the names, and [names], the people,
     * organizations and places. Its [title] is still in its own language.
     */
    data class Row(
        val url: String, val title: String, val seen: Instant, val published: Instant?, val tone: Double?,
        val language: String? = null, val metadata: String = "", val names: List<String> = emptyList(),
    )

    sealed class Newest {
        data class Ok(val file: Listed) : Newest()
        data class Failed(val detail: String) : Newest()
    }

    sealed class Read {
        data class Ok(val rows: List<Row>, val malformed: Int, val notWeb: Int, val untitled: Int) : Read()
        /** GDELT published no file for the quarter hour. */
        object Missing : Read()
        data class Failed(val detail: String) : Read()
    }

    /** The newest file, from `lastupdate.txt`. A 200 that names no GKG file is a failure, not an empty answer. */
    fun newest(): Newest {
        val tried = withBackoff("GDELT file list") { http.send(get(base + if (translated) LAST_UPDATE_TRANSLATED else LAST_UPDATE)) }
        val answer = tried.answer
            ?: return Newest.Failed("GDELT's file list did not answer after ${tried.tries} tries; the last: ${tried.error}")
        if (!answer.ok) return Newest.Failed("GDELT's file list answered ${answer.status}: ${excerpt(answer.text(), null, 160)}")
        val file = lastUpdate(answer.text(), translated)
            ?: return Newest.Failed("GDELT's file list names no GKG file: ${excerpt(answer.text(), null, 160)}")
        return Newest.Ok(file)
    }

    /**
     * The rows of the file for [slot]. [listed], given for the newest file, is checked against the file's
     * size and MD5. Every file's zip entry is checked against its CRC as it is read.
     */
    fun read(slot: Instant, listed: Listed? = null): Read {
        val name = stamp(slot) + if (translated) TRANSLATED_SUFFIX else GKG_SUFFIX
        val tried = withBackoff("GDELT $name") { http.send(get(base + name)) }
        val answer = tried.answer
            ?: return Read.Failed("$name did not arrive after ${tried.tries} tries; the last: ${tried.error}")
        if (answer.status == 404) return Read.Missing
        if (!answer.ok) return Read.Failed("$name: GDELT answered ${answer.status}: ${excerpt(answer.text(), null, 160)}")
        val body = answer.body
        listed?.size?.let { size ->
            if (body.size.toLong() != size) return Read.Failed("$name is ${body.size} bytes, but the file list says $size.")
        }
        listed?.md5?.let { expected ->
            if (md5(body) != expected) return Read.Failed("$name does not match the MD5 in the file list.")
        }
        val text = try {
            unzip(body)
        } catch (e: Exception) {
            return Read.Failed("$name could not be read: ${e::class.simpleName}: ${e.message ?: "no message"}")
        }
        return parse(text, slot, name)
    }

    private fun parse(text: String, slot: Instant, name: String): Read {
        val rows = ArrayList<Row>()
        var malformed = 0
        var notWeb = 0
        var untitled = 0
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val f = line.split('\t')
            val seen = if (f.size == COLUMNS) parseStamp(f[DATE]) else null
            if (seen == null) {
                malformed++
                continue
            }
            if (f[COLLECTION] != "1") {
                notWeb++
                continue
            }
            val title = TITLE.find(f[EXTRAS])?.groupValues?.get(1)?.takeIf { it.isNotBlank() }
            if (title == null || f[URL].isBlank()) {
                untitled++
                continue
            }
            // A publish time after the quarter hour GDELT read the page in is a page's mistake: the
            // quarter hour stands instead.
            val published = PUBLISHED.find(f[EXTRAS])?.groupValues?.get(1)?.let(::parseStamp)?.takeIf { !it.isAfter(slot) }
            val tone = f[TONE].substringBefore(',').toDoubleOrNull()?.takeIf { it.isFinite() }
            if (translated) {
                // A row with no source language is not a translation, and has no place in this feed.
                val language = SOURCE_LANGUAGE.find(f[TRANSLATION_INFO])?.groupValues?.get(1)
                if (language == null) {
                    untitled++
                    continue
                }
                val (metadata, names) = metadata(f)
                rows += Row(f[URL].trim(), title, seen, published, tone, language, metadata, names)
            } else {
                rows += Row(f[URL].trim(), title, seen, published, tone)
            }
        }
        if (rows.isEmpty() && notWeb == 0 && untitled == 0) {
            return Read.Failed("$name holds no well-formed row ($malformed malformed).")
        }
        return Read.Ok(rows, malformed, notWeb, untitled)
    }

    private fun get(url: String) = HttpCall("GET", url, mapOf("User-Agent" to userAgent))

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
        const val BASE = "https://data.gdeltproject.org/gdeltv2/"
        const val LAST_UPDATE = "lastupdate.txt"
        const val GKG_SUFFIX = ".gkg.csv.zip"

        /** The translated feed's file list and files (U-28). */
        const val LAST_UPDATE_TRANSLATED = "lastupdate-translation.txt"
        const val TRANSLATED_SUFFIX = ".translation.gkg.csv.zip"

        /** How many of a row's names are kept. */
        const val NAMES_KEPT = 40
        val SLOT: Duration = Duration.ofMinutes(15)
        val BACKOFF_MS = listOf(10_000L, 30_000L)

        // GKG 2.1's tab-separated columns, from GDELT's GKG 2.1 codebook.
        private const val COLUMNS = 27
        private const val DATE = 1
        private const val COLLECTION = 2
        private const val URL = 4
        private const val TONE = 15
        private const val EXTRAS = 26
        private const val THEMES = 8
        private const val LOCATIONS = 10
        private const val PERSONS = 12
        private const val ORGANIZATIONS = 14
        private const val TRANSLATION_INFO = 25
        private val SOURCE_LANGUAGE = Regex("srclc:([a-z]{2,3})")
        private val TRANSLATED_FILE = Regex("/(\\d{14})\\.translation\\.gkg\\.csv\\.zip$")

        /**
         * What GDELT read in a translated article: its themes as words ("ECON_TAXATION" as "econ taxation"), and
         * the people, organizations and places it names, in English. The headline is not among them.
         */
        private fun metadata(f: List<String>): Pair<String, List<String>> {
            fun first(field: String) = field.split(';').mapNotNull { it.substringBefore(',').trim().takeIf { n -> n.isNotEmpty() } }
            val themes = first(f[THEMES]).distinct().joinToString(" ") { it.replace('_', ' ').lowercase(Locale.ROOT) }
            val places = f[LOCATIONS].split(';').mapNotNull { it.split('#').getOrNull(1)?.trim()?.takeIf { n -> n.isNotEmpty() } }
            val names = (first(f[PERSONS]) + first(f[ORGANIZATIONS]) + places).distinct().take(NAMES_KEPT)
            return listOf(themes, names.joinToString(" ")).filter { it.isNotEmpty() }.joinToString(" ") to names
        }
        private val TITLE = Regex("<PAGE_TITLE>(.*?)</PAGE_TITLE>")
        private val PUBLISHED = Regex("<PAGE_PRECISEPUBTIMESTAMP>(\\d{14})</PAGE_PRECISEPUBTIMESTAMP>")
        private val GKG_FILE = Regex("/(\\d{14})\\.gkg\\.csv\\.zip$")
        private val MD5_HEX = Regex("[0-9a-f]{32}")
        private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC)

        fun stamp(slot: Instant): String = STAMP.format(slot)

        fun parseStamp(s: String): Instant? = runCatching { STAMP.parse(s.trim(), Instant::from) }.getOrNull()

        /** The quarter hour [at] falls in. */
        fun slotOf(at: Instant): Instant = Instant.ofEpochSecond(Math.floorDiv(at.epochSecond, SLOT.seconds) * SLOT.seconds)

        /** The GKG line of `lastupdate.txt` ("size md5 url"), or null when it names none. */
        fun lastUpdate(text: String, translated: Boolean = false): Listed? = text.lineSequence().mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"))
            val file = if (translated) TRANSLATED_FILE else GKG_FILE
            val slot = if (parts.size == 3) file.find(parts[2])?.let { parseStamp(it.groupValues[1]) } else null
            slot?.let { Listed(it, parts[0].toLongOrNull(), parts[1].lowercase(Locale.ROOT).takeIf { m -> MD5_HEX.matches(m) }) }
        }.firstOrNull()

        /**
         * The quarter hours a run reads, oldest first: those after [cursor], or the last [firstWindow] on a
         * first run, but never more than [backfill] behind [newest].
         */
        fun slots(cursor: Instant?, newest: Instant, firstWindow: Duration, backfill: Duration): List<Instant> {
            val from = maxOf(cursor?.plus(SLOT) ?: newest.minus(firstWindow).plus(SLOT), newest.minus(backfill).plus(SLOT))
            var slot = slotOf(from).let { if (it.isBefore(from)) it.plus(SLOT) else it }
            val out = ArrayList<Instant>()
            while (!slot.isAfter(newest)) {
                out += slot
                slot = slot.plus(SLOT)
            }
            return out
        }

        /** The single entry of a GKG zip. Reading it to its end makes [ZipInputStream] check the entry's CRC. */
        fun unzip(bytes: ByteArray): String = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            zip.nextEntry ?: throw ZipException("the file holds no zip entry")
            zip.readAllBytes().toString(Charsets.UTF_8)
        }

        private fun md5(bytes: ByteArray): String =
            MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}

/**
 * The keyword groups of §9.2 (`pipeline.queries.<SYSTEM>`) as GDELT's files allow: matched against the
 * headline, because the files carry no article text (DEV-07). A phrase matches as whole words, ignoring
 * case, with an optional plural ("vaccine" finds "vaccines"), and a space or hyphen inside a phrase
 * matches either ("high-speed rail", "high speed rail"). A system with no phrases matches nothing.
 */
class HeadlineMatcher(queries: Map<String, List<String>>) {
    private val patterns: Map<String, Regex> = queries.toSortedMap().mapNotNull { (system, phrases) ->
        val alternatives = phrases.map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() && it != "..." }.distinct()
            .map { phrase -> phrase.split(WORD_GAP).filter { it.isNotEmpty() }.joinToString("[\\s-]+") { Regex.escape(it) } }
        if (alternatives.isEmpty()) null
        else system to Regex("(?<![\\p{L}\\p{N}])(?:" + alternatives.joinToString("|") + ")(?:s|es)?(?![\\p{L}\\p{N}])")
    }.toMap()

    val isEmpty: Boolean get() = patterns.isEmpty()

    fun systems(headline: String): List<String> {
        val h = headline.lowercase(Locale.ROOT)
        return patterns.filterValues { it.containsMatchIn(h) }.keys.toList()
    }

    fun matches(headline: String): Boolean {
        val h = headline.lowercase(Locale.ROOT)
        return patterns.values.any { it.containsMatchIn(h) }
    }

    private companion object {
        val WORD_GAP = Regex("[\\s-]+")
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

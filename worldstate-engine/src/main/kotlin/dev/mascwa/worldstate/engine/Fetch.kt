package dev.mascwa.worldstate.engine

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.security.MessageDigest

/**
 * One article's text, held in memory for the run that fetched it and never stored (F-02: full text is
 * read and dropped). What is kept is [hash], [words] and [outcome], in `source_fetch`.
 */
class SourceText(
    val articleId: String,
    val outlet: String,
    val tier: String,
    val publishedAt: String?,
    val title: String,
    val text: String?,
    val outcome: FetchOutcome,
) {
    val words: Int get() = text?.let { wordCount(it) } ?: 0
    val hash: String? get() = text?.let { sha256(it) }
}

enum class FetchOutcome { TEXT, ROBOTS_DISALLOW, HTTP_ERROR, NO_ANSWER, NOT_HTML, NO_TEXT }

/**
 * Fetch and ground (§9.6): the text a story is written from.
 *
 * - **robots.txt first**, per RFC 9309: the rules of the group naming this engine's product token, or
 *   else of `*`; the longest matching path wins and Allow wins a tie; a robots.txt that answers 4xx allows
 *   everything, and one that cannot be read (5xx or no answer) disallows everything. Read once per host per
 *   run.
 * - **The main text** is the first `article` element that holds an article, otherwise the block with the most
 *   paragraph text together with the blocks beside it that look like it ([Fetcher.mainText]); navigation,
 *   scripts, forms and asides are dropped. It is capped at `pipeline.max_words_per_article` (B.3: 6,000).
 * - **When no text is had** (refused, paywalled, not HTML), the story is written from titles and flagged
 *   `limited_source_text`, and figures are left out unless a title carries them (§9.6).
 */
class Fetcher(private val http: Transport, private val userAgent: String, private val maxWords: Int) {

    private val robots = HashMap<String, Robots>()

    fun fetch(articleId: String, url: String, outlet: String, tier: String, publishedAt: String?, title: String): SourceText {
        fun result(text: String?, outcome: FetchOutcome) = SourceText(articleId, outlet, tier, publishedAt, title, text, outcome)
        val uri = runCatching { URI(url) }.getOrNull() ?: return result(null, FetchOutcome.NO_ANSWER)
        val host = uri.host ?: return result(null, FetchOutcome.NO_ANSWER)
        val rules = robots.getOrPut("${uri.scheme}://$host") { readRobots("${uri.scheme}://$host") }
        if (!rules.allows(uri.rawPath.ifEmpty { "/" } + (uri.rawQuery?.let { "?$it" } ?: ""))) return result(null, FetchOutcome.ROBOTS_DISALLOW)
        val answer = try {
            http.send(HttpCall("GET", url, mapOf("User-Agent" to userAgent, "Accept" to "text/html,application/xhtml+xml")))
        } catch (e: Exception) {
            return result(null, FetchOutcome.NO_ANSWER)
        }
        if (!answer.ok) return result(null, FetchOutcome.HTTP_ERROR)
        val type = answer.header("Content-Type").orEmpty().lowercase()
        if (type.isNotEmpty() && "html" !in type) return result(null, FetchOutcome.NOT_HTML)
        val text = mainText(Jsoup.parse(answer.text(), url), maxWords)
        return if (text == null) result(null, FetchOutcome.NO_TEXT) else result(text, FetchOutcome.TEXT)
    }

    private fun readRobots(origin: String): Robots {
        val answer = try {
            http.send(HttpCall("GET", "$origin/robots.txt", mapOf("User-Agent" to userAgent)))
        } catch (e: Exception) {
            return Robots.DISALLOW_ALL
        }
        return when (answer.status) {
            in 200..299 -> Robots.parse(answer.text(), PRODUCT_TOKEN)
            in 400..499 -> Robots.ALLOW_ALL
            else -> Robots.DISALLOW_ALL
        }
    }

    companion object {
        /** The product token robots.txt groups may name (RFC 9309 §2.2.1). */
        const val PRODUCT_TOKEN = "world-state-engine"

        /** A page whose main text is shorter than this is a stub, a paywall or a list, not an article. */
        const val MIN_WORDS = 80

        private val DROP = listOf("script", "style", "noscript", "nav", "header", "footer", "aside", "form", "figure", "iframe", "svg", "button")

        /** How far above the best block the blocks that look like it may hang: on the pages measured, three levels at most. */
        private const val NEAR = 3

        /**
         * The article's text, or null when the page holds none.
         *
         * Until 2026-12-17 this was the first `article` element, or else the one block whose own paragraphs held the
         * most text. On real pages that lost articles: a page whose first `article` is an empty card (jpost.com gave
         * 101 words of 428), a page whose `article` elements are all cards beside the body (orissapost.com gave
         * nothing of 828), and a page with no `article` whose body is split across blocks (smh.com.au gave 132 words
         * of 860; gulfnews.com nothing of 244; newindianexpress.com 401 of 1,411). A draft on the conviction of the
         * Philippine vice-president was refused for "15", the votes to convict: the tally stood in the part of
         * smh.com.au's page that was not read.
         *
         * So: the first `article` element whose paragraphs make an article ([MIN_WORDS]), in the page's order,
         * because where a page holds several articles the first is the one that was asked for. Otherwise the best
         * block together with the blocks of the same tag and class that hang within [NEAR] levels of it: a body in
         * pieces is pieces that look alike and stand together, and cards elsewhere on the page do not. A block
         * with no class is known by nothing and stands alone.
         */
        fun mainText(doc: Document, maxWords: Int): String? {
            doc.select(DROP.joinToString(",")).remove()
            val text = firstArticle(doc) ?: blocks(doc)
                // An article element that has no paragraphs at all is read as it stands, as it always was.
                ?: doc.selectFirst("article")?.takeIf { paragraphs(listOf(it)).isEmpty() }?.text()?.trim()?.takeIf { wordCount(it) >= MIN_WORDS }
                ?: return null
            return capWords(text, maxWords)
        }

        private fun paragraphs(roots: List<Element>): List<String> =
            roots.flatMap { it.select("p") }.distinct().map { it.text().trim() }.filter { it.isNotEmpty() }

        private fun article(parts: List<String>): String? = parts.joinToString("\n\n").takeIf { wordCount(it) >= MIN_WORDS }

        private fun firstArticle(doc: Document): String? = doc.select("article").firstNotNullOfOrNull { article(paragraphs(listOf(it))) }

        private fun blocks(doc: Document): String? {
            val all = doc.select("p").mapNotNull { it.parent() }.distinct()
            // The element whose direct paragraphs hold the most text: the usual shape of an article body.
            val best = all.maxByOrNull { block -> block.children().filter { it.tagName() == "p" }.sumOf { it.text().length } } ?: return null
            val around = generateSequence(best) { it.parent() }.elementAtOrNull(NEAR) ?: generateSequence(best) { it.parent() }.last()
            val alike = if (best.className().isBlank()) listOf(best) else all.filter { block ->
                block.tagName() == best.tagName() && block.className() == best.className() && generateSequence(block) { it.parent() }.any { it === around }
            }
            return article(paragraphs(alike))
        }

        fun capWords(text: String, maxWords: Int): String {
            var count = 0
            val out = StringBuilder()
            for (paragraph in text.split("\n\n")) {
                val words = paragraph.split(Regex("\\s+")).filter { it.isNotEmpty() }
                val size = wordCount(paragraph)
                if (count + size > maxWords) {
                    // A paragraph written without spaces is cut by its characters, two to a word ([wordCount]).
                    val room = maxWords - count
                    out.append(if (size > words.size) paragraph.take(room * 2) else words.take(room).joinToString(" "))
                    return out.toString().trim()
                }
                out.append(paragraph).append("\n\n")
                count += size
            }
            return out.toString().trim()
        }

        /**
         * At most [max] articles to fetch for a story (§9.6): highest tier first, one per outlet, wire copies
         * (`wire_attribution` set) after originals, newest first among equals. With [actOnly], only articles that
         * are not recorded as reports of a lead-up: after a "not yet", the story reads the act's reports
         * (`StoryJob.actOnly`). With [translations], reports whose headline is a translation are among them, each
         * with its language, the outlet's own headline and what GDELT read in the article (DEV-36): only a writer
         * whose prompt tells it of other languages is given those (`StoryJob.readsLanguages`).
         */
        fun choose(store: Store, clusterId: String, max: Int, actOnly: Boolean = false, translations: Boolean = false): List<Candidate> {
            val rows = store.query(
                """
                SELECT a.id, a.url, a.outlet_domain, a.tier, a.published_at, a.title, a.wire_attribution, a.is_opinion,
                       ${Translate.TRANSLATED_FROM}, ${Translate.ORIGINAL_TITLE}, ${Translate.GDELT_NAMES}, m.is_independent
                FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id
                WHERE m.cluster_id = ? AND (? = 0 OR ${StoryJob.NOT_A_LEAD_UP}) AND (? = 1 OR ${Translate.NOT_A_TRANSLATION})
                """,
                clusterId, actOnly, translations,
            ) { r ->
                Candidate(r.getString(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getString(6),
                    wire = r.getString(7) != null, opinion = r.getInt(8) == 1,
                    language = r.getString(9), originalTitle = r.getString(10), gdeltNames = Translate.names(r.getString(11)),
                    independent = r.getInt(12) != 0)
            }
            return ranked(rows, max)
        }

        /**
         * The same choice among the given articles, whichever clusters hold them: a re-written story reads the
         * reports of the act, which may lie in several clusters attached to it ([StoryRewrite]).
         *
         * With [everyArticle] nothing is left out for its outlet: two articles of one outlet are both returned, in
         * the same order. It is for reading again the articles a story was written from, where the choice was
         * made when it was written and may have been made by an earlier rule.
         */
        fun chooseAmong(store: Store, articleIds: List<String>, max: Int, everyArticle: Boolean = false): List<Candidate> {
            if (articleIds.isEmpty()) return emptyList()
            val rows = store.query(
                """
                SELECT a.id, a.url, a.outlet_domain, a.tier, a.published_at, a.title, a.wire_attribution, a.is_opinion,
                       COALESCE((SELECT MIN(m.is_independent) FROM cluster_member m WHERE m.source_article_id = a.id), 1)
                FROM source_article a WHERE a.id IN (${articleIds.joinToString(",") { "?" }}) AND ${Translate.NOT_A_TRANSLATION}
                """,
                *articleIds.toTypedArray(),
            ) { r ->
                Candidate(r.getString(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getString(6),
                    wire = r.getString(7) != null, opinion = r.getInt(8) == 1, independent = r.getInt(9) != 0)
            }
            return ranked(rows, max, oneAnOutlet = !everyArticle)
        }

        /**
         * One article an outlet, as corroboration counts outlets ([Clusterer.outletOf]): the BBC's two addresses
         * are one. Within a tier, among originals as among wire copies (DEV-54):
         * - a report the clusterer counts as independent comes before one it counts as a copy of another. A
         *   publisher's thirty local papers carry one report under one headline, and the six newest of them are
         *   six copies;
         * - and the first address of every site is offered before a second address of any. A radio network's
         *   station sites are a hundred outlets of one site: on 2026-12-27 production wrote a story from the three
         *   newest of them, 243 words three times, while the one report of another outlet went unread.
         * A higher tier still comes first, so two institutions under one site are not parted by a lesser outlet.
         */
        private fun ranked(rows: List<Candidate>, max: Int, oneAnOutlet: Boolean = true): List<Candidate> {
            fun tier(c: Candidate) = TIER_ORDER.indexOf(c.tier).let { i -> if (i < 0) TIER_ORDER.size else i }
            val byRank = rows.filter { !it.opinion }
                .sortedWith(compareBy<Candidate>({ tier(it) }, { it.wire }).thenByDescending { it.publishedAt.orEmpty() }.thenBy { it.id })
                .let { sorted -> if (oneAnOutlet) sorted.distinctBy { Clusterer.outletOf(it.outlet) } else sorted }
            val seen = HashMap<List<Any>, Int>()
            val turn = byRank.map { c -> listOf<Any>(tier(c), c.wire, c.independent, site(c.outlet)).let { k -> (seen[k] ?: 0).also { seen[k] = it + 1 } } }
            // A stable sort: within a tier, a wire rank, a standing and a turn the order stays newest first.
            return byRank.indices.sortedWith(compareBy<Int>({ tier(byRank[it]) }, { byRank[it].wire }, { !byRank[it].independent }, { turn[it] })).map { byRank[it] }.take(max)
        }

        private val SECOND_LEVEL = setOf("co", "com", "org", "net", "gov", "ac", "edu")

        /**
         * The site an address belongs to, for the order pages are offered in and nothing else: its last two
         * labels, or three where the last is a country's and the one before it names a kind ("co.uk", "com.au").
         * A wrong guess only changes that order.
         */
        internal fun site(host: String): String {
            val labels = host.lowercase(java.util.Locale.ROOT).split('.').filter { it.isNotEmpty() }
            val n = if (labels.size > 2 && labels.last().length == 2 && labels[labels.size - 2] in SECOND_LEVEL) 3 else 2
            return labels.takeLast(n).joinToString(".")
        }

        /** How many candidates are offered beyond the pages kept, so that a copy can give its place to the next. */
        const val SPARES = 3

        /** How far apart two texts' SimHashes may be and still be one text ([copies]). */
        const val COPY_DISTANCE = 3

        /**
         * Whether [b] says what [a] says: the same text, or one as near to it as one wire story on two sites
         * (DEV-54). Measured on real pages on 2026-12-27: two stations' pages of one agency report, 623 and 626
         * words, were 0 of 64 apart, and so were two papers' copies of one agency review at 1,534 and 1,531 words;
         * different outlets' own reports of one event were 8 to 18 apart. Of production's 183 stories with their
         * pages on record, 21 were written from two pages of the very same text.
         */
        fun copies(a: String, b: String): Boolean {
            if (a == b) return true
            val x = SimHash.of(a) ?: return false
            val y = SimHash.of(b) ?: return false
            return SimHash.distance(x, y) <= COPY_DISTANCE
        }

        val TIER_ORDER = listOf("PRIMARY", "TIER_1", "TIER_2", "TIER_3")

        /** Keeps what F-02 allows of a fetch: its outcome, word count and hash. The text stays in memory. */
        fun record(store: Store, got: SourceText, at: java.time.Instant) {
            store.execute(
                "INSERT OR REPLACE INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES (?, ?, ?, ?, ?)",
                got.articleId, at, got.outcome.name, got.words, got.hash,
            )
        }
    }

    class Candidate(
        val id: String, val url: String, val outlet: String, val tier: String, val publishedAt: String?, val title: String, val wire: Boolean, val opinion: Boolean,
        /** Where the headline is a translation (U-28): the language it was made from, the outlet's own headline, and what GDELT read in the article. */
        val language: String? = null, val originalTitle: String? = null, val gdeltNames: List<String> = emptyList(),
        /** Whether the clusterer counts it as an independent report, and not as a copy of another in its cluster. */
        val independent: Boolean = true,
    )
}

/** A parsed robots.txt, reduced to the rules that apply to this engine (RFC 9309). */
class Robots private constructor(private val rules: List<Pair<Boolean, String>>, private val everything: Boolean?) {

    fun allows(path: String): Boolean {
        everything?.let { return it }
        var best: Pair<Boolean, String>? = null
        for (rule in rules) {
            if (!matches(rule.second, path)) continue
            val b = best
            if (b == null || rule.second.length > b.second.length || (rule.second.length == b.second.length && rule.first && !b.first)) best = rule
        }
        return best?.first ?: true
    }

    companion object {
        val ALLOW_ALL = Robots(emptyList(), true)
        val DISALLOW_ALL = Robots(emptyList(), false)

        /**
         * The rules of every group naming [token] (case-insensitive), or else of every `*` group. A group is
         * one or more `user-agent` lines followed by its rules; an empty Disallow allows everything.
         */
        fun parse(text: String, token: String): Robots {
            class Group(val agents: MutableList<String> = ArrayList(), val rules: MutableList<Pair<Boolean, String>> = ArrayList())
            val groups = ArrayList<Group>()
            var current: Group? = null
            var lastWasAgent = false
            for (raw in text.lines()) {
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) continue
                val colon = line.indexOf(':')
                if (colon < 0) continue
                val field = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                when (field) {
                    "user-agent" -> {
                        if (!lastWasAgent) current = Group().also { groups += it }
                        current!!.agents += value.lowercase()
                        lastWasAgent = true
                    }
                    "allow", "disallow" -> {
                        lastWasAgent = false
                        val g = current ?: continue
                        if (value.isEmpty()) continue
                        g.rules += (field == "allow") to value
                    }
                    else -> lastWasAgent = false
                }
            }
            val mine = groups.filter { g -> g.agents.any { it == token.lowercase() } }
            val chosen = mine.ifEmpty { groups.filter { g -> "*" in g.agents } }
            return Robots(chosen.flatMap { it.rules }, null)
        }

        /** RFC 9309 §2.2.3: `*` matches any run of characters, and a final `$` anchors the end. */
        fun matches(pattern: String, path: String): Boolean {
            val anchored = pattern.endsWith("$")
            val body = if (anchored) pattern.dropLast(1) else pattern
            val regex = body.split("*").joinToString(".*") { Regex.escape(it) }
            return Regex("^$regex" + if (anchored) "$" else ".*").matches(path)
        }
    }
}

/** Scripts written without spaces between words: Chinese, Japanese, Thai, Lao, Khmer and Burmese. */
private val UNSPACED = setOf(
    Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
    Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER, Character.UnicodeScript.MYANMAR,
)

/**
 * The words of [text]: what stands between white space. A language written without spaces would count as a few
 * very long words, and a page in it as no article at all, so there every two characters count as a word (DEV-36).
 * A text that holds no such character counts as it always did.
 */
fun wordCount(text: String): Int = text.split(Regex("\\s+")).sumOf { word ->
    if (word.isEmpty()) 0 else maxOf(1, word.count { Character.UnicodeScript.of(it.code) in UNSPACED } / 2)
}

fun sha256(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

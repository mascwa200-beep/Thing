package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import java.io.File
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Locale

/**
 * §21.2's two story sets that need no labels (DEV-39), measured on the stories of `golden/story-v1.json` as they
 * stand in a state file. They are run by hand on a copy of production's state, since only production holds those
 * stories; they live with the tests so that every build compiles them against the engine's own checks.
 *
 * Every draft meets the same checks before it is published, with what its writer was shown. What these add is a
 * reading of the stories that stand, by the limits and rules of today.
 *
 *     java -cp <the engine's main and test classes and its libraries> dev.mascwa.worldstate.engine.StorySetVoice <state.db>
 *     java -cp <the same> dev.mascwa.worldstate.engine.StorySetGrounding <state.db> <pages dir>
 *
 * The pages are fetched once, as a reader would, with `tools/worldstate/story_spot_check.py list <state.db> --set
 * <story-v1.json>`, and kept out of the repository (F-02). That tool makes the same check of the numbers by a reading
 * of its own, apart from the engine's.
 */
private fun storyRow(store: Store, id: String, columns: String): List<String?>? =
    store.query("SELECT $columns FROM story WHERE id = ?", id) { r -> (1..r.metaData.columnCount).map { r.getString(it) } }.singleOrNull()

/** Voice: "Length and forbidden-word passes after retries", target 100%. */
object StorySetVoice {
    @JvmStatic
    fun main(args: Array<String>) {
        val config = ConfigLoader.load("production")
        fun int(name: String) = config.at("limits", name)!!.jsonPrimitive.content.toDouble().toInt()
        fun range(name: String) = (config.at("limits", name) as JsonArray).let { it[0].jsonPrimitive.content.toDouble().toInt()..it[1].jsonPrimitive.content.toDouble().toInt() }
        val set = StorySet.bundled(StorySet.STORY_V1)!!
        var seen = 0; var lengthsOk = 0; var voiceOk = 0; var both = 0
        Store.open(Path.of(args[0])).use { store ->
            for (case in set.cases) {
                val row = storyRow(store, case.storyId, "headline, deck, summary, cover_line, broadcast_script, crawl, world_line, primary_role, prompt, model, version") ?: continue
                seen++
                val headline = row[0]!!; val deck = row[1]!!; val summary = row[2]!!; val cover = row[3]; val script = row[4]!!; val crawl = row[5]!!
                val role = PlotRole.valueOf(row[7]!!)
                val lengths = ArrayList<String>()
                if (headline.length > int("headline_chars")) lengths += "headline ${headline.length} characters (limit ${int("headline_chars")})"
                if (Voice.wordCount(deck) > int("deck_words")) lengths += "deck ${Voice.wordCount(deck)} words (limit ${int("deck_words")})"
                if (Voice.wordCount(summary) !in range("summary_words")) lengths += "summary ${Voice.wordCount(summary)} words (${range("summary_words")})"
                if (cover != null && Voice.wordCount(cover) > int("cover_line_words")) lengths += "cover line ${Voice.wordCount(cover)} words (limit ${int("cover_line_words")})"
                if (Voice.sentences(script).size !in range("script_sentences")) lengths += "script ${Voice.sentences(script).size} sentences (${range("script_sentences")})"
                if (Voice.wordCount(script) > int("script_words")) lengths += "script ${Voice.wordCount(script)} words (limit ${int("script_words")})"
                if (crawl.length > int("crawl_chars")) lengths += "crawl ${crawl.length} characters (limit ${int("crawl_chars")})"
                if (!crawl.uppercase(Locale.ROOT).startsWith(role.label)) lengths += "crawl does not begin with ${role.label}"
                val voice = listOf("headline" to headline, "deck" to deck, "summary" to summary, "cover_line" to cover, "broadcast_script" to script, "crawl" to crawl, "world_line" to row[6])
                    .flatMap { (name, value) -> Voice.words(name, value) }
                if (lengths.isEmpty()) lengthsOk++
                if (voice.isEmpty()) voiceOk++
                if (lengths.isEmpty() && voice.isEmpty()) both++ else {
                    println("${case.id} [${row[8]} ${row[9]!!.substringAfter('/').take(18)} v${row[10]}] ${headline.take(60)}")
                    lengths.forEach { println("      length: $it") }
                    voice.forEach { println("      voice: ${it.take(230)}") }
                }
            }
        }
        println("voice set ${set.name}: $seen of ${set.cases.size} stories stand in this state | lengths pass: $lengthsOk | voice passes: $voiceOk | both: $both")
    }
}

/**
 * Grounding: "Ungrounded numbers or entities after retries", target 0. Every number in every field and every name in
 * the summary, by [Voice.ungroundedNumbers] and [Voice.ungroundedEntities], against the pages the writer read as they
 * stand today. A miss is then looked for in the whole visible page, which tells a change in what the engine takes for
 * the article from a number or a name that no page holds.
 */
object StorySetGrounding {
    @JvmStatic
    fun main(args: Array<String>) {
        val pages = File(args[1])
        val maxWords = ConfigLoader.load("production").double("pipeline", "max_words_per_article").toInt()
        val extractor = EntityExtractor.bundled()
        val set = StorySet.bundled(StorySet.STORY_V1)!!
        // The page's file name is the spot-check tool's: the first sixteen hex digits of the article id's SHA-1.
        fun nameOf(id: String) = MessageDigest.getInstance("SHA-1").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
        var stories = 0; var cleanArticle = 0; var cleanWhole = 0; var unreadable = 0; var missing = 0
        var numbers = 0; var pagesRead = 0; var pagesUnread = 0
        Store.open(Path.of(args[0])).use { store ->
            for (case in set.cases) {
                val row = storyRow(store, case.storyId, "headline, deck, summary, cover_line, broadcast_script, crawl, world_line, key_figures, prompt, model, version") ?: continue
                stories++
                val figures = (Json.parseToJsonElement(row[7]!!) as JsonArray)
                    .mapNotNull { f -> (f as? JsonObject)?.let { o -> listOfNotNull(o["figure"], o["label"]).joinToString(" ") { it.jsonPrimitive.content } } }
                val fields = (0..6).mapNotNull { row[it] } + figures
                // One row a page: a page fetched again for a re-write is still one page, and the fetch that gave text counts.
                val sources = store.query(
                    """SELECT sa.id, sa.title, sa.outlet_domain, sa.url,
                              (SELECT sf.outcome FROM source_fetch sf WHERE sf.article_id = sa.id ORDER BY sf.outcome = 'TEXT' DESC LIMIT 1),
                              (SELECT sf.words FROM source_fetch sf WHERE sf.article_id = sa.id AND sf.outcome = 'TEXT' ORDER BY sf.fetched_at DESC LIMIT 1)
                       FROM story_source ss JOIN source_article sa ON sa.id = ss.source_article_id
                       WHERE ss.story_id = ? AND EXISTS (SELECT 1 FROM source_fetch sf WHERE sf.article_id = sa.id)""",
                    case.storyId,
                ) { r -> (1..6).map { r.getString(it) } }
                val titles = sources.map { it[1]!! }
                val outlets = sources.map { it[2]!! }
                val article = ArrayList<String>(); val whole = ArrayList<String>(); val then = ArrayList<String>(); var unread = 0
                for (s in sources.filter { it[4] == "TEXT" }) {
                    val html = File(pages, nameOf(s[0]!!) + ".html").takeIf { it.exists() }?.readText()
                    val all = html?.let { Jsoup.parse(it, s[3]!!).text() }?.takeIf { wordCount(it) >= Fetcher.MIN_WORDS }
                    if (all == null) { unread++; pagesUnread++; then += "${s[2]} ${s[5]}→unread"; continue }
                    val text = Fetcher.mainText(Jsoup.parse(html, s[3]!!), maxWords)
                    pagesRead++; whole += all
                    if (text != null) article += text
                    then += "${s[2]} ${s[5]}→${text?.let { wordCount(it) } ?: 0}"
                }
                numbers += fields.sumOf { Voice.figures(it).size }
                fun missed(texts: List<String>) =
                    fields.flatMap { Voice.ungroundedNumbers(it, Voice.sourceValues(titles + texts)) }.distinct() to Voice.ungroundedEntities(row[2]!!, titles + texts + outlets, extractor)
                val (numbersArticle, namesArticle) = missed(article)
                val (numbersWhole, namesWhole) = missed(whole)
                if (numbersArticle.isEmpty() && namesArticle.isEmpty()) cleanArticle++
                if (numbersWhole.isEmpty() && namesWhole.isEmpty()) cleanWhole++ else if (unread > 0) unreadable++ else missing++
                if (numbersArticle.isNotEmpty() || namesArticle.isNotEmpty()) {
                    println("${case.id} [${row[8]!!.substringAfterLast('.')} ${row[9]!!.substringAfter('/').take(16)} v${row[10]}] ${row[0]!!.take(64)}")
                    println("      pages (words the writer was given → words read today): ${then.joinToString("; ")}" + if (unread > 0) "  [$unread unread here]" else "")
                    if (numbersArticle.isNotEmpty()) println("      numbers not in today's article text: $numbersArticle | not in the whole pages either: $numbersWhole")
                    if (namesArticle.isNotEmpty()) println("      names not in today's article text: $namesArticle | not in the whole pages either: $namesWhole")
                }
            }
        }
        println("grounding set ${set.name}: $stories of ${set.cases.size} stories stand in this state | pages the writer read: $pagesRead read here, $pagesUnread not | numbers: $numbers")
        println("  by the engine's reading of today's article text: $cleanArticle stories with nothing missed")
        println("  by the whole visible pages: $cleanWhole with nothing missed | $missing with a miss where every page was read | $unreadable with a miss where a page could not be read here")
    }
}

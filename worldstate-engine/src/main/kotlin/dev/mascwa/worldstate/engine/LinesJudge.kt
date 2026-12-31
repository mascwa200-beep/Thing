package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * A reader of every line of a story beside its sources, for the three kinds of fault that have been corrected in
 * published stories (U-47, U-51, U-52; DEV-51): a speaker given what the sources do not have them say, a claim said
 * as plain fact, and a line that states what no source states.
 *
 * It is a candidate, and it is measured and nothing else (U-49, DEV-57): the bench puts its cases to it on staging
 * and keeps what it says. It changes, holds and refuses no story, and no profile reads a story of its own with it.
 *
 * Why it exists. The judge of who said what ([SpeakerJudge]) reads only a line that names a speaker. Shown every
 * line of the bench's stories it found six of thirty-two known faults and one more, and raised a false alarm in
 * about one story of two: it took a body and its official for two speakers, a report's own attribution for the
 * report's own remark, and a sentence of two parts for one. The rules of this prompt are those findings. They were
 * written from the kinds of fault and of false alarm, and name no story of the bench; but whoever wrote them had
 * read every case, so a count on the bench says how the prompt does on stories its writer knew.
 */
object LinesJudge {
    const val OK = "ok"
    val VERDICTS = listOf(OK, "unsupported", "claim", "speaker")

    /** `pipeline.lines_screen_per_run`: how many newly written stories of the profile a run may put to the reader. */
    const val SCREEN_KEY = "lines_screen_per_run"
    val SCREEN_PER_RUN = 0..6

    /** How long after its text was written a story may still be put to it. */
    val SCREEN_WINDOW: Duration = Duration.ofDays(3)

    /**
     * How long after its text was written a story still waits for pages that do not read as they read to the writer.
     * On staging's first run (2026-12-30) a page that had given the writer 648 words was refused five minutes later,
     * because the outlet's robots.txt did not answer. Past this the story is set apart with a note.
     */
    val SCREEN_WAITS: Duration = Duration.ofHours(6)

    /** How many stories a run looks at for each one it may ask about: one whose pages cannot be read keeps no other waiting. */
    const val SCREEN_LOOKS = 4

    /** How much of a page's words a line that was put up keeps. */
    const val SCREEN_WORDS = 300

    /** `pipeline.lines_screen_per_run`, read strictly. Where it is not set no story is put to the reader. */
    fun screenPerRun(config: EffectiveConfig): Int {
        val e = config.at("pipeline", SCREEN_KEY) ?: return 0
        val n = (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        if (n == null || n !in SCREEN_PER_RUN) {
            throw ConfigError("pipeline.$SCREEN_KEY must be a whole number from ${SCREEN_PER_RUN.first} to ${SCREEN_PER_RUN.last}, not $e.")
        }
        return n
    }

    /** A story's lines as a reader sees them now, by field. */
    internal fun linesOf(store: Store, story: String): Map<String, String?> =
        store.query("SELECT headline, deck, cover_line, crawl, world_line, broadcast_script, summary FROM story WHERE id = ?", story) { r ->
            JudgeBench.FIELDS.mapIndexed { i, f -> f to r.getString(i + 1)?.takeIf { it.isNotBlank() } }.toMap()
        }.single()

    /** The lines of a kept answer that are anything but sound: each line's number with its verdict. */
    fun putUp(answer: String): List<Pair<Int, String>> =
        Json.parseToJsonElement(answer).jsonArray.map { it.jsonObject }
            .map { it.getValue("n").jsonPrimitive.int to it.getValue("verdict").jsonPrimitive.content }.filter { it.second != OK }

    /**
     * A kept answer as the screen keeps it. A line that was passed keeps its verdict and whether the words named for
     * it stand, and not the words: the state file is public, and a page's words named for every line of a story
     * would add up to much of the page (F-02). A line put up keeps the words it was put up for, to [SCREEN_WORDS].
     */
    fun screened(answer: String): String = buildJsonArray {
        Json.parseToJsonElement(answer).jsonArray.map { it.jsonObject }.forEach { o ->
            if (o.getValue("verdict").jsonPrimitive.content == OK) {
                add(buildJsonObject { listOf("n", "verdict", "source", "stands").forEach { k -> o[k]?.let { put(k, it) } } })
            } else {
                add(JsonObject(o.mapValues { (k, v) -> if (k == "words" && v is JsonPrimitive && v.isString) JsonPrimitive(v.content.take(SCREEN_WORDS)) else v }))
            }
        }
    }.toString()

    /** The verdicts that have to name the SOURCE's words that show who says the thing there. */
    private val NAMES_ITS_WORDS = setOf("claim", "speaker")

    val PROMPT = Prompt(
        // The judge of who said what took 4,400 to 14,000 tokens for a story's lines at 5,000 a request; this one
        // has more to give back for every line.
        id = "lines", version = 1, tier = Tier.FAST, maxTokens = 7000, reasoning = "low",
        task = """
            TASK
            LINES are the lines of a news story that was written from SOURCES: its headline, deck, cover line,
            crawl and world line, and the sentences of its broadcast script and of its summary. Take them one at
            a time. For each, find what SOURCES say about it, and give one verdict.
            "ok": SOURCES bear the line out. Other words for the same thing are fine, and so is what a line
            leaves out.
            "unsupported": the line states as fact something that no SOURCE states. For example: what SOURCES
            report as planned, proposed or expected, stated as done; or a place, a number, a name, a date, a
            cause or an effect that SOURCES do not give for it.
            "claim": a SOURCE gives it only as what someone says (one side's account of the other, an assessment,
            a forecast, an allegation, or a finding it credits to another report), and the line states it in its
            own voice as plain fact, with no one named as saying it.
            "speaker": the line gives words to a person or a body ("said", "told", "warned", "according to" and
            the like), and no SOURCE has that speaker say that: a SOURCE states it in its own voice, or gives it
            to someone else, or has one member of a group say what the line gives to the whole group, or the
            line calls the speaker what no SOURCE says they are (a union, say, where SOURCES have an employers'
            group).
            Read as a careful editor would, and let stand what an editor would let stand:
            1. A body and those who speak for it are one speaker: a government and its president or a minister, a
            ministry and its spokesman, a company and its chief, "the administration" and its officials.
            2. Where a SOURCE reports a statement, a release, an order, a ruling or figures as a body's own, that
            body is the speaker of what they hold. What a body says it has itself decided or done, and an
            official count, may be stated plainly; why it did it, and what will come of it, may not.
            3. A line that gives something to an outlet or a news agency is "ok" where that outlet's or agency's
            own SOURCE states it.
            4. "declared", "signed", "ordered", "approved", "struck" and the like tell what a body did. They are
            not speech, and a line that only tells what was done has no speaker.
            5. A crawl may open with a label in capitals. The label is not judged.
            6. A world line weighs what the event means. Judge only what it states as fact.
            7. A line of two parts is judged part by part. If one part fails, the verdict is that part's.
            8. A line may lean on the lines before it: "he", "the ministry" or "the order" is who or what those
            lines named.
            For every line that is not "ok": "part" is the words of the line that fail, copied from the line
            letter for letter, and "why" is one sentence on what SOURCES have instead.
            For every line, "source" is the number of a SOURCE and "words" are up to 25 words of it, word for
            word: for "ok", words that bear the line out; for "claim" and "speaker", the words that show who says
            it there; for "unsupported", the nearest thing a SOURCE does say, or null where nothing is near. A
            line that states no fact is "ok" with null for both.
            OUTPUT
            {"lines": [{"n": the line's number, "verdict": "ok" or "unsupported" or "claim" or "speaker", "part":
            words of the line or null, "source": a SOURCE's number or null, "words": words of that SOURCE or null,
            "why": one sentence or null}]}
            Give one entry for every line of LINES, in their order.
        """.trimIndent(),
    )

    /**
     * What the judge says of line [n]: its [verdict]; for a line that is not "ok" the [part] of it that fails and
     * [why]; and the [words] of SOURCE [source] it rests on.
     */
    class Finding(val n: Int, val verdict: String, val part: String?, val source: Int?, val words: String?, val why: String?) {
        val sound: Boolean get() = verdict == OK
    }

    /** What the judge is shown: the sources as the writer was shown them, and every line with the field it stands in. */
    fun input(sources: List<StorySource>, lines: List<JudgeBench.Item>, wordsPerArticle: Int): String = buildJsonObject {
        put("SOURCES", buildJsonArray {
            sources.forEach { s ->
                add(buildJsonObject {
                    put("n", s.index)
                    put("outlet", s.outlet)
                    put("title", s.title)
                    put("text", s.text?.let { Fetcher.capWords(it, wordsPerArticle) })
                })
            }
        })
        put("LINES", buildJsonArray { lines.forEach { add(buildJsonObject { put("n", it.n); put("line", it.field); put("text", it.text) }) } })
    }.toString()

    private fun plain(s: String) = s.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun text(e: JsonObject, key: String): String? = (e[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    /**
     * The answer, read strictly: one entry for each of [lines] in their order, a verdict the prompt names, and for a
     * line that is not "ok" the words of that line that fail. A "claim" and a "speaker" have to name the SOURCE and
     * its words: without them there is nothing to check the verdict by. [sources] are the numbers of the SOURCES shown.
     */
    fun read(o: JsonObject, lines: List<JudgeBench.Item>, sources: Set<Int>): Checked<List<Finding>> {
        val list = o["lines"] as? JsonArray ?: return Checked.fail("lines must be a list.")
        val out = ArrayList<Finding>()
        for (item in list) {
            val e = item as? JsonObject ?: return Checked.fail("each entry of lines must be an object.")
            val n = (e["n"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return Checked.fail("an entry has no number n.")
            val verdict = text(e, "verdict") ?: return Checked.fail("entry $n has no verdict.")
            if (verdict !in VERDICTS) return Checked.fail("entry $n: verdict must be one of ${VERDICTS.joinToString(", ") { "\"$it\"" }}.")
            val source = (e["source"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            if (source != null && source !in sources) return Checked.fail("entry $n: source $source is not the number of a SOURCE.")
            val words = text(e, "words")
            val part = text(e, "part")
            if (verdict != OK) {
                val line = lines.firstOrNull { it.n == n }?.text ?: return Checked.fail("entry $n is not the number of a line.")
                if (part == null) return Checked.fail("entry $n: a line that is not \"ok\" needs \"part\", the words of the line that fail.")
                if (plain(part) !in plain(line)) return Checked.fail("entry $n: \"part\" must be words of line $n itself, copied from it.")
                if (verdict in NAMES_ITS_WORDS && (source == null || words == null)) {
                    return Checked.fail("entry $n: a \"$verdict\" needs \"source\" and \"words\": the SOURCE's own words that show who says it there.")
                }
            }
            out += Finding(n, verdict, part.takeIf { verdict != OK }, source, words, text(e, "why").takeIf { verdict != OK })
        }
        if (out.map { it.n } != lines.map { it.n }) return Checked.fail("There must be one entry for each of the ${lines.size} lines, in their order.")
        return Checked.ok(out)
    }

    /** What the judge said, as it said it, and whether the words it gives stand in the page it names. */
    fun answer(findings: List<Finding>, sources: List<StorySource>): String = buildJsonArray {
        findings.forEach { f ->
            add(buildJsonObject {
                put("n", f.n)
                put("verdict", f.verdict)
                put("part", f.part)
                put("source", f.source)
                put("words", f.words)
                put("stands", SpeakerJudge.stands(sources.firstOrNull { it.index == f.source }, f.words))
                put("why", f.why)
            })
        }
    }.toString()
}

/**
 * Puts each newly written story of this profile to the reader of every line and keeps what it says (U-49, DEV-59).
 * It is a screen for a reading by hand: it changes, holds and refuses no story, and nothing reads what it keeps but
 * the person who reads its rows.
 *
 * A story is due once for each writing of its text: when it is published, and again when it is re-written from the
 * reports of the act (§9.3 step 4). A correction is not a writing. The newest are read first, and a story whose
 * text is older than [LinesJudge.SCREEN_WINDOW] is left. The pages it was written from are read again
 * ([SpeakerScreenJob.readAgain]), so that the reader is shown what the writer was shown. A story whose pages do not
 * read as they read to the writer, or cannot be read at all, waits without a row while its text is younger than
 * [LinesJudge.SCREEN_WAITS]: an outlet that does not answer now often answers an hour later. Past that it is set
 * apart with a note that says why. A story one of whose articles is in another language is set apart at once. A
 * request that the day's ceiling stops keeps no row.
 */
class LinesScreenJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val fetcher: (EffectiveConfig) -> Fetcher,
) : Job {

    override fun run(context: JobContext): JobResult {
        val store = context.store
        val config = context.config
        val now = context.now()
        val perRun = LinesJudge.screenPerRun(config)
        if (perRun == 0) return JobResult(skipped = "No story is put to the reader of every line here (pipeline.${LinesJudge.SCREEN_KEY}).")
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val judge = LinesJudge.PROMPT.name
        // When a story's text was written: its publication, or its latest re-write.
        val written = "COALESCE((SELECT MAX(r.replaced_at) FROM story_revision r WHERE r.story_id = s.id AND r.reason LIKE ?), s.published_at)"
        val rewrite = StoryRewrite.REASON + "%"
        val due = store.query(
            """
            SELECT s.id, s.version, $written FROM story s
            WHERE ${StoryFold.standing("s")} AND $written >= ?
              AND NOT EXISTS (SELECT 1 FROM lines_screen x WHERE x.story_id = s.id AND x.judge = ? AND x.at >= $written)
            ORDER BY 3 DESC, s.id LIMIT ?
            """,
            rewrite, rewrite, now.minus(LinesJudge.SCREEN_WINDOW), judge, rewrite, perRun * LinesJudge.SCREEN_LOOKS,
        ) { Triple(it.getString(1), it.getInt(2), it.getString(3)) }
        if (due.isEmpty()) return JobResult(skipped = "No story waits for the reader of every line.")
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val fetch = fetcher(config)
        val words = SpeakerScreenJob.wordsPerArticle(config)
        val counts = sortedMapOf("due" to due.size.toLong(), "answered" to 0L, "waiting" to 0L, "apart" to 0L, "put_up" to 0L, "unusable" to 0L)
        var asked = 0
        for ((story, version, written) in due) {
            if (asked >= perRun || context.expired()) break
            val items = JudgeBench.items(LinesJudge.linesOf(store, story))
            val shown = buildJsonArray { items.forEach { add(buildJsonObject { put("n", it.n); put("field", it.field); put("text", it.text) }) } }.toString()
            fun keep(model: String?, pages: String, putUp: Int?, answer: String, note: String?) = store.execute(
                "INSERT INTO lines_screen (story_id, judge, at, version, model, items, pages, put_up, answer, note) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                story, judge, now, version, model, shown, pages, putUp, answer, note,
            )
            val young = Instant.parse(written).isAfter(now.minus(LinesJudge.SCREEN_WAITS))
            fun waits(why: String) {
                counts["waiting"] = counts.getValue("waiting") + 1
                context.log("$NAME: $story waits for its pages. $why")
            }
            fun apart(why: String) {
                counts["apart"] = counts.getValue("apart") + 1
                keep(null, "[]", null, "[]", why)
            }
            val sources = when (val read = SpeakerScreenJob.readAgain(store, fetch, story, now)) {
                is SpeakerScreenJob.Read.Apart -> {
                    if (read.mayPass && young) waits(read.note) else apart(read.note)
                    continue
                }
                SpeakerScreenJob.Read.Unread -> {
                    if (young) waits(SpeakerScreenJob.UNREAD) else apart(SpeakerScreenJob.UNREAD)
                    continue
                }
                is SpeakerScreenJob.Read.Sources -> read.list
            }
            asked++
            val pages = buildJsonArray {
                sources.forEach { s -> add(buildJsonObject { put("outlet", s.outlet); put("words", s.text?.let(::wordCount) ?: 0); put("sha256", s.text?.let { sha256(it) }) }) }
            }.toString()
            when (val a = JudgeBench.LINES.ask(client, sources, items, words)) {
                is Answer.Ok -> {
                    val up = LinesJudge.putUp(a.value)
                    counts["answered"] = counts.getValue("answered") + 1
                    counts["put_up"] = counts.getValue("put_up") + up.size
                    keep(a.model, pages, up.size, LinesJudge.screened(a.value), null)
                    if (up.isNotEmpty()) {
                        val which = up.joinToString("; ") { (n, verdict) -> "n$n ${items[n - 1].field} $verdict" }.take(240)
                        context.log("$NAME: $story has ${up.size} of ${items.size} lines the reader would not pass: $which.")
                    }
                }
                is Answer.Failed -> {
                    if (StoryJob.waitsForTheNextRun(a)) {
                        counts["unanswered"] = 1
                        break
                    }
                    counts["unusable"] = counts.getValue("unusable") + 1
                    keep(null, pages, null, "[]", "${SpeakerScreenJob.UNUSABLE}${a.reason}".take(300))
                }
            }
        }
        counts["requests"] = client.requests
        return JobResult(counts)
    }

    companion object {
        const val NAME = "lines_screen"

        /** A request takes about three minutes, and a run may make six. */
        val TIMEOUT: Duration = Duration.ofMinutes(20)
    }
}

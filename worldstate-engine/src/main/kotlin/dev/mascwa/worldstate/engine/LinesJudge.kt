package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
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

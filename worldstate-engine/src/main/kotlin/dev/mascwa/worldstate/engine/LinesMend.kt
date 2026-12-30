package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Duration

/**
 * The lines that the reader of every line would not pass, written again by the writer's model and read once more:
 * a trial of a repair made from the reader's findings (U-49, DEV-60). It is tried on stories that are published
 * already, and it changes none of them.
 *
 * Why. The owner's word is "Fix the writer first" (U-49). The first repair (DEV-56, [SpeakerRepair]) wrote again
 * what the judge of who said what put up, in a deck and a summary, and is switched off: that judge takes a relayed
 * announcement for the report's own words. The reader of every line ([LinesJudge]) reads every field for three
 * kinds of fault and names the part that fails and the source's words. On the stories written after its prompt was
 * fixed it put up 7 of 10 faults a reading by hand had found, with 4 false alarms in 271 lines (DEV-57). What is
 * not yet known is what the writer's model makes of such a finding: this measures that, line by line.
 *
 * What a trial is. A story the screen has read ([LinesScreenJob]) with a line put up, where the story still reads
 * as the reader read it and its pages read as they did then. The writer's model is shown the sources, every line,
 * and the reader's findings ([PROMPT]). A new line counts as taken only where:
 * - it passes the checks new words of a story go through ([StoryJob.fieldFaults]): the words of Chapter 17, its
 *   numbers and names against the sources, the field's length;
 * - and the reader, asked again about the story as it would read, passes it.
 * What came of each line is kept in `lines_mend_trial`, for a reading by hand. No story is changed, held or
 * refused, and nothing reads the table but the person who reads its rows. Whether a repair or a refusal ever runs
 * on a story before it is published is the owner's word.
 */
object LinesMend {
    const val KEY = "lines_mend_trials_per_run"

    /** How many stories a run may try it on. A trial is two requests and the story's pages. */
    val PER_RUN = 0..4

    /** How many rows of the screen a run looks at for each trial it may make: one set apart keeps no other waiting. */
    const val LOOKS = 4

    const val TAKEN = "TAKEN"
    const val STOOD = "STOOD"
    const val REFUSED = "REFUSED"
    const val STILL = "STILL_PUT_UP"

    const val WOULD_MEND = "WOULD_MEND"
    const val WOULD_KEEP = "WOULD_KEEP"
    const val APART = "APART"

    const val READS_OTHERWISE = "The story no longer reads as the reader read it."
    const val PAGES_OTHERWISE = "A page reads otherwise now than when the reader read it."
    const val NO_SECOND_READING = "The reader gave no answer for the story as it would read."

    /** `pipeline.lines_mend_trials_per_run`, read strictly. Where it is not set no line is written again. */
    fun perRun(config: EffectiveConfig): Int {
        val e = config.at("pipeline", KEY) ?: return 0
        val n = (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        if (n == null || n !in PER_RUN) throw ConfigError("pipeline.$KEY must be a whole number from ${PER_RUN.first} to ${PER_RUN.last}, not $e.")
        return n
    }

    val PROMPT = Prompt(
        id = "mend", version = 1, tier = Tier.MAIN, maxTokens = 3000, reasoning = "low",
        task = """
            TASK
            LINES are the lines of a news story that was written from SOURCES. FAULTS names the lines that a reader
            of SOURCES would not pass. For each it gives the reader's "verdict", the "part" of the line that fails,
            "why", and the "words" of SOURCE number "source" that the reader rests on, where it named them.
            - "speaker": the line has someone say what SOURCES do not have that one say.
            - "claim": the line states in its own voice what SOURCES give only as someone's words.
            - "unsupported": the line states what no SOURCE states.
            Write each line in FAULTS again so that it is true to SOURCES. Read SOURCES yourself: the reader can be
            wrong.
            - "speaker": give the speaker only what a SOURCE has that speaker say. What a SOURCE states in its own
              voice is stated with no speaker. What a SOURCE has someone else say is given to that one, named as
              the SOURCE names them.
            - "claim": name who says it, as the SOURCE names them: "..., the ministry said."
            - "unsupported": make the part say what SOURCES say of it: the date, the order, the number, the place
              or the tense that stands there. Where SOURCES say nothing of it, leave the part out.
            - Where SOURCES have a thing still to come, do not write "will": write that it "is due to" or "is set
              to", or give the words to the one who says them.
            - Where SOURCES do bear the line out as it stands, return the line as it stands.
            Change only what fails. Keep every other word of the line as it is, and every fact, number and name of
            it that SOURCES bear out. Add no fact, no number, no name and no judgment that is not in the SOURCE
            words the change rests on. A line stays one line and does not grow by more than a few words; a
            headline, a cover line or a crawl stays as short as it was, and a crawl keeps its first word or words
            in capitals as they are.
            OUTPUT
            {"lines": [{"n": the line's number, "text": the line written again}]}
            Give one entry for each line in FAULTS, and none for any other.
        """.trimIndent(),
    )

    /** A line the reader would not pass: line [n], which stands in [field] and reads [text], with what the reader found. */
    class Fault(
        val n: Int, val field: String, val text: String, val verdict: String, val part: String?, val why: String?, val source: Int?, val words: String?,
    )

    private fun text(e: JsonObject, key: String): String? = (e[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
    private fun int(e: JsonObject, key: String): Int? = (e[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    /**
     * The faults that a row of the screen names, from the lines it was [shown] and its [answer]. Null where the
     * story's [lines] are no longer those the reader was shown: what it said is then not of this text.
     */
    fun faults(shown: String, answer: String, lines: List<JudgeBench.Item>): List<Fault>? {
        val then = Json.parseToJsonElement(shown).jsonArray.map { it.jsonObject }.map { JudgeBench.Item(int(it, "n") ?: return null, text(it, "field") ?: return null, text(it, "text") ?: return null) }
        if (then != lines) return null
        return Json.parseToJsonElement(answer).jsonArray.map { it.jsonObject }.mapNotNull { e ->
            val verdict = text(e, "verdict") ?: return null
            if (verdict == LinesJudge.OK) return@mapNotNull null
            val line = lines.firstOrNull { it.n == int(e, "n") } ?: return null
            Fault(line.n, line.field, line.text, verdict, text(e, "part"), text(e, "why"), int(e, "source"), text(e, "words"))
        }
    }

    /** What the writer's model is shown: the reader's own input, and the lines at fault with what the reader found. */
    fun input(sources: List<StorySource>, lines: List<JudgeBench.Item>, faults: List<Fault>, wordsPerArticle: Int): String {
        val shown = Json.parseToJsonElement(LinesJudge.input(sources, lines, wordsPerArticle)).jsonObject
        val named = buildJsonArray {
            faults.forEach { f ->
                add(buildJsonObject {
                    put("n", f.n)
                    put("verdict", f.verdict)
                    put("part", f.part)
                    put("why", f.why)
                    put("source", f.source)
                    put("words", f.words)
                })
            }
        }
        return JsonObject(shown + ("FAULTS" to named)).toString()
    }

    /** One line written again: [text] for line [n]. */
    class Rewrite(val n: Int, val text: String)

    /** The writer's answer: one line for each of [asked], and no other, or it is no answer. */
    fun read(o: JsonObject, asked: Set<Int>): Checked<List<Rewrite>> {
        val list = o["lines"] as? JsonArray ?: return Checked.fail("lines must be a list.")
        val out = ArrayList<Rewrite>()
        for (item in list) {
            val e = item as? JsonObject ?: return Checked.fail("each entry of lines must be an object.")
            val n = int(e, "n") ?: return Checked.fail("an entry has no number n.")
            val text = text(e, "text")?.trim() ?: return Checked.fail("entry $n has no text. Where a line stands, return it as it stands.")
            out += Rewrite(n, text)
        }
        if (out.size != asked.size || out.map { it.n }.toSet() != asked) {
            return Checked.fail("There must be one entry for each line in FAULTS (${asked.sorted().joinToString(", ")}), and none for any other.")
        }
        return Checked.ok(out)
    }

    /** What became of one line: [from] in [field], and [to] where the writer gave other words. */
    class Step(val n: Int, val field: String, val verdict: String, val from: String, val to: String, var outcome: String, var why: String? = null)

    /**
     * The steps for [rewrites] of the [faults] in a story whose fields read [fields]: each TAKEN, STOOD (the writer
     * returned the line as it stands) or REFUSED, with why. A new line is put through the checks that new words of
     * a story go through ([StoryJob.fieldFaults]); nothing else is asked of it here, since what an "unsupported"
     * line loses is what it should lose.
     */
    fun plan(
        fields: Map<String, String?>, faults: List<Fault>, rewrites: List<Rewrite>,
        sources: List<StorySource>, config: EffectiveConfig, extractor: EntityExtractor,
    ): List<Step> = rewrites.sortedBy { it.n }.map { r ->
        val f = faults.first { it.n == r.n }
        val was = fields[f.field].orEmpty()
        val step = Step(f.n, f.field, f.verdict, f.text, r.text, TAKEN)
        val times = was.split(f.text).size - 1
        when {
            r.text == f.text -> step.outcome = STOOD
            times != 1 -> { step.outcome = REFUSED; step.why = "The line stands $times times in the ${f.field}." }
            else -> {
                val why = StoryJob.fieldFaults(f.field, r.text, was.replace(f.text, r.text), was, sources, config, extractor)
                if (why.isNotEmpty()) { step.outcome = REFUSED; step.why = why.joinToString(" ") }
            }
        }
        step
    }

    /** [fields] with every TAKEN step made. */
    fun made(fields: Map<String, String?>, steps: List<Step>): Map<String, String?> =
        steps.filter { it.outcome == TAKEN }.fold(fields) { m, s -> m + (s.field to m[s.field]?.replace(s.from, s.to)) }

    /**
     * The TAKEN steps that the reader still puts up in the story as it would read, marked [STILL]. [lines] are
     * that story's lines and [putUp] the numbers of those the second reading would not pass, each with its verdict.
     * A new line may have become two: each of its lines counts.
     */
    fun readAgain(steps: List<Step>, lines: List<JudgeBench.Item>, putUp: List<Pair<Int, String>>) {
        for (step in steps.filter { it.outcome == TAKEN }) {
            val parts = JudgeBench.items(mapOf(step.field to step.to)).map { it.text }.toSet()
            val still = putUp.filter { (n, _) -> lines.firstOrNull { it.n == n }?.let { it.field == step.field && it.text in parts } == true }
            if (still.isNotEmpty()) {
                step.outcome = STILL
                step.why = "The reader would still not pass it (${still.joinToString(", ") { "\"${it.second}\"" }})."
            }
        }
    }

    /** What is kept of the steps, for the reader of the record: the story's own lines, and none of a page's words. */
    fun detail(steps: List<Step>): String = buildJsonArray {
        steps.forEach { s ->
            add(buildJsonObject {
                put("n", s.n)
                put("field", s.field)
                put("verdict", s.verdict)
                put("from", s.from)
                put("to", s.to)
                put("outcome", s.outcome)
                put("why", s.why)
            })
        }
    }.toString()
}

/**
 * Tries the repair of [LinesMend] on published stories the screen has put a line up for, a few a run, and keeps
 * what came of it (`lines_mend_trial`). It changes no story.
 *
 * A row of the screen is tried once for each version of the repair's prompt, the newest first. A story that no
 * longer reads as the reader read it, or whose pages read otherwise now, is set apart with a note and no model is
 * asked: what the writer's model would make of the findings would say nothing of them. A request that the day's
 * ceiling stops keeps no row, and the row waits for a later run.
 */
class LinesMendJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val fetcher: (EffectiveConfig) -> Fetcher,
) : Job {

    override fun run(context: JobContext): JobResult {
        val store = context.store
        val config = context.config
        val now = context.now()
        val perRun = LinesMend.perRun(config)
        if (perRun == 0) return JobResult(skipped = "No line is written again here (pipeline.${LinesMend.KEY}).")
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val judge = LinesJudge.PROMPT.name
        val due = store.query(
            """
            SELECT x.story_id, x.at, x.items, x.pages, x.answer FROM lines_screen x JOIN story s ON s.id = x.story_id
            WHERE ${StoryFold.standing("s")} AND x.judge = ? AND x.put_up > 0
              AND NOT EXISTS (SELECT 1 FROM lines_mend_trial t WHERE t.story_id = x.story_id AND t.prompt = ? AND t.screen_at = x.at)
            ORDER BY x.at DESC, x.story_id LIMIT ?
            """,
            judge, LinesMend.PROMPT.name, perRun * LinesMend.LOOKS,
        ) { r -> (1..5).map { r.getString(it) } }
        if (due.isEmpty()) return JobResult(skipped = "No line waits to be written again.")
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val fetch = fetcher(config)
        val words = SpeakerScreenJob.wordsPerArticle(config)
        val extractor = EntityExtractor.bundled()
        val counts = sortedMapOf("due" to due.size.toLong(), "tried" to 0L, "would_mend" to 0L, "lines" to 0L, "apart" to 0L, "unusable" to 0L)
        for ((story, screenAt, shown, pages, answer) in due) {
            if (counts.getValue("tried") >= perRun || context.expired()) break
            fun record(outcome: String, putUp: Int, steps: List<LinesMend.Step>, note: String?, model: String?) = store.execute(
                "INSERT INTO lines_mend_trial (story_id, prompt, screen_at, at, judge, model, outcome, put_up, mended, detail, note) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                story, LinesMend.PROMPT.name, screenAt, now, judge, model, outcome, putUp, steps.count { it.outcome == LinesMend.TAKEN }, LinesMend.detail(steps),
                note?.take(300),
            )
            fun apart(note: String) {
                counts["apart"] = counts.getValue("apart") + 1
                record(LinesMend.APART, 0, emptyList(), note, null)
            }
            val fields = LinesJudge.linesOf(store, story)
            val lines = JudgeBench.items(fields)
            val faults = LinesMend.faults(shown, answer, lines)
            if (faults.isNullOrEmpty()) {
                apart(LinesMend.READS_OTHERWISE)
                continue
            }
            val sources = when (val read = SpeakerScreenJob.readAgain(store, fetch, story, now)) {
                is SpeakerScreenJob.Read.Apart -> {
                    apart(read.note)
                    continue
                }
                SpeakerScreenJob.Read.Unread -> {
                    apart(SpeakerScreenJob.UNREAD)
                    continue
                }
                is SpeakerScreenJob.Read.Sources -> read.list
            }
            // The writer's model is shown the pages the reader was shown, or the findings are not of these pages.
            val then = Json.parseToJsonElement(pages).jsonArray.map { it.jsonObject }.map { (it["outlet"] as? JsonPrimitive)?.content to (it["sha256"] as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.toSet()
            if (sources.map { s -> s.outlet to s.text?.let { sha256(it) } }.toSet() != then) {
                apart(LinesMend.PAGES_OTHERWISE)
                continue
            }
            val asked = faults.map { it.n }.toSet()
            val written = when (val a = client.ask(LinesMend.PROMPT, LinesMend.input(sources, lines, faults, words)) { LinesMend.read(it, asked) }) {
                is Answer.Ok -> a
                is Answer.Failed -> {
                    if (StoryJob.waitsForTheNextRun(a)) {
                        counts["unanswered"] = 1
                        break
                    }
                    counts["tried"] = counts.getValue("tried") + 1
                    counts["unusable"] = counts.getValue("unusable") + 1
                    record(LinesMend.WOULD_KEEP, faults.size, emptyList(), "${SpeakerScreenJob.UNUSABLE}${a.reason}", null)
                    continue
                }
            }
            val steps = LinesMend.plan(fields, faults, written.value, sources, config, extractor)
            var note: String? = null
            if (steps.any { it.outcome == LinesMend.TAKEN }) {
                // The reader once more, of the story as it would read: a new line it would not pass is not taken.
                val lines2 = JudgeBench.items(LinesMend.made(fields, steps))
                when (val a = JudgeBench.LINES.ask(client, sources, lines2, words)) {
                    is Answer.Ok -> LinesMend.readAgain(steps, lines2, LinesJudge.putUp(a.value))
                    is Answer.Failed -> {
                        if (StoryJob.waitsForTheNextRun(a)) {
                            counts["unanswered"] = 1
                            break
                        }
                        steps.filter { it.outcome == LinesMend.TAKEN }.forEach {
                            it.outcome = LinesMend.REFUSED
                            it.why = LinesMend.NO_SECOND_READING
                        }
                        note = "${SpeakerScreenJob.UNUSABLE}${a.reason}"
                    }
                }
            }
            val taken = steps.count { it.outcome == LinesMend.TAKEN }
            counts["tried"] = counts.getValue("tried") + 1
            counts["lines"] = counts.getValue("lines") + taken
            if (taken > 0) counts["would_mend"] = counts.getValue("would_mend") + 1
            record(if (taken > 0) LinesMend.WOULD_MEND else LinesMend.WOULD_KEEP, faults.size, steps, note, written.model)
            context.log("$NAME: tried on $story, published already: $taken of the ${faults.size} lines asked about would be written again. Nothing of it was changed.")
        }
        counts["requests"] = client.requests
        return JobResult(counts)
    }

    companion object {
        const val NAME = "lines_mend"

        /** A trial is the writer's model once and the reader once; a run may make four. */
        val TIMEOUT: Duration = Duration.ofMinutes(20)
    }
}

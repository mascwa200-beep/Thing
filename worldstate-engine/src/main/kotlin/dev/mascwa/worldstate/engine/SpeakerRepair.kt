package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant

/**
 * A new story's sentences that give a speaker what the sources do not have them say are written again before the
 * story is published (U-49, DEV-56).
 *
 * §9.8's checks ground a draft's numbers and names, and none reads who said what. On 27 and 28 December 2026 six
 * sentences of production's stories were corrected by hand after they were published: a speaker given what the
 * source states in its own voice, or what someone else said. The owner's word (U-49): "Fix the writer first".
 *
 * What it does, where `pipeline.speaker_repair` is on. After the story job and before anything is published, each
 * story written in this run is put to the judge of who said what ([SpeakerJudge]). A sentence the judge would not
 * give to its speaker, and that is not a report given its own words, is put to the writer's model with the
 * sources and what the judge read ([PROMPT]): the speaker keeps what a source has them say, and the rest goes to
 * the one who did say it, to the report, or out. The new sentence takes the old one's place only where:
 * - it loses no number and no name of the old one but the speaker's own;
 * - it passes the checks a draft's words do ([StoryJob.fieldFaults]): the words of Chapter 17, its numbers and
 *   names against the sources, the field's length;
 * - and the judge, asked again about the story as it would read, gives each new sentence to its speaker.
 * The story as the writer left it is kept (`story_revision`, DAT-04), each sentence changed is a `tag_event` of
 * the engine's, and what was found and done is kept in `story_repair`.
 *
 * What it takes up. Only a sentence that gives someone words, where a SOURCE verifiably states those words itself
 * or has someone else say them ([SpeakerJudge.reading]). A sentence whose words the judge read in no SOURCE is
 * found, counted and left as written: this step moves words to whoever has them and takes no claim out of a story.
 *
 * What it does not do. It refuses nothing and holds nothing (U-43): where the judge or the writer does not
 * answer, a new sentence fails a check, or the time is up, the story is published as the writer left it, as it
 * was before this step. A request the day's ceiling stops keeps no row. It reads the sources the story was
 * written from and no others.
 */
object SpeakerRepair {
    const val KEY = "speaker_repair"

    /** The reason a kept revision carries. It is no re-write: the story's sources and its instant stay ([SpeakerScreenJob.writtenFrom]). */
    const val REASON = "Written again before it was published: who said what (DEV-56)"

    const val CLEAN = "CLEAN"
    const val REPAIRED = "REPAIRED"
    const val KEPT = "KEPT"
    const val UNREAD = "UNREAD"

    const val TAKEN = "TAKEN"
    const val STOOD = "STOOD"
    const val REFUSED = "REFUSED"

    /** A sentence found and not sent to the writer ([SpeakerJudge.Reading.NO_SOURCE]). */
    const val LEFT = "LEFT"
    const val NO_SOURCE = "The judge read these words in no SOURCE, so there is no one to give them to. Left as the writer wrote it."

    fun on(config: EffectiveConfig): Boolean = config.boolean("pipeline", KEY, default = false)

    const val TRIALS_KEY = "speaker_repair_trials_per_run"

    /** How many published stories a run may try the repair on. A trial is two requests and the story's pages. */
    val TRIALS_PER_RUN = 0..4

    const val WOULD_REPAIR = "WOULD_REPAIR"
    const val WOULD_KEEP = "WOULD_KEEP"
    const val NOTHING_TO_TRY = "Beside these pages no sentence of it is the writer's to write again."

    /** `pipeline.speaker_repair_trials_per_run`, read strictly. Where it is not set the repair is tried on no published story. */
    fun trialsPerRun(config: EffectiveConfig): Int {
        val e = config.at("pipeline", TRIALS_KEY) ?: return 0
        val n = (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        if (n == null || n !in TRIALS_PER_RUN) {
            throw ConfigError("pipeline.$TRIALS_KEY must be a whole number from ${TRIALS_PER_RUN.first} to ${TRIALS_PER_RUN.last}, not $e.")
        }
        return n
    }

    /**
     * What the judge said of a story when the screen read it ([SpeakerJudge.kept]), as findings again: every
     * sentence it would not give to its speaker, the planted one aside. Null where a sentence no longer reads as
     * it did then, so that what the judge said is not of this text.
     */
    fun kept(findings: String, sentences: List<String>): List<SpeakerJudge.Finding>? {
        val out = ArrayList<SpeakerJudge.Finding>()
        for (item in Json.parseToJsonElement(findings).jsonArray) {
            val e = item.jsonObject
            if (e["plant"] != null) continue
            val n = (e["n"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return null
            val sentence = (e["sentence"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (n !in 1..sentences.size || sentences[n - 1] != sentence) return null
            fun text(key: String) = (e[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
            out += SpeakerJudge.Finding(n, text("speaker"), text("whose") ?: return null, (e["source"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull, text("words"))
        }
        return out
    }

    /** The first repair prompt, kept as it ran on staging on 2026-12-28. A shipped version never changes. */
    val PROMPT_V1 = Prompt(
        id = "repair", version = 1, tier = Tier.MAIN, maxTokens = 3000, reasoning = "low",
        task = """
            TASK
            SENTENCES are the sentences of a news summary that was written from SOURCES. FAULTS names the
            sentences that give a speaker words SOURCES do not have that speaker say, and for each what a reader
            of SOURCES found: "the report's" (a SOURCE states it in its own voice and gives it to no one),
            "another's" (a SOURCE has someone else say it) or "nowhere" (no SOURCE has anyone say it), with the
            SOURCE's own words where they were found.
            Write each sentence in FAULTS again, so that it is true to SOURCES in who said what:
            - The speaker is given only what a SOURCE has that speaker say.
            - What a SOURCE states in its own voice is given to no one, or to that report: "the report said",
              or its outlet by name.
            - What a SOURCE has someone else say is given to that one, named as the SOURCE names them.
            - What no SOURCE says at all is left out of the sentence.
            - Where a SOURCE does have the speaker say all of it, or nothing of the sentence would be left,
              return the sentence as it stands.
            Keep every fact, every number and every name of the sentence that SOURCES bear out, and keep its own
            words wherever you can. Add nothing the sentence does not hold but who did say it: no fact, no
            number, no name, no judgment. One sentence may become two.
            OUTPUT
            {"sentences": [{"n": the sentence's number, "text": the sentence written again}]}
            Give one entry for each sentence in FAULTS, and none for any other.
        """.trimIndent(),
    )

    /**
     * The second, from what the first did in its trials (DEV-56). It no longer speaks of words that stand in no
     * SOURCE, which are not sent. It says how to give a report its own words, since "..., the report said." is the
     * form the engine can check for itself. It says to keep the country or office of whoever is named: asked about
     * "Ukraine says ...", the first wrote "Zelenskyy said ...", and the deck no longer named Ukraine. And it says
     * to change only who said it.
     */
    val PROMPT_V2 = Prompt(
        id = "repair", version = 2, tier = Tier.MAIN, maxTokens = 3000, reasoning = "low",
        task = """
            TASK
            SENTENCES are the sentences of a news summary that was written from SOURCES. FAULTS names the
            sentences that give a speaker words SOURCES do not have that speaker say, and for each what a reader
            of SOURCES found: "the report's" (a SOURCE states it in its own voice and gives it to no one) or
            "another's" (a SOURCE has someone else say it), with the SOURCE's own words where they were found.
            Write each sentence in FAULTS again, so that it is true to SOURCES in who said what:
            - The speaker is given only what a SOURCE has that speaker say.
            - What a SOURCE states in its own voice is given to that report: put "the report said" where the
              sentence had the speaker say it, as in "..., the report said."
            - What a SOURCE has someone else say is given to that one, named as the SOURCE names them and with
              their country or office: "Ukraine's President Volodymyr Zelenskyy said".
            - Where a SOURCE does have the speaker say all of it, return the sentence as it stands.
            Change only who said it. Keep every other word of the sentence as it is: every fact, every number
            and every name. Where the speaker's country, city or body is named nowhere else in SENTENCES, keep
            it in the sentence. Add no fact, no number, no name and no judgment. One sentence may become two.
            OUTPUT
            {"sentences": [{"n": the sentence's number, "text": the sentence written again}]}
            Give one entry for each sentence in FAULTS, and none for any other.
        """.trimIndent(),
    )

    /** The repair prompt in use. A trial is kept by story and prompt, so a new version is tried on every story again. */
    val PROMPT = PROMPT_V2

    /** One sentence written again: [text] for sentence [n]. */
    class Rewrite(val n: Int, val text: String)

    /** What became of one sentence: [from] in [field], and [to] where the writer gave other words. */
    class Step(
        val n: Int, val field: String, val from: String, val to: String, val speaker: String?, val whose: String,
        var outcome: String, var why: String? = null,
    )

    /** What the writer's model is shown: the judge's own input, and the sentences at fault with what the judge read. */
    fun input(sources: List<StorySource>, sentences: List<String>, faults: List<SpeakerJudge.Finding>, wordsPerArticle: Int): String {
        val shown = Json.parseToJsonElement(SpeakerJudge.input(sources, sentences, wordsPerArticle)).jsonObject
        val named = buildJsonArray {
            faults.forEach { f ->
                add(buildJsonObject {
                    put("n", f.n)
                    put("speaker", f.speaker)
                    put("whose", f.whose)
                    put("source", f.source)
                    put("words", f.words)
                })
            }
        }
        return JsonObject(shown + ("FAULTS" to named)).toString()
    }

    /** The writer's answer: one sentence for each of [asked], and no other, or it is no answer. */
    fun read(o: JsonObject, asked: Set<Int>): Checked<List<Rewrite>> {
        val list = o["sentences"] as? JsonArray ?: return Checked.fail("sentences must be a list.")
        val out = ArrayList<Rewrite>()
        for (item in list) {
            val e = item as? JsonObject ?: return Checked.fail("each entry of sentences must be an object.")
            val n = (e["n"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return Checked.fail("an entry has no number n.")
            val text = (e["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
                ?: return Checked.fail("entry $n has no text. Where nothing of a sentence would be left, return it as it stands.")
            out += Rewrite(n, text)
        }
        if (out.size != asked.size || out.map { it.n }.toSet() != asked) {
            return Checked.fail("There must be one entry for each sentence in FAULTS (${asked.sorted().joinToString(", ")}), and none for any other.")
        }
        return Checked.ok(out)
    }

    private fun whole(name: String) = Regex("(?<![\\p{L}\\d])${Regex.escape(name)}(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)

    /**
     * The places that [name] is, where it stands in [speaker]: "Peru" in "Peru's government" and "Peruvian" in
     * "the Peruvian president" are both the place "peru" ([Places]).
     */
    private fun places(speaker: String, name: String): Set<String> = whole(name).find(speaker)?.let { Places.named(it.value) }.orEmpty()

    /**
     * Whether [name], which stands in [speaker], says where or whose the speaker is and not who: a place ("Peru's
     * government", "Ukraine's President Volodymyr Zelenskyy"), the owner in a possessive ("Kyiv's mayor"), or any
     * name of a speaker called by a common noun ("Odesa officials"). A person's or a body's own name is neither:
     * "Zelenskyy", "the SSA".
     */
    private fun whereOrWhose(speaker: String, name: String): Boolean =
        places(speaker, name).isNotEmpty() ||
            Regex("${whole(name).pattern}['’]s(?![\\p{L}\\d])", RegexOption.IGNORE_CASE).containsMatchIn(speaker) ||
            speaker.trim().trimEnd { !it.isLetterOrDigit() }.substringAfterLast(' ').firstOrNull()?.isLowerCase() == true

    /**
     * Every reason [to] may not take the place of [from] in [field], which reads [was]. The old sentence's numbers
     * and names are facts the checks grounded, so none may go but the name of the [speaker] who did not say it.
     *
     * Of the speaker's name, what says where or whose the speaker is has to stay in the field ([whereOrWhose]):
     * "Peru's government declared an emergency" written again as "An emergency was declared" names no country,
     * and the reader has lost where. A place may stay under any of its names. A name is the speaker's where it
     * stands in the speaker's name as a whole word: "US" is no part of "Russian officials".
     */
    fun faults(
        field: String, from: String, to: String, was: String, speaker: String?,
        sources: List<StorySource>, config: EffectiveConfig, extractor: EntityExtractor,
    ): List<String> {
        val e = ArrayList<String>()
        val numbers = Voice.ungroundedNumbers(from, Voice.sourceValues(listOf(to)))
        if (numbers.isNotEmpty()) e += "It loses these numbers: ${numbers.joinToString(", ")}."
        val spoke = speaker.orEmpty()
        val field2 = was.replace(from, to)
        val (own, others) = Voice.ungroundedEntities(from, listOf(to), extractor).partition { whole(it).containsMatchIn(spoke) }
        if (others.isNotEmpty()) e += "It loses these names: ${others.joinToString(", ")}."
        val gone = Voice.ungroundedEntities(from, listOf(field2), extractor).toSet()
        val named = Places.named(field2)
        val where = own.filter { whereOrWhose(spoke, it) }.filter { name ->
            val ids = places(spoke, name)
            if (ids.isNotEmpty()) !named.containsAll(ids) else name in gone
        }
        if (where.isNotEmpty()) e += "It no longer says where or whose: ${where.joinToString(", ")}."
        // A new sentence may give a report's own words to its outlet by name, and the name of thehindu.com is
        // "The Hindu". A draft's check grounds an outlet's name in its address as the address is spelled, so here
        // the names spelled with "the" are offered beside it. Nothing else of the check is changed.
        val spelled = sources.flatMap { SpeakerJudge.spelledWithThe(it.outlet) }
        val beside = if (spelled.isEmpty()) sources else sources + StorySource(0, "outlets", spelled.joinToString(" "), "TIER_3", null, "", null)
        e += StoryJob.fieldFaults(field, to, field2, was, beside, config, extractor)
        return e
    }

    /**
     * The steps for [rewrites] of [sentences], which are those of [deck] and then of [summary]: each TAKEN, STOOD
     * (the writer returned the sentence as it stands) or REFUSED, with why.
     */
    fun plan(
        deck: String, summary: String, sentences: List<String>, found: List<SpeakerJudge.Finding>, rewrites: List<Rewrite>,
        sources: List<StorySource>, config: EffectiveConfig, extractor: EntityExtractor,
    ): List<Step> {
        val inDeck = SpeakerJudge.sentences(deck, "").size
        return rewrites.sortedBy { it.n }.map { r ->
            val from = sentences[r.n - 1]
            val f = found.first { it.n == r.n }
            val field = if (r.n <= inDeck) "deck" else "summary"
            val was = if (field == "deck") deck else summary
            val step = Step(r.n, field, from, r.text, f.speaker, f.whose, TAKEN)
            val times = was.split(from).size - 1
            when {
                r.text == from -> step.outcome = STOOD
                times != 1 -> { step.outcome = REFUSED; step.why = "The sentence stands $times times in the $field." }
                else -> {
                    val why = faults(field, from, r.text, was, f.speaker, sources, config, extractor).toMutableList()
                    // What someone else said is given to that one. With no speaker it would be the story's own word.
                    if (f.whose == SpeakerJudge.ANOTHERS && SpeakerJudge.sentences(r.text, "").none { SpeakerJudge.givesWords(it) }) {
                        why += "It gives the words to no one, and a SOURCE has someone else say them."
                    }
                    if (why.isNotEmpty()) {
                        step.outcome = REFUSED
                        step.why = why.joinToString(" ")
                    }
                }
            }
            step
        }
    }

    /** The sentences of [found] as steps that change nothing ([LEFT]). */
    fun left(deck: String, sentences: List<String>, found: List<SpeakerJudge.Finding>): List<Step> {
        val inDeck = SpeakerJudge.sentences(deck, "").size
        return found.sortedBy { it.n }.map { f ->
            Step(f.n, if (f.n <= inDeck) "deck" else "summary", sentences[f.n - 1], sentences[f.n - 1], f.speaker, f.whose, LEFT, NO_SOURCE)
        }
    }

    /**
     * Whether a new sentence only gives the old one's words to the report the judge first read them in: the
     * speaker's words are taken out, a report's are put in ("..., the report said."), and nothing else is changed.
     * That is what the judge's first reading asked for and what the engine can check for itself, so a second
     * reading that calls it otherwise does not undo it. On staging the judge called "..., the report said."
     * words found nowhere, of a sentence it had itself just read as the report's own (2026-12-28).
     */
    fun onlyGivenToItsReport(
        step: Step, second: SpeakerJudge.Finding, first: List<SpeakerJudge.Finding>, sentences2: List<String>, sources: List<StorySource>,
    ): Boolean {
        val was = first.firstOrNull { it.n == step.n } ?: return false
        return SpeakerJudge.givenToItsReport(second.speaker, was, sentences2, sources) &&
            SpeakerJudge.swapsOnlyTheSpeaker(step.from, step.speaker, step.to, second.speaker)
    }

    /** [deck] and [summary] with every TAKEN step made. */
    fun made(deck: String, summary: String, steps: List<Step>): Pair<String, String> =
        steps.filter { it.outcome == TAKEN }.fold(deck to summary) { (d, s), step ->
            if (step.field == "deck") d.replace(step.from, step.to) to s else d to s.replace(step.from, step.to)
        }

    /** What is kept of the steps, for the reader of the record. */
    fun detail(steps: List<Step>): String = buildJsonArray {
        steps.forEach { s ->
            add(buildJsonObject {
                put("n", s.n)
                put("field", s.field)
                put("speaker", s.speaker)
                put("whose", s.whose)
                put("from", s.from)
                put("to", s.to)
                put("outcome", s.outcome)
                put("why", s.why)
            })
        }
    }.toString()
}

/**
 * Puts each story written in this run to the judge of who said what and has its faulty sentences written again
 * before anything is published ([SpeakerRepair]). It runs after the story job and has its own time, so the
 * writer's 25 minutes are as they were (U-18).
 *
 * Where `pipeline.speaker_repair_trials_per_run` is set it then tries the same on published stories whose faults
 * the screen has kept, and changes none of them: what it would have done is kept in `story_repair_trial`. New
 * stories are few, and a trial shows today what the writer's model makes of faults that are already read by hand.
 */
class SpeakerRepairJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val fetcher: (EffectiveConfig) -> Fetcher,
) : Job {

    /** What asking the writer's model and then the judge came to. */
    private sealed interface Tried {
        /** A request could not be made: nothing is kept of it and the run asks no more. */
        data object Waits : Tried

        /** Each sentence asked about, TAKEN, STOOD or REFUSED; [note] where an answer could not be used. */
        class Done(val steps: List<SpeakerRepair.Step>, val note: String?, val model: String?) : Tried
    }

    override fun run(context: JobContext): JobResult {
        val store = context.store
        val config = context.config
        val now = context.now()
        if (!SpeakerRepair.on(config)) return JobResult(skipped = "No story's sentences are written again here (pipeline.${SpeakerRepair.KEY}).")
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val trials = SpeakerRepair.trialsPerRun(config)
        // This run's stories: those whose text is of this run's story job or later. An earlier run's story is
        // published already, and changing it would be a correction (DEV-51), which is the owner's.
        val since = store.string("SELECT MAX(started_at) FROM job_run WHERE job = ?", StoryJob.NAME)
            ?: return JobResult(skipped = "The story job has not run.")
        val due = store.query(
            """
            SELECT s.id, s.deck, s.summary FROM story s
            WHERE ${StoryFold.standing("s")}
              AND COALESCE((SELECT MAX(r.replaced_at) FROM story_revision r WHERE r.story_id = s.id AND r.reason LIKE ?), s.published_at) >= ?
              AND NOT EXISTS (SELECT 1 FROM story_repair x WHERE x.story_id = s.id AND x.at >= ?)
            ORDER BY s.published_at, s.id
            """,
            StoryRewrite.REASON + "%", since, since,
        ) { Triple(it.getString(1), it.getString(2), it.getString(3)) }
        if (due.isEmpty() && trials == 0) return JobResult(skipped = NONE_WRITTEN)
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val fetch = fetcher(config)
        val words = SpeakerScreenJob.wordsPerArticle(config)
        val extractor = EntityExtractor.bundled()
        val counts = sortedMapOf(
            "due" to due.size.toLong(), "judged" to 0L, "clean" to 0L, "repaired" to 0L, "sentences" to 0L, "kept" to 0L, "unread" to 0L, "no_source" to 0L,
        )
        var asksNoMore = false

        // The writer's model writes [faults] again, and the judge reads the story as it would be.
        fun attempt(
            deck: String, summary: String, sentences: List<String>, sources: List<StorySource>,
            findings: List<SpeakerJudge.Finding>, faults: List<SpeakerJudge.Finding>,
        ): Tried {
            val asked = faults.map { it.n }.toSet()
            val written = when (val a = client.ask(SpeakerRepair.PROMPT, SpeakerRepair.input(sources, sentences, faults, words)) { SpeakerRepair.read(it, asked) }) {
                is Answer.Ok -> a
                is Answer.Failed -> return if (StoryJob.waitsForTheNextRun(a)) Tried.Waits else Tried.Done(emptyList(), "${SpeakerScreenJob.UNUSABLE}${a.reason}", null)
            }
            val steps = SpeakerRepair.plan(deck, summary, sentences, findings, written.value, sources, config, extractor)
            if (steps.none { it.outcome == SpeakerRepair.TAKEN }) return Tried.Done(steps, null, written.model)
            // The judge once more, of the story as it would read: a new sentence it would not give to its speaker
            // is not taken.
            val (deck2, summary2) = SpeakerRepair.made(deck, summary, steps)
            val sentences2 = SpeakerJudge.sentences(deck2, summary2)
            val second = when (val a = client.ask(SpeakerJudge.PROMPT, SpeakerJudge.input(sources, sentences2, words)) { SpeakerJudge.read(it, sentences2.size) }) {
                is Answer.Ok -> a
                is Answer.Failed -> {
                    if (StoryJob.waitsForTheNextRun(a)) return Tried.Waits
                    steps.filter { it.outcome == SpeakerRepair.TAKEN }.forEach {
                        it.outcome = SpeakerRepair.REFUSED
                        it.why = "The judge gave no answer for the story as it would read."
                    }
                    return Tried.Done(steps, "${SpeakerScreenJob.UNUSABLE}${a.reason}", written.model)
                }
            }
            for (step in steps.filter { it.outcome == SpeakerRepair.TAKEN }) {
                val parts = SpeakerJudge.sentences(step.to, "")
                // Read strictly: a new sentence the judge puts up is not taken, whether or not it holds a word of
                // speech. What is left out of the first reading costs nothing; what is let into this one changes a story.
                // One thing the engine reads for itself: a new sentence that only gives the words to their report.
                val still = second.value.filter { f -> sentences2[f.n - 1] in parts }
                    .filter { !it.sound && !SpeakerJudge.reportsOwn(it, sentences2, sources) }
                    .filterNot { SpeakerRepair.onlyGivenToItsReport(step, it, findings, sentences2, sources) }
                if (still.isNotEmpty()) {
                    step.outcome = SpeakerRepair.REFUSED
                    step.why = "The judge would still not give it to its speaker (${still.joinToString(", ") { "\"${it.whose}\"" }})."
                }
            }
            return Tried.Done(steps, null, written.model)
        }

        for ((story, deck, summary) in due) {
            if (context.expired()) {
                counts["left"] = due.size - counts.getValue("judged") - counts.getValue("unread")
                break
            }
            val sentences = SpeakerJudge.sentences(deck, summary)
            fun record(outcome: String, putUp: Int, steps: List<SpeakerRepair.Step>, note: String?, model: String?) = store.execute(
                "INSERT INTO story_repair (story_id, at, outcome, put_up, repaired, detail, note, judge, prompt, model) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                story, now, outcome, putUp, steps.count { it.outcome == SpeakerRepair.TAKEN }, SpeakerRepair.detail(steps), note?.take(300),
                SpeakerJudge.PROMPT.name, SpeakerRepair.PROMPT.name, model,
            )
            val sources = when (val read = if (sentences.isEmpty()) SpeakerScreenJob.Read.Unread else SpeakerScreenJob.readAgain(store, fetch, story, now)) {
                is SpeakerScreenJob.Read.Apart -> {
                    counts["unread"] = counts.getValue("unread") + 1
                    record(SpeakerRepair.UNREAD, 0, emptyList(), read.note, null)
                    continue
                }
                SpeakerScreenJob.Read.Unread -> {
                    counts["unread"] = counts.getValue("unread") + 1
                    record(SpeakerRepair.UNREAD, 0, emptyList(), SpeakerScreenJob.UNREAD, null)
                    continue
                }
                is SpeakerScreenJob.Read.Sources -> read.list
            }
            // The judge reads the story as the writer left it. A request that could not be made is no answer: no
            // row is kept, the run asks no more, and the story is published as it stands.
            val first = when (val a = client.ask(SpeakerJudge.PROMPT, SpeakerJudge.input(sources, sentences, words)) { SpeakerJudge.read(it, sentences.size) }) {
                is Answer.Ok -> a
                is Answer.Failed -> {
                    if (StoryJob.waitsForTheNextRun(a)) {
                        counts["unanswered"] = 1
                        asksNoMore = true
                        break
                    }
                    counts["kept"] = counts.getValue("kept") + 1
                    record(SpeakerRepair.KEPT, 0, emptyList(), "${SpeakerScreenJob.UNUSABLE}${a.reason}", null)
                    continue
                }
            }
            counts["judged"] = counts.getValue("judged") + 1
            // A sentence that gives no one words ("the government declared an emergency") is not the writer's to
            // write again, whatever the judge made of it: there is no speaker in it to put right.
            val faults = first.value.filter { SpeakerJudge.toRepair(it, sentences, sources) }
            // What the judge said of the draft is kept where the screen keeps its own, so that the story is not put
            // to it a second time and the writer's faults are counted as written.
            if (store.long("SELECT COUNT(*) FROM story_screen WHERE story_id = ? AND judge = ?", story, SpeakerJudge.PROMPT.name) == 0L) {
                SpeakerScreenJob.keep(
                    store, story, SpeakerJudge.PROMPT.name, now, first.model, sentences.size,
                    first.value.count { !it.sound }, SpeakerJudge.kept(first.value, sentences, sources), null,
                )
            }
            // A sentence whose words the judge read in no SOURCE is found, counted and left: there is no one to give
            // the words to, and this step takes no claim out of a story.
            val left = SpeakerRepair.left(deck, sentences, first.value.filter { SpeakerJudge.reading(it, sentences, sources) == SpeakerJudge.Reading.NO_SOURCE })
            val found = faults.size + left.size
            counts["no_source"] = counts.getValue("no_source") + left.size
            if (faults.isEmpty()) {
                if (left.isEmpty()) {
                    counts["clean"] = counts.getValue("clean") + 1
                    record(SpeakerRepair.CLEAN, 0, emptyList(), null, first.model)
                } else {
                    counts["kept"] = counts.getValue("kept") + 1
                    record(SpeakerRepair.KEPT, found, left, null, first.model)
                }
                continue
            }
            val tried = when (val t = attempt(deck, summary, sentences, sources, first.value, faults)) {
                Tried.Waits -> {
                    counts["unanswered"] = 1
                    asksNoMore = true
                    break
                }
                is Tried.Done -> t
            }
            val taken = tried.steps.filter { it.outcome == SpeakerRepair.TAKEN }
            if (taken.isEmpty()) {
                counts["kept"] = counts.getValue("kept") + 1
                record(SpeakerRepair.KEPT, found, tried.steps + left, tried.note, tried.model)
                continue
            }
            val (deck3, summary3) = SpeakerRepair.made(deck, summary, tried.steps)
            store.transaction {
                StoryRewrite.keep(store, story, now, "${SpeakerRepair.REASON}: ${taken.size} of its ${sentences.size} sentences.")
                store.execute("UPDATE story SET deck = ?, summary = ?, updated_at = ?, version = version + 1 WHERE id = ?", deck3, summary3, now, story)
                taken.forEach { step ->
                    store.execute(
                        "INSERT INTO tag_event (story_id, field, old_value, new_value, reason, evidence, actor, created_at) VALUES (?, ?, ?, ?, ?, '[]', 'ENGINE', ?)",
                        story, step.field, step.from, step.to, "Who said what: the judge read these words as \"${step.whose}\" (DEV-56).", now,
                    )
                }
                record(SpeakerRepair.REPAIRED, found, tried.steps + left, null, tried.model)
            }
            counts["repaired"] = counts.getValue("repaired") + 1
            counts["sentences"] = counts.getValue("sentences") + taken.size
            context.log("speaker_repair: $story has ${taken.size} of its ${sentences.size} sentences written again before it is published (who said what).")
        }

        // The trial: the same on published stories whose faults the screen kept. Nothing of theirs is changed.
        var tried = 0
        if (trials > 0 && !asksNoMore) {
            val candidates = store.query(
                """
                SELECT s.id, s.deck, s.summary, x.findings FROM story s JOIN story_screen x ON x.story_id = s.id AND x.judge = ?
                WHERE ${StoryFold.standing("s")} AND x.put_up > 0
                  AND NOT EXISTS (SELECT 1 FROM story_repair r WHERE r.story_id = s.id)
                  AND NOT EXISTS (SELECT 1 FROM story_repair_trial t WHERE t.story_id = s.id AND t.prompt = ?)
                ORDER BY x.at DESC, s.id
                """,
                SpeakerJudge.PROMPT.name, SpeakerRepair.PROMPT.name,
            ) { r -> (1..4).map { r.getString(it) } }
            for ((story, deck, summary, kept) in candidates) {
                if (tried == trials || context.expired()) break
                val sentences = SpeakerJudge.sentences(deck, summary)
                // What the judge said is of the text it read. Only a story with a sentence a repair could take up is
                // tried, by what was kept: no page is fetched for any other.
                val findings = SpeakerRepair.kept(kept, sentences) ?: continue
                if (findings.none { !it.sound && it.whose != "nowhere" && !it.words.isNullOrBlank() && SpeakerJudge.givesWords(sentences[it.n - 1]) }) continue
                fun record(outcome: String, putUp: Int, steps: List<SpeakerRepair.Step>, note: String?, model: String?) = store.execute(
                    "INSERT INTO story_repair_trial (story_id, at, outcome, put_up, repaired, detail, note, judge, prompt, model) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    story, now, outcome, putUp, steps.count { it.outcome == SpeakerRepair.TAKEN }, SpeakerRepair.detail(steps), note?.take(300),
                    SpeakerJudge.PROMPT.name, SpeakerRepair.PROMPT.name, model,
                )
                tried++
                val sources = when (val read = SpeakerScreenJob.readAgain(store, fetch, story, now)) {
                    is SpeakerScreenJob.Read.Apart -> {
                        record(SpeakerRepair.UNREAD, 0, emptyList(), read.note, null)
                        continue
                    }
                    SpeakerScreenJob.Read.Unread -> {
                        record(SpeakerRepair.UNREAD, 0, emptyList(), SpeakerScreenJob.UNREAD, null)
                        continue
                    }
                    is SpeakerScreenJob.Read.Sources -> read.list
                }
                val faults = findings.filter { SpeakerJudge.toRepair(it, sentences, sources) }
                val left = SpeakerRepair.left(deck, sentences, findings.filter { SpeakerJudge.reading(it, sentences, sources) == SpeakerJudge.Reading.NO_SOURCE })
                if (faults.isEmpty()) {
                    record(SpeakerRepair.WOULD_KEEP, left.size, left, SpeakerRepair.NOTHING_TO_TRY, null)
                    continue
                }
                val done = when (val t = attempt(deck, summary, sentences, sources, findings, faults)) {
                    Tried.Waits -> {
                        // Nothing is kept of a trial whose request could not be made: the story is tried at a later run.
                        counts["unanswered"] = 1
                        tried--
                        break
                    }
                    is Tried.Done -> t
                }
                val taken = done.steps.count { it.outcome == SpeakerRepair.TAKEN }
                record(if (taken > 0) SpeakerRepair.WOULD_REPAIR else SpeakerRepair.WOULD_KEEP, faults.size + left.size, done.steps + left, done.note, done.model)
                counts["would_repair"] = (counts["would_repair"] ?: 0L) + (if (taken > 0) 1 else 0)
                counts["trial_sentences"] = (counts["trial_sentences"] ?: 0L) + taken
                context.log("speaker_repair: tried on $story, published already: $taken of the ${faults.size} sentences asked about would be written again. Nothing of it was changed.")
            }
            counts["trials"] = tried.toLong()
        }
        if (due.isEmpty() && tried == 0 && counts["unanswered"] == null) return JobResult(skipped = NONE_WRITTEN)
        counts["requests"] = client.requests
        return JobResult(counts)
    }

    companion object {
        const val NAME = "speaker_repair"
        val TIMEOUT: Duration = Duration.ofMinutes(12)
        const val NONE_WRITTEN = "No story was written in this run."
    }
}

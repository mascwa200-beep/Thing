package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * A judge of who said what, measured as a candidate that refuses nothing (U-43, DEV-52).
 *
 * §9.8's checks ground a draft's numbers and names. None reads who said what, so a sentence can pass with every
 * name and number in the sources and still be false. On 2026-12-27 production published "Minister A told
 * parliament that B began a hunger strike", made of the head of one source sentence and the body of another; and,
 * in another story, "the prime minister said" before a sentence the source states in its own voice, right after
 * his quotation ends. Of 14 stories read by hand that day, three had such a sentence. A count of shared words
 * (`tools/worldstate/attribution_screen.py`) found the first and missed the second: standing beside a name is not
 * being said by it. It also put up sentences that were sound, where a source marks a speaker's words only with
 * "he said".
 *
 * So the candidate is a question to the fast model: for each sentence of a story's deck and summary, whose words
 * are these in the sources? [SpeakerScreenJob] puts a few standing stories a run to it, where
 * `pipeline.speaker_screen_per_run` says how many, and keeps each answer in `story_screen`. It changes no story,
 * holds nothing and refuses nothing. A published story is a draft that passed every check, so what the judge puts
 * up among them is what such a check would have refused. Whether one ever refuses a draft is the owner's word,
 * after the findings have been read by hand against the sources.
 */
object SpeakerJudge {
    const val KEY = "speaker_screen_per_run"

    /** How many stories a run may put to the judge. */
    val PER_RUN = 0..12

    /** How long after it was published a story may still be put to it. */
    val WINDOW: Duration = Duration.ofDays(7)

    /** What the judge may call a sentence. The first two are sound; a check would refuse the other three. */
    val WHOSE = listOf("none", "theirs", "the report's", "another's", "nowhere")
    private val SOUND = setOf("none", "theirs")

    /**
     * The first wording, kept as what was tried. Of the first four stories it was asked about on staging
     * (2026-12-27) it answered three as meant and put up eight of the fourth's ten sentences as "the report's",
     * none of which says that anyone said anything: where a sentence has no speaker and the source states it in
     * its own voice, both "none" and "the report's" can be read into this text.
     */
    val PROMPT_V1 = Prompt(
        id = "speaker", version = 1, tier = Tier.FAST, maxTokens = 3000, reasoning = "low",
        task = """
            TASK
            SENTENCES are the sentences of a news summary that was written from SOURCES. Some of them say that a
            person or a body said, told, announced, reported or called something. For each sentence, find where
            SOURCES hold what it says and decide whose words those are there.
            "none": the sentence does not say that anyone said anything.
            "theirs": a SOURCE has that same speaker say that same thing: inside a quotation of theirs, or in a
            sentence the SOURCE gives to them by name, by "he said" or "she said", or by "according to". A
            sentence that gives something to an outlet itself is "theirs" where that outlet's SOURCE states it.
            "the report's": the SOURCE states it in its own voice and gives it to no one. This is so also where it
            stands right before or right after a quotation of the speaker's.
            "another's": the SOURCE gives it to someone else.
            "nowhere": SOURCES do not hold what the sentence has the speaker say.
            OUTPUT
            {"sentences": [{"n": the sentence's number, "whose": "none" or "theirs" or "the report's" or
            "another's" or "nowhere", "source": the number of the SOURCE you read it in or null, "words": up to
            25 words of that SOURCE, word for word, or null}]}
            Give one entry for every sentence of SENTENCES, in their order.
        """.trimIndent(),
    )

    /**
     * The second wording: the judge first reads each sentence alone and names its speaker, and only a sentence
     * with a speaker is looked for in the sources. [read] holds it to that: no speaker and "none" go together.
     */
    val PROMPT = Prompt(
        // The first wording's four answers took 3,701 to 8,072 tokens of the 9,000 a request of 3,000 is given.
        id = "speaker", version = 2, tier = Tier.FAST, maxTokens = 5000, reasoning = "low",
        task = """
            TASK
            SENTENCES are the sentences of a news summary that was written from SOURCES. Take them one at a time,
            in two steps.
            STEP 1. Read the sentence alone, without SOURCES. Does it say that a person or a body said, told,
            announced, reported, warned, claimed or called for something, or give something as "according to"
            them? If it does, "speaker" is that person or body, named as the sentence names them. If it does not,
            "speaker" is null and "whose" is "none", whatever SOURCES hold: a sentence that only states what
            happened, what a law or a decree holds, or what someone did has no speaker.
            STEP 2. Only for a sentence that has a speaker. Find where SOURCES hold what the sentence has the
            speaker say, and decide whose words those are there.
            "theirs": a SOURCE has that same speaker say that same thing: inside a quotation of theirs, or in a
            sentence the SOURCE gives to them by name, by "he said" or "she said", or by "according to". A
            sentence that gives something to an outlet itself is "theirs" where that outlet's SOURCE states it.
            "the report's": the SOURCE states it in its own voice and gives it to no one. This is so also where it
            stands right before or right after a quotation of the speaker's.
            "another's": the SOURCE gives it to someone else.
            "nowhere": SOURCES do not hold what the sentence has the speaker say.
            OUTPUT
            {"sentences": [{"n": the sentence's number, "speaker": the speaker or null, "whose": "none" or
            "theirs" or "the report's" or "another's" or "nowhere", "source": the number of the SOURCE you read it
            in or null, "words": up to 25 words of that SOURCE, word for word, or null}]}
            Give one entry for every sentence of SENTENCES, in their order.
        """.trimIndent(),
    )

    /**
     * What the judge says of sentence [n]: who the sentence has speaking ([speaker]; null where no one),
     * [whose] its words are in the sources, and the [words] of SOURCE [source] it read.
     */
    class Finding(val n: Int, val speaker: String?, val whose: String, val source: Int?, val words: String?) {
        val sound: Boolean get() = whose in SOUND
    }

    /**
     * A sentence made to be wrong, to measure what the judge catches: a sentence of the story that names no speaker,
     * given to a speaker another of its sentences names ("…, the ministry said."). It takes the place of sentence
     * [index] in what the judge is asked, and nowhere else: no story holds it and nothing publishes it.
     *
     * The two faults production published on 2026-12-27 were of this make: something the source states in its own
     * voice, given to a speaker the source does have speaking. A story with no such sentence, or that names no
     * speaker in a form read here, gets none. A plant can be true by chance, where the source does give that
     * sentence to that speaker; so a plant the judge lets pass is read by hand before it counts as a miss.
     */
    class Plant(val index: Int, val sentence: String, val speaker: String)

    private val SAYS = Regex(
        "\\b(said|says|say|saying|told|tells|according to|announced|reported|reports|warned|claimed|claims|claiming|called|stated|added|" +
            "adding|urged|described|confirmed|criticised|criticized|condemned|noted|argued|vowed|pledged|accused|denied|asked|cited|" +
            "estimated|predicted|expects|expected|advised|blamed|declared|alleged|insisted|acknowledged|admitted|cautioned|" +
            "demanded|welcomed|rejected|dismissed|stressed|explained|suggested|believed|reportedly)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val TAIL = Regex(", ([^,;:“”\"]{3,60}) (?:said|says|reported)\\.$")
    private val HEAD = Regex("^([A-Z][^,;:“”\"]{1,60}?) (?:said|says|told)\\b")
    private val PRONOUNS = setOf("it", "he", "she", "they", "we", "i", "who", "this", "that", "one")
    private val AN_OUTLET = setOf("outlet", "report", "newspaper", "paper", "agency", "source", "broadcaster", "magazine", "station", "site")

    /**
     * The plant for a story's [sentences], or null where they offer no speaker or no sentence without one.
     *
     * A plant is never given to one of the story's [outlets] (their addresses), nor to "the outlet" or "the
     * report". What a source states itself may rightly be given to it, so such a plant is true: of the first
     * fifteen plants the three the judge let pass were of that make, and they measured nothing.
     */
    fun plant(sentences: List<String>, outlets: List<String> = emptyList()): Plant? {
        fun squeezed(s: String) = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
        val sites = outlets.map(::squeezed)
        fun anOutlet(speaker: String): Boolean {
            val words = speaker.lowercase(Locale.ROOT).removePrefix("the ").trim()
            val name = squeezed(words)
            return words.split(' ').last() in AN_OUTLET || (name.length >= 3 && sites.any { name in it })
        }
        val speaker = sentences.asSequence()
            .mapNotNull { s -> (TAIL.find(s) ?: HEAD.find(s))?.groupValues?.get(1)?.trim() }
            .firstOrNull { it.lowercase(Locale.ROOT) !in PRONOUNS && it.split(' ').size <= 8 && !anOutlet(it) } ?: return null
        val name = speaker.split(' ').last().lowercase(Locale.ROOT)
        val index = sentences.indices.lastOrNull { i ->
            val s = sentences[i]
            s.endsWith(".") && !SAYS.containsMatchIn(s) && s.none { it in "\"“”" } && wordCount(s) >= 8 && name !in s.lowercase(Locale.ROOT)
        } ?: return null
        val who = if (speaker.startsWith("The ")) "the " + speaker.drop(4) else speaker
        return Plant(index, sentences[index].dropLast(1) + ", $who said.", speaker)
    }

    const val REDRAFT_KEY = "speaker_redraft_per_run"

    /** How many stories a run may draft again. A draft takes minutes. */
    val REDRAFTS_PER_RUN = 0..4

    /** `pipeline.speaker_redraft_per_run`, read strictly. Where it is not set no story is drafted again. */
    fun redraftsPerRun(config: EffectiveConfig): Int {
        val e = config.at("pipeline", REDRAFT_KEY) ?: return 0
        val n = (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        if (n == null || n !in REDRAFTS_PER_RUN) {
            throw ConfigError("pipeline.$REDRAFT_KEY must be a whole number from ${REDRAFTS_PER_RUN.first} to ${REDRAFTS_PER_RUN.last}, not $e.")
        }
        return n
    }

    /** The name a row is kept under where it is of a story drafted again with [storyPrompt], and not of the story as published. */
    fun redraftOf(storyPrompt: Prompt): String = "${PROMPT.name} redraft ${storyPrompt.name}"

    /** `pipeline.speaker_screen_per_run`, read strictly. Where it is not set the judge is asked nothing. */
    fun perRun(config: EffectiveConfig): Int {
        val e = config.at("pipeline", KEY) ?: return 0
        val n = (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        if (n == null || n !in PER_RUN) {
            throw ConfigError("pipeline.$KEY must be a whole number from ${PER_RUN.first} to ${PER_RUN.last}, not $e.")
        }
        return n
    }

    private val SHORT = Regex("\\b(Dec|Jan|Feb|Mar|Apr|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Mr|Mrs|Ms|Dr|Gen|Col|Lt|St|Rs|No|Gov|Sen|Rep|Inc|Ltd|Co|vs|U\\.S|U\\.K|U\\.N)\\.")
    private val END = Regex("(?<=[.!?”\"])\\s+(?=[A-Z0-9“\"])")

    /** The sentences of a deck and a summary, whole: "Dec. 18" and "Gov. Smith" end none. */
    fun sentences(deck: String, summary: String): List<String> = listOf(deck, summary).flatMap { text ->
        SHORT.replace(text.trim()) { it.value.replace('.', '\u0000') }.split(END).map { it.replace('\u0000', '.').trim() }.filter { it.isNotEmpty() }
    }

    fun input(sources: List<StorySource>, sentences: List<String>, wordsPerArticle: Int): String = buildJsonObject {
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
        put("SENTENCES", buildJsonArray { sentences.forEachIndexed { i, t -> add(buildJsonObject { put("n", i + 1); put("text", t) }) } })
    }.toString()

    /** The judge's answer for [count] sentences: one entry each, in order, or it is no answer. */
    fun read(o: JsonObject, count: Int): Checked<List<Finding>> {
        val list = o["sentences"] as? JsonArray ?: return Checked.fail("sentences must be a list.")
        val out = ArrayList<Finding>()
        for (item in list) {
            val e = item as? JsonObject ?: return Checked.fail("each entry of sentences must be an object.")
            val n = (e["n"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return Checked.fail("an entry has no number n.")
            val whose = (e["whose"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return Checked.fail("entry $n has no whose.")
            if (whose !in WHOSE) return Checked.fail("entry $n: whose must be one of ${WHOSE.joinToString(", ") { "\"$it\"" }}.")
            val speaker = (e["speaker"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
            // Step 1 decides: a sentence with no speaker is "none", and no other is.
            if (speaker == null && whose != "none") return Checked.fail("entry $n: a sentence with no speaker is \"none\". Name the speaker the sentence gives, or say \"none\".")
            if (speaker != null && whose == "none") return Checked.fail("entry $n: \"none\" is for a sentence with no speaker. This one has a speaker: say whose its words are in SOURCES.")
            val source = (e["source"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            val words = (e["words"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
            out += Finding(n, speaker, whose, source, words)
        }
        if (out.map { it.n } != (1..count).toList()) return Checked.fail("There must be one entry for each of the $count sentences, in their order.")
        return Checked.ok(out)
    }

    private fun plain(s: String) = s.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** Whether [words] stand in [source]'s own words, letter case, marks and spacing aside. */
    fun stands(source: StorySource?, words: String?): Boolean =
        source != null && !words.isNullOrBlank() && source.own.any { plain(words) in plain(it) }

    /**
     * What is kept of an answer: each sentence a check would refuse, with what the judge read; and, where one was
     * planted, what the judge said of the [plant], marked as one and never counted among the story's own.
     */
    fun kept(findings: List<Finding>, sentences: List<String>, sources: List<StorySource>, plant: Plant? = null): String = buildJsonArray {
        fun entry(f: Finding, planted: Boolean) = buildJsonObject {
            if (planted) put("plant", true)
            put("n", f.n)
            put("sentence", sentences[f.n - 1])
            if (planted) put("given_to", plant!!.speaker)
            put("speaker", f.speaker)
            put("whose", f.whose)
            put("source", f.source)
            put("words", f.words)
            put("stands", stands(sources.firstOrNull { it.index == f.source }, f.words))
            if (planted) put("caught", !f.sound)
        }
        findings.filter { !it.sound && it.n != plant?.index?.plus(1) }.forEach { add(entry(it, planted = false)) }
        findings.firstOrNull { it.n == plant?.index?.plus(1) }?.let { add(entry(it, planted = true)) }
    }.toString()
}

/**
 * Puts standing stories to [SpeakerJudge], a few a run, and keeps what it says (U-43, DEV-52). It changes nothing
 * else: no story, no hold, no count that anything reads.
 *
 * A story is put to it once for each version of the judge's prompt. The articles it was written from are read
 * again ([writtenFrom]), so that the judge is shown what the writer was shown: of the standing stories of a week,
 * one in six has gained reports since, and the three articles chosen among them today are others (measured
 * 2026-12-27: 8 of 54 on staging, 13 of 70 in production). A page can also give less at a later fetch than it gave
 * the writer. A story whose sources read otherwise now is set apart with a note and not put to the judge: what the
 * judge would say of it says nothing of the writer. A story no model answered for is not kept: it waits for a
 * later run.
 */
class SpeakerScreenJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val fetcher: (EffectiveConfig) -> Fetcher,
) : Job {

    override fun run(context: JobContext): JobResult {
        val store = context.store
        val config = context.config
        val now = context.now()
        val perRun = SpeakerJudge.perRun(config)
        if (perRun == 0) return JobResult(skipped = "The judge of who said what is asked nothing here (pipeline.${SpeakerJudge.KEY}).")
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val dropped = dropUnread(store, SpeakerJudge.PROMPT.name)
        if (dropped > 0) context.log("speaker_screen: $dropped rows that recorded no reading of their story are dropped; the stories are due again.")
        val due = store.query(
            """
            SELECT s.id, s.deck, s.summary FROM story s
            WHERE ${StoryFold.standing("s")} AND s.published_at >= ?
              AND NOT EXISTS (SELECT 1 FROM story_screen x WHERE x.story_id = s.id AND x.judge = ?)
            ORDER BY s.published_at DESC, s.id LIMIT ?
            """,
            now.minus(SpeakerJudge.WINDOW), SpeakerJudge.PROMPT.name, perRun,
        ) { Triple(it.getString(1), it.getString(2), it.getString(3)) }
        if (due.isEmpty()) return JobResult(skipped = "No story waits for the judge of who said what.")
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val fetch = fetcher(config)
        val words = wordsPerArticle(config)
        val counts = sortedMapOf("due" to due.size.toLong(), "answered" to 0L, "unread" to 0L, "apart" to 0L, "put_up" to 0L, "planted" to 0L, "caught" to 0L)
        if (dropped > 0) counts["dropped"] = dropped.toLong()
        for ((story, deck, summary) in due) {
            if (context.expired()) break
            val sentences = SpeakerJudge.sentences(deck, summary)
            fun keep(model: String?, putUp: Int?, findings: String, note: String?) = keep(store, story, SpeakerJudge.PROMPT.name, now, model, sentences.size, putUp, findings, note)
            val sources = when (val read = if (sentences.isEmpty()) Read.Unread else readAgain(store, fetch, story, now)) {
                is Read.Apart -> {
                    counts["apart"] = counts.getValue("apart") + 1
                    keep(null, null, "[]", read.note)
                    continue
                }
                Read.Unread -> {
                    counts["unread"] = counts.getValue("unread") + 1
                    keep(null, null, "[]", UNREAD)
                    continue
                }
                is Read.Sources -> read.list
            }
            when (val j = judge(client, sources, sentences, words)) {
                is Judged.Ok -> {
                    counts["answered"] = counts.getValue("answered") + 1
                    counts["put_up"] = counts.getValue("put_up") + j.putUp
                    if (j.planted) counts["planted"] = counts.getValue("planted") + 1
                    if (j.caught) counts["caught"] = counts.getValue("caught") + 1
                    keep(j.model, j.putUp, j.findings, null)
                    if (j.putUp > 0) context.log("speaker_screen: $story has ${j.putUp} of ${sentences.size} sentences the judge would not give to their speaker.")
                }
                Judged.NoAnswer -> {
                    counts["unanswered"] = 1
                    break
                }
                is Judged.Unusable -> keep(null, null, "[]", "$UNUSABLE${j.why}".take(300))
            }
        }
        counts["requests"] = client.requests
        return JobResult(counts)
    }

    /** What reading a story's sources again came to. */
    internal sealed interface Read {
        class Sources(val list: List<StorySource>) : Read

        /** Why what the judge would say of it says nothing of the writer. */
        class Apart(val note: String) : Read
        data object Unread : Read
    }

    /** What putting sentences to the judge came to. */
    internal sealed interface Judged {
        class Ok(val model: String, val putUp: Int, val findings: String, val planted: Boolean, val caught: Boolean) : Judged
        data object NoAnswer : Judged
        class Unusable(val why: String) : Judged
    }

    companion object {
        const val NAME = "speaker_screen"
        val TIMEOUT: Duration = Duration.ofMinutes(8)

        /** A source reads shorter now where it gives under four fifths of the words it gave the writer. */
        val SHORTER = 4 to 5

        const val UNREAD = "None of its sources could be read."
        const val LANGUAGE = "One of the articles it was written from is in another language."

        /** How a row's note begins where the judge's answer, or the writer's draft, could not be used. */
        const val UNUSABLE = "No usable answer: "
        const val NO_DRAFT = "No draft passed the checks: "

        /**
         * Drops the rows under [judge] that record no reading of their story, so that the story is due again, and
         * returns how many. A fix forward of 2026-12-27, when staging ran at the day's ceiling of requests and
         * showed two faults in what had been kept:
         * - a request that was never made, kept as an answer or a draft that could not be used;
         * - a story written from two addresses of one outlet, set apart as if one of its articles were in another
         *   language (see [readAgain]).
         * A row the judge's own failure left stays, and so does a story with an article in another language.
         * And a third kind, found on 2026-12-28: a row made beside other pages than the story was written from.
         */
        internal fun dropUnread(store: Store, judge: String): Int {
            val rows = store.query("SELECT story_id, note FROM story_screen WHERE judge = ? AND put_up IS NULL AND note IS NOT NULL", judge) { it.getString(1) to it.getString(2) }
            val unread = rows.filter { (story, note) ->
                listOf(UNUSABLE, NO_DRAFT).any { note.startsWith(it) && GateJob.endsTheRun(note.removePrefix(it)) } ||
                    note == LANGUAGE && writtenFrom(store, story).let { then -> then.isNotEmpty() && Fetcher.chooseAmong(store, then.keys.toList(), then.size, everyArticle = true).size == then.size }
            }
            // A row made beside pages the story was not written from says nothing of the story ([writtenFrom], as it
            // read until 2026-12-28). The job's own fetch is recorded at the row's instant, so the pages it showed are
            // on record. A page fewer is no fault: a copy of one already read is passed over and not recorded (DEV-54).
            val beside = store.query("SELECT story_id, at FROM story_screen WHERE judge = ?", judge) { it.getString(1) to it.getString(2) }.filter { (story, at) ->
                val then = writtenFrom(store, story).keys
                store.query(
                    "SELECT f.article_id FROM source_fetch f JOIN story_source ss ON ss.source_article_id = f.article_id WHERE ss.story_id = ? AND f.fetched_at = ?",
                    story, at,
                ) { it.getString(1) }.any { it !in then }
            }
            val drop = (unread.map { it.first } + beside.map { it.first }).distinct()
            drop.forEach { story -> store.execute("DELETE FROM story_screen WHERE story_id = ? AND judge = ?", story, judge) }
            return drop.size
        }

        internal fun wordsPerArticle(config: EffectiveConfig): Int =
            (config.at("pipeline", "prompt_words_per_article") as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 } ?: 2000

        internal fun keep(store: Store, story: String, judge: String, now: Instant, model: String?, sentences: Int, putUp: Int?, findings: String, note: String?) =
            store.execute(
                "INSERT INTO story_screen (story_id, at, judge, model, sentences, put_up, findings, note) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                story, now, judge, model, sentences, putUp, findings, note,
            )

        /** The articles [story] was written from, read again; or why it is set apart. */
        internal fun readAgain(store: Store, fetch: Fetcher, story: String, now: Instant): Read {
            val then = writtenFrom(store, story)
            if (then.isEmpty()) return Read.Apart("The articles it was written from are not on record.")
            // Every one of them, two of one outlet too: the choice was made when the story was written. Today's
            // choice takes one article an outlet and reads the BBC's two addresses as one (DEV-54), and on
            // 2026-12-27 a story written from both was set apart as if one of its articles could not be shown.
            val chosen = Fetcher.chooseAmong(store, then.keys.toList(), then.size, everyArticle = true)
            // An article the judge cannot be shown as the writer was: one in another language.
            if (chosen.size < then.size) return Read.Apart(LANGUAGE)
            val sources = StoryJob.fetched(store, fetch, chosen, now)
            if (sources.none { it.text != null }) return Read.Unread
            val shorter = sources.mapNotNull { s ->
                val before = then[s.articleId] ?: 0L
                val words = s.text?.let(::wordCount) ?: 0
                if (words * SHORTER.second < before * SHORTER.first) "${s.outlet} gave $words words, $before then" else null
            }
            if (shorter.isNotEmpty()) return Read.Apart("A source reads shorter now than when the story was written: ${shorter.joinToString("; ")}.".take(300))
            return Read.Sources(sources)
        }

        /**
         * Puts [sentences] to the judge with one of them made to be wrong, so that what the judge catches is measured
         * with what it puts up. Where no model answered at all there is no answer to keep, and the run should ask no
         * more: a service that is down would be asked six times a story. So too where no request could be made:
         * on 2026-12-27 the day's ceiling of requests was kept as an answer that could not be used, for four
         * stories, and a story with a row is not asked about again ([StoryJob.waitsForTheNextRun]). An answer
         * that could not be read twice is the judge's own failure with these sentences.
         */
        internal fun judge(client: ModelClient, sources: List<StorySource>, sentences: List<String>, words: Int): Judged {
            val plant = SpeakerJudge.plant(sentences, sources.map { it.outlet })
            val asked = if (plant == null) sentences else sentences.toMutableList().also { it[plant.index] = plant.sentence }
            return when (val a = client.ask(SpeakerJudge.PROMPT, SpeakerJudge.input(sources, asked, words)) { SpeakerJudge.read(it, asked.size) }) {
                is Answer.Ok -> Judged.Ok(
                    a.model, a.value.count { !it.sound && it.n != plant?.index?.plus(1) }, SpeakerJudge.kept(a.value, asked, sources, plant),
                    planted = plant != null, caught = plant != null && a.value.any { it.n == plant.index + 1 && !it.sound },
                )
                is Answer.Failed -> if (StoryJob.waitsForTheNextRun(a)) Judged.NoAnswer else Judged.Unusable(a.reason)
            }
        }

        /**
         * The articles a story's text was written from, each with the words its page gave then (0 where it gave no
         * text): those of its sources that were fetched at the instant the text was written. That instant is the
         * story's publication, or its latest re-write (§9.3 step 4). Every fetch for one draft is recorded at one
         * instant, the draft's own.
         *
         * Until 2026-12-28 it was the latest fetch not later than the story's last change. But a re-write that is
         * tried and refused fetches newer reports and changes no text, and a cluster that joins moves the story's
         * last change past that fetch. A story of 24 Dec was put to the judge beside the pages of such a try, and
         * four of its sentences were found in none of them. A correction on the owner's word (U-42) reads pages
         * as well and writes no text from them.
         */
        internal fun writtenFrom(store: Store, story: String): Map<String, Long> {
            val at = store.query(
                """
                SELECT COALESCE((SELECT MAX(r.replaced_at) FROM story_revision r WHERE r.story_id = s.id AND r.reason LIKE ?), s.published_at)
                FROM story s WHERE s.id = ?
                """,
                StoryRewrite.REASON + "%", story,
            ) { it.getString(1) }.singleOrNull() ?: return emptyMap()
            return store.query(
                """
                SELECT f.article_id, CASE WHEN f.outcome = 'TEXT' THEN f.words ELSE 0 END FROM source_fetch f
                JOIN story_source ss ON ss.source_article_id = f.article_id WHERE ss.story_id = ? AND f.fetched_at = ?
                """,
                story, at,
            ) { it.getString(1) to it.getLong(2) }.toMap()
        }
    }
}

/**
 * Drafts a judged story again with the deployed story prompt, from the articles it was written from, and puts the
 * draft to the judge (DEV-53). It measures what a story prompt changes in who said what on the same stories and the
 * same sources: the judge's count for the story as published stands beside its count for the draft.
 *
 * The request is the writer's own ([StoryJob.asking]) and the answer is read by the story job's reader with its one
 * retry, so the draft is one that passed every check. No storyline and no earlier story is offered: who said what
 * does not turn on them. The draft is not kept and not published, and no story is changed: the row holds what the
 * judge put up of it, under a name of its own ([SpeakerJudge.redraftOf]). Only a story the judge has read as
 * published is drafted again, the ones it put most up for first, and never one written with the deployed prompt.
 */
class SpeakerRedraftJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val fetcher: (EffectiveConfig) -> Fetcher,
) : Job {

    override fun run(context: JobContext): JobResult {
        val store = context.store
        val config = context.config
        val now = context.now()
        val perRun = SpeakerJudge.redraftsPerRun(config)
        if (perRun == 0) return JobResult(skipped = "No story is drafted again here (pipeline.${SpeakerJudge.REDRAFT_KEY}).")
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val storyPrompt = StoryJob.prompt(config)
        val label = SpeakerJudge.redraftOf(storyPrompt)
        val dropped = SpeakerScreenJob.dropUnread(store, label)
        if (dropped > 0) context.log("speaker_redraft: $dropped rows that recorded no draft of their story are dropped; the stories are due again.")
        val due = store.query(
            """
            SELECT s.id FROM story s JOIN story_screen own ON own.story_id = s.id AND own.judge = ? AND own.put_up IS NOT NULL
            WHERE ${StoryFold.standing("s")} AND s.published_at >= ? AND s.prompt <> ?
              AND NOT EXISTS (SELECT 1 FROM story_screen x WHERE x.story_id = s.id AND x.judge = ?)
            ORDER BY own.put_up DESC, s.published_at DESC, s.id LIMIT ?
            """,
            SpeakerJudge.PROMPT.name, now.minus(SpeakerJudge.WINDOW), storyPrompt.name, label, perRun,
        ) { it.getString(1) }
        if (due.isEmpty()) return JobResult(skipped = "No story waits to be drafted again.")
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val fetch = fetcher(config)
        val extractor = EntityExtractor.bundled()
        val words = SpeakerScreenJob.wordsPerArticle(config)
        val counts = sortedMapOf(
            "due" to due.size.toLong(), "drafted" to 0L, "refused" to 0L, "answered" to 0L, "unread" to 0L, "apart" to 0L,
            "put_up" to 0L, "planted" to 0L, "caught" to 0L,
        )
        if (dropped > 0) counts["dropped"] = dropped.toLong()
        for (story in due) {
            if (context.expired()) break
            fun keep(model: String?, sentences: Int, putUp: Int?, findings: String, note: String?) =
                SpeakerScreenJob.keep(store, story, label, now, model, sentences, putUp, findings, note)
            val sources = when (val read = SpeakerScreenJob.readAgain(store, fetch, story, now)) {
                is SpeakerScreenJob.Read.Apart -> {
                    counts["apart"] = counts.getValue("apart") + 1
                    keep(null, 0, null, "[]", read.note)
                    continue
                }
                SpeakerScreenJob.Read.Unread -> {
                    counts["unread"] = counts.getValue("unread") + 1
                    keep(null, 0, null, "[]", SpeakerScreenJob.UNREAD)
                    continue
                }
                is SpeakerScreenJob.Read.Sources -> read.list
            }
            val (input, reading) = StoryJob.asking(sources, emptyList(), emptyList(), config, extractor, null, storyPrompt)
            val draft = when (val a = client.askCounted(storyPrompt, input) { o, attempt -> StoryJob.read(o, reading, dropOptional = attempt >= 2) }) {
                is Answer.Ok -> a.value
                is Answer.Failed -> {
                    // No model answered, or no request could be made: the day's ceiling stops a retry as it
                    // stops a first request. That is no draft the checks refused, and the story waits.
                    if (StoryJob.waitsForTheNextRun(a)) {
                        counts["unanswered"] = 1
                        break
                    }
                    // A draft the checks refuse twice would not have been published: there is nothing of it to judge.
                    counts["refused"] = counts.getValue("refused") + 1
                    keep(null, 0, null, "[]", "${SpeakerScreenJob.NO_DRAFT}${a.reason}".take(300))
                    continue
                }
            }
            counts["drafted"] = counts.getValue("drafted") + 1
            val sentences = SpeakerJudge.sentences(draft.deck, draft.summary)
            when (val j = SpeakerScreenJob.judge(client, sources, sentences, words)) {
                is SpeakerScreenJob.Judged.Ok -> {
                    counts["answered"] = counts.getValue("answered") + 1
                    counts["put_up"] = counts.getValue("put_up") + j.putUp
                    if (j.planted) counts["planted"] = counts.getValue("planted") + 1
                    if (j.caught) counts["caught"] = counts.getValue("caught") + 1
                    keep(j.model, sentences.size, j.putUp, j.findings, null)
                    context.log("speaker_redraft: $story drafted again with ${storyPrompt.name}: the judge puts up ${j.putUp} of its ${sentences.size} sentences.")
                }
                SpeakerScreenJob.Judged.NoAnswer -> {
                    counts["unanswered"] = 1
                    break
                }
                is SpeakerScreenJob.Judged.Unusable -> keep(null, sentences.size, null, "[]", "${SpeakerScreenJob.UNUSABLE}${j.why}".take(300))
            }
        }
        counts["requests"] = client.requests
        return JobResult(counts)
    }

    companion object {
        const val NAME = "speaker_redraft"
        val TIMEOUT: Duration = Duration.ofMinutes(14)
    }
}

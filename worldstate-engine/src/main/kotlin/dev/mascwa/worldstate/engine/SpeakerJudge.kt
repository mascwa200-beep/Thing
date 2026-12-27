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

    /** The plant for a story's [sentences], or null where they offer no speaker or no sentence without one. */
    fun plant(sentences: List<String>): Plant? {
        val speaker = sentences.asSequence()
            .mapNotNull { s -> (TAIL.find(s) ?: HEAD.find(s))?.groupValues?.get(1)?.trim() }
            .firstOrNull { it.lowercase(Locale.ROOT) !in PRONOUNS && it.split(' ').size <= 8 } ?: return null
        val name = speaker.split(' ').last().lowercase(Locale.ROOT)
        val index = sentences.indices.lastOrNull { i ->
            val s = sentences[i]
            s.endsWith(".") && !SAYS.containsMatchIn(s) && s.none { it in "\"“”" } && wordCount(s) >= 8 && name !in s.lowercase(Locale.ROOT)
        } ?: return null
        val who = if (speaker.startsWith("The ")) "the " + speaker.drop(4) else speaker
        return Plant(index, sentences[index].dropLast(1) + ", $who said.", speaker)
    }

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
        val words = (config.at("pipeline", "prompt_words_per_article") as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 } ?: 2000
        val counts = sortedMapOf("due" to due.size.toLong(), "answered" to 0L, "unread" to 0L, "apart" to 0L, "put_up" to 0L, "planted" to 0L, "caught" to 0L)
        for ((story, deck, summary) in due) {
            if (context.expired()) break
            val sentences = SpeakerJudge.sentences(deck, summary)
            fun keep(model: String?, putUp: Int?, findings: String, note: String?) = store.execute(
                "INSERT INTO story_screen (story_id, at, judge, model, sentences, put_up, findings, note) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                story, now, SpeakerJudge.PROMPT.name, model, sentences.size, putUp, findings, note,
            )
            fun apart(note: String) {
                counts["apart"] = counts.getValue("apart") + 1
                keep(null, null, "[]", note)
            }
            val then = writtenFrom(store, story)
            val chosen = Fetcher.chooseAmong(store, then.keys.toList(), StoryJob.MAX_ARTICLES)
            if (then.isEmpty() || chosen.size < then.size) {
                // No fetch on record, or an article the judge cannot be shown as the writer was: one in another language.
                apart(if (then.isEmpty()) "The articles it was written from are not on record." else "One of the articles it was written from is in another language.")
                continue
            }
            val sources = StoryJob.fetched(store, fetch, chosen, now)
            if (sentences.isEmpty() || sources.none { it.text != null }) {
                counts["unread"] = counts.getValue("unread") + 1
                keep(null, null, "[]", "None of its sources could be read.")
                continue
            }
            val shorter = sources.mapNotNull { s ->
                val before = then[s.articleId] ?: 0L
                val words = s.text?.let(::wordCount) ?: 0
                if (words * SHORTER.second < before * SHORTER.first) "${s.outlet} gave $words words, $before then" else null
            }
            if (shorter.isNotEmpty()) {
                apart("A source reads shorter now than when the story was written: ${shorter.joinToString("; ")}.".take(300))
                continue
            }
            // One sentence is made to be wrong, so that what the judge catches is measured with what it puts up.
            val plant = SpeakerJudge.plant(sentences)
            val asked = if (plant == null) sentences else sentences.toMutableList().also { it[plant.index] = plant.sentence }
            when (val a = client.ask(SpeakerJudge.PROMPT, SpeakerJudge.input(sources, asked, words)) { SpeakerJudge.read(it, asked.size) }) {
                is Answer.Ok -> {
                    val putUp = a.value.count { !it.sound && it.n != plant?.index?.plus(1) }
                    counts["answered"] = counts.getValue("answered") + 1
                    counts["put_up"] = counts.getValue("put_up") + putUp
                    if (plant != null) {
                        counts["planted"] = counts.getValue("planted") + 1
                        if (a.value.any { it.n == plant.index + 1 && !it.sound }) counts["caught"] = counts.getValue("caught") + 1
                    }
                    keep(a.model, putUp, SpeakerJudge.kept(a.value, asked, sources, plant), null)
                    if (putUp > 0) context.log("speaker_screen: $story has $putUp of ${sentences.size} sentences the judge would not give to their speaker.")
                }
                // Where no model answered at all the story waits for a later run, and this run asks no more: a
                // service that is down would be asked six times a story. An answer that could not be read twice is
                // the judge's own failure with this story, and is kept as that.
                is Answer.Failed -> if (a.reason.startsWith(ModelClient.NO_ANSWER)) {
                    counts["unanswered"] = 1
                    break
                } else {
                    keep(null, null, "[]", "No usable answer: ${a.reason}".take(300))
                }
            }
        }
        counts["requests"] = client.requests
        return JobResult(counts)
    }

    companion object {
        const val NAME = "speaker_screen"
        val TIMEOUT: Duration = Duration.ofMinutes(8)

        /** A source reads shorter now where it gives under four fifths of the words it gave the writer. */
        val SHORTER = 4 to 5

        /**
         * The articles a story's text was last written from, each with the words its page gave then (0 where it
         * gave no text): those of its sources that were fetched together at the latest fetch not later than the
         * story's last change. Every fetch for one draft is recorded at one instant, the draft's own.
         */
        internal fun writtenFrom(store: Store, story: String): Map<String, Long> {
            val at = store.query(
                """
                SELECT MAX(f.fetched_at) FROM source_fetch f
                JOIN story_source ss ON ss.source_article_id = f.article_id JOIN story s ON s.id = ss.story_id
                WHERE ss.story_id = ? AND f.fetched_at <= s.updated_at
                """,
                story,
            ) { it.getString(1) }.single() ?: return emptyMap()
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

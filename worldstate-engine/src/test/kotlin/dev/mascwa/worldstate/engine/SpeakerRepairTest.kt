package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * A new story's sentence that gives a speaker what the sources do not have them say is written again before the
 * story is published (U-49, DEV-56). Nothing is refused or held by it: where it cannot be done, the story stands
 * as the writer left it.
 */
class SpeakerRepairTest {
    private val now = Instant.parse("2026-12-28T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "abcdef0123456789".repeat(4)).joinToString("-")
    private fun ago(minutes: Long) = now.minus(Duration.ofMinutes(minutes)).toString()

    private val page = "The three agreements were signed in the space of five days, the ministry said on Saturday. " +
        "\"With the blessings of the people of this country, I have opened a market across 30 countries,\" the prime minister said at the party meeting. " +
        "The agreements will connect the country's businesses to markets with a combined value of more than 60 trillion dollars, nearly half of what the world produces. " +
        "Opposition parties said the agreements had been signed in haste and asked for their texts to be laid before parliament. " +
        "The trade ministry said the texts would be published once the three partners had finished their own procedures, and gave no date. " +
        "Exporters' groups welcomed the agreements and asked for help with the paperwork that the new rules of origin bring with them."
    private val deck = "The government signed three trade agreements in five days, the ministry said."
    private val theirs = "The prime minister said he had opened a market across 30 countries."

    /** The fault of 27 December: the report's own sentence, given to the speaker whose quotation it follows. */
    private val wrong = "The prime minister said the agreements connect businesses to markets worth more than 60 trillion dollars."
    private val right = "According to the report, the agreements connect businesses to markets worth more than 60 trillion dollars."

    /** A story the story job of this run wrote [minutes] ago from one article. The story job started [started] minutes ago. */
    private fun Store.written(minutes: Long = 3, started: Long? = 10, summary: String = "$theirs $wrong") {
        val at = ago(minutes)
        if (started != null) execute("INSERT INTO job_run (id, job, started_at, status) VALUES ('story-job', ?, ?, 'OK')", StoryJob.NAME, ago(started))
        insertArticle("a-st-1", "Three trade agreements in five days", "a.example", at)
        execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES ('a-st-1', ?, 'TEXT', ?, ?)", at, wordCount(page), "0f".repeat(32))
        insertCluster("c-st-1", at, at, story = "st-1")
        insertMember("c-st-1", "a-st-1", "SEED", at)
        execute(
            """
            INSERT INTO story (id, cluster_id, status, headline, deck, summary, broadcast_script, crawl, world_line, primary_role,
                               primary_system, breadth, depth, durability, magnitude, velocity, unconfirmed, first_reported_at, published_at, updated_at, model, prompt)
            VALUES ('st-1', 'c-st-1', 'LIVE', 'Three trade agreements signed in five days', ?, ?, 's', 'ESCALATION: x', 'w', 'ESCALATION', 'LABOR_ECONOMY', 2, 1, 2, 'WAVE', 'MONTHS', 1, ?, ?, ?, 'm:free', 'prompt.story.v11')
            """,
            deck, summary, at, at, at,
        )
        execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES ('st-1', 'a-st-1', 1)")
    }

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    /** A network with the outlet's page and a model that gives [answers] in turn. */
    private fun net(vararg answers: String): FakeTransport {
        var i = 0
        return FakeTransport { call ->
            when {
                call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                call.url == ModelClient.CHAT_URL -> completion(answers[minOf(i++, answers.size - 1)])
                else -> HttpAnswer(200, mapOf("Content-Type" to listOf("text/html")), "<html><body><article><p>$page</p></article></body></html>".toByteArray())
            }
        }
    }

    private val stated = "The agreements will connect the country's businesses to markets with a combined value of more than 60 trillion dollars"

    /** The judge's answer for three sentences, the third given to [speaker] as [whose]. */
    private fun judged(speaker: String? = "The prime minister", whose: String = "the report's", words: String? = stated) = buildJsonObject {
        put("sentences", buildJsonArray {
            add(buildJsonObject { put("n", 1); put("speaker", "the ministry"); put("whose", "theirs"); put("source", 1); put("words", "signed in the space of five days, the ministry said") })
            add(buildJsonObject { put("n", 2); put("speaker", "The prime minister"); put("whose", "theirs"); put("source", 1); put("words", "I have opened a market across 30 countries") })
            add(buildJsonObject { put("n", 3); put("speaker", speaker); put("whose", whose); put("source", if (words == null) null else 1); put("words", words) })
        })
    }.toString()

    private val sound = judged(speaker = null, whose = "none", words = null)

    /** The writer's answer: sentence 3 written again as [text]. */
    private fun rewritten(text: String) = buildJsonObject {
        put("sentences", buildJsonArray { add(buildJsonObject { put("n", 3); put("text", text) }) })
    }.toString()

    private fun on(vararg more: Pair<String, JsonPrimitive>) = stagingWithTestModels(pipeline = mapOf(SpeakerRepair.KEY to JsonPrimitive(true)) + more)

    private fun run(store: Store, net: Transport, config: EffectiveConfig = on()) =
        JobRunner(store, config, clock, null).run(SpeakerRepairJob.NAME, SpeakerRepairJob.TIMEOUT, SpeakerRepairJob(net, key, {}) { Fetcher(net, "world-state-engine/1", 6000) })

    private fun Store.story() = query("SELECT * FROM story WHERE id = 'st-1'") { r -> (1..r.metaData.columnCount).map { r.getString(it) } }.single()
    private fun Store.repair() = query("SELECT outcome, put_up, repaired, note, detail FROM story_repair WHERE story_id = 'st-1'") { r -> (1..5).map { r.getString(it) } }.single()
    private fun FakeTransport.asked() = calls.filter { it.url == ModelClient.CHAT_URL }.map { String(it.body!!) }

    @Test
    fun aSentenceGivenToTheWrongSpeakerIsWrittenAgainBeforeTheStoryIsPublished() {
        migratedStore().use { store ->
            store.written()
            // The judge reads the draft, the writer's model writes the sentence again, the judge reads the story as it would be.
            val net = net(judged(), rewritten(right), judged(speaker = "the report"))
            val record = run(store, net)
            assertEquals(JobStatus.OK, record.status)
            assertEquals(
                "${record.counts}", listOf(1L, 1L, 0L, 1L, 1L, 0L, 0L, 3L),
                listOf("due", "judged", "clean", "repaired", "sentences", "kept", "unread", "requests").map { record.counts[it] },
            )
            // The story reads as repaired; it was never published otherwise, so it is LIVE and not CORRECTED.
            assertEquals(listOf(deck, "$theirs $right", "LIVE", "2"), store.query("SELECT deck, summary, status, version FROM story WHERE id = 'st-1'") { r -> (1..4).map { r.getString(it) } }.single())
            // What the writer left is kept, and the kept copy is no re-write: the story's sources are those it was written from.
            val kept = store.query("SELECT version, reason, story FROM story_revision WHERE story_id = 'st-1'") { r -> (1..3).map { r.getString(it) } }.single()
            assertEquals("1", kept[0])
            assertTrue(kept[1], kept[1].startsWith(SpeakerRepair.REASON) && !kept[1].startsWith(StoryRewrite.REASON))
            assertTrue(kept[2], wrong in Json.parseToJsonElement(kept[2]).jsonObject["summary"]!!.jsonPrimitive.content)
            assertEquals(setOf("a-st-1"), SpeakerScreenJob.writtenFrom(store, "st-1").keys)
            // Each sentence changed is an event of the engine's, with the old words and the new.
            assertEquals(
                listOf("summary", wrong, right, "ENGINE"),
                store.query("SELECT field, old_value, new_value, actor FROM tag_event WHERE story_id = 'st-1'") { r -> (1..4).map { r.getString(it) } }.single(),
            )
            val (outcome, putUp, repaired, note, detail) = store.repair()
            assertEquals(listOf("REPAIRED", "1", "1", null), listOf(outcome, putUp, repaired, note))
            val step = Json.parseToJsonElement(detail!!).jsonArray.single().jsonObject
            assertEquals(listOf("3", "summary", "the report's", wrong, right, "TAKEN"), listOf("n", "field", "whose", "from", "to", "outcome").map { step[it]!!.jsonPrimitive.content })
            // The judge's reading of the draft as the writer left it is kept where the screen keeps its own: the writer's fault is counted.
            assertEquals(listOf("prompt.speaker.v2", "3", "1"), store.query("SELECT judge, sentences, put_up FROM story_screen WHERE story_id = 'st-1'") { r -> (1..3).map { r.getString(it) } }.single())
            // What the writer's model was shown: the sources, the sentences and the fault with what the judge read.
            val asked = net.asked()
            assertEquals(3, asked.size)
            assertTrue(asked[1], "FAULTS" in asked[1] && "the report's" in asked[1] && "combined value of more than 60 trillion dollars" in asked[1] && "Write each sentence in FAULTS again" in asked[1])
            assertTrue(asked[2], "According to the report" in asked[2] && "FAULTS" !in asked[2])
            assertEquals(
                listOf("prompt.speaker.v2", "prompt.repair.v2", "prompt.speaker.v2"),
                store.query("SELECT prompt FROM model_call WHERE job = 'speaker_repair' ORDER BY id") { it.getString(1) },
            )
            // Nothing is held, and a story read once is not read again.
            assertEquals(0L, store.long("SELECT COUNT(*) FROM review_task"))
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork).status)
        }
    }

    @Test
    fun aStoryTheJudgeGivesToItsSpeakersIsLeftAsItIs() {
        migratedStore().use { store ->
            store.written(summary = "$theirs The agreements connect businesses to markets worth more than 60 trillion dollars.")
            val before = store.story()
            val net = net(sound)
            val record = run(store, net)
            assertEquals("${record.counts}", listOf(1L, 1L, 1L, 0L, 0L, 1L), listOf("due", "judged", "clean", "repaired", "kept", "requests").map { record.counts[it] })
            assertEquals(before, store.story())
            assertEquals(listOf("CLEAN", "0", "0", null, "[]"), store.repair())
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_revision"))
        }
        // A report given its own words is no fault either: the writer's model is not asked.
        migratedStore().use { store ->
            store.written(summary = "$theirs $right")
            val before = store.story()
            val record = run(store, net(judged(speaker = "the report")))
            assertEquals("${record.counts}", listOf(1L, 0L, 1L), listOf("clean", "repaired", "requests").map { record.counts[it] })
            assertEquals(before, store.story())
        }
        // Nor is a sentence that gives no one words, whatever the judge made of it: the writer's model is not asked,
        // and what is kept of the judge's reading says which sentence it was.
        migratedStore().use { store ->
            store.written(summary = "$theirs The government signed the three agreements in five days.")
            val before = store.story()
            val record = run(store, net(judged(speaker = "The government", words = "The three agreements were signed in the space of five days")))
            assertEquals("${record.counts}", listOf(1L, 0L, 1L), listOf("clean", "repaired", "requests").map { record.counts[it] })
            assertEquals(before, store.story())
            assertEquals(listOf("CLEAN", "0", "0", null, "[]"), store.repair())
            assertEquals(listOf("1"), store.query("SELECT put_up FROM story_screen WHERE story_id = 'st-1'") { it.getString(1) })
            val kept = Json.parseToJsonElement(store.string("SELECT findings FROM story_screen WHERE story_id = 'st-1'")!!).jsonArray.single().jsonObject
            assertEquals(listOf("3", "true"), listOf("n", "no_words").map { kept[it]!!.jsonPrimitive.content })
        }
    }

    // A new sentence takes the old one's place only where it loses nothing, passes the checks a draft's words do,
    // and the judge gives it to its speaker. Otherwise the story stands as the writer left it.
    @Test
    fun aNewSentenceThatLosesAFactOrFailsACheckOrTheJudgeIsNotTaken() {
        fun kept(vararg answers: String, requests: Long, why: String, outcome: String = "REFUSED", summary: String = "$theirs $wrong") = migratedStore().use { store ->
            store.written(summary = summary)
            val before = store.story()
            val record = run(store, net(*answers))
            assertEquals("${record.counts}", listOf(1L, 0L, 0L, 1L, requests), listOf("judged", "repaired", "sentences", "kept", "requests").map { record.counts[it] })
            assertEquals(before, store.story())
            assertEquals(listOf(0L, 0L), listOf("story_revision", "tag_event").map { store.long("SELECT COUNT(*) FROM $it") })
            val (out, putUp, repaired, _, detail) = store.repair()
            assertEquals(listOf("KEPT", "1", "0"), listOf(out, putUp, repaired))
            val step = Json.parseToJsonElement(detail!!).jsonArray.single().jsonObject
            assertEquals(outcome, step["outcome"]!!.jsonPrimitive.content)
            val said = (step["why"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
            assertTrue("$said / $why", why in said)
        }
        // It loses the number.
        kept(judged(), rewritten("According to the report, the agreements connect businesses to markets worth trillions of dollars."), requests = 2, why = "It loses these numbers")
        // It names what the sources do not.
        kept(judged(), rewritten("The agreements connect businesses to markets worth more than 60 trillion dollars, the IMF said."), requests = 2, why = "name what SOURCES do not")
        // It holds a number the sources do not.
        kept(judged(), rewritten("According to the report, the agreements connect businesses to markets worth more than 60 trillion dollars across 45 countries."), requests = 2, why = "not in SOURCES")
        // The writer's model returned the sentence as it stands.
        kept(judged(), rewritten(wrong), requests = 2, why = "", outcome = "STOOD")
        // The judge, asked again, would still not give the new sentence to its speaker.
        kept(judged(), rewritten(right), judged(speaker = "the report", whose = "nowhere", words = null), requests = 3, why = "would still not give it to its speaker")
        // The second reading is strict: a new sentence the judge puts up is not taken, though it holds no word of speech.
        kept(
            judged(), rewritten("The agreements connect the country's businesses to markets with a combined value of more than 60 trillion dollars."),
            judged(speaker = "the government", whose = "nowhere", words = null), requests = 3, why = "would still not give it to its speaker",
        )
        // What a SOURCE has someone else say is given to that one: with no speaker it would be the story's own word.
        val ministrys = "The trade ministry said the texts would be published once the three partners had finished their own procedures"
        kept(
            judged(whose = "another's", words = ministrys),
            rewritten("The texts of the three agreements are to be published once the three partners have finished their own procedures."),
            requests = 2, why = "It gives the words to no one, and a SOURCE has someone else say them.",
            summary = "$theirs The prime minister said the texts would be published once the three partners had finished their own procedures.",
        )
        // The judge, asked again, gives no answer that can be read.
        kept(judged(), rewritten(right), "{}", requests = 4, why = "no answer for the story as it would read")
    }

    // The step moves words to whoever has them. Where the judge read them in no SOURCE there is no one to give them
    // to: taking the speaker away would make the claim the story's own, so the sentence is found, counted and left.
    @Test
    fun aSentenceWhoseWordsStandInNoSourceIsFoundAndLeftAsWritten() {
        fun left(answer: String, whose: String) = migratedStore().use { store ->
            store.written()
            val before = store.story()
            val net = net(answer)
            val record = run(store, net)
            assertEquals("${record.counts}", listOf(1L, 0L, 0L, 1L, 1L, 1L), listOf("judged", "clean", "repaired", "kept", "no_source", "requests").map { record.counts[it] })
            assertEquals(before, store.story())
            val (outcome, putUp, repaired, note, detail) = store.repair()
            assertEquals(listOf("KEPT", "1", "0", null), listOf(outcome, putUp, repaired, note))
            val step = Json.parseToJsonElement(detail!!).jsonArray.single().jsonObject
            assertEquals(listOf("3", "summary", whose, wrong, wrong, "LEFT", SpeakerRepair.NO_SOURCE), listOf("n", "field", "whose", "from", "to", "outcome", "why").map { step[it]!!.jsonPrimitive.content })
            assertEquals(listOf(0L, 0L), listOf("story_revision", "tag_event").map { store.long("SELECT COUNT(*) FROM $it") })
        }
        // The judge read the words in no SOURCE.
        left(judged(whose = "nowhere", words = null), "nowhere")
        // "nowhere" is the judge's word for it, whatever words it then names.
        left(judged(whose = "nowhere"), "nowhere")
        // The judge names words of the report's that the SOURCE it names does not hold.
        left(judged(words = "The agreements connect businesses to markets worth a hundred trillion dollars"), "the report's")
        // A story with one of each: the sentence a SOURCE bears out is written again, the other is left, and both are on record.
        migratedStore().use { store ->
            store.written()
            val one = buildJsonObject {
                put("sentences", buildJsonArray {
                    add(buildJsonObject { put("n", 1); put("speaker", "the ministry"); put("whose", "nowhere"); put("source", null as Int?); put("words", null as String?) })
                    add(buildJsonObject { put("n", 2); put("speaker", "The prime minister"); put("whose", "theirs"); put("source", 1); put("words", "I have opened a market across 30 countries") })
                    add(buildJsonObject { put("n", 3); put("speaker", "The prime minister"); put("whose", "the report's"); put("source", 1); put("words", stated) })
                })
            }.toString()
            val net = net(one, rewritten(right), judged(speaker = "the report"))
            val record = run(store, net)
            assertEquals("${record.counts}", listOf(1L, 1L, 1L, 0L, 1L, 3L), listOf("judged", "repaired", "sentences", "kept", "no_source", "requests").map { record.counts[it] })
            assertEquals(listOf(deck, "$theirs $right"), store.query("SELECT deck, summary FROM story WHERE id = 'st-1'") { r -> (1..2).map { r.getString(it) } }.single())
            val (outcome, putUp, repaired, _, detail) = store.repair()
            assertEquals(listOf("REPAIRED", "2", "1"), listOf(outcome, putUp, repaired))
            assertEquals(listOf("3" to "TAKEN", "1" to "LEFT"), Json.parseToJsonElement(detail!!).jsonArray.map { it.jsonObject }.map { it["n"]!!.jsonPrimitive.content to it["outcome"]!!.jsonPrimitive.content })
            // The writer's model is asked about the one sentence only.
            val shown = Json.parseToJsonElement(net.asked()[1]).jsonObject["messages"]!!.jsonArray.last().jsonObject["content"]!!.jsonPrimitive.content
            assertEquals(listOf("3"), Regex("\\{\"n\":(\\d+),\"speaker\"").findAll(shown.substringAfter("\"FAULTS\"")).map { it.groupValues[1] }.toList())
        }
    }

    // "..., the committee said." written again as "..., the report said." is what the judge's first reading asked
    // for, and the engine can check it for itself. On staging the judge's second reading called such a sentence
    // words found nowhere, and the repair of the one real fault tried was refused (2026-12-28).
    @Test
    fun aSentenceOnlyGivenToItsReportIsTakenWhateverTheSecondReadingSays() {
        val ministrys = "The ministry said the agreements connect businesses to markets worth more than 60 trillion dollars."
        val given = "The agreements connect businesses to markets worth more than 60 trillion dollars, the report said."
        fun outcome(new: String, speaker: String, whose: String = "nowhere") = migratedStore().use { store ->
            store.written(summary = "$theirs $ministrys")
            val record = run(store, net(judged(speaker = "The ministry"), rewritten(new), judged(speaker = speaker, whose = whose, words = null)))
            assertEquals("${record.counts}", 3L, record.counts["requests"])
            val step = Json.parseToJsonElement(store.repair()[4]!!).jsonArray.single().jsonObject
            listOf(store.repair()[0], step["outcome"]!!.jsonPrimitive.content, store.query("SELECT summary FROM story WHERE id = 'st-1'") { it.getString(1) }.single())
        }
        // Only the speaker is changed, and it is the report: taken, though the second reading says "nowhere" or "another's".
        assertEquals(listOf("REPAIRED", "TAKEN", "$theirs $given"), outcome(given, "the report"))
        assertEquals(listOf("REPAIRED", "TAKEN", "$theirs $given"), outcome(given, "the report", whose = "another's"))
        // Another word is changed with it: the second reading decides.
        assertEquals(
            listOf("KEPT", "REFUSED", "$theirs $ministrys"),
            outcome("The agreements connected businesses to markets worth more than 60 trillion dollars, the report said.", "the report"),
        )
        // The words go to someone who is no report: the second reading decides.
        assertEquals(
            listOf("KEPT", "REFUSED", "$theirs $ministrys"),
            outcome("The agreements connect businesses to markets worth more than 60 trillion dollars, the agency said.", "the agency"),
        )
        // The reading of a swap: the old speaker's words out, the new one's in, nothing else, in any order.
        fun swap(from: String, old: String?, to: String, new: String?) = SpeakerJudge.swapsOnlyTheSpeaker(from, old, to, new)
        val nigeria = "Nigeria has blacklisted seven individuals and four companies, the Nigeria Sanctions Committee said."
        assertEquals(
            listOf(true, true, false, false, false, false),
            listOf(
                swap(nigeria, "the Nigeria Sanctions Committee", "Nigeria has blacklisted seven individuals and four companies, the report said.", "the report"),
                swap(ministrys, "The ministry", given, "the report"),
                swap(nigeria, "the Nigeria Sanctions Committee", "Nigeria has blacklisted seven individuals and five companies, the report said.", "the report"),
                swap(nigeria, "the Nigeria Sanctions Committee", "Seven individuals and four companies have been blacklisted, the report said.", "the report"),
                swap(nigeria, "the Nigeria Sanctions Committee", "Nigeria has blacklisted seven individuals and four companies, the report said.", null),
                swap(nigeria, "the Lagos court", "Nigeria has blacklisted seven individuals and four companies, the report said.", "the report"),
            ),
        )
    }

    @Test
    fun theNamesAndNumbersOfTheOldSentenceStayButTheSpeakersOwn() {
        val source = StorySource(
            1, "a1", "a.example", "TIER_2", null, "Parliament approves the law",
            "Moldova's parliament approved the law by 61 votes on Thursday in Chisinau. Prime Minister Ion Popescu said the vote was a first step. The US and Russian officials watched.",
        )
        val config = on()
        val extractor = EntityExtractor.bundled()
        fun faults(from: String, to: String, speaker: String?, was: String = from) =
            SpeakerRepair.faults("deck", from, to, was, speaker, listOf(source), config, extractor)
        val was = "Prime Minister Ion Popescu said Moldova's parliament approved the law by 61 votes."
        val pm = "Prime Minister Ion Popescu"
        // The speaker's own name may go: he did not say it.
        assertEquals(emptyList<String>(), faults(was, "Moldova's parliament approved the law by 61 votes, the report said.", pm))
        // No other name may, and no number.
        assertEquals(listOf("It loses these names: moldova."), faults(was, "Parliament approved the law by 61 votes, the report said.", pm))
        assertEquals(listOf("It loses these numbers: 61."), faults(was, "Moldova's parliament approved the law, the report said.", pm))
        // With no speaker named, his name is a name like any other.
        assertEquals(listOf("It loses these names: popescu."), faults(was, "Moldova's parliament approved the law by 61 votes, the report said.", null))

        // Where or whose the speaker is stays in the field, whoever spoke: the country of a government,
        val government = "Moldova's government said the law was approved by 61 votes."
        val plain = "The law was approved by 61 votes, the report said."
        assertEquals(listOf("It no longer says where or whose: moldova."), faults(government, plain, "Moldova's government"))
        // under any of its names, in the new sentence or in another of the field;
        assertEquals(emptyList<String>(), faults(government, "The law was approved by 61 votes in Moldova, the report said.", "Moldova's government"))
        assertEquals(emptyList<String>(), faults(government, "The Moldovan law was approved by 61 votes, the report said.", "Moldova's government"))
        assertEquals(emptyList<String>(), faults(government, plain, "Moldova's government", was = "Moldova's parliament voted on Thursday. $government"))
        // the city of a mayor, with his name or without it; and any name of a speaker called by a common noun.
        assertEquals(listOf("It no longer says where or whose: chisinau."), faults("Chisinau's mayor said the law was approved by 61 votes.", plain, "Chisinau's mayor"))
        assertEquals(
            listOf("It no longer says where or whose: chisinau."),
            faults("Chisinau's Mayor Ion Popescu said the law was approved by 61 votes.", plain, "Chisinau's Mayor Ion Popescu"),
        )
        assertEquals(emptyList<String>(), faults("Chisinau's mayor said the law was approved by 61 votes.", "The law was approved by 61 votes in Chisinau, the report said.", "Chisinau's mayor"))
        assertEquals(listOf("It no longer says where or whose: chisinau."), faults("Chisinau officials said the law was approved by 61 votes.", plain, "Chisinau officials"))
        // A place stays however the speaker's name holds it: "Moldovan Prime Minister Ion Popescu" is of Moldova.
        assertEquals(
            listOf("It no longer says where or whose: moldovan."),
            faults("Moldovan Prime Minister Ion Popescu said the law was approved by 61 votes.", plain, "Moldovan Prime Minister Ion Popescu"),
        )
        // A name is the speaker's only as a whole word of the speaker's name: "US" is no part of "Russian officials".
        val russian = "Russian officials said the US approved the law by 61 votes."
        assertEquals(listOf("It loses these names: us.", "It no longer says where or whose: russian."), faults(russian, plain, "Russian officials"))
        assertEquals(listOf("It no longer says where or whose: russian."), faults(russian, "The US approved the law by 61 votes, the report said.", "Russian officials"))
        assertEquals(emptyList<String>(), faults(russian, "The US approved the law by 61 votes, the report said, as Russia watched.", "Russian officials"))
    }

    // A new sentence may give a report's own words to its outlet by name. The first trial on staging was refused
    // for "hindu": the outlet's address is thehindu.com, which a draft's check does not read as "The Hindu".
    @Test
    fun aNewSentenceMayNameTheOutletItsAddressSpellsWithThe() {
        val config = on()
        val extractor = EntityExtractor.bundled()
        fun at(address: String) = StorySource(1, "a1", address, "TIER_3", null, "Districts declared drought-affected", "The state government declared 24 districts drought-affected on Wednesday.")
        val was = "The ministry said the state government declared 24 districts drought-affected."
        fun faults(to: String, address: String) = SpeakerRepair.faults("summary", was, to, was, "The ministry", listOf(at(address)), config, extractor)
        assertEquals(emptyList<String>(), faults("The Hindu reported that the state government declared 24 districts drought-affected.", "thehindu.com"))
        assertEquals(emptyList<String>(), faults("The Guardian reported that the state government declared 24 districts drought-affected.", "theguardian.com"))
        // Only that outlet's name, and only as its address spells it.
        assertEquals(
            listOf("The new words name what SOURCES do not: hindu (§9.8)."),
            faults("The Hindu reported that the state government declared 24 districts drought-affected.", "a.example"),
        )
        assertEquals(
            listOf("The new words name what SOURCES do not: reuters (§9.8)."),
            faults("Reuters reported that the state government declared 24 districts drought-affected.", "thehindu.com"),
        )
        assertEquals(listOf(listOf("hindu"), listOf("guardian"), emptyList(), emptyList(), emptyList()), listOf("thehindu.com", "www.theguardian.com", "bbc.co.uk", "the.example", "thenews.com.pk").map { SpeakerJudge.spelledWithThe(it) })
    }

    @Test
    fun onlyAStoryOfThisRunIsReadAndOnlyWhereTheSwitchIsOn() {
        // The switch: neither profile sets it now (staging did until 2026-12-29, DEV-56), and where it is off nothing
        // is asked.
        assertEquals(listOf(false, false), listOf("staging", "production").map { SpeakerRepair.on(ConfigLoader.load(it)) })
        migratedStore().use { store ->
            store.written()
            val off = run(store, NoNetwork, stagingWithTestModels(pipeline = mapOf(SpeakerRepair.KEY to JsonPrimitive(false))))
            assertEquals(JobStatus.SKIPPED, off.status)
            assertTrue(off.error, off.error!!.contains("pipeline.speaker_repair"))
        }
        // A story an earlier run wrote is published already: it is not this step's to change.
        migratedStore().use { store ->
            store.written(minutes = 70, started = 10)
            val record = run(store, NoNetwork)
            assertEquals(JobStatus.SKIPPED, record.status)
            assertEquals("No story was written in this run.", record.error)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_repair"))
        }
        // Where no story job has run there is no run to speak of.
        migratedStore().use { store ->
            store.written(started = null)
            assertEquals("The story job has not run.", run(store, NoNetwork).error)
        }
        // A story re-written in this run has a new text, which is read.
        migratedStore().use { store ->
            store.written(minutes = 70, started = 10, summary = "$theirs The agreements connect businesses to markets worth more than 60 trillion dollars.")
            store.execute("INSERT INTO story_revision (story_id, version, replaced_at, reason, story, sources) VALUES ('st-1', 1, ?, ?, '{}', '[]')", ago(4), StoryRewrite.REASON)
            store.execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES ('a-st-1', ?, 'TEXT', ?, ?)", ago(4), wordCount(page), "0f".repeat(32))
            val record = run(store, net(sound))
            assertEquals("${record.counts}", listOf(1L, 1L, 1L), listOf("due", "judged", "clean").map { record.counts[it] })
        }
    }

    @Test
    fun aRequestThatCannotBeMadeKeepsNoRowAndAnAnswerThatCannotBeReadKeepsTheStory() {
        // The day's ceiling: no request, no row, and the story is published as the writer left it.
        migratedStore().use { store ->
            store.written()
            val before = store.story()
            val net = net(judged())
            val record = run(store, net, stagingWithTestModels(pipeline = mapOf(SpeakerRepair.KEY to JsonPrimitive(true)), models = mapOf("daily_request_ceiling" to JsonPrimitive(0))))
            assertEquals(JobStatus.OK, record.status)
            assertEquals("${record.counts}", listOf(1L, 0L, 1L, 0L), listOf("due", "judged", "unanswered", "requests").map { record.counts[it] })
            assertEquals(0, net.asked().size)
            assertEquals(listOf(0L, 0L), listOf("story_repair", "story_screen").map { store.long("SELECT COUNT(*) FROM $it") })
            assertEquals(before, store.story())
        }
        // The judge's answer cannot be read, twice: the story stands, and that is on record.
        migratedStore().use { store ->
            store.written()
            val before = store.story()
            val record = run(store, net("{}"))
            assertEquals("${record.counts}", listOf(0L, 1L), listOf("judged", "kept").map { record.counts[it] })
            val (outcome, _, _, note, _) = store.repair()
            assertEquals("KEPT", outcome)
            assertTrue(note, note!!.startsWith(SpeakerScreenJob.UNUSABLE))
            assertEquals(before, store.story())
        }
        // The writer's answer names another sentence than the one at fault: it is no answer.
        migratedStore().use { store ->
            store.written()
            val before = store.story()
            val other = buildJsonObject { put("sentences", buildJsonArray { add(buildJsonObject { put("n", 2); put("text", right) }) }) }.toString()
            val record = run(store, net(judged(), other))
            assertEquals("${record.counts}", listOf(1L, 1L, 0L), listOf("judged", "kept", "repaired").map { record.counts[it] })
            assertEquals(before, store.story())
        }
    }

    @Test
    fun theWritersAnswerIsReadStrictly() {
        fun read(s: String, asked: Set<Int> = setOf(3)) = SpeakerRepair.read(Json.parseToJsonElement(s).jsonObject, asked)
        assertEquals(listOf(3 to right), read(rewritten(right)).value.map { it.n to it.text })
        assertTrue(read("""{"sentences": [{"n": 3, "text": "  "}]}""").errors.single().contains("has no text"))
        assertTrue(read("""{"sentences": []}""").errors.single().contains("one entry for each sentence in FAULTS (3)"))
        assertTrue(read("""{"sentences": [{"n": 3, "text": "a"}, {"n": 3, "text": "b"}]}""").errors.single().contains("one entry for each"))
        assertTrue(read("""{"sentences": [{"n": 3, "text": "a"}, {"n": 1, "text": "b"}]}""").errors.single().contains("none for any other"))
        assertTrue(read("""{"text": "a"}""").errors.single().contains("must be a list"))
        assertNull(read(rewritten(right)).errors.firstOrNull())
    }

    private fun trying(n: Int = 1) = on(SpeakerRepair.TRIALS_KEY to JsonPrimitive(n))

    /** What the screen kept of the judge's reading of st-1 as published: sentence 3, given to the prime minister, read as [whose]. */
    private fun Store.screened(whose: String = "the report's", words: String? = stated) {
        val source = StorySource(1, "a-st-1", "a.example", "TIER_2", null, "Three trade agreements in five days", page)
        val sentences = SpeakerJudge.sentences(deck, "$theirs $wrong")
        val findings = listOf(SpeakerJudge.Finding(3, "The prime minister", whose, if (words == null) null else 1, words))
        SpeakerScreenJob.keep(this, "st-1", SpeakerJudge.PROMPT.name, now.minus(Duration.ofMinutes(30)), "m:free", sentences.size, 1, SpeakerJudge.kept(findings, sentences, listOf(source)), null)
    }

    // New stories are few. The repair is tried on a published story whose fault the screen kept, and changes nothing of it.
    @Test
    fun theRepairIsTriedOnAPublishedStoryAndChangesNothingOfIt() {
        migratedStore().use { store ->
            store.written(minutes = 70, started = 10) // an earlier run's story: it is published already
            store.screened()
            val before = store.story()
            // The judge's first reading is the one kept. The writer's model is asked, then the judge about the story as it would read.
            val net = net(rewritten(right), judged(speaker = "the report"))
            val record = run(store, net, trying())
            assertEquals(JobStatus.OK, record.status)
            assertEquals(
                "${record.counts}", listOf(0L, 1L, 1L, 1L, 0L, 2L),
                listOf("due", "trials", "would_repair", "trial_sentences", "repaired", "requests").map { record.counts[it] },
            )
            assertEquals(before, store.story())
            assertEquals(listOf(0L, 0L, 0L), listOf("story_revision", "tag_event", "story_repair").map { store.long("SELECT COUNT(*) FROM $it") })
            val row = store.query("SELECT outcome, put_up, repaired, note, detail, prompt FROM story_repair_trial WHERE story_id = 'st-1'") { r -> (1..6).map { r.getString(it) } }.single()
            assertEquals(listOf("WOULD_REPAIR", "1", "1", null, "prompt.repair.v2"), row.take(4) + row[5])
            val step = Json.parseToJsonElement(row[4]!!).jsonArray.single().jsonObject
            assertEquals(listOf("3", wrong, right, "TAKEN"), listOf("n", "from", "to", "outcome").map { step[it]!!.jsonPrimitive.content })
            assertEquals(listOf("prompt.repair.v2", "prompt.speaker.v2"), store.query("SELECT prompt FROM model_call WHERE job = 'speaker_repair' ORDER BY id") { it.getString(1) })
            // A story is tried once for a repair prompt.
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork, trying()).status)
        }
        // Where the number is 0 nothing is tried.
        migratedStore().use { store ->
            store.written(minutes = 70, started = 10)
            store.screened()
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork, trying(0)).status)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_repair_trial"))
        }
        // Neither profile sets the step or the trial. Staging did until 2026-12-29: in its trials the step took up a
        // body's own announcement that a report relays as if it were the report's own remark (DEV-56).
        assertEquals(listOf(0, 0), listOf("staging", "production").map { SpeakerRepair.trialsPerRun(ConfigLoader.load(it)) })
        assertThrows(ConfigError::class.java) { SpeakerRepair.trialsPerRun(trying(5)) }
    }

    @Test
    fun aTrialIsOnlyOfASentenceARepairWouldTakeUpInTheTextTheJudgeRead() {
        fun untouched(prepare: Store.() -> Unit) = migratedStore().use { store ->
            store.written(minutes = 70, started = 10)
            store.prepare()
            // No page is fetched, no model asked and no row kept.
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork, trying()).status)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_repair_trial"))
        }
        // What the judge read in no source is not the writer's to write again.
        untouched { screened(whose = "nowhere", words = null) }
        // What the judge said is of the text it read: a story that reads otherwise now is not tried on its word.
        untouched {
            screened()
            execute("UPDATE story SET summary = ? WHERE id = 'st-1'", "$theirs The prime minister said the agreements link businesses to markets worth more than 60 trillion dollars.")
        }
        // Words the judge named that do not stand in the page: the pages are read, and nothing is the writer's to write again.
        migratedStore().use { store ->
            store.written(minutes = 70, started = 10)
            store.screened(words = "The agreements connect businesses to markets worth a hundred trillion dollars")
            val record = run(store, net(rewritten(right)), trying())
            assertEquals("${record.counts}", listOf(1L, null, 0L), listOf("trials", "would_repair", "requests").map { record.counts[it] })
            assertEquals(
                listOf("WOULD_KEEP", "1", "0", SpeakerRepair.NOTHING_TO_TRY),
                store.query("SELECT outcome, put_up, repaired, note FROM story_repair_trial") { r -> (1..4).map { r.getString(it) } }.single(),
            )
        }
        // A new sentence that fails a check would not be taken, and the trial says so.
        migratedStore().use { store ->
            store.written(minutes = 70, started = 10)
            store.screened()
            val before = store.story()
            val record = run(store, net(rewritten("According to the report, the agreements connect businesses to markets worth trillions of dollars.")), trying())
            assertEquals("${record.counts}", listOf(1L, 0L, 0L, 1L), listOf("trials", "would_repair", "trial_sentences", "requests").map { record.counts[it] })
            assertEquals(listOf("WOULD_KEEP", "1", "0"), store.query("SELECT outcome, put_up, repaired FROM story_repair_trial") { r -> (1..3).map { r.getString(it) } }.single())
            assertEquals(before, store.story())
        }
        // A request the day's ceiling stops keeps no row: the story is tried at a later run.
        migratedStore().use { store ->
            store.written(minutes = 70, started = 10)
            store.screened()
            val stopped = stagingWithTestModels(
                pipeline = mapOf(SpeakerRepair.KEY to JsonPrimitive(true), SpeakerRepair.TRIALS_KEY to JsonPrimitive(1)), models = mapOf("daily_request_ceiling" to JsonPrimitive(0)),
            )
            val record = run(store, net(rewritten(right)), stopped)
            assertEquals("${record.counts}", listOf(1L, 0L, 0L), listOf("unanswered", "trials", "requests").map { record.counts[it] })
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_repair_trial"))
        }
    }

    // A shipped prompt version never changes: its text is pinned, and a change is a new version.
    @Test
    fun theRepairPromptIsPinnedByItsDigest() {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(SpeakerRepair.PROMPT_V1.task.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(listOf("prompt.repair.v1", "8c930129304242cd946f53c61f27d45c9b323285ed9d4d15c01727d8965e75a8"), listOf(SpeakerRepair.PROMPT_V1.name, digest))
        val second = java.security.MessageDigest.getInstance("SHA-256").digest(SpeakerRepair.PROMPT_V2.task.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(listOf("prompt.repair.v2", "14400dc77ad2bbe028723045ae70f37f90182528f304b8f17b9d58bbaa14c458"), listOf(SpeakerRepair.PROMPT_V2.name, second))
        // The newest is the one in use.
        assertEquals("prompt.repair.v2", SpeakerRepair.PROMPT.name)
    }
}

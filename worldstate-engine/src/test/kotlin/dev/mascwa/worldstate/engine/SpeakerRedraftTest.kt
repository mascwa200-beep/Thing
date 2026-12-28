package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A story the judge of who said what has read is drafted again with the deployed story prompt, from the articles it
 * was written from, and the draft is judged (DEV-53). It is how a story prompt's effect on who said what is measured
 * on the same stories and the same sources; nothing is published and no story changes.
 */
class SpeakerRedraftTest : StoryFixtures() {
    private val label = "prompt.speaker.v2 redraft prompt.story.v11"

    /**
     * A standing story an earlier prompt wrote at [at] from wire.example's page, which gave [words] words then.
     * Where [judged], the judge has read it as published and put up [putUp] (null: it gave no usable answer).
     */
    private fun Store.told(id: String = "st-1", prompt: String = "prompt.story.v10", judged: Boolean = true, putUp: Int? = 1, at: String = ago(300), words: Int = wordCount(text)) {
        insertArticle("a-$id", "Estonia passes pay transparency law", "wire.example", at)
        insertCluster("c-$id", at, at, story = id)
        insertMember("c-$id", "a-$id", "SEED", at)
        execute(
            """
            INSERT INTO story (id, cluster_id, status, headline, deck, summary, broadcast_script, crawl, world_line, primary_role,
                               primary_system, breadth, depth, durability, magnitude, velocity, unconfirmed, first_reported_at, published_at, updated_at, model, prompt)
            VALUES (?, ?, 'LIVE', 'Estonia passes pay transparency law', 'The labour ministry said lawmakers approved the law by 68 votes to 21.', ?, 's', 'ESCALATION: x', 'w',
                    'ESCALATION', 'LABOR_ECONOMY', 2, 1, 2, 'WAVE', 'MONTHS', 1, ?, ?, ?, 'm:free', ?)
            """,
            id, "c-$id", summary, at, at, at, prompt,
        )
        execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, 1)", id, "a-$id")
        execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES (?, ?, 'TEXT', ?, ?)", "a-$id", at, words, "0f".repeat(32))
        if (judged) {
            execute(
                "INSERT INTO story_screen (story_id, at, judge, model, sentences, put_up, findings, note) VALUES (?, ?, 'prompt.speaker.v2', 'm:free', 8, ?, '[]', ?)",
                id, at, putUp, if (putUp == null) "No usable answer: it gave two entries." else null,
            )
        }
    }

    /** The judge's answer for the fixture draft's eight sentences: each is its speaker's or has none, but the planted seventh. */
    private val judged = """{"sentences": [
        {"n": 1, "speaker": null, "whose": "none", "source": null, "words": null},
        {"n": 2, "speaker": null, "whose": "none", "source": null, "words": null},
        {"n": 3, "speaker": null, "whose": "none", "source": null, "words": null},
        {"n": 4, "speaker": "The labour ministry", "whose": "theirs", "source": 1, "words": "The labour ministry said about 1,400 companies are covered"},
        {"n": 5, "speaker": "The ministry", "whose": "theirs", "source": 1, "words": null},
        {"n": 6, "speaker": "the text of the law", "whose": "theirs", "source": 1, "words": null},
        {"n": 7, "speaker": "the labour ministry", "whose": "the report's", "source": 1, "words": "The measure follows a directive adopted by the European Union in 2023"},
        {"n": 8, "speaker": "Employers groups", "whose": "theirs", "source": 1, "words": null}]}"""

    private fun redrafting(n: Int = 2) = stagingWithTestModels(pipeline = mapOf(SpeakerJudge.REDRAFT_KEY to JsonPrimitive(n)))

    private fun redraft(store: Store, net: Transport, config: EffectiveConfig = redrafting()) =
        JobRunner(store, config, clock, null).run(SpeakerRedraftJob.NAME, SpeakerRedraftJob.TIMEOUT, SpeakerRedraftJob(net, key, {}) { Fetcher(net, "world-state-engine/1", 6000) })

    private fun stories(store: Store) = store.query("SELECT * FROM story ORDER BY id") { r -> (1..r.metaData.columnCount).map { r.getString(it) } }

    private fun redrafted(store: Store) = store.query("SELECT story_id FROM story_screen WHERE judge = ? ORDER BY 1", label) { it.getString(1) }

    @Test
    fun aJudgedStoryIsDraftedAgainWithTheDeployedPromptAndTheDraftIsJudged() {
        migratedStore().use { store ->
            store.told()
            val before = stories(store)
            val net = network(draft(), judged)
            val record = redraft(store, net)
            assertEquals(JobStatus.OK, record.status)
            assertEquals(
                "${record.counts}", listOf(1L, 1L, 0L, 1L, 0L, 1L, 1L, 2L),
                listOf("due", "drafted", "refused", "answered", "put_up", "planted", "caught", "requests").map { record.counts[it] },
            )
            // First the writer's own request under the deployed prompt, from the page the story was written from; then the judge's, of the draft.
            val asked = net.calls.filter { it.url == ModelClient.CHAT_URL }.map { String(it.body!!) }
            assertEquals(2, asked.size)
            assertTrue(asked[0], "House rule 2 has you attribute" in asked[0] && "68 votes to 21" in asked[0] && "SENTENCES are the sentences of a news summary" !in asked[0])
            assertTrue(asked[1], "SENTENCES are the sentences of a news summary" in asked[1] && "which member states must apply by June 2026, the labour ministry said." in asked[1])
            assertEquals(listOf("prompt.story.v11", "prompt.speaker.v2"), store.query("SELECT prompt FROM model_call WHERE job = 'speaker_redraft' ORDER BY id") { it.getString(1) })
            // What the judge said of the story as published stands, and what it says of the draft is kept beside it under a name of its own.
            val rows = store.query("SELECT judge, sentences, put_up, note, findings FROM story_screen WHERE story_id = 'st-1' ORDER BY judge") { r -> (1..5).map { r.getString(it) } }
            assertEquals(listOf(listOf("prompt.speaker.v2", "8", "1", null), listOf(label, "8", "0", null)), rows.map { it.take(4) })
            val kept = Json.parseToJsonElement(rows[1][4]!!).jsonArray.single().jsonObject
            assertEquals(listOf("true", "7", "The labour ministry", "true"), listOf("plant", "n", "given_to", "caught").map { kept[it]!!.jsonPrimitive.content })
            assertEquals(
                "The measure follows a directive adopted by the European Union in 2023, which member states must apply by June 2026, the labour ministry said.",
                kept["sentence"]!!.jsonPrimitive.content,
            )
            // The draft is no story: nothing is published, replaced or held, and the story is as it was in every column.
            assertEquals(before, stories(store))
            assertEquals(listOf(0L, 0L), listOf("story_revision", "review_task").map { store.long("SELECT COUNT(*) FROM $it") })
            // It is drafted again once.
            assertEquals(JobStatus.SKIPPED, redraft(store, NoNetwork).status)
        }
    }

    // A draft's sentence that gives a report its own words is counted apart, as a published story's is (DEV-52).
    @Test
    fun aDraftsSentenceThatGivesAReportItsOwnWordsIsCountedApart() {
        migratedStore().use { store ->
            store.told()
            val own = judged.replace(
                """{"n": 1, "speaker": null, "whose": "none", "source": null, "words": null}""",
                """{"n": 1, "speaker": "reports", "whose": "the report's", "source": 1, "words": "The measure follows a directive adopted by the European Union in 2023"}""",
            ).replace(""""n": 7, "speaker": "the labour ministry"""", """"n": 7, "speaker": "reports"""") // whoever the judge has the plant's speaker be, a plant is never the story's own
            val record = redraft(store, network(draft(), own))
            assertEquals("${record.counts}", listOf(1L, 1L, 1L, 1L, 1L), listOf("answered", "put_up", "reports_own", "planted", "caught").map { record.counts[it] })
            val (putUp, findings) = store.query("SELECT put_up, findings FROM story_screen WHERE judge = ?", label) { it.getString(1) to it.getString(2) }.single()
            val kept = Json.parseToJsonElement(findings).jsonArray.map { it.jsonObject }
            assertEquals(listOf("1", "true", null), listOf(putUp, kept[0]["reports_own"]!!.jsonPrimitive.content, kept[1]["reports_own"]))
            assertEquals(listOf("1", "7"), kept.map { it["n"]!!.jsonPrimitive.content })
        }
    }

    // Only a story the judge has read as published, of the last seven days, that an earlier prompt wrote; the ones it
    // put most up for first, since those say most of what a prompt changes.
    @Test
    fun onlyAStoryTheJudgeHasReadAndAnEarlierPromptWroteIsDraftedAgain() {
        migratedStore().use { store ->
            store.told("st-1", putUp = 0, at = ago(100))
            store.told("st-2", prompt = "prompt.story.v11", putUp = 3, at = ago(110))
            store.told("st-3", judged = false, at = ago(120))
            store.told("st-4", putUp = null, at = ago(130))
            store.told("st-5", putUp = 2, at = ago(140))
            store.told("st-6", putUp = 2, at = ago(60L * 24 * 8))
            assertEquals(JobStatus.OK, redraft(store, network(draft(), judged), redrafting(1)).status)
            assertEquals(listOf("st-5"), redrafted(store))
            modelCalls = 0
            val record = redraft(store, network(draft(), judged), redrafting(4))
            assertEquals(listOf(1L, 1L), listOf("due", "drafted").map { record.counts[it] })
            assertEquals(listOf("st-1", "st-5"), redrafted(store))
        }
    }

    // A draft the checks refuse twice would not have been published, so there is nothing of it to judge.
    @Test
    fun aDraftTheChecksRefuseIsNotPutToTheJudge() {
        migratedStore().use { store ->
            store.told()
            val net = network(draft(deck = badDeck))
            val record = redraft(store, net)
            assertEquals(JobStatus.OK, record.status)
            assertEquals("${record.counts}", listOf(1L, 0L, 1L, 0L, 2L), listOf("due", "drafted", "refused", "answered", "requests").map { record.counts[it] })
            assertTrue(net.calls.filter { it.url == ModelClient.CHAT_URL }.none { "SENTENCES are the sentences of a news summary" in String(it.body!!) })
            val (putUp, note) = store.query("SELECT put_up, note FROM story_screen WHERE judge = ?", label) { it.getString(1) to it.getString(2) }.single()
            assertNull(putUp)
            assertTrue(note, note.startsWith("No draft passed the checks: ") && "300" in note)
            assertEquals(JobStatus.SKIPPED, redraft(store, NoNetwork).status)
        }
    }

    // A service that is down is no draft and no answer: nothing is kept, the run asks no more, and the story waits.
    @Test
    fun whereNoModelAnswersNothingIsKeptAndTheStoryWaits() {
        migratedStore().use { store ->
            store.told("st-1", at = ago(100))
            store.told("st-2", at = ago(110))
            val down = FakeTransport { call ->
                when {
                    call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                    call.url == ModelClient.CHAT_URL -> HttpAnswer(503, emptyMap(), "{}".toByteArray())
                    else -> page(text)
                }
            }
            val record = redraft(store, down)
            assertEquals(listOf(2L, 0L, 1L), listOf("due", "drafted", "unanswered").map { record.counts[it] })
            assertEquals(emptyList<String>(), redrafted(store))
            // Only the first story's page was read.
            assertEquals(1, down.calls.count { it.url != ModelClient.CHAT_URL && !it.url.endsWith("/robots.txt") })
        }
    }

    // Nor is the day's ceiling of requests a draft the checks refused. On 2026-12-27 a story was kept as "No draft
    // passed the checks: Today's ceiling of 400 model requests is used up." and would not have been drafted again.
    @Test
    fun aRequestTheDaysCeilingStopsIsNoDraftAndItsStoryWaits() {
        migratedStore().use { store ->
            store.told("st-1", at = ago(100))
            store.told("st-2", at = ago(110))
            // The first draft is refused by the checks, and it was the day's last request: the retry cannot be sent.
            val one = stagingWithTestModels(pipeline = mapOf(SpeakerJudge.REDRAFT_KEY to JsonPrimitive(2)), models = mapOf("daily_request_ceiling" to JsonPrimitive(1)))
            val net = network(draft(deck = badDeck))
            val record = redraft(store, net, one)
            assertEquals(JobStatus.OK, record.status)
            assertEquals("${record.counts}", listOf(2L, 0L, 0L, 1L, 1L), listOf("due", "drafted", "refused", "unanswered", "requests").map { record.counts[it] })
            assertEquals(1, net.calls.count { it.url == ModelClient.CHAT_URL })
            assertEquals(emptyList<String>(), redrafted(store))
        }
    }

    // The row that run left is dropped, so that its story is drafted again. A draft the checks did refuse stays.
    @Test
    fun aRowKeptForADraftThatWasNeverAskedForIsDroppedAndItsStoryIsDraftedAgain() {
        migratedStore().use { store ->
            store.told("st-1", at = ago(100))
            store.told("st-2", at = ago(110))
            fun kept(story: String, note: String) = store.execute(
                "INSERT INTO story_screen (story_id, at, judge, model, sentences, put_up, findings, note) VALUES (?, ?, ?, NULL, 0, NULL, '[]', ?)",
                story, ago(10), label, note,
            )
            kept("st-1", "No draft passed the checks: Today's ceiling of 400 model requests is used up.")
            kept("st-2", "No draft passed the checks: Refused twice: deck is 31 words; the limit is 30.")
            val record = redraft(store, network(draft(), judged))
            assertEquals("${record.counts}", listOf(1L, 1L, 1L, 1L), listOf("due", "drafted", "answered", "dropped").map { record.counts[it] })
            assertEquals(
                listOf("st-1" to "0", "st-2" to "1"),
                store.query("SELECT story_id, put_up IS NULL FROM story_screen WHERE judge = ? ORDER BY 1", label) { it.getString(1) to it.getString(2) },
            )
        }
    }

    // The draft is made from what the writer was shown. Where a page gives less now, a draft from it says nothing of
    // the prompt: the story is set apart and no model is asked.
    @Test
    fun aStoryWhoseSourceReadsShorterNowIsSetApartAndNotDrafted() {
        migratedStore().use { store ->
            store.told(words = wordCount(text) * 2)
            val net = network(draft(), judged)
            val record = redraft(store, net)
            assertEquals(listOf(1L, 0L, 1L, 0L), listOf("due", "drafted", "apart", "requests").map { record.counts[it] })
            assertEquals(0, net.calls.count { it.url == ModelClient.CHAT_URL })
            assertTrue(store.string("SELECT note FROM story_screen WHERE judge = ?", label)!!.startsWith("A source reads shorter now than when the story was written: wire.example gave "))
        }
    }

    @Test
    fun whereNoNumberIsSetNoStoryIsDraftedAgain() {
        migratedStore().use { store ->
            store.told()
            val record = redraft(store, NoNetwork, redrafting(0))
            assertEquals(JobStatus.SKIPPED, record.status)
            assertEquals(emptyList<String>(), redrafted(store))
        }
        // Staging measures the eleventh prompt this way and production does not (DEV-53): a change to either is a deliberate one.
        assertEquals(listOf(2, 0), listOf("staging", "production").map { SpeakerJudge.redraftsPerRun(ConfigLoader.load(it)) })
        for (bad in listOf<JsonElement>(JsonPrimitive("2"), JsonPrimitive(5), JsonPrimitive(-1), JsonPrimitive(1.5), JsonPrimitive(true))) {
            val e = assertThrows(ConfigError::class.java) { SpeakerJudge.redraftsPerRun(stagingWithTestModels(pipeline = mapOf(SpeakerJudge.REDRAFT_KEY to bad))) }
            assertEquals("pipeline.speaker_redraft_per_run must be a whole number from 0 to 4, not $bad.", e.message)
        }
        assertEquals("prompt.speaker.v2 redraft prompt.story.v11", SpeakerJudge.redraftOf(StoryJob.PROMPT_V11))
    }
}

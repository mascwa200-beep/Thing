package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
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
 * The judge of who said what, a candidate that refuses nothing (U-43, DEV-52).
 *
 * The fixture is production's second fault of 2026-12-27 in small: the source ends a quotation with "the prime
 * minister said" and then states a figure in its own voice, and the story has the prime minister say the figure.
 */
class SpeakerJudgeTest {
    private val now = Instant.parse("2026-12-27T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "abcdef0123456789".repeat(4)).joinToString("-")
    private fun ago(hours: Long) = now.minus(Duration.ofHours(hours)).toString()

    private val page = "The three agreements were signed in the space of five days, the ministry said on Saturday. " +
        "\"With the blessings of the people of this country, I have opened a market across 30 countries,\" the prime minister said at the party meeting. " +
        "The agreements will connect the country's businesses to markets with a combined value of more than 60 trillion dollars, nearly half of what the world produces. " +
        "Opposition parties said the agreements had been signed in haste and asked for their texts to be laid before parliament. " +
        "The trade ministry said the texts would be published once the three partners had finished their own procedures, and gave no date. " +
        "Exporters' groups welcomed the agreements and asked for help with the paperwork that the new rules of origin bring with them."
    private val deck = "The government signed three trade agreements in five days, the ministry said."
    private val theirs = "The prime minister said he had opened a market across 30 countries."
    private val reports = "The prime minister said the agreements connect businesses to markets worth more than 60 trillion dollars."
    private val summary = "$theirs $reports"

    /** A standing story written at [at] from one article, whose page gave [words] words then. */
    private fun Store.published(id: String = "st-1", at: String = ago(5), words: Int? = wordCount(page)) {
        insertArticle("a-$id", "Three trade agreements in five days", "a.example", at)
        execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES (?, ?, ?, ?, ?)", "a-$id", at, if (words == null) "NO_TEXT" else "TEXT", words ?: 0, words?.let { "0f".repeat(32) })
        insertCluster("c-$id", at, at, story = id)
        insertMember("c-$id", "a-$id", "SEED", at)
        execute(
            """
            INSERT INTO story (id, cluster_id, status, headline, deck, summary, broadcast_script, crawl, world_line, primary_role,
                               primary_system, breadth, depth, durability, magnitude, velocity, unconfirmed, first_reported_at, published_at, updated_at, model, prompt)
            VALUES (?, ?, 'LIVE', 'Three trade agreements signed in five days', ?, ?, 's', 'ESCALATION: x', 'w', 'ESCALATION', 'LABOR_ECONOMY', 2, 1, 2, 'WAVE', 'MONTHS', 1, ?, ?, ?, 'm:free', 'prompt.story.v10')
            """,
            id, "c-$id", deck, summary, at, at, at,
        )
        execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, 1)", id, "a-$id")
    }

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    /** The judge's answer for the fixture's three sentences: the ministry's, the prime minister's own, and the report's. */
    private val answer = """{"sentences": [
        {"n": 1, "speaker": "the ministry", "whose": "theirs", "source": 1, "words": "signed in the space of five days, the ministry said"},
        {"n": 2, "speaker": "The prime minister", "whose": "theirs", "source": 1, "words": "I have opened a market across 30 countries"},
        {"n": 3, "speaker": "The prime minister", "whose": "the report's", "source": 1, "words": "The agreements will connect the country's businesses to markets with a combined value of more than 60 trillion dollars"}]}"""

    /** An answer that gives each of three sentences to its speaker or to none: nothing is put up. */
    private val three = """{"sentences": [{"n": 1, "speaker": "the ministry", "whose": "theirs", "source": 1, "words": null}, {"n": 2, "speaker": "The prime minister", "whose": "theirs", "source": 1, "words": null}, {"n": 3, "speaker": null, "whose": "none", "source": null, "words": null}]}"""

    /** A network with the outlet's page and a model that gives [answers] in turn. */
    private fun net(vararg answers: String, pageStatus: Int = 200): FakeTransport {
        var i = 0
        return FakeTransport { call ->
            when {
                call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                call.url == ModelClient.CHAT_URL -> completion(answers[minOf(i++, answers.size - 1)])
                pageStatus != 200 -> HttpAnswer(pageStatus)
                else -> HttpAnswer(200, mapOf("Content-Type" to listOf("text/html")), "<html><body><article><p>$page</p></article></body></html>".toByteArray())
            }
        }
    }

    private fun asking(n: Int = 2) = stagingWithTestModels(pipeline = mapOf(SpeakerJudge.KEY to JsonPrimitive(n)))

    private fun run(store: Store, net: Transport, config: EffectiveConfig) =
        JobRunner(store, config, clock, null).run(SpeakerScreenJob.NAME, SpeakerScreenJob.TIMEOUT, SpeakerScreenJob(net, key, {}) { Fetcher(net, "world-state-engine/1", 6000) })

    private fun Store.story() = query("SELECT * FROM story WHERE id = 'st-1'") { r -> (1..r.metaData.columnCount).map { r.getString(it) } }.single()

    @Test
    fun aStandingStoryIsPutToTheJudgeOnceAndWhatItSaysIsKept() {
        migratedStore().use { store ->
            store.published()
            val before = store.story()
            val net = net(answer)
            val record = run(store, net, asking())
            assertEquals(JobStatus.OK, record.status)
            assertEquals(listOf(1L, 1L, 0L, 0L, 1L, 1L), listOf("due", "answered", "unread", "apart", "put_up", "requests").map { record.counts[it] })
            // What the judge was shown: the source as the writer was, and every sentence of the deck and the summary.
            val asked = Json.parseToJsonElement(String(net.calls.single { it.url == ModelClient.CHAT_URL }.body!!)).jsonObject
            val shown = asked["messages"]!!.jsonArray.joinToString("\n") { it.jsonObject["content"]!!.jsonPrimitive.content }
            assertTrue(shown, shown.contains("nearly half of what the world produces") && listOf(deck, theirs, reports).all { it.replace("\"", "\\\"") in shown || it in shown })
            // What is kept: the one sentence a check would refuse, whose the judge says it is, and that its words stand in the source.
            val (judge, sentences, putUp, findings, note) = store.query("SELECT judge, sentences, put_up, findings, note FROM story_screen WHERE story_id = 'st-1'") { r -> (1..5).map { r.getString(it) } }.single()
            assertEquals(listOf("prompt.speaker.v2", "3", "1", null), listOf(judge, sentences, putUp, note))
            val kept = Json.parseToJsonElement(findings!!).jsonArray.single().jsonObject
            assertEquals(listOf("3", reports, "The prime minister", "the report's", "1", "true"), listOf("n", "sentence", "speaker", "whose", "source", "stands").map { kept[it]!!.jsonPrimitive.content })
            // The story itself is as it was, in every column; nothing is held and nothing replaced.
            assertEquals(before, store.story())
            assertEquals(listOf(0L, 0L), listOf(store.long("SELECT COUNT(*) FROM review_task"), store.long("SELECT COUNT(*) FROM story_revision")))
            // It is put to this judge once.
            val again = run(store, NoNetwork, asking())
            assertEquals(JobStatus.SKIPPED, again.status)
            assertEquals(1L, store.long("SELECT COUNT(*) FROM story_screen"))
        }
    }

    @Test
    fun whereNoNumberIsSetTheJudgeIsAskedNothing() {
        migratedStore().use { store ->
            store.published()
            val record = run(store, NoNetwork, stagingWithTestModels(pipeline = mapOf(SpeakerJudge.KEY to JsonPrimitive(0))))
            assertEquals(JobStatus.SKIPPED, record.status)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_screen"))
        }
        // Staging measures the candidate and production does not (U-43): a change to either is a deliberate one.
        assertEquals(listOf(4, 0), listOf("staging", "production").map { SpeakerJudge.perRun(ConfigLoader.load(it)) })
        for (bad in listOf<JsonElement>(JsonPrimitive("4"), JsonPrimitive(13), JsonPrimitive(-1), JsonPrimitive(1.5), JsonPrimitive(true))) {
            val e = assertThrows(ConfigError::class.java) { SpeakerJudge.perRun(stagingWithTestModels(pipeline = mapOf(SpeakerJudge.KEY to bad))) }
            assertEquals("pipeline.speaker_screen_per_run must be a whole number from 0 to 12, not $bad.", e.message)
        }
    }

    @Test
    fun anAnswerThatCannotBeReadIsKeptAsNoAnswerAndNotAskedForAgain() {
        migratedStore().use { store ->
            store.published()
            val before = store.story()
            // Two entries for three sentences, at the first request and at the retry.
            val short = """{"sentences": [{"n": 1, "speaker": "the ministry", "whose": "theirs", "source": 1, "words": null}, {"n": 2, "speaker": "The prime minister", "whose": "theirs", "source": 1, "words": null}]}"""
            val record = run(store, net(short, short), asking())
            assertEquals(JobStatus.OK, record.status)
            assertEquals(listOf(0L, 0L, 2L), listOf("answered", "put_up", "requests").map { record.counts[it] })
            val (putUp, note) = store.query("SELECT put_up, note FROM story_screen") { it.getString(1) to it.getString(2) }.single()
            assertNull(putUp)
            assertTrue(note, note.startsWith("No usable answer: "))
            assertEquals(before, store.story())
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork, asking()).status)
        }
    }

    // A service that is down is no answer of the judge's: nothing is kept, the run asks no more, and the story waits.
    @Test
    fun whereNoModelAnswersNothingIsKeptAndTheStoryWaits() {
        migratedStore().use { store ->
            store.published("st-1", ago(5))
            store.published("st-2", ago(6))
            val down = FakeTransport { call ->
                when {
                    call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                    call.url == ModelClient.CHAT_URL -> HttpAnswer(503, emptyMap(), "{}".toByteArray())
                    else -> HttpAnswer(200, mapOf("Content-Type" to listOf("text/html")), "<html><body><article><p>$page</p></article></body></html>".toByteArray())
                }
            }
            val record = run(store, down, asking(2))
            assertEquals(JobStatus.OK, record.status)
            assertEquals(listOf(2L, 0L, 1L), listOf("due", "answered", "unanswered").map { record.counts[it] })
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_screen"))
            // Only the first story's page was read: the run stopped asking.
            assertEquals(1, down.calls.count { it.url != ModelClient.CHAT_URL && !it.url.endsWith("/robots.txt") })
            // The next run, with a model that answers, takes both.
            run(store, net(three), asking(2))
            assertEquals(listOf("st-1", "st-2"), store.query("SELECT story_id FROM story_screen ORDER BY 1") { it.getString(1) })
        }
    }

    // Nor is the day's ceiling of requests an answer of the judge's. On 2026-12-27 staging ran at its ceiling, and
    // four stories were kept as "No usable answer: Today's ceiling of 400 model requests is used up." A story with
    // a row is not asked about again.
    @Test
    fun aRequestTheDaysCeilingStopsIsNoAnswerAndItsStoryWaits() {
        migratedStore().use { store ->
            store.published("st-1", ago(5))
            store.published("st-2", ago(6))
            val full = stagingWithTestModels(pipeline = mapOf(SpeakerJudge.KEY to JsonPrimitive(2)), models = mapOf("daily_request_ceiling" to JsonPrimitive(0)))
            val net = net(three)
            val record = run(store, net, full)
            assertEquals(JobStatus.OK, record.status)
            assertEquals("${record.counts}", listOf(2L, 0L, 1L, 0L), listOf("due", "answered", "unanswered", "requests").map { record.counts[it] })
            assertEquals(0, net.calls.count { it.url == ModelClient.CHAT_URL })
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_screen"))
            // Only the first story's page was read: the run stopped asking.
            assertEquals(1, net.calls.count { it.url != ModelClient.CHAT_URL && !it.url.endsWith("/robots.txt") })
            // On the next day both are put to the judge.
            run(store, net(three), asking(2))
            assertEquals(listOf("st-1", "st-2"), store.query("SELECT story_id FROM story_screen WHERE put_up IS NOT NULL ORDER BY 1") { it.getString(1) })
        }
    }

    // The rows that run left are dropped, so that their stories are due again. A row the judge's own failure left stays.
    @Test
    fun aRowKeptForARequestThatWasNeverMadeIsDroppedAndItsStoryIsDueAgain() {
        migratedStore().use { store ->
            store.published("st-1", ago(5))
            store.published("st-2", ago(6))
            fun kept(story: String, note: String) = store.execute(
                "INSERT INTO story_screen (story_id, at, judge, model, sentences, put_up, findings, note) VALUES (?, ?, ?, NULL, 3, NULL, '[]', ?)",
                story, ago(1), SpeakerJudge.PROMPT.name, note,
            )
            kept("st-1", "No usable answer: Today's ceiling of 400 model requests is used up.")
            kept("st-2", "No usable answer: The answer gives 2 entries for 3 sentences.")
            val record = run(store, net(three), asking(2))
            assertEquals("${record.counts}", listOf(1L, 1L, 1L), listOf("due", "answered", "dropped").map { record.counts[it] })
            assertEquals(
                listOf("st-1" to "0", "st-2" to null),
                store.query("SELECT story_id, put_up FROM story_screen ORDER BY 1") { it.getString(1) to it.getString(2) },
            )
            assertEquals("No usable answer: The answer gives 2 entries for 3 sentences.", store.string("SELECT note FROM story_screen WHERE story_id = 'st-2'"))
            // With nothing left to drop the count is not shown.
            assertNull(run(store, NoNetwork, asking(2)).counts["dropped"])
        }
    }

    /** A story written from the BBC's two addresses, each of which gave the writer the page. */
    private fun Store.publishedFromTwoAddresses(id: String = "st-1") {
        published(id)
        execute("UPDATE source_article SET outlet_domain = 'bbc.com' WHERE id = ?", "a-$id")
        insertArticle("b-$id", "Three agreements, five days", "bbc.co.uk", ago(5))
        execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, 0)", id, "b-$id")
        execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES (?, ?, 'TEXT', ?, ?)", "b-$id", ago(5), wordCount(page), "1e".repeat(32))
    }

    // Every article the story was written from is read, two of one outlet too. Today's choice of pages takes one
    // article an outlet and reads the BBC's two addresses as one (DEV-54): on 2026-12-27 a story written from both
    // was set apart as if one of its articles were in another language.
    @Test
    fun aStoryWrittenFromTwoAddressesOfOneOutletIsReadFromBoth() {
        migratedStore().use { store ->
            store.publishedFromTwoAddresses()
            val ids = listOf("a-st-1", "b-st-1")
            assertEquals(1, Fetcher.chooseAmong(store, ids, StoryJob.MAX_ARTICLES).size)
            assertEquals(ids.toSet(), Fetcher.chooseAmong(store, ids, 2, everyArticle = true).map { it.id }.toSet())
            assertEquals(ids.toSet(), SpeakerScreenJob.writtenFrom(store, "st-1").keys)
            val net = net(three)
            val record = run(store, net, asking())
            assertEquals("${record.counts}", listOf(1L, 0L), listOf("answered", "apart").map { record.counts[it] })
            assertEquals(2, net.calls.count { it.url != ModelClient.CHAT_URL && !it.url.endsWith("/robots.txt") })
        }
        // The row that fault left is dropped. A story that does have an article in another language stays apart.
        migratedStore().use { store ->
            store.publishedFromTwoAddresses("st-1")
            store.published("st-2", ago(6))
            store.execute(
                "INSERT INTO article_translation (source_article_id, language, original_title, english_names, model, prompt, translated_at) VALUES ('a-st-2', 'fr', 'Trois accords en cinq jours', '[]', 'm:free', 'prompt.translate.v1', ?)",
                ago(6),
            )
            for (id in listOf("st-1", "st-2")) {
                store.execute(
                    "INSERT INTO story_screen (story_id, at, judge, model, sentences, put_up, findings, note) VALUES (?, ?, ?, NULL, 3, NULL, '[]', ?)",
                    id, ago(1), SpeakerJudge.PROMPT.name, SpeakerScreenJob.LANGUAGE,
                )
            }
            assertEquals(1, SpeakerScreenJob.dropUnread(store, SpeakerJudge.PROMPT.name))
            assertEquals(listOf("st-2"), store.query("SELECT story_id FROM story_screen") { it.getString(1) })
            // And put to the judge now, the second story is set apart again for the same reason.
            val record = run(store, net(three), asking(2))
            assertEquals("${record.counts}", listOf(1L, 1L, 0L), listOf("due", "answered", "apart").map { record.counts[it] })
        }
    }

    @Test
    fun aStoryWhoseSourcesCannotBeReadIsNotPutToTheModel() {
        migratedStore().use { store ->
            // Its page gave the writer no text either: the story was written from the headline.
            store.published(words = null)
            val net = net(answer, pageStatus = 404)
            val record = run(store, net, asking())
            assertEquals(listOf(1L, 0L, 1L, 0L, 0L), listOf("due", "answered", "unread", "apart", "requests").map { record.counts[it] })
            assertEquals(0, net.calls.count { it.url == ModelClient.CHAT_URL })
            assertEquals("None of its sources could be read." to null, store.query("SELECT note, put_up FROM story_screen") { it.getString(1) to it.getString(2) }.single())
        }
    }

    // The judge is shown what the writer was shown. A story gains reports after it is written, and the three
    // articles chosen among all of them today are often others: the screen reads the ones it was written from.
    @Test
    fun theArticlesReadAreTheOnesTheStoryWasWrittenFrom() {
        migratedStore().use { store ->
            store.published()
            // A newer report of another outlet joined the story an hour ago. Among all its articles it would be chosen first.
            store.insertArticle("b-st-1", "The agreements, a day on", "b.example", ago(1))
            store.execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES ('st-1', 'b-st-1', 1)")
            // It was read since, for something else. A fetch made after the story's last change is not what it was written from.
            store.execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES ('b-st-1', ?, 'TEXT', 50, ?)", ago(1), "1e".repeat(32))
            assertEquals(listOf("b-st-1", "a-st-1"), Fetcher.chooseAmong(store, listOf("a-st-1", "b-st-1"), StoryJob.MAX_ARTICLES).map { it.id })
            assertEquals(mapOf("a-st-1" to wordCount(page).toLong()), SpeakerScreenJob.writtenFrom(store, "st-1"))
            val net = net(three)
            val record = run(store, net, asking())
            assertEquals(listOf(1L, 0L, 0L), listOf("answered", "apart", "put_up").map { record.counts[it] })
            val pages = net.calls.map { it.url }.filter { it != ModelClient.CHAT_URL && !it.endsWith("/robots.txt") }
            assertEquals(listOf("https://www.a.example/a-st-1?ref=feed"), pages)
            // Nor does this run's own fetch change what it was written from.
            assertEquals(mapOf("a-st-1" to wordCount(page).toLong()), SpeakerScreenJob.writtenFrom(store, "st-1"))
        }
        // A story with no fetch on record cannot be shown to the judge as it was to the writer.
        migratedStore().use { store ->
            store.published()
            store.execute("DELETE FROM source_fetch")
            val record = run(store, NoNetwork, asking())
            assertEquals(listOf(1L, 0L), listOf("apart", "requests").map { record.counts[it] })
            assertEquals("The articles it was written from are not on record.", store.string("SELECT note FROM story_screen"))
        }
    }

    // The pages are the ones the text was written from: those fetched at its publication, or at its latest re-write.
    // On 2026-12-28 a story of 24 Dec was put to the judge beside the pages of a re-write that was tried and refused.
    @Test
    fun theTextsOwnPagesAreNotThoseOfALaterTryNorOfACorrection() {
        migratedStore().use { store ->
            store.published()
            fun later(id: String, hoursAgo: Long) {
                store.insertArticle(id, "The agreements, later", "$id.example", ago(hoursAgo))
                store.execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES ('st-1', ?, 1)", id)
                store.execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES (?, ?, 'TEXT', 50, ?)", id, ago(hoursAgo), "1e".repeat(32))
            }
            fun revision(version: Int, hoursAgo: Long, reason: String) =
                store.execute("INSERT INTO story_revision (story_id, version, replaced_at, reason, story, sources) VALUES ('st-1', ?, ?, ?, '{}', '[]')", version, ago(hoursAgo), reason)
            // A re-write was tried four hours ago from a newer report and refused: the text did not change. Then a
            // cluster joined the story, which moved its last change past that fetch.
            later("b-st-1", 4)
            store.execute("UPDATE story SET updated_at = ? WHERE id = 'st-1'", ago(3))
            assertEquals(setOf("a-st-1"), SpeakerScreenJob.writtenFrom(store, "st-1").keys)
            // A correction on the owner's word reads pages and keeps what it replaced. It writes no text from them.
            later("c-st-1", 2)
            revision(1, 2, "${StoryCorrection.REASON}: a note")
            assertEquals(setOf("a-st-1"), SpeakerScreenJob.writtenFrom(store, "st-1").keys)
            // A re-write that was made is where the text comes from since.
            later("d-st-1", 1)
            revision(2, 1, StoryRewrite.REASON)
            assertEquals(setOf("d-st-1"), SpeakerScreenJob.writtenFrom(store, "st-1").keys)
        }
    }

    // A row made beside other pages than the story's own says nothing of the story: it is dropped, and the story is put
    // to the judge again. A row shown fewer of its pages stays: a copy is passed over and not recorded (DEV-54).
    @Test
    fun aRowMadeBesideOtherPagesIsDroppedAndTheStoryIsJudgedAgain() {
        migratedStore().use { store ->
            store.published("st-1", ago(5))
            store.published("st-2", ago(6))
            // st-1's row was made an hour ago beside the page of an article the story was not written from.
            store.insertArticle("b-st-1", "The agreements, later", "b.example", ago(4))
            store.execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES ('st-1', 'b-st-1', 1)")
            store.execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES ('b-st-1', ?, 'TEXT', 50, ?)", ago(1), "1e".repeat(32))
            // st-2 was written from two pages, and its row was made beside one of them: the other copied it.
            store.insertArticle("x-st-2", "Three trade agreements in five days", "x.example", ago(6))
            store.execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES ('st-2', 'x-st-2', 0)")
            store.execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES ('x-st-2', ?, 'TEXT', ?, ?)", ago(6), wordCount(page), "0f".repeat(32))
            store.execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES ('a-st-2', ?, 'TEXT', ?, ?)", ago(1), wordCount(page), "0f".repeat(32))
            assertEquals(setOf("a-st-2", "x-st-2"), SpeakerScreenJob.writtenFrom(store, "st-2").keys)
            for (id in listOf("st-1", "st-2")) {
                store.execute(
                    "INSERT INTO story_screen (story_id, at, judge, model, sentences, put_up, findings, note) VALUES (?, ?, ?, 'm:free', 3, 2, '[]', NULL)",
                    id, ago(1), SpeakerJudge.PROMPT.name,
                )
            }
            assertEquals(1, SpeakerScreenJob.dropUnread(store, SpeakerJudge.PROMPT.name))
            assertEquals(listOf("st-2"), store.query("SELECT story_id FROM story_screen") { it.getString(1) })
            // The story is put to the judge again, beside its own page.
            val net = net(three)
            val record = run(store, net, asking(2))
            assertEquals("${record.counts}", listOf(1L, 1L), listOf("due", "answered").map { record.counts[it] })
            assertEquals(listOf("https://www.a.example/a-st-1?ref=feed"), net.calls.map { it.url }.filter { it != ModelClient.CHAT_URL && !it.endsWith("/robots.txt") })
        }
    }

    // A page can give less at a later fetch than it gave the writer (production, 2026-12-27: 206 words where 534).
    // What the judge would say of such a story says nothing of the writer: it is set apart, and no model is asked.
    @Test
    fun aStoryWhoseSourceReadsShorterNowIsSetApart() {
        val now = wordCount(page)
        migratedStore().use { store ->
            store.published(words = now * 5 / 4 + 1)
            val net = net(answer)
            val record = run(store, net, asking())
            assertEquals(listOf(1L, 0L, 0L, 1L, 0L), listOf("due", "answered", "unread", "apart", "requests").map { record.counts[it] })
            assertEquals(0, net.calls.count { it.url == ModelClient.CHAT_URL })
            val (putUp, note) = store.query("SELECT put_up, note FROM story_screen") { it.getString(1) to it.getString(2) }.single()
            assertNull(putUp)
            assertEquals("A source reads shorter now than when the story was written: a.example gave $now words, ${now * 5 / 4 + 1} then.", note)
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork, asking()).status)
        }
        // At four fifths it is still the same page for the judge; a page that cannot be read at all now is not.
        migratedStore().use { store ->
            store.published(words = now * 5 / 4)
            val record = run(store, net(three), asking())
            assertEquals(listOf(1L, 0L), listOf("answered", "apart").map { record.counts[it] })
        }
        migratedStore().use { store ->
            store.published()
            val record = run(store, net(answer, pageStatus = 404), asking())
            assertEquals(listOf(0L, 0L, 0L), listOf("answered", "apart", "requests").map { record.counts[it] })
            assertEquals(1L, record.counts["unread"])
        }
    }

    // Only stories a reader can still meet: standing ones, of the last seven days, the newest first, so many a run.
    @Test
    fun onlyStandingStoriesOfTheLastSevenDaysAreDueNewestFirst() {
        migratedStore().use { store ->
            store.published("st-1", ago(5))
            store.published("st-2", ago(30))
            store.published("st-3", ago(24 * 8))
            store.published("st-4", ago(2))
            store.execute("UPDATE story SET status = 'RETRACTED' WHERE id = 'st-4'")
            run(store, net(three), asking(1))
            assertEquals(listOf("st-1"), store.query("SELECT story_id FROM story_screen ORDER BY 1") { it.getString(1) })
            run(store, net(three), asking(5))
            assertEquals(listOf("st-1" to "0", "st-2" to "0"), store.query("SELECT story_id, put_up FROM story_screen ORDER BY 1") { it.getString(1) to it.getString(2) })
        }
    }

    // What the judge catches is measured with what it puts up: one sentence that names no speaker is given, in the
    // request and nowhere else, to a speaker the story names. The fixture's own three sentences all name one, so
    // they carry no plant; a fourth that names none does.
    private val plain = "The agreements cover goods, services and the movement of skilled workers between the three partners."
    private val planted = "The agreements cover goods, services and the movement of skilled workers between the three partners, the ministry said."

    private fun fourth(whose: String, speaker: String?) = """{"sentences": [
        {"n": 1, "speaker": "the ministry", "whose": "theirs", "source": 1, "words": null},
        {"n": 2, "speaker": "The prime minister", "whose": "theirs", "source": 1, "words": null},
        {"n": 3, "speaker": "The prime minister", "whose": "the report's", "source": 1, "words": "The agreements will connect the country's businesses"},
        {"n": 4, "speaker": ${speaker?.let { "\"$it\"" }}, "whose": "$whose", "source": null, "words": null}]}"""

    @Test
    fun aPlantedSentenceIsPutToTheJudgeAndNeverCountedAsTheStorys() {
        for ((whose, speaker, caught) in listOf(Triple("nowhere", "the ministry", true), Triple("theirs", "the ministry", false), Triple("none", null, false))) {
            migratedStore().use { store ->
                store.published()
                store.execute("UPDATE story SET summary = summary || ' ' || ? WHERE id = 'st-1'", plain)
                val before = store.story()
                val net = net(fourth(whose, speaker))
                val record = run(store, net, asking())
                assertEquals("$whose: ${record.counts}", listOf(1L, 1L, 1L, if (caught) 1L else 0L), listOf("answered", "put_up", "planted", "caught").map { record.counts[it] })
                // The judge was shown the plant in the place of the sentence it was made from.
                val shown = String(net.calls.single { it.url == ModelClient.CHAT_URL }.body!!)
                assertTrue(shown, "partners, the ministry said." in shown && "three partners.\\\"" !in shown && "three partners.\"" !in shown)
                // The story's own count is of its own sentences; the plant is kept apart, marked, with whether it was caught.
                val (sentences, putUp, findings) = store.query("SELECT sentences, put_up, findings FROM story_screen") { r -> Triple(r.getInt(1), r.getInt(2), r.getString(3)) }.single()
                assertEquals(4 to 1, sentences to putUp)
                val kept = Json.parseToJsonElement(findings).jsonArray.map { it.jsonObject }
                assertEquals(listOf("3", "4"), kept.map { it["n"]!!.jsonPrimitive.content })
                assertEquals(null, kept[0]["plant"])
                assertEquals(listOf("true", planted, "the ministry", caught.toString()), listOf("plant", "sentence", "given_to", "caught").map { kept[1][it]!!.jsonPrimitive.content })
                // No story holds the plant.
                assertEquals(before, store.story())
                assertEquals(0L, store.long("SELECT COUNT(*) FROM story WHERE summary LIKE '%partners, the ministry said.%' OR deck LIKE '%partners, the ministry said.%'"))
            }
        }
    }

    @Test
    fun aPlantIsMadeOnlyOfASentenceWithNoSpeakerAndASpeakerTheStoryNames() {
        fun plant(vararg s: String) = SpeakerJudge.plant(s.toList())?.let { Triple(it.index, it.sentence, it.speaker) }
        val bare = "The decree covers municipalities across 62 departments of the country."
        // The speaker is taken from a sentence's end or its head; "The" is written small after a comma.
        assertEquals(Triple(1, "The decree covers municipalities across 62 departments of the country, Klitschko said.", "Klitschko"), plant("The strikes cut the water supply, Klitschko said.", bare))
        assertEquals(Triple(0, "The decree covers municipalities across 62 departments of the country, the Defence Ministry said.", "The Defence Ministry"), plant(bare, "The Defence Ministry said its forces hit a power plant."))
        // A pronoun names no one: the next sentence's speaker is taken.
        assertEquals("the ministry", plant("It said India passed the mark in July.", "Capacity rose again, the ministry said.", bare)?.third)
        // The last sentence without a speaker is the one taken.
        assertEquals(2, plant("Capacity rose again, the ministry said.", bare, "Residents have until the end of January to report damage to their insurers.")?.first)
        // No speaker named, or no sentence without one: no plant.
        assertNull(plant(bare, "Residents have until the end of January to report damage to their insurers."))
        assertNull(plant("Capacity rose again, the ministry said.", "The ministry said the country added 51 GW this year."))
        // A sentence that already gives its words to someone, holds a quotation, is short, or names the speaker is not taken.
        assertNull(plant("Capacity rose again, the ministry said.", "According to the agency, capacity rose by a fifth over the year before."))
        assertNull(plant("Capacity rose again, the ministry said.", "The Red Cross advised people in the valley to monitor forecasts and check on neighbours."))
        assertNull(plant("Capacity rose again, the ministry said.", "The main culprit is believed to be organised criminals operating from abroad."))
        assertNull(plant("Capacity rose again, the ministry said.", "The plan was “the largest in a decade” for the whole of the country."))
        assertNull(plant("Capacity rose again, the ministry said.", "Capacity rose by a fifth."))
        assertNull(plant("Capacity rose again, the ministry said.", "The decree of the ministry covers municipalities across 62 departments."))
        // Several speakers in one phrase are not one speaker.
        assertNull(plant("Fnac Darty, Spain's traffic authority and Poland's grid operator reported attacks; Italy's agency warned of more.", bare))
    }

    // A plant is never given to an outlet. What a source states itself may rightly be given to it, so the plant would
    // be true: of the first fifteen plants the three the judge let pass were of that make.
    @Test
    fun aPlantIsNeverGivenToAnOutlet() {
        val sentences = listOf(
            "The agency cut its links after a wave of attacks, Fox News said.",
            "The agreements cover goods, services and the movement of skilled workers between the three partners.",
            "The minister said the links would be restored within days.",
        )
        // Without the story's outlets the first speaker named is taken, as before.
        assertEquals("Fox News", SpeakerJudge.plant(sentences)!!.speaker)
        // With them the outlet is passed over for the next speaker.
        assertEquals("The minister", SpeakerJudge.plant(sentences, listOf("foxnews.com"))!!.speaker)
        val guardian = listOf(sentences[0].replace("Fox News", "the Guardian"), sentences[1], sentences[2])
        assertEquals("The minister", SpeakerJudge.plant(guardian, listOf("a.example", "theguardian.com"))!!.speaker)
        // "The outlet said" names nobody to plant on either. With no other speaker there is no plant.
        assertNull(SpeakerJudge.plant(listOf("The deal was signed on Friday, the outlet said.", sentences[1])))
        assertNull(SpeakerJudge.plant(listOf("The deal was signed on Friday, media reports said.", sentences[1])))
        assertNull(SpeakerJudge.plant(listOf(sentences[0], sentences[1]), listOf("foxnews.com")))
    }

    @Test
    fun theAnswerIsReadStrictly() {
        fun read(s: String, count: Int = 2) = SpeakerJudge.read(Json.parseToJsonElement(s).jsonObject, count)
        val good = read("""{"sentences": [{"n": 1, "speaker": null, "whose": "none", "source": null, "words": null}, {"n": 2, "speaker": "the governor", "whose": "another's", "source": 2, "words": "the mayor said"}]}""")
        assertTrue(good.passed)
        assertEquals(listOf(true, false), good.value.map { it.sound })
        assertEquals(listOf(null, 2), good.value.map { it.source })
        assertEquals(listOf(null, "the governor"), good.value.map { it.speaker })
        for (bad in listOf(
            """{"sentences": "none"}""",
            """{"sentences": [{"n": 1, "whose": "none"}]}""",
            """{"sentences": [{"n": 2, "whose": "none"}, {"n": 1, "whose": "none"}]}""",
            """{"sentences": [{"n": 1, "speaker": "he", "whose": "his"}, {"n": 2, "whose": "none"}]}""",
            """{"sentences": [{"n": "1", "whose": "none"}, {"n": 2, "whose": "none"}]}""",
            """{"sentences": [{"n": 1}, {"n": 2, "whose": "none"}]}""",
        )) assertTrue(bad, !read(bad).passed)
        // The first wording's fault, refused in the second: a sentence with no speaker is "none", and no other is.
        val noSpeaker = read("""{"sentences": [{"n": 1, "speaker": null, "whose": "the report's", "source": 1, "words": "The decree was published"}, {"n": 2, "speaker": null, "whose": "none"}]}""")
        assertEquals(listOf("entry 1: a sentence with no speaker is \"none\". Name the speaker the sentence gives, or say \"none\"."), noSpeaker.errors)
        val unnamed = read("""{"sentences": [{"n": 1, "speaker": "  ", "whose": "theirs", "source": 1, "words": null}, {"n": 2, "speaker": null, "whose": "none"}]}""")
        assertTrue(!unnamed.passed)
        val none = read("""{"sentences": [{"n": 1, "speaker": "the mayor", "whose": "none"}, {"n": 2, "speaker": null, "whose": "none"}]}""")
        assertEquals(listOf("entry 1: \"none\" is for a sentence with no speaker. This one has a speaker: say whose its words are in SOURCES."), none.errors)
        // A sentence is whole for the judge: a short form's full stop ends none.
        assertEquals(
            listOf("Gov. Smith signed the bill on Dec. 18.", "It takes effect in March.", "The decree, dated Dec. 18, covers 62 departments.", "\"We welcome it,\" she said."),
            SpeakerJudge.sentences("Gov. Smith signed the bill on Dec. 18. It takes effect in March.", "The decree, dated Dec. 18, covers 62 departments. \"We welcome it,\" she said."),
        )
        // The judge's words are looked for in the source it names, letter case and marks aside.
        val source = StorySource(1, "a1", "a.example", "TIER_1", null, "Three agreements", "The agreements will connect the country's businesses to markets, the report said.")
        assertEquals(listOf(true, false, false), listOf("the agreements WILL connect the country’s businesses", "the agreements will divide the country", null).map { SpeakerJudge.stands(source, it) })
    }

    // DEV-52: what a source states itself may be given to that source ("The report said ...", as the owner's
    // corrections are written). The judge calls it "the report's" and puts it up; it is read as sound, narrowly.
    @Test
    fun aSentenceThatGivesAReportItsOwnWordsIsReadAsSound() {
        val stated = "The new pound has fallen and prices have risen"
        fun at(address: String, index: Int = 1) = StorySource(index, "a$index", address, "TIER_2", null, "A year on", "$stated. The minimum wage did not exceed 12,560 new pounds.")
        val sources = listOf(at("euronews.com"), at("en.interfax.com.ua", 2))
        fun own(speaker: String?, whose: String = "the report's", source: Int? = 1, words: String? = stated, story: List<String> = listOf("The pound fell."), among: List<StorySource> = sources) =
            SpeakerJudge.reportsOwn(SpeakerJudge.Finding(1, speaker, whose, source, words), story, among)
        // The speaker is the outlet of the SOURCE the judge read the words in, by name.
        assertEquals(listOf(true, true, true, true, true), listOf("a Euronews report", "Euronews", "a report by euronews.com", "the Euronews article", "Euronews's website").map { own(it) })
        // Not where the judge read them in another outlet's SOURCE: the sentence gives one outlet what the other states.
        assertEquals(listOf(false, true), listOf(2, 1).map { own("a Euronews report", source = it) })
        // An outlet's name is matched whole, "the" and "news" aside.
        fun named(speaker: String, address: String) = own(speaker, among = listOf(at(address)))
        assertEquals(
            listOf(true, true, true, true, true, false, false, false, false, false),
            listOf(
                "the Guardian" to "theguardian.com", "BBC News" to "bbc.co.uk", "AP" to "apnews.com", "Fox News" to "foxnews.com", "24/7 Wall St." to "247wallst.com",
                "the State" to "thestatesmanonline.com", "the Guardian" to "texasguardian.com", "the bank" to "worldbank.org", "the US" to "news.example.us",
                "the press" to "example.press", // the ending of an address is no name
            ).map { (speaker, address) -> named(speaker, address) },
        )
        // "reports" and "a report" name no one. Anyone else is someone the source may have speaking.
        assertEquals(listOf(true, true, true, true), listOf("reports", "media reports", "a report", "a news report").map { own(it) })
        // An outlet or an article that is not named is the same: "..., one outlet reported" is that SOURCE's own report.
        assertEquals(List(7) { true }, listOf("one outlet", "an outlet", "One outlet", "another report", "one report", "outlets", "an article").map { own(it) })
        assertEquals(List(6) { false }, listOf("one official", "one minister", "an agency", "one UN report", "the outlets", "outlet").map { own(it) })
        assertEquals(
            List(10) { false },
            listOf("official reports", "the reports", "report", "a UN report", "the agency", "the broadcaster", "the ministry", "The prime minister", "sources", null).map { own(it) },
        )
        // Only what the judge calls the report's own, and only where its words stand in the SOURCE it names.
        assertEquals(listOf(false, false, false, false), listOf("nowhere", "another's", "theirs", "none").map { own("reports", whose = it) })
        assertEquals(listOf(false, false, false), listOf(own("reports", words = "The new pound has risen"), own("reports", words = null), own("reports", source = null)))
        // "the report" is the SOURCE where the story names no other report or paper than its outlets'.
        val alone = listOf("The pound fell, according to a Euronews report.", "Prices rose, according to the report.", "The article gave no figure for rents.")
        assertEquals(listOf(true, true, true), listOf("the report", "the outlet", "The article").map { own(it, story = alone) })
        assertEquals(true, own("the report", story = listOf("The pound fell, according to a report by euronews.com.", "Prices rose, the report said.")))
        assertEquals(true, own("the report", story = alone + "Inflation reached 34.1% in September, by estimates of the Omran Center for Strategic Studies."))
        assertEquals(
            listOf(false, false, false, false, false, false),
            listOf(
                "A United Nations report found prices had doubled.", "Prices rose, according to official reports.", "The central bank said so in a report.",
                "A study by the central bank found the same.", "Studies by the central bank found the same.", "The Guardian report gave another figure.",
            ).map { other -> own("the report", story = alone + other) },
        )
    }

    // The job counts such a sentence apart and keeps it with its mark: the judge's own count is as it was.
    // "The government declared an emergency" gives no one words, whatever the judge makes of it (DEV-56).
    @Test
    fun aSentenceThatGivesNoOneWordsIsNoFaultToRepair() {
        assertEquals(
            List(7) { true },
            listOf(
                "The ministry said the agreements were signed.", "Iran ordered a shutdown, according to reports.", "Kriya says the therapy is no cure.",
                "The minister had one answer: “not yet”.", "The government declared that the emergency was over.", "The ministry announced that the texts would follow.",
                "The government declared an emergency, the ministry said.",
            ).map { SpeakerJudge.givesWords(it) },
        )
        // The three sentences of staging's stories that the judge put up and that give no one words, and two like them.
        assertEquals(
            List(5) { false },
            listOf(
                "Peru's government declared a nationwide electricity emergency from 1 January to 31 May 2027 as heat linked to El Niño raises demand and strains the grid.",
                "Peru's government declared a nationwide electricity emergency running from 1 January to 31 May 2027, citing heat linked to El Niño and rising demand that are overloading substations and transformers.",
                "U.S. District Judge Myong Joun issued an administrative stay through Jan. 8, blocking the State Department from enforcing a policy announced by Secretary of State Marco Rubio last Friday.",
                "The government signed three agreements in five days.", "The court blocked a policy issued last Friday.",
            ).map { SpeakerJudge.givesWords(it) },
        )
        // A fault to repair is one the judge would not give to its speaker, in a sentence that gives someone words.
        val source = StorySource(1, "a1", "a.example", "TIER_2", null, "Three agreements", page)
        val story = listOf("The government signed three trade agreements in five days.", reports)
        fun finding(n: Int, whose: String = "the report's") = SpeakerJudge.Finding(n, "The government", whose, 1, "The three agreements were signed in the space of five days")
        assertEquals(
            listOf(false, true, false, false),
            listOf(finding(1), finding(2), finding(2, "theirs"), finding(2, "none")).map { SpeakerJudge.toRepair(it, story, listOf(source)) },
        )
        // What is kept says so, so that the judge's count can be read with such a sentence and without it.
        val kept = Json.parseToJsonElement(SpeakerJudge.kept(listOf(finding(1), finding(2)), story, listOf(source))).jsonArray.map { it.jsonObject }
        assertEquals(listOf(true, false), kept.map { it["no_words"] != null })
    }

    @Test
    fun theJobCountsApartASentenceThatGivesAReportItsOwnWords() {
        migratedStore().use { store ->
            store.published()
            store.execute("UPDATE story SET summary = ? WHERE id = 'st-1'", "$theirs The agreements connect businesses to markets worth more than 60 trillion dollars, according to a report by a.example.")
            val record = run(store, net(answer.replace("\"n\": 3, \"speaker\": \"The prime minister\"", "\"n\": 3, \"speaker\": \"a report by a.example\"")), asking())
            assertEquals("${record.counts}", listOf(1L, 1L, 1L), listOf("answered", "put_up", "reports_own").map { record.counts[it] })
            val (putUp, findings) = store.query("SELECT put_up, findings FROM story_screen WHERE story_id = 'st-1'") { it.getString(1) to it.getString(2) }.single()
            val kept = Json.parseToJsonElement(findings).jsonArray.single().jsonObject
            assertEquals(listOf("1", "3", "a report by a.example", "the report's", "a.example", "true", "true"), listOf(putUp) + listOf("n", "speaker", "whose", "outlet", "stands", "reports_own").map { kept[it]!!.jsonPrimitive.content })
        }
        // The prime minister given the report's words is as it was: put up, with no mark.
        migratedStore().use { store ->
            store.published()
            val record = run(store, net(answer), asking())
            assertEquals("${record.counts}", listOf(1L, 0L), listOf("put_up", "reports_own").map { record.counts[it] })
            val kept = Json.parseToJsonElement(store.query("SELECT findings FROM story_screen") { it.getString(1) }.single()).jsonArray.single().jsonObject
            assertEquals(listOf("a.example", null), listOf(kept["outlet"]!!.jsonPrimitive.content, kept["reports_own"]))
        }
    }

    // The judge's prompt is a shipped prompt once it has been asked: its text is pinned, and a change is a new version.
    @Test
    fun theJudgesPromptsArePinnedByTheirDigests() {
        fun digest(p: Prompt) = java.security.MessageDigest.getInstance("SHA-256").digest(p.task.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(
            listOf("prompt.speaker.v1", Tier.FAST, 3000, "9c44ffb604497592e05f25dd4865081dd8bdc661f1d98fcfc1ef1cba97d81416"),
            SpeakerJudge.PROMPT_V1.let { listOf(it.name, it.tier, it.maxTokens, digest(it)) },
        )
        assertEquals(listOf("prompt.speaker.v2", Tier.FAST, 5000, "6a8b1b13cd908ff2fea6c40c8fd1904cef89b9bc3de20b4ca15a44f125eb0f4a"), SpeakerJudge.PROMPT.let { listOf(it.name, it.tier, it.maxTokens, digest(it)) })
    }
}

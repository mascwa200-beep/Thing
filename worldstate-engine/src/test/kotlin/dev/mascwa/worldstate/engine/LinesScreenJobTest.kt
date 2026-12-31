package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * The reader of every line as a screen of a profile's own new stories (U-49, DEV-59): it keeps what it says for a
 * reading by hand, and changes nothing.
 */
class LinesScreenJobTest {
    private val now = Instant.parse("2026-12-30T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "abcdef0123456789".repeat(4)).joinToString("-")
    private fun at(hours: Long) = now.plus(Duration.ofHours(hours)).toString()

    private val page = "The ministry published its review of the year on Monday, and the figures in it are the ministry's own. " +
        "Capacity rose by a fifth, the ministry said, with most of the new plant built in the north of the country and along its coast. " +
        "However, the grid is strained and wind farms are often switched off. " +
        "Engineers who work on the lines have asked for years for more of them, and for stores of power beside the largest farms. " +
        "The review does not say when the lines that were promised three years ago are to be built, or who is to pay for them."

    /** A standing story whose text was written at [written] from one article of [outlet]. Its eight lines are the bench test's. */
    private fun Store.published(id: String = "st-1", written: String = at(-5), outlet: String = "a.example") {
        insertArticle("a-$id", "Capacity rises by a fifth", outlet, written)
        execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES (?, ?, 'TEXT', ?, ?)", "a-$id", written, wordCount(page), "0f".repeat(32))
        insertCluster("c-$id", written, written, story = id)
        insertMember("c-$id", "a-$id", "SEED", written)
        execute(
            """
            INSERT INTO story (id, cluster_id, status, headline, deck, summary, broadcast_script, crawl, world_line, primary_role,
                               primary_system, breadth, depth, durability, magnitude, velocity, unconfirmed, first_reported_at, published_at, updated_at, model, prompt)
            VALUES (?, ?, 'LIVE', 'Capacity rises by a fifth', 'The ministry gave the year''s figures.', 'Capacity rose by a fifth, the ministry said. Wind farms are often switched off.',
                    'Capacity rose by a fifth. The ministry said the grid is strained.', 'WORLD DETAIL Capacity rises by a fifth', 'Too early to say.', 'WORLD_DETAIL',
                    'LABOR_ECONOMY', 2, 1, 2, 'WAVE', 'MONTHS', 1, ?, ?, ?, 'm:free', 'prompt.story.v10')
            """,
            id, "c-$id", written, written, written,
        )
        execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, 1)", id, "a-$id")
    }

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    /** The reader's answer for the story's eight lines: the script's second sentence is a speaker's fault. */
    private val read = buildJsonObject {
        put("lines", buildJsonArray {
            for (n in 1..8) add(buildJsonObject {
                put("n", n)
                when (n) {
                    4 -> { put("verdict", "ok"); put("part", JsonNull); put("source", JsonNull); put("words", JsonNull); put("why", JsonNull) }
                    6 -> {
                        put("verdict", "speaker"); put("part", "The ministry said the grid is strained"); put("source", 1)
                        put("words", "However, the grid is strained and wind farms are often switched off"); put("why", "The report says it in its own voice.")
                    }
                    else -> { put("verdict", "ok"); put("part", JsonNull); put("source", 1); put("words", "Capacity rose by a fifth, the ministry said"); put("why", JsonNull) }
                }
            })
        })
    }.toString()

    /** A network with the outlets' pages and a model that gives [answers] in turn; the pages of [down] answer 500. */
    private fun net(vararg answers: String, down: String? = null): FakeTransport {
        var i = 0
        return FakeTransport { call ->
            when {
                call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                call.url == ModelClient.CHAT_URL -> completion(answers[minOf(i++, answers.size - 1)])
                down != null && down in call.url -> HttpAnswer(500)
                else -> HttpAnswer(200, mapOf("Content-Type" to listOf("text/html")), "<html><body><article><p>$page</p></article></body></html>".toByteArray())
            }
        }
    }

    private fun on(perRun: JsonElement = JsonPrimitive(2), ceiling: Int? = null) = stagingWithTestModels(
        pipeline = mapOf(LinesJudge.SCREEN_KEY to perRun),
        models = if (ceiling == null) emptyMap() else mapOf("daily_request_ceiling" to JsonPrimitive(ceiling)),
    )

    private fun run(store: Store, net: Transport, config: EffectiveConfig = on()) =
        JobRunner(store, config, clock, null).run(LinesScreenJob.NAME, LinesScreenJob.TIMEOUT, LinesScreenJob(net, key, {}) { Fetcher(net, "world-state-engine/1", 6000) })

    private fun Store.rows() = query("SELECT story_id, judge, version, model, items, pages, put_up, answer, note, at FROM lines_screen ORDER BY at, story_id") { r -> (1..10).map { r.getString(it) } }
    private fun Store.story(id: String = "st-1") = query("SELECT * FROM story WHERE id = ?", id) { r -> (1..r.metaData.columnCount).map { r.getString(it) } }.single()
    private fun FakeTransport.asked() = calls.filter { it.url == ModelClient.CHAT_URL }.map { String(it.body!!) }

    @Test
    fun aNewStoryIsPutToTheReaderBesideItsPagesAndWhatItSaysIsKept() {
        migratedStore().use { store ->
            store.published()
            val before = store.story()
            val net = net(read)
            val record = run(store, net)
            assertEquals(JobStatus.OK, record.status)
            assertEquals(
                "${record.counts}", listOf(1L, 1L, 0L, 0L, 1L, 0L, 1L),
                listOf("due", "answered", "waiting", "apart", "put_up", "unusable", "requests").map { record.counts[it] },
            )
            val row = store.rows().single()
            assertEquals(listOf("st-1", LinesJudge.PROMPT.name, "1", "test/fast-model:free", "1", null), listOf(row[0], row[1], row[2], row[3], row[6], row[8]))
            // Every line it was shown, with the field it stands in.
            assertEquals(
                listOf("headline", "deck", "crawl", "world_line", "broadcast_script", "broadcast_script", "summary", "summary"),
                Json.parseToJsonElement(row[4]!!).jsonArray.map { it.jsonObject["field"]!!.jsonPrimitive.content },
            )
            // What the page gave: a count of words and a digest, and none of its text.
            val p = Json.parseToJsonElement(row[5]!!).jsonArray.single().jsonObject
            assertEquals(listOf("a.example", "${wordCount(page)}"), listOf("outlet", "words").map { p[it]!!.jsonPrimitive.content })
            assertTrue(row[5]!!, Regex("[0-9a-f]{64}").matches(p["sha256"]!!.jsonPrimitive.content) && "grid" !in row[5]!!)
            // The line put up keeps the words it was put up for. A line that was passed keeps none of the page's words.
            val kept = Json.parseToJsonElement(row[7]!!).jsonArray.map { it.jsonObject }
            assertEquals(8, kept.size)
            assertEquals(
                listOf("6", "speaker", "The ministry said the grid is strained", "However, the grid is strained and wind farms are often switched off"),
                listOf("n", "verdict", "part", "words").map { kept[5][it]!!.jsonPrimitive.content },
            )
            assertEquals(setOf("n", "verdict", "source", "stands"), kept[0].keys)
            assertTrue(row[7]!!, "Capacity rose by a fifth, the ministry said" !in row[7]!!)
            // The reader was shown the story's lines and the page.
            val asked = net.asked().single()
            assertTrue(asked, listOf("LINES", "Capacity rises by a fifth", "Wind farms are often switched off.", "However, the grid is strained", "a.example").all { it in asked })
            // The story stands as it stood.
            assertEquals(before, store.story())
            // And it is put to the reader once.
            val again = run(store, NoNetwork)
            assertEquals(JobStatus.SKIPPED, again.status)
            assertEquals("No story waits for the reader of every line.", again.error)
        }
    }

    @Test
    fun whereTheNumberIsNotSetNoStoryIsPutToTheReader() {
        migratedStore().use { store ->
            store.published()
            val off = JobRunner(store, ConfigLoader.load("production"), clock, null)
                .run(LinesScreenJob.NAME, LinesScreenJob.TIMEOUT, LinesScreenJob(NoNetwork, key, {}) { Fetcher(NoNetwork, "world-state-engine/1", 6000) })
            assertEquals(JobStatus.SKIPPED, off.status)
            assertTrue(off.error, off.error!!.contains("pipeline.lines_screen_per_run"))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM lines_screen"))
            // And none without a key.
            assertEquals(JobStatus.SKIPPED, JobRunner(store, on(), clock, null).run(LinesScreenJob.NAME, LinesScreenJob.TIMEOUT, LinesScreenJob(NoNetwork, null, {}) { Fetcher(NoNetwork, "x", 6000) }).status)
        }
        // Production's profile does not set it: whether its stories are screened is the owner's word. Staging asks about two a run.
        assertEquals(listOf(0, 2), listOf("production", "staging").map { LinesJudge.screenPerRun(ConfigLoader.load(it)) })
        for (bad in listOf(JsonPrimitive(7), JsonPrimitive(-1), JsonPrimitive("2"), JsonPrimitive(1.5))) {
            val e = assertThrows(ConfigError::class.java) { LinesJudge.screenPerRun(on(bad)) }
            assertEquals("pipeline.lines_screen_per_run must be a whole number from 0 to 6, not $bad.", e.message)
        }
    }

    @Test
    fun aStoryIsReadOnceForEachWritingOfItsText() {
        migratedStore().use { store ->
            store.published()
            assertEquals(1L, run(store, net(read)).counts["answered"])
            // A correction is not a writing: the story is not due again.
            store.execute("INSERT INTO story_revision (story_id, version, replaced_at, reason, story, sources) VALUES ('st-1', 1, ?, 'Corrected on the owner''s word.', '{}', '[]')", at(1))
            store.execute("UPDATE story SET version = 2 WHERE id = 'st-1'")
            clock.instant = now.plus(Duration.ofHours(2))
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork).status)
            // A re-write is: the text is new, and so are the pages it was written from.
            store.execute("INSERT INTO story_revision (story_id, version, replaced_at, reason, story, sources) VALUES ('st-1', 2, ?, ?, '{}', '[]')", at(3), StoryRewrite.REASON)
            store.execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES ('a-st-1', ?, 'TEXT', ?, ?)", at(3), wordCount(page), "0f".repeat(32))
            store.execute("UPDATE story SET version = 3 WHERE id = 'st-1'")
            clock.instant = now.plus(Duration.ofHours(4))
            assertEquals(1L, run(store, net(read)).counts["answered"])
            assertEquals(listOf("1", "3"), store.rows().map { it[2] })
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork).status)
        }
        // A story whose text is older than the window is left.
        migratedStore().use { store ->
            store.published(written = now.minus(LinesJudge.SCREEN_WINDOW).minusSeconds(1).toString())
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork).status)
        }
    }

    @Test
    fun theNewestAreAskedFirstAndAStoryThatCannotBeReadKeepsNoOtherWaiting() {
        migratedStore().use { store ->
            store.published("st-1", written = at(-1), outlet = "down.example")
            store.published("st-2", written = at(-3))
            store.published("st-3", written = at(-6))
            // One a run. The newest cannot be read: it keeps no row and waits, and the next is asked about.
            val first = run(store, net(read, down = "down.example"), on(JsonPrimitive(1)))
            assertEquals("${first.counts}", listOf(3L, 1L, 1L, 1L), listOf("due", "answered", "waiting", "requests").map { first.counts[it] })
            assertEquals(listOf("st-2"), store.rows().map { it[0] })
            // When its page answers again it is the first to be asked about.
            val second = run(store, net(read), on(JsonPrimitive(1)))
            assertEquals("${second.counts}", listOf(2L, 1L, 0L), listOf("due", "answered", "waiting").map { second.counts[it] })
            assertEquals(setOf("st-1", "st-2"), store.rows().map { it[0] }.toSet())
        }
        // A page that reads much shorter now than it read to the writer. While the story's text is young it waits, with no row: an
        // outlet that does not answer now often answers an hour later. Past six hours it is set apart with a note. The reader is not asked.
        migratedStore().use { store ->
            store.published()
            store.execute("UPDATE source_fetch SET words = ?", wordCount(page) * 3)
            val net = net(read)
            val waits = run(store, net)
            assertEquals("${waits.counts}", listOf(1L, 0L, 1L, 0L, 0L), listOf("due", "answered", "waiting", "apart", "requests").map { waits.counts[it] })
            assertEquals(0L, store.long("SELECT COUNT(*) FROM lines_screen"))
            clock.instant = now.plus(Duration.ofHours(2))
            val record = run(store, net)
            assertEquals("${record.counts}", listOf(1L, 0L, 0L, 1L, 0L), listOf("due", "answered", "waiting", "apart", "requests").map { record.counts[it] })
            assertEquals(emptyList<String>(), net.asked())
            val row = store.rows().single()
            assertEquals(listOf(null, null, "[]"), listOf(row[3], row[6], row[7]))
            assertTrue(row[8], row[8]!!.startsWith("A source reads shorter now"))
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork).status)
        }
        // And a story none of whose pages can be read: it waits while its text is young, and is then set apart as unread.
        migratedStore().use { store ->
            clock.instant = now
            store.published(outlet = "down.example")
            val net = net(read, down = "down.example")
            assertEquals(1L, run(store, net).counts["waiting"])
            assertEquals(0L, store.long("SELECT COUNT(*) FROM lines_screen"))
            clock.instant = now.plus(Duration.ofHours(2))
            assertEquals(1L, run(store, net).counts["apart"])
            assertEquals(SpeakerScreenJob.UNREAD, store.rows().single()[8])
            assertEquals(emptyList<String>(), net.asked())
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork).status)
        }
    }

    @Test
    fun anAnswerThatCannotBeUsedIsKeptAndTheDaysCeilingKeepsNothing() {
        // The day's ceiling of requests: there is no answer to keep, and the story waits for a later run.
        migratedStore().use { store ->
            store.published()
            val net = net(read)
            val record = run(store, net, on(ceiling = 0))
            assertEquals("${record.counts}", listOf(1L, 0L, 1L), listOf("due", "answered", "unanswered").map { record.counts[it] })
            assertEquals(emptyList<String>(), net.asked())
            assertEquals(0L, store.long("SELECT COUNT(*) FROM lines_screen"))
            assertEquals(1L, run(store, net).counts["answered"])
        }
        // An answer that cannot be read is the reader's own failure with the story, and is kept as that.
        migratedStore().use { store ->
            store.published()
            val record = run(store, net("I cannot say."))
            assertEquals("${record.counts}", listOf(1L, 0L, 1L), listOf("due", "answered", "unusable").map { record.counts[it] })
            val row = store.rows().single()
            assertEquals(listOf(null, null, "[]"), listOf(row[3], row[6], row[7]))
            assertTrue(row[8], row[8]!!.startsWith(SpeakerScreenJob.UNUSABLE))
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork).status)
        }
        // A line put up keeps at most three hundred characters of a page.
        val long = "w".repeat(LinesJudge.SCREEN_WORDS + 50)
        val one = Json.parseToJsonElement(LinesJudge.screened("""[{"n": 1, "verdict": "claim", "part": "p", "source": 1, "words": "$long", "stands": true, "why": "y"}]""")).jsonArray.single().jsonObject
        assertEquals(LinesJudge.SCREEN_WORDS, one["words"]!!.jsonPrimitive.content.length)
        assertEquals(listOf(1 to "claim"), LinesJudge.putUp("""[{"n": 1, "verdict": "claim"}, {"n": 2, "verdict": "ok"}]"""))
    }
}

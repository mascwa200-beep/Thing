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
 * A repair made from the reader's findings, tried on published stories and changing none (U-49, DEV-60).
 *
 * The fixture is the commonest fault of the stories the screen has read: a body is given what the report says in
 * its own voice. The report has "However, the grid is strained"; the script has "The ministry said the grid is
 * strained."
 */
class LinesMendTest {
    private val now = Instant.parse("2026-12-30T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "abcdef0123456789".repeat(4)).joinToString("-")
    private fun at(hours: Long) = now.plus(Duration.ofHours(hours)).toString()

    private val page = "The ministry published its review of the year on Monday, and the figures in it are the ministry's own. " +
        "Capacity rose by a fifth, the ministry said, with most of the new plant built in the north of the country and along its coast. " +
        "However, the grid is strained and wind farms are often switched off. " +
        "Engineers who work on the lines have asked for years for more of them, and for stores of power beside the largest farms. " +
        "The review does not say when the lines that were promised three years ago are to be built, or who is to pay for them."

    private val old = "The ministry said the grid is strained."

    /** A standing story written five hours ago from one article. Its script's second sentence is [old], line 6 of its eight. */
    private fun Store.published(id: String = "st-1", written: String = at(-5)) {
        insertArticle("a-$id", "Capacity rises by a fifth", "a.example", written)
        execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words, sha256) VALUES (?, ?, 'TEXT', ?, ?)", "a-$id", written, wordCount(page), "0f".repeat(32))
        insertCluster("c-$id", written, written, story = id)
        insertMember("c-$id", "a-$id", "SEED", written)
        execute(
            """
            INSERT INTO story (id, cluster_id, status, headline, deck, summary, broadcast_script, crawl, world_line, primary_role,
                               primary_system, breadth, depth, durability, magnitude, velocity, unconfirmed, first_reported_at, published_at, updated_at, model, prompt)
            VALUES (?, ?, 'LIVE', 'Capacity rises by a fifth', 'The ministry gave the year''s figures.', 'Capacity rose by a fifth, the ministry said. Wind farms are often switched off.',
                    'Capacity rose by a fifth. $old', 'WORLD DETAIL Capacity rises by a fifth', 'Too early to say.', 'WORLD_DETAIL',
                    'LABOR_ECONOMY', 2, 1, 2, 'WAVE', 'MONTHS', 1, ?, ?, ?, 'm:free', 'prompt.story.v10')
            """,
            id, "c-$id", written, written, written,
        )
        execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, 1)", id, "a-$id")
    }

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    /** The reader's answer for the story's eight lines; line 6 is given [verdict], with [part] as the words of it that fail. */
    private fun reading(verdict: String = "ok", part: String? = null) = buildJsonObject {
        put("lines", buildJsonArray {
            for (n in 1..8) add(buildJsonObject {
                put("n", n)
                if (n == 6 && verdict != "ok") {
                    put("verdict", verdict); put("part", part); put("source", 1)
                    put("words", "However, the grid is strained and wind farms are often switched off"); put("why", "The report says it in its own voice.")
                } else {
                    put("verdict", "ok"); put("part", JsonNull); put("source", JsonNull); put("words", JsonNull); put("why", JsonNull)
                }
            })
        })
    }.toString()

    /** The writer's answer: line 6 written again as [text]. */
    private fun mended(text: String, n: Int = 6) = """{"lines": [{"n": $n, "text": "$text"}]}"""

    /** A network with the outlet's page, which reads [text], and models that give [answers] in turn; [down]: the page answers 500. */
    private fun net(vararg answers: String, text: String = page, down: Boolean = false): FakeTransport {
        var i = 0
        return FakeTransport { call ->
            when {
                call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                call.url == ModelClient.CHAT_URL -> completion(answers[minOf(i++, answers.size - 1)])
                down -> HttpAnswer(500)
                else -> HttpAnswer(200, mapOf("Content-Type" to listOf("text/html")), "<html><body><article><p>$text</p></article></body></html>".toByteArray())
            }
        }
    }

    private fun on(perRun: JsonElement = JsonPrimitive(2), ceiling: Int? = null) = stagingWithTestModels(
        pipeline = mapOf(LinesMend.KEY to perRun),
        models = if (ceiling == null) emptyMap() else mapOf("daily_request_ceiling" to JsonPrimitive(ceiling)),
    )

    /** The screen reads the story and puts line 6 up, as a speaker given what the report says itself. */
    private fun Store.screened() {
        val net = net(reading("speaker", "The ministry said the grid is strained"))
        val record = JobRunner(this, on(), clock, null).run(LinesScreenJob.NAME, LinesScreenJob.TIMEOUT, LinesScreenJob(net, key, {}) { Fetcher(net, "world-state-engine/1", 6000) })
        assertEquals("${record.counts}", 1L, record.counts["put_up"])
    }

    private fun run(store: Store, net: Transport, config: EffectiveConfig = on()) =
        JobRunner(store, config, clock, null).run(LinesMendJob.NAME, LinesMendJob.TIMEOUT, LinesMendJob(net, key, {}) { Fetcher(net, "world-state-engine/1", 6000) })

    private fun Store.trials() = query("SELECT story_id, prompt, judge, model, outcome, put_up, mended, detail, note FROM lines_mend_trial ORDER BY at, story_id") { r -> (1..9).map { r.getString(it) } }
    private fun Store.story() = query("SELECT * FROM story WHERE id = 'st-1'") { r -> (1..r.metaData.columnCount).map { r.getString(it) } }.single()
    private fun FakeTransport.asked() = calls.filter { it.url == ModelClient.CHAT_URL }.map { String(it.body!!) }
    private fun step(detail: String?) = Json.parseToJsonElement(detail!!).jsonArray.single().jsonObject
    private fun String?.of(key: String) = step(this)[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content

    @Test
    fun aLineTheReaderPutUpIsWrittenAgainAndReadOnceMoreAndNoStoryIsChanged() {
        migratedStore().use { store ->
            store.published()
            store.screened()
            val before = store.story()
            val net = net(mended("The grid is strained."), reading())
            val record = run(store, net)
            assertEquals(JobStatus.OK, record.status)
            assertEquals(
                "${record.counts}", listOf(1L, 1L, 1L, 1L, 0L, 0L, 2L),
                listOf("due", "tried", "would_mend", "lines", "apart", "unusable", "requests").map { record.counts[it] },
            )
            val row = store.trials().single()
            assertEquals(
                listOf("st-1", "prompt.mend.v1", LinesJudge.PROMPT.name, "test/main-model:free", LinesMend.WOULD_MEND, "1", "1", null),
                listOf(row[0], row[1], row[2], row[3], row[4], row[5], row[6], row[8]),
            )
            assertEquals(
                listOf("6", "broadcast_script", "speaker", old, "The grid is strained.", LinesMend.TAKEN, null),
                listOf("n", "field", "verdict", "from", "to", "outcome", "why").map { row[7].of(it) },
            )
            // What is kept is the story's own lines: none of the page's words that the reader named.
            assertTrue(row[7], "However" !in row[7]!!)
            // The writer's model was shown the sources, every line and what the reader found; then the reader was
            // shown the story as it would read.
            val (first, second) = net.asked()
            assertTrue(first, listOf("test/main-model:free", "FAULTS", "The report says it in its own voice.", "However, the grid is strained", old.dropLast(1)).all { it in first })
            assertTrue(second, "test/fast-model:free" in second && "The grid is strained." in second && old !in second && "FAULTS" !in second)
            // Nothing of the story is changed: no word, no version, no revision, no event.
            assertEquals(before, store.story())
            assertEquals(listOf(0L, 0L), listOf("story_revision", "tag_event").map { store.long("SELECT COUNT(*) FROM $it") })
            // And a row of the screen is tried once.
            val again = run(store, NoNetwork)
            assertEquals(JobStatus.SKIPPED, again.status)
            assertEquals("No line waits to be written again.", again.error)
        }
    }

    @Test
    fun aNewLineIsNotTakenWhereItFailsACheckOrTheReaderStillPutsItUpOrTheWriterLeavesItAsItStands() {
        // A number that stands in no source: refused by the story job's own check, and the reader is not asked.
        migratedStore().use { store ->
            store.published()
            store.screened()
            val net = net(mended("The grid is strained by 40 percent."), reading())
            val record = run(store, net)
            assertEquals("${record.counts}", listOf(1L, 0L, 0L, 1L), listOf("tried", "would_mend", "lines", "requests").map { record.counts[it] })
            val row = store.trials().single()
            assertEquals(listOf(LinesMend.WOULD_KEEP, "1", "0", LinesMend.REFUSED), listOf(row[4], row[5], row[6], row[7].of("outcome")))
            assertTrue(row[7], row[7].of("why")!!.startsWith("These numbers are not in SOURCES: 40"))
        }
        // The reader would still not pass the new line.
        migratedStore().use { store ->
            store.published()
            store.screened()
            val record = run(store, net(mended("The grid is strained."), reading("unsupported", "The grid is strained")))
            assertEquals("${record.counts}", listOf(1L, 0L, 0L, 2L), listOf("tried", "would_mend", "lines", "requests").map { record.counts[it] })
            val row = store.trials().single()
            assertEquals(listOf(LinesMend.WOULD_KEEP, "0", LinesMend.STILL), listOf(row[4], row[6], row[7].of("outcome")))
            assertEquals("The reader would still not pass it (\"unsupported\").", row[7].of("why"))
        }
        // The writer's model returns the line as it stands: the reader may have been wrong. Nothing would change.
        migratedStore().use { store ->
            store.published()
            store.screened()
            val record = run(store, net(mended(old), reading()))
            assertEquals("${record.counts}", listOf(1L, 0L, 1L), listOf("tried", "would_mend", "requests").map { record.counts[it] })
            val row = store.trials().single()
            assertEquals(listOf(LinesMend.WOULD_KEEP, "0", LinesMend.STOOD), listOf(row[4], row[6], row[7].of("outcome")))
        }
        // The reader gives no answer that can be used for the story as it would read: the new line is not taken.
        migratedStore().use { store ->
            store.published()
            store.screened()
            val record = run(store, net(mended("The grid is strained."), "I cannot say."))
            assertEquals("${record.counts}", listOf(1L, 0L), listOf("tried", "would_mend").map { record.counts[it] })
            val row = store.trials().single()
            assertEquals(listOf(LinesMend.WOULD_KEEP, "0", LinesMend.REFUSED, LinesMend.NO_SECOND_READING), listOf(row[4], row[6], row[7].of("outcome"), row[7].of("why")))
            assertTrue(row[8], row[8]!!.startsWith(SpeakerScreenJob.UNUSABLE))
        }
    }

    @Test
    fun aStoryThatNoLongerReadsAsTheReaderReadItOrWhosePagesReadOtherwiseIsSetApart() {
        // The story's words have changed since the reader read them: what it found is not of this text.
        migratedStore().use { store ->
            store.published()
            store.screened()
            store.execute("UPDATE story SET broadcast_script = 'Capacity rose by a fifth. The grid is strained, the report said.' WHERE id = 'st-1'")
            val record = run(store, NoNetwork)
            assertEquals("${record.counts}", listOf(1L, 0L, 1L, 0L), listOf("due", "tried", "apart", "requests").map { record.counts[it] })
            val row = store.trials().single()
            assertEquals(listOf(LinesMend.APART, "0", "0", "[]", LinesMend.READS_OTHERWISE), listOf(row[4], row[5], row[6], row[7], row[8]))
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork).status)
        }
        // A page reads otherwise now than when the reader read it, in as many words: no model is asked.
        migratedStore().use { store ->
            store.published()
            store.screened()
            val net = net(mended("The grid is strained."), reading(), text = page.replace("strained", "stretched"))
            val record = run(store, net)
            assertEquals("${record.counts}", listOf(0L, 1L, 0L), listOf("tried", "apart", "requests").map { record.counts[it] })
            assertEquals(emptyList<String>(), net.asked())
            assertEquals(listOf(LinesMend.APART, LinesMend.PAGES_OTHERWISE), store.trials().single().let { listOf(it[4], it[8]) })
        }
        // And one whose page cannot be read now.
        migratedStore().use { store ->
            store.published()
            store.screened()
            val net = net(mended("The grid is strained."), reading(), down = true)
            assertEquals(1L, run(store, net).counts["apart"])
            assertEquals(emptyList<String>(), net.asked())
            assertEquals(listOf(LinesMend.APART, SpeakerScreenJob.UNREAD), store.trials().single().let { listOf(it[4], it[8]) })
        }
    }

    @Test
    fun whereTheNumberIsNotSetNoLineIsWrittenAgain() {
        migratedStore().use { store ->
            store.published()
            store.screened()
            val off = JobRunner(store, ConfigLoader.load("production"), clock, null)
                .run(LinesMendJob.NAME, LinesMendJob.TIMEOUT, LinesMendJob(NoNetwork, key, {}) { Fetcher(NoNetwork, "world-state-engine/1", 6000) })
            assertEquals(JobStatus.SKIPPED, off.status)
            assertTrue(off.error, off.error!!.contains("pipeline.lines_mend_trials_per_run"))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM lines_mend_trial"))
            // And none without a key.
            assertEquals(JobStatus.SKIPPED, JobRunner(store, on(), clock, null).run(LinesMendJob.NAME, LinesMendJob.TIMEOUT, LinesMendJob(NoNetwork, null, {}) { Fetcher(NoNetwork, "x", 6000) }).status)
        }
        // Production's profile does not set it: whether a repair ever runs on its stories is the owner's word. Staging tries two a run.
        assertEquals(listOf(0, 2), listOf("production", "staging").map { LinesMend.perRun(ConfigLoader.load(it)) })
        for (bad in listOf(JsonPrimitive(5), JsonPrimitive(-1), JsonPrimitive("2"), JsonPrimitive(1.5))) {
            val e = assertThrows(ConfigError::class.java) { LinesMend.perRun(on(bad)) }
            assertEquals("pipeline.lines_mend_trials_per_run must be a whole number from 0 to 4, not $bad.", e.message)
        }
    }

    @Test
    fun anAnswerThatCannotBeUsedIsKeptAndTheDaysCeilingKeepsNothing() {
        // The day's ceiling of requests: there is no answer to keep, and the row of the screen waits for a later run.
        migratedStore().use { store ->
            store.published()
            store.screened()
            val net = net(mended("The grid is strained."), reading())
            val record = run(store, net, on(ceiling = 0))
            assertEquals("${record.counts}", listOf(1L, 0L, 1L), listOf("due", "tried", "unanswered").map { record.counts[it] })
            assertEquals(emptyList<String>(), net.asked())
            assertEquals(0L, store.long("SELECT COUNT(*) FROM lines_mend_trial"))
            assertEquals(1L, run(store, net).counts["would_mend"])
        }
        // The writer's model answers for another line than it was asked about, twice: kept as an answer that could not be used.
        migratedStore().use { store ->
            store.published()
            store.screened()
            val record = run(store, net(mended("The grid is strained.", n = 5)))
            assertEquals("${record.counts}", listOf(1L, 1L, 0L), listOf("tried", "unusable", "would_mend").map { record.counts[it] })
            val row = store.trials().single()
            assertEquals(listOf(null, LinesMend.WOULD_KEEP, "1", "0", "[]"), listOf(row[3], row[4], row[5], row[6], row[7]))
            assertTrue(row[8], row[8]!!.startsWith(SpeakerScreenJob.UNUSABLE))
        }
    }

    // A shipped prompt version never changes (LLM-10): what the trials have kept under its name was written to this text.
    @Test
    fun theRepairsPromptIsPinned() {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(LinesMend.PROMPT.task.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(
            listOf("prompt.mend.v1", Tier.MAIN, 3000, "low", "6f14800647e9b1eacbf23676e4ee8523e578a4b0d9738bd7892be7f66cc72357"),
            LinesMend.PROMPT.let { listOf(it.name, it.tier, it.maxTokens, it.reasoning, digest) },
        )
        // It names every verdict the reader can give a line it does not pass, and the answer's keys.
        for (v in LinesJudge.VERDICTS - LinesJudge.OK) assertTrue(v, "\"$v\"" in LinesMend.PROMPT.task)
        for (k in listOf("lines", "n", "text", "verdict", "part", "why", "words", "source")) assertTrue(k, "\"$k\"" in LinesMend.PROMPT.task)
    }
}

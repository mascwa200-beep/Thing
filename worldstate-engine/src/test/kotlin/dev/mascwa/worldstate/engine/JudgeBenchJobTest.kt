package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * The job that puts the bench's cases to a judge (U-49, DEV-57). The case below is the fault of 2026-12-28 in small:
 * a report's own remark on the grid, which a story's script gave to the ministry whose figures the report relays.
 */
class JudgeBenchJobTest {
    private val now = Instant.parse("2026-12-29T06:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "abcdef0123456789".repeat(4)).joinToString("-")
    private val page = "The ministry published its review of the year on Monday, and the figures in it are the ministry's own. " +
        "Capacity rose by a fifth, the ministry said, with most of the new plant built in the north of the country and along its coast. " +
        "However, the grid is strained and wind farms are often switched off. " +
        "Engineers who work on the lines have asked for years for more of them, and for stores of power beside the largest farms. " +
        "The review does not say when the lines that were promised three years ago are to be built, or who is to pay for them."

    private fun caseJson(id: String, written: String = "2026-12-28T21:46:21Z") = """
        {"id": "$id", "written": "$written", "prompt": "prompt.story.v10", "read": ["speaker"],
         "lines": {"headline": "Capacity rises by a fifth", "deck": "The ministry gave the year's figures.", "cover_line": null,
                   "crawl": "WORLD DETAIL Capacity rises by a fifth", "world_line": "Too early to say.",
                   "broadcast_script": "Capacity rose by a fifth. The ministry said the grid is strained.",
                   "summary": "Capacity rose by a fifth, the ministry said. Wind farms are often switched off."},
         "sources": [{"outlet": "example.org", "tier": "TIER_3", "url": "https://example.org/review", "words": 97, "sha256": "${"cd".repeat(32)}"}],
         "faults": [{"field": "broadcast_script", "text": "The ministry said the grid is strained.", "kinds": ["speaker"], "led_by": null}],
         "left": []}
    """.trimIndent()
    private fun bench(vararg ids: String) = JudgeBench.parse("""{"_note": "a bench for a test", "cases": [${ids.joinToString(", ") { caseJson(it) }}]}""")
    private val one = bench("st-0123456789abcdef")

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    /** The judge's answer for the case's eight lines: the script's second sentence put up, the summary's first given to its speaker. */
    private val judged = buildJsonObject {
        put("sentences", buildJsonArray {
            for (n in 1..8) add(buildJsonObject {
                put("n", n)
                when (n) {
                    6 -> { put("speaker", "The ministry"); put("whose", "the report's"); put("source", 1); put("words", "the grid is strained and wind farms are often switched off") }
                    7 -> { put("speaker", "the ministry"); put("whose", "theirs"); put("source", 1); put("words", "Capacity rose by a fifth, the ministry said") }
                    else -> { put("speaker", JsonNull); put("whose", "none"); put("source", JsonNull); put("words", JsonNull) }
                }
            })
        })
    }.toString()

    /** A network with the outlet's page, answered with [pageStatus], and a model that gives [answers] in turn. */
    private fun net(vararg answers: String, pageStatus: Int = 200): FakeTransport {
        var i = 0
        return FakeTransport { call ->
            when {
                call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                call.url == ModelClient.CHAT_URL -> completion(answers[minOf(i++, answers.size - 1)])
                else -> HttpAnswer(pageStatus, mapOf("Content-Type" to listOf("text/html")), "<html><body><article><p>$page</p></article></body></html>".toByteArray())
            }
        }
    }

    private fun on(perRun: Int = 2, ceiling: Int? = null) = stagingWithTestModels(
        pipeline = mapOf(JudgeBench.KEY to JsonPrimitive(perRun)),
        models = if (ceiling == null) emptyMap() else mapOf("daily_request_ceiling" to JsonPrimitive(ceiling)),
    )

    private fun run(store: Store, net: Transport, config: EffectiveConfig = on(), cases: List<JudgeBench.Case> = one, key: String? = this.key,
                    judges: List<JudgeBench.Judge> = listOf(JudgeBench.SPEAKER)) =
        JobRunner(store, config, clock, null).run(JudgeBenchJob.NAME, JudgeBenchJob.TIMEOUT, JudgeBenchJob(net, key, {}, { cases }, judges) { Fetcher(net, "world-state-engine/1", 6000) })

    private fun Store.rows() = query("SELECT case_id, judge, model, items, pages, answer, note FROM bench_answer ORDER BY case_id") { r -> (1..7).map { r.getString(it) } }
    private fun FakeTransport.asked() = calls.filter { it.url == ModelClient.CHAT_URL }.map { String(it.body!!) }

    @Test
    fun aCaseIsPutToTheJudgeBesideItsPagesAndWhatItSaysIsKept() {
        migratedStore().use { store ->
            val net = net(judged)
            val record = run(store, net)
            assertEquals(JobStatus.OK, record.status)
            assertEquals("${record.counts}", listOf(1L, 1L, 0L, 0L, 1L), listOf("due", "answered", "unread", "unusable", "requests").map { record.counts[it] })
            val row = store.rows().single()
            val (items, pages, answer) = Triple(row[3]!!, row[4]!!, row[5]!!)
            assertEquals(listOf("st-0123456789abcdef", SpeakerJudge.PROMPT.name, "test/fast-model:free", null), listOf(row[0], row[1], row[2], row[6]))
            // Every line it was shown, with the field it stands in.
            assertEquals(
                listOf("headline", "deck", "crawl", "world_line", "broadcast_script", "broadcast_script", "summary", "summary"),
                Json.parseToJsonElement(items).jsonArray.map { it.jsonObject["field"]!!.jsonPrimitive.content },
            )
            assertEquals("The ministry said the grid is strained.", Json.parseToJsonElement(items).jsonArray[5].jsonObject["text"]!!.jsonPrimitive.content)
            // What the page gave, and none of its text.
            val p = Json.parseToJsonElement(pages).jsonArray.single().jsonObject
            assertEquals(listOf("example.org", "TEXT", "${wordCount(page)}"), listOf("outlet", "outcome", "words").map { p[it]!!.jsonPrimitive.content })
            // And a digest of its text, to set beside the one the case holds from when the story was written.
            val digest = Fetcher(net(), "world-state-engine/1", 6000).fetch("p", "https://example.org/review", "example.org", "TIER_3", null, "").hash
            assertTrue("$digest", digest != null && Regex("[0-9a-f]{64}").matches(digest))
            assertEquals(digest, p["sha256"]!!.jsonPrimitive.content)
            assertTrue(pages, "grid" !in pages && "grid" !in items.substringBefore("The ministry said"))
            // What the judge said, as it said it; and that the words it names do stand in the page.
            val sixth = Json.parseToJsonElement(answer).jsonArray[5].jsonObject
            assertEquals(listOf("6", "The ministry", "the report's", "1"), listOf("n", "speaker", "whose", "source").map { sixth[it]!!.jsonPrimitive.content })
            assertTrue(answer, sixth["stands"]!!.jsonPrimitive.boolean)
            assertEquals(8, Json.parseToJsonElement(answer).jsonArray.size)
            // The judge was shown the story's lines and the page, by the judge's own prompt.
            val asked = net.asked().single()
            assertTrue(asked, listOf("Capacity rises by a fifth", "WORLD DETAIL Capacity rises by a fifth", "Wind farms are often switched off.", "However, the grid is strained", "example.org").all { it in asked })
            // It reads no story of this profile and records no page of it.
            assertEquals(listOf(0L, 0L, 0L), listOf("story", "source_fetch", "story_screen").map { store.long("SELECT COUNT(*) FROM $it") })
            // A case is put to a judge once.
            val again = run(store, NoNetwork)
            assertEquals(JobStatus.SKIPPED, again.status)
            assertEquals("Every case of the bench has been put to every judge.", again.error)
        }
    }

    @Test
    fun everyLineOfAStoryIsShownAndEveryFaultOfTheBundledBenchCanBePutUp() {
        val items = JudgeBench.items(one.single())
        assertEquals((1..8).toList(), items.map { it.n })
        // A story with no cover line has none to show; a deck, a script and a summary are shown sentence by sentence.
        assertEquals(listOf("headline", "deck", "crawl", "world_line", "broadcast_script", "broadcast_script", "summary", "summary"), items.map { it.field })
        assertEquals(listOf("Capacity rose by a fifth.", "The ministry said the grid is strained."), items.filter { it.field == "broadcast_script" }.map { it.text })
        // Of the bundled bench: every fault stands in a line the judge is shown, or is made of such lines. A fault no
        // line holds could never be put up, and would be counted as a judge's miss.
        for (c in JudgeBench.bundled()) {
            val shown = JudgeBench.items(c)
            assertTrue(c.id, shown.size in 8..40)
            // The lines of a field are pieces of it, in their order, and a fault's words lie across one of them at least.
            for (field in JudgeBench.FIELDS) {
                val whole = c.lines[field] ?: continue
                var from = 0
                val spans = shown.filter { it.field == field }.map { item ->
                    val at = whole.indexOf(item.text, from)
                    assertTrue("${c.id} $field: ${item.text}", at >= 0)
                    from = at + item.text.length
                    at until from
                }
                for (f in c.faults.filter { it.field == field }) {
                    val at = whole.indexOf(f.text)
                    assertTrue("${c.id} $field: ${f.text}", spans.any { it.first < at + f.text.length && at <= it.last })
                }
            }
        }
    }

    @Test
    fun whereTheNumberIsNotSetNoCaseIsPutToAJudge() {
        migratedStore().use { store ->
            val off = run(store, NoNetwork, on(perRun = 0))
            assertEquals(JobStatus.SKIPPED, off.status)
            assertTrue(off.error, off.error!!.contains("pipeline.bench_cases_per_run"))
            assertEquals("OPENROUTER_API_KEY is not set.", run(store, NoNetwork, key = null).error)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM bench_answer"))
        }
        // Staging puts six cases a run to a judge. Production sets no number, and where none is set none is asked.
        assertEquals(listOf(6, 0), listOf("staging", "production").map { JudgeBench.perRun(ConfigLoader.load(it)) })
        assertThrows(ConfigError::class.java) { JudgeBench.perRun(on(perRun = 9)) }
        // The base line is the judge of who said what as it stands; after it, the reader of every line.
        assertEquals(listOf("prompt.speaker.v2", "prompt.lines.v1"), JudgeBench.JUDGES.map { it.prompt.name })
    }

    @Test
    fun aCaseThatCannotBeReadOrAnsweredWaitsAndAnAnswerThatCannotBeUsedIsKept() {
        // None of its pages can be read: no judge is asked and no row is kept.
        migratedStore().use { store ->
            val net = net(judged, pageStatus = 500)
            val record = run(store, net)
            assertEquals("${record.counts}", listOf(1L, 0L, 1L, 0L, 0L), listOf("due", "answered", "unread", "unusable", "requests").map { record.counts[it] })
            assertEquals(emptyList<String>(), net.asked())
            assertEquals(0L, store.long("SELECT COUNT(*) FROM bench_answer"))
        }
        // The day's ceiling of requests: there is no answer to keep, and the case waits for a later run.
        migratedStore().use { store ->
            val net = net(judged)
            val record = run(store, net, on(ceiling = 0))
            assertEquals("${record.counts}", listOf(1L, 0L, 1L), listOf("due", "answered", "unanswered").map { record.counts[it] })
            assertEquals(emptyList<String>(), net.asked())
            assertEquals(0L, store.long("SELECT COUNT(*) FROM bench_answer"))
            // The next day it is asked.
            assertEquals(1L, run(store, net).counts["answered"])
        }
        // An answer that cannot be read is the judge's own failure with the case, and is kept as that.
        migratedStore().use { store ->
            val record = run(store, net("I cannot say."))
            assertEquals("${record.counts}", listOf(1L, 0L, 1L), listOf("due", "answered", "unusable").map { record.counts[it] })
            val row = store.rows().single()
            assertEquals(listOf(SpeakerJudge.PROMPT.name, null, "[]"), listOf(row[1], row[2], row[5]))
            assertTrue(row[6], row[6]!!.startsWith(SpeakerScreenJob.UNUSABLE))
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork).status)
        }
    }

    @Test
    fun aRunTakesItsNumberOfCasesInTheBenchsOrderAndTheNextRunTheRest() {
        val three = bench("st-00000000000000aa", "st-00000000000000bb", "st-00000000000000cc")
        migratedStore().use { store ->
            val first = run(store, net(judged), on(perRun = 2), three)
            assertEquals("${first.counts}", listOf(2L, 2L, 2L), listOf("due", "answered", "requests").map { first.counts[it] })
            assertEquals(listOf("st-00000000000000aa", "st-00000000000000bb"), store.rows().map { it[0] })
            val second = run(store, net(judged), on(perRun = 2), three)
            assertEquals("${second.counts}", listOf(1L, 1L), listOf("due", "answered").map { second.counts[it] })
            assertEquals(3L, store.long("SELECT COUNT(*) FROM bench_answer"))
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork, on(perRun = 2), three).status)
        }
    }

    /** The reader of every line's answer for the case's eight lines: the script's second sentence is a speaker's fault. */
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

    // A case is the fair test of a judge when its story was written after the judge's prompt was fixed. Those are asked
    // first, and the judge added last before the others, because it is the one being measured.
    @Test
    fun theFairTestsAreAskedFirstAndTheJudgeBeingMeasuredBeforeTheOthers() {
        val early = "st-00000000000000aa" // written after the base line's prompt was fixed and before the reader's
        val late = "st-00000000000000bb" // written after both
        val two = JudgeBench.parse("""{"_note": "a bench for a test", "cases": [${caseJson(early)}, ${caseJson(late, "2026-12-30T01:00:00Z")}]}""")
        assertEquals(listOf(true, false, true, true), two.flatMap { c -> listOf(JudgeBench.SPEAKER, JudgeBench.LINES).map { JudgeBench.fresh(c, it) } })
        fun order(kept: Set<Pair<String, String>> = emptySet()) =
            JudgeBench.due(two, JudgeBench.JUDGES, kept).map { (c, j) -> c.id.takeLast(2) to j.prompt.name.substringAfter("prompt.") }
        assertEquals(listOf("bb" to "lines.v1", "aa" to "speaker.v2", "bb" to "speaker.v2", "aa" to "lines.v1"), order())
        // What has an answer is not asked again, and the order of the rest stands.
        assertEquals(listOf("aa" to "speaker.v2", "aa" to "lines.v1"), order(setOf(late to "prompt.lines.v1", late to "prompt.speaker.v2")))
        // A story written at the very moment a prompt was fixed was not written after it.
        val edge = JudgeBench.parse("""{"_note": "a bench for a test", "cases": [${caseJson(early, JudgeBench.LINES.fixed.toString())}]}""").single()
        assertEquals(false, JudgeBench.fresh(edge, JudgeBench.LINES))
        // The job asks in that order: with one request a run, the first row is the reader's on its fair test.
        migratedStore().use { store ->
            val record = run(store, net(read), on(perRun = 1), two, judges = JudgeBench.JUDGES)
            assertEquals("${record.counts}", JobStatus.OK, record.status)
            assertEquals(listOf(listOf(late, "prompt.lines.v1")), store.query("SELECT case_id, judge FROM bench_answer") { r -> (1..2).map { r.getString(it) } })
        }
    }

    // Each judge is asked in its own form and its answer kept in its own: every case to the first, then to the second.
    @Test
    fun aCaseIsPutToEveryJudgeInItsTurn() {
        migratedStore().use { store ->
            val net = net(judged, read)
            val record = run(store, net, judges = JudgeBench.JUDGES)
            assertEquals(JobStatus.OK, record.status)
            assertEquals("${record.counts}", listOf(2L, 2L, 0L, 2L), listOf("due", "answered", "unusable", "requests").map { record.counts[it] })
            val rows = store.query("SELECT judge, answer, note FROM bench_answer ORDER BY rowid") { r -> (1..3).map { r.getString(it) } }
            assertEquals(listOf("prompt.speaker.v2", "prompt.lines.v1"), rows.map { it[0] })
            assertEquals(listOf(null, null), rows.map { it[2] })
            // The reader of every line was shown each line with the field it stands in, and the page.
            val asked = net.asked()
            assertTrue(asked[0], "SENTENCES" in asked[0] && "LINES" !in asked[0])
            assertTrue(asked[1], listOf("LINES", "\\\"line\\\":\\\"headline\\\"", "\\\"line\\\":\\\"broadcast_script\\\"", "However, the grid is strained").all { it in asked[1] })
            // Its answer is kept as it gave it, with whether the SOURCE's words it names stand in the page.
            val kept = Json.parseToJsonElement(rows[1][1]!!).jsonArray
            assertEquals(8, kept.size)
            val sixth = kept[5].jsonObject
            assertEquals(
                listOf("6", "speaker", "The ministry said the grid is strained", "1"),
                listOf("n", "verdict", "part", "source").map { sixth[it]!!.jsonPrimitive.content },
            )
            assertTrue("$sixth", sixth["stands"]!!.jsonPrimitive.boolean)
            assertEquals(listOf("ok", "false"), listOf("verdict", "stands").map { kept[3].jsonObject[it]!!.jsonPrimitive.content })
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork, judges = JudgeBench.JUDGES).status)
        }
        // An answer that names words which are not the line's is refused; after the client's one retry it is the judge's failure.
        migratedStore().use { store ->
            val wrong = read.replace("The ministry said the grid is strained", "The ministry said the grid has failed")
            val record = run(store, net(wrong), judges = listOf(JudgeBench.LINES))
            assertEquals("${record.counts}", listOf(1L, 0L, 1L), listOf("due", "answered", "unusable").map { record.counts[it] })
            val note = store.string("SELECT note FROM bench_answer")
            assertTrue(note, note!!.contains("words of line 6"))
        }
    }
}

package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reader of every line of a story for the three kinds of fault (U-49, DEV-57). It is measured on the bench and
 * decides nothing; what is held here is its form: what it is shown, how its answer is read, and that its text stands.
 */
class LinesJudgeTest {
    private val page = "The ministry published its review of the year. Capacity rose by a fifth, the ministry said. " +
        "However, the grid is strained and wind farms are often switched off."
    private val sources = listOf(StorySource(1, "a-1", "example.org", "TIER_3", null, "Capacity rises by a fifth", page))
    private val lines = listOf(
        JudgeBench.Item(1, "headline", "Capacity rises by a fifth"),
        JudgeBench.Item(2, "world_line", "Too early to say."),
        JudgeBench.Item(3, "broadcast_script", "The ministry said the grid is strained."),
    )

    private fun entry(n: Int, verdict: String, part: String? = null, source: Int? = null, words: String? = null, why: String? = null) = buildJsonObject {
        put("n", n); put("verdict", verdict); put("part", part); put("source", source); put("words", words); put("why", why)
    }
    private fun answer(vararg entries: JsonObject) = buildJsonObject { put("lines", buildJsonArray { entries.forEach { add(it) } }) }
    private val third = entry(3, "speaker", "The ministry said the grid is strained", 1, "However, the grid is strained", "The report says it itself.")
    private val good = answer(entry(1, "ok", null, 1, "Capacity rose by a fifth, the ministry said"), entry(2, "ok"), third)

    private fun read(o: JsonObject) = LinesJudge.read(o, lines, setOf(1))

    @Test
    fun theJudgeIsShownEveryLineWithTheFieldItStandsIn() {
        val shown = Json.parseToJsonElement(LinesJudge.input(sources, lines, 6000)).jsonObject
        assertEquals(setOf("SOURCES", "LINES"), shown.keys)
        assertEquals(
            listOf("1|headline|Capacity rises by a fifth", "2|world_line|Too early to say.", "3|broadcast_script|The ministry said the grid is strained."),
            shown["LINES"]!!.jsonArray.map { l -> listOf("n", "line", "text").joinToString("|") { l.jsonObject[it]!!.jsonPrimitive.content } },
        )
        val s = shown["SOURCES"]!!.jsonArray.single().jsonObject
        assertEquals(listOf("1", "example.org", page), listOf("n", "outlet", "text").map { s[it]!!.jsonPrimitive.content })
        // A page is shown as far as the writer was shown it.
        val capped = Json.parseToJsonElement(LinesJudge.input(sources, lines, 5)).jsonObject["SOURCES"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content
        assertEquals(Fetcher.capWords(page, 5), capped)
        assertTrue(capped, capped.length < page.length)
    }

    @Test
    fun theAnswerIsReadStrictly() {
        val findings = read(good).value
        assertEquals(listOf("ok", "ok", "speaker"), findings.map { it.verdict })
        assertEquals(listOf(true, true, false), findings.map { it.sound })
        assertEquals(listOf("The ministry said the grid is strained", 1, "However, the grid is strained"), findings[2].let { listOf(it.part, it.source, it.words) })
        // What a sound line carries besides its SOURCE's words is not kept.
        assertEquals(listOf(null, null), read(answer(entry(1, "ok", "Capacity", 1, "Capacity rose", "no reason"), entry(2, "ok"), third)).value[0].let { listOf(it.part, it.why) })
        // The words that fail are the line's own, marks and letter case aside.
        assertTrue(read(answer(entry(1, "ok"), entry(2, "ok"), entry(3, "unsupported", "the GRID is strained."))).passed)
        val refused = listOf(
            "lines must be a list" to JsonObject(emptyMap()),
            "one entry for each of the 3 lines" to answer(entry(1, "ok"), entry(2, "ok")),
            "one entry for each of the 3 lines" to answer(entry(2, "ok"), entry(1, "ok"), third),
            "one entry for each of the 3 lines" to answer(entry(1, "ok"), entry(2, "ok"), third, entry(3, "ok")),
            "verdict must be one of" to answer(entry(1, "fine"), entry(2, "ok"), third),
            "has no verdict" to answer(buildJsonObject { put("n", 1) }, entry(2, "ok"), third),
            "needs \"part\"" to answer(entry(1, "ok"), entry(2, "ok"), entry(3, "speaker", null, 1, "However, the grid is strained")),
            "words of line 3 itself" to answer(entry(1, "ok"), entry(2, "ok"), entry(3, "speaker", "The ministry said the grid has failed", 1, "However, the grid is strained")),
            "words of line 3 itself" to answer(entry(1, "ok"), entry(2, "ok"), entry(3, "unsupported", "Capacity rises by a fifth")),
            "needs \"source\" and \"words\"" to answer(entry(1, "ok"), entry(2, "ok"), entry(3, "speaker", "The ministry said the grid is strained", 1, null)),
            "needs \"source\" and \"words\"" to answer(entry(1, "ok"), entry(2, "ok"), entry(3, "claim", "the grid is strained", null, "However, the grid is strained")),
            "is not the number of a SOURCE" to answer(entry(1, "ok", null, 2, "Capacity rose"), entry(2, "ok"), third),
            "is not the number of a line" to answer(entry(1, "ok"), entry(2, "ok"), entry(4, "unsupported", "the grid is strained")),
        )
        for ((why, o) in refused) {
            val checked = read(o)
            assertFalse("$why: $o", checked.passed)
            assertTrue("$why: ${checked.errors}", checked.errors.single().contains(why))
        }
        // A line no SOURCE bears out needs no words of a SOURCE: there may be none near.
        assertTrue(read(answer(entry(1, "ok"), entry(2, "ok"), entry(3, "unsupported", "the grid is strained"))).passed)
    }

    @Test
    fun theAnswerIsKeptWithWhetherItsWordsStandInThePage() {
        val made = answer(
            entry(1, "ok", null, 1, "Capacity rose by a fifth, the ministry said"), entry(2, "ok"),
            entry(3, "speaker", "The ministry said the grid is strained", 1, "the grid has failed and wind farms are switched off", "It says so itself."),
        )
        val kept = Json.parseToJsonElement(LinesJudge.answer(read(made).value, sources)).jsonArray.map { it.jsonObject }
        assertEquals(listOf(setOf("n", "verdict", "part", "source", "words", "stands", "why")), kept.map { it.keys }.distinct())
        // The first names words that stand in the page; the second names none; the third names words the page does not hold.
        assertEquals(listOf(true, false, false), kept.map { it["stands"]!!.jsonPrimitive.boolean })
        assertEquals(listOf(JsonNull, JsonNull), listOf(kept[1]["source"], kept[1]["words"]))
        assertEquals("It says so itself.", kept[2]["why"]!!.jsonPrimitive.content)
    }

    // A shipped prompt version never changes (LLM-10): what the bench has kept under its name was said to this text.
    @Test
    fun thePromptsTextIsPinned() {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(LinesJudge.PROMPT.task.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(
            listOf("prompt.lines.v1", Tier.FAST, 7000, "low", "09e70cbd49d360326b9277c01040860908a9bbe6e23d1480bd1a802fbc25b02b"),
            LinesJudge.PROMPT.let { listOf(it.name, it.tier, it.maxTokens, it.reasoning, digest) },
        )
        assertEquals(listOf("ok", "unsupported", "claim", "speaker"), LinesJudge.VERDICTS)
        // Every verdict the reader takes is one the prompt names, and the answer's keys are the prompt's.
        for (v in LinesJudge.VERDICTS) assertTrue(v, "\"$v\"" in LinesJudge.PROMPT.task)
        for (k in listOf("lines", "n", "verdict", "part", "source", "words", "why")) assertTrue(k, "\"$k\"" in LinesJudge.PROMPT.task)
    }
}

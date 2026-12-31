package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bench for the judges of a story's lines (U-49, DEV-57): stories whose faults are known, because each was
 * corrected on the owner's word before any prompt was written against it.
 */
class JudgeBenchTest {
    private val cases = JudgeBench.bundled()

    private val case = """
        {"id": "st-0123456789abcdef", "written": "2026-12-28T21:46:21Z", "prompt": "prompt.story.v10", "read": ["speaker", "claim"],
         "lines": {"headline": "Capacity rises", "deck": "The ministry gave the figures.", "cover_line": null,
                   "crawl": "WORLD DETAIL Capacity rises", "world_line": "Too early to say.",
                   "broadcast_script": "Capacity rose. The ministry said the grid is strained.",
                   "summary": "Capacity rose, the ministry said. The grid is strained."},
         "sources": [{"outlet": "example.org", "tier": "TIER_3", "url": "https://example.org/a", "words": 120, "sha256": "${"ab".repeat(32)}"}],
         "faults": [{"field": "broadcast_script", "text": "The ministry said the grid is strained.", "kinds": ["speaker"], "led_by": null}],
         "left": [{"field": "summary", "text": "The grid is strained.", "why": "the report's own remark"}]}
    """.trimIndent()
    private val good = """{"_note": "what this is", "cases": [$case]}"""

    /** [good] with [old] put as [new], which has to stand in it once: a slip that changed nothing would prove nothing. */
    private fun with(old: String, new: String): String {
        check(good.split(old).size == 2) { "\"$old\" stands in the bench ${good.split(old).size - 1} times." }
        return good.replace(old, new)
    }

    @Test
    fun theBenchIsReadStrictly() {
        val one = JudgeBench.parse(good).single()
        assertEquals(
            listOf("st-0123456789abcdef", "broadcast_script", "The ministry said the grid is strained.", "speaker", "summary", null),
            listOf(one.id, one.faults.single().field, one.faults.single().text, one.faults.single().kinds.single(), one.left.single().field, one.lines["cover_line"]),
        )
        assertEquals(listOf(120, "ab".repeat(32), null), listOf(one.sources.single().words, one.sources.single().sha256, one.faults.single().ledBy))
        assertEquals("prompt.lines.v1", JudgeBench.parse(with("\"led_by\": null", "\"led_by\": \"prompt.lines.v1\"")).single().faults.single().ledBy)
        val bad = listOf(
            with("\"st-0123456789abcdef\"", "\"story-1\""),
            with("\"_note\": \"what this is\"", "\"_note\": \"\""),
            with("\"_note\": \"what this is\",", "\"_note\": \"what this is\", \"more\": 1,"),
            with("\"left\": [", "\"extra\": 1, \"left\": ["),
            with("2026-12-28T21:46:21Z", "yesterday"),
            with("prompt.story.v10", "prompt.gate.v4"),
            with("\"read\": [\"speaker\", \"claim\"]", "\"read\": []"),
            with("\"world_line\": \"Too early to say.\",", ""),
            with("\"headline\": \"Capacity rises\"", "\"headline\": null"),
            with("[{\"outlet\": \"example.org\", \"tier\": \"TIER_3\", \"url\": \"https://example.org/a\", \"words\": 120, \"sha256\": \"${"ab".repeat(32)}\"}]", "[]"),
            with("https://example.org/a", "example.org/a"),
            with("TIER_3", "TIER_9"),
            // What a page's text came to when the story was written: a count of words and a digest, and both are needed.
            with("\"words\": 120", "\"words\": 0"),
            with("\"words\": 120", "\"words\": \"120\""),
            with("\"words\": 120, ", ""),
            with("\"sha256\": \"${"ab".repeat(32)}\"", "\"sha256\": \"${"ab".repeat(31)}\""),
            // A fault says whether a judge's answer led the reader to it, and then names that judge's prompt.
            with(", \"led_by\": null", ""),
            with("\"led_by\": null", "\"led_by\": \"a hunch\""),
            // The words of a fault have to stand in the field it names, and so have the words left.
            with("\"field\": \"broadcast_script\"", "\"field\": \"deck\""),
            with("\"text\": \"The grid is strained.\"", "\"text\": \"The grid is fine.\""),
            with("\"kinds\": [\"speaker\"]", "\"kinds\": [\"rumour\"]"),
            with("\"kinds\": [\"speaker\"]", "\"kinds\": []"),
            with("\"why\": \"the report's own remark\"", "\"why\": \"\""),
            // One story is one case.
            """{"_note": "what this is", "cases": [$case, $case]}""",
            """{"_note": "what this is", "cases": []}""",
        )
        for (b in bad) {
            val e = assertThrows(b, IllegalArgumentException::class.java) { JudgeBench.parse(b) }
            assertTrue(e.message!!, e.message!!.startsWith(JudgeBench.NAME))
        }
        // What the bundled bench holds, so that a change to it is a deliberate one: 52 stories of production's,
        // 28 with words that were corrected afterwards and 24 that were read and left.
        assertEquals(
            listOf(52, 28, 60, 57),
            listOf(cases.size, cases.count { it.faults.isNotEmpty() }, cases.sumOf { it.faults.size }, cases.sumOf { it.left.size }),
        )
        assertEquals(
            mapOf("unsupported" to 34, "speaker" to 20, "claim" to 9),
            cases.flatMap { c -> c.faults.flatMap { it.kinds } }.groupingBy { it }.eachCount(),
        )
        // Most of the faults stand where the first judge of who said what never read: it was shown the deck and the
        // summary, and 36 of the 60 are in a headline, a cover line, a crawl, a script or a world line.
        assertEquals(36, cases.sumOf { c -> c.faults.count { it.field !in setOf("deck", "summary") } })
        // Five faults are on record because a judge put them up: none of those is a fair hit of that judge.
        assertEquals(
            mapOf(null to 55, "prompt.speaker.v2" to 1, "prompt.lines.v1" to 4),
            cases.flatMap { it.faults }.groupingBy { it.ledBy }.eachCount(),
        )
        // The fair tests of a judge are the stories written after its prompt was fixed: 25 for the reader of every
        // line, with these faults in them, and 47 for the base line.
        assertEquals(listOf(25, 47), listOf(JudgeBench.LINES, JudgeBench.SPEAKER).map { j -> cases.count { JudgeBench.fresh(it, j) } })
        assertEquals(
            listOf(
                "unsupported", "speaker", "unsupported", "unsupported", "speaker", "unsupported", "claim", "unsupported", "unsupported", "speaker", "unsupported", "unsupported", "unsupported",
                "speaker", "speaker", "speaker", "speaker", "unsupported", "unsupported", "unsupported", "speaker",
            ),
            cases.filter { JudgeBench.fresh(it, JudgeBench.LINES) }.flatMap { c -> c.faults.flatMap { it.kinds } },
        )
        // And every page says what its text came to when the story was written.
        assertTrue(cases.all { c -> c.sources.all { it.words > 0 && it.sha256.length == 64 } })
    }

    @Test
    fun everyFaultOfTheBenchIsACorrectionOnRecord() {
        // A fault is not this file's opinion: it is the words a correction of production's replaced.
        val onRecord = StoryCorrection.named(ConfigLoader.load("production")).map { Triple(it.story, it.field, it.from) }.toSet()
        val faults = cases.flatMap { c -> c.faults.map { Triple(c.id, it.field, it.text) } }
        assertEquals(emptyList<Triple<String, String, String>>(), faults.filter { it !in onRecord })
        assertEquals(faults.size, faults.toSet().size)
        // And every correction on record is a fault of the bench: a story that is corrected becomes a case of it.
        assertEquals(onRecord, faults.toSet())
        // And a story's words that were left are none of its faults.
        for (c in cases) for (l in c.left) assertTrue("${c.id}: ${l.text}", c.faults.none { it.field == l.field && (l.text in it.text || it.text in l.text) })
    }
}

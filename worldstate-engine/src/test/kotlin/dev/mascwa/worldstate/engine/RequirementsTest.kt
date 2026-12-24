package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TST-10: tests name the requirements they cover.
 *
 * The index is `requirements-phases-0-2.json`: one row for each requirement that belongs to Phases 0 to 2 (the 107
 * Phase 0's digests put there, and G-01 to G-10, which hold in every phase), with where it stands and the tests
 * that hold it. `docs/world-state/AUDIT-phases-0-2.md` is written from it by `tools/worldstate/render_audit.py`.
 *
 * It was made on 24 Dec 2026, when the owner asked that what Phases 0 to 2 still owed be finished before Phase 3
 * (U-25): until then 81 of these 117 requirements were named in no test, and nothing said which were unfinished.
 * A row can claim only a test that exists, so a test that is renamed or removed fails here until its row is right.
 */
class RequirementsTest {
    private val index = Json.parseToJsonElement(javaClass.getResource("/worldstate/requirements-phases-0-2.json")!!.readText()).jsonObject
    private val rows = index["rows"]!!.jsonArray.map { it.jsonObject }
    private fun JsonObject.text(key: String) = this[key]!!.jsonPrimitive.content
    private fun JsonObject.tests() = this["tests"]!!.jsonArray.map { it.jsonPrimitive.content }

    private fun exists(name: String): Boolean {
        val parts = name.split(".")
        if (parts.size != 2) return false
        return runCatching {
            Class.forName("dev.mascwa.worldstate.engine.${parts[0]}").getMethod(parts[1]).isAnnotationPresent(Test::class.java)
        }.getOrDefault(false)
    }

    @Test
    fun everyTestTheIndexNamesExists() {
        assertTrue(exists("RequirementsTest.everyTestTheIndexNamesExists"))
        assertTrue(!exists("RequirementsTest.noSuchTest") && !exists("NoSuchTest.atAll") && !exists("RequirementsTest.exists"))
        assertEquals(emptyList<String>(), rows.flatMap { row -> row.tests().filterNot(::exists).map { "${row.text("id")}: $it" } })
    }

    @Test
    fun theIndexHoldsEveryRequirementOfPhasesZeroToTwoOnce() {
        val ids = rows.map { it.text("id") }
        assertEquals(ids.size, ids.toSet().size)
        // By family, as Phase 0's digests give Phases 1 and 2, with the ten general rules.
        assertEquals(
            mapOf("ARC" to 14, "CPY" to 8, "DAT" to 6, "EC" to 11, "ETH" to 6, "G" to 10, "LLM" to 10, "PIP" to 28, "SRC" to 4, "TAX" to 13, "TST" to 7),
            ids.groupingBy { it.substringBefore("-") }.eachCount().toSortedMap(),
        )
        assertEquals(117, ids.size)
        assertTrue(rows.all { it.text("phase") in setOf("all", "1", "2") && it.text("requirement").isNotBlank() })
    }

    @Test
    fun everyRowSaysWhereItStandsAndWhatHoldsIt() {
        val listed = (index["engineer"]!!.jsonArray + index["owner"]!!.jsonArray).map { it.jsonObject.text("key") }.toSet()
        for (row in rows) {
            val id = row.text("id")
            val status = row.text("status")
            val note = row.text("note")
            assertTrue("$id: $status", status in setOf("DONE", "DEVIATION", "PARTLY", "OPEN", "OWNER"))
            when (status) {
                // What is done is held by a test, or says why no test can hold it.
                "DONE" -> assertTrue("$id is done and names no test and no reason", row.tests().isNotEmpty() || note.isNotBlank())
                // A deviation names the decision it rests on.
                "DEVIATION" -> assertTrue("$id names no decision", Regex("\\b(DEV-\\d+|F-\\d+|O-\\d+|U-\\d+)\\b").containsMatchIn(note))
                // What is unfinished says under which item it is listed, or which later phase it rests on.
                else -> assertTrue("$id is $status and names no item and no phase", Regex("\\(([AB]\\d+)\\)|Phases? \\d").containsMatchIn(note))
            }
            // An item a note names is in the lists.
            for (key in Regex("\\(([AB]\\d+)\\)").findAll(note).map { it.groupValues[1] }) assertTrue("$id names $key", key in listed)
        }
        // Nothing is listed as still open that no row points at. An item is open while its state begins with the
        // word, so a state can say how far it has come.
        val pointedAt = rows.flatMap { Regex("\\(([AB]\\d+)\\)").findAll(it.text("note")).map { m -> m.groupValues[1] }.toList() }.toSet()
        val open = (index["engineer"]!!.jsonArray + index["owner"]!!.jsonArray).map { it.jsonObject }.filter { it.text("state").startsWith("Open") }.map { it.text("key") }
        assertEquals(emptyList<String>(), open.filterNot { it in pointedAt })
    }
}

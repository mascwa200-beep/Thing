package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * U-33 as the eighth story prompt puts it (DEV-44). The owner's ruling: "A story about something that was already
 * going on in the world is judged by that ... INCITING INCIDENT is kept for the event that starts something."
 *
 * The writer says whether what the story reports was already going on, before it chooses the role, and a story
 * about something already going on is not an inciting incident. The sixth and seventh prompts carried the ruling
 * as a sentence, and the writer went on calling such stories inciting incidents (six of the seventh's seven wrong
 * roles on its first 15 stories of the set).
 */
class StoryUnderwayTest : StoryFixtures() {

    private val inciting = "INCITING INCIDENT: Estonia approves pay transparency law, 68 votes to 21"
    private val shown = "The measure follows a directive adopted by the European Union in 2023"

    private fun roles(store: Store) = store.query("SELECT primary_role FROM story") { it.getString(1) }
    private fun hold(store: Store) = store.string("SELECT reason FROM review_task WHERE status = 'OPEN' AND kind = 'HOLD'")
    private fun requests(net: FakeTransport) = net.calls.filter { it.url == ModelClient.CHAT_URL }.map { String(it.body!!) }

    // The rule. The refusal says why, and the retry that chooses another role is written. Said twice, it is refused
    // twice and no story is written.
    @Test
    fun aStoryAboutSomethingAlreadyGoingOnIsNotAnIncitingIncident() {
        val wrong = draft(role = "INCITING_INCIDENT", crawl = inciting, underway = underway(shown))
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = network(wrong, draft(underway = underway(shown)))
            val r = run(store, net)
            assertEquals("${r.counts}", listOf(1L, 2L), listOf(r.counts["written"], r.counts["requests"]))
            assertEquals(listOf("ESCALATION"), roles(store))
            assertTrue(requests(net)[1].contains(StoryJob.UNDERWAY_REFUSAL))
        }
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            modelCalls = 0
            val r = run(store, network(wrong, wrong))
            assertEquals("${r.counts}", listOf(0L, 1L), listOf(r.counts["written"], r.counts["held"]))
            assertEquals(emptyList<String>(), roles(store))
            assertEquals("Refused twice: ${StoryJob.UNDERWAY_REFUSAL}", hold(store))
        }
    }

    // An event that starts something is still an inciting incident: the answer is no, and nothing is refused.
    @Test
    fun anEventThatStartsSomethingIsStillAnIncitingIncident() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val r = run(store, network(draft(role = "INCITING_INCIDENT", crawl = inciting)))
            assertEquals("${r.counts}", listOf(1L, 1L), listOf(r.counts["written"], r.counts["requests"]))
            assertEquals(listOf("INCITING_INCIDENT"), roles(store))
        }
    }

    // The question has to be answered with true or false, and a yes has to say what shows it.
    @Test
    fun theQuestionIsAnsweredAndAYesSaysWhatShowsIt() {
        val unanswered = "underway.already must be true or false."
        val unshown = "underway.shown_by must give the words of SOURCES, or the storyline's id, that show it."
        val answers: List<Pair<JsonObject?, String>> = listOf(
            null to unanswered,
            buildJsonObject { put("already", "true"); put("shown_by", shown) } to unanswered,
            buildJsonObject { put("shown_by", shown) } to unanswered,
            buildJsonObject { put("already", true); put("shown_by", null as String?) } to unshown,
            buildJsonObject { put("already", true); put("shown_by", "  ") } to unshown,
        )
        for ((answer, fault) in answers) migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            modelCalls = 0
            val bad = draft(underway = answer)
            val r = run(store, network(bad, bad))
            assertEquals("$answer ${r.counts}", listOf(0L, 2L), listOf(r.counts["written"], r.counts["requests"]))
            assertEquals("$answer", "Refused twice: $fault", hold(store))
        }
    }

    // A story the draft itself matches to a storyline was going on: §10.1's test for an inciting incident is that no
    // existing storyline captures it. A "no" beside the match is refused, and the retry that says yes is written.
    @Test
    fun aStoryMatchedToAStorylineWasAlreadyGoingOn() {
        migratedStore().use { store ->
            store.execute("INSERT INTO storyline (id, slug, title, definition, created_at) VALUES ('sl-pay', 'pay', 'Pay transparency laws', 'Laws on pay.', ?)", ago(5000))
            store.passed("c1", "TIER_1", "TIER_2")
            val net = network(draft(storyline = "sl-pay"), draft(storyline = "sl-pay", underway = underway("sl-pay")))
            val r = run(store, net)
            assertEquals("${r.counts}", listOf(1L, 2L), listOf(r.counts["written"], r.counts["requests"]))
            assertTrue(requests(net)[1].contains("The story is matched to storyline sl-pay, so underway.already is true."))
            assertEquals(listOf("sl-pay"), store.query("SELECT storyline_id FROM story") { it.getString(1) })
        }
        // Matched, answered yes, and called an inciting incident: the rule holds there too.
        migratedStore().use { store ->
            store.execute("INSERT INTO storyline (id, slug, title, definition, created_at) VALUES ('sl-pay', 'pay', 'Pay transparency laws', 'Laws on pay.', ?)", ago(5000))
            store.passed("c1", "TIER_1", "TIER_2")
            modelCalls = 0
            val wrong = draft(role = "INCITING_INCIDENT", crawl = inciting, storyline = "sl-pay", underway = underway("sl-pay"))
            run(store, network(wrong, wrong))
            assertEquals("Refused twice: ${StoryJob.UNDERWAY_REFUSAL}", hold(store))
        }
    }

    // Under the seventh prompt and those before it nothing is asked, and a draft that says nothing of it is written
    // as before. The eighth asks: staging writes with it, and production too since 2026-12-27 (U-39).
    @Test
    fun underAnEarlierStoryPromptNothingIsAsked() {
        for (version in listOf("v4", "v7")) migratedStore().use { store ->
            val profile = writingWith(version)
            store.passed("c1", "TIER_1", "TIER_2")
            modelCalls = 0
            val net = network(draft(role = "INCITING_INCIDENT", crawl = inciting, underway = null))
            val r = run(store, net, profile)
            assertEquals("$version ${r.counts}", listOf(1L, 1L), listOf(r.counts["written"], r.counts["requests"]))
            assertTrue(version, !requests(net).single().contains("classification.underway"))
        }
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            modelCalls = 0
            val net = network(draft())
            run(store, net)
            assertTrue(requests(net).single().contains("classification.underway"))
        }
        assertEquals(listOf(true, true), listOf("staging", "production").map { StoryJob.asksUnderway(StoryJob.prompt(ConfigLoader.load(it))) })
        // The eighth asked first, and every later one asks.
        assertEquals(listOf(false, true, true, true, true), listOf("v7", "v8", "v9", "v10", "v11").map { StoryJob.asksUnderway(StoryJob.prompt(writingWith(it))) })
    }
}

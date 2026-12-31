package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The story prompts as shipped (LLM-10), and the third one's passage on what the checks refuse (U-14). A shipped
 * prompt version never changes: each is pinned by the digest of its text, as the gate's are.
 */
class StoryPromptTest {

    private fun digest(p: Prompt) = java.security.MessageDigest.getInstance("SHA-256").digest(p.task.toByteArray()).joinToString("") { "%02x".format(it) }

    // DEV-53: the eleventh story prompt is the tenth with one passage before the checks, on whose words a sentence may
    // be given to, and nothing else. No check reads the passage, so it is not among the checks, whose every line a
    // program holds a draft to.
    @Test
    fun theEleventhStoryPromptIsTheTenthWithThePassageOnSpeakers() {
        val v10 = StoryJob.PROMPT_V10.task
        val v11 = StoryJob.PROMPT_V11.task
        assertEquals(v10.replace("\n${StoryJob.CHECKS}\n", "\n${StoryJob.SPEAKERS}\n\n${StoryJob.CHECKS}\n"), v11)
        assertEquals(listOf(1, 0), listOf(v11, v10).map { it.split(StoryJob.SPEAKERS).size - 1 })
        assertTrue(v11.indexOf(StoryJob.SPEAKERS) < v11.indexOf(StoryJob.CHECKS) && StoryJob.SPEAKERS !in StoryJob.CHECKS)
        // The three makes of sentence production published on 2026-12-27, each named in it.
        for (rule in listOf(
            "only where a SOURCE gives those words to that same person or body",
            "Never give it to a person or a body that the SOURCE quotes or names before or after it.",
            "Never join what a SOURCE has a speaker say with what SOURCES state elsewhere",
        )) assertTrue(rule, rule in StoryJob.SPEAKERS)
        assertEquals(
            listOf(StoryJob.PROMPT_V10.tier, StoryJob.PROMPT_V10.maxTokens, StoryJob.PROMPT_V10.reasoning),
            listOf(StoryJob.PROMPT_V11.tier, StoryJob.PROMPT_V11.maxTokens, StoryJob.PROMPT_V11.reasoning),
        )
        assertEquals(listOf(true, true, false), listOf(StoryJob.asksUnderway(StoryJob.PROMPT_V11), StoryJob.asksMedia(StoryJob.PROMPT_V11), StoryJob.readsLanguages(StoryJob.PROMPT_V11)))
    }

    @Test
    fun theShippedStoryPromptsKeepTheirText() {
        assertEquals(
            listOf(
                "prompt.story.v1" to "426207f0b6232c032452e71706d2b3f9a3948e350cb2f8ebeab98c4f72dd0817",
                "prompt.story.v2" to "ee79dde6a0e3b2e20ff37ded682555ce3da64c4b080e4733ca03cfb89df00b7d",
                "prompt.story.v3" to "32b663a67941042f7936c88425ae8200cd52f5df49e219ff9ff1f53f45cf2f83",
                "prompt.story.v4" to "fff313cc9fe3e78d9955eb813354f46e75d0faf4be06db495a048e81d794e1f2",
                "prompt.story.v5" to "5701daa70a527ead5e6a6cc710ec9d616c1c5728a5f61f2c8ce9036246a2a279",
                "prompt.story.v6" to "211ced8a942e940a04b7cb7fd51723c12d20e1ea5acfbb49a1dcd774f250250c",
                "prompt.story.v7" to "0385e74c84f024e79cb8d5c029b00a6af48bf543c6884db187412f50a7657ce5",
                "prompt.story.v8" to "2bcbbe556b13a23b2a190133bf510739ad596d221cec37276904cce6266dc6b7",
                "prompt.story.v9" to "0acd8e65d8a08d0a7e67218f47a3b361484453ef7381747f2c4f280c03de80f8",
                "prompt.story.v10" to "0970b0d646bf3245816edf9a7207b0fe5a2aa72dce6a5e8ca2c8b8f3808ada26",
                "prompt.story.v11" to "ff82fe10c37ad32f19b1e05a70abb530719da446ab09ea88c3680d1a23f1acc7",
            ),
            listOf(StoryJob.PROMPT, StoryJob.PROMPT_V2, StoryJob.PROMPT_V3, StoryJob.PROMPT_V4, StoryJob.PROMPT_V5, StoryJob.PROMPT_V6, StoryJob.PROMPT_V7, StoryJob.PROMPT_V8, StoryJob.PROMPT_V9, StoryJob.PROMPT_V10, StoryJob.PROMPT_V11).map { it.name to digest(it) },
        )
    }

    // Story prompt v3 is v2 with one passage placed before OUTPUT and nothing else changed. Taken out again, what
    // is left is v2, letter for letter.
    @Test
    fun storyPromptThreeIsTwoWithThePassageOnTheChecks() {
        val v3 = StoryJob.PROMPT_V3.task
        assertEquals(1, v3.split(StoryJob.CHECKS).size - 1)
        assertEquals(StoryJob.PROMPT_V2.task, v3.replace("\n" + StoryJob.CHECKS + "\n", ""))
        assertTrue("the passage stands before OUTPUT", v3.indexOf(StoryJob.CHECKS) < v3.indexOf("\nOUTPUT\n"))
        assertEquals(listOf(StoryJob.PROMPT_V2.tier, StoryJob.PROMPT_V2.maxTokens), listOf(StoryJob.PROMPT_V3.tier, StoryJob.PROMPT_V3.maxTokens))
    }

    // Story prompt v4 is v3 with the passage on media of uncertain origin placed before the passage on the checks,
    // and one field added to the OUTPUT shape (§18.3, ETH-09). Taken out again, what is left is v3, letter for letter.
    @Test
    fun storyPromptFourIsThreeWithThePassageOnMediaAndItsField() {
        val v4 = StoryJob.PROMPT_V4.task
        assertEquals(listOf(1, 1), listOf(StoryJob.MEDIA, StoryJob.MEDIA_SHAPE).map { v4.split(it).size - 1 })
        assertEquals(StoryJob.PROMPT_V3.task, v4.replace(StoryJob.MEDIA + "\n\n", "").replace("  " + StoryJob.MEDIA_SHAPE + "\n", ""))
        assertTrue("the passage stands before the passage on the checks", v4.indexOf(StoryJob.MEDIA) < v4.indexOf(StoryJob.CHECKS))
        assertTrue("the field stands in the OUTPUT shape", v4.indexOf(StoryJob.MEDIA_SHAPE) > v4.indexOf("\nOUTPUT\n"))
        assertEquals(listOf(StoryJob.PROMPT_V3.tier, StoryJob.PROMPT_V3.maxTokens), listOf(StoryJob.PROMPT_V4.tier, StoryJob.PROMPT_V4.maxTokens))
        // Whether a verification is enough is the engine's to decide, so the writer is told neither the rule nor
        // what follows from its answer: a writer that knows can answer its way round the hold.
        for (word in listOf("tier", "Tier", "primary", "held", "hold", "publish")) assertTrue("the passage says \"$word\"", !StoryJob.MEDIA.contains(word))
        assertEquals(listOf(false, false, false, true), listOf(StoryJob.PROMPT, StoryJob.PROMPT_V2, StoryJob.PROMPT_V3, StoryJob.PROMPT_V4).map { StoryJob.asksMedia(it) })
        assertEquals(false, StoryJob.asksMedia(GateJob.PROMPT_V4))
    }

    // The passage tells the writer what the checks refuse, so it has to name what they do refuse: every word on
    // the two lists, and every limit as the configuration (Appendix B.3) gives it. If a list or a limit moves, this
    // fails, and the passage needs a new prompt version.
    @Test
    fun thePassageNamesEveryWordAndEveryLimitTheChecksUse() {
        val passage = StoryJob.CHECKS
        for (word in Voice.FORECAST_WORDS + Voice.FORBIDDEN_WORDS) {
            assertTrue("the passage does not name \"$word\"", Regex("(?<![\\p{L}-])${Regex.escape(word)}(?![\\p{L}-])").containsMatchIn(passage))
        }
        val config = ConfigLoader.load("production")
        fun limit(name: String) = config.at("limits", name)!!.jsonPrimitive.content.toDouble().toInt()
        fun range(name: String) = (config.at("limits", name) as JsonArray).map { it.jsonPrimitive.content.toDouble().toInt() }
        for (line in listOf(
            "headline: at most ${limit("headline_chars")} characters",
            "crawl: at most ${limit("crawl_chars")} characters with its label",
            "deck: at most ${limit("deck_words")} words",
            "summary: ${range("summary_words")[0]} to ${range("summary_words")[1]} words",
            "cover_line: at most ${limit("cover_line_words")} words",
            "broadcast_script: ${range("script_sentences")[0]} to ${range("script_sentences")[1]} sentences and at most ${limit("script_words")} words",
            "key_figures: ${range("key_figures")[0]} to ${range("key_figures")[1]} (none when SOURCES give titles only)",
            "The quote. At most ${limit("quote_words_max")} words",
        )) assertTrue("the passage does not say \"$line\"", passage.contains(line))
        // What the passage says of abbreviations in the script is how the check counts sentences.
        assertEquals(3, Voice.sentences("The U.S. Senate passed the bill. It takes effect in March.").size)
        assertEquals(2, Voice.sentences("The US Senate passed the bill. It takes effect in March.").size)
    }

    // Story prompt v5 is v4 with the passage on SOURCES in other languages placed after the passage on the checks,
    // which it reads again for such a SOURCE, and nothing else (EC-29, U-28, DEV-36). It is the first under which
    // the writer is given a report in another language.
    @Test
    fun theFifthStoryPromptAddsThePassageOnOtherLanguagesAndNothingElse() {
        val v5 = StoryJob.PROMPT_V5.task
        assertEquals(1, v5.split(StoryJob.LANGUAGES).size - 1)
        assertEquals(StoryJob.PROMPT_V4.task, v5.replace("\n" + StoryJob.LANGUAGES + "\n", ""))
        assertTrue("the passage stands after the checks and before OUTPUT",
            v5.indexOf(StoryJob.CHECKS) < v5.indexOf(StoryJob.LANGUAGES) && v5.indexOf(StoryJob.LANGUAGES) < v5.indexOf("\nOUTPUT\n"))
        assertEquals(listOf(StoryJob.PROMPT_V4.tier, StoryJob.PROMPT_V4.maxTokens, StoryJob.PROMPT_V4.reasoning),
            listOf(StoryJob.PROMPT_V5.tier, StoryJob.PROMPT_V5.maxTokens, StoryJob.PROMPT_V5.reasoning))
        val all = listOf(StoryJob.PROMPT, StoryJob.PROMPT_V2, StoryJob.PROMPT_V3, StoryJob.PROMPT_V4, StoryJob.PROMPT_V5)
        assertEquals(listOf(false, false, false, false, true), all.map { StoryJob.readsLanguages(it) })
        assertEquals(listOf(false, false, false, true, true), all.map { StoryJob.asksMedia(it) })
        assertEquals(false, StoryJob.readsLanguages(GateJob.PROMPT_V5))
        // Each of the three checks it reads again is named by the number it has in the passage on the checks.
        for (check in listOf("2. Numbers.", "3. Names.", "6. The quote.")) assertTrue(check, check in StoryJob.CHECKS)
        assertTrue("checks 2, 3 and 6" in StoryJob.LANGUAGES)
    }

    // The sixth story prompt is the fourth with the owner's four rulings and nothing else (U-37, DEV-40). Each
    // ruling stands in it in the words the owner chose, the first of them being the ruling of U-33. It is not built
    // on the fifth: its writer is asked about media, and is given no report in another language (U-30).
    @Test
    fun theSixthStoryPromptIsTheFourthWithTheOwnersFourRulings() {
        val v6 = StoryJob.PROMPT_V6.task
        assertEquals(1, v6.split(StoryJob.RULINGS).size - 1)
        assertEquals(StoryJob.PROMPT_V4.task, v6.replace("\n" + StoryJob.RULINGS + "\n", ""))
        assertTrue("the rulings stand after the TAXONOMY and before the passage on media",
            v6.indexOf("TAXONOMY\n") < v6.indexOf(StoryJob.RULINGS) && v6.indexOf(StoryJob.RULINGS) < v6.indexOf(StoryJob.MEDIA))
        for (ruling in listOf(
            "A story about something that was already going on in the world is judged by that: an outbreak in its seventh month is an ESCALATION, " +
                "even where the app has no storyline for it yet. INCITING INCIDENT is kept for the event that starts something.",
            "Score the event this story reports, not the larger matter it belongs to.",
            "A measure one state takes against another in a conflict, such as a sanction or an entry ban, belongs to CONFLICT_SECURITY.",
            "Where a source says likely, suspected or alleged, the story says so too, in its headline as well.",
        )) assertEquals(ruling, 1, StoryJob.RULINGS.split(ruling).size - 1)
        assertEquals(6, StoryJob.RULINGS.lines().size)
        assertEquals(listOf(StoryJob.PROMPT_V4.tier, StoryJob.PROMPT_V4.maxTokens, StoryJob.PROMPT_V4.reasoning),
            listOf(StoryJob.PROMPT_V6.tier, StoryJob.PROMPT_V6.maxTokens, StoryJob.PROMPT_V6.reasoning))
        assertEquals(listOf(true, false), listOf(StoryJob.asksMedia(StoryJob.PROMPT_V6), StoryJob.readsLanguages(StoryJob.PROMPT_V6)))
        assertEquals(listOf(true, false), listOf(StoryJob.readsLanguages(StoryJob.PROMPT_V5), StoryJob.readsLanguages(GateJob.PROMPT_V6)))
    }

    // The seventh story prompt is the sixth with Chapter 10's own tables where the first six had them shortened
    // (DEV-43): each plot role with its test and its example, each world system with all that it covers, and what
    // each level of magnitude measures. §14.4 says the TAXONOMY holds them, and the labelers of the story set were
    // given them in full, where the writer had only the definitions. Put back as they were, what is left is the
    // sixth, letter for letter: the owner's four rulings stand in it unchanged.
    @Test
    fun theSeventhStoryPromptGivesTheTaxonomyAsTheSpecificationWroteIt() {
        val v7 = StoryJob.PROMPT_V7.task
        val passages = listOf(
            StoryJob.ROLES_SHORTENED to StoryJob.ROLES_AS_WRITTEN,
            StoryJob.SYSTEMS_SHORTENED to StoryJob.SYSTEMS_AS_WRITTEN,
            StoryJob.MAGNITUDE_SHORTENED to StoryJob.MAGNITUDE_AS_WRITTEN,
        )
        for ((short, written) in passages) {
            assertEquals(listOf(1, 0), listOf(short, written).map { StoryJob.PROMPT_V6.task.split(it).size - 1 })
            assertEquals(listOf(0, 1), listOf(short, written).map { v7.split(it).size - 1 })
        }
        assertEquals(StoryJob.PROMPT_V6.task, passages.fold(v7) { task, (short, written) -> task.replace(written, short) })
        // §10.1, word for word: every role's definition, test and example.
        assertEquals(
            listOf(
                "Plot roles. Each has a definition, a test to apply and an example (invented):",
                "- FORESHADOWING: A small, early sign of a larger change that has not arrived. Test: Direct effects are small, but it is an early instance of something that would be large if it spread. Example: One town pilots robot mail delivery.",
                "- INCITING_INCIDENT: The event that starts a new storyline. Test: No existing storyline captures it; it opens a new trajectory. Example: The first state requires AI systems to disclose themselves.",
                "- ESCALATION: Raises the stakes in a storyline already underway. Test: Same direction as the storyline, at larger scale or speed. Example: A third state passes a disclosure law.",
                "- TURNING_POINT: Changes a storyline's direction, or opens or closes branches. Test: After it, at least one future's branch structure or odds change materially. Always starts provisional. Example: The first fully robotic car plant opens.",
                "- FALLOUT: A consequence of an earlier story. Test: Causally downstream of a known story. Must link to it. Example: A union calls a strike vote after the plant opens.",
                "- REVERSAL: Undoes or rolls back an earlier change. Test: Negates a prior story: repeal, cancellation, overturned ruling, closure. Must link to it. Example: A court strikes down the disclosure law.",
                "- WORLD_DETAIL: Shows how the changed world now works day to day. Test: Describes new everyday infrastructure, products or behavior that follow from a storyline. Example: A city paints lanes for delivery robots.",
            ),
            StoryJob.ROLES_AS_WRITTEN.lines(),
        )
        // §10.2: what the first six prompts left out of a system.
        for (left in listOf(
            "consumer and industrial technology", "work arrangements", "cost of living", "elections as institutions", "public administration",
            "family, religion as social institution", "pollution", "food systems as health", "urban form", "surveillance", "policing as institution",
            "energy physics",
        )) assertTrue(left, left in StoryJob.SYSTEMS_AS_WRITTEN && left !in StoryJob.SYSTEMS_SHORTENED)
        assertEquals(listOf("World systems. Each covers:") + WorldSystem.entries.map { "- ${it.name}:" }, StoryJob.SYSTEMS_AS_WRITTEN.lines().map { it.substringBefore(": ").let { head -> if (head.startsWith("- ")) "$head:" else head } })
        // §10.3: what each of the three levels measures.
        for (what in listOf("breadth (who is directly affected): ", "depth (how much their lives change): ", "durability (how hard it is to undo): ")) {
            assertTrue(what, what in StoryJob.MAGNITUDE_AS_WRITTEN && what !in StoryJob.MAGNITUDE_SHORTENED)
        }
        // The gate's role rule still follows the roles, and the rulings and the passage on media stand once.
        assertTrue(v7.contains(StoryJob.ROLES_AS_WRITTEN + "\n" + StoryJob.GATE_RULE))
        assertEquals(listOf(1, 1), listOf(StoryJob.RULINGS, StoryJob.MEDIA).map { v7.split(it).size - 1 })
        assertEquals(listOf(StoryJob.PROMPT_V6.tier, StoryJob.PROMPT_V6.maxTokens, StoryJob.PROMPT_V6.reasoning),
            listOf(StoryJob.PROMPT_V7.tier, StoryJob.PROMPT_V7.maxTokens, StoryJob.PROMPT_V7.reasoning))
        assertEquals(listOf(true, false), listOf(StoryJob.asksMedia(StoryJob.PROMPT_V7), StoryJob.readsLanguages(StoryJob.PROMPT_V7)))
    }

    // The eighth story prompt is the seventh with one passage and one field (DEV-44): the owner's ruling on the plot
    // role (U-33) put as a question the writer answers before it chooses the role. The passage stands after the
    // rulings, the field stands first in the OUTPUT shape's classification, and with both taken out what is left is
    // the seventh, letter for letter.
    @Test
    fun theEighthStoryPromptAsksWhetherTheMatterWasAlreadyGoingOn() {
        val v8 = StoryJob.PROMPT_V8.task
        assertEquals(listOf(1, 1), listOf(StoryJob.UNDERWAY, StoryJob.UNDERWAY_SHAPE).map { v8.split(it).size - 1 })
        assertEquals(StoryJob.PROMPT_V7.task, v8.replace("\n" + StoryJob.UNDERWAY + "\n", "").replace(StoryJob.UNDERWAY_SHAPE + " ", ""))
        assertTrue("the question stands after the rulings and before the passage on media",
            v8.indexOf(StoryJob.RULINGS) < v8.indexOf(StoryJob.UNDERWAY) && v8.indexOf(StoryJob.UNDERWAY) < v8.indexOf(StoryJob.MEDIA))
        assertTrue("and its field is the first of the classification, before the role", v8.contains("{\"classification\": {" + StoryJob.UNDERWAY_SHAPE + " \"primary_role\": role,"))
        // The owner's words stand in it, and what follows from a yes.
        for (words in listOf(
            "was what this story reports already going on in the world before this event?",
            "whether or not STORYLINES, the app's own list, holds a storyline for it",
            "the primary role is not INCITING_INCIDENT, which is kept for the event that starts something",
        )) assertEquals(words, 1, StoryJob.UNDERWAY.split(words).size - 1)
        assertEquals(5, StoryJob.UNDERWAY.lines().size)
        assertEquals(listOf(StoryJob.PROMPT_V7.tier, StoryJob.PROMPT_V7.maxTokens, StoryJob.PROMPT_V7.reasoning),
            listOf(StoryJob.PROMPT_V8.tier, StoryJob.PROMPT_V8.maxTokens, StoryJob.PROMPT_V8.reasoning))
        assertEquals(listOf(true, false, true, false), listOf(StoryJob.asksUnderway(StoryJob.PROMPT_V8), StoryJob.asksUnderway(StoryJob.PROMPT_V7), StoryJob.asksMedia(StoryJob.PROMPT_V8), StoryJob.readsLanguages(StoryJob.PROMPT_V8)))
        assertEquals(false, StoryJob.asksUnderway(GateJob.PROMPT_V6))
    }

    // The ninth story prompt is the eighth with its question put of the matter the event belongs to (DEV-45): under
    // the eighth the writer said "no" for a rate rise amid "persistent inflation" and for a wage rise at a "regular
    // review", reading the question of the event alone. One passage stands in the other's place, and nothing else
    // differs: the field, its place in the shape and the checks are the eighth's.
    @Test
    fun theNinthStoryPromptAsksItOfTheMatterAndNotOfTheEventAlone() {
        val v9 = StoryJob.PROMPT_V9.task
        assertEquals(listOf(0, 1, 1), listOf(StoryJob.UNDERWAY, StoryJob.UNDERWAY_STEP, StoryJob.UNDERWAY_SHAPE).map { v9.split(it).size - 1 })
        assertEquals(StoryJob.PROMPT_V8.task, v9.replace(StoryJob.UNDERWAY_STEP, StoryJob.UNDERWAY))
        for (words in listOf(
            "was this event a further step in something that was already going on in the world before it?",
            "the event continues it, repeats it, answers it or adds to it",
            "whether or not STORYLINES, the app's own list, holds a storyline for it",
            "It is false only where SOURCES show nothing of the kind.",
            "the primary role is not INCITING_INCIDENT, which is kept for the event that starts something",
        )) assertEquals(words, 1, StoryJob.UNDERWAY_STEP.split(words).size - 1)
        assertEquals(listOf(5, 5), listOf(StoryJob.UNDERWAY, StoryJob.UNDERWAY_STEP).map { it.lines().size })
        // The second passage's third line, on what a yes gives, is the first's.
        assertEquals(StoryJob.UNDERWAY.lines()[3], StoryJob.UNDERWAY_STEP.lines()[3])
        assertEquals(listOf(StoryJob.PROMPT_V8.tier, StoryJob.PROMPT_V8.maxTokens, StoryJob.PROMPT_V8.reasoning),
            listOf(StoryJob.PROMPT_V9.tier, StoryJob.PROMPT_V9.maxTokens, StoryJob.PROMPT_V9.reasoning))
        assertEquals(listOf(true, true, false), listOf(StoryJob.asksUnderway(StoryJob.PROMPT_V9), StoryJob.asksMedia(StoryJob.PROMPT_V9), StoryJob.readsLanguages(StoryJob.PROMPT_V9)))
    }

    // The tenth story prompt is the eighth with the owner's ruling on the world system beside the four of U-37 (U-38,
    // DEV-47): under the eighth, 14 of the story set's 22 wrong systems were a story filed under POWER_GOVERNANCE that
    // the owner's labels file by what the act is about. The ruling is in the owner's words, the ruling on sanctions
    // stays as it stood, and nothing else differs from the eighth.
    @Test
    fun theTenthStoryPromptCarriesTheOwnersRulingOnTheWorldSystem() {
        val v10 = StoryJob.PROMPT_V10.task
        assertEquals("Choose it by what the event changes or governs, not by the kind of body that acted.", StoryJob.WORLD_SYSTEM_RULING)
        assertEquals(listOf(0, 1, 1), listOf(StoryJob.RULINGS, StoryJob.RULINGS_V10, StoryJob.WORLD_SYSTEM_RULING).map { v10.split(it).size - 1 })
        // With the eighth's rulings put back, what is left is the eighth, letter for letter.
        assertEquals(StoryJob.PROMPT_V8.task, v10.replace(StoryJob.RULINGS_V10, StoryJob.RULINGS))
        val four = StoryJob.RULINGS.lines()
        val five = StoryJob.RULINGS_V10.lines()
        assertEquals(listOf(6, 6), listOf(four.size, five.size))
        assertEquals("These five are the owner's rulings. Read them with the TAXONOMY and the house rules; where they differ from either, the rulings stand.", five[1])
        // The new ruling stands first under its heading, and the one on sanctions after it, word for word.
        assertEquals(
            "The world system. Choose it by what the event changes or governs, not by the kind of body that acted. A measure one state takes " +
                "against another in a conflict, such as a sanction or an entry ban, belongs to CONFLICT_SECURITY.",
            five[4],
        )
        assertEquals(four[4].removePrefix("The world system. "), five[4].removePrefix("The world system. " + StoryJob.WORLD_SYSTEM_RULING + " "))
        // Every other line is the eighth's: the heading, the role, the magnitude and the certainty.
        assertEquals(listOf(0, 2, 3, 5).map { four[it] }, listOf(0, 2, 3, 5).map { five[it] })
        // It is built on the eighth and not on the ninth: its question is the eighth's.
        assertEquals(listOf(1, 0), listOf(StoryJob.UNDERWAY, StoryJob.UNDERWAY_STEP).map { v10.split(it).size - 1 })
        assertEquals(listOf(StoryJob.PROMPT_V8.tier, StoryJob.PROMPT_V8.maxTokens, StoryJob.PROMPT_V8.reasoning),
            listOf(StoryJob.PROMPT_V10.tier, StoryJob.PROMPT_V10.maxTokens, StoryJob.PROMPT_V10.reasoning))
        assertEquals(listOf(true, true, false), listOf(StoryJob.asksUnderway(StoryJob.PROMPT_V10), StoryJob.asksMedia(StoryJob.PROMPT_V10), StoryJob.readsLanguages(StoryJob.PROMPT_V10)))
    }

    // Which story prompt a profile writes with. Staging tried v3 first (U-14), and production wrote with it on
    // the owner's word (U-17). Staging writes with v4 since 2026-12-24 (ETH-09), and production since the owner's
    // word of 2026-12-25 (U-32). It tried v5 for three runs that day (EC-29), until the owner chose to wait for English (U-30). A profile that names none writes with v2. A value the engine does not know is
    // refused when the configuration is read, and under specification 1.0's gate the story prompt is the first
    // one whatever the key says.
    @Test
    fun theProfileChoosesTheStoryPromptAndAnUnknownValueIsRefused() {
        // Staging tried the sixth, with the owner's four rulings, from 2026-12-25 (U-37); the seventh, the sixth with
        // Chapter 10's own tables, on 2026-12-26 (DEV-43); the eighth, which asks U-33's question, that day (DEV-44);
        // and tried the ninth, which asks it of the matter and not of the event alone (DEV-45), for three runs. The
        // ninth was no better on the stories both answered, and twice called a story a turning point, so staging
        // writes with the eighth again. Production writes with the eighth since the owner's word of 2026-12-27 (U-39).
        // Staging tries the tenth since that day: the eighth with the owner's ruling on the world system (U-38, DEV-47).
        // With its hundred answered (world system 83 right against 78), production writes with it too (U-41, DEV-50).
        // Staging tries the eleventh since later that day (DEV-53): production's is the tenth until the owner's word.
        assertEquals(listOf("prompt.story.v11", "prompt.story.v10"), listOf("staging", "production").map { StoryJob.prompt(ConfigLoader.load(it)).name })
        // U-30 (the owner: "Wait for English"): no profile's writer is given a report in another language.
        assertEquals(listOf(false, false), listOf("staging", "production").map { StoryJob.readsLanguages(StoryJob.prompt(ConfigLoader.load(it))) })
        fun profile(pipeline: String) = layers("staging.json" to """{"environment":"staging","release_tag":"world-state-staging","pipeline":{$pipeline}}""")
        fun prompt(pipeline: String) = StoryJob.prompt(ConfigLoader.load("staging", profile(pipeline))).name
        assertEquals("prompt.story.v2", prompt(""""gate_definition":"u12""""))
        assertEquals("prompt.story.v2", prompt(""""gate_definition":"u12","story_prompt":"v2""""))
        assertEquals("prompt.story.v3", prompt(""""gate_definition":"u11","story_prompt":"v3""""))
        assertEquals("prompt.story.v4", prompt(""""gate_definition":"u12","story_prompt":"v4""""))
        assertEquals("prompt.story.v5", prompt(""""gate_definition":"u12","story_prompt":"v5""""))
        assertEquals("prompt.story.v6", prompt(""""gate_definition":"u12","story_prompt":"v6""""))
        assertEquals("prompt.story.v7", prompt(""""gate_definition":"u12","story_prompt":"v7""""))
        assertEquals("prompt.story.v8", prompt(""""gate_definition":"u12","story_prompt":"v8""""))
        assertEquals("prompt.story.v9", prompt(""""gate_definition":"u12","story_prompt":"v9""""))
        assertEquals("prompt.story.v10", prompt(""""gate_definition":"u12","story_prompt":"v10""""))
        assertEquals("prompt.story.v11", prompt(""""gate_definition":"u12","story_prompt":"v11""""))
        assertEquals("prompt.story.v1", prompt(""""gate_definition":"spec-1.0","story_prompt":"v4""""))
        for (bad in listOf("\"v12\"", "\"v1\"", "\"4\"", "4", "null", "[\"v4\"]")) {
            assertThrows(bad, ConfigError::class.java) { ConfigLoader.load("staging", profile(""""gate_definition":"u12","story_prompt":$bad""")) }
        }
    }
}

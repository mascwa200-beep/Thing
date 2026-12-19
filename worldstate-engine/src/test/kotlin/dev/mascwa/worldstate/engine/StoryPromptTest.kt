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

    @Test
    fun theShippedStoryPromptsKeepTheirText() {
        assertEquals(
            listOf(
                "prompt.story.v1" to "426207f0b6232c032452e71706d2b3f9a3948e350cb2f8ebeab98c4f72dd0817",
                "prompt.story.v2" to "ee79dde6a0e3b2e20ff37ded682555ce3da64c4b080e4733ca03cfb89df00b7d",
                "prompt.story.v3" to "32b663a67941042f7936c88425ae8200cd52f5df49e219ff9ff1f53f45cf2f83",
            ),
            listOf(StoryJob.PROMPT, StoryJob.PROMPT_V2, StoryJob.PROMPT_V3).map { it.name to digest(it) },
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

    // Which story prompt a profile writes with. Staging tried v3 first (U-14), and production writes with it on
    // the owner's word (U-17). A profile that names none writes with v2. A value the engine does not know is
    // refused when the configuration is read, and under specification 1.0's gate the story prompt is the first
    // one whatever the key says.
    @Test
    fun theProfileChoosesTheStoryPromptAndAnUnknownValueIsRefused() {
        assertEquals("prompt.story.v3", StoryJob.prompt(ConfigLoader.load("staging")).name)
        assertEquals("prompt.story.v3", StoryJob.prompt(ConfigLoader.load("production")).name)
        fun profile(pipeline: String) = layers("staging.json" to """{"environment":"staging","release_tag":"world-state-staging","pipeline":{$pipeline}}""")
        fun prompt(pipeline: String) = StoryJob.prompt(ConfigLoader.load("staging", profile(pipeline))).name
        assertEquals("prompt.story.v2", prompt(""""gate_definition":"u12""""))
        assertEquals("prompt.story.v2", prompt(""""gate_definition":"u12","story_prompt":"v2""""))
        assertEquals("prompt.story.v3", prompt(""""gate_definition":"u11","story_prompt":"v3""""))
        assertEquals("prompt.story.v1", prompt(""""gate_definition":"spec-1.0","story_prompt":"v3""""))
        for (bad in listOf("\"v4\"", "\"3\"", "3", "null", "[\"v3\"]")) {
            assertThrows(bad, ConfigError::class.java) { ConfigLoader.load("staging", profile(""""gate_definition":"u12","story_prompt":$bad""")) }
        }
    }
}

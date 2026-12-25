package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §21.2's three story sets (plot role, world system, magnitude; TST-02, DEV-39): the hundred stories, how the file
 * is read, and how an answer is scored against its labels.
 */
class GoldenStoryTest {

    private fun case(id: String, label: String? = null, story: String = """"headline":"H","deck":"D","summary":"One two three."""", source: String = "") =
        """{"id":"$id","story_id":"st-$id","published_at":"2026-12-20T10:00:00Z","story":{$story},"gate_kind":"CHANGE_NOW",
           "sources":[{"outlet":"wire.example","tier":"TIER_1","published_at":"2026-12-20T09:00:00Z","title":"T","url":"https://wire.example/a"$source}],
           "earlier_stories":[{"id":"st-0","date":"2026-12-19","headline":"Earlier"}]${label?.let { ""","label":$it""" } ?: ""}}"""

    private fun set(vararg cases: String, labelled: Boolean = false, reviewed: Boolean = false) =
        """{"set":"story-test","reviewed":$reviewed,"labelled":$labelled,"cases":[${cases.joinToString(",")}]}"""

    private val wave = """{"role":"ESCALATION","system":"LABOR_ECONOMY","breadth":2,"depth":1,"durability":2}"""

    // The hundred stories of 25 Dec 2026, as the tool drew them from production's state. They carry the engine's own
    // text and their sources' headlines and links, and nothing that could be an article (F-02). They carry no labels
    // yet: two blind labelers draft those, last of all (U-26), and the owner corrects them.
    @Test
    fun theBundledStorySetHoldsAHundredStoriesAndNoArticleText() {
        val set = StorySet.bundled(StorySet.STORY_V1)!!
        assertEquals(listOf("story-v1", 100, 100), listOf(set.name, set.cases.size, set.cases.map { it.id }.toSet().size))
        assertEquals(100, set.cases.map { it.storyId }.toSet().size)
        assertTrue(set.cases.all { it.sources.size in 1..StorySet.MAX_SOURCES })
        assertTrue(set.cases.flatMap { it.sources }.all { it.title.length < 300 && '\n' !in it.title && it.url.startsWith("http") })
        // The longest summary of the hundred has 220 words: a summary, and no article.
        assertEquals(220, set.cases.maxOf { it.summary.split(Regex("\\s+")).size })
        // One report an outlet, as the writer's own choice of sources goes.
        assertTrue(set.cases.all { c -> c.sources.map { it.outlet }.toSet().size == c.sources.size })
        // Not labelled yet, so not the owner's yet, and no case carries a label.
        assertEquals(listOf(false, false, 0), listOf(set.labelled, set.reviewed, set.reference.size))
    }

    @Test
    fun aSetIsReadStrictly() {
        fun refused(text: String, words: String) {
            val e = assertThrows(IllegalArgumentException::class.java) { StorySet.parse(text) }
            assertTrue(e.message, e.message!!.contains(words))
        }
        assertEquals(2, StorySet.parse(set(case("a"), case("b"))).cases.size)
        refused(set(case("a"), case("a")), "appears twice")
        // A half-labelled file is refused, either way round.
        refused(set(case("a", wave)), "not marked labelled")
        refused(set(case("a", wave), case("b"), labelled = true), "carries no label")
        refused(set(case("a"), reviewed = true), "not labelled")
        assertEquals(1, StorySet.parse(set(case("a", wave), labelled = true, reviewed = true)).reference.size)
        // A label names a role of the seven, a system of the ten and three levels from 0 to 3.
        refused(set(case("a", wave.replace("ESCALATION", "CLIMAX")), labelled = true), "plot role")
        refused(set(case("a", wave.replace("LABOR_ECONOMY", "SPORT")), labelled = true), "world system")
        refused(set(case("a", wave.replace("\"depth\":1", "\"depth\":4")), labelled = true), "depth must be a level")
        // F-02: a case holds no article. Not as a field of its own, and not under the summary's name.
        refused(set(case("a", source = ""","text":"The article's words."""")), "headline and link only")
        refused(set(case("a", story = """"headline":"H","deck":"D","summary":"S","text":"The article's words."""")), "headline, deck and summary only")
        refused(set(case("a", story = """"headline":"H","deck":"D","summary":"${"word ".repeat(301).trim()}"""")), "longer than a story's summary")
    }

    @Test
    fun theScoreCountsAgreementOnRoleSystemAndTheClassOfMagnitude() {
        fun label(role: PlotRole, system: WorldSystem, b: Int, d: Int, u: Int) = StoryLabel(role, system, b, d, u)
        val ripple = label(PlotRole.WORLD_DETAIL, WorldSystem.TECH_AI, 1, 1, 1)
        val wave = label(PlotRole.ESCALATION, WorldSystem.LABOR_ECONOMY, 2, 1, 2)
        val tectonic = label(PlotRole.TURNING_POINT, WorldSystem.POWER_GOVERNANCE, 3, 2, 3)
        assertEquals(listOf(Magnitude.RIPPLE, Magnitude.WAVE, Magnitude.TECTONIC), listOf(ripple, wave, tectonic).map { it.magnitude })
        val reference = mapOf("a" to ripple, "b" to wave, "c" to tectonic, "d" to wave, "e" to wave)
        val answered = mapOf(
            "a" to ripple,                                                              // all three agree
            "b" to label(PlotRole.ESCALATION, WorldSystem.TECH_AI, 1, 1, 1),            // the role agrees; a ripple for a wave: one class off
            "c" to label(PlotRole.TURNING_POINT, WorldSystem.POWER_GOVERNANCE, 1, 1, 1), // a ripple for a tectonic: two classes off
            "d" to label(PlotRole.FALLOUT, WorldSystem.LABOR_ECONOMY, 1, 3, 1),          // other levels, the same class
            "x" to wave,                                                                 // no reference: not scored
        )
        val s = StoryScore.of(reference, answered)
        assertEquals(listOf(4, 3, 3, 2, 3), listOf(s.cases, s.role, s.system, s.magnitudeExact, s.magnitudeWithinOne))
        assertEquals(0.75, s.share(s.role)!!, 1e-9)
        assertEquals(false, s.meetsTargets)
        assertEquals(true, StoryScore.of(reference, reference).meetsTargets)
        assertEquals(null, StoryScore.of(reference, emptyMap()).meetsTargets)
        // §21.2's targets.
        assertEquals(listOf(0.75, 0.85, 0.70, 0.95), listOf(StoryScore.ROLE_TARGET, StoryScore.SYSTEM_TARGET, StoryScore.MAGNITUDE_EXACT_TARGET, StoryScore.MAGNITUDE_NEAR_TARGET))
    }
}

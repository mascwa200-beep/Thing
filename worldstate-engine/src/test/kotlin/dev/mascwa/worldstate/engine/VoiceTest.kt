package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {

    // §10.3 and Chapter 21.1's expected value: breadth 3, depth 3, durability 1 is M = 7 but WAVE.
    @Test
    fun magnitudeFollowsTheRubric() {
        assertEquals(Magnitude.WAVE, Magnitude.of(3, 3, 1))
        assertEquals(Magnitude.RIPPLE, Magnitude.of(1, 1, 1))
        assertEquals(Magnitude.WAVE, Magnitude.of(2, 1, 1))
        assertEquals(Magnitude.TECTONIC, Magnitude.of(2, 3, 2))
        assertEquals(Magnitude.WAVE, Magnitude.of(1, 3, 3))
        assertEquals(Magnitude.RIPPLE, Magnitude.of(0, 0, 0))
        assertEquals(Magnitude.TECTONIC, Magnitude.of(3, 3, 3))
    }

    @Test
    fun theLabelsAreSeventeenTwosOwn() {
        assertEquals("POSSIBLE TURNING POINT", PlotRole.TURNING_POINT.label)
        assertEquals("INCITING INCIDENT", PlotRole.INCITING_INCIDENT.label)
        assertEquals("LABOR & ECONOMY", WorldSystem.LABOR_ECONOMY.label)
        assertEquals("arrives within months", Velocity.MONTHS.label)
        assertTrue(PlotRole.FALLOUT.needsEarlierStory && PlotRole.REVERSAL.needsEarlierStory && !PlotRole.ESCALATION.needsEarlierStory)
        assertEquals(19, Vocabulary.SECTORS.size)
        assertEquals(32, Vocabulary.GROUPS.size)
    }

    // A refusal gives the sentence back and says what to write instead. Told only the word, the writer kept it on
    // its retry. The sentence is the one that holds the word, not the field's first.
    @Test
    fun aRefusedWordComesBackWithItsSentenceAndWhatToWrite() {
        assertEquals(
            listOf(
                "broadcast_script uses \"will\", which the house voice does not allow (§17.1, §17.3), in “It will take effect in March.” " +
                    "Write what was announced, scheduled or planned, and by whom, or the present tense with its date.",
            ),
            Voice.words("broadcast_script", "Estonia's parliament approved the law. It will take effect in March. Unions welcomed the vote."),
        )
        assertEquals(
            "deck uses \"certain\", which the house voice does not allow (§17.1, §17.3), in “The pact covers certain goods.” " +
                "Of a kind of thing write \"some\"; of what is to come, write what was announced and by whom.",
            Voice.words("deck", "The pact covers certain goods.").single(),
        )
        assertEquals(
            "headline uses \"historic\", which the house voice does not allow (§17.1, §17.3), in “A historic vote in the Senate” State the fact and leave the judgment out.",
            Voice.words("headline", "A historic vote in the Senate").single(),
        )
    }

    @Test
    fun theHouseVoiceRefusesJudgmentAndForecastWordsOutsideQuotes() {
        assertEquals(emptyList<String>(), Voice.words("summary", "The bill passed the Senate on a 52 to 48 vote."))
        assertTrue(Voice.words("headline", "A historic vote in the Senate").single().contains("\"historic\""))
        assertEquals("quoted words are the speaker's", emptyList<String>(), Voice.words("summary", "The minister called it \"historic\" on Friday."))
        assertTrue(Voice.words("summary", "The law will take effect in March.").single().contains("\"will\""))
        assertEquals(emptyList<String>(), Voice.words("summary", "The agency says the law takes effect in March."))
        assertEquals("whole words only", emptyList<String>(), Voice.words("summary", "Both parties were willing to talk."))
        assertTrue(Voice.words("deck", "A game-changing ruling").single().contains("game-changing"))
        assertTrue(Voice.words("deck", "The court won’t hear the case").single().contains("won't"))
        assertEquals(listOf("summary has an exclamation mark (§17.1)."), Voice.words("summary", "The vote passed!"))
    }

    @Test
    fun crisisNeedsAFormalDeclaration() {
        assertTrue(Voice.words("summary", "The housing crisis deepened.").single().contains("crisis"))
        assertEquals(emptyList<String>(), Voice.words("summary", "The governor declared a state of crisis on Monday."))
    }

    @Test
    fun numbersAreReadAndNormalised() {
        val f = Voice.figures("The plant employs 3,200 workers, up 40 percent, at a cost of $1.5 billion.")
        assertEquals(listOf("3,200", "40 percent", "1.5 billion"), f.map { it.written })
        assertEquals(setOf(3200.0), f[0].values)
        assertEquals(setOf(1.5, 1.5e9), f[2].values)
    }

    // §9.8 exempts dates: years, days beside a month name, clock times and ordinals are not figures.
    @Test
    fun datesAreNotFigures() {
        assertEquals(emptyList<String>(), Voice.figures("On December 12, 2026, the law took effect at 10:30 a.m. in the 5th district.").map { it.written })
        assertEquals(emptyList<String>(), Voice.figures("The vote is set for 3 March.").map { it.written })
    }

    @Test
    fun everyFigureMustAppearInTheSources() {
        val sources = Voice.sourceValues(listOf("About 3200 staff work there. Output rose 40% to 1,500,000,000 dollars.", "Three countries signed."))
        assertEquals(emptyList<String>(), Voice.ungroundedNumbers("It employs 3,200 workers, up 40 percent, costing $1.5 billion.", sources))
        assertEquals(emptyList<String>(), Voice.ungroundedNumbers("Three countries signed the pact.", sources))
        assertEquals(listOf("45 percent"), Voice.ungroundedNumbers("Output rose 45 percent.", sources))
        // Reported as the draft wrote it, so the retry can quote it back.
        assertEquals(listOf("Seven"), Voice.ungroundedNumbers("Seven countries signed.", sources))
    }

    @Test
    fun everyNamedWordMustAppearInTheSources() {
        val extractor = EntityExtractor.bundled()
        val sources = listOf("Erdogan hosted Zelenskyy in Ankara on Friday.", "Talks in Ankara: Zelenskyy and Erdogan")
        assertEquals(emptyList<String>(), Voice.ungroundedEntities("Zelenskyy met Erdogan in Ankara.", sources, extractor))
        assertEquals(listOf("lula"), Voice.ungroundedEntities("Zelenskyy met Erdogan and Lula in Ankara.", sources, extractor))
    }
}

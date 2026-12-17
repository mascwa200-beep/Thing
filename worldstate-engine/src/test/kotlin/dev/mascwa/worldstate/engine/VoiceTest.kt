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

    // U-16, the owner's "Allow it when attributed": "will", "won't" and "going to" pass in a sentence that says
    // who said it. The first four sentences are the writer's own, refused in production on 17 December 2026.
    @Test
    fun aForecastWordIsAllowedWhereTheSentenceSaysWhoSaidIt() {
        val attributed = listOf(
            "Prime Minister Modi said the deal will double trade within five years and create millions of jobs.",
            "Vietnamese airline Sun PhuQuoc Airways will purchase more than 20 Boeing 777 planes valued at \$13.2 billion, the White House said.",
            "Britain's top military officer, Air Chief Marshal Richard Knighton, warned that Putin will likely intensify hybrid attacks.",
            "The company announced it will cut 500 jobs, according to the filing.",
            "The court said it won’t hear the case.",
            "Officials say the plant is going to reopen in March.",
            "Minister says law will take effect in March",
        )
        for (s in attributed) assertEquals(s, emptyList<String>(), Voice.words("summary", s))
        // The same words where nobody is said to have said them: the future stated as fact, refused as before.
        val stated = listOf(
            "Vietnam will drop tariffs on nearly all American goods and buy Boeing jets and farm products." to "will",
            "The deal expects that nearly half of Indian goods will enter duty-free under existing exemptions." to "will",
            "The court won’t hear the case." to "won't",
            "The plant is going to reopen in March." to "going to",
            "Several states will ban the practice next year." to "will",
            "Jobless claims will rise this winter." to "will",
        )
        for ((s, word) in stated) assertTrue(s, Voice.words("summary", s).single().startsWith("summary uses \"$word\""))
        // One attributed sentence does not cover the next one: the fault is the sentence that names no speaker.
        assertEquals(
            listOf(
                "summary uses \"will\", which the house voice does not allow (§17.1, §17.3), in “It will take effect in March.” " +
                    "Say in the same sentence who said it, or write what is scheduled or planned in the present tense with its date.",
            ),
            Voice.words("summary", "The minister said the pact is signed. It will take effect in March."),
        )
        // Only those three words. Every other forecast word, and every judgment word, is refused outside quotes
        // whoever is said to have said it.
        assertTrue(Voice.words("summary", "The minister said the bill is guaranteed to pass.").single().contains("\"guaranteed\""))
        assertTrue(Voice.words("summary", "Analysts said a recession is inevitable.").single().contains("\"inevitable\""))
        assertTrue(Voice.words("deck", "Prime Minister Modi calls the deal a historic blueprint for shared prosperity.").single().contains("\"historic\""))
        assertEquals(emptyList<String>(), Voice.words("deck", "Prime Minister Modi called the deal \"a historic blueprint\"."))
        assertEquals(setOf("will", "won't", "going to"), Voice.ATTRIBUTABLE)
    }

    // A refusal gives the sentence back and says what to write instead. Told only the word, the writer kept it on
    // its retry. The sentence is the one that holds the word, not the field's first.
    @Test
    fun aRefusedWordComesBackWithItsSentenceAndWhatToWrite() {
        assertEquals(
            listOf(
                "broadcast_script uses \"will\", which the house voice does not allow (§17.1, §17.3), in “It will take effect in March.” " +
                    "Say in the same sentence who said it, or write what is scheduled or planned in the present tense with its date.",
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

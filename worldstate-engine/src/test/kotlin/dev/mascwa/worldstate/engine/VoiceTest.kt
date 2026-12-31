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
        // A month abbreviated with its full stop is still a month. Until 2026-12-18 "Dec. 23" hid the month, and the
        // day was checked as a number.
        assertEquals(emptyList<String>(), Voice.figures("It takes effect on Dec. 23 and ends on Sept. 5, or on Jan. 2.").map { it.written })
        // Only an abbreviation takes the stop: after a month's full name it ends the sentence, and the number is a number.
        assertEquals(listOf("23"), Voice.figures("The vote was in May. 23 lawmakers objected.").map { it.written })
        assertEquals(listOf("23"), Voice.figures("The vote was in June. 23 lawmakers objected.").map { it.written })
    }

    // The same exemptions hold where the letters are written against the number.
    @Test
    fun datesWrittenAgainstTheirLettersAreNotFigures() {
        assertEquals(emptyList<String>(), Voice.figures("On the 1st, the 22nd and the 3rd, at 10am and 5pm, as in the 1990s.").map { it.written })
    }

    // Outlets write a unit or a scale against the number: "838MW", "240m people". Until 2026-12-17 such a number was
    // not read at all, on either side, so a draft that wrote "838 megawatts" from sources that wrote "838MW" was
    // refused. The six shapes are those of the reports of Nigeria's grid collapse on 17 Dec, whose draft production
    // refused for all six; the sentences are this test's own.
    @Test
    fun aNumberWithItsUnitAttachedIsANumber() {
        val sources = Voice.sourceValues(listOf(
            "The fault cut more than 838MW from the grid, which serves over 240m people.",
            "Output fell from about 4,000MW to about 39MW. Capacity is 13,625MW, and the year's average was 4,223MW.",
        ))
        val draft = "The grid lost 838 megawatts and output fell from 4,000 megawatts to 39 megawatts. " +
            "Capacity is 13,625 megawatts and the average was 4,223 megawatts, for 240 million people."
        assertEquals(emptyList<String>(), Voice.ungroundedNumbers(draft, sources))
        // The draft's own attached numbers are read too: "950MW" used to go unchecked.
        assertEquals(listOf("950"), Voice.ungroundedNumbers("The grid lost 950MW.", sources))
        assertEquals(emptyList<String>(), Voice.ungroundedNumbers("The grid lost 838MW.", sources))
    }

    @Test
    fun aScaleWrittenAgainstTheNumberIsRead() {
        val abbreviated = Voice.sourceValues(listOf("A $350K fine, a £2bn fund, $1.5m in aid and 3mn barrels a day."))
        val writtenOutDraft = "A fine of 350,000 dollars, a fund of 2,000,000,000 pounds, 1,500,000 dollars in aid and 3,000,000 barrels a day."
        assertEquals(emptyList<String>(), Voice.ungroundedNumbers(writtenOutDraft, abbreviated))
        // And the other way round: the sources write it out and the draft abbreviates.
        val writtenOut = Voice.sourceValues(listOf("A fine of 350,000 dollars and a fund of 2,000,000,000 pounds."))
        assertEquals(emptyList<String>(), Voice.ungroundedNumbers("A $350K fine and a £2bn fund.", writtenOut))
        assertEquals(listOf("351K"), Voice.ungroundedNumbers("A $351K fine.", writtenOut))
        // Letters that are not a scale are a unit, and change nothing: 5km is five, not five thousand.
        assertEquals(setOf(5.0), Voice.figures("A 5km march.").single().values)
        assertEquals(listOf("5,000"), Voice.ungroundedNumbers("About 5,000 marched.", Voice.sourceValues(listOf("A 5km march."))))
        // A scaled number is never a year: "$2000m" is two thousand million.
        assertEquals(setOf(2000.0, 2e9), Voice.figures("A $2000m fund.").single().values)
    }

    @Test
    fun aNameWithADigitInItIsStillNotANumber() {
        assertEquals(emptyList<String>(), Voice.figures("The G20 met, an A320 landed, H5N1 spread and COP31 opened.").map { it.written })
        // A word that only begins like a scale or a percentage is not one.
        val f = Voice.figures("Rates rose 5 percentage points; 12 millionaires left.")
        assertEquals(listOf("5", "12"), f.map { it.written })
        assertEquals(listOf(setOf(5.0), setOf(12.0)), f.map { it.values })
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

    // A number in words is the number it is. Until 2026-12-18 each word was read alone, so "four hundred seventy" was
    // 4, 100 and 70: a draft that wrote a source's 470 in words, as a script for the ear does, was refused for
    // numbers the sources did not hold ("These numbers are not in SOURCES: Four, hundred, seventy, ninety, eight,
    // hundred", production, 18 Dec), and a source's "ninety-eight" grounded a draft's 90 and its 8.
    @Test
    fun aNumberInWordsIsReadWhole() {
        fun read(text: String) = Voice.figures(text).map { it.written to it.values }
        assertEquals(listOf("ninety-eight" to setOf(98.0)), read("It removes duties on ninety-eight percent of tariff lines."))
        assertEquals(listOf("Four hundred seventy" to setOf(470.0)), read("Four hundred seventy megawatts were lost."))
        assertEquals(listOf("four hundred and seventy" to setOf(470.0)), read("A loss of four hundred and seventy megawatts."))
        assertEquals(
            listOf("thirteen thousand six hundred twenty-five" to setOf(13625.0)),
            read("Capacity is thirteen thousand six hundred twenty-five megawatts."),
        )
        assertEquals(listOf("five million two hundred thousand" to setOf(5.2e6)), read("About five million two hundred thousand people."))
        assertEquals(listOf("Twenty-three hundred" to setOf(2300.0)), read("Twenty-three hundred people came."))
        // As before: one scale after the number is read with it and without it, and a word alone is itself.
        assertEquals(listOf("two million" to setOf(2e6, 2.0)), read("About two million people."))
        assertEquals(listOf("hundred million" to setOf(1e8, 100.0)), read("A hundred million people."))
        assertEquals(listOf("hundred" to setOf(100.0)), read("A hundred people came."))
        assertEquals(listOf("Seven" to setOf(7.0)), read("Seven countries signed."))
        // As before: counting starts at two. "one" is read only inside a longer number.
        assertEquals(emptyList<Pair<String, Set<Double>>>(), read("No one came; one million stayed away, and millions more."))
        assertEquals(listOf("one hundred" to setOf(100.0), "twenty-one" to setOf(21.0)), read("Of one hundred people, twenty-one stayed."))
        // Words that only stand side by side are separate numbers.
        assertEquals(listOf(setOf(7.0), setOf(8.0)), Voice.figures("Seven, eight or more.").map { it.values })
        assertEquals(listOf(setOf(2.0), setOf(3.0)), Voice.figures("Two and three make it.").map { it.values })
        assertEquals(listOf(setOf(200.0), setOf(300.0)), Voice.figures("Between two hundred and three hundred came.").map { it.values })
        assertEquals(listOf(setOf(50.0), setOf(50.0)), Voice.figures("A fifty-fifty split.").map { it.values })
        assertEquals(listOf(setOf(2e6, 2.0), setOf(3e6, 3.0)), Voice.figures("From two million three million grew.").map { it.values })
        assertEquals(listOf(setOf(2.0), setOf(24.0)), Voice.figures("Two-thirds of the twenty-four-hour shift.").map { it.values })
        // Against the sources, both ways round.
        val digits = Voice.sourceValues(listOf("The deal removes duties on 98 percent of tariff lines.", "The fault cut 470MW."))
        val draft = "Duties go on ninety-eight percent of lines, and four hundred seventy megawatts were lost."
        assertEquals(emptyList<String>(), Voice.ungroundedNumbers(draft, digits))
        assertEquals(listOf("ninety-seven"), Voice.ungroundedNumbers("Duties go on ninety-seven percent of lines.", digits))
        val words = Voice.sourceValues(listOf("Ninety-eight nations signed, and four hundred and seventy people came."))
        assertEquals(emptyList<String>(), Voice.ungroundedNumbers("In all 98 nations signed and 470 people came.", words))
        // A source's number in words no longer grounds its parts.
        assertEquals(listOf("90", "8", "4", "100", "70"), Voice.ungroundedNumbers("Of 90 nations, 8 signed; 4 of 100 came, and 70 left.", words))
    }

    @Test
    fun everyNamedWordMustAppearInTheSources() {
        val extractor = EntityExtractor.bundled()
        val sources = listOf("Erdogan hosted Zelenskyy in Ankara on Friday.", "Talks in Ankara: Zelenskyy and Erdogan")
        assertEquals(emptyList<String>(), Voice.ungroundedEntities("Zelenskyy met Erdogan in Ankara.", sources, extractor))
        assertEquals(listOf("lula"), Voice.ungroundedEntities("Zelenskyy met Erdogan and Lula in Ankara.", sources, extractor))
    }

    // A name is read however it is joined or dotted. Until 2026-12-18 a name joined to another word by a hyphen was one
    // name of its own, so a draft was refused for "indonesia-eu" from sources that named Indonesia and the EU, and
    // for "reagan-era" (production, 17 and 18 Dec). Written with a space the same words passed.
    @Test
    fun aNameJoinedByAHyphenIsReadAsItsParts() {
        val extractor = EntityExtractor.bundled()
        val sources = listOf(
            "Indonesia and the EU concluded the agreement.",
            "Tax rules set under Reagan were kept. The U.S. and the U.N. welcomed it. Rolls-Royce built the engine.",
        )
        fun ungrounded(summary: String) = Voice.ungroundedEntities(summary, sources, extractor)
        assertEquals(emptyList<String>(), ungrounded("The Indonesia-EU agreement keeps Reagan-era tax rules."))
        assertEquals(emptyList<String>(), ungrounded("The EU-Indonesia agreement was concluded."))
        // Every name in the compound still has to be in the sources.
        assertEquals(listOf("vietnam-eu"), ungrounded("The Vietnam-EU agreement was concluded."))
        assertEquals(listOf("thatcher-era"), ungrounded("Thatcher-era tax rules were kept."))
        assertEquals(listOf("rolls-bentley"), ungrounded("A Rolls-Bentley engine."))
        // A compound the sources write is found whole, as before, and one with no name in it is not a name.
        assertEquals(emptyList<String>(), ungrounded("A Rolls-Royce engine, and well-known rules. Well-known rules were kept."))
        // Initials are the same name with their full stops or without them.
        assertEquals(emptyList<String>(), ungrounded("The US and the UN welcomed the US-led agreement."))
        assertEquals(listOf("uk"), ungrounded("The UK welcomed it."))
        // A name is the same with its accents or without them, whichever side drops them.
        val plain = listOf("El Nino conditions returned, the agency in Avila said.")
        assertEquals(emptyList<String>(), Voice.ungroundedEntities("El Niño returned, the agency in Ávila said.", plain, extractor))
        assertEquals(emptyList<String>(), Voice.ungroundedEntities("El Nino returned, the agency in Avila said.", listOf("El Niño returned, the agency in Ávila said."), extractor))
        assertEquals(listOf("peña"), Voice.ungroundedEntities("Peña said El Niño returned.", plain, extractor))
        // Still refused: an abbreviation the sources only spell out. Whether that should pass is the owner's to say.
        assertEquals(listOf("eu"), Voice.ungroundedEntities("The EU welcomed it.", listOf("The European Union welcomed it."), extractor))
    }
}

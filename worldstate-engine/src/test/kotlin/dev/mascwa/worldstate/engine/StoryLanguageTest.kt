package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * EC-29 (O-04, U-28; A11 of the audit of Phases 0 to 2, DEV-36): "A story is reported first in a language other than
 * English. Processed from GDELT's translation metadata and source text; summary written in English, crediting the
 * original outlet."
 *
 * Under the fifth story prompt the writer is given reports in other languages, and the checks are as strict as they
 * are for an English report: they read the outlet's own words. What differs is how those words are read.
 * - A number is read in its own digits and marks ("1.400" in German is 1,400).
 * - A place may go by its English name where GDELT read the place in the article.
 * - Nothing else stands in for the outlet's words: not the headline as a model put it into English, and not what
 *   GDELT calls a person or an organization, which comes out of a machine's translation.
 * - No quote is taken from such a report.
 *
 * The owner then chose to wait for English (U-30): a story is written when a report in English joins, and no
 * profile writes with the fifth prompt. These tests hold what that prompt does, which is where a later decision
 * would start from. What every profile does today is in `TranslateTest`.
 */
class StoryLanguageTest : StoryFixtures() {
    /** Staging's profile writing with the fifth story prompt, the only one under which the writer is given a report in another language. */
    private val fifth = writingWith("v5")

    /** The fixtures' report as a German outlet would write it: the same facts, German words, German numbers. */
    private val german = "Das estnische Parlament hat am Donnerstag mit 68 zu 21 Stimmen ein Gesetz zur Lohntransparenz beschlossen. " +
        "Das Gesetz verpflichtet Unternehmen mit mehr als 250 Beschäftigten, den Unterschied zwischen den Gehältern von Männern und Frauen zu veröffentlichen. " +
        "Nach Angaben des Arbeitsministeriums sind rund 1.400 Unternehmen betroffen, die ersten Berichte sind im März 2027 fällig. " +
        "Arbeitgeberverbände kritisierten zusätzliche Kosten, Gewerkschaften begrüßten die Abstimmung. " +
        "Das Ministerium schätzt, dass die Lohnlücke zwischen den Geschlechtern in Estland im vergangenen Jahr bei 17 Prozent lag, eine der größten in der Europäischen Union. " +
        "Unternehmen, die nicht berichten, drohen laut Gesetzestext Geldbußen von bis zu 20.000 Euro. " +
        "Die Maßnahme folgt einer Richtlinie, die die Europäische Union 2023 verabschiedet hat und die die Mitgliedstaaten bis Juni 2026 umsetzen müssen. " +
        "Mehrere andere Länder bereiten nach Angaben des Ministeriums ähnliche Gesetze vor."
    private val ownHeadline = "Estland beschließt Gesetz zur Lohntransparenz"

    /** The article's page with [body], robots.txt (absent), and the model, which answers with [drafts] in turn. */
    private fun pageAndModel(body: String, vararg drafts: String) = FakeTransport { call ->
        when {
            call.url.endsWith("/robots.txt") -> HttpAnswer(404)
            call.url == ModelClient.CHAT_URL -> completion(drafts[(drafts.size - 1).coerceAtMost(modelCalls++)])
            call.url.contains("wire.example") -> page(body)
            else -> HttpAnswer(404)
        }
    }

    /** A passed cluster of one report from a Tier 1 outlet, in German, with what GDELT read in the article. */
    private fun Store.germanReport(vararg gdelt: String) {
        passed("c1", "TIER_1")
        execute(
            "INSERT INTO article_translation (source_article_id, language, original_title, english_names, model, prompt, translated_at) " +
                "SELECT id, 'deu', ?, ?, 'm:free', 'prompt.translate.v1', ? FROM source_article",
            ownHeadline, gdelt.joinToString(",", "[", "]") { "\"$it\"" }, ago(100),
        )
    }

    private fun notes(store: Store) = store.query("SELECT valid, note FROM model_call ORDER BY id") { it.getInt(1) to it.getString(2).orEmpty() }

    // EC-29: the story of an event that only a German outlet reports is written, in English, from the outlet's page.
    @Test
    fun aReportInAnotherLanguageIsReadInItsOwnWordsAndTheStoryIsWrittenInEnglish() {
        migratedStore().use { store ->
            store.germanReport("Kaja Callas", "Estonia", "European Union", "Tallinn, Harjumaa, Estonia")
            assertTrue(Translate.onlyTranslations(store, "c1"))
            val net = pageAndModel(german, draft())
            val r = run(store, net, fifth)
            assertEquals(r.error, JobStatus.OK, r.status)
            assertEquals("${r.counts} ${notes(store)}", listOf(1L, 1L, 1L, null), listOf(r.counts["written"], r.counts["translated_reports"], r.counts["requests"], r.counts["translated_holds"]))
            assertEquals(listOf(1 to ""), notes(store))
            assertEquals(listOf("prompt.story.v5"), store.query("SELECT prompt FROM model_call") { it.getString(1) })
            // Its page was fetched, and the story names it as its source: the original outlet is credited.
            val fetched = net.calls.map { it.url }.filter { !it.endsWith("/robots.txt") && it != ModelClient.CHAT_URL }
            assertEquals(listOf(store.string("SELECT url FROM source_article WHERE id = 'c1-a0'")), fetched)
            assertEquals(listOf("c1-a0"), store.query("SELECT source_article_id FROM story_source") { it.getString(1) })
            // The writer was told what it reads: the language, the outlet's own headline, and which one is a translation.
            val asked = Json.parseToJsonElement(String(net.calls.single { it.url == ModelClient.CHAT_URL }.body!!)).jsonObject["messages"]!!.jsonArray
                .joinToString("\n") { it.jsonObject["content"]!!.jsonPrimitive.content }
            assertTrue(asked.contains(StoryJob.LANGUAGES))
            assertTrue(asked.contains("\"language\":\"German\",\"original_title\":\"$ownHeadline\",\"title\":\"Estonia approves pay transparency law\""))
            assertTrue("the page's own words are what it reads", asked.contains("1.400 Unternehmen"))
        }
    }

    // The headline as the fast model put it into English is shown to the writer and grounds nothing. Here the tally
    // and the country's English name stand nowhere else: the page gives no tally and GDELT read no place.
    @Test
    fun theTranslatedHeadlineGroundsNeitherANumberNorAName() {
        migratedStore().use { store ->
            store.germanReport("Kaja Callas")
            store.execute("UPDATE source_article SET title = 'Estonia approves pay transparency law by 68 votes to 21'")
            val net = pageAndModel(german.replace("mit 68 zu 21 Stimmen", "mit großer Mehrheit").also { assertTrue(it != german) }, draft())
            val r = run(store, net, fifth)
            assertEquals("${r.counts}", listOf(0L, 1L, 2L), listOf(r.counts["written"], r.counts["held"], r.counts["requests"]))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
            val refused = notes(store)
            assertEquals(listOf(0, 0), refused.map { it.first })
            for ((_, note) in refused) {
                assertTrue(note, Regex("These numbers are not in SOURCES: [^.]*68[^.]*21").containsMatchIn(note))
                assertTrue(note, Regex("The summary names what SOURCES do not: [a-z, ]*estonia").containsMatchIn(note))
            }
        }
    }

    // What GDELT calls a person comes out of a machine's translation ("Antonio Coast" for António Costa, 2026-12-24),
    // so it grounds no name. A name is grounded where the outlet's own words write it as the story does.
    @Test
    fun whatGdeltCallsAPersonGroundsNoName() {
        val named = draft().replace("Lawmakers in Estonia approved", "Prime Minister Kaja Callas and lawmakers in Estonia approved")
        assertTrue(named != draft())
        migratedStore().use { store ->
            store.germanReport("Kaja Callas", "Estonia", "European Union")
            val r = run(store, pageAndModel(german, named), fifth)
            assertEquals("${r.counts}", listOf(0L, 1L), listOf(r.counts["written"], r.counts["held"]))
            for ((valid, note) in notes(store)) assertTrue("$valid $note", valid == 0 && "The summary names what SOURCES do not: kaja, callas" in note)
        }
        migratedStore().use { store ->
            modelCalls = 0
            store.germanReport("Estonia", "European Union")
            val r = run(store, pageAndModel("$german Ministerpräsidentin Kaja Callas begrüßte die Abstimmung.", named), fifth)
            assertEquals("${r.counts} ${notes(store)}", 1L, r.counts["written"])
        }
    }

    // A place goes by its English name where GDELT read the place in the article, in every form of the name:
    // "Estonian" where GDELT gives "Estonia". That is for a report in another language alone: an English report
    // that writes "Estonia" still does not ground "Estonian".
    @Test
    fun aPlaceGdeltReadIsGroundedInEveryFormOfItsNameForAReportInAnotherLanguageAlone() {
        val estonian = draft().replace("Lawmakers in Estonia approved", "Estonian lawmakers have now approved")
        assertTrue(estonian != draft())
        migratedStore().use { store ->
            store.germanReport("Estonia", "European Union")
            val r = run(store, pageAndModel(german, estonian), fifth)
            assertEquals("${r.counts} ${notes(store)}", 1L, r.counts["written"])
        }
        migratedStore().use { store ->
            modelCalls = 0
            store.passed("c1", "TIER_1")
            val r = run(store, network(estonian), fifth)
            assertEquals("${r.counts}", listOf(0L, 1L), listOf(r.counts["written"], r.counts["held"]))
            for ((valid, note) in notes(store)) assertTrue("$valid $note", valid == 0 && "The summary names what SOURCES do not: estonian" in note)
        }
    }

    // Words in another language are no quote for an English reader, and a translation of them is not what was said.
    // The fault costs the quote and not the story (DEV-19): on the retry it is dropped.
    @Test
    fun noQuoteIsTakenFromAReportInAnotherLanguage() {
        val words = "Die Maßnahme folgt einer Richtlinie"
        assertTrue(words in german)
        val quoted = draft(quote = buildJsonObject { put("text", words); put("speaker", "the labour ministry"); put("source_index", 1) })
        migratedStore().use { store ->
            store.germanReport("Estonia", "European Union")
            val r = run(store, pageAndModel(german, quoted), fifth)
            assertEquals("${r.counts} ${notes(store)}", listOf(1L, 2L), listOf(r.counts["written"], r.counts["requests"]))
            assertEquals(listOf(0 to "quote is taken from a SOURCE in another language.", 1 to ""), notes(store))
        }
    }

    // A number is read in its own digits and marks, and only a number changes.
    @Test
    fun aNumberIsReadAsItsLanguageWritesIt() {
        fun read(text: String, language: String) = Voice.figuresInEnglish(text, language)
        assertEquals("um 3.8 Prozent, 1500 Soldaten, 15000 Menschen und 1500 Franken", read("um 3,8 Prozent, 1.500 Soldaten, 15 000 Menschen und 1'500 Franken", "deu"))
        assertEquals("1234567.89 euros", read("1.234.567,89 euros", "spa"))
        // No group: a first part of four digits, a date, and a decimal point that is already one.
        val asItIs = "im Jahr 2026 300 Menschen, am 24.12.2026, Version 1.5"
        assertEquals(asItIs, read(asItIs, "deu"))
        // A digit of any script is the digit it is, in every language. Where the language writes numbers as English
        // does, nothing else changes.
        assertEquals("7 مليارات دولار", read("٧ مليارات دولار", "ara"))
        assertEquals("3.5 درصد", read("۳٫۵ درصد", "fas"))
        assertEquals("超过7.5亿, 1,500人", read("超过７.５亿, 1,500人", "zho"))
        // What that is for. As English reads it, the German sentence gives neither number; read as German it gives both.
        val source = "Die Inflation lag bei 3,8 Prozent, 1.500 Soldaten wurden verlegt."
        val story = "Inflation stood at 3.8 percent and 1,500 soldiers were moved."
        assertEquals(listOf("3.8 percent", "1,500"), Voice.ungroundedNumbers(story, Voice.sourceValues(listOf(source))))
        assertEquals(emptyList<String>(), Voice.ungroundedNumbers(story, Voice.sourceValues(listOf(read(source, "deu")))))
        // It lets nothing through that the source does not say: a number the source does not give is still not there.
        assertEquals(listOf("4.8 percent"), Voice.ungroundedNumbers("Inflation stood at 4.8 percent.", Voice.sourceValues(listOf(read(source, "deu")))))
    }

    // A language written without spaces would count as a few very long words, and its page as no article.
    @Test
    fun aPageWrittenWithoutSpacesIsAnArticleAndIsCutByItsCharacters() {
        val sentence = "欧洲银行遭受的网络攻击在一年内增加了一倍，监管机构呼吁民众备足现金以防支付系统中断。"
        assertEquals(20, wordCount(sentence))
        fun fetch(body: String) = Fetcher(FakeTransport { call -> if (call.url.endsWith("/robots.txt")) HttpAnswer(404) else page(body) }, "world-state-engine/1", 6000)
            .fetch("a", "https://zh.example/a", "zh.example", "TIER_1", null, "t")
        val long = fetch(sentence.repeat(8))
        assertEquals(listOf(FetchOutcome.TEXT, 160), listOf(long.outcome, long.words))
        assertEquals(FetchOutcome.NO_TEXT, fetch(sentence.repeat(3)).outcome)
        assertEquals(200, Fetcher.capWords(sentence.repeat(40), 100).length)
        // A text with spaces counts, and is cut, as it always was.
        val english = "Lawmakers in Estonia approved a pay transparency law"
        assertEquals(8, wordCount(english))
        assertEquals("Lawmakers in Estonia", Fetcher.capWords(english, 3))
    }

    // Which of GDELT's names are places, and the other names each brings.
    @Test
    fun thePlacesAmongWhatGdeltReadAreTheOnesWithARegionOrThatThePlacesFileKnows() {
        val places = Translate.places(listOf("Antonio Coast", "Milan, Lombardia, Italy", "Germany", "Patrician Oil", "Russian", "European Union", "Jane Shaheen"))
        assertEquals(listOf("Milan, Lombardia, Italy", "Germany", "Russian", "European Union"), places.take(4))
        assertEquals(setOf("Italy", "Italian", "Germany", "German", "Russia", "Russian", "EU", "European Union"), places.drop(4).toSet() + setOf("Germany", "Russian", "European Union"))
        assertEquals(emptyList<String>(), Translate.places(listOf("Antonio Coast", "Patrician Oil", "Jane Shaheen")))
        assertEquals(listOf("a", "b"), Translate.names("""["a","b"]"""))
        assertEquals(emptyList<String>(), listOf(null, "", "not json", "{}", "[1]").flatMap { Translate.names(it) })
    }

    // What the writer is shown of each source: an English report as it always was, and a report in another language
    // with its language and the outlet's own headline.
    @Test
    fun theWritersInputSaysWhichSourceIsInAnotherLanguage() {
        val sources = listOf(
            StorySource(1, "a", "wire.example", "TIER_1", null, "Estonia approves pay transparency law", "English text"),
            StorySource(2, "b", "zeitung.example", "TIER_2", null, "Estonia approves pay transparency law", "Deutscher Text", "deu", ownHeadline, listOf("Estonia")),
        )
        val shown = Json.parseToJsonElement(StoryJob.input(sources, emptyList(), emptyList(), 2000)).jsonObject["SOURCES"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("index", "outlet", "tier", "date", "title", "text"), shown[0].keys.toList())
        assertEquals(listOf("index", "outlet", "tier", "date", "language", "original_title", "title", "text"), shown[1].keys.toList())
        assertEquals(listOf("German", ownHeadline), listOf(shown[1]["language"]!!.jsonPrimitive.content, shown[1]["original_title"]!!.jsonPrimitive.content))
        // And what the checks read of each: the outlet's own words, of which a translated headline is none.
        assertEquals(listOf(listOf("Estonia approves pay transparency law", "English text"), listOf(ownHeadline, "Deutscher Text")), sources.map { it.own })
    }
}

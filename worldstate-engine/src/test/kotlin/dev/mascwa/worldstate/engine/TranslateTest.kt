package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Sources in other languages (U-28: "Build it now"; EC-29, O-04; A11 of the audit of Phases 0 to 2).
 *
 * GDELT's translated feed holds three times what the English file holds, with every headline in its own language.
 * All of it cannot be read at US$0, so it is narrowed before a model is asked: the outlet has a tier in the
 * owner's list, and the keyword groups match what GDELT read in the article. Then the headline is put into
 * English, has to match a keyword group itself, and is stored with what it was made from kept beside it.
 */
class TranslateTest : StoryFixtures() {

    private val slot = "20261213114500"
    private val before = "20261213113000"
    private val ceasefire = "Waffenstillstand in Gaza vereinbart"
    private val wage = "У Києві обговорили мінімальну зарплату"
    private val markets = "Різдвяні ярмарки Берліна відкрито"

    private fun line(url: String, title: String, language: String?, themes: String, persons: String = "", locations: String = "") =
        gkgLine(url, title, slot = slot, language = language, themes = themes, persons = persons, locations = locations)

    /** Five rows: three that an outlet with a tier published and GDELT's reading flags, one it does not flag, one of an outlet without a tier. */
    private val file = gkgZip(
        line("https://www.spiegel.de/a", ceasefire, "deu", "CEASEFIRE,45;TAX_FNCACT_PRESIDENT,88", persons = "Olaf Scholz,12", locations = "1#Germany#GM#GM#51#9#GM,30;4#Gaza, Israel (General), Israel#IS#IS00#31.5#34.4#-797156,60"),
        line("https://www.spiegel.de/b", "Rezept für Weihnachtsplätzchen", "deu", "FOOD_STAPLE,10"),
        line("https://lokalblatt.example/c", ceasefire, "deu", "CEASEFIRE,45"),
        line("https://www.dw.com/uk/d", wage, "ukr", "ECON_MINIMUM_WAGE,20"),
        line("https://www.dw.com/uk/e", markets, "ukr", "SANCTIONS,5"),
    )

    private val english = """{"translations":[{"id":1,"english":"Ceasefire agreed in Gaza"},{"id":2,"english":"Kyiv discusses the minimum wage"},{"id":3,"english":"Berlin's Christmas markets open"}]}"""

    /**
     * GDELT's translated feed with [zip] as its newest file, and a model that answers [answers] in turn, or not at
     * all. With [earlier], the quarter hour before the newest has a file too.
     */
    private fun feed(zip: ByteArray, vararg answers: String, silent: Boolean = false, earlier: ByteArray? = null) = FakeTransport { call ->
        val name = call.url.removePrefix(GdeltFeed.BASE)
        when {
            name == GdeltFeed.LAST_UPDATE_TRANSLATED ->
                json(200, "${zip.size} ${md5(zip)} http://data.gdeltproject.org/gdeltv2/$slot.translation.gkg.csv.zip\n")
            name == slot + GdeltFeed.TRANSLATED_SUFFIX -> HttpAnswer(200, body = zip)
            earlier != null && name == before + GdeltFeed.TRANSLATED_SUFFIX -> HttpAnswer(200, body = earlier)
            call.url == ModelClient.CHAT_URL ->
                if (silent) json(503, "{\"error\":{\"message\":\"no instances\"}}") else completion(answers[(answers.size - 1).coerceAtMost(modelCalls++)])
            else -> json(404, "Not Found")
        }
    }

    // Not named `job`: the fixtures have one of that name, which makes the story job.
    private fun translatedIngest(net: Transport, key: String? = this.key) = TranslatedIngest(net, key, {}, "test")

    /** What the job wrote to the run's log in the last [ingest]. */
    private val logged = ArrayList<String>()

    private fun ingest(store: Store, net: Transport, config: EffectiveConfig = this.config): JobRecord {
        logged.clear()
        return JobRunner(store, config, clock, null, log = { logged += it }).run(TranslatedIngest.NAME, TranslatedIngest.TIMEOUT, translatedIngest(net))
    }

    private fun cursor(store: Store) = Cursors(store, clock).get("gdelt", TranslatedIngest.CURSOR)

    private fun stored(store: Store) = store.query("SELECT outlet_domain, language, title FROM source_article ORDER BY outlet_domain") { Triple(it.getString(1), it.getString(2), it.getString(3)) }

    private fun askedAbout(net: FakeTransport) = net.calls.filter { it.url == ModelClient.CHAT_URL }.map { String(it.body ?: ByteArray(0)) }

    // The narrowing, in its order. Only the three headlines of outlets with a tier that GDELT's reading flags reach
    // the model. Of their English, two match a keyword group and are stored; the third is passed.
    @Test
    fun onlyTheHeadlinesOfOutletsWithATierThatGdeltsReadingFlagsArePutIntoEnglish() {
        migratedStore().use { store ->
            val net = feed(file, english)
            val r = ingest(store, net)
            assertEquals(r.error, JobStatus.OK, r.status)
            assertEquals(
                "${r.counts}", listOf(1L, 5L, 4L, 3L, 3L, 2L, 2L, 1L),
                listOf("files", "rows", "listed", "flagged", "translated", "matched", "stored", "requests").map { r.counts[it] },
            )
            val body = askedAbout(net).single()
            for (title in listOf(ceasefire, wage, markets)) assertTrue(title, body.contains(title))
            assertTrue("the unflagged headline is not asked about", !body.contains("Weihnachtspl"))
            assertEquals("each headline once: the outlet without a tier is not asked about", 2, body.split("Waffenstillstand").size)
            assertEquals(
                listOf(Triple("dw.com", "ukr", "Kyiv discusses the minimum wage"), Triple("spiegel.de", "deu", "Ceasefire agreed in Gaza")),
                stored(store),
            )
            // What the English was made from is kept beside it.
            val kept = store.query(
                "SELECT t.language, t.original_title, t.english_names, t.model, t.prompt FROM article_translation t " +
                    "JOIN source_article a ON a.id = t.source_article_id ORDER BY a.outlet_domain",
            ) { r2 -> (1..5).map { r2.getString(it) } }
            assertEquals(listOf("ukr", wage, "[]"), kept[0].take(3))
            assertEquals(listOf("deu", ceasefire, """["Olaf Scholz","Germany","Gaza, Israel (General), Israel"]"""), kept[1].take(3))
            assertTrue(kept.toString(), kept.all { it[3].endsWith(":free") && it[4] == "prompt.translate.v1" })
            assertEquals(Instant.parse("2026-12-13T11:45:00Z"), cursor(store))
            assertEquals(listOf("gdelt", "gdelt"), store.query("SELECT source_api FROM source_article") { it.getString(1) })
            // Every translation is in the run's log beside the headline it was made from, kept or not: the one that
            // is not kept is stored nowhere else.
            assertEquals(
                listOf(
                    "translated deu spiegel.de: $ceasefire => Ceasefire agreed in Gaza [kept]",
                    "translated ukr dw.com: $wage => Kyiv discusses the minimum wage [kept]",
                    "translated ukr dw.com: $markets => Berlin's Christmas markets open",
                ),
                logged.filter { it.startsWith("translated ") && " => " in it },
            )
        }
    }

    // A quarter hour that is done is not read again. And when a file is read again after a run was cut short, what
    // is already stored is not asked about twice: only the headline that was not kept.
    @Test
    fun whatIsStoredIsNotAskedAboutTwice() {
        migratedStore().use { store ->
            val net = feed(file, english, """{"translations":[{"id":1,"english":"Berlin's Christmas markets open"}]}""")
            ingest(store, net)
            val again = ingest(store, net)
            assertEquals("${again.counts}", listOf(null, null, 0L), listOf(again.counts["files"], again.counts["stored"], again.counts["requests"]))
            assertEquals(1, askedAbout(net).size)
            store.execute("DELETE FROM ingest_cursor")
            val reread = ingest(store, net)
            assertEquals("${reread.counts}", listOf(1L, 1L, 0L), listOf(reread.counts["files"], reread.counts["flagged"], reread.counts["stored"] ?: 0L))
            val second = askedAbout(net)[1]
            assertTrue(second.takeLast(400), second.contains(markets) && !second.contains(ceasefire) && !second.contains(wage))
            assertEquals(2L, store.long("SELECT COUNT(*) FROM source_article"))
        }
    }

    // When no model answers, the quarter hour waits: nothing of it is stored, and the cursor stays before it, so the
    // next run reads it again. A quarter hour is stored whole or not at all.
    @Test
    fun whenNoModelAnswersTheQuarterHourWaitsForTheNextRun() {
        migratedStore().use { store ->
            val silent = ingest(store, feed(file, silent = true))
            assertEquals(silent.error, JobStatus.OK, silent.status)
            assertEquals("${silent.counts}", listOf(1L, null, null), listOf(silent.counts["pending"], silent.counts["files"], silent.counts["stored"]))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM source_article"))
            assertEquals("nothing is stored, so the cursor has not moved at all", null, cursor(store))
            modelCalls = 0
            val next = ingest(store, feed(file, english))
            assertEquals("${next.counts}", 2L, next.counts["stored"])
            assertEquals(Instant.parse("2026-12-13T11:45:00Z"), cursor(store))
        }
    }

    // An answer the model gets wrong twice is passed over: its headlines are not stored, the quarter hour is done,
    // and no later run asks about them again.
    @Test
    fun anAnswerThatIsWrongTwiceIsPassedOverAndNotAskedAgain() {
        migratedStore().use { store ->
            val wrong = """{"translations":[{"id":1,"english":"Ceasefire agreed in Gaza"}]}"""
            val net = feed(file, wrong)
            val r = ingest(store, net)
            assertEquals(r.error, JobStatus.OK, r.status)
            assertEquals("${r.counts}", listOf(3L, null, 0L, 2L), listOf(r.counts["untranslated"], r.counts["translated"], r.counts["stored"] ?: 0L, r.counts["requests"]))
            assertEquals(Instant.parse("2026-12-13T11:45:00Z"), cursor(store))
            ingest(store, net)
            assertEquals(2, askedAbout(net).size)
            val named = store.query("SELECT note FROM model_call WHERE note IS NOT NULL ORDER BY id") { it.getString(1) }
            assertTrue(named.toString(), named.isNotEmpty() && named.all { it.contains("There is no translation for id 2, 3.") })
        }
    }

    // A headline the model could not read comes back empty and is passed; the others are stored.
    @Test
    fun aHeadlineTheModelCouldNotReadIsPassed() {
        migratedStore().use { store ->
            val r = ingest(store, feed(file, """{"translations":[{"id":1,"english":""},{"id":2,"english":"Kyiv discusses the minimum wage"},{"id":3,"english":"Sanctions on Berlin's markets"}]}"""))
            assertEquals("${r.counts}", listOf(1L, 2L, 2L, 2L), listOf(r.counts["untranslated"], r.counts["translated"], r.counts["matched"], r.counts["stored"]))
            assertEquals(listOf("dw.com", "dw.com"), stored(store).map { it.first })
        }
    }

    // The headlines of a run's quarter hours are asked about together, so that a request is filled: two quarter
    // hours, three headlines, one request. Each is stored under its own quarter hour, and a page GDELT read in both
    // is asked about once.
    @Test
    fun theQuarterHoursOfARunAreAskedAboutTogether() {
        val earlier = gkgZip(
            gkgLine("https://www.spiegel.de/a", ceasefire, slot = before, language = "deu", themes = "CEASEFIRE,45"),
            gkgLine("https://www.dw.com/uk/d", wage, slot = before, language = "ukr", themes = "ECON_MINIMUM_WAGE,20"),
        )
        migratedStore().use { store ->
            val net = feed(file, english, earlier = earlier)
            val r = ingest(store, net)
            assertEquals(r.error, JobStatus.OK, r.status)
            assertEquals("${r.counts}", listOf(2L, 7L, 3L, 3L, 2L, 1L), listOf("files", "rows", "flagged", "translated", "stored", "requests").map { r.counts[it] })
            val body = askedAbout(net).single()
            assertEquals("the page read in both quarter hours is asked about once", 2, body.split(ceasefire).size)
            assertEquals(Instant.parse("2026-12-13T11:45:00Z"), cursor(store))
            // The article is dated by the quarter hour GDELT first read it in.
            assertEquals(listOf("2026-12-13T11:30:00Z", "2026-12-13T11:30:00Z"), store.query("SELECT published_at FROM source_article ORDER BY 1") { it.getString(1) })
        }
        // And a run takes on no further quarter hour once its headlines would fill its requests: here one headline
        // fills them, so the earlier quarter hour, which has two, is all of this run, and the next run has the rest.
        val one = stagingWithTestModels(pipeline = mapOf("translate_headlines_per_request" to JsonPrimitive(1), "translate_requests_per_run" to JsonPrimitive(1)))
        migratedStore().use { store ->
            val single = """{"translations":[{"id":1,"english":"Sanctions and a ceasefire"}]}"""
            val net = feed(file, single, earlier = earlier)
            val first = ingest(store, net, one)
            assertEquals("${first.counts}", listOf(1L, 2L, 2L, 2L), listOf("files", "flagged", "stored", "requests").map { first.counts[it] })
            assertEquals(Instant.parse("2026-12-13T11:30:00Z"), cursor(store))
            val second = ingest(store, net, one)
            assertEquals("${second.counts}", listOf(1L, 1L), listOf(second.counts["files"], second.counts["flagged"]))
            assertEquals(Instant.parse("2026-12-13T11:45:00Z"), cursor(store))
        }
    }

    // The run's number of requests is looked at between quarter hours. One quarter hour is always finished, however
    // many requests its headlines take, or it would never be.
    @Test
    fun aQuarterHourIsFinishedHoweverManyRequestsItTakes() {
        val one = stagingWithTestModels(pipeline = mapOf("translate_headlines_per_request" to JsonPrimitive(1), "translate_requests_per_run" to JsonPrimitive(2)))
        migratedStore().use { store ->
            val net = feed(
                file, """{"translations":[{"id":1,"english":"Ceasefire agreed in Gaza"}]}""", """{"translations":[{"id":1,"english":"Kyiv discusses the minimum wage"}]}""",
                """{"translations":[{"id":1,"english":"Berlin's Christmas markets open"}]}""",
            )
            val r = ingest(store, net, one)
            assertEquals("${r.counts}", listOf(3L, 2L), listOf(r.counts["requests"], r.counts["stored"]))
            assertEquals(3, askedAbout(net).size)
            assertEquals(Instant.parse("2026-12-13T11:45:00Z"), cursor(store))
        }
    }

    // Where the profile does not switch it on, and where no key is set, the job says so and asks for nothing.
    @Test
    fun whereItIsSwitchedOffNothingIsAskedFor() {
        // Both profiles read the feed: staging since U-28, production since U-31. Each of them, and no default, says so.
        assertEquals(listOf(true, true), listOf("staging", "production").map { TranslatedIngest.enabled(ConfigLoader.load(it)) })
        fun profile(sources: String) = ConfigLoader.load("staging", layers("staging.json" to """{"environment":"staging","release_tag":"world-state-staging"$sources}"""))
        assertTrue(!TranslatedIngest.enabled(profile("")))
        val switchedOff = profile(""","sources":{"gdelt":{"translated":false}}""")
        migratedStore().use { store ->
            val net = feed(file, english)
            val off = ingest(store, net, switchedOff)
            assertEquals(JobStatus.SKIPPED, off.status)
            assertTrue(off.error, off.error!!.contains("sources.gdelt.translated"))
            val keyless = JobRunner(store, config, clock, null).run(TranslatedIngest.NAME, TranslatedIngest.TIMEOUT, translatedIngest(net, key = null))
            assertEquals(JobStatus.SKIPPED, keyless.status)
            assertEquals(0, net.calls.size)
        }
    }

    // What is read as an answer: every id once, each a line of English. An answer short of that is no answer.
    @Test
    fun anAnswerHasToGiveEveryHeadlineOneLineOfEnglish() {
        val asked = listOf(Translate.Headline(1, "deu", "spiegel.de", ceasefire), Translate.Headline(2, "ukr", "dw.com", wage))
        fun read(json: String) = Translate.read(Json.parseToJsonElement(json).jsonObject, asked)
        val good = read("""{"translations":[{"id":2,"english":" Kyiv discusses the minimum wage "},{"id":1,"english":"Ceasefire agreed in Gaza"}]}""")
        assertEquals(mapOf(2 to "Kyiv discusses the minimum wage", 1 to "Ceasefire agreed in Gaza"), good.value)
        // A number the model left in the digits of the headline's script is the number it is. The first seen was the
        // Persian "۱۵۰" in an English headline (staging, 2026-12-24).
        val digits = read("""{"translations":[{"id":1,"english":"Drone flight restrictions imposed around more than ۱۵۰ defense centers in Britain"},{"id":2,"english":"Poverty rose to ٣٦٫٦%, ７ in 10 say"}]}""")
        assertEquals(
            mapOf(1 to "Drone flight restrictions imposed around more than 150 defense centers in Britain", 2 to "Poverty rose to 36.6%, 7 in 10 say"),
            digits.value,
        )
        // Names with accents are Latin letters; digits and signs belong to no script.
        assertEquals(listOf(true, true, false, false, false), listOf("São Paulo raises fares 5% – Łódź follows", "12 µg limit", "Київ discusses wages", "北京 talks", "Αθήνα votes").map(Translate::latin))
        for ((why, json, fault) in listOf(
            Triple("an id is missing", """{"translations":[{"id":1,"english":"Ceasefire agreed in Gaza"}]}""", "There is no translation for id 2."),
            Triple("an id twice", """{"translations":[{"id":1,"english":"a"},{"id":1,"english":"b"},{"id":2,"english":"c"}]}""", "id 1 is answered twice."),
            Triple("an id that was not asked", """{"translations":[{"id":1,"english":"a"},{"id":2,"english":"b"},{"id":7,"english":"c"}]}""", "translations[2].id is not an id of HEADLINES."),
            Triple("the headline given back in its own script", """{"translations":[{"id":1,"english":"a"},{"id":2,"english":"У Києві обговорили"}]}""", "id 2: the English holds letters of another script. Write every name in Latin letters."),
            Triple("an explanation in place of a headline", """{"translations":[{"id":1,"english":"${"word ".repeat(70)}"},{"id":2,"english":"b"}]}""", "id 1: the English is over 300 characters. Translate the headline only."),
            Triple("a line break", """{"translations":[{"id":1,"english":"a\nb"},{"id":2,"english":"b"}]}""", "id 1: the English has a line break in it."),
            Triple("no string", """{"translations":[{"id":1,"english":5},{"id":2,"english":"b"}]}""", "id 1: english must be a string."),
            Triple("no list", """{"translation":"Ceasefire"}""", "translations must be an array."),
        )) {
            val r = read(json)
            assertTrue(why, !r.passed)
            assertEquals(why, listOf(fault), r.errors)
        }
        // The input names each headline's id, language and outlet, and holds the headline as it was published.
        val input = Json.parseToJsonElement(Translate.input(asked)).jsonObject
        assertEquals("""[{"id":1,"language":"deu","outlet":"spiegel.de","text":"$ceasefire"},{"id":2,"language":"ukr","outlet":"dw.com","text":"$wage"}]""", input["HEADLINES"].toString())
    }

    // A number the translator copied in the marks of the headline's language is written as English writes it. The
    // first seen was "41.000 homes without power" from a Greek headline (staging, 2026-12-25).
    @Test
    fun aNumberCopiedInTheOriginalsMarksIsWrittenAsEnglishWritesIt() {
        fun english(original: String, language: String, made: String): String = Translate.read(
            Json.parseToJsonElement("""{"translations":[{"id":1,"english":${JsonPrimitive(made)}}]}""").jsonObject,
            listOf(Translate.Headline(1, language, "outlet.example", original)),
        ).value!!.getValue(1)
        assertEquals(
            "Rio de Janeiro on maximum heatwave alert, 41,000 homes without power",
            english("Ρίο ντε Ζανέιρο σε μέγιστο συναγερμό καύσωνα, 41.000 σπίτια χωρίς ρεύμα", "ell", "Rio de Janeiro on maximum heatwave alert, 41.000 homes without power"),
        )
        assertEquals(
            "Inflation at 3.8 percent, 1,234,567.89 euros lost",
            english("Inflation bei 3,8 Prozent, 1.234.567,89 Euro verloren", "deu", "Inflation at 3,8 percent, 1.234.567,89 euros lost"),
        )
        // What the translator already put into English is left as it is.
        assertEquals("Inflation at 3.8 percent, 41,000 homes", english("Inflation bei 3,8 Prozent, 41.000 Häuser", "deu", "Inflation at 3.8 percent, 41,000 homes"))
        // So are a number that is not the original's, three places after a comma, a decimal point and a date.
        val untouched = "Version 2.5 on 24.12.2026 costs 1,500 pesos and 7.000 more"
        assertEquals(untouched, english("La versión 2.5 del 24.12.2026 cuesta 1,500 pesos", "spa", untouched))
        // And every number of a language that writes numbers as English does.
        val arabic = "Poverty rose to 36.6% among 41.000 families"
        assertEquals(arabic, english("ارتفاع الفقر إلى 36.6% بين 41.000 أسرة", "ara", arabic))
    }

    // An outlet's edition in another language is that outlet. It is stored under the outlet's own address, so its
    // report is no second source beside the outlet's English one (§9.3 step 5), and its tier is the outlet's.
    @Test
    fun anEditionInAnotherLanguageIsStoredAsItsOutlet() {
        migratedStore().use { store ->
            val zip = gkgZip(line("https://hu.euronews.com/2026/12/24/a", "Tűzszünetről állapodtak meg Gázában", "hun", "CEASEFIRE,45"))
            val r = ingest(store, feed(zip, """{"translations":[{"id":1,"english":"Ceasefire agreed in Gaza"}]}"""))
            assertEquals("${r.counts} ${r.error}", 1L, r.counts["stored"])
            assertEquals(
                listOf(listOf("euronews.com", "TIER_2", "https://hu.euronews.com/2026/12/24/a", "hun")),
                store.query("SELECT outlet_domain, tier, url, language FROM source_article") { row -> (1..4).map { row.getString(it) } },
            )
        }
    }

    // The translation prompt as shipped (LLM-10): a change to its text is a new version.
    @Test
    fun theTranslationPromptKeepsItsText() {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(Translate.PROMPT.task.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(listOf("prompt.translate.v1", "69e76add2ee47a222d841bf5c440d883bf3664b819d790d2255f4e0e82179a64"), listOf(Translate.PROMPT.name, digest))
        assertEquals(Tier.FAST, Translate.PROMPT.tier)
    }

    // The three settings are read when the configuration is, so a slip is refused before a run starts.
    @Test
    fun theSettingsOfTheTranslatedFeedAreReadStrictly() {
        assertEquals(listOf(TranslatedIngest.PER_REQUEST, TranslatedIngest.REQUESTS_PER_RUN), listOf(TranslatedIngest.perRequest(config), TranslatedIngest.requestsPerRun(config)))
        // Twenty a request, since forty left the fast model no room (staging's first run, 2026-12-24).
        assertEquals(listOf(20, 6), listOf(TranslatedIngest.PER_REQUEST, TranslatedIngest.REQUESTS_PER_RUN))
        assertEquals(12, TranslatedIngest.perRequest(stagingWithTestModels(pipeline = mapOf("translate_headlines_per_request" to JsonPrimitive(12)))))
        for (name in listOf("translate_headlines_per_request", "translate_requests_per_run")) {
            for (bad in listOf(JsonPrimitive(0), JsonPrimitive(61), JsonPrimitive("12"), JsonPrimitive(2.5), JsonPrimitive(true))) {
                assertThrows("$name = $bad", ConfigError::class.java) { stagingWithTestModels(pipeline = mapOf(name to bad)) }
            }
        }
        fun sources(value: String) = layers("staging.json" to """{"environment":"staging","release_tag":"world-state-staging","sources":{"gdelt":{"translated":$value}}}""")
        assertTrue(TranslatedIngest.enabled(ConfigLoader.load("staging", sources("true"))))
        assertTrue(!TranslatedIngest.enabled(ConfigLoader.load("staging", sources("false"))))
        assertThrows(ConfigError::class.java) { ConfigLoader.load("staging", sources("\"yes\"")) }
    }

    // The translated feed's own file list and files, and what a row of it holds beside the English file's fields.
    @Test
    fun aRowOfTheTranslatedFeedHasItsLanguageAndWhatGdeltReadInIt() {
        val list = listing(slot, file)
        assertEquals(Instant.parse("2026-12-13T11:45:00Z"), GdeltFeed.lastUpdate(list, translated = true)!!.slot)
        assertEquals(7110009L, GdeltFeed.lastUpdate(list, translated = true)!!.size)
        assertEquals("the English reader still reads the English line", file.size.toLong(), GdeltFeed.lastUpdate(list)!!.size)
        val notATranslation = gkgLine("https://www.spiegel.de/x", "No source language", slot = slot)
        val net = feed(gkgZip(*arrayOf(line("https://www.spiegel.de/a", ceasefire, "deu", "CEASEFIRE,45;CEASEFIRE,90;TAX_FNCACT_PRESIDENT,88", persons = "Olaf Scholz,12;Olaf Scholz,40", locations = "1#Germany#GM#GM#51#9#GM,30"), notATranslation)))
        val read = GdeltFeed(net, Pacer(clock, {}, 0), {}, "test", translated = true).read(Instant.parse("2026-12-13T11:45:00Z")) as GdeltFeed.Read.Ok
        assertEquals(listOf(GdeltFeed.BASE + slot + ".translation.gkg.csv.zip"), net.calls.map { it.url })
        val row = read.rows.single()
        assertEquals(listOf("deu", ceasefire, "ceasefire tax fncact president Olaf Scholz Germany"), listOf(row.language, row.title, row.metadata))
        assertEquals(listOf("Olaf Scholz", "Germany"), row.names)
        assertEquals("a row with no source language is not a translation", 1, read.untitled)
        // The English reader reads the same line as it always did: no language, and nothing of GDELT's reading.
        val englishRow = (GdeltFeed(gdelt(slot, mapOf(slot to file)), Pacer(clock, {}, 0), {}, "test").read(Instant.parse("2026-12-13T11:45:00Z")) as GdeltFeed.Read.Ok).rows.first()
        assertEquals(listOf(null, "", emptyList<String>()), listOf(englishRow.language, englishRow.metadata, englishRow.names))
    }

    // Until the writer reads other languages, it is given no report whose headline is a translation. A cluster whose
    // reports are all translations is held, with the reason, and written when a report in English has joined it.
    // The owner, U-30: "Wait for English". That is so under every story prompt but the fifth, and both profiles
    // write with one of those: production with the fourth, staging with the sixth, which is built on the fourth
    // (U-37). Under the fifth the writer reads such reports (StoryLanguageTest); no profile does.
    @Test
    fun theWriterIsGivenNoTranslatedReportAndAClusterOfTranslationsWaits() {
        val v4 = writingWith("v4")
        assertTrue(!StoryJob.readsLanguages(StoryJob.prompt(v4)))
        assertEquals(listOf("prompt.story.v4", "prompt.story.v11"), listOf(StoryJob.prompt(v4).name, StoryJob.prompt(config).name))
        assertTrue(!StoryJob.readsLanguages(StoryJob.prompt(config)))
        assertTrue(listOf("staging", "production").none { StoryJob.readsLanguages(StoryJob.prompt(ConfigLoader.load(it))) })
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            store.execute(
                "INSERT INTO article_translation (source_article_id, language, original_title, english_names, model, prompt, translated_at) " +
                    "SELECT id, 'deu', 'Estland beschliesst Gesetz', '[]', 'm:free', 'prompt.translate.v1', ? FROM source_article", ago(100),
            )
            assertTrue(Translate.onlyTranslations(store, "c1"))
            val net = network(draft())
            val first = run(store, net, v4)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals("${first.counts}", listOf(1L, 0L, 0L), listOf(first.counts["translated_holds"], first.counts["written"], first.counts["requests"]))
            assertEquals(0, net.calls.size)
            assertEquals(listOf(Translate.NOT_READ_YET), store.query("SELECT reason FROM review_task WHERE status = 'OPEN'") { it.getString(1) })
            // An English report joins. The story is written from it alone: the translated reports are not fetched.
            store.insertArticle("c1-en", "Estonia approves pay transparency law", "wire.example", ago(20))
            store.execute("UPDATE source_article SET tier = 'TIER_1' WHERE id = 'c1-en'")
            store.insertMember("c1", "c1-en", "SIMILAR", ago(20))
            store.readAlone("c1", ago(20))
            assertTrue(!Translate.onlyTranslations(store, "c1"))
            val second = run(store, net, v4)
            assertEquals("${second.counts}", 1L, second.counts["written"])
            val fetched = net.calls.map { it.url }.filter { !it.endsWith("/robots.txt") && it != ModelClient.CHAT_URL }
            assertEquals(listOf(store.string("SELECT url FROM source_article WHERE id = 'c1-en'")), fetched)
            // The story still names every report as a source: the translated ones corroborate it.
            assertEquals(3L, store.long("SELECT COUNT(*) FROM story_source"))
        }
    }

    // After a "not yet" a story rests on the reports of the act alone (U-11). Where every one of those is a
    // translation, the lead-up's reports in English are no reading for it: the cluster waits for a report of the act
    // in English, and the writer is not asked with nothing to read.
    @Test
    fun afterANotYetAnActReportedOnlyInTranslationWaitsForEnglish() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            // Both reports so far told of the lead-up, and the gate recorded them so.
            store.execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) SELECT id, ?, 'GATE' FROM source_article", ago(120))
            // The act is reported by a Tier 1 outlet, in German.
            store.insertArticle("c1-de", "Estonia approves pay transparency law", "dw.example", ago(40))
            store.execute("UPDATE source_article SET tier = 'TIER_1' WHERE id = 'c1-de'")
            store.insertMember("c1", "c1-de", "SIMILAR", ago(40))
            store.execute(
                "INSERT INTO article_translation (source_article_id, language, original_title, english_names, model, prompt, translated_at) " +
                    "VALUES ('c1-de', 'deu', 'Estland beschliesst Gesetz', '[]', 'm:free', 'prompt.translate.v1', ?)", ago(40),
            )
            assertTrue(StoryJob.actOnly(store, "c1"))
            assertEquals(listOf(false, true), listOf(false, true).map { Translate.onlyTranslations(store, "c1", actOnly = it) })
            val net = network(draft())
            val first = run(store, net)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals("${first.counts}", listOf(1L, 0L, 0L), listOf(first.counts["translated_holds"], first.counts["written"], first.counts["requests"]))
            assertEquals(0, net.calls.size)
            assertEquals(listOf(Translate.ACT_NOT_READ_YET), store.query("SELECT reason FROM review_task WHERE status = 'OPEN'") { it.getString(1) })
            // A report of the act in English joins, and the story is written from it alone.
            store.insertArticle("c1-en", "Estonia approves pay transparency law", "wire.example", ago(20))
            store.execute("UPDATE source_article SET tier = 'TIER_1' WHERE id = 'c1-en'")
            store.insertMember("c1", "c1-en", "SIMILAR", ago(20))
            store.readAlone("c1", ago(20))
            val second = run(store, net)
            assertEquals("${second.counts}", 1L, second.counts["written"])
            val fetched = net.calls.map { it.url }.filter { !it.endsWith("/robots.txt") && it != ModelClient.CHAT_URL }
            assertEquals(listOf(store.string("SELECT url FROM source_article WHERE id = 'c1-en'")), fetched)
        }
    }

    // A headline the model put into English is not the outlet's own words, and every payload that shows it says so.
    // Inside the engine it is stored and compared without the words.
    @Test
    fun aTranslatedHeadlineSaysSoWhereverAPayloadShowsIt() {
        assertEquals("Ceasefire agreed in Gaza [translated from German]", Translate.shown("Ceasefire agreed in Gaza", "deu"))
        assertEquals("Wages rise [translated from another language]", Translate.shown("Wages rise", "xxx"))
        assertEquals("Wages rise", Translate.shown("Wages rise", null))
        assertEquals(listOf("Ukrainian", "Chinese", "Arabic", "Turkish"), listOf("ukr", "zho", "ara", "tur").map(Translate::languageName))
        // Every language met in the feed is told by name: the 47 of three quarter hours of 24 and 25 Dec 2026, and Swahili
        // and Urdu from the runs' logs. GDELT gave 18 rows the code "axe", which names no language this table knows.
        val met = ("spa rus zho tur deu ell fra por ita srp ukr ron ara kor vie hin sqi ind hrv ben pol jpn nld slv mkd bos nep pan fin bul dan ces hun " +
            "swe tel mal tam lit heb fas nor est tha hye isl cat mon swa urd").split(" ")
        assertEquals(49, met.toSet().size)
        assertEquals(emptyList<String>(), met.filter { Translate.languageName(it) == "another language" })
        assertEquals(listOf("Macedonian", "another language"), listOf("mkd", "axe").map(Translate::languageName))
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            store.execute(
                "INSERT INTO article_translation (source_article_id, language, original_title, english_names, model, prompt, translated_at) " +
                    "VALUES ('c1-a0', 'deu', 'Estland beschliesst Gesetz', '[]', 'm:free', 'prompt.translate.v1', ?)", ago(100),
            )
            store.execute("INSERT INTO review_task (kind, cluster_id, members, created_at, reason, status) VALUES ('HOLD', 'c1', 2, ?, 'Held.', 'OPEN')", ago(5))
            val item = StoryPayload.pipeline(store, config, now).review.single()
            assertEquals("Estonia approves pay transparency law [translated from German]", item.headline)
            assertEquals(
                listOf("Estonia approves pay transparency law [translated from German]", "Estonia approves pay transparency law"),
                item.sources.map { it.title },
            )
            val cluster = ClusterPayload.build(store, "staging", now).clusters.single()
            assertEquals(
                setOf("Estonia approves pay transparency law [translated from German]", "Estonia approves pay transparency law"),
                cluster.members.map { it.title }.toSet(),
            )
            // A story names its sources the same way. This one is written from its English report, the wire's, and
            // its second report is a translation.
            store.passed("c2", "TIER_1", "TIER_2")
            store.execute(
                "INSERT INTO article_translation (source_article_id, language, original_title, english_names, model, prompt, translated_at) " +
                    "VALUES ('c2-a1', 'deu', 'Estland beschliesst Gesetz', '[]', 'm:free', 'prompt.translate.v1', ?)", ago(100),
            )
            run(store, network(draft()))
            val story = StoryPayload.stories(store, config, now).stories.single()
            assertEquals("st-" + sha256("c2").take(16), story.id)
            assertEquals(
                setOf("Estonia approves pay transparency law [translated from German]", "Estonia approves pay transparency law"),
                story.sources.map { it.title }.toSet(),
            )
            // And the stored headline is the English alone.
            assertEquals(listOf("Estonia approves pay transparency law"), store.query("SELECT DISTINCT title FROM source_article") { it.getString(1) })
        }
    }
}

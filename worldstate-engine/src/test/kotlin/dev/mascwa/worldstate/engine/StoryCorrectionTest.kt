package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * A part of a published story's text corrected on the owner's word (§7.5, HND-12; U-42, DEV-51).
 *
 * On 2026-12-27 production published "…Minister Shivraj Singh Chouhan told the Lok Sabha that … Manoj Jarange-Patil
 * began an indefinite hunger strike…". The source has the minister speak of drought assistance, and the hunger
 * strike sixteen paragraphs on. Every name and number of the sentence is in the source, so no check of §9.8
 * refused it; the fixture below is that fault in small.
 */
class StoryCorrectionTest {
    private val now = Instant.parse("2026-12-27T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "abcdef0123456789".repeat(4)).joinToString("-")
    private val extractor = EntityExtractor.bundled()
    private val plain = stagingWithTestModels()
    private fun ago(hours: Long) = now.minus(Duration.ofHours(hours)).toString()

    /** What the outlet's page says: the minister's words and the hunger strike, paragraphs apart. */
    private val page = "Maharashtra declared drought in 316 of its 358 talukas by December, covering 88.6 percent of its area, the newspaper reported. " +
        "The state received 19 percent less rain than usual during the monsoon. " +
        "On December 22, Agriculture Minister Shivraj Singh Chouhan told the Lok Sabha that the request of Maharashtra for 30,221 crore rupees in drought assistance was awaiting a decision. " +
        "The state government announced a relief package of 57,557 crore rupees during the winter session of the legislature in Nagpur, with 2,000 rupees a month for five months for each farmer. " +
        "Opposition parties called the package too small and asked for more. " +
        "Meanwhile, the activist Manoj Jarange-Patil began a hunger strike in Beed on December 19, pressing his demands on reservations."
    private val wrong = "Agriculture Minister Shivraj Singh Chouhan told the Lok Sabha that the activist Manoj Jarange-Patil began a hunger strike in Beed on December 19."
    private val right = "Agriculture Minister Shivraj Singh Chouhan told the Lok Sabha on December 22 that the request of Maharashtra for 30,221 crore rupees in " +
        "drought assistance was awaiting a decision. The activist Manoj Jarange-Patil began a hunger strike in Beed on December 19."
    private val summary = "Maharashtra declared drought in 316 of its 358 talukas. $wrong The state received 19 percent less rain than usual."
    private val headline = "Maharashtra declared 316 of 358 talukas drought-hit"
    private val note = "The minister spoke of drought assistance; the hunger strike is reported apart."

    /** One live story on one cluster, resting on one article of a.example. */
    private fun Store.published(summaryText: String = summary, headlineText: String = headline) {
        insertArticle("s1", "Maharashtra in 2026: a drought covering 88.6% of the state", "a.example", ago(5))
        execute("UPDATE source_article SET tier = 'TIER_1' WHERE id = 's1'")
        insertCluster("c-1", ago(6), ago(5), story = "st-1")
        insertMember("c-1", "s1", "SEED", ago(5))
        execute(
            """
            INSERT INTO story (id, cluster_id, status, headline, deck, summary, broadcast_script, crawl, world_line, primary_role,
                               primary_system, breadth, depth, durability, magnitude, velocity, unconfirmed, first_reported_at, published_at, updated_at, model, prompt)
            VALUES ('st-1', 'c-1', 'LIVE', ?, 'd', ?, 's', 'ESCALATION: x', 'w', 'ESCALATION', 'CLIMATE_ENVIRONMENT', 2, 1, 2, 'WAVE', 'MONTHS', 1, ?, ?, ?, 'm:free', 'prompt.story.v8')
            """,
            headlineText, summaryText, ago(5), ago(5), ago(5),
        )
        execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES ('st-1', 's1', 1)")
    }

    private fun pages(text: String = page) = FakeTransport { call ->
        if (call.url.endsWith("/robots.txt")) HttpAnswer(404)
        else HttpAnswer(200, mapOf("Content-Type" to listOf("text/html")), "<html><body><article><p>$text</p></article></body></html>".toByteArray())
    }

    private fun entry(from: String = wrong, to: String = right, story: String = "st-1", field: String = "summary") =
        buildJsonObject { put("story", story); put("field", field); put("from", from); put("to", to); put("note", note) }

    private fun correcting(vararg entries: JsonElement) =
        stagingWithTestModels(pipeline = mapOf(StoryCorrection.KEY to buildJsonArray { entries.forEach { add(it) } }))

    private fun run(store: Store, net: Transport, config: EffectiveConfig) =
        JobRunner(store, config, clock, null).run(StoryJob.NAME, StoryJob.timeout(config), StoryJob(net, key, {}) { Fetcher(net, "world-state-engine/1", 6000) })

    private fun correction(from: String = wrong, to: String = right, story: String = "st-1", field: String = "summary") =
        StoryCorrection.Correction(story, field, from, to, note)

    /** The correction made against the page as given, with no network. */
    private fun apply(store: Store, c: StoryCorrection.Correction, text: String = page): StoryCorrection.Outcome =
        StoryCorrection.apply(store, plain, c, now, { extractor }) { listOf(StorySource(1, "s1", "a.example", "TIER_1", null, "Maharashtra in 2026", text)) }

    private fun why(o: StoryCorrection.Outcome): String = (o as? StoryCorrection.Outcome.Refused)?.why ?: "not refused: $o"

    private fun Store.summary() = string("SELECT summary FROM story WHERE id = 'st-1'")

    // U-45: "The CDC said U.S. life expectancy remains higher ...", where the source says so in its own voice. The
    // correction only takes the speaker away, so its new words stand inside the old sentence. That is not a
    // correction already made: on 2026-12-27 the rehearsal passed it over without a word.
    @Test
    fun aCorrectionThatOnlyTakesWordsAwayIsMadeAndMadeOnce() {
        val said = "The minister said Maharashtra received 19 percent less rain than usual."
        val plainly = "Maharashtra received 19 percent less rain than usual."
        assertTrue(plainly in said)
        migratedStore().use { store ->
            // A summary of the length a summary has, so that losing three words leaves it one.
            store.published("$said $page")
            val made = apply(store, correction(said, plainly))
            assertEquals(why(made), StoryCorrection.Outcome.Done, made)
            assertEquals("$plainly $page", store.summary())
            assertEquals(StoryCorrection.Outcome.Already, apply(store, correction(said, plainly)))
            assertEquals(listOf(1L, 1L), listOf("story_revision", "tag_event").map { store.long("SELECT COUNT(*) FROM $it") })
        }
        // The other way about, new words that hold the old ones, is still made once.
        migratedStore().use { store ->
            store.published(page)
            val longer = correction("asked for more", "asked for more help")
            val made = apply(store, longer)
            assertEquals(why(made), StoryCorrection.Outcome.Done, made)
            assertEquals(StoryCorrection.Outcome.Already, apply(store, longer))
            assertEquals(page.replace("asked for more", "asked for more help"), store.summary())
            assertEquals(1L, store.long("SELECT COUNT(*) FROM story_revision"))
        }
    }

    @Test
    fun aNamedSentenceIsCorrectedOnceAndWhatItReplacedIsKept() {
        migratedStore().use { store ->
            store.published()
            val named = correcting(entry())
            val net = pages()
            val version = store.long("SELECT version FROM story WHERE id = 'st-1'")
            val record = run(store, net, named)
            assertEquals(JobStatus.OK, record.status)
            assertEquals(1L, record.counts["corrected"])
            assertEquals(
                listOf(summary.replace(wrong, right), "CORRECTED", (version + 1).toString(), now.toString()),
                store.query("SELECT summary, status, version, updated_at FROM story WHERE id = 'st-1'") { r -> (1..4).map { r.getString(it) } }.single(),
            )
            // DAT-04: nothing is deleted. The story as it stood is kept, with the reason and the note.
            val (reason, kept) = store.query("SELECT reason, story FROM story_revision WHERE story_id = 'st-1'") { it.getString(1) to it.getString(2) }.single()
            assertEquals("${StoryCorrection.REASON}: $note", reason)
            assertTrue(kept, kept.contains("told the Lok Sabha that the activist") && kept.contains("\"status\":\"LIVE\""))
            // The dated note §7.5 asks for is the owner's tag event: what was written, what stands, and why.
            assertEquals(
                listOf("summary", wrong, right, note, "OWNER", now.toString()),
                store.query("SELECT field, old_value, new_value, reason, actor, created_at FROM tag_event WHERE story_id = 'st-1'") { r -> (1..6).map { r.getString(it) } }.single(),
            )
            // The page was read once, for the checks.
            assertEquals(1, net.calls.count { !it.url.endsWith("/robots.txt") })
            // The next run finds the correction made: it reads nothing, keeps nothing twice, and has nothing to do.
            val again = run(store, NoNetwork, named)
            assertEquals(JobStatus.SKIPPED, again.status)
            assertNull(again.counts["corrected"])
            assertEquals(listOf(1L, 1L), listOf(store.long("SELECT COUNT(*) FROM story_revision"), store.long("SELECT COUNT(*) FROM tag_event")))
            assertEquals(StoryCorrection.Outcome.Already, apply(store, correction()))
        }
    }

    // §7.5: a corrected story stays where its readers are. Every reader of stories asks for the standing ones.
    @Test
    fun aCorrectedStoryStillStands() {
        migratedStore().use { store ->
            store.published()
            assertEquals(listOf(1L, 1), listOf(store.long("SELECT COUNT(*) FROM story WHERE ${StoryFold.standing()}"), StoryPayload.stories(store, plain, now).stories.size.toLong()))
            assertEquals(StoryCorrection.Outcome.Done, apply(store, correction()))
            assertEquals("CORRECTED", store.string("SELECT status FROM story WHERE id = 'st-1'"))
            assertEquals(listOf(1L, 1), listOf(store.long("SELECT COUNT(*) FROM story WHERE ${StoryFold.standing()}"), StoryPayload.stories(store, plain, now).stories.size.toLong()))
            assertTrue(StoryPayload.stories(store, plain, now).stories.single().toString().contains("told the Lok Sabha on December 22"))
        }
    }

    // §7.5: "Re-runs grounding checks." The new words go through what a draft's go through, against the sources read again.
    @Test
    fun newWordsThatTheSourcesDoNotBearAreRefused() {
        migratedStore().use { store ->
            store.published()
            assertTrue(why(apply(store, correction(to = right.replace("30,221", "40,000")))), why(apply(store, correction(to = right.replace("30,221", "40,000")))).contains("These numbers are not in SOURCES: 40,000"))
            val named = why(apply(store, correction(to = right.replace("The activist Manoj Jarange-Patil", "The activist Devendra Fadnavis"))))
            // The check names them as it reads them: without their capitals, each word apart.
            assertTrue(named, named.contains("The new words name what SOURCES do not: devendra, fadnavis"))
            val loud = why(apply(store, correction(to = right.replace("began a hunger strike", "began a shocking hunger strike"))))
            assertTrue(loud, loud.contains("shocking"))
            // And against a page that no longer says it, the right words are refused too: the check reads what is there now.
            val gone = why(apply(store, correction(), text = page.replace("30,221", "30,000")))
            assertTrue(gone, gone.contains("These numbers are not in SOURCES: 30,221"))
            // Nothing was changed by any of them.
            assertEquals(listOf(summary, "LIVE"), store.query("SELECT summary, status FROM story WHERE id = 'st-1'") { listOf(it.getString(1), it.getString(2)) }.single())
            assertEquals(listOf(0L, 0L), listOf(store.long("SELECT COUNT(*) FROM story_revision"), store.long("SELECT COUNT(*) FROM tag_event")))
        }
    }

    @Test
    fun aCorrectionThatDoesNotFitTheStoryAsItStandsIsRefused() {
        migratedStore().use { store ->
            store.published(summaryText = "$summary $wrong")
            assertEquals("the words to replace stand 2 times in its summary.", why(apply(store, correction())))
            assertEquals("the words to replace are not in its summary as it stands.", why(apply(store, correction(from = "The minister said nothing."))))
            assertEquals("it is no story here.", why(apply(store, correction(story = "st-9"))))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_revision"))
        }
    }

    // A field may not grow past its limit by a correction. One that was past it already, written under an earlier
    // limit, may be corrected as long as it grows no further.
    @Test
    fun aCorrectionMayNotPutAFieldPastItsLimit() {
        migratedStore().use { store ->
            store.published()
            val long = "drought-hit as the state received 19 percent less rain than usual during the monsoon"
            assertEquals(
                "headline would be ${headline.replace("drought-hit", long).length} characters; the limit is 90.",
                why(apply(store, correction(from = "drought-hit", to = long, field = "headline"))),
            )
            assertEquals(headline, store.string("SELECT headline FROM story WHERE id = 'st-1'"))
        }
        migratedStore().use { store ->
            val over = "Maharashtra declared drought in 316 of its 358 talukas after the state received 19 percent less rain than usual"
            assertTrue(over.length > 90)
            store.published(headlineText = over)
            assertEquals(StoryCorrection.Outcome.Done, apply(store, correction(from = "declared drought in", to = "put under drought", field = "headline")))
            // The summary of the fixture is far under its 120 words, and a correction that lengthens it is made.
            assertEquals(StoryCorrection.Outcome.Done, apply(store, correction()))
            assertEquals(summary.replace(wrong, right), store.summary())
        }
    }

    @Test
    fun theListOfCorrectionsIsReadStrictly() {
        fun named(v: JsonElement) = stagingWithTestModels(pipeline = mapOf(StoryCorrection.KEY to v))
        val one = StoryCorrection.named(named(buildJsonArray { add(entry()) })).single()
        assertEquals(listOf("st-1", "summary", wrong, right, note), listOf(one.story, one.field, one.from, one.to, one.note))
        val bad = listOf<JsonElement>(
            JsonPrimitive("st-1"),
            buildJsonArray { add("st-1") },
            buildJsonArray { add(buildJsonObject { put("story", "st-1"); put("field", "summary"); put("from", wrong); put("to", right) }) },
            buildJsonArray { add(entry(field = "quote")) },
            buildJsonArray { add(entry(to = wrong)) },
            buildJsonArray { add(buildJsonObject { entry().forEach { (k, v) -> put(k, v) }; put("why", "x") }) },
        )
        for (b in bad) {
            val e = assertThrows(ConfigError::class.java) { StoryCorrection.named(named(b)) }
            assertTrue(e.message!!, e.message!!.startsWith("pipeline.story_corrections must be a list of corrections, each with story, field, from, to and note: "))
        }
        // A slip stops the story job before it changes anything.
        migratedStore().use { store ->
            store.published()
            assertEquals(JobStatus.FAILED, run(store, NoNetwork, named(JsonPrimitive("st-1"))).status)
            assertEquals(summary, store.summary())
        }
        // What the real profiles name, so that a change to either is a deliberate one.
        assertEquals(emptyList<String>(), StoryCorrection.named(ConfigLoader.load("staging")).map { it.story })
        // Production names sixty, each on the owner's word. U-42: the sentence of 2026-12-27 that had a minister say
        // what another paragraph reports. U-45: two that gave a speaker what the source states in its own voice.
        // U-46: five parts of one story that said an order was signed where its better source says it will be.
        // U-47: two parts of one story, which gave a speaker the report's own account and said a bill is law now; and,
        // found under that answer, a sentence that had a president say what both sources give to a source in his office.
        // U-48 ("Only if it doesn't cover the truth"): two parts of one story, which had a mayor say a strike left
        // thousands without heating; its reports have him say it left much of the city without water.
        // U-50 ("Agai, as long as it's the truth."): five parts of one story, which said a trade deal was concluded and
        // said in its own voice what a minister claims for it.
        // U-51 ("Correct when found, as long as it's the truth"): such a claim is corrected when found. First, two parts
        // of the story of the strikes on Cuba, which said as its own what the agency's report gives to the president.
        // U-52 ("Correct when found"): a line that says what none of the story's reports say is corrected when found.
        // First, with U-51, four parts of the story of the Christmas cyberattacks, which said South Korea's payment
        // systems were hit and said as plain fact what its reports give to another outlet's report.
        // Found under U-47 on 2026-12-29, four parts of three stories: a ministry given the report's own remark, three
        // lawmakers given a fourth's call, and "the lawmakers" given what the Democrats among them said.
        // Found under U-52 the same day, four parts of one story: an order given to a president that the report gives to
        // his country, "take effect" for "become law", and a fall in shares given to the wrong cause.
        val named = StoryCorrection.named(ConfigLoader.load("production"))
        val somalia = "st-2f20c7bcd56be32d"
        val chips = "st-6aa983819c969af4"
        assertEquals(
            listOf("st-1ccd48f370d89522" to "summary", "st-4c1ac345dbd55e86" to "summary", "st-e187eaed64b20d1f" to "summary") +
                listOf("headline", "cover_line", "crawl", "broadcast_script", "summary").map { somalia to it } +
                listOf("summary", "world_line").map { chips to it } + ("st-284ad6e112b10627" to "summary") +
                listOf("summary", "broadcast_script").map { "st-9e1320b86b5a9ae4" to it } +
                listOf("headline", "cover_line", "crawl", "summary", "broadcast_script").map { "st-84808163b818d085" to it } +
                listOf("headline", "broadcast_script").map { "st-676656d2459a9cf5" to it } +
                listOf("headline", "crawl", "deck", "broadcast_script").map { "st-5af3bbd9f49f57c2" to it } +
                ("st-d2506844e68ce5e5" to "broadcast_script") + ("st-9502685d30ba80c6" to "deck") +
                listOf("broadcast_script", "summary").map { "st-cfdfd46bfd45aa30" to it } +
                listOf("summary", "summary", "broadcast_script", "world_line").map { "st-30f9b06e35c7d31c" to it } +
                listOf("world_line", "broadcast_script").map { "st-70bd6aa7dfa26e93" to it } +
                listOf("broadcast_script", "broadcast_script").map { "st-284ad6e112b10627" to it } +
                listOf("st-0750d1b7318de695" to "broadcast_script", "st-284ad6e112b10627" to "world_line", "st-4c1ac345dbd55e86" to "broadcast_script") +
                listOf("st-266c7a9d1e1f04d2", "st-1d292242acdd07a5").map { it to "summary" } +
                listOf("broadcast_script", "broadcast_script").map { "st-6e8b73b298f06672" to it } +
                listOf("st-1d292242acdd07a5" to "crawl", "st-acce9d19826025dd" to "broadcast_script", "st-71168c733efd5028" to "broadcast_script") +
                listOf("summary", "broadcast_script").map { "st-23d38e0ae2ce2310" to it } +
                listOf("summary", "broadcast_script").map { "st-8081562d4bc803e0" to it } +
                listOf("summary", "summary").map { "st-c79a306bdc6867a1" to it } +
                ("st-fbc5bb2fb5e525b5" to "summary") + listOf("broadcast_script", "summary", "summary").map { "st-1d8434cbdb15f57c" to it } +
                listOf("deck", "cover_line", "broadcast_script").map { "st-992fccb373094ac0" to it } + ("st-7e5711b9d2c89ab0" to "summary"),
            named.map { it.story to it.field },
        )
        // Found on 2026-12-29 by the judge of who said what, in a script no reading by hand had covered: Ukrainian
        // officials given what the report gives to reports on social media (U-47), and a faction leader's word said as
        // plain fact (U-51).
        assertEquals(
            listOf(
                "Ukrainian officials confirmed the attacks and said the capital was left without power.",
                "Ukrainian officials confirmed the attacks, and reports on social media said the capital was left without power.",
            ),
            listOf(named[34].from, named[34].to),
        )
        assertEquals(
            listOf(
                "The United States has begun monitoring the truce from US European Command.",
                "The United States has begun monitoring the truce from US European Command, according to Davyd Arakhamia, " +
                    "who heads the parliamentary faction of Ukraine's ruling party.",
            ),
            listOf(named[35].from, named[35].to),
        )
        assertTrue(named[34].to, "reports on social media said" in named[34].to && "according to Davyd Arakhamia" in named[35].to)
        // U-52, found on 2026-12-29 in the story of Dubai's energy storage. Its script put the pumped-storage plant at
        // the solar park; both reports, which are one text, place it in Hatta. The new sentence is the summary's own.
        assertEquals(
            listOf(
                "Dubai Electricity and Water Authority is adding battery, molten salt and pumped storage to its solar park.",
                "Dubai Electricity and Water Authority is expanding clean energy storage with batteries, molten salt and pumped-storage hydropower.",
            ),
            listOf(named[36].from, named[36].to),
        )
        assertFalse(named[36].to, "solar park" in named[36].to)
        // U-52, found on 2026-12-29 by the reader of every line and then read by hand. A world line of which no part is
        // borne out takes the words a world line has where nothing can be said; a script's figure is given to what the
        // reports give it to, in their words.
        assertEquals(
            listOf(
                "The attacks on Ukrainian power stations cut power to Kyiv and Kharkiv and bring US European Command into monitoring " +
                    "the energy ceasefire with Russian and Ukrainian intelligence officials.",
                "Too early to say.",
            ),
            listOf(named[37].from, named[37].to),
        )
        assertEquals(
            listOf(
                "India also signed trade pacts worth more than USD 60 trillion with the US, the EU and Canada.",
                "India also signed trade pacts with the US, the EU and Canada, markets with a combined economic value of more than USD 60 trillion.",
            ),
            listOf(named[38].from, named[38].to),
        )
        assertFalse(named[38].to, "pacts worth" in named[38].to)
        // Found on 2026-12-29 in two stories of that evening. One state's count given as the scheme's (U-52): the place is
        // put back. One outlet given the opening of another's report (U-47): the outlet whose report it is.
        assertEquals(
            listOf(
                "In the current phase, 238 locations have been approved in 20 clusters, with memorandums of understanding completed for 99 locations and pending for 139.",
                "In Uttar Pradesh, 238 locations have been approved in 20 clusters in the current phase, with memorandums of understanding completed for 99 locations and pending for 139.",
            ),
            listOf(named[39].from, named[39].to),
        )
        assertEquals(
            listOf("cedarnews.net.", "dailymail.com."),
            listOf(named[40].from, named[40].to).map { it.substringAfter("fire conditions, according to ") },
        )
        assertEquals(named[40].from.substringBefore(", according to "), named[40].to.substringBefore(", according to "))
        // Found on 2026-12-30 in the script of the story of the coal plants kept running. A figure given to coal
        // alone and from the wrong time (U-52): the report's words and its speaker. A critic no report has (U-47).
        assertEquals(
            listOf(
                "Nearly 25 gigawatts of coal capacity have been kept from retirement since January.",
                "The department says nearly 25 gigawatts of coal-fired and other dispatchable resources have been saved from going offline since President Trump's inauguration.",
                "Critics note the orders let plants exceed pollution limits.",
                "The orders let plants exceed normal pollution limits.",
            ),
            listOf(named[41].from, named[41].to, named[42].from, named[42].to),
        )
        // Found on 2026-12-30. Two were put up by the reader of every line on the bench and then read by hand: a crawl that
        // put two states' blackouts across a country, and a script that had a stock settle where it had paused. Three were
        // found by hand in the stories of that night: an unchecked figure said as plain fact (U-51), Friday's laws told as
        // done, and two states given what the report gives one.
        assertEquals(
            listOf(
                "ESCALATION Bushfires force blackouts across Australia" to "ESCALATION Bushfires force blackouts in two Australian states",
                "The stock later settled at a 67 per cent gain." to "Shares ended the session 75 per cent higher.",
                "Fifty to sixty wells per sub-district have already run dry." to "He says fifty to sixty borewells in each sub-district are no longer working.",
            ),
            (43..45).map { named[it].from to named[it].to },
        )
        // The summary keeps every fact and changes its tense: what took effect takes effect, on the day the report names.
        // One clause goes with it, which called two states the first.
        assertTrue(named[46].from.startsWith("Hundreds of new state laws took effect Friday") && named[46].to.startsWith("Hundreds of new state laws take effect Friday"))
        assertEquals(setOf("became", "began", "began,", "first", "increased", "reached", "rose", "started", "states", "took"), named[46].from.split(" ").toSet() - named[46].to.split(" ").toSet())
        assertEquals(setOf("begin", "begins,", "increase", "reaches", "rises", "starts", "take"), named[46].to.split(" ").toSet() - named[46].from.split(" ").toSet())
        assertEquals(
            "Illinois and New York require AI developers to create safety protocols with independent audits." to
                "Illinois and New York require AI developers to create safety protocols, and Illinois also requires independent audits.",
            named[47].from to named[47].to,
        )
        // Found on 2026-12-30 in the story of the missiles on Kyiv before the New Year truce: a president given the city
        // authorities' advice (U-47), and four explosions that "hit" where one strike did (U-52).
        assertEquals(
            listOf(
                "The attack came as President Volodymyr Zelenskyy warned that Russia had 70 missiles ready and urged residents to stock water and heed alerts." to
                    "The attack came as President Volodymyr Zelenskyy warned that Russia had 70 missiles ready and urged residents to heed alerts, and Kyiv authorities recommended stocking water.",
                "At least four explosions hit a social services building and a garage complex with no immediate casualties reported." to
                    "At least four explosions were heard. A strike hit a social services building and drone debris hit a garage complex, with no immediate casualties reported.",
            ),
            (48..49).map { named[it].from to named[it].to },
        )
        // Found on 2026-12-30 in the story of Singapore's cyber alert: the alert dated by the day of a letter, where two
        // of the story's reports have it two days earlier, and a breach called the most recent that was not (U-52).
        assertEquals(
            listOf(
                "The Cyber Security Agency of Singapore issued the alert on December 23, saying threats are intensifying and organizations cannot continue with business as usual." to
                    "The Cyber Security Agency raised the alert on December 21; Singapore's commissioner of cybersecurity wrote on December 23 that threats are intensifying and business as usual cannot continue.",
                "Most recently, Maybank Singapore detected suspicious activity on December 24 and restricted its web banking platform the next day." to
                    "Maybank Singapore detected suspicious activity on December 24 and restricted its web banking platform the next day.",
            ),
            (50..51).map { named[it].from to named[it].to },
        )
        // U-47 and U-52, found on 2026-12-31 in four of the seven stories of the evening of 30 Dec, each read beside all
        // its reports: a prime minister given the report's own statement; "experts" no report has, twice, and a count of
        // users given to the company; a court said to have ordered what an office granted, in three fields; and a
        // secretary of state given the president's words.
        assertEquals(
            listOf(
                "The websites of France's National Assembly and legislative elections portal were knocked offline overnight by a cyberattack, Prime Minister Sébastien Lecornu said on Wednesday." to
                    "The websites of France's National Assembly and legislative elections portal were knocked offline overnight by a cyberattack, and Prime Minister Sébastien Lecornu said on Wednesday that France faces a wave of cyberattacks.",
                "Experts warn the stolen code could be used to bypass safety guardrails." to
                    "The stolen code could be used to bypass safety guardrails, according to dailymail.com.",
                "Security experts warn that the stolen code could be used to create uncensored versions of the AI that bypass safety guardrails designed to prevent harmful outputs." to
                    "The stolen code could be used to create uncensored versions of the AI that bypass safety guardrails designed to prevent harmful outputs, according to dailymail.com.",
                "The models are used by approximately 130 million Americans, according to Alphabet." to
                    "The models are used by approximately 130 million Americans, according to dailymail.com.",
                "Federal Constitutional Court finds accelerated border procedures violated two Somali women's right to legal protection, orders their entry into Germany." to
                    "Federal Constitutional Court finds accelerated border procedures violated two Somali women's right to legal protection; they have been allowed to enter Germany.",
                "Court orders entry for two women" to
                    "Court backs two asylum seekers",
                "The court ordered their entry into Germany." to
                    "The Federal Office for Migration and Refugees granted them permission to enter Germany.",
                "US Secretary of State Marco Rubio said Washington’s goal is democratic elections, not domination, and reported “extremely good talks” with unnamed Cuban figures, identified by media as Raul Guillermo Rodriguez Castro." to
                    "US Secretary of State Marco Rubio said Washington’s goal is democratic elections, not domination, and Trump said Rubio had held “extremely good talks” with unnamed Cuban figures, identified by media as Raul Guillermo Rodriguez Castro.",
            ),
            (52..59).map { named[it].from to named[it].to },
        )
        // U-52, found on 2026-12-29 in the story of the Iranian tankers under the blockade. Neither of its reports speaks
        // of the world's oil supply, and both call the body that made the count an advocacy group.
        assertEquals(
            listOf(
                "Iran's crude exports have fallen to near zero under the US naval blockade, tightening global oil supply.",
                "Iran's crude exports have fallen to near zero under the US naval blockade.",
            ),
            listOf(named[32].from, named[32].to),
        )
        assertEquals(
            listOf(
                "The shipping group says no crude tanker has left the Gulf of Oman since July.",
                "An advocacy group says no crude tanker has left the Gulf of Oman since July.",
            ),
            listOf(named[33].from, named[33].to),
        )
        assertTrue(named[32].to, "global" !in named[32].to && "shipping group" !in named[33].to)
        // U-52, found on 2026-12-29 in the story of the stocks after the strikes on Cuba. The order to the diplomats is
        // Cuba's in the report, not its president's. The controls "become law" on Friday, and when they take effect no
        // report says. And the report gives the fall in chip shares to the export controls, not to the strikes.
        assertEquals(
            listOf(
                "Cuban President Miguel Diaz-Canel denied that Cuba had acquired or developed offensive weapons and " +
                    "ordered American diplomats out of Havana.",
                "Cuban President Miguel Diaz-Canel denied that Cuba had acquired or developed offensive weapons, and " +
                    "Cuba ordered American diplomats out of Havana.",
            ),
            listOf(named[28].from, named[28].to),
        )
        assertEquals(
            listOf(
                "The new US chip export controls take effect on Friday with or without the president's signature.",
                "The new US chip export controls become law on Friday with or without the president's signature.",
            ),
            listOf(named[29].from, named[29].to),
        )
        assertEquals(
            listOf("Cuban President Miguel Diaz-Canel ordered American diplomats out of Havana.", "Cuba ordered American diplomats out of Havana."),
            listOf(named[30].from, named[30].to),
        )
        assertEquals(
            listOf(
                "The airstrikes produced an immediate, muted decline in US stock and chip prices.",
                "The airstrikes produced an immediate, muted decline in US stock prices.",
            ),
            listOf(named[31].from, named[31].to),
        )
        assertTrue(named[28].to, "and Cuba ordered" in named[28].to && named[30].to.startsWith("Cuba ordered"))
        assertTrue(named[29].to, "become law" in named[29].to && "take effect" !in named[29].to)
        assertTrue(named[31].to, "chip" !in named[31].to)
        // U-47, found on 2026-12-29. The report says of the grid in its own voice what the script gave to the ministry.
        // The call for cabinet secretaries to testify is a fourth member's, not the three's. And what "the lawmakers"
        // were given is what Democrats said: the senator who defended the strikes did not say it.
        assertEquals(
            listOf(
                "The ministry said grid limits and limited storage still force frequent curtailment of solar and wind power.",
                "Grid limits and limited storage force frequent curtailment of solar and wind power.",
            ),
            listOf(named[24].from, named[24].to),
        )
        assertEquals(
            listOf(
                "Three members of Nevada's congressional delegation said the strikes lacked congressional authorization and " +
                    "called for cabinet secretaries to testify.",
                "Three members of Nevada's congressional delegation said the strikes lacked congressional authorization, and " +
                    "Sen. Catherine Cortez Masto called for cabinet secretaries to testify.",
            ),
            listOf(named[25].from, named[25].to),
        )
        assertEquals(
            listOf(
                "The lawmakers said Congress must demand answers when it takes power in January.",
                "Democrats said they will demand answers when the new Congress takes power in January.",
            ),
            listOf(named[26].from, named[26].to),
        )
        assertEquals(
            listOf("Democratic lawmakers criticized President Donald Trump's decision", "Democrats criticized President Donald Trump's decision"),
            listOf(named[27].from, named[27].to),
        )
        assertTrue(named[24].to, "ministry" !in named[24].to)
        assertTrue(named[25].to, "Cortez Masto called for cabinet secretaries to testify" in named[25].to && named[25].to.split(" ").size <= 30)
        for (c in named.subList(26, 28)) assertTrue(c.to, c.to.startsWith("Democrats ") && "lawmakers" !in c.to)
        // U-52: the payment systems hit are China's. In South Korea the reports have a university's portal breached and
        // suspicious activity at the customs service, so the story names institutions there. U-51: that hackers used AI
        // tools is a Caixin report's word, of the attacks in China, and the deck and the script say whose it is.
        assertEquals(
            listOf(
                "Cyberattacks hit Chinese and South Korean payment systems",
                "Cyberattacks hit Chinese payment systems and South Korean institutions",
            ),
            listOf(named[20].from, named[20].to),
        )
        assertEquals(
            listOf(
                "ESCALATION: Cyberattacks hit Chinese and South Korean payment systems",
                "ESCALATION: Cyberattacks hit Chinese payment systems and South Korean institutions",
            ),
            listOf(named[21].from, named[21].to),
        )
        assertEquals(
            listOf(
                "Hackers used AI tools to breach corporate payment systems in China and South Korea during the Christmas holidays.",
                "Hackers targeted corporate payment systems in China and university records and government databases in South Korea " +
                    "during the Christmas holidays; a Caixin report said AI tools were used in China.",
            ),
            listOf(named[22].from, named[22].to),
        )
        assertEquals(
            listOf(
                "Hackers used AI tools to target payment systems and expose personal data.",
                "Hackers targeted payment systems in China, where a Caixin report said they used AI tools, " +
                    "and exposed personal data in South Korea.",
            ),
            listOf(named[23].from, named[23].to),
        )
        for (c in named.subList(20, 24)) {
            assertTrue(c.to, "South Korean payment systems" !in c.to && "payment systems in China and South Korea" !in c.to)
        }
        for (c in named.subList(22, 24)) assertTrue(c.to, "a Caixin report said" in c.to && !c.to.startsWith("Hackers used AI tools"))
        assertTrue(named[20].to, named[20].to.length <= 90 && named[21].to.length <= 90 && named[21].to.startsWith("ESCALATION: "))
        assertTrue(named[22].to, named[22].to.split(" ").size <= 30)
        // U-51: that the strikes were aimed at a drone and missile program is the administration's account, and the
        // story says whose. That a naval shipyard was attacked is the agency's own report, and stays the story's.
        assertEquals(
            listOf(
                "United States launched airstrikes on Cuba, targeting drone and missile program",
                "United States launched airstrikes on Cuba, saying it targeted a drone and missile program",
            ),
            listOf(named[18].from, named[18].to),
        )
        assertEquals(
            listOf(
                "The strikes targeted a naval shipyard in Havana and the country's drone and missile program.",
                "The strikes targeted a naval shipyard in Havana, and the administration said they were aimed at a Cuban drone and missile program.",
            ),
            listOf(named[19].from, named[19].to),
        )
        for (c in named.subList(18, 20)) {
            assertTrue(c.to, Regex("saying it targeted|the administration said").containsMatchIn(c.to) && "the country's drone and missile program" !in c.to)
        }
        assertTrue(named[18].to, named[18].to.length <= 90)
        // U-50: what was concluded is the negotiations, substantially; and the edge is the minister's claim, of the
        // sector, in the words the report has him use. He names no market, so the story does not either.
        assertEquals(
            listOf(
                "India-US interim trade deal concluded, giving exporters an edge",
                "India-US trade talks substantially concluded; minister: labour-intensive sector gains edge",
            ),
            listOf(named[13].from, named[13].to),
        )
        assertEquals(
            listOf("India-US interim trade talks substantially concluded", "INCITING INCIDENT India-US interim trade talks substantially concluded"),
            listOf(named[14].to, named[15].to),
        )
        assertEquals(listOf("a competitive edge in the United States market.", "a competitive edge, the minister said."), listOf(named[16].from, named[16].to))
        assertEquals(
            listOf(
                "The deal gives India's labour-intensive exporters a competitive edge in the US market.",
                "India's minister of micro, small and medium enterprises said the deal gives the country's labour-intensive sector a competitive edge.",
            ),
            listOf(named[17].from, named[17].to),
        )
        for (c in named.subList(13, 18)) {
            // No part says the deal is concluded, gives the claim to no one, or names the market or the exporters.
            assertTrue(c.to, "deal concluded" !in c.to && "market" !in c.to && "exporters" !in c.to)
            assertTrue(c.to, "substantially concluded" in c.to || "minister" in c.to)
        }
        assertTrue(named[13].to, named[13].to.length <= 90 && "minister:" in named[13].to)
        // U-48: the mayor is given what he said, the water; the heating is the reports', and was gone already.
        assertEquals(
            listOf(
                "Kyiv's mayor said an infrastructure facility was hit and thousands of households were left without heating as temperatures hovered around zero degrees.",
                "Kyiv's mayor said an infrastructure facility was hit, leaving the city's left bank and part of its right bank without water. " +
                    "Reports said thousands of households in Kyiv had already been without heating in recent days, with temperatures around zero degrees.",
            ),
            listOf(named[11].from, named[11].to),
        )
        assertEquals(
            "An infrastructure facility was hit, leaving the city's left bank and part of its right bank without water. Thousands of households were already without heating.",
            named[12].to,
        )
        // Neither part hides what the strike did, and neither says it took the heating.
        for (c in named.subList(11, 13)) {
            assertTrue(c.to, "without water" in c.to && "already" in c.to && "left without heating" !in c.to && "left without heating" in c.from)
        }
        // U-47, as found: the president keeps what the outlets have him say, and the rest goes to who said it.
        assertEquals(
            listOf(
                "but Zelenskyy said Ukraine was caught off guard and learned of it from social media.",
                "but Zelenskyy said Ukraine was caught off guard. A senior source in Ukraine's presidential office told ABC News that he learned of it from social media.",
            ),
            listOf(named[10].from, named[10].to),
        )
        // U-47: the Commission is no longer given the report's own account; nothing else of that sentence changes.
        assertEquals(
            "The European Commission signaled disapproval. The report said the bill would require the Netherlands and Japan to adopt tougher export controls or face unilateral US restrictions on their equipment.",
            named[8].to,
        )
        assertEquals(named[8].to, named[8].from.replace("disapproval, saying the bill would", "disapproval. The report said the bill would"))
        // And the world line says what the report says, that the president let the bill become law unsigned, not that it is law now.
        assertEquals(
            listOf(
                "US law now restricts China's access to advanced Nvidia AI chips and gives Congress greater oversight of chip export decisions.",
                "A US bill that the president allowed to become law without his signature restricts China's access to advanced Nvidia AI chips and gives Congress greater oversight of chip export decisions.",
            ),
            listOf(named[9].from, named[9].to),
        )
        // U-46: the headline says what the president said he will do, and the summary says that the two reports differ.
        assertEquals(
            listOf("Trump signs executive order banning money transfers to Somalia", "Trump says he will sign order banning money transfers to Somalia"),
            listOf(named[3].from, named[3].to),
        )
        assertEquals(listOf("Trump moves to ban Somalia remittances", "Trump moves to ban money transfers to Somalia"), listOf(named[4].to, named[5].to))
        assertTrue(named[7].to, named[7].to.contains("The reports differ on whether the order has been signed."))
        // No part of it states the signing or the ban as a fact of its own: only as the one outlet's report, or as what the reports differ on.
        for (c in named.subList(3, 8)) {
            assertTrue(c.to, !Regex("\\b(signed|signs|bans)\\b").containsMatchIn(c.to) || "24/7 Wall St. reported" in c.to || "reports differ" in c.to)
        }
        assertEquals(
            listOf(
                "Modi said the deals with the European Union, the United States and Canada connect Indian businesses to markets worth more than USD 60 trillion.",
                "The report said the deals with the European Union, the United States and Canada connect Indian businesses to markets worth more than USD 60 trillion.",
            ),
            listOf(named[1].from, named[1].to),
        )
        // The third only takes the speaker away: its new words are the old ones without "The CDC said".
        assertEquals("The CDC said " + named[2].to, named[2].from)
        assertEquals("U.S. life expectancy remains higher than global average but lower than that of peer countries.", named[2].to)
        val made = named.first()
        assertEquals(listOf("st-1ccd48f370d89522", "summary"), listOf(made.story, made.field))
        assertTrue(made.from, made.from.contains("told the Lok Sabha that Maratha reservation activist") && made.to.contains("told the Lok Sabha on December 22 that Maharashtra's request for Rs 30,221 crore"))
        assertTrue(made.to, made.to.endsWith("Manoj Jarange-Patil began an indefinite hunger strike in Beed on December 19."))
    }
}

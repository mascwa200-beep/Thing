package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.time.Duration
import java.time.Instant

class IngestTest {
    private val clock = MutableClock(Instant.parse("2026-12-12T10:00:00Z"))
    private val config = ConfigLoader.load("staging")
    private val rules = SourceRules.from(config)
    private val tracking = config.strings("pipeline", "tracking_params")

    private fun writer(store: Store) = ArticleWriter(store, rules, tracking, config::licenseFor, clock)

    private fun candidate(url: String, title: String = "Senate passes the national AI safety bill", lead: String? = null) =
        Candidate(url, title, lead, null, "en", "US", Instant.parse("2026-12-12T09:30:00Z"), null, "gdelt")

    private fun gdeltBody(vararg articles: Pair<String, String>) = buildString {
        append("{\"articles\": [")
        append(articles.joinToString(",") { (url, title) ->
            """{"url": "$url", "url_mobile": "", "title": "$title", "seendate": "20261212T093000Z", "socialimage": "", "domain": "x", "language": "English", "sourcecountry": "United States"}"""
        })
        append("]}")
    }

    // PIP-03 / DAT-01 / ARC-05.
    @Test
    fun anArticleIsStoredOnceWhateverAddressItArrivesUnder() {
        migratedStore().use { store ->
            val w = writer(store)
            assertEquals(ArticleWriter.Outcome.STORED, w.write(candidate("https://www.reuters.com/world/ai-bill/?utm_source=x")))
            assertEquals(ArticleWriter.Outcome.DUPLICATE, w.write(candidate("http://reuters.com/world/ai-bill#top")))
            assertEquals(1L, store.long("SELECT COUNT(*) FROM source_article"))
            val row = store.query("SELECT * FROM source_article") {
                listOf(it.getString("id"), it.getString("canonical_url"), it.getString("url"), it.getString("outlet_domain"),
                    it.getString("tier"), it.getString("license"), it.getString("country"), it.getString("published_at"),
                    it.getString("fetched_at"), it.getString("wire_attribution"))
            }.single()
            assertEquals(ArticleWriter.idFor("https://reuters.com/world/ai-bill"), row[0])
            assertEquals(
                listOf("https://reuters.com/world/ai-bill", "https://www.reuters.com/world/ai-bill/?utm_source=x", "reuters.com",
                    "TIER_1", "DISPLAY_LINK_ONLY", "US", "2026-12-12T09:30:00Z", "2026-12-12T10:00:00Z", "Reuters"),
                row.drop(1),
            )
        }
    }

    @Test
    fun opinionAndUnknownOutletsAreMarked() {
        migratedStore().use { store ->
            writer(store).write(candidate("https://nytimes.com/2026/12/12/opinion/the-ai-bill.html"))
            writer(store).write(candidate("https://some-blog.example/ai-bill"))
            val rows = store.query("SELECT outlet_domain, tier, is_opinion FROM source_article ORDER BY outlet_domain") {
                "${it.getString(1)} ${it.getString(2)} ${it.getInt(3)}"
            }
            assertEquals(listOf("nytimes.com TIER_1 1", "some-blog.example TIER_3 0"), rows)
        }
    }

    // F-02: a headline, a link and a short excerpt, never more.
    @Test
    fun aLeadIsCleanedAndCutShort() {
        val long = "<p>Rain in <strong>Porto Alegre</strong> &amp; nearby towns forced evacuations. " + "More words follow here. ".repeat(30) + "</p>"
        val cut = ArticleWriter.excerpt(ArticleWriter.clean(long)!!)
        assertTrue(cut.length <= ArticleWriter.LEAD_CHARS)
        assertTrue(cut, cut.startsWith("Rain in Porto Alegre & nearby towns forced evacuations."))
        assertTrue(cut, cut.endsWith("…"))
        assertFalse(cut.contains("<"))
        assertNull(ArticleWriter.clean("  <br/>  "))
    }

    @Test
    fun aLaterSourceFillsInALeadOnlyWhileTheArticleIsUnclustered() {
        migratedStore().use { store ->
            val w = writer(store)
            w.write(candidate("https://theguardian.com/world/a"))
            w.write(candidate("https://theguardian.com/world/a", lead = "The first lead."))
            assertEquals("The first lead.", store.string("SELECT lead FROM source_article"))
            w.write(candidate("https://theguardian.com/world/b"))
            val b = ArticleWriter.idFor("https://theguardian.com/world/b")
            store.execute("INSERT INTO event_cluster (id, first_seen_at, last_seen_at, created_at, updated_at) VALUES ('c','t','t','t','t')")
            store.execute("INSERT INTO cluster_member (cluster_id, source_article_id, is_independent, rule, joined_at) VALUES ('c', ?, 1, 'SEED', 't')", b)
            w.write(candidate("https://theguardian.com/world/b", lead = "Too late."))
            assertNull(store.string("SELECT lead FROM source_article WHERE id = ?", b))
        }
    }

    @Test
    fun anAddressThatIsNotAWebPageIsRejected() {
        migratedStore().use { store ->
            assertEquals(ArticleWriter.Outcome.REJECTED, writer(store).write(candidate("mailto:desk@example.com")))
            assertEquals(ArticleWriter.Outcome.REJECTED, writer(store).write(candidate("https://example.com/a", title = " <b></b> ")))
        }
    }

    @Test
    fun querySetsBecomeShortOrJoinedRequestsWithStableKeys() {
        val built = GdeltQuery.build(
            mapOf("TECH_AI" to listOf("artificial intelligence", "deepfake", "...", "AI chips"), "LABOR_ECONOMY" to listOf("tariffs")),
            "sourcelang:english", maxPhrases = 2,
        )
        assertEquals(
            listOf(
                "LABOR_ECONOMY" to "tariffs sourcelang:english",
                "TECH_AI" to "(\"artificial intelligence\" OR deepfake) sourcelang:english",
                "TECH_AI" to "\"AI chips\" sourcelang:english",
            ),
            built.map { it.system to it.text },
        )
        assertEquals(built.map { it.key }, GdeltQuery.build(mapOf("TECH_AI" to listOf("artificial intelligence", "deepfake", "AI chips"),
            "LABOR_ECONOMY" to listOf("tariffs")), "sourcelang:english", 2).map { it.key })
        assertEquals(3, built.map { it.key }.toSet().size)
    }

    // The smoke run: a new state file is made and migrated, both sources are tried, and the run says what
    // the file holds. The Guardian is off in staging until its terms are read (F-02), key or no key.
    @Test
    fun theIngestCommandFillsANewStateFileAndSaysWhatItHolds() {
        val db = Files.createTempDirectory("ws-ingest").resolve("state/world-state.db")
        val out = ByteArrayOutputStream()
        val http = FakeTransport { json(200, gdeltBody("https://www.reuters.com/world/fed-holds/" to "Fed holds rates steady - Reuters")) }
        val code = Cli(mapOf("GUARDIAN_API_KEY" to "k"), http, clock, PrintStream(out), PrintStream(ByteArrayOutputStream()), sleep = {})
            .run(arrayOf("ingest", "--env", "staging", "--db", db.toString()))
        val lines = out.toString().lines()
        assertEquals(0, code)
        val job = lines.single { it.startsWith("ingest_gdelt: ") }
        assertTrue(job, job.startsWith("ingest_gdelt: ok") && "requests=20" in job && "stored=1" in job)
        // Every request says how it went, so a slow or refusing GDELT can be read from the run's log.
        assertEquals(20, lines.count { Regex("GDELT [A-Z_]+:[0-9a-f]{10} try 1: 200, \\d+ bytes in \\d+ ms").matches(it) })
        assertTrue(lines.toString(), lines.any { it.startsWith("ingest_guardian: skipped") })
        assertTrue(lines.toString(), "The state file holds 1 article from 1 outlet." in lines)
        assertTrue(lines.toString(), "  reuters.com: Fed holds rates steady - Reuters" in lines)
        Store.open(db).use { assertEquals(1L, it.long("SELECT COUNT(*) FROM source_article")) }
    }

    // SRC-01: GDELT's DOC API, newest first, between two times, politely.
    @Test
    fun gdeltIsAskedForOneWindowNewestFirstAndItsArticlesRead() {
        val calls = ArrayList<HttpCall>()
        val http = FakeTransport { calls += it; json(200, gdeltBody("https://reuters.com/a" to "Fed holds rates steady - Reuters")) }
        val client = GdeltClient(http, Pacer(clock, {}, 5_500), {}, "test-agent")
        val fetch = client.artList("tariffs", Instant.parse("2026-12-12T07:00:00Z"), Instant.parse("2026-12-12T10:00:00Z"), 75)
        fetch as Fetch.Ok
        val url = calls.single().url
        assertTrue(url, url.contains("query=tariffs&mode=ArtList&format=json&sort=DateDesc&maxrecords=75"))
        assertTrue(url, url.contains("startdatetime=20261212070000&enddatetime=20261212100000"))
        assertEquals("test-agent", calls.single().headers["User-Agent"])
        val c = fetch.candidates.single()
        assertEquals(listOf("https://reuters.com/a", "Fed holds rates steady - Reuters", "en", "US", "2026-12-12T09:30:00Z"),
            listOf(c.url, c.title, c.language, c.country, Utc.format(c.publishedAt!!)))
        assertFalse(fetch.capped)
    }

    @Test
    fun aTwoHundredThatIsNotJsonIsAFailureNotAnEmptyAnswer() {
        val client = GdeltClient(FakeTransport { json(200, "Your search contained a phrase that is too short.") }, Pacer(clock, {}, 0), {}, "a")
        val fetch = client.artList("x", clock.instant().minusSeconds(3600), clock.instant(), 75)
        assertTrue(fetch is Fetch.Failed)
        assertTrue((fetch as Fetch.Failed).detail, fetch.detail.contains("too short"))
    }

    @Test
    fun aRateLimitedRequestWaitsAndTriesAgain() {
        val waits = ArrayList<Long>()
        var n = 0
        val http = FakeTransport { if (n++ == 0) json(429, "Please limit requests to one every 5 seconds") else json(200, gdeltBody()) }
        val fetch = GdeltClient(http, Pacer(clock, {}, 0), { waits += it }, "a").artList("x", clock.instant().minusSeconds(60), clock.instant(), 75)
        assertTrue(fetch is Fetch.Ok)
        assertEquals(listOf(GdeltClient.BACKOFF_MS.first()), waits)
    }

    @Test
    fun thePacerKeepsTheGapBetweenRequests() {
        val waits = ArrayList<Long>()
        val pacer = Pacer(clock, { waits += it; clock.advance(Duration.ofMillis(it)) }, 5_500)
        pacer.pace(); pacer.done()
        clock.advance(Duration.ofMillis(2_000))
        pacer.pace(); pacer.done()
        clock.advance(Duration.ofMillis(9_000))
        pacer.pace(); pacer.done()
        assertEquals(listOf(3_500L), waits)
    }

    private fun gdeltJob(http: Transport) = GdeltIngest(http, sleep = {}, userAgent = "test")

    // ARC-05: running ingestion twice over the same answers adds nothing.
    @Test
    fun ingestingTheSameAnswersTwiceAddsNothingAndCursorsMove() {
        val body = gdeltBody("https://reuters.com/a" to "Fed holds rates steady", "https://bbc.co.uk/b" to "Floods displace thousands in Brazil")
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, null)
            val first = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(FakeTransport { json(200, body) }))
            assertEquals(JobStatus.OK, first.status)
            val queries = GdeltQuery.build(config.listsByKey("pipeline", "queries"), "sourcelang:english", 8).size.toLong()
            assertEquals(queries, first.counts["requests"])
            assertEquals(2L, first.counts["stored"])
            assertEquals(2L, store.long("SELECT COUNT(*) FROM source_article"))
            assertEquals(queries, store.long("SELECT COUNT(*) FROM ingest_cursor WHERE covered_until = '2026-12-12T10:00:00Z'"))

            clock.advance(Duration.ofHours(1))
            val second = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(FakeTransport { json(200, body) }))
            assertEquals(null, second.counts["stored"])
            assertEquals(2L, store.long("SELECT COUNT(*) FROM source_article"))
        }
    }

    @Test
    fun aFailedRequestLeavesItsCursorAndOnlyTotalFailureFailsTheJob() {
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, null)
            var n = 0
            val someFail = FakeTransport { if (n++ % 2 == 0) json(400, "bad") else json(200, gdeltBody()) }
            val partial = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(someFail))
            assertEquals(JobStatus.OK, partial.status)
            assertEquals(partial.counts["requests"]!! - partial.counts["failed"]!!, store.long("SELECT COUNT(*) FROM ingest_cursor"))

            val allFail = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(FakeTransport { json(503, "down") }))
            assertEquals(JobStatus.FAILED, allFail.status)
            assertTrue(allFail.error!!, allFail.error!!.contains("Every GDELT request failed"))
        }
    }

    @Test
    fun aRunStopsAskingAtItsRequestBudget() {
        val tight = ConfigLoader.load("staging", layers("staging.json" to """{"environment":"staging","release_tag":"world-state-staging",
            "budget":{"alert_usd_per_day":0,"stop_usd_per_day":0},"pipeline":{"gdelt_max_requests_per_run":3}}"""))
        migratedStore().use { store ->
            val record = JobRunner(store, tight, clock, null).run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(FakeTransport { json(200, gdeltBody()) }))
            assertEquals(3L, record.counts["requests"])
            assertTrue(record.counts["deferred"]!! > 0)
        }
    }

    @Test
    fun theGuardianIsSkippedWhileSwitchedOffOrWithoutAKey() {
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, null)
            val off = runner.run("ingest_guardian", Duration.ofMinutes(5), GuardianIngest(NoNetwork, mapOf("GUARDIAN_API_KEY" to "k"), {}, "a"))
            assertEquals(JobStatus.SKIPPED, off.status)
            val on = ConfigLoader.load("staging", layers("staging.json" to """{"environment":"staging","release_tag":"world-state-staging",
                "budget":{"alert_usd_per_day":0,"stop_usd_per_day":0},"sources":{"guardian":{"enabled":true}}}"""))
            val noKey = JobRunner(store, on, clock, null).run("ingest_guardian", Duration.ofMinutes(5), GuardianIngest(NoNetwork, emptyMap(), {}, "a"))
            assertEquals(JobStatus.SKIPPED, noKey.status)
            assertTrue(noKey.error!!, noKey.error!!.contains("GUARDIAN_API_KEY"))
        }
    }

    private val guardianPage = """
        {"response":{"status":"ok","userTier":"developer","total":3,"pages":1,"currentPage":1,"results":[
          {"type":"article","sectionId":"world","webUrl":"https://www.theguardian.com/world/2026/dec/12/floods","webPublicationDate":"2026-12-12T09:00:00Z","pillarId":"pillar/news","fields":{"headline":"Floods displace thousands","trailText":"Rain in <strong>Porto Alegre</strong>","byline":"Reuters"}},
          {"type":"liveblog","sectionId":"world","webUrl":"https://www.theguardian.com/world/live/x","webPublicationDate":"2026-12-12T09:10:00Z","fields":{"headline":"Live"}},
          {"type":"article","sectionId":"commentisfree","webUrl":"https://www.theguardian.com/commentisfree/2026/dec/12/view","webPublicationDate":"2026-12-12T09:20:00Z","pillarId":"pillar/opinion","fields":{"headline":"A view"}}
        ]}}
    """.trimIndent()

    @Test
    fun theGuardiansArticlesAreReadAndItsOpinionMarked() {
        val calls = ArrayList<HttpCall>()
        val client = GuardianClient(FakeTransport { calls += it; json(200, guardianPage) }, Pacer(clock, {}, 0), "secret-key", "a")
        val fetch = client.since(Instant.parse("2026-12-12T07:00:00Z"), listOf("world", "politics"), 3) as Fetch.Ok
        assertEquals(listOf("Floods displace thousands", "A view"), fetch.candidates.map { it.title })
        assertEquals(listOf(false, true), fetch.candidates.map { it.opinionHint })
        assertEquals("Reuters", fetch.candidates.first().byline)
        val url = calls.single().url
        assertTrue(url, url.contains("section=world%7Cpolitics") && url.contains("show-fields=headline,trailText,byline"))
        assertFalse("the body is never asked for", url.contains("body"))
    }

    @Test
    fun aRefusalNeverQuotesTheKey() {
        val client = GuardianClient(FakeTransport { json(401, """{"message":"Invalid authentication credentials for secret-key"}""") },
            Pacer(clock, {}, 0), "secret-key", "a")
        val fetch = client.since(clock.instant().minusSeconds(3600), emptyList(), 1) as Fetch.Failed
        assertFalse(fetch.detail, fetch.detail.contains("secret-key"))
        assertTrue(fetch.detail, fetch.detail.contains("[redacted]"))
    }
}

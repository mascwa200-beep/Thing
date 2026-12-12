package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.net.URI
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IngestTest {
    private val clock = MutableClock(Instant.parse("2026-12-12T10:00:00Z"))
    private val config = ConfigLoader.load("staging")
    private val rules = SourceRules.from(config)
    private val tracking = config.strings("pipeline", "tracking_params")

    private fun writer(store: Store) = ArticleWriter(store, rules, tracking, config::licenseFor, clock)

    private fun candidate(url: String, title: String = "Senate passes the national AI safety bill", lead: String? = null) =
        Candidate(url, title, lead, null, "en", "US", Instant.parse("2026-12-12T09:30:00Z"), null, "gdelt")

    // A GKG 2.1 row as GDELT writes it: 27 tab-separated columns, the headline and publish time in the
    // extras (column 26), the tone first in column 15.
    private fun gkgLine(
        url: String,
        title: String,
        slot: String = "20261212094500",
        collection: String = "1",
        published: String? = null,
        tone: String = "-2.5,1.2,3.7,4.9,22.1,0,153",
    ): String {
        val f = MutableList(27) { "" }
        f[0] = "$slot-0"
        f[1] = slot
        f[2] = collection
        f[3] = URI(url).host.removePrefix("www.")
        f[4] = url
        f[15] = tone
        f[26] = "<PAGE_TITLE>$title</PAGE_TITLE>" + (published?.let { "<PAGE_PRECISEPUBTIMESTAMP>$it</PAGE_PRECISEPUBTIMESTAMP>" } ?: "")
        return f.joinToString("\t")
    }

    private fun gkgZip(vararg lines: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("gkg.csv"))
            zip.write(lines.joinToString("\n", postfix = "\n").toByteArray())
            zip.closeEntry()
        }
        return bytes.toByteArray()
    }

    private fun md5(bytes: ByteArray) = MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    // `lastupdate.txt` as GDELT writes it, with a translated file listed first: only the English GKG
    // line names the newest file.
    private fun listing(slot: String, zip: ByteArray, size: Int = zip.size, md5: String = md5(zip)) =
        "7110009 24a4663b91a62dc85000687b45f4946b http://data.gdeltproject.org/gdeltv2/$slot.translation.gkg.csv.zip\n" +
            "39743 4d37f2930ac2d80982a53b4f4fe8c064 http://data.gdeltproject.org/gdeltv2/$slot.export.CSV.zip\n" +
            "$size $md5 http://data.gdeltproject.org/gdeltv2/$slot.gkg.csv.zip\n"

    /** A GDELT whose newest GKG file is [newest]; it serves [files] by slot, and anything else is a 404. */
    private fun gdelt(newest: String, files: Map<String, ByteArray>, list: String? = null) = FakeTransport { call ->
        val name = call.url.removePrefix(GdeltFeed.BASE)
        when {
            name == GdeltFeed.LAST_UPDATE -> json(200, list ?: listing(newest, files.getValue(newest)))
            name.endsWith(GdeltFeed.GKG_SUFFIX) ->
                files[name.removeSuffix(GdeltFeed.GKG_SUFFIX)]?.let { HttpAnswer(200, body = it) } ?: json(404, "Not Found")
            else -> json(404, "Not Found")
        }
    }

    private fun fileCalls(http: FakeTransport) = http.calls.map { it.url.removePrefix(GdeltFeed.BASE) }
        .filter { it.endsWith(GdeltFeed.GKG_SUFFIX) }.map { it.removeSuffix(GdeltFeed.GKG_SUFFIX) }

    private fun gdeltJob(http: Transport, sleep: (Long) -> Unit = {}) = GdeltIngest(http, sleep, userAgent = "test")

    private fun cursor(store: Store) = store.string("SELECT covered_until FROM ingest_cursor WHERE source = 'gdelt'")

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

    // Entities decode once, numeric ones included; every kind of space collapses to one.
    @Test
    fun entitiesDecodeOnceAndSpacesCollapse() {
        assertEquals("Storm Darragh – live: £5m &lt;b&gt; & \"more\"",
            ArticleWriter.clean("Storm Darragh&#xA0;&#x2013; live:&nbsp;&#163;5m &amp;lt;b&amp;gt; &amp; &quot;more&quot;"))
        assertEquals("Unknown &bogus; and &#xD800; stay", ArticleWriter.clean("Unknown &bogus; and &#xD800; stay"))
    }

    // DEV-07: an outlet's own name appended to a headline is cut; anything else after a separator stays.
    @Test
    fun aHeadlineLosesTheOutletsNameAndKeepsTheRest() {
        fun h(title: String, domain: String) = ArticleWriter.headline(title, domain)
        assertEquals("Jet2 data breach affects more than 75,000 passengers",
            h("Jet2 data breach affects more than 75,000 passengers | Somerset County Gazette", "somersetcountygazette.co.uk"))
        assertEquals("GCW Officially Added To MyAEW Service",
            h("GCW Officially Added To MyAEW Service | 411MANIA | Wrestling News, WWE &amp; AEW Results", "411mania.com"))
        assertEquals("B.C. appoints interim chair of Human Rights Tribunal as government plans review",
            h("B.C. appoints interim chair of Human Rights Tribunal as government plans review : My North Bay Now", "mynorthbaynow.com"))
        assertEquals("What to see in Pleven, Bulgaria: museums, parks and wine",
            h("What to see in Pleven, Bulgaria: museums, parks and wine | The Singleton Argus", "singletonargus.com.au"))
        assertEquals("What to see in Pleven, Bulgaria: museums, parks and wine",
            h("What to see in Pleven, Bulgaria: museums, parks and wine | The Singleton Argus | Singleton, NSW", "singletonargus.com.au"))
        assertEquals("Fed holds rates steady - what it means for mortgages",
            h("Fed holds rates steady - what it means for mortgages", "reuters.com"))
        assertEquals("UK | Somerset County Gazette", h("UK | Somerset County Gazette", "somersetcountygazette.co.uk"))
        // A longer name holding the domain's is cut at the end of a headline, and nowhere else.
        assertEquals("Jet2 data breach affects more than 75,000 passengers",
            h("Jet2 data breach affects more than 75,000 passengers | Brent & Kilburn Times", "kilburntimes.co.uk"))
        assertEquals("APO Group - Africa Newsroom / Press release | Eritrea: Workshop on Blue Economy Concludes",
            h("APO Group - Africa Newsroom  / Press release | Eritrea: Workshop on Blue Economy Concludes", "africa-newsroom.com"))
        assertEquals("Floods hit Porto Alegre – BBC News", h("Floods hit Porto Alegre &#x2013; BBC News", "bbc.co.uk"))
        assertEquals("Ministers meet in Trieste", h("Ministers meet in Trieste | CEI", "cei.int"))
        // Guards: a segment under four letters is not a part of the name; a longer name is cut only from a
        // label of six letters or more, in at most six words.
        assertEquals("Brussels backs Kyiv | EU", h("Brussels backs Kyiv | EU", "euronews.com"))
        assertEquals("Housing crisis - the stuff of nightmares", h("Housing crisis - the stuff of nightmares", "stuff.co.nz"))
        assertEquals("Crash closes road - Kilburn Times readers share photos of the scene",
            h("Crash closes road - Kilburn Times readers share photos of the scene", "kilburntimes.co.uk"))
        assertEquals("Fed holds rates - ...", ArticleWriter.withoutOutlet("Fed holds rates - ...", ""))
        assertEquals("somersetcountygazette", ArticleWriter.mainLabel("www.somersetcountygazette.co.uk"))
        assertEquals("sky", ArticleWriter.mainLabel("news.sky.com"))
        assertEquals("am1150", ArticleWriter.mainLabel("am1150.ca"))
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

    // §9.2 / DEV-07: keyword groups match headlines by whole words, ignoring case, plurals included, a
    // space or hyphen either way. A group with no phrases matches nothing.
    @Test
    fun keywordGroupsMatchHeadlinesByWholeWords() {
        val m = HeadlineMatcher(
            mapOf(
                "HEALTH_BIOLOGY" to listOf("vaccine", "bird flu", "outbreak"),
                "INFRASTRUCTURE_CITIES" to listOf("high-speed rail"),
                "EMPTY" to listOf("...", " "),
            ),
        )
        assertEquals(listOf("HEALTH_BIOLOGY"), m.systems("Afghan polio VACCINES drive at risk as new ban hits women"))
        assertEquals(listOf("HEALTH_BIOLOGY"), m.systems("Bird-flu found on a second farm"))
        assertEquals(listOf("INFRASTRUCTURE_CITIES"), m.systems("Work starts on high speed rail line"))
        assertEquals(listOf("HEALTH_BIOLOGY", "INFRASTRUCTURE_CITIES"), m.systems("Outbreaks halt high-speed rail works"))
        assertEquals(emptyList<String>(), m.systems("Unvaccinated children are kept at home"))
        assertEquals(emptyList<String>(), m.systems("A vaccinee speaks"))
        assertEquals(emptyList<String>(), m.systems("Antivaccine groups protest"))
        assertFalse(m.matches("Inside Hagley Christmas Trees as new owners take over after 20 years"))
        assertTrue(m.matches("BIRD FLU CONFIRMED IN NORFOLK"))
        assertTrue(HeadlineMatcher(mapOf("X" to listOf("...", ""))).isEmpty)
    }

    // The file list names the newest English GKG file, never the translated one beside it.
    @Test
    fun theFileListNamesTheNewestEnglishFile() {
        val zip = gkgZip(gkgLine("https://a.example/x", "x"))
        assertEquals(
            GdeltFeed.Listed(Instant.parse("2026-12-12T09:45:00Z"), zip.size.toLong(), md5(zip)),
            GdeltFeed.lastUpdate(listing("20261212094500", zip)),
        )
        assertNull(GdeltFeed.lastUpdate("<html>Service Unavailable</html>"))
    }

    // A row as GDELT writes it: the web collection only, the publish time when it is not after the
    // quarter hour GDELT read the page in, the tone first in its column.
    @Test
    fun aFilesRowsAreReadAsGdeltWritesThem() {
        val zip = gkgZip(
            gkgLine("https://www.post-gazette.com/health/iron", "New guidelines will result in more Americans being diagnosed with iron deficiency",
                published = "20261212094100"),
            gkgLine("https://late.example/a", "A publish time after GDELT read the page", published = "20261212101500", tone = "x"),
            gkgLine("https://jstor.example/b", "A citation, not a web page", collection = "2"),
            gkgLine("https://untitled.example/c", ""),
            "too\tfew\tcolumns",
        )
        val http = gdelt("20261212094500", mapOf("20261212094500" to zip))
        val read = GdeltFeed(http, Pacer(clock, {}, 0), {}, "test-agent").read(Instant.parse("2026-12-12T09:45:00Z")) as GdeltFeed.Read.Ok
        assertEquals(listOf("https://www.post-gazette.com/health/iron", "https://late.example/a"), read.rows.map { it.url })
        assertEquals(listOf(Instant.parse("2026-12-12T09:41:00Z"), null), read.rows.map { it.published })
        assertEquals(Instant.parse("2026-12-12T09:45:00Z"), read.rows[1].seen)
        assertEquals(listOf(-2.5, null), read.rows.map { it.tone })
        assertEquals(listOf(1, 1, 1), listOf(read.malformed, read.notWeb, read.untitled))
        assertEquals("test-agent", http.calls.single().headers["User-Agent"])

        val junk = GdeltFeed(gdelt("20261212094500", mapOf("20261212094500" to gkgZip("<html>Service Unavailable</html>"))), Pacer(clock, {}, 0), {}, "a")
            .read(Instant.parse("2026-12-12T09:45:00Z"))
        assertTrue(junk.toString(), junk is GdeltFeed.Read.Failed && "holds no well-formed row" in junk.detail)
    }

    @Test
    fun aRefusedRequestWaitsAndTriesAgain() {
        val waits = ArrayList<Long>()
        var n = 0
        val zip = gkgZip(gkgLine("https://a.example/x", "x"))
        val http = FakeTransport { if (n++ == 0) json(429, "Please limit requests to one every 5 seconds") else json(200, listing("20261212094500", zip)) }
        val newest = GdeltFeed(http, Pacer(clock, {}, 0), { waits += it }, "a").newest()
        assertTrue(newest.toString(), newest is GdeltFeed.Newest.Ok)
        assertEquals(listOf(GdeltFeed.BACKOFF_MS.first()), waits)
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

    // DEV-07: a first run reads the last three hours of files, oldest first, and keeps the articles whose
    // headline matches a keyword group.
    @Test
    fun theFirstRunReadsTheLastThreeHoursOldestFirstAndKeepsMatchingHeadlines() {
        val newest = gkgZip(
            gkgLine("https://www.thebrunswicknews.com/news/national/zelenskyy-ceasefire",
                "Zelenskyy invites Trump to Ukraine amid push for holiday ceasefire", published = "20261212093100"),
            gkgLine("https://www.stourbridgenews.co.uk/news/hagley", "Inside Hagley Christmas Trees as new owners take over after 20 years"),
        )
        val older = gkgZip(
            gkgLine("https://www.bluemountainsgazette.com.au/story/heatwave", "One state bearing the brunt of nationwide heatwave | Blue Mountains Gazette",
                slot = "20261212070000", tone = "3.25,4,0.75,4.75,18,0,140"),
        )
        val http = gdelt("20261212094500", mapOf("20261212094500" to newest, "20261212070000" to older))
        migratedStore().use { store ->
            val record = JobRunner(store, config, clock, null).run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(http))
            assertEquals(record.error, JobStatus.OK, record.status)
            val twelve = (0L until 12L).map { GdeltFeed.stamp(Instant.parse("2026-12-12T07:00:00Z").plus(GdeltFeed.SLOT.multipliedBy(it))) }
            assertEquals(twelve, fileCalls(http))
            assertEquals(mapOf("files" to 2L, "matched" to 2L, "missing" to 10L, "rows" to 3L, "stored" to 2L), record.counts)
            val rows = store.query("SELECT outlet_domain, title, published_at, tone, language FROM source_article ORDER BY published_at") {
                listOf(it.getString(1), it.getString(2), it.getString(3), it.doubleOrNull("tone"), it.getString(5))
            }
            assertEquals(
                listOf(
                    listOf("bluemountainsgazette.com.au", "One state bearing the brunt of nationwide heatwave", "2026-12-12T07:00:00Z", 3.25, "en"),
                    listOf("thebrunswicknews.com", "Zelenskyy invites Trump to Ukraine amid push for holiday ceasefire", "2026-12-12T09:31:00Z", -2.5, "en"),
                ),
                rows,
            )
            assertEquals("2026-12-12T09:45:00Z", cursor(store))
        }
    }

    // ARC-05: a re-run reads only the files published since, and stores nothing twice.
    @Test
    fun aRerunReadsOnlyNewFilesAndStoresNothingTwice() {
        val line = gkgLine("https://www.geo.tv/latest/polio", "Afghan polio vaccine drive at risk as new ban hits women")
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, null)
            runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(gdelt("20261212094500", mapOf("20261212094500" to gkgZip(line)))))
            assertEquals(1L, store.long("SELECT COUNT(*) FROM source_article"))

            val same = gdelt("20261212094500", mapOf("20261212094500" to gkgZip(line)))
            val again = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(same))
            assertEquals(JobStatus.OK, again.status)
            assertEquals(emptyList<String>(), fileCalls(same))
            assertEquals(emptyMap<String, Long>(), again.counts)

            clock.advance(Duration.ofMinutes(15))
            val next = gdelt("20261212100000", mapOf("20261212100000" to gkgZip(line.replace("20261212094500", "20261212100000"))))
            val later = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(next))
            assertEquals(listOf("20261212100000"), fileCalls(next))
            assertEquals(1L, later.counts["duplicate"])
            assertEquals(1L, store.long("SELECT COUNT(*) FROM source_article"))
            assertEquals("2026-12-12T10:00:00Z", cursor(store))
        }
    }

    // A long outage is caught up a few files a run, and never from further back than max_backfill_hours.
    @Test
    fun catchUpStartsADayBackAndReadsAtMostTheFilesARunAllows() {
        assertEquals(12, config.intOr(0, "pipeline", "gdelt_max_files_per_run"))
        val three = ConfigLoader.load("staging", layers("staging.json" to """{"environment":"staging","release_tag":"world-state-staging",
            "budget":{"alert_usd_per_day":0,"stop_usd_per_day":0},"pipeline":{"gdelt_max_files_per_run":3}}"""))
        migratedStore().use { store ->
            Cursors(store, clock).set("gdelt", GdeltIngest.CURSOR, Instant.parse("2026-12-10T09:45:00Z"))
            val http = gdelt("20261212094500", mapOf("20261212094500" to gkgZip(gkgLine("https://a.example/x", "Nothing to see"))))
            val record = JobRunner(store, three, clock, null).run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(http))
            assertEquals(listOf("20261211100000", "20261211101500", "20261211103000"), fileCalls(http))
            assertEquals(mapOf("deferred" to 93L, "missing" to 3L), record.counts)
            assertEquals("2026-12-11T10:30:00Z", cursor(store))
        }
    }

    // The newest file is checked against the size and MD5 the list gives for it.
    @Test
    fun theNewestFileMustMatchItsListing() {
        val zip = gkgZip(gkgLine("https://www.geo.tv/latest/polio", "Afghan polio vaccine drive at risk as new ban hits women"))
        for ((list, says) in listOf(
            listing("20261212094500", zip, md5 = "0".repeat(32)) to "does not match the MD5",
            listing("20261212094500", zip, size = zip.size + 1) to "the file list says",
        )) {
            migratedStore().use { store ->
                Cursors(store, clock).set("gdelt", GdeltIngest.CURSOR, Instant.parse("2026-12-12T09:30:00Z"))
                val http = gdelt("20261212094500", mapOf("20261212094500" to zip), list = list)
                val record = JobRunner(store, config, clock, null).run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(http))
                assertEquals(JobStatus.FAILED, record.status)
                assertTrue(record.error!!, record.error!!.contains(says))
                assertEquals("2026-12-12T09:30:00Z", cursor(store))
                assertEquals(0L, store.long("SELECT COUNT(*) FROM source_article"))
            }
        }
    }

    // A quarter hour GDELT skipped is passed; a file that fails stops the run there, for the next run.
    @Test
    fun aSkippedQuarterHourIsPassedButAFailedFileStopsTheRun() {
        val waits = ArrayList<Long>()
        val zip = gkgZip(gkgLine("https://a.example/x", "Nothing to see"))
        val http = FakeTransport { call ->
            when (call.url.removePrefix(GdeltFeed.BASE)) {
                GdeltFeed.LAST_UPDATE -> json(200, listing("20261212094500", zip))
                "20261212090000.gkg.csv.zip" -> json(404, "Not Found")
                "20261212091500.gkg.csv.zip" -> json(503, "Service Unavailable")
                else -> HttpAnswer(200, body = zip)
            }
        }
        migratedStore().use { store ->
            Cursors(store, clock).set("gdelt", GdeltIngest.CURSOR, Instant.parse("2026-12-12T08:45:00Z"))
            val record = JobRunner(store, config, clock, null).run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(http) { waits += it })
            assertEquals(JobStatus.OK, record.status)
            assertEquals(mapOf("deferred" to 2L, "failed" to 1L, "missing" to 1L), record.counts)
            assertEquals(listOf("20261212090000", "20261212091500", "20261212091500", "20261212091500"), fileCalls(http))
            assertEquals(GdeltFeed.BACKOFF_MS, waits.filter { it >= GdeltFeed.BACKOFF_MS.first() })
            // Politeness (SRC-01): every file request waits at least GDELT's five seconds after the last.
            val paced = waits.filter { it < GdeltFeed.BACKOFF_MS.first() }
            assertEquals(fileCalls(http).size, paced.size)
            assertTrue(paced.toString(), paced.all { it >= 5_000 })
            assertEquals("2026-12-12T09:00:00Z", cursor(store))
        }
    }

    @Test
    fun whenNothingWorksTheJobFails() {
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, null)
            val noList = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(FakeTransport { json(503, "down") }))
            assertEquals(JobStatus.FAILED, noList.status)
            assertTrue(noList.error!!, noList.error!!.contains("file list answered 503"))

            Cursors(store, clock).set("gdelt", GdeltIngest.CURSOR, Instant.parse("2026-12-12T09:15:00Z"))
            val zip = gkgZip(gkgLine("https://a.example/x", "x"))
            val notAZip = FakeTransport {
                if (it.url.endsWith(GdeltFeed.LAST_UPDATE)) json(200, listing("20261212094500", zip)) else json(200, "<html>Not a zip</html>")
            }
            val broken = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(notAZip))
            assertEquals(JobStatus.FAILED, broken.status)
            assertTrue(broken.error!!, broken.error!!.contains("Every GDELT file failed") && broken.error!!.contains("could not be read"))
            assertEquals("2026-12-12T09:15:00Z", cursor(store))
        }
    }

    // The list can name the newest file a moment before it is served: that file is left for the next
    // run, without a failure, and passed once a later file is listed.
    @Test
    fun theNewestFileCanBeListedBeforeItIsServed() {
        val zip = gkgZip(gkgLine("https://www.geo.tv/latest/polio", "Afghan polio vaccine drive at risk as new ban hits women"))
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, null)
            Cursors(store, clock).set("gdelt", GdeltIngest.CURSOR, Instant.parse("2026-12-12T09:30:00Z"))
            val early = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(gdelt("20261212094500", emptyMap(), list = listing("20261212094500", zip))))
            assertEquals(early.error, JobStatus.OK, early.status)
            assertEquals(mapOf("pending" to 1L), early.counts)
            assertEquals("2026-12-12T09:30:00Z", cursor(store))

            val served = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(gdelt("20261212094500", mapOf("20261212094500" to zip))))
            assertEquals(1L, served.counts["stored"])
            assertEquals("2026-12-12T09:45:00Z", cursor(store))

            Cursors(store, clock).set("gdelt", GdeltIngest.CURSOR, Instant.parse("2026-12-12T09:30:00Z"))
            clock.advance(Duration.ofMinutes(15))
            val never = runner.run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(gdelt("20261212100000", mapOf("20261212100000" to zip))))
            assertEquals(mapOf("duplicate" to 1L, "files" to 1L, "matched" to 1L, "missing" to 1L, "rows" to 1L), never.counts)
            assertEquals("2026-12-12T10:00:00Z", cursor(store))
        }
    }

    // ARC-05: a file's articles and the cursor's move land together or not at all.
    @Test
    fun aFileThatFailsHalfwayLeavesNoArticlesAndNoCursorMove() {
        val zip = gkgZip(
            gkgLine("https://a.example/heatwave", "One state bearing the brunt of nationwide heatwave"),
            gkgLine("https://b.example/boom", "Holiday ceasefire boom"),
        )
        migratedStore().use { store ->
            store.script(listOf("CREATE TRIGGER boom BEFORE INSERT ON source_article WHEN NEW.title LIKE '%boom%' BEGIN SELECT RAISE(ABORT, 'boom'); END"))
            Cursors(store, clock).set("gdelt", GdeltIngest.CURSOR, Instant.parse("2026-12-12T09:30:00Z"))
            val http = gdelt("20261212094500", mapOf("20261212094500" to zip))
            val record = JobRunner(store, config, clock, null).run("ingest_gdelt", Duration.ofMinutes(5), gdeltJob(http))
            assertEquals(JobStatus.FAILED, record.status)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM source_article"))
            assertEquals("2026-12-12T09:30:00Z", cursor(store))
        }
    }

    // The smoke run: a new state file is made and migrated, both sources are tried, and the run says what
    // the file holds. The Guardian is off in staging until its terms are read (F-02), key or no key.
    @Test
    fun theIngestCommandFillsANewStateFileAndSaysWhatItHolds() {
        val db = Files.createTempDirectory("ws-ingest").resolve("state/world-state.db")
        val out = ByteArrayOutputStream()
        val zip = gkgZip(gkgLine("https://www.reuters.com/world/fed-holds/", "Fed holds interest rates steady - Reuters"))
        val http = gdelt("20261212094500", mapOf("20261212094500" to zip))
        val code = Cli(mapOf("GUARDIAN_API_KEY" to "k"), http, clock, PrintStream(out), PrintStream(ByteArrayOutputStream()), sleep = {})
            .run(arrayOf("ingest", "--env", "staging", "--db", db.toString()))
        val lines = out.toString().lines()
        assertEquals(0, code)
        val job = lines.single { it.startsWith("ingest_gdelt: ") }
        assertTrue(job, job.startsWith("ingest_gdelt: ok") && "files=1" in job && "missing=11" in job && "stored=1" in job)
        // Every file and every try says how it went, so a slow or refusing GDELT can be read from the log.
        assertTrue(lines.toString(), "GDELT 20261212094500: 1 row read, 1 matched, 1 new" in lines)
        assertEquals(13, lines.count { Regex("GDELT (file list|\\d{14}\\.gkg\\.csv\\.zip) try 1: (200|404), \\d+ bytes in \\d+ ms").matches(it) })
        assertTrue(lines.toString(), lines.any { it.startsWith("ingest_guardian: skipped") })
        assertTrue(lines.toString(), "The state file holds 1 article from 1 outlet." in lines)
        assertTrue(lines.toString(), "  reuters.com: Fed holds interest rates steady" in lines)
        Store.open(db).use { assertEquals(1L, it.long("SELECT COUNT(*) FROM source_article")) }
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

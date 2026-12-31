package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.CLUSTERS_NAME
import dev.mascwa.worldstate.payload.STORIES_NAME
import dev.mascwa.worldstate.payload.TICKER_NAME
import dev.mascwa.worldstate.payload.FLAGS_NAME
import dev.mascwa.worldstate.payload.MANIFEST_NAME
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

// The `run` command: read the state, work, save the state, then publish (PLAN.md "State").
class RunTest {
    private val clock = MutableClock(Instant.parse("2026-12-12T10:00:00Z"))
    private val github = FakeGitHub()
    private val token = "gh-" + "test-token-0002"
    private val env = mapOf(
        "GITHUB_TOKEN" to token,
        "GITHUB_REPOSITORY" to github.repository,
        "GITHUB_SHA" to "0123456789abcdef0123",
        "GITHUB_RUN_NUMBER" to "7",
    )
    private val data = "world-state-staging-data"
    private val payloads = "world-state-staging"

    /** GDELT for the run in hand; NoNetwork until a test says otherwise, so a stopped run cannot reach it. */
    private var gdelt: Transport = NoNetwork
    /** OpenRouter for the run in hand; NoNetwork until a test says otherwise. No run reaches it without a key. */
    private var openrouter: Transport = NoNetwork
    /** The outlets' own pages for the run in hand; NoNetwork until a test says otherwise. Only the story job reads them. */
    private var pages: Transport = NoNetwork
    /**
     * Where the pages of the bench's cases are (DEV-57). A staging run with a key asks for six cases' pages; none of
     * them answers here, so no case is put to a judge and no run's count of model requests is moved by the bench.
     */
    private val benchHosts = JudgeBench.bundled().flatMap { it.sources }.mapNotNull { runCatching { java.net.URI(it.url).host }.getOrNull() }.toSet()
    private val net = Transport { call ->
        when {
            call.url.startsWith(GdeltFeed.BASE) -> gdelt.send(call)
            call.url.startsWith("https://openrouter.ai/") -> openrouter.send(call)
            call.url.startsWith("https://www.reuters.com/") || call.url.startsWith("https://www.cnbc.com/") -> pages.send(call)
            runCatching { java.net.URI(call.url).host }.getOrNull() in benchHosts -> HttpAnswer(404)
            else -> github.net.send(call)
        }
    }
    private var err = ""

    private fun run(environment: Map<String, String> = env, profile: String = "staging"): Pair<Int, List<String>> {
        val out = ByteArrayOutputStream()
        val errors = ByteArrayOutputStream()
        val code = Cli(environment, net, clock, PrintStream(out), PrintStream(errors), sleep = {})
            // A work directory that does not exist yet, as `build/run` does not on a fresh runner.
            .run(arrayOf("run", "--env", profile, "--work", Files.createTempDirectory("ws-run").resolve("build/run").toString()))
        err = errors.toString()
        return code to out.toString().lines()
    }

    private fun payload(name: String): JsonObject =
        Json.parseToJsonElement(github.asset(payloads, name).bytes.toString(Charsets.UTF_8)).jsonObject

    /** The state file as the last run saved it. */
    private fun <T> saved(block: (Store) -> T): T {
        val db = Files.createTempDirectory("ws-saved").resolve("worldstate.db")
        Files.write(db, StateCarrier.gunzip(github.asset(data, StateCarrier.STATE).bytes))
        return Store.open(db).use(block)
    }

    private val fed = gkgLine("https://www.reuters.com/world/fed-holds/", "Fed holds interest rates steady - Reuters")
    private val fedAgain = gkgLine("https://www.cnbc.com/2026/12/12/fed-holds.html", "Fed holds interest rates steady")
    private val firstFile = gkgZip(fed, fedAgain)

    private fun firstRun(): List<String> {
        gdelt = gdelt("20261212094500", mapOf("20261212094500" to firstFile))
        val (code, lines) = run()
        assertEquals(err, 0, code)
        return lines
    }

    // The app fetches the large clusters payload again only when the manifest's time differs from its copy's.
    @Test
    fun everyPayloadOfARunCarriesTheRunsOneTime() {
        // A clock that moves on at every reading, as a real run's does across its minutes of work.
        clock.tick = Duration.ofSeconds(1)
        firstRun()
        val stamp = payload(MANIFEST_NAME)["generated_at"]!!.jsonPrimitive.content
        assertEquals(stamp, payload(CLUSTERS_NAME)["generated_at"]!!.jsonPrimitive.content)
        assertEquals(stamp, payload(FLAGS_NAME)["generated_at"]!!.jsonPrimitive.content)
    }

    // U-13: production merges clusters that report one event, under the first merge prompt, six batches a run, now
    // that the lead-up guard is in (DEV-20). It still runs no golden set: its requests are for stories. This runner
    // has no embedding model, so the merge job runs, finds no pair to ask about and merges nothing.
    @Test
    fun aProductionRunMergesClustersAndRunsNoGoldenSet() {
        val production = ConfigLoader.load("production")
        assertTrue(MergeRules.enabled(production))
        assertEquals(6, MergeRules.from(production).requestsPerRun)
        gdelt = gdelt("20261212094500", mapOf("20261212094500" to firstFile))
        val (code, _) = run(profile = "production")
        assertEquals(err, 0, code)
        val manifest = Json.parseToJsonElement(github.asset("world-state", MANIFEST_NAME).bytes.toString(Charsets.UTF_8)).jsonObject
        val jobs = manifest["jobs"]!!.jsonArray.map { it.jsonObject }.associateBy { it["name"]!!.jsonPrimitive.content }
        // Golden sets run on staging only.
        for (job in listOf("golden_gate", "golden_merge", "golden_story")) assertEquals(job, "skipped", jobs.getValue(job)["status"]!!.jsonPrimitive.content)
        // U-31: production reads sources in other languages. Its profile switches the job on, and here it is
        // skipped only because this run has no key to put a headline into English with.
        assertTrue(TranslatedIngest.enabled(production))
        assertEquals("skipped", jobs.getValue("ingest_gdelt_translated")["status"]!!.jsonPrimitive.content)
        assertTrue(jobs.getValue("ingest_gdelt_translated").toString(), jobs.getValue("ingest_gdelt_translated").toString().contains("OPENROUTER_API_KEY is not set"))
        assertTrue(jobs.getValue("ingest_gdelt_translated").toString(), !jobs.getValue("ingest_gdelt_translated").toString().contains("sources.gdelt.translated"))
        for (job in listOf("cluster", "merge")) assertEquals(job, "ok", jobs.getValue(job)["status"]!!.jsonPrimitive.content)
        assertEquals("""{"pairs_waiting":0}""", jobs.getValue("merge")["counts"].toString())
        val db = Files.createTempDirectory("ws-saved").resolve("worldstate.db")
        Files.write(db, StateCarrier.gunzip(github.asset("world-state-data", StateCarrier.STATE).bytes))
        Store.open(db).use { store ->
            assertEquals(Migrations.LATEST, Migrations.version(store))
            assertEquals(1L, store.long("SELECT COUNT(*) FROM event_cluster"))
            for (table in listOf("cluster_pair", "cluster_search", "cluster_merge", "cluster_merge_member")) {
                assertEquals(table, 0L, store.long("SELECT COUNT(*) FROM $table"))
            }
        }
    }

    @Test
    fun aFirstRunStartsAStateFileAndSavesItBeforeItPublishes() {
        val lines = firstRun()
        assertTrue(lines.toString(), "State: $data holds no state file, so this run starts a new one." in lines)
        assertEquals(listOf("worldstate-2026-12-12.db.gz", StateCarrier.STATE), github.names(data))
        assertEquals(listOf(CLUSTERS_NAME, FLAGS_NAME, MANIFEST_NAME, STORIES_NAME, TICKER_NAME), github.names(payloads))
        // Saved first, published after: no payload goes up until the state file is whole on its release.
        val lastState = github.log.indexOfLast { it.startsWith("rename $data/") }
        val firstPayload = github.log.indexOfFirst { it.startsWith("upload $payloads/") }
        assertTrue(github.log.toString(), lastState in 0 until firstPayload)
        assertTrue(github.log.last(), github.log.last().endsWith("-> $MANIFEST_NAME"))

        val manifest = payload(MANIFEST_NAME)
        // The console's view of the pipeline rides in the manifest; staging's ceiling is 400 requests a day.
        assertEquals(400, manifest["pipeline"]!!.jsonObject["models"]!!.jsonObject["ceiling"]!!.jsonPrimitive.int)
        assertEquals(listOf(FLAGS_NAME, CLUSTERS_NAME, STORIES_NAME, TICKER_NAME), manifest["payloads"]!!.jsonArray.map { it.jsonPrimitive.content })
        val state = manifest["state"]!!.jsonObject
        assertEquals(data, state["release_tag"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, state["restored_from"])
        assertEquals(2, state["articles"]!!.jsonPrimitive.int)
        assertEquals(1, state["clusters"]!!.jsonPrimitive.int)
        assertEquals(Migrations.LATEST, state["schema_version"]!!.jsonPrimitive.int)
        assertEquals("worldstate-2026-12-12.db.gz", state["snapshot"]!!.jsonPrimitive.content)
        assertEquals(github.asset(data, StateCarrier.STATE).bytes.size, state["saved_bytes"]!!.jsonPrimitive.int)
        val jobs = manifest["jobs"]!!.jsonArray.map { it.jsonObject }.associateBy { it["name"]!!.jsonPrimitive.content }
        assertEquals(
            setOf("ingest_gdelt", "ingest_guardian", "ingest_gdelt_translated", "embed", "cluster", "merge", "gate", "story", "speaker_repair", "fold", "speaker_screen", "speaker_redraft", "lines_screen", "lines_mend", "judge_bench", "golden_gate", "golden_merge", "golden_story", "retention_cleanup"),
            jobs.keys,
        )
        // No OPENROUTER_API_KEY here, so the gate says so and sends nothing (the fake network would fail it).
        assertEquals("skipped", jobs.getValue("gate")["status"]!!.jsonPrimitive.content)
        assertEquals("skipped", jobs.getValue("story")["status"]!!.jsonPrimitive.content)
        assertEquals("ok", jobs.getValue("ingest_gdelt")["status"]!!.jsonPrimitive.content)
        assertEquals(2, jobs.getValue("ingest_gdelt")["counts"]!!.jsonObject["stored"]!!.jsonPrimitive.int)
        assertEquals("skipped", jobs.getValue("embed")["status"]!!.jsonPrimitive.content)
        assertEquals("ok", jobs.getValue("retention_cleanup")["status"]!!.jsonPrimitive.content)

        // The two copies are one event, shown under the headline they share, outlet names cut.
        val clusters = payload(CLUSTERS_NAME)
        val event = clusters["clusters"]!!.jsonArray.single().jsonObject
        assertEquals("Fed holds interest rates steady", event["headline"]!!.jsonPrimitive.content)
        assertEquals(listOf("seed", "copy"), event["members"]!!.jsonArray.map { it.jsonObject["rule"]!!.jsonPrimitive.content })
        assertEquals(1, event["independent"]!!.jsonPrimitive.int)
        assertEquals("Articles found through the GDELT Project (gdeltproject.org).", clusters["attribution"]!!.jsonArray.single().jsonPrimitive.content)

        // Nothing the run saved or published carries the token.
        val everything = github.releases.values.flatMap { r -> r.assets.map { StateCarrier.run { if (it.name.endsWith(".gz")) gunzip(it.bytes) else it.bytes } } }
        assertFalse(everything.any { it.toString(Charsets.ISO_8859_1).contains(token) })
    }

    @Test
    fun theNextRunCarriesOnFromTheSavedState() {
        firstRun()
        clock.advance(Duration.ofHours(1))
        val bird = gkgZip(gkgLine("https://www.bbc.co.uk/news/bird-flu", "Bird flu confirmed in Norfolk", slot = "20261212104500"))
        val feed = gdelt("20261212104500", mapOf("20261212094500" to firstFile, "20261212104500" to bird))
        gdelt = feed
        val (code, lines) = run()
        assertEquals(err, 0, code)
        val read = lines.single { it.startsWith("State: read ") }
        assertTrue(read, read.startsWith("State: read ${StateCarrier.STATE} (") && read.endsWith(" bytes) from $data."))
        // The cursor came with the state: the 09:45 file is not read again.
        val files = (feed as FakeTransport).calls.map { it.url }.filter { it.endsWith(GdeltFeed.GKG_SUFFIX) }
        assertEquals(4, files.size)
        assertFalse(files.toString(), files.any { "20261212094500" in it })
        assertTrue(lines.toString(), "retention_cleanup: not due; it runs once a day." in lines)
        assertEquals(3L, saved { it.long("SELECT COUNT(*) FROM source_article") })
        assertEquals(listOf("worldstate-2026-12-12.db.gz", StateCarrier.STATE), github.names(data))
        val state = payload(MANIFEST_NAME)["state"]!!.jsonObject
        assertEquals(StateCarrier.STATE, state["restored_from"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, state["snapshot"])
        assertEquals(3, state["articles"]!!.jsonPrimitive.int)
    }

    // DEV-16: on 2026-12-16 production's one model answered nothing through two runs, and both read OK. A model job
    // that gets no answer leaves its work for the next run and does not fail, and the catalogue still listed the
    // model. So the run says what its own requests came to, and none answered is a finding that degrades it.
    @Test
    fun aRunInWhichNoModelAnswersSaysSoAndReadsDegraded() {
        firstRun()
        // Two hours on, the first run's cluster has settled and is due for the gate.
        clock.advance(Duration.ofHours(2))
        gdelt = gdelt("20261212114500", emptyMap())
        val down = FakeTransport { HttpAnswer(503, body = "{\"error\":{\"message\":\"no instances\"}}".toByteArray()) }
        openrouter = down
        val key = listOf("sk", "or", "v1", "a1b2c3d4e5f60718".repeat(4)).joinToString("-")
        val (code, lines) = run(env + ("OPENROUTER_API_KEY" to key))
        assertEquals(err, 0, code)
        val sent = saved { it.long("SELECT COUNT(*) FROM model_call") }
        assertTrue("the gate asked: $lines", sent > 0)
        assertEquals(0L, saved { it.long("SELECT COUNT(*) FROM model_call WHERE outcome = 'ANSWERED'") })
        val probe = payload(MANIFEST_NAME)["probes"]!!.jsonArray.map { it.jsonObject }.single { it["name"]!!.jsonPrimitive.content == ModelAnswers.NAME }
        assertEquals("This run sent $sent model requests and none was answered, so it gated nothing and wrote nothing.", probe["detail"]!!.jsonPrimitive.content)
        assertTrue(lines.toString(), lines.any { it.startsWith("probe: unreachable ${ModelAnswers.NAME}: This run sent $sent model requests") })
        assertTrue(lines.toString(), lines.any { it.startsWith("World State staging: DEGRADED, ") })
        // A run that asks no model says nothing about them: the first run had no key.
        assertTrue(lines.none { "no key" in it && ModelAnswers.NAME in it })
    }

    // U-18: a run gives the story job the minutes the owner's file names, and the job's record says how many. The
    // first run's cluster is given a pass of the deployed gate in the saved state, as a run of the gate would have
    // left it, so that the story job has work. The outlets' pages are not found and no model answers, so it writes
    // nothing and still reports.
    // Until 2026-12-19 a provider's refusal was kept with the account it named, and the state file is published.
    // The first run that finds such a note cleans it, on a day when the daily clean-up is not due, and the file it
    // saves no longer holds the id anywhere.
    @Test
    fun aRunTakesAnAccountOutOfTheNotesItFinds() {
        firstRun()
        val account = listOf("user_", "3Fx9Qa", "Zk81Lm", "P0tYv2", "Gh7").joinToString("")
        val db = Files.createTempDirectory("ws-notes").resolve("worldstate.db")
        Files.write(db, StateCarrier.gunzip(github.asset(data, StateCarrier.STATE).bytes))
        Store.open(db).use { store ->
            store.execute(
                "INSERT INTO model_call (at, job, prompt, model, http_status, outcome, cost_usd, note) VALUES (?, 'story', 'prompt.story.v3', 'm:free', 400, 'REFUSED', 0, ?)",
                Utc.format(Instant.now(clock)), "{\"error\":{\"message\":\"Provider returned error\"},\"user_id\":\"$account\"}",
            )
        }
        github.releases.getValue(data).assets.removeIf { it.name == StateCarrier.STATE }
        github.put(data, StateCarrier.STATE, StateCarrier.gzip(Files.readAllBytes(db)))
        assertTrue("the fixture holds the id", account in String(StateCarrier.gunzip(github.asset(data, StateCarrier.STATE).bytes), Charsets.ISO_8859_1))
        clock.advance(Duration.ofHours(1))
        gdelt = gdelt("20261212104500", emptyMap())
        val (code, lines) = run()
        assertEquals(err, 0, code)
        assertTrue(lines.toString(), "model notes: 1 named an account and were cleaned." in lines)
        assertTrue(lines.toString(), "retention_cleanup: not due; it runs once a day." in lines)
        assertEquals(listOf("{\"error\":{\"message\":\"Provider returned error\"},\"user_id\":\"[removed]\"}"), saved { it.query("SELECT note FROM model_call WHERE outcome = 'REFUSED'") { r -> r.getString(1) } })
        val bytes = String(StateCarrier.gunzip(github.asset(data, StateCarrier.STATE).bytes), Charsets.ISO_8859_1)
        assertFalse("the saved file holds no part of it", account in bytes || "3Fx9Qa" in bytes)
        // A run that finds nothing says nothing.
        clock.advance(Duration.ofHours(1))
        gdelt = gdelt("20261212114500", emptyMap())
        assertTrue(run().second.none { it.startsWith("model notes:") })
    }

    @Test
    fun aRunGivesTheStoryJobTheOwnersMinutes() {
        firstRun()
        val staging = ConfigLoader.load("staging")
        val db = Files.createTempDirectory("ws-passed").resolve("worldstate.db")
        Files.write(db, StateCarrier.gunzip(github.asset(data, StateCarrier.STATE).bytes))
        Store.open(db).use { store ->
            store.execute(
                "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                    "SELECT id, ?, (SELECT COUNT(*) FROM cluster_member WHERE cluster_id = event_cluster.id), 1, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, ?, 'm:free' " +
                    "FROM event_cluster",
                Utc.format(Instant.now(clock)), GateJob.prompt(staging).name,
            )
        }
        github.releases.getValue(data).assets.removeIf { it.name == StateCarrier.STATE }
        github.put(data, StateCarrier.STATE, StateCarrier.gzip(Files.readAllBytes(db)))
        clock.advance(Duration.ofHours(2))
        gdelt = gdelt("20261212114500", emptyMap())
        openrouter = FakeTransport { HttpAnswer(503, body = "{\"error\":{\"message\":\"no instances\"}}".toByteArray()) }
        pages = FakeTransport { HttpAnswer(404) }
        val key = listOf("sk", "or", "v1", "a1b2c3d4e5f60718".repeat(4)).joinToString("-")
        val (code, lines) = run(env + ("OPENROUTER_API_KEY" to key))
        assertEquals(err, 0, code)
        val story = payload(MANIFEST_NAME)["jobs"]!!.jsonArray.map { it.jsonObject }.single { it["name"]!!.jsonPrimitive.content == "story" }
        assertEquals(lines.toString(), "ok", story["status"]!!.jsonPrimitive.content)
        val counts = story["counts"]!!.jsonObject
        assertEquals(story.toString(), "1", counts["waiting"]!!.jsonPrimitive.content)
        assertEquals(story.toString(), StoryJob.timeout(staging).toMinutes(), counts["minutes"]!!.jsonPrimitive.content.toLong())
        assertEquals(25L, StoryJob.timeout(staging).toMinutes())
    }

    @Test
    fun aNewDayTakesANewSnapshotAndCleansUpAgain() {
        firstRun()
        clock.instant = Instant.parse("2026-12-13T00:20:00Z")
        gdelt = gdelt("20261213001500", mapOf("20261213001500" to gkgZip(gkgLine("https://www.bbc.co.uk/news/bird-flu", "Bird flu confirmed in Norfolk", slot = "20261213001500"))))
        val (code, lines) = run()
        assertEquals(err, 0, code)
        assertTrue(lines.toString(), lines.any { it.startsWith("retention_cleanup: ok") })
        assertEquals(listOf("worldstate-2026-12-12.db.gz", "worldstate-2026-12-13.db.gz", StateCarrier.STATE), github.names(data))
    }

    @Test
    fun aStateFileThatCannotBeReadStopsTheRunBeforeAnythingElse() {
        github.put(data, StateCarrier.STATE, StateCarrier.gzip("this is not a database, it is a sentence".toByteArray()))
        val (code, _) = run()
        assertEquals(1, code)
        assertTrue(err, err.contains("is damaged") && err.contains("Nothing was run or published"))
        assertFalse(github.log.toString(), github.log.any { it.startsWith("upload ") })
        assertNull(github.releases[payloads])
    }

    // A file a newer engine wrote is not stepped down or written over by an older one.
    @Test
    fun aStateFileFromANewerEngineIsLeftAlone() {
        val db = Files.createTempDirectory("ws-newer").resolve("worldstate.db")
        Store.open(db).use { store ->
            Migrations.migrate(store)
            store.script(listOf("PRAGMA user_version = ${Migrations.LATEST + 1}"))
        }
        val bytes = StateCarrier.gzip(Files.readAllBytes(db))
        github.put(data, StateCarrier.STATE, bytes)
        val (code, _) = run()
        assertEquals(1, code)
        assertTrue(err, err.contains("newer engine") && err.contains("Nothing was saved or published"))
        assertFalse(github.log.any { it.startsWith("upload ") })
        assertTrue(github.asset(data, StateCarrier.STATE).bytes.contentEquals(bytes))
    }

    @Test
    fun whenTheStateCannotBeSavedNothingIsPublished() {
        github.refuseUpload = { if (it.startsWith("worldstate")) 500 else null }
        gdelt = gdelt("20261212094500", mapOf("20261212094500" to firstFile))
        val (code, _) = run()
        assertEquals(1, code)
        assertTrue(err, err.contains("could not be saved") && err.contains("Nothing was published"))
        assertNull(github.releases[payloads])
    }

    // A state file whose upload broke off in an earlier run may stand in the way of a later upload of that name, and
    // the release itself does not list it (staging, 2026-12-27; DEV-48). Where it does, the run clears it and saves.
    @Test
    fun aStateFileLeftHalfUploadedDoesNotStopTheNextRunFromSaving() {
        val next = StateCarrier.STATE + ".next"
        github.put(data, next, ByteArray(100), state = "starter")
        gdelt = gdelt("20261212094500", mapOf("20261212094500" to firstFile))
        val (code, _) = run()
        assertEquals(err, 0, code)
        assertEquals(
            listOf("list $data", "delete $data/$next", "upload $data/$next", "rename $data/$next -> ${StateCarrier.STATE}"),
            github.log.filter { it == "list $data" || it.endsWith("/$next") || it.startsWith("rename $data/$next") },
        )
        assertTrue(github.names(data).toString(), StateCarrier.STATE in github.names(data) && next !in github.names(data))
    }

    @Test
    fun aRunNeedsTheWorkflowsTokenAndRepository() {
        val (code, _) = run(env - "GITHUB_TOKEN")
        assertEquals(3, code)
        assertTrue(err, err.startsWith("Refusing to run: there is no GITHUB_TOKEN"))
        val (code2, _) = run(env - "GITHUB_REPOSITORY")
        assertEquals(3, code2)
        assertTrue(err, err.startsWith("Refusing to run: GITHUB_REPOSITORY is not set"))
        assertTrue(github.net.calls.isEmpty())
    }
}

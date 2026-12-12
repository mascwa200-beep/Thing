package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.FLAGS_NAME
import dev.mascwa.worldstate.payload.Health
import dev.mascwa.worldstate.payload.MANIFEST_NAME
import dev.mascwa.worldstate.payload.Outcome
import dev.mascwa.worldstate.payload.ProbeResult
import dev.mascwa.worldstate.payload.payloadName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class HealthTest {

    private val clock = Clock.fixed(Instant.parse("2026-11-29T22:30:45.678Z"), ZoneOffset.UTC)
    private val env = mapOf(
        "GITHUB_SHA" to "0123456789abcdef",
        "GITHUB_REF_NAME" to "claude/world-state",
        "GITHUB_RUN_NUMBER" to "7",
        "GITHUB_RUN_ID" to "123456",
    )
    private val reachable = listOf(ProbeResult("github_models.catalog", Outcome.REACHABLE, 200, "40 models in the catalog."))

    private fun run(probes: List<ProbeResult> = reachable) =
        HealthRun(clock, env) { probes }.build(ConfigLoader.load("staging"))

    private fun manifestJson(probes: List<ProbeResult> = reachable): JsonObject =
        Json.parseToJsonElement(run(probes).files.toMap().getValue(MANIFEST_NAME)) as JsonObject

    @Test
    fun theSameInputsGiveTheSameBytes() {
        assertEquals(run().files, run().files)
    }

    @Test
    fun theManifestCarriesWhatARunReportsAboutItself() {
        val m = manifestJson()
        for (key in listOf(
            "schema_version", "environment", "generated_at", "engine", "release_tag", "health", "budget",
            "models", "payloads", "probes",
        )) assertTrue("missing $key", key in m)
        assertEquals("1", m["schema_version"]!!.jsonPrimitive.content)
        assertEquals("staging", m["environment"]!!.jsonPrimitive.content)
        assertEquals("world-state-staging", m["release_tag"]!!.jsonPrimitive.content)
        // To the second, in UTC.
        assertEquals("2026-11-29T22:30:45Z", m["generated_at"]!!.jsonPrimitive.content)
        val engine = m["engine"]!!.jsonObject
        assertEquals("0123456789abcdef", engine["commit"]!!.jsonPrimitive.content)
        assertEquals("7", engine["run_number"]!!.jsonPrimitive.content)
        assertEquals("1.0.0", engine["config_version"]!!.jsonPrimitive.content)
    }

    @Test
    fun aFieldEqualToItsDefaultIsStillWritten() {
        // Nothing has been spent, which is the default; a reader must still see "0", not nothing.
        val budget = manifestJson()["budget"]!!.jsonObject
        assertEquals("0.0", budget["spent_usd_today"]!!.jsonPrimitive.content)
        assertEquals("0", budget["paid_calls_today"]!!.jsonPrimitive.content)
        assertEquals("OK", budget["state"]!!.jsonPrimitive.content)
    }

    @Test
    fun everyPhaseIsOffAndListedInBuildOrder() {
        val flags = Json.parseToJsonElement(run().files.toMap().getValue(FLAGS_NAME)).jsonObject
        val phases = flags["phases"]!!.jsonObject
        assertEquals(Phase.entries.map { it.key }, phases.keys.toList())
        assertTrue(phases.values.none { it.jsonPrimitive.boolean })
    }

    @Test
    fun theManifestNamesTheOtherPayloadsAndComesLast() {
        val report = run()
        assertEquals(listOf(FLAGS_NAME, MANIFEST_NAME), report.files.map { it.first })
        assertEquals(listOf(FLAGS_NAME), report.manifest.payloads)
    }

    @Test
    fun aRefusedProbeDegradesHealthWithoutFailingTheRun() {
        val refused = listOf(ProbeResult("github_models.catalog", Outcome.REFUSED, 403, "refused"))
        assertEquals(Health.DEGRADED, run(refused).manifest.health)
        val unreachable = listOf(ProbeResult("github_models.catalog", Outcome.UNREACHABLE, detail = "timeout"))
        assertEquals(Health.DEGRADED, run(unreachable).manifest.health)
    }

    @Test
    fun aSkippedProbeDoesNotDegradeHealth() {
        val skipped = listOf(ProbeResult("github_models", Outcome.SKIPPED, detail = "no token"))
        assertEquals(Health.OK, run(skipped).manifest.health)
    }

    @Test
    fun payloadNamesCarryTheSchemaVersionAndNoSlash() {
        assertEquals("v1.manifest.json", MANIFEST_NAME)
        assertEquals("v1.flags.json", FLAGS_NAME)
        assertFalse(listOf("a/b", "a.b", "").any { runCatching { payloadName(it) }.isSuccess })
    }

    @Test
    fun theFilesAreWrittenToTheDirectory() {
        val dir = Files.createTempDirectory("ws-health")
        HealthRun(clock, env) { reachable }.write(ConfigLoader.load("staging"), dir)
        assertTrue(Files.exists(dir.resolve(MANIFEST_NAME)))
        assertTrue(Files.readString(dir.resolve(FLAGS_NAME)).endsWith("}\n"))
    }

    @Test
    fun withoutKeysOnlyGdeltsFileListIsAskedAndEachKeyedProbeSaysWhy() {
        // GDELT's file list needs no key (DEV-07). Any other request fails the test: without a key, no
        // probe may reach out.
        val probes = HealthRun.probes(gdeltFileListOnly("20261129221500"), "token", env = emptyMap(), clock = clock)(ConfigLoader.load("staging"))
        assertEquals(listOf("gdelt", "guardian", "openrouter"), probes.map { it.name })
        assertEquals(Outcome.REACHABLE, probes[0].outcome)
        assertTrue(probes.drop(1).all { it.outcome == Outcome.SKIPPED })
        assertTrue(probes[1].detail, probes[1].detail.contains("GUARDIAN_API_KEY"))
        assertTrue(probes[2].detail, probes[2].detail.contains("OPENROUTER_API_KEY"))
    }

    // 12.8: a job that has failed three runs in a row is an alert, so health is DEGRADED.
    @Test
    fun aJobFailingThreeRunsInARowDegradesHealth() {
        fun with(failures: Int) = HealthRun(clock, env) { reachable }.build(
            ConfigLoader.load("staging"),
            payloads = listOf(payloadName("clusters")),
            jobs = listOf(dev.mascwa.worldstate.payload.JobSummary("ingest_gdelt", "failed", "2026-11-29T22:00:00Z", failuresInARow = failures)),
        ).manifest
        assertEquals(Health.OK, with(2).health)
        assertEquals(Health.DEGRADED, with(3).health)
        assertEquals(listOf(FLAGS_NAME, "v1.clusters.json"), with(0).payloads)
    }
}

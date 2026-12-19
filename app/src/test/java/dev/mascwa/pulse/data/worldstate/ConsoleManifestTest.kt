package dev.mascwa.pulse.data.worldstate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class ConsoleManifestTest {

    // The shape the engine writes (worldstate-engine Payloads.kt, `Manifest`), with made-up values.
    private val manifest = """
        {
          "schema_version": 1,
          "environment": "staging",
          "generated_at": "2026-12-12T14:05:09Z",
          "engine": {"config_version": "1.0.0", "commit": "0123456789abcdef", "ref": "claude/world-state", "run_number": 41, "run_id": 1},
          "release_tag": "world-state-staging",
          "health": "DEGRADED",
          "budget": {"alert_usd_per_day": 0.0, "stop_usd_per_day": 0.0, "spent_usd_today": 0.0, "paid_calls_today": 0, "state": "OK"},
          "models": {"provider": "openrouter", "fast": "a:free", "main": "b:free", "strongest": "c:free", "escalation": "d:free"},
          "payloads": ["v1.flags.json", "v1.clusters.json"],
          "probes": [
            {"name": "gdelt", "outcome": "REACHABLE", "status": 200, "detail": "The newest file is 3 minutes old.", "rate_limit": {}},
            {"name": "guardian", "outcome": "SKIPPED", "status": null, "detail": "No key.", "rate_limit": {}}
          ],
          "jobs": [
            {"name": "cluster", "status": "ok", "started_at": "2026-12-12T14:04:58Z", "finished_at": "2026-12-12T14:05:01Z",
             "counts": {"copy": 12, "seeded": 40}, "note": null, "failures_in_a_row": 0},
            {"name": "ingest_gdelt", "status": "failed", "started_at": "2026-12-12T14:03:00Z", "finished_at": "2026-12-12T14:04:00Z",
             "counts": {}, "note": "GDELT did not answer.", "failures_in_a_row": 3}
          ],
          "state": {"release_tag": "world-state-staging-data", "restored_from": "worldstate.db.gz", "schema_version": 2,
                    "articles": 3596, "clusters": 1305, "saved_bytes": 3452683, "snapshot": null},
          "a_field_from_a_newer_engine": {"anything": [1, 2, 3]}
        }
    """.trimIndent()

    @Test
    fun theConsoleReadsWhatTheEngineWrites() {
        val m = ConsoleManifest.parse(manifest)!!
        assertEquals("staging", m.environment)
        assertEquals(Instant.parse("2026-12-12T14:05:09Z"), m.generatedAt)
        assertEquals("DEGRADED", m.health)
        assertEquals("0123456789abcdef", m.commit)
        assertEquals(41L, m.runNumber)
        assertEquals(listOf("v1.flags.json", "v1.clusters.json"), m.payloads)
        assertEquals(ConsoleManifest.Budget("OK", 0.0, 0.0, 0.0), m.budget)
        assertEquals(listOf("gdelt" to "REACHABLE", "guardian" to "SKIPPED"), m.probes.map { it.name to it.outcome })
        val (cluster, gdelt) = m.jobs
        assertEquals(mapOf("copy" to 12L, "seeded" to 40L), cluster.counts)
        assertNull(cluster.note)
        assertFalse(cluster.alert)
        assertEquals("GDELT did not answer.", gdelt.note)
        assertTrue("three failed runs in a row is an alert (12.8)", gdelt.alert)
        assertEquals(ConsoleManifest.State("world-state-staging-data", "worldstate.db.gz", 3596, 1305, 3452683, null), m.state)
    }

    // A Phase 0 manifest has no jobs and no state; it still reads.
    @Test
    fun anOlderManifestReadsWithWhatItHas() {
        val m = ConsoleManifest.parse("""{"environment":"staging","generated_at":"2026-11-30T10:00:00Z","health":"OK","probes":[]}""")!!
        assertEquals("OK", m.health)
        assertEquals(emptyList<ConsoleManifest.Job>(), m.jobs)
        assertNull(m.state)
        assertNull(m.budget)
    }

    @Test
    fun aJobOrProbeNamedTwiceIsShownOnce() {
        val m = ConsoleManifest.parse(
            """{"jobs":[{"name":"cluster","status":"ok"},{"name":"cluster","status":"failed"}],
               "probes":[{"name":"gdelt","outcome":"REACHABLE"},{"name":"gdelt","outcome":"REFUSED"}]}""",
        )!!
        assertEquals(listOf("cluster" to "ok"), m.jobs.map { it.name to it.status })
        assertEquals(listOf("gdelt" to "REACHABLE"), m.probes.map { it.name to it.outcome })
    }

    @Test
    fun somethingThatIsNotAManifestIsNull() {
        assertNull(ConsoleManifest.parse("<html>Not Found</html>"))
        assertNull(ConsoleManifest.parse("[1, 2]"))
        assertNull(ConsoleManifest.parse(""))
    }

    @Test
    fun agesAndSizesReadShort() {
        val m = ConsoleManifest.parse(manifest)!!
        assertEquals(Duration.ofMinutes(7), m.age(Instant.parse("2026-12-12T14:12:09Z")))
        assertEquals(Duration.ZERO, m.age(Instant.parse("2026-12-12T14:00:00Z")))
        assertEquals(listOf("just now", "7 min ago", "5 h ago", "3 d ago"),
            listOf(Duration.ofSeconds(30), Duration.ofMinutes(7), Duration.ofHours(5), Duration.ofDays(3)).map(ConsoleManifest::ago))
        assertEquals(listOf("3.5 MB", "12 kB", "999 B"), listOf(3452683L, 12_400L, 999L).map(ConsoleManifest::size))
        assertEquals("copy 12 · seeded 40", ConsoleManifest.counts(m.jobs.first().counts))
    }

    @Test
    fun thePipelineSummaryIsReadAndARepeatedTaskShownOnce() {
        val m = ConsoleManifest.parse(
            """{"generated_at": "2026-12-13T12:00:00Z", "pipeline": {
                 "gate": {"verdicts_24h": 190, "passed_24h": 26, "in_band": true, "band": [0.05, 0.2]},
                 "models": {"requests_today": 41, "ceiling": 700}, "stories_live": 3, "review_open": 2,
                 "review": [{"kind": "HOLD", "cluster_id": "c1", "headline": "Pay law", "reason": "Refused twice."},
                            {"kind": "HOLD", "cluster_id": "c1", "headline": "Again"},
                            {"kind": "CORROBORATION", "cluster_id": "c2"}]}}""",
        )!!
        val p = m.pipeline!!
        assertEquals(listOf(190L, 26L, 41L, 700L, 3L, 2L), listOf(p.gateVerdicts, p.gatePassed, p.requestsToday, p.ceiling, p.storiesLive, p.reviewOpen))
        assertEquals(true, p.gateInBand)
        assertEquals(listOf(0.05, 0.2), p.band)
        assertEquals(listOf("Pay law", "(no headline)"), p.review.map { it.headline })
        assertEquals(null, ConsoleManifest.parse("""{"generated_at": "2026-12-13T12:00:00Z"}""")!!.pipeline)
    }
}

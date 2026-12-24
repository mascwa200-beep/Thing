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

    // PIP-11, 12.8, PIP-34: the days of the gate's pass rate, the count of days outside the band, and a held
    // story's sources, as the engine writes them (worldstate-engine Payloads.kt: GateSummary, ReviewItem).
    @Test
    fun theDaysOfThePassRateAndAHeldStorysSourcesAreRead() {
        val m = ConsoleManifest.parse(
            """{"generated_at": "2026-12-24T09:00:00Z", "pipeline": {
                 "gate": {"verdicts_24h": 910, "passed_24h": 43, "in_band": false, "band": [0.05, 0.2], "days_outside_band": 3,
                          "days": [{"date": "2026-12-20", "clusters": 0, "passed": 0},
                                   {"date": "2026-12-21", "clusters": 844, "passed": 36},
                                   {"date": "2026-12-22", "clusters": 1064, "passed": 266},
                                   {"date": "2026-12-22", "clusters": 1, "passed": 1},
                                   {"clusters": 5, "passed": 5},
                                   {"date": "not a date", "clusters": 889, "passed": 38},
                                   {"date": "2026-12-24", "clusters": 342, "passed": 19}]},
                 "models": {"requests_today": 41, "ceiling": 600}, "stories_live": 3, "review_open": 1,
                 "review": [{"kind": "HOLD", "cluster_id": "c1", "headline": "Pay law", "reason": "Refused twice.", "sources_total": 8,
                             "sources": [{"outlet": "ministry.example", "tier": "PRIMARY", "title": "The law", "url": "https://ministry.example/law"},
                                         {"outlet": "wire.example", "tier": "TIER_1", "title": "Pay law passes", "url": "https://wire.example/a"},
                                         {"outlet": "wire.example", "tier": "TIER_1", "title": "Pay law passes", "url": "https://wire.example/a"},
                                         {"outlet": "nolink.example", "tier": "TIER_2", "title": "No link"},
                                         {"tier": "TIER_9", "url": "https://blog.example/b"}]}]}}""",
        )!!
        val p = m.pipeline!!
        assertEquals(listOf("2026-12-20", "2026-12-21", "2026-12-22", "not a date", "2026-12-24"), p.days.map { it.date })
        assertEquals(listOf("20 Dec", "21 Dec", "22 Dec", "not a date", "24 Dec"), p.days.map { it.label })
        assertEquals(listOf(null, "4.3%", "25.0%", "4.3%", "5.6%"), p.days.map { d -> d.rate?.let(ConsoleManifest::percent) })
        assertEquals(listOf(true, true, true, false), p.days.mapNotNull { it.rate }.map(p::outside))
        // The scale holds the band's upper end and the highest day, whichever is more.
        assertEquals(0.25, ConsoleManifest.chartTop(p.days, p.band), 1e-9)
        assertEquals(0.2, ConsoleManifest.chartTop(p.days.take(2), p.band), 1e-9)
        assertEquals(0.01, ConsoleManifest.chartTop(p.days.take(1), emptyList()), 1e-9)
        // 12.8: three whole days outside the band is an alert.
        assertEquals(3, p.daysOutsideBand)
        assertTrue(p.gateAlert)
        assertFalse(p.copy(daysOutsideBand = 2).gateAlert)
        assertFalse("without a band nothing is outside it", p.copy(band = emptyList()).outside(0.9))
        // PIP-34: the sources, without the one that has no link and with a repeated one shown once.
        val r = p.review.single()
        assertEquals(listOf("ministry.example", "wire.example", "?"), r.sources.map { it.outlet })
        assertEquals(listOf("OFFICIAL", "TIER 1", "?"), r.sources.map { it.tierLabel })
        assertEquals(listOf(true, true, false), r.sources.map { it.strong })
        assertEquals(listOf("The law", "Pay law passes", "(no headline)"), r.sources.map { it.title })
        assertEquals(listOf(8, 5), listOf(r.sourcesTotal, r.sourcesNotShown))
    }

    // An engine that writes none of it is read as before: no days, no alert, no sources.
    @Test
    fun aManifestWithoutTheDaysOrTheSourcesIsReadAsBefore() {
        val p = ConsoleManifest.parse(
            """{"generated_at": "2026-12-13T12:00:00Z", "pipeline": {
                 "gate": {"verdicts_24h": 190, "passed_24h": 26, "in_band": true, "band": [0.05, 0.2]},
                 "models": {"requests_today": 41, "ceiling": 700}, "stories_live": 3, "review_open": 1,
                 "review": [{"kind": "HOLD", "cluster_id": "c1", "headline": "Pay law", "reason": "Refused twice."}]}}""",
        )!!.pipeline!!
        assertEquals(emptyList<ConsoleManifest.GateDay>(), p.days)
        assertEquals(0, p.daysOutsideBand)
        assertFalse(p.gateAlert)
        assertEquals(emptyList<ConsoleManifest.ReviewSource>(), p.review.single().sources)
        assertEquals(0, p.review.single().sourcesNotShown)
    }
}

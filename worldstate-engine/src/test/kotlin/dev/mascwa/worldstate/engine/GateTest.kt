package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

class GateTest {

    private val now = Instant.parse("2026-12-13T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "fedcba9876543210".repeat(4)).joinToString("-")

    /**
     * Staging's profile under the definition these tests were written for, "u11" (gate v3), with any other pipeline
     * values given. The profiles move from one definition to the next (staging gates by v4 since U-14); what each
     * real profile deploys is read in [theDefinitionSwitchPicksTheGateAndStoryPrompts], and the gate's mechanics
     * are the same under every definition that marks a "not yet".
     */
    private fun config(vararg pipeline: Pair<String, Int>): EffectiveConfig {
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val p = JsonObject(
            // The gate's own tests read clusters. Reading a story's reports by themselves is ReportsAloneTest's (DEV-55).
            (staging["pipeline"] as? JsonObject).orEmpty() + ("gate_definition" to JsonPrimitive("u11")) + (ReportsAlone.KEY to JsonPrimitive(false)) +
                pipeline.map { it.first to JsonPrimitive(it.second) },
        )
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(staging + ("pipeline" to p)).toString()))
    }

    /** Staging with its gate definition set to [name], for the definitions staging itself no longer runs. */
    private fun definition(name: String): EffectiveConfig {
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val p = JsonObject((staging["pipeline"] as? JsonObject).orEmpty() + ("gate_definition" to JsonPrimitive(name)) + (ReportsAlone.KEY to JsonPrimitive(false)))
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(staging + ("pipeline" to p)).toString()))
    }

    private fun ago(minutes: Long) = now.minus(Duration.ofMinutes(minutes)).toString()

    /** A cluster first seen [firstMinutesAgo] and last seen [lastMinutesAgo], with [members] articles. */
    private fun Store.cluster(id: String, firstMinutesAgo: Long, lastMinutesAgo: Long = firstMinutesAgo, members: Int = 1) {
        insertCluster(id, ago(firstMinutesAgo), ago(lastMinutesAgo))
        repeat(members) { i ->
            val a = "$id-a$i"
            insertArticle(a, "Title $i of $id", "outlet$i.example", ago(firstMinutesAgo))
            insertMember(id, a, if (i == 0) "SEED" else "SIMILAR", ago(firstMinutesAgo))
        }
    }

    /**
     * A verdict under [prompt]: by default staging's own definition, which is the one its pass rate counts. With
     * [notYet], it is marked as a rejection made because nothing had happened yet (U-11).
     */
    private fun Store.verdict(
        cluster: String, members: Int, passed: Boolean, at: Instant = now.minus(Duration.ofHours(1)), prompt: String = "prompt.gate.v3",
        notYet: Boolean = false,
    ) {
        execute(
            """
            INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model)
            VALUES (?, ?, ?, ?, 'HIGH', 'r', 'TECH_AI', 0, 0, ?, 'm:free')
            """,
            cluster, at, members, passed, prompt,
        )
        if (notYet) execute("INSERT INTO gate_not_yet (verdict_id) VALUES (last_insert_rowid())")
    }

    private fun verdictJson(id: String, world: Boolean = false, opinion: Boolean = false, notYet: Boolean = false) = buildJsonObject {
        put("cluster_id", id); put("is_world_changing", world); put("confidence", "MEDIUM")
        put("consequence_kind", if (world) "CHANGE_NOW" else null)
        put("not_yet", notYet)
        put("reason", "One sentence."); put("suggested_system", "LABOR_ECONOMY")
        put("looks_tectonic", false); put("is_opinion", opinion)
    }

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    /** A model that gives every cluster in the request a verdict; ids in [passing] pass, and ids in [notYet] fail as "not yet". */
    private fun answering(passing: Set<String> = emptySet(), notYet: Set<String> = emptySet()) = FakeTransport { call ->
        val user = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["messages"]!!.jsonArray[1]
            .jsonObject["content"]!!.jsonPrimitive.content
        val clusters = Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["CLUSTERS"]!!.jsonArray
        val ids = clusters.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        completion(buildJsonObject { put("verdicts", buildJsonArray { ids.forEach { add(verdictJson(it, world = it in passing, notYet = it in notYet)) } }) }.toString())
    }

    private fun gate(store: Store, net: Transport, cfg: EffectiveConfig = config(), k: String? = key) =
        JobRunner(store, cfg, clock, null).run(GateJob.NAME, GateJob.TIMEOUT, GateJob(net, k) {})

    @Test
    fun aClusterIsGatedOnceSettledAndWhileInTheTickersWindow() {
        migratedStore().use { store ->
            store.cluster("fresh", firstMinutesAgo = 30)
            store.cluster("settled", firstMinutesAgo = 120)
            store.cluster("old", firstMinutesAgo = 80 * 60)
            assertEquals(listOf("settled"), GateJob.due(store, config(), now).map { it.id })
        }
    }

    @Test
    fun theJobStoresOneVerdictPerClusterFromOneBatchedRequest() {
        migratedStore().use { store ->
            for (i in 1..4) store.cluster("c$i", firstMinutesAgo = 100L + i, members = i)
            val net = answering(passing = setOf("c2"))
            val record = gate(store, net)
            assertEquals(JobStatus.OK, record.status)
            assertEquals(1, net.calls.size)
            assertEquals(4L, record.counts["gated"]); assertEquals(1L, record.counts["passed"])
            val rows = store.query("SELECT cluster_id, members, passed, prompt FROM gate_verdict ORDER BY cluster_id") {
                listOf(it.getString(1), it.getInt(2), it.getInt(3), it.getString(4))
            }
            // Staging gates by the owner's definition as tightened (U-11).
            assertEquals(listOf(listOf("c1", 1, 0, "prompt.gate.v3"), listOf("c2", 2, 1, "prompt.gate.v3"),
                listOf("c3", 3, 0, "prompt.gate.v3"), listOf("c4", 4, 0, "prompt.gate.v3")), rows)
            assertTrue("gated clusters wait no more", GateJob.due(store, config(), now).isEmpty())
        }
    }

    @Test
    fun anOpinionPieceNeverPasses() {
        val ids = setOf("c1")
        val v = GateJob.read(buildJsonObject { put("verdicts", buildJsonArray { add(verdictJson("c1", world = true, opinion = true)) }) }, ids)
        assertTrue(v.passed)
        assertFalse(v.value.single().passed)
    }

    // §14.13: every id drawn from the candidates, each exactly once.
    @Test
    fun everyVerdictMustNameAClusterOfItsBatchExactlyOnce() {
        val ids = setOf("a", "b")
        fun of(vararg v: JsonObject) = buildJsonObject { put("verdicts", buildJsonArray { v.forEach { add(it) } }) }
        assertTrue(GateJob.read(of(verdictJson("a"), verdictJson("b")), ids).passed)
        val unknown = GateJob.read(of(verdictJson("a"), verdictJson("b"), verdictJson("z")), ids)
        assertTrue(unknown.errors.toString(), unknown.errors.any { "z, which is not in CLUSTERS" in it })
        val twice = GateJob.read(of(verdictJson("a"), verdictJson("a"), verdictJson("b")), ids)
        assertTrue(twice.errors.toString(), twice.errors.any { "a has more than one verdict" in it })
        val missing = GateJob.read(of(verdictJson("a")), ids)
        assertTrue(missing.errors.toString(), missing.errors.any { "No verdict for b" in it })
        val badEnum = GateJob.read(of(verdictJson("a"), JsonObject(verdictJson("b") + ("suggested_system" to JsonPrimitive("SPORTS")))), ids)
        assertTrue(badEnum.errors.toString(), badEnum.errors.any { "suggested_system" in it })
        val stringBool = GateJob.read(of(verdictJson("a"), JsonObject(verdictJson("b") + ("is_opinion" to JsonPrimitive("false")))), ids)
        assertTrue(stringBool.errors.toString(), stringBool.errors.any { "is_opinion" in it })
    }

    @Test
    fun aFailedClusterIsGatedOnceMoreWhenItHasDoubled() {
        migratedStore().use { store ->
            store.cluster("grew", firstMinutesAgo = 300, members = 3)
            store.verdict("grew", members = 2, passed = false)
            assertTrue("3 is not double 2", GateJob.due(store, config(), now).isEmpty())
            store.insertArticle("grew-extra", "One more", "extra.example", ago(10))
            store.insertMember("grew", "grew-extra", "SIMILAR", ago(10))
            assertEquals(listOf("grew"), GateJob.due(store, config(), now).map { it.id })
            store.verdict("grew", members = 4, passed = false, at = now)
            assertTrue("only once more", GateJob.due(store, config(), now).isEmpty())
        }
    }

    @Test
    fun aPassedClusterIsNotGatedAgain() {
        migratedStore().use { store ->
            store.cluster("story", firstMinutesAgo = 300, members = 8)
            store.verdict("story", members = 2, passed = true)
            assertTrue(GateJob.due(store, config(), now).isEmpty())
        }
    }

    @Test
    fun aBatchRefusedTwiceIsLeftForTheNextRun() {
        migratedStore().use { store ->
            store.cluster("c1", firstMinutesAgo = 120)
            val net = FakeTransport { completion("{\"verdicts\": []}") }
            val record = gate(store, net)
            assertEquals(2, net.calls.size)
            assertEquals(1L, record.counts["refused_batches"]); assertEquals(0L, record.counts["gated"])
            assertEquals(listOf("c1"), GateJob.due(store, config(), now).map { it.id })
        }
    }

    // When no model answers, the next batch would only spend the day's requests finding that out again.
    @Test
    fun whenNoModelAnswersTheGateStopsAsking() {
        migratedStore().use { store ->
            for (i in 1..25) store.cluster("c$i", firstMinutesAgo = 100L + i)
            val down = FakeTransport { json(503, "{\"error\":{\"message\":\"no instances\"}}") }
            val record = gate(store, down, stagingWithTestModels())
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(listOf(25L, 0L, 1L), listOf(record.counts["due"], record.counts["gated"], record.counts["refused_batches"]))
            assertEquals("one walk of the three models, twice, and no second batch", 3 * ModelClient.ROUNDS, down.calls.size)
        }
    }

    // A merged cluster is read again (DEV-15). If the gate no longer passes it, a hold that waited on it is over.
    @Test
    fun aHoldEndsWhenTheGateNoLongerPassesItsCluster() {
        for (passes in listOf(false, true)) migratedStore().use { store ->
            store.cluster("c1", firstMinutesAgo = 300, members = 2)
            store.verdict("c1", members = 2, passed = true, at = now.minus(Duration.ofHours(2)))
            store.execute("INSERT INTO review_task (kind, cluster_id, members, created_at, reason) VALUES ('CORROBORATION', 'c1', 2, ?, 'r')", ago(100))
            // It took in another cluster an hour ago, so the gate reads it again.
            store.execute(
                """
                INSERT INTO cluster_merge (absorbed_id, survivor_id, at, similarity, members, absorbed_first_seen_at, absorbed_last_seen_at, prompt, model, reason)
                VALUES ('gone', 'c1', ?, 0.7, 1, ?, ?, 'prompt.merge.v1', 'm:free', 'One event.')
                """,
                ago(60), ago(200), ago(200),
            )
            assertEquals(listOf("c1"), GateJob.due(store, config(), now).map { it.id })
            gate(store, answering(passing = if (passes) setOf("c1") else emptySet()))
            assertEquals("passes=$passes", listOf(if (passes) "OPEN" else "RESOLVED"), store.query("SELECT status FROM review_task") { it.getString(1) })
        }
    }

    @Test
    fun requestsPerRunAreCappedNewestFirst() {
        migratedStore().use { store ->
            for (i in 1..25) store.cluster("c%02d".format(i), firstMinutesAgo = 100L + i)
            val net = answering()
            val record = gate(store, net, config("gate_clusters_per_request" to 10, "gate_requests_per_run" to 2))
            assertEquals(2, net.calls.size)
            assertEquals(20L, record.counts["gated"])
            // The oldest five wait for the next run.
            assertEquals((21..25).map { "c%02d".format(it) }, GateJob.due(store, config(), now).map { it.id }.sorted())
        }
    }

    @Test
    fun withoutAKeyTheGateSaysSoAndSendsNothing() {
        migratedStore().use { store ->
            store.cluster("c1", firstMinutesAgo = 120)
            val record = gate(store, NoNetwork, k = null)
            assertEquals(JobStatus.SKIPPED, record.status)
        }
    }

    @Test
    fun theInputCarriesOutletTierDateAndTitleOnly() {
        migratedStore().use { store ->
            store.cluster("big", firstMinutesAgo = 200, members = 12)
            val input = Json.parseToJsonElement(GateJob.input(store, listOf(GateJob.Due("big", 12)))).jsonObject
            val articles = input["CLUSTERS"]!!.jsonArray.single().jsonObject["articles"]!!.jsonArray
            assertEquals(8, articles.size)
            assertEquals(setOf("outlet", "tier", "published_at", "title"), articles.first().jsonObject.keys)
        }
    }

    @Test
    fun theRunsGateLineSaysHowManyPassedAndWhetherTheRateIsInTheBand() {
        migratedStore().use { store ->
            assertEquals("gate: no verdicts under prompt.gate.v3 in the last 24 hours.", GateJob.summary(store, config(), now))
            for (i in 1..60) { store.cluster("c$i", firstMinutesAgo = 200); store.verdict("c$i", 1, passed = i <= 6, notYet = i in 7..15) }
            // U-11 reads a not-yet cluster again as it grows, so its line counts clusters, each by its newest verdict.
            store.verdict("c7", 3, passed = false, at = now, notYet = true)    // read again, and still not yet
            store.verdict("c8", 3, passed = true, at = now)                    // read again, and the act had happened
            assertEquals(62L, store.long("SELECT COUNT(*) FROM gate_verdict"))
            assertEquals(
                "gate: 60 clusters judged under prompt.gate.v3 in the last 24 hours, 7 passed (12%), inside the 3–15% band. " +
                    "Rejected as not yet, and read again as they grow: 8.",
                GateJob.summary(store, config(), now),
            )
            // The earlier definitions never asked and never re-read on a mark, so their line is as it was: verdicts,
            // their own only, and no word of "not yet".
            assertEquals("gate: no verdicts under prompt.gate.v2 in the last 24 hours.", GateJob.summary(store, definition("u10"), now))
            store.execute("DELETE FROM gate_not_yet WHERE verdict_id IN (SELECT id FROM gate_verdict WHERE at = ?)", now)
            store.execute("DELETE FROM gate_verdict WHERE at = ?", now)
            store.execute("UPDATE gate_verdict SET prompt = 'prompt.gate.v2'")
            assertEquals(
                "gate: 60 verdicts under prompt.gate.v2 in the last 24 hours, 6 passed (10%), inside the 3–15% band.",
                GateJob.summary(store, definition("u10"), now),
            )
            store.execute("UPDATE gate_verdict SET passed = 1")
            assertEquals(
                "gate: 60 verdicts under prompt.gate.v2 in the last 24 hours, 60 passed (100%), OUTSIDE the 3–15% band, so the gate prompt needs a review (§9.5).",
                GateJob.summary(store, definition("u10"), now),
            )
            // Production, on specification 1.0's prompt, says nothing of "not yet" either, even over rows that carry marks.
            store.execute("UPDATE gate_verdict SET prompt = 'prompt.gate.v1'")
            assertTrue(store.long("SELECT COUNT(*) FROM gate_not_yet") > 0)
            assertEquals(
                "gate: 60 verdicts under prompt.gate.v1 in the last 24 hours, 60 passed (100%), OUTSIDE the 3–15% band, so the gate prompt needs a review (§9.5).",
                GateJob.summary(store, definition("spec-1.0"), now),
            )
        }
    }

    // §9.5: the console charts the rate; a day outside 5–20% is a finding once it holds enough verdicts.
    @Test
    fun thePassRateIsJudgedAgainstTheBand() {
        migratedStore().use { store ->
            for (i in 1..50) { store.cluster("c$i", firstMinutesAgo = 200); store.verdict("c$i", 1, passed = i <= 5) }
            assertEquals(Triple(50L, 5L, true), GateJob.passRate(store, config(), now))
            store.execute("UPDATE gate_verdict SET passed = 0")
            assertEquals(Triple(50L, 0L, false), GateJob.passRate(store, config(), now))
            // Only the running definition's verdicts count, so the day after a switch is never a blend of two gates.
            for (i in 51..60) { store.cluster("c$i", firstMinutesAgo = 200); store.verdict("c$i", 1, passed = true, prompt = "prompt.gate.v1") }
            assertEquals(Triple(50L, 0L, false), GateJob.passRate(store, config(), now))
            assertEquals(Triple(10L, 10L, null), GateJob.passRate(store, definition("spec-1.0"), now))
            // Under U-11 a cluster read twice is still one cluster, counted by its newest verdict. Under the
            // earlier definitions each verdict counts, as it always did.
            store.verdict("c1", 4, passed = true, at = now)
            store.verdict("c51", 4, passed = false, at = now, prompt = "prompt.gate.v1")
            assertEquals(Triple(50L, 1L, false), GateJob.passRate(store, config(), now))
            assertEquals(Triple(11L, 10L, null), GateJob.passRate(store, definition("spec-1.0"), now))
            // U-12: when the definition moves, the earlier gate's passes are read again, and they pass far more often
            // than news does, because that gate chose them. They stay out of the day's rate, which is about the
            // clusters the gate meets: here the gate re-reads the ten the first gate had passed and passes eight.
            for (i in 52..60) store.verdict("c$i", 1, passed = i <= 59, at = now)
            assertEquals(Triple(50L, 1L, false), GateJob.passRate(store, config(), now))
        }
        migratedStore().use { store ->
            for (i in 1..10) { store.cluster("c$i", firstMinutesAgo = 200); store.verdict("c$i", 1, passed = true) }
            assertNull(GateJob.passRate(store, config(), now).third)
        }
    }

    // U-28: the band is the owner's, 3 to 15%, in both profiles. The specification's 5 to 20% stays in default.json,
    // as Appendix B.3 has it. The days measured on production's state on 24 Dec (4.3 to 8.3%) are inside it.
    @Test
    fun theBandThePassRateIsJudgedAgainstIsTheOwners() {
        for (env in listOf("staging", "production")) assertEquals(env, 0.03..0.15, GateJob.band(ConfigLoader.load(env)))
        val band = GateJob.band(ConfigLoader.load("production"))!!
        assertEquals(listOf(true, true, true, true, false, false), listOf(0.043, 0.083, 0.03, 0.15, 0.029, 0.151).map { it in band })
        val default = Json.parseToJsonElement(ConfigLoader.resource("default.json")!!).jsonObject
        assertEquals("[0.05,0.2]", (default["pipeline"] as JsonObject)["gate_pass_band"].toString())
    }

    // PIP-11: the pass rate by UTC day, for the console's chart. A day is counted as the last 24 hours are: the
    // running definition's verdicts, and each cluster once a day, by its newest verdict of that day.
    @Test
    fun thePassRateIsCountedByDayForTheConsolesChart() {
        val midnight = now.truncatedTo(ChronoUnit.DAYS)
        fun Store.day(back: Long, clusters: Int, passes: Int) {
            for (i in 1..clusters) {
                cluster("d$back-$i", firstMinutesAgo = 200)
                verdict("d$back-$i", 1, passed = i <= passes, at = midnight.minus(Duration.ofDays(back)).plus(Duration.ofHours(6)))
            }
        }
        fun shown(days: List<PassDay>) = days.map { Triple(it.date, it.clusters, it.passed) }
        migratedStore().use { store ->
            store.day(3, 100, 2); store.day(2, 100, 30); store.day(1, 100, 1); store.day(0, 60, 6)
            val days = GateJob.passDays(store, config(), now)
            assertEquals(GateJob.DAYS_SHOWN, days.size)
            assertEquals(listOf("2026-11-30", "2026-12-13"), listOf(days.first().date, days.last().date))
            assertEquals(
                listOf(Triple("2026-12-10", 100L, 2L), Triple("2026-12-11", 100L, 30L), Triple("2026-12-12", 100L, 1L), Triple("2026-12-13", 60L, 6L)),
                shown(days.takeLast(4)),
            )
            assertEquals(listOf(0L), days.dropLast(4).map { it.clusters }.distinct())
            // A cluster read twice in a day is one cluster, by its newest verdict of that day. Read again the day
            // after, it is that day's cluster too.
            store.verdict("d1-1", 2, passed = false, at = midnight.minus(Duration.ofDays(1)).plus(Duration.ofHours(9)))
            store.verdict("d1-2", 2, passed = true, at = midnight.plus(Duration.ofHours(3)))
            assertEquals(listOf(Triple("2026-12-12", 100L, 0L), Triple("2026-12-13", 61L, 7L)), shown(GateJob.passDays(store, config(), now).takeLast(2)))
            // Another definition's verdicts are another gate's, and a cluster the earlier gate passed that this one
            // reads again stays out of the day (U-12), as it stays out of the last 24 hours.
            for (i in 1..10) {
                store.cluster("old$i", firstMinutesAgo = 200)
                store.verdict("old$i", 1, passed = true, prompt = "prompt.gate.v1", at = midnight.minus(Duration.ofHours(2)))
                if (i <= 5) store.verdict("old$i", 1, passed = true, at = midnight.plus(Duration.ofHours(2)))
            }
            assertEquals(listOf(Triple("2026-12-12", 100L, 0L), Triple("2026-12-13", 61L, 7L)), shown(GateJob.passDays(store, config(), now).takeLast(2)))
            assertEquals(Triple("2026-12-12", 10L, 10L), shown(GateJob.passDays(store, definition("spec-1.0"), now)).dropLast(1).last())
        }
        // The last 24 hours and a whole day are one count: at midnight they are the same span.
        migratedStore().use { store ->
            store.day(1, 80, 9)
            store.verdict("d1-1", 2, passed = false, at = midnight.minus(Duration.ofHours(2)))
            val (total, passed, _) = GateJob.passRate(store, config(), midnight)
            val yesterday = GateJob.passDays(store, config(), midnight).dropLast(1).last()
            assertEquals(listOf(80L, 8L), listOf(total, passed))
            assertEquals(Triple("2026-12-12", 80L, 8L), shown(listOf(yesterday)).single())
        }
    }

    // §12.8: the owner is alerted when the gate's rate is outside the band for three days. The days are whole UTC
    // days up to yesterday: today is not over. A day with too few clusters to judge ends the count.
    @Test
    fun threeWholeDaysOutsideTheBandAreAnAlert() {
        val band = 0.05..0.20
        fun days(vararg counts: Pair<Long, Long>) = counts.mapIndexed { i, (clusters, passed) -> PassDay("2026-12-%02d".format(i + 1), clusters, passed) }
        assertEquals(3, GateJob.daysOutsideBand(days(100L to 10L, 100L to 2L, 100L to 30L, 100L to 1L, 100L to 10L), band))
        assertEquals("yesterday was inside", 0, GateJob.daysOutsideBand(days(100L to 2L, 100L to 2L, 100L to 10L, 100L to 2L), band))
        assertEquals(1, GateJob.daysOutsideBand(days(100L to 2L, 100L to 10L, 100L to 2L, 100L to 10L), band))
        assertEquals("today is not over", 0, GateJob.daysOutsideBand(days(100L to 10L, 100L to 10L, 100L to 1L), band))
        assertEquals("a day too small to judge ends the count", 1, GateJob.daysOutsideBand(days(100L to 2L, 49L to 0L, 100L to 2L, 100L to 10L), band))
        assertEquals("the band's own ends are inside", 0, GateJob.daysOutsideBand(days(100L to 2L, 100L to 5L, 100L to 20L, 100L to 10L).take(3) + days(100L to 10L), band))
        assertEquals(1, GateJob.daysOutsideBand(days(100L to 20L, 100L to 21L, 100L to 10L), band))
        assertEquals(0, GateJob.daysOutsideBand(days(100L to 2L, 100L to 2L, 100L to 2L), null))
        assertEquals(0, GateJob.daysOutsideBand(emptyList(), band))
        assertEquals(3, GateJob.ALERT_DAYS)
        // The run's own line says it, whatever the last 24 hours say.
        val midnight = now.truncatedTo(ChronoUnit.DAYS)
        fun Store.day(back: Long, passes: Int) {
            for (i in 1..100) {
                cluster("d$back-$i", firstMinutesAgo = 200)
                verdict("d$back-$i", 1, passed = i <= passes, at = midnight.minus(Duration.ofDays(back)).plus(Duration.ofHours(6)))
            }
        }
        migratedStore().use { store ->
            store.day(3, 2); store.day(2, 1); store.day(1, 20); store.day(0, 10)
            val line = GateJob.summary(store, config(), now)
            assertTrue(line, line.contains("ALERT: the rate was outside the 3–15% band on each of the last 3 whole days, so the gate prompt needs a review (§12.8)."))
        }
        migratedStore().use { store ->
            store.day(3, 10); store.day(2, 1); store.day(1, 20); store.day(0, 10)
            assertTrue("two days are no alert", !GateJob.summary(store, config(), now).contains("ALERT"))
        }
    }

    // U-10 to U-14 (DEV-13, DEV-14, DEV-18): each real profile gates by the definition the owner moved it to. Both
    // gate by gate v4 since U-14 (2026-12-17): staging first, for a run, and then production.
    // Both real profiles are read here, so a mistyped key in either one fails this test: it would quietly leave that
    // profile on specification 1.0's gate.
    @Test
    fun theDefinitionSwitchPicksTheGateAndStoryPrompts() {
        val staging = ConfigLoader.load("staging")
        val production = ConfigLoader.load("production")
        // Staging tried the third story prompt first (U-14), and production wrote with it from U-17. Staging tried
        // the fourth, which asks about media of uncertain origin (ETH-09), from 2026-12-24, and production writes
        // with it since the owner's word of 2026-12-25 (U-32).
        // Staging tries the sixth story prompt, which carries the owner's four rulings, since 2026-12-25 (U-37).
        // Since 2026-12-27 it tries the tenth: the eighth with the owner's ruling on the world system (U-38).
        // Later that day it tries the eleventh: the tenth with a passage on whose words a sentence may be given to (DEV-53).
        assertEquals(listOf("prompt.gate.v4", "prompt.story.v11"), listOf(GateJob.prompt(staging).name, StoryJob.prompt(staging).name))
        // Production wrote with the eighth for some hours of 2026-12-27 (U-39) and writes with the tenth since the
        // owner's word of that day (U-41: "Tenth, record the miss").
        assertEquals(listOf("prompt.gate.v4", "prompt.story.v10"), listOf(GateJob.prompt(production).name, StoryJob.prompt(production).name))
        assertEquals(listOf(GateDefinition.U12, GateDefinition.U12), listOf(staging.gateDefinition(), production.gateDefinition()))
        // What the tests of the gate's mechanics rely on: gate v4 names a kind and marks a "not yet", as v3 does.
        assertEquals(listOf(true, true), listOf(GateDefinition.U12.namesKinds, GateDefinition.U12.marksNotYet))
        fun profile(definition: String) =
            layers("staging.json" to """{"environment":"staging","release_tag":"world-state-staging","pipeline":{"gate_definition":$definition}}""")
        fun prompts(definition: String) =
            ConfigLoader.load("staging", profile(definition)).let { listOf(GateJob.prompt(it).name, StoryJob.prompt(it).name) }
        assertEquals(listOf("prompt.gate.v1", "prompt.story.v1"), prompts("\"spec-1.0\""))
        // Both of the owner's definitions name a kind for every pass, so both go with the story prompt that reads it.
        assertEquals(listOf("prompt.gate.v2", "prompt.story.v2"), prompts("\"u10\""))
        assertEquals(listOf("prompt.gate.v3", "prompt.story.v2"), prompts("\"u11\""))
        // U-12's gate v4 (DEV-18) goes with the same story prompt.
        assertEquals(listOf("prompt.gate.v4", "prompt.story.v2"), prompts("\"u12\""))
        // So does U-21's gate v5, which is a candidate: it names a kind and marks a "not yet" as v4 does, and
        // neither real profile gates by it (the assertion above holds both at U-12's).
        assertEquals(listOf("prompt.gate.v5", "prompt.story.v2"), prompts("\"u21\""))
        assertEquals(listOf(true, true), listOf(GateDefinition.U21.namesKinds, GateDefinition.U21.marksNotYet))
        assertEquals(GateJob.kinds(GateDefinition.U12), GateJob.kinds(GateDefinition.U21))
        // And gate v6, the same ruling kept to acts of a government (DEV-26): a candidate in the same way.
        assertEquals(listOf("prompt.gate.v6", "prompt.story.v2"), prompts("\"u21b\""))
        assertEquals(listOf(true, true), listOf(GateDefinition.U21B.namesKinds, GateDefinition.U21B.marksNotYet))
        assertEquals(GateJob.kinds(GateDefinition.U12), GateJob.kinds(GateDefinition.U21B))
        // A value the engine does not know is refused as the configuration is read, whatever its type.
        for (bad in listOf("\"u13\"", "\"U11\"", "[\"u11\"]", "11", "true", "null")) {
            assertThrows(bad, ConfigError::class.java) { ConfigLoader.load("staging", profile(bad)) }
        }
    }

    // A shipped prompt version never changes (LLM-10): every verdict and every golden answer kept under its name is
    // an answer to this text. A change to a prompt's text is a new version, with a digest of its own here.
    @Test
    fun theShippedGatePromptsKeepTheirText() {
        fun digest(p: Prompt) = java.security.MessageDigest.getInstance("SHA-256").digest(p.task.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(
            listOf(
                "prompt.gate.v1" to "8e811082484880179c5583fe3a4434f21248666915bb13845255df67f5b70cf2",
                "prompt.gate.v2" to "2ae7cc11c192209f4472e018db3b508db3079b4576dae72ba636a61f0742bb18",
                "prompt.gate.v3" to "fc511ee1bebf43dd34e88cf08fcb70235d2de3fccc69a6df2cf49a8647528d01",
                "prompt.gate.v4" to "2866819d7fa8072fa4618cf2c5aa788bdb8601ee57022882a6115e703ac8100f",
                "prompt.gate.v5" to "bd9ef0a67279701c000a60135740d28a0cc6945eee21bc8256d662afd3ea8916",
                "prompt.gate.v6" to "4d9b97fe9b1cb9c4ddf078bfbf7d09030e2faf23eb2fb9951ab4fca90d0a87c4",
            ),
            listOf(GateJob.PROMPT, GateJob.PROMPT_V2, GateJob.PROMPT_V3, GateJob.PROMPT_V4, GateJob.PROMPT_V5, GateJob.PROMPT_V6).map { it.name to digest(it) },
        )
        // Gate v5 is v4 with one passage added and nothing else changed (U-21): the owner's ruling that an act of one
        // state, province, county or city passes only when it matters beyond that place, with the examples the owner
        // was given. A figure for one place stays under MEASURED_TREND, because the owner kept two such figures
        // passing; only the routine release is named as failing. Taken out again, what is left is v4, word for word.
        // The passage was corrected once, before the prompt had been asked anything (DEV-25); the digest above is the
        // corrected text's, and the first wording's began 0a46055e.
        val wider = " An act of one state, province, county or city (a law, a rule, an order, a budget) is " +
            "world-changing only when it matters beyond that place. A state's constitutional amendment does. A " +
            "county's zoning rule does not. This holds under every kind. A figure for one such place is judged as " +
            "MEASURED_TREND says: it passes when the figure itself shows the shift, and a routine release, such as a " +
            "state's monthly unemployment rate, does not."
        fun flat5(text: String) = text.split(Regex("\\s+")).joinToString(" ")
        assertTrue(wider in flat5(GateJob.PROMPT_V5.task))
        // The rule is on acts: nowhere does the text say that a figure has to matter beyond its place.
        assertFalse("figure for one such place, is world-changing only" in flat5(GateJob.PROMPT_V5.task))
        assertEquals(1, Regex("beyond that place").findAll(flat5(GateJob.PROMPT_V5.task)).count())
        assertEquals(flat5(GateJob.PROMPT_V4.task), flat5(GateJob.PROMPT_V5.task).replace(wider, ""))
        // Gate v6 is v4 with the same one passage, kept to acts of a government (DEV-26): it says whose acts it is
        // about and that it is about such acts only, names what it leaves alone (a plant, a project or a pilot in
        // one place), and repeats v4's example of a rate that a report finds. Taken out again, what is left is v4.
        val kept = " An act of the government of one state, province, county or city (a law, a rule, an order, a budget) is " +
            "world-changing only when it matters beyond that place. A state's constitutional amendment does. A county's " +
            "zoning rule does not. This holds whatever kind the act would be, and it is about such acts only. A plant, a " +
            "project or a pilot in one place is judged as FIRST_OR_PILOT and NEW_NORMAL say: a plant that is now running " +
            "passes even when it is one local plant. A figure for one such place is judged as MEASURED_TREND says: it " +
            "passes when the figure itself shows the shift, as a rate that a report finds to have reached a level does, " +
            "and a routine release, such as a state's monthly unemployment rate, does not."
        assertTrue(kept in flat5(GateJob.PROMPT_V6.task))
        assertEquals(flat5(GateJob.PROMPT_V4.task), flat5(GateJob.PROMPT_V6.task).replace(kept, ""))
        assertEquals(1, Regex("beyond that place").findAll(flat5(GateJob.PROMPT_V6.task)).count())
        assertEquals(
            listOf(GateJob.PROMPT_V4.tier, GateJob.PROMPT_V4.maxTokens, GateJob.PROMPT_V4.reasoning),
            listOf(GateJob.PROMPT_V6.tier, GateJob.PROMPT_V6.maxTokens, GateJob.PROMPT_V6.reasoning),
        )
        assertEquals(
            listOf(GateJob.PROMPT_V4.tier, GateJob.PROMPT_V4.maxTokens, GateJob.PROMPT_V4.reasoning),
            listOf(GateJob.PROMPT_V5.tier, GateJob.PROMPT_V5.maxTokens, GateJob.PROMPT_V5.reasoning),
        )
        // Gate v4 is v3 with three passages added and nothing else changed (DEV-18). Each passage is a ruling the
        // owner gave while reviewing the first golden set. Taken out again, what is left is v3, word for word.
        fun flat(text: String) = text.split(Regex("\\s+")).joinToString(" ")
        val added = listOf(
            " Several states' public systems going offline at once, such as payment systems in five states or " +
                "unemployment sites in seventeen, is such a crisis.",
            " A solar plant that is now running is such a change, even when it is one local plant; construction that " +
                "is just starting is not.",
            " A figure backed by data is measured data, such as an unemployment rate that a report finds. The figure " +
                "must itself show the shift. A warning or a modelled estimate is not measured data, and a routine " +
                "market move does not pass because it has a figure.",
        )
        val v4 = flat(GateJob.PROMPT_V4.task)
        for (passage in added) assertEquals(passage, 1, v4.split(passage).size - 1)
        assertEquals(flat(GateJob.PROMPT_V3.task), added.fold(v4) { text, passage -> text.replace(passage, "") })
        assertEquals(GateJob.PROMPT_V3.maxTokens to GateJob.PROMPT_V3.tier, GateJob.PROMPT_V4.maxTokens to GateJob.PROMPT_V4.tier)
    }

    private fun of(vararg v: JsonObject) = buildJsonObject { put("verdicts", buildJsonArray { v.forEach { add(it) } }) }

    /** One verdict as a model writes it; [notYet] null leaves the field out. */
    private fun answer(id: String, world: Boolean, kind: String?, notYet: JsonElement? = JsonPrimitive(false)) = buildJsonObject {
        put("cluster_id", id); put("is_world_changing", world); put("consequence_kind", kind)
        if (notYet != null) put("not_yet", notYet)
        put("confidence", "MEDIUM"); put("reason", "One sentence."); put("suggested_system", "LABOR_ECONOMY")
        put("looks_tectonic", false); put("is_opinion", false)
    }

    @Test
    fun underTheOwnersDefinitionsAWorldChangingVerdictNamesItsKindAndNoOtherDoes() {
        for (d in listOf(GateDefinition.U10, GateDefinition.U11, GateDefinition.U12)) {
            val ok = GateJob.read(of(answer("a", true, "FIRST_OR_PILOT"), answer("b", false, null)), setOf("a", "b"), d)
            assertTrue(ok.errors.toString(), ok.passed)
            assertEquals(listOf(ConsequenceKind.FIRST_OR_PILOT, null), ok.value.map { it.kind })
            assertFalse("$d: a pass names its kind", GateJob.read(of(answer("a", true, null)), setOf("a"), d).passed)
            assertFalse("$d: a fail names none", GateJob.read(of(answer("a", false, "NEW_NORMAL")), setOf("a"), d).passed)
            assertFalse("$d: the kind is one its prompt lists", GateJob.read(of(answer("a", true, "VIBES")), setOf("a"), d).passed)
        }
        // The sixth kind is U-11's. U-10's prompt never lists it, so an answer that names it there is refused.
        assertFalse(GateJob.read(of(answer("a", true, "VALIDATED_FINDING")), setOf("a"), GateDefinition.U10).passed)
        assertEquals(
            ConsequenceKind.VALIDATED_FINDING,
            GateJob.read(of(answer("a", true, "VALIDATED_FINDING")), setOf("a"), GateDefinition.U11).value.single().kind,
        )
        assertEquals(5, GateJob.kinds(GateDefinition.U10).size)
        assertEquals(6, GateJob.kinds(GateDefinition.U11).size)
        assertEquals(GateJob.kinds(GateDefinition.U11), GateJob.kinds(GateDefinition.U12))
        // Specification 1.0's prompt asks for no kind, and keeps none it is given.
        val specOne = GateJob.read(of(answer("a", true, "NEW_NORMAL")), setOf("a"))
        assertTrue(specOne.passed)
        assertNull(specOne.value.single().kind)
    }

    // U-11: every verdict says whether it failed because nothing has happened yet, and a world-changing one says no.
    @Test
    fun underU11EveryVerdictSaysWhetherItIsNotYet() {
        // U-11's prompt asks it, and so does every later one: the candidate of U-12 keeps the question.
        assertEquals(listOf(GateDefinition.U11, GateDefinition.U12, GateDefinition.U21, GateDefinition.U21B), GateDefinition.entries.filter { it.marksNotYet })
        for (u11 in listOf(GateDefinition.U11, GateDefinition.U12, GateDefinition.U21, GateDefinition.U21B)) {
            val ok = GateJob.read(
                of(answer("a", false, null, JsonPrimitive(true)), answer("b", false, null), answer("c", true, "CHANGE_NOW")),
                setOf("a", "b", "c"), u11,
            )
            assertTrue(ok.errors.toString(), ok.passed)
            assertEquals(listOf(true, false, false), ok.value.map { it.notYet })
            assertFalse("not_yet is required", GateJob.read(of(answer("a", false, null, notYet = null)), setOf("a"), u11).passed)
            assertFalse("not_yet is true or false", GateJob.read(of(answer("a", false, null, JsonPrimitive("true"))), setOf("a"), u11).passed)
            assertFalse("a pass is never not yet", GateJob.read(of(answer("a", true, "CHANGE_NOW", JsonPrimitive(true))), setOf("a"), u11).passed)
        }
        // The earlier prompts never ask, so they keep no mark, whatever the answer carries, and need none.
        for (d in listOf(GateDefinition.U10, GateDefinition.SPEC_1_0)) {
            val earlier = GateJob.read(of(answer("a", false, null, JsonPrimitive(true)), answer("b", false, null, notYet = null)), setOf("a", "b"), d)
            assertTrue("$d: ${earlier.errors}", earlier.passed)
            assertEquals(listOf(false, false), earlier.value.map { it.notYet })
        }
    }

    // U-13 (DEV-20): a "not yet" is recorded article by article. Every article the cluster holds when the gate says
    // so reported only that the act was coming. What joins later carries no record until the gate says "not yet"
    // again, and a record is never renewed: it says when the article was first called a report of the lead-up.
    @Test
    fun aNotYetRecordsEveryArticleTheClusterHoldsAsAReportOfTheLeadUp() {
        fun Store.leadUps() = query("SELECT source_article_id, marked_at, source FROM lead_up_report ORDER BY 1") {
            Triple(it.getString(1), it.getString(2), it.getString(3))
        }
        migratedStore().use { store ->
            store.cluster("c1", firstMinutesAgo = 120, members = 2)
            store.cluster("c2", firstMinutesAgo = 120, members = 3)
            store.cluster("c3", firstMinutesAgo = 120, members = 2)
            gate(store, answering(passing = setOf("c1"), notYet = setOf("c2")))
            // Only the cluster called "not yet": a pass and a plain rejection record nothing.
            val first = listOf("c2-a0", "c2-a1", "c2-a2").map { Triple(it, Utc.format(now), "GATE") }
            assertEquals(first, store.leadUps())
            // Two more articles join, and seven hours on the gate reads the cluster again and says "not yet" again.
            val joined = now.plus(Duration.ofHours(1)).toString()
            for (i in 3..4) {
                store.insertArticle("c2-a$i", "Title $i of c2", "outlet$i.example", joined)
                store.insertMember("c2", "c2-a$i", "SIMILAR", joined)
            }
            store.execute("UPDATE event_cluster SET last_seen_at = ? WHERE id = 'c2'", joined)
            val later = now.plus(Duration.ofHours(7))
            clock.instant = later
            assertEquals(1L, gate(store, answering(notYet = setOf("c2"))).counts["not_yet"])
            assertEquals(first + listOf("c2-a3", "c2-a4").map { Triple(it, Utc.format(later), "GATE") }, store.leadUps())
        }
        // A definition whose prompt does not ask records nothing, whatever the model volunteers.
        clock.instant = now
        migratedStore().use { store ->
            store.cluster("c2", firstMinutesAgo = 120, members = 3)
            gate(store, answering(notYet = setOf("c2")), definition("u10"))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM lead_up_report"))
        }
    }

    @Test
    fun theKindAndTheNotYetMarkAreStoredBesideTheirVerdict() {
        fun Store.kinds() = query("SELECT g.cluster_id, k.kind FROM gate_kind k JOIN gate_verdict g ON g.id = k.verdict_id") { it.getString(1) to it.getString(2) }
        fun Store.notYet() = query("SELECT g.cluster_id FROM gate_not_yet n JOIN gate_verdict g ON g.id = n.verdict_id ORDER BY 1") { it.getString(1) }
        // U-11, which staging runs.
        migratedStore().use { store ->
            for (c in listOf("c1", "c2", "c3")) store.cluster(c, firstMinutesAgo = 120)
            val net = answering(passing = setOf("c1"), notYet = setOf("c2"))
            val record = gate(store, net)
            // What was asked, and not only what was recorded: the request carries U-11's task, under its own name.
            val body = net.calls.single().body!!.toString(Charsets.UTF_8)
            for (asked in listOf("Something has to have happened", "a stopgap or an extension", "VALIDATED_FINDING", "not_yet")) {
                assertTrue(asked, body.contains(asked))
            }
            assertEquals(listOf("prompt.gate.v3"), store.query("SELECT DISTINCT prompt FROM model_call") { it.getString(1) })
            assertEquals(listOf("prompt.gate.v3"), store.query("SELECT DISTINCT prompt FROM gate_verdict") { it.getString(1) })
            assertEquals(listOf("c1" to "CHANGE_NOW"), store.kinds())
            assertEquals(listOf("c2"), store.notYet())
            assertEquals(1L, record.counts["not_yet"])
        }
        // U-10: the kind, and no mark, even when the model volunteers one.
        migratedStore().use { store ->
            for (c in listOf("c1", "c2")) store.cluster(c, firstMinutesAgo = 120)
            val net = answering(passing = setOf("c1"), notYet = setOf("c2"))
            val record = gate(store, net, definition("u10"))
            val body = net.calls.single().body!!.toString(Charsets.UTF_8)
            assertTrue(body.contains("consequence_kind"))
            for (notAsked in listOf("Something has to have happened", "VALIDATED_FINDING", "not_yet")) assertFalse(notAsked, body.contains(notAsked))
            assertEquals(listOf("prompt.gate.v2"), store.query("SELECT DISTINCT prompt FROM gate_verdict") { it.getString(1) })
            assertEquals(listOf("c1" to "CHANGE_NOW"), store.kinds())
            assertEquals(emptyList<String>(), store.notYet())
            assertFalse(record.counts.containsKey("not_yet"))
        }
        // Specification 1.0: neither.
        migratedStore().use { store ->
            for (c in listOf("c1", "c2")) store.cluster(c, firstMinutesAgo = 120)
            val net = answering(passing = setOf("c1"), notYet = setOf("c2"))
            val record = gate(store, net, definition("spec-1.0"))
            assertFalse(net.calls.single().body!!.toString(Charsets.UTF_8).contains("consequence_kind"))
            assertEquals(listOf("prompt.gate.v1"), store.query("SELECT DISTINCT prompt FROM model_call") { it.getString(1) })
            assertEquals(listOf("prompt.gate.v1"), store.query("SELECT DISTINCT prompt FROM gate_verdict") { it.getString(1) })
            assertEquals(0L, store.long("SELECT COUNT(*) FROM gate_kind"))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM gate_not_yet"))
            assertFalse(record.counts.containsKey("not_yet"))
        }
    }

    // U-12: a pass counts only when the gate now deployed gave it. When the definition moves, what an earlier prompt
    // passed and nobody has written up is read again. A story already written stands, and so does a rejection.
    @Test
    fun aPassFromAnEarlierGateIsReadAgainUnlessItHasAStory() {
        migratedStore().use { store ->
            for (id in listOf("old-pass", "old-pass-with-story", "old-reject", "own-pass")) store.cluster(id, firstMinutesAgo = 600)
            // One the earlier gate rejected has doubled since: it is read once more, as it always was, and for that reason.
            store.cluster("old-reject-doubled", firstMinutesAgo = 600, members = 2)
            store.verdict("old-pass", members = 1, passed = true, prompt = "prompt.gate.v1")
            store.verdict("old-pass-with-story", members = 1, passed = true, prompt = "prompt.gate.v1")
            store.verdict("old-reject", members = 1, passed = false, prompt = "prompt.gate.v1")
            store.verdict("old-reject-doubled", members = 1, passed = false, prompt = "prompt.gate.v1")
            store.verdict("own-pass", members = 1, passed = true)
            store.execute("PRAGMA foreign_keys = OFF")
            store.execute("UPDATE event_cluster SET story_id = 'st-1' WHERE id = 'old-pass-with-story'")
            val due = GateJob.due(store, config(), now)
            // The earlier gate's pass comes after everything else that is due.
            assertEquals(listOf("old-reject-doubled" to false, "old-pass" to true), due.map { it.id to it.earlierPass })
            // Under the definition whose prompt gave them, those passes stand, and staging's own is the earlier one.
            assertEquals(listOf("old-reject-doubled", "own-pass"), GateJob.due(store, definition("spec-1.0"), now).map { it.id }.sorted())
            // The deployed gate reads them and says no: the run counts the earlier pass apart from the rest.
            store.execute("INSERT INTO review_task (cluster_id, kind, status, reason, members, created_at) VALUES ('old-pass', 'CORROBORATION', 'OPEN', 'r', 1, ?)", ago(30))
            val record = gate(store, answering())
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(listOf(2L, 1L, 2L, 0L), listOf("due", "earlier_passes_due", "gated", "passed").map { record.counts[it] })
            assertEquals(emptyList<String>(), GateJob.due(store, config(), now).map { it.id })
            assertEquals("a hold that waited on the earlier pass ends with it", "RESOLVED", store.string("SELECT status FROM review_task WHERE cluster_id = 'old-pass'"))
        }
    }

    // U-12, from the review of that rule: the earlier gate's passes come after everything else that is due, however
    // lately they were seen, so they never take a run's places from news the gate has not read. Production had 645 of
    // them on the day its definition moved, many still gaining articles, and room for 120 clusters a run.
    @Test
    fun earlierPassesAreReadAfterTheNewsTheGateHasNotRead() {
        migratedStore().use { store ->
            // Three earlier passes seen 5, 10 and 20 minutes ago, and two clusters nobody has read, last seen an hour and more ago.
            store.cluster("old-pass-1", firstMinutesAgo = 600, lastMinutesAgo = 5)
            store.cluster("old-pass-2", firstMinutesAgo = 600, lastMinutesAgo = 10)
            store.cluster("old-pass-3", firstMinutesAgo = 600, lastMinutesAgo = 20)
            store.cluster("never-read-1", firstMinutesAgo = 61)
            store.cluster("never-read-2", firstMinutesAgo = 90)
            for (i in 1..3) store.verdict("old-pass-$i", members = 1, passed = true, prompt = "prompt.gate.v1")
            assertEquals(
                listOf("never-read-1", "never-read-2", "old-pass-1", "old-pass-2", "old-pass-3"),
                GateJob.due(store, config(), now).map { it.id },
            )
            // With room for three clusters, both unread ones are read, and one earlier pass with them.
            val record = gate(store, answering(), config("gate_clusters_per_request" to 3, "gate_requests_per_run" to 1))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(
                listOf("never-read-1", "never-read-2", "old-pass-1"),
                store.query("SELECT cluster_id FROM gate_verdict WHERE prompt = 'prompt.gate.v3' ORDER BY cluster_id") { it.getString(1) },
            )
            assertEquals(listOf(5L, 3L, 3L), listOf("due", "earlier_passes_due", "gated").map { record.counts[it] })
        }
    }

    // A cluster that failed is read once more when it has doubled. The deployed gate gives that reading once, whatever
    // an earlier definition's prompt had said: an earlier pass it rejects at one article is not closed for good.
    @Test
    fun theDeployedGateReadsAGrownClusterOnceMoreWhateverEarlierGatesSaid() {
        fun Store.due() = GateJob.due(this, config(), now).map { it.id }
        migratedStore().use { store ->
            store.cluster("was-passed", firstMinutesAgo = 600, members = 10)
            store.verdict("was-passed", members = 1, passed = true, at = now.minus(Duration.ofHours(5)), prompt = "prompt.gate.v1")
            store.verdict("was-passed", members = 1, passed = false, at = now.minus(Duration.ofHours(3)))
            store.cluster("only-this-gate", firstMinutesAgo = 600, members = 10)
            store.verdict("only-this-gate", members = 1, passed = false, at = now.minus(Duration.ofHours(3)))
            assertEquals(listOf("only-this-gate", "was-passed"), store.due().sorted())
            // That was the one more reading: a second verdict of the deployed gate ends it, however the cluster grows.
            store.verdict("was-passed", members = 4, passed = false, at = now.minus(Duration.ofHours(1)))
            store.verdict("only-this-gate", members = 4, passed = false, at = now.minus(Duration.ofHours(1)))
            assertEquals(emptyList<String>(), store.due())
        }
    }

    // U-11: "None of these pass until the act itself happens." So a cluster rejected as not yet is read again when it
    // gains new articles, because the act's own reports may be what joined it, even days later.
    @Test
    fun underU11AClusterRejectedAsNotYetIsReadAgainWhenItGainsNewArticles() {
        var n = 0
        fun Store.grow(cluster: String, by: Int, rule: String = "SIMILAR") = repeat(by) {
            val a = "$cluster-more-${n++}"
            insertArticle(a, "More on $cluster", "more$n.example", ago(10))
            insertMember(cluster, a, rule, ago(10))
        }
        fun Store.due(cfg: EffectiveConfig = config()) = GateJob.due(this, cfg, now).map { it.id }.sorted()
        fun hoursAgo(h: Long) = now.minus(Duration.ofHours(h))
        val none = emptyList<String>()
        migratedStore().use { store ->
            store.cluster("deal", firstMinutesAgo = 600, members = 8)
            store.verdict("deal", members = 8, passed = false, at = hoursAgo(7), notYet = true)
            assertEquals("nothing new", none, store.due())
            store.grow("deal", 1)
            assertEquals("one new article is not two", none, store.due())
            store.grow("deal", 3, rule = "COPY")
            assertEquals("more stations carrying one headline say nothing new", none, store.due())
            store.grow("deal", 1)
            assertEquals("two new articles, well short of double", listOf("deal"), store.due())
            // Only U-11 keeps looking: under U-10 the same cluster waits until it has doubled.
            assertEquals(none, store.due(definition("u10")))
            store.grow("deal", 3, rule = "COPY")
            assertEquals("16 members are double 8, copies and all, as that rule always counted", listOf("deal"), store.due(definition("u10")))
        }
        migratedStore().use { store ->
            // Readings are spaced: a verdict an hour old waits, however much has arrived.
            store.cluster("soon", firstMinutesAgo = 600, members = 8)
            store.verdict("soon", members = 8, passed = false, at = hoursAgo(1), notYet = true)
            store.grow("soon", 4)
            assertEquals(none, store.due())
            assertEquals("pipeline.gate_not_yet_hours sets the spacing", listOf("soon"), store.due(config("gate_not_yet_hours" to 1)))
            // There is no count to run out: the act may come days after the first reading.
            store.cluster("long", firstMinutesAgo = 3000, lastMinutesAgo = 10, members = 30)
            for (h in listOf(40L, 30L, 20L, 7L)) store.verdict("long", members = 30, passed = false, at = hoursAgo(h), notYet = true)
            store.grow("long", 2)
            assertEquals(listOf("long"), store.due())
        }
        migratedStore().use { store ->
            // It is the newest verdict's mark that counts: a cluster last rejected for another reason is not read on.
            store.cluster("cooled", firstMinutesAgo = 3000, lastMinutesAgo = 10, members = 6)
            store.verdict("cooled", members = 3, passed = false, at = hoursAgo(20), notYet = true)
            store.verdict("cooled", members = 6, passed = false, at = hoursAgo(7))
            store.grow("cooled", 2)
            assertEquals(none, store.due())
            // A rejection for any other reason keeps the old rule under U-11 too: once more, and only when doubled.
            store.cluster("plain", firstMinutesAgo = 600, members = 3)
            store.verdict("plain", members = 3, passed = false, at = hoursAgo(7))
            store.grow("plain", 2)
            assertEquals(none, store.due())
            store.grow("plain", 1)
            assertEquals(listOf("plain"), store.due())
            // A single article that becomes two has doubled, which the old rule already read again.
            store.cluster("one", firstMinutesAgo = 600, members = 1)
            store.verdict("one", members = 1, passed = false, at = hoursAgo(7), notYet = true)
            store.grow("one", 1)
            assertEquals(listOf("one", "plain"), store.due())
            // And once the act is reported and the cluster passes, it is never read again.
            store.cluster("done", firstMinutesAgo = 600, members = 8)
            store.verdict("done", members = 8, passed = false, at = hoursAgo(20), notYet = true)
            store.verdict("done", members = 10, passed = true, at = hoursAgo(7))
            store.grow("done", 5)
            assertEquals(listOf("one", "plain"), store.due())
        }
    }
}

package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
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
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class GateTest {

    private val now = Instant.parse("2026-12-13T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "fedcba9876543210".repeat(4)).joinToString("-")

    private fun config(vararg pipeline: Pair<String, Int>): EffectiveConfig {
        if (pipeline.isEmpty()) return ConfigLoader.load("staging")
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val p = JsonObject((staging["pipeline"] as? JsonObject).orEmpty() + pipeline.map { it.first to JsonPrimitive(it.second) })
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

    private fun Store.verdict(cluster: String, members: Int, passed: Boolean, at: Instant = now.minus(Duration.ofHours(1))) =
        execute(
            """
            INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model)
            VALUES (?, ?, ?, ?, 'HIGH', 'r', 'TECH_AI', 0, 0, 'prompt.gate.v1', 'm:free')
            """,
            cluster, at, members, passed,
        )

    private fun verdictJson(id: String, world: Boolean = false, opinion: Boolean = false) = buildJsonObject {
        put("cluster_id", id); put("is_world_changing", world); put("confidence", "MEDIUM")
        put("reason", "One sentence."); put("suggested_system", "LABOR_ECONOMY")
        put("looks_tectonic", false); put("is_opinion", opinion)
    }

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    /** A model that gives every cluster in the request a verdict; ids listed in [passing] pass. */
    private fun answering(passing: Set<String> = emptySet()) = FakeTransport { call ->
        val user = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["messages"]!!.jsonArray[1]
            .jsonObject["content"]!!.jsonPrimitive.content
        val clusters = Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["CLUSTERS"]!!.jsonArray
        val ids = clusters.map { it.jsonObject["id"]!!.jsonPrimitive.content }
        completion(buildJsonObject { put("verdicts", buildJsonArray { ids.forEach { add(verdictJson(it, world = it in passing)) } }) }.toString())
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
            assertEquals(listOf(listOf("c1", 1, 0, "prompt.gate.v1"), listOf("c2", 2, 1, "prompt.gate.v1"),
                listOf("c3", 3, 0, "prompt.gate.v1"), listOf("c4", 4, 0, "prompt.gate.v1")), rows)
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
            assertEquals("gate: no verdicts in the last 24 hours.", GateJob.summary(store, config(), now))
            for (i in 1..60) { store.cluster("c$i", firstMinutesAgo = 200); store.verdict("c$i", 1, passed = i <= 6) }
            assertEquals("gate: 60 verdicts in the last 24 hours, 6 passed (10%), inside the 5–20% band.", GateJob.summary(store, config(), now))
            store.execute("UPDATE gate_verdict SET passed = 1")
            assertEquals(
                "gate: 60 verdicts in the last 24 hours, 60 passed (100%), OUTSIDE the 5–20% band, so the gate prompt needs a review (§9.5).",
                GateJob.summary(store, config(), now),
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
        }
        migratedStore().use { store ->
            for (i in 1..10) { store.cluster("c$i", firstMinutesAgo = 200); store.verdict("c$i", 1, passed = true) }
            assertNull(GateJob.passRate(store, config(), now).third)
        }
    }
}

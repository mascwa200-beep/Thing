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

/**
 * A story's reports are each read by the gate by itself before the story is written (DEV-55).
 *
 * On 2026-12-27 production held a pass as a single source: "Trump Executive Order Bans Money Transfers to Somalia".
 * A second outlet's report joined the cluster, "Trump moves to ban US money transfers to Somalia via executive
 * order", whose text says the order would soon be signed. It lifted the hold, and the story said the order was
 * signed. The fixtures below are that case in small.
 */
class ReportsAloneTest : StoryFixtures() {
    private val coming = "President moves to ban the transfers by executive order"

    /** A cluster the gate passed on one Tier 3 report and held as a single source; then a second outlet's report joined it. */
    private fun Store.heldActWithAJoiner(title: String = coming) {
        passed("c-1", "TIER_3", read = false)
        execute(
            "INSERT INTO review_task (kind, cluster_id, members, created_at, reason, status) " +
                "VALUES ('CORROBORATION', 'c-1', 1, ?, 'A single Tier 3 source (§9.4): held until it is corroborated.', 'OPEN')",
            ago(29),
        )
        insertArticle("c-1-b", title, "b.example", ago(10))
        execute("UPDATE source_article SET tier = 'TIER_3' WHERE id = 'c-1-b'")
        insertMember("c-1", "c-1-b", "SIMILAR", ago(5))
        execute("UPDATE event_cluster SET last_seen_at = ? WHERE id = 'c-1'", ago(5))
    }

    private fun verdict(id: String, world: Boolean, notYet: Boolean) = buildJsonObject {
        put("cluster_id", id); put("is_world_changing", world); put("confidence", "HIGH")
        put("consequence_kind", if (world) "CHANGE_NOW" else null)
        put("not_yet", notYet)
        put("reason", if (notYet) "Only announced: the order has not been signed." else "One sentence."); put("suggested_system", "LABOR_ECONOMY")
        put("looks_tectonic", false); put("is_opinion", false)
    }

    /** What a request to the gate held: each item's id with its headlines. */
    private fun items(call: HttpCall): List<Pair<String, List<String>>> {
        val user = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonPrimitive.content
        return Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["CLUSTERS"]!!.jsonArray.map { c ->
            c.jsonObject["id"]!!.jsonPrimitive.content to c.jsonObject["articles"]!!.jsonArray.map { it.jsonObject["title"]!!.jsonPrimitive.content }
        }
    }

    /** A gate asked about reports one by one: ids in [notYet] are "not yet", ids in [acts] pass, and the rest are no news by themselves. */
    private fun gateSaying(notYet: Set<String> = emptySet(), acts: Set<String> = emptySet()) = FakeTransport { call ->
        completion(buildJsonObject {
            put("verdicts", buildJsonArray { items(call).forEach { (id, _) -> add(verdict(id, world = id in acts, notYet = id in notYet)) } })
        }.toString())
    }

    private fun gate(store: Store, net: Transport, config: EffectiveConfig = this.config) =
        JobRunner(store, config, clock, null).run(GateJob.NAME, GateJob.TIMEOUT, GateJob(net, key) {})

    /** Staging's profile with one section's key set otherwise. */
    private fun staging(section: String, key: String, value: JsonPrimitive): EffectiveConfig {
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val s = JsonObject((staging[section] as? JsonObject).orEmpty() + (key to value))
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(staging + (section to s)).toString()))
    }

    @Test
    fun aReportThatJoinsAHeldActIsReadByItselfAndALeadUpDoesNotLiftTheHold() {
        migratedStore().use { store ->
            store.heldActWithAJoiner()
            assertEquals(listOf("c-1"), StoryJob.waiting(store, config, now))
            // The report the pass was given to by itself needs no second reading. The one that joined does.
            assertEquals("c-1-a0", ReportsAlone.passedAlone(store, "c-1"))
            assertEquals(listOf("c-1-b"), ReportsAlone.unread(store, config, "c-1").map { it.articleId })
            val net = gateSaying(notYet = setOf("c-1-b"))
            val read = gate(store, net)
            assertEquals(read.error, JobStatus.OK, read.status)
            assertEquals("${read.counts}", listOf(0L, 1L, 1L, 1L), listOf("due", "read_alone", "alone_not_yet", "requests").map { read.counts[it] })
            // It was asked as a cluster of one, under its own id, with its own headline and nothing else.
            assertEquals(listOf("c-1-b" to listOf(coming)), net.calls.flatMap { items(it) })
            assertEquals(
                listOf("c-1-b", "c-1", "0", "1", GateJob.prompt(config).name),
                store.query("SELECT source_article_id, cluster_id, passed, not_yet, prompt FROM report_reading") { r -> (1..5).map { r.getString(it) } }.single(),
            )
            assertEquals(listOf("c-1-b" to "GATE"), store.query("SELECT source_article_id, source FROM lead_up_report") { it.getString(1) to it.getString(2) })
            // The cluster's own verdict is as it was and none was added: the gate's pass rate counts clusters.
            assertEquals(listOf("c-1" to "1"), store.query("SELECT cluster_id, passed FROM gate_verdict") { it.getString(1) to it.getString(2) })
            // The story job counts the act's reports: one Tier 3 outlet. The hold stands, and the writer is not asked.
            val story = network(draft())
            val record = run(store, story)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals("${record.counts}", listOf(1L, 0L, 0L), listOf("corroboration_holds", "written", "requests").map { record.counts[it] })
            assertEquals(0, asked(story))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
            assertEquals(listOf("CORROBORATION" to "2"), store.query("SELECT kind, members FROM review_task WHERE status = 'OPEN'") { it.getString(1) to it.getString(2) })
            // A report is read once: the next run's gate has nothing to ask.
            assertEquals(JobStatus.SKIPPED, gate(store, NoNetwork).status)
        }
    }

    // Only a "not yet" keeps a report from counting. A report of the act lifts the hold, and so does one that is no
    // news by itself: it may still be a second source.
    @Test
    fun aReportOfTheActLiftsTheHoldAndSoDoesOneThatIsNoNewsByItself() {
        for (acts in listOf(setOf("c-1-b"), emptySet())) {
            modelCalls = 0
            migratedStore().use { store ->
                store.heldActWithAJoiner("President signs order banning the transfers")
                val read = gate(store, gateSaying(acts = acts))
                assertEquals("${read.counts}", listOf(1L, 0L), listOf("read_alone", "alone_not_yet").map { read.counts[it] })
                assertEquals(0L, store.long("SELECT COUNT(*) FROM lead_up_report"))
                val record = run(store, network(draft()))
                assertEquals("${record.error} ${record.counts}", listOf(1L, 1L), listOf("written", "unconfirmed").map { record.counts[it] })
                assertEquals(listOf("c-1-a0" to 1, "c-1-b" to 1), sources(store))
            }
        }
    }

    @Test
    fun whereTheSwitchIsOffNothingIsReadAndTheSecondOutletLiftsTheHoldAsBefore() {
        migratedStore().use { store ->
            store.heldActWithAJoiner()
            val off = staging("pipeline", ReportsAlone.KEY, JsonPrimitive(false))
            assertEquals(JobStatus.SKIPPED, gate(store, NoNetwork, off).status)
            val record = run(store, network(draft()), off)
            assertEquals("${record.error} ${record.counts}", 1L, record.counts["written"])
            assertNull(record.counts["awaiting_readings"])
            assertEquals(0L, store.long("SELECT COUNT(*) FROM report_reading"))
        }
        // Staging reads reports by themselves. Production does not, until the owner has seen what it does to the pace.
        assertEquals(listOf(true, false), listOf("staging", "production").map { ReportsAlone.on(ConfigLoader.load(it)) })
        // It needs a gate that marks "not yet": under the first definition nothing says a report is of the lead-up.
        assertFalse(ReportsAlone.on(definition("spec-1.0")))
    }

    // A request the day's ceiling stops is no reading: nothing is kept. And while a report is unread its story waits.
    @Test
    fun aStoryWaitsWhileOneOfItsReportsIsUnreadAndARequestNotAnsweredIsNoReading() {
        migratedStore().use { store ->
            store.heldActWithAJoiner()
            val net = gateSaying(notYet = setOf("c-1-b"))
            val read = gate(store, net, staging("models", "daily_request_ceiling", JsonPrimitive(0)))
            assertEquals(read.error, JobStatus.OK, read.status)
            assertEquals("${read.counts}", listOf(0L, 0L), listOf("read_alone", "requests").map { read.counts[it] })
            assertEquals(0, net.calls.size)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM report_reading") + store.long("SELECT COUNT(*) FROM lead_up_report"))
            // The story job writes nothing from the cluster and holds nothing: it waits for the next run's gate.
            val story = network(draft())
            val record = run(store, story)
            assertEquals("${record.counts}", listOf(1L, 0L, 0L), listOf("awaiting_readings", "written", "corroboration_holds").map { record.counts[it] })
            assertEquals(0, asked(story))
            assertEquals(listOf("CORROBORATION" to "1"), store.query("SELECT kind, members FROM review_task WHERE status = 'OPEN'") { it.getString(1) to it.getString(2) })
            assertEquals(listOf("c-1"), StoryJob.waiting(store, config, now))
        }
    }

    // The two reports in one cluster when the gate first read it, as on staging on 2026-12-28: read together, they passed.
    @Test
    fun reportsTheGatePassedTogetherAreEachReadByThemselves() {
        migratedStore().use { store ->
            store.passed("c-2", "TIER_3", "TIER_3", read = false)
            assertNull(ReportsAlone.passedAlone(store, "c-2"))
            assertEquals(listOf("c-2-a0", "c-2-a1"), ReportsAlone.unread(store, config, "c-2").map { it.articleId }.sorted())
            val read = gate(store, gateSaying(notYet = setOf("c-2-a1"), acts = setOf("c-2-a0")))
            assertEquals("${read.counts}", listOf(2L, 1L, 1L), listOf("read_alone", "alone_not_yet", "requests").map { read.counts[it] })
            val story = network(draft())
            val record = run(store, story)
            assertEquals("${record.counts}", listOf(1L, 0L), listOf("corroboration_holds", "written").map { record.counts[it] })
            assertEquals(0, asked(story))
        }
        // Every one of them read as the lead-up: none reports the act, and the cluster is held until a report of it joins.
        modelCalls = 0
        migratedStore().use { store ->
            store.passed("c-2", "TIER_2", "TIER_2", read = false)
            gate(store, gateSaying(notYet = setOf("c-2-a0", "c-2-a1")))
            assertFalse(StoryJob.actOnly(store, "c-2"))
            assertTrue(ReportsAlone.noneReportsTheAct(store, "c-2"))
            val story = network(draft())
            val held = run(store, story)
            assertEquals("${held.counts}", listOf(1L, 0L), listOf("lead_up_holds", "written").map { held.counts[it] })
            assertEquals(0, asked(story))
            assertEquals(listOf("HOLD" to ReportsAlone.NONE), store.query("SELECT kind, reason FROM review_task WHERE status = 'OPEN'") { it.getString(1) to it.getString(2) })
            // A report of the act joins. It is read by itself, and the story is built from it alone.
            store.insertArticle("c-2-act", "Estonia approves pay transparency law", "wire.example", ago(3))
            store.execute("UPDATE source_article SET tier = 'TIER_1' WHERE id = 'c-2-act'")
            store.insertMember("c-2", "c-2-act", "SIMILAR", ago(2))
            val read = gate(store, gateSaying(acts = setOf("c-2-act")))
            assertEquals("${read.counts}", listOf(1L, 0L), listOf("read_alone", "alone_not_yet").map { read.counts[it] })
            val written = run(store, story)
            assertEquals("${written.error} ${written.counts}", 1L, written.counts["written"])
            assertEquals(listOf("c-2-act" to 1), sources(store))
        }
    }
}

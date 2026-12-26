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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** The merge judge's golden set (DEV-15, LLM-10): real pairs, read strictly, run through the prompt as deployed. */
class GoldenMergeTest {

    private val now = Instant.parse("2026-12-16T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "13579bdf02468ace".repeat(4)).joinToString("-")
    /**
     * Staging with the judge's prompt named, ten pairs a request and [golden] requests a run where given: a set
     * scores one version of the prompt, and these tests count requests, whatever staging's own numbers are.
     */
    private fun staging(merge: String, golden: Int? = null): EffectiveConfig {
        val file = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val pipeline = JsonObject(file["pipeline"]!!.jsonObject + ("merge_prompt" to JsonPrimitive(merge)) + ("merge_pairs_per_request" to JsonPrimitive(10)))
        val runs = if (golden == null) file["golden"]!! else JsonObject(file["golden"]!!.jsonObject + ("requests_per_run" to JsonPrimitive(golden)))
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(file + ("pipeline" to pipeline) + ("golden" to runs)).toString()))
    }

    private val staging = staging("v1")

    /** [n] pairs; pair i is one event when [same] says so, and its headlines say which, for the fake judge. */
    private fun set(n: Int, reviewed: Boolean = false, same: (Int) -> Boolean = { it % 3 != 0 }) = MergeSet(
        "test-pairs", reviewed,
        (1..n).map { i ->
            fun side(title: String) = ClusterMerge.Side(1, listOf(ClusterMerge.Headline("2026-12-16 09:00", title)))
            MergeCase("p$i", side("Event $i, first report"), side(if (same(i)) "Event $i, second report" else "Another event"), same(i))
        },
    )

    /**
     * A judge that says "same" exactly when both sides name the same event, except for the pairs in [wrong]. It
     * names the lead-up side [sides] gives for a pair, which the second prompt asks for and the first reads past.
     */
    private fun judge(wrong: Set<String> = emptySet(), sides: Map<String, String> = emptyMap()) = FakeTransport { call ->
        val user = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["messages"]!!.jsonArray[1]
            .jsonObject["content"]!!.jsonPrimitive.content
        val pairs = Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["PAIRS"]!!.jsonArray
        val answers = buildJsonArray {
            for (p in pairs) {
                val id = p.jsonObject["pair_id"]!!.jsonPrimitive.content
                val truth = "Another" !in p.jsonObject["b"]!!.jsonObject["headlines"]!!.jsonArray.single().jsonObject["title"]!!.jsonPrimitive.content
                add(buildJsonObject { put("pair_id", id); put("same_event", if (id in wrong) !truth else truth); put("lead_up", sides[id]); put("reason", "One sentence.") })
            }
        }
        json(200, buildJsonObject {
            put("choices", buildJsonArray {
                add(buildJsonObject { put("message", buildJsonObject { put("content", buildJsonObject { put("pairs", answers) }.toString()) }) })
            })
        }.toString())
    }

    private fun golden(store: Store, net: Transport, set: MergeSet?, cfg: EffectiveConfig = staging, k: String? = key, also: MergeSet? = null) =
        JobRunner(store, cfg, clock, null).run(GoldenMergeJob.NAME, GoldenMergeJob.TIMEOUT, GoldenMergeJob(net, k, {}) { listOfNotNull(set, also) })

    @Test
    fun theBundledSetHoldsRealPairsOfBothAnswers() {
        val set = GoldenMergeJob.load(staging).single()
        assertEquals("merge-v1", set.name)
        assertEquals(153, set.cases.size)
        assertEquals(153, set.cases.map { it.id }.toSet().size)
        val sides = set.cases.flatMap { listOf(it.a, it.b) }
        assertTrue(sides.all { it.headlines.size in 1..4 && it.articles >= it.headlines.size })
        // F-02: headlines and their times only, never article text.
        assertTrue(sides.flatMap { it.headlines }.all { it.title.length < 300 && '\n' !in it.title && it.published.startsWith("2026-12-1") })
        assertEquals(111, set.cases.count { it.same })
        // The two pairs whose label the prompt's own rules contradict are left out (the set's note says why).
        assertTrue(set.cases.none { it.id == "p007" || it.id == "p033" })
        assertFalse(set.reviewed)
    }

    @Test
    fun theLivePairsAreKeptButNoJobRunsThemYet() {
        // DEV-15, U-12: the pairs the first prompt had answered on staging, labelled afterwards by two blind
        // labelers. That prompt's own answers chose them, so they cannot score it. The set waits for the second
        // version of the prompt (DEV-17), and until then it is a file that parses and nothing more.
        val set = MergeSet.bundled("merge-live-v1")!!
        assertEquals("merge-live-v1", set.name)
        assertEquals(176, set.cases.size)
        assertEquals(176, set.cases.map { it.id }.toSet().size)
        assertEquals(165, set.cases.count { it.same })
        val sides = set.cases.flatMap { listOf(it.a, it.b) }
        assertTrue(sides.all { it.headlines.size in 1..4 && it.articles >= it.headlines.size })
        // F-02: headlines and their times only, never article text.
        assertTrue(sides.flatMap { it.headlines }.all { it.title.length < 300 && '\n' !in it.title && it.published.startsWith("2026-12-1") })
        assertFalse(set.reviewed)
        assertFalse("merge-live-v1" in MergeSet.BUNDLED)
        assertEquals(listOf("merge-v1"), GoldenMergeJob.load(staging).map { it.name })
    }

    // U-13, U-14: the second prompt's sets are the same pairs, labelled again by two blind labelers before that
    // prompt was in the engine, with the lead-up side for the pairs that have one.
    @Test
    fun theSecondPromptsSetsAreTheSamePairsLabelledAgain() {
        val (pairs, live) = GoldenMergeJob.load(staging("v2"))
        assertEquals(listOf("merge-v2", "merge-live-v2"), listOf(pairs.name, live.name))
        assertEquals(listOf(149, 109, 176, 165), listOf(pairs.cases.size, pairs.cases.count { it.same }, live.cases.size, live.cases.count { it.same }))
        assertEquals(mapOf("p090" to "b"), pairs.cases.filter { it.leadUp != null }.associate { it.id to it.leadUp })
        assertEquals(mapOf("L225" to "a"), live.cases.filter { it.leadUp != null }.associate { it.id to it.leadUp })
        assertFalse(pairs.reviewed || live.reviewed)
        // The same questions as the first prompt's sets, so the two versions are scored on the same pairs.
        fun questions(set: MergeSet) = set.cases.associate { it.id to ClusterMerge.inputOf(listOf(it.question)) }
        val first = questions(MergeSet.bundled("merge-v1")!!)
        assertEquals(emptyMap<String, String>(), questions(pairs).filter { (id, q) -> first[id] != q })
        assertEquals(questions(MergeSet.bundled("merge-live-v1")!!), questions(live))
        // The rows not taken as labelled, and why, are in the set's own note.
        assertEquals(setOf("p131", "p141", "p150", "p158"), first.keys - questions(pairs).keys)
        val sides = (pairs.cases + live.cases).flatMap { listOf(it.a, it.b) }
        assertTrue(sides.flatMap { it.headlines }.all { it.title.length < 300 && '\n' !in it.title && it.published.startsWith("2026-12-1") })
    }

    // U-20: the owner ruled that a round-up of several stories is the same event as a story in it, and said of the
    // two pairs that plainly are one: "Relabel the two". The third prompt's sets are the second's with those two rows
    // changed, fixed before that prompt is written. Nothing else differs, and the second prompt's sets stand as they
    // were: they score that prompt by the rule it states.
    @Test
    fun theThirdPromptsSetsAreTheSecondsWithTheOwnersTwoRows() {
        for ((third, second, row) in listOf(Triple(MergeSet.MERGE_V3, MergeSet.MERGE_V2, "p144"), Triple(MergeSet.MERGE_LIVE_V3, MergeSet.MERGE_LIVE_V2, "L207"))) {
            val new = MergeSet.bundled(third)!!
            val old = MergeSet.bundled(second)!!
            assertEquals(third, new.name)
            fun questions(set: MergeSet) = set.cases.associate { it.id to ClusterMerge.inputOf(listOf(it.question)) }
            assertEquals(questions(old), questions(new))
            assertEquals(old.cases.map { it.id to it.leadUp }, new.cases.map { it.id to it.leadUp })
            assertEquals("$third against $second", mapOf(row to true), new.reference.filter { (id, same) -> old.reference[id] != same })
            assertEquals(false, old.reference[row])
            assertFalse(new.reviewed)
        }
        assertEquals(listOf(110, 166), listOf(MergeSet.MERGE_V3, MergeSet.MERGE_LIVE_V3).map { name -> MergeSet.bundled(name)!!.cases.count { it.same } })
        // They score the third prompt and no other. Staging deployed it until the fourth (DEV-31).
        for (v in listOf("v1", "v2", "v4")) assertTrue(GoldenMergeJob.load(staging(v)).none { it.name == MergeSet.MERGE_V3 || it.name == MergeSet.MERGE_LIVE_V3 })
        assertEquals(listOf(MergeSet.MERGE_V3, MergeSet.MERGE_LIVE_V3), GoldenMergeJob.load(staging("v3")).map { it.name })
    }

    // Both judges compare headlines, and a headline does not say where it is from: that is nearly every wrong merge
    // read in production. The next merge prompt is to show the outlets, so its sets carry them, and they are fixed
    // before that prompt is written: the third's pairs and labels, unchanged, with each headline's outlets as the
    // state files held them on 2026-12-20. They score the fourth prompt, which staging deploys (DEV-31).
    @Test
    fun theFourthPromptsSetsAreTheThirdsWithEachHeadlinesOutlets() {
        val expected = mapOf(
            MergeSet.MERGE_V4 to Triple(MergeSet.MERGE_V3, 599, 38),
            MergeSet.MERGE_LIVE_V4 to Triple(MergeSet.MERGE_LIVE_V3, 685, 59),
        )
        for ((fourth, e) in expected) {
            val (third, headlines, several) = e
            val new = MergeSet.bundled(fourth)!!
            val old = MergeSet.bundled(third)!!
            assertEquals(fourth, new.name)
            fun questions(set: MergeSet) = set.cases.associate { it.id to ClusterMerge.inputOf(listOf(it.question)) }
            assertEquals(questions(old), questions(new))
            assertEquals(old.cases.map { it.id to it.leadUp }, new.cases.map { it.id to it.leadUp })
            assertEquals(old.reference, new.reference)
            assertFalse(new.reviewed)
            // Every headline says which outlets it stood under: at least one, each a host name, in order, none twice.
            val raw = Json.parseToJsonElement(MergeSet::class.java.getResourceAsStream("/worldstate/golden/$fourth.json")!!.readBytes().toString(Charsets.UTF_8)).jsonObject
            val outlets = raw["cases"]!!.jsonArray.flatMap { case ->
                listOf("a", "b").flatMap { side ->
                    case.jsonObject[side]!!.jsonObject["headlines"]!!.jsonArray.map { h -> h.jsonObject["outlets"]!!.jsonArray.map { it.jsonPrimitive.content } }
                }
            }
            assertEquals(fourth, headlines, outlets.size)
            val host = Regex("[a-z0-9-]+(\\.[a-z0-9-]+)+")
            assertTrue(fourth, outlets.all { it.isNotEmpty() && it == it.distinct().sorted() && it.all(host::matches) })
            assertEquals(fourth, several, outlets.count { it.size > 1 })
        }
        // They score the fourth prompt and no other. Staging deploys it, and production too since U-29; the sets are
        // run on staging only (RunTest reads that production's run skips them).
        for (config in listOf(staging("v1"), staging("v2"), staging("v3"))) {
            assertTrue(GoldenMergeJob.load(config).none { it.name == MergeSet.MERGE_V4 || it.name == MergeSet.MERGE_LIVE_V4 })
        }
        assertEquals(listOf(MergeSet.MERGE_V4, MergeSet.MERGE_LIVE_V4), GoldenMergeJob.load(ConfigLoader.load("production")).map { it.name })
        assertEquals(listOf(MergeSet.MERGE_V4, MergeSet.MERGE_LIVE_V4), GoldenMergeJob.load(staging("v4")).map { it.name })
        assertEquals(listOf(MergeSet.MERGE_V4, MergeSet.MERGE_LIVE_V4), GoldenMergeJob.load(ConfigLoader.load("staging")).map { it.name })
        // A set holds what its prompt reads: the fourth's sets name the outlets under every headline, the others under none.
        for (v in listOf("v1", "v2", "v3", "v4")) {
            val shows = ClusterMerge.showsOutlets(ClusterMerge.prompt(staging(v)))
            val sets = GoldenMergeJob.load(staging(v))
            assertEquals(v, listOf(shows), sets.map { it.showsOutlets }.distinct())
            assertTrue(v, sets.flatMap { s -> s.cases.flatMap { it.a.headlines + it.b.headlines } }.all { it.outlets.isNotEmpty() == shows })
        }
        // What the judge reads is what a run is kept under, so the fourth's sets are other inputs than the third's.
        assertNotEquals(MergeSet.bundled(MergeSet.MERGE_V3)!!.inputs, MergeSet.bundled(MergeSet.MERGE_V4)!!.inputs)
    }

    // The outlets are read as strictly as the rest of a set: host names, each once and in order, and under every
    // headline of the set or under none.
    @Test
    fun aSetsOutletsAreReadStrictly() {
        fun text(a: String, b: String) = """{"set": "t", "reviewed": false, "cases": [{"id": "p1", "same_event": true,
            "a": {"articles": 1, "headlines": [{"published": "2026-12-16 09:00", "title": "One"$a}]},
            "b": {"articles": 1, "headlines": [{"published": "2026-12-16 09:00", "title": "Two"$b}]}}]}"""
        fun outlets(vararg hosts: String) = ", \"outlets\": [" + hosts.joinToString(", ") { "\"$it\"" } + "]"
        val read = MergeSet.parse(text(outlets("a.example", "b.example"), outlets("c.example")))
        assertEquals(listOf(listOf("a.example", "b.example"), listOf("c.example")), read.cases.single().let { listOf(it.a, it.b) }.map { it.headlines.single().outlets })
        assertTrue(read.showsOutlets)
        val bare = MergeSet.parse(text("", ""))
        assertFalse(bare.showsOutlets)
        assertTrue(bare.cases.single().a.headlines.single().outlets.isEmpty())
        assertNotEquals(bare.inputs, read.inputs)
        for ((bad, why) in listOf(
            text(outlets("b.example", "a.example"), outlets("c.example")) to "out of order",
            text(outlets("a.example", "a.example"), outlets("c.example")) to "one twice",
            text(outlets("A.example"), outlets("c.example")) to "no host name",
            text(outlets(), outlets("c.example")) to "an empty list",
            text(", \"outlets\": \"a.example\"", outlets("c.example")) to "not a list",
            text(", \"outlets\": [1]", outlets("c.example")) to "not text",
        )) {
            val e = assertThrows(why, IllegalArgumentException::class.java) { MergeSet.parse(bad) }
            assertEquals(why, "t: p1 has a headline in a whose outlets are not host names, each once and in order.", e.message)
        }
        val half = assertThrows(IllegalArgumentException::class.java) { MergeSet.parse(text(outlets("a.example"), "")) }
        assertEquals("t: 1 of its 2 headlines name their outlets; it must be all of them or none.", half.message)
    }

    // DEV-31: the golden run sends the fourth prompt what the live job sends it: the outlets under each headline,
    // six by name and the number of the rest. An earlier prompt is sent none, whatever the set holds.
    @Test
    fun underTheFourthPromptTheRunShowsTheJudgeTheOutlets() {
        migratedStore().use { store ->
            fun side(title: String, vararg outlets: String) = ClusterMerge.Side(1, listOf(ClusterMerge.Headline("2026-12-16 09:00", title, outlets.toList())))
            val eight = (1..8).map { "o$it.example" }.toTypedArray()
            val set = MergeSet("test-outlets", false, listOf(MergeCase("p1", side("Event 1, first report", *eight), side("Event 1, second report", "z.example"), true)))
            for ((version, shown) in listOf("v3" to false, "v4" to true)) {
                val net = judge()
                val record = golden(store, net, set, cfg = staging(version))
                assertEquals(record.error, JobStatus.OK, record.status)
                val user = Json.parseToJsonElement(net.calls.single().body!!.toString(Charsets.UTF_8)).jsonObject["messages"]!!.jsonArray[1]
                    .jsonObject["content"]!!.jsonPrimitive.content
                val pair = Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["PAIRS"]!!.jsonArray.single().jsonObject
                val a = pair["a"]!!.jsonObject["headlines"]!!.jsonArray.single().jsonObject
                assertEquals(version, if (shown) (1..6).map { "o$it.example" } else null, a["outlets"]?.jsonArray?.map { it.jsonPrimitive.content })
                assertEquals(version, if (shown) "2" else null, a["more_outlets"]?.jsonPrimitive?.content)
                assertEquals(version, if (shown) listOf("z.example") else null, pair["b"]!!.jsonObject["headlines"]!!.jsonArray.single().jsonObject["outlets"]?.jsonArray?.map { it.jsonPrimitive.content })
            }
            // One set under two prompts: each kept under its own.
            assertEquals(listOf("prompt.merge.v3", "prompt.merge.v4"), store.query("SELECT DISTINCT prompt FROM model_call ORDER BY 1") { it.getString(1) })
        }
    }

    // The run keeps the side the judge named beside its answer, and counts it against the pairs labelled with one.
    @Test
    fun underTheSecondPromptTheRunKeepsTheSideTheJudgeNamed() {
        migratedStore().use { store ->
            val base = set(6)
            val labelled = mapOf("p1" to "a", "p2" to "b")
            val cases = MergeSet("test-sides", false, base.cases.map { MergeCase(it.id, it.a, it.b, it.same, labelled[it.id]) })
            // The judge names p1's side right, p2's wrong, and a side for p4, which is labelled with none.
            val record = golden(store, judge(sides = mapOf("p1" to "a", "p2" to "a", "p4" to "b")), cases, staging("v2"))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(listOf("prompt.merge.v2"), store.query("SELECT DISTINCT prompt FROM golden_run") { it.getString(1) })
            assertEquals(
                "counts ${record.counts}", listOf(6L, 3L, 2L, 1L),
                listOf("answered", "lead_up_named", "lead_up_labelled", "lead_up_right").map { record.counts[it] },
            )
            assertEquals(
                listOf("p1" to "a", "p2" to "a", "p3" to null, "p4" to "b", "p5" to null, "p6" to null),
                store.query("SELECT case_id, kind FROM golden_detail ORDER BY 1") { it.getString(1) to it.getString(2) },
            )
            // Under the first prompt the same answers carry no side, and nothing is counted.
            val one = golden(store, judge(sides = mapOf("p1" to "a")), cases, staging)
            assertEquals(listOf(null, null), listOf("lead_up_named", "lead_up_right").map { one.counts[it] })
            assertEquals(6L, store.long("SELECT COUNT(*) FROM golden_detail d JOIN golden_run r ON r.id = d.run_id WHERE r.prompt = 'prompt.merge.v1' AND d.kind IS NULL"))
        }
    }

    @Test
    fun aMalformedSetIsRefusedRatherThanTrimmed() {
        fun doc(cases: String) = """{"set":"s","reviewed":false,"cases":[$cases]}"""
        fun h(title: String, at: String = "2026-12-16 09:00") = """{"published":"$at","title":"$title"}"""
        val one = h("One")
        val two = """{"articles":3,"headlines":[${h("Two")}]}"""
        val ok = """{"id":"p1","same_event":true,"a":{"articles":1,"headlines":[$one]},"b":$two}"""
        val read = MergeSet.parse(doc(ok)).cases.single()
        assertEquals(listOf(1, "One", "2026-12-16 09:00", 3), listOf(read.a.articles, read.a.headlines.single().title, read.a.headlines.single().published, read.b.articles))
        val bad = listOf(
            doc(""),
            doc("$ok,$ok"),
            doc(ok.replace("true", "\"yes\"")),
            doc(ok.replace(",\"b\":$two", "")),
            doc(ok.replace("[$one]", "[]")),
            doc(ok.replace("\"articles\":1,\"headlines\":[$one]", "\"articles\":5,\"headlines\":[${(1..5).joinToString(",") { h("T$it") }}]")),
            doc(ok.replace("\"title\":\"Two\"", "\"title\":7")),
            doc(ok.replace(one, "\"One\"")),
            doc(ok.replace(one, h("One", at = "2026-12-16T09:00:00Z"))),
            doc(ok.replace(one, """{"title":"One"}""")),
            doc(ok.replace("\"articles\":1,", "")),
            doc(ok.replace("\"articles\":3", "\"articles\":0")),
            // The lead-up side is "a", "b" or null, and only a pair that is one event has one.
            doc(ok.replace("\"same_event\":true", "\"same_event\":true,\"lead_up\":\"c\"")),
            doc(ok.replace("\"same_event\":true", "\"same_event\":false,\"lead_up\":\"a\"")),
        )
        for (text in bad) assertThrows(text, IllegalArgumentException::class.java) { MergeSet.parse(text) }
        assertNull(read.leadUp)
        assertEquals("b", MergeSet.parse(doc(ok.replace("\"same_event\":true", "\"same_event\":true,\"lead_up\":\"b\""))).cases.single().leadUp)
        assertNull(MergeSet.parse(doc(ok.replace("\"same_event\":true", "\"same_event\":true,\"lead_up\":null"))).cases.single().leadUp)
    }

    @Test
    fun theSetRunsThroughTheMergePromptAsDeployedAndIsScored() {
        migratedStore().use { store ->
            // Of 30 pairs, 20 are one event. The judge misses one of those and wrongly joins one of the others.
            val net = judge(wrong = setOf("p1", "p3"))
            val record = golden(store, net, set(30))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals("30 pairs at 10 a request", 3, net.calls.size)
            assertTrue(net.calls.all { it.body!!.toString(Charsets.UTF_8).contains("are not the same event as the thing itself once it has happened") })
            assertEquals(listOf("prompt.merge.v1"), store.query("SELECT DISTINCT prompt FROM golden_run") { it.getString(1) })
            assertEquals(30L, store.long("SELECT COUNT(*) FROM golden_detail WHERE reason = 'One sentence.' AND kind IS NULL"))
            val s = GoldenMergeJob.summary(store, staging, set(30))!!
            assertEquals(listOf(19, 1, 1, 9), listOf(s.truePositives, s.falsePositives, s.falseNegatives, s.trueNegatives))
            assertEquals(
                "golden test-pairs (draft reference): prompt.merge.v1 on ${s.model}, 30 of 30 answered: " +
                    "precision 0.95 (target 0.95), recall 0.95 (target 0.70), meets both targets.",
                GoldenGateJob.line(s),
            )
            // A second run finds every pair answered and asks nothing.
            golden(store, net, set(30))
            assertEquals(3, net.calls.size)
            // One more wrong "same" and the set is below its precision target.
            store.execute("UPDATE golden_prediction SET passed = 1 WHERE case_id = 'p6'")
            assertFalse(GoldenMergeJob.summary(store, staging, set(30))!!.meets)
        }
    }

    // Two sets run inside one allowance of requests a run, in order, and each keeps its own answers and score.
    @Test
    fun theSetsShareTheRunsAllowanceInOrder() {
        migratedStore().use { store ->
            val four = staging("v1", golden = 4)
            val first = set(30)
            val second = MergeSet("test-live", false, set(20).cases)
            val net = judge()
            val one = golden(store, net, first, four, also = second)
            assertEquals(one.error, JobStatus.OK, one.status)
            assertEquals("three requests finish the first set and one starts the second", 4, net.calls.size)
            assertEquals(listOf(50L, 40L, 10L), listOf("cases", "answered", "answered_test_live").map { one.counts[it] })
            val two = golden(store, net, first, four, also = second)
            assertEquals("the second run asks only for what is left", 5, net.calls.size)
            assertEquals(listOf(50L, 50L, 20L), listOf("cases", "answered", "answered_test_live").map { two.counts[it] })
            assertEquals(listOf(30, 20), GoldenMergeJob.summaries(store, four, listOf(first, second)).map { it.answered })
            assertEquals(listOf("test-live", "test-pairs"), store.query("SELECT set_name FROM golden_run ORDER BY 1") { it.getString(1) })
        }
    }

    @Test
    fun theSetRunsOnlyWhereGoldenRunIsOn() {
        migratedStore().use { store ->
            val production = ConfigLoader.load("production")
            assertEquals(JobStatus.SKIPPED, golden(store, NoNetwork, set(6), production).status)
            assertNull(GoldenMergeJob.summary(store, production, set(6)))
            assertEquals(JobStatus.SKIPPED, golden(store, NoNetwork, set(6), k = null).status)
            assertEquals(JobStatus.SKIPPED, golden(store, NoNetwork, null).status)
        }
    }
}

package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GoldenTest {

    private val now = Instant.parse("2026-12-13T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "0123456789abcdef".repeat(4)).joinToString("-")

    /**
     * Staging, with [golden] laid over its golden section and [models] over its models. With [specOne], staging's
     * pipeline layer names specification 1.0's definition, so the gate runs its first prompt.
     */
    private fun config(golden: Map<String, JsonElement> = emptyMap(), models: Map<String, JsonElement> = emptyMap(), specOne: Boolean = false): EffectiveConfig {
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        // Staging may score earlier definitions too (golden.also_definitions); a test asks for that itself.
        val g = JsonObject((staging["golden"] as? JsonObject).orEmpty() + ("also_definitions" to JsonArray(emptyList())) + golden)
        val m = JsonObject((staging["models"] as? JsonObject).orEmpty() + models)
        // The gate definition these tests were written for ("u11", gate v3), whatever staging gates by today.
        val p = if (specOne) JsonObject(mapOf("gate_definition" to JsonPrimitive("spec-1.0")))
        else JsonObject((staging["pipeline"] as? JsonObject).orEmpty() + ("gate_definition" to JsonPrimitive("u11")))
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(staging + ("golden" to g) + ("models" to m) + ("pipeline" to p)).toString()))
    }

    /** [n] one-article cases; case i is world-changing when [positive] says so. */
    private fun set(n: Int, reviewed: Boolean = false, positive: (Int) -> Boolean = { it % 4 == 0 }) = GateSet(
        "test-set", reviewed,
        (1..n).map { i -> GateCase("c$i", listOf(GateArticle("outlet$i.example", "TIER_2", "2026-12-13T08:00:00Z", "Title of c$i")), positive(i)) },
    )

    /** A model that gives every cluster in the request a verdict; those [passing] names pass, and those [notYet] names fail as "not yet". */
    private fun answering(passing: Set<String>, notYet: Set<String> = emptySet()) = FakeTransport { call ->
        val user = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["messages"]!!.jsonArray[1]
            .jsonObject["content"]!!.jsonPrimitive.content
        val clusters = Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["CLUSTERS"]!!.jsonArray
        val verdicts = buildJsonArray {
            for (c in clusters) {
                val id = c.jsonObject["id"]!!.jsonPrimitive.content
                add(buildJsonObject {
                    put("cluster_id", id); put("is_world_changing", id in passing); put("confidence", "MEDIUM")
                    put("consequence_kind", if (id in passing) "CHANGE_NOW" else null)
                    put("not_yet", id in notYet)
                    put("reason", "One sentence."); put("suggested_system", "POWER_GOVERNANCE")
                    put("looks_tectonic", false); put("is_opinion", false)
                })
            }
        }
        json(200, buildJsonObject {
            put("choices", buildJsonArray {
                add(buildJsonObject { put("message", buildJsonObject { put("content", buildJsonObject { put("verdicts", verdicts) }.toString()) }) })
            })
        }.toString())
    }

    private fun golden(store: Store, net: Transport, set: GateSet?, cfg: EffectiveConfig = config(), k: String? = key, also: GateSet? = null) {
        JobRunner(store, cfg, clock, null).run(GoldenGateJob.NAME, GoldenGateJob.TIMEOUT, GoldenGateJob(net, k, {}) { listOfNotNull(set, also) })
    }

    private fun counts(s: dev.mascwa.worldstate.payload.GoldenSummary) =
        listOf(s.truePositives, s.falsePositives, s.falseNegatives, s.trueNegatives)

    @Test
    fun theBundledSetHoldsTwoHundredClustersAsTheGateReadsThem() {
        val set = GoldenGateJob.load().single { it.name == "gate-v1" }
        assertEquals(200, set.cases.size)
        assertEquals(200, set.cases.map { it.id }.toSet().size)
        assertTrue(set.cases.all { it.articles.size in 1..8 })
        // F-02: headlines only, never article text.
        assertTrue(set.cases.flatMap { it.articles }.all { it.title!!.length < 300 && '\n' !in it.title!! })
        // A real sample of the stream holds both kinds.
        assertTrue(set.cases.count { it.worldChanging } in 1 until 200)
        // Under the owner's definition every world-changing case says why it passes.
        assertTrue(set.cases.filter { it.worldChanging }.all { it.kind != null })
        // U-13 (2026-12-17): the owner has seen the seven rule-driven flips and ruled on the four open rows, so the
        // reference is the owner's from here on, and a row changes only on the owner's word. 22 of the 200 pass.
        assertTrue(set.reviewed)
        assertEquals(22, set.cases.count { it.worldChanging })
        // The three rows the owner ruled "not yet" (056, 069 and 074) and the one kept a pass (114).
        assertEquals(listOf(false, false, false, true), listOf(56, 69, 74, 114).map { set.cases[it - 1].worldChanging })
    }

    @Test
    fun theSecondSetWasLabelledBeforeAnyPromptWasRunOnIt() {
        // U-12: 96 clusters that no gate prompt was written after, labelled by two blind labelers and committed
        // before prompt.gate.v4 was in the engine (LLM-10): the commit that added this file holds no such prompt.
        val set = GateSet.bundled("gate-fresh-v1")!!
        assertEquals("gate-fresh-v1", set.name)
        assertEquals(96, set.cases.size)
        assertEquals(28, set.cases.count { it.worldChanging })
        assertTrue(set.cases.all { it.articles.size in 1..8 })
        // F-02: headlines only, never article text.
        assertTrue(set.cases.flatMap { it.articles }.all { it.title!!.length < 300 && '\n' !in it.title!! })
        // Every pass says why it passes. A rejection says "not yet" only where both labelers did.
        assertTrue(set.cases.filter { it.worldChanging }.all { it.kind != null })
        assertEquals(27, set.cases.count { it.notYet == true })
        assertFalse(set.reviewed)
        // It shares no cluster with the first set. The job runs both, and this one first: the later prompts' examples
        // come from rows of the first set, so this is the set that judges them (DEV-18).
        assertEquals(listOf("gate-fresh-v1", "gate-v1"), GoldenGateJob.load().map { it.name })
        val first = GoldenGateJob.load().last()
        assertTrue(first.cases.map { it.id }.intersect(set.cases.map { it.id }.toSet()).isEmpty())
    }

    // U-21 (2026-12-18). The owner ruled that an act of one state, county or city passes only when it matters beyond
    // that place, and was then asked whether two rows that are figures for one place should stop passing: a city's
    // unemployment rate that a report finds (row 083 of the first set, the owner's own pass of 16 Dec) and a region's
    // count of measles cases (row 60 of the second set, the two labelers' close call). The answer: "Keep both
    // passing". Both rows are the owner's from here on, in whichever set they stand, and change only on the owner's
    // word. No label in either set was changed for the ruling: the counts in the two tests above still hold.
    @Test
    fun theTwoFiguresForOnePlaceTheOwnerKeptStillPass() {
        val sets = GoldenGateJob.load().associateBy { it.name }
        val city = sets.getValue("gate-v1").cases[82]
        val region = sets.getValue("gate-fresh-v1").cases[59]
        assertEquals(
            listOf("769fc498-ce0f-44cf-b327-b316c4f4d8b5", "8d3fca00-8701-4fe8-88f3-8d694bd69a2c"),
            listOf(city.id, region.id),
        )
        assertTrue(city.articles.single().title!!.startsWith("NYC Black Unemployment Rate Reaches 7.3%"))
        assertTrue(region.articles.single().title!!.startsWith("Finger Lakes measles cases reach 294"))
        for (row in listOf(city, region)) {
            assertTrue(row.worldChanging)
            assertEquals(ConsequenceKind.MEASURED_TREND, row.kind)
        }
    }

    // DEV-18, DEV-25: gate v5 (U-21) is a candidate. Staging scores it on both sets, after the deployed gate and the
    // one before it, and neither real profile gates by it: that waits until its scores are read and reported.
    // Production runs no golden set, so there the candidate is asked nothing at all.
    @Test
    fun stagingScoresTheCandidateGateAndNoProfileGatesByIt() {
        val staging = ConfigLoader.load("staging")
        val production = ConfigLoader.load("production")
        assertEquals(listOf(GateDefinition.U12, GateDefinition.U11, GateDefinition.U21, GateDefinition.U21B), GoldenGateJob.definitions(staging))
        assertEquals(listOf(GateDefinition.U12), GoldenGateJob.definitions(production))
        assertEquals(listOf(GateDefinition.U12, GateDefinition.U12), listOf(staging.gateDefinition(), production.gateDefinition()))
        assertEquals(listOf(true, false), listOf(GoldenGateJob.enabled(staging), GoldenGateJob.enabled(production)))
    }

    @Test
    fun aMalformedSetIsRefusedRatherThanTrimmed() {
        fun doc(cases: String, reviewed: String = "false") = """{"set":"s","reviewed":$reviewed,"cases":[$cases]}"""
        val article = """{"outlet":"o.example","tier":"TIER_1","published_at":"2026-12-13T08:00:00Z","title":"A title"}"""
        val ok = """{"id":"a","world_changing":true,"articles":[$article]}"""
        assertEquals(1, GateSet.parse(doc(ok)).cases.size)
        val bad = listOf(
            doc(""),
            doc("$ok,$ok"),
            doc(ok.replace("true", "\"yes\"")),
            doc(ok.replace(",\"title\":\"A title\"", "")),
            doc(ok.replace("[$article]", "[" + List(9) { article }.joinToString(",") + "]")),
            doc(ok, reviewed = "\"no\""),
            // A kind is one of the gate's, and belongs to a world-changing case only. "Not yet" is true or false,
            // and never true of a world-changing case.
            doc(ok.replace("true,", "true,\"kind\":\"VIBES\",")),
            doc(ok.replace("true,", "true,\"kind\":7,")),
            doc(ok.replace("true,", "false,\"kind\":\"NEW_NORMAL\",")),
            doc(ok.replace("true,", "true,\"not_yet\":true,")),
            doc(ok.replace("true,", "false,\"not_yet\":\"true\",")),
        )
        val labelled = GateSet.parse(doc(ok.replace("true,", "true,\"kind\":\"VALIDATED_FINDING\",") + "," +
            ok.replace("\"a\"", "\"b\"").replace("true,", "false,\"not_yet\":true,")))
        assertEquals(listOf(ConsequenceKind.VALIDATED_FINDING, null), labelled.cases.map { it.kind })
        assertEquals(listOf(null, true), labelled.cases.map { it.notYet })
        for (text in bad) assertThrows(text, IllegalArgumentException::class.java) { GateSet.parse(text) }
    }

    @Test
    fun precisionAndRecallCountOnlyTheAnsweredCases() {
        val reference = mapOf("a" to true, "b" to true, "c" to false, "d" to false, "e" to true)
        val s = BinaryScore.of(reference, mapOf("a" to true, "b" to false, "c" to true, "d" to false, "x" to true))
        assertEquals(listOf(1, 1, 1, 1), listOf(s.truePositives, s.falsePositives, s.falseNegatives, s.trueNegatives))
        // "e" has no answer and "x" is not in the reference: neither counts.
        assertEquals(4, s.answered)
        assertEquals(0.5, s.precision!!, 1e-9)
        assertEquals(0.5, s.recall!!, 1e-9)
        // Nothing called yes leaves no precision, rather than a division by zero.
        assertNull(BinaryScore.of(reference, mapOf("a" to false)).precision)
    }

    @Test
    fun aSetFileOfTheseFieldsReproducesTheLiveGatesRequest() {
        migratedStore().use { store ->
            store.insertCluster("k1", "2026-12-13T09:00:00Z", "2026-12-13T10:00:00Z")
            store.insertArticle("k1-a", "Older title", "older.example", "2026-12-13T09:00:00Z")
            store.insertArticle("k1-b", "Newer title", "newer.example", "2026-12-13T10:00:00Z")
            store.insertMember("k1", "k1-a", "SEED", "2026-12-13T09:00:00Z")
            store.insertMember("k1", "k1-b", "SIMILAR", "2026-12-13T10:00:00Z")
            val live = GateJob.input(store, listOf(GateJob.Due("k1", 2)))
            val fromFile = GateJob.inputOf(
                listOf(
                    "k1" to listOf(
                        GateArticle("newer.example", "TIER_3", "2026-12-13T10:00:00Z", "Newer title"),
                        GateArticle("older.example", "TIER_3", "2026-12-13T09:00:00Z", "Older title"),
                    ),
                ),
            )
            assertEquals(live, fromFile)
        }
    }

    @Test
    fun goldenSetsRunOnlyWhereGoldenRunIsOn() {
        migratedStore().use { store ->
            val net = answering(emptySet())
            val production = ConfigLoader.load("production")
            golden(store, net, set(12), production)
            assertEquals(0, net.calls.size)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM golden_run"))
            assertNull(GoldenGateJob.summary(store, production, set(12)))
            // And without a key, staging sends nothing either.
            golden(store, net, set(12), k = null)
            assertEquals(0, net.calls.size)
        }
    }

    @Test
    fun everyCaseIsAnsweredOnceAndTheAnswersAreKept() {
        migratedStore().use { store ->
            val net = answering(setOf("c1", "c4", "c8", "c12"))
            golden(store, net, set(12))
            assertEquals(2, net.calls.size)
            assertEquals(12L, store.long("SELECT COUNT(*) FROM golden_prediction"))
            golden(store, net, set(12))
            assertEquals("a complete run asks nothing again", 2, net.calls.size)
            val s = GoldenGateJob.summary(store, config(), set(12))!!
            assertEquals(listOf(3, 1, 0, 8), counts(s))
            assertEquals(0.75, s.precision!!, 1e-9)
            assertEquals(1.0, s.recall!!, 1e-9)
            assertFalse("precision is under its target", s.meets)
            assertTrue(GoldenGateJob.line(s).endsWith("precision 0.75 (target 0.80), recall 1.00 (target 0.70), BELOW target (§21.2)."))
        }
    }

    @Test
    fun aRunIsBoundedAndTheNextRunCarriesOn() {
        migratedStore().use { store ->
            val net = answering(setOf("c4", "c8", "c12"))
            val cfg = config(golden = mapOf("requests_per_run" to JsonPrimitive(1)))
            golden(store, net, set(12), cfg)
            assertEquals(1, net.calls.size)
            val partial = GoldenGateJob.summary(store, cfg, set(12))!!
            assertEquals(10, partial.answered)
            // Every answer so far is right, but a score on part of the set meets nothing.
            assertEquals(listOf(2, 0, 0, 8), counts(partial))
            assertFalse(partial.meets)
            assertTrue(GoldenGateJob.line(partial).endsWith("10 of 12 answered, so the score waits for the rest."))
            golden(store, net, set(12), cfg)
            assertEquals(2, net.calls.size)
            val whole = GoldenGateJob.summary(store, cfg, set(12))!!
            assertEquals(12, whole.answered)
            assertTrue(whole.meets)
        }
    }

    @Test
    fun theDaysCeilingEndsTheRun() {
        migratedStore().use { store ->
            val net = answering(emptySet())
            golden(store, net, set(25), config(models = mapOf("daily_request_ceiling" to JsonPrimitive(1))))
            assertEquals(1, net.calls.size)
            // Three batches: the second meets the ceiling, and the third is not tried.
            assertEquals(1L, JobRunner.latest(store).single { it.job == GoldenGateJob.NAME }.counts["refused_batches"])
        }
    }

    // The run is named for one model, so only that model's answers go into it. When it is busy the set waits:
    // whatever other model is free does not answer in its name.
    @Test
    fun theSetIsAnsweredOnlyByTheModelItIsScoredFor() {
        migratedStore().use { store ->
            val cfg = config()
            val fast = cfg.models().getValue("fast")
            val others = answering(emptySet())
            val net = FakeTransport { call ->
                val model = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["model"]!!.jsonPrimitive.content
                if (model == fast) json(429, "{\"error\":{\"message\":\"rate-limited upstream\"}}") else others.send(call)
            }
            golden(store, net, set(25), cfg)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM golden_prediction"))
            assertEquals("no other model was asked", 0, others.calls.size)
            val counts = JobRunner.latest(store).single { it.job == GoldenGateJob.NAME }.counts
            // The first batch walks its one model twice; the other two batches are not tried.
            assertEquals(listOf(1L, ModelClient.ROUNDS.toLong(), 0L), listOf(counts["refused_batches"], counts["requests"], counts["predicted"]))
        }
    }

    // When a model is withdrawn, the prompts that are not deployed lose their only score with it. Named in
    // golden.also_definitions, they are scored again on the model that answers, after the deployed prompt's set.
    @Test
    fun theSetAlsoRunsUnderTheEarlierDefinitionsThatAreNamed() {
        migratedStore().use { store ->
            val cfg = config(golden = mapOf("also_definitions" to buildJsonArray { add("u10"); add("spec-1.0"); add("u11") }, "requests_per_run" to JsonPrimitive(4)))
            assertEquals(listOf(GateDefinition.U11, GateDefinition.U10, GateDefinition.SPEC_1_0), GoldenGateJob.definitions(cfg))
            val net = answering(passing = setOf("c4", "c8"))
            fun runs() = store.query(
                "SELECT r.prompt, (SELECT COUNT(*) FROM golden_prediction p WHERE p.run_id = r.id) FROM golden_run r ORDER BY r.id",
            ) { it.getString(1) to it.getInt(2) }
            // Four batches a run, in order: the deployed prompt's three, then the first of v2's.
            golden(store, net, set(25), cfg)
            assertEquals(4, net.calls.size)
            assertEquals(listOf("prompt.gate.v3" to 25, "prompt.gate.v2" to 10), runs())
            val counts = JobRunner.latest(store).single { it.job == GoldenGateJob.NAME }.counts
            assertEquals(listOf(25L, 10L, 0L), listOf(counts["answered"], counts["answered_u10"], counts["answered_spec_1_0"]))
            golden(store, net, set(25), cfg)
            assertEquals(listOf("prompt.gate.v3" to 25, "prompt.gate.v2" to 25, "prompt.gate.v1" to 20), runs())
            golden(store, net, set(25), cfg)
            assertEquals(listOf("prompt.gate.v3" to 25, "prompt.gate.v2" to 25, "prompt.gate.v1" to 25), runs())
            assertEquals(9, net.calls.size)
            // Everything is answered, so a further run asks nothing.
            golden(store, net, set(25), cfg)
            assertEquals(9, net.calls.size)
            // One score each, the deployed prompt's first, all for the one model that answered.
            val scores = GoldenGateJob.summaries(store, cfg, listOf(set(25)))
            assertEquals(listOf("prompt.gate.v3", "prompt.gate.v2", "prompt.gate.v1"), scores.map { it.prompt })
            assertEquals(listOf(25, 25, 25), scores.map { it.answered })
            assertEquals(1, scores.map { it.model }.toSet().size)
            // Without the setting there is one score, as before.
            assertEquals(listOf("prompt.gate.v3"), GoldenGateJob.summaries(store, config(), listOf(set(25))).map { it.prompt })
        }
        // A definition the engine does not know is refused when the configuration is read.
        assertThrows(ConfigError::class.java) { config(golden = mapOf("also_definitions" to buildJsonArray { add("u13") })) }
        assertThrows(ConfigError::class.java) { config(golden = mapOf("also_definitions" to JsonPrimitive("u10"))) }
    }

    // U-12 (DEV-18): a second set, and a candidate definition that is scored beside the deployed one before any
    // environment gates by it. The sets share the run's allowance in the order given, and each set is finished
    // under every definition before the next begins, so the set that judges a prompt is answered first.
    @Test
    fun twoSetsShareTheAllowanceAndTheCandidateIsScoredBesideTheDeployedGate() {
        migratedStore().use { store ->
            val cfg = config(golden = mapOf("also_definitions" to buildJsonArray { add("u12") }, "requests_per_run" to JsonPrimitive(3)))
            assertEquals(listOf(GateDefinition.U11, GateDefinition.U12), GoldenGateJob.definitions(cfg))
            val fresh = GateSet(
                "fresh", false,
                (1..20).map { i -> GateCase("f$i", listOf(GateArticle("outlet$i.example", "TIER_2", "2026-12-16T08:00:00Z", "Title of f$i")), i % 5 == 0) },
            )
            val first = set(25)
            val net = answering(passing = setOf("f5", "f10", "c4"))
            fun answered() = GoldenGateJob.summaries(store, cfg, listOf(fresh, first)).map { Triple(it.set, it.prompt, it.answered) }
            fun candidateRequests() = net.calls.count { "public systems going offline at once" in it.body!!.toString(Charsets.UTF_8) }
            // Three requests a run. The fresh set under the deployed prompt takes two, and the candidate gets the third.
            golden(store, net, fresh, cfg, also = first)
            assertEquals(3, net.calls.size)
            assertEquals(
                listOf(
                    Triple("fresh", "prompt.gate.v3", 20), Triple("fresh", "prompt.gate.v4", 10),
                    Triple("test-set", "prompt.gate.v3", 0), Triple("test-set", "prompt.gate.v4", 0),
                ),
                answered(),
            )
            assertEquals("the candidate's request carries the candidate's text", 1, candidateRequests())
            // The next run finishes the fresh set under the candidate before it starts the other set.
            golden(store, net, fresh, cfg, also = first)
            assertEquals(listOf(20, 20, 20, 0), answered().map { it.third })
            val counts = JobRunner.latest(store).single { it.job == GoldenGateJob.NAME }.counts
            // The job's counts are over both sets: 45 cases, 40 answered under the deployed prompt, 20 under the candidate.
            assertEquals(listOf(45L, 40L, 20L), listOf(counts["cases"], counts["answered"], counts["answered_u12"]))
            golden(store, net, fresh, cfg, also = first)
            golden(store, net, fresh, cfg, also = first)
            assertEquals(listOf(20, 20, 25, 25), answered().map { it.third })
            assertEquals(10, net.calls.size)
            assertEquals(5, candidateRequests())
            golden(store, net, fresh, cfg, also = first)
            assertEquals("everything is answered, so a further run asks nothing", 10, net.calls.size)
            // The fresh set's score is its own: two of its four world-changing cases were passed, under either prompt.
            val scores = GoldenGateJob.summaries(store, cfg, listOf(fresh, first))
            assertEquals(listOf(listOf(2, 0, 2, 16), listOf(2, 0, 2, 16)), scores.take(2).map { counts(it) })
            // Scoring a candidate moves no gate: the gate here still runs the deployed prompt, and writes no verdict.
            assertEquals("prompt.gate.v3", GateJob.prompt(cfg).name)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM gate_verdict"))
        }
        // As configured: staging gates by v4 and scores v3 beside it (U-14) and, since U-21, the candidate v5 after
        // them ([stagingScoresTheCandidateGateAndNoProfileGatesByIt]). Production runs no golden set.
        val staging = ConfigLoader.load("staging")
        assertEquals(listOf(GateDefinition.U12, GateDefinition.U11), GoldenGateJob.definitions(staging).take(2))
        assertFalse(GoldenGateJob.enabled(ConfigLoader.load("production")))
    }

    @Test
    fun aNewModelIsANewRun() {
        migratedStore().use { store ->
            val net = answering(emptySet())
            golden(store, net, set(12))
            golden(store, net, set(12), config(models = mapOf("fast" to JsonPrimitive("other/model-x:free"))))
            assertEquals(4, net.calls.size)
            assertEquals(2L, store.long("SELECT COUNT(*) FROM golden_run"))
        }
    }

    @Test
    fun theOwnersCorrectionsAreRescoredWithoutARequest() {
        migratedStore().use { store ->
            val net = answering(setOf("c4", "c8", "c12"))
            golden(store, net, set(12))
            val corrected = set(12, reviewed = true) { it % 4 == 0 || it == 1 }
            assertEquals("verdicts are not inputs", set(12).inputs, corrected.inputs)
            val s = GoldenGateJob.summary(store, config(), corrected)!!
            assertEquals(2, net.calls.size)
            assertEquals(listOf(3, 0, 1, 8), counts(s))
            assertTrue(s.meets)
            assertEquals(
                "golden test-set (owner-reviewed reference): prompt.gate.v3 on ${s.model}, 12 of 12 answered: " +
                    "precision 1.00 (target 0.80), recall 0.75 (target 0.70), meets both targets.",
                GoldenGateJob.line(s),
            )
            // A changed headline is a changed input: those answers do not carry over.
            val retitled = GateSet("test-set", true, corrected.cases.map { c ->
                if (c.id != "c1") c else GateCase(c.id, listOf(GateArticle("outlet1.example", "TIER_2", "2026-12-13T08:00:00Z", "Another title")), c.worldChanging)
            })
            assertNotEquals(corrected.inputs, retitled.inputs)
            assertEquals(0, GoldenGateJob.summary(store, config(), retitled)!!.answered)
        }
    }

    // U-10, U-11: the set measures the definition the gate runs, each definition is a run of its own, and each answer's
    // kind, reason and not-yet mark are kept for the reviewer.
    @Test
    fun theSetRunsTheGatesOwnDefinitionAndKeepsEachKindAndReason() {
        migratedStore().use { store ->
            val net = answering(setOf("c4", "c8", "c12"), notYet = setOf("c1", "c2"))
            golden(store, net, set(12))
            assertEquals("prompt.gate.v3", GoldenGateJob.summary(store, config(), set(12))!!.prompt)
            assertEquals(listOf("c1", "c2"), store.query("SELECT case_id FROM golden_not_yet ORDER BY case_id") { it.getString(1) })
            assertEquals(
                listOf("c12", "c4", "c8"),
                store.query("SELECT case_id FROM golden_detail WHERE kind = 'CHANGE_NOW' ORDER BY case_id") { it.getString(1) },
            )
            assertEquals("every answer keeps its reason", 12L, store.long("SELECT COUNT(*) FROM golden_detail WHERE reason = 'One sentence.'"))
            // What was asked, and not only what was recorded: both requests carry U-11's task.
            assertTrue(net.calls.all { it.body!!.toString(Charsets.UTF_8).contains("Something has to have happened") })
            val specOne = config(specOne = true)
            assertEquals("prompt.gate.v1", GoldenGateJob.summary(store, specOne, set(12))!!.prompt)
            assertEquals("the first prompt is a run of its own", 0, GoldenGateJob.summary(store, specOne, set(12))!!.answered)
            golden(store, net, set(12), specOne)
            assertEquals(4, net.calls.size)
            assertTrue("the first prompt's requests carry its own task", net.calls.drop(2).none { it.body!!.toString(Charsets.UTF_8).contains("consequence_kind") })
            assertEquals(listOf("prompt.gate.v1", "prompt.gate.v3"), store.query("SELECT DISTINCT prompt FROM model_call ORDER BY prompt") { it.getString(1) })
            assertEquals("the first prompt never asks about not yet", 2L, store.long("SELECT COUNT(*) FROM golden_not_yet"))
            assertEquals("the first prompt keeps its reasons too", 24L, store.long("SELECT COUNT(*) FROM golden_detail WHERE reason = 'One sentence.'"))
            assertEquals("the first prompt names no kind", 3L, store.long("SELECT COUNT(*) FROM golden_detail WHERE kind IS NOT NULL"))
        }
    }
}

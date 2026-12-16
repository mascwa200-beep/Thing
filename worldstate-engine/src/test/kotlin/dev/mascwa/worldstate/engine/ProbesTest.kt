package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ProbesTest {
    private val models = listOf("google/gemma-4-26b-a4b-it:free", "google/gemma-4-31b-it:free", "nvidia/nemotron-3-ultra-550b-a55b:free")

    // DEV-07: GDELT's file list must name a file under an hour old; a 200 alone is not an answer.
    @Test
    fun gdeltsFileListMustNameARecentFile() {
        val at = Clock.fixed(Instant.parse("2026-12-12T10:40:00Z"), ZoneOffset.UTC)
        val list = "2739863 875539c5a4e20e0bb0a68ea67ed63491 http://data.gdeltproject.org/gdeltv2/20261212103000.gkg.csv.zip\n"
        fun probe(http: Transport, enabled: Boolean = true) = GdeltFeedProbe(http, at).run(enabled)
        val fresh = probe(FakeTransport { json(200, list) })
        assertEquals(Outcome.REACHABLE, fresh.outcome)
        assertTrue(fresh.detail, fresh.detail.contains("10 minutes old"))
        // A runner's clock a little behind GDELT's: never a negative age.
        val early = probe(FakeTransport { json(200, list.replace("20261212103000", "20261212104500")) })
        assertEquals(Outcome.REACHABLE, early.outcome)
        assertTrue(early.detail, early.detail.contains("0 minutes old"))
        val stale = probe(FakeTransport { json(200, list.replace("20261212103000", "20261212073000")) })
        assertEquals(Outcome.REFUSED, stale.outcome)
        assertTrue(stale.detail, stale.detail.contains("3 hours old"))
        assertEquals(Outcome.REFUSED, probe(FakeTransport { json(200, "<html>OK</html>") }).outcome)
        assertEquals(Outcome.REFUSED, probe(FakeTransport { json(503, list) }).outcome)
        assertEquals(Outcome.UNREACHABLE, probe(Transport { throw IOException("connection reset") }).outcome)
        assertEquals(Outcome.SKIPPED, probe(NoNetwork, enabled = false).outcome)
    }

    @Test
    fun withoutAGuardianKeyNothingIsAsked() {
        assertEquals(Outcome.SKIPPED, GuardianProbe(NoNetwork, null).run().outcome)
    }

    @Test
    fun aWorkingGuardianKeyReportsItsTier() {
        val r = GuardianProbe(FakeTransport { json(200, """{"response":{"status":"ok","userTier":"developer","total":1}}""") }, "k").run()
        assertEquals(Outcome.REACHABLE, r.outcome)
        assertEquals("The key works (developer tier).", r.detail)
    }

    @Test
    fun aRefusedGuardianKeyIsRefusedAndNeverQuoted() {
        val r = GuardianProbe(FakeTransport { json(401, """{"message":"Unauthorized: key-123"}""") }, "key-123").run()
        assertEquals(Outcome.REFUSED, r.outcome)
        assertFalse(r.detail, r.detail.contains("key-123"))
    }

    private fun openRouter(key: Int = 200, catalogue: List<String> = models, completion: String = "ready", posts: MutableList<HttpCall> = ArrayList()) =
        FakeTransport { call ->
            when (call.url) {
                OpenRouterProbe.KEY_URL -> json(key, """{"data":{"label":"x","usage":0,"is_free_tier":true}}""")
                OpenRouterProbe.MODELS_URL -> json(200, """{"data":[${catalogue.joinToString(",") { "{\"id\":\"$it\"}" }}]}""")
                OpenRouterProbe.CHAT_URL -> {
                    posts += call
                    json(200, """{"choices":[{"message":{"role":"assistant","content":"$completion"}}]}""",
                        mapOf("X-RateLimit-Remaining" to listOf("49")))
                }
                else -> error("unexpected ${call.url}")
            }
        }

    @Test
    fun withoutAnOpenRouterKeyNothingIsAsked() {
        val r = OpenRouterProbe(NoNetwork, "").run(models, inference = true, stopUsd = 0.0)
        assertEquals(listOf(Outcome.SKIPPED), r.map { it.outcome })
    }

    @Test
    fun aWorkingKeyListedModelsAndARealCompletionAreAllReachable() {
        val posts = ArrayList<HttpCall>()
        val r = OpenRouterProbe(openRouter(posts = posts), "sk-or-test").run(models, inference = true, stopUsd = 0.0)
        assertEquals(listOf("openrouter key", "openrouter models", "openrouter inference"), r.map { it.name })
        assertEquals(listOf(Outcome.REACHABLE, Outcome.REACHABLE, Outcome.REACHABLE), r.map { it.outcome })
        assertTrue(r[0].detail, r[0].detail.contains("50 requests a day"))
        assertEquals(mapOf("X-RateLimit-Remaining" to "49"), r[2].rateLimit)
        assertTrue(String(posts.single().body!!).contains("\"model\":\"google/gemma-4-26b-a4b-it:free\""))
        assertEquals("Bearer sk-or-test", posts.single().headers["Authorization"])
    }

    @Test
    fun aModelGoneFromTheCatalogueIsNamed() {
        val r = OpenRouterProbe(openRouter(catalogue = models.drop(1)), "k").run(models, inference = false, stopUsd = 0.0)
        assertEquals(Outcome.REFUSED, r[1].outcome)
        assertTrue(r[1].detail, r[1].detail.contains("google/gemma-4-26b-a4b-it:free"))
    }

    // A 2xx is not an answer (F-01): an empty completion is a failure.
    @Test
    fun anEmptyCompletionIsNotAnAnswer() {
        val r = OpenRouterProbe(openRouter(completion = ""), "k").run(models, inference = true, stopUsd = 0.0)
        assertEquals(Outcome.REFUSED, r[2].outcome)
    }

    // A free model busy upstream is not a broken key: the next configured model is asked.
    @Test
    fun aBusyFreeModelHandsOnToTheNext() {
        val asked = ArrayList<String>()
        val http = FakeTransport { call ->
            when (call.url) {
                OpenRouterProbe.KEY_URL -> json(200, """{"data":{"usage":0,"is_free_tier":false}}""")
                OpenRouterProbe.MODELS_URL -> json(200, """{"data":[${models.joinToString(",") { "{\"id\":\"$it\"}" }}]}""")
                else -> {
                    val model = models.first { String(call.body!!).contains(it) }
                    asked += model
                    if (model == models[0]) json(429, """{"error":{"message":"Provider returned error","code":429}}""")
                    else json(200, """{"choices":[{"message":{"content":"ready"}}]}""")
                }
            }
        }
        val r = OpenRouterProbe(http, "k").run(models + models[0], inference = true, stopUsd = 0.0)
        assertEquals(models.take(2), asked)
        assertEquals(Outcome.REACHABLE, r[2].outcome)
        assertTrue(r[2].detail, r[2].detail.startsWith("google/gemma-4-31b-it:free answered: ready (before it, google/gemma-4-26b-a4b-it:free gave 429)"))
        assertTrue(r[0].detail, r[0].detail.contains("1,000 requests a day"))

        val allBusy = OpenRouterProbe(FakeTransport { call ->
            if (call.url == OpenRouterProbe.CHAT_URL) json(429, "busy") else http.send(call)
        }, "k").run(models, inference = true, stopUsd = 0.0)
        assertEquals(Outcome.REFUSED, allBusy[2].outcome)
        assertTrue(allBusy[2].detail, allBusy[2].detail.startsWith("No model gave a completion: google/gemma-4-26b-a4b-it:free 429, "))
    }

    // O-11 / DEV-05: nothing is sent to a paid model while the stop is US$0.
    @Test
    fun aPaidModelIsNeverAskedWhileTheStopIsZero() {
        val posts = ArrayList<HttpCall>()
        val r = OpenRouterProbe(openRouter(catalogue = listOf("acme/paid-model"), posts = posts), "k")
            .run(listOf("acme/paid-model"), inference = true, stopUsd = 0.0)
        assertEquals(Outcome.SKIPPED, r[2].outcome)
        assertEquals(0, posts.size)
    }

    // What a run's own model requests came to (DEV-16). Listed in the catalogue is not answering: on 2026-12-16
    // production's one model was listed through two runs in which it answered nothing.
    @Test
    fun aRunsModelRequestsAreAFindingOfTheirOwn() {
        val began = Instant.parse("2026-12-16T12:27:00Z")
        val end = Instant.parse("2026-12-16T12:40:00Z")
        val config = stagingWithTestModels()
        fun Store.call(at: String, outcome: String, valid: Int? = null) =
            execute("INSERT INTO model_call (at, job, prompt, model, outcome, valid) VALUES (?, 'gate', 'prompt.gate.v3', 'm:free', ?, ?)", at, outcome, valid)
        migratedStore().use { store ->
            // An earlier run's answers say nothing about this one.
            store.call("2026-12-16T11:10:00Z", "ANSWERED", 1)
            assertNull("a run that sent no request has nothing to report", ModelAnswers.probe(store, config, began, end))
            store.call("2026-12-16T12:28:00Z", "NO_ANSWER")
            store.call("2026-12-16T12:29:00Z", "BUSY")
            store.call("2026-12-16T12:30:00Z", "EMPTY")
            val silent = ModelAnswers.probe(store, config, began, end)!!
            assertEquals(listOf(ModelAnswers.NAME, Outcome.UNREACHABLE), listOf(silent.name, silent.outcome))
            assertEquals("This run sent 3 model requests and none was answered, so it gated nothing and wrote nothing.", silent.detail)
            // An answer that failed its checks twice gated nothing either.
            store.call("2026-12-16T12:31:00Z", "ANSWERED", 0)
            val unusable = ModelAnswers.probe(store, config, began, end)!!
            assertEquals(Outcome.REFUSED, unusable.outcome)
            assertEquals("This run sent 4 model requests; 1 were answered and none of the answers could be used.", unusable.detail)
            store.call("2026-12-16T12:32:00Z", "ANSWERED", 1)
            val answered = ModelAnswers.probe(store, config, began, end)!!
            assertEquals(Outcome.REACHABLE, answered.outcome)
            assertEquals("1 of this run's 5 model requests gave an answer that could be used.", answered.detail)
        }
        // The day's ceiling used up before the run: the model client refuses before it sends, and writes no row.
        migratedStore().use { store ->
            val two = stagingWithTestModels(models = mapOf("daily_request_ceiling" to kotlinx.serialization.json.JsonPrimitive(2)))
            store.call("2026-12-16T03:00:00Z", "ANSWERED", 1)
            assertNull(ModelAnswers.probe(store, two, began, end))
            store.call("2026-12-16T04:00:00Z", "ANSWERED", 1)
            val stopped = ModelAnswers.probe(store, two, began, end)!!
            assertEquals(Outcome.REFUSED, stopped.outcome)
            assertEquals("Today's ceiling of 2 model requests was used up before this run, so it sent none.", stopped.detail)
        }
        // The ceiling reached during the run: its own requests were answered, and whatever job came next was refused.
        // Staging's run of 2026-12-16 20:23 UTC did this (the merge's six requests, then a gate that gated nothing)
        // and read OK. The run that reaches the ceiling says so, and so does every run after it.
        migratedStore().use { store ->
            fun ceiling(n: Int) = stagingWithTestModels(models = mapOf("daily_request_ceiling" to kotlinx.serialization.json.JsonPrimitive(n)))
            store.call("2026-12-16T03:00:00Z", "ANSWERED", 1)
            store.call("2026-12-16T12:28:00Z", "ANSWERED", 1)
            store.call("2026-12-16T12:29:00Z", "ANSWERED", 0)
            store.call("2026-12-16T12:30:00Z", "ANSWERED", 1)
            val room = ModelAnswers.probe(store, ceiling(5), began, end)!!
            assertEquals(Outcome.REACHABLE to "2 of this run's 3 model requests gave an answer that could be used.", room.outcome to room.detail)
            val reached = ModelAnswers.probe(store, ceiling(4), began, end)!!
            assertEquals(Outcome.REFUSED, reached.outcome)
            assertEquals(
                "2 of this run's 3 model requests gave an answer that could be used, and they used up today's ceiling of 4: nothing more is asked until 00:00 UTC.",
                reached.detail,
            )
            // Yesterday's requests do not count against today.
            store.execute("UPDATE model_call SET at = '2026-12-15T23:00:00Z' WHERE at = '2026-12-16T03:00:00Z'")
            assertEquals(Outcome.REACHABLE, ModelAnswers.probe(store, ceiling(4), began, end)!!.outcome)
        }
    }
}

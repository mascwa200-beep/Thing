package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}

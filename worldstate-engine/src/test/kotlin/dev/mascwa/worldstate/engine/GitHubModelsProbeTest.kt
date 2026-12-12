package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class GitHubModelsProbeTest {

    private val catalog = """[
        {"id":"openai/gpt-4.1-mini","rate_limit_tier":"low","limits":{"max_input_tokens":1048576,"max_output_tokens":32768}},
        {"id":"openai/gpt-4.1","rate_limit_tier":"high"}
    ]"""
    private val models = listOf("openai/gpt-4.1-mini", "openai/gpt-4.1")

    /** A genuine chat completion, as the inference API returns one. */
    private val COMPLETION =
        """{"choices":[{"index":0,"message":{"role":"assistant","content":"OK"}}],"usage":{"prompt_tokens":14,"completion_tokens":1}}"""

    private fun network(inference: (HttpCall) -> HttpAnswer = { json(200, COMPLETION) }) =
        FakeTransport { call ->
            when {
                call.url == GitHubModelsProbe.CATALOG_URL -> json(200, catalog)
                call.url == GitHubModelsProbe.INFERENCE_URL -> inference(call)
                else -> throw AssertionError("unexpected call to ${call.url}")
            }
        }

    @Test
    fun withNoTokenNothingIsAsked() {
        val results = GitHubModelsProbe(NoNetwork, token = null).run(models, inference = true)
        assertEquals(Outcome.SKIPPED, results.single().outcome)
        assertEquals(Outcome.SKIPPED, GitHubModelsProbe(NoNetwork, token = "  ").run(models, true).single().outcome)
    }

    @Test
    fun theCatalogSaysWhichModelsExistAndOnWhatTier() {
        val results = GitHubModelsProbe(network(), "t0ken").run(models, inference = false)
        val byName = results.associateBy { it.name }
        assertEquals(Outcome.REACHABLE, byName.getValue("github_models.catalog").outcome)
        val mini = byName.getValue("github_models.model:openai/gpt-4.1-mini")
        assertEquals(Outcome.REACHABLE, mini.outcome)
        assertTrue(mini.detail, mini.detail.contains("rate-limit tier low"))
        assertTrue(mini.detail, mini.detail.contains("1048576 input tokens"))
    }

    @Test
    fun aModelThatIsNotInTheCatalogIsRefused() {
        val results = GitHubModelsProbe(network(), "t0ken").run(listOf("openai/gpt-9"), inference = false)
        val missing = results.single { it.name == "github_models.model:openai/gpt-9" }
        assertEquals(Outcome.REFUSED, missing.outcome)
        assertTrue(missing.detail.contains("Not in the catalog"))
    }

    @Test
    fun withInferenceOffNoModelIsAsked() {
        val net = network(inference = { throw AssertionError("inference was off, but a model was asked") })
        GitHubModelsProbe(net, "t0ken").run(models, inference = false)
        assertEquals(1, net.calls.size)
    }

    @Test
    fun anAnswerKeepsItsRateLimitHeadersSorted() {
        val headers = mapOf(
            "x-ratelimit-remaining-requests" to listOf("149"),
            "X-RateLimit-Limit-Requests" to listOf("150"),
            "content-type" to listOf("application/json"),
        )
        val net = network(inference = { json(200, COMPLETION, headers) })
        val answer = GitHubModelsProbe(net, "t0ken").run(listOf("openai/gpt-4.1-mini"), true)
            .single { it.name.startsWith("github_models.inference") }
        assertEquals(Outcome.REACHABLE, answer.outcome)
        assertEquals(listOf("x-ratelimit-limit-requests", "x-ratelimit-remaining-requests"), answer.rateLimit.keys.toList())
        assertEquals("150", answer.rateLimit["x-ratelimit-limit-requests"])
        assertTrue(answer.detail, answer.detail.contains("14 prompt and 1 reply tokens"))
    }

    @Test
    fun aRefusalIsAFindingWithItsStatusAndNeverThrows() {
        val net = network(inference = { json(403, """{"error":"The `models` permission is required"}""") })
        val answer = GitHubModelsProbe(net, "t0ken").run(listOf("openai/gpt-4.1"), true)
            .single { it.name.startsWith("github_models.inference") }
        assertEquals(Outcome.REFUSED, answer.outcome)
        assertEquals(403, answer.status)
        assertTrue(answer.detail, answer.detail.contains("models: read permission"))
    }

    @Test
    fun aDeadNetworkIsUnreachableAndTheModelsAreLeftUnknown() {
        val net = FakeTransport { throw IOException("connect timed out") }
        val results = GitHubModelsProbe(net, "t0ken").run(models, inference = false)
        assertEquals(Outcome.UNREACHABLE, results.first().outcome)
        assertTrue(results.drop(1).all { it.outcome == Outcome.SKIPPED })
    }

    @Test
    fun theTokenNeverReachesTheManifest() {
        val secret = "ghs_abcdefghijklmnopqrstuvwxyz0123456789"
        val net = network(inference = { json(401, """{"message":"Bad credentials for $secret"}""") })
        val results = GitHubModelsProbe(net, secret).run(listOf("openai/gpt-4.1"), true)
        assertFalse(results.any { secret in it.detail })
        assertTrue(results.any { "[redacted]" in it.detail })
        // And it was sent as a bearer token, which is the only place it belongs.
        assertEquals("Bearer $secret", net.calls.first().headers["Authorization"])
    }

    @Test
    fun aRetiredServicesBareOkIsNeverReachable() {
        // What the host answers since GitHub Models was retired: `200 text/plain "OK"` to everything,
        // with or without a token. The first staging run reported the inference half of this as REACHABLE.
        val ok = HttpAnswer(200, mapOf("content-type" to listOf("text/plain")), "OK".toByteArray())
        val results = GitHubModelsProbe(FakeTransport { ok }, "t0ken").run(models, inference = true)
        assertTrue(results.toString(), results.none { it.outcome == Outcome.REACHABLE })
        val asked = results.filter { it.name.startsWith("github_models.inference") }
        assertEquals(models.size, asked.size)
        for (r in asked) {
            assertEquals(Outcome.REFUSED, r.outcome)
            assertTrue(r.detail, r.detail.contains("not with a chat completion: OK"))
        }
    }

    @Test
    fun aCatalogThatIsNotAListIsRefused() {
        val net = FakeTransport { json(200, """{"message":"maintenance"}""") }
        val results = GitHubModelsProbe(net, "t0ken").run(models, inference = false)
        assertEquals(Outcome.REFUSED, results.first().outcome)
    }
}

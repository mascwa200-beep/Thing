package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.Outcome
import dev.mascwa.worldstate.payload.ProbeResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Asks GitHub Models whether it will serve this repository's runs, and on what terms (DEV-04).
 *
 * The free tier's limits are the thing most likely to make the specification's volumes impossible
 * (PLAN.md risk B-01). What is known about them comes from documentation that changes, so the engine
 * measures them instead: the catalog says which models exist and their tier, and one tiny request to
 * each model returns the rate-limit headers the service actually applies to this account.
 *
 * ⚠️ Nothing here throws. A refusal, a timeout and a missing token are all findings: they go in the
 * manifest, they mark the run DEGRADED, and the run carries on. A health check that crashed the run
 * would hide the very answer it exists to get.
 */
class GitHubModelsProbe(
    private val http: Transport,
    private val token: String?,
    private val catalogUrl: String = CATALOG_URL,
    private val inferenceUrl: String = INFERENCE_URL,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    fun run(models: Collection<String>, inference: Boolean): List<ProbeResult> {
        if (token.isNullOrBlank()) {
            return listOf(
                ProbeResult(
                    name = "github_models",
                    outcome = Outcome.SKIPPED,
                    detail = "There is no GITHUB_TOKEN in the environment, so GitHub Models was not asked. " +
                        "In the workflow it comes from secrets.GITHUB_TOKEN with the models: read permission.",
                ),
            )
        }
        val wanted = models.distinct()
        val results = mutableListOf<ProbeResult>()
        val catalog = catalog(results)
        for (model in wanted) {
            results += if (catalog == null) {
                ProbeResult(
                    name = "github_models.model:$model",
                    outcome = Outcome.SKIPPED,
                    detail = "The catalog did not answer, so whether this model exists is not known.",
                )
            } else {
                listing(model, catalog[model])
            }
        }
        if (inference) for (model in wanted) results += ask(model)
        return results
    }

    private fun headers(): Map<String, String> = mapOf(
        "Authorization" to "Bearer $token",
        "Accept" to "application/vnd.github+json",
        "X-GitHub-Api-Version" to API_VERSION,
    )

    /** The catalog, by model ID, or null if it could not be read. Its own result is added to [results]. */
    private fun catalog(results: MutableList<ProbeResult>): Map<String, JsonObject>? {
        val name = "github_models.catalog"
        val answer = try {
            http.send(HttpCall("GET", catalogUrl, headers()))
        } catch (e: Exception) {
            results += unreachable(name, e)
            return null
        }
        if (!answer.ok) {
            results += refused(name, answer)
            return null
        }
        val entries = try {
            Json.parseToJsonElement(answer.text()) as? JsonArray
        } catch (e: Exception) {
            null
        }
        if (entries == null) {
            results += ProbeResult(
                name, Outcome.REFUSED, answer.status,
                "The catalog answered ${answer.status} but not with a list of models: " + excerpt(answer.text(), token),
            )
            return null
        }
        val byId = entries.mapNotNull { it as? JsonObject }
            .mapNotNull { m -> (m["id"] as? JsonPrimitive)?.contentOrNull?.let { it to m } }
            .toMap()
        results += ProbeResult(name, Outcome.REACHABLE, answer.status, "${byId.size} models in the catalog.")
        return byId
    }

    private fun listing(model: String, entry: JsonObject?): ProbeResult {
        val name = "github_models.model:$model"
        if (entry == null) {
            return ProbeResult(
                name, Outcome.REFUSED,
                detail = "Not in the catalog. Check the ID in owner.json against the GitHub Models marketplace.",
            )
        }
        val tier = (entry["rate_limit_tier"] as? JsonPrimitive)?.contentOrNull
        val limits = entry["limits"] as? JsonObject
        val input = (limits?.get("max_input_tokens") as? JsonPrimitive)?.longOrNull
        val output = (limits?.get("max_output_tokens") as? JsonPrimitive)?.longOrNull
        val parts = buildList {
            add("In the catalog")
            if (tier != null) add("rate-limit tier $tier")
            // The model's own limits. The free tier caps a request lower than this; the inference
            // probe's headers say by how much.
            if (input != null) add("the model takes up to $input input tokens")
            if (output != null) add("and writes up to $output")
        }
        return ProbeResult(name, Outcome.REACHABLE, detail = parts.joinToString(", ") + ".")
    }

    /** One request of a few tokens, for the headers it comes back with. */
    private fun ask(model: String): ProbeResult {
        val name = "github_models.inference:$model"
        val body = buildJsonObject {
            put("model", model)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", "Reply with the single word OK.")
                })
            })
            put("max_tokens", 5)
        }.toString().toByteArray()
        val started = nanoTime()
        val answer = try {
            http.send(
                HttpCall(
                    "POST", inferenceUrl,
                    headers() + ("Content-Type" to "application/json"),
                    body,
                ),
            )
        } catch (e: Exception) {
            return unreachable(name, e)
        }
        val ms = (nanoTime() - started) / 1_000_000
        if (!answer.ok) return refused(name, answer)
        // ⚠️ A 2xx is not an answer. Since GitHub Models was retired (GitHub changelog, 30 July 2026) its
        // host answers every request, whatever the method or path and with or without a token, with
        // `200 text/plain "OK"`. The first staging run reported exactly that as REACHABLE. Only a body
        // that is genuinely a chat completion counts.
        val reply = try {
            Json.parseToJsonElement(answer.text()) as? JsonObject
        } catch (e: Exception) {
            null
        }
        val message = ((reply?.get("choices") as? JsonArray)?.firstOrNull() as? JsonObject)?.get("message")
        if (message !is JsonObject) {
            return ProbeResult(
                name, Outcome.REFUSED, answer.status,
                "Answered ${answer.status} in $ms ms, but not with a chat completion: " +
                    excerpt(answer.text(), token).ifEmpty { "(no body)" },
                rateLimit(answer),
            )
        }
        val usage = reply?.get("usage") as? JsonObject
        val prompt = (usage?.get("prompt_tokens") as? JsonPrimitive)?.intOrNull
        val completion = (usage?.get("completion_tokens") as? JsonPrimitive)?.intOrNull
        val tokens = if (prompt != null && completion != null) ", using $prompt prompt and $completion reply tokens" else ""
        return ProbeResult(name, Outcome.REACHABLE, answer.status, "Answered in $ms ms$tokens.", rateLimit(answer))
    }

    private fun refused(name: String, answer: HttpAnswer): ProbeResult {
        val why = when (answer.status) {
            401 -> "The token was not accepted. "
            403 -> "The token was refused. In a workflow this usually means the models: read permission is missing. "
            404 -> "Not found. For a model, the ID is wrong. "
            429 -> "Rate limited: today's free allowance may already be spent. "
            else -> ""
        }
        return ProbeResult(
            name, Outcome.REFUSED, answer.status,
            "$why${answer.status}: " + excerpt(answer.text(), token).ifEmpty { "(no body)" },
            rateLimit(answer),
        )
    }

    private fun unreachable(name: String, e: Exception): ProbeResult =
        ProbeResult(name, Outcome.UNREACHABLE, detail = excerpt("${e::class.simpleName}: ${e.message}", token))

    companion object {
        const val CATALOG_URL = "https://models.github.ai/catalog/models"
        const val INFERENCE_URL = "https://models.github.ai/inference/chat/completions"
        const val API_VERSION = "2022-11-28"

        /** The rate-limit headers a response carried, sorted by name, so the manifest is stable. */
        fun rateLimit(answer: HttpAnswer): Map<String, String> =
            answer.headers.entries
                .filter { it.key.lowercase().startsWith("x-ratelimit") || it.key.equals("retry-after", ignoreCase = true) }
                .associate { it.key.lowercase() to it.value.joinToString(", ") }
                .toSortedMap()
    }
}

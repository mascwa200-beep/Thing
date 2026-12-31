package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.Outcome
import dev.mascwa.worldstate.payload.ProbeResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Whether GDELT's files are current (DEV-07): `lastupdate.txt` must name a GKG file less than an hour
 * old. A 200 is not an answer by itself; the list has to name a recent file.
 */
class GdeltFeedProbe(private val http: Transport, private val clock: Clock, private val base: String = GdeltFeed.BASE) {
    fun run(enabled: Boolean): ProbeResult {
        if (!enabled) {
            return ProbeResult("gdelt", Outcome.SKIPPED, detail = "GDELT is switched off in the configuration (sources.gdelt.enabled).")
        }
        val answer = try {
            http.send(HttpCall("GET", base + GdeltFeed.LAST_UPDATE))
        } catch (e: Exception) {
            return ProbeResult("gdelt", Outcome.UNREACHABLE, detail = "GDELT's file list did not answer: ${e::class.simpleName}.")
        }
        val file = (if (answer.ok) GdeltFeed.lastUpdate(answer.text()) else null)
            ?: return ProbeResult(
                "gdelt", Outcome.REFUSED, answer.status,
                "GDELT's file list answered ${answer.status} without naming a GKG file: ${excerpt(answer.text(), null, 160)}",
            )
        val age = Duration.between(file.slot, Instant.now(clock))
        val newest = "${GdeltFeed.stamp(file.slot)} UTC"
        return if (age < MAX_AGE) {
            ProbeResult("gdelt", Outcome.REACHABLE, answer.status, "The newest file is from $newest, ${maxOf(0L, age.toMinutes())} minutes old.")
        } else {
            ProbeResult("gdelt", Outcome.REFUSED, answer.status, "The newest file is from $newest, ${age.toHours()} hours old: GDELT has stopped publishing.")
        }
    }

    companion object {
        val MAX_AGE: Duration = Duration.ofHours(1)
    }
}

/**
 * Whether the Guardian key works: one search for one result, a single call of the key's 500 a day.
 * Run whenever a key is present, even while Guardian ingestion is switched off, so the owner learns
 * that the key they added works before it is needed.
 */
class GuardianProbe(private val http: Transport, private val key: String?) {
    fun run(): ProbeResult {
        if (key.isNullOrBlank()) {
            return ProbeResult("guardian", Outcome.SKIPPED, detail = "GUARDIAN_API_KEY is not set.")
        }
        val answer = try {
            http.send(HttpCall("GET", "$SEARCH?page-size=1&api-key=" + URLEncoder.encode(key, Charsets.UTF_8)))
        } catch (e: Exception) {
            return ProbeResult("guardian", Outcome.UNREACHABLE, detail = "The Guardian did not answer: ${e::class.simpleName}.")
        }
        val response = runCatching { (Json.parseToJsonElement(answer.text()) as JsonObject)["response"] as JsonObject }.getOrNull()
        val status = (response?.get("status") as? JsonPrimitive)?.contentOrNull
        return when {
            answer.status == 401 || answer.status == 403 ->
                ProbeResult("guardian", Outcome.REFUSED, answer.status, "The Guardian refused the key: ${excerpt(answer.text(), key, 160)}")
            answer.ok && status == "ok" -> {
                val tier = (response["userTier"] as? JsonPrimitive)?.contentOrNull ?: "unknown"
                ProbeResult("guardian", Outcome.REACHABLE, answer.status, "The key works ($tier tier).")
            }
            else -> ProbeResult("guardian", Outcome.REFUSED, answer.status, "The Guardian answered ${answer.status}: ${excerpt(answer.text(), key, 160)}")
        }
    }

    companion object {
        const val SEARCH = "https://content.guardianapis.com/search"
    }
}

/**
 * OpenRouter, the model provider (DEV-05), asked three things:
 * 1. **key** — does the key work, and has the account ever bought credits (which decides whether the
 *    free models allow 50 requests a day or 1,000)?
 * 2. **models** — is every configured model still in the public catalogue? Free models come and go.
 * 3. **inference**, staging only — does the fast model really answer? A 2xx alone is not an answer: the
 *    retired GitHub Models answered `200 "OK"` to everything (F-01), so this needs a completion.
 *
 * ⚠️ The completion is sent only to a `:free` model while the daily stop is US$0. Configuration already
 * refuses anything else in that case; this checks again at the point of spending.
 */
class OpenRouterProbe(private val http: Transport, private val key: String?) {

    fun run(models: List<String>, inference: Boolean, stopUsd: Double): List<ProbeResult> {
        if (key.isNullOrBlank()) {
            return listOf(ProbeResult("openrouter", Outcome.SKIPPED, detail = "OPENROUTER_API_KEY is not set."))
        }
        val out = ArrayList<ProbeResult>()
        out += keyProbe()
        out += catalogue(models.distinct())
        if (inference) out += completion(models, stopUsd)
        return out
    }

    private fun headers(): Map<String, String> = mapOf("Authorization" to "Bearer $key", "Accept" to "application/json")

    private fun keyProbe(): ProbeResult {
        val answer = send(HttpCall("GET", KEY_URL, headers())) ?: return unreachable("openrouter key")
        if (answer.status == 401 || answer.status == 403) {
            return ProbeResult("openrouter key", Outcome.REFUSED, answer.status, "OpenRouter refused the key: ${excerpt(answer.text(), key, 160)}")
        }
        val data = runCatching { (Json.parseToJsonElement(answer.text()) as JsonObject)["data"] as JsonObject }.getOrNull()
        if (!answer.ok || data == null) {
            return ProbeResult("openrouter key", Outcome.REFUSED, answer.status, "OpenRouter answered ${answer.status}: ${excerpt(answer.text(), key, 160)}")
        }
        val neverPaid = (data["is_free_tier"] as? JsonPrimitive)?.booleanOrNull
        val usage = (data["usage"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        val limit = when (neverPaid) {
            true -> "No credits have been bought, so the free models allow 50 requests a day."
            false -> "Credits have been bought, so the free models allow 1,000 requests a day."
            null -> "OpenRouter did not say whether credits have been bought."
        }
        val spent = if (usage > 0) " The key has spent US\$${"%.4f".format(java.util.Locale.US, usage)} in all." else ""
        return ProbeResult("openrouter key", Outcome.REACHABLE, answer.status, "The key works. $limit$spent")
    }

    private fun catalogue(models: List<String>): ProbeResult {
        val answer = send(HttpCall("GET", MODELS_URL, mapOf("Accept" to "application/json"))) ?: return unreachable("openrouter models")
        val ids = runCatching {
            ((Json.parseToJsonElement(answer.text()) as JsonObject)["data"] as JsonArray)
                .mapNotNull { ((it as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull }.toSet()
        }.getOrNull()
        if (!answer.ok || ids == null) {
            return ProbeResult("openrouter models", Outcome.REFUSED, answer.status, "The catalogue answered ${answer.status}.")
        }
        val missing = models.filter { it !in ids }
        return if (missing.isEmpty()) {
            ProbeResult("openrouter models", Outcome.REACHABLE, answer.status, "All ${models.size} configured models are in the catalogue of ${ids.size}.")
        } else {
            ProbeResult("openrouter models", Outcome.REFUSED, answer.status, "Not in the catalogue any more: ${missing.joinToString(", ")}.")
        }
    }

    /**
     * One completion, from the first configured model that gives one. A free model is often busy upstream
     * (a 429 from its provider), and one busy model says nothing about the others, so each distinct model
     * is asked in turn; health is degraded only when none answers. Paid models are left out while the
     * daily stop is US$0.
     */
    private fun completion(models: List<String>, stopUsd: Double): ProbeResult {
        val allowed = models.distinct().filter { stopUsd > 0.0 || it.endsWith(":free") }
        if (allowed.isEmpty()) {
            return ProbeResult("openrouter inference", Outcome.SKIPPED,
                detail = "${models.joinToString(", ")}: no free model, and the daily stop is US\$0.")
        }
        val tried = ArrayList<Asked>()
        for (model in allowed) {
            val asked = ask(model)
            tried += asked
            val content = asked.content ?: continue
            val before = tried.dropLast(1).joinToString("; ") { "${it.model} gave ${it.status ?: "no answer"}" }
            return ProbeResult("openrouter inference", Outcome.REACHABLE, asked.status,
                "${asked.model} answered: ${excerpt(content, key, 60)}" + (if (before.isEmpty()) "" else " (before it, $before)"),
                asked.limits)
        }
        val last = tried.last()
        return ProbeResult("openrouter inference", if (tried.all { it.status == null }) Outcome.UNREACHABLE else Outcome.REFUSED,
            last.status,
            "No model gave a completion: ${tried.joinToString(", ") { "${it.model} ${it.status ?: "no answer"}" }}. " +
                "The last said: ${excerpt(last.body, key, 160)}",
            last.limits)
    }

    private class Asked(val model: String, val status: Int?, val content: String?, val body: String, val limits: Map<String, String>)

    private fun ask(model: String): Asked {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 60)
            put("temperature", 0)
            put("messages", buildJsonArray {
                add(buildJsonObject { put("role", "user"); put("content", "Reply with the single word: ready") })
            })
        }
        val call = HttpCall("POST", CHAT_URL, headers() + ("Content-Type" to "application/json"), body.toString().toByteArray())
        val answer = send(call) ?: return Asked(model, null, null, "OpenRouter did not answer.", emptyMap())
        val limits = answer.headers.filterKeys { it.lowercase().startsWith("x-ratelimit") }
            .mapValues { it.value.firstOrNull().orEmpty() }.toSortedMap()
        val content = runCatching {
            val choice = ((Json.parseToJsonElement(answer.text()) as JsonObject)["choices"] as JsonArray)[0] as JsonObject
            ((choice["message"] as JsonObject)["content"] as? JsonPrimitive)?.contentOrNull
        }.getOrNull()?.trim()
        // A 2xx is not an answer (F-01): only a non-empty completion counts.
        return Asked(model, answer.status, content.takeIf { answer.ok && !it.isNullOrEmpty() }, answer.text(), limits)
    }

    private fun send(call: HttpCall): HttpAnswer? = try {
        http.send(call)
    } catch (e: Exception) {
        null
    }

    private fun unreachable(name: String) = ProbeResult(name, Outcome.UNREACHABLE, detail = "OpenRouter did not answer.")

    companion object {
        const val KEY_URL = "https://openrouter.ai/api/v1/key"
        const val MODELS_URL = "https://openrouter.ai/api/v1/models"
        const val CHAT_URL = "https://openrouter.ai/api/v1/chat/completions"
    }
}

/**
 * What a run itself found when it asked the models, as one more finding beside the probes (DEV-16).
 *
 * The catalogue probe says a model is listed, not that it answers: on 2026-12-16 production's one model was
 * listed through two runs in which it answered nothing, and both runs read OK. A model job that gets no answer
 * leaves its work for the next run and does not fail, so nothing else showed it. This reads the run's own
 * `model_call` rows. Requests sent and none answered is UNREACHABLE; answers that all failed their checks, and a
 * day's ceiling that is used up, are REFUSED. Each makes the run's health DEGRADED.
 *
 * The ceiling counts whether it was used up before the run or during it. Staging's first run with this finding
 * (2026-12-16, 20:23 UTC) sent six requests for the merge and reached its ceiling with them; the gate then gated
 * nothing, and the run read "5 of 6 usable" and OK. From that moment nothing more is asked until 00:00 UTC, and
 * the run that reaches the ceiling has to say so, not only the runs after it (DEV-18).
 */
object ModelAnswers {
    const val NAME = "model answers"

    /** Null when the run had no reason to ask: no key, or nothing due. */
    fun probe(store: Store, config: EffectiveConfig, since: Instant, now: Instant): ProbeResult? {
        val sent = store.long("SELECT COUNT(*) FROM model_call WHERE at >= ?", since)
        // The model client refuses before it sends once the day's requests are used up, and writes no row.
        val ceiling = ModelClient.ceiling(config)
        val usedUp = ModelClient.usedToday(store, now).let { it > 0 && it >= ceiling }
        if (sent == 0L) {
            return if (usedUp) {
                ProbeResult(NAME, Outcome.REFUSED, detail = "Today's ceiling of $ceiling model requests was used up before this run, so it sent none.")
            } else {
                null
            }
        }
        val answered = store.long("SELECT COUNT(*) FROM model_call WHERE at >= ? AND outcome = 'ANSWERED'", since)
        val usable = store.long("SELECT COUNT(*) FROM model_call WHERE at >= ? AND outcome = 'ANSWERED' AND valid = 1", since)
        return when {
            answered == 0L ->
                ProbeResult(NAME, Outcome.UNREACHABLE, detail = "This run sent $sent model requests and none was answered, so it gated nothing and wrote nothing.")
            usable == 0L ->
                ProbeResult(NAME, Outcome.REFUSED, detail = "This run sent $sent model requests; $answered were answered and none of the answers could be used.")
            // Reached during the run: the jobs after that point were refused, and so is every run until 00:00 UTC.
            usedUp ->
                ProbeResult(
                    NAME, Outcome.REFUSED,
                    detail = "$usable of this run's $sent model requests gave an answer that could be used, and they used up today's ceiling of $ceiling: nothing more is asked until 00:00 UTC.",
                )
            else ->
                ProbeResult(NAME, Outcome.REACHABLE, detail = "$usable of this run's $sent model requests gave an answer that could be used.")
        }
    }
}

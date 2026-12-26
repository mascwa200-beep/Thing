package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

/** The model tiers of §14.1, by their keys in `models` (DEV-05: OpenRouter's free models). */
enum class Tier(val key: String) { FAST("fast"), MAIN("main"), STRONGEST("strongest") }

/**
 * One prompt of Chapter 14. [name] (`prompt.gate.v1`) is what DAT-03 asks every output to carry, and
 * what each `model_call` row records, so a change of wording can be traced to the results it gave.
 */
/**
 * [reasoning] is OpenRouter's reasoning effort ("low", "medium" or "high"), or null to leave it to the model.
 * Every free model is a reasoning model, and its thinking is billed against [maxTokens] with the answer.
 */
class Prompt(val id: String, val version: Int, val tier: Tier, val task: String, val maxTokens: Int, val reasoning: String? = null) {
    val name: String get() = "prompt.$id.v$version"
}

/** What a task made of a model's JSON: the value, or every reason it was refused (§14.13). */
class Checked<out T> private constructor(private val held: T?, val errors: List<String>) {
    val passed: Boolean get() = errors.isEmpty()

    @Suppress("UNCHECKED_CAST")
    val value: T get() = if (passed) held as T else throw IllegalStateException("refused: $errors")

    companion object {
        fun <T> ok(value: T): Checked<T> = Checked(value, emptyList())
        fun fail(errors: List<String>): Checked<Nothing> = Checked(null, errors.ifEmpty { listOf("The answer was refused.") })
        fun fail(error: String): Checked<Nothing> = fail(listOf(error))
    }
}

/** The end of one [ModelClient.ask]. */
sealed interface Answer<out T> {
    /** [model] gave [value]; [attempts] is 1, or 2 after the one retry. */
    class Ok<T>(val value: T, val model: String, val attempts: Int) : Answer<T>

    /** Nothing usable. The caller sends the item to its fallback: HOLD, skip, AMBIGUOUS or discard (§14.13). */
    class Failed(val reason: String, val attempts: Int) : Answer<Nothing>
}

/**
 * The engine's one way to ask a model (Phase 2).
 *
 * Rules it keeps, each held by a test:
 * - **Free only while the stop is US\$0.** Config validation already refuses a model without `:free`
 *   (DEV-05); the chain filters again, so nothing paid is ever called by mistake.
 * - **A busy model hands on.** A free model is often rate-limited upstream (429); one busy model says
 *   nothing about the others, so each attempt walks the tier's chain, pauses once, and walks it again.
 *   A model that answered 429 is asked last for the rest of the job, so a model busy upstream stops costing
 *   requests; it moves back when it answers. So is a model that gave no answer at all twice running: one
 *   request without an answer is a dropped connection, and two are a model that is down (DEV-16). A refused
 *   key (401 or 403) stops at once, because no other model will take it either.
 * - **A slow model hands on too (DEV-32).** Every request has [REQUEST_LIMIT] for its whole answer. The
 *   transport's own timeout ends when the headers arrive, and the service sends those at once: on 2026-12-23
 *   the writer's model took 15 to 27 minutes a draft, the story job got one draft and its retry into its 25
 *   minutes, and production wrote 4 stories in a day. A request past the limit counts as no answer, and its
 *   model is asked last for the rest of the job at once: unlike a dropped connection, the next would wait
 *   as long.
 * - **A withdrawn model is dropped.** Free models come and go: OpenRouter answers 404 for one it no longer
 *   serves. That says nothing about the others either, so the chain carries on, and the withdrawn model is
 *   not asked again in that job: it would cost a request every time and never answer. The next job asks it
 *   once more, so a model that comes back is used again without a change here.
 * - **A 2xx is not an answer (F-01).** Only non-empty content holding one JSON object is read.
 * - **A cut-off answer gets room.** A completion that stopped at the token limit (`finish_reason` length) is
 *   noted as cut off, and the one retry gets twice the budget, up to the ceiling ([budgetCeiling]): a reasoning model that
 *   spent its budget thinking cannot fix that by being told. A 2xx with nothing in it, from a model that
 *   used every token it was given, is the same thing: it ran out of room before it wrote a word. It is not
 *   a silent model, and no other model is asked to do better in the same room.
 * - **The room follows the model.** How much a model thinks is the model's, not the prompt's, so each
 *   request gets the prompt's budget times `models.token_budget_factor` ([budgetFactor]), and a prompt
 *   version stays as it shipped.
 * - **A retry gets room too (DEV-42).** The one retry carries the reasons its first answer was refused for, and
 *   a model that thinks, thinks about those as well. So it gets twice the room whatever the first answer was
 *   refused for, up to `models.token_budget_ceiling`.
 * - **One retry (§14.13).** An answer the task refuses is asked for again once, with the reasons; a second
 *   refusal is a [Answer.Failed], never a third request.
 * - **The day's ceiling.** Every request is a `model_call` row, and none is sent once today's rows (UTC)
 *   reach `models.daily_request_ceiling`. OpenRouter allows 1,000 free requests a day per account once
 *   credits are bought; staging and production share the key, so each has its own ceiling under that.
 * - **No secret in the record.** Notes are excerpts with the key taken out (the state file is public).
 */
class ModelClient(
    private val http: Transport,
    private val key: String?,
    private val store: Store,
    private val config: EffectiveConfig,
    private val clock: Clock,
    private val sleep: (Long) -> Unit,
    private val job: String,
) {
    /** Requests this client sent, for its job's counts. */
    var requests: Long = 0
        private set

    /** Models that answered 429, or gave no answer twice running, during this client's job: asked after the others. */
    private val busy = LinkedHashSet<String>()

    /** How many requests in a row each model has left without any answer. An answer clears it. */
    private val silent = HashMap<String, Int>()

    /** Models that answered 404 during this client's job: OpenRouter no longer serves them, so they are not asked again in it. */
    private val gone = LinkedHashSet<String>()

    fun <T> ask(prompt: Prompt, input: String, read: (JsonObject) -> Checked<T>): Answer<T> = ask(prompt, chain(prompt.tier), input) { o, _ -> read(o) }

    /** [ask], with a reader that is told which request the answer is to: 1, or 2 for §14.13's one retry. */
    fun <T> askCounted(prompt: Prompt, input: String, read: (JsonObject, Int) -> Checked<T>): Answer<T> = ask(prompt, chain(prompt.tier), input, read)

    /**
     * Asks [model] and no other. A golden set is scored for one model, so an answer from whichever model
     * happened to be free would be filed under the wrong name: when [model] is busy or gone, this fails, and
     * the set waits. [model] must be one of the tier's chain, which keeps the free-only rule.
     */
    fun <T> askOnly(model: String, prompt: Prompt, input: String, read: (JsonObject) -> Checked<T>): Answer<T> =
        ask(prompt, chain(prompt.tier).filter { it == model }, input) { o, _ -> read(o) }

    /** [askOnly], with a reader that is told which request the answer is to, as [askCounted]'s is. */
    fun <T> askOnlyCounted(model: String, prompt: Prompt, input: String, read: (JsonObject, Int) -> Checked<T>): Answer<T> =
        ask(prompt, chain(prompt.tier).filter { it == model }, input, read)

    private fun <T> ask(prompt: Prompt, chain: List<String>, input: String, read: (JsonObject, Int) -> Checked<T>): Answer<T> {
        if (key.isNullOrBlank()) return Answer.Failed("OPENROUTER_API_KEY is not set.", 0)
        if (chain.isEmpty()) return Answer.Failed("No free model is configured, and the daily stop is US\$0.", 0)
        var errors: List<String> = emptyList()
        val ceiling = budgetCeiling(config)
        var budget = minOf((prompt.maxTokens * budgetFactor(config)).toInt(), ceiling)
        var effort = prompt.reasoning
        for (attempt in 1..2) {
            val user = if (attempt == 1) firstText(prompt, input) else retryText(prompt, input, errors)
            when (val got = complete(prompt, chain, user, budget, effort)) {
                is Completion.None -> return Answer.Failed(got.reason, attempt)
                is Completion.Text -> {
                    val obj = jsonObjectIn(got.text)
                    val room = budget
                    // The one retry gets twice the room, up to the ceiling, whatever this answer is refused for
                    // (DEV-42). It carries the reasons with the request, and a model that thinks, thinks about
                    // those too: of 32 retries after a refused draft, 21 were cut off in the first request's room.
                    budget = minOf(budget * 2, ceiling)
                    val checked: Checked<T> = if (obj == null) {
                        Checked.fail(if (got.cutOff) "$CUT_OFF." else "The answer was not one JSON object.")
                    } else {
                        try {
                            read(obj, attempt)
                        } catch (e: Exception) {
                            Checked.fail("The answer could not be read (${e::class.simpleName}).")
                        }
                    }
                    store.execute(
                        "UPDATE model_call SET valid = ?, note = ? WHERE id = ?",
                        if (checked.passed) 1 else 0,
                        if (checked.passed) null else excerpt(checked.errors.joinToString("; "), key, REFUSAL_LIMIT),
                        got.callId,
                    )
                    if (checked.passed) return Answer.Ok(checked.value, got.model, attempt)
                    // Out of room with nothing to show for it. Where there is no more room to give, asking again
                    // the same way ends the same way and takes the model as long: in production on 2026-12-17 the
                    // writer's stand-in thought through 16,000 tokens twice running, four minutes each, for one
                    // re-write. What is left to give is less to think: the one retry asks for [LESS_THOUGHT], the
                    // effort every other prompt already runs at. A model that was already at it is not asked
                    // again. And an answer cut off twice was refused for nothing that is in it. Either way the
                    // failure reads [CUT_OFF], so a job can tell it from a draft that was read and refused.
                    if (obj == null && got.cutOff) {
                        val thinksLess = budget == room && effort != LESS_THOUGHT
                        if (attempt == 2 || (budget == room && !thinksLess)) return Answer.Failed("$CUT_OFF, at $room tokens, with nothing in it.", attempt)
                        if (thinksLess) effort = LESS_THOUGHT
                    }
                    errors = checked.errors
                }
            }
        }
        return Answer.Failed("Refused twice: ${excerpt(errors.joinToString("; "), key, REFUSAL_LIMIT)}", 2)
    }

    internal fun chain(tier: Tier): List<String> = chain(config, tier)

    private sealed interface Completion {
        class Text(val text: String, val model: String, val callId: Long, val cutOff: Boolean) : Completion
        class None(val reason: String) : Completion
    }

    private fun complete(prompt: Prompt, chain: List<String>, user: String, budget: Int, effort: String?): Completion {
        val tried = ArrayList<String>()
        for (round in 0 until ROUNDS) {
            val order = (chain.filter { it !in busy } + chain.filter { it in busy }).filter { it !in gone }
            // Nothing left to ask: a pause would change nothing.
            if (order.isEmpty()) break
            if (round > 0) sleep(PAUSE_MS)
            for (model in order) {
                val ceiling = ceiling(config)
                if (usedToday(store, Instant.now(clock)) >= ceiling) {
                    return Completion.None("Today's ceiling of $ceiling model requests is used up.")
                }
                val sent = send(model, prompt, user, budget, effort)
                when {
                    sent.text != null -> {
                        busy -= model
                        silent -= model
                        return Completion.Text(sent.text, model, sent.callId, sent.cutOff)
                    }
                    sent.status == 401 || sent.status == 403 ->
                        return Completion.None("OpenRouter refused the key (${sent.status}).")
                    else -> {
                        // No answer at all, twice running, is a model down upstream: on 2026-12-16 production's
                        // one model was, for two runs, and each try cost a minute or more before the chain moved
                        // on (DEV-16). Once is a dropped connection, and must not put the tier's own model behind
                        // a slower one for the rest of the job.
                        if (sent.status == null) silent[model] = (silent[model] ?: 0) + 1 else silent -= model
                        // Too slow is not a blip: the next request to it would wait as long again (DEV-32).
                        if (sent.status == 429 || (silent[model] ?: 0) >= 2 || sent.failure == SLOW) busy += model
                        if (sent.status == 404) gone += model
                        tried += "$model ${sent.status ?: "no answer (${sent.failure})"}"
                    }
                }
            }
        }
        if (tried.isEmpty()) return Completion.None("$NONE_SERVED: ${gone.joinToString(", ")}.")
        return Completion.None("$NO_ANSWER: ${tried.joinToString(", ")}.")
    }

    /** [failure] is the kind of failure when nothing came back at all, and null otherwise. */
    private class Sent(val status: Int?, val text: String?, val callId: Long, val cutOff: Boolean, val failure: String? = null)

    private fun send(model: String, prompt: Prompt, user: String, budget: Int, effort: String?): Sent {
        val body = buildJsonObject {
            put("model", model)
            put("temperature", 0)
            put("max_tokens", budget)
            effort?.let { putJsonObject("reasoning") { put("effort", it) } }
            putJsonObject("response_format") { put("type", "json_object") }
            put("messages", buildJsonArray {
                add(buildJsonObject { put("role", "system"); put("content", Prompts.HOUSE_RULES) })
                add(buildJsonObject { put("role", "user"); put("content", user) })
            })
        }
        val call = HttpCall(
            "POST", CHAT_URL,
            mapOf("Authorization" to "Bearer $key", "Accept" to "application/json", "Content-Type" to "application/json"),
            body.toString().toByteArray(),
            within = REQUEST_LIMIT,
        )
        requests++
        var failure: String? = null
        val answer = try {
            http.send(call)
        } catch (e: Exception) {
            // Only the kind of failure is kept: an exception's message may quote the request.
            failure = e.javaClass.simpleName.ifEmpty { "Exception" }
            null
        }
        val root = answer?.let { runCatching { Json.parseToJsonElement(it.text()) as? JsonObject }.getOrNull() }
        val content = runCatching {
            val choice = (root!!["choices"] as JsonArray)[0] as JsonObject
            ((choice["message"] as JsonObject)["content"] as? JsonPrimitive)?.contentOrNull
        }.getOrNull()?.trim()
        val text = content.takeIf { answer != null && answer.ok && !it.isNullOrEmpty() }
        val cutOff = runCatching {
            (((root!!["choices"] as JsonArray)[0] as JsonObject)["finish_reason"] as? JsonPrimitive)?.contentOrNull == "length"
        }.getOrDefault(false)
        val usage = root?.get("usage") as? JsonObject
        // Nothing in a 2xx, and every token of the budget used: the model ran out of room while thinking.
        val spent = usage?.get("completion_tokens")?.jsonPrimitive?.longOrNull
        val outOfRoom = text == null && answer != null && answer.ok && (cutOff || (spent != null && spent >= budget))
        val outcome = when {
            answer == null -> "NO_ANSWER"
            text != null -> "ANSWERED"
            answer.ok -> "EMPTY"
            answer.status == 429 -> "BUSY"
            answer.status in 400..499 -> "REFUSED"
            else -> "ERROR"
        }
        val note = when {
            text != null -> if (cutOff) "Cut off at $budget tokens." else null
            answer == null -> "OpenRouter did not answer ($failure)."
            outOfRoom -> "Nothing but thinking in $budget tokens."
            else -> excerpt(answer.text(), key, NOTE_LIMIT)
        }
        val id = store.transaction {
            store.execute(
                """
                INSERT INTO model_call (at, job, prompt, model, http_status, outcome, prompt_tokens, completion_tokens, cost_usd, note)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                Instant.now(clock), job, prompt.name, model, answer?.status, outcome,
                usage?.get("prompt_tokens")?.jsonPrimitive?.longOrNull,
                usage?.get("completion_tokens")?.jsonPrimitive?.longOrNull,
                (usage?.get("cost") as? JsonPrimitive)?.doubleOrNull?.coerceAtLeast(0.0) ?: 0.0,
                note,
            )
            store.long("SELECT last_insert_rowid()")
        }
        // An answer that ran out of room goes back as a cut-off one, empty, so the retry gets twice the room.
        return Sent(answer?.status, if (outOfRoom) "" else text, id, cutOff || outOfRoom, failure)
    }

    private fun firstText(prompt: Prompt, input: String): String =
        "${prompt.task}\n\nINPUT\n$input\n\nReturn only the JSON object the task describes."

    private fun retryText(prompt: Prompt, input: String, errors: List<String>): String =
        firstText(prompt, input) + "\n\nYOUR PREVIOUS ANSWER WAS REFUSED, FOR THESE REASONS:\n" +
            errors.joinToString("\n") { "- $it" } + "\nReturn a corrected JSON object only."

    companion object {
        const val CHAT_URL = "https://openrouter.ai/api/v1/chat/completions"

        /** How a failure reads when every model of the chain was asked and none answered. The jobs tell it by this. */
        const val NO_ANSWER = "No model answered"

        /**
         * How a failure reads when the model spent its whole budget and returned nothing, and either there was no
         * more room to give or the retry with more room ended the same way. Nothing was wrong with a draft.
         */
        const val CUT_OFF = "The answer was cut off at the token limit"

        /** The reasoning effort a retry asks for when an answer was cut off and no more room can be given (DEV-16). */
        const val LESS_THOUGHT = "low"

        /** How a failure reads when OpenRouter serves none of the configured models any more (each answered 404). */
        const val NONE_SERVED = "OpenRouter no longer serves any configured model"

        /**
         * How long one request may take, headers and body (DEV-32). Of the 378 drafts production's two models
         * answered from 17 Dec to the slowdown of 2026-12-23, nine in ten of either model's took under 5.3
         * minutes and the two longest 8.7 and 10.1. From that noon the writer's own took 15 to 27.
         */
        val REQUEST_LIMIT: Duration = Duration.ofMinutes(10)

        /** The kind of failure [send] records for a request that ran past [REQUEST_LIMIT]. */
        private val SLOW: String = SlowAnswer::class.java.simpleName

        /** Walks of the chain per attempt, with [PAUSE_MS] between them. */
        const val ROUNDS = 2
        const val PAUSE_MS = 10_000L
        const val NOTE_LIMIT = 300

        /**
         * How much of a draft's refusals is kept, in the request's note and in a hold's reason. More than
         * [NOTE_LIMIT], which bounds a model's raw text: a refusal is the engine's own words, one may give a
         * sentence of the draft back, and a note that ends after the first fault hides the others from whoever
         * reads the queue.
         */
        const val REFUSAL_LIMIT = 900

        /** The most room a request is given where `models.token_budget_ceiling` is not set. */
        const val MAX_BUDGET = 16_000

        /**
         * The most `models.token_budget_ceiling` may be. A request has [REQUEST_LIMIT] for its whole answer, and on
         * 24 and 25 Dec 2026 the model that writes gave 64 to 75 tokens a second (the middle of 121 requests on
         * the two profiles): ten minutes hold about 40,000.
         */
        const val MOST_ROOM = 40_000

        /**
         * Used when `models.daily_request_ceiling` is unset: OpenRouter's free allowance for an account that
         * has never bought credits, the smallest it could be.
         */
        const val DEFAULT_CEILING = 50

        /** The tier's model first, then the other configured ones, free only while the stop is US$0. */
        fun chain(config: EffectiveConfig, tier: Tier): List<String> {
            val models = config.models()
            val stop = config.double("budget", "stop_usd_per_day")
            val ordered = listOfNotNull(models[tier.key]) + Tier.entries.mapNotNull { models[it.key] }
            return ordered.distinct().filter { stop > 0.0 || it.endsWith(":free") }
        }

        /**
         * `models.token_budget_factor`: how much more room than a prompt asks for each request is given, from 1
         * to 4; absent means 1. A reasoning model's thinking is billed against the budget with its answer. The
         * prompts' budgets were set on a model that thought little; the ones that answer now use about twice
         * as much, and returned nothing at all where the budget ran out (DEV-16).
         */
        fun budgetFactor(config: EffectiveConfig): Double {
            val e = config.at("models", "token_budget_factor") ?: return 1.0
            return (e as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it in 1.0..4.0 }
                ?: throw ConfigError("models.token_budget_factor must be a number from 1 to 4, not $e.")
        }

        /**
         * `models.token_budget_ceiling`: the most room one request may be given, a whole number from [MAX_BUDGET]
         * to [MOST_ROOM]; absent means [MAX_BUDGET] (DEV-42). The 16,000 was this engine's own limit: OpenRouter
         * lets the model that writes now answer in 131,072 tokens.
         *
         * Measured on 2026-12-26, on the 194 drafts that model was asked for on the two profiles while it stood in
         * for the writer: 61 first requests were cut off at 16,000. The retry that asked for less thought in the
         * same room was cut off again 30 times in 60, and took as many tokens when it passed (7,740 to 15,518) as
         * a first request does. And 21 of 32 retries after a refused draft were cut off as well. So about one
         * draft in four was lost to the limit, with nothing wrong in it.
         */
        fun budgetCeiling(config: EffectiveConfig): Int {
            val e = config.at("models", "token_budget_ceiling") ?: return MAX_BUDGET
            return (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in MAX_BUDGET..MOST_ROOM }
                ?: throw ConfigError("models.token_budget_ceiling must be a whole number from $MAX_BUDGET to $MOST_ROOM, not $e.")
        }

        fun ceiling(config: EffectiveConfig): Int =
            config.at("models", "daily_request_ceiling")?.jsonPrimitive?.intOrNull?.takeIf { it >= 0 } ?: DEFAULT_CEILING

        /** Requests recorded since the start of today, UTC. */
        fun usedToday(store: Store, now: Instant): Long {
            val midnight = now.atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant()
            return store.long("SELECT COUNT(*) FROM model_call WHERE at >= ?", midnight)
        }

        /**
         * The one JSON object in a completion. Free models often wrap it in a code fence or a sentence, so
         * this takes the text from the first `{` to the last `}` and parses only that.
         */
        internal fun jsonObjectIn(text: String): JsonObject? {
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start < 0 || end <= start) return null
            return runCatching { Json.parseToJsonElement(text.substring(start, end + 1)) as? JsonObject }.getOrNull()
        }
    }
}

package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ModelClientTest {

    private val clock = MutableClock(Instant.parse("2026-12-13T09:30:00Z"))

    // Shaped like an OpenRouter key, built from parts so no scanner mistakes it for one.
    private val key = listOf("sk", "or", "v1", "0123456789abcdef".repeat(4)).joinToString("-")

    private val prompt = Prompt("test", 1, Tier.MAIN, "Return {\"greeting\": text}.", 100)

    private val greeting: (JsonObject) -> Checked<String> = { o ->
        val g = (o["greeting"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (g.isNullOrBlank()) Checked.fail("greeting is missing") else Checked.ok(g)
    }

    /** Staging with three distinct models of the tests' own, whatever the owner's file names today. */
    private fun config(ceiling: Int? = null): EffectiveConfig =
        stagingWithTestModels(models = if (ceiling == null) emptyMap() else mapOf("daily_request_ceiling" to JsonPrimitive(ceiling)))

    private fun client(store: Store, http: Transport, cfg: EffectiveConfig = config(), sleeps: MutableList<Long> = mutableListOf(), key: String? = this.key) =
        ModelClient(http, key, store, cfg, clock, { sleeps += it }, job = "test-job")

    private fun completion(content: String, finish: String = "stop") = json(200, buildJsonObject {
        put("choices", buildJsonArray {
            add(buildJsonObject {
                put("message", buildJsonObject { put("role", "assistant"); put("content", content) })
                put("finish_reason", finish)
            })
        })
        put("usage", buildJsonObject { put("prompt_tokens", 120); put("completion_tokens", 9); put("cost", 0) })
    }.toString())

    private fun body(call: HttpCall) = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject
    private fun modelOf(call: HttpCall) = body(call)["model"]!!.jsonPrimitive.content
    private fun userOf(call: HttpCall) = body(call)["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonPrimitive.content
    private fun outcomes(store: Store) = store.query("SELECT outcome FROM model_call ORDER BY id") { it.getString(1) }

    @Test
    fun theTiersModelAnswersAndTheRequestIsRecorded() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val net = FakeTransport { completion("{\"greeting\": \"hello\"}") }
            val answer = client(store, net, cfg).ask(prompt, "INPUT TEXT", greeting) as Answer.Ok
            assertEquals(listOf("hello", main, 1), listOf(answer.value, answer.model, answer.attempts))
            assertEquals(listOf(main), net.calls.map { modelOf(it) })
            val row = store.query(
                "SELECT job, prompt, model, http_status, outcome, valid, prompt_tokens, completion_tokens, cost_usd, note FROM model_call",
            ) { r -> listOf(r.getString(1), r.getString(2), r.getString(3), r.getInt(4), r.getString(5), r.getInt(6), r.getLong(7), r.getLong(8), r.getDouble(9), r.getString(10)) }
            assertEquals(listOf(listOf("test-job", "prompt.test.v1", main, 200, "ANSWERED", 1, 120L, 9L, 0.0, null)), row)
            // The house rules go first, the task and input after them, and JSON is asked for.
            val sent = body(net.calls[0])
            assertEquals(Prompts.HOUSE_RULES, sent["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonPrimitive.content)
            assertEquals("json_object", sent["response_format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
            assertTrue(userOf(net.calls[0]).startsWith(prompt.task) && userOf(net.calls[0]).contains("INPUT TEXT"))
        }
    }

    @Test
    fun aBusyModelHandsOnToTheNextOne() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val net = FakeTransport { call ->
                if (modelOf(call) == main) json(429, "{\"error\":{\"message\":\"rate-limited upstream\"}}") else completion("{\"greeting\": \"hi\"}")
            }
            val answer = client(store, net, cfg).ask(prompt, "x", greeting) as Answer.Ok
            assertEquals(cfg.models().getValue("fast"), answer.model)
            assertEquals(listOf("BUSY", "ANSWERED"), outcomes(store))
        }
    }

    // A model busy upstream is asked last for the rest of the job, so it stops costing requests.
    @Test
    fun aBusyModelIsAskedLastForTheRestOfTheJob() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val fast = cfg.models().getValue("fast")
            val net = FakeTransport { call -> if (modelOf(call) == main) json(429, "busy") else completion("{\"greeting\": \"hi\"}") }
            val c = client(store, net, cfg)
            repeat(3) { assertTrue(c.ask(prompt, "x", greeting) is Answer.Ok) }
            assertEquals(listOf(main, fast, fast, fast), net.calls.map { modelOf(it) })
        }
    }

    // OpenRouter's refusals name the account they were sent from. The state file is published, so a note is kept
    // without it. From 2026-12-16 to 2026-12-19 it was not: 16 notes in production and 19 on staging held one.
    @Test
    fun aRefusalIsKeptWithoutTheAccountItNames() {
        migratedStore().use { store ->
            val account = listOf("user_", "3Fx9Qa", "Zk81Lm", "P0tYv2", "Gh7").joinToString("")
            val body = "{\"error\":{\"message\":\"Provider returned error\",\"code\":400,\"metadata\":{\"raw\":\"{\\\"status\\\":400," +
                "\\\"detail\\\":\\\"DEGRADED function cannot be invoked\\\"}\",\"provider_name\":\"Nvidia\"}},\"user_id\":\"$account\"}"
            val c = client(store, FakeTransport { json(400, body) })
            assertTrue(c.ask(prompt, "x", greeting) is Answer.Failed)
            val notes = store.query("SELECT note FROM model_call") { it.getString(1) }
            assertTrue(notes.toString(), notes.isNotEmpty() && notes.all { "DEGRADED function cannot be invoked" in it && "\"user_id\":\"[removed]\"" in it })
            assertTrue(notes.toString(), notes.none { account in it || "3Fx9Qa" in it })
            // Cut short, written inside another string, or standing alone: no form of it is kept.
            assertEquals("\"user_id\":\"[removed]", withoutAccountIds("\"user_id\":\"${account.take(11)}…"))
            assertEquals("{\\\"user_id\\\":\\\"[removed]\\\"}", withoutAccountIds("{\\\"user_id\\\":\\\"$account\\\"}"))
            assertEquals("sent by user_[removed] today", withoutAccountIds("sent by $account today"))
            assertEquals("a user_agent and a user_message", withoutAccountIds("a user_agent and a user_message"))
            assertEquals("doing it twice changes nothing", withoutAccountIds(body), withoutAccountIds(withoutAccountIds(body)))
            // It goes before the text is cut to length, so no part of one is left at the cut.
            val long = "x".repeat(285) + " \"user_id\":\"$account\""
            val cut = excerpt(long, null, 300)
            assertTrue(cut, cut.endsWith(" \"user_id\":\"[re…") && "user_3" !in cut)
        }
    }

    // Free models come and go. OpenRouter answers 404 for one it no longer serves, and asking it again would
    // cost a request every time, so it is left out for the rest of the job, even when every other model is busy.
    @Test
    fun aWithdrawnModelIsNotAskedAgainInThatJob() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val fast = cfg.models().getValue("fast")
            val strongest = cfg.models().getValue("strongest")
            val net = FakeTransport { call ->
                if (modelOf(call) == main) json(404, "{\"error\":{\"message\":\"This model is unavailable for free.\"}}") else json(429, "busy")
            }
            val sleeps = mutableListOf<Long>()
            val c = client(store, net, cfg, sleeps)
            assertTrue(c.ask(prompt, "x", greeting) is Answer.Failed)
            // The second walk of the chain leaves the withdrawn model out; a busy one is still asked.
            assertEquals(listOf(main, fast, strongest, fast, strongest), net.calls.map { modelOf(it) })
            assertEquals(listOf("REFUSED", "BUSY", "BUSY", "BUSY", "BUSY"), outcomes(store))
            assertTrue(c.ask(prompt, "x", greeting) is Answer.Failed)
            assertEquals(listOf(fast, strongest, fast, strongest), net.calls.drop(5).map { modelOf(it) })
            // A new job asks it once more, so a model that comes back is used again.
            val later = FakeTransport { completion("{\"greeting\": \"hi\"}") }
            assertEquals(main, (client(store, later, cfg).ask(prompt, "x", greeting) as Answer.Ok).model)
        }
    }

    // A model that gives no answer twice running is down upstream. It is asked last for the rest of the job, and the
    // record says what kind of failure it was, without the failure's own words.
    @Test
    fun aModelThatGaveNoAnswerTwiceRunningIsAskedLastForTheRestOfTheJob() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val fast = cfg.models().getValue("fast")
            val net = FakeTransport { call ->
                if (modelOf(call) == main) throw java.net.http.HttpTimeoutException("request to $key timed out") else completion("{\"greeting\": \"hello\"}")
            }
            val c = client(store, net, cfg)
            repeat(3) { assertEquals(fast, (c.ask(prompt, "x", greeting) as Answer.Ok).model) }
            assertEquals(
                "asked first twice, and after the second silence the third question goes straight to a model that answers",
                listOf(main, fast, main, fast, fast), net.calls.map { modelOf(it) },
            )
            assertEquals(listOf("NO_ANSWER", "ANSWERED", "NO_ANSWER", "ANSWERED", "ANSWERED"), outcomes(store))
            assertEquals(
                "OpenRouter did not answer (HttpTimeoutException).",
                store.query("SELECT note FROM model_call ORDER BY id LIMIT 1") { it.getString(1) }.single(),
            )
            // A new job asks it first once more, so a model that comes back is used again.
            val back = FakeTransport { completion("{\"greeting\": \"hi\"}") }
            assertEquals(main, (client(store, back, cfg).ask(prompt, "x", greeting) as Answer.Ok).model)
        }
    }

    // DEV-32. The transport's own timeout ends when a response's headers arrive, and the service sends those at
    // once: on 2026-12-23 the writer's model took 15 to 27 minutes a draft and nothing ended the request. So every
    // model request carries a limit for the whole exchange.
    @Test
    fun everyModelRequestCarriesALimitForItsWholeAnswer() {
        migratedStore().use { store ->
            val net = FakeTransport { completion("{\"greeting\": \"hello\"}") }
            client(store, net).ask(prompt, "x", greeting)
            assertEquals(java.time.Duration.ofMinutes(10), net.calls.single().within)
            assertEquals(ModelClient.REQUEST_LIMIT, net.calls.single().within)
        }
    }

    // A model that wrote past the limit is slow, not cut off: it is asked last for the rest of the job at once, or the
    // next request would wait as long again. Its request is on record as one without an answer, and a new job asks it
    // first once more.
    @Test
    fun aModelThatIsTooSlowIsAskedLastAtOnce() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val fast = cfg.models().getValue("fast")
            val net = FakeTransport { call ->
                if (modelOf(call) == main) throw SlowAnswer(call.within!!) else completion("{\"greeting\": \"hello\"}")
            }
            val c = client(store, net, cfg)
            repeat(3) { assertEquals(fast, (c.ask(prompt, "x", greeting) as Answer.Ok).model) }
            assertEquals("asked first once, and not first again in this job", listOf(main, fast, fast, fast), net.calls.map { modelOf(it) })
            assertEquals(listOf("NO_ANSWER", "ANSWERED", "ANSWERED", "ANSWERED"), outcomes(store))
            assertEquals(
                "OpenRouter did not answer (SlowAnswer).",
                store.query("SELECT note FROM model_call ORDER BY id LIMIT 1") { it.getString(1) }.single(),
            )
            val back = FakeTransport { completion("{\"greeting\": \"hi\"}") }
            assertEquals(main, (client(store, back, cfg).ask(prompt, "x", greeting) as Answer.Ok).model)
        }
    }

    // Asked last, a slow model is still asked when the others give nothing: it is put behind them, not dropped.
    @Test
    fun aSlowModelIsStillAskedWhenTheOthersGiveNothing() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val fast = cfg.models().getValue("fast")
            val strongest = cfg.models().getValue("strongest")
            var n = 0
            val net = FakeTransport { call ->
                n++
                when {
                    modelOf(call) == main && n == 1 -> throw SlowAnswer(call.within!!)
                    modelOf(call) != main && n >= 3 -> json(429, "{}")
                    else -> completion("{\"greeting\": \"hello\"}")
                }
            }
            val c = client(store, net, cfg)
            assertEquals(fast, (c.ask(prompt, "x", greeting) as Answer.Ok).model)   // 1: main too slow, 2: fast answers
            // 3 and 4: the two asked before it are busy; 5: main, asked last, answers in time now.
            assertEquals(main, (c.ask(prompt, "x", greeting) as Answer.Ok).model)
            assertEquals(listOf(main, fast, fast, strongest, main), net.calls.map { modelOf(it) })
        }
    }

    // One request without an answer is a dropped connection, not a model down: the tier's own model is asked first
    // again at the next request, and an answer clears the count. Otherwise one blip would leave the rest of the job
    // to a slower model.
    @Test
    fun oneRequestWithoutAnAnswerDoesNotPutTheTiersModelBehindTheOthers() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val fast = cfg.models().getValue("fast")
            var blips = setOf(1, 4)
            var n = 0
            val net = FakeTransport { call ->
                n++
                if (modelOf(call) == main && n in blips) throw java.io.IOException("connection reset") else completion("{\"greeting\": \"hello\"}")
            }
            val c = client(store, net, cfg)
            assertEquals(fast, (c.ask(prompt, "x", greeting) as Answer.Ok).model)   // 1: main silent, 2: fast answers
            assertEquals(main, (c.ask(prompt, "x", greeting) as Answer.Ok).model)   // 3: main answers, which clears its count
            assertEquals(fast, (c.ask(prompt, "x", greeting) as Answer.Ok).model)   // 4: main silent again, 5: fast answers
            assertEquals(main, (c.ask(prompt, "x", greeting) as Answer.Ok).model)   // 6: still asked first: never two running
            assertEquals(listOf(main, fast, main, main, fast, main), net.calls.map { modelOf(it) })
        }
    }

    // When nothing answers, the reason names each model and the kind of failure, so a run's notice says which it was.
    @Test
    fun whenNoModelAnswersTheReasonNamesTheKindOfFailure() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val net = FakeTransport { throw java.io.IOException("connection reset while sending $key") }
            val failed = client(store, net, cfg).ask(prompt, "x", greeting) as Answer.Failed
            assertTrue(failed.reason, failed.reason.startsWith("No model answered: $main no answer (IOException), "))
            assertTrue("the failure's own words are not kept: ${failed.reason}", !failed.reason.contains(key))
            assertEquals(3 * ModelClient.ROUNDS, net.calls.size)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM model_call WHERE note LIKE '%' || ? || '%'", key))
        }
    }

    // A golden set is scored for one model, so only that model may answer it: a busy one is not stood in for.
    @Test
    fun askingOneModelNeverFallsBackToAnother() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val fast = cfg.models().getValue("fast")
            val net = FakeTransport { call -> if (modelOf(call) == fast) json(429, "busy") else completion("{\"greeting\": \"hi\"}") }
            val c = client(store, net, cfg)
            val refused = c.askOnly(fast, prompt, "x", greeting) as Answer.Failed
            assertTrue(refused.reason, refused.reason.startsWith("No model answered"))
            assertEquals("the one model, asked again after the pause, and no other", listOf(fast, fast), net.calls.map { modelOf(it) })
            assertEquals(main, (c.askOnly(main, prompt, "x", greeting) as Answer.Ok).model)
            // A model that is not one of the tier's is not asked at all: the free-only rule is the chain's.
            val before = net.calls.size
            assertEquals(0, (c.askOnly("someone/paid-model", prompt, "x", greeting) as Answer.Failed).attempts)
            assertEquals(before, net.calls.size)
        }
    }

    // When every configured model has been withdrawn there is nothing to wait for: no pause, and no request.
    @Test
    fun whenEveryModelIsWithdrawnNothingMoreIsSent() {
        migratedStore().use { store ->
            val net = FakeTransport { json(404, "{\"error\":{\"message\":\"No endpoints found.\"}}") }
            val sleeps = mutableListOf<Long>()
            val c = client(store, net, sleeps = sleeps)
            val first = c.ask(prompt, "x", greeting) as Answer.Failed
            assertTrue(first.reason, first.reason.startsWith("No model answered"))
            assertEquals(3, net.calls.size)
            val second = c.ask(prompt, "x", greeting) as Answer.Failed
            assertTrue(second.reason, second.reason.startsWith("OpenRouter no longer serves any configured model"))
            assertEquals(3, net.calls.size)
            assertEquals(emptyList<Long>(), sleeps)
        }
    }

    // A reasoning model that spent its budget thinking cannot fix that by being told: the retry gets room.
    @Test
    fun aCutOffAnswerIsRetriedWithTwiceTheBudget() {
        migratedStore().use { store ->
            var n = 0
            val net = FakeTransport { n++; if (n == 1) completion("{\"greeting\": \"hel", finish = "length") else completion("{\"greeting\": \"hello\"}") }
            val answer = client(store, net).ask(prompt, "x", greeting) as Answer.Ok
            assertEquals(2, answer.attempts)
            assertEquals(listOf(100, 200), net.calls.map { body(it)["max_tokens"]!!.jsonPrimitive.content.toInt() })
            assertTrue(userOf(net.calls[1]).contains("cut off at the token limit"))
        }
    }

    // A reasoning model that thinks through its whole budget returns a 2xx with nothing in it. That is a cut-off
    // answer too: the same model is asked once more with twice the room, and no other model is asked instead.
    @Test
    fun anEmptyAnswerThatSpentItsWholeBudgetIsRetriedWithTwiceTheRoom() {
        fun spentEverything(finish: String) = json(200, buildJsonObject {
            put("choices", buildJsonArray {
                add(buildJsonObject { put("message", buildJsonObject { put("role", "assistant"); put("content", "") }); put("finish_reason", finish) })
            })
            put("usage", buildJsonObject { put("prompt_tokens", 120); put("completion_tokens", 100); put("cost", 0) })
        }.toString())
        // Whether the provider says "length" or not: every one of the 100 tokens was used.
        for (finish in listOf("length", "stop")) migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            var n = 0
            val net = FakeTransport { n++; if (n == 1) spentEverything(finish) else completion("{\"greeting\": \"hello\"}") }
            val answer = client(store, net, cfg).ask(prompt, "x", greeting) as Answer.Ok
            assertEquals(finish, listOf(main, 2), listOf(answer.model, answer.attempts))
            assertEquals(listOf(main, main), net.calls.map { modelOf(it) })
            assertEquals(listOf(100, 200), net.calls.map { body(it)["max_tokens"]!!.jsonPrimitive.content.toInt() })
            assertEquals(
                listOf(listOf("EMPTY", "0", "The answer was cut off at the token limit."), listOf("ANSWERED", "1", null)),
                store.query("SELECT outcome, valid, note FROM model_call ORDER BY id") { listOf(it.getString(1), it.getString(2), it.getString(3)) },
            )
        }
    }

    // Where there is no more room to give, a model that thought through its whole budget is not asked again the
    // same way: the second asking would end as the first did. In production on 2026-12-17 it did, twice, four
    // minutes each time. What can still be given is less to think, so the one retry asks for low effort; a model
    // already at low effort is not asked again. And an answer cut off twice is not "refused twice": nothing that
    // was in it was refused.
    @Test
    fun aCutOffAnswerThatCannotBeGivenMoreRoomIsAskedOnceToThinkLess() {
        migratedStore().use { store ->
            val thoughtful = Prompt("test", 1, Tier.MAIN, "Return {\"greeting\": text}.", ModelClient.MAX_BUDGET, "medium")
            var n = 0
            val net = FakeTransport { n++; if (n == 1) json(200, "{\"choices\":[{\"message\":{\"content\":\"\"},\"finish_reason\":\"length\"}]}") else completion("{\"greeting\": \"hello\"}") }
            val answer = client(store, net).ask(thoughtful, "x", greeting) as Answer.Ok
            assertEquals(listOf(2, 2), listOf(answer.attempts, net.calls.size))
            assertEquals(listOf("medium", "low"), net.calls.map { effortOf(it) })
            assertEquals(listOf(ModelClient.MAX_BUDGET, ModelClient.MAX_BUDGET), net.calls.map { body(it)["max_tokens"]!!.jsonPrimitive.content.toInt() })
        }
        // Where there was room to give, the retry gets the room and thinks as much as before.
        migratedStore().use { store ->
            val small = Prompt("test", 1, Tier.MAIN, "Return {\"greeting\": text}.", 100, "medium")
            var n = 0
            val net = FakeTransport { n++; if (n == 1) json(200, "{\"choices\":[{\"message\":{\"content\":\"\"},\"finish_reason\":\"length\"}]}") else completion("{\"greeting\": \"hello\"}") }
            client(store, net).ask(small, "x", greeting) as Answer.Ok
            assertEquals(listOf("medium", "medium"), net.calls.map { effortOf(it) })
        }
        notAskedAgain()
    }

    private fun effortOf(call: HttpCall) = body(call)["reasoning"]?.jsonObject?.get("effort")?.jsonPrimitive?.content

    private fun notAskedAgain() {
        fun spentEverything(budget: Int) = json(200, buildJsonObject {
            put("choices", buildJsonArray {
                add(buildJsonObject { put("message", buildJsonObject { put("role", "assistant"); put("content", "") }); put("finish_reason", "length") })
            })
            put("usage", buildJsonObject { put("prompt_tokens", 120); put("completion_tokens", budget); put("cost", 0) })
        }.toString())
        migratedStore().use { store ->
            val atTheCap = Prompt("test", 1, Tier.MAIN, "Return {\"greeting\": text}.", ModelClient.MAX_BUDGET, ModelClient.LESS_THOUGHT)
            val net = FakeTransport { spentEverything(ModelClient.MAX_BUDGET) }
            val failed = client(store, net).ask(atTheCap, "x", greeting) as Answer.Failed
            assertTrue(failed.reason, failed.reason.startsWith(ModelClient.CUT_OFF))
            assertEquals(listOf(1, 1), listOf(failed.attempts, net.calls.size))
        }
        migratedStore().use { store ->
            val net = FakeTransport { call -> spentEverything(body(call)["max_tokens"]!!.jsonPrimitive.content.toInt()) }
            val failed = client(store, net).ask(prompt, "x", greeting) as Answer.Failed
            assertTrue(failed.reason, failed.reason.startsWith(ModelClient.CUT_OFF))
            assertEquals(listOf(2, 2), listOf(failed.attempts, net.calls.size))
            assertEquals(listOf(100, 200), net.calls.map { body(it)["max_tokens"]!!.jsonPrimitive.content.toInt() })
        }
        // An answer that was cut off but holds something to read is read, and what it is refused for goes back to
        // the model as ever: only an answer with nothing in it ends the asking.
        migratedStore().use { store ->
            val atTheCap = Prompt("test", 1, Tier.MAIN, "Return {\"greeting\": text}.", ModelClient.MAX_BUDGET)
            var n = 0
            val net = FakeTransport { n++; if (n == 1) completion("{\"greeting\": \"\"}", finish = "length") else completion("{\"greeting\": \"hello\"}") }
            val answer = client(store, net).ask(atTheCap, "x", greeting) as Answer.Ok
            assertEquals(listOf(2, 2), listOf(answer.attempts, net.calls.size))
            assertTrue(userOf(net.calls[1]).contains("greeting is missing"))
            assertEquals("and it is asked to think as before", listOf(null, null), net.calls.map { effortOf(it) })
        }
    }

    // How much a model thinks is the model's, so the room follows the model's configuration and not the prompt.
    @Test
    fun theBudgetFactorGivesEveryRequestMoreRoom() {
        fun sent(factor: JsonPrimitive?, p: Prompt = prompt): Int = migratedStore().use { store ->
            val cfg = stagingWithTestModels(models = if (factor == null) emptyMap() else mapOf("token_budget_factor" to factor))
            val net = FakeTransport { completion("{\"greeting\": \"hi\"}") }
            client(store, net, cfg).ask(p, "x", greeting)
            body(net.calls.single())["max_tokens"]!!.jsonPrimitive.content.toInt()
        }
        assertEquals(100, sent(null))
        assertEquals(200, sent(JsonPrimitive(2)))
        assertEquals(150, sent(JsonPrimitive(1.5)))
        assertEquals("never past the cap", ModelClient.MAX_BUDGET, sent(JsonPrimitive(4), Prompt("big", 1, Tier.MAIN, "Return {\"greeting\": text}.", 9000)))
        for (bad in listOf(JsonPrimitive(0.5), JsonPrimitive(5), JsonPrimitive("double"))) {
            assertThrows(bad.toString(), ConfigError::class.java) { stagingWithTestModels(models = mapOf("token_budget_factor" to bad)) }
        }
        // The owner's file gives the models it names three times the room, in both environments. It was twice
        // until 2026-12-26; staging tried three times first (DEV-42).
        assertEquals(listOf(3.0, 3.0), listOf("staging", "production").map { ModelClient.budgetFactor(ConfigLoader.load(it)) })
    }

    // A retry carries the reasons its first answer was refused for, and a model that thinks, thinks about those
    // too. On the model that writes, 21 of 32 retries after a refused draft were cut off in the room the first
    // request had finished in (2026-12-26). So the one retry gets twice the room whatever the first answer was
    // refused for.
    @Test
    fun aRetryAfterARefusalGetsTwiceTheRoom() {
        migratedStore().use { store ->
            var n = 0
            val net = FakeTransport { n++; if (n == 1) completion("{\"greeting\": \"\"}") else completion("{\"greeting\": \"hello\"}") }
            val answer = client(store, net).ask(prompt, "x", greeting) as Answer.Ok
            assertEquals(2, answer.attempts)
            assertTrue(userOf(net.calls[1]).contains("greeting is missing"))
            assertEquals(listOf(100, 200), net.calls.map { body(it)["max_tokens"]!!.jsonPrimitive.content.toInt() })
        }
    }

    // The 16,000 was this engine's own limit: OpenRouter lets the model that writes answer in 131,072 tokens. Where
    // a profile raises the ceiling, an answer cut off under it gets the room and is asked to think as before.
    // Asking for less thought did not make that model think less: such a retry was cut off again 30 times in 60
    // (2026-12-26). Less thought is still what is asked where there is no more room to give.
    @Test
    fun whereTheProfileRaisesTheCeilingACutOffAnswerGetsTheRoom() {
        fun cfg(ceiling: Int?, factor: Int) = stagingWithTestModels(
            models = buildMap { put("token_budget_factor", JsonPrimitive(factor)); if (ceiling != null) put("token_budget_ceiling", JsonPrimitive(ceiling)) },
        )
        val writer = Prompt("test", 1, Tier.MAIN, "Return {\"greeting\": text}.", 8_000, "medium")
        fun asked(config: EffectiveConfig): List<Pair<Int, String?>> = migratedStore().use { store ->
            var n = 0
            val net = FakeTransport { n++; if (n == 1) json(200, "{\"choices\":[{\"message\":{\"content\":\"\"},\"finish_reason\":\"length\"}]}") else completion("{\"greeting\": \"hello\"}") }
            client(store, net, config).ask(writer, "x", greeting) as Answer.Ok
            net.calls.map { body(it)["max_tokens"]!!.jsonPrimitive.content.toInt() to effortOf(it) }
        }
        assertEquals("as both profiles were: no more room, so less thought", listOf(16_000 to "medium", 16_000 to "low"), asked(cfg(null, factor = 2)))
        assertEquals(listOf(16_000 to "medium", 32_000 to "medium"), asked(cfg(32_000, factor = 2)))
        assertEquals("as both profiles are", listOf(24_000 to "medium", 32_000 to "medium"), asked(cfg(32_000, factor = 3)))
        assertEquals("at the ceiling from the start, so less thought", listOf(32_000 to "medium", 32_000 to "low"), asked(cfg(32_000, factor = 4)))
        for (bad in listOf(JsonPrimitive(15_999), JsonPrimitive(40_001), JsonPrimitive("32000"), JsonPrimitive(20_000.5))) {
            assertThrows(bad.toString(), ConfigError::class.java) { stagingWithTestModels(models = mapOf("token_budget_ceiling" to bad)) }
        }
        // Staging tried the room first. In its first run with it none of 13 drafts was cut off, three of them took
        // more than 16,000 tokens, and the others took as many as before; the owner's file then gave both profiles
        // the room. A profile that names no ceiling keeps the engine's own.
        assertEquals(listOf(32_000, 32_000), listOf("staging", "production").map { ModelClient.budgetCeiling(ConfigLoader.load(it)) })
        val owner = Json.parseToJsonElement(ConfigLoader.resource("owner.json")!!).jsonObject
        val unset = JsonObject(owner + ("models" to JsonObject(owner["models"]!!.jsonObject - "token_budget_ceiling")))
        assertEquals(ModelClient.MAX_BUDGET, ModelClient.budgetCeiling(ConfigLoader.load("production", layers("owner.json" to unset.toString()))))
    }

    @Test
    fun aRetrysBudgetNeverPassesTheCap() {
        migratedStore().use { store ->
            val big = Prompt("big", 1, Tier.MAIN, "Return {\"greeting\": text}.", 12_000)
            var n = 0
            val net = FakeTransport { n++; if (n == 1) completion("{", finish = "length") else completion("{\"greeting\": \"hi\"}") }
            client(store, net).ask(big, "x", greeting) as Answer.Ok
            assertEquals(listOf(12_000, ModelClient.MAX_BUDGET), net.calls.map { body(it)["max_tokens"]!!.jsonPrimitive.content.toInt() })
        }
    }

    @Test
    fun theReasoningEffortIsSentOnlyWhenThePromptSetsIt() {
        migratedStore().use { store ->
            val net = FakeTransport { completion("{\"greeting\": \"hi\"}") }
            val c = client(store, net)
            c.ask(Prompt("low", 1, Tier.MAIN, "t", 100, reasoning = "low"), "x", greeting)
            c.ask(prompt, "x", greeting)
            assertEquals("low", body(net.calls[0])["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
            assertNull(body(net.calls[1])["reasoning"])
        }
    }

    // F-01: a 2xx is not an answer; only content is.
    @Test
    fun anEmptyCompletionIsNotAnAnswer() {
        migratedStore().use { store ->
            val cfg = config()
            val main = cfg.models().getValue("main")
            val net = FakeTransport { call -> if (modelOf(call) == main) completion("") else completion("{\"greeting\": \"hi\"}") }
            val answer = client(store, net, cfg).ask(prompt, "x", greeting) as Answer.Ok
            assertEquals(listOf(cfg.models().getValue("fast"), 1), listOf(answer.model, answer.attempts))
            assertEquals(listOf("EMPTY", "ANSWERED"), outcomes(store))
        }
    }

    // §14.13: one retry, with the validation errors appended.
    @Test
    fun aRefusedAnswerIsAskedForOnceMoreWithTheReasons() {
        migratedStore().use { store ->
            var n = 0
            val net = FakeTransport { n++; completion(if (n == 1) "{\"greet\": \"x\"}" else "{\"greeting\": \"hello\"}") }
            val answer = client(store, net).ask(prompt, "x", greeting) as Answer.Ok
            assertEquals(listOf("hello", 2), listOf(answer.value, answer.attempts))
            assertFalse(userOf(net.calls[0]).contains("REFUSED"))
            assertTrue(userOf(net.calls[1]).contains("YOUR PREVIOUS ANSWER WAS REFUSED") && userOf(net.calls[1]).contains("- greeting is missing"))
            assertEquals(listOf(0, 1), store.query("SELECT valid FROM model_call ORDER BY id") { it.getInt(1) })
            assertEquals("greeting is missing", store.string("SELECT note FROM model_call WHERE valid = 0"))
        }
    }

    @Test
    fun aSecondRefusalIsAFailureNotAThirdRequest() {
        migratedStore().use { store ->
            val net = FakeTransport { completion("{\"greet\": \"x\"}") }
            val answer = client(store, net).ask(prompt, "x", greeting) as Answer.Failed
            assertEquals(2, answer.attempts)
            assertEquals(2, net.calls.size)
            assertTrue(answer.reason, answer.reason.contains("greeting is missing"))
        }
    }

    @Test
    fun whenNoModelAnswersItPausesOnceThenGivesUp() {
        migratedStore().use { store ->
            val net = FakeTransport { json(429, "busy") }
            val sleeps = mutableListOf<Long>()
            val answer = client(store, net, sleeps = sleeps).ask(prompt, "x", greeting) as Answer.Failed
            assertTrue(answer.reason, answer.reason.startsWith("No model answered"))
            // Three distinct free models (escalation repeats strongest), walked twice.
            assertEquals(3 * ModelClient.ROUNDS, net.calls.size)
            assertEquals(listOf(ModelClient.PAUSE_MS), sleeps)
        }
    }

    @Test
    fun aRefusedKeyStopsAtOnce() {
        migratedStore().use { store ->
            val net = FakeTransport { json(401, "{\"error\":{\"message\":\"No auth credentials found\"}}") }
            val answer = client(store, net).ask(prompt, "x", greeting) as Answer.Failed
            assertEquals(1, net.calls.size)
            assertTrue(answer.reason, answer.reason.contains("refused the key"))
        }
    }

    // Counted per UTC day: yesterday's requests do not count against today's ceiling.
    @Test
    fun theDaysCeilingIsKept() {
        migratedStore().use { store ->
            val insert = "INSERT INTO model_call (at, job, prompt, model, outcome) VALUES (?, 'earlier', 'prompt.test.v1', 'm:free', 'ANSWERED')"
            repeat(3) { store.execute(insert, "2026-12-12T23:59:59Z") }
            store.execute(insert, "2026-12-13T00:00:00Z")
            val net = FakeTransport { completion("{\"greeting\": \"hello\"}") }
            val client = client(store, net, config(ceiling = 2))
            assertTrue(client.ask(prompt, "x", greeting) is Answer.Ok)
            val refused = client.ask(prompt, "x", greeting) as Answer.Failed
            assertTrue(refused.reason, refused.reason.contains("ceiling of 2"))
            assertEquals(1, net.calls.size)
            assertEquals(2L, ModelClient.usedToday(store, clock.instant()))
        }
    }

    // The state file is a public release asset, so nothing stored may carry the key.
    @Test
    fun theKeyNeverReachesTheRecord() {
        migratedStore().use { store ->
            val net = FakeTransport { json(500, "upstream said: Bearer $key was rejected") }
            val answer = client(store, net).ask(prompt, "x", greeting) as Answer.Failed
            val notes = store.query("SELECT note FROM model_call") { it.getString(1) }
            assertEquals(6, notes.size)
            assertTrue(notes.all { it.contains("upstream said") && !it.contains(key) })
            assertFalse(answer.reason.contains(key))
        }
    }

    @Test
    fun withoutAKeyNothingIsSent() {
        migratedStore().use { store ->
            for (missing in listOf(null, "  ")) {
                val answer = client(store, NoNetwork, key = missing).ask(prompt, "x", greeting) as Answer.Failed
                assertEquals("OPENROUTER_API_KEY is not set.", answer.reason)
            }
            assertEquals(0L, store.long("SELECT COUNT(*) FROM model_call"))
        }
    }

    // Free models often wrap the object in a code fence or a sentence.
    @Test
    fun aFencedOrWrappedObjectIsStillRead() {
        migratedStore().use { store ->
            val net = FakeTransport { completion("Here is the record:\n```json\n{\"greeting\": \"hello\"}\n```") }
            assertEquals("hello", (client(store, net).ask(prompt, "x", greeting) as Answer.Ok).value)
        }
        assertNull(ModelClient.jsonObjectIn("no object here"))
        assertNull(ModelClient.jsonObjectIn("[1, 2]"))
        assertNull(ModelClient.jsonObjectIn("{\"a\": }"))
    }

    // Every tier's chain is its own model first, then the others once each.
    @Test
    fun eachTierAsksItsOwnModelFirst() {
        migratedStore().use { store ->
            val cfg = config()
            val m = cfg.models()
            val c = client(store, NoNetwork, cfg)
            assertEquals(listOf(m["fast"], m["main"], m["strongest"]), c.chain(Tier.FAST))
            assertEquals(listOf(m["main"], m["fast"], m["strongest"]), c.chain(Tier.MAIN))
            assertEquals(listOf(m["strongest"], m["fast"], m["main"]), c.chain(Tier.STRONGEST))
        }
    }

    // The two environments share one key, and OpenRouter allows the account 1,000 free requests a day. Each
    // profile's ceiling is its share, so the shares together must fit: one that grew alone would let the other
    // be refused by the provider in the middle of a run.
    @Test
    fun theTwoCeilingsTogetherFitTheAccountsAllowance() {
        fun ceiling(environment: String) = ConfigLoader.load(environment).at("models", "daily_request_ceiling")!!.jsonPrimitive.int
        assertEquals(listOf(600, 400), listOf(ceiling("production"), ceiling("staging")))
        assertTrue(ceiling("production") + ceiling("staging") <= 1000)
    }
}

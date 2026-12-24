package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.MANIFEST_NAME
import dev.mascwa.worldstate.payload.STORIES_NAME
import dev.mascwa.worldstate.payload.TICKER_NAME
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.time.Duration

/**
 * §21.5: the whole pipeline on recorded fixtures (TST-06), every job run twice (TST-07, ARC-05), and the cost of a
 * story (TST-09).
 *
 * Everything between the network and the published files is the engine's own: the `run` command as the workflow
 * calls it, under production's profile. The fixtures are the network: one of GDELT's 15-minute files with one
 * event from three outlets, the outlets' pages, GitHub's releases, and a model that answers the gate and the
 * writer with recorded answers. Nothing is put into the state by hand.
 *
 * It has no embedding model, as no test has, so the three articles cluster because their headlines are copies of
 * one another (§9.3 step 2) and count as one independent source (step 5): Reuters, which is Tier 1.
 */
class EndToEndTest : StoryFixtures() {
    private val github = FakeGitHub()
    private val env = mapOf(
        "GITHUB_TOKEN" to "gh-" + "test-token-0003", "GITHUB_REPOSITORY" to github.repository,
        "GITHUB_SHA" to "0123456789abcdef0123", "GITHUB_RUN_NUMBER" to "9", "OPENROUTER_API_KEY" to key,
    )
    private val headline = "Estonia's parliament passes pay transparency law"
    private val articles = listOf(
        "https://www.reuters.com/world/europe/estonia-pay-law/" to "$headline - Reuters",
        "https://www.bbc.co.uk/news/estonia-pay-law" to headline,
        "https://news.err.ee/estonia-pay-law" to headline,
    )
    private fun file(slot: String) = gkgZip(*articles.map { (url, title) -> gkgLine(url, title, slot = slot) }.toTypedArray())

    /** A quarter-hour in which GDELT saw nothing the keyword groups keep. */
    private fun quiet(slot: String) = gkgZip(gkgLine("https://www.example.org/fete", "A village fete is held on the green", slot = slot))

    private var gdelt: Transport = NoNetwork

    /** OpenRouter: the key and the catalogue for the probes, a verdict for every cluster the gate asks about, and the recorded draft for the writer. */
    private val model = FakeTransport { call ->
        when (call.url) {
            OpenRouterProbe.KEY_URL -> json(200, """{"data":{"label":"x","usage":0,"is_free_tier":false}}""")
            OpenRouterProbe.MODELS_URL ->
                json(200, """{"data":[${ConfigLoader.load("production").models().values.filter { it.endsWith(":free") }.distinct().joinToString(",") { "{\"id\":\"$it\"}" }}]}""")
            ModelClient.CHAT_URL -> {
                val user = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["messages"]!!.jsonArray[1]
                    .jsonObject["content"]!!.jsonPrimitive.content
                if ("\"CLUSTERS\"" in user) {
                    val clusters = Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["CLUSTERS"]!!.jsonArray
                    completion(buildJsonObject {
                        put("verdicts", buildJsonArray {
                            clusters.forEach { c ->
                                add(buildJsonObject {
                                    put("cluster_id", c.jsonObject["id"]!!.jsonPrimitive.content); put("is_world_changing", true)
                                    put("confidence", "HIGH"); put("consequence_kind", "CHANGE_NOW"); put("not_yet", false)
                                    put("reason", "A national law has passed."); put("suggested_system", "LABOR_ECONOMY")
                                    put("looks_tectonic", false); put("is_opinion", false)
                                })
                            }
                        })
                    }.toString())
                } else completion(draft())
            }
            else -> error("unexpected ${call.url}")
        }
    }
    private val pages = FakeTransport { call -> if (call.url.endsWith("/robots.txt")) HttpAnswer(404) else page(text) }
    private val net = Transport { call ->
        when {
            call.url.startsWith(GdeltFeed.BASE) -> gdelt.send(call)
            call.url.startsWith("https://openrouter.ai/") -> model.send(call)
            listOf("https://www.reuters.com/", "https://www.bbc.co.uk/", "https://news.err.ee/").any { call.url.startsWith(it) } -> pages.send(call)
            else -> github.net.send(call)
        }
    }

    private fun run(): List<String> {
        val out = ByteArrayOutputStream()
        val errors = ByteArrayOutputStream()
        val code = Cli(env, net, clock, PrintStream(out), PrintStream(errors), sleep = {})
            .run(arrayOf("run", "--env", "production", "--work", Files.createTempDirectory("ws-e2e").resolve("build/run").toString()))
        assertEquals(errors.toString(), 0, code)
        return out.toString().lines()
    }

    private fun payload(name: String): JsonObject = Json.parseToJsonElement(github.asset("world-state", name).bytes.toString(Charsets.UTF_8)).jsonObject

    private fun <T> saved(block: (Store) -> T): T {
        val db = Files.createTempDirectory("ws-e2e-state").resolve("worldstate.db")
        Files.write(db, StateCarrier.gunzip(github.asset("world-state-data", StateCarrier.STATE).bytes))
        return Store.open(db).use(block)
    }

    private fun rows(store: Store) = listOf("source_article", "event_cluster", "cluster_member", "gate_verdict", "story", "story_source", "storyline", "model_call")
        .associateWith { store.long("SELECT COUNT(*) FROM $it") }

    private fun chats() = model.calls.count { it.url == ModelClient.CHAT_URL }

    @Test
    fun fromGdeltsFileToThePublishedStoryAndTheSameInputAgainAddsNothing() {
        // Run 1: the articles arrive and become one cluster. It is too new for the gate, so no model is asked.
        gdelt = gdelt("20261213114500", mapOf("20261213114500" to file("20261213114500")))
        run()
        assertEquals(0, chats())
        assertEquals(0, payload(STORIES_NAME)["stories"]!!.jsonArray.size)
        saved { store ->
            assertEquals(mapOf("source_article" to 3L, "event_cluster" to 1L, "cluster_member" to 3L, "gate_verdict" to 0L, "story" to 0L, "story_source" to 0L, "storyline" to 0L, "model_call" to 0L), rows(store))
            // §9.3 step 5: three outlets carrying one text are one independent source.
            assertEquals(1L, store.long("SELECT COUNT(*) FROM cluster_member WHERE is_independent = 1"))
        }

        // Run 2, two hours on: the cluster has settled. The gate passes it, its pages are read and the story is written and published.
        clock.advance(Duration.ofHours(2))
        gdelt = gdelt("20261213134500", mapOf("20261213134500" to quiet("20261213134500")))
        val second = run()
        assertTrue(second.toString(), second.any { it.startsWith("World State production: OK") })
        val stories = payload(STORIES_NAME)["stories"]!!.jsonArray.map { it.jsonObject }
        val story = stories.single()
        assertEquals("Estonia passes pay transparency law for large employers", story["headline"]!!.jsonPrimitive.content)
        assertEquals("ESCALATION", story["role"]!!.jsonPrimitive.content)
        assertEquals("LABOR_ECONOMY", story["system"]!!.jsonPrimitive.content)
        // A Tier 1 outlet reported it, so it publishes outright (§9.4).
        assertEquals(false, story["unconfirmed"]!!.jsonPrimitive.boolean)
        // G-03: every source is there with the link a reader opens.
        assertEquals(articles.map { it.first.removeSuffix("/") }.toSet(), story["sources"]!!.jsonArray.map { it.jsonObject["url"]!!.jsonPrimitive.content.removeSuffix("/") }.toSet())
        val card = payload(TICKER_NAME)["items"]!!.jsonArray.single().jsonObject
        assertEquals(story["id"], card["id"])
        assertEquals(1, payload(MANIFEST_NAME)["pipeline"]!!.jsonObject["stories_live"]!!.jsonPrimitive.content.toInt())
        val afterSecond = saved { store ->
            assertEquals(listOf("gate" to "ANSWERED", "story" to "ANSWERED"), store.query("SELECT job, outcome FROM model_call ORDER BY id") { it.getString(1) to it.getString(2) })
            // DAT-03: the story keeps the prompt and the model that wrote it.
            assertEquals(listOf(StoryJob.prompt(ConfigLoader.load("production")).name), store.query("SELECT prompt FROM story") { it.getString(1) })

            // TST-09, under O-11: a story costs US$0, and a run that records any cost fails here.
            assertEquals(0.0, store.query("SELECT COALESCE(SUM(cost_usd), 0) FROM model_call") { it.getDouble(1) }.single(), 0.0)
            assertEquals(0.0, store.query("SELECT COALESCE(SUM(cost_usd), 0) FROM job_run") { it.getDouble(1) }.single(), 0.0)
            // What a free model is paid in is requests, and the day has a ceiling of them. §21.5's rule on them:
            // the build fails when a story takes over 25% more than the recorded baseline.
            val perStory = store.long("SELECT COUNT(*) FROM model_call").toDouble() / store.long("SELECT COUNT(*) FROM story")
            assertTrue("requests for a story: $perStory, baseline $REQUESTS_PER_STORY", perStory <= REQUESTS_PER_STORY * 1.25)
            rows(store)
        }
        assertEquals(mapOf("source_article" to 3L, "event_cluster" to 1L, "cluster_member" to 3L, "gate_verdict" to 1L, "story" to 1L, "story_source" to 3L, "storyline" to 1L, "model_call" to 2L), afterSecond)
        assertEquals(2, chats())

        // Run 3, an hour on: GDELT lists the same three articles again in a new file. Every job runs a second time
        // over what it has already done, and nothing is doubled: no row, no request, and the same one story.
        clock.advance(Duration.ofHours(1))
        gdelt = gdelt("20261213144500", mapOf("20261213144500" to file("20261213144500")))
        val third = run()
        assertTrue(third.toString(), third.any { it.startsWith("World State production: OK") })
        assertEquals(afterSecond, saved { rows(it) })
        assertEquals(2, chats())
        assertEquals(listOf(story["id"]), payload(STORIES_NAME)["stories"]!!.jsonArray.map { it.jsonObject["id"] })
    }

    private companion object {
        /** Model requests for one story on these fixtures, recorded on 2026-12-24: one for the gate's batch and one draft. */
        const val REQUESTS_PER_STORY = 2.0
    }
}

package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import kotlin.math.sqrt

/** U-23, DEV-28: two stories of one event become one, on the judge's word and on nothing else. */
class StoryFoldTest {

    private val now = Instant.parse("2026-12-19T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "0a1b2c3d4e5f6071".repeat(4)).joinToString("-")

    private fun profile(vararg pipeline: Pair<String, JsonElement>) =
        stagingWithTestModels(pipeline = mapOf<String, JsonElement>("story_fold" to JsonPrimitive(true)) + pipeline)

    private val config = profile()

    private fun ago(hours: Long) = now.minus(Duration.ofHours(hours)).toString()

    /**
     * A unit vector at [cosine] to `at(1.0)`. Headlines are given these, so a test says how alike two stand. Two
     * that lean to different [side]s stand to each other at the product of their cosines.
     */
    private fun at(cosine: Double, side: Int = 1): FloatArray {
        val v = FloatArray(4)
        v[0] = cosine.toFloat()
        v[side] = sqrt(1 - cosine * cosine).toFloat()
        return v
    }

    /** staging.json without one pipeline key, laid under the tests' models. */
    private fun without(key: String): EffectiveConfig {
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val pipeline = JsonObject(staging["pipeline"]!!.jsonObject - key)
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(staging + ("pipeline" to pipeline)).toString()))
    }

    /** The embedding model of these tests: each headline's vector is the one its story was made with. */
    private val heads = HashMap<String, FloatArray>()
    private val embed: (List<String>) -> List<FloatArray> = { texts -> texts.map { heads.getValue(it) } }

    private val grid = "Nigeria nationwide blackout after national grid collapses"
    private val gridAgain = "Nigeria national grid collapses, generation drops to zero"

    /**
     * A live story headed [headline] on a cluster of its own, resting on one article from each of [outlets].
     * [act] is whether it rests on the act (a story the deployed gate's pass produced does).
     */
    private fun Store.story(
        id: String, headline: String, v: FloatArray, outlets: List<String>, published: Long = 5, act: Boolean = true, follows: String? = null,
        tier: String = "TIER_2", unconfirmed: Boolean = false,
    ) {
        heads[headline] = v
        insertCluster("c-$id", ago(published + 1), ago(published), story = id)
        execute(
            """
            INSERT INTO story (id, cluster_id, status, headline, deck, summary, broadcast_script, crawl, world_line, primary_role,
                               primary_system, breadth, depth, durability, magnitude, velocity, unconfirmed, first_reported_at, published_at,
                               updated_at, follows_from_id, model, prompt)
            VALUES (?, ?, 'LIVE', ?, 'd', ?, 's', 'ESCALATION: x', 'w', 'ESCALATION', 'INFRASTRUCTURE_CITIES', 2, 1, 2, 'WAVE', 'MONTHS', ?, ?, ?, ?, ?,
                    'm:free', 'prompt.story.v3')
            """,
            id, "c-$id", headline, "What $id says of it.", unconfirmed, ago(published), ago(published), ago(published), follows,
        )
        outlets.forEachIndexed { i, outlet ->
            val article = "$id-a$i"
            insertArticle(article, "$headline, as $outlet has it", outlet, ago(published + 1))
            execute("UPDATE source_article SET tier = ?, embedding = ? WHERE id = ?", tier, Embedder.encode(v), article)
            insertMember("c-$id", article, if (i == 0) "SEED" else "SIMILAR", ago(published + 1))
            execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, 1)", id, article)
        }
        if (act) execute("INSERT INTO story_act (story_id, cluster_id, at) VALUES (?, ?, ?)", id, "c-$id", ago(published))
    }

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    /** The attach judge. [names] reads a request and gives what it answers for `same_event_story_id`, as JSON. */
    private fun judge(names: (String) -> String) = FakeTransport { call ->
        if (call.url != ModelClient.CHAT_URL) throw AssertionError("only the judge was expected: ${call.url}")
        completion("{\"same_event_story_id\": ${names(String(call.body!!))}, \"reason\": \"Both report the one collapse.\"}")
    }

    private val same = { id: String -> { _: String -> "\"$id\"" } }
    private val different = { _: String -> "null" }

    /** What the judge was sent, read back out of a request: the whole message, and its INPUT. */
    private fun message(call: HttpCall) =
        Json.parseToJsonElement(String(call.body!!)).jsonObject["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonPrimitive.content

    private fun input(call: HttpCall) = Json.parseToJsonElement(message(call).substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject

    private fun run(store: Store, net: Transport, config: EffectiveConfig = this.config, embed: ((List<String>) -> List<FloatArray>)? = this.embed) =
        JobRunner(store, config, clock, null).run(StoryFoldJob.NAME, StoryFoldJob.TIMEOUT, StoryFoldJob(net, key, {}, embed))

    private fun sources(store: Store, story: String) =
        store.query("SELECT source_article_id, is_independent FROM story_source WHERE story_id = ? ORDER BY 1", story) { it.getString(1) to it.getInt(2) }

    private fun standing(store: Store) = store.query("SELECT id FROM story WHERE ${StoryFold.standing()} ORDER BY id") { it.getString(1) }

    /** Every row a fold may touch, as text. */
    private fun whole(store: Store) = listOf("story", "story_source", "event_cluster").map { table ->
        // A fold and its undoing each count as a change to the survivor, so its version and time are left out.
        val columns = if (table == "story") "id, cluster_id, status, headline, summary, follows_from_id, unconfirmed, first_reported_at, published_at" else "*"
        table + "=" + store.query("SELECT $columns FROM $table ORDER BY 1, 2") { r -> (1..r.metaData.columnCount).joinToString("|") { r.getString(it) ?: "∅" } }.joinToString(";")
    }

    @Test
    fun twoStoriesTheJudgeCallsOneEventBecomeOne() {
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example", "c.example"), published = 20)
            store.story("st-small", gridAgain, at(0.9), listOf("c.example", "d.example"), published = 4)
            val before = store.query("SELECT * FROM story WHERE id = 'st-small'") { r -> (1..r.metaData.columnCount).map { r.getString(it) } }.single()
            val net = judge(same("st-big"))
            val record = run(store, net)

            assertEquals(JobStatus.OK, record.status)
            assertEquals(mapOf("pairs" to 1L, "asked" to 1L, "folded" to 1L, "requests" to 1L), record.counts)
            // The judge was asked the attach judge's own question: the story to be folded as its headline and its
            // sources' headlines, the one that would stand as a story.
            val asked = input(net.calls.single())
            assertEquals(
                listOf(gridAgain, "$gridAgain, as c.example has it", "$gridAgain, as d.example has it"),
                asked["CLUSTER"]!!.jsonObject["titles"]!!.jsonArray.map { it.jsonPrimitive.content },
            )
            val offered = asked["STORIES"]!!.jsonArray.single().jsonObject
            assertEquals(listOf("st-big", grid, "What st-big says of it."), listOf("id", "headline", "summary").map { offered[it]!!.jsonPrimitive.content })
            assertTrue(message(net.calls.single()).startsWith(StoryAttach.PROMPT.task + "\n\nINPUT\n"))

            // One story stands, with the sources of both. Another article from an outlet it has is no new source.
            assertEquals(listOf("st-big"), standing(store))
            assertEquals(
                listOf("st-big-a0" to 1, "st-big-a1" to 1, "st-big-a2" to 1, "st-small-a0" to 0, "st-small-a1" to 1),
                sources(store, "st-big"),
            )
            assertEquals("st-big", store.string("SELECT story_id FROM event_cluster WHERE id = 'c-st-small'"))
            assertEquals(listOf(2L, 0L), listOf(store.long("SELECT version FROM story WHERE id = 'st-big'"), store.long("SELECT unconfirmed FROM story WHERE id = 'st-big'")))
            assertEquals(Utc.format(now), store.string("SELECT updated_at FROM story WHERE id = 'st-big'"))
            assertEquals(grid, store.string("SELECT headline FROM story WHERE id = 'st-big'"))

            // The folded story is kept whole: its row and its own sources are as they were.
            assertEquals(before, store.query("SELECT * FROM story WHERE id = 'st-small'") { r -> (1..r.metaData.columnCount).map { r.getString(it) } }.single())
            assertEquals(listOf("st-small-a0" to 1, "st-small-a1" to 1), sources(store, "st-small"))

            // And the fold is on record, with what it changed.
            val fold = store.query("SELECT folded_id, into_id, at, headlines, prompt, model, reason, moved FROM story_fold") { r -> (1..8).map { r.getString(it) } }.single()
            assertEquals(listOf("st-small", "st-big", Utc.format(now)), fold.take(3))
            assertEquals(0.9, fold[3].toDouble(), 1e-3)
            assertEquals(listOf("prompt.attach.v1", TEST_MODELS.getValue("fast"), "Both report the one collapse."), fold.subList(4, 7))
            assertEquals("""{"clusters":["c-st-small"],"sources":["st-small-a0","st-small-a1"],"followers":[]}""", fold[7])
            assertEquals(0.9, store.query("SELECT sources FROM story_fold") { it.getDouble(1) }.single(), 1e-3)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_apart"))

            // Nothing is left to ask.
            assertEquals(mapOf("pairs" to 0L), run(store, NoNetwork).counts)
        }
    }

    // DEV-38: the BBC's two addresses are one outlet. A story folded into another brings no second BBC source with it,
    // whichever of the two addresses the story that stands has.
    @Test
    fun theBbcsTwoAddressesAreOneOutletWhenAStoryIsFolded() {
        for ((has, brings) in listOf("bbc.co.uk" to "bbc.com", "bbc.com" to "bbc.co.uk")) {
            migratedStore().use { store ->
                store.story("st-big", grid, at(1.0), listOf("a.example", "b.example", has), published = 20)
                store.story("st-small", gridAgain, at(0.9), listOf(brings, "d.example"), published = 4)
                assertEquals(1L, run(store, judge(same("st-big"))).counts["folded"])
                assertEquals(
                    "$has, then $brings",
                    listOf("st-big-a0" to 1, "st-big-a1" to 1, "st-big-a2" to 1, "st-small-a0" to 0, "st-small-a1" to 1),
                    sources(store, "st-big"),
                )
            }
        }
    }

    @Test
    fun theStoryWithMoreSourcesStandsAndThenTheOnePublishedFirst() {
        fun story(id: String, sources: Int, published: String) = StoryFold.Story(id, "h", "s", published, null, sources, true)
        val fuller = story("st-z", 5, "2026-12-19T09:00:00Z")
        val earlier = story("st-y", 2, "2026-12-18T09:00:00Z")
        assertEquals("st-z", StoryFold.stands(fuller, earlier).id)
        assertEquals("st-z", StoryFold.stands(earlier, fuller).id)
        val later = story("st-a", 2, "2026-12-19T09:00:00Z")
        assertEquals("st-y", StoryFold.stands(later, earlier).id)
        assertEquals("st-a", StoryFold.stands(later, story("st-b", 2, "2026-12-19T09:00:00Z")).id)

        // And so a fragment written first is folded into the fuller story written after it.
        migratedStore().use { store ->
            store.story("st-first", gridAgain, at(0.9), listOf("c.example"), published = 30)
            store.story("st-full", grid, at(1.0), listOf("a.example", "b.example"), published = 4)
            run(store, judge(same("st-full")))
            assertEquals(listOf("st-first" to "st-full"), store.query("SELECT folded_id, into_id FROM story_fold") { it.getString(1) to it.getString(2) })
        }
    }

    @Test
    fun nothingIsFoldedWithoutTheJudgesWord() {
        // "None of these": the two stay two, and the answer stands. It is not asked again.
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example"))
            store.story("st-small", gridAgain, at(0.9), listOf("c.example"))
            val record = run(store, judge(different))
            assertEquals(mapOf("pairs" to 1L, "asked" to 1L, "apart" to 1L, "requests" to 1L), record.counts)
            assertEquals(listOf("st-big", "st-small"), standing(store))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_fold"))
            assertEquals(
                listOf("st-big", "st-small", "prompt.attach.v1", TEST_MODELS.getValue("fast")),
                store.query("SELECT a_id, b_id, prompt, model FROM story_apart") { r -> (1..4).map { r.getString(it) } }.single(),
            )
            assertEquals(listOf("st-big-a0" to 1, "st-big-a1" to 1), sources(store, "st-big"))
            assertEquals(mapOf("pairs" to 0L), run(store, NoNetwork).counts)
        }
        // An answer that cannot be used (it names a story that was not offered, twice) settles nothing: no fold,
        // no "different" on record, and the next run asks again.
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example"))
            store.story("st-small", gridAgain, at(0.9), listOf("c.example"))
            val record = run(store, judge { "\"st-other\"" })
            assertEquals(mapOf("pairs" to 1L, "asked" to 1L, "unanswered" to 1L, "requests" to 2L), record.counts)
            assertEquals(listOf("st-big", "st-small"), standing(store))
            assertEquals(listOf(0L, 0L), listOf(store.long("SELECT COUNT(*) FROM story_fold"), store.long("SELECT COUNT(*) FROM story_apart")))
            assertEquals(1L, run(store, judge(same("st-big"))).counts["folded"])
        }
    }

    @Test
    fun aQuestionThatGetsNoUsableAnswerWaitsWithoutHoldingUpTheOthers() {
        val appeal = "Japan city appeals ruling on overseas same-sex marriage"
        val appealAgain = "Japanese city appeals ruling recognising overseas same-sex marriage"
        // Two pairs that have nothing to do with each other. The closer one's question gets no usable answer.
        migratedStore().use { store ->
            store.story("st-1", grid, floatArrayOf(1f, 0f, 0f, 0f), listOf("a.example", "b.example"))
            store.story("st-2", gridAgain, floatArrayOf(0.95f, 0.3122f, 0f, 0f), listOf("c.example"))
            store.story("st-3", appeal, floatArrayOf(0f, 0f, 1f, 0f), listOf("d.example", "e.example"))
            store.story("st-4", appealAgain, floatArrayOf(0f, 0f, 0.9f, 0.4359f), listOf("f.example"))
            assertEquals(listOf("st-2" to "st-1", "st-4" to "st-3"), StoryFold.pairs(store, config, now, embed).map { it.folded.id to it.into.id })
            val net = judge { body -> if (gridAgain in body) "\"st-other\"" else "\"st-3\"" }
            val record = run(store, net)
            // The first question and its one retry, then the second pair's question: asked in the same run.
            assertEquals(mapOf("pairs" to 2L, "asked" to 2L, "unanswered" to 1L, "folded" to 1L, "requests" to 3L), record.counts)
            assertEquals(listOf("st-4" to "st-3"), store.query("SELECT folded_id, into_id FROM story_fold") { it.getString(1) to it.getString(2) })
            // Nothing is on record for the pair that got no answer, and the next run asks about it again.
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_apart"))
            assertEquals(mapOf("pairs" to 1L, "asked" to 1L, "apart" to 1L, "requests" to 1L), run(store, judge(different)).counts)
        }
        // A second question without a usable answer ends the pass: by then it is more likely the model than the question.
        migratedStore().use { store ->
            store.story("st-1", grid, at(1.0), listOf("a.example", "b.example", "c.example"))
            store.story("st-2", gridAgain, at(0.95, side = 1), listOf("d.example", "e.example"))
            store.story("st-3", "Nigeria's grid collapses again", at(0.9, side = 2), listOf("f.example"))
            val record = run(store, judge { "\"st-other\"" })
            assertEquals(mapOf("pairs" to 3L, "asked" to 2L, "unanswered" to 2L, "requests" to 4L), record.counts)
            assertEquals(listOf(0L, 0L), listOf(store.long("SELECT COUNT(*) FROM story_fold"), store.long("SELECT COUNT(*) FROM story_apart")))
        }
    }

    @Test
    fun onlyStoriesHeadedAlikeArePutToTheJudge() {
        migratedStore().use { store ->
            store.story("st-1", grid, at(1.0), listOf("a.example", "b.example"))
            // Just under the floor: the two are never compared further, however alike their sources are.
            store.story("st-2", "Nigeria restores power after grid collapse", at(StoryFold.HEADLINE_FLOOR - 0.02, side = 1), listOf("c.example"))
            assertEquals(emptyList<String>(), StoryFold.pairs(store, config, now, embed).map { it.folded.id })
            assertEquals(mapOf("pairs" to 0L), run(store, NoNetwork).counts)
            // Just over it: asked.
            store.story("st-3", gridAgain, at(StoryFold.HEADLINE_FLOOR + 0.02, side = 2), listOf("d.example"))
            val pairs = StoryFold.pairs(store, config, now, embed)
            assertEquals(listOf("st-3" to "st-1"), pairs.map { it.folded.id to it.into.id })
            assertEquals(StoryFold.HEADLINE_FLOOR + 0.02, pairs.single().headlines, 1e-3)
        }
        // A story from before the attach window is compared with nothing.
        migratedStore().use { store ->
            val days = config.double("pipeline", "attach_window_days").toLong()
            store.story("st-old", grid, at(1.0), listOf("a.example", "b.example"), published = 24 * days + 2)
            store.story("st-new", gridAgain, at(0.9), listOf("c.example"))
            assertTrue(StoryFold.pairs(store, config, now, embed).isEmpty())
        }
    }

    @Test
    fun aStoryAndWhatFollowsFromItAreNotAsked() {
        migratedStore().use { store ->
            store.story("st-1", grid, at(1.0), listOf("a.example", "b.example"))
            store.story("st-2", "Nigeria grid collapse leaves hospitals on generators", at(0.9), listOf("c.example"), follows = "st-1")
            assertTrue(StoryFold.pairs(store, config, now, embed).isEmpty())
            // Without that link the same two are a pair.
            store.execute("UPDATE story SET follows_from_id = NULL WHERE id = 'st-2'")
            assertEquals(1, StoryFold.pairs(store, config, now, embed).size)
        }
    }

    @Test
    fun aStoryThatRestsOnTheActAndOneThatDoesNotAreNotAsked() {
        migratedStore().use { store ->
            store.story("st-old", "EU countries agree 22nd Russia sanctions package", at(1.0), listOf("a.example", "b.example"), act = false)
            store.story("st-act", "EU adopts 22nd Russia sanctions package", at(0.9), listOf("c.example"), act = true)
            assertTrue(StoryFold.pairs(store, config, now, embed).isEmpty())
            assertEquals(mapOf("pairs" to 0L), run(store, NoNetwork).counts)
            // Two that both rest on it are a pair, and so are two that both do not.
            store.execute("INSERT INTO story_act (story_id, cluster_id, at) VALUES ('st-old', 'c-st-old', ?)", ago(5))
            assertEquals(1, StoryFold.pairs(store, config, now, embed).size)
            store.execute("DELETE FROM story_act")
            assertEquals(1, StoryFold.pairs(store, config, now, embed).size)
        }
    }

    @Test
    fun aStoryWhoseClusterTheOwnerTookOutOfAnotherIsNotAskedAboutBesideIt() {
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example"))
            store.story("st-small", gridAgain, at(0.9), listOf("c.example"))
            assertEquals(1, StoryFold.pairs(store, config, now, embed).size)
            // The owner took the cluster st-small was written from out of st-big (DEV-29). The judge is not asked
            // to put the two together again as a fold.
            store.execute("INSERT INTO story_join_apart (cluster_id, story_id, at, sources) VALUES ('c-st-small', 'st-big', ?, '[]')", now)
            assertTrue(StoryFold.pairs(store, config, now, embed).isEmpty())
            assertEquals(mapOf("pairs" to 0L), run(store, NoNetwork).counts)
        }
    }

    @Test
    fun aFoldedStoryIsReadNowhere() {
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example"), published = 20)
            store.story("st-small", gridAgain, at(0.9), listOf("c.example"), published = 4)
            fun published() = StoryPayload.stories(store, config, now).stories.map { it.id }.sorted()
            fun named() = StoryJob.candidates(store).map { it[0] }.sorted()
            fun live() = StoryPayload.pipeline(store, config, now).storiesLive
            assertEquals(listOf(listOf("st-big", "st-small"), listOf("st-big", "st-small"), 2L), listOf(published(), named(), live()))
            run(store, judge(same("st-big")))
            // Published nowhere, counted nowhere, and no new story can name it as what it follows from.
            assertEquals(listOf(listOf("st-big"), listOf("st-big"), 1L), listOf(published(), named(), live()))

            // A cluster that reports the event is offered the story that stands, and never the folded one.
            store.insertArticle("n1", "Nigeria national grid collapse: blackout as generation drops to zero", "e.example", ago(1))
            store.execute("UPDATE source_article SET tier = 'TIER_2', embedding = ? WHERE id = 'n1'", Embedder.encode(at(0.9)))
            store.insertCluster("c-new", ago(2), ago(1))
            store.insertMember("c-new", "n1", "SEED", ago(1))
            assertEquals(listOf("st-big"), StoryAttach.candidates(store, config, "c-new", now, EntityExtractor.bundled()).map { it.storyId })
        }
    }

    @Test
    fun aFoldedStoryIsNeverReWritten() {
        // A story from before the gate required the act, one of whose clusters that gate has since passed with a
        // report the story has not read: due for its re-write, until it is folded into another.
        val u12 = profile("gate_definition" to JsonPrimitive("u12"))
        migratedStore().use { store ->
            store.story("st-lead", "Nigeria warns national grid is close to collapse", at(1.0), listOf("a.example", "b.example"), published = 20, act = false)
            store.story("st-other", grid, at(0.2), listOf("c.example", "d.example", "e.example"), published = 4, act = false)
            store.insertArticle("r1", "Nigeria's national grid collapses", "f.example", ago(2))
            store.execute("UPDATE source_article SET tier = 'TIER_1' WHERE id = 'r1'")
            store.insertMember("c-st-lead", "r1", "SIMILAR", ago(2))
            store.execute(
                "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                    "VALUES ('c-st-lead', ?, 3, 1, 'HIGH', 'r', 'INFRASTRUCTURE_CITIES', 0, 0, ?, 'm:free')",
                ago(1), GateJob.prompt(u12).name,
            )
            assertEquals(listOf("st-lead"), StoryRewrite.due(store, u12, now).map { it.storyId })
            store.execute(
                "INSERT INTO story_fold (folded_id, into_id, at, headlines, prompt, model, reason, moved) VALUES ('st-lead', 'st-other', ?, 0.9, 'prompt.attach.v1', 'm:free', 'r', '{}')",
                ago(0),
            )
            assertEquals(emptyList<String>(), StoryRewrite.due(store, u12, now).map { it.storyId })
        }
    }

    @Test
    fun whereTheSwitchIsOffNothingIsAskedOrFolded() {
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example"))
            store.story("st-small", gridAgain, at(0.9), listOf("c.example"))
            // Off, or not named at all: nothing is compared and nothing is asked.
            assertFalse(StoryFold.enabled(without("story_fold")))
            for (off in listOf(profile("story_fold" to JsonPrimitive(false)), without("story_fold"))) {
                val record = run(store, NoNetwork, off)
                assertEquals(JobStatus.SKIPPED, record.status)
                assertEquals("Stories are not folded here (pipeline.story_fold).", record.error)
                assertEquals(listOf("st-big", "st-small"), standing(store))
            }
            // And without the embedding model no two headlines can be compared, so nothing is asked.
            val record = run(store, NoNetwork, embed = null)
            assertEquals(JobStatus.SKIPPED, record.status)
            assertEquals("The embedding model is not here, so no two headlines can be compared.", record.error)
        }
    }

    @Test
    fun bothProfilesFold() {
        // The owner chose the fold (U-23). Staging ran it first, and production followed on 2026-12-20, once
        // staging's first folds had been read one by one. Each profile asks the engine's own number of
        // questions a run, and neither names a fold to take apart.
        for (profile in listOf("staging", "production")) {
            val config = ConfigLoader.load(profile)
            assertTrue(profile, StoryFold.enabled(config))
            assertEquals(profile, StoryFold.ASKS_PER_RUN, StoryFold.asksPerRun(config))
            assertEquals(profile, emptyList<String>(), StoryFold.toUnfold(config))
        }
    }

    @Test
    fun aRunAsksNoMoreThanItsNumber() {
        migratedStore().use { store ->
            store.story("st-1", grid, at(1.0), listOf("a.example", "b.example", "c.example"))
            store.story("st-2", gridAgain, at(0.95, side = 1), listOf("d.example", "e.example"))
            store.story("st-3", "Nigeria's grid collapses again", at(0.9, side = 2), listOf("f.example"))
            val one = profile("fold_asks_per_run" to JsonPrimitive(1))
            val record = run(store, judge(different), one)
            // Three pairs stand over the floor; the closest headlines are asked about first, and only that one.
            assertEquals(listOf(3L, 1L, 1L), listOf(record.counts["pairs"], record.counts["asked"], record.counts["apart"]))
            assertEquals(listOf("st-1" to "st-2"), store.query("SELECT a_id, b_id FROM story_apart") { it.getString(1) to it.getString(2) })
            assertEquals(listOf(2L, 2L), run(store, judge(different), profile("fold_asks_per_run" to JsonPrimitive(5))).let { listOf(it.counts["pairs"], it.counts["asked"]) })
        }
    }

    @Test
    fun threeTellingsOfOneEventBecomeOneInARun() {
        migratedStore().use { store ->
            store.story("st-1", grid, at(1.0), listOf("a.example", "b.example", "c.example"))
            store.story("st-2", gridAgain, at(0.95, side = 1), listOf("d.example", "e.example"))
            store.story("st-3", "Nigeria's grid collapses again", at(0.9, side = 2), listOf("f.example"))
            val net = judge(same("st-1"))
            val record = run(store, net)
            // Each of the two smaller is folded into the fullest. The pair of the two smaller is never asked about:
            // once one of them is folded, it is no longer a story that stands.
            assertEquals(listOf(3L, 2L, 2L), listOf(record.counts["pairs"], record.counts["asked"], record.counts["folded"]))
            assertEquals(listOf("st-2" to "st-1", "st-3" to "st-1"), store.query("SELECT folded_id, into_id FROM story_fold ORDER BY 1") { it.getString(1) to it.getString(2) })
            assertEquals(6L, store.long("SELECT COUNT(*) FROM story_source WHERE story_id = 'st-1'"))
            assertEquals(3L, store.long("SELECT version FROM story WHERE id = 'st-1'"))
        }
    }

    @Test
    fun aStoryThatFollowedFromTheFoldedOneFollowsFromTheSurvivor() {
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example"))
            store.story("st-small", gridAgain, at(0.9), listOf("c.example"))
            store.story("st-after", "Nigeria orders inquiry into grid collapse", at(0.1), listOf("d.example"), follows = "st-small")
            run(store, judge(same("st-big")))
            assertEquals("st-big", store.string("SELECT follows_from_id FROM story WHERE id = 'st-after'"))
            assertEquals("""["st-after"]""", Json.parseToJsonElement(store.string("SELECT moved FROM story_fold")!!).jsonObject["followers"].toString())
        }
    }

    @Test
    fun aFoldCountsCorroborationAgain() {
        // One Tier 2 outlet twice is one source, and a story on one Tier 2 source is Unconfirmed (§9.4). The story
        // folded into it brings a second outlet, and with it the second source.
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "a.example"), unconfirmed = true)
            store.execute("UPDATE story_source SET is_independent = 0 WHERE source_article_id = 'st-big-a1'")
            store.story("st-small", gridAgain, at(0.9), listOf("b.example"))
            run(store, judge(same("st-big")))
            assertEquals(0L, store.long("SELECT unconfirmed FROM story WHERE id = 'st-big'"))
        }
        // From the outlet the story already has, it brings none, and the story stays Unconfirmed.
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "a.example"), unconfirmed = true)
            store.execute("UPDATE story_source SET is_independent = 0 WHERE source_article_id = 'st-big-a1'")
            store.story("st-small", gridAgain, at(0.9), listOf("a.example"))
            run(store, judge(same("st-big")))
            assertEquals(listOf("st-small-a0" to 0), sources(store, "st-big").filter { it.first.startsWith("st-small") })
            assertEquals(1L, store.long("SELECT unconfirmed FROM story WHERE id = 'st-big'"))
        }
    }

    @Test
    fun aFoldTakenApartLeavesBothStoriesAsTheyWere() {
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example", "c.example"), published = 20)
            store.story("st-small", gridAgain, at(0.9), listOf("c.example", "d.example"), published = 4)
            store.story("st-after", "Nigeria orders inquiry into grid collapse", at(0.1), listOf("e.example"), follows = "st-small")
            val before = whole(store)
            run(store, judge(same("st-big")))
            assertTrue(whole(store) != before)

            // The owner's file names the folded story. With or without the switch, the next run takes the fold apart.
            val unfold = profile("story_fold" to JsonPrimitive(false), "story_unfold" to buildJsonArray { add("st-small") })
            val record = run(store, NoNetwork, unfold)
            assertEquals(JobStatus.OK, record.status)
            assertEquals(mapOf("unfolded" to 1L), record.counts)
            assertEquals(before, whole(store))
            assertEquals(listOf("st-after", "st-big", "st-small"), standing(store))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_fold"))
            assertEquals(3L, store.long("SELECT version FROM story WHERE id = 'st-big'"))
            // The pair is the owner's "two events" from here on: it is never put to the judge again, and naming
            // the story a second time does nothing.
            assertEquals(
                listOf("st-big", "st-small", StoryFold.OWNER, StoryFold.UNFOLDED),
                store.query("SELECT a_id, b_id, prompt, reason FROM story_apart") { r -> (1..4).map { r.getString(it) } }.single(),
            )
            val again = run(store, NoNetwork, profile("story_unfold" to buildJsonArray { add("st-small") }))
            assertEquals(mapOf("pairs" to 0L), again.counts)
        }
    }

    @Test
    fun aFoldIntoAStoryThatWasItselfFoldedWaitsForThatOne() {
        migratedStore().use { store ->
            store.story("st-1", grid, at(1.0), listOf("a.example", "b.example"))
            store.story("st-2", gridAgain, at(0.9), listOf("c.example"))
            run(store, judge(same("st-1")))
            // Later a fuller story of the same event is written, and the survivor is folded into it.
            store.story("st-3", "Nigeria's grid collapses again", at(0.95), listOf("d.example", "e.example", "f.example", "g.example"))
            run(store, judge(same("st-3")))
            assertEquals(listOf("st-1" to "st-3", "st-2" to "st-1"), store.query("SELECT folded_id, into_id FROM story_fold ORDER BY 1") { it.getString(1) to it.getString(2) })
            // What the first fold gave st-1 has moved on to st-3, so it is not taken apart before the later one is.
            assertEquals(StoryFold.Unfolded.SURVIVOR_FOLDED, StoryFold.unfold(store, "st-2", now))
            assertEquals(StoryFold.Unfolded.NOT_FOLDED, StoryFold.unfold(store, "st-3", now))
            assertEquals(StoryFold.Unfolded.DONE, StoryFold.unfold(store, "st-1", now))
            assertEquals(StoryFold.Unfolded.DONE, StoryFold.unfold(store, "st-2", now))
            assertEquals(listOf("st-1", "st-2", "st-3"), standing(store))
            assertEquals(listOf("st-1-a0", "st-1-a1"), sources(store, "st-1").map { it.first })
            assertEquals(listOf("st-3-a0", "st-3-a1", "st-3-a2", "st-3-a3"), sources(store, "st-3").map { it.first })
            assertEquals(listOf("c-st-1" to "st-1", "c-st-2" to "st-2", "c-st-3" to "st-3"), store.query("SELECT id, story_id FROM event_cluster ORDER BY 1") { it.getString(1) to it.getString(2) })
        }
    }

    @Test
    fun aDifferentIsAskedAgainOnlyWhenAStoryHasBeenReWritten() {
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example"))
            store.story("st-small", gridAgain, at(0.9), listOf("c.example"))
            run(store, judge(different))
            assertTrue(StoryFold.pairs(store, config, now, embed).isEmpty())
            // A re-write made before the answer changes nothing; one made after it does: the story the judge read
            // is not the story that stands now.
            store.execute("INSERT INTO story_revision (story_id, version, replaced_at, reason, story, sources) VALUES ('st-small', 1, ?, 'r', '{}', '[]')", ago(1))
            assertTrue(StoryFold.pairs(store, config, now, embed).isEmpty())
            store.execute("INSERT INTO story_revision (story_id, version, replaced_at, reason, story, sources) VALUES ('st-small', 2, ?, 'r', '{}', '[]')", now.plusSeconds(60))
            assertEquals(1, StoryFold.pairs(store, config, now, embed).size)
            // The owner's "two events" is never asked about again, whatever has been re-written.
            store.execute("UPDATE story_apart SET prompt = ?", StoryFold.OWNER)
            assertTrue(StoryFold.pairs(store, config, now, embed).isEmpty())
        }
    }

    @Test
    fun theSettingsAreReadStrictly() {
        assertEquals(StoryFold.ASKS_PER_RUN, StoryFold.asksPerRun(profile()))
        assertEquals(20, StoryFold.asksPerRun(profile("fold_asks_per_run" to JsonPrimitive(20))))
        for (bad in listOf(JsonPrimitive(0), JsonPrimitive(21), JsonPrimitive("6"), JsonPrimitive(2.5))) {
            val e = assertThrows(ConfigError::class.java) { StoryFold.asksPerRun(profile("fold_asks_per_run" to bad)) }
            assertEquals("pipeline.fold_asks_per_run must be a whole number from 1 to 20, not $bad.", e.message)
        }
        assertEquals(listOf("st-1", "st-2"), StoryFold.toUnfold(profile("story_unfold" to buildJsonArray { add("st-1"); add("st-2"); add("st-1") })))
        for (bad in listOf<JsonElement>(JsonPrimitive("st-1"), buildJsonArray { add(1) }, buildJsonArray { add("") })) {
            val e = assertThrows(ConfigError::class.java) { StoryFold.toUnfold(profile("story_unfold" to bad)) }
            assertEquals("pipeline.story_unfold must be a list of story ids, not $bad.", e.message)
        }
        // A slip in either stops the job before it asks or changes anything.
        migratedStore().use { store ->
            store.story("st-big", grid, at(1.0), listOf("a.example", "b.example"))
            store.story("st-small", gridAgain, at(0.9), listOf("c.example"))
            val record = run(store, NoNetwork, profile("fold_asks_per_run" to JsonPrimitive(0)))
            assertEquals(JobStatus.FAILED, record.status)
            assertNull(store.string("SELECT folded_id FROM story_fold"))
        }
    }
}

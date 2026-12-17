package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class StoryAttachTest {

    private val now = Instant.parse("2026-12-13T12:00:00Z")
    private val clock = MutableClock(now)
    private val config = ConfigLoader.load("staging")
    private val key = listOf("sk", "or", "v1", "abcdef0123456789".repeat(4)).joinToString("-")
    private val extractor = EntityExtractor.bundled()

    // Unit vectors at known cosines to BASE: 0.98, about 0.70, 0.58, 0.45 and about 0.30.
    private val base = floatArrayOf(1f, 0f, 0f, 0f)
    private val near = floatArrayOf(0.98f, 0.2f, 0f, 0f)
    private val gray = floatArrayOf(0.7f, 0.714f, 0f, 0f)
    private val measured = floatArrayOf(0.58f, 0.8146f, 0f, 0f)
    private val under = floatArrayOf(0.45f, 0.893f, 0f, 0f)
    private val far = floatArrayOf(0.3f, 0.954f, 0f, 0f)
    // At about 0.70 to BASE on another side: still in the gray band once NEAR and GRAY have joined BASE's story.
    private val aside = floatArrayOf(0.7f, 0f, 0.714f, 0f)

    private fun ago(hours: Long) = now.minus(Duration.ofHours(hours)).toString()

    private fun Store.article(id: String, title: String, outlet: String, tier: String, v: FloatArray) {
        insertArticle(id, title, outlet, ago(5))
        execute("UPDATE source_article SET tier = ?, embedding = ? WHERE id = ?", tier, Embedder.encode(v), id)
    }

    /** A live story on its own cluster, resting on [article]. */
    private fun Store.story(id: String, article: String, unconfirmed: Boolean = false) {
        insertCluster("c-$id", ago(6), ago(5), story = id)
        insertMember("c-$id", article, "SEED", ago(5))
        execute(
            """
            INSERT INTO story (id, cluster_id, status, headline, deck, summary, broadcast_script, crawl, world_line, primary_role,
                               primary_system, breadth, depth, durability, magnitude, velocity, unconfirmed, first_reported_at, updated_at, model, prompt)
            VALUES (?, ?, 'LIVE', 'Estonia passes pay transparency law', 'd', 'Lawmakers in Estonia approved a pay law.', 's', 'ESCALATION: x', 'w',
                    'ESCALATION', 'LABOR_ECONOMY', 2, 1, 2, 'WAVE', 'MONTHS', ?, ?, ?, 'm:free', 'prompt.story.v1')
            """,
            id, "c-$id", unconfirmed, ago(5), ago(5),
        )
        execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, 1)", id, article)
    }

    /** A cluster the gate passed, with [articles]. */
    private fun Store.passed(id: String, vararg articles: String) {
        insertCluster(id, ago(3), ago(2))
        articles.forEachIndexed { i, a -> insertMember(id, a, if (i == 0) "SEED" else "SIMILAR", ago(2)) }
        execute(
            "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                "VALUES (?, ?, ?, 1, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, ?, 'm:free')",
            // The pass is the deployed gate's own: a story is written on no other (U-12).
            id, ago(1), articles.size, GateJob.prompt(config).name,
        )
    }

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    private fun job(net: Transport) = StoryJob(net, key, {}) { Fetcher(net, "world-state-engine/1", 6000) }
    private fun run(store: Store, net: Transport) = JobRunner(store, config, clock, null).run(StoryJob.NAME, StoryJob.TIMEOUT, job(net))

    @Test
    fun aClusterAtSimilarityWithASharedNameJoinsWithoutAskingAModel() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("n1", "Estonia's parliament approves pay law", "b.example", "TIER_2", near)
            store.passed("c2", "n1")
            val record = run(store, NoNetwork)
            assertEquals(listOf(1L, 0L, 0L), listOf(record.counts["attached"], record.counts["written"], record.counts["requests"]))
            assertEquals("st-1", store.string("SELECT story_id FROM event_cluster WHERE id = 'c2'"))
            assertEquals(2L, store.long("SELECT COUNT(*) FROM story_source WHERE story_id = 'st-1'"))
            assertEquals(2L, store.long("SELECT version FROM story WHERE id = 'st-1'"))
            assertTrue(StoryJob.waiting(store, config, now).isEmpty())
        }
    }

    @Test
    fun aGrayBandClusterIsDecidedByTheFastModel() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("g1", "Estonia approves rules on pay gaps", "b.example", "TIER_2", gray)
            store.passed("c2", "g1")
            val net = FakeTransport { call ->
                if (call.url == ModelClient.CHAT_URL) completion("{\"same_event_story_id\": \"st-1\", \"reason\": \"The same vote.\"}")
                else throw AssertionError("no fetch was expected: ${call.url}")
            }
            val record = run(store, net)
            assertEquals(listOf(1L, 1L), listOf(record.counts["attached"], record.counts["requests"]))
            assertEquals("st-1", store.string("SELECT story_id FROM event_cluster WHERE id = 'c2'"))
        }
    }

    @Test
    fun whenTheModelSaysNoOrCannotBeAskedTheClusterIsWrittenAsItsOwnStory() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("g1", "Estonia approves rules on pay gaps", "b.example", "TIER_2", gray)
            store.passed("c2", "g1")
            val no = FakeTransport { completion("{\"same_event_story_id\": null, \"reason\": \"A different measure.\"}") }
            val client = ModelClient(no, key, store, config, clock, {}, StoryJob.NAME)
            assertEquals(StoryAttach.Decision.New, StoryAttach.decide(store, config, "c2", now, extractor, client))
            val unasked = ModelClient(NoNetwork, null, store, config, clock, {}, StoryJob.NAME)
            assertEquals(StoryAttach.Decision.New, StoryAttach.decide(store, config, "c2", now, extractor, unasked))
        }
    }

    // U-14: what costs no request does not wait behind the slow work. Here the one request of the run, the fast
    // model's answer on a gray-band cluster, takes longer than the job has, and three clusters stand behind it.
    // The one at similarity joins its story and the lone Tier 3 report is held, although the loop never reaches
    // them. The fourth is a lone report in the gray band, before the run and after it: only the fast model can say
    // whether it joins, so it is neither held nor joined and waits for its turn.
    @Test
    fun whatCostsNoRequestDoesNotWaitBehindTheSlowWork() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("g1", "Estonia approves rules on pay gaps", "b.example", "TIER_2", gray)
            store.passed("c-gray", "g1")
            store.article("l1", "Lisbon tram line reopens after repairs", "c.example", "TIER_3", far)
            store.passed("c-lone", "l1")
            store.article("n1", "Estonia's parliament approves pay law", "d.example", "TIER_2", near)
            store.passed("c-near", "n1")
            store.article("z1", "Estonia pay gap rules approved, blog says", "e.example", "TIER_3", aside)
            store.passed("c-zgray", "z1")
            val all = listOf("c-gray", "c-lone", "c-near", "c-zgray")
            assertEquals(all, StoryJob.waiting(store, config, now))
            assertEquals(
                listOf(null, StoryAttach.Decision.New, StoryAttach.Decision.Attach("st-1", false), null),
                all.map { StoryAttach.free(store, config, it, now, extractor) },
            )
            val net = FakeTransport { call ->
                if (call.url != ModelClient.CHAT_URL) throw AssertionError("no fetch was expected: ${call.url}")
                clock.instant = clock.instant.plus(Duration.ofMinutes(13))
                completion("{\"same_event_story_id\": \"st-1\", \"reason\": \"The same vote.\"}")
            }
            val record = run(store, net)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(
                "counts ${record.counts}", listOf(4L, 2L, 1L, 1L, 1L),
                listOf("waiting", "attached", "corroboration_holds", "still_waiting", "requests").map { record.counts[it] },
            )
            assertEquals(listOf("st-1", null, "st-1", null), all.map { store.string("SELECT story_id FROM event_cluster WHERE id = ?", it) })
            assertEquals(listOf("c-lone"), store.query("SELECT cluster_id FROM review_task WHERE kind = 'CORROBORATION' AND status = 'OPEN'") { it.getString(1) })
            assertEquals(listOf("c-zgray"), StoryJob.waiting(store, config, now))
            assertEquals(null, StoryAttach.free(store, config, "c-zgray", now, extractor))
        }
    }

    @Test
    fun aFarOrNamelessClusterIsNoCandidate() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("f1", "Estonia hosts a song festival", "b.example", "TIER_2", far)
            store.passed("far", "f1")
            store.article("x1", "Latvia passes pay transparency law", "c.example", "TIER_2", near)
            store.passed("nameless", "x1")
            assertTrue(StoryAttach.candidates(store, config, "far", now, extractor).isEmpty())
            assertTrue("close in meaning but no named word shared", StoryAttach.candidates(store, config, "nameless", now, extractor).isEmpty())
            store.article("n1", "Estonia's parliament approves pay law", "d.example", "TIER_2", near)
            store.passed("close", "n1")
            assertEquals(listOf("st-1"), StoryAttach.candidates(store, config, "close", now, extractor).map { it.storyId })
        }
    }

    // Production, 2026-12-13: two clusters on one trade deal stood at 0.58, under the first floor of 0.60, and
    // became two stories. At the floor of 0.50 such a pair reaches the fast model; one at 0.45 still does not.
    @Test
    fun aSameEventPairAtTheMeasuredCosineIsACandidate() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("m1", "Estonia approves rules on pay gaps", "b.example", "TIER_2", measured)
            store.passed("measured", "m1")
            store.article("u1", "Estonia approves rules on pay gaps", "c.example", "TIER_2", under)
            store.passed("under", "u1")
            assertEquals(listOf("st-1"), StoryAttach.candidates(store, config, "measured", now, extractor).map { it.storyId })
            assertTrue(StoryAttach.candidates(store, config, "under", now, extractor).isEmpty())
        }
    }

    // §9.4 counted again: a new outlet can confirm a story; another article from an outlet it has cannot.
    @Test
    fun joiningCountsCorroborationAgain() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_2", base)
            store.story("st-1", "s1", unconfirmed = true)
            store.article("same", "Estonia pay law passes", "a.example", "TIER_1", near)
            store.passed("c-same", "same")
            StoryAttach.attach(store, "c-same", "st-1", now)
            assertEquals(0, store.query("SELECT is_independent FROM story_source WHERE source_article_id = 'same'") { it.getInt(1) }.single())
            assertEquals(1, store.query("SELECT unconfirmed FROM story WHERE id = 'st-1'") { it.getInt(1) }.single())
            store.article("new", "Estonia's pay law passes", "b.example", "TIER_1", near)
            store.passed("c-new", "new")
            StoryAttach.attach(store, "c-new", "st-1", now)
            assertEquals(0, store.query("SELECT unconfirmed FROM story WHERE id = 'st-1'") { it.getInt(1) }.single())
            assertEquals(3L, store.long("SELECT version FROM story WHERE id = 'st-1'"))
        }
    }

    @Test
    fun theModelsAnswerMustNameACandidateOrNone() {
        val ids = setOf("st-1", "st-2")
        fun read(text: String) = StoryAttach.read(Json.parseToJsonElement(text).jsonObject, ids)
        assertEquals("st-2", read("{\"same_event_story_id\": \"st-2\", \"reason\": \"r\"}").value)
        assertEquals(null, read("{\"same_event_story_id\": null, \"reason\": \"r\"}").value)
        assertTrue(read("{\"same_event_story_id\": \"st-9\", \"reason\": \"r\"}").errors.single().contains("not one of STORIES"))
        assertTrue(read("{\"same_event_story_id\": \"st-1\"}").errors.single().contains("reason"))
        assertTrue(read("{\"same_event_story_id\": 3, \"reason\": \"r\"}").errors.single().contains("must be an id"))
    }
}

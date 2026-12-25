package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
    private fun run(store: Store, net: Transport, config: EffectiveConfig = this.config) =
        JobRunner(store, config, clock, null).run(StoryJob.NAME, StoryJob.timeout(config), job(net))

    /** Seven more sources at the story's own place, so that a cluster joining it barely moves its centre. */
    private fun Store.anchor(story: String) = (2..8).forEach { i ->
        article("s$i", "Estonia passes pay transparency law", "o$i.example", "TIER_2", base)
        execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, 1)", story, "s$i")
    }

    /**
     * The attach judge. A cluster whose titles hold one of [same] is the story's event, one that holds one of
     * [unusable] gets an answer that names no candidate, and any other is new. The first answer of a run takes
     * a minute more than the job has: whatever stands behind it is left to the passes at the end.
     */
    private fun judge(same: List<String>, unusable: List<String> = emptyList()): FakeTransport {
        var first = true
        return FakeTransport { call ->
            if (call.url != ModelClient.CHAT_URL) throw AssertionError("no fetch was expected: ${call.url}")
            if (first) { first = false; clock.instant = clock.instant.plus(StoryJob.timeout(config).plusMinutes(1)) }
            val body = String(call.body!!)
            val id = when {
                unusable.any { it in body } -> "\"st-9\""
                same.any { it in body } -> "\"st-1\""
                else -> "null"
            }
            completion("{\"same_event_story_id\": $id, \"reason\": \"r\"}")
        }
    }

    private fun FakeTransport.askedAbout(title: String) = calls.count { it.url == ModelClient.CHAT_URL && title in String(it.body!!) }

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

    // U-14: what costs no request does not wait behind the slow work. Here the first request of the run, the fast
    // model's answer on a gray-band cluster, takes longer than the job has, and three clusters stand behind it.
    // The one at similarity joins its story and the lone Tier 3 report is held, although the loop never reaches
    // them. The fourth is a lone report in the gray band: only the fast model can say whether it joins, and since
    // 2026-12-17 it is asked after the slow work (the next tests).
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
                clock.instant = clock.instant.plus(StoryJob.timeout(config).plusMinutes(1))
                completion("{\"same_event_story_id\": \"st-1\", \"reason\": \"The same vote.\"}")
            }
            val record = run(store, net)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(
                "counts ${record.counts}", listOf(4L, 3L, 1L, 0L, 2L, 1L),
                listOf("waiting", "attached", "corroboration_holds", "still_waiting", "requests", "joins_asked").map { record.counts[it] },
            )
            assertEquals(listOf("st-1", null, "st-1", "st-1"), all.map { store.string("SELECT story_id FROM event_cluster WHERE id = ?", it) })
            assertEquals(listOf("c-lone"), store.query("SELECT cluster_id FROM review_task WHERE kind = 'CORROBORATION' AND status = 'OPEN'") { it.getString(1) })
            assertTrue(StoryJob.waiting(store, config, now).isEmpty())
        }
    }

    // U-14, fixed forward: what the fast model can settle does not wait behind the writer either. Production's run
    // of 11:48 UTC on 2026-12-17 left 17 clusters waiting, nine of them further reports of two trade deals that
    // already had stories, because a cluster was put to the attach judge only when the loop reached it. Here the loop's first
    // question uses up the job's time. The three behind it are asked after the slow work: the one the judge calls
    // the same event joins the story, the lone Tier 3 report it calls new is held (§9.4), and the one with sources
    // enough that it calls new waits for the writer.
    @Test
    fun whatTheFastModelSettlesDoesNotWaitBehindTheWriter() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.anchor("st-1")
            store.article("a1", "Estonia approves rules on pay gaps", "b.example", "TIER_2", gray)
            store.passed("c-a", "a1")
            store.article("b1", "Estonia pay gap rules approved, blog says", "c.example", "TIER_3", aside)
            store.passed("c-b", "b1")
            store.article("m1", "Estonia sets a higher minimum wage", "d.example", "TIER_1", floatArrayOf(0.58f, 0f, 0f, 0.8146f))
            store.article("m2", "Estonia raises its minimum wage", "e.example", "TIER_2", floatArrayOf(0.58f, 0f, 0f, 0.8146f))
            store.passed("c-c", "m1", "m2")
            store.article("d1", "Estonia's pay law passes its third reading", "f.example", "TIER_2", floatArrayOf(0.65f, 0f, -0.76f, 0f))
            store.passed("c-d", "d1")
            val all = listOf("c-a", "c-b", "c-c", "c-d")
            assertEquals(all, StoryJob.waiting(store, config, now))
            assertEquals(listOf(null, null, null, null), all.map { StoryAttach.free(store, config, it, now, extractor) })
            val net = judge(same = listOf("rules on pay gaps", "third reading"))
            val record = run(store, net)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(
                "counts ${record.counts}", listOf(4L, 2L, 1L, 1L, 4L, 3L, 0L),
                listOf("waiting", "attached", "corroboration_holds", "still_waiting", "requests", "joins_asked", "written").map { record.counts[it] },
            )
            assertEquals(listOf("st-1", null, null, "st-1"), all.map { store.string("SELECT story_id FROM event_cluster WHERE id = ?", it) })
            assertEquals(listOf("c-b"), store.query("SELECT cluster_id FROM review_task WHERE kind = 'CORROBORATION' AND status = 'OPEN'") { it.getString(1) })
            assertEquals(listOf("c-c"), StoryJob.waiting(store, config, now))
        }
    }

    // A run asks so many questions after its slow work and no more (`pipeline.attach_asks_per_run`), and the
    // cluster closest to a story is asked about first, wherever it stands in the queue: it is the likeliest to join.
    @Test
    fun theQuestionsAfterTheSlowWorkAreCountedAndTheClosestComesFirst() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.anchor("st-1")
            store.article("z1", "Estonia pay gap rules approved, blog says", "c.example", "TIER_3", aside)
            store.passed("c-0", "z1")
            store.article("f1", "Estonia's pay law passes its third reading", "f.example", "TIER_2", floatArrayOf(0.58f, 0f, 0f, 0.8146f))
            store.passed("c-1", "f1")
            store.article("n1", "Estonia approves rules on pay gaps", "b.example", "TIER_2", gray)
            store.passed("c-2", "n1")
            assertEquals(listOf("c-0", "c-1", "c-2"), StoryJob.waiting(store, config, now))
            val net = judge(same = listOf("rules on pay gaps", "third reading"))
            val one = stagingWithTestModels(pipeline = mapOf("attach_asks_per_run" to JsonPrimitive(1)))
            val record = run(store, net, one)
            assertEquals(record.error, JobStatus.OK, record.status)
            // The loop asked about c-0 and held it. After it one question was allowed: about c-2, at 0.70, not c-1 at 0.58.
            assertEquals("counts ${record.counts}", listOf(1L, 1L, 1L, 1L, 2L), listOf("attached", "corroboration_holds", "still_waiting", "joins_asked", "requests").map { record.counts[it] })
            assertEquals(listOf(1, 0, 1), listOf("blog says", "third reading", "rules on pay gaps").map { net.askedAbout(it) })
            assertEquals(listOf(null, null, "st-1"), listOf("c-0", "c-1", "c-2").map { store.string("SELECT story_id FROM event_cluster WHERE id = ?", it) })
            // c-1 was not asked about, and is first in line at the next run.
            val second = run(store, judge(same = listOf("third reading")))
            assertEquals("counts ${second.counts}", listOf(1L, 0L), listOf(second.counts["attached"], second.counts["still_waiting"]))
        }
    }

    // An answer that cannot be used settles nothing: the lone report is not held as if the judge had called it new,
    // and the pass ends there, so the cluster behind it is not asked about into a model that is not answering.
    @Test
    fun anAnswerThatCannotBeUsedSettlesNothingAndEndsThePass() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.anchor("st-1")
            store.article("z1", "Estonia pay gap rules approved, blog says", "c.example", "TIER_3", aside)
            store.passed("c-0", "z1")
            store.article("x1", "Estonia approves rules on pay gaps", "b.example", "TIER_3", gray)
            store.passed("c-x", "x1")
            store.article("y1", "Estonia's pay law passes its third reading", "f.example", "TIER_3", floatArrayOf(0.58f, 0f, 0f, 0.8146f))
            store.passed("c-y", "y1")
            val net = judge(same = emptyList(), unusable = listOf("rules on pay gaps"))
            val record = run(store, net)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals("counts ${record.counts}", listOf(0L, 1L, 2L, 1L), listOf("attached", "corroboration_holds", "still_waiting", "joins_asked").map { record.counts[it] })
            assertEquals(listOf("c-0"), store.query("SELECT cluster_id FROM review_task WHERE status = 'OPEN'") { it.getString(1) })
            assertEquals(listOf("c-x", "c-y"), StoryJob.waiting(store, config, now))
            assertTrue("the judge was asked about c-x", net.askedAbout("rules on pay gaps") >= 1)
            assertEquals("and not about c-y after it gave no usable answer", 0, net.askedAbout("third reading"))
        }
    }

    // A cluster that joins moves its story's centre, and that can bring the next one to the clusterer's own
    // similarity. It then joins without a question, so each cluster is read again at its turn.
    @Test
    fun aClusterThatJoinsCanBringTheNextToSimilarity() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("z1", "Estonia pay gap rules approved, blog says", "c.example", "TIER_3", aside)
            store.passed("c-0", "z1")
            store.article("m1", "Estonia's pay law passes its third reading", "f.example", "TIER_2", measured)
            store.passed("c-1", "m1")
            store.article("g1", "Estonia approves rules on pay gaps", "b.example", "TIER_2", gray)
            store.passed("c-2", "g1")
            assertEquals(listOf(null, null, null), listOf("c-0", "c-1", "c-2").map { StoryAttach.free(store, config, it, now, extractor) })
            val net = judge(same = listOf("rules on pay gaps"))
            val record = run(store, net)
            // c-2 at 0.70 is asked about first and joins. That puts c-1, which stood at 0.58, at 0.85: it joins unasked.
            assertEquals("counts ${record.counts}", listOf(2L, 1L, 0L, 1L, 2L), listOf("attached", "corroboration_holds", "still_waiting", "joins_asked", "requests").map { record.counts[it] })
            assertEquals(0, net.askedAbout("third reading"))
            assertEquals(listOf(null, "st-1", "st-1"), listOf("c-0", "c-1", "c-2").map { store.string("SELECT story_id FROM event_cluster WHERE id = ?", it) })
        }
    }

    @Test
    fun aFarOrNamelessClusterIsNoCandidate() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("f1", "Estonia hosts a song festival", "b.example", "TIER_2", far)
            store.passed("far", "f1")
            store.article("x1", "Latvia passes pay transparency law", "c.example", "TIER_2", gray)
            store.passed("nameless", "x1")
            assertTrue(StoryAttach.candidates(store, config, "far", now, extractor).isEmpty())
            assertTrue("close in meaning but no named word shared", StoryAttach.candidates(store, config, "nameless", now, extractor).isEmpty())
            store.article("n1", "Estonia's parliament approves pay law", "d.example", "TIER_2", near)
            store.passed("close", "n1")
            assertEquals(listOf("st-1"), StoryAttach.candidates(store, config, "close", now, extractor).map { it.storyId })
        }
    }

    // Production, 2026-12-18: the life-expectancy story's headlines write "US" and a second cluster's write "U.S.".
    // It stood at 0.93 to the story, shared no name as headlines were read then, and went to the writer four times.
    @Test
    fun aClusterWhoseHeadlinesWriteANameAnotherWayIsOfferedTheStory() {
        migratedStore().use { store ->
            store.article("s1", "US life expectancy hit another record high in 2025", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("n1", "U.S. life expectancy hit another record high in 2025", "b.example", "TIER_2", near)
            store.passed("dotted", "n1")
            val dotted = StoryAttach.candidates(store, config, "dotted", now, extractor)
            assertEquals(listOf("st-1" to setOf("us")), dotted.map { it.storyId to it.shared })
            assertEquals("at the clusterer's own similarity it joins without a question", StoryAttach.Decision.Attach("st-1", false), StoryAttach.free(config, dotted))
            store.article("h1", "Japan-US trade deal takes effect", "c.example", "TIER_2", gray)
            store.passed("hyphen", "h1")
            assertEquals(listOf("st-1" to setOf("us")), StoryAttach.candidates(store, config, "hyphen", now, extractor).map { it.storyId to it.shared })
            // A headline that names something else shares nothing. Under similarity it is no candidate, and at
            // similarity only the model's answer can join it (DEV-27).
            store.article("x1", "U.K. life expectancy hit another record high in 2025", "d.example", "TIER_2", gray)
            store.passed("other", "x1")
            assertTrue(StoryAttach.candidates(store, config, "other", now, extractor).isEmpty())
            store.article("x2", "U.K. life expectancy hit another record high in 2025", "e.example", "TIER_2", near)
            store.passed("other-close", "x2")
            val otherClose = StoryAttach.candidates(store, config, "other-close", now, extractor)
            assertEquals(listOf(emptySet<String>()), otherClose.map { it.shared })
            assertNull(StoryAttach.free(config, otherClose))
        }
    }

    // Production, 2026-12-19: "Cuba's GDP collapses, US imposes new sanctions" and "United States Expands Sanctions
    // Targeting Cuban Regime" stood at 0.83 to each other, shared no name as headlines were read then, and were
    // written as two stories in one run.
    @Test
    fun aClusterThatNamesAPlaceByItsAdjectiveIsOfferedTheStory() {
        migratedStore().use { store ->
            store.article("s1", "United States Expands Sanctions Targeting Cuban Regime, Including State and Private Enterprises", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("n1", "Cuba's GDP collapses, US imposes new sanctions: What we know", "b.example", "TIER_2", near)
            store.passed("cuba", "n1")
            val candidates = StoryAttach.candidates(store, config, "cuba", now, extractor)
            assertEquals(listOf("st-1" to setOf("cuba", "us")), candidates.map { it.storyId to it.shared })
            assertEquals(StoryAttach.Decision.Attach("st-1", false), StoryAttach.free(config, candidates))
            // The same kind of thing in another place shares nothing. Under similarity it is no candidate, and at
            // similarity only the model's answer can join it (DEV-27).
            store.article("x1", "Haiti's GDP collapses, EU imposes new sanctions: What we know", "c.example", "TIER_2", gray)
            store.passed("haiti", "x1")
            assertTrue(StoryAttach.candidates(store, config, "haiti", now, extractor).isEmpty())
            store.article("x2", "Haiti's GDP collapses, EU imposes new sanctions: What we know", "d.example", "TIER_2", near)
            store.passed("haiti-close", "x2")
            val haitiClose = StoryAttach.candidates(store, config, "haiti-close", now, extractor)
            assertEquals(listOf(emptySet<String>()), haitiClose.map { it.shared })
            assertNull(StoryAttach.free(config, haitiClose))
        }
    }

    // Production, 2026-12-19: a cluster whose one name was "Cyberattack" stood at 0.83 to the story of the same
    // attacks, whose headlines write "Cyberattacks". They shared no name, the judge was shown only a farther story,
    // and the event got a second story. At the clusterer's own similarity the model is asked, name or no name.
    @Test
    fun aClusterAtSimilarityWithNoNameInCommonIsPutToTheModelAndNeverJoinsWithoutItsAnswer() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("x1", "Parliament approves pay transparency law after long debate", "c.example", "TIER_2", near)
            store.passed("close", "x1")
            val candidates = StoryAttach.candidates(store, config, "close", now, extractor)
            assertEquals(listOf("st-1" to emptySet<String>()), candidates.map { it.storyId to it.shared })
            assertNull("no name in common: closeness alone joins nothing", StoryAttach.free(config, candidates))
            // The model's "none" stands, as does its silence: the cluster is then a story of its own.
            val no = ModelClient(FakeTransport { completion("{\"same_event_story_id\": null, \"reason\": \"Another country's law.\"}") }, key, store, config, clock, {}, StoryJob.NAME)
            assertEquals(StoryAttach.Decision.New, StoryAttach.decide(store, config, "close", now, extractor, no))
            val unasked = ModelClient(NoNetwork, null, store, config, clock, {}, StoryJob.NAME)
            assertEquals(StoryAttach.Decision.New, StoryAttach.decide(store, config, "close", now, extractor, unasked))
            // Its "same" joins it, at the cost of one request.
            val yes = FakeTransport { call ->
                if (call.url == ModelClient.CHAT_URL) completion("{\"same_event_story_id\": \"st-1\", \"reason\": \"The same vote.\"}")
                else throw AssertionError("no fetch was expected: ${call.url}")
            }
            val record = run(store, yes)
            assertEquals(listOf(1L, 1L, 0L), listOf(record.counts["attached"], record.counts["requests"], record.counts["written"]))
            assertEquals("st-1", store.string("SELECT story_id FROM event_cluster WHERE id = 'close'"))
        }
    }

    // A closer story with no name in common does not let a farther one with a name join without a question.
    @Test
    fun theClosestCandidateDecidesWhatCostsNoRequest() {
        migratedStore().use { store ->
            store.article("s1", "Parliament approves pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("s2", "Estonia passes pay transparency law", "b.example", "TIER_1", floatArrayOf(0.9f, 0.436f, 0f, 0f))
            store.story("st-2", "s2")
            store.article("x1", "Estonia's lawmakers back pay transparency law", "c.example", "TIER_2", base)
            store.passed("c3", "x1")
            val candidates = StoryAttach.candidates(store, config, "c3", now, extractor)
            assertEquals(listOf("st-1" to emptySet(), "st-2" to setOf("estonia")), candidates.map { it.storyId to it.shared })
            assertTrue("both stand at similarity", candidates.all { it.cosine >= config.double("pipeline", "cluster_similarity") })
            assertNull(StoryAttach.free(config, candidates))
        }
    }

    // DEV-30. §9.3 step 3 calls two reports one event at 0.82 "within a 72-hour window", and step 4 attaches by
    // step 3. Production, 2026-12-21: a cluster first reported 102 hours after a story stood at 0.823 to it with
    // "iran" and "us" in common, joined it unasked, and was another event of the same standoff.
    @Test
    fun aClusterFirstReportedOutsideTheClusterersWindowJoinsOnlyOnTheModelsAnswer() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("n1", "Estonia's parliament approves pay law", "b.example", "TIER_2", near)
            store.passed("late", "n1")
            // The cluster was first seen three hours ago.
            fun storyFirstReported(hoursBeforeTheClusters: Long) =
                store.execute("UPDATE story SET first_reported_at = ? WHERE id = 'st-1'", ago(3 + hoursBeforeTheClusters))
            // A story first reported exactly 72 hours before it is still inside the window: joined unasked.
            storyFirstReported(72)
            assertEquals(StoryAttach.Decision.Attach("st-1", false), StoryAttach.free(store, config, "late", now, extractor))
            // An hour more, and the same closeness and the same shared name join nothing.
            storyFirstReported(73)
            val candidates = StoryAttach.candidates(store, config, "late", now, extractor)
            assertEquals(listOf(Triple("st-1", setOf("estonia"), Duration.ofHours(73))), candidates.map { Triple(it.storyId, it.shared, it.apart) })
            assertTrue("at similarity", candidates.single().cosine >= config.double("pipeline", "cluster_similarity"))
            assertNull("outside the window: closeness and a name join nothing", StoryAttach.free(config, candidates))
            // The model's "none" stands, as does its silence: the cluster is then a story of its own.
            val no = ModelClient(FakeTransport { completion("{\"same_event_story_id\": null, \"reason\": \"A later vote.\"}") }, key, store, config, clock, {}, StoryJob.NAME)
            assertEquals(StoryAttach.Decision.New, StoryAttach.decide(store, config, "late", now, extractor, no))
            val unasked = ModelClient(NoNetwork, null, store, config, clock, {}, StoryJob.NAME)
            assertEquals(StoryAttach.Decision.New, StoryAttach.decide(store, config, "late", now, extractor, unasked))
            // A cluster first seen long before the story's first report is as far from it.
            store.execute("UPDATE story SET first_reported_at = ? WHERE id = 'st-1'", ago(1))
            store.execute("UPDATE event_cluster SET first_seen_at = ? WHERE id = 'late'", ago(1 + 73))
            assertNull(StoryAttach.free(store, config, "late", now, extractor))
            store.execute("UPDATE event_cluster SET first_seen_at = ? WHERE id = 'late'", ago(3))
            storyFirstReported(73)
            // The model's "same" joins it, at the cost of one request.
            val yes = FakeTransport { call ->
                if (call.url == ModelClient.CHAT_URL) completion("{\"same_event_story_id\": \"st-1\", \"reason\": \"The same vote.\"}")
                else throw AssertionError("no fetch was expected: ${call.url}")
            }
            val record = run(store, yes)
            assertEquals(listOf(1L, 1L, 0L), listOf(record.counts["attached"], record.counts["requests"], record.counts["written"]))
            assertEquals("st-1", store.string("SELECT story_id FROM event_cluster WHERE id = 'late'"))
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

    // DEV-38: the BBC publishes under two addresses, and its services in other languages under one of them. Its report
    // at one address is no second source beside its report at the other, so it cannot confirm a story. That holds
    // whichever address the story has, and also after a "not yet", where only the act's reports become sources.
    @Test
    fun theBbcsTwoAddressesAreOneOutletWhenAClusterJoinsAStory() {
        fun independent(store: Store, article: String) = store.query("SELECT is_independent FROM story_source WHERE source_article_id = ?", article) { it.getInt(1) }.single()
        fun unconfirmed(store: Store) = store.query("SELECT unconfirmed FROM story WHERE id = 'st-1'") { it.getInt(1) }.single()
        for ((has, joins) in listOf("bbc.co.uk" to "bbc.com", "bbc.com" to "bbc.co.uk")) for (afterNotYet in listOf(false, true)) {
            migratedStore().use { store ->
                store.article("s1", "Estonia passes pay transparency law", has, "TIER_2", base)
                store.story("st-1", "s1", unconfirmed = true)
                store.article("other", "Estonia's pay law passes", joins, "TIER_2", near)
                if (afterNotYet) {
                    // The lead-up's report is no source, and the act's is the BBC again.
                    store.article("lead", "Estonia to vote on pay law", "c.example", "TIER_2", near)
                    store.passed("c-other", "lead", "other")
                    store.execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) VALUES ('lead', ?, 'GATE')", ago(2))
                } else {
                    store.passed("c-other", "other")
                }
                assertEquals(afterNotYet, StoryJob.actOnly(store, "c-other"))
                StoryAttach.attach(store, "c-other", "st-1", now)
                assertEquals("$has, then $joins; after a not yet: $afterNotYet", listOf(0, 1), listOf(independent(store, "other"), unconfirmed(store)))
                // The control: an outlet the story has no report from confirms it.
                store.article("new", "Estonia's pay law is passed", "b.example", "TIER_2", near)
                store.passed("c-new", "new")
                StoryAttach.attach(store, "c-new", "st-1", now)
                assertEquals(listOf(1, 0), listOf(independent(store, "new"), unconfirmed(store)))
            }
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

    // DEV-29: a join can be taken apart, on the owner's word.

    private fun sourcesOf(store: Store, story: String) =
        store.query("SELECT source_article_id, is_independent FROM story_source WHERE story_id = ? ORDER BY 1", story) { it.getString(1) to it.getInt(2) }

    @Test
    fun aJoinTakenApartGivesTheStoryBackWhatItHad() {
        migratedStore().use { store ->
            // One Tier 2 source: the story is Unconfirmed (§9.4). A cluster with a Tier 1 report joins it and confirms it.
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_2", base)
            store.story("st-1", "s1", unconfirmed = true)
            store.article("n1", "Estonia's parliament approves pay law", "b.example", "TIER_1", near)
            store.passed("c2", "n1")
            StoryAttach.attach(store, "c2", "st-1", now)
            assertEquals(listOf("n1" to 1, "s1" to 1), sourcesOf(store, "st-1"))
            assertEquals(0L, store.long("SELECT unconfirmed FROM story WHERE id = 'st-1'"))

            val later = now.plusSeconds(3600)
            val done = StoryAttach.unjoin(store, "c2", later) as StoryAttach.Unjoined.Done
            assertEquals(listOf("st-1", listOf("n1")), listOf(done.story, done.sources))
            // The story rests on what it rested on before the join, and §9.4's count says so again.
            assertEquals(listOf("s1" to 1), sourcesOf(store, "st-1"))
            assertEquals(listOf(1L, 3L), listOf(store.long("SELECT unconfirmed FROM story WHERE id = 'st-1'"), store.long("SELECT version FROM story WHERE id = 'st-1'")))
            assertEquals(Utc.format(later), store.string("SELECT updated_at FROM story WHERE id = 'st-1'"))
            // The cluster has no story, so the story job takes it up again, and the pair is on record.
            assertNull(store.string("SELECT story_id FROM event_cluster WHERE id = 'c2'"))
            assertEquals(listOf("c2"), StoryJob.waiting(store, config, now))
            assertEquals(
                listOf("c2", "st-1", Utc.format(later), "[\"n1\"]"),
                store.query("SELECT cluster_id, story_id, at, sources FROM story_join_apart") { r -> (1..4).map { r.getString(it) } }.single(),
            )
            // Naming it again does nothing.
            assertEquals(StoryAttach.Unjoined.NotJoined, StoryAttach.unjoin(store, "c2", later))
            assertEquals(3L, store.long("SELECT version FROM story WHERE id = 'st-1'"))
        }
    }

    @Test
    fun aClusterTakenOutOfAStoryIsNeverOfferedItAgain() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("s2", "Estonia passes pay transparency law", "c.example", "TIER_1", near)
            store.story("st-2", "s2")
            store.article("n1", "Estonia's parliament approves pay law", "b.example", "TIER_2", near)
            store.passed("c2", "n1")
            assertEquals(listOf("st-2", "st-1"), StoryAttach.candidates(store, config, "c2", now, extractor).map { it.storyId })
            StoryAttach.attach(store, "c2", "st-1", now)
            assertTrue(StoryAttach.unjoin(store, "c2", now) is StoryAttach.Unjoined.Done)
            // The other story is still offered, and at similarity with a shared name the cluster joins it unasked.
            assertEquals(listOf("st-2"), StoryAttach.candidates(store, config, "c2", now, extractor).map { it.storyId })
            assertEquals(StoryAttach.Decision.Attach("st-2", false), StoryAttach.free(store, config, "c2", now, extractor))
        }
    }

    @Test
    fun whatIsNoJoinOrWouldLeaveAStoryBareIsNotTakenApart() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            store.article("n1", "Estonia's parliament approves pay law", "b.example", "TIER_2", near)
            store.passed("c2", "n1")
            fun why() = (StoryAttach.unjoin(store, "c2", now) as StoryAttach.Unjoined.Refused).why
            // A cluster with no story, and the cluster a story was written from.
            assertEquals(StoryAttach.Unjoined.NotJoined, StoryAttach.unjoin(store, "c2", now))
            assertEquals("the story was written from this cluster, which is no join.", (StoryAttach.unjoin(store, "c-st-1", now) as StoryAttach.Unjoined.Refused).why)
            StoryAttach.attach(store, "c2", "st-1", now)
            // A cluster a re-write made the story rest on.
            store.execute("INSERT INTO story_act (story_id, cluster_id, at) VALUES ('st-1', 'c2', ?)", now)
            assertEquals("the story was re-written from this cluster's reports and rests on them.", why())
            store.execute("DELETE FROM story_act")
            // A cluster a fold brought to the story.
            store.article("s9", "Estonia passes pay transparency law", "d.example", "TIER_1", base)
            store.story("st-9", "s9")
            store.execute(
                "INSERT INTO story_fold (folded_id, into_id, at, headlines, prompt, model, reason, moved) VALUES ('st-9', 'st-1', ?, 0.9, 'prompt.attach.v1', 'm:free', 'r', ?)",
                now, "{\"clusters\":[\"c2\"],\"sources\":[],\"followers\":[]}",
            )
            assertEquals("a fold brought it to this story; take that fold apart (pipeline.story_unfold).", why())
            store.execute("DELETE FROM story_fold")
            // A cluster whose articles are all the story has.
            store.execute("DELETE FROM story_source WHERE story_id = 'st-1' AND source_article_id = 's1'")
            assertEquals("the story has no other source.", why())
            // None of these changed anything.
            assertEquals("st-1", store.string("SELECT story_id FROM event_cluster WHERE id = 'c2'"))
            assertEquals(listOf("n1" to 1), sourcesOf(store, "st-1"))
            assertEquals(listOf(0L, 2L), listOf(store.long("SELECT COUNT(*) FROM story_join_apart"), store.long("SELECT version FROM story WHERE id = 'st-1'")))
        }
    }

    @Test
    fun theStoryJobTakesANamedJoinApartBeforeItSettlesAnything() {
        migratedStore().use { store ->
            store.article("s1", "Estonia passes pay transparency law", "a.example", "TIER_1", base)
            store.story("st-1", "s1")
            // A single Tier 3 report: once it is out of the story it is held for a second source, so no model is asked.
            store.article("n1", "Estonia's parliament approves pay law", "b.example", "TIER_3", near)
            store.passed("c2", "n1")
            StoryAttach.attach(store, "c2", "st-1", now)
            val named = stagingWithTestModels(pipeline = mapOf("story_unjoin" to buildJsonArray { add("c2") }))
            val record = run(store, NoNetwork, named)
            assertEquals(JobStatus.OK, record.status)
            assertEquals(listOf(1L, 0L, 1L), listOf(record.counts["unjoined"], record.counts["attached"], record.counts["corroboration_holds"]))
            assertNull(store.string("SELECT story_id FROM event_cluster WHERE id = 'c2'"))
            assertEquals(listOf("s1" to 1), sourcesOf(store, "st-1"))
            // The next run finds nothing to take apart, and the cluster is not joined to that story again.
            val again = run(store, NoNetwork, named)
            assertNull(again.counts["unjoined"])
            assertNull(store.string("SELECT story_id FROM event_cluster WHERE id = 'c2'"))
            assertEquals(1L, store.long("SELECT COUNT(*) FROM story_join_apart"))
        }
    }

    @Test
    fun theListOfJoinsToTakeApartIsReadStrictly() {
        fun named(v: JsonElement) = stagingWithTestModels(pipeline = mapOf("story_unjoin" to v))
        assertEquals(listOf("c1", "c2"), StoryAttach.toUnjoin(named(buildJsonArray { add("c1"); add("c2"); add("c1") })))
        for (bad in listOf<JsonElement>(JsonPrimitive("c1"), buildJsonArray { add(1) }, buildJsonArray { add(" ") })) {
            val e = assertThrows(ConfigError::class.java) { StoryAttach.toUnjoin(named(bad)) }
            assertEquals("pipeline.story_unjoin must be a list of cluster ids, not $bad.", e.message)
        }
        // A slip stops the story job before it changes anything.
        migratedStore().use { store ->
            assertEquals(JobStatus.FAILED, run(store, NoNetwork, named(JsonPrimitive("c1"))).status)
        }
        // What the real profiles name, so that a change to either is a deliberate one.
        assertEquals(emptyList<String>(), StoryAttach.toUnjoin(ConfigLoader.load("staging")))
        assertEquals(emptyList<String>(), StoryAttach.toUnjoin(ConfigLoader.load("production")))
    }
}

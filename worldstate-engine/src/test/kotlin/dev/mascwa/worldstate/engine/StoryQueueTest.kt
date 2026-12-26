package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

/**
 * How much of its queue the story job takes up in one run (U-14). A run's number of clusters (eight since U-19)
 * are the ones given to the writer; a cluster that is attached, or held as a single source, uses none of them; and the job's own time
 * limit ends a run whatever is left. What costs no request does not wait behind the slow work: the joins are made
 * before it and the single-source holds after it ([StoryAttachTest] holds the test of a run that runs out of time).
 */
class StoryQueueTest : StoryFixtures() {

    // Unit vectors at a cosine of 0.98, which is above the clusterer's own similarity.
    private val base = floatArrayOf(1f, 0f, 0f, 0f)
    private val near = floatArrayOf(0.98f, 0.2f, 0f, 0f)

    /** Gives every article of [cluster] the place [v] among the articles. */
    private fun Store.place(cluster: String, v: FloatArray) = execute(
        "UPDATE source_article SET embedding = ? WHERE id IN (SELECT source_article_id FROM cluster_member WHERE cluster_id = ?)", Embedder.encode(v), cluster,
    )

    private fun withoutAStory(store: Store) = store.query(
        "SELECT id FROM event_cluster WHERE story_id IS NULL AND id NOT IN (SELECT cluster_id FROM review_task WHERE status = 'OPEN') ORDER BY id",
    ) { it.getString(1) }

    // §9.11's urgent path inside an hourly run (PIP-38, EC-10; DEV-33). The queue's own order is the newest article
    // first and then the smaller id, so "z-urgent" is last of three, and the run gives the writer one cluster.
    @Test
    fun aLikelyTectonicClusterWithAStrongSourceIsWrittenFirst() {
        val one = stagingWithTestModels(pipeline = mapOf("stories_per_run" to JsonPrimitive(1)))
        migratedStore().use { store ->
            for (id in listOf("a-plain", "b-plain", "z-urgent")) store.passed(id, "TIER_1", "TIER_2")
            store.execute("UPDATE gate_verdict SET tectonic = 1 WHERE cluster_id = 'z-urgent'")
            assertEquals(listOf("a-plain", "b-plain", "z-urgent"), StoryJob.waiting(store, one, now))
            val first = run(store, network(draft()), one)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals("${first.counts}", listOf(1L, 1L), listOf(first.counts["urgent"], first.counts["written"]))
            assertEquals(listOf("z-urgent"), store.query("SELECT cluster_id FROM story") { it.getString(1) })
            // The others keep their order at the next run, which has no urgent cluster to say so about.
            val second = run(store, network(draft()), one)
            assertEquals(null, second.counts["urgent"])
            assertEquals(listOf("a-plain", "z-urgent"), store.query("SELECT cluster_id FROM story ORDER BY 1") { it.getString(1) })
        }
    }

    // §9.11: "passes with high confidence, from a Tier 1 or primary source, that looks TECTONIC". Each word of it counts,
    // and the strong report has to be a report of the act: not an opinion piece, and not one the gate read as a lead-up.
    @Test
    fun onlyAHighConfidenceTectonicPassWithAStrongReportOfTheActIsUrgent() {
        migratedStore().use { store ->
            val all = listOf("strong", "primary", "medium", "plain", "weak", "opinion", "leadup")
            store.passed("strong", "TIER_1", "TIER_2")
            store.passed("primary", "PRIMARY")
            for (id in listOf("medium", "plain", "opinion")) store.passed(id, "TIER_1")
            store.passed("weak", "TIER_2", "TIER_3")
            store.passed("leadup", "TIER_1", "TIER_2")
            store.execute("UPDATE gate_verdict SET tectonic = 1 WHERE cluster_id != 'plain'")
            store.execute("UPDATE gate_verdict SET confidence = 'MEDIUM' WHERE cluster_id = 'medium'")
            store.execute("UPDATE source_article SET is_opinion = 1 WHERE id = 'opinion-a0'")
            store.execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) VALUES ('leadup-a0', ?, 'GATE')", ago(40))
            assertEquals(listOf("strong", "primary"), StoryJob.urgent(store, all))
            // A later verdict decides: the same cluster read again without the mark is urgent no longer.
            store.execute(
                "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                    "VALUES ('strong', ?, 2, 1, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, ?, 'm:free')",
                ago(5), GateJob.prompt(config).name,
            )
            assertEquals(listOf("primary"), StoryJob.urgent(store, all))
        }
    }

    // Two more passed clusters than a run gives the writer, each with sources enough to publish. The run's number
    // are given to the writer and no more, and nothing is asked about the other two: they are first in line at the
    // next run.
    @Test
    fun aRunGivesTheWriterItsNumberOfClustersAndNoMore() {
        val perRun = StoryJob.perRun(config)
        migratedStore().use { store ->
            val ids = (1..perRun + 2).map { "c%02d".format(it) }
            for (id in ids) store.passed(id, "TIER_1", "TIER_2")
            val net = network(draft())
            val first = run(store, net)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals(
                "the first run: ${first.counts}", listOf(perRun + 2L, perRun.toLong(), perRun.toLong()),
                listOf(first.counts["waiting"], first.counts["written"], first.counts["requests"]),
            )
            assertEquals(perRun, asked(net))
            assertEquals(ids.takeLast(2), withoutAStory(store))
            val second = run(store, net)
            assertEquals("the second run: ${second.counts}", listOf(2L, 2L), listOf(second.counts["waiting"], second.counts["written"]))
            assertEquals(perRun + 2L, store.long("SELECT COUNT(*) FROM story"))
        }
    }

    // Four clusters that are a single Tier 3 source each are first in line, and one more than a run's number
    // behind them have sources enough. The four are held (§9.4) and use none of the run's number: that many are
    // still written in this run. While any five clusters ended a run, such a run wrote one story.
    @Test
    fun aClusterHeldAsASingleSourceUsesNoneOfTheRunsNumber() {
        val perRun = StoryJob.perRun(config)
        migratedStore().use { store ->
            for (n in 1..4) store.passed("a$n", "TIER_3")
            val ids = (1..perRun + 1).map { "b%02d".format(it) }
            for (id in ids) store.passed(id, "TIER_1", "TIER_2")
            val record = run(store, network(draft()))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(
                "counts ${record.counts}", listOf(perRun + 5L, 4L, perRun.toLong()),
                listOf(record.counts["waiting"], record.counts["corroboration_holds"], record.counts["written"]),
            )
            assertEquals(ids.takeLast(1), withoutAStory(store))
            assertEquals(4L, store.long("SELECT COUNT(*) FROM review_task WHERE kind = 'CORROBORATION' AND status = 'OPEN'"))
        }
    }

    // U-19: the owner raised the clusters a run gives the writer from five to eight, in the file both profiles
    // share. Unset, a run gives five. Anything that is not a whole number from 1 to 20 is refused when the
    // configuration is read, which is before a run starts.
    @Test
    fun theRunsNumberOfClustersIsTheOwnersAndIsReadStrictly() {
        assertEquals(listOf(8, 8), listOf("staging", "production").map { StoryJob.perRun(ConfigLoader.load(it)) })
        assertEquals(20, StoryJob.perRun(stagingWithTestModels(pipeline = mapOf("stories_per_run" to JsonPrimitive(20)))))
        for (bad in listOf(JsonPrimitive(0), JsonPrimitive(21), JsonPrimitive(-8), JsonPrimitive(8.5), JsonPrimitive("8"), JsonPrimitive(true))) {
            assertThrows(bad.toString(), ConfigError::class.java) { stagingWithTestModels(pipeline = mapOf("stories_per_run" to bad)) }
        }
        val owner = Json.parseToJsonElement(ConfigLoader.resource("owner.json")!!).jsonObject
        val unset = JsonObject(owner + ("pipeline" to JsonObject(owner.getValue("pipeline").jsonObject - "stories_per_run")))
        assertEquals(StoryJob.PER_RUN, StoryJob.perRun(ConfigLoader.load("staging", layers("owner.json" to unset.toString()))))
        assertEquals(5, StoryJob.PER_RUN)
    }

    // The job has the minutes the owner's file gives it: 25 (U-18). Here every answer of the writer takes seven. The
    // fourth story is begun at twenty-one minutes and finished, and nothing is begun after twenty-five. With the
    // twelve minutes the job had before, the second story is begun at seven and no third.
    @Test
    fun theTimeLimitEndsARunWhateverIsLeft() {
        fun slow() = FakeTransport { call ->
            when {
                call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                call.url == ModelClient.CHAT_URL -> { clock.instant = clock.instant.plus(Duration.ofMinutes(7)); completion(draft()) }
                call.url.contains("wire.example") -> page(text)
                else -> HttpAnswer(404)
            }
        }
        val twelve = stagingWithTestModels(pipeline = mapOf("story_minutes" to JsonPrimitive(12)))
        for ((given, minutes, written, left) in listOf(
            listOf(config, 25L, 4L, listOf("c5")),
            listOf(twelve, 12L, 2L, listOf("c3", "c4", "c5")),
        )) {
            clock.instant = now
            migratedStore().use { store ->
                for (n in 1..5) store.passed("c$n", "TIER_1", "TIER_2")
                val record = run(store, slow(), given as EffectiveConfig)
                assertEquals(record.error, JobStatus.OK, record.status)
                assertEquals("counts ${record.counts}", listOf(minutes, written), listOf(record.counts["minutes"], record.counts["written"]))
                assertEquals(left, withoutAStory(store))
            }
        }
    }

    // U-18: the owner gave the story job 25 minutes a run, in the file both profiles share. Unset, the job has the
    // twelve it had. Anything that is not a whole number of minutes from 1 to 45 is refused when the configuration
    // is read, which is before a run starts.
    @Test
    fun theJobsMinutesAreTheOwnersAndAreReadStrictly() {
        assertEquals(listOf(25L, 25L), listOf("staging", "production").map { StoryJob.timeout(ConfigLoader.load(it)).toMinutes() })
        assertEquals(Duration.ofMinutes(45), StoryJob.timeout(stagingWithTestModels(pipeline = mapOf("story_minutes" to JsonPrimitive(45)))))
        for (bad in listOf(JsonPrimitive(0), JsonPrimitive(46), JsonPrimitive(-25), JsonPrimitive(25.5), JsonPrimitive("25"), JsonPrimitive(true))) {
            assertThrows(bad.toString(), ConfigError::class.java) { stagingWithTestModels(pipeline = mapOf("story_minutes" to bad)) }
        }
        val owner = Json.parseToJsonElement(ConfigLoader.resource("owner.json")!!).jsonObject
        val unset = JsonObject(owner + ("pipeline" to JsonObject(owner.getValue("pipeline").jsonObject - "story_minutes")))
        assertEquals(StoryJob.TIMEOUT, StoryJob.timeout(ConfigLoader.load("staging", layers("owner.json" to unset.toString()))))
        assertEquals(Duration.ofMinutes(12), StoryJob.TIMEOUT)
    }

    // The job's record says how many minutes the run gave it, so a run can be read against the limit it ran under.
    // It is what the run gave and not what the file says; and a real clock has moved on a little by the time the job
    // reads it, which must not turn 25 minutes into 24.
    @Test
    fun theRecordSaysTheMinutesTheRunGaveTheJob() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val record = JobRunner(store, config, clock, null).run(StoryJob.NAME, Duration.ofMinutes(9), job(network(draft())))
            assertEquals("counts ${record.counts}", listOf(9L, 1L), listOf(record.counts["minutes"], record.counts["written"]))
        }
        clock.instant = now
        clock.tick = Duration.ofSeconds(1)
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val record = run(store, network(draft()))
            assertEquals("counts ${record.counts}", listOf(25L, 1L), listOf(record.counts["minutes"], record.counts["written"]))
        }
    }

    // The joins are made before the re-writes are counted. Here a story written before the act stands, and the
    // reports of the act wait in a cluster at similarity. They join it and the story is re-written in this run.
    // Counted first, the re-write would wait for the next run, with the old headline on the ticker until then.
    @Test
    fun reportsOfTheActThatJoinAStoryHaveItRewrittenInTheSameRun() {
        migratedStore().use { store ->
            val story = store.leadUpStory()
            store.passed("act", "TIER_1", "TIER_2")
            store.place("lead", base)
            store.place("act", near)
            assertEquals(leadHeadline, store.string("SELECT headline FROM story WHERE id = ?", story))
            val record = run(store, network(draft()))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(
                "counts ${record.counts}", listOf(1L, 1L, 1L, 1L, 0L),
                listOf("waiting", "attached", "rewrites_due", "rewritten", "still_waiting").map { record.counts[it] },
            )
            assertEquals("Estonia passes pay transparency law for large employers", store.string("SELECT headline FROM story WHERE id = ?", story))
        }
    }

    // The single sources are held after the slow work, not before it. Here a lone Tier 3 report of an event stands
    // behind a cluster with sources enough for a story. The story is written, and the report joins it at
    // similarity. Held before the story existed, it would not have joined: a held cluster is taken up again only
    // when it grows.
    @Test
    fun aLoneReportJoinsAStoryWrittenInTheSameRun() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            store.passed("c2", "TIER_3")
            store.place("c1", base)
            store.place("c2", near)
            assertEquals(listOf("c1", "c2"), StoryJob.waiting(store, config, now))
            val record = run(store, network(draft()))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(
                "counts ${record.counts}", listOf(2L, 1L, 1L, 0L, 0L),
                listOf("waiting", "written", "attached", "corroboration_holds", "still_waiting").map { record.counts[it] },
            )
            assertEquals(StoryJob.storyId("c1"), store.string("SELECT story_id FROM event_cluster WHERE id = 'c2'"))
            assertEquals(3L, store.long("SELECT COUNT(*) FROM story_source WHERE story_id = ?", StoryJob.storyId("c1")))
        }
    }

    // The last pass reads a cluster as the loop does: where the gate has recorded some of its articles as reports
    // of the lead-up, only the others report the act (U-13). Here two Tier 2 outlets reported the lead-up and one
    // Tier 3 outlet the act, and the cluster stands behind the run's number given to the writer. It is held as a single
    // source, as it would be in its turn.
    @Test
    fun theLastPassCountsOnlyTheReportsOfTheAct() {
        migratedStore().use { store ->
            val perRun = StoryJob.perRun(config)
            for (n in 1..perRun) store.passed("c%02d".format(n), "TIER_1", "TIER_2")
            store.passed("z", "TIER_2", "TIER_2", "TIER_3")
            for (a in listOf("z-a0", "z-a1")) store.execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) VALUES (?, ?, 'GATE')", a, ago(100))
            assertTrue(StoryJob.actOnly(store, "z"))
            val record = run(store, network(draft()))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(
                "counts ${record.counts}", listOf(perRun + 1L, perRun.toLong(), 1L, 0L),
                listOf("waiting", "written", "corroboration_holds", "still_waiting").map { record.counts[it] },
            )
            assertEquals(listOf("z"), store.query("SELECT cluster_id FROM review_task WHERE kind = 'CORROBORATION' AND status = 'OPEN'") { it.getString(1) })
        }
    }
}

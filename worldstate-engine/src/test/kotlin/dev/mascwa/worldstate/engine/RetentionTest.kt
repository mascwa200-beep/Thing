package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

// 12.4 `retention_cleanup` and 12.7: what is kept, for how long, and how often the job runs.
class RetentionTest {
    private val clock = MutableClock(Instant.parse("2026-12-12T10:00:00Z"))
    private val config = ConfigLoader.load("staging")

    private fun cleanup(store: Store) = JobRunner(store, config, clock, null).run(RetentionCleanup.NAME, RetentionCleanup.TIMEOUT, RetentionCleanup())

    private fun ids(store: Store, table: String) = store.query("SELECT id FROM $table ORDER BY id") { it.getString(1) }

    @Test
    fun articlesGoAFortnightAfterTheyWereFetchedUnlessAStoryUsesThem() {
        migratedStore().use { store ->
            // Fetched 15 days ago: one in a cluster no story uses, one in a story's cluster, one alone.
            store.insertArticle("old-clustered", "Ceasefire talks resume", "reuters.com", "2026-11-27T09:00:00Z")
            store.insertArticle("old-story", "Ceasefire signed", "apnews.com", "2026-11-27T09:00:00Z")
            store.insertArticle("old-alone", "Flood warning issued", "bbc.co.uk", "2026-11-27T09:00:00Z")
            // Published long ago but fetched 13 days ago: age is counted from the fetch.
            store.insertArticle("recent", "Ceasefire holds", "cnn.com", "2026-10-01T09:00:00Z", fetched = "2026-11-29T09:00:00Z")
            store.insertCluster("c-plain", "2026-11-27T09:00:00Z", "2026-11-27T09:00:00Z")
            store.insertMember("c-plain", "old-clustered", "SEED", "2026-11-27T10:00:00Z")
            store.insertCluster("c-story", "2026-11-27T09:00:00Z", "2026-11-27T09:00:00Z", story = "story-1")
            store.insertMember("c-story", "old-story", "SEED", "2026-11-27T10:00:00Z")
            store.insertCluster("c-story-bare", "2026-11-20T09:00:00Z", "2026-11-20T09:00:00Z", story = "story-2")
            store.insertCluster("c-recent", "2026-10-01T09:00:00Z", "2026-10-01T09:00:00Z")
            store.insertMember("c-recent", "recent", "SEED", "2026-11-29T10:00:00Z")
            // V12 (DEV-20): an article's record as a report of a lead-up goes with the article, and stays with one that stays.
            for (a in listOf("old-clustered", "old-story")) {
                store.execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) VALUES (?, '2026-11-27T12:00:00Z', 'GATE')", a)
            }

            val record = cleanup(store)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(listOf("old-story"), store.query("SELECT source_article_id FROM lead_up_report") { it.getString(1) })
            assertEquals(
                mapOf(
                    "articles" to 2L, "clusters" to 1L, "job_runs" to 0L, "source_fetches" to 0L, "review_tasks" to 0L,
                    "gate_verdicts" to 0L, "model_calls" to 0L, "cluster_pairs" to 0L, "cluster_merges" to 0L, "notes_scrubbed" to 0L,
                ),
                record.counts,
            )
            assertEquals(listOf("old-story", "recent"), ids(store, "source_article"))
            assertEquals(listOf("c-recent", "c-story", "c-story-bare"), ids(store, "event_cluster"))
            assertEquals(2L, store.long("SELECT COUNT(*) FROM cluster_member"))
        }
    }

    @Test
    fun aClusterKeepsItsNewerArticlesWhenItsOldOnesGo() {
        migratedStore().use { store ->
            store.insertArticle("first", "Strike begins", "reuters.com", "2026-11-26T09:00:00Z")
            store.insertArticle("later", "Strike enters third week", "bbc.co.uk", "2026-12-11T09:00:00Z")
            store.insertCluster("c", "2026-11-26T09:00:00Z", "2026-12-11T09:00:00Z")
            store.insertMember("c", "first", "SEED", "2026-11-26T10:00:00Z")
            store.insertMember("c", "later", "SIMILAR", "2026-12-11T10:00:00Z", similarity = 0.84)
            cleanup(store)
            assertEquals(listOf("later"), ids(store, "source_article"))
            assertEquals(listOf("c"), ids(store, "event_cluster"))
        }
    }

    @Test
    fun jobRunsAreKeptForNinetyDays() {
        migratedStore().use { store ->
            for ((id, started) in listOf("j-91" to "2026-09-12T09:00:00Z", "j-89" to "2026-09-14T09:00:00Z")) {
                store.execute("INSERT INTO job_run (id, job, started_at, finished_at, status) VALUES (?, 'cluster', ?, ?, 'OK')", id, started, started)
            }
            val record = cleanup(store)
            assertEquals(1L, record.counts["job_runs"])
            assertEquals(listOf("j-89"), store.query("SELECT id FROM job_run WHERE job = 'cluster'") { it.getString(1) })
        }
    }

    // The file is carried by every run, so what a cleanup frees is given back rather than kept inside it.
    // Until 2026-12-19 a provider's refusal was kept with the account it named. The clean-up takes it out of the
    // notes already stored, once, and the file is rebuilt so that the old text is not left in it.
    @Test
    fun storedNotesLoseTheAccountTheyNamed() {
        migratedStore().use { store ->
            val account = listOf("user_", "3Fx9Qa", "Zk81Lm", "P0tYv2", "Gh7").joinToString("")
            fun call(id: Int, note: String?) = store.execute(
                "INSERT INTO model_call (id, at, job, prompt, model, http_status, outcome, cost_usd, note) VALUES (?, '2026-12-12T09:00:00Z', 'story', 'prompt.story.v3', 'm:free', 400, 'REFUSED', 0, ?)",
                id, note,
            )
            call(1, "{\"error\":{\"message\":\"Provider returned error\"},\"user_id\":\"$account\"}")
            call(2, "{\"error\":{\"message\":\"No endpoints found.\"},\"user_id\":\"${account.take(12)}…")
            call(3, "OpenRouter did not answer (HttpTimeoutException): the user closed nothing.")
            call(4, null)
            assertEquals(2L, cleanup(store).counts["notes_scrubbed"])
            val notes = store.query("SELECT note FROM model_call ORDER BY id") { it.getString(1) }
            assertEquals(
                listOf(
                    "{\"error\":{\"message\":\"Provider returned error\"},\"user_id\":\"[removed]\"}",
                    "{\"error\":{\"message\":\"No endpoints found.\"},\"user_id\":\"[removed]",
                    "OpenRouter did not answer (HttpTimeoutException): the user closed nothing.",
                    null,
                ),
                notes,
            )
            assertEquals(0L, store.long("PRAGMA freelist_count"))
            assertEquals("a second run finds nothing to do", 0L, cleanup(store).counts["notes_scrubbed"])
        }
    }

    @Test
    fun theFileGivesBackWhatTheCleanupFreed() {
        migratedStore().use { store ->
            store.transaction {
                for (i in 1..300) store.insertArticle("a$i", "Headline $i " + "x".repeat(400), "example.com", "2026-11-01T09:00:00Z")
            }
            cleanup(store)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM source_article"))
            assertEquals(0L, store.long("PRAGMA freelist_count"))
        }
    }

    @Test
    fun fetchRecordsGoWithTheirArticles() {
        migratedStore().use { store ->
            store.insertArticle("kept", "Ceasefire holds", "cnn.com", "2026-12-11T09:00:00Z")
            for (id in listOf("kept", "gone")) {
                store.execute("INSERT INTO source_fetch (article_id, fetched_at, outcome, words) VALUES (?, '2026-12-11T10:00:00Z', 'NO_TEXT', 0)", id)
            }
            val record = cleanup(store)
            assertEquals(1L, record.counts["source_fetches"])
            assertEquals(listOf("kept"), store.query("SELECT article_id FROM source_fetch") { it.getString(1) })
        }
    }

    @Test
    fun reviewTasksGoWithTheirClusters() {
        migratedStore().use { store ->
            store.insertArticle("a1", "Ceasefire holds", "cnn.com", "2026-12-11T09:00:00Z")
            store.insertCluster("kept", "2026-12-11T09:00:00Z", "2026-12-11T09:00:00Z")
            store.insertMember("kept", "a1", "SEED", "2026-12-11T10:00:00Z")
            for (cluster in listOf("kept", "gone")) {
                store.execute("INSERT INTO review_task (kind, cluster_id, members, created_at, reason) VALUES ('CORROBORATION', ?, 1, '2026-12-11T11:00:00Z', 'r')", cluster)
                // V11 (DEV-19): a hold for form alone carries a mark, which references its task. Foreign keys are on,
                // so the mark has to go before the task does.
                store.execute("INSERT INTO review_form (task_id) VALUES (last_insert_rowid())")
            }
            val record = cleanup(store)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(1L, record.counts["review_tasks"])
            assertEquals(listOf("kept"), store.query("SELECT cluster_id FROM review_task") { it.getString(1) })
            assertEquals(
                "no mark outlives its task",
                listOf("kept"),
                store.query("SELECT t.cluster_id FROM review_form f JOIN review_task t ON t.id = f.task_id") { it.getString(1) },
            )
            assertEquals(1L, store.long("SELECT COUNT(*) FROM review_form"))
        }
    }

    // A cluster the clean-up removes takes its gate verdicts with it; a kept cluster keeps them.
    @Test
    fun gateVerdictsGoWithTheirClusters() {
        migratedStore().use { store ->
            store.insertArticle("a1", "Ceasefire holds", "cnn.com", "2026-12-11T09:00:00Z")
            store.insertCluster("kept", "2026-12-11T09:00:00Z", "2026-12-11T09:00:00Z")
            store.insertMember("kept", "a1", "SEED", "2026-12-11T10:00:00Z")
            store.insertCluster("empty", "2026-12-11T09:00:00Z", "2026-12-11T09:00:00Z")
            for (cluster in listOf("kept", "empty")) {
                store.execute(
                    """
                    INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model)
                    VALUES (?, '2026-12-11T11:00:00Z', 1, 0, 'LOW', 'r', 'TECH_AI', 0, 0, 'prompt.gate.v1', 'm:free')
                    """,
                    cluster,
                )
            }
            // U-10's kinds (V8) sit beside their verdicts, and go with them.
            store.execute("INSERT INTO gate_kind (verdict_id, kind) SELECT id, 'NEW_NORMAL' FROM gate_verdict")
            // So do U-11's not-yet marks (V9).
            store.execute("INSERT INTO gate_not_yet (verdict_id) SELECT id FROM gate_verdict")
            val record = cleanup(store)
            assertEquals(1L, record.counts["gate_verdicts"])
            assertEquals(listOf("kept"), store.query("SELECT cluster_id FROM gate_verdict") { it.getString(1) })
            assertEquals(
                listOf("kept"),
                store.query("SELECT g.cluster_id FROM gate_kind k JOIN gate_verdict g ON g.id = k.verdict_id") { it.getString(1) },
            )
            assertEquals("no kind outlives its verdict", 1L, store.long("SELECT COUNT(*) FROM gate_kind"))
            assertEquals(
                "no mark outlives its verdict",
                listOf("kept"),
                store.query("SELECT g.cluster_id FROM gate_not_yet n JOIN gate_verdict g ON g.id = n.verdict_id") { it.getString(1) },
            )
            assertEquals(1L, store.long("SELECT COUNT(*) FROM gate_not_yet"))
        }
    }

    // DEV-15: a pair of clusters is worth keeping only while both exist, and the log of merges as long as job logs.
    @Test
    fun mergePairsGoWithTheirClustersAndTheMergeLogAfterNinetyDays() {
        migratedStore().use { store ->
            store.insertArticle("a1", "t", "a.example", "2026-12-11T10:00:00Z")
            store.insertCluster("kept", "2026-12-11T10:00:00Z", "2026-12-11T10:00:00Z")
            store.insertMember("kept", "a1", "SEED", "2026-12-11T10:00:00Z")
            store.insertCluster("also", "2026-12-11T10:00:00Z", "2026-12-11T10:00:00Z")
            store.insertArticle("a2", "t2", "b.example", "2026-12-11T10:00:00Z")
            store.insertMember("also", "a2", "SEED", "2026-12-11T10:00:00Z")
            store.insertCluster("empty", "2026-12-11T09:00:00Z", "2026-12-11T09:00:00Z")
            fun pair(a: String, b: String) = store.execute(
                "INSERT INTO cluster_pair (a_id, b_id, proposer, similarity, a_article, b_article, found_at) VALUES (?, ?, ?, 0.7, 'x', 'y', '2026-12-11T10:00:00Z')", a, b, a,
            )
            pair("also", "kept"); pair("empty", "kept")
            store.execute("INSERT INTO cluster_search (cluster_id, version) VALUES ('empty', 1), ('kept', 1)")
            for (at in listOf("2026-09-13T09:59:59Z", "2026-09-13T10:00:00Z", "2026-12-11T10:00:00Z")) {
                store.execute(
                    """
                    INSERT INTO cluster_merge (absorbed_id, survivor_id, at, similarity, members, absorbed_first_seen_at, absorbed_last_seen_at, prompt, model, reason)
                    VALUES ('gone', 'kept', ?, 0.9, 2, ?, ?, 'prompt.merge.v1', 'm:free', 'One event.')
                    """,
                    at, at, at,
                )
                store.execute("INSERT INTO cluster_merge_member (merge_id, source_article_id, moved, was_independent) VALUES (last_insert_rowid(), 'a1', 1, 1)")
            }
            val record = cleanup(store)
            assertEquals(1L, record.counts["cluster_pairs"])
            assertEquals(listOf("also" to "kept"), store.query("SELECT a_id, b_id FROM cluster_pair") { it.getString(1) to it.getString(2) })
            assertEquals("a search row goes with its cluster", listOf("kept"), store.query("SELECT cluster_id FROM cluster_search") { it.getString(1) })
            assertEquals(1L, record.counts["cluster_merges"])
            assertEquals(2L, store.long("SELECT COUNT(*) FROM cluster_merge"))
            assertEquals("each merge's list of articles goes with it", 2L, store.long("SELECT COUNT(*) FROM cluster_merge_member"))
        }
    }

    // Model requests are kept five weeks (35 days to the second), so a month of free-tier use can be read back.
    @Test
    fun modelRequestsGoAfterFiveWeeks() {
        migratedStore().use { store ->
            for ((id, at) in listOf(1L to "2026-11-07T09:59:59Z", 2L to "2026-11-07T10:00:00Z", 3L to "2026-12-12T09:00:00Z")) {
                store.execute(
                    "INSERT INTO model_call (id, at, job, prompt, model, outcome) VALUES (?, ?, 'gate', 'prompt.gate.v1', 'm:free', 'ANSWERED')",
                    id, at,
                )
            }
            val record = cleanup(store)
            assertEquals(1L, record.counts["model_calls"])
            assertEquals(listOf(2L, 3L), store.query("SELECT id FROM model_call ORDER BY id") { it.getLong(1) })
        }
    }

    // Daily, with three retries: each later run of the day is a retry (DEV-03).
    @Test
    fun theCleanupRunsOnceADayWithThreeRetries() {
        migratedStore().use { store ->
            assertTrue(RetentionCleanup.due(store, clock.instant()))
            cleanup(store)
            assertFalse("it ran today", RetentionCleanup.due(store, clock.instant().plus(Duration.ofHours(13))))
            val tomorrow = Instant.parse("2026-12-13T00:05:00Z")
            assertTrue(RetentionCleanup.due(store, tomorrow))
            val runner = JobRunner(store, config, MutableClock(tomorrow), null)
            repeat(3) { runner.run(RetentionCleanup.NAME, RetentionCleanup.TIMEOUT) { error("disk full") } }
            assertTrue("a fourth try is the third retry", RetentionCleanup.due(store, tomorrow))
            runner.run(RetentionCleanup.NAME, RetentionCleanup.TIMEOUT) { error("disk full") }
            assertFalse("three retries are spent", RetentionCleanup.due(store, tomorrow))
        }
    }
}

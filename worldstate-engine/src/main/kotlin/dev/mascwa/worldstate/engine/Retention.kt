package dev.mascwa.worldstate.engine

import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * `retention_cleanup` (12.4: daily, no model, 15 minutes, 3 retries), keeping what 12.7 keeps.
 *
 * - **Articles** are deleted [retention days][EffectiveConfig] after they were fetched
 *   (`pipeline.retention_days`), unless a story uses them: 12.7 keeps stories, their sources with them,
 *   and not every candidate. A story uses an article through its event cluster (`event_cluster.story_id`,
 *   DEV-06). Deleting an article takes its cluster membership with it.
 * - **Clusters** left with no article and no story are deleted.
 * - **Job runs** are deleted after 90 days (12.7: "Job logs, 90 days").
 *
 * Fetched article text has a 72-hour limit in 12.7; World State never stores it (F-02), so there is
 * nothing here for it.
 *
 * The file is what every run downloads and uploads, and SQLite keeps deleted pages inside it, so the job
 * ends with `VACUUM` whenever it deleted anything.
 */
class RetentionCleanup : Job {
    override fun run(context: JobContext): JobResult {
        val store = context.store
        val now = context.now()
        val days = context.config.double("pipeline", "retention_days")
        require(days >= 1) { "pipeline.retention_days must be at least 1, not $days" }
        val articlesBefore = now.minus(Duration.ofSeconds((days * 86_400).toLong()))
        val runsBefore = now.minus(JOB_LOG_RETENTION)
        val counts = store.transaction {
            sortedMapOf(
                "articles" to store.execute(
                    """
                    DELETE FROM source_article WHERE fetched_at < ? AND id NOT IN (
                      SELECT m.source_article_id FROM cluster_member m JOIN event_cluster c ON c.id = m.cluster_id
                      WHERE c.story_id IS NOT NULL
                    )
                    """,
                    articlesBefore,
                ).toLong(),
                "clusters" to store.execute(
                    "DELETE FROM event_cluster WHERE story_id IS NULL AND id NOT IN (SELECT cluster_id FROM cluster_member)",
                ).toLong(),
                "job_runs" to store.execute(
                    "DELETE FROM job_run WHERE started_at < ? AND status <> 'RUNNING'",
                    runsBefore,
                ).toLong(),
                // An article the clean-up removed takes its fetch records with it.
                "source_fetches" to store.execute(
                    "DELETE FROM source_fetch WHERE article_id NOT IN (SELECT id FROM source_article)",
                ).toLong(),
                // A cluster the clean-up removed takes its review tasks with it, and each task its mark of a hold for
                // form alone (V11), which goes first because it references the task and foreign keys are on.
                "review_tasks" to run {
                    store.execute("DELETE FROM review_form WHERE task_id IN (SELECT id FROM review_task WHERE cluster_id NOT IN (SELECT id FROM event_cluster))")
                    store.execute("DELETE FROM review_task WHERE cluster_id NOT IN (SELECT id FROM event_cluster)").toLong()
                },
                // A cluster the clean-up removed takes its gate verdicts with it, and each verdict its consequence
                // kind (V8) and its not-yet mark (V9). Those go first, because each one references its verdict and
                // foreign keys are on.
                "gate_verdicts" to run {
                    val gone = "SELECT id FROM gate_verdict WHERE cluster_id NOT IN (SELECT id FROM event_cluster)"
                    store.execute("DELETE FROM gate_kind WHERE verdict_id IN ($gone)")
                    store.execute("DELETE FROM gate_not_yet WHERE verdict_id IN ($gone)")
                    store.execute("DELETE FROM gate_verdict WHERE cluster_id NOT IN (SELECT id FROM event_cluster)").toLong()
                },
                "model_calls" to store.execute(
                    "DELETE FROM model_call WHERE at < ?",
                    now.minus(MODEL_LOG_RETENTION),
                ).toLong(),
                // A cluster the clean-up removed takes the merge's pairs with it (V10); its search row goes by
                // itself, with the cluster. The log of merges is kept as long as the job logs are, and each
                // merge's list of articles goes with it.
                "cluster_pairs" to store.execute(
                    "DELETE FROM cluster_pair WHERE a_id NOT IN (SELECT id FROM event_cluster) OR b_id NOT IN (SELECT id FROM event_cluster)",
                ).toLong(),
                "cluster_merges" to store.execute("DELETE FROM cluster_merge WHERE at < ?", runsBefore).toLong(),
                // Until 2026-12-19 a provider's refusal was kept with the account it named (withoutAccountIds).
                // Notes written since are stored without it; these are the ones stored before. The VACUUM below
                // then takes the old text out of the file as well.
                "notes_scrubbed" to scrubNotes(store),
            )
        }
        if (counts.values.any { it > 0 }) store.execute("VACUUM")
        return JobResult(counts)
    }

    companion object {
        const val NAME = "retention_cleanup"

        /**
         * Takes the account a provider's refusal named out of the notes already stored, and says how many it changed.
         * A run does this at its start as well as here, since the state file is published: the first run that finds
         * such a note cleans it, whatever the hour. The caller holds the transaction and rebuilds the file.
         */
        fun scrubNotes(store: Store): Long =
            store.query("SELECT id, note FROM model_call WHERE note LIKE '%user%'") { it.getLong(1) to it.getString(2) }
                .count { (id, note) ->
                    val clean = withoutAccountIds(note)
                    clean != note && store.execute("UPDATE model_call SET note = ? WHERE id = ?", clean, id) > 0
                }.toLong()

        /** Model requests are kept five weeks: long enough to read a month of free-tier use back. */
        val MODEL_LOG_RETENTION: Duration = Duration.ofDays(35)

        /** 12.4. */
        val TIMEOUT: Duration = Duration.ofMinutes(15)

        /** 12.7: job logs are kept for 90 days. */
        val JOB_LOG_RETENTION: Duration = Duration.ofDays(90)

        /** 12.4: three retries after the first try. Each later run of the day is one (DEV-03). */
        const val RETRIES = 3

        /**
         * Whether the cleanup is still to run today (UTC): it has not succeeded since midnight, and its
         * failures since midnight have not used up the first try and its [RETRIES].
         */
        fun due(store: Store, now: Instant): Boolean {
            val midnight = now.truncatedTo(ChronoUnit.DAYS)
            fun runs(status: JobStatus) = store.long(
                "SELECT COUNT(*) FROM job_run WHERE job = ? AND status = ? AND started_at >= ?",
                NAME, status.name, midnight,
            )
            return runs(JobStatus.OK) == 0L && runs(JobStatus.FAILED) <= RETRIES
        }
    }
}

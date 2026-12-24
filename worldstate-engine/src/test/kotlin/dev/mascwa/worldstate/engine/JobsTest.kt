package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class JobsTest {
    private val clock = MutableClock(Instant.parse("2026-12-12T10:00:00Z"))
    private val config = ConfigLoader.load("staging")

    @Test
    fun aRunIsRecordedWithItsCountsTimesAndRun() {
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, runRef = "run-7")
            val record = runner.run("ingest_news", Duration.ofMinutes(5)) {
                clock.advance(Duration.ofSeconds(42))
                JobResult(counts = mapOf("stored" to 12L, "seen" to 30L))
            }
            assertEquals(JobStatus.OK, record.status)
            val row = store.query("SELECT * FROM job_run") {
                listOf(it.getString("job"), it.getString("started_at"), it.getString("finished_at"),
                    it.getString("status"), it.getString("counts"), it.getString("run_ref"))
            }.single()
            assertEquals(
                listOf("ingest_news", "2026-12-12T10:00:00Z", "2026-12-12T10:00:42Z", "OK",
                    """{"seen":30,"stored":12}""", "run-7"),
                row,
            )
        }
    }

    @Test
    fun aJobThatThrowsIsRecordedAsFailedAndTheNextJobStillRuns() {
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, runRef = null)
            val failed = runner.run("ingest_news", Duration.ofMinutes(5)) { error("GDELT answered 503") }
            val next = runner.run("cluster", Duration.ofMinutes(5)) { JobResult(counts = mapOf("clustered" to 3L)) }
            assertEquals(JobStatus.FAILED, failed.status)
            assertTrue(failed.error!!, failed.error!!.startsWith("IllegalStateException: GDELT answered 503"))
            assertEquals(JobStatus.OK, next.status)
            assertEquals(JobStatus.FAILED.name, store.string("SELECT status FROM job_run WHERE job = 'ingest_news'"))
        }
    }

    @Test
    fun aSkippedJobSaysWhyAndIsNotAFailure() {
        migratedStore().use { store ->
            val record = JobRunner(store, config, clock, null)
                .run("ingest_guardian", Duration.ofMinutes(5)) { JobResult(skipped = "GUARDIAN_API_KEY is not set.") }
            assertEquals(JobStatus.SKIPPED, record.status)
            assertEquals("GUARDIAN_API_KEY is not set.", store.string("SELECT error FROM job_run"))
        }
    }

    @Test
    fun aJobLeftRunningByAKilledRunIsMarkedFailedByTheNextRun() {
        migratedStore().use { store ->
            store.execute("INSERT INTO job_run (id, job, started_at, status) VALUES ('old', 'cluster', '2026-12-12T09:00:00Z', 'RUNNING')")
            JobRunner(store, config, clock, null)
            assertEquals(JobStatus.FAILED.name, store.string("SELECT status FROM job_run WHERE id = 'old'"))
            assertTrue(store.string("SELECT error FROM job_run WHERE id = 'old'")!!.contains("ended before the job finished"))
        }
    }

    // 12.8 alerts when a job fails three consecutive runs. A skipped run neither breaks nor extends a streak.
    @Test
    fun consecutiveFailuresCountFromTheNewestRunAndIgnoreSkips() {
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, null)
            fun run(status: JobStatus) {
                clock.advance(Duration.ofHours(1))
                runner.run("ingest_news", Duration.ofMinutes(5)) {
                    when (status) {
                        JobStatus.FAILED -> error("down")
                        JobStatus.SKIPPED -> JobResult(skipped = "nothing to do")
                        else -> JobResult()
                    }
                }
            }
            run(JobStatus.FAILED)
            run(JobStatus.OK)
            run(JobStatus.FAILED)
            run(JobStatus.SKIPPED)
            run(JobStatus.FAILED)
            assertEquals(2, JobRunner.consecutiveFailures(store, "ingest_news"))
            run(JobStatus.FAILED)
            assertEquals(3, JobRunner.consecutiveFailures(store, "ingest_news"))
            run(JobStatus.OK)
            assertEquals(0, JobRunner.consecutiveFailures(store, "ingest_news"))
        }
    }

    @Test
    fun latestGivesOneRunPerJobEvenWhenTwoStartInTheSameSecond() {
        migratedStore().use { store ->
            val runner = JobRunner(store, config, clock, null)
            runner.run("cluster", Duration.ofMinutes(5)) { JobResult(counts = mapOf("n" to 1L)) }
            runner.run("cluster", Duration.ofMinutes(5)) { JobResult(counts = mapOf("n" to 2L)) }
            runner.run("ingest_news", Duration.ofMinutes(5)) { JobResult() }
            val latest = JobRunner.latest(store)
            assertEquals(listOf("cluster", "ingest_news"), latest.map { it.job }.sorted())
            assertEquals(mapOf("n" to 2L), latest.single { it.job == "cluster" }.counts)
        }
    }

    @Test
    fun aJobCanSeeItsDeadline() {
        migratedStore().use { store ->
            var before = true
            var after = false
            JobRunner(store, config, clock, null).run("cluster", Duration.ofMinutes(5)) { ctx ->
                before = ctx.expired()
                clock.advance(Duration.ofMinutes(5))
                after = ctx.expired()
                JobResult()
            }
            assertFalse(before)
            assertTrue(after)
        }
    }

    // ARC-04, G-05: §12.4's limits live in configuration. A job that configuration names runs to that limit; one it
    // does not name keeps the limit it was started with.
    @Test
    fun aJobsLimitIsTheOneConfigurationGivesIt() {
        val seven = ConfigLoader.load("staging", layers("staging.json" to
            """{"environment":"staging","release_tag":"world-state-staging","jobs":{"cluster":{"timeout_minutes":7}}}"""))
        migratedStore().use { store ->
            fun expiredAfter(job: String, minutes: Long): Pair<Boolean, Boolean> {
                var justBefore = true
                var at = false
                JobRunner(store, seven, clock, null).run(job, Duration.ofMinutes(5)) { ctx ->
                    clock.advance(Duration.ofMinutes(minutes).minusSeconds(1))
                    justBefore = ctx.expired()
                    clock.advance(Duration.ofSeconds(1))
                    at = ctx.expired()
                    JobResult()
                }
                return justBefore to at
            }
            assertEquals("named: seven minutes, not the five it was started with", false to true, expiredAfter("cluster", 7))
            assertEquals("not named: the five it was started with", false to true, expiredAfter("embed", 5))
        }
    }

    // The state file is public (F-02), and a job's error is stored in it: a secret is taken out first,
    // as written and as URL-encoded, whether the job failed or skipped.
    @Test
    fun aSecretNeverReachesTheJobLog() {
        migratedStore().use { store ->
            val secret = "k3y with+odd/chars=="
            val encoded = java.net.URLEncoder.encode(secret, Charsets.UTF_8)
            val runner = JobRunner(store, config, clock, null, secrets = listOf(secret, "short"))
            val failed = runner.run("ingest_guardian", Duration.ofMinutes(1)) {
                error("GET https://content.example/search?api-key=$encoded failed; key $secret")
            }
            val skipped = runner.run("ingest_other", Duration.ofMinutes(1)) { JobResult(skipped = "no answer for $secret, a short note") }
            for (text in listOf(failed.error!!, skipped.error!!) + store.query("SELECT error FROM job_run") { it.getString(1) }) {
                assertFalse(text, text.contains(secret) || text.contains(encoded))
                assertTrue(text, text.contains("[redacted]"))
            }
            // Too short to be a key, so ordinary words are left alone.
            assertTrue(skipped.error!!, skipped.error!!.contains("a short note"))
        }
    }
}

package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

enum class JobStatus { RUNNING, OK, FAILED, SKIPPED }

/**
 * What a job reports back. [counts] are the numbers ARC-13 asks for; [skipped] is a sentence saying why
 * the job did nothing, which is a finding rather than a failure (no key, no model, nothing new).
 */
class JobResult(
    val counts: Map<String, Long> = emptyMap(),
    val costUsd: Double = 0.0,
    val skipped: String? = null,
)

/** What a running job may use. [deadline] is the timeout of 12.4: a job checks it between units of work. */
class JobContext(
    val store: Store,
    val config: EffectiveConfig,
    val clock: Clock,
    val deadline: Instant,
    val log: (String) -> Unit,
) {
    fun now(): Instant = Instant.now(clock)
    fun expired(): Boolean = !now().isBefore(deadline)
}

fun interface Job {
    fun run(context: JobContext): JobResult
}

/** One row of `job_run`, as read back. */
data class JobRecord(
    val id: String,
    val job: String,
    val startedAt: String,
    val finishedAt: String?,
    val status: JobStatus,
    val counts: Map<String, Long>,
    val costUsd: Double,
    val error: String?,
)

/**
 * Runs jobs and records every run (ARC-13: counts, timings, failures and cost).
 *
 * A job that throws is recorded as FAILED with its message, and the runner carries on to the next job:
 * one source being down must not stop the others. A retry is simply the next run (DEV-03), which is why
 * every job has to be idempotent (ARC-05).
 */
class JobRunner(
    private val store: Store,
    private val config: EffectiveConfig,
    private val clock: Clock,
    private val runRef: String?,
    /**
     * The run's secret values. Whatever a job reports is stored in `job_run` and carried in the state
     * file, which is public (F-02), so each of these is taken out of it first, raw and URL-encoded.
     * GitHub masks secrets in the run's log, but nothing masks a release asset.
     */
    secrets: Collection<String> = emptyList(),
    private val log: (String) -> Unit = {},
) {
    private val secrets: List<String> = secrets.filter { it.length >= MIN_SECRET }
        .flatMap { listOf(it, java.net.URLEncoder.encode(it, Charsets.UTF_8)) }.distinct().sortedByDescending { it.length }

    init {
        // Only one run touches the state at a time (the workflow's concurrency group), so a row still
        // RUNNING at the start of a run belongs to a run that was killed. Say so rather than leave it
        // looking alive for ever.
        store.execute(
            "UPDATE job_run SET status = 'FAILED', finished_at = ?, " +
                "error = 'The run that started this job ended before the job finished.' WHERE status = 'RUNNING'",
            Utc.format(Instant.now(clock)),
        )
    }

    fun run(name: String, timeout: Duration, job: Job): JobRecord {
        val id = UUID.randomUUID().toString()
        val started = Instant.now(clock)
        store.execute(
            "INSERT INTO job_run (id, job, started_at, status, run_ref) VALUES (?, ?, ?, 'RUNNING', ?)",
            id, name, Utc.format(started), runRef,
        )
        val context = JobContext(store, config, clock, started.plus(JobLimits.of(config, name, timeout)), log)
        val (status, result, error) = try {
            val r = job.run(context)
            Triple(if (r.skipped != null) JobStatus.SKIPPED else JobStatus.OK, r, r.skipped?.let(::scrub))
        } catch (e: Exception) {
            Triple(JobStatus.FAILED, JobResult(), failure(e))
        }
        val finished = Instant.now(clock)
        val counts = result.counts.toSortedMap()
        store.execute(
            "UPDATE job_run SET finished_at = ?, status = ?, counts = ?, cost_usd = ?, error = ? WHERE id = ?",
            Utc.format(finished), status.name, encodeCounts(counts), result.costUsd, error, id,
        )
        log("$name: ${status.name.lowercase()} in ${Duration.between(started, finished).toMillis()} ms" +
            (if (counts.isEmpty()) "" else " " + counts.entries.joinToString(", ") { "${it.key}=${it.value}" }) +
            (error?.let { " — $it" } ?: ""))
        return JobRecord(id, name, Utc.format(started), Utc.format(finished), status, counts, result.costUsd, error)
    }

    private fun failure(e: Exception): String {
        val frame = e.stackTrace.firstOrNull { it.className.startsWith("dev.mascwa.") }
        val where = frame?.let { " (${it.fileName}:${it.lineNumber})" }.orEmpty()
        return excerpt(scrub("${e::class.simpleName}: ${e.message ?: "no message"}$where"), token = null, limit = 400)
    }

    private fun scrub(text: String): String = secrets.fold(text) { s, secret -> s.replace(secret, "[redacted]") }

    companion object {
        /** Shorter than this is no key, and taking it out would take ordinary text out of every message. */
        const val MIN_SECRET = 8

        fun encodeCounts(counts: Map<String, Long>): String =
            JsonObject(counts.mapValues { JsonPrimitive(it.value) }).toString()

        fun decodeCounts(text: String?): Map<String, Long> {
            if (text.isNullOrBlank()) return emptyMap()
            val obj = runCatching { Json.parseToJsonElement(text) as JsonObject }.getOrNull() ?: return emptyMap()
            return obj.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.longOrNull?.let { k to it } }.toMap()
        }

        /** The newest run of every job, newest first. */
        fun latest(store: Store): List<JobRecord> = store.query(
            // rowid breaks a tie between two runs started in the same second: timestamps are whole seconds.
            """
            SELECT * FROM (
              SELECT r.*, ROW_NUMBER() OVER (PARTITION BY job ORDER BY started_at DESC, rowid DESC) AS n
              FROM job_run r
            ) WHERE n = 1 ORDER BY started_at DESC, job
            """,
        ) { record(it) }

        /**
         * How many of [job]'s most recent runs failed in a row. 12.8 alerts at three; a SKIPPED run is
         * neither a failure nor a success, so it neither breaks nor extends the streak.
         */
        fun consecutiveFailures(store: Store, job: String): Int {
            val statuses = store.query(
                "SELECT status FROM job_run WHERE job = ? AND status IN ('OK','FAILED') ORDER BY started_at DESC, rowid DESC LIMIT 50",
                job,
            ) { it.getString(1) }
            return statuses.takeWhile { it == JobStatus.FAILED.name }.size
        }

        private fun record(rs: java.sql.ResultSet) = JobRecord(
            id = rs.getString("id"),
            job = rs.getString("job"),
            startedAt = rs.getString("started_at"),
            finishedAt = rs.getString("finished_at"),
            status = JobStatus.valueOf(rs.getString("status")),
            counts = decodeCounts(rs.getString("counts")),
            costUsd = rs.doubleOrNull("cost_usd") ?: 0.0,
            error = rs.getString("error"),
        )
    }
}

/**
 * §12.4's time limits, from configuration (ARC-04, G-05). Each job is started with the limit it was built and
 * measured for, and `jobs.<job>.timeout_minutes` replaces it. So the owner's file can hold the whole table, and a
 * limit moves without a change of code.
 *
 * The story job is the one exception: its minutes are `pipeline.story_minutes` (U-18), and a second key for the same
 * thing would let the two disagree. Whatever else stands under `jobs` is refused when the configuration is read, as
 * is a value that is not a whole number of minutes in [MINUTES]: a slip must not be ignored in silence, or run a job
 * past the workflow's own two hours.
 */
object JobLimits {
    val MINUTES = 1..45

    /** The jobs a run starts whose limit configuration may set. */
    val JOBS: Set<String> = setOf(
        "ingest_gdelt", "ingest_guardian", TranslatedIngest.NAME, "embed", "cluster", ClusterMergeJob.NAME, GateJob.NAME, StoryFoldJob.NAME,
        GoldenGateJob.NAME, GoldenMergeJob.NAME, GoldenStoryJob.NAME, RetentionCleanup.NAME,
    )

    fun of(config: EffectiveConfig, job: String, builtIn: Duration): Duration {
        val e = config.at("jobs", job, "timeout_minutes") ?: return builtIn
        val minutes = (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in MINUTES }
            ?: throw ConfigError("jobs.$job.timeout_minutes must be a whole number from ${MINUTES.first} to ${MINUTES.last}, not $e.")
        return Duration.ofMinutes(minutes.toLong())
    }

    /** Refuses whatever [of] would never read, and reads every limit once. */
    fun check(config: EffectiveConfig) {
        val jobs = config.at("jobs") ?: return
        val named = jobs as? JsonObject ?: throw ConfigError("jobs must be an object of job names, not $jobs.")
        for ((job, value) in named) {
            if (job == StoryJob.NAME) throw ConfigError("jobs.$job is not read: the story job's minutes are pipeline.story_minutes.")
            if (job !in JOBS) throw ConfigError("jobs.$job names no job. The jobs are ${JOBS.sorted().joinToString(", ")}.")
            val keys = (value as? JsonObject)?.keys ?: throw ConfigError("jobs.$job must be an object, not $value.")
            (keys - "timeout_minutes").firstOrNull()?.let { throw ConfigError("jobs.$job.$it is not read: a job's only setting is timeout_minutes.") }
            of(config, job, Duration.ZERO)
        }
    }
}

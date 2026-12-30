package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.CLUSTERS_NAME
import dev.mascwa.worldstate.payload.PipelineSummary
import dev.mascwa.worldstate.payload.ProbeResult
import dev.mascwa.worldstate.payload.STORIES_NAME
import dev.mascwa.worldstate.payload.Stories
import dev.mascwa.worldstate.payload.TICKER_NAME
import dev.mascwa.worldstate.payload.Ticker
import dev.mascwa.worldstate.payload.Clusters
import dev.mascwa.worldstate.payload.JobSummary
import dev.mascwa.worldstate.payload.PayloadJson
import dev.mascwa.worldstate.payload.SCHEMA_VERSION
import dev.mascwa.worldstate.payload.StateSummary
import java.io.IOException
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    exitProcess(Cli(System.getenv(), JdkTransport(), Clock.systemUTC(), System.out, System.err).run(args))
}

/**
 * The command line. Everything the outside world supplies arrives through the constructor, so a test
 * can run any command against a fake network, a fixed clock and a chosen environment.
 *
 * Exit codes: 0 done; 1 the state file could not be read or saved, or a publish failed part-way; 2 bad
 * arguments or configuration; 3 refused because something the command needs is missing, said in a
 * sentence.
 */
class Cli(
    private val env: Map<String, String>,
    private val http: Transport,
    private val clock: Clock,
    private val out: PrintStream,
    private val err: PrintStream,
    private val sleep: (Long) -> Unit = { Thread.sleep(it) },
) {
    fun run(args: Array<String>): Int {
        val command = args.firstOrNull() ?: return usage()
        val options = parseOptions(args.drop(1)) ?: return usage()
        return try {
            when (command) {
                "health" -> health(options)
                "run" -> runOnce(options)
                "ingest" -> ingest(options)
                "publish" -> publish(options)
                "print-config" -> printConfig(options)
                else -> usage()
            }
        } catch (e: ConfigError) {
            err.println("Configuration: ${e.message}")
            2
        }
    }

    /**
     * One run, as the schedule makes it (PLAN.md "State"): read the state file from the data release,
     * collect and group, clean up once a day, save the state file back, then publish the payloads, the
     * manifest last.
     *
     * The order is the point. The state is saved before anything is published, so a payload never
     * describes work that was not kept: when the save fails, nothing is published, and the next run redoes
     * the work from the state it finds (ARC-05). A source that fails is a finding, recorded in `job_run`
     * and the manifest, not an exit code.
     */
    private fun runOnce(options: Map<String, String>): Int {
        val config = ConfigLoader.load(options["env"] ?: return usage())
        val work = Path.of(options["work"] ?: return usage()).toAbsolutePath()
        val github = github("run") ?: return 3
        // ⚠️ Made here, not assumed: the workflow names `build/run`, which no earlier step creates, and SQLite
        // cannot create a file in a directory that is not there (the first carried-state run, 2026-12-12).
        try {
            Files.createDirectories(work)
        } catch (e: IOException) {
            err.println("State: the work directory $work could not be made (${e::class.simpleName}). Nothing was run or published.")
            return 1
        }
        val db = work.resolve("worldstate.db")
        val carrier = StateCarrier(http, github.token, github.repository, config.stateTag)
        val restored = try {
            carrier.download(db)
        } catch (e: StateError) {
            err.println("State: ${e.message} Nothing was run or published; the next run tries again.")
            return 1
        }
        out.println(
            when (restored) {
                is StateCarrier.Restored.Fresh -> "State: ${config.stateTag} holds no state file, so this run starts a new one."
                is StateCarrier.Restored.From -> "State: read ${restored.asset} (${restored.bytes} bytes) from ${config.stateTag}."
            },
        )
        val collected = try {
            Store.open(db).use { store ->
                Migrations.migrate(store)
                // Notes kept before 2026-12-19 can name the provider's account. The state file is published, so the
                // first run that finds one cleans it and rebuilds the file, without waiting for the daily clean-up.
                val named = store.transaction { RetentionCleanup.scrubNotes(store) }
                if (named > 0) {
                    store.execute("VACUUM")
                    out.println("model notes: $named named an account and were cleaned.")
                }
                val runner = JobRunner(store, config, clock, env["GITHUB_RUN_ID"], secrets()) { out.println(it) }
                val began = Instant.now(clock)
                collect(runner, config)
                if (RetentionCleanup.due(store, Instant.now(clock))) {
                    runner.run(RetentionCleanup.NAME, RetentionCleanup.TIMEOUT, RetentionCleanup())
                } else {
                    out.println("${RetentionCleanup.NAME}: not due; it runs once a day.")
                }
                IngestSummary.lines(store).forEach { out.println(it) }
                ClusterSummary.lines(store).forEach { out.println(it) }
                if (MergeRules.enabled(config)) out.println(ClusterMerge.summary(store, Instant.now(clock)))
                out.println(GateJob.summary(store, config, Instant.now(clock)))
                // The bundled sets are read only where golden sets run: a fault in such a file must never stop a run elsewhere.
                val sets = GoldenGateJob.enabled(config)
                val golden = GoldenGateJob.summaries(store, config, if (sets) GoldenGateJob.load() else emptyList()) +
                    GoldenMergeJob.summaries(store, config, if (sets) GoldenMergeJob.load(config) else emptyList())
                golden.forEach { out.println(GoldenGateJob.line(it)) }
                if (sets) GoldenStoryJob.lines(store, config, StorySet.bundled(StorySet.STORY_V1), StoryWritten.bundled(StorySet.STORY_V1)).forEach { out.println(it) }
                // The run's one time, carried by every payload it publishes (see HealthRun.build).
                val runAt = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS)
                val stories = StoryPayload.stories(store, config, runAt)
                Collected(
                    runAt = runAt,
                    jobs = JobRunner.latest(store).map { record ->
                        JobSummary(
                            name = record.job,
                            status = record.status.name.lowercase(),
                            startedAt = record.startedAt,
                            finishedAt = record.finishedAt,
                            counts = record.counts,
                            note = record.error,
                            failuresInARow = JobRunner.consecutiveFailures(store, record.job),
                        )
                    },
                    clusters = ClusterPayload.build(store, config.environment, runAt),
                    stories = stories,
                    ticker = StoryPayload.ticker(stories, config, runAt),
                    pipeline = StoryPayload.pipeline(store, config, runAt).copy(golden = golden),
                    modelAnswers = ModelAnswers.probe(store, config, began, Instant.now(clock)),
                    schema = Migrations.version(store),
                    articles = store.long("SELECT COUNT(*) FROM source_article"),
                    clusterCount = store.long("SELECT COUNT(*) FROM event_cluster"),
                )
            }
        } catch (e: MigrationError) {
            err.println("State: ${e.message} Nothing was saved or published.")
            return 1
        }
        val commit = env["GITHUB_SHA"]?.takeIf { it.isNotBlank() }
        val saved = try {
            carrier.upload(
                db, ReleasePublisher(http, github.token, github.repository, pause = sleep),
                LocalDate.ofInstant(Instant.now(clock), ZoneOffset.UTC),
                "World State data — ${config.environment}", stateNotes(config, commit), commit,
            )
        } catch (e: StateError) {
            err.println("State: ${e.message} Nothing was published; the next run redoes this run's work.")
            return 1
        }
        out.println(
            "State: saved ${StateCarrier.STATE} (${saved.bytes} bytes) to ${config.stateTag}" +
                (saved.snapshot?.let { ", with the day's snapshot $it" } ?: "") +
                (if (saved.pruned.isEmpty()) "" else "; removed the old snapshots ${saved.pruned.joinToString(", ")}") + ".",
        )
        val state = StateSummary(
            releaseTag = config.stateTag,
            restoredFrom = (restored as? StateCarrier.Restored.From)?.asset,
            schemaVersion = collected.schema,
            articles = collected.articles,
            clusters = collected.clusterCount,
            savedBytes = saved.bytes,
            snapshot = saved.snapshot,
        )
        // What the services say now, and what the run itself found when it asked the models: a run in which none
        // answered gates nothing and writes nothing, and must not read OK (DEV-16).
        val services = HealthRun.probes(http, github.token, env, clock)
        val report = HealthRun(clock, env) { services(it) + listOfNotNull(collected.modelAnswers) }
            .build(config, payloads = listOf(CLUSTERS_NAME, STORIES_NAME, TICKER_NAME), jobs = collected.jobs, state = state,
                generatedAt = collected.runAt, pipeline = collected.pipeline)
        val m = report.manifest
        out.println("World State ${m.environment}: ${m.health}, budget ${m.budget.state}, ${m.models.provider} models.")
        for (p in m.probes) out.println("probe: ${p.outcome.name.lowercase()} ${p.name}: ${p.detail}")
        val files = listOf(
            CLUSTERS_NAME to PayloadJson.encodeToString(Clusters.serializer(), collected.clusters) + "\n",
            STORIES_NAME to PayloadJson.encodeToString(Stories.serializer(), collected.stories) + "\n",
            TICKER_NAME to PayloadJson.encodeToString(Ticker.serializer(), collected.ticker) + "\n",
        ) + report.files
        // Kept on disk as well, so the workflow can show the manifest whatever the publish does.
        for ((name, text) in files) Files.writeString(work.resolve(name), text)
        return publishFiles(config, github, files.map { it.first to it.second.toByteArray() })
    }

    private class Collected(
        val runAt: Instant,
        val jobs: List<JobSummary>,
        val clusters: Clusters,
        val stories: Stories,
        val ticker: Ticker,
        val pipeline: PipelineSummary,
        /** Whether this run's model requests were answered: one more finding for the manifest, or null when none was sent. */
        val modelAnswers: ProbeResult?,
        val schema: Int,
        val articles: Long,
        val clusterCount: Long,
    )

    private fun stateNotes(config: EffectiveConfig, commit: String?) = buildString {
        append("The World State engine's state file for the ${config.environment} environment (DEV-03): one SQLite ")
        append("database, gzipped, saved by every run, with a snapshot from each day's first run kept for ")
        append("${StateCarrier.KEEP} days. Headlines, links and the engine's own numbers only (F-02). Not an app build.\n\n")
        append("Last saved from ${commit?.take(12) ?: "an unknown commit"}")
        env["GITHUB_RUN_NUMBER"]?.let { append(", run $it") }
        append(".")
    }

    /**
     * One round of collection into the state file at `--db` (made and migrated if it is new), then what
     * the file holds. A source that fails is a finding, recorded in `job_run` and said here, not an exit
     * code: the next run is the retry (DEV-03). Nothing is downloaded, saved or published; [runOnce] does that.
     */
    private fun ingest(options: Map<String, String>): Int {
        val config = ConfigLoader.load(options["env"] ?: return usage())
        val db = Path.of(options["db"] ?: return usage()).toAbsolutePath()
        Files.createDirectories(db.parent)
        Store.open(db).use { store ->
            Migrations.migrate(store)
            collect(JobRunner(store, config, clock, env["GITHUB_RUN_ID"], secrets()) { out.println(it) }, config)
            IngestSummary.lines(store).forEach { out.println(it) }
            ClusterSummary.lines(store).forEach { out.println(it) }
        }
        return 0
    }

    /** The collecting half of a run: both sources, then vectors, then clusters. */
    private fun collect(runner: JobRunner, config: EffectiveConfig) {
        runner.run("ingest_gdelt", INGEST_TIMEOUT, GdeltIngest(http, sleep, USER_AGENT))
        runner.run("ingest_guardian", INGEST_TIMEOUT, GuardianIngest(http, env, sleep, USER_AGENT))
        // U-28: sources in other languages, where sources.gdelt.translated is on. Elsewhere it says so and asks nothing.
        runner.run(TranslatedIngest.NAME, TranslatedIngest.TIMEOUT, TranslatedIngest(http, env["OPENROUTER_API_KEY"], sleep, USER_AGENT))
        // The model is downloaded by the workflow (WORLDSTATE_MODEL_DIR); without it the job says so.
        val vectors = Embedder.open(env["WORLDSTATE_MODEL_DIR"]?.takeIf { it.isNotBlank() }?.let { Path.of(it) }).use { embedder ->
            runner.run("embed", STEP_TIMEOUT, EmbedJob(embedder))
            embedder != null
        }
        runner.run("cluster", STEP_TIMEOUT, ClusterJob(vectors))
        // One event, one cluster (U-11 point 6): before the gate, so the gate reads an event once. Only where
        // pipeline.cluster_merge is on; elsewhere it says so and touches nothing.
        runner.run(ClusterMergeJob.NAME, ClusterMergeJob.TIMEOUT, ClusterMergeJob(http, env["OPENROUTER_API_KEY"], sleep))
        // Phase 2: is each settled cluster a world-changing event? Without OPENROUTER_API_KEY it says so.
        runner.run(GateJob.NAME, GateJob.TIMEOUT, GateJob(http, env["OPENROUTER_API_KEY"], sleep))
        // Then each passed cluster's story: fetched, written and verified in this run (DEV-09, DEV-10), for as
        // long as the owner's file gives the job (U-18).
        runner.run(StoryJob.NAME, StoryJob.timeout(config), StoryJob(http, env["OPENROUTER_API_KEY"], sleep) { cfg ->
            Fetcher(http, USER_AGENT, cfg.double("pipeline", "max_words_per_article").toInt())
        })
        // U-49: where pipeline.speaker_repair is on, each story written in this run is put to the judge of who said
        // what, and a sentence it would not give to its speaker is written again before anything is published
        // (DEV-56). It refuses nothing: where it cannot be done the story stands as the writer left it.
        runner.run(SpeakerRepairJob.NAME, SpeakerRepairJob.TIMEOUT, SpeakerRepairJob(http, env["OPENROUTER_API_KEY"], sleep) { cfg ->
            Fetcher(http, USER_AGENT, cfg.double("pipeline", "max_words_per_article").toInt())
        })
        // U-23: two stories the judge calls one event become one, before anything is published. Headlines are
        // compared by the embedding model, which is opened only where stories are folded.
        (if (StoryFold.enabled(config)) Embedder.open(env["WORLDSTATE_MODEL_DIR"]?.takeIf { it.isNotBlank() }?.let { Path.of(it) }) else null).use { embedder ->
            val embed: ((List<String>) -> List<FloatArray>)? = embedder?.let { e -> { texts -> e.embed(texts) } }
            runner.run(StoryFoldJob.NAME, StoryFoldJob.TIMEOUT, StoryFoldJob(http, env["OPENROUTER_API_KEY"], sleep, embed))
        }
        // U-43: a candidate that refuses nothing. Where pipeline.speaker_screen_per_run is set, a few standing stories
        // a run are put to the judge of who said what, and what it says is kept. Elsewhere it says so and asks nothing.
        runner.run(SpeakerScreenJob.NAME, SpeakerScreenJob.TIMEOUT, SpeakerScreenJob(http, env["OPENROUTER_API_KEY"], sleep) { cfg ->
            Fetcher(http, USER_AGENT, cfg.double("pipeline", "max_words_per_article").toInt())
        })
        // DEV-53: where pipeline.speaker_redraft_per_run is set, a story the judge has read is drafted again with the
        // deployed story prompt and the draft is judged, to measure what that prompt changes in who said what. Nothing
        // is published and no story changes. Elsewhere it says so and asks nothing.
        runner.run(SpeakerRedraftJob.NAME, SpeakerRedraftJob.TIMEOUT, SpeakerRedraftJob(http, env["OPENROUTER_API_KEY"], sleep) { cfg ->
            Fetcher(http, USER_AGENT, cfg.double("pipeline", "max_words_per_article").toInt())
        })
        // DEV-59: where pipeline.lines_screen_per_run is set, a few newly written stories a run are put to the reader of
        // every line, and what it says is kept for a reading by hand. No story is changed, held or refused. Elsewhere
        // it says so and asks nothing.
        runner.run(LinesScreenJob.NAME, LinesScreenJob.TIMEOUT, LinesScreenJob(http, env["OPENROUTER_API_KEY"], sleep) { cfg ->
            Fetcher(http, USER_AGENT, cfg.double("pipeline", "max_words_per_article").toInt())
        })
        // DEV-60: where pipeline.lines_mend_trials_per_run is set, the lines the screen has put up in a published story
        // are written again by the writer's model and read once more, and what came of it is kept. No story is
        // changed. Elsewhere it says so and asks nothing.
        runner.run(LinesMendJob.NAME, LinesMendJob.TIMEOUT, LinesMendJob(http, env["OPENROUTER_API_KEY"], sleep) { cfg ->
            Fetcher(http, USER_AGENT, cfg.double("pipeline", "max_words_per_article").toInt())
        })
        // DEV-57: where pipeline.bench_cases_per_run is set, a few cases of the bench of known faults are put to the
        // judges of a story's lines, and what they say is kept. No story is read or changed. Elsewhere it says so and
        // asks nothing.
        runner.run(JudgeBenchJob.NAME, JudgeBenchJob.TIMEOUT, JudgeBenchJob(http, env["OPENROUTER_API_KEY"], sleep) { cfg ->
            Fetcher(http, USER_AGENT, cfg.double("pipeline", "max_words_per_article").toInt())
        })
        // P2.6: the gate's golden set, re-run for each new prompt version or configured model (TST-03), staging only.
        runner.run(GoldenGateJob.NAME, GoldenGateJob.TIMEOUT, GoldenGateJob(http, env["OPENROUTER_API_KEY"], sleep, GoldenGateJob::load))
        // And the merge judge's set, under the same rule and in the same place.
        runner.run(GoldenMergeJob.NAME, GoldenMergeJob.TIMEOUT, GoldenMergeJob(http, env["OPENROUTER_API_KEY"], sleep, GoldenMergeJob::load))
        // And §21.2's story sets, each case put to the deployed story prompt again (TST-03, DEV-39). It starts
        // nothing until the set's labels are fixed.
        runner.run(GoldenStoryJob.NAME, GoldenStoryJob.TIMEOUT, GoldenStoryJob(http, env["OPENROUTER_API_KEY"], sleep) { StorySet.bundled(StorySet.STORY_V1) })
    }

    /** The run's secret values, which [JobRunner] keeps out of everything it stores. */
    private fun secrets(): List<String> = SECRET_NAMES.mapNotNull { env[it]?.takeIf { v -> v.isNotBlank() } }

    private fun health(options: Map<String, String>): Int {
        val config = ConfigLoader.load(options["env"] ?: return usage())
        val dir = Path.of(options["out"] ?: return usage())
        val token = env["GITHUB_TOKEN"]?.takeIf { it.isNotBlank() }
        val report = HealthRun(clock, env, HealthRun.probes(http, token, env, clock)).write(config, dir)
        val m = report.manifest
        out.println("World State ${m.environment}: ${m.health}, budget ${m.budget.state}, ${m.models.provider} models.")
        for (p in m.probes) out.println("  ${p.outcome.name.lowercase().padEnd(11)} ${p.name}: ${p.detail}")
        out.println("Wrote ${report.files.joinToString(", ") { it.first }} to $dir.")
        // A degraded health is a finding, not a failure: the manifest says so, and the run publishes it.
        return 0
    }

    private class GitHub(val token: String, val repository: String)

    /** The workflow's token and repository, or null after saying which is missing. */
    private fun github(command: String): GitHub? {
        val token = env["GITHUB_TOKEN"]?.takeIf { it.isNotBlank() }
        if (token == null) {
            err.println(
                "Refusing to $command: there is no GITHUB_TOKEN in the environment, so nothing could be " +
                    "written to the release. In the workflow it comes from secrets.GITHUB_TOKEN.",
            )
            return null
        }
        val repository = env["GITHUB_REPOSITORY"]?.takeIf { ReleasePublisher.REPOSITORY.matches(it) }
        if (repository == null) {
            err.println(
                "Refusing to $command: GITHUB_REPOSITORY is not set to owner/name, so there is no " +
                    "release to write to. The workflow sets it.",
            )
            return null
        }
        return GitHub(token, repository)
    }

    private fun publish(options: Map<String, String>): Int {
        val config = ConfigLoader.load(options["env"] ?: return usage())
        val dir = Path.of(options["dir"] ?: return usage())
        val github = github("publish") ?: return 3
        val prefix = "v$SCHEMA_VERSION."
        val files = if (Files.isDirectory(dir)) {
            dir.listDirectoryEntries()
                .filter { it.isRegularFile() && it.name.startsWith(prefix) && it.name.endsWith(".json") }
                .sortedBy { it.name }
                .map { it.name to Files.readAllBytes(it) }
        } else {
            emptyList()
        }
        if (files.isEmpty()) {
            err.println("Refusing to publish: $dir holds no $prefix*.json payloads. Run health first.")
            return 3
        }
        return publishFiles(config, github, files)
    }

    private fun publishFiles(config: EffectiveConfig, github: GitHub, files: List<Pair<String, ByteArray>>): Int {
        val commit = env["GITHUB_SHA"]
        val notes = buildString {
            append("World State payloads for the ${config.environment} environment, written by the engine. ")
            append("Read by the app with the owner's token; not an app build.\n\n")
            append("Last published from ${commit?.take(12) ?: "an unknown commit"}")
            env["GITHUB_RUN_NUMBER"]?.let { append(", run $it") }
            append(".")
        }
        val title = "World State — ${config.environment}"
        return try {
            val report = ReleasePublisher(http, github.token, github.repository, pause = sleep).publish(config.releaseTag, title, notes, commit, files)
            out.println(
                "${if (report.created) "Created" else "Updated"} release ${config.releaseTag}: " +
                    report.published.joinToString(", ") + ".",
            )
            0
        } catch (e: PublishError) {
            err.println("Publish failed: ${e.message}")
            1
        }
    }

    private fun printConfig(options: Map<String, String>): Int {
        out.println(ConfigLoader.load(options["env"] ?: return usage()).render())
        return 0
    }

    private fun parseOptions(rest: List<String>): Map<String, String>? {
        val map = linkedMapOf<String, String>()
        var i = 0
        while (i < rest.size) {
            val key = rest[i].removePrefix("--").takeIf { rest[i].startsWith("--") } ?: return null
            val value = rest.getOrNull(i + 1)?.takeIf { !it.startsWith("--") } ?: return null
            map[key] = value
            i += 2
        }
        return map
    }

    private fun usage(): Int {
        err.println(
            """
            Usage:
              worldstate-engine run          --env <staging|production> --work <dir>
              worldstate-engine health       --env <staging|production> --out <dir>
              worldstate-engine ingest       --env <staging|production> --db <file>
              worldstate-engine publish      --env <staging|production> --dir <dir>
              worldstate-engine print-config --env <staging|production>
            """.trimIndent(),
        )
        return 2
    }

    companion object {
        /** The secrets a run may hold. None of them may reach the state file, which is public (F-02). */
        val SECRET_NAMES = listOf("GITHUB_TOKEN", "GUARDIAN_API_KEY", "OPENROUTER_API_KEY")

        /** Sent with every request to a news source. It names no person and no repository. */
        const val USER_AGENT = "world-state-engine/1 (personal, non-commercial)"

        /** 12.4: `ingest_news` may run for five minutes; each source gets its own five. */
        val INGEST_TIMEOUT: Duration = Duration.ofMinutes(5)

        /** 12.4: `cluster` may run for five minutes; embedding is its first half and gets its own five. */
        val STEP_TIMEOUT: Duration = Duration.ofMinutes(5)
    }
}

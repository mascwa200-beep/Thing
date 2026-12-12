package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.SCHEMA_VERSION
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Duration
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
 * Exit codes: 0 done; 1 a publish failed part-way; 2 bad arguments or configuration; 3 refused because
 * something the command needs is missing, said in a sentence.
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
     * One round of collection into the state file at `--db` (made and migrated if it is new), then what
     * the file holds. A source that fails is a finding, recorded in `job_run` and said here, not an exit
     * code: the next run is the retry (DEV-03).
     */
    private fun ingest(options: Map<String, String>): Int {
        val config = ConfigLoader.load(options["env"] ?: return usage())
        val db = Path.of(options["db"] ?: return usage()).toAbsolutePath()
        Files.createDirectories(db.parent)
        Store.open(db).use { store ->
            Migrations.migrate(store)
            val runner = JobRunner(store, config, clock, env["GITHUB_RUN_ID"]) { out.println(it) }
            runner.run("ingest_gdelt", INGEST_TIMEOUT, GdeltIngest(http, sleep, USER_AGENT))
            runner.run("ingest_guardian", INGEST_TIMEOUT, GuardianIngest(http, env, sleep, USER_AGENT))
            // The model is downloaded by the workflow (WORLDSTATE_MODEL_DIR); without it the job says so.
            val vectors = Embedder.open(env["WORLDSTATE_MODEL_DIR"]?.takeIf { it.isNotBlank() }?.let { Path.of(it) }).use { embedder ->
                runner.run("embed", STEP_TIMEOUT, EmbedJob(embedder))
                embedder != null
            }
            runner.run("cluster", STEP_TIMEOUT, ClusterJob(vectors))
            IngestSummary.lines(store).forEach { out.println(it) }
            ClusterSummary.lines(store).forEach { out.println(it) }
        }
        return 0
    }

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

    private fun publish(options: Map<String, String>): Int {
        val config = ConfigLoader.load(options["env"] ?: return usage())
        val dir = Path.of(options["dir"] ?: return usage())
        val token = env["GITHUB_TOKEN"]?.takeIf { it.isNotBlank() }
        if (token == null) {
            err.println(
                "Refusing to publish: there is no GITHUB_TOKEN in the environment, so nothing could be " +
                    "written to the release. In the workflow it comes from secrets.GITHUB_TOKEN.",
            )
            return 3
        }
        val repository = env["GITHUB_REPOSITORY"]?.takeIf { ReleasePublisher.REPOSITORY.matches(it) }
        if (repository == null) {
            err.println(
                "Refusing to publish: GITHUB_REPOSITORY is not set to owner/name, so there is no " +
                    "release to write to. The workflow sets it.",
            )
            return 3
        }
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
            val report = ReleasePublisher(http, token, repository).publish(config.releaseTag, title, notes, commit, files)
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
              worldstate-engine health       --env <staging|production> --out <dir>
              worldstate-engine ingest       --env <staging|production> --db <file>
              worldstate-engine publish      --env <staging|production> --dir <dir>
              worldstate-engine print-config --env <staging|production>
            """.trimIndent(),
        )
        return 2
    }

    companion object {
        /** Sent with every request to a news source. It names no person and no repository. */
        const val USER_AGENT = "world-state-engine/1 (personal, non-commercial)"

        /** 12.4: `ingest_news` may run for five minutes; each source gets its own five. */
        val INGEST_TIMEOUT: Duration = Duration.ofMinutes(5)

        /** 12.4: `cluster` may run for five minutes; embedding is its first half and gets its own five. */
        val STEP_TIMEOUT: Duration = Duration.ofMinutes(5)
    }
}

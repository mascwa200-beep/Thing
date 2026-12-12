package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.EngineInfo
import dev.mascwa.worldstate.payload.FLAGS_NAME
import dev.mascwa.worldstate.payload.Flags
import dev.mascwa.worldstate.payload.Health
import dev.mascwa.worldstate.payload.JobSummary
import dev.mascwa.worldstate.payload.MANIFEST_NAME
import dev.mascwa.worldstate.payload.Manifest
import dev.mascwa.worldstate.payload.ModelSummary
import dev.mascwa.worldstate.payload.Outcome
import dev.mascwa.worldstate.payload.PayloadJson
import dev.mascwa.worldstate.payload.ProbeResult
import dev.mascwa.worldstate.payload.StateSummary
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

/** What a health run produced: each payload's name and its text, in the order they were written. */
class HealthReport(val manifest: Manifest, val flags: Flags, val files: List<Pair<String, String>>)

/**
 * The health run: reads the configuration, asks the services, and writes `v1.manifest.json` and
 * `v1.flags.json`. In Phase 0 this is everything the engine does; later phases add their own payloads,
 * and the manifest names them.
 *
 * Inputs come in rather than being looked up: the clock, the workflow's environment and the probe. So
 * the same inputs give the same bytes, which is what the tests hold it to.
 */
class HealthRun(
    private val clock: Clock,
    private val env: Map<String, String>,
    private val probe: (EffectiveConfig) -> List<ProbeResult>,
) {
    /**
     * The manifest and flags. A full run also hands in the other [payloads] it publishes, its [jobs] and the
     * [state] it saved; a health-only run has none of them.
     *
     * Health is DEGRADED when a probe was refused or got no answer, or when a job has failed
     * [ALERT_FAILURES] runs in a row, which is when 12.8 alerts the owner.
     *
     * [generatedAt] is the run's one time, when a run hands it in. ⚠️ Every payload of a run carries the
     * same `generated_at`, because the app keeps its copy of `v1.clusters.json` for as long as the
     * manifest's time matches the copy's, and fetches the large payload again only when it does not.
     */
    fun build(
        config: EffectiveConfig,
        payloads: List<String> = emptyList(),
        jobs: List<JobSummary> = emptyList(),
        state: StateSummary? = null,
        generatedAt: Instant? = null,
    ): HealthReport {
        // To the second: a millisecond in a published timestamp is precision nothing reads.
        val now = (generatedAt ?: Instant.now(clock)).truncatedTo(ChronoUnit.SECONDS).toString()
        val probes = probe(config)
        val degraded = probes.any { it.outcome == Outcome.REFUSED || it.outcome == Outcome.UNREACHABLE } ||
            jobs.any { it.failuresInARow >= ALERT_FAILURES }
        val models = config.models()

        val flags = Flags(
            environment = config.environment,
            generatedAt = now,
            phases = config.flags.entries.associate { (phase, on) -> phase.key to on },
        )
        val manifest = Manifest(
            environment = config.environment,
            generatedAt = now,
            engine = EngineInfo(
                configVersion = config.configVersion,
                commit = env["GITHUB_SHA"]?.takeIf { it.isNotBlank() },
                ref = env["GITHUB_REF_NAME"]?.takeIf { it.isNotBlank() },
                runNumber = env["GITHUB_RUN_NUMBER"]?.toLongOrNull(),
                runId = env["GITHUB_RUN_ID"]?.toLongOrNull(),
            ),
            releaseTag = config.releaseTag,
            health = if (degraded) Health.DEGRADED else Health.OK,
            budget = Budget.from(config).summary(),
            models = ModelSummary(
                provider = models.getValue("provider"),
                fast = models.getValue("fast"),
                main = models.getValue("main"),
                strongest = models.getValue("strongest"),
                escalation = models.getValue("escalation"),
            ),
            payloads = listOf(FLAGS_NAME) + payloads,
            probes = probes,
            jobs = jobs,
            state = state,
        )
        return HealthReport(
            manifest, flags,
            listOf(
                FLAGS_NAME to PayloadJson.encodeToString(Flags.serializer(), flags) + "\n",
                MANIFEST_NAME to PayloadJson.encodeToString(Manifest.serializer(), manifest) + "\n",
            ),
        )
    }

    fun write(config: EffectiveConfig, dir: Path): HealthReport {
        val report = build(config)
        Files.createDirectories(dir)
        for ((name, text) in report.files) Files.writeString(dir.resolve(name), text)
        return report
    }

    companion object {
        /** 12.8: the owner is alerted when any job fails three consecutive runs. */
        const val ALERT_FAILURES = 3

        /**
         * Every probe a run asks. Nothing reaches the network for a source whose key is absent: each such
         * probe is SKIPPED with a sentence, so a run without secrets still writes an honest manifest.
         */
        fun probes(
            http: Transport,
            token: String?,
            env: Map<String, String> = emptyMap(),
            clock: Clock = Clock.systemUTC(),
        ): (EffectiveConfig) -> List<ProbeResult> = { config ->
            val models = config.models()
            val modelProbes = when (models["provider"]) {
                "github-models" -> GitHubModelsProbe(http, token).run(
                    models = listOf(models.getValue("fast"), models.getValue("main")),
                    inference = config.probeInference,
                )
                "openrouter" -> OpenRouterProbe(http, env["OPENROUTER_API_KEY"]).run(
                    models = listOf("fast", "main", "strongest", "escalation").map { models.getValue(it) },
                    inference = config.probeInference,
                    stopUsd = config.double("budget", "stop_usd_per_day"),
                )
                else -> listOf(
                    ProbeResult(
                        "models", Outcome.SKIPPED,
                        detail = "The configured provider is '${models["provider"]}', which has no health probe.",
                    ),
                )
            }
            listOf(
                GdeltFeedProbe(http, clock).run(config.boolean("sources", "gdelt", "enabled", default = true)),
                GuardianProbe(http, env["GUARDIAN_API_KEY"]).run(),
            ) + modelProbes
        }
    }
}

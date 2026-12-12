package dev.mascwa.worldstate.payload

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The payloads the engine publishes and the app reads (PLAN.md §2).
 *
 * ⚠️ These types move into `:core:worldstate` in Phase 3, where `:app` and `:desktop` read them too. A
 * change here is therefore a change to what every reader parses: add fields with defaults, never
 * rename or remove one, and raise [SCHEMA_VERSION] (which renames every file) for anything else.
 */
const val SCHEMA_VERSION: Int = 1

/**
 * The name a payload is published under.
 *
 * Release asset names cannot contain `/`, so the version is a prefix rather than a directory. It is
 * derived from [SCHEMA_VERSION] so the two cannot disagree.
 */
fun payloadName(stem: String): String {
    require(stem.isNotBlank() && '/' !in stem && '.' !in stem) { "a payload stem is one plain word: '$stem'" }
    return "v$SCHEMA_VERSION.$stem.json"
}

val MANIFEST_NAME: String = payloadName("manifest")
val FLAGS_NAME: String = payloadName("flags")
val CLUSTERS_NAME: String = payloadName("clusters")

/**
 * How every payload is written.
 *
 * ⚠️ `encodeDefaults` is ON, and that is load-bearing: kotlinx.serialization leaves out any field equal
 * to its default unless told otherwise, so a manifest whose budget had spent nothing would arrive with
 * no `spent_usd_today` at all, and a reader could not tell "nothing spent" from "not reported".
 */
@OptIn(ExperimentalSerializationApi::class) // prettyPrintIndent, stable in practice since 1.4
val PayloadJson: Json = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
    encodeDefaults = true
    explicitNulls = true
}

@Serializable
enum class Health { OK, DEGRADED }

@Serializable
enum class Outcome {
    /** The service answered as expected. */
    REACHABLE,

    /** The service answered, and said no: a status outside 2xx, or a model that is not there. */
    REFUSED,

    /** Nothing came back: DNS, TLS, a timeout or a dropped connection. */
    UNREACHABLE,

    /** Not asked, for a stated reason, such as no token on a local run. */
    SKIPPED,
}

@Serializable
enum class BudgetState { OK, ALERT, STOPPED }

/** What the engine looked at, and what it found. One per check, never thrown: a failed probe is a finding. */
@Serializable
data class ProbeResult(
    val name: String,
    val outcome: Outcome,
    val status: Int? = null,
    val detail: String,
    /** The service's own rate-limit headers, as sent. Sorted by name so the manifest is stable. */
    @SerialName("rate_limit") val rateLimit: Map<String, String> = emptyMap(),
)

@Serializable
data class EngineInfo(
    /** `engine.version` from the configuration (Appendix B.3), which versions the engine's rules. */
    @SerialName("config_version") val configVersion: String,
    /** The commit the run was built from, when a workflow supplies one. */
    val commit: String? = null,
    val ref: String? = null,
    @SerialName("run_number") val runNumber: Long? = null,
    @SerialName("run_id") val runId: Long? = null,
)

@Serializable
data class BudgetSummary(
    @SerialName("alert_usd_per_day") val alertUsdPerDay: Double,
    @SerialName("stop_usd_per_day") val stopUsdPerDay: Double,
    @SerialName("spent_usd_today") val spentUsdToday: Double = 0.0,
    @SerialName("paid_calls_today") val paidCallsToday: Int = 0,
    val state: BudgetState,
)

@Serializable
data class ModelSummary(
    val provider: String,
    val fast: String,
    val main: String,
    val strongest: String,
    val escalation: String,
)

/** `v1.manifest.json`: the run's account of itself (ARC-13). Published last, so whatever it names is already there. */
@Serializable
data class Manifest(
    @SerialName("schema_version") val schemaVersion: Int = SCHEMA_VERSION,
    val environment: String,
    @SerialName("generated_at") val generatedAt: String,
    val engine: EngineInfo,
    @SerialName("release_tag") val releaseTag: String,
    val health: Health,
    val budget: BudgetSummary,
    val models: ModelSummary,
    /** Every other payload this run published, by name. */
    val payloads: List<String>,
    val probes: List<ProbeResult>,
    /** The newest run of every job, newest first (12.8: job health). Empty from a health-only run. */
    val jobs: List<JobSummary> = emptyList(),
    /** The state file the run carried. Null from a health-only run, which carries none. */
    val state: StateSummary? = null,
)

/** One job's newest run, as `job_run` recorded it (ARC-13). */
@Serializable
data class JobSummary(
    val name: String,
    /** "ok", "failed", "skipped", or "running" for a run that is still going. */
    val status: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("finished_at") val finishedAt: String? = null,
    val counts: Map<String, Long> = emptyMap(),
    /** Why it failed or did nothing, in a sentence; null when it simply ran. */
    val note: String? = null,
    /** How many of its newest runs failed in a row. 12.8 alerts the owner at three. */
    @SerialName("failures_in_a_row") val failuresInARow: Int = 0,
)

/** The state file a run read and saved (DEV-03). */
@Serializable
data class StateSummary(
    /** The data release the file lives on. */
    @SerialName("release_tag") val releaseTag: String,
    /** The asset the run started from, or null when there was none and it started a new file. */
    @SerialName("restored_from") val restoredFrom: String? = null,
    @SerialName("schema_version") val schemaVersion: Int,
    val articles: Long,
    val clusters: Long,
    /** The size it was saved at, gzipped. */
    @SerialName("saved_bytes") val savedBytes: Long,
    /** The day's snapshot, when this run was the day's first save and took it. */
    val snapshot: String? = null,
)

/** One article in a cluster: its headline and link, and how it joined. Nothing more is published (F-02). */
@Serializable
data class ClusterArticle(
    val title: String,
    val url: String,
    val outlet: String,
    @SerialName("published_at") val publishedAt: String? = null,
    /** How it joined (9.3): "seed", "copy", "similar" or "gray_band". */
    val rule: String,
    /** Its cosine to the article it joined through, for a join by meaning. */
    val similarity: Double? = null,
    /** False for a copy of another member, which does not count as an independent report (PIP-06). */
    val independent: Boolean,
)

/** One event cluster (DEV-06): the articles 9.3 judged to report one event. */
@Serializable
data class ClusterItem(
    val id: String,
    /** The headline most of its articles carry; on a tie, the one that arrived first. */
    val headline: String,
    @SerialName("first_seen_at") val firstSeenAt: String,
    @SerialName("last_seen_at") val lastSeenAt: String,
    val articles: Int,
    val independent: Int,
    val outlets: Int,
    /** In the order they joined: the seed first. */
    val members: List<ClusterArticle>,
)

/**
 * `v1.clusters.json`: every event cluster active within the window, the largest first, each with all its
 * articles. It is how Phase 1's grouping is checked ("a spot-check of 100 clusters"), and what Phase 2's
 * gate will read. Headlines and links only (F-02), with the sources' attribution.
 */
@Serializable
data class Clusters(
    @SerialName("schema_version") val schemaVersion: Int = SCHEMA_VERSION,
    val environment: String,
    @SerialName("generated_at") val generatedAt: String,
    /** A cluster is listed when its newest article falls within this many hours of [generatedAt]. */
    @SerialName("window_hours") val windowHours: Long,
    /** The credit each source asks for, one line per source the listed articles came from. */
    val attribution: List<String>,
    val clusters: List<ClusterItem>,
)

/** `v1.flags.json`: one switch per build phase (G-09), so a phase can be turned off without an app release. */
@Serializable
data class Flags(
    @SerialName("schema_version") val schemaVersion: Int = SCHEMA_VERSION,
    val environment: String,
    @SerialName("generated_at") val generatedAt: String,
    /** In build order, every phase present: a phase missing from the configuration is reported as off. */
    val phases: Map<String, Boolean>,
)

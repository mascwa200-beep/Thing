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
    /** Phase 2's pipeline, for the console: the gate's day, model use, live stories and the review queue. */
    val pipeline: PipelineSummary? = null,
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

const val STORIES_NAME = "v1.stories.json"
const val TICKER_NAME = "v1.ticker.json"

/** One article a story was written from: its headline and link, never its text (F-02). */
@Serializable
data class StorySourceItem(
    val title: String,
    val url: String,
    val outlet: String,
    val tier: String,
    @SerialName("published_at") val publishedAt: String? = null,
    /** False for a copy of another member (PIP-06). */
    val independent: Boolean,
)

@Serializable
data class KeyFigureItem(val figure: String, val label: String, val attribution: String)

@Serializable
data class QuoteItem(val text: String, val speaker: String, val outlet: String)

@Serializable
data class StorylineItem(val id: String, val title: String, val definition: String)

@Serializable
data class PlaceItem(val country: String, val subdivision: String? = null, val city: String? = null)

@Serializable
data class GroupItem(val group: String, @SerialName("effect_summary") val effectSummary: String)

@Serializable
data class PlayerItem(val name: String, val kind: String, @SerialName("role_in_story") val roleInStory: String)

/** One written story (§9.7), as verified and stored (§9.8). Labels are §17.2's, stored values beside them. */
@Serializable
data class StoryItem(
    val id: String,
    /** The event cluster it was written from, so a reader shows the cluster as its story and not twice. */
    @SerialName("cluster_id") val clusterId: String,
    val headline: String,
    val deck: String,
    val summary: String,
    @SerialName("cover_line") val coverLine: String? = null,
    @SerialName("broadcast_script") val broadcastScript: String,
    val crawl: String,
    @SerialName("world_line") val worldLine: String,
    @SerialName("key_figures") val keyFigures: List<KeyFigureItem>,
    val quote: QuoteItem? = null,
    val role: String,
    @SerialName("role_label") val roleLabel: String,
    @SerialName("secondary_role") val secondaryRole: String? = null,
    val system: String,
    @SerialName("system_label") val systemLabel: String,
    @SerialName("secondary_systems") val secondarySystems: List<String>,
    val magnitude: String,
    val breadth: Int,
    val depth: Int,
    val durability: Int,
    val velocity: String,
    @SerialName("velocity_label") val velocityLabel: String,
    val places: List<PlaceItem>,
    val sectors: List<String>,
    val groups: List<GroupItem>,
    val players: List<PlayerItem>,
    /** §18.1: shown restrained, with no cover line or quote. */
    val sensitive: Boolean,
    /** §9.4: thin sources, shown as UNCONFIRMED. */
    val unconfirmed: Boolean,
    /** §9.6: written from titles alone. */
    @SerialName("limited_source_text") val limitedSourceText: Boolean,
    @SerialName("first_reported_at") val firstReportedAt: String,
    @SerialName("updated_at") val updatedAt: String,
    /** §3.4's server-side score; the phone multiplies in recency and personal relevance. */
    @SerialName("base_score") val baseScore: Double,
    val storyline: StorylineItem? = null,
    @SerialName("follows_from") val followsFrom: String? = null,
    val sources: List<StorySourceItem>,
    /** What wrote it (DAT-03). */
    val model: String,
    val prompt: String,
)

/** `v1.stories.json`: every live story first reported within the window, newest first. */
@Serializable
data class Stories(
    @SerialName("schema_version") val schemaVersion: Int = SCHEMA_VERSION,
    val environment: String,
    @SerialName("generated_at") val generatedAt: String,
    @SerialName("window_hours") val windowHours: Long,
    val attribution: List<String>,
    val stories: List<StoryItem>,
)

/** One card of the Live Ticker (Chapter 3): enough to draw it; the story itself is in `v1.stories.json`. */
@Serializable
data class TickerItem(
    val id: String,
    @SerialName("cluster_id") val clusterId: String,
    val headline: String,
    val deck: String,
    val crawl: String,
    val role: String,
    @SerialName("role_label") val roleLabel: String,
    val system: String,
    @SerialName("system_label") val systemLabel: String,
    val magnitude: String,
    @SerialName("velocity_label") val velocityLabel: String,
    val sensitive: Boolean,
    val unconfirmed: Boolean,
    @SerialName("first_reported_at") val firstReportedAt: String,
    @SerialName("base_score") val baseScore: Double,
    /** The storyline's title. */
    val storyline: String? = null,
    /** How many articles the story rests on. */
    val sources: Int,
)

/** `v1.ticker.json`: the window's cards, highest score at [generatedAt] first (§3.4). */
@Serializable
data class Ticker(
    @SerialName("schema_version") val schemaVersion: Int = SCHEMA_VERSION,
    val environment: String,
    @SerialName("generated_at") val generatedAt: String,
    @SerialName("window_hours") val windowHours: Long,
    @SerialName("half_life_hours") val halfLifeHours: Double,
    val items: List<TickerItem>,
)

/**
 * The last 24 hours of verdicts under the definition now running, against §9.5's band; [inBand] is null below 50
 * verdicts. The other definition's verdicts are not counted (DEV-13).
 */
@Serializable
data class GateSummary(
    @SerialName("verdicts_24h") val verdicts: Long,
    @SerialName("passed_24h") val passed: Long,
    @SerialName("in_band") val inBand: Boolean? = null,
    val band: List<Double> = emptyList(),
    /** The console's chart (PIP-11): the last fourteen UTC days, oldest first. The last is today, which is not over. */
    val days: List<GateDay> = emptyList(),
    /** §12.8: for how many whole days in a row, up to yesterday, the rate stood outside the band. Three is an alert. */
    @SerialName("days_outside_band") val daysOutsideBand: Int = 0,
)

/** One UTC day of the gate now running: the clusters it judged, each once, and how many of them it passed. */
@Serializable
data class GateDay(val date: String, val clusters: Long, val passed: Long)

/** Model requests sent today (UTC) against this environment's ceiling (DEV-05). */
@Serializable
data class ModelUseSummary(@SerialName("requests_today") val requestsToday: Long, val ceiling: Int)

/** One open task in the owner's review queue (§9.8, §9.4). */
@Serializable
data class ReviewItem(
    val kind: String,
    @SerialName("cluster_id") val clusterId: String,
    val headline: String,
    val reason: String,
    @SerialName("created_at") val createdAt: String,
    /** The held cluster's reports (PIP-34), the strongest tier first and at most six: headlines and links, never text. */
    val sources: List<ReviewSource> = emptyList(),
    /** How many reports the cluster holds; [sources] may show fewer. */
    @SerialName("sources_total") val sourcesTotal: Int = 0,
)

/** One report of a held cluster, as the console lists it: its outlet, tier, headline and link. */
@Serializable
data class ReviewSource(
    val outlet: String,
    val tier: String,
    val title: String,
    val url: String,
    @SerialName("published_at") val publishedAt: String? = null,
)

/**
 * A golden set's score for the prompt as deployed and the tier's configured model (§21.2, TST-03): the counts
 * against the reference, and the targets. [reviewed] is false while the reference is Claude Code's draft.
 */
@Serializable
data class GoldenSummary(
    val set: String,
    val reviewed: Boolean,
    val prompt: String,
    val model: String,
    val cases: Int,
    val answered: Int,
    @SerialName("true_positives") val truePositives: Int,
    @SerialName("false_positives") val falsePositives: Int,
    @SerialName("false_negatives") val falseNegatives: Int,
    @SerialName("true_negatives") val trueNegatives: Int,
    val precision: Double? = null,
    val recall: Double? = null,
    @SerialName("precision_target") val precisionTarget: Double,
    @SerialName("recall_target") val recallTarget: Double,
    /** Every case answered, and both targets met. */
    val meets: Boolean,
)

@Serializable
data class PipelineSummary(
    val gate: GateSummary,
    val models: ModelUseSummary,
    @SerialName("stories_live") val storiesLive: Long,
    @SerialName("review_open") val reviewOpen: Long,
    /** The newest open tasks, at most twenty; [reviewOpen] counts them all. */
    val review: List<ReviewItem>,
    /** Where golden sets run (staging): each set's score for the deployed prompt. */
    val golden: List<GoldenSummary> = emptyList(),
)

package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant

/** The ten world systems of §10.2, as every prompt names them. */
enum class WorldSystem {
    TECH_AI, LABOR_ECONOMY, POWER_GOVERNANCE, RIGHTS_SOCIETY, CLIMATE_ENVIRONMENT, HEALTH_BIOLOGY,
    INFRASTRUCTURE_CITIES, INFORMATION_MEDIA, CONFLICT_SECURITY, SCIENCE_FRONTIERS,
}

enum class Confidence { LOW, MEDIUM, HIGH }

/**
 * Why a cluster passes the gate under the owner's definition (U-10, 2026-12-16), which judges consequence rather
 * than category. Two kinds set the story's plot role ([role]); the others leave the role to the classifier.
 */
enum class ConsequenceKind(val role: PlotRole?) {
    /** A change with real consequence now. National acts belong here: laws, orders, rulings, deals concluded. */
    CHANGE_NOW(null),

    /**
     * A local or small-scale project or pilot that is the first, or an early, instance of a change that would be
     * large if it spread. A national act is [CHANGE_NOW] even when it is also a first.
     */
    FIRST_OR_PILOT(PlotRole.FORESHADOWING),

    /** An everyday or local change that shows a bigger shift becoming routine. */
    NEW_NORMAL(PlotRole.WORLD_DETAIL),

    /** A pledge or statement that binds an institution, such as money appropriated, a policy adopted or a date set. */
    BINDING_COMMITMENT(null),

    /** A trend reported with measured data that shows the shift; anecdotes do not count. */
    MEASURED_TREND(null),
}

/** One article as the gate sees it (§14.3): outlet, tier, time and title, never a lead or text (DEV-07). */
class GateArticle(val outlet: String?, val tier: String?, val publishedAt: String?, val title: String?)

/** One gate verdict, as §14.3's output type defines it. */
class GateVerdict(
    val clusterId: String,
    val worldChanging: Boolean,
    val confidence: Confidence,
    val reason: String,
    val system: WorldSystem,
    val tectonic: Boolean,
    val opinion: Boolean,
    /** Under U-10, the kind of a world-changing cluster ([GateJob.PROMPT_V2]); null otherwise. */
    val kind: ConsequenceKind? = null,
) {
    /** An opinion piece never passes, whatever it argues (§9.5 excludes opinion). */
    val passed: Boolean get() = worldChanging && !opinion
}

/**
 * The gate (§9.5, §14.3): does a cluster describe a world-changing event?
 *
 * - **What it reads.** Titles, outlets, tiers and dates. GDELT's files carry no leads (DEV-07), so a
 *   cluster is judged on its headlines.
 * - **Batched.** Several clusters go in one request, each with its own verdict, because the free models'
 *   daily allowance (DEV-05) cannot carry one request per cluster. Every verdict must name a cluster of its
 *   batch, and every cluster of the batch must get exactly one (§14.13: IDs drawn from the candidates).
 * - **When.** A cluster is gated once it has settled (`pipeline.gate_settle_minutes` after it was first
 *   seen) and while it is in the ticker's window. A cluster that failed is gated once more if it has since
 *   doubled; one that passed is not gated again, because its story carries it from then on.
 * - **Bounded.** At most `pipeline.gate_requests_per_run` requests a run, newest clusters first, inside the
 *   model client's daily ceiling. A batch refused twice is left for the next run (§14.13's fallback for
 *   the gate is to try again later; nothing is published from an ungated cluster).
 * - **Which definition.** `pipeline.gate_definition` set to `"u10"` runs [PROMPT_V2], which uses the owner's
 *   consequence definition (U-10) and stores each pass's [ConsequenceKind]. Set to `"spec-1.0"`, or absent, the
 *   run uses [PROMPT], the definition of specification 1.0's §9.5 as it stood before U-10 amended it. Staging runs
 *   U-10 first, and production moves when the owner decides (DEV-13).
 */
class GateJob(private val http: Transport, private val key: String?, private val sleep: (Long) -> Unit) : Job {

    override fun run(context: JobContext): JobResult {
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val store = context.store
        val config = context.config
        val now = context.now()
        val due = due(store, config, now)
        if (due.isEmpty()) return JobResult(skipped = "No cluster is waiting for the gate.")
        val prompt = prompt(config)
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val perRequest = perRequest(config)
        val maxRequests = setting(config, "gate_requests_per_run", 12)
        var gated = 0L
        var passed = 0L
        var refused = 0L
        for (batch in due.chunked(perRequest).take(maxRequests)) {
            if (context.expired()) break
            val ids = batch.map { it.id }.toSet()
            when (val answer = client.ask(prompt, input(store, batch), { read(it, ids, withKind = prompt === PROMPT_V2) })) {
                is Answer.Ok -> store.transaction {
                    for (v in answer.value) {
                        val members = batch.first { it.id == v.clusterId }.members
                        store.execute(
                            """
                            INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """,
                            v.clusterId, now, members, v.passed, v.confidence.name, v.reason, v.system.name,
                            v.tectonic, v.opinion, prompt.name, answer.model,
                        )
                        // The kind sits beside its verdict (migration V8), on the row the insert above just made.
                        if (v.kind != null) store.execute("INSERT INTO gate_kind (verdict_id, kind) VALUES (last_insert_rowid(), ?)", v.kind.name)
                        gated++
                        if (v.passed) passed++
                    }
                }
                is Answer.Failed -> {
                    refused++
                    context.log("gate: a batch of ${batch.size} was left for the next run: ${answer.reason}")
                    if (endsTheRun(answer.reason)) break
                }
            }
        }
        return JobResult(
            sortedMapOf(
                "due" to due.size.toLong(), "gated" to gated, "passed" to passed,
                "refused_batches" to refused, "requests" to client.requests,
            ),
        )
    }

    class Due(val id: String, val members: Int)

    companion object {
        const val NAME = "gate"

        /** 12.4 gives each step a timeout; a gate run of twelve batches on slow free models needs about this. */
        val TIMEOUT: Duration = Duration.ofMinutes(8)

        private const val TITLES_PER_CLUSTER = 8
        private const val REASON_MAX = 300

        val PROMPT = Prompt(
            // Low reasoning effort: sorting headlines needs little thought, and on staging a 3,000-token budget
            // was spent thinking on six batches of nine (2026-12-13).
            id = "gate", version = 1, tier = Tier.FAST, maxTokens = 6000, reasoning = "low",
            task = """
                TASK
                For each cluster in CLUSTERS, decide whether its articles describe a world-changing
                event: one that changes, or plausibly begins to change, a structural part of how people
                live, work, are governed or relate to each other. You see each article's outlet, source
                tier, publication time and title only.
                INCLUDE: laws and regulations; court rulings with broad effect; technologies
                deployed or adopted at scale; institutional changes; labor-market shifts;
                infrastructure changes; validated scientific results with broad consequences;
                measurable social shifts in official statistics; changes in alliances, treaties
                or borders; structural climate and environment changes; public-health system
                changes.
                EXCLUDE: gossip; sports results; routine crime; weather without structural
                consequences; routine market moves; launches without adoption evidence;
                opinion; lifestyle; isolated incidents; rumors.
                OUTPUT
                {"verdicts": [{"cluster_id": string, "is_world_changing": boolean,
                  "confidence": "LOW" | "MEDIUM" | "HIGH", "reason": one sentence,
                  "suggested_system": "TECH_AI" | "LABOR_ECONOMY" | "POWER_GOVERNANCE" | "RIGHTS_SOCIETY"
                    | "CLIMATE_ENVIRONMENT" | "HEALTH_BIOLOGY" | "INFRASTRUCTURE_CITIES"
                    | "INFORMATION_MEDIA" | "CONFLICT_SECURITY" | "SCIENCE_FRONTIERS",
                  "looks_tectonic": boolean, "is_opinion": boolean}]}
                Give exactly one verdict for every cluster id in CLUSTERS, and none for any other id.
            """.trimIndent(),
        )

        /**
         * The owner's definition of world-changing (U-10, 2026-12-16), which judges consequence, not category. It
         * stays close to the owner's words: firsts and pilots, new normals, binding commitments, measured trends
         * and national acts pass. Gossip, sports, routine crime, routine market moves and rumours do not, and
         * those five are the only categories it excludes: everything else is settled by the kinds.
         *
         * ⚠️ A shipped prompt version never changes, like a shipped migration: its golden answers are kept under
         * its name (LLM-10). A change to this text is a new version.
         */
        val PROMPT_V2 = Prompt(
            id = "gate", version = 2, tier = Tier.FAST, maxTokens = 6000, reasoning = "low",
            task = """
                TASK
                For each cluster in CLUSTERS, decide whether its articles describe a world-changing event.
                Judge consequence, not category: a cluster is world-changing when what it reports plausibly
                changes how people live, work, are governed or relate to each other, either now or as an
                early sign of something bigger. You see each article's outlet, source tier, publication time
                and title only. Judge each cluster by its main news: what most of its titles report.
                A world-changing cluster is exactly one of these kinds:
                - CHANGE_NOW: a change with real consequence happening now. National acts are this kind and
                  are world-changing, even when one is also a first: laws passed, executive orders, court
                  rulings with broad effect, national policies adopted, treaties or trade deals concluded or
                  signed, sanctions imposed, a government formed or a head of government resigning, national
                  bans. So are technology deployed at scale, institutional changes, ceasefires or peace terms
                  agreed, crises or disasters with structural consequences, and validated science with broad
                  consequences.
                - FIRST_OR_PILOT: a local or small-scale project or pilot that is the first, or an early,
                  instance of a change that would be large if it spread.
                - NEW_NORMAL: an everyday or local change that shows a bigger shift becoming routine.
                - BINDING_COMMITMENT: a pledge or statement that binds an institution, such as money
                  appropriated, a policy adopted or a date set. Goals, opinions and PR are not world-changing.
                - MEASURED_TREND: a trend reported with measured data that shows the shift. Anecdotes are not
                  world-changing.
                A cluster whose main news is none of these kinds is not world-changing. Never world-changing:
                celebrity and entertainment gossip; sports; routine crime; routine market moves; rumors.
                Mark opinion pieces is_opinion; they never pass.
                OUTPUT
                {"verdicts": [{"cluster_id": string, "is_world_changing": boolean,
                  "consequence_kind": "CHANGE_NOW" | "FIRST_OR_PILOT" | "NEW_NORMAL" | "BINDING_COMMITMENT"
                    | "MEASURED_TREND" | null,
                  "confidence": "LOW" | "MEDIUM" | "HIGH", "reason": one sentence,
                  "suggested_system": "TECH_AI" | "LABOR_ECONOMY" | "POWER_GOVERNANCE" | "RIGHTS_SOCIETY"
                    | "CLIMATE_ENVIRONMENT" | "HEALTH_BIOLOGY" | "INFRASTRUCTURE_CITIES"
                    | "INFORMATION_MEDIA" | "CONFLICT_SECURITY" | "SCIENCE_FRONTIERS",
                  "looks_tectonic": boolean, "is_opinion": boolean}]}
                consequence_kind names the kind when is_world_changing is true, and is null when it is false.
                Give exactly one verdict for every cluster id in CLUSTERS, and none for any other id.
            """.trimIndent(),
        )

        /**
         * The prompt `pipeline.gate_definition` selects: [PROMPT_V2] under U-10, and specification 1.0's [PROMPT]
         * otherwise ([gateUsesU10], which refuses every value it does not know).
         */
        fun prompt(config: EffectiveConfig): Prompt = if (config.gateUsesU10()) PROMPT_V2 else PROMPT

        private fun setting(config: EffectiveConfig, name: String, fallback: Int): Int =
            config.at("pipeline", name)?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: fallback

        /** Clusters in one request (`pipeline.gate_clusters_per_request`). */
        fun perRequest(config: EffectiveConfig): Int = setting(config, "gate_clusters_per_request", 10)

        /** A failure no later batch of this run can avoid: the day's ceiling is reached, or the key was refused. */
        fun endsTheRun(reason: String): Boolean =
            reason.startsWith("Today's ceiling") || reason.startsWith("OpenRouter refused the key")

        /** Clusters waiting for a verdict, newest first. */
        fun due(store: Store, config: EffectiveConfig, now: Instant): List<Due> {
            val settled = now.minus(Duration.ofMinutes(setting(config, "gate_settle_minutes", 60).toLong()))
            val window = now.minus(Duration.ofHours(config.double("ticker", "window_hours").toLong()))
            return store.query(
                """
                SELECT c.id,
                       (SELECT COUNT(*) FROM cluster_member m WHERE m.cluster_id = c.id) AS members,
                       (SELECT COUNT(*) FROM gate_verdict g WHERE g.cluster_id = c.id) AS verdicts,
                       (SELECT g.passed FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) AS last_passed,
                       (SELECT g.members FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) AS last_members
                FROM event_cluster c
                WHERE c.first_seen_at <= ? AND c.last_seen_at >= ?
                ORDER BY c.last_seen_at DESC, c.id
                """,
                settled, window,
            ) { r ->
                val members = r.getInt("members")
                val verdicts = r.getInt("verdicts")
                val waiting = members > 0 && when (verdicts) {
                    0 -> true
                    1 -> r.getInt("last_passed") == 0 && members >= 2 * r.getInt("last_members")
                    else -> false
                }
                if (waiting) Due(r.getString("id"), members) else null
            }.filterNotNull()
        }

        /** The batch as the prompt's CLUSTERS: each cluster's newest titles, with outlet, tier and date. */
        fun input(store: Store, batch: List<Due>): String = inputOf(batch.map { it.id to articles(store, it.id) })

        /** A cluster's newest articles, at most [TITLES_PER_CLUSTER], as the gate sees them. */
        fun articles(store: Store, clusterId: String): List<GateArticle> = store.query(
            """
            SELECT a.outlet_domain, a.tier, a.published_at, a.title
            FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id
            WHERE m.cluster_id = ?
            ORDER BY a.published_at DESC, a.id LIMIT ?
            """,
            clusterId, TITLES_PER_CLUSTER,
        ) { r -> GateArticle(r.getString(1), r.getString(2), r.getString(3), r.getString(4)) }

        /**
         * CLUSTERS as the prompt reads it. The live gate and its golden set ([GoldenGateJob]) both build their
         * requests here, so the set measures the prompt exactly as it is deployed (LLM-10).
         */
        fun inputOf(clusters: List<Pair<String, List<GateArticle>>>): String = buildJsonObject {
            put("CLUSTERS", buildJsonArray {
                for ((id, articles) in clusters) add(buildJsonObject {
                    put("id", id)
                    put("articles", buildJsonArray {
                        for (a in articles) add(buildJsonObject {
                            put("outlet", a.outlet); put("tier", a.tier)
                            put("published_at", a.publishedAt); put("title", a.title)
                        })
                    })
                })
            })
        }.toString()

        /**
         * §14.13 in code: every field typed, every enum known, every id from the batch, each exactly once. With
         * [withKind] ([PROMPT_V2]), a world-changing verdict must name its [ConsequenceKind], and any other verdict
         * must name none.
         */
        fun read(o: JsonObject, ids: Set<String>, withKind: Boolean = false): Checked<List<GateVerdict>> {
            val list = o["verdicts"] as? JsonArray ?: return Checked.fail("verdicts must be an array.")
            val errors = ArrayList<String>()
            val out = ArrayList<GateVerdict>()
            val seen = HashSet<String>()
            for ((i, e) in list.withIndex()) {
                val v = e as? JsonObject
                if (v == null) { errors += "verdicts[$i] is not an object."; continue }
                val id = (v["cluster_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                when {
                    id == null -> { errors += "verdicts[$i] has no cluster_id."; continue }
                    id !in ids -> { errors += "verdicts[$i] names $id, which is not in CLUSTERS."; continue }
                    !seen.add(id) -> { errors += "$id has more than one verdict."; continue }
                }
                val world = (v["is_world_changing"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                val confidence = enumOrNull<Confidence>(v["confidence"])
                val reason = (v["reason"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
                val system = enumOrNull<WorldSystem>(v["suggested_system"])
                val tectonic = (v["looks_tectonic"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                val opinion = (v["is_opinion"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                val rawKind = v["consequence_kind"]?.takeUnless { it is JsonNull }
                val kind = if (withKind && rawKind != null) enumOrNull<ConsequenceKind>(rawKind) else null
                val bad = buildList {
                    if (world == null) add("is_world_changing")
                    if (confidence == null) add("confidence")
                    if (reason.isNullOrEmpty() || reason.length > REASON_MAX) add("reason")
                    if (system == null) add("suggested_system")
                    if (tectonic == null) add("looks_tectonic")
                    if (opinion == null) add("is_opinion")
                    if (withKind && world == true && kind == null) add("consequence_kind (a world-changing verdict names its kind)")
                    if (withKind && world == false && rawKind != null) add("consequence_kind (null unless world-changing)")
                }
                if (bad.isNotEmpty()) { errors += "$id: ${bad.joinToString(", ")} missing or invalid."; continue }
                out += GateVerdict(id!!, world!!, confidence!!, reason!!, system!!, tectonic!!, opinion!!, kind)
            }
            val missing = ids - seen
            if (missing.isNotEmpty()) errors += "No verdict for ${missing.sorted().joinToString(", ")}."
            return if (errors.isEmpty()) Checked.ok(out) else Checked.fail(errors)
        }

        private inline fun <reified E : Enum<E>> enumOrNull(e: Any?): E? {
            val s = (e as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            return enumValues<E>().firstOrNull { it.name == s }
        }

        /** §9.5's target pass rate, from `pipeline.gate_pass_band` (B.3: 5% to 20%). */
        fun band(config: EffectiveConfig): ClosedFloatingPointRange<Double>? {
            val b = (config.at("pipeline", "gate_pass_band") as? JsonArray)?.mapNotNull { it.jsonPrimitive.content.toDoubleOrNull() }
            return if (b == null || b.size != 2 || b[0] > b[1]) null else b[0]..b[1]
        }

        /**
         * Verdicts of the last day under the definition now running: how many, how many passed, and whether the
         * rate sits in the band. The other definition's verdicts are left out, so the day after a switch never
         * shows a blend of two gates as the new gate's rate.
         */
        fun passRate(store: Store, config: EffectiveConfig, now: Instant): Triple<Long, Long, Boolean?> {
            val since = now.minus(Duration.ofHours(24))
            val prompt = prompt(config).name
            val total = store.long("SELECT COUNT(*) FROM gate_verdict WHERE at >= ? AND prompt = ?", since, prompt)
            val passed = store.long("SELECT COUNT(*) FROM gate_verdict WHERE at >= ? AND prompt = ? AND passed = 1", since, prompt)
            val band = band(config)
            val inBand = if (total < MIN_FOR_RATE || band == null) null else (passed.toDouble() / total) in band
            return Triple(total, passed, inBand)
        }

        /** The run's gate line, which the workflow shows as an annotation. */
        fun summary(store: Store, config: EffectiveConfig, now: Instant): String {
            val (total, passed, inBand) = passRate(store, config, now)
            val under = prompt(config).name
            if (total == 0L) return "gate: no verdicts under $under in the last 24 hours."
            val b = band(config)
            val range = if (b == null) "the band" else "the ${Math.round(b.start * 100)}–${Math.round(b.endInclusive * 100)}% band"
            val judged = when (inBand) {
                null -> "too few to judge against $range"
                true -> "inside $range"
                false -> "OUTSIDE $range, so the gate prompt needs a review (§9.5)"
            }
            return "gate: $total verdicts under $under in the last 24 hours, $passed passed (${Math.round(passed * 100.0 / total)}%), $judged."
        }

        /** A rate is judged only once a day holds this many verdicts; fewer say little. */
        const val MIN_FOR_RATE = 50L
    }
}

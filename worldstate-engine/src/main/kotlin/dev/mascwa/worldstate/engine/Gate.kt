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
import java.time.temporal.ChronoUnit

/** The ten world systems of §10.2, as every prompt names them. */
enum class WorldSystem {
    TECH_AI, LABOR_ECONOMY, POWER_GOVERNANCE, RIGHTS_SOCIETY, CLIMATE_ENVIRONMENT, HEALTH_BIOLOGY,
    INFRASTRUCTURE_CITIES, INFORMATION_MEDIA, CONFLICT_SECURITY, SCIENCE_FRONTIERS,
}

enum class Confidence { LOW, MEDIUM, HIGH }

/**
 * Why a cluster passes the gate under the owner's definition (U-10, 2026-12-16), which judges consequence rather
 * than category. Two kinds set the story's plot role ([role]); the others leave the role to the classifier. U-11
 * added the sixth kind, [VALIDATED_FINDING], tightened CHANGE_NOW and NEW_NORMAL, and added the rule that
 * something has to have happened ([GateJob.PROMPT_V3]).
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

    /**
     * A peer-reviewed or replicated result with broad consequences (U-11). Modelled estimates and single unreviewed
     * studies do not count. Only [GateJob.PROMPT_V3] names this kind.
     */
    VALIDATED_FINDING(null),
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
    /** Under the owner's definitions (U-10, U-11), the kind of a world-changing cluster; null otherwise. */
    val kind: ConsequenceKind? = null,
    /**
     * Under U-11 ([GateJob.PROMPT_V3]): the cluster would be world-changing once the act it reports had happened,
     * and is rejected only because it has not. Such a cluster is read again as it grows ([GateJob.due]).
     */
    val notYet: Boolean = false,
) {
    /** An opinion piece never passes, whatever it argues (§9.5 excludes opinion). */
    val passed: Boolean get() = worldChanging && !opinion
}

/** One UTC day of the gate now running (PIP-11): the clusters it judged, and how many of them it passed. */
class PassDay(val date: String, val clusters: Long, val passed: Long)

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
 *   doubled; one that passed is not gated again, because its story carries it from then on. Under U-11, a
 *   cluster that failed as "not yet" is read again as it gains new articles ([due]).
 * - **Bounded.** At most `pipeline.gate_requests_per_run` requests a run, newest clusters first, inside the
 *   model client's daily ceiling. A batch refused twice is left for the next run (§14.13's fallback for
 *   the gate is to try again later; nothing is published from an ungated cluster).
 * - **Which definition.** `pipeline.gate_definition` picks it ([GateDefinition]). `"u10"` runs [PROMPT_V2], the
 *   owner's consequence definition (U-10), and stores each pass's [ConsequenceKind]. `"u11"` runs [PROMPT_V3],
 *   that definition as the owner tightened it (U-11), and also marks each rejection that was "not yet".
 *   `"spec-1.0"`, or absent, runs [PROMPT], specification 1.0's §9.5 as it stood before U-10 amended it. Staging
 *   runs the owner's newest definition first, and production moves when the owner decides (DEV-13, DEV-14): to
 *   `"u11"` on 2026-12-16 (U-12). `"u12"` runs [PROMPT_V4], a candidate that staging's golden sets score and that
 *   no environment gates by yet (DEV-18).
 * - **When the definition moves,** a pass counts only if the prompt now deployed gave it ([due]): what an earlier
 *   prompt passed and nobody has written up is read again, and no story is written on the earlier pass.
 */
class GateJob(private val http: Transport, private val key: String?, private val sleep: (Long) -> Unit) : Job {

    override fun run(context: JobContext): JobResult {
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val store = context.store
        val config = context.config
        val now = context.now()
        val due = due(store, config, now)
        // DEV-55: where reports are read by themselves, an empty list of clusters does not end the job while a
        // story's reports wait to be read ([ReportsAlone]).
        val readsAlone = ReportsAlone.on(config)
        if (due.isEmpty() && (!readsAlone || ReportsAlone.due(store, config, now, 1).isEmpty())) return JobResult(skipped = "No cluster is waiting for the gate.")
        val definition = config.gateDefinition()
        val prompt = prompt(definition)
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val perRequest = perRequest(config)
        val maxRequests = setting(config, "gate_requests_per_run", 12)
        var gated = 0L
        var passed = 0L
        var notYet = 0L
        var refused = 0L
        var ended = false
        // DEV-55: the reports each waiting story would be written from are read by themselves, a cluster of one
        // each. A "not yet" makes the report a report of the lead-up, which never corroborates the act (U-11). The
        // cluster's own verdict is left as it is, and no verdict is added: the gate's pass rate counts clusters.
        var readAlone = 0L
        var aloneNotYet = 0L
        var aloneAsked = 0
        var aloneStopped = false
        fun readReportsAlone() {
            // A run has [ReportsAlone.REQUESTS] requests for this, whenever in its turn they are made.
            val left = ReportsAlone.REQUESTS - aloneAsked
            if (!readsAlone || aloneStopped || left <= 0) return
            for (batch in ReportsAlone.due(store, config, now, perRequest * left).chunked(perRequest)) {
                if (context.expired()) break
                aloneAsked++
                val ids = batch.map { it.articleId }.toSet()
                when (val answer = client.ask(prompt, inputOf(batch.map { it.articleId to listOf(it.article) }), { read(it, ids, definition) })) {
                    is Answer.Ok -> store.transaction {
                        for (v in answer.value) {
                            ReportsAlone.record(store, batch.first { it.articleId == v.clusterId }, v, prompt.name, answer.model, now)
                            readAlone++
                            if (v.notYet) aloneNotYet++
                        }
                    }
                    is Answer.Failed -> {
                        // A request that was not answered is no reading, whatever stopped it: nothing is kept, the
                        // stories that rest on these reports wait for the next run, and this run does not ask again.
                        context.log("gate: ${batch.size} reports were not read by themselves, and their stories wait: ${answer.reason}")
                        aloneStopped = true
                        break
                    }
                }
            }
        }
        // The stories that were waiting when this run began come first. On staging on 2026-12-29 the clusters that
        // were due took the job's whole fifteen minutes in seven runs running: no report was read by itself, and
        // no story was written while their reports waited (DEV-55).
        readReportsAlone()
        val aloneFirst = readAlone
        for (batch in due.chunked(perRequest).take(maxRequests)) {
            if (context.expired()) break
            val ids = batch.map { it.id }.toSet()
            when (val answer = client.ask(prompt, input(store, batch), { read(it, ids, definition) })) {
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
                        // The kind (V8) and the not-yet mark (V9) sit beside the verdict the insert above just made.
                        val verdict = store.long("SELECT last_insert_rowid()")
                        if (v.kind != null) store.execute("INSERT INTO gate_kind (verdict_id, kind) VALUES (?, ?)", verdict, v.kind.name)
                        if (v.notYet) {
                            store.execute("INSERT INTO gate_not_yet (verdict_id) VALUES (?)", verdict)
                            // U-13 (DEV-20): every article the cluster holds now reported only that the act was
                            // coming. The mark is the article's, so a merge cannot lose it, and a story is built
                            // from the articles without one (StoryJob.actOnly).
                            store.execute(
                                "INSERT OR IGNORE INTO lead_up_report (source_article_id, marked_at, source) " +
                                    "SELECT m.source_article_id, ?, 'GATE' FROM cluster_member m WHERE m.cluster_id = ?",
                                now, v.clusterId,
                            )
                        }
                        // A cluster the gate had passed is read again only after it took in another (DEV-15). If it
                        // no longer passes, a hold that was waiting on it has nothing left to wait for.
                        if (!v.passed) store.execute("UPDATE review_task SET status = 'RESOLVED' WHERE cluster_id = ? AND status = 'OPEN'", v.clusterId)
                        gated++
                        if (v.passed) passed++
                        if (v.notYet) notYet++
                    }
                }
                is Answer.Failed -> {
                    refused++
                    context.log("gate: a batch of ${batch.size} was left for the next run: ${answer.reason}")
                    if (endsTheRun(answer.reason)) {
                        ended = true
                        break
                    }
                }
            }
        }
        // Now that this run's passes are in, the reports their stories would be written from are read too, with what
        // is left of the run's requests for it and of its time.
        if (!ended) readReportsAlone()
        val counts = sortedMapOf(
            "due" to due.size.toLong(), "gated" to gated, "passed" to passed,
            "refused_batches" to refused, "requests" to client.requests,
        )
        if (readsAlone) {
            counts["read_alone"] = readAlone
            counts["alone_first"] = aloneFirst
            counts["alone_not_yet"] = aloneNotYet
        }
        // Only the prompts from U-11 on ask whether a rejection was "not yet", so only their runs count them.
        if (definition.marksNotYet) counts["not_yet"] = notYet
        // After the definition moves, `due` holds the earlier gate's passes too. They are read after everything
        // else ([due]), so this says how much of `due` is that backlog and how much is news the gate has not read.
        due.count { it.earlierPass }.takeIf { it > 0 }?.let { counts["earlier_passes_due"] = it.toLong() }
        return JobResult(counts)
    }

    /** [earlierPass]: the cluster waits only because the pass it holds came from another definition's prompt (U-12). */
    class Due(val id: String, val members: Int, val earlierPass: Boolean = false)

    companion object {
        const val NAME = "gate"

        /**
         * 12.4 gives each step a timeout. Twelve batches take about fifteen minutes on the free models that answer
         * today, at 65 to 85 seconds a batch (DEV-16). At eight minutes production's gate read 60 of 93 due
         * clusters in a run, and what it does not read inside the ticker's window is never read.
         */
        val TIMEOUT: Duration = Duration.ofMinutes(15)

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
         * The owner's definition as tightened after the review of its golden set (U-11, 2026-12-16). It is
         * [PROMPT_V2] with four changes, each in the owner's words:
         * - something has to have happened, so a deal nearing, a proposal, an intention, a threat, a warning,
         *   analysis, an explainer and a press release do not pass until the act itself happens;
         * - a national act passes only when it changes something, so a stopgap or an extension does not;
         * - a new normal needs a concrete, observable change;
         * - a validated finding is a sixth kind, which takes validated science out of CHANGE_NOW.
         *
         * One sentence is this engine's, not the owner's: a binding commitment's act must itself have happened.
         * U-10 lets "a date set" pass and U-11 rejects "an intention", and a signing announced for next week is
         * both. U-11 is the later word, and two blind labelers read it the same way (DEV-14).
         *
         * It also asks one thing more of each rejection, `not_yet`: whether the cluster would be world-changing
         * once the act it reports had happened. Such a cluster is read again as it grows ([due]).
         *
         * ⚠️ A shipped prompt version never changes: a change to this text is a new version.
         */
        val PROMPT_V3 = Prompt(
            id = "gate", version = 3, tier = Tier.FAST, maxTokens = 6000, reasoning = "low",
            task = """
                TASK
                For each cluster in CLUSTERS, decide whether its articles describe a world-changing event.
                Judge consequence, not category: a cluster is world-changing when what it reports plausibly
                changes how people live, work, are governed or relate to each other, either now or as an
                early sign of something bigger. You see each article's outlet, source tier, publication time
                and title only. Judge each cluster by its main news: what most of its titles report.
                Something has to have happened. However big its subject, a cluster is not world-changing
                while nothing has happened yet: for example when its main news is a deal that is nearing, a
                proposal, an intention, a threat, a warning, analysis, an explainer or a press release. None
                of these is world-changing until the act itself happens.
                A world-changing cluster is exactly one of these kinds:
                - CHANGE_NOW: a change with real consequence happening now. National acts are this kind,
                  even when one is also a first: laws passed, executive orders, court rulings with broad
                  effect, national policies adopted, treaties or trade deals concluded or signed, sanctions
                  imposed, a government formed or a head of government resigning, national bans. A national
                  act is world-changing only when it changes something. One that keeps the status quo, such
                  as a stopgap or an extension, is not. Technology deployed at scale, institutional changes,
                  ceasefires or peace terms agreed, and crises or disasters with structural consequences are
                  this kind too.
                - FIRST_OR_PILOT: a local or small-scale project or pilot that is the first, or an early,
                  instance of a change that would be large if it spread.
                - NEW_NORMAL: an everyday or local change that shows a bigger shift becoming routine. It
                  needs a concrete, observable change: a plant running, lanes painted, a rule in use. "More
                  people are doing X" is a trend, and needs measured data.
                - BINDING_COMMITMENT: a pledge or statement that binds an institution, such as money
                  appropriated, a policy adopted or a date set. The binding act must itself have happened: an
                  announcement that it will happen is an intention. Goals, opinions and PR are not
                  world-changing.
                - MEASURED_TREND: a trend reported with measured data that shows the shift. Anecdotes are not
                  world-changing.
                - VALIDATED_FINDING: a peer-reviewed or replicated result with broad consequences. Modelled
                  estimates and single unreviewed studies are not validated findings.
                A cluster whose main news is none of these kinds is not world-changing. Never world-changing:
                celebrity and entertainment gossip; sports; routine crime; routine market moves; rumors.
                Mark opinion pieces is_opinion; they never pass.
                OUTPUT
                {"verdicts": [{"cluster_id": string, "is_world_changing": boolean,
                  "consequence_kind": "CHANGE_NOW" | "FIRST_OR_PILOT" | "NEW_NORMAL" | "BINDING_COMMITMENT"
                    | "MEASURED_TREND" | "VALIDATED_FINDING" | null,
                  "not_yet": boolean,
                  "confidence": "LOW" | "MEDIUM" | "HIGH", "reason": one sentence,
                  "suggested_system": "TECH_AI" | "LABOR_ECONOMY" | "POWER_GOVERNANCE" | "RIGHTS_SOCIETY"
                    | "CLIMATE_ENVIRONMENT" | "HEALTH_BIOLOGY" | "INFRASTRUCTURE_CITIES"
                    | "INFORMATION_MEDIA" | "CONFLICT_SECURITY" | "SCIENCE_FRONTIERS",
                  "looks_tectonic": boolean, "is_opinion": boolean}]}
                consequence_kind names the kind when is_world_changing is true, and is null when it is false.
                not_yet is true when the cluster would be world-changing once the act it reports had happened,
                and is not world-changing only because it has not: a deal nearing, a ceasefire proposed, a
                rule announced. It is false in every other case, and always false when is_world_changing is
                true.
                Give exactly one verdict for every cluster id in CLUSTERS, and none for any other id.
            """.trimIndent(),
        )

        /**
         * [PROMPT_V3] with three passages added and nothing else changed (U-12, 2026-12-16). Gate v3 misses what
         * the owner had already ruled on while reviewing the first golden set, and each passage is one of those
         * rulings, in the owner's cases:
         * - several states' public systems going offline at once is a crisis ("Five states' payment systems going
         *   offline is the same kind of event as 049, where unemployment sites in seventeen states went offline");
         * - a solar plant that is now running is a concrete change, and construction just starting is not ("071 and
         *   083 meet your rules: a solar plant that's now running ... 101 and 153 don't: one is a threat and the
         *   other is construction just starting");
         * - a figure backed by data is measured data, and the figure must itself show the shift ("an unemployment
         *   figure backed by data", "Modelled estimates and single unreviewed studies don't pass").
         *
         * Its reader took out one example that had no words of the owner's behind it, and narrowed the rest to
         * those words (DEV-17). It is a candidate: each example comes from a row of the first golden set, so its
         * score there says little, and the set that judges it is the one labelled before this text existed
         * (`gate-fresh-v1`, DEV-18).
         *
         * ⚠️ A shipped prompt version never changes: a change to this text is a new version.
         */
        val PROMPT_V4 = Prompt(
            id = "gate", version = 4, tier = Tier.FAST, maxTokens = 6000, reasoning = "low",
            task = """
                TASK
                For each cluster in CLUSTERS, decide whether its articles describe a world-changing event.
                Judge consequence, not category: a cluster is world-changing when what it reports plausibly
                changes how people live, work, are governed or relate to each other, either now or as an
                early sign of something bigger. You see each article's outlet, source tier, publication time
                and title only. Judge each cluster by its main news: what most of its titles report.
                Something has to have happened. However big its subject, a cluster is not world-changing
                while nothing has happened yet: for example when its main news is a deal that is nearing, a
                proposal, an intention, a threat, a warning, analysis, an explainer or a press release. None
                of these is world-changing until the act itself happens.
                A world-changing cluster is exactly one of these kinds:
                - CHANGE_NOW: a change with real consequence happening now. National acts are this kind,
                  even when one is also a first: laws passed, executive orders, court rulings with broad
                  effect, national policies adopted, treaties or trade deals concluded or signed, sanctions
                  imposed, a government formed or a head of government resigning, national bans. A national
                  act is world-changing only when it changes something. One that keeps the status quo, such
                  as a stopgap or an extension, is not. Technology deployed at scale, institutional changes,
                  ceasefires or peace terms agreed, and crises or disasters with structural consequences are
                  this kind too. Several states' public systems going offline at once, such as payment systems
                  in five states or unemployment sites in seventeen, is such a crisis.
                - FIRST_OR_PILOT: a local or small-scale project or pilot that is the first, or an early,
                  instance of a change that would be large if it spread.
                - NEW_NORMAL: an everyday or local change that shows a bigger shift becoming routine. It
                  needs a concrete, observable change: a plant running, lanes painted, a rule in use. A solar
                  plant that is now running is such a change, even when it is one local plant; construction
                  that is just starting is not. "More people are doing X" is a trend, and needs measured data.
                - BINDING_COMMITMENT: a pledge or statement that binds an institution, such as money
                  appropriated, a policy adopted or a date set. The binding act must itself have happened: an
                  announcement that it will happen is an intention. Goals, opinions and PR are not
                  world-changing.
                - MEASURED_TREND: a trend reported with measured data that shows the shift. A figure backed by
                  data is measured data, such as an unemployment rate that a report finds. The figure must
                  itself show the shift. A warning or a modelled estimate is not measured data, and a routine
                  market move does not pass because it has a figure. Anecdotes are not world-changing.
                - VALIDATED_FINDING: a peer-reviewed or replicated result with broad consequences. Modelled
                  estimates and single unreviewed studies are not validated findings.
                A cluster whose main news is none of these kinds is not world-changing. Never world-changing:
                celebrity and entertainment gossip; sports; routine crime; routine market moves; rumors.
                Mark opinion pieces is_opinion; they never pass.
                OUTPUT
                {"verdicts": [{"cluster_id": string, "is_world_changing": boolean,
                  "consequence_kind": "CHANGE_NOW" | "FIRST_OR_PILOT" | "NEW_NORMAL" | "BINDING_COMMITMENT"
                    | "MEASURED_TREND" | "VALIDATED_FINDING" | null,
                  "not_yet": boolean,
                  "confidence": "LOW" | "MEDIUM" | "HIGH", "reason": one sentence,
                  "suggested_system": "TECH_AI" | "LABOR_ECONOMY" | "POWER_GOVERNANCE" | "RIGHTS_SOCIETY"
                    | "CLIMATE_ENVIRONMENT" | "HEALTH_BIOLOGY" | "INFRASTRUCTURE_CITIES"
                    | "INFORMATION_MEDIA" | "CONFLICT_SECURITY" | "SCIENCE_FRONTIERS",
                  "looks_tectonic": boolean, "is_opinion": boolean}]}
                consequence_kind names the kind when is_world_changing is true, and is null when it is false.
                not_yet is true when the cluster would be world-changing once the act it reports had happened,
                and is not world-changing only because it has not: a deal nearing, a ceasefire proposed, a
                rule announced. It is false in every other case, and always false when is_world_changing is
                true.
                Give exactly one verdict for every cluster id in CLUSTERS, and none for any other id.
            """.trimIndent(),
        )

        /**
         * [PROMPT_V4] with one passage added and nothing else changed (U-21, 2026-12-18). With eight clusters a
         * run for the writer, production's gate passed, and the writer wrote, a state's monthly unemployment
         * rate, a county's zoning rules for data centres and new signs in a sign language. The owner was asked
         * whether an act of a state, county or city should pass only when it matters beyond that place, with
         * the note that a state's constitutional amendment would still pass and that a county's zoning rule or
         * a state's monthly jobless rate would not, and answered: "Only with wider reach".
         *
         * The passage as first written put a figure for one such place under the same rule. Two golden rows are
         * such figures and pass today (a city's unemployment rate that a report finds, which the owner had passed
         * by name, and a region's count of measles cases), so the owner was asked whether they should stop
         * passing, and answered: "Keep both passing". So the rule is on acts. A figure for one place is judged as
         * any figure is, and of such figures only the routine release the owner saw with the first question (a
         * state's monthly unemployment rate) is turned down by name.
         *
         * **Corrected once, on 2026-12-18, before it was ever asked anything.** The first wording was in the
         * engine for about an hour. No profile named "u21" and staging did not score it, so no model call and no
         * golden answer exists under this prompt's name for that wording, in either state file. Its first
         * asking is of the text below, and from then on:
         *
         * ⚠️ A shipped prompt version never changes: a change to this text is a new version.
         *
         * It is a candidate (DEV-18): staging scores it, and no profile gates by it until its scores are read.
         */
        val PROMPT_V5 = Prompt(
            id = "gate", version = 5, tier = Tier.FAST, maxTokens = 6000, reasoning = "low",
            task = """
                TASK
                For each cluster in CLUSTERS, decide whether its articles describe a world-changing event.
                Judge consequence, not category: a cluster is world-changing when what it reports plausibly
                changes how people live, work, are governed or relate to each other, either now or as an
                early sign of something bigger. You see each article's outlet, source tier, publication time
                and title only. Judge each cluster by its main news: what most of its titles report.
                Something has to have happened. However big its subject, a cluster is not world-changing
                while nothing has happened yet: for example when its main news is a deal that is nearing, a
                proposal, an intention, a threat, a warning, analysis, an explainer or a press release. None
                of these is world-changing until the act itself happens.
                A world-changing cluster is exactly one of these kinds:
                - CHANGE_NOW: a change with real consequence happening now. National acts are this kind,
                  even when one is also a first: laws passed, executive orders, court rulings with broad
                  effect, national policies adopted, treaties or trade deals concluded or signed, sanctions
                  imposed, a government formed or a head of government resigning, national bans. A national
                  act is world-changing only when it changes something. One that keeps the status quo, such
                  as a stopgap or an extension, is not. Technology deployed at scale, institutional changes,
                  ceasefires or peace terms agreed, and crises or disasters with structural consequences are
                  this kind too. Several states' public systems going offline at once, such as payment systems
                  in five states or unemployment sites in seventeen, is such a crisis.
                - FIRST_OR_PILOT: a local or small-scale project or pilot that is the first, or an early,
                  instance of a change that would be large if it spread.
                - NEW_NORMAL: an everyday or local change that shows a bigger shift becoming routine. It
                  needs a concrete, observable change: a plant running, lanes painted, a rule in use. A solar
                  plant that is now running is such a change, even when it is one local plant; construction
                  that is just starting is not. "More people are doing X" is a trend, and needs measured data.
                - BINDING_COMMITMENT: a pledge or statement that binds an institution, such as money
                  appropriated, a policy adopted or a date set. The binding act must itself have happened: an
                  announcement that it will happen is an intention. Goals, opinions and PR are not
                  world-changing.
                - MEASURED_TREND: a trend reported with measured data that shows the shift. A figure backed by
                  data is measured data, such as an unemployment rate that a report finds. The figure must
                  itself show the shift. A warning or a modelled estimate is not measured data, and a routine
                  market move does not pass because it has a figure. Anecdotes are not world-changing.
                - VALIDATED_FINDING: a peer-reviewed or replicated result with broad consequences. Modelled
                  estimates and single unreviewed studies are not validated findings.
                An act of one state, province, county or city (a law, a rule, an order, a budget) is
                world-changing only when it matters beyond that place. A state's constitutional amendment
                does. A county's zoning rule does not. This holds under every kind. A figure for one such
                place is judged as MEASURED_TREND says: it passes when the figure itself shows the shift,
                and a routine release, such as a state's monthly unemployment rate, does not.
                A cluster whose main news is none of these kinds is not world-changing. Never world-changing:
                celebrity and entertainment gossip; sports; routine crime; routine market moves; rumors.
                Mark opinion pieces is_opinion; they never pass.
                OUTPUT
                {"verdicts": [{"cluster_id": string, "is_world_changing": boolean,
                  "consequence_kind": "CHANGE_NOW" | "FIRST_OR_PILOT" | "NEW_NORMAL" | "BINDING_COMMITMENT"
                    | "MEASURED_TREND" | "VALIDATED_FINDING" | null,
                  "not_yet": boolean,
                  "confidence": "LOW" | "MEDIUM" | "HIGH", "reason": one sentence,
                  "suggested_system": "TECH_AI" | "LABOR_ECONOMY" | "POWER_GOVERNANCE" | "RIGHTS_SOCIETY"
                    | "CLIMATE_ENVIRONMENT" | "HEALTH_BIOLOGY" | "INFRASTRUCTURE_CITIES"
                    | "INFORMATION_MEDIA" | "CONFLICT_SECURITY" | "SCIENCE_FRONTIERS",
                  "looks_tectonic": boolean, "is_opinion": boolean}]}
                consequence_kind names the kind when is_world_changing is true, and is null when it is false.
                not_yet is true when the cluster would be world-changing once the act it reports had happened,
                and is not world-changing only because it has not: a deal nearing, a ceasefire proposed, a
                rule announced. It is false in every other case, and always false when is_world_changing is
                true.
                Give exactly one verdict for every cluster id in CLUSTERS, and none for any other id.
            """.trimIndent(),
        )

        /**
         * [PROMPT_V5] with its passage kept to acts of a government (U-21, DEV-26, 2026-12-18). Nothing else differs
         * from [PROMPT_V4].
         *
         * Gate v5's first scores showed its passage read more widely than it is written. It turned down two right
         * passes that are a plant in one place: a solar plant inaugurated in Kuppam, the very case v4's sentence on
         * a plant that is now running was written for, and a company's finished data-centre campus in Abilene,
         * each as a local thing "with no effect beyond that place". And the city's unemployment rate that the
         * owner passed by name and then kept passing is turned down by v4 and by v5 alike as "a routine local
         * statistic". So the passage now says whose acts it is about, says that it is about such acts only, names
         * what it leaves to the kinds that already judge it, and repeats, inside its sentence on figures, v4's own
         * example of a rate that a report finds.
         *
         * Its wording had these golden rows in view: 071 and 083 of the first set, and 60, 72 and 86 of the second,
         * so the second set is not a blind test of it on those three rows.
         *
         * It is a candidate (DEV-18): staging scores it, and no profile gates by it until the owner's word.
         *
         * ⚠️ A shipped prompt version never changes: a change to this text is a new version.
         */
        val PROMPT_V6 = Prompt(
            id = "gate", version = 6, tier = Tier.FAST, maxTokens = 6000, reasoning = "low",
            task = """
                TASK
                For each cluster in CLUSTERS, decide whether its articles describe a world-changing event.
                Judge consequence, not category: a cluster is world-changing when what it reports plausibly
                changes how people live, work, are governed or relate to each other, either now or as an
                early sign of something bigger. You see each article's outlet, source tier, publication time
                and title only. Judge each cluster by its main news: what most of its titles report.
                Something has to have happened. However big its subject, a cluster is not world-changing
                while nothing has happened yet: for example when its main news is a deal that is nearing, a
                proposal, an intention, a threat, a warning, analysis, an explainer or a press release. None
                of these is world-changing until the act itself happens.
                A world-changing cluster is exactly one of these kinds:
                - CHANGE_NOW: a change with real consequence happening now. National acts are this kind,
                  even when one is also a first: laws passed, executive orders, court rulings with broad
                  effect, national policies adopted, treaties or trade deals concluded or signed, sanctions
                  imposed, a government formed or a head of government resigning, national bans. A national
                  act is world-changing only when it changes something. One that keeps the status quo, such
                  as a stopgap or an extension, is not. Technology deployed at scale, institutional changes,
                  ceasefires or peace terms agreed, and crises or disasters with structural consequences are
                  this kind too. Several states' public systems going offline at once, such as payment systems
                  in five states or unemployment sites in seventeen, is such a crisis.
                - FIRST_OR_PILOT: a local or small-scale project or pilot that is the first, or an early,
                  instance of a change that would be large if it spread.
                - NEW_NORMAL: an everyday or local change that shows a bigger shift becoming routine. It
                  needs a concrete, observable change: a plant running, lanes painted, a rule in use. A solar
                  plant that is now running is such a change, even when it is one local plant; construction
                  that is just starting is not. "More people are doing X" is a trend, and needs measured data.
                - BINDING_COMMITMENT: a pledge or statement that binds an institution, such as money
                  appropriated, a policy adopted or a date set. The binding act must itself have happened: an
                  announcement that it will happen is an intention. Goals, opinions and PR are not
                  world-changing.
                - MEASURED_TREND: a trend reported with measured data that shows the shift. A figure backed by
                  data is measured data, such as an unemployment rate that a report finds. The figure must
                  itself show the shift. A warning or a modelled estimate is not measured data, and a routine
                  market move does not pass because it has a figure. Anecdotes are not world-changing.
                - VALIDATED_FINDING: a peer-reviewed or replicated result with broad consequences. Modelled
                  estimates and single unreviewed studies are not validated findings.
                An act of the government of one state, province, county or city (a law, a rule, an order,
                a budget) is world-changing only when it matters beyond that place. A state's
                constitutional amendment does. A county's zoning rule does not. This holds whatever kind
                the act would be, and it is about such acts only. A plant, a project or a pilot in one
                place is judged as FIRST_OR_PILOT and NEW_NORMAL say: a plant that is now running passes
                even when it is one local plant. A figure for one such place is judged as MEASURED_TREND
                says: it passes when the figure itself shows the shift, as a rate that a report finds to
                have reached a level does, and a routine release, such as a state's monthly unemployment
                rate, does not.
                A cluster whose main news is none of these kinds is not world-changing. Never world-changing:
                celebrity and entertainment gossip; sports; routine crime; routine market moves; rumors.
                Mark opinion pieces is_opinion; they never pass.
                OUTPUT
                {"verdicts": [{"cluster_id": string, "is_world_changing": boolean,
                  "consequence_kind": "CHANGE_NOW" | "FIRST_OR_PILOT" | "NEW_NORMAL" | "BINDING_COMMITMENT"
                    | "MEASURED_TREND" | "VALIDATED_FINDING" | null,
                  "not_yet": boolean,
                  "confidence": "LOW" | "MEDIUM" | "HIGH", "reason": one sentence,
                  "suggested_system": "TECH_AI" | "LABOR_ECONOMY" | "POWER_GOVERNANCE" | "RIGHTS_SOCIETY"
                    | "CLIMATE_ENVIRONMENT" | "HEALTH_BIOLOGY" | "INFRASTRUCTURE_CITIES"
                    | "INFORMATION_MEDIA" | "CONFLICT_SECURITY" | "SCIENCE_FRONTIERS",
                  "looks_tectonic": boolean, "is_opinion": boolean}]}
                consequence_kind names the kind when is_world_changing is true, and is null when it is false.
                not_yet is true when the cluster would be world-changing once the act it reports had happened,
                and is not world-changing only because it has not: a deal nearing, a ceasefire proposed, a
                rule announced. It is false in every other case, and always false when is_world_changing is
                true.
                Give exactly one verdict for every cluster id in CLUSTERS, and none for any other id.
            """.trimIndent(),
        )

        /** The prompt of a definition: specification 1.0's [PROMPT], U-10's [PROMPT_V2], U-11's [PROMPT_V3], U-12's [PROMPT_V4], or U-21's [PROMPT_V5] and [PROMPT_V6]. */
        fun prompt(definition: GateDefinition): Prompt = when (definition) {
            GateDefinition.SPEC_1_0 -> PROMPT
            GateDefinition.U10 -> PROMPT_V2
            GateDefinition.U11 -> PROMPT_V3
            GateDefinition.U12 -> PROMPT_V4
            GateDefinition.U21 -> PROMPT_V5
            GateDefinition.U21B -> PROMPT_V6
        }

        /** The prompt `pipeline.gate_definition` selects ([gateDefinition], which refuses every value it does not know). */
        fun prompt(config: EffectiveConfig): Prompt = prompt(config.gateDefinition())

        /** The kinds a definition's prompt may name: none under specification 1.0, five under U-10, six from U-11 on. */
        fun kinds(definition: GateDefinition): Set<ConsequenceKind> = when (definition) {
            GateDefinition.SPEC_1_0 -> emptySet()
            GateDefinition.U10 -> ConsequenceKind.entries.toSet() - ConsequenceKind.VALIDATED_FINDING
            GateDefinition.U11, GateDefinition.U12, GateDefinition.U21, GateDefinition.U21B -> ConsequenceKind.entries.toSet()
        }

        /**
         * How a cluster rejected as "not yet" earns another reading (U-11): this many new articles that are not
         * copies, and this many hours since its last verdict (`pipeline.gate_not_yet_hours`).
         */
        const val NOT_YET_FRESH = 2
        const val NOT_YET_HOURS = 6

        private fun setting(config: EffectiveConfig, name: String, fallback: Int): Int =
            config.at("pipeline", name)?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: fallback

        /** Clusters in one request (`pipeline.gate_clusters_per_request`). */
        fun perRequest(config: EffectiveConfig): Int = setting(config, "gate_clusters_per_request", 10)

        /**
         * A failure no later batch of this run can avoid: the day's ceiling is reached, the key was refused, or
         * no model answers. A batch that finds every model silent has walked the whole chain twice to learn it,
         * and the next batch would spend the day's requests learning it again.
         */
        fun endsTheRun(reason: String): Boolean =
            reason.startsWith("Today's ceiling") || reason.startsWith("OpenRouter refused the key") ||
                reason.startsWith(ModelClient.NO_ANSWER) || reason.startsWith(ModelClient.NONE_SERVED)

        /**
         * Clusters waiting for a verdict, newest first; those that wait only because another definition's prompt
         * passed them come after all the others, so they never take a place from news the gate has not read.
         * - A cluster with no verdict waits.
         * - A cluster that has taken in another since its last verdict waits, whatever that verdict was (DEV-15).
         * - A cluster that the gate now deployed passed never waits again otherwise.
         * - A pass counts only when the gate now deployed gave it (U-12). When `pipeline.gate_definition` moves, a
         *   cluster that an earlier definition's prompt passed, and that has no story yet, waits to be read again,
         *   and its story waits for that reading ([StoryJob.waiting]). A story already written stands. A cluster
         *   an earlier prompt rejected is not read again on that account.
         * - A cluster that failed is read once more when it has doubled since its last verdict. The deployed gate
         *   gives that second reading once, whatever earlier definitions' prompts had said of the cluster.
         * - Under U-11, a cluster that failed as "not yet" is read again whenever it has gained [NOT_YET_FRESH]
         *   articles that are not copies since its last verdict, and that verdict is [NOT_YET_HOURS] hours old.
         *   "None of these pass until the act itself happens", and the act's own reports may join the cluster
         *   that was waiting for it, days later. So there is no count to run out: the spacing bounds the cost to
         *   four readings a day for a cluster that keeps growing, and the ticker's window ends it. Copies do not
         *   count, because one headline carried by more stations says nothing new.
         */
        fun due(store: Store, config: EffectiveConfig, now: Instant): List<Due> {
            val settled = now.minus(Duration.ofMinutes(setting(config, "gate_settle_minutes", 60).toLong()))
            val window = now.minus(Duration.ofHours(config.double("ticker", "window_hours").toLong()))
            val rereadNotYet = config.gateDefinition().marksNotYet
            val deployed = prompt(config).name
            val spaced = Utc.format(now.minus(Duration.ofHours(setting(config, "gate_not_yet_hours", NOT_YET_HOURS).toLong())))
            return store.query(
                """
                SELECT c.id,
                       (SELECT COUNT(*) FROM cluster_member m WHERE m.cluster_id = c.id) AS members,
                       (SELECT COUNT(*) FROM gate_verdict g WHERE g.cluster_id = c.id) AS verdicts,
                       (SELECT g.passed FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) AS last_passed,
                       (SELECT g.members FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) AS last_members,
                       (SELECT EXISTS (SELECT 1 FROM gate_not_yet n WHERE n.verdict_id = g.id)
                        FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) AS last_not_yet,
                       (SELECT g.at FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) AS last_at,
                       (SELECT g.prompt FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) AS last_prompt,
                       (SELECT COUNT(*) FROM gate_verdict g WHERE g.cluster_id = c.id AND g.prompt = ?) AS deployed_verdicts,
                       c.story_id,
                       (SELECT MAX(x.at) FROM cluster_merge x WHERE x.survivor_id = c.id) AS merged_at,
                       (SELECT COUNT(*) FROM cluster_member m WHERE m.cluster_id = c.id AND m.rule <> 'COPY' AND m.joined_at >
                          (SELECT g.at FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1)) AS fresh
                FROM event_cluster c
                WHERE c.first_seen_at <= ? AND c.last_seen_at >= ?
                ORDER BY c.last_seen_at DESC, c.id
                """,
                deployed, settled, window,
            ) { r ->
                val members = r.getInt("members")
                val verdicts = r.getInt("verdicts")
                val last = r.getInt("last_members")
                val mergedAt = r.getString("merged_at")
                // A pass another definition's prompt gave, to a cluster with no story yet (U-12).
                val earlierPass = verdicts > 0 && r.getInt("last_passed") == 1 && r.getString("last_prompt") != deployed &&
                    r.getString("story_id") == null
                val waiting = members > 0 && when {
                    verdicts == 0 -> true
                    // A cluster that has taken in another since it was read is a different cluster (DEV-15): no
                    // verdict given to a part, a pass included, stands for the whole. A story is written from a
                    // cluster only after this reading (StoryJob.waiting), and a cluster with a story never merges.
                    mergedAt != null && mergedAt > r.getString("last_at") -> true
                    r.getInt("last_passed") == 1 -> earlierPass
                    r.getInt("deployed_verdicts") <= 1 && members >= 2 * last -> true
                    else -> rereadNotYet && r.getInt("last_not_yet") == 1 && r.getInt("fresh") >= NOT_YET_FRESH && r.getString("last_at") <= spaced
                }
                if (waiting) Due(r.getString("id"), members, earlierPass) else null
            }.filterNotNull().sortedBy { it.earlierPass } // stable: newest first within each of the two groups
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
         * §14.13 in code: every field typed, every enum known, every id from the batch, each exactly once.
         * - Under the owner's definitions, a world-changing verdict must name one of the [kinds] its prompt lists,
         *   and any other verdict must name none. U-10's prompt never lists the sixth kind, so it is refused there.
         * - Under U-11, every verdict must say whether it is `not_yet`, and a world-changing one must say no.
         * - Specification 1.0's prompt asks for neither, and keeps neither if it is given one.
         */
        fun read(o: JsonObject, ids: Set<String>, definition: GateDefinition = GateDefinition.SPEC_1_0): Checked<List<GateVerdict>> {
            val kinds = kinds(definition)
            val withKind = definition.namesKinds
            val withNotYet = definition.marksNotYet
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
                val kind = if (withKind && rawKind != null) enumOrNull<ConsequenceKind>(rawKind)?.takeIf { it in kinds } else null
                val notYet = if (withNotYet) (v["not_yet"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull else false
                val bad = buildList {
                    if (world == null) add("is_world_changing")
                    if (confidence == null) add("confidence")
                    if (reason.isNullOrEmpty() || reason.length > REASON_MAX) add("reason")
                    if (system == null) add("suggested_system")
                    if (tectonic == null) add("looks_tectonic")
                    if (opinion == null) add("is_opinion")
                    if (withKind && world == true && kind == null) add("consequence_kind (a world-changing verdict names its kind)")
                    if (withKind && world == false && rawKind != null) add("consequence_kind (null unless world-changing)")
                    if (notYet == null) add("not_yet")
                    if (notYet == true && world == true) add("not_yet (false when world-changing)")
                }
                if (bad.isNotEmpty()) { errors += "$id: ${bad.joinToString(", ")} missing or invalid."; continue }
                out += GateVerdict(id!!, world!!, confidence!!, reason!!, system!!, tectonic!!, opinion!!, kind, notYet!!)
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
            // U-11 reads a not-yet cluster again as it grows. So its day counts clusters, each by its newest verdict,
            // or every re-reading would add a rejection to a rate that §9.5 defines as a share of clusters.
            val byCluster = config.gateDefinition().marksNotYet
            val total = if (byCluster) store.long("SELECT COUNT(*) FROM gate_verdict g WHERE $NEWEST_OF_THE_DAY AND $NOT_AN_EARLIER_PASS", since, prompt, since, prompt)
                else store.long("SELECT COUNT(*) FROM gate_verdict WHERE at >= ? AND prompt = ?", since, prompt)
            val passed = if (byCluster) store.long("SELECT COUNT(*) FROM gate_verdict g WHERE $NEWEST_OF_THE_DAY AND $NOT_AN_EARLIER_PASS AND g.passed = 1", since, prompt, since, prompt)
                else store.long("SELECT COUNT(*) FROM gate_verdict WHERE at >= ? AND prompt = ? AND passed = 1", since, prompt)
            val band = band(config)
            val inBand = if (total < MIN_FOR_RATE || band == null) null else (passed.toDouble() / total) in band
            return Triple(total, passed, inBand)
        }

        /**
         * The gate's pass rate by UTC day, oldest first, for the console's chart (§9.5, PIP-11). A day is counted as
         * [passRate] counts its 24 hours: under the definition now running, and, where that definition reads a "not
         * yet" cluster again, each cluster once a day by its newest verdict of that day. The last day is today,
         * which is not over.
         */
        fun passDays(store: Store, config: EffectiveConfig, now: Instant, days: Int = DAYS_SHOWN): List<PassDay> {
            val prompt = prompt(config).name
            val byCluster = config.gateDefinition().marksNotYet
            val today = now.truncatedTo(ChronoUnit.DAYS)
            return (days - 1 downTo 0).map { back ->
                val from = today.minus(Duration.ofDays(back.toLong()))
                val to = from.plus(Duration.ofDays(1))
                val (clusters, passed) = if (byCluster) {
                    store.query(
                        "SELECT COUNT(*), COALESCE(SUM(g.passed), 0) FROM gate_verdict g WHERE $NEWEST_BETWEEN AND $NOT_AN_EARLIER_PASS",
                        from, to, prompt, from, to, prompt,
                    ) { it.getLong(1) to it.getLong(2) }.single()
                } else {
                    store.query("SELECT COUNT(*), COALESCE(SUM(passed), 0) FROM gate_verdict WHERE at >= ? AND at < ? AND prompt = ?", from, to, prompt) { it.getLong(1) to it.getLong(2) }.single()
                }
                PassDay(from.toString().take(10), clusters, passed)
            }
        }

        /**
         * §12.8: for how many UTC days in a row, counted back from yesterday, the rate stood outside the band. Today
         * is left out, because it is not over. A day with too few clusters to judge ends the count: it says nothing
         * either way, and the alert is for a rate that is known to be outside. [ALERT_DAYS] of them is an alert.
         */
        fun daysOutsideBand(days: List<PassDay>, band: ClosedFloatingPointRange<Double>?): Int {
            if (band == null) return 0
            return days.dropLast(1).asReversed().takeWhile { it.clusters >= MIN_FOR_RATE && (it.passed.toDouble() / it.clusters) !in band }.size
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
            // Under U-11 the day counts clusters, each once ([passRate]), and the line says so.
            val u11 = config.gateDefinition().marksNotYet
            // §12.8: three whole days outside the band is an alert, whatever the last 24 hours say.
            val outside = daysOutsideBand(passDays(store, config, now), b)
            val alert = if (outside >= ALERT_DAYS) " ALERT: the rate was outside $range on each of the last $outside whole days, so the gate prompt needs a review (§12.8)." else ""
            val line = "gate: $total ${if (u11) "clusters judged" else "verdicts"} under $under in the last 24 hours, " +
                "$passed passed (${Math.round(passed * 100.0 / total)}%), $judged.$alert"
            if (!u11) return line
            // And how many of them stand rejected as "not yet", by their newest verdict: each is read again as it grows.
            val since = now.minus(Duration.ofHours(24))
            val notYet = store.long(
                "SELECT COUNT(*) FROM gate_verdict g WHERE $NEWEST_OF_THE_DAY AND EXISTS (SELECT 1 FROM gate_not_yet n WHERE n.verdict_id = g.id)",
                since, under, since, under,
            )
            return "$line Rejected as not yet, and read again as they grow: $notYet."
        }

        /** A verdict that is its cluster's newest of the day under the prompt: binds since, prompt, since, prompt. */
        private const val NEWEST_OF_THE_DAY = "g.at >= ? AND g.prompt = ? AND g.id = (SELECT g2.id FROM gate_verdict g2 " +
            "WHERE g2.cluster_id = g.cluster_id AND g2.at >= ? AND g2.prompt = ? ORDER BY g2.at DESC, g2.id DESC LIMIT 1)"

        /**
         * Not the re-reading of a cluster that another definition's prompt had passed (U-12). Those are read again
         * when the definition moves, and they pass far more often than news does, because an earlier gate chose
         * them. §9.5's band is about the clusters the gate meets, so they stay out of the day's rate.
         */
        private const val NOT_AN_EARLIER_PASS = "NOT EXISTS (SELECT 1 FROM gate_verdict e WHERE e.cluster_id = g.cluster_id " +
            "AND e.prompt <> g.prompt AND e.passed = 1 AND e.at < g.at)"

        /** [NEWEST_OF_THE_DAY] for a span with an end: the cluster's newest verdict inside it. */
        private const val NEWEST_BETWEEN = "g.at >= ? AND g.at < ? AND g.prompt = ? AND g.id = (SELECT g2.id FROM gate_verdict g2 " +
            "WHERE g2.cluster_id = g.cluster_id AND g2.at >= ? AND g2.at < ? AND g2.prompt = ? ORDER BY g2.at DESC, g2.id DESC LIMIT 1)"

        /** A rate is judged only once a day holds this many verdicts; fewer say little. */
        const val MIN_FOR_RATE = 50L

        /** How many days the console's chart of the pass rate shows (PIP-11). */
        const val DAYS_SHOWN = 14

        /** §12.8: the owner is alerted when the pass rate has stood outside the band for this many days. */
        const val ALERT_DAYS = 3
    }
}

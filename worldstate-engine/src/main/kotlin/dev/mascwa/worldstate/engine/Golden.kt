package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.GoldenSummary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.security.MessageDigest
import java.time.Duration
import java.util.Locale

/**
 * One case of the gate's golden set: a cluster's articles as the gate saw them, and the reference verdict.
 * A world-changing case may name its [kind], and any other case may say whether it is [notYet] (U-11): nothing has
 * happened yet. The set's score is on [worldChanging] alone (§21.2); the other two are read here so that a mistyped
 * one is refused, and they are scored from the state file.
 */
class GateCase(
    val id: String,
    val articles: List<GateArticle>,
    val worldChanging: Boolean,
    val kind: ConsequenceKind? = null,
    val notYet: Boolean? = null,
)

/**
 * The gate's golden set (§21.2: 200 clusters, scored on precision and recall for "world-changing").
 *
 * - **Who answers.** Claude Code drafts the labels, the owner corrects them, and the corrected file is the
 *   reference (TST-02). [reviewed] says which one this is, and every score says so too.
 * - **What it holds.** Headlines, outlets, tiers and times only (F-02), exactly as the gate receives them.
 * - **[inputs]** fingerprints the ids and articles, not the verdicts. A corrected reference keeps the answers
 *   already given; a changed input is a new run.
 */
class GateSet(val name: String, val reviewed: Boolean, val cases: List<GateCase>) {

    val reference: Map<String, Boolean> get() = cases.associate { it.id to it.worldChanging }

    val inputs: String get() = GoldenRuns.fingerprint(GateJob.inputOf(cases.map { it.id to it.articles }))

    companion object {
        /** The gate set drawn on 2026-12-13 (`resources/worldstate/golden/gate-v1.json`). */
        const val GATE_V1 = "gate-v1"

        /**
         * The set drawn on 2026-12-16 from production's state (`gate-fresh-v1.json`, U-12): 96 clusters labelled
         * blind before `prompt.gate.v4` was in the engine, so no gate prompt was written after them.
         */
        const val GATE_FRESH_V1 = "gate-fresh-v1"

        /**
         * The sets staging runs, in this order, inside one allowance of requests a run. The fresh set comes first:
         * the first set's rows are where the later prompts' examples come from, so a prompt's score there is partly
         * its own echo, and the fresh set is the evidence (DEV-18).
         */
        val BUNDLED = listOf(GATE_FRESH_V1, GATE_V1)

        /** At most as many articles as the gate reads per cluster. */
        private const val MAX_ARTICLES = 8

        /** Reads a set strictly: a malformed case is an error, never a case quietly left out. */
        fun parse(text: String): GateSet {
            val root = Json.parseToJsonElement(text) as? JsonObject ?: throw IllegalArgumentException("A golden set is a JSON object.")
            val name = root.string("set") ?: throw IllegalArgumentException("The set has no name.")
            val reviewed = (root["reviewed"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                ?: throw IllegalArgumentException("$name: reviewed must be true or false.")
            val list = root["cases"] as? JsonArray ?: throw IllegalArgumentException("$name: cases must be an array.")
            require(list.isNotEmpty()) { "$name has no cases." }
            val seen = HashSet<String>()
            val cases = list.mapIndexed { i, e ->
                val o = e as? JsonObject ?: throw IllegalArgumentException("$name: case $i is not an object.")
                val id = o.string("id") ?: throw IllegalArgumentException("$name: case $i has no id.")
                require(seen.add(id)) { "$name: $id appears twice." }
                val verdict = (o["world_changing"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                    ?: throw IllegalArgumentException("$name: $id has no world_changing verdict.")
                val articles = (o["articles"] as? JsonArray ?: throw IllegalArgumentException("$name: $id has no articles.")).map { a ->
                    val ao = a as? JsonObject ?: throw IllegalArgumentException("$name: $id has an article that is not an object.")
                    GateArticle(
                        ao.string("outlet") ?: throw IllegalArgumentException("$name: $id has an article with no outlet."),
                        ao.string("tier") ?: throw IllegalArgumentException("$name: $id has an article with no tier."),
                        ao.string("published_at") ?: throw IllegalArgumentException("$name: $id has an article with no time."),
                        ao.string("title") ?: throw IllegalArgumentException("$name: $id has an article with no title."),
                    )
                }
                require(articles.size in 1..MAX_ARTICLES) { "$name: $id has ${articles.size} articles; the gate reads 1 to $MAX_ARTICLES." }
                val kind = o["kind"]?.takeUnless { it is JsonNull }?.let { e ->
                    val k = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ConsequenceKind.entries.firstOrNull { it.name == k }
                        ?: throw IllegalArgumentException("$name: $id names the kind $e, which is not one of the gate's.")
                }
                require(kind == null || verdict) { "$name: $id names a kind, but only a world-changing case has one." }
                val notYet = o["not_yet"]?.takeUnless { it is JsonNull }?.let { e ->
                    (e as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                        ?: throw IllegalArgumentException("$name: $id: not_yet must be true or false.")
                }
                require(notYet != true || !verdict) { "$name: $id is world-changing, so it cannot be \"not yet\"." }
                GateCase(id, articles, verdict, kind, notYet)
            }
            return GateSet(name, reviewed, cases)
        }

        /** A set bundled with the engine, or null when there is none of that name. */
        fun bundled(name: String): GateSet? =
            GateSet::class.java.getResourceAsStream("/worldstate/golden/$name.json")?.use { parse(it.readBytes().toString(Charsets.UTF_8)) }

        private fun JsonObject.string(key: String): String? =
            (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/**
 * The bookkeeping every golden set shares (V7): a run is one set's inputs under one prompt version and one model,
 * and its answers are kept per case, so a corrected reference is rescored without a request.
 */
object GoldenRuns {

    /** What identifies a set's inputs: the first 16 hex digits of the SHA-256 of the requests' own text. */
    fun fingerprint(inputs: String): String =
        MessageDigest.getInstance("SHA-256").digest(inputs.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }.take(16)

    fun open(store: Store, set: String, inputs: String, prompt: Prompt, model: String, context: JobContext): Long {
        store.execute(
            "INSERT OR IGNORE INTO golden_run (set_name, inputs, prompt, model, started_at) VALUES (?, ?, ?, ?, ?)",
            set, inputs, prompt.name, model, context.now(),
        )
        return find(store, set, inputs, prompt, model)!!
    }

    fun find(store: Store, set: String, inputs: String, prompt: Prompt, model: String): Long? = store.query(
        "SELECT id FROM golden_run WHERE set_name = ? AND inputs = ? AND prompt = ? AND model = ?",
        set, inputs, prompt.name, model,
    ) { it.getLong(1) }.firstOrNull()

    fun answers(store: Store, run: Long): Map<String, Boolean> =
        store.query("SELECT case_id, passed FROM golden_prediction WHERE run_id = ?", run) { it.getString(1) to (it.getInt(2) == 1) }.toMap()
}

/** Agreement on one yes-or-no question against a reference: §21.2's precision and recall. */
class BinaryScore(val truePositives: Int, val falsePositives: Int, val falseNegatives: Int, val trueNegatives: Int) {

    val answered: Int get() = truePositives + falsePositives + falseNegatives + trueNegatives

    /** Of the cases called yes, the share that are yes; null when none was called yes. */
    val precision: Double? get() = (truePositives + falsePositives).takeIf { it > 0 }?.let { truePositives.toDouble() / it }

    /** Of the cases that are yes, the share called yes; null when the reference holds none. */
    val recall: Double? get() = (truePositives + falseNegatives).takeIf { it > 0 }?.let { truePositives.toDouble() / it }

    companion object {
        /** Counts only the cases both sides answer: a case with no answer is neither right nor wrong. */
        fun of(reference: Map<String, Boolean>, predicted: Map<String, Boolean>): BinaryScore {
            var tp = 0
            var fp = 0
            var fn = 0
            var tn = 0
            for ((id, truth) in reference) {
                val call = predicted[id] ?: continue
                when {
                    call && truth -> tp++
                    call -> fp++
                    truth -> fn++
                    else -> tn++
                }
            }
            return BinaryScore(tp, fp, fn, tn)
        }
    }
}

/**
 * Runs the gate's golden sets through the gate prompt as deployed, and keeps every answer (TST-03, LLM-10).
 *
 * - **Where.** Only where `golden.run` is on, which is staging. Production's daily requests are for
 *   stories.
 * - **When.** Once for each set, prompt version and the tier's configured model. A new prompt version
 *   or a new model is a new run of every set.
 * - **Which prompts.** The deployed definition's, then those of any other definition `golden.also_definitions`
 *   names ([definitions]): an earlier one, or a candidate that no environment gates by yet.
 * - **Bounded.** A run sends at most `golden.requests_per_run` requests, inside the day's ceiling, and
 *   the next run carries on from the cases still unanswered. The sets share that allowance, in the order they
 *   are bundled, and each set is finished under every definition before the next begins.
 * - **Scored every run.** The kept answers are scored against the current reference, so the owner's
 *   corrections are rescored without a request.
 */
class GoldenGateJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val load: () -> List<GateSet>,
) : Job {

    override fun run(context: JobContext): JobResult {
        val config = context.config
        if (!enabled(config)) return JobResult(skipped = "Golden sets run only where golden.run is on (staging).")
        val sets = load()
        if (sets.isEmpty()) return JobResult(skipped = "No gate golden set is bundled.")
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        // The definition the gate runs here is the one each set measures first (LLM-10): U-11's prompt under "u11".
        // Then any other definition golden.also_definitions names: an earlier one, so that a prompt no longer
        // deployed still has a score on the model that answers today, or a candidate the owner has not moved to.
        val definitions = definitions(config)
        val model = ModelClient.chain(config, GateJob.prompt(definitions.first()).tier).firstOrNull()
            ?: return JobResult(skipped = "No free model is configured, and the daily stop is US\$0.")
        val store = context.store
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        var predicted = 0L
        var refused = 0L
        var left = requestsPerRun(config)
        var stopped = false
        for (set in sets) for (definition in definitions) {
            if (stopped || left <= 0) break
            val prompt = GateJob.prompt(definition)
            val run = GoldenRuns.open(store, set.name, set.inputs, prompt, model, context)
            val answered = GoldenRuns.answers(store, run).keys
            for (batch in set.cases.filter { it.id !in answered }.chunked(GateJob.perRequest(config)).take(left)) {
                if (context.expired()) { stopped = true; break }
                left--
                val ids = batch.map { it.id }.toSet()
                // Only the model the run is named for may answer: a fallback's answers would be scored as this model's.
                when (val answer = client.askOnly(model, prompt, GateJob.inputOf(batch.map { it.id to it.articles }), { GateJob.read(it, ids, definition) })) {
                    is Answer.Ok -> store.transaction {
                        for (v in answer.value) {
                            store.execute(
                                "INSERT OR IGNORE INTO golden_prediction (run_id, case_id, passed, model, at) VALUES (?, ?, ?, ?, ?)",
                                run, v.clusterId, v.passed, answer.model, context.now(),
                            )
                            // Beside each answer (V8): its kind, when the prompt names one, and its reason, for the reviewer.
                            store.execute(
                                "INSERT OR IGNORE INTO golden_detail (run_id, case_id, kind, reason) VALUES (?, ?, ?, ?)",
                                run, v.clusterId, v.kind?.name, v.reason,
                            )
                            // And whether the answer called the cluster "not yet" (V9), which only U-11's prompt asks.
                            if (v.notYet) store.execute("INSERT OR IGNORE INTO golden_not_yet (run_id, case_id) VALUES (?, ?)", run, v.clusterId)
                            predicted++
                        }
                    }
                    is Answer.Failed -> {
                        refused++
                        context.log("golden: a batch of ${batch.size} of ${set.name} was left for the next run: ${answer.reason}")
                        if (GateJob.endsTheRun(answer.reason)) stopped = true
                    }
                }
                if (stopped) break
            }
        }
        // Read back from the store, so a set or a definition this run never reached still shows what it holds.
        fun answeredUnder(definition: GateDefinition): Long = sets.sumOf { set ->
            GoldenRuns.find(store, set.name, set.inputs, GateJob.prompt(definition), model)?.let { GoldenRuns.answers(store, it).size.toLong() } ?: 0L
        }
        val counts = sortedMapOf(
            "cases" to sets.sumOf { it.cases.size }.toLong(), "answered" to answeredUnder(definitions.first()), "predicted" to predicted,
            "refused_batches" to refused, "requests" to client.requests,
        )
        // Where other definitions are run too, how far each has got: the first count stays the deployed prompt's.
        // Every count is over all the sets; the run's golden lines give each set's own.
        for (definition in definitions.drop(1)) counts["answered_${definition.key.replace('-', '_').replace('.', '_')}"] = answeredUnder(definition)
        return JobResult(counts)
    }

    companion object {
        const val NAME = "golden_gate"

        /** Twenty batches at about a minute each on the free models that answer today (DEV-16). Staging only. */
        val TIMEOUT: Duration = Duration.ofMinutes(20)

        /** §21.2's targets for the gate set. */
        const val PRECISION_TARGET = 0.80
        const val RECALL_TARGET = 0.70

        private const val REQUESTS_PER_RUN = 20

        fun load(): List<GateSet> = GateSet.BUNDLED.mapNotNull { GateSet.bundled(it) }

        fun enabled(config: EffectiveConfig): Boolean = config.boolean("golden", "run", default = false)

        fun requestsPerRun(config: EffectiveConfig): Int =
            config.at("golden", "requests_per_run")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: REQUESTS_PER_RUN

        /**
         * The definitions each set is run under: the one this environment gates by, then any others that
         * `golden.also_definitions` names, each once. Two uses, and neither moves the live gate:
         * - when a model is withdrawn, the prompts that are not deployed lose their only score with it, and naming
         *   their definitions here scores them again on the model that answers (DEV-16);
         * - a candidate definition is scored beside the deployed one before any environment gates by it (DEV-18).
         */
        fun definitions(config: EffectiveConfig): List<GateDefinition> {
            val live = config.gateDefinition()
            val also = config.at("golden", "also_definitions") ?: return listOf(live)
            val list = also as? JsonArray ?: throw ConfigError("golden.also_definitions must be a list of gate definitions, not $also.")
            val known = GateDefinition.entries.joinToString(", ") { "\"${it.key}\"" }
            val named = list.map { e ->
                val key = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
                GateDefinition.entries.firstOrNull { it.key == key }
                    ?: throw ConfigError("golden.also_definitions names $e, which is not a gate definition. They are: $known.")
            }
            return (listOf(live) + named).distinct()
        }

        /**
         * Each set's score under each of [definitions], set by set in the order given and the deployed prompt's
         * first; empty where golden sets do not run.
         */
        fun summaries(store: Store, config: EffectiveConfig, sets: List<GateSet>): List<GoldenSummary> {
            if (sets.isEmpty() || !enabled(config)) return emptyList()
            // A refused definition fails the gate job loudly; here it only leaves the lines out.
            val definitions = runCatching { definitions(config) }.getOrNull() ?: return emptyList()
            return sets.flatMap { set -> definitions.mapNotNull { summary(store, config, set, it) } }
        }

        /** The set's score for the deployed prompt and the tier's model, or null where golden sets do not run. */
        fun summary(store: Store, config: EffectiveConfig, set: GateSet?): GoldenSummary? {
            if (set == null || !enabled(config)) return null
            // A refused gate_definition fails the gate job loudly; here it only leaves the line out.
            val definition = runCatching { config.gateDefinition() }.getOrNull() ?: return null
            return summary(store, config, set, definition)
        }

        private fun summary(store: Store, config: EffectiveConfig, set: GateSet, definition: GateDefinition): GoldenSummary? {
            val prompt = GateJob.prompt(definition)
            val model = ModelClient.chain(config, prompt.tier).firstOrNull() ?: return null
            val score = BinaryScore.of(set.reference, GoldenRuns.find(store, set.name, set.inputs, prompt, model)?.let { GoldenRuns.answers(store, it) }.orEmpty())
            val complete = score.answered == set.cases.size
            return GoldenSummary(
                set = set.name, reviewed = set.reviewed, prompt = prompt.name, model = model,
                cases = set.cases.size, answered = score.answered,
                truePositives = score.truePositives, falsePositives = score.falsePositives,
                falseNegatives = score.falseNegatives, trueNegatives = score.trueNegatives,
                precision = score.precision, recall = score.recall,
                precisionTarget = PRECISION_TARGET, recallTarget = RECALL_TARGET,
                meets = complete && (score.precision ?: 0.0) >= PRECISION_TARGET && (score.recall ?: 0.0) >= RECALL_TARGET,
            )
        }

        /** The run's golden line, which the workflow shows as an annotation. */
        fun line(s: GoldenSummary): String {
            val head = "golden ${s.set} (${if (s.reviewed) "owner-reviewed" else "draft"} reference): ${s.prompt} on ${s.model}, " +
                "${s.answered} of ${s.cases} answered"
            if (s.answered < s.cases) return "$head, so the score waits for the rest."
            fun pct(d: Double?) = d?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "none"
            val verdict = if (s.meets) "meets both targets" else "BELOW target (§21.2)"
            return "$head: precision ${pct(s.precision)} (target ${pct(s.precisionTarget)}), " +
                "recall ${pct(s.recall)} (target ${pct(s.recallTarget)}), $verdict."
        }
    }
}

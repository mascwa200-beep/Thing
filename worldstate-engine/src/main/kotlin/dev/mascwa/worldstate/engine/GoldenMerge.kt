package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.GoldenSummary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import java.time.Duration

/**
 * One case of the merge judge's golden set: two clusters as the judge reads them, and whether they are one event.
 * [leadUp] is the side, "a" or "b", that only reports the event as still to come while the other reports how it
 * came out (the second prompt's sets; null for every other pair).
 */
class MergeCase(val id: String, val a: ClusterMerge.Side, val b: ClusterMerge.Side, val same: Boolean, val leadUp: String? = null) {
    val question: ClusterMerge.Question get() = ClusterMerge.Question(id, a, b)
}

/**
 * A golden set of the merge judge (DEV-15, LLM-10): real pairs of clusters from staging's state of 2026-12-16, each
 * labelled "same event" or not from the headlines alone. One is bundled today ([BUNDLED]); the job takes several,
 * because a second is ready: the pairs the judge had answered on staging, labelled blind afterwards, which are
 * the close pairs the first set lacks. It ships with the second version of the prompt (U-12).
 *
 * - **Who answers.** Two blind labelers and Claude Code labelled every pair; a pair they split on is left out,
 *   and so is a pair whose label the prompt's own rules contradict. [reviewed] turns true when the owner has
 *   corrected it.
 * - **What it holds.** Headlines, their times and each cluster's size (F-02: no article text), exactly as
 *   [ClusterMerge.inputOf] sends them.
 * - **[inputs]** fingerprints what the judge reads, not the answers, as the gate's set does.
 */
class MergeSet(val name: String, val reviewed: Boolean, val cases: List<MergeCase>) {

    val reference: Map<String, Boolean> get() = cases.associate { it.id to it.same }

    /** Whether the set's headlines carry their outlets: the fourth prompt's sets do, under every headline. */
    val showsOutlets: Boolean get() = cases.any { c -> (c.a.headlines + c.b.headlines).any { it.outlets.isNotEmpty() } }

    val inputs: String get() = GoldenRuns.fingerprint(ClusterMerge.inputOf(cases.map { it.question }, showsOutlets))

    companion object {
        /** The pairs drawn on 2026-12-16 (`resources/worldstate/golden/merge-v1.json`). */
        const val MERGE_V1 = "merge-v1"

        /** The sets staging runs under the first prompt, in this order, inside one allowance of requests a run. */
        val BUNDLED = listOf(MERGE_V1)

        /**
         * The second prompt's sets (U-13, U-14): the same pairs, labelled again by two blind labelers from the
         * owner's words, with the lead-up side where a pair has one. `merge-live-v2` holds the pairs the first
         * prompt had answered on staging, which are the close pairs the first set lacks.
         */
        const val MERGE_V2 = "merge-v2"
        const val MERGE_LIVE_V2 = "merge-live-v2"
        val BUNDLED_V2 = listOf(MERGE_V2, MERGE_LIVE_V2)

        /**
         * The third prompt's sets (U-20): the second prompt's pairs and labels, with the two pairs that are plainly
         * a round-up and a story in it relabelled "one event" on the owner's word ("Same event", then "Relabel the
         * two": p144 and L207). They were fixed on 2026-12-17, before that prompt was written.
         */
        const val MERGE_V3 = "merge-v3"
        const val MERGE_LIVE_V3 = "merge-live-v3"
        val BUNDLED_V3 = listOf(MERGE_V3, MERGE_LIVE_V3)

        /**
         * The fourth prompt's sets, fixed before that prompt was written: the third's pairs and labels, unchanged,
         * with the outlets each headline stood under (read from the state files on 2026-12-20). The judge compared
         * headlines, and a headline does not say which country, state or company it is about, so the fourth
         * prompt shows the outlets ([ClusterMerge.PROMPT_V4], DEV-31). The labels were made from the headlines
         * alone: a pair that reads differently once its outlets are seen is brought to the owner, not relabelled.
         */
        const val MERGE_V4 = "merge-v4"
        const val MERGE_LIVE_V4 = "merge-live-v4"
        val BUNDLED_V4 = listOf(MERGE_V4, MERGE_LIVE_V4)

        /** An outlet as a set names it: a host name, as the state file holds it. */
        private val HOST = Regex("""[a-z0-9-]+(\.[a-z0-9-]+)+""")

        /** The sets that score [prompt]: a set's labels follow one version's rules, so each version has its own. */
        fun namesFor(prompt: Prompt): List<String> = when {
            prompt === ClusterMerge.PROMPT_V4 -> BUNDLED_V4
            prompt === ClusterMerge.PROMPT_V3 -> BUNDLED_V3
            prompt === ClusterMerge.PROMPT_V2 -> BUNDLED_V2
            else -> BUNDLED
        }

        /** A headline's time as [ClusterMerge.stamp] writes it. */
        private val STAMP = Regex("""\d{4}-\d{2}-\d{2} \d{2}:\d{2}""")

        /** Reads a set strictly: a malformed case is an error, never a case quietly left out. */
        fun parse(text: String): MergeSet {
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
                val same = (o["same_event"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
                    ?: throw IllegalArgumentException("$name: $id has no same_event answer.")
                fun side(key: String): ClusterMerge.Side {
                    val s = o[key] as? JsonObject ?: throw IllegalArgumentException("$name: $id has no cluster $key.")
                    val headlines = (s["headlines"] as? JsonArray ?: throw IllegalArgumentException("$name: $id has no headlines for $key.")).map { h ->
                        val ho = h as? JsonObject ?: throw IllegalArgumentException("$name: $id has a headline in $key that is not an object.")
                        val title = ho.string("title") ?: throw IllegalArgumentException("$name: $id has a headline in $key with no title.")
                        val published = ho.string("published")?.takeIf { STAMP.matches(it) }
                            ?: throw IllegalArgumentException("$name: $id has a headline in $key with no time (yyyy-MM-dd HH:mm).")
                        // The fourth prompt's sets: the outlets the headline stood under, each once and in order.
                        val outlets = when (val list = ho["outlets"]) {
                            null -> emptyList()
                            else -> (list as? JsonArray)
                                ?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf(HOST::matches) }
                                ?.takeIf { hosts -> hosts.isNotEmpty() && hosts.none { it == null } && hosts == hosts.distinct().sortedBy { it!! } }
                                ?.filterNotNull()
                                ?: throw IllegalArgumentException("$name: $id has a headline in $key whose outlets are not host names, each once and in order.")
                        }
                        ClusterMerge.Headline(published, title, outlets)
                    }
                    require(headlines.size in 1..ClusterMerge.TITLES) {
                        "$name: $id has ${headlines.size} headlines in $key; the judge reads 1 to ${ClusterMerge.TITLES}."
                    }
                    val articles = (s["articles"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it >= headlines.size }
                        ?: throw IllegalArgumentException("$name: $id must say how many articles $key holds, and it cannot be fewer than its headlines.")
                    return ClusterMerge.Side(articles, headlines)
                }
                val leadUp = when (val l = o["lead_up"]) {
                    null, is JsonNull -> null
                    else -> (l as? JsonPrimitive)?.takeIf { it.isString && (it.content == "a" || it.content == "b") }?.content
                        ?: throw IllegalArgumentException("$name: $id has a lead_up that is not \"a\", \"b\" or null.")
                }
                require(leadUp == null || same) { "$name: $id names a lead-up side, but its clusters are not one event." }
                MergeCase(id, side("a"), side("b"), same, leadUp)
            }
            // A request shows the outlets under every headline or under none, so a set holds them the same way.
            val headlines = cases.flatMap { it.a.headlines + it.b.headlines }
            val with = headlines.count { it.outlets.isNotEmpty() }
            require(with == 0 || with == headlines.size) { "$name: $with of its ${headlines.size} headlines name their outlets; it must be all of them or none." }
            return MergeSet(name, reviewed, cases)
        }

        /** A set bundled with the engine, or null when there is none of that name. */
        fun bundled(name: String): MergeSet? =
            MergeSet::class.java.getResourceAsStream("/worldstate/golden/$name.json")?.use { parse(it.readBytes().toString(Charsets.UTF_8)) }

        private fun JsonObject.string(key: String): String? =
            (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/**
 * Runs the merge judge's golden sets through the prompt this configuration deploys, and keeps every answer, as
 * [GoldenGateJob] does for the gate: only where `golden.run` is on, once for each set, prompt version and
 * configured model, bounded each run, and scored every run against the current reference. The sets share the
 * run's allowance of requests, in the order they are bundled.
 */
class GoldenMergeJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val load: (EffectiveConfig) -> List<MergeSet>,
) : Job {

    override fun run(context: JobContext): JobResult {
        val config = context.config
        if (!GoldenGateJob.enabled(config)) return JobResult(skipped = "Golden sets run only where golden.run is on (staging).")
        val sets = load(config)
        if (sets.isEmpty()) return JobResult(skipped = "No merge golden set is bundled.")
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val prompt = ClusterMerge.prompt(config)
        val sides = ClusterMerge.namesLeadUp(prompt)
        val model = ModelClient.chain(config, prompt.tier).firstOrNull()
            ?: return JobResult(skipped = "No free model is configured, and the daily stop is US\$0.")
        val store = context.store
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val perRequest = MergeRules.from(config).pairsPerRequest
        var left = GoldenGateJob.requestsPerRun(config)
        var predicted = 0L
        var refused = 0L
        var stopped = false
        for (set in sets) {
            if (stopped) break
            val run = GoldenRuns.open(store, set.name, set.inputs, prompt, model, context)
            val answered = GoldenRuns.answers(store, run).keys
            for (batch in set.cases.filter { it.id !in answered }.chunked(perRequest)) {
                if (left <= 0 || context.expired()) { stopped = true; break }
                left--
                val ids = batch.map { it.id }.toSet()
                when (val answer = client.askOnly(model, prompt, ClusterMerge.inputOf(batch.map { it.question }, ClusterMerge.showsOutlets(prompt)), { ClusterMerge.read(it, ids, sides) })) {
                    is Answer.Ok -> store.transaction {
                        for (v in answer.value) {
                            store.execute(
                                "INSERT OR IGNORE INTO golden_prediction (run_id, case_id, passed, model, at) VALUES (?, ?, ?, ?, ?)",
                                run, v.pairId, v.same, answer.model, context.now(),
                            )
                            // `kind` holds the lead-up side the judge named, where the prompt asks for one.
                            store.execute("INSERT OR IGNORE INTO golden_detail (run_id, case_id, kind, reason) VALUES (?, ?, ?, ?)", run, v.pairId, v.leadUp, v.reason)
                            predicted++
                        }
                    }
                    is Answer.Failed -> {
                        refused++
                        context.log("golden: a batch of ${batch.size} pairs of ${set.name} was left for the next run: ${answer.reason}")
                        if (GateJob.endsTheRun(answer.reason)) { stopped = true; break }
                    }
                }
            }
        }
        // Read back from the store, so a set this run never reached still shows what it holds.
        val answeredOf = sets.associate { set ->
            set.name to (GoldenRuns.find(store, set.name, set.inputs, prompt, model)?.let { GoldenRuns.answers(store, it).size.toLong() } ?: 0L)
        }
        val counts = sortedMapOf(
            "cases" to sets.sumOf { it.cases.size }.toLong(), "answered" to answeredOf.values.sum(), "predicted" to predicted,
            "refused_batches" to refused, "requests" to client.requests,
        )
        for (set in sets.drop(1)) counts["answered_${set.name.replace('-', '_')}"] = answeredOf.getValue(set.name)
        if (sides) {
            // The lead-up side: how many answers name one, and of the answered pairs labelled with one, how many
            // the judge named right. Few pairs have one, so this is a count to read and not a score.
            var named = 0L
            var labelled = 0L
            var right = 0L
            for (set in sets) {
                val run = GoldenRuns.find(store, set.name, set.inputs, prompt, model) ?: continue
                val given = store.query("SELECT case_id, kind FROM golden_detail WHERE run_id = ?", run) { it.getString(1) to it.getString(2) }.toMap()
                named += given.values.count { it != null }
                for (c in set.cases) {
                    if (c.leadUp == null || c.id !in given) continue
                    labelled++
                    if (given[c.id] == c.leadUp) right++
                }
            }
            counts["lead_up_named"] = named
            counts["lead_up_labelled"] = labelled
            counts["lead_up_right"] = right
        }
        return JobResult(counts)
    }

    companion object {
        const val NAME = "golden_merge"

        val TIMEOUT: Duration = Duration.ofMinutes(20)

        /**
         * A wrong "same" puts two events in one cluster, where they stay until someone takes the merge apart from
         * its log; a wrong "different" only leaves an event split, as it is today. So precision is held high
         * (DEV-15), and recall to the gate's own floor.
         */
        const val PRECISION_TARGET = 0.95
        const val RECALL_TARGET = 0.70

        fun load(config: EffectiveConfig): List<MergeSet> = MergeSet.namesFor(ClusterMerge.prompt(config)).mapNotNull { MergeSet.bundled(it) }

        /** Each set's score, in the order given; empty where golden sets do not run. */
        fun summaries(store: Store, config: EffectiveConfig, sets: List<MergeSet>): List<GoldenSummary> =
            sets.mapNotNull { summary(store, config, it) }

        /** The set's score for the deployed prompt and the tier's model, or null where golden sets do not run. */
        fun summary(store: Store, config: EffectiveConfig, set: MergeSet?): GoldenSummary? {
            if (set == null || !GoldenGateJob.enabled(config)) return null
            val prompt = ClusterMerge.prompt(config)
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
    }
}

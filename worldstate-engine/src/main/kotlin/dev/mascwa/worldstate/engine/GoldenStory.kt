package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import java.time.Duration
import java.util.Locale
import kotlin.math.abs

/** One source of a story case: a headline and a link, and never the article's text (F-02). */
class StoryCaseSource(val outlet: String, val tier: String, val publishedAt: String, val title: String, val url: String)

/** A story published before the case's own, which it could have followed from (FALLOUT and REVERSAL name one). */
class EarlierStory(val id: String, val date: String, val headline: String)

/** A storyline as the set keeps it: its title and definition, and when it was opened. */
class SetStoryline(val id: String, val title: String, val definition: String, val createdAt: String)

/**
 * What a story is classed as, for §21.2's three story sets: its plot role, its world system, and the three levels
 * its class of magnitude follows from (§10's rule, [Magnitude.of]).
 */
class StoryLabel(val role: PlotRole, val system: WorldSystem, val breadth: Int, val depth: Int, val durability: Int) {
    init {
        require(breadth in 0..3 && depth in 0..3 && durability in 0..3) { "levels run 0 to 3" }
    }

    val magnitude: Magnitude get() = Magnitude.of(breadth, depth, durability)
}

/**
 * One case of the story set: a story as it stood. Its own headline, deck and summary, the headlines and links of
 * its sources, the gate's kind, and the stories published before it. [writtenAt] is when the text that stands
 * was written: at the story's last re-write, or else when it was published. [label] is null until the set is
 * labelled.
 */
class StoryCase(
    val id: String,
    val storyId: String,
    val publishedAt: String,
    val writtenAt: String,
    val headline: String,
    val deck: String,
    val summary: String,
    val gateKind: ConsequenceKind?,
    val sources: List<StoryCaseSource>,
    val earlier: List<EarlierStory>,
    val label: StoryLabel?,
)

/**
 * The story set (§21.2: 100 stories each for plot role, world system and magnitude; DEV-39). One sample of a
 * hundred stories carries all three.
 *
 * - **What it holds.** The engine's own text of each story, and its sources' headlines and links. No article's
 *   text: what the writer read is never stored (F-02), so a case holds the story and not the writer's input.
 * - **Who answers.** Two blind labelers draft the labels from the owner's words, and the owner corrects them
 *   (TST-02). [labelled] and [reviewed] say how far that has come. Until it is labelled no case carries a label,
 *   and once it is every case carries one: a file that is half labelled is refused.
 * - **What the writer classed a story as** is not in the set. A label is made without sight of the answer it
 *   will score.
 */
class StorySet(val name: String, val reviewed: Boolean, val labelled: Boolean, val storylines: List<SetStoryline>, val cases: List<StoryCase>) {

    val reference: Map<String, StoryLabel> get() = cases.mapNotNull { c -> c.label?.let { c.id to it } }.toMap()

    /**
     * The storylines [case] is read beside: those opened before it was written, the newest first and at most as
     * many as the writer is given. §10.1 tells an inciting incident from an escalation by whether a storyline
     * already captures the event, so a case without them could not be labelled, or asked again, by that test.
     */
    fun storylinesFor(case: StoryCase): List<SetStoryline> =
        storylines.filter { it.createdAt < case.writtenAt }.sortedWith(compareByDescending<SetStoryline> { it.createdAt }.thenBy { it.id }).take(MAX_STORYLINES)

    companion object {
        /** The set drawn on 2026-12-25 from production's state (`resources/worldstate/golden/story-v1.json`). */
        const val STORY_V1 = "story-v1"

        const val MAX_SOURCES = 8

        /** As many storylines as the writer is given (`StoryJob.storylines`). */
        const val MAX_STORYLINES = 40

        /** A storyline's definition is a sentence or two. */
        const val MAX_DEFINITION_WORDS = 80

        /** A story's summary runs to about 220 words. Anything much longer in a case is not a summary. */
        const val MAX_SUMMARY_WORDS = 300

        /** Reads a set strictly: a malformed case is an error, never a case quietly left out. */
        fun parse(text: String): StorySet {
            val root = Json.parseToJsonElement(text) as? JsonObject ?: throw IllegalArgumentException("A golden set is a JSON object.")
            val name = root.string("set") ?: throw IllegalArgumentException("The set has no name.")
            val reviewed = root.flag("reviewed") ?: throw IllegalArgumentException("$name: reviewed must be true or false.")
            val labelled = root.flag("labelled") ?: throw IllegalArgumentException("$name: labelled must be true or false.")
            require(labelled || !reviewed) { "$name is marked reviewed, but it is not labelled." }
            val lines = (root["storylines"] as? JsonArray ?: throw IllegalArgumentException("$name: storylines must be an array.")).map { e ->
                val o = e as? JsonObject ?: throw IllegalArgumentException("$name: a storyline is not an object.")
                require(o.keys.all { it in setOf("id", "title", "definition", "created_at") }) { "$name: a storyline holds its id, title, definition and time only." }
                val definition = o.string("definition") ?: throw IllegalArgumentException("$name: a storyline has no definition.")
                require(definition.split(Regex("\\s+")).size <= MAX_DEFINITION_WORDS) { "$name: a storyline's definition is longer than a definition is." }
                SetStoryline(
                    o.string("id") ?: throw IllegalArgumentException("$name: a storyline has no id."),
                    o.string("title") ?: throw IllegalArgumentException("$name: a storyline has no title."),
                    definition,
                    o.string("created_at") ?: throw IllegalArgumentException("$name: a storyline has no time."),
                )
            }
            require(lines.map { it.id }.toSet().size == lines.size) { "$name: a storyline appears twice." }
            val list = root["cases"] as? JsonArray ?: throw IllegalArgumentException("$name: cases must be an array.")
            require(list.isNotEmpty()) { "$name has no cases." }
            val seen = HashSet<String>()
            val cases = list.mapIndexed { i, e ->
                val o = e as? JsonObject ?: throw IllegalArgumentException("$name: case $i is not an object.")
                val id = o.string("id") ?: throw IllegalArgumentException("$name: case $i has no id.")
                require(seen.add(id)) { "$name: $id appears twice." }
                val story = o["story"] as? JsonObject ?: throw IllegalArgumentException("$name: $id has no story.")
                val summary = story.string("summary") ?: throw IllegalArgumentException("$name: $id has no summary.")
                // F-02: the engine's own summary, and nothing that could be an article.
                require(summary.split(Regex("\\s+")).size <= MAX_SUMMARY_WORDS) { "$name: $id: the summary is longer than a story's summary is." }
                require(story.keys.all { it in setOf("headline", "deck", "summary") }) { "$name: $id: a story holds its headline, deck and summary only." }
                val sources = (o["sources"] as? JsonArray ?: throw IllegalArgumentException("$name: $id has no sources.")).map { a ->
                    val ao = a as? JsonObject ?: throw IllegalArgumentException("$name: $id has a source that is not an object.")
                    require(ao.keys.all { it in setOf("outlet", "tier", "published_at", "title", "url") }) {
                        "$name: $id: a source holds its outlet, tier, time, headline and link only."
                    }
                    StoryCaseSource(
                        ao.string("outlet") ?: throw IllegalArgumentException("$name: $id has a source with no outlet."),
                        ao.string("tier") ?: throw IllegalArgumentException("$name: $id has a source with no tier."),
                        ao.string("published_at") ?: throw IllegalArgumentException("$name: $id has a source with no time."),
                        ao.string("title") ?: throw IllegalArgumentException("$name: $id has a source with no headline."),
                        ao.string("url") ?: throw IllegalArgumentException("$name: $id has a source with no link."),
                    )
                }
                require(sources.size in 1..MAX_SOURCES) { "$name: $id has ${sources.size} sources; a case holds 1 to $MAX_SOURCES." }
                val earlier = (o["earlier_stories"] as? JsonArray ?: throw IllegalArgumentException("$name: $id has no list of earlier stories.")).map { a ->
                    val ao = a as? JsonObject ?: throw IllegalArgumentException("$name: $id has an earlier story that is not an object.")
                    EarlierStory(
                        ao.string("id") ?: throw IllegalArgumentException("$name: $id has an earlier story with no id."),
                        ao.string("date") ?: throw IllegalArgumentException("$name: $id has an earlier story with no date."),
                        ao.string("headline") ?: throw IllegalArgumentException("$name: $id has an earlier story with no headline."),
                    )
                }
                val kind = o["gate_kind"]?.takeUnless { it is JsonNull }?.let { k ->
                    val named = (k as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ConsequenceKind.entries.firstOrNull { it.name == named }
                        ?: throw IllegalArgumentException("$name: $id names the kind $k, which is not one of the gate's.")
                }
                val label = (o["label"]?.takeUnless { it is JsonNull })?.let { l ->
                    val lo = l as? JsonObject ?: throw IllegalArgumentException("$name: $id: the label is not an object.")
                    val role = lo.string("role")?.let { r -> PlotRole.entries.firstOrNull { it.name == r } }
                        ?: throw IllegalArgumentException("$name: $id: the label names no plot role of the seven.")
                    val system = lo.string("system")?.let { s -> WorldSystem.entries.firstOrNull { it.name == s } }
                        ?: throw IllegalArgumentException("$name: $id: the label names no world system of the ten.")
                    fun level(key: String) = (lo[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in 0..3 }
                        ?: throw IllegalArgumentException("$name: $id: $key must be a level from 0 to 3.")
                    StoryLabel(role, system, level("breadth"), level("depth"), level("durability"))
                }
                require(labelled || label == null) { "$name: $id carries a label, but the set is not marked labelled." }
                require(!labelled || label != null) { "$name is marked labelled, but $id carries no label." }
                StoryCase(
                    id,
                    o.string("story_id") ?: throw IllegalArgumentException("$name: $id names no story."),
                    o.string("published_at") ?: throw IllegalArgumentException("$name: $id has no time."),
                    o.string("written_at") ?: throw IllegalArgumentException("$name: $id does not say when it was written."),
                    story.string("headline") ?: throw IllegalArgumentException("$name: $id has no headline."),
                    story.string("deck") ?: throw IllegalArgumentException("$name: $id has no deck."),
                    summary, kind, sources, earlier, label,
                )
            }
            return StorySet(name, reviewed, labelled, lines, cases)
        }

        /** A set bundled with the engine, or null when there is none of that name. */
        fun bundled(name: String): StorySet? =
            StorySet::class.java.getResourceAsStream("/worldstate/golden/$name.json")?.use { parse(it.readBytes().toString(Charsets.UTF_8)) }

        private fun JsonObject.string(key: String): String? =
            (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }

        private fun JsonObject.flag(key: String): Boolean? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
    }
}

/**
 * §21.2's scores for the three story sets, over the cases that have both a reference and an answer: agreement on
 * the plot role, agreement on the world system, and the class of magnitude, exact and within one class.
 */
class StoryScore(val cases: Int, val role: Int, val system: Int, val magnitudeExact: Int, val magnitudeWithinOne: Int) {

    fun share(agreed: Int): Double? = if (cases == 0) null else agreed.toDouble() / cases

    /** Whether all four of §21.2's targets are met. Null when nothing was scored. */
    val meetsTargets: Boolean?
        get() = if (cases == 0) null else share(role)!! >= ROLE_TARGET && share(system)!! >= SYSTEM_TARGET &&
            share(magnitudeExact)!! >= MAGNITUDE_EXACT_TARGET && share(magnitudeWithinOne)!! >= MAGNITUDE_NEAR_TARGET

    companion object {
        const val ROLE_TARGET = 0.75
        const val SYSTEM_TARGET = 0.85
        const val MAGNITUDE_EXACT_TARGET = 0.70
        const val MAGNITUDE_NEAR_TARGET = 0.95

        fun of(reference: Map<String, StoryLabel>, answered: Map<String, StoryLabel>): StoryScore {
            val both = reference.keys.filter { it in answered }
            return StoryScore(
                cases = both.size,
                role = both.count { reference.getValue(it).role == answered.getValue(it).role },
                system = both.count { reference.getValue(it).system == answered.getValue(it).system },
                magnitudeExact = both.count { reference.getValue(it).magnitude == answered.getValue(it).magnitude },
                magnitudeWithinOne = both.count { abs(reference.getValue(it).magnitude.ordinal - answered.getValue(it).magnitude.ordinal) <= 1 },
            )
        }
    }
}

/**
 * What production's writer classed each case of a story set as when it wrote the story from the articles (DEV-39):
 * the first of the set's two scores, and one that takes no request. It is a file of its own, bundled only once the
 * set's labels are fixed, so that nobody who labels a case has it before them.
 */
class StoryWritten(val set: String, val answers: Map<String, Written>) {

    class Written(val prompt: String, val model: String, val label: StoryLabel)

    companion object {
        fun parse(text: String): StoryWritten {
            val root = Json.parseToJsonElement(text) as? JsonObject ?: throw IllegalArgumentException("The writer's answers are a JSON object.")
            val set = root.text("set") ?: throw IllegalArgumentException("The writer's answers name no set.")
            val list = root["written"] as? JsonArray ?: throw IllegalArgumentException("$set: written must be an array.")
            val answers = LinkedHashMap<String, Written>()
            for (e in list) {
                val o = e as? JsonObject ?: throw IllegalArgumentException("$set: an answer is not an object.")
                val id = o.text("id") ?: throw IllegalArgumentException("$set: an answer names no case.")
                val label = GoldenStoryJob.classOf(JsonObject(mapOf("classification" to JsonObject(mapOf(
                    "primary_role" to (o["role"] ?: JsonNull), "primary_system" to (o["system"] ?: JsonNull),
                    "breadth" to (o["breadth"] ?: JsonNull), "depth" to (o["depth"] ?: JsonNull), "durability" to (o["durability"] ?: JsonNull),
                ))))) ?: throw IllegalArgumentException("$set: $id gives no role, system and three levels.")
                require(answers.put(id, Written(
                    o.text("prompt") ?: throw IllegalArgumentException("$set: $id names no prompt."),
                    o.text("model") ?: throw IllegalArgumentException("$set: $id names no model."), label,
                )) == null) { "$set: $id appears twice." }
            }
            return StoryWritten(set, answers)
        }

        /** The answers bundled beside a set, or null while there are none. */
        fun bundled(name: String): StoryWritten? =
            StoryWritten::class.java.getResourceAsStream("/worldstate/golden/$name-written.json")?.use { parse(it.readBytes().toString(Charsets.UTF_8)) }

        private fun JsonObject.text(key: String): String? =
            (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/**
 * `golden_story` (§21.2's plot role, world system and magnitude sets; TST-03, DEV-39): each case of the story set,
 * put to the deployed story prompt again.
 *
 * - **Where.** Only where golden sets run (staging), and only once the set is labelled: golden labels are fixed
 *   before the prompt they score is run.
 * - **What the model reads.** The writer's own request ([StoryJob.asking]), with the story's deck and summary
 *   standing where an article's text stood, since no article's text is kept (F-02). The labelers read the same.
 * - **One model.** A set is answered by the model it is named for (DEV-14): `golden.story_model_tier` names the
 *   tier whose model that is.
 * - **A draft, as in production.** The answer is read with the story job's own reader and its one retry. The
 *   classes it gives are kept whether or not the draft passed the checks; `usable` says which.
 * - **A few a run.** `golden.story_cases_per_run`, since a draft takes minutes; the next run carries on. A case
 *   answered three times with no classes to read is left.
 */
class GoldenStoryJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val load: () -> StorySet?,
) : Job {

    override fun run(context: JobContext): JobResult {
        val config = context.config
        if (!GoldenGateJob.enabled(config)) return JobResult(skipped = "Golden sets run only where golden.run is on (staging).")
        val set = load() ?: return JobResult(skipped = "No story golden set is bundled.")
        if (!set.labelled) return JobResult(skipped = "${set.name} has no labels yet, and a set is not put to a prompt before its labels are fixed.")
        val perRun = casesPerRun(config)
        if (perRun == 0) return JobResult(skipped = "The story set is not asked again here (golden.story_cases_per_run).")
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val prompt = StoryJob.prompt(config)
        val model = model(config) ?: return JobResult(skipped = "The story set's model is not one the story prompt may ask (golden.story_model_tier).")
        val store = context.store
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val extractor = EntityExtractor.bundled()
        val run = GoldenRuns.open(store, set.name, inputs(set, config, extractor, prompt), prompt, model, context)
        val settled = store.query(
            "SELECT case_id FROM golden_story_answer WHERE run_id = ? AND (role IS NOT NULL OR tries >= ?)", run, MAX_TRIES,
        ) { it.getString(1) }.toSet()
        var asked = 0L
        var read = 0L
        for (case in set.cases.filter { it.id !in settled }.take(perRun)) {
            if (context.expired()) break
            val (input, reading) = asking(set, case, config, extractor, prompt)
            var classes: StoryLabel? = null
            var underway: Boolean? = null
            val answer = client.askOnlyCounted(model, prompt, input) { o, attempt ->
                classOf(o)?.let { classes = it }
                StoryJob.underwayOf(o)?.let { underway = it }
                StoryJob.read(o, reading, dropOptional = attempt >= 2)
            }
            val label = when (answer) {
                is Answer.Ok -> answer.value.let { StoryLabel(it.role, it.system, it.breadth, it.depth, it.durability) }
                is Answer.Failed -> classes
            }
            val faults = (answer as? Answer.Failed)?.reason
            if (label == null && faults != null && GateJob.endsTheRun(faults)) {
                // No model answered: nothing was learned of the case, and the next would learn the same.
                context.log("golden: ${case.id} of ${set.name} was left for the next run: $faults")
                break
            }
            asked++
            if (label != null) read++
            // No draft is kept, so what the last one said of U-33's question is written to the log: with the role, it
            // says whether a wrong role came of the answer or of what was made of it (DEV-44).
            if (StoryJob.asksUnderway(prompt)) {
                context.log("golden: ${case.id} of ${set.name}: already going on ${underway ?: "not said"}, role ${label?.role ?: "none"}")
            }
            store.execute(
                """
                INSERT INTO golden_story_answer (run_id, case_id, tries, role, system, breadth, depth, durability, usable, faults, model, at)
                VALUES (?, ?, 1, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (run_id, case_id) DO UPDATE SET tries = tries + 1, role = excluded.role, system = excluded.system,
                  breadth = excluded.breadth, depth = excluded.depth, durability = excluded.durability, usable = excluded.usable,
                  faults = excluded.faults, model = excluded.model, at = excluded.at
                """,
                run, case.id, label?.role?.name, label?.system?.name, label?.breadth, label?.depth, label?.durability,
                answer is Answer.Ok, faults, model, context.now(),
            )
        }
        val answers = answers(store, run)
        return JobResult(sortedMapOf(
            "cases" to set.cases.size.toLong(), "answered" to answers.size.toLong(), "usable" to usable(store, run),
            "asked" to asked, "read" to read, "requests" to client.requests,
        ))
    }

    companion object {
        const val NAME = "golden_story"
        val TIMEOUT: Duration = Duration.ofMinutes(20)

        /** A case answered this many times with no classes to read is not asked again under that prompt and model. */
        const val MAX_TRIES = 3

        val CASES_RANGE = 0..20

        /** `golden.story_cases_per_run`: how many cases of the story set a run puts to the prompt. None where it is not said. */
        fun casesPerRun(config: EffectiveConfig): Int {
            val e = config.at("golden", "story_cases_per_run") ?: return 0
            return (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in CASES_RANGE }
                ?: throw ConfigError("golden.story_cases_per_run must be a whole number from ${CASES_RANGE.first} to ${CASES_RANGE.last}, not $e.")
        }

        /** `golden.story_model_tier`: the tier whose model answers the story set. The writer's own where it is not said. */
        fun tier(config: EffectiveConfig): Tier {
            val e = config.at("golden", "story_model_tier") ?: return StoryJob.prompt(config).tier
            val named = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
            return listOf(Tier.MAIN, Tier.FAST).firstOrNull { it.key == named }
                ?: throw ConfigError("golden.story_model_tier must be \"main\" or \"fast\", not $e.")
        }

        /** The one model that answers the story set: the named tier's own, where the story prompt may ask it. */
        fun model(config: EffectiveConfig): String? =
            ModelClient.chain(config, tier(config)).firstOrNull()?.takeIf { it in ModelClient.chain(config, StoryJob.prompt(config).tier) }

        /**
         * The classes a draft gives, where it gives all five: a role, a system and three levels. Nothing else of
         * the draft is looked at, so a draft that the checks refuse for its text still says what it classed the
         * story as.
         */
        fun classOf(o: JsonObject): StoryLabel? {
            val cl = o["classification"] as? JsonObject ?: return null
            fun name(key: String) = (cl[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
            fun level(key: String) = (cl[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in 0..3 }
            return StoryLabel(
                storedValue<PlotRole>(name("primary_role")) ?: return null,
                storedValue<WorldSystem>(name("primary_system")) ?: return null,
                level("breadth") ?: return null, level("depth") ?: return null, level("durability") ?: return null,
            )
        }

        /**
         * A case as the writer's request: up to as many of its sources as the writer reads, the first of them
         * carrying the story's deck and summary as its text; the gate's kind; the storylines that existed when
         * the story was written; and the earlier stories it may name. A case keeps no earlier story's role, so
         * that is given as none.
         */
        fun asking(set: StorySet, case: StoryCase, config: EffectiveConfig, extractor: EntityExtractor, prompt: Prompt): Pair<String, StoryJob.Context> {
            val sources = case.sources.take(StoryJob.MAX_ARTICLES).mapIndexed { i, s ->
                StorySource(i + 1, "${case.id}-${i + 1}", s.outlet, s.tier, s.publishedAt, s.title, if (i == 0) "${case.deck}\n\n${case.summary}" else null)
            }
            return StoryJob.asking(
                sources, set.storylinesFor(case).map { Triple(it.id, it.title, it.definition) },
                case.earlier.map { listOf(it.id, it.date, it.headline, "") }, config, extractor, case.gateKind, prompt,
            )
        }

        /** What identifies the set's requests: a changed case, or a changed way of asking, is a new run. */
        fun inputs(set: StorySet, config: EffectiveConfig, extractor: EntityExtractor, prompt: Prompt): String =
            GoldenRuns.fingerprint(set.cases.joinToString("\n") { asking(set, it, config, extractor, prompt).first })

        /** The classes kept for a run, by case. */
        fun answers(store: Store, run: Long): Map<String, StoryLabel> = store.query(
            "SELECT case_id, role, system, breadth, depth, durability FROM golden_story_answer WHERE run_id = ? AND role IS NOT NULL", run,
        ) { r ->
            r.getString(1) to StoryLabel(PlotRole.valueOf(r.getString(2)), WorldSystem.valueOf(r.getString(3)), r.getInt(4), r.getInt(5), r.getInt(6))
        }.toMap()

        private fun usable(store: Store, run: Long): Long =
            store.long("SELECT COUNT(*) FROM golden_story_answer WHERE run_id = ? AND role IS NOT NULL AND usable = 1", run)

        private fun scores(s: StoryScore): String {
            fun pct(agreed: Int) = String.format(Locale.ROOT, "%.2f", s.share(agreed) ?: 0.0)
            fun target(t: Double) = String.format(Locale.ROOT, "%.2f", t)
            return "plot role ${pct(s.role)} (target ${target(StoryScore.ROLE_TARGET)}), world system ${pct(s.system)} (target ${target(StoryScore.SYSTEM_TARGET)}), " +
                "magnitude ${pct(s.magnitudeExact)} exact (target ${target(StoryScore.MAGNITUDE_EXACT_TARGET)}) and ${pct(s.magnitudeWithinOne)} within one class " +
                "(target ${target(StoryScore.MAGNITUDE_NEAR_TARGET)}): ${if (s.meetsTargets == true) "meets all four targets" else "BELOW target (§21.2)"}."
        }

        /**
         * The run's lines on the story set, which the workflow shows as annotations: what the writer classed the
         * stories as when it wrote them, model by model, and what the deployed prompt answers when asked again.
         * Until the set is labelled there is one line, which says so.
         */
        fun lines(store: Store, config: EffectiveConfig, set: StorySet?, written: StoryWritten?): List<String> {
            if (set == null) return emptyList()
            if (!set.labelled) return listOf("golden ${set.name}: ${set.cases.size} stories, not labelled yet. Nothing is scored, and nothing is asked, before the labels are fixed.")
            val reference = set.reference
            val kind = if (set.reviewed) "owner-reviewed" else "draft"
            val out = ArrayList<String>()
            written?.takeIf { it.set == set.name }?.let { w ->
                val models = w.answers.values.groupingBy { it.model }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                for ((model, _) in models) {
                    val s = StoryScore.of(reference, w.answers.filterValues { it.model == model }.mapValues { it.value.label })
                    out += "golden ${set.name} ($kind reference), as written by $model, ${s.cases} stories: ${scores(s)}"
                }
                if (models.size > 1) {
                    val s = StoryScore.of(reference, w.answers.mapValues { it.value.label })
                    out += "golden ${set.name} ($kind reference), as written by all ${models.size} models, ${s.cases} stories: ${scores(s)}"
                }
            }
            val prompt = StoryJob.prompt(config)
            val model = model(config) ?: return out
            if (casesPerRun(config) == 0) return out
            val run = GoldenRuns.find(store, set.name, inputs(set, config, EntityExtractor.bundled(), prompt), prompt, model)
            val answers = run?.let { answers(store, it) }.orEmpty()
            // A case answered three times with nothing to read is left, and the score does not wait for it.
            val left = run?.let { store.long("SELECT COUNT(*) FROM golden_story_answer WHERE run_id = ? AND role IS NULL AND tries >= ?", it, MAX_TRIES) } ?: 0L
            val head = "golden ${set.name} ($kind reference), asked again: ${prompt.name} on $model, ${answers.size} of ${set.cases.size} answered" +
                if (left > 0) " and $left left after $MAX_TRIES answers with no classes to read" else ""
            out += if (answers.size + left < set.cases.size || answers.isEmpty()) "$head, so the score waits for the rest."
            else "$head, ${usable(store, run!!)} of them drafts that passed every check: ${scores(StoryScore.of(reference, answers))}"
            return out
        }
    }
}

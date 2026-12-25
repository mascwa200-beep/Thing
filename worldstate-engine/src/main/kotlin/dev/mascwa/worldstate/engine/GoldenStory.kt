package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.abs

/** One source of a story case: a headline and a link, and never the article's text (F-02). */
class StoryCaseSource(val outlet: String, val tier: String, val publishedAt: String, val title: String, val url: String)

/** A story published before the case's own, which it could have followed from (FALLOUT and REVERSAL name one). */
class EarlierStory(val id: String, val date: String, val headline: String)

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
 * its sources, the gate's kind, and the stories published before it. [label] is null until the set is labelled.
 */
class StoryCase(
    val id: String,
    val storyId: String,
    val publishedAt: String,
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
class StorySet(val name: String, val reviewed: Boolean, val labelled: Boolean, val cases: List<StoryCase>) {

    val reference: Map<String, StoryLabel> get() = cases.mapNotNull { c -> c.label?.let { c.id to it } }.toMap()

    companion object {
        /** The set drawn on 2026-12-25 from production's state (`resources/worldstate/golden/story-v1.json`). */
        const val STORY_V1 = "story-v1"

        const val MAX_SOURCES = 8

        /** A story's summary runs to about 220 words. Anything much longer in a case is not a summary. */
        const val MAX_SUMMARY_WORDS = 300

        /** Reads a set strictly: a malformed case is an error, never a case quietly left out. */
        fun parse(text: String): StorySet {
            val root = Json.parseToJsonElement(text) as? JsonObject ?: throw IllegalArgumentException("A golden set is a JSON object.")
            val name = root.string("set") ?: throw IllegalArgumentException("The set has no name.")
            val reviewed = root.flag("reviewed") ?: throw IllegalArgumentException("$name: reviewed must be true or false.")
            val labelled = root.flag("labelled") ?: throw IllegalArgumentException("$name: labelled must be true or false.")
            require(labelled || !reviewed) { "$name is marked reviewed, but it is not labelled." }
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
                    story.string("headline") ?: throw IllegalArgumentException("$name: $id has no headline."),
                    story.string("deck") ?: throw IllegalArgumentException("$name: $id has no deck."),
                    summary, kind, sources, earlier, label,
                )
            }
            return StorySet(name, reviewed, labelled, cases)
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

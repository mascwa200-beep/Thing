package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant

/**
 * A bench for the judges of a story's lines: stories of production's as they stood when they were read by hand,
 * with links to the pages they were written from and what was found in them (U-49, DEV-57).
 *
 * It is not a golden set. A golden set's labels are two blind labelers', made from the owner's words, and a prompt
 * is scored against it before anything moves (DEV-43). These readings are one reader's, who also writes the judges'
 * prompts. What makes them worth keeping is where they come from: a fault here is a correction on record, made on
 * the owner's word or under a standing answer of the owner's, before any prompt was written against it. So a judge
 * can be asked what it finds in stories whose faults are known, which no judge of who said what had been. A count
 * against the bench is a working aid, and nothing is decided by it.
 *
 * No article text is kept (F-02): a case holds the story's own lines and links to its pages.
 */
object JudgeBench {
    const val NAME = "judge-cases"

    /** The lines of a story that a reader sees, in the order a judge is shown them. */
    val FIELDS = listOf("headline", "deck", "cover_line", "crawl", "world_line", "broadcast_script", "summary")

    /**
     * What a reading can find: a speaker given what the reports do not have them say (U-47), a speaker's claim said
     * as plain fact (U-51), a line that states as fact what no report says (U-52).
     */
    val KINDS = listOf("speaker", "claim", "unsupported")

    private val REQUIRED = listOf("headline", "deck", "summary")
    private val TIERS = setOf("PRIMARY", "TIER_1", "TIER_2", "TIER_3")
    private val STORY_ID = Regex("st-[0-9a-f]{16}")
    private val CASE_KEYS = setOf("id", "written", "prompt", "read", "lines", "sources", "faults", "left")

    data class Source(val outlet: String, val tier: String, val url: String)

    /** Words of [field] that were corrected afterwards, and of which [kinds]. */
    data class Fault(val field: String, val text: String, val kinds: List<String>)

    /** Words of [field] that were seen and left as not untrue, and [why]. */
    data class Left(val field: String, val text: String, val why: String)

    /**
     * A story as it stood when it was read: its [lines] by field (a story may have no cover line), the pages it was
     * written from, and what the reading found. [read] says which kinds it was read for.
     */
    data class Case(
        val id: String, val written: String, val prompt: String, val read: List<String>,
        val lines: Map<String, String?>, val sources: List<Source>, val faults: List<Fault>, val left: List<Left>,
    )

    /** Reads a bench strictly: a slip in it would be counted as a judge's miss or a judge's false alarm. */
    fun parse(text: String, name: String = NAME): List<Case> {
        val root = Json.parseToJsonElement(text) as? JsonObject ?: throw IllegalArgumentException("$name is not a JSON object.")
        only(root, setOf("_note", "cases"), name)
        root.string("_note") ?: throw IllegalArgumentException("$name has no _note saying what it is.")
        val list = root["cases"] as? JsonArray ?: throw IllegalArgumentException("$name: cases must be an array.")
        require(list.isNotEmpty()) { "$name has no cases." }
        val seen = HashSet<String>()
        return list.mapIndexed { i, e ->
            val o = e as? JsonObject ?: throw IllegalArgumentException("$name: case $i is not an object.")
            val id = o.string("id")?.takeIf { STORY_ID.matches(it) } ?: throw IllegalArgumentException("$name: case $i has no story id.")
            val at = "$name: $id"
            only(o, CASE_KEYS, at)
            require(seen.add(id)) { "$at appears twice." }
            val written = o.string("written")?.takeIf { runCatching { Instant.parse(it) }.isSuccess }
                ?: throw IllegalArgumentException("$at does not say when it was written.")
            val prompt = o.string("prompt")?.takeIf { it.startsWith("prompt.story.v") }
                ?: throw IllegalArgumentException("$at does not name the story prompt that wrote it.")
            val read = kinds(o["read"], "$at: read")
            val lo = o["lines"] as? JsonObject ?: throw IllegalArgumentException("$at has no lines.")
            only(lo, FIELDS.toSet(), "$at: lines")
            val lines = FIELDS.associateWith { f ->
                lo[f].takeUnless { it is JsonNull }?.let { v ->
                    (v as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
                        ?: throw IllegalArgumentException("$at: $f must be text or null.")
                }
            }
            for (f in REQUIRED) require(lines[f] != null) { "$at has no $f." }
            val sources = (o["sources"] as? JsonArray ?: throw IllegalArgumentException("$at has no sources.")).map { s ->
                val so = s as? JsonObject ?: throw IllegalArgumentException("$at has a source that is not an object.")
                only(so, setOf("outlet", "tier", "url"), "$at: a source")
                Source(
                    so.string("outlet") ?: throw IllegalArgumentException("$at has a source with no outlet."),
                    so.string("tier")?.takeIf { it in TIERS } ?: throw IllegalArgumentException("$at has a source with no tier."),
                    so.string("url")?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                        ?: throw IllegalArgumentException("$at has a source with no link."),
                )
            }
            require(sources.size in 1..3) { "$at has ${sources.size} sources; a story is written from one to three pages." }
            val faults = (o["faults"] as? JsonArray ?: throw IllegalArgumentException("$at: faults must be an array.")).map { f ->
                val fo = f as? JsonObject ?: throw IllegalArgumentException("$at has a fault that is not an object.")
                only(fo, setOf("field", "text", "kinds"), "$at: a fault")
                val (field, words) = standing(fo, lines, at)
                Fault(field, words, kinds(fo["kinds"], "$at: a fault's kinds"))
            }
            val left = (o["left"] as? JsonArray ?: throw IllegalArgumentException("$at: left must be an array.")).map { l ->
                val l2 = l as? JsonObject ?: throw IllegalArgumentException("$at has words left that are not an object.")
                only(l2, setOf("field", "text", "why"), "$at: words left")
                val (field, words) = standing(l2, lines, at)
                Left(field, words, l2.string("why") ?: throw IllegalArgumentException("$at leaves words without saying why."))
            }
            Case(id, written, prompt, read, lines, sources, faults, left)
        }
    }

    /** The bench bundled with the engine. */
    fun bundled(): List<Case> =
        JudgeBench::class.java.getResourceAsStream("/worldstate/bench/$NAME.json")!!.use { parse(it.readBytes().toString(Charsets.UTF_8)) }

    private fun only(o: JsonObject, keys: Set<String>, where: String) {
        require(o.keys == keys) { "$where must hold ${keys.joinToString(", ")} and nothing else, not ${o.keys.joinToString(", ")}." }
    }

    /** The words an entry names, which have to stand in the field it names, letter for letter. */
    private fun standing(o: JsonObject, lines: Map<String, String?>, where: String): Pair<String, String> {
        val field = o.string("field")?.takeIf { it in FIELDS } ?: throw IllegalArgumentException("$where names a field that is not one of a story's.")
        val words = (o["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("$where names no words of its $field.")
        require(lines[field]?.contains(words) == true) { "$where: its $field does not hold \"${words.take(60)}\"." }
        return field to words
    }

    private fun kinds(e: JsonElement?, where: String): List<String> {
        val list = (e as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            ?: throw IllegalArgumentException("$where must be a list.")
        require(list.isNotEmpty() && list.all { it in KINDS } && list.toSet().size == list.size) {
            "$where must name one or more of ${KINDS.joinToString(", ")}, each once, not $e."
        }
        return list.filterNotNull()
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
}

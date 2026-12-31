package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant

/**
 * A part of a published story's text corrected on the owner's word (§7.5, HND-12; U-42, DEV-51).
 *
 * §7.5: "A minor factual error is found" gives the story the status CORRECTED, "the fixed text and a dated note",
 * and the engine "re-runs grounding checks". The plan builds §7.5 in Phase 7. This part of it is built ahead of
 * that phase because production published a sentence that is false and no check could have refused it: on
 * 2026-12-27 a story had a minister tell parliament what another paragraph of the same report says about someone
 * else. Every name and number of the sentence is in the sources, and none of §9.8's checks reads who said what.
 *
 * What it does. `pipeline.story_corrections` names a story, one of its text fields, the words to replace, the
 * words that replace them and a note of what was wrong. The story job makes the correction before anything else,
 * once: the new words go through the checks a draft's do (the words of Chapter 17; their numbers and, in the
 * summary, their names against the story's sources, read again; the field's length), the story as it stood is
 * kept in `story_revision` (DAT-04: nothing is deleted), the story's status becomes CORRECTED, and a `tag_event`
 * of the owner's holds the old words, the new and the note with its date. A correction that cannot be made is
 * said in the run's log at every run until the profile is put right, and changes nothing.
 *
 * What it does not do. The reader is shown the corrected text and no note: the payload carries none, so that the
 * app already installed reads it as before. §7.5's RETRACTED, and what a correction means for forecast nodes, are
 * Phase 7's.
 */
object StoryCorrection {
    /** The fields that hold a story's text. */
    val FIELDS = listOf("headline", "deck", "summary", "cover_line", "broadcast_script", "crawl", "world_line")

    /** One correction: in [story]'s [field], [from] becomes [to]; [note] says what was wrong. */
    class Correction(val story: String, val field: String, val from: String, val to: String, val note: String)

    /** What became of a correction. */
    sealed interface Outcome {
        /** Made in this run. */
        data object Done : Outcome

        /** The field reads as corrected already. A correction stays named in the profile and is made once. */
        data object Already : Outcome

        /** Not made, and [why]. Nothing was changed. */
        class Refused(val why: String) : Outcome
    }

    const val KEY = "story_corrections"

    /** The reason a kept revision carries, before the correction's own note. */
    const val REASON = "Corrected on the owner's word (pipeline.story_corrections)"
    private val KEYS = setOf("story", "field", "from", "to", "note")

    /** `pipeline.story_corrections`, read strictly: anything but a list of whole corrections is refused. */
    fun named(config: EffectiveConfig): List<Correction> {
        val e = config.at("pipeline", KEY) ?: return emptyList()
        fun bad(why: String): Nothing =
            throw ConfigError("pipeline.$KEY must be a list of corrections, each with story, field, from, to and note: $why")
        val list = e as? JsonArray ?: bad("it is $e.")
        return list.mapIndexed { i, item ->
            val o = item as? JsonObject ?: bad("entry ${i + 1} is $item.")
            (o.keys - KEYS).firstOrNull()?.let { bad("entry ${i + 1} has \"$it\", which is none of them.") }
            fun text(key: String) =
                (o[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() } ?: bad("entry ${i + 1} has no $key.")
            val c = Correction(text("story"), text("field"), text("from"), text("to"), text("note"))
            if (c.field !in FIELDS) bad("entry ${i + 1} names the field \"${c.field}\"; a story's text is in ${FIELDS.joinToString(", ")}.")
            if (c.from == c.to) bad("entry ${i + 1} changes nothing.")
            c
        }
    }

    /**
     * Makes [c], or says why not. [sources] reads the story's source articles again, given their ids; it is asked
     * only when there is something to check, so a correction already made costs no fetch.
     */
    fun apply(
        store: Store, config: EffectiveConfig, c: Correction, now: Instant,
        extractor: () -> EntityExtractor, sources: (List<String>) -> List<StorySource>,
    ): Outcome {
        val found = store.query("SELECT ${c.field} FROM story WHERE id = ?", c.story) { it.getString(1) }
        if (found.isEmpty()) return Outcome.Refused("it is no story here.")
        val was = found.single().orEmpty()
        // First, because the new words may hold the old ones: then the old would be found again at every run.
        // Where the old words hold the new, as when a correction only takes a speaker away, the new stand in the
        // field before it is made: there it is made once the old are gone (U-45).
        if (c.to in was && (c.from !in was || c.from in c.to)) return Outcome.Already
        val times = was.split(c.from).size - 1
        if (times == 0) return Outcome.Refused("the words to replace are not in its ${c.field} as it stands.")
        if (times > 1) return Outcome.Refused("the words to replace stand $times times in its ${c.field}.")
        val whole = was.replace(c.from, c.to)
        val articles = store.query("SELECT source_article_id FROM story_source WHERE story_id = ? ORDER BY 1", c.story) { it.getString(1) }
        val faults = StoryJob.fieldFaults(c.field, c.to, whole, was, sources(articles), config, extractor())
        if (faults.isNotEmpty()) return Outcome.Refused(faults.joinToString(" "))
        store.transaction {
            StoryRewrite.keep(store, c.story, now, "$REASON: ${c.note}")
            store.execute("UPDATE story SET ${c.field} = ?, status = 'CORRECTED', updated_at = ?, version = version + 1 WHERE id = ?", whole, now, c.story)
            store.execute(
                "INSERT INTO tag_event (story_id, field, old_value, new_value, reason, evidence, actor, created_at) VALUES (?, ?, ?, ?, ?, '[]', 'OWNER', ?)",
                c.story, c.field, c.from, c.to, c.note, now,
            )
        }
        return Outcome.Done
    }
}

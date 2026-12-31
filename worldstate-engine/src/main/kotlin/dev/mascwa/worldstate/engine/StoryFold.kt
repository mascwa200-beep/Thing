package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant

/**
 * Two stories of one event become one, on the judge's word (the owner's U-23; DEV-28).
 *
 * A cluster that reports the event of a story already written joins that story ([StoryAttach]). When it is not
 * compared with it, or the judge calls it new, the event is written a second time, and until now nothing brought
 * two stories together: on 19 December production showed the Nigerian grid collapse, the Cuba sanctions and the
 * cyberattacks on unemployment systems twice each. The owner was asked whether such stories should be folded
 * together when the judge says they are one event, and chose "Fold on the judge's word".
 *
 * - **Which pairs are asked.** Two standing stories of the attach window whose own headlines stand at
 *   [HEADLINE_FLOOR] or more to each other. The headline is the measure because it is what the reader sees twice,
 *   and because the articles two tellings rest on can be far apart: production's two stories of the India–EU
 *   signing stood at 0.94 by their headlines and 0.63 by their sources, staging's two headed "US population growth
 *   slows to record low" at 1.00 and 0.67. Not asked: a pair of which one story names the other as what it follows
 *   from, a pair the judge has called two events, and a pair of which only one rests on the act ([Story.restsOnAct]):
 *   that one may be the outcome and the other its lead-up, or the other a full story from before the gate required
 *   the act, and nothing here can tell which of the two should stand.
 * - **Who decides.** The attach judge, with the question it answers for every cluster (`prompt.attach.v1`): the
 *   story to be folded is put to it as its headline and its sources' headlines, the other as a story. Nothing is
 *   folded without its answer, and an answer that cannot be used settles nothing.
 * - **Which story stands.** The one with more sources, then the one published first: its text, its role and its
 *   date were set with the fuller view, and a fragment's were not.
 * - **What a fold does.** The standing story takes the other's sources (independent only from an outlet it does
 *   not have, as a joining cluster's are) and its clusters, so that what reaches them later reaches it; a story
 *   that followed from the folded one follows from the survivor. The folded story's own row, text and sources stay
 *   as they were, and `story_fold` takes it out of every reader's sight ([standing]).
 * - **A fold can be taken apart.** `story_fold.moved` holds what it changed, and a story named in
 *   `pipeline.story_unfold` stands again at the next run; that pair is never asked about again.
 * - **Bounded.** At most `pipeline.fold_asks_per_run` questions a run, the closest headlines first. A question
 *   that gets no usable answer waits for the next run without holding up the others; a second one ends the pass.
 */
object StoryFold {

    /** The job asks the fast model and folds only where this is on (`pipeline.story_fold`; absent means off). */
    fun enabled(config: EffectiveConfig): Boolean = config.boolean("pipeline", "story_fold", default = false)

    /**
     * How close two stories' own headlines have to stand for the judge to be asked. Measured on production's 119
     * stories of 19 December (MiniLM, as the articles are embedded), where seventeen pairs stood at 0.70 or more.
     * The eight that plainly tell one event twice stand at 0.79 to 0.97. Between 0.70 and 0.79 stand what the
     * judge has to tell apart: a lead-up beside its outcome, two reports of one wave of attacks, a bill on a
     * company's chips beside that company's own decision. Under 0.70 the round-ups and follow-ups begin (a deal
     * beside three deals, a deal beside what one side says of it), which the specification keeps as stories of
     * their own.
     */
    const val HEADLINE_FLOOR = 0.70

    /** The questions of a run where `pipeline.fold_asks_per_run` is not set. A question takes the fast model about 36 seconds. */
    const val ASKS_PER_RUN = 6

    /** What `pipeline.fold_asks_per_run` may be. */
    val ASKS_RANGE = 1..20

    /** How many headlines stand for the story that would be folded: its own, then its sources', as a cluster's do. */
    private const val TITLES = 8

    /** Whose verdict a pair taken apart by `pipeline.story_unfold` carries. It is never asked about again. */
    const val OWNER = "owner"

    const val UNFOLDED = "Taken apart on the owner's word (pipeline.story_unfold)."

    /**
     * In a WHERE clause: the story [alias] names is live, as written or corrected (§7.5; [StoryCorrection]), and
     * has not been folded into another. Every reader of stories asks for these, so a folded story is offered to no
     * cluster, named by no new story, re-written by nothing and published nowhere.
     */
    fun standing(alias: String = "story"): String =
        "$alias.status IN ('LIVE', 'CORRECTED') AND NOT EXISTS (SELECT 1 FROM story_fold sf_ WHERE sf_.folded_id = $alias.id)"

    fun asksPerRun(config: EffectiveConfig): Int {
        val e = config.at("pipeline", "fold_asks_per_run") ?: return ASKS_PER_RUN
        return (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in ASKS_RANGE }
            ?: throw ConfigError("pipeline.fold_asks_per_run must be a whole number from ${ASKS_RANGE.first} to ${ASKS_RANGE.last}, not $e.")
    }

    /** `pipeline.story_unfold`: the folded stories the owner wants standing again. Anything but a list of ids is refused. */
    fun toUnfold(config: EffectiveConfig): List<String> {
        val e = config.at("pipeline", "story_unfold") ?: return emptyList()
        val ids = (e as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf { id -> id.isNotBlank() } }
        if (ids == null || ids.any { it == null }) throw ConfigError("pipeline.story_unfold must be a list of story ids, not $e.")
        return ids.filterNotNull().distinct()
    }

    /**
     * A standing story as the fold reads it. [restsOnAct] is [StoryRewrite]'s mark: the story was written, or
     * re-written, on the pass of a gate that requires the act.
     */
    class Story(
        val id: String, val headline: String, val summary: String, val publishedAt: String, val followsFrom: String?,
        val sources: Int, val restsOnAct: Boolean, val clusterId: String = "",
    )

    /** Two stories the judge is to be asked about: [folded] would be folded into [into]. */
    class Pairing(val folded: Story, val into: Story, val headlines: Double, val sources: Double?)

    sealed interface Verdict {
        val model: String
        val reason: String

        class Same(override val model: String, override val reason: String) : Verdict
        class Different(override val model: String, override val reason: String) : Verdict
    }

    /** Of two stories, the one that stands: more sources, then published first, then the lower id. */
    fun stands(a: Story, b: Story): Story =
        listOf(a, b).sortedWith(compareByDescending<Story> { it.sources }.thenBy { it.publishedAt }.thenBy { it.id }).first()

    /** The pairs to put to the judge, the closest headlines first. [embed] gives each headline its vector. */
    fun pairs(store: Store, config: EffectiveConfig, now: Instant, embed: (List<String>) -> List<FloatArray>): List<Pairing> {
        val since = now.minus(Duration.ofDays(config.double("pipeline", "attach_window_days").toLong()))
        val stories = store.query(
            """
            SELECT s.id, s.headline, s.summary, COALESCE(s.published_at, s.updated_at), s.follows_from_id,
                   (SELECT COUNT(*) FROM story_source x WHERE x.story_id = s.id),
                   EXISTS (SELECT 1 FROM story_act a WHERE a.story_id = s.id), s.cluster_id
            FROM story s WHERE ${standing("s")} AND s.first_reported_at >= ? ORDER BY s.id
            """,
            since,
        ) { Story(it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getInt(6), it.getInt(7) == 1, it.getString(8)) }
        // The clusters the owner took out of a story (DEV-29): a story written from one is not asked about beside that story.
        val takenOut = store.query("SELECT cluster_id, story_id FROM story_join_apart") { it.getString(1) to it.getString(2) }.toSet()
        if (stories.size < 2) return emptyList()
        val vectors = embed(stories.map { it.headline })
        check(vectors.size == stories.size) { "The embedding model gave ${vectors.size} vectors for ${stories.size} headlines." }
        class Apart(val prompt: String, val at: String)
        val apart = store.query("SELECT a_id, b_id, prompt, at FROM story_apart") { (it.getString(1) to it.getString(2)) to Apart(it.getString(3), it.getString(4)) }.toMap()
        val rewritten = store.query("SELECT story_id, MAX(replaced_at) FROM story_revision GROUP BY story_id") { it.getString(1) to it.getString(2) }.toMap()
        val centres = HashMap<String, FloatArray?>()
        fun centre(id: String) = centres.getOrPut(id) {
            StoryAttach.centroid(
                store.query("SELECT a.embedding FROM story_source s JOIN source_article a ON a.id = s.source_article_id WHERE s.story_id = ?", id) { it.getBytes(1) }
                    .filterNotNull().map(Embedder::decode),
            )
        }
        val out = ArrayList<Pairing>()
        for (i in stories.indices) for (j in i + 1 until stories.size) {
            val a = stories[i]
            val b = stories[j]
            val headlines = Embedder.cosine(vectors[i], vectors[j]).toDouble()
            if (headlines < HEADLINE_FLOOR) continue
            // The writer itself called the one a consequence or a reversal of the other: two stories by design.
            if (a.followsFrom == b.id || b.followsFrom == a.id) continue
            // One rests on the act and the other does not: which of them should stand is not known here.
            if (a.restsOnAct != b.restsOnAct) continue
            if ((a.clusterId to b.id) in takenOut || (b.clusterId to a.id) in takenOut) continue
            // A "different" stands, as a cluster pair's does, until one of the two is re-written or the judge's
            // prompt has a later version. A pair the owner took apart is never asked about again.
            val was = apart[a.id to b.id]
            if (was != null) {
                val changed = listOfNotNull(rewritten[a.id], rewritten[b.id]).any { it > was.at }
                val later = was.prompt != OWNER && version(was.prompt) < StoryAttach.PROMPT.version
                if (was.prompt == OWNER || !(changed || later)) continue
            }
            val into = stands(a, b)
            val folded = if (into === a) b else a
            val ca = centre(a.id)
            val cb = centre(b.id)
            out += Pairing(folded, into, headlines, if (ca != null && cb != null) Embedder.cosine(ca, cb).toDouble() else null)
        }
        return out.sortedWith(compareByDescending<Pairing> { it.headlines }.thenBy { it.into.id }.thenBy { it.folded.id })
    }

    /** The version a prompt's name ends in ("prompt.attach.v1" is 1); 0 for a name that has none. */
    private fun version(prompt: String): Int = prompt.substringAfterLast(".v", "").toIntOrNull() ?: 0

    /** What the judge is shown of the story that would be folded: its own headline, then its sources' in the order they were published. */
    fun titles(store: Store, story: Story): List<String> = (
        listOf(story.headline) + store.query(
            """
            SELECT a.title FROM story_source s JOIN source_article a ON a.id = s.source_article_id
            WHERE s.story_id = ? ORDER BY COALESCE(a.published_at, a.fetched_at), a.id
            """,
            story.id,
        ) { it.getString(1) }
        ).distinct().take(TITLES)

    /**
     * The judge's word on [pair], or null when it gave none that can be used. The question is the attach judge's
     * own, in its own form: does CLUSTER report the same real-world event as one of STORIES. Here CLUSTER is the
     * story that would be folded and STORIES holds the one that would stand.
     */
    fun ask(store: Store, pair: Pairing, client: ModelClient): Verdict? {
        val input = buildJsonObject {
            put("CLUSTER", buildJsonObject { put("titles", buildJsonArray { titles(store, pair.folded).forEach { add(it) } }) })
            put("STORIES", buildJsonArray {
                add(buildJsonObject { put("id", pair.into.id); put("headline", pair.into.headline); put("summary", pair.into.summary) })
            })
        }.toString()
        val answer = client.ask(StoryAttach.PROMPT, input) { o ->
            val read = StoryAttach.read(o, setOf(pair.into.id))
            if (!read.passed) Checked.fail(read.errors)
            else Checked.ok(read.value to (o["reason"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty())
        }
        return when (answer) {
            is Answer.Ok -> {
                val (id, reason) = answer.value
                if (id != null) Verdict.Same(answer.model, reason) else Verdict.Different(answer.model, reason)
            }
            is Answer.Failed -> null
        }
    }

    private fun unconfirmed(store: Store, story: String): Boolean = Corroborate.outcome(
        store.query(
            "SELECT a.tier, s.is_independent, a.is_opinion FROM story_source s JOIN source_article a ON a.id = s.source_article_id WHERE s.story_id = ?",
            story,
        ) { Corroborate.Source(it.getString(1), it.getInt(2) == 1, it.getInt(3) == 1) },
    ) != Corroboration.PUBLISH

    /**
     * Folds [pair]'s one story into the other, in one transaction. The surviving story's text, role and date do not
     * change; its sources, its version and §9.4's count do.
     */
    fun fold(store: Store, pair: Pairing, verdict: Verdict.Same, now: Instant) {
        val folded = pair.folded.id
        val into = pair.into.id
        store.transaction {
            val had = store.query("SELECT source_article_id FROM story_source WHERE story_id = ?", into) { it.getString(1) }.toSet()
            // What the folded story rested on, the survivor rests on too. A new outlet is an independent source;
            // another article from an outlet the survivor has is not, exactly as for a cluster that joins.
            store.execute(
                """
                INSERT OR IGNORE INTO story_source (story_id, source_article_id, is_independent)
                SELECT ?, s.source_article_id,
                       CASE WHEN s.is_independent = 1 AND ${Clusterer.outletSql("a.outlet_domain")} NOT IN (
                         SELECT ${Clusterer.outletSql("a2.outlet_domain")} FROM story_source s2 JOIN source_article a2 ON a2.id = s2.source_article_id
                         WHERE s2.story_id = ?) THEN 1 ELSE 0 END
                FROM story_source s JOIN source_article a ON a.id = s.source_article_id WHERE s.story_id = ?
                """,
                into, into, folded,
            )
            val added = store.query("SELECT source_article_id FROM story_source WHERE story_id = ? ORDER BY 1", into) { it.getString(1) }.filter { it !in had }
            // Its clusters are the survivor's from here on: what the gate later passes in them, and what is asked
            // of a story's clusters, is asked of the story that is read.
            val clusters = store.query("SELECT id FROM event_cluster WHERE story_id = ? ORDER BY id", folded) { it.getString(1) }
            store.execute("UPDATE event_cluster SET story_id = ? WHERE story_id = ?", into, folded)
            val followers = store.query("SELECT id FROM story WHERE follows_from_id = ? AND id <> ? ORDER BY id", folded, into) { it.getString(1) }
            store.execute("UPDATE story SET follows_from_id = ? WHERE follows_from_id = ? AND id <> ?", into, folded, into)
            store.execute("UPDATE story SET version = version + 1, updated_at = ?, unconfirmed = ? WHERE id = ?", now, unconfirmed(store, into), into)
            val moved = buildJsonObject {
                put("clusters", buildJsonArray { clusters.forEach { add(it) } })
                put("sources", buildJsonArray { added.forEach { add(it) } })
                put("followers", buildJsonArray { followers.forEach { add(it) } })
            }
            store.execute(
                "INSERT INTO story_fold (folded_id, into_id, at, headlines, sources, prompt, model, reason, moved) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                folded, into, now, pair.headlines, pair.sources, StoryAttach.PROMPT.name, verdict.model, verdict.reason.take(REASON), moved.toString(),
            )
        }
    }

    /** Records that the judge called [pair] two events. */
    fun apart(store: Store, pair: Pairing, verdict: Verdict.Different, now: Instant) {
        apart(store, pair.folded.id, pair.into.id, pair.headlines, pair.sources, StoryAttach.PROMPT.name, verdict.model, verdict.reason, now)
    }

    private fun apart(store: Store, one: String, other: String, headlines: Double, sources: Double?, prompt: String, model: String, reason: String, now: Instant) {
        val (a, b) = listOf(one, other).sorted()
        store.execute(
            "INSERT OR REPLACE INTO story_apart (a_id, b_id, at, headlines, sources, prompt, model, reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            a, b, now, headlines, sources, prompt, model, reason.take(REASON),
        )
    }

    /** What became of a story named in `pipeline.story_unfold`. */
    enum class Unfolded { DONE, NOT_FOLDED, SURVIVOR_FOLDED }

    /**
     * Takes one fold apart: the folded story stands again exactly as it was, and the survivor gives back the
     * clusters, the sources and the followers the fold gave it. The pair is recorded as the owner's "two events".
     *
     * Where the survivor has since been folded into a third story, what it was given has moved on with it, so that
     * later fold has to be taken apart first ([Unfolded.SURVIVOR_FOLDED]). An article that reached the survivor
     * after the fold from an outlet the fold had brought stays counted as that outlet's second: the count errs
     * toward "Unconfirmed", never the other way.
     */
    fun unfold(store: Store, folded: String, now: Instant): Unfolded {
        class Row(val into: String, val headlines: Double, val sources: Double?, val moved: JsonObject)
        val row = store.query("SELECT into_id, headlines, sources, moved FROM story_fold WHERE folded_id = ?", folded) {
            Row(it.getString(1), it.getDouble(2), it.doubleOrNull("sources"), Json.parseToJsonElement(it.getString(4)) as JsonObject)
        }.firstOrNull() ?: return Unfolded.NOT_FOLDED
        if (store.long("SELECT COUNT(*) FROM story_fold WHERE folded_id = ?", row.into) > 0) return Unfolded.SURVIVOR_FOLDED
        fun ids(name: String) = (row.moved[name] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
        store.transaction {
            for (cluster in ids("clusters")) store.execute("UPDATE event_cluster SET story_id = ? WHERE id = ? AND story_id = ?", folded, cluster, row.into)
            for (article in ids("sources")) store.execute("DELETE FROM story_source WHERE story_id = ? AND source_article_id = ?", row.into, article)
            for (follower in ids("followers")) store.execute("UPDATE story SET follows_from_id = ? WHERE id = ? AND follows_from_id = ?", folded, follower, row.into)
            store.execute("UPDATE story SET version = version + 1, updated_at = ?, unconfirmed = ? WHERE id = ?", now, unconfirmed(store, row.into), row.into)
            store.execute("DELETE FROM story_fold WHERE folded_id = ?", folded)
            apart(store, folded, row.into, row.headlines, row.sources, OWNER, OWNER, UNFOLDED, now)
        }
        return Unfolded.DONE
    }

    /** As much of the judge's sentence as is kept. */
    private const val REASON = 300
}

/**
 * The job: takes apart what the owner's file names, then puts the closest pairs of stories to the judge and folds
 * the ones it calls one event ([StoryFold]). After the story job, so that two stories written in one run can be
 * folded before anything is published.
 */
class StoryFoldJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    /** The embedding model, as the vectors of a list of texts; null where the run has none. */
    private val embed: ((List<String>) -> List<FloatArray>)?,
) : Job {

    override fun run(context: JobContext): JobResult {
        val store = context.store
        val config = context.config
        val now = context.now()
        val counts = sortedMapOf<String, Long>()
        fun add(name: String) = counts.merge(name, 1L) { a, b -> a + b }
        // Both settings are read before anything is changed or asked: a slip in either stops the job here.
        val unfold = StoryFold.toUnfold(config)
        val limit = StoryFold.asksPerRun(config)

        // The owner's word first, and whether or not anything is folded here: a fold named in the file is undone.
        for (id in unfold) {
            when (StoryFold.unfold(store, id, now)) {
                StoryFold.Unfolded.DONE -> { add("unfolded"); context.log("fold: $id stands again as its own story (pipeline.story_unfold).") }
                StoryFold.Unfolded.SURVIVOR_FOLDED -> context.log("fold: $id cannot stand again yet: the story it was folded into has itself been folded. Name that one first.")
                StoryFold.Unfolded.NOT_FOLDED -> {}
            }
        }
        val skipped = when {
            !StoryFold.enabled(config) -> "Stories are not folded here (pipeline.story_fold)."
            key.isNullOrBlank() -> "OPENROUTER_API_KEY is not set."
            embed == null -> "The embedding model is not here, so no two headlines can be compared."
            else -> null
        }
        if (skipped != null || embed == null) return if (counts.isEmpty()) JobResult(skipped = skipped) else JobResult(counts)

        // A headline is embedded once a run, however often the pairs are read again.
        val vectors = HashMap<String, FloatArray>()
        val cached: (List<String>) -> List<FloatArray> = { texts ->
            val missing = texts.filter { it !in vectors }.distinct()
            if (missing.isNotEmpty()) missing.zip(embed(missing)).forEach { (text, vector) -> vectors[text] = vector }
            texts.map { vectors.getValue(it) }
        }
        counts["pairs"] = StoryFold.pairs(store, config, now, cached).size.toLong()
        if (counts["pairs"] == 0L) return JobResult(counts)
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        var asked = 0
        // The pairs whose question got no usable answer in this run. Such an answer settles nothing: the pair is
        // asked about again at the next run. It does not hold up the pairs behind it, which a pair that never
        // gets an answer would do at every run, being the closest; a second one ends the pass, since then it is
        // more likely the model than the question.
        val unanswered = HashSet<kotlin.Pair<String, String>>()
        while (asked < limit && !context.expired()) {
            // Read again at every turn: a fold changes which stories stand and how many sources each has, and
            // with that which pairs there are and which of two would stand.
            val pair = StoryFold.pairs(store, config, now, cached).firstOrNull { (it.folded.id to it.into.id) !in unanswered } ?: break
            asked++
            val verdict = StoryFold.ask(store, pair, client)
            if (verdict == null) {
                unanswered += pair.folded.id to pair.into.id
                if (unanswered.size >= 2) break
                continue
            }
            when (verdict) {
                is StoryFold.Verdict.Same -> {
                    StoryFold.fold(store, pair, verdict, now)
                    add("folded")
                    context.log("fold: \"${pair.folded.headline}\" (${pair.folded.id}) is folded into \"${pair.into.headline}\" (${pair.into.id}): ${verdict.reason}")
                }
                is StoryFold.Verdict.Different -> {
                    StoryFold.apart(store, pair, verdict, now)
                    add("apart")
                }
            }
        }
        counts["asked"] = asked.toLong()
        if (unanswered.isNotEmpty()) counts["unanswered"] = unanswered.size.toLong()
        counts["requests"] = client.requests
        return JobResult(counts)
    }

    companion object {
        const val NAME = "fold"

        /** Time for starting questions; one in flight is finished. Six take the fast model about four minutes. */
        val TIMEOUT: Duration = Duration.ofMinutes(8)
    }
}

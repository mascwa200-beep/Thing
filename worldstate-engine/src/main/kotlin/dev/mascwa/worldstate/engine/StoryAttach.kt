package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import kotlin.math.sqrt

/**
 * §9.3 step 4, "a new article attaches to an existing story", at the level of stories (DEV-11).
 *
 * The clustering joins articles within a cluster, but short headlines about one event are worded differently
 * enough that a later handful of articles can form a second cluster: on staging, three clusters about the
 * Canada–India trade deal stood at centroid cosines of 0.70 to 0.80, and each became its own story. So before
 * a passed cluster is written, it is compared with the stories of the attach window (B.3: 7 days):
 *
 * - **Candidates** share at least one named word and stand at `pipeline.story_attach_floor` (0.50) or more.
 *   Production put two clusters on that one deal at 0.58, under the first floor of 0.60, and a different
 *   deal had stood at 0.51 to 0.60: the same event and a different one overlap there, so the model decides.
 * - **At §9.3's own 0.82**, with a shared name and inside its 72 hours, the cluster attaches without asking.
 *   Step 3 calls two reports one event at 0.82 "within a 72-hour window", and step 4 attaches by step 3. This
 *   step first left the window out (DEV-30). On 2026-12-21 a cluster first reported 102 hours after a story
 *   stood at 0.823 to it with "iran" and "us" in common and joined it unasked: another event of the same
 *   standoff. So a cluster first reported more than `pipeline.cluster_window_hours` from the story's first
 *   report joins it only on the fast model's answer, like the gray band.
 * - **At 0.82 with no name in common** the story is a candidate all the same, and the fast model decides
 *   (DEV-27). Three times in three days a cluster stood at 0.83 or more to the story of its own event and shared
 *   no name with it as headlines are read ("U.S." and "US"; "Cuba" and "Cuban"; "Cyberattack" and
 *   "Cyberattacks"), so it was never compared and the event was written twice. A name can be written in more
 *   ways than any reading knows; at the clusterer's own similarity the pair is at least worth a question.
 *   Nothing joins on that closeness alone: without a shared name only the model's answer joins it.
 * - **Between the floor and 0.82**, the fast model decides "the same real-world event, not merely the same
 *   topic", as §9.3 sends its gray band to a fast model. Its answer must name one of the candidates or none.
 * - **Attached**, the cluster's articles become the story's sources (independent only from an outlet the story
 *   does not already have), the story's version increments and its corroboration is counted again (§9.4).
 *
 * When the model cannot be asked or does not answer usably, the cluster is written as its own story: a
 * duplicate is a smaller harm than a lost event.
 */
object StoryAttach {

    /** [apart]: the time between the story's first report and the cluster's (DEV-30). */
    class Candidate(
        val storyId: String, val headline: String, val summary: String, val cosine: Double, val shared: Set<String>,
        val apart: Duration = Duration.ZERO,
    )

    sealed interface Decision {
        data class Attach(val storyId: String, val askedModel: Boolean) : Decision
        data object New : Decision
    }

    const val MAX_CANDIDATES = 5
    private const val TITLES = 8

    val PROMPT = Prompt(
        id = "attach", version = 1, tier = Tier.FAST, maxTokens = 2000, reasoning = "low",
        task = """
            TASK
            Decide whether CLUSTER reports the same real-world event as one of the STORIES: the same actors
            doing the same thing, not merely the same topic, place or country, and not a related but separate
            event. A deal between two countries is not the same event as a deal one of them makes with another.
            OUTPUT
            {"same_event_story_id": an id from STORIES, or null, "reason": one sentence}
        """.trimIndent(),
    )

    /** The mean of unit vectors, made unit again: a cluster's or a story's place among the articles. */
    fun centroid(vectors: List<FloatArray>): FloatArray? {
        if (vectors.isEmpty()) return null
        val out = FloatArray(vectors[0].size)
        for (v in vectors) {
            val n = sqrt(v.fold(0f) { s, x -> s + x * x }).takeIf { it > 0f } ?: continue
            for (i in out.indices) out[i] += v[i] / n
        }
        val n = sqrt(out.fold(0f) { s, x -> s + x * x }).takeIf { it > 0f } ?: return null
        return FloatArray(out.size) { out[it] / n }
    }

    private fun clusterRows(store: Store, cluster: String) = store.query(
        "SELECT a.embedding, a.title FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id WHERE m.cluster_id = ?",
        cluster,
    ) { it.getBytes(1) to it.getString(2) }

    private fun storyRows(store: Store, story: String) = store.query(
        "SELECT a.embedding, a.title FROM story_source s JOIN source_article a ON a.id = s.source_article_id WHERE s.story_id = ?",
        story,
    ) { it.getBytes(1) to it.getString(2) }

    private fun names(titles: List<String>, extractor: EntityExtractor): Set<String> =
        titles.flatMap { extractor.ofHeadline(it) }.filter { ' ' !in it }.toSet()

    fun candidates(store: Store, config: EffectiveConfig, cluster: String, now: Instant, extractor: EntityExtractor): List<Candidate> {
        val mine = clusterRows(store, cluster)
        val centre = centroid(mine.mapNotNull { it.first }.map(Embedder::decode)) ?: return emptyList()
        val myNames = names(mine.map { it.second }, extractor)
        val since = now.minus(Duration.ofDays(config.double("pipeline", "attach_window_days").toLong()))
        val floor = config.at("pipeline", "story_attach_floor")?.jsonPrimitive?.doubleOrNull ?: DEFAULT_FLOOR
        val similarity = config.double("pipeline", "cluster_similarity")
        // A story that was folded into another is offered to no cluster: its event is the survivor's (U-23).
        // Nor is a cluster offered a story it was taken out of on the owner's word (DEV-29).
        val firstSeen = store.string("SELECT first_seen_at FROM event_cluster WHERE id = ?", cluster)?.let(Instant::parse)
        return store.query(
            "SELECT id, headline, summary, first_reported_at FROM story WHERE ${StoryFold.standing()} AND first_reported_at >= ? " +
                "AND id NOT IN (SELECT story_id FROM story_join_apart WHERE cluster_id = ?)",
            since, cluster,
        ) {
            (1..4).map { i -> it.getString(i) }
        }.mapNotNull { (id, headline, summary, firstReported) ->
            val theirs = storyRows(store, id)
            val c = centroid(theirs.mapNotNull { it.first }.map(Embedder::decode)) ?: return@mapNotNull null
            val cosine = Embedder.cosine(centre, c).toDouble()
            val shared = myNames intersect names(theirs.map { it.second }, extractor)
            val apart = if (firstSeen == null) Duration.ZERO else Duration.between(Instant.parse(firstReported), firstSeen).abs()
            if (cosine >= floor && (shared.isNotEmpty() || cosine >= similarity)) Candidate(id, headline, summary, cosine, shared, apart) else null
        }.sortedWith(compareByDescending<Candidate> { it.cosine }.thenBy { it.storyId }).take(MAX_CANDIDATES)
    }

    fun read(o: JsonObject, ids: Set<String>): Checked<String?> {
        val v = o["same_event_story_id"]
        val id = when {
            v == null || v is JsonNull -> null
            v is JsonPrimitive && v.isString -> v.content
            else -> return Checked.fail("same_event_story_id must be an id from STORIES or null.")
        }
        if (id != null && id !in ids) return Checked.fail("same_event_story_id $id is not one of STORIES.")
        val reason = (o["reason"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (reason.isNullOrBlank()) return Checked.fail("reason is missing.")
        return Checked.ok(id)
    }

    /**
     * The decision that costs no request, or null when the fast model has to be asked. No candidate story at all
     * means a story of its own, and the closest candidate at the clusterer's own similarity is the same event when
     * it shares a name; with no name in common the model is asked, however close (DEV-27). The story job makes
     * these for every waiting cluster, whatever its slow work reaches (U-14).
     */
    fun free(store: Store, config: EffectiveConfig, cluster: String, now: Instant, extractor: EntityExtractor): Decision? =
        free(config, candidates(store, config, cluster, now, extractor))

    /** The same, for candidates already read. */
    fun free(config: EffectiveConfig, candidates: List<Candidate>): Decision? {
        val closest = candidates.maxByOrNull { it.cosine } ?: return Decision.New
        // §9.3 step 3's whole rule: its similarity, a shared name and its window (DEV-30).
        val window = Duration.ofHours(config.double("pipeline", "cluster_window_hours").toLong())
        val oneEvent = closest.cosine >= config.double("pipeline", "cluster_similarity") && closest.shared.isNotEmpty() && closest.apart <= window
        return if (oneEvent) Decision.Attach(closest.storyId, false) else null
    }

    fun decide(store: Store, config: EffectiveConfig, cluster: String, now: Instant, extractor: EntityExtractor, client: ModelClient): Decision {
        val candidates = candidates(store, config, cluster, now, extractor)
        free(config, candidates)?.let { return it }
        // No usable answer: written as its own story, since a duplicate is a smaller harm than a lost event.
        return ask(store, cluster, candidates, client) ?: Decision.New
    }

    /**
     * The fast model's answer on a cluster whose [candidates] stand below similarity, or null when it gave none
     * that can be used. [decide] reads a missing answer as a story of the cluster's own, which is right just
     * before writing. A pass that only tidies the queue has to tell the two apart: nobody answering settles
     * nothing (StoryJob.settleAsked).
     */
    fun ask(store: Store, cluster: String, candidates: List<Candidate>, client: ModelClient): Decision? {
        val input = buildJsonObject {
            put("CLUSTER", buildJsonObject {
                put("titles", buildJsonArray { clusterRows(store, cluster).map { it.second }.distinct().take(TITLES).forEach { add(it) } })
            })
            put("STORIES", buildJsonArray {
                candidates.forEach { c -> add(buildJsonObject { put("id", c.storyId); put("headline", c.headline); put("summary", c.summary) }) }
            })
        }.toString()
        return when (val a = client.ask(PROMPT, input) { read(it, candidates.map { c -> c.storyId }.toSet()) }) {
            is Answer.Ok -> a.value?.let { Decision.Attach(it, true) } ?: Decision.New
            is Answer.Failed -> null
        }
    }

    fun attach(store: Store, cluster: String, storyId: String, now: Instant) {
        store.transaction {
            // U-11, U-13: where the gate has called some of the cluster's articles reports of a lead-up, only the
            // others report the act, so only those become the story's sources (StoryJob.actOnly).
            val act = StoryJob.actOnly(store, cluster)
            store.execute("UPDATE event_cluster SET story_id = ? WHERE id = ?", storyId, cluster)
            // A new outlet is an independent source; another article from an outlet the story has is not.
            if (!act) {
                store.execute(
                    """
                    INSERT OR IGNORE INTO story_source (story_id, source_article_id, is_independent)
                    SELECT ?, m.source_article_id,
                           CASE WHEN m.is_independent = 1 AND ${Clusterer.outletSql("a.outlet_domain")} NOT IN (
                             SELECT ${Clusterer.outletSql("a2.outlet_domain")} FROM story_source s2 JOIN source_article a2 ON a2.id = s2.source_article_id
                             WHERE s2.story_id = ?) THEN 1 ELSE 0 END
                    FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id WHERE m.cluster_id = ?
                    """,
                    storyId, storyId, cluster,
                )
            } else {
                for (m in StoryJob.members(store, cluster, true)) {
                    store.execute(
                        """
                        INSERT OR IGNORE INTO story_source (story_id, source_article_id, is_independent)
                        SELECT ?, a.id,
                               CASE WHEN ? = 1 AND ${Clusterer.outletSql("a.outlet_domain")} NOT IN (
                                 SELECT ${Clusterer.outletSql("a2.outlet_domain")} FROM story_source s2 JOIN source_article a2 ON a2.id = s2.source_article_id
                                 WHERE s2.story_id = ?) THEN 1 ELSE 0 END
                        FROM source_article a WHERE a.id = ?
                        """,
                        storyId, m.independent, storyId, m.articleId,
                    )
                }
            }
            val sources = store.query(
                "SELECT a.tier, s.is_independent, a.is_opinion FROM story_source s JOIN source_article a ON a.id = s.source_article_id WHERE s.story_id = ?",
                storyId,
            ) { Corroborate.Source(it.getString(1), it.getInt(2) == 1, it.getInt(3) == 1) }
            val unconfirmed = Corroborate.outcome(sources) != Corroboration.PUBLISH
            store.execute("UPDATE story SET version = version + 1, updated_at = ?, unconfirmed = ? WHERE id = ?", now, unconfirmed, storyId)
            store.execute("UPDATE review_task SET status = 'RESOLVED' WHERE cluster_id = ? AND status = 'OPEN'", cluster)
        }
    }

    const val DEFAULT_FLOOR = 0.50

    /** `pipeline.story_unjoin`: the clusters the owner wants taken out of the story they joined. Anything but a list of ids is refused. */
    fun toUnjoin(config: EffectiveConfig): List<String> {
        val e = config.at("pipeline", "story_unjoin") ?: return emptyList()
        val ids = (e as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.takeIf { id -> id.isNotBlank() } }
        if (ids == null || ids.any { it == null }) throw ConfigError("pipeline.story_unjoin must be a list of cluster ids, not $e.")
        return ids.filterNotNull().distinct()
    }

    /** What became of a cluster named in `pipeline.story_unjoin`. */
    sealed interface Unjoined {
        /** Taken out of [story]; [sources] are the articles that stopped being the story's sources. */
        class Done(val story: String, val sources: List<String>) : Unjoined

        /** Left where it is, and [why]. */
        class Refused(val why: String) : Unjoined

        /** It belongs to no story, so there is nothing to take apart. */
        data object NotJoined : Unjoined
    }

    /**
     * Takes one join apart (DEV-29). A join is right far more often than not, but a wrong one makes another
     * event's reports the story's sources, and §9.4 counts them: on 2026-12-21 a report that a blockade lets aid
     * ships pass joined the story of an order to challenge that blockade, at similarity and unasked (DEV-30),
     * and its one Tier 1 article turned the story from Unconfirmed to confirmed.
     *
     * The cluster's articles stop being the story's sources, §9.4's count is taken again, and the cluster has no
     * story, so the story job takes it up as it would any passed cluster; it is never offered that story again
     * (`story_join_apart`), and a story written from it is not put to the fold judge beside that story.
     *
     * Not taken apart here: a story's own first cluster, which is no join; a cluster a re-write made the story
     * rest on; a cluster that would leave the story with no source; and a cluster a fold brought, which is
     * undone by taking the fold apart. An article that reached the story later from an outlet this cluster had
     * brought stays counted as that outlet's second: the count errs toward "Unconfirmed", never the other way.
     */
    fun unjoin(store: Store, cluster: String, now: Instant): Unjoined {
        val story = store.string("SELECT story_id FROM event_cluster WHERE id = ?", cluster) ?: return Unjoined.NotJoined
        if (store.string("SELECT cluster_id FROM story WHERE id = ?", story) == cluster) {
            return Unjoined.Refused("the story was written from this cluster, which is no join.")
        }
        if (store.long("SELECT COUNT(*) FROM story_act WHERE story_id = ? AND cluster_id = ?", story, cluster) > 0) {
            return Unjoined.Refused("the story was re-written from this cluster's reports and rests on them.")
        }
        val byFold = store.query("SELECT moved FROM story_fold WHERE into_id = ?", story) { it.getString(1) }.any { moved ->
            ((Json.parseToJsonElement(moved) as? JsonObject)?.get("clusters") as? JsonArray).orEmpty().any { (it as? JsonPrimitive)?.content == cluster }
        }
        if (byFold) return Unjoined.Refused("a fold brought it to this story; take that fold apart (pipeline.story_unfold).")
        return store.transaction {
            val mine = store.query(
                """
                SELECT s.source_article_id FROM story_source s JOIN cluster_member m ON m.source_article_id = s.source_article_id
                WHERE s.story_id = ? AND m.cluster_id = ? ORDER BY 1
                """,
                story, cluster,
            ) { it.getString(1) }
            if (store.long("SELECT COUNT(*) FROM story_source WHERE story_id = ?", story) == mine.size.toLong()) {
                return@transaction Unjoined.Refused("the story has no other source.")
            }
            for (article in mine) store.execute("DELETE FROM story_source WHERE story_id = ? AND source_article_id = ?", story, article)
            store.execute("UPDATE event_cluster SET story_id = NULL WHERE id = ?", cluster)
            val sources = store.query(
                "SELECT a.tier, s.is_independent, a.is_opinion FROM story_source s JOIN source_article a ON a.id = s.source_article_id WHERE s.story_id = ?",
                story,
            ) { Corroborate.Source(it.getString(1), it.getInt(2) == 1, it.getInt(3) == 1) }
            val unconfirmed = Corroborate.outcome(sources) != Corroboration.PUBLISH
            store.execute("UPDATE story SET version = version + 1, updated_at = ?, unconfirmed = ? WHERE id = ?", now, unconfirmed, story)
            store.execute(
                "INSERT OR REPLACE INTO story_join_apart (cluster_id, story_id, at, sources) VALUES (?, ?, ?, ?)",
                cluster, story, now, JsonArray(mine.map { JsonPrimitive(it) }).toString(),
            )
            Unjoined.Done(story, mine)
        }
    }
}

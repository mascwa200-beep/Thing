package dev.mascwa.worldstate.engine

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
 * - **At §9.3's own 0.82**, with a shared name, the cluster attaches without asking.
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

    class Candidate(val storyId: String, val headline: String, val summary: String, val cosine: Double, val shared: Set<String>)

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
        return store.query("SELECT id, headline, summary FROM story WHERE ${StoryFold.standing()} AND first_reported_at >= ?", since) {
            Triple(it.getString(1), it.getString(2), it.getString(3))
        }.mapNotNull { (id, headline, summary) ->
            val theirs = storyRows(store, id)
            val c = centroid(theirs.mapNotNull { it.first }.map(Embedder::decode)) ?: return@mapNotNull null
            val cosine = Embedder.cosine(centre, c).toDouble()
            val shared = myNames intersect names(theirs.map { it.second }, extractor)
            if (cosine >= floor && (shared.isNotEmpty() || cosine >= similarity)) Candidate(id, headline, summary, cosine, shared) else null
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
        if (closest.cosine >= config.double("pipeline", "cluster_similarity") && closest.shared.isNotEmpty()) return Decision.Attach(closest.storyId, false)
        return null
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
                           CASE WHEN m.is_independent = 1 AND a.outlet_domain NOT IN (
                             SELECT a2.outlet_domain FROM story_source s2 JOIN source_article a2 ON a2.id = s2.source_article_id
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
                               CASE WHEN ? = 1 AND a.outlet_domain NOT IN (
                                 SELECT a2.outlet_domain FROM story_source s2 JOIN source_article a2 ON a2.id = s2.source_article_id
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
}

package dev.mascwa.worldstate.engine

import java.sql.ResultSet
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.UUID

/** The numbers §9.3 names, read from `pipeline.*` (B.3 defaults). */
data class ClusterRules(
    val copyDistance: Int = 3,
    val similar: Float = 0.82f,
    val grayLow: Float = 0.75f,
    val window: Duration = Duration.ofHours(72),
    val attach: Duration = Duration.ofDays(7),
) {
    companion object {
        fun from(config: EffectiveConfig) = ClusterRules(
            copyDistance = config.double("pipeline", "simhash_max_distance").toInt(),
            similar = config.double("pipeline", "cluster_similarity").toFloat(),
            grayLow = config.double("pipeline", "cluster_tiebreak_low").toFloat(),
            window = Duration.ofHours(config.double("pipeline", "cluster_window_hours").toLong()),
            attach = Duration.ofDays(config.double("pipeline", "attach_window_days").toLong()),
        )
    }
}

/** One article as the clusterer sees it. */
class Item(
    val id: String,
    val at: Instant,
    val domain: String,
    val wire: String?,
    val simhash: Long?,
    val vector: FloatArray?,
    val entities: Set<String>,
) {
    var cluster: String? = null
    var clusterFirstSeen: Instant? = null
}

/** Why an article joined the cluster it did (`cluster_member.rule`). */
enum class JoinRule { SEED, COPY, SIMILAR, GRAY_BAND }

data class Decision(val clusterOf: Item?, val rule: JoinRule, val similarity: Float?, val copyOf: Item?)

/**
 * §9.3 steps 2–4 as one decision per article, pure so the rules can be tested without a database.
 *
 * In order:
 * 1. **Copy.** A held article within Hamming distance [ClusterRules.copyDistance] of this one's SimHash:
 *    the same text, so the same story, whatever the vectors say. A copy is never an independent source.
 * 2. **Same event.** The most similar held article within the 72-hour window whose cosine is at least
 *    0.82, sharing at least one distinctive named entity.
 * 3. **Gray band** (0.75 to 0.82). The spec sends these to the fast model. Phase 1 makes no model calls
 *    (DECISIONS.md F-01), so PLAN.md's deterministic rule applies instead: they join only when they share
 *    at least two distinctive entities. Phase 2 can put the model back without changing anything else.
 * 4. Otherwise the article starts a cluster of its own.
 *
 * A cluster accepts an article only while the article falls within 7 days of the cluster's first one
 * (PIP-07). "Distinctive" is decided by the caller, from how common an entity is in the current window:
 * "us" or "trump" alone links half of any week's news, so an entity carried by many articles does not
 * count as shared.
 */
class Clusterer(private val rules: ClusterRules, private val distinctive: (String) -> Boolean) {

    fun decide(item: Item, held: List<Item>): Decision {
        val eligible = held.filter { h ->
            val first = h.clusterFirstSeen ?: return@filter false
            h.cluster != null && h.id != item.id && Duration.between(first, item.at).abs() <= rules.attach
        }
        if (item.simhash != null) {
            eligible.firstOrNull { h -> h.simhash != null && SimHash.distance(h.simhash, item.simhash) <= rules.copyDistance }
                ?.let { return Decision(it, JoinRule.COPY, it.vector?.let { v -> item.vector?.let { Embedder.cosine(v, it) } }, it) }
        }
        val vector = item.vector ?: return Decision(null, JoinRule.SEED, null, null)
        var best: Item? = null
        var bestScore = -1f
        var bestRule = JoinRule.SEED
        for (h in eligible) {
            val hv = h.vector ?: continue
            if (Duration.between(h.at, item.at).abs() > rules.window) continue
            val score = Embedder.cosine(vector, hv)
            if (score < rules.grayLow || score <= bestScore) continue
            val shared = item.entities.count { it in h.entities && distinctive(it) }
            val rule = when {
                score >= rules.similar && shared >= 1 -> JoinRule.SIMILAR
                score < rules.similar && shared >= 2 -> JoinRule.GRAY_BAND
                else -> continue
            }
            best = h
            bestScore = score
            bestRule = rule
        }
        return if (best != null) Decision(best, bestRule, bestScore, null) else Decision(null, JoinRule.SEED, null, null)
    }

    companion object {
        /**
         * §9.3 step 5: an article is an independent source when it comes from an outlet the cluster does
         * not already have, is not a copy, and does not carry a wire service the cluster already carries.
         */
        fun independent(item: Item, rule: JoinRule, members: List<Item>): Boolean {
            if (rule == JoinRule.COPY) return false
            if (members.any { it.domain == item.domain }) return false
            if (item.wire != null && members.any { it.wire == item.wire }) return false
            return true
        }

        /** An entity is common, so not evidence of one event, when more than max(10, 3%) of the window's articles carry it. */
        fun distinctiveIn(documentFrequency: Map<String, Int>, articles: Int): (String) -> Boolean {
            val limit = maxOf(10.0, 0.03 * articles)
            return { e -> (documentFrequency[e] ?: 0) <= limit }
        }

        fun newId(): String = UUID.randomUUID().toString()
    }
}

/**
 * §9.3 steps 2–5 over the state file. Every article not yet in a cluster, oldest first, either joins the
 * cluster its [Clusterer] decision names or starts one of its own.
 *
 * Idempotent (ARC-05): an article is decided once, in the transaction that writes its membership, and a
 * re-run finds nothing new to decide. A cluster's `version` goes up by one each time it gains an article,
 * which is how Phase 2 will know a story needs another look.
 *
 * With the model on the runner ([vectors]), an article waits until it has a vector, so one missed by the
 * embed job's deadline is decided next run rather than seeded alone for ever. Without the model, articles
 * are decided on SimHash copies alone, and the counts say so.
 */
class ClusterJob(
    private val vectors: Boolean,
    private val extractor: EntityExtractor = EntityExtractor.bundled(),
) : Job {
    override fun run(context: JobContext): JobResult {
        val store = context.store
        val rules = ClusterRules.from(context.config)
        val now = context.now()
        val stamp = Utc.format(now)

        // What can still be joined: every member of a cluster whose first article is inside the attach
        // window (PIP-07). Older clusters are closed and never loaded.
        val openSince = Utc.format(now.minus(rules.attach))
        val held = store.query(
            """
            SELECT a.id, a.title, a.lead, a.outlet_domain, a.wire_attribution, a.simhash, a.embedding,
                   COALESCE(a.published_at, a.fetched_at) AS at, m.cluster_id, c.first_seen_at
            FROM cluster_member m
            JOIN source_article a ON a.id = m.source_article_id
            JOIN event_cluster c ON c.id = m.cluster_id
            WHERE c.first_seen_at >= ?
            """,
            openSince,
        ) { row ->
            item(row).also {
                it.cluster = row.getString("cluster_id")
                it.clusterFirstSeen = Utc.parse(row.getString("first_seen_at"))
            }
        }.toMutableList()

        val pending = store.query(
            """
            SELECT a.id, a.title, a.lead, a.outlet_domain, a.wire_attribution, a.simhash, a.embedding,
                   COALESCE(a.published_at, a.fetched_at) AS at
            FROM source_article a
            WHERE NOT EXISTS (SELECT 1 FROM cluster_member m WHERE m.source_article_id = a.id)
              AND a.fetched_at >= ?
            ORDER BY at, a.id
            """,
            openSince,
        ) { item(it) }
        val ready = if (vectors) pending.filter { it.vector != null } else pending

        // "Distinctive" is measured over the same-event window around now: an entity most of the window's
        // articles carry ("us", "trump") is not evidence that two of them report one event.
        val windowStart = now.minus(rules.window)
        val recent = (held + pending).filter { !it.at.isBefore(windowStart) }
        val frequency = HashMap<String, Int>()
        for (i in recent) for (e in i.entities) frequency[e] = (frequency[e] ?: 0) + 1
        val clusterer = Clusterer(rules, Clusterer.distinctiveIn(frequency, recent.size))

        val members = held.groupByTo(HashMap()) { it.cluster!! }
        val counts = sortedMapOf<String, Long>()
        fun add(key: String) { counts[key] = (counts[key] ?: 0) + 1 }
        var decided = 0
        for (chunk in ready.chunked(200)) {
            if (context.expired()) break
            store.transaction {
                for (item in chunk) {
                    val decision = clusterer.decide(item, held)
                    val target = decision.clusterOf
                    if (target == null) {
                        val id = Clusterer.newId()
                        store.execute(
                            "INSERT INTO event_cluster (id, first_seen_at, last_seen_at, created_at, updated_at, version) " +
                                "VALUES (?, ?, ?, ?, ?, 1)",
                            id, Utc.format(item.at), Utc.format(item.at), stamp, stamp,
                        )
                        member(store, id, item, decision, independent = true, stamp)
                        item.cluster = id
                        item.clusterFirstSeen = item.at
                        members[id] = mutableListOf(item)
                        add("seeded")
                    } else {
                        val id = target.cluster!!
                        val group = members.getValue(id)
                        val independent = Clusterer.independent(item, decision.rule, group)
                        member(store, id, item, decision, independent, stamp)
                        store.execute(
                            "UPDATE event_cluster SET last_seen_at = MAX(last_seen_at, ?), updated_at = ?, " +
                                "version = version + 1 WHERE id = ?",
                            Utc.format(item.at), stamp, id,
                        )
                        item.cluster = id
                        item.clusterFirstSeen = target.clusterFirstSeen
                        group += item
                        add(decision.rule.name.lowercase())
                    }
                    held += item
                    decided++
                }
            }
        }
        if (ready.size > decided) counts["deferred"] = (ready.size - decided).toLong()
        if (pending.size > ready.size) counts["waiting_for_vector"] = (pending.size - ready.size).toLong()
        if (!vectors && pending.isNotEmpty()) counts["without_vectors"] = pending.size.toLong()
        return JobResult(counts)
    }

    private fun member(store: Store, cluster: String, item: Item, d: Decision, independent: Boolean, stamp: String) {
        store.execute(
            "INSERT INTO cluster_member (cluster_id, source_article_id, copy_of, is_independent, similarity, rule, joined_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)",
            cluster, item.id, d.copyOf?.id, independent, d.similarity?.toDouble(), d.rule.name, stamp,
        )
    }

    private fun item(row: ResultSet): Item = Item(
        id = row.getString("id"),
        at = Utc.parse(row.getString("at")),
        domain = row.getString("outlet_domain"),
        wire = row.getString("wire_attribution"),
        simhash = row.longOrNull("simhash"),
        vector = row.getBytes("embedding")?.let { Embedder.decode(it) },
        entities = extractor.of(row.getString("title"), row.getString("lead")),
    )
}

/** The clusters as the run's log shows them: how many, how big, and the largest with their headlines. */
object ClusterSummary {
    fun lines(store: Store, largest: Int = 10, titles: Int = 4): List<String> {
        val total = store.long("SELECT COUNT(*) FROM event_cluster")
        if (total == 0L) return listOf("There are no clusters yet.")
        val multi = store.long("SELECT COUNT(*) FROM (SELECT cluster_id FROM cluster_member GROUP BY cluster_id HAVING COUNT(*) > 1)")
        val rules = store.query("SELECT rule, COUNT(*) FROM cluster_member GROUP BY rule ORDER BY rule") { "${it.getString(1)} ${it.getLong(2)}" }
        val top = store.query(
            """
            SELECT cluster_id, COUNT(*) AS n, SUM(is_independent) AS ind FROM cluster_member
            GROUP BY cluster_id HAVING n > 1 ORDER BY n DESC, cluster_id LIMIT ?
            """,
            largest,
        ) { Triple(it.getString(1), it.getLong(2), it.getLong(3)) }
        return buildList {
            add("Clusters: $total, of which $multi hold more than one article. Joins by rule: ${rules.joinToString(", ")}.")
            for ((id, n, independent) in top) {
                add("  $n articles, $independent independent:")
                store.query(
                    """
                    SELECT a.outlet_domain, a.title, m.rule, m.similarity FROM cluster_member m
                    JOIN source_article a ON a.id = m.source_article_id WHERE m.cluster_id = ?
                    ORDER BY m.joined_at, a.published_at LIMIT ?
                    """,
                    id, titles,
                ) {
                    val sim = it.doubleOrNull("similarity")?.let { s -> " %.2f".format(java.util.Locale.US, s) }.orEmpty()
                    "    ${it.getString(3).lowercase()}$sim ${it.getString(1)}: ${it.getString(2)}"
                }.forEach { add(it) }
            }
        }
    }
}

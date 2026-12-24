package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.ClusterArticle
import dev.mascwa.worldstate.payload.ClusterItem
import dev.mascwa.worldstate.payload.Clusters
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Builds `v1.clusters.json` from the state file: every cluster whose newest article is within [WINDOW],
 * the largest first, each with all its articles in the order they joined.
 */
object ClusterPayload {
    /** One day of clusters, about a megabyte: what Phase 1's spot-check reads, without the whole state file. */
    val WINDOW: Duration = Duration.ofHours(24)

    /** The credit each source asks for. GDELT's data is open, and it asks to be cited (owner.json `_sources`). */
    private val ATTRIBUTION = mapOf("gdelt" to "Articles found through the GDELT Project (gdeltproject.org).")

    fun build(store: Store, environment: String, now: Instant, window: Duration = WINDOW): Clusters {
        val since = now.minus(window)
        class Row(val cluster: String, val source: String, val article: ClusterArticle)
        val rows = store.query(
            """
            SELECT m.cluster_id, a.source_api, a.title, a.url, a.outlet_domain, a.published_at, m.rule, m.similarity,
                   m.is_independent, ${Translate.TRANSLATED_FROM}
            FROM event_cluster c
            JOIN cluster_member m ON m.cluster_id = c.id
            JOIN source_article a ON a.id = m.source_article_id
            WHERE c.last_seen_at >= ?
            ORDER BY m.cluster_id, m.joined_at, CASE m.rule WHEN 'SEED' THEN 0 ELSE 1 END,
                     COALESCE(a.published_at, a.fetched_at), a.canonical_url
            """,
            since,
        ) { rs ->
            Row(
                cluster = rs.getString(1),
                source = rs.getString(2),
                article = ClusterArticle(
                    title = Translate.shown(rs.getString(3), rs.getString(10)),
                    url = rs.getString(4),
                    outlet = rs.getString(5),
                    publishedAt = rs.getString(6),
                    rule = rs.getString(7).lowercase(Locale.ROOT),
                    similarity = rs.doubleOrNull("similarity")?.let { (it * 1000).roundToLong() / 1000.0 },
                    independent = rs.getInt(9) == 1,
                ),
            )
        }
        val members = rows.groupBy({ it.cluster }, { it.article })
        val items = store.query("SELECT id, first_seen_at, last_seen_at FROM event_cluster WHERE last_seen_at >= ?", since) {
            Triple(it.getString(1), it.getString(2), it.getString(3))
        }.mapNotNull { (id, first, last) ->
            // A cluster whose articles have all been cleaned away has nothing to show.
            val list = members[id] ?: return@mapNotNull null
            ClusterItem(
                id = id,
                headline = headline(list),
                firstSeenAt = first,
                lastSeenAt = last,
                articles = list.size,
                independent = list.count { it.independent },
                outlets = list.map { it.outlet }.distinct().size,
                members = list,
            )
        }.sortedWith(compareByDescending<ClusterItem> { it.articles }.thenByDescending { it.lastSeenAt }.thenBy { it.id })
        return Clusters(
            environment = environment,
            generatedAt = Utc.format(now),
            windowHours = window.toHours(),
            attribution = rows.map { it.source }.distinct().sorted().map { ATTRIBUTION[it] ?: "Articles from $it." },
            clusters = items,
        )
    }

    /**
     * The headline a cluster is shown under: the title most of its articles carry, counting titles that
     * differ only in case or spacing as one. Outlet names were cut from titles as they were stored, so
     * syndicated copies agree. On a tie, the headline that arrived first wins.
     */
    fun headline(members: List<ClusterArticle>): String {
        require(members.isNotEmpty()) { "a cluster has at least one article" }
        val groups = LinkedHashMap<String, MutableList<ClusterArticle>>()
        for (m in members) groups.getOrPut(m.title.lowercase(Locale.ROOT).replace(SPACES, " ").trim()) { mutableListOf() } += m
        // maxBy keeps the first of equal maxima, and the groups are in the order their first title arrived.
        return groups.values.maxBy { it.size }.first().title
    }

    private val SPACES = Regex("\\s+")
}

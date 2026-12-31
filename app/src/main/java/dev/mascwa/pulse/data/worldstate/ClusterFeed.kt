package dev.mascwa.pulse.data.worldstate

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.time.Instant

/**
 * The engine's `v1.clusters.json`: the last day's events, each one a group of articles about the same thing,
 * as World State's News tab shows them.
 *
 * Read as a JSON tree, leniently, for the reason [ConsoleManifest] gives. A cluster or article missing
 * the fields it cannot be shown without (an id and headline; a title and link) is left out rather than
 * drawn half-empty.
 *
 * ⚠️ A cluster named twice is shown once, and so is an article within one. The News tab keys its list
 * by cluster id, and a repeated key in a lazy list throws.
 */
data class ClusterFeed(
    val environment: String?,
    val generatedAt: Instant?,
    val windowHours: Long?,
    /** The credit each source asks for, shown under the list (GDELT asks to be named). */
    val attribution: List<String>,
    val clusters: List<Cluster>,
) {
    data class Cluster(
        val id: String,
        val headline: String,
        val firstSeenAt: Instant?,
        val lastSeenAt: Instant?,
        val articles: Int,
        /** Articles that are not copies of another one in the cluster: the separate reports. */
        val independent: Int,
        val outlets: Int,
        val members: List<Member>,
    ) {
        /** Reported by more than one outlet: what the News tab calls developing. */
        val developing: Boolean get() = outlets >= 2
    }

    data class Member(
        val title: String,
        val url: String,
        val outlet: String?,
        val publishedAt: Instant?,
        /** How it joined: "seed", "similar", "copy" or the gray-band rules, as the engine wrote it. */
        val rule: String?,
        val independent: Boolean,
    )

    companion object {
        /** The feed in [text], or null when [text] is not a JSON object at all. */
        fun parse(text: String): ClusterFeed? {
            val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
            return ClusterFeed(
                environment = root.str("environment"),
                generatedAt = root.instant("generated_at"),
                windowHours = root.long("window_hours"),
                attribution = root.strings("attribution"),
                clusters = root.objects("clusters").mapNotNull(::cluster).distinctBy { it.id },
            )
        }

        private fun cluster(c: JsonObject): Cluster? {
            val id = c.str("id") ?: return null
            val headline = c.str("headline") ?: return null
            val members = c.objects("members").mapNotNull { m ->
                val title = m.str("title") ?: return@mapNotNull null
                val url = m.str("url")?.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: return@mapNotNull null
                Member(title, url, m.str("outlet"), m.instant("published_at"), m.str("rule"), m.bool("independent") ?: true)
            }.distinctBy { it.url }
            return Cluster(
                id = id,
                headline = headline,
                firstSeenAt = c.instant("first_seen_at"),
                lastSeenAt = c.instant("last_seen_at"),
                articles = c.int("articles") ?: members.size,
                independent = c.int("independent") ?: members.count { it.independent },
                outlets = c.int("outlets") ?: members.mapNotNull { it.outlet }.distinct().size,
                members = members,
            )
        }
    }
}

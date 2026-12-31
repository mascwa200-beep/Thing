package dev.mascwa.pulse.data.worldstate

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.time.Duration
import java.time.Instant
import kotlin.math.pow

/**
 * The engine's `v1.ticker.json` (Phase 2): one light card per written story in the 72-hour window. The full
 * stories are in `v1.stories.json` ([StoriesFeed]), read when one is opened.
 *
 * Read leniently, like [ClusterFeed]: a card without an id or headline is left out rather than drawn half
 * empty, and an id named twice is shown once, because the News tab keys its list by id.
 */
data class TickerFeed(
    val environment: String?,
    val generatedAt: Instant?,
    val windowHours: Long?,
    val halfLifeHours: Double,
    val cards: List<Card>,
) {
    data class Card(
        val id: String,
        val clusterId: String?,
        val headline: String,
        val deck: String,
        val crawl: String,
        val role: String?,
        val roleLabel: String,
        val systemLabel: String?,
        val magnitude: String?,
        val velocityLabel: String?,
        val sensitive: Boolean,
        val unconfirmed: Boolean,
        val firstReportedAt: Instant?,
        val baseScore: Double,
        val storyline: String?,
        val sources: Int,
    ) {
        /** §3.4 on the phone: the base score halved every [halfLifeHours] of age (relevance joins in Phase 9). */
        fun score(now: Instant, halfLifeHours: Double): Double {
            val ageHours = firstReportedAt?.let { Duration.between(it, now).toMinutes().coerceAtLeast(0) / 60.0 } ?: return 0.0
            return baseScore * 0.5.pow(ageHours / halfLifeHours.coerceAtLeast(1.0))
        }
    }

    /** The cards, highest score first at [now]. */
    fun ranked(now: Instant): List<Card> = cards.sortedWith(compareByDescending<Card> { it.score(now, halfLifeHours) }.thenBy { it.id })

    companion object {
        fun parse(text: String): TickerFeed? {
            val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
            if (root["items"] == null) return null
            return TickerFeed(
                environment = root.str("environment"),
                generatedAt = root.instant("generated_at"),
                windowHours = root.long("window_hours"),
                halfLifeHours = root.double("half_life_hours") ?: 24.0,
                cards = root.objects("items").mapNotNull(::card).distinctBy { it.id },
            )
        }

        private fun card(o: JsonObject): Card? {
            val id = o.str("id") ?: return null
            val headline = o.str("headline") ?: return null
            return Card(
                id = id, clusterId = o.str("cluster_id"), headline = headline, deck = o.str("deck").orEmpty(),
                crawl = o.str("crawl").orEmpty(), role = o.str("role"), roleLabel = o.str("role_label") ?: o.str("role").orEmpty(),
                systemLabel = o.str("system_label"), magnitude = o.str("magnitude"), velocityLabel = o.str("velocity_label"),
                sensitive = o.bool("sensitive") ?: false, unconfirmed = o.bool("unconfirmed") ?: false,
                firstReportedAt = o.instant("first_reported_at"), baseScore = o.double("base_score") ?: 1.0,
                storyline = o.str("storyline"), sources = o.int("sources") ?: 0,
            )
        }
    }
}

/**
 * The engine's `v1.stories.json`: each written story in full, with the sources it was checked against.
 * Headlines and links only from the sources; the text is the engine's own (F-02).
 */
data class StoriesFeed(val environment: String?, val generatedAt: Instant?, val stories: List<Story>) {

    data class Story(
        val id: String,
        val clusterId: String?,
        val headline: String,
        val deck: String,
        val summary: String,
        val coverLine: String?,
        val script: String,
        val worldLine: String?,
        val keyFigures: List<Figure>,
        val quote: Quote?,
        val roleLabel: String,
        val systemLabel: String?,
        val magnitude: String?,
        val velocityLabel: String?,
        val sensitive: Boolean,
        val unconfirmed: Boolean,
        val limitedSourceText: Boolean,
        val firstReportedAt: Instant?,
        val storyline: Storyline?,
        val sources: List<Source>,
        val players: List<Player>,
    )

    data class Figure(val figure: String, val label: String, val attribution: String)
    data class Quote(val text: String, val speaker: String, val outlet: String?)
    data class Storyline(val title: String, val definition: String?)
    data class Source(val title: String, val url: String, val outlet: String?, val tier: String?, val independent: Boolean)
    data class Player(val name: String, val kind: String?, val role: String?)

    fun byId(id: String): Story? = stories.firstOrNull { it.id == id }

    companion object {
        fun parse(text: String): StoriesFeed? {
            val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
            if (root["stories"] == null) return null
            return StoriesFeed(root.str("environment"), root.instant("generated_at"), root.objects("stories").mapNotNull(::story).distinctBy { it.id })
        }

        private fun story(o: JsonObject): Story? {
            val id = o.str("id") ?: return null
            val headline = o.str("headline") ?: return null
            val sensitive = o.bool("sensitive") ?: false
            return Story(
                id = id, clusterId = o.str("cluster_id"), headline = headline, deck = o.str("deck").orEmpty(),
                summary = o.str("summary").orEmpty(),
                // §18.1: a sensitive story is shown without a cover line or quote, whatever the payload holds.
                coverLine = o.str("cover_line").takeUnless { sensitive },
                script = o.str("broadcast_script").orEmpty(), worldLine = o.str("world_line"),
                keyFigures = o.objects("key_figures").mapNotNull { f ->
                    val figure = f.str("figure") ?: return@mapNotNull null
                    Figure(figure, f.str("label").orEmpty(), f.str("attribution").orEmpty())
                },
                quote = o.obj("quote")?.takeUnless { sensitive }?.let { q ->
                    val t = q.str("text"); val sp = q.str("speaker")
                    if (t == null || sp == null) null else Quote(t, sp, q.str("outlet"))
                },
                roleLabel = o.str("role_label") ?: o.str("role").orEmpty(), systemLabel = o.str("system_label"),
                magnitude = o.str("magnitude"), velocityLabel = o.str("velocity_label"), sensitive = sensitive,
                unconfirmed = o.bool("unconfirmed") ?: false, limitedSourceText = o.bool("limited_source_text") ?: false,
                firstReportedAt = o.instant("first_reported_at"),
                storyline = o.obj("storyline")?.let { l -> l.str("title")?.let { Storyline(it, l.str("definition")) } },
                sources = o.objects("sources").mapNotNull { s ->
                    val title = s.str("title") ?: return@mapNotNull null
                    val url = s.str("url")?.takeIf { it.startsWith("https://") || it.startsWith("http://") } ?: return@mapNotNull null
                    Source(title, url, s.str("outlet"), s.str("tier"), s.bool("independent") ?: true)
                }.distinctBy { it.url },
                players = o.objects("players").mapNotNull { p -> p.str("name")?.let { Player(it, p.str("kind"), p.str("role_in_story")) } },
            )
        }
    }
}

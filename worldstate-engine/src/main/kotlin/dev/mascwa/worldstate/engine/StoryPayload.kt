package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.GateDay
import dev.mascwa.worldstate.payload.GateSummary
import dev.mascwa.worldstate.payload.GroupItem
import dev.mascwa.worldstate.payload.KeyFigureItem
import dev.mascwa.worldstate.payload.ModelUseSummary
import dev.mascwa.worldstate.payload.PipelineSummary
import dev.mascwa.worldstate.payload.PlaceItem
import dev.mascwa.worldstate.payload.PlayerItem
import dev.mascwa.worldstate.payload.QuoteItem
import dev.mascwa.worldstate.payload.ReviewItem
import dev.mascwa.worldstate.payload.ReviewSource
import dev.mascwa.worldstate.payload.Stories
import dev.mascwa.worldstate.payload.StoryItem
import dev.mascwa.worldstate.payload.StorySourceItem
import dev.mascwa.worldstate.payload.StorylineItem
import dev.mascwa.worldstate.payload.Ticker
import dev.mascwa.worldstate.payload.TickerItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive
import java.time.Duration
import java.time.Instant
import kotlin.math.pow

/**
 * The written stories as the app reads them (Phase 2, P2.5): `v1.stories.json` in full and `v1.ticker.json` as
 * light cards, both for the ticker's 72-hour window, and the manifest's pipeline summary for the console. The
 * window is counted from when a story was written (U-53, [listed]).
 *
 * Two files, not one per story as §12.5's API would serve them (DEV-03): a release would otherwise gain hundreds
 * of assets, all uploaded every run. The ticker is what the phone refreshes; the full stories are read when one
 * is opened. Headlines, links and the engine's own text only (F-02).
 */
object StoryPayload {

    private fun weight(config: EffectiveConfig, table: String, key: String): Double? =
        (config.at("ticker", table) as? JsonObject)?.get(key)?.jsonPrimitive?.double

    /** §3.4's server-side base score: M × (1 + ρ) × (1 + 0.2 × att), with attention 0 until Phase 8. */
    fun baseScore(config: EffectiveConfig, role: PlotRole, magnitude: Magnitude): Double {
        val m = weight(config, "magnitude_weight", magnitude.name) ?: throw ConfigError("ticker.magnitude_weight.${magnitude.name} is missing")
        val rho = weight(config, "role_bonus", role.name) ?: 0.0
        return m * (1 + rho)
    }

    /** §3.4's recency: the base score halved every [halfLifeHours] of age. */
    fun score(base: Double, ageHours: Double, halfLifeHours: Double): Double = base * 0.5.pow(ageHours / halfLifeHours)

    private fun window(config: EffectiveConfig) = config.double("ticker", "window_hours").toLong()

    /**
     * In a WHERE clause: the story [alias] names is in the reader's list. [listedArgs] gives what its marks are bound to.
     *
     * U-53 (DEV-58, the owner's deviation from TCK-09): a story stays for the ticker's window from when it was
     * written, not from its first report. Until 2026-12-29 the window was counted from the first report alone, so a
     * story written two days after its first report was listed for one day, and thirteen of the first 198 were
     * written too late to be listed at all. "Written" is the story's first writing, or a re-write from the reports
     * of the act ([StoryRewrite.REASON]): that is when the text that stands was written. A correction is neither.
     * The first report still counts, so no story leaves the list sooner than it did.
     */
    private fun listed(alias: String): String =
        "($alias.first_reported_at >= ? OR $alias.published_at >= ? OR EXISTS (" +
            "SELECT 1 FROM story_revision rv_ WHERE rv_.story_id = $alias.id AND rv_.reason = ? AND rv_.replaced_at >= ?))"

    private fun listedArgs(since: Instant): Array<Any?> = arrayOf(since, since, StoryRewrite.REASON, since)

    private fun array(text: String?): JsonArray = text?.let { runCatching { Json.parseToJsonElement(it) as? JsonArray }.getOrNull() } ?: JsonArray(emptyList())
    private fun obj(text: String?): JsonObject? = text?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
    private fun s(o: JsonObject?, k: String): String? = (o?.get(k) as? JsonPrimitive)?.takeIf { it.isString }?.content

    fun stories(store: Store, config: EffectiveConfig, now: Instant): Stories {
        val hours = window(config)
        val since = now.minus(Duration.ofHours(hours))
        val items = store.query(
            """
            SELECT s.id, s.cluster_id, s.headline, s.deck, s.summary, s.cover_line, s.broadcast_script, s.crawl, s.world_line, s.key_figures,
                   s.quote, s.primary_role, s.secondary_role, s.primary_system, s.secondary_systems, s.magnitude, s.breadth,
                   s.depth, s.durability, s.velocity, s.places, s.sectors, s.sensitive_flags, s.unconfirmed,
                   s.limited_source_text, s.first_reported_at, s.updated_at, s.base_score, s.follows_from_id, s.model, s.prompt,
                   l.id AS line_id, l.title AS line_title, l.definition AS line_definition
            FROM story s LEFT JOIN storyline l ON l.id = s.storyline_id
            WHERE ${StoryFold.standing("s")} AND ${listed("s")}
            ORDER BY s.first_reported_at DESC, s.id
            """,
            *listedArgs(since),
        ) { r ->
            val role = PlotRole.valueOf(r.getString("primary_role"))
            val system = WorldSystem.valueOf(r.getString("primary_system"))
            val velocity = Velocity.valueOf(r.getString("velocity"))
            val quote = obj(r.getString("quote"))
            StoryItem(
                id = r.getString("id"), clusterId = r.getString("cluster_id"), headline = r.getString("headline"), deck = r.getString("deck"), summary = r.getString("summary"),
                coverLine = r.getString("cover_line"), broadcastScript = r.getString("broadcast_script"), crawl = r.getString("crawl"),
                worldLine = r.getString("world_line"),
                keyFigures = array(r.getString("key_figures")).mapNotNull { f ->
                    val fo = f as? JsonObject
                    val figure = s(fo, "figure"); val label = s(fo, "label"); val by = s(fo, "attribution")
                    if (figure == null || label == null || by == null) null else KeyFigureItem(figure, label, by)
                },
                quote = quote?.let { q -> val t = s(q, "text"); val sp = s(q, "speaker"); if (t == null || sp == null) null else QuoteItem(t, sp, s(q, "outlet").orEmpty()) },
                role = role.name, roleLabel = role.label, secondaryRole = r.getString("secondary_role"),
                system = system.name, systemLabel = system.label,
                secondarySystems = array(r.getString("secondary_systems")).mapNotNull { (it as? JsonPrimitive)?.content },
                magnitude = r.getString("magnitude"), breadth = r.getInt("breadth"), depth = r.getInt("depth"), durability = r.getInt("durability"),
                velocity = velocity.name, velocityLabel = velocity.label,
                places = array(r.getString("places")).mapNotNull { p ->
                    val po = p as? JsonObject
                    s(po, "country")?.let { PlaceItem(it, s(po, "subdivision"), s(po, "city")) }
                },
                sectors = array(r.getString("sectors")).mapNotNull { (it as? JsonPrimitive)?.content },
                groups = emptyList(), players = emptyList(),
                sensitive = array(r.getString("sensitive_flags")).isNotEmpty(),
                unconfirmed = r.getInt("unconfirmed") == 1, limitedSourceText = r.getInt("limited_source_text") == 1,
                firstReportedAt = r.getString("first_reported_at"), updatedAt = r.getString("updated_at"),
                baseScore = r.getDouble("base_score").takeUnless { r.wasNull() } ?: baseScore(config, role, Magnitude.valueOf(r.getString("magnitude"))),
                storyline = r.getString("line_id")?.let { StorylineItem(it, r.getString("line_title"), r.getString("line_definition")) },
                followsFrom = r.getString("follows_from_id"),
                sources = emptyList(), model = r.getString("model"), prompt = r.getString("prompt"),
            )
        }.map { item ->
            item.copy(
                sources = store.query(
                    """
                    SELECT a.title, a.url, a.outlet_domain, a.tier, a.published_at, ss.is_independent, ${Translate.TRANSLATED_FROM}
                    FROM story_source ss JOIN source_article a ON a.id = ss.source_article_id
                    WHERE ss.story_id = ? ORDER BY ss.is_independent DESC, a.published_at, a.id
                    """,
                    item.id,
                ) { StorySourceItem(Translate.shown(it.getString(1), it.getString(7)), it.getString(2), it.getString(3), it.getString(4), it.getString(5), it.getInt(6) == 1) },
                players = store.query(
                    "SELECT p.name, p.kind, sp.role_in_story FROM story_player sp JOIN player p ON p.id = sp.player_id WHERE sp.story_id = ? ORDER BY p.name",
                    item.id,
                ) { PlayerItem(it.getString(1), it.getString(2), it.getString(3)) },
                groups = store.query(
                    "SELECT group_slug, effect_summary FROM story_group WHERE story_id = ? ORDER BY group_slug",
                    item.id,
                ) { GroupItem(it.getString(1), it.getString(2)) },
            )
        }
        return Stories(environment = config.environment, generatedAt = Utc.format(now), windowHours = hours,
            attribution = listOf(GDELT_ATTRIBUTION), stories = items)
    }

    /** The cards, highest score first (§3.4's recency × base score; the diversity pass is Phase 3's). */
    fun ticker(stories: Stories, config: EffectiveConfig, now: Instant): Ticker {
        val halfLife = config.double("ticker", "half_life_hours")
        val items = stories.stories.map { st ->
            TickerItem(
                id = st.id, clusterId = st.clusterId, headline = st.headline, deck = st.deck, crawl = st.crawl, role = st.role, roleLabel = st.roleLabel,
                system = st.system, systemLabel = st.systemLabel, magnitude = st.magnitude, velocityLabel = st.velocityLabel,
                sensitive = st.sensitive, unconfirmed = st.unconfirmed, firstReportedAt = st.firstReportedAt,
                baseScore = st.baseScore, storyline = st.storyline?.title, sources = st.sources.size,
            )
        }.sortedWith(
            compareByDescending<TickerItem> {
                score(it.baseScore, Duration.between(Instant.parse(it.firstReportedAt), now).toMinutes() / 60.0, halfLife)
            }.thenBy { it.id },
        )
        return Ticker(environment = stories.environment, generatedAt = stories.generatedAt, windowHours = stories.windowHours,
            halfLifeHours = halfLife, items = items)
    }

    /** The console's view of the pipeline: the gate's day, today's model requests, live stories and the review queue. */
    fun pipeline(store: Store, config: EffectiveConfig, now: Instant): PipelineSummary {
        val (verdicts, passed, inBand) = GateJob.passRate(store, config, now)
        val band = GateJob.band(config)
        val since = now.minus(Duration.ofHours(window(config)))
        val review = store.query(
            """
            SELECT t.kind, t.cluster_id, t.reason, t.created_at,
                   (SELECT a.title FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id
                    WHERE m.cluster_id = t.cluster_id ORDER BY m.joined_at, a.id LIMIT 1) AS headline,
                   (SELECT ${Translate.TRANSLATED_FROM} FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id
                    WHERE m.cluster_id = t.cluster_id ORDER BY m.joined_at, a.id LIMIT 1) AS translated_from
            FROM review_task t WHERE t.status = 'OPEN' ORDER BY t.created_at DESC, t.id DESC LIMIT ?
            """,
            REVIEW_SHOWN,
        ) {
            ReviewItem(
                it.getString("kind"), it.getString("cluster_id"),
                it.getString("headline")?.let { h -> Translate.shown(h, it.getString("translated_from")) } ?: "(no headline)",
                it.getString("reason"), it.getString("created_at"),
            )
        }
            .map { item ->
                // PIP-34: a held story is shown with its sources. Headlines and links only, as everything published is (F-02).
                val sources = store.query(
                    """
                    SELECT a.outlet_domain, a.tier, a.title, a.url, a.published_at, ${Translate.TRANSLATED_FROM}
                    FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id WHERE m.cluster_id = ?
                    ORDER BY CASE a.tier WHEN 'PRIMARY' THEN 0 WHEN 'TIER_1' THEN 1 WHEN 'TIER_2' THEN 2 ELSE 3 END, a.published_at, a.id LIMIT ?
                    """,
                    item.clusterId, REVIEW_SOURCES,
                ) { ReviewSource(it.getString(1), it.getString(2), Translate.shown(it.getString(3), it.getString(6)), it.getString(4), it.getString(5)) }
                item.copy(sources = sources, sourcesTotal = store.long("SELECT COUNT(*) FROM cluster_member WHERE cluster_id = ?", item.clusterId).toInt())
            }
        val days = GateJob.passDays(store, config, now)
        return PipelineSummary(
            gate = GateSummary(
                verdicts, passed, inBand, band?.let { listOf(it.start, it.endInclusive) } ?: emptyList(),
                days.map { GateDay(it.date, it.clusters, it.passed) }, GateJob.daysOutsideBand(days, band),
            ),
            models = ModelUseSummary(ModelClient.usedToday(store, now), ModelClient.ceiling(config)),
            storiesLive = store.long("SELECT COUNT(*) FROM story WHERE ${StoryFold.standing()} AND ${listed("story")}", *listedArgs(since)),
            reviewOpen = store.long("SELECT COUNT(*) FROM review_task WHERE status = 'OPEN'"),
            review = review,
        )
    }

    /** The open review tasks the manifest lists; the count covers the rest. */
    const val REVIEW_SHOWN = 20

    /** How many of a held cluster's reports the console lists (PIP-34). */
    const val REVIEW_SOURCES = 6

    const val GDELT_ATTRIBUTION = "Articles found through the GDELT Project (gdeltproject.org)."
}

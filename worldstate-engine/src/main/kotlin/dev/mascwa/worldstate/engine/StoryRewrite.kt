package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * §9.3 step 4 and PIP-07: "If the new article adds material facts, the story is re-written (§9.7) and any tag
 * change goes through a tag event." The engine attached clusters to stories (DEV-11) and never re-wrote one, so a
 * story written when a deal was "scheduled to sign" kept that headline after the signing was reported. The owner
 * chose the re-write (U-13).
 *
 * - **When.** A story is due when its text rests on no pass of a gate that requires the act (no `story_act` row:
 *   it was written under an earlier gate), and such a gate has since passed one of its clusters. "Something has to
 *   have happened" is that gate's rule (U-11), so its pass on a cluster of the story is the material fact.
 * - **From what.** The reports the story has not read: the articles that joined those clusters after the story was
 *   written, without those the gate has recorded as reports of a lead-up ([StoryJob.actOnly], DEV-20). They
 *   become the story's sources, its date and §9.4's count. What the story rested on before stops counting, because
 *   an outlet that reported only that something was coming does not corroborate that it happened.
 * - **How.** The writer and every check of a new story ([StoryJob]), saved over the same story: the same id,
 *   storyline and first publication, a new version. A single Tier 3 report re-writes nothing (§9.4 holds it).
 * - **Nothing is lost.** What is replaced is kept in `story_revision`, text and sources, and every tag the
 *   re-write changes writes a `tag_event` (DAT-05).
 * - **Once.** A re-written story rests on the act, as a story the gate's own pass produced does, and later
 *   reports attach to it as sources.
 * - **Bounded.** A re-write the checks refuse twice leaves the story as it was and is tried again at later
 *   runs, [MAX_TRIES] times, and once more whenever further reports have arrived.
 *
 * Not covered: reports of the act that join the story's own first cluster. That cluster is not read again once it
 * has a story, so no gate passes it for the act. And PIP-07's wider "material change", a later development of an
 * act already written up, needs a model's judgement at attach time (DEV-19).
 */
object StoryRewrite {

    const val REASON = "Re-written from the reports of the act (§9.3 step 4, PIP-07)."

    /**
     * How often a refused re-write is tried before it waits for further reports. After that it is tried once more
     * each time the reports of the act have doubled since its last refusal, as the gate reads a rejected cluster
     * again when it has doubled (DEV-17). One more report is not a reason: a story that gains an article a run
     * would be asked about at every run.
     */
    const val MAX_TRIES = 3

    /** `pipeline.rewrites_per_run`: at most this many a run, before the story job takes up waiting clusters. */
    const val PER_RUN = 2

    /** How many of the act's reports a tag event names as its evidence. */
    private const val EVIDENCE = 20

    /** The prompts of the gates that require the act: a pass of theirs says that something has happened. */
    fun actPrompts(): List<String> = GateDefinition.entries.filter { it.marksNotYet }.map { GateJob.prompt(it).name }

    /** A story due for a re-write, with its clusters that a gate requiring the act has passed. */
    class Due(val storyId: String, val clusters: List<String>)

    /** One report of the act. [at] is when it was published, or fetched when it carries no date. */
    class Report(val member: StoryJob.Member, val at: String)

    /**
     * The stories to re-write, in the order they take their turn: one never tried before one that was, then the
     * one whose last try is longest ago, and among equals the one with the newest report. A story the checks keep
     * refusing, or one no model answers for, therefore cannot keep the others out. Empty wherever the deployed
     * gate does not require the act: under those definitions a lead-up is a story in its own right.
     */
    fun due(store: Store, config: EffectiveConfig, now: Instant): List<Due> {
        if (!config.gateDefinition().marksNotYet) return emptyList()
        val prompts = actPrompts()
        val marks = prompts.joinToString(",") { "?" }
        val window = Utc.format(now.minus(Duration.ofHours(config.double("ticker", "window_hours").toLong())))
        val byStory = LinkedHashMap<String, MutableList<String>>()
        store.query(
            """
            SELECT c.story_id, c.id
            FROM event_cluster c JOIN story s ON s.id = c.story_id
            WHERE ${StoryFold.standing("s")} AND NOT EXISTS (SELECT 1 FROM story_act a WHERE a.story_id = s.id)
              AND (SELECT g.passed FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) = 1
              AND (SELECT g.prompt FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) IN ($marks)
            ORDER BY c.last_seen_at DESC, c.id
            """,
            *prompts.toTypedArray(),
        ) { it.getString(1) to it.getString(2) }.forEach { (story, cluster) -> byStory.getOrPut(story) { ArrayList() } += cluster }
        return byStory.map { (story, clusters) -> Due(story, clusters) }
            .mapNotNull { due ->
                val reports = reports(store, due.storyId, due.clusters)
                val newest = reports.maxOfOrNull { it.at } ?: return@mapNotNull null
                // A re-written story is dated from the first of these reports. Outside the ticker's window it
                // would be re-written out of sight, so it is left as it is.
                if (reports.minOf { it.at } < window) return@mapNotNull null
                val tried = store.query("SELECT tries, reports, at FROM story_try WHERE story_id = ?", due.storyId) {
                    Triple(it.getInt(1), it.getInt(2), it.getString(3))
                }.firstOrNull()
                if (tried != null && tried.first >= MAX_TRIES && reports.size < 2 * tried.second) return@mapNotNull null
                Turn(due, lastTry = tried?.third ?: "", newest = newest)
            }
            .sortedWith(compareBy<Turn> { it.lastTry }.thenByDescending { it.newest }.thenBy { it.due.storyId })
            .map { it.due }
    }

    /** A due story with what orders it: when it was last tried ("" for never) and its newest report. */
    private class Turn(val due: Due, val lastTry: String, val newest: String)

    /**
     * The reports of the act among [clusters]: what joined them after the story was written, without the articles
     * recorded as reports of a lead-up wherever the cluster is read for the act alone ([StoryJob.actOnly]), exactly
     * as a new story reads it. Only in a cluster whose every article is recorded do they stand, as they do for a
     * new story. A cluster whose other articles all joined before the story was written gives no report: its
     * recorded lead-ups are not "the reports of the act" for want of others (the review of DEV-20 found a merge
     * that made them so). Independence (§9.3 step 5) is counted among these reports alone, in the order they
     * joined, as [StoryJob.members] counts it after a "not yet": an outlet that had reported the lead-up is a source
     * again when it reports the act, and two of the story's clusters do not make one outlet two sources.
     */
    fun reports(store: Store, storyId: String, clusters: List<String>): List<Report> {
        val written = store.string("SELECT COALESCE(published_at, updated_at) FROM story WHERE id = ?", storyId) ?: return emptyList()
        class Row(
            val id: String, val tier: String, val opinion: Boolean, val rule: JoinRule, val domain: String, val wire: String?, val at: String,
            val joined: String, val wasIndependent: Boolean, val leadUp: Boolean,
        )
        val rows = clusters.flatMap { cluster ->
            val unread = store.query(
                """
                SELECT a.id, a.tier, a.is_opinion, m.rule, a.outlet_domain, a.wire_attribution, COALESCE(a.published_at, a.fetched_at),
                       m.joined_at, m.is_independent, CASE WHEN ${StoryJob.NOT_A_LEAD_UP} THEN 0 ELSE 1 END
                FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id
                WHERE m.cluster_id = ? AND m.joined_at > ?
                """,
                cluster, written,
            ) { r ->
                Row(r.getString(1), r.getString(2), r.getInt(3) == 1, JoinRule.valueOf(r.getString(4)), r.getString(5), r.getString(6),
                    r.getString(7), r.getString(8), r.getInt(9) == 1, r.getInt(10) == 1)
            }
            if (StoryJob.actOnly(store, cluster)) unread.filter { !it.leadUp } else unread
        }.distinctBy { it.id }.sortedWith(compareBy<Row>({ it.joined }, { !it.wasIndependent }, { it.at }, { it.id }))
        val held = ArrayList<Item>()
        return rows.map { r ->
            val item = Item(r.id, Utc.parse(r.at), r.domain, r.wire, null, null, emptySet())
            val independent = Clusterer.independent(item, r.rule, held)
            held += item
            Report(StoryJob.Member(r.id, r.tier, independent, r.opinion), r.at)
        }
    }

    /** The cluster with the most of the reports: its gate verdict names the kind the re-write is classed by. */
    fun mainCluster(store: Store, clusters: List<String>, reports: List<Report>): String {
        val ids = reports.map { it.member.articleId }.toSet()
        return clusters.maxByOrNull { cluster ->
            store.query("SELECT source_article_id FROM cluster_member WHERE cluster_id = ?", cluster) { it.getString(1) }.count { it in ids }
        } ?: clusters.first()
    }

    /**
     * Keeps a story as it stands in `story_revision` before something replaces a part of it, and returns its row as
     * kept (DAT-04: a change deletes nothing): every column of the story, its players and affected groups, and its
     * sources. A re-write keeps it so, and so does a correction on the owner's word ([StoryCorrection]).
     */
    internal fun keep(store: Store, storyId: String, now: Instant, reason: String): JsonObject {
        fun rows(table: String) = buildJsonArray {
            store.query("SELECT * FROM $table WHERE story_id = ? ORDER BY 1, 2", storyId) { r ->
                val meta = r.metaData
                buildJsonObject {
                    for (i in 1..meta.columnCount) {
                        if (meta.getColumnName(i) == "story_id") continue
                        when (val v = r.getObject(i)) {
                            null -> put(meta.getColumnName(i), JsonNull)
                            is Number -> put(meta.getColumnName(i), v)
                            else -> put(meta.getColumnName(i), v.toString())
                        }
                    }
                }
            }.forEach { add(it) }
        }
        val players = rows("story_player")
        val groups = rows("story_group")
        val (version, before) = store.query("SELECT * FROM story WHERE id = ?", storyId) { r ->
            val meta = r.metaData
            r.getInt("version") to buildJsonObject {
                for (i in 1..meta.columnCount) {
                    when (val v = r.getObject(i)) {
                        null -> put(meta.getColumnName(i), JsonNull)
                        is Number -> put(meta.getColumnName(i), v)
                        else -> put(meta.getColumnName(i), v.toString())
                    }
                }
                put("story_player", players)
                put("story_group", groups)
            }
        }.single()
        val sources = buildJsonArray {
            store.query("SELECT source_article_id, is_independent FROM story_source WHERE story_id = ? ORDER BY 1", storyId) {
                it.getString(1) to (it.getInt(2) == 1)
            }.forEach { (article, independent) -> add(buildJsonObject { put("article_id", article); put("is_independent", independent) }) }
        }
        store.execute(
            "INSERT INTO story_revision (story_id, version, replaced_at, reason, story, sources) VALUES (?, ?, ?, ?, ?, ?)",
            storyId, version, now, reason, before.toString(), sources.toString(),
        )
        return before
    }

    /**
     * Saves the re-write over the story: keeps what it replaces, writes a tag event for each tag that changed, and
     * records that the story now rests on the act. One transaction, so a failure leaves the story as it was.
     */
    fun apply(
        store: Store, config: EffectiveConfig, storyId: String, cluster: String, reports: List<Report>, d: StoryDraft,
        unconfirmed: Boolean, big: Boolean, limited: Boolean, model: String, now: Instant, promptName: String,
    ) {
        store.transaction {
            // What the re-write replaces is kept as it stood, with the side tables the re-write empties below.
            val before = keep(store, storyId, now, REASON)

            val p = StoryJob.published(d, big)
            // DAT-05: every tag change writes a tag event, with the reports of the act as its evidence.
            val evidence = JsonArray(reports.take(EVIDENCE).map { JsonPrimitive(it.member.articleId) }).toString()
            fun was(column: String) = (before[column] as? JsonPrimitive)?.takeIf { it.isString }?.content
            for ((field, becomes) in listOf(
                "primary_role" to p.role.name, "secondary_role" to p.secondaryRole?.name, "magnitude" to p.magnitude.name, "primary_system" to d.system.name,
            )) {
                val old = was(field)
                if (old == becomes) continue
                store.execute(
                    "INSERT INTO tag_event (story_id, field, old_value, new_value, reason, evidence, actor, created_at) VALUES (?, ?, ?, ?, ?, ?, 'ENGINE', ?)",
                    storyId, field, old, becomes ?: NONE, REASON, evidence, now,
                )
            }

            val first = reports.minOfOrNull { it.at } ?: Utc.format(now)
            store.execute(
                """
                UPDATE story SET headline = ?, deck = ?, summary = ?, cover_line = ?, broadcast_script = ?, crawl = ?, world_line = ?,
                       key_figures = ?, quote = ?, primary_role = ?, secondary_role = ?, follows_from_id = ?, primary_system = ?,
                       secondary_systems = ?, breadth = ?, depth = ?, durability = ?, magnitude = ?, velocity = ?, places = ?, sectors = ?,
                       sensitive_flags = ?, limited_source_text = ?, unconfirmed = ?, first_reported_at = ?, updated_at = ?,
                       version = version + 1, base_score = ?, model = ?, prompt = ?
                WHERE id = ?
                """,
                d.headline, d.deck, d.summary, d.coverLine, d.script, p.crawl, d.worldLine, d.keyFigures.toString(), d.quote?.toString(),
                p.role.name, p.secondaryRole?.name, d.followsFrom?.takeIf { it != storyId }, d.system.name,
                JsonArray(d.secondarySystems.map { JsonPrimitive(it.name) }).toString(), d.breadth, d.depth, d.durability,
                p.magnitude.name, d.velocity.name, d.places.toString(), JsonArray(d.sectors.map { JsonPrimitive(it) }).toString(),
                JsonArray(d.sensitiveFlags.map { JsonPrimitive(it) }).toString(), limited, unconfirmed, first, now,
                StoryPayload.baseScore(config, p.role, p.magnitude), model, promptName, storyId,
            )
            // The story's sources are the reports of the act from here on. The clusters stay attached.
            store.execute("DELETE FROM story_source WHERE story_id = ?", storyId)
            for (r in reports) {
                store.execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, ?)", storyId, r.member.articleId, r.member.independent)
            }
            store.execute("DELETE FROM story_player WHERE story_id = ?", storyId)
            for ((name, kind, roleIn) in d.players) {
                val pid = "pl-" + sha256("${kind.name}:${name.lowercase(Locale.ROOT)}").take(16)
                store.execute("INSERT OR IGNORE INTO player (id, name, kind) VALUES (?, ?, ?)", pid, name, kind.name)
                store.execute("INSERT OR IGNORE INTO story_player (story_id, player_id, role_in_story) VALUES (?, ?, ?)", storyId, pid, roleIn)
            }
            store.execute("DELETE FROM story_group WHERE story_id = ?", storyId)
            for ((slug, effect, index) in d.groups) {
                store.execute("INSERT OR IGNORE INTO story_group (story_id, group_slug, effect_summary, source_index) VALUES (?, ?, ?, ?)", storyId, slug, effect, index)
            }
            store.execute("INSERT INTO story_act (story_id, cluster_id, at) VALUES (?, ?, ?)", storyId, cluster, now)
            store.execute("DELETE FROM story_try WHERE story_id = ?", storyId)
        }
    }

    /** What a re-write that [strayed] is refused with; the names it lacks follow. */
    const val ANOTHER_EVENT = "The re-write is about another event than the story it would replace"

    /**
     * A re-write is of the same event, so it still names what the story it replaces was about. These are the named
     * words of that story's headline which the new headline and summary do not hold; none, and the re-write stands.
     *
     * Staging, 2026-12-18: one article on a Canada–Singapore partnership, headed "Canada's Mark Carney Secures
     * 'Christmas Miracle' Trade Deal", was joined to the story of the Canada–India trade deal. The gate passed it
     * as an act, the story came due, and the re-write, made as it should be from what had joined since, turned
     * "Canada and India complete trade negotiations, cut tariffs on most trade" into "Canada and Singapore sign
     * economic partnership", with that one article as its only source. A join made in error must not be able to
     * replace a story's event. Production's six re-writes up to that day each name every named word of the
     * headline they replaced.
     *
     * A headline that names nothing gives the check nothing to hold, and its re-write stands.
     */
    fun strayed(store: Store, storyId: String, d: StoryDraft, extractor: EntityExtractor): List<String> {
        val was = store.query("SELECT headline FROM story WHERE id = ?", storyId) { it.getString(1) }.firstOrNull() ?: return emptyList()
        return Voice.ungroundedEntities(was, listOf(d.headline, d.summary), extractor)
    }

    /**
     * A re-write that [strayed]: the story stays as it was. No further draft from the same reports mends a join
     * made in error, so its tries are used up at once, and it is tried again only when its reports have doubled.
     */
    fun strayedTry(store: Store, storyId: String, reports: Int, reason: String, now: Instant) {
        store.transaction {
            store.execute("DELETE FROM story_try WHERE story_id = ?", storyId)
            store.execute(
                "INSERT INTO story_try (story_id, tries, reports, at, reason) VALUES (?, ?, ?, ?, ?)",
                storyId, MAX_TRIES, reports, now, reason.take(1000),
            )
        }
    }

    /** A re-write the checks refused twice: the story stays as it was, and the try is counted. */
    fun refused(store: Store, storyId: String, reports: Int, reason: String, now: Instant) {
        store.transaction {
            val tries = store.long("SELECT tries FROM story_try WHERE story_id = ?", storyId)
            store.execute("DELETE FROM story_try WHERE story_id = ?", storyId)
            store.execute(
                "INSERT INTO story_try (story_id, tries, reports, at, reason) VALUES (?, ?, ?, ?, ?)",
                storyId, tries + 1, reports, now, reason.take(1000),
            )
        }
    }

    /**
     * A re-write no model answered. Nothing was wrong with a draft, so no try is counted; the time is kept, and
     * the story takes its turn again after the others ([due]).
     */
    fun unanswered(store: Store, storyId: String, reports: Int, reason: String, now: Instant) {
        store.execute(
            "INSERT INTO story_try (story_id, tries, reports, at, reason) VALUES (?, 0, ?, ?, ?) ON CONFLICT(story_id) DO UPDATE SET at = excluded.at",
            storyId, reports, now, reason.take(1000),
        )
    }

    /** `tag_event.new_value` is never null (the specification's table): a tag that a re-write removes reads this. */
    const val NONE = "NONE"
}

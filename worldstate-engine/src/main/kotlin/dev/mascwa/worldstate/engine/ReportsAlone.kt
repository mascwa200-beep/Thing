package dev.mascwa.worldstate.engine

import java.time.Instant

/**
 * A story's reports are each read by the gate by itself before the story is written (DEV-55).
 *
 * The gate reads a cluster's headlines together, and its pass says that the cluster reports an act that has
 * happened. It does not say that every report in the cluster does. On 2026-12-27 production held such a pass as a
 * single source ("Trump Executive Order Bans Money Transfers to Somalia"). A second outlet's report joined the
 * cluster ("Trump moves to ban ...", whose own text says the order would soon be signed), lifted the hold, and the
 * story said the order was signed. A report of the lead-up never corroborates the act (U-11); but until then only
 * a "not yet" given to a whole cluster, or the merge judge, recorded a report as one.
 *
 * So, where `pipeline.reports_read_alone` is on:
 * - for every cluster whose story could be written now ([StoryJob.waiting]), the gate job puts each report the
 *   story would be written from (the pages [Fetcher.choose] offers the writer) to the gate as a cluster of one,
 *   under the deployed gate's own prompt. The stories that were waiting when the run began are read first, before
 *   the clusters that are due; what the run itself passes is read after them, with what is left of [REQUESTS];
 * - a report the gate calls "not yet" is recorded as a report of the lead-up (`lead_up_report`, source `GATE`).
 *   The story is built without it, and it is no source in §9.4's count ([StoryJob.members]). Any other answer
 *   leaves the report as it was: a report that is no news by itself may still be a second source;
 * - a report is read once (`report_reading`, V19). The report a pass was given to by itself is not read again:
 *   the pass was that reading;
 * - the story job writes no story while one of those reports is unread, and it holds a cluster of which every
 *   report is a recorded lead-up once a reading by itself has said so since the pass ([noneReportsTheAct]).
 *
 * It needs a gate that marks "not yet" (U-11 and later). It costs one gate request for every ten reports read.
 */
object ReportsAlone {
    const val KEY = "reports_read_alone"

    /**
     * Requests a run may spend on reading reports by themselves, each of [GateJob.perRequest] reports: before the
     * clusters that are due and after them together.
     */
    const val REQUESTS = 3

    const val NONE = "Every report read by itself says the act is still to come (DEV-55): held until a report of the act joins."

    class Report(val articleId: String, val clusterId: String, val article: GateArticle)

    fun on(config: EffectiveConfig): Boolean = config.boolean("pipeline", KEY, default = false) && config.gateDefinition().marksNotYet

    /** The reports [cluster]'s story would be written from that the gate has not read by themselves. */
    fun unread(store: Store, config: EffectiveConfig, cluster: String): List<Report> {
        val act = StoryJob.actOnly(store, cluster)
        val chosen = Fetcher.choose(
            store, cluster, StoryJob.MAX_ARTICLES + Fetcher.SPARES, act, translations = StoryJob.readsLanguages(StoryJob.prompt(config)),
        )
        val alone = passedAlone(store, cluster)
        return chosen
            .filter { it.id != alone && store.long("SELECT COUNT(*) FROM report_reading WHERE source_article_id = ?", it.id) == 0L }
            .map { Report(it.id, cluster, GateArticle(it.outlet, it.tier, it.publishedAt, it.title)) }
    }

    /**
     * The report the gate's latest verdict on [cluster] passed by itself, where the cluster held that one report
     * when it was read. Null where the pass was given to several together, and where the latest verdict is no pass.
     */
    internal fun passedAlone(store: Store, cluster: String): String? {
        val at = store.query(
            "SELECT g.at, g.passed, g.members FROM gate_verdict g WHERE g.cluster_id = ? ORDER BY g.at DESC, g.id DESC LIMIT 1", cluster,
        ) { r -> r.getString(1).takeIf { r.getInt(2) == 1 && r.getInt(3) == 1 } }.firstOrNull() ?: return null
        return store.query("SELECT m.source_article_id FROM cluster_member m WHERE m.cluster_id = ? AND m.joined_at <= ?", cluster, at) { it.getString(1) }.singleOrNull()
    }

    /** The reports to read now, at most [limit]: those of every cluster whose story could be written in this run. */
    fun due(store: Store, config: EffectiveConfig, now: Instant, limit: Int): List<Report> =
        StoryJob.waiting(store, config, now).asSequence().flatMap { unread(store, config, it) }.take(limit).toList()

    /** Keeps what the gate said of [report] read by itself. A "not yet" records it as a report of the lead-up too. */
    fun record(store: Store, report: Report, verdict: GateVerdict, prompt: String, model: String, now: Instant) {
        store.execute(
            "INSERT OR REPLACE INTO report_reading (source_article_id, cluster_id, read_at, passed, not_yet, reason, prompt, model) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            report.articleId, report.clusterId, now, verdict.passed, verdict.notYet, verdict.reason, prompt, model,
        )
        if (verdict.notYet) {
            store.execute("INSERT OR IGNORE INTO lead_up_report (source_article_id, marked_at, source) VALUES (?, ?, 'GATE')", report.articleId, now)
        }
    }

    /**
     * Whether every report of [cluster] is recorded as a report of the lead-up and a reading by itself, made since
     * the gate's latest verdict on the cluster, is among those records: then the gate's newest word is that none
     * of them reports the act.
     *
     * Where the records are all older than that verdict, the verdict is the newest word: the gate called the
     * cluster "not yet" and then passed the same articles, and the whole cluster stands ([StoryJob.actOnly], DEV-20).
     */
    fun noneReportsTheAct(store: Store, cluster: String): Boolean {
        val (all, acts) = store.query(
            "SELECT COUNT(*), COALESCE(SUM(CASE WHEN ${StoryJob.NOT_A_LEAD_UP} THEN 1 ELSE 0 END), 0) FROM cluster_member m WHERE m.cluster_id = ?", cluster,
        ) { it.getInt(1) to it.getInt(2) }.single()
        if (all == 0 || acts > 0) return false
        return store.long(
            """
            SELECT COUNT(*) FROM report_reading r JOIN cluster_member m ON m.source_article_id = r.source_article_id
            WHERE m.cluster_id = ? AND r.not_yet = 1
              AND r.read_at >= (SELECT g.at FROM gate_verdict g WHERE g.cluster_id = ? ORDER BY g.at DESC, g.id DESC LIMIT 1)
            """,
            cluster, cluster,
        ) > 0
    }
}

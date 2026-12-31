package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

/**
 * The lead-up guard (DEV-20, migration V12) under attack: what the review of 17 Dec 2026 tried against it, through
 * chains of merges in both directions, a re-write, retention and the step's own records. One of these tests
 * failed then (a re-write resting on recorded lead-ups), and one pins a limit DEV-20 names.
 */
class LeadUpGuardTest : StoryFixtures() {

    /** A verdict of the deployed gate on the cluster as it stands. With [notYet], the mark and the gate's own record of the lead-up (GateJob.run's statement). */
    private fun Store.verdict(cluster: String, at: String, passed: Boolean, notYet: Boolean = false, record: Boolean = true) {
        val members = long("SELECT COUNT(*) FROM cluster_member WHERE cluster_id = ?", cluster)
        execute(
            "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                "VALUES (?, ?, ?, ?, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, '${GateJob.prompt(config).name}', 'm:free')",
            cluster, at, members, passed,
        )
        if (notYet) {
            execute("INSERT INTO gate_not_yet (verdict_id) VALUES (last_insert_rowid())")
            if (record) execute(
                "INSERT OR IGNORE INTO lead_up_report (source_article_id, marked_at, source) " +
                    "SELECT m.source_article_id, ?, 'GATE' FROM cluster_member m WHERE m.cluster_id = ?",
                at, cluster,
            )
        }
    }

    private fun Store.article(id: String, cluster: String, title: String, outlet: String, tier: String, published: String, joined: String, rule: String = "SIMILAR") {
        insertArticle(id, title, outlet, published)
        execute("UPDATE source_article SET tier = ? WHERE id = ?", tier, id)
        insertMember(cluster, id, rule, joined)
    }

    private fun merge(store: Store, a: String, b: String, minutesAgo: Long) =
        ClusterMerge.merge(store, a, b, 0.7, now.minus(Duration.ofMinutes(minutesAgo)), ClusterRules(), ClusterMerge.PROMPT.name, "m:free", "One event.")!!

    private val coming = "Estonia to vote on pay transparency law"
    private val done = "Estonia approves pay transparency law"

    // Rule 1 and 2 through a chain: two lead-up clusters, each "not yet", are merged and read "not yet" again; then
    // the act's own cluster is merged with them, as the survivor or as the absorbed one, and the gate passes.
    @Test
    fun throughAChainOfMergesTheLeadUpsReportsStayOutOfTheActsStory() {
        for (actFirst in listOf(false, true)) {
            modelCalls = 0
            migratedStore().use { store ->
                store.insertCluster("l1", ago(3000), ago(1500))
                for (i in 0..1) store.article("l1-a$i", "l1", coming, "lead$i.example", "TIER_2", ago(2990L - i), ago(2980), if (i == 0) "SEED" else "SIMILAR")
                store.insertCluster("l2", ago(2500), ago(1500))
                store.article("l2-a0", "l2", coming, "lead2.example", "TIER_1", ago(2490), ago(2480), "SEED")
                store.verdict("l1", ago(2400), passed = false, notYet = true)
                store.verdict("l2", ago(2300), passed = false, notYet = true)
                store.insertCluster("act", ago(if (actFirst) 3500 else 2000), ago(1400))
                store.article("act-a0", "act", done, "wire.example", "TIER_3", ago(1400), ago(1390), "SEED")
                assertEquals("l1", merge(store, "l1", "l2", 600).survivor)
                store.verdict("l1", ago(590), passed = false, notYet = true)
                val cluster = merge(store, "l1", "act", 120).survivor
                assertEquals(if (actFirst) "act" else "l1", cluster)
                store.verdict(cluster, ago(30), passed = true)
                // As the gate job leaves it on staging: each report read by itself as well (DEV-55).
                store.readAlone(cluster, ago(30))

                assertTrue(StoryJob.actOnly(store, cluster))
                assertEquals(listOf("act-a0"), StoryJob.members(store, cluster).map { it.articleId })
                val net = network(draft())
                val held = run(store, net)
                assertEquals("act first $actFirst: ${held.error}", listOf(1L, 0L, 0L), listOf(held.counts["corroboration_holds"], held.counts["written"], held.counts["requests"]))
                // A second small outlet reports the act: two Tier 3 sources publish it Unconfirmed, and a Tier 1
                // and two Tier 2 outlets that reported only the lead-up change nothing.
                store.article("act-a1", cluster, done, "other.example", "TIER_3", ago(20), ago(15))
                store.readAlone(cluster, ago(10))
                val written = run(store, net)
                assertEquals("act first $actFirst: ${written.error} ${written.counts}", 1L, written.counts["written"])
                assertEquals(listOf("act-a0" to 1, "act-a1" to 1), sources(store))
                assertEquals(listOf(ago(1400), "1"), store.query("SELECT first_reported_at, unconfirmed FROM story") { listOf(it.getString(1), it.getString(2)) }.single())
                assertEquals(listOf("act-a0", "act-a1"), store.query("SELECT article_id FROM source_fetch ORDER BY 1") { it.getString(1) })
            }
        }
    }

    // Step 1 and step 2 together, through a merge: a story of the first gate, a later lead-up cluster ("not yet")
    // merged with the act's cluster in either direction, passed and attached. The re-write rests on the act alone.
    @Test
    fun throughAMergeARewriteRestsOnTheActsReportsAlone() {
        for (actFirst in listOf(false, true)) {
            modelCalls = 0
            migratedStore().use { store ->
                val story = store.leadUpStory()
                store.insertCluster("more", ago(if (actFirst) 900 else 1300), ago(600))
                for (i in 0..1) store.article("more-a$i", "more", coming, "more$i.example", "TIER_2", ago(880L - i), ago(870), if (i == 0) "SEED" else "SIMILAR")
                store.verdict("more", ago(800), passed = false, notYet = true)
                store.insertCluster("act", ago(if (actFirst) 1300 else 900), ago(500))
                store.article("act-a0", "act", done, "wire.example", "TIER_3", ago(500), ago(490), "SEED")
                val cluster = merge(store, "more", "act", 120).survivor
                assertEquals(if (actFirst) "act" else "more", cluster)
                store.verdict(cluster, ago(30), passed = true)
                StoryAttach.attach(store, cluster, story, now)
                assertEquals(listOf("act-a0", "lead-a0", "lead-a1", "lead-a2"), sources(store).map { it.first })
                val net = network(draft())
                val first = run(store, net)
                assertEquals("act first $actFirst: ${first.error}", listOf(1L, null, 0L), listOf(first.counts["rewrites_due"], first.counts["rewritten"], first.counts["requests"]))
                assertEquals(leadHeadline, store.string("SELECT headline FROM story"))
                store.article("act-a1", cluster, done, "second.example", "TIER_3", ago(20), ago(15))
                val second = run(store, net)
                assertEquals("act first $actFirst: ${second.error} ${second.counts}", 1L, second.counts["rewritten"])
                assertEquals(listOf("act-a0" to 1, "act-a1" to 1), sources(store))
                assertEquals(listOf(ago(500), "1"), store.query("SELECT first_reported_at, unconfirmed FROM story") { listOf(it.getString(1), it.getString(2)) }.single())
                assertEquals(listOf("act-a0", "act-a1"), store.query("SELECT article_id FROM source_fetch ORDER BY 1") { it.getString(1) })
            }
        }
    }

    // A limit DEV-20 names. The gate passes the act's cluster (a Tier 1 and a Tier 2 outlet report the vote). Before
    // its story is written the cluster is merged with the lead-up's, and the gate, reading the merged cluster, says
    // "not yet". Every article is then recorded as a report of the lead-up, the two the gate had passed among them,
    // and a record is not taken back. When the act is reported again, the story rests on the new reports alone:
    // it is not lost, but it is Unconfirmed and dated from them. The one time per cluster did the same.
    @Test
    fun aNotYetOnAMergedClusterRecordsEvenTheReportsTheGateHadPassed() {
        migratedStore().use { store ->
            store.insertCluster("lead", ago(3000), ago(1500))
            for (i in 0..1) store.article("lead-a$i", "lead", coming, "lead$i.example", "TIER_2", ago(2990L - i), ago(2980), if (i == 0) "SEED" else "SIMILAR")
            store.verdict("lead", ago(2400), passed = false, notYet = true)
            store.insertCluster("act", ago(2000), ago(1400))
            store.article("act-a0", "act", done, "first.example", "TIER_1", ago(1400), ago(1390), "SEED")
            store.article("act-a1", "act", done, "second.example", "TIER_2", ago(1399), ago(1390))
            store.verdict("act", ago(1300), passed = true)
            val cluster = merge(store, "lead", "act", 600).survivor
            store.verdict(cluster, ago(590), passed = false, notYet = true)
            // Two small outlets report the vote later; the gate reads the cluster again and passes it.
            store.article("late-a0", cluster, done, "wire.example", "TIER_3", ago(100), ago(95))
            store.article("late-a1", cluster, done, "late1.example", "TIER_3", ago(99), ago(95))
            store.verdict(cluster, ago(30), passed = true)
            // As the gate job leaves it on staging: each report read by itself as well (DEV-55).
            store.readAlone(cluster, ago(30))
            val record = run(store, network(draft()))
            assertEquals(record.error, 1L, record.counts["written"])
            assertEquals(listOf("late-a0" to 1, "late-a1" to 1), sources(store))
            assertEquals(listOf(ago(100), "1"), store.query("SELECT first_reported_at, unconfirmed FROM story") { listOf(it.getString(1), it.getString(2)) }.single())
        }
    }

    // Rule 1 in the re-write, through a merge. A story of the first gate says a vote is coming. After it was written,
    // two more outlets report the same lead-up in a cluster of their own, which the gate calls "not yet" (recorded).
    // That cluster is merged into an older cluster of the event, whose one article joined before the story was
    // written, and the gate passes the merged cluster. For a new story the cluster is read for the act alone
    // (the older article). A re-write must not take the recorded lead-ups as "the reports of the act" instead.
    @Test
    fun aRewriteDoesNotRestOnRecordedLeadUpsWhenItsClusterHoldsOtherArticles() {
        migratedStore().use { store ->
            val story = store.leadUpStory()
            store.insertCluster("old", ago(2500), ago(2400))
            store.article("old-a0", "old", "Estonia's government sends pay transparency bill to parliament", "old.example", "TIER_2", ago(2500), ago(2400), "SEED")
            store.insertCluster("more", ago(1300), ago(1200))
            store.article("more-a0", "more", coming, "wire.example", "TIER_2", ago(1300), ago(1200), "SEED")
            store.article("more-a1", "more", coming, "more1.example", "TIER_2", ago(1299), ago(1200))
            store.verdict("more", ago(1000), passed = false, notYet = true)
            assertEquals("old", merge(store, "old", "more", 600).survivor)
            store.verdict("old", ago(30), passed = true)
            // As a new story's cluster it is read for the act alone: the recorded lead-ups are left out.
            assertTrue(StoryJob.actOnly(store, "old"))
            assertEquals(listOf("old-a0"), StoryJob.members(store, "old").map { it.articleId })
            StoryAttach.attach(store, "old", story, now)
            assertEquals("attached, only the unrecorded article became a source", listOf("lead-a0", "lead-a1", "lead-a2", "old-a0"), sources(store).map { it.first })
            val reports = StoryRewrite.reports(store, story, listOf("old")).map { it.member.articleId }
            val record = run(store, network(draft()))
            val got = "reports $reports; run ${record.counts}; sources now ${sources(store)}; story_act ${store.long("SELECT COUNT(*) FROM story_act")}; " +
                store.query("SELECT headline, first_reported_at, unconfirmed FROM story") { "headline '${it.getString(1)}', first reported ${it.getString(2)}, unconfirmed ${it.getInt(3)}" }.single() +
                "; recorded lead-ups: ${store.query("SELECT source_article_id FROM lead_up_report ORDER BY 1") { it.getString(1) }}"
            assertTrue(got, reports.none { it.startsWith("more-") } && record.counts["rewritten"] == null)
        }
    }

    // Retention deletes an old lead-up article of a cluster with no story. Its record goes with it (foreign keys are
    // on), nothing dangles, and the act's report still makes the story.
    @Test
    fun retentionTakesALeadUpsRecordWithItsArticle() {
        migratedStore().use { store ->
            val old = now.minus(Duration.ofDays(20)).toString()
            store.insertCluster("c", old, ago(60))
            for (i in 0..1) store.article("lead-a$i", "c", coming, "lead$i.example", "TIER_2", old, old, if (i == 0) "SEED" else "SIMILAR")
            store.verdict("c", now.minus(Duration.ofDays(19)).toString(), passed = false, notYet = true)
            store.article("act-a0", "c", done, "wire.example", "TIER_1", ago(60), ago(55))
            store.verdict("c", ago(30), passed = true)
            // As the gate job leaves it on staging: each report read by itself as well (DEV-55).
            store.readAlone("c", ago(30))
            assertEquals(2L, store.long("SELECT COUNT(*) FROM lead_up_report"))
            val cleaned = JobRunner(store, config, clock, null).run(RetentionCleanup.NAME, RetentionCleanup.TIMEOUT, RetentionCleanup())
            assertEquals(cleaned.error, JobStatus.OK, cleaned.status)
            assertEquals(listOf(0L, 1L), listOf(store.long("SELECT COUNT(*) FROM lead_up_report"), store.long("SELECT COUNT(*) FROM cluster_member")))
            assertEquals(0, store.query("PRAGMA foreign_key_check") { it.getString(1) }.size)
            val record = run(store, network(draft()))
            assertEquals(record.error, 1L, record.counts["written"])
            assertEquals(listOf("act-a0" to 1), sources(store))
        }
    }

    // Migration V12's backfill, on a state built at schema 11: it records what each "not yet" read, and leaves out
    // what a merge moved in after it, until the gate reads the merged cluster "not yet" again. Down and up again
    // gives the same records, and the live statement of the gate agrees with it.
    @Test
    fun theStepRecordsWhatEachNotYetReadAndNotWhatAMergeBroughtInAfterIt() {
        Store.inMemory().use { store ->
            Migrations.migrate(store, 11)
            fun one(id: String, cluster: String, joined: String) = store.article(id, cluster, coming, "$id.example", "TIER_2", joined, joined, "SEED")
            store.insertCluster("c", ago(3000), ago(900))
            one("c1", "c", ago(2990))
            store.verdict("c", ago(2000), passed = false, notYet = true, record = false)
            // d1 had joined its own cluster before that verdict, and a merge moved it in after it.
            store.insertCluster("d", ago(2900), ago(2800))
            one("d1", "d", ago(2890))
            assertEquals("c", merge(store, "c", "d", 1500).survivor)
            // The gate reads the merged cluster and says "not yet" again: now d1 was read.
            store.verdict("c", ago(1400), passed = false, notYet = true, record = false)
            // h1 is moved in after the second verdict, and c2 joins after it.
            store.insertCluster("h", ago(2850), ago(2800))
            one("h1", "h", ago(2840))
            assertEquals("c", merge(store, "c", "h", 1000).survivor)
            one("c2", "c", ago(900))
            // e: a cluster whose only verdict was a plain rejection. Nothing of it is a lead-up.
            store.insertCluster("e", ago(2000), ago(1900))
            one("e1", "e", ago(1990))
            store.verdict("e", ago(1800), passed = false)

            fun records() = store.query("SELECT source_article_id, marked_at, source FROM lead_up_report ORDER BY 1") { Triple(it.getString(1), it.getString(2), it.getString(3)) }
            val expected = listOf(Triple("c1", ago(2000), "GATE"), Triple("d1", ago(1400), "GATE"))
            assertEquals(listOf("up 12 lead_up_report"), Migrations.migrate(store, 12))
            assertEquals(expected, records())
            assertEquals(listOf("c2", "h1"), StoryJob.members(store, "c").map { it.articleId }.sorted())
            Migrations.migrate(store, 10)
            Migrations.migrate(store)
            assertEquals(expected, records())
        }
    }
}

package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import kotlin.math.abs
import kotlin.math.sqrt

class ClusterTest {
    private val rules = ClusterRules()
    private val t0 = Instant.parse("2026-12-10T12:00:00Z")
    private val everything = Clusterer(rules) { true }

    /** A unit vector whose cosine with [base] is [c]. */
    private fun cos(c: Float): FloatArray = FloatArray(Embedder.DIMENSIONS).also { it[0] = c; it[1] = sqrt(1 - c * c) }
    private val base = cos(1f)

    private fun item(
        id: String, vector: FloatArray? = base, entities: Set<String> = setOf("nasa"), at: Instant = t0,
        domain: String = "$id.com", wire: String? = null, simhash: Long? = null,
    ) = Item(id, at, domain, wire, simhash, vector, entities)

    private fun held(item: Item, cluster: String = "c-${item.id}", firstSeen: Instant = item.at) =
        item.also { it.cluster = cluster; it.clusterFirstSeen = firstSeen }

    // §9.3 step 2: a near-identical text is the same story, whatever its vector says.
    @Test
    fun aCopyJoinsWhateverItsVectorSays() {
        val h = held(item("a", simhash = 0b1011L))
        val d = everything.decide(item("b", vector = cos(0f), entities = emptySet(), simhash = 0b0010L), listOf(h))
        assertEquals(JoinRule.COPY, d.rule)
        assertSame(h, d.clusterOf)
        assertSame(h, d.copyOf)
        val far = everything.decide(item("c", vector = cos(0f), entities = emptySet(), simhash = 0b0100L), listOf(h))
        assertEquals(JoinRule.SEED, far.rule)
    }

    // §9.3 step 3: 0.82 or more within 72 hours, and a shared named entity.
    @Test
    fun theSameEventNeedsTheThresholdAndASharedEntity() {
        val h = held(item("a"))
        val d = everything.decide(item("b", vector = cos(0.85f)), listOf(h))
        assertEquals(JoinRule.SIMILAR, d.rule)
        assertEquals(0.85f, d.similarity!!, 1e-4f)
        assertEquals(JoinRule.SEED, everything.decide(item("c", vector = cos(0.85f), entities = setOf("esa")), listOf(h)).rule)
        assertEquals(JoinRule.SEED, everything.decide(item("d", vector = cos(0.70f)), listOf(h)).rule)
    }

    // DEV-06: between 0.75 and 0.82, two shared distinctive entities stand in for the model.
    @Test
    fun theGrayBandNeedsTwoSharedEntities() {
        val h = held(item("a", entities = setOf("nasa", "artemis", "spacex")))
        assertEquals(JoinRule.GRAY_BAND, everything.decide(item("b", vector = cos(0.78f), entities = setOf("nasa", "artemis")), listOf(h)).rule)
        assertEquals(JoinRule.SEED, everything.decide(item("c", vector = cos(0.78f), entities = setOf("nasa")), listOf(h)).rule)
        assertEquals(JoinRule.SEED, everything.decide(item("d", vector = cos(0.74f), entities = setOf("nasa", "artemis")), listOf(h)).rule)
    }

    // §9.3: at 0.82 or more a shared name counts however common it is; in the gray band only distinctive
    // names count (DEV-06).
    @Test
    fun aCommonEntityCountsOnlyAboveTheGrayBand() {
        val h = held(item("a", entities = setOf("us", "trump", "nasa", "artemis")))
        val picky = Clusterer(rules) { it == "nasa" || it == "artemis" }
        assertEquals(JoinRule.SIMILAR, picky.decide(item("b", vector = cos(0.9f), entities = setOf("us")), listOf(h)).rule)
        assertEquals(JoinRule.SEED, picky.decide(item("c", vector = cos(0.78f), entities = setOf("us", "trump")), listOf(h)).rule)
        assertEquals(JoinRule.SEED, picky.decide(item("d", vector = cos(0.78f), entities = setOf("us", "nasa")), listOf(h)).rule)
        assertEquals(JoinRule.GRAY_BAND, picky.decide(item("e", vector = cos(0.78f), entities = setOf("nasa", "artemis")), listOf(h)).rule)
    }

    @Test
    fun theMostSimilarHeldArticleWins() {
        val near = held(item("a", vector = cos(0.84f)))
        val nearer = held(item("b", vector = cos(0.95f)))
        val d = everything.decide(item("c"), listOf(near, nearer))
        assertSame(nearer, d.clusterOf)
        assertEquals(0.95f, d.similarity!!, 1e-4f)
    }

    @Test
    fun articlesMoreThan72HoursApartAreNotTheSameEvent() {
        val h = held(item("a"))
        assertEquals(JoinRule.SIMILAR, everything.decide(item("b", at = t0.plus(Duration.ofHours(71))), listOf(h)).rule)
        assertEquals(JoinRule.SEED, everything.decide(item("c", at = t0.plus(Duration.ofHours(73))), listOf(h)).rule)
    }

    // PIP-07: a cluster takes articles only within seven days of its first one.
    @Test
    fun aClusterTakesArticlesOnlyWithinSevenDaysOfItsFirst() {
        val late = held(item("a", at = t0.plus(Duration.ofDays(6))), cluster = "old", firstSeen = t0)
        assertEquals(JoinRule.SIMILAR, everything.decide(item("b", at = t0.plus(Duration.ofDays(7))), listOf(late)).rule)
        assertEquals(JoinRule.SEED, everything.decide(item("c", at = t0.plus(Duration.ofDays(7)).plusSeconds(60)), listOf(late)).rule)
    }

    // §9.3 step 5: an outlet, a wire service and a copy each count once.
    @Test
    fun independenceCountsOutletsWiresAndCopiesOnce() {
        val members = listOf(item("a", domain = "bbc.co.uk"), item("b", domain = "example.com", wire = "AP"))
        assertTrue(Clusterer.independent(item("c", domain = "nytimes.com"), JoinRule.SIMILAR, members))
        assertFalse(Clusterer.independent(item("d", domain = "bbc.co.uk"), JoinRule.SIMILAR, members))
        assertFalse(Clusterer.independent(item("e", domain = "local.com", wire = "AP"), JoinRule.SIMILAR, members))
        assertFalse(Clusterer.independent(item("f", domain = "other.com"), JoinRule.COPY, members))
    }

    @Test
    fun distinctiveMeansFewOfTheWindowsTextsCarryIt() {
        val df = mapOf("us" to 40, "nasa" to 3, "artemis" to 10)
        val big = Clusterer.distinctiveIn(df, 1000)
        assertFalse(big("us"))
        assertTrue(big("nasa"))
        val small = Clusterer.distinctiveIn(df, 100)
        assertTrue(small("artemis"))
        assertFalse(small("us"))
        assertTrue(small("never-seen"))
    }

    // The job over a state file: decide each article once, oldest first, and bump a cluster's version
    // when it gains one.
    @Test
    fun theJobSeedsJoinsAndBumpsAVersionOnce() {
        val clock = MutableClock(t0)
        val config = ConfigLoader.load("staging")
        migratedStore().use { store ->
            article(store, clock, "https://nasa.gov/artemis", "NASA names the Artemis III crew", base, 0)
            article(store, clock, "https://bbc.co.uk/artemis", "Artemis III astronauts named by NASA", cos(0.9f), 1)
            article(store, clock, "https://reuters.com/btc", "Bitcoin passes 150,000 dollars", cos(0f), 2)
            clock.advance(Duration.ofHours(3))
            val runner = JobRunner(store, config, clock, null)
            val first = runner.run("cluster", Duration.ofMinutes(5), ClusterJob(vectors = true))
            assertEquals(JobStatus.OK, first.status)
            assertEquals(mapOf("seeded" to 2L, "similar" to 1L), first.counts)
            val rows = store.query(
                """
                SELECT a.canonical_url, m.rule, m.is_independent, m.similarity, c.version FROM cluster_member m
                JOIN source_article a ON a.id = m.source_article_id JOIN event_cluster c ON c.id = m.cluster_id
                ORDER BY a.canonical_url
                """,
            ) { listOf(it.getString(1), it.getString(2), it.getInt(3), it.doubleOrNull("similarity")?.let { s -> abs(s - 0.9) < 0.01 }, it.getInt(5)) }
            assertEquals(
                listOf(
                    listOf("https://bbc.co.uk/artemis", "SIMILAR", 1, true, 2),
                    listOf("https://nasa.gov/artemis", "SEED", 1, null, 2),
                    listOf("https://reuters.com/btc", "SEED", 1, null, 1),
                ),
                rows,
            )
            val again = runner.run("cluster", Duration.ofMinutes(5), ClusterJob(vectors = true))
            // A failed run also has no counts, so the status is what proves nothing was decided twice.
            assertEquals(JobStatus.OK, again.status)
            assertEquals(emptyMap<String, Long>(), again.counts)
            assertEquals(3L, store.long("SELECT SUM(version) FROM event_cluster"))
        }
    }

    // DEV-06 as calibrated: a wire story copied by many sites is one text, so its names stay distinctive
    // and a report of the same event in other words can still join in the gray band.
    @Test
    fun copiesCountOnceWhenJudgingHowCommonANameIs() {
        val clock = MutableClock(t0)
        val config = ConfigLoader.load("staging")
        migratedStore().use { store ->
            for (i in 0 until 12) article(store, clock, "https://site$i.example/apexx", "Apexx breach exposes Ryanair passengers", base, i.toLong())
            article(store, clock, "https://news.example/ryanair", "Ryanair confirms Apexx data breach", cos(0.78f), 12)
            clock.advance(Duration.ofHours(13))
            val record = JobRunner(store, config, clock, null).run("cluster", Duration.ofMinutes(5), ClusterJob(vectors = true))
            assertEquals(record.error, mapOf("copy" to 11L, "gray_band" to 1L, "seeded" to 1L), record.counts)
        }
    }

    // While the model is on the runner, an article without a vector waits; without the model it is
    // decided on copies alone.
    @Test
    fun anArticleWithoutAVectorWaitsOnlyWhileTheModelIsHere() {
        val clock = MutableClock(t0)
        val config = ConfigLoader.load("staging")
        migratedStore().use { store ->
            article(store, clock, "https://nasa.gov/artemis", "NASA names the Artemis III crew", null, 0)
            clock.advance(Duration.ofHours(1))
            val runner = JobRunner(store, config, clock, null)
            assertEquals(mapOf("waiting_for_vector" to 1L), runner.run("cluster", Duration.ofMinutes(5), ClusterJob(vectors = true)).counts)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM cluster_member"))
            assertEquals(mapOf("seeded" to 1L, "without_vectors" to 1L), runner.run("cluster", Duration.ofMinutes(5), ClusterJob(vectors = false)).counts)
        }
    }

    private fun article(store: Store, clock: MutableClock, url: String, title: String, vector: FloatArray?, hour: Long) {
        val config = ConfigLoader.load("staging")
        val writer = ArticleWriter(store, SourceRules.from(config), emptyList(), config::licenseFor, clock)
        assertEquals(ArticleWriter.Outcome.STORED,
            writer.write(Candidate(url, title, null, null, "en", "US", t0.plus(Duration.ofHours(hour)), null, "gdelt")))
        if (vector != null) store.execute("UPDATE source_article SET embedding = ? WHERE canonical_url = ?", Embedder.encode(vector), url)
    }
}

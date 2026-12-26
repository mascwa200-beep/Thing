package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.Base64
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
        // The BBC's two addresses are one outlet, whichever of them the cluster holds first.
        assertFalse(Clusterer.independent(item("g", domain = "bbc.com"), JoinRule.SIMILAR, members))
        assertFalse(Clusterer.independent(item("h", domain = "bbc.co.uk"), JoinRule.SIMILAR, listOf(item("i", domain = "bbc.com"))))
        assertTrue(Clusterer.independent(item("j", domain = "cbc.ca"), JoinRule.SIMILAR, listOf(item("i", domain = "bbc.com"))))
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

    // U-11 point 6, the split check. The owner found one event spread over several clusters: the shutdown bill in
    // four, the India–Canada deal in four, the holiday ceasefire in two. The fixture holds those clusters' real
    // headlines with their real vectors, and near-misses that share their words but are other events. The clusterer
    // alone splits each named event, which is the fault. With the merge and a judge that answers from the fixture's
    // own labels, each ends as exactly one cluster.
    //
    // What this shows: the search reaches every split the owner named, and the job joins exactly what its judge
    // calls one event, nothing more. What it cannot show: whether prompt.merge.v1 on a real model answers rightly.
    // That is the judge's golden set (GoldenMergeJob), which staging runs.
    @Test
    fun theEventsTheOwnerNamedEndAsOneClusterEach() {
        val fixture = Json.parseToJsonElement(javaClass.getResource("/worldstate/cluster-split-fixture.json")!!.readText()).jsonObject
        val articles = fixture["articles"]!!.jsonArray.map { it.jsonObject }
        fun text(a: kotlinx.serialization.json.JsonObject, key: String) = a[key]!!.jsonPrimitive.content
        val eventOf = articles.associate { text(it, "title") to text(it, "event") }
        // For each event, the clusters the owner named, as they stood on staging.
        val namedClusters = fixture["named"]!!.jsonObject.mapValues { (_, v) -> v.jsonArray.map { it.jsonPrimitive.content }.toSet() }
        val named = namedClusters.keys.toList()
        assertEquals(listOf(4, 4, 2), named.map { namedClusters.getValue(it).size })
        val wasIn = articles.associate { text(it, "id") to text(it, "was_cluster") }
        val config = ConfigLoader.load("staging")
        val rules = ClusterRules.from(config)
        val key = listOf("sk", "or", "v1", "76543210fedcba98".repeat(4)).joinToString("-")
        // A judge that answers each pair with what [same] makes of the events of the headlines it was shown.
        fun judge(same: (Set<String>) -> Boolean) = FakeTransport { call ->
            val user = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["messages"]!!.jsonArray[1]
                .jsonObject["content"]!!.jsonPrimitive.content
            val pairs = Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["PAIRS"]!!.jsonArray
            val answers = buildJsonArray {
                for (p in pairs) {
                    val titles = listOf("a", "b").flatMap { side -> p.jsonObject[side]!!.jsonObject["headlines"]!!.jsonArray.map { it.jsonObject["title"]!!.jsonPrimitive.content } }
                    add(buildJsonObject {
                        put("pair_id", p.jsonObject["pair_id"]!!.jsonPrimitive.content)
                        put("same_event", same(titles.map { eventOf.getValue(it) }.toSet()))
                        // The second prompt asks for the lead-up side as well; the first reads past it.
                        put("lead_up", null as String?)
                        put("reason", "One sentence.")
                    })
                }
            }
            json(200, buildJsonObject {
                put("choices", buildJsonArray {
                    add(buildJsonObject { put("message", buildJsonObject { put("content", buildJsonObject { put("pairs", answers) }.toString()) }) })
                })
            }.toString())
        }

        class Outcome(val clusters: Map<String, Int>, val mixed: List<Set<String>>, val waiting: Long, val merges: Long, val longest: Duration)

        /**
         * The fixture's articles in the order they were published, six hours of them at a time, as the hourly runs
         * met them: the cluster job, then the merge with [net] when [merging]. A cluster is only searched while it
         * is inside the 72-hour window, so the replay has to move through time as the runs did.
         */
        fun replay(merging: Boolean, net: Transport = NoNetwork, k: String? = null): Outcome = migratedStore().use { store ->
            val waiting = articles.sortedBy { text(it, "at") }.toMutableList()
            val clock = MutableClock(Instant.parse(text(waiting.first(), "at")))
            val runner = JobRunner(store, config, clock, null)
            val end = Instant.parse(text(waiting.last(), "at")).plus(Duration.ofHours(12))
            while (clock.instant.isBefore(end)) {
                clock.advance(Duration.ofHours(6))
                while (waiting.isNotEmpty() && !Instant.parse(text(waiting.first(), "at")).isAfter(clock.instant)) {
                    val a = waiting.removeAt(0)
                    store.insertArticle(text(a, "id"), text(a, "title"), text(a, "outlet"), text(a, "at"))
                    store.execute("UPDATE source_article SET embedding = ? WHERE id = ?", Base64.getDecoder().decode(text(a, "vector")), text(a, "id"))
                }
                assertEquals(JobStatus.OK, runner.run("cluster", Duration.ofMinutes(5), ClusterJob(vectors = true)).status)
                if (merging) repeat(3) { assertEquals(JobStatus.OK, runner.run(ClusterMergeJob.NAME, ClusterMergeJob.TIMEOUT, ClusterMergeJob(net, k, {})).status) }
            }
            val rows = store.query("SELECT m.cluster_id, a.title, a.id FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id") {
                Triple(it.getString(1), eventOf.getValue(it.getString(2)), wasIn.getValue(it.getString(3)))
            }
            assertEquals("every article is in a cluster", articles.size, rows.size)
            val held = rows.map { it.first to it.second }
            Outcome(
                // How many clusters now hold the articles of the clusters the owner named for this event.
                clusters = named.associateWith { event -> rows.filter { it.third in namedClusters.getValue(event) }.map { it.first }.toSet().size },
                mixed = held.groupBy({ it.first }, { it.second }).values.map { it.toSet() }.filter { it.size > 1 },
                waiting = store.long("SELECT COUNT(*) FROM cluster_pair WHERE state = 'PENDING'"),
                merges = store.long("SELECT COUNT(*) FROM cluster_merge"),
                longest = store.query("SELECT first_seen_at, last_seen_at FROM event_cluster") { Duration.between(Utc.parse(it.getString(1)), Utc.parse(it.getString(2))) }.max(),
            )
        }

        // The clusterer alone: nothing mixed, and every event the owner named in pieces, as the owner found it.
        val alone = replay(merging = false)
        assertEquals(emptyList<Set<String>>(), alone.mixed)
        for (event in named) assertTrue("$event is split by the clusterer alone: ${alone.clusters}", alone.clusters.getValue(event) > 1)

        // The merge with no model to ask: the pairs are found and wait, and nothing at all is joined.
        val unasked = replay(merging = true)
        assertEquals("nothing merges without an answer", 0L, unasked.merges)
        assertEquals(alone.clusters, unasked.clusters)
        assertTrue("the pairs wait to be asked", unasked.waiting > 0)

        // A judge that calls every pair different: asked, and still nothing is joined.
        val never = judge { false }
        val refused = replay(merging = true, net = never, k = key)
        assertTrue(never.calls.isNotEmpty())
        assertEquals(0L, refused.merges)
        assertEquals(alone.clusters, refused.clusters)

        // A judge that answers from the fixture's labels: one event when every headline shown is of one event.
        val truthful = judge { it.size == 1 }
        val whole = replay(merging = true, net = truthful, k = key)
        assertEquals("the job joined only what its judge called one event", emptyList<Set<String>>(), whole.mixed)
        assertEquals("the clusters the owner named are one cluster (alone ${alone.clusters})", named.associateWith { 1 }, whole.clusters)
        assertEquals("nothing is left to ask", 0L, whole.waiting)
        assertTrue("the judge was asked, and its yes merged clusters: ${whole.merges}", truthful.calls.isNotEmpty() && whole.merges > 0)
        assertTrue("no merged cluster outlives the attach window: ${whole.longest}", whole.longest <= rules.attach)
    }

    private fun article(store: Store, clock: MutableClock, url: String, title: String, vector: FloatArray?, hour: Long) {
        val config = ConfigLoader.load("staging")
        val writer = ArticleWriter(store, SourceRules.from(config), emptyList(), config::licenseFor, clock)
        assertEquals(ArticleWriter.Outcome.STORED,
            writer.write(Candidate(url, title, null, null, "en", "US", t0.plus(Duration.ofHours(hour)), null, "gdelt")))
        if (vector != null) store.execute("UPDATE source_article SET embedding = ? WHERE canonical_url = ?", Embedder.encode(vector), url)
    }
}

package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.ClusterArticle
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

// `v1.clusters.json`: what Phase 1's spot-check reads.
class ClusterPayloadTest {
    private val now = Instant.parse("2026-12-12T10:00:00Z")

    private fun article(title: String) = ClusterArticle(title, "https://x/$title", "x", null, "similar", null, true)

    @Test
    fun aClusterIsShownUnderTheHeadlineMostOfItsArticlesCarry() {
        migratedStore().use { store ->
            // The seed and the next article share a second, and the next one's address sorts first.
            store.insertArticle("a1", "Federal Reserve keeps rates on hold", "reuters.com", "2026-12-12T08:00:00Z")
            store.insertArticle("a2", "Fed holds interest rates steady", "apnews.com", "2026-12-12T08:00:00Z")
            store.insertArticle("a3", "FED holds  interest rates steady", "cnbc.com", "2026-12-12T08:10:00Z")
            store.insertCluster("k", "2026-12-12T08:00:00Z", "2026-12-12T08:10:00Z")
            store.insertMember("k", "a3", "COPY", "2026-12-12T09:00:00Z", independent = false, copyOf = "a2")
            store.insertMember("k", "a2", "SIMILAR", "2026-12-12T09:00:00Z", similarity = 0.86149)
            store.insertMember("k", "a1", "SEED", "2026-12-12T09:00:00Z")
            val cluster = ClusterPayload.build(store, "staging", now).clusters.single()
            assertEquals("Fed holds interest rates steady", cluster.headline)
            assertEquals(listOf("seed", "similar", "copy"), cluster.members.map { it.rule })
            assertEquals(listOf(null, 0.861, null), cluster.members.map { it.similarity })
            assertEquals(listOf(3, 2, 3), listOf(cluster.articles, cluster.independent, cluster.outlets))
            assertEquals("https://www.reuters.com/a1?ref=feed", cluster.members.first().url)
        }
    }

    @Test
    fun onATieTheHeadlineThatArrivedFirstWins() {
        assertEquals("Ceasefire agreed", ClusterPayload.headline(listOf(article("Ceasefire agreed"), article("Truce declared"))))
        assertEquals(
            "Truce declared",
            ClusterPayload.headline(listOf(article("Truce declared"), article("Ceasefire agreed"), article("Ceasefire agreed"), article("truce  declared"))),
        )
    }

    @Test
    fun aDayOfClustersIsListedTheLargestFirst() {
        migratedStore().use { store ->
            store.insertArticle("s", "Storm closes schools", "bbc.co.uk", "2026-12-12T07:00:00Z")
            store.insertArticle("p1", "Pay deal reached", "reuters.com", "2026-12-11T12:00:00Z")
            store.insertArticle("p2", "Pay deal reached", "apnews.com", "2026-12-12T06:00:00Z")
            // The window's edges: a day before `now` is in, a minute more is out.
            store.insertArticle("old", "Bridge reopens", "cnn.com", "2026-12-11T09:59:00Z")
            store.insertArticle("e", "Talks resume", "bbc.co.uk", "2026-12-11T10:00:00Z")
            store.insertCluster("storm", "2026-12-12T07:00:00Z", "2026-12-12T07:00:00Z")
            store.insertMember("storm", "s", "SEED", "2026-12-12T08:00:00Z")
            store.insertCluster("pay", "2026-12-11T12:00:00Z", "2026-12-12T06:00:00Z")
            store.insertMember("pay", "p1", "SEED", "2026-12-11T13:00:00Z")
            store.insertMember("pay", "p2", "COPY", "2026-12-12T07:00:00Z", independent = false, copyOf = "p1")
            store.insertCluster("bridge", "2026-12-11T09:59:00Z", "2026-12-11T09:59:00Z")
            store.insertMember("bridge", "old", "SEED", "2026-12-11T09:59:00Z")
            store.insertCluster("edge", "2026-12-11T10:00:00Z", "2026-12-11T10:00:00Z")
            store.insertMember("edge", "e", "SEED", "2026-12-11T10:00:00Z")
            // Its articles were cleaned away (a story kept the cluster): nothing to show.
            store.insertCluster("emptied", "2026-12-12T05:00:00Z", "2026-12-12T05:00:00Z", story = "s-1")
            val payload = ClusterPayload.build(store, "staging", now)
            assertEquals(listOf("pay", "storm", "edge"), payload.clusters.map { it.id })
            assertEquals(24L, payload.windowHours)
            assertEquals("2026-12-12T10:00:00Z", payload.generatedAt)
            assertEquals(listOf("Articles found through the GDELT Project (gdeltproject.org)."), payload.attribution)
        }
    }
}

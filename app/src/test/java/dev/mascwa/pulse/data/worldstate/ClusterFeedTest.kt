package dev.mascwa.pulse.data.worldstate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ClusterFeedTest {

    // The shape the engine writes (worldstate-engine Payloads.kt, `Clusters`), with made-up values.
    private val feed = """
        {
          "schema_version": 1, "environment": "staging", "generated_at": "2026-12-12T14:07:46Z", "window_hours": 24,
          "attribution": ["Articles found through the GDELT Project (gdeltproject.org)."],
          "clusters": [
            {"id": "k1", "headline": "Airline customers hit by data breach",
             "first_seen_at": "2026-12-12T08:47:00Z", "last_seen_at": "2026-12-12T11:51:00Z",
             "articles": 3, "independent": 2, "outlets": 3,
             "members": [
               {"title": "Airline customers hit by data breach", "url": "https://one.example/a", "outlet": "one.example",
                "published_at": "2026-12-12T08:47:00Z", "rule": "seed", "similarity": null, "independent": true},
               {"title": "Data breach hits airline customers", "url": "https://two.example/b", "outlet": "two.example",
                "published_at": null, "rule": "similar", "similarity": 0.861, "independent": true},
               {"title": "Airline customers hit by data breach", "url": "https://three.example/c", "outlet": "three.example",
                "published_at": "2026-12-12T11:51:00Z", "rule": "copy", "similarity": null, "independent": false}
             ]},
            {"id": "k2", "headline": "Bridge reopens", "first_seen_at": "2026-12-12T09:00:00Z", "last_seen_at": "2026-12-12T09:00:00Z",
             "articles": 1, "independent": 1, "outlets": 1,
             "members": [{"title": "Bridge reopens", "url": "https://four.example/d", "outlet": "four.example", "rule": "seed", "independent": true}]}
          ],
          "a_field_from_a_newer_engine": true
        }
    """.trimIndent()

    @Test
    fun theNewsTabReadsWhatTheEngineWrites() {
        val f = ClusterFeed.parse(feed)!!
        assertEquals(Instant.parse("2026-12-12T14:07:46Z"), f.generatedAt)
        assertEquals(24L, f.windowHours)
        assertEquals(listOf("Articles found through the GDELT Project (gdeltproject.org)."), f.attribution)
        val (breach, bridge) = f.clusters
        assertEquals("Airline customers hit by data breach", breach.headline)
        assertEquals(listOf(3, 2, 3), listOf(breach.articles, breach.independent, breach.outlets))
        assertEquals(Instant.parse("2026-12-12T08:47:00Z"), breach.firstSeenAt)
        assertEquals(listOf("seed", "similar", "copy"), breach.members.map { it.rule })
        assertEquals(listOf(true, true, false), breach.members.map { it.independent })
        assertNull(breach.members[1].publishedAt)
        assertTrue("three outlets: developing", breach.developing)
        assertFalse("one outlet so far", bridge.developing)
    }

    @Test
    fun whatCannotBeShownIsLeftOutRatherThanDrawnHalfEmpty() {
        // A headline must be text: a number is left out, not drawn as "404".
        val f = ClusterFeed.parse(
            """{"clusters": [
                 {"id": "no-headline", "members": []},
                 {"headline": "No id"},
                 {"id": "number", "headline": 404},
                 {"id": "k", "headline": "Kept", "members": [
                   {"title": "No link"},
                   {"title": "Not a web link", "url": "javascript:alert(1)"},
                   {"url": "https://x.example/no-title"},
                   {"title": "Shown", "url": "https://x.example/ok"}]}]}""",
        )!!
        val kept = f.clusters.single()
        assertEquals("Kept", kept.headline)
        assertEquals(listOf("Shown"), kept.members.map { it.title })
        // Counts the engine left out are worked out from what is there.
        assertEquals(listOf(1, 1, 0), listOf(kept.articles, kept.independent, kept.outlets))
    }

    // The News tab keys its list by cluster id; a repeated key in a lazy list throws.
    @Test
    fun aClusterOrArticleNamedTwiceIsShownOnce() {
        val f = ClusterFeed.parse(
            """{"clusters": [
                 {"id": "k", "headline": "First", "members": [
                   {"title": "a", "url": "https://x.example/1"}, {"title": "again", "url": "https://x.example/1"}]},
                 {"id": "k", "headline": "Second"}]}""",
        )!!
        assertEquals(listOf("First"), f.clusters.map { it.headline })
        assertEquals(listOf("a"), f.clusters.single().members.map { it.title })
    }

    @Test
    fun somethingThatIsNotAFeedIsNull() {
        assertNull(ClusterFeed.parse("<html>Not Found</html>"))
        assertNull(ClusterFeed.parse("[]"))
        assertEquals(emptyList<ClusterFeed.Cluster>(), ClusterFeed.parse("{}")!!.clusters)
    }
}

package dev.mascwa.pulse.data.worldstate

import dev.mascwa.pulse.core.network.HttpException
import dev.mascwa.pulse.data.worldstate.WorldStateRepository.Environment
import dev.mascwa.pulse.data.worldstate.WorldStateRepository.Load
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class WorldStateRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private val base = "https://github.com/mascwa200-beep/Thing/releases/download"

    private fun manifest(at: String, payloads: String = """["v1.flags.json", "v1.clusters.json"]""") =
        """{"environment": "x", "generated_at": "$at", "health": "OK", "payloads": $payloads}"""

    private fun clusters(at: String, headline: String = "Pay deal reached") =
        """{"generated_at": "$at", "clusters": [{"id": "c1", "headline": "$headline", "outlets": 2,
            "members": [{"title": "Pay deal reached", "url": "https://a.example/1", "outlet": "a.example"}]}]}"""

    /** What GitHub answers, by address. Anything not listed is a 404, as a release without that asset answers. */
    private val answers = mutableMapOf<String, () -> String>()
    private val asked = mutableListOf<Pair<String, Map<String, String>>>()

    private fun repository() = WorldStateRepository(
        { url, headers ->
            asked += url to headers
            (answers[url] ?: throw HttpException(404, "HTTP 404")).invoke()
        },
        tmp.root,
    )

    private fun serve(tag: String, payload: String, body: String) {
        answers["$base/$tag/$payload"] = { body }
    }

    private fun fail(tag: String, payload: String, e: Exception) {
        answers["$base/$tag/$payload"] = { throw e }
    }

    @Test
    fun aManifestIsReadFromTheEnvironmentsPublicReleaseWithoutACachedAnswer() = runBlocking {
        serve("world-state-staging", "v1.manifest.json", manifest("2026-12-12T14:05:09Z"))
        val load = repository().load(Environment.STAGING)
        assertEquals("OK", (load as Load.Live).manifest.health)
        assertEquals("$base/world-state-staging/v1.manifest.json" to mapOf("Cache-Control" to "no-cache"), asked.single())
        repository().load(Environment.PRODUCTION)
        assertEquals("$base/world-state/v1.manifest.json", asked.last().first)
    }

    // The engine deletes the old manifest before renaming the new one in, so a 404 is routine.
    @Test
    fun aMissedFetchShowsTheLastGoodCopyAndSaysWhy() = runBlocking {
        serve("world-state-staging", "v1.manifest.json", manifest("2026-12-12T14:05:09Z"))
        repository().load(Environment.STAGING)
        answers.clear()
        val load = repository().load(Environment.STAGING)
        load as Load.Cached
        assertEquals("OK", load.manifest.health)
        assertEquals("No manifest is published for STAGING right now.", load.why)
    }

    @Test
    fun somethingThatIsNotAManifestNeverReplacesTheLastGoodCopy() = runBlocking {
        serve("world-state-staging", "v1.manifest.json", manifest("2026-12-12T14:05:09Z"))
        repository().load(Environment.STAGING)
        serve("world-state-staging", "v1.manifest.json", "<html>rate limited</html>")
        val load = repository().load(Environment.STAGING)
        assertEquals("GitHub's answer was not a manifest.", (load as Load.Cached).why)
        fail("world-state-staging", "v1.manifest.json", IOException("timeout"))
        val again = repository().load(Environment.STAGING)
        assertEquals("OK", (again as Load.Cached).manifest.health)
        assertEquals("No answer from GitHub (timeout).", again.why)
    }

    @Test
    fun eachEnvironmentKeepsItsOwnCopy() = runBlocking {
        serve("world-state-staging", "v1.manifest.json", manifest("2026-12-12T14:05:09Z"))
        repository().load(Environment.STAGING)
        fail("world-state", "v1.manifest.json", HttpException(500, "HTTP 500"))
        assertEquals(Load.Failed("GitHub answered HTTP 500."), repository().load(Environment.PRODUCTION))
    }

    // Production starts with the hourly schedule; until it publishes, staging is the engine there is.
    @Test
    fun newsReadsStagingUntilProductionHasPublished() = runBlocking {
        serve("world-state-staging", "v1.manifest.json", manifest("2026-12-12T14:00:00Z"))
        serve("world-state-staging", "v1.clusters.json", clusters("2026-12-12T14:00:00Z", "From staging"))
        val staging = repository().news()
        assertEquals(Environment.STAGING, staging.environment)
        assertEquals("From staging", staging.clusters!!.clusters.single().headline)
        serve("world-state", "v1.manifest.json", manifest("2026-12-12T15:00:00Z"))
        serve("world-state", "v1.clusters.json", clusters("2026-12-12T15:00:00Z", "From production"))
        val production = repository().news()
        assertEquals(Environment.PRODUCTION, production.environment)
        assertEquals("From production", production.clusters!!.clusters.single().headline)
        assertNull(production.clustersNote)
    }

    @Test
    fun theClustersAreDownloadedAgainOnlyWhenARunHasPublishedNewOnes() = runBlocking {
        serve("world-state", "v1.manifest.json", manifest("2026-12-12T14:00:00Z"))
        serve("world-state", "v1.clusters.json", clusters("2026-12-12T14:00:00Z"))
        repository().news()
        assertTrue(asked.toString(), asked.any { it.first.endsWith("/world-state/v1.clusters.json") })
        asked.clear()
        // The same run's manifest: the saved clusters are current, and the large payload is not fetched.
        assertEquals("Pay deal reached", repository().news().clusters!!.clusters.single().headline)
        assertEquals(listOf("$base/world-state/v1.manifest.json"), asked.map { it.first })
        // A new run: fetched again.
        serve("world-state", "v1.manifest.json", manifest("2026-12-12T15:00:00Z"))
        serve("world-state", "v1.clusters.json", clusters("2026-12-12T15:00:00Z", "Strike called off"))
        assertEquals("Strike called off", repository().news().clusters!!.clusters.single().headline)
    }

    @Test
    fun clustersThatCannotBeFetchedShowTheLastCopyAndSayWhy() = runBlocking {
        serve("world-state", "v1.manifest.json", manifest("2026-12-12T14:00:00Z"))
        serve("world-state", "v1.clusters.json", clusters("2026-12-12T14:00:00Z"))
        repository().news()
        serve("world-state", "v1.manifest.json", manifest("2026-12-12T15:00:00Z"))
        answers.remove("$base/world-state/v1.clusters.json")
        val feed = repository().news()
        assertEquals("Pay deal reached", feed.clusters!!.clusters.single().headline)
        assertEquals("No cluster list is published for PRODUCTION right now.", feed.clustersNote)
    }

    @Test
    fun aRunThatPublishedNoClustersIsNotAskedForThem() = runBlocking {
        serve("world-state", "v1.manifest.json", manifest("2026-12-12T14:00:00Z", payloads = """["v1.flags.json"]"""))
        val feed = repository().news()
        assertNull(feed.clusters)
        assertEquals("This run published no clusters.", feed.clustersNote)
        assertTrue(asked.none { it.first.endsWith("v1.clusters.json") })
    }

    @Test
    fun withNeitherEnvironmentAnsweringNewsSaysWhy() = runBlocking {
        val feed = repository().news()
        assertEquals(Load.Failed("No manifest is published for STAGING right now."), feed.manifest)
        assertNull(feed.clusters)
    }

    private fun ticker(at: String) = """{"generated_at": "$at", "half_life_hours": 24, "items": [{"id": "st-1", "cluster_id": "c1", "headline": "Pay law passes", "base_score": 2.6, "first_reported_at": "$at"}]}"""
    private fun stories(at: String) = """{"generated_at": "$at", "stories": [{"id": "st-1", "headline": "Pay law passes", "summary": "s"}]}"""
    private val withStories = """["v1.flags.json", "v1.clusters.json", "v1.stories.json", "v1.ticker.json"]"""

    // The ticker comes with every refresh; the full stories only when one is opened, once per run.
    @Test
    fun theTickerComesWithTheFeedAndTheStoriesOnlyWhenAskedOncePerRun() = runBlocking {
        serve("world-state", "v1.manifest.json", manifest("2026-12-13T12:00:00Z", withStories))
        serve("world-state", "v1.clusters.json", clusters("2026-12-13T12:00:00Z"))
        serve("world-state", "v1.ticker.json", ticker("2026-12-13T12:00:00Z"))
        serve("world-state", "v1.stories.json", stories("2026-12-13T12:00:00Z"))
        val repo = repository()
        val feed = repo.news()
        assertEquals("st-1", feed.ticker!!.cards.single().id)
        assertTrue("stories are not read with the feed", asked.none { it.first.endsWith("v1.stories.json") })
        val (first, note) = repo.stories(feed)
        assertEquals("Pay law passes", first!!.byId("st-1")!!.headline)
        assertNull(note)
        repo.stories(feed)
        assertEquals("a second open reuses the saved copy", 1, asked.count { it.first.endsWith("v1.stories.json") })
    }

    @Test
    fun aRunThatWroteNoStoriesSaysSo() = runBlocking {
        serve("world-state", "v1.manifest.json", manifest("2026-12-13T12:00:00Z"))
        serve("world-state", "v1.clusters.json", clusters("2026-12-13T12:00:00Z"))
        val feed = repository().news()
        assertNull(feed.ticker)
        assertEquals("This run published no stories.", feed.tickerNote)
        assertTrue(asked.none { it.first.endsWith("v1.ticker.json") })
    }
}

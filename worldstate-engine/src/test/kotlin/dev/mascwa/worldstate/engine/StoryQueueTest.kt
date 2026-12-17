package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration

/**
 * How much of its queue the story job takes up in one run (U-14). The five a run are the clusters given to the
 * writer; a cluster that is attached, or held as a single source, uses none of them; and the job's own time
 * limit ends a run whatever is left.
 */
class StoryQueueTest : StoryFixtures() {

    private fun withoutAStory(store: Store) = store.query(
        "SELECT id FROM event_cluster WHERE story_id IS NULL AND id NOT IN (SELECT cluster_id FROM review_task WHERE status = 'OPEN') ORDER BY id",
    ) { it.getString(1) }

    // Seven passed clusters, each with sources enough to publish. Five are given to the writer and no sixth, and
    // nothing is asked about the other two: they are first in line at the next run.
    @Test
    fun theFiveARunAreTheClustersGivenToTheWriter() {
        migratedStore().use { store ->
            for (n in 1..7) store.passed("c$n", "TIER_1", "TIER_2")
            val net = network(draft())
            val first = run(store, net)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals("the first run: ${first.counts}", listOf(7L, 5L, 5L), listOf(first.counts["waiting"], first.counts["written"], first.counts["requests"]))
            assertEquals(5, asked(net))
            assertEquals(listOf("c6", "c7"), withoutAStory(store))
            val second = run(store, net)
            assertEquals("the second run: ${second.counts}", listOf(2L, 2L), listOf(second.counts["waiting"], second.counts["written"]))
            assertEquals(7L, store.long("SELECT COUNT(*) FROM story"))
        }
    }

    // Four clusters that are a single Tier 3 source each are first in line, and six behind them have sources
    // enough. The four are held (§9.4) and use none of the five: five of the six are still written in this run.
    // While five clusters of any outcome ended a run, this run wrote one story.
    @Test
    fun aClusterHeldAsASingleSourceUsesNoneOfTheFive() {
        migratedStore().use { store ->
            for (n in 1..4) store.passed("a$n", "TIER_3")
            for (n in 1..6) store.passed("b$n", "TIER_1", "TIER_2")
            val record = run(store, network(draft()))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals("counts ${record.counts}", listOf(10L, 4L, 5L), listOf(record.counts["waiting"], record.counts["corroboration_holds"], record.counts["written"]))
            assertEquals(listOf("b6"), withoutAStory(store))
            assertEquals(4L, store.long("SELECT COUNT(*) FROM review_task WHERE kind = 'CORROBORATION' AND status = 'OPEN'"))
        }
    }

    // The job has twelve minutes. Here every answer of the writer takes five: the third story is begun at ten
    // minutes and finished, and nothing is begun after twelve.
    @Test
    fun theTimeLimitEndsARunWhateverIsLeft() {
        migratedStore().use { store ->
            for (n in 1..5) store.passed("c$n", "TIER_1", "TIER_2")
            val net = FakeTransport { call ->
                when {
                    call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                    call.url == ModelClient.CHAT_URL -> { clock.instant = clock.instant.plus(Duration.ofMinutes(5)); completion(draft()) }
                    call.url.contains("wire.example") -> page(text)
                    else -> HttpAnswer(404)
                }
            }
            val record = run(store, net)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals("counts ${record.counts}", 3L, record.counts["written"])
            assertEquals(listOf("c4", "c5"), withoutAStory(store))
        }
    }
}

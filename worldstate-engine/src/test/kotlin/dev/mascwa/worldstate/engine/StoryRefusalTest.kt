package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a refused draft leaves behind (§14.13): the writer's one retry reads every fault, and the hold's reason
 * keeps every fault for whoever reads the queue. A refused word comes with its sentence and with what to write
 * instead, so one fault's text must not crowd the others out of the record.
 */
class StoryRefusalTest : StoryFixtures() {

    @Test
    fun aHoldNamesEveryFaultOfTheDraftAndTheRetryReadsThemAll() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val faulty = draft(crawl = longCrawl, headline = "Estonia will make large employers publish pay gaps under historic law")
            val net = network(faulty)
            val record = run(store, net)
            assertEquals("counts ${record.counts}", 1L, record.counts["held"])
            val reason = store.string("SELECT reason FROM review_task WHERE status = 'OPEN'")!!
            val faults = listOf(
                "crawl is 101 characters; the limit is 90. Cut it to 81 or fewer, counting its role label.",
                "headline uses \"historic\", which the house voice does not allow (§17.1, §17.3), in “Estonia will make large employers publish pay gaps under historic law” " +
                    "State the fact and leave the judgment out.",
                "headline uses \"will\", which the house voice does not allow (§17.1, §17.3), in “Estonia will make large employers publish pay gaps under historic law” " +
                    "Say in the same sentence who said it, or write what is scheduled or planned in the present tense with its date.",
            )
            assertTrue(reason, reason.startsWith("Refused twice: "))
            for (fault in faults) assertTrue("the reason lacks: $fault\nit is: $reason", fault in reason)
            // The retry was sent the same faults, each on its own line.
            val retry = net.calls.last { it.url == ModelClient.CHAT_URL }.body!!.toString(Charsets.UTF_8)
            for (fault in faults) assertTrue("the retry lacks: $fault", fault.replace("\"", "\\\"") in retry)
        }
    }
}

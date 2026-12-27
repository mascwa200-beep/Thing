package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pages a story is written from say different things (DEV-54). On 2026-12-27 production wrote a story from three
 * station sites of one radio network, the same 243 words three times, while another outlet's report went unread; of
 * its 183 stories with their pages on record, 21 had been written from two pages of the very same text.
 */
class StoryPagesTest : StoryFixtures() {

    /** Another outlet's own report of the same vote. */
    private val second = "Estonia's parliament passed a law on Thursday that makes large employers publish how much less they pay women than men. " +
        "The vote in Tallinn followed two years of argument between the governing coalition and business associations over who should bear the cost of the reporting. " +
        "Under the law a company with more than 250 employees has to send its figures to the labour inspectorate every year and post them where its staff can read them. " +
        "Trade unions had asked for the threshold to be set at 100 employees and said they would press the next government to lower it. " +
        "The president is expected to sign the law before the end of the month, a spokesperson said."

    /** A third outlet's, on what employers make of it. */
    private val third = "Business groups in Estonia warned on Friday that the new pay reporting rules would be costly for manufacturers and shipping firms in the first year. " +
        "The Chamber of Commerce and Industry put the price of new payroll software at several thousand euros for a mid-sized firm and asked the ministry for a grace period. " +
        "Several of the largest banks and telecom operators said they already publish such figures and expect little change to their own reports. " +
        "An economist at the University of Tartu said public figures tend to narrow the gap within a few years where they are enforced, and widen nothing. " +
        "The rules were approved by lawmakers a day earlier after a long debate."

    /** Each outlet's page by a part of its address; robots.txt is absent; the model answers with the fixture's draft. */
    private fun net(vararg pages: Pair<String, String>) = FakeTransport { call ->
        when {
            call.url.endsWith("/robots.txt") -> HttpAnswer(404)
            call.url == ModelClient.CHAT_URL -> completion(draft())
            else -> pages.firstOrNull { call.url.contains(it.first) }?.let { page(it.second) } ?: HttpAnswer(404)
        }
    }

    private fun read(net: FakeTransport) = net.calls.map { it.url }.filter { it != ModelClient.CHAT_URL && !it.endsWith("/robots.txt") }.map { it.substringAfter("https://www.").substringBefore("/") }

    @Test
    fun aPageThatCopiesOneAlreadyReadGivesItsPlaceToTheNext() {
        migratedStore().use { store ->
            // Five outlets, the newest first: outlet4 and outlet3 carry one text, as two sites of one agency's report do.
            store.passed("c", "TIER_2", "TIER_2", "TIER_2", "TIER_2", "TIER_2")
            val net = net("c-outlet4.example" to text, "c-outlet3.example" to text, "c-outlet2.example" to second, "c-outlet1.example" to third, "wire.example" to text)
            val record = run(store, net)
            assertEquals(JobStatus.OK, record.status)
            assertEquals("${record.counts}", listOf(1L, 1L), listOf("written", "copies_passed_over").map { record.counts[it] })
            // The copy was read and passed over, the next two outlets were read, and with three pages kept the fifth was not asked for.
            assertEquals(listOf("c-outlet4.example", "c-outlet3.example", "c-outlet2.example", "c-outlet1.example"), read(net))
            val asked = String(net.calls.single { it.url == ModelClient.CHAT_URL }.body!!)
            assertTrue(listOf("c-outlet4.example", "c-outlet2.example", "c-outlet1.example", "two years of argument", "grace period").all { it in asked })
            assertTrue("c-outlet3.example" !in asked && "wire.example" !in asked)
            // Only the pages kept are on record, so the pages the story was written from can be told later.
            assertEquals(listOf("c-a1", "c-a2", "c-a4"), store.query("SELECT article_id FROM source_fetch ORDER BY 1") { it.getString(1) })
            assertEquals(setOf("c-a1", "c-a2", "c-a4"), SpeakerScreenJob.writtenFrom(store, StoryJob.storyId("c")).keys)
            // The story's sources are its cluster's reports, as before: all five.
            assertEquals(5, sources(store).size)
        }
    }

    @Test
    fun whereEveryPageIsACopyTheWriterIsGivenTheOneText() {
        migratedStore().use { store ->
            store.passed("c", "TIER_2", "TIER_2", "TIER_2")
            val net = net("example" to text)
            val record = run(store, net)
            assertEquals("${record.counts}", listOf(1L, 2L), listOf("written", "copies_passed_over").map { record.counts[it] })
            assertEquals(3, read(net).size)
            assertEquals(1L, store.long("SELECT COUNT(*) FROM source_fetch"))
            assertEquals(3, sources(store).size)
        }
    }

    @Test
    fun aCopyIsTheSameTextOrOneAsNearAsAWireStoryOnTwoSites() {
        assertTrue(Fetcher.copies(text, text))
        // One agency's report on two sites: a word differs here and there in a long text.
        val long = listOf(text, second, third, text.replace("Estonia", "Latvia"), second.replace("Thursday", "Tuesday")).joinToString(" ")
        assertTrue(Fetcher.copies(long, long.replaceFirst("Tallinn", "the capital")))
        // Different outlets' own reports of one event are not copies of one another.
        assertEquals(listOf(false, false, false), listOf(text to second, text to third, second to third).map { Fetcher.copies(it.first, it.second) })
        assertTrue(!Fetcher.copies("", text) && !Fetcher.copies(text, ""))
    }

    // One article an outlet; within a tier the first address of every site before a second address of any; a higher tier first.
    @Test
    fun theFirstAddressOfEverySiteIsOfferedBeforeASecondOfAny() {
        migratedStore().use { store ->
            store.insertCluster("c", ago(300), ago(1))
            fun add(id: String, outlet: String, minutesAgo: Long, tier: String = "TIER_3") {
                store.insertArticle(id, "Life expectancy reaches a record", outlet, ago(minutesAgo))
                store.execute("UPDATE source_article SET tier = ? WHERE id = ?", tier, id)
                store.insertMember("c", id, "SIMILAR", ago(minutesAgo))
            }
            // Three stations of one network, newer than the one report of another outlet.
            add("s1", "kaaa.network.example", 10); add("s2", "kbbb.network.example", 20); add("s3", "kccc.network.example", 30); add("o1", "gazette.example", 40)
            assertEquals(listOf("s1", "o1", "s2", "s3"), Fetcher.choose(store, "c", 6).map { it.id })
            assertEquals(listOf("s1", "o1", "s2"), Fetcher.choose(store, "c", 3).map { it.id })
            // Two institutions under one site are not parted by a lesser outlet: the tier still comes first.
            add("p1", "bank.union.example", 50, "PRIMARY"); add("p2", "commission.union.example", 60, "PRIMARY"); add("t1", "agency.example", 5, "TIER_1")
            assertEquals(listOf("p1", "p2", "t1", "s1"), Fetcher.choose(store, "c", 4).map { it.id })
            // The BBC's two addresses are one outlet, as corroboration counts them: the newer of its two reports is the one offered.
            add("b1", "bbc.com", 7, "TIER_1"); add("b2", "bbc.co.uk", 6, "TIER_1")
            assertEquals(listOf("p1", "p2", "t1", "b2", "s1", "o1", "s2", "s3"), Fetcher.choose(store, "c", 20).map { it.id })
            // A report the clusterer counts as a copy of another waits behind the independent ones of its tier, however new it is.
            store.insertArticle("k1", "Life expectancy reaches a record", "herald.example", ago(2))
            store.execute("UPDATE source_article SET tier = 'TIER_3' WHERE id = 'k1'")
            store.insertMember("c", "k1", "COPY", ago(2), independent = false, copyOf = "s1")
            assertEquals(listOf("p1", "p2", "t1", "b2", "s1", "o1", "s2", "s3", "k1"), Fetcher.choose(store, "c", 20).map { it.id })
            assertEquals(listOf("s1", "o1", "k1"), Fetcher.chooseAmong(store, listOf("k1", "o1", "s1"), 3).map { it.id })
        }
        assertEquals(
            listOf("iheart.com", "bbc.co.uk", "abc.net.au", "example.com", "europa.eu", "butlereagle.com"),
            listOf("600kcol.iheart.com", "www.bbc.co.uk", "abc.net.au", "example.com", "ecb.europa.eu", "butlereagle.com").map { Fetcher.site(it) },
        )
    }
}

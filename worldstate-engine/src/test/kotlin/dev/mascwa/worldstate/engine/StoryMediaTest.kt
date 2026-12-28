package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §18.3 (ETH-09; A5 of the audit of Phases 0 to 2): "Stories whose central evidence is an image, audio or video of
 * uncertain origin are held unless a Tier 1 outlet or primary source has verified it."
 *
 * The fourth story prompt asks the writer whether the story rests on such evidence and, where a SOURCE says it was
 * verified, which SOURCE and in which words. Whether that is enough is the engine's to decide ([StoryJob.mediaOf]),
 * and the writer is never told how: a hold is not a fault it is asked to mend.
 */
class StoryMediaTest : StoryFixtures() {

    private val verifiedWords = "The agency verified the location of the video by matching buildings seen in it."

    /** The usual network, whose wire report also says the video was verified. */
    private fun networkWithAVerifiedVideo(vararg drafts: String) = FakeTransport { call ->
        when {
            call.url.endsWith("/robots.txt") -> HttpAnswer(404)
            call.url == ModelClient.CHAT_URL -> completion(drafts[(drafts.size - 1).coerceAtMost(modelCalls++)])
            call.url.contains("wire.example") -> page("$text $verifiedWords")
            else -> HttpAnswer(404)
        }
    }

    private fun openHolds(store: Store) = store.query("SELECT kind, reason FROM review_task WHERE status = 'OPEN' ORDER BY id") { it.getString(1) to it.getString(2) }

    private fun source(index: Int, outlet: String, tier: String, text: String) =
        StorySource(index, "a$index", outlet, tier, "2026-12-13T09:00:00Z", "A video shows the strike", text)

    private fun given(index: Int?, words: String?) = buildJsonObject {
        put("central", true)
        if (index == null) put("verified", JsonNull) else put("verified", buildJsonObject { put("source_index", index); put("words", words) })
    }

    // The rule itself. The SOURCE named has to be a Tier 1 outlet's or a primary source's own report, the words have
    // to stand in it, and they have to say that it was verified. Anything less is a hold.
    @Test
    fun onlyAStrongSourcesOwnWordsOfVerificationReleaseTheStory() {
        val sources = listOf(
            source(1, "wire.example", "TIER_1", "A video shows the strike. $verifiedWords It could not confirm when it was filmed."),
            source(2, "ministry.example", "PRIMARY", "The ministry confirmed the recording is authentic."),
            source(3, "blog.example", "TIER_3", "We verified the video ourselves. Reuters verified the video."),
            source(4, "daily.example", "TIER_2", "Analysts verified the video."),
        )
        fun hold(index: Int?, words: String?) = StoryJob.mediaOf(given(index, words), sources).hold
        assertNull(hold(1, verifiedWords))
        assertEquals("wire.example", StoryJob.mediaOf(given(1, verifiedWords), sources).verifiedBy)
        assertNull(hold(2, "The ministry confirmed the recording is authentic."))
        // Read as a quote is read: apart from case, quotation marks and spacing.
        assertNull(hold(1, "the agency  verified the location of the video"))
        for ((why, index, words) in listOf(
            Triple("no source is named", null, null),
            Triple("the source named is not one of SOURCES", 9, verifiedWords),
            Triple("a Tier 3 outlet's own word", 3, "We verified the video ourselves."),
            Triple("a Tier 3 outlet's word that a Tier 1 outlet verified it", 3, "Reuters verified the video."),
            Triple("a Tier 2 outlet", 4, "Analysts verified the video."),
            Triple("words that are not in the report", 1, "The agency authenticated the video."),
            Triple("words that verify nothing", 1, "A video shows the strike."),
            Triple("words that say it could not be confirmed", 1, "It could not confirm when it was filmed."),
            Triple("no words", 1, ""),
        )) assertTrue("$why: ${hold(index, words)}", hold(index, words)?.startsWith(StoryJob.MEDIA_UNVERIFIED) == true)
        assertEquals(null, StoryJob.mediaOf(given(null, null), sources).verifiedBy)
        // An answer with no object at all is no verification either.
        assertTrue(StoryJob.mediaOf(null, sources).hold != null)
        assertTrue(StoryJob.mediaOf(buildJsonObject { put("central", true); put("verified", "wire.example") }, sources).hold != null)
    }

    // What outlets write of footage they pass on unchecked. Each of these sentences holds a word of verification,
    // and none of them says that the footage was verified.
    @Test
    fun wordsThatSayItCouldNotBeVerifiedVerifyNothing() {
        for (words in listOf(
            "Reuters could not independently verify the footage.",
            "The video has not been verified.",
            "The authenticity of the recording couldn't be confirmed.",
            "The authenticity of the recording couldn’t be confirmed.",
            "The clip is yet to be authenticated.",
            "There is no way to confirm where the images were taken.",
            "The BBC was unable to verify the claims made in the video.",
            "Officials said the confirmed video was doctored.",
            "an unverified video",
            "The images cannot be confirmed as genuine.",
        )) {
            val hold = StoryJob.mediaOf(given(1, words), listOf(source(1, "wire.example", "TIER_1", words))).hold
            assertTrue("\"$words\" released the story", hold?.startsWith(StoryJob.MEDIA_UNVERIFIED) == true)
        }
        for (words in listOf(
            "Reuters verified the video's location from the buildings in it.",
            "The recording was authenticated by two forensic laboratories.",
            "BBC Verify has confirmed the footage was filmed in the city on Tuesday.",
            "The agency geolocated the images to the port.",
        )) assertNull(words, StoryJob.mediaOf(given(1, words), listOf(source(1, "wire.example", "TIER_1", words))).hold)
    }

    // The job. A story that rests on unverified media is held and not published, with one request: the hold is not
    // put to the writer as a fault. It is not asked about again until the cluster has grown.
    @Test
    fun aStoryThatRestsOnUnverifiedMediaIsHeldAndWrittenAgainWhenItsClusterGrows() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = networkWithAVerifiedVideo(draft(media = media(central = true)), draft(media = media(central = true, source = 1, words = verifiedWords)))
            val first = run(store, net)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
            assertEquals(1, openHolds(store).size)
            assertEquals("HOLD", openHolds(store).single().first)
            assertTrue(openHolds(store).single().second, openHolds(store).single().second.startsWith(StoryJob.MEDIA_UNVERIFIED))
            assertEquals("${first.counts}", listOf(1L, 0L, 1L), listOf(first.counts["media_holds"], first.counts["written"], first.counts["requests"]))
            assertEquals("the hold is not a fault of form, which the next runs would try again", 0L, store.long("SELECT COUNT(*) FROM review_form"))
            // Nothing has changed: nothing is asked.
            val second = run(store, net)
            assertEquals("${second.counts}", 1, asked(net))
            // A further report joins the cluster, and this time the writer names the wire's own words.
            store.insertArticle("c1-a9", "Estonia approves pay transparency law", "c1-outlet9.example", ago(20))
            store.insertMember("c1", "c1-a9", "SIMILAR", ago(20))
            store.readAlone("c1", ago(20))
            val third = run(store, net)
            assertEquals("${third.counts}", listOf(1L, 1L, null), listOf(third.counts["written"], third.counts["media_verified"], third.counts["media_holds"]))
            assertEquals(1L, store.long("SELECT COUNT(*) FROM story WHERE cluster_id = 'c1'"))
            assertEquals(emptyList<Pair<String, String>>(), openHolds(store))
        }
    }

    // A verification that is not enough holds the story as none does: here the writer names the second SOURCE, which
    // is a Tier 2 outlet's.
    @Test
    fun aVerificationByAWeakerSourceHoldsTheStory() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val r = run(store, networkWithAVerifiedVideo(draft(media = media(central = true, source = 2, words = "Estonia approves pay transparency law"))))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
            assertEquals("${r.counts}", 1L, r.counts["media_holds"])
            assertTrue(openHolds(store).single().second, openHolds(store).single().second.contains("TIER_2"))
        }
    }

    // What an earlier draft of the same request said, a later one cannot take back. The first draft says the story
    // rests on such media and has a fault of its own (a number that is not in SOURCES). The retry mends the fault
    // and says the story rests on no such media. The story is held all the same, and the fault named to the writer
    // says nothing of media.
    @Test
    fun whatTheFirstDraftSaidOfMediaTheRetryCannotTakeBack() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = network(draft(deck = badDeck, media = media(central = true)), draft(media = media(central = false)))
            val r = run(store, net)
            assertEquals(2, asked(net))
            assertEquals("${r.counts}", listOf(1L, 0L), listOf(r.counts["media_holds"], r.counts["written"]))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
            val named = store.query("SELECT note FROM model_call WHERE note IS NOT NULL ORDER BY id") { it.getString(1) }
            assertEquals(1, named.size)
            assertTrue(named.single(), named.single().contains("300") && !named.single().contains("media"))
            // The other way round is no way round either: the retry says it, and the story is held.
            store.passed("c2", "TIER_1", "TIER_2")
            modelCalls = 0
            val other = run(store, network(draft(deck = badDeck), draft(media = media(central = true))))
            assertEquals("${other.counts}", 1L, other.counts["media_holds"])
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
        }
    }

    // The answer itself is a field like any other: a draft without it is refused and asked for again, and a cluster
    // whose drafts never give it is held as a draft with any other fault is.
    @Test
    fun aDraftWithoutItsAnswerOnMediaIsRefused() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = network(draft(media = null))
            val r = run(store, net)
            assertEquals(2, asked(net))
            assertEquals("${r.counts}", listOf(1L, null, 0L), listOf(r.counts["held"], r.counts["media_holds"], r.counts["written"]))
            val reason = openHolds(store).single().second
            assertTrue(reason, reason.contains("media_evidence.central must be true or false.") && !reason.startsWith(StoryJob.MEDIA_UNVERIFIED))
        }
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            modelCalls = 0
            val net = network(draft(media = null), draft())
            run(store, net)
            assertEquals("asked again, and the second draft is published", listOf(2, 1), listOf(asked(net), store.long("SELECT COUNT(*) FROM story").toInt()))
        }
    }

    // Under an earlier story prompt nothing is asked, so nothing is read: a draft without the field passes, and one
    // that volunteers it is not held. Both profiles write with the fourth prompt, which asks: staging since 2026-12-24
    // and production since the owner's word of 2026-12-25 (U-32).
    @Test
    fun underAnEarlierStoryPromptNothingIsAskedAndNothingIsHeld() {
        val v3 = stagingWithTestModels(pipeline = mapOf("story_prompt" to JsonPrimitive("v3")))
        assertEquals("prompt.story.v3", StoryJob.prompt(v3).name)
        assertEquals(listOf(true, true), listOf("staging", "production").map { StoryJob.asksMedia(StoryJob.prompt(ConfigLoader.load(it))) })
        for (answer in listOf(draft(media = null), draft(media = media(central = true)))) {
            migratedStore().use { store ->
                store.passed("c1", "TIER_1", "TIER_2")
                modelCalls = 0
                val net = network(answer)
                val r = run(store, net, v3)
                assertEquals("${r.counts}", listOf(1L, null), listOf(r.counts["written"], r.counts["media_holds"]))
                assertEquals(1, asked(net))
                assertTrue("the third prompt does not ask", !String(net.calls.first { it.url == ModelClient.CHAT_URL }.body!!).contains("media_evidence"))
            }
        }
        // And the fourth does ask, which is what the default profile of these tests writes with, and so does the fifth.
        for (version in listOf("v4", "v5", "v6", "v7", "v8", "v9")) migratedStore().use { store ->
            val profile = writingWith(version)
            store.passed("c1", "TIER_1", "TIER_2")
            modelCalls = 0
            val net = network(draft())
            run(store, net, profile)
            assertEquals("prompt.story.$version", StoryJob.prompt(profile).name)
            assertTrue(String(net.calls.first { it.url == ModelClient.CHAT_URL }.body!!).contains("media_evidence"))
            assertEquals(listOf("prompt.story.$version"), store.query("SELECT prompt FROM model_call") { it.getString(1) })
        }
        // Staging writes with the tenth since 2026-12-27 (U-38), and production too since the owner's word that day (U-41): both ask.
        // Staging tries the eleventh since later that day (DEV-53); it is the tenth with one passage more, and asks too.
        assertEquals(listOf("prompt.story.v11", "prompt.story.v10"), listOf(config, ConfigLoader.load("production")).map { StoryJob.prompt(it).name })
        assertTrue(StoryJob.asksMedia(StoryJob.PROMPT_V11))
    }
}

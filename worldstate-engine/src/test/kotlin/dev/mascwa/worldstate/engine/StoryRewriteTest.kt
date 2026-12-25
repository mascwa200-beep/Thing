package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The re-write (§9.3 step 4, DEV-19) and the faults of form, under attack: what the review of 17 Dec 2026 tried
 * against the code as first pushed. Six of these tests failed then; DEV-20 says what each led to.
 */
class StoryRewriteTest : StoryFixtures() {

    private fun Store.storyWithAnActAttached(): String {
        val story = leadUpStory()
        passed("act", "TIER_1", "TIER_2")
        StoryAttach.attach(this, "act", story, now)
        return story
    }

    // A re-write is of the same event. Staging, 2026-12-18: one article on a Canada–Singapore partnership was joined to
    // the story of the Canada–India trade deal, the gate passed it as an act, and the re-write turned "Canada and India
    // complete trade negotiations" into "Canada and Singapore sign economic partnership". Here the story is about
    // Estonia and Latvia and the act's reports, and so the draft, are about Estonia alone.
    @Test
    fun aRewriteThatNoLongerNamesWhatTheStoryWasAboutIsRefused() {
        migratedStore().use { store ->
            val story = store.storyWithAnActAttached()
            store.execute("UPDATE story SET headline = 'Estonia and Latvia to vote on pay transparency laws on Thursday' WHERE id = ?", story)
            val before = whole(store)
            val net = network(draft())
            val record = run(store, net)
            assertEquals("counts ${record.counts}", listOf(null, 1L, 1L), listOf("rewritten", "rewrites_refused", "rewrites_strayed").map { record.counts[it] })
            // The story stands exactly as it was, but for the record of the try.
            assertEquals(before.filterNot { it.startsWith("story_try=") }, whole(store).filterNot { it.startsWith("story_try=") })
            val tried = store.query("SELECT tries, reason FROM story_try WHERE story_id = ?", story) { it.getInt(1) to it.getString(2) }.single()
            assertEquals(StoryRewrite.MAX_TRIES, tried.first)
            assertEquals("${StoryRewrite.ANOTHER_EVENT}: it does not name latvia.", tried.second)
            // No further draft from the same reports mends a join made in error: it is not asked about again.
            val asked = asked(net)
            assertEquals(null, run(store, net).counts["rewrites_refused"])
            assertEquals(asked, asked(net))
        }
        // The same draft re-writes a story it still names: the control.
        migratedStore().use { store ->
            store.storyWithAnActAttached()
            assertEquals(1L, run(store, network(draft())).counts["rewritten"])
        }
    }

    // U-30: the writer is given no translated report. So an act that only reports in another language tell of
    // re-writes nothing: the story stands, nothing is asked and no try is recorded. An opinion piece in English among
    // them is no report to read either. The re-write is made when a report of the act in English joins.
    @Test
    fun anActThatOnlyTranslatedReportsTellOfReWritesNothingUntilAnEnglishOneJoins() {
        migratedStore().use { store ->
            store.storyWithAnActAttached()
            store.execute(
                "INSERT INTO article_translation (source_article_id, language, original_title, english_names, model, prompt, translated_at) " +
                    "SELECT m.source_article_id, 'deu', 'Estland beschliesst Gesetz', '[]', 'm:free', 'prompt.translate.v1', ? FROM cluster_member m WHERE m.cluster_id = 'act'",
                ago(100),
            )
            val before = whole(store)
            val net = network(draft())
            val first = run(store, net)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals("${first.counts}", listOf(null, 1L), listOf(first.counts["rewritten"], first.counts["rewrites_await_english"]))
            assertEquals(0, asked(net))
            assertEquals(before, whole(store))

            store.insertArticle("act-op", "Why Estonia's pay law matters", "comment.example", ago(15))
            store.execute("UPDATE source_article SET tier = 'TIER_2', is_opinion = 1 WHERE id = 'act-op'")
            store.insertMember("act", "act-op", "SIMILAR", ago(15))
            val second = run(store, net)
            assertEquals("${second.counts}", listOf(null, 1L), listOf(second.counts["rewritten"], second.counts["rewrites_await_english"]))
            assertEquals(0, asked(net))

            store.insertArticle("act-en", "Estonia approves pay transparency law", "wire.example", ago(10))
            store.execute("UPDATE source_article SET tier = 'TIER_1' WHERE id = 'act-en'")
            store.insertMember("act", "act-en", "SIMILAR", ago(10))
            val third = run(store, net)
            assertEquals("${third.counts}", listOf(1L, null), listOf(third.counts["rewritten"], third.counts["rewrites_await_english"]))
        }
    }

    // Rule 5: a LIVE story is never left half-written. The last statement but one of the re-write is made to fail.
    @Test
    fun aRewriteThatFailsHalfWayLeavesTheStoryExactlyAsItWas() {
        migratedStore().use { store ->
            store.storyWithAnActAttached()
            store.execute("CREATE TRIGGER review_break BEFORE INSERT ON story_act BEGIN SELECT RAISE(ABORT, 'review: broken on purpose'); END")
            val before = whole(store)
            val net = network(draft())
            val record = run(store, net)
            assertEquals(JobStatus.FAILED, record.status)
            assertTrue(record.error, record.error!!.contains("broken on purpose"))
            assertEquals(before, whole(store))
            assertEquals("the writer was asked once, and the failed save cost nothing more", 1, asked(net))
        }
    }

    // DEV-19: "A draft refused twice for form alone is tried again." Here the first draft's only fault is of form and
    // the second answer is no draft at all. The hold should not carry the mark of a fault of form.
    @Test
    fun aHoldIsOfFormOnlyWhenTheDraftLastRefusedWasOfForm() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = network(draft(crawl = longCrawl), "I am sorry, I cannot produce that.")
            val first = run(store, net)
            assertEquals(1L, first.counts["held"])
            val reason = store.string("SELECT reason FROM review_task WHERE status = 'OPEN'")
            assertEquals("the hold's reason is '$reason', yet it is marked as a fault of form", 0L, store.long("SELECT COUNT(*) FROM review_form"))
        }
    }

    // DEV-19: "On the retry a faulty quote or cover line is dropped." Here the first answer is unreadable, so the
    // retry is the first draft read.
    @Test
    fun onTheRetryAFaultyQuoteIsDroppedAlsoWhenTheFirstAnswerWasUnreadable() {
        val long = buildJsonObject {
            put("text", "The law requires companies with more than 250 employees to publish the gap between what they pay men and women")
            put("speaker", "the text of the law"); put("outlet", "wire.example"); put("source_index", 1)
        }
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val record = run(store, network("I am sorry, I cannot produce that.", draft(quote = long)))
            assertEquals(
                "counts ${record.counts}; open hold: ${store.string("SELECT reason FROM review_task WHERE status = 'OPEN'")}",
                1L, record.counts["written"],
            )
        }
    }

    // "Nothing is lost. What is replaced is kept in story_revision, text and sources." The replaced version's players
    // and affected groups live in side tables, which the re-write empties.
    @Test
    fun whatARewriteReplacesIsKeptWithItsPlayersAndGroups() {
        migratedStore().use { store ->
            val story = store.storyWithAnActAttached()
            store.execute("UPDATE story_player SET role_in_story = 'OLD ROLE IN THE STORY' WHERE story_id = ?", story)
            store.execute("UPDATE story_group SET effect_summary = 'OLD EFFECT ON THE GROUP' WHERE story_id = ?", story)
            assertEquals(listOf(1L, 1L), listOf(store.long("SELECT COUNT(*) FROM story_player"), store.long("SELECT COUNT(*) FROM story_group")))
            assertEquals(1L, run(store, network(draft())).counts["rewritten"])
            val everywhere = whole(store).joinToString("\n")
            assertTrue(
                "after the re-write: story_player ${store.query("SELECT role_in_story FROM story_player") { it.getString(1) }}, story_group ${store.query("SELECT effect_summary FROM story_group") { it.getString(1) }}; " +
                    "the old role is kept somewhere: ${everywhere.contains("OLD ROLE IN THE STORY")}; the old effect: ${everywhere.contains("OLD EFFECT ON THE GROUP")}",
                everywhere.contains("OLD ROLE IN THE STORY") && everywhere.contains("OLD EFFECT ON THE GROUP"),
            )
        }
    }

    // Rule 6, and "the work waits for the next run": a re-write whose request no model answers (here a 400 for
    // this input alone) should not keep every new story from being written, run after run, uncounted.
    @Test
    fun aRewriteNoModelAnswersDoesNotStopNewStoriesRunAfterRun() {
        migratedStore().use { store ->
            val story = store.storyWithAnActAttached()
            store.execute("UPDATE source_article SET title = 'ZZZ vote reported' WHERE id LIKE 'act-a%'")
            store.passed("c9", "TIER_1", "TIER_2")
            val net = FakeTransport { call ->
                when {
                    call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                    call.url == ModelClient.CHAT_URL ->
                        if (String(call.body ?: ByteArray(0)).contains("ZZZ")) json(400, "{\"error\":{\"message\":\"This input cannot be processed.\"}}") else completion(draft())
                    call.url.contains("wire.example") -> page(text)
                    else -> HttpAnswer(404)
                }
            }
            val seen = (1..5).map { run(store, net).let { r -> "written=${r.counts["written"]} requests=${r.counts["requests"]} ${r.status}" } }
            val tries = store.query("SELECT tries FROM story_try WHERE story_id = ?", story) { it.getInt(1) }
            val due = StoryRewrite.due(store, config, now).size
            assertTrue(
                "five runs: $seen; tries counted for the re-write: $tries; still due: $due; stories written from c9: ${store.long("SELECT COUNT(*) FROM story WHERE cluster_id = 'c9'")}",
                store.long("SELECT COUNT(*) FROM story WHERE cluster_id = 'c9'") == 1L,
            )
        }
    }

    // §9.11's urgent path (PIP-38, EC-10; DEV-33): an urgent cluster is written before a re-write is tried. The model
    // answers once and then no more, so whichever is asked first is the one that gets done.
    @Test
    fun anUrgentClusterIsWrittenBeforeAReWriteIsTried() {
        migratedStore().use { store ->
            val story = store.storyWithAnActAttached()
            assertEquals(1, StoryRewrite.due(store, config, now).size)
            store.passed("c9", "TIER_1", "TIER_2")
            store.execute("UPDATE gate_verdict SET tectonic = 1 WHERE cluster_id = 'c9'")
            var answers = 0
            val net = FakeTransport { call ->
                when {
                    call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                    call.url == ModelClient.CHAT_URL -> if (answers++ == 0) completion(draft()) else json(503, "{\"error\":{\"message\":\"no instances\"}}")
                    call.url.contains("wire.example") -> page(text)
                    else -> HttpAnswer(404)
                }
            }
            val r = run(store, net)
            assertEquals("${r.counts}", 1L, store.long("SELECT COUNT(*) FROM story WHERE cluster_id = 'c9'"))
            assertEquals("the re-write was not reached", 0L, store.long("SELECT COUNT(*) FROM story_revision WHERE story_id = ?", story))
            assertEquals(1, StoryRewrite.due(store, config, now).size)
        }
    }

    // §18.3 (ETH-09): a re-write that rests on media of uncertain origin which no strong source verified replaces
    // nothing. The story stays as it was, and the try is counted as a refused one.
    @Test
    fun aReWriteThatRestsOnUnverifiedMediaReplacesNothing() {
        migratedStore().use { store ->
            val story = store.storyWithAnActAttached()
            val before = store.query("SELECT headline, summary FROM story WHERE id = ?", story) { it.getString(1) to it.getString(2) }
            val r = run(store, network(draft(media = media(central = true))))
            assertEquals("${r.counts}", listOf(1L, 1L, null), listOf(r.counts["rewrites_refused"], r.counts["media_holds"], r.counts["rewritten"]))
            assertEquals(before, store.query("SELECT headline, summary FROM story WHERE id = ?", story) { it.getString(1) to it.getString(2) })
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story_revision WHERE story_id = ?", story))
            assertEquals(listOf(1), store.query("SELECT tries FROM story_try WHERE story_id = ?", story) { it.getInt(1) })
        }
    }

    // And when no model answers the urgent cluster, the run's writing ends there, as it does for any cluster: the
    // re-write and the next cluster are not asked about, so the run sends what the urgent cluster alone would have.
    @Test
    fun anUrgentClusterNoModelAnswersEndsTheRunsWriting() {
        fun silent() = FakeTransport { call ->
            when {
                call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                call.url == ModelClient.CHAT_URL -> json(503, "{\"error\":{\"message\":\"no instances\"}}")
                call.url.contains("wire.example") -> page(text)
                else -> HttpAnswer(404)
            }
        }
        fun Store.urgentCluster(id: String) {
            passed(id, "TIER_1", "TIER_2")
            execute("UPDATE gate_verdict SET tectonic = 1 WHERE cluster_id = ?", id)
        }
        val alone = migratedStore().use { store ->
            store.urgentCluster("c9")
            silent().also { run(store, it) }.let(::asked)
        }
        assertTrue("the urgent cluster was asked about: $alone", alone > 0)
        migratedStore().use { store ->
            store.storyWithAnActAttached()
            store.urgentCluster("c9")
            store.passed("c8", "TIER_1", "TIER_2")
            val net = silent()
            val r = run(store, net)
            assertEquals("${r.counts}", alone, asked(net))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story WHERE cluster_id IN ('c8', 'c9')"))
        }
    }

    // Rule 6: nothing asks the model about the same item at every run without bound. A re-write the checks refuse
    // is tried three times "and once more whenever further reports have arrived": a story whose cluster gains one
    // report a run is then asked about at every run.
    @Test
    fun aRefusedRewriteOfAStoryThatKeepsGrowingIsNotAskedAtEveryRun() {
        migratedStore().use { store ->
            store.storyWithAnActAttached()
            val net = network(draft(deck = badDeck))
            val perRun = ArrayList<Int>()
            for (n in 1..10) {
                if (n > 1) {
                    store.insertArticle("act-more$n", "Estonia approves pay transparency law", "more$n.example", ago(10))
                    store.insertMember("act", "act-more$n", "SIMILAR", ago(10))
                }
                val before = asked(net)
                run(store, net)
                perRun += asked(net) - before
            }
            assertTrue("writer requests at each of ten runs: $perRun (${perRun.sum()} in all); tries ${store.string("SELECT tries FROM story_try")}", perRun.count { it > 0 } < 10)
        }
    }

    // A second refused re-write never pushes a story's own first try out: with two stories refused and still
    // growing, a third due story is still taken up.
    @Test
    fun twoRefusedRewritesThatKeepGrowingDoNotStarveAThird() {
        migratedStore().use { store ->
            val stories = listOf("l1", "l2", "l3").map { store.leadUpStory(it) }
            listOf("x1", "x2", "x3").forEachIndexed { i, act ->
                store.passed(act, "TIER_1", "TIER_2")
                StoryAttach.attach(store, act, stories[i], now)
            }
            // x3's reports are the oldest, and its writer would succeed: its pages are the only ones that give the text.
            store.execute("UPDATE source_article SET published_at = ? WHERE id LIKE 'x3-a%'", ago(400))
            store.execute("UPDATE source_article SET title = 'ZZZ vote reported' WHERE id LIKE 'x1-a%' OR id LIKE 'x2-a%'")
            val net = FakeTransport { call ->
                when {
                    call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                    // The first two stories' drafts fail a check of fact every time; the third's is sound.
                    call.url == ModelClient.CHAT_URL -> completion(if (String(call.body ?: ByteArray(0)).contains("ZZZ")) draft(deck = badDeck) else draft())
                    call.url.contains("wire.example") -> page(text)
                    else -> HttpAnswer(404)
                }
            }
            val seen = ArrayList<String>()
            var turn = 0
            for (n in 1..8) {
                if (n > 1) for (act in listOf("x1", "x2")) {
                    store.insertArticle("$act-more$n", "ZZZ vote reported", "$act-more$n.example", ago(10))
                    store.insertMember(act, "$act-more$n", "SIMILAR", ago(10))
                }
                val r = run(store, net)
                seen += "rewritten=${r.counts["rewritten"] ?: 0} refused=${r.counts["rewrites_refused"] ?: 0}"
                if (turn == 0 && store.long("SELECT COUNT(*) FROM story_act WHERE story_id = ?", stories[2]) == 1L) turn = n
            }
            // In the first run the two stories with the newer reports go first, and are refused. The third has its
            // turn at the second run, ahead of them: it does not wait until they have used up their three tries.
            assertEquals("eight runs: $seen", 2, turn)
        }
    }

    // A re-write no model answers takes its turn after the others: its time is kept though no try is counted, so
    // at the next run a story never tried goes first.
    @Test
    fun aRewriteNoModelAnswersTakesItsTurnAfterTheOthers() {
        migratedStore().use { store ->
            val stories = listOf("l1", "l2").map { store.leadUpStory(it) }
            listOf("x1", "x2").forEachIndexed { i, act ->
                store.passed(act, "TIER_1", "TIER_2")
                StoryAttach.attach(store, act, stories[i], now)
            }
            // x1's reports are the newer, so its story is first in line; and no model answers a request about it.
            store.execute("UPDATE source_article SET published_at = ? WHERE id LIKE 'x2-a%'", ago(400))
            store.execute("UPDATE source_article SET title = 'ZZZ vote reported' WHERE id LIKE 'x1-a%'")
            val net = FakeTransport { call ->
                when {
                    call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                    call.url == ModelClient.CHAT_URL ->
                        if (String(call.body ?: ByteArray(0)).contains("ZZZ")) json(400, "{\"error\":{\"message\":\"This input cannot be processed.\"}}") else completion(draft())
                    call.url.contains("wire.example") -> page(text)
                    else -> HttpAnswer(404)
                }
            }
            assertEquals(listOf(stories[0], stories[1]), StoryRewrite.due(store, config, now).map { it.storyId })
            val first = run(store, net)
            assertEquals("the first run: ${first.counts}", null, first.counts["rewritten"])
            assertEquals(listOf(0L), store.query("SELECT tries FROM story_try WHERE story_id = ?", stories[0]) { it.getLong(1) })
            assertEquals(listOf(stories[1], stories[0]), StoryRewrite.due(store, config, now).map { it.storyId })
            clock.instant = now.plus(java.time.Duration.ofMinutes(75))
            val second = run(store, net)
            assertEquals("the second run: ${second.counts}", 1L, second.counts["rewritten"])
            assertEquals(listOf(stories[1]), store.query("SELECT story_id FROM story_act") { it.getString(1) })
        }
    }

    // OpenRouter serves none of the configured models (each answers 404): nothing was wrong with a draft, so no
    // re-write loses a try and no cluster is held for it. The work waits for the next run.
    @Test
    fun whenNoConfiguredModelIsServedNoTryIsCountedAndNothingIsHeld() {
        migratedStore().use { store ->
            val story = store.storyWithAnActAttached()
            store.passed("c9", "TIER_1", "TIER_2")
            val net = FakeTransport { call ->
                when {
                    call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                    call.url == ModelClient.CHAT_URL -> json(404, "{\"error\":{\"message\":\"No endpoints found for this model.\"}}")
                    call.url.contains("wire.example") -> page(text)
                    else -> HttpAnswer(404)
                }
            }
            val record = run(store, net)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(
                "counts ${record.counts}; tries ${store.query("SELECT tries, reason FROM story_try") { it.getString(1) + " " + it.getString(2) }}; holds ${store.query("SELECT reason FROM review_task") { it.getString(1) }}",
                listOf(0L, 0L, 0L),
                listOf(store.long("SELECT COUNT(*) FROM story_try WHERE tries > 0"), store.long("SELECT COUNT(*) FROM review_task"), record.counts["held"] ?: 0L),
            )
            assertEquals(listOf(story), StoryRewrite.due(store, config, now).map { it.storyId })
        }
    }
}

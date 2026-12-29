package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class StoryPayloadTest {

    private val now = Instant.parse("2026-12-13T12:00:00Z")
    private val config = ConfigLoader.load("staging")

    private fun ago(hours: Long) = now.minus(Duration.ofHours(hours)).toString()

    // §3.4 and Chapter 21.1's expected value: WAVE, a day old, TURNING_POINT, no attention or relevance → 1.6.
    @Test
    fun theBaseScoreAndItsRecencyFollowChapterThree() {
        assertEquals(3.2, StoryPayload.baseScore(config, PlotRole.TURNING_POINT, Magnitude.WAVE), 1e-9)
        assertEquals(1.6, StoryPayload.score(3.2, 24.0, 24.0), 1e-9)
        assertEquals(1.1, StoryPayload.baseScore(config, PlotRole.WORLD_DETAIL, Magnitude.RIPPLE), 1e-9)
        assertEquals(6.0, StoryPayload.baseScore(config, PlotRole.INCITING_INCIDENT, Magnitude.TECTONIC), 1e-9)
    }

    private fun Store.story(id: String, firstHoursAgo: Long, role: String = "TURNING_POINT", magnitude: String = "WAVE", base: Double? = 3.2,
                            sensitive: String = "[]", storyline: String? = "sl-pay", writtenHoursAgo: Long? = null) {
        execute(
            """
            INSERT INTO story (id, cluster_id, storyline_id, status, headline, deck, summary, cover_line, broadcast_script, crawl, world_line,
                               key_figures, quote, primary_role, primary_system, secondary_systems, breadth, depth, durability, magnitude,
                               velocity, places, sectors, sensitive_flags, first_reported_at, updated_at, base_score, model, prompt)
            VALUES (?, ?, ?, 'LIVE', ?, 'Deck.', 'Summary.', NULL, 'Script.', 'POSSIBLE TURNING POINT: crawl', 'Too early to say.',
                    '[{"figure":"1,400","label":"companies","attribution":"ministry","source_index":1}]',
                    '{"text":"the rules add costs","speaker":"Employers groups","outlet":"wire.example","source_index":1}',
                    ?, 'LABOR_ECONOMY', '["RIGHTS_SOCIETY"]', 2, 1, 2, ?, 'MONTHS', '[{"country":"EE","subdivision":null,"city":null}]',
                    '["government-public-service"]', ?, ?, ?, ?, 'meta/muse-ember-1.1:free', 'prompt.story.v1')
            """,
            id, "c-$id", storyline, "Headline $id", role, magnitude, sensitive, ago(firstHoursAgo), ago(firstHoursAgo), base,
        )
        if (writtenHoursAgo != null) execute("UPDATE story SET published_at = ? WHERE id = ?", ago(writtenHoursAgo), id)
    }

    @Test
    fun theStoriesPayloadCarriesLabelsSourcesPlayersAndGroups() {
        migratedStore().use { store ->
            store.execute("INSERT INTO storyline (id, slug, title, definition, created_at) VALUES ('sl-pay', 'pay', 'Pay transparency laws', 'Laws on pay.', ?)", ago(5))
            store.story("st-1", firstHoursAgo = 2)
            store.story("st-old", firstHoursAgo = 80)
            store.insertArticle("copy", "Copy", "copy.example", ago(3))
            store.insertArticle("orig", "Original", "wire.example", ago(4))
            store.execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES ('st-1', 'copy', 0), ('st-1', 'orig', 1)")
            store.execute("INSERT INTO player (id, name, kind) VALUES ('pl-1', 'Labour ministry', 'AGENCY')")
            store.execute("INSERT INTO story_player (story_id, player_id, role_in_story) VALUES ('st-1', 'pl-1', 'counted the companies')")
            store.execute("INSERT INTO story_group (story_id, group_slug, effect_summary) VALUES ('st-1', 'workers-public-sector', 'Pay gaps become public.')")
            val payload = StoryPayload.stories(store, config, now)
            val s = payload.stories.single()
            assertEquals(listOf("st-1", "c-st-1"), listOf(s.id, s.clusterId))
            assertEquals(listOf("POSSIBLE TURNING POINT", "LABOR & ECONOMY", "arrives within months"), listOf(s.roleLabel, s.systemLabel, s.velocityLabel))
            assertEquals(listOf("Original", "Copy"), s.sources.map { it.title })
            assertEquals(listOf(true, false), s.sources.map { it.independent })
            assertEquals("Labour ministry", s.players.single().name)
            assertEquals("workers-public-sector", s.groups.single().group)
            assertEquals("1,400", s.keyFigures.single().figure)
            assertEquals("the rules add costs", s.quote!!.text)
            assertEquals("EE", s.places.single().country)
            assertEquals("Pay transparency laws", s.storyline!!.title)
            assertEquals(3.2, s.baseScore, 1e-9)
            assertEquals(false, s.sensitive)
            assertEquals(72L, payload.windowHours)
            assertEquals(Utc.format(now), payload.generatedAt)
        }
    }

    // U-53 (DEV-58), the owner's deviation from TCK-09. Until 2026-12-29 a story was listed for the window from its
    // first report: one written two days after it was listed for a day, and thirteen of the first 198 never were.
    @Test
    fun aStoryStaysInTheListForItsWindowFromWhenItWasWritten() {
        migratedStore().use { store ->
            fun revision(story: String, hoursAgo: Long, reason: String) = store.execute(
                "INSERT INTO story_revision (story_id, version, replaced_at, reason, story, sources) VALUES (?, 1, ?, ?, '{}', '[]')",
                story, ago(hoursAgo), reason,
            )
            // Written ten hours ago from reports four days old: listed. Written eighty hours ago: no longer.
            store.story("late", firstHoursAgo = 100, storyline = null, writtenHoursAgo = 10)
            store.story("gone", firstHoursAgo = 100, storyline = null, writtenHoursAgo = 80)
            // A first report inside the window lists a story, as it always did.
            store.story("fresh", firstHoursAgo = 2, storyline = null, writtenHoursAgo = 1)
            // Re-written five hours ago from the reports of the act: the text that stands was written then.
            store.story("rewritten", firstHoursAgo = 90, storyline = null, writtenHoursAgo = 200)
            revision("rewritten", 5, StoryRewrite.REASON)
            // A re-write that is itself older than the window lists nothing.
            store.story("rewritten-long-ago", firstHoursAgo = 90, storyline = null, writtenHoursAgo = 200)
            revision("rewritten-long-ago", 80, StoryRewrite.REASON)
            // A correction is no writing: it brings no story back.
            store.story("corrected", firstHoursAgo = 90, storyline = null, writtenHoursAgo = 85)
            revision("corrected", 2, "Corrected on the owner's word (pipeline.story_corrections): a note.")
            store.execute("UPDATE story SET status = 'CORRECTED' WHERE id = 'corrected'")
            // A story folded into another is listed nowhere, however lately it was written (U-23).
            store.story("folded", firstHoursAgo = 100, storyline = null, writtenHoursAgo = 3)
            store.execute(
                "INSERT INTO story_fold (folded_id, into_id, at, headlines, prompt, model, reason, moved) VALUES ('folded', 'late', ?, 0.9, 'prompt.attach.v1', 'm:free', 'r', '{}')",
                ago(2),
            )
            val payload = StoryPayload.stories(store, config, now)
            assertEquals(setOf("late", "fresh", "rewritten"), payload.stories.map { it.id }.toSet())
            assertEquals(72L, payload.windowHours)
            // The console counts what the list holds.
            assertEquals(3L, StoryPayload.pipeline(store, config, now).storiesLive)
            // The cards are ranked by the age of the first report, as before: what was written late stands low.
            assertEquals(listOf("fresh", "rewritten", "late"), StoryPayload.ticker(payload, config, now).items.map { it.id })
            // The window's edge: written seventy-two hours ago to the minute is still listed, a minute more is not.
            store.execute("UPDATE story SET published_at = ? WHERE id = 'late'", now.minus(Duration.ofHours(72)).toString())
            assertTrue("late" in StoryPayload.stories(store, config, now).stories.map { it.id })
            store.execute("UPDATE story SET published_at = ? WHERE id = 'late'", now.minus(Duration.ofHours(72)).minusSeconds(60).toString())
            assertEquals(setOf("fresh", "rewritten"), StoryPayload.stories(store, config, now).stories.map { it.id }.toSet())
        }
    }

    @Test
    fun theTickerPutsTheHighestScoreAtGenerationFirst() {
        migratedStore().use { store ->
            store.story("old-big", firstHoursAgo = 48, role = "INCITING_INCIDENT", magnitude = "TECTONIC", base = 6.0, storyline = null)
            store.story("new-small", firstHoursAgo = 1, role = "ESCALATION", magnitude = "WAVE", base = 2.6, storyline = null)
            store.story("sensitive", firstHoursAgo = 3, base = 3.2, sensitive = "[\"death_or_violence\"]", storyline = null)
            val ticker = StoryPayload.ticker(StoryPayload.stories(store, config, now), config, now)
            // 3.2 × 0.5^(3/24) = 2.93, 2.6 × 0.5^(1/24) = 2.53, 6.0 × 0.5^2 = 1.5.
            assertEquals(listOf("sensitive", "new-small", "old-big"), ticker.items.map { it.id })
            assertTrue(ticker.items.first().sensitive)
            assertEquals("c-sensitive", ticker.items.first().clusterId)
            assertEquals(24.0, ticker.halfLifeHours, 1e-9)
        }
    }

    @Test
    fun thePipelineSummaryIsTheConsolesView() {
        migratedStore().use { store ->
            for (i in 1..50) {
                store.insertCluster("g$i", ago(3), ago(2))
                store.execute(
                    "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                        "VALUES (?, ?, 1, ?, 'HIGH', 'r', 'TECH_AI', 0, 0, ?, 'm:free')",
                    // The pass rate counts the verdicts of the definition this environment runs.
                    "g$i", ago(1), i <= 5, GateJob.prompt(config).name,
                )
            }
            val call = "INSERT INTO model_call (at, job, prompt, model, outcome) VALUES (?, 'gate', 'prompt.gate.v1', 'm:free', 'ANSWERED')"
            repeat(3) { store.execute(call, ago(1)) }
            repeat(2) { store.execute(call, "2026-12-12T23:00:00Z") }
            store.insertArticle("seed", "Estonia passes pay law", "wire.example", ago(2))
            store.insertMember("g1", "seed", "SEED", ago(2))
            val task = "INSERT INTO review_task (kind, cluster_id, members, created_at, reason, status) VALUES (?, ?, 1, ?, ?, ?)"
            store.execute(task, "CORROBORATION", "g1", ago(1), "A single Tier 3 source.", "OPEN")
            store.execute(task, "HOLD", "g2", ago(2), "Refused twice: numbers.", "OPEN")
            store.execute(task, "HOLD", "g3", ago(3), "Old.", "RESOLVED")
            val p = StoryPayload.pipeline(store, config, now)
            assertEquals(listOf(50L, 5L), listOf(p.gate.verdicts, p.gate.passed))
            assertEquals(true, p.gate.inBand)
            assertEquals(listOf(0.03, 0.15), p.gate.band)
            assertEquals(3L, p.models.requestsToday)
            assertEquals(400, p.models.ceiling)
            assertEquals(2L, p.reviewOpen)
            assertEquals(listOf("Estonia passes pay law", "(no headline)"), p.review.map { it.headline })
            assertEquals(listOf("CORROBORATION", "HOLD"), p.review.map { it.kind })
            // PIP-11: the chart's days, the last of them today, which holds every verdict above.
            assertEquals(GateJob.DAYS_SHOWN, p.gate.days.size)
            assertEquals(listOf("2026-12-13", "50", "5"), p.gate.days.last().let { listOf(it.date, "${it.clusters}", "${it.passed}") })
            assertEquals(0, p.gate.daysOutsideBand)
            // PIP-34: a held cluster is listed with its reports.
            assertEquals(listOf(listOf("wire.example"), emptyList()), p.review.map { r -> r.sources.map { it.outlet } })
            assertEquals(listOf(1, 0), p.review.map { it.sourcesTotal })
            val shown = p.review.first().sources.single()
            assertEquals(listOf("Estonia passes pay law", "TIER_3"), listOf(shown.title, shown.tier))
            assertEquals(store.string("SELECT url FROM source_article WHERE id = 'seed'"), shown.url)
        }
    }

    // PIP-34: a held story appears with its sources: the strongest tier first, at most six, and how many there are
    // in all. What is listed is what is published of any article: its outlet, its headline and its link (F-02).
    @Test
    fun aHeldClustersReportsAreListedTheStrongestFirstAndAtMostSix() {
        migratedStore().use { store ->
            store.insertCluster("c1", ago(300), ago(10))
            val tiers = listOf("TIER_3", "TIER_2", "TIER_3", "PRIMARY", "TIER_1", "TIER_3", "TIER_2", "TIER_1")
            tiers.forEachIndexed { i, tier ->
                store.insertArticle("a$i", "Report $i", "outlet$i.example", ago(200L - i))
                store.execute("UPDATE source_article SET tier = ? WHERE id = ?", tier, "a$i")
                store.insertMember("c1", "a$i", if (i == 0) "SEED" else "SIMILAR", ago(200L - i))
            }
            store.execute("INSERT INTO review_task (kind, cluster_id, members, created_at, reason, status) VALUES ('HOLD', 'c1', 8, ?, 'Refused twice: numbers.', 'OPEN')", ago(5))
            val item = StoryPayload.pipeline(store, config, now).review.single()
            assertEquals(8, item.sourcesTotal)
            assertEquals(StoryPayload.REVIEW_SOURCES, item.sources.size)
            assertEquals(listOf("PRIMARY", "TIER_1", "TIER_1", "TIER_2", "TIER_2", "TIER_3"), item.sources.map { it.tier })
            assertEquals(listOf("outlet3.example", "outlet4.example", "outlet7.example", "outlet1.example", "outlet6.example", "outlet0.example"), item.sources.map { it.outlet })
            // The payload names its fields as the console reads them, and holds no text of any article.
            val text = kotlinx.serialization.json.Json { encodeDefaults = true }.encodeToString(dev.mascwa.worldstate.payload.ReviewItem.serializer(), item)
            for (field in listOf("\"sources_total\":8", "\"published_at\"", "\"url\"", "\"outlet\":\"outlet3.example\"")) assertTrue(field, text.contains(field))
            assertEquals(setOf("outlet", "tier", "title", "url", "published_at"), kotlinx.serialization.json.Json.parseToJsonElement(text).let { (it as kotlinx.serialization.json.JsonObject)["sources"] as kotlinx.serialization.json.JsonArray }.flatMap { (it as kotlinx.serialization.json.JsonObject).keys }.toSet())
        }
    }
}

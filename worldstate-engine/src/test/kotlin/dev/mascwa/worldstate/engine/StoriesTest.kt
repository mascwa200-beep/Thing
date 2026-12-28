package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class StoriesTest {

    private val now = Instant.parse("2026-12-13T12:00:00Z")
    private val clock = MutableClock(now)
    private val key = listOf("sk", "or", "v1", "00aa11bb22cc33dd".repeat(4)).joinToString("-")
    private val config = ConfigLoader.load("staging")

    private val text = "Lawmakers in Estonia approved a pay transparency law on Thursday by 68 votes to 21. " +
        "The law requires companies with more than 250 employees to publish the gap between what they pay men and women. " +
        "The labour ministry said about 1,400 companies are covered and that the first reports are due in March 2027. " +
        "Employers groups said the rules add costs, while unions welcomed the vote. " +
        "The ministry estimates that the gender pay gap in Estonia stood at 17 percent last year, among the widest in the European Union. " +
        "Companies that fail to report face fines of up to 20,000 euros, according to the text of the law. " +
        "The measure follows a directive adopted by the European Union in 2023, which member states must apply by June 2026. " +
        "Several other countries are preparing similar laws, the ministry said."

    private val summary = "Lawmakers in Estonia approved a pay transparency law on Thursday by 68 votes to 21. " +
        "The law requires companies with more than 250 employees to publish the gap between what they pay men and women. " +
        "The labour ministry said about 1,400 companies are covered and that the first reports are due in March 2027. " +
        "The ministry estimates that the gender pay gap in Estonia stood at 17 percent last year, among the widest in the European Union. " +
        "Companies that fail to report face fines of up to 20,000 euros, according to the text of the law. " +
        "The measure follows a directive adopted by the European Union in 2023, which member states must apply by June 2026. " +
        "Employers groups said the rules add costs, while unions welcomed the vote."

    private fun draft(
        role: String = "ESCALATION",
        crawl: String = "ESCALATION: Estonia approves pay transparency law, 68 votes to 21",
        levels: Triple<Int, Int, Int> = Triple(2, 1, 2),
        summary: String = this.summary,
        deck: String = "Companies with more than 250 employees must publish their gender pay gap, starting in March 2027.",
        storyline: JsonObject = buildJsonObject { put("existing_id", null as String?); put("new_title", "Pay transparency laws"); put("new_definition", "Laws that make employers publish what they pay.") },
        follows: String? = null,
        cover: String? = "Pay gaps go public",
        quote: JsonObject? = null,
        sensitive: Boolean = false,
        secondaryRole: String? = null,
        headline: String = "Estonia passes pay transparency law for large employers",
        places: List<String?> = listOf("EE"),
    ): String = buildJsonObject {
        put("classification", buildJsonObject {
            put("underway", buildJsonObject { put("already", false); put("shown_by", null as String?) })
            put("primary_role", role); put("secondary_role", secondaryRole); put("role_reason", "It widens an existing trend.")
            put("follows_from_story_id", follows); put("primary_system", "LABOR_ECONOMY")
            put("secondary_systems", buildJsonArray { add("RIGHTS_SOCIETY") })
            put("breadth", levels.first); put("depth", levels.second); put("durability", levels.third)
            put("velocity", "MONTHS"); put("magnitude_reason", "A national law covering large employers.")
            put("storyline", storyline)
            put("places", buildJsonArray { places.forEach { c -> add(buildJsonObject { put("country", c); put("subdivision", null as String?); put("city", null as String?) }) } })
            put("sectors", buildJsonArray { add("government-public-service") })
            put("affected_groups", buildJsonArray { add(buildJsonObject { put("group", "workers-public-sector"); put("effect_summary", "Pay gaps become public."); put("source_index", 1) }) })
            put("players", buildJsonArray { add(buildJsonObject { put("name", "Estonian labour ministry"); put("kind", "AGENCY"); put("role_in_story", "estimated the companies covered") }) })
            put("sensitive", buildJsonObject {
                put("death_or_violence", sensitive); put("disaster_casualties", false); put("health_of_individuals", false)
                put("minors_involved", false); put("election_candidates", false)
            })
            put("media_evidence", buildJsonObject { put("central", false); put("verified", null as String?) })
            put("confidence", "HIGH")
        })
        put("text", buildJsonObject {
            put("headline", headline); put("deck", deck); put("summary", summary)
            put("cover_line", cover)
            put("broadcast_script", "Estonia's parliament has approved a pay transparency law. Companies with more than 250 employees must publish the gap between what they pay men and women. The first reports are due in March 2027.")
            put("crawl", crawl)
            put("key_figures", buildJsonArray {
                add(buildJsonObject { put("figure", "1,400"); put("label", "companies covered"); put("attribution", "labour ministry"); put("source_index", 1) })
                add(buildJsonObject { put("figure", "17 percent"); put("label", "gender pay gap last year"); put("attribution", "labour ministry"); put("source_index", 1) })
            })
            if (quote == null) put("quote", null as String?) else put("quote", quote)
            put("world_line", "Pay transparency rules are spreading across the European Union.")
        })
    }.toString()

    private fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    private fun page(body: String) = HttpAnswer(200, mapOf("Content-Type" to listOf("text/html")), "<html><body><article><p>$body</p></article></body></html>".toByteArray())

    /** The article pages, robots.txt (absent), and the model, which answers with [drafts] in turn. */
    private fun network(vararg drafts: String) = FakeTransport { call ->
        when {
            call.url.endsWith("/robots.txt") -> HttpAnswer(404)
            call.url == ModelClient.CHAT_URL -> completion(drafts[(drafts.size - 1).coerceAtMost(modelCalls++)])
            call.url.contains("wire.example") -> page(text)
            else -> HttpAnswer(404)
        }
    }
    private var modelCalls = 0

    private fun ago(minutes: Long) = now.minus(Duration.ofMinutes(minutes)).toString()

    /** Staging with its gate definition set to [name], for a definition staging itself does not run. */
    private fun definition(name: String): EffectiveConfig {
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val p = JsonObject((staging["pipeline"] as? JsonObject).orEmpty() + ("gate_definition" to JsonPrimitive(name)))
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(staging + ("pipeline" to p)).toString()))
    }

    /**
     * A cluster the gate passed, with articles of the given tiers (the first from wire.example). The pass is the
     * gate's that [under] deploys: a story is written on no other (U-12).
     */
    private fun Store.passed(id: String, vararg tiers: String, independent: Boolean = true, under: EffectiveConfig = config) {
        insertCluster(id, ago(180), ago(60))
        tiers.forEachIndexed { i, tier ->
            val a = "$id-a$i"
            insertArticle(a, "Estonia approves pay transparency law", if (i == 0) "wire.example" else "outlet$i.example", ago(170L - i))
            execute("UPDATE source_article SET tier = ? WHERE id = ?", tier, a)
            insertMember(id, a, if (i == 0) "SEED" else "SIMILAR", ago(170L - i), independent = i == 0 || independent)
        }
        execute(
            "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                "VALUES (?, ?, ?, 1, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, ?, 'm:free')",
            id, ago(30), tiers.size, GateJob.prompt(under).name,
        )
        // As the gate job leaves it on staging: each report read by itself as well (DEV-55).
        readAlone(id, ago(30), GateJob.prompt(under).name)
    }

    /**
     * A cluster the gate rejected a day ago, when it held three outlets' reports that a vote was coming, and
     * passed half an hour ago, after the [act] reports joined it: each an article id, its outlet and its tier.
     * [mark] says whether that first rejection was "not yet" (U-11).
     */
    private fun Store.rejectedThenPassed(id: String, leadTier: String, act: List<Triple<String, String, String>>, mark: Boolean = true) {
        fun verdict(at: String, members: Int, passed: Boolean) = execute(
            "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                "VALUES (?, ?, ?, ?, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, '${GateJob.prompt(config).name}', 'm:free')",
            id, at, members, passed,
        )
        insertCluster(id, ago(2900), ago(40))
        for (i in 0..2) {
            val a = "$id-lead$i"
            insertArticle(a, "Estonia to vote on pay transparency law", "lead$i.example", ago(2900L - i))
            execute("UPDATE source_article SET tier = ? WHERE id = ?", leadTier, a)
            insertMember(id, a, if (i == 0) "SEED" else "SIMILAR", ago(2890))
        }
        verdict(ago(1440), 3, passed = false)
        if (mark) {
            execute("INSERT INTO gate_not_yet (verdict_id) VALUES (last_insert_rowid())")
            // As the gate leaves it (DEV-20): every article the cluster held then is recorded as a report of the lead-up.
            for (i in 0..2) execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) VALUES (?, ?, 'GATE')", "$id-lead$i", ago(1440))
        }
        act.forEachIndexed { i, (a, outlet, tier) ->
            insertArticle(a, "Estonia approves pay transparency law", outlet, ago(60L - i))
            execute("UPDATE source_article SET tier = ? WHERE id = ?", tier, a)
            // As the clusterer left it: an article from an outlet the cluster already holds is not a new source.
            insertMember(id, a, "SIMILAR", ago(55L - i), independent = !outlet.startsWith("lead"))
        }
        verdict(ago(30), 3 + act.size, passed = true)
        readAlone(id, ago(30), GateJob.prompt(config).name)
    }

    private fun job(net: Transport, k: String? = key) = StoryJob(net, k, {}) { Fetcher(net, "world-state-engine/1", 6000) }
    private fun run(store: Store, net: Transport, k: String? = key) = JobRunner(store, config, clock, null).run(StoryJob.NAME, StoryJob.timeout(config), job(net, k))

    private fun storyRow(store: Store) = store.query("SELECT status, primary_role, magnitude, unconfirmed, crawl, storyline_id, headline FROM story") {
        listOf(it.getString(1), it.getString(2), it.getString(3), it.getInt(4), it.getString(5), it.getString(6), it.getString(7))
    }

    // U-11 (DEV-14): a cluster the gate once rejected as "not yet" passes when the act's own reports join it. The
    // story is theirs: dated from them, read from them, and resting on them alone.
    @Test
    fun afterANotYetTheStoryIsBuiltFromWhatJoinedAfterIt() {
        migratedStore().use { store ->
            store.rejectedThenPassed("c1", leadTier = "TIER_2", act = listOf(Triple("act0", "wire.example", "TIER_1"), Triple("act1", "lead1.example", "TIER_2")))
            val record = run(store, network(draft()))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(1L, record.counts["written"])
            // Dated from the act's first report, an hour ago, not from the first word that the vote was coming.
            assertEquals(ago(60), store.string("SELECT first_reported_at FROM story"))
            // Its sources are the act's reports. lead1.example had covered the lead-up too, which made its second
            // article no new source of the cluster; of the act, it is one.
            assertEquals(
                listOf("act0" to 1, "act1" to 1),
                store.query("SELECT source_article_id, is_independent FROM story_source ORDER BY 1") { it.getString(1) to it.getInt(2) },
            )
            // And only the act's reports were fetched for it.
            assertEquals(listOf("act0", "act1"), store.query("SELECT article_id FROM source_fetch ORDER BY 1") { it.getString(1) })
        }
    }

    // Where the gate has called every article of a cluster a report of the lead-up and then passes the cluster,
    // there are no others to build from. The gate's newest word stands, and so does the whole cluster, as it did
    // while the record was one time per cluster (DEV-20 names this as a limit).
    @Test
    fun aClusterWhoseEveryArticleIsARecordedLeadUpStandsWhole() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_2", "TIER_2", "TIER_2")
            // Before that pass the gate had called the cluster "not yet", when it held the same three articles.
            store.execute(
                "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                    "VALUES ('c1', ?, 3, 0, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, '${GateJob.prompt(config).name}', 'm:free')",
                ago(100),
            )
            store.execute("INSERT INTO gate_not_yet (verdict_id) VALUES (last_insert_rowid())")
            for (i in 0..2) store.execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) VALUES (?, ?, 'GATE')", "c1-a$i", ago(100))
            assertFalse(StoryJob.actOnly(store, "c1"))
            assertEquals(3, StoryJob.members(store, "c1").size)
            val record = run(store, network(draft()))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(1L, record.counts["written"])
            assertEquals(listOf("c1-a0", "c1-a1", "c1-a2"), store.query("SELECT source_article_id FROM story_source ORDER BY 1") { it.getString(1) })
        }
    }

    // §9.4 counts the outlets that reported the act. Three that reported only that it was coming do not corroborate it.
    @Test
    fun outletsThatReportedOnlyTheLeadUpDoNotCorroborateTheAct() {
        val act = listOf(Triple("act0", "wire.example", "TIER_3"))
        migratedStore().use { store ->
            store.rejectedThenPassed("c1", leadTier = "TIER_3", act = act)
            val record = run(store, network(draft()))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals("a single Tier 3 report of the act is held", listOf(1L, 0L), listOf(record.counts["corroboration_holds"], record.counts["written"]))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
        }
        // The mark is what decides it. The same cluster after a plain rejection is four Tier 3 outlets' cluster,
        // as it is wherever U-11 is not the definition, and is written as unconfirmed.
        migratedStore().use { store ->
            store.rejectedThenPassed("c1", leadTier = "TIER_3", act = act, mark = false)
            assertFalse(StoryJob.actOnly(store, "c1"))
            val record = run(store, network(draft()))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(listOf(1L, 1L), listOf(record.counts["written"], record.counts["unconfirmed"]))
            assertEquals(4L, store.long("SELECT COUNT(*) FROM story_source"))
            assertEquals("dated from its oldest article, as before", ago(2900), store.string("SELECT first_reported_at FROM story"))
        }
    }

    // The same when such a cluster joins a story that is already written (DEV-11): only the act's reports become its sources.
    @Test
    fun attachedAfterANotYetOnlyTheActsReportsBecomeTheStorysSources() {
        migratedStore().use { store ->
            store.passed("c0", "TIER_1")
            assertEquals(1L, run(store, network(draft())).counts["written"])
            store.rejectedThenPassed("c1", leadTier = "TIER_2", act = listOf(Triple("act0", "other.example", "TIER_2"), Triple("act1", "lead1.example", "TIER_2")))
            StoryAttach.attach(store, "c1", StoryJob.storyId("c0"), now)
            assertEquals(
                listOf("act0" to 1, "act1" to 1, "c0-a0" to 1),
                store.query("SELECT source_article_id, is_independent FROM story_source ORDER BY 1") { it.getString(1) to it.getInt(2) },
            )
            assertEquals(StoryJob.storyId("c0"), store.string("SELECT story_id FROM event_cluster WHERE id = 'c1'"))
        }
    }

    @Test
    fun aPassedClusterBecomesALiveStoryInANewStoryline() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = network(draft())
            val record = run(store, net)
            assertEquals(JobStatus.OK, record.status)
            assertEquals(1L, record.counts["written"]); assertEquals(1L, record.counts["requests"])
            assertEquals(listOf(listOf("LIVE", "ESCALATION", "WAVE", 0, "ESCALATION: Estonia approves pay transparency law, 68 votes to 21",
                "sl-pay-transparency-laws", "Estonia passes pay transparency law for large employers")), storyRow(store))
            assertEquals(StoryJob.storyId("c1"), store.string("SELECT story_id FROM event_cluster WHERE id = 'c1'"))
            // §3.4: WAVE (2) × (1 + ESCALATION's 0.3).
            assertEquals(2.6, store.query("SELECT base_score FROM story") { it.getDouble(1) }.single(), 1e-9)
            assertEquals(2L, store.long("SELECT COUNT(*) FROM story_source"))
            assertEquals(1L, store.long("SELECT COUNT(*) FROM story_player"))
            assertEquals("TEXT", store.string("SELECT outcome FROM source_fetch WHERE article_id = 'c1-a0'"))
            assertTrue("a written cluster waits no more", StoryJob.waiting(store, config, now).isEmpty())
        }
    }

    @Test
    fun aSingleTierThreeSourceIsHeldWithoutAskingAModel() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_3")
            val record = run(store, NoNetwork)
            assertEquals(1L, record.counts["corroboration_holds"]); assertEquals(0L, record.counts["requests"])
            assertEquals("CORROBORATION", store.string("SELECT kind FROM review_task WHERE cluster_id = 'c1' AND status = 'OPEN'"))
            assertTrue("held until it grows", StoryJob.waiting(store, config, now).isEmpty())
            store.insertArticle("c1-more", "Estonia law passes", "another.example", ago(20))
            store.insertMember("c1", "c1-more", "SIMILAR", ago(20))
            assertEquals(listOf("c1"), StoryJob.waiting(store, config, now))
        }
    }

    @Test
    fun thinSourcesPublishMarkedUnconfirmed() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_2")
            run(store, network(draft()))
            assertEquals(1, storyRow(store).single()[3])
        }
    }

    // §9.4: a turning point or a tectonic magnitude needs two independent sources, one of them Tier 1.
    @Test
    fun bigClaimsWithoutStrongSourcesPublishLower() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_2", "TIER_2")
            run(store, network(draft(role = "TURNING_POINT", crawl = "POSSIBLE TURNING POINT: Estonia passes pay law", levels = Triple(3, 3, 3))))
            val row = storyRow(store).single()
            assertEquals(listOf("ESCALATION", "WAVE"), listOf(row[1], row[2]))
            assertEquals("ESCALATION: Estonia passes pay law", row[4])
        }
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            run(store, network(draft(role = "TURNING_POINT", crawl = "POSSIBLE TURNING POINT: Estonia passes pay law", levels = Triple(3, 3, 3))))
            assertEquals(listOf("TURNING_POINT", "TECTONIC"), storyRow(store).single().subList(1, 3))
        }
    }

    @Test
    fun aDraftRefusedTwiceIsHeldWithItsReasonsAndNoStory() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val bad = draft(deck = "Companies with more than 300 employees must publish their gender pay gap.")
            val record = run(store, network(bad, bad))
            assertEquals(1L, record.counts["held"]); assertEquals(2L, record.counts["requests"])
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
            val reason = store.string("SELECT reason FROM review_task WHERE kind = 'HOLD'")!!
            assertTrue(reason, reason.contains("300") && reason.contains("not in SOURCES"))
        }
    }

    @Test
    fun withoutAKeyNothingIsWritten() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1")
            assertEquals(JobStatus.SKIPPED, run(store, NoNetwork, k = null).status)
        }
    }

    // ── The reader's checks (§9.8, §14.13), one at a time ──────────────────────────────────────────────

    private fun context(limited: Boolean = false, storylines: Set<String> = setOf("sl-existing"), candidates: Set<String> = setOf("st-earlier")) =
        StoryJob.Context(
            listOf(StorySource(1, "a1", "wire.example", "TIER_1", "2026-12-13T09:00:00Z", "Estonia approves pay transparency law", if (limited) null else text)),
            storylines, candidates, limited, config, listOf("Estonia approves pay transparency law") + (if (limited) emptyList() else listOf(text)),
            EntityExtractor.bundled(),
        )

    private fun errors(d: String, c: StoryJob.Context = context()) = StoryJob.read(Json.parseToJsonElement(d).jsonObject, c).errors

    @Test
    fun theCannedDraftPasses() {
        assertEquals(emptyList<String>(), errors(draft()))
    }

    @Test
    fun falloutMustNameAnEarlierStoryFromTheCandidates() {
        val crawl = "FALLOUT: Estonia approves pay transparency law"
        assertTrue(errors(draft(role = "FALLOUT", crawl = crawl)).any { "must name the earlier story" in it })
        assertTrue(errors(draft(role = "FALLOUT", crawl = crawl, follows = "st-unknown")).any { "not in CANDIDATE_STORIES" in it })
        assertEquals(emptyList<String>(), errors(draft(role = "FALLOUT", crawl = crawl, follows = "st-earlier")))
    }

    @Test
    fun aStorylineIsAnExistingOneOrAFullNewOne() {
        val unknown = buildJsonObject { put("existing_id", "sl-nope"); put("new_title", null as String?); put("new_definition", null as String?) }
        assertTrue(errors(draft(storyline = unknown)).any { "not in STORYLINES" in it })
        val half = buildJsonObject { put("existing_id", null as String?); put("new_title", "A title"); put("new_definition", null as String?) }
        assertTrue(errors(draft(storyline = half)).any { "needs an existing_id" in it })
        val known = buildJsonObject { put("existing_id", "sl-existing"); put("new_title", null as String?); put("new_definition", null as String?) }
        assertEquals(emptyList<String>(), errors(draft(storyline = known)))
    }

    @Test
    fun lengthsAndTheCrawlLabelAreChecked() {
        assertTrue(errors(draft(summary = "Lawmakers in Estonia approved a pay transparency law on Thursday by 68 votes to 21.")).any { "summary is" in it })
        assertTrue(errors(draft(crawl = "Estonia approves pay transparency law")).any { "crawl must begin with ESCALATION" in it })
        assertTrue(errors(draft(deck = (1..31).joinToString(" ") { "word" })).any { "deck is 31 words" in it })
    }

    // §18.1: a sensitive story carries no cover line and no quote.
    // TAX-22: places use ISO 3166 codes. Two capital letters are not enough: "EU" is no country and "UK" is not
    // Britain's code. On the retry a place that names no country is left out, and the story keeps the others (DEV-19).
    @Test
    fun aPlaceNamesARealCountryAndOnTheRetryOneThatDoesNotIsLeftOut() {
        assertEquals(emptyList<String>(), errors(draft(places = listOf("EE", "GB", "SS"))))
        assertEquals(emptyList<String>(), errors(draft(places = emptyList())))
        for (bad in listOf("EU", "UK", "XX", "ee", "EST", null)) {
            val e = errors(draft(places = listOf("EE", bad)))
            assertEquals("$bad: $e", 1, e.size)
            assertTrue(e.single(), e.single().startsWith("places[1].country ${bad ?: "is missing: it"} is not an ISO 3166-1 alpha-2 country code."))
        }
        val retry = StoryJob.read(Json.parseToJsonElement(draft(places = listOf("EU", "EE", "UK"))).jsonObject, context(), dropOptional = true)
        assertTrue(retry.errors.toString(), retry.passed)
        assertEquals("""[{"country":"EE","subdivision":null,"city":null}]""", retry.value.places.toString())
    }

    @Test
    fun aSensitiveStoryHasNoCoverLineOrQuote() {
        val q = buildJsonObject { put("text", "the rules add costs"); put("speaker", "Employers groups"); put("outlet", "wire.example"); put("source_index", 1) }
        val e = errors(draft(sensitive = true, quote = q))
        assertTrue(e.toString(), e.any { "no cover_line" in it } && e.any { "no quote" in it })
        assertEquals(emptyList<String>(), errors(draft(sensitive = true, cover = null)))
    }

    @Test
    fun aQuoteMustBeWordForWordInItsSource() {
        val real = buildJsonObject { put("text", "the rules add costs"); put("speaker", "Employers groups"); put("outlet", "wire.example"); put("source_index", 1) }
        assertEquals(emptyList<String>(), errors(draft(quote = real)))
        val invented = buildJsonObject { put("text", "this law is a disaster"); put("speaker", "Employers groups"); put("outlet", "wire.example"); put("source_index", 1) }
        assertTrue(errors(draft(quote = invented)).any { "not found word for word" in it })
    }

    // A script refused for its number of sentences is told how it was read. A full stop before a capital letter or a
    // digit ends a sentence for this count, so "Dec. 11" and "Gov. Tamm" each end one, and the writer's retry can
    // only mend an end it is shown. In production on 2026-12-18 the fault stood alone in 5 of 11 such drafts, and
    // the refusal said only "broadcast_script must be 2 to 4 sentences."
    @Test
    fun aScriptRefusedForItsSentencesIsToldHowItWasRead() {
        val canned = "Estonia's parliament has approved a pay transparency law. Companies with more than 250 employees must publish " +
            "the gap between what they pay men and women. The first reports are due in March 2027."
        fun withScript(script: String) = draft().also { assertTrue(canned in it) }.replace(canned, script)
        assertEquals(emptyList<String>(), errors(withScript(canned)))
        val five = "Estonia's parliament has approved a pay transparency law. It passed by 68 votes to 21. Companies with more than " +
            "250 employees must publish their pay gap. The first reports are due in March 2027. Unions welcomed the vote."
        assertEquals(
            listOf(
                "broadcast_script must be 2 to 4 sentences; it was read as 5: Estonia's parliament has approved a pay transparency law. | " +
                    "It passed by 68 votes to 21. | Companies with more than 250 employees must publish their pay gap. | " +
                    "The first reports are due in March 2027. | Unions welcomed the vote.",
            ),
            errors(withScript(five)),
        )
        // Four sentences that an abbreviation's full stop turns into six, as the count reads them today.
        val abbreviated = "Estonia's parliament approved a pay transparency law on Dec. 11 by 68 votes to 21. Gov. Tamm signed it. " +
            "Companies with more than 250 employees must publish their pay gap. The first reports are due in March 2027."
        val read = errors(withScript(abbreviated)).single()
        assertTrue(read, read.startsWith("broadcast_script must be 2 to 4 sentences; it was read as 6: "))
        assertTrue(read, "law on Dec. | 11 by 68 votes to 21. | Gov. | Tamm signed it. | " in read)
        // One sentence is too few, and is told so the same way.
        assertTrue(errors(withScript("Estonia's parliament has approved a pay transparency law.")).single().endsWith("it was read as 1: Estonia's parliament has approved a pay transparency law."))
    }

    // Production, 2026-12-18: a summary of 227 to 235 words was refused five times in an afternoon, three of them on
    // the retry, which had been told "it must be 120 to 220" and came back at 227 and 228.
    @Test
    fun aSummaryRefusedForItsLengthIsToldWhatToWriteTo() {
        val padding = " Employers have to publish the figures every year."
        val long = summary + padding.repeat(14)
        val words = Voice.wordCount(long)
        assertTrue("the fixture is over the limit: $words", words > 220)
        assertEquals(listOf("summary is $words words; it must be 120 to 220. Cut it to 198 words or fewer."), errors(draft(summary = long)))
        val short = "Lawmakers in Estonia approved a pay transparency law on Thursday by 68 votes to 21."
        assertEquals(listOf("summary is ${Voice.wordCount(short)} words; it must be 120 to 220. Write at least 132 words."), errors(draft(summary = short)).filter { it.startsWith("summary is") })
        // At the limit nothing is said, and the limit is where it was.
        val atLimit = summary + padding.repeat((220 - Voice.wordCount(summary)) / Voice.wordCount(padding))
        assertTrue("${Voice.wordCount(atLimit)}", Voice.wordCount(atLimit) in 213..220)
        assertEquals(emptyList<String>(), errors(draft(summary = atLimit)))
    }

    // Production, 2026-12-19: a crawl over its 90 characters was refused five times in a night, and one of 99 came
    // back from its retry at 93, having been told only the limit.
    @Test
    fun aCrawlOrHeadlineRefusedForItsLengthIsToldWhatToCutItTo() {
        val label = "ESCALATION: "
        fun crawlOf(length: Int) = (label + "Estonia approves pay transparency law, 68 votes to 21 " + "and the vote was not close at all".repeat(3)).take(length).trimEnd().padEnd(length, 'x')
        assertEquals(emptyList<String>(), errors(draft(crawl = crawlOf(90))))
        assertEquals(listOf("crawl is 91 characters; the limit is 90. Cut it to 81 or fewer, counting its role label."), errors(draft(crawl = crawlOf(91))))
        fun headlineOf(length: Int) = "Estonia passes pay transparency law for large employers and for the public sector as well, lawmakers say".take(length).trimEnd().padEnd(length, 'x')
        assertEquals(emptyList<String>(), errors(draft(headline = headlineOf(90))))
        assertEquals(listOf("headline is 91 characters; the limit is 90. Cut it to 81 or fewer."), errors(draft(headline = headlineOf(91))))
    }

    @Test
    fun ungroundedNumbersNamesAndForbiddenWordsAreRefused() {
        assertTrue(errors(draft(deck = "Companies with more than 300 employees must publish their pay gap.")).any { "300" in it && "not in SOURCES" in it })
        assertTrue(errors(draft(summary = summary.replace("Estonia stood", "Latvia stood"))).any { "latvia" in it })
        assertTrue(errors(draft(deck = "A historic law makes companies with more than 250 employees publish their pay gap.")).any { "\"historic\"" in it })
    }

    // The sources write a unit or a scale against the number ("€20k", "17pc") and the draft writes it out. Until
    // 2026-12-17 the check could not read such a number in the sources, and refused the draft for it.
    @Test
    fun aDraftIsNotRefusedForANumberTheSourcesWriteWithItsUnit() {
        val attached = text.replace("up to 20,000 euros", "up to €20k").replace("stood at 17 percent", "stood at 17pc")
        assertTrue("20,000" !in attached && "17 percent" !in attached && "€20k" in attached && "17pc" in attached)
        val c = StoryJob.Context(
            listOf(StorySource(1, "a1", "wire.example", "TIER_1", "2026-12-13T09:00:00Z", "Estonia approves pay transparency law", attached)),
            setOf("sl-existing"), setOf("st-earlier"), false, config, listOf("Estonia approves pay transparency law", attached),
            EntityExtractor.bundled(),
        )
        assertEquals(emptyList<String>(), errors(draft(), c))
        // The check is no looser for it: a number the sources do not hold is refused as before.
        assertTrue(errors(draft(deck = "Companies with more than 300 employees must publish their pay gap."), c).any { "300" in it && "not in SOURCES" in it })
    }

    // An outlet is in SOURCES by its address. A draft that says "according to Euronews" was refused for "euronews"
    // (production, 18 Dec), because the name was looked for in the titles and texts alone.
    @Test
    fun aDraftMayNameTheOutletItReportsFrom() {
        fun reading(outlet: String) = StoryJob.Context(
            listOf(StorySource(1, "a1", outlet, "TIER_1", "2026-12-13T09:00:00Z", "Estonia approves pay transparency law", text)),
            setOf("sl-existing"), setOf("st-earlier"), false, config, listOf("Estonia approves pay transparency law", text),
            EntityExtractor.bundled(),
        )
        val attributed = summary.replace("according to the text of the law", "according to Euronews")
        assertTrue(attributed != summary)
        assertEquals(emptyList<String>(), errors(draft(summary = attributed), reading("euronews.com")))
        // An outlet the story has no source from is a name like any other.
        assertTrue(errors(draft(summary = attributed), reading("wire.example")).single().contains("euronews"))
        // And an address grounds no number: the outlet "24.kg" does not make 24 a number of the sources.
        val counted = summary.replace("by 68 votes to 21", "by 68 votes to 24")
        assertEquals(setOf(24.0), Voice.sourceValues(listOf("24.kg")))
        assertTrue(errors(draft(summary = counted), reading("24.kg")).any { "24" in it && "not in SOURCES" in it })
    }

    // §9.6: with titles only, no key figure is required, but every other check still runs.
    @Test
    fun titlesOnlyNeedNoFigures() {
        val limited = context(limited = true)
        val noFigures = draft().replace(Regex("\"key_figures\":\\[.*?\\]\\]?"), "\"key_figures\":[]")
        val e = errors(noFigures, limited)
        assertFalse("figures are not required: $e", e.any { "key_figures must hold" in it })
        assertTrue("the summary's numbers have no source text to stand on", e.any { "not in SOURCES" in it })
    }

    @Test
    fun slugsAreStableAndStoryIdsFollowTheirCluster() {
        assertEquals("pay-transparency-laws", StoryJob.slug("Pay transparency laws"))
        assertEquals("ai-act-s-first-year", StoryJob.slug("AI Act's first year"))
        assertEquals(StoryJob.storyId("c1"), StoryJob.storyId("c1"))
        assertFalse(StoryJob.storyId("c1") == StoryJob.storyId("c2"))
        assertNull(null)
    }

    // U-10: a first or pilot foreshadows, and a new normal is world detail; the gate's kind fixes the role.
    @Test
    fun underTheOwnersDefinitionAFirstOrPilotIsForeshadowingAndANewNormalIsWorldDetail() {
        fun ctx(kind: ConsequenceKind?) = context().let { c ->
            StoryJob.Context(c.sources, c.storylines, c.candidates, c.limited, c.config, c.sourceTexts, c.extractor, kind)
        }
        val escalation = draft()
        assertTrue(errors(escalation, ctx(ConsequenceKind.FIRST_OR_PILOT)).any { it.endsWith("must be FORESHADOWING.") })
        assertTrue(errors(escalation, ctx(ConsequenceKind.NEW_NORMAL)).any { it.endsWith("must be WORLD_DETAIL.") })
        val foreshadowing = draft(role = "FORESHADOWING", crawl = "FORESHADOWING: Estonia approves pay transparency law, 68 votes to 21")
        assertEquals(emptyList<String>(), errors(foreshadowing, ctx(ConsequenceKind.FIRST_OR_PILOT)))
        val detail = draft(role = "WORLD_DETAIL", crawl = "WORLD DETAIL: Estonia approves pay transparency law, 68 votes to 21")
        assertEquals(emptyList<String>(), errors(detail, ctx(ConsequenceKind.NEW_NORMAL)))
        // The other kinds, and the first prompt's verdicts, leave the role to the classifier.
        assertEquals(emptyList<String>(), errors(escalation, ctx(ConsequenceKind.CHANGE_NOW)))
        assertEquals(emptyList<String>(), errors(escalation, ctx(null)))
    }

    @Test
    fun underTheOwnersDefinitionTheStoryIsGivenTheGatesReadingAndHeldToIt() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            store.execute("INSERT INTO gate_kind (verdict_id, kind) SELECT id, 'FIRST_OR_PILOT' FROM gate_verdict WHERE cluster_id = 'c1'")
            val net = network(draft(), draft(role = "FORESHADOWING", crawl = "FORESHADOWING: Estonia approves pay transparency law, 68 votes to 21"))
            val record = run(store, net)
            assertEquals("the escalation draft is refused once, and the retry passes", listOf(1L, 2L), listOf(record.counts["written"], record.counts["requests"]))
            assertEquals(
                listOf("FORESHADOWING", StoryJob.prompt(config).name),
                store.query("SELECT primary_role, prompt FROM story") { listOf(it.getString(1), it.getString(2)) }.single(),
            )
            val user = userText(net)
            // What was asked, and not only what was recorded: the request carries the role rule, and the gate's kind
            // alone. The gate's reason is no source, so it is not passed on.
            assertTrue(user.contains(StoryJob.GATE_RULE))
            val gate = Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["GATE"]!!.jsonObject
            assertEquals(mapOf("kind" to "FIRST_OR_PILOT"), gate.mapValues { it.value.jsonPrimitive.content })
            assertEquals(listOf(StoryJob.prompt(config).name), store.query("SELECT DISTINCT prompt FROM model_call") { it.getString(1) })
        }
    }

    /** The first story request's user message. */
    private fun userText(net: FakeTransport): String =
        Json.parseToJsonElement(net.calls.first { it.url == ModelClient.CHAT_URL }.body!!.toString(Charsets.UTF_8))
            .jsonObject["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonPrimitive.content

    // DEV-13: under specification 1.0's definition the story job is given no GATE and holds no draft to a kind, even
    // where a verdict carries one. Production ran that definition until the owner moved it (U-12).
    @Test
    fun withoutTheOwnersDefinitionTheStoryJobIgnoresTheGatesKind() {
        migratedStore().use { store ->
            val specOne = definition("spec-1.0")
            store.passed("c1", "TIER_1", "TIER_2", under = specOne)
            store.execute("INSERT INTO gate_kind (verdict_id, kind) SELECT id, 'FIRST_OR_PILOT' FROM gate_verdict WHERE cluster_id = 'c1'")
            val net = network(draft())
            val record = JobRunner(store, specOne, clock, null).run(StoryJob.NAME, StoryJob.timeout(specOne), job(net))
            assertEquals("the escalation draft is written at the first request", listOf(1L, 1L), listOf(record.counts["written"], record.counts["requests"]))
            assertEquals(
                listOf("ESCALATION", "prompt.story.v1"),
                store.query("SELECT primary_role, prompt FROM story") { listOf(it.getString(1), it.getString(2)) }.single(),
            )
            val user = userText(net)
            assertFalse(user.contains(StoryJob.GATE_RULE))
            assertFalse(Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject.containsKey("GATE"))
            assertEquals(listOf("prompt.story.v1"), store.query("SELECT DISTINCT prompt FROM model_call") { it.getString(1) })
        }
    }

    // From the review of U-12: after a "not yet", a hold must still hold. The task records the whole cluster's size,
    // which is what the next run compares. It had recorded the number of the act's reports, so the cluster read as
    // "grown" at once and was held again every run, taking one of the run's five places each time.
    @Test
    fun afterANotYetAHeldClusterIsNotTakenUpAgainUntilItGrows() {
        migratedStore().use { store ->
            // Three lead-up reports, marked "not yet"; then one Tier 3 report of the act, and a pass.
            store.rejectedThenPassed("c1", leadTier = "TIER_2", act = listOf(Triple("act0", "local.example", "TIER_3")))
            val net = network(draft())
            val first = run(store, net)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals(1L, first.counts["corroboration_holds"])
            assertEquals(listOf(4L), store.query("SELECT members FROM review_task WHERE status = 'OPEN'") { it.getLong(1) })
            assertEquals(emptyList<String>(), StoryJob.waiting(store, config, now))
            val second = run(store, net)
            assertEquals("the second run finds nothing waiting", JobStatus.SKIPPED, second.status)
            assertEquals(1L, store.long("SELECT COUNT(*) FROM review_task"))
            assertEquals(0, net.calls.size)
            // When another report joins, the cluster has grown and is taken up again.
            store.insertArticle("c1-more", "Estonia approves pay transparency law", "more.example", ago(5))
            store.insertMember("c1", "c1-more", "SIMILAR", ago(5))
            assertEquals(listOf("c1"), StoryJob.waiting(store, config, now))
        }
    }

    // U-12: when the definition moves, what the earlier gate passed is not written up on that pass. It waits for the
    // deployed gate to read it, so a stricter gate takes effect at the next run and not three days later.
    @Test
    fun aStoryIsWrittenOnlyOnAPassFromTheGateNowDeployed() {
        migratedStore().use { store ->
            val specOne = definition("spec-1.0")
            store.passed("c1", "TIER_1", "TIER_2", under = specOne)
            assertEquals(listOf("c1"), StoryJob.waiting(store, specOne, now))
            assertEquals(emptyList<String>(), StoryJob.waiting(store, config, now))
            val net = network(draft())
            run(store, net)
            assertEquals("no draft is asked for", 0, net.calls.size)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
            // The deployed gate reads the cluster again and passes it: now it waits for its story.
            store.execute(
                "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                    "VALUES ('c1', ?, 2, 1, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, ?, 'm:free')",
                ago(5), GateJob.prompt(config).name,
            )
            assertEquals(listOf("c1"), StoryJob.waiting(store, config, now))
            assertEquals(emptyList<String>(), StoryJob.waiting(store, specOne, now))
        }
    }

    // The sixth story prompt carries the owner's ruling in the owner's words, which spell the role as a reader sees
    // it: "INCITING INCIDENT". Three of its first 26 drafts were refused as naming no plot role, where 1,031 requests
    // under the first five prompts had none (staging and production, 2026-12-25). A value of the taxonomy is read
    // however it is written. A word that is none of its values is refused as before, and the refusal now says what
    // was written and what there is to choose from.
    @Test
    fun aRoleIsReadHoweverTheDraftSpellsIt() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            run(store, network(draft(role = "INCITING INCIDENT", crawl = "INCITING INCIDENT: Estonia approves pay transparency law, 68 votes to 21")))
            assertEquals("INCITING_INCIDENT", store.string("SELECT primary_role FROM story"))
        }
        assertEquals(PlotRole.INCITING_INCIDENT, storedValue<PlotRole>("Inciting incident"))
        assertEquals(PlotRole.WORLD_DETAIL, storedValue<PlotRole>(" world-detail "))
        assertEquals(WorldSystem.CONFLICT_SECURITY, storedValue<WorldSystem>("Conflict  Security"))
        assertEquals(PlotRole.ESCALATION, storedValue<PlotRole>("ESCALATION"))
        // Not the label of another state of a role, not a word beside the role, and nothing at all.
        assertEquals(listOf<PlotRole?>(null, null, null, null, null), listOf("POSSIBLE TURNING POINT", "CLIMAX", "ESCALATION of the war", "", null).map { storedValue<PlotRole>(it) })
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            run(store, network(draft(role = "CLIMAX"), draft(role = "CLIMAX")))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM story"))
            assertEquals(
                "Refused twice: primary_role is \"CLIMAX\"; it must be one of FORESHADOWING, INCITING_INCIDENT, ESCALATION, TURNING_POINT, FALLOUT, REVERSAL, WORLD_DETAIL.",
                store.string("SELECT reason FROM review_task WHERE status = 'OPEN'"),
            )
        }
    }

    // §9.4 covers a turning point wherever it is proposed: the secondary role needs the same sources as the primary.
    @Test
    fun aSecondaryTurningPointNeedsTheSameSources() {
        fun roles(store: Store) = store.query("SELECT primary_role, secondary_role FROM story") { listOf(it.getString(1), it.getString(2)) }.single()
        migratedStore().use { store ->
            store.passed("c1", "TIER_2", "TIER_2")
            run(store, network(draft(secondaryRole = "TURNING_POINT")))
            assertEquals(listOf("ESCALATION", null), roles(store))
        }
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            run(store, network(draft(secondaryRole = "TURNING_POINT")))
            assertEquals(listOf("ESCALATION", "TURNING_POINT"), roles(store))
        }
    }

    // ── §9.3 step 4, PIP-07 (U-13): a story is re-written when the act arrives ─────────────────────────

    private val yesterday = now.minus(Duration.ofHours(24))
    private val leadHeadline = "Estonia to vote on pay transparency law on Thursday"

    /**
     * A story as production held them when the gate moved (U-12): written a day ago under the first gate, from a
     * cluster of three Tier 2 outlets that reported a vote was coming. It rests on no act, because the first gate
     * asked for none. Returns its id.
     */
    private fun Store.leadUpStory(cluster: String = "lead"): String {
        val specOne = definition("spec-1.0")
        insertCluster(cluster, ago(3000), ago(1500))
        for (i in 0..2) {
            val a = "$cluster-a$i"
            insertArticle(a, "Estonia to vote on pay transparency law", "lead$i.example", ago(3000L - i))
            execute("UPDATE source_article SET tier = 'TIER_2' WHERE id = ?", a)
            insertMember(cluster, a, if (i == 0) "SEED" else "SIMILAR", ago(2990))
        }
        execute(
            "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                "VALUES (?, ?, 3, 1, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, ?, 'm:free')",
            cluster, ago(2900), GateJob.prompt(specOne).name,
        )
        val lead = StoryJob.read(
            Json.parseToJsonElement(draft(role = "FORESHADOWING", crawl = "FORESHADOWING: Estonia to vote on pay transparency law", headline = leadHeadline)).jsonObject,
            context(candidates = emptySet()),
        ).value
        StoryJob.save(this, specOne, cluster, StoryJob.members(this, cluster), lead, unconfirmed = false, big = true, limited = false, model = "m:free", now = yesterday, promptName = StoryJob.PROMPT.name)
        return StoryJob.storyId(cluster)
    }

    private fun sources(store: Store) = store.query("SELECT source_article_id, is_independent FROM story_source ORDER BY 1") { it.getString(1) to it.getInt(2) }

    @Test
    fun aStoryWrittenBeforeTheActIsRewrittenFromTheReportsOfTheAct() {
        migratedStore().use { store ->
            val story = store.leadUpStory()
            assertEquals("the first gate asked for no act, so the story rests on none", 0L, store.long("SELECT COUNT(*) FROM story_act"))
            assertTrue("nothing has been reported since", StoryRewrite.due(store, config, now).isEmpty())
            // The act is reported: a new cluster, which the gate now deployed passes and which joins the story.
            store.passed("act", "TIER_1", "TIER_2")
            StoryAttach.attach(store, "act", story, now)
            assertEquals("attached, the story still says the vote is to come", leadHeadline, store.string("SELECT headline FROM story"))
            assertEquals(listOf(story), StoryRewrite.due(store, config, now).map { it.storyId })
            val net = network(draft())
            val record = run(store, net)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(listOf(1L, 1L, 1L), listOf(record.counts["rewrites_due"], record.counts["rewritten"], record.counts["requests"]))
            // The same story, re-written. Its id, storyline and first publication stand; the text, the role and the
            // date are the act's. Version 1 was written, 2 took the cluster in, 3 is the re-write.
            assertEquals(
                listOf(
                    story, "Estonia passes pay transparency law for large employers", "ESCALATION",
                    "ESCALATION: Estonia approves pay transparency law, 68 votes to 21", "sl-pay-transparency-laws",
                    Utc.format(yesterday), ago(170), "3", StoryJob.prompt(config).name, "0",
                ),
                store.query(
                    "SELECT id, headline, primary_role, crawl, storyline_id, published_at, first_reported_at, version, prompt, unconfirmed FROM story",
                ) { r -> (1..10).map { r.getString(it) } }.single(),
            )
            // Its sources are the reports of the act. The outlets that reported only that a vote was coming no longer count.
            assertEquals(listOf("act-a0" to 1, "act-a1" to 1), sources(store))
            // And only the reports of the act were fetched for it.
            assertEquals(listOf("act-a0", "act-a1"), store.query("SELECT article_id FROM source_fetch ORDER BY 1") { it.getString(1) })
            // What it replaced is kept, text and sources.
            val kept = store.query("SELECT version, reason, story, sources FROM story_revision WHERE story_id = ?", story) { r ->
                Triple(r.getInt(1), r.getString(2), Json.parseToJsonElement(r.getString(3)).jsonObject to Json.parseToJsonElement(r.getString(4)).jsonArray)
            }.single()
            assertEquals(2 to StoryRewrite.REASON, kept.first to kept.second)
            assertEquals(listOf(leadHeadline, "FORESHADOWING", "prompt.story.v1"), listOf("headline", "primary_role", "prompt").map { kept.third.first[it]!!.jsonPrimitive.content })
            assertEquals(
                listOf("act-a0", "act-a1", "lead-a0", "lead-a1", "lead-a2"),
                kept.third.second.map { it.jsonObject["article_id"]!!.jsonPrimitive.content },
            )
            // DAT-05: the role changed, so a tag event says so, with the reports of the act as its evidence. The
            // magnitude and the system did not change, and have none.
            assertEquals(
                listOf(listOf("primary_role", "FORESHADOWING", "ESCALATION", StoryRewrite.REASON, "[\"act-a0\",\"act-a1\"]", "ENGINE")),
                store.query("SELECT field, old_value, new_value, reason, evidence, actor FROM tag_event WHERE story_id = ? ORDER BY id", story) { r -> (1..6).map { r.getString(it) } },
            )
            // It rests on the act now, so it is re-written once: nothing is due, and a later run asks for nothing.
            assertEquals("act", store.string("SELECT cluster_id FROM story_act WHERE story_id = ?", story))
            assertTrue(StoryRewrite.due(store, config, now).isEmpty())
            assertEquals(JobStatus.SKIPPED, run(store, net).status)
            assertEquals(1, net.calls.count { it.url == ModelClient.CHAT_URL })
            // A later report of the act attaches as a source, as to any story.
            store.passed("later", "TIER_2")
            store.execute("UPDATE source_article SET outlet_domain = 'third.example' WHERE id = 'later-a0'")
            StoryAttach.attach(store, "later", story, now)
            assertEquals(listOf("act-a0" to 1, "act-a1" to 1, "later-a0" to 1), sources(store))
            assertTrue(StoryRewrite.due(store, config, now).isEmpty())
        }
    }

    // The reports of the act are what the story has not read: what joined after it was written. Independence is
    // counted among them alone, across the story's clusters, so two clusters do not make one outlet two sources.
    @Test
    fun theReportsOfTheActAreWhatJoinedAfterTheStoryWasWritten() {
        migratedStore().use { store ->
            val story = store.leadUpStory()
            store.passed("act", "TIER_2", "TIER_2")
            // One article of that cluster had joined before the story was written, so the story had it to read.
            store.execute("UPDATE cluster_member SET joined_at = ? WHERE source_article_id = 'act-a1'", ago(2000))
            // A second cluster reports the act too. Its first article is from the outlet the first cluster already gave.
            store.passed("act2", "TIER_2", "TIER_2")
            assertEquals(
                listOf("act-a0" to true, "act2-a0" to false, "act2-a1" to true),
                StoryRewrite.reports(store, story, listOf("act", "act2")).map { it.member.articleId to it.member.independent },
            )
            // The cluster with most of the reports is the one whose gate verdict classes the re-write.
            assertEquals("act2", StoryRewrite.mainCluster(store, listOf("act", "act2"), StoryRewrite.reports(store, story, listOf("act", "act2"))))
        }
    }

    // §9.4 holds for a re-write as for a new story. A single Tier 3 report of the act re-writes nothing and asks no
    // model; two Tier 3 outlets re-write it marked unconfirmed, whatever the story's earlier sources were.
    @Test
    fun aSingleTierThreeReportOfTheActRewritesNothing() {
        migratedStore().use { store ->
            val story = store.leadUpStory()
            store.passed("act", "TIER_3")
            StoryAttach.attach(store, "act", story, now)
            val net = network(draft())
            val record = run(store, net)
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(listOf(1L, null, 0L), listOf(record.counts["rewrites_due"], record.counts["rewritten"], record.counts["requests"]))
            assertEquals(0, net.calls.size)
            assertEquals(listOf(leadHeadline, "0"), store.query("SELECT headline, (SELECT COUNT(*) FROM story_revision) FROM story") { listOf(it.getString(1), it.getString(2)) }.single())
            // A second outlet reports the act.
            store.insertArticle("act-b", "Estonia approves pay transparency law", "second.example", ago(20))
            store.execute("UPDATE source_article SET tier = 'TIER_3' WHERE id = 'act-b'")
            store.insertMember("act", "act-b", "SIMILAR", ago(20))
            assertEquals(1L, run(store, net).counts["rewritten"])
            assertEquals(listOf("Estonia passes pay transparency law for large employers", "1"), store.query("SELECT headline, unconfirmed FROM story") { listOf(it.getString(1), it.getString(2)) }.single())
        }
    }

    // A re-write the checks refuse twice leaves the story exactly as it was. It is tried at three runs, and then
    // rests until the reports of the act have doubled: one more report is not a reason to ask again.
    @Test
    fun aRefusedRewriteLeavesTheStoryAndIsTriedThreeTimes() {
        migratedStore().use { store ->
            val story = store.leadUpStory()
            store.passed("act", "TIER_1", "TIER_2")
            StoryAttach.attach(store, "act", story, now)
            val before = store.query("SELECT headline, summary, version, first_reported_at FROM story") { r -> (1..4).map { r.getString(it) } }.single()
            val net = network(draft(deck = "Companies with more than 300 employees must publish their gender pay gap."))
            for (n in 1..3) {
                val record = run(store, net)
                assertEquals(listOf(1L, 2L, null), listOf(record.counts["rewrites_refused"], record.counts["requests"], record.counts["rewritten"]))
                assertEquals(n.toLong() to 2L, store.query("SELECT tries, reports FROM story_try WHERE story_id = ?", story) { it.getLong(1) to it.getLong(2) }.single())
            }
            assertTrue(store.string("SELECT reason FROM story_try")!!.contains("300"))
            assertEquals(before, store.query("SELECT headline, summary, version, first_reported_at FROM story") { r -> (1..4).map { r.getString(it) } }.single())
            assertEquals(listOf(0L, 0L, 0L), listOf("story_revision", "tag_event", "story_act").map { store.long("SELECT COUNT(*) FROM $it") })
            assertEquals(5L, store.long("SELECT COUNT(*) FROM story_source"))
            assertTrue("three tries and no fourth", StoryRewrite.due(store, config, now).isEmpty())
            assertEquals(JobStatus.SKIPPED, run(store, net).status)
            assertEquals(6, net.calls.count { it.url == ModelClient.CHAT_URL })
            // One further report of the act is not a reason to try again. Twice the reports are.
            store.insertArticle("act-more", "Estonia approves pay transparency law", "more.example", ago(10))
            store.insertMember("act", "act-more", "SIMILAR", ago(10))
            assertTrue("three reports where two were refused", StoryRewrite.due(store, config, now).isEmpty())
            store.insertArticle("act-more2", "Estonia approves pay transparency law", "more2.example", ago(9))
            store.insertMember("act", "act-more2", "SIMILAR", ago(9))
            assertEquals(listOf(story), StoryRewrite.due(store, config, now).map { it.storyId })
        }
    }

    // A story the deployed gate's own pass produced rests on the act from the start. And where the deployed gate
    // does not require the act, a lead-up is a story in its own right and nothing is re-written.
    @Test
    fun onlyAStoryWrittenBeforeAGateThatRequiresTheActIsDue() {
        migratedStore().use { store ->
            store.passed("c0", "TIER_1")
            assertEquals(1L, run(store, network(draft())).counts["written"])
            assertEquals("c0", store.string("SELECT cluster_id FROM story_act"))
            store.passed("c1", "TIER_2", "TIER_2")
            StoryAttach.attach(store, "c1", StoryJob.storyId("c0"), now)
            assertTrue(StoryRewrite.due(store, config, now).isEmpty())
            // Not even when that cluster's reports joined after the story was written, which is what would make a
            // story of an earlier gate due: this one rests on the act already.
            val later = now.plus(Duration.ofHours(1))
            store.execute("UPDATE cluster_member SET joined_at = ? WHERE cluster_id = 'c1'", later.toString())
            assertEquals(2, StoryRewrite.reports(store, StoryJob.storyId("c0"), listOf("c1")).size)
            assertTrue(StoryRewrite.due(store, config, later.plus(Duration.ofHours(1))).isEmpty())
        }
        migratedStore().use { store ->
            val story = store.leadUpStory()
            store.passed("act", "TIER_1", "TIER_2")
            StoryAttach.attach(store, "act", story, now)
            assertEquals(listOf(GateJob.PROMPT_V3.name, GateJob.PROMPT_V4.name, GateJob.PROMPT_V5.name, GateJob.PROMPT_V6.name), StoryRewrite.actPrompts())
            assertTrue(StoryRewrite.due(store, definition("spec-1.0"), now).isEmpty())
            assertTrue(StoryRewrite.due(store, definition("u10"), now).isEmpty())
            assertEquals(listOf(story), StoryRewrite.due(store, config, now).map { it.storyId })
            // A cluster of the story that only an earlier gate passed is no report of the act.
            store.execute("UPDATE gate_verdict SET prompt = ? WHERE cluster_id = 'act'", GateJob.PROMPT.name)
            assertTrue(StoryRewrite.due(store, config, now).isEmpty())
        }
    }

    // U-13 (DEV-20): the lead-up's reports stay the lead-up's through a merge, whichever cluster survives. Until then
    // the mark was one time per cluster. A merge deleted it with the absorbed cluster's verdicts, and where it
    // survived it could not tell a report of the act that had arrived before the gate read the lead-up.
    @Test
    fun throughAMergeTheLeadUpsReportsDoNotCorroborateTheAct() {
        fun Store.verdict(cluster: String, at: String, members: Int, passed: Boolean) = execute(
            "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                "VALUES (?, ?, ?, ?, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, '${GateJob.prompt(config).name}', 'm:free')",
            cluster, at, members, passed,
        )
        /** [act]: the outlets and tiers that report the vote, in a cluster of their own. */
        fun merged(store: Store, outcomeFirst: Boolean, act: List<Pair<String, String>>): String {
            // The lead-up: three Tier 2 outlets report that a vote is coming, and the gate calls the cluster "not yet".
            store.insertCluster("lead", ago(if (outcomeFirst) 2000 else 3000), ago(1500))
            for (i in 0..2) {
                store.insertArticle("lead-a$i", "Estonia to vote on pay transparency law", "lead$i.example", ago(1900L - i))
                store.execute("UPDATE source_article SET tier = 'TIER_2' WHERE id = ?", "lead-a$i")
                store.insertMember("lead", "lead-a$i", if (i == 0) "SEED" else "SIMILAR", ago(1890))
                store.execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) VALUES (?, ?, 'GATE')", "lead-a$i", ago(1440))
            }
            store.verdict("lead", ago(1440), 3, passed = false)
            store.execute("INSERT INTO gate_not_yet (verdict_id) VALUES (last_insert_rowid())")
            // The outcome: reports of the vote, in a cluster of their own, which arrived before the gate read the lead-up.
            store.insertCluster("act", ago(if (outcomeFirst) 3000 else 2000), ago(1500))
            act.forEachIndexed { i, (outlet, tier) ->
                store.insertArticle("act-a$i", "Estonia approves pay transparency law", outlet, ago(1500L - i))
                store.execute("UPDATE source_article SET tier = ? WHERE id = ?", tier, "act-a$i")
                store.insertMember("act", "act-a$i", if (i == 0) "SEED" else "SIMILAR", ago(1500L - i))
            }
            // The judge calls them one event, and the older cluster survives. Then the gate reads the merged cluster and passes it.
            val merge = ClusterMerge.merge(store, "lead", "act", 0.7, now.minus(Duration.ofMinutes(120)), ClusterRules(), ClusterMerge.PROMPT.name, "m:free", "One event.")!!
            assertEquals(if (outcomeFirst) "act" else "lead", merge.survivor)
            store.verdict(merge.survivor, ago(30), 3 + act.size, passed = true)
            // As the gate job leaves it on staging: each report read by itself as well (DEV-55).
            store.readAlone(merge.survivor, ago(30))
            return merge.survivor
        }
        for (outcomeFirst in listOf(true, false)) {
            // One Tier 3 report of the act is held (§9.4), though three Tier 2 outlets had reported that it was coming.
            modelCalls = 0
            migratedStore().use { store ->
                val cluster = merged(store, outcomeFirst, listOf("wire.example" to "TIER_3"))
                assertTrue(StoryJob.actOnly(store, cluster))
                assertEquals(listOf("act-a0"), StoryJob.members(store, cluster).map { it.articleId })
                val record = run(store, network(draft()))
                assertEquals(record.error, JobStatus.OK, record.status)
                assertEquals("outcome first: $outcomeFirst", listOf(1L, 0L), listOf(record.counts["corroboration_holds"], record.counts["written"]))
            }
            // With sources of its own the act is written from them alone: dated from them, read from them, resting on them.
            modelCalls = 0
            migratedStore().use { store ->
                merged(store, outcomeFirst, listOf("wire.example" to "TIER_1", "lead1.example" to "TIER_2"))
                val record = run(store, network(draft()))
                assertEquals(record.error, JobStatus.OK, record.status)
                assertEquals("outcome first: $outcomeFirst", 1L, record.counts["written"])
                assertEquals(listOf("act-a0" to 1, "act-a1" to 1), sources(store))
                assertEquals(ago(1500), store.string("SELECT first_reported_at FROM story"))
                assertEquals(listOf("act-a0", "act-a1"), store.query("SELECT article_id FROM source_fetch ORDER BY 1") { it.getString(1) })
            }
        }
    }

    // A re-write rests on what the story has not read, without what the gate has recorded as reports of a lead-up
    // (DEV-20). Where a cluster has nothing else unread, those stand, as a cluster with no other article does.
    @Test
    fun aRewriteLeavesOutTheReportsOfALeadUp() {
        migratedStore().use { store ->
            val story = store.leadUpStory()
            store.passed("act", "TIER_2", "TIER_2", "TIER_2")
            // The gate had first read this cluster as "not yet", when it held its first article.
            store.execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) VALUES ('act-a0', ?, 'GATE')", ago(100))
            assertEquals(listOf("act-a1", "act-a2"), StoryRewrite.reports(store, story, listOf("act")).map { it.member.articleId }.sorted())
            for (a in listOf("act-a1", "act-a2")) store.execute("INSERT INTO lead_up_report (source_article_id, marked_at, source) VALUES (?, ?, 'GATE')", a, ago(100))
            assertEquals(3, StoryRewrite.reports(store, story, listOf("act")).size)
        }
    }

    // A re-written story is dated from the first report of the act. When that lies outside the ticker's window the
    // re-write would never be seen, so the story is left as it is.
    @Test
    fun anActOutsideTheTickersWindowRewritesNothing() {
        migratedStore().use { store ->
            val story = store.leadUpStory()
            store.passed("act", "TIER_1", "TIER_2")
            StoryAttach.attach(store, "act", story, now)
            assertEquals(1, StoryRewrite.due(store, config, now).size)
            val window = config.double("ticker", "window_hours").toLong()
            // The same reports, read four days on: the cluster's pass stands, and its first report is out of the window.
            val later = now.plus(Duration.ofHours(window + 24))
            assertTrue(StoryRewrite.due(store, config, later).isEmpty())
            // One report inside the window does not date the story: the first report does.
            store.insertArticle("act-late", "Estonia approves pay transparency law", "late.example", later.minus(Duration.ofHours(1)).toString())
            store.insertMember("act", "act-late", "SIMILAR", later.minus(Duration.ofHours(1)).toString())
            assertTrue(StoryRewrite.due(store, config, later).isEmpty())
        }
    }

    // A run re-writes two stories at most, those with the newest reports first, and takes up the rest at the next.
    @Test
    fun aRunRewritesTwoStoriesAtMost() {
        migratedStore().use { store ->
            val stories = listOf("l1", "l2", "l3").map { store.leadUpStory(it) }
            listOf("x1", "x2", "x3").forEachIndexed { i, act ->
                store.passed(act, "TIER_1", "TIER_2")
                // x3's reports are the newest, then x2's.
                store.execute("UPDATE source_article SET published_at = ? WHERE id LIKE ?", ago(100L - 10 * i), "$act-a%")
                StoryAttach.attach(store, act, stories[i], now)
            }
            assertEquals(listOf(stories[2], stories[1], stories[0]), StoryRewrite.due(store, config, now).map { it.storyId })
            val net = network(draft())
            val first = run(store, net)
            assertEquals(listOf(3L, 2L), listOf(first.counts["rewrites_due"], first.counts["rewritten"]))
            assertEquals(listOf(stories[0]), StoryRewrite.due(store, config, now).map { it.storyId })
            assertEquals(listOf(1L, 1L), run(store, net).let { listOf(it.counts["rewrites_due"], it.counts["rewritten"]) })
            assertEquals(3L, store.long("SELECT COUNT(*) FROM story_act"))
        }
    }

    // ── DEV-19 (U-13): a fault of form does not lose a story ───────────────────────────────────────────

    // On §14.13's retry a fault in a part §9.7 calls optional costs the part, not the story. A first draft is
    // refused with the fault listed, so that the retry can mend it.
    @Test
    fun onTheRetryAFaultyQuoteOrCoverLineIsDroppedAndTheStoryPublishes() {
        val long = buildJsonObject {
            put("text", "The law requires companies with more than 250 employees to publish the gap between what they pay men and women")
            put("speaker", "the text of the law"); put("outlet", "wire.example"); put("source_index", 1)
        }
        val d = draft(quote = long, cover = "Pay gaps at big companies now go public")
        val first = errors(d)
        assertEquals(listOf("cover_line is over 6 words.", "quote is over 14 words."), first)
        val retry = StoryJob.read(Json.parseToJsonElement(d).jsonObject, context(), dropOptional = true)
        assertTrue(retry.errors.toString(), retry.passed)
        assertEquals(listOf(null, null), listOf(retry.value.quote, retry.value.coverLine))
        // Sound ones are kept on the retry.
        val real = buildJsonObject { put("text", "the rules add costs"); put("speaker", "Employers groups"); put("outlet", "wire.example"); put("source_index", 1) }
        val kept = StoryJob.read(Json.parseToJsonElement(draft(quote = real)).jsonObject, context(), dropOptional = true).value
        assertEquals("the rules add costs" to "Pay gaps go public", kept.quote!!["text"]!!.jsonPrimitive.content to kept.coverLine)
        // A sensitive story has neither (§18.1): on the retry both go, and the story stands.
        val sensitive = StoryJob.read(Json.parseToJsonElement(draft(sensitive = true, quote = real)).jsonObject, context(), dropOptional = true)
        assertTrue(sensitive.errors.toString(), sensitive.passed)
        assertEquals(listOf(null, null), listOf(sensitive.value.quote, sensitive.value.coverLine))
        // A fault of fact is refused on the retry as on the first draft: nothing but an optional part is dropped.
        val fact = draft(quote = long, deck = "Companies with more than 300 employees must publish their gender pay gap.")
        assertTrue(StoryJob.read(Json.parseToJsonElement(fact).jsonObject, context(), dropOptional = true).errors.single().contains("300"))
        // End to end: the model sends the same faulty draft twice, and the story is written without the two parts.
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val record = run(store, network(d))
            assertEquals(record.error, JobStatus.OK, record.status)
            assertEquals(listOf(1L, 2L, 0L), listOf(record.counts["written"], record.counts["requests"], record.counts["held"]))
            assertEquals(listOf(null, null), store.query("SELECT quote, cover_line FROM story") { listOf(it.getString(1), it.getString(2)) }.single())
        }
    }

    // A draft the model could not finish: it thought through the whole budget, which was already the most a request
    // may have, and returned nothing. That is no fault of the cluster's. It is asked once more to think less, and
    // when that ends the same way the cluster is tried again at the next runs like one refused for form alone,
    // where a hold for a fault of fact waits for the cluster to grow. On 2026-12-17 production's main model gave no answer and its stand-in ran out
    // of room: every new event would have been held for it.
    @Test
    fun aDraftTheModelCouldNotFinishIsTriedAgainAtLaterRuns() {
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = FakeTransport { call ->
                when {
                    call.url.endsWith("/robots.txt") -> HttpAnswer(404)
                    call.url == ModelClient.CHAT_URL -> json(200, buildJsonObject {
                        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", "") }); put("finish_reason", "length") }) })
                    }.toString())
                    call.url.contains("wire.example") -> page(text)
                    else -> HttpAnswer(404)
                }
            }
            val first = run(store, net)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals("counts ${first.counts}", listOf(1L, 2L, 0L), listOf(first.counts["held"], first.counts["requests"], first.counts["written"]))
            val asked = net.calls.filter { it.url == ModelClient.CHAT_URL }.map { Json.parseToJsonElement(String(it.body!!)).jsonObject }
                .map { it["max_tokens"]!!.jsonPrimitive.content.toInt() to it["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content }
            // The owner's file gives a request three times the prompt's 8,000 and a retry up to 32,000 (DEV-42), so
            // the retry gets room and thinks as before. Where no more room can be given, it is asked to think less:
            // ModelClientTest.whereTheProfileRaisesTheCeilingACutOffAnswerGetsTheRoom.
            assertEquals("the writer thinks at medium effort, and the retry gets the room", listOf(24_000 to "medium", 32_000 to "medium"), asked)
            val reason = store.string("SELECT reason FROM review_task WHERE status = 'OPEN'")!!
            assertTrue(reason, reason.startsWith(ModelClient.CUT_OFF))
            assertEquals(1L, store.long("SELECT COUNT(*) FROM review_form f JOIN review_task t ON t.id = f.task_id WHERE t.status = 'OPEN' AND t.kind = 'HOLD'"))
            assertEquals("it has not grown, and it waits again", listOf("c1"), StoryJob.waiting(store, config, now))
        }
    }

    // A draft refused twice for form alone is held, as §14.13 says, and tried again at the next three runs without
    // waiting for its cluster to grow. A hold for any other fault waits for the cluster to grow, as before.
    @Test
    fun aDraftRefusedForFormAloneIsTriedAgainAtLaterRuns() {
        val long = draft(crawl = "ESCALATION: Estonia approves a pay transparency law for large employers by 68 votes to 21 on Thursday")
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = network(long)
            val first = run(store, net)
            assertEquals(listOf(1L, 2L), listOf(first.counts["held"], first.counts["requests"]))
            assertEquals("Refused twice: crawl is 101 characters; the limit is 90. Cut it to 81 or fewer, counting its role label.", store.string("SELECT reason FROM review_task WHERE status = 'OPEN'"))
            assertEquals(1L, store.long("SELECT COUNT(*) FROM review_form f JOIN review_task t ON t.id = f.task_id WHERE t.status = 'OPEN' AND t.kind = 'HOLD'"))
            assertEquals("it has not grown, and it waits again", listOf("c1"), StoryJob.waiting(store, config, now))
            repeat(StoryJob.FORM_RETRIES) { run(store, net) }
            assertEquals(4L, store.long("SELECT COUNT(*) FROM review_form"))
            assertEquals(listOf(1L, 3L), listOf("OPEN", "RESOLVED").map { store.long("SELECT COUNT(*) FROM review_task WHERE status = ?", it) })
            assertTrue("three more tries and no fourth", StoryJob.waiting(store, config, now).isEmpty())
            assertEquals(JobStatus.SKIPPED, run(store, net).status)
            assertEquals(8, net.calls.count { it.url == ModelClient.CHAT_URL })
        }
        // A sound draft at a later run is written, and the hold is resolved.
        modelCalls = 0
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = network(long, long, draft())
            assertEquals(1L, run(store, net).counts["held"])
            assertEquals(1L, run(store, net).counts["written"])
            assertEquals(listOf(1L, 0L), listOf(store.long("SELECT COUNT(*) FROM story"), store.long("SELECT COUNT(*) FROM review_task WHERE status = 'OPEN'")))
        }
        // A later refusal for a fault of fact ends the retries: the hold that is open is no longer one of form.
        modelCalls = 0
        migratedStore().use { store ->
            store.passed("c1", "TIER_1", "TIER_2")
            val net = network(long, long, draft(deck = "Companies with more than 300 employees must publish their gender pay gap."))
            assertEquals(1L, run(store, net).counts["held"])
            assertEquals(listOf("c1"), StoryJob.waiting(store, config, now))
            assertEquals(1L, run(store, net).counts["held"])
            assertEquals(1L, store.long("SELECT COUNT(*) FROM review_form"))
            assertTrue(StoryJob.waiting(store, config, now).isEmpty())
        }
        // A fault of fact is not a fault of form, alone or beside one: the hold waits for the cluster to grow.
        for (bad in listOf(
            draft(deck = "Companies with more than 300 employees must publish their gender pay gap."),
            draft(crawl = "ESCALATION: Estonia approves a pay transparency law for large employers by 68 votes to 21 on Thursday", deck = "Companies with more than 300 employees must publish their gender pay gap."),
        )) {
            modelCalls = 0
            migratedStore().use { store ->
                store.passed("c1", "TIER_1", "TIER_2")
                assertEquals(1L, run(store, network(bad)).counts["held"])
                assertEquals(0L, store.long("SELECT COUNT(*) FROM review_form"))
                assertTrue(StoryJob.waiting(store, config, now).isEmpty())
            }
        }
    }
}

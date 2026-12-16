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
    ): String = buildJsonObject {
        put("classification", buildJsonObject {
            put("primary_role", role); put("secondary_role", secondaryRole); put("role_reason", "It widens an existing trend.")
            put("follows_from_story_id", follows); put("primary_system", "LABOR_ECONOMY")
            put("secondary_systems", buildJsonArray { add("RIGHTS_SOCIETY") })
            put("breadth", levels.first); put("depth", levels.second); put("durability", levels.third)
            put("velocity", "MONTHS"); put("magnitude_reason", "A national law covering large employers.")
            put("storyline", storyline)
            put("places", buildJsonArray { add(buildJsonObject { put("country", "EE"); put("subdivision", null as String?); put("city", null as String?) }) })
            put("sectors", buildJsonArray { add("government-public-service") })
            put("affected_groups", buildJsonArray { add(buildJsonObject { put("group", "workers-public-sector"); put("effect_summary", "Pay gaps become public."); put("source_index", 1) }) })
            put("players", buildJsonArray { add(buildJsonObject { put("name", "Estonian labour ministry"); put("kind", "AGENCY"); put("role_in_story", "estimated the companies covered") }) })
            put("sensitive", buildJsonObject {
                put("death_or_violence", sensitive); put("disaster_casualties", false); put("health_of_individuals", false)
                put("minors_involved", false); put("election_candidates", false)
            })
            put("confidence", "HIGH")
        })
        put("text", buildJsonObject {
            put("headline", "Estonia passes pay transparency law for large employers"); put("deck", deck); put("summary", summary)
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
    }

    /**
     * A cluster the gate rejected a day ago, when it held three outlets' reports that a vote was coming, and
     * passed half an hour ago, after the [act] reports joined it: each an article id, its outlet and its tier.
     * [mark] says whether that first rejection was "not yet" (U-11).
     */
    private fun Store.rejectedThenPassed(id: String, leadTier: String, act: List<Triple<String, String, String>>, mark: Boolean = true) {
        fun verdict(at: String, members: Int, passed: Boolean) = execute(
            "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                "VALUES (?, ?, ?, ?, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, 'prompt.gate.v3', 'm:free')",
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
        if (mark) execute("INSERT INTO gate_not_yet (verdict_id) VALUES (last_insert_rowid())")
        act.forEachIndexed { i, (a, outlet, tier) ->
            insertArticle(a, "Estonia approves pay transparency law", outlet, ago(60L - i))
            execute("UPDATE source_article SET tier = ? WHERE id = ?", tier, a)
            // As the clusterer left it: an article from an outlet the cluster already holds is not a new source.
            insertMember(id, a, "SIMILAR", ago(55L - i), independent = !outlet.startsWith("lead"))
        }
        verdict(ago(30), 3 + act.size, passed = true)
    }

    private fun job(net: Transport, k: String? = key) = StoryJob(net, k, {}) { Fetcher(net, "world-state-engine/1", 6000) }
    private fun run(store: Store, net: Transport, k: String? = key) = JobRunner(store, config, clock, null).run(StoryJob.NAME, StoryJob.TIMEOUT, job(net, k))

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
            assertNull(StoryJob.actSince(store, "c1"))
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

    @Test
    fun ungroundedNumbersNamesAndForbiddenWordsAreRefused() {
        assertTrue(errors(draft(deck = "Companies with more than 300 employees must publish their pay gap.")).any { "300" in it && "not in SOURCES" in it })
        assertTrue(errors(draft(summary = summary.replace("Estonia stood", "Latvia stood"))).any { "latvia" in it })
        assertTrue(errors(draft(deck = "A historic law makes companies with more than 250 employees publish their pay gap.")).any { "\"historic\"" in it })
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
                listOf("FORESHADOWING", "prompt.story.v2"),
                store.query("SELECT primary_role, prompt FROM story") { listOf(it.getString(1), it.getString(2)) }.single(),
            )
            val user = userText(net)
            // What was asked, and not only what was recorded: the request carries the role rule, and the gate's kind
            // alone. The gate's reason is no source, so it is not passed on.
            assertTrue(user.contains(StoryJob.GATE_RULE))
            val gate = Json.parseToJsonElement(user.substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject["GATE"]!!.jsonObject
            assertEquals(mapOf("kind" to "FIRST_OR_PILOT"), gate.mapValues { it.value.jsonPrimitive.content })
            assertEquals(listOf("prompt.story.v2"), store.query("SELECT DISTINCT prompt FROM model_call") { it.getString(1) })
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
            val record = JobRunner(store, specOne, clock, null).run(StoryJob.NAME, StoryJob.TIMEOUT, job(net))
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
}

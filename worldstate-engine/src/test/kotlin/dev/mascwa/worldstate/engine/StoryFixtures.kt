package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant

/**
 * The fixtures of [StoryRewriteTest] and [LeadUpGuardTest]: a writer's draft that passes every check, a fake
 * network, a passed cluster and a story written before the act. They are the fixtures of [StoriesTest], which
 * keeps its own copies: these two classes hold the tests the review of 17 Dec 2026 wrote to break the re-write
 * and the lead-up guard (DEV-19, DEV-20), and each of their tests states the property a rule asks for.
 */
open class StoryFixtures {

    protected val now: Instant = Instant.parse("2026-12-13T12:00:00Z")
    protected val clock = MutableClock(now)
    protected val key = listOf("sk", "or", "v1", "00aa11bb22cc33dd".repeat(4)).joinToString("-")
    protected val config = ConfigLoader.load("staging")
    protected val yesterday: Instant = now.minus(Duration.ofHours(24))
    protected val leadHeadline = "Estonia to vote on pay transparency law on Thursday"

    protected val text = "Lawmakers in Estonia approved a pay transparency law on Thursday by 68 votes to 21. " +
        "The law requires companies with more than 250 employees to publish the gap between what they pay men and women. " +
        "The labour ministry said about 1,400 companies are covered and that the first reports are due in March 2027. " +
        "Employers groups said the rules add costs, while unions welcomed the vote. " +
        "The ministry estimates that the gender pay gap in Estonia stood at 17 percent last year, among the widest in the European Union. " +
        "Companies that fail to report face fines of up to 20,000 euros, according to the text of the law. " +
        "The measure follows a directive adopted by the European Union in 2023, which member states must apply by June 2026. " +
        "Several other countries are preparing similar laws, the ministry said."

    protected val summary = "Lawmakers in Estonia approved a pay transparency law on Thursday by 68 votes to 21. " +
        "The law requires companies with more than 250 employees to publish the gap between what they pay men and women. " +
        "The labour ministry said about 1,400 companies are covered and that the first reports are due in March 2027. " +
        "The ministry estimates that the gender pay gap in Estonia stood at 17 percent last year, among the widest in the European Union. " +
        "Companies that fail to report face fines of up to 20,000 euros, according to the text of the law. " +
        "The measure follows a directive adopted by the European Union in 2023, which member states must apply by June 2026. " +
        "Employers groups said the rules add costs, while unions welcomed the vote."

    protected val badDeck = "Companies with more than 300 employees must publish their gender pay gap."
    protected val longCrawl = "ESCALATION: Estonia approves a pay transparency law for large employers by 68 votes to 21 on Thursday"

    protected fun draft(
        role: String = "ESCALATION",
        crawl: String = "ESCALATION: Estonia approves pay transparency law, 68 votes to 21",
        deck: String = "Companies with more than 250 employees must publish their gender pay gap, starting in March 2027.",
        cover: String? = "Pay gaps go public",
        quote: JsonObject? = null,
        headline: String = "Estonia passes pay transparency law for large employers",
        media: JsonObject? = media(),
        underway: JsonObject? = underway(),
        storyline: String? = null,
    ): String = buildJsonObject {
        put("classification", buildJsonObject {
            if (underway != null) put("underway", underway)
            put("primary_role", role); put("secondary_role", null as String?); put("role_reason", "It widens an existing trend.")
            put("follows_from_story_id", null as String?); put("primary_system", "LABOR_ECONOMY")
            put("secondary_systems", buildJsonArray { add("RIGHTS_SOCIETY") })
            put("breadth", 2); put("depth", 1); put("durability", 2)
            put("velocity", "MONTHS"); put("magnitude_reason", "A national law covering large employers.")
            put("storyline", buildJsonObject {
                put("existing_id", storyline)
                put("new_title", if (storyline == null) "Pay transparency laws" else null); put("new_definition", if (storyline == null) "Laws that make employers publish what they pay." else null)
            })
            put("places", buildJsonArray { add(buildJsonObject { put("country", "EE"); put("subdivision", null as String?); put("city", null as String?) }) })
            put("sectors", buildJsonArray { add("government-public-service") })
            put("affected_groups", buildJsonArray { add(buildJsonObject { put("group", "workers-public-sector"); put("effect_summary", "Pay gaps become public."); put("source_index", 1) }) })
            put("players", buildJsonArray { add(buildJsonObject { put("name", "Estonian labour ministry"); put("kind", "AGENCY"); put("role_in_story", "estimated the companies covered") }) })
            put("sensitive", buildJsonObject {
                put("death_or_violence", false); put("disaster_casualties", false); put("health_of_individuals", false)
                put("minors_involved", false); put("election_candidates", false)
            })
            if (media != null) put("media_evidence", media)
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

    /**
     * What a draft says of U-33's question (the eighth story prompt): by default that what it reports was not
     * already going on. With [shownBy], that it was, and what shows it.
     */
    protected fun underway(shownBy: String? = null): JsonObject = buildJsonObject { put("already", shownBy != null); put("shown_by", shownBy) }

    /**
     * What a draft says of media of uncertain origin (§18.3, the fourth story prompt): by default that the story
     * rests on none. With [source], that SOURCE is named as having verified it, in [words].
     */
    protected fun media(central: Boolean = false, source: Int? = null, words: String? = null): JsonObject = buildJsonObject {
        put("central", central)
        if (source == null) put("verified", null as String?) else put("verified", buildJsonObject { put("source_index", source); put("words", words) })
    }

    protected fun completion(content: String) = json(200, buildJsonObject {
        put("choices", buildJsonArray { add(buildJsonObject { put("message", buildJsonObject { put("content", content) }) }) })
    }.toString())

    protected fun page(body: String) = HttpAnswer(200, mapOf("Content-Type" to listOf("text/html")), "<html><body><article><p>$body</p></article></body></html>".toByteArray())

    protected var modelCalls = 0

    /** The article pages, robots.txt (absent), and the model, which answers with [drafts] in turn. */
    protected fun network(vararg drafts: String) = FakeTransport { call ->
        when {
            call.url.endsWith("/robots.txt") -> HttpAnswer(404)
            call.url == ModelClient.CHAT_URL -> completion(drafts[(drafts.size - 1).coerceAtMost(modelCalls++)])
            call.url.contains("wire.example") -> page(text)
            else -> HttpAnswer(404)
        }
    }

    protected fun asked(net: FakeTransport) = net.calls.count { it.url == ModelClient.CHAT_URL }

    protected fun ago(minutes: Long) = now.minus(Duration.ofMinutes(minutes)).toString()

    protected fun definition(name: String): EffectiveConfig {
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val p = JsonObject((staging["pipeline"] as? JsonObject).orEmpty() + ("gate_definition" to JsonPrimitive(name)))
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(staging + ("pipeline" to p)).toString()))
    }

    /** Staging's profile writing with another story prompt ("v4", "v3"). */
    protected fun writingWith(storyPrompt: String): EffectiveConfig {
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val p = JsonObject((staging["pipeline"] as? JsonObject).orEmpty() + ("story_prompt" to JsonPrimitive(storyPrompt)))
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(staging + ("pipeline" to p)).toString()))
    }

    /**
     * A cluster the deployed gate passed, with articles of the given tiers (the first from wire.example). With
     * [read], the gate has read each of its reports by itself as well and called none a lead-up (DEV-55), which is
     * what a story waits for where `pipeline.reports_read_alone` is on, as it is on staging.
     */
    protected fun Store.passed(id: String, vararg tiers: String, read: Boolean = true) {
        insertCluster(id, ago(180), ago(60))
        tiers.forEachIndexed { i, tier ->
            val a = "$id-a$i"
            insertArticle(a, "Estonia approves pay transparency law", if (i == 0) "wire.example" else "$id-outlet$i.example", ago(170L - i))
            execute("UPDATE source_article SET tier = ? WHERE id = ?", tier, a)
            insertMember(id, a, if (i == 0) "SEED" else "SIMILAR", ago(170L - i))
        }
        if (read) readAlone(id, ago(30), GateJob.prompt(config).name)
        execute(
            "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                "VALUES (?, ?, ?, 1, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, ?, 'm:free')",
            id, ago(30), tiers.size, GateJob.prompt(config).name,
        )
    }

    protected fun job(net: Transport) = StoryJob(net, key, {}) { Fetcher(net, "world-state-engine/1", 6000) }
    protected fun run(store: Store, net: Transport, config: EffectiveConfig = this.config) =
        JobRunner(store, config, clock, null).run(StoryJob.NAME, StoryJob.timeout(config), job(net))

    /** A story written a day ago under the first gate, from three Tier 2 outlets that reported a vote was coming. */
    protected fun Store.leadUpStory(cluster: String = "lead"): String {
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
        val context = StoryJob.Context(
            listOf(StorySource(1, "a1", "wire.example", "TIER_1", "2026-12-13T09:00:00Z", "Estonia approves pay transparency law", text)),
            emptySet(), emptySet(), false, config, listOf("Estonia approves pay transparency law", text), EntityExtractor.bundled(),
        )
        val lead = StoryJob.read(
            Json.parseToJsonElement(draft(role = "FORESHADOWING", crawl = "FORESHADOWING: Estonia to vote on pay transparency law", headline = leadHeadline)).jsonObject,
            context,
        ).value
        StoryJob.save(this, specOne, cluster, StoryJob.members(this, cluster), lead, unconfirmed = false, big = true, limited = false, model = "m:free", now = yesterday, promptName = StoryJob.PROMPT.name)
        return StoryJob.storyId(cluster)
    }

    protected fun sources(store: Store) = store.query("SELECT source_article_id, is_independent FROM story_source ORDER BY 1") { it.getString(1) to it.getInt(2) }

    /** Every column of every story, its sources, players and groups: what a re-write may touch. */
    protected fun whole(store: Store): List<String> = listOf("story", "story_source", "story_player", "story_group", "story_revision", "tag_event", "story_act", "story_try").map { table ->
        table + "=" + store.query("SELECT * FROM $table ORDER BY 1, 2") { r -> (1..r.metaData.columnCount).joinToString("|") { r.getString(it) ?: "∅" } }.joinToString(";")
    }
}

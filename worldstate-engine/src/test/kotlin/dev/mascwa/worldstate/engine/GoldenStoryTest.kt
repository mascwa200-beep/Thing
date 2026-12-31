package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §21.2's three story sets (plot role, world system, magnitude; TST-02, DEV-39): the hundred stories, how the file
 * is read, and how an answer is scored against its labels.
 */
class GoldenStoryTest : StoryFixtures() {

    // ── The run that puts each case to the deployed story prompt again (TST-03) ───────────────────────────────

    private val escalation = StoryLabel(PlotRole.ESCALATION, WorldSystem.LABOR_ECONOMY, 2, 1, 2)

    /** A case whose story is the fixtures' own: the default draft is a right answer to it. */
    private fun storyCase(id: String, label: StoryLabel?) = StoryCase(
        id, "st-$id", "2026-12-12T10:00:00Z", "2026-12-12T10:00:00Z", "Estonia passes pay transparency law for large employers",
        "Companies with more than 250 employees must publish their gender pay gap, starting in March 2027.", text, ConsequenceKind.CHANGE_NOW,
        listOf(
            StoryCaseSource("wire.example", "TIER_1", "2026-12-12T09:00:00Z", "Estonia approves pay transparency law ($id)", "https://wire.example/$id"),
            StoryCaseSource("second.example", "TIER_2", "2026-12-12T08:00:00Z", "Estonia's parliament backs pay law", "https://second.example/$id"),
        ),
        listOf(EarlierStory("st-earlier", "2026-12-11", "Estonia to vote on pay transparency law")), label,
    )

    /** Two storylines opened before the cases were written, and one opened after, which no case is read beside. */
    private val storylines = listOf(
        SetStoryline("sl-old", "Pay transparency laws", "Laws that make employers publish what they pay.", "2026-12-10T08:00:00Z"),
        SetStoryline("sl-newer", "Estonia's labour reforms", "Changes to Estonia's labour law.", "2026-12-11T08:00:00Z"),
        SetStoryline("sl-later", "Baltic wage rules", "Wage rules in the Baltic states.", "2026-12-12T10:00:00Z"),
    )

    /** Three cases. The default draft agrees with the first on everything, with the second on all but the role, and with the third on the role alone. */
    private val labelled = StorySet("story-test", reviewed = false, labelled = true, storylines = storylines, cases = listOf(
        storyCase("a", escalation),
        storyCase("b", StoryLabel(PlotRole.FORESHADOWING, WorldSystem.LABOR_ECONOMY, 2, 1, 2)),
        storyCase("c", StoryLabel(PlotRole.ESCALATION, WorldSystem.RIGHTS_SOCIETY, 1, 1, 1)),
    ))

    /** Staging's own profile with the tests' models, and `golden` as given. */
    private fun profile(golden: String = """{"run":true,"story_cases_per_run":5,"story_model_tier":"fast"}"""): EffectiveConfig {
        val staging = Json.parseToJsonElement(ConfigLoader.resource("staging.json")!!).jsonObject
        val models = JsonObject((staging["models"] as JsonObject) + TEST_MODELS.mapValues { JsonPrimitive(it.value) } + ("token_budget_factor" to JsonPrimitive(1)) + ("token_budget_ceiling" to JsonPrimitive(ModelClient.MAX_BUDGET)))
        return ConfigLoader.load("staging", layers("staging.json" to JsonObject(staging + ("models" to models) + ("golden" to Json.parseToJsonElement(golden))).toString()))
    }

    /** A model that answers each request with the next of [answers], and the last of them from then on. */
    private fun model(vararg answers: String): FakeTransport {
        var n = 0
        return FakeTransport { call ->
            if (call.url != ModelClient.CHAT_URL) throw AssertionError("only the model was expected: ${call.url}")
            completion(answers[(answers.size - 1).coerceAtMost(n++)])
        }
    }

    private fun golden(store: Store, net: Transport, set: StorySet? = labelled, cfg: EffectiveConfig = profile(), k: String? = key) =
        JobRunner(store, cfg, clock, null).run(GoldenStoryJob.NAME, GoldenStoryJob.TIMEOUT, GoldenStoryJob(net, k, {}) { set })

    private fun body(call: HttpCall) = Json.parseToJsonElement(String(call.body!!)).jsonObject
    private fun message(call: HttpCall) = body(call)["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonPrimitive.content
    private fun input(call: HttpCall) = Json.parseToJsonElement(message(call).substringAfter("INPUT\n").substringBefore("\n\nReturn only")).jsonObject

    private fun rows(store: Store) = store.query(
        "SELECT case_id, tries, role, system, breadth, depth, durability, usable FROM golden_story_answer ORDER BY case_id",
    ) { r -> (1..8).map { r.getString(it) } }

    // Golden labels are fixed before the prompt they score is run. A set that has none is put to no model, here or
    // anywhere: the bundled set was such a set until the owner had corrected its labels (U-36, 2026-12-25). And
    // production, where golden sets do not run, asks nothing either.
    @Test
    fun theSetIsNotPutToAPromptBeforeItsLabelsAreFixed() {
        migratedStore().use { store ->
            val none = StorySet("story-test", reviewed = false, labelled = false, storylines = storylines, cases = listOf(storyCase("a", null), storyCase("b", null)))
            val unlabelled = golden(store, NoNetwork, none)
            assertEquals(JobStatus.SKIPPED, unlabelled.status)
            assertTrue(unlabelled.error, unlabelled.error!!.contains("has no labels yet"))
            assertEquals(
                listOf("golden story-test: 2 stories, not labelled yet. Nothing is scored, and nothing is asked, before the labels are fixed."),
                GoldenStoryJob.lines(store, profile(), none, null),
            )
            val production = golden(store, NoNetwork, cfg = ConfigLoader.load("production"))
            assertEquals(JobStatus.SKIPPED, production.status)
            assertTrue(production.error, production.error!!.contains("golden.run"))
            // Staging says how many cases a run asks and which tier's model answers; a profile that says neither asks none.
            // Ten a run since 2026-12-25, with 45 minutes for the job: at five a run the hundred would take twenty runs.
            // Staging asked 15 a run until the tenth prompt's hundred were answered. The eleventh's score waits for what
            // it changes in who said what (DEV-53), so staging asks none for now.
            assertEquals(listOf(0, 0), listOf(ConfigLoader.load("staging"), profile("""{"run":true}""")).map { GoldenStoryJob.casesPerRun(it) })
            assertEquals(
                listOf(45L, 20L),
                listOf("staging", "production").map { JobLimits.of(ConfigLoader.load(it), GoldenStoryJob.NAME, GoldenStoryJob.TIMEOUT).toMinutes() },
            )
            // The fast model answers the set on staging. For two runs on 2026-12-27 it was the writer on trial, to measure a
            // second model under the same prompt: its provider refused all four requests (429), and the tier went back.
            assertEquals(Tier.FAST, GoldenStoryJob.tier(ConfigLoader.load("staging")))
            assertEquals(ConfigLoader.load("staging").models().getValue("fast"), GoldenStoryJob.model(ConfigLoader.load("staging")))
            assertEquals(JobStatus.SKIPPED, golden(store, NoNetwork, cfg = profile("""{"run":true}""")).status)
            assertEquals(JobStatus.SKIPPED, golden(store, NoNetwork, k = null).status)
            assertEquals(0L, store.long("SELECT COUNT(*) FROM golden_story_answer"))
        }
    }

    // Each case is asked once, of the model the set is named for, with the writer's own request. Where an article's
    // text stood, the story's deck and summary stand: no article's text is kept (F-02). The answers are kept, so the
    // next run asks nothing again, and a corrected label is scored without a request.
    @Test
    fun eachCaseIsPutOnceToTheDeployedStoryPromptAndTheNamedModel() {
        migratedStore().use { store ->
            val cfg = profile()
            val net = model(draft())
            val first = golden(store, net, cfg = cfg)
            assertEquals(first.error, JobStatus.OK, first.status)
            assertEquals(mapOf("cases" to 3L, "answered" to 3L, "usable" to 3L, "asked" to 3L, "read" to 3L, "requests" to 3L), first.counts)
            // The model named by golden.story_model_tier, and no other.
            assertEquals(listOf("test/fast-model:free"), net.calls.map { body(it)["model"]!!.jsonPrimitive.content }.distinct())
            assertEquals("test/fast-model:free", GoldenStoryJob.model(cfg))
            // The deployed story prompt's own text, and the request the story job makes.
            val prompt = StoryJob.prompt(cfg)
            // Staging's own: the eleventh since 2026-12-27, the tenth with a passage on whose words a sentence may be given to (DEV-53).
            assertEquals("prompt.story.v11", prompt.name)
            assertTrue(message(net.calls.first()).startsWith(prompt.task + "\n\nINPUT\n"))
            val asked = input(net.calls.first())
            assertEquals("CHANGE_NOW", asked["GATE"]!!.jsonObject["kind"]!!.jsonPrimitive.content)
            val sources = asked["SOURCES"]!!.jsonArray.map { it.jsonObject }
            assertEquals(listOf("wire.example", "second.example"), sources.map { it["outlet"]!!.jsonPrimitive.content })
            assertEquals(labelled.cases[0].deck + "\n\n" + text, sources[0]["text"]!!.jsonPrimitive.content)
            assertEquals(JsonNull, sources[1]["text"])
            assertEquals(
                listOf(listOf("st-earlier", "2026-12-11", "Estonia to vote on pay transparency law", "")),
                asked["CANDIDATE_STORIES"]!!.jsonArray.map { c -> listOf("id", "date", "headline", "role").map { c.jsonObject[it]!!.jsonPrimitive.content } },
            )
            // The storylines that existed when the story was written, the newest first; one opened at that moment or after is not among them.
            assertEquals(listOf("sl-newer", "sl-old"), asked["STORYLINES"]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content })
            assertEquals("Laws that make employers publish what they pay.", asked["STORYLINES"]!!.jsonArray[1].jsonObject["definition"]!!.jsonPrimitive.content)
            assertEquals(
                listOf("a", "b", "c").map { listOf(it, "1", "ESCALATION", "LABOR_ECONOMY", "2", "1", "2", "1") },
                rows(store),
            )
            // The score, against the labels: two of three roles, two of three systems, two classes exact and all within one.
            val s = StoryScore.of(labelled.reference, GoldenStoryJob.answers(store, store.long("SELECT id FROM golden_run")))
            assertEquals(listOf(3, 2, 2, 2, 3), listOf(s.cases, s.role, s.system, s.magnitudeExact, s.magnitudeWithinOne))
            assertEquals(
                listOf(
                    "golden story-test (draft reference), asked again: prompt.story.v11 on test/fast-model:free, 3 of 3 answered, 3 of them drafts that passed every check: " +
                        "plot role 0.67 (target 0.75), world system 0.67 (target 0.85), magnitude 0.67 exact (target 0.70) and 1.00 within one class (target 0.95): BELOW target (§21.2).",
                ),
                GoldenStoryJob.lines(store, cfg, labelled, null),
            )
            // Nothing is asked twice.
            val second = golden(store, NoNetwork, cfg = cfg)
            assertEquals(listOf(JobStatus.OK, 0L, 3L), listOf(second.status, second.counts["requests"], second.counts["answered"]))
        }
        // A run asks as many cases as the profile says, and the next carries on.
        migratedStore().use { store ->
            val two = profile("""{"run":true,"story_cases_per_run":2,"story_model_tier":"fast"}""")
            assertEquals(listOf(2L, 2L), golden(store, model(draft()), cfg = two).let { listOf(it.counts["asked"], it.counts["answered"]) })
            assertEquals("so the score waits for the rest.", GoldenStoryJob.lines(store, two, labelled, null).single().substringAfter("2 of 3 answered, "))
            assertEquals(listOf(1L, 3L), golden(store, model(draft()), cfg = two).let { listOf(it.counts["asked"], it.counts["answered"]) })
        }
    }

    // The classes a draft gives are kept whether or not its text passes the checks: the set scores what the story was
    // classed as, and `usable` says whether the draft would have been a story. Here the deck names a number that is
    // not in the story, on the first draft and on the retry.
    @Test
    fun aDraftTheChecksRefuseStillSaysWhatItClassedTheStoryAs() {
        migratedStore().use { store ->
            val one = StorySet("story-test", reviewed = true, labelled = true, storylines = storylines, cases = listOf(storyCase("a", escalation)))
            val net = model(draft(role = "FORESHADOWING", crawl = "FORESHADOWING: Estonia approves pay transparency law, 68 votes to 21", deck = badDeck))
            val r = golden(store, net, one)
            assertEquals(r.error, JobStatus.OK, r.status)
            assertEquals(mapOf("cases" to 1L, "answered" to 1L, "usable" to 0L, "asked" to 1L, "read" to 1L, "requests" to 2L), r.counts)
            assertEquals(listOf(listOf("a", "1", "FORESHADOWING", "LABOR_ECONOMY", "2", "1", "2", "0")), rows(store))
            assertTrue(store.string("SELECT faults FROM golden_story_answer").orEmpty().contains("300"))
            assertEquals(
                "golden story-test (owner-reviewed reference), asked again: prompt.story.v11 on test/fast-model:free, 1 of 1 answered, 0 of them drafts that passed every check: " +
                    "plot role 0.00 (target 0.75), world system 1.00 (target 0.85), magnitude 1.00 exact (target 0.70) and 1.00 within one class (target 0.95): BELOW target (§21.2).",
                GoldenStoryJob.lines(store, profile(), one, null).single(),
            )
        }
    }

    // An answer with no classes to read says nothing of the case. It is asked again at the next runs, three times
    // in all, and then left, so one case can never take every run's requests. The score does not wait for it.
    @Test
    fun aCaseAnsweredThreeTimesWithNoClassesIsLeft() {
        migratedStore().use { store ->
            val two = StorySet("story-test", reviewed = false, labelled = true, storylines = storylines, cases = listOf(storyCase("a", escalation), storyCase("b", escalation)))
            val cfg = profile("""{"run":true,"story_cases_per_run":1,"story_model_tier":"fast"}""")
            for (tries in 1..3) {
                val r = golden(store, model("""{"text":{}}"""), two, cfg)
                assertEquals("try $tries: ${r.counts}", listOf(1L, 0L, 0L), listOf(r.counts["asked"], r.counts["read"], r.counts["answered"]))
                assertEquals(listOf(listOf("a", "$tries", null, null, null, null, null, "0")), rows(store))
            }
            // The fourth run passes over it and asks the next case.
            val fourth = golden(store, model(draft()), two, cfg)
            assertEquals(listOf(1L, 1L, 1L), listOf(fourth.counts["asked"], fourth.counts["read"], fourth.counts["answered"]))
            assertEquals(listOf("a" to "3", "b" to "1"), rows(store).map { it[0]!! to it[1]!! })
            assertEquals(0L, golden(store, NoNetwork, two, cfg).counts["requests"])
            val line = GoldenStoryJob.lines(store, cfg, two, null).single()
            assertTrue(line, line.contains("1 of 2 answered and 1 left after 3 answers with no classes to read, 1 of them drafts that passed every check: plot role 1.00"))
        }
    }

    // When no model answers, nothing was learned of the case: no row, no try, and the run asks no further case.
    @Test
    fun whenNoModelAnswersNothingIsRecordedAndNothingMoreIsAsked() {
        migratedStore().use { store ->
            val silent = FakeTransport { json(503, "{\"error\":{\"message\":\"no instances\"}}") }
            val r = golden(store, silent)
            assertEquals(r.error, JobStatus.OK, r.status)
            assertEquals(listOf(0L, 0L), listOf(r.counts["asked"], r.counts["answered"]))
            assertEquals(0L, store.long("SELECT COUNT(*) FROM golden_story_answer"))
            // Only the first case was tried: the others would have learned the same.
            assertTrue(silent.calls.all { "(a)" in message(it) })
        }
    }

    @Test
    fun theStorySetsSettingsAreReadStrictly() {
        fun refused(golden: String, words: String) {
            val e = assertThrows(ConfigError::class.java) { profile(golden) }
            assertTrue(e.message, e.message!!.contains(words))
        }
        refused("""{"run":true,"story_cases_per_run":21}""", "golden.story_cases_per_run must be a whole number from 0 to 20")
        refused("""{"run":true,"story_cases_per_run":"5"}""", "golden.story_cases_per_run")
        refused("""{"run":true,"story_model_tier":"strongest"}""", "golden.story_model_tier must be \"main\" or \"fast\"")
        // Unset: no case is asked, and the model would be the writer's own.
        val unset = profile("""{"run":true}""")
        assertEquals(listOf<Any?>(0, Tier.MAIN, "test/main-model:free"), listOf(GoldenStoryJob.casesPerRun(unset), GoldenStoryJob.tier(unset), GoldenStoryJob.model(unset)))
    }

    // What the writer classed the stories as when it wrote them is the set's first score, and takes no request. It is
    // given for each model that wrote them, and for all of them together.
    @Test
    fun whatTheWriterClassedTheStoriesAsIsScoredModelByModel() {
        fun written(vararg rows: String) = StoryWritten.parse("""{"set":"story-test","origin":"a test","written":[${rows.joinToString(",")}]}""")
        fun row(id: String, model: String, role: String = "ESCALATION", extra: String = "") =
            """{"id":"$id","story_id":"st-$id","prompt":"prompt.story.v3","model":"$model","role":"$role","system":"LABOR_ECONOMY","breadth":2,"depth":1,"durability":2$extra}"""
        val w = written(row("a", "one:free"), row("b", "one:free"), row("c", "two:free"))
        assertEquals(listOf("one:free", "one:free", "two:free"), w.answers.values.map { it.model })
        migratedStore().use { store ->
            val lines = GoldenStoryJob.lines(store, profile("""{"run":true}"""), labelled, w)
            assertEquals(
                listOf(
                    "golden story-test (draft reference), as written by one:free, 2 stories: plot role 0.50 (target 0.75), world system 1.00 (target 0.85), " +
                        "magnitude 1.00 exact (target 0.70) and 1.00 within one class (target 0.95): BELOW target (§21.2).",
                    "golden story-test (draft reference), as written by two:free, 1 stories: plot role 1.00 (target 0.75), world system 0.00 (target 0.85), " +
                        "magnitude 0.00 exact (target 0.70) and 1.00 within one class (target 0.95): BELOW target (§21.2).",
                    "golden story-test (draft reference), as written by all 2 models, 3 stories: plot role 0.67 (target 0.75), world system 0.67 (target 0.85), " +
                        "magnitude 0.67 exact (target 0.70) and 1.00 within one class (target 0.95): BELOW target (§21.2).",
                ),
                lines,
            )
            // Answers kept for another set say nothing of this one.
            assertEquals(emptyList<String>(), GoldenStoryJob.lines(store, profile("""{"run":true}"""), StorySet("other", false, true, storylines, labelled.cases), w))
        }
        // The file is read strictly.
        assertThrows(IllegalArgumentException::class.java) { written(row("a", "one:free"), row("a", "one:free")) }
        assertThrows(IllegalArgumentException::class.java) { written(row("a", "one:free", role = "CLIMAX")) }
        assertThrows(IllegalArgumentException::class.java) { written(row("a", "one:free").replace("\"depth\":1", "\"depth\":7")) }
    }

    // The classes of a draft are kept however the draft spells them: the sixth story prompt's own words write
    // "INCITING INCIDENT", and a case answered so was being counted as not answered at all.
    @Test
    fun theClassesOfADraftAreReadHoweverItSpellsThem() {
        fun classes(role: String, system: String) = GoldenStoryJob.classOf(Json.parseToJsonElement(
            """{"classification":{"primary_role":"$role","primary_system":"$system","breadth":2,"depth":1,"durability":1}}""",
        ).jsonObject)
        assertEquals(listOf(PlotRole.INCITING_INCIDENT, WorldSystem.CONFLICT_SECURITY), classes("INCITING INCIDENT", "conflict-security")!!.let { listOf(it.role, it.system) })
        assertEquals(PlotRole.ESCALATION, classes("ESCALATION", "LABOR_ECONOMY")!!.role)
        assertEquals(null, classes("CLIMAX", "LABOR_ECONOMY"))
        assertEquals(null, classes("ESCALATION", "SPORT"))
    }

    // What production's writer classed the hundred stories as when it wrote them. The file was bundled only after
    // the owner's labels were fixed (U-36, 2026-12-25), and is scored against them with no request. Both files are
    // fixed (the labels are the owner's, and what was written was written), so the score is pinned: it falls short
    // of three of §21.2's four targets, and Phase 2's done-when is not met by what was written.
    @Test
    fun whatTheWriterClassedTheHundredAsFallsShortOfThreeTargets() {
        val set = StorySet.bundled(StorySet.STORY_V1)!!
        val written = StoryWritten.bundled(StorySet.STORY_V1)!!
        assertEquals(listOf("story-v1", 100), listOf(written.set, written.answers.size))
        assertEquals(set.cases.map { it.id }.toSet(), written.answers.keys)
        val all = StoryScore.of(set.reference, written.answers.mapValues { it.value.label })
        assertEquals(listOf(100, 45, 78, 59, 99), listOf(all.cases, all.role, all.system, all.magnitudeExact, all.magnitudeWithinOne))
        assertEquals(false, all.meetsTargets)
        migratedStore().use { store ->
            assertEquals(
                listOf(
                    "golden story-v1 (owner-reviewed reference), as written by nvidia/nemotron-3.5-super-vl:free, 52 stories: plot role 0.33 (target 0.75), " +
                        "world system 0.73 (target 0.85), magnitude 0.58 exact (target 0.70) and 0.98 within one class (target 0.95): BELOW target (§21.2).",
                    "golden story-v1 (owner-reviewed reference), as written by nvidia/nemotron-3-ultra-550b-a55b:free, 48 stories: plot role 0.58 (target 0.75), " +
                        "world system 0.83 (target 0.85), magnitude 0.60 exact (target 0.70) and 1.00 within one class (target 0.95): BELOW target (§21.2).",
                    "golden story-v1 (owner-reviewed reference), as written by all 2 models, 100 stories: plot role 0.45 (target 0.75), " +
                        "world system 0.78 (target 0.85), magnitude 0.59 exact (target 0.70) and 0.99 within one class (target 0.95): BELOW target (§21.2).",
                ),
                GoldenStoryJob.lines(store, profile("""{"run":true}"""), set, written),
            )
        }
    }

    // ── The file and the score ────────────────────────────────────────────────────────────────────────────────

    private fun case(id: String, label: String? = null, story: String = """"headline":"H","deck":"D","summary":"One two three."""", source: String = "") =
        """{"id":"$id","story_id":"st-$id","published_at":"2026-12-20T10:00:00Z","written_at":"2026-12-20T10:00:00Z","story":{$story},"gate_kind":"CHANGE_NOW",
           "sources":[{"outlet":"wire.example","tier":"TIER_1","published_at":"2026-12-20T09:00:00Z","title":"T","url":"https://wire.example/a"$source}],
           "earlier_stories":[{"id":"st-0","date":"2026-12-19","headline":"Earlier"}]${label?.let { ""","label":$it""" } ?: ""}}"""

    private fun set(vararg cases: String, labelled: Boolean = false, reviewed: Boolean = false, storyline: String = """"definition":"What it follows."""") =
        """{"set":"story-test","reviewed":$reviewed,"labelled":$labelled,
           "storylines":[{"id":"sl-1","title":"A line","created_at":"2026-12-19T10:00:00Z",$storyline}],"cases":[${cases.joinToString(",")}]}"""

    private val wave = """{"role":"ESCALATION","system":"LABOR_ECONOMY","breadth":2,"depth":1,"durability":2}"""

    // The hundred stories of 25 Dec 2026, as the tool drew them from production's state. They carry the engine's own
    // text and their sources' headlines and links, and nothing that could be an article (F-02). Their labels are the
    // owner's since 2026-12-25: drafted by four blind labelers, the role under the owner's ruling that a story about
    // something already going on in the world is judged by that (U-33), then checked by the owner, who settled the
    // last three himself (U-36). A label changes only on the owner's word, so every one of them is pinned here.
    @Test
    fun theBundledStorySetHoldsAHundredStoriesAndNoArticleText() {
        val set = StorySet.bundled(StorySet.STORY_V1)!!
        assertEquals(listOf("story-v1", 100, 100), listOf(set.name, set.cases.size, set.cases.map { it.id }.toSet().size))
        assertEquals(100, set.cases.map { it.storyId }.toSet().size)
        assertTrue(set.cases.all { it.sources.size in 1..StorySet.MAX_SOURCES })
        assertTrue(set.cases.flatMap { it.sources }.all { it.title.length < 300 && '\n' !in it.title && it.url.startsWith("http") })
        // The longest summary of the hundred has 220 words: a summary, and no article.
        assertEquals(220, set.cases.maxOf { it.summary.split(Regex("\\s+")).size })
        // One report an outlet, as the writer's own choice of sources goes.
        assertTrue(set.cases.all { c -> c.sources.map { it.outlet }.toSet().size == c.sources.size })
        assertEquals(listOf(true, true, 100), listOf(set.labelled, set.reviewed, set.reference.size))
        val labels = set.cases.map { it.label!! }
        assertEquals(
            mapOf(PlotRole.ESCALATION to 68, PlotRole.INCITING_INCIDENT to 11, PlotRole.WORLD_DETAIL to 9, PlotRole.FORESHADOWING to 8, PlotRole.FALLOUT to 2, PlotRole.TURNING_POINT to 2),
            labels.groupingBy { it.role }.eachCount(),
        )
        assertEquals(mapOf(Magnitude.WAVE to 58, Magnitude.RIPPLE to 38, Magnitude.TECTONIC to 4), labels.groupingBy { it.magnitude }.eachCount())
        assertEquals(9, labels.map { it.system }.toSet().size)
        // The three the owner settled himself: a cyberattack that names no earlier one starts something, and two
        // figures of a "new normal" are world details.
        assertEquals(
            listOf(PlotRole.INCITING_INCIDENT, PlotRole.WORLD_DETAIL, PlotRole.WORLD_DETAIL),
            listOf("s003", "s046", "s090").map { set.reference.getValue(it).role },
        )
        assertEquals(
            "afdccf2ff599613b3354b9cf921ed6d0dede937861814a03bb0c97dd9075b17c",
            sha256(set.cases.joinToString("\n") { c -> c.label!!.let { "${c.id} ${it.role} ${it.system} ${it.breadth} ${it.depth} ${it.durability}" } }),
        )
        // Every storyline of that state, each a title and a sentence or two. A case is read beside those opened before
        // it was written, at most the forty the writer is given: never one opened with it or after it.
        assertEquals(listOf(133, 133), listOf(set.storylines.size, set.storylines.map { it.id }.toSet().size))
        assertTrue(set.cases.all { c -> set.storylinesFor(c).let { l -> l.size <= StorySet.MAX_STORYLINES && l.all { it.createdAt < c.writtenAt } } })
        assertTrue(set.cases.all { it.writtenAt >= it.publishedAt })
    }

    @Test
    fun aSetIsReadStrictly() {
        fun refused(text: String, words: String) {
            val e = assertThrows(IllegalArgumentException::class.java) { StorySet.parse(text) }
            assertTrue(e.message, e.message!!.contains(words))
        }
        assertEquals(2, StorySet.parse(set(case("a"), case("b"))).cases.size)
        refused(set(case("a"), case("a")), "appears twice")
        // A half-labelled file is refused, either way round.
        refused(set(case("a", wave)), "not marked labelled")
        refused(set(case("a", wave), case("b"), labelled = true), "carries no label")
        refused(set(case("a"), reviewed = true), "not labelled")
        assertEquals(1, StorySet.parse(set(case("a", wave), labelled = true, reviewed = true)).reference.size)
        // A label names a role of the seven, a system of the ten and three levels from 0 to 3.
        refused(set(case("a", wave.replace("ESCALATION", "CLIMAX")), labelled = true), "plot role")
        refused(set(case("a", wave.replace("LABOR_ECONOMY", "SPORT")), labelled = true), "world system")
        refused(set(case("a", wave.replace("\"depth\":1", "\"depth\":4")), labelled = true), "depth must be a level")
        // F-02: a case holds no article. Not as a field of its own, and not under the summary's name.
        refused(set(case("a", source = ""","text":"The article's words."""")), "headline and link only")
        refused(set(case("a", story = """"headline":"H","deck":"D","summary":"S","text":"The article's words."""")), "headline, deck and summary only")
        refused(set(case("a", story = """"headline":"H","deck":"D","summary":"${"word ".repeat(301).trim()}"""")), "longer than a story's summary")
        refused(set(case("a"), storyline = """"definition":"D","text":"The article's words.""""), "title, definition and time only")
        refused(set(case("a"), storyline = """"definition":"${"word ".repeat(81).trim()}""""), "longer than a definition")
        // A case is read beside the storylines opened before it was written, and its file says when that was.
        assertEquals(listOf("sl-1"), StorySet.parse(set(case("a"))).let { s -> s.storylinesFor(s.cases.single()).map { it.id } })
        refused(set(case("a").replace(""""written_at":"2026-12-20T10:00:00Z",""", "")), "does not say when it was written")
    }

    @Test
    fun theScoreCountsAgreementOnRoleSystemAndTheClassOfMagnitude() {
        fun label(role: PlotRole, system: WorldSystem, b: Int, d: Int, u: Int) = StoryLabel(role, system, b, d, u)
        val ripple = label(PlotRole.WORLD_DETAIL, WorldSystem.TECH_AI, 1, 1, 1)
        val wave = label(PlotRole.ESCALATION, WorldSystem.LABOR_ECONOMY, 2, 1, 2)
        val tectonic = label(PlotRole.TURNING_POINT, WorldSystem.POWER_GOVERNANCE, 3, 2, 3)
        assertEquals(listOf(Magnitude.RIPPLE, Magnitude.WAVE, Magnitude.TECTONIC), listOf(ripple, wave, tectonic).map { it.magnitude })
        val reference = mapOf("a" to ripple, "b" to wave, "c" to tectonic, "d" to wave, "e" to wave)
        val answered = mapOf(
            "a" to ripple,                                                              // all three agree
            "b" to label(PlotRole.ESCALATION, WorldSystem.TECH_AI, 1, 1, 1),            // the role agrees; a ripple for a wave: one class off
            "c" to label(PlotRole.TURNING_POINT, WorldSystem.POWER_GOVERNANCE, 1, 1, 1), // a ripple for a tectonic: two classes off
            "d" to label(PlotRole.FALLOUT, WorldSystem.LABOR_ECONOMY, 1, 3, 1),          // other levels, the same class
            "x" to wave,                                                                 // no reference: not scored
        )
        val s = StoryScore.of(reference, answered)
        assertEquals(listOf(4, 3, 3, 2, 3), listOf(s.cases, s.role, s.system, s.magnitudeExact, s.magnitudeWithinOne))
        assertEquals(0.75, s.share(s.role)!!, 1e-9)
        assertEquals(false, s.meetsTargets)
        assertEquals(true, StoryScore.of(reference, reference).meetsTargets)
        assertEquals(null, StoryScore.of(reference, emptyMap()).meetsTargets)
        // §21.2's targets.
        assertEquals(listOf(0.75, 0.85, 0.70, 0.95), listOf(StoryScore.ROLE_TARGET, StoryScore.SYSTEM_TARGET, StoryScore.MAGNITUDE_EXACT_TARGET, StoryScore.MAGNITUDE_NEAR_TARGET))
    }
}

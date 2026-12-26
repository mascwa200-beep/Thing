package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ConfigTest {

    private fun refused(read: (String) -> String?, env: String = "staging"): String =
        try {
            ConfigLoader.load(env, read)
            fail("expected the configuration to be refused")
            ""
        } catch (e: ConfigError) {
            e.message.orEmpty()
        }

    @Test
    fun theDefaultsAreAppendixB3() {
        val defaults = Json.parseToJsonElement(ConfigLoader.resource("default.json")!!) as JsonObject
        assertEquals(
            listOf(
                "engine.version", "models", "ticker", "pipeline", "limits", "engine", "fog", "reaction",
                "hindsight", "resolution", "futures", "community", "calls", "notifications", "budget",
            ),
            defaults.keys.toList(),
        )
        val c = EffectiveConfig(defaults)
        assertEquals("1.0.0", c.configVersion)
        assertEquals(20000, c.at("engine", "mc_samples")!!.jsonPrimitive.int)
        assertEquals(5.0, c.double("budget", "alert_usd_per_day"), 0.0)
        assertEquals(10.0, c.double("budget", "stop_usd_per_day"), 0.0)
        assertEquals("claude-haiku-5-5", c.string("models", "fast"))
    }

    @Test
    fun theOwnersFreeAnswerIsWhatARunUses() {
        val c = ConfigLoader.load("production")
        assertEquals(0.0, c.double("budget", "alert_usd_per_day"), 0.0)
        assertEquals(0.0, c.double("budget", "stop_usd_per_day"), 0.0)
        assertEquals("openrouter", c.models()["provider"])
        // DEV-05: every model a run can call is a free one.
        val ids = c.models().filterKeys { it != "provider" }.values
        assertTrue(ids.toString(), ids.isNotEmpty() && ids.all { it.endsWith(":free") })
    }

    /**
     * OpenRouter's paid twin of a free model has the same name without ":free". That suffix is all that
     * stands between O-11's US$0 and a bill, so a zero stop refuses any model without it.
     */
    @Test
    fun aZeroStopRefusesAModelThatIsNotFree() {
        val owner = ConfigLoader.resource("owner.json")!!
        // Production's, because staging may name a model of its own while it tries one (its `_main` note).
        val free = ConfigLoader.load("production").models().getValue("strongest")
        val paid = free.removeSuffix(":free")
        val edited = owner.replace("\"strongest\": \"$free\"", "\"strongest\": \"$paid\"")
        assertTrue("the fixture did not reach owner.json", edited != owner && free != paid)
        val message = refused({ name -> if (name == "owner.json") edited else ConfigLoader.resource(name) }, env = "production")
        assertTrue(message, message.contains("strongest = $paid"))
        assertTrue("a free model was listed as not free: $message", !message.contains("escalation"))
    }

    /**
     * B.3's own defaults name paid models under a US$10 stop, and stand as they are: raising the stop is
     * the owner's decision (O-11), and once it is made the rule steps aside. At US$0 the same paid
     * models are refused, whichever provider names them.
     */
    @Test
    fun theFreeRuleFollowsTheStopNotTheProvider() {
        val read: (String) -> String? = { name -> if (name == "owner.json") "{}" else ConfigLoader.resource(name) }
        assertEquals("claude-haiku-5-5", ConfigLoader.load("production", read).models()["fast"])
        val message = refused(read) // staging keeps its own US$0 stop
        // Staging may name a model of its own for a tier while it tries one (its `_main` note), so this reads
        // the one key no trial has named, which only B.3 names here.
        val escalation = ConfigLoader.load("production", read).models().getValue("escalation")
        assertTrue(message, message.contains("escalation = $escalation"))
    }

    @Test
    fun objectsMergeKeyByKeyAndEverythingElseReplaces() {
        val base = Json.parseToJsonElement("""{"a":{"x":1,"y":2},"list":[1,2,3],"s":"old"}""")
        val over = Json.parseToJsonElement("""{"a":{"y":20,"z":30},"list":[9],"s":"new"}""")
        val merged = ConfigLoader.merge(base, over) as JsonObject
        assertEquals(Json.parseToJsonElement("""{"x":1,"y":20,"z":30}"""), merged["a"])
        // Replaced, not appended to: otherwise a layer could never remove an entry from a B.3 list.
        assertEquals(listOf(9), merged["list"]!!.jsonArray.map { it.jsonPrimitive.int })
        assertEquals("new", merged["s"]!!.jsonPrimitive.content)
    }

    @Test
    fun aKeyTheOwnerDoesNotMentionKeepsItsDefault() {
        val c = ConfigLoader.load("staging")
        assertEquals(72, c.at("ticker", "window_hours")!!.jsonPrimitive.int)
        // owner.json names its own models (DEV-05), and they win inside the merged `models` object. Which
        // free model it names changes as they come and go (DEV-16), so this reads the suffix, not the name.
        assertTrue(c.string("models", "main"), c.string("models", "main").endsWith(":free"))
    }

    // A free model that is down takes its tier with it unless another stands behind it: on 2026-12-16 production
    // named one model that answered, and for two runs it did not (DEV-16).
    @Test
    fun everyTierHasASecondModelBehindIt() {
        for (environment in listOf("production", "staging")) {
            val config = ConfigLoader.load(environment)
            for (tier in Tier.entries) {
                val chain = ModelClient.chain(config, tier)
                assertTrue("$environment, $tier: $chain", chain.size >= 2)
            }
        }
    }

    // Staging tried the fast model as its writer from 00:19 UTC on 2026-12-18 and ended the trial the same day: of 37
    // askings 19 were cut off at the 16,000-token cap, 11 passed and 7 were refused, and the owner's main model is
    // never cut off.
    //
    // A second trial began on 2026-12-24. The owner's main model has answered 404 at its provider since 23:05 UTC on
    // 23 Dec (it was down from 19 to 22 Dec, and took 15 to 27 minutes a draft on the 23rd), so the fast model wrote
    // every story, and 11 of its 24 askings in production that night were cut off at the cap. Both are NVIDIA's, and
    // at about 08:39 UTC on 24 Dec the fast model stopped answering as well: production's next run got no answer.
    // GLM-5.3, tried first, answered 429 on all ten of its requests. Staging then asked Particle-1 first for stories
    // (DEV-16: a replacement is tried on staging first): at its fourth request it gave a draft that passed every check
    // at the first try, and from 24 to 26 Dec it answered 8 of its 38 requests and 429 to the other 30. Flint 1.1 stood
    // last in every chain until it gave no answer in ten minutes the one time it was asked; the owner's own model
    // stands last again. Since 26 Dec staging asks INTELLECT-4 first, which OpenRouter has listed as free since
    // 19 Dec. Production keeps the owner's two models, each behind the other, until the owner's word.
    @Test
    fun stagingTriesAWriterAndProductionKeepsTheOwnersModels() {
        val staging = ConfigLoader.load("staging")
        val production = ConfigLoader.load("production")
        val fast = production.models().getValue("fast")
        val main = production.models().getValue("main")
        assertTrue(fast != main)
        assertEquals(listOf(main, fast), ModelClient.chain(production, Tier.MAIN))
        assertEquals(listOf(fast, main), ModelClient.chain(production, Tier.FAST))

        val trial = staging.models().getValue("main")
        assertEquals("prime-intellect/intellect-4:free", trial)
        // Nothing but the writer differs between the two profiles.
        assertEquals(production.models() - "main", staging.models() - "main")
        // The trial model is asked first for stories only: the gate and the judges still ask the fast model first.
        // The owner's own writer stands last in both.
        assertEquals(listOf(trial, fast, main), ModelClient.chain(staging, Tier.MAIN))
        assertEquals(listOf(fast, trial, main), ModelClient.chain(staging, Tier.FAST))
        // It does not come from the provider of the owner's two.
        assertTrue(!trial.startsWith("nvidia/") && listOf(fast, main).all { it.startsWith("nvidia/") })
    }

    // ARC-04, G-05: the owner's file holds §12.4's table, with the limits the jobs were built with, in both profiles.
    // One limit differs in one profile: on staging the job that asks the story set has 45 minutes since 2026-12-25,
    // for ten cases a run where it asked five.
    @Test
    fun theOwnersFileGivesEveryJobItsLimit() {
        val builtIn = mapOf(
            "ingest_gdelt" to Cli.INGEST_TIMEOUT, "ingest_guardian" to Cli.INGEST_TIMEOUT,
            TranslatedIngest.NAME to TranslatedIngest.TIMEOUT,
            "embed" to Cli.STEP_TIMEOUT, "cluster" to Cli.STEP_TIMEOUT,
            ClusterMergeJob.NAME to ClusterMergeJob.TIMEOUT, GateJob.NAME to GateJob.TIMEOUT, StoryFoldJob.NAME to StoryFoldJob.TIMEOUT,
            GoldenGateJob.NAME to GoldenGateJob.TIMEOUT, GoldenMergeJob.NAME to GoldenMergeJob.TIMEOUT,
            GoldenStoryJob.NAME to GoldenStoryJob.TIMEOUT,
            RetentionCleanup.NAME to RetentionCleanup.TIMEOUT,
        )
        assertEquals(JobLimits.JOBS, builtIn.keys)
        for (environment in listOf("production", "staging")) {
            val config = ConfigLoader.load(environment)
            for ((job, limit) in builtIn) {
                assertTrue("$environment names $job", config.at("jobs", job, "timeout_minutes") != null)
                val expected = if (environment == "staging" && job == GoldenStoryJob.NAME) java.time.Duration.ofMinutes(45) else limit
                assertEquals("$environment, $job", expected, JobLimits.of(config, job, java.time.Duration.ZERO))
            }
        }
    }

    @Test
    fun theJobsTableIsReadStrictly() {
        fun profile(jobs: String) = layers("staging.json" to """{"environment":"staging","release_tag":"world-state-staging","jobs":$jobs}""")
        assertTrue(refused(profile("""{"gaet":{"timeout_minutes":10}}""")).contains("jobs.gaet names no job"))
        assertTrue(refused(profile("""{"story":{"timeout_minutes":10}}""")).contains("pipeline.story_minutes"))
        assertTrue(refused(profile("""{"gate":{"timeout_minutes":0}}""")).contains("whole number from 1 to 45"))
        assertTrue(refused(profile("""{"gate":{"timeout_minutes":46}}""")).contains("whole number from 1 to 45"))
        assertTrue(refused(profile("""{"gate":{"timeout_minutes":"10"}}""")).contains("whole number from 1 to 45"))
        assertTrue(refused(profile("""{"gate":{"timeout_minutes":10.5}}""")).contains("whole number from 1 to 45"))
        assertTrue(refused(profile("""{"gate":{"timeout_minutes":10,"retries":2}}""")).contains("jobs.gate.retries is not read"))
        assertTrue(refused(profile("""{"gate":10}""")).contains("jobs.gate must be an object"))
        assertTrue(refused(profile("[]")).contains("jobs must be an object"))
        // A note beside a limit is a note, and a limit inside the range is taken.
        val ten = ConfigLoader.load("staging", profile("""{"_why":"a trial","gate":{"_was":15,"timeout_minutes":10}}"""))
        assertEquals(java.time.Duration.ofMinutes(10), JobLimits.of(ten, GateJob.NAME, GateJob.TIMEOUT))
    }

    @Test
    fun notesAreDroppedAtEveryDepth() {
        val noted = Json.parseToJsonElement("""{"_a":1,"b":{"_c":2,"d":3},"e":[{"_f":4,"g":5}]}""")
        assertEquals(
            Json.parseToJsonElement("""{"b":{"d":3},"e":[{"g":5}]}"""),
            ConfigLoader.stripNotes(noted),
        )
        val c = ConfigLoader.load("staging")
        assertNull(c.at("_about"))
        assertNull(c.at("_budget"))
    }

    @Test
    fun theProfileWinsOverTheOwner() {
        // If the owner ever gives production a paid budget, staging must still be free.
        // The models are free ones, because at US$0 staging refuses any other (DEV-05).
        val read = layers(
            "owner.json" to """{"budget":{"alert_usd_per_day":5,"stop_usd_per_day":10},"models":{"provider":"openrouter","fast":"f:free","main":"m:free","strongest":"s:free","escalation":"e:free"}}""",
        )
        val staging = ConfigLoader.load("staging", read)
        assertEquals(0.0, staging.double("budget", "stop_usd_per_day"), 0.0)
        val production = ConfigLoader.load("production", read)
        assertEquals(10.0, production.double("budget", "stop_usd_per_day"), 0.0)
    }

    @Test
    fun anUnknownEnvironmentIsRefused() {
        assertTrue(refused(layers(), env = "qa").contains("There is no 'qa' environment"))
    }

    @Test
    fun aProfileThatNamesAnotherEnvironmentIsRefused() {
        val copied = ConfigLoader.resource("production.json")!!
        assertTrue(refused(layers("staging.json" to copied)).contains("says it is 'production'"))
    }

    @Test
    fun aReleaseTagOutsideWorldStateIsRefused() {
        for (tag in listOf("latest", "nutrition-latest", "sky-latest", "desktop-latest", "world-statex", "World-State")) {
            val profile = """{"environment":"staging","release_tag":"$tag"}"""
            assertTrue(tag, refused(layers("staging.json" to profile)).contains("is not one of World State's"))
        }
        assertTrue(isWorldStateTag("world-state"))
        assertTrue(isWorldStateTag("world-state-staging"))
        assertFalse(isWorldStateTag("latest"))
    }

    @Test
    fun aMisspeltFlagIsRefusedRatherThanLeftOff() {
        val profile = """{"environment":"staging","release_tag":"world-state-staging","flags":{"tickr":true}}"""
        assertTrue(refused(layers("staging.json" to profile)).contains("Unknown phase flag tickr"))
    }

    @Test
    fun aFlagThatIsNotTrueOrFalseIsRefused() {
        val profile = """{"environment":"staging","release_tag":"world-state-staging","flags":{"ticker":"yes"}}"""
        assertTrue(refused(layers("staging.json" to profile)).contains("ticker must be true or false"))
    }

    @Test
    fun aPhaseTheConfigurationDoesNotMentionIsOff() {
        val profile = """{"environment":"staging","release_tag":"world-state-staging","flags":{"ticker":true}}"""
        val c = ConfigLoader.load("staging", layers("staging.json" to profile))
        assertEquals(Phase.entries.toList(), c.flags.keys.toList())
        assertTrue(c.flags.getValue(Phase.TICKER))
        assertFalse(c.flags.getValue(Phase.INGESTION))
    }

    @Test
    fun aMissingOrBrokenFileIsRefusedByName() {
        assertTrue(refused({ name -> if (name == "owner.json") null else ConfigLoader.resource(name) }).contains("owner.json is missing"))
        assertTrue(refused(layers("owner.json" to "{not json")).contains("owner.json is not valid JSON"))
        assertTrue(refused(layers("owner.json" to "[1]")).contains("owner.json must hold one JSON object"))
    }

    @Test
    fun aBudgetThatIsNotANumberIsRefused() {
        // Production, not staging: staging sets its own budget, which would replace the bad value
        // before it was ever read (the profile-wins rule above), so the check would never run.
        val read = layers("owner.json" to """{"budget":{"alert_usd_per_day":"free","stop_usd_per_day":0}}""")
        assertTrue(refused(read, env = "production").contains("needs a number at budget.alert_usd_per_day"))
    }

    // DEV-03: the state file has a release of its own, beside each environment's payloads.
    @Test
    fun theStateLivesOnItsOwnReleaseBesideThePayloads() {
        val staging = ConfigLoader.load("staging")
        val production = ConfigLoader.load("production")
        assertEquals("world-state-staging-data", staging.stateTag)
        assertEquals("world-state-data", production.stateTag)
        for (c in listOf(staging, production)) {
            assertTrue(isWorldStateTag(c.stateTag))
            assertTrue(c.stateTag != c.releaseTag)
        }
    }
}

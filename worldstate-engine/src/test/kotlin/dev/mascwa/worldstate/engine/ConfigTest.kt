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
        assertEquals("github-models", c.models()["provider"])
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
        // owner.json adds a provider to `models` without restating the rest of the object.
        assertEquals("openai/gpt-4.1-mini", c.string("models", "fast"))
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
        val read = layers("owner.json" to """{"budget":{"alert_usd_per_day":5,"stop_usd_per_day":10}}""")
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
}

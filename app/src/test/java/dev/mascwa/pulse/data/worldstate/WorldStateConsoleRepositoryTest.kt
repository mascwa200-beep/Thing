package dev.mascwa.pulse.data.worldstate

import dev.mascwa.pulse.core.network.HttpException
import dev.mascwa.pulse.data.worldstate.WorldStateConsoleRepository.Environment
import dev.mascwa.pulse.data.worldstate.WorldStateConsoleRepository.Load
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorldStateConsoleRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private val good = """{"environment":"staging","generated_at":"2026-12-12T14:05:09Z","health":"OK"}"""
    private val asked = mutableListOf<Pair<String, Map<String, String>>>()

    private fun repository(answer: () -> String) =
        WorldStateConsoleRepository({ url, headers -> asked += url to headers; answer() }, tmp.root)

    @Test
    fun aManifestIsReadFromTheEnvironmentsPublicReleaseWithoutACachedAnswer() = runBlocking {
        val load = repository { good }.load(Environment.STAGING)
        assertEquals("OK", (load as Load.Live).manifest.health)
        assertEquals(
            "https://github.com/mascwa200-beep/Thing/releases/download/world-state-staging/v1.manifest.json" to
                mapOf("Cache-Control" to "no-cache"),
            asked.single(),
        )
        repository { good }.load(Environment.PRODUCTION)
        assertTrue(asked.last().first.endsWith("/download/world-state/v1.manifest.json"))
    }

    // The engine deletes the old manifest before renaming the new one in, so a 404 is routine.
    @Test
    fun aMissedFetchShowsTheLastGoodCopyAndSaysWhy() = runBlocking {
        repository { good }.load(Environment.STAGING)
        val load = repository { throw HttpException(404, "HTTP 404") }.load(Environment.STAGING)
        load as Load.Cached
        assertEquals("OK", load.manifest.health)
        assertEquals("No manifest is published for STAGING right now.", load.why)
    }

    @Test
    fun somethingThatIsNotAManifestNeverReplacesTheLastGoodCopy() = runBlocking {
        repository { good }.load(Environment.STAGING)
        val load = repository { "<html>rate limited</html>" }.load(Environment.STAGING)
        assertEquals("GitHub's answer was not a manifest.", (load as Load.Cached).why)
        val again = repository { throw java.io.IOException("timeout") }.load(Environment.STAGING)
        assertEquals("OK", (again as Load.Cached).manifest.health)
        assertEquals("No answer from GitHub (timeout).", again.why)
    }

    @Test
    fun eachEnvironmentKeepsItsOwnCopy() = runBlocking {
        repository { good }.load(Environment.STAGING)
        val load = repository { throw HttpException(500, "HTTP 500") }.load(Environment.PRODUCTION)
        assertEquals(Load.Failed("GitHub answered HTTP 500."), load)
    }
}

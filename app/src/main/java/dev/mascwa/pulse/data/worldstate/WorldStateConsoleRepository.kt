package dev.mascwa.pulse.data.worldstate

import dev.mascwa.pulse.core.network.HttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException

/**
 * Fetches the World State engine's `v1.manifest.json` for the owner console, and keeps the last copy that read.
 *
 * ⚠️ **No key, no account, nothing personal (G-01, G-10).** The manifest is a public release asset of this
 * public repository, fetched the way a browser would fetch it. Nothing about the phone or its owner is sent.
 *
 * ⚠️ **The last good copy is load-bearing, not a nicety.** The engine publishes manifest-last: it uploads
 * `v1.manifest.json.next`, deletes the old manifest and renames the new one into place. A fetch in that
 * moment gets a 404, so the console shows the saved copy and says that it is a copy, and why.
 *
 * [fetch] is `HttpClient.getString` in the app. It is a parameter so the rules above can be tested
 * without a network.
 */
class WorldStateConsoleRepository(
    private val fetch: suspend (url: String, headers: Map<String, String>) -> String,
    cacheDir: File,
) {

    enum class Environment(val tag: String, val label: String) {
        STAGING("world-state-staging", "STAGING"),
        PRODUCTION("world-state", "PRODUCTION"),
    }

    sealed interface Load {
        /** A copy fetched just now. */
        data class Live(val manifest: ConsoleManifest) : Load

        /** The last copy that read, because this fetch did not. [why] says what went wrong. */
        data class Cached(val manifest: ConsoleManifest, val savedAt: Instant, val why: String) : Load

        /** Nothing to show: this fetch failed and no earlier copy exists. */
        data class Failed(val why: String) : Load
    }

    private val dir = File(cacheDir, "worldstate")

    fun url(environment: Environment): String = "$DOWNLOADS/${environment.tag}/$MANIFEST"

    suspend fun load(environment: Environment): Load {
        val why = try {
            // no-cache: the HTTP cache may revalidate, but it must not answer with a copy it never checked.
            val text = fetch(url(environment), mapOf("Cache-Control" to "no-cache"))
            val manifest = ConsoleManifest.parse(text)
            if (manifest != null) {
                save(environment, text)
                return Load.Live(manifest)
            }
            "GitHub's answer was not a manifest."
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code == 404) "No manifest is published for ${environment.label} right now." else "GitHub answered HTTP ${e.code}."
        } catch (e: Exception) {
            "No answer from GitHub (${e.message?.take(MAX_REASON) ?: e.javaClass.simpleName})."
        }
        return cached(environment, why) ?: Load.Failed(why)
    }

    private fun file(environment: Environment) = File(dir, "${environment.tag}.manifest.json")

    // Written whole, then renamed into place, so a crash mid-write never leaves half a copy to read back.
    private suspend fun save(environment: Environment, text: String) = withContext(Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "${environment.tag}.manifest.json.tmp")
            tmp.writeText(text)
            val target = file(environment)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        }
    }

    private suspend fun cached(environment: Environment, why: String): Load.Cached? = withContext(Dispatchers.IO) {
        val f = file(environment)
        val manifest = runCatching { ConsoleManifest.parse(f.readText()) }.getOrNull() ?: return@withContext null
        Load.Cached(manifest, Instant.ofEpochMilli(f.lastModified()), why)
    }

    companion object {
        const val DOWNLOADS = "https://github.com/mascwa200-beep/Thing/releases/download"
        const val MANIFEST = "v1.manifest.json"
        private const val MAX_REASON = 120
    }
}

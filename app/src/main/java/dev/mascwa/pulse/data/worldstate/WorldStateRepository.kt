package dev.mascwa.pulse.data.worldstate

import dev.mascwa.pulse.core.network.HttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException

/**
 * Fetches what the World State engine publishes: `v1.manifest.json` for the owner console, and
 * `v1.clusters.json` for the News tab. Keeps the last copy of each that read.
 *
 * ⚠️ **No key, no account, nothing personal (G-01, G-10).** Both are public release assets of this
 * public repository, fetched the way a browser would fetch them. Nothing about the phone or its owner
 * is sent.
 *
 * ⚠️ **The last good copy is load-bearing, not a nicety.** The engine publishes manifest-last: it uploads
 * `v1.manifest.json.next`, deletes the old manifest and renames the new one into place. A fetch in that
 * moment gets a 404, so a screen shows the saved copy and says that it is a copy, and why.
 *
 * ⚠️ **The clusters are fetched only when a run has published new ones.** Every payload of a run carries
 * the run's one `generated_at` (the engine's `HealthRun.build`), so while the manifest's time matches the
 * saved copy's, the copy is current and the large payload is not downloaded again.
 *
 * [fetch] is `HttpClient.getString` in the app. It is a parameter so these rules can be tested without a
 * network.
 */
class WorldStateRepository(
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

    /**
     * What the News tab shows: the environment that answered, its manifest, and its clusters.
     * [clustersNote] says why [clusters] is an older copy, or missing; it is null when they are current.
     */
    data class Feed(
        val environment: Environment,
        val manifest: Load,
        val clusters: ClusterFeed?,
        val clustersNote: String?,
    )

    private val dir = File(cacheDir, "worldstate")

    fun url(environment: Environment, payload: String = MANIFEST): String = "$DOWNLOADS/${environment.tag}/$payload"

    suspend fun load(environment: Environment): Load {
        val why = when (val got = get(environment, MANIFEST)) {
            is Got.Text -> {
                val manifest = ConsoleManifest.parse(got.text)
                if (manifest != null) {
                    save(file(environment, MANIFEST), got.text)
                    return Load.Live(manifest)
                }
                "GitHub's answer was not a manifest."
            }
            is Got.Refused -> got.why
        }
        val f = file(environment, MANIFEST)
        val manifest = read(f, ConsoleManifest::parse) ?: return Load.Failed(why)
        return Load.Cached(manifest, Instant.ofEpochMilli(f.lastModified()), why)
    }

    /**
     * The News tab's feed. Production when it has published, staging until then: production starts with the
     * hourly schedule, and until it does, staging is the only engine there is to read.
     */
    suspend fun news(): Feed {
        var load: Load = Load.Failed("")
        for (environment in listOf(Environment.PRODUCTION, Environment.STAGING)) {
            load = load(environment)
            val manifest = manifestOf(load) ?: continue
            val (clusters, note) = clusters(environment, manifest)
            return Feed(environment, load, clusters, note)
        }
        return Feed(Environment.STAGING, load, null, null)
    }

    private suspend fun clusters(environment: Environment, manifest: ConsoleManifest): Pair<ClusterFeed?, String?> {
        val f = file(environment, CLUSTERS)
        val saved = read(f, ClusterFeed::parse)
        if (saved != null && saved.generatedAt != null && saved.generatedAt == manifest.generatedAt) return saved to null
        if (CLUSTERS !in manifest.payloads) return saved to "This run published no clusters."
        val why = when (val got = get(environment, CLUSTERS)) {
            is Got.Text -> {
                val feed = ClusterFeed.parse(got.text)
                if (feed != null) {
                    save(f, got.text)
                    return feed to null
                }
                "GitHub's answer was not a cluster list."
            }
            is Got.Refused -> got.why
        }
        return saved to why
    }

    private sealed interface Got {
        data class Text(val text: String) : Got
        data class Refused(val why: String) : Got
    }

    private suspend fun get(environment: Environment, payload: String): Got = try {
        // no-cache: the HTTP cache may revalidate, but it must not answer with a copy it never checked.
        Got.Text(fetch(url(environment, payload), mapOf("Cache-Control" to "no-cache")))
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        Got.Refused(
            if (e.code == 404) "No ${if (payload == MANIFEST) "manifest" else "cluster list"} is published for " +
                "${environment.label} right now." else "GitHub answered HTTP ${e.code}.",
        )
    } catch (e: Exception) {
        Got.Refused("No answer from GitHub (${e.message?.take(MAX_REASON) ?: e.javaClass.simpleName}).")
    }

    private fun file(environment: Environment, payload: String) = File(dir, "${environment.tag}.$payload")

    // Written whole, then renamed into place, so a crash mid-write never leaves half a copy to read back.
    private suspend fun save(target: File, text: String) = withContext(Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "${target.name}.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        }
    }

    private suspend fun <T> read(f: File, parse: (String) -> T?): T? = withContext(Dispatchers.IO) {
        runCatching { parse(f.readText()) }.getOrNull()
    }

    companion object {
        const val DOWNLOADS = "https://github.com/mascwa200-beep/Thing/releases/download"
        const val MANIFEST = "v1.manifest.json"
        const val CLUSTERS = "v1.clusters.json"
        private const val MAX_REASON = 120

        fun manifestOf(load: Load): ConsoleManifest? = when (load) {
            is Load.Live -> load.manifest
            is Load.Cached -> load.manifest
            is Load.Failed -> null
        }
    }
}

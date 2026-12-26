package dev.mascwa.pulse.data.worldstate

import dev.mascwa.pulse.core.network.HttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException

/**
 * Fetches what the World State engine publishes: `v1.manifest.json` for the owner console, and for the News
 * tab `v1.clusters.json`, `v1.ticker.json` (the written stories' cards) and, when a story is opened,
 * `v1.stories.json`. Keeps the last copy of each that read.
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
        /** The written stories' cards (Phase 2), when the run published them; [tickerNote] says why not. */
        val ticker: TickerFeed? = null,
        val tickerNote: String? = null,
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
            val (ticker, tickerNote) = cached(environment, manifest, TICKER, TickerFeed::parse) { it.generatedAt }
            return Feed(environment, load, clusters, note, ticker, tickerNote)
        }
        return Feed(Environment.STAGING, load, null, null)
    }

    private suspend fun clusters(environment: Environment, manifest: ConsoleManifest): Pair<ClusterFeed?, String?> =
        cached(environment, manifest, CLUSTERS, ClusterFeed::parse) { it.generatedAt }

    /**
     * The stories in full, read when one is opened rather than with every refresh: the saved copy while it
     * matches the manifest's run, otherwise a fresh download, otherwise the saved copy and why.
     */
    suspend fun stories(feed: Feed): Pair<StoriesFeed?, String?> {
        val manifest = manifestOf(feed.manifest) ?: return null to "No manifest has been read."
        return cached(feed.environment, manifest, STORIES, StoriesFeed::parse) { it.generatedAt }
    }

    /** One payload of [manifest]'s run: the saved copy while it is that run's, else a download, else the copy and why. */
    private suspend fun <T> cached(
        environment: Environment,
        manifest: ConsoleManifest,
        payload: String,
        parse: (String) -> T?,
        generatedAt: (T) -> Instant?,
    ): Pair<T?, String?> {
        val f = file(environment, payload)
        val saved = read(f, parse)
        if (saved != null && generatedAt(saved) != null && generatedAt(saved) == manifest.generatedAt) return saved to null
        if (payload !in manifest.payloads) return saved to "This run published no ${PLURAL.getValue(payload)}."
        val why = when (val got = get(environment, payload)) {
            is Got.Text -> {
                val parsed = parse(got.text)
                if (parsed != null) {
                    save(f, got.text)
                    return parsed to null
                }
                "GitHub's answer was not a ${NOUN.getValue(payload)}."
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
            if (e.code == 404) "No ${NOUN[payload] ?: "manifest"} is published for " +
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
        const val TICKER = "v1.ticker.json"
        const val STORIES = "v1.stories.json"

        /** What each payload is called in a message: "not a cluster list", "no clusters". */
        private val NOUN = mapOf(MANIFEST to "manifest", CLUSTERS to "cluster list", TICKER to "ticker", STORIES to "story list")
        private val PLURAL = mapOf(CLUSTERS to "clusters", TICKER to "stories", STORIES to "stories")
        private const val MAX_REASON = 120

        fun manifestOf(load: Load): ConsoleManifest? = when (load) {
            is Load.Live -> load.manifest
            is Load.Cached -> load.manifest
            is Load.Failed -> null
        }
    }
}

package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** The state file could not be read or saved. The run stops, and the next run tries again (DEV-03). */
class StateError(message: String) : Exception(message)

/**
 * The state file between runs (DEV-03, PLAN.md "State"): one SQLite database, kept gzipped on World
 * State's data release ([EffectiveConfig.stateTag]), read at the start of a run and saved at its end.
 *
 * **Reading** takes the newest whole copy, in this order:
 * 1. [STATE], normally;
 * 2. `[STATE].next`, when a run died between deleting the old file and renaming the new one. The new
 *    file is uploaded whole before the old one is deleted, so whenever the old one is gone the `.next`
 *    is complete;
 * 3. the newest daily snapshot, when both are gone (deleted by hand, say);
 * 4. nothing: a release with none of these, or no release at all, is a first run, and starts a new file.
 *
 * Anything else stops the run: a release that cannot be read, a download that fails, a file whose gzip
 * check or SQLite's `integrity_check` fails. Starting afresh, or from an older snapshot, would throw away
 * history over what may be a dropped connection, and the next hourly run simply tries again.
 *
 * The file is downloaded from its public address with no token. The repository is public (F-02), and a
 * token must never follow GitHub's redirect to the storage host.
 *
 * **Saving** checks the file first, then goes through [ReleasePublisher] (upload under `.next`, delete,
 * rename). The first save of each UTC day also uploads a dated snapshot, and only the newest [KEEP]
 * snapshots are kept (ARC-20).
 */
class StateCarrier(
    private val http: Transport,
    private val token: String,
    private val repository: String,
    private val tag: String,
    private val api: String = "https://api.github.com",
) {
    init {
        require(isWorldStateTag(tag)) { "the state lives on a World State release, not '$tag'" }
    }

    /** Where a run's state came from. */
    sealed class Restored {
        /** There was no state file on the release, or no release: a first run. */
        object Fresh : Restored()

        /** Read from [asset], which was [bytes] long as stored (gzipped). */
        class From(val asset: String, val bytes: Long) : Restored()
    }

    /** What a save wrote: the stored size, the snapshot it took (if it was the day's first) and the snapshots it pruned. */
    class Saved(val bytes: Long, val snapshot: String?, val pruned: List<String>)

    /** Puts the newest whole copy of the state at [into], replacing whatever was there. */
    fun download(into: Path): Restored {
        // A file or a hot journal left from an earlier local run must not be mistaken for this run's state.
        Files.deleteIfExists(into)
        Files.deleteIfExists(journal(into))
        val assets = assets() ?: return Restored.Fresh
        val name = candidates(assets.keys).firstOrNull() ?: return Restored.Fresh
        val answer = try {
            http.send(HttpCall("GET", assets.getValue(name), mapOf("Accept" to "application/octet-stream")))
        } catch (e: Exception) {
            throw StateError("The state file $name could not be downloaded: ${e::class.simpleName}.")
        }
        if (!answer.ok) throw StateError("Downloading the state file $name answered ${answer.status}.")
        val raw = try {
            gunzip(answer.body)
        } catch (e: IOException) {
            throw StateError("The state file $name is not a whole gzip file (${e::class.simpleName}: ${e.message}).")
        }
        into.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        Files.write(into, raw)
        val check = integrity(into)
        if (check != "ok") throw StateError("The state file $name is damaged: ${excerpt(check, null, 160)}")
        return Restored.From(name, answer.body.size.toLong())
    }

    /** Saves [db] (closed) to the release, with today's snapshot if there is none yet, then prunes old snapshots. */
    fun upload(db: Path, publisher: ReleasePublisher, today: LocalDate, title: String, notes: String, commit: String?): Saved {
        val check = integrity(db)
        if (check != "ok") throw StateError("Refusing to save a damaged state file: ${excerpt(check, null, 160)}")
        val existing = assets().orEmpty().keys
        val bytes = gzip(Files.readAllBytes(db))
        val snapshot = snapshotName(today).takeIf { it !in existing }
        val files = buildList {
            add(STATE to bytes)
            if (snapshot != null) add(snapshot to bytes)
        }
        try {
            publisher.publish(tag, title, notes, commit, files)
        } catch (e: PublishError) {
            throw StateError("The state file could not be saved: ${e.message}")
        }
        val pruned = (existing + listOfNotNull(snapshot)).filter { SNAPSHOT.matches(it) }.sortedDescending().drop(KEEP)
        // A snapshot that outlives its fortnight is untidy, not harmful: a failed prune is retried by the next save.
        val removed = if (pruned.isEmpty()) emptyList() else runCatching { publisher.remove(tag, pruned) }.getOrDefault(emptyList())
        return Saved(bytes.size.toLong(), snapshot, removed)
    }

    /** The release's whole assets, name to public download address, or null when the release does not exist. */
    private fun assets(): Map<String, String>? {
        val answer = try {
            http.send(HttpCall("GET", "$api/repos/$repository/releases/tags/${URLEncoder.encode(tag, Charsets.UTF_8)}", headers()))
        } catch (e: Exception) {
            throw StateError("The state release $tag could not be read: ${e::class.simpleName}.")
        }
        if (answer.status == 404) return null
        if (!answer.ok) throw StateError("Reading the state release $tag answered ${answer.status}: ${excerpt(answer.text(), token, 160)}")
        val release = runCatching { Json.parseToJsonElement(answer.text()) as JsonObject }.getOrNull()
            ?: throw StateError("Reading the state release $tag answered with something that is not a JSON object.")
        return (release["assets"] as? JsonArray).orEmpty().mapNotNull { element ->
            val asset = element as? JsonObject ?: return@mapNotNull null
            // An upload that broke off leaves an asset that is not "uploaded"; it is never a whole copy.
            val state = (asset["state"] as? JsonPrimitive)?.contentOrNull
            if (state != null && state != "uploaded") return@mapNotNull null
            val name = (asset["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val url = (asset["browser_download_url"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            name to url
        }.toMap()
    }

    private fun headers() = mapOf(
        "Authorization" to "Bearer $token",
        "Accept" to "application/vnd.github+json",
        "X-GitHub-Api-Version" to GitHubModelsProbe.API_VERSION,
    )

    companion object {
        /** The state file's asset name (PLAN.md: `worldstate.db.gz`). */
        const val STATE = "worldstate.db.gz"

        /** A daily snapshot: `worldstate-YYYY-MM-DD.db.gz`, the UTC date of the save that took it. */
        val SNAPSHOT = Regex("worldstate-\\d{4}-\\d{2}-\\d{2}\\.db\\.gz")

        /** ARC-20 and PLAN.md: daily snapshots are kept for 14 days. */
        const val KEEP = 14

        fun snapshotName(day: LocalDate): String = "worldstate-$day.db.gz"

        /** Which asset to read, best first: the file, its interrupted replacement, then the snapshots, newest first. */
        fun candidates(names: Set<String>): List<String> =
            (listOf(STATE, "$STATE.next") + names.filter { SNAPSHOT.matches(it) }.sortedDescending()).filter { it in names }

        /** SQLite's own check of a closed state file: "ok", or what it found wrong. */
        fun integrity(db: Path): String = try {
            Store.open(db).use { store -> store.query("PRAGMA integrity_check") { it.getString(1) }.joinToString("; ") }
        } catch (e: Exception) {
            "${e::class.simpleName}: ${e.message}"
        }

        private fun journal(db: Path): Path = db.resolveSibling(db.fileName.toString() + "-journal")

        fun gzip(bytes: ByteArray): ByteArray {
            val out = ByteArrayOutputStream(bytes.size / 2 + 64)
            GZIPOutputStream(out).use { it.write(bytes) }
            return out.toByteArray()
        }

        /** The original bytes. A cut-off or altered file fails gzip's own length and CRC check, as an [IOException]. */
        fun gunzip(bytes: ByteArray): ByteArray = GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
    }
}

package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.MANIFEST_NAME
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URLEncoder

/** A publish that could not finish, with what GitHub said. */
class PublishError(message: String) : Exception(message)

class PublishReport(val releaseId: Long, val created: Boolean, val published: List<String>)

/**
 * Puts the payloads on a GitHub release (DEV-03: a release asset per payload, read with the owner's token).
 *
 * Each asset is replaced without a window in which it is missing for longer than one call: the new
 * file is uploaded under a temporary name, the old one is deleted, and the new one is renamed into
 * place. Deleting first and then uploading would leave a reader with a 404 for as long as an upload
 * takes.
 *
 * The manifest goes up last. It names the run's other payloads, so a reader who sees a new manifest
 * finds the files it lists already there.
 */
class ReleasePublisher(
    private val http: Transport,
    private val token: String,
    private val repository: String,
    private val api: String = "https://api.github.com",
    private val uploads: String = "https://uploads.github.com",
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
) {
    init {
        require(token.isNotBlank()) { "a token is required to publish" }
        require(REPOSITORY.matches(repository)) { "repository must be owner/name: '$repository'" }
    }

    fun publish(tag: String, title: String, notes: String, commitish: String?, files: List<Pair<String, ByteArray>>): PublishReport {
        if (!isWorldStateTag(tag)) {
            throw PublishError("Refusing to publish to '$tag': the engine only writes to World State's own releases.")
        }
        if (files.isEmpty()) throw PublishError("There is nothing to publish.")
        files.forEach { (name, _) ->
            if ('/' in name || name.isBlank()) throw PublishError("'$name' cannot be a release asset name.")
        }
        val (release, created) = findOrCreate(tag, title, notes, commitish)
        val releaseId = release.long("id")
        if (!created) edit(releaseId, title, notes)
        val assets = assets(release).toMutableMap()

        val ordered = files.sortedWith(compareBy({ it.first == MANIFEST_NAME }, { it.first }))
        for ((name, bytes) in ordered) {
            val staging = "$name.next"
            // A run that died between its upload and its rename leaves the temporary file behind.
            assets.remove(staging)?.let { delete(it, staging) }
            val fresh = upload(releaseId, staging, bytes, contentType(name))
            assets.remove(name)?.let { delete(it, name) }
            rename(fresh, name)
        }
        return PublishReport(releaseId, created, ordered.map { it.first })
    }

    /**
     * Deletes the assets called [names] from the release, and returns the names it found and deleted. A
     * release that does not exist holds nothing to delete.
     */
    fun remove(tag: String, names: List<String>): List<String> {
        if (!isWorldStateTag(tag)) {
            throw PublishError("Refusing to delete from '$tag': the engine only writes to World State's own releases.")
        }
        val found = call("GET", "$api/repos/$repository/releases/tags/${encode(tag)}", expect = setOf(200, 404))
        if (found.status == 404) return emptyList()
        val assets = assets(parse(found))
        return names.filter { name -> assets[name]?.let { delete(it, name) } != null }
    }

    private fun headers(json: Boolean = false): Map<String, String> = buildMap {
        put("Authorization", "Bearer $token")
        put("Accept", "application/vnd.github+json")
        put("X-GitHub-Api-Version", GitHubModelsProbe.API_VERSION)
        if (json) put("Content-Type", "application/json")
    }

    private fun call(method: String, url: String, body: JsonObject? = null, expect: Set<Int>): HttpAnswer {
        val answer = try {
            http.send(HttpCall(method, url, headers(json = body != null), body?.toString()?.toByteArray()))
        } catch (e: Exception) {
            throw PublishError("$method ${url.substringAfter("github.com")} did not answer: ${e.message}")
        }
        if (answer.status !in expect) {
            throw PublishError(
                "$method ${url.substringAfter("github.com")} answered ${answer.status}: " +
                    excerpt(answer.text(), token).ifEmpty { "(no body)" },
            )
        }
        return answer
    }

    private fun findOrCreate(tag: String, title: String, notes: String, commitish: String?): Pair<JsonObject, Boolean> {
        val found = call("GET", "$api/repos/$repository/releases/tags/${encode(tag)}", expect = setOf(200, 404))
        if (found.status == 200) return parse(found) to false
        val created = call(
            "POST", "$api/repos/$repository/releases",
            buildJsonObject {
                put("tag_name", tag)
                if (!commitish.isNullOrBlank()) put("target_commitish", commitish)
                put("name", title)
                put("body", notes)
                put("draft", false)
                // A prerelease, and never "Latest": the repository's latest release belongs to the apps.
                put("prerelease", true)
                put("make_latest", "false")
            },
            expect = setOf(201),
        )
        return parse(created) to true
    }

    private fun edit(releaseId: Long, title: String, notes: String) {
        call(
            "PATCH", "$api/repos/$repository/releases/$releaseId",
            buildJsonObject { put("name", title); put("body", notes) },
            expect = setOf(200),
        )
    }

    private fun upload(releaseId: Long, name: String, bytes: ByteArray, type: String): Long {
        val url = "$uploads/repos/$repository/releases/$releaseId/assets?name=${encode(name)}"
        val answer = try {
            http.send(HttpCall("POST", url, headers() + ("Content-Type" to type), bytes))
        } catch (e: Exception) {
            throw PublishError("Uploading $name did not answer: ${e.message}")
        }
        if (answer.status != 201) {
            throw PublishError("Uploading $name answered ${answer.status}: " + excerpt(answer.text(), token))
        }
        return parse(answer).long("id")
    }

    private fun delete(assetId: Long, name: String) {
        // 404 is fine: the asset is already gone, which is what was wanted.
        call("DELETE", "$api/repos/$repository/releases/assets/$assetId", expect = setOf(204, 404))
            .also { if (it.status == 404) System.err.println("note: $name was already gone") }
    }

    private fun rename(assetId: Long, name: String) {
        val url = "$api/repos/$repository/releases/assets/$assetId"
        val body = buildJsonObject { put("name", name) }
        // 422 here means the old name is still taken for a moment after its delete. One retry covers it;
        // a second refusal is a real failure and is reported rather than looped on.
        val first = call("PATCH", url, body, expect = setOf(200, 422))
        if (first.status == 422) {
            pause(RENAME_RETRY_MS)
            call("PATCH", url, body, expect = setOf(200))
        }
    }

    private fun assets(release: JsonObject): Map<String, Long> =
        (release["assets"] as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .mapNotNull { a ->
                val name = (a["name"] as? JsonPrimitive)?.contentOrNull
                val id = (a["id"] as? JsonPrimitive)?.longOrNull
                if (name != null && id != null) name to id else null
            }
            .toMap()

    private fun parse(answer: HttpAnswer): JsonObject =
        try {
            Json.parseToJsonElement(answer.text()) as JsonObject
        } catch (e: Exception) {
            throw PublishError("GitHub answered ${answer.status} with something that is not a JSON object.")
        }

    private fun JsonObject.long(key: String): Long =
        (this[key] as? JsonPrimitive)?.longOrNull ?: throw PublishError("GitHub's answer had no '$key'.")

    private fun encode(s: String): String = URLEncoder.encode(s, Charsets.UTF_8)

    companion object {
        val REPOSITORY = Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")

        /** The type GitHub serves an asset with, from its final name (the upload goes up under `.next`). */
        fun contentType(name: String): String = when {
            name.endsWith(".json") -> "application/json"
            name.endsWith(".gz") -> "application/gzip"
            else -> "application/octet-stream"
        }
        const val RENAME_RETRY_MS = 3_000L
    }
}

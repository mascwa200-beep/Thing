package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A network that records every call and answers from [handler]. No test reaches a real server. */
class FakeTransport(private val handler: (HttpCall) -> HttpAnswer) : Transport {
    val calls = mutableListOf<HttpCall>()
    override fun send(call: HttpCall): HttpAnswer {
        calls += call
        return handler(call)
    }
}

/** A network a test must never use: any call fails the test at the point it was made. */
val NoNetwork = Transport { throw AssertionError("no network call was expected, but one was made: ${it.method} ${it.url}") }

/**
 * A network where only GDELT's file list answers, naming [slot]'s GKG file. That list needs no key
 * (DEV-07), so health asks for it even without secrets; any other request fails the test.
 */
fun gdeltFileListOnly(slot: String) = Transport { call ->
    if (call.url != GdeltFeed.BASE + GdeltFeed.LAST_UPDATE) {
        throw AssertionError("no network call was expected, but one was made: ${call.method} ${call.url}")
    }
    json(200, "2739863 875539c5a4e20e0bb0a68ea67ed63491 http://data.gdeltproject.org/gdeltv2/$slot.gkg.csv.zip\n")
}

fun json(status: Int, body: String, headers: Map<String, List<String>> = emptyMap()) =
    HttpAnswer(status, headers, body.toByteArray())

/** The bundled files with [overrides] laid over them by name, for testing one layer at a time. */
fun layers(vararg overrides: Pair<String, String>): (String) -> String? {
    val map = overrides.toMap()
    return { name -> map[name] ?: ConfigLoader.resource(name) }
}

/**
 * Three distinct free models of the tests' own. Free models come and go, and the owner's file may name one model
 * for two tiers (DEV-16), so a test of the fallback chain must not depend on what that file names today.
 */
val TEST_MODELS: Map<String, String> = mapOf(
    "fast" to "test/fast-model:free", "main" to "test/main-model:free",
    "strongest" to "test/strongest-model:free", "escalation" to "test/strongest-model:free",
)

/** staging.json with [TEST_MODELS] and [models] laid over its models, and [pipeline] over its pipeline section. */
fun stagingWithTestModels(
    models: Map<String, kotlinx.serialization.json.JsonElement> = emptyMap(),
    pipeline: Map<String, kotlinx.serialization.json.JsonElement> = emptyMap(),
): EffectiveConfig {
    val json = kotlinx.serialization.json.Json
    val staging = json.parseToJsonElement(ConfigLoader.resource("staging.json")!!) as kotlinx.serialization.json.JsonObject
    fun section(name: String) = (staging[name] as? kotlinx.serialization.json.JsonObject).orEmpty()
    val merged = staging +
        // The owner's file may give every request more room for the models it names (DEV-16); a test's budgets are its own.
        ("models" to kotlinx.serialization.json.JsonObject(
            section("models") + TEST_MODELS.mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) } +
                ("token_budget_factor" to kotlinx.serialization.json.JsonPrimitive(1)) +
                ("token_budget_ceiling" to kotlinx.serialization.json.JsonPrimitive(ModelClient.MAX_BUDGET)) + models,
        )) +
        ("pipeline" to kotlinx.serialization.json.JsonObject(section("pipeline") + pipeline))
    return ConfigLoader.load("staging", layers("staging.json" to kotlinx.serialization.json.JsonObject(merged).toString()))
}

/** A clock a test can move forward, and that can move itself on by [tick] at every reading. */
class MutableClock(var instant: Instant, var tick: Duration = Duration.ZERO) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = instant.also { instant = instant.plus(tick) }
    fun advance(d: Duration) {
        instant = instant.plus(d)
    }
}

/** A fresh in-memory state file at the newest schema. */
fun migratedStore(): Store = Store.inMemory().also { Migrations.migrate(it) }

// GDELT's GKG 2.1 files, as the ingest and run tests build them.

// A GKG 2.1 row as GDELT writes it: 27 tab-separated columns, the headline and publish time in the
// extras (column 26), the tone first in column 15.
fun gkgLine(
    url: String,
    title: String,
    slot: String = "20261212094500",
    collection: String = "1",
    published: String? = null,
    tone: String = "-2.5,1.2,3.7,4.9,22.1,0,153",
    // The translated feed's own fields (U-28): the source language, and what GDELT read in the article in English.
    language: String? = null,
    themes: String = "",
    persons: String = "",
    organizations: String = "",
    locations: String = "",
): String {
    val f = MutableList(27) { "" }
    f[0] = "$slot-0"
    f[1] = slot
    f[2] = collection
    f[3] = URI(url).host.removePrefix("www.")
    f[4] = url
    f[15] = tone
    f[8] = themes
    f[10] = locations
    f[12] = persons
    f[14] = organizations
    if (language != null) f[25] = "srclc:$language;eng:GT-${language.uppercase()} 1.0"
    f[26] = "<PAGE_TITLE>$title</PAGE_TITLE>" + (published?.let { "<PAGE_PRECISEPUBTIMESTAMP>$it</PAGE_PRECISEPUBTIMESTAMP>" } ?: "")
    return f.joinToString("\t")
}

fun gkgZip(vararg lines: String): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
        zip.putNextEntry(ZipEntry("gkg.csv"))
        zip.write(lines.joinToString("\n", postfix = "\n").toByteArray())
        zip.closeEntry()
    }
    return bytes.toByteArray()
}

fun md5(bytes: ByteArray) = MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

// `lastupdate.txt` as GDELT writes it, with a translated file listed first: only the English GKG
// line names the newest file.
fun listing(slot: String, zip: ByteArray, size: Int = zip.size, md5: String = md5(zip)) =
    "7110009 24a4663b91a62dc85000687b45f4946b http://data.gdeltproject.org/gdeltv2/$slot.translation.gkg.csv.zip\n" +
        "39743 4d37f2930ac2d80982a53b4f4fe8c064 http://data.gdeltproject.org/gdeltv2/$slot.export.CSV.zip\n" +
        "$size $md5 http://data.gdeltproject.org/gdeltv2/$slot.gkg.csv.zip\n"

/** A GDELT whose newest GKG file is [newest]; it serves [files] by slot, and anything else is a 404. */
fun gdelt(newest: String, files: Map<String, ByteArray>, list: String? = null, translated: Map<String, ByteArray> = emptyMap()) = FakeTransport { call ->
    val name = call.url.removePrefix(GdeltFeed.BASE)
    // GDELT's translated feed has a list and files of its own (U-28). Where a test gives none, the newest quarter
    // hour holds one report in another language, from an outlet without a tier, which nothing keeps.
    val foreign = translated.ifEmpty {
        mapOf(newest to gkgZip(gkgLine("https://www.example.org/fete-du-village", "Une fête de village a lieu sur la place", slot = newest, language = "fra")))
    }
    val newestForeign = foreign.keys.max()
    when {
        name == GdeltFeed.LAST_UPDATE -> json(200, list ?: listing(newest, files.getValue(newest)))
        name == GdeltFeed.LAST_UPDATE_TRANSLATED -> foreign.getValue(newestForeign).let { zip ->
            json(200, "${zip.size} ${md5(zip)} http://data.gdeltproject.org/gdeltv2/$newestForeign.translation.gkg.csv.zip\n")
        }
        name.endsWith(GdeltFeed.TRANSLATED_SUFFIX) ->
            foreign[name.removeSuffix(GdeltFeed.TRANSLATED_SUFFIX)]?.let { HttpAnswer(200, body = it) } ?: json(404, "Not Found")
        name.endsWith(GdeltFeed.GKG_SUFFIX) ->
            files[name.removeSuffix(GdeltFeed.GKG_SUFFIX)]?.let { HttpAnswer(200, body = it) } ?: json(404, "Not Found")
        else -> json(404, "Not Found")
    }
}

/**
 * GitHub's release API, as much of it as the engine uses: releases by tag, assets with ids, states and
 * public download addresses, uploads, deletes and renames. Names are unique within a release, as on
 * GitHub (422 otherwise). Every change is logged in order, so a test can read what happened first.
 *
 * A download that carries a token fails the test: the state file is read from its public address, and a
 * token must never follow GitHub's redirect to the storage host.
 */
class FakeGitHub(val repository: String = "owner/repo") {
    class Asset(val id: Long, var name: String, val bytes: ByteArray, val state: String, val type: String?)
    class Release(val id: Long, val tag: String, val prerelease: Boolean) {
        val assets = mutableListOf<Asset>()
    }

    val releases = linkedMapOf<String, Release>()
    val log = mutableListOf<String>()
    private var nextId = 100L

    /** An upload whose name this answers a status for is refused with that status instead of stored. */
    var refuseUpload: (String) -> Int? = { null }

    fun put(tag: String, name: String, bytes: ByteArray, state: String = "uploaded") {
        releases.getOrPut(tag) { Release(nextId++, tag, prerelease = true) }.assets += Asset(nextId++, name, bytes, state, null)
    }

    fun names(tag: String): List<String> = releases[tag]?.assets?.map { it.name }?.sorted().orEmpty()

    fun asset(tag: String, name: String): Asset = releases.getValue(tag).assets.single { it.name == name }

    val net = FakeTransport { call -> answer(call) }

    private fun answer(call: HttpCall): HttpAnswer {
        val url = call.url
        val api = "https://api.github.com/repos/$repository"
        val download = "https://github.com/$repository/releases/download/"
        return when {
            call.method == "GET" && url.startsWith(download) -> {
                check(call.headers.keys.none { it.equals("Authorization", ignoreCase = true) }) { "a token was sent with a download: $url" }
                val (tag, name) = url.removePrefix(download).split("/", limit = 2)
                log += "download $tag/$name"
                releases[tag]?.assets?.firstOrNull { it.name == name }?.let { HttpAnswer(200, body = it.bytes) } ?: json(404, "Not Found")
            }
            call.method == "GET" && url.startsWith("$api/releases/") && "/assets?" in url -> {
                val release = releases.values.single { it.id == url.removePrefix("$api/releases/").substringBefore("/").toLong() }
                log += "list ${release.tag}"
                json(200, "[" + release.assets.joinToString(",") { """{"id":${it.id},"name":"${it.name}","state":"${it.state}"}""" } + "]")
            }
            call.method == "GET" && url.startsWith("$api/releases/tags/") ->
                releases[url.removePrefix("$api/releases/tags/")]?.let { json(200, releaseJson(it)) } ?: json(404, """{"message":"Not Found"}""")
            call.method == "POST" && url == "$api/releases" -> {
                val body = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject
                val release = Release(nextId++, body["tag_name"]!!.jsonPrimitive.content, body["prerelease"]!!.jsonPrimitive.boolean)
                releases[release.tag] = release
                log += "create ${release.tag}"
                json(201, releaseJson(release))
            }
            call.method == "PATCH" && url.startsWith("$api/releases/") && !url.startsWith("$api/releases/assets/") ->
                json(200, releaseJson(releases.values.single { it.id == url.substringAfterLast("/").toLong() }))
            call.method == "POST" && url.startsWith("https://uploads.github.com/repos/$repository/releases/") -> {
                val release = releases.values.single { it.id == url.substringAfter("/releases/").substringBefore("/").toLong() }
                val name = URLDecoder.decode(url.substringAfter("name="), Charsets.UTF_8)
                refuseUpload(name)?.let { return json(it, """{"message":"refused by the test"}""") }
                if (release.assets.any { it.name == name }) return json(422, """{"message":"already_exists"}""")
                val asset = Asset(nextId++, name, call.body!!, "uploaded", call.headers["Content-Type"])
                release.assets += asset
                log += "upload ${release.tag}/$name"
                json(201, """{"id":${asset.id},"name":"$name","state":"uploaded"}""")
            }
            call.method == "DELETE" && url.startsWith("$api/releases/assets/") -> {
                val id = url.substringAfterLast("/").toLong()
                val release = releases.values.firstOrNull { r -> r.assets.any { it.id == id } } ?: return json(404, "{}")
                val asset = release.assets.single { it.id == id }
                release.assets.remove(asset)
                log += "delete ${release.tag}/${asset.name}"
                HttpAnswer(204)
            }
            call.method == "PATCH" && url.startsWith("$api/releases/assets/") -> {
                val id = url.substringAfterLast("/").toLong()
                val release = releases.values.single { r -> r.assets.any { it.id == id } }
                val asset = release.assets.single { it.id == id }
                val to = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["name"]!!.jsonPrimitive.content
                if (release.assets.any { it.name == to }) return json(422, """{"message":"already_exists"}""")
                log += "rename ${release.tag}/${asset.name} -> $to"
                asset.name = to
                json(200, """{"id":$id,"name":"$to"}""")
            }
            else -> throw AssertionError("unexpected ${call.method} $url")
        }
    }

    // As GitHub does (seen on 2026-12-27): a file whose upload broke off is in the release's list of assets, above,
    // and not in the release itself.
    private fun releaseJson(r: Release): String = """{"id":${r.id},"tag_name":"${r.tag}","assets":[""" +
        r.assets.filter { it.state == "uploaded" }.joinToString(",") {
            """{"id":${it.id},"name":"${it.name}","state":"${it.state}","browser_download_url":"https://github.com/$repository/releases/download/${r.tag}/${it.name}"}"""
        } + "]}"
}

// Rows written straight into a state file, for the tests that read what the jobs leave behind.

fun Store.insertArticle(id: String, title: String, outlet: String, at: String, fetched: String = at, source: String = "gdelt") {
    execute(
        "INSERT INTO source_article (id, canonical_url, url, outlet_domain, title, published_at, fetched_at, source_api, license) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DISPLAY_LINK_ONLY')",
        id, "https://$outlet/$id", "https://www.$outlet/$id?ref=feed", outlet, title, at, fetched, source,
    )
}

/**
 * As the gate leaves a cluster's reports where `pipeline.reports_read_alone` is on, as it is on staging (DEV-55):
 * each read by itself at [at], and none called a report of the lead-up. A story is written only from reports so read.
 */
fun Store.readAlone(cluster: String, at: String, prompt: String = "prompt.gate.v4") {
    execute(
        "INSERT OR IGNORE INTO report_reading (source_article_id, cluster_id, read_at, passed, not_yet, reason, prompt, model) " +
            "SELECT m.source_article_id, m.cluster_id, ?, 1, 0, 'r', ?, 'm:free' FROM cluster_member m WHERE m.cluster_id = ?",
        at, prompt, cluster,
    )
}

fun Store.insertCluster(id: String, first: String, last: String, story: String? = null) {
    execute(
        "INSERT INTO event_cluster (id, first_seen_at, last_seen_at, created_at, updated_at, story_id) VALUES (?, ?, ?, ?, ?, ?)",
        id, first, last, first, last, story,
    )
}

fun Store.insertMember(
    cluster: String,
    article: String,
    rule: String,
    joined: String,
    similarity: Double? = null,
    independent: Boolean = true,
    copyOf: String? = null,
) {
    execute(
        "INSERT INTO cluster_member (cluster_id, source_article_id, copy_of, is_independent, similarity, rule, joined_at) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?)",
        cluster, article, copyOf, independent, similarity, rule, joined,
    )
}

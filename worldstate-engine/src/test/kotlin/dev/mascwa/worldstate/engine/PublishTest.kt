package dev.mascwa.worldstate.engine

import dev.mascwa.worldstate.payload.FLAGS_NAME
import dev.mascwa.worldstate.payload.MANIFEST_NAME
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class PublishTest {

    private val repo = "owner/repo"
    private val files = listOf(MANIFEST_NAME to "{}".toByteArray(), FLAGS_NAME to "{}".toByteArray())

    /** A release API with [existing] assets on it, or no release at all when [exists] is false. */
    private class FakeReleases(val exists: Boolean, existing: Map<String, Long> = emptyMap()) {
        val assets = existing.toMutableMap()

        /** Files whose upload broke off: GitHub keeps them, refuses their names, and shows them only in the release's list of assets. */
        val starters = mutableMapOf<String, Long>()

        /** How many of the next uploads break off: each leaves such a file behind and gives no answer. */
        var breakOff = 0
        var nextId = 900L
        val log = mutableListOf<String>()
        val net = FakeTransport { call ->
            val path = call.url.substringAfter(".com")
            when {
                call.method == "GET" && path.endsWith("/releases/tags/world-state-staging") ->
                    if (exists) json(200, release()) else json(404, """{"message":"Not Found"}""")
                call.method == "POST" && path.endsWith("/releases") -> {
                    log += "create ${call.body!!.toString(Charsets.UTF_8)}"
                    json(201, release())
                }
                call.method == "PATCH" && path.matches(Regex(".*/releases/\\d+")) -> json(200, release())
                call.method == "GET" && "/releases/42/assets?" in path -> {
                    log += "list"
                    json(200, "[" + (assets.entries.map { """{"id":${it.value},"name":"${it.key}","state":"uploaded"}""" } +
                        starters.entries.map { """{"id":${it.value},"name":"${it.key}","state":"starter"}""" }).joinToString(",") + "]")
                }
                call.method == "POST" && "/assets?name=" in path -> {
                    val name = path.substringAfter("name=")
                    if (name in assets || name in starters) {
                        log += "refused $name"
                        json(422, """{"message":"Validation Failed","errors":[{"code":"already_exists"}]}""")
                    } else if (breakOff > 0) {
                        breakOff--
                        starters[name] = nextId++
                        log += "broke off $name"
                        throw java.io.IOException("request timed out")
                    } else {
                        val id = nextId++
                        assets[name] = id
                        log += "upload $name"
                        json(201, """{"id":$id,"name":"$name"}""")
                    }
                }
                call.method == "DELETE" -> {
                    val id = path.substringAfterLast("/").toLong()
                    val name = (assets.entries + starters.entries).single { it.value == id }.key
                    if (!assets.remove(name, id)) starters.remove(name)
                    log += "delete $name"
                    HttpAnswer(204)
                }
                call.method == "PATCH" && "/releases/assets/" in path -> {
                    val id = path.substringAfterLast("/").toLong()
                    val to = Json.parseToJsonElement(call.body!!.toString(Charsets.UTF_8)).jsonObject["name"]!!.jsonPrimitive.content
                    val from = assets.entries.single { it.value == id }.key
                    assets.remove(from)
                    assets[to] = id
                    log += "rename $from -> $to"
                    json(200, """{"id":$id,"name":"$to"}""")
                }
                else -> throw AssertionError("unexpected ${call.method} $path")
            }
        }

        private fun release(): String =
            """{"id":42,"assets":[${assets.entries.joinToString(",") { """{"id":${it.value},"name":"${it.key}"}""" }}]}"""
    }

    @Test
    fun aMissingReleaseIsCreatedAsAPrereleaseThatIsNeverLatest() {
        val api = FakeReleases(exists = false)
        val report = ReleasePublisher(api.net, "t0ken", repo).publish("world-state-staging", "t", "n", "abc", files)
        assertTrue(report.created)
        val created = Json.parseToJsonElement(api.log.first().removePrefix("create ")).jsonObject
        assertEquals("true", created["prerelease"]!!.jsonPrimitive.content)
        assertEquals("false", created["make_latest"]!!.jsonPrimitive.content)
        assertEquals("abc", created["target_commitish"]!!.jsonPrimitive.content)
        assertEquals(setOf(FLAGS_NAME, MANIFEST_NAME), api.assets.keys)
    }

    @Test
    fun theManifestGoesUpLast() {
        // `v1.ticker.json` sorts AFTER the manifest, so plain alphabetical order would put the
        // manifest second; with only the flags beside it, alphabetical order alone would pass.
        val three = files + ("v1.ticker.json" to "{}".toByteArray())
        val api = FakeReleases(exists = true)
        val report = ReleasePublisher(api.net, "t0ken", repo).publish("world-state-staging", "t", "n", null, three)
        assertEquals(listOf(FLAGS_NAME, "v1.ticker.json", MANIFEST_NAME), report.published)
        assertEquals("upload $MANIFEST_NAME.next", api.log.filter { it.startsWith("upload") }.last())
    }

    @Test
    fun anAssetIsReplacedByUploadingFirstThenSwappingItIn() {
        val api = FakeReleases(exists = true, existing = mapOf(FLAGS_NAME to 1L, "$FLAGS_NAME.next" to 2L))
        ReleasePublisher(api.net, "t0ken", repo).publish("world-state-staging", "t", "n", null, listOf(FLAGS_NAME to "{}".toByteArray()))
        assertEquals(
            listOf("delete $FLAGS_NAME.next", "upload $FLAGS_NAME.next", "delete $FLAGS_NAME", "rename $FLAGS_NAME.next -> $FLAGS_NAME"),
            api.log,
        )
        assertEquals(setOf(FLAGS_NAME), api.assets.keys)
    }

    @Test
    fun aRenameRefusedOnceIsRetriedOnceAndThenReported() {
        var patches = 0
        var pauses = 0
        val net = FakeTransport { call ->
            val path = call.url.substringAfter(".com")
            when {
                call.method == "GET" -> json(200, """{"id":42,"assets":[]}""")
                call.method == "PATCH" && "/releases/assets/" in path -> { patches++; json(422, """{"message":"already_exists"}""") }
                call.method == "PATCH" -> json(200, "{}")
                call.method == "POST" -> json(201, """{"id":7}""")
                else -> throw AssertionError("unexpected ${call.method} $path")
            }
        }
        try {
            ReleasePublisher(net, "t0ken", repo, pause = { pauses++ }).publish("world-state-staging", "t", "n", null, files.take(1))
            fail("a second refusal should be reported")
        } catch (e: PublishError) {
            assertTrue(e.message!!, e.message!!.contains("422"))
        }
        assertEquals(2, patches)
        assertEquals(1, pauses)
    }

    // An upload that breaks off leaves a file GitHub keeps in the state "starter". The release's own list does not
    // show it. GitHub refuses the name of a file that is uploaded; whether it refuses such a file's was not seen (on
    // 2026-12-27 the run after one saved at its first try). Where it does, the publisher finds the file in the
    // release's list of assets, deletes it and uploads again (DEV-48).
    @Test
    fun aFileLeftHalfUploadedByAnEarlierRunIsClearedAndTheUploadMadeOnceMore() {
        val api = FakeReleases(exists = true, existing = mapOf(FLAGS_NAME to 1L))
        api.starters["$FLAGS_NAME.next"] = 2L
        var pauses = 0
        ReleasePublisher(api.net, "t0ken", repo, pause = { pauses++ }).publish("world-state-staging", "t", "n", null, listOf(FLAGS_NAME to "{}".toByteArray()))
        assertEquals(
            listOf("refused $FLAGS_NAME.next", "list", "delete $FLAGS_NAME.next", "upload $FLAGS_NAME.next", "delete $FLAGS_NAME", "rename $FLAGS_NAME.next -> $FLAGS_NAME"),
            api.log,
        )
        assertEquals(listOf(setOf(FLAGS_NAME), emptySet<String>()), listOf(api.assets.keys.toSet(), api.starters.keys.toSet()))
        assertEquals(1, pauses)
    }

    // The same when it is this run's own upload that gets no answer: whether the file arrived is not known, so
    // what stands under its name is deleted, and the upload is made again. The later try goes out apart: on a
    // connection of its own, with longer for the answer to begin (DEV-49).
    @Test
    fun anUploadThatGetsNoAnswerIsMadeOnceMore() {
        val api = FakeReleases(exists = true, existing = mapOf(FLAGS_NAME to 1L))
        api.breakOff = 1
        var pauses = 0
        ReleasePublisher(api.net, "t0ken", repo, pause = { pauses++ }).publish("world-state-staging", "t", "n", null, listOf(FLAGS_NAME to "{}".toByteArray()))
        assertEquals(
            listOf("broke off $FLAGS_NAME.next", "list", "delete $FLAGS_NAME.next", "upload $FLAGS_NAME.next", "delete $FLAGS_NAME", "rename $FLAGS_NAME.next -> $FLAGS_NAME"),
            api.log,
        )
        assertEquals(listOf(setOf(FLAGS_NAME), emptySet<String>()), listOf(api.assets.keys.toSet(), api.starters.keys.toSet()))
        assertEquals(1, pauses)
        assertEquals(listOf(null, Duration.ofSeconds(180)), uploadsOf(api))
    }

    // On 2026-12-27 production's second try, five seconds after the first and through the same client, got no
    // answer either, and the run's work was lost. There is a third try, half a minute later (DEV-49).
    @Test
    fun anUploadThatGetsNoAnswerTwiceIsMadeAThirdTime() {
        val api = FakeReleases(exists = true, existing = mapOf(FLAGS_NAME to 1L))
        api.breakOff = 2
        val pauses = mutableListOf<Long>()
        ReleasePublisher(api.net, "t0ken", repo, pause = { pauses += it }).publish("world-state-staging", "t", "n", null, listOf(FLAGS_NAME to "{}".toByteArray()))
        assertEquals(
            listOf(
                "broke off $FLAGS_NAME.next", "list", "delete $FLAGS_NAME.next", "broke off $FLAGS_NAME.next", "list", "delete $FLAGS_NAME.next",
                "upload $FLAGS_NAME.next", "delete $FLAGS_NAME", "rename $FLAGS_NAME.next -> $FLAGS_NAME",
            ),
            api.log,
        )
        assertEquals(listOf(setOf(FLAGS_NAME), emptySet<String>()), listOf(api.assets.keys.toSet(), api.starters.keys.toSet()))
        assertEquals(listOf(5_000L, 30_000L), pauses)
        assertEquals(listOf(null, Duration.ofSeconds(180), Duration.ofSeconds(180)), uploadsOf(api))
    }

    // A third silence is reported, and the file that was there stands: it is deleted only once its replacement is up.
    @Test
    fun anUploadThatFailsThreeTimesIsReportedAndTheOldFileStands() {
        val api = FakeReleases(exists = true, existing = mapOf(FLAGS_NAME to 1L))
        api.breakOff = 3
        val pauses = mutableListOf<Long>()
        try {
            ReleasePublisher(api.net, "t0ken", repo, pause = { pauses += it }).publish("world-state-staging", "t", "n", null, listOf(FLAGS_NAME to "{}".toByteArray()))
            fail("a third silence should be reported")
        } catch (e: PublishError) {
            assertTrue(e.message!!, e.message!!.contains("did not answer") && e.message!!.endsWith("(tried three times)"))
        }
        assertEquals(
            listOf("broke off $FLAGS_NAME.next", "list", "delete $FLAGS_NAME.next", "broke off $FLAGS_NAME.next", "list", "delete $FLAGS_NAME.next", "broke off $FLAGS_NAME.next"),
            api.log,
        )
        assertEquals(mapOf(FLAGS_NAME to 1L), api.assets.toMap())
        assertEquals(listOf(5_000L, 30_000L), pauses)
    }

    /** How each upload went out: null through the client's kept connection, else apart, with how long it waits. */
    private fun uploadsOf(api: FakeReleases): List<Duration?> =
        api.net.calls.filter { it.method == "POST" && "/assets?name=" in it.url }.map { it.apart }

    // Only a name in the way or a silence is worth a second try: any other answer is reported at once.
    @Test
    fun anUploadRefusedForAnotherReasonIsNotTriedAgain() {
        var uploads = 0
        var pauses = 0
        val net = FakeTransport { call ->
            val path = call.url.substringAfter(".com")
            when {
                call.method == "GET" -> json(200, """{"id":42,"assets":[]}""")
                call.method == "PATCH" -> json(200, "{}")
                call.method == "POST" -> { uploads++; json(500, """{"message":"Server Error"}""") }
                else -> throw AssertionError("unexpected ${call.method} $path")
            }
        }
        try {
            ReleasePublisher(net, "t0ken", repo, pause = { pauses++ }).publish("world-state-staging", "t", "n", null, files.take(1))
            fail("expected the 500 to be reported")
        } catch (e: PublishError) {
            assertTrue(e.message!!, e.message!!.contains("answered 500"))
        }
        assertEquals(listOf(1, 0), listOf(uploads, pauses))
    }

    @Test
    fun thePublisherWillNotWriteToAnAppsRelease() {
        for (tag in listOf("latest", "nutrition-latest", "sky-latest", "desktop-latest")) {
            try {
                ReleasePublisher(NoNetwork, "t0ken", repo).publish(tag, "t", "n", null, files)
                fail("publishing to $tag must be refused")
            } catch (e: PublishError) {
                assertTrue(e.message!!.contains("only writes to World State's own releases"))
            }
        }
    }

    @Test
    fun anUnexpectedAnswerIsReportedWithItsStatus() {
        val net = FakeTransport { json(500, """{"message":"Server Error"}""") }
        try {
            ReleasePublisher(net, "t0ken", repo).publish("world-state-staging", "t", "n", null, files)
            fail("expected the 500 to be reported")
        } catch (e: PublishError) {
            assertTrue(e.message!!, e.message!!.contains("answered 500"))
        }
    }

    // The command line's refusals: each says why in a sentence, and none touches the network.

    private val clock = Clock.fixed(Instant.parse("2026-11-29T22:30:00Z"), ZoneOffset.UTC)

    private fun cli(env: Map<String, String>, vararg args: String, http: Transport = NoNetwork): Pair<Int, String> {
        val err = ByteArrayOutputStream()
        val code = Cli(env, http, clock, PrintStream(ByteArrayOutputStream()), PrintStream(err)).run(arrayOf(*args))
        return code to err.toString()
    }

    private fun payloadDir() = Files.createTempDirectory("ws-pub").also {
        Files.writeString(it.resolve(MANIFEST_NAME), "{}")
    }

    @Test
    fun publishWithNoTokenRefusesInASentence() {
        val (code, err) = cli(mapOf("GITHUB_REPOSITORY" to repo), "publish", "--env", "staging", "--dir", payloadDir().toString())
        assertEquals(3, code)
        assertTrue(err, err.contains("there is no GITHUB_TOKEN"))
    }

    @Test
    fun publishWithNoRepositoryRefuses() {
        val (code, err) = cli(mapOf("GITHUB_TOKEN" to "t0ken"), "publish", "--env", "staging", "--dir", payloadDir().toString())
        assertEquals(3, code)
        assertTrue(err, err.contains("GITHUB_REPOSITORY"))
    }

    @Test
    fun publishWithNothingToPublishRefuses() {
        val empty = Files.createTempDirectory("ws-empty").toString()
        val (code, err) = cli(mapOf("GITHUB_TOKEN" to "t0ken", "GITHUB_REPOSITORY" to repo), "publish", "--env", "staging", "--dir", empty)
        assertEquals(3, code)
        assertTrue(err, err.contains("Run health first"))
    }

    @Test
    fun aBadCommandLinePrintsUsage() {
        assertEquals(2, cli(emptyMap()).first)
        assertEquals(2, cli(emptyMap(), "health", "--env").first)
        assertEquals(2, cli(emptyMap(), "dance").first)
        val (code, err) = cli(emptyMap(), "health", "--env", "qa", "--out", "x")
        assertEquals(2, code)
        assertTrue(err, err.contains("There is no 'qa' environment"))
    }

    @Test
    fun healthWithNoTokenStillWritesItsPayloads() {
        val dir = Files.createTempDirectory("ws-cli-health")
        // Only GDELT's file list, which needs no key, is fetched (DEV-07).
        val (code, _) = cli(emptyMap(), "health", "--env", "staging", "--out", dir.toString(), http = gdeltFileListOnly("20261129221500"))
        assertEquals(0, code)
        assertTrue(Files.readString(dir.resolve(MANIFEST_NAME)).contains("SKIPPED"))
    }

    @Test
    fun removeDeletesOnlyTheNamedAssetsThatAreThere() {
        val api = FakeReleases(exists = true, existing = mapOf("worldstate-2026-11-28.db.gz" to 1L, "worldstate.db.gz" to 2L))
        val removed = ReleasePublisher(api.net, "t0ken", repo).remove("world-state-staging", listOf("worldstate-2026-11-28.db.gz", "gone.db.gz"))
        assertEquals(listOf("worldstate-2026-11-28.db.gz"), removed)
        assertEquals(setOf("worldstate.db.gz"), api.assets.keys)
        try {
            ReleasePublisher(NoNetwork, "t0ken", repo).remove("latest", listOf("app-release.apk"))
            fail("an app's release was written to")
        } catch (expected: PublishError) {
        }
    }

    // Each asset is uploaded under `.next` and served as what its final name says it is.
    @Test
    fun eachAssetIsServedAsWhatItIs() {
        val api = FakeReleases(exists = true)
        ReleasePublisher(api.net, "t0ken", repo).publish("world-state-staging", "t", "n", null, files + ("worldstate.db.gz" to byteArrayOf(31, -117)))
        val types = api.net.calls.filter { "/assets?name=" in it.url }.associate { it.url.substringAfter("name=") to it.headers["Content-Type"] }
        assertEquals(
            mapOf("$FLAGS_NAME.next" to "application/json", "worldstate.db.gz.next" to "application/gzip", "$MANIFEST_NAME.next" to "application/json"),
            types,
        )
        assertEquals("application/octet-stream", ReleasePublisher.contentType("notes.txt"))
    }
}

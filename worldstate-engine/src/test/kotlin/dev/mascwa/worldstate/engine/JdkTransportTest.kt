package dev.mascwa.worldstate.engine

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The real transport against a server on this machine (DEV-32). Its request timeout ends when a response's
 * headers arrive; a call's own limit bounds the body as well. On 2026-12-23 a model's service sent its headers
 * at once and then wrote for 15 to 27 minutes, and nothing ended the request.
 *
 * A call apart (DEV-49) has a connection of its own, speaks HTTP/1.1 and waits its own time for the answer to begin.
 */
class JdkTransportTest {

    private fun <T> withServer(handler: (HttpExchange) -> Unit, test: (String) -> T): T {
        val pool = Executors.newCachedThreadPool()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange -> handler(exchange) }
        server.executor = pool
        server.start()
        try {
            return test("http://127.0.0.1:${server.address.port}/")
        } finally {
            server.stop(0)
            pool.shutdownNow()
        }
    }

    /** Headers at once and one byte of body, then nothing until [release]; then the rest. */
    private fun stalls(release: CountDownLatch): (HttpExchange) -> Unit = { x ->
        x.sendResponseHeaders(200, 0)
        x.responseBody.write(' '.code)
        x.responseBody.flush()
        release.await(30, TimeUnit.SECONDS)
        runCatching { x.responseBody.write("{\"late\": true}".toByteArray()); x.close() }
    }

    @Test
    fun aCallWithItsOwnLimitIsNotLeftWaitingForASlowBody() {
        val release = CountDownLatch(1)
        try {
            withServer(stalls(release)) { url ->
                // The request timeout is generous, and met: the headers come at once.
                val transport = JdkTransport(Duration.ofSeconds(20))
                val started = System.nanoTime()
                assertThrows(SlowAnswer::class.java) {
                    transport.send(HttpCall("POST", url, body = "{}".toByteArray(), within = Duration.ofMillis(500)))
                }
                val took = Duration.ofNanos(System.nanoTime() - started)
                assertTrue("it gave up at its own limit, not when the server was done: $took", took >= Duration.ofMillis(450) && took < Duration.ofSeconds(10))
            }
        } finally {
            release.countDown()
        }
    }

    @Test
    fun aCallThatIsAnsweredInsideItsLimitIsReadWhole() {
        val answer = withServer({ x ->
            val body = "{\"ok\": true}".toByteArray()
            x.sendResponseHeaders(200, body.size.toLong())
            x.responseBody.use { it.write(body) }
        }) { url -> JdkTransport().send(HttpCall("POST", url, body = "{}".toByteArray(), within = Duration.ofSeconds(20))) }
        assertEquals(200 to "{\"ok\": true}", answer.status to answer.text())
    }

    // An upload that got no answer is made again apart (DEV-49). On 2026-12-27 two tries through the client's kept
    // connection, five seconds apart, both went unanswered for the transport's 60 seconds, and a run's work was lost.
    @Test
    fun aCallApartWaitsItsOwnTimeForTheAnswerToBegin() {
        val slow: (HttpExchange) -> Unit = { x ->
            x.requestBody.readAllBytes()
            Thread.sleep(600)
            val body = "{\"ok\": true}".toByteArray()
            x.sendResponseHeaders(201, body.size.toLong())
            x.responseBody.use { it.write(body) }
        }
        withServer(slow) { url ->
            val transport = JdkTransport(Duration.ofMillis(200))
            assertThrows(java.net.http.HttpTimeoutException::class.java) { transport.send(HttpCall("POST", url, body = ByteArray(1000))) }
            val answer = transport.send(HttpCall("POST", url, body = ByteArray(1000), apart = Duration.ofSeconds(20)))
            assertEquals(201 to "{\"ok\": true}", answer.status to answer.text())
        }
    }

    @Test
    fun aCallApartGoesOutOnAConnectionOfItsOwnOverHttp11() {
        // Each request's port on the client's side, and whether it offered to move to HTTP/2.
        val seen = java.util.concurrent.CopyOnWriteArrayList<Pair<Int, Boolean>>()
        val handler: (HttpExchange) -> Unit = { x ->
            seen += x.remoteAddress.port to (x.requestHeaders.getFirst("Upgrade") != null)
            val body = "{}".toByteArray()
            x.sendResponseHeaders(200, body.size.toLong())
            x.responseBody.use { it.write(body) }
        }
        withServer(handler) { url ->
            val transport = JdkTransport(Duration.ofSeconds(20))
            transport.send(HttpCall("GET", url))
            transport.send(HttpCall("GET", url))
            transport.send(HttpCall("GET", url, apart = Duration.ofSeconds(20)))
        }
        val (first, second, third) = seen.toList()
        // The baseline: the client keeps its connection, and offers HTTP/2 when it opens one.
        assertEquals("two plain calls share a connection: $seen", first.first, second.first)
        assertTrue("a plain call offers HTTP/2: $seen", first.second)
        // The call apart shares nothing with them and speaks HTTP/1.1 only.
        assertTrue("a call apart opens a connection of its own: $seen", third.first != second.first)
        assertTrue("a call apart does not offer HTTP/2: $seen", !third.second)
    }

    // Without a limit of its own a call waits for the body, as every download of a state file must.
    @Test
    fun aCallWithoutALimitWaitsForTheBody() {
        val release = CountDownLatch(1)
        val releaser = Executors.newSingleThreadScheduledExecutor()
        try {
            releaser.schedule({ release.countDown() }, 700, TimeUnit.MILLISECONDS)
            val answer = withServer(stalls(release)) { url -> JdkTransport(Duration.ofSeconds(20)).send(HttpCall("GET", url)) }
            assertEquals(200 to " {\"late\": true}", answer.status to answer.text())
        } finally {
            release.countDown()
            releaser.shutdownNow()
        }
    }
}

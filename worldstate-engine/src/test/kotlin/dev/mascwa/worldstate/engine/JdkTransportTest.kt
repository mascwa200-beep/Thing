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

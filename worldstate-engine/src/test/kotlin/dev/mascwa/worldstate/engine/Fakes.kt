package dev.mascwa.worldstate.engine

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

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

/** A clock a test can move forward. */
class MutableClock(var instant: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = instant
    fun advance(d: Duration) {
        instant = instant.plus(d)
    }
}

/** A fresh in-memory state file at the newest schema. */
fun migratedStore(): Store = Store.inMemory().also { Migrations.migrate(it) }

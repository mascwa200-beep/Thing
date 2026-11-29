package dev.mascwa.worldstate.engine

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

fun json(status: Int, body: String, headers: Map<String, List<String>> = emptyMap()) =
    HttpAnswer(status, headers, body.toByteArray())

/** The bundled files with [overrides] laid over them by name, for testing one layer at a time. */
fun layers(vararg overrides: Pair<String, String>): (String) -> String? {
    val map = overrides.toMap()
    return { name -> map[name] ?: ConfigLoader.resource(name) }
}

package dev.mascwa.worldstate.engine

import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** GitHub's REST API version, sent with every request to GitHub. */
internal const val GITHUB_API_VERSION = "2022-11-28"

/**
 * One HTTP request, as the engine describes it. Bodies are bytes because release assets are uploaded raw.
 *
 * [within] is a limit for the whole exchange, where the caller sets one (DEV-32). The transport's own timeout
 * ends when the response's headers arrive, and a model's service sends those at once and may then write for half
 * an hour. Past [within] the transport gives up and throws [SlowAnswer].
 */
class HttpCall(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val within: Duration? = null,
)

/** No whole answer inside a call's own limit ([HttpCall.within]): the headers may have come, the body did not end. */
class SlowAnswer(limit: Duration) : IOException("No whole answer within ${limit.toSeconds()} seconds.")

/** One HTTP answer. Header names are kept as the server sent them; [header] looks them up ignoring case. */
class HttpAnswer(
    val status: Int,
    val headers: Map<String, List<String>> = emptyMap(),
    val body: ByteArray = ByteArray(0),
) {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull()

    fun text(): String = body.toString(Charsets.UTF_8)

    val ok: Boolean get() = status in 200..299
}

/**
 * The engine's only way to reach the network.
 *
 * An interface so every test runs against a fake, and so no test can reach GitHub by accident: the
 * real transport is constructed in exactly one place, [Cli.main].
 */
fun interface Transport {
    fun send(call: HttpCall): HttpAnswer
}

/**
 * The JDK's HTTP client. Its default proxy selector honours the `https.proxyHost` system properties,
 * which is how a run behind a proxy reaches GitHub; a runner has none and connects directly.
 */
class JdkTransport(private val timeout: Duration = Duration.ofSeconds(60)) : Transport {
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(20))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    override fun send(call: HttpCall): HttpAnswer {
        val body = call.body?.let { HttpRequest.BodyPublishers.ofByteArray(it) }
            ?: HttpRequest.BodyPublishers.noBody()
        val builder = HttpRequest.newBuilder(URI.create(call.url))
            .timeout(timeout)
            .method(call.method, body)
        call.headers.forEach { (name, value) -> builder.header(name, value) }
        val request = builder.build()
        val limit = call.within
        val response = if (limit == null) client.send(request, HttpResponse.BodyHandlers.ofByteArray()) else {
            // `timeout` above is met as soon as the headers arrive. This bounds the body as well (DEV-32).
            val pending = client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
            try {
                pending.get(limit.toMillis(), TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                pending.cancel(true)
                throw SlowAnswer(limit)
            } catch (e: ExecutionException) {
                throw (e.cause as? Exception) ?: e
            }
        }
        return HttpAnswer(response.statusCode(), response.headers().map(), response.body())
    }
}

/**
 * At most [limit] characters of a response body, on one line, with the token taken out.
 *
 * Bodies are quoted into the manifest and the run log so a refusal can be read without re-running it.
 * GitHub does not echo a token back in an error, but the manifest is published, so this does not rely
 * on that.
 */
internal fun excerpt(text: String, token: String?, limit: Int = 300): String {
    var s = text.replace(Regex("\\s+"), " ").trim()
    if (!token.isNullOrEmpty()) s = s.replace(token, "[redacted]")
    s = withoutAccountIds(s)
    return if (s.length <= limit) s else s.take(limit) + "…"
}

private val ACCOUNT_FIELD = Regex("(\\\\?\")user_id(\\\\?\")\\s*:\\s*(\\\\?\")[^\"\\\\]*")
private val ACCOUNT_ID = Regex("\\buser_[A-Za-z0-9]{16,}")

/**
 * [text] without the account a provider's error names. OpenRouter ends a refusal with `"user_id":"user_…"`: that
 * is no key, but the state file that keeps these notes is published, and an account's id does not belong in it.
 * Refusals were kept with it from 2026-12-16 until 2026-12-19. The field is emptied in whatever form it stands
 * (cut short, or written inside another string), and an id standing alone goes too. It is taken out before the
 * text is cut to length, so no part of one is left at the cut.
 */
internal fun withoutAccountIds(text: String): String =
    ACCOUNT_ID.replace(
        ACCOUNT_FIELD.replace(text) { "${it.groupValues[1]}user_id${it.groupValues[2]}:${it.groupValues[3]}[removed]" },
        "user_[removed]",
    )

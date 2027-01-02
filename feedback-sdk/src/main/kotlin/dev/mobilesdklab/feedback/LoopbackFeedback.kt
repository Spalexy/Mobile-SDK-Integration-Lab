package dev.mobilesdklab.feedback

import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.Proxy
import java.util.concurrent.TimeUnit

/** A demo fixture on this device. The SDK never follows redirects or uses a proxy. */
class LoopbackFeedbackEndpoint(port: Int, fixture: String) {
    internal val url: HttpUrl

    init {
        require(fixture.matches(Regex("[a-z][a-z-]{0,31}")))
        url = HttpUrl.Builder().scheme("http").host("127.0.0.1").port(port)
            .addPathSegment("feedback").addPathSegment(fixture).build()
    }
}

internal enum class HttpFeedbackStatus {
    Accepted, Rejected, Unauthorized, RateLimited, ServerError, Uncertain,
}

internal data class HttpFeedbackResult(
    val status: HttpFeedbackStatus,
    val retryAfterSeconds: Int? = null,
)

internal object LoopbackFeedback {
    private const val RECEIPT_LIMIT_BYTES = 64L
    private const val JSON_WHITESPACE = " \t\n\r"

    private val client = OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            // OkHttp can automatically replay a 503 with Retry-After: 0.
            if (response.code == 503) response.newBuilder().removeHeader("Retry-After").build() else response
        }
        .callTimeout(3, TimeUnit.SECONDS)
        .build()

    fun submit(endpoint: LoopbackFeedbackEndpoint, attempt: SubmissionAttempt, complete: (HttpFeedbackResult) -> Unit): Call {
        val request = Request.Builder().url(endpoint.url)
            .header("Idempotency-Key", checkNotNull(attempt.key))
            .post(FormBody.Builder().add("rating", attempt.rating.toString()).add("comment", attempt.comment).build())
            .build()
        val call = client.newCall(request)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                complete(HttpFeedbackResult(HttpFeedbackStatus.Uncertain))
            }

            override fun onResponse(call: Call, response: Response) {
                val result = try {
                    response.use { decode(it) }
                } catch (_: IOException) {
                    HttpFeedbackResult(HttpFeedbackStatus.Uncertain)
                }
                complete(result)
            }
        })
        return call
    }

    private fun isAcceptedReceipt(receipt: String): Boolean {
        var index = 0
        fun skipWhitespace() {
            while (index < receipt.length && receipt[index] in JSON_WHITESPACE) index++
        }
        fun consume(token: String): Boolean {
            if (!receipt.startsWith(token, index)) return false
            index += token.length
            return true
        }

        skipWhitespace()
        if (!consume("{")) return false
        skipWhitespace()
        if (!consume("\"status\"")) return false
        skipWhitespace()
        if (!consume(":")) return false
        skipWhitespace()
        if (!consume("\"accepted\"")) return false
        skipWhitespace()
        if (!consume("}")) return false
        skipWhitespace()
        return index == receipt.length
    }

    private fun decode(response: Response): HttpFeedbackResult = when (response.code) {
        200 -> {
            // Read only a bounded prefix of the fixture receipt.
            val source = response.body?.source()
            val accepted = source != null && !source.request(RECEIPT_LIMIT_BYTES) &&
                isAcceptedReceipt(source.readUtf8())
            HttpFeedbackResult(if (accepted) HttpFeedbackStatus.Accepted else HttpFeedbackStatus.Uncertain)
        }
        400 -> HttpFeedbackResult(HttpFeedbackStatus.Rejected)
        401 -> HttpFeedbackResult(HttpFeedbackStatus.Unauthorized)
        429 -> HttpFeedbackResult(HttpFeedbackStatus.RateLimited,
            response.header("Retry-After")?.toIntOrNull()?.takeIf { it in 0..60 })
        500 -> HttpFeedbackResult(HttpFeedbackStatus.ServerError)
        else -> HttpFeedbackResult(HttpFeedbackStatus.Uncertain)
    }
}

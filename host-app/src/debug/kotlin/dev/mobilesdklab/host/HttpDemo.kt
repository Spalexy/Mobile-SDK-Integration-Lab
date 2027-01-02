package dev.mobilesdklab.host

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.mobilesdklab.feedback.LoopbackFeedbackEndpoint
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import java.io.IOException
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

internal class HttpDemo {
    val available = android.os.Build.VERSION.SDK_INT >= 24
    var failed by mutableStateOf(false)
        private set
    private var port by mutableStateOf<Int?>(null)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var started = false
    private var disposed = false
    private var server: MockWebServer? = null // Worker thread only.

    fun start() {
        if (started) return
        started = true
        worker.execute {
            val fixtureServer = MockWebServer()
            server = fixtureServer
            val fixtures = FeedbackFixtures()
            fixtureServer.bodyLimit = 0
            fixtureServer.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    // MockWebServer otherwise retains each RecordedRequest in its capture queue.
                    fixtureServer.takeRequest(0, TimeUnit.MILLISECONDS)
                    return fixtures.dispatch(request)
                }
            }
            try {
                fixtureServer.start(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), 0)
                val boundPort = fixtureServer.port
                main.post { if (!disposed) port = boundPort }
            } catch (_: IOException) {
                main.post { if (!disposed) failed = true }
            }
        }
    }

    fun endpoint(fixture: HttpFixture): LoopbackFeedbackEndpoint? =
        port?.let { LoopbackFeedbackEndpoint(it, fixture.route) }

    fun close() {
        disposed = true
        worker.execute {
            try {
                server?.close()
            } catch (_: IOException) {
                // The fixture is already unavailable to the host.
            }
        }
        worker.shutdown()
    }
}

internal class FeedbackFixtures {
    private val writes = mutableSetOf<UUID>()
    private val rateLimited = mutableSetOf<UUID>()
    val acceptedCount: Int @Synchronized get() = writes.size

    @Synchronized
    fun dispatch(request: RecordedRequest): MockResponse {
        val fixture = HttpFixture.entries.firstOrNull { request.path == "/feedback/${it.route}" }
            ?: return MockResponse().setResponseCode(404)
        if (request.method != "POST") return MockResponse().setResponseCode(405)
        val key = try {
            UUID.fromString(request.getHeader("Idempotency-Key").orEmpty())
        } catch (_: IllegalArgumentException) {
            return MockResponse().setResponseCode(400)
        }

        if (key in writes) return receipt()
        if (writes.size >= 512 || rateLimited.size >= 512) return MockResponse().setResponseCode(429)

        when (fixture) {
            HttpFixture.Rejected -> return MockResponse().setResponseCode(400)
            HttpFixture.Unauthorized -> return MockResponse().setResponseCode(401)
            HttpFixture.Error -> return MockResponse().setResponseCode(500)
            HttpFixture.RateLimited -> if (rateLimited.add(key)) {
                return MockResponse().setResponseCode(429).addHeader("Retry-After", "2")
            }
            else -> Unit
        }

        writes.add(key)
        return when (fixture) {
            HttpFixture.Timeout -> receipt().setHeadersDelay(4, TimeUnit.SECONDS)
            HttpFixture.InvalidReceipt -> receipt().setBody("{invalid")
            HttpFixture.InvalidWhitespaceReceipt -> receipt().setBody("\u00A0{\"status\":\"accepted\"}\u00A0")
            HttpFixture.Slow -> receipt().setHeadersDelay(1500, TimeUnit.MILLISECONDS)
            HttpFixture.Disconnect -> receipt().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
            else -> receipt()
        }
    }

    private fun receipt() = MockResponse().setHeader("Content-Type", "application/json")
        .setBody("""{"status":"accepted"}""")
}

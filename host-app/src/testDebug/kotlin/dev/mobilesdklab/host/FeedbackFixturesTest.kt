package dev.mobilesdklab.host

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.TimeUnit

class FeedbackFixturesTest {
    @Test
    fun ambiguousFixtureResponsesReplayWithoutAnotherWrite() {
        MockWebServer().use { server ->
            val fixtures = FeedbackFixtures()
            server.bodyLimit = 0
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    server.takeRequest(0, TimeUnit.MILLISECONDS)
                    return fixtures.dispatch(request)
                }
            }
            server.start(InetAddress.getByName("127.0.0.1"), 0)
            val client = OkHttpClient.Builder().retryOnConnectionFailure(false)
                .callTimeout(2, TimeUnit.SECONDS).build()

            fun send(route: String, key: String): Pair<Int, String> {
                val request = Request.Builder().url(server.url("/feedback/$route"))
                    .header("Idempotency-Key", key).post("rating=5".toRequestBody()).build()
                return client.newCall(request).execute().use { it.code to it.body!!.string() }
            }

            for ((index, route) in listOf("invalid-receipt", "disconnect", "timeout").withIndex()) {
                val key = UUID.randomUUID().toString()
                val initial = try {
                    send(route, key)
                } catch (_: IOException) {
                    null
                }
                assertEquals(if (route == "invalid-receipt") 200 to "{invalid" else null, initial)
                assertEquals(index + 1, fixtures.acceptedCount)
                assertEquals(200 to """{"status":"accepted"}""", send(route, key))
                assertEquals(index + 1, fixtures.acceptedCount)
            }
            assertEquals(6, server.requestCount)
        }
    }
}

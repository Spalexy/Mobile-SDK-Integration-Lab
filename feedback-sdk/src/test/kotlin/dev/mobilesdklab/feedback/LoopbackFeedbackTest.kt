package dev.mobilesdklab.feedback

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class LoopbackFeedbackTest {
    @Test
    fun statusAndTransportMatrixUsesOneRequestPerAttempt() {
        val receipt = """{"status":"accepted"}"""
        MockWebServer().use { server ->
            server.start(InetAddress.getByName("127.0.0.1"), 0)
            val endpoint = LoopbackFeedbackEndpoint(server.port, "test")
            val cases = listOf(
                MockResponse().setBody(receipt) to HttpFeedbackResult(HttpFeedbackStatus.Accepted),
                MockResponse().setResponseCode(400) to HttpFeedbackResult(HttpFeedbackStatus.Rejected),
                MockResponse().setResponseCode(401) to HttpFeedbackResult(HttpFeedbackStatus.Unauthorized),
                MockResponse().setResponseCode(429).addHeader("Retry-After", "2") to
                    HttpFeedbackResult(HttpFeedbackStatus.RateLimited, 2),
                MockResponse().setResponseCode(429).addHeader("Retry-After", "120") to
                    HttpFeedbackResult(HttpFeedbackStatus.RateLimited),
                MockResponse().setResponseCode(500) to HttpFeedbackResult(HttpFeedbackStatus.ServerError),
                MockResponse().setBody("{invalid") to HttpFeedbackResult(HttpFeedbackStatus.Uncertain),
                MockResponse().setBody(receipt).setHeadersDelay(500, TimeUnit.MILLISECONDS) to
                    HttpFeedbackResult(HttpFeedbackStatus.Accepted),
                MockResponse().setBody(receipt).setHeadersDelay(3500, TimeUnit.MILLISECONDS) to
                    HttpFeedbackResult(HttpFeedbackStatus.Uncertain),
                MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST) to
                    HttpFeedbackResult(HttpFeedbackStatus.Uncertain),
                MockResponse().setResponseCode(302).addHeader("Location", "http://127.0.0.1:${server.port}/unexpected") to
                    HttpFeedbackResult(HttpFeedbackStatus.Uncertain),
                MockResponse().setResponseCode(503).addHeader("Retry-After", "0") to
                    HttpFeedbackResult(HttpFeedbackStatus.Uncertain),
            )
            for ((index, pair) in cases.withIndex()) {
                val (response, expected) = pair
                server.enqueue(response)
                val results = LinkedBlockingQueue<HttpFeedbackResult>()
                LoopbackFeedback.submit(endpoint, SubmissionAttempt(5, "Synthetic + draft", "key-$index")) {
                    results.add(it)
                }
                assertEquals("case $index", expected, results.poll(5, TimeUnit.SECONDS))
                val request = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
                assertEquals("POST", request.method)
                assertEquals("/feedback/test", request.path)
                assertEquals("key-$index", request.getHeader("Idempotency-Key"))
                assertEquals("rating=5&comment=Synthetic%20%2B%20draft", request.body.readUtf8().replace("+", "%20"))
                assertEquals(index + 1, server.requestCount)
            }
        }
    }

    @Test
    fun canonicalReceiptAndJsonWhitespaceAreAccepted() {
        val receipt = """{"status":"accepted"}"""
        val cases = listOf(
            receipt,
            " \t\r\n$receipt\n\r\t ",
            "{\n\t\"status\" \r: \t\"accepted\"\n}",
            " ".repeat(42) + receipt,
        )
        MockWebServer().use { server ->
            server.start(InetAddress.getByName("127.0.0.1"), 0)
            val endpoint = LoopbackFeedbackEndpoint(server.port, "test")
            for ((index, body) in cases.withIndex()) {
                server.enqueue(MockResponse().setBody(body))
                val result = submitAndAwait(endpoint, SubmissionAttempt(5, "Synthetic", "accept-$index"))
                assertEquals("case $index", HttpFeedbackStatus.Accepted, result.status)
                checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
            }
        }
    }

    @Test
    fun invalidReceiptsReturnUncertain() {
        val receipt = """{"status":"accepted"}"""
        val cases = listOf(
            "non-breaking space at start" to "\u00A0$receipt",
            "vertical tab at end" to "$receipt\u000B",
            "non-breaking space inside" to "{\u00A0\"status\":\"accepted\"}",
            "vertical tab inside" to "{\"status\"\u000B:\"accepted\"}",
            "trailing data" to "$receipt trailing",
            "extra member" to """{"status":"accepted","extra":true}""",
            "malformed JSON" to "{invalid",
            "truncated JSON" to """{"status":"accepted"""",
            "wrong status" to """{"status":"rejected"}""",
            "wrong status case" to """{"status":"Accepted"}""",
            "empty body" to "",
            "whitespace-only body" to " \t\r\n",
            "64 bytes" to receipt + " ".repeat(43),
        )
        MockWebServer().use { server ->
            server.start(InetAddress.getByName("127.0.0.1"), 0)
            val endpoint = LoopbackFeedbackEndpoint(server.port, "test")
            for ((index, case) in cases.withIndex()) {
                val (name, body) = case
                server.enqueue(MockResponse().setBody(body))
                val result = submitAndAwait(endpoint, SubmissionAttempt(5, "Synthetic", "reject-$index"))
                assertEquals(name, HttpFeedbackStatus.Uncertain, result.status)
                checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
            }
        }
    }

    @Test
    fun nonJsonWhitespaceReceiptLeadsToUncertainRetryAndSingleSubmittedOnClose() {
        val receipt = """{"status":"accepted"}"""
        MockWebServer().use { server ->
            server.start(InetAddress.getByName("127.0.0.1"), 0)
            val endpoint = LoopbackFeedbackEndpoint(server.port, "test")
            server.enqueue(MockResponse().setBody("$receipt\u00A0"))
            server.enqueue(MockResponse().setBody(receipt))
            val outcomes = mutableListOf<FeedbackResult>()
            val interaction = checkNotNull(FeedbackSdk().open(endpoint, {}) { outcomes.add(it) })
            interaction.selectRating(4)
            interaction.updateComment("Synthetic")
            val first = checkNotNull(interaction.submit())
            val firstResult = submitAndAwait(endpoint, first)
            assertEquals(HttpFeedbackStatus.Uncertain, firstResult.status)
            interaction.completeHttp(first, firstResult)
            assertEquals(FeedbackState.Failed, interaction.state)
            assertTrue(interaction.draftLocked)
            assertFalse(interaction.updateComment("Changed"))
            interaction.selectRating(2)
            assertTrue(outcomes.isEmpty())

            val retry = checkNotNull(interaction.submit())
            assertEquals(first.key, retry.key)
            assertEquals(4, retry.rating)
            assertEquals("Synthetic", retry.comment)
            interaction.completeHttp(first, HttpFeedbackResult(HttpFeedbackStatus.Accepted))
            assertEquals(FeedbackState.Pending, interaction.state)
            val retryResult = submitAndAwait(endpoint, retry)
            assertEquals(HttpFeedbackStatus.Accepted, retryResult.status)
            interaction.completeHttp(retry, retryResult)
            assertEquals(FeedbackState.Succeeded, interaction.state)
            assertTrue(outcomes.isEmpty())
            assertTrue(interaction.close())
            assertEquals(listOf(FeedbackResult.Submitted), outcomes)

            val firstRequest = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
            val retryRequest = checkNotNull(server.takeRequest(1, TimeUnit.SECONDS))
            assertEquals(firstRequest.getHeader("Idempotency-Key"), retryRequest.getHeader("Idempotency-Key"))
            assertEquals(firstRequest.body.readUtf8(), retryRequest.body.readUtf8())
        }
    }

    @Test
    fun uncertainRetryPreservesKeyAndDraftAndIgnoresStaleResult() {
        val outcomes = mutableListOf<FeedbackResult>()
        val interaction = checkNotNull(FeedbackSdk().open(LoopbackFeedbackEndpoint(1234, "test"), {}) { outcomes.add(it) })
        interaction.selectRating(4)
        interaction.updateComment("Synthetic")
        val first = checkNotNull(interaction.submit())
        assertNull(interaction.submit())
        assertFalse(interaction.close())
        interaction.completeHttp(first, HttpFeedbackResult(HttpFeedbackStatus.Uncertain))
        assertFalse(interaction.updateComment("New draft"))
        interaction.selectRating(2)
        val retry = checkNotNull(interaction.submit())
        assertEquals(first.key, retry.key)
        assertEquals(4, retry.rating)
        assertEquals("Synthetic", retry.comment)
        interaction.completeHttp(first, HttpFeedbackResult(HttpFeedbackStatus.Accepted))
        assertEquals(FeedbackState.Pending, interaction.state)
        interaction.completeHttp(retry, HttpFeedbackResult(HttpFeedbackStatus.Accepted))
        assertTrue(outcomes.isEmpty())
        assertTrue(interaction.close())
        assertFalse(interaction.close())
        assertEquals(listOf(FeedbackResult.Submitted), outcomes)
    }

    @Test
    fun definitiveFailureAllowsEditAndRateLimitBlocksRetry() {
        val interaction = checkNotNull(FeedbackSdk().open(LoopbackFeedbackEndpoint(1234, "test"), {}) {})
        interaction.selectRating(4)
        val first = checkNotNull(interaction.submit())
        interaction.completeHttp(first, HttpFeedbackResult(HttpFeedbackStatus.RateLimited, 2))
        assertNull(interaction.submit())
        assertTrue(interaction.updateComment("New draft"))
        interaction.completeHttp(first, HttpFeedbackResult(HttpFeedbackStatus.Accepted))
        assertEquals(FeedbackState.Failed, interaction.state)
        assertTrue(interaction.close())

        val fresh = checkNotNull(FeedbackSdk().open(LoopbackFeedbackEndpoint(1234, "test"), {}) {})
        fresh.selectRating(4)
        val rejected = checkNotNull(fresh.submit())
        fresh.completeHttp(rejected, HttpFeedbackResult(HttpFeedbackStatus.Rejected))
        assertTrue(fresh.updateComment("New draft"))
        assertNotEquals(rejected.key, checkNotNull(fresh.submit()).key)
    }

    private fun submitAndAwait(endpoint: LoopbackFeedbackEndpoint, attempt: SubmissionAttempt): HttpFeedbackResult {
        val results = LinkedBlockingQueue<HttpFeedbackResult>()
        LoopbackFeedback.submit(endpoint, attempt) { results.add(it) }
        return checkNotNull(results.poll(5, TimeUnit.SECONDS))
    }
}

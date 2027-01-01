package com.usagemonitor.data

import com.usagemonitor.data.datasource.CodexUnauthorizedException
import com.usagemonitor.data.datasource.CodexDiagnosticsFailureEvent
import com.usagemonitor.data.datasource.CodexDiagnosticsRecorder
import com.usagemonitor.data.datasource.CodexDiagnosticsSuccessEvent
import com.usagemonitor.data.datasource.CodexSession
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.UsageAccountContext
import com.usagemonitor.domain.entity.UsageAccountKey
import com.usagemonitor.data.datasource.RemoteApiDataSource
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RemoteApiDataSourceCodexDiagnosticsTest {

    @Test
    fun `401 keeps the typed exception and the sanitized http record`() = runTest {
        val recorder = RecordingCodexDiagnosticsRecorder()
        val dataSource = RemoteApiDataSource(
            httpClient = jsonHttpClient {
                respond(
                    content = ByteReadChannel("""{"error":"expired"}"""),
                    status = HttpStatusCode.Unauthorized,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            },
            codexDiagnosticsRecorder = recorder
        )

        val failure = assertFailsWith<CodexUnauthorizedException> {
            dataSource.fetchCodexFiveHourUsage(sampleSession())
        }

        assertTrue(failure.message.orEmpty().startsWith("Codex HTTP 401: "), "mensagem sem o prefixo HTTP: ${failure.message}")
        assertEquals(1, recorder.failureEvents.size)
        val record = recorder.failureEvents.single()
        assertEquals("http_error", record.failureKind)
        assertEquals(401, record.statusCode)
    }

    @Test
    fun `503 keeps the plain http message and is not a sign-in failure`() = runTest {
        val dataSource = RemoteApiDataSource(
            httpClient = jsonHttpClient {
                respond(
                    content = ByteReadChannel("unavailable"),
                    status = HttpStatusCode.ServiceUnavailable,
                    headers = headersOf(HttpHeaders.ContentType, "text/plain")
                )
            }
        )

        val failure = assertFailsWith<IllegalStateException> {
            dataSource.fetchCodexFiveHourUsage(sampleSession())
        }

        assertEquals("Codex HTTP 503: unavailable", failure.message)
        assertTrue(failure !is CodexUnauthorizedException, "503 não é sessão recusada")
    }

    @Test
    fun `records sanitized success payload for Codex five hour endpoint`() = runTest {
        val recorder = RecordingCodexDiagnosticsRecorder()
        var requestedPath = ""
        var accountHeader = ""
        val dataSource = RemoteApiDataSource(
            httpClient = jsonHttpClient { request ->
                requestedPath = request.url.encodedPath
                accountHeader = request.headers["ChatGPT-Account-Id"].orEmpty()
                respond(
                    content = ByteReadChannel(
                        """
                        {
                          "plan_type": "plus",
                          "rate_limit": {
                            "allowed": true,
                            "limit_reached": false,
                            "primary_window": {
                              "used_percent": 1,
                              "limit_window_seconds": 18000,
                              "reset_after_seconds": 17940,
                              "reset_at": 1780610643
                            },
                            "secondary_window": {
                              "used_percent": 12,
                              "limit_window_seconds": 604800,
                              "reset_after_seconds": 580000,
                              "reset_at": 1781139417
                            }
                          }
                        }
                        """.trimIndent()
                    ),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            },
            codexDiagnosticsRecorder = recorder
        )

        val response = dataSource.fetchCodexFiveHourUsage(sampleSession())

        assertEquals("plus", response.planType)
        assertEquals(1, recorder.successEvents.size)
        assertTrue(recorder.failureEvents.isEmpty())
        assertEquals(1L, recorder.successEvents.single().primaryUsedPercent)
        assertEquals("/backend-api/wham/usage", requestedPath)
        assertEquals("test-workspace", accountHeader)
    }

    @Test
    fun `records sanitized success payload even when official response omits weekly window`() = runTest {
        val recorder = RecordingCodexDiagnosticsRecorder()
        val dataSource = RemoteApiDataSource(
            httpClient = jsonHttpClient {
                respond(
                    content = ByteReadChannel(
                        """
                        {
                          "plan_type": "plus",
                          "rate_limit": {
                            "allowed": true,
                            "limit_reached": false,
                            "primary_window": {
                              "used_percent": 21,
                              "limit_window_seconds": 18000,
                              "reset_after_seconds": 5400,
                              "reset_at": 1780610643
                            },
                            "secondary_window": null
                          }
                        }
                        """.trimIndent()
                    ),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            },
            codexDiagnosticsRecorder = recorder
        )

        val response = dataSource.fetchCodexFiveHourUsage(sampleSession())

        assertEquals("plus", response.planType)
        assertEquals(null, response.rateLimit.secondaryWindow)
        assertEquals(1, recorder.successEvents.size)
        assertTrue(recorder.failureEvents.isEmpty())
        assertEquals(21L, recorder.successEvents.single().primaryUsedPercent)
    }

    @Test
    fun `cancelled Codex request records no request_error`() = runTest {
        val recorder = RecordingCodexDiagnosticsRecorder()
        val requestStarted = CompletableDeferred<Unit>()
        val dataSource = RemoteApiDataSource(
            httpClient = jsonHttpClient {
                requestStarted.complete(Unit)
                awaitCancellation()
            },
            codexDiagnosticsRecorder = recorder
        )

        val call = launch { dataSource.fetchCodexFiveHourUsage(sampleSession()) }
        requestStarted.await()
        call.cancel()
        call.join()

        assertEquals(emptyList<CodexDiagnosticsFailureEvent>(), recorder.failureEvents)
    }

    @Test
    fun `records sanitized http failure for Codex`() = runTest {
        val recorder = RecordingCodexDiagnosticsRecorder()
        val dataSource = RemoteApiDataSource(
            httpClient = jsonHttpClient {
                respond(
                    content = ByteReadChannel(
                        """
                        <html>
                          Enable JavaScript and cookies to continue
                          Bearer secret-token
                          cap_sid=super-secret-cookie
                        </html>
                        """.trimIndent()
                    ),
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, "text/html")
                )
            },
            codexDiagnosticsRecorder = recorder
        )

        assertFailsWith<IllegalStateException> {
            dataSource.fetchCodexFiveHourUsage(sampleSession())
        }

        assertTrue(recorder.successEvents.isEmpty())
        assertEquals(1, recorder.failureEvents.size)
        val failure = recorder.failureEvents.single()
        assertEquals("http_error", failure.failureKind)
        assertEquals(403, failure.statusCode)
        assertEquals("Cloudflare challenge page returned by chatgpt.com", failure.message)
    }

    @Test
    fun `records parse failure without leaking credentials`() = runTest {
        val recorder = RecordingCodexDiagnosticsRecorder()
        val dataSource = RemoteApiDataSource(
            httpClient = jsonHttpClient {
                respond(
                    content = ByteReadChannel("""{"plan_type":"plus","rate_limit":"Bearer broken-token cap_sid=abc"}"""),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json")
                )
            },
            codexDiagnosticsRecorder = recorder
        )

        assertFailsWith<Throwable> {
            dataSource.fetchCodexFiveHourUsage(sampleSession())
        }

        assertTrue(recorder.successEvents.isEmpty())
        assertEquals(1, recorder.failureEvents.size)
        val failure = recorder.failureEvents.single()
        assertEquals("parse_error", failure.failureKind)
        assertTrue("Bearer broken-token" !in failure.message)
        assertTrue("cap_sid=abc" !in failure.message)
    }

    private fun jsonHttpClient(handler: io.ktor.client.engine.mock.MockRequestHandler): HttpClient {
        return HttpClient(MockEngine(handler)) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }
    }

    private fun sampleSession(): CodexSession {
        return CodexSession(
            accessToken = "test-access-token",
            capSid = "test-cap-sid",
            accountContext = UsageAccountContext(
                key = UsageAccountKey(
                    source = ApiSource.CODEX,
                    providerAccountId = "test-user",
                    workspaceId = "test-workspace"
                ),
                email = "test@example.com"
            )
        )
    }

    private class RecordingCodexDiagnosticsRecorder : CodexDiagnosticsRecorder {
        val successEvents = mutableListOf<CodexDiagnosticsSuccessEvent>()
        val failureEvents = mutableListOf<CodexDiagnosticsFailureEvent>()

        override fun recordSuccess(event: CodexDiagnosticsSuccessEvent) {
            successEvents += event
        }

        override fun recordFailure(event: CodexDiagnosticsFailureEvent) {
            failureEvents += event
        }
    }
}

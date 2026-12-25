package com.usagemonitor.data.datasource

import com.usagemonitor.domain.entity.RateLimitedException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.fromHttpToGmtDate
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * O `Retry-After` como espera (RFC 9110 §10.2.3): segundos inteiros ou data HTTP.
 * Nulo quando ausente ou ilegível — quem decide a espera é `rateLimitBackoff`, e
 * valor que não se consegue ler não pode virar "zero, tente já".
 */
internal fun parseRetryAfter(value: String?, now: Instant): Duration? {
    val trimmed = value?.trim().orEmpty()
    if (trimmed.isEmpty()) {
        return null
    }
    trimmed.toLongOrNull()?.let { seconds ->
        return if (seconds >= 0) seconds.seconds else null
    }
    val date = runCatching { trimmed.fromHttpToGmtDate() }.getOrNull() ?: return null
    val wait = (date.timestamp - now.toEpochMilliseconds()).milliseconds
    return wait.coerceAtLeast(Duration.ZERO)
}

/**
 * Lança [RateLimitedException] quando [response] é um 429. O `Retry-After` é lido antes
 * do corpo: corpo ilegível não pode derrubar a espera.
 */
internal suspend fun throwIfRateLimited(response: HttpResponse, sourceName: String, now: Instant = Clock.System.now()) {
    if (response.status != HttpStatusCode.TooManyRequests) {
        return
    }
    val retryAfter = parseRetryAfter(response.headers[HttpHeaders.RetryAfter], now)
    val body = readBodyOrNull(response)
    val status = response.status.value
    val message = if (body == null) "$sourceName HTTP $status" else "$sourceName HTTP $status: $body"
    throw RateLimitedException(message = message, retryAfter = retryAfter)
}

/** Corpo do 429, ou nulo quando a conexão cai no meio. Cancelamento sai sem ser engolido. */
private suspend fun readBodyOrNull(response: HttpResponse): String? =
    try {
        response.bodyAsText()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        null
    }

package com.usagemonitor.data.mapper

import com.usagemonitor.data.dto.AnthropicUsageResponse
import com.usagemonitor.data.dto.AnthropicUsageWindow
import com.usagemonitor.domain.entity.AnthropicQuotaLabels
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageNotice
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.entity.PeriodType
import com.usagemonitor.domain.entity.QuotaInfo
import com.usagemonitor.domain.entity.UsageUnit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.time.Instant
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

object AnthropicMapper {

    private const val MAX_CAPACITY_5H = 4500L
    private const val MAX_CAPACITY_7D = 45000L
    private const val SCALE = 100L
    private const val WEEKLY_SCOPED_KIND = "weekly_scoped"

    fun toUsageStats(response: AnthropicUsageResponse): ApiUsageStats {
        val credits = resolveExtraCredits(
            extraUsage = response.extraUsage,
            spend = response.spend
        )

        val quotas = buildList {
            // Sem janela de 5h na resposta (conta Ultra): a cota some, não vira 0%.
            val fiveHour = response.fiveHour
            if (fiveHour != null) {
                add(createQuota(
                    label = AnthropicQuotaLabels.FIVE_HOUR,
                    periodType = PeriodType.INTERVAL,
                    window = fiveHour,
                    maxCapacity = MAX_CAPACITY_5H,
                    windowLength = 5.hours
                ))
            }

            add(createQuota(
                label = AnthropicQuotaLabels.SEVEN_DAY,
                periodType = PeriodType.WEEKLY,
                window = response.sevenDay,
                maxCapacity = MAX_CAPACITY_7D,
                windowLength = 7.days
            ))

            addAll(weeklyScopedQuotas(response.limits))

            val extraCredits = credits.quota
            if (extraCredits != null) {
                add(extraCredits)
            }
        }

        // Cota de créditos ausente só vira aviso quando a própria resposta diz
        // que a conta tem créditos. Conta sem o recurso ligado não pode carregar
        // um alerta permanente por não ter o que exibir.
        val notices = if (credits.outcome.signalsFailure) {
            setOf(ApiUsageNotice.EXTRA_CREDITS_UNAVAILABLE)
        } else {
            emptySet()
        }

        return ApiUsageStats(
            source = ApiSource.ANTHROPIC,
            apiName = "Anthropic",
            quotas = quotas,
            notices = notices
        )
    }

    /** Uma cota semanal por modelo; nome repetido fica com a primeira entrada válida da resposta. */
    private fun weeklyScopedQuotas(limits: JsonElement?): List<QuotaInfo> {
        val quotas = mutableListOf<QuotaInfo>()
        val seenNames = mutableSetOf<String>()
        // `limits` que não é array é ignorado inteiro; entrada ruim é descartada sozinha.
        for (element in (limits as? JsonArray).orEmpty()) {
            val entry = readWeeklyScopedEntry(element) ?: continue
            if (!seenNames.add(entry.name)) continue
            quotas.add(
                createQuota(
                    label = AnthropicQuotaLabels.weeklyScoped(entry.name),
                    periodType = PeriodType.WEEKLY,
                    window = AnthropicUsageWindow(utilization = entry.utilization, resetsAt = entry.resetsAt),
                    maxCapacity = MAX_CAPACITY_7D,
                    windowLength = 7.days
                )
            )
        }
        return quotas
    }

    /** `null` quando a entrada não é cota semanal por modelo utilizável ou tem campo de tipo errado. */
    private fun readWeeklyScopedEntry(element: JsonElement): WeeklyScopedEntry? {
        val entry = element as? JsonObject ?: return null
        try {
            if (readText(entry, "kind") != WEEKLY_SCOPED_KIND) return null
            val model = readObject(readObject(entry, "scope"), "model")
            val name = readText(model, "display_name")?.trim()
            val utilization = readNumber(entry, "percent_precise") ?: readNumber(entry, "percent")
            val resetsAt = readText(entry, "resets_at")
            if (name.isNullOrEmpty() || utilization == null || !isParseableInstant(resetsAt)) return null
            return WeeklyScopedEntry(name = name, utilization = utilization, resetsAt = resetsAt)
        } catch (malformed: MalformedLimitEntry) {
            return null
        }
    }

    /** Texto ausente ou `null` vira `null`; número, objeto ou array no lugar de texto descarta a entrada. */
    private fun readText(parent: JsonObject?, key: String): String? {
        val value = parent?.get(key) ?: return null
        if (value is JsonNull) return null
        val primitive = value as? JsonPrimitive ?: throw MalformedLimitEntry()
        if (!primitive.isString) throw MalformedLimitEntry()
        return primitive.content
    }

    /** Número JSON sem aspas. Número entre aspas (`"84"`) é tipo errado e descarta a entrada. */
    private fun readNumber(parent: JsonObject?, key: String): Double? {
        val value = parent?.get(key) ?: return null
        if (value is JsonNull) return null
        val primitive = value as? JsonPrimitive ?: throw MalformedLimitEntry()
        if (primitive.isString) throw MalformedLimitEntry()
        return primitive.doubleOrNull ?: throw MalformedLimitEntry()
    }

    private fun readObject(parent: JsonObject?, key: String): JsonObject? {
        val value = parent?.get(key) ?: return null
        if (value is JsonNull) return null
        return value as? JsonObject ?: throw MalformedLimitEntry()
    }

    private fun isParseableInstant(text: String?): Boolean {
        if (text == null) return true
        return try {
            Instant.parse(text)
            true
        } catch (invalid: IllegalArgumentException) {
            false
        }
    }

    private fun createQuota(
        label: String,
        periodType: PeriodType,
        window: AnthropicUsageWindow,
        maxCapacity: Long,
        windowLength: Duration
    ): QuotaInfo {
        val resetsAt = window.resetsAt
        val periodEndAt = if (resetsAt != null) {
            Instant.parse(resetsAt)
        } else {
            ANTHROPIC_UNKNOWN_RESET_AT
        }
        val used = window.utilization.toLong().coerceIn(0L, 100L)
        val rawUsed = (window.utilization * maxCapacity / 100).roundToLong()

        return QuotaInfo(
            label = label,
            used = used,
            total = SCALE,
            periodEndAt = periodEndAt,
            hasKnownResetAt = resetsAt != null,
            periodType = periodType,
            unit = UsageUnit.PERCENTAGE,
            rawUsed = rawUsed,
            rawTotal = maxCapacity,
            // A duração é o nome da janela na própria resposta; sem reset não há início.
            periodStartAt = if (resetsAt != null) periodEndAt - windowLength else null
        )
    }

    /** Entrada de `limits[]` já validada: nome do modelo, percentual e reset em texto ISO. */
    private class WeeklyScopedEntry(val name: String, val utilization: Double, val resetsAt: String?)

    /** Campo de `limits[]` com tipo errado; só `readWeeklyScopedEntry` captura, descartando a entrada. */
    private class MalformedLimitEntry : RuntimeException("campo de limits[] com tipo inesperado")
}

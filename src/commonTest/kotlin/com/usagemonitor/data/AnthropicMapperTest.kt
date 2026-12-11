package com.usagemonitor.data

import kotlin.time.Instant
import com.usagemonitor.data.dto.AnthropicExtraUsage
import com.usagemonitor.data.dto.AnthropicSpend
import com.usagemonitor.data.dto.AnthropicSpendAmount
import com.usagemonitor.data.dto.AnthropicUsageResponse
import com.usagemonitor.data.dto.AnthropicUsageWindow
import com.usagemonitor.data.mapper.AnthropicMapper
import com.usagemonitor.domain.entity.AnthropicQuotaLabels
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageNotice
import com.usagemonitor.domain.entity.PeriodType
import com.usagemonitor.domain.entity.QuotaBlockReason
import com.usagemonitor.domain.entity.UsageUnit
import com.usagemonitor.domain.entity.isExtraCreditsQuota
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnthropicMapperTest {

    private val sampleResponse = AnthropicUsageResponse(
        fiveHour = AnthropicUsageWindow(utilization = 15.0, resetsAt = "2025-01-01T05:00:00Z"),
        sevenDay = AnthropicUsageWindow(utilization = 5.0, resetsAt = "2025-01-07T00:00:00Z"),
    )

    @Test
    fun `maps apiName to Anthropic`() {
        assertEquals("Anthropic", AnthropicMapper.toUsageStats(sampleResponse).apiName)
    }

    @Test
    fun `maps source to Anthropic`() {
        assertEquals(ApiSource.ANTHROPIC, AnthropicMapper.toUsageStats(sampleResponse).source)
    }

    @Test
    fun `produces two quotas for five_hour and seven_day`() {
        val result = AnthropicMapper.toUsageStats(sampleResponse)
        assertEquals(2, result.quotas.size)
    }

    @Test
    fun `five_hour maps to INTERVAL with correct values`() {
        val quota = AnthropicMapper.toUsageStats(sampleResponse).quotas[0]
        assertEquals("Claude 5h", quota.label)
        assertEquals(PeriodType.INTERVAL, quota.periodType)
        assertEquals(15L, quota.used)
        assertEquals(100L, quota.total)
        assertEquals(UsageUnit.PERCENTAGE, quota.unit)
        assertEquals(675L, quota.rawUsed)
        assertEquals(4500L, quota.rawTotal)
    }

    @Test
    fun `seven_day maps to WEEKLY with correct values`() {
        val quota = AnthropicMapper.toUsageStats(sampleResponse).quotas[1]
        assertEquals("Claude 7d", quota.label)
        assertEquals(PeriodType.WEEKLY, quota.periodType)
        assertEquals(5L, quota.used)
        assertEquals(100L, quota.total)
        assertEquals(UsageUnit.PERCENTAGE, quota.unit)
        assertEquals(2250L, quota.rawUsed)
        assertEquals(45000L, quota.rawTotal)
    }

    @Test
    fun `parses ISO 8601 resets_at to Instant`() {
        val result = AnthropicMapper.toUsageStats(sampleResponse)
        assertEquals(
            "2025-01-01T05:00:00Z",
            result.quotas[0].periodEndAt.toString()
        )
        assertEquals(
            "2025-01-07T00:00:00Z",
            result.quotas[1].periodEndAt.toString()
        )
    }

    @Test
    fun `utilization 0 maps to used 0`() {
        val response = sampleResponse.copy(
            fiveHour = AnthropicUsageWindow(utilization = 0.0, resetsAt = "2025-01-01T05:00:00Z")
        )
        assertEquals(0L, AnthropicMapper.toUsageStats(response).quotas[0].used)
    }

    @Test
    fun `utilization 1 maps to used 1`() {
        val response = sampleResponse.copy(
            fiveHour = AnthropicUsageWindow(utilization = 1.0, resetsAt = "2025-01-01T05:00:00Z")
        )
        assertEquals(1L, AnthropicMapper.toUsageStats(response).quotas[0].used)
        assertEquals(45L, AnthropicMapper.toUsageStats(response).quotas[0].rawUsed)
    }

    @Test
    fun `deserializes null resets_at without failing`() {
        val json = Json { ignoreUnknownKeys = true }
        val payload = """
            {
              "five_hour": { "utilization": 0.0, "resets_at": null },
              "seven_day": { "utilization": 98.0, "resets_at": "2026-05-01T11:59:59.727703+00:00" }
            }
        """.trimIndent()

        val response = json.decodeFromString<AnthropicUsageResponse>(payload)

        assertEquals(null, response.fiveHour?.resetsAt)
        assertEquals("2026-05-01T11:59:59.727703+00:00", response.sevenDay.resetsAt)
    }

    @Test
    fun `keeps five_hour quota when resets_at is null`() {
        val response = sampleResponse.copy(
            fiveHour = AnthropicUsageWindow(utilization = 0.0, resetsAt = null)
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(2, result.quotas.size)
        assertEquals("Claude 5h", result.quotas.first().label)
        assertEquals(false, result.quotas.first().hasKnownResetAt)
    }

    @Test
    fun `keeps quotas even when no reset window is available`() {
        val response = AnthropicUsageResponse(
            fiveHour = AnthropicUsageWindow(utilization = 0.0, resetsAt = null),
            sevenDay = AnthropicUsageWindow(utilization = 0.0, resetsAt = null)
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(2, result.quotas.size)
        assertEquals(false, result.quotas.all { quota -> quota.hasKnownResetAt })
    }

    @Test
    fun `produces no credits quota when extra_usage is absent`() {
        val result = AnthropicMapper.toUsageStats(sampleResponse)

        assertEquals(2, result.quotas.size)
        assertNull(result.quotas.firstOrNull { quota -> quota.isExtraCreditsQuota })
        // Nenhuma das duas fontes indica créditos: a ausência é a resposta certa
        // e avisar transformaria o estado normal num alerta permanente.
        assertEquals(emptySet(), result.notices)
    }

    @Test
    fun `produces no credits quota when extra_usage is disabled`() {
        // Payload real das contas sem créditos: tudo nulo além de is_enabled.
        val response = sampleResponse.copy(
            extraUsage = AnthropicExtraUsage(
                isEnabled = false,
                monthlyLimit = null,
                usedCredits = null,
                utilization = null,
                currency = null,
                decimalPlaces = null,
                creditsEverEnabled = false
            )
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(2, result.quotas.size)
        assertNull(result.quotas.firstOrNull { quota -> quota.isExtraCreditsQuota })
        assertEquals(emptySet(), result.notices)
    }

    @Test
    fun `maps enabled extra_usage to a third quota in the account currency`() {
        val json = Json { ignoreUnknownKeys = true }
        val payload = """
            {
              "five_hour": { "utilization": 21.5, "resets_at": "2026-08-11T20:00:00Z" },
              "seven_day": { "utilization": 50.0, "resets_at": "2026-08-15T20:00:00Z" },
              "extra_usage": {
                "is_enabled": true,
                "monthly_limit": 55000,
                "used_credits": 32784.0,
                "utilization": 59.60727272727273,
                "currency": "BRL",
                "decimal_places": 2,
                "disabled_reason": null,
                "user_disabled": false,
                "spend_limit_reached": false,
                "credits_ever_enabled": true,
                "daily": null,
                "weekly": null
              },
              "spend": {
                "used": { "amount_minor": 32784, "currency": "BRL", "exponent": 2 },
                "limit": { "amount_minor": 55000, "currency": "BRL", "exponent": 2 },
                "percent": 60,
                "severity": "normal",
                "enabled": true,
                "disabled_reason": null,
                "cap": { "money": { "amount_minor": 55000, "currency": "BRL", "exponent": 2 }, "credits": null },
                "balance": null,
                "auto_reload": null,
                "can_purchase_credits": false,
                "can_toggle": false
              }
            }
        """.trimIndent()

        val response = json.decodeFromString<AnthropicUsageResponse>(payload)
        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(3, result.quotas.size)

        val credits = result.quotas[2]
        assertEquals(AnthropicQuotaLabels.EXTRA_CREDITS, credits.label)
        assertEquals(PeriodType.REPORTED, credits.periodType)
        assertEquals(UsageUnit.PERCENTAGE, credits.unit)
        // utilization 59,607% arredondado; os valores exatos ficam nos brutos.
        assertEquals(60L, credits.used)
        assertEquals(100L, credits.total)
        assertEquals(32784L, credits.rawUsed)
        assertEquals(55000L, credits.rawTotal)
        assertEquals("BRL", credits.currencyCode)
        assertEquals(false, credits.hasKnownResetAt)
    }

    @Test
    fun `falls back to the spend currency when extra_usage omits it`() {
        val response = sampleResponse.copy(
            extraUsage = AnthropicExtraUsage(
                isEnabled = true,
                monthlyLimit = 55000L,
                usedCredits = 32784.0,
                utilization = 59.60727272727273,
                currency = null
            ),
            spend = AnthropicSpend(
                used = AnthropicSpendAmount(amountMinor = 32784L, currency = "BRL", exponent = 2),
                limit = AnthropicSpendAmount(amountMinor = 55000L, currency = "BRL", exponent = 2),
                percent = 60.0,
                enabled = true
            )
        )

        val credits = AnthropicMapper.toUsageStats(response).quotas[2]

        assertEquals("BRL", credits.currencyCode)
    }

    @Test
    fun `ignores enabled extra_usage without a monthly limit`() {
        val response = sampleResponse.copy(
            extraUsage = AnthropicExtraUsage(
                isEnabled = true,
                monthlyLimit = null,
                usedCredits = 0.0
            )
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(2, result.quotas.size)
        // A fonte se contradisse — disse que há créditos e não deu limite. Sem o
        // aviso isso ficaria indistinguível de uma conta sem o recurso.
        assertEquals(setOf(ApiUsageNotice.EXTRA_CREDITS_UNAVAILABLE), result.notices)
    }

    @Test
    fun `builds the credits quota from spend when extra_usage loses the monthly limit`() {
        val response = sampleResponse.copy(
            extraUsage = AnthropicExtraUsage(
                isEnabled = true,
                monthlyLimit = null,
                usedCredits = null,
                utilization = null,
                creditsEverEnabled = true
            ),
            spend = AnthropicSpend(
                used = AnthropicSpendAmount(amountMinor = 55134L, currency = "BRL", exponent = 2),
                limit = AnthropicSpendAmount(amountMinor = 57000L, currency = "BRL", exponent = 2),
                percent = 97.0,
                enabled = true
            )
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(3, result.quotas.size)
        val credits = result.quotas[2]
        assertEquals(AnthropicQuotaLabels.EXTRA_CREDITS, credits.label)
        assertEquals(97L, credits.used)
        assertEquals(55134L, credits.rawUsed)
        assertEquals(57000L, credits.rawTotal)
        assertEquals("BRL", credits.currencyCode)
        // A linha sobreviveu pela fonte redundante: não há falha a avisar.
        assertEquals(emptySet(), result.notices)
    }

    @Test
    fun `builds the credits quota from spend when extra_usage is absent entirely`() {
        val response = sampleResponse.copy(
            spend = AnthropicSpend(
                used = AnthropicSpendAmount(amountMinor = 1250L, currency = "USD", exponent = 2),
                limit = AnthropicSpendAmount(amountMinor = 5000L, currency = "USD", exponent = 2),
                percent = 25.0,
                enabled = true
            )
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(3, result.quotas.size)
        assertEquals(25L, result.quotas[2].used)
        assertEquals("USD", result.quotas[2].currencyCode)
        assertEquals(emptySet(), result.notices)
    }

    @Test
    fun `refuses money with an exponent the UI cannot format`() {
        val response = sampleResponse.copy(
            extraUsage = AnthropicExtraUsage(
                isEnabled = true,
                monthlyLimit = null,
                creditsEverEnabled = true
            ),
            spend = AnthropicSpend(
                // JPY não tem casas decimais: formatar como centavos dividiria
                // o valor por cem e mostraria um número cem vezes menor.
                used = AnthropicSpendAmount(amountMinor = 5000L, currency = "JPY", exponent = 0),
                limit = AnthropicSpendAmount(amountMinor = 20000L, currency = "JPY", exponent = 0),
                percent = 25.0,
                enabled = true
            )
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(2, result.quotas.size)
        assertEquals(setOf(ApiUsageNotice.EXTRA_CREDITS_UNAVAILABLE), result.notices)
    }

    @Test
    fun `keeps extra_usage as the primary source when both are complete`() {
        // spend traz números levemente diferentes de propósito: quem manda é
        // extra_usage, cujo utilization não vem arredondado.
        val response = sampleResponse.copy(
            extraUsage = AnthropicExtraUsage(
                isEnabled = true,
                monthlyLimit = 57000L,
                usedCredits = 55134.0,
                utilization = 96.72631578947369,
                currency = "BRL",
                creditsEverEnabled = true
            ),
            spend = AnthropicSpend(
                used = AnthropicSpendAmount(amountMinor = 40000L, currency = "USD", exponent = 2),
                limit = AnthropicSpendAmount(amountMinor = 50000L, currency = "USD", exponent = 2),
                percent = 80.0,
                enabled = true
            )
        )

        val credits = AnthropicMapper.toUsageStats(response).quotas[2]

        assertEquals(97L, credits.used)
        assertEquals(55134L, credits.rawUsed)
        assertEquals(57000L, credits.rawTotal)
        assertEquals("BRL", credits.currencyCode)
    }

    @Test
    fun `keeps the credits row when the server blocked extra_usage out of credits`() {
        // Payload real da conta sem saldo (probe em 2026-11-12): a linha some hoje.
        val response = sampleResponse.copy(
            extraUsage = AnthropicExtraUsage(
                isEnabled = false,
                monthlyLimit = 57000L,
                usedCredits = 0.0,
                utilization = 0.0,
                currency = "BRL",
                decimalPlaces = 2,
                disabledReason = "out_of_credits",
                userDisabled = false,
                spendLimitReached = false,
                creditsEverEnabled = true
            )
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(3, result.quotas.size)
        val credits = result.quotas[2]
        assertEquals(AnthropicQuotaLabels.EXTRA_CREDITS, credits.label)
        assertEquals(QuotaBlockReason.OUT_OF_CREDITS, credits.blockReason)
        assertEquals(57000L, credits.rawTotal)
        assertEquals("BRL", credits.currencyCode)
        // Bloqueio é estado da conta, não falha de leitura: nada a avisar.
        assertEquals(emptySet(), result.notices)
    }

    @Test
    fun `window start is the reset minus the window named by the response`() {
        val quotas = AnthropicMapper.toUsageStats(sampleResponse).quotas

        assertEquals(Instant.parse("2025-01-01T00:00:00Z"), quotas[0].periodStartAt)
        assertEquals(Instant.parse("2024-12-31T00:00:00Z"), quotas[1].periodStartAt)
    }

    @Test
    fun `omits five_hour quota when the response sends five_hour null`() {
        // Conta Ultra verificada: a Anthropic não tem janela de 5h para ela.
        val response = decodeUsage(
            """
            {
              "five_hour": null,
              "seven_day": { "utilization": 0.0, "resets_at": "2026-11-19T00:00:00Z" },
              "seven_day_sonnet": null
            }
            """.trimIndent()
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(listOf(AnthropicQuotaLabels.SEVEN_DAY), result.quotas.map { quota -> quota.label })
        assertEquals(emptySet(), result.notices)
    }

    @Test
    fun `keeps seven_day and credits when five_hour is null`() {
        val response = decodeUsage(
            """
            {
              "five_hour": null,
              "seven_day": { "utilization": 12.0, "resets_at": "2026-11-19T00:00:00Z" },
              "extra_usage": {
                "is_enabled": true,
                "monthly_limit": 55000,
                "used_credits": 6600.0,
                "utilization": 12.0,
                "currency": "BRL",
                "decimal_places": 2
              }
            }
            """.trimIndent()
        )

        val result = AnthropicMapper.toUsageStats(response)

        assertEquals(
            listOf(AnthropicQuotaLabels.SEVEN_DAY, AnthropicQuotaLabels.EXTRA_CREDITS),
            result.quotas.map { quota -> quota.label }
        )
        assertEquals(12L, result.quotas[0].used)
        assertEquals(12L, result.quotas[1].used)
    }

    // Fixture: entrada real de `limits[]` (conta com o modelo Fable) mais as entradas `session` e `weekly_all`.
    private val limitsPayload = """
        {
          "five_hour": { "utilization": 15.0, "resets_at": "2026-12-11T18:00:00+00:00" },
          "seven_day": { "utilization": 5.0, "resets_at": "2026-12-15T13:00:00+00:00" },
          "limits": [
            { "kind": "session", "group": "session", "percent": 2, "severity": "normal",
              "resets_at": "2026-12-11T18:00:00+00:00", "scope": null, "is_active": true, "percent_precise": 1.4 },
            { "kind": "weekly_all", "group": "weekly", "percent": 5, "severity": "normal",
              "resets_at": "2026-12-15T13:00:00+00:00", "scope": null, "is_active": false, "percent_precise": 5.0 },
            { "kind": "weekly_scoped", "group": "weekly", "percent": 0, "severity": "normal",
              "resets_at": "2026-12-15T13:00:00+00:00",
              "scope": { "model": { "id": null, "display_name": "Fable" }, "surface": null },
              "is_active": false, "percent_precise": 0 }
          ]
        }
    """.trimIndent()

    @Test
    fun `maps weekly_scoped entry to a Claude 7d quota named after the model`() {
        val result = AnthropicMapper.toUsageStats(decodeUsage(limitsPayload))

        assertEquals(
            listOf("Claude 5h", "Claude 7d", "Claude 7d Fable"),
            result.quotas.map { quota -> quota.label }
        )
        val fable = result.quotas.first { quota -> quota.label == "Claude 7d Fable" }
        assertEquals(0L, fable.used)
        assertEquals("2026-12-15T13:00:00Z", fable.periodEndAt.toString())
        assertEquals(PeriodType.WEEKLY, fable.periodType)
    }

    @Test
    fun `percent_precise wins over percent in weekly_scoped entry`() {
        val response = decodeUsage(
            """
            {
              "five_hour": null,
              "seven_day": { "utilization": 5.0, "resets_at": "2026-12-15T13:00:00Z" },
              "limits": [
                { "kind": "weekly_scoped", "percent": 2, "percent_precise": 1.4,
                  "resets_at": "2026-12-15T13:00:00Z", "scope": { "model": { "display_name": "Fable" } } }
              ]
            }
            """.trimIndent()
        )

        val fable = AnthropicMapper.toUsageStats(response).quotas.first { quota -> quota.label == "Claude 7d Fable" }

        assertEquals(1L, fable.used)
        assertEquals(630L, fable.rawUsed)
    }

    @Test
    fun `session and weekly_all entries add no quota`() {
        val result = AnthropicMapper.toUsageStats(decodeUsage(limitsPayload))

        assertEquals(3, result.quotas.size)
        assertEquals(
            listOf("Claude 5h", "Claude 7d", "Claude 7d Fable"),
            result.quotas.map { quota -> quota.label }
        )
    }

    @Test
    fun `absent or empty limits keep the same quotas as before`() {
        val withoutLimits = AnthropicMapper.toUsageStats(
            decodeUsage("""{ "five_hour": { "utilization": 15.0, "resets_at": null }, "seven_day": { "utilization": 5.0, "resets_at": null } }""")
        )
        val emptyLimits = AnthropicMapper.toUsageStats(
            decodeUsage("""{ "five_hour": { "utilization": 15.0, "resets_at": null }, "seven_day": { "utilization": 5.0, "resets_at": null }, "limits": [] }""")
        )

        assertEquals(listOf("Claude 5h", "Claude 7d"), withoutLimits.quotas.map { quota -> quota.label })
        assertEquals(withoutLimits.quotas, emptyLimits.quotas)
    }

    @Test
    fun `discards weekly_scoped entry without percent or with blank name`() {
        val response = decodeUsage(
            """
            {
              "five_hour": null,
              "seven_day": { "utilization": 5.0, "resets_at": "2026-12-15T13:00:00Z" },
              "limits": [
                { "kind": "weekly_scoped", "percent": null, "percent_precise": null,
                  "resets_at": "2026-12-15T13:00:00Z", "scope": { "model": { "display_name": "Opus" } } },
                { "kind": "weekly_scoped", "percent": 3, "resets_at": "2026-12-15T13:00:00Z",
                  "scope": { "model": { "display_name": "   " } } }
              ]
            }
            """.trimIndent()
        )

        assertEquals(listOf(AnthropicQuotaLabels.SEVEN_DAY), AnthropicMapper.toUsageStats(response).quotas.map { quota -> quota.label })
    }

    @Test
    fun `repeated weekly_scoped name is kept once with the first entry`() {
        val response = decodeUsage(
            """
            {
              "five_hour": null,
              "seven_day": { "utilization": 5.0, "resets_at": "2026-12-15T13:00:00Z" },
              "limits": [
                { "kind": "weekly_scoped", "percent": 10, "resets_at": "2026-12-15T13:00:00Z",
                  "scope": { "model": { "display_name": " Fable " } } },
                { "kind": "weekly_scoped", "percent": 80, "resets_at": "2026-12-15T13:00:00Z",
                  "scope": { "model": { "display_name": "Fable" } } }
              ]
            }
            """.trimIndent()
        )

        val fableQuotas = AnthropicMapper.toUsageStats(response).quotas.filter { quota -> quota.label == "Claude 7d Fable" }

        assertEquals(1, fableQuotas.size)
        assertEquals(10L, fableQuotas.single().used)
    }

    @Test
    fun `wrong-type limits entries are skipped and the valid Fable entry is kept`() {
        val response = decodeUsage(
            """
            {
              "five_hour": { "utilization": 15.0, "resets_at": "2026-12-15T13:00:00Z" },
              "seven_day": { "utilization": 5.0, "resets_at": "2026-12-15T13:00:00Z" },
              "limits": [
                { "kind": "weekly_scoped", "percent": "84", "resets_at": "2026-12-15T13:00:00Z",
                  "scope": { "model": { "display_name": "Opus" } } },
                { "kind": "weekly_scoped", "percent": 3, "resets_at": "2026-12-15T13:00:00Z",
                  "scope": "x" },
                { "kind": "weekly_scoped", "percent_precise": 0, "resets_at": "2026-12-15T13:00:00Z",
                  "scope": { "model": { "display_name": "Fable" } } }
              ]
            }
            """.trimIndent()
        )

        assertEquals(
            listOf("Claude 5h", "Claude 7d", "Claude 7d Fable"),
            AnthropicMapper.toUsageStats(response).quotas.map { quota -> quota.label }
        )
    }

    @Test
    fun `limits as object keeps only 5h and 7d`() {
        val response = decodeUsage(
            """
            {
              "five_hour": { "utilization": 15.0, "resets_at": "2026-12-15T13:00:00Z" },
              "seven_day": { "utilization": 5.0, "resets_at": "2026-12-15T13:00:00Z" },
              "limits": {}
            }
            """.trimIndent()
        )

        assertEquals(
            listOf("Claude 5h", "Claude 7d"),
            AnthropicMapper.toUsageStats(response).quotas.map { quota -> quota.label }
        )
    }

    @Test
    fun `unparseable resets_at in weekly_scoped entry is skipped before name dedup`() {
        val response = decodeUsage(
            """
            {
              "five_hour": { "utilization": 15.0, "resets_at": "2026-12-15T13:00:00Z" },
              "seven_day": { "utilization": 5.0, "resets_at": "2026-12-15T13:00:00Z" },
              "limits": [
                { "kind": "weekly_scoped", "percent": 10, "resets_at": "amanha",
                  "scope": { "model": { "display_name": "Fable" } } },
                { "kind": "weekly_scoped", "percent": 2, "resets_at": "2026-12-15T13:00:00Z",
                  "scope": { "model": { "display_name": "Fable" } } }
              ]
            }
            """.trimIndent()
        )

        val fableQuotas = AnthropicMapper.toUsageStats(response).quotas.filter { quota -> quota.label == "Claude 7d Fable" }

        assertEquals(1, fableQuotas.size)
        assertEquals(2L, fableQuotas.single().used)
    }

    @Test
    fun `limits as string keeps only 5h and 7d`() {
        val response = decodeUsage(
            """
            {
              "five_hour": { "utilization": 15.0, "resets_at": "2026-12-15T13:00:00Z" },
              "seven_day": { "utilization": 5.0, "resets_at": "2026-12-15T13:00:00Z" },
              "limits": "x"
            }
            """.trimIndent()
        )

        assertEquals(
            listOf("Claude 5h", "Claude 7d"),
            AnthropicMapper.toUsageStats(response).quotas.map { quota -> quota.label }
        )
    }

    private fun decodeUsage(payload: String): AnthropicUsageResponse {
        return Json { ignoreUnknownKeys = true }.decodeFromString<AnthropicUsageResponse>(payload)
    }

    @Test
    fun `window without reset has no start`() {
        val response = sampleResponse.copy(fiveHour = AnthropicUsageWindow(utilization = 1.0, resetsAt = null))

        assertNull(AnthropicMapper.toUsageStats(response).quotas[0].periodStartAt)
    }
}

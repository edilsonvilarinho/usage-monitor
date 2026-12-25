package com.usagemonitor.data

import com.usagemonitor.data.mapper.toCacheDto
import com.usagemonitor.data.mapper.toDomain
import com.usagemonitor.data.dto.DashboardCacheDto
import com.usagemonitor.domain.entity.AnthropicQuotaLabels
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageNotice
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.entity.ExtraCreditsBalance
import com.usagemonitor.domain.entity.PeriodType
import com.usagemonitor.domain.entity.QuotaBlockReason
import com.usagemonitor.domain.entity.QuotaInfo
import com.usagemonitor.domain.entity.UsageAccountContext
import com.usagemonitor.domain.entity.UsageAccountKey
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.domain.entity.UsageUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DashboardCacheMapperTest {

    private val fixedInstant = Instant.parse("2025-01-01T12:00:00Z")

    @Test
    fun `round trip keeps the banked reset count, zero included and unknown as null`() {
        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(codexStatsWithResets(0), codexStatsWithResets(1), codexStatsWithResets(null))
                .map { stats -> stats.toCacheDto() }
        ).toDomain()

        assertEquals(listOf(0, 1, null), restored.map { stats -> stats.bankedResetCount })
    }

    @Test
    fun `round trip keeps the extra credits balance, unlimited and unknown as null`() {
        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(
                codexStatsWithResets(null).copy(extraCredits = ExtraCreditsBalance(unlimited = false, amount = 12.5)),
                codexStatsWithResets(null).copy(extraCredits = ExtraCreditsBalance(unlimited = true, amount = null)),
                codexStatsWithResets(null)
            ).map { stats -> stats.toCacheDto() }
        ).toDomain()

        assertEquals(
            listOf(ExtraCreditsBalance(unlimited = false, amount = 12.5), ExtraCreditsBalance(unlimited = true, amount = null), null),
            restored.map { stats -> stats.extraCredits }
        )
    }

    @Test
    fun `cache written before the extra credits field reads as unknown`() {
        val legacyJson = """
            {"savedAtEpochMillis":${fixedInstant.toEpochMilliseconds()},"entries":[
              {"targetKey":"CODEX","source":"CODEX","apiName":"Codex",
               "quotas":[{"label":"Codex 5h","used":8,"total":100,
                 "periodEndAtEpochMillis":${fixedInstant.toEpochMilliseconds()},
                 "periodType":"INTERVAL","unit":"PERCENTAGE"}]}
            ]}
        """.trimIndent()

        val dto = Json { ignoreUnknownKeys = true; isLenient = true }.decodeFromString<DashboardCacheDto>(legacyJson)

        assertEquals(null, dto.toDomain().single().extraCredits)
    }

    private fun codexStatsWithResets(bankedResetCount: Int?): ApiUsageStats {
        return ApiUsageStats(
            source = ApiSource.CODEX,
            apiName = "Codex",
            quotas = listOf(
                QuotaInfo(
                    label = "Codex 5h",
                    used = 8L,
                    total = 100L,
                    periodEndAt = fixedInstant,
                    periodType = PeriodType.INTERVAL,
                    unit = UsageUnit.PERCENTAGE
                )
            ),
            bankedResetCount = bankedResetCount
        )
    }

    @Test
    fun `round trip preserves stats without account context`() {
        val original = ApiUsageStats(
            source = ApiSource.MINIMAX,
            apiName = "MiniMax",
            quotas = listOf(
                QuotaInfo(
                    label = "MiniMax-M*",
                    used = 2223L,
                    total = 4500L,
                    periodEndAt = fixedInstant,
                    unit = UsageUnit.REQUESTS,
                    rawUsed = 2223L,
                    rawTotal = 4500L
                )
            ),
            notices = setOf(ApiUsageNotice.SOURCE_UNSTABLE),
            // O plano sobrevive ao cache: sem isso o card aberto pelo cache
            // mostraria o plano só depois da primeira coleta.
            planLabel = "Token Plan"
        )

        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(original.toCacheDto())
        ).toDomain()

        assertEquals(1, restored.size)
        assertEquals(original.copy(fetchedAt = fixedInstant), restored.first())
    }

    @Test
    fun `round trip preserves stats with account context`() {
        val original = ApiUsageStats(
            source = ApiSource.ANTHROPIC,
            targetKey = UsageTargetKey(ApiSource.ANTHROPIC, "default"),
            apiName = "Anthropic",
            accountContext = UsageAccountContext(
                key = UsageAccountKey(
                    source = ApiSource.ANTHROPIC,
                    providerAccountId = "anthropic-user-a",
                    workspaceId = "anthropic-org-a"
                ),
                email = "account-a@example.com",
                workspaceName = "Org A"
            ),
            profileLabel = "Trabalho",
            quotas = listOf(
                QuotaInfo(
                    label = "Tokens",
                    used = 50000L,
                    total = 200000L,
                    periodEndAt = fixedInstant,
                    periodType = PeriodType.WEEKLY,
                    unit = UsageUnit.PERCENTAGE,
                    rawUsed = 50000L,
                    rawTotal = 200000L
                )
            )
        )

        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(original.toCacheDto())
        ).toDomain()

        assertEquals(1, restored.size)
        assertEquals(original.copy(fetchedAt = fixedInstant), restored.first())
    }

    @Test
    fun `round trip preserves empty observed activity cards`() {
        val originals = listOf(
            ApiUsageStats(
                source = ApiSource.OPENCODE,
                apiName = "OpenCode Zen Free",
                quotas = emptyList()
            ),
            ApiUsageStats(
                source = ApiSource.KILO,
                apiName = "Kilo Free",
                quotas = emptyList()
            )
        )

        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = originals.map { stats -> stats.toCacheDto() }
        ).toDomain()

        assertEquals(originals.map { it.copy(fetchedAt = fixedInstant) }, restored)
    }

    @Test
    fun `drops empty cards from sources that require quota data`() {
        val dto = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(
                com.usagemonitor.data.dto.ApiUsageStatsCacheDto(
                    targetKey = "MINIMAX",
                    source = "MINIMAX",
                    apiName = "MiniMax",
                    quotas = emptyList()
                )
            )
        )

        assertTrue(dto.toDomain().isEmpty())
    }

    @Test
    fun `round trip preserves stable Codex windows and account context`() {
        val original = ApiUsageStats(
            source = ApiSource.CODEX,
            targetKey = UsageTargetKey.forSource(ApiSource.CODEX),
            apiName = "Codex",
            accountContext = UsageAccountContext(
                key = UsageAccountKey(
                    source = ApiSource.CODEX,
                    providerAccountId = "codex-user-a",
                    workspaceId = "codex-workspace-a"
                ),
                email = "codex@example.com",
                workspaceName = "Codex Workspace"
            ),
            quotas = listOf(
                QuotaInfo(
                    label = "Codex 5h",
                    used = 23L,
                    total = 100L,
                    periodEndAt = fixedInstant,
                    periodType = PeriodType.INTERVAL,
                    unit = UsageUnit.PERCENTAGE
                ),
                QuotaInfo(
                    label = "Codex 7d",
                    used = 11L,
                    total = 100L,
                    periodEndAt = fixedInstant,
                    periodType = PeriodType.WEEKLY,
                    unit = UsageUnit.PERCENTAGE
                )
            )
        )

        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(original.toCacheDto())
        ).toDomain()

        assertEquals(listOf("Codex 5h", "Codex 7d"), restored.first().quotas.map { it.label })
        assertEquals(listOf(23L, 11L), restored.first().quotas.map { it.used })
        assertEquals(listOf(PeriodType.INTERVAL, PeriodType.WEEKLY), restored.first().quotas.map { it.periodType })
        assertEquals(original.accountContext, restored.first().accountContext)
        assertEquals(original.copy(fetchedAt = fixedInstant), restored.first())
    }

    @Test
    fun `round trip preserves a partial monthly Codex snapshot`() {
        val original = ApiUsageStats(
            source = ApiSource.CODEX,
            apiName = "Codex",
            quotas = listOf(
                QuotaInfo(
                    label = "Codex mensal",
                    used = 45L,
                    total = 100L,
                    periodEndAt = fixedInstant,
                    periodType = PeriodType.MONTHLY,
                    unit = UsageUnit.PERCENTAGE
                )
            )
        )

        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(original.toCacheDto())
        ).toDomain()

        assertEquals(original.copy(fetchedAt = fixedInstant), restored.single())
    }

    @Test
    fun `round trip preserves Codex reported fallback and notices`() {
        val original = ApiUsageStats(
            source = ApiSource.CODEX,
            apiName = "Codex",
            quotas = listOf(
                QuotaInfo(
                    label = "Codex atual",
                    used = 42L,
                    total = 100L,
                    periodEndAt = fixedInstant,
                    periodType = PeriodType.REPORTED,
                    unit = UsageUnit.PERCENTAGE
                ),
                QuotaInfo(
                    label = "Codex 7d",
                    used = 17L,
                    total = 100L,
                    periodEndAt = fixedInstant,
                    periodType = PeriodType.WEEKLY,
                    unit = UsageUnit.PERCENTAGE
                )
            ),
            notices = setOf(
                ApiUsageNotice.SOURCE_UNSTABLE,
                ApiUsageNotice.WEEKLY_QUOTA_UNAVAILABLE
            )
        )

        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(original.toCacheDto())
        ).toDomain()

        assertEquals(original.copy(fetchedAt = fixedInstant), restored.first())
    }

    @Test
    fun `round trip preserves the quota currency code`() {
        val original = ApiUsageStats(
            source = ApiSource.ANTHROPIC,
            targetKey = UsageTargetKey(ApiSource.ANTHROPIC, "default"),
            apiName = "Anthropic",
            quotas = listOf(
                QuotaInfo(
                    label = AnthropicQuotaLabels.EXTRA_CREDITS,
                    used = 60L,
                    total = 100L,
                    periodEndAt = fixedInstant,
                    hasKnownResetAt = false,
                    periodType = PeriodType.REPORTED,
                    unit = UsageUnit.PERCENTAGE,
                    rawUsed = 32784L,
                    rawTotal = 55000L,
                    currencyCode = "BRL"
                )
            )
        )

        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(original.toCacheDto())
        ).toDomain()

        assertEquals(1, restored.size)
        assertEquals(original.copy(fetchedAt = fixedInstant), restored.first())
        assertEquals("BRL", restored.first().quotas.first().currencyCode)
    }

    @Test
    fun `quotas cached before the currency code default to USD`() {
        val dto = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(
                com.usagemonitor.data.dto.ApiUsageStatsCacheDto(
                    targetKey = "DEEPSEEK",
                    source = "DEEPSEEK",
                    apiName = "DeepSeek",
                    quotas = listOf(
                        com.usagemonitor.data.dto.QuotaInfoCacheDto(
                            label = "Saldo",
                            used = 0L,
                            total = 385L,
                            periodEndAtEpochMillis = fixedInstant.toEpochMilliseconds(),
                            periodType = "INTERVAL",
                            unit = "CURRENCY_USD"
                        )
                    )
                )
            )
        )

        assertEquals("USD", dto.toDomain().first().quotas.first().currencyCode)
    }

    @Test
    fun `entries with unparseable enums are dropped instead of crashing`() {
        val dto = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(
                com.usagemonitor.data.dto.ApiUsageStatsCacheDto(
                    targetKey = "MINIMAX",
                    source = "MINIMAX",
                    apiName = "MiniMax",
                    quotas = listOf(
                        com.usagemonitor.data.dto.QuotaInfoCacheDto(
                            label = "Corrompido",
                            used = 1L,
                            total = 2L,
                            periodEndAtEpochMillis = fixedInstant.toEpochMilliseconds(),
                            periodType = "NAO_EXISTE",
                            unit = "REQUESTS"
                        )
                    )
                )
            )
        )

        assertTrue(dto.toDomain().isEmpty())
    }

    @Test
    fun `fetchedAt survives the round trip and older caches inherit savedAt`() {
        val fetchedAt = fixedInstant - kotlin.time.Duration.parse("2h")
        val original = ApiUsageStats(
            source = ApiSource.MINIMAX,
            apiName = "MiniMax",
            quotas = listOf(
                QuotaInfo(
                    label = "M2",
                    used = 1L,
                    total = 10L,
                    periodEndAt = fixedInstant,
                    periodType = PeriodType.INTERVAL,
                    unit = UsageUnit.REQUESTS
                )
            ),
            fetchedAt = fetchedAt
        )
        val entry = original.toCacheDto()

        val restored = DashboardCacheDto(fixedInstant.toEpochMilliseconds(), listOf(entry)).toDomain().single()
        val legacy = DashboardCacheDto(
            fixedInstant.toEpochMilliseconds(),
            listOf(entry.copy(fetchedAtEpochMillis = null))
        ).toDomain().single()

        assertEquals(fetchedAt, restored.fetchedAt)
        assertEquals(fixedInstant, legacy.fetchedAt)
    }

    @Test
    fun `round trip preserves the window start`() {
        val original = ApiUsageStats(
            source = ApiSource.MINIMAX,
            apiName = "MiniMax",
            quotas = listOf(
                QuotaInfo(
                    label = "MiniMax-M*",
                    used = 10L,
                    total = 100L,
                    periodEndAt = fixedInstant,
                    unit = UsageUnit.REQUESTS,
                    periodStartAt = Instant.parse("2025-01-01T07:00:00Z")
                )
            )
        )

        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(original.toCacheDto())
        ).toDomain()

        assertEquals(original.quotas.single().periodStartAt, restored.single().quotas.single().periodStartAt)
    }

    @Test
    fun `round trip preserves the credits block reason`() {
        val original = ApiUsageStats(
            source = ApiSource.ANTHROPIC,
            targetKey = UsageTargetKey(ApiSource.ANTHROPIC, "default"),
            apiName = "Anthropic",
            quotas = listOf(
                QuotaInfo(
                    label = AnthropicQuotaLabels.EXTRA_CREDITS,
                    used = 0L,
                    total = 100L,
                    periodEndAt = fixedInstant,
                    hasKnownResetAt = false,
                    periodType = PeriodType.REPORTED,
                    unit = UsageUnit.PERCENTAGE,
                    rawUsed = 0L,
                    rawTotal = 57000L,
                    currencyCode = "BRL",
                    blockReason = QuotaBlockReason.OUT_OF_CREDITS
                )
            )
        )

        val restored = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(original.toCacheDto())
        ).toDomain()

        assertEquals(QuotaBlockReason.OUT_OF_CREDITS, restored.single().quotas.single().blockReason)
    }

    @Test
    fun `unknown block reason name drops only the reason and keeps the quota`() {
        val dto = DashboardCacheDto(
            savedAtEpochMillis = fixedInstant.toEpochMilliseconds(),
            entries = listOf(
                com.usagemonitor.data.dto.ApiUsageStatsCacheDto(
                    targetKey = "ANTHROPIC",
                    source = "ANTHROPIC",
                    apiName = "Anthropic",
                    quotas = listOf(
                        com.usagemonitor.data.dto.QuotaInfoCacheDto(
                            label = AnthropicQuotaLabels.EXTRA_CREDITS,
                            used = 0L,
                            total = 100L,
                            periodEndAtEpochMillis = fixedInstant.toEpochMilliseconds(),
                            hasKnownResetAt = false,
                            periodType = "REPORTED",
                            unit = "PERCENTAGE",
                            blockReason = "MOTIVO_FUTURO"
                        )
                    )
                )
            )
        )

        val restored = dto.toDomain().single().quotas

        assertEquals(1, restored.size)
        assertEquals(null, restored.single().blockReason)
    }
}

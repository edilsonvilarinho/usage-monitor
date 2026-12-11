package com.usagemonitor.presentation.viewmodel

import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.entity.DeepSeekQuotaLabels
import com.usagemonitor.domain.entity.QuotaInfo
import com.usagemonitor.domain.entity.UsageUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class DeepSeekShownCurrencyTest {

    private val reset = Instant.parse("2026-12-31T00:00:00Z")

    private fun balance(currencyCode: String) = QuotaInfo(
        label = DeepSeekQuotaLabels.BALANCE,
        used = 0L,
        total = 1000L,
        periodEndAt = reset,
        hasKnownResetAt = false,
        unit = UsageUnit.CURRENCY_USD,
        currencyCode = currencyCode
    )

    @Test
    fun `success with deepseek cny balance returns CNY`() {
        val deepSeek = ApiUsageStats(
            source = ApiSource.DEEPSEEK,
            apiName = "DeepSeek",
            quotas = listOf(balance("CNY"))
        )

        assertEquals("CNY", deepSeekShownCurrency(UiState.Success(listOf(deepSeek))))
    }

    @Test
    fun `success without deepseek returns null`() {
        val minimax = ApiUsageStats(
            source = ApiSource.MINIMAX,
            apiName = "MiniMax",
            quotas = listOf(balance("USD"))
        )

        assertEquals(null, deepSeekShownCurrency(UiState.Success(listOf(minimax))))
    }

    @Test
    fun `loading returns null`() {
        assertEquals(null, deepSeekShownCurrency(UiState.Loading))
    }

    @Test
    fun `error returns null`() {
        assertEquals(null, deepSeekShownCurrency(UiState.Error(emptyList())))
    }
}

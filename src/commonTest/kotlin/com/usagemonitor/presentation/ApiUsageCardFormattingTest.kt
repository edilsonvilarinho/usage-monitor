package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.AnthropicQuotaLabels
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.CodexQuotaLabels
import com.usagemonitor.domain.entity.PeriodType
import com.usagemonitor.domain.entity.QuotaInfo
import com.usagemonitor.domain.entity.UsageUnit
import com.usagemonitor.presentation.ui.components.expandedQuotaTitle
import com.usagemonitor.presentation.ui.components.formatBrtDateTime
import com.usagemonitor.presentation.ui.components.refreshActionLabel
import com.usagemonitor.presentation.ui.components.formatCents
import com.usagemonitor.presentation.ui.components.formatCurrencyAmount
import com.usagemonitor.presentation.ui.components.orderQuotasForCard
import com.usagemonitor.presentation.ui.components.quotaDetailText
import com.usagemonitor.presentation.ui.components.resetLabel
import com.usagemonitor.presentation.ui.components.resetShortLabel
import com.usagemonitor.presentation.ui.components.riskDotTooltipSubtitle
import com.usagemonitor.domain.entity.QuotaRiskSummary
import com.usagemonitor.domain.entity.UsageRiskLevel
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ApiUsageCardFormattingTest {

    private val fixedInstant = Instant.parse("2026-08-11T20:00:00Z")

    private val fiveHourQuota = QuotaInfo(
        label = AnthropicQuotaLabels.FIVE_HOUR,
        used = 21L,
        total = 100L,
        periodEndAt = fixedInstant,
        periodType = PeriodType.INTERVAL,
        unit = UsageUnit.PERCENTAGE,
        rawUsed = 968L,
        rawTotal = 4500L
    )

    private val sevenDayQuota = fiveHourQuota.copy(
        label = AnthropicQuotaLabels.SEVEN_DAY,
        periodType = PeriodType.WEEKLY
    )

    private val monthlyQuota = fiveHourQuota.copy(
        label = "Codex mensal",
        periodType = PeriodType.MONTHLY
    )

    private val creditsQuota = QuotaInfo(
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

    @Test
    fun `credits quota is always the last column`() {
        val ordered = orderQuotasForCard(listOf(creditsQuota, sevenDayQuota, fiveHourQuota))

        assertEquals(
            listOf(AnthropicQuotaLabels.FIVE_HOUR, AnthropicQuotaLabels.SEVEN_DAY, AnthropicQuotaLabels.EXTRA_CREDITS),
            ordered.map { quota -> quota.label }
        )
    }

    @Test
    fun `reported quotas from other sources keep the first position`() {
        val codexQuota = QuotaInfo(
            label = "Codex atual",
            used = 42L,
            total = 100L,
            periodEndAt = fixedInstant,
            periodType = PeriodType.REPORTED,
            unit = UsageUnit.PERCENTAGE
        )

        val ordered = orderQuotasForCard(listOf(fiveHourQuota, codexQuota))

        assertEquals(listOf("Codex atual", AnthropicQuotaLabels.FIVE_HOUR), ordered.map { it.label })
    }

    @Test
    fun `card ordering supports one two and three quota windows`() {
        assertEquals(listOf(AnthropicQuotaLabels.FIVE_HOUR), orderQuotasForCard(listOf(fiveHourQuota)).map { it.label })
        assertEquals(
            listOf(AnthropicQuotaLabels.FIVE_HOUR, AnthropicQuotaLabels.SEVEN_DAY),
            orderQuotasForCard(listOf(sevenDayQuota, fiveHourQuota)).map { it.label }
        )
        assertEquals(
            listOf(AnthropicQuotaLabels.FIVE_HOUR, AnthropicQuotaLabels.SEVEN_DAY, "Codex mensal"),
            orderQuotasForCard(listOf(monthlyQuota, sevenDayQuota, fiveHourQuota)).map { it.label }
        )
    }

    @Test
    fun `monthly quota uses monthly title and regular reset`() {
        assertEquals("Mensal", expandedQuotaTitle(monthlyQuota, AppLanguage.PT))
        assertEquals("Monthly", expandedQuotaTitle(monthlyQuota, AppLanguage.EN))
        assertEquals(
            "Reinício: Ter 11/08 17h00 BRT",
            resetLabel(monthlyQuota, AppLanguage.PT, Instant.parse("2026-08-01T00:00:00Z"))
        )
    }

    /** Issue #474: na HUD, "Qui 15h47" na mensal podia ser qualquer quinta do mês. */
    @Test
    fun `short reset shows the date instead of the weekday for weekly and monthly windows`() {
        val before = Instant.parse("2026-08-01T00:00:00Z")
        val reportedQuota = fiveHourQuota.copy(label = "Codex atual", periodType = PeriodType.REPORTED)

        assertEquals("11/08 17h00", resetShortLabel(sevenDayQuota, AppLanguage.PT, before))
        assertEquals("08/11 17:00", resetShortLabel(sevenDayQuota, AppLanguage.EN, before))
        assertEquals("11/08 17h00", resetShortLabel(monthlyQuota, AppLanguage.PT, before))
        assertEquals("08/11 17:00", resetShortLabel(monthlyQuota, AppLanguage.EN, before))
        assertEquals("17h00", resetShortLabel(fiveHourQuota, AppLanguage.PT, before))
        assertEquals("Ter 17h00", resetShortLabel(reportedQuota, AppLanguage.PT, before))
    }

    @Test
    fun `credits quota shows money regardless of the usage details switch`() {
        // O card da Anthropic roda com showUsageDetails = false, porque as
        // estimativas de tokens não são confiáveis — os créditos, sim.
        assertEquals("R$327.84/R$550.00", quotaDetailText(creditsQuota, showUsageDetails = false))
        assertEquals("R$327.84/R$550.00", quotaDetailText(creditsQuota, showUsageDetails = true))
    }

    @Test
    fun `percentage quotas keep hiding the detail line`() {
        assertNull(quotaDetailText(fiveHourQuota, showUsageDetails = true))
        assertNull(quotaDetailText(fiveHourQuota, showUsageDetails = false))
    }

    /** Issue #324: o limite por modelo do rollout não pode dizer "Semanal" como o da conta. */
    @Test
    fun `Codex model limit quota is titled by the limit name`() {
        val quota = QuotaInfo(
            label = CodexQuotaLabels.modelLimit("GPT-5.3-Codex-Spark", "7d"),
            used = 100L,
            total = 100L,
            periodEndAt = Instant.parse("2026-10-01T00:00:00Z"),
            periodType = PeriodType.WEEKLY,
            unit = UsageUnit.PERCENTAGE
        )

        assertEquals("GPT-5.3-Codex-Spark · Semanal", expandedQuotaTitle(quota, AppLanguage.PT))
        assertNull(CodexQuotaLabels.groupOf("Codex 7d"))
    }

    /** Issue #748: a semanal por modelo da Anthropic ganha o modelo no título; a da conta continua "Semanal". */
    @Test
    fun `anthropic weekly model limit is titled by the model`() {
        val fable = QuotaInfo(
            label = AnthropicQuotaLabels.weeklyScoped("Fable"),
            used = 100L,
            total = 100L,
            periodEndAt = Instant.parse("2026-10-01T00:00:00Z"),
            periodType = PeriodType.WEEKLY,
            unit = UsageUnit.PERCENTAGE
        )
        val weekly = fable.copy(label = AnthropicQuotaLabels.SEVEN_DAY)

        assertEquals("Fable · Semanal", expandedQuotaTitle(fable, AppLanguage.PT))
        assertEquals("Fable · Weekly", expandedQuotaTitle(fable, AppLanguage.EN))
        assertEquals("Semanal", expandedQuotaTitle(weekly, AppLanguage.PT))
        assertEquals("Weekly", expandedQuotaTitle(weekly, AppLanguage.EN))
    }

    @Test
    fun `anthropic model group comes only from the weekly model labels`() {
        assertEquals("Fable", AnthropicQuotaLabels.groupOf("Claude 7d Fable"))
        assertEquals("Opus 5", AnthropicQuotaLabels.groupOf("Claude 7d Opus 5"))
        assertNull(AnthropicQuotaLabels.groupOf("Claude 5h"))
        assertNull(AnthropicQuotaLabels.groupOf("Claude 7d"))
        assertNull(AnthropicQuotaLabels.groupOf("Créditos"))
        assertNull(AnthropicQuotaLabels.groupOf("Codex 7d"))
        assertNull(AnthropicQuotaLabels.groupOf("Claude 7d "))
    }

    @Test
    fun `credits quota has its own title instead of the reported one`() {
        assertEquals("Créditos de uso", expandedQuotaTitle(creditsQuota, AppLanguage.PT))
        assertEquals("Usage credits", expandedQuotaTitle(creditsQuota, AppLanguage.EN))
    }

    @Test
    fun `credits quota resets monthly instead of never expiring`() {
        // `now` depois do `periodEndAt`: os créditos não têm janela de quota, então
        // o rótulo deles precisa ganhar do ramo de janela vencida.
        val afterPeriodEnd = Instant.parse("2026-08-11T21:00:00Z")
        assertEquals("Reinicia no início do mês", resetLabel(creditsQuota, AppLanguage.PT, afterPeriodEnd))
        assertEquals("Resets at the start of the month", resetLabel(creditsQuota, AppLanguage.EN, afterPeriodEnd))
    }

    @Test
    fun `currency formatting follows the quota currency`() {
        assertEquals("R$550.00", formatCents(55000L, "BRL"))
        assertEquals("$3.85", formatCents(385L, "USD"))
        assertEquals("$3.85", formatCents(385L))
        assertEquals("-R$1.50", formatCurrencyAmount(-150L, "BRL"))
        assertEquals("JPY 5.00", formatCents(500L, "JPY"))
        // O saldo do DeepSeek em yuan (issue #195) fica no fallback de propósito:
        // `¥` é compartilhado por CNY e JPY, e trocar um erro de fator 7 por uma
        // ambiguidade de fator 20 não é correção. O código ISO é inequívoco.
        assertEquals("CNY 100.00", formatCents(10_000L, "CNY"))
    }

    // ------------------------------------------------------------------
    // Projeção de saldo sem reset (issue #109)
    // ------------------------------------------------------------------

    /**
     * A contradição que a issue mostra em captura: o card imprime "Saldo não
     * expira" e a tooltip logo abaixo prometia um reset.
     */
    @Test
    fun `a projecao de um saldo sem reset nao fala em reset`() {
        val risk = QuotaRiskSummary(
            level = UsageRiskLevel.AT_RISK,
            estimatedExhaustionAt = Instant.parse("2026-11-02T16:38:00Z"),
            hasKnownResetAt = false
        )

        val pt = riskDotTooltipSubtitle(risk, AppLanguage.PT)
        val en = riskDotTooltipSubtitle(risk, AppLanguage.EN)

        assertEquals(false, pt.contains("reset", ignoreCase = true))
        assertEquals(false, en.contains("reset", ignoreCase = true))
        assertEquals(true, pt.contains("créditos devem acabar"))
        assertEquals(true, en.contains("credits should run out"))
    }

    /** Saldo sem consumo observado: nenhuma data, e nenhuma promessa de reset. */
    @Test
    fun `saldo sem previsao diz que nao ha estimativa`() {
        val risk = QuotaRiskSummary(
            level = UsageRiskLevel.ON_TRACK,
            estimatedExhaustionAt = null,
            hasKnownResetAt = false
        )

        val pt = riskDotTooltipSubtitle(risk, AppLanguage.PT)

        assertEquals(false, pt.contains("reset", ignoreCase = true))
        assertEquals(true, pt.contains("não há previsão de término"))
    }

    /** Cota com reset continua com a frase de sempre. */
    @Test
    fun `a projecao de uma cota com reset continua falando em reset`() {
        val risk = QuotaRiskSummary(
            level = UsageRiskLevel.WILL_EXCEED,
            estimatedExhaustionAt = Instant.parse("2026-08-11T22:00:00Z")
        )

        assertEquals(true, riskDotTooltipSubtitle(risk, AppLanguage.PT).contains("antes do reset"))
    }

    @Test
    fun `refresh action label covers both states in both languages`() {
        assertEquals("Atualizando", refreshActionLabel(isRefreshing = true, language = AppLanguage.PT))
        assertEquals("Refreshing", refreshActionLabel(isRefreshing = true, language = AppLanguage.EN))
        assertEquals("Atualizar", refreshActionLabel(isRefreshing = false, language = AppLanguage.PT))
        assertEquals("Refresh", refreshActionLabel(isRefreshing = false, language = AppLanguage.EN))
    }

    /** Dia da semana vem do fuso BRT (UTC-3): 18:00Z é 15h00 em Brasília. */
    @Test
    fun `brt date time names the weekday of wednesday thursday and friday in both languages`() {
        val wednesday = Instant.parse("2026-10-28T18:00:00Z")
        val thursday = Instant.parse("2026-10-29T18:00:00Z")
        val friday = Instant.parse("2026-10-30T18:00:00Z")

        assertEquals("Qua 28/10 15h00", formatBrtDateTime(wednesday, AppLanguage.PT))
        assertEquals("Qui 29/10 15h00", formatBrtDateTime(thursday, AppLanguage.PT))
        assertEquals("Sex 30/10 15h00", formatBrtDateTime(friday, AppLanguage.PT))
        assertEquals("Wed 10/28 15:00", formatBrtDateTime(wednesday, AppLanguage.EN))
        assertEquals("Thu 10/29 15:00", formatBrtDateTime(thursday, AppLanguage.EN))
        assertEquals("Fri 10/30 15:00", formatBrtDateTime(friday, AppLanguage.EN))
    }
}

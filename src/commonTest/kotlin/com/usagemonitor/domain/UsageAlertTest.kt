package com.usagemonitor.domain

import com.usagemonitor.domain.entity.ActiveSessionAlert
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.entity.CliSessionHealth
import com.usagemonitor.domain.entity.DEFAULT_ANTHROPIC_PROFILE_ID
import com.usagemonitor.domain.entity.DEFAULT_SPIKE_FACTOR
import com.usagemonitor.domain.entity.MIN_SPIKE_FACTOR
import com.usagemonitor.domain.entity.PeriodType
import com.usagemonitor.domain.entity.QuietHours
import com.usagemonitor.domain.entity.QuotaInfo
import com.usagemonitor.domain.entity.QuotaThresholdGap
import com.usagemonitor.domain.entity.quotaThresholdGap
import com.usagemonitor.domain.entity.sourcesWithQuotaThresholdGap
import com.usagemonitor.domain.entity.MIN_STALL_THRESHOLD_MILLIS
import com.usagemonitor.domain.entity.SessionPulse
import com.usagemonitor.domain.entity.StalledCliSession
import com.usagemonitor.domain.entity.UsageAlert
import com.usagemonitor.domain.entity.UsageAlertEvaluation
import com.usagemonitor.domain.entity.UsageAlertSettings
import com.usagemonitor.domain.entity.UsageAlertState
import com.usagemonitor.domain.entity.UsageDailyBaseline
import com.usagemonitor.domain.entity.UsageSpike
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.domain.entity.UsageUnit
import com.usagemonitor.domain.entity.evaluateUsageAlerts
import com.usagemonitor.domain.entity.withAccountThreshold
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private val NOW = Instant.parse("2026-08-13T12:00:00Z")
private val RESET_AT = NOW + 2.hours

private val TARGET = UsageTargetKey(ApiSource.ANTHROPIC, DEFAULT_ANTHROPIC_PROFILE_ID)

class UsageAlertTest {

    @Test
    fun `crossing a threshold emits one alert`() {
        val result = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        val alerts = result.alerts.filterIsInstance<UsageAlert.QuotaThreshold>()
        assertEquals(listOf(75, 90), alerts.map { alert -> alert.thresholdPercent })
        assertEquals(92, alerts.first().actualPercent)
    }

    @Test
    fun `the same threshold does not repeat in the same window`() {
        val first = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        val second = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 95)),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 10.minutes
        )

        assertTrue(second.alerts.isEmpty())
    }

    @Test
    fun `a new threshold in the same window still fires`() {
        val first = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 80)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        val second = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 100)),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 10.minutes
        )

        val alerts = second.alerts.filterIsInstance<UsageAlert.QuotaThreshold>()
        assertEquals(listOf(90, 100), alerts.map { alert -> alert.thresholdPercent })
    }

    /** Jitter de ~1s no `resets_at` não é reset: rearmar ali repetiria o alerta. */
    @Test
    fun `reset jitter inside the tolerance does not rearm the alert`() {
        val first = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        val second = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 93, resetAt = RESET_AT + 1.minutes)),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 10.minutes
        )

        assertTrue(second.alerts.isEmpty())
    }

    @Test
    fun `a real window change rearms the alert`() {
        val first = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        val laterNow = NOW + 3.hours
        val second = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92, resetAt = laterNow + 2.hours)),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = laterNow
        )

        val alerts = second.alerts.filterIsInstance<UsageAlert.QuotaThreshold>()
        assertEquals(listOf(75, 90), alerts.map { alert -> alert.thresholdPercent })
    }

    /** A janela vencida descreve um período que já não existe. */
    @Test
    fun `an expired quota does not alert`() {
        val result = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 99, resetAt = NOW - 1.minutes)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun `the threshold is a floor and does not round up`() {
        val result = evaluateUsageAlerts(
            stats = listOf(stats(used = 899, total = 1_000)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        val alerts = result.alerts.filterIsInstance<UsageAlert.QuotaThreshold>()
        assertEquals(listOf(75), alerts.map { alert -> alert.thresholdPercent })
    }

    /** Silêncio adia; não consome o alerta. */
    @Test
    fun `quiet hours suppress the alert and it fires afterwards`() {
        val settings = UsageAlertSettings.DEFAULT.copy(quietHours = QuietHours(22, 8))

        val silenced = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = settings,
            now = NOW,
            currentLocalHour = 23
        )
        assertTrue(silenced.alerts.isEmpty())

        val awake = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = silenced.state,
            settings = settings,
            now = NOW + 10.minutes,
            currentLocalHour = 9
        )

        val alerts = awake.alerts.filterIsInstance<UsageAlert.QuotaThreshold>()
        assertEquals(listOf(75, 90), alerts.map { alert -> alert.thresholdPercent })
    }

    /** Adiamento da HUD (#752): posterga como o silêncio e não consome o alerta. */
    @Test
    fun `a deferred evaluation postpones the alert and it fires when the defer ends`() {
        val deferred = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW,
            deferAll = true
        )
        assertTrue(deferred.alerts.isEmpty())

        val released = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = deferred.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 10.minutes,
            deferAll = false
        )

        val alerts = released.alerts.filterIsInstance<UsageAlert.QuotaThreshold>()
        assertEquals(listOf(75, 90), alerts.map { alert -> alert.thresholdPercent })
    }

    @Test
    fun `a snooze postpones the alert until it ends`() {
        // "Silenciar 1h" do bot (#396): mesmo efeito do silêncio por horário.
        val settings = UsageAlertSettings.DEFAULT.copy(snoozedUntilEpochMillis = (NOW + 1.hours).toEpochMilliseconds())

        val snoozed = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = settings,
            now = NOW,
            currentLocalHour = 12
        )
        assertTrue(snoozed.alerts.isEmpty())

        val after = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = snoozed.state,
            settings = settings,
            now = NOW + 1.hours,
            currentLocalHour = 13
        )
        assertEquals(listOf(75, 90), after.alerts.filterIsInstance<UsageAlert.QuotaThreshold>().map { alert -> alert.thresholdPercent })
    }

    @Test
    fun `disabling quota alerts clears the fired state`() {
        val fired = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        val disabled = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = fired.state,
            settings = UsageAlertSettings.DEFAULT.copy(quotaAlertsEnabled = false),
            now = NOW + 10.minutes
        )
        assertTrue(disabled.alerts.isEmpty())

        val reenabled = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 92)),
            sessionPulse = SessionPulse.EMPTY,
            previous = disabled.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 20.minutes
        )

        assertEquals(2, reenabled.alerts.filterIsInstance<UsageAlert.QuotaThreshold>().size)
    }

    @Test
    fun `a saturated session alerts once while it stays in the pulse`() {
        val pulse = SessionPulse(listOf(sessionAlert("s1", CliSessionHealth.SATURATED)))

        val first = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = pulse,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )
        assertEquals(
            listOf("s1"),
            first.alerts.filterIsInstance<UsageAlert.SessionSaturated>().map { alert -> alert.sessionId }
        )

        val second = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = pulse,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 30.minutes
        )
        assertTrue(second.alerts.isEmpty())
    }

    /** Sessão em atenção é rotina demais para virar notificação. */
    @Test
    fun `a session in attention does not alert`() {
        val result = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse(listOf(sessionAlert("s1", CliSessionHealth.ATTENTION))),
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun `a session that left the pulse and came back alerts again`() {
        val pulse = SessionPulse(listOf(sessionAlert("s1", CliSessionHealth.SATURATED)))

        val first = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = pulse,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        val gone = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 10.minutes
        )
        assertTrue(gone.alerts.isEmpty())

        val back = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = pulse,
            previous = gone.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 20.minutes
        )

        assertEquals(1, back.alerts.filterIsInstance<UsageAlert.SessionSaturated>().size)
    }

    @Test
    fun `quiet hours crossing midnight cover both sides`() {
        val quiet = QuietHours(22, 8)

        assertTrue(quiet.contains(23))
        assertTrue(quiet.contains(0))
        assertTrue(quiet.contains(7))
        assertEquals(false, quiet.contains(8))
        assertEquals(false, quiet.contains(21))
    }

    @Test
    fun `a stalled session alerts once while it stays in the list`() {
        val stalled = listOf(stalledSession("s1"))

        val first = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW,
            stalledSessions = stalled
        )
        val alert = first.alerts.filterIsInstance<UsageAlert.SessionStalled>().single()
        assertEquals("s1", alert.sessionId)
        assertEquals("usage-monitor", alert.projectName)

        val second = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 30.minutes,
            stalledSessions = stalled
        )
        assertTrue(second.alerts.isEmpty())
    }

    /** Respondeu e voltou a ficar sem resposta: é um problema novo. */
    @Test
    fun `a stalled session that answered and stalled again alerts again`() {
        val stalled = listOf(stalledSession("s1"))

        val first = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW,
            stalledSessions = stalled
        )
        val cleared = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 1.hours,
            stalledSessions = emptyList()
        )
        val again = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = cleared.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 2.hours,
            stalledSessions = stalled
        )

        assertEquals(1, again.alerts.filterIsInstance<UsageAlert.SessionStalled>().size)
    }

    /** No silêncio o aviso é adiado, não consumido: a pendência não desaparece sozinha. */
    @Test
    fun `quiet hours postpone the stalled alert`() {
        val stalled = listOf(stalledSession("s1"))
        val settings = UsageAlertSettings.DEFAULT.copy(quietHours = QuietHours(22, 8))

        val silenced = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = settings,
            now = NOW,
            currentLocalHour = 23,
            stalledSessions = stalled
        )
        assertTrue(silenced.alerts.isEmpty())

        val afterwards = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = silenced.state,
            settings = settings,
            now = NOW + 3.hours,
            currentLocalHour = 9,
            stalledSessions = stalled
        )
        assertEquals(1, afterwards.alerts.filterIsInstance<UsageAlert.SessionStalled>().size)
    }

    @Test
    fun `disabling the stalled alert clears the fired state`() {
        val stalled = listOf(stalledSession("s1"))

        val first = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW,
            stalledSessions = stalled
        )
        val disabled = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT.copy(stalledSessionAlertsEnabled = false),
            now = NOW + 30.minutes,
            stalledSessions = stalled
        )
        assertTrue(disabled.alerts.isEmpty())
        assertTrue(disabled.state.firedStalledSessionIds.isEmpty())

        val reenabled = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = disabled.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 1.hours,
            stalledSessions = stalled
        )
        assertEquals(1, reenabled.alerts.filterIsInstance<UsageAlert.SessionStalled>().size)
    }

    @Test
    fun `a stall threshold below the floor falls back to the default`() {
        val settings = UsageAlertSettings.DEFAULT.copy(stallThresholdMillis = 60_000L)

        assertEquals(MIN_STALL_THRESHOLD_MILLIS, settings.effectiveStallThresholdMillis)
    }

    @Test
    fun `invalid thresholds are dropped and the list is normalized`() {
        val settings = UsageAlertSettings.DEFAULT.copy(quotaPercents = listOf(90, 0, 75, 90, 150, 100))

        assertEquals(listOf(75, 90, 100), settings.effectiveQuotaPercents)
    }

    @Test
    fun `a spike emits one alert carrying the factor and the baseline`() {
        val result = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW,
            spikes = listOf(spike(factor = 4.0))
        )

        val alerts = result.alerts.filterIsInstance<UsageAlert.SpendSpike>()
        assertEquals(1, alerts.size)
        assertEquals(4.0, alerts.first().factor)
        assertEquals(400L, alerts.first().todayDelta)
        assertEquals(100L, alerts.first().baselineDelta)
        assertEquals(3, alerts.first().baselineDays)
    }

    @Test
    fun `the same spike does not repeat on the same day`() {
        val first = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW,
            spikes = listOf(spike(factor = 4.0))
        )

        val second = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 10.minutes,
            spikes = listOf(spike(factor = 6.0))
        )

        assertTrue(second.alerts.filterIsInstance<UsageAlert.SpendSpike>().isEmpty())
    }

    /**
     * O fator é `hoje / mediana` e os dois crescem ao longo do dia: a anomalia pode
     * sair da lista e voltar. A memória não pode ser podada pela lista corrente,
     * senão a volta viraria um aviso novo sobre o mesmo dia.
     */
    @Test
    fun `a spike that disappears and comes back on the same day stays quiet`() {
        val fired = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW,
            spikes = listOf(spike(factor = 4.0))
        )

        val quiet = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = fired.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 10.minutes,
            spikes = emptyList()
        )

        val back = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = quiet.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 20.minutes,
            spikes = listOf(spike(factor = 5.0))
        )

        assertTrue(back.alerts.filterIsInstance<UsageAlert.SpendSpike>().isEmpty())
    }

    /** A virada do dia rearma: é um dia novo e uma medida nova. */
    @Test
    fun `the next day rearms the spike alert`() {
        val first = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW,
            spikes = listOf(spike(factor = 4.0))
        )

        val nextDay = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW + 24.hours,
            spikes = listOf(spike(factor = 4.0, day = 14))
        )

        assertEquals(1, nextDay.alerts.filterIsInstance<UsageAlert.SpendSpike>().size)
    }

    /** Silêncio adia; não consome o aviso. */
    @Test
    fun `quiet hours postpone the spike alert`() {
        val settings = UsageAlertSettings.DEFAULT.copy(quietHours = QuietHours(22, 8))

        val silenced = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = settings,
            now = NOW,
            currentLocalHour = 23,
            spikes = listOf(spike(factor = 4.0))
        )
        assertTrue(silenced.alerts.isEmpty())

        val awake = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = silenced.state,
            settings = settings,
            now = NOW + 10.minutes,
            currentLocalHour = 9,
            spikes = listOf(spike(factor = 4.0))
        )

        assertEquals(1, awake.alerts.filterIsInstance<UsageAlert.SpendSpike>().size)
    }

    @Test
    fun `disabling spike alerts clears the fired state`() {
        val fired = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW,
            spikes = listOf(spike(factor = 4.0))
        )
        assertTrue(fired.state.firedSpikeDays.isNotEmpty())

        val off = evaluateUsageAlerts(
            stats = emptyList(),
            sessionPulse = SessionPulse.EMPTY,
            previous = fired.state,
            settings = UsageAlertSettings.DEFAULT.copy(spikeAlertsEnabled = false),
            now = NOW + 10.minutes,
            spikes = listOf(spike(factor = 4.0))
        )

        assertTrue(off.alerts.isEmpty())
        assertTrue(off.state.firedSpikeDays.isEmpty())
    }

    // ------------------------------------------------------------------
    // Alcance do limiar percentual (issue #194)
    // ------------------------------------------------------------------

    /**
     * Saldo pré-pago nasce com `used = 0` e `total = saldo`, então
     * `percentageUsed` é sempre zero e nenhum limiar é cruzado — nem com o saldo
     * caindo de US$ 20,00 para US$ 0,50. É o comportamento correto para o que o
     * avaliador mede, e é ele que a frase da aba Alertas descreve.
     */
    @Test
    fun `a prepaid balance never crosses a threshold`() {
        val almostEmpty = prepaidBalanceStats(balanceCents = 50L)

        val result = evaluateUsageAlerts(
            stats = listOf(prepaidBalanceStats(balanceCents = 2_000L), almostEmpty),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        assertTrue(result.alerts.filterIsInstance<UsageAlert.QuotaThreshold>().isEmpty())
    }

    /**
     * Atividade observada nasce com `total = 0`: a contagem local de requisições
     * não conhece limite, e `evaluateQuotaAlerts` descarta a cota no primeiro
     * `if` do laço. Sem teto não há percentual a comparar.
     */
    @Test
    fun `observed activity never crosses a threshold`() {
        val result = evaluateUsageAlerts(
            stats = listOf(observedActivityStats(requests = 4_000L)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = UsageAlertSettings.DEFAULT,
            now = NOW
        )

        assertTrue(result.alerts.filterIsInstance<UsageAlert.QuotaThreshold>().isEmpty())
    }

    /**
     * A classificação e o silêncio precisam concordar: a frase da tela cita
     * exatamente as fontes que este teste prova serem inalcançáveis, e as seis
     * restantes continuam com limiar avaliado normalmente.
     */
    @Test
    fun `the declared gap matches the sources the evaluator skips`() {
        assertEquals(
            listOf(ApiSource.DEEPSEEK, ApiSource.OPENROUTER),
            sourcesWithQuotaThresholdGap(QuotaThresholdGap.PREPAID_BALANCE)
        )
        assertEquals(
            listOf(ApiSource.OPENCODE, ApiSource.KILO, ApiSource.GEMINI),
            sourcesWithQuotaThresholdGap(QuotaThresholdGap.OBSERVED_ACTIVITY)
        )

        // OpenCode Go é percentual de três janelas com `resetsAt`, exatamente a
        // forma da Anthropic: quem não tem teto é o Zen gratuito, que é outra fonte.
        assertNull(ApiSource.OPENCODE_GO.quotaThresholdGap())
        assertNull(ApiSource.ANTHROPIC.quotaThresholdGap())
        assertNull(ApiSource.CODEX.quotaThresholdGap())
        assertNull(ApiSource.MINIMAX.quotaThresholdGap())
        assertNull(ApiSource.CURSOR.quotaThresholdGap())
        // Antigravity informa fração restante e reset: é cota, não atividade observada.
        assertNull(ApiSource.ANTIGRAVITY.quotaThresholdGap())
    }

    /** O valor vem de armazenamento em claro; abaixo do piso ele não vale. */
    @Test
    fun `the spike factor has a floor`() {
        assertEquals(MIN_SPIKE_FACTOR, UsageAlertSettings.DEFAULT.copy(spikeFactor = 1.0).effectiveSpikeFactor)
        assertEquals(5.0, UsageAlertSettings.DEFAULT.copy(spikeFactor = 5.0).effectiveSpikeFactor)
        assertEquals(DEFAULT_SPIKE_FACTOR, UsageAlertSettings.DEFAULT.effectiveSpikeFactor)
    }

    // ---------------------------------------------------------------- #398, Y2

    /** A janela que alertou vira: sai um aviso de reinício com o fim da janela nova. */
    @Test
    fun `a window that alerted announces its reset once`() {
        val alerted = evaluate(stats(usedPercent = 92), UsageAlertState.EMPTY, NOW)
        val nextReset = RESET_AT + 5.hours

        val reset = evaluate(stats(usedPercent = 3, resetAt = nextReset), alerted.state, RESET_AT + 1.minutes)
        val again = evaluate(stats(usedPercent = 4, resetAt = nextReset), reset.state, RESET_AT + 11.minutes)

        val announced = reset.alerts.filterIsInstance<UsageAlert.QuotaReset>().single()
        assertEquals("Sessão 5h", announced.quotaLabel)
        assertEquals(nextReset, announced.nextResetAt)
        assertTrue(again.alerts.isEmpty())
    }

    @Test
    fun `a window that never alerted resets in silence`() {
        val quiet = evaluate(stats(usedPercent = 40), UsageAlertState.EMPTY, NOW)

        val next = evaluate(stats(usedPercent = 2, resetAt = RESET_AT + 5.hours), quiet.state, RESET_AT + 1.minutes)

        assertTrue(next.alerts.isEmpty())
    }

    /** A leitura vencida entre as duas janelas não apaga a memória de que a anterior alertou. */
    @Test
    fun `an expired reading in between keeps the reset`() {
        val alerted = evaluate(stats(usedPercent = 92), UsageAlertState.EMPTY, NOW)
        val expired = evaluate(stats(usedPercent = 92), alerted.state, RESET_AT + 1.minutes)

        val next = evaluate(stats(usedPercent = 1, resetAt = RESET_AT + 5.hours), expired.state, RESET_AT + 2.minutes)

        assertEquals(1, next.alerts.filterIsInstance<UsageAlert.QuotaReset>().size)
    }

    /** No silêncio o aviso fica pendente e sai quando ele acaba — adia, não consome. */
    @Test
    fun `the reset waits for the end of the snooze`() {
        val alerted = evaluate(stats(usedPercent = 92), UsageAlertState.EMPTY, NOW)
        val snoozed = UsageAlertSettings.DEFAULT.copy(snoozedUntilEpochMillis = (RESET_AT + 30.minutes).toEpochMilliseconds())
        val nextReset = RESET_AT + 5.hours

        val during = evaluate(stats(usedPercent = 1, resetAt = nextReset), alerted.state, RESET_AT + 1.minutes, snoozed)
        val after = evaluate(stats(usedPercent = 2, resetAt = nextReset), during.state, RESET_AT + 31.minutes, snoozed)

        assertTrue(during.alerts.isEmpty())
        assertEquals(1, after.alerts.filterIsInstance<UsageAlert.QuotaReset>().size)
    }

    @Test
    fun `turning the reset warning off keeps only the thresholds`() {
        val settings = UsageAlertSettings.DEFAULT.copy(quotaResetAlertsEnabled = false)
        val alerted = evaluate(stats(usedPercent = 92), UsageAlertState.EMPTY, NOW, settings)

        val next = evaluate(stats(usedPercent = 1, resetAt = RESET_AT + 5.hours), alerted.state, RESET_AT + 1.minutes, settings)

        assertTrue(next.alerts.isEmpty())
    }

    // ---------------------------------------------------------------- #751

    /** Cota sem reinício conhecido (crédito) solta o limiar que caiu com folga e avisa de novo ao cruzar. */
    @Test
    fun `a threshold rearms when an unknown-reset quota falls with margin`() {
        val first = evaluate(stats(usedPercent = 80, hasKnownResetAt = false), UsageAlertState.EMPTY, NOW)
        val low = evaluate(stats(usedPercent = 5, hasKnownResetAt = false), first.state, NOW + 10.minutes)
        val back = evaluate(stats(usedPercent = 80, hasKnownResetAt = false), low.state, NOW + 20.minutes)

        assertEquals(listOf(75, 75), quotaThresholdsOf(first, low, back))
    }

    /** A folga de 7 pontos: 89 não solta o 90, 84 também não; só 83 ou menos solta. */
    @Test
    fun `a threshold keeps its alert while the quota stays within the margin`() {
        val first = evaluate(stats(usedPercent = 90, hasKnownResetAt = false), UsageAlertState.EMPTY, NOW)
        val near = evaluate(stats(usedPercent = 89, hasKnownResetAt = false), first.state, NOW + 10.minutes)
        val back = evaluate(stats(usedPercent = 90, hasKnownResetAt = false), near.state, NOW + 20.minutes)
        val nearMargin = evaluate(stats(usedPercent = 84, hasKnownResetAt = false), back.state, NOW + 30.minutes)
        val backAgain = evaluate(stats(usedPercent = 90, hasKnownResetAt = false), nearMargin.state, NOW + 40.minutes)

        assertEquals(listOf(75, 90), quotaThresholdsOf(first))
        assertEquals(emptyList(), quotaThresholdsOf(near, back, nearMargin, backAgain))
    }

    /** Limiar abaixo da folga só solta em 0%: de 5 para 1 ainda não rearma. */
    @Test
    fun `a threshold of five rearms only at zero`() {
        val settings = UsageAlertSettings.DEFAULT.copy(quotaPercents = listOf(5))
        val first = evaluate(stats(usedPercent = 5, hasKnownResetAt = false), UsageAlertState.EMPTY, NOW, settings)
        val one = evaluate(stats(usedPercent = 1, hasKnownResetAt = false), first.state, NOW + 10.minutes, settings)
        val stillOne = evaluate(stats(usedPercent = 5, hasKnownResetAt = false), one.state, NOW + 20.minutes, settings)
        val zero = evaluate(stats(usedPercent = 0, hasKnownResetAt = false), stillOne.state, NOW + 30.minutes, settings)
        val rearmed = evaluate(stats(usedPercent = 5, hasKnownResetAt = false), zero.state, NOW + 40.minutes, settings)

        assertEquals(listOf(5), quotaThresholdsOf(first, one, stillOne))
        assertEquals(listOf(5), quotaThresholdsOf(rearmed))
    }

    /** No silêncio a queda ainda rearma: a memória regravada já sai sem o limiar, e o aviso volta quando o silêncio acaba. */
    @Test
    fun `a drop during quiet hours rearms the threshold`() {
        val settings = UsageAlertSettings.DEFAULT.copy(quietHours = QuietHours(22, 8))
        val first = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 80, hasKnownResetAt = false)),
            sessionPulse = SessionPulse.EMPTY,
            previous = UsageAlertState.EMPTY,
            settings = settings,
            now = NOW,
            currentLocalHour = 12
        )
        val quiet = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 5, hasKnownResetAt = false)),
            sessionPulse = SessionPulse.EMPTY,
            previous = first.state,
            settings = settings,
            now = NOW + 10.minutes,
            currentLocalHour = 23
        )
        val awake = evaluateUsageAlerts(
            stats = listOf(stats(usedPercent = 80, hasKnownResetAt = false)),
            sessionPulse = SessionPulse.EMPTY,
            previous = quiet.state,
            settings = settings,
            now = NOW + 20.minutes,
            currentLocalHour = 9
        )

        assertTrue(quiet.state.quotaWindows.values.single().firedPercents.isEmpty())
        assertEquals(listOf(75, 75), quotaThresholdsOf(first, quiet, awake))
    }

    /** Com reinício conhecido a janela é a mesma; a queda não rearma, e o limiar sai uma vez só. */
    @Test
    fun `a quota with a known reset does not rearm on a drop`() {
        val first = evaluate(stats(usedPercent = 80), UsageAlertState.EMPTY, NOW)
        val low = evaluate(stats(usedPercent = 5), first.state, NOW + 10.minutes)
        val back = evaluate(stats(usedPercent = 80), low.state, NOW + 20.minutes)

        assertEquals(listOf(75), quotaThresholdsOf(first, low, back))
    }

    /** O rearme não emite aviso de reinício: quem só cai não viu a janela virar. */
    @Test
    fun `rearming emits no reset warning`() {
        val first = evaluate(stats(usedPercent = 80, hasKnownResetAt = false), UsageAlertState.EMPTY, NOW)
        val low = evaluate(stats(usedPercent = 5, hasKnownResetAt = false), first.state, NOW + 10.minutes)
        val back = evaluate(stats(usedPercent = 80, hasKnownResetAt = false), low.state, NOW + 20.minutes)

        assertTrue(low.alerts.none { alert -> alert is UsageAlert.QuotaReset })
        assertTrue(back.alerts.none { alert -> alert is UsageAlert.QuotaReset })
    }

    private fun quotaThresholdsOf(vararg steps: UsageAlertEvaluation): List<Int> =
        steps.flatMap { step -> step.alerts }.filterIsInstance<UsageAlert.QuotaThreshold>().map { alert -> alert.thresholdPercent }

    private fun evaluate(
        stat: ApiUsageStats,
        previous: UsageAlertState,
        now: Instant,
        settings: UsageAlertSettings = UsageAlertSettings.DEFAULT
    ) = evaluateUsageAlerts(
        stats = listOf(stat),
        sessionPulse = SessionPulse.EMPTY,
        previous = previous,
        settings = settings,
        now = now
    )

    /** #408, AA8: no foco, a cota abaixo de 90% espera e a crítica sai; a sessão saturada espera o fim do foco. */
    @Test
    fun `focus lets only critical quota alerts through and postpones the rest`() {
        val settings = UsageAlertSettings.DEFAULT.copy(focusUntilEpochMillis = (NOW + 1.hours).toEpochMilliseconds())
        val pulse = SessionPulse(listOf(sessionAlert("s1", CliSessionHealth.SATURATED)))

        val calm = evaluateUsageAlerts(listOf(stats(usedPercent = 80)), pulse, UsageAlertState.EMPTY, settings, NOW)
        assertTrue(calm.alerts.isEmpty())

        val critical = evaluateUsageAlerts(listOf(stats(usedPercent = 92)), pulse, calm.state, settings, NOW + 10.minutes)
        assertEquals(listOf(75, 90), critical.alerts.filterIsInstance<UsageAlert.QuotaThreshold>().map { alert -> alert.thresholdPercent })
        assertTrue(critical.alerts.none { alert -> alert is UsageAlert.SessionSaturated })

        val after = evaluateUsageAlerts(listOf(stats(usedPercent = 92)), pulse, critical.state, settings, NOW + 1.hours)
        assertEquals(listOf("s1"), after.alerts.filterIsInstance<UsageAlert.SessionSaturated>().map { alert -> alert.sessionId })
        assertTrue(after.alerts.none { alert -> alert is UsageAlert.QuotaThreshold })
    }

    /** #408, AA4: cota acima do limiar avisa uma vez dentro dos 15 min antes do reinício; abaixo, nunca. */
    @Test
    fun `a high quota reminds once before it resets`() {
        val early = evaluate(stats(usedPercent = 80), UsageAlertState.EMPTY, RESET_AT - 20.minutes, UsageAlertSettings.DEFAULT)
        assertTrue(early.alerts.none { alert -> alert is UsageAlert.ResetSoon })

        val due = evaluate(stats(usedPercent = 80), early.state, RESET_AT - 14.minutes, UsageAlertSettings.DEFAULT)
        val reminder = due.alerts.filterIsInstance<UsageAlert.ResetSoon>().single()
        assertEquals(14, reminder.minutesLeft)
        assertEquals(80, reminder.actualPercent)

        val again = evaluate(stats(usedPercent = 81), due.state, RESET_AT - 5.minutes, UsageAlertSettings.DEFAULT)
        assertTrue(again.alerts.none { alert -> alert is UsageAlert.ResetSoon })

        val low = evaluate(stats(usedPercent = 40), UsageAlertState.EMPTY, RESET_AT - 10.minutes, UsageAlertSettings.DEFAULT)
        assertTrue(low.alerts.isEmpty())
        val off = evaluate(stats(usedPercent = 80), early.state, RESET_AT - 10.minutes, UsageAlertSettings.DEFAULT.copy(resetReminderMinutes = null))
        assertTrue(off.alerts.none { alert -> alert is UsageAlert.ResetSoon })
    }

    /** #408, AA10: a conta com limiar próprio avisa nos dela; sem ele, nos gerais. */
    @Test
    fun `an account threshold replaces the general one only for that account`() {
        val own = UsageAlertSettings.DEFAULT.withAccountThreshold(TARGET.storageKey, "Anthropic · Trabalho", listOf(80, 50))
        val result = evaluate(stats(usedPercent = 60), UsageAlertState.EMPTY, NOW, own)
        assertEquals(listOf(50), result.alerts.filterIsInstance<UsageAlert.QuotaThreshold>().map { alert -> alert.thresholdPercent })
        assertEquals(listOf(50, 80), own.quotaPercentsFor(TARGET))

        val general = evaluate(stats(usedPercent = 60), UsageAlertState.EMPTY, NOW)
        assertTrue(general.alerts.isEmpty())
        assertEquals(UsageAlertSettings.DEFAULT.effectiveQuotaPercents, own.withAccountThreshold(TARGET.storageKey, "x", null).quotaPercentsFor(TARGET))
    }
}

/** A forma exata de `DeepSeekMapper`/`OpenRouterMapper`: `used = 0`, sem reset. */
private fun prepaidBalanceStats(balanceCents: Long): ApiUsageStats {
    return ApiUsageStats(
        source = ApiSource.DEEPSEEK,
        apiName = "DeepSeek",
        quotas = listOf(
            QuotaInfo(
                label = "Saldo",
                used = 0L,
                total = balanceCents,
                rawUsed = balanceCents,
                rawTotal = balanceCents,
                periodEndAt = Instant.DISTANT_FUTURE,
                hasKnownResetAt = false,
                periodType = PeriodType.INTERVAL,
                unit = UsageUnit.CURRENCY_USD
            )
        )
    )
}

/** A forma exata de `KiloRepositoryImpl`/`OpenCodeRepositoryImpl`: `total = 0`. */
private fun observedActivityStats(requests: Long): ApiUsageStats {
    return ApiUsageStats(
        source = ApiSource.KILO,
        apiName = "Kilo Free",
        quotas = listOf(
            QuotaInfo(
                label = "Kilo 5h",
                used = requests,
                total = 0L,
                periodEndAt = NOW,
                hasKnownResetAt = false,
                periodType = PeriodType.INTERVAL,
                unit = UsageUnit.REQUESTS
            )
        )
    )
}

private fun stats(
    usedPercent: Int? = null,
    used: Long = 0L,
    total: Long = 100L,
    resetAt: Instant = RESET_AT,
    hasKnownResetAt: Boolean = true
): ApiUsageStats {
    val resolvedUsed = usedPercent?.toLong() ?: used
    val resolvedTotal = if (usedPercent != null) 100L else total

    return ApiUsageStats(
        source = ApiSource.ANTHROPIC,
        targetKey = TARGET,
        apiName = "Anthropic",
        quotas = listOf(
            QuotaInfo(
                label = "Sessão 5h",
                used = resolvedUsed,
                total = resolvedTotal,
                periodEndAt = resetAt,
                hasKnownResetAt = hasKnownResetAt,
                periodType = PeriodType.INTERVAL,
                unit = UsageUnit.PERCENTAGE
            )
        )
    )
}

private fun stalledSession(sessionId: String): StalledCliSession {
    return StalledCliSession(
        sessionId = sessionId,
        projectName = "usage-monitor",
        profileId = DEFAULT_ANTHROPIC_PROFILE_ID,
        pendingSince = NOW - 3.hours,
        pendingMillis = 3.hours.inWholeMilliseconds
    )
}

private fun spike(factor: Double, day: Int = 13): UsageSpike {
    return UsageSpike(
        target = TARGET,
        targetLabel = "Anthropic — Padrão",
        quotaLabel = "Sessão 5h",
        periodType = PeriodType.INTERVAL,
        unit = UsageUnit.PERCENTAGE,
        baseline = UsageDailyBaseline(todayDelta = 400L, baselineDelta = 100L, completeDays = 3),
        factor = factor,
        quotaTotal = 100L,
        localDate = LocalDate(2026, 8, day)
    )
}

private fun sessionAlert(sessionId: String, health: CliSessionHealth): ActiveSessionAlert {
    return ActiveSessionAlert(
        sessionId = sessionId,
        health = health,
        lastActivityAt = NOW,
        projectName = "usage-monitor"
    )
}


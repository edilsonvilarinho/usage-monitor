package com.usagemonitor.domain.entity

import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/**
 * Preferências de alerta, persistidas fora do domain.
 *
 * [quotaPercents] são limiares em pontos percentuais. Vazio desliga o alerta de
 * quota sem precisar de um segundo interruptor.
 */
data class UsageAlertSettings(
    val quotaAlertsEnabled: Boolean = true,
    val quotaPercents: List<Int> = DEFAULT_QUOTA_ALERT_PERCENTS,
    val sessionAlertsEnabled: Boolean = true,
    /** Aviso de sessão cujo último pedido ficou sem resposta; ver [StalledCliSession]. */
    val stalledSessionAlertsEnabled: Boolean = true,
    val stallThresholdMillis: Long = DEFAULT_STALL_THRESHOLD_MILLIS,
    /** Aviso de consumo acima do hábito do próprio usuário; ver [UsageSpike]. */
    val spikeAlertsEnabled: Boolean = true,
    val spikeFactor: Double = DEFAULT_SPIKE_FACTOR,
    val quietHours: QuietHours? = null,
    /**
     * Silêncio temporário até este instante (botão "Silenciar 1h" do bot, #396).
     * Mesmo efeito do [quietHours]: adia, não consome. `null` = sem silêncio temporário.
     */
    val snoozedUntilEpochMillis: Long? = null,
    /**
     * Aviso de que uma cota reiniciou (#398, Y2) — só das que tinham alertado na
     * janela anterior, para não virar ruído a cada 5 h. Vale para bandeja e bot.
     */
    val quotaResetAlertsEnabled: Boolean = true,
    /**
     * Modo foco até este instante (`/foco`, #408, AA8): só o alerta crítico
     * ([isCriticalAlert]) sai; o resto é adiado como no silêncio — adia, não consome.
     * Diferente do silêncio, que cala tudo. `null` = sem foco.
     */
    val focusUntilEpochMillis: Long? = null,
    /**
     * Lembrete N minutos antes do reinício de uma cota acima do primeiro limiar (#408,
     * AA4; `/avise`). `null` desliga. Nasce em [DEFAULT_RESET_REMINDER_MINUTES], como o
     * interruptor ligado do mockup aprovado; vale para a bandeja e o bot.
     */
    val resetReminderMinutes: Int? = DEFAULT_RESET_REMINDER_MINUTES,
    /**
     * Limiar próprio por conta (#408, AA10), por `UsageTargetKey.storageKey`. Conta fora do
     * mapa segue [quotaPercents]. Vale para a bandeja e o bot: mora na decisão.
     */
    val quotaPercentsByTarget: Map<String, QuotaThresholdOverride> = emptyMap()
) {
    /**
     * Fator saneado, com [MIN_SPIKE_FACTOR] como piso.
     *
     * Mesma razão de [effectiveStallThresholdMillis]: o valor vem de armazenamento
     * em claro, e abaixo de 1,5 o aviso sairia em qualquer dia acima da mediana —
     * que é metade dos dias, por definição.
     */
    val effectiveSpikeFactor: Double
        get() = spikeFactor.coerceAtLeast(MIN_SPIKE_FACTOR)

    /**
     * Limiar saneado, com [MIN_STALL_THRESHOLD_MILLIS] como piso.
     *
     * Mora aqui pelo mesmo motivo de [effectiveQuotaPercents]: o valor vem de
     * armazenamento em claro, e dois leitores saneando por conta própria acabariam
     * divergindo. `detectStalledSessions` não sabe nada disto — ela aplica o que
     * recebe.
     */
    val effectiveStallThresholdMillis: Long
        get() = stallThresholdMillis.coerceAtLeast(MIN_STALL_THRESHOLD_MILLIS)

    /**
     * Limiares normalizados: dentro de 1..100, sem repetidos e em ordem.
     *
     * A lista vem de texto digitado nas Configurações, então a normalização mora
     * aqui e não em quem lê o valor — dois leitores normalizando por conta
     * própria acabariam divergindo.
     */
    val effectiveQuotaPercents: List<Int>
        get() = normalizeQuotaPercents(quotaPercents)

    /** Os limiares que valem para [target]: os dela, se tiver, ou os gerais — já normalizados. */
    fun quotaPercentsFor(target: UsageTargetKey): List<Int> = quotaPercentsFor(target.storageKey)

    /** O mesmo por `UsageTargetKey.storageKey` (o retrato do bot só tem a chave); `null` segue os gerais. */
    fun quotaPercentsFor(storageKey: String?): List<Int> =
        storageKey?.let { key -> quotaPercentsByTarget[key] }?.let { override -> normalizeQuotaPercents(override.percents) } ?: effectiveQuotaPercents

    companion object {
        val DEFAULT = UsageAlertSettings()
    }
}

/** Antecedência padrão do lembrete de reinício (#408, AA4). */
const val DEFAULT_RESET_REMINDER_MINUTES = 15

/** Faixa aceita no `/avise`: menos que 5 min não dá tempo de ler; mais que 2 h já é o `/reinicios`. */
val RESET_REMINDER_MINUTES_RANGE = 5..120

/** Dentro de 1..100, sem repetidos e em ordem — o dono único da normalização dos limiares. */
fun normalizeQuotaPercents(percents: List<Int>): List<Int> =
    percents.filter { percent -> percent in 1..100 }.distinct().sorted()

/**
 * Limiar próprio de uma conta (#408, AA10). [label] é o rótulo de quando foi gravado, só para
 * mostrar nas Configurações sem consultar o painel; a identidade é a chave do mapa.
 */
data class QuotaThresholdOverride(
    val label: String,
    val percents: List<Int>
)

/** Grava ([percents]) ou tira (`null`) o limiar próprio da conta [targetKey]. Função pura. */
fun UsageAlertSettings.withAccountThreshold(targetKey: String, label: String, percents: List<Int>?): UsageAlertSettings =
    copy(
        quotaPercentsByTarget = if (percents == null) {
            quotaPercentsByTarget - targetKey
        } else {
            quotaPercentsByTarget + (targetKey to QuotaThresholdOverride(label, normalizeQuotaPercents(percents)))
        }
    )

/** Limiares padrão: um aviso antecipado, um urgente e o estouro. */
val DEFAULT_QUOTA_ALERT_PERCENTS: List<Int> = listOf(75, 90, 100)

/**
 * Faixa horária em que nenhum alerta é emitido, no fuso local da apresentação.
 *
 * [startHour] maior que [endHour] atravessa a meia-noite (ex.: 22 → 8), que é o
 * caso normal de "não me acorde".
 */
data class QuietHours(
    val startHour: Int,
    val endHour: Int
) {
    init {
        require(startHour in 0..23) { "A hora inicial do silêncio deve estar entre 0 e 23." }
        require(endHour in 0..23) { "A hora final do silêncio deve estar entre 0 e 23." }
    }

    fun contains(hour: Int): Boolean {
        if (startHour == endHour) {
            // Faixa degenerada: silêncio de uma hora, não o dia inteiro. Silenciar
            // 24h é o que `quotaAlertsEnabled = false` faz, e com um nome honesto.
            return hour == startHour
        }
        if (startHour < endHour) {
            return hour >= startHour && hour < endHour
        }
        return hour >= startHour || hour < endHour
    }
}

/**
 * Um alerta a ser entregue fora da janela do app.
 *
 * Carrega apenas o fato — a frase é montada na borda da UI, como em
 * [com.usagemonitor.presentation.viewmodel.DashboardToast].
 */
sealed interface UsageAlert {

    /** Uma cota cruzou um limiar configurado dentro da janela corrente. */
    data class QuotaThreshold(
        val target: UsageTargetKey,
        val targetLabel: String,
        val quotaLabel: String,
        val thresholdPercent: Int,
        /** Percentual real no momento do disparo; pode passar do limiar cruzado. */
        val actualPercent: Int,
        val periodEndAt: Instant,
        val hasKnownResetAt: Boolean
    ) : UsageAlert

    /**
     * Uma cota que tinha cruzado limiar na janela anterior reiniciou (#398, Y2):
     * dá para voltar a usar. [nextResetAt] é o fim da janela nova.
     */
    data class QuotaReset(
        val target: UsageTargetKey,
        val targetLabel: String,
        val quotaLabel: String,
        val nextResetAt: Instant
    ) : UsageAlert

    /**
     * Uma cota acima do limiar reinicia em [minutesLeft] minutos (#408, AA4): dá para
     * planejar a volta. Um por janela; não é crítico — não diz que o uso vai parar.
     */
    data class ResetSoon(
        val target: UsageTargetKey,
        val targetLabel: String,
        val quotaLabel: String,
        val actualPercent: Int,
        val resetAt: Instant,
        val minutesLeft: Int
    ) : UsageAlert

    /** Uma sessão CLI com interação recente saturou a janela de contexto. */
    data class SessionSaturated(
        val sessionId: String,
        val projectName: String?
    ) : UsageAlert

    /**
     * O último pedido de uma sessão CLI não recebeu resposta dentro do limiar.
     *
     * Carrega ausência de resposta, e não "processo travado": a evidência está no
     * transcript, e o app não olha o sistema operacional. A frase montada na borda
     * da UI mantém a mesma reserva.
     */
    data class SessionStalled(
        val sessionId: String,
        val projectName: String?,
        val pendingSince: Instant,
        val pendingMillis: Long
    ) : UsageAlert

    /**
     * O consumo de hoje está muito acima do hábito do próprio usuário.
     *
     * Pergunta diferente da de [QuotaThreshold], e por isso alerta separado: lá é
     * "quão perto do teto", aqui é "isso é normal para mim". Um dia três vezes
     * acima do habitual não cruza limiar nenhum enquanto estiver longe do limite.
     */
    data class SpendSpike(
        val target: UsageTargetKey,
        val targetLabel: String,
        val quotaLabel: String,
        val factor: Double,
        val todayDelta: Long,
        val baselineDelta: Long,
        val baselineDays: Int,
        val quotaTotal: Long,
        val unit: UsageUnit
    ) : UsageAlert
}

/** Piso do alerta crítico (#408): a partir daqui o limiar é o urgente dos padrões, não o aviso antecipado. */
const val CRITICAL_ALERT_PERCENT = 90

/**
 * Alerta crítico (#408): uma cota em [CRITICAL_ALERT_PERCENT]% ou mais, o que inclui a
 * esgotada. Dono único da gravidade — o som do bot (AA26), o modo foco (AA8) e o lote
 * (AA25) perguntam aqui, para "crítico" nunca ter duas definições. Sessão, reinício e
 * anomalia não são críticos: nenhum deles diz que o uso vai parar.
 */
fun isCriticalAlert(alert: UsageAlert): Boolean =
    alert is UsageAlert.QuotaThreshold && alert.actualPercent >= CRITICAL_ALERT_PERCENT

/**
 * Memória de disparo entre passadas do polling.
 *
 * Sem ela, o laço de 10 minutos reemitiria o mesmo alerta a cada coleta enquanto
 * a cota permanecesse acima do limiar.
 */
data class UsageAlertState(
    val quotaWindows: Map<QuotaAlertScope, FiredQuotaWindow> = emptyMap(),
    val firedSessionIds: Set<String> = emptySet(),
    val firedStalledSessionIds: Set<String> = emptySet(),
    /**
     * O último dia local em que cada cota já avisou sobre anomalia.
     *
     * O dia, e não a janela de cota: um dia contém quatro ou cinco janelas de 5h,
     * e a métrica é diária. É a virada do dia que rearma o aviso.
     */
    val firedSpikeDays: Map<QuotaAlertScope, LocalDate> = emptyMap()
) {
    companion object {
        val EMPTY = UsageAlertState()
    }
}

/** Identidade de uma cota através dos períodos: não inclui o reset, de propósito. */
data class QuotaAlertScope(
    val target: UsageTargetKey,
    val quotaLabel: String,
    val periodType: PeriodType
)

/** Limiares já disparados dentro de uma janela específica. */
data class FiredQuotaWindow(
    val periodEndAt: Instant,
    val firedPercents: Set<Int> = emptySet(),
    /**
     * A janela anterior alertou e o aviso de reinício ainda não saiu (#398, Y2) —
     * caiu no silêncio. Fica pendente até sair, como os limiares: adia, não consome.
     */
    val resetPending: Boolean = false,
    /** O lembrete antes do reinício (#408, AA4) já saiu nesta janela. */
    val reminded: Boolean = false
)

/** Alertas a emitir agora e o estado a guardar para a próxima passada. */
data class UsageAlertEvaluation(
    val alerts: List<UsageAlert> = emptyList(),
    val state: UsageAlertState = UsageAlertState.EMPTY
)

/**
 * Decide o que alertar a partir do estado corrente do dashboard e do semáforo.
 *
 * Função pura: mesma entrada, mesma saída, sem relógio próprio nem I/O.
 *
 * `currentLocalHour` é a hora local já resolvida por quem chama — o domain não
 * conhece fuso de apresentação. `null` significa "não sei a hora", e nesse caso
 * o silêncio não se aplica: deixar de alertar por não saber a hora seria perder
 * o alerta em silêncio.
 */
fun evaluateUsageAlerts(
    stats: List<ApiUsageStats>,
    sessionPulse: SessionPulse,
    previous: UsageAlertState,
    settings: UsageAlertSettings,
    now: Instant,
    currentLocalHour: Int? = null,
    stalledSessions: List<StalledCliSession> = emptyList(),
    spikes: List<UsageSpike> = emptyList(),
    deferAll: Boolean = false
): UsageAlertEvaluation {
    val snoozed = settings.snoozedUntilEpochMillis?.let { until -> now.toEpochMilliseconds() < until } == true
    val silenced = deferAll || snoozed || (currentLocalHour != null && settings.quietHours?.contains(currentLocalHour) == true)
    val focused = settings.focusUntilEpochMillis?.let { until -> now.toEpochMilliseconds() < until } == true
    // No foco, o que não é crítico é adiado pelo mesmo caminho do silêncio; a cota
    // decide por leitura, porque a mesma janela pode virar crítica antes do fim do foco.
    val deferred = silenced || focused

    val quotaResult = evaluateQuotaAlerts(
        stats = stats,
        previous = previous.quotaWindows,
        settings = settings,
        now = now,
        silenced = silenced,
        focused = focused
    )
    val sessionResult = evaluateSessionAlerts(
        pulse = sessionPulse,
        previous = previous.firedSessionIds,
        settings = settings,
        silenced = deferred
    )
    val stalledResult = evaluateStalledSessionAlerts(
        stalledSessions = stalledSessions,
        previous = previous.firedStalledSessionIds,
        settings = settings,
        silenced = deferred
    )

    val spikeResult = evaluateSpikeAlerts(
        spikes = spikes,
        previous = previous.firedSpikeDays,
        settings = settings,
        silenced = deferred
    )

    return UsageAlertEvaluation(
        alerts = quotaResult.alerts + sessionResult.alerts + stalledResult.alerts + spikeResult.alerts,
        state = UsageAlertState(
            quotaWindows = quotaResult.windows,
            firedSessionIds = sessionResult.firedIds,
            firedStalledSessionIds = stalledResult.firedIds,
            firedSpikeDays = spikeResult.firedDays
        )
    )
}

private data class QuotaAlertResult(
    val alerts: List<UsageAlert>,
    val windows: Map<QuotaAlertScope, FiredQuotaWindow>
)

private fun evaluateQuotaAlerts(
    stats: List<ApiUsageStats>,
    previous: Map<QuotaAlertScope, FiredQuotaWindow>,
    settings: UsageAlertSettings,
    now: Instant,
    silenced: Boolean,
    focused: Boolean = false
): QuotaAlertResult {
    if (!settings.quotaAlertsEnabled) {
        // Alerta desligado não pode deixar rastro: religá-lo tem de voltar a
        // avisar sobre a janela corrente, não herdar disparos de quando estava
        // ligado.
        return QuotaAlertResult(emptyList(), emptyMap())
    }

    val alerts = mutableListOf<UsageAlert>()
    val windows = mutableMapOf<QuotaAlertScope, FiredQuotaWindow>()

    for (stat in stats) {
        // Por conta (#408, AA10): sem limiar nenhum, a conta não deixa rastro, como o
        // alerta de cota desligado.
        val thresholds = settings.quotaPercentsFor(stat.targetKey)
        if (thresholds.isEmpty()) continue
        for (quota in stat.quotas) {
            val scope = QuotaAlertScope(
                target = stat.targetKey,
                quotaLabel = quota.label,
                periodType = quota.periodType
            )
            if (quota.total <= 0L || quota.isExpiredAt(now)) {
                // Janela vencida descreve um período que não existe mais: alertar
                // sobre ela seria alertar sobre o passado. O valor novo só vem da
                // próxima coleta. A memória da janela segue adiante (#398, Y2): sem
                // ela, a leitura nova não saberia que a anterior tinha alertado.
                previous[scope]?.let { stored -> windows[scope] = stored }
                continue
            }

            val storedWindow = previous[scope]
            val isSameWindow = storedWindow != null && isSamePeriod(storedWindow.periodEndAt, quota.periodEndAt)
            val actualPercent = quotaPercentUsed(quota)
            val alreadyFired = if (isSameWindow) {
                rearmedThresholds(storedWindow.firedPercents, actualPercent, quota)
            } else {
                emptySet()
            }
            val targetLabel = stat.profileLabel?.takeIf { label -> label.isNotBlank() } ?: stat.apiName
            // Reinício: a janela virou e a anterior tinha alertado — ou o aviso
            // ficou pendente no silêncio. Só com reinício conhecido: saldo
            // pré-pago não "reinicia".
            val resetDue = settings.quotaResetAlertsEnabled && quota.hasKnownResetAt && when {
                storedWindow == null -> false
                isSameWindow -> storedWindow.resetPending
                else -> storedWindow.firedPercents.isNotEmpty()
            }
            // Reinício não é crítico: no foco, fica pendente como no silêncio.
            val resetDeferred = silenced || focused
            if (resetDue && !resetDeferred) {
                alerts += UsageAlert.QuotaReset(
                    target = stat.targetKey,
                    targetLabel = targetLabel,
                    quotaLabel = quota.label,
                    nextResetAt = quota.periodEndAt
                )
            }
            val resetPending = resetDue && resetDeferred

            val crossed = thresholds.filter { threshold -> actualPercent >= threshold }
            val pending = crossed.filter { threshold -> threshold !in alreadyFired }

            // Lembrete antes do reinício (#408, AA4): só cota acima do primeiro limiar e
            // com reinício conhecido, um por janela. No silêncio e no foco fica para a
            // próxima leitura — se o reinício chegar antes, não há mais o que lembrar.
            val alreadyReminded = isSameWindow && storedWindow.reminded
            val minutesLeft = (quota.periodEndAt - now).inWholeMinutes
            val reminderWindow = settings.resetReminderMinutes
            val reminderDue = reminderWindow != null && quota.hasKnownResetAt && crossed.isNotEmpty() && !alreadyReminded &&
                quota.periodEndAt > now && minutesLeft < reminderWindow
            if (reminderDue && !resetDeferred) {
                alerts += UsageAlert.ResetSoon(
                    target = stat.targetKey,
                    targetLabel = targetLabel,
                    quotaLabel = quota.label,
                    actualPercent = actualPercent,
                    resetAt = quota.periodEndAt,
                    minutesLeft = minutesLeft.toInt().coerceAtLeast(1)
                )
            }
            val reminded = alreadyReminded || (reminderDue && !resetDeferred)

            // Foco (#408, AA8): abaixo do crítico, o limiar espera como no silêncio.
            val focusDeferred = focused && actualPercent < CRITICAL_ALERT_PERCENT
            if (silenced || focusDeferred || pending.isEmpty()) {
                // No silêncio o limiar cruzado não é marcado como disparado: o
                // consumo só cresce dentro de uma janela, então o alerta volta a
                // ser avaliado — e emitido — quando o silêncio terminar. Marcá-lo
                // aqui perderia o aviso para sempre.
                windows[scope] = FiredQuotaWindow(quota.periodEndAt, alreadyFired, resetPending, reminded)
                continue
            }

            // Um alerta por limiar cruzado: quem pula de 70% para 95% entre duas
            // coletas precisa saber que passou dos dois.
            for (threshold in pending) {
                alerts += UsageAlert.QuotaThreshold(
                    target = stat.targetKey,
                    targetLabel = targetLabel,
                    quotaLabel = quota.label,
                    thresholdPercent = threshold,
                    actualPercent = actualPercent,
                    periodEndAt = quota.periodEndAt,
                    hasKnownResetAt = quota.hasKnownResetAt
                )
            }
            windows[scope] = FiredQuotaWindow(quota.periodEndAt, alreadyFired + pending, resetPending, reminded)
        }
    }

    return QuotaAlertResult(alerts, windows)
}

private data class SessionAlertResult(
    val alerts: List<UsageAlert>,
    val firedIds: Set<String>
)

private fun evaluateSessionAlerts(
    pulse: SessionPulse,
    previous: Set<String>,
    settings: UsageAlertSettings,
    silenced: Boolean
): SessionAlertResult {
    if (!settings.sessionAlertsEnabled) {
        return SessionAlertResult(emptyList(), emptySet())
    }

    // Só saturada vira notificação. "Atenção" apareceu em 7 das 70 sessões
    // medidas (ver CliSessionHealthThresholds): notificar nesse patamar tornaria
    // o alerta rotina e, portanto, ignorável.
    val saturated = pulse.alerts.filter { alert -> alert.health == CliSessionHealth.SATURATED }
    val saturatedIds = saturated.map { alert -> alert.sessionId }.toSet()

    // O estado só guarda sessão ainda presente no pulso. Uma sessão que saiu da
    // janela de atividade e volta saturada depois é um problema novo, e merece
    // um aviso novo.
    val stillKnown = previous.intersect(saturatedIds)

    if (silenced) {
        return SessionAlertResult(emptyList(), stillKnown)
    }

    val pending = saturated.filter { alert -> alert.sessionId !in stillKnown }
    val alerts = pending.map { alert ->
        UsageAlert.SessionSaturated(
            sessionId = alert.sessionId,
            projectName = alert.projectName
        )
    }

    return SessionAlertResult(alerts, stillKnown + pending.map { alert -> alert.sessionId })
}

/**
 * Um aviso por sessão que ficou sem resposta.
 *
 * Mesma anatomia de [evaluateSessionAlerts], e pelas mesmas razões: desligar o
 * alerta zera o estado, para religá-lo voltar a avisar sobre o que está
 * acontecendo agora; o silêncio adia sem marcar, porque a pendência só cresce
 * dentro da janela de idade e o aviso continua verdadeiro quando o silêncio
 * terminar; e o estado só guarda sessão ainda presente na lista — uma sessão que
 * saiu (respondeu, ou passou do teto de idade) e volta a ficar sem resposta é um
 * problema novo e merece aviso novo.
 */
private fun evaluateStalledSessionAlerts(
    stalledSessions: List<StalledCliSession>,
    previous: Set<String>,
    settings: UsageAlertSettings,
    silenced: Boolean
): SessionAlertResult {
    if (!settings.stalledSessionAlertsEnabled) {
        return SessionAlertResult(emptyList(), emptySet())
    }

    val currentIds = stalledSessions.map { stalled -> stalled.sessionId }.toSet()
    val stillKnown = previous.intersect(currentIds)

    if (silenced) {
        return SessionAlertResult(emptyList(), stillKnown)
    }

    val pending = stalledSessions.filter { stalled -> stalled.sessionId !in stillKnown }
    val alerts = pending.map { stalled ->
        UsageAlert.SessionStalled(
            sessionId = stalled.sessionId,
            projectName = stalled.projectName,
            pendingSince = stalled.pendingSince,
            pendingMillis = stalled.pendingMillis
        )
    }

    return SessionAlertResult(alerts, stillKnown + pending.map { stalled -> stalled.sessionId })
}

private data class SpikeAlertResult(
    val alerts: List<UsageAlert>,
    val firedDays: Map<QuotaAlertScope, LocalDate>
)

/**
 * Um aviso por cota e por dia local.
 *
 * Desligar zera o estado e o silêncio adia sem marcar, como nos outros três. Mas
 * a memória tem uma diferença que não é detalhe: ela **não é podada** pelo que
 * está na lista corrente, ao contrário de [evaluateQuotaAlerts]. O fator é
 * `hoje / mediana` e os dois lados crescem ao longo do dia, então uma cota pode
 * sair da lista de anomalias e voltar no mesmo dia; podando pela lista corrente,
 * a volta seria um aviso novo sobre o mesmo dia. A entrada de cada escopo é
 * substituída quando o dia vira, e o mapa é limitado pelo número de cotas que o
 * app conhece.
 */
private fun evaluateSpikeAlerts(
    spikes: List<UsageSpike>,
    previous: Map<QuotaAlertScope, LocalDate>,
    settings: UsageAlertSettings,
    silenced: Boolean
): SpikeAlertResult {
    if (!settings.spikeAlertsEnabled) {
        // Alerta desligado não deixa rastro: religá-lo tem de voltar a avisar
        // sobre o dia corrente, não herdar disparos de quando estava ligado.
        return SpikeAlertResult(emptyList(), emptyMap())
    }

    if (silenced) {
        return SpikeAlertResult(emptyList(), previous)
    }

    val alerts = mutableListOf<UsageAlert>()
    val firedDays = previous.toMutableMap()

    for (spike in spikes) {
        val scope = QuotaAlertScope(
            target = spike.target,
            quotaLabel = spike.quotaLabel,
            periodType = spike.periodType
        )
        if (firedDays[scope] == spike.localDate) {
            continue
        }

        alerts += UsageAlert.SpendSpike(
            target = spike.target,
            targetLabel = spike.targetLabel,
            quotaLabel = spike.quotaLabel,
            factor = spike.factor,
            todayDelta = spike.baseline.todayDelta,
            baselineDelta = spike.baseline.baselineDelta,
            baselineDays = spike.baseline.completeDays,
            quotaTotal = spike.quotaTotal,
            unit = spike.unit
        )
        firedDays[scope] = spike.localDate
    }

    return SpikeAlertResult(alerts, firedDays)
}

/**
 * Percentual inteiro da cota, arredondado para baixo.
 *
 * Para baixo porque o limiar é um piso: 89,9% não cruzou 90%. Arredondar para o
 * mais próximo dispararia o alerta de 90% antes de a cota chegar lá.
 */
private fun quotaPercentUsed(quota: QuotaInfo): Int {
    return (quota.percentageUsed * 100f).toInt().coerceIn(0, 100)
}

/** Folga, em pontos, para soltar um limiar numa cota sem reinício conhecido. */
private const val QUOTA_REARM_MARGIN_POINTS = 7

/**
 * Limiares ainda disparados. Sem reinício conhecido (crédito, saldo), o limiar
 * que caiu com folga sai da memória e avisa de novo ao cruzar.
 */
private fun rearmedThresholds(fired: Set<Int>, actualPercent: Int, quota: QuotaInfo): Set<Int> {
    if (quota.hasKnownResetAt) return fired
    return fired.filter { threshold ->
        actualPercent > (threshold - QUOTA_REARM_MARGIN_POINTS).coerceAtLeast(0)
    }.toSet()
}

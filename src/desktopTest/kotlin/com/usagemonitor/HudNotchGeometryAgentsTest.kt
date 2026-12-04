package com.usagemonitor

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.presentation.ui.HudAccount
import com.usagemonitor.presentation.ui.HudQuota
import com.usagemonitor.presentation.ui.components.AppTone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Altura do bloco de agentes em execução no balão (A06d-geo): mesma soma para a conta completa e a observada. */
class HudNotchGeometryAgentsTest {

    private fun account(label: String, source: ApiSource, quotas: List<Pair<String, String>>): HudAccount {
        return HudAccount(
            // Só Anthropic exige perfil; as demais fontes não aceitam um.
            targetKey = UsageTargetKey(source, if (source == ApiSource.ANTHROPIC) label else null),
            label = label,
            statusLabel = "Normal",
            tone = AppTone.OK,
            quotas = quotas.map { (short, percent) ->
                HudQuota(short, percent, 0.5f, AppTone.OK, resetText = null, hasForecast = true)
            },
            focusIndex = 0
        )
    }

    private fun agents(count: Int): List<SubagentSummary> = List(count) { index ->
        SubagentSummary(
            agentId = "agente-$index",
            description = "Dev $index",
            agentType = "frontend-dev",
            model = null,
            turnCount = 1,
            totalTokens = 0L,
            costMicros = 0L,
            unpricedTurnCount = 0,
            maxContextTokens = 0L,
            activeMillis = 60_000L,
            startMillis = 0L,
            endMillis = 60_000L,
            lastWriteMillis = 60_000L,
            state = SubagentState.RUNNING
        )
    }

    @Test
    fun `dois agentes em execucao somam separador mais bloco no balao da conta completa`() {
        val without = account("Padrão", ApiSource.ANTHROPIC, listOf("5h" to "9%"))
        val with = without.copy(runningAgents = agents(2))

        val grown = hudBalloonHeight(with) - hudBalloonHeight(without)

        assertEquals(HUD_BALLOON_SECTION_GAP + hudSessionBoxHeight(0, 2), grown)
        assertTrue(grown > 0.dp)
    }

    @Test
    fun `dois agentes em execucao somam separador mais bloco no balao da conta observada`() {
        val without = account("Padrão", ApiSource.OPENCODE, listOf("5h" to "9%"))
        val with = without.copy(runningAgents = agents(2))

        val grown = hudObservedBalloonHeight(with, Dp.Infinity) - hudObservedBalloonHeight(without, Dp.Infinity)

        assertEquals(HUD_BALLOON_SECTION_GAP + hudSessionBoxHeight(0, 2), grown)
        assertTrue(grown > 0.dp)
    }

    @Test
    fun `sem agente em execucao a altura do balao nao muda`() {
        val semAgentes = account("Padrão", ApiSource.ANTHROPIC, listOf("5h" to "9%"))
        val vazio = semAgentes.copy(runningAgents = emptyList())
        assertEquals(hudBalloonHeight(semAgentes), hudBalloonHeight(vazio))

        val observada = account("Padrão", ApiSource.OPENCODE, listOf("5h" to "9%"))
        assertEquals(
            hudObservedBalloonHeight(observada, Dp.Infinity),
            hudObservedBalloonHeight(observada.copy(runningAgents = emptyList()), Dp.Infinity)
        )
    }

    @Test
    fun `bloco de agentes tem cabecalho em corpo de 17 dp, 31 dp por agente visivel e uma linha de mais`() {
        assertEquals(0.dp, hudRunningAgentsBlockHeight(0))
        assertEquals(17.dp + 31.dp * 2, hudRunningAgentsBlockHeight(2))
        assertEquals(17.dp + 31.dp * 3, hudRunningAgentsBlockHeight(3))
        assertEquals(17.dp + 31.dp * 3 + 14.dp, hudRunningAgentsBlockHeight(5))
        assertEquals(17.dp + 31.dp * 3 + 14.dp, hudRunningAgentsBlockHeight(7))
    }
}

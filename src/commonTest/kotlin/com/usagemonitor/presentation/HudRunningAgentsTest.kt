package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.presentation.ui.HudRunningAgentRow
import com.usagemonitor.presentation.ui.hudRunningAgentLines
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HudRunningAgentsTest {

    private fun agent(
        agentId: String,
        description: String?,
        agentType: String?,
        activeMillis: Long
    ): SubagentSummary {
        return SubagentSummary(
            agentId = agentId,
            description = description,
            agentType = agentType,
            model = null,
            turnCount = 1,
            totalTokens = 0L,
            costMicros = 0L,
            unpricedTurnCount = 0,
            maxContextTokens = 0L,
            activeMillis = activeMillis,
            startMillis = 0L,
            endMillis = activeMillis,
            lastWriteMillis = activeMillis,
            state = SubagentState.RUNNING
        )
    }

    @Test
    fun `no running agent gives no lines`() {
        assertNull(hudRunningAgentLines(emptyList(), AppLanguage.PT))
    }

    @Test
    fun `header counts agents in portuguese and english`() {
        val agents = listOf(
            agent("a1", "Dev trilha C", "frontend-dev", 43 * 60_000L),
            agent("a2", "Dev trilha A", "backend-dev", 45 * 60_000L),
            agent("a3", "Dev trilha D", "prototype-dev", 38 * 60_000L)
        )

        assertEquals("3 agentes em paralelo", hudRunningAgentLines(agents, AppLanguage.PT)?.header)
        assertEquals("3 agents in parallel", hudRunningAgentLines(agents, AppLanguage.EN)?.header)
    }

    @Test
    fun `header uses singular for one agent`() {
        val agents = listOf(agent("a1", "Dev trilha C", "frontend-dev", 43 * 60_000L))

        assertEquals("1 agente em paralelo", hudRunningAgentLines(agents, AppLanguage.PT)?.header)
        assertEquals("1 agent in parallel", hudRunningAgentLines(agents, AppLanguage.EN)?.header)
    }

    @Test
    fun `row has description as title, state and type with active time as subtitle`() {
        val agents = listOf(agent("a1", "Dev trilha C interface", "frontend-dev", 43 * 60_000L))

        assertEquals(
            listOf(HudRunningAgentRow("Dev trilha C interface", "executando", "frontend-dev · 43min ativo")),
            hudRunningAgentLines(agents, AppLanguage.PT)?.agents
        )
    }

    @Test
    fun `english row uses running and active`() {
        val agents = listOf(agent("a1", "Dev trilha C interface", "frontend-dev", 43 * 60_000L))

        assertEquals(
            listOf(HudRunningAgentRow("Dev trilha C interface", "running", "frontend-dev · 43min active")),
            hudRunningAgentLines(agents, AppLanguage.EN)?.agents
        )
    }

    @Test
    fun `active time from one hour uses the hour format`() {
        val agents = listOf(agent("a1", "Dev", "backend-dev", 176 * 60_000L))

        assertEquals(
            listOf(HudRunningAgentRow("Dev", "executando", "backend-dev · 2h56 ativo")),
            hudRunningAgentLines(agents, AppLanguage.PT)?.agents
        )
    }

    @Test
    fun `missing description uses the type as title and keeps only active time`() {
        val agents = listOf(agent("a1", null, "backend-dev", 5 * 60_000L))

        assertEquals(
            listOf(HudRunningAgentRow("backend-dev", "executando", "5min ativo")),
            hudRunningAgentLines(agents, AppLanguage.PT)?.agents
        )
    }

    @Test
    fun `missing meta uses the agent label as title`() {
        val agents = listOf(agent("a1", null, null, 12 * 60_000L))

        assertEquals(
            listOf(HudRunningAgentRow("Agente", "executando", "12min ativo")),
            hudRunningAgentLines(agents, AppLanguage.PT)?.agents
        )
    }

    @Test
    fun `shows at most three agents in order and counts the rest`() {
        val agents = (1..5).map { index -> agent("a$index", "Agente $index", "tipo", index * 60_000L) }

        val lines = hudRunningAgentLines(agents, AppLanguage.PT)

        assertEquals(
            listOf(
                HudRunningAgentRow("Agente 1", "executando", "tipo · 1min ativo"),
                HudRunningAgentRow("Agente 2", "executando", "tipo · 2min ativo"),
                HudRunningAgentRow("Agente 3", "executando", "tipo · 3min ativo")
            ),
            lines?.agents
        )
        assertEquals("+2 em execução", lines?.moreLine)
    }

    @Test
    fun `english more line counts the rest as running`() {
        val agents = (1..5).map { index -> agent("a$index", "Agente $index", "tipo", index * 60_000L) }

        assertEquals("+2 running", hudRunningAgentLines(agents, AppLanguage.EN)?.moreLine)
    }

    @Test
    fun `no more line when every agent fits`() {
        val agents = (1..3).map { index -> agent("a$index", "Agente $index", "tipo", index * 60_000L) }

        assertNull(hudRunningAgentLines(agents, AppLanguage.PT)?.moreLine)
    }
}

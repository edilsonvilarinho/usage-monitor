package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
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
    fun `row joins description, type and active time`() {
        val agents = listOf(agent("a1", "Dev trilha C interface", "frontend-dev", 43 * 60_000L))

        assertEquals(
            listOf("Dev trilha C interface · frontend-dev · 43min"),
            hudRunningAgentLines(agents, AppLanguage.PT)?.rows
        )
    }

    @Test
    fun `active time from one hour uses the hour format`() {
        val agents = listOf(agent("a1", "Dev", "backend-dev", 176 * 60_000L))

        assertEquals(
            listOf("Dev · backend-dev · 2h56"),
            hudRunningAgentLines(agents, AppLanguage.PT)?.rows
        )
    }

    @Test
    fun `missing meta leaves only the active time in the row`() {
        val agents = listOf(agent("a1", null, null, 12 * 60_000L))

        assertEquals(listOf("12min"), hudRunningAgentLines(agents, AppLanguage.PT)?.rows)
    }

    @Test
    fun `shows at most three agents in order and counts the rest`() {
        val agents = (1..5).map { index -> agent("a$index", "Agente $index", "tipo", index * 60_000L) }

        val lines = hudRunningAgentLines(agents, AppLanguage.PT)

        assertEquals(
            listOf("Agente 1 · tipo · 1min", "Agente 2 · tipo · 2min", "Agente 3 · tipo · 3min"),
            lines?.rows
        )
        assertEquals("+2", lines?.moreLine)
    }

    @Test
    fun `no more line when every agent fits`() {
        val agents = (1..3).map { index -> agent("a$index", "Agente $index", "tipo", index * 60_000L) }

        assertNull(hudRunningAgentLines(agents, AppLanguage.PT)?.moreLine)
    }
}

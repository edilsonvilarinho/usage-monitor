package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class CliSubagentSortTest {

    private fun agent(
        id: String,
        description: String? = null,
        agentType: String? = null,
        model: String? = null,
        turns: Int = 1,
        tokens: Long = 0L,
        costMicros: Long = 0L,
        activeMillis: Long = 0L,
        maxContext: Long = 0L,
        startMillis: Long = 0L,
        state: SubagentState = SubagentState.FINISHED
    ): SubagentSummary = SubagentSummary(
        agentId = id,
        description = description,
        agentType = agentType,
        model = model,
        turnCount = turns,
        totalTokens = tokens,
        costMicros = costMicros,
        unpricedTurnCount = 0,
        maxContextTokens = maxContext,
        activeMillis = activeMillis,
        startMillis = startMillis,
        endMillis = startMillis + 1_000L,
        lastWriteMillis = startMillis + 1_000L,
        state = state
    )

    /** a1 inicia em 2000, a2 em 1000, a3 em 3000; cada coluna tem valores distintos, exceto onde o teste diz o contrário. */
    private val fixture = listOf(
        agent(
            id = "a1", description = "Beta", agentType = "Explore", model = "haiku", turns = 2, tokens = 100L,
            costMicros = 50L, activeMillis = 300L, maxContext = 10L, startMillis = 2_000L, state = SubagentState.RUNNING
        ),
        agent(
            id = "a2", description = "Alfa", agentType = "Plan", model = "opus", turns = 5, tokens = 300L,
            costMicros = 10L, activeMillis = 100L, maxContext = 30L, startMillis = 1_000L, state = SubagentState.STOPPED
        ),
        agent(
            id = "a3", description = "Gama", agentType = "Explore", model = "sonnet", turns = 1, tokens = 200L,
            costMicros = 20L, activeMillis = 200L, maxContext = 20L, startMillis = 3_000L, state = SubagentState.FINISHED
        )
    )

    private fun idsOf(column: CliSubagentSortColumn, descending: Boolean): List<String> {
        return sortCliSubagents(fixture, CliSubagentSort(column, descending)).map { agent -> agent.agentId }
    }

    @Test
    fun `sem ordenacao devolve a lista como veio`() {
        assertSame(fixture, sortCliSubagents(fixture, null))
    }

    @Test
    fun `coluna agente ordena pelo nome exibido, descendente e ascendente`() {
        assertEquals(listOf("a3", "a1", "a2"), idsOf(CliSubagentSortColumn.AGENT, descending = true))
        assertEquals(listOf("a2", "a1", "a3"), idsOf(CliSubagentSortColumn.AGENT, descending = false))
    }

    @Test
    fun `coluna tipo ordena pelo texto e desempata por inicio`() {
        // Explore (a1 inicia antes de a3) e Plan (a2).
        assertEquals(listOf("a2", "a1", "a3"), idsOf(CliSubagentSortColumn.TYPE, descending = true))
        assertEquals(listOf("a1", "a3", "a2"), idsOf(CliSubagentSortColumn.TYPE, descending = false))
    }

    @Test
    fun `coluna modelo ordena pelo texto`() {
        assertEquals(listOf("a3", "a2", "a1"), idsOf(CliSubagentSortColumn.MODEL, descending = true))
        assertEquals(listOf("a1", "a2", "a3"), idsOf(CliSubagentSortColumn.MODEL, descending = false))
    }

    @Test
    fun `coluna inicio-fim ordena pelo inicio`() {
        assertEquals(listOf("a3", "a1", "a2"), idsOf(CliSubagentSortColumn.START_END, descending = true))
        assertEquals(listOf("a2", "a1", "a3"), idsOf(CliSubagentSortColumn.START_END, descending = false))
    }

    @Test
    fun `coluna tempo ordena pelo tempo ativo`() {
        assertEquals(listOf("a1", "a3", "a2"), idsOf(CliSubagentSortColumn.TIME, descending = true))
        assertEquals(listOf("a2", "a3", "a1"), idsOf(CliSubagentSortColumn.TIME, descending = false))
    }

    @Test
    fun `coluna turnos ordena pelo numero de turnos`() {
        assertEquals(listOf("a2", "a1", "a3"), idsOf(CliSubagentSortColumn.TURNS, descending = true))
        assertEquals(listOf("a3", "a1", "a2"), idsOf(CliSubagentSortColumn.TURNS, descending = false))
    }

    @Test
    fun `coluna tokens ordena pelo total de tokens`() {
        assertEquals(listOf("a2", "a3", "a1"), idsOf(CliSubagentSortColumn.TOKENS, descending = true))
        assertEquals(listOf("a1", "a3", "a2"), idsOf(CliSubagentSortColumn.TOKENS, descending = false))
    }

    @Test
    fun `coluna custo ordena pelo custo em micros`() {
        assertEquals(listOf("a1", "a3", "a2"), idsOf(CliSubagentSortColumn.COST, descending = true))
        assertEquals(listOf("a2", "a3", "a1"), idsOf(CliSubagentSortColumn.COST, descending = false))
    }

    @Test
    fun `coluna contexto max ordena pelo contexto maximo`() {
        assertEquals(listOf("a2", "a3", "a1"), idsOf(CliSubagentSortColumn.MAX_CONTEXT, descending = true))
        assertEquals(listOf("a1", "a3", "a2"), idsOf(CliSubagentSortColumn.MAX_CONTEXT, descending = false))
    }

    @Test
    fun `coluna estado ordena pela ordem de declaracao do estado`() {
        // RUNNING (a1) < FINISHED (a3) < STOPPED (a2).
        assertEquals(listOf("a2", "a3", "a1"), idsOf(CliSubagentSortColumn.STATE, descending = true))
        assertEquals(listOf("a1", "a3", "a2"), idsOf(CliSubagentSortColumn.STATE, descending = false))
    }

    @Test
    fun `valor nulo fica no fim nas duas direcoes`() {
        val withNull = listOf(
            agent(id = "a1", agentType = null, startMillis = 1_000L),
            agent(id = "a2", agentType = "Plan", startMillis = 2_000L),
            agent(id = "a3", agentType = "Explore", startMillis = 3_000L)
        )
        val descending = sortCliSubagents(withNull, CliSubagentSort(CliSubagentSortColumn.TYPE, descending = true))
        val ascending = sortCliSubagents(withNull, CliSubagentSort(CliSubagentSortColumn.TYPE, descending = false))
        assertEquals(listOf("a2", "a3", "a1"), descending.map { agent -> agent.agentId })
        assertEquals(listOf("a3", "a2", "a1"), ascending.map { agent -> agent.agentId })
    }

    @Test
    fun `empate de valor desempata por inicio e depois por agentId em qualquer direcao`() {
        val tied = listOf(
            agent(id = "agent-b", tokens = 500L, startMillis = 1_000L),
            agent(id = "agent-c", tokens = 500L, startMillis = 500L),
            agent(id = "agent-a", tokens = 500L, startMillis = 1_000L)
        )
        val expected = listOf("agent-c", "agent-a", "agent-b")
        val descending = sortCliSubagents(tied, CliSubagentSort(CliSubagentSortColumn.TOKENS, descending = true))
        val ascending = sortCliSubagents(tied, CliSubagentSort(CliSubagentSortColumn.TOKENS, descending = false))
        assertEquals(expected, descending.map { agent -> agent.agentId })
        assertEquals(expected, ascending.map { agent -> agent.agentId })
    }

    @Test
    fun `clique cicla maior primeiro, menor primeiro e padrao`() {
        val first = nextCliSubagentSort(null, CliSubagentSortColumn.TOKENS)
        assertEquals(CliSubagentSort(CliSubagentSortColumn.TOKENS, descending = true), first)
        val second = nextCliSubagentSort(first, CliSubagentSortColumn.TOKENS)
        assertEquals(CliSubagentSort(CliSubagentSortColumn.TOKENS, descending = false), second)
        assertNull(nextCliSubagentSort(second, CliSubagentSortColumn.TOKENS))
    }

    @Test
    fun `clicar outra coluna comeca em maior primeiro`() {
        val other = nextCliSubagentSort(
            CliSubagentSort(CliSubagentSortColumn.TOKENS, descending = false),
            CliSubagentSortColumn.COST
        )
        assertEquals(CliSubagentSort(CliSubagentSortColumn.COST, descending = true), other)
    }
}

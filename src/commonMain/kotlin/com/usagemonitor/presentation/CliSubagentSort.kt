package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.SubagentSummary

/** Colunas ordenáveis da tabela de agentes do detalhe (A03). Enum próprio, separado de `CliSessionSortColumn`. */
enum class CliSubagentSortColumn {
    AGENT, TYPE, MODEL, START_END, TIME, TURNS, TOKENS, COST, MAX_CONTEXT, STATE
}

/** Ordem ativa da tabela de agentes. `null` no estado da tela é a ordem que veio da consulta. */
data class CliSubagentSort(val column: CliSubagentSortColumn, val descending: Boolean = true)

/** Próximo estado do clique: maior primeiro → menor primeiro → padrão. Outra coluna começa em maior primeiro. */
fun nextCliSubagentSort(current: CliSubagentSort?, column: CliSubagentSortColumn): CliSubagentSort? {
    if (current == null || current.column != column) return CliSubagentSort(column, descending = true)
    return if (current.descending) CliSubagentSort(column, descending = false) else null
}

/**
 * Ordena os agentes pela coluna. `null` devolve a lista como veio. Valor nulo fica no fim nas duas
 * direções; empate desempata por início e depois `agentId`, sempre crescentes.
 */
fun sortCliSubagents(agents: List<SubagentSummary>, sort: CliSubagentSort?): List<SubagentSummary> {
    if (sort == null) return agents
    return agents.sortedWith(comparatorOf(sort))
}

private fun comparatorOf(sort: CliSubagentSort): Comparator<SubagentSummary> {
    val byColumn = when (sort.column) {
        CliSubagentSortColumn.AGENT -> byValue(sort.descending) { agent -> agent.description ?: agent.agentType ?: agent.agentId }
        CliSubagentSortColumn.TYPE -> byValue(sort.descending) { agent -> agent.agentType }
        CliSubagentSortColumn.MODEL -> byValue(sort.descending) { agent -> agent.model }
        CliSubagentSortColumn.START_END -> byValue(sort.descending) { agent -> agent.startMillis }
        CliSubagentSortColumn.TIME -> byValue(sort.descending) { agent -> agent.activeMillis }
        CliSubagentSortColumn.TURNS -> byValue(sort.descending) { agent -> agent.turnCount }
        CliSubagentSortColumn.TOKENS -> byValue(sort.descending) { agent -> agent.totalTokens }
        CliSubagentSortColumn.COST -> byValue(sort.descending) { agent -> agent.costMicros }
        CliSubagentSortColumn.MAX_CONTEXT -> byValue(sort.descending) { agent -> agent.maxContextTokens }
        CliSubagentSortColumn.STATE -> byValue(sort.descending) { agent -> agent.state.ordinal }
    }
    return byColumn
        .thenBy { agent -> agent.startMillis }
        .thenBy { agent -> agent.agentId }
}

/** Compara pelo valor; `null` vai para o fim em qualquer direção. */
private fun <K : Comparable<K>> byValue(
    descending: Boolean,
    valueOf: (SubagentSummary) -> K?
): Comparator<SubagentSummary> = Comparator { a, b ->
    val valueA = valueOf(a)
    val valueB = valueOf(b)
    when {
        valueA == null && valueB == null -> 0
        valueA == null -> 1
        valueB == null -> -1
        descending -> valueB.compareTo(valueA)
        else -> valueA.compareTo(valueB)
    }
}

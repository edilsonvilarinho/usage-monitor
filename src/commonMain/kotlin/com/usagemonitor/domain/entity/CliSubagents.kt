package com.usagemonitor.domain.entity

/** Estado de um subagente: concluído pelo meta, parado (interrompido ou sem escrita) ou executando. */
enum class SubagentState { RUNNING, FINISHED, STOPPED }

/** Metadados do `agent-<id>.meta.json`; todos opcionais, meta antigo não tem `model` nem `finished`. */
data class SubagentMeta(
    val description: String? = null,
    val agentType: String? = null,
    val model: String? = null,
    val finished: Boolean? = null
)

/** Sinais do `agent-<id>.jsonl`: mtime da última escrita e se a última linha é interrupção. */
data class SubagentFileSignals(
    val lastWriteMillis: Long,
    val interrupted: Boolean
)

/**
 * Resumo de um agente. `maxContextTokens` é o maior `cache_read` de um turno.
 * `costMicros` soma só turnos com tarifa; `unpricedTurnCount` conta os de fora.
 */
data class SubagentSummary(
    val agentId: String,
    val description: String?,
    val agentType: String?,
    val model: String?,
    val turnCount: Int,
    val totalTokens: Long,
    val costMicros: Long,
    val unpricedTurnCount: Int,
    val maxContextTokens: Long,
    val activeMillis: Long,
    val startMillis: Long,
    val endMillis: Long,
    val lastWriteMillis: Long,
    val state: SubagentState
)

/** Subagentes de uma sessão; a thread principal não entra em `agents`. */
data class CliSessionSubagents(
    val agents: List<SubagentSummary> = emptyList(),
    val mainActiveMillis: Long = 0L,
    val agentsActiveMillis: Long = 0L,
    val wallMillis: Long = 0L,
    val runningCount: Int = 0
)

/**
 * `finished == true` vence tudo. Sem ele, interrupção ou escrita além de
 * [ACTIVE_SESSION_WINDOW_MILLIS] viram parado; no limite exato ainda é executando.
 */
fun subagentStateOf(
    finished: Boolean?,
    interrupted: Boolean,
    lastWriteMillis: Long,
    nowMillis: Long
): SubagentState {
    if (finished == true) {
        return SubagentState.FINISHED
    }
    val idleMillis = nowMillis - lastWriteMillis
    if (interrupted || idleMillis > ACTIVE_SESSION_WINDOW_MILLIS) {
        return SubagentState.STOPPED
    }
    return SubagentState.RUNNING
}

/**
 * Resumo dos subagentes de uma sessão, puro e sem relógio. Turnos sem `agentId` ficam fora.
 * Tempo da principal usa os turnos fora de sidechain, a mesma base de `activeTimeMillisOf`.
 * Agente sem turno não entra; parede cobre todos os turnos; sem arquivo, escrita cai no fim do último turno.
 */
fun cliSessionSubagentsOf(
    turns: List<CliSessionTurn>,
    metadata: Map<String, Pair<SubagentMeta?, SubagentFileSignals?>>,
    nowMillis: Long
): CliSessionSubagents {
    val turnsByAgent = LinkedHashMap<String, MutableList<CliSessionTurn>>()
    for (turn in turns) {
        val agentId = turn.agentId ?: continue
        turnsByAgent.getOrPut(agentId) { mutableListOf() }.add(turn)
    }

    val agents = turnsByAgent
        .map { (agentId, agentTurns) ->
            subagentSummaryOf(
                agentId = agentId,
                agentTurns = agentTurns.sortedBy { turn -> turn.seq },
                entry = metadata[agentId],
                nowMillis = nowMillis
            )
        }
        .sortedWith(compareBy<SubagentSummary>({ agent -> agent.startMillis }, { agent -> agent.agentId }))

    val mainActiveMillis = activeTimeMillisOf(
        turns.filter { turn -> !turn.isSidechain }.sortedBy { turn -> turn.seq }
    )
    // Parede: menor e maior `ts` de todos os turnos da sessão, principal incluída.
    val wallMillis = if (turns.isEmpty()) {
        0L
    } else {
        turns.maxOf { turn -> turn.ts.toEpochMilliseconds() } - turns.minOf { turn -> turn.ts.toEpochMilliseconds() }
    }

    return CliSessionSubagents(
        agents = agents,
        mainActiveMillis = mainActiveMillis,
        agentsActiveMillis = agents.sumOf { agent -> agent.activeMillis },
        wallMillis = wallMillis,
        runningCount = agents.count { agent -> agent.state == SubagentState.RUNNING }
    )
}

/** Monta o resumo de um agente a partir dos turnos já ordenados por `seq`, com um turno no mínimo. */
private fun subagentSummaryOf(
    agentId: String,
    agentTurns: List<CliSessionTurn>,
    entry: Pair<SubagentMeta?, SubagentFileSignals?>?,
    nowMillis: Long
): SubagentSummary {
    val meta = entry?.first
    val signals = entry?.second
    val startMillis = agentTurns.first().ts.toEpochMilliseconds()
    val endMillis = agentTurns.last().ts.toEpochMilliseconds()
    val state = subagentStateOf(
        finished = meta?.finished,
        interrupted = signals?.interrupted ?: false,
        lastWriteMillis = signals?.lastWriteMillis ?: endMillis,
        nowMillis = nowMillis
    )

    return SubagentSummary(
        agentId = agentId,
        description = meta?.description,
        agentType = meta?.agentType,
        model = meta?.model ?: agentTurns.asReversed().firstNotNullOfOrNull { turn -> turn.model },
        turnCount = agentTurns.size,
        totalTokens = agentTurns.sumOf { turn -> turn.totalTokens },
        costMicros = agentTurns.sumOf { turn -> turn.costMicros ?: 0L },
        unpricedTurnCount = agentTurns.count { turn -> turn.costMicros == null },
        maxContextTokens = agentTurns.maxOf { turn -> turn.cacheReadTokens },
        activeMillis = activeTimeMillisOf(agentTurns),
        startMillis = startMillis,
        endMillis = endMillis,
        lastWriteMillis = signals?.lastWriteMillis ?: endMillis,
        state = state
    )
}

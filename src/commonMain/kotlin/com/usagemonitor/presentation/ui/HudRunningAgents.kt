package com.usagemonitor.presentation.ui

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.SubagentSummary

/** Linhas do balão para os agentes em execução de uma conta: cabeçalho, até três agentes e o "+N". */
internal data class HudRunningAgentLines(
    val header: String,
    val rows: List<String>,
    val moreLine: String?
)

/** Quantos agentes entram como linha; o resto vira "+N". */
internal const val HUD_RUNNING_AGENT_ROWS = 3

/**
 * Função pura do balão: sem agente em execução não há linhas (`null`, não "zero agentes").
 * A ordem é a da entrada, que já vem ordenada de `buildHudAccounts`.
 */
internal fun hudRunningAgentLines(agents: List<SubagentSummary>, language: AppLanguage): HudRunningAgentLines? {
    if (agents.isEmpty()) return null
    val count = agents.size
    val header = if (count == 1) {
        localized(language, "1 agente em paralelo", "1 agent in parallel")
    } else {
        localized(language, "$count agentes em paralelo", "$count agents in parallel")
    }
    val rows = agents.take(HUD_RUNNING_AGENT_ROWS).map { agent -> hudRunningAgentRow(agent) }
    val hidden = count - HUD_RUNNING_AGENT_ROWS
    val moreLine = if (hidden > 0) "+$hidden" else null
    return HudRunningAgentLines(header = header, rows = rows, moreLine = moreLine)
}

/** Descrição, tipo e tempo ativo separados por " · ", sem os campos ausentes. */
private fun hudRunningAgentRow(agent: SubagentSummary): String {
    val parts = listOfNotNull(
        agent.description?.takeIf { text -> text.isNotBlank() },
        agent.agentType?.takeIf { text -> text.isNotBlank() },
        formatActiveTime(agent.activeMillis)
    )
    return parts.joinToString(" · ")
}

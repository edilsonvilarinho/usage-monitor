package com.usagemonitor.presentation.ui

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.SubagentSummary

/** Uma linha de agente do balão: descrição como título, estado à direita e subtítulo (tipo e tempo ativo). */
internal data class HudRunningAgentRow(
    val title: String,
    val state: String,
    val subtitle: String?
)

/** Linhas do balão para os agentes em execução de uma conta: cabeçalho, até três agentes e o "+N". */
internal data class HudRunningAgentLines(
    val header: String,
    val agents: List<HudRunningAgentRow>,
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
    val rows = agents.take(HUD_RUNNING_AGENT_ROWS).map { agent -> hudRunningAgentRow(agent, language) }
    val hidden = count - HUD_RUNNING_AGENT_ROWS
    val moreLine = if (hidden > 0) localized(language, "+$hidden em execução", "+$hidden running") else null
    return HudRunningAgentLines(header = header, agents = rows, moreLine = moreLine)
}

/**
 * Título é a descrição; sem ela, o tipo; sem os dois, "Agente". O tipo só vai ao subtítulo
 * quando não virou título, para não repetir o mesmo texto.
 */
private fun hudRunningAgentRow(agent: SubagentSummary, language: AppLanguage): HudRunningAgentRow {
    val description = agent.description?.takeIf { text -> text.isNotBlank() }
    val type = agent.agentType?.takeIf { text -> text.isNotBlank() }
    val title = description ?: type ?: localized(language, "Agente", "Agent")
    val activeText = formatActiveTime(agent.activeMillis) + localized(language, " ativo", " active")
    val subtitleParts = listOfNotNull(type?.takeIf { text -> text != title }, activeText)
    return HudRunningAgentRow(
        title = title,
        state = localized(language, "executando", "running"),
        subtitle = subtitleParts.joinToString(" · ")
    )
}

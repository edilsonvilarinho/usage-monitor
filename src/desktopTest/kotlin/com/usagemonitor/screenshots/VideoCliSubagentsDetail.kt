package com.usagemonitor.screenshots

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.CliSessionSubagents
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.domain.usecase.CliSessionDetailResult
import com.usagemonitor.domain.usecase.ComputeCliSessionAnalyticsUseCase
import com.usagemonitor.presentation.viewmodel.CliSessionDetailUiState

// Tarefas e tipos de agente verossímeis, os mesmos na lista e no detalhe.
private val AGENT_TYPES = listOf("explorer", "backend-dev", "frontend-dev", "test-runner")
private val TASKS = listOf(
    "Mapear o módulo de cotas" to "Map the quota module",
    "Ajustar o endpoint de contas" to "Fix the accounts endpoint",
    "Rodar os testes do notch" to "Run the notch tests",
    "Revisar a tabela de preços" to "Review the pricing table",
    "Medir o índice de sessões" to "Measure the session index",
    "Corrigir o balão do buraco" to "Fix the black hole balloon",
    "Ler os logs do coletor" to "Read the collector logs",
    "Desenhar as luas do anel" to "Draw the ring moons",
    "Validar o paginador" to "Validate the pager",
    "Traduzir os rótulos" to "Translate the labels",
    "Conferir a cobertura" to "Check the coverage",
    "Gravar as demos de vídeo" to "Record the video demos"
)

/** Detalhe da sessão do topo com 12 subagentes: acima de 5 o pager aparece e a página padrão é 10 (#717). */
internal fun cliSubagentDetailUiState(language: AppLanguage): CliSessionDetailUiState.Success {
    val detail = ScreenshotFixtures.saturatedSessionDetail
    return CliSessionDetailUiState.Success(
        sessionId = detail.summary.sessionId,
        result = CliSessionDetailResult(
            detail = detail,
            analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
        ),
        subagents = twelveSubagents(language)
    )
}

internal fun twelveSubagents(language: AppLanguage): CliSessionSubagents {
    val pt = language == AppLanguage.PT
    val nowMillis = ScreenshotFixtures.NOW.toEpochMilliseconds()
    val agents = (1..12).map { index ->
        val active = index * 9_000L
        SubagentSummary(
            agentId = "s$index",
            description = TASKS[index - 1].let { (taskPt, taskEn) -> if (pt) taskPt else taskEn },
            agentType = AGENT_TYPES[index % AGENT_TYPES.size],
            model = "claude-sonnet",
            turnCount = index,
            totalTokens = ((index * 5) % 12 + 1) * 20_000L,
            costMicros = 0L,
            unpricedTurnCount = 0,
            maxContextTokens = (13 - index) * 2_000L,
            activeMillis = active,
            startMillis = nowMillis - active,
            endMillis = nowMillis,
            lastWriteMillis = nowMillis,
            state = if (index % 3 == 0) SubagentState.RUNNING else SubagentState.FINISHED
        )
    }
    return CliSessionSubagents(
        agents = agents,
        mainActiveMillis = 90_000L,
        agentsActiveMillis = agents.sumOf { it.activeMillis },
        wallMillis = 120_000L,
        runningCount = agents.count { it.state == SubagentState.RUNNING }
    )
}

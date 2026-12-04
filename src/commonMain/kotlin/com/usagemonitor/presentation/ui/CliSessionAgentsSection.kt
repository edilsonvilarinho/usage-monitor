package com.usagemonitor.presentation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.CliSessionSubagents
import com.usagemonitor.domain.entity.ModelContextWindowTable
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.presentation.CliSubagentSort
import com.usagemonitor.presentation.CliSubagentSortColumn
import com.usagemonitor.presentation.nextCliSubagentSort
import com.usagemonitor.presentation.sortCliSubagents
import com.usagemonitor.presentation.ui.components.AppSortableColumnHeaderLabel
import com.usagemonitor.presentation.ui.components.AppStatusIndicator
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.theme.AppSpacing
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Seção "Agentes" do detalhe: quatro cartões (Principal, Agentes, Parede, Agora),
 * a tabela por agente e o aviso de risco. `mainMaxContextTokens` é `null` quando não medido.
 */
@Composable
internal fun CliSessionAgentsSection(
    subagents: CliSessionSubagents,
    mainMaxContextTokens: Long?,
    language: AppLanguage,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    sort: CliSubagentSort? = null,
    onSortChange: (CliSubagentSort?) -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            AgentsCard(
                title = localized(language, "Principal", "Main"),
                value = if (mainMaxContextTokens == null) "—" else formatQuantity(mainMaxContextTokens),
                modifier = Modifier.weight(1f)
            )
            AgentsCard(
                title = localized(language, "Agentes (${subagents.agents.size})", "Agents (${subagents.agents.size})"),
                value = subagents.agents.size.toString(),
                modifier = Modifier.weight(1f)
            )
            AgentsCard(
                title = localized(language, "Parede", "Wall"),
                value = formatActiveTime(subagents.wallMillis),
                modifier = Modifier.weight(1f)
            )
            AgentsCard(
                title = localized(language, "Agora", "Now"),
                value = "${subagents.runningCount} ${CliSessionsLabels.subagentState(SubagentState.RUNNING, language)}",
                modifier = Modifier.weight(1f)
            )
        }

        AgentsTable(
            subagents = subagents,
            language = language,
            nowMillis = nowMillis,
            sort = sort,
            onSortChange = onSortChange
        )

        val risk = subagentRiskOf(subagents, mainMaxContextTokens, language)
        if (risk != null) {
            AppStatusIndicator(label = risk, tone = AppTone.WARNING)
        }
    }
}

@Composable
private fun AgentsCard(title: String, value: String, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AgentsTable(
    subagents: CliSessionSubagents,
    language: AppLanguage,
    nowMillis: Long,
    sort: CliSubagentSort?,
    onSortChange: (CliSubagentSort?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            CliSubagentSortColumn.entries.forEach { column ->
                AgentsHeaderCell(column = column, language = language, sort = sort, onSortChange = onSortChange)
            }
        }
        sortCliSubagents(subagents.agents, sort).forEach { agent ->
            AgentsTableRow(agent = agent, language = language, nowMillis = nowMillis)
        }
    }
}

@Composable
private fun AgentsTableRow(agent: SubagentSummary, language: AppLanguage, nowMillis: Long) {
    Row(
        modifier = Modifier.testTag(cliSubagentRowTag(agent.agentId)),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        AgentsCell(
            text = agent.description ?: agent.agentType ?: agent.agentId,
            modifier = Modifier.weight(1f)
        )
        AgentsCell(text = agent.agentType ?: "—", modifier = Modifier.weight(1f))
        AgentsCell(text = agent.model ?: "—", modifier = Modifier.weight(1f))
        AgentsCell(text = clockRangeOf(agent, language), modifier = Modifier.weight(1f))
        AgentsCell(text = formatActiveTime(agent.activeMillis), modifier = Modifier.weight(1f))
        AgentsCell(text = agent.turnCount.toString(), modifier = Modifier.weight(1f))
        AgentsCell(text = formatQuantity(agent.totalTokens), modifier = Modifier.weight(1f))
        AgentsCell(text = costTextOf(agent), modifier = Modifier.weight(1f))
        AgentsCell(text = formatQuantity(agent.maxContextTokens), modifier = Modifier.weight(1f))
        Column(modifier = Modifier.weight(1f)) {
            AppStatusIndicator(
                label = stateTextOf(agent, language, nowMillis),
                tone = subagentTone(agent.state)
            )
        }
    }
}

/** Cabeçalho ordenável: clique cicla maior primeiro, menor primeiro e sem ordem (regra em `nextCliSubagentSort`). */
@Composable
private fun RowScope.AgentsHeaderCell(
    column: CliSubagentSortColumn,
    language: AppLanguage,
    sort: CliSubagentSort?,
    onSortChange: (CliSubagentSort?) -> Unit
) {
    AppSortableColumnHeaderLabel(
        label = CliSubagentLabels.columnLabel(column, language),
        sortDescending = sort?.takeIf { it.column == column }?.descending,
        onClick = { onSortChange(nextCliSubagentSort(sort, column)) },
        descendingStateDescription = CliSessionsLabels.sortDescendingState(language),
        ascendingStateDescription = CliSessionsLabels.sortAscendingState(language),
        modifier = Modifier.weight(1f)
    )
}

@Composable
private fun AgentsCell(text: String, modifier: Modifier, header: Boolean = false) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Início–fim em BRT; agente em execução mostra "agora" no fim. */
private fun clockRangeOf(agent: SubagentSummary, language: AppLanguage): String {
    val start = formatClock(Instant.fromEpochMilliseconds(agent.startMillis))
    if (agent.state == SubagentState.RUNNING) {
        return "$start–${localized(language, "agora", "now")}"
    }
    return "$start–${formatClock(Instant.fromEpochMilliseconds(agent.endMillis))}"
}

/** Custo com `+` quando há turno sem tarifa: o valor é piso, não total. */
private fun costTextOf(agent: SubagentSummary): String {
    if (agent.unpricedTurnCount > 0) {
        return "${formatMicrosUsd(agent.costMicros)}+"
    }
    return formatMicrosUsd(agent.costMicros)
}

/** Parado diz há quantos minutos inteiros não há escrita; os outros estados ficam na palavra. */
private fun stateTextOf(agent: SubagentSummary, language: AppLanguage, nowMillis: Long): String {
    if (agent.state != SubagentState.STOPPED) {
        return CliSessionsLabels.subagentState(agent.state, language)
    }
    val idleMillis = (nowMillis - agent.lastWriteMillis).coerceAtLeast(0L)
    return CliSessionsLabels.subagentStopped(idleMinutes = idleMillis / 60_000L, language = language)
}

/**
 * Aviso de risco: contexto da principal acima de 200k ou todos os subagentes no mesmo
 * modelo `opus`. Sem motivo, devolve `null` e a linha não aparece.
 */
private fun subagentRiskOf(subagents: CliSessionSubagents, mainMaxContextTokens: Long?, language: AppLanguage): String? {
    val mainOverWindow = mainMaxContextTokens != null &&
        mainMaxContextTokens > ModelContextWindowTable.TWO_HUNDRED_THOUSAND_TOKENS
    val onlyModel = subagents.agents.map { agent -> agent.model }.distinct().singleOrNull()
    val allOpus = onlyModel != null && onlyModel.contains("opus", ignoreCase = true)

    val reasons = buildList {
        if (mainOverWindow) {
            add(localized(language, "contexto da principal acima de 200k", "main context above 200k"))
        }
        if (allOpus) {
            add(localized(language, "todos os agentes em Opus", "all agents on Opus"))
        }
    }
    if (reasons.isEmpty()) {
        return null
    }
    return localized(language, "Risco: ${reasons.joinToString("; ")}.", "Risk: ${reasons.joinToString("; ")}.")
}

package com.usagemonitor.presentation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.usagemonitor.presentation.ui.components.AppPager
import com.usagemonitor.presentation.ui.components.AppPagerTags
import com.usagemonitor.presentation.ui.components.AppSortableColumnHeaderLabel
import com.usagemonitor.presentation.ui.components.AppStatusIndicator
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.theme.AppSpacing
import kotlin.time.Clock
import kotlin.time.Instant

/** Menor tamanho de página da tabela de agentes; com esta quantidade ou menos não há paginador. */
internal const val CLI_SUBAGENT_SMALLEST_PAGE = 5

/** Tamanho inicial da página da tabela de agentes. */
internal const val CLI_SUBAGENT_DEFAULT_PAGE_SIZE = 10

/** Tamanhos oferecidos; `null` é "Tudo". */
internal val CLI_SUBAGENT_PAGE_SIZES: List<Int?> = listOf(CLI_SUBAGENT_SMALLEST_PAGE, 10, 50, 100, null)

internal const val CLI_SUBAGENTS_PAGE_SIZE_TAG_PREFIX = "cli-subagents-page-size-"
internal const val CLI_SUBAGENTS_PREVIOUS_PAGE_TAG = "cli-subagents-previous-page"
internal const val CLI_SUBAGENTS_NEXT_PAGE_TAG = "cli-subagents-next-page"
internal const val CLI_SUBAGENTS_PAGE_SUMMARY_TAG = "cli-subagents-page-summary"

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
    onSortChange: (CliSubagentSort?) -> Unit = {},
    pageIndex: Int = 0,
    pageSize: Int? = CLI_SUBAGENT_DEFAULT_PAGE_SIZE,
    onPageChange: (Int) -> Unit = {},
    onPageSizeChange: (Int?) -> Unit = {}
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
            onSortChange = onSortChange,
            pageIndex = pageIndex,
            pageSize = pageSize,
            onPageChange = onPageChange,
            onPageSizeChange = onPageSizeChange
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
    onSortChange: (CliSubagentSort?) -> Unit,
    pageIndex: Int,
    pageSize: Int?,
    onPageChange: (Int) -> Unit,
    onPageSizeChange: (Int?) -> Unit
) {
    val sorted = sortCliSubagents(subagents.agents, sort)
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.md)) {
            CliSubagentSortColumn.entries.forEach { column ->
                AgentsHeaderCell(column = column, language = language, sort = sort, onSortChange = onSortChange)
            }
        }
        agentsPage(sorted, pageIndex, pageSize).forEach { agent ->
            AgentsTableRow(agent = agent, language = language, nowMillis = nowMillis)
        }
        if (sorted.size > CLI_SUBAGENT_SMALLEST_PAGE) {
            AgentsPager(
                total = sorted.size,
                pageIndex = pageIndex,
                pageSize = pageSize,
                language = language,
                onPageChange = onPageChange,
                onPageSizeChange = onPageSizeChange
            )
        }
    }
}

/** Número de páginas; `null` é Tudo, uma página só. Lista vazia ainda tem uma página. */
private fun agentsPageCount(total: Int, pageSize: Int?): Int {
    val size = pageSize?.coerceAtLeast(1) ?: total.coerceAtLeast(1)
    return ((total + size - 1) / size).coerceAtLeast(1)
}

/** Fatia da página pedida, com índice grampeado ao intervalo válido. */
private fun agentsPage(agents: List<SubagentSummary>, pageIndex: Int, pageSize: Int?): List<SubagentSummary> {
    val size = pageSize?.coerceAtLeast(1) ?: agents.size.coerceAtLeast(1)
    val page = pageIndex.coerceIn(0, agentsPageCount(agents.size, pageSize) - 1)
    val start = (page * size).coerceAtMost(agents.size)
    return agents.subList(start, (start + size).coerceAtMost(agents.size))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgentsPager(
    total: Int,
    pageIndex: Int,
    pageSize: Int?,
    language: AppLanguage,
    onPageChange: (Int) -> Unit,
    onPageSizeChange: (Int?) -> Unit
) {
    val pageCount = agentsPageCount(total, pageSize)
    val page = pageIndex.coerceIn(0, pageCount - 1)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        AppPager(
            summary = localized(language, "Página ${page + 1} de $pageCount · $total agentes", "Page ${page + 1} of $pageCount · $total agents"),
            canPrevious = page > 0,
            canNext = page < pageCount - 1,
            previousLabel = localized(language, "Anterior", "Previous"),
            nextLabel = localized(language, "Próxima", "Next"),
            onPrevious = { onPageChange(page - 1) },
            onNext = { onPageChange(page + 1) },
            pageSizeLabel = localized(language, "Por página", "Per page"),
            pageSizes = CLI_SUBAGENT_PAGE_SIZES,
            pageSize = pageSize,
            onPageSizeChange = onPageSizeChange,
            tags = AppPagerTags(
                summary = CLI_SUBAGENTS_PAGE_SUMMARY_TAG,
                previous = CLI_SUBAGENTS_PREVIOUS_PAGE_TAG,
                next = CLI_SUBAGENTS_NEXT_PAGE_TAG,
                pageSizePrefix = CLI_SUBAGENTS_PAGE_SIZE_TAG_PREFIX
            ),
            allLabel = localized(language, "Tudo", "All")
        )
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

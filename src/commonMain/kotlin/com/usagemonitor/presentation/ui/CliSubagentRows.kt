package com.usagemonitor.presentation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.CliSessionSubagents
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.presentation.ui.components.AppCellValue
import com.usagemonitor.presentation.ui.components.AppDataRow
import com.usagemonitor.presentation.ui.components.AppStatusIndicator
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.theme.AppSpacing
import kotlin.time.Clock

/** Prefixo da âncora de cada linha de subagente. */
const val CLI_SUBAGENT_ROW_TAG_PREFIX = "cliSubagentRow:"

fun cliSubagentRowTag(agentId: String): String = "$CLI_SUBAGENT_ROW_TAG_PREFIX$agentId"

/**
 * Linhas filhas de uma sessão expandida, na mesma grade de colunas da linha pai.
 * O estado é ponto **e** palavra; cor sozinha não informa.
 */
@Composable
internal fun CliSubagentRows(
    subagents: CliSessionSubagents,
    language: AppLanguage,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds()
) {
    subagents.agents.forEach { agent ->
        CliSubagentRow(agent = agent, language = language, nowMillis = nowMillis)
    }
}

@Composable
private fun CliSubagentRow(
    agent: SubagentSummary,
    language: AppLanguage,
    nowMillis: Long
) {
    AppDataRow(
        modifier = Modifier.testTag(cliSubagentRowTag(agent.agentId)),
        onClick = null
    ) {
        Spacer(modifier = Modifier.width(AppSpacing.lg))

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.width(SESSION_COLUMN_ID)) {
                // Descrição · tipo; sem descrição, o tipo ou o id dizem quem é.
                Text(
                    text = subagentTitle(agent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AppStatusIndicator(
                    label = subagentStateLabel(agent, language, nowMillis),
                    tone = subagentTone(agent.state)
                )
            }

            AppCellValue(
                value = agent.model ?: "—",
                modifier = Modifier.width(SESSION_COLUMN_PROJECT)
            )

            // Colunas da sessão sem dado por agente ficam vazias, e não com "—":
            // o agente não tem essa medida, e um travessão a afirmaria.
            Spacer(modifier = Modifier.width(SESSION_COLUMN_AGENTS))

            AppCellValue(
                value = formatQuantity(agent.totalTokens),
                modifier = Modifier.width(SESSION_COLUMN_TOKENS)
            )

            Spacer(modifier = Modifier.width(SESSION_COLUMN_CACHE))

            AppCellValue(
                value = if (agent.unpricedTurnCount > 0) {
                    "${formatMicrosUsd(agent.costMicros)}+"
                } else {
                    formatMicrosUsd(agent.costMicros)
                },
                modifier = Modifier.width(SESSION_COLUMN_COST)
            )

            AppCellValue(
                value = formatActiveTime(agent.activeMillis),
                modifier = Modifier.width(SESSION_COLUMN_ACTIVE_TIME)
            )

            Spacer(modifier = Modifier.width(SESSION_COLUMN_THROUGHPUT))
        }
    }
}

/** "Explorar código · Explore"; sem um dos dois, o que existe sozinho. */
private fun subagentTitle(agent: SubagentSummary): String {
    val description = agent.description ?: agent.agentType ?: agent.agentId
    val agentType = agent.agentType ?: return description
    if (agent.description == null) {
        return agentType
    }
    return "$description · $agentType"
}

/** Parado diz há quanto tempo não há escrita; os outros estados ficam na palavra. */
private fun subagentStateLabel(agent: SubagentSummary, language: AppLanguage, nowMillis: Long): String {
    if (agent.state != SubagentState.STOPPED) {
        return CliSessionsLabels.subagentState(agent.state, language)
    }
    val idleMillis = (nowMillis - agent.lastWriteMillis).coerceAtLeast(0L)
    return CliSessionsLabels.subagentStopped(idleMinutes = idleMillis / MILLIS_PER_MINUTE, language = language)
}

private const val MILLIS_PER_MINUTE = 60_000L

/** Concluído e executando são o bom estado; parado é o que pede olhar. */
internal fun subagentTone(state: SubagentState): AppTone {
    return when (state) {
        SubagentState.RUNNING -> AppTone.OK
        SubagentState.FINISHED -> AppTone.OK
        SubagentState.STOPPED -> AppTone.WARNING
    }
}

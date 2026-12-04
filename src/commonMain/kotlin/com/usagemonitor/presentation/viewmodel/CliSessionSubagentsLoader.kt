package com.usagemonitor.presentation.viewmodel

import com.usagemonitor.domain.entity.ACTIVE_SESSION_WINDOW_MILLIS
import com.usagemonitor.domain.entity.CliSessionSubagents
import com.usagemonitor.domain.entity.CliSessionSummary
import com.usagemonitor.domain.usecase.GetCliSessionSubagentsUseCase

/**
 * Subagentes de sessões ativas (até 5 min) ou expandidas, com `subagentCount > 0`.
 * Falha de leitura **mantém** a entrada anterior; ordem por `sessionId`.
 */
internal class CliSessionSubagentsLoader(private val useCase: GetCliSessionSubagentsUseCase?) {

    suspend fun load(
        sessions: List<CliSessionSummary>,
        expanded: Set<String>,
        nowMillis: Long,
        previous: Map<String, CliSessionSubagents>
    ): Map<String, CliSessionSubagents> {
        val reader = useCase ?: return emptyMap()
        val wanted = sessions
            .filter { session -> session.subagentCount > 0 }
            .filter { session ->
                session.sessionId in expanded ||
                    nowMillis - session.lastTs.toEpochMilliseconds() <= ACTIVE_SESSION_WINDOW_MILLIS
            }
            .map { session -> session.sessionId }
            .sorted()
        val loaded = LinkedHashMap<String, CliSessionSubagents>()
        wanted.forEach { sessionId ->
            val value = reader(sessionId).getOrNull() ?: previous[sessionId]
            if (value != null) {
                loaded[sessionId] = value
            }
        }
        return loaded
    }
}

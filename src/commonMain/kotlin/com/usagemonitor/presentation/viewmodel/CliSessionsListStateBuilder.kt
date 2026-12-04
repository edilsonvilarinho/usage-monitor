package com.usagemonitor.presentation.viewmodel

import com.usagemonitor.domain.entity.CliQuotaWindows
import com.usagemonitor.domain.entity.CliSessionRange
import com.usagemonitor.domain.usecase.CliSessionListResult
import com.usagemonitor.domain.usecase.GetCliSessionsUseCase
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Monta o estado publicado da lista de sessões CLI. Fica fora do view model para
 * que a leitura prévia e a sincronizada usem a mesma regra de preservação.
 */
internal class CliSessionsListStateBuilder(
    private val getCliSessions: GetCliSessionsUseCase,
    private val clock: Clock,
    private val subagentsLoader: CliSessionSubagentsLoader
) {
    /**
     * Primeira carga: publica o índice já gravado, sem sincronizar. Lista vazia ou
     * falha não publica nada, e a tela segue em `Loading` até a sincronização.
     */
    suspend fun storedState(
        profileId: String?,
        range: CliSessionRange,
        windows: CliQuotaWindows,
        profileLabel: String?,
        stalledSessions: Map<String, Long>
    ): CliSessionsUiState.Success? {
        val stored = getCliSessions(
            profileId = profileId,
            range = range,
            windows = windows,
            syncFirst = false
        ).getOrNull()
        if (stored == null || stored.sessions.isEmpty()) {
            return null
        }
        return build(
            range = range,
            profileLabel = profileLabel,
            result = stored,
            current = null,
            stalledSessions = stalledSessions,
            isRefreshing = true,
            loadSubagents = false
        )
    }

    /** Monta o estado da lista a partir de uma leitura; [current] preserva o que a tela já tinha. */
    suspend fun build(
        range: CliSessionRange,
        profileLabel: String?,
        result: CliSessionListResult,
        current: CliSessionsUiState.Success?,
        stalledSessions: Map<String, Long>,
        isRefreshing: Boolean,
        loadSubagents: Boolean
    ): CliSessionsUiState.Success {
        val contentChanged = current == null ||
            current.sessions != result.sessions ||
            current.indexWarning != result.indexError?.message ||
            current.stalledSessions != stalledSessions

        // Na leitura prévia não há subagentes: eles saem da sincronização, sem ler duas vezes.
        val subagentsBySession = if (loadSubagents) {
            subagentsLoader.load(
                sessions = result.sessions,
                expanded = current?.expandedSessionIds.orEmpty(),
                nowMillis = clock.now().toEpochMilliseconds(),
                previous = current?.subagentsBySession.orEmpty()
            )
        } else {
            emptyMap()
        }
        return CliSessionsUiState.Success(
            sessions = result.sessions,
            range = range,
            rangeStartsAt = result.window.cutoffMillis?.let(Instant::fromEpochMilliseconds),
            rangeEndsAt = result.window.endsAt,
            rangeAnchored = result.window.isAnchored,
            profileLabel = profileLabel,
            indexWarning = result.indexError?.message,
            // O detalhe é sempre a sessão inteira, então o recorte da lista
            // não se aplica a ele: arrancá-lo da tela porque a sessão saiu
            // da janela seria arrancar o usuário do que ele está lendo.
            detail = current?.detail,
            // Carimbo só anda quando o conteúdo muda. Marcar cada tique
            // quebraria a igualdade do estado e recomporia a tela à toa.
            lastChangedAt = if (contentChanged) clock.now() else current?.lastChangedAt,
            // Estado da UI, não do índice: sem carregá-lo daqui os blocos
            // recolhíveis se fechariam sozinhos a cada tique do laço ao vivo.
            advancedExpanded = current?.advancedExpanded ?: false,
            glossaryExpanded = current?.glossaryExpanded ?: false,
            // Mesma razão: sem carregar a aba e o resumo daqui, a tela
            // voltaria para a lista sozinha a cada tique.
            view = current?.view ?: CliSessionsView.SESSIONS,
            breakdown = current?.breakdown,
            breakdownError = current?.breakdownError,
            exportOutcome = current?.exportOutcome,
            budget = current?.budget,
            accountCredits = current?.accountCredits,
            isRefreshing = isRefreshing,
            stalledSessions = stalledSessions,
            expandedSessionIds = current?.expandedSessionIds.orEmpty(),
            subagentsBySession = subagentsBySession
        )
    }
}

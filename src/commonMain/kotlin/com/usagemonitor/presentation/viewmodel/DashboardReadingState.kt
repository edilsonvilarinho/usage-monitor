package com.usagemonitor.presentation.viewmodel

import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.UsageTargetKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Geração de leitura por fonte: a troca de chave incrementa, e a coleta só aplica o resultado
 * se a geração capturada antes da rede continua igual. Lida e escrita sob o `stateMutex`.
 */
internal class SourceReadingGenerations {
    private val generations = mutableMapOf<ApiSource, Long>()

    fun of(source: ApiSource): Long = generations[source] ?: 0L

    fun bump(source: ApiSource) {
        generations[source] = of(source) + 1L
    }
}

/** Marca ou desmarca alvos em coleta e recalcula as fontes em coleta a partir deles. */
internal fun markRefreshingTargets(
    refreshingTargets: MutableStateFlow<Set<UsageTargetKey>>,
    refreshingSources: MutableStateFlow<Set<ApiSource>>,
    targets: Set<UsageTargetKey>,
    refreshing: Boolean
) {
    refreshingTargets.update { current ->
        if (refreshing) {
            current + targets
        } else {
            current - targets
        }
    }
    refreshingSources.value = refreshingTargets.value.mapTo(linkedSetOf()) { target -> target.source }
}

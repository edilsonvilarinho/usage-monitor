package com.usagemonitor.presentation.viewmodel

import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.DeepSeekQuotaLabels
import com.usagemonitor.domain.entity.UsageUnit

/**
 * Moeda do saldo DeepSeek que o card mostra, para a Configuração legendar a escolha.
 *
 * Devolve `null` quando não há leitura bem-sucedida com o saldo DeepSeek: não é
 * possível afirmar moeda sem dado.
 */
internal fun deepSeekShownCurrency(state: UiState): String? {
    if (state !is UiState.Success) return null
    val deepSeek = state.data.firstOrNull { it.source == ApiSource.DEEPSEEK } ?: return null
    return deepSeek.quotas
        .firstOrNull { it.label == DeepSeekQuotaLabels.BALANCE && it.unit == UsageUnit.CURRENCY_USD }
        ?.currencyCode
}

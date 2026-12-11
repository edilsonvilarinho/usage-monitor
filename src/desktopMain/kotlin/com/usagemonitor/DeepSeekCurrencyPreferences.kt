package com.usagemonitor

import com.russhwolf.settings.PreferencesSettings
import com.usagemonitor.domain.entity.DeepSeekBalanceCurrency

internal const val DEEPSEEK_BALANCE_CURRENCY_KEY = "deepSeekBalanceCurrency"

// Valor ausente ou desconhecido cai na regra automática: preferência gravada por versão futura não quebra a leitura.
internal fun readPersistedDeepSeekBalanceCurrency(settings: PreferencesSettings): DeepSeekBalanceCurrency {
    val stored = settings.getString(DEEPSEEK_BALANCE_CURRENCY_KEY, DeepSeekBalanceCurrency.AUTOMATIC.name)
    return DeepSeekBalanceCurrency.entries.firstOrNull { it.name == stored } ?: DeepSeekBalanceCurrency.AUTOMATIC
}

internal fun persistDeepSeekBalanceCurrency(settings: PreferencesSettings, currency: DeepSeekBalanceCurrency) {
    settings.putString(DEEPSEEK_BALANCE_CURRENCY_KEY, currency.name)
}

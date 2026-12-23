package com.usagemonitor.domain.entity

/**
 * Grupo de uma cota (modelo, franquia ou conta) para os títulos de card, balão e histórico.
 * É o único lugar que lista os donos dos rótulos de grupo: um novo dono entra aqui.
 */
fun quotaGroupOf(label: String): String? =
    AntigravityQuotaLabels.groupOf(label) ?: CursorQuotaLabels.groupOf(label)
        ?: CodexQuotaLabels.groupOf(label) ?: AnthropicQuotaLabels.groupOf(label)

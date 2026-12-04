package com.usagemonitor.presentation.ui

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.presentation.CliSubagentSortColumn

/** Rótulos do cabeçalho da tabela de agentes do detalhe da sessão CLI. */
internal object CliSubagentLabels {

    /** Texto da coluna no idioma do app; a ordem dos casos segue a ordem das colunas da tabela. */
    fun columnLabel(column: CliSubagentSortColumn, language: AppLanguage): String {
        return when (column) {
            CliSubagentSortColumn.AGENT -> localized(language, "Agente", "Agent")
            CliSubagentSortColumn.TYPE -> localized(language, "Tipo", "Type")
            CliSubagentSortColumn.MODEL -> localized(language, "Modelo", "Model")
            CliSubagentSortColumn.START_END -> localized(language, "Início–fim", "Start–end")
            CliSubagentSortColumn.TIME -> localized(language, "Tempo", "Time")
            CliSubagentSortColumn.TURNS -> localized(language, "Turnos", "Turns")
            CliSubagentSortColumn.TOKENS -> localized(language, "Tokens", "Tokens")
            CliSubagentSortColumn.COST -> localized(language, "Custo", "Cost")
            CliSubagentSortColumn.MAX_CONTEXT -> localized(language, "Contexto máx.", "Max context")
            CliSubagentSortColumn.STATE -> localized(language, "Estado", "State")
        }
    }
}

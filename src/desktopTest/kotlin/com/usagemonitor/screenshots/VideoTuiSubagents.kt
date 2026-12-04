package com.usagemonitor.screenshots

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.presentation.terminal.TerminalPalette
import com.usagemonitor.presentation.terminal.TerminalProfile
import com.usagemonitor.presentation.terminal.TuiLabels
import com.usagemonitor.presentation.terminal.TuiScreen
import com.usagemonitor.presentation.terminal.TuiSize
import com.usagemonitor.presentation.terminal.TuiState
import com.usagemonitor.presentation.terminal.TuiSubagent
import com.usagemonitor.presentation.terminal.TuiTab

private const val TUI_ID = "video-tui-subagents"
private const val TUI_COLUMNS = 106
private const val TUI_ROWS = 26

/**
 * Aba de sessões do modo terminal com a árvore de subagentes da sessão selecionada (#710/#714).
 * Cada quadro sai do `TuiScreen` real, com a 1ª sessão selecionada.
 */
internal fun recordTuiSubagents(options: HelpMediaOptions) {
    val size = TuiSize(TUI_COLUMNS, TUI_ROWS)
    val profile = TerminalProfile(TerminalPalette.TRUECOLOR_DARK, unicode = true)
    val labels = TuiLabels(options.language)
    val renderer = TerminalFrameRenderer(TUI_COLUMNS, TUI_ROWS)
    val base = TerminalMediaFixtures(options.language).data()
    val sessions = base.sessions ?: error("fixture de sessões ausente")
    // Subagente é do Claude Code: a árvore fica na 1ª sessão (claude-opus), selecionada do início ao fim, com AG coerente.
    val agents = syntheticSubagents(options.language)
    val top = sessions.sessions.first().copy(subagentCount = agents.size, agentsActiveMillis = agents.sumOf { it.activeMillis })
    val data = base.copy(sessions = sessions.copy(sessions = listOf(top) + sessions.sessions.drop(1), subagents = agents))
    val frames = mutableListOf<GifFrame>()
    val state = TuiState(tab = TuiTab.SESSIONS)
    fun show(millis: Int) {
        frames += GifFrame(renderer.render(TuiScreen.render(state, data, size, labels, profile)), millis)
    }
    show(VideoDemoPace.INTRO_HOLD.toInt())
    show(VideoDemoPace.STEP_HOLD.toInt())
    show(VideoDemoPace.STEP_HOLD.toInt())
    show(VideoDemoPace.OUTRO_HOLD.toInt())
    FrameSequenceWriter.write(options.framesDir(TUI_ID), frames)
}

/** Três subagentes sintéticos da sessão de maior uso, com os tipos do briefing (#717). */
private fun syntheticSubagents(language: AppLanguage): List<TuiSubagent> {
    val pt = language == AppLanguage.PT
    val state = SubagentState.entries.first()
    return listOf(
        TuiSubagent(if (pt) "mapear o parser de sessões" else "map the session parser", "explorer", state, 74_000L, 180_000L),
        TuiSubagent(if (pt) "ajustar a rota de ingest" else "adjust the ingest route", "backend-dev", state, 52_000L, 120_000L),
        TuiSubagent(if (pt) "rodar a suíte do time" else "run the team suite", "test-runner", state, 31_000L, 60_000L)
    )
}

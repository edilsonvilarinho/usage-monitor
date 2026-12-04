package com.usagemonitor.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.CliSessionSubagents
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.presentation.ui.CliSessionsContent
import com.usagemonitor.presentation.ui.theme.AppMotionPolicy
import com.usagemonitor.presentation.ui.theme.LocalAppMotionPolicy

/** Demo da janela de sessões CLI com a árvore de subagentes (#717). Id é o nome da pasta de quadros. */
private const val CLI_SUBAGENTS_ID = "video-cli-subagents"

/** Escala 4x, a mesma da demo de sessões do Codex (`recordCodexSessions`), para o texto ficar legível. */
private const val CLI_DEMO_SCALE = 4

internal val CLI_MARGIN_DP = VideoDemoPace.SCENE_MARGIN_DP
internal val CLI_SCENE_WIDTH_DP = 1_000 + 2 * CLI_MARGIN_DP
internal val CLI_SCENE_HEIGHT_DP = 760 + 2 * CLI_MARGIN_DP

// Alvos em dp da cena, medidos nos quadros gravados a 4× (px / 4): a passada de semântica do ui-test
// mede outra métrica de fonte e errava de 19 a 50 dp para baixo, e o clique não acertava.
private val CLI_EXPANDER = Offset(84f, 304.75f) // ">" da 7c4a1f92 em 082.png (336, 1219) px
private val CLI_TOKENS_HEADER = Offset(665f, 302.25f) // "Tokens" do detalhe em 101.png (2660, 1209) px
private val CLI_PAGE_SIZE_50 = Offset(564.5f, 584.75f) // "50" do paginador em 101.png (2258, 2339) px

/**
 * Lista de sessões com a sessão do topo marcada com os subagentes sintéticos. As fixtures trazem
 * `subagentCount = 0`; sem ele a coluna Agentes mostra travessão e a linha não expande.
 */
internal fun cliSubagentListState(language: AppLanguage) =
    sessionsState()
        .copy(
            sessions = cliSubagentSessions(language),
            subagentsBySession = mapOf(cliSubagentTopId() to twelveSubagents(language))
        )

private fun cliSubagentTopId(): String = ScreenshotFixtures.cliSessions.first().sessionId

private fun cliSubagentSessions(language: AppLanguage) =
    ScreenshotFixtures.cliSessions.map { session ->
        if (session.sessionId == cliSubagentTopId()) {
            val subagents = twelveSubagents(language)
            session.copy(subagentCount = subagents.agents.size, agentsActiveTimeMillis = subagents.agentsActiveMillis)
        } else {
            session
        }
    }

/**
 * Expande a sessão do topo com subagentes sintéticos, abre o detalhe com 12 subagentes, clica no
 * cabeçalho TOKENS (a ordem muda) e troca a página para 50. Os alvos do detalhe vêm da medição
 * por semântica, nunca de coordenada chutada.
 */
internal fun recordCliSubagents(options: HelpMediaOptions) {
    val state = DemoState(CLI_SCENE_HEIGHT_DP.dp)
    var uiState by mutableStateOf(cliSubagentListState(options.language))
    recordMedia(options, CLI_SUBAGENTS_ID, state, { recorder ->
        recorder.setContent {
            CompositionLocalProvider(LocalAppMotionPolicy provides AppMotionPolicy.Live) {
                DemoScene(state) {
                    Box(Modifier.fillMaxSize().padding(CLI_MARGIN_DP.dp)) {
                        CliSessionsContent(
                            state = uiState,
                            language = options.language,
                            onSelectRange = {},
                            onOpenSession = {},
                            onCloseDetail = {},
                            onToggleSessionExpanded = { id ->
                                val current = uiState.expandedSessionIds
                                uiState = uiState.copy(expandedSessionIds = if (id in current) current - id else current + id)
                            }
                        )
                    }
                }
            }
        }
        recorder.hold(VideoDemoPace.INTRO_HOLD)
        clickMeasuredTarget(recorder, state, CLI_EXPANDER)
        recorder.hold(VideoDemoPace.STEP_HOLD)
        uiState = uiState.copy(detail = cliSubagentDetailUiState(options.language))
        recorder.animate(VideoDemoPace.MIN_ANIMATION) {}
        recorder.hold(VideoDemoPace.STEP_HOLD)
        clickMeasuredTarget(recorder, state, CLI_TOKENS_HEADER)
        recorder.hold(VideoDemoPace.STEP_HOLD)
        clickMeasuredTarget(recorder, state, CLI_PAGE_SIZE_50)
        recorder.hold(VideoDemoPace.OUTRO_HOLD)
    }, CLI_SCENE_WIDTH_DP, CLI_SCENE_HEIGHT_DP, CLI_DEMO_SCALE)
}

/** Leva o cursor ao alvo medido em dp, espera, clica e deixa a animação assentar. */
private fun clickMeasuredTarget(recorder: SceneRecorder, state: DemoState, target: Offset) {
    recorder.moveCursor(state.cursor, target.x.dp, target.y.dp, VideoDemoPace.CURSOR_TRAVEL)
    // O ponteiro real entra no alvo antes do clique, como em recordHudMinimize: só o Press não aciona o clickable.
    recorder.moveMouse(target.x, target.y)
    recorder.hold(VideoDemoPace.DWELL_BEFORE_CLICK)
    recorder.click(state.cursor) { recorder.clickMouse(target.x, target.y) }
    recorder.animate(VideoDemoPace.MIN_ANIMATION) {}
}


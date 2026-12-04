package com.usagemonitor.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.usagemonitor.HUD_BALLOON_PADDING
import com.usagemonitor.HudEdge
import com.usagemonitor.hudBlackHoleAccountBalloonHeight
import com.usagemonitor.hudBlackHoleListHeight
import com.usagemonitor.hudNotchSizes
import com.usagemonitor.presentation.ui.HudMinimizeProgress
import com.usagemonitor.presentation.ui.HudNotch
import com.usagemonitor.presentation.ui.theme.AppMotionPolicy
import com.usagemonitor.presentation.ui.theme.LocalAppMotionPolicy
import java.awt.image.BufferedImage
import kotlin.math.ceil

private const val AGENT_MINIMIZE_ID = "video-hud-agents-minimized"

// Botão "—" (Minimizar) da conta 0, em dp da cena com margem de 48 dp (medido).
private const val AGENT_MINIMIZE_X = 275f
private const val AGENT_MINIMIZE_Y = 471f

// Linha da conta 0 na lista "N minimizadas", em dp da cena: topo do balão ~138 dp (quadro 061, 4x) + padding 12 + cabeçalho 24 + metade da linha 14.
private const val AGENT_HOLE_ROW_X = 511f
private const val AGENT_HOLE_ROW_Y = 188f

// O ponteiro nasce perto do anel da primeira conta, não no canto da cena.
private const val AGENT_CURSOR_X = 199f
private const val AGENT_CURSOR_Y = 114f

/**
 * Notch com agentes: "Minimizar" põe a conta 0 (2 agentes) no buraco, a lista "N minimizadas" abre,
 * o cursor clica na linha da conta e o balão da conta abre com "Sessões CLI · 2 agentes em paralelo".
 */
internal fun recordHudAgentsMinimized(options: HelpMediaOptions) {
    val initial = videoHudAccountsWithAgents(options.language, 2)
    val target = initial.first().targetKey
    val full = hudNotchSizes(accounts = initial, edge = HudEdge.TOP, fallbackLabel = "Carregando", hasUpdateIndicator = false)
    val minimizedFirst = initial.mapIndexed { index, account -> if (index == 0) account.copy(minimized = true) else account }
    // A altura do balão do buraco segue o conteúdo: a lista (cabeçalho + linhas) e depois a conta com os agentes.
    val listSizes = full.copy(balloon = DpSize(full.balloon.width, hudBlackHoleListHeight(1) + HUD_BALLOON_PADDING * 2))
    val accountSizes = full.copy(balloon = DpSize(full.balloon.width, hudBlackHoleAccountBalloonHeight(minimizedFirst.first(), full.balloon.height)))
    val sceneWidth = ceil(full.expanded.width.value).toInt() + 2 * AGENT_MARGIN_DP
    val sceneHeight = ceil(full.expanded.height.value).toInt() + 2 * AGENT_MARGIN_DP
    val state = DemoState(sceneHeight.dp)
    var accounts by mutableStateOf(initial)
    var sizes by mutableStateOf(full)
    var progress by mutableStateOf(HudMinimizeProgress(emptyMap(), moving = false))
    // O balão inicial só vale na criação do notch: trocar a chave o recria já com a lista do buraco aberta.
    var balloonIndex by mutableStateOf(0)
    recordMedia(options, AGENT_MINIMIZE_ID, state, { recorder ->
        recorder.setContent {
            CompositionLocalProvider(LocalAppMotionPolicy provides AppMotionPolicy.Live) {
                DemoScene(state) {
                    Box(Modifier.fillMaxSize().padding(AGENT_MARGIN_DP.dp), contentAlignment = Alignment.TopCenter) {
                        key(balloonIndex) {
                            HudNotch(
                                accounts = accounts,
                                edge = HudEdge.TOP,
                                sizes = sizes,
                                fallbackLabel = "Carregando",
                                expanded = true,
                                language = options.language,
                                initialBalloonIndex = balloonIndex,
                                minimize = progress,
                                accountActions = { account -> VideoHudAgentBalloonActions(account, options) {} }
                            )
                        }
                    }
                }
            }
        }
        state.cursor.pose = state.cursor.pose.copy(x = AGENT_CURSOR_X.dp, y = AGENT_CURSOR_Y.dp, visible = true)
        recorder.hold(VideoDemoPace.INTRO_HOLD)
        recorder.moveCursor(state.cursor, AGENT_MINIMIZE_X.dp, AGENT_MINIMIZE_Y.dp, VideoDemoPace.CURSOR_TRAVEL)
        recorder.hold(VideoDemoPace.DWELL_BEFORE_CLICK)
        recorder.click(state.cursor) { }
        // O voo da conta até o buraco: no mínimo 1,6 s de quadros intermediários.
        recorder.animate(VideoDemoPace.MIN_ANIMATION) { fraction ->
            progress = HudMinimizeProgress(mapOf(target to fraction), moving = fraction < 1f)
        }
        accounts = minimizedFirst
        progress = HudMinimizeProgress(mapOf(target to 1f), moving = false)
        // Parada com a conta no buraco: o glifo minimizado (lua e número) precisa aparecer antes da lista.
        recorder.hold(VideoDemoPace.STEP_HOLD)
        // Lista do buraco: a altura troca antes do índice sentinela (quantidade de contas), como no modelo.
        sizes = listSizes
        balloonIndex = accounts.size
        recorder.animate(VideoDemoPace.MIN_ANIMATION) {}
        recorder.hold(VideoDemoPace.STEP_HOLD)
        // Clique na linha da conta: o balão da conta abre no mesmo instante em que a altura troca.
        recorder.moveCursor(state.cursor, AGENT_HOLE_ROW_X.dp, AGENT_HOLE_ROW_Y.dp, VideoDemoPace.CURSOR_TRAVEL)
        recorder.moveMouse(AGENT_HOLE_ROW_X, AGENT_HOLE_ROW_Y)
        recorder.hold(VideoDemoPace.DWELL_BEFORE_CLICK)
        recorder.click(state.cursor) {
            recorder.clickMouse(AGENT_HOLE_ROW_X, AGENT_HOLE_ROW_Y)
            sizes = accountSizes
        }
        recorder.animate(VideoDemoPace.MIN_ANIMATION) {}
        recorder.hold(VideoDemoPace.STEP_HOLD)
        recorder.hold(VideoDemoPace.OUTRO_HOLD)
    }, sceneWidth, sceneHeight, AGENT_VIDEO_SCALE, transparent = true)
}

/** Quadro inicial da minimizada: notch com o balão da conta 0 aberto, sem o voo nem o roteiro. */
internal fun firstFrameHudAgentsMinimized(options: HelpMediaOptions): BufferedImage {
    val initial = videoHudAccountsWithAgents(options.language, 2)
    val full = hudNotchSizes(accounts = initial, edge = HudEdge.TOP, fallbackLabel = "Carregando", hasUpdateIndicator = false)
    val sceneWidth = ceil(full.expanded.width.value).toInt() + 2 * AGENT_MARGIN_DP
    val sceneHeight = ceil(full.expanded.height.value).toInt() + 2 * AGENT_MARGIN_DP
    return recordAgentFirstFrame(sceneWidth, sceneHeight) {
        Box(Modifier.fillMaxSize().padding(AGENT_MARGIN_DP.dp), contentAlignment = Alignment.TopCenter) {
            HudNotch(
                accounts = initial,
                edge = HudEdge.TOP,
                sizes = full,
                fallbackLabel = "Carregando",
                expanded = true,
                language = options.language,
                initialBalloonIndex = 0,
                minimize = HudMinimizeProgress(emptyMap(), moving = false),
                accountActions = { account -> VideoHudAgentBalloonActions(account, options) {} }
            )
        }
    }
}

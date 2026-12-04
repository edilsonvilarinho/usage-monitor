package com.usagemonitor.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.usagemonitor.HUD_BALLOON_ACTIONS
import com.usagemonitor.HudEdge
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.hudNotchSizes
import com.usagemonitor.presentation.ui.HudAccount
import com.usagemonitor.presentation.ui.HudMinimizeButton
import com.usagemonitor.presentation.ui.HudNotch
import com.usagemonitor.presentation.ui.components.CardActionButton
import com.usagemonitor.presentation.ui.components.CardIconActionButton
import com.usagemonitor.presentation.ui.components.RefreshGlyph
import com.usagemonitor.presentation.ui.components.cardActionsFor
import com.usagemonitor.presentation.ui.localized
import com.usagemonitor.presentation.ui.theme.AppMotionPolicy
import com.usagemonitor.presentation.ui.theme.LocalAppMotionPolicy
import java.awt.image.BufferedImage
import kotlin.math.ceil

/** Margem e escala das demos de agentes: as mesmas das demos da HUD (`VideoHudDemos.kt`). */
internal const val AGENT_MARGIN_DP = VideoDemoPace.SCENE_MARGIN_DP
internal const val AGENT_VIDEO_SCALE = 4

/** Agentes sintéticos em execução, com tipo e descrição fixos. */
internal fun videoHudRunningAgents(language: AppLanguage, count: Int): List<SubagentSummary> {
    val types = listOf("explorer", "backend-dev", "test-runner")
    val descriptions = listOf(
        localized(language, "Mapear o módulo de cotas", "Map the quota module"),
        localized(language, "Ajustar o endpoint de contas", "Adjust the accounts endpoint"),
        localized(language, "Rodar os testes do notch", "Run the notch tests")
    )
    return (0 until count).map { index ->
        SubagentSummary(
            agentId = "agent-$index",
            description = descriptions[index],
            agentType = types[index],
            model = null,
            turnCount = 4 + index,
            totalTokens = 12_000L + index * 3_000L,
            costMicros = 0L,
            unpricedTurnCount = 0,
            maxContextTokens = 40_000L,
            activeMillis = 60_000L,
            startMillis = 0L,
            endMillis = 0L,
            lastWriteMillis = 0L,
            state = SubagentState.RUNNING
        )
    }
}

/** Contas sintéticas; só a primeira recebe [agentCount] agentes em execução. */
internal fun videoHudAccountsWithAgents(language: AppLanguage, agentCount: Int): List<HudAccount> =
    ScreenshotFixtures.hudAccountsIn(language).mapIndexed { index, account ->
        if (index == 0) account.copy(runningAgents = videoHudRunningAgents(language, agentCount)) else account
    }

/** Botões do balão como o host os monta: ações do card, Minimizar/Restaurar e Atualizar. */
@Composable
internal fun VideoHudAgentBalloonActions(account: HudAccount, options: HelpMediaOptions, onToggleMinimize: (UsageTargetKey) -> Unit) {
    cardActionsFor(account.targetKey, setOf("padrao")).forEach { action ->
        CardActionButton(action, options.language, HUD_BALLOON_ACTIONS, 16.dp, onClick = {})
    }
    HudMinimizeButton(
        targetKey = account.targetKey,
        minimized = account.minimized,
        language = options.language,
        buttonSize = HUD_BALLOON_ACTIONS,
        onToggle = onToggleMinimize
    )
    CardIconActionButton(label = localized(options.language, "Atualizar", "Refresh"), onClick = {}, buttonSize = HUD_BALLOON_ACTIONS) { tint ->
        RefreshGlyph(refreshing = false, tint = tint, size = 16.dp)
    }
}

private const val AGENT_NOTCH_ID = "video-hud-agents"

// Centro do 1º anel Gargantua da conta 0, em dp da cena (medido em 002.png, 721, 350 px a 4x).
private const val AGENT_RING_X = 180f
private const val AGENT_RING_Y = 87f

/** Notch: 1 agente vira 3; o cursor abre o balão com a caixa "Sessões CLI"; um agente termina e a conta volta a 2. */
internal fun recordHudAgents(options: HelpMediaOptions) {
    val full = videoHudAccountsWithAgents(options.language, 3)
    val sizes = hudNotchSizes(accounts = full, edge = HudEdge.TOP, fallbackLabel = "Carregando", hasUpdateIndicator = false)
    val sceneWidth = ceil(sizes.expanded.width.value).toInt() + 2 * AGENT_MARGIN_DP
    val sceneHeight = ceil(sizes.expanded.height.value).toInt() + 2 * AGENT_MARGIN_DP
    val state = DemoState(sceneHeight.dp)
    var accounts by mutableStateOf(videoHudAccountsWithAgents(options.language, 1))
    // Balão fechado no início (null); o clique põe o índice 0, e a troca de chave recria o notch com o balão aberto.
    var balloonIndex by mutableStateOf<Int?>(null)
    recordMedia(options, AGENT_NOTCH_ID, state, { recorder ->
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
                                accountActions = { account -> VideoHudAgentBalloonActions(account, options) {} }
                            )
                        }
                    }
                }
            }
        }
        state.cursor.pose = state.cursor.pose.copy(x = (AGENT_RING_X + 120f).dp, y = (AGENT_RING_Y + 70f).dp, visible = true)
        recorder.hold(VideoDemoPace.INTRO_HOLD)
        // Luas 1 -> 2 -> 3, cada estado parado um STEP_HOLD.
        accounts = videoHudAccountsWithAgents(options.language, 2)
        recorder.hold(VideoDemoPace.STEP_HOLD)
        accounts = videoHudAccountsWithAgents(options.language, 3)
        recorder.hold(VideoDemoPace.STEP_HOLD)
        // O cursor vai ao centro do 1º anel Gargantua (medido) e abre o balão da conta 0.
        recorder.moveCursor(state.cursor, AGENT_RING_X.dp, AGENT_RING_Y.dp, VideoDemoPace.CURSOR_TRAVEL)
        recorder.hold(VideoDemoPace.DWELL_BEFORE_CLICK)
        recorder.click(state.cursor) { balloonIndex = 0 }
        recorder.animate(VideoDemoPace.MIN_ANIMATION) {}
        recorder.hold(VideoDemoPace.STEP_HOLD)
        // Um agente termina: a conta volta a 2.
        accounts = videoHudAccountsWithAgents(options.language, 2)
        recorder.hold(VideoDemoPace.STEP_HOLD)
        recorder.hold(VideoDemoPace.OUTRO_HOLD)
    }, sceneWidth, sceneHeight, AGENT_VIDEO_SCALE, transparent = true)
}

private const val FIRST_FRAME_MILLIS = 10L

/** Quadro inicial do notch com agentes, sem o roteiro: mesmo conteúdo e mesmo gravador transparente, um quadro só. */
internal fun firstFrameHudAgents(options: HelpMediaOptions): BufferedImage {
    val accounts = videoHudAccountsWithAgents(options.language, 1)
    val sizes = hudNotchSizes(accounts = accounts, edge = HudEdge.TOP, fallbackLabel = "Carregando", hasUpdateIndicator = false)
    val sceneWidth = ceil(sizes.expanded.width.value).toInt() + 2 * AGENT_MARGIN_DP
    val sceneHeight = ceil(sizes.expanded.height.value).toInt() + 2 * AGENT_MARGIN_DP
    return recordAgentFirstFrame(sceneWidth, sceneHeight) {
        Box(Modifier.fillMaxSize().padding(AGENT_MARGIN_DP.dp), contentAlignment = Alignment.TopCenter) {
            HudNotch(
                accounts = accounts,
                edge = HudEdge.TOP,
                sizes = sizes,
                fallbackLabel = "Carregando",
                expanded = true,
                language = options.language,
                initialBalloonIndex = null,
                accountActions = { account -> VideoHudAgentBalloonActions(account, options) {} }
            )
        }
    }
}

/** Grava um único quadro transparente da cena com o gravador das demos, sem roteiro nem cursor. */
internal fun recordAgentFirstFrame(sceneWidth: Int, sceneHeight: Int, content: @Composable () -> Unit): BufferedImage {
    val recorder = SceneRecorder(sceneWidth, sceneHeight, FIRST_FRAME_MILLIS, downsample = false, scale = AGENT_VIDEO_SCALE, transparent = true)
    try {
        recorder.setContent {
            CompositionLocalProvider(LocalAppMotionPolicy provides AppMotionPolicy.Live) { content() }
        }
        recorder.hold(FIRST_FRAME_MILLIS)
        return recorder.frames.first().image
    } finally {
        recorder.close()
    }
}

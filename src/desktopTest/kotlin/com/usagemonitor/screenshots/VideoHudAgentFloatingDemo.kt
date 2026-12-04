package com.usagemonitor.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.usagemonitor.HudEdge
import com.usagemonitor.HudOrbitParams
import com.usagemonitor.presentation.ui.HudAccount
import com.usagemonitor.presentation.ui.HudAccountBalloonContent
import com.usagemonitor.presentation.ui.HudFloatingBalloon
import com.usagemonitor.presentation.ui.HudFloatingHud
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.localized
import com.usagemonitor.presentation.ui.theme.AppMotionPolicy
import com.usagemonitor.presentation.ui.theme.LocalAppMotionPolicy
import java.awt.image.BufferedImage

private const val AGENT_FLOATING_ID = "video-hud-agents-floating"

// Mesma geometria da demo de HUD flutuante (`VideoHudDemos.kt`), com a margem de agentes.
private const val AF_MARGIN_DP = VideoDemoPace.SCENE_MARGIN_DP
private const val AF_BOX_WIDTH_DP = 1_000
private const val AF_BOX_HEIGHT_DP = 420
// O balão da conta abre à esquerda da coluna (~263 dp medidos a 4× no balão da demo do notch): a cena cresce
// AF_BALLOON_ROOM_DP à esquerda, e o conteúdo, o buraco e o anel andam junto.
private const val AF_BALLOON_ROOM_DP = 290
private const val AF_CONTENT_LEFT_DP = 375 - AF_BALLOON_ROOM_DP
private const val AF_CONTENT_TOP_DP = -44
private const val AF_SCENE_WIDTH_DP = 156 + AF_BALLOON_ROOM_DP + 2 * AF_MARGIN_DP
private const val AF_SCENE_HEIGHT_DP = 421 + 2 * AF_MARGIN_DP
private const val AF_OFFSET_X_DP = (AF_MARGIN_DP - AF_CONTENT_LEFT_DP) - (AF_SCENE_WIDTH_DP - AF_BOX_WIDTH_DP) / 2
private const val AF_OFFSET_Y_DP = (AF_MARGIN_DP - AF_CONTENT_TOP_DP) - (AF_SCENE_HEIGHT_DP - AF_BOX_HEIGHT_DP) / 2

// Buraco no centro da caixa (medido na demo de HUD flutuante).
private const val AF_HOLE_X = (AF_BOX_WIDTH_DP / 2 - AF_CONTENT_LEFT_DP + AF_MARGIN_DP).toFloat()
private const val AF_HOLE_Y = (AF_BOX_HEIGHT_DP / 2 - AF_CONTENT_TOP_DP + AF_MARGIN_DP).toFloat()

// Centro do 1º anel da coluna aberta: (365, 400) px a 4× em 042.png, na cena sem a folga do balão.
private const val AF_RING_X = 91f + AF_BALLOON_ROOM_DP
private const val AF_RING_Y = 100f

@Composable
private fun AgentFloatingHudContent(
    accounts: List<HudAccount>,
    options: HelpMediaOptions,
    expanded: Boolean,
    balloon: HudFloatingBalloon?
) {
    HudFloatingHud(
        accounts = accounts,
        params = HudOrbitParams(),
        language = options.language,
        expanded = expanded,
        balloon = balloon,
        balloonSide = HudEdge.RIGHT,
        update = null,
        gearDescription = localized(options.language, "Configurações", "Settings"),
        fallbackLabel = localized(options.language, "Sem conta", "No account"),
        fallbackTone = AppTone.OK,
        holeScreenY = (AF_BOX_HEIGHT_DP / 2).dp,
        areaTop = 0.dp,
        areaBottom = AF_BOX_HEIGHT_DP.dp,
        onHoverChange = {},
        onAccountClick = {},
        onGearClick = {},
        onToggleFloating = {},
        onDragStart = {},
        onDrag = {},
        onDragEnd = {},
        appBalloonHeight = 120.dp,
        tallestBalloonHeight = 400.dp,
        accountBalloon = { index ->
            HudAccountBalloonContent(accounts[index], options.language, { account -> VideoHudAgentBalloonActions(account, options) {} }, 400.dp)
        },
        appBalloon = { Text("Usage Monitor") },
        accountActions = { account -> VideoHudAgentBalloonActions(account, options) {} },
        onHoleHover = {},
        onHoleClick = {},
        onHoleSelect = {},
        onHoleBack = {},
        modifier = Modifier
            .offset(AF_OFFSET_X_DP.dp, AF_OFFSET_Y_DP.dp)
            .requiredSize(AF_BOX_WIDTH_DP.dp, AF_BOX_HEIGHT_DP.dp)
    )
}

/** HUD flutuante com agentes: o buraco abre a coluna com as luas; o clique no 1º anel abre a caixa "Sessões CLI". */
internal fun recordHudAgentsFloating(options: HelpMediaOptions) {
    val accounts = videoHudAccountsWithAgents(options.language, 2)
    val state = DemoState(AF_SCENE_HEIGHT_DP.dp)
    var expanded by mutableStateOf(false)
    var balloon by mutableStateOf<HudFloatingBalloon?>(null)
    recordMedia(options, AGENT_FLOATING_ID, state, { recorder ->
        recorder.setContent {
            CompositionLocalProvider(LocalAppMotionPolicy provides AppMotionPolicy.Live) {
                DemoScene(state) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
                        AgentFloatingHudContent(accounts, options, expanded, balloon)
                    }
                }
            }
        }
        // O ponteiro nasce dentro da cena e anda até o buraco: nunca teleporta.
        state.cursor.pose = state.cursor.pose.copy(x = (AF_HOLE_X + 60f).dp, y = (AF_HOLE_Y - 90f).dp, visible = true)
        recorder.hold(VideoDemoPace.INTRO_HOLD)
        recorder.moveCursor(state.cursor, AF_HOLE_X.dp, AF_HOLE_Y.dp, VideoDemoPace.CURSOR_TRAVEL)
        recorder.hold(VideoDemoPace.DWELL_BEFORE_CLICK)
        recorder.click(state.cursor) { expanded = true }
        recorder.animate(VideoDemoPace.MIN_ANIMATION) {}
        recorder.hold(VideoDemoPace.STEP_HOLD)
        recorder.moveCursor(state.cursor, AF_RING_X.dp, AF_RING_Y.dp, VideoDemoPace.CURSOR_TRAVEL)
        recorder.hold(VideoDemoPace.DWELL_BEFORE_CLICK)
        recorder.click(state.cursor) { balloon = HudFloatingBalloon.Account(0) }
        recorder.animate(VideoDemoPace.MIN_ANIMATION) {}
        recorder.hold(VideoDemoPace.STEP_HOLD)
        recorder.hold(VideoDemoPace.OUTRO_HOLD)
    }, AF_SCENE_WIDTH_DP, AF_SCENE_HEIGHT_DP, AGENT_VIDEO_SCALE, transparent = true)
}

/** Quadro inicial da flutuante (buraco em repouso), sem o roteiro: um quadro só, para o teste não reter a demo. */
internal fun firstFrameHudAgentsFloating(options: HelpMediaOptions): BufferedImage {
    val accounts = videoHudAccountsWithAgents(options.language, 2)
    return recordAgentFirstFrame(AF_SCENE_WIDTH_DP, AF_SCENE_HEIGHT_DP) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopStart) {
            AgentFloatingHudContent(accounts, options, expanded = false, balloon = null)
        }
    }
}

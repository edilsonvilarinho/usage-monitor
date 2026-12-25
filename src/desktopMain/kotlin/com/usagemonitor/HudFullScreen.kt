package com.usagemonitor

import com.usagemonitor.presentation.ui.HudFullScreenMode

/** Retângulo em pixels físicos de tela. */
internal data class ScreenPixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** Fatos de uma janela de topo lidos do sistema; a regra decide sobre eles, sem tocar o Windows. */
internal data class FullScreenWindowFacts(
    val handle: Long,
    val processId: Int,
    val className: String,
    val visible: Boolean,
    val cloaked: Boolean,
    val zoomed: Boolean,
    val hasCaption: Boolean,
    val bounds: ScreenPixelRect,
)

/** Folga em pixels por lado: a moldura de uma janela de tela cheia não cobre o monitor exato. */
private const val FULL_SCREEN_SLACK_PX = 4

/** Janelas do próprio shell: área de trabalho e barras de tarefas nunca contam como tela cheia. */
private val SHELL_CLASS_NAMES = setOf("Progman", "WorkerW", "Shell_TrayWnd", "Shell_SecondaryTrayWnd")

/** Só o Windows mede tela cheia; nos outros sistemas a leitura nem roda. */
internal fun hudFullScreenSupported(platform: AutoStartManager.Platform): Boolean = when (platform) {
    AutoStartManager.Platform.WINDOWS -> true
    AutoStartManager.Platform.LINUX,
    AutoStartManager.Platform.MACOS,
    AutoStartManager.Platform.OTHER -> false
}

/** Plataforma sem medição vira KEEP, qualquer que seja o valor gravado. */
internal fun effectiveHudFullScreenMode(platform: AutoStartManager.Platform, mode: HudFullScreenMode): HudFullScreenMode =
    if (hudFullScreenSupported(platform)) mode else HudFullScreenMode.KEEP

/**
 * A janela cobre a tela da HUD: visível, não cloaked, de outro processo, fora do shell
 * e, se estiver maximizada, sem legenda. Ocupar o monitor com folga de [FULL_SCREEN_SLACK_PX].
 */
internal fun coversFullScreen(window: FullScreenWindowFacts, monitor: ScreenPixelRect, hudProcessId: Int): Boolean {
    if (!window.visible || window.cloaked || window.processId == hudProcessId) {
        return false
    }
    if (window.className in SHELL_CLASS_NAMES) {
        return false
    }
    // Maximizada com legenda é janela comum, não tela cheia.
    if (window.zoomed && window.hasCaption) {
        return false
    }
    val bounds = window.bounds
    return bounds.left <= monitor.left + FULL_SCREEN_SLACK_PX &&
        bounds.top <= monitor.top + FULL_SCREEN_SLACK_PX &&
        bounds.right >= monitor.right - FULL_SCREEN_SLACK_PX &&
        bounds.bottom >= monitor.bottom - FULL_SCREEN_SLACK_PX
}

/**
 * Prefere a janela em foco que cobre o monitor. Sem ela, a retida segue valendo só enquanto
 * o foco fica sem janela, na HUD, no processo da retida, num shell ou em outro monitor.
 * Janela comum no monitor da HUD, ou monitor do foco ilegível, libera a retida.
 */
internal fun hudFullScreenCovering(
    foreground: FullScreenWindowFacts?,
    retained: FullScreenWindowFacts?,
    monitor: ScreenPixelRect,
    hudProcessId: Int,
    foregroundMonitor: ScreenPixelRect? = null,
): FullScreenWindowFacts? {
    if (foreground != null && coversFullScreen(foreground, monitor, hudProcessId)) {
        return foreground
    }
    if (retained == null || !coversFullScreen(retained, monitor, hudProcessId)) {
        return null
    }
    return if (retainedStillHolds(foreground, retained, monitor, hudProcessId, foregroundMonitor)) retained else null
}

/** Foco fora da janela retida: a tela cheia só segue quando o foco não disputa o monitor da HUD. */
private fun retainedStillHolds(
    foreground: FullScreenWindowFacts?,
    retained: FullScreenWindowFacts,
    monitor: ScreenPixelRect,
    hudProcessId: Int,
    foregroundMonitor: ScreenPixelRect?,
): Boolean {
    if (foreground == null) {
        return true
    }
    if (foreground.processId == hudProcessId || foreground.processId == retained.processId) {
        return true
    }
    if (foreground.className in SHELL_CLASS_NAMES) {
        return true
    }
    // Monitor ilegível não prova que o foco saiu: libera.
    return foregroundMonitor != null && foregroundMonitor != monitor
}

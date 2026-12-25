package com.usagemonitor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.usagemonitor.presentation.ui.HudFullScreenMode
import com.usagemonitor.presentation.ui.ModalCloak
import com.usagemonitor.presentation.ui.WindowsDwmCloak
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Intervalo entre leituras da tela cheia, em milissegundos. */
internal const val HUD_FULL_SCREEN_POLL_MILLIS = 400L

/** Decisões do modo de tela cheia sobre o cloak da HUD e sobre os alertas. */
internal class HudFullScreenController(
    private val cloak: ModalCloak,
    private val onDeferAlerts: (Boolean) -> Unit,
) {
    var forcedRetract by mutableStateOf(false)
        private set

    val cloakActive: Boolean
        get() = cloak.active

    /** Aplica o modo à leitura atual: esconde só em `HIDE` com tela cheia, e libera nos demais casos. */
    fun apply(mode: HudFullScreenMode, covering: Boolean) {
        if (mode == HudFullScreenMode.HIDE && covering) {
            if (!cloak.active) cloak.cloak()
        } else {
            releaseCloak()
        }
        forcedRetract = mode == HudFullScreenMode.RETRACT && covering
        onDeferAlerts(cloak.active)
    }

    /** Ao sair da composição: libera o cloak, zera a recolha forçada e reabre os alertas. */
    fun dispose() {
        releaseCloak()
        forcedRetract = false
        onDeferAlerts(false)
    }

    /** Libera com algumas tentativas; `release` não faz nada quando já está liberado. */
    private fun releaseCloak() {
        repeat(RELEASE_ATTEMPTS) { cloak.release() }
    }
}

/** Tentativas de liberar o cloak por aplicação de modo. */
private const val RELEASE_ATTEMPTS = 3

/**
 * Laço de leitura. Em `KEEP` não lê a tela: só repete a liberação enquanto o cloak seguir ativo.
 * Nos demais modos lê a cada [intervalMillis] e aplica o resultado. Cancelamento sai pelo próprio `delay`.
 */
internal suspend fun runHudFullScreenLoop(
    mode: HudFullScreenMode,
    cloakActive: () -> Boolean,
    poll: suspend (HudFullScreenMode) -> Boolean,
    apply: (HudFullScreenMode, Boolean) -> Unit,
    intervalMillis: Long = HUD_FULL_SCREEN_POLL_MILLIS,
) {
    if (mode == HudFullScreenMode.KEEP) {
        apply(mode, false)
        while (cloakActive()) {
            delay(intervalMillis)
            apply(mode, false)
        }
        return
    }
    while (true) {
        apply(mode, poll(mode))
        delay(intervalMillis)
    }
}

/** O que o host passa à tela cheia: o modo gravado e para onde vai o pedido de adiar alertas. */
internal class HudFullScreenSettings(
    val mode: HudFullScreenMode = HudFullScreenMode.KEEP,
    val onDeferAlerts: (Boolean) -> Unit = {},
)

/**
 * Efeitos da tela cheia sobre a HUD: lê a janela em primeiro plano (só Windows, em modo que não seja `KEEP`),
 * aplica o cloak e o recolhimento forçado, e devolve o recolhimento ao estado da HUD.
 */
@Composable
internal fun HudFullScreenEffects(window: java.awt.Window, settings: HudFullScreenSettings, retract: HudAutoRetractState) {
    val controller = remember(window) {
        HudFullScreenController(ModalCloak(WindowsDwmCloak(window)), settings.onDeferAlerts)
    }
    val platform = AutoStartManager.currentPlatform()
    val mode = effectiveHudFullScreenMode(platform, settings.mode)
    DisposableEffect(controller) {
        onDispose {
            controller.dispose()
            retract.forced = false
        }
    }
    LaunchedEffect(window, mode) {
        val detector = if (mode == HudFullScreenMode.KEEP) null else newHudFullScreenDetector()
        runHudFullScreenLoop(
            mode = mode,
            cloakActive = { controller.cloakActive },
            poll = { requested -> pollHudCovering(detector, requested, window) },
            apply = { requested, covering ->
                controller.apply(requested, covering)
                retract.forced = controller.forcedRetract
            },
        )
    }
}

/** Detector real da user32 para a HUD deste processo. */
private fun newHudFullScreenDetector(): WindowsFullScreenDetector =
    WindowsFullScreenDetector(WindowsUser32FullScreenReader(), ProcessHandle.current().pid().toInt())

/** Lê o HWND da janela na thread da UI e a cobertura na thread de IO. Sem detector, não há o que cobrir. */
private suspend fun pollHudCovering(detector: WindowsFullScreenDetector?, mode: HudFullScreenMode, window: java.awt.Window): Boolean {
    if (detector == null || !window.isDisplayable) return false
    val handle = Pointer.nativeValue(Native.getWindowPointer(window))
    return withContext(Dispatchers.IO) { detector.poll(mode, handle) }
}

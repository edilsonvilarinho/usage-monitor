package com.usagemonitor

import com.usagemonitor.presentation.ui.HudFullScreenMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class HudFullScreenTest {

    /** Só Windows lê tela cheia: nas outras plataformas o controle não aparece e nada muda. */
    @Test
    fun `full screen detection is supported only on windows`() {
        assertTrue(hudFullScreenSupported(AutoStartManager.Platform.WINDOWS))
        assertFalse(hudFullScreenSupported(AutoStartManager.Platform.LINUX))
        assertFalse(hudFullScreenSupported(AutoStartManager.Platform.MACOS))
        assertFalse(hudFullScreenSupported(AutoStartManager.Platform.OTHER))
    }

    @Test
    fun `unsupported platform always resolves to keep`() {
        assertEquals(HudFullScreenMode.KEEP, effectiveHudFullScreenMode(AutoStartManager.Platform.LINUX, HudFullScreenMode.HIDE))
        assertEquals(HudFullScreenMode.RETRACT, effectiveHudFullScreenMode(AutoStartManager.Platform.WINDOWS, HudFullScreenMode.RETRACT))
    }

    @Test
    fun `window that fills the monitor is full screen`() {
        assertTrue(coversFullScreen(window(), SCREEN, HUD_PID))
    }

    /** Tolerância de 4 px por lado. */
    @Test
    fun `four pixels of slack per side still counts as full screen`() {
        val near = ScreenPixelRect(SCREEN.left + 4, SCREEN.top + 4, SCREEN.right - 4, SCREEN.bottom - 4)
        assertTrue(coversFullScreen(window(bounds = near), SCREEN, HUD_PID))
    }

    @Test
    fun `five pixels short on one side is not full screen`() {
        val short = ScreenPixelRect(SCREEN.left + 5, SCREEN.top, SCREEN.right, SCREEN.bottom)
        assertFalse(coversFullScreen(window(bounds = short), SCREEN, HUD_PID))
    }

    @Test
    fun `hidden or cloaked window is never full screen`() {
        assertFalse(coversFullScreen(window(visible = false), SCREEN, HUD_PID))
        assertFalse(coversFullScreen(window(cloaked = true), SCREEN, HUD_PID))
    }

    @Test
    fun `window of the hud own process is never full screen`() {
        assertFalse(coversFullScreen(window(processId = HUD_PID), SCREEN, HUD_PID))
    }

    /** Área de trabalho e barra de tarefas cobrem o monitor e não contam. */
    @Test
    fun `desktop and taskbar shells are never full screen`() {
        listOf("Progman", "WorkerW", "Shell_TrayWnd", "Shell_SecondaryTrayWnd").forEach { className ->
            assertFalse(coversFullScreen(window(className = className), SCREEN, HUD_PID), className)
        }
    }

    /** Maximizada com barra de título é janela comum, não tela cheia. */
    @Test
    fun `maximized window with caption is not full screen`() {
        assertFalse(coversFullScreen(window(zoomed = true, hasCaption = true), SCREEN, HUD_PID))
    }

    /** Maximizada sem barra de título (vídeo, jogo sem borda) conta como tela cheia. */
    @Test
    fun `maximized window without caption is full screen`() {
        assertTrue(coversFullScreen(window(zoomed = true, hasCaption = false), SCREEN, HUD_PID))
    }

    @Test
    fun `foreground full screen window is the covering one`() {
        val full = window(handle = 7L)
        assertSame(full, hudFullScreenCovering(full, null, SCREEN, HUD_PID))
    }

    /** Sem foco em janela nenhuma (área de trabalho vazia, transição) a tela cheia guardada continua valendo. */
    @Test
    fun `retained full screen window keeps covering while no window has focus`() {
        val retained = window(handle = 7L)
        assertSame(retained, hudFullScreenCovering(null, retained, SCREEN, HUD_PID, null))
    }

    /** Foco na própria HUD não derruba a tela cheia guardada. */
    @Test
    fun `retained window keeps covering while focus stays in the hud process`() {
        val retained = window(handle = 7L)
        val hud = window(handle = 9L, processId = HUD_PID, bounds = SMALL)
        assertSame(retained, hudFullScreenCovering(hud, retained, SCREEN, HUD_PID, SCREEN))
    }

    /** Foco no mesmo processo da tela cheia (aba, janela auxiliar) não a derruba. */
    @Test
    fun `retained window keeps covering while focus stays in its own process`() {
        val retained = window(handle = 7L)
        val sibling = window(handle = 9L, processId = OTHER_PID, className = "Chrome_WidgetWin_0", bounds = SMALL)
        assertSame(retained, hudFullScreenCovering(sibling, retained, SCREEN, HUD_PID, SCREEN))
    }

    /** Área de trabalho e barra de tarefas tomando o foco não derrubam a tela cheia guardada. */
    @Test
    fun `retained window keeps covering while a shell takes focus`() {
        val retained = window(handle = 7L)
        listOf("Progman", "WorkerW", "Shell_TrayWnd", "Shell_SecondaryTrayWnd").forEach { className ->
            val shell = window(handle = 9L, processId = 300, className = className, bounds = SMALL)
            assertSame(retained, hudFullScreenCovering(shell, retained, SCREEN, HUD_PID, SCREEN), className)
        }
    }

    /** Foco que sai para outro monitor não derruba a tela cheia que segue no monitor da HUD. */
    @Test
    fun `retained window keeps covering while focus is on another monitor`() {
        val retained = window(handle = 7L)
        val other = window(handle = 9L, processId = 300, className = "Notepad", bounds = SMALL)
        val secondMonitor = ScreenPixelRect(1920, 0, 3840, 1080)
        assertSame(retained, hudFullScreenCovering(other, retained, SCREEN, HUD_PID, secondMonitor))
    }

    /** Janela comum tomando o foco no monitor da HUD libera a tela cheia guardada: a HUD não pode ficar escondida. */
    @Test
    fun `retained window releases when an ordinary window takes focus on the hud monitor`() {
        val retained = window(handle = 7L)
        val other = window(handle = 9L, processId = 300, className = "Notepad", bounds = SMALL)
        assertNull(hudFullScreenCovering(other, retained, SCREEN, HUD_PID, SCREEN))
    }

    /** Monitor do foco desconhecido não prova que a janela saiu da tela cheia: libera. */
    @Test
    fun `retained window releases when the foreground monitor is unknown`() {
        val retained = window(handle = 7L)
        val other = window(handle = 9L, processId = 300, className = "Notepad", bounds = SMALL)
        assertNull(hudFullScreenCovering(other, retained, SCREEN, HUD_PID, null))
    }

    @Test
    fun `retained window that stopped being visible no longer covers`() {
        assertNull(hudFullScreenCovering(null, window(visible = false), SCREEN, HUD_PID))
    }

    @Test
    fun `no window covering means no full screen`() {
        assertNull(hudFullScreenCovering(window(bounds = ScreenPixelRect(0, 0, 100, 100)), null, SCREEN, HUD_PID))
    }

    private fun window(
        handle: Long = 7L,
        processId: Int = OTHER_PID,
        className: String = "Chrome_WidgetWin_1",
        visible: Boolean = true,
        cloaked: Boolean = false,
        zoomed: Boolean = false,
        hasCaption: Boolean = false,
        bounds: ScreenPixelRect = SCREEN,
    ) = FullScreenWindowFacts(handle, processId, className, visible, cloaked, zoomed, hasCaption, bounds)

    private companion object {
        val SCREEN = ScreenPixelRect(0, 0, 1920, 1080)
        val SMALL = ScreenPixelRect(100, 100, 500, 400)
        const val HUD_PID = 100
        const val OTHER_PID = 200
    }
}

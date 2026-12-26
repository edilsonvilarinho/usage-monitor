package com.usagemonitor

import com.usagemonitor.presentation.ui.HudFullScreenMode
import com.usagemonitor.presentation.ui.WindowsDwmCloak
import com.sun.jna.Native
import com.sun.jna.Pointer
import org.junit.Assume
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WindowsFullScreenReaderTest {

    /** Em `KEEP` o sistema de janelas nem é consultado. */
    @Test
    fun `keep mode never reads the windows state`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)

        assertFalse(detector.poll(HudFullScreenMode.KEEP, HUD_HANDLE))

        assertEquals(0, reader.reads)
        assertFalse(detector.coveringState.value)
    }

    @Test
    fun `foreground full screen window is reported in retract mode`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)

        assertTrue(detector.poll(HudFullScreenMode.RETRACT, HUD_HANDLE))
        assertTrue(detector.coveringState.value)
    }

    /** Falha de ligação nativa lê "sem tela cheia": a HUD nunca fica presa escondida por erro de leitura. */
    @Test
    fun `native link failure reads as no full screen`() {
        val reader = FakeReader(failure = LinkageError("user32 ausente"))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)

        assertFalse(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
        assertFalse(detector.coveringState.value)
    }

    @Test
    fun `runtime failure reads as no full screen`() {
        val reader = FakeReader(failure = IllegalStateException("janela sumiu"))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)

        assertFalse(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
        assertFalse(detector.coveringState.value)
    }

    /** Tela cheia já vista continua valendo quando o foco sai dela. */
    @Test
    fun `retained window keeps the state after focus leaves it`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)
        detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE)

        reader.foreground = 0L

        assertTrue(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
    }

    @Test
    fun `retained window that closes releases the state`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)
        detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE)

        reader.foreground = 0L
        reader.windows.clear()

        assertFalse(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
        assertFalse(detector.coveringState.value)
    }

    @Test
    fun `unknown hud monitor reads as no full screen`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL), monitor = null)
        val detector = WindowsFullScreenDetector(reader, HUD_PID)

        assertFalse(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
    }

    /** Voltar a `KEEP` solta a janela guardada: ao religar o modo, a memória antiga não vale. */
    @Test
    fun `leaving keep mode drops the retained window`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)
        detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE)

        detector.poll(HudFullScreenMode.KEEP, HUD_HANDLE)
        reader.foreground = 0L

        assertFalse(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
    }

    /** Foco que sai da tela cheia para janela comum no monitor da HUD libera o estado. */
    @Test
    fun `ordinary window taking focus on the hud monitor releases the retained window`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)
        assertTrue(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))

        reader.foreground = NOTEPAD.handle
        reader.windows[NOTEPAD.handle] = NOTEPAD

        assertFalse(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
        assertFalse(detector.coveringState.value)
    }

    /** Foco na própria HUD mantém a tela cheia guardada. */
    @Test
    fun `hud process taking focus keeps the retained window`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)
        detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE)

        reader.foreground = HUD_FOCUS
        reader.windows[HUD_FOCUS] = FullScreenWindowFacts(HUD_FOCUS, HUD_PID, "SwingWindow", true, false, false, false, SMALL)

        assertTrue(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
    }

    /** Foco em outro monitor mantém a tela cheia guardada. */
    @Test
    fun `focus on another monitor keeps the retained window`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)
        detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE)

        reader.foreground = NOTEPAD.handle
        reader.windows[NOTEPAD.handle] = NOTEPAD
        reader.monitors[NOTEPAD.handle] = ScreenPixelRect(1920, 0, 3840, 1080)

        assertTrue(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
    }

    /** Monitor do foco ilegível libera: não se prova que a janela saiu da tela cheia. */
    @Test
    fun `unreadable foreground monitor releases the retained window`() {
        val reader = FakeReader(foreground = FULL.handle, windows = mutableMapOf(FULL.handle to FULL))
        val detector = WindowsFullScreenDetector(reader, HUD_PID)
        detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE)

        reader.foreground = NOTEPAD.handle
        reader.windows[NOTEPAD.handle] = NOTEPAD
        reader.monitors[NOTEPAD.handle] = null

        assertFalse(detector.poll(HudFullScreenMode.HIDE, HUD_HANDLE))
    }

    private class FakeReader(
        var foreground: Long = 0L,
        val windows: MutableMap<Long, FullScreenWindowFacts> = mutableMapOf(),
        var monitor: ScreenPixelRect? = SCREEN,
        val failure: Throwable? = null,
    ) : WindowsFullScreenReader {
        var reads = 0

        /** Monitor por janela; sem entrada, vale o monitor da HUD. */
        val monitors: MutableMap<Long, ScreenPixelRect?> = mutableMapOf()

        override fun foregroundHandle(): Long {
            reads++
            val error = failure
            if (error != null) throw error
            return foreground
        }

        override fun windowFacts(handle: Long): FullScreenWindowFacts? = windows[handle]

        override fun monitorBoundsOf(handle: Long): ScreenPixelRect? =
            if (monitors.containsKey(handle)) monitors[handle] else monitor
    }

    private companion object {
        val SCREEN = ScreenPixelRect(0, 0, 1920, 1080)
        val SMALL = ScreenPixelRect(100, 100, 500, 400)
        val FULL = FullScreenWindowFacts(7L, 200, "Chrome_WidgetWin_1", true, false, false, false, SCREEN)
        val NOTEPAD = FullScreenWindowFacts(9L, 300, "Notepad", true, false, false, false, SMALL)
        const val HUD_FOCUS = 8L
        const val HUD_HANDLE = 1L
        const val HUD_PID = 100
    }
}

/** Leitura real da user32: só roda no Windows com display; em outros sistemas é pulada. */
class WindowsUser32FullScreenReaderSmokeTest {

    @Test
    fun `real reader reads the foreground and the monitor of a displayable window`() {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows") && !GraphicsEnvironment.isHeadless())
        val reader = WindowsUser32FullScreenReader()

        reader.foregroundHandle()
        val frame = Frame()
        try {
            frame.addNotify()
            val handle = Pointer.nativeValue(Native.getWindowPointer(frame))
            val bounds = checkNotNull(reader.monitorBoundsOf(handle))

            assertTrue(bounds.right > bounds.left)
            assertTrue(bounds.bottom > bounds.top)
        } finally {
            frame.dispose()
        }
    }

    /** Frame pequeno e visível; o `sync` garante que a janela nativa já existe quando a leitura roda. */
    private fun shownFrame(decorated: Boolean): Frame {
        val frame = Frame()
        frame.isUndecorated = !decorated
        frame.setBounds(100, 100, 200, 150)
        frame.isVisible = true
        Toolkit.getDefaultToolkit().sync()
        return frame
    }

    private fun handleOf(frame: Frame): Long = Pointer.nativeValue(Native.getWindowPointer(frame))

    @Test
    fun `visible decorated frame reports its process class and state`() {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows") && !GraphicsEnvironment.isHeadless())
        val frame = shownFrame(decorated = true)
        try {
            val facts = checkNotNull(WindowsUser32FullScreenReader().windowFacts(handleOf(frame)))

            assertEquals(handleOf(frame), facts.handle)
            assertEquals(ProcessHandle.current().pid().toInt(), facts.processId)
            assertEquals("SunAwtFrame", facts.className)
            assertTrue(facts.visible)
            assertFalse(facts.cloaked)
            assertFalse(facts.zoomed)
            assertTrue(facts.hasCaption)
            assertTrue(facts.bounds.right > facts.bounds.left)
            assertTrue(facts.bounds.bottom > facts.bounds.top)
        } finally {
            frame.dispose()
        }
    }

    @Test
    fun `undecorated frame reports no caption`() {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows") && !GraphicsEnvironment.isHeadless())
        val frame = shownFrame(decorated = false)
        try {
            val facts = checkNotNull(WindowsUser32FullScreenReader().windowFacts(handleOf(frame)))

            assertFalse(facts.hasCaption)
            assertTrue(facts.visible)
        } finally {
            frame.dispose()
        }
    }

    @Test
    fun `frame cloaked through dwm reads as cloaked`() {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows") && !GraphicsEnvironment.isHeadless())
        val frame = shownFrame(decorated = true)
        try {
            assertTrue(WindowsDwmCloak(frame).set(true), "DwmSetWindowAttribute recusou o cloak")

            val facts = checkNotNull(WindowsUser32FullScreenReader().windowFacts(handleOf(frame)))

            assertTrue(facts.cloaked)
        } finally {
            frame.dispose()
        }
    }

    /** Handle zero não é janela: `GetWindowRect` falha e a leitura devolve nulo. */
    @Test
    fun `invalid handle reads as no window`() {
        Assume.assumeTrue(System.getProperty("os.name").startsWith("Windows") && !GraphicsEnvironment.isHeadless())

        assertNull(WindowsUser32FullScreenReader().windowFacts(0L))
    }
}

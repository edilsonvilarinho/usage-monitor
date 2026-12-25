package com.usagemonitor

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.IntByReference
import com.usagemonitor.presentation.ui.HudFullScreenMode
import com.usagemonitor.presentation.ui.dwmApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Leitura do sistema de janelas, isolada atrás de porta para os testes usarem fake. */
internal interface WindowsFullScreenReader {
    fun foregroundHandle(): Long

    fun windowFacts(handle: Long): FullScreenWindowFacts?

    /** Retângulo do monitor que contém a janela (da HUD ou a em foco). */
    fun monitorBoundsOf(handle: Long): ScreenPixelRect?
}

/** Detector de tela cheia: guarda a janela que cobriu o monitor e a mantém enquanto ela ainda cobre. */
internal class WindowsFullScreenDetector(
    private val reader: WindowsFullScreenReader,
    private val hudProcessId: Int,
) {
    private val covering = MutableStateFlow(false)
    val coveringState: StateFlow<Boolean> = covering

    private var retained: FullScreenWindowFacts? = null

    /** Com o modo em KEEP não há leitura nenhuma; falha nativa conta como "sem tela cheia". */
    fun poll(mode: HudFullScreenMode, hudHandle: Long): Boolean {
        if (mode == HudFullScreenMode.KEEP) {
            retained = null
            covering.value = false
            return false
        }
        val found: FullScreenWindowFacts? = try {
            readCovering(hudHandle)
        } catch (failure: LinkageError) {
            null
        } catch (failure: RuntimeException) {
            null
        }
        retained = found
        covering.value = found != null
        return found != null
    }

    private fun readCovering(hudHandle: Long): FullScreenWindowFacts? {
        val monitor = reader.monitorBoundsOf(hudHandle) ?: return null
        val foregroundHandle = reader.foregroundHandle()
        val foreground = if (foregroundHandle == 0L) null else reader.windowFacts(foregroundHandle)
        // Monitor do foco só é lido quando há janela em foco; sem ela a regra já mantém a retida.
        val foregroundMonitor = if (foreground == null) null else reader.monitorBoundsOf(foregroundHandle)
        val previous = retained
        val kept = if (previous == null) null else reader.windowFacts(previous.handle)
        return hudFullScreenCovering(foreground, kept, monitor, hudProcessId, foregroundMonitor)
    }
}

private const val CLASS_NAME_CAPACITY = 256
private const val GWL_STYLE = -16
private const val WS_CAPTION = 0x00C00000
private const val MONITOR_DEFAULTTONEAREST = 2
private const val DWM_CLOAKED_ATTRIBUTE = 14

/** Retângulo nativo da user32 (RECT). */
@Structure.FieldOrder("left", "top", "right", "bottom")
internal open class NativeRect : Structure() {
    @JvmField var left: Int = 0
    @JvmField var top: Int = 0
    @JvmField var right: Int = 0
    @JvmField var bottom: Int = 0
}

/** MONITORINFO da user32: limites do monitor em `rcMonitor`. */
@Structure.FieldOrder("cbSize", "rcMonitor", "rcWork", "dwFlags")
internal open class NativeMonitorInfo : Structure() {
    @JvmField var cbSize: Int = 0
    @JvmField var rcMonitor: NativeRect = NativeRect()
    @JvmField var rcWork: NativeRect = NativeRect()
    @JvmField var dwFlags: Int = 0
}

/** Funções da user32 usadas pela leitura de tela cheia; só carregam no Windows. */
internal interface User32 : Library {
    fun GetForegroundWindow(): Pointer?

    fun IsWindowVisible(hwnd: Pointer): Int

    fun IsZoomed(hwnd: Pointer): Int

    fun GetWindowRect(hwnd: Pointer, rect: NativeRect): Int

    fun GetWindowLongW(hwnd: Pointer, index: Int): Int

    fun GetClassNameW(hwnd: Pointer, buffer: CharArray, maxCount: Int): Int

    fun GetWindowThreadProcessId(hwnd: Pointer, processId: IntByReference): Int

    fun MonitorFromWindow(hwnd: Pointer, flags: Int): Pointer?

    fun GetMonitorInfoW(monitor: Pointer, info: NativeMonitorInfo): Int
}

/** Leitura real pela user32 e pelo DWM. Só deve ser chamada no Windows (ver [hudFullScreenSupported]). */
internal class WindowsUser32FullScreenReader : WindowsFullScreenReader {
    private val user32: User32 by lazy { Native.load("user32", User32::class.java) }

    override fun foregroundHandle(): Long = Pointer.nativeValue(user32.GetForegroundWindow())

    override fun windowFacts(handle: Long): FullScreenWindowFacts? {
        val hwnd = Pointer(handle)
        val rect = NativeRect()
        if (user32.GetWindowRect(hwnd, rect) == 0) {
            return null
        }
        val processId = IntByReference()
        user32.GetWindowThreadProcessId(hwnd, processId)
        val className = CharArray(CLASS_NAME_CAPACITY)
        val length = user32.GetClassNameW(hwnd, className, CLASS_NAME_CAPACITY).coerceIn(0, CLASS_NAME_CAPACITY)
        val style = user32.GetWindowLongW(hwnd, GWL_STYLE)
        return FullScreenWindowFacts(
            handle = handle,
            processId = processId.value,
            className = String(className, 0, length),
            visible = user32.IsWindowVisible(hwnd) != 0,
            cloaked = isCloaked(hwnd),
            zoomed = user32.IsZoomed(hwnd) != 0,
            hasCaption = (style and WS_CAPTION) == WS_CAPTION,
            bounds = ScreenPixelRect(rect.left, rect.top, rect.right, rect.bottom),
        )
    }

    override fun monitorBoundsOf(handle: Long): ScreenPixelRect? {
        val monitor = user32.MonitorFromWindow(Pointer(handle), MONITOR_DEFAULTTONEAREST) ?: return null
        val info = NativeMonitorInfo()
        info.cbSize = info.size()
        if (user32.GetMonitorInfoW(monitor, info) == 0) {
            return null
        }
        val bounds = info.rcMonitor
        return ScreenPixelRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
    }

    /** Janela cloaked (virtual desktop, UWP em suspenso) não aparece para o usuário. */
    private fun isCloaked(hwnd: Pointer): Boolean {
        val value = IntByReference()
        val status = dwmApi.DwmGetWindowAttribute(hwnd, DWM_CLOAKED_ATTRIBUTE, value, Int.SIZE_BYTES)
        return status == 0 && value.value != 0
    }
}

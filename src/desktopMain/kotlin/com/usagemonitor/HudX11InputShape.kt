package com.usagemonitor

import androidx.compose.ui.unit.DpRect
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.NativeLongByReference
import com.sun.jna.ptr.PointerByReference
import com.usagemonitor.presentation.ui.X11WindowTree
import com.usagemonitor.presentation.ui.compositorClientWindow

/** Recorte de entrada XShape (`ShapeInput`) da HUD com alfa: deixa passar o clique fora do notch. */
internal class HudX11InputShape(private val onEvent: (HudHitRegionEvent, String?) -> Unit) {
    private var appliedWindow: Long = 0L
    private var applied: java.awt.Rectangle? = null
    private var reported = false

    /** Aplica [region] na janela. Região nula tira o recorte, mas só se algum foi aplicado. */
    fun apply(window: java.awt.Window, region: DpRect?, scale: Float) {
        val windowId = runCatching { Native.getWindowID(window) }.getOrNull() ?: return
        val transform = runCatching { window.graphicsConfiguration.defaultTransform }.getOrNull()
        val pixels = region?.toAwtRectangle(scale)
            ?.toDevicePixels(transform?.scaleX ?: 1.0, transform?.scaleY ?: 1.0)
        val sameWindow = windowId == appliedWindow
        val previous = if (sameWindow) applied else null
        if (sameWindow && pixels == applied) {
            return
        }
        appliedWindow = windowId
        applied = pixels
        if (pixels == null && previous == null) {
            return
        }
        val link = connection.getOrElse { error ->
            onEvent(HudHitRegionEvent.SET_FAILED, failure("conexão", error))
            return
        }
        val client = compositorClientWindow(windowId, XInputTree(link))
        if (client == null) {
            onEvent(HudHitRegionEvent.SET_FAILED, "X11 input shape: janela gerenciada não encontrada (id $windowId)")
            return
        }
        val result = runCatching {
            if (pixels == null) {
                link.xext.XShapeCombineMask(link.display, NativeLong(client), SHAPE_INPUT, 0, 0, NativeLong(0), SHAPE_SET)
            } else {
                link.xext.XShapeCombineRectangles(
                    link.display, NativeLong(client), SHAPE_INPUT, 0, 0,
                    xRectangle(pixels), 1, SHAPE_SET, UNSORTED
                )
            }
            link.xlib.XFlush(link.display)
        }
        val error = result.exceptionOrNull()
        if (error != null) {
            onEvent(HudHitRegionEvent.SET_FAILED, failure("aplicação", error))
            return
        }
        if (pixels != null && !reported) {
            reported = true
            onEvent(HudHitRegionEvent.ENABLED, null)
        }
    }

    private fun failure(stage: String, error: Throwable): String =
        "X11 input shape: $stage ${error::class.simpleName}: ${error.message.orEmpty()}".trim()

    private fun xRectangle(pixels: java.awt.Rectangle): XRectangle = XRectangle().apply {
        x = pixels.x.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        y = pixels.y.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        width = pixels.width.coerceIn(0, UNSIGNED_SHORT_MAX).toShort()
        height = pixels.height.coerceIn(0, UNSIGNED_SHORT_MAX).toShort()
    }

    /** `XRectangle`: `short` x e y, `unsigned short` largura e altura. */
    @Structure.FieldOrder("x", "y", "width", "height")
    class XRectangle : Structure() {
        @JvmField var x: Short = 0
        @JvmField var y: Short = 0
        @JvmField var width: Short = 0
        @JvmField var height: Short = 0
    }

    @Suppress("FunctionName")
    private interface XlibInput : Library {
        fun XOpenDisplay(name: String?): Pointer?
        fun XInternAtom(display: Pointer, name: String, onlyIfExists: Boolean): NativeLong
        fun XQueryTree(
            display: Pointer,
            window: NativeLong,
            root: NativeLongByReference,
            parent: NativeLongByReference,
            children: PointerByReference,
            count: IntByReference
        ): Int
        fun XGetWindowProperty(
            display: Pointer,
            window: NativeLong,
            property: NativeLong,
            offset: NativeLong,
            length: NativeLong,
            delete: Boolean,
            requestedType: NativeLong,
            actualType: NativeLongByReference,
            actualFormat: IntByReference,
            items: NativeLongByReference,
            bytesAfter: NativeLongByReference,
            value: PointerByReference
        ): Int
        fun XFlush(display: Pointer): Int
        fun XFree(data: Pointer): Int
    }

    @Suppress("FunctionName")
    private interface XextShape : Library {
        fun XShapeCombineRectangles(
            display: Pointer,
            window: NativeLong,
            destKind: Int,
            xOffset: Int,
            yOffset: Int,
            rectangles: XRectangle,
            count: Int,
            operation: Int,
            ordering: Int
        )
        fun XShapeCombineMask(
            display: Pointer,
            window: NativeLong,
            destKind: Int,
            xOffset: Int,
            yOffset: Int,
            pixmap: NativeLong,
            operation: Int
        )
    }

    private class XInputLink(
        val xlib: XlibInput,
        val xext: XextShape,
        val display: Pointer,
        val wmState: NativeLong
    )

    /** As consultas da subida de janelas, pela conexão própria desta classe. */
    private class XInputTree(private val link: XInputLink) : X11WindowTree {
        override fun parentAndRoot(window: Long): Pair<Long, Long>? {
            val root = NativeLongByReference()
            val parent = NativeLongByReference()
            val children = PointerByReference()
            val status = link.xlib.XQueryTree(link.display, NativeLong(window), root, parent, children, IntByReference())
            children.value?.let { list -> link.xlib.XFree(list) }
            if (status == 0) {
                return null
            }
            return parent.value.toLong() to root.value.toLong()
        }

        override fun hasWmState(window: Long): Boolean {
            val actualType = NativeLongByReference()
            val value = PointerByReference()
            val status = link.xlib.XGetWindowProperty(
                link.display, NativeLong(window), link.wmState, NativeLong(0), NativeLong(2), false,
                NativeLong(0), actualType, IntByReference(), NativeLongByReference(), NativeLongByReference(), value
            )
            value.value?.let { data -> link.xlib.XFree(data) }
            return status == 0 && actualType.value.toLong() != 0L
        }
    }

    companion object {
        private const val SHAPE_INPUT = 2
        private const val SHAPE_SET = 0
        private const val UNSORTED = 0
        private const val UNSIGNED_SHORT_MAX = 65535

        /** Aberta na primeira vez e mantida; o erro fica no lugar dela para o diagnóstico. */
        private val connection: Result<XInputLink> by lazy {
            runCatching {
                val xlib = Native.load("X11", XlibInput::class.java)
                val xext = Native.load("Xext", XextShape::class.java)
                val display = checkNotNull(xlib.XOpenDisplay(null)) { "XOpenDisplay sem conexão" }
                XInputLink(xlib, xext, display, xlib.XInternAtom(display, "WM_STATE", false))
            }
        }
    }
}

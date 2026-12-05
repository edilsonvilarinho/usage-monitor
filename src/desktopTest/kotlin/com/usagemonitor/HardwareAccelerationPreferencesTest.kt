package com.usagemonitor

import com.russhwolf.settings.PreferencesSettings
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HardwareAccelerationPreferencesTest {

    @Test
    fun `hardware acceleration default constant is disabled`() {
        assertFalse(HARDWARE_ACCELERATION_DEFAULT)
    }

    @Test
    fun `read persisted hardware acceleration defaults to the constant`() {
        withTestSettings { settings ->
            assertEquals(HARDWARE_ACCELERATION_DEFAULT, readPersistedHardwareAcceleration(settings))
        }
    }

    @Test
    fun `persist and read hardware acceleration round trips true`() {
        withTestSettings { settings ->
            persistHardwareAcceleration(settings, true)

            assertTrue(readPersistedHardwareAcceleration(settings))
        }
    }

    @Test
    fun `persist and read hardware acceleration round trips false`() {
        withTestSettings { settings ->
            persistHardwareAcceleration(settings, true)
            persistHardwareAcceleration(settings, false)

            assertFalse(readPersistedHardwareAcceleration(settings))
        }
    }

    @Test
    fun `windows with hardware acceleration off forces software fast`() {
        assertEquals(
            "SOFTWARE_FAST",
            skikoRenderApiFor(AutoStartManager.Platform.WINDOWS, linuxWayland = false) { false }
        )
    }

    @Test
    fun `windows with hardware acceleration on keeps the native renderer`() {
        assertNull(
            skikoRenderApiFor(AutoStartManager.Platform.WINDOWS, linuxWayland = false) { true }
        )
    }

    @Test
    fun `windows ignores the wayland flag and follows hardware acceleration`() {
        assertEquals(
            "SOFTWARE_FAST",
            skikoRenderApiFor(AutoStartManager.Platform.WINDOWS, linuxWayland = true) { false }
        )
    }

    @Test
    fun `linux wayland forces software even with hardware acceleration on`() {
        assertEquals(
            "SOFTWARE",
            skikoRenderApiFor(AutoStartManager.Platform.LINUX, linuxWayland = true) { true }
        )
    }

    @Test
    fun `linux wayland forces software with hardware acceleration off`() {
        assertEquals(
            "SOFTWARE",
            skikoRenderApiFor(AutoStartManager.Platform.LINUX, linuxWayland = true) { false }
        )
    }

    @Test
    fun `linux x11 forces software when hardware acceleration is off`() {
        assertEquals(
            "SOFTWARE",
            skikoRenderApiFor(AutoStartManager.Platform.LINUX, linuxWayland = false) { false }
        )
    }

    @Test
    fun `linux x11 keeps the native renderer when hardware acceleration is on`() {
        assertNull(
            skikoRenderApiFor(AutoStartManager.Platform.LINUX, linuxWayland = false) { true }
        )
    }

    @Test
    fun `macos forces software when hardware acceleration is off`() {
        assertEquals(
            "SOFTWARE",
            skikoRenderApiFor(AutoStartManager.Platform.MACOS, linuxWayland = false) { false }
        )
    }

    @Test
    fun `macos keeps the native renderer when hardware acceleration is on`() {
        assertNull(
            skikoRenderApiFor(AutoStartManager.Platform.MACOS, linuxWayland = false) { true }
        )
    }

    @Test
    fun `other platform keeps the native renderer whatever the preference`() {
        assertNull(
            skikoRenderApiFor(AutoStartManager.Platform.OTHER, linuxWayland = true) { false }
        )
        assertNull(
            skikoRenderApiFor(AutoStartManager.Platform.OTHER, linuxWayland = false) { true }
        )
    }

    @Test
    fun `windows reads the preference exactly once`() {
        assertEquals(1, countPreferenceReads(AutoStartManager.Platform.WINDOWS, linuxWayland = false))
    }

    @Test
    fun `linux wayland never reads the preference`() {
        assertEquals(0, countPreferenceReads(AutoStartManager.Platform.LINUX, linuxWayland = true))
    }

    @Test
    fun `linux x11 reads the preference exactly once`() {
        assertEquals(1, countPreferenceReads(AutoStartManager.Platform.LINUX, linuxWayland = false))
    }

    @Test
    fun `macos reads the preference exactly once`() {
        assertEquals(1, countPreferenceReads(AutoStartManager.Platform.MACOS, linuxWayland = false))
    }

    @Test
    fun `other platform never reads the preference`() {
        assertEquals(0, countPreferenceReads(AutoStartManager.Platform.OTHER, linuxWayland = false))
    }

    @Test
    fun `hardware acceleration toggle shows on windows`() {
        assertTrue(showHardwareAccelerationToggle(AutoStartManager.Platform.WINDOWS, linuxWayland = false))
    }

    @Test
    fun `hardware acceleration toggle shows on macos`() {
        assertTrue(showHardwareAccelerationToggle(AutoStartManager.Platform.MACOS, linuxWayland = false))
    }

    @Test
    fun `hardware acceleration toggle shows on linux x11`() {
        assertTrue(showHardwareAccelerationToggle(AutoStartManager.Platform.LINUX, linuxWayland = false))
    }

    @Test
    fun `hardware acceleration toggle hides on linux wayland`() {
        assertFalse(showHardwareAccelerationToggle(AutoStartManager.Platform.LINUX, linuxWayland = true))
    }

    @Test
    fun `hardware acceleration toggle hides on other platform`() {
        assertFalse(showHardwareAccelerationToggle(AutoStartManager.Platform.OTHER, linuxWayland = false))
    }

    private fun countPreferenceReads(platform: AutoStartManager.Platform, linuxWayland: Boolean): Int {
        var reads = 0
        skikoRenderApiFor(platform, linuxWayland) {
            reads++
            false
        }
        return reads
    }

    private fun withTestSettings(block: (PreferencesSettings) -> Unit) {
        val nodeName = "com.usagemonitor.tests.${UUID.randomUUID()}"
        val preferencesNode = Preferences.userRoot().node(nodeName)
        try {
            block(PreferencesSettings(preferencesNode))
        } finally {
            runCatching {
                preferencesNode.removeNode()
                preferencesNode.flush()
            }
        }
    }
}

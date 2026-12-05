package com.usagemonitor

import com.russhwolf.settings.PreferencesSettings

private const val HARDWARE_ACCELERATION_KEY = "hardwareAcceleration"

/**
 * Default `false`: Windows, macOS e Linux X11 desenham por software desde o primeiro arranque.
 * Vale em Windows, macOS e Linux X11 (`skikoRenderApiFor`); no Wayland a chave some e o software é forçado.
 */
internal const val HARDWARE_ACCELERATION_DEFAULT = false

internal fun readPersistedHardwareAcceleration(settings: PreferencesSettings): Boolean {
    return settings.getBoolean(HARDWARE_ACCELERATION_KEY, HARDWARE_ACCELERATION_DEFAULT)
}

internal fun persistHardwareAcceleration(settings: PreferencesSettings, enabled: Boolean) {
    settings.putBoolean(HARDWARE_ACCELERATION_KEY, enabled)
}

/**
 * Valor de `skiko.renderApi` para o arranque, ou `null` para não definir a property.
 * Wayland no Linux força `SOFTWARE`; sem aceleração, Windows usa `SOFTWARE_FAST` e Linux X11/macOS usam `SOFTWARE`.
 * A preferência é lida no máximo uma vez, e só onde ela vale: a leitura de `java.util.prefs`
 * antecede o `StderrCapture` do arranque (`quietPreferencesLog` antes dela).
 */
internal fun skikoRenderApiFor(
    platform: AutoStartManager.Platform,
    linuxWayland: Boolean,
    hardwareAcceleration: () -> Boolean
): String? {
    if (platform == AutoStartManager.Platform.OTHER) return null
    if (platform == AutoStartManager.Platform.LINUX && linuxWayland) return "SOFTWARE"
    if (hardwareAcceleration()) return null
    return if (platform == AutoStartManager.Platform.WINDOWS) "SOFTWARE_FAST" else "SOFTWARE"
}

/**
 * Interruptor da aba Aparência: some no Linux Wayland (#421, o software é forçado) e em sistemas
 * sem suporte. Windows, macOS e Linux X11 mostram a chave.
 */
internal fun showHardwareAccelerationToggle(platform: AutoStartManager.Platform, linuxWayland: Boolean): Boolean {
    return when (platform) {
        AutoStartManager.Platform.WINDOWS, AutoStartManager.Platform.MACOS -> true
        AutoStartManager.Platform.LINUX -> !linuxWayland
        AutoStartManager.Platform.OTHER -> false
    }
}

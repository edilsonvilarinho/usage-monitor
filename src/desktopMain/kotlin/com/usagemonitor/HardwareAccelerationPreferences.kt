package com.usagemonitor

import com.russhwolf.settings.PreferencesSettings

private const val HARDWARE_ACCELERATION_KEY = "hardwareAcceleration"

/**
 * Default `false`: no Windows, o Skiko desenha por software desde o primeiro arranque.
 * Só vale no Windows (`skikoRenderApiFor`); o Linux segue a regra do Wayland.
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
 * Wayland no Linux força `SOFTWARE`; Windows sem aceleração força `SOFTWARE_FAST`.
 * A preferência só é lida no Windows: nas outras plataformas, a leitura de
 * `java.util.prefs` antecederia o `StderrCapture` do arranque.
 */
internal fun skikoRenderApiFor(
    platform: AutoStartManager.Platform,
    linuxWayland: Boolean,
    hardwareAcceleration: () -> Boolean
): String? {
    return when {
        platform == AutoStartManager.Platform.LINUX && linuxWayland -> "SOFTWARE"
        platform == AutoStartManager.Platform.WINDOWS && !hardwareAcceleration() -> "SOFTWARE_FAST"
        else -> null
    }
}

/** Interruptor da aba Aparência: só no Windows, a única plataforma em que a preferência vale. */
internal fun showHardwareAccelerationToggle(platform: AutoStartManager.Platform): Boolean {
    return platform == AutoStartManager.Platform.WINDOWS
}

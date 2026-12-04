package com.usagemonitor.presentation

import androidx.compose.ui.graphics.Color
import com.usagemonitor.presentation.ui.components.paceMarkerColor
import com.usagemonitor.presentation.ui.theme.AppThemePreset
import com.usagemonitor.presentation.ui.theme.darkAppAccents
import com.usagemonitor.presentation.ui.theme.lightAppAccents
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A marca de ritmo (#708) precisa de 3:1 contra o que está embaixo dela em
 * todo preset: preenchimento de cada tom, trilho vazio e anel de 1dp.
 */
class PaceMarkerContrastTest {

    @Test
    fun `pace marker keeps three to one against every surface under it in every preset`() {
        for (preset in AppThemePreset.entries) {
            val accents = if (preset.isDark) darkAppAccents else lightAppAccents
            val critical = if (preset.isDark) DARK_CRITICAL else LIGHT_CRITICAL
            val undersides = listOf(
                "tom NEUTRAL" to preset.muted,
                "tom OK" to accents.cacheRead,
                "tom WARNING" to accents.cacheWrite,
                "tom CRITICAL" to critical,
                "tom INFO" to preset.primary,
                "trilho" to preset.raised,
                "anel" to preset.border
            )
            for ((name, under) in undersides) {
                val marker = paceMarkerColor(under, preset.foreground, preset.background)
                val ratio = contrastRatio(marker, under)
                assertTrue(
                    ratio >= MINIMUM_RATIO,
                    "Marca de ritmo com razão $ratio sobre $name no preset ${preset.name} (mínimo $MINIMUM_RATIO)."
                )
            }
        }
    }

    @Test
    fun `pace marker picks the candidate with the larger contrast, whichever side it is on`() {
        val white = Color(0xFFFFFFFF)
        val black = Color(0xFF000000)
        val nearBlack = Color(0xFF202020)
        val paleGray = Color(0xFFEEEEEE)

        assertTrue(
            paceMarkerColor(under = black, light = white, dark = nearBlack) == white,
            "Sobre fundo preto a marca deveria ser o candidato claro."
        )
        assertTrue(
            paceMarkerColor(under = white, light = paleGray, dark = black) == black,
            "Sobre fundo branco a marca deveria ser o candidato escuro."
        )
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val first = relativeLuminance(a)
        val second = relativeLuminance(b)
        val lighter = maxOf(first, second)
        val darker = minOf(first, second)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Double): Double {
            return if (channel <= 0.03928) {
                channel / 12.92
            } else {
                ((channel + 0.055) / 1.055).pow(2.4)
            }
        }
        return 0.2126 * linearize(color.red.toDouble()) +
            0.7152 * linearize(color.green.toDouble()) +
            0.0722 * linearize(color.blue.toDouble())
    }

    private companion object {
        const val MINIMUM_RATIO = 3.0

        /** Mesmo vermelho de `AppTheme.kt` (`DarkCritical`); privado lá, por isso repetido aqui. */
        val DARK_CRITICAL = Color(0xFFE86A6A)

        /** Mesmo vermelho de `AppTheme.kt` (`LightCritical`). */
        val LIGHT_CRITICAL = Color(0xFFB3261E)
    }
}

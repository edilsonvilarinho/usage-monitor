package com.usagemonitor.presentation.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.presentation.ui.HudFullScreenMode
import com.usagemonitor.presentation.ui.localized
import com.usagemonitor.presentation.ui.theme.AppSpacing
import com.usagemonitor.presentation.ui.theme.AppThemePreset

/**
 * Aba Aparência (issue #399, direção X1): o que a janela mostra. Saiu da antiga
 * aba Geral, onde as 26 paletas empurravam Sistema e Diagnóstico para fora da
 * primeira tela.
 */
@Composable
internal fun AppearanceSettingsTab(
    currentTheme: AppThemePreset,
    currentLanguage: AppLanguage,
    windowOpacityPercent: Int,
    windowOpacityEnabled: Boolean,
    uiScalePercent: Int,
    reducedMotion: Boolean,
    onThemeChange: (AppThemePreset) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onWindowOpacityChange: (Int) -> Unit,
    onUiScaleChange: (Int) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit,
    /** Padrão ligada: é o comportamento sem preferência gravada. */
    hardwareAcceleration: Boolean = true,
    /** Falso fora do Windows: a preferência não vale ali, então o interruptor some. */
    showHardwareAcceleration: Boolean = false,
    onHardwareAccelerationChange: (Boolean) -> Unit = {},
    /** Em tela cheia (HUD no Windows): manter é o comportamento sem preferência gravada. */
    hudFullScreenMode: HudFullScreenMode = HudFullScreenMode.KEEP,
    /** Falso fora do Windows: o controle nem existe na aba. */
    hudFullScreenSupported: Boolean = false,
    onHudFullScreenModeChange: (HudFullScreenMode) -> Unit = {},
    /**
     * A prévia da barra HUD (#399, direção X10). Slot porque o notch mora em
     * `desktopMain`; `null` (testes, geradores de captura) não desenha o painel.
     */
    preview: (@Composable () -> Unit)? = null
) {
    val isPt = currentLanguage == AppLanguage.PT

    // No topo, antes dos controles: o que muda embaixo se vê aqui sem fechar as
    // Configurações para olhar a HUD.
    if (preview != null) {
        AppDataSurfaceFlush(
            header = { AppSectionHeader(title = if (isPt) "Prévia da barra HUD" else "HUD bar preview") }
        ) {
            AppDataRow(showDivider = false) {
                Box(modifier = Modifier.weight(1f)) { preview() }
            }
        }
    }

    AppDataSurfaceFlush(
        header = { AppSectionHeader(title = if (isPt) "Tema e idioma" else "Theme and language") }
    ) {
        AppDataRow {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isPt) "Tema" else "Theme",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isPt) {
                        "Escolha uma das treze paletas claras ou treze escuras."
                    } else {
                        "Choose one of thirteen light or thirteen dark palettes."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ThemePresetPicker(
                    selected = currentTheme,
                    language = currentLanguage,
                    onSelect = onThemeChange,
                    modifier = Modifier.padding(top = AppSpacing.sm)
                )
            }
        }
        SettingsOptionRow(label = if (isPt) "Idioma" else "Language", showDivider = false) {
            LanguageSelector(
                currentLanguage = currentLanguage,
                onLanguageChange = onLanguageChange
            )
        }
    }

    // Painel separado do tema: estes três mudam o desenho de todas as janelas, e
    // não a paleta.
    AppDataSurfaceFlush(
        header = { AppSectionHeader(title = if (isPt) "Janela" else "Window") }
    ) {
        WindowOpacitySlider(
            percent = windowOpacityPercent,
            language = currentLanguage,
            enabled = windowOpacityEnabled,
            onPercentChange = onWindowOpacityChange
        )
        UiScaleSlider(
            percent = uiScalePercent,
            language = currentLanguage,
            onPercentChange = onUiScaleChange
        )
        if (hudFullScreenSupported) {
            HudFullScreenControl(
                mode = hudFullScreenMode,
                language = currentLanguage,
                onModeChange = onHudFullScreenModeChange
            )
        }
        ReducedMotionToggle(
            enabled = reducedMotion,
            language = currentLanguage,
            onToggle = onReducedMotionChange,
            showDivider = showHardwareAcceleration
        )
        if (showHardwareAcceleration) {
            HardwareAccelerationToggle(
                enabled = hardwareAcceleration,
                language = currentLanguage,
                onToggle = onHardwareAccelerationChange,
                showDivider = false
            )
        }
    }
}

const val HUD_FULL_SCREEN_SEGMENTED_TEST_TAG = "hudFullScreenSegmented"

/** Controle Em tela cheia: três modos e, abaixo, o que cada um faz em palavras. */
@Composable
private fun HudFullScreenControl(
    mode: HudFullScreenMode,
    language: AppLanguage,
    onModeChange: (HudFullScreenMode) -> Unit
) {
    val modes = listOf(HudFullScreenMode.KEEP, HudFullScreenMode.RETRACT, HudFullScreenMode.HIDE)
    val labels = listOf(
        localized(language, "Manter", "Keep"),
        localized(language, "Recolher", "Fold"),
        localized(language, "Esconder", "Hide")
    )
    val states = listOf(
        localized(language, "Manter: a HUD fica por cima da tela cheia.", "Keep: the HUD stays on top of the full-screen app."),
        localized(language, "Recolher: a HUD vira faixa na borda; o ponteiro abre.", "Fold: the HUD becomes a strip on the edge; the pointer opens it."),
        localized(language, "Esconder: sem faixa e sem alça; os avisos esperam a saída.", "Hide: no strip and no handle; alerts wait until you leave full screen.")
    )
    val selected = modes.indexOf(mode)
    // Linha de dado do painel: o mesmo recuo e a mesma divisória de Tamanho da interface.
    AppDataRow {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = localized(language, "Em tela cheia", "In full screen"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = localized(
                    language,
                    "Vale quando um app ocupa a tela inteira. A HUD de outro monitor não muda.",
                    "Applies when an app takes the whole screen. The HUD on another monitor does not change."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AppSegmentedControl(
                options = labels.map { AppSegment(label = it) },
                selectedIndex = selected,
                onSelect = { onModeChange(modes[it]) },
                modifier = Modifier.padding(top = AppSpacing.sm).testTag(HUD_FULL_SCREEN_SEGMENTED_TEST_TAG)
            )
            Text(
                text = states[selected],
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = AppSpacing.sm)
            )
        }
    }
}

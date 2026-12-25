package com.usagemonitor

import com.russhwolf.settings.PreferencesSettings
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.presentation.ui.HudFullScreenMode
import java.util.UUID
import java.util.prefs.Preferences
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HudWindowPreferencesTest {

    /** Sem gravação o notch mora no monitor padrão, que é o comportamento anterior. */
    @Test
    fun `hud screen is absent until the notch is dropped on a monitor`() {
        withTestSettings { settings ->
            assertEquals(PersistedHudScreen(id = null, bounds = null), readPersistedHudScreen(settings))
        }
    }

    /** Id **e** limites: o Windows renumera ao reconectar, os limites acham o mesmo monitor. */
    @Test
    fun `hud screen round trips id and bounds, negative origin included`() {
        withTestSettings { settings ->
            val left = ScreenWorkArea((-1280).dp, 0.dp, DpSize(1280.dp, 1024.dp))
            persistHudScreen(settings, ScreenInfo(id = "DISPLAY3", bounds = left, workArea = left))

            assertEquals(PersistedHudScreen(id = "DISPLAY3", bounds = left), readPersistedHudScreen(settings))
        }
    }

    @Test
    fun `hud screen bounds without measurement are not written`() {
        withTestSettings { settings ->
            persistHudScreen(settings, ScreenInfo(id = "x", bounds = ScreenWorkArea.Unknown, workArea = ScreenWorkArea.Unknown))

            assertEquals(PersistedHudScreen(id = null, bounds = null), readPersistedHudScreen(settings))
        }
    }

    @Test
    fun `read persisted hud position is absent before the pill is ever dragged`() {
        withTestSettings { settings ->
            assertNull(readPersistedHudPosition(settings))
        }
    }

    @Test
    fun `persist and read hud position round trips both axes`() {
        withTestSettings { settings ->
            persistHudPosition(settings, xDp = 1046f, yDp = 704f)

            assertEquals(PersistedHudPosition(xDp = 1046, yDp = 704), readPersistedHudPosition(settings))
        }
    }

    @Test
    fun `persist hud position rounds fractional coordinates`() {
        withTestSettings { settings ->
            persistHudPosition(settings, xDp = 1045.6f, yDp = 703.4f)

            assertEquals(PersistedHudPosition(xDp = 1046, yDp = 703), readPersistedHudPosition(settings))
        }
    }

    /**
     * `Dp.Unspecified` chega aqui como `NaN`. Arredondá-lo poria a janela em
     * zero na abertura seguinte — um canto que ninguém escolheu.
     */
    @Test
    fun `persist hud position ignores coordinates without measurement`() {
        withTestSettings { settings ->
            persistHudPosition(settings, xDp = Float.NaN, yDp = 704f)

            assertNull(readPersistedHudPosition(settings))
        }
    }

    @Test
    fun `persist hud position overwrites the previous corner`() {
        withTestSettings { settings ->
            persistHudPosition(settings, xDp = 1046f, yDp = 0f)
            persistHudPosition(settings, xDp = 0f, yDp = 704f)

            assertEquals(PersistedHudPosition(xDp = 0, yDp = 704), readPersistedHudPosition(settings))
        }
    }

    /** Meia posição não é posição: um eixo herdado e o outro default é um canto arbitrário. */
    @Test
    fun `half a stored position reads as absent`() {
        withTestSettings { settings ->
            settings.putString("hudWindowX", "1046")

            assertNull(readPersistedHudPosition(settings))
        }
    }

    private val screen = ScreenWorkArea(x = 0.dp, y = 0.dp, size = DpSize(1920.dp, 1080.dp))

    @Test
    fun `placement defaults to the top edge near the right`() {
        withTestSettings { settings ->
            assertEquals(HudPlacement.Default, readPersistedHudPlacement(settings, screen))
        }
    }

    @Test
    fun `placement round trips edge and fraction`() {
        withTestSettings { settings ->
            persistHudPlacement(settings, HudPlacement(HudEdge.LEFT, 0.3f))

            assertEquals(HudPlacement(HudEdge.LEFT, 0.3f), readPersistedHudPlacement(settings, screen))
        }
    }

    /** Quem já tinha arrastado a pílula não perde a escolha com o desenho novo. */
    @Test
    fun `legacy pill position migrates once to the nearest edge`() {
        withTestSettings { settings ->
            persistHudPosition(settings, xDp = 1700f, yDp = 1040f)

            val migrated = readPersistedHudPlacement(settings, screen)

            assertEquals(HudEdge.BOTTOM, migrated.edge)
            assertNull(readPersistedHudPosition(settings))
            assertEquals(migrated, readPersistedHudPlacement(settings, screen))
        }
    }

    @Test
    fun `half written placement is ignored`() {
        withTestSettings { settings ->
            settings.putString("hudEdge", "RIGHT")

            assertEquals(HudPlacement.Default, readPersistedHudPlacement(settings, screen))
        }
    }

    /** Issue #400: quem atualiza não vê a HUD recolher sozinha; o alfinete grava a escolha. */
    @Test
    fun `auto retract starts off and round trips the toggle`() {
        withTestSettings { settings ->
            assertEquals(false, readHudAutoRetract(settings))
            persistHudAutoRetract(settings, true)
            assertEquals(true, readHudAutoRetract(settings))
            persistHudAutoRetract(settings, false)
            assertEquals(false, readHudAutoRetract(settings))
        }
    }

    /** Issue #619: o modo flutuante nasce desligado; quem atualiza continua com o notch encaixado. */
    @Test
    fun `hud floating starts off and round trips the toggle`() {
        withTestSettings { settings ->
            assertEquals(false, readHudFloating(settings))
            persistHudFloating(settings, true)
            assertEquals(true, readHudFloating(settings))
            persistHudFloating(settings, false)
            assertEquals(false, readHudFloating(settings))
        }
    }

    /** Issue #619: sem centro gravado a janela flutuante nunca foi posta solta, e nasce no notch atual. */
    @Test
    fun `hud float center is absent until the floating window is dropped`() {
        withTestSettings { settings ->
            assertNull(readHudFloatCenter(settings))
        }
    }

    /** Issue #619: o centro é em px de tela, os dois eixos juntos. */
    @Test
    fun `persist and read hud float center round trips both axes`() {
        withTestSettings { settings ->
            persistHudFloatCenter(settings, xPx = 1046f, yPx = 704f)

            assertEquals(HudFloatCenter(xPx = 1046, yPx = 704), readHudFloatCenter(settings))
        }
    }

    @Test
    fun `persist hud float center rounds fractional pixels`() {
        withTestSettings { settings ->
            persistHudFloatCenter(settings, xPx = 1045.6f, yPx = 703.4f)

            assertEquals(HudFloatCenter(xPx = 1046, yPx = 703), readHudFloatCenter(settings))
        }
    }

    /** Coordenada sem medida não é gravada: o mesmo motivo de [persistHudPosition]. */
    @Test
    fun `persist hud float center ignores coordinates without measurement`() {
        withTestSettings { settings ->
            persistHudFloatCenter(settings, xPx = Float.NaN, yPx = 704f)

            assertNull(readHudFloatCenter(settings))
        }
    }

    /** Meia posição não é posição, como em [readPersistedHudPosition]. */
    @Test
    fun `half a stored hud float center reads as absent`() {
        withTestSettings { settings ->
            settings.putString("hudFloatX", "1046")

            assertNull(readHudFloatCenter(settings))
        }
    }

    /** Issue #576: contas minimizadas são um texto só, em ordem de publicação; nasce vazio. */
    @Test
    fun `minimized hud accounts start empty and round trip through one preference`() {
        withTestSettings { settings ->
            val codex = UsageTargetKey.forSource(ApiSource.CODEX)
            val anthropicA = UsageTargetKey(ApiSource.ANTHROPIC, "profile-a")
            assertEquals(emptySet(), readHudMinimizedAccounts(settings))

            persistHudMinimizedAccounts(settings, setOf(codex, anthropicA))

            assertEquals("ANTHROPIC:profile-a,CODEX", settings.getStringOrNull("hudMinimizedAccounts"))
            assertEquals(setOf(codex, anthropicA), readHudMinimizedAccounts(settings))
        }
    }

    /** Entrada que não é conta conhecida pelo formato é ignorada na leitura, sem derrubar as válidas. */
    @Test
    fun `unknown entries in the minimized hud accounts preference are ignored`() {
        withTestSettings { settings ->
            settings.putString("hudMinimizedAccounts", "FOO,CODEX,,")

            assertEquals(setOf(UsageTargetKey.forSource(ApiSource.CODEX)), readHudMinimizedAccounts(settings))
        }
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

    /** Nasce em `KEEP`: quem atualiza o app não vê a HUD mudar sozinha. */
    @Test
    fun `full screen mode is keep until chosen`() {
        withTestSettings { settings ->
            assertEquals(HudFullScreenMode.KEEP, readHudFullScreenMode(settings))
        }
    }

    @Test
    fun `full screen mode round trips every chosen value`() {
        withTestSettings { settings ->
            HudFullScreenMode.entries.forEach { mode ->
                persistHudFullScreenMode(settings, mode)
                assertEquals(mode, readHudFullScreenMode(settings))
            }
        }
    }

    /** Valor gravado desconhecido (versão futura, arquivo corrompido) lê `KEEP`, nunca esconde a HUD. */
    @Test
    fun `unknown stored full screen mode reads as keep`() {
        withTestSettings { settings ->
            settings.putString("hudFullScreenMode", "MINIMIZE")

            assertEquals(HudFullScreenMode.KEEP, readHudFullScreenMode(settings))
        }
    }
}

package com.usagemonitor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import com.usagemonitor.presentation.ui.components.AppAnimatedNumber
import androidx.compose.material3.Text
import com.usagemonitor.presentation.ui.components.AppStateCrossfade
import com.usagemonitor.presentation.ui.theme.AppMotion
import com.usagemonitor.presentation.ui.components.AppExpandable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.usagemonitor.domain.entity.MAX_UI_SCALE_PERCENT
import com.usagemonitor.domain.entity.MIN_UI_SCALE_PERCENT
import com.usagemonitor.domain.entity.UI_SCALE_STEP_PERCENT
import com.usagemonitor.presentation.ui.components.AppBanner
import com.usagemonitor.presentation.ui.components.AppButton
import com.usagemonitor.presentation.ui.components.AppEmptyState
import com.usagemonitor.presentation.ui.components.AppErrorState
import com.usagemonitor.presentation.ui.components.AppLoadingState
import com.usagemonitor.presentation.ui.components.AppProgressTrack
import com.usagemonitor.presentation.ui.components.AppStatusIndicator
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.theme.AppMotionPolicy
import com.usagemonitor.presentation.ui.theme.AppTheme
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AppStatesTest {

    @Test
    fun `o aviso mostra titulo descricao e acao`() = runDesktopComposeUiTest {
        var retried = 0
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(700.dp).height(200.dp)) {
                    AppBanner(
                        title = "Anthropic — Padrão",
                        description = "Limite de requisições atingido.",
                        tone = AppTone.WARNING,
                        action = {
                            AppButton(label = "Tentar de novo", onClick = { retried += 1 })
                        }
                    )
                }
            }
        }

        onNodeWithText("Anthropic — Padrão").assertIsDisplayed()
        onNodeWithText("Limite de requisições atingido.").assertIsDisplayed()
        onNodeWithText("Tentar de novo").performClick()

        assertEquals(1, retried)
    }

    /** Cor não informa sozinha: o estado sempre carrega a palavra. */
    @Test
    fun `o indicador nomeia o estado`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(400.dp).height(120.dp)) {
                    AppStatusIndicator(label = "Desconectado", tone = AppTone.NEUTRAL)
                }
            }
        }

        onNodeWithText("Desconectado").assertIsDisplayed()
    }

    /** Cota estourada não pode desenhar barra além da própria largura. */
    @Test
    fun `a barra aceita fracao acima de um sem quebrar`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(400.dp).height(60.dp)) {
                    AppProgressTrack(fraction = 1.8f, tone = AppTone.CRITICAL)
                }
            }
        }
    }

    @Test
    fun `o estado vazio e o de carga mostram a mensagem`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(700.dp).height(500.dp)) {
                    AppEmptyState(message = "Nenhum turno nesta janela.")
                }
            }
        }

        onNodeWithText("Nenhum turno nesta janela.").assertIsDisplayed()
    }

    @Test
    fun `a carga mostra o rotulo sem animacao infinita`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(700.dp).height(400.dp)) {
                    AppLoadingState(message = "Carregando dados das APIs…")
                }
            }
        }

        // Chegar aqui já prova o essencial: `waitForIdle` retornou, então a
        // primitiva de carga não deixou animação pendente.
        onNodeWithText("Carregando dados das APIs…").assertIsDisplayed()
    }

    @Test
    fun `o erro oferece o caminho de volta`() = runDesktopComposeUiTest {
        var retried = 0
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(700.dp).height(400.dp)) {
                    AppErrorState(
                        message = "Erro ao carregar histórico",
                        retryLabel = "Tentar novamente",
                        onRetry = { retried += 1 }
                    )
                }
            }
        }

        onNodeWithText("Erro ao carregar histórico").assertIsDisplayed()
        onNodeWithText("Tentar novamente").performClick()

        assertEquals(1, retried)
    }

    /**
     * A barra tem de mostrar cor em **toda** a faixa do slider de escala.
     *
     * O defeito da issue #83 era de pintura, não de layout: o `Modifier.border`
     * arredondava o traço para cima (`ceil(width.toPx())`) e o desenhava por
     * cima dos filhos, e num trilho de 4dp o anel de 2px cobria os 4px inteiros
     * a 105% e a 110%. `boundsInRoot` devolvia a altura cheia nas duas escalas —
     * um teste de layout passaria com a barra cega. Por isso a medida é o
     * **bitmap** da cena.
     *
     * A comparação é entre duas renderizações — fração 0 e fração 1 — em vez de
     * casar uma cor exata: assim o teste não fica preso a `AppAccents` nem ao
     * tema, e continua valendo se a paleta mudar.
     *
     * A grade inteira é percorrida de propósito. O defeito morava em duas
     * posições específicas do slider, e uma escala amostrada passaria.
     */
    @Test
    fun `o preenchimento da barra sobrevive a toda a faixa de escala`() {
        var percent = MIN_UI_SCALE_PERCENT
        while (percent <= MAX_UI_SCALE_PERCENT) {
            val empty = renderTrack(uiScalePercent = percent, fraction = 0f)
            val full = renderTrack(uiScalePercent = percent, fraction = 1f)
            val painted = countDifferences(empty, full)

            // Meia linha da largura do trilho: acima de qualquer sobra de
            // antialiasing e bem abaixo do valor real, que é a largura interna
            // vezes a altura interna. Com o defeito o valor é exatamente zero.
            val minimum = TRACK_WIDTH_DP * percent / 100 / 2
            assertTrue(
                painted > minimum,
                "Escala $percent%: a barra cheia mudou só $painted px (mínimo $minimum)"
            )

            percent += UI_SCALE_STEP_PERCENT
        }
    }

    /**
     * A marca de ritmo (issue #327) é só pintura, então só bitmap a pega: ela
     * muda pixels **apenas** na coluna da fração pedida, e na altura inteira do
     * trilho — não nos 2px internos que o padding deixa ao preenchimento.
     */
    @Test
    fun `a marca de ritmo pinta so a coluna da fracao e ocupa a altura do trilho`() {
        val plain = renderTrack(uiScalePercent = 100, fraction = 0.2f)
        val marked = renderTrack(uiScalePercent = 100, fraction = 0.2f, marker = 0.6f)

        val columns = mutableSetOf<Int>()
        val rows = mutableSetOf<Int>()
        for (y in 0 until minOf(plain.height, marked.height)) {
            for (x in 0 until minOf(plain.width, marked.width)) {
                if (plain[x, y] != marked[x, y]) {
                    columns += x
                    rows += y
                }
            }
        }

        val expected = (TRACK_WIDTH_DP * 0.6f).toInt()
        assertTrue(columns.isNotEmpty(), "A marca não pintou nada")
        assertTrue(columns.all { x -> x in (expected - 2)..(expected + 2) }, "Colunas pintadas: $columns")
        assertEquals(TRACK_HEIGHT_PX, rows.size, "Linhas pintadas: $rows")
    }

    /**
     * A marca dentro do preenchimento (#708) tem de se ver sobre ele: o pixel da
     * marca contrasta no mínimo 3:1 com o pixel do preenchimento logo ao lado.
     * A marca de 2dp em `0.4` ocupa as colunas 119 e 120; a coluna 117 é fill puro.
     */
    @Test
    fun `a marca de ritmo dentro do preenchimento contrasta 3 para 1 com ele`() {
        val pixels = renderTrack(uiScalePercent = 100, fraction = 0.8f, marker = 0.4f)
        val markerX = (TRACK_WIDTH_DP * 0.4f).toInt()
        val fillX = markerX - 3
        val y = TRACK_HEIGHT_PX / 2

        val ratio = contrastRatio(pixels[markerX, y], pixels[fillX, y])

        assertTrue(ratio >= 3.0, "Marca com razão $ratio sobre o preenchimento (mínimo 3.0)")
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
            return if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red.toDouble()) +
            0.7152 * linearize(color.green.toDouble()) +
            0.0722 * linearize(color.blue.toDouble())
    }

    /**
     * A barra anima a largura, mas tem de **chegar**: depois do idle, o bitmap de
     * uma barra que foi de 20% a 70% é o mesmo de uma que nasceu em 70%. Uma mola
     * que parasse perto do alvo, ou uma animação que nunca terminasse, apareceria
     * aqui como pixels diferentes — ou como `waitForIdle` sem voltar.
     */
    @Test
    fun `a barra animada assenta exatamente no valor novo`() {
        val settled = renderTrack(uiScalePercent = 100, fraction = 0.7f)
        lateinit var animated: PixelMap
        runDesktopComposeUiTest {
            var fraction by mutableStateOf(0.2f)
            setContent {
                AppTheme(isDark = true) {
                    Box(modifier = Modifier.width(TRACK_WIDTH_DP.dp).height(40.dp)) {
                        AppProgressTrack(fraction = fraction, tone = AppTone.CRITICAL)
                    }
                }
            }
            waitForIdle()
            fraction = 0.7f
            waitForIdle()
            animated = captureToImage().toPixelMap()
        }

        assertEquals(0, countDifferencesOffCorners(settled, animated))
    }

    /**
     * O número desliza, mas depois do idle sobra **um** nó com o valor novo: o
     * antigo saiu da árvore. Dois nós com o mesmo papel quebrariam todo
     * `onNodeWithText` das suítes do card.
     */
    @Test
    fun `o numero animado termina com um so no no valor novo`() = runDesktopComposeUiTest {
        var value by mutableStateOf("41%")
        setContent {
            AppTheme(isDark = true) {
                AppAnimatedNumber(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        onNodeWithText("41%").assertIsDisplayed()
        value = "68%"
        waitForIdle()

        onNodeWithText("68%").assertIsDisplayed()
        onNodeWithText("41%").assertDoesNotExist()
    }

    /**
     * Regressão do defeito do dashboard e do histórico: a lambda do
     * `AnimatedContent` ignorava o argumento, e no meio da transição os **dois**
     * slots desenhavam o estado novo. Aqui, um quadro depois da troca, o slot que
     * sai ainda mostra o estado antigo; e depois do idle só o novo sobra.
     */
    @Test
    fun `a troca de estado mantem o estado antigo no slot que sai`() = runDesktopComposeUiTest {
        mainClock.autoAdvance = false
        var state by mutableStateOf<Any>("carregando")
        setContent {
            AppTheme(isDark = true) {
                AppStateCrossfade(state = state) { current ->
                    Text(if (current is String) "Carregando" else "Dados: $current")
                }
            }
        }
        mainClock.advanceTimeByFrame()
        onNodeWithText("Carregando").assertExists()

        state = 42
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(AppMotion.exit.toLong() / 2)

        onNodeWithText("Carregando").assertExists()
        onNodeWithText("Dados: 42").assertExists()

        mainClock.autoAdvance = true
        waitForIdle()
        onNodeWithText("Carregando").assertDoesNotExist()
        onNodeWithText("Dados: 42").assertExists()
    }

    /**
     * O bloco recolhido sai da composição depois da saída animada, como o
     * `if (expanded)` de antes: gráfico escondido não pode continuar na árvore.
     */
    @Test
    fun `o bloco recolhido sai da arvore depois de fechar`() = runDesktopComposeUiTest {
        var expanded by mutableStateOf(false)
        setContent {
            AppTheme(isDark = true) {
                AppExpandable(expanded) {
                    Text("Detalhe avançado")
                }
            }
        }

        onNodeWithText("Detalhe avançado").assertDoesNotExist()
        expanded = true
        waitForIdle()
        onNodeWithText("Detalhe avançado").assertIsDisplayed()
        expanded = false
        waitForIdle()
        onNodeWithText("Detalhe avançado").assertDoesNotExist()
    }

    /** Com "Reduzir animações" a barra salta para o valor no primeiro quadro. */
    @Test
    fun `com movimento reduzido a barra troca no mesmo quadro`() {
        val settled = renderTrack(uiScalePercent = 100, fraction = 0.7f)
        lateinit var reduced: PixelMap
        runDesktopComposeUiTest {
            mainClock.autoAdvance = false
            var fraction by mutableStateOf(0.2f)
            setContent {
                AppTheme(isDark = true, motion = AppMotionPolicy.Reduced) {
                    Box(modifier = Modifier.width(TRACK_WIDTH_DP.dp).height(40.dp)) {
                        AppProgressTrack(fraction = fraction, tone = AppTone.CRITICAL)
                    }
                }
            }
            mainClock.advanceTimeByFrame()
            fraction = 0.7f
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeByFrame()
            reduced = captureToImage().toPixelMap()
        }

        assertEquals(0, countDifferencesOffCorners(settled, reduced))
    }

    private fun renderTrack(uiScalePercent: Int, fraction: Float, marker: Float? = null): PixelMap {
        lateinit var pixels: PixelMap
        runDesktopComposeUiTest {
            setContent {
                AppTheme(isDark = true, uiScalePercent = uiScalePercent) {
                    Box(modifier = Modifier.width(TRACK_WIDTH_DP.dp).height(40.dp)) {
                        AppProgressTrack(fraction = fraction, tone = AppTone.CRITICAL, marker = marker)
                    }
                }
            }
            pixels = captureToImage().toPixelMap()
        }
        return pixels
    }

    /**
     * Como [countDifferences], mas sem os quatro pixels de canto do trilho. O
     * recorte arredondado os pinta com antialiasing, e o alfa deles varia com o
     * número de quadros compostos sobre a cena -- uma cena que animou desenhou
     * mais quadros que a que nasceu parada. O que o teste afirma é a largura do
     * preenchimento, e ela não passa por canto nenhum.
     */
    private fun countDifferencesOffCorners(a: PixelMap, b: PixelMap): Int {
        val lastX = TRACK_WIDTH_DP - 1
        var different = 0
        for (y in 0 until minOf(a.height, b.height)) {
            for (x in 0 until minOf(a.width, b.width)) {
                val isCorner = (x == 0 || x == lastX) && (y == 0 || y == TRACK_HEIGHT_PX - 1)
                if (!isCorner && a[x, y] != b[x, y]) {
                    different += 1
                }
            }
        }
        return different
    }

    private fun countDifferences(a: PixelMap, b: PixelMap): Int {
        var different = 0
        for (y in 0 until minOf(a.height, b.height)) {
            for (x in 0 until minOf(a.width, b.width)) {
                if (a[x, y] != b[x, y]) {
                    different += 1
                }
            }
        }
        return different
    }

    private companion object {
        const val TRACK_WIDTH_DP = 300

        /** 4dp a escala 100: os testes que a usam renderizam sem escala. */
        const val TRACK_HEIGHT_PX = 4
    }
}

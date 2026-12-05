package com.usagemonitor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.usagemonitor.domain.entity.AnalysisPeriod
import com.usagemonitor.domain.entity.AnalysisPeriodBar
import com.usagemonitor.domain.entity.AnalysisPeriodSummary
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.SessionAnalysis
import com.usagemonitor.presentation.AnalysisFixture
import com.usagemonitor.presentation.ui.ANALYSIS_HOURS_CHART_TAG
import com.usagemonitor.presentation.ui.ANALYSIS_HOURS_TOOLTIP_TAG
import com.usagemonitor.presentation.ui.ANALYSIS_LIVE_TAG
import com.usagemonitor.presentation.ui.ANALYSIS_SPEED_STRIP_TAG
import com.usagemonitor.presentation.ui.PACE_DIAGONAL_TAG
import com.usagemonitor.presentation.ui.AnalysisContent
import com.usagemonitor.presentation.viewmodel.AnalysisUiState
import com.usagemonitor.presentation.viewmodel.CliExportOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** Análise do período escolhido no seletor: a fixture com a semanal do período e as barras dele. */
private fun analysisFor(period: AnalysisPeriod): SessionAnalysis = AnalysisFixture.analysis.copy(
    period = period,
    weeklySummary = if (period == AnalysisPeriod.DAYS_30) AnalysisPeriodSummary(windowCount = 4, exhaustedCount = 1, meanPeakPercent = 62) else null,
    periodBars = List(4) { index -> AnalysisPeriodBar(start = AnalysisFixture.now - ((4 - index) * 7).days,peakPercent = 40 + index, current = index == 3) }
)

/** Janela "Análise": painel único ao vivo (rodada AD, AD1) e o PDF (B21b). */
@OptIn(ExperimentalTestApi::class)
class AnalysisScreenTest {

    /** #538, A05b: o seletor pede o período à tela; o título das barras e o resumo vêm do período escolhido. */
    @Test
    fun `choosing 30 d asks for that period and shows its bar title and summary`() = runDesktopComposeUiTest(width = 1100, height = 900) {
        val requested = mutableListOf<AnalysisPeriod>()
        var period by mutableStateOf(AnalysisPeriod.NOW)
        setContent {
            ScreenTestTheme {
                Box(Modifier.size(1000.dp, 860.dp)) {
                    AnalysisContent(
                        state = AnalysisUiState.Success(analysisFor(period)),
                        accountLabel = "Anthropic · Padrão",
                        language = AppLanguage.PT,
                        period = period,
                        onSelectPeriod = { chosen ->
                            requested += chosen
                            period = chosen
                        }
                    )
                }
            }
        }
        onNodeWithText("30 d").performClick()
        assertEquals(listOf(AnalysisPeriod.DAYS_30), requested)
        onNodeWithText("Pico por semana · 30 d").performScrollTo().assertIsDisplayed()
        onNodeWithText("4 semanas anteriores · 1 de 4 esgotaram · pico médio 62 %").performScrollTo().assertIsDisplayed()
    }

    /**
     * briefing §1-§4 (m2:77-82, 141-167): cada card traz cabeçalho com veredito, gráfico com rótulo direto,
     * chip de janelas anteriores e a faixa de três números. A frase do veredito, a legenda, o comparador e os
     * fatos saíram do card (briefing §1).
     */
    @Test
    fun `window card shows verdict, direct chart labels and the three-number strip`() = runDesktopComposeUiTest(width = 1100, height = 900) {
        setContent {
            ScreenTestTheme {
                Box(Modifier.size(1000.dp, 860.dp)) {
                    AnalysisContent(
                        state = AnalysisUiState.Success(analysisFor(AnalysisPeriod.HOURS_24)),
                        accountLabel = "Anthropic · Padrão",
                        language = AppLanguage.PT
                    )
                }
            }
        }

        onNodeWithText("Análise · Anthropic · Padrão").assertIsDisplayed()
        // 12:30:00 BRT da fixture; sem o botão "Atualizar".
        onNodeWithTag(ANALYSIS_LIVE_TAG).assertIsDisplayed()
        onNodeWithText("Ao vivo · 12:30:00").assertIsDisplayed()
        onNodeWithText("Atualizar").assertDoesNotExist()
        // briefing §1 (m2:77-82): uma diagonal por card, nas duas janelas.
        onAllNodesWithTag(PACE_DIAGONAL_TAG).assertCountEquals(2)
        // briefing §1 (m2:78): veredito "cabe até o reinício" no cabeçalho; 5h projeta 83 %, semanal 55 %, ambas abaixo de 100 %.
        onAllNodesWithText("cabe até o reinício").assertCountEquals(2)
        // briefing §2 (m2:216): rótulo na ponta da projeção, "projeção N %".
        onNodeWithText("projeção 83 %").assertIsDisplayed()
        onNodeWithText("projeção 55 %").assertIsDisplayed()
        // briefing §2 (m2:250): rótulo "seguro" à direita da ponta superior da diagonal; (m2:262): "você" junto ao ponto, nas duas.
        onAllNodesWithText("seguro").assertCountEquals(2)
        onAllNodesWithText("você").assertCountEquals(2)
        // briefing §3 (m2:147): chip com a 5h (fixture tem 1 janela anterior); a semanal não tem anteriores, logo sem chip.
        onNodeWithText("Janelas anteriores (1)").assertIsDisplayed()
        // briefing §4 (m2:149-151, 163-165): faixa de três números com rótulos em caixa alta.
        onAllNodesWithText("USADO").assertCountEquals(2)
        onAllNodesWithText("RITMO").assertCountEquals(2)
        onAllNodesWithText("REINÍCIO").assertCountEquals(2)
        // briefing §4 (m2:149): 5h usada 62 %, de 70 % do tempo (3 h 30 min de 5 h), janela aberta há 3 h 30 min (briefing §4, Decorrido de hoje).
        onNodeWithText("62 %").assertIsDisplayed()
        onNodeWithText("de 70 % do tempo").assertIsDisplayed()
        onNodeWithText("janela aberta há 3 h 30 min").assertIsDisplayed()
        // briefing §1 e §2: "agora" (linha e rótulo), legenda AppChartKey, comparador de ritmo, fatos e frase do veredito saíram do card.
        onAllNodesWithText("agora 12:30").assertCountEquals(0)
        onAllNodesWithText("seu uso até agora").assertCountEquals(0)
        onAllNodesWithText("Decorrido", substring = true).assertCountEquals(0)
        onAllNodesWithText("Ritmo · mesma escala", substring = true).assertCountEquals(0)
        onAllNodesWithText("no reinício, abaixo dos 100", substring = true).assertCountEquals(0)
        // Fora dos cards, a seção de ritmo por intervalo e a vazão continuam.
        onNodeWithText("Ritmo por intervalo · 24 h").performScrollTo().assertIsDisplayed()
        // As anteriores ficam desenhadas atrás da aberta: a tabela "antes × agora" saiu.
        onNodeWithText("Esta janela × anterior").assertDoesNotExist()
        onNodeWithText("tok/s na última hora: claude-sonnet 71 · claude-opus 48").performScrollTo().assertIsDisplayed()
    }

    /**
     * briefing §3 (m2:147, 253): o chip começa desligado (curvas anteriores escondidas), liga e desliga pelo
     * estado içado no painel; sem janela anterior, não há chip.
     */
    @Test
    fun `previous windows chip starts off, toggles on click and exists only when there are previous windows`() = runDesktopComposeUiTest(width = 1100, height = 900) {
        setContent {
            ScreenTestTheme {
                Box(Modifier.size(1000.dp, 860.dp)) {
                    AnalysisContent(
                        state = AnalysisUiState.Success(analysisFor(AnalysisPeriod.HOURS_24)),
                        accountLabel = "Anthropic · Padrão",
                        language = AppLanguage.PT
                    )
                }
            }
        }

        onNodeWithText("Janelas anteriores (1)").assertIsNotSelected()
        onNodeWithText("Janelas anteriores (1)").performClick()
        onNodeWithText("Janelas anteriores (1)").assertIsSelected()
        // Só a 5h tem janela anterior na fixture; a semanal não mostra chip (briefing §3: N = 0, sem chip).
        onAllNodesWithText("Janelas anteriores", substring = true).assertCountEquals(1)
    }

    /**
     * briefing §4 (m2:149-151, 163-165): o ritmo da faixa diz "abaixo do seguro" ou "acima do seguro" em palavra,
     * não só na cor. O comparador de ritmo em escala comum saiu do card (briefing §1).
     */
    @Test
    fun `pace strip says above or below the safe pace in words, without the shared-scale comparator`() = runDesktopComposeUiTest(width = 1100, height = 900) {
        setContent {
            ScreenTestTheme {
                Box(Modifier.size(1000.dp, 860.dp)) {
                    AnalysisContent(
                        state = AnalysisUiState.Success(analysisFor(AnalysisPeriod.HOURS_24)),
                        accountLabel = "Anthropic · Padrão",
                        language = AppLanguage.PT
                    )
                }
            }
        }

        // briefing §4 (m2:150): "<palavra> · última hora, seguro X %/h"; 5h com seguro 25 %/h (fixture 25,3).
        onAllNodesWithText("última hora, seguro 25 %/h", substring = true).assertCountEquals(1)
        // Ritmo das duas janelas abaixo do seguro: uma palavra por card, sem depender da cor.
        onAllNodesWithText("abaixo do seguro", substring = true).assertCountEquals(2)
        onAllNodesWithText("acima do seguro", substring = true).assertCountEquals(0)
        // briefing §1: o comparador "Ritmo · mesma escala" saiu do card.
        onAllNodesWithText("Ritmo · mesma escala", substring = true).assertCountEquals(0)
    }

    /** A hora sob o ponteiro: pontos e vazão numa bolha; a hora sem leitura diz que não foi medida. */
    @Test
    fun `hovering an hour shows its points and throughput`() = runDesktopComposeUiTest(width = 1100, height = 900) {
        setContent {
            ScreenTestTheme {
                Box(Modifier.size(1000.dp, 860.dp)) {
                    AnalysisContent(AnalysisUiState.Success(analysisFor(AnalysisPeriod.HOURS_24)), "Anthropic · Padrão", AppLanguage.PT)
                }
            }
        }
        // Hora 2 da fixture: 17% da 5h e 48 tok/s. As horas são as barras do período "24 h" (#538, A05b).
        onNodeWithTag(ANALYSIS_HOURS_CHART_TAG).performScrollTo()
        onNodeWithTag(ANALYSIS_HOURS_CHART_TAG).performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(width * 2.5f / 24f, height / 2f)) }
        waitForIdle()
        onNodeWithTag(ANALYSIS_HOURS_TOOLTIP_TAG).assertIsDisplayed()
        onNodeWithText("17,0% · 48 tok/s", substring = true).assertIsDisplayed()
        // A vazão tem faixa própria, com a escala dela.
        onNodeWithTag(ANALYSIS_SPEED_STRIP_TAG).assertExists()
    }

    /** Releitura falha: os números ficam e o selo diz a hora da falha e a da leitura na tela. */
    @Test
    fun `a failed live reload keeps the panel and says which reading is shown`() = runDesktopComposeUiTest(width = 1100, height = 900) {
        setContent {
            ScreenTestTheme {
                Box(Modifier.size(1000.dp, 860.dp)) {
                    AnalysisContent(
                        state = AnalysisUiState.Success(AnalysisFixture.analysis, liveFailedAt = AnalysisFixture.now + 1.minutes),
                        accountLabel = "Codex",
                        language = AppLanguage.EN
                    )
                }
            }
        }
        onNodeWithText("Failed at 12:31:00 · reading from 12:30:00").assertIsDisplayed()
        // Releitura falha: os números da última leitura continuam, uma vez cada (5h 62%, semanal 41%; tela em inglês).
        onNodeWithText("62%").assertIsDisplayed()
        onNodeWithText("41%").assertIsDisplayed()
    }

    /** B21b: com exportação, o botão "Relatório PDF" aparece e o resultado vira faixa com o caminho. */
    @Test
    fun `pdf button exports and the saved path shows in a banner`() = runDesktopComposeUiTest(width = 1100, height = 900) {
        var exported = 0
        setContent {
            ScreenTestTheme {
                Box(Modifier.size(1000.dp, 860.dp)) {
                    AnalysisContent(
                        state = AnalysisUiState.Success(AnalysisFixture.analysis, exportOutcome = CliExportOutcome.Saved("C:/tmp/analise.pdf")),
                        accountLabel = "Codex",
                        language = AppLanguage.PT,
                        onExportPdf = { exported++ }
                    )
                }
            }
        }
        onNodeWithText("Relatório PDF").performClick()
        assertEquals(1, exported)
        onNodeWithText("C:/tmp/analise.pdf").assertIsDisplayed()
    }

    @Test
    fun `empty state explains that the history is missing`() = runDesktopComposeUiTest {
        setContent {
            ScreenTestTheme {
                AnalysisContent(AnalysisUiState.Empty, "Codex", AppLanguage.EN)
            }
        }
        onNodeWithText("No history for this account yet. The analysis shows up after a few collections.").assertIsDisplayed()
    }
}

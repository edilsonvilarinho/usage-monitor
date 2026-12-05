package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.presentation.ui.PaceDiagonalModels
import com.usagemonitor.presentation.ui.previousPathAlpha
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Rótulos do gráfico da diagonal (#538, P1; #733 M2): só o que fica na linha, sem legenda nem marcador de agora. */
class PaceDiagonalModelTest {

    private val analysis = AnalysisFixture.analysis

    @Test
    fun `open window labels sit on the line, you, safe end and projection, with no legend and no now marker`() {
        // Lida às 12:30 BRT; reinício 14:00; projeção 83% no reinício, sem esgotar.
        val fiveHour = PaceDiagonalModels.forWindow(analysis.fiveHour!!, analysis.generatedAt, AppLanguage.PT, "descrição")
        assertNull(fiveHour.nowLabel)
        assertNull(fiveHour.pointLabel)
        assertEquals("você", fiveHour.youLabel)
        assertEquals("seguro", fiveHour.safeLabel)
        assertEquals("projeção 83 %", fiveHour.endLabel)
        assertNull(fiveHour.exhaustionLabel)
        assertEquals(100.0, fiveHour.yMax)
        assertEquals(emptyList(), fiveHour.legend)
        assertEquals("projection 83%", PaceDiagonalModels.forWindow(analysis.fiveHour!!, analysis.generatedAt, AppLanguage.EN, "description").endLabel)

        // Esgota às 13:46: sem ponto final, rótulo no cruzamento dos 100%; a projeção vira crítica.
        val full = PaceDiagonalModels.forWindow(analysis.fiveHour!!.copy(projectedAtReset = 100, paceNow = 30.0), analysis.generatedAt, AppLanguage.PT, "descrição")
        assertEquals("esgota ter 13:46", full.exhaustionLabel)
        assertNull(full.endLabel)
        assertTrue(full.projectionCritical)

        val english = PaceDiagonalModels.forWindow(analysis.fiveHour!!.copy(projectedAtReset = 100, paceNow = 30.0), analysis.generatedAt, AppLanguage.EN, "description")
        assertEquals("runs out Tue 13:46", english.exhaustionLabel)
        assertEquals("you", english.youLabel)
        assertEquals("safe", english.safeLabel)
        assertNull(english.nowLabel)

        // Projeção acima de 100%: o eixo Y vai até ela.
        val above = PaceDiagonalModels.forWindow(analysis.fiveHour!!.copy(projectedAtReset = 150), analysis.generatedAt, AppLanguage.PT, "descrição")
        assertEquals(150.0, above.yMax)
    }

    @Test
    fun `open window carries the safe pace so the card can draw the safe diagonal`() {
        // m2:249-250: a diagonal segura é contínua e leva o rótulo "seguro"; o valor vem da janela (fixture: 25 %/h).
        val fiveHour = PaceDiagonalModels.forWindow(analysis.fiveHour!!, analysis.generatedAt, AppLanguage.PT, "descrição")
        assertEquals(25.3, fiveHour.safePace)
    }

    @Test
    fun `previous windows fade as they pile up and never below the floor`() {
        // Até três linhas, opacidade cheia (0,45); acima disso cai com a raiz de 3/n; piso 0,12.
        assertEquals(0.45f, previousPathAlpha(1), 1e-4f)
        assertEquals(0.45f, previousPathAlpha(3), 1e-4f)
        assertEquals(0.225f, previousPathAlpha(12), 1e-4f)
        assertEquals(0.12f, previousPathAlpha(200), 1e-4f)
    }

    @Test
    fun `previous windows are drawn behind the line with no legend`() {
        // A contagem de anteriores vai para o chip do card (AnalysisPanelModel), não para uma legenda no gráfico.
        val previous = analysis.fiveHour!!.previousPaths.single()
        val twelve = analysis.fiveHour!!.copy(previousPaths = List(12) { previous })
        val pt = PaceDiagonalModels.forWindow(twelve, analysis.generatedAt, AppLanguage.PT, "descrição")
        assertEquals(12, pt.previous.size)
        assertEquals(emptyList(), pt.legend)
        val en = PaceDiagonalModels.forWindow(analysis.fiveHour!!, analysis.generatedAt, AppLanguage.EN, "description")
        assertEquals(emptyList(), en.legend)
    }
}

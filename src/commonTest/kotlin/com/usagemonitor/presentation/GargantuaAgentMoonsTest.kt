package com.usagemonitor.presentation

import androidx.compose.ui.graphics.Color
import com.usagemonitor.presentation.ui.components.agentCountTextColor
import com.usagemonitor.presentation.ui.components.agentMoonClearance
import com.usagemonitor.presentation.ui.components.minimizedAgentMoonColor
import com.usagemonitor.presentation.ui.components.minimizedAgentMoonSpec
import com.usagemonitor.presentation.ui.components.agentMoonAngles
import com.usagemonitor.presentation.ui.components.agentMoonGeometry
import com.usagemonitor.presentation.ui.components.agentMoonLayout
import com.usagemonitor.presentation.ui.components.agentSingleMoon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class GargantuaAgentMoonsTest {

    @Test
    fun `tres agentes ficam igualmente espacados na fase zero`() {
        assertEquals(listOf(0f, 120f, 240f), agentMoonAngles(3, 0f))
    }

    @Test
    fun `a fase desloca as luas pelo mesmo arco`() {
        assertEquals(listOf(90f, 210f, 330f), agentMoonAngles(3, 0.25f))
    }

    @Test
    fun `mais de cinco agentes desenha cinco luas e conta o excedente`() {
        val layout = agentMoonLayout(7)
        assertEquals(5, layout.visible)
        assertEquals(2, layout.overflow)
    }

    @Test
    fun `estilo de lua unica devolve uma posicao com a contagem`() {
        val moon = agentSingleMoon(3, 0f)
        assertNotNull(moon)
        assertEquals("3", moon.label)
    }

    @Test
    fun `orbita do anel de 64 dp fica em 38 como no prototipo AZ1`() {
        assertEquals(38f, agentMoonGeometry(64f).orbitRadius)
    }

    @Test
    fun `orbita e medidas das luas escalam com o tamanho do anel`() {
        val geometry = agentMoonGeometry(32f)
        assertEquals(19f, geometry.orbitRadius)
        assertEquals(1.5f, geometry.moonRadius)
        assertEquals(2.3f, geometry.haloRadius)
        assertEquals(0.5f, geometry.haloStroke)
    }

    @Test
    fun `lua de 64 dp tem preenchimento 3, halo 4,6 e traco 1`() {
        val geometry = agentMoonGeometry(64f)
        assertEquals(3f, geometry.moonRadius)
        assertEquals(4.6f, geometry.haloRadius)
        assertEquals(1f, geometry.haloStroke)
    }

    @Test
    fun `mais-N fica no canto superior direito da caixa do anel, fora da orbita`() {
        val geometry = agentMoonGeometry(64f)
        assertEquals(84f, geometry.overflowEdgeX)
        assertEquals(-6f, geometry.overflowEdgeY)
    }

    @Test
    fun `folga do anel de 64 dp e 12 dp, arredondada para cima (A07)`() {
        assertEquals(12f, agentMoonClearance(64f))
    }

    @Test
    fun `folga escala com o anel e arredonda para cima (A07)`() {
        assertEquals(6f, agentMoonClearance(32f))
    }

    @Test
    fun `contagem sobre a lua usa core no escuro e surface no claro`() {
        val core = Color(0xFF111111)
        val surface = Color(0xFFF5F5F5)
        assertEquals(core, agentCountTextColor(dark = true, core = core, surface = surface))
        assertEquals(surface, agentCountTextColor(dark = false, core = core, surface = surface))
    }

    @Test
    fun `lua minimizada orbita a 19,5 dp com glifo de 22 dp`() {
        assertEquals(19.5f, minimizedAgentMoonSpec(22f).orbitDp)
    }

    @Test
    fun `lua minimizada tem raio 6,5 dp e contagem em 10 sp`() {
        val spec = minimizedAgentMoonSpec(22f)
        assertEquals(6.5f, spec.moonRadiusDp)
        assertEquals(10f, spec.countSp)
    }

    @Test
    fun `lua minimizada fica dust no claro e hot no escuro`() {
        val hot = Color(0xFFFFF0CB)
        val dust = Color(0xFF8C643F)
        assertEquals(dust, minimizedAgentMoonColor(dark = false, hot = hot, dust = dust))
        assertEquals(hot, minimizedAgentMoonColor(dark = true, hot = hot, dust = dust))
    }
}

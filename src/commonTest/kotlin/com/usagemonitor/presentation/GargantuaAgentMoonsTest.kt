package com.usagemonitor.presentation

import com.usagemonitor.presentation.ui.components.agentMoonAngles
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
}

package com.usagemonitor

import com.usagemonitor.presentation.ui.HudFullScreenMode
import com.usagemonitor.presentation.ui.ModalCloak
import com.usagemonitor.presentation.ui.WindowCloak
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HudFullScreenEffectsTest {

    /** Cloak falso: registra cada pedido e decide pelo [accept]. */
    private class Harness(accept: (Boolean) -> Boolean = { true }) {
        val calls = mutableListOf<Boolean>()
        val deferred = mutableListOf<Boolean>()
        val cloak = ModalCloak(WindowCloak { cloaked ->
            calls += cloaked
            accept(cloaked)
        })
        val controller = HudFullScreenController(cloak) { deferred += it }
    }

    @Test
    fun `covering in hide mode cloaks the window and postpones the alerts`() {
        val h = Harness()

        h.controller.apply(HudFullScreenMode.HIDE, covering = true)

        assertEquals(listOf(true), h.calls)
        assertTrue(h.cloak.active)
        assertEquals(listOf(true), h.deferred)
    }

    @Test
    fun `leaving full screen in hide mode releases the cloak and the alerts`() {
        val h = Harness()
        h.controller.apply(HudFullScreenMode.HIDE, covering = true)

        h.controller.apply(HudFullScreenMode.HIDE, covering = false)

        assertEquals(listOf(true, false), h.calls)
        assertFalse(h.cloak.active)
        assertEquals(false, h.deferred.last())
    }

    @Test
    fun `retract mode never cloaks and forces the retract only while covering`() {
        val h = Harness()

        h.controller.apply(HudFullScreenMode.RETRACT, covering = true)

        assertTrue(h.calls.isEmpty())
        assertTrue(h.controller.forcedRetract)
        assertEquals(false, h.deferred.last())

        h.controller.apply(HudFullScreenMode.RETRACT, covering = false)

        assertFalse(h.controller.forcedRetract)
    }

    @Test
    fun `changing from hide to retract while covering releases the cloak`() {
        val h = Harness()
        h.controller.apply(HudFullScreenMode.HIDE, covering = true)

        h.controller.apply(HudFullScreenMode.RETRACT, covering = true)

        assertEquals(listOf(true, false), h.calls)
        assertTrue(h.controller.forcedRetract)
        assertEquals(false, h.deferred.last())
    }

    @Test
    fun `changing from hide to keep while covering releases the cloak`() {
        val h = Harness()
        h.controller.apply(HudFullScreenMode.HIDE, covering = true)

        h.controller.apply(HudFullScreenMode.KEEP, covering = true)

        assertEquals(listOf(true, false), h.calls)
        assertFalse(h.controller.forcedRetract)
        assertEquals(false, h.deferred.last())
    }

    /** Cloak recusado pelo DWM: a HUD segue visível e os alertas não esperam por ela. */
    @Test
    fun `refused cloak keeps the alerts flowing`() {
        val h = Harness(accept = { cloaked -> !cloaked })

        h.controller.apply(HudFullScreenMode.HIDE, covering = true)

        assertFalse(h.cloak.active)
        assertEquals(listOf(false), h.deferred)
    }

    /** Liberação recusada fica ativa: o próximo tique tenta de novo e os alertas esperam até o sucesso. */
    @Test
    fun `refused release is retried on the next tick and alerts wait until it succeeds`() {
        var refusals = 3
        val h = Harness(accept = { cloaked ->
            if (cloaked) true else if (refusals > 0) { refusals--; false } else true
        })
        h.controller.apply(HudFullScreenMode.HIDE, covering = true)

        h.controller.apply(HudFullScreenMode.KEEP, covering = false)

        assertTrue(h.cloak.active)
        assertEquals(true, h.deferred.last())

        h.controller.apply(HudFullScreenMode.KEEP, covering = false)

        assertFalse(h.cloak.active)
        assertEquals(false, h.deferred.last())
    }

    @Test
    fun `dispose while cloaked releases the cloak and the alerts`() {
        val h = Harness()
        h.controller.apply(HudFullScreenMode.HIDE, covering = true)

        h.controller.dispose()

        assertEquals(listOf(true, false), h.calls)
        assertFalse(h.cloak.active)
        assertEquals(false, h.deferred.last())
    }

    @Test
    fun `dispose clears the forced retract`() {
        val h = Harness()
        h.controller.apply(HudFullScreenMode.RETRACT, covering = true)

        h.controller.dispose()

        assertFalse(h.controller.forcedRetract)
        assertEquals(false, h.deferred.last())
    }

    /** Em `KEEP` não há leitura da tela; só repete a liberação enquanto o cloak seguir ativo. */
    @Test
    fun `keep mode never polls and repeats the release only while the cloak stays active`() = runTest {
        var refusals = 3
        val h = Harness(accept = { cloaked ->
            if (cloaked) true else if (refusals > 0) { refusals--; false } else true
        })
        h.controller.apply(HudFullScreenMode.HIDE, covering = true)
        var polls = 0

        val job = launch {
            runHudFullScreenLoop(
                mode = HudFullScreenMode.KEEP,
                cloakActive = { h.cloak.active },
                poll = { polls++; true },
                apply = h.controller::apply,
            )
        }
        advanceUntilIdle()

        assertEquals(0, polls)
        assertTrue(job.isCompleted)
        assertEquals(listOf(true, false, false, false, false), h.calls)
        assertEquals(false, h.deferred.last())
    }

    /** Em modo com leitura: uma leitura a cada 400 ms, o resultado vai para o controlador e o laço para no cancelamento. */
    @Test
    fun `polling mode reads every tick, applies the result and stops on cancellation`() = runTest {
        val h = Harness()
        val polled = mutableListOf<HudFullScreenMode>()

        val job = launch {
            runHudFullScreenLoop(
                mode = HudFullScreenMode.RETRACT,
                cloakActive = { h.cloak.active },
                poll = { mode -> polled += mode; true },
                apply = h.controller::apply,
            )
        }
        advanceTimeBy(1_000)
        runCurrent()

        assertEquals(3, polled.size)
        assertTrue(h.controller.forcedRetract)

        job.cancelAndJoin()
        advanceTimeBy(2_000)

        assertEquals(3, polled.size)
        assertTrue(job.isCancelled)
    }
}

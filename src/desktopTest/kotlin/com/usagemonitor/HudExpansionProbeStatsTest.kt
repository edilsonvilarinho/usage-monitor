package com.usagemonitor

import kotlin.test.Test
import kotlin.test.assertEquals

class HudExpansionProbeStatsTest {

    private val ms = 1_000_000L

    @Test
    fun `maximo e p95 pelo metodo do posto mais proximo`() {
        // 9 quadros de 16 ms e um de 40 ms: n = 10, posto p95 = ceil(9,5) = 10 -> 40 ms.
        val intervals = List(9) { 16 * ms } + listOf(40 * ms)
        val stats = frameIntervalStats(intervals)
        assertEquals(40.0, stats.maxMs, 1e-9)
        assertEquals(40.0, stats.p95Ms, 1e-9)
    }

    @Test
    fun `p95 em serie de 1 a 20 ms e o 19 ms`() {
        val intervals = (1..20).map { it * ms }
        val stats = frameIntervalStats(intervals)
        assertEquals(20.0, stats.maxMs, 1e-9)
        assertEquals(19.0, stats.p95Ms, 1e-9)
    }

    @Test
    fun `conta so quadros estritamente acima de 33 ms`() {
        // 33 ms exatos ainda cabem em 30 quadros por segundo; 34 ms e 100 ms estouram.
        val intervals = listOf(33 * ms, 34 * ms, 16 * ms, 100 * ms)
        val stats = frameIntervalStats(intervals)
        assertEquals(2, stats.framesOver33Ms)
    }

    @Test
    fun `lista vazia zera tudo`() {
        val stats = frameIntervalStats(emptyList())
        assertEquals(FrameIntervalStats(0.0, 0.0, 0), stats)
    }

    @Test
    fun `um unico intervalo e maximo e p95 ao mesmo tempo`() {
        val stats = frameIntervalStats(listOf(12 * ms))
        assertEquals(12.0, stats.maxMs, 1e-9)
        assertEquals(12.0, stats.p95Ms, 1e-9)
        assertEquals(0, stats.framesOver33Ms)
    }

    @Test
    fun `fracao de cpu e cpu dividido por parede vezes nucleos`() {
        // 2 s de CPU em 1 s de parede com 4 núcleos: 2 / (1 * 4) = 0,5 do tempo total de núcleos.
        assertEquals(0.5, processCpuFraction(cpuNanos = 2_000_000_000L, wallNanos = 1_000_000_000L, processors = 4), 1e-9)
    }

    @Test
    fun `parede zero devolve zero sem dividir`() {
        assertEquals(0.0, processCpuFraction(cpuNanos = 1_000L, wallNanos = 0L, processors = 4), 1e-9)
    }

    @Test
    fun `zero nucleos devolve zero sem dividir`() {
        assertEquals(0.0, processCpuFraction(cpuNanos = 1_000L, wallNanos = 1_000_000_000L, processors = 0), 1e-9)
    }
}

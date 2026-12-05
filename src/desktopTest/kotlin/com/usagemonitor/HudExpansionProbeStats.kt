package com.usagemonitor

/** Estatística de uma série de intervalos entre quadros (#729). Função pura, sem Compose nem AWT. */
internal data class FrameIntervalStats(
    val maxMs: Double,
    val p95Ms: Double,
    val framesOver33Ms: Int,
)

/** Fração da CPU do processo: `cpuNanos / (wallNanos * processors)`. Zero quando não há parede ou núcleo. */
internal fun processCpuFraction(cpuNanos: Long, wallNanos: Long, processors: Int): Double {
    if (wallNanos <= 0L || processors <= 0) return 0.0
    return cpuNanos.toDouble() / (wallNanos.toDouble() * processors)
}

/** Máximo, p95 (posto mais próximo: ceil(0,95 n)) e quadros estritamente acima de 33 ms. */
internal fun frameIntervalStats(intervalsNanos: List<Long>): FrameIntervalStats {
    if (intervalsNanos.isEmpty()) return FrameIntervalStats(0.0, 0.0, 0)
    val sortedMs = intervalsNanos.map { it / 1_000_000.0 }.sorted()
    val rank = kotlin.math.ceil(0.95 * sortedMs.size).toInt().coerceIn(1, sortedMs.size)
    return FrameIntervalStats(
        maxMs = sortedMs.last(),
        p95Ms = sortedMs[rank - 1],
        framesOver33Ms = sortedMs.count { it > 33.0 },
    )
}

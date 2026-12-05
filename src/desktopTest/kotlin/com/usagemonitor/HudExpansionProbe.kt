package com.usagemonitor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.presentation.ui.HudAccount
import com.usagemonitor.presentation.ui.HudFloatingHud
import com.usagemonitor.presentation.ui.HudNotch
import com.usagemonitor.presentation.ui.HudQuota
import com.usagemonitor.presentation.ui.LocalHudStarfieldEnabled
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.theme.AppMotionPolicy
import com.usagemonitor.presentation.ui.theme.AppTheme
import kotlinx.coroutines.delay
import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale

/**
 * Probe manual da expansão do HUD (#729). Abre janela na tela do dono: nunca roda em CI nem em `allTests`.
 * Argumentos posicionais: modo (`bar` ou `floating`), starfield (`on` ou `off`), expansões, pasta de saída.
 */
object HudExpansionProbe {
    private const val MEASURE_NANOS = 800_000_000L
    private const val SETTLE_MS = 600L
    private const val IDLE_MS = 5_000L

    @JvmStatic
    fun main(args: Array<String>) {
        val config = ProbeConfig(
            mode = args.getOrElse(0) { "bar" },
            starfieldOn = args.getOrElse(1) { "on" } != "off",
            expansions = args.getOrElse(2) { "6" }.toInt(),
            outputDir = args.getOrElse(3) { "build/issue729-probe" },
        )
        require(config.mode == "bar" || config.mode == "floating") { "modo desconhecido: ${config.mode}" }
        val result = ProbeResult()
        application {
            val windowState = rememberWindowState(size = DpSize(1000.dp, 700.dp))
            Window(
                onCloseRequest = { exitApplication() },
                state = windowState,
                title = "HUD expansion probe",
                undecorated = true,
                transparent = true,
                alwaysOnTop = true,
            ) {
                ProbeContent(config = config, result = result, onFinished = { exitApplication() })
            }
        }
    }

    @Composable
    private fun ProbeContent(config: ProbeConfig, result: ProbeResult, onFinished: () -> Unit) {
        val expanded = remember { mutableStateOf(false) }
        val fallbackLabel = "Sem conta"
        val accounts = remember { probeAccounts() }
        val sizes = remember(accounts) {
            hudNotchSizes(accounts = accounts, edge = HudEdge.TOP, fallbackLabel = fallbackLabel, hasUpdateIndicator = false, maxAlong = 1000.dp)
        }
        AppTheme(motion = AppMotionPolicy.Live) {
            CompositionLocalProvider(LocalHudStarfieldEnabled provides config.starfieldOn) {
                if (config.mode == "floating") {
                    FloatingProbeHud(accounts = accounts, expanded = expanded.value, fallbackLabel = fallbackLabel)
                } else {
                    HudNotch(accounts = accounts, edge = HudEdge.TOP, sizes = sizes, fallbackLabel = fallbackLabel, language = AppLanguage.PT, expanded = expanded.value)
                }
            }
        }
        LaunchedEffect(Unit) {
            runProbe(config = config, result = result, expanded = expanded)
            writeProbeOutput(config = config, result = result)
            onFinished()
        }
    }

    /**
     * Uma expansão por vez: mede a janela de 800 ms depois de `expanded = true`, fecha e espera 600 ms.
     * CPU de expansão: do início da 1ª até o fim da medição da última, com o SETTLE entre elas dentro da janela.
     */
    private suspend fun runProbe(config: ProbeConfig, result: ProbeResult, expanded: MutableState<Boolean>) {
        withFrameNanos { }
        val bean = processCpuBean()
        val cpuStart = bean.processCpuTime
        val wallStart = System.nanoTime()
        repeat(config.expansions) { index ->
            expanded.value = true
            val intervals = sampleFrameIntervals(MEASURE_NANOS)
            if (index == config.expansions - 1) {
                result.expansionCpu = processCpuFraction(bean.processCpuTime - cpuStart, System.nanoTime() - wallStart, availableCores())
            }
            result.samples.add(ExpansionSample(index + 1, frameIntervalStats(intervals), intervals.size))
            result.intervals.addAll(intervals)
            expanded.value = false
            delay(SETTLE_MS)
        }
        result.idleCpu = measureIdleCpu()
    }

    /**
     * CPU do processo durante [IDLE_MS] com o HUD recolhido, como fração do tempo total de núcleos.
     * Sem `withFrameNanos`: esse relógio pede quadros e mascararia o ocioso.
     */
    private suspend fun measureIdleCpu(): Double {
        val bean = processCpuBean()
        val cpuStart = bean.processCpuTime
        val wallStart = System.nanoTime()
        delay(IDLE_MS)
        return processCpuFraction(bean.processCpuTime - cpuStart, System.nanoTime() - wallStart, availableCores())
    }

    private fun processCpuBean(): com.sun.management.OperatingSystemMXBean =
        ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean

    private fun availableCores(): Int = Runtime.getRuntime().availableProcessors()

    /** Intervalos entre quadros consecutivos durante `durationNanos`, pelo relógio de quadro do Compose. */
    private suspend fun sampleFrameIntervals(durationNanos: Long): List<Long> {
        val stamps = ArrayList<Long>()
        val start = withFrameNanos { it }
        stamps.add(start)
        while (true) {
            val now = withFrameNanos { it }
            stamps.add(now)
            if (now - start >= durationNanos) break
        }
        return stamps.zipWithNext { previous, next -> next - previous }
    }

    private fun writeProbeOutput(config: ProbeConfig, result: ProbeResult) {
        val pooled = frameIntervalStats(result.intervals)
        val renderApi = System.getProperty("skiko.renderApi", "unset")
        val starfield = if (config.starfieldOn) "on" else "off"
        val name = "hud-expansion-${config.mode}-starfield-$starfield-$renderApi"
        val perExpansion = result.samples.joinToString(",\n") { sample ->
            "    {\"expansion\": ${sample.index}, \"frames\": ${sample.frames}, \"maxMs\": ${fmt(sample.stats.maxMs)}, " +
                "\"p95Ms\": ${fmt(sample.stats.p95Ms)}, \"framesOver33Ms\": ${sample.stats.framesOver33Ms}}"
        }
        val json = "{\n" +
            "  \"issue\": 729,\n" +
            "  \"mode\": \"${config.mode}\",\n" +
            "  \"starfield\": \"$starfield\",\n" +
            "  \"renderApi\": \"$renderApi\",\n" +
            "  \"expansions\": ${result.samples.size},\n" +
            "  \"measureMs\": ${MEASURE_NANOS / 1_000_000},\n" +
            "  \"settleMs\": $SETTLE_MS,\n" +
            "  \"perExpansion\": [\n$perExpansion\n  ],\n" +
            "  \"pooled\": {\"frames\": ${result.intervals.size}, \"maxMs\": ${fmt(pooled.maxMs)}, \"p95Ms\": ${fmt(pooled.p95Ms)}, \"framesOver33Ms\": ${pooled.framesOver33Ms}},\n" +
            "  \"expansionCpu\": ${fmt(result.expansionCpu)},\n" +
            "  \"idle\": {\"ms\": $IDLE_MS, \"cpuAvg\": ${fmt(result.idleCpu)}}\n" +
            "}\n"
        val dir = File(config.outputDir)
        dir.mkdirs()
        val file = File(dir, "$name.json")
        file.writeText(json)
        println(
            "HUD_EXPANSION_PROBE mode=${config.mode} starfield=$starfield renderApi=$renderApi expansions=${result.samples.size} " +
                "maxMs=${fmt(pooled.maxMs)} p95Ms=${fmt(pooled.p95Ms)} framesOver33Ms=${pooled.framesOver33Ms} " +
                "expansionCpu=${fmt(result.expansionCpu)} idleCpu=${fmt(result.idleCpu)} file=${file.absolutePath}"
        )
    }

    private fun fmt(value: Double): String = String.format(Locale.ROOT, "%.2f", value)

    /** Duas contas sintéticas, no formato de `HudAutoMinimizeTest`. */
    private fun probeAccounts(): List<HudAccount> = listOf(
        probeAccount(name = "Conta A", usage = 0.42f),
        probeAccount(name = "Conta B", usage = 0.80f),
    )

    private fun probeAccount(name: String, usage: Float): HudAccount = HudAccount(
        targetKey = UsageTargetKey(ApiSource.ANTHROPIC, name),
        label = name,
        statusLabel = "Em dia",
        tone = AppTone.OK,
        quotas = listOf(
            HudQuota("5h", "${(usage * 100).toInt()}%", usage, AppTone.OK, resetText = null, hasForecast = true),
            HudQuota("7d", "${(usage * 50).toInt()}%", usage / 2, AppTone.OK, resetText = null, hasForecast = true),
        ),
        focusIndex = 0,
        minimized = false,
    )
}

@Composable
private fun FloatingProbeHud(accounts: List<HudAccount>, expanded: Boolean, fallbackLabel: String) {
    HudFloatingHud(
        accounts = accounts,
        params = HudOrbitParams(),
        language = AppLanguage.PT,
        expanded = expanded,
        balloon = null,
        balloonSide = HudEdge.RIGHT,
        update = null,
        gearDescription = "Configurações",
        fallbackLabel = fallbackLabel,
        fallbackTone = AppTone.OK,
        holeScreenY = 350.dp,
        areaTop = 0.dp,
        areaBottom = 700.dp,
        onHoverChange = {},
        onAccountClick = {},
        onGearClick = {},
        onToggleFloating = {},
        onDragStart = {},
        onDrag = {},
        onDragEnd = {},
        appBalloonHeight = 0.dp,
        accountBalloon = {},
        appBalloon = {},
        accountActions = {},
        onHoleHover = {},
        onHoleClick = {},
        onHoleSelect = {},
        onHoleBack = {},
    )
}

private class ProbeConfig(
    val mode: String,
    val starfieldOn: Boolean,
    val expansions: Int,
    val outputDir: String,
)

private class ExpansionSample(val index: Int, val stats: FrameIntervalStats, val frames: Int)

/** Acumulador de uma execução; escrito só pela corrotina do probe e lido depois do `application`. */
private class ProbeResult {
    val samples = ArrayList<ExpansionSample>()
    val intervals = ArrayList<Long>()
    var expansionCpu = -1.0
    var idleCpu = -1.0
}

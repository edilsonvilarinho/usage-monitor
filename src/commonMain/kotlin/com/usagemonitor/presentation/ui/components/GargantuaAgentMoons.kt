package com.usagemonitor.presentation.ui.components

import androidx.compose.ui.graphics.Color

/** Como os agentes em execução aparecem no anel: luas em órbita ou um número único (A06b). */
enum class GargantuaAgentStyle { MOONS, SINGLE_COUNT }

/** Luas desenhadas e excedente quando há mais agentes do que luas. */
data class AgentMoonLayout(val visible: Int, val overflow: Int)

/** Lua única com a contagem escrita; [angle] em graus. */
data class AgentSingleMoon(val angle: Float, val label: String)

/** Teto de luas em órbita; acima disso, as cinco primeiras ficam e o resto vira "+N" (AZ1). */
const val MAX_AGENT_MOONS = 5

/** Quantas luas são desenhadas e quantos agentes ficam de fora da conta. */
fun agentMoonLayout(count: Int): AgentMoonLayout {
    val visible = count.coerceIn(0, MAX_AGENT_MOONS)
    return AgentMoonLayout(visible = visible, overflow = (count - visible).coerceAtLeast(0))
}

/**
 * Ângulos em graus das luas visíveis: igualmente espaçadas, deslocadas pela [phase]
 * (fração de uma volta). Com fase zero, a primeira lua fica em 0 grau.
 */
fun agentMoonAngles(count: Int, phase: Float): List<Float> {
    val visible = agentMoonLayout(count).visible
    return List(visible) { index -> agentAngleDegrees(360f * index / visible, phase) }
}

/** Posição da lua única: o ângulo gira com a fase; o texto é a contagem inteira. */
fun agentSingleMoon(count: Int, phase: Float): AgentSingleMoon? {
    if (count <= 0) return null
    return AgentSingleMoon(angle = agentAngleDegrees(0f, phase), label = count.toString())
}

/** Normaliza para [0, 360); a fase entra como fração de volta. */
private fun agentAngleDegrees(base: Float, phase: Float): Float {
    val turned = (base + 360f * phase) % 360f
    return if (turned < 0f) turned + 360f else turned
}

/** Anel de referência do protótipo AZ1: 64 px (= `AppGargantuaTokens.size`). */
const val AGENT_MOON_REFERENCE_PX = 64f

/**
 * Medidas em px para um anel de [sizePx], escaladas do AZ1 a 64 px. [overflowEdgeX]/[overflowEdgeY]:
 * canto superior direito do "+N" na caixa do anel (protótipo `right:-20px; top:-6px`).
 */
data class AgentMoonGeometry(
    val orbitRadius: Float,
    val moonRadius: Float,
    val haloRadius: Float,
    val haloStroke: Float,
    val overflowEdgeX: Float,
    val overflowEdgeY: Float
)

/** Geometria das luas para um anel de [sizePx]; ver [AgentMoonGeometry]. */
fun agentMoonGeometry(sizePx: Float): AgentMoonGeometry {
    val scale = sizePx / AGENT_MOON_REFERENCE_PX
    return AgentMoonGeometry(
        orbitRadius = 38f * scale,
        moonRadius = 3f * scale,
        haloRadius = 4.6f * scale,
        haloStroke = 1f * scale,
        overflowEdgeX = sizePx + 20f * scale,
        overflowEdgeY = -6f * scale
    )
}

/** Cor da contagem sobre a lua: `core` no escuro, `surface` no claro (AZ1 minimizada:179). */
fun agentCountTextColor(dark: Boolean, core: Color, surface: Color): Color = if (dark) core else surface

/** Lua da célula minimizada (AZ1-m4): órbita = raio do glifo + raio da lua + 2 dp, raio 6,5 dp, contagem em 10 sp. */
data class MinimizedAgentMoonSpec(val orbitDp: Float, val moonRadiusDp: Float, val countSp: Float)

fun minimizedAgentMoonSpec(glyphDp: Float): MinimizedAgentMoonSpec {
    val moonRadiusDp = 6.5f
    return MinimizedAgentMoonSpec(orbitDp = glyphDp / 2f + moonRadiusDp + 2f, moonRadiusDp = moonRadiusDp, countSp = 10f)
}

/** Lua minimizada: dust no claro, hot no escuro (AZ1-m4). */
fun minimizedAgentMoonColor(dark: Boolean, hot: Color, dust: Color): Color = if (dark) hot else dust

/**
 * Folga fixa entre o anel e o texto (A07): órbita + halo + meio traço − meio anel, arredondada para cima.
 * Estática: não depende da contagem de agentes, então o espaço fica reservado mesmo sem lua.
 */
fun agentMoonClearance(sizePx: Float): Float {
    val geometry = agentMoonGeometry(sizePx)
    return kotlin.math.ceil(geometry.orbitRadius + geometry.haloRadius + geometry.haloStroke / 2f - sizePx / 2f)
}

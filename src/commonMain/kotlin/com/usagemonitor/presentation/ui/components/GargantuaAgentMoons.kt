package com.usagemonitor.presentation.ui.components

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

package com.usagemonitor.presentation.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usagemonitor.presentation.ui.theme.AppGargantuaTokens
import com.usagemonitor.presentation.ui.theme.AppMotion
import com.usagemonitor.presentation.ui.theme.AppMotionPolicy
import com.usagemonitor.presentation.ui.theme.LocalAppMotionPolicy
import com.usagemonitor.presentation.ui.theme.appSpringSpec
import com.usagemonitor.presentation.ui.theme.appTween
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gargantua ocupa o miolo; os arcos externos continuam sendo dados de quota.
 * O disco dourado é ambiente e discreto, a órbita azul é sessão ativa, cada
 * arco é plasma num tubo de vidro, e só a cota em atenção respira. Nenhum movimento muda o
 * comprimento de um arco.
 */
@Composable
fun AppGargantuaRing(
    arcs: List<AppRingArc>,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = AppGargantuaTokens.size,
    stroke: Dp = 2.5.dp,
    gap: Dp = 1.5.dp,
    active: Boolean = false,
    attention: Boolean = false,
    attentionIndex: Int = 0,
    refreshing: Boolean = false,
    /** Nascimento ou colapso em andamento; parado por padrão. */
    frame: GargantuaFrame = GargantuaFrame.Settled,
    /** A marca da API, no centro da cena (#517). */
    centerContent: (@Composable () -> Unit)? = null,
    /** Escala do alfa do tracejado no claro (A04, #590); 1 = como antes. */
    debrisAlphaScale: Float = 1f,
    /** Quantos agentes estão em execução nesta conta; 0 não desenha lua nenhuma (A06b). */
    agentCount: Int = 0,
    /** MOONS: luas em órbita; SINGLE_COUNT: uma lua com a contagem escrita. */
    agentStyle: GargantuaAgentStyle = GargantuaAgentStyle.MOONS
) {
    val policy = LocalAppMotionPolicy.current
    val moving = policy.continuous && !policy.reduced
    // O estado é lido só no desenho: a órbita não recompõe texto nem a janela.
    val phase = gargantuaPhase(moving, if (refreshing) AppGargantuaTokens.refreshMillis else AppGargantuaTokens.orbitMillis)
    val activity = gargantuaPhase(moving && active, AppGargantuaTokens.activeMillis)
    val breath = gargantuaPhase(moving && attention, AppGargantuaTokens.attentionMillis)
    val flow = gargantuaPhase(moving, AppGargantuaTokens.flowMillis)
    // Cota sem projeção: anel de detritos em órbita (J7), só quando algum arco precisa.
    val debris = gargantuaPhase(moving && arcs.any { arc -> !arc.hasForecast }, AppGargantuaTokens.debrisCycleMillis)
    // Coletando: ondas gravitacionais saem do anel (contínuo, atrás da política).
    val ripple = gargantuaPhase(moving && refreshing, AppGargantuaTokens.rippleMillis)
    // Agentes em execução: a órbita só gira com movimento permitido e com lua desenhada.
    val agentOrbit = gargantuaPhase(moving && agentCount > 0, AppGargantuaTokens.orbitMillis)
    val textMeasurer = rememberTextMeasurer()
    // Coleta concluída: uma onda final, uma vez. Finita, então só "Reduzir" a desliga.
    val completion = remember { Animatable(1f) }
    var wasRefreshing by remember { mutableStateOf(refreshing) }
    LaunchedEffect(refreshing, policy) {
        val wave = shouldPlayRefreshWave(wasRefreshing, refreshing, policy)
        wasRefreshing = refreshing
        if (wave) {
            completion.snapTo(0f)
            completion.animateTo(1f, tween(AppGargantuaTokens.refreshWaveMillis, easing = LinearEasing))
        } else {
            completion.snapTo(1f)
        }
    }
    val colors = List(MAX_RING_ARCS) { index ->
        animateColorAsState(
            targetValue = arcs.getOrNull(index)?.tone?.color() ?: Color.Transparent,
            animationSpec = appTween(AppMotion.slow),
            label = "gargantuaQuotaColor$index"
        )
    }
    val sweeps = List(MAX_RING_ARCS) { index ->
        val target = arcs.getOrNull(index)?.fraction?.coerceIn(0f, 1f) ?: 0f
        val sweep = remember { Animatable(if (policy.reduced) target else 0f) }
        LaunchedEffect(target, policy) {
            sweep.animateTo(target, appSpringSpec(AppMotion.Springs.GENTLE, policy, 0.001f))
        }
        sweep.asState()
    }
    val activeColor = AppTone.INFO.color()
    val scene = gargantuaScene()
    // Luas: creme no escuro, poeira no claro (AZ1). Mesmo corte de superfície do `gargantuaScene`.
    val agentMoonFill = if (scene == GargantuaScene.Dark) AppGargantuaTokens.hot else AppGargantuaTokens.dust
    val agentLabelStyle = MaterialTheme.typography.labelSmall.copy(
        color = agentCountTextColor(
            dark = scene == GargantuaScene.Dark,
            core = AppGargantuaTokens.core,
            surface = MaterialTheme.colorScheme.surface
        )
    )
    val agentOverflowStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    Box(modifier.size(size).semantics { contentDescription = description }) {
        val sceneLayer = Modifier.matchParentSize().graphicsLayer {
            scaleX = frame.scale
            scaleY = frame.scale
            alpha = frame.alpha
        }
        // Profundidade (AL1, #517): horizonte e disco de trás → marca → frente do disco e arcos.
        Canvas(sceneLayer) {
            val coreSpace = this.size.minDimension / 2f - arcs.size.coerceIn(1, MAX_RING_ARCS) * (stroke.toPx() + gap.toPx())
            if (frame.core > 0f) {
                scale(frame.core, pivot = center) { drawGargantuaCore(coreSpace, phase.value, scene) }
            }
        }
        if (centerContent != null) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { centerContent() }
        }
        Canvas(sceneLayer) {
            val strokePx = stroke.toPx()
            val gapPx = gap.toPx()
            val coreSpace = this.size.minDimension / 2f - arcs.size.coerceIn(1, MAX_RING_ARCS) * (strokePx + gapPx)
            if (frame.core > 0f) {
                scale(frame.core, pivot = center) { drawGargantuaCoreFront(coreSpace, phase.value, scene) }
            }
            arcs.take(MAX_RING_ARCS).forEachIndexed { index, arc ->
                val radius = this.size.minDimension / 2f - strokePx / 2 - index * (strokePx + gapPx)
                if (radius <= 0f) return@forEachIndexed
                val glow = if (attention && index == attentionIndex && moving) {
                    0.18f + 0.2f * ((sin(breath.value * PI * 2).toFloat() + 1f) / 2f)
                } else 0.25f
                drawGargantuaQuotaArc(
                    color = colors[index].value,
                    sweep = sweeps[index].value.coerceIn(0f, 1f) * frame.arcs * 360f,
                    radius = radius,
                    stroke = strokePx,
                    hasForecast = arc.hasForecast,
                    glow = glow,
                    flow = if (moving) flow.value else null,
                    glass = frame.glass,
                    debris = debris.value,
                    scene = scene,
                    debrisAlphaScale = debrisAlphaScale
                )
            }
            if (active) drawGargantuaActivity(activity.value, strokePx, gapPx, activeColor)
            if (agentCount > 0) {
                drawGargantuaAgents(
                    style = agentStyle,
                    count = agentCount,
                    phase = agentOrbit.value,
                    geometry = agentMoonGeometry(this.size.minDimension),
                    moonColor = agentMoonFill,
                    measurer = textMeasurer,
                    labelStyle = agentLabelStyle,
                    overflowStyle = agentOverflowStyle
                )
            }
        }
        // Clarão e ondas ficam fora da escala: o indicador encolhe, a luz não.
        if (!frame.settled) {
            Canvas(Modifier.matchParentSize()) { drawGargantuaTransitionLight(frame) }
        }
        val rippling = moving && refreshing
        if (rippling || completion.value < 1f) {
            Canvas(Modifier.matchParentSize()) {
                drawGargantuaRefreshLight(if (rippling) ripple.value else null, completion.value)
            }
        }
    }
}

/** Luas de agente no anel (AZ1): órbita em MOONS, uma lua com a contagem em SINGLE_COUNT (A06b). */
internal fun DrawScope.drawGargantuaAgents(
    style: GargantuaAgentStyle,
    count: Int,
    phase: Float,
    geometry: AgentMoonGeometry,
    moonColor: Color,
    measurer: TextMeasurer,
    labelStyle: TextStyle,
    overflowStyle: TextStyle
) {
    val centre = Offset(size.width / 2f, size.height / 2f)
    when (style) {
        GargantuaAgentStyle.MOONS -> {
            agentMoonAngles(count, phase).forEach { angle ->
                drawAgentMoon(orbitPoint(centre, angle, geometry.orbitRadius), geometry, moonColor)
            }
            val overflow = agentMoonLayout(count).overflow
            if (overflow > 0) drawOverflowLabel(measurer, "+$overflow", geometry, overflowStyle)
        }
        GargantuaAgentStyle.SINGLE_COUNT -> {
            val moon = agentSingleMoon(count, phase) ?: return
            val point = orbitPoint(centre, moon.angle, geometry.orbitRadius)
            drawAgentMoon(point, geometry, moonColor)
            drawAgentLabel(measurer, moon.label, point, labelStyle)
        }
    }
}

/** Lua do AZ1: halo dourado a 50% em anel fino (raio zero = sem halo), e o preenchimento por cima. */
private fun DrawScope.drawAgentMoon(point: Offset, geometry: AgentMoonGeometry, color: Color) {
    if (geometry.haloRadius > 0f) drawCircle(
        color = AppGargantuaTokens.gold.copy(alpha = 0.5f),
        radius = geometry.haloRadius,
        center = point,
        style = Stroke(width = geometry.haloStroke)
    )
    drawCircle(color, geometry.moonRadius, point)
}

/** "+N" no canto superior direito da caixa do anel, fora da órbita (protótipo `right:-20px; top:-6px`). */
private fun DrawScope.drawOverflowLabel(measurer: TextMeasurer, text: String, geometry: AgentMoonGeometry, style: TextStyle) {
    val layout = measurer.measure(text, style)
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(geometry.overflowEdgeX - layout.size.width, geometry.overflowEdgeY)
    )
}

/** Ponto na órbita; ângulo em graus, 0 à direita. */
private fun orbitPoint(centre: Offset, angleDegrees: Float, radius: Float): Offset {
    val radians = angleDegrees.toDouble() * PI / 180.0
    return Offset(
        x = centre.x + radius * cos(radians).toFloat(),
        y = centre.y + radius * sin(radians).toFloat()
    )
}

/** Texto centrado no ponto, medido pelo [TextMeasurer]. */
private fun DrawScope.drawAgentLabel(measurer: TextMeasurer, text: String, point: Offset, style: TextStyle) {
    val layout = measurer.measure(text, style)
    drawText(
        textLayoutResult = layout,
        topLeft = Offset(point.x - layout.size.width / 2f, point.y - layout.size.height / 2f)
    )
}

@Composable
private fun gargantuaPhase(enabled: Boolean, durationMillis: Int): State<Float> {
    if (!enabled) return rememberUpdatedState(0f)
    return rememberInfiniteTransition(label = "gargantuaMotion").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis, easing = LinearEasing)),
        label = "gargantuaPhase"
    )
}

/** A marca fica dentro do horizonte, sem cruzar o disco de acreção. */
fun appGargantuaMarkSize(size: Dp, stroke: Dp, gap: Dp, arcs: Int): Dp {
    val innerRadius = size / 2 - (stroke + gap) * arcs.coerceIn(1, MAX_RING_ARCS)
    return (innerRadius * 0.88f).coerceAtLeast(6.dp)
}

/**
 * A onda final toca quando a coleta **termina** — `refreshing` cai de verdadeiro
 * a falso —, não quando começa nem na primeira composição. Vale também para
 * coleta que falhou (o view model desmarca o alvo nos dois casos): a onda diz
 * "o app olhou agora", não "o número mudou". Com "Reduzir animações", nada.
 */
fun shouldPlayRefreshWave(wasRefreshing: Boolean, refreshing: Boolean, policy: AppMotionPolicy): Boolean {
    return wasRefreshing && !refreshing && !policy.reduced
}

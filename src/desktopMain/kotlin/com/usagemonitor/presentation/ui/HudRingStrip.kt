package com.usagemonitor.presentation.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.usagemonitor.domain.entity.UsageTargetKey
import kotlin.math.roundToInt
import com.usagemonitor.HUD_EMOJI_BADGE_OVERSHOOT
import com.usagemonitor.HUD_EMOJI_BADGE_SIZE
import com.usagemonitor.HUD_BLACK_HOLE_CELL_SIZE
import com.usagemonitor.HUD_ITEM_GAP
import com.usagemonitor.HUD_NOTCH_PADDING_ACROSS
import com.usagemonitor.HUD_NOTCH_PADDING_ALONG
import com.usagemonitor.HUD_NOTCH_SHOULDER
import com.usagemonitor.HUD_RING_GAP
import com.usagemonitor.HUD_RING_SIZE
import com.usagemonitor.HUD_RING_STROKE
import com.usagemonitor.HUD_AGENT_MOON_CLEARANCE
import com.usagemonitor.HUD_RING_BESIDE_GAP
import com.usagemonitor.HudEdge
import com.usagemonitor.hasHole
import com.usagemonitor.hudColumnArrangement
import com.usagemonitor.minimizedRingWithFocusWidth
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.presentation.ui.components.gargantuaRoll
import com.usagemonitor.presentation.ui.components.rememberGargantuaRoll
import com.usagemonitor.presentation.ui.components.AccountEmojiGlyph
import com.usagemonitor.presentation.ui.components.accountMoonSwapFrame
import com.usagemonitor.presentation.ui.components.rememberAccountMoonSwap
import com.usagemonitor.presentation.ui.components.AppProviderMark
import com.usagemonitor.presentation.ui.components.AppGargantuaRing
import com.usagemonitor.presentation.ui.components.appGargantuaMarkSize
import com.usagemonitor.presentation.ui.components.AppRingArc
import com.usagemonitor.presentation.ui.components.AppStatusIndicator
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.components.AppStatusPill
import com.usagemonitor.presentation.ui.components.color
import com.usagemonitor.presentation.ui.theme.AppGargantuaTokens
import com.usagemonitor.presentation.ui.theme.AppMotion
import com.usagemonitor.presentation.ui.theme.LocalAppMotionPolicy
import com.usagemonitor.presentation.ui.theme.appSpring

/** A faixa de anéis, do tamanho do notch. */
@Composable
internal fun HudRingStrip(
    accounts: List<HudAccount>,
    edge: HudEdge,
    fallbackLabel: String,
    fallbackTone: AppTone,
    size: DpSize,
    compact: Boolean,
    /**
     * O modo da faixa depois que as contas que saem se forem (K1). Diferente de
     * [compact], as que ficam trocam de modo por fade cruzado enquanto a vaga fecha.
     */
    settledCompact: Boolean = compact,
    /** O assentamento de cada conta que sai, por chave ([rememberHudDepartures]). */
    departures: Map<UsageTargetKey, Float> = emptyMap(),
    /** O passo mais lento da saída; `null` sem ninguém saindo. */
    settle: Float? = null,
    /** O progresso da transição de minimizar por conta ([rememberHudMinimizeProgress]). */
    minimizeProgress: Map<UsageTargetKey, Float> = emptyMap(),
    language: AppLanguage,
    onRingHovered: (Int) -> Unit,
    /** O cursor sobre o buraco negro da coluna (#600); a lista de contas minimizadas abre a partir dele. */
    onHoleClicked: () -> Unit,
    /** Entrada do ponteiro no buraco (#612): o dono decide se a lista abre; já aberta na lista do buraco, não muda. */
    onHoleHovered: () -> Unit,
    onRingRefresh: (Int) -> Unit,
    /** Clique no glifo em órbita do buraco força a coleta da conta dele (#631, A03). */
    onHoleGlyphRefresh: (UsageTargetKey) -> Unit = {},
    onItemPlaced: (Int, LayoutCoordinates) -> Unit,
    onRingPlaced: (Int, LayoutCoordinates) -> Unit,
    /** Arrasto de reordenação em curso (#584); `null` sem arrasto. */
    reorderDrag: HudRingDrag? = null,
    /** O soltar com reordenação, para a faixa assentar (#584). */
    reorderDrop: HudRingDrop? = null
) {
    // Na coluna vertical as minimizadas saem da lista e formam o buraco (#600).
    val arrangement = hudColumnArrangement(accounts, minimizeProgress)
    // Coordenadas de slot e do anel do buraco; o voo mede o centro delas na caixa da faixa (#600 A06).
    val itemCoordinates = remember { mutableMapOf<Int, LayoutCoordinates>() }
    val flightCenters = remember { mutableStateOf<Map<Int, Float>>(emptyMap()) }
    val items: @Composable () -> Unit = {
        if (accounts.isEmpty()) {
            AppStatusIndicator(label = fallbackLabel, tone = fallbackTone)
        } else {
            val birthOrder = hudBirthOrder(accounts)
            // As vizinhas andam pela regra pura do arrasto; o capturado segue o ponteiro (#584).
            val shifts = reorderDrag?.let { drag -> dragShiftOffsets(drag.spans, drag.index, drag.target) }
            // O vão é de cada item, e não do arranjo: quem sai leva o seu junto
            // enquanto a vaga fecha (K1). Parado, dá o mesmo que `spacedBy`.
            val gaps = hudLeadingGapScales(accounts.map { account -> departures[account.targetKey] })
            val toFull = when {
                // Durante o colapso (vaga ainda aberta) cada conta fica no modo de sempre.
                settle == null || settle <= 0f || settledCompact == compact -> null
                compact -> settle
                else -> 1f - settle
            }
            val drawn = arrangement.shown
            drawn.forEach { index ->
                val account = accounts[index]
                val leaving = departures[account.targetKey]
                // Por chave: a conta que colapsa no meio da faixa não pode herdar
                // o estado (pulso, transição) da vizinha.
                key(account.targetKey) {
                    HudRingItem(
                        minimizeProgress = minimizeProgress[account.targetKey] ?: if (account.minimized) 1f else 0f,
                        account = account,
                        birthOrder = birthOrder[index],
                        vertical = !edge.isHorizontal,
                        compact = compact,
                        toFull = if (leaving == null) toFull else null,
                        // A conta em voo mantém o slot, mas o anel dela é o do overlay (#600 A06).
                        slot = Modifier.hudStripSlot(
                            horizontal = edge.isHorizontal,
                            leadingGap = HUD_ITEM_GAP * gaps[index],
                            sizeScale = 1f - (leaving ?: 0f)
                        ).alpha(if (index in arrangement.flying) 0f else 1f),
                        language = language,
                        onHovered = { onRingHovered(index) },
                        onRefresh = { onRingRefresh(index) },
                        onItemPlaced = { coordinates ->
                            itemCoordinates[index] = coordinates
                            onItemPlaced(index, coordinates)
                        },
                        onPlaced = { coordinates -> onRingPlaced(index, coordinates) },
                        reorderShift = reorderShiftOf(reorderDrag, shifts, index),
                        reorderDragging = reorderDrag?.index == index,
                        reorderDrop = reorderDrop
                    )
                }
            }
            // O buraco entra depois da última completa, como uma célula só (#600).
            if (arrangement.hasHole) {
                // Índice fora da faixa das contas: o buraco é medido no campo estelar sem virar conta (#600 A04).
                val holeIndex = accounts.size
                HudBlackHoleCell(
                    count = arrangement.holeMembers.size,
                    members = arrangement.holeMembers.map { index -> accounts[index] },
                    language = language,
                    onClick = onHoleClicked,
                    onHovered = onHoleHovered,
                    onGlyphRefresh = onHoleGlyphRefresh,
                    // Na horizontal o buraco fecha a faixa com o mesmo vão das contas (#612).
                    modifier = if (edge.isHorizontal) {
                        Modifier.padding(start = HUD_ITEM_GAP).requiredSize(HUD_BLACK_HOLE_CELL_SIZE)
                    } else {
                        Modifier
                    },
                    onItemPlaced = { coordinates -> onItemPlaced(holeIndex, coordinates) },
                    onRingPlaced = { coordinates ->
                        itemCoordinates[holeIndex] = coordinates
                        onRingPlaced(holeIndex, coordinates)
                    }
                )
            }
        }
        // A faixa é só das contas. A contagem até a próxima coleta mora no balão
        // da engrenagem (issue #269): com a cadência de 60 s ela reiniciava a
        // cada minuto na borda da tela. A atualização pendente também não entra
        // (issue #291) — é o ponto da engrenagem.
    }
    if (edge.isHorizontal) {
        // Na horizontal o buraco e o voo andam ao longo da faixa: a caixa mede o eixo X (#612).
        val holeIndex = accounts.size
        val flightIndices = arrangement.flying + holeIndex
        Box(
            modifier = Modifier
                .size(size)
                .onGloballyPositioned { box ->
                    val centers = hudFlightCenters(box, itemCoordinates, flightIndices, horizontal = true)
                    if (centers != flightCenters.value) flightCenters.value = centers
                }
        ) {
            Row(
                modifier = Modifier
                    .size(size)
                    .padding(horizontal = HUD_NOTCH_SHOULDER + HUD_NOTCH_PADDING_ALONG, vertical = HUD_NOTCH_PADDING_ACROSS),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) { items() }
            HudBlackHoleFlights(
                flights = hudFlights(accounts, arrangement.flying, minimizeProgress, flightCenters.value, holeIndex),
                horizontal = true
            )
        }
    } else {
        // A caixa mede o voo: o centro de cada slot e do buraco entram na mesma régua (#600 A06).
        val holeIndex = accounts.size
        val flightIndices = arrangement.flying + holeIndex
        Box(
            modifier = Modifier
                .size(size)
                .onGloballyPositioned { box ->
                    val centers = hudFlightCenters(box, itemCoordinates, flightIndices)
                    if (centers != flightCenters.value) flightCenters.value = centers
                }
        ) {
            Column(
                modifier = Modifier
                    .size(size)
                    .padding(horizontal = HUD_NOTCH_PADDING_ACROSS, vertical = HUD_NOTCH_SHOULDER + HUD_NOTCH_PADDING_ALONG),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) { items() }
            HudBlackHoleFlights(
                flights = hudFlights(accounts, arrangement.flying, minimizeProgress, flightCenters.value, holeIndex)
            )
        }
    }
}

/** A pílula de estado de cada conta; os testes medem ela contra a geometria. */
internal const val HUD_STATUS_PILL_TEST_TAG = "hud-status-pill"
internal const val HUD_STRIP_LINE_TEST_TAG = "hud-strip-line"
internal const val HUD_RING_ITEM_TEST_TAG = "hud-ring-item"

/** O deslocamento de cada item pelo arrasto (#584): o capturado segue o ponteiro; as vizinhas, a regra pura. */
private fun reorderShiftOf(drag: HudRingDrag?, shifts: List<Float>?, index: Int): Float = when {
    drag == null || shifts == null -> 0f
    drag.index == index -> drag.offset
    else -> shifts.getOrElse(index) { 0f }
}

/** Traço fino dourado no capturado (#584): só desenho, não muda o tamanho do anel. */
private fun Modifier.hudReorderHalo(): Modifier = drawBehind {
    drawCircle(
        color = AppGargantuaTokens.gold.copy(alpha = HUD_REORDER_HALO_ALPHA),
        radius = (size.minDimension - HUD_REORDER_HALO_WIDTH.toPx()) / 2f,
        style = Stroke(width = HUD_REORDER_HALO_WIDTH.toPx()),
    )
}

private val HUD_REORDER_HALO_WIDTH = 1.5.dp
private const val HUD_REORDER_HALO_ALPHA = 0.6f
private const val HUD_REORDER_SETTLE_THRESHOLD = 0.5f

/**
 * Desloca o item pelo arrasto (#584). O capturado segue o ponteiro sem mola; as vizinhas
 * vão à vaga nova pela mola de `appSpring`, sem overshoot. No soltar, o resíduo de vaga é
 * compensado num salto e a mola assenta em zero. Com movimento reduzido, `appSpring` é corte seco.
 */
@Composable
private fun rememberHudReorderShift(target: Float, dragging: Boolean, drop: HudRingDrop?, delta: Float?): Float {
    val shift = remember { Animatable(0f) }
    val spec = appSpring<Float>(AppMotion.Springs.GENTLE, visibilityThreshold = HUD_REORDER_SETTLE_THRESHOLD)
    LaunchedEffect(target, dragging, drop) {
        when {
            dragging -> shift.snapTo(target)
            drop != null -> {
                shift.snapTo(shift.value - (delta ?: 0f))
                shift.animateTo(0f, spec)
            }
            else -> shift.animateTo(target, spec)
        }
    }
    return shift.value
}

@Composable
private fun HudRingItem(
    minimizeProgress: Float,
    account: HudAccount,
    birthOrder: Int?,
    vertical: Boolean,
    /** A célula do Codenotch: anel e percentual embaixo, sem a palavra. */
    compact: Boolean,
    /** Trocando de modo enquanto uma vizinha sai (K1): 0 é compacto, 1 é completo. */
    toFull: Float?,
    /** A vaga do item na faixa: o vão antes dele e o quanto dela ainda resta. */
    slot: Modifier,
    language: AppLanguage,
    onHovered: () -> Unit,
    onRefresh: () -> Unit,
    onItemPlaced: (LayoutCoordinates) -> Unit,
    onPlaced: (LayoutCoordinates) -> Unit,
    /** Deslocamento ao longo da borda vindo do arrasto (#584); 0 fora dele. */
    reorderShift: Float,
    /** O capturado: segue o ponteiro e leva o halo (#584). */
    reorderDragging: Boolean,
    /** O soltar desta rodada, para assentar sem salto (#584). */
    reorderDrop: HudRingDrop?
) {
    val policy = LocalAppMotionPolicy.current
    val reorderOffset = rememberHudReorderShift(
        target = reorderShift,
        dragging = reorderDragging,
        drop = reorderDrop,
        delta = reorderDrop?.deltas?.get(account.targetKey),
    )
    // Nascimento (API ativada, início do app) e colapso (API desativada).
    val frame = rememberHudRingFrame(account.presence, birthOrder, policy)
    // Minimizar (#576): o anel e a cota em foco trocam pelo quadro da transição, não pelo estado.
    val minimizeFrame = hudMinimizeFrame(minimizeProgress)
    val refreshLabel = hudRefreshAccountLabel(account, language)
    // A ação é **declarada** na semântica, não instalada: um `clickable` aqui
    // consumiria o `down` e o arrasto pelo corpo nunca começaria.
    val itemModifier = slot
        .onGloballyPositioned(onItemPlaced)
        .graphicsLayer { if (vertical) translationY = reorderOffset else translationX = reorderOffset }
        .semantics {
            onClick(label = refreshLabel) {
                onRefresh()
                true
            }
        }
    // O anel sob o ponteiro escolhe a conta do balão.
    val hover = remember { MutableInteractionSource() }
    val isHovered by hover.collectIsHoveredAsState()
    val currentOnHovered by rememberUpdatedState(onHovered)
    LaunchedEffect(isHovered) {
        if (isHovered) currentOnHovered()
    }
    val description = hudRingDescription(account, language)
    // Minimizada (#576): o anel vai a 28 dp; marca, arco e vão encolhem na mesma razão.
    val ringSize = minimizeFrame.ringSize
    val ringScale = ringSize / HUD_RING_SIZE
    val moon = rememberAccountMoonSwap(account.accountEmoji)
    val ring: @Composable () -> Unit = {
        // A marca do fornecedor no centro do anel, como no Codenotch: a conta se
        // reconhece antes de ler o nome, que o notch recolhido nem mostra. Na
        // cor do texto e não no acento — em volta dela já estão os arcos, e o
        // acento ali competiria com a cor de risco deles. **Exceção: a cor que o
        // usuário deu à conta** (issue #275). Com duas contas Claude, o miolo é
        // o único ponto do notch recolhido que diz qual é qual, e ali a escolha
        // é dele — um marcador à parte mudaria a geometria e dividiria espaço
        // com a órbita de sessão ativa.
        Box(
            modifier = Modifier
                .onGloballyPositioned(onPlaced)
                .then(if (reorderDragging) Modifier.hudReorderHalo() else Modifier),
            contentAlignment = Alignment.Center
        ) {
            AppGargantuaRing(
                arcs = account.rings.map { quota -> AppRingArc(quota.fraction, quota.tone, quota.hasForecast) },
                description = description,
                size = ringSize,
                stroke = HUD_RING_STROKE * ringScale,
                gap = HUD_RING_GAP * ringScale,
                active = account.sessionActive,
                attention = account.needsAttention,
                attentionIndex = account.attentionRingIndex,
                refreshing = account.refreshing,
                agentCount = account.runningAgents.size,
                agentStyle = com.usagemonitor.presentation.ui.components.GargantuaAgentStyle.MOONS,
                frame = frame,
                debrisAlphaScale = hudReadingStyle(
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.onSurface,
                    MaterialTheme.colorScheme.onSurfaceVariant
                ).debrisAlphaScale,
                // Dentro da cena (AL1, #517): a frente do disco passa por cima da marca.
                centerContent = {
                    AppProviderMark(
                        source = account.source,
                        // O núcleo é sempre escuro, inclusive dentro de um preset claro.
                        tint = account.accountAccent?.dark ?: AppGargantuaTokens.mark,
                        size = hudRingMarkSize(account.rings.size) * ringScale,
                        modifier = Modifier.graphicsLayer {
                            scaleX = frame.markScale * frame.scale
                            scaleY = frame.markScale * frame.scale
                            alpha = frame.mark
                        }
                    )
                }
            )
            // O emoji da conta (issue #287), selo no canto de cima à direita do
            // anel. Passa só `HUD_EMOJI_BADGE_OVERSHOOT` para fora dele, dentro do
            // respiro do notch: é selo, não item, e não mexe em `hudNotchSizes`.
            // Fica de pé em toda borda, como o texto do balão.
            // A lua (#585): a velha sai pela órbita (−20°, centro do anel) e o novo
            // entra no mesmo canto. Só existe lua velha durante a troca.
            val outgoing = moon.outgoing
            if (outgoing != null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            val swap = accountMoonSwapFrame(moon.elapsed.value)
                            rotationZ = swap.outgoingDegrees
                            alpha = frame.mark * swap.outgoingAlpha
                        }
                ) {
                    AccountEmojiGlyph(
                        emoji = outgoing,
                        size = HUD_EMOJI_BADGE_SIZE,
                        moon = true,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = HUD_EMOJI_BADGE_OVERSHOOT, y = -HUD_EMOJI_BADGE_OVERSHOOT)
                    )
                }
            }
            // O emoji da conta (issue #287) é o selo; na troca, entra com fade e escala.
            val emoji = moon.current
            if (emoji != null) {
                AccountEmojiGlyph(
                    emoji = emoji,
                    size = HUD_EMOJI_BADGE_SIZE,
                    moon = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = HUD_EMOJI_BADGE_OVERSHOOT, y = -HUD_EMOJI_BADGE_OVERSHOOT)
                        .testTag(HUD_ACCOUNT_EMOJI_TEST_TAG)
                        .graphicsLayer {
                            val swap = accountMoonSwapFrame(moon.elapsed.value)
                            alpha = frame.mark * swap.incomingAlpha
                            scaleX = swap.incomingScale
                            scaleY = swap.incomingScale
                        }
                )
            }
        }
    }
    // Uma linha por anel, com a janela (#286); compacta, só a cota em foco. As
    // linhas são desenhadas no tamanho que `stripLineWidth`/`stripLineHeight`
    // medem — a costura com a geometria.
    val lines: @Composable (Boolean, Float) -> Unit = { compactMode, fade ->
        val stripLines = if (compactMode) listOf(account.focusLine) else account.stripLines
        // Compacta, a linha única já é a cota em foco.
        val emphasized = if (compactMode) account.emphasizedStripLineIndex?.let { 0 } else account.emphasizedStripLineIndex
        val emphasisColor = account.tone.color()
        Column(
            modifier = Modifier.graphicsLayer { alpha = frame.text * fade },
            horizontalAlignment = if (vertical || compactMode) Alignment.CenterHorizontally else Alignment.Start
        ) {
            stripLines.forEachIndexed { index, line ->
                HudStripLineText(line, percentColor = if (index == emphasized) emphasisColor else null)
            }
        }
    }
    // A palavra do estado em pílula tonal (issue #322): solta, ela tinha o
    // mesmo peso dos percentuais ao lado e o notch lia "flat". A largura e a
    // altura saem de `statusPillWidth`/`statusPillHeight`, a costura com a
    // geometria.
    val word: @Composable (Float) -> Unit = { fade ->
        AppStatusPill(
            label = account.statusLabel,
            tone = account.tone,
            // Na coluna vertical "Sem projeção" quebra em duas linhas; alinhadas
            // à esquerda elas destoavam do anel e dos percentuais, centrados.
            textAlign = if (vertical) TextAlign.Center else TextAlign.Start,
            maxLines = if (vertical) 2 else 1,
            rollLabelChanges = true,
            outlined = hudIsLight(MaterialTheme.colorScheme.surface),
            modifier = Modifier.testTag(HUD_STATUS_PILL_TEST_TAG).graphicsLayer { alpha = frame.text * fade }
        )
    }
    // Parado, só o texto do modo em vigor existe. Trocando de modo (K1) os dois
    // convivem por fade cruzado, e o anel continua o mesmo nó: um anel novo
    // animaria os arcos do zero, e dado nunca anima errado.
    // Minimizada (#576): anel e cota em foco ao lado, nas duas orientações; sem palavra nem pílula.
    val fullWeight = if (account.minimized) 1f else toFull ?: if (compact) 0f else 1f
    Layout(
        // Minimizada (#576): a célula ocupa a largura reservada pela janela (anel + vão + cota em foco), com a sobra do arredondamento à direita.
        modifier = itemModifier.testTag(HUD_RING_ITEM_TEST_TAG).hoverable(hover)
            .then(if (account.minimized) Modifier.defaultMinSize(minWidth = minimizedRingWithFocusWidth(account)) else Modifier),
        content = {
            Box(Modifier.layoutId(HudItemPart.RING)) { ring() }
            if (account.minimized) {
                Column(modifier = Modifier.layoutId(HudItemPart.FULL)) { lines(true, minimizeFrame.focusLineAlpha) }
            }
            if (!account.minimized && (toFull != null || compact)) {
                Box(Modifier.layoutId(HudItemPart.COMPACT)) { lines(true, 1f - fullWeight) }
            }
            // Compacto, a palavra fica no balão e na descrição do anel: com
            // contas demais ela é o que fazia a faixa atravessar a tela.
            if (!account.minimized && (toFull != null || !compact)) {
                Column(
                    modifier = Modifier.layoutId(HudItemPart.FULL),
                    horizontalAlignment = if (vertical) Alignment.CenterHorizontally else Alignment.Start
                ) {
                    lines(false, fullWeight)
                    word(fullWeight)
                }
            }
        },
        // Minimizada: o texto fica ao lado do anel também na lateral.
        measurePolicy = hudRingItemMeasurePolicy(vertical && !account.minimized, fullWeight)
    )
}

private enum class HudItemPart { RING, COMPACT, FULL }

/** Onde o anel e o texto ficam num modo: empilhados (em pé e compacto) ou lado a lado. */
private class HudItemFrame(val width: Int, val height: Int, val ringX: Int, val ringY: Int, val textX: Int, val textY: Int)

private fun centered(space: Int, size: Int): Int = ((space - size) / 2f).roundToInt()

private fun lerpPx(start: Int, stop: Int, fraction: Float): Int = (start + (stop - start) * fraction).roundToInt()

private fun stackedFrame(ring: Placeable, text: Placeable, gap: Int): HudItemFrame {
    val width = maxOf(ring.width, text.width)
    return HudItemFrame(width, ring.height + gap + text.height, centered(width, ring.width), 0, centered(width, text.width), ring.height + gap)
}

private fun besideFrame(ring: Placeable, text: Placeable, gap: Int): HudItemFrame {
    val height = maxOf(ring.height, text.height)
    return HudItemFrame(ring.width + gap + text.width, height, 0, centered(height, ring.height), ring.width + gap, centered(height, text.height))
}

/**
 * O item da faixa: em pé ou compacto, anel sobre o texto, centrados; deitado e
 * completo, texto ao lado do anel. Parado é a coluna ou a linha de sempre.
 * Trocando de modo, a caixa vai de um tamanho ao outro, cada modo centrado nela,
 * e o anel desliza entre as duas posições.
 */
private fun hudRingItemMeasurePolicy(vertical: Boolean, fullWeight: Float) = MeasurePolicy { measurables, constraints ->
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val clearance = HUD_AGENT_MOON_CLEARANCE.roundToPx()
    val ring = measurables.first { measurable -> measurable.layoutId == HudItemPart.RING }.measure(loose)
    val compactText = measurables.firstOrNull { measurable -> measurable.layoutId == HudItemPart.COMPACT }?.measure(loose)
    val fullText = measurables.firstOrNull { measurable -> measurable.layoutId == HudItemPart.FULL }?.measure(loose)
    val compactFrame = compactText?.let { text -> stackedFrame(ring, text, clearance) }
    val fullFrame = fullText?.let { text ->
        if (vertical) stackedFrame(ring, text, clearance) else besideFrame(ring, text, HUD_RING_BESIDE_GAP.roundToPx())
    }
    val from = compactFrame ?: checkNotNull(fullFrame)
    val to = fullFrame ?: from
    val width = lerpPx(from.width, to.width, fullWeight)
    val height = lerpPx(from.height, to.height, fullWeight)
    layout(width, height) {
        val fromX = centered(width, from.width)
        val fromY = centered(height, from.height)
        val toX = centered(width, to.width)
        val toY = centered(height, to.height)
        ring.place(lerpPx(fromX + from.ringX, toX + to.ringX, fullWeight), lerpPx(fromY + from.ringY, toY + to.ringY, fullWeight))
        if (compactText != null && compactFrame != null) {
            compactText.place(centered(width, compactFrame.width) + compactFrame.textX, centered(height, compactFrame.height) + compactFrame.textY)
        }
        if (fullText != null && fullFrame != null) {
            fullText.place(toX + fullFrame.textX, toY + fullFrame.textY)
        }
    }
}

/**
 * A vaga de um item na faixa: o vão antes dele e o comprimento que ainda resta
 * dela. Quem sai encolhe até zero depois do colapso (K1) — ele já sumiu, então
 * o conteúdo passar da vaga não aparece. Parado é o item com o vão na frente.
 */
private fun Modifier.hudStripSlot(horizontal: Boolean, leadingGap: Dp, sizeScale: Float): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val gap = leadingGap.roundToPx()
        val along = ((if (horizontal) placeable.width else placeable.height) * sizeScale).roundToInt()
        val width = if (horizontal) gap + along else placeable.width
        val height = if (horizontal) placeable.height else gap + along
        layout(width, height) {
            if (horizontal) placeable.place(gap, 0) else placeable.place(0, gap)
        }
    }

/**
 * "7d 72%": a janela no tom secundário e o número no do texto. Sem rótulo é o
 * percentual de sempre, em `labelMedium`.
 *
 * [percentColor] pinta só o número da pior janela em atenção (issue #322). Isso
 * não faz a cor informar sozinha: a pílula ao lado escreve o estado, e o tom do
 * número só aponta **qual** janela o causou.
 */
@Composable
private fun HudStripLineText(line: HudStripLine, percentColor: Color? = null) {
    val numberColor = percentColor ?: MaterialTheme.colorScheme.onSurface
    val label = line.label
    val reading = hudReadingStyle(
        MaterialTheme.colorScheme.surface,
        MaterialTheme.colorScheme.onSurface,
        MaterialTheme.colorScheme.onSurfaceVariant
    )
    // As cores vão como span, para o número antigo sair rolando no tom dele (D5).
    val text = buildAnnotatedString {
        if (label != null) {
            withStyle(SpanStyle(color = reading.prefixColor, fontWeight = reading.prefixWeight)) { append(label) }
            append(" ")
        }
        withStyle(SpanStyle(color = numberColor, fontWeight = reading.valueWeight)) { append(line.percentText) }
    }
    val style = (if (label == null) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall)
        .copy(color = MaterialTheme.colorScheme.onSurface)
    val roll = rememberGargantuaRoll(text)
    Text(
        text = text,
        style = style,
        maxLines = 1,
        onTextLayout = roll.onTextLayout,
        modifier = Modifier.testTag(HUD_STRIP_LINE_TEST_TAG).gargantuaRoll(roll, style)
    )
}

/**
 * A marca cabe dentro do horizonte escuro, acima do disco de acreção.
 *
 * A sessão ativa não entra na conta: a órbita dela gira por fora do anel. Quando
 * ela morava por dentro, a marca da conta trabalhando caía de 14dp para 8dp.
 */
internal fun hudRingMarkSize(arcs: Int): Dp {
    return appGargantuaMarkSize(HUD_RING_SIZE, HUD_RING_STROKE, HUD_RING_GAP, arcs)
}

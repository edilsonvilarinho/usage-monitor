package com.usagemonitor

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.presentation.ui.HudAccount
import com.usagemonitor.presentation.ui.HudPresence
import com.usagemonitor.presentation.ui.HudQuota
import com.usagemonitor.presentation.ui.HUD_RUNNING_AGENT_ROWS
import com.usagemonitor.presentation.ui.components.agentMoonClearance
import com.usagemonitor.presentation.ui.HudStripLine
import com.usagemonitor.domain.entity.isObservedActivitySource
import com.usagemonitor.presentation.ui.components.STATUS_DOT_SIZE
import com.usagemonitor.presentation.ui.components.STATUS_PILL_PADDING_HORIZONTAL
import com.usagemonitor.presentation.ui.components.STATUS_PILL_PADDING_VERTICAL
import com.usagemonitor.presentation.ui.theme.AppChrome
import com.usagemonitor.presentation.ui.theme.AppGargantuaTokens
import com.usagemonitor.presentation.ui.theme.AppSpacing
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Função pura sobre [Dp], como [WindowScreenFit]: é a única forma de afirmar por teste o que a janela vai fazer sem abrir uma janela.
 * **É também a dona do tamanho do conteúdo**: o notch composto usa estes mesmos números como tamanho do contêiner, e não mede nada.
 * Medir e devolver para a janela fecharia o laço `redimensionar → recompor → medir → redimensionar`.
 */

/** A borda da tela em que o notch está colado. Enum novo, não valor novo num existente. */
internal enum class HudEdge {
    TOP, BOTTOM, LEFT, RIGHT;

    /** Colado em cima ou embaixo: as contas ficam lado a lado. */
    val isHorizontal: Boolean
        get() = this == TOP || this == BOTTOM
}

/**
 * Gargantua: 64dp para separar disco de acreção, marca e até três quotas.
 * A geometria compartilha o token com o desenho; o compacto continua sendo
 * escolhido pelo espaço real disponível na borda.
 */
internal val HUD_RING_SIZE = AppGargantuaTokens.size

/**
 * O excesso cabe no respiro do notch e no vão até o texto, e por isso o selo não entra
 * na conta de [hudNotchSizes] — `HudNotchGeometryTest` afirma as duas coisas.
 */
internal val HUD_EMOJI_BADGE_SIZE = 18.dp
internal val HUD_EMOJI_BADGE_OVERSHOOT = 6.dp

/** Espessura de cada arco e o vão entre dois arcos concêntricos. */
internal val HUD_RING_STROKE = 2.5.dp
internal val HUD_RING_GAP = 1.5.dp

/**
 * Os "ombros" côncavos que ligam o notch à borda da tela, um de cada lado. É o
 * que faz o notch ler como parte da borda — a silhueta do Codenotch — em vez de
 * uma pílula flutuando rente a ela.
 */
internal val HUD_NOTCH_SHOULDER = 8.dp

/** Raio dos cantos do lado de dentro do notch. Isento do teto de 10dp: é forma, não painel. */
internal val HUD_NOTCH_RADIUS = 14.dp

/** Margem transparente para a sombra nos três lados que não encostam na borda. */
internal val HUD_SHADOW_MARGIN = 16.dp

internal val HUD_NOTCH_PADDING_ALONG = 12.dp
internal val HUD_NOTCH_PADDING_ACROSS = 8.dp
internal val HUD_ITEM_GAP = 12.dp
internal val HUD_RING_TEXT_GAP = 6.dp

/** Folga do anel ao texto empilhado: a órbita das luas mede 12 dp além do anel de 64 dp (A07, #714). */
internal val HUD_AGENT_MOON_CLEARANCE: Dp = agentMoonClearance(HUD_RING_SIZE.value).dp

/** Folga do anel ao texto lado a lado: a folga da órbita, quando maior que a folga de texto (A07). */
internal val HUD_RING_BESIDE_GAP: Dp = maxOf(HUD_RING_TEXT_GAP, HUD_AGENT_MOON_CLEARANCE)

/** Linha de texto `labelMedium` (percentual) e `labelSmall` (palavra, contagem). */
internal val HUD_PERCENT_LINE = 16.dp
internal val HUD_WORD_LINE = 14.dp

/** Linha `labelSmall` de uma janela com rótulo ("7d 72%"). */
internal val HUD_STRIP_LINE = 14.dp

/** Avanço por caractere: 12sp × 0,6 da Plex Mono, e 10sp × 0,6 + o espaçamento de 0,7. */
private const val PERCENT_ADVANCE_DP = 7.2f
private const val WORD_ADVANCE_DP = 6.7f

/** Palavra mais longa que cabe numa linha da coluna vertical antes de quebrar. */
private const val VERTICAL_WORD_LINE_CHARS = 8

/** O ícone da contagem, que mora no cabeçalho do balão da engrenagem (#269). */
internal val HUD_COUNTDOWN_ICON = 12.dp

/** Vão entre o ícone e o texto da contagem, o mesmo `spacedBy` do `HudCountdown`. */
internal val HUD_COUNTDOWN_GAP = 4.dp

/**
 * Quanto falta do intervalo de coleta, de 1 (acabou de coletar) a 0 (coleta agora): é o setor que o relógio da contagem mostra (#293).
 * O despertar por reset antecipa [nextRefreshAt], e o relógio salta para menos, o que é verdade; o que passa do intervalo fica cheio.
 */
internal fun hudRefreshFraction(nextRefreshAt: Instant, now: Instant, interval: Duration): Float {
    if (interval <= Duration.ZERO) return 0f
    return ((nextRefreshAt - now) / interval).toFloat().coerceIn(0f, 1f)
}

/**
 * [collapsed] é o **notch**, parado ou aberto: ele não cresce mais. [expanded] é o que a janela
 * precisa com o ponteiro em cima — o notch, a folga da cauda e o **maior** balão possível ao lado dele, do lado de dentro da tela.
 */
internal data class HudNotchSizes(
    val collapsed: DpSize,
    val expanded: DpSize,
    /** O balão maior, com a cauda; é o teto de todos. */
    val balloon: DpSize = DpSize(0.dp, 0.dp),
    /**
     * O notch com as duas alças, uma além de cada ponta. É o tamanho da janela
     * **durante o arrasto**: simétrico ao longo da borda, o centro da janela
     * continua sendo o centro do notch, que é o que o encaixe lê.
     */
    val withHandles: DpSize = collapsed,
    /**
     * A faixa compacta do Codenotch: por conta só o anel e a cota em foco
     * embaixo, com a janela, sem a palavra. Liga sozinha quando a faixa completa passa do
     * comprimento que a borda comporta ([hudNotchSizes], `maxAlong`).
     */
    val compact: Boolean = false
)

/**
 * **Com contas demais para a borda, o notch fica compacto**: se a faixa completa passa de [maxAlong], cada conta vira só anel e a cota em foco embaixo,
 * com a janela ([HudAccount.focusLine]) — a célula do Codenotch —, e a palavra sai.
 */
internal fun hudNotchSizes(
    accounts: List<HudAccount>,
    edge: HudEdge,
    fallbackLabel: String,
    hasUpdateIndicator: Boolean,
    /** O comprimento que a faixa completa pode ter antes de virar compacta. */
    maxAlong: Dp = Dp.Infinity,
    /** A atualização pendente tem ação no balão da engrenagem (todo estado menos baixando). */
    hasUpdateAction: Boolean = false,
    /** Altura útil da tela, já na densidade de composição. */
    maxWindowHeight: Dp = Dp.Infinity
): HudNotchSizes {
    val full = if (edge.isHorizontal) {
        horizontalCollapsed(accounts, fallbackLabel, compact = false)
    } else {
        verticalCollapsed(accounts, fallbackLabel, compact = false)
    }
    val fullAlong = if (edge.isHorizontal) full.width else full.height
    val compact = accounts.isNotEmpty() && fullAlong > maxAlong
    val collapsed = when {
        !compact -> full
        edge.isHorizontal -> horizontalCollapsed(accounts, fallbackLabel, compact = true)
        else -> verticalCollapsed(accounts, fallbackLabel, compact = true)
    }
    // A ponta de perto leva duas alças (a mão e o alfinete do modo recolher,
    // #400) e a de longe uma; a reserva é simétrica, duas de cada lado, para o
    // centro da janela de arrasto continuar sendo o centro do notch.
    val handlesReach = (HUD_HANDLE_GAP + HUD_HANDLE_SIZE) * HUD_HANDLES_PER_SIDE * 2
    val withHandles = if (edge.isHorizontal) {
        DpSize(collapsed.width + handlesReach, collapsed.height)
    } else {
        DpSize(collapsed.width, collapsed.height + handlesReach)
    }
    // O balão da engrenagem existe mesmo sem conta nenhuma: é a saída do modo.
    val availableBalloonHeight = (maxWindowHeight - HUD_SHADOW_MARGIN * 2 -
        if (edge.isHorizontal) collapsed.height + HUD_BALLOON_GAP else 0.dp).coerceAtLeast(0.dp)
    // Com buraco, o balão do buraco é a lista (cabeçalho + linhas) ou a conta mais alta com a faixa de volta.
    val arrangement = hudColumnArrangement(accounts)
    val holeHeight = if (arrangement.hasHole) {
        maxOf(
            hudBlackHoleListBalloonHeight(arrangement.holeMembers.size),
            (arrangement.holeMembers.maxOfOrNull { index -> hudBlackHoleAccountBalloonHeight(accounts[index], availableBalloonHeight) } ?: 0.dp)
        )
    } else {
        0.dp
    }
    val tallest = maxOf(
        accounts.maxOfOrNull { account -> hudBalloonHeight(account, availableBalloonHeight) } ?: 0.dp,
        hudAppBalloonHeight(hasUpdateIndicator, hasUpdateAction),
        holeHeight
    )
    // O balão não gira com a borda: é texto, e fica sempre de pé.
    val balloon = DpSize(HUD_BALLOON_WIDTH, tallest)
    val expanded = if (edge.isHorizontal) {
        DpSize(maxOf(withHandles.width, balloon.width), collapsed.height + HUD_BALLOON_GAP + balloon.height)
    } else {
        DpSize(collapsed.width + HUD_BALLOON_GAP + balloon.width, maxOf(withHandles.height, balloon.height))
    }
    return HudNotchSizes(collapsed = collapsed, expanded = expanded, balloon = balloon, withHandles = withHandles, compact = compact)
}

/**
 * Os tamanhos da lista em tela e da mesma lista sem as contas que estão saindo (K1). A janela usa o primeiro até a vaga fechar — nenhum redimensionamento
 * por quadro —, e o notch é desenhado recolhendo até o segundo dentro dela. Sem ninguém saindo, os dois são o mesmo.
 */
internal fun hudNotchSizesWithDeparture(
    accounts: List<HudAccount>,
    edge: HudEdge,
    fallbackLabel: String,
    hasUpdateIndicator: Boolean,
    maxAlong: Dp,
    hasUpdateAction: Boolean,
    maxWindowHeight: Dp = Dp.Infinity
): Pair<HudNotchSizes, HudNotchSizes> {
    val sizes = hudNotchSizes(accounts, edge, fallbackLabel, hasUpdateIndicator, maxAlong, hasUpdateAction, maxWindowHeight)
    val staying = accounts.filter { account -> account.presence != HudPresence.LEAVING }
    if (staying.size == accounts.size) return sizes to sizes
    return sizes to hudNotchSizes(staying, edge, fallbackLabel, hasUpdateIndicator, maxAlong, hasUpdateAction, maxWindowHeight)
}

/**
 * Um disco de 32dp é o alvo de clique que o resto do app já usa; paradas elas são só um arco na margem da sombra,
 * que a janela recolhida já tem, e não custam área de clique engolida.
 */
internal val HUD_HANDLE_SIZE = 32.dp
internal val HUD_HANDLE_GAP = 6.dp

/** Alças reservadas em cada ponta: a de perto tem a mão e o alfinete (#400). */
internal const val HUD_HANDLES_PER_SIDE = 2

/**
 * A faixa do notch recolhido no modo "recolher quando parada" (#400): rente à
 * borda, do comprimento do notch, com um ponto de risco por conta. A janela não
 * muda; só o desenho e a área de clique parada encolhem para ela.
 */
internal val HUD_RETRACTED_STRIP = 10.dp
/**
 * A fração da borda que a faixa completa pode ocupar antes de virar compacta.
 * Em cima e embaixo, menos da metade: o notch divide a borda com títulos e abas de outras janelas.
 */
internal fun hudMaxAlongFraction(edge: HudEdge): Float = if (edge.isHorizontal) 0.45f else 0.8f

/** Largura do balão: o teto do card do Codenotch (246px), com folga para "Reinicia ter 21h00". */
internal val HUD_BALLOON_WIDTH = 264.dp
internal val HUD_BALLOON_PADDING = 12.dp

/** A distância entre o notch e o balão, que a cauda atravessa. */
internal val HUD_BALLOON_GAP = 10.dp

/** Base da cauda, ao longo da borda. */
internal val HUD_BALLOON_TAIL_BASE = 26.dp

/** Linhas do balão, todas de altura fixa: é o que torna a altura calculável sem medir. */
internal val HUD_BALLOON_HEADER = 24.dp
internal val HUD_BALLOON_SECTION_GAP = 10.dp
internal val HUD_BALLOON_QUOTA_TITLE = 16.dp

/** Linha de corpo (bodySmall, lineHeight 17 sp): cabeçalho do bloco de agentes e título + estado de cada agente. */
internal val HUD_BALLOON_BODY_LINE = 17.dp
internal val HUD_BALLOON_BAR_ROW = 12.dp
internal val HUD_BALLOON_QUOTA_DETAIL = 14.dp
internal val HUD_BALLOON_GROUP_HEADER = 16.dp
internal val HUD_BALLOON_GROUP_PADDING = 8.dp
internal val HUD_BALLOON_FOOTER = 14.dp

/** A fileira de botões: o alvo de 28dp do rodapé. */
internal val HUD_BALLOON_ACTIONS = 28.dp

private val HUD_BALLOON_QUOTA_BLOCK = HUD_BALLOON_QUOTA_TITLE + HUD_BALLOON_BAR_ROW + HUD_BALLOON_QUOTA_DETAIL

/**
 * É a mesma sequência que `HudBalloon` compõe, e `HudNotchTest` afirma que as duas batem.
 */
internal fun hudBalloonHeight(account: HudAccount, maxHeight: Dp = Dp.Infinity): Dp {
    if (account.source.isObservedActivitySource()) return hudObservedBalloonHeight(account, maxHeight)
    var height = HUD_BALLOON_PADDING * 2 + HUD_BALLOON_HEADER
    hudQuotaRuns(account.quotas).forEach { run ->
        height += if (run.group == null) {
            (HUD_BALLOON_SECTION_GAP + HUD_BALLOON_QUOTA_BLOCK) * run.quotas.size
        } else {
            HUD_BALLOON_SECTION_GAP + HUD_BALLOON_GROUP_HEADER + HUD_BALLOON_GROUP_PADDING * 2 +
                HUD_BALLOON_QUOTA_BLOCK * run.quotas.size + HUD_BALLOON_SECTION_GAP * (run.quotas.size - 1)
        }
    }
    // A caixa "Sessões CLI" (sinais e agentes) é uma só: a mesma função que o balão usa para desenhá-la.
    val sessionBox = hudSessionBoxHeight(account.sessionSignals.size, account.runningAgents.size)
    if (sessionBox > 0.dp) {
        height += HUD_BALLOON_SECTION_GAP + sessionBox
    }
    if (account.detailLine != null) {
        height += HUD_BALLOON_SECTION_GAP + HUD_BALLOON_FOOTER
    }
    // A linha de resets de limite (#571) existe só quando a API informa o bloco.
    if (account.bankedResetCount != null) {
        height += HUD_BALLOON_SECTION_GAP + HUD_BALLOON_QUOTA_TITLE
    }
    // A linha de créditos extras existe só quando a API informa o saldo; ocupa a mesma altura da de resets.
    if (account.extraCredits != null) {
        height += HUD_BALLOON_SECTION_GAP + HUD_BALLOON_QUOTA_TITLE
    }
    // A fileira de botões do card — o histórico existe em toda conta.
    height += HUD_BALLOON_SECTION_GAP + HUD_BALLOON_ACTIONS
    return height
}

/**
 * O aviso dos sinais de sessão no balão da conta (F10): o mesmo `AppBanner` do
 * aviso de atualização, título numa linha e um sinal por linha de detalhe.
 */

/** Padding interno da caixa "Sessões CLI" e altura de cada linha de sinal. */
internal val HUD_SESSION_BOX_PADDING = 8.dp
internal val HUD_SESSION_SIGNAL_LINE = 17.dp

internal fun hudSessionBannerHeight(signals: Int): Dp = HUD_SESSION_BOX_PADDING * 2 + HUD_BALLOON_QUOTA_TITLE + HUD_SESSION_SIGNAL_LINE * signals

/**
 * Altura da caixa "Sessões CLI": título, os sinais (se houver) e, abaixo, o bloco de agentes (se houver).
 * Única fonte: o balão e `hudObservedFixedHeight` somam esta função.
 */
internal fun hudSessionBoxHeight(signalCount: Int, agentCount: Int): Dp {
    if (signalCount <= 0 && agentCount <= 0) return 0.dp
    val head = if (signalCount > 0) hudSessionBannerHeight(signalCount) else HUD_SESSION_BOX_PADDING * 2 + HUD_BALLOON_QUOTA_TITLE
    if (agentCount <= 0) return head
    val inner = if (signalCount > 0) AppSpacing.sm else 0.dp
    return head + inner + hudRunningAgentsBlockHeight(agentCount)
}

/**
 * Bloco de agentes em execução no balão: cabeçalho, duas linhas por agente visível (título e
 * estado; subtítulo) e a linha de "+N" quando há agente oculto. Única fonte de altura do bloco.
 */
internal fun hudRunningAgentsBlockHeight(agentCount: Int): Dp {
    if (agentCount <= 0) return 0.dp
    val visible = minOf(agentCount, HUD_RUNNING_AGENT_ROWS)
    val moreLine = if (agentCount > HUD_RUNNING_AGENT_ROWS) HUD_WORD_LINE else 0.dp
    return HUD_BALLOON_BODY_LINE + (HUD_BALLOON_BODY_LINE + HUD_WORD_LINE) * visible + moreLine
}

/** As linhas do balão da engrenagem. */
internal val HUD_APP_BALLOON_ACTIONS = HUD_BALLOON_ACTIONS

/** F10: versão e contagem numa linha própria, sob o título. */
internal val HUD_APP_BALLOON_STATUS = 16.dp

/**
 * Título numa linha (`titleSmall`, 16) e detalhe em até duas (`bodySmall`, 17 cada), dentro do padding vertical de 8dp do banner.
 * Altura fixa para a geometria somar sem medir; o conteúdo centra, e um detalhe de uma linha só deixa folga igual em cima e embaixo.
 */
internal const val HUD_APP_BALLOON_UPDATE_DETAIL_LINES = 2
internal val HUD_APP_BALLOON_UPDATE_BANNER = 8.dp * 2 + 16.dp + 17.dp * HUD_APP_BALLOON_UPDATE_DETAIL_LINES

/**
 * A largura do texto dentro do banner: a coluna do balão menos o padding de 12dp
 * do `AppBanner` de cada lado, a barra de tom de 2dp e o vão de 12dp até o texto.
 */
internal val HUD_APP_BALLOON_UPDATE_TEXT_WIDTH =
    HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2 - AppSpacing.md * 2 - 2.dp - AppSpacing.md

internal fun hudAppBalloonHeight(hasUpdateIndicator: Boolean, hasUpdateAction: Boolean = false): Dp {
    var height = HUD_BALLOON_PADDING * 2 + HUD_BALLOON_HEADER + HUD_APP_BALLOON_STATUS +
        HUD_BALLOON_SECTION_GAP + HUD_APP_BALLOON_ACTIONS +
        HUD_BALLOON_SECTION_GAP + AppChrome.control
    if (hasUpdateIndicator) {
        height += HUD_BALLOON_SECTION_GAP + HUD_APP_BALLOON_UPDATE_BANNER
        if (hasUpdateAction) {
            height += HUD_BALLOON_SECTION_GAP + AppChrome.control
        }
    }
    return height
}

/** Cotas vizinhas do mesmo grupo, na ordem da API; grupo nulo é cota solta. */
internal data class HudQuotaRun(val group: String?, val quotas: List<HudQuota>)

internal fun hudQuotaRuns(quotas: List<HudQuota>): List<HudQuotaRun> {
    val runs = mutableListOf<HudQuotaRun>()
    quotas.forEach { quota ->
        val last = runs.lastOrNull()
        if (last != null && last.group != null && last.group == quota.group) {
            runs[runs.lastIndex] = last.copy(quotas = last.quotas + quota)
        } else {
            runs += HudQuotaRun(quota.group, listOf(quota))
        }
    }
    return runs
}

internal fun horizontalCollapsed(
    accounts: List<HudAccount>,
    fallbackLabel: String,
    compact: Boolean
): DpSize {
    // As minimizadas saem da faixa e viram a célula do buraco negro (#612, A04b), no fim, como na vertical.
    val arrangement = hudColumnArrangement(accounts)
    val shown = arrangement.shown.map { index -> accounts[index] }
    val hole = arrangement.hasHole
    val items = if (accounts.isEmpty()) {
        listOf(HUD_RING_SIZE + HUD_RING_BESIDE_GAP + wordWidth(fallbackLabel))
    } else {
        shown.map { account ->
            if (compact) {
                // Compacta: a cota em foco embaixo do anel, sem a palavra.
                maxOf(HUD_RING_SIZE, stripLineWidth(account.focusLine))
            } else {
                val widestLine = account.stripLines.maxOf { line -> stripLineWidth(line) }
                HUD_RING_SIZE + HUD_RING_BESIDE_GAP + maxOf(widestLine, statusPillWidth(account.statusLabel))
            }
        }
    }
    // Só as contas: a contagem mora no balão da engrenagem (issue #269) e a
    // atualização pendente é o ponto da engrenagem (issue #291).
    val all = if (hole) items + HUD_BLACK_HOLE_CELL_SIZE else items
    val along = all.fold(0.dp) { sum, width -> sum + width } + HUD_ITEM_GAP * (all.size - 1).coerceAtLeast(0)
    // A espessura é a da conta mais alta entre as que ficam na faixa: com duas janelas o texto passa do anel.
    // Com buraco, o piso transversal é a célula de 106 dp menos o padding (#612, A04b), como na vertical.
    val shownAcross = shown.maxOfOrNull { account ->
        if (compact) HUD_RING_SIZE + HUD_AGENT_MOON_CLEARANCE + stripLineHeight(account.focusLine)
        else maxOf(HUD_RING_SIZE, stripLinesHeight(account) + statusPillHeight(1))
    } ?: 0.dp
    val floor = if (hole) HUD_BLACK_HOLE_CELL_SIZE - HUD_NOTCH_PADDING_ACROSS * 2 else HUD_RING_SIZE
    val across = when {
        accounts.isEmpty() -> maxOf(HUD_RING_SIZE, HUD_PERCENT_LINE + HUD_WORD_LINE)
        else -> maxOf(floor, shownAcross)
    }
    return DpSize(
        width = along + HUD_NOTCH_PADDING_ALONG * 2 + HUD_NOTCH_SHOULDER * 2,
        height = across + HUD_NOTCH_PADDING_ACROSS * 2
    )
}

internal fun verticalCollapsed(
    accounts: List<HudAccount>,
    fallbackLabel: String,
    compact: Boolean
): DpSize {
    // As minimizadas saem da coluna e viram uma célula do buraco negro (#600), no fim.
    val arrangement = hudColumnArrangement(accounts)
    val shown = arrangement.shown.map { index -> accounts[index] }
    val hole = arrangement.hasHole
    // A palavra solta do estado sem contas e a pílula de cada conta (#322) têm
    // larguras diferentes: a pílula soma a folga, o ponto e o vão.
    val wordWidths = when {
        accounts.isEmpty() -> listOf(verticalWordLineWidth(fallbackLabel))
        compact -> emptyList()
        else -> shown.map { account -> verticalStatusPillWidth(account.statusLabel) }
    }
    val shownHeights = if (accounts.isEmpty()) {
        listOf(HUD_RING_SIZE + HUD_AGENT_MOON_CLEARANCE + HUD_WORD_LINE * verticalWordLines(fallbackLabel))
    } else {
        shown.map { account ->
            if (compact) {
                HUD_RING_SIZE + HUD_AGENT_MOON_CLEARANCE + stripLineHeight(account.focusLine)
            } else {
                HUD_RING_SIZE + HUD_AGENT_MOON_CLEARANCE + stripLinesHeight(account) + statusPillHeight(verticalWordLines(account.statusLabel))
            }
        }
    }
    // Célula do buraco (#612, C1): 106 dp na altura, sem linha da contagem, e o vão até ela.
    val all = if (hole) shownHeights + HUD_BLACK_HOLE_CELL_SIZE else shownHeights
    val along = all.fold(0.dp) { sum, height -> sum + height } + HUD_ITEM_GAP * (all.size - 1).coerceAtLeast(0)
    val widestWord = wordWidths.maxOrNull() ?: 0.dp
    val widestPercent = shown.maxOfOrNull { account ->
        when {
            compact -> stripLineWidth(account.focusLine)
            else -> account.stripLines.maxOf { line -> stripLineWidth(line) }
        }
    } ?: 0.dp
    // Piso de 64 dp (HUD_RING_SIZE) para contas comuns; com buraco, piso de 90 dp (a célula de 106 dp sai na margem, #612, C1), só nesta borda.
    val floor = if (hole) HUD_BLACK_HOLE_CELL_SIZE - HUD_NOTCH_PADDING_ACROSS * 2 else HUD_RING_SIZE
    val across = maxOf(floor, widestWord, widestPercent)
    return DpSize(
        width = across + HUD_NOTCH_PADDING_ACROSS * 2,
        height = along + HUD_NOTCH_PADDING_ALONG * 2 + HUD_NOTCH_SHOULDER * 2
    )
}

internal fun percentWidth(text: String): Dp = charWidth(text.length, PERCENT_ADVANCE_DP)

/**
 * Uma linha do texto do notch (#286). Sem rótulo é o percentual de sempre, em
 * `labelMedium`; com rótulo ("7d 72%") é `labelSmall`, que é o que deixa duas
 * janelas caberem quase na espessura do anel.
 */
internal fun stripLineWidth(line: HudStripLine): Dp =
    if (line.label == null) percentWidth(line.percentText) else wordWidth(line.text)

internal fun stripLineHeight(line: HudStripLine): Dp =
    if (line.label == null) HUD_PERCENT_LINE else HUD_STRIP_LINE

/** As linhas de uma conta empilhadas, uma por anel. */
internal fun stripLinesHeight(account: HudAccount): Dp =
    account.stripLines.fold(0.dp) { sum, line -> sum + stripLineHeight(line) }

internal fun wordWidth(text: String): Dp = charWidth(text.length, WORD_ADVANCE_DP)

/**
 * Lido das constantes da primitiva, não repetido — o dia em que ela mudar, a janela acompanha.
 */
// Getter e não valor: `TEXT_PIXEL_ROUNDING_SLACK` é declarado mais abaixo, e um
// `val` de topo inicializado antes dele o leria ainda nulo.
internal val STATUS_PILL_CHROME_WIDTH: Dp
    get() = STATUS_PILL_PADDING_HORIZONTAL * 2 + STATUS_DOT_SIZE + AppSpacing.xs + TEXT_PIXEL_ROUNDING_SLACK

internal fun statusPillWidth(label: String): Dp = STATUS_PILL_CHROME_WIDTH + wordWidth(label)

/** A pílula com [lines] linhas de palavra: a folga de cima e de baixo soma uma vez. */
internal fun statusPillHeight(lines: Int): Dp = HUD_WORD_LINE * lines + STATUS_PILL_PADDING_VERTICAL * 2

private fun verticalStatusPillWidth(label: String): Dp = STATUS_PILL_CHROME_WIDTH + verticalWordLineWidth(label)

/**
 * Largura de [chars] caracteres mais a folga do arredondamento em pixel.
 */
private fun charWidth(chars: Int, advance: Float): Dp = ceil(chars * advance).dp + TEXT_PIXEL_ROUNDING_SLACK

private val TEXT_PIXEL_ROUNDING_SLACK = 1.dp

/** "Sem projeção" quebra em duas linhas na coluna estreita; palavra curta, uma. */
internal fun verticalWordLines(word: String): Int {
    return if (word.length > VERTICAL_WORD_LINE_CHARS && word.contains(' ')) 2 else 1
}

internal fun verticalWordLineWidth(word: String): Dp {
    if (verticalWordLines(word) == 1) return wordWidth(word)
    val longestLine = word.split(' ').maxOf { part -> part.length }
    return charWidth(longestLine, WORD_ADVANCE_DP)
}

/** Onde a janela da HUD fica e onde, dentro dela, está o centro do notch. */
internal data class HudWindowBounds(
    val x: Dp,
    val y: Dp,
    val size: DpSize,
    /** Centro do notch ao longo da borda, em coordenadas da janela. */
    val notchCenterInWindow: Dp
)

/**
 * Perto de um canto o centro do notch é preso para que [reserveAlong] caiba inteiro na tela, e a janela desliza em volta dele;
 * é por isso que o centro volta junto: quem compõe o posiciona por ele.
 */
internal fun hudWindowBounds(
    edge: HudEdge,
    offsetFraction: Float,
    contentSize: DpSize,
    area: ScreenWorkArea,
    margin: Dp = HUD_SHADOW_MARGIN,
    reserveAlong: Dp = if (edge.isHorizontal) contentSize.width else contentSize.height
): HudWindowBounds {
    val fraction = offsetFraction.coerceIn(0f, 1f)
    val alongContent = if (edge.isHorizontal) contentSize.width else contentSize.height
    val acrossContent = if (edge.isHorizontal) contentSize.height else contentSize.width
    val alongWindow = alongContent + margin * 2
    val acrossWindow = acrossContent + margin

    val areaStart = if (edge.isHorizontal) area.x else area.y
    val areaLength = if (edge.isHorizontal) area.size.width else area.size.height
    val lowest = areaStart + margin + reserveAlong / 2
    val highest = (areaStart + areaLength - margin - reserveAlong / 2).coerceAtLeast(lowest)
    val center = (areaStart + areaLength * fraction).coerceIn(lowest, highest)
    val start = (center - alongWindow / 2)
        .coerceAtMost(areaStart + areaLength - alongWindow)
        .coerceAtLeast(areaStart)
    val centerInWindow = center - start

    return when (edge) {
        HudEdge.TOP -> HudWindowBounds(start, area.y, DpSize(alongWindow, acrossWindow), centerInWindow)
        HudEdge.BOTTOM -> HudWindowBounds(
            start, area.y + area.size.height - acrossWindow, DpSize(alongWindow, acrossWindow), centerInWindow
        )
        HudEdge.LEFT -> HudWindowBounds(area.x, start, DpSize(acrossWindow, alongWindow), centerInWindow)
        HudEdge.RIGHT -> HudWindowBounds(
            area.x + area.size.width - acrossWindow, start, DpSize(acrossWindow, alongWindow), centerInWindow
        )
    }
}

/**
 * A janela encaixada, **a mesma parada e aberta**: o espaço do notch aberto com o balão, e o notch no mesmo ponto da tela nos dois estados.
 * As duas prendem o centro do notch pela reserva do notch com as alças, então abrir perto de um canto não o faz andar;
 * quem se ajusta ao canto é o balão, que o composable prende dentro da janela.
 */
internal fun hudDockedWindowBounds(
    edge: HudEdge,
    offsetFraction: Float,
    sizes: HudNotchSizes,
    area: ScreenWorkArea
): HudWindowBounds = hudWindowBounds(edge, offsetFraction, sizes.expanded, area, reserveAlong = sizes.handlesAlong(edge))

/**
 * Pixel transparente engole clique (C11), e a janela parada tem o tamanho da aberta ([hudDockedWindowBounds]): sem recorte, o espaço do balão seria
 * uma faixa invisível que rouba o clique da janela de baixo. O recorte também corta a pintura, e é por isso que a sombra cabe nele: ela nunca passa de
 * [HUD_SHADOW_MARGIN].
 */
internal fun hudRestHitRegion(
    edge: HudEdge,
    window: HudWindowBounds,
    sizes: HudNotchSizes,
    /** Modo recolher (#400): parado, só a faixa de [HUD_RETRACTED_STRIP] recebe o ponteiro. */
    retracted: Boolean = false
): DpRect {
    val alongLength = if (edge.isHorizontal) window.size.width else window.size.height
    val acrossLength = if (edge.isHorizontal) window.size.height else window.size.width
    val notchAlong = if (edge.isHorizontal) sizes.collapsed.width else sizes.collapsed.height
    val notchAcross = when {
        retracted -> HUD_RETRACTED_STRIP
        edge.isHorizontal -> sizes.collapsed.height
        else -> sizes.collapsed.width
    }
    val notchStart = (window.notchCenterInWindow - notchAlong / 2)
        .coerceIn(0.dp, (alongLength - notchAlong).coerceAtLeast(0.dp))
    val alongStart = (notchStart - HUD_SHADOW_MARGIN).coerceAtLeast(0.dp)
    val alongEnd = (notchStart + notchAlong + HUD_SHADOW_MARGIN).coerceAtMost(alongLength)
    val acrossReach = (notchAcross + HUD_SHADOW_MARGIN).coerceAtMost(acrossLength)
    return when (edge) {
        HudEdge.TOP -> DpRect(alongStart, 0.dp, alongEnd, acrossReach)
        HudEdge.BOTTOM -> DpRect(alongStart, acrossLength - acrossReach, alongEnd, acrossLength)
        HudEdge.LEFT -> DpRect(0.dp, alongStart, acrossReach, alongEnd)
        HudEdge.RIGHT -> DpRect(acrossLength - acrossReach, alongStart, acrossLength, alongEnd)
    }
}

/**
 * A janela durante o arrasto: o notch com as alças, simétrica ao longo da borda, **com o notch no mesmo ponto da tela** em que estava aberto ou parado.
 * É daqui que o arrasto parte (issue #288).
 */
internal fun hudDragWindowBounds(
    edge: HudEdge,
    offsetFraction: Float,
    sizes: HudNotchSizes,
    area: ScreenWorkArea
): HudWindowBounds = hudWindowBounds(edge, offsetFraction, sizes.withHandles, area)

private fun HudNotchSizes.handlesAlong(edge: HudEdge): Dp = if (edge.isHorizontal) withHandles.width else withHandles.height

/** Uma posição de notch gravada: a borda e o centro ao longo dela, em fração da tela. */
internal data class HudPlacement(val edge: HudEdge, val offsetFraction: Float) {
    companion object {
        /**
         * Estreia no topo, perto da direita — onde a pílula antiga nascia —, e não
         * no centro: o centro do topo é onde fica o título das janelas
         * maximizadas, que o notch cobriria na primeira abertura.
         */
        val Default = HudPlacement(HudEdge.TOP, 0.82f)
    }
}

/**
 * Onde o notch gruda quando é solto com o centro em ([centerX], [centerY]): na
 * borda mais próxima da tela, e na fração correspondente ao longo dela. Tela sem
 * medida devolve a posição de estreia.
 */
internal fun nearestHudPlacement(centerX: Dp, centerY: Dp, area: ScreenWorkArea): HudPlacement {
    val width = area.size.width.value
    val height = area.size.height.value
    if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f ||
        !centerX.value.isFinite() || !centerY.value.isFinite()
    ) {
        return HudPlacement.Default
    }
    val fromLeft = (centerX - area.x).value
    val fromTop = (centerY - area.y).value
    val distances = mapOf(
        HudEdge.TOP to abs(fromTop),
        HudEdge.BOTTOM to abs(height - fromTop),
        HudEdge.LEFT to abs(fromLeft),
        HudEdge.RIGHT to abs(width - fromLeft)
    )
    val edge = distances.minBy { (_, distance) -> distance }.key
    val fraction = if (edge.isHorizontal) fromLeft / width else fromTop / height
    return HudPlacement(edge, fraction.coerceIn(0f, 1f))
}

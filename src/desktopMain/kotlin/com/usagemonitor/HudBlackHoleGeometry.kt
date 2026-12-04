package com.usagemonitor

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usagemonitor.presentation.ui.HudAccount
import com.usagemonitor.presentation.ui.components.HUD_BLACK_HOLE_GLYPH_EXTENT
import com.usagemonitor.presentation.ui.components.HUD_BLACK_HOLE_ORBIT_RADIUS

/** Cabeçalho da lista do buraco e altura de cada linha (#600, A05). */
internal val HUD_BLACK_HOLE_LIST_HEADER = 24.dp
internal val HUD_BLACK_HOLE_LIST_ROW = 28.dp

/** Faixa "← N no buraco" no topo do balão de uma conta vinda do buraco (#600, A05). */
internal val HUD_BLACK_HOLE_BACK_STRIP = 24.dp

/** Nota "volta sozinha quando couber" sob a conta auto-minimizada do buraco (#600, A05). Altura fixa. */
internal val HUD_BLACK_HOLE_AUTO_NOTE = 24.dp

/**
 * Célula do buraco (#602, A05; #611): a órbita mais a extensão do glifo para cada lado, 2 × (38 + 15) = 106 dp (#612, C1).
 * Constante, nunca por quadro.
 */
internal val HUD_BLACK_HOLE_CELL_SIZE: Dp = (HUD_BLACK_HOLE_ORBIT_RADIUS + HUD_BLACK_HOLE_GLYPH_EXTENT) * 2f

/** Altura da lista do buraco com [count] contas: cabeçalho mais uma linha por conta (#600, A05). */
internal fun hudBlackHoleListHeight(count: Int): Dp = HUD_BLACK_HOLE_LIST_HEADER + HUD_BLACK_HOLE_LIST_ROW * count

/**
 * Altura do balão com a lista de [count] contas: o conteúdo mais o padding que `HudBalloon` põe dos dois lados (#718).
 * A altura do corpo do balão sempre inclui o padding, como `hudBalloonHeight` já faz para a conta.
 */
internal fun hudBlackHoleListBalloonHeight(count: Int): Dp = hudBlackHoleListHeight(count) + HUD_BALLOON_PADDING * 2

/**
 * Altura do balão de uma conta aberta a partir do buraco (#600, A05): o conteúdo, a faixa de volta e, na
 * auto-minimizada, a nota de altura fixa. Sem a nota, ela ficava fora da altura medida.
 */
internal fun hudBlackHoleAccountBalloonHeight(account: HudAccount, maxBodyHeight: Dp = Dp.Infinity): Dp =
    hudBalloonHeight(account, maxBodyHeight) + HUD_BLACK_HOLE_BACK_STRIP +
        if (account.autoMinimized) HUD_BLACK_HOLE_AUTO_NOTE else 0.dp

/**
 * Conta do buraco que o balão mostra, ou null quando mostra a lista (A08). Única escolha: o conteúdo e a altura usam esta função.
 */
internal fun hudBlackHoleShownAccount(accounts: List<HudAccount>, selected: Int?): HudAccount? =
    selected?.let { index -> accounts.getOrNull(index) }

/**
 * Altura do corpo do balão do buraco (A08): a lista mede o cabeçalho mais uma linha por membro exibido; a conta
 * escolhida mede a própria altura com a faixa de volta. [maxBodyHeight] é o teto da altura do balão.
 */
internal fun hudBlackHoleBalloonBodyHeight(
    accounts: List<HudAccount>,
    members: List<Int>,
    selected: Int?,
    maxBodyHeight: Dp
): Dp {
    val account = hudBlackHoleShownAccount(accounts, selected)
        ?: return hudBlackHoleListBalloonHeight(members.mapNotNull { index -> accounts.getOrNull(index) }.size)
    return hudBlackHoleAccountBalloonHeight(account, maxBodyHeight)
}

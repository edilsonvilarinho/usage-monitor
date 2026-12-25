package com.usagemonitor

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpRect
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.ExtraCreditsBalance
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.presentation.ui.HudAccount
import com.usagemonitor.presentation.ui.HudPresence
import com.usagemonitor.presentation.ui.HudQuota
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.components.appUsageRingOrbitReach
import com.usagemonitor.presentation.ui.hudBlackHoleCountLabel
import com.usagemonitor.presentation.ui.hudRingMarkSize
import com.usagemonitor.presentation.ui.theme.AppGargantuaTokens
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class HudNotchGeometryTest {

    private val screen = ScreenWorkArea(x = 0.dp, y = 0.dp, size = DpSize(1920.dp, 1080.dp))

    @Test
    fun `colado em cima a janela encosta no topo e so tem margem nos outros tres lados`() {
        val content = DpSize(200.dp, 46.dp)
        val bounds = hudWindowBounds(HudEdge.TOP, 0.5f, content, screen)

        assertEquals(0.dp, bounds.y)
        assertEquals(DpSize(200.dp + HUD_SHADOW_MARGIN * 2, 46.dp + HUD_SHADOW_MARGIN), bounds.size)
        assertEquals(960.dp, bounds.x + bounds.notchCenterInWindow)
    }

    @Test
    fun `cada borda encosta no lado dela`() {
        val content = DpSize(60.dp, 200.dp)
        val right = hudWindowBounds(HudEdge.RIGHT, 0.5f, content, screen)
        assertEquals(1920.dp, right.x + right.size.width)
        assertEquals(540.dp, right.y + right.notchCenterInWindow)

        val left = hudWindowBounds(HudEdge.LEFT, 0.25f, content, screen)
        assertEquals(0.dp, left.x)
        assertEquals(270.dp, left.y + left.notchCenterInWindow)

        val bottom = hudWindowBounds(HudEdge.BOTTOM, 0.5f, DpSize(200.dp, 46.dp), screen)
        assertEquals(1080.dp, bottom.y + bottom.size.height)
    }

    /** Perto do canto a janela fica dentro da tela e o notch desliza para dentro dela. */
    @Test
    fun `no canto a janela e presa e o notch continua inteiro dentro dela`() {
        val content = DpSize(300.dp, 46.dp)
        val bounds = hudWindowBounds(HudEdge.TOP, 1f, content, screen)

        assertEquals(1920.dp, bounds.x + bounds.size.width)
        assertTrue(bounds.notchCenterInWindow + 150.dp <= bounds.size.width - HUD_SHADOW_MARGIN)
    }

    @Test
    fun `aberto o balao fica do lado de dentro da tela e o notch nao cresce`() {
        val accounts = listOf(account("Padrão", "Crítico", listOf("5h" to "88%", "7d" to "9%")))
        for (edge in HudEdge.entries) {
            val sizes = hudNotchSizes(accounts, edge, "Carregando", hasUpdateIndicator = false)
            if (edge.isHorizontal) {
                assertEquals(sizes.collapsed.height + HUD_BALLOON_GAP + sizes.balloon.height, sizes.expanded.height, "$edge: altura")
                assertTrue(sizes.expanded.width >= sizes.balloon.width, "$edge: largura")
            } else {
                assertEquals(sizes.collapsed.width + HUD_BALLOON_GAP + sizes.balloon.width, sizes.expanded.width, "$edge: largura")
                assertTrue(sizes.expanded.height >= sizes.balloon.height, "$edge: altura")
            }
        }
    }

    /** A janela não pode mudar de tamanho ao passar de um anel para outro: o balão é o da conta mais alta. */
    @Test
    fun `o balao reservado e o da conta mais alta`() {
        val short = account("A", "Normal", listOf("5h" to "9%"))
        val tall = account("B", "Normal", listOf("5h" to "9%", "7d" to "1%", "30d" to "2%"))
        val sizes = hudNotchSizes(listOf(short, tall), HudEdge.RIGHT, "", false)

        assertEquals(hudBalloonHeight(tall), sizes.balloon.height)
        assertTrue(hudBalloonHeight(tall) > hudBalloonHeight(short))
    }

    /**
     * Perto do canto a janela é presa na tela, e centrar nela o notch o faria
     * andar. O notch fica onde estava; quem se ajusta é o balão — e as alças cabem.
     */
    @Test
    fun `perto do canto as alcas cabem na janela encaixada`() {
        val accounts = listOf(account("Padrão", "Crítico", listOf("5h" to "88%", "7d" to "9%")))
        for (edge in HudEdge.entries) {
            for (fraction in listOf(0f, 0.02f, 0.5f, 0.98f, 1f)) {
                val sizes = hudNotchSizes(accounts, edge, "", false)
                val docked = hudDockedWindowBounds(edge, fraction, sizes, screen)
                val along = if (edge.isHorizontal) docked.size.width else docked.size.height
                val handlesHalf = (if (edge.isHorizontal) sizes.withHandles.width else sizes.withHandles.height) / 2
                assertTrue(docked.notchCenterInWindow - handlesHalf >= 0.dp, "$edge em $fraction: mão fora")
                assertTrue(docked.notchCenterInWindow + handlesHalf <= along, "$edge em $fraction: engrenagem fora")
            }
        }
    }

    /**
     * O recorte é do Windows sempre, e do Linux só quando a janela está sem
     * alfa. No elementary OS (X11) tirar o recorte ao abrir não surtia efeito e
     * o balão aparecia só como a tira da margem (#340) — por isso, com a
     * transparência funcionando, o Linux não toca em `Window.shape`. Sem alfa a
     * janela pintaria um retângulo preto que engole clique, e aí o recorte é o
     * mal menor (#426). macOS nunca foi medido.
     */
    @Test
    fun `o recorte de clique vale sempre no Windows e so sem alfa no Linux`() {
        assertEquals(HudHitRegionMode.ALWAYS, hudHitRegionMode(AutoStartManager.Platform.WINDOWS))
        assertEquals(HudHitRegionMode.ONLY_WITHOUT_ALPHA, hudHitRegionMode(AutoStartManager.Platform.LINUX))
        assertEquals(HudHitRegionMode.NEVER, hudHitRegionMode(AutoStartManager.Platform.MACOS))
        assertEquals(HudHitRegionMode.NEVER, hudHitRegionMode(AutoStartManager.Platform.OTHER))

        // Windows não consulta o alfa; macOS nunca recorta.
        assertTrue(hudHitRegionActive(HudHitRegionMode.ALWAYS, hasAlpha = true))
        assertTrue(hudHitRegionActive(HudHitRegionMode.ALWAYS, hasAlpha = false))
        assertFalse(hudHitRegionActive(HudHitRegionMode.NEVER, hasAlpha = true))
        assertFalse(hudHitRegionActive(HudHitRegionMode.NEVER, hasAlpha = false))

        // Linux: com alfa não toca em `Window.shape` (a #340 não volta); sem
        // alfa recorta, e o retângulo preto vira um notch sozinho (#426).
        assertFalse(hudHitRegionActive(HudHitRegionMode.ONLY_WITHOUT_ALPHA, hasAlpha = true))
        assertTrue(hudHitRegionActive(HudHitRegionMode.ONLY_WITHOUT_ALPHA, hasAlpha = false))
    }

    @Test
    fun `mecanismo do recorte separa window shape de X Shape de entrada`() {
        assertEquals(HudHitRegionMechanism.WINDOW_SHAPE, hudHitRegionMechanism(HudHitRegionMode.ALWAYS, hasAlpha = true))
        assertEquals(HudHitRegionMechanism.WINDOW_SHAPE, hudHitRegionMechanism(HudHitRegionMode.ALWAYS, hasAlpha = false))
        assertEquals(HudHitRegionMechanism.X11_INPUT_SHAPE, hudHitRegionMechanism(HudHitRegionMode.ONLY_WITHOUT_ALPHA, hasAlpha = true))
        assertEquals(HudHitRegionMechanism.WINDOW_SHAPE, hudHitRegionMechanism(HudHitRegionMode.ONLY_WITHOUT_ALPHA, hasAlpha = false))
        assertEquals(HudHitRegionMechanism.NONE, hudHitRegionMechanism(HudHitRegionMode.NEVER, hasAlpha = true))
        assertEquals(HudHitRegionMechanism.NONE, hudHitRegionMechanism(HudHitRegionMode.NEVER, hasAlpha = false))
    }

    @Test
    fun `retangulo AWT vira pixels do X com origem para baixo e borda para fora`() {
        assertEquals(
            java.awt.Rectangle(15, 30, 150, 45),
            java.awt.Rectangle(10, 20, 100, 30).toDevicePixels(1.5, 1.5)
        )
        assertEquals(
            java.awt.Rectangle(1, 1, 4, 4),
            java.awt.Rectangle(1, 1, 2, 2).toDevicePixels(1.5, 1.5)
        )
    }

    /**
     * No Windows, com 50% de opacidade o fundo de alfa 1/255 da janela
     * transparente arredonda para zero e o ponteiro atravessa a HUD; 55% foi o
     * menor valor medido que ainda recebe o hover. Fora do Windows a preferência
     * vale inteira.
     */
    @Test
    fun `a opacidade da HUD tem piso so no Windows`() {
        assertEquals(55, hudWindowOpacityPercent(50, AutoStartManager.Platform.WINDOWS))
        assertEquals(55, hudWindowOpacityPercent(55, AutoStartManager.Platform.WINDOWS))
        assertEquals(80, hudWindowOpacityPercent(80, AutoStartManager.Platform.WINDOWS))
        assertEquals(100, hudWindowOpacityPercent(100, AutoStartManager.Platform.WINDOWS))
        assertEquals(50, hudWindowOpacityPercent(50, AutoStartManager.Platform.LINUX))
        assertEquals(50, hudWindowOpacityPercent(50, AutoStartManager.Platform.MACOS))
        assertEquals(100, hudWindowOpacityPercent(250, AutoStartManager.Platform.LINUX))
    }

    /** Sem repintar depois da troca, a HUD do Windows fica sem hover até sair do modo. */
    @Test
    fun `a HUD so repinta depois da opacidade no Windows`() {
        assertTrue(hudRepaintsAfterOpacityChange(AutoStartManager.Platform.WINDOWS))
        assertFalse(hudRepaintsAfterOpacityChange(AutoStartManager.Platform.LINUX))
        assertFalse(hudRepaintsAfterOpacityChange(AutoStartManager.Platform.MACOS))
        assertFalse(hudRepaintsAfterOpacityChange(AutoStartManager.Platform.OTHER))
    }

    /**
     * Issue #294: parada e aberta são a mesma janela, e só a área de clique muda.
     * O recorte parado contém o notch inteiro com a margem de sombra, encosta na
     * borda da tela, fica dentro da janela e deixa de fora o espaço do balão —
     * senão aquele espaço transparente engoliria o clique da janela de baixo.
     */
    @Test
    fun `parada so o notch com a margem aceita clique em todas as bordas`() {
        val accounts = listOf(account("Padrão", "Crítico", listOf("5h" to "88%", "7d" to "9%")))
        for (edge in HudEdge.entries) {
            for (fraction in listOf(0f, 0.02f, 0.5f, 0.82f, 1f)) {
                val sizes = hudNotchSizes(accounts, edge, "", false)
                val window = hudDockedWindowBounds(edge, fraction, sizes, screen)
                val region = hudRestHitRegion(edge, window, sizes)
                val label = "$edge em $fraction"

                // Dentro da janela.
                assertTrue(region.left >= 0.dp && region.top >= 0.dp, "$label: começo")
                assertTrue(region.right <= window.size.width && region.bottom <= window.size.height, "$label: fim")

                // O notch inteiro, no ponto em que `HudNotch` o põe, com a margem ao longo.
                val (notchX, notchY) = notchOrigin(edge, window, sizes)
                val left = notchX.dp - window.x
                val top = notchY.dp - window.y
                val alongStart = if (edge.isHorizontal) left else top
                val alongRegionStart = if (edge.isHorizontal) region.left else region.top
                val alongRegionEnd = if (edge.isHorizontal) region.right else region.bottom
                val notchAlong = if (edge.isHorizontal) sizes.collapsed.width else sizes.collapsed.height
                assertEquals((alongStart - HUD_SHADOW_MARGIN).coerceAtLeast(0.dp), alongRegionStart, "$label: margem antes")
                val windowAlong = if (edge.isHorizontal) window.size.width else window.size.height
                assertEquals(
                    (alongStart + notchAlong + HUD_SHADOW_MARGIN).coerceAtMost(windowAlong),
                    alongRegionEnd,
                    "$label: margem depois"
                )

                // Na espessura: da borda da tela até o notch mais a margem, e nada do balão.
                val notchAcross = if (edge.isHorizontal) sizes.collapsed.height else sizes.collapsed.width
                val reach = notchAcross + HUD_SHADOW_MARGIN
                when (edge) {
                    HudEdge.TOP -> assertEquals(0.dp to reach, region.top to region.bottom, label)
                    HudEdge.BOTTOM -> assertEquals(window.size.height - reach to window.size.height, region.top to region.bottom, label)
                    HudEdge.LEFT -> assertEquals(0.dp to reach, region.left to region.right, label)
                    HudEdge.RIGHT -> assertEquals(window.size.width - reach to window.size.width, region.left to region.right, label)
                }
                val windowAcross = if (edge.isHorizontal) window.size.height else window.size.width
                assertTrue(reach < windowAcross, "$label: o recorte não pode cobrir o balão")
            }
        }
    }

    /**
     * Issue #400: no modo recolher, parada, só a faixa fina recebe o ponteiro. O
     * comprimento ao longo da borda é o mesmo do notch — o alvo do hover não
     * encolhe —, e a espessura cai para a faixa mais a margem da sombra.
     */
    @Test
    fun `recolhida so a faixa com a margem aceita clique em todas as bordas`() {
        val accounts = listOf(account("Padrão", "Crítico", listOf("5h" to "88%", "7d" to "9%")))
        for (edge in HudEdge.entries) {
            for (fraction in listOf(0f, 0.5f, 1f)) {
                val sizes = hudNotchSizes(accounts, edge, "", false)
                val window = hudDockedWindowBounds(edge, fraction, sizes, screen)
                val full = hudRestHitRegion(edge, window, sizes)
                val retracted = hudRestHitRegion(edge, window, sizes, retracted = true)
                val label = "$edge em $fraction"
                val reach = HUD_RETRACTED_STRIP + HUD_SHADOW_MARGIN
                if (edge.isHorizontal) {
                    assertEquals(full.left to full.right, retracted.left to retracted.right, "$label: ao longo")
                    assertEquals(reach, retracted.bottom - retracted.top, "$label: espessura")
                } else {
                    assertEquals(full.top to full.bottom, retracted.top to retracted.bottom, "$label: ao longo")
                    assertEquals(reach, retracted.right - retracted.left, "$label: espessura")
                }
                // Rente à mesma borda da tela que o recorte do notch inteiro.
                when (edge) {
                    HudEdge.TOP -> assertEquals(full.top, retracted.top, label)
                    HudEdge.BOTTOM -> assertEquals(full.bottom, retracted.bottom, label)
                    HudEdge.LEFT -> assertEquals(full.left, retracted.left, label)
                    HudEdge.RIGHT -> assertEquals(full.right, retracted.right, label)
                }
            }
        }
    }

    @Test
    fun `so o modo recolher espera a intencao antes de abrir`() {
        assertEquals(0L, hudOpenDelayMillis(autoRetract = false, alreadyOpen = false))
        assertEquals(HUD_RETRACT_INTENT_MILLIS, hudOpenDelayMillis(autoRetract = true, alreadyOpen = false))
        // Já aberta (o ponteiro passou da faixa para o balão): nada de nova espera.
        assertEquals(0L, hudOpenDelayMillis(autoRetract = true, alreadyOpen = true))
    }

    @Test
    fun `o notch so recolhe com o modo ligado, parado e fora do arrasto`() {
        assertTrue(hudNotchRevealed(autoRetract = false, expanded = false, dragging = false))
        assertFalse(hudNotchRevealed(autoRetract = true, expanded = false, dragging = false))
        assertTrue(hudNotchRevealed(autoRetract = true, expanded = true, dragging = false))
        assertTrue(hudNotchRevealed(autoRetract = true, expanded = false, dragging = true))
    }

    /**
     * Issue #288: o arrasto começava da origem da janela aberta com o tamanho da
     * de arrasto, e embaixo e à direita o notch saltava o tamanho do balão para
     * longe do ponteiro. O notch tem de estar no mesmo ponto nos três estados.
     */
    @Test
    fun `comecar o arrasto nao tira o notch do lugar em nenhuma borda`() {
        val accounts = listOf(account("Padrão", "Crítico", listOf("5h" to "88%", "7d" to "9%")))
        for (edge in HudEdge.entries) {
            for (fraction in listOf(0f, 0.02f, 0.5f, 0.82f, 1f)) {
                val sizes = hudNotchSizes(accounts, edge, "", false)
                val drag = hudDragWindowBounds(edge, fraction, sizes, screen)
                val atDrag = notchOrigin(edge, drag, sizes)
                assertEquals(notchOrigin(edge, hudDockedWindowBounds(edge, fraction, sizes, screen), sizes), atDrag, "$edge em $fraction: encaixada")
                // Simétrica: o centro da janela é o do notch, que é o que o encaixe lê.
                val along = if (edge.isHorizontal) drag.size.width else drag.size.height
                assertEquals(along / 2, drag.notchCenterInWindow, "$edge em $fraction: centro")
            }
        }
    }

    /**
     * Issue #288: o notch mora na área útil. Com a barra de tarefas embaixo o
     * notch de baixo encosta nela, e não passa por baixo; com a barra em cima ou
     * à esquerda, a origem deslocada é respeitada.
     */
    @Test
    fun `o notch encosta na barra de tarefas e nao passa por baixo dela`() {
        val accounts = listOf(account("Padrão", "Crítico", listOf("5h" to "88%", "7d" to "9%")))
        val taskbarBottom = ScreenWorkArea(0.dp, 0.dp, DpSize(1920.dp, 1032.dp))
        val bottomSizes = hudNotchSizes(accounts, HudEdge.BOTTOM, "", false)
        for (bounds in listOf(
            hudDockedWindowBounds(HudEdge.BOTTOM, 0.5f, bottomSizes, taskbarBottom),
            hudDragWindowBounds(HudEdge.BOTTOM, 0.5f, bottomSizes, taskbarBottom)
        )) {
            assertEquals(1032.dp, bounds.y + bounds.size.height)
        }

        val taskbarTopLeft = ScreenWorkArea(48.dp, 40.dp, DpSize(1872.dp, 1040.dp))
        val top = hudDockedWindowBounds(HudEdge.TOP, 0.5f, hudNotchSizes(accounts, HudEdge.TOP, "", false), taskbarTopLeft)
        assertEquals(40.dp, top.y)
        val left = hudDockedWindowBounds(HudEdge.LEFT, 0.5f, hudNotchSizes(accounts, HudEdge.LEFT, "", false), taskbarTopLeft)
        assertEquals(48.dp, left.x)
    }

    /** O canto de cima à esquerda do notch na tela, como `HudNotch` o posiciona na janela. */
    private fun notchOrigin(edge: HudEdge, bounds: HudWindowBounds, sizes: HudNotchSizes): Pair<Float, Float> {
        val notch = sizes.collapsed
        val alongStart = bounds.notchCenterInWindow - (if (edge.isHorizontal) notch.width else notch.height) / 2
        val origin = when (edge) {
            HudEdge.TOP -> bounds.x + alongStart to bounds.y
            HudEdge.BOTTOM -> bounds.x + alongStart to bounds.y + bounds.size.height - notch.height
            HudEdge.LEFT -> bounds.x to bounds.y + alongStart
            HudEdge.RIGHT -> bounds.x + bounds.size.width - notch.width to bounds.y + alongStart
        }
        return origin.first.value to origin.second.value
    }

    /**
     * O selo do emoji (issue #287) sai do anel só no respiro que já existe: o
     * padding do notch em cima e o vão até o texto (ou até o anel vizinho) à
     * direita. É o que o deixa fora de `hudNotchSizes`.
     */
    @Test
    fun `o selo do emoji cabe no respiro do notch sem mudar a geometria`() {
        assertTrue(HUD_EMOJI_BADGE_OVERSHOOT <= HUD_NOTCH_PADDING_ACROSS)
        assertTrue(HUD_EMOJI_BADGE_OVERSHOOT <= HUD_RING_TEXT_GAP)
        assertTrue(HUD_EMOJI_BADGE_OVERSHOOT <= HUD_ITEM_GAP / 2)
        assertTrue(HUD_EMOJI_BADGE_SIZE <= HUD_RING_SIZE / 2)
        val plain = account("Padrão", "Crítico", listOf("5h" to "88%", "7d" to "9%"))
        val withEmoji = plain.copy(accountEmoji = com.usagemonitor.presentation.ui.theme.AccountEmoji.FOX)
        for (edge in HudEdge.entries) {
            assertEquals(
                hudNotchSizes(listOf(plain), edge, "", false),
                hudNotchSizes(listOf(withEmoji), edge, "", false),
                "$edge"
            )
        }
    }

    /**
     * A lua (#585) encosta por fora da trilha do anel: o centro dela fica a
     * `anel/2 + lua/2` do centro do anel, a 45°, e o excesso para fora do topo do
     * anel é o que [HUD_EMOJI_BADGE_OVERSHOOT] declara. A lua-alvo tem 18 dp; o
     * excesso que o selo real mede tem de ser o geométrico, e ele cabe no respiro.
     */
    @Test
    fun `a lua encosta por fora da trilha do anel e o excesso cabe no respiro`() {
        val ring = HUD_RING_SIZE.value
        val moon = 18f
        val tangent = ring / 2 + moon / 2
        // Centro do selo em cada eixo a partir do centro do anel, como `HudRingStrip` o posiciona.
        val axis = ring / 2 + HUD_EMOJI_BADGE_OVERSHOOT.value - HUD_EMOJI_BADGE_SIZE.value / 2
        val distance = axis * sqrt(2f)
        assertTrue(distance >= tangent - 0.5f, "lua não encosta na trilha: centro a $distance dp, alvo $tangent dp")

        // Topo da caixa da lua a 45°, medido para fora do topo do anel.
        val excess = tangent / sqrt(2f) + moon / 2 - ring / 2
        assertTrue(
            abs(HUD_EMOJI_BADGE_OVERSHOOT.value - excess) <= 0.5f,
            "excesso do selo ${HUD_EMOJI_BADGE_OVERSHOOT.value} dp, alvo $excess dp"
        )
        assertTrue(HUD_EMOJI_BADGE_OVERSHOOT.value <= HUD_NOTCH_PADDING_ACROSS.value, "passa do respiro do notch")
    }

    /** A órbita de sessão ativa gira por fora do anel e cabe no respiro do notch e entre dois anéis. */
    @Test
    fun `a orbita de sessao ativa cabe em volta do anel`() {
        val reach = appUsageRingOrbitReach(HUD_RING_STROKE, HUD_RING_GAP)
        assertTrue(reach <= HUD_NOTCH_PADDING_ACROSS, "passa do respiro do notch")
        assertTrue(reach * 2 <= HUD_ITEM_GAP, "encosta no anel vizinho")
    }

    @Test
    fun `cotas vizinhas do mesmo grupo formam uma caixa so`() {
        fun quota(group: String?) = HudQuota("7d", "5%", 0.05f, AppTone.OK, resetText = null, hasForecast = true, group = group)
        val runs = hudQuotaRuns(listOf(quota(null), quota("Gemini"), quota("Gemini"), quota("Claude/GPT")))

        assertEquals(listOf(null, "Gemini", "Claude/GPT"), runs.map { run -> run.group })
        assertEquals(listOf(1, 2, 1), runs.map { run -> run.quotas.size })
    }

    /**
     * O percentual novo não pode mudar o tamanho do notch a cada coleta, senão a
     * janela pularia de dez em dez minutos: a largura é pela palavra ou pelo
     * percentual, o que for maior, e `9%` e `88%` cabem na mesma palavra.
     */
    @Test
    fun `mudar o percentual dentro da mesma palavra nao muda o notch`() {
        val low = hudNotchSizes(listOf(account("Padrão", "Normal", listOf("5h" to "9%"))), HudEdge.TOP, "", false)
        val high = hudNotchSizes(listOf(account("Padrão", "Normal", listOf("5h" to "88%"))), HudEdge.TOP, "", false)
        assertEquals(low.collapsed, high.collapsed)
    }

    /**
     * A faixa é só das contas (issue #269): a contagem mora no balão da
     * engrenagem, e a atualização pendente é o ponto da engrenagem (#291). O
     * notch parado tem o mesmo tamanho com e sem ela, nas quatro bordas.
     */
    @Test
    fun `a faixa parada mede so as contas`() {
        val accounts = listOf(account("Padrão", "Sem projeção", listOf("5h" to "9%", "7d" to "18%")))
        for (edge in HudEdge.entries) {
            val bare = hudNotchSizes(accounts, edge, "", hasUpdateIndicator = false)
            val withUpdate = hudNotchSizes(accounts, edge, "", hasUpdateIndicator = true)
            assertEquals(bare.collapsed, withUpdate.collapsed, "$edge")
        }
    }

    @Test
    fun `o relogio vai de cheio a vazio ao longo do intervalo`() {
        val next = Instant.parse("2026-09-26T12:10:00Z")
        val interval = 10.minutes
        assertEquals(1f, hudRefreshFraction(next, next - 10.minutes, interval))
        assertEquals(0.5f, hudRefreshFraction(next, next - 5.minutes, interval))
        assertEquals(0f, hudRefreshFraction(next, next, interval))
        // Coleta atrasada não vira fração negativa; agendamento além do intervalo não passa de cheio.
        assertEquals(0f, hudRefreshFraction(next, next + 30.seconds, interval))
        assertEquals(1f, hudRefreshFraction(next, next - 15.minutes, interval))
        assertEquals(0f, hudRefreshFraction(next, next - 1.minutes, Duration.ZERO))
    }

    @Test
    fun `sem contas sobra a linha de carregamento`() {
        val sizes = hudNotchSizes(emptyList(), HudEdge.TOP, "Carregando", hasUpdateIndicator = false)
        assertTrue(sizes.collapsed.width > HUD_RING_SIZE)
        // Sem conta sobram as alças e o balão da engrenagem: é a saída do modo.
        assertEquals(hudAppBalloonHeight(hasUpdateIndicator = false), sizes.balloon.height)
        assertEquals(sizes.collapsed.height + HUD_BALLOON_GAP + sizes.balloon.height, sizes.expanded.height)
        assertEquals(sizes.collapsed.height, sizes.withHandles.height)
        assertEquals(sizes.collapsed.width + (HUD_HANDLE_GAP + HUD_HANDLE_SIZE) * HUD_HANDLES_PER_SIDE * 2, sizes.withHandles.width)
    }

    /** A ação da atualização é uma linha a mais no balão da engrenagem, e a janela aberta a reserva. */
    @Test
    fun `a acao da atualizacao cresce o balao da engrenagem`() {
        val indicatorOnly = hudNotchSizes(emptyList(), HudEdge.TOP, "Carregando", hasUpdateIndicator = true)
        val withAction = hudNotchSizes(
            emptyList(), HudEdge.TOP, "Carregando", hasUpdateIndicator = true, hasUpdateAction = true
        )
        assertEquals(hudAppBalloonHeight(hasUpdateIndicator = true, hasUpdateAction = true), withAction.balloon.height)
        assertTrue(withAction.balloon.height > indicatorOnly.balloon.height)
        assertTrue(withAction.expanded.height > indicatorOnly.expanded.height)
        // Parado nada muda: a ação só existe no balão.
        assertEquals(indicatorOnly.collapsed, withAction.collapsed)
    }

    @Test
    fun `a palavra longa quebra em duas linhas so na coluna vertical`() {
        assertEquals(2, verticalWordLines("Sem projeção"))
        assertEquals(1, verticalWordLines("Crítico"))
        val single = hudNotchSizes(listOf(account("A", "Normal", listOf("5h" to "9%"))), HudEdge.LEFT, "", false)
        val double = hudNotchSizes(listOf(account("A", "Sem projeção", listOf("5h" to "9%"))), HudEdge.LEFT, "", false)
        assertEquals(HUD_WORD_LINE, double.collapsed.height - single.collapsed.height)
    }

    /**
     * Sete APIs numa tela de notebook: a faixa completa atravessava a borda. Acima
     * do comprimento permitido ela vira a célula do Codenotch — anel e percentual
     * embaixo, sem a palavra —, e com poucas contas continua completa.
     */
    @Test
    fun `contas demais para a borda deixam a faixa compacta`() {
        val many = (1..7).map { index -> account("Conta $index", "Sem projeção", listOf("5h" to "3%")) }
        val few = many.take(2)
        for (edge in HudEdge.entries) {
            val budget = (if (edge.isHorizontal) 1366.dp else 768.dp) * hudMaxAlongFraction(edge)
            val unbounded = hudNotchSizes(many, edge, "", hasUpdateIndicator = false)
            val bounded = hudNotchSizes(many, edge, "", hasUpdateIndicator = false, maxAlong = budget)
            val along = { size: DpSize -> if (edge.isHorizontal) size.width else size.height }

            assertTrue(!unbounded.compact && bounded.compact, "$edge: sete contas deviam compactar")
            // Deitada sai a palavra ao lado do anel e a faixa cai para menos da metade;
            // em pé sai só a linha da palavra embaixo, e o ganho é menor.
            val ratio = if (edge.isHorizontal) 0.6f else 0.8f
            assertTrue(along(bounded.collapsed) < along(unbounded.collapsed) * ratio, "$edge: compacta devia encolher")
            assertTrue(!hudNotchSizes(few, edge, "", false, maxAlong = budget).compact, "$edge: duas contas cabem completas")
        }
    }

    /**
     * L1: três contas de duas janelas na lateral de uma tela de notebook ficam
     * completas. Com o teto de cima (45%) elas compactavam, e o print mostrava a
     * faixa sem a segunda janela e sem a pílula.
     */
    @Test
    fun `a borda lateral aceita tres contas completas numa tela de notebook`() {
        val three = (1..3).map { index -> account("Conta $index", "Normal", listOf("7d" to "28%", "5h" to "22%")) }
        for (edge in listOf(HudEdge.LEFT, HudEdge.RIGHT)) {
            val lateral = hudNotchSizes(three, edge, "", false, maxAlong = 768.dp * hudMaxAlongFraction(edge))
            assertTrue(!lateral.compact, "$edge: três contas deviam caber completas")
            val topBudget = hudNotchSizes(three, edge, "", false, maxAlong = 768.dp * hudMaxAlongFraction(HudEdge.TOP))
            assertTrue(topBudget.compact, "$edge: com o teto de cima a mesma faixa compactava")
        }
        assertEquals(0.45f, hudMaxAlongFraction(HudEdge.TOP))
        assertEquals(0.45f, hudMaxAlongFraction(HudEdge.BOTTOM))
    }

    @Test
    fun `sem contas a linha de carregamento nunca compacta`() {
        assertTrue(!hudNotchSizes(emptyList(), HudEdge.TOP, "Carregando", false, maxAlong = 10.dp).compact)
    }

    @Test
    fun `soltar o notch gruda na borda mais proxima`() {
        assertEquals(HudPlacement(HudEdge.TOP, 0.5f), nearestHudPlacement(960.dp, 40.dp, screen))
        assertEquals(HudEdge.BOTTOM, nearestHudPlacement(960.dp, 1050.dp, screen).edge)
        assertEquals(HudEdge.LEFT, nearestHudPlacement(30.dp, 540.dp, screen).edge)
        val right = nearestHudPlacement(1900.dp, 270.dp, screen)
        assertEquals(HudEdge.RIGHT, right.edge)
        assertEquals(0.25f, right.offsetFraction)
    }

    /**
     * Uma linha por janela (#286): o notch engrossa só o que as linhas pedem,
     * e nunca fica mais fino que o anel. Com o anel de 44dp (#322) a terceira
     * janela engrossava; com o Gargantua de 64dp as três cabem na altura dele.
     */
    @Test
    fun `cada janela a mais engrossa o notch de cima em uma linha`() {
        val quotas = listOf("5h" to "88%", "7d" to "9%", "30d" to "40%")
        val thickness = (1..3).map { count ->
            val sizes = hudNotchSizes(listOf(account("Padrão", "Ok", quotas.take(count))), HudEdge.TOP, "Carregando", false)
            sizes.collapsed.height - HUD_NOTCH_PADDING_ACROSS * 2
        }

        val expected = listOf(
            HUD_RING_SIZE,
            maxOf(HUD_RING_SIZE, HUD_STRIP_LINE * 2 + statusPillHeight(1)),
            maxOf(HUD_RING_SIZE, HUD_STRIP_LINE * 3 + statusPillHeight(1))
        )
        assertEquals(expected, thickness)
        assertEquals(HUD_RING_SIZE, thickness[2], "três janelas cabem na altura do anel Gargantua")
    }

    /**
     * A marca do fornecedor com três arcos ficava em 8,4dp no anel de 36dp —
     * ilegível (issue #322). Com 44dp ela não desce de 14dp.
     */
    @Test
    fun `a marca do fornecedor nao fica menor que 14dp com tres arcos`() {
        assertTrue(hudRingMarkSize(3) >= 14.dp, "marca com três arcos: ${hudRingMarkSize(3)}")
        assertTrue(hudRingMarkSize(2) > hudRingMarkSize(3))
    }

    @Test
    fun `na borda lateral as linhas somam na altura e a mais larga decide a coluna`() {
        val one = hudNotchSizes(listOf(account("Padrão", "Ok", listOf("5h" to "88%"))), HudEdge.RIGHT, "Carregando", false)
        val two = hudNotchSizes(listOf(account("Padrão", "Ok", listOf("5h" to "88%", "7d" to "100%"))), HudEdge.RIGHT, "Carregando", false)

        assertEquals(HUD_STRIP_LINE * 2 - HUD_PERCENT_LINE, two.collapsed.height - one.collapsed.height)
        assertEquals(maxOf(HUD_RING_SIZE, wordWidth("7d 100%")), two.collapsed.width - HUD_NOTCH_PADDING_ACROSS * 2)
    }

    /** Compacta, a célula é a cota em foco com a janela — não uma linha por anel. */
    @Test
    fun `compacta a celula mede so a linha em foco`() {
        val accounts = (1..7).map { index -> account("Conta $index", "Ok", listOf("5h" to "88%", "7d" to "9%")) }
        val sizes = hudNotchSizes(accounts, HudEdge.TOP, "Carregando", false, maxAlong = 300.dp)

        assertTrue(sizes.compact)
        assertEquals(HUD_RING_SIZE + HUD_AGENT_MOON_CLEARANCE + HUD_STRIP_LINE, sizes.collapsed.height - HUD_NOTCH_PADDING_ACROSS * 2)
    }

    @Test
    fun `tela sem medida devolve a posicao de estreia`() {
        assertEquals(HudPlacement.Default, nearestHudPlacement(100.dp, 100.dp, ScreenWorkArea.Unknown))
    }

    @Test
    fun `o teto da janela sai da tela do monitor na escala da interface`() {
        val notebook = ScreenWorkArea(x = 0.dp, y = 0.dp, size = DpSize(1366.dp, 768.dp))
        val three = (1..3).map { index -> account("Conta $index", "Normal", listOf("7d" to "28%", "5h" to "22%")) }
        val left = HudPlacement(HudEdge.LEFT, 0.5f)

        val (atOne, _) = hudWindowSizes(three, left, notebook, scale = 1f, fallbackLabel = "", hasUpdateIndicator = false, hasUpdateAction = false)
        // Na lateral o teto é a altura da tela; com a escala em 200% sobra metade dela.
        val (atTwo, _) = hudWindowSizes(three, left, notebook, scale = 2f, fallbackLabel = "", hasUpdateIndicator = false, hasUpdateAction = false)
        val top = hudWindowSizes(three, HudPlacement(HudEdge.TOP, 0.5f), notebook, 1f, "", false, false).first

        assertTrue(!atOne.compact, "três contas cabem completas na lateral a 100%")
        assertTrue(atTwo.compact, "a 200% a mesma lateral compacta")
        assertTrue(!top.compact, "no topo o teto é a largura da tela")
    }

    @Test
    fun `a janela mede quem esta saindo e o notch recolhe sem ele`() {
        val staying = account("Fica", "Normal", listOf("5h" to "10%"))
        val leaving = account("Sai", "Sem projeção", listOf("5h" to "100%")).copy(presence = HudPresence.LEAVING)

        val (window, after) = hudWindowSizes(listOf(staying, leaving), HudPlacement(HudEdge.TOP, 0.5f), screen, 1f, "", false, false)

        assertEquals(hudNotchSizes(listOf(staying), HudEdge.TOP, "", false).collapsed.width, after.collapsed.width)
        assertTrue(after.collapsed.width < window.collapsed.width)
    }

    @Test
    fun `arrastando a janela leva as alcas e parada fica encaixada`() {
        val sizes = hudNotchSizes(listOf(account("Conta", "Normal", listOf("5h" to "10%"))), HudEdge.TOP, "", false)
        val placement = HudPlacement(HudEdge.TOP, 0.7f)

        assertEquals(hudDragWindowBounds(HudEdge.TOP, 0.7f, sizes, screen), hudHostWindowBounds(true, placement, sizes, screen))
        assertEquals(hudDockedWindowBounds(HudEdge.TOP, 0.7f, sizes, screen), hudHostWindowBounds(false, placement, sizes, screen))
    }

    /** A linha de resets de limite (#571) soma a sua altura no balão, e só quando a API informa o bloco. */
    @Test
    fun `a linha de resets soma altura so quando a contagem existe`() {
        val without = account("A", "Normal", listOf("5h" to "9%"))
        val with = without.copy(bankedResetCount = 1)

        assertEquals(HUD_BALLOON_SECTION_GAP + HUD_BALLOON_QUOTA_TITLE, hudBalloonHeight(with) - hudBalloonHeight(without))
    }

    /** A linha de créditos extras (#753) soma a mesma altura da linha de resets, e só quando o saldo existe. */
    @Test
    fun `a linha de creditos extras soma altura so quando o saldo existe`() {
        val without = account("A", "Normal", listOf("5h" to "9%"))
        val with = without.copy(extraCredits = ExtraCreditsBalance(unlimited = false, amount = 12.5))

        assertEquals(HUD_BALLOON_SECTION_GAP + HUD_BALLOON_QUOTA_TITLE, hudBalloonHeight(with) - hudBalloonHeight(without))
    }


    @Test
    fun `conta minimizada no topo vira a celula do buraco, 106 dp, sem linha de foco (A04b, #612)`() {
        val normal = account("Claude", "Em dia", listOf("5h" to "40%"))
        val minimized = normal.copy(minimized = true)
        val sizes = hudNotchSizes(listOf(minimized), HudEdge.TOP, "", false)
        // Uma minimizada só: o buraco é a única célula, também na borda horizontal (A04b, #612).
        // Largura = a célula inteira mais o padding e os ombros; altura = a célula (piso transversal + padding).
        val expectedWidth = HUD_BLACK_HOLE_CELL_SIZE + HUD_NOTCH_PADDING_ALONG * 2 + HUD_NOTCH_SHOULDER * 2
        assertEquals(expectedWidth, sizes.collapsed.width, "largura, topo")
        assertEquals(HUD_BLACK_HOLE_CELL_SIZE, sizes.collapsed.height, "altura, topo")
    }

    @Test
    fun `conta minimizada na lateral vira a celula do buraco, 106 dp, sem linha da contagem (C1, #612)`() {
        val normal = account("Claude", "Em dia", listOf("5h" to "40%"))
        val minimized = normal.copy(minimized = true)
        val sizes = hudNotchSizes(listOf(minimized), HudEdge.LEFT, "", false)
        // Uma minimizada só: o buraco é a única célula. Largura = a célula inteira (piso derivado: célula menos 2 × padding, mais o padding de cada lado), sem rótulo (C1, #612).
        val expectedWidth = HUD_BLACK_HOLE_CELL_SIZE
        val expectedHeight = HUD_BLACK_HOLE_CELL_SIZE + HUD_NOTCH_PADDING_ALONG * 2 + HUD_NOTCH_SHOULDER * 2
        assertEquals(expectedWidth, sizes.collapsed.width)
        assertEquals(expectedHeight, sizes.collapsed.height)
    }

    @Test
    fun `banner de sinais de sessao mede titulo numa linha e 17 dp por sinal`() {
        assertEquals(49.dp, hudSessionBannerHeight(1))
        assertEquals(66.dp, hudSessionBannerHeight(2))
    }

    @Test
    fun `banner de atualizacao do balao da engrenagem tem duas linhas de detalhe de 17 dp`() {
        assertEquals(66.dp, HUD_APP_BALLOON_UPDATE_BANNER)
    }

    @Test
    fun `pilula soma a folga de cima e de baixo uma vez, com 14 dp por linha de palavra`() {
        assertEquals(18.dp, statusPillHeight(1))
        assertEquals(32.dp, statusPillHeight(2))
    }

    @Test
    fun `linha de detalhe do balao soma 24 dp, separador mais rodape`() {
        val semDetalhe = account("Claude", "Em dia", listOf("5h" to "40%"))
        val comDetalhe = semDetalhe.copy(planLabel = "Plus")

        assertEquals(24.dp, hudBalloonHeight(comDetalhe) - hudBalloonHeight(semDetalhe))
    }

    @Test
    fun `palavra com espaco na coluna vertical mede a linha mais longa, 8 caracteres, 55 dp`() {
        assertEquals(2, verticalWordLines("Sem projeção"))
        assertEquals(55.dp, verticalWordLineWidth("Sem projeção"))
    }

    @Test
    fun `area sem medida positiva ou com centro nao finito devolve a posicao de estreia`() {
        val zero = ScreenWorkArea(x = 0.dp, y = 0.dp, size = DpSize(0.dp, 0.dp))
        val semLargura = ScreenWorkArea(x = 0.dp, y = 0.dp, size = DpSize(0.dp, 1080.dp))
        val semAltura = ScreenWorkArea(x = 0.dp, y = 0.dp, size = DpSize(1920.dp, 0.dp))

        assertEquals(HudPlacement.Default, nearestHudPlacement(100.dp, 100.dp, zero))
        assertEquals(HudPlacement.Default, nearestHudPlacement(100.dp, 100.dp, semLargura))
        assertEquals(HudPlacement.Default, nearestHudPlacement(100.dp, 100.dp, semAltura))
        assertEquals(HudPlacement.Default, nearestHudPlacement(Float.NaN.dp, 100.dp, screen))
    }

    @Test
    fun `altura vertical reserva 12 dp de folga da orbita entre o anel e o texto (A07)`() {
        val acc = account("conta", "OK", listOf("7d" to "5%"))
        val height = verticalCollapsed(listOf(acc), "", compact = true).height
        assertEquals(
            AppGargantuaTokens.size + 12.dp + stripLineHeight(acc.focusLine) + HUD_NOTCH_PADDING_ALONG * 2 + HUD_NOTCH_SHOULDER * 2,
            height
        )
    }

    @Test
    fun `largura horizontal reserva 12 dp de folga da orbita entre o anel e o texto (A07)`() {
        val acc = account("conta", "OK", listOf("7d" to "5%"))
        val text = maxOf(acc.stripLines.maxOf { line -> stripLineWidth(line) }, statusPillWidth(acc.statusLabel))
        val width = horizontalCollapsed(listOf(acc), "", compact = false).width
        assertEquals(AppGargantuaTokens.size + 12.dp + text + HUD_NOTCH_PADDING_ALONG * 2 + HUD_NOTCH_SHOULDER * 2, width)
    }

    private fun account(label: String, word: String, quotas: List<Pair<String, String>>): HudAccount {
        return HudAccount(
            targetKey = UsageTargetKey(ApiSource.ANTHROPIC, label),
            label = label,
            statusLabel = word,
            tone = AppTone.OK,
            quotas = quotas.map { (short, percent) ->
                HudQuota(short, percent, 0.5f, AppTone.OK, resetText = null, hasForecast = true)
            },
            focusIndex = 0
        )
    }

    /** Notch encostado na borda esquerda: a parada começa em 0 dp e vai até o notch mais a margem de 16 dp (L566). */
    @Test
    fun `parada com o notch encostado na borda leva a margem exata do lado de la`() {
        val accounts = listOf(account("Padrão", "Crítico", listOf("5h" to "88%", "7d" to "9%")))
        val sizes = hudNotchSizes(accounts, HudEdge.TOP, "", false)
        val window = HudWindowBounds(0.dp, 0.dp, DpSize(1000.dp, 200.dp), notchCenterInWindow = sizes.collapsed.width / 2)
        val region = hudRestHitRegion(HudEdge.TOP, window, sizes)
        assertEquals(
            DpRect(0.dp, 0.dp, sizes.collapsed.width + 16.dp, sizes.collapsed.height + 16.dp),
            region,
            "notch encostado na borda esquerda"
        )
    }
}

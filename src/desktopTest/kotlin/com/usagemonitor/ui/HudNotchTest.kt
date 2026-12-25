package com.usagemonitor.ui

import androidx.compose.ui.test.onAllNodesWithTag
import com.usagemonitor.CURRENT_APP_VERSION
import com.usagemonitor.AppShellActions
import com.usagemonitor.HudAccountActions
import com.usagemonitor.domain.entity.SessionPulse
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import androidx.compose.ui.test.hasText
import com.usagemonitor.HUD_EMOJI_BADGE_OVERSHOOT
import com.usagemonitor.presentation.ui.HUD_ACCOUNT_EMOJI_TEST_TAG
import com.usagemonitor.presentation.ui.HUD_REORDER_HOLD_MILLIS
import com.usagemonitor.presentation.ui.HUD_STARFIELD_WELLS
import com.usagemonitor.presentation.ui.HUD_STARFIELD_CAPTURE_COUNT
import com.usagemonitor.presentation.ui.theme.AccountEmoji
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.DpSize
import com.usagemonitor.HUD_BALLOON_PADDING
import com.usagemonitor.ScreenWorkArea
import com.usagemonitor.hudBalloonHeight
import com.usagemonitor.hudDockedWindowBounds
import com.usagemonitor.presentation.ui.HUD_BALLOON_CONTENT_TEST_TAG
import com.usagemonitor.presentation.ui.hudMinimizeMillis
import com.usagemonitor.presentation.ui.HUD_BALLOON_TEST_TAG
import com.usagemonitor.presentation.ui.HUD_APP_BALLOON_CONTENT_TEST_TAG
import com.usagemonitor.presentation.ui.HUD_APP_BALLOON_QUIT_TAG
import com.usagemonitor.presentation.ui.HUD_APP_BALLOON_UPDATE_ACTION_TAG
import com.usagemonitor.presentation.ui.HUD_APP_BALLOON_UPDATE_BANNER_TAG
import com.usagemonitor.presentation.ui.HUD_APP_BALLOON_VERSION_TEST_TAG
import com.usagemonitor.presentation.ui.HudAppBalloonContent
import com.usagemonitor.presentation.ui.HudAccountBalloonContent
import com.usagemonitor.presentation.ui.HUD_BALLOON_RING_LEGEND_TAG_PREFIX
import com.usagemonitor.presentation.ui.HUD_BALLOON_SESSION_SIGNALS_TAG
import com.usagemonitor.presentation.ui.HudSessionSignal
import com.usagemonitor.presentation.ui.HudUsedLeft
import com.usagemonitor.presentation.ui.components.color
import com.usagemonitor.presentation.ui.components.FooterActionGroup
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.ExtraCreditsBalance
import com.usagemonitor.domain.entity.PeriodType
import com.usagemonitor.domain.entity.QuotaBlockReason
import com.usagemonitor.hudAppBalloonHeight
import com.usagemonitor.HUD_BALLOON_WIDTH
import androidx.compose.foundation.layout.width
import androidx.compose.ui.test.assertIsSelected
import com.usagemonitor.presentation.ui.HUD_GEAR_HANDLE_TAG
import com.usagemonitor.presentation.ui.HUD_FLOAT_HANDLE_TAG
import com.usagemonitor.presentation.ui.HUD_MOVE_HANDLE_TAG
import com.usagemonitor.presentation.ui.HUD_RETRACT_HANDLE_TAG
import com.usagemonitor.presentation.ui.HUD_RETRACTED_STRIP_TAG
import androidx.compose.ui.test.onRoot
import com.usagemonitor.presentation.ui.hudBalloonBoxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.testTag
import com.usagemonitor.HUD_RING_GAP
import com.usagemonitor.HUD_BLACK_HOLE_CELL_SIZE
import com.usagemonitor.HUD_RING_SIZE
import com.usagemonitor.HUD_WORD_LINE
import com.usagemonitor.HUD_RING_STROKE
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.captureToImage
import com.usagemonitor.presentation.ui.theme.AppMotionPolicy
import com.usagemonitor.presentation.ui.theme.AppGargantuaTokens
import com.usagemonitor.presentation.ui.components.AppRingArc
import com.usagemonitor.presentation.ui.components.AppUsageRing
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.usagemonitor.HudEdge
import com.usagemonitor.hudNotchSizes
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.presentation.ui.HUD_NOTCH_DESCRIPTION
import com.usagemonitor.presentation.ui.HUD_RING_ITEM_TEST_TAG
import com.usagemonitor.minimizedRingWithFocusWidth
import com.usagemonitor.minimizedRingWithFocusHeight
import com.usagemonitor.presentation.ui.HUD_STATUS_PILL_TEST_TAG
import com.usagemonitor.presentation.ui.HUD_COUNTDOWN_CLOCK_TAG
import com.usagemonitor.presentation.ui.HudCountdown
import com.usagemonitor.presentation.ui.HUD_CONTENT_TEST_TAG
import com.usagemonitor.presentation.ui.HUD_STARFIELD_TEST_TAG
import com.usagemonitor.presentation.ui.HUD_GEAR_HINT_UPDATE_TAG
import com.usagemonitor.presentation.ui.HUD_GEAR_UPDATE_DOT_TAG
import com.usagemonitor.presentation.ui.HudAccount
import com.usagemonitor.presentation.ui.hudRefreshAccountLabel
import com.usagemonitor.presentation.ui.HudNotch
import com.usagemonitor.presentation.ui.HudQuota
import com.usagemonitor.presentation.ui.HudPresence
import com.usagemonitor.presentation.ui.HudUpdateIndicator
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.theme.AppTheme
import kotlinx.coroutines.channels.Channel
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.entity.QuotaInfo
import com.usagemonitor.domain.entity.UsageUnit
import com.usagemonitor.presentation.ui.buildHudAccounts
import com.usagemonitor.presentation.viewmodel.HudQuotaEntry
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * O notch da HUD: gestos, o que aparece parado e aberto, contagem e atualização.
 *
 * Herda as asserções da barra de linhas que ele substitui — o que a HUD promete
 * não mudou com o desenho: clique abre a janela, arrasto não abre, botão direito
 * não faz nada, a contagem sai uma vez só, o reset só aberto.
 */
@OptIn(ExperimentalTestApi::class)
class HudNotchTest {

    private val now = Instant.parse("2026-09-24T12:00:00Z")

    private companion object {
        const val INFORMATA_RING = "INFORMATA2 (Max 20x) · Crítico · anel externo 7d 9% · anel interno 5h 28% · " +
            "Contexto saturado · 1 sessão · Sem resposta há 2h10"
        const val DEEPSEEK_RING = "DeepSeek · Sem projeção · Saldo \$2.27"
        const val BLOCKED_RING = "Anthropic · Sem créditos · Créditos 60%"
        const val GEAR = "Configurações"

        /** O texto e o rótulo que `updateBannerContent` dá ao estado pronto. */
        val READY_INDICATOR = HudUpdateIndicator(
            tone = AppTone.OK,
            description = "Versão 38.1.0 pronta — será aplicada ao fechar o Usage Monitor",
            actionLabel = "Reiniciar o app e atualizar",
            headline = "Versão 38.1.0 pronta",
            detail = "Aplicada ao fechar o Usage Monitor"
        )

        val DOWNLOADING_INDICATOR = HudUpdateIndicator(
            tone = AppTone.INFO,
            description = "Baixando a versão 38.1.0 — 42%",
            headline = "Baixando 38.1.0",
            detail = "42% concluído"
        )
    }
    /** Crédito extra bloqueado (#567): valor e trilho ficam, o reinício vira o motivo. */
    private val blockedAccounts = listOf(
        account(
            "Anthropic", "Sem créditos", AppTone.CRITICAL,
            HudQuota(
                "Créditos", "60%", 0.6f, AppTone.WARNING, resetText = "mensal", hasForecast = true,
                title = "Créditos extras", periodType = PeriodType.REPORTED,
                blockReason = QuotaBlockReason.OUT_OF_CREDITS
            )
        )
    )
    private val countdown = "Próxima atualização automática"

    private val accounts = listOf(
        account(
            "INFORMATA2", "Crítico", AppTone.CRITICAL,
            HudQuota("5h", "28%", 0.28f, AppTone.OK, resetText = "22h59", hasForecast = true, title = "Sessão 5h", usedLeft = HudUsedLeft("28% usado", "72% restante"), periodType = PeriodType.INTERVAL),
            HudQuota("7d", "9%", 0.09f, AppTone.CRITICAL, resetText = "27/10 21h00", hasForecast = true, title = "Semanal", usedLeft = HudUsedLeft("9% usado", "91% restante"), periodType = PeriodType.WEEKLY)
        ).copy(
            // O emoji da conta (#287) no fixture principal: o teste de geometria
            // que percorre as quatro bordas afirma que o selo não muda o notch
            // nem o cabeçalho do balão.
            accountEmoji = AccountEmoji.FOX,
            // Os sinais de sessão (#265) no fixture principal: o teste de geometria
            // que percorre as contas passa a cobrir a seção nova do balão.
            sessionSignals = listOf(
                HudSessionSignal("Contexto saturado · 1 sessão", AppTone.CRITICAL),
                HudSessionSignal("Sem resposta há 2h10", AppTone.WARNING)
            )
        ),
        account(
            "DeepSeek", "Sem projeção", AppTone.NEUTRAL,
            HudQuota("Saldo", "\$2.27", 0.3f, AppTone.NEUTRAL, resetText = null, hasForecast = false)
        )
    )

    /** Ações do app sem efeito: o balão da conta só precisa delas para montar as janelas do card. */
    private fun inertShellActions() = AppShellActions(
        refreshAll = {},
        openSettings = {},
        openHelp = {},
        exportSnapshot = { null },
        onExportFailure = {},
        openAdminOverview = null,
        openTeamPresenceOverview = null,
        selectDashboardTeam = {},
        openComparison = {},
        openHistory = { _, _ -> },
        openCliSessions = {},
        openCodexCliSessions = {},
        openTeamUsage = {},
        openTeamPresence = {},
        openAnalysis = {}
    )

    @Composable
    private fun notch(
        expanded: Boolean = false,
        edge: HudEdge = HudEdge.TOP,
        list: List<HudAccount> = accounts,
        fallbackLabel: String = "Carregando",
        updateIndicator: HudUpdateIndicator? = null,
        onHoverChange: (Boolean) -> Unit = {},
        onDragStart: () -> Unit = {},
        onDragMove: () -> Unit = {},
        onDragEnd: () -> Unit = {},
        onRefreshAccount: (UsageTargetKey) -> Unit = {},
        onReorderAccounts: (List<UsageTargetKey>) -> Unit = {},
        accountActions: (@Composable (HudAccount) -> Unit)? = null,
        dragging: Boolean = false,
        onGearClick: () -> Unit = {},
        motion: AppMotionPolicy = AppMotionPolicy.Static,
        autoRetract: Boolean = false,
        onToggleAutoRetract: (() -> Unit)? = null,
        language: AppLanguage = AppLanguage.PT,
        floatingSupported: Boolean = false,
        floating: Boolean = false,
        onToggleFloating: () -> Unit = {}
    ) {
        AppTheme(isDark = true, motion = motion) {
            Box(modifier = Modifier.size(900.dp, 600.dp)) {
                HudNotch(
                    accounts = list,
                    edge = edge,
                    sizes = hudNotchSizes(list, edge, fallbackLabel, updateIndicator != null),
                    fallbackLabel = fallbackLabel,
                    expanded = expanded,
                    updateIndicator = updateIndicator,
                    onHoverChange = onHoverChange,
                    onDragStart = onDragStart,
                    onDragMove = onDragMove,
                    onDragEnd = onDragEnd,
                    onRefreshAccount = onRefreshAccount,
                    onReorderAccounts = onReorderAccounts,
                    accountActions = accountActions,
                    dragging = dragging,
                    onGearClick = onGearClick,
                    gearDescription = GEAR,
                    autoRetract = autoRetract,
                    onToggleAutoRetract = onToggleAutoRetract,
                    language = language,
                    floatingSupported = floatingSupported,
                    floating = floating,
                    onToggleFloating = onToggleFloating
                )
            }
        }
    }

    /** A03 · #586: o campo estelar fica no corpo do notch, atrás dos anéis. */
    @Test
    fun `o notch contem o no do campo estelar`() = runDesktopComposeUiTest {
        setContent { notch() }

        onNodeWithTag(HUD_STARFIELD_TEST_TAG, useUnmergedTree = true).assertExists()
    }

    /** A03 · #586: cada conta tem um poço no campo estelar, com raio positivo. */
    @Test
    fun `o campo estelar tem um poco por conta com raio positivo`() = runDesktopComposeUiTest {
        setContent { notch() }

        val wells = onNodeWithTag(HUD_STARFIELD_TEST_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().config[HUD_STARFIELD_WELLS]

        assertEquals(accounts.size, wells.size, "um poço por conta")
        assertTrue(wells.all { it.radius > 0f }, "raio dos poços positivo")
    }

    /**
     * #612 A03c: com as contas minimizadas na coluna vertical, o poço do buraco é o anel central de 40 dp
     * (raio 20 dp), não o teto de 32 dp dos anéis. Densidade 1 fixa, então px = dp.
     */
    @Test
    fun `o poco do buraco vertical tem o raio do anel central de 40 dp`() = runDesktopComposeUiTest {
        val account = accounts.first().copy(minimized = true)
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                notch(edge = HudEdge.LEFT, list = listOf(account))
            }
        }

        val wells = onNodeWithTag(HUD_STARFIELD_TEST_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().config[HUD_STARFIELD_WELLS]

        assertEquals(1, wells.size, "um poço para o buraco")
        assertEquals(20f, wells.single().radius, "raio do poço do buraco vertical (px = dp, densidade 1)")
    }

    /** #612 A03c: com as contas cheias, o poço de cada anel segue no teto de 32 dp (raio do anel de 64 dp). */
    @Test
    fun `o poco do anel cheio mantem o raio de 32 dp`() = runDesktopComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                notch(edge = HudEdge.LEFT)
            }
        }

        val wells = onNodeWithTag(HUD_STARFIELD_TEST_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().config[HUD_STARFIELD_WELLS]

        assertEquals(32f, wells.first().radius, "raio do poço do anel cheio (px = dp, densidade 1)")
    }

    /** A03 · #590: com movimento reduzido o campo não desenha captura nenhuma. */
    @Test
    fun `movimento reduzido nao desenha captura`() = runDesktopComposeUiTest {
        setContent { notch(motion = AppMotionPolicy.Reduced) }

        val captures = onNodeWithTag(HUD_STARFIELD_TEST_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().config[HUD_STARFIELD_CAPTURE_COUNT]

        assertEquals(0, captures, "capturas com movimento reduzido")
    }

    /** #592 A05: o poço do anel em execução leva janela de atividade; o ocioso não. */
    @Test
    fun `o poco do anel em execucao leva a janela de atividade`() = runDesktopComposeUiTest {
        mainClock.autoAdvance = false
        val list = listOf(accounts.first().copy(sessionActive = true)) + accounts.drop(1)
        setContent { notch(list = list, motion = AppMotionPolicy.Live) }
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeByFrame()
        val wells = onNodeWithTag(HUD_STARFIELD_TEST_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().config[HUD_STARFIELD_WELLS]

        assertTrue(wells.first().activeSinceMs != null, "anel 0 em execução sem janela de atividade")
        assertEquals(null as Long?, wells[1].activeSinceMs, "anel 1 ocioso com janela de atividade")
    }

    // ------------------------------------------------------------ minimizada (#576)

    /** Minimizada na borda de cima (#612): a conta vai para o buraco; a faixa não mostra anel nem cota, e a pílula sai. */
    @Test
    fun `conta minimizada na borda de cima vai para o buraco e a faixa nao mostra anel nem cota`() = runDesktopComposeUiTest {
        setContent { notch(list = listOf(accounts.first().copy(minimized = true))) }

        onNodeWithTag("hudBlackHole").assertIsDisplayed()
        onNodeWithText("5h 28%").assertDoesNotExist()
        onNodeWithText("Crítico").assertDoesNotExist()
        onNodeWithTag(HUD_STATUS_PILL_TEST_TAG).assertDoesNotExist()
        onAllNodesWithTag(HUD_RING_ITEM_TEST_TAG).assertCountEquals(0)
    }
    /** Buraco na lateral (#600 A04, #602): a célula tem altura exata de célula + linha da contagem; largura não passa da geometria. */
    @Test
    fun `buraco na lateral mede a celula de 106 dp, sem linha da contagem`() = runDesktopComposeUiTest {
        val account = accounts.first().copy(minimized = true)
        setContent { notch(edge = HudEdge.LEFT, list = listOf(account)) }

        val hole = onNodeWithTag("hudBlackHole").getUnclippedBoundsInRoot()
        val geometry = hudNotchSizes(listOf(account), HudEdge.LEFT, "Carregando", false).collapsed
        assertEquals(HUD_BLACK_HOLE_CELL_SIZE, hole.height, "altura do buraco, lateral")
        assertTrue(hole.width <= geometry.width, "largura do buraco (${hole.width}) passa da geometria (${geometry.width}), lateral")
    }

    /** Buraco na borda de cima (A04b, #612): a célula de 106 dp é a da lateral; a largura cabe na geometria horizontal. */
    @Test
    fun `buraco na borda de cima mede a celula de 106 dp, sem linha de foco`() = runDesktopComposeUiTest {
        val account = accounts.first().copy(minimized = true)
        setContent { notch(edge = HudEdge.TOP, list = listOf(account)) }

        val hole = onNodeWithTag("hudBlackHole").getUnclippedBoundsInRoot()
        val geometry = hudNotchSizes(listOf(account), HudEdge.TOP, "Carregando", false).collapsed
        assertEquals(HUD_BLACK_HOLE_CELL_SIZE, hole.height, "altura do buraco, topo")
        assertTrue(hole.width <= geometry.width, "largura do buraco (${hole.width}) passa da geometria (${geometry.width}), topo")
    }

    /** Clique no buraco na borda de cima (A04c, #612): a lista abre com a conta minimizada, que sai da faixa. */
    @Test
    fun `top edge click on the hole opens the list`()= runDesktopComposeUiTest {
        val minimized = accounts.first().copy(minimized = true)
        val visible = accounts[1]
        // Clique real só existe com o notch aberto pelo hover: o balão da lista depende de `open` (HudNotch.kt).
        setContent { notch(expanded = true, edge = HudEdge.TOP, list = listOf(minimized, visible)) }

        onAllNodesWithTag(HUD_RING_ITEM_TEST_TAG).assertCountEquals(1)
        onNodeWithTag("hudBlackHole").performClick()
        waitForIdle()

        assertTrue(
            onAllNodesWithText(minimized.label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "nome '${minimized.label}' da conta minimizada deveria aparecer na lista do buraco, topo"
        )
    }

    /** Hover no buraco na borda de cima (#612): mesmo gesto da lateral abre a lista. */
    @Test
    fun `hover no buraco na borda de cima abre a lista`() = runDesktopComposeUiTest {
        val minimized = accounts.first().copy(minimized = true)
        setContent { notch(expanded = true, edge = HudEdge.TOP, list = listOf(minimized, accounts[1])) }

        onNodeWithTag("hudBlackHole").performMouseInput { enter(center) }
        waitForIdle()

        assertTrue(
            onAllNodesWithText(minimized.label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "nome '${minimized.label}' da conta minimizada deveria aparecer na lista do buraco, topo"
        )
    }

    /** Segundo hover (#612): com a lista já aberta pelo buraco, sair e entrar de novo a mantém; hover não alterna. */
    @Test
    fun `segundo hover no buraco mantem a lista aberta`() = runDesktopComposeUiTest {
        val minimized = accounts.first().copy(minimized = true)
        setContent { notch(expanded = true, edge = HudEdge.LEFT, list = listOf(minimized, accounts[1])) }
        val hole = onNodeWithTag("hudBlackHole")

        hole.performMouseInput { enter(center) }
        waitForIdle()
        hole.performMouseInput { exit(Offset(-1f, -1f)) }
        waitForIdle()
        hole.performMouseInput { enter(center) }
        waitForIdle()

        assertTrue(
            onAllNodesWithText(minimized.label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "segundo hover fechou a lista do buraco; deveria mantê-la aberta"
        )
    }

    /** Transição (#576, A05b; #612): com o buraco já existente, a conta voa até ele em `hudMinimizeMillis`; o notch segura a largura de antes até o fim. */
    @Test
    fun `minimizar anima o voo ao buraco e o notch so encolhe no fim da transicao`() = runDesktopComposeUiTest {
        var targetMinimized by mutableStateOf(false)
        val holder = accounts.first().copy(minimized = true)
        val target = accounts[1]
        val preWidth = hudNotchSizes(listOf(holder, target), HudEdge.TOP, "Carregando", false).collapsed.width
        val finalWidth = hudNotchSizes(listOf(holder, target.copy(minimized = true)), HudEdge.TOP, "Carregando", false).collapsed.width
        assertTrue(finalWidth != preWidth, "precondição: a segunda conta minimizada muda a largura do notch")
        mainClock.autoAdvance = false
        setContent { notch(list = listOf(holder, target.copy(minimized = targetMinimized))) }
        mainClock.advanceTimeByFrame()
        targetMinimized = true
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(hudMinimizeMillis(motionReduced = false) / 2L)
        assertEquals(1, onAllNodesWithTag("hudBlackHoleFlying", useUnmergedTree = true).fetchSemanticsNodes().size, "voo no meio da transição")
        assertEquals(preWidth, notchWidthOf(), "o notch segura a largura de antes no meio da transição")

        mainClock.advanceTimeBy(hudMinimizeMillis(motionReduced = false).toLong())
        onAllNodesWithTag("hudBlackHoleFlying", useUnmergedTree = true).assertCountEquals(0)
        onNodeWithTag("hudBlackHole").assertIsDisplayed()
        assertEquals(finalWidth, notchWidthOf(), "notch depois da transição")
    }

    /** Com "reduzir animações" o corte é seco: a conta já está no buraco no primeiro quadro depois da troca (#612). */
    @Test
    fun `minimizar com animacao reduzida corta para o buraco no primeiro quadro`() = runDesktopComposeUiTest {
        var minimized by mutableStateOf(false)
        val full = accounts.first()
        mainClock.autoAdvance = false
        setContent { notch(list = listOf(full.copy(minimized = minimized)), motion = AppMotionPolicy.Reduced) }
        mainClock.advanceTimeByFrame()
        minimized = true
        mainClock.advanceTimeByFrame()
        onAllNodesWithTag(HUD_RING_ITEM_TEST_TAG).assertCountEquals(0)
        onNodeWithTag("hudBlackHole").assertIsDisplayed()
    }

    private fun ComposeUiTest.notchWidthOf() = onNodeWithTag(HUD_CONTENT_TEST_TAG).getUnclippedBoundsInRoot().width

    /** Controle: sem minimizar, o anel segue de 64 dp e a palavra segue na pílula. */
    @Test
    fun `conta sem minimizar mantem anel de 64 dp e palavra`() = runDesktopComposeUiTest {
        setContent { notch(list = listOf(accounts.first())) }

        onNodeWithText("Crítico").assertIsDisplayed()
        val ring = onNodeWithContentDescription("INFORMATA2", substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(HUD_RING_SIZE, ring.width, "largura do anel")
    }

    // ------------------------------------------------------------ conteúdo

    /** Parado, cada conta tem percentual **e** palavra: cor nunca informa sozinha. */
    @Test
    fun `parado o notch mostra percentual e palavra de cada conta`() = runDesktopComposeUiTest {
        setContent { notch() }

        onNodeWithText("5h 28%").assertIsDisplayed()
        onNodeWithText("Crítico").assertIsDisplayed()
        onNodeWithText("Sem projeção").assertIsDisplayed()
        onNodeWithContentDescription(INFORMATA_RING).assertExists()
    }

    /**
     * As duas janelas com o rótulo, nas quatro bordas (#286): o número da
     * semanal e o da 5h, e não só o da cota em foco sem dizer qual é.
     */
    @Test
    fun `parado o notch mostra cada janela com o rotulo em toda borda`() {
        for (edge in HudEdge.entries) {
            runDesktopComposeUiTest {
                setContent { notch(edge = edge) }

                onNodeWithText("7d 9%").assertIsDisplayed()
                onNodeWithText("5h 28%").assertIsDisplayed()
                // Conta de cota única continua só com o número.
                onNodeWithText("\$2.27").assertIsDisplayed()
            }
        }
    }

    /** O balão é de **uma** conta, a do anel sob o ponteiro — como no Codenotch. */
    @Test
    fun `aberto o balao mostra so a conta do anel sob o ponteiro`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true) }

        // Aberto e sem anel sob o ponteiro ainda não há balão.
        onNodeWithTag(HUD_BALLOON_TEST_TAG).assertDoesNotExist()

        hoverRing(INFORMATA_RING)
        onNodeWithText("INFORMATA2").assertIsDisplayed()
        // O plano no rodapé, e o reinício de cada cota com a palavra.
        onNodeWithText("Max 20x").assertIsDisplayed()
        onNodeWithText("Reinicia 22h59").assertIsDisplayed()
        onNodeWithText("Reinicia 27/10 21h00").assertIsDisplayed()
        // F10 adaptado: o usado e o restante em dois textos, lidos como uma linha só.
        onNodeWithContentDescription("28% usado · 72% restante").assertIsDisplayed()
        onNodeWithText("DeepSeek").assertDoesNotExist()

        hoverRing(DEEPSEEK_RING)
        onNodeWithText("DeepSeek").assertIsDisplayed()
        onNodeWithText("INFORMATA2").assertDoesNotExist()
        onNodeWithText("Reinicia 22h59").assertDoesNotExist()
    }

    /** O notch parado fica na tela o tempo todo: o reset é detalhe sob demanda (#189). */
    @Test
    fun `parado o notch nao mostra a hora do reinicio`() = runDesktopComposeUiTest {
        setContent { notch(expanded = false) }

        hoverRing(INFORMATA_RING)
        onNodeWithTag(HUD_BALLOON_TEST_TAG).assertDoesNotExist()
        onNodeWithText("Reinicia 22h59").assertDoesNotExist()
    }

    /** Saldo que não expira não imprime nada no lugar do reset — nem traço. */
    @Test
    fun `cota sem reset nao imprime nada no lugar`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true) }

        hoverRing(DEEPSEEK_RING)
        // O valor aparece no notch e na linha do balão, que para saldo é o próprio valor.
        onAllNodesWithText("\$2.27").assertCountEquals(2)
        onNodeWithText("Reinicia", substring = true).assertDoesNotExist()
        onNodeWithText("—").assertDoesNotExist()
        onNodeWithText("-").assertDoesNotExist()
    }

    /** Cota bloqueada: o motivo aparece no balão e o reinício "mensal" some (#567). */
    @Test
    fun `balao de cota bloqueada mostra o motivo no lugar do reinicio`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true, list = blockedAccounts) }

        hoverRing(BLOCKED_RING)
        onNodeWithText("Sem créditos · trabalho extra pausado").assertIsDisplayed()
        onNodeWithText("mensal", substring = true).assertDoesNotExist()
        onNodeWithText("Reinicia", substring = true).assertDoesNotExist()
    }

    @Test
    fun `sem contas o notch mostra a linha de carregamento`() = runDesktopComposeUiTest {
        setContent { notch(list = emptyList()) }

        onNodeWithText("Carregando").assertIsDisplayed()
    }

    // ------------------------------------------------------------ tamanho

    /**
     * A costura entre a geometria e o que o Compose dispõe. A janela é
     * dimensionada antes de existir composição, e as duas contas podiam divergir
     * sem nada reclamar — foi o que cortou o texto da barra antiga ao meio.
     *
     * Nas quatro bordas: o notch tem exatamente o tamanho recolhido, parado **e**
     * aberto (ele não cresce), e com a janela do tamanho aberto que a geometria
     * calcula, o balão de cada conta cabe inteiro nela, com a altura calculada —
     * a coluna de linhas dele mede o mesmo que `hudBalloonHeight` soma.
     */
    @Test
    fun `o notch e o balao tem exatamente o tamanho que a geometria calcula`() {
        val screen = ScreenWorkArea(x = 0.dp, y = 0.dp, size = DpSize(1920.dp, 1080.dp))
        for (edge in HudEdge.entries) {
            val sizes = hudNotchSizes(accounts, edge, "Carregando", hasUpdateIndicator = false)
            for ((index, ring) in listOf(INFORMATA_RING, DEEPSEEK_RING).withIndex()) {
                runDesktopComposeUiTest {
                    val window = hudDockedWindowBounds(edge, 0.5f, sizes, screen)
                    setContent {
                        AppTheme(isDark = true) {
                            Box(modifier = Modifier.size(window.size)) {
                                HudNotch(
                                    accounts = accounts,
                                    edge = edge,
                                    sizes = sizes,
                                    fallbackLabel = "Carregando",
                                    expanded = true,
                                    notchCenter = window.notchCenterInWindow,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                    val notchBounds = onNodeWithTag(HUD_CONTENT_TEST_TAG).getUnclippedBoundsInRoot()
                    assertEquals(sizes.collapsed.width, notchBounds.width, "$edge: largura do notch")
                    assertEquals(sizes.collapsed.height, notchBounds.height, "$edge: altura do notch")

                    hoverRing(ring)
                    val account = accounts[index]
                    val expected = hudBalloonBoxSize(edge, hudBalloonHeight(account))
                    val balloon = onNodeWithTag(HUD_BALLOON_TEST_TAG).getUnclippedBoundsInRoot()
                    assertEquals(expected.width, balloon.width, "$edge conta $index: largura do balão")
                    assertEquals(expected.height, balloon.height, "$edge conta $index: altura do balão")
                    assertTrue(balloon.left >= 0.dp && balloon.top >= 0.dp, "$edge conta $index: balão fora da janela ($balloon)")
                    assertTrue(
                        balloon.right <= window.size.width && balloon.bottom <= window.size.height,
                        "$edge conta $index: balão fora da janela ($balloon em ${window.size})"
                    )
                    val column = onNodeWithTag(HUD_BALLOON_CONTENT_TEST_TAG).getUnclippedBoundsInRoot()
                    assertEquals(hudBalloonHeight(account) - HUD_BALLOON_PADDING * 2, column.height, "$edge conta $index: linhas do balão")
                    for (tag in listOf(HUD_MOVE_HANDLE_TAG, HUD_GEAR_HANDLE_TAG)) {
                        val handle = onNodeWithTag(tag).getUnclippedBoundsInRoot()
                        assertTrue(
                            handle.left >= 0.dp && handle.top >= 0.dp && handle.right <= window.size.width && handle.bottom <= window.size.height,
                            "$edge: alça $tag fora da janela ($handle em ${window.size})"
                        )
                    }
                    // Aberto, o notch continua do mesmo tamanho e no mesmo lugar.
                    assertEquals(notchBounds, onNodeWithTag(HUD_CONTENT_TEST_TAG).getUnclippedBoundsInRoot(), "$edge: o notch mudou")
                }
            }
        }
    }

    /**
     * O emoji da conta (issue #287) é selo no canto de cima à direita do anel, só
     * na conta que o tem, e passa no máximo `HUD_EMOJI_BADGE_OVERSHOOT` para fora
     * do anel — em toda borda, porque o selo não gira.
     */
    @Test
    fun `o emoji da conta vira selo no canto do anel e so nela`() {
        for (edge in HudEdge.entries) {
            runDesktopComposeUiTest {
                setContent { notch(edge = edge) }
                val badges = onAllNodesWithTag(HUD_ACCOUNT_EMOJI_TEST_TAG, useUnmergedTree = true).fetchSemanticsNodes()
                assertEquals(1, badges.size, "$edge: um selo, o da conta com emoji")
                val badge = onNodeWithTag(HUD_ACCOUNT_EMOJI_TEST_TAG, useUnmergedTree = true).getUnclippedBoundsInRoot()
                val ring = onNodeWithContentDescription(INFORMATA_RING, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertEquals(ring.right + HUD_EMOJI_BADGE_OVERSHOOT, badge.right, "$edge: direita do selo")
                assertEquals(ring.top - HUD_EMOJI_BADGE_OVERSHOOT, badge.top, "$edge: topo do selo")
                val notch = onNodeWithTag(HUD_CONTENT_TEST_TAG).getUnclippedBoundsInRoot()
                assertTrue(
                    badge.left >= notch.left && badge.right <= notch.right && badge.top >= notch.top && badge.bottom <= notch.bottom,
                    "$edge: o selo sai do notch ($badge em $notch)"
                )
            }
        }
    }

    // ------------------------------------------------------------ troca de emoji (#585)

    /**
     * Selos de emoji na árvore: a caixa do emoji novo (com a tag) e a da lua velha,
     * do mesmo tamanho e sem tag. O texto do glifo não aparece na semântica
     * (`clearAndSetSemantics`), então a contagem é pela caixa.
     */
    private fun ComposeUiTest.emojiBadgeCount(): Int {
        val incoming = onNodeWithTag(HUD_ACCOUNT_EMOJI_TEST_TAG, useUnmergedTree = true).fetchSemanticsNode()
        return countNodesOfSize(onRoot(useUnmergedTree = true).fetchSemanticsNode(), incoming.size)
    }

    private fun countNodesOfSize(node: SemanticsNode, size: IntSize): Int =
        (if (node.size == size) 1 else 0) + node.children.sumOf { countNodesOfSize(it, size) }

    /**
     * Trocar o emoji com a conta na tela (#585): durante a troca a velha sai e a nova
     * entra, dois selos; depois de `moonSwapMillis` sobra só a nova.
     */
    @Test
    fun `trocar o emoji mantem a lua velha durante a troca e depois so o novo`() = runDesktopComposeUiTest {
        var emoji by mutableStateOf<AccountEmoji?>(AccountEmoji.FOX)
        mainClock.autoAdvance = false
        setContent { notch(list = listOf(accounts.first().copy(accountEmoji = emoji))) }
        mainClock.advanceTimeByFrame()
        assertEquals(1, emojiBadgeCount(), "antes da troca: um selo")

        emoji = AccountEmoji.CAT
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(AppGargantuaTokens.moonSwapOutMillis / 2L)
        assertEquals(2, emojiBadgeCount(), "no meio da saída: a velha e a nova")

        mainClock.advanceTimeBy(AppGargantuaTokens.moonSwapMillis.toLong())
        assertEquals(1, emojiBadgeCount(), "depois de moonSwapMillis: só a nova")
        onNodeWithTag(HUD_ACCOUNT_EMOJI_TEST_TAG, useUnmergedTree = true).assertExists()
    }

    /**
     * Com "reduzir animações" o corte é seco (#585): no primeiro quadro depois da
     * troca a lua velha já saiu da árvore, sem período de dois selos.
     */
    @Test
    fun `trocar o emoji com animacao reduzida corta a lua velha no primeiro quadro`() = runDesktopComposeUiTest {
        var emoji by mutableStateOf<AccountEmoji?>(AccountEmoji.FOX)
        mainClock.autoAdvance = false
        setContent {
            notch(list = listOf(accounts.first().copy(accountEmoji = emoji)), motion = AppMotionPolicy.Reduced)
        }
        mainClock.advanceTimeByFrame()

        emoji = AccountEmoji.CAT
        // Dois quadros: o LaunchedEffect da troca precisa rodar antes da asserção.
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeByFrame()
        assertEquals(1, emojiBadgeCount(), "com animação reduzida: só a nova depois da troca")
    }

    // ------------------------------------------------------------ gestos

    /** Como no Codenotch: o clique num anel recoleta aquela conta, e só ela. */
    @Test
    fun `o clique num anel atualiza aquela conta`() = runDesktopComposeUiTest {
        val refreshed = mutableListOf<UsageTargetKey>()
        setContent { notch(onRefreshAccount = { target -> refreshed += target }) }

        onNodeWithContentDescription(DEEPSEEK_RING).performClick()
        assertEquals(listOf(accounts[1].targetKey), refreshed)
        onNodeWithContentDescription(INFORMATA_RING).performClick()
        assertEquals(listOf(accounts[1].targetKey, accounts[0].targetKey), refreshed)
        // Fora dos anéis — a margem antes do primeiro — o clique não atualiza nada.
        onNodeWithTag(HUD_CONTENT_TEST_TAG).performMouseInput { click(Offset(14f, centerY)) }
        assertEquals(2, refreshed.size)
    }

    /**
     * Pressão longa de 300 ms sobre um anel, arrastada até passar do meio do vizinho, e soltada: a ordem nova sai
     * pelo callback, com a conta arrastada na posição nova e as outras na ordem que já tinham.
     */
    @Test
    fun `pressao longa sobre um anel e arrasto reordenam as contas`() = runDesktopComposeUiTest {
        val reordered = mutableListOf<List<UsageTargetKey>>()
        setContent { notch(onReorderAccounts = { order -> reordered.add(order) }) }

        val from = ringCenterInBody(INFORMATA_RING)
        val past = ringCenterInBody(DEEPSEEK_RING) + Offset(80f, 0f)
        val body = onNodeWithTag(HUD_CONTENT_TEST_TAG)
        mainClock.autoAdvance = false
        // O hold conta pelo relogio virtual (withTimeoutOrNull): avanca antes de mover.
        body.performTouchInput { down(from) }
        mainClock.advanceTimeBy(HUD_REORDER_HOLD_MILLIS + 100)
        waitForIdle()
        body.performTouchInput { moveTo(past) }
        waitForIdle()
        body.performTouchInput { up() }
        waitForIdle()

        val expected = (listOf(accounts[1], accounts[0]) + accounts.drop(2)).map { account -> account.targetKey }
        assertEquals(listOf(expected), reordered, "esperava a ordem nova ao soltar")
    }

    /**
     * Durante o arrasto o anel capturado segue o ponteiro sem mola (o deslocamento é ponteiro − pressão) e a vizinha
     * atravessada anda no sentido oposto, pela mola, até assentar (#584, A04b2).
     */
    @Test
    fun `arrasto leva o anel capturado com o ponteiro e a vizinha no sentido oposto`() = runDesktopComposeUiTest {
        setContent { notch(onReorderAccounts = {}) }

        val from = ringCenterInBody(INFORMATA_RING)
        val neighborBefore = ringCenterInBody(DEEPSEEK_RING)
        val past = neighborBefore + Offset(80f, 0f)
        val body = onNodeWithTag(HUD_CONTENT_TEST_TAG)
        mainClock.autoAdvance = false
        body.performTouchInput { down(from) }
        mainClock.advanceTimeBy(HUD_REORDER_HOLD_MILLIS + 100)
        waitForIdle()
        body.performTouchInput { moveTo(past) }
        waitForIdle()
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(2_000L)
        waitForIdle()

        val pointerDelta = past - from
        val capturedDelta = ringCenterInBody(INFORMATA_RING) - from
        assertTrue(
            kotlin.math.abs(capturedDelta.x - pointerDelta.x) < 1f,
            "anel capturado devia andar o delta do ponteiro (${pointerDelta.x}px), andou ${capturedDelta.x}px"
        )
        val neighborDelta = ringCenterInBody(DEEPSEEK_RING) - neighborBefore
        assertTrue(neighborDelta.x < -1f, "vizinha atravessada devia andar no sentido oposto, andou ${neighborDelta.x}px")
        body.performTouchInput { up() }
        waitForIdle()
    }

    /** Clique curto segue recoletando a conta, e não reordena. */
    @Test
    fun `clique curto num anel recoleta e nao reordena`() = runDesktopComposeUiTest {
        val refreshed = mutableListOf<UsageTargetKey>()
        val reordered = mutableListOf<List<UsageTargetKey>>()
        setContent {
            notch(
                onRefreshAccount = { target -> refreshed += target },
                onReorderAccounts = { order -> reordered.add(order) }
            )
        }

        onNodeWithContentDescription(DEEPSEEK_RING).performClick()
        waitForIdle()

        assertEquals(listOf(accounts[1].targetKey), refreshed)
        assertTrue(reordered.isEmpty(), "clique curto não reordena, veio $reordered")
    }

    /** Esc cancela o arrasto; soltar onde a conta já estava também não reordena. */
    @Test
    fun `esc cancela o arrasto e soltar no mesmo lugar nao reordena`() = runDesktopComposeUiTest {
        val reordered = mutableListOf<List<UsageTargetKey>>()
        setContent { notch(onReorderAccounts = { order -> reordered.add(order) }) }

        val body = onNodeWithTag(HUD_CONTENT_TEST_TAG)
        val from = ringCenterInBody(INFORMATA_RING)
        val past = ringCenterInBody(DEEPSEEK_RING) + Offset(4f, 0f)
        body.performMouseInput {
            moveTo(from)
            press()
        }
        waitForIdle()
        body.performMouseInput { moveTo(past) }
        waitForIdle()
        body.performKeyInput {
            keyDown(Key.Escape)
            keyUp(Key.Escape)
        }
        waitForIdle()
        body.performMouseInput { release() }
        waitForIdle()
        assertTrue(reordered.isEmpty(), "Esc cancela o arrasto, veio $reordered")

        body.performMouseInput {
            moveTo(from)
            press()
        }
        waitForIdle()
        body.performMouseInput { release() }
        waitForIdle()
        assertTrue(reordered.isEmpty(), "soltar no mesmo lugar não reordena, veio $reordered")
    }

    /** Centro de um anel no corpo do notch, em px: é onde o ponteiro pega o anel. */
    private fun ComposeUiTest.ringCenterInBody(description: String): Offset {
        val body = onNodeWithTag(HUD_CONTENT_TEST_TAG).fetchSemanticsNode().boundsInRoot
        val ring = onNodeWithContentDescription(description, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return ring.center - body.topLeft
    }

    /** O leitor de tela chega à mesma ação pela semântica do anel. */
    @Test
    fun `cada anel declara a acao de atualizar a conta`() = runDesktopComposeUiTest {
        val refreshed = mutableListOf<UsageTargetKey>()
        setContent { notch(onRefreshAccount = { target -> refreshed += target }) }

        onNode(hasClickAction() and hasAnyDescendant(hasContentDescription(DEEPSEEK_RING)))
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf(accounts[1].targetKey), refreshed)
    }

    /** O balão traz os botões do card daquela conta, embaixo. */
    @Test
    fun `o balao traz os botoes do card da conta`() = runDesktopComposeUiTest {
        setContent {
            notch(expanded = true, accountActions = { account -> Text("botões de ${account.label}") })
        }

        hoverRing(DEEPSEEK_RING)
        onNodeWithText("botões de DeepSeek").assertIsDisplayed()
    }

    /** O balão da conta traz Minimizar, e o clique devolve a chave daquela conta (#576). */
    @Test
    fun `o balao da conta traz Minimizar e o clique devolve a chave da conta`() = runDesktopComposeUiTest {
        val toggled = mutableListOf<UsageTargetKey>()
        setContent {
            notch(
                expanded = true,
                accountActions = { account ->
                    HudAccountActions(
                        account = account,
                        language = AppLanguage.PT,
                        teamEnabledProfileIds = emptySet(),
                        cliSessionPulse = SessionPulse.EMPTY,
                        teamSessionPulse = SessionPulse.EMPTY,
                        actions = inertShellActions(),
                        onRefresh = {},
                        onToggleMinimize = { target -> toggled += target }
                    )
                }
            )
        }

        hoverRing(DEEPSEEK_RING)
        onNodeWithContentDescription("Minimizar").assertIsDisplayed()
        onNodeWithContentDescription("Minimizar").performClick()
        assertEquals(listOf(accounts[1].targetKey), toggled)
    }

    /**
     * Só a mão move: arrastar pelo corpo não tira o notch do lugar, e o ponteiro
     * que escorregou além do limiar também não recoleta a conta do anel.
     */
    @Test
    fun `arrastar pelo corpo nao move nem atualiza`() = runDesktopComposeUiTest {
        var clicks = 0
        val events = mutableListOf<String>()
        setContent {
            notch(
                onDragStart = { events += "start" },
                onDragMove = { events += "move" },
                onDragEnd = { events += "end" },
                onRefreshAccount = { clicks += 1 }
            )
        }

        onNodeWithContentDescription(HUD_NOTCH_DESCRIPTION).performMouseInput {
            moveTo(center)
            press()
            moveTo(center + Offset(60f, 0f))
            release()
        }
        waitForIdle()

        assertEquals(0, clicks)
        assertTrue(events.isEmpty(), "esperava nenhum evento de arrasto, veio $events")
    }

    /** O arrasto sobrevive à recomposição que ele mesmo provoca na janela da HUD. */
    @Test
    fun `o arrasto sobrevive a recomposicao a cada movimento`() = runDesktopComposeUiTest {
        var moves by mutableStateOf(0)
        setContent { notch(expanded = true, fallbackLabel = "movimentos $moves", onDragMove = { moves += 1 }) }

        val target = onNodeWithTag(HUD_MOVE_HANDLE_TAG)
        target.performMouseInput {
            moveTo(center)
            press()
        }
        waitForIdle()
        repeat(3) { step ->
            target.performMouseInput { moveTo(center + Offset(30f * (step + 1), 0f)) }
            waitForIdle()
        }
        target.performMouseInput { release() }
        waitForIdle()

        assertTrue(moves >= 3, "esperava o arrasto continuar depois de recompor, veio $moves")
    }

    /** O botão direito levava ao modo somente cards, que saiu do app; hoje é engolido. */
    @Test
    fun `botao direito nao recoleta nem arrasta`() = runDesktopComposeUiTest {
        var opens = 0
        val events = mutableListOf<String>()
        setContent {
            notch(
                onDragStart = { events += "start" },
                onDragEnd = { events += "end" },
                onRefreshAccount = { opens += 1 }
            )
        }

        onNodeWithContentDescription(HUD_NOTCH_DESCRIPTION).performMouseInput {
            moveTo(center)
            press(MouseButton.Secondary)
            release(MouseButton.Secondary)
        }
        waitForIdle()

        assertEquals(0, opens)
        assertTrue(events.isEmpty(), "esperava nenhum evento de arrasto, veio $events")
    }

    @Test
    fun `o notch avisa quando o ponteiro entra e sai`() = runDesktopComposeUiTest {
        val reported = mutableListOf<Boolean>()
        setContent { notch(onHoverChange = { hovered -> reported += hovered }) }

        onNodeWithContentDescription(HUD_NOTCH_DESCRIPTION).performMouseInput { enter(center) }
        waitForIdle()
        assertEquals(true, reported.last())

        onNodeWithContentDescription(HUD_NOTCH_DESCRIPTION).performMouseInput { exit(Offset(-1f, -1f)) }
        waitForIdle()
        assertEquals(false, reported.last())
    }

    // ------------------------------------------------------------ faixa compacta

    private val manyAccounts = (1..7).map { index ->
        account("Conta $index", "Sem projeção", AppTone.NEUTRAL, HudQuota("5h", "${index}%", index / 100f, AppTone.NEUTRAL, resetText = null, hasForecast = false))
    }

    /** Compacta, a faixa é a célula do Codenotch: anel e percentual, a palavra vai para o balão. */
    @Test
    fun `compacta a palavra sai da faixa e continua no balao e no anel`() = runDesktopComposeUiTest {
        val sizes = hudNotchSizes(manyAccounts, HudEdge.TOP, "Carregando", false, maxAlong = 400.dp)
        assertTrue(sizes.compact)
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.size(1200.dp, 600.dp)) {
                    HudNotch(accounts = manyAccounts, edge = HudEdge.TOP, sizes = sizes, fallbackLabel = "Carregando", expanded = true)
                }
            }
        }

        onNodeWithText("1%").assertIsDisplayed()
        onAllNodesWithText("Sem projeção").assertCountEquals(0)
        hoverRing("Conta 1 · Sem projeção · 5h 1%")
        onNodeWithText("Conta 1").assertIsDisplayed()
        onNodeWithText("Sem projeção").assertIsDisplayed()
    }

    /** A costura de tamanho vale também compacta, nas quatro bordas. */
    @Test
    fun `compacta o notch tem o tamanho que a geometria calcula`() {
        for (edge in HudEdge.entries) {
            runDesktopComposeUiTest {
                val sizes = hudNotchSizes(manyAccounts, edge, "Carregando", false, maxAlong = 300.dp)
                assertTrue(sizes.compact, "$edge")
                setContent {
                    AppTheme(isDark = true) {
                        Box(modifier = Modifier.size(1400.dp, 1000.dp)) {
                            HudNotch(
                                accounts = manyAccounts, edge = edge, sizes = sizes, fallbackLabel = "Carregando"
                            )
                        }
                    }
                }
                val bounds = onNodeWithTag(HUD_CONTENT_TEST_TAG).getUnclippedBoundsInRoot()
                assertEquals(sizes.collapsed.width, bounds.width, "$edge: largura")
                assertEquals(sizes.collapsed.height, bounds.height, "$edge: altura")
            }
        }
    }

    // ------------------------------------------------------------ saída de conta (K1)

    /**
     * Desligar uma API (K1): durante o colapso o notch não se mexe; depois a vaga
     * fecha e o notch recolhe **dentro da janela** até o tamanho sem a conta,
     * enquanto as que ficam passam de compactas a completas. Sem salto no fim.
     */
    @Test
    fun `ao sair uma conta o notch recolhe ate o tamanho sem ela e as vizinhas desdobram`() = runDesktopComposeUiTest {
        val staying = listOf(
            account("Padrão", "Crítico", AppTone.CRITICAL,
                HudQuota("7d", "26%", 0.26f, AppTone.OK, resetText = null, hasForecast = true),
                HudQuota("5h", "92%", 0.92f, AppTone.CRITICAL, resetText = null, hasForecast = true)),
            account("Codex", "Normal", AppTone.OK,
                HudQuota("7d", "28%", 0.28f, AppTone.OK, resetText = null, hasForecast = true),
                HudQuota("5h", "22%", 0.22f, AppTone.OK, resetText = null, hasForecast = true))
        )
        val leaving = account("Go", "Sem projeção", AppTone.NEUTRAL,
            HudQuota("mensal", "3%", 0.03f, AppTone.NEUTRAL, resetText = null, hasForecast = false)
        ).copy(presence = HudPresence.LEAVING)
        val all = staying + leaving
        // O teto exato da faixa completa das duas: com a terceira, compacta.
        val budget = hudNotchSizes(staying, HudEdge.RIGHT, "", false).collapsed.height
        val before = hudNotchSizes(all, HudEdge.RIGHT, "", false, maxAlong = budget)
        val after = hudNotchSizes(staying, HudEdge.RIGHT, "", false, maxAlong = budget)
        assertTrue(before.compact && !after.compact)
        mainClock.autoAdvance = false
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.size(600.dp, 900.dp)) {
                    HudNotch(accounts = all, edge = HudEdge.RIGHT, sizes = before, settledSizes = after, fallbackLabel = "")
                }
            }
        }
        val height = { onNodeWithTag(HUD_CONTENT_TEST_TAG).getUnclippedBoundsInRoot().height }
        mainClock.advanceTimeByFrame()
        assertEquals(before.collapsed.height, height(), "o notch mudou antes do colapso acabar")
        onAllNodesWithText("Normal").assertCountEquals(0)

        mainClock.advanceTimeBy(AppGargantuaTokens.collapseMillis - 50L)
        assertEquals(before.collapsed.height, height(), "o notch mudou durante o colapso")

        mainClock.advanceTimeBy(50L + AppGargantuaTokens.departureSettleMillis / 2L)
        val middle = height()
        assertTrue(middle < before.collapsed.height && middle > after.collapsed.height, "no meio da vaga o notch devia estar recolhendo: $middle")

        mainClock.advanceTimeBy(AppGargantuaTokens.departureSettleMillis.toLong())
        assertEquals(after.collapsed.height, height(), "assentado, o notch tem o tamanho sem a conta")
        onNodeWithText("Normal").assertIsDisplayed()
        onNodeWithText("5h 22%").assertIsDisplayed()
    }

    // ------------------------------------------------------------ alças (rodada 3)

    @Test
    fun `as alcas aparecem so com o notch aberto`() = runDesktopComposeUiTest {
        var open by mutableStateOf(false)
        setContent { notch(expanded = open) }

        onNodeWithTag(HUD_MOVE_HANDLE_TAG).assertDoesNotExist()
        onNodeWithTag(HUD_GEAR_HANDLE_TAG).assertDoesNotExist()
        open = true
        waitForIdle()
        onNodeWithContentDescription("Mover a barra HUD").assertIsDisplayed()
        onNodeWithContentDescription(GEAR).assertIsDisplayed()
    }

    /** A mão é o jeito descobrível de mover: arrastar por ela move e não abre nada. */
    @Test
    fun `arrastar pela mao move o notch`() = runDesktopComposeUiTest {
        var opens = 0
        val events = mutableListOf<String>()
        setContent {
            notch(
                expanded = true,
                onDragStart = { events += "start" },
                onDragMove = { events += "move" },
                onDragEnd = { events += "end" },
                onRefreshAccount = { opens += 1 }
            )
        }

        onNodeWithTag(HUD_MOVE_HANDLE_TAG).performMouseInput {
            moveTo(center)
            press()
            moveTo(center + Offset(0f, 80f))
            release()
        }
        waitForIdle()

        assertEquals(0, opens)
        assertEquals("start", events.first())
        assertEquals("end", events.last())
    }

    /** Carregando, a mão continua na tela: tirá-la da composição cancelaria o gesto. */
    @Test
    fun `durante o arrasto a mao continua e o balao some`() = runDesktopComposeUiTest {
        setContent { notch(expanded = false, dragging = true) }

        onNodeWithTag(HUD_MOVE_HANDLE_TAG).assertIsDisplayed()
        onNodeWithTag(HUD_BALLOON_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun `a engrenagem chama a acao dela`() = runDesktopComposeUiTest {
        var gears = 0
        setContent { notch(expanded = true, onGearClick = { gears += 1 }) }

        onNodeWithContentDescription(GEAR).performClick()
        assertEquals(1, gears)
    }

    /** Ir do notch até uma alça não pode fechar o notch: a alça conta como "em cima". */
    @Test
    fun `o ponteiro sobre uma alca conta como sobre o notch`() = runDesktopComposeUiTest {
        val reported = mutableListOf<Boolean>()
        setContent { notch(expanded = true, onHoverChange = { hovered -> reported += hovered }) }

        onNodeWithTag(HUD_GEAR_HANDLE_TAG).performMouseInput { enter(center) }
        waitForIdle()
        assertEquals(true, reported.last())
    }

    /** #619: o botão de soltar/encaixar só existe onde a plataforma suporta (Windows). */
    @Test
    fun `o botao de soltar da borda aparece com o notch aberto e suporte`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true, floatingSupported = true) }

        onNodeWithContentDescription("Soltar da borda").assertIsDisplayed()
    }

    @Test
    fun `o botao de soltar da borda tem rotulo em ingles`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true, floatingSupported = true, language = AppLanguage.EN) }

        onNodeWithContentDescription("Release from edge").assertIsDisplayed()
    }

    @Test
    fun `sem suporte da plataforma o botao de soltar nao existe`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true, floatingSupported = false) }

        onNodeWithContentDescription(GEAR).assertIsDisplayed()
        onNodeWithTag(HUD_FLOAT_HANDLE_TAG).assertDoesNotExist()
    }

    @Test
    fun `o clique no botao de soltar chama a acao`() = runDesktopComposeUiTest {
        var toggles = 0
        setContent { notch(expanded = true, floatingSupported = true, onToggleFloating = { toggles += 1 }) }

        onNodeWithTag(HUD_FLOAT_HANDLE_TAG).performClick()
        assertEquals(1, toggles)
    }

    /** O botão novo fica por fora da engrenagem: a posição dela não pode mudar por causa dele. */
    @Test
    fun `o botao de soltar nao muda a posicao da engrenagem`() = runDesktopComposeUiTest {
        var supported by mutableStateOf(false)
        setContent { notch(expanded = true, floatingSupported = supported) }

        val withoutButton = onNodeWithContentDescription(GEAR).getUnclippedBoundsInRoot()
        supported = true
        waitForIdle()
        onNodeWithTag(HUD_FLOAT_HANDLE_TAG).assertIsDisplayed()
        val withButton = onNodeWithContentDescription(GEAR).getUnclippedBoundsInRoot()
        assertEquals(withoutButton, withButton, "a engrenagem nao muda de lugar com o botao novo")
    }

    // ------------------------------------------------------------ modo recolher (#400)

    /**
     * Opacidade do pixel no meio do notch, perto da borda de dentro: fora da
     * faixa recolhida, então só o notch revelado pela íris o pinta.
     */
    private fun ComposeUiTest.notchInnerAlpha(edge: HudEdge = HudEdge.TOP, atCorner: Boolean = false): Float {
        val bounds = onNodeWithTag(HUD_CONTENT_TEST_TAG).getUnclippedBoundsInRoot()
        val pixels = onRoot().captureToImage().toPixelMap()
        val x = when {
            edge == HudEdge.LEFT -> bounds.right - 12.dp
            edge == HudEdge.RIGHT -> bounds.left + 12.dp
            // O canto de dentro, o último ponto que o disco alcança.
            atCorner -> bounds.left + 20.dp
            else -> (bounds.left + bounds.right) / 2
        }
        val y = when (edge) {
            HudEdge.TOP -> bounds.bottom - 12.dp
            HudEdge.BOTTOM -> bounds.top + 12.dp
            else -> (bounds.top + bounds.bottom) / 2
        }
        return pixels[x.value.toInt(), y.value.toInt()].alpha
    }

    @Test
    fun `sem o modo recolher a hud nao tem faixa nem alfinete`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true) }

        onNodeWithTag(HUD_RETRACTED_STRIP_TAG).assertDoesNotExist()
        onNodeWithTag(HUD_RETRACT_HANDLE_TAG).assertDoesNotExist()
        assertTrue(notchInnerAlpha() > 0.9f)
    }

    /** Recolhida, só a faixa: o notch some e cada conta vira um ponto com a palavra na descrição. */
    @Test
    fun `recolhida so a faixa fica a vista em toda borda`() {
        for (edge in HudEdge.entries) {
            runDesktopComposeUiTest {
                setContent { notch(edge = edge, autoRetract = true) }

                onNodeWithContentDescription(
                    "Barra HUD recolhida · INFORMATA2: Crítico · DeepSeek: Sem projeção"
                ).assertIsDisplayed()
                assertTrue(notchInnerAlpha(edge) < 0.05f, "$edge: o notch devia estar recolhido")
            }
        }
    }

    /** O ponteiro na faixa conta como sobre a HUD: é por ela que a íris abre. */
    @Test
    fun `o ponteiro sobre a faixa conta como sobre o notch`() = runDesktopComposeUiTest {
        val reported = mutableListOf<Boolean>()
        setContent { notch(autoRetract = true, onHoverChange = { hovered -> reported += hovered }) }

        onNodeWithTag(HUD_RETRACTED_STRIP_TAG).performMouseInput { enter(center) }
        waitForIdle()
        assertEquals(true, reported.last())
    }

    /** Aberta, a íris revela o notch inteiro e o alfinete aparece ao lado da mão. */
    @Test
    fun `aberta a iris revela o notch e o alfinete`() = runDesktopComposeUiTest {
        var open by mutableStateOf(false)
        setContent { notch(expanded = open, autoRetract = true, onToggleAutoRetract = {}) }

        assertTrue(notchInnerAlpha() < 0.05f)
        onNodeWithTag(HUD_RETRACT_HANDLE_TAG).assertDoesNotExist()
        open = true
        waitForIdle()
        assertTrue(notchInnerAlpha() > 0.9f)
        onNodeWithContentDescription("Manter a barra HUD aberta").assertIsDisplayed()
        open = false
        waitForIdle()
        assertTrue(notchInnerAlpha() < 0.05f)
    }

    /** No meio da íris o notch está só em parte: a revelação é um quadro, não um salto. */
    @Test
    fun `a iris abre por quadros e com animacao reduzida abre de uma vez`() {
        fun midway(motion: AppMotionPolicy): Float {
            var alpha = 0f
            runDesktopComposeUiTest {
                var open by mutableStateOf(false)
                setContent { notch(expanded = open, autoRetract = true, motion = motion) }
                mainClock.autoAdvance = false
                open = true
                mainClock.advanceTimeByFrame()
                mainClock.advanceTimeBy(AppGargantuaTokens.irisOpenMillis * 15L / 100)
                alpha = notchInnerAlpha(atCorner = true)
            }
            return alpha
        }
        // Aos 15% o disco ainda não chegou ao canto de dentro do notch.
        assertTrue(midway(AppMotionPolicy.Static) < 0.05f, "com animação o notch não pode surgir inteiro")
        assertTrue(midway(AppMotionPolicy.Reduced) > 0.9f, "com animação reduzida é corte seco")
    }

    /** O alfinete alterna o modo e diz a ação, não só o estado. */
    @Test
    fun `o alfinete alterna o modo recolher`() = runDesktopComposeUiTest {
        var toggles = 0
        setContent { notch(expanded = true, onToggleAutoRetract = { toggles += 1 }) }

        onNodeWithContentDescription("Recolher a barra HUD quando parada").performClick()
        assertEquals(1, toggles)
    }

    // ------------------------------------------------------------ balão da engrenagem (rodada 3)

    /** O conteúdo de teste do balão da engrenagem: uma ação do rodapé e a saída do app. */
    @Composable
    private fun appBalloonFixture(onRefresh: () -> Unit, onQuit: () -> Unit) {
        HudAppBalloonContent(
            language = AppLanguage.PT,
            appVersion = CURRENT_APP_VERSION,
            countdown = null,
            updateIndicator = null,
            actions = {
                FooterActionGroup(language = AppLanguage.PT, onRefresh = onRefresh, onOpenSettings = {})
            },
            onQuit = onQuit
        )
    }

    @Composable
    private fun notchWithActions(onRefresh: () -> Unit = {}, onQuit: () -> Unit = {}) {
        AppTheme(isDark = true) {
            Box(modifier = Modifier.size(900.dp, 600.dp)) {
                HudNotch(
                    accounts = accounts,
                    edge = HudEdge.TOP,
                    sizes = hudNotchSizes(accounts, HudEdge.TOP, "Carregando", false),
                    fallbackLabel = "Carregando",
                    expanded = true,
                    appBalloon = { appBalloonFixture(onRefresh, onQuit) },
                    // Sem `onToggleAutoRetract` o alfinete não é desenhado: o teste dele precisa do alfinete na árvore.
                    onToggleAutoRetract = {},
                    appBalloonHeight = hudAppBalloonHeight(hasUpdateIndicator = false),
                    gearDescription = GEAR
                )
            }
        }
    }

    /** Na barra HUD não há rodapé: a engrenagem abre o que ele oferece. */
    @Test
    fun `a engrenagem abre o balao com as acoes do rodape e o segundo clique nao fecha`() = runDesktopComposeUiTest {
        var refreshes = 0
        setContent { notchWithActions(onRefresh = { refreshes += 1 }) }

        onNodeWithContentDescription(GEAR).performClick()
        waitForIdle()
        onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).assertIsDisplayed()
        onNodeWithTag(HUD_APP_BALLOON_VERSION_TEST_TAG).assertTextEquals("v$CURRENT_APP_VERSION")
        onNodeWithText("Modo de janela").assertDoesNotExist()
        // A mesma fileira do rodapé, pelas mesmas descrições.
        onNodeWithContentDescription("Atualizar agora").performClick()
        assertEquals(1, refreshes)
        onNodeWithContentDescription("Abrir configurações").assertIsDisplayed()
        onNodeWithContentDescription("Abrir ajuda").assertIsDisplayed()

        // Com o hover abrindo o balão (#317), alternar no clique fecharia o que
        // o próprio ponteiro acabou de abrir.
        onNodeWithContentDescription(GEAR).performClick()
        waitForIdle()
        onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).assertIsDisplayed()
    }

    /** O ponteiro sobre a engrenagem abre o balão dela sem clique, como o anel abre o da conta (#317). */
    @Test
    fun `o ponteiro sobre a engrenagem abre o balao dela`() = runDesktopComposeUiTest {
        setContent { notchWithActions() }

        onNodeWithTag(HUD_GEAR_HANDLE_TAG).performMouseInput { enter(center) }
        waitForIdle()
        onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).assertIsDisplayed()
    }

    /** A11o: sair da engrenagem para o alfinete fecha o balão dela. */
    @Test
    fun `o ponteiro sobre o alfinete fecha o balao da engrenagem`() = runDesktopComposeUiTest {
        setContent { notchWithActions() }

        onNodeWithTag(HUD_GEAR_HANDLE_TAG).performMouseInput { enter(center) }
        waitForIdle()
        onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).assertIsDisplayed()
        // O ponteiro já está na janela (sobre a engrenagem): `enter` de novo lança "already hovering"; é `moveTo`.
        onNodeWithTag(HUD_RETRACT_HANDLE_TAG).performMouseInput { moveTo(center) }
        waitForIdle()
        onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).assertDoesNotExist()
    }

    /** A11o: sair da engrenagem para a mão fecha o balão dela. */
    @Test
    fun `o ponteiro sobre a mao fecha o balao da engrenagem`() = runDesktopComposeUiTest {
        setContent { notchWithActions() }

        onNodeWithTag(HUD_GEAR_HANDLE_TAG).performMouseInput { enter(center) }
        waitForIdle()
        onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).assertIsDisplayed()
        // O ponteiro já está na janela (sobre a engrenagem): `enter` de novo lança "already hovering"; é `moveTo`.
        onNodeWithTag(HUD_MOVE_HANDLE_TAG).performMouseInput { moveTo(center) }
        waitForIdle()
        onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).assertDoesNotExist()
    }

    /** Sem balão da engrenagem, o hover não dispara a ação dela: ação é do clique. */
    @Test
    fun `sem balao o ponteiro sobre a engrenagem nao chama a acao dela`() = runDesktopComposeUiTest {
        var gears = 0
        setContent { notch(expanded = true, onGearClick = { gears += 1 }) }

        onNodeWithTag(HUD_GEAR_HANDLE_TAG).performMouseInput { enter(center) }
        waitForIdle()
        assertEquals(0, gears)
        onNodeWithTag(HUD_BALLOON_TEST_TAG).assertDoesNotExist()
    }

    /** Com o balão da engrenagem aberto, passar por um anel mostra aquela conta. */
    @Test
    fun `um anel sob o ponteiro troca o balao da engrenagem pelo da conta`() = runDesktopComposeUiTest {
        setContent { notchWithActions() }

        onNodeWithContentDescription(GEAR).performClick()
        waitForIdle()
        hoverRing(INFORMATA_RING)
        onNodeWithText("INFORMATA2").assertIsDisplayed()
        onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).assertDoesNotExist()
    }

    /**
     * A coluna do balão da engrenagem mede o que `hudAppBalloonHeight` soma: sem
     * atualização, só com o banner (baixando) e com o banner mais o botão.
     */
    @Test
    fun `o balao da engrenagem tem a altura que a geometria calcula`() {
        val cases = listOf(
            null to null,
            DOWNLOADING_INDICATOR to null,
            READY_INDICATOR to {}
        )
        for ((update, action) in cases) {
            runDesktopComposeUiTest {
                setContent {
                    AppTheme(isDark = true) {
                        Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                            HudAppBalloonContent(
                                language = AppLanguage.PT,
                                appVersion = CURRENT_APP_VERSION,
                                countdown = null,
                                updateIndicator = update,
                                actions = { FooterActionGroup(language = AppLanguage.PT, onRefresh = {}, onOpenSettings = {}) },
                                onQuit = {},
                                onUpdateAction = action
                            )
                        }
                    }
                }
                val column = onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).getUnclippedBoundsInRoot()
                assertEquals(
                    hudAppBalloonHeight(update != null, action != null) - HUD_BALLOON_PADDING * 2,
                    column.height,
                    "atualização=$update, ação=${action != null}"
                )
            }
        }
    }

    @Composable
    private fun appBalloonWithUpdate(
        update: HudUpdateIndicator,
        onUpdateAction: (() -> Unit)?,
        onQuit: () -> Unit = {}
    ) {
        AppTheme(isDark = true) {
            Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                HudAppBalloonContent(
                    language = AppLanguage.PT,
                    appVersion = CURRENT_APP_VERSION,
                    countdown = null,
                    updateIndicator = update,
                    actions = { FooterActionGroup(language = AppLanguage.PT, onRefresh = {}, onOpenSettings = {}) },
                    onQuit = onQuit,
                    onUpdateAction = onUpdateAction
                )
            }
        }
    }

    /**
     * A mesma ação da faixa do modo padrão, no balão da engrenagem (#225), como
     * banner e botão (#291): o rótulo com seta sobre fundo transparente não
     * parecia botão.
     */
    @Test
    fun `o balao da engrenagem oferece reiniciar o app e atualizar`() = runDesktopComposeUiTest {
        var restarts = 0
        setContent { appBalloonWithUpdate(READY_INDICATOR, onUpdateAction = { restarts += 1 }) }

        onNodeWithTag(HUD_APP_BALLOON_VERSION_TEST_TAG).assertTextEquals("v$CURRENT_APP_VERSION")
        onNodeWithTag(HUD_APP_BALLOON_UPDATE_BANNER_TAG).assertIsDisplayed()
        onNodeWithText("Versão 38.1.0 pronta").assertIsDisplayed()
        onNodeWithText("Aplicada ao fechar o Usage Monitor").assertIsDisplayed()
        onNodeWithTag(HUD_APP_BALLOON_UPDATE_ACTION_TAG)
            .assertIsDisplayed()
            .assertTextEquals("Reiniciar o app e atualizar")
            .performClick()
        assertEquals(1, restarts)
    }

    /** Baixando não tem ação, como na faixa: alvo clicável sem rótulo seria invisível. */
    @Test
    fun `baixando o balao da engrenagem nao tem acao`() = runDesktopComposeUiTest {
        setContent {
            appBalloonWithUpdate(DOWNLOADING_INDICATOR, onUpdateAction = null)
        }

        onNodeWithText("Baixando 38.1.0").assertIsDisplayed()
        onNodeWithText("42% concluído").assertIsDisplayed()
        onNodeWithTag(HUD_APP_BALLOON_UPDATE_ACTION_TAG).assertDoesNotExist()
    }

    /**
     * Sem bandeja (#416: `tray.supported=false` no Cosmic) o "Sair" do menu dela
     * não existe, e a HUD sem moldura é a única janela. O balão da engrenagem
     * oferece a saída sempre, aberto pelo notch como o usuário o abre.
     */
    @Test
    fun `o balao da engrenagem oferece sair do usage monitor`() = runDesktopComposeUiTest {
        var quits = 0
        setContent { notchWithActions(onQuit = { quits += 1 }) }

        onNodeWithContentDescription(GEAR).performClick()
        waitForIdle()
        onNodeWithTag(HUD_APP_BALLOON_QUIT_TAG)
            .assertIsDisplayed()
            .assertTextEquals("Sair do Usage Monitor")
            .performClick()
        assertEquals(1, quits)
    }

    /** A saída fica abaixo da ação da atualização, e as duas continuam distintas. */
    @Test
    fun `com atualizacao pronta o balao da engrenagem ainda oferece sair`() = runDesktopComposeUiTest {
        var restarts = 0
        var quits = 0
        setContent {
            appBalloonWithUpdate(READY_INDICATOR, onUpdateAction = { restarts += 1 }, onQuit = { quits += 1 })
        }

        val update = onNodeWithTag(HUD_APP_BALLOON_UPDATE_ACTION_TAG).getUnclippedBoundsInRoot()
        val quit = onNodeWithTag(HUD_APP_BALLOON_QUIT_TAG).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(quit.top >= update.bottom, "sair em ${quit.top}, atualização termina em ${update.bottom}")
        onNodeWithTag(HUD_APP_BALLOON_QUIT_TAG).performClick()
        assertEquals(1, quits)
        assertEquals(0, restarts)
    }

    // ------------------------------------------------------------ contagem (#185, #269)

    /**
     * Com a cadência de 60 s (issue #269) a contagem reiniciava a cada minuto na
     * borda da tela. Ela saiu da faixa: nem parado nem aberto o notch a mostra.
     */
    @Test
    fun `a faixa do notch nao mostra a contagem`() = runDesktopComposeUiTest {
        var open by mutableStateOf(false)
        setContent { notch(expanded = open) }

        onAllNodesWithContentDescription(countdown).assertCountEquals(0)
        onNodeWithTag(HUD_COUNTDOWN_CLOCK_TAG).assertDoesNotExist()
        open = true
        waitForIdle()
        onAllNodesWithContentDescription(countdown).assertCountEquals(0)
        onNodeWithTag(HUD_COUNTDOWN_CLOCK_TAG).assertDoesNotExist()
    }

    /** A contagem mora no cabeçalho do balão da engrenagem, com o relógio. */
    @Test
    fun `o balao da engrenagem mostra a contagem`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                HudAppBalloonContent(
                    language = AppLanguage.PT,
                    appVersion = CURRENT_APP_VERSION,
                    countdown = { countdownOf(now + 2.minutes + 5.seconds) },
                    updateIndicator = null,
                    actions = {},
                    onQuit = {}
                )
            }
        }

        onNodeWithText("02:05").assertIsDisplayed()
        onNodeWithContentDescription(countdown).assertIsDisplayed()
        onNodeWithTag(HUD_COUNTDOWN_CLOCK_TAG).assertIsDisplayed()
    }

    @Composable
    private fun countdownOf(
        nextRefreshAt: Instant,
        interval: Duration? = 10.minutes,
        nowProvider: () -> Instant = { now },
        waitNextTick: suspend () -> Unit = {},
        updatesEnabled: Boolean = false
    ) {
        HudCountdown(
            nextRefreshAt = nextRefreshAt,
            description = countdown,
            interval = interval,
            nowProvider = nowProvider,
            waitNextTick = waitNextTick,
            updatesEnabled = updatesEnabled
        )
    }

    @Test
    fun `a contagem decrementa e para em zero`() = runDesktopComposeUiTest {
        val tickChannel = Channel<Unit>(capacity = Channel.UNLIMITED)
        var currentNow = now
        setContent {
            AppTheme(isDark = true) {
                countdownOf(
                    nextRefreshAt = now + 3.seconds,
                    nowProvider = { currentNow },
                    waitNextTick = { tickChannel.receive() },
                    updatesEnabled = true
                )
            }
        }

        onNodeWithText("00:03").assertIsDisplayed()
        currentNow = now + 1.seconds
        tickChannel.trySend(Unit)
        waitForIdle()
        onNodeWithText("00:02").assertIsDisplayed()
        currentNow = now + 3.seconds
        tickChannel.trySend(Unit)
        waitForIdle()
        onNodeWithText("00:00").assertIsDisplayed()
    }

    /**
     * Com o intervalo, o ícone da contagem é o relógio que esvazia (#293); sem
     * ele continua o ↻. Nos dois casos a descrição é a mesma.
     */
    @Test
    fun `com o intervalo a contagem usa o relogio`() = runDesktopComposeUiTest {
        var interval by mutableStateOf<Duration?>(10.minutes)
        setContent { AppTheme(isDark = true) { countdownOf(now + 2.minutes + 5.seconds, interval = interval) } }

        onNodeWithTag(HUD_COUNTDOWN_CLOCK_TAG).assertIsDisplayed()
        onNodeWithContentDescription(countdown).assertIsDisplayed()
        interval = null
        waitForIdle()
        onNodeWithTag(HUD_COUNTDOWN_CLOCK_TAG).assertDoesNotExist()
        onNodeWithContentDescription(countdown).assertIsDisplayed()
    }

    /**
     * O relógio é desenho, e só bitmap o pega: com o intervalo quase inteiro pela
     * frente o setor ocupa o quadrante de baixo à esquerda; faltando pouco ele
     * sumiu dali. Compara o mesmo pixel nos dois instantes.
     */
    @Test
    fun `o relogio esvazia com o tempo`() {
        fun lowerLeft(next: Instant): Color {
            var pixel = Color.Unspecified
            runDesktopComposeUiTest {
                setContent { AppTheme(isDark = true) { countdownOf(next) } }
                val pixels = onNodeWithTag(HUD_COUNTDOWN_CLOCK_TAG).captureToImage().toPixelMap()
                pixel = pixels[pixels.width / 2 - 2, pixels.height / 2 + 2]
            }
            return pixel
        }
        val full = lowerLeft(now + 9.minutes + 50.seconds)
        val almostDue = lowerLeft(now + 10.seconds)
        assertTrue(full != almostDue, "o setor devia ter saído do quadrante de baixo à esquerda")
    }

    // ------------------------------------------------------------ atualização (#225, #291)

    @Test
    fun `sem atualizacao a engrenagem nao tem ponto`() = runDesktopComposeUiTest {
        var open by mutableStateOf(false)
        setContent { notch(expanded = open) }

        onNodeWithTag(HUD_GEAR_HINT_UPDATE_TAG).assertDoesNotExist()
        open = true
        waitForIdle()
        onNodeWithTag(HUD_GEAR_UPDATE_DOT_TAG).assertDoesNotExist()
        onNodeWithContentDescription(GEAR).assertIsDisplayed()
    }

    /**
     * A atualização não ocupa a faixa de anéis (#291): o ícone de celular com seta
     * não dizia "versão nova". Parado, o arco da engrenagem toma o tom; aberto, a
     * engrenagem ganha o ponto e a frase vai na descrição dela, porque cor nunca
     * informa sozinha. E nenhum clique no notch reinicia o app (#225).
     */
    @Test
    fun `a atualizacao e o ponto da engrenagem, parado e aberto`() = runDesktopComposeUiTest {
        var refreshes = 0
        var gearClicks = 0
        var open by mutableStateOf(false)
        setContent {
            notch(
                expanded = open,
                updateIndicator = READY_INDICATOR,
                onRefreshAccount = { refreshes += 1 },
                onGearClick = { gearClicks += 1 }
            )
        }

        onNodeWithTag(HUD_GEAR_HINT_UPDATE_TAG).assertExists()
        onAllNodesWithContentDescription(READY_INDICATOR.description, substring = true).assertCountEquals(0)
        open = true
        waitForIdle()
        onNodeWithTag(HUD_GEAR_UPDATE_DOT_TAG).assertIsDisplayed()
        onNodeWithContentDescription("$GEAR · ${READY_INDICATOR.description}").assertIsDisplayed()
        assertEquals(0, refreshes)
        assertEquals(0, gearClicks)
    }

    /** O notch recolhido tem o mesmo tamanho com e sem atualização: ela não entra na faixa. */
    @Test
    fun `a atualizacao nao muda o tamanho do notch recolhido`() {
        HudEdge.entries.forEach { edge ->
            listOf(accounts, emptyList()).forEach { list ->
                val without = hudNotchSizes(list, edge, "Carregando", hasUpdateIndicator = false)
                val withUpdate = hudNotchSizes(list, edge, "Carregando", hasUpdateIndicator = true, hasUpdateAction = true)
                assertEquals(without.collapsed, withUpdate.collapsed, "$edge, ${list.size} contas")
            }
        }
    }

    // ------------------------------------------------------------ movimento contínuo

    /**
     * O arco de sessão ativa **gira** só com a política contínua: com ela e o
     * relógio manual, dois instantes desenham o anel diferente. Sem ela
     * (`waitForIdle` voltou em todos os outros testes deste arquivo) nada gira.
     */
    @Test
    fun `o arco de sessao ativa gira so com a politica continua`() {
        val active = listOf(accounts.first().copy(sessionActive = true))
        fun frames(policy: AppMotionPolicy): Pair<PixelMap, PixelMap> {
            lateinit var first: PixelMap
            lateinit var second: PixelMap
            runDesktopComposeUiTest {
                mainClock.autoAdvance = false
                setContent {
                    AppTheme(isDark = true, motion = policy) {
                        // Fundo opaco: sobre transparente o antialiasing acumula
                        // alfa a cada quadro composto, e dois instantes diferem
                        // mesmo parados (o mesmo artefato do teste da barra).
                        // A caixa em volta: a órbita gira fora dos limites do anel.
                        Box(modifier = Modifier.testTag(RING_FRAME).background(Color.Black).padding(6.dp)) {
                            AppUsageRing(
                                arcs = listOf(AppRingArc(0.3f, AppTone.OK)),
                                description = "anel",
                                active = active.first().sessionActive
                            )
                        }
                    }
                }
                // Depois do desenho de entrada dos arcos (issue #322), que é
                // finito e acontece com qualquer política não reduzida.
                mainClock.advanceTimeBy(RING_ENTRANCE_SETTLE_MILLIS)
                first = onNodeWithTag(RING_FRAME).captureToImage().toPixelMap()
                mainClock.advanceTimeBy(350)
                second = onNodeWithTag(RING_FRAME).captureToImage().toPixelMap()
            }
            return first to second
        }

        val (liveA, liveB) = frames(AppMotionPolicy.Live)
        assertTrue(differs(liveA, liveB), "com a política contínua o arco devia ter girado")
        val (staticA, staticB) = frames(AppMotionPolicy.Static)
        assertTrue(!differs(staticA, staticB), "sem a política o arco devia ficar parado")
    }

    /**
     * Em repouso — sem sessão, sem atenção, sem coleta — o reflexo corre pelos
     * arcos com a política contínua (issue #322), e sem ela o anel fica parado.
     */
    @Test
    fun `o reflexo corre pelo anel parado so com a politica continua`() {
        assertIdleRingMoves(listOf(AppRingArc(0.8f, AppTone.OK), AppRingArc(0.6f, AppTone.WARNING)))
    }

    /**
     * O anel do Codex no print da #322 (3% e 0%) ficava inteiramente parado.
     * Aqui 1% e 0%: abaixo do mínimo do reflexo do valor, então só o brilho da
     * trilha pode mexer o anel — e com a política contínua ele mexe.
     */
    @Test
    fun `anel quase vazio tambem se mexe com a politica continua`() {
        assertIdleRingMoves(listOf(AppRingArc(0.01f, AppTone.OK), AppRingArc(0f, AppTone.OK)))
    }

    private fun assertIdleRingMoves(ringArcs: List<AppRingArc>) {
        fun frames(policy: AppMotionPolicy): Pair<PixelMap, PixelMap> {
            lateinit var first: PixelMap
            lateinit var second: PixelMap
            runDesktopComposeUiTest {
                mainClock.autoAdvance = false
                setContent {
                    AppTheme(isDark = true, motion = policy) {
                        Box(modifier = Modifier.testTag(RING_FRAME).background(Color.Black).padding(6.dp)) {
                            AppUsageRing(arcs = ringArcs, description = "anel")
                        }
                    }
                }
                mainClock.advanceTimeBy(RING_ENTRANCE_SETTLE_MILLIS)
                first = onNodeWithTag(RING_FRAME).captureToImage().toPixelMap()
                mainClock.advanceTimeBy(500)
                second = onNodeWithTag(RING_FRAME).captureToImage().toPixelMap()
            }
            return first to second
        }

        val (liveA, liveB) = frames(AppMotionPolicy.Live)
        assertTrue(differs(liveA, liveB), "com a política contínua o reflexo devia ter andado")
        val (staticA, staticB) = frames(AppMotionPolicy.Static)
        assertTrue(!differs(staticA, staticB), "sem a política o anel parado não devia mudar: ${diffReport(staticA, staticB)}")
    }

    private fun diffReport(a: PixelMap, b: PixelMap): String {
        var count = 0
        var maxDelta = 0f
        val where = mutableListOf<String>()
        for (y in 0 until minOf(a.height, b.height)) {
            for (x in 0 until minOf(a.width, b.width)) {
                if (a[x, y] != b[x, y]) {
                    count++
                    val d = maxOf(kotlin.math.abs(a[x, y].red - b[x, y].red), kotlin.math.abs(a[x, y].green - b[x, y].green), kotlin.math.abs(a[x, y].alpha - b[x, y].alpha))
                    maxDelta = maxOf(maxDelta, d)
                    if (where.size < 5) where += "($x,$y)"
                }
            }
        }
        return "px=$count maxDelta=$maxDelta size=${a.width}x${a.height} em $where"
    }

    /**
     * Na primeira composição o arco se desenha a partir de zero (issue #322):
     * no quadro inicial ele ainda não está lá, e depois está. Com "Reduzir
     * animações" o primeiro quadro já é o final.
     */
    @Test
    fun `o arco se desenha na entrada e nasce pronto com reduzir animacoes`() {
        fun frames(policy: AppMotionPolicy): Pair<PixelMap, PixelMap> {
            lateinit var first: PixelMap
            lateinit var settled: PixelMap
            runDesktopComposeUiTest {
                mainClock.autoAdvance = false
                setContent {
                    AppTheme(isDark = true, motion = policy) {
                        Box(modifier = Modifier.testTag(RING_FRAME).background(Color.Black).padding(6.dp)) {
                            AppUsageRing(arcs = listOf(AppRingArc(0.6f, AppTone.OK)), description = "anel")
                        }
                    }
                }
                mainClock.advanceTimeByFrame()
                first = onNodeWithTag(RING_FRAME).captureToImage().toPixelMap()
                mainClock.advanceTimeBy(RING_ENTRANCE_SETTLE_MILLIS)
                settled = onNodeWithTag(RING_FRAME).captureToImage().toPixelMap()
            }
            return first to settled
        }

        val (animatedStart, animatedEnd) = frames(AppMotionPolicy.Static)
        assertTrue(differs(animatedStart, animatedEnd), "o arco devia se desenhar depois do primeiro quadro")
        val (reducedStart, reducedEnd) = frames(AppMotionPolicy.Reduced)
        assertTrue(!differs(reducedStart, reducedEnd), "com reduzir animações o arco devia nascer pronto")
    }

    /**
     * A órbita de sessão ativa gira **por fora** do anel: o miolo fica igual com
     * ela e sem ela, e é isso que mantém a marca do fornecedor do mesmo tamanho
     * que a das contas paradas. Fora do anel ela aparece.
     */
    @Test
    fun `a sessao ativa nao encolhe o miolo do anel`() = runDesktopComposeUiTest {
        var active by mutableStateOf(false)
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.testTag(RING_FRAME).background(Color.Black).padding(6.dp)) {
                    AppUsageRing(
                        arcs = listOf(AppRingArc(0.3f, AppTone.OK), AppRingArc(0.6f, AppTone.OK)),
                        description = "anel",
                        size = HUD_RING_SIZE,
                        stroke = HUD_RING_STROKE,
                        gap = HUD_RING_GAP,
                        active = active
                    )
                }
            }
        }
        val still = onNodeWithTag(RING_FRAME).captureToImage().toPixelMap()
        active = true
        waitForIdle()
        val working = onNodeWithTag(RING_FRAME).captureToImage().toPixelMap()

        // O miolo: o quadrado inscrito no arco de dentro, com a moldura de 6dp.
        val frame = 6.dp.value * density.density
        val ring = HUD_RING_SIZE.value * density.density
        val inner = (HUD_RING_STROKE.value + HUD_RING_GAP.value) * 2 * density.density
        val from = (frame + inner + 1).toInt()
        val to = (frame + ring - inner - 1).toInt()
        for (y in from until to) {
            for (x in from until to) {
                assertEquals(still[x, y], working[x, y], "miolo mudou em ($x, $y)")
            }
        }
        assertTrue(differs(still, working), "a órbita devia aparecer em volta do anel")
    }

    /**
     * O arco de fora é o da semanal (issue #278), medido no **bitmap**: a ordem
     * de `rings` está no modelo, mas quem decide qual círculo fica por fora é o
     * desenho, e o que o usuário via era o desenho. A semanal crítica e a 5h
     * normal têm tons diferentes; o topo de cada círculo diz qual é qual.
     */
    @Test
    fun `o arco de fora e o da semanal`() = runDesktopComposeUiTest {
        val informata = accounts.first()
        var critical = Color.Unspecified
        var ok = Color.Unspecified
        setContent {
            AppTheme(isDark = true) {
                critical = AppTone.CRITICAL.color()
                ok = AppTone.OK.color()
                Box(modifier = Modifier.testTag(RING_FRAME).background(Color.Black)) {
                    AppUsageRing(
                        // Fração cheia: o topo de cada círculo fica pintado.
                        arcs = informata.rings.map { quota -> AppRingArc(1f, quota.tone) },
                        description = "anel",
                        size = HUD_RING_SIZE,
                        stroke = HUD_RING_STROKE,
                        gap = HUD_RING_GAP
                    )
                }
            }
        }
        val pixels = onNodeWithTag(RING_FRAME).captureToImage().toPixelMap()
        val stroke = HUD_RING_STROKE.value * density.density
        val gap = HUD_RING_GAP.value * density.density
        val center = pixels.width / 2
        val outer = pixels[center, (stroke / 2).toInt()]
        val inner = pixels[center, (stroke + gap + stroke / 2).toInt()]

        assertTrue(close(outer, critical), "arco de fora $outer devia ser o da semanal (crítica, $critical)")
        assertTrue(close(inner, ok), "arco de dentro $inner devia ser o da 5h (normal, $ok)")
    }

    /** Cada cota do balão carrega o glifo do anel dela, e só as que viram anel. */
    @Test
    fun `o balao marca cada cota com a posicao do anel`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                    HudAccountBalloonContent(account = accounts.first(), language = AppLanguage.PT)
                }
            }
        }
        onNodeWithTag(HUD_BALLOON_RING_LEGEND_TAG_PREFIX + 0).assertIsDisplayed()
        onNodeWithTag(HUD_BALLOON_RING_LEGEND_TAG_PREFIX + 1).assertIsDisplayed()
        onNodeWithTag(HUD_BALLOON_RING_LEGEND_TAG_PREFIX + 2).assertDoesNotExist()
    }

    /** Linha "Resets de limite" do balão: a contagem com o tom dela, e some sem o bloco (#571). */
    @Test
    fun `o balao mostra a linha de resets com a contagem disponivel`() = runDesktopComposeUiTest {
        setBankedResets(bankedResetCount = 1, language = AppLanguage.PT)
        onNodeWithText("Resets de limite").assertIsDisplayed()
        onNodeWithText("1 disponível").assertIsDisplayed()
    }

    @Test
    fun `o balao pluraliza os resets disponiveis`() = runDesktopComposeUiTest {
        setBankedResets(bankedResetCount = 2, language = AppLanguage.PT)
        onNodeWithText("2 disponíveis").assertIsDisplayed()
    }

    /**
     * A barra de progresso da cota aparece no balão: só a fração muda entre as duas
     * capturas, então pixels iguais significam barra ausente (furo L454, sem tag).
     */
    @Test
    fun `a barra de progresso da cota no balao muda de desenho com a fracao`() {
        val low = balloonPixelsWithFraction(0.2f)
        val high = balloonPixelsWithFraction(0.9f)

        val differing = low.countPixelsDifferingFrom(high)
        assertTrue(differing > 0, "Barra de progresso sem efeito: 0 pixels diferem entre fracao 0.2 e 0.9")
    }

    private fun balloonPixelsWithFraction(fraction: Float): PixelMap {
        val base = accounts.first()
        val shown = base.copy(quotas = base.quotas.map { quota -> quota.copy(fraction = fraction) })
        var pixels: PixelMap? = null
        runDesktopComposeUiTest {
            setContent {
                AppTheme(isDark = true) {
                    Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                        HudAccountBalloonContent(account = shown, language = AppLanguage.PT)
                    }
                }
            }
            pixels = onRoot().captureToImage().toPixelMap()
        }
        return checkNotNull(pixels)
    }

    private fun PixelMap.countPixelsDifferingFrom(other: PixelMap): Int {
        var count = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (this[x, y] != other[x, y]) {
                    count += 1
                }
            }
        }
        return count
    }

    /** Quit em inglês: a ação da engrenagem sai "Quit Usage Monitor", não o texto em português. */
    @Test
    fun `o balao de app em ingles oferece quit usage monitor`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                HudAppBalloonContent(
                    language = AppLanguage.EN,
                    appVersion = CURRENT_APP_VERSION,
                    countdown = null,
                    updateIndicator = null,
                    actions = {},
                    onQuit = {}
                )
            }
        }

        onNodeWithTag(HUD_APP_BALLOON_QUIT_TAG).assertTextEquals("Quit Usage Monitor")
    }

    /** Rótulo da contagem em português: "Próxima coleta em", antes do relógio. */
    @Test
    fun `a contagem do balao diz proxima coleta em no portugues`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                HudAppBalloonContent(
                    language = AppLanguage.PT,
                    appVersion = CURRENT_APP_VERSION,
                    countdown = { countdownOf(now + 2.minutes + 5.seconds) },
                    updateIndicator = null,
                    actions = {},
                    onQuit = {}
                )
            }
        }

        onNodeWithText("Próxima coleta em").assertIsDisplayed()
        onNodeWithText("Next fetch in").assertDoesNotExist()
    }

    /** Rótulo da contagem em inglês: "Next fetch in", e o português não aparece. */
    @Test
    fun `a contagem do balao diz next fetch in no ingles`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                HudAppBalloonContent(
                    language = AppLanguage.EN,
                    appVersion = CURRENT_APP_VERSION,
                    countdown = { countdownOf(now + 2.minutes + 5.seconds) },
                    updateIndicator = null,
                    actions = {},
                    onQuit = {}
                )
            }
        }

        onNodeWithText("Next fetch in").assertIsDisplayed()
        onNodeWithText("Próxima coleta em").assertDoesNotExist()
    }

    /** Zero resets em inglês: "none", e o "nenhum" em português some. */
    @Test
    fun `o balao mostra none em ingles quando a contagem e zero`() = runDesktopComposeUiTest {
        setBankedResets(bankedResetCount = 0, language = AppLanguage.EN)
        onNodeWithText("none").assertIsDisplayed()
        onNodeWithText("nenhum").assertDoesNotExist()
    }

    @Test
    fun `o balao mostra nenhum reset quando a contagem e zero`() = runDesktopComposeUiTest {
        setBankedResets(bankedResetCount = 0, language = AppLanguage.PT)
        onNodeWithText("nenhum").assertIsDisplayed()
    }

    @Test
    fun `o balao traduz a linha de resets para ingles`() = runDesktopComposeUiTest {
        setBankedResets(bankedResetCount = 1, language = AppLanguage.EN)
        onNodeWithText("Rate-limit resets").assertIsDisplayed()
        onNodeWithText("1 available").assertIsDisplayed()
    }

    @Test
    fun `o balao esconde a linha de resets sem contagem`() = runDesktopComposeUiTest {
        setBankedResets(bankedResetCount = null, language = AppLanguage.PT)
        onNodeWithText("Resets de limite").assertDoesNotExist()
    }

    @Test
    fun `o balao mostra a linha de creditos extras com a quantidade`() = runDesktopComposeUiTest {
        setExtraCredits(ExtraCreditsBalance(unlimited = false, amount = 12.5), AppLanguage.PT)
        onNodeWithText("Créditos extras").assertExists()
        onNodeWithText("12,5 créditos").assertExists()
    }

    @Test
    fun `o balao mostra creditos extras ilimitados em ingles`() = runDesktopComposeUiTest {
        setExtraCredits(ExtraCreditsBalance(unlimited = true, amount = null), AppLanguage.EN)
        onNodeWithText("Extra credits").assertExists()
        onNodeWithText("unlimited").assertExists()
    }

    @Test
    fun `o balao mostra o singular de um credito extra`() = runDesktopComposeUiTest {
        setExtraCredits(ExtraCreditsBalance(unlimited = false, amount = 1.0), AppLanguage.PT)
        onNodeWithText("1 crédito").assertExists()
    }

    @Test
    fun `o balao esconde a linha de creditos extras sem saldo`() = runDesktopComposeUiTest {
        setExtraCredits(extraCredits = null, language = AppLanguage.PT)
        onNodeWithText("Créditos extras").assertDoesNotExist()
    }

    private fun ComposeUiTest.setExtraCredits(extraCredits: ExtraCreditsBalance?, language: AppLanguage) {
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                    HudAccountBalloonContent(
                        account = accounts.first().copy(extraCredits = extraCredits),
                        language = language
                    )
                }
            }
        }
    }

    private fun ComposeUiTest.setBankedResets(bankedResetCount: Int?, language: AppLanguage) {
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                    HudAccountBalloonContent(
                        account = accounts.first().copy(bankedResetCount = bankedResetCount),
                        language = language
                    )
                }
            }
        }
    }

    /** A seção de sessões CLI aparece com os sinais da conta, e some sem eles (#265). */
    @Test
    fun `o balao mostra os sinais de sessao da conta`() = runDesktopComposeUiTest {
        var shown by mutableStateOf(accounts.first())
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                    HudAccountBalloonContent(account = shown, language = AppLanguage.PT)
                }
            }
        }
        onNodeWithTag(HUD_BALLOON_SESSION_SIGNALS_TAG).assertIsDisplayed()
        onNodeWithText("Sessões CLI").assertIsDisplayed()
        // F10: os sinais são as linhas do detalhe do aviso, um por linha.
        onNodeWithText("Contexto saturado · 1 sessão\nSem resposta há 2h10").assertIsDisplayed()

        shown = accounts.first().copy(sessionSignals = emptyList())
        waitForIdle()
        onNodeWithTag(HUD_BALLOON_SESSION_SIGNALS_TAG).assertDoesNotExist()
    }

    /**
     * Agentes em execução ficam dentro da caixa "Sessões CLI" (protótipo AZ1), mesmo sem
     * sinal de sessão: "executando" e o tipo são textos próprios, filhos da caixa.
     */
    @Test
    fun `o balao põe os agentes em execucao dentro da caixa Sessões CLI`() = runDesktopComposeUiTest {
        val agent = SubagentSummary(
            agentId = "agent-1", description = null, agentType = "frontend-dev", model = null,
            turnCount = 3, totalTokens = 1_000L, costMicros = 0L, unpricedTurnCount = 0,
            maxContextTokens = 100L, activeMillis = 43 * 60_000L, startMillis = 0L, endMillis = 0L,
            lastWriteMillis = 0L, state = SubagentState.RUNNING
        )
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                    HudAccountBalloonContent(
                        account = accounts.first().copy(sessionSignals = emptyList(), runningAgents = listOf(agent)),
                        language = AppLanguage.PT
                    )
                }
            }
        }
        onNodeWithText("Sessões CLI").assertIsDisplayed()
        onNodeWithTag(HUD_BALLOON_SESSION_SIGNALS_TAG).assert(hasAnyDescendant(hasText("executando")))
            .assertIsDisplayed()
        onNodeWithTag(HUD_BALLOON_SESSION_SIGNALS_TAG).assert(hasAnyDescendant(hasText("frontend-dev")))
        onNodeWithTag(HUD_BALLOON_SESSION_SIGNALS_TAG).assert(hasAnyDescendant(hasText("43min ativo")))
            .assertIsDisplayed()
    }

    /**
     * Cotas com grupo (Antigravity: um limite semanal por grupo de modelos) viram
     * caixa com título no balão. O ramo `run.group != null` de `hudBalloonHeight`
     * só tinha teste puro; aqui a coluna desenhada mede o que a geometria soma.
     */
    @Test
    fun `cotas agrupadas medem no balao o que a geometria calcula`() = runDesktopComposeUiTest {
        val grouped = account(
            "Antigravity", "Normal", AppTone.OK,
            HudQuota("5h", "12%", 0.12f, AppTone.OK, resetText = "18h00", hasForecast = false, title = "Sessão 5h", periodType = PeriodType.INTERVAL),
            HudQuota("7d", "40%", 0.4f, AppTone.OK, resetText = "27/10 21h00", hasForecast = false, title = "Gemini Pro", group = "Modelos Gemini", periodType = PeriodType.WEEKLY),
            HudQuota("7d", "8%", 0.08f, AppTone.OK, resetText = "27/10 21h00", hasForecast = false, title = "Gemini Flash", group = "Modelos Gemini", periodType = PeriodType.WEEKLY)
        )
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                    HudAccountBalloonContent(account = grouped, language = AppLanguage.PT)
                }
            }
        }
        onNodeWithText("Modelos Gemini").assertIsDisplayed()
        val column = onNodeWithTag(HUD_BALLOON_CONTENT_TEST_TAG).getUnclippedBoundsInRoot()
        assertEquals(hudBalloonHeight(grouped) - HUD_BALLOON_PADDING * 2, column.height)
    }

    /** O balão da Anthropic nomeia cada limite: o geral da sessão, o semanal e o do modelo. */
    @Test
    fun `balao da Anthropic nomeia o limite geral e o do modelo`() = runDesktopComposeUiTest {
        val entries = listOf(
            anthropicEntry("Claude 5h", used = 0, period = PeriodType.INTERVAL),
            anthropicEntry("Claude 7d", used = 3, period = PeriodType.WEEKLY),
            anthropicEntry("Claude 7d Fable", used = 0, period = PeriodType.WEEKLY)
        )
        val anthropic = buildHudAccounts(
            entries,
            cardOrder = emptyList(),
            language = AppLanguage.EN,
            now = Instant.parse("2026-12-23T12:00:00Z")
        ).single()
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                    HudAccountBalloonContent(account = anthropic, language = AppLanguage.EN)
                }
            }
        }
        onAllNodesWithText("5h session").assertCountEquals(1)
        onAllNodesWithText("All models").assertCountEquals(1)
        onAllNodesWithText("Fable").assertCountEquals(1)
        onAllNodesWithText("Weekly").assertCountEquals(2)
        val column = onNodeWithTag(HUD_BALLOON_CONTENT_TEST_TAG).getUnclippedBoundsInRoot()
        assertEquals(hudBalloonHeight(anthropic) - HUD_BALLOON_PADDING * 2, column.height)
    }

    /** Conta Anthropic com uma cota; o reinício semanal cai em 2026-12-29 para os limites semanais. */
    private fun anthropicEntry(label: String, used: Int, period: PeriodType): HudQuotaEntry {
        val periodEnd = if (period == PeriodType.WEEKLY) {
            Instant.parse("2026-12-29T13:00:00Z")
        } else {
            Instant.parse("2026-12-23T17:00:00Z")
        }
        val target = UsageTargetKey(ApiSource.ANTHROPIC, "padrao")
        val quota = QuotaInfo(
            label = label,
            used = used.toLong(),
            total = 100L,
            periodEndAt = periodEnd,
            periodType = period,
            unit = UsageUnit.PERCENTAGE
        )
        val stats = ApiUsageStats(
            source = ApiSource.ANTHROPIC,
            targetKey = target,
            apiName = "ANTHROPIC",
            quotas = listOf(quota)
        )
        return HudQuotaEntry(stats, quota, null)
    }

    /** Um anel só não tem posição a apontar: o saldo do DeepSeek fica sem glifo. */
    @Test
    fun `conta de um anel so nao tem glifo`() = runDesktopComposeUiTest {
        setContent {
            AppTheme(isDark = true) {
                Box(modifier = Modifier.width(HUD_BALLOON_WIDTH - HUD_BALLOON_PADDING * 2)) {
                    HudAccountBalloonContent(account = accounts.last(), language = AppLanguage.PT)
                }
            }
        }
        onNodeWithTag(HUD_BALLOON_RING_LEGEND_TAG_PREFIX + 0).assertDoesNotExist()
    }

    private fun close(a: Color, b: Color): Boolean {
        val tolerance = 0.08f
        return kotlin.math.abs(a.red - b.red) < tolerance &&
            kotlin.math.abs(a.green - b.green) < tolerance &&
            kotlin.math.abs(a.blue - b.blue) < tolerance
    }

    // ------------------------------------------------ corpo: horizonte (M1)

    /** Um notch sem contas: nenhum anel se mexendo no quadro, só o corpo. */
    private fun ComposeUiTest.horizonBody(dark: Boolean, motion: AppMotionPolicy = AppMotionPolicy.Static) {
        setContent {
            AppTheme(isDark = dark, motion = motion) {
                Box(modifier = Modifier.size(900.dp, 600.dp)) {
                    HudNotch(
                        accounts = emptyList(),
                        edge = HudEdge.TOP,
                        sizes = hudNotchSizes(emptyList(), HudEdge.TOP, "Nenhuma API", false),
                        fallbackLabel = "Nenhuma API",
                        expanded = false,
                        onHoverChange = {},
                        onDragStart = {},
                        onDragMove = {},
                        onDragEnd = {},
                        onRefreshAccount = {},
                        gearDescription = GEAR
                    )
                }
            }
        }
    }

    /** Ponto do corpo longe do texto e do filete: depois do ombro de 8dp e do filete. */
    private fun PixelMap.bodyPixel(): Color = this[22, height / 2]

    /** A borda de dentro (embaixo, no topo da tela), do lado quente. */
    private fun PixelMap.rimPixel(): Color = this[width * 3 / 4, height - 1]

    @Test
    fun `no tema escuro o corpo e o nucleo escuro e a borda e luz quente`() = runDesktopComposeUiTest {
        horizonBody(dark = true)
        val pixels = onNodeWithTag(HUD_CONTENT_TEST_TAG).captureToImage().toPixelMap()
        val body = pixels.bodyPixel()
        val horizon = AppGargantuaTokens.horizon
        assertTrue(
            kotlin.math.abs(body.red - horizon.red) + kotlin.math.abs(body.green - horizon.green) +
                kotlin.math.abs(body.blue - horizon.blue) < 0.02f,
            "o corpo devia ser o núcleo escuro: $body"
        )
        val rim = pixels.rimPixel()
        assertTrue(rim.red - rim.blue > 0.08f, "a borda devia ser luz quente, não cinza: $rim")
    }

    @Test
    fun `no tema claro o corpo continua a superficie e so a borda ganha o doppler`() = runDesktopComposeUiTest {
        horizonBody(dark = false)
        val pixels = onNodeWithTag(HUD_CONTENT_TEST_TAG).captureToImage().toPixelMap()
        assertTrue(pixels.bodyPixel().luminance() > 0.5f, "o tema claro não pode virar núcleo escuro: ${pixels.bodyPixel()}")
        val rim = pixels.rimPixel()
        assertTrue(rim.red - rim.blue > 0.08f, "a borda devia ter o tom da paleta Gargantua: $rim")
    }

    /**
     * A respiração do anel de fótons é contínua: com a política, dois instantes
     * pintam a borda diferente; sem ela, fica o quadro zero.
     */
    @Test
    fun `a borda respira so com a politica continua`() {
        fun frames(policy: AppMotionPolicy): Pair<PixelMap, PixelMap> {
            lateinit var first: PixelMap
            lateinit var second: PixelMap
            runDesktopComposeUiTest {
                mainClock.autoAdvance = false
                horizonBody(dark = true, motion = policy)
                mainClock.advanceTimeBy(500)
                first = onNodeWithTag(HUD_CONTENT_TEST_TAG).captureToImage().toPixelMap()
                mainClock.advanceTimeBy(AppGargantuaTokens.horizonBreathMillis / 4L)
                second = onNodeWithTag(HUD_CONTENT_TEST_TAG).captureToImage().toPixelMap()
            }
            return first to second
        }

        val (liveA, liveB) = frames(AppMotionPolicy.Live)
        assertTrue(liveA.rimPixel() != liveB.rimPixel(), "com a política contínua a borda devia ter respirado")
        val (staticA, staticB) = frames(AppMotionPolicy.Static)
        assertTrue(!differs(staticA, staticB), "sem a política a borda devia ficar parada")
    }

    private fun differs(a: PixelMap, b: PixelMap): Boolean {
        for (y in 0 until minOf(a.height, b.height)) {
            for (x in 0 until minOf(a.width, b.width)) {
                if (a[x, y] != b[x, y]) return true
            }
        }
        return false
    }

    private val RING_FRAME = "ringFrame"
    /** Folga para o desenho de entrada dos arcos assentar (mola `GENTLE`). */
    private val RING_ENTRANCE_SETTLE_MILLIS = 1_500L

    /** Põe o ponteiro no anel da conta, achado pela frase inteira da semântica dele. */
    // ------------------------------------------------------------ B3 · jato relativístico

    /**
     * O balão abre pelo jato: no começo só o feixe atravessa a caixa (quase nada
     * pintado), e ao fim dos [AppGargantuaTokens.jetOpenMillis] ele está inteiro.
     */
    @Test
    fun `o balao abre desdobrando a partir do feixe`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true) }
        mainClock.autoAdvance = false
        onNodeWithContentDescription(INFORMATA_RING).performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(AppGargantuaTokens.jetOpenMillis * 15L / 100)
        val crossing = paintedPixels(onNodeWithTag(HUD_BALLOON_TEST_TAG).captureToImage().toPixelMap())
        mainClock.advanceTimeBy(AppGargantuaTokens.jetOpenMillis + 100L)
        val open = paintedPixels(onNodeWithTag(HUD_BALLOON_TEST_TAG).captureToImage().toPixelMap())
        assertTrue(open > 0, "o balão aberto não pintou nada")
        assertTrue(crossing * 5 < open, "no começo o balão já estava pintado: $crossing de $open")
    }

    /** Trocar de anel com o balão aberto repete o jato a partir do anel novo. */
    @Test
    fun `trocar de anel repete a abertura pelo feixe`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true) }
        hoverRing(INFORMATA_RING)
        mainClock.advanceTimeBy(AppGargantuaTokens.jetOpenMillis + 100L)
        mainClock.autoAdvance = false
        onNodeWithContentDescription(DEEPSEEK_RING).performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(AppGargantuaTokens.jetOpenMillis * 15L / 100)
        val crossing = paintedPixels(onNodeWithTag(HUD_BALLOON_TEST_TAG).captureToImage().toPixelMap())
        mainClock.advanceTimeBy(AppGargantuaTokens.jetOpenMillis + 100L)
        val open = paintedPixels(onNodeWithTag(HUD_BALLOON_TEST_TAG).captureToImage().toPixelMap())
        onNodeWithText("DeepSeek").assertIsDisplayed()
        assertTrue(crossing * 5 < open, "a troca não repetiu o jato: $crossing de $open")
    }

    /**
     * Com "Reduzir animações" não há quadro intermediário: o balão sai do nada
     * direto para inteiro, sem feixe nem desdobrar.
     */
    @Test
    fun `reduzir animacoes abre o balao inteiro de uma vez`() = runDesktopComposeUiTest {
        setContent { notch(expanded = true, motion = AppMotionPolicy.Reduced) }
        mainClock.autoAdvance = false
        onNodeWithContentDescription(INFORMATA_RING).performMouseInput { moveTo(center) }
        val frames = (1..6).mapNotNull {
            mainClock.advanceTimeByFrame()
            val balloon = onAllNodesWithTag(HUD_BALLOON_TEST_TAG).fetchSemanticsNodes()
            if (balloon.isEmpty()) null else paintedPixels(onNodeWithTag(HUD_BALLOON_TEST_TAG).captureToImage().toPixelMap())
        }
        mainClock.advanceTimeBy(AppGargantuaTokens.jetOpenMillis + 100L)
        val settled = paintedPixels(onNodeWithTag(HUD_BALLOON_TEST_TAG).captureToImage().toPixelMap())
        assertTrue(frames.isNotEmpty(), "o balão não abriu")
        assertEquals(settled, frames.last())
        assertTrue(frames.all { painted -> painted == 0 || painted == settled }, "quadro intermediário: $frames de $settled")
    }

    // ------------------------------------------------------------ D5 · horizonte de eventos

    /** A conta principal com o 7d em [percent]. */
    private fun withWeekly(percent: String): List<HudAccount> {
        val first = accounts.first()
        val quotas = first.quotas.map { quota -> if (quota.shortLabel == "7d") quota.copy(percentText = percent) else quota }
        return listOf(first.copy(quotas = quotas)) + accounts.drop(1)
    }

    /** Dado novo rola pelo horizonte: no meio da troca a linha não é a final, e no fim é. */
    @Test
    fun `percentual novo rola so os digitos que mudaram`() = runDesktopComposeUiTest {
        var list by mutableStateOf(withWeekly("9%"))
        setContent { notch(list = list) }
        waitForIdle()
        mainClock.autoAdvance = false
        list = withWeekly("12%")
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(AppGargantuaTokens.rollMillis / 3L)
        val rolling = onNodeWithText("7d 12%").captureToImage().toPixelMap()
        mainClock.advanceTimeBy(AppGargantuaTokens.rollMillis * 2L)
        val settled = onNodeWithText("7d 12%").captureToImage().toPixelMap()
        assertTrue(differs(rolling, settled), "no meio da troca a linha já estava parada")
        mainClock.advanceTimeBy(AppGargantuaTokens.rollMillis.toLong())
        assertTrue(!differs(settled, onNodeWithText("7d 12%").captureToImage().toPixelMap()), "a linha ainda se mexia depois da troca")
    }

    /** Com "Reduzir animações" o dado novo aparece de uma vez. */
    @Test
    fun `reduzir animacoes troca o percentual sem rolar`() = runDesktopComposeUiTest {
        var list by mutableStateOf(withWeekly("9%"))
        setContent { notch(list = list, motion = AppMotionPolicy.Reduced) }
        waitForIdle()
        mainClock.autoAdvance = false
        list = withWeekly("12%")
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeByFrame()
        val first = onNodeWithText("7d 12%").captureToImage().toPixelMap()
        mainClock.advanceTimeBy(AppGargantuaTokens.rollMillis * 2L)
        assertTrue(!differs(first, onNodeWithText("7d 12%").captureToImage().toPixelMap()), "com animação reduzida o número rolou")
    }

    /**
     * Pixels da caixa do balão que não são o fundo. O canto (0, 0) fica na faixa
     * da cauda do lado do notch, fora do corpo arredondado: é sempre o fundo.
     */
    private fun paintedPixels(pixels: PixelMap): Int {
        val background = pixels[0, 0]
        var count = 0
        for (x in 0 until pixels.width) {
            for (y in 0 until pixels.height) {
                val pixel = pixels[x, y]
                val distance = kotlin.math.abs(pixel.red - background.red) +
                    kotlin.math.abs(pixel.green - background.green) +
                    kotlin.math.abs(pixel.blue - background.blue)
                if (distance > 0.06f) count++
            }
        }
        return count
    }

    private fun ComposeUiTest.hoverRing(description: String) {
        onNodeWithContentDescription(description).performMouseInput { moveTo(center) }
        waitForIdle()
    }

    private fun account(label: String, word: String, tone: AppTone, vararg quotas: HudQuota): HudAccount {
        return HudAccount(
            planLabel = if (label == "INFORMATA2") "Max 20x" else null,
            targetKey = UsageTargetKey(ApiSource.ANTHROPIC, label),
            label = label,
            statusLabel = word,
            tone = tone,
            quotas = quotas.toList(),
            focusIndex = quotas.indices.maxByOrNull { index -> quotas[index].fraction } ?: 0
        )
    }

    /** Rótulo do clique num anel, nos dois idiomas: é o que o leitor de tela anuncia. */
    @Test
    fun `o rotulo de atualizar leva o nome da conta em portugues e em ingles`() {
        val account = accounts.first()
        val pt = hudRefreshAccountLabel(account, AppLanguage.PT)
        val en = hudRefreshAccountLabel(account, AppLanguage.EN)
        assertTrue(pt == "Atualizar INFORMATA2", "PT veio $pt")
        assertTrue(en == "Refresh INFORMATA2", "EN veio $en")
    }

    /** Só Esc fecha o balão do buraco (L295): outra tecla o deixa aberto. */
    @Test
    fun `esc fecha o balao do buraco e outra tecla nao fecha`() = runDesktopComposeUiTest {
        val minimized = accounts.first().copy(minimized = true)
        val visible = accounts[1]
        setContent { notch(expanded = true, edge = HudEdge.TOP, list = listOf(minimized, visible)) }

        onNodeWithTag("hudBlackHole").performClick()
        waitForIdle()
        assertTrue(
            onAllNodesWithText(minimized.label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "a lista do buraco deveria estar aberta antes da tecla"
        )

        onNodeWithTag(HUD_CONTENT_TEST_TAG).performKeyInput {
            keyDown(Key.A)
            keyUp(Key.A)
        }
        waitForIdle()
        assertTrue(
            onAllNodesWithText(minimized.label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "a tecla A nao deveria fechar a lista do buraco"
        )

        onNodeWithTag(HUD_CONTENT_TEST_TAG).performKeyInput {
            keyDown(Key.Escape)
            keyUp(Key.Escape)
        }
        waitForIdle()
        assertTrue(
            onAllNodesWithText(minimized.label, useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
            "Esc deveria fechar a lista do buraco"
        )
    }

    /** Com o balão de app aberto, tecla que não é Esc não o fecha (L295). */
    @Test
    fun `tecla que nao e esc nao fecha o balao de app`() = runDesktopComposeUiTest {
        setContent { notchWithActions() }

        onNodeWithContentDescription(GEAR).performClick()
        waitForIdle()
        onNodeWithTag(HUD_CONTENT_TEST_TAG).performKeyInput {
            keyDown(Key.A)
            keyUp(Key.A)
        }
        waitForIdle()
        onNodeWithTag(HUD_APP_BALLOON_CONTENT_TEST_TAG).assertIsDisplayed()
    }
}

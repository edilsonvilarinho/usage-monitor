package com.usagemonitor.screenshots

import com.usagemonitor.HUD_BALLOON_ACTIONS
import com.usagemonitor.presentation.ui.localized
import com.usagemonitor.presentation.ui.components.CardActionButton
import com.usagemonitor.presentation.ui.components.CardIconActionButton
import com.usagemonitor.presentation.ui.components.RefreshGlyph
import com.usagemonitor.presentation.ui.components.cardActionsFor
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.usagemonitor.HudEdge
import com.usagemonitor.hudNotchSizes
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.AccountCreditUsage
import com.usagemonitor.domain.entity.AppUpdateInfo
import com.usagemonitor.domain.entity.CliSessionRange
import com.usagemonitor.domain.entity.CliUsageBreakdown
import com.usagemonitor.domain.entity.MonthlyBudgetStatus
import com.usagemonitor.domain.entity.UsageAlertSettings
import com.usagemonitor.presentation.ui.CliSessionsContent
import com.usagemonitor.presentation.ui.HistoryScreen
import com.usagemonitor.presentation.ui.AppUpdateBanner
import com.usagemonitor.presentation.ui.HudNotch
import com.usagemonitor.presentation.ui.TeamPresenceContent
import com.usagemonitor.presentation.ui.TeamUsageContent
import com.usagemonitor.presentation.ui.components.AlertSettingsSection
import com.usagemonitor.presentation.ui.components.SettingsDialogContent
import com.usagemonitor.presentation.ui.components.ResponsiveDashboardCardGrid
import com.usagemonitor.presentation.ui.help.HelpCatalog
import com.usagemonitor.presentation.ui.theme.AppSpacing
import com.usagemonitor.presentation.ui.components.AppTone
import com.usagemonitor.presentation.ui.theme.AppThemePreset
import com.usagemonitor.presentation.ui.help.HelpTopic
import com.usagemonitor.presentation.viewmodel.CliExportOutcome
import com.usagemonitor.presentation.viewmodel.CliSessionsUiState
import com.usagemonitor.presentation.viewmodel.DashboardViewModelConfig
import com.usagemonitor.presentation.viewmodel.CliSessionsView
import com.usagemonitor.presentation.viewmodel.AppUpdateUiState
import com.usagemonitor.presentation.viewmodel.TeamPresenceUiState
import com.usagemonitor.presentation.viewmodel.TeamUsageUiState
import kotlin.time.Instant
import java.io.File

/**
 * Gera as demos da janela de ajuda em `src/desktopMain/resources/help/`
 * (issue #184), com o mesmo motor de `img/tour.gif`: composables reais, dados
 * sintéticos de [ScreenshotFixtures] e o ponteiro sintético desenhado por cima.
 *
 * **A cena tem a largura de uma janela real, não a da faixa do modal.** As telas
 * deste app têm orçamento de coluna de ~1000dp — a de presença chega a exigir
 * 1030dp de janela —, e gravá-las estreitas mostraria um layout que o app não
 * tem. Em compensação a faixa do modal é larga (420dp de altura, ~930dp úteis
 * numa janela de 1180), então a demo é exibida perto de 1:1 e o texto continua
 * legível. Reduzir a gravação pela metade tornaria ilegível justamente o rótulo
 * que a demo existe para apontar.
 *
 * Rodar com `gradlew.bat generateHelpMedia`.
 */

private const val WIDTH_DP = 1_000
private const val HEIGHT_DP = 420

fun main(args: Array<String>) {
    val options = parseHelpMediaArgs(args)
    options.outputDir.mkdirs()

    // Um roteiro por tópico, na ordem de leitura da ajuda. `-PhelpMediaTopic=<id>`
    // grava só aqueles, separados por vírgula (`history` continua valendo):
    // acertar a ponta do ponteiro pede várias passadas, e regravar as dezessete a
    // cada uma é desperdício. `--frames --language=en` grava o mesmo roteiro para o
    // tour em vídeo (#505), ver [HelpMediaOptions].
    val recorders: List<Pair<HelpTopic, (HelpMediaOptions) -> Unit>> = listOf(
        HelpTopic.DASHBOARD to ::recordIntegrations,
        HelpTopic.ACCOUNTS to ::recordAccounts,
        HelpTopic.HISTORY to ::recordHistory,
        HelpTopic.SESSION_ANALYSIS to ::recordSessionAnalysis,
        HelpTopic.CLI_SESSIONS to ::recordCliSessions,
        HelpTopic.BREAKDOWN to ::recordBreakdown,
        HelpTopic.COMPARISON to ::recordComparison,
        HelpTopic.BUDGET to ::recordBudget,
        HelpTopic.ALERTS to ::recordAlerts,
        HelpTopic.TELEGRAM_BOT to ::recordTelegramBot,
        HelpTopic.WEB_ACCESS to ::recordWebAccess,
        HelpTopic.EXPORT to ::recordExport,
        HelpTopic.TEAM to ::recordTeam,
        HelpTopic.PRESENCE to ::recordPresence,
        HelpTopic.WINDOW_MODES to ::recordWindowModes,
        HelpTopic.APPEARANCE to ::recordAppearance,
        HelpTopic.UPDATES to ::recordUpdates
    )
    val requested = options.topics
    if (requested != null) {
        val unknown = VideoDemos.unknownTopics(requested, recorders.map { (topic, _) -> HelpCatalog.mediaId(topic) }.toSet())
        require(unknown.isEmpty()) { "Tópico desconhecido: ${unknown.joinToString(", ")}" }
    }
    recorders
        .filter { (topic, _) -> options.topics == null || HelpCatalog.mediaId(topic) in options.topics }
        .forEach { (_, recordTopic) -> recordTopic(options) }
    // Demos só de vídeo (#633): só entram por `--topic` explícito e só no formato de quadros.
    if (requested != null && options.format == HelpMediaFormat.FRAMES) {
        VideoDemos.recorders
            .filter { (id, _) -> id in requested }
            .forEach { (_, recordDemo) -> recordDemo(options) }
    }

    println("Demos geradas em ${options.outputDir.absolutePath}")
}

// --- Roteiros ----------------------------------------------------------------

/** Histórico: resumo antes do gráfico, filtros e ação de relatório PDF. */
private fun recordHistory(options: HelpMediaOptions) {
    val state = DemoState()
    val historyViewModel = fixedHistoryViewModel(issue383HistoryReports().first())

    try {
        record(options, HelpTopic.HISTORY, state) { recorder ->
            recorder.setContent {
                DemoScene(state) {
                    HistoryScreen(
                        viewModel = historyViewModel,
                        language = options.language,
                        onBack = {},
                        focusedSource = ApiSource.ANTHROPIC,
                        showSourceSelector = false
                    )
                }
            }

            recorder.animate(1_000) {}
            recorder.hold(1_300)
            recorder.animate(700) { recorder.scrollMouse(600f, 130f, 0.6f) }
            recorder.hold(1_500)
        }
    } finally {
        historyViewModel.onDestroy()
    }
}

/** Sessões CLI: o cabeçalho da janela e a lista, percorrida de cima a baixo. */
private fun recordCliSessions(options: HelpMediaOptions) {
    val state = DemoState(contentHeight = 520.dp)

    record(options, HelpTopic.CLI_SESSIONS, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                CliSessionsContent(
                    state = sessionsState(),
                    language = options.language,
                    onSelectRange = {},
                    onOpenSession = {},
                    onCloseDetail = {}
                )
            }
        }

        recorder.animate(900) {}
        recorder.hold(1_400)
        recorder.panTo(state, to = 78.dp, durationMillis = 600)
        recorder.hold(1_500)
    }
}

/** Resumo por eixo: os totais da janela e, deslocando, os baldes do eixo. */
private fun recordBreakdown(options: HelpMediaOptions) {
    val state = DemoState(contentHeight = 700.dp)

    record(options, HelpTopic.BREAKDOWN, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                CliSessionsContent(
                    state = sessionsState(
                        view = CliSessionsView.BREAKDOWN,
                        breakdown = ScreenshotFixtures.cliBreakdown
                    ),
                    language = options.language,
                    onSelectRange = {},
                    onOpenSession = {},
                    onCloseDetail = {}
                )
            }
        }

        recorder.animate(900) {}
        recorder.hold(1_400)
        recorder.panTo(state, to = 180.dp, durationMillis = 700)
        recorder.hold(1_500)
    }
}

/**
 * Orçamento mensal: o teto contra o gasto do mês, no resumo por eixo.
 *
 * O painel vive no resumo e não numa tela própria, então a demo mostra onde ele
 * de fato aparece — o passo de ativação é que manda ao campo das Configurações.
 */
private fun recordBudget(options: HelpMediaOptions) {
    val state = DemoState(contentHeight = 700.dp)

    record(options, HelpTopic.BUDGET, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                CliSessionsContent(
                    state = sessionsState(
                        view = CliSessionsView.BREAKDOWN,
                        breakdown = ScreenshotFixtures.cliBreakdown,
                        budget = ScreenshotFixtures.monthlyBudget,
                        accountCredits = ScreenshotFixtures.accountCredits
                    ),
                    language = options.language,
                    onSelectRange = {},
                    onOpenSession = {},
                    onCloseDetail = {}
                )
            }
        }

        recorder.animate(900) {}
        recorder.hold(1_200)
        // O painel do orçamento fica abaixo dos baldes do eixo: com 120dp de
        // deslocamento o quadro final parava no cabeçalho dele.
        recorder.panTo(state, to = 300.dp, durationMillis = 700)
        recorder.hold(1_800)
    }
}

/**
 * Alertas: a seção das Configurações, com um interruptor sendo ligado.
 *
 * É a única demo em que o clique muda o próprio controle apontado — nas demais o
 * ponteiro aciona e a tela reage em outro lugar.
 */
private fun recordAlerts(options: HelpMediaOptions) {
    val state = DemoState(contentHeight = 620.dp)
    var settings by mutableStateOf(
        UsageAlertSettings.DEFAULT.copy(stalledSessionAlertsEnabled = false)
    )

    record(options, HelpTopic.ALERTS, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                Box(modifier = Modifier.fillMaxSize().padding(AppSpacing.lg)) {
                    AlertSettingsSection(
                        settings = settings,
                        language = options.language,
                        onSettingsChange = {},
                        budgetText = "150.00"
                    )
                }
            }
        }

        recorder.animate(700) {}
        recorder.hold(1_300)
        recorder.moveCursor(state.cursor, x = 950.dp, y = 194.dp, durationMillis = 600)
        recorder.click(state.cursor) {
            settings = settings.copy(stalledSessionAlertsEnabled = true)
        }
        recorder.animate(500) {}
        recorder.hold(1_600)
    }
}

/**
 * Exportação: os três botões da barra e o retorno da gravação.
 *
 * O clique tem de produzir reação visível — na vida real ele abre o diálogo de
 * arquivo, que não existe numa cena offscreen. O que a demo mostra é o estado
 * seguinte, que é o que a tela realmente exibe quando a gravação termina.
 */
private fun recordExport(options: HelpMediaOptions) {
    val state = DemoState(contentHeight = 460.dp)
    var outcome by mutableStateOf<CliExportOutcome?>(null)

    record(options, HelpTopic.EXPORT, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                CliSessionsContent(
                    state = sessionsState(exportOutcome = outcome),
                    language = options.language,
                    onSelectRange = {},
                    onOpenSession = {},
                    onCloseDetail = {}
                )
            }
        }

        recorder.animate(800) {}
        recorder.hold(1_100)
        recorder.moveCursor(state.cursor, x = 946.dp, y = 44.dp, durationMillis = 600)
        recorder.click(state.cursor) {
            outcome = CliExportOutcome.Saved("~/Documentos/usage-monitor-sessoes.pdf")
        }
        recorder.animate(400) {}
        recorder.hold(1_800)
    }
}

/** Visão de time: o consumo por integrante, com um deles expandido. */
private fun recordTeam(options: HelpMediaOptions) {
    val state = DemoState(contentHeight = 560.dp)
    var expanded by mutableStateOf(emptySet<String>())

    record(options, HelpTopic.TEAM, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                TeamUsageContent(
                    state = TeamUsageUiState.Success(
                        members = ScreenshotFixtures.teamMembers,
                        range = CliSessionRange.LAST_5H,
                        rangeEndsAt = ScreenshotFixtures.NOW.plusSeconds(2 * 3_600L),
                        rangeAnchored = true,
                        accountLabel = "dev@example.com — Example Org",
                        lastChangedAt = ScreenshotFixtures.NOW,
                        expandedMemberKeys = expanded
                    ),
                    language = options.language,
                    onSelectRange = {},
                    onToggleMember = {}
                )
            }
        }

        recorder.animate(800) {}
        recorder.hold(1_200)
        recorder.moveCursor(state.cursor, x = 300.dp, y = 262.dp, durationMillis = 500)
        recorder.click(state.cursor) {
            expanded = setOf(ScreenshotFixtures.LOCAL_DEVICE_ID)
        }
        recorder.animate(500) {}
        recorder.hold(1_700)
    }
}

/**
 * Presença: quem está online e quem está trabalhando agora, e o filtro que
 * deixa só quem está conectado.
 *
 * A primeira versão era a lista parada por cinco segundos — os onze quadros
 * saíram idênticos, e `HelpMediaResourcesTest` reprovou: imagem parada vendida
 * como demo. O filtro é o movimento que a tela de fato tem.
 */
private fun recordPresence(options: HelpMediaOptions) {
    val state = DemoState(contentHeight = 430.dp)
    var onlyOnline by mutableStateOf(false)

    record(options, HelpTopic.PRESENCE, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                TeamPresenceContent(
                    state = TeamPresenceUiState.Success(
                        entries = ScreenshotFixtures.teamPresence,
                        accountLabel = "dev@example.com — Example Org",
                        lastChangedAt = ScreenshotFixtures.NOW,
                        onlyOnline = onlyOnline
                    ),
                    language = options.language,
                    localDeviceId = ScreenshotFixtures.LOCAL_DEVICE_ID,
                    canManage = true
                )
            }
        }

        recorder.animate(800) {}
        recorder.hold(1_600)
        recorder.moveCursor(state.cursor, x = 420.dp, y = 30.dp, durationMillis = 600)
        recorder.click(state.cursor) { onlyOnline = true }
        recorder.animate(400) {}
        recorder.hold(1_800)
    }
}

/**
 * Barra HUD: o notch aberto no balão da primeira conta, sozinho no quadro.
 *
 * Mostrava antes a janela padrão e depois a HUD, com fade; a janela padrão saiu
 * do app, e o vazio em volta do notch é o assunto — é a área de tela que ele deixa.
 */
private fun recordWindowModes(options: HelpMediaOptions) {
    val state = DemoState()

    record(options, HelpTopic.WINDOW_MODES, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // O notch aberto, como ele fica com o ponteiro no primeiro
                    // anel: o balão daquela conta. Os tamanhos são os da
                    // geometria, a mesma que dimensiona a janela no app.
                    HudNotch(
                        accounts = ScreenshotFixtures.hudAccountsIn(options.language),
                        edge = HudEdge.TOP,
                        sizes = HUD_DEMO_SIZES,
                        fallbackLabel = "Carregando",
                        expanded = true,
                        language = options.language,
                        initialBalloonIndex = 0,
                        // Os botões do card da conta, pela mesma regra do card
                        // (conta do time marcada, como na captura do dashboard).
                        accountActions = { account ->
                            cardActionsFor(account.targetKey, setOf("padrao")).forEach { action ->
                                CardActionButton(action, options.language, HUD_BALLOON_ACTIONS, 16.dp, onClick = {})
                            }
                            CardIconActionButton(label = localized(options.language, "Atualizar", "Refresh"), onClick = {}, buttonSize = HUD_BALLOON_ACTIONS) { tint ->
                                RefreshGlyph(refreshing = false, tint = tint, size = 16.dp)
                            }
                        }
                    )
                }
            }
        }

        recorder.animate(700) {}
        recorder.hold(3_000)
    }
}

/** Aparência: tema, idioma e escala, na aba Geral das Configurações. */
private fun recordAppearance(options: HelpMediaOptions) {
    val state = DemoState(contentHeight = 700.dp)
    var theme by mutableStateOf(AppThemePreset.OBSIDIANA_DARK)

    record(options, HelpTopic.APPEARANCE, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                SettingsDialogContent(
                    currentTheme = theme,
                    currentLanguage = options.language,
                    enabledApis = ScreenshotFixtures.enabledApis,
                    autoStartEnabled = true,
                    windowOpacityPercent = 92,
                    onThemeChange = {},
                    onLanguageChange = {},
                    onAutoStartChange = {},
                    onApiToggle = { _, _ -> },
                    anthropicProfiles = ScreenshotFixtures.anthropicProfiles
                )
            }
        }

        recorder.animate(800) {}
        recorder.hold(1_400)
        recorder.moveCursor(state.cursor, x = 770.dp, y = 254.dp, durationMillis = 600)
        recorder.click(state.cursor) { theme = AppThemePreset.GELO_LIGHT }
        recorder.animate(400) {}
        recorder.hold(1_800)
    }
}

/**
 * Atualização automática: a faixa do dashboard nos três estados que importam.
 *
 * A faixa, e não o interruptor das Configurações: o interruptor é o passo de
 * ativação, que o texto do tópico já descreve, e o que se quer mostrar é o que
 * acontece depois de ligá-lo.
 */
private fun recordUpdates(options: HelpMediaOptions) {
    val state = DemoState()
    var update by mutableStateOf<AppUpdateUiState>(
        AppUpdateUiState.Downloading(DEMO_UPDATE, percent = 42)
    )

    record(options, HelpTopic.UPDATES, state) { recorder ->
        recorder.setContent {
            DemoScene(state) {
                Column(modifier = Modifier.fillMaxSize().padding(AppSpacing.lg)) {
                    AppUpdateBanner(
                        state = update,
                        language = options.language,
                        onOpenRelease = {},
                        onRestartAndUpdate = {}
                    )
                    // `weight` e não `fillMaxSize`: dentro da coluna, um filho
                    // que pede a altura toda mede a partir do topo dela e
                    // transborda por cima da faixa — foi o que o quadro gerado
                    // mostrou, com o texto da faixa impresso sobre os cards.
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = AppSpacing.md)
                    ) {
                        DemoDashboardBackdrop(options.language, padding = 0.dp)
                    }
                }
            }
        }

        recorder.animate(600) {}
        recorder.hold(1_500)
        update = AppUpdateUiState.Downloading(DEMO_UPDATE, percent = 88)
        recorder.animate(300) {}
        recorder.hold(1_200)
        update = AppUpdateUiState.Downloaded(DEMO_UPDATE)
        recorder.animate(300) {}
        recorder.hold(2_000)
    }
}

/**
 * A grade de cards por trás das duas faixas que flutuam sobre ela.
 *
 * A barra HUD e a faixa de atualização aparecem **sobre** o dashboard, e
 * gravá-las num fundo vazio deixava 90% do quadro preto — o espectador não teria
 * como saber do que elas são vizinhas.
 */
@Composable
private fun DemoDashboardBackdrop(language: AppLanguage, padding: Dp = AppSpacing.lg) {
    // Coluna rolável, como no dashboard de verdade — e não uma caixa qualquer.
    // A grade é um `Layout` próprio que devolve a altura do conteúdo inteiro:
    // fora de um contêiner rolável ela transborda a caixa, é ancorada pelo
    // centro e o quadro começa no meio de um card. Foi o que os primeiros
    // quadros gerados mostraram.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .verticalScroll(rememberScrollState())
            .padding(padding)
    ) {
        ResponsiveDashboardCardGrid(
            items = ScreenshotFixtures.dashboardStats,
            refreshingTargets = emptySet(),
            minimizedCards = emptySet(),
            riskSummaries = ScreenshotFixtures.dashboardRiskSummaries,
            language = language,
            onRefreshCard = {},
            onMoveCardToIndex = { _, _ -> },
            onToggleCardMinimized = {},
            onOpenHistoryCard = { _, _ -> },
            teamEnabledProfileIds = setOf("default"),
            now = ScreenshotFixtures.NOW,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private val DEMO_UPDATE = AppUpdateInfo(
    version = "38.2.0",
    releasePageUrl = "https://github.com/edilsonvilarinho/usage-monitor/releases/tag/v38.2.0"
)

/** A demo é medida pela **mesma** geometria que dimensiona a janela no app. */
private val HUD_DEMO_SIZES = hudNotchSizes(
    accounts = ScreenshotFixtures.hudAccounts,
    edge = HudEdge.TOP,
    fallbackLabel = "Carregando",
    hasUpdateIndicator = false
)



// --- Máquina de gravação -----------------------------------------------------

/**
 * Estado comum a todos os roteiros: ponteiro e deslocamento.
 *
 * [contentHeight] pode passar da altura da cena. Medir alto e deslocar com
 * [panTo] é determinístico; rolar por evento de ponteiro dependeria do
 * multiplicador de scroll da plataforma e do container certo estar sob o cursor.
 */
internal class DemoState(contentHeight: Dp = HEIGHT_DP.dp) {

    val cursor = CursorTrack()

    val contentHeight: Dp = contentHeight

    var pan by mutableStateOf(0.dp)
}

/**
 * A cena de um roteiro: o conteúdo deslocável e o ponteiro por cima.
 *
 * O ponteiro **precisa** estar aqui: as demos não clicam de verdade, mudam
 * estado, e sem ele o espectador vê a tela reagir sozinha. Foi o que aconteceu
 * na primeira passada — a demo do dashboard trocava para "atualizando" sem nada
 * indicar o que tinha sido acionado.
 */
@Composable
internal fun DemoScene(state: DemoState, content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        PannedViewport(contentHeight = state.contentHeight, pan = state.pan, content = content)
        TourCursorOverlay(state.cursor.pose)
    }
}

internal fun SceneRecorder.panTo(state: DemoState, to: Dp, durationMillis: Long) {
    panValue(from = state.pan, to = to, durationMillis = durationMillis) { value -> state.pan = value }
}

/**
 * Grava um roteiro e escreve `<mediaId>.gif`.
 *
 * O nome do arquivo sai de [HelpCatalog], nunca de um literal aqui: é o catálogo
 * que a janela consulta para achar o recurso, e um nome digitado duas vezes
 * eventualmente divergiria — a demo simplesmente sumiria da tela, sem erro.
 */
internal fun record(
    options: HelpMediaOptions,
    topic: HelpTopic,
    state: DemoState,
    script: (SceneRecorder) -> Unit
) = recordMedia(options, HelpCatalog.mediaId(topic), state, script)

/** Grava um roteiro sob [mediaId]; as demos só de vídeo (#633) passam o id e a cena que quiserem. */
internal fun recordMedia(
    options: HelpMediaOptions,
    mediaId: String,
    state: DemoState,
    script: (SceneRecorder) -> Unit,
    sceneWidthDp: Int = WIDTH_DP,
    sceneHeightDp: Int = HEIGHT_DP,
    videoScale: Int = SceneRecorder.SCALE,
    /** Só vale nos quadros PNG do vídeo: o GIF não tem alfa e segue com o fundo do tema. */
    transparent: Boolean = false
) {
    // O vídeo guarda o quadro na escala pedida; o GIF da ajuda continua em 2× reduzido à metade.
    val frames = options.format == HelpMediaFormat.FRAMES
    val recorder = SceneRecorder(
        widthDp = sceneWidthDp, heightDp = sceneHeightDp, downsample = !frames,
        scale = if (frames) videoScale else SceneRecorder.SCALE,
        transparent = frames && transparent, sixtyFps = frames,
        // Vídeo grava cada quadro direto no disco: a 60 fps e 4× a demo não cabe na memória.
        sequenceDir = if (frames) options.framesDir(mediaId) else null
    )
    try {
        state.cursor.pose = state.cursor.pose.copy(visible = false)
        script(recorder)

        if (frames) {
            recorder.finish()
            val seconds = recorder.elapsedMillis / 1_000.0
            println("  ${options.framesDir(mediaId)} (${recorder.frameCount} quadros, %.1fs)".format(seconds))
        } else {
            val seconds = recorder.frames.sumOf { frame -> frame.delayMillis } / 1_000.0
            val file = File(options.outputDir, "$mediaId.gif")
            GifEncoder.write(file, recorder.frames)
            println(
                "  ${file.name} (${WIDTH_DP}x$HEIGHT_DP, ${recorder.frames.size} quadros, %.1fs, %.0f KB)"
                    .format(seconds, file.length() / 1_024.0)
            )
        }
    } finally {
        recorder.close()
    }
}

// --- Estados sintéticos ------------------------------------------------------

internal fun sessionsState(
    view: CliSessionsView = CliSessionsView.SESSIONS,
    breakdown: CliUsageBreakdown? = null,
    budget: MonthlyBudgetStatus? = null,
    accountCredits: AccountCreditUsage? = null,
    exportOutcome: CliExportOutcome? = null
) = CliSessionsUiState.Success(
    sessions = ScreenshotFixtures.cliSessions,
    view = view,
    breakdown = breakdown,
    budget = budget,
    accountCredits = accountCredits,
    exportOutcome = exportOutcome,
    range = CliSessionRange.LAST_5H,
    rangeEndsAt = ScreenshotFixtures.NOW.plusSeconds(2 * 3_600L),
    rangeAnchored = true,
    profileLabel = "Padrão",
    lastChangedAt = ScreenshotFixtures.NOW
)

private fun Instant.plusSeconds(seconds: Long): Instant =
    Instant.fromEpochMilliseconds(toEpochMilliseconds() + seconds * 1_000L)

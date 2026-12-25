package com.usagemonitor.screenshots


import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.DeepSeekBalanceCurrency
import com.usagemonitor.presentation.ui.components.SettingsTab
import com.usagemonitor.domain.entity.ApiUsageHistoryReport
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.CliSessionRange
import com.usagemonitor.domain.entity.HistoryRange
import com.usagemonitor.domain.entity.UsageAccountContext
import com.usagemonitor.domain.entity.UsageAccountKey
import com.usagemonitor.domain.repository.UsageHistoryRepository
import com.usagemonitor.domain.usecase.ComputeCliSessionAnalyticsUseCase
import com.usagemonitor.domain.usecase.CliSessionDetailResult
import com.usagemonitor.domain.usecase.GetUsageHistoryUseCase
import com.usagemonitor.presentation.AnalysisFixture
import com.usagemonitor.presentation.ui.AnalysisContent
import com.usagemonitor.presentation.ui.CliSessionsContent
import com.usagemonitor.presentation.ui.HistoryScreen
import com.usagemonitor.presentation.ui.TeamPresenceContent
import com.usagemonitor.presentation.ui.TeamUsageContent
import com.usagemonitor.presentation.ui.components.FooterBar
import com.usagemonitor.presentation.ui.components.ResponsiveDashboardCardGrid
import com.usagemonitor.presentation.ui.components.SettingsDialogContent
import com.usagemonitor.presentation.ui.components.TeamIntegrationSection
import com.usagemonitor.presentation.ui.components.ThemePresetPicker
import com.usagemonitor.presentation.ui.theme.AppSpacing
import com.usagemonitor.presentation.ui.theme.AppTheme
import com.usagemonitor.presentation.viewmodel.CliSessionDetailUiState
import com.usagemonitor.presentation.viewmodel.AnalysisUiState
import com.usagemonitor.presentation.viewmodel.CliSessionsUiState
import com.usagemonitor.presentation.viewmodel.DashboardViewModelConfig
import com.usagemonitor.presentation.viewmodel.HistoryUiState
import com.usagemonitor.presentation.viewmodel.HistoryViewModel
import com.usagemonitor.presentation.viewmodel.TeamPresenceUiState
import com.usagemonitor.presentation.viewmodel.TeamUsageUiState
import com.usagemonitor.presentation.viewmodel.TeamUsageView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.time.Instant
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.usagemonitor.HUD_BALLOON_ACTIONS
import com.usagemonitor.HudEdge
import com.usagemonitor.hudNotchSizes
import com.usagemonitor.presentation.ui.HudNotch
import com.usagemonitor.presentation.ui.components.CardActionButton
import com.usagemonitor.presentation.ui.components.CardIconActionButton
import com.usagemonitor.presentation.ui.components.RefreshGlyph
import com.usagemonitor.presentation.ui.components.cardActionsFor
import kotlin.time.Duration.Companion.seconds
import com.usagemonitor.presentation.ui.theme.AppThemePreset

/**
 * Gera as capturas de tela do README a partir dos composables reais, com os
 * dados sintéticos de [ScreenshotFixtures].
 *
 * A alternativa — fotografar a app rodando — colocaria e-mail, organização e
 * caminho de projeto reais em imagem publicada num repositório público. Aqui não
 * há o que censurar: o dado nunca existe.
 *
 * Rodar com `gradlew.bat generateScreenshots`.
 */

/** Fator de supersampling: 2 deixa o texto legível no README em telas HiDPI. */
private const val SCALE = 2

/**
 * Aquecimento antes do frame publicado.
 *
 * `ApiUsageCard` só aparece depois de `delay(index * AppMotion.stagger)` seguido de
 * `AnimatedVisibility`, e são dois relógios diferentes: o `delay` roda em
 * `Dispatchers.Unconfined`, que espera **tempo real**, enquanto a animação
 * consome o `nanoTime` passado a `render`. Avançar só um dos dois deixa a cena
 * em branco — foi o que aconteceu na primeira versão deste gerador.
 *
 * Por isso o laço dorme de verdade entre frames e ainda adianta o relógio da
 * cena. Um segundo real cobre com folga o maior `delay` da grade (180ms com o
 * stagger de 60), e dois segundos de tempo de cena encerram qualquer fade de
 * entrada. Encurtar a duração do motion é seguro aqui; **alongar** o stagger
 * acima de um segundo de acumulado exige subir [WARMUP_FRAMES].
 */
private const val WARMUP_FRAMES = 20
private const val WARMUP_SLEEP_MILLIS = 50L
private const val FRAME_STEP_NANOS = 100_000_000L

fun main(args: Array<String>) {
    val outputDir = File(args.firstOrNull() ?: "img")
    outputDir.mkdirs()

    val generator = ScreenshotGenerator(outputDir)
    if ("--history-regression" in args) {
        generator.historyRegression()
        return
    }
    if ("--history-baseline" in args) {
        generator.historyBaseline()
        println("Base visual do histórico gerada em ${outputDir.absolutePath}")
        return
    }
    if ("--observed" in args) {
        generator.observedHud()
        println("Capturas de atividade observada geradas em ${outputDir.absolutePath}")
        return
    }

    generator.dashboard()
    generator.hud()
    generator.hudRest()
    generator.newIntegrations()
    generator.history()
    generator.analysis()
    generator.settings()
    generator.settingsAppearanceWindow()
    generator.settingsApis()
    generator.themePresets()
    generator.settingsTeam()
    generator.cliSessions()
    generator.cliBreakdown()
    generator.cliSessionDetail()
    generator.codexSessionDetail()
    generator.teamUsage()
    generator.teamTrend()
    generator.presence(isDark = true)
    generator.presence(isDark = false)
    generator.presenceAccounts()
    recordHudGif(outputDir)

    println("Capturas geradas em ${outputDir.absolutePath}")
}

private class ScreenshotGenerator(private val outputDir: File) {

    @OptIn(ExperimentalComposeUiApi::class)
    fun capture(
        name: String,
        widthDp: Int,
        heightDp: Int,
        /** O tema claro tem paleta de acentos própria; capturá-lo é como se confere. */
        isDark: Boolean = true,
        uiScalePercent: Int = 100,
        content: @Composable () -> Unit
    ) {
        val scene = ImageComposeScene(
            width = widthDp * SCALE,
            height = heightDp * SCALE,
            density = Density(SCALE.toFloat())
        )

        try {
            scene.setContent {
                AppTheme(isDark = isDark, uiScalePercent = uiScalePercent) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        content()
                    }
                }
            }

            // A primeira passada dispara os efeitos; o laço deixa o tempo real e
            // o da cena avançarem juntos até tudo estar assentado.
            scene.render(0L)
            var sceneNanos = 0L
            repeat(WARMUP_FRAMES) {
                Thread.sleep(WARMUP_SLEEP_MILLIS)
                sceneNanos += FRAME_STEP_NANOS
                scene.render(sceneNanos)
            }

            val image = scene.render(sceneNanos + FRAME_STEP_NANOS)
            val data = image.encodeToData(EncodedImageFormat.PNG)
                ?: error("Falha ao codificar $name em PNG.")

            val file = File(outputDir, "$name.png")
            file.writeBytes(data.bytes)
            println("  ${file.name} (${widthDp * SCALE}x${heightDp * SCALE})")
        } finally {
            scene.close()
        }
    }

    fun dashboard() = capture("dashboard", widthDp = 1_040, heightDp = 690) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                ResponsiveDashboardCardGrid(
                    items = ScreenshotFixtures.dashboardStats,
                    refreshingTargets = emptySet(),
                    minimizedCards = emptySet(),
                    riskSummaries = ScreenshotFixtures.dashboardRiskSummaries,
                    language = AppLanguage.PT,
                    onRefreshCard = {},
                    onMoveCardToIndex = { _, _ -> },
                    onToggleCardMinimized = {},
                    onOpenHistoryCard = { _, _ -> },
                    teamEnabledProfileIds = setOf("default"),
                    // A segunda conta Claude na cor dela (#275).
                    accountColors = ScreenshotFixtures.accountColors,
                    accountEmojis = ScreenshotFixtures.accountEmojis,
                    now = ScreenshotFixtures.NOW,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            FooterBar(
                appVersion = APP_VERSION,
                language = AppLanguage.PT,
                nextRefreshAt = ScreenshotFixtures.NOW.plusSeconds(437),
                onRefresh = {},
                onOpenSettings = {},
                nowProvider = { ScreenshotFixtures.NOW },
                // O contador só precisa do valor inicial; o laço de um segundo
                // por tique só produziria frames diferentes a cada execução.
                countdownUpdatesEnabled = false
            )
        }
    }

    /**
     * A barra HUD aberta sobre o primeiro anel, para o topo do README (#276): o
     * notch colado na borda de cima e o balão da conta, com a semanal por fora
     * (#278), a seção de sessões (#265) e a segunda conta na cor dela (#275).
     */
    fun hud() = capture("hud", widthDp = HUD_SHOT_WIDTH_DP, heightDp = HUD_SHOT_OPEN_HEIGHT_DP) {
        HudShot(expanded = true, balloonIndex = 0)
    }

    /** O notch parado: é o que fica na tela o dia inteiro. */
    fun hudRest() = capture("hud-rest", widthDp = HUD_SHOT_WIDTH_DP, heightDp = HUD_SHOT_REST_HEIGHT_DP) {
        HudShot(expanded = false, balloonIndex = 0)
    }

    /** Fixtures locais, sem credenciais nem dados de contas reais (issue #377). */
    fun observedHud() {
        for (source in listOf(com.usagemonitor.domain.entity.ApiSource.OPENCODE, com.usagemonitor.domain.entity.ApiSource.KILO, com.usagemonitor.domain.entity.ApiSource.GEMINI)) {
            val account = observedHudFixture(source)
            for (dark in listOf(true, false)) {
                for (edge in listOf(HudEdge.TOP, HudEdge.RIGHT)) {
                    for (compact in listOf(false, true)) {
                        capture("hud-observed-${source.name.lowercase()}-${if (dark) "dark" else "light"}-${edge.name.lowercase()}-${if (compact) "compact" else "full"}",
                            widthDp = 800, heightDp = 500, isDark = dark) {
                            val sizes = hudNotchSizes(listOf(account), edge, "Carregando", false,
                                maxAlong = if (compact) 1.dp else androidx.compose.ui.unit.Dp.Infinity, maxWindowHeight = 500.dp)
                            HudNotch(listOf(account), edge, sizes, "Carregando", expanded = true,
                                initialBalloonIndex = 0, modifier = Modifier.fillMaxSize(), accountActions = {
                                    CardActionButton(com.usagemonitor.presentation.ui.components.CardAction.HISTORY,
                                        AppLanguage.PT, HUD_BALLOON_ACTIONS, 16.dp, onClick = {})
                                })
                        }
                    }
                }
            }
        }
    }

    fun newIntegrations() = capture("new-integrations", widthDp = 1_040, heightDp = 570) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            ResponsiveDashboardCardGrid(
                items = ScreenshotFixtures.newIntegrationStats,
                refreshingTargets = emptySet(),
                minimizedCards = emptySet(),
                riskSummaries = emptyMap(),
                language = AppLanguage.PT,
                onRefreshCard = {},
                onMoveCardToIndex = { _, _ -> },
                onToggleCardMinimized = {},
                onOpenHistoryCard = { _, _ -> },
                teamEnabledProfileIds = emptySet(),
                now = ScreenshotFixtures.NOW,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    fun history() = capture("history", widthDp = 880, heightDp = 840) {
        HistoryScreen(
            viewModel = fixedHistoryViewModel(),
            language = AppLanguage.PT,
            onBack = {},
            focusedSource = ApiSource.ANTHROPIC
        )
    }

    /** A janela "Análise" com a leitura sintética da sessão, nos dois temas (#733). */
    fun analysis() {
        for (isDark in listOf(true, false)) {
            val name = if (isDark) "analysis-dark" else "analysis-light"
            capture(name, widthDp = 1_100, heightDp = 900, isDark = isDark) {
                AnalysisContent(
                    state = AnalysisUiState.Success(AnalysisFixture.analysis),
                    accountLabel = "Anthropic · Padrão",
                    language = AppLanguage.PT,
                    onExportPdf = {}
                )
            }
        }
    }

    fun historyBaseline() {
        for (report in issue383HistoryReports()) {
            for (isDark in listOf(true, false)) {
                for ((width, scale) in listOf(320 to 100, 680 to 100, 1030 to 100, 320 to 125, 1030 to 125)) {
                    val viewModel = fixedHistoryViewModel(report)
                    try {
                        val theme = if (isDark) "dark" else "light"
                        val suffix = if (scale == 100) "" else "-scale$scale"
                        capture("history-${report.source.name.lowercase()}-$theme-$width$suffix", width, 840, isDark, scale) {
                            HistoryScreen(
                                viewModel = viewModel,
                                language = AppLanguage.PT,
                                onBack = {},
                                focusedSource = report.source,
                                showSourceSelector = false
                            )
                        }
                    } finally {
                        viewModel.onDestroy()
                    }
                }
            }
        }
        generateIssue383Reports(outputDir)
    }

    fun historyRegression() {
        val base = issue383HistoryReports().first()
        for (source in listOf(ApiSource.ANTHROPIC, ApiSource.CODEX)) {
            val accounts = issue383LongHistoryAccounts(source)
            val report = base.copy(source = source, accountContext = accounts.first(),
                series = base.series.map { it.copy(quotaLabel = if (source == ApiSource.CODEX) it.quotaLabel.replace("Claude", "Codex") else it.quotaLabel) })
            for (dark in listOf(true, false)) {
                for ((width, height, scale) in listOf(Triple(1030, 560, 100), Triple(860, 600, 100),
                    Triple(1030, 640, 125), Triple(320, 560, 100), Triple(320, 700, 125))) {
                    val vm = fixedHistoryViewModel(report, accounts)
                    try {
                        capture("history-regression-${source.name.lowercase()}-${if (dark) "dark" else "light"}-$width-$height-$scale", width, height, dark, scale) {
                            HistoryScreen(vm, AppLanguage.PT, {}, focusedSource = source, showSourceSelector = false)
                        }
                    } finally { vm.onDestroy() }
                }
            }
        }
        for (dark in listOf(true, false)) {
            for (scale in listOf(100, 125)) {
                capture("history-windows-${if (dark) "dark" else "light"}-$scale", 1030, 640, dark, scale) {
                    com.usagemonitor.presentation.ui.HistoryWindowAnalysisPanel(issue383ManyWindowsSeries(),
                        com.usagemonitor.presentation.ui.theme.AppAccents.current.anthropic, AppLanguage.PT)
                }
            }
        }
    }

    // O diálogo é dividido em abas e a grade de temas é rolável, então a captura
    // usa a mesma moldura de 820 x 720 dp da janela real.
    fun settings() = capture("settings", widthDp = 820, heightDp = 720) {
        SettingsDialogContent(
            currentTheme = AppThemePreset.OBSIDIANA_DARK,
            currentLanguage = AppLanguage.PT,
            hudFullScreenSupported = true,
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

    // Painel Janela inteiro da aba Aparência, com o controle Em tela cheia.
    fun settingsAppearanceWindow() = capture("settings-appearance-window", widthDp = 820, heightDp = 1300) {
        SettingsDialogContent(
            currentTheme = AppThemePreset.OBSIDIANA_DARK,
            currentLanguage = AppLanguage.PT,
            hudFullScreenSupported = true,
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

    // Aba APIs com DeepSeek ligado e a legenda da moeda do saldo (issue #740).
    fun settingsApis() = capture("settings-apis", widthDp = 820, heightDp = 720) {
        SettingsDialogContent(
            currentTheme = AppThemePreset.OBSIDIANA_DARK,
            currentLanguage = AppLanguage.PT,
            enabledApis = ScreenshotFixtures.enabledApis,
            autoStartEnabled = true,
            windowOpacityPercent = 92,
            onThemeChange = {},
            onLanguageChange = {},
            onAutoStartChange = {},
            onApiToggle = { _, _ -> },
            anthropicProfiles = ScreenshotFixtures.anthropicProfiles,
            initialTab = SettingsTab.APIS,
            deepSeekBalanceCurrency = DeepSeekBalanceCurrency.CNY,
            deepSeekShownCurrency = "CNY"
        )
    }

    fun themePresets() = capture("theme-presets", widthDp = 760, heightDp = 560) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.lg)
        ) {
            ThemePresetPicker(
                selected = AppThemePreset.OBSIDIANA_DARK,
                language = AppLanguage.PT,
                onSelect = {},
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    /**
     * A seção de time isolada, e não o diálogo inteiro.
     *
     * `SettingsDialogContent` rola internamente e a cena nasce no topo: pedir o
     * diálogo aqui devolveria de novo a captura de [settings], com a seção de
     * time fora do quadro.
     */
    fun settingsTeam() = capture("settings-team", widthDp = 620, heightDp = 680) {
        // Sem envoltório: a seção ja monta o próprio painel com borda, e o
        // `Surface` com alpha que existia aqui era um quinto degrau de
        // superfície — inventado pela captura, ausente do app.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(AppSpacing.lg)
        ) {
            run {
                TeamIntegrationSection(
                    settings = ScreenshotFixtures.teamSettings,
                    language = AppLanguage.PT,
                    profiles = ScreenshotFixtures.anthropicProfiles,
                    connection = ScreenshotFixtures.teamConnection,
                    onEnabledChange = {},
                    onServerUrlChange = {},
                    onAliasChange = {},
                    onProfileParticipationChange = { _, _ -> },
                    onTestConnection = {},
                    modifier = Modifier
                )
            }
        }
    }

    fun cliSessions() = capture("cli-sessions", widthDp = 1_060, heightDp = 440) {
        CliSessionsContent(
            state = CliSessionsUiState.Success(
                sessions = ScreenshotFixtures.cliSessions,
                range = CliSessionRange.LAST_5H,
                rangeEndsAt = ScreenshotFixtures.NOW.plusSeconds(2 * 3_600L),
                rangeAnchored = true,
                profileLabel = "Padrão",
                lastChangedAt = ScreenshotFixtures.NOW
            ),
            language = AppLanguage.PT,
            onSelectRange = {},
            onOpenSession = {},
            onCloseDetail = {}
        )
    }

    fun cliBreakdown() = capture("cli-breakdown", widthDp = 960, heightDp = 760) {
        CliSessionsContent(
            state = CliSessionsUiState.Success(
                sessions = ScreenshotFixtures.cliSessions,
                view = com.usagemonitor.presentation.viewmodel.CliSessionsView.BREAKDOWN,
                breakdown = ScreenshotFixtures.cliBreakdown,
                range = CliSessionRange.LAST_5H,
                rangeEndsAt = ScreenshotFixtures.NOW.plusSeconds(2 * 3_600L),
                rangeAnchored = true,
                profileLabel = "Padrão",
                lastChangedAt = ScreenshotFixtures.NOW
            ),
            language = AppLanguage.PT,
            onSelectRange = {},
            onOpenSession = {},
            onCloseDetail = {}
        )
    }

    fun cliSessionDetail() = capture("cli-session-detail", widthDp = 1_060, heightDp = 980) {
        val detail = ScreenshotFixtures.saturatedSessionDetail

        CliSessionsContent(
            state = CliSessionsUiState.Success(
                sessions = ScreenshotFixtures.cliSessions,
                range = CliSessionRange.LAST_5H,
                profileLabel = "Padrão",
                lastChangedAt = ScreenshotFixtures.NOW,
                detail = CliSessionDetailUiState.Success(
                    sessionId = detail.summary.sessionId,
                    result = CliSessionDetailResult(
                        detail = detail,
                        analytics = ComputeCliSessionAnalyticsUseCase().invoke(detail)
                    )
                ),
                advancedExpanded = true
            ),
            language = AppLanguage.PT,
            onSelectRange = {},
            onOpenSession = {},
            onCloseDetail = {}
        )
    }

    // #393 (T3): grade 2×2 e tabela de respostas do Codex.
    fun codexSessionDetail() = capture("codex-session-detail", widthDp = 1_060, heightDp = 980) {
        com.usagemonitor.presentation.ui.CodexCliSessionDetailPane(codexDetailFixture(), AppLanguage.PT, {})
    }

    fun teamTrend() = capture("team-trend", widthDp = 960, heightDp = 560) {
        TeamUsageContent(
            state = TeamUsageUiState.Success(
                members = ScreenshotFixtures.teamMembers,
                trend = ScreenshotFixtures.teamTrend,
                view = TeamUsageView.TREND,
                range = CliSessionRange.LAST_5H,
                rangeEndsAt = ScreenshotFixtures.NOW.plusSeconds(2 * 3_600L),
                rangeAnchored = true,
                accountLabel = "dev@example.com — Example Org",
                lastChangedAt = ScreenshotFixtures.NOW
            ),
            language = AppLanguage.PT,
            onSelectRange = {},
            onToggleMember = {}
        )
    }

    fun teamUsage() = capture("team-usage", widthDp = 1_060, heightDp = 600) {
        TeamUsageContent(
            state = TeamUsageUiState.Success(
                members = ScreenshotFixtures.teamMembers,
                range = CliSessionRange.LAST_5H,
                rangeEndsAt = ScreenshotFixtures.NOW.plusSeconds(2 * 3_600L),
                rangeAnchored = true,
                accountLabel = "dev@example.com — Example Org",
                expandedMemberKeys = setOf("device-a1"),
                lastChangedAt = ScreenshotFixtures.NOW
            ),
            language = AppLanguage.PT,
            // O integrante expandido é justamente esta máquina, então a captura
            // mostra o botão de copiar na linha da sessão própria — que é o
            // único lugar em que ele existe.
            localDeviceId = ScreenshotFixtures.LOCAL_DEVICE_ID,
            onSelectRange = {},
            onToggleMember = {}
        )
    }

    /**
     * Presença de uma conta, nos dois temas.
     *
     * A largura é a mesma do piso da janela real (1030dp) — capturar mais largo esconderia
     * justamente a quebra de coluna que se quer conferir. O `canManage` aqui é
     * inerte: `TeamPresenceContent` só libera os botões destrutivos na visão
     * global, que é o que [presenceAccounts] captura.
     */
    fun presence(isDark: Boolean) {
        val name = if (isDark) "presence" else "presence-light"
        capture(name, widthDp = 1_030, heightDp = 460, isDark = isDark) {
            TeamPresenceContent(
                state = TeamPresenceUiState.Success(
                    entries = ScreenshotFixtures.teamPresence,
                    accountLabel = "dev@example.com — Example Org",
                    lastChangedAt = ScreenshotFixtures.NOW
                ),
                language = AppLanguage.PT,
                localDeviceId = ScreenshotFixtures.LOCAL_DEVICE_ID,
                canManage = true
            )
        }
    }

    /**
     * Presença na visão global do administrador.
     *
     * É a captura que prova a faixa de conta — superfície, marcador, a palavra
     * "Conta" e divisória — e a coluna de ação à direita, que é onde o botão de
     * apagar conta aparecia solto numa linha própria. Largura mínima da janela
     * (1030dp): capturar mais largo esconderia o pior caso do orçamento de colunas.
     */
    fun presenceAccounts() {
        capture("presence-accounts", widthDp = 1_030, heightDp = 460, isDark = true) {
            TeamPresenceContent(
                state = TeamPresenceUiState.Success(
                    entries = ScreenshotFixtures.teamPresenceAccounts,
                    isAdminOverview = true,
                    expandedAccountKeys = setOf("account-primary"),
                    lastChangedAt = ScreenshotFixtures.NOW
                ),
                language = AppLanguage.PT,
                localDeviceId = ScreenshotFixtures.LOCAL_DEVICE_ID,
                canManage = true
            )
        }
    }
}

/** Versão exibida no rodapé; a real vem do build e mudaria a imagem a cada release. */
internal const val APP_VERSION = "27.0.0"

/**
 * `HistoryScreen` recebe o ViewModel, não o estado.
 *
 * O repositório falso responde na hora, mas a carga roda em `Dispatchers.Default`:
 * sem esperar o `Success`, a captura pegaria o spinner. Daí o bloqueio até o
 * estado chegar, com prazo para não travar o build se algo mudar.
 */
internal fun fixedHistoryViewModel(report: ApiUsageHistoryReport = ScreenshotFixtures.historyReport, accounts: List<UsageAccountContext>? = null): HistoryViewModel {
    val repository = object : UsageHistoryRepository {
        override suspend fun recordSnapshot(stats: ApiUsageStats, capturedAt: Instant) = Unit

        override suspend fun listAccounts(source: ApiSource): List<UsageAccountContext> {
            if (accounts != null) return accounts.filter { it.key.source == source }
            val context = report.accountContext
            if (context != null && context.key.source == source && source != ApiSource.ANTHROPIC) {
                return listOf(context)
            }
            return ScreenshotFixtures.historyAccounts.filter { it.key.source == source }
        }

        override suspend fun getHistoryReport(
            source: ApiSource,
            range: HistoryRange,
            now: Instant
        ): ApiUsageHistoryReport = report.copy(range = range)

        override suspend fun getHistoryReport(
            source: ApiSource,
            accountKey: UsageAccountKey?,
            range: HistoryRange,
            now: Instant
        ): ApiUsageHistoryReport = report.copy(
            range = range,
            accountContext = accounts?.firstOrNull { it.key == accountKey } ?: report.accountContext
        )
    }

    val viewModel = HistoryViewModel(
        getUsageHistory = GetUsageHistoryUseCase(repository),
        enabledApis = MutableStateFlow(setOf(report.source, ApiSource.ANTHROPIC, ApiSource.CODEX, ApiSource.DEEPSEEK)),
        exportWriter = com.usagemonitor.presentation.viewmodel.UsageExportWriter { null }
    )

    viewModel.openForSource(report.source)

    runBlocking {
        withTimeout(10.seconds) {
            viewModel.uiState.first { state -> state is HistoryUiState.Success && state.selectedSource == report.source }
        }
    }

    return viewModel
}

/** Largura das capturas da HUD: o notch de três contas com folga para o balão. */
private const val HUD_SHOT_WIDTH_DP = 900

private val HUD_SHOT_SIZES = hudNotchSizes(
    accounts = ScreenshotFixtures.hudAccounts,
    edge = HudEdge.TOP,
    fallbackLabel = "Carregando",
    hasUpdateIndicator = false
)

/** A cena acompanha a geometria, inclusive o respiro da sombra. */
private val HUD_SHOT_OPEN_HEIGHT_DP = kotlin.math.ceil(HUD_SHOT_SIZES.expanded.height.value + 16f).toInt()
private val HUD_SHOT_REST_HEIGHT_DP = kotlin.math.ceil(HUD_SHOT_SIZES.collapsed.height.value + 16f).toInt()

/**
 * O notch colado na borda de cima, com os tamanhos da geometria — a mesma que
 * dimensiona a janela no app, sem literal à mão — e os botões do card da conta.
 * `key` no balão: `initialBalloonIndex` só vale na primeira composição, e o GIF
 * troca de conta.
 */
@Composable
private fun HudShot(expanded: Boolean, balloonIndex: Int) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        key(balloonIndex) {
            HudNotch(
                accounts = ScreenshotFixtures.hudAccounts,
                edge = HudEdge.TOP,
                sizes = HUD_SHOT_SIZES,
                fallbackLabel = "Carregando",
                expanded = expanded,
                initialBalloonIndex = balloonIndex,
                accountActions = { account ->
                    cardActionsFor(account.targetKey, setOf("padrao")).forEach { action ->
                        CardActionButton(action, AppLanguage.PT, HUD_BALLOON_ACTIONS, 16.dp, onClick = {})
                    }
                    CardIconActionButton(label = "Atualizar", onClick = {}, buttonSize = HUD_BALLOON_ACTIONS) { tint ->
                        RefreshGlyph(refreshing = false, tint = tint, size = 16.dp)
                    }
                }
            )
        }
    }
}

/**
 * `img/hud.gif`, a demonstração curta do topo do README (#276): o notch parado, o
 * balão da primeira conta, o da segunda e o notch de novo. Mesmo motor do tour
 * (`SceneRecorder`), e sem ponteiro: o que se vê é a HUD, não um gesto.
 */
private fun recordHudGif(outputDir: File) {
    var expanded by mutableStateOf(false)
    var balloon by mutableStateOf(0)
    val recorder = SceneRecorder(widthDp = HUD_SHOT_WIDTH_DP, heightDp = HUD_SHOT_OPEN_HEIGHT_DP)
    try {
        recorder.setContent { HudShot(expanded = expanded, balloonIndex = balloon) }
        recorder.animate(300) {}
        recorder.hold(1_400)
        expanded = true
        recorder.animate(500) {}
        recorder.hold(2_600)
        balloon = 1
        recorder.animate(500) {}
        recorder.hold(2_200)
        expanded = false
        recorder.animate(400) {}
        recorder.hold(900)

        val file = File(outputDir, "hud.gif")
        GifEncoder.write(file, recorder.frames)
        println("  ${file.name} (${recorder.frames.size} quadros, %.0f KB)".format(file.length() / 1_024.0))
    } finally {
        recorder.close()
    }
}

private fun Instant.plusSeconds(seconds: Long): Instant =
    Instant.fromEpochMilliseconds(toEpochMilliseconds() + seconds * 1_000L)

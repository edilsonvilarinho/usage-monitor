package com.usagemonitor

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.application
import com.russhwolf.settings.PreferencesSettings
import com.usagemonitor.data.AppDataDirectory
import com.usagemonitor.data.diagnostics.AppLogFile
import com.usagemonitor.data.diagnostics.LocalBreadcrumbRecorder
import com.usagemonitor.presentation.ui.windowDragSink
import com.usagemonitor.presentation.ui.preloadWindowCloak
import com.usagemonitor.presentation.ui.warmUpWindowCloak
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.BreadcrumbCategory
import com.usagemonitor.domain.repository.BreadcrumbRecorder
import com.usagemonitor.presentation.ui.ModalWindowEnvironment
import com.usagemonitor.presentation.viewmodel.UiState
import com.usagemonitor.update.ensureLinuxMenuIconCurrent
import com.usagemonitor.update.rememberAutoUpdateController
import com.usagemonitor.update.rememberReleaseNotesController
import com.usagemonitor.onboarding.rememberStartupGuideController
import com.usagemonitor.presentation.ui.help.StartupTipCatalog
import com.usagemonitor.presentation.terminal.TerminalServiceLabels
import com.usagemonitor.terminal.TerminalCommands
import com.usagemonitor.terminal.TerminalConsole
import com.usagemonitor.terminal.TerminalReader
import com.usagemonitor.terminal.quietPreferencesLog
import java.io.File
import java.util.prefs.Preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import javax.imageio.ImageIO
import kotlin.system.exitProcess

// internal (não private): o reparo do ícone de menu (issue #133,
// `com.usagemonitor.update.ensureLinuxMenuIconCurrent`) reusa o mesmo
// recurso do ícone da janela -- um segundo literal para o mesmo caminho
// seria um segundo dono da mesma resposta.
internal const val APP_ICON_RESOURCE_PATH = "/icons/app_icon.png"

// O ícone muda de desenho com o tamanho (`tools/brand/render_icons.py`): o de
// 512 px traz o nome escrito, que reduzido a 16 px viraria borrão. Janela e
// bandeja leem cada um a faixa que é desenhada para o tamanho em que aparecem.
private const val WINDOW_ICON_RESOURCE_PATH = "/icons/app_icon_window.png"
private const val TRAY_ICON_RESOURCE_PATH = "/icons/app_icon_tray.png"

/**
 * Espera do pré-aquecimento das modais, contada da HUD **pintada**, e não do início
 * da composição. Os 10 s fixos da primeira versão perdiam o caso real: o usuário
 * abriu as Configurações 4 s depois da HUD e pegou a janela fria (745 ms do clique
 * ao quadro). As Configurações vêm primeiro — são as mais abertas —, as demais depois.
 */
private const val SETTINGS_PREWARM_DELAY_MILLIS = 800L
private const val OTHER_MODALS_PREWARM_DELAY_MILLIS = 2_500L

/** Ícone das janelas: as iniciais U·M, legíveis em 32–64 px. */
internal fun loadWindowIcon() = loadIconResource(WINDOW_ICON_RESOURCE_PATH)

/**
 * O mesmo ícone das janelas, em `java.awt.Image`. No Linux a janela da HUD é
 * construída direto na AWT para nascer na `GraphicsConfiguration` certa (#426),
 * e ali o ícone não passa por um `Painter`.
 */
internal fun loadWindowIconImage(): java.awt.Image? = runCatching {
    val stream = object {}.javaClass.getResourceAsStream(WINDOW_ICON_RESOURCE_PATH) ?: return@runCatching null
    stream.use { resourceStream -> ImageIO.read(resourceStream) }
}.getOrNull()

/** Base do ícone da bandeja: só o núcleo com o disco, que é o que se lê em 16 px. */
internal fun loadTrayIcon() = loadIconResource(TRAY_ICON_RESOURCE_PATH)

private fun loadIconResource(path: String) = runCatching {
    val stream = object {}.javaClass.getResourceAsStream(path) ?: return@runCatching null
    stream.use { resourceStream ->
        ImageIO.read(resourceStream).toPainter()
    }
}.getOrNull()

@OptIn(kotlinx.coroutines.FlowPreview::class)
/**
 * Ponto de entrada.
 *
 * Corpo de bloco, e nao expressao: a trilha de eventos precisa nascer **antes**
 * da janela, porque quem a consome primeiro e o handler de excecao nao tratada,
 * que roda fora de qualquer composicao. A composicao fica em [runUsageMonitor],
 * que so compoe os hosts.
 */
fun main(args: Array<String>) {
    // Antes de tudo, inclusive da instância única: precisa funcionar com o app
    // aberto e travado, ou que nem sobe (#416).
    val launch = when (val request = parseCommandLine(args)) {
        // Ajuda e diagnóstico no idioma do app (#439), lido das preferências da raiz pedida.
        is CommandLineRequest.Help -> {
            configureDataRootForReading(request.userDataDir)
            val console = TerminalConsole.system()
            console.printText(commandLineHelp(TerminalReader().language(request.locale)))
            exitProcess(0)
        }
        CommandLineRequest.Version -> exitProcess(printAndSucceed(commandLineVersion()))
        is CommandLineRequest.Invalid -> exitProcess(printUsageError(request.message))
        is CommandLineRequest.Diagnostics -> {
            configureDataRoot(request.userDataDir)
            val console = TerminalConsole.system()
            val language = TerminalReader().language(request.locale)
            exitProcess(DiagnosticsExport.run(language, out = console::printText, err = { text -> System.err.println(text) }))
        }
        // Modo terminal (#439): responde e sai, também pelo `usage-monitor.exe` de
        // console, que por isso não relança o exe GUI.
        is CommandLineRequest.Terminal -> {
            // Antes de qualquer leitura de preferências: num servidor novo, o `java.util.prefs`
            // avisaria no `stderr` que criou a pasta (medido na A14 da #440).
            quietPreferencesLog()
            configureDataRoot(request.userDataDir)
            exitProcess(TerminalCommands.run(request.command, request.locale))
        }
        is CommandLineRequest.Launch -> request
    }
    // Antes de qualquer arquivo aberto: a raiz de dados só pode ser trocada uma vez (#419).
    val dataRoot = configureDataRoot(launch.userDataDir)
    // Fix tela preta no Wayland com GPU NVIDIA (issue #421) e software por preferência (#735): o Skiko lê
    // `skiko.renderApi` ANTES da primeira inicialização, então a property vale aqui, no arranque.
    // WAYLAND_DISPLAY="" e GDK_BACKEND=x11 são variáveis de ambiente: entram pelo launcher estável.
    val linuxWayland = isLinuxWayland()
    // Antes da leitura da preferência: o `java.util.prefs` não pode sujar o `stderr` do arranque (#735).
    quietPreferencesLog()
    val renderApi = skikoRenderApiFor(AutoStartManager.currentPlatform(), linuxWayland) {
        readPersistedHardwareAcceleration(
            PreferencesSettings(Preferences.userRoot().node(AppDataDirectory.preferencesNodeName))
        )
    }
    if (renderApi != null) {
        System.setProperty("skiko.renderApi", renderApi)
    }
    for (option in launch.unknownOptions) {
        System.err.println(unknownOptionWarning(option))
    }
    // Sem tela, a janela nunca abre e o processo ficava parado em silêncio (#440, A01):
    // diz o que fazer e sai. Só no Linux a AWT se declara sem tela pela falta de `DISPLAY`.
    if (java.awt.GraphicsEnvironment.isHeadless()) {
        TerminalConsole.system().printText(TerminalServiceLabels(TerminalReader().language(launch.locale)).noDisplay)
        exitProcess(1)
    }
    // Pelo `usage-monitor.exe` (console), abrir o app é tarefa do exe GUI.
    val guiRelaunch = ConsoleLauncher.guiRelaunchCommand(
        isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win"),
        appPath = System.getProperty("jpackage.app-path"),
        // Caminho já absoluto: o exe GUI sobe com outro diretório de trabalho.
        arguments = withUserDataDir(args, dataRoot?.path).toTypedArray()
    )
    if (guiRelaunch != null) {
        exitProcess(ConsoleLauncher.relaunch(guiRelaunch))
    }

    // O log que não depende da interface (#416) nasce primeiro: todo o resto pode
    // escrever nele, inclusive quem está caindo.
    val appLog = AppLogFile()
    // Rastro do fallback da issue #421: sem ele, a execução direta do binário em
    // Wayland renderiza por CPU sem deixar nada no log para diagnosticar.
    if (linuxWayland) {
        appLog.info("skiko-render", "Wayland detectado; renderização por software forçada")
    }
    if (renderApi != null) {
        appLog.info("skiko-render", "skiko.renderApi=$renderApi")
    }
    // O exe GUI do Windows não tem console: o aviso acima só chega ao usuário por aqui.
    for (option in launch.unknownOptions) {
        appLog.warn("command-line", unknownOptionWarning(option))
    }
    // Sem terminal, o que a JVM, a AWT e o Skiko escrevem aqui iria para lugar nenhum.
    StderrCapture(appLog).install()
    // Cada arrasto de janela: pedido × obtido, para ver se o sistema recusa a posição.
    windowDragSink = { message -> appLog.info("window-drag", message) }
    val breadcrumbs = LocalBreadcrumbRecorder(errorSink = { message -> appLog.error("breadcrumb", message) })

    // Registrado ANTES da janela: uma exceção que derrube uma thread durante a
    // construção dos recursos -- que é onde o app some sem deixar nada -- só tem
    // handler se ele já estiver de pé aqui.
    CrashHandler(
        breadcrumbs = breadcrumbs,
        appLog = appLog,
        screenshots = RobotWindowScreenshotCapturer { appMainWindow }
    ).install()

    // Travamento da interface não lança exceção: só um observador de fora o vê.
    EdtWatchdog(appLog).start()

    runUsageMonitor(args, breadcrumbs, languageOverride = launch.locale)
}

private fun printAndSucceed(text: String): Int {
    println(text)
    return 0
}

/**
 * Linux com compositor Wayland (issue #421): é o ambiente onde o Skiko falha a
 * renderização nativa com GPU NVIDIA. Leitura direta do ambiente do processo,
 * sem kotlinx nem I/O -- roda antes de qualquer arquivo ser aberto.
 */
internal fun isLinuxWayland(): Boolean {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val waylandDisplay = System.getenv("WAYLAND_DISPLAY").orEmpty()
    return os.contains("linux") && waylandDisplay.isNotBlank()
}

/**
 * Resolve `--user-data-dir` e configura a raiz do processo. Pasta inválida sai
 * com 2 antes de qualquer arquivo ser aberto. `null` = raiz padrão.
 */
private fun configureDataRoot(value: String?): File? {
    val workingDirectory = File(System.getProperty("user.dir") ?: ".")
    return when (val resolution = resolveDataRoot(value, workingDirectory)) {
        DataRootResolution.Default -> null
        is DataRootResolution.Custom -> resolution.root.also { root -> AppDataDirectory.configure(root) }
        is DataRootResolution.Error -> exitProcess(printUsageError(resolution.message))
    }
}

/**
 * A raiz de dados para quem só lê (a ajuda): pasta inválida não impede a ajuda de sair,
 * que fica com a raiz padrão. O erro de pasta aparece quando ela for usada de fato.
 */
private fun configureDataRootForReading(value: String?) {
    val workingDirectory = File(System.getProperty("user.dir") ?: ".")
    val resolution = resolveDataRoot(value, workingDirectory)
    if (resolution is DataRootResolution.Custom) {
        AppDataDirectory.configure(resolution.root)
    }
}

/** Saída 2, a convenção de "uso incorreto" dos CLIs, separada da falha de execução (1). */
private fun printUsageError(message: String): Int {
    System.err.println(message)
    return 2
}

/**
 * A janela principal vista de **fora** da composição.
 *
 * `AppGraph.mainWindow` só existe depois de o grafo ser montado, e o handler de
 * crash é instalado antes disso e roda possivelmente com a composição já morta.
 * `@Volatile` porque quem escreve é a thread da UI e quem lê é a thread que caiu.
 */
@Volatile
internal var appMainWindow: java.awt.Window? = null

/**
 * Passo de navegacao: uma tela ou modal que o usuario abriu.
 *
 * Funcao de topo e nao literal repetido em cada lambda: o texto do passo e o que
 * o leitor do relatorio vai reconhecer, e oito formas de escrever a mesma frase
 * dariam oito trilhas diferentes para o mesmo app.
 */
internal fun BreadcrumbRecorder.recordScreenOpened(screen: String) {
    record(BreadcrumbCategory.NAVIGATION, "abriu $screen")
}

internal fun runUsageMonitor(
    args: Array<String>,
    breadcrumbs: BreadcrumbRecorder,
    languageOverride: AppLanguage? = null
) = application {
    val startup = remember { AppStartup(args) }
    val singleInstanceGuard = remember { SingleInstanceGuard.acquireAtStartup() }
    if (singleInstanceGuard == null) {
        // Sair calado aqui é o que faz clicar no atalho com o app já rodando não
        // produzir nada -- indistinguível de "o app não abre". O pedido de foco
        // fica no disco e a instância viva o atende.
        startup.focusRequests.request()
        startup.record(StartupOutcome.SECOND_INSTANCE_EXIT)
        exitApplication()
        return@application
    }
    LaunchedEffect(startup) {
        startup.record(StartupOutcome.STARTED)
    }

    // O grafo e os view models vivem fora da composição (`AppGraph`,
    // `AppViewModels`): são criados uma vez por processo, depois da checagem de
    // instância única.
    val graph = remember { AppGraph(breadcrumbs, languageOverride) }
    val settings = graph.settings
    // Uma chamada, e todo o estado da atualização automática mora fora daqui.
    val autoUpdate = rememberAutoUpdateController(settings = settings, httpClient = graph.httpClient)
    // Idem: decide, busca e lembra as novidades da versão recém-instalada.
    val releaseNotes = rememberReleaseNotesController(
        settings = settings,
        getReleaseNotes = graph.getReleaseNotes,
        receipt = autoUpdate.lastReceipt,
        breadcrumbs = breadcrumbs
    )
    val viewModels = remember { AppViewModels(graph, autoUpdate) }
    // Pré-aquecimento das modais e o guia de introdução esperam a HUD na tela.
    var hudShown by remember { mutableStateOf(false) }
    // Guia de introdução e dica do dia (#411): decide uma vez, com a HUD já na tela.
    val startupGuide = rememberStartupGuideController(
        settings = settings,
        receipt = autoUpdate.lastReceipt,
        ready = hudShown,
        tipCount = StartupTipCatalog.tips.size
    )
    AppShutdownHook(viewModels, singleInstanceGuard)

    val profileRecords by graph.profileRegistry.profiles.collectAsState()
    val profileResolution = resolveAnthropicProfiles(graph.profileRegistry, profileRecords)
    graph.enabledAnthropicProfiles.value = profileResolution.enabledProfiles
    // Contas Codex extras (issue #329): o flow do view model segue o registro.
    val codexRecords by graph.codexProfileRegistry.profiles.collectAsState()
    val enabledCodexProfiles = codexRecords.filter { it.enabled }.map { it.ref }
    graph.enabledCodexProfiles.value = enabledCodexProfiles
    val availableTargets = remember(profileRecords, codexRecords) { availableUsageTargets(profileRecords, codexRecords) }
    val profileUiModels = buildAnthropicProfileUiModels(
        records = profileRecords,
        inspections = profileResolution.inspections,
        duplicateProfileIds = profileResolution.duplicateProfileIds
    )
    val teamIntegrations by graph.store.teamIntegrationsFlow.collectAsState()
    val dashboardState by viewModels.dashboard.uiState.collectAsState()

    val shell = remember {
        AppShellState(settings, initialTargets = availableTargets, languageSelection = graph.languageSelection)
    }
    // O terminal mudou um ajuste com o app coletando (#440): a tela relê o que guarda.
    LaunchedEffect(viewModels.engine) {
        viewModels.engine.appliedConfigChanges.collect { shell.reloadFromSettings() }
    }
    // A queda da sessão anterior é lida **e consumida** uma vez por arranque: este
    // é o mesmo arranque que abre o relatório, então ela foi oferecida.
    val pendingCrash = remember { consumePendingCrash() }
    val modal = remember { AppModalState(bugReportOpenAtStart = pendingCrash != null) }
    val compositionScope = rememberCoroutineScope()
    val feedback = remember {
        AppSettingsFeedback(
            store = graph.store,
            breadcrumbs = breadcrumbs,
            teamUsageRepositoryFor = { teamId -> graph.teamRepositoryRegistry.usageRepository(teamId) },
            claimTeamKey = { teamId, accountKey, accountEmail, profileId ->
                graph.claimTeamKeyForAccount(teamId)(accountKey, accountEmail, profileId)
            },
            validateAdminTokenWithServer = { teamId ->
                graph.validateAdminToken(teamId)()
            },
            scope = compositionScope,
            language = { shell.language },
            profileLabel = { profileId ->
                graph.profileRegistry.profiles.value.firstOrNull { record -> record.id == profileId }?.label
            }
        )
    }
    val settingsActions = remember { SettingsActions(graph.store, breadcrumbs, viewModels.settingsTargets, shell, modal, feedback, compositionScope, settingsTeamSelection = graph.teamViewSelection.settingsTeamId) }

    val iconImage = remember { loadWindowIcon() }
    val windowIconImage = remember { loadWindowIconImage() }
    val trayIconImage = remember { loadTrayIcon() }
    // A área útil é lida uma vez e vale para todas as janelas.
    val screenWorkArea = remember { availableWindowAreaDp() }
    val windows = rememberAppWindowStates(settings, shell.uiScalePercent, screenWorkArea)
    PersistAppWindowStates(windows, settings)
    AppPreferenceEffects(shell, settings, availableTargets, feedback, breadcrumbs)
    OpenSettingsWithoutApis(dashboardState, modal)
    SessionWindowBindings(viewModels, modal, dashboardState, shell.monthlyBudgetMicros)

    val shutdownApplication = remember(viewModels, singleInstanceGuard) {
        {
            viewModels.shutdown(singleInstanceGuard)
            exitProcess(0)
        }
    }
    // "Reiniciar o app e atualizar" reusa a mesma saída ordenada do resto do app:
    // um segundo caminho de encerramento seria um segundo lugar para esquecer de
    // fechar o banco.
    autoUpdate.bindRestart(shutdownApplication)

    // A barra HUD é a única janela de visualização: "Abrir" (bandeja, segunda
    // instância) traz a janela dela para a frente.
    val focusHud = {
        graph.mainWindow?.let { window -> activateWindow(window) }
        Unit
    }
    FocusRequestService(startup, focusHud)

    if (isTraySupported) {
        AppTrayHost(viewModels, shell, modal, trayIconImage, breadcrumbs, focusHud, shutdownApplication, startupGuide::openGuide)
    }

    // As ações do rodapé moram no balão da engrenagem da barra HUD.
    val syncTargets = remember(profileResolution) { buildTeamSyncTargets(graph.profileRegistry) }
    val shellActions = buildShellActions(
        breadcrumbs, viewModels.shellTargets, graph.usageExportWriter, modal, profileRecords, profileResolution, dashboardState,
        teamIntegrations, graph.teamViewSelection.dashboardTeamId, syncTargets
    )
    val cliSessionPulses by viewModels.sessionPulse.cliPulses.collectAsState()
    val teamSessionPulses by viewModels.sessionPulse.teamPulses.collectAsState()
    val accountColors = remember(profileRecords) { accountColorsOf(profileRecords) }
    val accountEmojis = remember(profileRecords) { accountEmojisOf(profileRecords) }

    // Pré-aquecimento das modais (ver `AppDialogWindow`): só depois de o arranque
    // assentar, para não disputar a CPU com ele.
    var settingsPrewarmReady by remember { mutableStateOf(false) }
    var modalPrewarmReady by remember { mutableStateOf(false) }
    LaunchedEffect(hudShown) {
        if (!hudShown) {
            return@LaunchedEffect
        }
        delay(SETTINGS_PREWARM_DELAY_MILLIS)
        preloadWindowCloak(AutoStartManager.currentPlatform(), Dispatchers.IO) { warmUpWindowCloak() }
        settingsPrewarmReady = true
        delay(OTHER_MODALS_PREWARM_DELAY_MILLIS - SETTINGS_PREWARM_DELAY_MILLIS)
        modalPrewarmReady = true
    }

    // O que as janelas modais recebem igual, montado uma vez: esquecer a escala
    // ou o movimento numa delas renderizaria errado sem erro nenhum.
    val modalEnvironment = ModalWindowEnvironment(
        iconImage = iconImage,
        themePreset = shell.themePreset,
        uiScalePercent = shell.uiScalePercent,
        motion = shell.motion,
        screenWorkArea = screenWorkArea,
        breadcrumbs = breadcrumbs,
        prewarmReady = modalPrewarmReady
    )
    ModalWindowsHost(graph, viewModels, modal, windows, modalEnvironment, shell.language, teamIntegrations, shellActions.selectDashboardTeam, releaseNotes, startupGuide)
    BugReportWindow(graph, shell, modal, pendingCrash, windows, modalEnvironment)

    // A barra HUD numa janela própria (`HudWindow.kt`): a única de visualização.
    HudWindowHost(
            settings = settings,
            viewModel = viewModels.dashboard,
            usageAlertViewModel = viewModels.usageAlert,
            cardOrder = shell.cardOrder,
            language = shell.language,
            themePreset = shell.themePreset,
            uiScalePercent = shell.uiScalePercent,
            motion = shell.motion,
            windowOpacityPercent = shell.windowOpacityPercent,
            fullScreen = HudFullScreenSettings(shell.hudFullScreenMode) { deferred -> viewModels.engine.alertDeferral.value = deferred },
            iconImage = iconImage,
            windowIconImage = windowIconImage,
            hudScreenArea = screenWorkArea,
            onWindowReady = { window ->
                anchorAppWindow(window, graph, startup)
                hudShown = true
            },
            actions = shellActions,
            // O que o card de cada conta oferece, para os botões do balão.
            teamEnabledProfileIds = teamParticipatingProfileIds(teamIntegrations),
            cliSessionPulses = cliSessionPulses,
            teamSessionPulses = teamSessionPulses,
            accountColors = accountColors,
            accountEmojis = accountEmojis,
            onCloseRequest = { shutdownApplication() },
            // Arrasto de anel (#584): a ordem nova passa pela casca, que normaliza e grava.
            onReorderAccounts = { order -> shell.changeCardOrder(order, availableTargets) },
            activeTargets = viewModels.hudActiveTargets,
            stalledSessions = viewModels.sessionPulse.stalledSessions,
            runningAgents = viewModels.sessionPulse.runningAgents
        )

    SettingsWindowHost(
        graph = graph,
        viewModels = viewModels,
        shell = shell,
        modal = modal,
        feedback = feedback,
        actions = settingsActions,
        autoUpdate = autoUpdate,
        profileUiModels = profileUiModels,
        accountColors = accountColors,
        accountEmojis = accountEmojis,
        state = windows.settings,
        environment = modalEnvironment.copy(prewarmReady = settingsPrewarmReady),
        startupGuide = startupGuide
    )
}

/**
 * O encerramento ordenado — o mesmo (`AppViewModels.shutdown`) no gancho da JVM e
 * na saída da composição. O trabalho de fundo (índices, envio do time) mora no
 * `CollectorEngine`, que o serviço sem tela também roda.
 */
@Composable
private fun AppShutdownHook(viewModels: AppViewModels, singleInstanceGuard: SingleInstanceGuard) {
    DisposableEffect(viewModels, singleInstanceGuard) {
        val shutdownHook = Thread { viewModels.shutdown(singleInstanceGuard) }
        Runtime.getRuntime().addShutdownHook(shutdownHook)
        onDispose {
            runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }
            viewModels.shutdown(singleInstanceGuard)
        }
    }
}

/**
 * Sem API habilitada o notch diz "Nenhuma API" e não tem o que mostrar — é o
 * estado da instalação nova. As Configurações abrem sozinhas uma vez por
 * arranque; fechá-las não as reabre, e a engrenagem continua levando até lá.
 */
@Composable
private fun OpenSettingsWithoutApis(dashboardState: UiState, modal: AppModalState) {
    val noApis = dashboardState is UiState.NoApisEnabled
    var offered by remember { mutableStateOf(false) }
    LaunchedEffect(noApis) {
        if (noApis && !offered) {
            offered = true
            modal.openSettings()
        }
    }
}

/**
 * Atende a segunda instância pelo mesmo caminho do item "Abrir" da bandeja, e
 * não um segundo. A leitura vai para a IO porque este efeito roda na thread da
 * interface.
 */
@Composable
private fun FocusRequestService(startup: AppStartup, focusHud: () -> Unit) {
    LaunchedEffect(startup) {
        while (isActive) {
            delay(FocusRequestChannel.POLL_INTERVAL_MILLIS)
            val focusRequested = withContext(Dispatchers.IO) { startup.focusRequests.consume() }
            if (focusRequested) {
                focusHud()
                withContext(Dispatchers.IO) { startup.record(StartupOutcome.FOCUS_REQUEST_SERVED) }
            }
        }
    }
}


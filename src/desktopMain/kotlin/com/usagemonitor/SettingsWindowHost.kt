package com.usagemonitor

import com.usagemonitor.data.AppDataDirectory
import com.usagemonitor.onboarding.StartupGuideController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.window.DialogState
import com.usagemonitor.data.datasource.resolveLocalHostName
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.presentation.ui.AppDialogWindow
import com.usagemonitor.presentation.ui.ModalWindowEnvironment
import com.usagemonitor.presentation.ui.components.CodexAccountsSettings
import com.usagemonitor.presentation.ui.components.AnthropicProfileUiModel
import com.usagemonitor.presentation.ui.components.SettingsDialogContent
import com.usagemonitor.presentation.ui.components.TeamSectionActions
import com.usagemonitor.presentation.ui.components.TeamSectionState
import com.usagemonitor.presentation.ui.buildHudAccounts
import com.usagemonitor.presentation.ui.hudFallbackLabel
import com.usagemonitor.presentation.ui.theme.AccountAccent
import com.usagemonitor.presentation.ui.theme.AccountEmoji
import com.usagemonitor.presentation.viewmodel.UiState
import com.usagemonitor.presentation.viewmodel.deepSeekShownCurrency
import com.usagemonitor.update.AutoUpdateController
import kotlin.time.Clock
import com.usagemonitor.update.isEnabled
import com.usagemonitor.update.receivesBetaUpdates

/**
 * A janela de Configurações. O estado vem dos donos dele — [AppShellState],
 * [AppGraph], [AppSettingsFeedback] — e cada controle chama um método de
 * [SettingsActions].
 */
@Composable
internal fun SettingsWindowHost(
    graph: AppGraph,
    viewModels: AppViewModels,
    shell: AppShellState,
    modal: AppModalState,
    feedback: AppSettingsFeedback,
    actions: SettingsActions,
    autoUpdate: AutoUpdateController,
    profileUiModels: List<AnthropicProfileUiModel>,
    /** Cor e emoji por conta Claude, para a prévia da HUD igualar a barra real. */
    accountColors: Map<String, AccountAccent>,
    accountEmojis: Map<String, AccountEmoji>,
    state: DialogState,
    environment: ModalWindowEnvironment,
    /** Dica do dia (#411): o interruptor de Sistema e o do modal são o mesmo valor. */
    startupGuide: StartupGuideController
) {
    val enabledApis by graph.enabledApis.collectAsState()
    val apiKeySettings by graph.apiKeySettings.collectAsState()
    val alertSettings by graph.alertSettingsFlow.collectAsState()
    val teamSettings by graph.teamSettingsFlow.collectAsState()
    val teamIntegrations by graph.store.teamIntegrationsFlow.collectAsState()
    val codexRecords by graph.codexProfileRegistry.profiles.collectAsState()
    val proxySettings by graph.proxySettingsFlow.collectAsState()
    val teamSyncStatus by viewModels.teamSync.syncStatus.collectAsState()
    val webAccessSettings by graph.webAccessSettingsFlow.collectAsState()
    val webAccessStatus by viewModels.webAccess.status.collectAsState()
    val webAccessActions = remember(graph) { WebAccessActions(graph.webAccessSettingsDataSource, graph.webAccessSettingsFlow) }
    val telegramSettings by graph.telegramSettingsFlow.collectAsState()
    val telegramStatus by viewModels.telegramBot.status.collectAsState()
    // Uma leitura por janela: variável de ambiente, sem custo, mas não a cada recomposição.
    val telegramMachineName = remember { resolveLocalHostName() }
    val telegramActions = remember(graph) {
        TelegramBotActions(graph.telegramSettingsDataSource, graph.telegramSettingsFlow, viewModels.telegramBot)
    }
    val language = shell.language
    val quotaRisks by viewModels.usageAlert.quotaRisks.collectAsState()
    val dashboardState by viewModels.dashboard.uiState.collectAsState()

    AppDialogWindow(
        visible = modal.isSettingsOpen,
        title = if (language == AppLanguage.PT) "Configurações" else "Settings",
        state = state,
        environment = environment,
        diagnosticName = "Configurações",
        minWidthDp = 320,
        minHeightDp = DEFAULT_MODAL_MIN_HEIGHT.value.toInt(),
        onCloseRequest = { modal.isSettingsOpen = false },
        openGeneration = modal.settingsOpenGeneration,
        prewarm = true
    ) {
        SettingsDialogContent(
            currentTheme = shell.themePreset,
            currentLanguage = language,
            enabledApis = enabledApis,
            configuredApiKeys = apiKeySettings.configuredSources(),
            autoStartEnabled = shell.autoStartEnabled,
            windowOpacityPercent = shell.windowOpacityPercent,
            windowOpacityEnabled = shell.windowOpacitySupported,
            hudFullScreenMode = shell.hudFullScreenMode,
            hudFullScreenSupported = hudFullScreenSupported(AutoStartManager.currentPlatform()),
            onHudFullScreenModeChange = actions::changeHudFullScreenMode,
            uiScalePercent = shell.uiScalePercent,
            onUiScaleChange = actions::changeUiScale,
            reducedMotion = shell.reducedMotion,
            onReducedMotionChange = actions::changeReducedMotion,
            hardwareAcceleration = shell.hardwareAcceleration,
            showHardwareAcceleration = showHardwareAccelerationToggle(AutoStartManager.currentPlatform(), isLinuxWayland()),
            onHardwareAccelerationChange = actions::changeHardwareAcceleration,
            deepSeekBalanceCurrency = shell.deepSeekBalanceCurrency,
            deepSeekShownCurrency = deepSeekShownCurrency(dashboardState),
            onDeepSeekBalanceCurrencyChange = actions::changeDeepSeekBalanceCurrency,
            trayUsageRing = shell.trayUsageRing,
            onTrayUsageRingChange = actions::changeTrayUsageRing,
            startupTipsEnabled = startupGuide.tipsEnabled,
            onStartupTipsEnabledChange = startupGuide::updateTipsEnabled,
            onReportBug = actions::reportBug,
            onThemeChange = actions::changeTheme,
            onLanguageChange = actions::changeLanguage,
            onAutoStartChange = actions::changeAutoStart,
            autoStartAvailable = AppDataDirectory.isDefault,
            autoUpdateEnabled = autoUpdate.isEnabled(),
            autoUpdateSupport = autoUpdate.support,
            autoUpdatePlatform = autoUpdate.platform,
            lastUpdateReceipt = autoUpdate.lastReceipt,
            autoUpdateFeedOverride = autoUpdate.feedUrlOverride,
            onAutoUpdateChange = { enabled -> autoUpdate.setEnabled(enabled) },
            receiveBetaUpdates = autoUpdate.receivesBetaUpdates(),
            onReceiveBetaUpdatesChange = { enabled -> autoUpdate.setReceiveBetaUpdates(enabled) },
            onWindowOpacityChange = actions::changeWindowOpacity,
            alertSettings = alertSettings,
            onAlertSettingsChange = actions::changeAlertSettings,
            monthlyBudgetText = formatBudgetUsd(shell.monthlyBudgetMicros),
            onMonthlyBudgetCommit = actions::commitMonthlyBudget,
            onApiToggle = actions::toggleApi,
            onApiKeySave = actions::saveApiKey,
            onApiKeyRemove = actions::removeApiKey,
            apiKeyCheck = feedback.apiKeyCheck,
            onApiKeyTest = feedback::checkApiKey,
            onApiKeyCheckReset = feedback::resetApiKeyCheck,
            anthropicProfiles = profileUiModels,
            onAnthropicProfileToggle = actions::toggleAnthropicProfile,
            onAnthropicProfileRename = actions::renameAnthropicProfile,
            onAnthropicProfileColorChange = actions::changeAnthropicProfileColor,
            onAnthropicProfileEmojiChange = actions::changeAnthropicProfileEmoji,
            onAddAnthropicProfile = actions::addAnthropicProfile,
            onRemoveAnthropicProfile = actions::removeAnthropicProfile,
            onRescanAnthropicProfiles = actions::rescanAnthropicProfiles,
            expandedProfileId = modal.expandedAnthropicProfileId,
            onToggleProfileExpanded = actions::toggleProfileExpanded,
            codexAccounts = CodexAccountsSettings(
                profiles = buildCodexProfileUiModels(codexRecords),
                error = modal.codexProfileError,
                onAdd = actions::addCodexProfile,
                onToggle = actions::toggleCodexProfile,
                onRemove = actions::removeCodexProfile
            ),
            teamState = TeamSectionState(
                settings = teamIntegrations.team(actions.openedTeamId()) ?: teamSettings,
                connection = feedback.teamConnection(actions.openedTeamId()),
                adminConnection = feedback.teamAdminConnection(actions.openedTeamId()),
                syncFailureMessage = teamSyncStatus.takeIf { status -> status.isFailing }?.failureText(language),
                rejectedProfiles = teamSyncStatus.rejectedProfiles,
                teams = teamIntegrations.teams,
                selectedTeamId = actions.openedTeamId(),
                teamConnections = teamIntegrations.teams.associate { team -> team.id to feedback.teamConnection(team.id) }
            ),
            teamActions = TeamSectionActions(
                onEnabledChange = { value -> actions.changeTeamEnabled(value) },
                onServerUrlChange = { value -> actions.changeTeamServerUrl(actions.openedTeamId(), value) },
                onAliasChange = { value -> actions.changeTeamAlias(actions.openedTeamId(), value) },
                onProfileParticipationChange = { profileId, participates -> actions.changeTeamProfileParticipation(actions.openedTeamId(), profileId, participates) },
                onTestConnection = { feedback.checkTeamConnection(actions.openedTeamId()) },
                onAdminTokenChange = { value -> actions.changeTeamAdminToken(actions.openedTeamId(), value) },
                onValidateAdminToken = { feedback.validateAdminToken(actions.openedTeamId()) },
                onOpenKeysManager = { actions.openTeamKeysManager(actions.openedTeamId()) },
                onExitAdminMode = { actions.exitTeamAdminMode(actions.openedTeamId()) },
                onSelectTeam = actions::selectTeam,
                onAddTeam = { actions.addTeam() },
                onRemoveTeam = actions::removeTeam,
                onRenameTeam = { value -> actions.changeTeamName(actions.openedTeamId(), value) },
                onAccountApiKeyChange = { profileId, value -> actions.changeTeamAccountKey(actions.openedTeamId(), profileId, value) }
            ),
            proxySettings = proxySettings,
            proxyConnection = feedback.proxyConnection,
            onProxyUseEnvironmentChange = actions::changeProxyUseEnvironment,
            onProxyHostChange = actions::changeProxyHost,
            onProxyPortChange = actions::changeProxyPort,
            onProxyUsernameChange = actions::changeProxyUsername,
            onProxyPasswordChange = actions::changeProxyPassword,
            onProxyTestConnection = feedback::checkProxyConnection,
            webAccess = webAccessSectionModel(webAccessSettings, webAccessStatus, webAccessActions),
            telegramBot = telegramBotSectionModel(
                telegramSettings, telegramStatus, viewModels.currentSnapshot(), language, telegramActions, machineName = telegramMachineName,
                alertSettings = alertSettings
            ),
            toastEvent = feedback.toastEvent,
            appearancePreview = {
                // Parada: sem pulso de sessão nem coleta em curso — a prévia é do
                // desenho (tema, escala, opacidade), não do estado ao vivo.
                SettingsHudPreview(
                    accounts = buildHudAccounts(
                        quotaRisks = quotaRisks,
                        cardOrder = shell.cardOrder,
                        language = language,
                        now = Clock.System.now(),
                        accountColors = accountColors,
                        accountEmojis = accountEmojis
                    ),
                    fallbackLabel = hudFallbackLabel(dashboardState is UiState.NoApisEnabled, language),
                    windowOpacityPercent = shell.windowOpacityPercent,
                    windowOpacitySupported = shell.windowOpacitySupported,
                    language = language
                )
            }
        )
    }
}

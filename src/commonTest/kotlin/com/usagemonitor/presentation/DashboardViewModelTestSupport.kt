package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageHistoryReport
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.entity.AppUpdateInfo
import com.usagemonitor.domain.entity.ReleaseNotes
import com.usagemonitor.domain.entity.HistoryRange
import com.usagemonitor.domain.entity.QuotaInfo
import com.usagemonitor.domain.entity.PeriodType
import com.usagemonitor.domain.entity.UsageUnit
import com.usagemonitor.domain.entity.UsageAccountContext
import com.usagemonitor.domain.entity.UsageAccountKey
import com.usagemonitor.domain.repository.AnthropicRepository
import com.usagemonitor.domain.repository.AppUpdateRepository
import com.usagemonitor.domain.repository.CodexRepository
import com.usagemonitor.domain.repository.DeepSeekRepository
import com.usagemonitor.domain.repository.MiniMaxRepository
import com.usagemonitor.domain.repository.UsageHistoryRepository
import com.usagemonitor.domain.usecase.CheckForAppUpdateUseCase
import com.usagemonitor.domain.usecase.GetAnthropicUsageUseCase
import com.usagemonitor.domain.usecase.GetCodexUsageUseCase
import com.usagemonitor.domain.usecase.GetDeepSeekUsageUseCase
import com.usagemonitor.domain.usecase.GetMiniMaxUsageUseCase
import com.usagemonitor.domain.usecase.GetUsageHistoryUseCase
import com.usagemonitor.domain.usecase.RecordUsageSnapshotUseCase
import com.usagemonitor.presentation.viewmodel.DashboardViewModel
import com.usagemonitor.presentation.viewmodel.DashboardViewModelConfig
import com.usagemonitor.presentation.viewmodel.UiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.yield
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

abstract class DashboardViewModelTestSupport {

    protected val fixedInstant = Instant.parse("2025-01-01T12:00:00Z")

    protected val sampleAnthropicStats = ApiUsageStats(
        source = ApiSource.ANTHROPIC,
        apiName = "Anthropic",
        accountContext = UsageAccountContext(
            key = UsageAccountKey(
                source = ApiSource.ANTHROPIC,
                providerAccountId = "anthropic-user-a",
                workspaceId = "anthropic-org-a"
            ),
            email = "account-a@example.com",
            workspaceName = "Org A"
        ),
        quotas = listOf(
            QuotaInfo(
                label = "Tokens",
                used = 50000L,
                total = 200000L,
                periodEndAt = fixedInstant,
                unit = UsageUnit.PERCENTAGE,
                rawUsed = 50000L,
                rawTotal = 200000L
            )
        )
    )

    protected val sampleMiniMaxStats = ApiUsageStats(
        source = ApiSource.MINIMAX,
        apiName = "MiniMax",
        quotas = listOf(
            QuotaInfo(
                label = "MiniMax-M*",
                used = 2223L,
                total = 4500L,
                periodEndAt = fixedInstant,
                unit = UsageUnit.REQUESTS,
                rawUsed = 2223L,
                rawTotal = 4500L
            )
        )
    )

    protected val sampleCodexStats = ApiUsageStats(
        source = ApiSource.CODEX,
        apiName = "Codex",
        accountContext = UsageAccountContext(
            key = UsageAccountKey(
                source = ApiSource.CODEX,
                providerAccountId = "codex-user-a",
                workspaceId = "codex-workspace-a"
            ),
            email = "codex@example.com",
            workspaceName = "Codex Workspace"
        ),
        quotas = listOf(
            QuotaInfo(
                label = "Codex 5h",
                used = 23L,
                total = 100L,
                periodEndAt = Instant.parse("2025-01-01T17:00:00Z"),
                periodType = PeriodType.INTERVAL,
                unit = UsageUnit.PERCENTAGE
            ),
            QuotaInfo(
                label = "Codex 7d",
                used = 11L,
                total = 100L,
                periodEndAt = Instant.parse("2025-01-08T12:00:00Z"),
                periodType = PeriodType.WEEKLY,
                unit = UsageUnit.PERCENTAGE
            )
        ),
        notices = emptySet()
    )

    protected fun defaultEnabledApis(): MutableStateFlow<Set<ApiSource>> {
        return MutableStateFlow(setOf(ApiSource.ANTHROPIC, ApiSource.MINIMAX))
    }

    protected fun historyUseCase(recordedSnapshots: MutableList<ApiUsageStats>): RecordUsageSnapshotUseCase {
        // Um perfil por coroutine grava aqui ao mesmo tempo. `MutableList` é
        // `ArrayList`: duas escritas concorrentes perdem um elemento e o teste
        // falha sem que a coleta tenha nada de errado.
        val recordMutex = Mutex()
        val historyRepository = object : UsageHistoryRepository {
            override suspend fun recordSnapshot(stats: ApiUsageStats, capturedAt: Instant) {
                recordMutex.withLock { recordedSnapshots += stats }
            }

            override suspend fun getHistoryReport(
                source: ApiSource,
                range: com.usagemonitor.domain.entity.HistoryRange,
                now: Instant
            ) = throw UnsupportedOperationException("Não utilizado neste teste")
        }
        return RecordUsageSnapshotUseCase(historyRepository)
    }

    protected fun getUsageHistoryUseCase(
        reportsBySource: Map<ApiSource, ApiUsageHistoryReport> = emptyMap(),
        onRequest: (ApiSource) -> Unit = {}
    ): GetUsageHistoryUseCase {
        val historyRepository = object : UsageHistoryRepository {
            override suspend fun recordSnapshot(stats: ApiUsageStats, capturedAt: Instant) = Unit

            override suspend fun getHistoryReport(
                source: ApiSource,
                range: HistoryRange,
                now: Instant
            ): ApiUsageHistoryReport {
                onRequest(source)
                return reportsBySource[source] ?: ApiUsageHistoryReport(
                    source = source,
                    range = range,
                    lastUpdatedAt = null,
                    series = emptyList()
                )
            }
        }
        return GetUsageHistoryUseCase(historyRepository)
    }

    protected fun failingUsageHistoryUseCase(): GetUsageHistoryUseCase {
        val historyRepository = object : UsageHistoryRepository {
            override suspend fun recordSnapshot(stats: ApiUsageStats, capturedAt: Instant) = Unit

            override suspend fun getHistoryReport(
                source: ApiSource,
                range: HistoryRange,
                now: Instant
            ): ApiUsageHistoryReport {
                throw IllegalStateException("Falha simulada de leitura de histórico")
            }
        }
        return GetUsageHistoryUseCase(historyRepository)
    }

    /** [block] recebe o `includePrereleases` pedido — o canal beta (issue #355). */
    protected fun updateUseCase(block: suspend (Boolean) -> Result<AppUpdateInfo?>): CheckForAppUpdateUseCase {
        val repository = object : AppUpdateRepository {
            override suspend fun getLatestAvailableUpdate(
                currentVersion: String,
                includePrereleases: Boolean
            ): Result<AppUpdateInfo?> {
                return block(includePrereleases)
            }

            // Fora do que estes testes exercitam: a janela de novidades tem
            // caminho e cobertura próprios.
            override suspend fun getReleaseNotes(
                version: String,
                previousVersion: String?
            ): Result<ReleaseNotes?> = Result.success(null)
        }
        return CheckForAppUpdateUseCase(repository)
    }

    protected fun virtualTimeConfig(testScheduler: TestCoroutineScheduler) = DashboardViewModelConfig(
        workerDispatcher = StandardTestDispatcher(testScheduler),
        updateCheckIntervalWhileRunning = 365.days,
        autoStartInitialFetch = false,
        autoStartCountdown = false
    )

    protected fun periodicUpdateConfig(testScheduler: TestCoroutineScheduler) = DashboardViewModelConfig(
        workerDispatcher = StandardTestDispatcher(testScheduler),
        autoStartInitialFetch = false,
        autoStartCountdown = false
    )

    protected fun manualRefreshConfig(
        workerDispatcher: CoroutineDispatcher = Dispatchers.Default
    ) = DashboardViewModelConfig(
        workerDispatcher = workerDispatcher,
        autoStartInitialFetch = false,
        autoStartCountdown = false,
        autoStartUpdateChecks = false
    )

    protected fun successViewModel(recordedSnapshots: MutableList<ApiUsageStats>): DashboardViewModel {
        val anthropicRepo = object : AnthropicRepository {
            override suspend fun getUsage() = Result.success(sampleAnthropicStats)
        }
        val minimaxRepo = object : MiniMaxRepository {
            override suspend fun getUsage() = Result.success(sampleMiniMaxStats)
        }
        val codexRepo = object : CodexRepository {
            override suspend fun getUsage() = Result.failure<ApiUsageStats>(Exception("Não deve ser chamado"))
        }
        val deepSeekRepo = object : DeepSeekRepository {
            override suspend fun getUsage() = Result.failure<ApiUsageStats>(Exception("Não deve ser chamado"))
        }
        val vm = DashboardViewModel(
            GetAnthropicUsageUseCase(anthropicRepo),
            GetMiniMaxUsageUseCase(minimaxRepo),
            GetCodexUsageUseCase(codexRepo),
            GetDeepSeekUsageUseCase(deepSeekRepo),
            defaultEnabledApis(),
            historyUseCase(recordedSnapshots),
            clock = Clock.System,
            config = manualRefreshConfig()
        )
        return vm
    }

    protected fun failureViewModel(recordedSnapshots: MutableList<ApiUsageStats>): DashboardViewModel {
        val anthropicRepo = object : AnthropicRepository {
            override suspend fun getUsage() = Result.failure<ApiUsageStats>(
                Exception("Token inválido")
            )
        }
        val minimaxRepo = object : MiniMaxRepository {
            override suspend fun getUsage() = Result.failure<ApiUsageStats>(
                Exception("API Key não configurada")
            )
        }
        val codexRepo = object : CodexRepository {
            override suspend fun getUsage() = Result.failure<ApiUsageStats>(
                Exception("Sessão do Codex inválida")
            )
        }
        val deepSeekRepo = object : DeepSeekRepository {
            override suspend fun getUsage() = Result.failure<ApiUsageStats>(Exception("Não deve ser chamado"))
        }
        val vm = DashboardViewModel(
            GetAnthropicUsageUseCase(anthropicRepo),
            GetMiniMaxUsageUseCase(minimaxRepo),
            GetCodexUsageUseCase(codexRepo),
            GetDeepSeekUsageUseCase(deepSeekRepo),
            defaultEnabledApis(),
            historyUseCase(recordedSnapshots),
            clock = Clock.System,
            config = manualRefreshConfig()
        )
        return vm
    }

    protected fun partialSuccessViewModel(recordedSnapshots: MutableList<ApiUsageStats>): DashboardViewModel {
        val anthropicRepo = object : AnthropicRepository {
            override suspend fun getUsage() = Result.failure<ApiUsageStats>(
                Exception("Credenciais expiradas")
            )
        }
        val minimaxRepo = object : MiniMaxRepository {
            override suspend fun getUsage() = Result.success(sampleMiniMaxStats)
        }
        val codexRepo = object : CodexRepository {
            override suspend fun getUsage() = Result.failure<ApiUsageStats>(Exception("Não deve ser chamado"))
        }
        val deepSeekRepo = object : DeepSeekRepository {
            override suspend fun getUsage() = Result.failure<ApiUsageStats>(Exception("Não deve ser chamado"))
        }
        val vm = DashboardViewModel(
            GetAnthropicUsageUseCase(anthropicRepo),
            GetMiniMaxUsageUseCase(minimaxRepo),
            GetCodexUsageUseCase(codexRepo),
            GetDeepSeekUsageUseCase(deepSeekRepo),
            defaultEnabledApis(),
            historyUseCase(recordedSnapshots),
            clock = Clock.System,
            config = manualRefreshConfig()
        )
        return vm
    }

    /**
     * O estado depois de a coleta inteira terminar, não o primeiro publicado.
     *
     * Desde a publicação incremental da #269 cada alvo entra na tela quando a
     * coleta dele termina: o primeiro `Success` pode trazer só a Anthropic, sem o
     * erro do MiniMax que ainda está a caminho. `refreshingTargets` só esvazia no
     * `finally` de `performFetch`, depois do `awaitAll`, da contagem e do cache.
     */
    protected suspend fun awaitSettledState(viewModel: DashboardViewModel): UiState {
        repeat(200) {
            val settled = settledStateOrNull(
                readState = { viewModel.uiState.value },
                isIdle = { viewModel.refreshingTargets.value.isEmpty() }
            )
            if (settled != null) {
                return settled
            }
            pauseForBackgroundWork()
        }
        return viewModel.uiState.value
    }

    protected suspend fun awaitCondition(predicate: () -> Boolean) {
        repeat(200) {
            if (predicate()) {
                return
            }
            pauseForBackgroundWork()
        }
        assertTrue(predicate(), "Condition not met within coroutine timeout")
    }

    protected suspend fun awaitConditionRealTime(predicate: () -> Boolean) {
        repeat(250) {
            if (predicate()) {
                return
            }
            pauseForBackgroundWork()
        }
        assertTrue(predicate(), "Condition not met within real-time timeout")
    }

    /**
     * Deixa o trabalho de fundo assentar quando o teste precisa provar que algo
     * **não** aconteceu — caso em que não há condição para esperar.
     */
    protected suspend fun settleBackgroundWork(rounds: Int = 25) {
        repeat(rounds) {
            pauseForBackgroundWork()
        }
    }

    private suspend fun pauseForBackgroundWork() {
        yield()
        Thread.sleep(20)
    }
}

// `Loading` é checado antes, senão a coleta que ainda não começou passaria por terminada.
// Lido depois de `isIdle`: cada alvo publica sozinho, então antes pegaria um estado parcial.
internal fun settledStateOrNull(readState: () -> UiState, isIdle: () -> Boolean): UiState? {
    if (readState() is UiState.Loading) {
        return null
    }
    if (!isIdle()) {
        return null
    }
    return readState()
}

package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.ApiUsageNotice
import com.usagemonitor.domain.entity.ApiUsageStats
import com.usagemonitor.domain.repository.AnthropicRepository
import com.usagemonitor.domain.repository.CodexRepository
import com.usagemonitor.domain.repository.DashboardCacheRepository
import com.usagemonitor.domain.repository.DeepSeekRepository
import com.usagemonitor.domain.repository.MiniMaxRepository
import com.usagemonitor.domain.usecase.GetAnthropicUsageUseCase
import com.usagemonitor.domain.usecase.GetCodexUsageUseCase
import com.usagemonitor.domain.usecase.GetDeepSeekUsageUseCase
import com.usagemonitor.domain.usecase.GetMiniMaxUsageUseCase
import com.usagemonitor.domain.usecase.SaveDashboardCacheUseCase
import com.usagemonitor.presentation.viewmodel.DashboardViewModel
import com.usagemonitor.presentation.viewmodel.UiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/** Troca de chave de API descarta a leitura da fonte (issue #709). */
class DashboardViewModelReadingDiscardTest : DashboardViewModelTestSupport() {

    private val fixedClock = object : Clock {
        override fun now(): Instant = fixedInstant
    }

    @Test
    fun `a discarded key drops the old reading and a failed fetch shows no numbers from it`() = runTest {
        val responses = ArrayDeque(
            listOf(
                Result.success(sampleAnthropicStats),
                Result.failure<ApiUsageStats>(IllegalStateException("Anthropic HTTP 503: upstream"))
            )
        )
        val viewModel = anthropicViewModel(saves = mutableListOf()) { responses.removeFirst() }

        viewModel.refresh()
        awaitConditionRealTime { (viewModel.uiState.value as? UiState.Success)?.data?.isNotEmpty() == true }
        viewModel.discardReadingAndRefresh(ApiSource.ANTHROPIC)
        settleBackgroundWork()

        assertIs<UiState.Error>(viewModel.uiState.value, "a leitura da chave anterior sobreviveu ao descarte")
        viewModel.onDestroy()
    }

    @Test
    fun `a server failure with the same key keeps the last reading`() = runTest {
        val responses = ArrayDeque(
            listOf(
                Result.success(sampleAnthropicStats),
                Result.failure<ApiUsageStats>(IllegalStateException("Anthropic HTTP 503: upstream"))
            )
        )
        val viewModel = anthropicViewModel(saves = mutableListOf()) { responses.removeFirst() }

        viewModel.refresh()
        awaitConditionRealTime { (viewModel.uiState.value as? UiState.Success)?.data?.isNotEmpty() == true }
        viewModel.refresh()
        awaitConditionRealTime { (viewModel.uiState.value as? UiState.Success)?.errors?.isNotEmpty() == true }

        val state = assertIs<UiState.Success>(viewModel.uiState.value)
        assertTrue(state.data.isNotEmpty(), "falha sem troca de chave apagou a última leitura")
        assertTrue(ApiUsageNotice.SOURCE_UNSTABLE in state.data.single().notices)
        viewModel.onDestroy()
    }

    @Test
    fun `a temporary refresh failure keeps the last reading`() = runTest {
        val responses = ArrayDeque(
            listOf(
                Result.success(sampleAnthropicStats),
                Result.failure<ApiUsageStats>(IllegalStateException("Token refresh falhou (HTTP 503): upstream"))
            )
        )
        val viewModel = anthropicViewModel(saves = mutableListOf()) { responses.removeFirst() }

        viewModel.refresh()
        awaitConditionRealTime { (viewModel.uiState.value as? UiState.Success)?.data?.isNotEmpty() == true }
        viewModel.refresh()
        awaitConditionRealTime { (viewModel.uiState.value as? UiState.Success)?.errors?.isNotEmpty() == true }

        val state = assertIs<UiState.Success>(viewModel.uiState.value)
        assertTrue(state.data.isNotEmpty(), "queda temporária da renovação apagou a última leitura")
        viewModel.onDestroy()
    }

    @Test
    fun `a rejected refresh drops the last reading`() = runTest {
        val responses = ArrayDeque(
            listOf(
                Result.success(sampleAnthropicStats),
                Result.failure<ApiUsageStats>(IllegalStateException("Token refresh falhou (HTTP 400): invalid_grant"))
            )
        )
        val viewModel = anthropicViewModel(saves = mutableListOf()) { responses.removeFirst() }

        viewModel.refresh()
        awaitConditionRealTime { (viewModel.uiState.value as? UiState.Success)?.data?.isNotEmpty() == true }
        viewModel.refresh()
        settleBackgroundWork()

        val retained = (viewModel.uiState.value as? UiState.Success)?.data.orEmpty()
        assertTrue(retained.isEmpty(), "renovação recusada manteve a leitura de uma sessão que já não vale")
        viewModel.onDestroy()
    }

    @Test
    fun `the snapshot saved after a discard no longer holds the source even when it was the only one`() = runTest {
        val saves = mutableListOf<List<ApiUsageStats>>()
        val responses = ArrayDeque(
            listOf(
                Result.success(sampleAnthropicStats),
                Result.failure<ApiUsageStats>(IllegalStateException("Anthropic HTTP 503: upstream"))
            )
        )
        val viewModel = anthropicViewModel(saves) { responses.removeFirst() }

        viewModel.refresh()
        awaitConditionRealTime { saves.isNotEmpty() }
        viewModel.discardReadingAndRefresh(ApiSource.ANTHROPIC)
        settleBackgroundWork()

        assertTrue(
            saves.last().none { stats -> stats.source == ApiSource.ANTHROPIC },
            "o retrato salvo após o descarte ainda contém a leitura da chave anterior"
        )
        viewModel.onDestroy()
    }

    @Test
    fun `a fetch started before the discard does not put the old reading back`() = runTest {
        val gate = CompletableDeferred<Result<ApiUsageStats>>()
        val calls = AtomicInteger()
        val viewModel = anthropicViewModel(saves = mutableListOf()) {
            if (calls.incrementAndGet() == 1) {
                gate.await()
            } else {
                Result.failure(IllegalStateException("Anthropic HTTP 503: upstream"))
            }
        }

        viewModel.refresh()
        awaitConditionRealTime { calls.get() == 1 }
        viewModel.discardReadingAndRefresh(ApiSource.ANTHROPIC)
        gate.complete(Result.success(sampleAnthropicStats))
        settleBackgroundWork()

        assertIs<UiState.Error>(viewModel.uiState.value, "a coleta anterior à troca reinseriu a leitura da chave antiga")
        viewModel.onDestroy()
    }

    private fun anthropicViewModel(
        saves: MutableList<List<ApiUsageStats>>,
        anthropic: suspend () -> Result<ApiUsageStats>
    ): DashboardViewModel {
        val anthropicRepo = object : AnthropicRepository {
            override suspend fun getUsage() = anthropic()
        }
        val unused = Result.failure<ApiUsageStats>(Exception("Não deve ser chamado"))
        val cacheRepo = object : DashboardCacheRepository {
            override suspend fun saveSnapshot(stats: List<ApiUsageStats>, capturedAt: Instant) {
                saves.add(stats)
            }

            override suspend fun loadSnapshot(): List<ApiUsageStats> = emptyList()
        }
        return DashboardViewModel(
            GetAnthropicUsageUseCase(anthropicRepo),
            GetMiniMaxUsageUseCase(object : MiniMaxRepository { override suspend fun getUsage() = unused }),
            GetCodexUsageUseCase(object : CodexRepository { override suspend fun getUsage() = unused }),
            GetDeepSeekUsageUseCase(object : DeepSeekRepository { override suspend fun getUsage() = unused }),
            MutableStateFlow(setOf(ApiSource.ANTHROPIC)),
            historyUseCase(mutableListOf()),
            saveDashboardCache = SaveDashboardCacheUseCase(cacheRepo),
            clock = fixedClock,
            config = manualRefreshConfig()
        )
    }
}

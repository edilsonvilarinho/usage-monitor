package com.usagemonitor.domain.usecase

import com.usagemonitor.domain.entity.CliHourlyUsageRow
import com.usagemonitor.domain.entity.CliSessionDetail
import com.usagemonitor.domain.entity.CliSessionIndexReport
import com.usagemonitor.domain.entity.CliSessionSummary
import com.usagemonitor.domain.entity.CliSessionTail
import com.usagemonitor.domain.entity.CliSessionTurn
import com.usagemonitor.domain.entity.CliToolUsage
import com.usagemonitor.domain.entity.CliUsageBreakdown
import com.usagemonitor.domain.entity.SubagentFileSignals
import com.usagemonitor.domain.entity.SubagentMeta
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.repository.CliSessionRepository
import com.usagemonitor.domain.repository.SubagentMetadataSource
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertIs

class GetCliSessionSubagentsUseCaseTest {

    @Test
    fun `agente com escrita recente conta como executando no resumo da sessao`() = kotlinx.coroutines.test.runTest {
        val now = 10_000_000L
        val repository = FakeRepository(
            detail = detailWith(
                turns = listOf(turn(seq = 1, agentId = "a1", tsMillis = now - 1_000L)),
            )
        )
        val metadata = FakeMetadata(
            mapOf("a1" to (SubagentMeta(description = "explorar") to SubagentFileSignals(now - 1_000L, false)))
        )
        val useCase = GetCliSessionSubagentsUseCase(repository, metadata, FixedClock(now))

        val result = useCase("s1").getOrThrow()

        assertEquals(1, result.agents.size)
        assertEquals(SubagentState.RUNNING, result.agents.single().state)
        assertEquals(1, result.runningCount)
        assertEquals("explorar", result.agents.single().description)
    }

    @Test
    fun `agente interrompido vira parado mesmo com escrita recente`() = kotlinx.coroutines.test.runTest {
        val now = 10_000_000L
        val repository = FakeRepository(detail = detailWith(listOf(turn(seq = 1, agentId = "a1", tsMillis = now))))
        val metadata = FakeMetadata(mapOf("a1" to (null to SubagentFileSignals(now, true))))

        val result = GetCliSessionSubagentsUseCase(repository, metadata, FixedClock(now))("s1").getOrThrow()

        assertEquals(SubagentState.STOPPED, result.agents.single().state)
        assertEquals(0, result.runningCount)
    }

    @Test
    fun `sessao sem detalhe devolve resumo vazio`() = kotlinx.coroutines.test.runTest {
        val useCase = GetCliSessionSubagentsUseCase(FakeRepository(detail = null), FakeMetadata(emptyMap()), FixedClock(0L))

        val result = useCase("ausente").getOrThrow()

        assertTrue(result.agents.isEmpty())
    }

    @Test
    fun `falha de leitura do indice propaga como falha`() = kotlinx.coroutines.test.runTest {
        val failure = IllegalStateException("indice indisponivel")
        val useCase = GetCliSessionSubagentsUseCase(
            FakeRepository(detailFailure = failure), FakeMetadata(emptyMap()), FixedClock(0L)
        )

        val result = useCase("s1")

        assertEquals(failure, result.exceptionOrNull())
    }

    @Test
    fun `falha de leitura dos metadados propaga como falha`() = kotlinx.coroutines.test.runTest {
        val failure = IllegalStateException("disco")
        val repository = FakeRepository(detail = detailWith(listOf(turn(seq = 1, agentId = "a1", tsMillis = 0L))))
        val useCase = GetCliSessionSubagentsUseCase(repository, FakeMetadata(failure = failure), FixedClock(0L))

        val result = useCase("s1")

        assertIs<IllegalStateException>(result.exceptionOrNull())
    }

    private fun detailWith(turns: List<CliSessionTurn>) = CliSessionDetail(summary = summary(), turns = turns)

    private fun summary() = CliSessionSummary(
        sessionId = "s1",
        filePath = "/tmp/s1.jsonl",
        firstTs = Instant.fromEpochMilliseconds(0L),
        lastTs = Instant.fromEpochMilliseconds(1_000L),
        primaryModel = "claude-opus-5",
        inputTokens = 0L,
        outputTokens = 0L,
        cacheReadTokens = 0L,
        cacheWrite5mTokens = 0L,
        cacheWrite1hTokens = 0L,
        costMicros = 0L,
        unpricedTurnCount = 0
    )

    private fun turn(seq: Int, agentId: String, tsMillis: Long) = CliSessionTurn(
        sessionId = "s1",
        seq = seq,
        messageId = "msg-$seq",
        ts = Instant.fromEpochMilliseconds(tsMillis),
        model = "claude-opus-5",
        isSidechain = true,
        agentId = agentId
    )
}

private class FixedClock(private val millis: Long) : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(millis)
}

private class FakeMetadata(
    private val entries: Map<String, Pair<SubagentMeta?, SubagentFileSignals?>> = emptyMap(),
    private val failure: Throwable? = null
) : SubagentMetadataSource {
    override suspend fun read(sessionId: String): Map<String, Pair<SubagentMeta?, SubagentFileSignals?>> {
        failure?.let { error -> throw error }
        return entries
    }
}

private class FakeRepository(
    private val detail: CliSessionDetail? = null,
    private val detailFailure: Throwable? = null
) : CliSessionRepository {
    override suspend fun syncIndex(): Result<CliSessionIndexReport> = Result.success(CliSessionIndexReport())
    override suspend fun getSessions(profileId: String?, sinceEpochMillis: Long?): Result<List<CliSessionSummary>> =
        Result.success(emptyList())
    override suspend fun getSessionDetail(sessionId: String): Result<CliSessionDetail?> =
        detailFailure?.let { Result.failure(it) } ?: Result.success(detail)
    override suspend fun getUsageBreakdown(profileId: String?, sinceEpochMillis: Long): Result<CliUsageBreakdown> =
        Result.success(CliUsageBreakdown())
    override suspend fun getHourlyUsage(profileId: String?, sinceEpochMillis: Long): Result<List<CliHourlyUsageRow>> =
        Result.success(emptyList())
    override suspend fun getToolUsage(profileId: String?, sinceEpochMillis: Long): Result<List<CliToolUsage>> =
        Result.success(emptyList())
    override suspend fun getSessionTails(sessionIds: Collection<String>): Result<List<CliSessionTail>> =
        Result.success(emptyList())
}

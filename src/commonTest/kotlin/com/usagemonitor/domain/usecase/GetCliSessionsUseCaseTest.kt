package com.usagemonitor.domain.usecase

import com.usagemonitor.domain.entity.CliHourlyUsageRow
import com.usagemonitor.domain.entity.CliSessionDetail
import com.usagemonitor.domain.entity.CliSessionIndexReport
import com.usagemonitor.domain.entity.CliSessionSummary
import com.usagemonitor.domain.entity.CliSessionTail
import com.usagemonitor.domain.entity.CliToolUsage
import com.usagemonitor.domain.entity.CliUsageBreakdown
import com.usagemonitor.domain.repository.CliSessionRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class GetCliSessionsUseCaseTest {

    @Test
    fun `leitura sem sincronizar nao chama syncIndex e devolve relatorio e erro nulos`() = runTest {
        val repository = FakeCliSessionRepository(
            indexResult = Result.success(CliSessionIndexReport(scannedFiles = 3))
        )

        val result = useCase(repository).invoke(syncFirst = false).getOrThrow()

        assertEquals(0, repository.syncCalls)
        assertNull(result.indexReport)
        assertNull(result.indexError)
    }

    @Test
    fun `leitura padrao sincroniza antes e devolve o relatorio do indice`() = runTest {
        val repository = FakeCliSessionRepository(
            indexResult = Result.success(CliSessionIndexReport(scannedFiles = 3))
        )

        val result = useCase(repository).invoke().getOrThrow()

        assertEquals(1, repository.syncCalls)
        assertEquals(3, result.indexReport?.scannedFiles)
    }

    private fun useCase(repository: CliSessionRepository) =
        GetCliSessionsUseCase(repository, fixedClock)

    private val fixedClock = object : Clock {
        override fun now(): Instant = Instant.fromEpochSeconds(1_790_000_000L)
    }

    /** Fake mínimo: só `syncIndex` e `getSessions` têm comportamento; o resto está fora do escopo. */
    private class FakeCliSessionRepository(
        private val indexResult: Result<CliSessionIndexReport>
    ) : CliSessionRepository {
        var syncCalls = 0
            private set

        override suspend fun syncIndex(): Result<CliSessionIndexReport> {
            syncCalls++
            return indexResult
        }

        override suspend fun getSessions(
            profileId: String?,
            sinceEpochMillis: Long?
        ): Result<List<CliSessionSummary>> =
            Result.success(listOf(CliSessionSummary(
                sessionId = "s1",
                filePath = "/sessoes/s1.jsonl",
                firstTs = Instant.fromEpochSeconds(1_790_000_000L),
                lastTs = Instant.fromEpochSeconds(1_790_000_000L)
            )))

        override suspend fun getSessionDetail(sessionId: String): Result<CliSessionDetail?> = unused()

        override suspend fun getUsageBreakdown(profileId: String?, sinceEpochMillis: Long): Result<CliUsageBreakdown> = unused()

        override suspend fun getHourlyUsage(profileId: String?, sinceEpochMillis: Long): Result<List<CliHourlyUsageRow>> = unused()

        override suspend fun getToolUsage(profileId: String?, sinceEpochMillis: Long): Result<List<CliToolUsage>> = unused()

        override suspend fun getSessionTails(sessionIds: Collection<String>): Result<List<CliSessionTail>> = unused()

        private fun unused(): Nothing = error("fora do escopo deste teste")
    }
}

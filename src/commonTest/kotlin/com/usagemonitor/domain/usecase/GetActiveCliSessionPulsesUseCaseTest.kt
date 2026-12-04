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
import com.usagemonitor.domain.repository.CliSessionRepository
import com.usagemonitor.domain.repository.SubagentMetadataSource
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val NOW = 10_000_000L

class GetActiveCliSessionPulsesUseCaseTest {

    @Test
    fun `runningAgents keeps only RUNNING agents grouped by profile in start order`() = kotlinx.coroutines.test.runTest {
        val repository = PulseSessionsRepository(
            sessions = listOf(session("s1", "conta1", subagentCount = 3), session("s2", "conta2", subagentCount = 1)),
            details = mapOf(
                "s1" to detailWith(
                    "s1",
                    listOf(
                        turn("s1", seq = 1, agentId = "a1", tsMillis = NOW - 1_000L),
                        turn("s1", seq = 2, agentId = "a0", tsMillis = NOW - 2_000L),
                        turn("s1", seq = 3, agentId = "parado", tsMillis = NOW - 3_000L)
                    )
                ),
                "s2" to detailWith("s2", listOf(turn("s2", seq = 1, agentId = "b1", tsMillis = NOW - 500L)))
            )
        )
        val metadata = PulseFakeMetadata(
            mapOf(
                "a1" to (null to SubagentFileSignals(NOW - 1_000L, false)),
                "a0" to (null to SubagentFileSignals(NOW - 2_000L, false)),
                "parado" to (null to SubagentFileSignals(NOW - 3_000L, true)),
                "b1" to (null to SubagentFileSignals(NOW - 500L, false))
            )
        )

        val activity = useCaseWith(repository, metadata).activity().getOrThrow()

        assertEquals(mapOf("conta1" to listOf("a0", "a1"), "conta2" to listOf("b1")), agentIds(activity))
    }

    @Test
    fun `a session whose detail read fails stays out and the others still count`() = kotlinx.coroutines.test.runTest {
        val repository = PulseSessionsRepository(
            sessions = listOf(session("s1", "conta1", subagentCount = 1), session("s2", "conta2", subagentCount = 1)),
            details = mapOf("s2" to detailWith("s2", listOf(turn("s2", seq = 1, agentId = "b1", tsMillis = NOW - 500L)))),
            failingSessionIds = setOf("s1")
        )
        val metadata = PulseFakeMetadata(mapOf("b1" to (null to SubagentFileSignals(NOW - 500L, false))))

        val activity = useCaseWith(repository, metadata).activity().getOrThrow()

        assertEquals(mapOf("conta2" to listOf("b1")), agentIds(activity))
    }

    @Test
    fun `without a subagent reader runningAgents stays empty and the active profiles are unchanged`() = kotlinx.coroutines.test.runTest {
        val repository = PulseSessionsRepository(sessions = listOf(session("s1", "conta1", subagentCount = 2)))

        val activity = GetActiveCliSessionPulsesUseCase(repository, PulseFixedClock(NOW)).activity().getOrThrow()

        assertTrue(activity.runningAgents.isEmpty())
        assertEquals(setOf("conta1"), activity.activeProfileIds)
    }

    private fun useCaseWith(repository: PulseSessionsRepository, metadata: PulseFakeMetadata) = GetActiveCliSessionPulsesUseCase(
        repository,
        PulseFixedClock(NOW),
        GetCliSessionSubagentsUseCase(repository, metadata, PulseFixedClock(NOW))
    )
}

private fun agentIds(activity: ActiveCliActivity): Map<String, List<String>> =
    activity.runningAgents.mapValues { (_, agents) -> agents.map { agent -> agent.agentId } }

private fun detailWith(sessionId: String, turns: List<CliSessionTurn>) =
    CliSessionDetail(summary = session(sessionId, "conta", subagentCount = 0), turns = turns)

private fun session(sessionId: String, profileId: String, subagentCount: Int) = CliSessionSummary(
    sessionId = sessionId,
    filePath = "/tmp/$sessionId.jsonl",
    profileId = profileId,
    firstTs = Instant.fromEpochMilliseconds(NOW - 60_000L),
    lastTs = Instant.fromEpochMilliseconds(NOW),
    subagentCount = subagentCount
)

private fun turn(sessionId: String, seq: Int, agentId: String, tsMillis: Long) = CliSessionTurn(
    sessionId = sessionId,
    seq = seq,
    messageId = "msg-$seq",
    ts = Instant.fromEpochMilliseconds(tsMillis),
    model = "claude-opus-5",
    isSidechain = true,
    agentId = agentId
)

private class PulseFixedClock(private val millis: Long) : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(millis)
}

private class PulseFakeMetadata(
    private val entries: Map<String, Pair<SubagentMeta?, SubagentFileSignals?>>
) : SubagentMetadataSource {
    override suspend fun read(sessionId: String): Map<String, Pair<SubagentMeta?, SubagentFileSignals?>> = entries
}

private class PulseSessionsRepository(
    private val sessions: List<CliSessionSummary>,
    private val details: Map<String, CliSessionDetail> = emptyMap(),
    private val failingSessionIds: Set<String> = emptySet()
) : CliSessionRepository {
    override suspend fun syncIndex(): Result<CliSessionIndexReport> = Result.success(CliSessionIndexReport())

    override suspend fun getSessions(profileId: String?, sinceEpochMillis: Long?): Result<List<CliSessionSummary>> =
        Result.success(sessions)

    override suspend fun getSessionDetail(sessionId: String): Result<CliSessionDetail?> =
        if (sessionId in failingSessionIds) {
            Result.failure(IllegalStateException("indice indisponivel"))
        } else {
            Result.success(details[sessionId])
        }

    override suspend fun getUsageBreakdown(profileId: String?, sinceEpochMillis: Long): Result<CliUsageBreakdown> =
        Result.success(CliUsageBreakdown())

    override suspend fun getHourlyUsage(profileId: String?, sinceEpochMillis: Long): Result<List<CliHourlyUsageRow>> =
        Result.success(emptyList())

    override suspend fun getToolUsage(profileId: String?, sinceEpochMillis: Long): Result<List<CliToolUsage>> =
        Result.success(emptyList())

    override suspend fun getSessionTails(sessionIds: Collection<String>): Result<List<CliSessionTail>> =
        Result.success(emptyList())
}

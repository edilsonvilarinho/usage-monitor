package com.usagemonitor.presentation

import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.CliSessionDetail
import com.usagemonitor.domain.entity.CliHourlyUsageRow
import com.usagemonitor.domain.entity.CliSessionIndexReport
import com.usagemonitor.domain.entity.CliSessionSummary
import com.usagemonitor.domain.entity.CliSessionTail
import com.usagemonitor.domain.entity.CliSessionTailOutcome
import com.usagemonitor.domain.entity.CliToolUsage
import com.usagemonitor.domain.entity.CliUsageBreakdown
import com.usagemonitor.domain.entity.DEFAULT_ANTHROPIC_PROFILE_ID
import com.usagemonitor.domain.entity.TeamIngestPayload
import com.usagemonitor.domain.entity.TeamIngestReceipt
import com.usagemonitor.domain.entity.TeamMemberIdentity
import com.usagemonitor.domain.entity.TeamMemberUsage
import com.usagemonitor.domain.entity.TeamPresenceReceipt
import com.usagemonitor.domain.entity.TeamUsageSnapshot
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.domain.repository.CliSessionRepository
import com.usagemonitor.domain.repository.TeamUsageRepository
import com.usagemonitor.domain.repository.TeamUsageTrendData
import com.usagemonitor.domain.usecase.GetActiveCliSessionPulsesUseCase
import com.usagemonitor.domain.usecase.GetCliSessionSubagentsUseCase
import com.usagemonitor.domain.usecase.GetActiveTeamSessionPulseUseCase
import com.usagemonitor.domain.usecase.GetStalledCliSessionsUseCase
import com.usagemonitor.domain.usecase.SyncCliSessionIndexUseCase
import com.usagemonitor.presentation.viewmodel.SessionPulseViewModel
import com.usagemonitor.presentation.viewmodel.TeamPulseTarget
import com.usagemonitor.presentation.viewmodel.sessionPulseDelayMillis
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private val NOW = Instant.parse("2026-08-13T12:00:00Z")
private const val ACTIVE_WINDOW_MILLIS = 5L * 60 * 1_000
private const val INTERVAL_MILLIS = 30_000L
private const val ACTIVE_INTERVAL_MILLIS = 10_000L

/** 65% da janela de 1M do Opus: sessão saturada. */
private const val SATURATED_CONTEXT_TOKENS = 650_000L

private val CONTA2 = UsageTargetKey(ApiSource.ANTHROPIC, "conta2")
private val DEFAULT_TARGET = UsageTargetKey(ApiSource.ANTHROPIC, DEFAULT_ANTHROPIC_PROFILE_ID)

@OptIn(ExperimentalCoroutinesApi::class)
class SessionPulseViewModelTest {

    @Test
    fun `local sessions are published by card`() = runTest {
        val repository = FakePulseCliRepository(listOf(session("a", profileId = "conta2")))
        val viewModel = buildViewModel(repository)

        viewModel.refreshOnce()

        assertEquals(setOf(CONTA2), viewModel.cliPulses.value.keys)
        assertEquals("a", viewModel.cliPulses.value.getValue(CONTA2).alerts.single().sessionId)
        viewModel.onDestroy()
    }

    /** Linha ainda não reatribuída: sem perfil, a sessão é da conta padrão. */
    @Test
    fun `a session without a profile falls back to the default account`() = runTest {
        val repository = FakePulseCliRepository(listOf(session("a", profileId = null)))
        val viewModel = buildViewModel(repository)

        viewModel.refreshOnce()

        assertEquals(setOf(DEFAULT_TARGET), viewModel.cliPulses.value.keys)
        viewModel.onDestroy()
    }

    @Test
    fun `the index is read only within the activity window`() = runTest {
        val repository = FakePulseCliRepository()
        val viewModel = buildViewModel(repository)

        viewModel.refreshOnce()

        assertNull(repository.lastProfileId)
        assertEquals(NOW.toEpochMilliseconds() - ACTIVE_WINDOW_MILLIS, repository.lastSinceEpochMillis)
        assertEquals(1, repository.syncCalls)
        viewModel.onDestroy()
    }

    @Test
    fun `a healthy machine leaves every button at rest`() = runTest {
        val repository = FakePulseCliRepository(listOf(session("a", liveContextTokens = 10_000L)))
        val viewModel = buildViewModel(repository)

        viewModel.refreshOnce()

        assertTrue(viewModel.cliPulses.value.isEmpty())
        viewModel.onDestroy()
    }

    /**
     * A sessão saudável não pisca, mas **está trabalhando**: é o que acende o
     * arco de sessão ativa da HUD. Sai da mesma leitura dos pulsos.
     */
    @Test
    fun `a healthy active session is an active target without pulsing`() = runTest {
        val repository = FakePulseCliRepository(listOf(session("a", liveContextTokens = 10_000L)))
        val viewModel = buildViewModel(repository)

        viewModel.refreshOnce()

        assertTrue(viewModel.cliPulses.value.isEmpty())
        assertEquals(
            setOf(UsageTargetKey(ApiSource.ANTHROPIC, "conta2")),
            viewModel.activeTargets.value
        )
        viewModel.onDestroy()
    }

    /**
     * O índice lido acima é só do Claude CLI: uma execução do Codex nunca acendia
     * o arco do anel dele. Ela chega pela sonda própria e soma ao conjunto.
     */
    @Test
    fun `a running codex turn is an active target next to the claude sessions`() = runTest {
        val repository = FakePulseCliRepository(listOf(session("a", liveContextTokens = 10_000L)))
        var running = true
        val viewModel = buildViewModel(repository, codexActivity = { Result.success(running) })

        viewModel.refreshOnce()
        assertEquals(
            setOf(UsageTargetKey(ApiSource.ANTHROPIC, "conta2"), UsageTargetKey.forSource(ApiSource.CODEX)),
            viewModel.activeTargets.value
        )

        running = false
        viewModel.refreshOnce()
        assertEquals(setOf(UsageTargetKey(ApiSource.ANTHROPIC, "conta2")), viewModel.activeTargets.value)
        viewModel.onDestroy()
    }

    /** Uma leitura do Codex que falha não apaga o arco: o banco pode estar ocupado num instante. */
    @Test
    fun `a failed codex read keeps the previous verdict`() = runTest {
        val repository = FakePulseCliRepository(emptyList())
        var result: Result<Boolean> = Result.success(true)
        val viewModel = buildViewModel(repository, codexActivity = { result })

        viewModel.refreshOnce()
        result = Result.failure(IllegalStateException("database is locked"))
        viewModel.refreshOnce()

        assertEquals(setOf(UsageTargetKey.forSource(ApiSource.CODEX)), viewModel.activeTargets.value)
        viewModel.onDestroy()
    }

    @Test
    fun `team pulses come from the configured accounts`() = runTest {
        val teamRepository = FakePulseTeamRepository(
            TeamUsageSnapshot(
                members = listOf(
                    TeamMemberUsage(
                        deviceId = "device-1",
                        alias = "SUETONIO",
                        hostName = "devmachine",
                        sessions = listOf(session("t1"))
                    )
                )
            )
        )
        val viewModel = buildViewModel(
            repository = FakePulseCliRepository(),
            teamRepository = teamRepository,
            teamTargets = listOf(TeamPulseTarget(profileId = "conta2", accountKey = "acc-uuid"))
        )

        viewModel.refreshOnce()

        assertEquals(listOf("acc-uuid"), teamRepository.requestedAccounts)
        val alert = viewModel.teamPulses.value.getValue(CONTA2).alerts.single()
        assertEquals("SUETONIO", alert.memberAlias)
        assertEquals("devmachine", alert.machineLabel)
        viewModel.onDestroy()
    }

    @Test
    fun `without team targets the team buttons are cleared`() = runTest {
        val viewModel = buildViewModel(
            repository = FakePulseCliRepository(),
            teamRepository = FakePulseTeamRepository(),
            teamTargets = emptyList()
        )

        viewModel.refreshOnce()

        assertTrue(viewModel.teamPulses.value.isEmpty())
        viewModel.onDestroy()
    }

    /**
     * Um soluço de rede não pode apagar o aviso; um servidor fora do ar por
     * minutos também não pode mantê-lo aceso para sempre. Quem resolve os dois é
     * o envelhecimento do pulso.
     */
    @Test
    fun `a failed team reading keeps the previous pulse until it ages out`() = runTest {
        val clock = MutableTestClock(NOW)
        val teamRepository = FakePulseTeamRepository(
            TeamUsageSnapshot(
                members = listOf(
                    TeamMemberUsage(deviceId = "device-1", alias = "SUETONIO", sessions = listOf(session("t1")))
                )
            )
        )
        val recorder = RecordingBreadcrumbRecorder()
        val viewModel = buildViewModel(
            repository = FakePulseCliRepository(),
            teamRepository = teamRepository,
            teamTargets = listOf(TeamPulseTarget(profileId = "conta2", accountKey = "acc-uuid")),
            clock = clock,
            breadcrumbs = recorder
        )

        viewModel.refreshOnce()
        assertTrue(viewModel.teamPulses.value.containsKey(CONTA2))

        teamRepository.fetchResult = Result.failure(IllegalStateException("servidor fora do ar"))
        clock.current = NOW + 1.minutes
        viewModel.refreshOnce()
        assertTrue(viewModel.teamPulses.value.containsKey(CONTA2))
        assertEquals(
            listOf("ler semáforo de sessões do time falhou: IllegalStateException: servidor fora do ar"),
            recorder.messages
        )

        teamRepository.fetchResult = Result.success(TeamUsageSnapshot())
        clock.current = NOW + 2.minutes
        viewModel.refreshOnce()
        teamRepository.fetchResult = Result.failure(IllegalStateException("servidor fora do ar"))
        clock.current = NOW + 3.minutes
        viewModel.refreshOnce()
        assertEquals(2, recorder.messages.size)

        clock.current = NOW + 6.minutes
        viewModel.refreshOnce()
        assertTrue(viewModel.teamPulses.value.isEmpty())
        viewModel.onDestroy()
    }

    /**
     * A parte local não pode parar com a janela minimizada: é dela que sai o
     * alerta de sessão saturada, cujo destinatário é justamente quem não está
     * olhando a tela.
     */
    @Test
    fun `a hidden window keeps the local pass and suspends the team read`() = runTest {
        val repository = FakePulseCliRepository(listOf(session("a", profileId = "conta2")))
        val teamRepository = FakePulseTeamRepository()
        val isAppVisible = MutableStateFlow(false)
        val viewModel = buildViewModel(
            repository = repository,
            teamRepository = teamRepository,
            teamTargets = listOf(TeamPulseTarget(profileId = "conta2", accountKey = "acc-1")),
            isAppVisible = isAppVisible,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            autoStart = true
        )

        runCurrent()
        assertEquals(1, repository.syncCalls)
        assertEquals(setOf(CONTA2), viewModel.cliPulses.value.keys)
        assertTrue(teamRepository.requestedAccounts.isEmpty())

        // Sessão ativa: a próxima passada cai em 10 s, não em 30 s.
        isAppVisible.value = true
        advanceTimeBy(ACTIVE_INTERVAL_MILLIS)
        runCurrent()

        assertEquals(2, repository.syncCalls)
        assertEquals(listOf("acc-1"), teamRepository.requestedAccounts)
        viewModel.onDestroy()
    }

    @Test
    fun `destroying the view model stops the loop`() = runTest {
        val repository = FakePulseCliRepository()
        val viewModel = buildViewModel(
            repository = repository,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            autoStart = true
        )

        runCurrent()
        val callsBeforeDestroy = repository.syncCalls
        viewModel.onDestroy()

        advanceTimeBy(INTERVAL_MILLIS * 3)
        runCurrent()

        assertEquals(callsBeforeDestroy, repository.syncCalls)
    }

    /** Com sessão CLI ativa o laço relê em 10 s, para a lua aparecer sem esperar 30 s. */
    @Test
    fun `with an active session the next pass comes after 10 seconds`() = runTest {
        val repository = FakePulseCliRepository(listOf(session("a", liveContextTokens = 10_000L)))
        val viewModel = buildViewModel(
            repository = repository,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            autoStart = true
        )

        try {
            runCurrent()
            assertEquals(1, repository.syncCalls)

            advanceTimeBy(ACTIVE_INTERVAL_MILLIS)
            runCurrent()
            assertEquals(2, repository.syncCalls)
        } finally {
            viewModel.onDestroy()
        }
    }

    /** Sem sessão ativa a cadência continua a de 30 s. */
    @Test
    fun `without an active session the next pass waits the idle 30 seconds`() = runTest {
        val repository = FakePulseCliRepository()
        val viewModel = buildViewModel(
            repository = repository,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            autoStart = true
        )

        try {
            runCurrent()
            assertEquals(1, repository.syncCalls)

            advanceTimeBy(ACTIVE_INTERVAL_MILLIS)
            runCurrent()
            assertEquals(1, repository.syncCalls)

            advanceTimeBy(INTERVAL_MILLIS - ACTIVE_INTERVAL_MILLIS)
            runCurrent()
            assertEquals(2, repository.syncCalls)
        } finally {
            viewModel.onDestroy()
        }
    }

    /** Pedido de atualização acorda o laço: a passada acontece sem esperar o `delay`. */
    @Test
    fun `a refresh request runs the next pass without waiting for the delay`() = runTest {
        val repository = FakePulseCliRepository()
        val viewModel = buildViewModel(
            repository = repository,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            autoStart = true
        )

        try {
            runCurrent()
            assertEquals(1, repository.syncCalls)

            viewModel.requestRefresh()
            runCurrent()
            assertEquals(2, repository.syncCalls)
        } finally {
            viewModel.onDestroy()
        }
    }

    /** Pedidos feitos durante uma passada viram uma passada extra só. */
    @Test
    fun `several refresh requests coalesce into a single extra pass`() = runTest {
        // Standard: a retomada do laço espera o runCurrent, como um pedido que chega durante a passada.
        val repository = FakePulseCliRepository()
        val viewModel = buildViewModel(
            repository = repository,
            dispatcher = StandardTestDispatcher(testScheduler),
            autoStart = true
        )

        try {
            runCurrent()
            viewModel.requestRefresh()
            viewModel.requestRefresh()
            viewModel.requestRefresh()
            runCurrent()
            assertEquals(2, repository.syncCalls)

            runCurrent()
            assertEquals(2, repository.syncCalls)
        } finally {
            viewModel.onDestroy()
        }
    }

    /** O pedido não quebra a cadência: a passada seguinte ainda cai em 30 s sem sessão ativa. */
    @Test
    fun `a refresh request keeps the idle cadence of 30 seconds`() = runTest {
        val repository = FakePulseCliRepository()
        val viewModel = buildViewModel(
            repository = repository,
            dispatcher = UnconfinedTestDispatcher(testScheduler),
            autoStart = true
        )

        try {
            runCurrent()
            viewModel.requestRefresh()
            runCurrent()
            assertEquals(2, repository.syncCalls)

            advanceTimeBy(INTERVAL_MILLIS - 1)
            runCurrent()
            assertEquals(2, repository.syncCalls)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(3, repository.syncCalls)
        } finally {
            viewModel.onDestroy()
        }
    }

    /** Laço parado: o pedido não faz nada e não inicia passada alguma. */
    @Test
    fun `a refresh request does nothing when the loop is not running`() = runTest {
        val repository = FakePulseCliRepository()
        val viewModel = buildViewModel(repository, dispatcher = UnconfinedTestDispatcher(testScheduler))

        viewModel.requestRefresh()
        runCurrent()

        assertEquals(0, repository.syncCalls)
        viewModel.onDestroy()
    }

    @Test
    fun `the pulse delay follows whether the pass saw an active session`() {
        assertEquals(
            ACTIVE_INTERVAL_MILLIS,
            sessionPulseDelayMillis(hasActiveSession = true, idleMillis = INTERVAL_MILLIS, activeMillis = ACTIVE_INTERVAL_MILLIS)
        )
        assertEquals(
            INTERVAL_MILLIS,
            sessionPulseDelayMillis(hasActiveSession = false, idleMillis = INTERVAL_MILLIS, activeMillis = ACTIVE_INTERVAL_MILLIS)
        )
    }

    /**
     * O laço roda de 30 em 30 segundos. Sem a deduplicação uma leitura quebrada
     * escreveria 120 passos por hora e expulsaria da trilha tudo o que explica o
     * defeito que se está investigando.
     */
    @Test
    fun `a repeated read failure is recorded once, not once per tick`() = runTest {
        val repository = FakePulseCliRepository()
        repository.sessionsFailure = IllegalStateException("banco travado")
        val recorder = RecordingBreadcrumbRecorder()
        val viewModel = buildViewModel(repository, breadcrumbs = recorder)

        repeat(4) { viewModel.refreshOnce() }

        assertEquals(
            listOf("ler semáforo de sessões falhou: IllegalStateException: banco travado"),
            recorder.messages
        )
        viewModel.onDestroy()
    }

    /** Voltou a funcionar e quebrou de novo: são duas falhas, e a trilha diz isso. */
    @Test
    fun `a failure after a recovery is recorded again`() = runTest {
        val repository = FakePulseCliRepository()
        repository.sessionsFailure = IllegalStateException("banco travado")
        val recorder = RecordingBreadcrumbRecorder()
        val viewModel = buildViewModel(repository, breadcrumbs = recorder)

        viewModel.refreshOnce()
        repository.sessionsFailure = null
        viewModel.refreshOnce()
        repository.sessionsFailure = IllegalStateException("banco travado")
        viewModel.refreshOnce()

        assertEquals(2, recorder.messages.size, recorder.messages.toString())
        viewModel.onDestroy()
    }

    @Test
    fun `a session whose last request went unanswered is published`() = runTest {
        val stale = session("a", lastTs = NOW - 3.hours)
        val repository = FakePulseCliRepository(listOf(stale))
        repository.tails = mapOf(
            "a" to CliSessionTail(
                sessionId = "a",
                outcome = CliSessionTailOutcome.PENDING_REQUEST,
                lastRequestAt = NOW - 3.hours
            )
        )
        val viewModel = buildViewModel(repository, detectStalled = true)

        viewModel.refreshOnce()

        val stalled = viewModel.stalledSessions.value.single()
        assertEquals("a", stalled.sessionId)
        assertEquals(3.hours.inWholeMilliseconds, stalled.pendingMillis)
    }

    /** Sessão com turno recente não é candidata: o corte poupa a leitura da cauda. */
    @Test
    fun `a session with a recent turn is never asked about`() = runTest {
        val repository = FakePulseCliRepository(listOf(session("a")))
        val viewModel = buildViewModel(repository, detectStalled = true)

        viewModel.refreshOnce()

        assertTrue(viewModel.stalledSessions.value.isEmpty())
        assertEquals(emptyList(), repository.lastTailSessionIds ?: emptyList<String>())
    }

    /** Leitura que falha mantém a lista: apagar faria o aviso piscar à toa. */
    @Test
    fun `a failed tail read keeps the previous list`() = runTest {
        val stale = session("a", lastTs = NOW - 3.hours)
        val repository = FakePulseCliRepository(listOf(stale))
        repository.tails = mapOf(
            "a" to CliSessionTail("a", CliSessionTailOutcome.PENDING_REQUEST, lastRequestAt = NOW - 3.hours)
        )
        val viewModel = buildViewModel(repository, detectStalled = true)
        viewModel.refreshOnce()
        assertEquals(1, viewModel.stalledSessions.value.size)

        repository.tailsFailure = IllegalStateException("disco ocupado")
        viewModel.refreshOnce()

        assertEquals(1, viewModel.stalledSessions.value.size)
    }

    @Test
    fun `the threshold comes from the provider at every pass`() = runTest {
        val stale = session("a", lastTs = NOW - 40.minutes)
        val repository = FakePulseCliRepository(listOf(stale))
        repository.tails = mapOf(
            "a" to CliSessionTail("a", CliSessionTailOutcome.PENDING_REQUEST, lastRequestAt = NOW - 40.minutes)
        )

        val strict = buildViewModel(repository, detectStalled = true)
        strict.refreshOnce()
        assertTrue(strict.stalledSessions.value.isEmpty())

        val lenient = buildViewModel(
            repository,
            detectStalled = true,
            stallThresholdMillis = 30L * 60 * 1_000
        )
        lenient.refreshOnce()
        assertEquals(1, lenient.stalledSessions.value.size)
    }

    /** Sem o caso de uso a detecção some, e o resto do semáforo segue igual. */
    @Test
    fun `detection stays off when the use case is absent`() = runTest {
        val stale = session("a", lastTs = NOW - 3.hours)
        val repository = FakePulseCliRepository(listOf(stale))
        repository.tails = mapOf(
            "a" to CliSessionTail("a", CliSessionTailOutcome.PENDING_REQUEST, lastRequestAt = NOW - 3.hours)
        )
        val viewModel = buildViewModel(repository)

        viewModel.refreshOnce()

        assertTrue(viewModel.stalledSessions.value.isEmpty())
        assertNull(repository.lastTailSessionIds)
    }

    @Test
    fun `running agents are published per account and a failed read keeps the previous ones`() = kotlinx.coroutines.test.runTest {
        val repository = FakePulseCliRepository(listOf(session("a").copy(subagentCount = 1)))
        repository.details = mapOf("a" to agentDetail("a"))
        val viewModel = buildViewModel(repository, subagents = subagentsOf(repository))
        val key = com.usagemonitor.domain.entity.UsageTargetKey(com.usagemonitor.domain.entity.ApiSource.ANTHROPIC, "conta2")

        viewModel.refreshOnce()

        assertEquals(listOf("agente-1"), viewModel.runningAgents.value.getValue(key).map { agent -> agent.agentId })

        repository.sessionsFailure = IllegalStateException("indice indisponivel")
        viewModel.refreshOnce()

        assertEquals(listOf("agente-1"), viewModel.runningAgents.value.getValue(key).map { agent -> agent.agentId })
    }

    /** Uma sessão com um subagente de turno único, escrito no instante `NOW`. */
    private fun agentDetail(sessionId: String): com.usagemonitor.domain.entity.CliSessionDetail =
        com.usagemonitor.domain.entity.CliSessionDetail(
            summary = session(sessionId),
            turns = listOf(
                com.usagemonitor.domain.entity.CliSessionTurn(
                    sessionId = sessionId,
                    seq = 1,
                    messageId = "msg-1",
                    ts = NOW,
                    model = "claude-opus-5",
                    isSidechain = true,
                    agentId = "agente-1"
                )
            )
        )

    private fun subagentsOf(repository: FakePulseCliRepository): com.usagemonitor.domain.usecase.GetCliSessionSubagentsUseCase =
        com.usagemonitor.domain.usecase.GetCliSessionSubagentsUseCase(
            repository,
            FakePulseSubagentMetadata(NOW.toEpochMilliseconds()),
            MutableTestClock(NOW)
        )

    private fun buildViewModel(
        repository: FakePulseCliRepository,
        teamRepository: FakePulseTeamRepository = FakePulseTeamRepository(),
        teamTargets: List<TeamPulseTarget> = emptyList(),
        isAppVisible: MutableStateFlow<Boolean> = MutableStateFlow(true),
        clock: Clock = MutableTestClock(NOW),
        dispatcher: kotlinx.coroutines.CoroutineDispatcher = UnconfinedTestDispatcher(),
        autoStart: Boolean = false,
        breadcrumbs: com.usagemonitor.domain.repository.BreadcrumbRecorder =
            com.usagemonitor.domain.repository.NoOpBreadcrumbRecorder,
        detectStalled: Boolean = false,
        stallThresholdMillis: Long = 2L * 60 * 60 * 1_000,
        codexActivity: (suspend (Long) -> Result<Boolean>)? = null,
        subagents: GetCliSessionSubagentsUseCase? = null
    ): SessionPulseViewModel {
        return SessionPulseViewModel(
            getCliPulses = GetActiveCliSessionPulsesUseCase(repository, clock, subagents),
            getTeamPulse = GetActiveTeamSessionPulseUseCase(teamRepository, clock),
            syncCliSessionIndex = SyncCliSessionIndexUseCase(repository),
            getStalledSessions = if (detectStalled) GetStalledCliSessionsUseCase(repository, clock) else null,
            stallThresholdProvider = { stallThresholdMillis },
            teamTargetsProvider = { teamTargets },
            isAppVisible = isAppVisible,
            intervalMillis = INTERVAL_MILLIS,
            dispatcher = dispatcher,
            clock = clock,
            autoStart = autoStart,
            breadcrumbs = breadcrumbs,
            codexActivity = codexActivity
        )
    }

    private fun session(
        sessionId: String,
        profileId: String? = "conta2",
        liveContextTokens: Long = SATURATED_CONTEXT_TOKENS,
        lastTs: Instant = NOW
    ): CliSessionSummary {
        return CliSessionSummary(
            sessionId = sessionId,
            filePath = "/tmp/$sessionId.jsonl",
            profileId = profileId,
            cwd = "/home/dev/$sessionId",
            firstTs = NOW - 30.minutes,
            lastTs = lastTs,
            primaryModel = "claude-opus-5",
            liveContextTokens = liveContextTokens,
            liveContextModel = "claude-opus-5"
        )
    }
}

/** Um subagente `agente-1` com escrita em `lastWriteMillis` e sem interrupção. */
private class FakePulseSubagentMetadata(private val lastWriteMillis: Long) : com.usagemonitor.domain.repository.SubagentMetadataSource {
    override suspend fun read(
        sessionId: String
    ): Map<String, Pair<com.usagemonitor.domain.entity.SubagentMeta?, com.usagemonitor.domain.entity.SubagentFileSignals?>> =
        mapOf("agente-1" to (null to com.usagemonitor.domain.entity.SubagentFileSignals(lastWriteMillis, false)))
}

private class MutableTestClock(var current: Instant) : Clock {
    override fun now(): Instant = current
}

private class FakePulseCliRepository(
    var sessions: List<CliSessionSummary> = emptyList()
) : CliSessionRepository {

    var syncCalls: Int = 0
    var lastSinceEpochMillis: Long? = null
    var lastProfileId: String? = null

    /** Não nulo faz a leitura do índice falhar; ver o teste de trilha do semáforo. */
    var sessionsFailure: Throwable? = null

    var tails: Map<String, CliSessionTail> = emptyMap()
    var tailsFailure: Throwable? = null
    var lastTailSessionIds: List<String>? = null

    override suspend fun syncIndex(): Result<CliSessionIndexReport> {
        syncCalls++
        return Result.success(CliSessionIndexReport())
    }

    override suspend fun getSessions(
        profileId: String?,
        sinceEpochMillis: Long?
    ): Result<List<CliSessionSummary>> {
        lastProfileId = profileId
        lastSinceEpochMillis = sinceEpochMillis
        return sessionsFailure?.let { failure -> Result.failure(failure) }
            ?: Result.success(sessions)
    }

    /** Detalhe por sessão, lido pela leitura de subagentes do semáforo. */
    var details: Map<String, CliSessionDetail> = emptyMap()

    override suspend fun getSessionDetail(sessionId: String): Result<CliSessionDetail?> {
        return Result.success(details[sessionId])
    }

    override suspend fun getUsageBreakdown(
        profileId: String?,
        sinceEpochMillis: Long
    ): Result<CliUsageBreakdown> {
        return Result.success(CliUsageBreakdown())
    }

    override suspend fun getHourlyUsage(
        profileId: String?,
        sinceEpochMillis: Long
    ): Result<List<CliHourlyUsageRow>> {
        return Result.success(emptyList())
    }

    override suspend fun getToolUsage(
        profileId: String?,
        sinceEpochMillis: Long
    ): Result<List<CliToolUsage>> {
        return Result.success(emptyList())
    }

    override suspend fun getSessionTails(sessionIds: Collection<String>): Result<List<CliSessionTail>> {
        lastTailSessionIds = sessionIds.toList()
        tailsFailure?.let { failure -> return Result.failure(failure) }
        return Result.success(sessionIds.mapNotNull { sessionId -> tails[sessionId] })
    }
}

private class FakePulseTeamRepository(
    var snapshot: TeamUsageSnapshot = TeamUsageSnapshot()
) : TeamUsageRepository {

    var fetchResult: Result<TeamUsageSnapshot>? = null
    val requestedAccounts = mutableListOf<String>()

    override suspend fun fetch(accountKey: String, cutoffMillis: Long?): Result<TeamUsageSnapshot> {
        requestedAccounts += accountKey
        return fetchResult ?: Result.success(snapshot)
    }

    override suspend fun push(payload: TeamIngestPayload): Result<TeamIngestReceipt> {
        return Result.success(TeamIngestReceipt())
    }

    override suspend fun fetchSessionDetail(
        accountKey: String,
        deviceId: String,
        sessionId: String
    ): Result<CliSessionDetail?> {
        return Result.success(null)
    }

    override suspend fun touchPresence(
        accountKey: String,
        member: TeamMemberIdentity
    ): Result<TeamPresenceReceipt> {
        return Result.success(TeamPresenceReceipt())
    }

    override suspend fun checkConnection(): Result<Unit> {
        return Result.success(Unit)
    }

    override suspend fun fetchTrend(accountKey: String, days: Int): Result<TeamUsageTrendData?> {
        return Result.success(null)
    }
}

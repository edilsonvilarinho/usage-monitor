package com.usagemonitor.presentation.viewmodel

import com.usagemonitor.domain.entity.breadcrumbFailureReasonOf
import com.usagemonitor.domain.repository.BreadcrumbRecorder
import com.usagemonitor.domain.repository.NoOpBreadcrumbRecorder
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.DEFAULT_STALL_THRESHOLD_MILLIS
import com.usagemonitor.domain.entity.SessionPulse
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.domain.entity.StalledCliSession
import com.usagemonitor.domain.entity.UsageTargetKey
import com.usagemonitor.domain.usecase.GetActiveCliSessionPulsesUseCase
import com.usagemonitor.domain.usecase.GetActiveTeamSessionPulseUseCase
import com.usagemonitor.domain.usecase.GetStalledCliSessionsUseCase
import com.usagemonitor.domain.usecase.SyncCliSessionIndexUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.Instant

/** Conta do time que um perfil local representa, para a leitura do semáforo. */
data class TeamPulseTarget(
    val profileId: String,
    /** `accountUuid` da conta — a mesma chave que agrupa as máquinas no servidor. */
    val accountKey: String
)

/**
 * Semáforo de saúde das sessões em curso, para os botões dos cards do dashboard.
 *
 * Uma passada lê o índice local (todas as contas de uma vez) e, quando a
 * integração está ligada, o servidor de time de cada conta participante. O
 * resultado é publicado por [UsageTargetKey] porque é assim que o grid de cards
 * indexa tudo.
 *
 * Com a janela minimizada a passada continua, mas **só na parte local**: a
 * leitura do índice é do próprio disco e alimenta o alerta de sessão saturada,
 * que existe justamente para chegar a quem não está olhando a tela. O que fica
 * suspenso é a leitura do time — uma requisição por conta a cada intervalo sem
 * ninguém para ver o pisca. Os pulsos de time guardados envelhecem mesmo assim,
 * senão voltariam acesos ao restaurar a janela.
 *
 * Uma leitura que falha **não apaga** o pulso anterior: um soluço de rede
 * deixaria o botão piscando de forma intermitente sem que nada tivesse mudado nas
 * sessões. O valor antigo envelhece sozinho porque toda publicação passa por
 * [SessionPulse.prunedAt] — passados os minutos da janela de atividade ele se
 * esvazia por conta própria.
 */
class SessionPulseViewModel(
    private val getCliPulses: GetActiveCliSessionPulsesUseCase,
    private val getTeamPulse: GetActiveTeamSessionPulseUseCase,
    /**
     * Atualiza o índice antes de ler. `null` desliga — a passada passa a enxergar
     * apenas o que outro laço já indexou.
     */
    private val syncCliSessionIndex: SyncCliSessionIndexUseCase? = null,
    /**
     * Sessões sem resposta há tempo demais. `null` desliga a detecção — a
     * instalação passa a se comportar como antes dela existir.
     */
    private val getStalledSessions: GetStalledCliSessionsUseCase? = null,
    /**
     * Limiar corrente da detecção, lido a cada passada.
     *
     * Provider e não valor fixo pelo mesmo motivo de [teamTargetsProvider]: a
     * escolha vive nas preferências e muda sem recriar o view model.
     */
    private val stallThresholdProvider: () -> Long = { DEFAULT_STALL_THRESHOLD_MILLIS },
    /** Contas participantes do time; vazio zera os pulsos do botão de time. */
    private val teamTargetsProvider: () -> List<TeamPulseTarget> = { emptyList() },
    private val isAppVisible: StateFlow<Boolean> = MutableStateFlow(true),
    private val intervalMillis: Long = DEFAULT_INTERVAL_MILLIS,
    /** Cadência com sessão CLI ativa: a janela do semáforo pede releitura mais rápida. */
    private val activeIntervalMillis: Long = DEFAULT_ACTIVE_INTERVAL_MILLIS,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clock: Clock = Clock.System,
    autoStart: Boolean = true,
    /** Trilha do relatório de bug; ver [BreadcrumbRecorder]. */
    private val breadcrumbs: BreadcrumbRecorder = NoOpBreadcrumbRecorder,
    /**
     * O Codex está trabalhando agora, pelo relógio em milissegundos. `null`
     * desliga. O índice lido acima é só do Claude CLI, e sem isto uma execução do
     * Codex nunca acendia o arco de sessão ativa do anel dele.
     */
    private val codexActivity: (suspend (Long) -> Result<Boolean>)? = null
) {
    private val viewModelScope = CoroutineScope(SupervisorJob() + dispatcher)
    private var loopJob: Job? = null

    /** `CONFLATED`: vários pedidos seguidos ficam em um só, e o laço atende uma passada extra. */
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)

    private val _cliPulses = MutableStateFlow<Map<UsageTargetKey, SessionPulse>>(emptyMap())

    /** Sessões desta máquina, por card. Chave ausente significa botão normal. */
    val cliPulses: StateFlow<Map<UsageTargetKey, SessionPulse>> = _cliPulses.asStateFlow()

    private val _runningAgents = MutableStateFlow<Map<UsageTargetKey, List<SubagentSummary>>>(emptyMap())

    /** Subagentes em execução, por conta. Ausência significa nenhum. */
    val runningAgents: StateFlow<Map<UsageTargetKey, List<SubagentSummary>>> = _runningAgents.asStateFlow()

    private val _activeTargets = MutableStateFlow<Set<UsageTargetKey>>(emptySet())

    /**
     * Contas desta máquina com turno nos últimos 5 min, com ou sem atenção.
     *
     * É o que acende o arco de sessão ativa da HUD. Não é [cliPulses]: aquele só
     * guarda o que merece o pisca (`ATTENTION`/`SATURATED`), e uma sessão
     * saudável trabalhando não produzia sinal nenhum. Sai da **mesma** leitura, e
     * leitura que falha mantém o conjunto anterior, como os pulsos.
     */
    val activeTargets: StateFlow<Set<UsageTargetKey>> = _activeTargets.asStateFlow()

    private val _teamPulses = MutableStateFlow<Map<UsageTargetKey, SessionPulse>>(emptyMap())

    /** Sessões de todo o time na conta do card, incluindo as desta máquina. */
    val teamPulses: StateFlow<Map<UsageTargetKey, SessionPulse>> = _teamPulses.asStateFlow()

    private val _stalledSessions = MutableStateFlow<List<StalledCliSession>>(emptyList())

    /**
     * Sessões desta máquina cujo último pedido ficou sem resposta.
     *
     * Vive neste laço, e não num próprio, porque a passada local continua rodando
     * com a janela minimizada — que é exatamente o destinatário do aviso: quem
     * deixou automação rodando e não está olhando a tela.
     */
    val stalledSessions: StateFlow<List<StalledCliSession>> = _stalledSessions.asStateFlow()

    /** Deduplica falha por conta; um polling de 30s não pode lotar o relatório. */
    private val lastTeamPulseFailures = mutableMapOf<String, String>()

    init {
        if (autoStart) {
            start()
        }
    }

    /** Idempotente: chamar com o laço rodando não abre um segundo. */
    fun start() {
        if (loopJob?.isActive == true) {
            return
        }
        loopJob = viewModelScope.launch {
            while (true) {
                // Pedido já pendente é atendido por esta passada: não vira outra.
                refreshRequests.tryReceive()
                refreshOnce(includeTeam = isAppVisible.value)
                // Espera o intervalo, ou acorda antes se [requestRefresh] pedir uma passada.
                withTimeoutOrNull(
                    sessionPulseDelayMillis(
                        hasActiveSession = _activeTargets.value.isNotEmpty(),
                        idleMillis = intervalMillis,
                        activeMillis = activeIntervalMillis
                    )
                ) {
                    refreshRequests.receive()
                }
            }
        }
    }

    fun onDestroy() {
        loopJob?.cancel()
        loopJob = null
        viewModelScope.cancel()
    }

    /**
     * Pede uma passada já, sem esperar o `delay`. Seguro de qualquer thread; com o
     * laço parado não faz nada. Pedidos durante uma passada viram uma passada extra só.
     */
    fun requestRefresh() {
        if (loopJob?.isActive != true) {
            return
        }
        refreshRequests.trySend(Unit)
    }

    /**
     * Uma passada. `internal` para o teste dispensar o laço.
     *
     * [includeTeam] falso pula a ida ao servidor e apenas envelhece o que já
     * estava publicado.
     */
    internal suspend fun refreshOnce(includeTeam: Boolean = true) {
        // Sem indexar aqui a latência do semáforo seria a do laço de background
        // (10min), não a deste laço: a leitura só enxerga turno já indexado.
        // Falha de indexação não impede a leitura do que já está no índice.
        syncCliSessionIndex?.invoke()

        val now = clock.now()
        refreshCliPulses(now)
        refreshStalledSessions()
        if (includeTeam) {
            refreshTeamPulses(now)
        } else {
            ageTeamPulses(now)
        }
    }

    /** Envelhece sem ler: o que passou da janela de atividade some sozinho. */
    private fun ageTeamPulses(now: Instant) {
        val aged = _teamPulses.value.prunedAt(now)
        if (aged != _teamPulses.value) {
            _teamPulses.value = aged
        }
    }

    private suspend fun refreshCliPulses(now: Instant) {
        val result = getCliPulses.activity()

        // Este laço roda de 30 em 30 segundos: sem a deduplicação, uma leitura
        // quebrada escreveria 120 passos por hora e expulsaria da trilha tudo o
        // que explica o defeito. A anotação sai na PRIMEIRA falha e só volta a
        // sair se o motivo mudar ou se a leitura voltar a funcionar antes de
        // falhar de novo.
        //
        // Um `var` simples basta e não há corrida: quem chama isto é o laço
        // único de [start], sempre na mesma coroutine.
        val failure = result.exceptionOrNull()
        if (failure == null) {
            lastCliPulseFailure = null
        } else {
            val reason = breadcrumbFailureReasonOf(failure)
            if (reason != lastCliPulseFailure) {
                lastCliPulseFailure = reason
                breadcrumbs.recordFailure("ler semáforo de sessões", failure)
            }
        }

        // Leitura falhou: mantém o mapa anterior, que envelhece no `prunedAt`.
        val activity = result.getOrNull()
        val pulses = activity?.pulses
            ?.mapKeys { (profileId, _) -> UsageTargetKey(ApiSource.ANTHROPIC, profileId) }
            ?: _cliPulses.value

        _cliPulses.value = pulses.prunedAt(now)

        // Mesma regra do semáforo: leitura que falha mantém os agentes da passada anterior.
        _runningAgents.value = activity?.runningAgents
            ?.mapKeys { (profileId, _) -> UsageTargetKey(ApiSource.ANTHROPIC, profileId) }
            ?: _runningAgents.value

        // Leitura que falha mantém o valor anterior, de cada lado separadamente.
        val codexKey = UsageTargetKey.forSource(ApiSource.CODEX)
        val claudeTargets = activity?.activeProfileIds
            ?.map { profileId -> UsageTargetKey(ApiSource.ANTHROPIC, profileId) }
            ?.toSet()
            ?: (_activeTargets.value - codexKey)
        codexActivity?.invoke(now.toEpochMilliseconds())?.onSuccess { active -> codexActive = active }
        _activeTargets.value = if (codexActive) claudeTargets + codexKey else claudeTargets
    }

    /** Último veredito do Codex; uma leitura que falha não o apaga. */
    private var codexActive = false

    /** Ver [refreshCliPulses]: motivo da última falha anotada, para não repeti-la. */
    private var lastCliPulseFailure: String? = null

    /**
     * Leitura que falha **mantém** a lista anterior, como o pulso: a cauda de um
     * transcript pode estar sendo escrita neste instante, e apagar a lista faria o
     * aviso piscar sem nada ter mudado nas sessões. O valor antigo não envelhece
     * sozinho aqui — quem o descarta é o teto de idade do próprio detector.
     */
    private suspend fun refreshStalledSessions() {
        val useCase = getStalledSessions ?: return

        val result = useCase(stallThresholdProvider())

        // Mesma deduplicação da trilha do semáforo: 120 passadas por hora e uma
        // leitura quebrada expulsariam da trilha tudo o que explica o defeito.
        val failure = result.exceptionOrNull()
        if (failure == null) {
            lastStalledFailure = null
        } else {
            val reason = breadcrumbFailureReasonOf(failure)
            if (reason != lastStalledFailure) {
                lastStalledFailure = reason
                breadcrumbs.recordFailure("ler sessões sem resposta", failure)
            }
        }

        val stalled = result.getOrNull() ?: return
        if (stalled != _stalledSessions.value) {
            _stalledSessions.value = stalled
        }
    }

    /** Ver [refreshStalledSessions]. */
    private var lastStalledFailure: String? = null

    private suspend fun refreshTeamPulses(now: Instant) {
        val targets = teamTargetsProvider()
        val activeAccounts = targets.mapTo(mutableSetOf()) { target -> target.accountKey }
        lastTeamPulseFailures.keys.retainAll(activeAccounts)
        if (targets.isEmpty()) {
            if (_teamPulses.value.isNotEmpty()) {
                _teamPulses.value = emptyMap()
            }
            return
        }

        val previous = _teamPulses.value
        val updated = mutableMapOf<UsageTargetKey, SessionPulse>()
        for (target in targets) {
            val key = UsageTargetKey(ApiSource.ANTHROPIC, target.profileId)
            val result = getTeamPulse(target.accountKey)
            val failure = result.exceptionOrNull()
            if (failure == null) {
                lastTeamPulseFailures.remove(target.accountKey)
            } else {
                val reason = breadcrumbFailureReasonOf(failure)
                if (reason != lastTeamPulseFailures[target.accountKey]) {
                    lastTeamPulseFailures[target.accountKey] = reason
                    breadcrumbs.recordFailure("ler semáforo de sessões do time", failure)
                }
            }
            val pulse = result.getOrNull() ?: previous[key] ?: SessionPulse.EMPTY
            updated[key] = pulse
        }
        _teamPulses.value = updated.prunedAt(now)
    }

    companion object {
        /**
         * Cadência da passada.
         *
         * A janela avaliada é de minutos, então meio minuto é precisão de sobra —
         * e mantém o tráfego para o servidor de time no mesmo patamar do envio,
         * que já roda de 30 em 30 segundos.
         */
        const val DEFAULT_INTERVAL_MILLIS = 30_000L

        /** Cadência enquanto há sessão CLI ativa; sem sessão, vale `DEFAULT_INTERVAL_MILLIS`. */
        const val DEFAULT_ACTIVE_INTERVAL_MILLIS = 10_000L
    }
}

/** Espera até a próxima passada: a cadência ativa quando a última passada viu sessão CLI. */
internal fun sessionPulseDelayMillis(hasActiveSession: Boolean, idleMillis: Long, activeMillis: Long): Long = if (hasActiveSession) activeMillis else idleMillis

/** Envelhece cada pulso e descarta os que ficaram vazios. */
private fun Map<UsageTargetKey, SessionPulse>.prunedAt(now: Instant): Map<UsageTargetKey, SessionPulse> {
    return mapValues { (_, pulse) -> pulse.prunedAt(now) }
        .filterValues { pulse -> pulse.isPulsing }
}

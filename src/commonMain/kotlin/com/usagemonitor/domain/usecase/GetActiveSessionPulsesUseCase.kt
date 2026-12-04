package com.usagemonitor.domain.usecase

import com.usagemonitor.domain.entity.ACTIVE_SESSION_WINDOW_MILLIS
import com.usagemonitor.domain.entity.CliSessionSummary
import com.usagemonitor.domain.entity.DEFAULT_ANTHROPIC_PROFILE_ID
import com.usagemonitor.domain.entity.SessionPulse
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.SubagentSummary
import com.usagemonitor.domain.entity.mergeSessionPulses
import com.usagemonitor.domain.entity.toSessionPulse
import com.usagemonitor.domain.repository.CliSessionRepository
import com.usagemonitor.domain.repository.TeamUsageRepository
import kotlin.time.Clock

/**
 * Sessões desta máquina com interação nos últimos minutos, por conta Anthropic.
 *
 * Uma consulta só para todas as contas: o índice já devolve o `profileId` de cada
 * linha, e uma leitura por card multiplicaria o mesmo `SELECT` pelo número de
 * contas configuradas.
 *
 * Não sincroniza o índice — ao contrário de [GetCliSessionsUseCase]. Quem
 * sincroniza é o ViewModel, que precisa serializar a passada com os outros laços
 * que tocam o mesmo banco.
 */
class GetActiveCliSessionPulsesUseCase(
    private val repository: CliSessionRepository,
    private val clock: Clock = Clock.System,
    private val getCliSessionSubagents: GetCliSessionSubagentsUseCase? = null
) {
    suspend operator fun invoke(): Result<Map<String, SessionPulse>> {
        return activity().map { active -> active.pulses }
    }

    /**
     * A mesma leitura, devolvendo também **quem teve turno** na janela — com ou
     * sem veredito de atenção. O pisca só existe em `ATTENTION`/`SATURATED`, mas o
     * arco de sessão ativa da HUD acende para qualquer sessão viva; ler de novo só
     * para essa pergunta seria um segundo `SELECT` idêntico a cada 30s.
     */
    suspend fun activity(): Result<ActiveCliActivity> {
        val now = clock.now()
        val cutoffMillis = now.toEpochMilliseconds() - ACTIVE_SESSION_WINDOW_MILLIS

        return repository.getSessions(profileId = null, sinceEpochMillis = cutoffMillis).map { sessions ->
            val byProfile = sessions.groupBy { session -> session.profileId ?: DEFAULT_ANTHROPIC_PROFILE_ID }
            ActiveCliActivity(
                pulses = byProfile
                    .mapValues { (_, profileSessions) -> profileSessions.toSessionPulse(now) }
                    .filterValues { pulse -> pulse.isPulsing },
                activeProfileIds = byProfile.keys,
                runningAgents = runningAgentsOf(sessions)
            )
        }
    }

    /** Subagentes em execução por conta; falha de uma sessão a deixa de fora. Ordem: conta, início, id. */
    private suspend fun runningAgentsOf(sessions: List<CliSessionSummary>): Map<String, List<SubagentSummary>> {
        val reader = getCliSessionSubagents ?: return emptyMap()
        val byProfile = sortedMapOf<String, MutableList<SubagentSummary>>()
        for (session in sessions) {
            if (session.subagentCount <= 0) continue
            val agents = reader(session.sessionId).getOrNull()?.agents ?: continue
            val running = agents.filter { agent -> agent.state == SubagentState.RUNNING }
            if (running.isEmpty()) continue
            val profileId = session.profileId ?: DEFAULT_ANTHROPIC_PROFILE_ID
            byProfile.getOrPut(profileId) { mutableListOf() }.addAll(running)
        }
        return byProfile.mapValues { (_, profileAgents) ->
            profileAgents.sortedWith(compareBy({ agent -> agent.startMillis }, { agent -> agent.agentId }))
        }
    }
}

/** As contas com turno nos últimos 5 min e, entre elas, as que merecem o pisca. */
data class ActiveCliActivity(
    val pulses: Map<String, SessionPulse>,
    val activeProfileIds: Set<String>,
    val runningAgents: Map<String, List<SubagentSummary>> = emptyMap()
)

/**
 * Sessões de todo o time com interação nos últimos minutos, numa conta.
 *
 * Inclui as sessões desta máquina: o botão do time mostra a conta inteira, e
 * esconder a própria linha faria o número da tela discordar do semáforo.
 */
class GetActiveTeamSessionPulseUseCase(
    private val repository: TeamUsageRepository,
    private val clock: Clock = Clock.System
) {
    suspend operator fun invoke(accountKey: String): Result<SessionPulse> {
        val now = clock.now()
        val cutoffMillis = now.toEpochMilliseconds() - ACTIVE_SESSION_WINDOW_MILLIS

        return repository.fetch(accountKey, cutoffMillis).map { snapshot ->
            snapshot.members
                .map { member ->
                    member.sessions.toSessionPulse(
                        now = now,
                        memberAlias = member.alias,
                        machineLabel = member.machineLabel
                    )
                }
                .mergeSessionPulses()
        }
    }
}

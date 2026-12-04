package com.usagemonitor.domain

import com.usagemonitor.domain.entity.ACTIVE_SESSION_WINDOW_MILLIS
import com.usagemonitor.domain.entity.CliSessionTurn
import com.usagemonitor.domain.entity.SubagentFileSignals
import com.usagemonitor.domain.entity.SubagentMeta
import com.usagemonitor.domain.entity.SubagentState
import com.usagemonitor.domain.entity.cliSessionSubagentsOf
import com.usagemonitor.domain.entity.subagentStateOf
import com.usagemonitor.domain.repository.SubagentMetadataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlin.time.Instant

private const val BASE_MILLIS = 1_750_000_000_000L
private const val PRICED_MODEL = "claude-opus-4-6"
private const val UNPRICED_MODEL = "modelo-sem-tarifa"
private const val NOW_MILLIS = BASE_MILLIS + 90_000L + ACTIVE_SESSION_WINDOW_MILLIS

private typealias MetadataEntry = Pair<SubagentMeta?, SubagentFileSignals?>

private fun turn(
    agentId: String?,
    seq: Int,
    offsetMillis: Long,
    model: String? = PRICED_MODEL,
    input: Long = 0L,
    output: Long = 0L,
    cacheRead: Long = 0L,
    cacheWrite5m: Long = 0L
) = CliSessionTurn(
    sessionId = "sessao-1",
    seq = seq,
    messageId = "msg-$seq",
    ts = Instant.fromEpochMilliseconds(BASE_MILLIS + offsetMillis),
    model = model,
    isSidechain = agentId != null,
    inputTokens = input,
    outputTokens = output,
    cacheReadTokens = cacheRead,
    cacheWrite5mTokens = cacheWrite5m,
    agentId = agentId
)

private class FakeSubagentMetadataSource(
    private val entries: Map<String, MetadataEntry>
) : SubagentMetadataSource {
    override suspend fun read(sessionId: String): Map<String, MetadataEntry> = entries
}

/** Fixture: uma thread principal com dois turnos e três subagentes com estados distintos. */
private object Fixture {
    val mainTurns = listOf(
        turn(agentId = null, seq = 1, offsetMillis = 0L, input = 500L),
        turn(agentId = null, seq = 2, offsetMillis = 60_000L, input = 500L)
    )

    /** a1: dois turnos, concluído pelo meta. */
    val a1Turns = listOf(
        turn(agentId = "a1", seq = 3, offsetMillis = 10_000L, input = 100L, output = 50L, cacheRead = 1_000L, cacheWrite5m = 200L),
        turn(agentId = "a1", seq = 4, offsetMillis = 70_000L, input = 10L, output = 20L, cacheRead = 5_000L)
    )

    /** a2: um turno priced e um sem tarifa; sem meta, mtime exatamente no corte de 5 min. */
    val a2Turns = listOf(
        turn(agentId = "a2", seq = 5, offsetMillis = 20_000L, input = 1L, output = 1L),
        turn(agentId = "a2", seq = 6, offsetMillis = 30_000L, model = UNPRICED_MODEL, input = 2L, output = 2L)
    )

    /** a3: um turno, interrompido pelo usuário. */
    val a3Turns = listOf(
        turn(agentId = "a3", seq = 7, offsetMillis = 40_000L, input = 3L)
    )

    val allTurns = mainTurns + a1Turns + a2Turns + a3Turns

    val metadata: Map<String, MetadataEntry> = mapOf(
        "a1" to (SubagentMeta(description = "explorar código", agentType = "Explore", model = PRICED_MODEL, finished = true) to null),
        "a2" to (null to SubagentFileSignals(lastWriteMillis = BASE_MILLIS + 90_000L, interrupted = false)),
        "a3" to (null to SubagentFileSignals(lastWriteMillis = BASE_MILLIS + 15_000L, interrupted = true))
    )
}

class CliSubagentsTest {

    @Test
    fun `finished verdadeiro vence qualquer sinal de arquivo`() {
        assertEquals(
            SubagentState.FINISHED,
            subagentStateOf(finished = true, interrupted = true, lastWriteMillis = 0L, nowMillis = NOW_MILLIS)
        )
    }

    @Test
    fun `interrompido sem finished vira parado mesmo com escrita recente`() {
        assertEquals(
            SubagentState.STOPPED,
            subagentStateOf(finished = null, interrupted = true, lastWriteMillis = NOW_MILLIS, nowMillis = NOW_MILLIS)
        )
    }

    @Test
    fun `escrita recente sem finished e executando`() {
        assertEquals(
            SubagentState.RUNNING,
            subagentStateOf(finished = null, interrupted = false, lastWriteMillis = NOW_MILLIS - 1_000L, nowMillis = NOW_MILLIS)
        )
        assertEquals(
            SubagentState.RUNNING,
            subagentStateOf(finished = false, interrupted = false, lastWriteMillis = NOW_MILLIS - 1_000L, nowMillis = NOW_MILLIS)
        )
    }

    /** Exatamente no corte de 5 min ainda é RUNNING; um milissegundo depois é STOPPED. */
    @Test
    fun `corte de cinco minutos e exclusivo para parado`() {
        assertEquals(
            SubagentState.RUNNING,
            subagentStateOf(finished = null, interrupted = false, lastWriteMillis = 0L, nowMillis = ACTIVE_SESSION_WINDOW_MILLIS)
        )
        assertEquals(
            SubagentState.STOPPED,
            subagentStateOf(finished = null, interrupted = false, lastWriteMillis = 0L, nowMillis = ACTIVE_SESSION_WINDOW_MILLIS + 1L)
        )
    }

    @Test
    fun `resumo por agente soma turnos tokens custo e contexto maximo`() {
        val result = cliSessionSubagentsOf(Fixture.allTurns, Fixture.metadata, NOW_MILLIS)
        val a1 = result.agents.first { agent -> agent.agentId == "a1" }

        assertEquals(2, a1.turnCount)
        assertEquals(6_380L, a1.totalTokens)
        assertEquals(Fixture.a1Turns.sumOf { turn -> turn.costMicros ?: 0L }, a1.costMicros)
        assertTrue(a1.costMicros > 0L, "custo do agente com tarifa conhecida nao pode ser zero")
        assertEquals(0, a1.unpricedTurnCount)
        assertEquals(5_000L, a1.maxContextTokens)
        assertEquals("explorar código", a1.description)
        assertEquals("Explore", a1.agentType)
        assertEquals(PRICED_MODEL, a1.model)
        assertEquals(BASE_MILLIS + 10_000L, a1.startMillis)
        assertEquals(BASE_MILLIS + 70_000L, a1.endMillis)
        assertEquals(60_000L, a1.activeMillis)
        assertEquals(SubagentState.FINISHED, a1.state)
    }

    /** Sem tarifa o turno não vira custo zero: entra em `unpricedTurnCount`, e o custo soma só o que tem preço. */
    @Test
    fun `modelo sem tarifa fica contado e nao vira custo zero`() {
        val result = cliSessionSubagentsOf(Fixture.allTurns, Fixture.metadata, NOW_MILLIS)
        val a2 = result.agents.first { agent -> agent.agentId == "a2" }

        assertEquals(2, a2.turnCount)
        assertEquals(1, a2.unpricedTurnCount)
        assertEquals(Fixture.a2Turns[0].costMicros ?: 0L, a2.costMicros)
        assertEquals(6L, a2.totalTokens)
        assertEquals(10_000L, a2.activeMillis)
    }

    /** Sem meta a descrição fica nula e o modelo cai para o do último turno com modelo. */
    @Test
    fun `sem meta os campos opcionais ficam nulos e o modelo vem do turno`() {
        val result = cliSessionSubagentsOf(Fixture.allTurns, Fixture.metadata, NOW_MILLIS)
        val a2 = result.agents.first { agent -> agent.agentId == "a2" }

        assertEquals(null, a2.description)
        assertEquals(null, a2.agentType)
        assertEquals(UNPRICED_MODEL, a2.model)
        assertEquals(BASE_MILLIS + 20_000L, a2.startMillis)
        assertEquals(BASE_MILLIS + 30_000L, a2.endMillis)
    }

    /** Mtime exatamente no corte de 5 min ainda é executando. */
    @Test
    fun `estado de cada agente segue o sinal de arquivo`() {
        val result = cliSessionSubagentsOf(Fixture.allTurns, Fixture.metadata, NOW_MILLIS)
        val states = result.agents.associate { agent -> agent.agentId to agent.state }

        assertEquals(
            mapOf(
                "a1" to SubagentState.FINISHED,
                "a2" to SubagentState.RUNNING,
                "a3" to SubagentState.STOPPED
            ),
            states
        )
    }

    /** Turnos da thread principal não viram agente nem entram no tempo dos agentes. */
    @Test
    fun `turnos da thread principal ficam fora dos agentes`() {
        val result = cliSessionSubagentsOf(Fixture.allTurns, Fixture.metadata, NOW_MILLIS)

        assertEquals(3, result.agents.size)
        assertEquals(setOf("a1", "a2", "a3"), result.agents.map { agent -> agent.agentId }.toSet())
        assertEquals(2, result.agents.first { agent -> agent.agentId == "a1" }.turnCount)
    }

    @Test
    fun `sessao soma tempo da principal dos agentes parede e executando`() {
        val result = cliSessionSubagentsOf(Fixture.allTurns, Fixture.metadata, NOW_MILLIS)

        // Principal: intervalo de 60 s entre os dois turnos.
        assertEquals(60_000L, result.mainActiveMillis)
        // Agentes: a1 60 s + a2 10 s + a3 0 s.
        assertEquals(70_000L, result.agentsActiveMillis)
        // Parede: da primeira mensagem da sessão (principal, 0 s) à última (70 s).
        assertEquals(70_000L, result.wallMillis)
        assertEquals(1, result.runningCount)
    }

    @Test
    fun `parede cobre a principal que comeca antes e termina depois dos agentes`() {
        val turns = listOf(
            turn(agentId = null, seq = 1, offsetMillis = 0L),
            turn(agentId = "a1", seq = 2, offsetMillis = 10_000L),
            turn(agentId = "a1", seq = 3, offsetMillis = 70_000L),
            turn(agentId = null, seq = 4, offsetMillis = 120_000L)
        )
        val result = cliSessionSubagentsOf(turns, emptyMap(), NOW_MILLIS)

        // Sessão vai de 0 s a 120 s; o agente de 10 s a 70 s fica dentro desse intervalo.
        assertEquals(120_000L, result.wallMillis)
    }

    /** Duas leituras iguais, mesmo com a entrada embaralhada, dão a mesma lista. */
    @Test
    fun `ordem dos agentes e total por inicio e depois agentId`() {
        val tie = listOf(
            turn(agentId = "b-agent", seq = 1, offsetMillis = 20_000L),
            turn(agentId = "a-agent", seq = 2, offsetMillis = 20_000L),
            turn(agentId = "c-agent", seq = 3, offsetMillis = 5_000L)
        )
        val direct = cliSessionSubagentsOf(tie, emptyMap(), NOW_MILLIS)
        val reversed = cliSessionSubagentsOf(tie.reversed(), emptyMap(), NOW_MILLIS)

        assertEquals(listOf("c-agent", "a-agent", "b-agent"), direct.agents.map { agent -> agent.agentId })
        assertEquals(direct, reversed)
    }

    @Test
    fun `sem turnos de agente o resultado e vazio e zerado`() {
        val result = cliSessionSubagentsOf(Fixture.mainTurns, emptyMap(), NOW_MILLIS)

        assertTrue(result.agents.isEmpty(), "sem agentId nao ha subagente")
        assertEquals(0L, result.agentsActiveMillis)
        // Sem agente, a parede ainda é o intervalo dos turnos da principal (0 s a 60 s).
        assertEquals(60_000L, result.wallMillis)
        assertEquals(0, result.runningCount)
        assertEquals(60_000L, result.mainActiveMillis)
    }

    @Test
    fun `porta entrega o mapa de metadados para o calculo`() = runTest {
        val source = FakeSubagentMetadataSource(Fixture.metadata)

        val result = cliSessionSubagentsOf(Fixture.allTurns, source.read("sessao-1"), NOW_MILLIS)

        assertEquals(3, result.agents.size)
        assertEquals(1, result.runningCount)
    }

    /** `lastWriteMillis` vem do mtime do arquivo; sem arquivo cai no fim do último turno. */
    @Test
    fun `lastWriteMillis usa o mtime do arquivo e cai no fim do ultimo turno`() {
        val result = cliSessionSubagentsOf(Fixture.allTurns, Fixture.metadata, NOW_MILLIS)

        // a1 sem arquivo: fim do último turno (70 s).
        assertEquals(
            BASE_MILLIS + 70_000L,
            result.agents.first { agent -> agent.agentId == "a1" }.lastWriteMillis
        )
        // a2 com arquivo: mtime em 90 s, não o fim do último turno (30 s).
        assertEquals(
            BASE_MILLIS + 90_000L,
            result.agents.first { agent -> agent.agentId == "a2" }.lastWriteMillis
        )
    }
}

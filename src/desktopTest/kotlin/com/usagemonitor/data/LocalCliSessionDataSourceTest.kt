package com.usagemonitor.data

import com.usagemonitor.data.datasource.LocalCliSessionDataSource
import com.usagemonitor.domain.entity.CliProjectRoot
import com.usagemonitor.domain.entity.CliSessionTailOutcome
import com.usagemonitor.domain.entity.SYNTHETIC_MODEL_ID
import com.usagemonitor.domain.entity.activeTimeMillisOf
import com.usagemonitor.domain.entity.cliSessionSubagentsOf
import kotlinx.coroutines.test.runTest
import kotlin.time.Instant
import java.io.File
import java.sql.DriverManager
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val PROFILE_A = "default"
private const val PROFILE_B = "conta2"

private val LEGACY_FILES_TABLE_SQL = """
    CREATE TABLE cli_session_files (
      path TEXT PRIMARY KEY,
      last_modified INTEGER NOT NULL,
      size_bytes INTEGER NOT NULL,
      last_offset INTEGER NOT NULL DEFAULT 0
    );
"""

private val LEGACY_SESSIONS_TABLE_SQL = """
    CREATE TABLE cli_sessions (
      session_id TEXT PRIMARY KEY,
      file_path TEXT NOT NULL,
      cwd TEXT,
      git_branch TEXT,
      first_ts INTEGER NOT NULL DEFAULT 0,
      last_ts INTEGER NOT NULL DEFAULT 0,
      primary_model TEXT,
      turn_count INTEGER NOT NULL DEFAULT 0,
      input_tokens INTEGER NOT NULL DEFAULT 0,
      output_tokens INTEGER NOT NULL DEFAULT 0,
      cache_read_tokens INTEGER NOT NULL DEFAULT 0,
      cache_write_5m_tokens INTEGER NOT NULL DEFAULT 0,
      cache_write_1h_tokens INTEGER NOT NULL DEFAULT 0,
      cost_micros INTEGER NOT NULL DEFAULT 0,
      unpriced_turns INTEGER NOT NULL DEFAULT 0,
      hidden INTEGER NOT NULL DEFAULT 0
    );
"""

class LocalCliSessionDataSourceTest {

    @Test
    fun `indexes a simple session`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 100L, cacheReadTokens = 1_000L),
                assistantLine("session-a", "msg-2", "2026-08-01T10:05:00Z", outputTokens = 200L, cacheReadTokens = 2_000L)
            )

            val report = dataSource.syncIndex()

            assertEquals(1, report.scannedFiles)
            assertEquals(1, report.updatedFiles)
            assertEquals(0, report.skippedLines)

            val sessions = dataSource.readSessions()
            assertEquals(1, sessions.size)

            val session = sessions.single()
            assertEquals("session-a", session.sessionId)
            assertEquals(2, session.turnCount)
            assertEquals(300L, session.outputTokens)
            assertEquals(3_000L, session.cacheReadTokens)
            assertEquals("claude-opus-5", session.primaryModel)
            assertEquals("usage-monitor", session.projectName)
            assertEquals("main", session.gitBranch)
            assertFalse(session.stale)
            assertTrue(session.isCostComplete)
        }
    }

    @Test
    fun `unchanged file is skipped on the second pass`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(root, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))

            dataSource.syncIndex()
            val second = dataSource.syncIndex()

            assertEquals(1, second.scannedFiles)
            assertEquals(0, second.updatedFiles)
        }
    }

    @Test
    fun `incremental pass reads only the appended delta`() = runTest {
        withFixture { root, dataSource ->
            val first = assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 100L)
            val second = assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", outputTokens = 100L)
            val file = writeTranscript(root, "session-a", first, second)

            dataSource.syncIndex()

            // Corrompe o trecho já consumido mantendo o mesmo tamanho em bytes e
            // acrescenta uma linha válida. Se a segunda passada relesse do início,
            // essas linhas apareceriam como ignoradas.
            val corruptedPrefix = "x".repeat(first.length) + "\n" + "x".repeat(second.length) + "\n"
            val third = assistantLine("session-a", "msg-3", "2026-08-01T10:02:00Z", outputTokens = 100L)
            file.writeText(corruptedPrefix + third + "\n")

            val report = dataSource.syncIndex()

            assertEquals(1, report.updatedFiles)
            assertEquals(0, report.skippedLines)
            assertEquals(3, dataSource.readSessions().single().turnCount)
        }
    }

    @Test
    fun `partial trailing line is only consumed once complete`() = runTest {
        withFixture { root, dataSource ->
            val complete = assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z")
            val partial = assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z")
            val file = writeTranscript(root, "session-a", complete)
            // Sessão em escrita: última linha ainda sem `\n`.
            file.appendText(partial.dropLast(20))

            dataSource.syncIndex()
            assertEquals(1, dataSource.readSessions().single().turnCount)

            file.writeText(complete + "\n" + partial + "\n")
            dataSource.syncIndex()

            assertEquals(2, dataSource.readSessions().single().turnCount)
        }
    }

    @Test
    fun `corrupted line is skipped without breaking the session`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
                """{"type":"assistant","message":{"usage":{"input_tokens":""",
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z")
            )

            val report = dataSource.syncIndex()

            assertEquals(1, report.skippedLines)
            assertEquals(2, dataSource.readSessions().single().turnCount)
        }
    }

    @Test
    fun `duplicated message id is counted once`() = runTest {
        withFixture { root, dataSource ->
            val line = assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 500L)
            writeTranscript(root, "session-a", line, line)

            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            assertEquals(1, session.turnCount)
            assertEquals(500L, session.outputTokens)
        }
    }

    @Test
    fun `growing output of the same message keeps the largest value`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:02Z", outputTokens = 100L),
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:10Z", outputTokens = 300L)
            )

            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            assertEquals(1, session.turnCount)
            assertEquals(300L, session.outputTokens)
        }
    }

    @Test
    fun `growing output split across incremental reads keeps the largest value`() = runTest {
        withFixture { root, dataSource ->
            val first = assistantLine("session-a", "msg-1", "2026-08-01T10:00:02Z", outputTokens = 100L)
            val file = writeTranscript(root, "session-a", first)
            dataSource.syncIndex()

            file.appendText(assistantLine("session-a", "msg-1", "2026-08-01T10:00:10Z", outputTokens = 300L) + "\n")
            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            assertEquals(1, session.turnCount)
            assertEquals(300L, session.outputTokens)
        }
    }

    @Test
    fun `throughput runs from the request to the last line of the response`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                userLine("session-a", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:02Z", outputTokens = 50L),
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:10Z", outputTokens = 400L)
            )

            dataSource.syncIndex()

            val throughput = assertNotNull(dataSource.readSessions().single().throughput)
            assertEquals(400L, throughput.outputTokens)
            assertEquals(10_000L, throughput.generationMillis)
            assertEquals(40.0, throughput.tokensPerSecond)
        }
    }

    @Test
    fun `turn without a known request has no throughput`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:02Z", outputTokens = 400L)
            )

            dataSource.syncIndex()

            assertNull(dataSource.readSessions().single().throughput)
        }
    }

    @Test
    fun `response longer than the turn gap cutoff is not measured`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                userLine("session-a", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-1", "2026-08-01T11:00:00Z", outputTokens = 400L)
            )

            dataSource.syncIndex()

            assertNull(dataSource.readSessions().single().throughput)
        }
    }

    @Test
    fun `cost uses the model of each turn`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", model = "claude-opus-5", outputTokens = 1_000_000L),
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", model = "claude-sonnet-5", outputTokens = 1_000_000L),
                assistantLine("session-a", "msg-3", "2026-08-01T10:02:00Z", model = "claude-opus-5", outputTokens = 1_000_000L)
            )

            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            // 25,00 + 10,00 + 25,00 USD. A fórmula Sonnet fixa do legado daria 45,00.
            assertEquals(60_000_000L, session.costMicros)
            assertEquals("claude-opus-5", session.primaryModel)
        }
    }

    @Test
    fun `model breakdown splits the session by model with and without a window`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", model = "claude-opus-5", outputTokens = 1_000_000L),
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", model = "claude-sonnet-5", outputTokens = 1_000_000L),
                assistantLine("session-a", "msg-3", "2026-08-01T10:02:00Z", model = "claude-opus-5", outputTokens = 1_000_000L)
            )

            dataSource.syncIndex()

            // Sem janela o corte sai da consulta própria; com janela, do acumulador.
            // Os dois caminhos têm de dar o mesmo corte (#445).
            val total = dataSource.readSessions().single().modelBreakdown
            val windowed = dataSource.readSessions(
                profileId = null,
                sinceEpochMillis = Instant.parse("2026-08-01T00:00:00Z").toEpochMilliseconds()
            ).single().modelBreakdown
            assertEquals(total, windowed)
            assertEquals(listOf("claude-opus-5", "claude-sonnet-5"), total.map { bucket -> bucket.label })
            assertEquals(listOf(2, 1), total.map { bucket -> bucket.turnCount })
            assertEquals(listOf(50_000_000L, 10_000_000L), total.map { bucket -> bucket.costMicros })
        }
    }

    @Test
    fun `unknown model is counted as unpriced`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", model = "claude-opus-5", outputTokens = 1_000_000L),
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", model = "gpt-5-codex", outputTokens = 1_000_000L)
            )

            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            assertEquals(1, session.unpricedTurnCount)
            assertFalse(session.isCostComplete)
            assertEquals(25_000_000L, session.costMicros)
        }
    }

    @Test
    fun `truncated file is reindexed from scratch`() = runTest {
        withFixture { root, dataSource ->
            val file = writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z"),
                assistantLine("session-a", "msg-3", "2026-08-01T10:02:00Z")
            )
            dataSource.syncIndex()

            file.writeText(assistantLine("session-b", "msg-9", "2026-08-02T10:00:00Z") + "\n")
            dataSource.syncIndex()

            val sessions = dataSource.readSessions()
            assertEquals(1, sessions.size)
            assertEquals("session-b", sessions.single().sessionId)
            assertEquals(1, sessions.single().turnCount)
        }
    }

    @Test
    fun `non assistant lines are ignored`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                """{"type":"user","sessionId":"session-a","message":{"role":"user","content":"oi"}}""",
                """{"type":"file-history-snapshot","sessionId":"session-a"}""",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z")
            )

            val report = dataSource.syncIndex()

            assertEquals(0, report.skippedLines)
            assertEquals(1, dataSource.readSessions().single().turnCount)
        }
    }

    @Test
    fun `sidechain turns are flagged in the detail`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", isSidechain = true)
            )
            dataSource.syncIndex()

            val detail = assertNotNull(dataSource.readSession("session-a"))
            assertEquals(2, detail.turns.size)
            assertFalse(detail.turns[0].isSidechain)
            assertTrue(detail.turns[1].isSidechain)
        }
    }

    @Test
    fun `subagent turn keeps its agentId and main turn has none`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", isSidechain = true, agentId = "agent-abc")
            )
            dataSource.syncIndex()

            val detail = assertNotNull(dataSource.readSession("session-a"))
            assertNull(detail.turns[0].agentId)
            assertEquals("agent-abc", detail.turns[1].agentId)
        }
    }

    @Test
    fun `index records schema version 5`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val databaseFile = File(tempDir, "cli-sessions.db")
        try {
            val projectsRoot = File(tempDir, "projects").also { it.mkdirs() }
            withDataSource(projectsRoot, databaseFile) { dataSource -> dataSource.syncIndex() }

            val version = DriverManager.getConnection("jdbc:sqlite:" + databaseFile.absolutePath).use { connection ->
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT value FROM cli_index_meta WHERE key = 'schema_version'").use { rows ->
                        assertTrue(rows.next())
                        rows.getString(1)
                    }
                }
            }
            assertEquals("5", version)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `raising the index to version 5 fills agentId of turns indexed before it`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val root = File(tempDir, "projects").also { it.mkdirs() }
        val databaseFile = File(tempDir, "cli.db")
        writeTranscript(
            root,
            "session-a",
            assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
            assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", isSidechain = true, agentId = "agent-abc")
        )

        withDataSource(root, databaseFile) { dataSource -> dataSource.syncIndex() }

        // Base da versão 4: o turno de subagente entrou sem agent_id e o arquivo não mudou.
        executeSql(
            databaseFile,
            "UPDATE cli_turns SET agent_id = NULL;",
            "UPDATE cli_index_meta SET value = '4' WHERE key = 'schema_version';"
        )

        withDataSource(root, databaseFile) { dataSource ->
            dataSource.syncIndex()

            val detail = assertNotNull(dataSource.readSession("session-a"))
            assertEquals(2, detail.turns.size)
            assertEquals("agent-abc", detail.turns[1].agentId)
        }
        tempDir.deleteRecursively()
    }

    @Test
    fun `active time sums only the gaps under the cutoff`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
                // 3 min: dentro do corte, entra.
                assistantLine("session-a", "msg-2", "2026-08-01T10:03:00Z"),
                // 57 min: é o usuário fora do teclado, não tempo de sessão.
                assistantLine("session-a", "msg-3", "2026-08-01T11:00:00Z"),
                // 2 min: entra.
                assistantLine("session-a", "msg-4", "2026-08-01T11:02:00Z")
            )
            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            assertEquals(5L * 60 * 1_000, session.activeMillis)
        }
    }

    @Test
    fun `active time in SQL matches the domain function over the same turns`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-2", "2026-08-01T10:04:30Z"),
                assistantLine("session-a", "msg-3", "2026-08-01T10:09:00Z"),
                assistantLine("session-a", "msg-4", "2026-08-01T14:00:00Z"),
                assistantLine("session-a", "msg-5", "2026-08-01T14:00:45Z"),
                assistantLine("session-a", "msg-6", "2026-08-01T14:03:00Z", isSidechain = true)
            )
            dataSource.syncIndex()

            // A consulta é `activeTimeMillisOf` escrita em SQL. A equivalência é
            // afirmada aqui, e não deduzida da semelhança entre os dois textos:
            // divergência significa dois donos do corte de 5 min.
            val detail = assertNotNull(dataSource.readSession("session-a"))
            val expected = activeTimeMillisOf(detail.turns.filter { turn -> !turn.isSidechain })

            assertEquals(expected, dataSource.readSessions().single().activeMillis)
        }
    }

    @Test
    fun `subagent count and active time in SQL match the domain function over the same turns`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-2", "2026-08-01T10:04:30Z"),
                assistantLine("session-a", "msg-3", "2026-08-01T10:09:00Z"),
                assistantLine("session-a", "msg-4", "2026-08-01T10:01:00Z", isSidechain = true, agentId = "agent-a1"),
                assistantLine("session-a", "msg-5", "2026-08-01T10:01:20Z", isSidechain = true, agentId = "agent-a1"),
                assistantLine("session-a", "msg-6", "2026-08-01T10:02:00Z", isSidechain = true, agentId = "agent-a1"),
                assistantLine("session-a", "msg-7", "2026-08-01T10:05:00Z", isSidechain = true, agentId = "agent-b2"),
                assistantLine("session-a", "msg-8", "2026-08-01T10:20:00Z", isSidechain = true, agentId = "agent-b2"),
                assistantLine("session-a", "msg-9", "2026-08-01T10:03:00Z", isSidechain = true)
            )
            writeTranscript(root, "session-b", assistantLine("session-b", "msg-10", "2026-08-01T11:00:00Z"))
            dataSource.syncIndex()

            // Mesmos turnos que o detalhe lê; sem metadado, contagem e tempo não dependem de estado.
            val detail = assertNotNull(dataSource.readSession("session-a"))
            val expected = cliSessionSubagentsOf(detail.turns, emptyMap(), nowMillis = 0L)
            val sessions = dataSource.readSessions()
            val withAgents = sessions.first { session -> session.sessionId == "session-a" }
            val withoutAgents = sessions.first { session -> session.sessionId == "session-b" }

            // agent-a1 soma 60 s (20 s + 40 s); agent-b2 tem intervalo de 15 min, acima do corte.
            assertEquals(expected.agents.size, withAgents.subagentCount)
            assertEquals(expected.agentsActiveMillis, withAgents.agentsActiveTimeMillis)
            assertEquals(60_000L, withAgents.agentsActiveTimeMillis)
            assertEquals(0, withoutAgents.subagentCount)
            assertEquals(0L, withoutAgents.agentsActiveTimeMillis)
        }
    }

    @Test
    fun `sidechain turns do not add active time`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-2", "2026-08-01T10:04:00Z"),
                // O subagente roda em paralelo: somar os intervalos dele contaria
                // o mesmo tempo duas vezes.
                assistantLine("session-a", "msg-3", "2026-08-01T10:20:00Z", isSidechain = true),
                assistantLine("session-a", "msg-4", "2026-08-01T10:22:00Z", isSidechain = true)
            )
            dataSource.syncIndex()

            assertEquals(4L * 60 * 1_000, dataSource.readSessions().single().activeMillis)
        }
    }

    @Test
    fun `a single turn session has zero active time`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(root, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))
            dataSource.syncIndex()

            // Zero, e não nulo: a medida aconteceu e não há intervalo para medir.
            assertEquals(0L, dataSource.readSessions().single().activeMillis)
        }
    }

    @Test
    fun `active time follows the window cutoff`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-2", "2026-08-01T10:02:00Z"),
                assistantLine("session-a", "msg-3", "2026-08-01T10:04:00Z")
            )
            dataSource.syncIndex()

            // Corte depois do primeiro turno: sobra um único intervalo dentro da
            // janela, e o que ficou para trás não conta.
            val windowed = dataSource.readSessions(sinceEpochMillis = epochMillis("2026-08-01T10:01:00Z"))
            assertEquals(2L * 60 * 1_000, windowed.single().activeMillis)
        }
    }

    @Test
    fun `active time is scoped by profile`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(root, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))
            dataSource.syncIndex()

            val times = dataSource.readSessionActiveTimes(profileId = PROFILE_B)
            assertTrue(times.isEmpty())
        }
    }

    @Test
    fun `live context comes from the last main turn`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", cacheReadTokens = 10_000L),
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", cacheReadTokens = 90_000L),
                // Subagente depois do último turno principal: tem contexto próprio.
                assistantLine(
                    "session-a",
                    "msg-3",
                    "2026-08-01T10:02:00Z",
                    model = "claude-haiku-4-5",
                    cacheReadTokens = 3_000L,
                    isSidechain = true
                )
            )
            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            assertEquals(90_000L, session.liveContextTokens)
            assertEquals("claude-opus-5", session.liveContextModel)
            assertEquals(90_000L, assertNotNull(dataSource.readSession("session-a")).summary.liveContextTokens)
        }
    }

    /**
     * Aviso local do CLI (limite, erro 429, saldo) vira `assistant` com modelo `<synthetic>` e uso zero.
     * Não é turno de modelo: o contexto vivo e o modelo continuam os do último turno real.
     */
    @Test
    fun `synthetic assistant turn does not define live context`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", cacheReadTokens = 50_000L),
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", model = SYNTHETIC_MODEL_ID)
            )
            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            assertEquals(50_000L, session.liveContextTokens)
            assertEquals("claude-opus-5", session.liveContextModel)
            val detail = assertNotNull(dataSource.readSession("session-a"))
            assertEquals(50_000L, detail.summary.liveContextTokens)
            assertEquals("claude-opus-5", detail.summary.liveContextModel)
        }
    }

    @Test
    fun `a session with only sidechain turns has no live context`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", cacheReadTokens = 7_000L, isSidechain = true)
            )
            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            assertNull(session.liveContextTokens)
            assertNull(session.liveContextModel)
            assertNull(session.contextStatus.health)
            assertNull(assertNotNull(dataSource.readSession("session-a")).summary.liveContextTokens)
        }
    }

    /** Sem turno da thread principal o contexto não foi medido: null, nunca zero. */
    @Test
    fun `a session with only synthetic turns has no measured live context`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", model = SYNTHETIC_MODEL_ID)
            )
            dataSource.syncIndex()

            assertNull(dataSource.readSessions().single().liveContextTokens)
            assertNull(assertNotNull(dataSource.readSession("session-a")).summary.liveContextTokens)
        }
    }

    /** Turno real da thread principal sem cache_read é medido e vale zero. */
    @Test
    fun `a real main turn without cache read measures zero live context`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", cacheReadTokens = 0L)
            )
            dataSource.syncIndex()

            assertEquals(0L, dataSource.readSessions().single().liveContextTokens)
        }
    }

    /**
     * O contexto vivo é o estado atual da sessão, não o do recorte: recortá-lo
     * pela janela de quota daria um número sem significado.
     */
    @Test
    fun `live context ignores the time window`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", cacheReadTokens = 10_000L),
                assistantLine("session-a", "msg-2", "2026-08-01T20:00:00Z", cacheReadTokens = 90_000L)
            )
            dataSource.syncIndex()

            val windowed = dataSource.readSessions(
                sinceEpochMillis = epochMillis("2026-08-01T15:00:00Z")
            ).single()

            assertEquals(1, windowed.turnCount)
            assertEquals(90_000L, windowed.liveContextTokens)
        }
    }

    @Test
    fun `cache creation tiers are read separately`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine(
                    "session-a",
                    "msg-1",
                    "2026-08-01T10:00:00Z",
                    cacheWrite5mTokens = 700L,
                    cacheWrite1hTokens = 300L
                )
            )
            dataSource.syncIndex()

            val session = dataSource.readSessions().single()
            assertEquals(700L, session.cacheWrite5mTokens)
            assertEquals(300L, session.cacheWrite1hTokens)
            assertEquals(1_000L, session.cacheWriteTokens)
        }
    }

    @Test
    fun `sessions are listed from newest to oldest`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(root, "session-old", assistantLine("session-old", "msg-1", "2026-07-01T10:00:00Z"))
            writeTranscript(root, "session-new", assistantLine("session-new", "msg-1", "2026-08-01T10:00:00Z"))

            dataSource.syncIndex()

            assertEquals(
                listOf("session-new", "session-old"),
                dataSource.readSessions().map { session -> session.sessionId }
            )
        }
    }

    @Test
    fun `turns older than the window are left out of the aggregates`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 1_000L),
                assistantLine("session-a", "msg-2", "2026-08-01T20:00:00Z", outputTokens = 300L)
            )
            dataSource.syncIndex()

            val windowed = dataSource.readSessions(
                sinceEpochMillis = epochMillis("2026-08-01T15:00:00Z")
            ).single()

            assertEquals(1, windowed.turnCount)
            assertEquals(300L, windowed.outputTokens)
            assertEquals(epochMillis("2026-08-01T20:00:00Z"), windowed.firstTs.toEpochMilliseconds())
            assertEquals(epochMillis("2026-08-01T20:00:00Z"), windowed.lastTs.toEpochMilliseconds())
            // 300 tokens de output a 25 USD/M.
            assertEquals(7_500L, windowed.costMicros)
            assertTrue(windowed.isCostComplete)
        }
    }

    @Test
    fun `session without turns in the window is not listed`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(root, "session-old", assistantLine("session-old", "msg-1", "2026-07-01T10:00:00Z"))
            writeTranscript(root, "session-new", assistantLine("session-new", "msg-1", "2026-08-01T10:00:00Z"))
            dataSource.syncIndex()

            val windowed = dataSource.readSessions(sinceEpochMillis = epochMillis("2026-07-15T00:00:00Z"))

            assertEquals(listOf("session-new"), windowed.map { session -> session.sessionId })
        }
    }

    @Test
    fun `a model switch inside the window is priced per stretch`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine(
                    "session-a",
                    "msg-1",
                    "2026-08-01T10:00:00Z",
                    model = "claude-opus-5",
                    outputTokens = 1_000L
                ),
                assistantLine(
                    "session-a",
                    "msg-2",
                    "2026-08-01T10:05:00Z",
                    model = "claude-haiku-4-5-20251001",
                    outputTokens = 1_000L
                ),
                assistantLine(
                    "session-a",
                    "msg-3",
                    "2026-08-01T10:06:00Z",
                    model = "claude-haiku-4-5-20251001",
                    outputTokens = 1_000L
                )
            )
            dataSource.syncIndex()

            val windowed = dataSource.readSessions(
                sinceEpochMillis = epochMillis("2026-08-01T09:00:00Z")
            ).single()

            // 1K de output a 25 USD/M (opus) + 2K a 5 USD/M (haiku).
            assertEquals(25_000L + 10_000L, windowed.costMicros)
            assertEquals(3, windowed.turnCount)
            // O modelo dominante da janela é o que aparece na lista.
            assertEquals("claude-haiku-4-5-20251001", windowed.primaryModel)
        }
    }

    @Test
    fun `turns with an unknown model are counted as unpriced inside the window`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", model = "modelo-fantasma"),
                assistantLine("session-a", "msg-2", "2026-08-01T10:01:00Z", outputTokens = 1_000L)
            )
            dataSource.syncIndex()

            val windowed = dataSource.readSessions(
                sinceEpochMillis = epochMillis("2026-08-01T09:00:00Z")
            ).single()

            assertEquals(1, windowed.unpricedTurnCount)
            assertFalse(windowed.isCostComplete)
            assertEquals(25_000L, windowed.costMicros)
        }
    }

    @Test
    fun `a window covering the whole session matches the stored aggregates`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine(
                    "session-a",
                    "msg-1",
                    "2026-08-01T10:00:00Z",
                    inputTokens = 137L,
                    outputTokens = 991L,
                    cacheReadTokens = 33_333L,
                    cacheWrite5mTokens = 777L
                ),
                assistantLine(
                    "session-a",
                    "msg-2",
                    "2026-08-01T10:05:00Z",
                    inputTokens = 41L,
                    outputTokens = 613L,
                    cacheReadTokens = 12_345L,
                    cacheWrite1hTokens = 99L
                )
            )
            dataSource.syncIndex()

            val stored = dataSource.readSessions().single()
            val windowed = dataSource.readSessions(
                sinceEpochMillis = epochMillis("2026-07-01T00:00:00Z")
            ).single()

            assertEquals(stored.turnCount, windowed.turnCount)
            assertEquals(stored.totalTokens, windowed.totalTokens)
            assertEquals(stored.firstTs, windowed.firstTs)
            assertEquals(stored.lastTs, windowed.lastTs)
            assertEquals(stored.primaryModel, windowed.primaryModel)
            // O agregado gravado trunca o custo turno a turno; a janela divide uma
            // única vez. A diferença é de micros e nunca a favor do erro.
            assertTrue(
                windowed.costMicros - stored.costMicros in 0L..2L,
                "custo janelado ${windowed.costMicros} destoa do gravado ${stored.costMicros}"
            )
        }
    }

    @Test
    fun `a session whose transcript is gone stays listed inside the window`() = runTest {
        withFixture { root, dataSource ->
            val file = writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 100L)
            )
            dataSource.syncIndex()

            assertTrue(file.delete())
            dataSource.syncIndex()

            val windowed = dataSource.readSessions(
                sinceEpochMillis = epochMillis("2026-08-01T09:00:00Z")
            ).single()

            assertEquals(1, windowed.turnCount)
            assertTrue(windowed.stale)
        }
    }

    @Test
    fun `the window respects the account filter`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val rootA = File(tempDir, "claude/projects").also { it.mkdirs() }
        val rootB = File(tempDir, "claude-conta2/projects").also { it.mkdirs() }
        val dataSource = LocalCliSessionDataSource(
            projectRootsProvider = {
                listOf(
                    CliProjectRoot(PROFILE_A, rootA.absolutePath),
                    CliProjectRoot(PROFILE_B, rootB.absolutePath)
                )
            },
            databaseFile = File(tempDir, "cli.db")
        )
        try {
            writeTranscript(rootA, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))
            writeTranscript(rootB, "session-b", assistantLine("session-b", "msg-1", "2026-08-01T11:00:00Z"))
            dataSource.syncIndex()

            val since = epochMillis("2026-08-01T09:00:00Z")

            assertEquals(
                listOf("session-a"),
                dataSource.readSessions(profileId = PROFILE_A, sinceEpochMillis = since)
                    .map { session -> session.sessionId }
            )
            assertEquals(2, dataSource.readSessions(profileId = null, sinceEpochMillis = since).size)
        } finally {
            dataSource.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `windowed sessions are listed from newest to oldest`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(root, "session-old", assistantLine("session-old", "msg-1", "2026-08-01T10:00:00Z"))
            writeTranscript(root, "session-new", assistantLine("session-new", "msg-1", "2026-08-02T10:00:00Z"))
            dataSource.syncIndex()

            assertEquals(
                listOf("session-new", "session-old"),
                dataSource.readSessions(sinceEpochMillis = epochMillis("2026-07-01T00:00:00Z"))
                    .map { session -> session.sessionId }
            )
        }
    }

    @Test
    fun `the indexing machine is recorded and served by both read paths`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(root, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))
            dataSource.syncIndex()

            // O transcript não carrega máquina: o valor é o hostname de quem indexou.
            val expected = expectedHostName()
            assertEquals(expected, dataSource.readSessions().single().hostName)
            assertEquals(
                expected,
                dataSource.readSessions(sinceEpochMillis = epochMillis("2026-08-01T09:00:00Z"))
                    .single().hostName
            )
            assertEquals(expected, dataSource.readSession("session-a")?.summary?.hostName)
        }
    }

    @Test
    fun `sessions indexed before the column existed are backfilled`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val root = File(tempDir, "projects").also { it.mkdirs() }
        val databaseFile = File(tempDir, "legacy.db")
        writeTranscript(root, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))
        createLegacySchema(databaseFile)
        seedLegacySession(databaseFile, "session-a", File(root, "-workspace-usage-monitor/session-a.jsonl").absolutePath)

        val dataSource = LocalCliSessionDataSource(
            projectRootsProvider = { listOf(CliProjectRoot(PROFILE_A, root.absolutePath)) },
            databaseFile = databaseFile
        )
        try {
            // Sem reindexar: o backfill roda na migração do schema.
            assertEquals(expectedHostName(), dataSource.readSessions().single().hostName)
        } finally {
            dataSource.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `session missing from the index returns null`() = runTest {
        withFixture { _, dataSource ->
            assertNull(dataSource.readSession("nope"))
        }
    }

    @Test
    fun `missing projects root yields an empty index`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val dataSource = LocalCliSessionDataSource(
            projectRootsProvider = { listOf(CliProjectRoot(PROFILE_A, File(tempDir, "missing").absolutePath)) },
            databaseFile = File(tempDir, "cli.db")
        )
        try {
            assertEquals(0, dataSource.syncIndex().scannedFiles)
            assertTrue(dataSource.readSessions().isEmpty())
        } finally {
            dataSource.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `each account only sees its own transcripts`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val rootA = File(tempDir, "claude/projects").also { it.mkdirs() }
        val rootB = File(tempDir, "claude-conta2/projects").also { it.mkdirs() }
        val dataSource = LocalCliSessionDataSource(
            projectRootsProvider = {
                listOf(
                    CliProjectRoot(PROFILE_A, rootA.absolutePath),
                    CliProjectRoot(PROFILE_B, rootB.absolutePath)
                )
            },
            databaseFile = File(tempDir, "cli.db")
        )

        try {
            writeTranscript(rootA, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))
            writeTranscript(rootB, "session-b", assistantLine("session-b", "msg-1", "2026-08-02T10:00:00Z"))

            dataSource.syncIndex()

            assertEquals(
                listOf("session-a"),
                dataSource.readSessions(profileId = PROFILE_A).map { session -> session.sessionId }
            )
            assertEquals(
                listOf("session-b"),
                dataSource.readSessions(profileId = PROFILE_B).map { session -> session.sessionId }
            )
            assertEquals(2, dataSource.readSessions(profileId = null).size)
            assertEquals(PROFILE_B, dataSource.readSessions(profileId = PROFILE_B).single().profileId)
        } finally {
            dataSource.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `unknown account yields no sessions`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(root, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))
            dataSource.syncIndex()

            assertTrue(dataSource.readSessions(profileId = "inexistente").isEmpty())
        }
    }

    @Test
    fun `legacy schema is migrated assigning the account to indexed sessions`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val root = File(tempDir, "projects").also { it.mkdirs() }
        val databaseFile = File(tempDir, "legacy.db")
        writeTranscript(root, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))
        createLegacySchema(databaseFile)

        val dataSource = LocalCliSessionDataSource(
            projectRootsProvider = { listOf(CliProjectRoot(PROFILE_A, root.absolutePath)) },
            databaseFile = databaseFile
        )
        try {
            dataSource.syncIndex()
            dataSource.syncIndex()

            val session = dataSource.readSessions(profileId = PROFILE_A).single()
            assertEquals(PROFILE_A, session.profileId)
        } finally {
            dataSource.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `session of an already indexed file without an account is reassigned on open`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val root = File(tempDir, "projects").also { it.mkdirs() }
        val databaseFile = File(tempDir, "cli.db")
        writeTranscript(root, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))

        withDataSource(root, databaseFile) { dataSource -> dataSource.syncIndex() }

        // Estado real do banco danificado: o arquivo já carrega a conta, a sessão
        // não. Como tamanho e data batem, `syncIndex` pula o arquivo para sempre.
        executeSql(databaseFile, "UPDATE cli_sessions SET profile_id = NULL;")

        withDataSource(root, databaseFile) { dataSource ->
            // Sem reindexar: quem repara é o backfill da abertura.
            assertEquals(
                listOf("session-a"),
                dataSource.readSessions(profileId = PROFILE_A).map { session -> session.sessionId }
            )
        }
        tempDir.deleteRecursively()
    }

    @Test
    fun `an unchanged file changes account when its root changes`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val root = File(tempDir, "projects").also { it.mkdirs() }
        val databaseFile = File(tempDir, "cli.db")
        writeTranscript(root, "session-a", assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z"))

        withDataSource(root, databaseFile) { dataSource -> dataSource.syncIndex() }

        // Mesmo arquivo, mesma data, mesmo tamanho — só a conta da raiz muda. Não
        // há turno novo para ler, então o carimbo não pode depender disso.
        withDataSource(root, databaseFile, profileId = PROFILE_B) { dataSource ->
            dataSource.syncIndex()

            assertEquals(PROFILE_B, dataSource.readSessions(profileId = PROFILE_B).single().profileId)
            assertTrue(dataSource.readSessions(profileId = PROFILE_A).isEmpty())
        }
        tempDir.deleteRecursively()
    }

    @Test
    fun `raising the index version rereads unchanged transcripts`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val root = File(tempDir, "projects").also { it.mkdirs() }
        val databaseFile = File(tempDir, "cli.db")
        writeTranscript(
            root,
            "session-a",
            assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", tools = listOf("Read"))
        )

        withDataSource(root, databaseFile) { dataSource -> dataSource.syncIndex() }

        // Base anterior à tabela de ferramentas: os turnos estão indexados, as
        // ferramentas não, e o arquivo não mudou desde então.
        executeSql(databaseFile, "DELETE FROM cli_turn_tools;", "DELETE FROM cli_index_meta;")

        withDataSource(root, databaseFile) { dataSource ->
            dataSource.syncIndex()

            assertEquals(
                listOf("Read"),
                dataSource.readToolUsage(profileId = PROFILE_A, sinceEpochMillis = 0L)
                    .map { usage -> usage.toolName }
            )
        }
        tempDir.deleteRecursively()
    }

    @Test
    fun `a foreign user_version does not cancel the index migration`() = runTest {
        val tempDir = createTempDirectory().toFile()
        val root = File(tempDir, "projects").also { it.mkdirs() }
        val databaseFile = File(tempDir, "cli.db")
        writeTranscript(
            root,
            "session-a",
            assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", tools = listOf("Read"))
        )

        withDataSource(root, databaseFile) { dataSource -> dataSource.syncIndex() }

        // O histórico de uso vive no mesmo arquivo e grava este 3 a cada abertura.
        // Enquanto ele era o contador do índice, esta migração nunca acontecia.
        executeSql(
            databaseFile,
            "DELETE FROM cli_turn_tools;",
            "DELETE FROM cli_index_meta;",
            "PRAGMA user_version = 3;"
        )

        withDataSource(root, databaseFile) { dataSource ->
            dataSource.syncIndex()

            assertEquals(
                listOf("Read"),
                dataSource.readToolUsage(profileId = PROFILE_A, sinceEpochMillis = 0L)
                    .map { usage -> usage.toolName }
            )
        }
        tempDir.deleteRecursively()
    }

    /** Abre o índice sobre um banco já existente, para exercitar a migração da abertura. */
    /** #463: a vazão por modelo soma tokens e tempo ponta a ponta, no corte e na conta pedidos. */
    @Test
    fun `model throughput sums per model from the cut on and only measured turns`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                userLine("session-a", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:10Z", outputTokens = 400L),
                userLine("session-a", "2026-08-01T11:00:00Z"),
                assistantLine("session-a", "msg-2", "2026-08-01T11:00:05Z", outputTokens = 100L),
                userLine("session-a", "2026-08-01T12:00:00Z"),
                assistantLine("session-a", "msg-3", "2026-08-01T12:00:04Z", model = "claude-sonnet-5", outputTokens = 80L),
                // Sem pedido conhecido: não entra na vazão.
                assistantLine("session-a", "msg-4", "2026-08-01T12:30:00Z", model = "claude-haiku-5", outputTokens = 999L)
            )
            dataSource.syncIndex()

            val all = dataSource.readModelThroughputs(profileId = null, sinceEpochMillis = epochMillis("2026-08-01T00:00:00Z"))
            assertEquals(setOf("claude-opus-5", "claude-sonnet-5"), all.keys)
            assertEquals(500L, all.getValue("claude-opus-5").outputTokens)
            assertEquals(15_000L, all.getValue("claude-opus-5").generationMillis)
            assertEquals(4_000L, all.getValue("claude-sonnet-5").generationMillis)

            val late = dataSource.readModelThroughputs(profileId = PROFILE_A, sinceEpochMillis = epochMillis("2026-08-01T10:30:00Z"))
            assertEquals(100L, late.getValue("claude-opus-5").outputTokens)
            assertTrue(dataSource.readModelThroughputs(profileId = PROFILE_B, sinceEpochMillis = 0L).isEmpty())
        }
    }

    private suspend fun withDataSource(
        root: File,
        databaseFile: File,
        profileId: String = PROFILE_A,
        block: suspend (LocalCliSessionDataSource) -> Unit
    ) {
        val dataSource = LocalCliSessionDataSource(
            projectRootsProvider = { listOf(CliProjectRoot(profileId, root.absolutePath)) },
            databaseFile = databaseFile
        )
        try {
            block(dataSource)
        } finally {
            dataSource.close()
        }
    }

    /** Escreve direto no índice para reproduzir o estado de bases já danificadas. */
    private fun executeSql(databaseFile: File, vararg statements: String) {
        DriverManager.getConnection("jdbc:sqlite:" + databaseFile.absolutePath).use { connection ->
            connection.createStatement().use { statement ->
                statements.forEach { sql -> statement.execute(sql) }
            }
        }
    }

    /** Mesma cadeia de resolução usada pelo datasource. */
    private fun expectedHostName(): String? {
        val fromEnvironment = System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() }
            ?: System.getenv("HOSTNAME")?.takeIf { it.isNotBlank() }
        if (fromEnvironment != null) {
            return fromEnvironment
        }
        return runCatching { java.net.InetAddress.getLocalHost().hostName }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    /** Linha gravada por uma versão anterior, sem `host_name`. */
    private fun seedLegacySession(databaseFile: File, sessionId: String, filePath: String) {
        DriverManager.getConnection("jdbc:sqlite:" + databaseFile.absolutePath).use { connection ->
            connection.prepareStatement(
                "INSERT INTO cli_sessions (session_id, file_path, first_ts, last_ts) VALUES (?, ?, 0, 0);"
            ).use { statement ->
                statement.setString(1, sessionId)
                statement.setString(2, filePath)
                statement.executeUpdate()
            }
        }
    }

    /** Recria o schema anterior ao suporte a múltiplas contas, sem `profile_id`. */
    private fun createLegacySchema(databaseFile: File) {
        databaseFile.parentFile?.mkdirs()
        DriverManager.getConnection("jdbc:sqlite:" + databaseFile.absolutePath).use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(LEGACY_FILES_TABLE_SQL)
                statement.execute(LEGACY_SESSIONS_TABLE_SQL)
            }
        }
    }

    @Test
    fun `usage groups carry project branch and model`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", model = "claude-opus-5", outputTokens = 100L),
                assistantLine("session-a", "msg-2", "2026-08-01T10:05:00Z", model = "claude-haiku-4-5", outputTokens = 200L)
            )
            dataSource.syncIndex()

            val groups = dataSource.readUsageGroups()

            assertEquals(2, groups.size)
            assertEquals(setOf("claude-opus-5", "claude-haiku-4-5"), groups.mapNotNull { row -> row.model }.toSet())
            assertTrue(groups.all { row -> row.sessionId == "session-a" })
            assertTrue(groups.all { row -> row.cwd == "/workspace/usage-monitor" })
            assertTrue(groups.all { row -> row.gitBranch == "main" })
            assertEquals(300L, groups.sumOf { row -> row.outputTokens })
        }
    }

    /**
     * O resumo e a lista partem das mesmas linhas: os totais têm de bater na
     * mesma janela, ou a tela mostraria dois números para o mesmo recorte.
     */
    @Test
    fun `usage groups match the windowed session totals`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 100L, cacheReadTokens = 5_000L),
                assistantLine("session-a", "msg-2", "2026-08-01T12:00:00Z", outputTokens = 200L, cacheReadTokens = 7_000L)
            )
            writeTranscript(
                root,
                "session-b",
                assistantLine("session-b", "msg-3", "2026-08-01T11:00:00Z", outputTokens = 50L)
            )
            dataSource.syncIndex()

            val cutoff = epochMillis("2026-08-01T10:30:00Z")
            val sessions = dataSource.readSessions(sinceEpochMillis = cutoff)
            val groups = dataSource.readUsageGroups(sinceEpochMillis = cutoff)

            assertEquals(sessions.sumOf { session -> session.totalTokens }, groups.sumOf { row ->
                row.inputTokens + row.outputTokens + row.cacheReadTokens +
                    row.cacheWrite5mTokens + row.cacheWrite1hTokens
            })
            assertEquals(sessions.sumOf { session -> session.turnCount }, groups.sumOf { row -> row.turnCount })
        }
    }

    /**
     * O bucket sai em UTC de propósito: quem traduz para hora local é o domain,
     * porque o SQLite deslocaria a grade em três horas.
     */
    @Test
    fun `hourly usage buckets turns by whole utc hour`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:05:00Z", outputTokens = 100L),
                assistantLine("session-a", "msg-2", "2026-08-01T10:55:00Z", outputTokens = 200L),
                assistantLine("session-a", "msg-3", "2026-08-01T11:05:00Z", outputTokens = 300L)
            )
            dataSource.syncIndex()

            val hourly = dataSource.readHourlyUsage().sortedBy { row -> row.hourStartMillis }

            assertEquals(2, hourly.size)
            assertEquals(epochMillis("2026-08-01T10:00:00Z"), hourly[0].hourStartMillis)
            assertEquals(2, hourly[0].turnCount)
            assertEquals(300L, hourly[0].outputTokens)
            assertEquals(epochMillis("2026-08-01T11:00:00Z"), hourly[1].hourStartMillis)
            assertEquals(1, hourly[1].turnCount)
        }
    }

    @Test
    fun `hourly usage splits the same hour by model`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:05:00Z", model = "claude-opus-5"),
                assistantLine("session-a", "msg-2", "2026-08-01T10:15:00Z", model = "claude-haiku-4-5")
            )
            dataSource.syncIndex()

            val hourly = dataSource.readHourlyUsage()

            assertEquals(2, hourly.size)
            assertTrue(hourly.all { row -> row.hourStartMillis == epochMillis("2026-08-01T10:00:00Z") })
            assertEquals(setOf("claude-opus-5", "claude-haiku-4-5"), hourly.mapNotNull { row -> row.model }.toSet())
        }
    }

    @Test
    fun `tool calls are indexed and summed per tool`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine(
                    "session-a",
                    "msg-1",
                    "2026-08-01T10:00:00Z",
                    tools = listOf("Read", "Read", "Bash")
                ),
                assistantLine("session-a", "msg-2", "2026-08-01T10:05:00Z", tools = listOf("Read"))
            )
            dataSource.syncIndex()

            val tools = dataSource.readToolUsage()

            assertEquals(2, tools.size)
            assertEquals("Read", tools[0].toolName)
            assertEquals(3, tools[0].callCount)
            assertEquals(2, tools[0].turnCount)
            assertEquals("Bash", tools[1].toolName)
            assertEquals(1, tools[1].callCount)
        }
    }

    /** Reindexar o mesmo arquivo não pode somar as chamadas de novo. */
    @Test
    fun `reindexing does not double the tool calls`() = runTest {
        withFixture { root, dataSource ->
            val file = writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", tools = listOf("Read", "Read"))
            )
            dataSource.syncIndex()

            // Muda o carimbo sem mudar o conteúdo: força uma releitura do arquivo.
            file.setLastModified(file.lastModified() + 10_000L)
            dataSource.syncIndex()

            assertEquals(2, dataSource.readToolUsage().single().callCount)
        }
    }

    @Test
    fun `the tool window follows the turn cutoff`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", tools = listOf("Read")),
                assistantLine("session-a", "msg-2", "2026-08-01T12:00:00Z", tools = listOf("Bash"))
            )
            dataSource.syncIndex()

            val recent = dataSource.readToolUsage(sinceEpochMillis = epochMillis("2026-08-01T11:00:00Z"))

            assertEquals(listOf("Bash"), recent.map { tool -> tool.toolName })
        }
    }

    @Test
    fun `usage groups honour the profile filter`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 100L)
            )
            dataSource.syncIndex()

            assertEquals(1, dataSource.readUsageGroups(profileId = PROFILE_A).size)
            assertTrue(dataSource.readUsageGroups(profileId = PROFILE_B).isEmpty())
        }
    }

    @Test
    fun `a request with no turn end after it is reported as pending`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 100L),
                turnEndLine("session-a", "2026-08-01T10:00:30Z"),
                userLine("session-a", "2026-08-01T10:05:00Z")
            )
            dataSource.syncIndex()

            val tail = dataSource.readSessionTails(listOf("session-a")).single()

            assertEquals(CliSessionTailOutcome.PENDING_REQUEST, tail.outcome)
            assertEquals(Instant.parse("2026-08-01T10:05:00Z"), tail.lastRequestAt)
            assertEquals(Instant.parse("2026-08-01T10:00:30Z"), tail.lastTurnEndAt)
        }
    }

    @Test
    fun `a turn end after the last request closes the session`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                userLine("session-a", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:10Z", outputTokens = 100L),
                turnEndLine("session-a", "2026-08-01T10:00:30Z")
            )
            dataSource.syncIndex()

            val tail = dataSource.readSessionTails(listOf("session-a")).single()

            assertEquals(CliSessionTailOutcome.TURN_COMPLETED, tail.outcome)
            assertNull(tail.lastRequestAt)
        }
    }

    /**
     * Sem marcador não há veredito. É o caso do transcript de subagente e das
     * sessões conduzidas por harness de agente — nenhuma delas pode ser chamada de
     * "sem resposta" só porque o marcador não existe ali.
     */
    @Test
    fun `a tail without any turn end marker is not evaluated`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                userLine("session-a", "2026-08-01T10:00:00Z"),
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:10Z", outputTokens = 100L)
            )
            dataSource.syncIndex()

            val tail = dataSource.readSessionTails(listOf("session-a")).single()

            assertEquals(CliSessionTailOutcome.NOT_EVALUATED, tail.outcome)
        }
    }

    @Test
    fun `an unknown session is not evaluated`() = runTest {
        withFixture { _, dataSource ->
            val tail = dataSource.readSessionTails(listOf("session-que-nao-existe")).single()

            assertEquals(CliSessionTailOutcome.NOT_EVALUATED, tail.outcome)
        }
    }

    /**
     * A janela lida é a cauda: a primeira linha dela vem cortada ao meio e é
     * descartada, senão o veredito sairia do lixo.
     */
    @Test
    fun `a file larger than the tail window is read from the end`() = runTest {
        withFixture { root, dataSource ->
            // Linhas grandes o bastante para empurrar o começo do arquivo para fora
            // da janela de 256 KB.
            val padding = (1..40).map { index ->
                userLine("session-a", "2026-08-01T09:%02d:00Z".format(index), padBytes = 8 * 1024)
            }
            writeTranscript(
                root,
                "session-a",
                *(
                    listOf(assistantLine("session-a", "msg-1", "2026-08-01T09:00:00Z", outputTokens = 100L)) +
                        padding +
                        listOf(
                            turnEndLine("session-a", "2026-08-01T10:00:30Z"),
                            userLine("session-a", "2026-08-01T10:05:00Z")
                        )
                    ).toTypedArray()
            )
            dataSource.syncIndex()

            val tail = dataSource.readSessionTails(listOf("session-a")).single()

            assertEquals(CliSessionTailOutcome.PENDING_REQUEST, tail.outcome)
            assertEquals(Instant.parse("2026-08-01T10:05:00Z"), tail.lastRequestAt)
        }
    }

    /** O transcript é escrito por outro processo: linha pela metade não derruba a leitura. */
    @Test
    fun `an unreadable line inside the tail does not break the verdict`() = runTest {
        withFixture { root, dataSource ->
            writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 100L),
                turnEndLine("session-a", "2026-08-01T10:00:30Z"),
                """{"type":"user","sessionId":"session-a",""",
                userLine("session-a", "2026-08-01T10:05:00Z")
            )
            dataSource.syncIndex()

            val tail = dataSource.readSessionTails(listOf("session-a")).single()

            assertEquals(CliSessionTailOutcome.PENDING_REQUEST, tail.outcome)
            assertEquals(Instant.parse("2026-08-01T10:05:00Z"), tail.lastRequestAt)
        }
    }

    /**
     * `cli_sessions.file_path` pode apontar para o transcript do subagente: ele
     * carrega o `sessionId` do pai e é varrido junto. A cauda dele responderia
     * sobre o subagente, não sobre a sessão.
     */
    @Test
    fun `the tail comes from the main transcript even when a subagent file was indexed last`() = runTest {
        withFixture { root, dataSource ->
            val main = writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 100L),
                turnEndLine("session-a", "2026-08-01T10:00:30Z"),
                userLine("session-a", "2026-08-01T10:05:00Z")
            )
            val subagentDir = File(main.parentFile, "session-a/subagents").also { it.mkdirs() }
            File(subagentDir, "agent-abc.jsonl").writeText(
                listOf(
                    assistantLine("session-a", "msg-2", "2026-08-01T10:06:00Z", outputTokens = 50L, isSidechain = true),
                    turnEndLine("session-a", "2026-08-01T10:06:30Z")
                ).joinToString(separator = "\n", postfix = "\n")
            )
            dataSource.syncIndex()

            val tail = dataSource.readSessionTails(listOf("session-a")).single()

            // O arquivo do subagente termina em marcador de fim; o principal, em
            // pedido pendente. O veredito tem de ser o do principal.
            assertEquals(CliSessionTailOutcome.PENDING_REQUEST, tail.outcome)
            assertEquals(Instant.parse("2026-08-01T10:05:00Z"), tail.lastRequestAt)
        }
    }

    /** Arquivo alterado invalida o cache: o veredito acompanha o que foi escrito. */
    @Test
    fun `the verdict follows the file after it changes`() = runTest {
        withFixture { root, dataSource ->
            val file = writeTranscript(
                root,
                "session-a",
                assistantLine("session-a", "msg-1", "2026-08-01T10:00:00Z", outputTokens = 100L),
                turnEndLine("session-a", "2026-08-01T10:00:30Z"),
                userLine("session-a", "2026-08-01T10:05:00Z")
            )
            dataSource.syncIndex()
            assertEquals(
                CliSessionTailOutcome.PENDING_REQUEST,
                dataSource.readSessionTails(listOf("session-a")).single().outcome
            )

            file.appendText(turnEndLine("session-a", "2026-08-01T10:07:00Z") + "\n")
            file.setLastModified(file.lastModified() + 2_000L)

            assertEquals(
                CliSessionTailOutcome.TURN_COMPLETED,
                dataSource.readSessionTails(listOf("session-a")).single().outcome
            )
        }
    }

    private suspend fun withFixture(block: suspend (File, LocalCliSessionDataSource) -> Unit) {
        val tempDir = createTempDirectory().toFile()
        val projectsRoot = File(tempDir, "projects").also { it.mkdirs() }
        val dataSource = LocalCliSessionDataSource(
            projectRootsProvider = { listOf(CliProjectRoot(PROFILE_A, projectsRoot.absolutePath)) },
            databaseFile = File(tempDir, "cli-sessions.db")
        )
        try {
            block(projectsRoot, dataSource)
        } finally {
            dataSource.close()
            tempDir.deleteRecursively()
        }
    }

    private fun epochMillis(timestamp: String): Long = Instant.parse(timestamp).toEpochMilliseconds()

    private fun writeTranscript(root: File, sessionId: String, vararg lines: String): File {
        val projectDir = File(root, "-workspace-usage-monitor").also { it.mkdirs() }
        val file = File(projectDir, "$sessionId.jsonl")
        file.writeText(lines.joinToString(separator = "\n", postfix = "\n"))
        return file
    }

    /**
     * Linha de pedido do usuário.
     *
     * [padBytes] enche a linha para empurrar o começo do arquivo para fora da
     * janela de leitura da cauda. O conteúdo não é lido pela detecção — o DTO da
     * cauda sequer declara `message` —, mas precisa existir para o arquivo crescer.
     */
    private fun userLine(sessionId: String, timestamp: String, padBytes: Int = 0): String {
        val padding = if (padBytes <= 0) "" else ""","padding":"${"x".repeat(padBytes)}""""
        return """{"type":"user","uuid":"uuid-user-$timestamp","sessionId":"$sessionId",""" +
            """"timestamp":"$timestamp","cwd":"/workspace/usage-monitor","gitBranch":"main",""" +
            """"isSidechain":false,"message":{"role":"user","content":"oi"}$padding}"""
    }

    /** Marcador de fim de turno, escrito pelo CLI ao fechar um turno. */
    private fun turnEndLine(sessionId: String, timestamp: String): String {
        return """{"type":"system","subtype":"turn_duration","durationMs":2971,""" +
            """"sessionId":"$sessionId","timestamp":"$timestamp","isSidechain":false,""" +
            """"uuid":"uuid-turn-$timestamp"}"""
    }

    private fun assistantLine(
        sessionId: String,
        messageId: String,
        timestamp: String,
        model: String = "claude-opus-5",
        inputTokens: Long = 0L,
        outputTokens: Long = 0L,
        cacheReadTokens: Long = 0L,
        cacheWrite5mTokens: Long = 0L,
        cacheWrite1hTokens: Long = 0L,
        isSidechain: Boolean = false,
        tools: List<String> = emptyList(),
        agentId: String? = null
    ): String {
        val contentJson = if (tools.isEmpty()) {
            ""
        } else {
            val blocks = tools.mapIndexed { index, name ->
                """{"type":"tool_use","id":"tool-$messageId-$index","name":"$name","input":{}}"""
            }
            """"content":[${blocks.joinToString(",")}],"""
        }
        val agentJson = if (agentId == null) "" else """"agentId":"$agentId","""
        return """{"type":"assistant","uuid":"uuid-$messageId","sessionId":"$sessionId",""" +
            """"timestamp":"$timestamp","cwd":"/workspace/usage-monitor","gitBranch":"main",""" +
            """"version":"2.1.226","isSidechain":$isSidechain,$agentJson""" +
            """"message":{"id":"$messageId","model":"$model","stop_reason":"end_turn",$contentJson"usage":{""" +
            """"input_tokens":$inputTokens,"output_tokens":$outputTokens,""" +
            """"cache_read_input_tokens":$cacheReadTokens,""" +
            """"cache_creation_input_tokens":${cacheWrite5mTokens + cacheWrite1hTokens},""" +
            """"cache_creation":{"ephemeral_5m_input_tokens":$cacheWrite5mTokens,""" +
            """"ephemeral_1h_input_tokens":$cacheWrite1hTokens},"service_tier":"standard"}}}"""
    }
}

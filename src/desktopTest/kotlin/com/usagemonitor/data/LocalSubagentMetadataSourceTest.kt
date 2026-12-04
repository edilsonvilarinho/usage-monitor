package com.usagemonitor.data

import com.usagemonitor.data.datasource.LocalSubagentMetadataSource
import com.usagemonitor.domain.entity.CliProjectRoot
import com.usagemonitor.domain.entity.SubagentFileSignals
import com.usagemonitor.domain.entity.SubagentMeta
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val PROFILE = "default"
private const val SESSION_ID = "session-a"
private const val AGENT_ID = "abc"
private const val LAST_WRITE_MILLIS = 1_785_578_400_000L
private const val PLAIN_LINE = """{"type":"assistant","timestamp":"2026-08-01T10:00:00Z"}"""
private const val INTERRUPTED_LINE =
    """{"type":"user","message":{"role":"user","content":[{"type":"text","text":"[Request interrupted by user for tool use]"}]}}"""

private fun newTempDirectory(): File = createTempDirectory("subagent-meta-test").toFile()

private fun subagentsDirOf(tempDir: File): File =
    File(tempDir, "projects/-proj/$SESSION_ID/subagents").also { directory -> directory.mkdirs() }

private fun sourceFor(tempDir: File): LocalSubagentMetadataSource = LocalSubagentMetadataSource(
    projectRootsProvider = { listOf(CliProjectRoot(PROFILE, File(tempDir, "projects").absolutePath)) }
)

private fun writeTranscript(subagents: File, lines: List<String>): File {
    val transcript = File(subagents, "agent-$AGENT_ID.jsonl")
    transcript.writeText(lines.joinToString(separator = "\n", postfix = "\n"))
    transcript.setLastModified(LAST_WRITE_MILLIS)
    return transcript
}

class LocalSubagentMetadataSourceTest {

    @Test
    fun `meta completo e sinais do jsonl chegam ao mapa pelo agentId`() = runTest {
        val tempDir = newTempDirectory()
        try {
            val subagents = subagentsDirOf(tempDir)
            File(subagents, "agent-$AGENT_ID.meta.json").writeText(
                """{"description":"Explora código","agentType":"Explore","model":"claude-haiku-5-5","finished":true}"""
            )
            writeTranscript(subagents, listOf(PLAIN_LINE))

            val entry = sourceFor(tempDir).read(SESSION_ID)[AGENT_ID]

            assertNotNull(entry)
            assertEquals(SubagentMeta("Explora código", "Explore", "claude-haiku-5-5", true), entry.first)
            assertEquals(SubagentFileSignals(LAST_WRITE_MILLIS, interrupted = false), entry.second)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `meta antigo sem model e finished deixa esses campos nulos`() = runTest {
        val tempDir = newTempDirectory()
        try {
            val subagents = subagentsDirOf(tempDir)
            File(subagents, "agent-$AGENT_ID.meta.json").writeText(
                """{"description":"Trabalho antigo","agentType":"general-purpose"}"""
            )
            writeTranscript(subagents, listOf(PLAIN_LINE))

            val entry = sourceFor(tempDir).read(SESSION_ID)[AGENT_ID]

            assertNotNull(entry)
            assertEquals(SubagentMeta("Trabalho antigo", "general-purpose", null, null), entry.first)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `meta invalido vira nulo sem derrubar a leitura dos sinais`() = runTest {
        val tempDir = newTempDirectory()
        try {
            val subagents = subagentsDirOf(tempDir)
            File(subagents, "agent-$AGENT_ID.meta.json").writeText("{não é json")
            writeTranscript(subagents, listOf(PLAIN_LINE))

            val entry = sourceFor(tempDir).read(SESSION_ID)[AGENT_ID]

            assertNotNull(entry)
            assertNull(entry.first)
            assertEquals(SubagentFileSignals(LAST_WRITE_MILLIS, interrupted = false), entry.second)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `sem arquivo de meta o agente entra com meta nulo e sinais`() = runTest {
        val tempDir = newTempDirectory()
        try {
            writeTranscript(subagentsDirOf(tempDir), listOf(PLAIN_LINE))

            val entry = sourceFor(tempDir).read(SESSION_ID)[AGENT_ID]

            assertNotNull(entry)
            assertNull(entry.first)
            assertEquals(SubagentFileSignals(LAST_WRITE_MILLIS, interrupted = false), entry.second)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `interrupcao na ultima linha marca o agente como interrompido`() = runTest {
        val tempDir = newTempDirectory()
        try {
            writeTranscript(subagentsDirOf(tempDir), listOf(PLAIN_LINE, INTERRUPTED_LINE))

            val entry = sourceFor(tempDir).read(SESSION_ID)[AGENT_ID]

            assertNotNull(entry)
            assertEquals(true, entry.second?.interrupted, "interrupção na última linha deveria marcar interrompido")
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `interrupcao que nao e a ultima linha nao conta`() = runTest {
        val tempDir = newTempDirectory()
        try {
            writeTranscript(subagentsDirOf(tempDir), listOf(INTERRUPTED_LINE, PLAIN_LINE))

            val entry = sourceFor(tempDir).read(SESSION_ID)[AGENT_ID]

            assertNotNull(entry)
            assertEquals(false, entry.second?.interrupted, "interrupção fora da última linha não deveria contar")
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `sessao sem pasta subagents devolve mapa vazio`() = runTest {
        val tempDir = newTempDirectory()
        try {
            subagentsDirOf(tempDir)

            val metadata = sourceFor(tempDir).read("session-b")

            assertEquals(emptyMap(), metadata)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `sessionId com caminho relativo nao sai da raiz de projetos`() = runTest {
        val tempDir = newTempDirectory()
        try {
            writeTranscript(subagentsDirOf(tempDir), listOf(PLAIN_LINE))

            val metadata = sourceFor(tempDir).read("../-proj/$SESSION_ID")

            assertEquals(emptyMap(), metadata)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}

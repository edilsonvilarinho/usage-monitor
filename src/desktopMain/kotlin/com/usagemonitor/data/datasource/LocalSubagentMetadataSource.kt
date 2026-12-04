package com.usagemonitor.data.datasource

import com.usagemonitor.data.dto.ClaudeTranscriptLineDto
import com.usagemonitor.data.dto.SubagentMetaDto
import com.usagemonitor.domain.entity.CliProjectRoot
import com.usagemonitor.domain.entity.SubagentFileSignals
import com.usagemonitor.domain.entity.SubagentMeta
import com.usagemonitor.domain.repository.SubagentMetadataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

private const val AGENT_FILE_PREFIX = "agent-"
private const val META_FILE_SUFFIX = ".meta.json"
private const val SUBAGENT_META_MAX_BYTES = 64L * 1024L
private const val SUBAGENT_TAIL_WINDOW_BYTES = 64L * 1024L
private const val INTERRUPTION_TEXT = "[Request interrupted by user for tool use]"
private const val TEXT_BLOCK_KEY = "text"

private val subagentJson = Json { ignoreUnknownKeys = true }

/**
 * Lê `subagents/agent-<id>.meta.json` e os sinais do `agent-<id>.jsonl` de uma sessão.
 * Procura em cada raiz de projetos os slugs que contêm `<sessionId>/subagents`, sem caminhar a árvore.
 */
class LocalSubagentMetadataSource(
    private val projectRootsProvider: () -> List<CliProjectRoot> = { listOf(LocalCliSessionDataSource.defaultProjectRoot()) }
) : SubagentMetadataSource {

    override suspend fun read(sessionId: String): Map<String, Pair<SubagentMeta?, SubagentFileSignals?>> {
        // Id vem de fora: separador de caminho ou `.`/`..` sairia da raiz de projetos.
        if (!isSafeSessionId(sessionId)) return emptyMap()
        return withContext(Dispatchers.IO) {
            val result = LinkedHashMap<String, Pair<SubagentMeta?, SubagentFileSignals?>>()
            for (root in projectRootsProvider()) {
                for (subagentsDir in subagentDirectoriesOf(root, sessionId)) {
                    for ((agentId, entry) in readAgents(subagentsDir)) result.putIfAbsent(agentId, entry)
                }
            }
            result
        }
    }

    private fun isSafeSessionId(sessionId: String): Boolean =
        sessionId.isNotBlank() &&
            sessionId != "." &&
            sessionId != ".." &&
            sessionId.none { char -> char == '/' || char == '\\' || char == '\u0000' }

    private fun subagentDirectoriesOf(root: CliProjectRoot, sessionId: String): List<File> {
        val slugs = File(root.directoryPath).listFiles { file -> file.isDirectory }.orEmpty()
        return slugs
            .map { slug -> File(File(slug, sessionId), SUBAGENTS_DIRECTORY_NAME) }
            .filter { subagentsDir -> subagentsDir.isDirectory }
    }

    private fun readAgents(subagentsDir: File): Map<String, Pair<SubagentMeta?, SubagentFileSignals?>> {
        val transcripts = subagentsDir.listFiles { file -> file.isFile && isAgentTranscriptName(file.name) }.orEmpty()
        return transcripts.associate { transcript ->
            val agentId = agentIdOf(transcript.name)
            val meta = readMeta(File(subagentsDir, "$AGENT_FILE_PREFIX$agentId$META_FILE_SUFFIX"))
            agentId to (meta to signalsOf(transcript))
        }
    }

    private fun isAgentTranscriptName(name: String): Boolean =
        name.startsWith(AGENT_FILE_PREFIX) &&
            name.endsWith(TRANSCRIPT_EXTENSION) &&
            agentIdOf(name).isNotBlank()

    private fun agentIdOf(fileName: String): String =
        fileName.removePrefix(AGENT_FILE_PREFIX).removeSuffix(TRANSCRIPT_EXTENSION)

    /** Meta ausente, grande demais ou inválido vira `null`: nunca derruba a sessão. */
    private fun readMeta(file: File): SubagentMeta? {
        if (!file.isFile || file.length() > SUBAGENT_META_MAX_BYTES) return null
        return try {
            val dto = subagentJson.decodeFromString<SubagentMetaDto>(file.readText(Charsets.UTF_8))
            SubagentMeta(dto.description, dto.agentType, dto.model, dto.finished)
        } catch (error: SerializationException) {
            null
        } catch (error: IllegalArgumentException) {
            null
        } catch (error: IOException) {
            null
        }
    }

    private fun signalsOf(transcript: File): SubagentFileSignals = SubagentFileSignals(
        lastWriteMillis = transcript.lastModified(),
        interrupted = endsWithInterruption(transcript)
    )

    private fun endsWithInterruption(transcript: File): Boolean {
        val line = lastLineOf(transcript) ?: return false
        return try {
            val parsed = subagentJson.decodeFromString<ClaudeTranscriptLineDto>(line)
            parsed.type == USER_LINE_TYPE && textsOf(parsed.message?.content).any { text -> text.trim() == INTERRUPTION_TEXT }
        } catch (error: SerializationException) {
            false
        } catch (error: IllegalArgumentException) {
            false
        }
    }

    /** Lê só a cauda do arquivo; a primeira linha da janela é descartada quando ela começa no meio. */
    private fun lastLineOf(transcript: File): String? {
        val sizeBytes = transcript.length()
        val startOffset = (sizeBytes - SUBAGENT_TAIL_WINDOW_BYTES).coerceAtLeast(0L)
        val window = RandomAccessFile(transcript, "r").use { raf ->
            raf.seek(startOffset)
            val buffer = ByteArray((sizeBytes - startOffset).toInt())
            raf.readFully(buffer)
            String(buffer, Charsets.UTF_8)
        }
        val lines = window.split('\n').filter { line -> line.isNotBlank() }
        val usable = if (startOffset > 0L) lines.drop(1) else lines
        return usable.lastOrNull()
    }

    private fun textsOf(content: JsonElement?): List<String> = when (content) {
        is JsonPrimitive -> if (content.isString) listOf(content.content) else emptyList()
        is JsonArray -> content.mapNotNull { block -> textOfBlock(block) }
        else -> emptyList()
    }

    private fun textOfBlock(block: JsonElement): String? {
        val obj = block as? JsonObject ?: return null
        val text = obj[TEXT_BLOCK_KEY] as? JsonPrimitive ?: return null
        return text.content
    }
}

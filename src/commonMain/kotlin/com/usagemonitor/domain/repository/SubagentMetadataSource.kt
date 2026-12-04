package com.usagemonitor.domain.repository

import com.usagemonitor.domain.entity.SubagentFileSignals
import com.usagemonitor.domain.entity.SubagentMeta

/**
 * Porta de leitura dos metadados e sinais dos subagentes de uma sessão; implementada em `data`.
 * Chave do mapa é o `agentId`. Entrada ausente ou sem meta válido vem como `null`, nunca erro.
 */
interface SubagentMetadataSource {
    suspend fun read(sessionId: String): Map<String, Pair<SubagentMeta?, SubagentFileSignals?>>
}

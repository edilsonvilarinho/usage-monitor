package com.usagemonitor.data.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Meta `agent-<id>.meta.json` escrito pelo Claude CLI ao lado do transcript do subagente.
 * Todos os campos são opcionais: meta antigo não traz `model` nem `finished`.
 */
@Serializable
data class SubagentMetaDto(
    @SerialName("description") val description: String? = null,
    @SerialName("agentType") val agentType: String? = null,
    @SerialName("model") val model: String? = null,
    @SerialName("finished") val finished: Boolean? = null
)

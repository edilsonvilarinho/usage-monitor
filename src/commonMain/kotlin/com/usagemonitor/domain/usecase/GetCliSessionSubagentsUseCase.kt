package com.usagemonitor.domain.usecase

import com.usagemonitor.domain.entity.CliSessionSubagents
import com.usagemonitor.domain.entity.cliSessionSubagentsOf
import com.usagemonitor.domain.repository.CliSessionRepository
import com.usagemonitor.domain.repository.SubagentMetadataSource
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock

/**
 * Resumo dos subagentes de uma sessão: turnos do índice + metadados e sinais dos arquivos.
 * Sessão ausente do índice vira resumo vazio; falha de leitura vai como `Result.failure`.
 */
class GetCliSessionSubagentsUseCase(
    private val repository: CliSessionRepository,
    private val metadataSource: SubagentMetadataSource,
    private val clock: Clock = Clock.System
) {
    suspend operator fun invoke(sessionId: String): Result<CliSessionSubagents> {
        val detail = repository.getSessionDetail(sessionId).getOrElse { error -> return Result.failure(error) }
        val metadata = try {
            metadataSource.read(sessionId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return Result.failure(error)
        }
        val turns = detail?.turns.orEmpty()
        return Result.success(cliSessionSubagentsOf(turns, metadata, clock.now().toEpochMilliseconds()))
    }
}

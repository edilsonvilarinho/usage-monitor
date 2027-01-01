package com.usagemonitor

import com.usagemonitor.data.datasource.CodexSignInRenewalResult
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** Intervalo entre as passadas de renovação do login do Codex. */
internal const val CODEX_SIGN_IN_RENEWAL_INTERVAL_MILLIS = 30 * 60 * 1_000L

/** Diretórios do Codex a verificar: vazio com a fonte desligada; senão a padrão e as extras, sem repetição. */
internal fun codexRenewalHomes(codexEnabled: Boolean, defaultHome: File, extraHomes: List<File>): List<File> {
    if (!codexEnabled) return emptyList()
    return (listOf(defaultHome) + extraHomes).distinctBy { it.absoluteFile.normalize().path }
}

/** Passada imediata e depois uma a cada intervalo; falha de passada vai para [onFailure] e o laço segue. */
internal suspend fun runCodexSignInRenewalLoop(
    renewDue: suspend () -> List<CodexSignInRenewalResult>,
    intervalMillis: Long,
    onResult: (CodexSignInRenewalResult) -> Unit,
    onFailure: (Exception) -> Unit
) {
    while (true) {
        try {
            renewDue().forEach(onResult)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            onFailure(failure)
        }
        delay(intervalMillis)
    }
}

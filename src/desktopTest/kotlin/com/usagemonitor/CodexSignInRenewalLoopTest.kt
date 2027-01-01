package com.usagemonitor

import com.usagemonitor.data.datasource.CodexSignInRenewalOutcome
import com.usagemonitor.data.datasource.CodexSignInRenewalResult
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class CodexSignInRenewalLoopTest {

    private val intervalMillis = 30 * 60 * 1_000L

    @Test
    fun `fonte desligada nao tem diretorio para renovar`() {
        val homes = codexRenewalHomes(false, File("padrao"), listOf(File("extra-a")))

        assertEquals(emptyList(), homes)
    }

    @Test
    fun `padrao e extras em ordem e sem diretorio repetido`() {
        val homes = codexRenewalHomes(
            true,
            File("padrao"),
            listOf(File("extra-a"), File("padrao"), File("extra-a"), File("extra-b"))
        )

        assertEquals(listOf(File("padrao"), File("extra-a"), File("extra-b")), homes)
    }

    @Test
    fun `primeira passada e imediata e a segunda so depois do intervalo`() = runTest {
        val passes = mutableListOf<Long>()
        val scheduler = testScheduler
        val job = launch {
            runCodexSignInRenewalLoop(
                renewDue = {
                    passes += scheduler.currentTime
                    emptyList()
                },
                intervalMillis = intervalMillis,
                onResult = {},
                onFailure = {}
            )
        }

        runCurrent()
        assertEquals(listOf(0L), passes, "a primeira passada devia rodar na hora")

        advanceTimeBy(intervalMillis - 1)
        runCurrent()
        assertEquals(listOf(0L), passes, "a segunda passada não podia vir antes do intervalo")

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(0L, intervalMillis), passes, "a segunda passada devia vir ao fim do intervalo")
        job.cancel()
    }

    @Test
    fun `resultados vao para onResult e falha de uma passada nao para o laco`() = runTest {
        var calls = 0
        val results = mutableListOf<CodexSignInRenewalResult>()
        val failures = mutableListOf<String>()
        val renewed = CodexSignInRenewalResult(File("padrao"), CodexSignInRenewalOutcome.RENEWED)
        val job = launch {
            runCodexSignInRenewalLoop(
                renewDue = {
                    calls++
                    if (calls == 1) throw IllegalStateException("falha de teste")
                    listOf(renewed)
                },
                intervalMillis = intervalMillis,
                onResult = { results += it },
                onFailure = { failures += it.message.orEmpty() }
            )
        }

        runCurrent()
        assertEquals(listOf("falha de teste"), failures, "a falha da primeira passada devia ir para onFailure")

        advanceTimeBy(intervalMillis)
        runCurrent()
        assertEquals(2, calls, "o laco devia seguir depois da falha")
        assertEquals(listOf(renewed), results, "o resultado da segunda passada devia ir para onResult")
        job.cancel()
    }

    @Test
    fun `cancelamento encerra o laco sem virar falha`() = runTest {
        var calls = 0
        val failures = mutableListOf<Exception>()
        val job = launch {
            runCodexSignInRenewalLoop(
                renewDue = {
                    calls++
                    emptyList()
                },
                intervalMillis = intervalMillis,
                onResult = {},
                onFailure = { failures += it }
            )
        }

        runCurrent()
        job.cancel()
        advanceTimeBy(intervalMillis * 3)
        runCurrent()

        assertEquals(1, calls, "cancelado, o laco não podia fazer mais passadas")
        assertTrue(failures.isEmpty(), "cancelamento não é falha de passada")
        assertTrue(job.isCancelled, "o laco devia terminar cancelado")
    }
}

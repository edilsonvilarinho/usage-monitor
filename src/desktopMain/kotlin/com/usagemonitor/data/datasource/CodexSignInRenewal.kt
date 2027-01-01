package com.usagemonitor.data.datasource

import com.usagemonitor.data.AppDataDirectory
import java.io.File
import java.io.OutputStream
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Renova o login do Codex antes do vencimento, sem ler nem gravar o token. */
internal const val CODEX_RENEWAL_MARGIN_MILLIS = 24L * 60 * 60 * 1000

internal enum class CodexSignInRenewalOutcome { RENEWED, REFUSED, CLI_MISSING }

internal data class CodexSignInRenewalResult(val codexHome: File, val outcome: CodexSignInRenewalOutcome)

/** Roda o CLI do Codex que renova o login; bloqueante, chamado fora da thread principal. */
internal fun interface CodexSignInRunner {
    fun run(executable: File, codexHome: File)
}

private val CODEX_REQUEST_LINES = listOf(
    """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"clientInfo":{"name":"usage-monitor","version":"0"}}}""",
    """{"jsonrpc":"2.0","method":"initialized"}""",
    """{"jsonrpc":"2.0","id":2,"method":"account/read","params":{"refreshToken":true}}"""
)

private val CODEX_ANSWER_PATTERN = Regex("\"id\"\\s*:\\s*2(?!\\d)")

/** Expiração do access token em milissegundos, lida do `auth.json`; nulo se ilegível. */
internal fun codexAccessTokenExpiry(authFile: File): Long? {
    return try {
        readExpiryMillis(authFile)
    } catch (failure: Exception) {
        null
    }
}

private fun readExpiryMillis(authFile: File): Long? {
    val root = Json.parseToJsonElement(authFile.readText()).jsonObject
    val accessToken = root["tokens"]?.jsonObject?.get("access_token")?.jsonPrimitive?.contentOrNull ?: return null
    val payload = jwtPayload(accessToken) ?: return null
    val expSeconds = payload["exp"]?.jsonPrimitive?.longOrNull ?: return null
    return expSeconds * 1000L
}

private fun jwtPayload(token: String): JsonObject? {
    val parts = token.split('.')
    if (parts.size < 2) return null
    val decoded = String(Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8)
    return Json.parseToJsonElement(decoded).jsonObject
}

/** Decide quais contas renovar; uma tentativa por expiração, e o CLI ausente não gasta tentativa. */
internal class CodexSignInRenewer(
    private val homes: () -> List<File>,
    private val executableResolver: () -> File? = { findCodexExecutable() },
    private val runner: CodexSignInRunner = SystemCodexSignInRunner(),
    private val nowMillis: () -> Long = { System.currentTimeMillis() }
) {
    private val attemptedExpiry = ConcurrentHashMap<String, Long>()

    suspend fun renewDue(): List<CodexSignInRenewalResult> {
        val results = mutableListOf<CodexSignInRenewalResult>()
        for (home in homes()) {
            val result = renewIfDue(home) ?: continue
            results += result
        }
        return results
    }

    private suspend fun renewIfDue(home: File): CodexSignInRenewalResult? {
        val expiry = codexAccessTokenExpiry(File(home, "auth.json")) ?: return null
        if (expiry - nowMillis() >= CODEX_RENEWAL_MARGIN_MILLIS) return null
        val key = home.absolutePath
        if (attemptedExpiry[key] == expiry) return null
        val executable = executableResolver() ?: return CodexSignInRenewalResult(home, CodexSignInRenewalOutcome.CLI_MISSING)
        attemptedExpiry[key] = expiry
        val outcome = runRenewal(executable, home, expiry)
        return CodexSignInRenewalResult(home, outcome)
    }

    private suspend fun runRenewal(executable: File, home: File, previousExpiry: Long): CodexSignInRenewalOutcome {
        try {
            runInterruptible(Dispatchers.IO) { runner.run(executable, home) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: Exception) {
            return CodexSignInRenewalOutcome.REFUSED
        }
        val renewedExpiry = codexAccessTokenExpiry(File(home, "auth.json"))
        return if (renewedExpiry != null && renewedExpiry > previousExpiry) {
            CodexSignInRenewalOutcome.RENEWED
        } else {
            CodexSignInRenewalOutcome.REFUSED
        }
    }
}

/** Acha o `codex` instalado: no Windows só `.exe` (o `.cmd` do npm não roda sem shell). */
internal fun findCodexExecutable(
    environment: Map<String, String> = System.getenv(),
    windows: Boolean = codexHostIsWindows(),
    userHome: String = System.getProperty("user.home").orEmpty()
): File? {
    val candidates = if (windows) windowsCandidates(environment) else unixCandidates(environment, userHome)
    return candidates.firstOrNull { isRunnable(it, windows) }
}

private fun windowsCandidates(environment: Map<String, String>): List<File> {
    val candidates = mutableListOf<File>()
    val localAppData = environmentValue(environment, "LOCALAPPDATA")
    if (!localAppData.isNullOrBlank()) {
        candidates += File(localAppData, "Programs/OpenAI/Codex/bin/codex.exe")
    }
    pathEntries(environment, ";").forEach { candidates += File(it, "codex.exe") }
    return candidates
}

private fun unixCandidates(environment: Map<String, String>, userHome: String): List<File> {
    val candidates = mutableListOf<File>()
    pathEntries(environment, ":").forEach { candidates += File(it, "codex") }
    if (userHome.isNotBlank()) candidates += File(userHome, ".local/bin/codex")
    candidates += File("/opt/homebrew/bin/codex")
    candidates += File("/usr/local/bin/codex")
    return candidates
}

private fun pathEntries(environment: Map<String, String>, separator: String): List<String> =
    environmentValue(environment, "PATH").orEmpty().split(separator).filter { it.isNotBlank() }

/** Valor da variável pelo nome, sem diferença de maiúsculas: o Windows guarda `Path`, não `PATH`. */
internal fun environmentValue(environment: Map<String, String>, name: String): String? =
    environment.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

private fun isRunnable(file: File, windows: Boolean): Boolean {
    if (!file.isFile) return false
    if (windows) return file.name.endsWith(".exe", ignoreCase = true)
    return file.canExecute()
}

private fun codexHostIsWindows(): Boolean =
    System.getProperty("os.name").orEmpty().startsWith("Windows")

/** Sobe o `codex app-server`, pede a conta com renovação e mata a árvore no fim, mesmo em falha. */
internal class SystemCodexSignInRunner(
    private val commandFor: (File) -> List<String> = { executable -> listOf(executable.absolutePath, "app-server") },
    private val workingDirectory: () -> File = ::codexRenewalWorkingDirectory,
    private val responseTimeoutMillis: Long = 30_000L,
    private val exitTimeoutMillis: Long = 5_000L
) : CodexSignInRunner {

    override fun run(executable: File, codexHome: File) {
        val directory = workingDirectory()
        directory.mkdirs()
        val builder = ProcessBuilder(commandFor(executable)).directory(directory)
        builder.environment()["CODEX_HOME"] = codexHome.absolutePath
        val process = builder.start()
        try {
            exchange(process)
            process.waitFor(exitTimeoutMillis, TimeUnit.MILLISECONDS)
        } finally {
            terminateProcessTree(process)
        }
    }

    private fun exchange(process: Process) {
        val answered = CountDownLatch(1)
        thread(isDaemon = true, name = "codex-renewal-stdout") {
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    if (CODEX_ANSWER_PATTERN.containsMatchIn(line)) answered.countDown()
                }
            } catch (_: Throwable) {
                // O fechamento pelo fim do processo encerra a leitura; nada a relatar.
            }
        }
        // A saída de erro é descartada de propósito: pode conter dados da conta.
        thread(isDaemon = true, name = "codex-renewal-stderr") {
            try {
                process.errorStream.copyTo(OutputStream.nullOutputStream())
            } catch (_: Throwable) {
                // Mesmo fechamento: a leitura cai sem ser um erro da renovação.
            }
        }
        val stdin = process.outputStream.bufferedWriter()
        CODEX_REQUEST_LINES.forEach { stdin.write(it + "\n") }
        stdin.flush()
        if (!answered.await(responseTimeoutMillis, TimeUnit.MILLISECONDS)) {
            throw IllegalStateException("codex app-server sem resposta no prazo")
        }
        stdin.close()
    }
}

private fun codexRenewalWorkingDirectory(): File =
    runCatching { AppDataDirectory.file("codex-renewal-work") }
        .getOrElse { File(".", "${AppDataDirectory.DEFAULT_DIRECTORY_NAME}/codex-renewal-work") }
        .absoluteFile

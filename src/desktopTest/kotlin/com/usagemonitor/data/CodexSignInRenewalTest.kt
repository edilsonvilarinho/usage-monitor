package com.usagemonitor.data

import com.usagemonitor.data.datasource.CodexSignInRenewalOutcome
import com.usagemonitor.data.datasource.CodexSignInRenewalResult
import com.usagemonitor.data.datasource.CodexSignInRenewer
import com.usagemonitor.data.datasource.CodexSignInRunner
import com.usagemonitor.data.datasource.SystemCodexSignInRunner
import com.usagemonitor.data.datasource.codexAccessTokenExpiry
import com.usagemonitor.data.datasource.findCodexExecutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CodexSignInRenewalTest {

    private val nowMillis = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val day = 24 * hour

    private class FakeRunner(private val action: (File, File) -> Unit = { _, _ -> }) : CodexSignInRunner {
        val homes = mutableListOf<File>()

        override fun run(executable: File, codexHome: File) {
            homes += codexHome
            action(executable, codexHome)
        }
    }

    private fun renewingTo(expiryMillis: Long): (File, File) -> Unit =
        { _, home -> writeAuth(home, expiryMillis) }

    private fun home(expiryMillis: Long?): File =
        Files.createTempDirectory("codex-home").toFile().also { writeAuth(it, expiryMillis) }

    private fun writeAuth(home: File, expiryMillis: Long?) {
        val body = if (expiryMillis == null) {
            "{}"
        } else {
            """{"tokens":{"access_token":"${fakeJwt(expiryMillis)}","refresh_token":"fake-refresh"}}"""
        }
        File(home, "auth.json").writeText(body)
    }

    private fun fakeJwt(expiryMillis: Long): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val header = encoder.encodeToString("""{"alg":"none"}""".toByteArray())
        val payload = encoder.encodeToString("""{"exp":${expiryMillis / 1000}}""".toByteArray())
        return "$header.$payload.fake"
    }

    private fun renewer(
        homes: List<File>,
        runner: CodexSignInRunner,
        executable: () -> File? = { File("codex.exe") }
    ) = CodexSignInRenewer(
        homes = { homes },
        executableResolver = executable,
        runner = runner,
        nowMillis = { nowMillis }
    )

    @Test
    fun `conta perto do vencimento e renovada e o exp avancado vira RENEWED`() {
        val home = home(nowMillis + hour)
        val runner = FakeRunner(renewingTo(nowMillis + 10 * day))
        val results = runBlocking { renewer(listOf(home), runner).renewDue() }
        assertEquals(listOf(CodexSignInRenewalResult(home, CodexSignInRenewalOutcome.RENEWED)), results)
    }

    @Test
    fun `conta valida por cinco dias nao chama o runner`() {
        val home = home(nowMillis + 5 * day)
        val runner = FakeRunner()
        val results = runBlocking { renewer(listOf(home), runner).renewDue() }
        assertEquals(emptyList(), results)
        assertTrue(runner.homes.isEmpty(), "o runner não devia ser chamado")
    }

    @Test
    fun `conta vencida chama o runner e sem mudanca no exp vira REFUSED`() {
        val home = home(nowMillis - hour)
        val runner = FakeRunner()
        val results = runBlocking { renewer(listOf(home), runner).renewDue() }
        assertEquals(listOf(CodexSignInRenewalResult(home, CodexSignInRenewalOutcome.REFUSED)), results)
        assertEquals(listOf(home), runner.homes)
    }

    @Test
    fun `mesma exp nao repete a tentativa`() {
        val home = home(nowMillis + hour)
        val runner = FakeRunner()
        val renewer = renewer(listOf(home), runner)
        runBlocking { renewer.renewDue() }
        val second = runBlocking { renewer.renewDue() }
        assertEquals(emptyList(), second)
        assertEquals(1, runner.homes.size, "a mesma exp não pode gerar outra chamada")
    }

    @Test
    fun `exp nova permite outra tentativa`() {
        val home = home(nowMillis + hour)
        val runner = FakeRunner()
        val renewer = renewer(listOf(home), runner)
        runBlocking { renewer.renewDue() }
        writeAuth(home, nowMillis + 2 * hour)
        runBlocking { renewer.renewDue() }
        assertEquals(2, runner.homes.size, "uma exp nova devia permitir a segunda tentativa")
    }

    @Test
    fun `CLI ausente devolve CLI_MISSING e nao consome a tentativa`() {
        val home = home(nowMillis + hour)
        var executable: File? = null
        val runner = FakeRunner(renewingTo(nowMillis + 10 * day))
        val renewer = renewer(listOf(home), runner) { executable }

        val first = runBlocking { renewer.renewDue() }
        assertEquals(listOf(CodexSignInRenewalResult(home, CodexSignInRenewalOutcome.CLI_MISSING)), first)
        assertTrue(runner.homes.isEmpty(), "sem CLI o runner não roda")

        executable = File("codex.exe")
        val second = runBlocking { renewer.renewDue() }
        assertEquals(listOf(CodexSignInRenewalResult(home, CodexSignInRenewalOutcome.RENEWED)), second)
    }

    @Test
    fun `cada conta recebe o proprio CODEX_HOME e uma falha nao impede a seguinte`() {
        val first = home(nowMillis - hour)
        val second = home(nowMillis - hour)
        val runner = FakeRunner { _, codexHome ->
            if (codexHome == first) throw IllegalStateException("falha da primeira conta")
            writeAuth(codexHome, nowMillis + 10 * day)
        }
        val results = runBlocking { renewer(listOf(first, second), runner).renewDue() }
        assertEquals(listOf(first, second), runner.homes)
        assertEquals(
            listOf(
                CodexSignInRenewalResult(first, CodexSignInRenewalOutcome.REFUSED),
                CodexSignInRenewalResult(second, CodexSignInRenewalOutcome.RENEWED)
            ),
            results
        )
    }

    @Test
    fun `cancelamento do runner e relancado`() {
        val home = home(nowMillis - hour)
        val runner = FakeRunner { _, _ -> throw CancellationException("cancelado") }
        assertFailsWith<CancellationException> {
            runBlocking { renewer(listOf(home), runner).renewDue() }
        }
    }

    @Test
    fun `auth json fica intacto quando o runner nao o muda`() {
        val home = home(nowMillis - hour)
        val authFile = File(home, "auth.json")
        val before = authFile.readBytes()
        runBlocking { renewer(listOf(home), FakeRunner()).renewDue() }
        assertContentEquals(before, authFile.readBytes())
    }

    @Test
    fun `exp do access token sai em milissegundos e arquivo ilegivel vira nulo`() {
        val home = home(nowMillis + hour)
        assertEquals(nowMillis + hour, codexAccessTokenExpiry(File(home, "auth.json")))
        assertNull(codexAccessTokenExpiry(File(home, "ausente.json")))
        val broken = home(null)
        assertNull(codexAccessTokenExpiry(File(broken, "auth.json")))
    }

    @Test
    fun `no Windows o resolvedor recusa codex cmd e aceita codex exe no PATH`() {
        val cmdDir = Files.createTempDirectory("codex-path-cmd").toFile()
        File(cmdDir, "codex.cmd").writeText("@echo off")
        val exeDir = Files.createTempDirectory("codex-path-exe").toFile()
        val exe = File(exeDir, "codex.exe").also { it.writeText("fake") }
        val userHome = Files.createTempDirectory("codex-user").toFile().absolutePath

        val onlyCmd = findCodexExecutable(
            environment = mapOf("PATH" to cmdDir.absolutePath),
            windows = true,
            userHome = userHome
        )
        assertNull(onlyCmd, "codex.cmd não pode ser escolhido")

        val withExe = findCodexExecutable(
            environment = mapOf("PATH" to exeDir.absolutePath),
            windows = true,
            userHome = userHome
        )
        assertEquals(exe, withExe)
    }

    @Test
    fun `no Windows o instalador oficial vem antes do PATH`() {
        val localAppData = Files.createTempDirectory("codex-local").toFile()
        val installed = File(localAppData, "Programs/OpenAI/Codex/bin/codex.exe")
        installed.parentFile.mkdirs()
        installed.writeText("fake")
        val pathDir = Files.createTempDirectory("codex-path").toFile()
        File(pathDir, "codex.exe").writeText("fake")

        val found = findCodexExecutable(
            environment = mapOf("LOCALAPPDATA" to localAppData.absolutePath, "PATH" to pathDir.absolutePath),
            windows = true,
            userHome = localAppData.absolutePath
        )
        assertEquals(installed, found)
    }

    @Test
    fun `no Windows a variavel Path e LOCALAPPDATA valem sem diferenca de maiusculas`() {
        val localAppData = Files.createTempDirectory("codex-local-case").toFile()
        val installed = File(localAppData, "Programs/OpenAI/Codex/bin/codex.exe")
        installed.parentFile.mkdirs()
        installed.writeText("fake")
        val pathDir = Files.createTempDirectory("codex-path-case").toFile()
        val onPath = File(pathDir, "codex.exe").also { it.writeText("fake") }
        val userHome = localAppData.absolutePath

        val fromLocal = findCodexExecutable(
            environment = mapOf("Localappdata" to localAppData.absolutePath),
            windows = true,
            userHome = userHome
        )
        assertEquals(installed, fromLocal, "LOCALAPPDATA com outra caixa")

        val fromPath = findCodexExecutable(
            environment = mapOf("Path" to pathDir.absolutePath),
            windows = true,
            userHome = userHome
        )
        assertEquals(onPath, fromPath, "a variável Path do Windows")
    }

    @Test
    fun `fora do Windows acha codex em local bin e a entrada do PATH vem antes`() {
        val userHome = Files.createTempDirectory("codex-unix-home").toFile()
        val local = File(userHome, ".local/bin/codex").also {
            it.parentFile.mkdirs()
            it.writeText("fake")
            it.setExecutable(true)
        }
        val fromHome = findCodexExecutable(environment = emptyMap(), windows = false, userHome = userHome.absolutePath)
        assertEquals(local, fromHome, "sem PATH, ~/.local/bin/codex")

        val pathDir = File("build/codex-unix-path-${UUID.randomUUID()}").apply { mkdirs() }
        val onPath = File(pathDir, "codex").also {
            it.writeText("fake")
            it.setExecutable(true)
        }
        val fromPath = findCodexExecutable(
            environment = mapOf("PATH" to pathDir.path),
            windows = false,
            userHome = userHome.absolutePath
        )
        assertEquals(onPath, fromPath, "a entrada do PATH vem antes de ~/.local/bin")
    }

    @Test
    fun `runner real com processo de resposta normal encerra e recebe CODEX_HOME`() {
        val work = Files.createTempDirectory("codex-runner-work").toFile()
        val home = home(nowMillis + day)
        val pidFile = File(work, "child.txt")
        val runner = SystemCodexSignInRunner(
            commandFor = { childCommand("respond", pidFile) },
            workingDirectory = { work },
            responseTimeoutMillis = 20_000L,
            exitTimeoutMillis = 5_000L
        )
        runner.run(File("codex.exe"), home)
        assertTrue(pidFile.isFile, "o processo de mentira não rodou")
        val lines = pidFile.readLines()
        assertEquals(home.absolutePath, lines[1], "CODEX_HOME do filho")
        assertTrue(awaitDead(lines[0].toLong()), "o processo devia ter encerrado")
    }

    @Test
    fun `runner real mata o processo que nunca responde no prazo`() {
        val work = Files.createTempDirectory("codex-runner-silent").toFile()
        val home = home(nowMillis + day)
        val pidFile = File(work, "child.txt")
        val runner = SystemCodexSignInRunner(
            commandFor = { childCommand("silent", pidFile) },
            workingDirectory = { work },
            responseTimeoutMillis = 8_000L,
            exitTimeoutMillis = 5_000L
        )
        val uncaught = CopyOnWriteArrayList<Throwable>()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, failure -> uncaught += failure }
        try {
            assertFailsWith<IllegalStateException> { runner.run(File("codex.exe"), home) }
            assertTrue(pidFile.isFile, "o processo de mentira não rodou")
            assertTrue(awaitDead(pidFile.readLines()[0].toLong()), "o processo travado devia morrer no prazo")
            Thread.sleep(500L)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        }
        assertEquals(emptyList<Throwable>(), uncaught.toList(), "a leitura do processo morto não pode vazar como exceção não tratada")
    }

    private fun childCommand(mode: String, pidFile: File): List<String> {
        val binary = if (System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)) "java.exe" else "java"
        val java = File(System.getProperty("java.home"), "bin/$binary")
        val classes = File(FakeCodexAppServer::class.java.protectionDomain.codeSource.location.toURI())
        val stdlib = File(kotlin.jvm.internal.Intrinsics::class.java.protectionDomain.codeSource.location.toURI())
        return listOf(
            java.absolutePath,
            "-cp", listOf(classes, stdlib).joinToString(File.pathSeparator),
            FakeCodexAppServer::class.java.name,
            mode,
            pidFile.absolutePath
        )
    }

    private fun awaitDead(pid: Long): Boolean {
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val alive = ProcessHandle.of(pid).map { it.isAlive }.orElse(false)
            if (!alive) return true
            Thread.sleep(50L)
        }
        return false
    }
}

/** Processo filho de mentira: escreve o pid e o CODEX_HOME, responde `"id":2` e sai quando a entrada fecha. */
object FakeCodexAppServer {
    @JvmStatic
    fun main(args: Array<String>) {
        val pidFile = File(args[1])
        pidFile.writeText("${ProcessHandle.current().pid()}\n${System.getenv("CODEX_HOME")}\n")
        if (args[0] == "silent") {
            Thread.sleep(60_000L)
            return
        }
        System.`in`.bufferedReader().forEachLine { line ->
            if (line.contains("\"id\":2")) {
                println("""{"id":2,"result":{"account":null}}""")
                System.out.flush()
            }
        }
    }
}

package com.usagemonitor.data.datasource

import com.usagemonitor.AnthropicProfileLocation
import com.usagemonitor.domain.entity.AnthropicProfileRef
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Origem das credenciais OAuth do Claude Code.
 * Windows e Linux usam `~/.claude/.credentials.json`; no macOS o CLI usa o Keychain (`Claude Code-credentials`).
 */
internal interface AnthropicCredentialStore {

    /** JSON das credenciais, ou `null` quando a origem não tem entrada. */
    fun read(): String?

    fun write(content: String)

    /** Mensagem de erro usada quando [read] devolve `null`. */
    fun missingCredentialsMessage(profileLabel: String): String
}

internal const val KEYCHAIN_CREDENTIALS_SERVICE = "Claude Code-credentials"

// Código `errSecItemNotFound` do `security`: a entrada não existe.
private const val KEYCHAIN_ITEM_NOT_FOUND_EXIT = 44

internal class FileCredentialStore(
    private val credentialsFile: File
) : AnthropicCredentialStore {

    override fun read(): String? {
        if (!credentialsFile.exists()) {
            return null
        }
        return credentialsFile.readText()
    }

    override fun write(content: String) {
        val parentDir = credentialsFile.parentFile
            ?: throw IllegalStateException("Diretório pai do ficheiro de credenciais não encontrado.")
        parentDir.mkdirs()
        val tempFile = File(parentDir, "${credentialsFile.name}.tmp")
        try {
            Files.writeString(tempFile.toPath(), content)
            restrictToOwnerReadWrite(tempFile.toPath())
            try {
                Files.move(
                    tempFile.toPath(),
                    credentialsFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    tempFile.toPath(),
                    credentialsFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
            restrictToOwnerReadWrite(credentialsFile.toPath())
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    override fun missingCredentialsMessage(profileLabel: String): String {
        return "Credenciais não encontradas para o perfil '$profileLabel': ${credentialsFile.absolutePath}. " +
            "Execute o Claude Code CLI com esse CLAUDE_CONFIG_DIR para autenticar."
    }
}

/**
 * Lê e regrava a entrada do Keychain criada pelo Claude Code no macOS.
 *
 * A gravação passa o JSON no `argv` do `security`, que é o formato documentado do
 * comando. Isso expõe o segredo a quem consiga listar processos na máquina durante
 * a chamada; não há alternativa confirmada sem interatividade de terminal.
 */
internal class KeychainCredentialStore(
    private val accountName: String,
    private val commandRunner: (List<String>) -> ShellCommandResult = ::runShellCommand
) : AnthropicCredentialStore {

    /** Entrada ausente devolve `null`; qualquer outra falha lança, sem a saída do comando. */
    override fun read(): String? {
        val result = commandRunner(
            listOf("security", "find-generic-password", "-a", accountName, "-s", KEYCHAIN_CREDENTIALS_SERVICE, "-w")
        )
        if (result.exitCode == KEYCHAIN_ITEM_NOT_FOUND_EXIT) {
            return null
        }
        if (result.exitCode != 0) {
            throw IllegalStateException(
                "Não foi possível ler o Keychain do Claude Code (código ${result.exitCode}). " +
                    "Desbloqueie o Keychain e permita o acesso ao Usage Monitor, depois tente de novo."
            )
        }
        return result.output.trim().takeIf { it.isNotEmpty() }
    }

    override fun write(content: String) {
        val result = commandRunner(
            listOf(
                "security",
                "add-generic-password",
                "-U",
                "-a",
                accountName,
                "-s",
                KEYCHAIN_CREDENTIALS_SERVICE,
                "-w",
                content
            )
        )
        if (result.exitCode != 0) {
            throw IllegalStateException(
                "Falha ao gravar as credenciais renovadas no Keychain (código ${result.exitCode})."
            )
        }
    }

    override fun missingCredentialsMessage(profileLabel: String): String {
        return "Credenciais do Claude Code não encontradas no Keychain para o perfil '$profileLabel' " +
            "(serviço '$KEYCHAIN_CREDENTIALS_SERVICE', conta '$accountName'). " +
            "Execute /login no Claude Code ou confirme com: " +
            "security find-generic-password -s \"$KEYCHAIN_CREDENTIALS_SERVICE\""
    }
}

/**
 * Keychain primeiro, ficheiro como reserva. A origem lida fica guardada e a gravação volta para ela;
 * sem nenhuma origem com credenciais, grava no Keychain.
 */
internal class KeychainFirstCredentialStore(
    private val keychain: KeychainCredentialStore,
    private val file: FileCredentialStore
) : AnthropicCredentialStore {

    private var origin: AnthropicCredentialStore = keychain

    override fun read(): String? {
        val fromKeychain = keychain.read()
        if (fromKeychain != null) {
            origin = keychain
            return fromKeychain
        }
        val fromFile = file.read()
        if (fromFile != null) {
            origin = file
            return fromFile
        }
        origin = keychain
        return null
    }

    override fun write(content: String) {
        origin.write(content)
    }

    override fun missingCredentialsMessage(profileLabel: String): String {
        return keychain.missingCredentialsMessage(profileLabel)
    }
}

internal data class ShellCommandResult(
    val exitCode: Int,
    val output: String
)

internal fun runShellCommand(command: List<String>): ShellCommandResult {
    return runCatching {
        val process = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        ShellCommandResult(exitCode = process.waitFor(), output = output)
    }.getOrElse { error ->
        ShellCommandResult(exitCode = -1, output = error.message.orEmpty())
    }
}

/**
 * No macOS, perfil padrão: Keychain primeiro e ficheiro como reserva, porque o CLI grava no Keychain.
 * Um ficheiro antigo não vence o login válido. Windows, Linux e perfis extras seguem o ficheiro.
 */
internal fun defaultCredentialStore(
    location: AnthropicProfileLocation,
    osName: String = System.getProperty("os.name").orEmpty(),
    userName: String = System.getProperty("user.name").orEmpty(),
    commandRunner: (List<String>) -> ShellCommandResult = ::runShellCommand
): AnthropicCredentialStore {
    val isDefaultProfile = location.profile.id == AnthropicProfileRef.DEFAULT.id
    val file = FileCredentialStore(location.credentialsFile)
    if (isMacOs(osName) && isDefaultProfile) {
        val keychain = KeychainCredentialStore(accountName = userName, commandRunner = commandRunner)
        return KeychainFirstCredentialStore(keychain = keychain, file = file)
    }
    return file
}

internal fun isMacOs(osName: String): Boolean {
    val normalized = osName.lowercase()
    return normalized.contains("mac") || normalized.contains("darwin")
}

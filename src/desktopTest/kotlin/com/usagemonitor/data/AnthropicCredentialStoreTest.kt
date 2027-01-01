package com.usagemonitor.data

import com.usagemonitor.AnthropicProfileLocation
import com.usagemonitor.data.datasource.AnthropicCredentialStore
import com.usagemonitor.data.datasource.FileCredentialStore
import com.usagemonitor.data.datasource.KEYCHAIN_CREDENTIALS_SERVICE
import com.usagemonitor.data.datasource.KeychainCredentialStore
import com.usagemonitor.data.datasource.ShellCommandResult
import com.usagemonitor.data.datasource.defaultCredentialStore
import com.usagemonitor.domain.entity.AnthropicProfileRef
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnthropicCredentialStoreTest {

    private val tempDir: File = createTempDirectory(prefix = "credential-store-test").toFile()
    private val defaultFile: File = File(tempDir, ".credentials.json")

    @AfterTest
    fun cleanup() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `file store reads null when credentials file is missing`() {
        val store = FileCredentialStore(File(tempDir, ".credentials.json"))

        assertNull(store.read())
    }

    @Test
    fun `file store writes and reads back the content`() {
        val credentialsFile = File(tempDir, "nested/.credentials.json")
        val store = FileCredentialStore(credentialsFile)

        store.write("""{"claudeAiOauth":{}}""")

        assertEquals("""{"claudeAiOauth":{}}""", store.read())
    }

    @Test
    fun `keychain store returns trimmed secret when security succeeds`() {
        val commands = mutableListOf<List<String>>()
        val store = KeychainCredentialStore(accountName = "someone") { command ->
            commands += command
            ShellCommandResult(exitCode = 0, output = "{\"claudeAiOauth\":{}}\n")
        }

        assertEquals("""{"claudeAiOauth":{}}""", store.read())
        assertEquals(
            listOf(
                "security",
                "find-generic-password",
                "-a",
                "someone",
                "-s",
                KEYCHAIN_CREDENTIALS_SERVICE,
                "-w"
            ),
            commands.single()
        )
    }

    @Test
    fun `keychain store returns null when entry is absent`() {
        val store = KeychainCredentialStore(accountName = "someone") {
            ShellCommandResult(exitCode = 44, output = "The specified item could not be found in the keychain.")
        }

        assertNull(store.read())
    }

    @Test
    fun `keychain store fails without the command output when the entry cannot be read`() {
        val store = KeychainCredentialStore(accountName = "someone") {
            ShellCommandResult(exitCode = 36, output = "segredo-na-saida")
        }

        val error = assertFailsWith<IllegalStateException> { store.read() }
        assertTrue(error.message.orEmpty().contains("36"))
        assertTrue(error.message.orEmpty().contains("Keychain"))
        assertFalse(error.message.orEmpty().contains("segredo-na-saida"))
    }

    @Test
    fun `keychain store returns null when security prints nothing`() {
        val store = KeychainCredentialStore(accountName = "someone") {
            ShellCommandResult(exitCode = 0, output = "   \n")
        }

        assertNull(store.read())
    }

    @Test
    fun `keychain store updates the existing entry on write`() {
        val commands = mutableListOf<List<String>>()
        val store = KeychainCredentialStore(accountName = "someone") { command ->
            commands += command
            ShellCommandResult(exitCode = 0, output = "")
        }

        store.write("""{"claudeAiOauth":{"accessToken":"rotated"}}""")

        assertEquals(
            listOf(
                "security",
                "add-generic-password",
                "-U",
                "-a",
                "someone",
                "-s",
                KEYCHAIN_CREDENTIALS_SERVICE,
                "-w",
                """{"claudeAiOauth":{"accessToken":"rotated"}}"""
            ),
            commands.single()
        )
    }

    @Test
    fun `keychain store fails loudly when security write fails`() {
        val store = KeychainCredentialStore(accountName = "someone") {
            ShellCommandResult(exitCode = 1, output = "boom")
        }

        val error = assertFailsWith<IllegalStateException> { store.write("{}") }
        assertTrue(error.message.orEmpty().contains("Keychain"))
    }

    @Test
    fun `default store reads the keychain before an older credentials file`() {
        defaultFile.writeText(OLD_FILE_JSON)
        val security = FakeSecurity(ShellCommandResult(exitCode = 0, output = KEYCHAIN_JSON))

        assertEquals(KEYCHAIN_JSON, macDefaultStore(security).read())
    }

    @Test
    fun `default store reads the keychain on macOS when there is no file`() {
        val security = FakeSecurity(ShellCommandResult(exitCode = 0, output = KEYCHAIN_JSON))

        assertEquals(KEYCHAIN_JSON, macDefaultStore(security).read())
    }

    @Test
    fun `default store falls back to the file when the keychain has no item`() {
        defaultFile.writeText(OLD_FILE_JSON)
        val security = FakeSecurity(ShellCommandResult(exitCode = 44, output = "not found"))

        assertEquals(OLD_FILE_JSON, macDefaultStore(security).read())
    }

    @Test
    fun `default store fails with the file present when the keychain cannot be read`() {
        defaultFile.writeText(OLD_FILE_JSON)
        val security = FakeSecurity(ShellCommandResult(exitCode = 36, output = "segredo-na-saida"))

        val error = assertFailsWith<IllegalStateException> { macDefaultStore(security).read() }
        assertFalse(error.message.orEmpty().contains("segredo-na-saida"))
    }

    @Test
    fun `default store writes back to the keychain and leaves the file intact`() {
        defaultFile.writeText(OLD_FILE_JSON)
        val security = FakeSecurity(ShellCommandResult(exitCode = 0, output = KEYCHAIN_JSON))
        val store = macDefaultStore(security)

        store.read()
        store.write(ROTATED_JSON)

        assertTrue(security.commands.any { it.contains("add-generic-password") })
        assertEquals(OLD_FILE_JSON, defaultFile.readText())
    }

    @Test
    fun `default store writes back to the file without calling add-generic-password`() {
        defaultFile.writeText(OLD_FILE_JSON)
        val security = FakeSecurity(ShellCommandResult(exitCode = 44, output = "not found"))
        val store = macDefaultStore(security)

        store.read()
        store.write(ROTATED_JSON)

        assertEquals(ROTATED_JSON, defaultFile.readText())
        assertTrue(security.commands.none { it.contains("add-generic-password") })
    }

    @Test
    fun `default store reports the keychain message when neither origin has credentials`() {
        val security = FakeSecurity(ShellCommandResult(exitCode = 44, output = "not found"))
        val store = macDefaultStore(security)

        assertNull(store.read())
        assertTrue(store.missingCredentialsMessage("Padrão").contains("Keychain"))
    }

    @Test
    fun `default store keeps the file on macOS for extra profiles`() {
        val profile = AnthropicProfileRef(id = "work", label = "Work")
        defaultFile.writeText(OLD_FILE_JSON)
        val security = FakeSecurity(ShellCommandResult(exitCode = 0, output = KEYCHAIN_JSON))

        val store = defaultCredentialStore(
            location = locationFor(profile, defaultFile),
            osName = "Mac OS X",
            userName = "someone",
            commandRunner = security.runner
        )

        assertTrue(store is FileCredentialStore)
        assertEquals(OLD_FILE_JSON, store.read())
        assertTrue(security.commands.isEmpty())
    }

    @Test
    fun `default store never calls security outside macOS`() {
        val security = FakeSecurity(ShellCommandResult(exitCode = 0, output = KEYCHAIN_JSON))

        val store = defaultCredentialStore(
            location = locationFor(AnthropicProfileRef.DEFAULT, defaultFile),
            osName = "Windows 11",
            userName = "someone",
            commandRunner = security.runner
        )
        val linuxStore = defaultCredentialStore(
            location = locationFor(AnthropicProfileRef.DEFAULT, defaultFile),
            osName = "Linux",
            userName = "someone",
            commandRunner = security.runner
        )

        assertTrue(store is FileCredentialStore)
        assertTrue(linuxStore is FileCredentialStore)
        assertNull(store.read())
        assertNull(linuxStore.read())
        assertTrue(security.commands.isEmpty())
    }

    /** Comando `security` falso: registra as chamadas e devolve sempre o mesmo resultado. */
    private class FakeSecurity(private val result: ShellCommandResult) {
        val commands = mutableListOf<List<String>>()
        val runner: (List<String>) -> ShellCommandResult = { command ->
            commands += command
            result
        }
    }

    private fun macDefaultStore(security: FakeSecurity): AnthropicCredentialStore {
        return defaultCredentialStore(
            location = locationFor(AnthropicProfileRef.DEFAULT, defaultFile),
            osName = "Mac OS X",
            userName = "someone",
            commandRunner = security.runner
        )
    }

    private fun locationFor(profile: AnthropicProfileRef, credentialsFile: File): AnthropicProfileLocation {
        return AnthropicProfileLocation(
            profile = profile,
            configDirectory = tempDir,
            credentialsFile = credentialsFile,
            identityFile = File(tempDir, ".claude.json")
        )
    }

    private companion object {
        const val OLD_FILE_JSON = """{"claudeAiOauth":{"accessToken":"arquivo-antigo"}}"""
        const val KEYCHAIN_JSON = """{"claudeAiOauth":{"accessToken":"do-keychain"}}"""
        const val ROTATED_JSON = """{"claudeAiOauth":{"accessToken":"rotated"}}"""
    }
}

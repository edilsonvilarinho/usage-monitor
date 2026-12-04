package com.usagemonitor

import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.repository.NoOpBreadcrumbRecorder
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Troca de chave pelo pedido ao coletor (terminal, bot): chave nova descarta a leitura; a mesma só recoleta (#709). */
class ConfigApplierApiKeyTest {

    private val dir: File = Files.createTempDirectory("usage-monitor-api-key").toFile()
    private val node: Preferences = Preferences.userRoot().node("com.usagemonitor.tests.${UUID.randomUUID()}")
    private val refreshed = mutableListOf<ApiSource>()
    private val discarded = mutableListOf<ApiSource>()

    @AfterTest
    fun cleanup() {
        runCatching {
            node.removeNode()
            node.flush()
        }
        dir.deleteRecursively()
    }

    private fun store() = AppSettingsStore(NoOpBreadcrumbRecorder, null, node, dataFile = { name -> File(dir, name) }, homeDirectory = { dir }, environment = { null })

    private fun applier(store: AppSettingsStore) = ConfigApplier(
        store,
        ConfigHooks(
            refreshSource = { source -> refreshed += source },
            discardReadingAndRefresh = { source -> discarded += source }
        )
    )

    @Test
    fun `the first key for a source discards its reading and does not only collect it`() {
        val store = store()

        applier(store).apply(ConfigChange.SetApiKey(ApiSource.DEEPSEEK.name, "sk-1"))

        assertEquals(listOf(ApiSource.DEEPSEEK), discarded)
        assertTrue(refreshed.isEmpty())
        store.close()
    }

    @Test
    fun `a different key discards the reading of its source`() {
        val store = store()
        val applier = applier(store)
        applier.apply(ConfigChange.SetApiKey(ApiSource.DEEPSEEK.name, "sk-1"))
        discarded.clear()
        refreshed.clear()

        applier.apply(ConfigChange.SetApiKey(ApiSource.DEEPSEEK.name, "sk-2"))

        assertEquals(listOf(ApiSource.DEEPSEEK), discarded)
        assertTrue(refreshed.isEmpty())
        store.close()
    }

    @Test
    fun `the same key after trimming only collects the source again`() {
        val store = store()
        val applier = applier(store)
        applier.apply(ConfigChange.SetApiKey(ApiSource.DEEPSEEK.name, "sk-1"))
        discarded.clear()
        refreshed.clear()

        applier.apply(ConfigChange.SetApiKey(ApiSource.DEEPSEEK.name, "  sk-1  "))

        assertTrue(discarded.isEmpty(), "mesma chave não descarta a leitura")
        assertEquals(listOf(ApiSource.DEEPSEEK), refreshed)
        store.close()
    }
}

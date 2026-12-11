package com.usagemonitor

import com.russhwolf.settings.PreferencesSettings
import com.usagemonitor.domain.entity.DeepSeekBalanceCurrency
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test
import kotlin.test.assertEquals

class DeepSeekCurrencyPreferencesTest {

    @Test
    fun `absent value reads as automatic`() {
        withTestSettings { settings ->
            assertEquals(DeepSeekBalanceCurrency.AUTOMATIC, readPersistedDeepSeekBalanceCurrency(settings))
        }
    }

    @Test
    fun `unknown stored value reads as automatic`() {
        withTestSettings { settings ->
            settings.putString(DEEPSEEK_BALANCE_CURRENCY_KEY, "EUR")

            assertEquals(DeepSeekBalanceCurrency.AUTOMATIC, readPersistedDeepSeekBalanceCurrency(settings))
        }
    }

    @Test
    fun `persist and read round trips USD`() {
        withTestSettings { settings ->
            persistDeepSeekBalanceCurrency(settings, DeepSeekBalanceCurrency.USD)

            assertEquals(DeepSeekBalanceCurrency.USD, readPersistedDeepSeekBalanceCurrency(settings))
        }
    }

    @Test
    fun `persist and read round trips CNY`() {
        withTestSettings { settings ->
            persistDeepSeekBalanceCurrency(settings, DeepSeekBalanceCurrency.CNY)

            assertEquals(DeepSeekBalanceCurrency.CNY, readPersistedDeepSeekBalanceCurrency(settings))
        }
    }

    @Test
    fun `persist and read round trips automatic after a fixed choice`() {
        withTestSettings { settings ->
            persistDeepSeekBalanceCurrency(settings, DeepSeekBalanceCurrency.CNY)
            persistDeepSeekBalanceCurrency(settings, DeepSeekBalanceCurrency.AUTOMATIC)

            assertEquals(DeepSeekBalanceCurrency.AUTOMATIC, readPersistedDeepSeekBalanceCurrency(settings))
        }
    }

    private fun withTestSettings(block: (PreferencesSettings) -> Unit) {
        val nodeName = "com.usagemonitor.tests.${UUID.randomUUID()}"
        val preferencesNode = Preferences.userRoot().node(nodeName)
        try {
            block(PreferencesSettings(preferencesNode))
        } finally {
            runCatching {
                preferencesNode.removeNode()
                preferencesNode.flush()
            }
        }
    }
}

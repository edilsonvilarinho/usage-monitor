package com.usagemonitor.presentation.ui.components

import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.DeepSeekBalanceCurrency
import kotlin.test.Test
import kotlin.test.assertEquals

/** Casos de `prototipos/issue-740-a/index.html` :437-450 (`hintText`), em PT e EN. */
class DeepSeekCurrencyHintTest {

    @Test
    fun `automatic with a USD reading says it uses USD because the account has a dollar balance`() {
        assertEquals(
            "Automático: usa USD, porque a conta tem saldo em dólar.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.AUTOMATIC, "USD", AppLanguage.PT)
        )
        assertEquals(
            "Automatic: uses USD because the account has a dollar balance.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.AUTOMATIC, "USD", AppLanguage.EN)
        )
    }

    @Test
    fun `automatic with another reading names the only currency with a balance`() {
        assertEquals(
            "Automático: usa CNY, a única moeda com saldo nesta conta.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.AUTOMATIC, "CNY", AppLanguage.PT)
        )
        assertEquals(
            "Automatic: uses CNY, the only currency with a balance on this account.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.AUTOMATIC, "CNY", AppLanguage.EN)
        )
    }

    @Test
    fun `automatic without a reading describes the USD-first rule`() {
        assertEquals(
            "Automático: USD quando a conta tem saldo em dólar; senão, a moeda com saldo.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.AUTOMATIC, null, AppLanguage.PT)
        )
        assertEquals(
            "Automatic: USD when the account has a dollar balance; otherwise, the currency with a balance.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.AUTOMATIC, null, AppLanguage.EN)
        )
    }

    @Test
    fun `fixed choice matching the shown currency or without a reading says the card shows that balance`() {
        assertEquals(
            "Escolha fixa: o card mostra o saldo em CNY.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.CNY, "CNY", AppLanguage.PT)
        )
        assertEquals(
            "Fixed choice: the card shows the CNY balance.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.CNY, null, AppLanguage.EN)
        )
    }

    @Test
    fun `fixed choice without its balance says the app fell back to automatic and names the shown currency`() {
        assertEquals(
            "Sem saldo em CNY nesta conta: o app voltou ao automático, que usa USD.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.CNY, "USD", AppLanguage.PT)
        )
        assertEquals(
            "No CNY balance on this account: the app fell back to automatic, which uses USD.",
            deepSeekCurrencyHint(DeepSeekBalanceCurrency.CNY, "USD", AppLanguage.EN)
        )
    }
}

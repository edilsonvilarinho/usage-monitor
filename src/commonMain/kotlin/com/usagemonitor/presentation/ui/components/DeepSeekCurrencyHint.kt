package com.usagemonitor.presentation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.usagemonitor.domain.entity.AppLanguage
import com.usagemonitor.domain.entity.DeepSeekBalanceCurrency
import com.usagemonitor.presentation.ui.localized
import com.usagemonitor.presentation.ui.theme.AppSpacing

/** Marca do sub-row da moeda do saldo DeepSeek, logo abaixo da linha da fonte. */
const val DEEPSEEK_CURRENCY_SUB_ROW_TEST_TAG = "deepSeekCurrencySubRow"

/** Divisória embaixo da sub-linha, igual à das outras linhas do painel. */
const val DEEPSEEK_CURRENCY_SUB_ROW_DIVIDER_TEST_TAG = "deepSeekCurrencySubRowDivider"

/**
 * Dica da moeda do saldo, em texto (`prototipos/issue-740-a/index.html` :437-450).
 *
 * `shownCurrency` é a moeda em que o último saldo chegou, ou `null` sem leitura.
 * Automático nunca é descrito como fixo; escolha fixa sem saldo nessa moeda diz
 * que o app voltou ao automático e qual moeda ele está usando.
 */
internal fun deepSeekCurrencyHint(
    choice: DeepSeekBalanceCurrency,
    shownCurrency: String?,
    language: AppLanguage
): String {
    val fixedCode = choice.isoCode
    return when {
        choice == DeepSeekBalanceCurrency.AUTOMATIC && shownCurrency == "USD" -> localized(
            language,
            "Automático: usa USD, porque a conta tem saldo em dólar.",
            "Automatic: uses USD because the account has a dollar balance."
        )
        choice == DeepSeekBalanceCurrency.AUTOMATIC && shownCurrency != null -> localized(
            language,
            "Automático: usa $shownCurrency, a única moeda com saldo nesta conta.",
            "Automatic: uses $shownCurrency, the only currency with a balance on this account."
        )
        choice == DeepSeekBalanceCurrency.AUTOMATIC -> localized(
            language,
            "Automático: USD quando a conta tem saldo em dólar; senão, a moeda com saldo.",
            "Automatic: USD when the account has a dollar balance; otherwise, the currency with a balance."
        )
        shownCurrency == null || shownCurrency == fixedCode -> localized(
            language,
            "Escolha fixa: o card mostra o saldo em $fixedCode.",
            "Fixed choice: the card shows the $fixedCode balance."
        )
        else -> localized(
            language,
            "Sem saldo em $fixedCode nesta conta: o app voltou ao automático, que usa $shownCurrency.",
            "No $fixedCode balance on this account: the app fell back to automatic, which uses $shownCurrency."
        )
    }
}

/**
 * Sub-linha da moeda do saldo, logo abaixo do DeepSeek quando a fonte está ligada.
 *
 * Recuo de 14dp à esquerda para ficar sob o nome da fonte, como no protótipo
 * (:112, :115, :121). STATELESS: a escolha chega por parâmetro e sai por
 * [onChange].
 */
@Composable
internal fun DeepSeekCurrencySubRow(
    choice: DeepSeekBalanceCurrency,
    shownCurrency: String?,
    language: AppLanguage,
    onChange: (DeepSeekBalanceCurrency) -> Unit,
    modifier: Modifier = Modifier
) {
    val choices = DeepSeekBalanceCurrency.entries
    val automaticLabel = localized(language, "Automático", "Automatic")
    Column(
        modifier = modifier
            .testTag(DEEPSEEK_CURRENCY_SUB_ROW_TEST_TAG)
            .padding(
                start = AppSpacing.md + 14.dp,
                end = AppSpacing.md,
                top = AppSpacing.sm,
                bottom = AppSpacing.md
            ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
    ) {
        Text(
            text = localized(language, "MOEDA DO SALDO", "BALANCE CURRENCY"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        AppSegmentedControl(
            options = choices.map { currency ->
                AppSegment(label = currency.isoCode ?: automaticLabel)
            },
            selectedIndex = choices.indexOf(choice),
            onSelect = { index -> onChange(choices[index]) }
        )
        Text(
            text = deepSeekCurrencyHint(choice, shownCurrency, language),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

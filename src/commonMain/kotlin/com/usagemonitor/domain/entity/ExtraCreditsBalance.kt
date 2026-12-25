package com.usagemonitor.domain.entity

/**
 * Saldo de créditos extras de uma conta, lido da resposta de uso do fornecedor.
 *
 * `amount` é quantidade de créditos, não dinheiro: não carrega símbolo de moeda.
 * `unlimited` dispensa o valor, então `amount` fica nulo nesse caso.
 */
data class ExtraCreditsBalance(
    val unlimited: Boolean,
    val amount: Double?
)

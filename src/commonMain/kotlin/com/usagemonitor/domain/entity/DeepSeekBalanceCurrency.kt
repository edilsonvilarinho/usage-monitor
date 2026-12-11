package com.usagemonitor.domain.entity

/**
 * Moeda do saldo DeepSeek escolhida pelo usuário.
 *
 * `AUTOMATIC` mantém a regra de escolha de `balance_infos` que já existia. `USD` e `CNY` escolhem a
 * entrada daquela moeda mesmo com saldo zero, porque zero ali é um valor real e não ausência de dado.
 */
enum class DeepSeekBalanceCurrency(val isoCode: String?) {
    AUTOMATIC(null),
    USD("USD"),
    CNY("CNY")
}

package com.usagemonitor.domain.entity

import kotlin.time.Instant

/**
 * Agrega todas as cotas de uso de UMA API (Anthropic ou MiniMax).
 *
 * Anthropic → uma única QuotaInfo (tokens da janela de rate limit)
 * MiniMax   → múltiplas QuotaInfo, uma por modelo
 */
data class ApiUsageStats(
    // Identificador estável da fonte para filtros e lógica da UI.
    val source: ApiSource,

    // Identifica o card/coleta. Para Anthropic inclui o perfil de credenciais.
    val targetKey: UsageTargetKey = UsageTargetKey.forSource(source),

    // Nome da API: "Anthropic" ou "MiniMax"
    val apiName: String,

    // Lista de cotas. Para Anthropic terá 1 item; para MiniMax, vários.
    val quotas: List<QuotaInfo>,

    // Identidade da conta que originou esta coleta. Obrigatória para fontes
    // autenticadas que persistem histórico separado por conta.
    val accountContext: UsageAccountContext? = null,

    // Apelido local do perfil monitorado; não participa da identidade histórica.
    val profileLabel: String? = null,

    // Avisos não fatais que a UI pode expor sem rebaixar a fonte para erro.
    val notices: Set<ApiUsageNotice> = emptySet(),

    // Plano da conta ("Max 20x", "ChatGPT Plus"), quando o fornecedor informa.
    // Campo novo com default: as fontes que não sabem o plano continuam iguais.
    val planLabel: String? = null,

    // Quando esta leitura foi coletada (issue #269). Nula nas leituras que ainda
    // não passaram pelo painel. É por ele que a leitura mantida depois de uma
    // falha diz a idade e é descartada passados `MAX_STALE_READING_AGE`.
    val fetchedAt: Instant? = null,

    /**
     * Resets guardados que a conta Codex ainda pode usar, lidos de `rate_limit_reset_credits`
     * (issue #571). `null` = não informado, nada a mostrar; `0` = informado, nenhum disponível.
     * Campo novo com default: as demais fontes continuam nulas.
     */
    val bankedResetCount: Int? = null,

    /**
     * Saldo de créditos extras da conta Codex (`credits` do `wham/usage`). `null` = não informado,
     * sem linha no balão. Campo novo com default: as demais fontes continuam nulas.
     */
    val extraCredits: ExtraCreditsBalance? = null
)

enum class ApiUsageNotice {
    WEEKLY_QUOTA_UNAVAILABLE,
    SOURCE_UNSTABLE,

    /**
     * A conta tem créditos de uso, mas a coleta não trouxe valores utilizáveis.
     *
     * Distingue "a fonte não respondeu os créditos" de "esta conta não tem
     * créditos", que até agosto de 2026 eram a mesma tela em branco.
     */
    EXTRA_CREDITS_UNAVAILABLE
}

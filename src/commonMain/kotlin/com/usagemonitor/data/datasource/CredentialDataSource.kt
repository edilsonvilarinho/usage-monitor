package com.usagemonitor.data.datasource

import com.usagemonitor.domain.entity.redactedSecret
/**
 * Interface para leitura de credenciais locais.
 *
 * Está no commonMain (código comum) mas a implementação fica no desktopMain
 * porque usa java.io.File, que é específico da JVM.
 *
 * Este é o padrão de Inversão de Dependência aplicado entre camadas de
 * plataforma: o código comum define O QUE precisa; a plataforma define COMO.
 */
interface CredentialDataSource {
    /**
     * Lê a sessão OAuth do Claude.ai junto da identidade da conta ativa.
     * Lança exceção se as credenciais ou a identidade não estiverem disponíveis.
     */
    suspend fun loadAnthropicSession(): AnthropicSession

    suspend fun loadAnthropicSession(
        profile: com.usagemonitor.domain.entity.AnthropicProfileRef
    ): AnthropicSession = loadAnthropicSession()

    suspend fun isAnthropicSessionCurrent(session: AnthropicSession): Boolean = true

    suspend fun isAnthropicSessionCurrent(
        profile: com.usagemonitor.domain.entity.AnthropicProfileRef,
        session: AnthropicSession
    ): Boolean = isAnthropicSessionCurrent(session)
}

data class AnthropicSession(
    val accessToken: String,
    val accountContext: com.usagemonitor.domain.entity.UsageAccountContext,
    /** `claudeAiOauth.subscriptionType` do arquivo: "max", "pro". Só para o rótulo do plano. */
    val subscriptionType: String? = null,
    /** `claudeAiOauth.rateLimitTier`: "default_claude_max_20x". */
    val rateLimitTier: String? = null,
    /** `planDisplayName` de `oauthAccount` no `.claude.json`: o plano como o Claude Code o mostra. */
    val planDisplayName: String? = null
) {
    /** Segredo nunca no `toString` (log, relatório de bug, mensagem de exceção). */
    override fun toString(): String =
        "AnthropicSession(accessToken=${redactedSecret(accessToken)}, accountContext=$accountContext, " +
            "subscriptionType=$subscriptionType, rateLimitTier=$rateLimitTier, planDisplayName=$planDisplayName)"
}

package com.usagemonitor.data.datasource

import com.usagemonitor.domain.entity.redactedSecret
import com.usagemonitor.AnthropicProfileLocation
import com.usagemonitor.data.dto.CredentialsFileDto
import com.usagemonitor.data.dto.OAuthCredentialsDto
import com.usagemonitor.domain.entity.AnthropicProfileRef
import com.usagemonitor.domain.entity.ApiSource
import com.usagemonitor.domain.entity.UsageAccountContext
import com.usagemonitor.domain.entity.UsageAccountKey
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

private const val REFRESH_MARGIN_MS = 5 * 60 * 1000L  // renova se expira em menos de 5 min

// Espelhados da configuração de produção do binário do Claude Code CLI
// (`TOKEN_URL` e `CLIENT_ID`). O endpoint valida o formato do corpo antes de
// olhar o grant: sem `client_id` responde HTTP 400 "Invalid request format"
// com qualquer refresh token, e era por isso que a renovação nunca funcionava.
// O client id é público — vem embutido no binário distribuído do CLI.
private const val OAUTH_REFRESH_URL = "https://platform.claude.com/v1/oauth/token"

/** Prazo da renovação do token, maior que os 15 s do GET de uso (issue #269). */
private const val OAUTH_REFRESH_TIMEOUT_MILLIS = 25_000L
private const val CLAUDE_CODE_OAUTH_CLIENT_ID = "9d1c250a-e61b-44d9-88ed-5944d1962f5e"
private val DEFAULT_OAUTH_SCOPES = listOf(
    "user:profile",
    "user:inference",
    "user:sessions:claude_code",
    "user:mcp_servers",
    "user:file_upload"
)
private const val CLAUDE_AI_OAUTH_KEY = "claudeAiOauth"

internal class LocalCredentialDataSource(
    private val httpClient: HttpClient,
    // Costura de teste: permite apontar para um diretório temporário em vez de ~/.claude.
    private val homeDirProvider: () -> String = {
        System.getProperty("user.home")
            ?: throw IllegalStateException("Propriedade 'user.home' não disponível")
    },
    private val claudeConfigFileProvider: (String) -> File = { homeDir -> File(homeDir, ".claude.json") },
    private val profileLocationProvider: (AnthropicProfileRef) -> AnthropicProfileLocation? = { profile ->
        if (profile.id == AnthropicProfileRef.DEFAULT.id) {
            val homeDir = homeDirProvider()
            AnthropicProfileLocation(
                profile = profile,
                configDirectory = File(homeDir, ".claude"),
                credentialsFile = File(homeDir, ".claude/.credentials.json"),
                identityFile = claudeConfigFileProvider(homeDir)
            )
        } else {
            null
        }
    },
    // Costura de teste: permite trocar a origem das credenciais (ficheiro ou Keychain).
    private val credentialStoreProvider: (AnthropicProfileLocation) -> AnthropicCredentialStore = { location ->
        defaultCredentialStore(location)
    }
) : CredentialDataSource {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val profileMutexes = mutableMapOf<String, Mutex>()

    override suspend fun loadAnthropicSession(): AnthropicSession {
        return loadAnthropicSession(AnthropicProfileRef.DEFAULT)
    }

    override suspend fun loadAnthropicSession(profile: AnthropicProfileRef): AnthropicSession {
        val mutex = synchronized(profileMutexes) {
            profileMutexes.getOrPut(profile.id) { Mutex() }
        }
        return mutex.withLock {
            val location = resolveLocation(profile)
            val now = System.currentTimeMillis()
            val store = credentialStoreProvider(location)
            val originalContent = store.read()
                ?: throw IllegalStateException(store.missingCredentialsMessage(profile.label))

            var creds = json.decodeFromString<CredentialsFileDto>(originalContent)
            val needsRefresh = creds.claudeAiOauth.expiresAt - now < REFRESH_MARGIN_MS

            if (needsRefresh && creds.claudeAiOauth.refreshToken.isNotEmpty()) {
                creds = refreshToken(store, originalContent, creds)
            }

            val accessToken = creds.claudeAiOauth.accessToken.ifBlank {
                throw IllegalStateException("Credenciais do Claude Code inválidas: accessToken ausente.")
            }

            val account = loadOauthAccount(location)
            AnthropicSession(
                accessToken = accessToken,
                accountContext = accountContextOf(account),
                subscriptionType = creds.claudeAiOauth.subscriptionType,
                rateLimitTier = creds.claudeAiOauth.rateLimitTier,
                planDisplayName = account.planDisplayName
            )
        }
    }

    override suspend fun isAnthropicSessionCurrent(
        profile: AnthropicProfileRef,
        session: AnthropicSession
    ): Boolean {
        val location = resolveLocation(profile)
        val storedContent = credentialStoreProvider(location).read() ?: return false

        return try {
            val creds = json.decodeFromString<CredentialsFileDto>(storedContent)
            val currentAccount = accountContextOf(loadOauthAccount(location))
            creds.claudeAiOauth.accessToken == session.accessToken &&
                currentAccount.key == session.accountContext.key
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            false
        }
    }

    private fun resolveLocation(profile: AnthropicProfileRef): AnthropicProfileLocation {
        return profileLocationProvider(profile)
            ?: throw IllegalStateException("Perfil Anthropic não configurado: ${profile.label}.")
    }

    override suspend fun isAnthropicSessionCurrent(session: AnthropicSession): Boolean {
        return isAnthropicSessionCurrent(AnthropicProfileRef.DEFAULT, session)
    }

    private fun loadOauthAccount(location: AnthropicProfileLocation): ClaudeOauthAccountDto {
        val configFile = location.identityFile
        if (!configFile.exists()) {
            throw IllegalStateException(
                "Identidade do Claude Code não encontrada: ${configFile.absolutePath}. " +
                    "Execute /login no Claude Code para autenticar."
            )
        }

        val config = json.decodeFromString<ClaudeConfigDto>(configFile.readText())
        return config.oauthAccount
            ?: throw IllegalStateException("Identidade do Claude Code inválida: oauthAccount ausente.")
    }

    private fun accountContextOf(account: ClaudeOauthAccountDto): UsageAccountContext {
        val providerAccountId = account.accountUuid.ifBlank {
            throw IllegalStateException("Identidade do Claude Code inválida: accountUuid ausente.")
        }
        val email = account.emailAddress.ifBlank {
            throw IllegalStateException("Identidade do Claude Code inválida: emailAddress ausente.")
        }

        return UsageAccountContext(
            key = UsageAccountKey(
                source = ApiSource.ANTHROPIC,
                providerAccountId = providerAccountId,
                workspaceId = account.organizationUuid?.ifBlank { null }
            ),
            email = email,
            workspaceName = account.organizationName?.ifBlank { null }
        )
    }

    private suspend fun refreshToken(
        store: AnthropicCredentialStore,
        originalContent: String,
        creds: CredentialsFileDto
    ): CredentialsFileDto {
        // Escopo igual ao do CLI: os do ficheiro quando existem, senão os default.
        // Pedir a lista fixa numa conta que tem menos escopos seria pedir permissão
        // que ela não concedeu.
        val scopes = creds.claudeAiOauth.scopes.ifEmpty { DEFAULT_OAUTH_SCOPES }
        // `preparePost` + `execute`: o `post` lê o corpo inteiro antes de devolver (SaveBody), e
        // um 429 de corpo quebrado cairia lá em vez de no `throwIfRateLimited`.
        val response = httpClient.preparePost(OAUTH_REFRESH_URL) {
            // A renovação tem prazo próprio, maior que o do GET de uso (issue #269):
            // é o que o ai-usagebar usa, e o endpoint de token é o mais lento dos dois.
            timeout {
                requestTimeoutMillis = OAUTH_REFRESH_TIMEOUT_MILLIS
                socketTimeoutMillis = OAUTH_REFRESH_TIMEOUT_MILLIS
            }
            contentType(ContentType.Application.Json)
            setBody(
                TokenRefreshRequest(
                    grant_type = "refresh_token",
                    refresh_token = creds.claudeAiOauth.refreshToken,
                    client_id = CLAUDE_CODE_OAUTH_CLIENT_ID,
                    scope = scopes.joinToString(" ")
                )
            )
        }.execute { httpResponse ->
            readTokenRefreshResponse(httpResponse, creds)
        } ?: return creds

        val newAccessToken = response.accessToken
            ?: throw IllegalStateException("Token refresh retornou sem access_token")
        val newRefreshToken = response.refreshToken ?: creds.claudeAiOauth.refreshToken
        val newExpiresAt = if (response.expiresIn != null) {
            System.currentTimeMillis() + response.expiresIn * 1000
        } else {
            creds.claudeAiOauth.expiresAt
        }

        val updated = creds.copy(
            claudeAiOauth = creds.claudeAiOauth.copy(
                accessToken = newAccessToken,
                refreshToken = newRefreshToken,
                expiresAt = newExpiresAt
            )
        )
        if (store.read() != originalContent) {
            throw IllegalStateException("As credenciais do Claude Code mudaram durante a renovação; a coleta será repetida.")
        }

        store.write(
            patchedCredentialsJson(
                originalContent = originalContent,
                accessToken = newAccessToken,
                refreshToken = newRefreshToken,
                expiresAt = newExpiresAt
            )
        )
        return updated
    }

    /**
     * Corpo da renovação, ou nulo quando o refresh foi recusado com o access token ainda válido.
     * Erro lança aqui, antes de desserializar: corpo `{"type":"error"}` sairia como "sem access_token".
     */
    private suspend fun readTokenRefreshResponse(
        httpResponse: HttpResponse,
        creds: CredentialsFileDto
    ): TokenRefreshResponse? {
        if (httpResponse.status.isSuccess()) {
            return httpResponse.body<TokenRefreshResponse>()
        }
        // Um 429 do endpoint de token também arma o backoff (issue #269, lição
        // do ai-usagebar): sem isso o poll seguinte renovaria de novo.
        throwIfRateLimited(httpResponse, "Token refresh")
        // Refresh token recusado (ex.: `400 invalid_grant`) com o access token ainda válido: segue
        // com ele, e o GET de uso decide. Token já vencido mantém a falha. Nada é regravado aqui.
        if (keepsSessionAfterRejectedRefresh(httpResponse.status.value, creds.claudeAiOauth.expiresAt)) {
            return null
        }
        val body = httpResponse.bodyAsText()
        throw IllegalStateException(
            "Token refresh falhou (HTTP ${httpResponse.status.value}): $body"
        )
    }

    /**
     * 4xx de rejeição com o access token ainda não vencido. 429 e 408 são falhas temporárias
     * (o 429 já lançou em `throwIfRateLimited`); 5xx também nunca cai aqui.
     */
    private fun keepsSessionAfterRejectedRefresh(statusCode: Int, accessTokenExpiresAt: Long): Boolean {
        val isTemporary = statusCode == HttpStatusCode.TooManyRequests.value ||
            statusCode == HttpStatusCode.RequestTimeout.value
        val isClientError = statusCode in 400..499 && !isTemporary
        return isClientError && accessTokenExpiresAt > System.currentTimeMillis()
    }

    /**
     * Regrava o ficheiro trocando só os três campos renovados.
     *
     * Serializar [CredentialsFileDto] de volta apagaria em silêncio todo nó que o
     * app não declara — `mcpOAuth` (autenticação dos MCP servers),
     * `refreshTokenExpiresAt` e o que a Anthropic acrescentar depois —, porque o
     * `Json` usa `ignoreUnknownKeys`. O DTO continua servindo a leitura.
     */
    private fun patchedCredentialsJson(
        originalContent: String,
        accessToken: String,
        refreshToken: String,
        expiresAt: Long
    ): String {
        val root = json.parseToJsonElement(originalContent).jsonObject
        val oauth = root[CLAUDE_AI_OAUTH_KEY]?.jsonObject ?: JsonObject(emptyMap())
        val patchedOauth = JsonObject(
            oauth.toMutableMap().apply {
                put("accessToken", JsonPrimitive(accessToken))
                put("refreshToken", JsonPrimitive(refreshToken))
                put("expiresAt", JsonPrimitive(expiresAt))
            }
        )
        val patchedRoot = JsonObject(
            root.toMutableMap().apply {
                put(CLAUDE_AI_OAUTH_KEY, patchedOauth)
            }
        )
        return json.encodeToString(JsonObject.serializer(), patchedRoot)
    }

    @Serializable
    private data class TokenRefreshRequest(
        @SerialName("grant_type") val grant_type: String,
        @SerialName("refresh_token") val refresh_token: String,
        @SerialName("client_id") val client_id: String,
        @SerialName("scope") val scope: String,
    ) {
        /** Segredo nunca no `toString` (log, relatório de bug, mensagem de exceção). */
        override fun toString(): String =
            "TokenRefreshRequest(grant_type=$grant_type, refresh_token=${redactedSecret(refresh_token)}, client_id=$client_id, scope=$scope)"
    }

    @Serializable
    private data class TokenRefreshResponse(
        @SerialName("access_token") val accessToken: String? = null,
        @SerialName("refresh_token") val refreshToken: String? = null,
        @SerialName("expires_in") val expiresIn: Long? = null,
    ) {
        /** Segredo nunca no `toString` (log, relatório de bug, mensagem de exceção). */
        override fun toString(): String =
            "TokenRefreshResponse(accessToken=${redactedSecret(accessToken)}, refreshToken=${redactedSecret(refreshToken)}, expiresIn=$expiresIn)"
    }

    @Serializable
    private data class ClaudeConfigDto(
        @SerialName("oauthAccount") val oauthAccount: ClaudeOauthAccountDto? = null
    )

    @Serializable
    private data class ClaudeOauthAccountDto(
        @SerialName("accountUuid") val accountUuid: String = "",
        @SerialName("emailAddress") val emailAddress: String = "",
        @SerialName("organizationUuid") val organizationUuid: String? = null,
        @SerialName("organizationName") val organizationName: String? = null,
        @SerialName("planDisplayName") val planDisplayName: String? = null
    )
}

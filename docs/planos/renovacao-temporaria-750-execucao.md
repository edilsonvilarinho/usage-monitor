# Falha temporária da renovação Anthropic não pede login — issue #750

Procedência: Claude Opus 5.6 (orquestração), Claude Code CLI no Windows 11, 2026-12-25, branch `fix/issue-750-refresh-temporary`, base `origin/main`
(`17fe808d`), commits com a identidade `claude <claude@anthropic.com>`. Implementação pelo agente `backend-dev` (modelo do
frontmatter em `.claude/agents/`).

## Objetivo

Renovação com 408 ou 5xx mostra indisponibilidade temporária; só recusa definitiva pede login.

## Fatos confirmados (leitura do código em `17fe808d`)

- `LocalCredentialDataSource.kt`, `refreshToken`: 429 sai tipado; os demais viram `"Token refresh falhou (HTTP <status>): <corpo>"`.
- `UiState.kt`: `"Token refresh falhou"` e `"Token refresh failed"` estão em `ANTHROPIC_CREDENTIAL_MARKERS`;
  `SERVICE_UNAVAILABLE_MARKERS` só conhece `HTTP 503`.
- `keepsSessionAfterRejectedRefresh` aceita todo 4xx fora 429, inclusive 408.
- `RetryAfter.kt`, `throwIfRateLimited`: lê o corpo antes de lançar; corpo ilegível perde o `Retry-After`.

## Decisões

- Temporário = 408 ou 500..599. A classificação da tela vale só para a mensagem de **renovação** (`Token refresh
  falhou|failed (HTTP <status>)`), por função própria em `UiState.kt`, testada antes do banner de credencial. Não
  acrescentar `HTTP 500` aos marcadores genéricos: mudaria o banner das outras fontes.
- 408 lança a falha temporária mesmo com o access token válido, igual ao 5xx.
- 429 com corpo ilegível lança `RateLimitedException` com o `Retry-After` do cabeçalho e mensagem sem corpo.
  `CancellationException` é relançada antes de qualquer `catch` amplo (`CancellationArchitectureRulesTest`).

## Atividades

- A01 — este plano.
- A02 — tela: `DashboardScreenWarningsTest` com 408, 500, 502, 503, 504 (temporário) e 400, 401 (login).
- A03 — dados: 408 em `LocalCredentialDataSourceTest`; 429 com falha na leitura do corpo.

## Ponto de situação

| Id | Execução | Resultado |
|---|---|---|
| A01 | plano escrito com os fatos acima; sem harness (documento) | — |
| A02 | vermelho: `gradlew.bat desktopTest` do recorte → `DashboardScreenWarningsTest.kt:205` `HTTP 408 expected:<… [temporariamente indisponível]> but was:<… [precisa de autenticação]>`; `UiStateTest` `HTTP 500`; `DashboardViewModelReadingDiscardTest` (a queda apagava a última leitura). A classificação mudou no predicado, e não só no banner: `isConfigurationIssue` fazia `statsRetainedAfterFailure` descartar as cotas já lidas. Verde: recorte de tela, dados e arquitetura → 979 testes, 0 falhas | verde |
| A03 | vermelho: 408 com access token válido → `Expected … IllegalStateException to be thrown, but was completed successfully`; 429 com corpo ilegível → `Expected … RateLimitedException … but was ClosedByteChannelException: corpo interrompido`. O segundo falhava dentro do `httpClient.post`: o `SaveBody` do Ktor lê o corpo antes de devolver a resposta, então a renovação passou a usar `preparePost().execute { }`. Verde: o mesmo recorte de 979 testes, 0 falhas | verde |

## Problemas em aberto e riscos

- As requisições de `RemoteApiDataSource` seguem com `get()`: um 429 de corpo ilegível nelas ainda perde o `Retry-After`,
  pelo mesmo `SaveBody`. Fora desta issue, que trata da renovação.

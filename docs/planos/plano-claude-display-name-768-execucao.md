# Rótulo do plano Claude pelo `planDisplayName` — issue #768

Procedência: Claude Opus 5.6, Claude Code CLI no Windows 11, 2027-01-01, branch `fix/issue-768-plan-display-name`,
commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Conta que trocou de plano (Max 5x → Ultra) mostra o plano atual, e não o que ficou gravado junto do token OAuth.

## Fatos confirmados (2027-01-01, `9763b3b5`)

- `AnthropicRepositoryImpl.kt:87` monta o rótulo só com `subscriptionType` e `rateLimitTier` (leitura do código).
- `LocalCredentialDataSource.loadAccountContext` já lê o `oauthAccount` do arquivo de identidade do perfil, sem o campo
  `planDisplayName` no DTO (leitura do código).
- O `.claude.json` desta máquina **não** tem `planDisplayName`
  (`node -e` listando `Object.keys(oauthAccount)`): o campo é opcional e a reserva precisa continuar.
- Upstream ai-usagebar#850 (não mesclado, `gh pr diff 850`): `planDisplayName` aparado e não vazio vence o token.

## Decisões

- `planDisplayName` aparado e não vazio é o rótulo, **literal**: é o nome que o próprio Claude Code mostra.
- Ausente, nulo ou em branco: o rótulo sai de `subscriptionType` + `rateLimitTier`, como hoje.
- `anthropicPlanLabel` continua a única tradução: ganha um terceiro parâmetro com default `null`.
- A conferência de conta da upstream (`account_uuid` do token × identidade) fica de fora: o app já toma a conta do mesmo
  arquivo de identidade, e as credenciais locais não declaram esse campo.

## Atividades

| Atividade | O que faz |
|---|---|
| A01 | Este plano |
| A02 | `planDisplayName` no DTO, em `AnthropicSession` e em `anthropicPlanLabel`; testes; `docs/integrations.md` |

### A02 — especificação

Arquivos: `AccountPlanLabel.kt`, `CredentialDataSource.kt` (`AnthropicSession`), `AnthropicRepositoryImpl.kt`,
`LocalCredentialDataSource.kt`; testes `AccountPlanLabelTest`, `AnthropicRepositoryImplTest`, `LocalCredentialDataSourceTest`.

- `anthropicPlanLabel(subscriptionType, rateLimitTier, planDisplayName: String? = null)`.
- `AnthropicSession.planDisplayName: String? = null`, também no `toString` escrito à mão.
- O arquivo de identidade é lido uma vez por sessão, não duas.
- Testes: `max` + `default_claude_max_5x` + `Ultra` → `Ultra`; campo ausente → `Max 5x`; em branco → `Max 5x`; `null` JSON
  → `Max 5x`; sem `subscriptionType` e com `planDisplayName` → `planDisplayName`; perfil extra com `.claude.json` próprio
  usa o dele, com o da conta padrão trazendo outro valor; o repositório publica `planLabel = "Ultra"`.

## Ponto de situação

Cada linha é escrita no commit da atividade que descreve, com o comando executado e o resultado.

| Atividade | Situação |
|---|---|
| A01 | Plano escrito. |
| A02 | **Vermelho** (campo novo ainda ignorado): `AccountPlanLabelTest` e `AnthropicRepositoryImplTest` com `expected:<[Ultra]> but was:<[Max 5x]>`; `LocalCredentialProfileTest.kt:108` com `expected:<Ultra> but was:<null>`. **Verde** (`gradlew.bat desktopTest --tests "*AccountPlanLabelTest*" --tests "*AnthropicRepositoryImplTest*" --tests "*LocalCredentialDataSourceTest*" --tests "*LocalCredentialProfileTest*" --tests "*ArchitectureRulesTest*"`): 115 testes, 0 falhas. Devolvida uma vez: o teste do perfil extra não tinha um `.claude.json` padrão concorrente. Os testes de leitura do arquivo ficaram em `LocalCredentialProfileTest`, e não em `LocalCredentialDataSourceTest`. |

## Problemas em aberto e riscos

- Não reproduzido com conta que trocou de plano: os testes usam arquivos no formato relatado na upstream.

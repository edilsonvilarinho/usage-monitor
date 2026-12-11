# Limite semanal por modelo (Fable) a partir de `limits[]` — issue #739

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-11, branch `feat/issue-739-fable-limits`,
commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Exibir no card da Anthropic a cota semanal por modelo ("Current week (Fable)" do `/usage`), lida das entradas
`weekly_scoped` de `limits[]` em `GET /api/oauth/usage`.

## Fatos confirmados (2026-12-11, `47a34a2d`)

- Resposta real de duas contas locais (script com o token lido do `.credentials.json`, sem imprimir o token): `limits[]`
  presente nas duas; entradas `session` e `weekly_all` com `scope: null`; numa delas
  `{"kind":"weekly_scoped","group":"weekly","percent":0,"severity":"normal","resets_at":"2026-12-15T13:00:00+00:00",
  "scope":{"model":{"id":null,"display_name":"Fable"},"surface":null},"is_active":false,"percent_precise":0}`.
  `percent_precise` traz decimal (`1.4` com `percent` `2` na entrada `session`). `seven_day_sonnet` e `seven_day_opus`
  vêm `null`.
- `AnthropicUsageDto.kt:14-15`: `limits[]` ignorada; `:24` declara `seven_day_sonnet`, que o mapper não lê
  (`AnthropicMapper.kt:30-55` monta só 5h, 7d e créditos) — nada por modelo é exibido hoje.
- `hudQuotaShortLabel` (`ApiUsageCardFormatting.kt:597`) usa a última palavra do rótulo; `quotaWindowLengthMillis`
  (`QuotaWindowPace.kt:39-43`) aceita `periodType WEEKLY`; o rótulo é a chave da série histórica
  (`AnthropicQuotaLabels.kt:6-8`).

## Decisões

- Rótulo `Claude 7d <display_name>` (ex.: `Claude 7d Fable`): a HUD mostra `Fable`, sem colidir com o `7d` geral; série
  própria por modelo. Construído por função em `AnthropicQuotaLabels`, não literal.
- Valor: `percent_precise` quando presente, senão `percent`; sem nenhum dos dois, ou nome vazio, a entrada é descartada.
  `0` medido vira 0% (zero é medido, `null` não).
- `session`/`weekly_all` não viram cota (já vêm de `five_hour`/`seven_day`). Nome repetido: fica a primeira entrada.
- `periodType WEEKLY`, janela de 7 dias, `resets_at` pelo mesmo `createQuota`; ordem da lista é a da resposta.

## Atividades

- A01 — este plano.
- A02 — DTO `limits[]` + mapper + teste do mapper (fixture real, `limits` ausente, entrada sem `percent`/nome) + docs.

## Ponto de situação

| Atividade | Comando | Resultado |
|---|---|---|
| A01 | sem harness de teste (plano) | fatos medidos pelos comandos citados acima |
| A02 (vermelho) | `gradlew.bat desktopTest --tests "com.usagemonitor.data.AnthropicMapperTest"` antes da implementação | 4 falhas de asserção; 1ª: `expected:<[Claude 5h, Claude 7d, Claude 7d Fable]> but was:<[Claude 5h, Claude 7d]>` (AnthropicMapperTest.kt:481); 27 passavam |
| A02 (verde) | `gradlew.bat desktopTest --tests "com.usagemonitor.data.AnthropicMapperTest" --tests "*ArchitectureRulesTest*"` | BUILD SUCCESSFUL; AnthropicMapperTest 31/31, ArchitectureRulesTest 41/41, CancellationArchitectureRulesTest 13/13, ProseArchitectureRulesTest 23/23 |
| A02b (vermelho, limits com tipo errado) | `gradlew.bat desktopTest --tests "com.usagemonitor.data.AnthropicMapperTest"` antes da implementação | 4 falhas: `JsonDecodingException: Unexpected JSON token at offset 409: Expected start of the object '{', but had '"' instead at path: $.limits[1].scope` (wrong-type); `JsonDecodingException: ... Expected start of the array '[', but had '{' instead at path: $.limits` (`{}`); `JsonDecodingException: ... Expected start of the array '[', but had '"' instead at path: $.limits` (`"x"`); `InstantFormatException: ... when parsing an Instant from "amanha"` (resets_at) |
| A02b (verde, limits com tipo errado) | `gradlew.bat desktopTest --tests "com.usagemonitor.data.AnthropicMapperTest" --tests "*ArchitectureRulesTest*"` | BUILD SUCCESSFUL, exit 0; AnthropicMapperTest 35/35, ArchitectureRulesTest 41/41, CancellationArchitectureRulesTest 13/13, ProseArchitectureRulesTest 23/23 (112 no total) |

## Problemas em aberto e riscos

- Endpoint não documentado: `kind`/`scope` podem mudar; campo ausente degrada para o comportamento atual.
- Alerta de bandeja passa a valer para a cota nova (mesmo limiar das demais) — efeito desejado, não testado em tela.

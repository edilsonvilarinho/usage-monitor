# Saldo de créditos extras do Codex — issue #753

Procedência: Claude Opus 5.6 (orquestração), Claude Code CLI no Windows 11, 2026-12-25, branch `feat/issue-753-codex-credits`, base `origin/main`
(`17fe808d`), commits com a identidade `claude <claude@anthropic.com>`. Implementação pelo agente `backend-dev` (modelo do
frontmatter em `.claude/agents/`).

## Objetivo

Mostrar o saldo de créditos extras do Codex, que a resposta já consultada traz e o app descarta.

## Fatos confirmados

- `GET /backend-api/wham/usage` tem a chave de topo `credits` (plano #571), separada de `rate_limit_reset_credits`.
- Rollouts locais em `~/.codex*/sessions` (`grep -rhoE '"credits":\{[^}]*\}'`, 2026-12-25): 349 ocorrências, todas
  `{"has_credits":false,"unlimited":false,"balance":"0E-10"}`. O saldo vem em texto e pode usar notação científica.
- ai-usagebar (`src/openai/types.rs`, `CreditsBlock`): `balance` em texto ou número, `has_credits`, `unlimited`;
  é quantidade de créditos, não dinheiro.
- `bankedResetCount` (#571) é o precedente ponta a ponta: DTO → `CodexMapper` → `ApiUsageStats` → cache → `HudModel` →
  `HudNotchGeometry` → `HudBalloon`.

## Decisões

- Todos os campos do DTO opcionais; `balance` como `JsonElement?` (texto ou número; outro tipo é ilegível). Bloco ausente ou nulo, saldo
  ilegível, negativo ou não finito → `null` (não informado, sem linha). `balance` de tipo inesperado não derruba a fonte.
- Domain: `ExtraCreditsBalance(unlimited: Boolean, amount: Double?)` em arquivo próprio e
  `ApiUsageStats.extraCredits: ExtraCreditsBalance? = null`. `has_credits: false` → `null`. `unlimited: true` → `amount = null`.
  Nenhum valor novo em enum, nenhum símbolo de moeda.
- Persistido no cache do dashboard, com default (cache antigo continua lendo).
- Tela: linha própria no balão, no padrão B já escolhido na #571: "Créditos extras" / "Extra credits", valor
  "12,5 créditos" / "12.5 credits" ou "ilimitado" / "unlimited".

## Atividades

- A01 — este plano.
- A02 — data e domain: DTO, mapper, `ApiUsageStats`, cache; testes em `CodexMapperTest` (bloco ausente, sem créditos,
  saldo em texto, numérico, notação científica, ilimitado, ilegível) e `DashboardCacheMapperTest` (ida e volta).
- A03 — balão da HUD, geometria, design system e protótipo.

## Problemas em aberto e riscos

- Sem amostra real com `has_credits: true`: o usuário informou em 2026-12-25 que não tem conta Codex com créditos extras.
  O formato vem dos rollouts locais e do ai-usagebar. Se o real for diferente, a linha não aparece; a fonte não cai.
  Quem tiver uma conta assim pode conferir `credits` na resposta e corrigir por issue nova.

## Ponto de situação

| Id | Execução | Resultado |
|---|---|---|
| A01 | plano escrito com os fatos acima; sem harness (documento) | — |
| A02 | vermelho: `gradlew.bat desktopTest --tests "com.usagemonitor.data.CodexMapperTest" --tests "com.usagemonitor.data.DashboardCacheMapperTest"` com o campo em stub → 5 falhas de asserção (`CodexMapperTest.kt:185`, `:192`, `:199`, `:213` e `DashboardCacheMapperTest.kt:49`: esperado `ExtraCreditsBalance(...)`, obtido `null`). Verde: `desktopTest --tests "com.usagemonitor.data.*" --tests "*ArchitectureRulesTest*"` → 831 testes, 0 falhas. `balance` ficou `JsonElement?`, e não `JsonPrimitive?`: um saldo em objeto derrubaria a leitura inteira | verde |
| A03 | vermelho: `gradlew.bat desktopTest` de `HudModelTest`, `HudNotchGeometryTest` e `HudNotchTest` com o texto e a altura em stub → `HudModelTest.kt:368` e `:383`, `HudNotchGeometryTest.kt:649` `expected:<26.0.dp> but was:<0.0.dp>`, `HudNotchTest.kt:2170`, `:2177` e `:2184` (linha ausente do balão). Verde: as mesmas classes mais as três de arquitetura → 291 testes, 0 falhas. Design system e protótipo receberam a linha; sem harness para eles | verde |

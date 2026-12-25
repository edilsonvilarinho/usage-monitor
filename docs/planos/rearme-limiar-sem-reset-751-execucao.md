# Limiar de cota sem reset conhecido volta a armar — issue #751

Procedência: Claude Opus 5.6 (orquestração), Claude Code CLI no Windows 11, 2026-12-25, branch `fix/issue-751-rearm-threshold`, base `origin/main`
(`17fe808d`), commits com a identidade `claude <claude@anthropic.com>`. Implementação pelo agente `backend-dev` (modelo do
frontmatter em `.claude/agents/`).

## Objetivo

Cota com `hasKnownResetAt = false` volta a avisar quando o uso cai com folga e cruza o limiar de novo.

## Fatos confirmados (leitura do código em `17fe808d`)

- `AnthropicCreditsResolution.kt:20` e `:211`: créditos saem com `periodEndAt = 2100-01-01` e `hasKnownResetAt = false`.
- `UsageAlert.kt`, `evaluateQuotaAlerts`: `alreadyFired` só esvazia quando `periodEndAt` muda (`isSamePeriod`).
- `actualPercent` é inteiro truncado (`quotaPercentUsed`).

## Decisões

- Só para `hasKnownResetAt = false`: um limiar sai de `alreadyFired` quando
  `actualPercent <= (limiar - 7).coerceAtLeast(0)`. Folga de 7 pontos, a mesma do ai-usagebar; em limiar de 1 a 7 rearma em 0%.
- Constante nomeada e função pura pequena no domain, fora do corpo de `evaluateQuotaAlerts`.
- O rearme vale também durante silêncio e foco: a memória regravada já sai sem o limiar rearmado.
- Rearmar não emite `QuotaReset`. Cota com reset conhecido não muda.

## Atividades

- A01 — este plano.
- A02 — `UsageAlertTest`: 80 → 5 → 80 dispara duas vezes; 90 → 89 → 90 (e 90 → 84 → 90) dispara uma; limiar 5 com
  5 → 0 → 5 dispara duas; queda durante o silêncio rearma; nenhum `QuotaReset`; com reset conhecido 80 → 5 → 80 dispara
  uma. Regra registrada na seção de alertas de `docs/presentation.md`.

## Ponto de situação

| Id | Execução | Resultado |
|---|---|---|
| A01 | plano escrito com os fatos acima; sem harness (documento) | — |
| A02 | vermelho: `gradlew.bat desktopTest --tests "*UsageAlertTest"` → 44 testes, 3 falhas de asserção (`UsageAlertTest.kt:785` 80 → 5 → 80; `:812` limiar 5; `:844` queda no silêncio); as guardas (90 → 89 → 90, reset conhecido, nenhum `QuotaReset`) já passavam e continuam. Verde: `desktopTest --tests "*UsageAlert*" --tests "*ArchitectureRulesTest*"` → 160 testes, 0 falhas | verde |

# Rótulo de cada limite semanal da Anthropic — issue #748

Procedência: Claude Opus 5.6 (plano, conferência e commits; código pelos agentes de implementação), Claude Code CLI no
Windows 11, 2026-12-23, branch `fix/issue-748-limit-labels`, commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Todo limite da Anthropic diz de que é. Hoje, com a cota por modelo da #739, o balão mostra "Semanal" duas vezes.

## Fatos confirmados (2026-12-23, `79ab1c41`)

- Captura do usuário: balão da conta com "Weekly" 3% e "Weekly" 0%; na faixa da HUD, `7d 3%` e `Fable 0%`.
- `expandedQuotaTitle` (`ApiUsageCardFormatting.kt:43-54`) monta o título pelo `periodType` e só acrescenta o grupo de
  Antigravity, Cursor e Codex; `quotaGroupOf` (`HudModel.kt:448`) repete a mesma lista. Lido no arquivo.
- O balão já desenha cotas com grupo numa caixa sob o nome dele (`HudBalloon.kt`, `hudQuotaRuns`), e a altura sai da
  mesma função (`HudNotchGeometry.kt`, `hudBalloonHeight`).
- `quotaWindowLabel` (`HistoryScreenFormatting.kt:458`) procura o sufixo ` 7d`; `Claude 7d Fable` cai em "Semanal".
- `hudQuotaShortLabel` usa a última palavra: um modelo de nome composto ("Opus 5") sairia "5".

## Decisões

- Reusar a caixa de grupo do balão. Nome do modelo na própria linha não cabe ao lado de "Reinicia 27/10 21h00"
  (`docs/hud-notch.md`, #474).
- O limite geral ganha a caixa "Todos os modelos" / "All models" **só** quando a conta tem limite por modelo; sem ele o
  balão fica como está. É decisão do conjunto, então mora em `HudModel`, não em `expandedQuotaTitle`.
- `AnthropicQuotaLabels.groupOf` é o dono do nome do modelo. Rótulo gravado não muda: é chave de série.
- Sem rodada de protótipos: é correção com primitiva existente, sem direção visual nova a escolher.

## Atividades

- A01 — este plano.
- A02 — balão, card e rótulo curto da HUD, com protótipo, design system e docs.
- A03 — rótulo da janela no histórico.

## Ponto de situação

| Atividade | Comando | Resultado |
|---|---|---|
| A01 | sem harness de teste (plano) | fatos lidos nos arquivos citados acima |
| A02 (vermelho) | `gradlew.bat desktopTest --tests` com `ApiUsageCardFormattingTest`, `HudModelTest`, `HudTopLineFormattingTest`, `HudFloatingHudTest`, com `groupOf` em stub | 103 testes, 5 falhas de asserção; `expected:<[Fable · ]Semanal> but was:<[]Semanal>`, `expected:<[null, All models, Fable]> but was:<[null, null, null]>`, `expected:<[Opus ]5> but was:<[]5>`. A do `HudFloatingHudTest` era defeito do teste (o arquivo injeta um corpo falso no balão) e saiu |
| A02 (verde) | `gradlew.bat desktopTest --tests` com as classes da HUD, card, histórico, mappers e `*ArchitectureRulesTest*`, `koverXmlReport -Pcoverage -PtestForks=3` | BUILD SUCCESSFUL; 457 testes, 0 falhas |
| A02 (balão real) | `gradlew.bat desktopTest --tests "*HudNotchTest.balao da Anthropic*"`, com PNG temporário | 1/1; escrito depois do código, sem vermelho próprio. Conferido com o protótipo 3g: "5h session" solta, caixas "All models" e "Fable", "Resets 12/29 10:00" inteiro, altura igual a `hudBalloonHeight` |
| A03 (vermelho) | `gradlew.bat desktopTest --tests "*presentation.HistoryScreenFormattingTest"` antes da mudança | 15 testes, 1 falha: `ComparisonFailure at HistoryScreenFormattingTest.kt:221` (asserção de `Fable · 7d`); os valores da mensagem não foram guardados |
| A03 (verde) | a mesma execução de 457 testes da A02 | `HistoryScreenFormattingTest` sem falhas |

## Problemas em aberto e riscos

- O balão com duas caixas a mais cresce 84 dp; a janela segue `hudBalloonHeight`.

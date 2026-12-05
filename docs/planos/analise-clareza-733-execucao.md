# Janela Análise menos poluída — issue #733

Procedência: Claude Opus 5.5 (esforço padrão), Claude Code CLI no Windows 11, 2026-12-05, branch
`feat/issue-733-analysis-clarity`, commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

A janela Análise (cards 5h e Semanal, período "Agora") repete o mesmo dado em três lugares por card e carrega
legenda de 7 itens. A pessoa precisa saber em 3 s se a cota cabe até o reset e, se não cabe, quando acaba.

## Fatos confirmados (2026-12-05, `d94dace1`)

- Print do dono (5h: 24 %, 37 % do tempo, 55 % no reset; Semanal: 84 %, 64 % do tempo, acaba Dom 04:11): por card,
  "uso · % do tempo" aparece no rótulo do gráfico e na linha "Used"; o reset aparece na linha "resets", no eixo e na
  linha "Reset"; "acima da linha: acaba antes" aparece dentro do gráfico e na legenda.
- Ordem do card no código (`explorer`): título + veredito, frase, linha de reinício, `PaceDiagonalChart` com
  `AppChartKey`, comparador (Média e Última hora em `AppProgressTrack`), lista de fatos — `AnalysisPanel.kt:100-156`,
  `PaceDiagonalChart.kt:72,200`, `AnalysisPaceComparator.kt:21`.
- Protótipo da tela: `docs/planos/prototipo-visual-opencode.html:2358-2474` (9d). Seção: `docs/presentation.md:161-226`.
- Não existe guideline de análise/gráfico em `docs/design-system/`; há `AppChartKey` (5 estilos de chave).

## Decisões

- Portão de protótipo: 5 direções em `prototipos/issue-733/` (fora do git), escolha do dono antes de qualquer Kotlin.
- Escolhida M2 (2026-12-05). Copy do app vence o protótipo: "reinício", não "reset". Histórico (`HistoryPaceWindows`) não muda.

## Atividades

| ID | Atividade |
|---|---|
| A01 | Este plano. |
| A02 | 5 protótipos HTML (M1–M5) com os dados do print. |
| A03 | Escolha do dono e especificação mensurável no briefing. |
| A04+ | Implementação Compose por TDD, cena de captura, protótipo da tela e design system no mesmo commit. |

## Ponto de situação

| ID | Comando | Resultado |
|---|---|---|
| A01 | `gh issue create` | #733 aberta. Sem suíte: documento validado por leitura. |
| A02 | 5 agentes `prototype-dev`; captura headless do Chrome de cada `prototipos/issue-733/m*.html` | M1, M2, M3 devolvidos 1 vez (espaço morto, ritmo sem palavra, valores aproximados), aprovados na 2ª; M4, M5 aprovados na 1ª. Fora do git (`prototipos/`). |
| A03 | Escolha do dono: **M2 · Gráfico com rótulo direto**. Especificação em `prototipos/issue-733/briefing-impl.md`; cena `analysis()` no `ScreenshotGenerator.kt`, `gradlew.bat generateScreenshots` | Saída 0; `img/analysis-dark.png` e `img/analysis-light.png` (2200×1800) com a tela atual, base do antes/depois. Sem suíte: validado pela captura. |
| A04 | Vermelho: `desktopTest --tests "*PaceDiagonalModelTest*"` → `AssertionError` em `PaceDiagonalModelTest.kt:22` (`youLabel` nulo); `--tests "*AnalysisScreenTest*"` → 4 falhas de asserção (`:86` "seguro" ×2, `:142` chip "Janelas anteriores (1)", `:167` "última hora, seguro 25 %/h", `:211` "62 %"). Verde: `desktopTest --tests "*AnalysisPanelModelTest*" --tests "*PaceDiagonalModelTest*" --tests "*AnalysisScreenTest*" --tests "*HistoryLayoutRegressionTest*" --tests "*HelpMedia*" --tests "*ArchitectureRulesTest*"` | Saída 0, 125 testes, 0 falhas. `generateScreenshots` saída 0; `img/analysis-*.png` conferidas com `m2.html` item a item (§1-4 do briefing); apoio da faixa passou a Plex Sans com quebra (era mono truncado). Comparador de ritmo (#610) apagado. |

## Problemas em aberto e riscos

- Mudar a ordem/remoção de elementos quebra testes de tela de `AnalysisPanel`; o recorte entra no A04.

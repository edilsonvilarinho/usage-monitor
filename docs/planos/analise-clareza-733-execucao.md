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

## Problemas em aberto e riscos

- Mudar a ordem/remoção de elementos quebra testes de tela de `AnalysisPanel`; o recorte entra no A04.

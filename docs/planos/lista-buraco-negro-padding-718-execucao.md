# Lista do buraco negro sem a linha da conta — issue #718

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-04, branch `fix/issue-718-hole-list-padding`,
commits com a identidade `claude <claude@anthropic.com>`. Encontrado na gravação do vídeo do #717.

## Objetivo

A lista do buraco negro volta a mostrar a linha de cada conta minimizada, como na 42.3.

## Fatos confirmados (2026-12-04, `ff0ceb0f`)

- Quadro `build/video-media/pt/video-hud-minimize/061.png` (demo da 42.3 regravada no worktree do #717 com o código
  atual): balão só com "1 minimizada", sem linha.
- `git log -L` de `hudBlackHoleBalloonBodyHeight` (`HudBlackHoleGeometry.kt`): criada em `6d1285cd` (#714 A08); o ramo
  da lista devolve `hudBlackHoleListHeight(n)` = 24 + 28·n dp (`HudBlackHoleGeometry.kt:10-11, 26`).
- `HudBalloon.kt:194-200`: `requiredSize(bodyHeight)` e depois `.padding(12 dp)` (`HUD_BALLOON_PADDING`,
  `HudNotchGeometry.kt:243`): o conteúdo fica com 28 dp para cabeçalho (24) + linha (28).
- `HudNotchGeometry.kt:177-181` mede a janela pela mesma `hudBlackHoleListHeight` (varredura `explorer`, não executada).

## Decisões

- Conserto na geometria, não no desenho da lista; o balão de conta do buraco só muda se o teste provar o mesmo defeito.

## Atividades

| ID | Atividade | Camada |
|---|---|---|
| A01 | Plano | docs |
| A02 | Teste vermelho da altura da lista e conserto | desktopMain |

## Ponto de situação

| ID | Comando | Resultado |
|---|---|---|
| A01 | `gh issue create` (#718) | issue aberta |
| A02 | vermelho: `gradlew.bat desktopTest --tests "*HudBlackHole*"` | `AssertionError: altura=248.0.dp` (esperado ≥ 296 dp, `HudBlackHoleGeometryTest.kt:207` e `:216`); verde: `--tests "*HudBlackHole*" --tests "*HudNotch*" --tests "*ArchitectureRulesTest*"` 341 testes, 0 falhas; `generateVideoMedia -PhelpMediaTopic=video-hud-minimize` 061.png com a linha "Anthropic — Padrão 5h 68%" e 101.png com o balão da conta |

## Problemas em aberto e riscos

- Mudança de altura da janela do notch: mexe em host de janela (#342); o PR diz em que plataforma foi validado.

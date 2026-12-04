# Teste de limites da lista do buraco negro — issue #721

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-04, branch `test/issue-721-hole-list-bounds`,
commits com a identidade `claude <claude@anthropic.com>`. Pedido depois da #720 (lista com a linha cortada na v42.4.1).

## Objetivo

A suíte falha quando uma linha da lista do buraco negro não cabe na área visível do balão.

## Fatos confirmados (2026-12-04, `74584052`)

- `HudBlackHoleBalloonTest.kt:72`: `onAllNodesWithText(label).assertCountEquals(1)` — conta nós na árvore de
  semântica; a linha cortada a 4 dp continua lá (`grep -n assertCountEquals`).
- `HudBalloon.kt:194-200`: corpo `requiredSize(HUD_BALLOON_WIDTH, bodyHeight)`, depois `.clip(AppShapes.large)` e
  `.padding(HUD_BALLOON_PADDING)` (12 dp, `HudNotchGeometry.kt:243`); a raiz tem a tag `HUD_BALLOON_TEST_TAG`.
- Na v42.4.1 (`6d1285cd`, #714, sem `0784031f`, #718) o corpo da lista media 24 + 28·n dp; as capturas da #720 medem
  ~51 dp de corpo com 1 membro (114 px de altura e 591 px de largura para 264 dp de balão).

## Decisões

- Só teste; produção não muda. `assertIsDisplayed()` não serve: aceita 4 dp visíveis.
- Vermelho provado revertendo `0784031f` só no código de produção, localmente, sem commit.

## Atividades

| ID | Atividade | Camada |
|---|---|---|
| A01 | Plano | docs |
| A02 | Teste de limites das linhas da lista (1 e 4 membros) em `HudBlackHoleBalloonTest` | desktopTest |

### Briefing A02

Em `src/desktopTest/kotlin/com/usagemonitor/ui/HudBlackHoleBalloonTest.kt`, com `setNotch(...)` e `clickHole()`
do próprio arquivo: para 1 membro e para os 4 de `minimized`, abrir a lista e afirmar que o `getBoundsInRoot()` do
nó de texto de **cada** rótulo (`useUnmergedTree = true`) tem `bottom` ≤ `bottom` do corpo do balão menos
`HUD_BALLOON_PADDING` e `top` ≥ `top` do corpo mais o padding. O corpo é o balão (`HUD_BALLOON_TEST_TAG`) descontado
`HUD_BALLOON_GAP` do lado do notch (borda da cena: ver `setNotch`). Mensagem da asserção com os valores medidos.
Vermelho: `git show 0784031f -- src/desktopMain | git apply -R`, rodar, guardar a linha da falha, depois
`git checkout -- src/desktopMain`. Verde: o mesmo comando sem a reversão.

## Ponto de situação

| ID | Comando | Resultado |
|---|---|---|
| A01 | `gh issue create` (#721) | issue aberta |
| A02 | vermelho: `0784031f` revertido em `src/desktopMain` e `HudBlackHoleGeometryTest.kt`, `gradlew.bat desktopTest --tests "*HudBlackHoleBalloonTest*"` | 26 testes, 2 falhas: `AssertionError: linha estourou em cima do corpo do balão (#721, A02): 'Anthropic — Alfa': texto top=0.0 bottom=0.0; corpo top=358.0 bottom=410.0 padding=12.0 px` (a linha fica com altura 0); verde: `--tests "*HudBlackHoleBalloonTest*" --tests "*ArchitectureRulesTest*"` 26 + 41 + 13 + 23 testes, 0 falhas; sem linha de produção alterada, cobertura do diff não se aplica |

## Problemas em aberto e riscos

- Limites em `dp` vêm de pixels arredondados: a asserção tolera no máximo 1 px.

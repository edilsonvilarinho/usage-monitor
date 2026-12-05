# Animações dos modais e engasgo da HUD — issue #729

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-05, branch `perf/issue-729-modal-e9-hud-probe`,
commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

O dono do produto relata que a expansão da barra HUD engasga logo depois do arranque (modo barra e flutuante) e que as
animações dos modais incomodam. Esta issue tira o E9 dos modais e mede o engasgo da HUD; a correção da HUD é escolhida
pelos números, numa issue seguinte.

## Fatos confirmados (2026-12-05, `be53164d`)

- `docs/hud-notch.md:744-752`: as 3 primeiras expansões após o arranque engasgam no Windows (Direct3D), pausas de
  227 + 354 ms na 1ª, lisas da 4ª em diante; com `skiko.renderApi=SOFTWARE_FAST` lisas desde a 1ª; `-Xcomp` não
  resolve. Aquecimento no arranque (#627) revertido na #629: a HUD aparecia aberta, visível.
- `Main.kt:137-139` e `build.gradle.kts:149-151`: renderização por CPU só no Linux (Wayland/build Linux); Windows usa GPU.
- `HudStarfieldCanvas.kt:71-82`: `while (true) { withFrameMillis { … } }` enquanto `policy.continuous && !reduced`;
  instanciado no notch (`HudNotch.kt:320`), roda com o notch fechado — um quadro por vsync com a HUD parada.
- Flutuante: a janela AWT muda de tamanho com o estado (`HudWindow.kt:273`), íris 420/240 ms (`docs/hud-notch.md:729`).
  Barra: tamanho fixo, balão por relayout/redraw (`HudNotchMeasure.kt:73`, `HudNotch.kt:499-500`). Nenhum dos dois
  chama `setSize`/`setBounds` por quadro (`HudWindowFrame.kt:155-173`).
- `grep -rln "\.blur(\|BlurEffect\|shadowElevation\|\.shadow(" Hud*.kt`: nenhum resultado.
- Modais: carregamento é esqueleto estático (`AppStates.kt:382-417`). Animam: fade da janela (`AppDialogWindow.kt:314-334`,
  só Windows por `shouldAnimateModalWindow`), E9 na abertura/fechamento (`AppDialogWindow.kt:377,382`, `AppDialog.kt:108-117`,
  340/220 ms em `AppGargantuaTokens.kt:67-69`) e replay em `AppModalRevealScope` (`AppModalRevealScope.kt:34-63`).
- `grep -rln "ModalReveal\|AppModalRevealScope\|appModalRevealRow\|filament…" src docs`: 23 arquivos em `src`, 10 em `docs`.
- `CircularProgressIndicator` sem gate de movimento: `SettingsApisTab.kt:242`, `TeamIntegrationSteps.kt:257,398`,
  `NetworkSettingsSection.kt:179`.

## Decisões

- **Modais (dono do produto, 2026-12-05):** tirar o E9 e o replay; manter o fade de 120 ms da janela. O E9 sai do
  código, não fica desligado por flag: maquinaria sem uso é código morto.
- **HUD (dono do produto, 2026-12-05):** medir antes de mudar. Sonda fora do CI, como `probeHudAlpha`/`probePrewarmFlash`.
- A sonda abre janelas na tela: só roda com aviso ao dono.

## Atividades

- A01 — este plano.
- A02 — remover o E9 (código, testes, design system e protótipo no mesmo commit).
- A03 — spinners das Configurações atrás da política de movimento.
- A04 — sonda `probeHudExpansion`.
- A05 — medição no Windows 11 e registro dos números.

## Ponto de situação

| Atividade | Comando | Resultado |
|---|---|---|
| A01 | sem harness de teste (plano) | fatos medidos pelos comandos citados acima |
| A02 | `gradlew.bat desktopTest --tests "*AppDialog*" --tests "*AppStructureTest*" --tests "*ArchitectureRulesTest*"`; `grep -rn "ModalReveal\|appModalRevealRow\|rememberSettledRevealKey\|filamentOpenMillis\|filamentCloseMillis\|playFilaments" src` | remoção sem vermelho discriminante: o teste de pixel proposto (cartão/título no 1º quadro × assentado) falhou igual em `origin/main` (`be53164d`, `expected:<0> but was:<2256>`) e no branch — não separa E9 de não-E9, foi descartado. Validação: grep vazio; verde `AppDialogTest` 5/0, `AppDialogWindowTest` 11/0, `AppStructureTest` 11/0, `ArchitectureRulesTest` 41/0, `CancellationArchitectureRulesTest` 13/0, `ProseArchitectureRulesTest` 23/0; antes/depois das telas pelo `screen-diff` do PR. Design system e protótipo: `grep -rn "AppModalRevealRow\|appModalRevealRow" docs/design-system docs/presentation.md docs/planos/prototipo-visual-opencode.html` vazio. Fade de 120 ms da janela e fade do fundo do `AppDialog` mantidos |
| A03 | `gradlew.bat desktopTest --tests "*NetworkSettingsSectionTest*" --tests "*TeamIntegrationSectionTest*" --tests "*ApiKeyDialogTest*" --tests "*TeamAdminSectionTest*" --tests "*ArchitectureRulesTest*"`; depois `gradlew.bat allTests` | vermelho na asserção (`isDisplayed`: nenhum nó com a marca do glifo) em `ApiKeyDialogTest.kt:168`, `NetworkSettingsSectionTest.kt:106`, `TeamIntegrationSectionTest.kt:127`; verde: `NetworkSettingsSectionTest` 8/0, `TeamIntegrationSectionTest` 23/0, `ApiKeyDialogTest` 7/0, `TeamAdminSectionTest` 11/0; `allTests` 535 XMLs, 5088 testes, 0 falhas, 0 erros (inclui A02 e A04). `grep -rn "CircularProgressIndicator" src/commonMain` vazio. Aba de APIs mantém 16 dp |
| A04 | `gradlew.bat desktopTest --tests "com.usagemonitor.HudExpansionProbeStatsTest"`; depois `gradlew.bat desktopTestClasses desktopTest --tests "*ArchitectureRulesTest*" --tests "*HudExpansionProbeStatsTest*"` | vermelho na asserção com stub devolvendo zeros (`AssertionError` em `HudExpansionProbeStatsTest.kt:15, :23, :32, :44`; texto esperado/obtido não preservado no log); vermelho real `ArchitectureRulesTest.kt:638` (referência a issue no KDoc do desvio), corrigido. Verde: `HudExpansionProbeStatsTest` 5/0, `ArchitectureRulesTest` 41/0, `CancellationArchitectureRulesTest` 13/0, `ProseArchitectureRulesTest` 23/0. Sonda sem harness (abre janela): validada por revisão — janela `transparent`/`undecorated` como `HudWindowFrame.kt:83-84`, CPU ociosa por delta de `processCpuTime`, ocioso sem `withFrameNanos`. Desvio `LocalHudStarfieldEnabled` com padrão `true`: produção inalterada |
| A05 | `gradlew.bat probeHudExpansion -PhudProbeRenderApi={DIRECT3D,SOFTWARE_FAST} -PhudProbeMode={bar,floating} -PhudProbeStarfield={on,off}`, Windows 11, 8 processos novos, 6 expansões cada, uma execução por célula | ver "Medição A05" abaixo |

### Medição A05 (2026-12-05, `c975f2df`)

Pior quadro (ms) por expansão, 1ª → 6ª; quadros > 33 ms somados; CPU ociosa normalizada por núcleo (5 s, HUD fechada).

| renderApi | modo | estrelas | pior quadro por expansão | > 33 ms | CPU ociosa |
|---|---|---|---|---|---|
| DIRECT3D | barra | on | 282 · 75 · 75 · 47 · 17 · 23 | 9 | 0,03 |
| DIRECT3D | barra | off | 219 · 65 · 42 · 17 · 20 · 17 | 9 | 0,03 |
| DIRECT3D | flutuante | on | 433 · 341 · 123 · 90 · 28 · 17 | 10 | 0,02 |
| DIRECT3D | flutuante | off | 219 · 203 · 174 · 48 · 17 · 17 | 8 | 0,01 |
| SOFTWARE_FAST | barra | on | 121 · 23 · 19 · 19 · 20 · 19 | 1 | 0,04 |
| SOFTWARE_FAST | barra | off | 113 · 23 · 21 · 19 · 20 · 18 | 1 | 0,05 |
| SOFTWARE_FAST | flutuante | on | 131 · 28 · 16 · 16 · 16 · 17 | 1 | 0,01 |
| SOFTWARE_FAST | flutuante | off | 138 · 20 · 17 · 17 · 16 · 16 | 1 | 0,03 |

- Direct3D: engasgo nas 4 primeiras expansões nos dois modos; o flutuante é o pior (1ª expansão com 4 quadros em 800 ms). Lisas da 5ª em diante.
- SOFTWARE_FAST: uma pausa só, na 1ª expansão (113–138 ms); da 2ª em diante, 16–23 ms.
- Fundo estrelado: piora a 1ª expansão no Direct3D (282 × 219, 433 × 219), mas é uma amostra por célula; CPU ociosa não muda de forma mensurável.
- Não medido: CPU e tempo de quadro do SOFTWARE_FAST nas outras janelas (gráficos, modais) e variância entre execuções.

## Problemas em aberto e riscos

- Linux e macOS sem medição nesta issue.
- Remover o E9 muda telas: o `screen-diff` do PR deve mostrar só a ausência do filamento.

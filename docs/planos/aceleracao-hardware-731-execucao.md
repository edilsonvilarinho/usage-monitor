# Aceleração por hardware (renderizador do Skiko) no Windows — issue #731

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-05, branch `feat/issue-731-hardware-acceleration`,
commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Dar ao usuário do Windows a escolha do renderizador do Skiko no arranque — Direct3D (GPU) ou SOFTWARE_FAST (CPU) —
com o padrão decidido por medição repetida. Origem: a medição A05 da #729
(`animacoes-modais-hud-729-execucao.md`, "Medição A05"), uma execução por célula.

## Fatos confirmados (2026-12-05, `90af6cf9`)

- `Main.kt:129` `configureDataRoot(launch.userDataDir)`; `Main.kt:137-140` força `skiko.renderApi=SOFTWARE` no Linux
  Wayland antes do Skiko (`sed -n 120,145p src/desktopMain/kotlin/com/usagemonitor/Main.kt`).
- Preferências em `Preferences.userRoot().node(AppDataDirectory.preferencesNodeName)` (`AppSettingsStore.kt:33`,
  `grep -n preferencesNodeName`), legíveis depois de `configureDataRoot`.
- Molde da preferência: `ReducedMotionPreferences.kt` + `ReducedMotionPreferencesTest.kt` (`git ls-files`).
- Sonda `probeHudExpansion` (`build.gradle.kts:443-452`): pior quadro por expansão e CPU ociosa
  (`HudExpansionProbe.kt:92-115`); não mede CPU durante as expansões. `probeHistoryWindow` (`build.gradle.kts:408-416`)
  aceita `-PhistoryProbeRenderApi`.
- Medição A05 da #729: Direct3D engasga nas 4 primeiras expansões (até 433 ms); SOFTWARE_FAST só na 1ª (113–138 ms).

## Decisões

- Só Windows usa a preferência (#340): Linux Wayland segue forçado em `SOFTWARE`; macOS e Linux X11 sem mudança.
- Troca só vale depois de reiniciar: o Skiko lê `skiko.renderApi` uma vez.
- O padrão sai da medição A02 (3 repetições por célula), não da A05 da #729.
- A sonda abre janelas na tela do dono: só roda com aviso.

## Atividades

- A01 — este plano.
- A02 — CPU do processo durante as expansões na sonda; 3 repetições por célula e `probeHistoryWindow` nos dois renderizadores.
- A03 — preferência `hardwareAcceleration` + função pura `skikoRenderApiFor`, aplicada no `main()`.
- A04 — chave em Configurações → Aparência com aviso de reinício; design system e protótipo no mesmo commit.

## Ponto de situação

| Atividade | Comando | Resultado |
|---|---|---|
| A01 | sem harness de teste (plano) | fatos medidos pelos comandos citados acima |
| A02 | `gradlew.bat desktopTest --tests "com.usagemonitor.HudExpansionProbeStatsTest" --tests "*ArchitectureRulesTest*"`; medição: 3× `probeHudExpansion -PhudProbeRenderApi={DIRECT3D,SOFTWARE_FAST} -PhudProbeMode={bar,floating} -PhudProbeStarfield=on` e `probeHistoryWindow -PhistoryProbeRenderApi={DIRECT3D,SOFTWARE_FAST}` | vermelho na asserção com stub devolvendo 0.0: `Expected <0.5> with absolute tolerance <1.0E-9>, actual <0.0>` (`HudExpansionProbeStatsTest.kt:52`, 8 testes, 1 falha). Verde: `HudExpansionProbeStatsTest` 8/0, `ArchitectureRulesTest` 41/0, `CancellationArchitectureRulesTest` 13/0, `ProseArchitectureRulesTest` 23/0. Medição: ver "Medição A02" |
| A03 | `gradlew.bat desktopTest --tests "com.usagemonitor.HardwareAccelerationPreferencesTest" --tests "*ArchitectureRulesTest*"` | vermelho na asserção com stub (12 testes, 6 falhas): `HardwareAccelerationPreferencesTest.kt:22: expected:<false> but was:<true>`, `:47: expected:<SOFTWARE_FAST> but was:<null>`, `:70: expected:<SOFTWARE> but was:<null>`; leitura preguiçosa (só Windows lê `java.util.prefs`, antes do `StderrCapture`): 4 falhas `expected:<0> but was:<1>` (`:121, :126, :131, :136` — Linux Wayland, Linux X11, macOS, OTHER). Verde: `HardwareAccelerationPreferencesTest` 17/0, `ArchitectureRulesTest` 41/0, `CancellationArchitectureRulesTest` 13/0, `ProseArchitectureRulesTest` 23/0 |
| A04 | `gradlew.bat desktopTest --tests "*SettingsDialogContentTest*" --tests "*HardwareAccelerationPreferencesTest*" --tests "*ArchitectureRulesTest*"` | vermelho na asserção: `HardwareAccelerationPreferencesTest.kt:141 Expected value to be true.` (chave no Windows); `SettingsDialogContentTest.kt:435 Failed: assertExists … 'Aceleração por hardware'`; `:487 Failed: assertExists … 'Vale depois de reiniciar o Usage Monitor.'`. O caso "some fora do Windows" passou já no vermelho (guarda de ausência). Verde: `SettingsDialogContentTest` 22/0, `HardwareAccelerationPreferencesTest` 21/0, `ArchitectureRulesTest` 41/0, `ProseArchitectureRulesTest` 23/0. Docs no mesmo commit: protótipo (`prototipo-visual-opencode.html`, painel Janela), `Settings.jsx`, `compose-implementation.md`, `hud-notch.md`. Sem cena nova: a chave só aparece no Windows e o gerador de capturas usa o padrão `showHardwareAcceleration = false` |

### Medição A02 (2026-12-05, `c230d3bc` + A02, Windows 11, Ryzen 7 5700X3D, 16 núcleos lógicos)

Pior quadro (ms) por expansão, 1ª → 6ª, estrelas ligadas, um processo novo por linha. `expansionCpu`: CPU do processo do
início da 1ª expansão ao fim da medição da 6ª, fração de todos os núcleos; `idleCpu`: 5 s com a HUD fechada.

| renderApi | modo | rep. | pior quadro por expansão | > 33 ms | expansionCpu | idleCpu |
|---|---|---|---|---|---|---|
| DIRECT3D | barra | 1 | 201 · 17 · 17 · 17 · 17 · 18 | 4 | 0,06 | 0,02 |
| DIRECT3D | barra | 2 | 238 · 17 · 18 · 17 · 18 · 25 | 3 | 0,08 | 0,02 |
| DIRECT3D | barra | 3 | 216 · 17 · 17 · 17 · 17 · 17 | 3 | 0,05 | 0,05 |
| DIRECT3D | flutuante | 1 | 284 · 221 · 81 · 86 · 59 · 17 | 9 | 0,05 | 0,02 |
| DIRECT3D | flutuante | 2 | 301 · 263 · 125 · 21 · 17 · 17 | 8 | 0,05 | 0,01 |
| DIRECT3D | flutuante | 3 | 282 · 159 · 194 · 84 · 23 · 25 | 9 | 0,04 | 0,02 |
| SOFTWARE_FAST | barra | 1 | 110 · 25 · 21 · 20 · 19 · 26 | 1 | 0,08 | 0,04 |
| SOFTWARE_FAST | barra | 2 | 106 · 23 · 19 · 18 · 18 · 19 | 1 | 0,07 | 0,05 |
| SOFTWARE_FAST | barra | 3 | 105 · 24 · 19 · 17 · 17 · 18 | 1 | 0,07 | 0,04 |
| SOFTWARE_FAST | flutuante | 1 | 137 · 24 · 16 · 17 · 16 · 17 | 1 | 0,08 | 0,04 |
| SOFTWARE_FAST | flutuante | 2 | 140 · 17 · 16 · 17 · 35 · 43 | 3 | 0,07 | 0,03 |
| SOFTWARE_FAST | flutuante | 3 | 138 · 24 · 19 · 19 · 18 · 17 | 1 | 0,07 | 0,02 |

- 1ª expansão: DIRECT3D 201–301 ms, SOFTWARE_FAST 105–140 ms, nas 12 execuções.
- Flutuante no DIRECT3D engasga da 2ª à 4ª/5ª expansão (até 263 ms) nas 3 repetições; SOFTWARE_FAST fica em 16–43 ms da 2ª em diante.
- CPU: SOFTWARE_FAST 0,07–0,08 dos núcleos nas expansões contra 0,04–0,08 do DIRECT3D; ocioso 0,02–0,05 contra 0,01–0,05.
- `probeHistoryWindow` (gráficos do histórico, 5 aberturas): `crashes=0` nos dois renderizadores.
- Decisão do padrão: `HARDWARE_ACCELERATION_DEFAULT = false` (SOFTWARE_FAST no Windows). Custo medido de CPU: até +0,03
  da máquina nas expansões; ganho: 1ª expansão com metade da pausa e o flutuante sem engasgo da 2ª em diante.

## Problemas em aberto e riscos

- CPU e tempo de quadro do SOFTWARE_FAST com gráficos e modais: só sem crash medido (`probeHistoryWindow`).
- Máquinas sem medição (CPU fraca, 4K): o padrão vale para a máquina medida.

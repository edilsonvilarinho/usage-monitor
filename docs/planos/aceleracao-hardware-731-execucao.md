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

## Problemas em aberto e riscos

- Variância entre execuções; CPU do SOFTWARE_FAST com gráficos e modais.
- Máquinas sem medição (CPU fraca, 4K): o padrão vale para a máquina medida.

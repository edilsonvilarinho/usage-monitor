# Aceleração por hardware no Linux X11 e no macOS — issue #735

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-05, branch `feat/issue-735-hwaccel-linux-mac`,
commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Estender a chave "Aceleração por hardware" (#731, só Windows) ao Linux X11 e ao macOS, com o padrão desligado
(renderização por software). Decisão do dono do produto, no pedido da #735.

## Fatos confirmados (2026-12-05, `58477b6d`)

- `HardwareAccelerationPreferences.kt`: `HARDWARE_ACCELERATION_DEFAULT = false`; `skikoRenderApiFor` devolve `SOFTWARE`
  no Linux Wayland, `SOFTWARE_FAST` no Windows desligado e `null` nos demais; só o Windows lê a preferência;
  `showHardwareAccelerationToggle` é `true` só no Windows (`cat src/desktopMain/kotlin/com/usagemonitor/HardwareAccelerationPreferences.kt`).
- Skiko 0.150.2, `SkikoProperties.parseRenderApi`: `"SOFTWARE"` vira `SOFTWARE_COMPAT` no macOS e `SOFTWARE_FAST` nos
  demais; `"SOFTWARE_FAST"` é aceito literal em qualquer SO
  (`javap -c -p -constants org/jetbrains/skiko/SkikoProperties.class`, bytecode 162–214).
- O Wayland força `SOFTWARE` pela #421 (tela preta com NVIDIA): a chave lá não teria efeito.
- `quietPreferencesLog()` (`terminal/TerminalCommands.kt:193`) baixa o logger `java.util.prefs` para `WARNING`; o
  arranque gráfico lê a preferência antes do `StderrCapture` (`Main.kt:180`), motivo de a #731 ler só no Windows.

## Decisões

- Desligada no Linux X11 e no macOS: `skiko.renderApi=SOFTWARE`, e o Skiko escolhe o software suportado em cada SO
  (evita `SOFTWARE_FAST` no macOS, que o próprio Skiko não usa para `SOFTWARE`).
- Windows inalterado (`SOFTWARE_FAST`); Wayland inalterado (`SOFTWARE`, sem ler a preferência, chave escondida).
- Padrão continua `false` em todas as plataformas: quem está no Linux X11 ou no macOS passa da GPU para software no
  próximo arranque. Decisão do dono, sem medição nessas plataformas (#340) — ver riscos.
- `quietPreferencesLog()` antes da leitura no arranque, para a leitura nova não sujar o `stderr`.
- Texto da chave inalterado.

## Atividades

- A01 — este plano.
- A02 — `skikoRenderApiFor` e `showHardwareAccelerationToggle` (com `linuxWayland`), `Main.kt`, `SettingsWindowHost.kt`,
  KDoc; design system, protótipo e `hud-notch.md` no mesmo commit.

## Ponto de situação

| Atividade | Comando | Resultado |
|---|---|---|
| A01 | sem harness de teste (plano) | fatos medidos pelos comandos citados acima |
| A02 | `gradlew.bat desktopTest --tests "com.usagemonitor.HardwareAccelerationPreferencesTest" --tests "*SettingsDialogContentTest*" --tests "*ArchitectureRulesTest*"` | vermelho na asserção: `HardwareAccelerationPreferencesTest.kt:86` e `:101` `expected:<SOFTWARE> but was:<null>` (Linux X11, macOS desligada); `:136` e `:141` `expected:<1> but was:<0>` (leitura da preferência no Linux X11 e macOS); `:156` e `:161` `Expected value to be true.` (chave no macOS e no Linux X11). Verde (XML 2026-12-05T17:22Z): `HardwareAccelerationPreferencesTest` 24/0, `SettingsDialogContentTest` 22/0, `ArchitectureRulesTest` 41/0, `CancellationArchitectureRulesTest` 13/0, `ProseArchitectureRulesTest` 23/0. Docs sem harness no mesmo commit: `compose-implementation.md`, `Settings.jsx`, protótipo (comentário do painel Janela), `hud-notch.md`; texto visível inalterado, sem cena nova |

## Problemas em aberto e riscos

- Linux X11 e macOS sem medição de quadro e CPU em software; o ganho da 1ª expansão foi medido só no Windows (#731).
- HUD com alfa em software: o Wayland/XWayland já roda assim; X11 puro e macOS (`SOFTWARE_COMPAT`) não foram abertos.
- macOS Retina em `SOFTWARE_COMPAT` pode custar mais CPU que o Metal; quem sentir liga a chave e reinicia.

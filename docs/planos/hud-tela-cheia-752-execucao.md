# HUD em tela cheia: manter, recolher ou esconder — issue #752

Procedência: Claude Opus 5.6 (orquestração), Claude Code CLI no Windows 11, 2026-12-25, branch
`feat/issue-752-hud-fullscreen`, base `origin/main` (`17fe808d`), commits com a identidade `claude <claude@anthropic.com>`.
Implementação pelos agentes `backend-dev` e `frontend-dev` (modelo do frontmatter em `.claude/agents/`).

## Objetivo

O usuário escolhe o que a HUD faz enquanto um app ocupa a tela inteira no monitor dela.

## Fatos confirmados (leitura do código em `17fe808d`)

- `HudWindowFrame.kt:86` e `:122`: `alwaysOnTop = true` fixo; não há detecção de tela cheia.
- `HudRetract.kt`: o modo recolher já existe (`hudAutoRetract`, faixa `HUD_RETRACTED_STRIP`, 200 ms de intenção).
- `WindowsDwmCloak.kt`: o app já esconde janela pelo DWM sem tirá-la da composição. JNA já é dependência.
- `HudWindow.kt` tem 560 linhas e `HudWindowHost` está perto do teto de 300: regra nova mora em arquivo próprio.
- `UsageAlert.kt`: silêncio e adiamento **adiam** o aviso, não o consomem.
- vinzdg/codenotch#403: compara a janela em primeiro plano com o monitor, tolerância de 4 px, consulta a cada 400 ms.

## Decisões

- Direção **A · Três escolhas**, escolhida pelo usuário em 2026-12-25 (`prototipos/issue-752/index.html`, não versionado).
- `HudFullScreenMode { KEEP, RETRACT, HIDE }`, padrão `KEEP`; valor gravado desconhecido lê `KEEP`. Chave `hudFullScreenMode`.
- **Só Windows**, atrás de função pura com teste da lista de plataformas. Nas demais o controle não aparece e nada muda.
- **É tela cheia**: janela visível, não oculta pelo DWM, de outro processo, que cobre o monitor com tolerância de 4 px por
  lado, e não é da área de trabalho nem da barra de tarefas (`Progman`, `WorkerW`, `Shell_TrayWnd`, `Shell_SecondaryTrayWnd`).
  Maximizada com barra de título (`IsZoomed` e `WS_CAPTION`) não conta, nem com a barra de tarefas em ocultação automática.
- **Por monitor**: compara com o monitor da janela da HUD (`MonitorFromWindow`), em pixels físicos. Se o primeiro plano vai
  para outro monitor ou para o próprio app, a janela em tela cheia já conhecida continua valendo enquanto existir, estiver
  visível e cobrir o monitor da HUD. O mesmo vale
  com o foco no shell, no processo da própria tela cheia ou em janela nenhuma. Janela comum no monitor da HUD a solta.
- Consulta a cada 400 ms, fora da EDT, e **só** com modo diferente de `KEEP`. Falha nativa lê "sem tela cheia".
- `RETRACT` liga o recolher existente enquanto durar a tela cheia, sem gravar `hudAutoRetract`. No modo flutuante a HUD
  já repousa recolhida, e `RETRACT` não muda nada.
- `HIDE` oculta a janela pelo DWM, sem destruí-la nem mudar posição, e adia os alertas pelo caminho do silêncio.

## Valores do protótipo (`prototipos/issue-752/index.html`)

| Item | Valor | Linha |
|---|---|---|
| Rótulo | "Em tela cheia" | 161 |
| Apoio | "Vale quando um app ocupa a tela inteira. A HUD de outro monitor não muda." | 162 |
| Opções, nesta ordem | "Manter", "Recolher", "Esconder" (`AppSegmentedControl`) | 166-168 |
| Estado Manter | "Manter: a HUD fica por cima da tela cheia." | 350 |
| Estado Recolher | "Recolher: a HUD vira faixa na borda; o ponteiro abre." | 350 |
| Estado Esconder | "Esconder: sem faixa e sem alça; os avisos esperam a saída." | 350 |

Inglês: "In full screen"; "Applies when an app takes the whole screen. The HUD on another monitor does not change.";
"Keep", "Fold", "Hide"; "Keep: the HUD stays on top of the full-screen app."; "Fold: the HUD becomes a strip on the edge;
the pointer opens it."; "Hide: no strip and no handle; alerts wait until you leave full screen."

## Atividades

- A01 — este plano.
- A02 — detecção: regra pura, leitura do Windows por porta, preferência gravada e estado observável, com testes.
- A03 — tela e ligação: controle em Configurações › Aparência, recolher, esconder e adiar alertas; protótipo, design system
  e `docs/hud-notch.md`.
- A04 — medição no Windows (navegador, player e jogo em tela cheia), pelo usuário, antes do merge.
- A05 — complemento, depois do merge do PR #763: testes da leitura real de janelas, que nunca tinha rodado num teste.

## Ponto de situação

| Id | Execução | Resultado |
|---|---|---|
| A01 | três direções prototipadas e conferidas no Edge headless; usuário escolheu a A; plano escrito; sem harness (documento) | — |
| A02 | vermelho com stubs: 10 de 47 → `HudFullScreenTest.kt:16`, `:24`, `:30`, `:37`, `:74`, `:80`, `:88`, `HudWindowPreferencesTest.kt:266`, `WindowsFullScreenReaderTest.kt:28` e `:60` (`AssertionError`). Segundo vermelho, na revisão (a janela retida não era solta com outro app no mesmo monitor): 4 de 109 → `HudFullScreenTest.kt:130` e `:138`, `WindowsFullScreenReaderTest.kt:107` e `:149`. Verde: `desktopTest` de `*HudFullScreen*`, `*WindowsFullScreenReader*` e `*ArchitectureRulesTest*` → 109 testes, 0 falhas; `HudWindowPreferencesTest` → 25, 0 falhas | verde |
| A03 (alertas) | vermelho: `gradlew.bat desktopTest --tests "*UsageAlertTest*" --tests "*UsageAlertViewModelTest*"` sem `deferAll` na regra → `UsageAlertTest.kt:214` e `UsageAlertViewModelTest.kt:274` `Expected value to be true` (o aviso saía durante o adiamento). Verde: `*UsageAlert*` e `*ArchitectureRulesTest*` → 156 testes, 0 falhas. Nada liga o adiamento ainda | verde |
| A03 (HUD) | vermelho: controlador em stub → 11 de 23, `HudFullScreenEffectsTest.kt:36`, `:48`, `:60`, `:75`, `:87`, `:100`, `:114`, `:130`, `:148`, `:174` (`AssertionError`) e `:143` (`NoSuchElementException`, nenhum adiamento registrado); `HudAutoRetractForcedTest.kt:19` `AssertionError`. A ligação na janela não tem harness: a leitura real da user32 roda em `WindowsUser32FullScreenReaderSmokeTest`, e o resto fica para a A04. `HudWindowHost` passou a 302 linhas; a ação de atualização saiu para `hudUpdateAction`. Verde: `*FullScreen*`, `*HudWindow*`, `*HudNotch*`, `*HudAutoRetract*`, `*HudFloating*`, `*UsageAlert*` e `*ArchitectureRulesTest*` → 602 testes, 0 falhas | verde |
| A03 (tela) | vermelho: `gradlew.bat desktopTest --tests "*SettingsDialogContentTest*"` sem o controle → 5 de 32, `SettingsDialogContentTest.kt:910`, `:924`, `:936`, `:948` e `:971`; com o controle fora da linha de dados → `:971` (recuo diferente do de "Tamanho da interface"). A cena nova `settings-appearance-window` mostrou o defeito do recuo, que nenhum teste via. Conferida com a direção A: ordem, rótulo, apoio, três opções, linha de estado, recuo e divisória iguais. Verde: `*SettingsDialogContentTest*` → 32 testes, 0 falhas | verde |
| A03 (gravação) | vermelho: `SettingsActionsTest.kt:122` `AssertionError` com a ação em stub (o modo seguia em Manter). O teste de `AppShellStateTest` nasceu verde: guarda a leitura depois de reabrir o app. Verde: `*SettingsActionsTest*`, `*AppShellStateTest*`, `*SettingsDialogContentTest*`, `*Help*` e `*ArchitectureRulesTest*`, já com a `main` de 2026-12-25 → 191 testes, 0 falhas | verde |
| A04 | roteiro entregue ao usuário (navegador, player, jogo, Alt+Tab e clique com a HUD escondida); em 2026-12-25 ele autorizou o merge, sem informar o resultado de cada item. A linha da #752 em `docs/hud-notch.md` continua vazia até haver medição por app | merge autorizado |
| A05 (leitura real) | testes sobre código existente, com janelas AWT reais: decorada, sem moldura, cloaked e handle inválido. Cada guarda foi quebrada sozinha em `WindowsFullScreenReader.kt` e falhou na asserção: PID `expected:<18368> but was:<18369>`, classe `expected:<[SunAwtFrame]> but was:<[]>`, handle inválido `expected null, but was:<FullScreenWindowFacts(handle=0, …)>`; visível, cloaked, maximizada, moldura e limites, `Expected value to be true/false`. Nenhum defeito no leitor. Verde: 8 repetições de `*WindowsUser32FullScreen*`, 5 testes cada, 0 falhas; recorte `*FullScreen*`, `*HudAutoRetract*`, `*UsageAlert*` e `*ArchitectureRulesTest*` → 211 testes, 0 falhas. Cobertura das linhas do PR #763: de 177 para 198 de 225 (88,0%). Sem teste: a ligação de `HudFullScreenEffects.kt` com a janela da HUD (31, 87-130), que só roda no app aberto e fica para a medição manual; a falha do `GetMonitorInfoW` (`WindowsFullScreenReader.kt:143`), que não se provoca numa janela viva; e valores padrão em `UsageAlertViewModel.kt` (51, 171, 172) | verde |

## Problemas em aberto e riscos

- Não medido: tela cheia exclusiva (alguns jogos), em que a HUD pode nem aparecer. Depende da A04.

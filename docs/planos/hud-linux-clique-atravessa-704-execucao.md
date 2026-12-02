# Clique atravessa a área vazia da HUD no Linux — issue #704

Procedência: Claude Opus 5.5 (esforço padrão), Claude Code CLI no Windows 11, 2026-12-02, branch
`fix/issue-704-hud-linux-click-through`, commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

No Linux, com a HUD parada, o clique na área vazia da janela (o espaço reservado ao balão) chega à janela de baixo,
como já acontece no Windows. O notch continua clicável e o balão abre inteiro, sem o corte da #340.

## Fatos confirmados (2026-12-02, `681a92c1`)

- Relato da #704 com duas capturas (baixadas por `curl` com `gh auth token` para o scratchpad e lidas): no Windows o
  botão da página sob a HUD recebe hover e tooltip; no Linux (distro com `apt`), as abas e o `+`/`x` do terminal
  abaixo do notch não recebem clique, numa área retangular marcada pelo relator.
- `src/desktopMain/kotlin/com/usagemonitor/HudHitRegionDecisions.kt:38`: `LINUX -> ONLY_WITHOUT_ALPHA`; `:45`: com
  alfa o recorte não vale. `HudWindowEffects.kt:59`: a região só passa adiante quando `hudHitRegionActive`.
  Logo, no Linux com alfa a janela inteira (tamanho da aberta) recebe toda entrada.
- `docs/hud-notch.md:201-237`: clique em pixel transparente é engolido (medido no Windows 11); `Window.shape` no X11
  corta a pintura e o `null` não limpava (#340, elementary OS/Gala); o Linux com alfa ficou sem recorte de propósito.
- JNA já é dependência (`gradle/libs.versions.toml:16`, `jna = "5.19.1"`), com Xlib por JNA em
  `presentation/ui/CompositorWindowDrag.kt` (conexão X própria, subida até a janela com `WM_STATE`).

## Decisões

- **Escolha do dono (2026-12-02):** recorte **só de entrada** pela extensão X Shape (`ShapeInput`), por JNA. Ele
  restringe onde a janela recebe ponteiro sem cortar a pintura; o balão cortado da #340 vem do recorte de
  pintura (`ShapeBounding`, que é o que `Window.shape` aplica) e não tem como voltar por este caminho.
- Linux sem alfa mantém o recorte de emergência por `Window.shape` (#426). Windows e macOS não mudam.
- A escolha do mecanismo é função pura com teste da lista de plataformas (regra #340); enum novo, nenhum valor novo
  em `HudHitRegionMode`.
- **Medição antes do merge pelo relator da #704** (decisão do dono): PR sem auto-merge até o retorno.
- **Revista pelo dono (2026-12-02):** a medição passa a ser a beta `v42.4.1-beta.1`. O PR é mesclado com o CI verde
  e a tag sai na `main` com a correção; risco #342 aceito só para o canal beta, conserto por `beta.2`.

## Atividades

| ID | O quê |
|---|---|
| A01 | Este plano |
| A02 | Decisão pura do mecanismo por plataforma/alfa + aplicador X Shape de entrada por JNA, com diagnóstico no `app.log` |
| A03 | `docs/hud-notch.md` e `CLAUDE.md` descrevem o recorte de entrada no Linux |

## Ponto de situação

| ID | Comando | Resultado |
|---|---|---|
| A01 | — (documento, sem teste) | Plano registrado |
| A02 | Vermelho: `gradlew.bat desktopTest --tests "com.usagemonitor.HudNotchGeometryTest"` | 49 testes, 2 falhas: `:143 expected:<X11_INPUT_SHAPE> but was:<WINDOW_SHAPE>`; `:151 expected:<Rectangle[x=15,y=30,width=150,height=45]> but was:<Rectangle[x=10,y=20,width=100,height=30]>` |
| A02 | Verde: `gradlew.bat desktopTest --tests "com.usagemonitor.HudNotchGeometryTest" --tests "*ArchitectureRulesTest*"`; `gradlew.bat desktopJar` | 126 testes, 0 falhas (XML: 49 + 41 + 13 + 23); jar exit 0. Aplicador X11 sem teste: cola nativa, fora do Kover por nome |
| A03 | — (documentação, sem teste); conferência por `git diff docs/hud-notch.md CLAUDE.md` | `hud-notch.md` com o recorte de entrada do Linux; regra do notch no `CLAUDE.md` cita `hudHitRegionMechanism` |
| CI | `gh workflow run ci.yml --ref fix/issue-704-hud-linux-click-through` (Actions em `major_outage`, sem run do PR) | Run 46934164165 em `885e64f3`: 12 jobs `success`, `screen-diff` pulado; não conta como check do PR |

## Problemas em aberto e riscos

- Nenhum teste exercita o sistema de janelas: o comportamento nativo (X11 nativo e XWayland sob KWin/Mutter) só é
  provado pela medição do relator.
- Gerenciador que reparenta: a forma de entrada vai na janela cliente (`WM_STATE`); se o gerenciador não propagar a
  região de entrada para a moldura, o clique pode parar na moldura. Só a medição responde.

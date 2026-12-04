# Contraste da marca de ritmo da barra de cota — issue #708

Procedência: Claude Opus 5.5 (esforço padrão), Claude Code CLI no Windows 11, 2026-12-04, branch
`fix/issue-708-pace-marker-contrast`, commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

A marca de ritmo (#327) de `AppProgressTrack` é pintada com `colorScheme.onSurface` em qualquer posição. Sobre o
preenchimento verde ou laranja o contraste cai abaixo de 3:1 (WCAG 1.4.11). A marca passa a ter, em cada trecho,
a cor que contrasta com o que está embaixo dela.

## Fatos confirmados (2026-12-04, `e4d84c11`)

- `AppStates.kt:199`: `val markerColor = MaterialTheme.colorScheme.onSurface`; `:213` pinta um único `drawRect` de
  `MARKER_WIDTH` (2dp) na altura inteira do trilho, por cima do preenchimento.
- Embaixo da marca há três cores: o preenchimento (`AppTone.color()`, `AppStates.kt:77-86`), o trilho vazio
  (`surfaceVariant` = `preset.raised`) e o anel de 1dp (`outlineVariant` = `preset.border`) — `AppTheme.kt:551-620`.
- Medição por script (`contrast.mjs`, luminância relativa WCAG, 26 presets de `AppThemePresets.kt`): escolhendo,
  para cada cor de fundo, o mais contrastante entre `preset.foreground` e `preset.background`, o pior caso entre os
  5 tons (NEUTRAL, OK, WARNING, CRITICAL, INFO), o trilho e o anel é **4,65:1**; nenhum par abaixo de 3:1.
- Contrato: `docs/design-system/components/data/AppProgressTrack.prompt.md:7-11` e `.jsx`; protótipo
  `docs/planos/prototipo-visual-opencode.html:410-412` pinta `.track > b` com `var(--fg)`.

## Decisões

- **Cor por trecho, função pura:** `paceMarkerColor(under, light, dark)` devolve o candidato de maior contraste
  contra `under`. A marca é desenhada em dois retângulos: o trecho sobre o preenchimento usa a cor escolhida contra
  o tom; o trecho sobre o trilho, a escolhida contra `surfaceVariant`. A fronteira é a borda do preenchimento.
- **Candidatos:** `onSurface` (`foreground`) e `background` do esquema — já existem em todo preset; nenhum token novo.
- Sem halo: aumentaria a marca para 4dp e esconderia o limite do preenchimento.

## Atividades

| Id | Atividade |
|---|---|
| A01 | Este plano. |
| A02 | `paceMarkerColor` + teste presets × tons (≥ 3:1) + desenho em dois trechos + contrato e protótipo. |

## Ponto de situação

Cada linha é escrita no commit da atividade que descreve, com o comando executado e o resultado.

| Atividade | Alteração | Comando e resultado |
|---|---|---|
| A01 | Plano criado. | Sem harness de teste; validado pela medição `node contrast.mjs` → `26 presets; worst 4.65`. |
| A02 | `paceMarkerColor` (maior contraste WCAG entre `onSurface` e `background`), marca em dois trechos, `PaceMarkerContrastTest` (26 presets × 5 tons + trilho + anel), teste de pixel em `AppStatesTest`; contrato `AppProgressTrack.prompt.md`/`.jsx` e protótipo com `.track > b.on-fill`. | Vermelho (stub devolve `light`): `gradlew.bat desktopTest --tests "*PaceMarkerContrastTest*" --tests "*AppStatesTest*"` → `Marca de ritmo com razão 1.80 sobre tom NEUTRAL no preset OBSIDIANA_DARK (mínimo 3.0)`; `Marca com razão 2.70 sobre o preenchimento (mínimo 3.0)`. Verde: mesmo comando + `*ArchitectureRulesTest*` → 2/2, 14/14, 41/41, 0 falhas. |

## Problemas em aberto e riscos

- O anel de 1dp recebe a cor do trecho de trilho; medido acima de 3:1, mas não há teste de tela do pixel.
- Não medido em tela: a verificação é por cor de token, como na issue.

# Usage Monitor — Design System

Visual system for **Usage Monitor**, a Kotlin Multiplatform + Compose Desktop app that
tracks consumption, balance and quotas of AI tools and APIs in one panel.

The product monitors remote and local integrations (Anthropic, Codex, MiniMax, DeepSeek,
OpenCode Zen Free, OpenCode Go, Kilo Free, OpenRouter, Gemini CLI, Cursor, Antigravity CLI), keeps history in SQLite, auto-refreshes every 10 minutes,
supports card reorder/minimize, light/dark theme, PT/EN, auto-start on Windows/Linux/macOS,
and update checks through GitHub Releases. Optional self-hosted team server aggregates the
same Anthropic account across machines.

## Sources this system was built from

| Source | What was read |
| --- | --- |
| `uploads/prototipo-visual-opencode.html` (attached by the owner) | The approved visual prototype: full token board, 17 shared primitives, 24 screens, PDF layout, light theme. **This file is the ground truth for every value here.** |
| https://github.com/edilsonvilarinho/usage-monitor | Repository README (product behaviour, integrations, persisted preferences, architecture, update lifecycle, installer constraints). Read over the public web — the GitHub tools were not connected in this session, so **no Kotlin source or Compose theme file was read directly**. |

Not read: `src/**` Kotlin/Compose sources, `img/*.png` product screenshots, `UI_REDESIGN_PLAN.md`,
`server/`. See CAVEATS at the bottom.

---

## CONTENT FUNDAMENTALS

**Language.** Interface copy is **Portuguese (pt-BR)**; code identifiers are English, comments
Portuguese (the repo's own rule). The app also ships EN, so no copy may depend on Portuguese
word length. Numbers follow pt-BR: comma decimal, thin space thousands, `US$ 3,1841`.

**Voice.** Third person, impersonal, no "you". The app states facts about the machine, never
about the user: "Limite de requisições atingido", not "Você atingiu o limite".

**Casing.** Sentence case for titles, tabs, buttons and prose. UPPERCASE only in mono-10
eyebrows and column headers, with `.07em` tracking. Never small caps, never uppercase above 10px.

**Every state carries a word.** `Normal` · `Atenção` · `Crítico` · `Desconectado` ·
`Saudável` · `Saturada` · `Trabalhando agora` · `Conectado` · `Contexto indisponível` (neutro:
o contexto não foi medido, então não é saudável nem crítico). A colored dot alone is never
a status.

**A disabled control always says why.** Not "Indisponível" but the actual reason:
"macOS: o DMG não tem Developer ID…", "Instalação .deb: aqueles arquivos pertencem ao
gerenciador de pacotes…". A grey control without an explanation is worse than no control.

**Explain the measure, not just the number.** "Janela 5h — ancorada no reset da conta"
(not the last five wall-clock hours). "Custo estimado a preço de tabela, não é fatura."
"Pausas maiores que 5 min descartadas." "Saldo não expira." The app reports money and quotas;
an unqualified number invites a wrong decision.

**Never claim an aggregate the app does not compute.** The prototype drew "4 fontes" in green
in the status bar and it was cut: with one source in error the green would lie. Source failure
belongs to a banner.

**No emoji in the interface's own words** — the one exception is the account emoji the user picks
(below). No exclamation marks. No marketing adjectives. Tone examples:

- Empty: "Nenhum turno nesta janela."
- Partial failure: "Anthropic — Padrão · Limite de requisições atingido. Aguarde antes de tentar de novo."
- Data absent by API shape: "Créditos de uso indisponíveis · A resposta veio sem limite mensal. A linha de créditos não é exibida nesta coleta."
- Privacy: "Não trafega conteúdo de prompt nem de resposta. Só metadados de uso."

---

## VISUAL FOUNDATIONS

**Dark-first.** `:root` carries the full dark palette — the approved reference. Light comes
from `prefers-color-scheme` **and** the explicit `[data-app-theme="light"]` scope, never from
the media query alone, because the app owns a theme switch that must win.

**Surfaces.** Four steps inside ~14% luminance: `--bg` `--surface` `--raised` `--border`. The
steps stay close on purpose; what made the app read flat is fixed by what sits **on top** of them
(`AppSurfaceLadder`, derived from the preset, never hand-tuned per theme): a translucent hover and
pressed **layer** added over whatever surface is below (so a hovered row inside a hovered card
still reacts), a 1dp inner **highlight** at the top, a neutral **sheen** gradient over the first
56px, and a **border that is lighter on top** in dark (darker at the bottom in light). No accent
glow on top of surfaces, no tinted cards, no colored card backgrounds.

**Color area.** The nine integration accents are fixed (AA 4.5:1 on both surfaces, hue preserved
across themes, ≥20° apart). What changed from the old UI is the **area**: from whole-card fill
to a 2px marker, a chart line, and value text. `--oc` is the color of the monitored OpenCode
integration — never the app's brand color.

**Nine accents, eleven sources.** The accent is the identity of the *vendor*, not of one card:
OpenCode Zen Free (read from the local SQLite) and OpenCode Go (the paid subscription, read over
HTTP) are two sources that both wear `--oc`. Adding a hue would have to clear AA on both
surfaces and stay ≥20° from all the others — a real cost, paid to distinguish two plans of the same
product. What separates the two cards is the title, and "colour never informs alone" already
guarantees that is enough. `--openrouter` does **not** reuse any other accent: OpenRouter is not the
vendor of any source already monitored, so sharing a hue would visually associate two unrelated
companies. Rose/magenta (~336°) fills the arc between `--deepseek` (270°) and `--minimax` (24°).

`--gemini` and `--cursor` came with issue #267 under the same two rules. **Gemini CLI and
Antigravity share `--gemini`**: both are Google tools, exactly the OpenCode case. `--gemini` is
orchid at ~294° — 24° from `--deepseek` and 42° from `--openrouter`. **Cursor gets `--cursor`**:
it is the vendor of no other source. Lime at ~90° sits 36° from `--kilo` (54°) and 40° from `--oc`
(130°). Both keep their hue in the light variant (`#7C1D87`, `#477915`) and are checked by
`AppAccentsContrastTest` like the other seven.

**Account colour** (issue #275). Several Claude accounts on one PC all wore `--anthropic`, and only
the title told them apart. Each account may take one of eight fixed colours (`AccountAccent`: blue,
cyan, green, lime, amber, orange, rose, violet), each with a dark and a light variant under the same
rules as the vendor accents: AA 4.5:1 on both surfaces, hue kept within 30° across themes, ≥20°
between colours. **The account colour replaces the vendor accent only where the accent already
appears**: the card's 2px marker and provider mark, the HUD balloon header and the Accounts row
marker. It never tints a surface. In the HUD notch the provider mark at the core of the ring stays in
the text colour **unless the user picked a colour**. With two Claude accounts the core is the only
spot of the collapsed notch that says which is which, and there the choice is the user's. "Default"
(no choice) is the vendor accent. It is picked with `AppSwatchChip`.

**Account emoji** (issue #287). Colour only separates two Claude accounts for someone who remembers
which tone is which. Each account may also take one of sixteen fixed emoji (`AccountEmoji`), shown
as a 14dp badge at the top-right corner of its HUD ring, beside the provider mark in the card header
and the balloon header, and before the label in the Accounts row. **It is user content, not chrome**
— the same nature as the account label, so the "no emoji" rule does not reach it. The set is fixed
for the same reason the palette is: every glyph is one code point with default emoji presentation,
seen rendered in colour by Compose, where a free field would bring ZWJ sequences, skin tones and
flags of unpredictable width that turn into an empty box where the font is missing. The badge
overshoots the ring by 4dp into space the notch already has, so it never changes the notch geometry.
It is decorative for semantics: the name is always written beside it. Picked with `AppGlyphChip`.

**Type.** Two families. **IBM Plex Mono** for titles, labels, numbers, tables and window chrome
(tabular alignment); **IBM Plex Sans** for explanatory prose only. Weights 400/500/600. Six sizes:
10 · 12 · 14 · 16 · 20 · 28. Every number is `tabular-nums`; money and token counts right-align.

**Space.** 4px grid: 4 · 8 · 12 · 16 · 24 · 32. Two densities — `--s3` padding / `--s2` gap in
the dashboard window (kept narrow beside an editor), `--s4` in every other window (they open wide).
Fixed chrome heights are contracts with Compose: title bar 34, toolbar 34, status bar 30,
update strip 28, control 28.

**Shape.** Radius 4 chip · 6 control · 8 panel · 10 window. **10dp is the ceiling** — the old
10–28dp range is what made every surface read as one big card.

**Depth.** Five levels (`AppDepth`), each two stacked neutral shadows — a short dense *key* that
seats the object and a wide faint *ambient* that gives distance: `FLAT` rows, cells and blocks
inside a panel (never a shadow inside a surface) · `CARD` panels and cards at rest · `RAISED` a
hovered card and tooltips · `OVERLAY` menus · `DIALOG` a dragged card and the HUD. `CARD`'s
ambient stays at 6dp because the dashboard gap is 12dp. **In dark, black shadow barely shows**
(measured: 10dp darkens `#131010` by 3/255) — there the volume comes from light: highlight, sheen
and the lit top border. Hierarchy is still read by layer and divider first.

**Backgrounds.** No imagery, no illustration, no pattern, no texture. **One surface gradient only**: the
neutral top sheen of panels, cards and the HUD. Never an accent gradient, never behind a chart. The only graphics are data: line charts, bar series, a per-hour activity heatmap,
stacked composition bars — all drawn in accent colors on `--raised`.
**HUD exception — Gargantua (2026-09-28).** `AppGargantuaRing` has a procedural dark core,
inclined gold accretion disc and gravitational lens inside its 64dp indicator. Dedicated
`--gargantua-*` colours are scenery, never data, identity or a window background. Up to three
quota arcs retain semantic colours and faithful percentages outside the scene; each is plasma in its own
tone inside a glass tube (translucent wall, reflections lit from the upper left) and never changes
length. The scene stays quiet so it never competes with the arcs or the session comet. This exception applies only to the HUD indicator; its surface and balloons
keep the selected theme.

**Borders and dividers.** 1px `--border` everywhere. A row owns its **bottom** divider (which is
why a list needs no gap and the nested guide comes out continuous). The nested-group stroke is
2dp, drawn per item with `drawBehind` — not `Modifier.border`, which rounds thickness up and
paints after the content.

**Transparency and blur.** No blur, no acrylic. **One transparent window**: the HUD notch, so it can
have its silhouette and shadow; it is notch-sized at rest because a transparent pixel swallows the
click (measured on Windows 11). The main window and the HUD keep the user-set opacity (50–100%)
applied to the whole window by the OS, not per element — except that on Windows the HUD never goes
below 55%: at 50% the transparent window stops receiving the pointer. Modal windows use window
opacity only for their own fade, and only on Windows.

**Hover.** A `--hover-layer` is added over the surface below, text goes from `--muted` to
`--fg`. Elevated surfaces (the dashboard card) also **lift**: one depth level up and 1dp higher,
on the `GENTLE` spring. Never a hue shift. Close button is the one exception: it fills `--crit`
with white.

**Press / focus.** Press adds `--pressed-layer`, one step above hover; surfaces without text (icon
buttons, the card's actions, the HUD) also scale to 0.96 on the `SNAPPY` spring — never text, which
blurs when scaled. No ripple. Focus is a 2px `--info` outline with 1px offset (inset on fields,
crossfading from the neutral stroke).

**Motion.** 120ms hover/focus · 180ms selection · 240ms expand/collapse · 90ms exit. **Tween
for color and opacity, spring for position, size and scale** (`AppMotion.Springs`: `GENTLE` for
data and surfaces, `SNAPPY` for selection and press, `EXPRESSIVE` only for the menu — its rebound read as a tremor in the HUD).
Modais abrem com o fade da janela (120 ms, só Windows) e o fade do fundo do diálogo; sem E9 nem replay na troca de conteúdo (#729, decisão do dono).
A spring keeps its velocity when the target changes mid-flight — the fixed-length tweens stopped
dry and restarted from zero, which is what made the app read as stiff. **No overshoot on data**:
bars, rings and numbers settle without rebounding past the value. Every transition is finite.
**Continuous animation lives only behind `AppMotionPolicy.continuous`**, off by default in
`AppTheme` so component tests and capture generators never meet it (an endless animation hangs
`waitForIdle`); the app turns it on only for live state. **"Reduzir animações"** (Settings →
General) turns every transition into an instant swap and stops anything continuous. First load is
a **static skeleton**, never a shimmer. A refreshing card turns its refresh glyph (tinted `--info`)
only while continuous motion is on; otherwise the glyph stays still and the label says
"Atualizando…". Numbers that change (quota percent, metric value) slide in the direction of the
change (`AppAnimatedNumber`). Gargantua's decorative filaments use a 14000ms orbit, accelerating to
4000ms while refreshing; attention breathes over 3200ms and the blue active-session comet orbits
over 2600ms; plasma pulses cross each quota arc in 2800ms, fading out before either end. All
require `continuous && !reduced`; the static scene remains complete. Quota arcs never rotate or
change length, and provider marks never rotate.

**Cards.** There are no "cards" in the decorative sense. There is one data surface: `--surface`
fill, 1px border lit on top, radius 8, `--shadow-card`, top sheen and highlight, optional 2px
source marker in its header.

**Layout rules.** Dashboard is a 2-column grid of panels with `--s3` gap; other windows stack
full-width panels. Every window that slices by time pins its parameters in one 34dp toolbar and
scrolls the content below. Minimum sizes: dashboard 380dp wide (cards-only mode), the seven-column
presence table needs 1030 × 620dp.

**PDF report.** Canonical **dark** layout independent of the interface theme: IBM Plex embedded,
compact header, discreet surface alternation in tables, restricted semantic color. The only place
zebra striping is allowed.

---

## ICONOGRAPHY

**There is no icon library and no icon font.** The app embeds neither an icon font nor an SVG
sprite. Glyphs are **Unicode marks rendered in IBM Plex Mono**, which is already loaded:

`↻` refresh · `–` minimize · `+` expand · `×` close · `□` maximize · `⏱` history ·
`▣` CLI sessions · `◫` team usage · `◉` connected now · `▾ ▸` collapse/expand · `·` empty.

Every glyph button carries its meaning in `aria-label` / `contentDescription` — that is where the
semaphore explanation lives ("1 sessão ativa agora pede atenção: …"), and it is what the Compose
component tests observe. A text button would have nowhere to put it.

**Emoji are never used as icons.** Unicode marks are used as icons, deliberately and only from the
list above. The account emoji is identification the user chose, not an icon (see "Account emoji").

**Provider marks — the one exception** (`AppProviderMark`). Identification is not a control: the
Claude asterisk, the OpenAI knot, the Cursor cube and the others are small monochrome SVG paths
(Simple Icons CC0 and lobe-icons MIT, the same set ai-usagebar ships), tinted by the source accent in
card headers and by the foreground inside a HUD ring. The provider name is always written beside
the mark, so it is decorative for semantics. Control glyphs stay Unicode.

**App icon.** Gargantua with the name (round I10 of `usage-monitor-visual-options`, chosen by the
owner), built by `tools/brand/render_icons.py` and drawn **per size**, because 16px cannot carry a
word: from 96px the core with its disk over **USAGE MONITOR**; from 32 to 64px the initials
**U·M** with a miniature Gargantua as the middle dot; at 24px and below the core with its disk
alone. The band is picked by *logical* size (a 32px `@2x` chunk is a 16pt icon). Windows get the
64px initials, the tray the 32px core, the Linux menu and the installers the full name. In
`assets/`: `app-icon.png`, `app-icon-initials.png`, `app-icon-tray.png`, all written by the
script. The tray risk dot and usage ring are drawn over the core; `ON_TRACK` lights nothing — a
permanent green dot is decoration.

---

## Index

| Path | What it is |
| --- | --- |
| `styles.css` | Global entry point. `@import` lines only. |
| `tokens/` | `fonts` `colors` `typography` `spacing` `shape` `motion` `base`, plus `terminal` (CLI only, not imported by `styles.css`) |
| `cli/` | Terminal mode design system (CLI, status lines, `usage-monitor tui`, setup and headless service): foundations, glyphs, primitives, copy (PT). Screen mockups in `docs/planos/prototipo-modo-cli.html` |
| `assets/` | App icon per size band (full name, initials, tray core), written by `render_icons.py` |
| `components/core/` | AppButton · AppIconButton · AppMenu · AppPanel (+Header/Body) · AppSourceMark (+Dot) · AppProviderMark · AppMetric · AppTooltipSurface |
| `components/forms/` | AppTextField · AppTextArea · AppSwitch · AppTabs · AppSegmentedControl · AppSwatchChip · AppGlyphChip |
| `components/data/` | AppProgressTrack · AppStatusIndicator (+AppStatusDot) · AppStatusPill · AppDataRow (+AppKey/AppValue) · AppDataTable · AppColumnHeader · AppGroupBand · AppUsageRing · AppGargantuaRing (HUD) · AppChartKey |
| `components/feedback/` | AppBanner · AppDialog · AppConfirmationDialog · AppEmptyState · AppLoadingState · AppErrorState · AppStepTrail (+AppStepList) |
| `components/shell/` | AppWindowFrame · AppStatusBar · AppToolbar · AppUpdateStrip · AppSettingsNav · AppHudBar |
| `guidelines/` | 21 foundation specimen cards (Colors, Type, Spacing, Patterns, Brand) |
| `ui_kits/desktop-app/` | Click-through recreation: Dashboard, cards-only mode, History, CLI Sessions, Session detail, Team usage, Presence, Settings |
| `_ds_local.js` | Mount helper so cards and kits render before/without the compiled bundle |
| `SKILL.md` | Agent Skills entry point |
| `compose-implementation.md` | How the tokens, depth, motion, modals, type and primitives are built in Compose, with the decisions and measurements behind them (PT; moved from `CLAUDE.md`) |

### Compose names

Most components here carry the prototype's name; the Compose primitive that implements them
sometimes has another. An audit on 2026-10-14 (`docs/planos/boas-praticas-377-execucao.md`, F2)
found 16 public `App*` composables whose name no contract cited. Where each one is specified:

| Compose (`presentation/ui/components/`) | Contract |
| --- | --- |
| `AppWindowScaffold` | `shell/AppWindowFrame` — the body only: background, margin, status bar. The title bar is `DesktopDialogFrame` (desktop) |
| `AppScreenSurface` | `shell/AppWindowFrame` — screen root: window background and content colour (`onBackground`), no margin. a production `Surface(` outside `presentation/ui/components/` fails `ArchitectureRulesTest` (#598) |
| `AppDataSurface` | `core/AppPanel` |
| `AppDataSurfaceFlush` | `core/AppPanel`, `AppPanelBody flush` |
| `AppSectionHeader` | `core/AppPanel`, `AppPanelHeader` |
| `AppSourceMarker` | `core/AppSourceMark` |
| `AppMetricBlock` | `core/AppMetric` |
| `AppAnimatedNumber` | `core/AppMetric`, **Motion** |
| `AppTooltip` | `core/AppTooltipSurface` — the plain-text tooltip, one of the four owners it names |
| `AppColumnHeaderRow` | `data/AppDataTable`, `data/AppColumnHeader` |
| `AppColumnHeaderLabel` | `data/AppColumnHeader` |
| `AppCellValue` | `data/AppDataTable` |
| `AppDivider`, `AppVerticalDivider` | *Visual foundations → Borders and dividers*, above |
| `AppExpandable` | `feedback/AppBanner` describes its one use (the update strip); **no contract of its own** |
| `AppToggleChip` | **No contract** — `forms/AppSwatchChip` only names it as the contrast ("switches one restriction on or off") |

The last two are open gaps: a contract for each is design work, not a rename.

### Intentional additions

The prototype names 17 shared primitives but does not enumerate them all. Beyond the ones it
draws explicitly, this system adds four **chrome** components that the prototype's screens use
without naming: `AppWindowFrame`, `AppStatusBar`, `AppToolbar`, `AppSettingsNav` — plus
`AppUpdateStrip` (the prototype's "faixa de atualização — os quatro estados"),
`AppColumnHeader` (its `.colhead` strip), and `AppHudBar` (its "Barra HUD", issue #164 — a draggable
panel, no wider than 420dp, showing one summary line at rest and one 20dp row per monitored quota on
hover). Seven versions were found wrong live, one at a time: full width, because always-on-top plus
edge-to-edge covered other windows own top 24dp; a fixed 320dp corner pill, because it still measured
320dp to show the word "Normal"; a single line with only the worst source, because the other accounts
had no signal they existed; those others behind a hover tooltip, because the popup is clipped inside a
24dp window and flickered over its own trigger; a list with no consumption at all; one row per source,
because an account with a 5h and a 7d window still showed one limit; and one row per quota always
visible, because ten rows on screen said what fits in one. `AppStatusDot` is the seventh addition,
extracted from `AppStatusIndicator` for the collapsed state. **The depth-and-motion pass replaced the
strip with a notch** docked to a screen edge (see `AppHudBar.prompt.md`) and added `AppUsageRing`,
the eighth: one arc per quota, never a ring per vendor. Its third round stopped the notch from
growing: hovering a ring opens a **balloon for that account only**, with the card's own buttons, and
a move hand and a gear sit past its ends — the gear holding everything the footer offers. No new
primitive: the balloon reuses the card's `CardActionButton` and the footer's action row. The
Gargantua pass adds a dedicated HUD indicator, `AppGargantuaRing`: 64dp instead of 44dp, with a
decorative accretion scene separated from the quota arcs. `AppUsageRing` remains unchanged for
other consumers. Both the scene and provider mapping support all eleven sources; provider marks,
account colours and account badges remain identification, with no provider-specific animation.

### The conformance pass — 2026-08-27

Adopting this system across the Compose app (issue #117) produced six primitives, each one born of a
repetition that was measured, not guessed. Three are components; three are Compose `Modifier`
extensions or token objects that have no counterpart here, and are listed for the record.

| Name | What it is | Why it exists |
| --- | --- | --- |
| `AppGroupBand` | Component, `components/data/` | The quiet account sub-band. Team usage and presence both drew it by hand — it is the third step of the surface ladder the prototype draws but does not name. **Not** the panel header: that one speaks loud (`--t12` on `--fg`), this one speaks low (`--t10` on `--muted`), and swapping them inverts the hierarchy. Not the nested-children pattern either (`guidelines/pattern-nested-guide.html`) — the two answer different questions about aninhamento; see that guideline's note, corrected 2026-09-04 (issue #223) from `--bg` to `--surface` to match `Modifier.appNestedGroupItem`, the real implementation. |
| `AppSettingsNav` | Component, `components/shell/` | Already published here; the Compose side had it as two private functions inside the dialog, under another name. The names now match. |
| `AppTooltipSurface` | Component, `components/core/` | The bubble anatomy — `--raised`, radius 6, 1px border, the short 2dp overlay — was written out in four places, which is what let two tooltips over the same chart float at different heights. Published 2026-09-04 (issue #223): the Compose primitive existed since the conformance pass, this system only described it in prose. |
| `Modifier.appNestedGroupItem` | Compose-only | Surface + 2dp guide + indent, per list item. It cannot be the panel: that one clips and rounds, and applied per row it would box every child and cut the guide, which stays continuous only because the list has no gap. |
| `Modifier.appSurfaceBlock` | Compose-only | Clip + fill + 1px border with no layout. It is what removed the product's last Material `Card`. Colour is a parameter because hover in this system **is** a neutral-surface swap. |
| `AppChrome` | Compose-only token object | The five fixed heights `tokens/spacing.css` publishes. They lived as three private constants across two files plus a literal in the desktop frame — four owners for one value. |

**What the pass did not convert, and why.** The chrome button is not `AppIconButton`: it fills the
title bar's height, and the icon button is 26dp with a border. The two account bands that carry
seven aligned columns are not panel headers: a header is title, subtitle and actions, with nowhere
to put columns. Stacked composition bars, colour swatches and theme previews keep painting directly —
charts and previews are the one place this system allows it.

---

## CAVEATS

**Observed HUD table (#379, 2026-10-05).** Direction 02 was selected: a 264dp balloon with the
source title above `Atividade local`, one explicit unit and fixed model/5h/7-day column captions.
Names and counts use the theme's primary text colour; the four-row scroll viewport is 196dp
(49dp per row). See `components/shell/AppHudBar.prompt.md` for geometry and accessibility.

- **No Kotlin/Compose source was read.** Values here come from the approved HTML prototype and
  the repo README. Compose theme files may name things differently; if a token name in
  `AppTheme` disagrees, the Kotlin side wins and this system should be corrected.
- **No product screenshots or the tour GIF were imported** (`img/*.png`, `img/tour.gif`) —
  binaries could not be fetched in this session. Drop them into `assets/` (or connect the
  GitHub repository) and the UI kit can be cross-checked pixel by pixel.
- **Fonts come from Google Fonts**, not from the app's embedded TTFs. If the app ships specific
  IBM Plex files (subset, hinted, or a different version), add them and replace
  `tokens/fonts.css` with local `@font-face` rules.
- The prototype's section 15 lists open questions it does not decide (the macOS `.icns`
  validation). Those remain open here too. The font loading signature, once open, is settled:
  `Font(resource, weight, style)`, checked on Compose Desktop 1.7.1 and again on 1.12.1 (#351).
- Team-trend and active-time features depend on server 0.6.0+/0.7.0+; the kit shows the
  supported case and the degraded banner, not every server version combination.

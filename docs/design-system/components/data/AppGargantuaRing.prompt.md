Gargantua indicator for the HUD only. A luminous accretion disc and gravitational lens surround a
dark core; up to three concentric quota arcs stay readable outside the scene. Compose:
`AppGargantuaRing`. The generic `AppUsageRing` remains available for other data surfaces.

```jsx
<AppGargantuaRing provider="anthropic" active continuous
  arcs={[{ fraction: .94, level: 'warn' }, { fraction: .51, level: 'ok' }]}
  attentionIndex={0} label="Anthropic — Padrão · 7d 94% · 5h 51% · Atenção" />
```

**Data and scenery have different jobs.** Each quota arc starts at 12 o'clock, clockwise, from
zero to its clamped fraction; it never rotates and never borrows gold from the disc. The track is
a glass tube: a translucent wall with reflections lit from the upper left (strong on the inner rim,
faint on the outer). The value is plasma inside the tube in its own semantic tone: a soft halo, the
tone body and a bright white-tinted core, with the glass reflection passing over it. Three light
pulses may travel along the plasma, fading out near both ends, so no pixel beyond the value ever
changes. A zero quota shows only the empty glass. Outer first,
longest window first, at most three; the balloon keeps every quota. A quota without a forecast has
no glass wall: its track is a **debris ring** (J7) — irregular fragments (length, gap, width,
radius and brightness vary, about one in three gold, the rest white, opacity 12–32% lit from the
upper left) that stay inside the tube and orbit at their own speeds, inner ones faster, so they
overtake each other. Shape changes with the colour, so "no verdict" never rests on tone alone.
The fragment table is fixed (seed 31) and identical on every account. Preserve the supplied fraction, period, semantic tone and absence of a projection.
Balances and observed activity never become invented quota percentages. The percent and status
word remain beside the indicator, with the existing compact-mode semantics.

**Geometry.** `--gargantua-size: 64px`, stroke 2.5px, gap 1.5px. The larger core keeps provider marks
legible at three quotas. Quota arcs sit outside the disc. The blue active-session comet (with a straight ion tail beside its curved dust tail since F10, never past the head's halo) orbits
outside the outer quota and retains its reserved reach in HUD sizing; it must not be clipped by
the indicator, neighbour, notch or desktop window. The account emoji remains a separate badge.

**Subagents (#710, AZ1).** `agentCount` (default 0) and `agentStyle` (`GargantuaAgentStyle`) show the
account's running subagents. In the full strip, `MOONS`: one hot moon per running subagent outside
the ring, at most five, then "+N". Minimized, `SINGLE_COUNT`: one moon carrying the count, in transit
and in each member glyph orbiting the minimized black hole; the central 40dp ring shows nothing and
never sums accounts. The orbit moves only with `AppMotionPolicy.continuous && !reduced && agentCount > 0`,
otherwise it stays still. Glyph semantics add "· N agentes em execução". Running means a subagent
without `finished`, not interrupted, and written within `ACTIVE_SESSION_WINDOW_MILLIS` (5 min). The
collapsed 10dp strip shows no indicator.

**Minimized (#576).** A ring for an account minimized in the HUD is drawn at `--gargantua-minimized-size: 28px` (`AppGargantuaTokens.minimizedSize`), with the same stroke, gap and mark proportions, its focus line (e.g. `5h 61%`) beside it and no state pill. Reduced motion cuts the 64px to 28px change (`--dur-gargantua-minimize`, 520ms) instantly. See `docs/hud-notch.md`.

**Scene — quiet on purpose.** The scene must never compete with the quota arcs or the active-session
comet. A faint warm glow, a large event-horizon shadow (62% of the free core) edged by a thin photon
ring, the **back of the disc bent over the horizon** (AL1 · Gargantua de Interstellar, #517: a wide
upper arc at 1.17 × the horizon radius, 8.5% of the free core thick, and a thin lower arc at 1.07 ×,
45% as strong — both running ember on the receding side to `--gargantua-lens-far` on the approaching
side, ends fading) and one translucent disc band tilted -12°: back half behind the shadow, **thinner
(7.5%) and at 60% of the front's opacity**, front half wider (9%) across the shadow **and across the
provider mark**, lighter on the approaching side (Doppler: ember 40% → gold 65% → hot 90%) and ember
on the receding side. Depth order: glow, lens, back half, horizon, photon ring, **mark**, front half,
quota arcs. Three faint filaments cross it (integer turns per cycle, so the
loop never jumps). A stronger six-band disc was tried and rejected: it drew the eye away from the
indicator. Gold `#E8AE63`, hot `#FFF0CB`, dust
`#8C643F`, ember `#B4501E` are dedicated decorative tokens. They carry no provider, quota, status or active-session meaning.
The HUD surface keeps the selected theme and its existing surface primitive.

**Light surfaces.** The scene was drawn for a dark surface: glass wall, reflections, white debris,
lens and the plasma's white core are white or cream at low opacity and vanished on a light
surface — the track of an unused quota disappeared entirely, and the white core over the darker
light-theme accents read as a hollow tube. On a light surface (decided by the surface luminance,
like the account accents — 26 presets) light becomes **ink**, same geometry: wall, reflections and
white debris use the theme's `onSurface` (`--gargantua-glass-ink`; wall 10%, reflections at 55%
of their dark opacity), the lens runs ember → gold → dust (`--gargantua-lens`, `--gargantua-lens-far`), the disc front runs ember 45% → gold
85% → dust 90% (back at 65% of that) with ember filaments, and the plasma core lightens only 22% towards white (60% on
dark). The event horizon stays black in every theme. Compose: `GargantuaScene`. No star field, image,
new window backdrop or per-provider palette: the scene is confined to the circular indicator.

**Provider identity.** Reuse `AppProviderMark` (in relief, see its contract) inside the scene, through
the ring's centre slot (`centerContent` in Compose): above the horizon, below the front half of the
disc (AL1, #517). Before #517 the mark sat on top of everything and the scene read flat. Its orientation
stays fixed.
Keep the account's chosen accent and emoji. On the scene's permanently dark core, use the dark
account-accent variant so the mark remains legible even when the surrounding app uses a light
theme. An unspecified colour uses a light mark. All eleven supported APIs use the same scene;
the existing provider-mark mapping handles the vendor. No vendor-name branching in the renderer.

**Motion.** Only `AppMotionPolicy.continuous && !AppMotionPolicy.reduced` enables continuous
movement. Defaults and captures are static, with the entire scene, identity and values still
visible. Reduced motion also suppresses finite entrances and refresh completion pulses. The
base decorative orbit is 14000ms, the attention breath 3200ms, the active comet 2600ms, and the
disc accelerates to 4000ms while refreshing, the plasma pulses cross each arc in 2800ms. The
debris ring of a quota without a forecast closes its loop in 128000ms (`--dur-gargantua-debris`):
8 whole laps of 16s on the centre line, 6–10 by radius, so it never jumps; with continuous motion
off it is the frozen frame. Only decorative filaments, the plasma pulses, the debris ring and the
active comet move; quota arcs keep their length and
anchor and the provider mark never spins. Refresh completion may use the
existing finite provider-mark pulse. Finite quota interpolation never overshoots the real value.

**Refresh (R1, gravitational waves).** While an account is being fetched, three thin staggered
waves leave the ring every 1300ms (`--dur-gargantua-ripple`) and the disc speeds up to 4000ms;
continuous, so only with `continuous && !reduced`. When the fetch ends (also a failed one) the
plasma slides from the old value to the new one and one stronger wave plays once
(`--dur-gargantua-refresh-wave`, 800ms); finite, so only Reduced motion removes it. The ring is no
longer pressed and the mark no longer spins or pulses.

**New data (D5, event horizon).** When a strip line ("7d 56%" → "7d 61%") or the state word changes,
only the characters that changed roll like an odometer: the old one rises and disappears, the new one
comes from below, and the base of each flashes a thin hot rim (`--dur-gargantua-roll` 480ms,
`--dur-gargantua-roll-stagger` 50ms, standard curve, never an overshoot). The label ("7d ") never
rolls; the rest is compared from the right. Drawing only, over the new value's text — the HUD
geometry is unchanged. Not on first composition, not with Reduced motion.

**Birth and collapse.** When an API is enabled, and when the app starts or the HUD opens, each
indicator is born (S1, shockwave, `--dur-gargantua-birth` 1100ms, 140ms cascade between accounts):
a point of light flashes, two shockwaves travel out to about 3dp past the ring, the horizon opens
from the centre, the plasma fills up to the value (never past it), then the mark and the text fade
in. When an API is disabled the indicator collapses (C2, `--dur-gargantua-collapse` 850ms): the
text leaves first, the plasma retracts, the ring shrinks to a point and ends in a small flash. The
item keeps its slot until the collapse ends; then, over `--dur-gargantua-departure-settle` (450ms,
K1), the slot closes, the notch is drawn retracting inside the unchanged window and, if the strip
changes density, the remaining accounts cross-fade from compact to full. The window resizes once, at
the end. Both are
finite transitions: Reduced motion makes them an instant cut. Chosen from HTML prototypes (3 births,
4 collapses) by the user.

**Balloon (B3, relativistic jet).** The HUD balloon of an account and of the gear opens with a thin
beam — white at the ring centre, hot in the middle, gold fading at the tip, 1.6dp with a wide faint
halo and an 8dp flash at the origin — that crosses the balloon; the balloon unfolds along the edge
from the beam line (`--dur-gargantua-jet-open` 520ms). Closing folds it back and retracts the beam
(`--dur-gargantua-jet-close` 240ms). Moving to another ring or to the gear replays the opening from
the new ring. Data never animates: the bars keep their length, only the clip
grows. Chosen from 5 HTML prototypes by the user.

**Accessibility.** The mark and decorative scene are hidden from accessibility. One indicator
description identifies the account, windows, values, state and refresh action; active-session
meaning stays in words in that description or balloon. Disabling motion never hides information.

## Luas de agente (AZ1, #714)

- Anel de 64 dp: órbita 38, lua 3, halo 4,6 com traço 1 em `gold` a 50%; "+N" no canto superior direito da caixa, fora da órbita. Escala tamanho / 64 (`agentMoonGeometry`).
- Raio zero de halo = sem halo (glifo minimizado).
- Minimizada (AZ1-m4): órbita = raio do glifo + raio da lua + 2 dp (19,5 dp para glifo de 22 dp), lua 6,5 dp, contagem mono 600 em 10 sp; lua `dust` no claro e `hot` no escuro (`minimizedAgentMoonSpec`, `minimizedAgentMoonColor`).
- Contagem sobre a lua: `core` no escuro, `surface` no claro (`agentCountTextColor`); "+N" em `onSurface`.

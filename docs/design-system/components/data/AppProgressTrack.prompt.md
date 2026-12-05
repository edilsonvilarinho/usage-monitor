Quota consumption bar. Never the only carrier of the level — the percentage and the status word are always beside it.

```jsx
<AppProgressTrack percent={68} level="warn" label="Sessão 5h" />
```

**Pace marker** (`marker`, issue #327). Optional 2dp line across the full 4dp track, at the share of
the quota window already elapsed — where the fill would sit if the quota were used at a constant pace
until the reset. Fill past the marker means ahead of pace. It is painted over the fill, never animated
(it is the clock), and it is omitted when the source does not report the window start or has no reset
(prepaid balance). The marker is position only: the row states it in text through the quota tooltip
("Janela decorrida: 42%") and the track's accessible state description. Its colour is per segment: the more contrasting (≥ 3:1) of
foreground and background against what lies beneath it, so `background` over the fill and `foreground` over the track (#708).

```jsx
<AppProgressTrack percent={68} level="warn" marker={42} label="Sessão 5h" />
```

`info` is for a balance/credit line (Anthropic usage credits), which is measured in currency, not in reset ratio.

**Motion.** Width follows the `GENTLE` spring (critically damped, no rebound past the value) and
the level color crossfades in 180ms, so a collection that moves a quota from 41% to 68% slides
instead of jumping. Both are finite; with "Reduzir animações" the bar swaps in one frame.

**Marca de ritmo seguro (#610, D2; sem uso desde a #733, que tirou o comparador do card da Análise).** O mesmo `marker` pode marcar o ritmo seguro numa barra de ritmo, com a
escala comum do comparador (teto 1-2-3-5 × 10^k do maior ritmo). Nesse uso a posição é o valor do seguro, não o
relógio da janela; o texto ao lado ("seguro 25 %/h") diz qual dos dois é. Sem ritmo seguro, sem marca.

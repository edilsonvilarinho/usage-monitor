# Vídeo de release sem trilha sonora — issue #725

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-05, branch `chore/issue-725-release-video-no-music`,
commits com a identidade `claude <claude@anthropic.com>`. Skill `usage-monitor-release-video`.

## Objetivo

Pedido do dono depois do vídeo da v42.4.2 (#717): o vídeo de release deixa de ter trilha sonora. O áudio passa a ser só
a voz, ainda normalizada a −14 LUFS.

## Fatos confirmados (2026-12-05, `21ce424e`)

- `make-video.mjs:163-168` gera a trilha por `renderMusic` (`music.mjs` → `audio.py` da social-video) e a mistura com as
  falas em `releaseMixArgs`/`measureRelease` (`mix.mjs`), com o `loudnorm` linear em duas passadas
  (`grep -n music make-video.mjs mix.mjs`).
- `SKILL.md:25` (linha "Trilha"), `:70`, `:145` e `:150` citam a trilha.
- O tour 16:9 (`make-tour.mjs`, `soundtrack.py`) é outro alvo e tem trilha própria.

## Decisões

- Só o vídeo de release perde a trilha. O tour e a skill `usage-monitor-social-video` não mudam.
- `music.mjs` e o teste dele saem da skill. A mixagem fica só com as falas, mantendo as duas passadas lineares
  (−14 LUFS, TP −1,5 dBTP).

## Atividades

| ID | Atividade | Camada |
|---|---|---|
| A01 | Plano | docs |
| A02 | Render sem trilha: `make-video.mjs` e `mix.mjs` só com a voz; `music.mjs` e o teste dele removidos | skill |
| A03 | `SKILL.md` sem a trilha no vídeo de release | skill |

## Ponto de situação

| ID | Comando | Resultado |
|---|---|---|
| A01 | `gh issue create` | #725 |
| A02 | vermelho: `node --test …/scripts/test/mix.test.mjs` | `actual: [ '/tmp/silent.mp4', '/tmp/a.wav', undefined ], expected: [ '/tmp/silent.mp4', '/tmp/a.wav' ]`; verde: skill 125/125; `grep -in music make-video.mjs mix.mjs` vazio; mixagem real com 2 falas sintéticas: −13,5 LUFS, pico −8,0 dBFS, faixas video+audio |
| A03 | `grep -n -i "trilha\|music" SKILL.md` | linha "Sem trilha" no vídeo de release; seções do tour (trilha própria) intactas (sem teste: texto) |

## Problemas em aberto e riscos

- Pronúncia em PT na v42.4.2: o dono relatou palavras faladas errado. A causa ainda não foi diagnosticada, e o tema fica
  fora desta issue.

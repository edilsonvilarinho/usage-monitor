# Vídeo de lançamento v42.4.1: múltiplos agentes — issue #717

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-04, branch `docs/issue-717-release-video-agents`,
commits com a identidade `claude <claude@anthropic.com>`. Skill `usage-monitor-release-video` (padrão #633).

## Objetivo

Vídeo vertical PT/EN da v42.4.1 com destaque para os subagentes (#710/#714): como aparecem na barra HUD, numa conta
minimizada no buraco negro, na HUD flutuante, na janela de sessões CLI e no modo terminal. Pedido do dono: detalhado e
com o app executando o cenário (captura de referência: balão "Sessões CLI · 1 agente em paralelo" e lua no anel).

## Fatos confirmados (2026-12-04, `ff0ceb0f`)

- `v42.4.1` é a última estável e `main` = `v42.4.1` (`git log v42.4.1..main` vazio).
- `collect-changes.mjs v42.4.1`: #704 (clique atravessa a HUD vazia no Linux), #706 (limite de requisições por IP e
  correções de segurança no servidor), #708 (contraste da marca de ritmo), #709 (troca de chave descarta a leitura
  retida), #710 (subagentes: CLI, HUD, terminal, time), #714 (ordenação e paginação da tabela, luas do AZ1, balão,
  pulso de 10 s e vigia de arquivos).
- Nenhuma cena de screenshot tem subagentes (`grep runningAgents|SubagentSummary` em `screenshots/`: vazio).
- Superfícies e tipos (varredura `explorer`):
  - Lua no anel: `AppGargantuaRing.kt:55` (`agentCount`), chamado em `HudRingStrip.kt:389` com
    `account.runningAgents.size`; `HudAccount.runningAgents` em `HudModel.kt:115`.
  - Conta minimizada: `HudBlackHoleOrbitGlyphs.kt:102` (lua com número, rótulo "N agentes" em `:165`, `:218`).
  - Balão: `HudBalloonAgents.kt:46` (`HudBalloonSessionBox`), `HudRunningAgents.kt:27` (`hudRunningAgentLines`, máx. 3).
  - Flutuante: Boolean `floating` (`HudWindow.kt:200`), composable `HudFloatingHud.kt:74`; demo existente
    `recordHudFloating` (`VideoHudDemos.kt:73`).
  - Janela CLI: árvore `CliSubagentRows.kt:36`, célula AG `CliSessionRow.kt:211`, detalhe
    `CliSessionAgentsSection.kt:52` (tabela `:128`, paginador `:178`), ordenação `CliSubagentSort.kt`.
    Estado `CliSessionsUiState.kt:136` (`subagentsBySession`), entidade `CliSubagents.kt:24` (`SubagentSummary`).
    Precedente de gravação da janela: `HelpMediaGenerator.kt:160` (`recordCliSessions`).
  - TUI: `TuiSessionsView.kt:14` (árvore `agents()` `:235`), `TuiSessionsModel.kt:50` (`TuiSubagent`); quadros do
    terminal por `TerminalFrameRenderer` (`TerminalMediaGenerator.kt`).

## Decisões

- Cinco demos novas, ids `video-hud-agents`, `video-hud-agents-minimized`, `video-hud-agents-floating`,
  `video-cli-subagents`, `video-tui-subagents`; nenhum valor novo em `HelpTopic`. Código de produção não muda.
- Dados sintéticos verossímeis e iguais entre as demos: conta Anthropic "Padrão" com 3 subagentes (descrições curtas,
  tipos `explorer`, `backend-dev`, `test-runner`), segunda conta sem agentes.
- Aprovação do dono pela prévia do próprio renderizador, sem protótipo HTML paralelo.
- Dono, 2026-12-04, ao comparar com a skill `usage-monitor-social-video` (#540/#684/#686), por `AskUserQuestion`:
  voz `george` em PT e EN (mantém #633); buraco negro grande **só na abertura**, depois no canto e animando sempre, sem
  a espiral entre cenas (regra do #686); trilha "Pulso de sonda" do `audio.py` em −14 LUFS, sem som de transição nem
  de abertura (#684), no lugar do drone de 55/82 Hz em −16 LUFS; prévia **sem API** (duração estimada, folha de
  contato e prévia jogável) e parada para o ok do dono antes de gastar voz.
- Dono, 2026-12-04, ao ver a prévia ("as animações estão travadas"): demos de vídeo gravadas **sempre a 60 fps**, regra
  registrada na skill. Medido antes: `frames.json` das 5 demos com quadros de 100 ms (10 fps) e cada `hold` como um
  único quadro de 900–3000 ms, que congela órbita e disco (`SceneRecorder.FRAME_MILLIS = 100`, `hold` = 3 quadros + 1 longo).
  A ajuda em GIF (`HelpMediaFormat.GIF`) não muda.

## Briefing das demos

Comum: ritmo `VideoDemoPace` (cursor nunca teleporta), `AppMotionPolicy.Live`, escala 4×, HUD com fundo transparente
como `recordHudFloating`; PT e EN pelos rótulos do app; registro em `VideoDemos.kt`; cada demo em arquivo próprio
(teto 800 linhas). Cada passo fica parado ≥ `STEP_HOLD` para a narração.

1. `video-hud-agents` (barra HUD): anel da conta sem lua; as luas surgem uma a uma (1 → 3) com passos parados; cursor
   vai à conta e abre o balão com a caixa "Sessões CLI" listando os agentes em execução; por fim um agente termina e o
   anel e o balão voltam a 2.
2. `video-hud-agents-minimized`: a conta com agentes é minimizada e voa para o buraco negro; o glifo minimizado mostra
   a lua com o número; o cursor passa no buraco e a lista mostra "N agentes"; clique abre o balão da conta com a caixa
   de agentes.
3. `video-hud-agents-floating`: HUD flutuante em repouso (buraco negro); o cursor aponta, a coluna abre com as luas no
   anel; o cursor vai à conta e abre o balão com os agentes.
4. `video-cli-subagents` (janela de sessões CLI): lista com a coluna AG; a sessão se expande na árvore de subagentes;
   abre o detalhe com a tabela de agentes; clique no cabeçalho de uma coluna ordena; troca o tamanho da página.
5. `video-tui-subagents` (modo terminal): aba de sessões do `TuiScreen` com a árvore de agentes da sessão, quadros PNG no
   formato das demos (`frames.json`), navegação por tecla pelo `TuiReducer`.

## Briefing da skill (A05)

Pasta: `.claude/skills/usage-monitor-release-video/`. Referência: `.claude/skills/usage-monitor-social-video/`
(`references/visual-explica.md`, seção do buraco negro e "Recusas do dono"; `scripts/audio.py`; `scripts/render.mjs`,
mixagem; `scripts/make.mjs`, `preview` com `estimateDuration`).

1. Transição: o Gargantua é grande só na cena `title`; ao sair dela desliza uma vez para o canto superior direito e ali
   fica, pequeno e animando, até o fim, sem cobrir painel de captura, título nem legenda; nunca cresce de novo (nem no
   `closing`). A troca de cena deixa de usar a espiral; o respiro de 1,8 s vira uma troca sem buraco negro.
2. Trilha: o drone sai; a música é a do `audio.py` da social-video (reaproveitada, não copiada); **nenhum som de
   transição nem de abertura** (pedido do dono, como no #684: sem `<v>-sfx.wav` na mixagem, teste cobra); mixagem e
   alvo de −14 LUFS com pico < −1 dBTP como no `render.mjs` dela, voz por cima.
3. Prévia sem API: `make-video.mjs vX.Y.Z --preview --estimate` não chama o OpenRouter nem exige a chave; durações
   estimadas por caracteres (~13,5/s, medida do #633), `preview.html` jogável e folha de contato `sheet.jpg` dos quadros.
4. `SKILL.md`: tabela de regras e passo a passo atualizados (prévia estimada → ok do dono → voz → render).

## Briefing de 60 fps (A08, A09)

**A08 — gravador (`src/desktopTest/.../screenshots/`).** Só no formato `FRAMES` (vídeo); o GIF da ajuda segue igual.
1. Cadência de 60 fps: o relógio da cena avança 1/60 s exato por quadro; o `delayMillis` de cada quadro é a diferença
   dos milissegundos arredondados acumulados (17, 17, 16…), para a soma bater com o tempo real da demo.
2. `hold` grava quadros contínuos de 1/60 s pela duração inteira (a animação segue viva), e cada `hold` registra o
   instante de início como passo: `steps.json` = `[{"atMillis": n}]` ao lado do `frames.json` (substitui "quadro longo ≥ 0,8 s").
3. Quadros não ficam na memória: cada PNG vai para o disco quando é gerado, com codificação em paralelo numa fila
   limitada (memória máxima independente da duração). Nomes `%04d.png`; `frames.json` mantém `[{file, delayMillis}]`.
4. `recorder.frames` em memória continua para quem o usa (testes de primeiro quadro, GIF).

**A09 — renderizador (`.claude/skills/usage-monitor-release-video/`).** `video.html` deixa de criar um `<img>` por quadro
no setup: mantém só o quadro da vez e alguns adiante; `renderFrame(t)` espera a imagem decodificar antes de devolver
(o `page.evaluate` do `render.mjs` aguarda a promessa); `frames.mjs` e o `%03d` da skill passam a `%04d`.

**A11 — gravação em paralelo (pedido do dono, 2026-12-04).** Medido: com 12 escritores de PNG a demo das luas levou
544 s contra 562 s com 2 — o gargalo é o render da cena, sequencial, 1 thread de 16; 8 demos em JVMs paralelas levaram
1968 s contra ~2 h em série. Script `scripts/record-demos.mjs --lang pt,en --topic <ids>`: compila uma vez pelo Gradle
(tarefa nova `videoMediaClasspath`, que grava o java da toolchain e o classpath de `generateVideoMedia` num arquivo em
`build/video-media/`), lança uma JVM `HelpMediaGeneratorKt <saída> --frames --language=<l> --topic=<id>` por demo e
idioma, com no máximo `floor(núcleos / 2)` simultâneas, e imprime o tempo e o código de saída de cada uma; falha de
qualquer uma sai ≠ 0. `SKILL.md`, passo 3, passa a mandar gravar por ele.

## Atividades

| ID | Atividade | Camada |
|---|---|---|
| A01 | Plano | docs |
| A02 | Demos HUD com agentes (1–3) | desktopTest |
| A03 | Demos da janela de sessões CLI (4) e do modo terminal (5), no mesmo commit (registro compartilhado) | desktopTest |
| A04 | Conserto da lista do buraco negro, achado na gravação: issue #718, PR #719 | desktopMain |
| A05 | Skill de release: abertura do #686, trilha de sonda −14 LUFS, prévia sem API | skill |
| A06 | Roteiro, `social.json`, prévia aprovada | docs |
| A07 | Voz, render PT/EN e `roteiro.md` | docs |
| A08 | Gravador das demos de vídeo a 60 fps, contínuo, em fluxo para o disco | desktopTest |
| A09 | Renderizador com carga sob demanda dos quadros | skill |
| A10 | Regra "60 fps sempre" na skill e regravação das 5 demos | skill |
| A11 | Gravação das demos em JVMs paralelas (`record-demos.mjs`) e registro na skill | skill |

## Ponto de situação

| ID | Comando | Resultado |
|---|---|---|
| A01 | `gh issue create` (#717); `collect-changes.mjs v42.4.1` | 6 issues (#704, #706, #708, #709, #710, #714) |
| A02 | vermelho: `desktopTest --tests "*VideoDemos*"` | 4 falhas de asserção ("video-hud-agents: a demo tem de estar no registro de vídeo"); verde: `--tests "*VideoDemos*" --tests "*ArchitectureRulesTest*"` 85 testes, 0 falhas (test-runner); `generateVideoMedia pt`: video-hud-agents 21,2 s (luas 1→2→3, balão 3→2), video-hud-agents-minimized 24,6 s (lista com a conta após #718, balão com 2 agentes), video-hud-agents-floating 20,3 s (repouso → coluna → anel → balão inteiro), conferidos por quadro |
| A03 | vermelho: `desktopTest --tests "*VideoDemos*"` | "o registro de video lista as demos de hud" e "a demo da aba de sessoes do modo terminal grava frames json e pngs" falham na asserção; verde: 86 testes, 0 falhas (test-runner); `generateVideoMedia pt`: video-cli-subagents 29,1 s (árvore com 12 agentes, detalhe, Tokens ↓, 50 por página → 12 linhas), video-tui-subagents 10,5 s; alvos de clique medidos nos quadros a 4× (a passada de semântica errava 19–50 dp) |
| A04 | `git log -L` de `hudBlackHoleBalloonBodyHeight`; PR #719 | lista sem padding desde `6d1285cd`; merge `7458405`, CI verde |
| A05 | vermelho: `node --test …/scripts/test/*.test.mjs` com hole/mix/estimate/music novos | falhas de asserção (`expected /function holdSize\(|corner/`); verde: 116/116; `SKILL.md` sem "espiral" (grep vazio) |
| A05 (correção) | `make-video.mjs v42.4.2 --preview --estimate` sem chave | antes: ENOENT em `build/release-video/v42.4.2/timeline.json` e `-pattern_type glob` recusado pelo ffmpeg do Windows; depois: 141,6 s, `sheet.jpg` com 8 quadros (sem teste: execução real) |
| A08 | vermelho: `desktopTest --tests "*SceneRecorder*"` | `SceneRecorderCadenceTest.kt:28` `expected [17, 16, 17, 17, 16, 17]` e asserções de hold/steps/fluxo; `holdFrameAt` em `:125`, `:146`, `:170`; falha de escrita `:190` (fixture com diretório vazio não falhava: `ImageIO` o sobrescreve; corrigido para diretório não vazio); verde: `desktopTest --tests "*VideoDemos*" --tests "*SceneRecorder*" --tests "*FrameSequence*" --tests "*HelpMedia*" --tests "*ArchitectureRulesTest*"` 117 testes, 0 falhas (test-runner) |
| A09 | vermelho: `node --test …/scripts/test/*.test.mjs` | "após setup: 1000 <img> para 1000 quadros (máximo 4)", "renderFrame(t) devolve promessa (then)", "capture espera page.evaluate(renderFrame) com await", "make-video.mjs ainda tem %03d", "o <img> visível (quadro 312) está vazio: ainda não carregou"; verde: 121/121 (test-runner) |
| A10 | `generateVideoMedia` (video-hud-agents pt) e JVMs paralelas para as outras 9 | 10 demos a 60 fps, `max delay` 17 ms em todas; luas 1188 quadros/19,8 s, minimizada 1392/23,2 s, flutuante 1146/19,1 s, CLI 1650/27,5 s; quadros 30→31 PSNR 51 dB e 30→90 37,8 dB (animação viva na pausa); 12 escritores de PNG: 544 s contra 562 s com 2 (gargalo é o render; revertido); `SKILL.md` com a regra (sem teste: texto) |
| A11 | vermelho: `node --test …/scripts/test/*.test.mjs` | `actual: [], expected: [ { lang: 'pt', topic: 'video-a' }…]`, `actual: 0, expected: 8` (concorrência), `actual: 0, expected: 2` (pico); verde: 127/127; real: `record-demos.mjs --lang pt --topic video-tui-subagents` → `exit 0 em 2.2 s`; 8 JVMs paralelas: 1968 s contra ~2 h em série |
| A05 (trilha) | render real `make-video.mjs v42.4.2` | antes: `audio.py` sai com "harmonia nao muda entre os beats 5 e 6" (8 cenas: E7(9) seguido do clímax E maj7(9), mesmas classes de altura); vermelho: `music.test.mjs` `actual: [], expected: [ 4 ]`; verde: `node --test` 130/130; `renderMusic` com a linha do tempo real: 135,91 s, 8 beats |
| A06 | `make-video.mjs v42.4.2 --preview --estimate` e MP4 mudo do renderizador real; `checkSocial` | 136,0 s estimados, 8 cenas; MP4 mudo PT 1080×1920 60 fps em 892 s, 300/300 quadros distintos em 5 s; `checkSocial` sem erros; aprovado pelo dono em 2026-12-04 |
| A07 | `make-video.mjs v42.4.2` com a chave por variável; `ffprobe`; `ebur128` | voz real recusou 2 falas EN (15,5/s e 15,1/s), pontuadas; 135,9 s PT/EN, h264 1080×1920 60/1 + aac 48 kHz, −14,9 LUFS, pico −1,4/−1,5 dBFS; render em 1 756 s; nenhum `sk-or-` nas saídas; arquivo da chave apagado |

## Problemas em aberto e riscos

- `record-demos.mjs` passa o classpath na linha de comando (~17,5 mil caracteres, limite do Windows 32.767): se crescer, trocar por `@argfile`.
- Duração: 5 demos + abertura, "E mais" e fechamento contra o teto de 150 s; se passar, a TUI vira item do "E mais".

# Vídeo de lançamento v42.4.2 — roteiro (#717)

**Fonte:** `v42.4.0..v42.4.1` (`collect-changes.mjs v42.4.1`; a tag v42.4.2 ainda não existe) mais o #718. Cenas: #710
(luas dos subagentes no notch, na HUD flutuante e na TUI) e #714 (luas quase em tempo real, conta minimizada no buraco
negro, árvore e detalhe na janela de sessões CLI). "E mais": #714, #710 (presença do time), #706, #708, #704, #709 e a
correção #718 (lista do buraco negro).

**Parâmetros medidos (2026-12-04):** 135,9 s nos dois idiomas; 1080×1920, 60 fps, h264 + aac (`ffprobe`); −14,9 LUFS
integrado e pico −1,4 dBFS (PT) / −1,5 dBFS (EN) (`ebur128`); trilha "Pulso de sonda" do `audio.py` com clímax na cena
`cli`, sem som de transição nem de abertura; render dos dois idiomas em 1 756 s de parede. Voz `elevenlabs/eleven-v4`/
`george` pelo OpenRouter. Demos reais a **60 fps** (5 s da cena das luas: 300/300 quadros distintos), gravadas em JVMs
paralelas por `record-demos.mjs` (8 demos em 1 968 s).

| Cena | Tempo | Tela | EN | PT |
|---|---|---|---|---|
| title | 0.0–9.2 s | title | Usage Monitor 42.4.2. Watch your subagents at work. | Usage Monitor 42.4.2. Veja seus subagentes trabalhando. |
| agents | 9.2–30.7 s | `video-hud-agents` | 0 s: Each running subagent becomes a moon... on its account ring.<br>5 s: Three agents, three moons.<br>11.8 s: Open the account: it lists every agent in parallel.<br>14.3 s: When one finishes, its moon goes away. | 0 s: Cada subagente rodando vira uma lua no anel da conta.<br>5 s: Três agentes, três luas.<br>11.8 s: Abra a conta: ela lista os agentes em paralelo.<br>14.3 s: Quando um termina, a lua dele some. |
| minimized | 30.7–55.4 s | `video-hud-agents-minimized` | 0 s: Minimize an account that has agents running.<br>6.8 s: In the black hole, its moon shows how many are working.<br>10.9 s: Open the list. Then pick the account.<br>17.7 s: The agents are all there. | 0 s: Minimize uma conta com agentes rodando.<br>6.8 s: No buraco negro, a lua mostra quantos estão trabalhando.<br>10.9 s: Abra a lista e escolha a conta.<br>17.7 s: Os agentes estão todos lá. |
| floating | 55.4–76.0 s | `video-hud-agents-floating` | 0 s: The floating HUD rests as a black hole.<br>6.8 s: Point at it: the moons are already on the rings.<br>13.6 s: Open the account to see each agent. | 0 s: A HUD flutuante descansa como um buraco negro.<br>6.8 s: Aponte: as luas já estão nos anéis.<br>13.6 s: Abra a conta para ver cada agente. |
| cli | 76.0–105.1 s | `video-cli-subagents` | 0 s: CLI sessions now count agents per session.<br>6.8 s: Expand one to see its agent tree.<br>10.9 s: The detail lists each agent: type, time and tokens.<br>17.7 s: Sort by any column.<br>24.5 s: And choose how many per page. | 0 s: As sessões CLI agora contam os agentes de cada sessão.<br>6.8 s: Expanda uma para ver a árvore de agentes.<br>10.9 s: O detalhe lista cada agente: tipo, tempo e tokens.<br>17.7 s: Ordene por qualquer coluna.<br>24.5 s: E escolha quantos por página. |
| tui | 105.1–117.1 s | `video-tui-subagents` | 0 s: In terminal mode, the sessions tab shows the same agent tree. | 0 s: No modo terminal, a aba de sessões mostra a mesma árvore. |
| more | 117.1–126.0 s | list | Also: faster moons, agents in team presence, a clearer pace marker, and more. | E mais: luas mais rápidas, agentes na presença do time, ritmo mais visível e mais. |
| closing | 126.0–134.1 s | closing | Usage Monitor 42.4.2. Free and open source. | Usage Monitor 42.4.2. Grátis e de código aberto. |

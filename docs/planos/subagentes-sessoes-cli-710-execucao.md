# Subagentes nas sessões CLI e agentes em paralelo na HUD — issue #710

Procedência: Claude Opus 5.5 (esforço padrão), Claude Code CLI no Windows 11, 2026-12-04, branch
`feat/issue-710-subagents`, commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Em sessões do Claude Code com orquestradora e subagentes em background, o app soma tudo na sessão pai e conta só o
tempo da thread principal (42 min de subagente apareciam como 8 min). Mostrar cada subagente (lista, detalhe, time e
terminal) e quantos agentes executam em paralelo por conta, no anel da HUD e no balão. Só conta Anthropic.

## Fatos confirmados (2026-12-04, `0fcf8020`)

- `LocalCliSessionIndexSql.kt:74-80`: `cli_turns` tem `is_sidechain`, **não** tem `agent_id`; `INDEX_SCHEMA_VERSION = 4`
  (`:110`); colunas novas entram por `addColumnIfMissing` (`LocalCliSessionIndexSchema.kt:30-47`).
- `ClaudeTranscriptDto.kt:20-27`: a linha parseia `sessionId`, `timestamp`, `isSidechain`; `agentId` não é lido em
  `src/` nem em `server/` (grep vazio).
- `LocalCliSessionTranscripts.kt:18`: `walkTopDown` já indexa `subagents/agent-*.jsonl`; `mainTranscriptOf` (`:33-42`)
  atribui ao pai. O `.meta.json` não é lido.
- Transcripts locais (`find ~/.claude/projects -name "agent-*.meta.json"`): 957 arquivos, todos `"spawnDepth":1`,
  nenhuma pasta `subagents` aninhada. Meta antigo sem `model` nem `finished` (ex.: `{"agentType":"Explore",
  "description":…,"toolUseId":…,"spawnDepth":1}`): todo campo do meta é opcional. Linha de subagente traz
  `"agentId":"a2cf07a2e6aab2b3b"` e `"isSidechain":true`.
- Ciclo de vida do meta (comentário da issue, medido em 2026-12-04): `finished` nasce ausente e só vira `true` no fim;
  ausente = executando **ou** interrompido; interrupção deixa `user` com `[Request interrupted by user for tool use]`.
- Tempo ativo: `ComputeCliSessionAnalyticsUseCase.kt:31,66` usa só `mainTurns`; `activeTimeMillisOf`
  (`CliSessionModels.kt:235`); janela de atividade `ACTIVE_SESSION_WINDOW_MILLIS = 5 min` (`SessionPulse.kt:12`).
- HUD: `AppGargantuaRing.kt:46` (cometa de execução em `:68`, tom `INFO` em `:103`); sinais da sessão em
  `HudSessionSignals.kt:35-67`, `HudModel.kt:406-414`.
- Terminal: `TuiSessionsView.kt:14-33`. Time: `TeamDto.kt:23-57` (turno já leva `isSidechain`), servidor
  `server/src/http/dto.ts:29-63`, `server/src/db/schema.ts:35-50`.

## Decisões

- **Direção visual escolhida pelo dono (2026-12-04):** AY1 · Árvore de agentes (subagente como linha filha da sessão,
  coluna "Agentes", tempo "principal + agentes") e AZ1 · Luas em órbita (um ponto por agente executando, por fora do
  anel; acima de 5 vira "+N"). Protótipos em `docs/planos/issue-710-visual/` (`ay1.html`, `az.html`).
- **Estado do subagente é função pura** do domain: `concluído` se `finished == true`; `parado` se a última linha é
  interrupção **ou** sem escrita há mais de `ACTIVE_SESSION_WINDOW_MILLIS`; senão `executando`. `concluído` não
  distingue sucesso de falha (medido); o rótulo não afirma sucesso.
- **`agent_id` entra em `cli_turns`** com `INDEX_SCHEMA_VERSION` 5, que força a reindexação: coluna nova precisa de
  quem a preencha nos arquivos que não mudam mais.
- `activeTimeMillisOf` e o contrato do time **não mudam**: o tempo de agentes é campo novo ao lado.
- Custo por agente pela `ModelPricingTable`, nunca rateado. `spawnDepth > 1` fica fora: não há caso medido.

## Atividades

| Id | Atividade | Onde |
|---|---|---|
| A01 | Plano e protótipos escolhidos | `docs/planos/` |
| A02 | Índice: `agentId` parseado e gravado em `cli_turns.agent_id`, versão 5 | data (desktopMain) |
| A03 | Leitura do `.meta.json` (descrição, tipo, modelo, `finished`) e do sinal de interrupção/última escrita | data |
| A04 | Domain: resumo por subagente (turnos, tokens, custo, contexto máx., tempo ativo, início/fim, estado) e contagem de executando por sessão e por conta | domain |
| A05 | Lista de Sessões CLI em árvore e detalhe com a tabela de agentes (AY1), aviso de risco; protótipo e design system | presentation |
| A06 | HUD: luas em órbita no anel (AZ1) e lista de agentes executando no balão; `hud-notch.md`, skill de opções | presentation |
| A07 | Modo terminal: coluna `AG` e linhas filhas na aba Sessões | presentation/terminal |
| A08 | Time: resumo de agentes no ingest (campo novo, sem gate), coluna "Agentes agora" | cliente + `server/` |

## Ponto de situação

Cada linha é escrita no commit da atividade que descreve, com o comando executado e o resultado.

| Atividade | Alteração | Comando e resultado |
|---|---|---|
| A01 | Plano e cópia dos protótipos AY1/AZ1 | sem harness de teste; protótipos abertos no Chrome headless a 1400 px (`chrome --headless=new --screenshot`), console sem erro |
| A02 | `agentId` no DTO, `cli_turns.agent_id` (insert com `COALESCE` no conflito), `INDEX_SCHEMA_VERSION` 5 relendo os arquivos (`current < 5` reseta `cli_session_files`) | vermelho: `LocalCliSessionDataSourceTest:385` `expected:<agent-abc> but was:<null>`; vermelho da migração: `expected:<agent-abc> but was:<null>` (índice na versão 4); verde: `gradlew.bat desktopTest --tests "com.usagemonitor.data.LocalCliSessionDataSourceTest" --tests "*ArchitectureRulesTest*"` 147 testes, 0 falhas |
| A03 | `LocalSubagentMetadataSource` (desktopMain): `<raiz>/<slug>/<sessionId>/subagents/`, meta com campos opcionais (até 64 KB; ausente/inválido = `null`), mtime e interrupção na última linha (últimos 64 KB); `sessionId` com separador ou `..` = mapa vazio. Formato da interrupção conferido num transcript real (`{"type":"text","text":"[Request interrupted by user for tool use]"}`) | vermelho: 6 de 8 em `assertNotNull(entry)` (`LocalSubagentMetadataSourceTest.kt:42`); verde: `gradlew.bat desktopTest --tests "com.usagemonitor.data.LocalSubagentMetadataSourceTest" --tests "*ArchitectureRulesTest*"` 8 + 77 testes, 0 falhas |
| A05a | `CliSessionSummary.subagentCount`/`agentsActiveTimeMillis` pela consulta `SELECT_SESSION_SUBAGENT_TOTALS_SQL` (mesma janela e mesma regra de gap da principal, particionada por `agent_id`), paridade com `cliSessionSubagentsOf` testada | vermelho: `expected:<2> but was:<0>`; verde: `gradlew.bat desktopTest --tests "com.usagemonitor.data.LocalCliSessionDataSourceTest" --tests "*ArchitectureRulesTest*"` 148 testes, 0 falhas |
| A05b | `GetCliSessionSubagentsUseCase` (turnos do detalhe + `SubagentMetadataSource` + relógio → `cliSessionSubagentsOf`; falha do índice ou do meta propaga); `AppGraph`: um só `cliProjectRootsProvider` para o índice e para o meta (contas extras). View model e tela ficam para A05c/A05d | vermelho com stub `CliSessionSubagents()`: `GetCliSessionSubagentsUseCaseTest.kt:26` `AssertionError` (4 de 5); verde: `gradlew.bat desktopTest --tests "*GetCliSessionSubagentsUseCaseTest*" --tests "*ArchitectureRulesTest*"` 5 + 77 testes, 0 falhas |
| A05c | View model: `expandedSessionIds`, `subagentsBySession` (expandidas + com subagente e atividade ≤ `ACTIVE_SESSION_WINDOW_MILLIS`), `toggleSessionExpanded`, `CliSessionDetailUiState.Success.subagents`; falha mantém a entrada anterior; carga em `CliSessionSubagentsLoader.kt` | vermelho: 4 de 54, `AssertionError` em `CliSessionsViewModelTest.kt:1051/1067/1086/1099`; verde: `gradlew.bat desktopTest --tests "com.usagemonitor.presentation.CliSessionsViewModelTest" --tests "*ArchitectureRulesTest*"` 54 + 77 testes, 0 falhas |
| A05d | Lista em árvore (AY1): coluna "Agentes" ("3 executando · 6"), tempo "32min + 2h56 agentes" (`formatActiveTime`), seta de expandir e linhas filhas (`CliSubagentRows.kt`, `AppDataRow` + `AppStatusIndicator` com a palavra do estado); rótulos em `CliSessionsLabels`; protótipo da lista, `presentation.md` e linhas AY/AZ no histórico da skill de opções. "Parado · sem escrita há N min" fica para a A05e (falta a última escrita no domínio) | vermelho: 3 de 61, `AssertionError` em `CliSessionsScreenTest.kt:1810/1840/1865`; verde (test-runner): `gradlew.bat desktopTest --tests "com.usagemonitor.ui.CliSessionsScreenTest" --tests "com.usagemonitor.presentation.CliSessionsViewModelTest" --tests "*ArchitectureRulesTest*"` 192 testes, 0 falhas; protótipo aberto no Chrome headless sem erro de console |
| A05e | Detalhe da sessão: seção "Agentes" (`CliSessionAgentsSection.kt`: Principal, Agentes (N), Parede, Agora; tabela com Início–fim em BRT por `formatClock`, custo com `+`, contexto máx., estado) e "Risco:" (principal > 200k pela constante de `ModelContextWindow.kt` ou todos os subagentes no mesmo Opus); `sidechainNotice` só sem subagentes; `SubagentSummary.lastWriteMillis` e "parado · sem escrita há N min" na lista e no detalhe; protótipo do detalhe | vermelho: `CliSubagentsTest` `expected:<1750000090000> but was:<1750000030000>`, tela 'parado · sem escrita há 9 min' e 'Parede' não exibidos; verde: `gradlew.bat desktopTest --tests "com.usagemonitor.domain.CliSubagentsTest" --tests "com.usagemonitor.ui.CliSessionsScreenTest" --tests "*ArchitectureRulesTest*"` 155 testes, 0 falhas; protótipo no Chrome headless sem erro de console |
| A06a | `ActiveCliActivity.runningAgents` (sessões dos últimos 5 min com subagente → só `RUNNING`, ordem início → `agentId`; sessão que falha fica de fora), `SessionPulseViewModel.runningAgents` por `UsageTargetKey` (falha mantém o anterior); ligação em `CollectorEngine.kt` | vermelho: `GetActiveCliSessionPulsesUseCaseTest` `expected:<{conta1=[a0, a1], conta2=[b1]}> but was:<{}>`; verde (test-runner): `gradlew.bat desktopTest --tests "*SessionPulse*" --tests "*GetActiveCliSessionPulsesUseCase*" --tests "*ArchitectureRulesTest*"` 122 testes, 0 falhas |
| A06b | Geometria pura das luas (`GargantuaAgentMoons.kt`: ângulos `360·i/visível + 360·fase`, até 5 + excedente; lua única com a contagem) e `AppGargantuaRing(agentCount, agentStyle)` desenhando no tom `hot`; órbita só com `continuous && !reduced && agentCount > 0`. Decisão do dono: conta minimizada usa AZ1-m4 (lua única com número, por conta; o buraco negro não soma) | vermelho: `GargantuaAgentMoonsTest` `expected:<[0.0, 120.0, 240.0]> but was:<[]>` (4 de 4); verde (test-runner): `gradlew.bat desktopTest --tests "*GargantuaAgentMoonsTest*" --tests "*Hud*" --tests "*ArchitectureRulesTest*"` 765 testes, 0 falhas |
| A06b2 | `HudAccount.runningAgents` por `buildHudAccounts(runningAgents)`, ligado `SessionPulseViewModel.runningAgents` → `Main.kt` → `HudWindow`; conta completa (`HudRingStrip`) com luas, conta em trânsito (`HudBlackHoleFlight`) com lua única e número. Glifos do buraco negro ficam para a A06b3 | vermelho: `HudModelTest.kt:73` `expected:<[agente-1, agente-2]> but was:<[]>`; verde: `gradlew.bat desktopTest --tests "com.usagemonitor.presentation.HudModelTest" --tests "*HudBlackHoleCellTest*" --tests "*ArchitectureRulesTest*"` 44 + 16 + 77 testes, 0 falhas |
| A06b3 | Conta minimizada (AZ1-m4): cada glifo em órbita do buraco negro leva a própria lua única com número (`HudBlackHoleOrbitGlyphs.kt`, `drawGargantuaAgents` interno); o anel central não soma; semântica "· N agentes em execução" | vermelho: `HudBlackHoleCellTest.kt:118` `Expected exactly '1' node … '3 agentes em execução'`; verde: `gradlew.bat desktopTest --tests "*HudBlackHoleCellTest*" --tests "*ArchitectureRulesTest*"` 18 testes, 0 falhas |
| A06c | Docs da HUD: `hud-notch.md`, `AppGargantuaRing.prompt.md`/`.d.ts` (`agentCount`, `agentStyle`), anel e balão no `prototipo-visual-opencode.html`, cópia `issue-710-visual/az-minimizada.html`, linha AZ1-m4 na skill de opções | sem harness (docs); validado pelo render no Chrome headless sem erro de console |
| A06d | Balão da conta: lista de agentes em execução (`hudRunningAgentLines`: cabeçalho, até 3 linhas, "+N"; `HudRunningAgents.kt`) desenhada no `HudBalloon.kt` com tag `hud-balloon-running-agents`; altura `hudRunningAgentsBlockHeight` somada em `hudBalloonHeight` e `hudObservedFixedHeight` | vermelho: `HudRunningAgentsTest.kt:50` `AssertionError` (6 de 8) e `HudNotchGeometryAgentsTest.kt:90` `expected:<44.0.dp> but was:<0.0.dp>`; verde: `gradlew.bat desktopTest --tests "*HudNotchGeometryAgentsTest*" --tests "*HudNotchGeometryTest*" --tests "*HudRunningAgentsTest*" --tests "*HudBlackHoleBalloonTest*" --tests "*ArchitectureRulesTest*"` 162 testes, 0 falhas (XML: 4+49+8+24+41) |
| A07 | Modo terminal, aba Sessões: coluna `AG` (4 casas e espaço, depois de DURAÇÃO; `—` sem agente e no Codex); na selecionada, linha `agentes N · tempo` logo depois do título e até 3 filhas (`├`/`╰` da tabela de glifos, `+N agentes` acima de 3) com estado escrito, tempo e tokens; `TuiStores.getCliSessionSubagents` lê só a selecionada do Claude com agentes, falha vira `null`; protótipo `prototipo-modo-cli.html` (s32) e `docs/design-system/cli/readme.md` | vermelho: `TuiSessionsViewTest.kt:164`, `:178`, `:190` `AssertionError` e `TuiSessionsReaderTest` `expected:<1> but was:<0>` (2 de 9); verde: `gradlew.bat desktopTest --tests "*TuiSessionsReaderTest*" --tests "*TuiSessionsViewTest*" --tests "*ArchitectureRulesTest*"` 9 + 14 + 41 testes, 0 falhas; protótipo conferido por `--dump-dom` (97 colunas em todas as linhas) |
| A08a | Servidor do time: `turnSchema.agentId` opcional (nulo = não medido), `team_turns.agent_id` com migração idempotente `addColumnIfMissing` (`PRAGMA table_info`, o servidor não tinha migração), `activity[].activeAgents` em `GET /v1/team` = `agent_id` distintos com turno nos últimos 5 min pelo relógio do servidor; contrato de `activity` inalterado (sessão sem intervalo e sem agente ativo não aparece); `server/README.md` | vermelho: `npx vitest run test/api/agents.test.ts` 9 de 9, `AssertionError: expected undefined to be 2`; verde: `cd server && npm test` 31 arquivos, 386 testes, 0 falhas; `npx tsc --noEmit -p .` exit 0 |
| A08b | Cliente do time: `TeamTurnUploadDto.agentId` lido de `cli_turns.agent_id` em `readPendingTurns`; `TeamSessionActivityDto.activeAgents: Int?` até a sessão do domínio (sem nenhum `activeAgents` na resposta = `null`, não medido; com o campo, sessão fora do mapa = 0) e `totalActiveAgents` do membro | vermelho: `TeamUsageMapperTest.kt:632` e `:606` `AssertionError` (mapper sem `agentId`/`activeAgents`); `LocalTeamSyncStateDataSourceTest.kt:130` `expected:<[agent-1, null]> but was:<[null, null]>`; verde (test-runner): `gradlew.bat desktopTest --tests "*TeamUsageMapperTest*" --tests "*TeamSyncServiceTest*" --tests "*TeamUsageBreakdownTest*" --tests "*LocalTeamSyncStateDataSourceTest*" --tests "*ArchitectureRulesTest*"` 168 testes, 0 falhas |
| A08c | Presença do time: "N agentes ativos (5 min)" (singular "1 agente ativo", PT/EN por `localized`) na linha do integrante só com `totalActiveAgents` > 0; `null` e 0 sem linha; protótipo (#presenca), `Presence.jsx` e `docs/team-integration.md` | vermelho: `TeamPresenceLabelsTest` `expected:<1 agente ativo (5 min)> but was:<>` e `TeamPresenceScreenTest` `Expected exactly '1' node … contains '3 agentes ativos (5 min)'`; verde: `gradlew.bat desktopTest --tests "*TeamPresenceScreenTest*" --tests "*TeamPresenceLabelsTest*" --tests "*ArchitectureRulesTest*"` 35 + 5 + 41 testes, 0 falhas; caso null/0 é guarda de regressão (já sem linha antes) |
| Validação local | Suíte inteira, cobertura do diff Kotlin e servidor antes do PR | `gradlew.bat allTests koverXmlReport -Pcoverage` 4997 testes, 0 falhas, 1 ignorado; `node tools/ci/diff-coverage.mjs --base origin/main --kover build/reports/kover/report.xml` 687/744 = 92,3%; `cd server && npm run test:coverage` 386 testes, linhas 95,98%; diff do servidor 20/22 = 90,9% (descobertas `teamRepository.ts:541,546`: ordenação entre máquinas diferentes e retorno de chaves iguais, que a regra de sessão única por chave não produz nos testes). Sem teste de tela: o bloco desenhado do balão (`HudBalloon.kt:671-689`); altura e linhas cobertas por `HudNotchGeometryAgentsTest` e `HudRunningAgentsTest` |
| A04 | Domain `CliSubagents.kt`: `subagentStateOf` (concluído > interrompido/sem escrita além de 5 min > executando), `cliSessionSubagentsOf` (turnos, tokens, custo com `unpricedTurnCount`, contexto máx. = maior `cacheReadTokens`, tempo ativo, início/fim, ordem início → `agentId`), parede = 1º ao último turno da sessão inteira; porta `SubagentMetadataSource` | vermelho: `CliSubagentsTest.kt:90` `expected:<FINISHED> but was:<RUNNING>` (12 de 13); vermelho da parede: `expected:<120000> but was:<60000>`; verde: `gradlew.bat desktopTest --tests "com.usagemonitor.domain.CliSubagentsTest" --tests "*ArchitectureRulesTest*"` 14 + 77 testes, 0 falhas |

## Problemas em aberto e riscos

- Ferramenta longa (ex.: `Bash` de 10 min) deixa o `.jsonl` parado: o subagente aparece "parado" até voltar a escrever.
  O rótulo diz "sem escrita há N min", não "travado".
- Processo do CLI morto deixa o mesmo rastro de "executando" até o limiar de 5 min vencer.
- Turnos `<synthetic>` em sidechain (832 × 829 medidos na issue): conferir na A04 se entram na contagem.
- Reindexação da versão 5 relê todos os transcripts uma vez (custo de arranque a medir na A02).
- `CliSubagentRows` e `CliSessionAgentsSection` leem `Clock.System` por padrão: uma cena de captura com subagente parado
  mudaria o "há N min" a cada execução; cena nova passa `nowMillis` fixo.

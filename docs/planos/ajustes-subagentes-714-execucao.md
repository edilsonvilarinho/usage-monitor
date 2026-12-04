# Ajustes pós-subagentes: lista sem espera da reindexação, tabela de agentes ordenável e luas do AZ1 — issue #714

Procedência: Claude Opus 5.5 (esforço padrão), Claude Code CLI no Windows 11, 2026-12-04, branch
`fix/issue-714-subagent-followups`, commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Três defeitos relatados pelo dono depois da #710, com capturas da 42.4.1-beta.2: (1) a janela de sessões CLI ficou
minutos em "Indexing transcripts…"; (2) a tabela de subagentes do detalhe não ordena por coluna; (3) as luas de agente
no anel da HUD ficaram coladas ao anel e menores que o protótipo AZ1 aprovado.

## Fatos confirmados (2026-12-04, `3db4c27a`)

- A lista só sai de `Loading` depois da varredura inteira: `GetCliSessionsUseCase.kt:30` chama `repository.syncIndex()`
  antes de `getSessions` (`:33`); `CliSessionsViewModel.kt:603` só publica `Success` depois do retorno. Sem progresso
  nem publicação parcial (grep `progress` nos `CliSession*` de `desktopMain`: vazio).
- `INDEX_SCHEMA_VERSION = 5` (`LocalCliSessionIndexSql.kt:111`) roda `RESET_INDEXED_FILES_SQL`
  (`LocalCliSessionIndexSchema.kt:83-102`): todo transcript é relido; sessões e turnos ficam (INSERT OR IGNORE/REPLACE).
- Linha do tempo (`~/.usage-monitor/update-receipt.properties`, `diagnostics/breadcrumbs.jsonl`, UTC): atualização
  para 42.4.1-beta.2 às 17:44; "abriu sessões CLI" às 17:45:07 (captura em "Indexing transcripts…"); nova abertura
  pintada às 17:48:05 (detalhe com dados).
- Não há reinício, fila ou laço por arquivo alterado durante a varredura (`LocalCliSessionDataSource.kt:100-113`
  compara tamanho e `lastModified`; grep `changed|retry|restart` nos `CliSession*`: vazio). A relação com subagentes em
  execução relatada não tem evidência no código.
- Tabela do detalhe: `CliSessionAgentsSection.kt:87-129`, rótulos inline em `:90-99`; ordem fixa em
  `CliSubagents.kt:95` (`startMillis`, `agentId`). Primitiva existente: `AppSortableColumnHeaderLabel`
  (`components/AppSortableColumnHeader.kt:55`); precedente de estado `CliSessionSort.kt` (`remember` na tela,
  `CliSessionsScreen.kt:165`).
- Luas: protótipo `docs/planos/issue-710-visual/az.html:298-304` (S=64) usa órbita 38, lua r 3 em `hot`
  (`dust` no claro), halo r 4,6 traço 1 em `gold` a 50%; "+N" fixo no canto superior direito (`:71`, `right:-20px;
  top:-6px`). Kotlin `AppGargantuaRing.kt:170-171,205,209`: órbita `size/2 + gap + stroke·0,4` = 34,5 dp, lua r =
  `stroke` = 2,5 dp, sem halo, sempre `hot`, "+N" a `moonRadius·3` da última lua.

## Decisões

- A02: a primeira carga publica o que o índice já tem (sem `syncIndex`) e em seguida sincroniza e republica. Índice
  vazio continua em `Loading`. Não muda o contrato do repositório.
- A03: estado de ordenação por `remember` no detalhe, componente stateless; enum próprio de coluna de agente (nenhum
  valor novo em `CliSessionSortColumn`); mesma regra de clique (`desc → asc → padrão`), desempate total por `agentId`.
- A05 (pedido do dono, 2026-12-04): tabela de agentes paginada com tamanho escolhido pelo usuário (5, 10, 50, 100,
  Tudo). Reaproveita o paginador do resumo (`CliUsageBreakdownPane.kt:383-490`, `BREAKDOWN_PAGE_SIZES` 5/10/50/100 em
  `CliUsageBreakdownPaging.kt:35`), extraído para primitiva em `components/` e adotado pelas duas telas no mesmo commit;
  ordena a lista inteira antes de paginar; trocar ordem ou tamanho volta à página 1. O resumo mantém as opções dele.
- A06 (pedido do dono, 2026-12-04): o balão diverge do AZ1 (`az.html:393-413`, CSS `:89-92`): hoje o bloco fica fora
  da caixa "Sessões CLI" e cada agente é uma linha mono achatada e truncada (`HudBalloon.kt:392-395,671-690`). Alvo: dentro
  da caixa, cabeçalho sans, linha por agente com filete, estado no tom info e subtítulo mono "tipo · N min ativo".
- A04: valores do AZ1 em dp, proporcionais ao tamanho do anel (minimizado escala junto). Conta minimizada (pedido do
  dono, 2026-12-04): o glifo de 22 dp (`HudBlackHoleOrbit.kt:13`) desenha a lua na borda (órbita = 11 dp), raio 3 dp e
  número em `labelSmall` 10 sp `hot` sobre lua `hot` (`HudBlackHoleOrbitGlyphs.kt:77,203,241`); o AZ1-m4
  (`az-minimizada.html:165,280-282`) põe a lua 5 dp fora do anel (órbita 19 para anel de raio 14), raio 3,6, número
  mono 600 6,5 px em `core` (`surface` no claro) e lua `dust` no claro.

- A04b (dono, 2026-12-04, após validar o app): lua minimizada do AZ1-m4 "muito pequena" e encostando no arco: raio 5 dp,
  número 8 sp, órbita = raio do glifo + raio da lua + 2 dp (18 dp no glifo de 22); protótipo `az-minimizada.html` atualizado.
- A07 (dono, 2026-12-04): a órbita de 38 dp passa ~11 dp para fora do anel de 64 dp e cobre o texto 7d/5h logo abaixo
  na barra vertical (captura do dono). Escolha do dono entre três opções: espaço fixo reservado entre anel e texto, com
  ou sem agentes (geometria estática, sem redimensionar janela por agente).

- A04c (dono, 2026-12-04, segunda validação): só a lua minimizada cresce: raio 6,5 dp, número 10 sp, órbita pela mesma
  fórmula (19,5 dp no glifo de 22; 22,5 no anel de raio 14 do protótipo).

- A08 (dono, 2026-12-04): o balão da lista do buraco usa `sizes.balloon.height` (`HudNotch.kt:494`), a altura do maior
  balão, que inclui o balão de cada membro do buraco (`HudNotchGeometry.kt:180`); com a caixa de agentes da A06 a lista
  ficou com vazio grande. Lista mede `hudBlackHoleListHeight(n)`; conta aberta do buraco mede
  `hudBlackHoleAccountBalloonHeight`.
- A09 (dono, 2026-12-04): luas aparecem com atraso: laço fixo de 30 s (`SESSION_PULSE_INTERVAL_MILLIS`,
  `CollectorEngine.kt:439`; `SessionPulseViewModel.kt:149-173` reindexa e lê), sem observador de arquivo. Varredura medida:
  `find` em ~2.700 transcripts, 0,23 s. Decisão: 10 s com sessão CLI ativa, 30 s sem.
- A10 (dono, 2026-12-04): "essa visão dos agents tem que ser em tempo real". Medido com 7 subagentes de teste: o
  transcript de cada um tem a 1ª resposta 3 s após a criação (`agent-*.jsonl`, `timestamp` 20:53:22 para criação
  20:53:19), e a HUD só mostrou as luas entre 15 e 26 s. Por construção, a passada é por tempo (10/30 s), reindexa a
  árvore inteira antes de ler (`LocalCliSessionDataSource.kt:88-136`) e não existe observador de arquivo nem gatilho
  no laço (`SessionPulseViewModel.kt:151-162`). Decisão do dono: vigiar arquivos — `WatchService` nas pastas de projeto
  e `subagents/`, debounce ~500 ms, acorda o laço; o laço de 10/30 s fica como rede de segurança.

## Atividades

| ID | Atividade | Camada |
|---|---|---|
| A01 | Plano | docs |
| A02 | Lista publica o índice existente antes de sincronizar | domain + presentation |
| A03 | Tabela de agentes ordenável por coluna | presentation |
| A04 | Luas do AZ1 por função pura (`agentMoonGeometry`: órbita 38, lua 3, halo 4,6 traço 1 `gold` 50%, proporcional ao anel; "+N" no canto superior direito); lua `dust` no claro; uma só `drawGargantuaAgents` para anel e glifo; minimizada AZ1-m4 (`minimizedAgentMoonSpec`: órbita raio + 5 = 16 dp no glifo de 22, lua 3,6, número mono SemiBold 6,5 sp em `core`/`surface`); `hud-notch.md` e `AppGargantuaRing.prompt.md` | vermelho: `GargantuaAgentMoonsTest` `expected:<38.0> but was:<34.5>` e `expected:<3.0> but was:<2.5>` (4 de 8); minimizada `GargantuaAgentMoonsTest.kt:80`, `:86`, `:94` `AssertionError`; verde (frontend-dev): `gradlew.bat desktopTest --tests "*GargantuaAgentMoonsTest*" --tests "*Hud*" --tests "*ArchitectureRulesTest*"` 792 testes, 0 falhas |
| A04b | `minimizedAgentMoonSpec`: raio 5 dp, número 8 sp, órbita = raio do glifo + raio da lua + 2 dp (18 dp); `hud-notch.md`, `AppGargantuaRing.prompt.md`, `az-minimizada.html` | vermelho: `GargantuaAgentMoonsTest.kt:80` `expected:<18.0> but was:<16.0>` e `:86` `expected:<5.0> but was:<3.6>`; verde (frontend-dev): `gradlew.bat desktopTest --tests "*GargantuaAgentMoonsTest*" --tests "*HudBlackHole*" --tests "*ArchitectureRulesTest*"` 178 testes, 0 falhas |
| A04c | `minimizedAgentMoonSpec`: raio 6,5 dp, número 10 sp, órbita 19,5 dp; `hud-notch.md`, `AppGargantuaRing.prompt.md`, `az-minimizada.html` (órbita 22,5 no anel de raio 14, ajuste do orquestrador) | vermelho: `GargantuaAgentMoonsTest` `expected:<19.5> but was:<18.0>` e `expected:<6.5> but was:<5.0>`; verde (frontend-dev): `gradlew.bat desktopTest --tests "*GargantuaAgentMoonsTest*" --tests "*HudBlackHole*" --tests "*ArchitectureRulesTest*"` 180 testes, 0 falhas |
| A07 | `agentMoonClearance` (órbita + halo + traço/2 − tamanho/2, arredondado para cima = 12 dp no anel de 64) como `HUD_AGENT_MOON_CLEARANCE`: na vertical é a folga anel → texto; na horizontal `max(HUD_RING_TEXT_GAP, folga)`; o notch vazio também reserva (geometria estática); medida e desenho (`HudRingStrip.kt` `stackedFrame`/`besideFrame`) usam a mesma constante; `hud-notch.md` e `.nitem` do protótipo com 12 px | vermelho: `HudNotchGeometryTest.kt:714` e `:725` (folga ausente) e `GargantuaAgentMoonsTest.kt:73`, `:78` `AssertionError`; verde (frontend-dev): `gradlew.bat desktopTest --tests "*GargantuaAgentMoonsTest*" --tests "*Hud*" --tests "*ArchitectureRulesTest*"` 796 testes, 0 falhas |
| A08 | `hudBlackHoleShownAccount` (escolha única de lista × conta, usada pelo conteúdo do balão) e `hudBlackHoleBalloonBodyHeight`: lista mede `hudBlackHoleListHeight(membros)`, conta mede `hudBlackHoleAccountBalloonHeight`; `HudNotch.kt` deixa de usar `sizes.balloon.height` no buraco; `hud-notch.md` | vermelho: `HudBlackHoleGeometryTest` `a lista mede cabecalho mais uma linha por membro expected:<248.0.dp> but was:<400.0.dp>` (4 de 14 com stub); verde (frontend-dev): `gradlew.bat desktopTest --tests "*HudBlackHole*" --tests "*HudNotch*" --tests "*ArchitectureRulesTest*"` 339 testes, 0 falhas |
| A09 | `sessionPulseDelayMillis` (pura) e o laço do `SessionPulseViewModel` esperam `activeIntervalMillis` (10 s, `SESSION_PULSE_ACTIVE_INTERVAL_MILLIS`) quando `activeTargets` não está vazio, 30 s quando está; testes de cadência com `try/finally { onDestroy() }` (sem ele o vermelho travava a suíte: worker a 100% de CPU por 7 min); `presentation.md` | vermelho (stub `= idleMillis`): `gradlew.bat desktopTest --tests "com.usagemonitor.presentation.SessionPulseViewModelTest"` 23 testes, 3 falhas — `expected:<2> but was:<1>` (`with an active session the next pass comes after 10 seconds` e janela oculta) e `expected:<10000> but was:<30000>` (função pura); verde (frontend-dev): o mesmo + `--tests "*ArchitectureRulesTest*"`, SessionPulseViewModelTest 23/23, ArchitectureRulesTest 41, Cancellation 13, Prose 23, BUILD SUCCESSFUL |
| A10a | `requestRefresh()` público no `SessionPulseViewModel`: `Channel(CONFLATED)` + `withTimeoutOrNull(intervalo) { receive() }` acorda o laço; pedido pendente no início da passada é consumido por ela; laço parado ignora | vermelho (stub `requestRefresh() {}`): `gradlew.bat desktopTest --tests "com.usagemonitor.presentation.SessionPulseViewModelTest"` 27 testes, 3 falhas — `AssertionError at SessionPulseViewModelTest.kt:360/382/407` (passada imediata, coalescência, cadência de 30 s); verde (frontend-dev): o mesmo + `--tests "*ArchitectureRulesTest*"`, SessionPulseViewModelTest 27/27, ArchitectureRulesTest 41, Cancellation 13, Prose 23, BUILD SUCCESSFUL |
| A10b | `SubagentTranscriptWatcher` (desktop, `java.nio.file.WatchService`, thread daemon, debounce 500 ms, `OVERFLOW` dispara, registra pasta criada depois, falha de registro não lança); `CollectorEngine` liga em `onChange = sessionPulse::requestRefresh` e fecha no `shutdown`; `presentation.md` | vermelho (stub que não registra nada): `gradlew.bat desktopTest --tests "com.usagemonitor.data.SubagentTranscriptWatcherTest"` 4 testes, 2 falhas — `AssertionError at SubagentTranscriptWatcherTest.kt:34` (arquivo novo em `subagents`) e `:62` (rajada); verde (backend-dev, nomes em inglês após 1 devolução): o mesmo + `--tests "*ArchitectureRulesTest*"`, SubagentTranscriptWatcherTest 4/4, ArchitectureRulesTest 41, Cancellation 13, Prose 23 |
| Validação local | suíte completa e cobertura do diff antes do PR; validação visual do dono no app (`gradlew.bat run`, Windows) com 3, 5 e 7 subagentes de teste | `gradlew.bat allTests koverXmlReport -Pcoverage` (test-runner): BUILD SUCCESSFUL, 5070 testes, 0 falhas, 1 ignorado; `node tools/ci/diff-coverage.mjs --base origin/main --kover build/reports/kover/report.xml`: 499/534 linhas (93,4%), piso 90%; dono: "ficou perfeito" com A10 |
| A05 | Primitiva stateless `AppPager` (`components/AppPager.kt`, tamanho `null` = "Tudo") extraída do resumo, que a adota com as mesmas opções e tags; tabela de agentes ordena e depois pagina (5, 10, 50, 100, Tudo; padrão 10; paginador só acima de 5; ordem ou tamanho volta à página 1); contrato `AppPager.prompt.md`, protótipo com o paginador e `th .sortable` no CSS | vermelho: `CliUsageBreakdownPageAllTest.kt:44` `AssertionError` (Tudo) e `CliSessionsScreenTest.kt:2047` `expected:<[agent-01, …, agent-05]> but was:<[agent-01, …, agent-07]>`; verde (frontend-dev): `gradlew.bat desktopTest --tests "com.usagemonitor.ui.CliSessionsScreenTest" --tests "*CliUsageBreakdown*" --tests "*ArchitectureRulesTest*"` 192 testes, 0 falhas (66 + 49 + 77) |
| A06 | Balão: uma caixa "Sessões CLI" (`HudBalloonAgents.kt`, `appSurfaceBlock`) com sinais e, abaixo, os agentes em execução; função pura devolve título/estado/subtítulo por agente (`HudRunningAgents.kt`); cabeçalho e título em `bodySmall` com linha de 17 dp (`HUD_BALLOON_BODY_LINE`), estado em `INFO`, subtítulo mono 14 dp, filete `outline`; altura `17 + 31·n (+14 com "+N")` somada no balão e na geometria observada; `HudBalloon.kt` 689 → 650 linhas; teto `INLINE_LANGUAGE_CHECKS_CEILING` 691 → 690; `hud-notch.md` e protótipo | vermelho: `HudRunningAgentsTest` 7 de 11 (`expected:<[HudRunningAgentRow(title=Dev…)]> but was:<[]>`), `HudNotchGeometryAgentsTest` `expected:<72.0.dp> but was:<44.0.dp>` e depois `:90` (17 + 31·n), `HudNotchTest.kt:2202` (sem caixa só com agentes); verde (frontend-dev): `gradlew.bat desktopTest --tests "*HudRunningAgentsTest*" --tests "*HudNotchGeometry*" --tests "*HudNotchTest*" --tests "*HudBlackHole*" --tests "*ArchitectureRulesTest*"` 338 testes, 0 falhas |
| A04 | Luas de agente iguais ao AZ1 + docs da HUD | presentation + docs |
| A05 | Tabela de agentes paginada (5/10/50/100/Tudo) com primitiva de paginador | presentation + docs |
| A04b | Lua minimizada maior (raio 5, número 8 sp, órbita sem tocar o arco) | presentation + docs |
| A07 | Espaço fixo entre anel e texto para a órbita das luas | presentation + docs |
| A08 | Balão da lista do buraco com a altura da lista | presentation + docs |
| A09 | Laço de pulso a 10 s com sessão ativa (30 s sem) | presentation + docs |
| A10 | Agentes em tempo real: `requestRefresh()` acorda o laço do pulso (A10a) e observador de transcripts de subagente dispara a passada (A10b) | presentation + data/desktop + docs |
| A06 | Agentes do balão dentro da caixa "Sessões CLI", uma linha por agente com estado e tipo (AZ1) | presentation + docs |

## Ponto de situação

| ID | O que foi feito | Comando e resultado |
|---|---|---|
| A01 | Plano | sem harness de teste (docs); fatos medidos pelos comandos citados acima |
| A02 | Primeira carga publica o índice gravado (`GetCliSessionsUseCase(syncFirst = false)`) com `isRefreshing`, depois sincroniza e republica; lista vazia ou falha segue em `Loading`; montagem do `Success` extraída para `CliSessionsListStateBuilder.kt` (view model 762 → 696 linhas) | vermelho: `CliSessionsViewModelTest.kt:97` `AssertionError` (esperava `Success`, era `Loading`; 56 testes, 1 falha) e `GetCliSessionsUseCaseTest` `expected:<0> but was:<1>` (`syncCalls`); verde (backend-dev): `gradlew.bat desktopTest --tests "com.usagemonitor.presentation.CliSessionsViewModelTest" --tests "*GetCliSessionsUseCaseTest*" --tests "*ArchitectureRulesTest*"` 135 testes, 0 falhas (56 + 2 + 41 + 13 + 23) |
| A03 | Cabeçalho ordenável na tabela de agentes do detalhe: enum próprio `CliSubagentSortColumn` (10 colunas) e `sortCliSubagents` (`CliSubagentSort.kt`; desc → asc → padrão; nulo no fim; desempate por início e `agentId`), `AppSortableColumnHeaderLabel` em `CliSessionAgentsSection.kt`, estado `remember(sessionId)` em `CliSessionDetail.kt`, rótulos em `CliSubagentLabels.kt`; protótipo e `AppColumnHeader.prompt.md` | vermelho: `CliSubagentSortTest` 14 de 15 em `AssertionError` (stub) e `CliSessionsScreenTest.kt:2018` `expected:<[agent-heavy, agent-quiet]> but was:<[agent-quiet, agent-heavy]>`; verde (frontend-dev): `gradlew.bat desktopTest --tests "com.usagemonitor.ui.CliSessionsScreenTest" --tests "*CliSubagentSortTest*"` 64 + 15 testes, 0 falhas |

## Problemas em aberto e riscos

- A10b registra uma `WatchKey` por pasta de projeto, de sessão e `subagents`: medido nesta máquina, 44 projetos, 269 pastas de sessão e 187 `subagents` nos 3 perfis (~500 chaves; no Windows, um handle cada). Cresce com o histórico; se pesar, registrar só a sessão cujo `<id>.jsonl` mudou.
- Órbita a 38 dp passa 11 dp para fora da caixa de 64 dp: pode encostar no texto 7d/5h no notch vertical. Validar pela
  cena do `generateScreenshots`.
- Mudança em `AppGargantuaRing` não toca host de janela; o risco #342 não se aplica.

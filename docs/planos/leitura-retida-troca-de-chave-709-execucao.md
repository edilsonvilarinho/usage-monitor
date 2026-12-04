# Leitura retida após trocar a chave de API — issue #709

Procedência: Claude Opus 5.5 (esforço padrão), Claude Code CLI no Windows 11, 2026-12-04, branch
`fix/issue-709-replaced-key-reading`, commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

A leitura guardada de uma fonte com chave de API é identificada só pelo alvo (`source`, `profileId`). Depois de
trocar a chave, uma falha transitória com a chave nova devolve o saldo da chave anterior com "última leitura
válida", por até 7 dias. Trocar a chave passa a descartar a leitura da fonte, em memória e no disco.

## Fatos confirmados (2026-12-04, `e4d84c11`, leitura do código)

- `SettingsActions.saveApiKey` (`SettingsActions.kt:163-178`) grava a chave e mostra o aviso; não chama
  `targets.refreshSource` nem descarta leitura. `SettingsApisTab.kt:88-97` só liga a fonte se estava desligada.
  Com a fonte já ligada, nada coleta até o próximo tique: o card segue com os números da chave antiga **sem** marca.
- `ConfigApplier.setApiKey` (`ConfigApplier.kt:82-90`) chama `hooks.refreshSource` → `DashboardViewModel.refresh(source)`
  (`:563-584`), que coleta com `preserveDataOnFailure = true`: em 503/timeout a leitura antiga fica.
- `applyTargetOutcome` (`DashboardViewModel.kt:534-543`) mantém a leitura via `statsRetainedAfterFailure`
  (`DashboardViewModelSupport.kt:106-131`), que só descarta em credencial/configuração, idade > 7 dias ou Codex.
- `persistDashboardCache` (`DashboardViewModel.kt:672-683`) **não grava** quando o retrato fica vazio: descartar a
  única leitura deixaria a chave antiga no `dashboard-cache` em disco, restaurada no arranque (`:278-305`).
- Coleta em voo: `performFetch` aplica o resultado por alvo em `applyFetchResult` (`:500-531`) sem saber com que
  chave a requisição saiu; uma coleta com a chave antiga que termina depois da troca regravaria a leitura antiga.
- `DashboardViewModel.kt` tem 742 linhas (catraca: entre 750 e 800, a próxima mudança extrai).

## Decisões

- **Descarte explícito, não impressão digital da chave:** a leitura não ganha campo novo. Trocar a chave chama
  um método do view model que remove a leitura, o erro e o risco dos alvos da fonte, publica, grava o retrato
  **mesmo vazio** e coleta a fonte. Impressão digital exigiria tocar o DTO do cache e os 4 repositórios para o
  mesmo efeito.
- **Geração por fonte:** o descarte incrementa um contador da fonte; resultado de coleta iniciada antes é ignorado.
- **Só quando a chave muda:** salvar a mesma chave (após `trim`) não descarta; falha transitória com a mesma chave
  mantém a última leitura boa (#269).
- Os dois caminhos de escrita (aba APIs e `ConfigApplier`) usam o mesmo gancho.

## Atividades

| Id | Atividade |
|---|---|
| A01 | Este plano. |
| A02 | View model: descarte da leitura da fonte + geração contra coleta em voo + retrato vazio gravado. |
| A03 | `SettingsActions.saveApiKey` e `ConfigApplier.setApiKey` chamam o descarte quando a chave muda. |

## Ponto de situação

Cada linha é escrita no commit da atividade que descreve, com o comando executado e o resultado.

| Atividade | Alteração | Comando e resultado |
|---|---|---|
| A01 | Plano criado. | Sem harness de teste; fatos por leitura do código em `e4d84c11` (pontos acima). |
| A02 | `DashboardViewModel.discardReadingAndRefresh` (descarte sob `stateMutex`, retrato gravado mesmo vazio, coleta da fonte), `SourceReadingGenerations` em `DashboardReadingState.kt` barra coleta em voo; `LocalDashboardCacheDataSource.save` grava retrato vazio; `integrations.md` com o 4º caso. Testes `DashboardViewModelReadingDiscardTest` (4) e `LocalDashboardCacheDataSourceTest` (+1). Casos (a) e (d) passaram a `assertIs<UiState.Error>` depois do vermelho: com a única fonte descartada o estado publicado é `Error`; contra o stub (só `refresh`) o estado seria `Success` com a leitura antiga. | Vermelho: `gradlew.bat desktopTest --tests "com.usagemonitor.presentation.DashboardViewModel*"` → `4 tests completed, 3 failed`: `a leitura da chave anterior sobreviveu ao descarte`, `o retrato salvo após o descarte ainda contém a leitura da chave anterior`, `a coleta anterior à troca reinseriu a leitura da chave antiga`; `--tests "*LocalDashboardCacheDataSourceTest*"` → `o descarte não chegou ao disco: load() ainda devolve a leitura anterior expected:<[]> but was:<[ApiUsageStats(source=OPENCODE…`. Verde: `gradlew.bat desktopTest --tests "*LocalDashboardCacheDataSourceTest*" --tests "com.usagemonitor.presentation.DashboardViewModel*" --tests "*ArchitectureRulesTest*"` → 185 testes, 0 falhas. |
| A03 | `SettingsActions.saveApiKey` e `ConfigApplier.setApiKey` comparam a chave anterior (`forSource`) com a nova após `trim`: diferente → `discardReadingAndRefresh`; igual → comportamento anterior. Ganchos ligados em `AppViewModels` e `CollectorEngine`. Testes: `ConfigApplierApiKeyTest` (3, novo), `SettingsActionsTest` (+casos de chave alterada, mesma chave e falha de gravação). | Vermelho: `gradlew.bat desktopTest --tests "*SettingsActionsTest*" --tests "*ConfigChannelTest*" --tests "*ConfigApplier*" --tests "*ArchitectureRulesTest*"` → `137 tests completed, 4 failed`: `AssertionError at ConfigApplierApiKeyTest.kt:47`, `:62`, `SettingsActionsTest.kt:223` (o 4º, `ArchitectureRulesTest.kt:638`, era `#709` em comentário do andaime, removido). Mesma chave e falha de gravação são guardas e passam já no vermelho. Verde: mesmo comando → 137 testes, 0 falhas. |

## Fora

- Chave trocada à mão em `api-keys.json` com o app fechado: o arranque não compara chaves.

## Problemas em aberto e riscos

- Validação por teste de view model com fetcher falso (503); não medida contra a API real de nenhuma fonte.

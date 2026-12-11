# Moeda do saldo DeepSeek escolhida pelo usuário — issue #740

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-11, branch `feat/issue-740-deepseek-currency`,
commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Permitir escolher qual saldo do DeepSeek o card mostra — Automático (regra atual), USD ou CNY —, persistido nas
preferências do app.

## Fatos confirmados (2026-12-11, `47a34a2d`)

- `DeepSeekMapper.kt:77-84` (`selectBalanceInfo`): entre as entradas com `total_balance > 0`, USD vence; sem
  positivas, USD, senão a primeira. Chamado só em `:20` (`cat src/commonMain/.../data/mapper/DeepSeekMapper.kt`).
- `DeepSeekRepositoryImpl.kt:8-11`: recebe só `apiDataSource` e `apiKeyReader`; montado em `AppGraph.kt:194-197`.
- Uma chave DeepSeek só (`LocalApiKeyDataSource.kt:25`): não há id de conta DeepSeek, então "por conta" é uma
  preferência única.
- Precedente de preferência persistida em `java.util.prefs`: `HardwareAccelerationPreferences.kt`, `BudgetPreferences.kt`.
- Configurações → APIs: `SettingsApisTab.kt:35` (`MonitoredApisTab`); primitiva `AppSegmentedControl`
  (`AppControls.kt:400`); protótipo `prototipo-visual-opencode.html:2872` ("12c · Configurações — APIs").

## Decisões

- Tipo novo no domain (`DeepSeekBalanceCurrency`: `AUTOMATIC`, `USD`, `CNY`), não valor em enum existente.
- USD/CNY escolhe a entrada daquela moeda mesmo com saldo 0 (valor real); sem entrada na moeda, regra automática.
- `AUTOMATIC` é o padrão e reproduz `selectBalanceInfo` atual byte a byte.
- Persistência em `java.util.prefs` (desktopMain), lida pelo repositório por função `() -> DeepSeekBalanceCurrency`,
  nunca variável de ambiente (lição de akitaonrails/ai-usagebar#741).
- Controle visual: direção escolhida pelo dono no portão de protótipo (`prototipos/issue-740/`).

## Atividades

- A01 — este plano.
- A02 — domain + mapper + repositório + preferência persistida, com testes do mapper.
- A03 — controle em Configurações → APIs, protótipo e design system no mesmo commit, cena de captura.

## Ponto de situação

| Atividade | Comando | Resultado |
|---|---|---|
| A01 | sem harness de teste (plano) | fatos medidos pelos comandos citados acima |
| A02 | vermelho: `gradlew.bat desktopTest --tests "com.usagemonitor.data.DeepSeekMapperTest" --tests "com.usagemonitor.data.DeepSeekRepositoryImplTest" --tests "com.usagemonitor.DeepSeekCurrencyPreferencesTest" --tests "*ArchitectureRulesTest*"` com stub; verde: o mesmo comando | vermelho na asserção: `DeepSeekMapperTest` `expected:<10000> but was:<500>` (CNY escolhido) e `expected:<1> but was:<2>`, `DeepSeekCurrencyPreferencesTest` `expected:<CNY> but was:<AUTOMATIC>` e `expected:<USD> but was:<AUTOMATIC>`, `DeepSeekRepositoryImplTest` (preferência repassada); um `expected:<800> but was:<600>` era expectativa errada do teste (saldo exibido é `topped_up`), corrigida. Verde (XML 2026-12-11T12:20Z): `DeepSeekMapperTest` 16/0, `DeepSeekRepositoryImplTest` 4/0, `DeepSeekCurrencyPreferencesTest` 5/0, `ArchitectureRulesTest` 41/0. Docs: `integrations.md` (DeepSeek) |
| A03 | vermelho/verde: `gradlew.bat desktopTest --tests "com.usagemonitor.SettingsActionsTest" --tests "com.usagemonitor.ui.SettingsDialogContentTest" --tests "com.usagemonitor.presentation.ui.components.DeepSeekCurrencyHintTest" --tests "com.usagemonitor.presentation.viewmodel.DeepSeekShownCurrencyTest" --tests "com.usagemonitor.terminal.TerminalSettingsCoverageTest" --tests "*ArchitectureRulesTest*"`; `gradlew.bat generateScreenshots -PscreenshotOutputDir=build/issue740-screenshots` | vermelho na asserção: `DeepSeekCurrencyHintTest` `expected:<[Automático: usa USD, porque a conta tem saldo em dólar.]> but was:<[]>`; `SettingsDialogContentTest` `Expected exactly '1' node but could not find any node that satisfies: (TestTag = 'deepSeekCurrencySubRow')`; `SettingsActionsTest` `expected:<CNY> but was:<AUTOMATIC>`; `DeepSeekShownCurrencyTest.kt:34` AssertionError. Verde (recorte com A02, 183 testes): SettingsActionsTest 44/0, SettingsDialogContentTest 26/0, DeepSeekCurrencyHintTest 5/0, DeepSeekShownCurrencyTest 4/0, TerminalSettingsCoverageTest 2/0, ArchitectureRulesTest 41/0. Portão de protótipo: direção A escolhida pelo dono; captura `settings-apis` lado a lado com `prototipos/issue-740-a/index.html`: rótulo, ordem Automático/USD/CNY, hint e recuo conferem; 1ª entrega sem divisor após a sub-linha devolvida e corrigida. Docs: mockup (sub-linha após a linha DeepSeek), kit `Settings.jsx` (parse esbuild OK) |

## Problemas em aberto e riscos

- A troca de moeda pede `refresh` só do alvo DeepSeek; a nova cena `settings-apis` entra no `screen-diff`.
- O hint de queda para o automático depende de uma leitura já feita (`shownCurrency`); sem leitura, o hint não sabe da queda.

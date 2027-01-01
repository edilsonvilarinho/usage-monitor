# Corrida no `awaitSettledState` — issue #776

Procedência: Claude Opus 5.6, Claude Code CLI no Windows 11, 2027-01-01, branch `test/issue-776-settled-state`, commits com
a identidade `claude <claude@anthropic.com>`.

## Objetivo

O auxiliar de teste nunca devolve um estado parcial, e o CI para de falhar ao acaso por isso.

## Fatos confirmados (2027-01-01, `3c701d79`)

- Run 53177538570 (push na `main`): 1 falha em 5307 testes, `NoSuchElementException at DashboardViewModelTest.kt:551`.
- `git rev-parse 58f3e9c3^{tree} origin/main^{tree}`: a mesma árvore `0da5e401`, que passou no run 53176407234 do PR #775.
- `awaitSettledState` lê `uiState`, depois `refreshingTargets`, e devolve a primeira leitura. Cada alvo publica sozinho
  (`applyFetchResult`) e `refreshingTargets` só esvazia no `finally` de `performFetch`: se a coleta termina entre as duas
  leituras, volta o `Success` parcial (leitura do código).

## Decisões

- Estado relido **depois** de confirmar que a coleta terminou. A checagem de `Loading` continua antes: sem ela, a coleta que
  ainda não começou também teria `refreshingTargets` vazio.
- A regra sai para uma função pequena, com as leituras por parâmetro, para a corrida ser reproduzida sem depender de tempo.
- Nenhum código de produção muda. O job que falhou não é repetido para ficar verde: o commit da correção traz um CI novo.

## Atividades

| Atividade | O que faz |
|---|---|
| A01 | Este plano |
| A02 | Função de leitura do estado final, teste da corrida e uso no `awaitSettledState` |

### A02 — especificação

Arquivos: `src/commonTest/kotlin/com/usagemonitor/presentation/DashboardViewModelTestSupport.kt` e o novo
`SettledStateReadingTest.kt`, no mesmo pacote.

- `internal fun settledStateOrNull(readState: () -> UiState, isIdle: () -> Boolean): UiState?`: `null` em `Loading` ou com coleta em
  andamento; senão, o estado lido depois de `isIdle`. `awaitSettledState` passa a usá-la.
- Testes: a coleta termina dentro de `isIdle` (a lambda troca o parcial pelo completo) e volta o completo; `Loading` devolve `null`;
  coleta em andamento devolve `null`.

## Ponto de situação

Cada linha é escrita no commit da atividade que descreve, com o comando executado e o resultado.

| Atividade | Situação |
|---|---|
| A01 | Plano escrito. |
| A02 | Vermelho: `SettledStateReadingTest` falha com `AssertionError: expected:<Success(data=[ApiUsageStats(source=MINIMAX, ...)]...)> but was:<Success(data=[], ...)>`. Verde: `gradlew.bat desktopTest --tests "com.usagemonitor.presentation.SettledStateReadingTest" --tests "com.usagemonitor.presentation.DashboardViewModel*" --tests "*ArchitectureRulesTest*"`: 191 testes, 0 falhas. Nenhuma linha de produção muda, então a cobertura do diff não se aplica. |

## Problemas em aberto e riscos

- O auxiliar ainda espera até 200 voltas e, esgotadas, devolve o estado que houver.

# `agy` fora do caminho oficial no Windows — issue #774

Procedência: Claude Opus 5.6, Claude Code CLI no Windows 11, 2027-01-01, branch `fix/issue-774-agy-path`, commits com a
identidade `claude <claude@anthropic.com>`.

## Objetivo

Encontrar o `agy.exe` que está no `PATH` do Windows, e não só no diretório do instalador oficial.

## Fatos confirmados (2027-01-01, `c5682e34`)

- Com a variável chamada `Path` (nome padrão do Windows), `System.getenv()["PATH"]` é nulo e `System.getenv("PATH")` não
  (programa de uma linha no JDK 21, Windows 11).
- `findAgyExecutable` lê `environment["PATH"]`, e `LocalAntigravityUsageDataSourceTest` só usa a chave `PATH` (leitura do código).
- `CodexSignInRenewal.kt` já tem `environmentValue`, que ignora maiúsculas, privada no arquivo (#770).

## Decisões

- Uma função só: `environmentValue` passa a `internal` e é reusada; nada de segunda cópia.
- Shim `.cmd`/`.bat` continua recusado, e a ordem (instalador oficial, depois `PATH`) não muda.

## Atividades

| Atividade | O que faz |
|---|---|
| A01 | Este plano |
| A02 | `findAgyExecutable` pelo `environmentValue`, com teste |

### A02 — especificação

Arquivos: `LocalAntigravityUsageDataSource.kt`, `CodexSignInRenewal.kt` (só a visibilidade), `LocalAntigravityUsageDataSourceTest.kt`.

- Testes: `mapOf("Path" to dir)` com `windows = true` acha o `agy.exe` de `dir`; `mapOf("LocalAppData" to dir)` acha o do instalador.
- `PATH` e `LOCALAPPDATA` lidos por `environmentValue`.

## Ponto de situação

Cada linha é escrita no commit da atividade que descreve, com o comando executado e o resultado.

| Atividade | Situação |
|---|---|
| A01 | Plano escrito. |
| A02 | **Vermelho**: `java.lang.AssertionError: variável Path expected:<...agy.exe> but was:<null>`. **Verde** (`gradlew.bat desktopTest --tests "com.usagemonitor.data.LocalAntigravityUsageDataSourceTest" --tests "com.usagemonitor.data.CodexSignInRenewalTest" --tests "*ArchitectureRulesTest*"`): 105 testes, 0 falhas. No mesmo commit, o caminho do `agy.exe` em `docs/integrations.md`, que estava gravado com caracteres de controle no lugar de `\a` e `\b`. |

## Problemas em aberto e riscos

- Não verificado com um `agy` real instalado fora do caminho oficial.

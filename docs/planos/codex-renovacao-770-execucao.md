# Renovar o login de contas Codex ociosas pelo Codex CLI — issue #770

Procedência: Claude Opus 5.6, Claude Code CLI no Windows 11, 2027-01-01, branch `feat/issue-770-codex-renewal`,
commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Conta Codex sem uso continua atualizando: antes de o token vencer, o app aciona o próprio Codex CLI, que renova e grava o
`auth.json`. O app segue só lendo esse arquivo.

## Fatos confirmados (2027-01-01, `9763b3b5`, codex-cli 0.174.0, Windows 11)

Medidos com `codex app-server` e `CODEX_HOME` em diretório temporário; o login real do usuário não foi usado.

- `initialize` + `initialized` + `account/read {"refreshToken": true}` por linha na entrada padrão responde `"id":2` em JSON.
- Fechar a entrada padrão encerra o processo com código 0.
- Nenhum `sessions/` nem `cap_sid` é criado: não há rollout para acender a sessão ativa na HUD.
- Renovação recusada (refresh token inventado): stderr `Failed to refresh token status=401`, resposta `account: null` e
  `auth.json` com o **mesmo** SHA-1 antes e depois.
- Instalador oficial no Windows: `%LOCALAPPDATA%\Programs\OpenAI\Codex\bin\codex.exe` (`where.exe codex`).
- Upstream codenotch#682 (mesclado, `gh pr diff 682`): margem de 24 h, prazo de 30 s, laço de 30 min, uma tentativa por valor
  de `exp`, sucesso julgado pelo `exp` ter avançado.

## Decisões

- Laço próprio no `CollectorEngine` (30 min, primeira passada no arranque), fora da coleta: o prazo da fonte não corta a
  renovação, e o serviço sem tela também renova.
- Só contas monitoradas: nada roda com a fonte Codex desligada; a padrão (`~/.codex`, o que `LocalCodexAuthDataSource` lê) e
  as extras habilitadas. `CODEX_HOME` é sempre explícito, para um valor herdado não desviar a renovação.
- Uma tentativa por valor de `exp`, em memória. CLI ausente não conta como tentativa: instalá-lo depois resolve sem reinício.
- Sem `exp` legível (login por chave de API, arquivo ausente) não há renovação.
- Executável direto, nunca `.cmd`/`.ps1` (`isDirectExecutable`), e argumento por lista. Saída do processo nunca vai para log:
  `account/read` traz o e-mail da conta.
- HTTP 401 do `wham/usage` vira orientação de login da conta, com o `CODEX_HOME` da extra. Se o token mudou durante a leitura, a
  coleta repete com o novo.

## Atividades

| Atividade | O que faz |
|---|---|
| A01 | Este plano |
| A02 | Decisão e processo: `CodexSignInRenewal.kt`, com testes |
| A03 | 401 do Codex vira orientação de login por conta, com testes |
| A04 | Laço no `CollectorEngine`, comentário do `CodexProfileRegistry`, `docs/integrations.md`, `CLAUDE.md` |
| A05 | Resolvedor do CLI: variável `Path` do Windows sem diferenciar maiúsculas; lacunas de cobertura |

### A02 — especificação

Arquivos: novo `src/desktopMain/kotlin/com/usagemonitor/data/datasource/CodexSignInRenewal.kt`, novo
`src/desktopTest/kotlin/com/usagemonitor/data/CodexSignInRenewalTest.kt` e `LocalAntigravityUsageDataSource.kt` (só tornar a
morte da árvore do processo reutilizável). Precedente de processo: `LocalAntigravityUsageDataSource.kt`.

- `codexAccessTokenExpiry(authFile: File): Long?`: `exp` do JWT `tokens.access_token`, em ms; `null` se ausente ou ilegível.
- `CodexSignInRenewer(homes: () -> List<File>, executableResolver, runner, nowMillis)` com `suspend fun renewDue()`: para cada
  diretório com `exp - agora < 24 h` (vencido incluído) e sem tentativa para aquele `exp`, chama o runner uma vez. Devolve, por
  diretório, `RENEWED` (o `exp` avançou), `REFUSED` ou `CLI_MISSING`; a lista omite quem não precisava. Falha de uma conta não
  impede a seguinte; cancelamento é relançado.
- Runner real: `codex app-server`, `CODEX_HOME` = diretório, pasta de trabalho dedicada pelo `AppDataDirectory`; escreve as três
  linhas, drena stdout e stderr, espera a linha com `"id":2` até 30 s, fecha a entrada, dá 5 s para sair e mata a árvore em
  qualquer caminho (prazo, erro, cancelamento, por `runInterruptible`).
- `findCodexExecutable(environment, windows, userHome)`: Windows, o caminho do instalador e depois `codex.exe` no `PATH`; outros, o
  `PATH` e depois `~/.local/bin`, `/opt/homebrew/bin`, `/usr/local/bin`.
- Testes: perto do vencimento renova; válido por 5 dias não chama; vencido chama; mesma `exp` não repete; `exp` nova permite outra
  tentativa; CLI ausente devolve `CLI_MISSING` e não consome a tentativa; `CODEX_HOME` de cada conta; `auth.json` intacto quando o
  runner não o muda; resolvedor de executável recusa `.cmd`. Runner real contra processo filho Java de mentira: resposta normal
  encerra, e processo que nunca responde morre no prazo (prazo curto injetado).

### A03 — especificação

Arquivos: `RemoteApiDataSource.kt`, `CodexAuthDataSource.kt`, `CodexRepositoryImpl.kt`, `LocalCodexAuthDataSource.kt`, `AppGraph.kt`
(`codexProfileSources`) e os testes vizinhos. 401 lança exceção tipada com a mesma mensagem `Codex HTTP 401: …`; o repositório a
troca pela orientação da conta (`CodexAuthDataSource.signInGuidance`) ou repete a leitura uma vez se a sessão mudou.

- Padrão: `Sessão do Codex vencida. Rode "codex login" e atualize novamente.`
- Extra: `Sessão do Codex vencida. Rode "codex login" com CODEX_HOME=<diretório> e atualize novamente.`

### A04 — especificação

Arquivos: novo `src/desktopMain/kotlin/com/usagemonitor/CodexSignInRenewalLoop.kt`, `CollectorEngine.kt`, `CodexProfileRegistry.kt` (só
KDoc), novo `src/desktopTest/kotlin/com/usagemonitor/CodexSignInRenewalLoopTest.kt`, `docs/integrations.md`.

- `codexRenewalHomes(codexEnabled: Boolean, defaultHome: File, extraHomes: List<File>): List<File>`: vazia com a fonte desligada;
  senão a padrão e depois as extras, sem repetir diretório.
- `suspend fun runCodexSignInRenewalLoop(renewDue, intervalMillis, onResult, onFailure)`: passada imediata, depois uma a cada
  intervalo; falha de uma passada chama `onFailure` e o laço continua; cancelamento é relançado.
- `CollectorEngine`: um `engineScope.launch` com 30 min de intervalo. A padrão é `~/.codex` (`user.home`), o diretório que
  `LocalCodexAuthDataSource` lê; as extras são `enabledCodexProfiles` resolvidas por `codexProfileRegistry.directoryOf`. As contas são
  relidas a cada passada. `REFUSED` e `CLI_MISSING` vão para a trilha por `breadcrumbs.recordFailure`, **sem** o caminho do diretório, e
  `CLI_MISSING` só uma vez por execução do app.
- Testes: fonte desligada; padrão mais extras em ordem e sem repetição; primeira passada imediata e a segunda só depois do intervalo
  (tempo virtual); falha não para o laço; cancelamento encerra.

## Ponto de situação

Cada linha é escrita no commit da atividade que descreve, com o comando executado e o resultado.

| Atividade | Situação |
|---|---|
| A01 | Plano escrito. |
| A02 | **Vermelho** (esqueleto sem lógica): 102 testes, 12 falhas `java.lang.AssertionError`, entre elas `CodexSignInRenewalTest.kt:75` (conta perto do vencimento), `:104` (mesma `exp`) e `:249` ("o processo travado devia morrer no prazo"). **Verde** (`gradlew.bat desktopTest --tests "*CodexSignInRenewalTest*" --tests "*LocalAntigravityUsageDataSourceTest*" --tests "*ArchitectureRulesTest*"`): 102 testes, 0 falhas. Devolvida uma vez: as threads de leitura deixavam `IOException` chegar ao `CrashHandler` quando o processo era morto; corrigida, com o teste do processo travado conferindo o handler. |
| A03 | **Vermelho**: 43 testes, 5 falhas, entre elas `expected:<[Sessão do Codex vencida. Rode "codex login" e atualize novamente.]> but was:<[Codex HTTP 401: expired]>` e `a sessão trocada devia ser relida e lida, mas falhou: Codex HTTP 401: stale`. **Verde** (`gradlew.bat desktopTest` com `CodexRepositoryImplTest`, `LocalCodexAuthDataSourceTest`, `RemoteApiDataSourceCodexDiagnosticsTest`, `CodexSignInRenewalTest`, `CodexProfileRegistryTest` pelo nome completo e `*ArchitectureRulesTest*`): 124 testes, 0 falhas. Um verde anterior foi descartado: o filtro `*Codex*` não casou com nenhuma classe. |
| A04 | **Vermelho** (`gradlew.bat desktopTest --tests "com.usagemonitor.CodexSignInRenewalLoopTest"`, funções vazias): 5 testes, 4 falhas `java.lang.AssertionError` em `CodexSignInRenewalLoopTest.kt:33`, `:37`, `:66` e `:95`. **Verde** (com `CodexSignInRenewalTest`, `CodexProfileRegistryTest` e `*ArchitectureRulesTest*`): 96 testes, 0 falhas. Codex real 0.174.0, com credencial inventada em diretório temporário e as linhas exatas do código: respondeu `"id":2`, saiu com 0 e o SHA-1 do `auth.json` não mudou. |
| A05 | Medido: com a variável chamada `Path` (nome padrão do Windows), `System.getenv()["PATH"]` é nulo e `System.getenv("PATH")` não. **Vermelho**: `LOCALAPPDATA com outra caixa expected:<...codex.exe> but was:<null>`. **Verde** (`CodexSignInRenewalTest`, `CodexProfileRegistryTest` e `*ArchitectureRulesTest*`): 98 testes, 0 falhas. O teste do resolvedor fora do Windows e o da orientação por `codexProfileSources` são guardas: passaram de primeira. |

## Problemas em aberto e riscos

- **Renovação aceita não foi medida aqui:** exigiria girar o refresh token real do usuário. A evidência é a da upstream
  (codex-cli 0.162.1, macOS). Que o `cap_sid` siga valendo depois dela também não foi medido.
- Linux não foi medido. Instalação por npm no Windows só oferece `codex.cmd`, recusado: cai na orientação de login.
- A tentativa vive em memória: reiniciar o app permite outra para o mesmo `exp`, e uma falha de rede só é repetida no reinício.

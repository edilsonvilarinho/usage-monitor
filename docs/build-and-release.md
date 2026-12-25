# Build and release

## Local build

| Command | Result |
|---|---|
| `gradlew.bat run` | runs the desktop app |
| `gradlew.bat desktopJar` | executable JAR |
| `gradlew.bat createDistributable` | desktop image in `build/compose/binaries/main/app/Usage Monitor` |
| `gradlew.bat packageInstaller` | NSIS installer, when NSIS is installed |
| `gradlew.bat packageDmg` | macOS only — jpackage does not cross-compile |
| `gradlew.bat generateScreenshots` | regenerates `img/*.png` |
| `gradlew.bat generateTourGif` | regenerates `img/tour.gif` |
| `gradlew.bat generateTerminalMedia` | regenerates `img/terminal.gif` and `img/terminal-pt.gif` (terminal mode, synthetic data) |

`build-with-icon.ps1` is a Windows helper flow: it builds the distributable, applies the icon with
`rcedit`, and calls NSIS by hand.

The app version comes from `build.gradle.kts` and is propagated into the generated
`CURRENT_APP_VERSION` constant. It is never written by hand.

## Distribution formats

`TargetFormat.Exe` (Windows), `Deb` and `Rpm` (Linux), `Dmg` (macOS).

**`Msi` was dropped.** Both Windows installers wrote to the same `%LOCALAPPDATA%\Usage Monitor`, and
the MSI one could never update itself — the auto-updater only accepts the NSIS artifact. The
`upgradeUuid` stays in `build.gradle.kts` because it is the UpgradeCode of the MSI installations that
already exist, and it is how `UsageMonitor.nsi` finds and removes them before installing.

The DMGs ship **without an Apple Developer ID signature**, so Gatekeeper needs a manual override on
first launch.

## CI

| Workflow | Runs |
|---|---|
| `.github/workflows/ci.yml` | Everything on pull request and push to `main`: desktop suite (Windows, plus Linux as advisory), installer and Linux updater scenarios, team server, pricing parity — each only when its paths changed; `ci-ok` aggregates; `test-report` builds the HTML test report |
| `.github/workflows/release-linux.yml` | on `v*` tags: publishes Windows, Linux and macOS artifacts |
| `.github/workflows/codeql.yml` | CodeQL on push to `main`, weekly and manually |
| `.github/workflows/dependabot-automerge.yml` | Dependabot pull requests: turns on auto-merge for minor/patch of `gradle` and `npm_and_yarn` (#496) |

The `changes` job decides which areas the diff touches (`HEAD^1..HEAD` on a pull request, whose
checkout is the merge commit; `before..sha` on push; any git failure means "run everything") and
writes that table to the run summary. A job for an untouched area is skipped at job level, so no
runner starts. `ci-ok` runs always, treats `skipped` as success and `failure`/`cancelled` as failure,
and is the single check branch protection should require. Every test job that runs publishes counts
and slowest classes to `$GITHUB_STEP_SUMMARY`, and `--require` fails it when no XML was produced.

**`main` is guarded by a repository ruleset** (`main`, id 26043016, created 2026-10-28, #496): changes only through a
pull request (no approval required), the `ci-ok` check from the GitHub Actions app (`integration_id` 15368, so a
commit status with the same name from elsewhere does not count), no deletion, no force-push; `strict` off (no forced
rebase on a stale base). The only bypass is the admin role in `pull_request` mode: an admin may merge a PR past the
rules, but nobody pushes to `main` directly — the `gh` token is the owner's, so an agent with it would otherwise
bypass everything. The repository has `allow_auto_merge` and `delete_branch_on_merge` on: a PR opened with
`gh pr merge --auto --merge` merges when `ci-ok` passes and loses its remote branch. Before #496 nothing enforced
`ci-ok` (`branches/main/protection` returned 404, no ruleset). To inspect or change:

```bash
gh api repos/edilsonvilarinho/usage-monitor/rulesets/26043016
gh api repos/edilsonvilarinho/usage-monitor/rules/branches/main --jq '[.[].type]'
```

The scripts in `tools/ci/` have `node:test` tests in `tools/ci/test/`, run by the `ci-scripts` job whenever
`tools/ci/` changes (`node --test "tools/ci/test/*.test.mjs"`, Node 22 for the glob). `tools/ci/ci-incidents.mjs`
counts the incidents of step 5 of the workflow in `CLAUDE.md` (#496): red `ci.yml` runs of the branch, including
earlier red attempts of a re-run (read from `actions/runs/{id}/attempts/{n}`, since `gh run list` only returns the
last attempt), plus local failures recorded with `--local`, kept in `<git-common-dir>/ci-incidents/` so every
worktree of the branch sees them. `cancelled` does not count (it is `concurrency` replacing a run). Exit 3 means the
limit (default 4) was reached.

`dependabot-automerge.yml` (#496) reads `dependabot/fetch-metadata` and runs `gh pr merge --auto --merge` only when
the ecosystem is `gradle` or `npm_and_yarn` **and** the update type is `semver-minor` or `semver-patch` (positive
condition: an unclassified update stays manual). Majors and `github_actions` stay manual, as `dependabot.yml` already
says. GitHub merges once the `main` ruleset sees `ci-ok` green. A merge made with `GITHUB_TOKEN` triggers no `CI` or
`CodeQL` run on `main`; the pull request already ran the suite on its merge commit.

The release is tag-only (#344). The version comes from the tag: `build.gradle.kts` reads
`-PappVersion`, which the release workflow passes, and falls back to
`git describe --tags --abbrev=0` for local builds (`1.0.0` without git or tags, since the Compose
plugin rejects a `0` major at configuration time). There is no version bump commit, so cutting a
release pushes nothing to `main` and triggers no `CI` or `CodeQL` run there.

`verify-version` rejects a tag that is not `vX.Y.Z`, is lightweight, or points outside `main`.
`verify` (Windows `allTests` plus installer scenarios) runs in parallel with the four builds, and
`publish-release` requires both. A manual dispatch with `publish: false` builds and verifies an
existing tag without publishing.

### Gradle cache

The cache comes from `gradle/actions/setup-gradle`, **not** from `setup-java`'s `cache: 'gradle'`.
The latter archives `~/.gradle` with the daemon still alive, and on Windows `tar` dies on the `.lock`
files. Only `main` writes the cache: a cache written from a pull request run is scoped to that PR and
no other run can read it. Tag runs (release) and CodeQL only read: each tag is a new ref, so a cache
written there is never read again, and those writes pushed the repository past the 10 GB limit and
evicted `main`'s cache (#344).

### Parallel test forks

The suite runs in a single fork. `-PtestForks=N` is opt-in and must only be used on a machine with a
warm `~/.skiko`: Skiko unpacks `skiko-windows-x64.dll` with a `Files.move` that fails with
`AccessDeniedException` when another process has already opened the destination. On a clean runner
every fork tries to unpack at once.

**If UI tests are green locally and red in CI, look at `~/.skiko` before you look at the test.**

### Coverage

Kover instrumentation is opt-in via `-Pcoverage`, because it costs 6–7 s per run. CI turns it on in
every run of `desktop-windows`.

```bat
gradlew.bat allTests -Pcoverage
gradlew.bat koverHtmlReport -Pcoverage
```

There is no `koverVerify` and no floor: a threshold calibrated before the baseline existed is a
threshold calibrated in the dark. Baseline as of 2026-08-25: **82.7% of lines**, 52.3% of branches.
On 2026-10-22 (Linux, `usage-monitor-test-report`): **83.0% of lines**, 58.0% of branches; the team
server, measured by v8 since then, at 92.7% of lines and 86.3% of branches.

The team server measures coverage with `npm run test:coverage` (`@vitest/coverage-v8`, opt-in like
`-Pcoverage`); the `server` job runs it instead of `test:ci` (the whole suite took 2.5 s with coverage, measured on a
local Linux machine).

**Diff coverage** (#496): on a pull request, `desktop-windows` and `server` run `tools/ci/diff-coverage.mjs` over
`HEAD^1..HEAD` (the merge commit against the tip of the base, hence `fetch-depth: 2`). It counts the production lines
the PR adds or changes that the report instruments — Kover's `<line nr mi ci>` per `<sourcefile>`, the server's
`lcov.info` (`lcovonly` reporter) — and covered means `ci > 0` / hits > 0, the same criterion as the global `LINE`
counter. Lines outside the report (comments, classes excluded by name) do not count; a PR with no instrumented line
passes. The floor is 90% and the step is **advisory**: exit 1 becomes a `::warning::` and the summary table, any other
exit code (broken script) stays red. Measured before wiring it: PR #495 covered 48 of 80 changed lines (60%), all of
the gap window glue and effects, so a blocking floor would have failed the PR that brought Kotlin to 95%.

```bat
node tools/ci/diff-coverage.mjs --base origin/main --kover build/reports/kover/report.xml
node tools/ci/diff-coverage.mjs --base origin/main --lcov server/coverage/lcov.info
```

### Test report

The `test-report` job assembles the report of the `usage-monitor-test-report` skill from what
`desktop-windows` (JUnit XML plus Kover's `report.xml`) and `server` (JUnit XML plus
`coverage-summary.json`) uploaded: counts by test type and area, coverage per layer, uncovered files,
readiness gates and blind spots. The HTML goes to the `test-report` artifact (14 days) and the gates to
the run summary. It runs whenever the desktop suite ran, red included, and it is **not** part of
`ci-ok`: a failing suite already fails the job that ran it, and a second red check for the same cause
would only repeat it. The generator runs on Linux and is told `--platform win32`, so the header names
the platform the suite ran on, and `--ci`, because a `desktopTest` restored from the build cache
(`FROM-CACHE`, the case in #451 itself) carries the timestamp of the original run, older than the
commit; the cache key covers the inputs, so the result still holds for the commit.

Two rules from #461. A blocking gate (generator exit 1) becomes text in the summary and the HTML is still
uploaded: the step runs under `bash -e`, so the exit code is captured with `|| status=$?`, and only another
code (usage error, crash) turns the step red. And the inputs are downloaded **by artifact id**, never by
name: after `gh run rerun --failed` the run holds one `test-reports` per attempt, and a download by name
returned the first one. `desktop-windows` and `server` expose the id of their upload as a job output; an
empty id skips the download, because an empty `artifact-ids` would download every artifact of the run.

## NSIS installer

Lessons already paid for in this project:

- Use `SetCompressor zlib` at the top of the `.nsi`. A freeze at 99% usually means an LZMA
  compression problem.
- Avoid a blocking `ExecWait` launch in the success path. A freeze on the final screen usually means
  a blocking process.

The installer is per-user with `RequestExecutionLevel user` — no UAC prompt. That is what makes the
silent auto-update swap viable: it extracts to `$INSTDIR.new` and only swaps with two `Rename` calls
on the same volume once the new tree is complete. A successful `Rename` **is** the proof that the
previous process exited; `taskkill /F` is not, and could kill it mid-SQLite-write.

## Auto-update

Off by default. Enabled, it downloads the release in the background, validates the SHA-256 against
the `digest` field of the GitHub API — not the hash published by the workflow, which only serves the
initial installer — and swaps on app exit, or immediately via **Restart and update now**.

| Platform | Supported install | Notes |
|---|---|---|
| Windows | NSIS per-user (`UsageMonitor-Setup-*.exe`) | MSI and manual copies are excluded |
| Linux x64 | user-space `.sh` install in a managed XDG tree | `.deb`/`.rpm` belong to the package manager |
| Linux ARM64 | — | no ARM64 tarball is published |
| macOS | — | no Developer ID, no reliable way to remount the bundle under quarantine |

Each installer sits behind its own build flag and a **minimum target version**: below that floor, the
installed version does not understand the confirmation handshake and the updater would roll back an
update that actually worked.

On Linux, `current` is a **text file holding the version, not a symlink** — `mv -T` is not POSIX. The
script promotes by plain `rename(2)`, relaunches the stable launcher, and waits for a file-based ACK
carrying a token the script generated. Without the ACK in 60 s it rolls back. The log always lands in
`~/.usage-monitor/diagnostics/linux-update.log`.

Progress is reported as **text** ("Downloading 42%"), never an infinite animation — those hang
`waitForIdle` in the component tests.

**Beta channel** (issue #355): Settings → General → "Receive beta updates", off by default. Betas are
`vX.Y.Z-beta.N` tags published as GitHub **prereleases**, never `latest`, so only users in the channel
see them. Cut them with the `usage-monitor-release-beta` skill. Details in
"Decisões de empacotamento e atualização" below.

## Branding

`tools/brand/render_icons.py` generates the PNG, ICO and ICNS of the Gargantua icon with the name
(round I10), described in code with Pillow only. The drawing changes with the *logical* size: the full
name from 96px, the initials U·M from 32 to 64px, the core with its disk at 24px and below. The ICO is
written by hand with one PNG entry per size (16/24/32/48/64/256), because Pillow's ICO writer
downsizes a single image. The windows load `app_icon_window.png` (64px) and the tray
`app_icon_tray.png` (32px); the 512px `app_icon.png` goes to the Linux menu and jpackage. The
`.icns` is only validated in the `build-macos` release job.

## Decisões de empacotamento e atualização

> Movido do `CLAUDE.md` em 2026-09-27 pela skill `usage-monitor-token-cleanup` (#319). O `CLAUDE.md` guarda as regras curtas e aponta para cá; o texto abaixo é o original, com os links relativos ajustados a este diretório.

### Empacotamento

`TargetFormat.Exe` (Windows), `Deb`/`Rpm` (Linux) e `Dmg` (macOS). **O `Msi` saiu**: os dois instaladores de Windows gravavam no mesmo `%LOCALAPPDATA%\Usage Monitor`, e o do MSI nunca poderia se atualizar sozinho — `selectArtifact` só aceita `WINDOWS_NSIS`. O `upgradeUuid` continua no `build.gradle.kts` porque é o UpgradeCode das instalações MSI que já existem, e é por ele que o `UsageMonitor.nsi` as encontra e remove antes de instalar. O jpackage **não faz cross-compile**: o `.dmg` só sai rodando em macOS, por isso o release depende do job `build-macos` (`macos-latest` arm64 + `macos-15-intel` x64) em `.github/workflows/release-linux.yml`. Os DMGs vão sem assinatura Apple — o Gatekeeper exige liberação manual, documentada no README.

**Versão de pacote de uma beta** (issue #355): o plugin do Compose valida `packageVersion` por formato
e recusa `X.Y.Z-beta.N` em três deles — medido com `createDistributable -PappVersion=99.0.0-beta.1`,
que falha na **configuração**: Exe exige `MAJOR.MINOR.BUILD` numérico, Dmg exige versão e build
version numéricas, Rpm proíbe `-`; Deb aceita. Por isso `packageVersion` recebe só o número-base
(`packageBaseVersion`), e Deb/Rpm recebem `X.Y.Z~beta.N` (`linuxPackageVersion`) — o `~` é ordenado
**antes** da estável do mesmo número pelos dois gerenciadores de pacote. A string completa continua
onde é o app que lê: `CURRENT_APP_VERSION`, `/DPRODUCT_VERSION` do NSIS (nome do `Setup.exe`,
`DisplayVersion` e recibo), tarball e nome dos assets publicados. Conferido na imagem gerada:
`Usage Monitor.cfg` com `-Djpackage.app-version=99.0.0` e `CURRENT_APP_VERSION = "99.0.0-beta.1"`.
O `Setup.exe` beta não foi gerado nesta máquina (sem NSIS); quem o prova é o job `build-windows`.

**Confiança TLS do sistema** (`SystemTrustStore.kt`, issue #325): o `HttpClient(OkHttp)` usa um `X509TrustManager` composto — `cacerts` da JVM primeiro, repositório do sistema depois (`Windows-ROOT` no Windows, `KeychainStore` no macOS). Antivírus que inspecionam HTTPS (Kaspersky, ESET) reassinam o tráfego com uma CA instalada no repositório do Windows, e o runtime empacotado só conhecia o `cacerts` embarcado. **`jdk.crypto.mscapi` entra no `modules(...)` só no build Windows**: medido, o runtime da v41.1.0 instalado declarava `MODULES="… java.sql jdk.crypto.ec"`, sem ele — `Windows-ROOT` nem existia no app —, e o módulo só existe no JDK do Windows, então sem a condição o jlink do Linux/macOS falharia. Repositório do sistema que não carrega devolve `null`, e o cliente fica com o padrão da JVM. Linux continua só com o `cacerts`: não existe um repositório único entre distribuições. A validação de ponta a ponta exige máquina com antivírus inspecionando HTTPS e não foi feita.

Auto-start (`AutoStartManager`): registro `Run` no Windows, `.desktop` no Linux, LaunchAgent (`~/Library/LaunchAgents/com.usagemonitor.app.plist` + `launchctl`) no macOS. O enum `Platform` é exaustivo em três `when` do arquivo — valor novo quebra a compilação nos três.
- **A entrada carrega `--autostart`** (`StartupOrigin`), porque o processo lançado pela chave `Run` e o lançado pelo atalho têm o mesmo pai — o Explorer — e sem o argumento são indistinguíveis. O **nome** do valor não muda: é por ele que `isWindowsAutoStartEnabled` decide se a inicialização está ligada. `ensureAutoStartCommandCurrent()` migra por baixo quem já tinha a entrada sem o argumento; entrada **ausente não migra**, senão ligaria a inicialização de quem a desligou.
- **O Agendador de Tarefas foi medido e recusado** (`docs/planos/arranque-no-logon-execucao.md`, A05): `schtasks /Create /SC ONLOGON` devolve `Acesso negado` a processo não elevado, com e sem `/RU`. O instalador roda com `RequestExecutionLevel user` e o app roda não elevado — nenhum dos dois criaria a tarefa. Os ~40 s entre o logon e a janela são a fila que o Explorer serializa, não custo do app.

Arranque e segunda instância (`SingleInstanceGuard`, `FocusRequestChannel`, `StartupDiagnostics`): com o app já de pé, a segunda instância **não pode sair calada** — clicar no atalho sem nada acontecer é indistinguível de "o app não abre", e foi o que fez o autostart ser dado como quebrado numa máquina em que ele nunca deixou de disparar. Ela deixa um pedido em `~/.usage-monitor/focus.request` e a instância viva o atende por `restoreMainWindow`, o **mesmo** caminho do item "Abrir" da bandeja.
- **Arquivo e não socket:** socket em loopback dispara o prompt do Firewall no primeiro arranque, e pedir permissão de rede para focar a própria janela é pior que o defeito. O carimbo vai no **conteúdo**, não em `lastModified`, que depende da granularidade do sistema de arquivos. Pedido sobrado de sessão anterior não é atendido — a janela saltaria sozinha no arranque.
- **`activateWindow` alterna `alwaysOnTop` (`false → true → valor anterior`), e não "liga se estiver desligado".** Medido: com o sinalizador já ligado, atribuir `true` de novo não reordena nada e a janela continua atrás da que a cobre — exatamente o caso de quem usa "manter sempre visível". `toFront()` sozinho não vence o bloqueio de primeiro plano do Windows: ele só pisca o botão na barra.
- **O registro de arranque é sempre ligado** (`~/.usage-monitor/diagnostics/startup.jsonl`), ao contrário dos recorders de créditos e do Codex, que são opt-in por variável de ambiente. Aqueles gravam corpo de resposta a cada coleta; este grava uma linha por arranque, com corte por contagem. Diagnóstico que exige variável configurada **antes** do fato não serve para investigar o boot que já passou. `FOCUS_REQUEST_SERVED` existe para separar "o pedido nunca foi lido" de "foi lido e a janela não subiu", que são defeitos em lugares diferentes.

**Log passivo e `--diagnostics`** (issue #416; plano [`log-passivo-416-execucao.md`](planos/log-passivo-416-execucao.md)): a #416 chegou com uma captura de tela e nada mais, porque coletar diagnóstico dependia da interface — que era o defeito.
- **`~/.usage-monitor/diagnostics/app.log`** (`AppLogFile`): JSONL com nível, origem, thread e, em falha, classe, pilha (25 quadros) e causas. Recebe toda falha não tratada (`CrashHandler`, com origem `edt`/`coroutine`/`thread`), todo `recordFailure` da trilha, o `stderr` do processo (`StderrCapture`, sem quadros de pilha, teto de 60 linhas/min), o EDT parado por 5 s com a pilha dele (`EdtWatchdog`) e o que o sistema fez com a janela da HUD (`HudWindowFacts`: posição pedida × obtida, translucência, render API). Mensagem pela fábrica da trilha: caminho, e-mail e segredo redigidos. Rotação por tamanho (1 MB × 3), escrita síncrona sob lock do processo — a linha de quem está caindo não pode ficar numa fila.
- **Falha de coroutine e do EDT chega ao handler default** (medido em `UncaughtExceptionRoutingTest`): nenhum escopo instala `CoroutineExceptionHandler`, e o último recurso do kotlinx entrega a falha à thread. Por isso o registro mora no `CrashHandler`, e um handler por escopo **desviaria** a falha dele. A origem `coroutine` é lida da suprimida `DiagnosticCoroutineContextException`, classe interna do kotlinx presa pela sonda.
- **`--diagnostics`** roda antes da instância única e do Compose: empacota uma **lista fechada** de arquivos (os recorders de créditos/Codex e a captura de tela da queda ficam fora), redige cada linha e junta `environment.txt` medido na hora (XDG, translucência, bandeja). Saída no idioma do app desde a #439 (era inglês/ASCII, porque o console do Windows corrompe acento): o `TerminalConsole` escreve sem acento quando a saída não é UTF-8.

**Linha de comando** (issue #418; plano [`comandos-cli-418-execucao.md`](planos/comandos-cli-418-execucao.md)): `-h`/`--help`, `-v`/`--version`, `--diagnostics` e `--locale <pt|en>`. Da lista do `code --help` da issue, entrou só o que tem análogo; diff, merge, goto, janela nova e afins são operações de editor ou contrariam a instância única. `--user-data-dir` foi para a #419.
- **`parseCommandLine` (`CommandLine.kt`) é o dono do `argv`.** Opção de leitura vence ação (`--help --diagnostics` não grava zip). Opção desconhecida vira aviso no `stderr` e no `app.log`, **sem impedir a abertura**: a chave `Run` antiga ou o launcher de outra plataforma não podem deixar o app sem abrir. Valor inválido em pedido explícito (`--locale xx`) sai com código 2. `--autostart` fica fora da ajuda: é a marca da chave `Run` para o registro de arranque.
- **`usage-monitor.exe` no Windows.** O exe do jpackage é do subsistema GUI. Medido na S0: chamado do PowerShell, volta em 10 ms sem texto e sem código de saída; pelo `cmd`, espera, mas o texto some. `windows { console = true }` do Compose vale para o launcher **principal**, e ligado abriria console no atalho e no autostart. Por isso o `prepareInstallerFiles` grava um segundo launcher: o `jpackageapplauncher.exe` do **mesmo** JDK do `createDistributable` (lido pelo `jrt:` do `compose.desktop.application.javaHome`), com uma cópia do `.cfg` principal. O launcher acha o `.cfg` pelo próprio nome. Ele não tem ícone nem recurso de versão.
- **Abrir o app nunca fica no launcher de console.** Sem opção de ação, ele relança `Usage Monitor.exe` destacado e sai (`ConsoleLauncher`). Preso ao console, fechar o terminal levaria o app junto, e `AutoStartManager`/`WindowsInstallOriginResolver` leem `jpackage.app-path`: a chave `Run` passaria a apontar para um exe que abre console no login.
- **`--locale` nunca é gravado.** `LanguageSelection` é o dono único do idioma efetivo, porque exportação, bot do Telegram e mensagens das Configurações leem o idioma fora da composição. Escolher um idioma nas Configurações grava e encerra o override. Com o app já aberto, o processo novo sai pelo pedido de foco e o `--locale` não tem efeito (a ajuda diz isso).
- **`PATH` do usuário.** O instalador (em `Unicode true`) acrescenta a pasta de instalação ao fim de `HKCU\Environment\Path` quando ela não está em nenhuma posição; a desinstalação tira toda entrada igual a ela e deixa as demais byte a byte. **O valor nunca passa por uma string do NSIS** (1024 caracteres no build oficial; maior, o `ReadRegStr` devolve vazio e a regravação apagaria o PATH): `RegGetValueW` lê para um buffer do plugin System, a varredura (`StrChrW`, `CompareStringOrdinal` sem caixa) e a recomposição (`RtlMoveMemory`, `lstrcatW`) são feitas ali, e `RegSetKeyValueW` grava `REG_EXPAND_SZ`. Até a #464 o valor acima de 1024 era recusado, e um PATH comum de 1051 caracteres ficava sem a entrada; o build "large strings" (teto 8192, zip fora do `choco`) e PowerShell chamado pelo instalador foram recusados. Teto agora é o do Windows, 32767 caracteres: valor final acima disso, leitura com erro ou valor que cresceu entre as duas leituras não são tocados. Quem termina com `;` continua assim. O `PATH` do sistema não é tocado. Cenários S10–S15 do `Invoke-UpdateScenarios.ps1`; planos em [`planos/instalador-path-cli-execucao.md`](planos/instalador-path-cli-execucao.md) e [`planos/path-usuario-longo-464-execucao.md`](planos/path-usuario-longo-464-execucao.md).

**Modo terminal: ver o uso** (issue #439; plano [`modo-terminal-uso-439-execucao.md`](planos/modo-terminal-uso-439-execucao.md); design system em [`design-system/cli/`](design-system/cli/readme.md)): `status`, `check`, `wait` e `statusline <claude-code|tmux>`.
- **O terminal só lê.** A leitura pronta é o `dashboard-cache.json` que o app já grava a cada coleta, pelo mesmo data source e mapper que reidratam a HUD; limiares e idioma vêm das preferências. Nenhuma requisição, nenhuma renovação de OAuth: coletar sem o app é a #440.
- **App aberto se sabe tomando e soltando a trava** (`SingleInstanceGuard.isHeld`), que não guarda conteúdo. Para o app que abrir exatamente nesse instante não sair como segunda instância, o arranque tenta a trava 3 vezes, 50 ms entre elas (`acquireAtStartup`).
- **Índice de sessões em somente leitura** (`LocalCliSessionMetricsReader`): abrir pelo data source roda o schema, e a linha de status roda a cada mensagem, talvez numa versão diferente da do app que escreve no mesmo arquivo.
- **Linha de status do Claude Code:** conta pelo diretório de configuração (`CLAUDE_CONFIG_DIR`, senão o pai de `projects` no transcript) comparado pelo caminho **canônico** — no Silverblue `/home` é link para `/var/home`, e a comparação literal não casava. Sai sempre com 0. Medido pelo launcher empacotado: 0,54 s (`status`: 0,39 s).
- **tmux:** cor no formato `#[fg=#RRGGBB]`, nunca ANSI; `#` do texto vira `##`. Conferido num tmux real por `script`.
- **`--json` é contrato** (`version` 1, `snake_case`, lista plana `quotas` com `id` estável `fonte[:conta]:cota`); em saída não UTF-8, o não ASCII vira `\uXXXX`.
- **Idioma:** toda a saída de terminal segue o app, inclusive `--help` e `--diagnostics`; console não UTF-8 recebe texto sem acento e glifos ASCII. Erros de uso seguem em inglês (nascem antes da leitura do idioma).

**Modo terminal: `status --watch`** (issue #453; plano [`status-watch-453-execucao.md`](planos/status-watch-453-execucao.md)): a tabela do `status` aberta num painel, redesenhada a cada 15 s (`--interval`, piso de 5 s) até o Ctrl+C.
- **`--watch`, e não `--attach`** (nome do pedido): `attach` dá a entender que se conecta a um processo já rodando, como o `tmux attach`.
- **Sem JLine, sem tela alternativa e sem modo cru**: o comando não lê tecla. Cursor escondido e quebra automática de linha desligada (DECAWM) enquanto roda; o Ctrl+C sai com 130 e o shutdown hook devolve os dois. O último quadro fica na tela.
- **`--json` e `--max-age` não combinam** com `--watch` (erro de uso): são contrato de quem roda uma vez. Sem terminal (pipe, `TERM=dumb`), sai com 1 e diz o que usar, como o `tui`.

**Modo terminal: configurar e servidor sem tela** (issue #440; plano [`modo-terminal-configuracao-servico-440-execucao.md`](planos/modo-terminal-configuracao-servico-440-execucao.md)): `setup`, `config`, `sources`, `keys`, `accounts`, `telegram`, `team`, `web`, `alerts`, `update` e `service`.
- **Um motor** (`CollectorEngine`, sem Compose; o `ArchitectureRulesTest` cobra): o app é o motor mais as telas, e `service run` é só o motor, com `java.awt.headless`. Quem segura a trava se registra em `collector.json` (app ou serviço), e a leitura diz "pelo serviço".
- **Um escritor** (D1): com coletor vivo, configurar vira pedido em `control/` (permissão só do dono, tirado por `rename` atômico, respondido em `replies/`), aplicado pelo mesmo `ConfigApplier` das Configurações e do bot; sem coletor, o terminal aplica direto nos arquivos. Sem resposta em 10 s, o pedido é recolhido e nada muda. Depois de aplicar, `flush` das preferências: no Linux o `java.util.prefs` só iria ao disco em 30 s.
- **Segredo** (D5): chave de API, token do bot, chave do time e senha do proxy só pela entrada, sem eco; como argumento é erro de uso. Os tipos que levam segredo escondem o `toString`. Exceção: `web token --show`, a pedido explícito.
- **Serviço só no Linux** (D3, #340): unit do usuário no systemd (`Restart=on-failure`, `SuccessExitStatus=143`), que pela árvore do script chama o launcher estável; recusado fora da raiz padrão (#419). `service status` lê o `collector-health.json` que o motor grava a cada 30 s.
- **Pacote** (D4): o mesmo `.deb`/`.rpm` serve ao servidor. Medido: o `.deb` puxa 151 pacotes de bibliotecas gráficas, mas nenhum servidor gráfico; sem `libGL`, `libX11` e `fontconfig` o motor roda e o bot manda texto no lugar da imagem (`TelegramImageSupport`). O app sem tela diz o que fazer e sai, em vez de ficar parado.
- **Registro de avisos** (`alerts.jsonl`): o coletor grava cada aviso que sai, com o destino (bandeja só no app, Telegram com conversa pareada).

**Modo terminal: modo interativo** (issue #441; plano [`modo-terminal-tui-441-execucao.md`](planos/modo-terminal-tui-441-execucao.md)): `usage-monitor tui`, seis abas (a 6, Análise, veio com a #463; o comando `analysis` também).
- **Desenho é função pura** (`TuiScreen`); JLine só para o terminal. Bancos em somente leitura (`SqliteConnectionManager(readOnly = true)`), nunca o view model.
- **Rede só em dois lugares:** a aba Time (o `GET` do time; presença e desvio de relógio vêm do coletor) e a aba 5, que roda os comandos da 4.3 por `TerminalConfigRunner.output` — nunca regra própria de gravação.

**Raiz de dados por execução — `--user-data-dir`** (issue #419; plano [`user-data-dir-419-execucao.md`](planos/user-data-dir-419-execucao.md)): isola dados para teste e segundo perfil, em paralelo com a instância padrão. Não é instalação portátil: as preferências continuam no registro, num nó próprio.
- **`AppDataDirectory` é o dono de `~/.usage-monitor`.** As 22 montagens de caminho derivam dele, e o `ArchitectureRulesTest` proíbe o literal fora do dono. A raiz é configurada uma vez no `main()`; configurar depois da primeira leitura lança, para uma execução nunca ficar dividida entre duas pastas.
- **Três escopos.** Dados (credenciais do app, bancos, diagnóstico) e instância (`app.lock`, `focus.request`) seguem a raiz, e por isso duas raízes rodam em paralelo, cada uma com o próprio foco. Instalação (`update-receipt.properties`, `update-ack`, `updates/`, `linux-update.log`) fica sempre na raiz padrão, porque o NSIS e o updater do Linux usam caminho fixo.
- **Preferências:** a raiz padrão continua em `com.usagemonitor`; outra raiz usa o nó **irmão** `com.usagemonitor.data.<16 hex do SHA-256 do caminho canônico>`, porque `removeNode` apaga a subárvore. Pedir a própria pasta padrão não cria nó novo.
- **Atualização e autostart desligados fora da raiz padrão.** O instalador, o updater e a chave `Run` relançam sem argumentos, e a instância voltaria na pasta padrão. O controlador nasce sem instalador e responde `ISOLATED_DATA_ROOT` (exceção declarada ao enum, como `UNSUPPORTED_ARCHITECTURE`). O efeito de arranque não lê nem reescreve a entrada de inicialização, que antes era **reescrita no arranque sem clique** (`ensureAutoStartCommandCurrent`). O tooltip da bandeja começa por `Usage Monitor (<pasta>)`.
- **O `usage-monitor.exe` relança com o caminho absoluto**: o exe GUI sobe com outro diretório de trabalho.
- **Riscos não medidos:** duas instâncias renovando ao mesmo tempo o OAuth do Claude Code (credencial compartilhada); `web-access.json` copiado com a mesma porta; `team.json` copiado com o mesmo `device_id`; nós de raízes apagadas ficam no registro.

**Atualização automática** (`desktopMain/update/`; planos
[`atualizacao-automatica-windows-execucao.md`](planos/atualizacao-automatica-windows-execucao.md)
e [`atualizacao-automatica-linux-execucao.md`](planos/atualizacao-automatica-linux-execucao.md)):
interruptor "Atualização automática" nas Configurações → Sistema, desmarcado por padrão
(`autoUpdateEnabled` em `PreferencesSettings`). Ligado, baixa a release em segundo plano, valida o
SHA-256 contra o `digest` da API do GitHub (não o hash publicado no workflow, que serve só ao
instalador inicial) e troca ao fechar o app — ou pelo botão "Reiniciar o app e atualizar".
**Todo texto que manda reiniciar diz o que reinicia** (issue #274): "Reiniciar e atualizar agora"
era lido como reiniciar o computador. Os avisos em prosa nomeiam o Usage Monitor; o **rótulo** da
ação diz "o app" (`UPDATE_RESTART_ACTION_PT`/`_EN`), porque a faixa é de uma linha e quem cede
espaço é o título — com o nome inteiro o rótulo ia de ~209dp a ~281dp e o título sumia numa janela
de 400dp. A ajuda cita a constante em vez de copiar o texto, e `HudNotchTextFitTest` mede frase e
ação contra as linhas que o balão da engrenagem reserva.
`rememberAutoUpdateController` (`AutoUpdateController.kt`) escolhe **um** instalador por plataforma —
`WindowsAppUpdateInstaller` ou `LinuxAppUpdateInstaller` — cada um atrás da própria flag de build
(`AUTO_UPDATE_SHIPPED`, `LINUX_AUTO_UPDATE_SHIPPED`, **as duas em `true` desde a v38.0.1**) e de um
piso de versão-alvo (`MIN_UPDATABLE_TARGET_VERSION` / `MIN_LINUX_UPDATABLE_TARGET_VERSION`): abaixo do
piso a versão instalada não reconhece o mecanismo de confirmação, e o instalador desfaria uma
atualização que funcionou. macOS fica em `UNSUPPORTED_PLATFORM` (sem Developer ID, sem caminho
confiável de remontar o bundle sob quarentena) e Linux ARM64 em `UNSUPPORTED_ARCHITECTURE` — exceção
declarada à regra de não criar valor novo em enum existente, porque há **um** `when` exaustivo sobre
`AppUpdateSupport` e o erro de compilação garante que o texto novo existe.
- **Windows**: só a instalação pelo NSIS per-user, sem UAC (`RequestExecutionLevel user`) — é o que
  torna a troca silenciosa viável; MSI e cópia manual ficam com o interruptor desabilitado. O
  instalador extrai para `$INSTDIR.new` e só troca por dois `Rename` no mesmo volume quando a árvore
  nova está completa: falha antes do primeiro deixa `$INSTDIR` intacto, e o `Rename` bem-sucedido **é**
  a prova de que o processo anterior saiu — não `taskkill /F`, que mataria no meio de uma escrita do
  SQLite.
- **Windows, processo recusado** (issue #756; plano
  [`atualizacao-windows-relanca-756-execucao.md`](planos/atualizacao-windows-relanca-756-execucao.md)): a atualização
  não pode terminar sem app rodando. `Setup.exe` que não abre: o app grava `failed`/`setup-launch-refused` e religa a
  versão instalada. App novo que não abre: o backup só sai **depois** do `Exec` bem-sucedido em `.onInstSuccess`; se ele
  falhar, a versão anterior volta com o `DisplayVersion` dela, o recibo vira `failed`/`new-version-launch-refused` e o
  instalador sai com 3. Versão com um desses motivos não é tentada na saída comum, senão fechar o app o reabriria para
  sempre; "Reiniciar o app e atualizar" tenta de novo. "Abriu" é o `CreateProcess` aceito: app que cai logo depois não é
  detectado. Cenário S16 do `Invoke-UpdateScenarios.ps1`.
- **Linux**: só a instalação `.sh` user-space em árvore XDG gerenciada (marcador
  `.usage-monitor-managed` **e** executável em execução dentro de `versions/`); `.deb`/`.rpm` e cópia
  manual ficam com o motivo na tela. `current` é arquivo de texto com a versão, não symlink — `mv -T`
  não é POSIX —, o script promove por `rename(2)` puro e relança o launcher estável
  (`~/.local/bin/usage-monitor`), que espera um ACK em arquivo (token gerado pelo script, não carimbo
  de tempo) antes de gravar `status=success`; sem ACK em 60s, desfaz. Log sempre em
  `~/.usage-monitor/diagnostics/linux-update.log`. A ativação real (A14) só veio depois de dois
  defeitos achados numa Bazzite/rpm-ostree real e não previstos no plano: origem `UNMANAGED` por
  comparar caminho não canonicalizado contra symlink do ostree, e o processo relançado herdando o
  `LD_LIBRARY_PATH` da versão anterior e morrendo antes de `main()` — os dois só apareceram medindo ao
  vivo, não lendo o código.
- Nenhuma animação infinita para o progresso — é **texto** ("Baixando 42%"), pelo motivo de sempre
  (`waitForIdle`). `AppUpdateUiState` é `sealed interface`, não enum: valor novo ali é erro de
  compilação nos `when`, e portanto visível.

**Novidades da versão** (`ReleaseNotes.kt` + `ReleaseNotesController.kt`; issues #74 e #127): a janela
que diz o que mudou depois de uma troca de versão. **O gatilho é `CURRENT_APP_VERSION` diferente da
marca `releaseNotesSeenVersion`, nunca o recibo do instalador.**
- **O recibo perde a corrida no Linux, sempre.** No Windows o NSIS o grava **antes** de relançar o
  app; no Linux o `linux-updater.sh` só o grava **depois do ACK**, que é escrito pelo app novo já em
  execução — quando ele lê o arquivo, ele ainda descreve a atualização anterior. A ordem do script é a
  correta: antes do ACK ainda pode haver rollback. Com o recibo como condição, a janela nunca aparecia
  no Linux, em instalação manual (`.exe` sem `/UPDATE`, `.sh`, `.deb`, `.rpm`) nem no macOS, que não
  tem instalador automático e portanto nunca teve recibo.
- **Marca ausente não é uma situação só.** Sem recibo no disco é instalação nova e fica em silêncio —
  "novidades" para quem não tem versão anterior não descreve mudança nenhuma. **Com** recibo é máquina
  que já atualizou alguma vez, e abre: sem esse ramo, quem foi atingido pela #127 (e que por definição
  nunca chegou a marcar nada) só veria a janela uma versão depois de a correção sair.
- **Retrocesso marca em silêncio**, e não é caso hipotético: no `health-timeout` do updater do Linux o
  app novo chega a abrir a janela e a gravar a marca antes de o script desistir e restaurar a versão
  anterior. É esse ramo que reescreve a marca para baixo; sem ele as novidades daquela versão ficariam
  perdidas para sempre. Ele cobre também "mesma versão escrita de outro jeito" (`38.0.2` × `38.0.02`),
  que a igualdade textual não pega.
- **`MARK_SEEN_ONLY` não vai à rede.** Pedir ao GitHub a release de uma versão que não vamos anunciar é
  requisição gasta por nada — e é o contador de chamadas, não a janela ausente, que o teste afirma.
- A ordenação de versões tem **um dono**, `domain/entity/AppVersionComparison.kt`, e expõe o **sinal**:
  é ele que separa atualização de retrocesso, e retrocesso não é "não atualizou".
- O recibo continua vivo para outras duas coisas: a linha "Última atualização" das Configurações e a
  poda do artefato aplicado (`shouldDiscardUpdateArtifacts`).

**Canal beta** (issue #355; plano [`releases-beta-355-execucao.md`](planos/releases-beta-355-execucao.md)):
interruptor "Receber versões beta" em Configurações → Sistema, logo abaixo da atualização automática,
desmarcado por padrão (`receiveBetaUpdates` em `PreferencesSettings`). Independe da atualização
automática: sem ela a beta só é anunciada.
- **Quem não optou está protegido pelo GitHub, não pelo app.** A beta é a tag `vX.Y.Z-beta.N`,
  publicada pelo workflow com `prerelease: true` e `make_latest: false`. Fora do canal o app lê
  `/releases/latest`, que a API nunca responde com prerelease — e isso vale também para as versões do
  app anteriores ao canal, que não sabem que ele existe. Beta publicada como Latest é incidente: todo
  usuário passaria a recebê-la.
- **Dentro do canal**, `fetchGitHubReleases` lista `/releases?per_page=20`, descarta rascunho e oferece
  a maior versão acima da atual. Com o feed sobrescrito (`USAGE_MONITOR_UPDATE_FEED_URL`) a listagem não
  existe e o feed único vale para os dois canais.
- **Ordenação SemVer em `AppVersionComparison.kt`**, ainda dono único: `42.0.0-beta.1 < 42.0.0-beta.2 <
  42.0.0`. Antes o sufixo era descartado e as três comparavam iguais — a `beta.2` nunca seria oferecida a
  quem estava na `beta.1`, nem a estável a quem estava na beta, e as novidades da estável cairiam em
  marca silenciosa. O sufixo só conta com núcleo numérico legível: `sem-numero` continua comparando
  igual a uma versão vazia (falha fechado).
- **Desligar o canal não faz downgrade**: o repositório nunca oferece versão menor que a em execução, e
  quem está numa beta fica nela até sair uma estável maior. Alternar o interruptor reconsulta na hora
  (`startBetaChannelWatcher`), sem esperar o poll de 10 minutos.
- **O Linux aceita só o sufixo `-beta.N`** (`isValidLinuxVersionName` e `linux-updater.sh`): o valor vira
  nome de diretório, e abrir para qualquer identificador de pré-lançamento abriria caminho para `/` e
  `..`.
- **Destaque**: banner, balão da HUD, janela de novidades e rodapé dizem "beta" em **texto**; novidades e
  rodapé levam ainda o selo `BetaReleasePill`. No balão da HUD o número desce para o detalhe — a linha
  curta tem largura fixa e `42.10.10-beta.12` não cabe ao lado do estado (`HudNotchTextFitTest`).
- **Notas de release**: a estável difere da estável anterior (lista a série beta inteira); a beta difere
  da tag anterior, beta ou estável. Ordem com `versionsort.suffix=-` — sem ele o git põe a beta depois da
  estável do mesmo número.
- **Publicação**: skill `usage-monitor-release-beta`. A estável segue na `usage-monitor-release`, e a
  versão-base dela e de `lastReleaseTagVersion()` ignora tags beta (`--exclude "*-beta*"`).
- **Release nasce rascunho** (#582): o `release-linux.yml` cria a release com `draft: true`, espera todo
  asset ter `state: uploaded` e `digest` `sha256:` (até 150 s, pelo id, porque rascunho não responde em
  `/releases/tags/{tag}`) e só então publica com `gh release edit --draft=false`, com `--prerelease`/`--latest`
  conforme o canal. Publicada antes, a v42.3.0-beta.2 ficou 9 s pública sem o `.exe`, e o app registrou
  "download falhou". No app, release sem artefato verificável para a plataforma
  (`AppUpdateInstaller.hasInstallableArtifact`) fica `Available`, sem `Failed` nem backoff.
- **Ciclo de vida, todo pela skill** (`patch|minor|major`, `next`, `promote`, `withdraw`, `restore`):
  - *Não existe "mover a beta para a main"*: a tag já aponta para um commit da `main`. **Promover** é
    publicar a estável `vX.Y.Z` da série aberta como tag e build **novos** — nunca editar a release beta
    para estável/Latest, porque os binários dela se chamam `X.Y.Z-beta.N` (`CURRENT_APP_VERSION`,
    instalador, recibo).
  - **Corrigir** uma beta ruim é seguir em frente: `next` publica `beta.N+1`, que alcança inclusive quem
    ficou na ruim.
  - **Retirar** é esconder a release como rascunho (`gh release edit --draft=true`): o app ignora
    rascunho e a API anônima não o mostra; `restore` desfaz com `--draft=false --prerelease
    --latest=false`. Quem já instalou **fica** na beta (sem downgrade) até chegar versão maior. Apagar
    release ou tag fica fora da skill: não ganha nada sobre o rascunho e perde o registro; nome de tag
    retirada nunca é reusado.

**Ajuda dentro do app** (`presentation/ui/help/` + `desktopMain/help/HelpMediaPlayer.kt` +
`desktopMain/presentation/ui/HelpWindow.kt` + `src/desktopMain/resources/help/*.gif`; issue #184,
plano [`modal-de-ajuda-184-execucao.md`](planos/modal-de-ajuda-184-execucao.md)): dezessete tópicos
(doze até a #411, que somou contas, análise da sessão, comparação, bot do Telegram e HUD no
navegador — **exceção aprovada** à regra de não crescer enum, porque o único `when` exaustivo sobre
`HelpTopic` é o do catálogo; entradas em `HelpCatalogPt.kt`/`HelpCatalogEn.kt`, um `val` por tópico)
com o que cada funcionalidade faz, **como ativá-la** e uma demo animada dela. Fora do app o produto
já estava documentado no README; dentro dele não havia porta nenhuma, e as funcionalidades que
precisam ser **ligadas** (HUD, somente cards, alertas, atualização automática, time, orçamento) só
eram descobertas por acidente.
- **O catálogo é `CliSessionsGlossary` com outro assunto**: enum de tópicos, `readingOrder` e
  entradas PT/EN em `presentation/ui/`. Os passos de ativação citam o **rótulo real** do controle,
  lido do código; trocar o rótulo na tela sem trocar aqui manda o usuário procurar um botão que não
  existe. Os `when` exaustivos não pegam isso — pegam a entrada faltando, não a entrada errada —, e
  por isso os testes afirmam que todo tópico tem os dois idiomas e pelo menos um passo.
- **Compose não anima GIF; o `Codec` do Skia anima.** `frameCount`, `getFrameInfo(i).duration` e
  `readPixels(bitmap, frame, priorFrame)` já estão no classpath (skiko 0.8.18). `priorFrame` é
  **otimização, não correção**: sem ele o codec refaz a cadeia de quadros requeridos a cada tique, o
  que num GIF delta é trabalho quadrático. O quadro publicado é **cópia imutável dos bytes**
  (`readPixels` → `installPixels`), porque `Bitmap.asComposeImageBitmap()` embrulha o mesmo bitmap e
  escrever o quadro seguinte por cima mutaria a imagem que já está na tela, sem invalidar nada.
  **`Bitmap.makeClone()` compartilha os pixels** e reprova o teste de imutabilidade; e
  `Image.makeFromBitmap(...).toComposeImageBitmap()`, o caminho anterior, redesenha o quadro por um
  `Canvas` a ~59 ms por quadro — 35 s de suíte num teste só (issue #295).
- **O laço só roda com `AppMotionPolicy.continuous`.** Com "Reduzir animações" a demo fica no
  primeiro quadro (plano `boas-praticas-377`, C4): o laço ignorava a política e animava mesmo com a
  preferência ligada.
- **O laço de quadros mora em `desktopMain`, nunca no composable de conteúdo.** É essa separação que
  deixa `HelpContent` exercitável: animação infinita trava o `waitForIdle` dos testes de componente.
  Pela mesma razão o tópico selecionado é hasteado — quem carrega a demo é o tocador, que precisa
  saber qual está na tela.
- **As demos são gravadas em 1000×420, a largura de uma janela real**, e não no tamanho da faixa do
  modal: as telas deste app têm orçamento de coluna de ~1000dp, e gravá-las estreitas mostraria um
  layout que o app não tem. Reduzir a gravação pela metade tornaria ilegível justamente o rótulo que
  ela aponta. Por isso a janela nasce em 1180×780dp. `gradlew.bat generateHelpMedia` regenera todas,
  pelo mesmo motor de `img/tour.gif` (`SceneRecorder`, extraído do gerador do tour).
- **A faixa da demo é teto, não altura fixa.** Medido no app, numa área útil de 1280×752 com a escala
  em 115%: os 420dp fixos deixavam a seção "Como ativar" abaixo da dobra — que é a pergunta que a
  tela existe para responder. Ela cede até 55% da área rolável, e quem encolhe é a demo, que o `Fit`
  mantém inteira; a seção que sai da vista não tem como se encolher.
- **Mídia ausente não esconde o texto.** Recurso que não veio na instalação vira estado vazio com a
  frase dizendo isso, e descrição e passos continuam: a demo ilustra o tópico, não é o tópico.
- **Três portas — rodapé, bandeja e `F1`** —, o mesmo desenho do modo somente cards e da barra HUD: o
  rodapé é a porta óbvia e é a primeira coisa que esses dois modos escondem.
- **O que os testes não pegam, o olho pegou.** Quatro defeitos vieram de olhar o quadro gerado e de
  abrir o app: o ponteiro sintético não estava sendo composto e as demos mostravam a tela reagindo
  sozinha; o deslocamento passava do fim do conteúdo; a demo de modos de janela desenhava o HUD por
  cima dos cards e as duas exibições se misturaram; e a grade de cards, fora de um contêiner rolável,
  é ancorada pelo centro e o quadro começava no meio de um card. `HelpMediaResourcesTest` cobre o que
  dá para afirmar por teste: todo `mediaId` resolve no classpath, decodifica, e **muda de um quadro
  para o outro** — foi ele que reprovou a demo de presença, que tinha saído parada.

## CI e testes — decisões

**Telas antes e depois** (issue #651; plano [`telas-antes-depois-651-execucao.md`](planos/telas-antes-depois-651-execucao.md)): em PR que toca o desktop, o job `screen-diff` gera as
capturas da base e do PR no mesmo runner e publica a tabela no resumo e o artefato `screen-diff` (`index.html`). Cobre as 17
cenas do `generateScreenshots` e o `hud.gif`; tela sem cena não é vista. Informativo, fora do `ci-ok`.

**App real gravado** (issue #652; plano [`app-real-no-ci-652-execucao.md`](planos/app-real-no-ci-652-execucao.md)): o workflow manual `real-app.yml` instala uma tag (ou
compila `source`), abre com `--user-data-dir`, conta sintética e rede bloqueada, e reprova a HUD que abre sem entrada
(`tools/ci/hud-pulses.mjs`). Prova: `v42.3.0-beta.15` 5/5 reprovada, `beta.16` e `source` 5/5 aprovadas. Fora do `ci-ok`.

**`desktop-linux` bloqueia o merge** (issue #649; plano [`linux-bloqueia-merge-649-execucao.md`](planos/linux-bloqueia-merge-649-execucao.md)): em 150 runs desde
2026-10-28, o Linux reprovou sozinho em 2, por 3 testes instáveis e nenhum defeito de produto confirmado. Um vinha da
disputa da trava do `java.util.prefs` entre os forks; dois, de ler o estado antes da publicação. Fora do Windows os
testes usam `InMemoryPreferencesFactory`; no Windows continua o registro.

> Movido do `CLAUDE.md` em 2026-09-27 pela skill `usage-monitor-token-cleanup` (#319). O `CLAUDE.md` guarda as regras curtas e aponta para cá; o texto abaixo é o original, com os links relativos ajustados a este diretório.

## CI e testes

Um workflow, `ci.yml`, desde a #344 (antes eram `ci.yml` e `ci-server.yml`, cada um com o próprio
recorte por path). O plano com as medições está em
[`docs/planos/ci-testes-detalhe-e-velocidade-execucao.md`](planos/ci-testes-detalhe-e-velocidade-execucao.md).

- **O cache do Gradle é da `gradle/actions/setup-gradle`, não do `cache: 'gradle'` do `setup-java`.**
  O post-step daquele arquiva o `~/.gradle` com o daemon vivo e no Windows o `tar` morre nos `.lock`
  (`Device or resource busy` → `exit code 2`). O efeito era total e silencioso: todo run começava com
  `gradle cache is not found` e o repositório não tinha **uma** entrada Windows em `gh cache list`. Os
  ~57 s gastos antes da primeira tarefa eram **download** — a mesma fase custa 0,44 s numa máquina com
  o `~/.gradle` quente. **Só a `main` escreve o cache** (`cache-read-only` fora dela): cache gravado
  num run de PR fica com o escopo daquele PR e nenhum outro run consegue lê-lo.
- **O CI roda a suíte em três forks (`-PtestForks=3`); localmente o default continua um.** O
  **Skiko** impedia forks num runner limpo: `Library.unpackIfNeeded` extrai `skiko-windows-x64.dll`
  para `~/.skiko/<hash>/` com um `Files.move`, e no Windows esse move falha com
  `AccessDeniedException` quando outro processo já abriu o destino — todo fork tentava extrair ao
  mesmo tempo, e o segundo run do CI caiu com 41 testes de UI em `ExceptionInInitializerError`. Com
  `testForks > 1`, `extractSkikoNative` (`SkikoWarmup.kt`, `Library.load()` num processo só) roda
  **antes** do `desktopTest` e cada fork encontra o cache quente (issue #295; medido com `~/.skiko`
  apagado e 4 forks: verde). **Divergência entre verde local e vermelho no CI em teste de UI: olhe o
  `~/.skiko` antes de olhar o teste.**
  - **Teste de tela usa `ScreenTestTheme`, que é o `AppTheme` com `AppMotionPolicy.Reduced`.** Sob o
    relógio de teste toda transição finita é desenhada quadro a quadro, com as sombras de `appDepth`
    no raster de CPU: um `AppDialog` custa 2,1 s em `Static` e 0,4 s em `Reduced`, e a suíte caiu de
    ~342 s para ~224 s. Teste de **primitiva que anima** (`AppStatesTest`, `AppDialogTest`,
    `AppControlsTest`, `AppDepthTest`, `HudNotchTest`...) continua no `AppTheme` — com `Reduced` ele
    passaria sem exercitar a transição que existe para cobrir.
  - O Gradle distribui forks **por classe**, e uma classe pesada vira o caminho crítico da suíte
    paralela: `ComponentTest`, com 103 testes e 120 s no CI, terminava sozinho num fork enquanto os
    outros esperavam. Foi dividido em `ComponentTest`, `SettingsDialogContentTest` e `HistoryScreenTest`
    (~30–40 s cada). Teste de tela novo vai no arquivo da tela dele, não num arquivo genérico.
- **O recorte por path mora num job só (`changes`), e o check obrigatório é o `ci-ok`** (#344).
  Rodar 5 min de Windows por um typo no README é a lentidão que a issue #93 reclama; mas um check
  obrigatório que o filtro impede de disparar trava o PR em "Expected — Waiting for status", e por
  isso o recorte morava **dentro** de cada job, que subia runner só para anunciar **NAO EXECUTADA**
  — 9 a 10 jobs, dois deles Windows, num PR só de docs. Agora o job pulado nem sobe runner, e o
  `ci-ok` (`if: always()`) é o único check que precisa existir: `skipped` conta como sucesso. O
  `--require` do `tools/ci/test-summary.mjs` continua derrubando o job que devia rodar a suíte e não
  produziu XML — é o que faz "passou sem executar" ficar vermelho.
- **Um parser de JUnit XML para os dois jobs** (`tools/ci/test-summary.mjs`), e por isso o `vitest`
  escreve no mesmo formato (`npm run test:ci`). Duas implementações divergiriam justamente na
  contagem, que é o número que o resumo existe para dar. Sem dependência externa: no job do desktop
  não há `npm ci`.
- **`delay` dentro de `runTest` avança tempo VIRTUAL e não espera trabalho de fundo.** Os view models rodam em `Dispatchers.Default`; uma espera escrita com `delay` volta na hora, e um laço de 200 tentativas gira em tempo zero e devolve o primeiro estado que encontrar. Era assim que
  `HistoryViewModelTest > emits Empty state when enabledApis is empty` observava `Loading` num runner
  carregado depois de anos passando (run `32855876748`), e era assim que um `delay(100)` escrito para
  provar que *nada* aconteceu passava sem esperar nada. Espera de estado de view model usa
  `yield()` + `Thread.sleep`, como `pauseForBackgroundWork` em `DashboardViewModelTestSupport`.
- **Cobertura tem meta de 95% de linhas e catraca** (2026-10-27, plano
  [`cobertura-95-execucao.md`](planos/cobertura-95-execucao.md)), revertendo o "sem piso" abaixo por decisão do
  dono do repositório: com o ciclo inteiro delegado ao agente, a suíte é a única rede. A linha de base existe
  (83,4% no Kotlin, 92,7% no servidor), então o limiar já não é calibrado no escuro. O piso é o último valor
  medido, arredondado para baixo, e só sobe: `coverageLineFloorPercent` no `build.gradle.kts`, aplicado pelo
  passo `Coverage floor` (`koverVerify`) do `ci.yml`, e `thresholds.lines` no `server/vitest.config.ts`, que faz
  o `npm run test:coverage` sair com erro.
- **Histórico — cobertura era relatório, não trava.** O Kover estava aplicado desde sempre instrumentando toda
  passada — 6 a 7 s medidos — sem que nenhuma tarefa de relatório rodasse em lugar nenhum. Agora a
  instrumentação é **opt-in** por `-Pcoverage`, que o CI liga em todo run que executa a suíte — PR
  inclusive, desde a issue #299 —, e a mesma passada serve suíte e relatório. Sem `koverVerify` e sem piso: limiar calibrado antes de a linha de base existir é
  limiar calibrado no escuro. Linha de base de 2026-08-25: **82,7% de linhas**, 52,3% de ramos.
  `MainKt` fica fora do relatório por filtro — é o grafo de DI mais a janela, e contá-lo afunda o
  número sem apontar lacuna que se possa fechar. Desde a onda 6 do plano `cobertura-95-execucao.md`, a mesma
  lista nominal tira `AppGraph`/`AppViewModels` (só montam com credenciais reais e HTTP de verdade) e o
  `DashboardScreen` com a grade responsiva (só teste e captura os chamam), cada um com o motivo no `build.gradle.kts`.
- **O push na `main` roda a suíte de novo, e isso é aceito** (#344, revertendo a decisão da #299).
  A #299 pulava a suíte na `main` quando a árvore do squash batia com a de um PR verde (jobs `gate` e
  `verified-tree`, artifact `ci-verified-tree-<tree>`), e o release esperava um marcador do CI da
  `main` (`release-gate-marker` + `resolve-ci-gate`, polling de até 15 min). O conjunto somava ~350
  linhas de YAML, subia runners só para dizer "pulei" e amarrava o release a um run da `main`
  disparado pelo próprio commit de bump — o sintoma que abriu a #344. Com a versão vinda da tag e o
  `verify` próprio do release, ninguém espera pelo CI da `main`; repositório público não paga o
  minuto, e o run da `main` é o que grava o cache do Gradle.
- **Cobertura alta não é a mesma coisa que costura certa.** `RemoteTeamDataSource` está em 1,9%
  porque os testes **herdam da classe real** e sobrescrevem os 20 métodos: o nome aparece em três
  arquivos de teste e nenhuma linha de HTTP executa (issue #94). Ao ver uma classe `open` com todo
  método `open`, pergunte o que sobra dela quando o teste a substitui.
- **`choco install` detecta antes de instalar e tem retry.** Um 504 da `community.chocolatey.org`
  derrubou a `main` em 25/08 sem nenhum defeito de código. O WiX não lança ao fim: sem ele o roteiro
  pula o cenário S7 com aviso, e derrubar o job custaria os outros seis.
- **O `codeql.yml` resolvia o classpath do buildscript frio a cada run, e um 429 do Maven Central
  derrubou a `main` por isso.** Ele era o único workflow que invocava Gradle sem
  `gradle/actions/setup-gradle`: o log do run `33680756437` traz `Downloading gradle-8.6-bin.zip` e
  daemon novo, e a falha é de **configuração** — `Received status code 429` em
  `repo.maven.apache.org` para `kotlin-gradle-plugins-bom`, `kover-features-jvm` e companhia, antes
  de compilar uma linha. Não era defeito de código: o job `CI` passou no mesmo commit, com o cache do
  Gradle Home quente. A mitigação é dupla — a mesma action de cache dos outros dois workflows, mais
  retry com backoff no passo de build, pelo precedente do `choco install` acima. **O retry não cria
  "verde que não fez nada"**: há uma tarefa só, falha de configuração não compila nada e a tentativa
  seguinte compila do zero, falha de compilação é determinística, e um build up-to-date faria
  `Perform CodeQL Analysis` reprovar alto com *No source code was seen*. O preço aceito é o cache
  Linux disputar os 10 GB do repositório com o cache Windows do `ci.yml`; se aquele voltar a dizer
  `gradle cache is not found`, a saída é `cache-read-only: true` no CodeQL. **Foi aplicada na #344**:
  o repositório chegou a 11,96 GB, a maior parte gravada em ref de tag pelo `setup-java
  cache: 'gradle'` do `build-macos` (~0,5 GB por release, nunca relido). Tag e CodeQL só leem.

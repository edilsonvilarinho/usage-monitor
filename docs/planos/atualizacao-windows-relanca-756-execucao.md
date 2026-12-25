# Atualização do Windows nunca termina sem app rodando — issue #756

Procedência: Claude Opus 5.6 (orquestração), Claude Code CLI no Windows 11, 2026-12-25, branch `fix/issue-756-update-relaunch`, base `origin/main`
(`17fe808d`), commits com a identidade `claude <claude@anthropic.com>`. Implementação pelo agente `backend-dev` (modelo do
frontmatter em `.claude/agents/`).

## Objetivo

Se o `Setup.exe` ou o app novo não puder iniciar, a versão anterior volta a rodar e a falha fica registrada.

## Fatos confirmados (leitura do código em `17fe808d`)

- `CollectorEngine.shutdown` chama `dashboard.scheduleUpdateOnExit()` por último; `DashboardUpdateCoordinator.scheduleOnExit`
  grava o recibo de falha por `onUpdateScheduleFailure` e nada é relançado.
- `UsageMonitor.nsi`: a seção grava recibo `success`, apaga `$UpdateBackup` e só depois `.onInstSuccess` roda `Exec`, sem
  checar erro. `Exec` liga o flag de erro quando o `CreateProcess` falha.
- `Invoke-UpdateScenarios.ps1` compila o `.nsi` real com nome e chaves isolados; usa S1 a S15. Ele apaga o recibo real em
  `~/.usage-monitor/update-receipt.properties` sem restaurar. Roda no
  CI, no job `installer-windows`, quando os arquivos do instalador mudam, e na release.

## Decisões

- **Setup recusado**: a falha ao **criar o processo** relança o executável instalado (caminho do processo atual, só
  Windows, porta injetável) depois do recibo, com a trava de instância já solta. Motivo no recibo: `setup-launch-refused`.
- **App novo recusado**: o recibo `success` continua antes do `Exec` (o app novo o lê ao abrir). Se o `Exec` falhar:
  sair do `$INSTDIR` (`SetOutPath "$TEMP"`), restaurar o backup por `Rename`, voltar `DisplayVersion` para a versão
  anterior, regravar o recibo como `failed` / `new-version-launch-refused`, relançar a anterior e sair com código 3.
  O backup só é apagado depois do `Exec` bem-sucedido.
- **Sem laço**: versão cujo último recibo é `failed` com um desses dois motivos não é tentada de novo na saída comum,
  senão o usuário nunca conseguiria fechar o app. O pedido explícito de reiniciar e atualizar tenta de novo.
- A linha do último recibo nas configurações diz, para esses motivos, que a versão anterior foi mantida e que o
  download manual está na página de releases (PT e EN, por `localized`).
- O roteiro de cenários passa a salvar e restaurar o recibo real no `finally`.
- "Lançamento confirmado" é o `CreateProcess` aceito. App que nasce e cai logo depois fica fora desta issue.

## Atividades

- A01 — este plano.
- A02 — Kotlin: relançamento, motivo do recibo, bloqueio do laço e texto, com testes. O teste do Setup recusado usa um
  arquivo de verdade que não é executável.
- A03 — NSIS: restauração, e cenário S16 com um `Usage Monitor.exe` inválido na versão nova.
- A04 — registro em `docs/build-and-release.md`, protótipo e design system (texto do recibo).

## Problemas em aberto e riscos

- Se o app novo não abrir **e** o backup não puder voltar, o recibo sai com `restore-failed` e a versão nova fica no
  lugar. A linha das configurações cai no texto genérico, que diz que a instalação não mudou: impreciso nesse caso.
- `restartRequested` não é desfeito na execução: depois do pedido explícito, a versão recusada pode ser tentada de novo.
- O bloqueio real do Windows (SmartScreen, antivírus) não foi reproduzido: os testes usam um arquivo que não é executável.

## Ponto de situação

| Id | Execução | Resultado |
|---|---|---|
| A01 | plano escrito com os fatos acima; sem harness (documento) | — |
| A02 | vermelho: `gradlew.bat desktopTest` do recorte → `UpdateScheduleFailureTest.kt:22`, `:39` e `:53` (religar em stub); `AutoUpdateHintTest.kt:75` `ComparisonFailure` (texto dos dois motivos); `DashboardViewModelAutoUpdateTest.kt:663` com a trava do laço retirada e depois devolvida. Verde: `--rerun` de `com.usagemonitor.update.*`, `*AppUpdateLaunchRefusalTest`, `*AutoUpdate*` e `*ArchitectureRulesTest*` → 333 testes, 0 falhas. O texto do recibo entrou no protótipo no mesmo commit; o design system não descreve essa linha | verde |
| A03 | vermelho: `Invoke-UpdateScenarios.ps1` com o `.nsi` anterior → 88 verificações, 5 falhas, todas do S16 (`exit code de falha do app novo -- esperado [3], obtido [0]`; `versao anterior de volta -- esperado [v2], obtido [v3]`; registro, status e motivo do recibo). Verde: o mesmo roteiro com o `.nsi` novo → 88 verificações, 0 falhas. S7 (MSI) pulado nesta máquina, sem WiX. Recibo real idêntico antes e depois; `HKCU\Environment` com os mesmos valores | verde |
| A04 | `docs/build-and-release.md` descreve os dois casos (commit da A03); texto do recibo no protótipo (commit da A02). Sem harness (documento) | — |
| A02 (complemento) | a cobertura do diff mediu 20 de 26 linhas (76,9%): `relaunchInstalledExecutable` não tinha teste; as outras duas linhas são da #751, já na `main`. Vermelho: `RelaunchInstalledExecutableTest.kt:19` `AssertionError` com o corpo em stub. Verde: `desktopTest` de `com.usagemonitor.update.*` e `*ArchitectureRulesTest*` → 281 testes, 0 falhas | verde |

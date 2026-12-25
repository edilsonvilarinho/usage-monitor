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
  `~/.usage-monitor/update-receipt.properties` sem restaurar. Não roda no CI.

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

## Ponto de situação

| Id | Execução | Resultado |
|---|---|---|
| A01 | plano escrito com os fatos acima; sem harness (documento) | — |

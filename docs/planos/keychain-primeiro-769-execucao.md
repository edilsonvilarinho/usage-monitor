# Keychain antes do arquivo no macOS — issue #769

Procedência: Claude Opus 5.6, Claude Code CLI no Windows 11, 2027-01-01, branch `fix/issue-769-keychain-first`,
commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

No macOS, um `~/.claude/.credentials.json` antigo não esconde mais o login vigente, que está no Keychain.

## Fatos confirmados (2027-01-01, `9763b3b5`)

- `defaultCredentialStore` só escolhe o Keychain com `!credentialsFile.exists()`; `AnthropicCredentialStoreTest` fixa isso
  em `default store prefers the file whenever it exists` (leitura do código).
- `KeychainCredentialStore.read` devolve `null` para qualquer código de saída diferente de zero (leitura do código).
- Upstream ai-usagebar#830 (mesclado, `gh pr diff 830`): a conta do diretório padrão lê o Keychain primeiro, o arquivo é a
  reserva, e Keychain ilegível vira erro.

## Decisões

- Só macOS e só o perfil padrão. Windows, Linux e perfis extras seguem no arquivo.
- Código 44 do `security` (`errSecItemNotFound`, -25300, nos 8 bits baixos) é "sem item". Qualquer outro código diferente de
  zero, inclusive -1 (o comando não abriu), é **Keychain inacessível** e lança erro próprio, mesmo com arquivo presente:
  cair no arquivo antigo devolveria a falha enganosa que a issue descreve.
- A origem é decidida uma vez por store (um store nasce a cada coleta) e a gravação volta para ela.
- Saída vazia com código 0 continua sendo "sem item".

## Atividades

| Atividade | O que faz |
|---|---|
| A01 | Este plano |
| A02 | Ordem Keychain → arquivo, erro de Keychain inacessível, testes e `docs/integrations.md` |

### A02 — especificação

Arquivos: `AnthropicCredentialStore.kt`, `AnthropicCredentialStoreTest.kt`, `LocalCredentialDataSourceTest.kt` (só teste novo).

- `KeychainCredentialStore.read()`: 0 → conteúdo; 44 → `null`; outro → `IllegalStateException` que diz que o Keychain não pôde
  ser lido, com o código, e orienta a desbloqueá-lo e permitir o acesso. A saída do `security` **não** entra na mensagem.
- Store novo, `internal`, que tenta o Keychain e cai no arquivo quando não há item, lembrando a origem lida para o `write`.
  Sem nenhuma das duas, a mensagem de ausência é a do Keychain.
- `defaultCredentialStore` ganha o `commandRunner` injetável (default `::runShellCommand`) e, no macOS com perfil padrão,
  devolve esse store.
- Testes: arquivo vencido + item válido → conteúdo do Keychain; sem item → arquivo; código 36 com arquivo presente → erro, e a
  mensagem não contém a saída do comando; gravação volta ao Keychain e deixa o arquivo intacto; gravação volta ao arquivo sem
  chamar `add-generic-password`; perfil extra, Windows e Linux nunca chamam o `commandRunner`; renovação ponta a ponta em
  `LocalCredentialDataSource` com token do Keychain perto de vencer e arquivo antigo presente.

## Ponto de situação

Cada linha é escrita no commit da atividade que descreve, com o comando executado e o resultado.

| Atividade | Situação |
|---|---|
| A01 | Plano escrito. |
| A02 | **Vermelho** (`gradlew.bat desktopTest --tests "*AnthropicCredentialStoreTest*" --tests "*LocalCredentialDataSourceTest*"`, com a ordem antiga restaurada sobre os testes novos): 42 testes, 5 falhas, entre elas `expected:<...[do-keychain]...> but was:<...[arquivo-antigo]...>` e `Expected an exception of class java.lang.IllegalStateException to be thrown, but was completed successfully with the result: <null>.` **Verde** (o mesmo recorte mais `*LocalCredentialProfileTest*` e `*ArchitectureRulesTest*`): 121 testes, 0 falhas. |

## Problemas em aberto e riscos

- **Sem validação em Mac real:** não há Mac neste ambiente nem job macOS na suíte. A issue fica aberta para esse item.
- O significado do 44 e do 36 vem dos `OSStatus` da Apple, não de medição nesta máquina.
- Se o Claude Code passar a gravar no arquivo porque o Keychain ficou inacessível, o app mostra o erro do Keychain em vez de
  ler esse arquivo; e um item antigo que continue legível vence o arquivo novo. É o custo de não adivinhar a origem.
- Itens do Keychain por `CLAUDE_CONFIG_DIR` (perfis extras) e o `AnthropicProfileRegistry.inspect`, que marca incompleto o
  perfil sem arquivo, ficam de fora: a própria issue pede confirmá-los num Mac antes.

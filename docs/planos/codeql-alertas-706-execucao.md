# Alertas do CodeQL na `main` — issue #706

Procedência: Claude Opus 5.5 (esforço padrão), Claude Code CLI no Windows 11, 2026-12-03, branch
`fix/issue-706-codeql-alerts`, commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

Fechar os 20 alertas abertos do code scanning (CodeQL) na `main`, corrigindo o código quando o defeito é real e
reescrevendo sem mudar comportamento quando o alerta é falso positivo do padrão de análise.

## Fatos confirmados (2026-12-03, `ab49fbeb`)

Comando: `gh api "repos/edilsonvilarinho/usage-monitor/code-scanning/alerts?state=open&ref=refs/heads/main&per_page=100"`.

| Alertas | Regra | Local | Leitura do código |
|---|---|---|---|
| #3–#13, #15 | `js/missing-rate-limiting` | `server/src/http/routes/{health,ingest,admin,presence,team,report,metrics}.ts` | Real: `grep -rn -i "rate.limit" server/src` → nada; `server/README.md:575-576` declara "Não há rotação nem rate limit" |
| #14 | `js/polynomial-redos` | `server/src/http/access.ts:158` | Real: `/^Bearer[ \t]+(.+)$/i` — espaço/tab cabe em `[ \t]+` e em `.+`; com `\n` no meio a busca é O(n²) |
| #19 | `js/polynomial-redos` | `server/src/domain/accountEmail.ts:13` | Real: `[^\s@]+\.[^\s@]+` — o `.` cabe nos dois lados; O(n²) em domínio longo sem ponto válido |
| #2 | `js/insufficient-password-hash` | `server/src/http/auth.ts:20` | SHA-256 só para igualar tamanho antes do `timingSafeEqual`, não armazena nada; o hash é dispensável |
| #16 | `java/insecure-trustmanager` | `src/desktopMain/.../SystemTrustStore.kt:35` | Falso positivo: `CompositeX509TrustManager` lança `CertificateException` quando todos recusam (`firstAccepting`), mas o `throw` fica num método privado com lambda |
| #1 | `js/regex-injection` | `tools/ci/test-summary.mjs:59` | Real: o glob vira `RegExp` escapando só `.` |
| #20 | `js/incomplete-sanitization` | `tools/ci/test/ai-pilot-main.test.mjs:130` | Real (teste): escapa só `.` |
| #18 | `js/incomplete-sanitization` | `docs/planos/issue-463-visual/options.html:332` | `t.replace('*','')` troca só o primeiro |
| #17 | `js/identity-replacement` | `docs/planos/analise-modal-visual/options.html:232` | `.replace(/ M/g,' M')` não muda nada |

- `npm view express-rate-limit version peerDependencies` → `8.7.5`, `express >= 4.11` (servidor usa `^4.21.2`).
- `server/src/app.ts:61`: `trust proxy` = `TRUST_PROXY_HOPS` (padrão `0`; README recomenda `1` atrás do Traefik).

## Decisões

- **Rate limit por IP, global, antes de todas as rotas**, com `express-rate-limit` (biblioteca que o CodeQL modela).
  Teto por ambiente `RATE_LIMIT_PER_MINUTE`, padrão `1200`, `0` desliga. Padrão folgado de propósito: com
  `TRUST_PROXY_HOPS=0` atrás de proxy todos os clientes dividem o IP do proxy, e o `TeamSyncService` faz poucas
  requisições a cada 30 s por máquina. Resposta `429` no formato de erro do servidor (`{ error, code }`).
- **Comparação de credencial sem hash:** `timingSafeEqual` contra o próprio esperado quando o tamanho difere; o tempo
  depende só do tamanho do esperado, que é constante.
- **Regex reescrita sem ambiguidade e com a mesma semântica** (ReDoS): nenhum e-mail ou header aceito antes passa a ser
  recusado, nem o contrário.
- **TrustManager:** `throw` explícito em `checkServerTrusted`/`checkClientTrusted`; comportamento e mensagem iguais.
- Docs HTML: correção direta, sem harness.

## Atividades

| Atividade | O que faz |
|---|---|
| A01 | Este plano |
| A02 | Servidor: ReDoS em `accountEmail.ts` e `access.ts`; `auth.ts` sem hash |
| A03 | Servidor: `express-rate-limit` global, `RATE_LIMIT_PER_MINUTE`, README |
| A04 | Desktop: `CompositeX509TrustManager` com `throw` explícito |
| A05 | `tools/ci`: escape completo em `test-summary.mjs` e `ai-pilot-main.test.mjs` |
| A06 | Docs: `options.html` (#17, #18) |

## Ponto de situação

Cada linha é escrita no commit da atividade que descreve, com o comando executado e o resultado.

| Atividade | Alteração | Comando e resultado |
|---|---|---|
| A01 | Plano com os 20 alertas lidos no código, decisões e atividades | `gh issue create` → #706; `gh api …/code-scanning/alerts?state=open` → 20 alertas |
| A02 | `accountEmail.ts`: `EMAIL_SHAPE` (`/^[^\s@]+@[^\s@]+$/`) + `hasSeparatingDot` (ponto fora da 1ª e da última posição do domínio, mesma regra do regex antigo); `access.ts`: grupo do token passa a começar por um caractere que não é espaço nem tab (classe negada de espaço/tab, e não `\S`, para o token iniciado por NBSP seguir aceito); `auth.ts`: sem SHA-256, `timingSafeEqual` direto e, com tamanho diferente, esperado contra ele mesmo e `false`. Testes novos: `accountEmail.test.ts`, `teamKeyAuth.test.ts`, `bearerHeader.test.ts` | Vermelho: `accountEmail.test.ts` → `expected 1512.5199 to be less than 100` (`'a@' + 'a.'.repeat(25000) + ' x'`). `teamKeyAuth`/`bearerHeader` verdes antes e depois (preservação de comportamento); ReDoS do `Bearer` não reproduzido com 8000 espaços, mudança preventiva. Verde: `npx vitest run` nos 3 arquivos → 32 passed; `npm run typecheck` → EXIT=0 |
| A03 | `express-rate-limit` 8.7.5 global antes do `express.json` e de toda rota (`server/src/http/rateLimit.ts`, `app.ts`), por IP, janela 60 s, `draft-7`; `RATE_LIMIT_PER_MINUTE` (padrão 1200, `0` não registra o middleware, inválido recusa no `validateConfig`); 429 `{ error, code: 'rate_limited' }`; README e `.env.example` | Vermelho: `rateLimit.test.ts` → `expected 200 to be 429`; `config.test.ts` → `expected undefined to be 1200`. Verde: `npx vitest run test/api/rateLimit.test.ts test/unit/config.test.ts` → 32 passed; `npm run typecheck` → exit 0 |
| A04 | `CompositeX509TrustManager`: `firstAccepting` → `rejectionOf(check): CertificateException?`; `checkServerTrusted`/`checkClientTrusted` fazem `?: return` e `throw rejection` no próprio corpo. Mesmas mensagens e ordem. Refatoração sem mudança de comportamento: sem vermelho | `gradlew.bat desktopTest --tests "com.usagemonitor.SystemTrustStoreTest" --tests "*ArchitectureRulesTest*"` antes e depois: `SystemTrustStoreTest` 6/6, `ArchitectureRulesTest` 41, `CancellationArchitectureRulesTest` 13, `ProseArchitectureRulesTest` 23, 0 falhas |
| A05 | `test-summary.mjs`: `REGEX_META` escapa todos os metacaracteres de cada trecho do glob antes de `*` → `[^/]*`; `ai-pilot-main.test.mjs:130` com o mesmo escape; `tools/ci/test/test-summary.test.mjs` novo (CLI real em pasta temporária) | Vermelho: `node --test tools/ci/test/test-summary.test.mjs` → `expected: 1, actual: 7` (`a+b(1).*` casava `ab1.xml`). Verde: `node --test "tools/ci/test/*.test.mjs"` → 562 testes, 0 falhas. A linha 130 do teste não tem vermelho: `v1.0.0` dá o mesmo resultado nos dois escapes |
| A06 | `issue-463-visual/options.html:332`: `t.replace('*','')` → `t.replace(/\*$/,'')` (a marca é só sufixo, como o `isNew=/\*$/` da mesma linha); `analise-modal-visual/options.html:232`: removido `.replace(/ M/g,' M')`, que devolvia a mesma string. Sem harness (protótipo HTML) | Scripts extraídos dos dois arquivos → `node --check` sem erro de sintaxe |

## Problemas em aberto e riscos

- O fechamento de cada alerta só é confirmado pelo CodeQL do PR/`main`; reescrita de falso positivo (#16) pode não
  satisfazer a consulta. Nesse caso o alerta é dispensado como falso positivo, com a justificativa acima.
- Rate limit com `TRUST_PROXY_HOPS` errado agrupa todos os clientes num IP: o teto padrão folgado cobre o caso.

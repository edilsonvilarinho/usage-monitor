# Trabalho visual conferido contra o protótipo escolhido, valor a valor — issue #715

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-04, branch `chore/issue-715-prototype-spec`,
commits com a identidade `claude <claude@anthropic.com>`.

## Objetivo

O "Prototype gate" da skill `usage-monitor-workflow` passa a levar os **valores** do protótipo escolhido até o briefing,
o teste vermelho e a aprovação, para que a tela em Compose não divirja do protótipo sem que ninguém veja.

## Fatos confirmados (2026-12-04, `cb0cad9b`)

- `.claude/skills/usage-monitor-workflow/SKILL.md:146-152`: o gate termina na escolha do dono; nenhum passo depois dela
  menciona valores do protótipo, teste de tela ou comparação com a captura (`sed -n 146,169p`).
- `SKILL.md:96-99`: "Validate and send back" aceita "screenshot" como evidência, sem dizer contra o quê comparar.
- #710 (`subagentes-sessoes-cli-710-execucao.md:65, 72, 77`): a validação visual registrada é o HTML aberto no Chrome
  headless sem erro de console; nenhuma linha compara a tela em Compose com o protótipo.
- #714 (`ajustes-subagentes-714-execucao.md:29-32`): o plano cita os valores do AZ1 com `az.html:298-304` e `:71`; a
  linha A04 (`:83`) traz o vermelho no valor do protótipo (`expected:<38.0> but was:<34.5>`, `expected:<3.0> but
  was:<2.5>`). Nenhuma linha registra captura em Compose lado a lado com o protótipo; o risco da órbita (`:114-115`)
  ficou como "validar pela cena", e a A07 nasceu da captura do dono (`:55`).
- `docs/build-and-release.md:12, 462-464`: `gradlew.bat generateScreenshots` gera `img/*.png`; o `screen-diff` cobre as
  17 cenas e o `hud.gif`, compara base × PR e "tela sem cena não é vista".
- Nenhum teste ou script lê `SKILL.md` (`grep -rln "usage-monitor-workflow\|SKILL.md" tools/ src/desktopTest`: vazio).

## Decisões

- As três regras entram no "Prototype gate" como passos 4–6 e uma frase em "Validate and send back"; o texto fica em
  inglês, como o resto da skill.
- `usage-monitor-visual-options` e `usage-monitor-design` não mudam: a regra mora onde o gate já está, e o "Ao terminar"
  da skill de design já manda gerar `generateScreenshots` para comparação visual.

## Atividades

| ID | Atividade | Onde |
|---|---|---|
| A01 | Plano | `docs/planos/` |
| A02 | Especificação mensurável (valor + `arquivo:linha`) no briefing após a escolha | `SKILL.md`, Prototype gate |
| A03 | Vermelho de tela afirma o valor do protótipo | `SKILL.md`, Prototype gate |
| A04 | Captura em Compose lado a lado com o protótipo antes de aprovar; divergência é devolução | `SKILL.md`, Prototype gate e Validate and send back |

## Ponto de situação

| ID | Comando | Resultado |
|---|---|---|
| A01 | `gh issue view 715` | plano da issue copiado; fatos medidos com os comandos acima |
| A02 | sem harness (texto de skill); `sed -n 146,155p .claude/skills/usage-monitor-workflow/SKILL.md` | passo 4 do gate: especificação com valor e `file:line` no briefing; caso medido: #714 (`ajustes-subagentes-714-execucao.md:29-32`) |
| A03 | sem harness (texto de skill); `sed -n 146,157p .claude/skills/usage-monitor-workflow/SKILL.md` | passo 5 do gate: o vermelho afirma o valor do briefing com o `file:line` do protótipo; caso medido: #714 A04 (`ajustes-subagentes-714-execucao.md:83`) |
| A04 | sem harness (texto de skill); `sed -n 96,100p` e `sed -n 147,162p .claude/skills/usage-monitor-workflow/SKILL.md` | passo 6 do gate e frase em "Validate and send back": cena do `generateScreenshots` lado a lado com o protótipo, item a item, divergência é `devolvida`; caso medido: #714 não registrou essa comparação e a A07 nasceu da captura do dono (`ajustes-subagentes-714-execucao.md:55, 114-115`) |

## Problemas em aberto e riscos

- Sem harness: a regra só vale se for seguida; a comparação automática por pixel Compose × protótipo fica fora (issue).
- Tela sem cena no `generateScreenshots` não tem captura: a A04 manda criar a cena, o que aumenta o trabalho visual.

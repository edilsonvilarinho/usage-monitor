# Idioma da fala no vídeo de release — issue #727

Procedência: Claude Opus 5.5, Claude Code CLI no Windows 11, 2026-12-05, branch `fix/issue-727-speech-language`,
commits com a identidade `claude <claude@anthropic.com>`. Skill `usage-monitor-release-video`.

## Objetivo

A fala PT do vídeo da v42.4.2 pronunciou palavras errado, pelo relato do dono. A fala passa a dizer ao modelo em que
idioma está.

## Fatos confirmados (2026-12-05, `be9fbc73`)

- `openrouter.mjs:39` envia só `{ model, input, voice, response_format }`: nenhum idioma (`grep -n speech openrouter.mjs`).
- `speak.mjs:12-13`: `speechSignature` = sha256 de `[model, voice, text]`. Sem o idioma na assinatura, o cache devolveria
  a fala antiga.
- A documentação do OpenRouter (`/docs/guides/overview/multimodal/tts`) diz que não há campo `language` no topo do
  pedido e que o `eleven-v4` aceita `provider.options.elevenlabs.language_code` (ISO 639-1). No
  `eleven-multilingual-v2`, o campo é aceito e ignorado.
- Audição de 2026-12-05: o mesmo texto PT em `george`/`matilda`, cada uma com e sem `language_code: pt` (4 amostras,
  todas HTTP 200). O dono escolheu **`george` com `language_code: pt`**.

## Decisões

- Todo pedido de fala de modelo `elevenlabs/*` leva `provider.options.elevenlabs.language_code` com o idioma da fala
  (`pt` ou `en`). Outros provedores não recebem o campo.
- A assinatura do cache inclui o idioma.
- A voz segue `george` nos dois idiomas.

## Atividades

| ID | Atividade | Camada |
|---|---|---|
| A01 | Plano | docs |
| A02 | `language_code` no pedido e na assinatura do cache | skill |
| A03 | `SKILL.md`: regra do idioma na linha da voz | skill |

## Ponto de situação

| ID | Comando | Resultado |
|---|---|---|
| A01 | `gh issue create` | #727 |
| A02 | vermelho: `node --test …/scripts/test/{openrouter,speak}.test.mjs` | 6 falhas de asserção ("eleven-v4 leva language_code com o idioma (pt e en)": `undefined`; "assinatura difere só pelo idioma": `Expected actual to be strictly unequal`; speakScenes sem idioma); verde: skill 130/130. Sem chamada real pela skill (adiada pelo dono); o corpo é o da amostra 2 aprovada (`george` + `language_code: pt`, HTTP 200) |
| A03 | `grep -n language_code SKILL.md` | linha da voz e assinatura do cache citam o idioma (sem teste: texto) |

## Problemas em aberto e riscos

- A skill `usage-monitor-social-video` também não envia o idioma; fica fora desta issue.

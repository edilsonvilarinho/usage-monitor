Paginador de lista: resumo ("1–10 de 23"), anterior/próxima e tamanho da página. Arquivo: `presentation/ui/components/AppPager.kt`.
Stateless: a página e o tamanho moram em quem chama (`remember` na tela); a primitiva só mostra e emite eventos.

Compose: `FlowRowScope.AppPager(...)` é extensão de `FlowRowScope`, sem `FlowRow` próprio. Quem chama envolve em um único
`FlowRow` (`AppSpacing.sm` nos dois eixos). `FlowRow` aninhado não entra.

## Parâmetros

- `summary`: texto do resumo, localizado por quem chama.
- `canPrevious`, `canNext`: desabilitam "Anterior" e "Próxima" na primeira e na última página.
- `onPrevious`, `onNext`: eventos; a página é decidida por quem chama.
- `previousLabel`, `nextLabel`, `pageSizeLabel`: rótulos vindos de quem chama (`localized`), nunca `== AppLanguage.PT` dentro da primitiva.
- `pageSizes: List<Int?>`: opções do segmentado de tamanho. Opção `null` = "Tudo", com `allLabel`: uma página com a lista inteira.
- `pageSize: Int?`: tamanho ativo; `null` = "Tudo".
- `onPageSizeChange: (Int?) -> Unit`: emite o tamanho escolhido, `null` incluso.
- `tags: AppPagerTags(summary, previous, next, pageSizePrefix)`: testTags. A opção "Tudo" usa `"${pageSizePrefix}all"`.

## Regras

- `null` é "Tudo". Zero não é opção; tamanho zero não existe.
- Trocar o tamanho volta à página 1. Quem chama faz isso no mesmo evento; a primitiva não guarda página.
- Trocar a ordenação da lista também volta à página 1 (quem ordena é o dono do estado, ver `AppSortableColumnHeaderLabel`).
- Decidir se o paginador aparece fica em quem chama. A tabela de agentes só o mostra com mais de 5 agentes.
- Cor nunca informa sozinha: a opção ativa tem estado selecionado semântico além da cor.
- Sem movimento próprio: a troca de página é corte seco. Sem acento: o paginador é neutro.

## Usos atuais

- Breakdown da sessão CLI (`CliUsageBreakdownPane.kt`, `BreakdownControls`): `pageSizes = BREAKDOWN_PAGE_SIZES` = 5, 10, 50, 100.
  Sem "Tudo": o breakdown não expõe `null`.
- Tabela de agentes do detalhe da sessão CLI (`CliSessionAgentsSection.kt`, `AgentsPager`): `CLI_SUBAGENT_PAGE_SIZES` = 5, 10, 50, 100, `null`;
  padrão 10. Estado de página e de tamanho por `remember(sessionId)` em `CliSessionDetail.kt`.

Protótipo: `docs/planos/prototipo-visual-opencode.html`, paginador sob a tabela de agentes da sessão.

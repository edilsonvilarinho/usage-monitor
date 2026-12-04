# Usage Monitor — modo terminal (CLI)

Design system de tudo o que o Usage Monitor imprime num terminal: comandos de uma tacada, linhas de
status, modo interativo (`usage-monitor tui`), assistente de configuração e serviço sem tela.
Aprovado pelo dono em 2026-10-21 (rodada AG da skill `usage-monitor-visual-options`), a partir de um
pedido de usuário por um modo CLI com o tema do app. Issues: #439 (ver o uso), #440 (configuração e serviço sem tela), #441 (modo interativo).

| Arquivo | O que é |
| --- | --- |
| `cli/readme.md` (este) | Fundamentos, primitivas e regras de texto e comportamento |
| [`tokens/terminal.css`](../tokens/terminal.css) | As quatro paletas de terminal, com os mesmos acentos de `colors.css` |
| [`docs/planos/prototipo-modo-cli.html`](../../planos/prototipo-modo-cli.html) | O mockup de **cada tela**, em sete partes, com terminal claro e sem cor |

## Precedência

A mesma regra do app, aplicada ao terminal:

| Divergência | Quem vence | O que fazer |
| --- | --- | --- |
| Código × este documento | este documento | corrigir o código |
| Código × protótipo (layout de tela) | protótipo | corrigir o código |
| Este documento × protótipo | este documento | corrigir o protótipo, no mesmo commit |
| Este documento tecnicamente errado | o código | corrigir este documento, com a decisão registrada |

O que este documento não redefine vem do [design system do app](../readme.md), seção CONTENT
FUNDAMENTALS: voz impessoal, todo estado com palavra, número explicado, nada de emoji nem
exclamação, números em pt-BR.

**Toda tela nova de terminal entra no protótipo, no mesmo commit:** parte e número próprios
(`N.M`), mais a linha no mapa do topo se for parte nova. Primitiva nova ou contrato alterado entra
aqui, na seção Primitivas.

## Fundamentos

1. **O fundo é do terminal.** Nada pinta fundo, exceto a seleção (`--term-selection`: item
   selecionado, aba ativa, linha em edição) e a barra do tmux, que já tem fundo próprio.
2. **Acento é identidade de fonte**, com os mesmos hexes de `colors.css`. **Estado é palavra mais
   cor semântica.** A cor nunca informa sozinha: sem cor, todas as telas continuam legíveis.
3. **Quatro paletas, decididas pelo terminal, nunca pelo tema do app:** truecolor escuro (padrão),
   truecolor claro (fundo claro detectado por `COLORFGBG` ou OSC 11; na dúvida, escuro), 16 cores
   ANSI (sem `COLORTERM=truecolor`) e sem cor (`NO_COLOR`, `TERM=dumb` ou saída redirecionada).
   **Glifos** são uma decisão separada da cor: saída que não é UTF-8 usa a coluna ASCII da tabela
   de glifos, mesmo com cor.
4. **Sem animação.** Só o cursor do terminal pisca. Espera se diz em texto ("aguardando…"), como o
   progresso da atualização do app.
5. **Toda leitura diz de onde e de quando é:** "lido há 38 s pelo app aberto", "pelo serviço",
   "leitura de 14:12". Leitura velha nunca se passa por atual.
6. **Leitura que falha mantém os números anteriores** e publica só a mensagem. Número que a API não
   informa não é derivado. `null` é "não medido", zero é "medido e sem valor".
7. **Ordem total e determinística:** as fontes e contas saem na ordem do app, nunca reordenadas por
   risco. Duas leituras iguais imprimem a mesma coisa.
8. **Segredo nunca passa por argumento nem aparece na tela.** Chave de API é lida da entrada, sem
   eco. Nenhum tipo com credencial é impresso.
9. **Só metadados de uso.** Nunca prompt, resposta ou conteúdo de sessão.

### Largura

- Modo interativo desenhado para **96 colunas** (94 internas). Abaixo de 96, a coluna de detalhe
  encolhe; abaixo de 80, lista e detalhe se empilham: a lista ocupa a tela e `enter` abre o detalhe.
  A moldura ocupa o terminal inteiro, na largura e na altura: mais largo que 96, a coluna de detalhe e
  as tabelas ganham o espaço, e as larguras fixas (barras, trilhas) continuam as mesmas. Abaixo de
  40×12, só a frase que diz o tamanho que falta (6.3).
- Comandos de uma tacada cabem em 100 colunas, e a linha de status também.
- O `status --watch` (#453) desliga a quebra automática de linha enquanto roda: num painel mais estreito
  que a tabela, a linha é cortada na borda, e o cabeçalho não sai do painel. Mais linhas que a altura
  rolam a tela; o comando não lê o tamanho do terminal.

## Glifos

| Uso | Glifo | Sem cor ou ASCII |
| --- | --- | --- |
| Molduras e caixas | `╭ ╮ ╰ ╯ │ ─ ├ ┤ ┬ ┴` (cantos arredondados, como o raio do app) | `+ - \|` |
| Barra de cota | `█` cheio, `▏▎▍▌▋▊▉` em oitavos, `░` vazio | `[####----]` |
| Fonte | `●` na cor da fonte | `*` só na linha em estado crítico |
| Seleção | `▸` em ouro | `>` |
| Aviso | `▲` em `--term-warn` | `!` |
| Feito, pulado | `✓` verde, `–` muted | `ok`, `-` |
| Reinício de janela | `┆` muted | `\|` |
| Anel na linha de status | `○ ◔ ◑ ◕ ●` (quartos de uso) | o número basta |
| Valor ajustável | `‹ 70 ›` | `< 70 >` |
| Legenda de série | `■` na cor da série | a letra da série: `e s l g` (entrada, saída, cache lido, cache gravado; em inglês `i o r w`) |
| Segredo salvo (#440) | `••••` muted, no lugar do valor | `****` |
| Sparkline (#441) | `▁▂▃▄▅▆▇█` na cor da fonte | `._-=+*#@` |
| Setas nos atalhos (#441) | `↑ ↓ ← →` | `^ v < >` |
| Cursor do campo em edição (#441) | `▏` em ouro | `_` |
| Presença no time (#441) | `●` trabalhando e `◑` app aberto em verde, `○` ausente em muted | `*`, `+`, `-` |

Sem emoji, em nenhuma tela. Glifo fora desta tabela precisa entrar aqui antes de ser usado.

**Caminho da conexão com o servidor de time** (#494): na aba 4 e na conferência do `team`, a falha classificada diz
a etapa ("Parou em Certificado — venceu em 27/10 12:21 BRT") e o caminho numa linha com os glifos acima — `✓` feito,
`▲` a que parou, `–` não alcançada; a etapa que a falha não prova sai só com o nome, em muted. Entre etapas, dois
espaços: nenhum glifo novo. Falha sem tipo conhecido mantém a frase de antes.

## Primitivas

Cada primitiva é uma função pura de dados para linhas (texto mais estilos por trecho), testável sem
terminal. O número entre parênteses é a tela do protótipo onde ela aparece.

**Barra de cota** (2.2, 3.1). Células `█` mais uma parcial em oitavos, na cor da fonte; o resto em
`░` com `--term-dim`, sempre visível. Larguras fixas: 12 na linha de status, 20 em tabelas e
comandos, 40 no detalhe. Pelo **piso**: a barra nunca passa do número escrito ao lado, nem de 100%,
e nunca cresce por efeito. No ASCII, `[####----]` com a mesma largura total.

**Palavra de estado** (2.2). `em dia`, `atenção`, `crítico`, em `--term-ok`, `--term-warn` e
`--term-crit`, pelos **limiares de alerta da conta** (`UsageAlertSettings.quotaPercentsFor`: o
limiar próprio da conta ou o geral, padrão 75, 90 e 100). A palavra conta quantos limiares o
percentual já alcançou: nenhum, `em dia`; um, `atenção`; dois ou mais, `crítico`. É a mesma regra
de zonas da barra do Telegram (AE7), então o bot e o terminal nunca discordam. Sem limiar nenhum,
não há palavra: só o número. Cota sem percentual (saldo, contagem) também não leva palavra. Na
linha de status e na barra do tmux, `em dia` não se escreve: só o que pede atenção aparece.

**Linha de cota** (2.2). `● Fonte  conta  cota  barra  NN%  estado  HH:MM BRT · em X`. A coluna de
cota traz o **rótulo do app** ("Claude 5h", "Go semanal", "Cursor Included"), e não uma janela
abreviada: os rótulos são chave de série e variam por fonte, e só o rótulo diz o mesmo que a HUD e
o bot (decisão da A05 da #439, que corrigiu o "JAN." do protótipo). A fonte e a conta só na primeira
cota da conta; a porcentagem em negrito; o "em X" em muted. O reinício segue o bot até 6 dias
("15:10", "qui 21:00"); mais longe, a data ("05/11 15:47"). Janela já vencida diz "reiniciando".
Cota sem percentual (saldo) mostra o valor no lugar da barra. Logo abaixo da cota com duração
conhecida (5 h, 7 d) e reinício futuro, a sublinha do **tempo** (#463, AI5): `tempo` em muted na
coluna de cota, a barra do tempo da janela que já passou em muted (pelo piso, como a de cota), o
número e, na coluna de estado, a primitiva Tempo × cota seguida de `· 4h51 de 5h`. O início é o
nominal (reinício − duração), a mesma regra da diagonal do app; a intervalar do MiniMax e a mensal
não têm sublinha.

**Rodapé de leitura** (2.2). Origem e idade da leitura, seguidas da contagem por estado, com cada
estado na sua cor: "lido há 38 s pelo app aberto · 9 cotas: 1 crítica, 2 em atenção, 6 em dia".

**Cabeçalho do `status --watch`** (2.4, #453). `usage monitor` em ouro e negrito, o título da moldura da
TUI, e em muted "14:23 BRT · relê a cada 15 s · Ctrl+C sai": a hora do quadro, o intervalo e como sair.
Não diz "ao vivo": com nada coletando, a tabela abaixo avisa que os números não mudam. Uma linha em
branco e a tabela do `status`, inteira, redesenhada no lugar (cursor no canto, "apaga até o fim" em
cada linha, sem limpar a tela antes), com o cursor escondido até o Ctrl+C.

**Linha de status** (1.1, 1.2). `◑ Conta · 5h NN% barra HH:MM · 7d NN% · sessão $1.84 · tok/s ·
modelo`. A conta é a que aquele CLI está usando, achada pelo diretório de configuração dele com os
links resolvidos; sem perfil que aponte para ele, a linha não mostra cota nenhuma (melhor que a de
outra conta). Acima do limiar: estado escrito e "reinicia em" no lugar da hora. O custo vem do
índice da #381, no formato da janela de Sessões do app (`$1.84`, com `+` quando há modelo sem
tarifa); sem a sessão no índice, sem custo. Leitura com mais de 10 min mostra "leitura de HH:MM".
A linha sempre sai com código 0: outro código faria o Claude Code escondê-la. Depois do percentual de
cada janela, `/97%` em muted (o tempo dela que já passou) e `✓` verde ou `▲` em `--term-warn`: a cota
atrás ou à frente do tempo (#463, AI5) — `5h 64%/97% ✓`.

**Segmento do tmux** (1.3). Uma entrada por conta: sigla de duas letras na cor da fonte (as
iniciais das duas primeiras palavras do apelido ou do nome, ou as duas primeiras letras de um nome de
uma palavra só: "Claude Max" → `cm`, "trabalho" → `tr`, "Codex" → `co`) e o **maior** percentual da
conta em negrito, sobre o fundo da barra. Estado abreviado (`crít`, `atn`) só acima do limiar. A cor
vai no formato do tmux (`#[fg=#4F8CFF]`, ou `colourN` em 16 cores), nunca em ANSI, e `#` do texto
vira `##`. Leitura com mais de 10 min acrescenta "leitura de HH:MM".

**Moldura do modo interativo** (3.1). Borda arredondada em `--term-border`. Na borda de cima, à
esquerda, `usage monitor` em ouro e negrito; à direita, o status ("14:23 BRT · ao vivo", ou
"leitura de 14:12" em `--term-warn` quando a última falhou). Logo abaixo, a linha de abas, um
separador e o corpo; no fim, outro separador e o rodapé de atalhos.

**Abas** (3.1). Numeradas e fixas: `1 Visão geral`, `2 Sessões`, `3 Histórico`, `4 Time`,
`5 Configurações`, `6 Análise`. A 6 (#463) entrou **no fim**, exceção aprovada à regra "nenhum valor
novo em enum" (decisão U3 do plano da #463), para nenhuma aba mudar de tecla. A ativa vai em ouro e
negrito sobre `--term-selection`, as outras em muted. Sem
time configurado, a aba 4 não aparece e as outras **mantêm o número**: atalho não muda de tecla.
Quando a linha inteira não cabe (a 80 colunas, em português), as inativas ficam só com o número
(`1   2   3   4   5  [6 Análise]`) e a ativa mantém o nome: nenhuma aba some nem é cortada no meio.
Sem cor não há fundo de seleção: a ativa troca os espaços que a cercam por colchetes
(`[1 Visão geral]`), com a mesma largura, para a linha não andar entre os modos.

**Rodapé de atalhos** (3.1). A tecla em negrito, o rótulo em muted, dois espaços entre pares. Os
atalhos da aba vêm primeiro, os comuns depois (`1–6 aba`, `r atualizar`, `? ajuda`, `q sair`).
Quando não cabem, saem **pares inteiros**, nunca meio par: primeiro `r atualizar` e `1–6 aba` (a
ajuda lista todos), depois os da aba, do último para o primeiro; `? ajuda` e `q sair` ficam sempre.
Com um campo de texto aberto (4.2), só `enter grava` e `esc desiste`: ali `q`, `r`, `?` e os
dígitos são texto.

**Lista e detalhe** (3.1, 4.2). Coluna de 21 células com cabeçalho em maiúsculas muted. O item
selecionado leva `▸` em ouro e fundo de seleção. Um divisor `│` e, à direita, o detalhe.

**Tabela** (3.2, 3.4). Cabeçalho em maiúsculas, muted e negrito. Números alinhados à direita e
custo em negrito. A linha selecionada leva `▸` e fundo de seleção. Modelo sem tarifa leva `+` no
custo, com nota de rodapé. Na 3.4, a marca de presença vem logo depois do `▸` e a palavra do estado
está sempre escrita ao lado ("trabalhando · 1 sessão", "app aberto", "ausente · há 2 h").

**Sparkline** (3.1). Uma célula por meia hora em `▁▂▃▄▅▆▇█`, na cor da fonte, com `┆` muted no
reinício da janela: as últimas 24 h da primeira cota no detalhe da Visão geral. A célula leva o
maior uso lido nela, pelo piso; sem leitura fica em branco. Reinício é a leitura em que a janela
anterior já tinha acabado (o fim mudou e ficou para trás), comparada com a última leitura que
conhecia o fim: numa janela corrida o fim anda a cada leitura, e a leitura ociosa vem sem fim.
Em tela estreita a trilha perde o começo, nunca o agora. Até a #463 era também a aba 3.

**Tabela de janelas** (3.3, #463 AI4). A aba 3 lista as janelas de cada cota com percentual, na ordem
do painel, cortadas pelo mesmo domínio do Histórico do app (`QuotaWindowSummary`). Bloco por cota:
`● trabalho Claude 5h  91% crítico · 7 janelas no período · 1 esgotou`. Uma linha por janela, a mais
nova primeiro e no máximo 8 (as outras viram `+N janelas mais antigas`), sob o cabeçalho fixo `INÍCIO
· ATIVA · PICO · COMO TERMINOU`: a primeira leitura (`23/10 15:09`), a faixa ativa (`15:09–19:07`, ou
`20/10–21/10` quando atravessa dias, `—` sem subida), o pico numa barra de cota de 10 células e o
número, e o fim — `aberta · reinicia 19:30` e `sobrou 4%` em muted, ou `▲ esgotou após 3 h 15 min ·
parado 1 h 30 min` em `--term-crit`, contado da primeira leitura (o início nominal a API não informa);
sem espaço, o "parado" sai inteiro. Janela que já chega esgotada na primeira leitura do período diz
`▲ já esgotada na 1ª leitura`, nunca "esgotou após 0 min". Cota sem janela (saldo, intervalar sem reinício conhecido) diz
`sem janela no período`. `↑ ↓` andam pelas janelas de todas as cotas, `← →` trocam o período (24 h, 7
dias, 30 dias) e a tabela rola até a janela escolhida.

**Gráfico alto** (3.3b, #463 AI1). `enter` numa janela troca a tabela por oito linhas de colunas, de
`--term-*` da fonte: a coluna cheia em `█` e o topo nos oitavos `▁…▇` (64 degraus); zero medido no
degrau mais baixo em muted, sem leitura em branco. Eixo Y escrito `100% ┤`, `50% ┤`, `0% ┤` (glifos da
moldura), base `╰───┆` com o reinício no fim, e embaixo início, meio e reinício (hora numa janela curta,
dia e mês na semanal). Do início nominal (reinício − 5 h ou 7 d; sem duração conhecida, a primeira
leitura) ao reinício, até 60 colunas; a coluna é a última leitura até o fim dela, e na janela aberta nada
depois de agora. Título `rótulo · janela de 23/10 15:09 a 20:09 · uma coluna = 5 min`. Frase: aberta,
`64% usada com 97% da janela já passada · ✓ 33 pp atrás do tempo`; fechada, `pico 96% · sobrou 4%` ou o
pico e como esgotou. Abaixo, em muted, a faixa ativa e o ritmo (`ritmo 13 %/h`, por hora observada, o nome do Histórico do
app; "ritmo médio" é o da aba 6, desde o início nominal). `esc` volta à tabela.

**Aba Análise** (3.6, #463 AI2). A janela "Análise" do app no terminal, para as contas com índice
CLI (Claude Code e Codex), uma de cada vez (`← →`, com `conta 1 de 3` à direita). As duas janelas lado
a lado a partir de 80 colunas (abaixo, uma embaixo da outra): título `JANELA 5H` na cor da fonte, o
veredito do card do app (`✓ cabe até o reinício` verde, `▲ esgota antes do reinício` em
`--term-crit`), a barra de cota de até 30 células, o reinício e três linhas — ritmo na última hora,
ritmo médio e "para caber", que só dá um número quando a janela esgota antes (`no máximo 17 %/h`;
senão `o ritmo de agora basta`). Depois, a corrida de cada janela e as últimas 24 h numa escala só
(% da cota 5h, quatro linhas com o eixo escrito até a hora de maior consumo) com a vazão numa linha
própria, `tok/s`, na escala dela: duas grandezas nunca dividem o mesmo eixo. O corpo passa da tela:
`↑ ↓` rolam. Os mesmos dados da janela do app e do `/analise` do bot (`SessionAnalysis`), lidos dos
bancos em somente leitura; sem o índice CLI, a vazão fica não medida.

**Corrida** (2.5, 3.6, #463 AI3). Esgotar × reiniciar de uma janela, na mesma régua: título
`5h · 62% usada · ▲ esgota antes do reinício` e, à direita, `régua: agora até +2 h 17 min`; uma barra de
cota para `reinicia` (muted) e uma para `esgota` em cada ritmo medido (última hora e médio). A régua vai
até o mais longe que se desenha, sem passar da duração da janela: o que esgotaria depois dela diz
`mais de 7 d no ritmo médio`. Esgotar antes do reinício vai em `--term-crit`; ritmo parado diz
`parado: não esgota neste ritmo`, sem barra. É o bloco do comando `analysis` e da aba 6.

**Tempo × cota** (#463 AI5). A cota usada menos o tempo da janela que já passou, em pontos percentuais:
`✓ 33 pp atrás do tempo` em verde (cabe no ritmo de até aqui) ou `▲ 40 pp à frente do tempo` em
`--term-warn` (esgota antes). Zero é `no compasso do tempo`.

**Composição de tokens** (3.2). Segmentos `█` nas cores da série (`--term-input`, `--term-output`,
`--term-cread`, `--term-cwrite`), com legenda `■` e a porcentagem de cada série. Sem Unicode, o
segmento e a legenda levam a letra da série, uma por série (a inicial colidiria nos dois caches).
Tokens abreviados com uma casa no separador do idioma (`4,8M`, `136K`), nunca no do locale.

**Modelos da sessão** (3.2, #445). Abaixo da composição, um modelo por linha: nome na cor da fonte,
a fatia em negrito alinhada à direita, uma barra de 16 células na cor da fonte e, em muted, `lido N ·
gravado N` (cache lido e gravado daquele modelo). A legenda da primeira linha é `modelos`; a da segunda,
a base da fatia: `% do custo` (custo a preço de tabela) ou `% tokens` quando nada na sessão tem tarifa
(o Codex). Modelo sem tarifa numa base de custo leva `sem tarifa` no lugar da fatia e nenhuma barra,
nunca 0%. No máximo três linhas; com mais modelos a terceira vira `+N modelos`. Na tabela, a coluna
MODELO mostra o que mais pesou e `+N` quando a sessão trocou de modelo. Sem Unicode, a barra é a de
colchetes e o separador é `-`; nenhum glifo novo.

**Agentes** (3.2). Coluna `AG` depois de DURAÇÃO: o número de subagentes da sessão do Claude Code, ou `—`
sem agente e no Codex (sem leitura). Na selecionada, com agentes, a linha `agentes  N · tempo ativo` e
uma linha por agente (até três, a última com `╰`; acima disso, `+N agentes`): tipo ou descrição, o estado
escrito (`executando`, `concluído`, `parado`), tempo e tokens. Ramos `├` e `╰` da tabela de glifos; sem Unicode, `+` nos dois, como a moldura ASCII.

**Caixa** (3.5). Borda arredondada e título opcional na cor de acento. Usada para a ajuda e para
qualquer sobreposição. Nunca há caixa dentro de caixa.

**Campo de configuração** (4.2). `[x]` em verde e `[ ]` em muted, valor ajustável `‹ 70 ›` com as
setas em ouro (em muted quando não há vizinho), campo de texto `[ valor ]`, ação em ouro e
informação só de leitura com o rótulo em muted. A linha selecionada leva fundo de seleção; em
edição, `[ texto▏ ]` com o cursor em ouro, e o segredo não ecoa nada, nem o tamanho. Ação que
apaga ou invalida algo pede um segundo `enter` ("enter de novo confirma", em `--term-warn`). A nota
de um campo vai em muted à direita e sai quando não cabe inteira. No alto da seção, à direita,
quando a mudança vale (a mesma frase dos comandos da #440: "o serviço já está usando", ou o aviso
de reinício em `--term-warn` no proxy). O resultado da mudança é a saída do comando, no pé do corpo.

**Faixa de aviso** (6.2). `▲` em `--term-warn` e a frase do que houve; abaixo, em muted, o que
está sendo mostrado e quando tenta de novo.

**Passo do assistente** (4.1). `N/5` mais o título em negrito; perguntas com o padrão entre
colchetes, em muted (`[S/n]`); resultados com `✓` verde ou `–` muted, mais uma consequência em
muted.

**Resultado de comando** (4.3, 5.1). `✓ ação` mais uma consequência em muted ("o serviço já está
usando"). Aviso com `▲` e, se houver o que rodar, o comando na linha de baixo, indentado.

**Aviso do modo interativo** (3.2, 4.2). O resultado de uma ação (o CSV, uma mudança da aba 5) nas
últimas linhas do corpo, sobre o que estiver ali, até a próxima tecla: `✓` verde ou `▲` em
`--term-warn` e a frase, que quebra por palavra (até três linhas além da primeira, alinhadas depois
do glifo); o detalhe (o comando a rodar, a ressalva do teste) vem abaixo, em muted. Enquanto a
mudança é aplicada (testar uma chave ou esperar o coletor leva segundos), "aplicando…" em muted,
sem glifo. Não há animação: a tela só diz que está trabalhando.

## Texto

- **Idioma: o do app.** Decidido pelo dono na #439 (2026-10-21): toda saída de terminal, inclusive
  `--help`, `--version` e `--diagnostics`, segue a `LanguageSelection` (preferência gravada ou
  `--locale`). Isso revoga a regra "inglês/ASCII" do #418, cujo motivo continua valendo e é
  tratado de outro jeito: **console que não é UTF-8** (o do Windows sem página 65001) recebe os
  glifos da coluna ASCII e o texto **sem acento** ("critico", "atencao"). Nomes de comandos,
  opções, ajustes e campos do `--json` são sempre em inglês. **Exceção:** as mensagens de uso
  incorreto (opção desconhecida, valor inválido) seguem em inglês e ASCII, porque nascem no parser,
  antes de o idioma ser lido das preferências; a ajuda para onde elas apontam sai no idioma do app.
- Hora sempre em BRT: "15:10 BRT", "em 47 min", "em 1d06h", "qui 21:00".
- Comandos no formato `usage-monitor <verbo> [objeto]`. Ajustes com nome em inglês e pontos
  (`alerts.quota.thresholds`), estáveis entre versões, porque viram contrato de script.
- `check` sai com código pelo pior estado: 0 em dia, 1 atenção, 2 crítico, 3 sem leitura. Com
  `--max <n>`, 2 quando alguma cota chegou a n%, senão 0. O 2 coincide com o de uso incorreto do
  #418; script que precise separar os dois lê o `status --json`.
- `--json` é contrato: campos em inglês e `snake_case` (o estilo do `/api/snapshot`), versão no
  campo `version`, uma lista plana `quotas`, nenhum segredo, caminho ou e-mail. Desde a #463, cada
  cota traz `window_starts_at` (início nominal) e `time_elapsed_percent` (0–100, pelo piso), `null`
  sem duração conhecida ou sem reinício; a versão não subiu. O `analysis --json` (#463) segue a mesma
  regra, com versão própria: contas (`source`, `source_name`, `account`) e, em cada uma, as janelas com
  ritmos, projeção, `verdict` (`fits`/`runs_out`) e quando esgota em cada ritmo, mesmo depois do reinício. Campo novo pode
  entrar; campo existente não muda sem subir a versão. Em saída que não é UTF-8, o que não é ASCII
  sai como `\uXXXX`, e nunca como `?`.
- Cada cota tem um **id estável** para scripts: `fonte[:conta]:cota`, em minúsculas, sem acento,
  com hífen no lugar de espaço (`anthropic:pessoal:claude-5h`, `opencode_go:go-semanal`). Sai do
  rótulo gravado, então não muda com o idioma.

## Comportamento que o visual pressupõe

- **Um só coletor por pasta de dados**, pela mesma trava de instância única do app: no desktop o
  dono é o app, no servidor é `usage-monitor service`. O resto só lê.
- **A leitura pronta é o `dashboard-cache.json`** que o app já grava, de forma atômica, a cada
  coleta (o mesmo que reidrata a HUD no arranque). Não existe um segundo arquivo de retrato: um
  dono só para "a última leitura de cada conta".
- **Configurar pelo terminal muda os mesmos arquivos que o app usa, e quem os escreve é um só.**
  Com coletor vivo (app ou serviço), o terminal manda um pedido (`~/.usage-monitor/control/`) e o
  coletor aplica pelos mesmos caminhos das Configurações e do bot, na hora, exceto o proxy, que vale
  depois de reiniciar (a mesma regra do app). Sem coletor, o terminal grava direto. Sem resposta em
  10 s, o pedido é recolhido e a saída diz que nada mudou (decisão D1 da #440).
- **Sem bibliotecas gráficas o motor roda** e o bot do Telegram manda texto no lugar da imagem: o
  Skia exige `libGL`, `libX11` e `fontconfig` (medição da A01 da #440).
- Sem tela não há bandeja: avisos vão para o Telegram e para o registro de `alerts`.
- Tema, HUD, escala da interface, cor e emoji por conta não se aplicam ao terminal.

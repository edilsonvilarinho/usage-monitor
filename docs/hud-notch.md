# Barra HUD — notch: decisões e histórico

> Movido do `CLAUDE.md` em 2026-09-27 pela skill `usage-monitor-token-cleanup` (#319). O `CLAUDE.md` guarda as regras curtas e aponta para cá; o texto abaixo é o original, com os links relativos ajustados a este diretório.

**Barra HUD — notch** (`HudWindow.kt` + `HudNotch.kt` + `HudBalloon.kt` + `HudHandles.kt` +
`HudNotchGeometry.kt` + `HudModel.kt` + `AppShellActions.kt` + `CardActions.kt` + `AppUsageRing` +
`HudWindowPreferences.kt` + `AppWindowAnchor.kt`; issue #164, redesenhada no plano
[`profundidade-movimento-hud-notch-execucao.md`](planos/profundidade-movimento-hud-notch-execucao.md)):
**o único modo de visualização do app** desde setembro de 2026 (plano
[`hud-modo-unico-execucao.md`](planos/hud-modo-unico-execucao.md)): a janela principal com o dashboard,
o modo somente cards e o seletor de modos saíram. O que existe é um **notch colado numa borda da
tela** numa janela própria, transparente, sem decoração e sempre no topo (`HudWindowHost`), sempre
composta. Ela é a âncora do app (`anchorAppWindow`): pai do diálogo de arquivo, alvo da captura do
relatório de bug, janela ativada pela bandeja e pela segunda instância, e o ponto em que o ACK de
atualização sai. O desenho vem do Codenotch; a regra de conteúdo vem das seis versões da barra de
linhas que ele substituiu. `HudEdge` é enum novo.
- **Um anel por conta, um arco por cota** (`AppUsageRing`, até três concêntricos). **A janela mais
  longa fica por fora** (`HudAccount.rings`, issue #278): mensal, semanal, a janela curta, e saldo e
  créditos (`REPORTED`) por dentro. Na ordem da API a 5h ficava por fora da semanal, o contrário de
  como se lê um alvo. A seleção continua sendo as três primeiras cotas; só a ordem muda, e é estável.
  O pulso de atenção segue o anel da cota em foco (`attentionRingIndex`), não o de fora fixo. No
  balão cada cota leva um glifo dos anéis com o dela aceso, e a descrição do anel diz a posição em
  palavra ("anel externo 7d 9% · anel interno 5h 28%"). O Codenotch faz um anel por fornecedor com a pior janela, e um percentual só
  esconde a 7d estourada atrás de uma 5h em 12%. Ao lado, **uma linha por anel com a janela**
  (`HudAccount.stripLines`: "7d 72%" sobre "5h 45%", na ordem dos anéis) e a **palavra do estado**:
  cor nunca informa sozinha. Cota sem projeção tem a trilha em **anel de detritos** (J7, rodada de
  opções em HTML): no lugar da parede de vidro, fragmentos irregulares de comprimento, vão,
  espessura, raio e brilho (cerca de um em três dourado) que ficam dentro do tubo e orbitam cada um
  na sua velocidade, os de dentro mais rápido. Tabela fixa em `GargantuaDebris.kt` (semente 31, a
  mesma do protótipo), laço de 128 s (`debrisCycleMillis`) com voltas inteiras, então não salta.
  Contínuo, atrás de `AppMotionPolicy.continuous`; parado, é o quadro zero. A fase só roda quando
  algum arco está sem projeção.
  - **Era um tracejado cinza a 6%** (traço = espessura, vão = 1,4×). Sumia no fundo escuro e não
    falava a língua do disco; a forma diferente continua sendo o que diz "sem veredito", não a cor.
    As alternativas J1–J10 estão na tabela da skill `usage-monitor-visual-options`.
  - **Era um número só, o da cota em foco, sem dizer a janela** (issue #286). O foco é o pior risco, e
    ele troca de janela sozinho: o mesmo lugar dizia 45% numa coleta e 72% na seguinte sem nada ter
    mudado no consumo. As linhas não mudam de lugar. A janela vai em `onSurfaceVariant` e o número em
    `onSurface`; a cor de risco fica no arco e na palavra, senão ela informaria o estado sozinha.
    **Exceção desde a #322** (`HudAccount.emphasizedStripLineIndex`): em `Atenção`/`Crítico` o
    **número** da pior janela vai no tom — a pílula ao lado escreve o estado, e o tom só aponta qual
    janela o causou. Em dia nenhum número ganha cor: pintar de verde todo percentual somaria cor sem
    informar nada. O rótulo da janela continua neutro. Conta
    de cota única continua com o número em `labelMedium`, sem rótulo. O preço é a espessura: cada
    janela é uma linha `labelSmall` de 14dp (`HUD_STRIP_LINE`), e o notch de cima fica nos 44dp do anel
    com uma, 46dp com duas e 60dp com três (a palavra em pílula, #322). **O foco continua** (`HudAccount.focusIndex`/`focusLine`) no pulso de
    atenção, na célula compacta e na bandeja, onde não cabe uma linha por anel. A palavra continua
    sendo a do **pior** risco da conta: com as janelas à vista ela resume a conta, não um número.
  - **A palavra é uma pílula tonal** (`AppStatusPill`, issue #322): ponto, palavra no tom e fundo do
    tom a 8% (`STATUS_PILL_TINT_ALPHA`). Solta, tinha o peso dos percentuais e o notch lia "flat". Os
    8% são medidos: com 14% o verde do tema claro caía para 4,17:1, e `AppStatusPillContrastTest`
    guarda os três tons nos dois temas. A geometria lê as constantes da primitiva
    (`statusPillWidth`/`statusPillHeight`) e soma 1dp de arredondamento — sem ele,
    `HudNotchTextFitTest` media até 0,6dp a mais entre 110% e 144%. Com duas janelas o notch de cima
    vai a 46dp (28 das linhas + 18 da pílula). O estado sem contas continua `AppStatusIndicator`.
  - **Com contas demais para a borda a faixa fica compacta** (`HudNotchSizes.compact`, E9): se a faixa
    completa passa de `hudMaxAlongFraction(edge)` do comprimento da borda — 45% em cima e embaixo, 80%
    nas laterais (L1) —, cada conta vira a célula do
    Codenotch — anel e a cota em foco com a janela embaixo (`focusLine`, "7d 72%"), sem a palavra. Com sete APIs numa tela de notebook a faixa
    completa atravessava a borda de cima; compacta ela cai para menos da metade. A palavra não some da
    HUD: fica no cabeçalho do balão e na descrição do anel. Com poucas contas nada muda.
  - **O teto é por borda** (L1, rodada de opções em HTML). Era 45% em toda borda, e três contas de
    duas janelas na lateral de uma tela de notebook já compactavam: a faixa perdia a segunda janela e a
    pílula, e o usuário leu isso como dado escondido. Os 45% vêm da borda de cima, que divide espaço
    com títulos e abas; nas laterais não há nenhum dos dois, e o teto passou a 80%.
    `HudNotchGeometryTest` prende as três contas completas na lateral e compactas com o teto de cima.
    Recusadas: L2 compactar só as contas em dia (a palavra "Normal" ficaria só no balão), L3 um degrau
    sem pílula e L4 duas colunas na lateral.
  - **Na lateral, a conta de menor uso recolhe antes (#596).** Se a coluna completa ainda passa de 80% da borda
    vertical, a conta com **menor uso** sai primeiro. Uso da conta = a maior `fraction` das suas cotas (0 sem cota);
    empate, a de cima. Ela vira a célula minimizada (anel de 28 dp e cota em foco, como #576), uma por vez, até
    caber. Sem botão de restaurar: volta sozinha quando houver espaço, e `hudMinimizedAccounts` não muda. Se nem
    assim cabe, fica o compacto. Só a borda vertical; a horizontal (45%) não muda. Regra em `hudAutoMinimizedTargets`
    e `applyHudAutoMinimize` (`src/desktopMain/kotlin/com/usagemonitor/HudAutoMinimize.kt`), aplicada em `HudWindow.kt`.
- **As minimizadas viram um buraco negro nas quatro bordas (#600; cima e embaixo desde #612).** As contas minimizadas
  (manuais #576 e automáticas #596) saem da fileira e viram **uma** célula só, depois da última completa, com vão de
  12 dp: na coluna, na base; na faixa, no fim, e nela o voo segue o eixo X. Um anel de 40 dp, sem texto (a contagem
  fica só na descrição semântica, #612). Quem entra é `hudColumnArrangement`
  (`src/desktopMain/kotlin/com/usagemonitor/HudBlackHole.kt`). Passar o mouse no buraco abre a lista de quem está
  dentro (#612, reverte o clique da #602); uma linha abre o balão da conta com "← N no buraco". Detalhes na seção
  "Buraco negro das minimizadas (#600)". O auto-minimizar segue só na vertical; a horizontal não recolhe sozinha.
- **O notch não cresce; o detalhe é um balão de uma conta só** (`HudBalloon`), como o card do
  Codenotch: o ponteiro sobre um anel abre, ao lado do notch e do lado de dentro da tela, o balão
  **daquela** conta — o painel com todas as contas empilhadas saiu (rodada 3). Cabeçalho com marca,
  título e estado; por cota o título do card ("Sessão 5h") e "Reinicia 22h59" (#189) — semanal e
  mensal com a data no lugar do dia da semana, "Reinicia 27/10 21h00" (#474: "Qui 15h47" na mensal era
  qualquer quinta do mês; dia, data e hora juntos deixavam 33dp para o título na caixa de grupo, e
  "Mensal" mede 43dp, `HudNotchTextFitTest`) —, barra e,
  desde o F10, **"32% restante"** à esquerda na cor do texto e **"68% usado"** à direita, apagado
  (`HudUsedLeft` por `hudUsedLeft`: usado truncado como o anel, restante derivado do usado exibido,
  "<1%" nas duas pontas, nada para saldo e atividade observada; para o leitor de tela a linha continua
  uma só, "68% usado · 32% restante"); cotas do mesmo grupo
  (Antigravity, Cursor) numa caixa sob o nome dele, com o nome numa linha própria e a caixa de 1dp, raio médio e 8dp de margem interna; na Anthropic (#748) cada modelo semanal (Fable) tem a sua caixa com "Semanal" dentro, e "Todos os modelos" (a semanal geral) só aparece numa caixa quando a conta tem um desses modelos; o rodapé **"Plus · via Codex"** — plano e origem da
  leitura, `hudSourceOrigin` com `when` exaustivo sobre `ApiSource`; e os **botões do card**. A cauda
  (a cunha do `TooltipTail` do Codenotch) aponta para o anel, e trocar de anel repete a abertura pelo
  jato a partir do anel novo (ver as alças, abaixo).
- **Instalação nova** (issue #277, revista com a HUD como único modo): sem API habilitada o notch diz
  "Nenhuma API" em vez de "Carregando" (`hudFallbackLabel`), e as Configurações abrem sozinhas uma vez
  por arranque (`OpenSettingsWithoutApis` em `Main.kt`) — fechá-las não as reabre, e a engrenagem
  continua levando até lá. A troca automática da janela padrão para a HUD na primeira coleta
  (`hudDefaultPending`, notificação com os caminhos de volta) saiu junto com a janela padrão.
- **Sinais de sessão CLI no balão** (`HudSessionSignal` + `hudSessionSignals`; issue #265): o aviso
  "Sessões CLI" (um `AppBanner` desde o F10, com o tom do sinal mais grave só na barra de 2dp —
  `hudSessionSignalsTone`; altura `hudSessionBannerHeight`), entre as cotas e o rodapé, só quando há o
  que dizer. Uma linha de detalhe por sinal: contexto
  saturado, contexto crescendo (as duas contagens saem do mesmo `SessionPulse` que faz o botão de
  sessões piscar) e sem resposta (`stalledSessions`, que antes só ia para a bandeja). O texto usa as
  palavras do dado — "Contexto saturado · 1 sessão", "Sem resposta há 2h10" — e **nunca** "Atenção",
  que é a palavra do risco de cota, nem "aguardando você": a sessão sem resposta é o pedido do
  usuário esperando o modelo, o contrário disso, e há teste afirmando as duas proibições. Sessão sem
  resposta **com perfil nulo não acende conta nenhuma**, pelo mesmo motivo de sempre: conta nula não
  é "todas as contas". O notch em repouso não muda — o pulso âmbar continua sendo só do risco de cota.
- **Os botões do card têm dona única** (`cardActionsFor`): histórico sempre, sessões CLI na Anthropic,
  sessões Codex CLI no Codex, uso e presença do time na conta marcada. A barra do card e o balão compõem
  o mesmo `CardActionButton`; o balão acrescenta "atualizar só esta conta". As ações moram em
  `AppShellActions`, montadas **uma vez** por `buildShellActions` (`AppShellActionsFactory.kt`) e consumidas pelo `DashboardScreen` e pelo host.
- **Alças nas pontas** (`HudHandles.kt`), o `MoveHandle` e o `SettingsOrb` do Codenotch: com o notch
  aberto, a **mão** (ponta de perto) move — **só ela**: arrastando pelo corpo o notch saía do lugar
  quando a intenção era clicar num anel — e a **engrenagem** (ponta
  de longe) abre o balão com **tudo o que o rodapé oferece**: contagem (o único lugar dela na HUD), os três modos de janela em
  linhas (o menu do rodapé é `Popup` e seria recortado pela janela) e o próprio `FooterActionGroup`.
  Paradas, as alças são um arco de um quarto na margem de sombra que a janela já tem — nenhuma área
  nova engolindo clique. Carregando, a mão **fica na composição**: tirá-la cancelaria o gesto.
  - **A engrenagem abre no hover, como o anel** (#317). O clique também abre e **nunca fecha**: com o
    hover abrindo, alternar fecharia o balão que o próprio ponteiro acabou de abrir. Fechar é sair do
    notch ou passar num anel. O reinício do app continua sendo o clique no botão do balão — abrir no
    hover não torna o reinício um gesto de rotina.
  As alças entram **deslizando de dentro do notch**, com fade e escala pela mola `GENTLE`. O balão
  (de conta e da engrenagem, o mesmo) abre pelo **jato relativístico (B3)**: um feixe fino sai do
  centro do anel pela cauda e atravessa o balão, que se desdobra ao longo da borda a partir da linha
  do feixe (`jetOpenMillis` 520ms); fechar dobra de volta e recolhe o feixe para dentro do anel
  (`jetCloseMillis` 240ms). Quadro puro em `GargantuaBalloonJet.kt`, movido pela transição do
  `AnimatedVisibility` (a saída espera o quadro terminar); recorte e feixe desenhados pelo `HudBalloon`
  sem mudar a caixa, e o feixe atravessa o notch por fora dela. O recorte da janela volta
  `jetCloseMillis` + 60ms depois de recolher, senão cortaria o fim do fechamento. Escolhido entre 5
  protótipos HTML (onda de choque, lente gravitacional, jato, luz de acreção no contorno, ondas
  gravitacionais). **Trocar de anel (ou ir para a engrenagem) com o balão aberto repete o jato a partir
  do anel novo**: o balão salta para lá (`HudBalloonPlacement.index`), sem deslizar nem crossfade — o
  usuário pediu a animação também na troca, e desdobrar enquanto desliza lia como tremor.
- **Identificação, como no Codenotch e no ai-usagebar**: a **marca do fornecedor** (`AppProviderMark`)
  no miolo de cada anel, na cor do texto — em volta dela os arcos já carregam a cor de risco —, e no
  cabeçalho do balão no acento da fonte. O rótulo da conta é o **título do card**
  (`ApiUsageStats.displayTitle`, dono único: "Anthropic — Padrão"); a HUD mostrava só "Padrão" e
  escondia de quem era a conta. O **plano** ("Max 20x", "ChatGPT Plus") vem no rodapé do balão e na
  descrição do anel. O anel passou de 28 para 36dp para a marca caber no miolo, e de 36 para 44dp (issue #322) porque
  a marca ainda ficava pequena: 14dp com duas janelas e 8,4dp com três. A fórmula de `hudRingMarkSize`
  não mudou; com o anel maior ela dá 25,2 / 19,6 / 14dp.
- **Resumo na bandeja** (`hudTraySummary`): o tooltip do ícone lista cada conta com o percentual em
  foco **e a janela dele** — "Usage Monitor — Anthropic — Padrão 7d 87% · Codex 0%" (#286) —, cortado com reticências nos 127
  caracteres do `szTip` do Windows.
- **A ordem é a dos cards** (`orderedByCardOrder`, em `buildHudAccounts`), nunca a do risco: com o
  risco mandando, a primeira conta trocava sozinha. `buildHudAccounts` é função pura de `commonMain`
  com teste próprio — a regra morava inline no antigo `main()`, sem teste.
- **Forma** (`HudNotchShape`): reta e rente na borda, cantos de 14dp do lado de dentro e **ombros
  côncavos** de 8dp ligando os dois. Isenta do teto de raio de 10dp: é silhueta, não painel. Desenhada
  para o topo e levada às outras bordas refletindo/girando os pontos, de controle inclusive.
  Profundidade `DIALOG`.
- **Corpo: horizonte de eventos** (M1, `GargantuaHorizonBody.kt`, `Modifier.gargantuaHorizonBody`;
  2026-09-29). Pedido: a barra "mais alinhada ao tema Gargantua" — o tema morava só nos anéis, e o
  corpo era a laje plana de qualquer painel. Nos temas escuros o fundo vira o núcleo escuro
  (`AppGargantuaTokens.horizon`, `#07080B`, um degrau acima do `core` para o miolo de cada anel não
  sumir), sem o brilho de topo, com um filete de luz quente a 8% rente à borda por dentro. Em qualquer
  tema a borda é um **anel de fótons** de 1dp com Doppler, na direção do disco do anel: brasa embaixo à
  esquerda, dourado, quente em cima à direita (`gargantuaHorizonRimColors`). Nos temas claros a
  superfície do preset e o brilho de topo ficam — o texto é `onSurface`, e um corpo escuro o
  apagaria —, e a borda usa brasa/poeira/dourado, mais opacos, para aparecer no claro. Escuro ou claro
  sai da luminância da `surface`, não de uma lista dos 26 presets. O brilho **respira** entre 85% e
  100% em `horizonBreathMillis` (6s), só com `continuous && !reduced`; sem isso fica o quadro zero
  (92,5%). O laço é lido só no desenho: repinta a borda sem recompor o notch. Pintura dentro da mesma
  caixa, nenhuma geometria muda. Balões e alças continuam na superfície do tema. `HudNotchTest` mede o
  corpo e a borda nos dois temas e a respiração com e sem a política. Escolhida entre dez protótipos
  HTML: M2 disco na borda da tela, M3 lente gravitacional, M4 poço do espaço-tempo, M5 luz de
  acreção, M6 fóton no contorno, M7 jatos entre as contas, M8 silhueta de maré, M9 vidro fumê, M10
  órbita que liga as contas.
- **Corpo: céu de estrelas e poeira (#602; antes três camadas que caíam, #586/#590/#592).** O usuário viu "flocos de
  neve" nas três camadas caindo em +y, no rastro de 5 px e no brilho em cruz; os três saíram. Hoje: uma camada de 120
  estrelas (28% grandes, raio 1,6–2,0 dp e alfa base 0,9; as demais 1–1,5 dp e alfa 0,45–0,8; alfa final ×0,20) que
  deriva na **horizontal** a 1 dp/s, com volta contínua na largura, e 600 grãos de poeira estelar parados (raio 0,5 dp,
  alfa (0,05–0,25)×2, `AppGargantuaTokens.dust`, ×1,2 no claro). Cintilação 0,8 + 0,2·sen com períodos de 1,5/1,6/2,0/2,4 s
  (divisores do laço de 240 s; o JSON da rodada AY5 pedia (3–6 s)·2/4,5). Valores do JSON escolhido no protótipo
  `prototipos/issue-602/az-fluxo-poeira/`. Cada anel segue como poço (a estrela desvia em curva, sem rastro) e as caixas
  de texto e pílula seguem proibidas. O raio do poço é limitado ao anel da conta (64 dp) e, no buraco, ao anel central de 40 dp (#612) (`maxRadiusPx` de
  `hudStarfieldWells`, #611): o buraco registra a célula inteira como anel, e com raio de célula o sorteio recusava
  todo ponto da órbita — o usuário viu a célula sem céu nem poeira (`HudBlackHoleStarfieldTest`). Escuro: `hot` com 18% em `gold`; claro: tinta `--fg` com alfa 0,55 e raio ×1,5.
  `HudStarfield.kt` é o quadro puro; `HudStarfieldCanvas.kt` desenha. Só anima com `AppMotionPolicy.continuous` e sem
  "reduzir animações" (quadro em t = 0); a barra recolhida não tem campo.
- **Capturas (#590, #592).** Anel **sem** execução: uma captura a cada 30 s, a partir de 4 s (8 por laço), em rodízio
  só pelos poços ociosos (`idle[n mod ociosos]`, escolhido no início absoluto da captura), no ângulo `n·2,399963`.
  Anel **em execução** (`sessionActive`): filamento contínuo de 1,5 estrela/s em grade absoluta `k·2000/3` ms, braço
  `0,6 + i·0,9` rad com jitter ±0,125 por hash de `(i, k)`; o canvas guarda por anel a janela de atividade
  (`activeSinceMs`/`activeUntilMs`, semiaberta): ligar não faz estrela surgir no meio do voo e desligar deixa os
  voos em curso terminarem. O arco de execução do `AppGargantuaRing` **continua** — com "reduzir animações" o campo
  para e é ele, parado, que mostra o anel em execução (#592). A estrela espirala para dentro do anel em 3 000 ms (`r(s) = 2,4R(1−s)^1,6 +
  0,55R·s`, `θ = θ0 + 3π·s`), deixa um rastro dos últimos 10 dp (alfa .9→0, largura 1,6→.4) e some com um
  lampejo de 200 ms no ponto final. Desenha atrás do anel, depois das estrelas. Lampejo: no escuro alfa ≤ .6; no
  claro, em tinta, alfa ≤ .35, porque branco sumiria no branco. Ponto dentro de caixa proibida tem alfa zero.
  Com animação reduzida não há nenhuma captura.
- **Leitura reforçada no claro (#590).** Só na HUD clara: prefixo em `onSurface` alfa .78 com peso Medium; valor
  em SemiBold, e o valor em atenção também. Pílula com contorno de 1 dp do tom a 35% e fundo mantido em 0,08
  (o 0,14 reprova AA no verde claro). Parede do vidro com alfa .22 (era .10). Detritos do arco tracejado ×1,6.
- **Clique em pixel transparente é engolido** — medido no Windows 11, com os renderizadores padrão,
  `SOFTWARE` e `OPENGL` (C11 do plano). Por isso a janela parada só aceita clique no notch: ela tem
  sempre o tamanho da aberta, e a área de clique é recortada por `Window.shape` (`hudRestHitRegion`:
  notch recolhido mais a margem de sombra de 16dp nas bordas de dentro). Quando o ponteiro entra o
  recorte sai **antes** de o balão abrir; ao sair, o balão some (150ms de espera contra o `Exit` de um
  quadro na divisa) e o recorte volta **depois** (200ms). **Nenhum redimensionamento AWT por quadro** —
  era o tranco da barra anterior, que interpolava a janela. O hover é a **união** de corpo, balão e
  alças: o caminho do anel ao balão passa pela cauda, que é opaca e do balão.
  - **A janela não muda de origem nem de tamanho ao abrir** (`hudDockedWindowBounds`, issue #294).
    Janela transparente que muda de origem mostra um ou dois quadros do conteúdo antigo no lugar novo
    — medido no Windows 11 com captura de tela, com o redimensionamento do Compose (tamanho e posição
    em duas chamadas AWT), com `setBounds` numa chamada só e com ele aplicado antes do estado. A E11
    fixou a origem só ao longo da borda; na direita e embaixo a espessura ainda andava, e o notch da
    direita aparecia 274px para dentro da tela a cada abrir e sumia a cada fechar (spike da #294:
    39–49 de ~668 quadros fora do lugar). Com a janela fixa e o recorte alternando: **0 de 670**, e o
    clique fora do recorte chega à janela de baixo (sem recorte, engolido).
  - **O recorte também corta a pintura**, e por isso a sombra e os arcos de dica das alças cabem na
    margem de 16dp. Sem suporte a `PERPIXEL_TRANSPARENT` o `setShape` lança e a HUD segue sem
    recorte: a área do balão volta a engolir clique, mas o notch não pisca. `HudHitRegionApplier` guarda o último retângulo porque `Window.getShape()` devolve cópia
    em `Path2D`, que nunca é igual ao pedido.
  - **O recorte é do Windows sempre; no Linux é de janela sem alfa e só de entrada com alfa**
    (`hudHitRegionMode`, `hudHitRegionMechanism`, issues #340, #426 e #704).
    Relato de usuário no elementary OS 6.1 (Ubuntu 20.04, X11, Gala), notch na borda direita: com o
    ponteiro em cima, o balão aparecia só como a tira de 16dp da margem, com a cauda, e as alças
    saíam como círculos cortados. O `shape = null` da abertura não tirava o recorte ali.
    **Regressão da #294** (`d3ff05b`, v41.0.0): o mesmo usuário, na mesma máquina, abria o balão
    inteiro até 25/09, quando a janela ainda redimensionava ao abrir e não havia recorte. A #340
    fechou o recorte no Windows, a única plataforma medida.

    A #426 reabriu **só o caminho sem alfa**. Quando a janela perde a transparência, ela pinta
    442×557 de preto sobre todas as outras e engole clique em toda a área — o relato da #416 chegou
    como "congelou". Ali o recorte é o mal menor: o pior caso vira um notch sozinho. Com a
    transparência funcionando — o caso normal depois do reparo da #426 — o Linux **não toca** em
    `Window.shape`, e o balão cortado da #340 não tem como voltar. Duas consequências de desenho:
    a limpeza no X11 é o **retângulo do tamanho da janela**, nunca `null` (foi o `null` que não
    limpava), e o host continua compondo o aplicador quando o recorte deixa de valer, senão o
    recorte ficaria para sempre. macOS nunca foi medido e segue sem recorte, com o preço aceito de
    a área vazia do balão poder engolir o clique da janela de baixo com o notch parado.

    **A #704 fechou o Linux com alfa por outro mecanismo** (`hudHitRegionMechanism`,
    `HudX11InputShape.kt`). Relato com captura: no Linux, abas e botões do terminal sob a área vazia
    da HUD parada não recebiam clique — o mesmo engolimento medido no Windows, sem recorte nenhum.
    A correção é o recorte **só de entrada** da extensão X Shape (`ShapeInput`), por JNA, na janela
    cliente gerenciada (a com `WM_STATE`): ele restringe onde a janela recebe ponteiro e não corta a
    pintura, que é o que `Window.shape` (`ShapeBounding`) faz e o que causou o balão cortado da #340.
    Limpar é `XShapeCombineMask` com pixmap `None`, que devolve a entrada à janela inteira. O
    retângulo vai em pixels do X (`toDevicePixels` com a escala da `GraphicsConfiguration`). Sem alfa,
    continua o recorte de emergência por `Window.shape`. Medição em Linux real: pelo relator da #704,
    antes do merge; nenhum teste exercita o sistema de janelas.
- **O alfa da janela é por monitor, e o AWT o perde ao cruzar a fronteira**
  (`HudWindowFrame.kt`, `HudWindowTranslucency.kt`; issue #426, relatada na #416). Uma janela
  transparente só guarda a `GraphicsConfiguration` de 32 bits no `GraphicsDevice` em que nasceu. Ao
  cruzar para outro device, o AWT a troca pela **configuração padrão do destino**, que no X11 é de
  24 bits — e janela de 24 bits não tem canal alfa: ela pinta 442×557 de preto, sobre todas as
  janelas e engolindo clique.

  Medido no Bazzite 44 (KDE Plasma, Wayland com XWayland, dois monitores, NVIDIA RTX 4070 SUPER),
  com sonda em AWT puro amostrada contra o `xwininfo`: `32 → 24 → 32 → 24 → 32`. **Voltar para o
  primário também perde o alfa** — a configuração padrão dos dois monitores é de 24 bits. O defeito
  é cruzar a fronteira, não o monitor de destino.

  **A janela nasce certa, e não é remendada.** Houve um remendo e ele foi retirado: devolver o alfa
  a uma janela já aberta obriga o AWT a recriar a janela nativa (a visual é propriedade dela, não dá
  para trocá-la em voo), e medido, o Compose **para de emitir quadros** depois disso — com o
  dashboard vivo e publicando a cada 60 s, a barra não mudou um pixel em 75 s e só voltava a pintar
  na recriação seguinte. Trocava o retângulo preto por uma barra congelada. No primário, sem
  travessia e sem remendo, a mesma barra mudava 272 pixels em 80 s.

  Por isso, **só no Linux**, a janela sai do `Window` de alto nível do Compose para o `SwingWindow`
  de baixo nível, o único que aceita a janela já construída e portanto o único que deixa escolher a
  `GraphicsConfiguration` do nascimento (`HudWindowFrame`). No Windows e no macOS nada muda — a
  conversão de dp para pixel, o ícone e o fechar do caminho de alto nível estão medidos em HiDPI, e
  comportamento nativo medido numa plataforma nasce restrito a ela (#340).

  **Ela renasce em dois casos** (`HudWindowRebirth`, chave da composição): o monitor mudou, ou o alfa
  caiu. O segundo existe porque um arrasto que cruza a fronteira e **volta** para o mesmo monitor
  deixa o id final igual, mas o AWT já trocou a configuração no caminho — sem esse gatilho a barra
  fica viva e opaca. O renascimento é uma janela Compose nova, com o desenho vivo, e não um remendo.
  Orçamento de [HUD_ALPHA_REBUILD_LIMIT] por monitor: num ambiente que não compõe alfa ele nunca
  voltaria, e repetir seria um pisca eterno; depois dele quem assume é o recorte de emergência.

  **No COSMIC ela renasce onde o compositor a pôs** (`hudFollowsCompositorScreen`,
  `hudRebirthScreen`; issue #430). O renascimento acima supõe que a janela aparece onde o app pede,
  e isso só foi medido no KWin (`pedido == obtido`). O COSMIC ignora a posição na abertura: o
  relator da #416 pedia `404,0` e recebia `731,163` em 12 de 13 aberturas, e na 13ª a janela foi
  mapeada no **outro** monitor. Ali o AWT a trocou para a configuração de 24 bits, a janela
  renasceu de novo com a configuração do monitor gravado, o COSMIC a jogou de volta, e as três
  tentativas acabaram em meio segundo, sem alfa. Agora, só no COSMIC, quando o alfa cai fora de um
  arrasto e a janela está majoritariamente noutro monitor, a HUD **adota** esse monitor
  (`HudScreenSelection.moveTo`, que grava) e renasce com a configuração e a posição encaixada
  **dele**. Gravar impede o laço do hover, que relê o monitor gravado; e a troca de monitor causada
  pela adoção **não** zera o orçamento (`HudWindowRebirth.onScreenChanged`), senão um compositor
  que alternasse os monitores viraria um pisca eterno. Fora do COSMIC `hudRebirthScreen` devolve
  sempre `null` e o renascimento é o de antes. Liberar outro compositor é decisão com medição.

  **No COSMIC a HUD não é gerenciada** (`hudWindowType`; issue #434). O COSMIC ignora **toda**
  posição que uma janela X11 gerenciada pede, e não só na abertura: medido no `cosmic-comp` 1.10.0
  aninhado, nenhum pedido de mover vale depois (nem o do AWT, nem `_NET_MOVERESIZE_WINDOW`). Por isso
  a barra abria no meio da tela, não arrastava pela alça, ganhava a borda de janela ativa e a sombra
  em volta do retângulo transparente, e ficava atrás das outras — o `alwaysOnTop` do AWT não vira
  `_NET_WM_STATE_ABOVE` lá. Só no COSMIC, a janela nasce com `Window.Type.POPUP`, que o AWT do X11
  cria *override-redirect*: o compositor não a gerencia, ela fica onde é pedida e onde é movida, por
  cima, sem borda, com 32 bits, e recebe clique e tecla depois do clique. O arrasto pela alça, o
  encaixe e o renascimento voltam a funcionar como no KWin, e a adoção acima deixa de ser acionada
  (a janela não é mais posta em outro monitor). Simulado no KWin com `XDG_CURRENT_DESKTOP=COSMIC`
  e dois monitores: movida por fora para o outro monitor, a HUD cai para 24 bits, adota o monitor e
  renasce com 32 bits na posição encaixada, numa tentativa. Fora do COSMIC, `NORMAL`, o de sempre.

  **A troca de janelas não pode piscar.** No renascimento o Compose descarta a janela antiga antes de a
  nova ficar visível e pintar o primeiro quadro, e o vão aparece como um piscar a cada travessia
  (medido por amostragem de 20 Hz). A antiga é descartada `HUD_WINDOW_DISPOSE_DELAY_MILLIS` depois,
  já com a sucessora na tela: as duas ocupam a mesma área e a nova nasce por cima, então a troca
  deixa de aparecer.

  **Armadilhas medidas, as duas custaram uma rodada:**
  - Ler `state.size`/`state.position` **dentro** do `update` do `SwingWindow` não registra
    dependência no Compose: a sincronização roda uma vez e nunca mais, e depois de um arrasto a
    janela fica no tamanho do gesto enquanto o app pede outro (`pedido 1293,0 592x435 obtido
    1457,769 118x541`). Tem de ser lido no corpo do composable.
  - O gatilho do renascimento **não** pode depender de recomposição. A sondagem registrava
    `capaz=false` e o `LaunchedEffect` que observava o retorno nunca corria. O gatilho sai do mesmo
    laço que faz a medida, por callback.

  O `app.log` ganha a fonte `hud-alpha`, com duas linhas: `estado` no instante em que o alfa muda, e
  `renascer` quando a janela vai nascer de novo. A linha `hud-window` passa a trazer o monitor e a
  profundidade (`device=:0.1 32bpp`).

- **O tamanho é da geometria, não da composição** (`hudNotchSizes`): a janela é dimensionada antes de
  existir composição, e medir para devolver fecharia o laço `redimensionar → recompor → medir`. A
  estimativa usa o avanço da Plex Mono — a escala `label*` é mono, e é isso que torna o número
  calculável. O notch e o balão usam **os mesmos números** (`requiredSize`; o balão por
  `hudBalloonHeight`/`hudAppBalloonHeight`, linhas de altura fixa), e `HudNotchTest` afirma nas quatro
  bordas que o notch tem o tamanho recolhido parado e aberto, que o balão de cada conta cabe inteiro na
  janela aberta e que a coluna dele mede o que a geometria soma: é a costura que a barra antiga quebrou
  quando o padding que a geometria não contava cortou o texto ao meio. A área aberta reserva o balão
  **mais alto** — trocar de anel não redimensiona a janela. A largura parada é o maior entre
  percentual e palavra, e uma coleta que troca `9%` por `88%` não mexe na janela.
  - **Cada texto leva 1dp de folga** (`charWidth`): o Skia arredonda a linha para cima em pixel
    inteiro, e em densidade fracionária (115% sobre 125% do Windows) as diferenças somavam e a
    contagem, último item da faixa, quebrava em "04:5". Em densidade 1 — a dos testes de componente —
    as contas batem, e por isso só `HudNotchTextFitTest`, que varre 100%–200%, pega.
  - **O centro do notch é preso reservando as alças** (`reserveAlong`, `hudDockedWindowBounds`): o
    notch não anda na tela ao abrir perto de um canto, e as alças nunca ficam fora da tela. Durante o arrasto a janela
    é `withHandles`, simétrica, e o centro dela continua sendo o do notch.
  - **O arrasto parte de `hudDragWindowBounds` e mede pela janela de arrasto, nunca por `windowSize`**
    (issue #288). Só dá para pegar a mão com o notch aberto, e o gesto guarda os lambdas da composição
    em que começou: com `windowSize` ali, o primeiro passo prendia à tela uma janela da **largura do
    balão** e a empurrava 274dp para dentro — só embaixo e à direita, onde a janela aberta é recuada —,
    e como o passo é incremental o vão seguia o arrasto inteiro; o encaixe lia o centro dessa mesma
    largura errada e soltava o notch na borda errada. Medido com o app real e ponteiro sintético: antes
    a mão ficava ~270px ao lado do ponteiro, depois fica sob ele. `HudNotchGeometryTest` afirma o notch
    no mesmo ponto parado, aberto e no começo do arrasto, nas quatro bordas.
- **Posição é borda + fração** (`HudPlacement`, chaves `hudEdge`/`hudEdgeOffset`): sobrevive a troca
  de resolução e de monitor. Arrastar solta o notch da borda; ao soltar, `nearestHudPlacement` o gruda
  na borda mais próxima do **centro** dele. A
  posição da pílula antiga (`hudWindowX/Y`) migra uma vez e as chaves velhas são apagadas. Estreia no
  topo em 82%, onde a pílula nascia, e não no centro, onde fica o título de janela maximizada.
  - **Parado, aberto e encaixado o notch mora na área útil, fora da barra de tarefas** (issue #288).
    A #256 o deixava ocupar a faixa da barra, mas no Windows ela também é *topmost* e volta para cima
    de toda janela *topmost* a cada clique, hover ou notificação: o `alwaysOnTop` perde essa disputa,
    e o notch de baixo ficava meio coberto. Só o **arrasto** continua livre sobre a tela inteira. O
    monitor segue identificado pelos limites **inteiros**, que não mudam quando a barra é movida.
    Barra com ocultação automática não reserva área útil e continua podendo cobrir o notch quando
    sobe — escolha de quem a oculta.
  - **Tela muito pequena para a escala é exceção** (#660, decisão do dono): se notch, alças e a margem de sombra (16 dp: duas ao
    longo da borda, uma na outra dimensão) não cabem na área útil, a janela pode passar dela e as alças podem sair da tela.
    Medido por sorteio: 4 dp numa borda lateral com 344 dp de altura útil; 18 dp embaixo, com 10 contas em 922 dp. A geometria
    não muda; `HudGeometryPropertyTest` cobra a regra sempre que tudo cabe.
  - **E o monitor** (`hudScreenId`/`hudScreenBounds`, issue #273). Borda e fração eram resolvidas
    sempre contra o monitor padrão, então o arrasto era preso a ele e o notch nunca saía do primário.
    Agora o arrasto e o encaixe usam o monitor **sob o ponteiro** (`MouseInfo.getPointerInfo().device`),
    e o monitor é gravado com id **e** limites, porque o Windows renumera `\\.\DISPLAYn` ao
    reconectar. Ele é resolvido de novo a cada abertura por hover. Monitor desligado cai no padrão
    **sem apagar** a gravação: quando ele volta, o notch volta junto.
- **Um gesto só** (`hudPressGesture`): **clique num anel recoleta aquela conta** (decisão da rodada 3,
  como o `refreshRing` do Codenotch — o gesto entrega a posição do `down` e o notch acha o anel pela
  caixa de cada conta; fora dos anéis nada acontece), com o anel "pressionado" enquanto coleta; o botão
  direito é engolido sem ação (levava ao modo somente cards, removido). No corpo o
  gesto é `draggable = false`: passar do limiar só desiste do clique, e **mover é só pela mão**, que usa o
  mesmo gesto com arrasto. A ação de cada anel é **declarada** na semântica, não instalada por `clickable`, que
  consumiria o `down`. O buraco é outro caso (#631): o `Column` dele usa `clickable` (alterna a lista), e cada
  glifo em órbita tem `clickable` próprio que chama `onGlyphRefresh` da conta. Como o `clickable` do glifo consome
  o `down`, o clique no glifo não sobe ao `Column` e não alterna a lista; o clique no centro alterna a lista e não
  chama refresh. Nenhuma coordenada sai do composable: o host lê o ponteiro na tela por
  `MouseInfo`, incremental. Não há saída para outra janela: "Abrir" da bandeja e a segunda instância
  trazem a janela da HUD para a frente (`focusHud` → `activateWindow`), e `F1` é o único atalho.
- **Contagem até a próxima coleta só no balão da engrenagem** (#185, #269): ela ficava no fim da
  faixa, e com a cadência adaptativa (60 s com sessão CLI ativa) virou um número que reiniciava a cada
  minuto na borda da tela. A faixa passou a ser só das contas — `hudNotchSizes` não tem mais
  `showsCountdown`, e o notch parado encolheu uma linha na lateral e a largura da contagem no topo. O
  rodapé do modo padrão continua com ela. O tique mora no `HudCountdown` e tem o interruptor
  `updatesEnabled`, porque sob o relógio dos testes o laço giraria para sempre.
  - **O ícone é um relógio que esvazia, e fica numa linha só com o tempo** (`HudCountdownClock` +
    `hudRefreshFraction`; #293). Na lateral, ícone e `05:42` ocupavam duas linhas. O relógio é um
    setor de 12dp: começa cheio logo depois da coleta, esvazia no sentido horário a partir das 12h
    e volta cheio na coleta. A volta inteira é `DashboardViewModel.currentPollInterval` — 60 s ou 5 min, a cadência em vigor (#269). Sem o intervalo,
    o ícone volta a ser o ↻.
  - **Um filete na borda interna foi tentado e recusado**: sem número ao lado, ninguém entendia o
    que ele media, e rente à borda ele se lia como o próprio contorno do notch. O que deu sentido
    foi o relógio **ao lado do número**: o número diz quanto falta, e o relógio diz que é contagem.
  - O passo de cada segundo desliza em 900 ms: são transições finitas, uma por tique, e não
    animação infinita, e por isso não travam o `waitForIdle`. Com "Reduzir animações", o passo vira
    salto.
- **Atualização pendente é o ponto da engrenagem, sem clique no notch** (#225, #291). Ela não ocupa
  a faixa de anéis: o ícone `SystemUpdate` que ficava ali era um celular com seta, e em 12dp ninguém
  o lia como "versão nova". Parado, o arco de dica da engrenagem toma o tom do estado e ganha um
  ponto; aberto, a engrenagem leva um ponto no canto, e a frase inteira vai na descrição dela — cor
  nunca informa sozinha. O notch recolhido tem o mesmo tamanho com e sem atualização, e há teste
  afirmando. Clique nenhum no notch reinicia o app: seria clique de rotina.
  - **"Sair do Usage Monitor" é a última linha do balão da engrenagem, sempre** (#416). O pacote
    `--diagnostics` do Cosmic disse `tray.supported=false`: sem bandeja o "Sair" do menu dela não
    existe, e a HUD sem moldura é a única janela — não havia saída pela interface. O botão chama o
    `onCloseRequest` do `HudWindowHost`, que é o `shutdownApplication` do `Main.kt`, o mesmo do
    "Sair" da bandeja: nenhum segundo caminho de encerramento. **Sempre, e não só sem bandeja:**
    bandeja suportada não é ícone alcançável (o Windows 11 põe ícone novo no menu de estouro), e um
    balão igual em toda plataforma mantém a altura uma soma fixa (`hudAppBalloonHeight`). **Linha
    própria, e não um oitavo ícone:** com as sete ações de administrador a fileira do rodapé mede
    232 dos 240dp da coluna. `AppButton` com borda, como o da atualização (#291). Não aberto numa
    sessão gráfica Linux (#342).
  - **O balão da engrenagem mostra um `AppBanner` e um `AppButton`**, não frase colorida e rótulo
    com seta — aquele só parecia clicável no hover. O texto vem partido de `updateBannerContent`
    (`headline` numa linha, `detail` em até duas), porque o título de uma linha da faixa não cabe
    nos ~202dp de texto do banner. A cor fica só na barra de 2dp. A ação é a **mesma da faixa** do
    modo padrão, despachada por `updateBannerAction`, dona única do `when` por estado. Baixando não
    tem botão, como na faixa.
  - **A faixa do modo padrão também ganhou botão**, e deixou de ser clicável inteira: com o botão
    dentro dela, clicar fora dele faria a mesma ação sem nada indicar. O preço é a faixa passar de
    ~34dp para ~46dp de altura, pela altura de controle do botão.
- **Coleta: ondas gravitacionais** (R1, `drawGargantuaRefreshLight`, `shouldPlayRefreshWave`;
  2026-09-28). Substituiu o anel "pressionado" (escala 0,9) e o pulso da marca (issue #322), que o
  usuário achou ruins; escolhida entre quatro protótipos HTML (ondas, varredura de sonda, recarga de
  plasma, tique-taque). Coletando: três ondas finas defasadas saem do anel a cada `rippleMillis`
  (1,3s) e o disco acelera para `refreshMillis` — contínuo, só com `continuous && !reduced`.
  Concluído: o plasma desliza do valor antigo ao novo (a mola de sempre) e uma onda final mais forte
  toca uma vez (`refreshWaveMillis`, 800ms) quando `refreshing` cai de verdadeiro para falso — também
  em coleta que falhou: a onda diz "o app olhou agora", não "o número mudou". É finita, então só
  "Reduzir animações" a desliga. A marca não gira nem pulsa mais.
- **Dado novo: horizonte de eventos** (D5, `GargantuaRoll.kt`; 2026-09-29). Quando o texto de uma
  linha ("7d 56%" → "7d 61%") ou a palavra da pílula muda, só os caracteres diferentes rolam como
  odômetro: o antigo sobe e some, o novo nasce de baixo, e a base de cada um acende uma borda fina de
  luz quente (`rollMillis` 480ms, cascata `rollStaggerMillis` 50ms, curva padrão sem rebote). O
  começo comum não rola (o rótulo "7d " fica parado) e o resto compara pela direita
  (`gargantuaRollGlyphs`: "9%" → "12%" rola o 9 e faz nascer o 1). A pílula rola a palavra inteira
  (`AppStatusPill(rollLabelChanges = true)`, só na HUD). O efeito é **desenho** sobre o `Text` do
  valor novo — recorte dos que mudam e o antigo medido por `TextMeasurer` —, então a geometria, que
  mede os textos antes da composição, não muda. Não rola na primeira composição nem com "Reduzir
  animações". Escolhido entre 5 protótipos HTML (desvio para o vermelho, lente, plasma que conta,
  onda gravitacional, horizonte de eventos).
- **Balão da conta, execução e engrenagem: F10 · cometa com cauda de íons** (rodada F, escolhida entre
  dez protótipos HTML; 2026-09-29). Três mudanças juntas:
  - **Conta**: o **restante** vira o número da linha de baixo de cada cota, à esquerda e na cor do
    texto, e o usado vai à direita, apagado — numa olhada o que interessa é quanto sobra. As Sessões
    CLI viraram aviso (acima).
  - **Execução**: o cometa ganhou uma **cauda de íons** — traço reto e fino que sai da cabeça para
    trás, 18° para fora da tangente, ao lado da cauda curva (a de poeira). Lê "em movimento" sem o
    cometa ficar mais forte. O comprimento é o que cabe (`gargantuaIonTailLength`): a ponta para em
    1,2 traço além da cabeça, dentro do halo, então `appUsageRingOrbitReach` não muda e
    `HudNotchGeometryTest` continua valendo. Parado sem a política contínua, como o cometa.
  - **Engrenagem**: versão e contagem saíram do cabeçalho para uma linha própria sob o título
    (`HUD_APP_BALLOON_STATUS`). **Corrigido depois**: dividindo a linha com "próxima coleta em", a
    versão ficava com ~50dp e "v41.6.0-beta.2" saía "v41.6.0…". A versão voltou ao cabeçalho, à
    direita do nome e sem reticências, e a linha de baixo é só "Próxima coleta em ◷ 00:25";
    `HudNotchTextFitTest` mede as duas linhas com a beta mais longa. O F10 punha o botão da atualização **dentro** do aviso: medido,
    "Reiniciar o app e atualizar" não cabe nem na largura interna inteira do aviso (192dp) a partir de
    105% de escala, e o rótulo não encurta — diz o que reinicia. O botão continua abaixo do aviso.
- **Agentes em execução: AZ1 · luas em órbita (#710, escolha do dono).** Cada subagente em execução de
  uma conta vira uma **lua** em tom quente (`--gargantua-hot`) em órbita por fora do anel: no máximo
  cinco, e depois um "+N". Em execução é o subagente sem `finished`, não interrompido e escrito nos
  últimos `ACTIVE_SESSION_WINDOW_MILLIS` (5 min). A órbita só se move com
  `AppMotionPolicy.continuous && !reduced && agentCount > 0`; fora disso as luas ficam paradas. A faixa
  cheia usa `GargantuaAgentStyle.MOONS`. Na conta **minimizada** (#576, #600) usa
  `SINGLE_COUNT` (AZ1-m4 · lua única com número): uma lua só, com a contagem da conta, em trânsito e
  em cada membro que orbita o buraco negro; o anel central de 40dp não mostra nada e não soma as
  contas. A faixa recolhida de 10dp não tem indicador. A descrição do glifo ganha "· N agentes em
  execução", e a caixa "Sessões CLI" lista "N agentes em paralelo" e até três agentes, em linhas (AZ1): cabeçalho em corpo (`HUD_BALLOON_BODY_LINE`, 17 dp); por agente, um filete de 2 dp na cor `outline`, título e estado em corpo (17 dp, estado em `INFO`) e subtítulo em mono (14 dp, `onSurfaceVariant`); "+N" em mono (14 dp). Altura do bloco: `hudRunningAgentsBlockHeight(n)` = 17 + 31 por agente visível (+ 14 com "+N"). Cores e alturas são as do protótipo AZ1 (`docs/planos/issue-710-visual/az.html`). Protótipos:
  `docs/planos/prototipo-visual-opencode.html` (faixa e balão) e
  `docs/planos/issue-710-visual/az-minimizada.html` (minimizada).
- **Valores do AZ1 (#714).** Anel de 64 dp (`agentMoonGeometry`, escala tamanho / 64): órbita 38, lua 3, halo 4,6 com traço 1 em `gold` a 50%, e "+N" no canto superior direito da caixa, fora da órbita. Minimizada (AZ1-m4, `minimizedAgentMoonSpec`): órbita = raio do glifo + raio da lua + 2 dp (19,5 dp para glifo de 22 dp), lua 6,5 dp, contagem mono 600 em 10 sp; lua `dust` no claro e `hot` no escuro (`minimizedAgentMoonColor`). Contagem sobre a lua: `core` no escuro e `surface` no claro (`agentCountTextColor`); "+N" em `onSurface`.
- **Sessão ativa e atenção são movimento contínuo, atrás da política**: o arco fino que gira **em
  órbita por fora** do anel (turno CLI nos últimos 5 min, `SessionPulseViewModel.activeTargets`, ou consumo da cota avançando nos últimos 10 min nas fontes sem CLI — `QuotaActivityTracker`, #385) e o pulso do
  anel de fora em `Atenção`/`Crítico` só existem com `AppMotionPolicy.continuous`. Sem ela o arco
  fica parado e o pulso some; a palavra continua dizendo o estado.
  - **Mais suave desde a #322.** A órbita virou **cometa**: 130° com a cauda num gradiente que se
    dissolve até sumir e um ponto na cabeça, uma volta em 2,4s (era um segmento chapado de 90° em
    1,4s, que lia como indicador de carregamento). A atenção **respira** em vez de piscar: o arco fica
    entre 0,8 e 1 de opacidade e um halo com o dobro do traço, até 28% de opacidade, cresce e some em
    1,6s com aceleração suave nas pontas (era o arco inteiro oscilando 0,35↔1 em 0,9s). E na primeira
    composição os arcos **se desenham** a partir de zero pela mola `GENTLE`, juntos — antes surgiam
    cheios. Com "Reduzir animações" nascem no valor. Houve escalonamento de fora para dentro por espera
    em quadros; no relógio manual dos testes o arco de dentro não assentava (medido: 136 pixels mudando
    entre 6,0s e 6,5s), e ele foi retirado.
  - **Reflexo em repouso** (issue #322, pedido depois: "os círculos estão muito estáticos mesmo sem
    atualização"). Com a política contínua, um reflexo branco de 48° com cauda que some corre dentro de
    cada arco, do início até a ponta, com opacidade subindo e descendo por um seno (pico 42%). Uma
    volta a cada 4,2s, dos quais pouco mais da metade é pausa; cada arco de dentro sai 22% da volta
    atrasado, então o anel nunca acende inteiro. O reflexo nunca passa da ponta do arco — ali ele
    mentiria um percentual maior.
  - **Brilho da trilha e reflexo mais forte** (issue #322, depois de olhar no app: "os círculos de 5h
    e 7d estão muito estáticos"). A primeira versão do reflexo não se via: 48°, pico de 42% num traço
    de 2,5dp, mais de metade do ciclo em pausa — e o anel do Codex em 3%/0% ficava **inteiramente**
    parado, porque arco abaixo de 12° não recebia reflexo. Agora: o reflexo tem 64°, pico de 65%, uma
    passagem a cada 2,8s com pausa curta e mínimo de 6°; e uma faixa de luz de 80° a 22% gira pela
    **trilha** de cada arco a cada 3,6s, defasada 120° entre arcos, com ou sem consumo. A trilha é "o
    que falta", não o dado — iluminá-la não sugere percentual. `HudNotchTest` afirma que um anel em
    1%/0% se mexe com a política contínua (e falha sem o brilho da trilha).
  - **Profundidade estática e execução legível** (pedido depois de olhar a HUD na borda direita:
    "muito flat, tudo chapado"). A captura mostrava arcos de 2,5dp em cor sólida, trilha a 10% × 1,6
    quase invisível, miolo vazio e o cometa de 1,5dp sumindo contra o notch. Agora, sem depender da
    política de movimento: brilho do tom sob cada arco (12%, dobro do traço), **ponta acesa** — rampa a
    branco nos últimos 70° e um ponto de luz no fim do valor, nunca além dele, nenhum em arco cheio —,
    **poço radial** no miolo atrás da marca (estático; o teste de bitmap que afirma o miolo igual com e
    sem sessão continua passando) e trilha a 2,2×. O cometa passou a 0,8 do traço, ganhou a **pista**
    da órbita a 14% (lê "gira" mesmo parado) e um halo radial na cabeça com miolo branco. O halo manda
    no alcance: `appUsageRingOrbitReach` foi de 3,4dp para 5,3dp, dentro dos 8dp do respiro e dos 6dp
    de meio vão — `HudNotchGeometryTest` afirma. Intensidades medidas em bitmap nos dois temas: com 16%
    de brilho e 35% na ponta o laranja do tema claro desbotava para bege.
  - **A órbita é por fora para a marca não encolher** (E11). Por dentro do último arco de cota ela
    comia o miolo, e a marca da conta trabalhando caía de 14dp para 8dp — justo a conta que merecia
    atenção ficava com o ícone menor. Ela passa `appUsageRingOrbitReach` (3,4dp, contando a cabeça do
    cometa) além dos 44dp do anel,
    fora dos limites do `Canvas`, e cabe no respiro de 8dp do notch e na metade do vão de 12dp entre
    anéis — `HudNotchGeometryTest` afirma as duas coisas.
  - **O Codex tem sonda própria** (`LocalCodexActivityDataSource`, E10): o índice de sessões é só do
    Claude CLI, e uma execução do Codex nunca acendia o arco. Primeiro o estado do **app desktop**,
    `thread_turns.status = 'inProgress'` em `~/.codex/thread_history_1.sqlite`, vivo com item nos
    últimos 10 min ou iniciado há menos de 2 (a guarda do Codenotch contra turno preso depois de uma
    queda); depois o **rollout** escrito nos últimos 5 min, para o CLI. A ordem é medida: com um turno
    do app rodando havia sete minutos, o rollout não era escrito desde o início dele — a data do
    arquivo sozinha diria "parado". Só leitura, só metadados; hoje e ontem de `sessions/`, nunca o
    histórico inteiro. Leitura que falha mantém o veredito anterior.
- **O que a barra de linhas ensinou e continua valendo**: o balão é conteúdo da janela, nunca `Popup`
  (popup aqui é camada **dentro** da janela e saía recortado sobre o próprio alvo); a HUD não tem
  translucidez própria (a opacidade é só a preferência do usuário); cota sem projeção continua na HUD
  (o percentual é fato medido); nenhum formato novo — percentual de `compactPercentageLabel`, reset de
  `resetShortLabel`, rótulo curto de `hudQuotaShortLabel`.
- **Opacidade no Windows: piso de 55% e repintura depois da troca** (`hudWindowOpacityPercent`,
  `hudRepaintsAfterOpacityChange`). A janela transparente do Compose no Windows só recebe o mouse
  onde o fundo tem alfa 1/255 (`JLayeredPaneWithTransparencyHack`), e o sistema multiplica esse alfa
  pela opacidade. Relato: com a opacidade em 50% e de volta a 100%, a HUD perdia o hover até sair e
  voltar ao modo. Medido com uma sonda (janela transparente igual à da HUD, `Robot` sobre ela,
  eventos AWT contados): mudar a opacidade refaz a camada **sem** esse fundo — 100 → 50 → 100 sem
  repintar dá zero eventos, repintando volta; e 50% nunca recebe o mouse, nem repintando
  (1 × 127/255 arredonda para zero), enquanto 55% a 99% recebem. Os dois ajustes são só do Windows
  (#340); no Linux e no macOS a preferência vale inteira e sem repintura.
- **Indicador Gargantua** (`AppGargantuaRing`, `GargantuaDrawing.kt`, `GargantuaQuotaArc.kt`,
  `AppGargantuaTokens`; 2026-09-28). O anel passou de 44dp para 64dp com o buraco negro de
  Interestelar no miolo. A primeira versão tinha disco de filamentos finos que sumia atrás da marca e
  arcos de cota em cor chapada. A segunda
  (disco de seis faixas com Doppler, arcos com gradiente e ponta incandescente) foi recusada pelo
  usuário: disco chamativo demais, atrapalhando a leitura do indicador, e arcos ainda planos. Três
  direções foram prototipadas em HTML (tubo iluminado, órbitas 3D inclinadas, vidro com plasma) e
  a escolhida foi **vidro com plasma**: a trilha é um tubo de vidro com reflexos vindos do alto à
  esquerda (`GargantuaQuotaArc.kt`), a cota é plasma no tom semântico dentro dele, e o cenário
  ficou discreto — sombra em 62% do miolo, anel de fótons, lente fina e uma faixa de disco
  translúcida com Doppler (token `ember`). Tudo cabe no miolo livre; o disco não atravessa os
  arcos. **Decisão:** a regra anterior era "arco imóvel pixel a pixel"; agora três pulsos de luz
  correm no plasma em `flowMillis` (2,8s) e se apagam perto das pontas.
- **Emoji da conta: lua em órbita (#585).** O selo de 14dp no canto do anel saiu; no lugar, uma lua de 18dp
  (`HUD_EMOJI_BADGE_SIZE`): disco `core` com fio de 1dp em `gold`, tangente ao anel a 45°, com 6dp de excesso
  (`HUD_EMOJI_BADGE_OVERSHOOT`). Por que 18dp e não 22dp: o respiro do notch aceita 6dp de excesso; 22dp
  exigiria crescer `HUD_ITEM_GAP`, e o notch ficaria mais largo só por causa de um emoji. A troca de emoji
  dura 420ms (`accountMoonSwapFrame`).
- **Cena 3D AL1 e marca em relevo** (#517, 2026-10-28). Pedido: "os ícones das APIs mais 3D, hoje muito 2D".
  Duas rodadas de HTML (skill `usage-monitor-visual-options`): a AK mexia só no preenchimento da marca e não era o
  pedido; na AL (a cena inteira, buraco negro e órbitas) o dono escolheu **AL1 · Gargantua de Interstellar**, e
  relevo AK1 na marca "no anel e nos cards". **Decisões:** sem peça nova — a lente fina vira o disco de trás dobrado
  por cima do horizonte (arco largo com Doppler, `GargantuaScene.halo*`), a metade de trás do disco fica mais fina e
  a 60% da frente (`diskBackFade`), a da frente mais larga e clara; a marca deixou de ser irmã por cima do anel e
  mora no encaixe `centerContent` do `AppGargantuaRing`, entre o horizonte e a frente do disco — é a frente
  cruzando a marca que lê profundidade. Relevo sem blur (`AppProviderMarkRelief.kt`). A HUD no navegador
  (`web/hud.html`) passou a desenhar a marca de **toda** fonte com os paths do app (antes só Claude e OpenAI, à mão);
  `WebHudPageTest` cobra a paridade. Plano: [`marcas-3d-al1-517-execucao.md`](planos/marcas-3d-al1-517-execucao.md).
- **Nascimento e colapso** (`HudPresence`, `mergeHudPresence`, `rememberHudPresence`,
  `GargantuaTransition.kt`; 2026-09-28). Pedido: ativar uma API mostra um buraco negro surgindo e
  desativar some com um colapso. Prototipados em HTML (3 nascimentos, 4 colapsos); escolhidos
  **S1 · onda de choque** (1,1s) e **C2 · colapso com clarão** (hoje 850ms, ver a saída K1 abaixo). Depois o pedido cresceu: o
  início do app e a abertura da HUD também nascem, em cascata de 140ms entre contas.
  **Decisão de geometria:** a janela continua saindo de `hudNotchSizes`, sem redimensionamento por
  quadro. A conta que nasce já ocupa o espaço e se revela nele; a que sai fica na lista marcada
  `LEAVING`, **no mesmo lugar**, até o colapso acabar, e só então o notch encolhe num passo só. Os
  itens da faixa são compostos com `key(targetKey)`, senão a conta que colapsa no meio herdaria o
  estado da vizinha. Presença é enum próprio (não valor novo em enum existente). "Reduzir
  animações" entrega a lista viva, sem transição. O invariante passou a
  ser o **comprimento**: `GargantuaHudTest` exige pixels iguais entre quadros além do fim do arco e
  nenhuma luz em cota zerada. Sem `continuous && !reduced` não há fluxo.
  - **Saída em dois tempos (K1 · colapso lento, depois assenta).** Com 480ms de colapso, a vaga vazia e
    o notch saltando no fim — no mesmo quadro em que as contas restantes trocavam de compacto para
    completo —, desligar uma API lia "bruto". Agora o colapso dura 850ms (`collapseMillis`; o texto
    sai nos primeiros ~210ms) e, depois dele, 450ms de assentamento (`departureSettleMillis`,
    `hudDepartureSettle`, curva padrão sem rebote): a vaga fecha, o notch **é desenhado** recolhendo
    até `settledSizes` (a geometria da lista sem quem sai) e, se o modo muda, as contas que ficam
    trocam de compacto para completo por fade cruzado, com o anel deslizando entre as duas posições.
    A conta fica `LEAVING` até o fim dos dois tempos (`hudDepartureMillis`), e só então a janela
    ajusta o tamanho — num passo só, já sem vão. Nenhum redimensionamento AWT por quadro; a área de
    clique fica a de antes durante os 450ms. O vão entre contas passou a ser de cada item
    (`hudLeadingGapScales`), para quem sai levar o seu junto; parado dá o mesmo que `spacedBy`. O anel
    é o mesmo nó nos dois modos: um anel novo reanimaria os arcos do zero. Com vários desligamentos
    juntos, o notch segue o passo mais lento. `HudNotchTest` mede o notch parado no colapso, no meio
    da vaga e assentado. Recusadas: K2 tudo junto, K3 onda que fecha, K4 as vizinhas ocupam a vaga.
- **Recolher quando parada** (issue #400; `HudRetract.kt`, `HudRetractedStrip.kt`,
  `GargantuaEclipseIris.kt`; 2026-10-07). Pedido: a HUD sempre visível, mas nem sempre aberta. Modo
  **opcional**, ligado pelo **alfinete** ao lado da mão (`HudRetractHandle`, terceira alça) e gravado em
  `hudAutoRetract`, que nasce **desligado** — quem atualiza não vê a HUD mudar sozinha. Alfinete cheio é
  a barra presa aberta; vazado, solta. A descrição diz a ação e o `stateDescription` o estado.
  - **Parado, a faixa** (`HudRetractedStrip`): o corpo do notch com 10dp de espessura
    (`HUD_RETRACTED_STRIP`) e o comprimento dele, por baixo do notch, com **um ponto por conta** na altura
    do anel. A forma diz o pior risco junto com a cor — losango em atenção, triângulo crítico, anel vazio
    sem projeção, círculo em dia —, e a descrição traz a palavra de cada conta. O comprimento é o do
    notch: o alvo do hover não encolhe. `HudNotchShape` encolhe o ombro abaixo de 16dp de espessura, senão
    o corpo da faixa voltaria para trás dele; o notch, de 44dp para cima, não muda.
  - **Expandir: Z2 · íris do eclipse** (escolhida entre 15 protótipos HTML, Z1–Z15). Um disco centrado no
    meio do notch, rente à borda da tela, revela o notch de hoje (`irisOpenMillis` 420ms, `easeOut`) com
    um fio dourado de 1,5dp na borda do disco que acende e apaga por um seno; recolher fecha o disco no
    meio (`irisCloseMillis` 240ms, `easeIn`). Inverter no meio parte do raio em que o disco está
    (`gargantuaIrisOpenProgressFor`/`CloseProgressFor`). O recorte é **de camada** (`graphicsLayer`
    com `clip`): também tira o ponteiro do que ficou de fora, e por isso a faixa recebe o hover com a íris
    fechada. Aberto e parado, sem recorte — a sombra do notch passa da caixa. O fio é desenhado fora do
    recorte. Nenhum arco cresce: o disco recorta o notch já no valor.
  - **Intenção de 200ms** (`HUD_RETRACT_INTENT_MILLIS`, `hudOpenDelayMillis`) antes de abrir, só neste
    modo: o ponteiro cruza a borda da tela o tempo todo (abas, botão de fechar, a barra de tarefas). Sair
    recolhe pelo mesmo `HUD_COLLAPSE_DELAY_MILLIS` de sempre, e o recorte da janela volta depois da íris
    fechar (300ms > 240ms).
  - **A janela não muda**: o tamanho e a origem são os de sempre; no Windows a área de clique parada vira
    a faixa mais a margem de 16dp (`hudRestHitRegion(retracted = true)`). A reserva de alças passou a
    duas por ponta (`HUD_HANDLES_PER_SIDE`), simétrica, para o alfinete caber e o centro da janela de
    arrasto continuar sendo o do notch.
  - **Crítico com a barra recolhida não a abre sozinho**: a faixa avisa pelo triângulo. Arrastando, o notch
    nunca recolhe (`hudNotchRevealed`). "Reduzir animações" = corte seco.
  - Recusadas: Z1 ejeção coronal, Z3 aglomerado que acende, Z4 terminador, Z5 foco do telescópio, Z6
    precessão do eixo, Z7 migração planetária, Z8 aurora, Z9 nebulosa bipolar, Z10 clarão de raio gama,
    Z11 mosaico do interferômetro, Z12 camadas da atmosfera, Z13 rolamento na órbita, Z14 vela solar, Z15
    telescópio que estende.

## Minimizar uma conta (#576)

Minimizar uma conta na HUD não a desabilita. A conta continua coletando, alertando e guardando histórico; só a
célula dela no notch encolhe.

- **Controle.** `HudMinimizeButton` (`presentation/ui/HudMinimizeButton.kt`, sobre `CardIconActionButton`) fica no
  balão da conta, depois de `cardActionsFor`. Mostra `−` para minimizar e `+` para restaurar. O rótulo
  "Minimizar" ou "Restaurar" vem de `hudMinimizeActionLabel` (`HudMinimizeAction.kt`, PT/EN).
- **Célula minimizada.** Anel de 28 dp (`AppGargantuaTokens.minimizedSize`, `--gargantua-minimized-size`), com
  traço, vão e marca na mesma razão do anel de 64 dp. A linha de foco (ex.: `5h 61%`) fica ao lado do anel, nas
  duas orientações. Sem pílula de estado.
- **Geometria.** `minimizedRingWithFocusWidth` e `minimizedRingWithFocusHeight` (`HudNotchMinimized.kt`) medem a
  célula. `hudNotchSizes` (`HudNotchGeometry.kt`) tem o ramo minimizado nas duas orientações.
- **Transição (520 ms).** `AppGargantuaTokens.minimizeMillis = 520` e `--dur-gargantua-minimize: 520ms`
  (`motion.css`). `HudMinimizeMotion.kt`: `hudMinimizeFrame` leva o anel de 64 a 28 dp com ease-in-out, sem
  overshoot, e troca a linha de foco por fade cruzado (alfas somam 1). `hudMinimizeWindowSize` mantém o maior
  tamanho até o fim. Reduzir animações = corte seco: `hudMinimizeMillis` devolve 0 e o progresso vai a 1 no
  primeiro quadro.
- **Janela no maior tamanho.** Durante a transição, `rememberHudHeldWindowSizes` (`HudWindowHold.kt`) segura janela
  e notch no maior dos dois tamanhos; o novo tamanho entra só no fim. `rememberHudMinimizeProgress`
  (`presentation/ui/HudMinimizeTransition.kt`) dá um `Animatable` por conta e é içado ao `HudWindowHost`.
- **Preferência `hudMinimizedAccounts`.** Chave `HUD_MINIMIZED_ACCOUNTS_KEY` em `HudWindowPreferences.kt`, com o
  conjunto de `UsageTargetKey` codificado por `encodeHudMinimizedAccounts`, na ordem de publicação. Leitura com
  `decodeHudMinimizedAccounts`, que descarta entrada inválida. `HudWindowHost` lê uma vez e passa as contas
  minimizadas a `buildHudAccounts`. Alternar: `toggleHudMinimizedAccount` e persistir. Funções puras em
  `presentation/ui/HudMinimizedAccounts.kt` (commonMain).

## Buraco negro das minimizadas (#600)

Nas quatro bordas, as contas minimizadas deixam de ocupar uma célula cada e viram **um** buraco negro depois da última
completa: na base da coluna (vertical) ou no fim da faixa (cima e embaixo, #612, voo ao longo do eixo X, vão de 12 dp). Fonte do
comportamento: `docs/planos/hud-buraco-negro-600-execucao.md` ("Objetivo" e "Decisões") e o protótipo
`prototipos/issue-600/p10-sumidouro-r2/index.html`.

- **Arranjo.** `hudColumnArrangement` (`src/desktopMain/kotlin/com/usagemonitor/HudBlackHole.kt`) separa as contas.
  `shown` são as completas, na ordem. `holeMembers` são as minimizadas (manuais #576 e automáticas #596), na ordem de
  publicação, que é total e determinística. Sem minimizadas não existe buraco.
- **Geometria (#612, C1).** O buraco mede uma célula quadrada de `HUD_BLACK_HOLE_CELL_SIZE` = 106 dp: órbita de 38 dp mais a extensão do glifo, `HUD_BLACK_HOLE_GLYPH_EXTENT` = 15 dp (raio do arco de cota 13,75 dp mais meio traço de 1,25 dp); o anel de 40 dp fica no centro, sem linha da contagem (a contagem vai só na descrição semântica). O piso transversal vale nas **duas** bordas e só com buraco: o conteúdo tem piso de 106 dp − 2·8 dp de padding transversal = 90 dp (largura na coluna, altura na faixa), e o total volta a 106 dp. A dimensão transversal é a maior entre esse piso e a das contas completas. Tamanho estático, nunca por quadro. Na coluna e na faixa, o buraco custa 106 dp mais o vão de 12 dp (`HUD_ITEM_GAP`), e auto-minimizar mede a coluna com esse custo (`verticalCollapsed`); o limiar de quantas contas recolher não é fixado aqui (ver `HudAutoMinimizeTest`). Antes (#611), a célula tinha 236 dp (órbita de 90 dp, anel de 64 dp e linha da contagem) e o buraco custava 262 dp na coluna; era grande demais para o dono (#612).
- **Altura do balão do buraco (A08).** Com a lista aberta, o balão mede `hudBlackHoleListHeight(membros)` (cabeçalho mais uma linha por membro), não a maior altura; com uma conta escolhida, `hudBlackHoleAccountBalloonHeight` dela. Escolha única em `hudBlackHoleBalloonBodyHeight` (`HudBlackHoleGeometry.kt`).
- **Órbita (#602; C1, #612).** `hudBlackHoleOrbit` (`HudBlackHoleOrbit.kt`, quadro puro) põe os membros num comboio: cabeça em
  −π/2 + 2π·t/60 s, membro k a k·espaçamento atrás, espaçamento = 360°/n, na volta inteira (#612: o comboio a 40° ficou apertado), raio 38 dp, arco de 5° atrás de
  cada um; as contas em execução ocupam as primeiras vagas, na ordem de publicação.
  `HudBlackHoleOrbitGlyphs` desenha cada membro como disco de 22 dp em `AppGargantuaTokens.core`, sem cena
  Gargantua, com a marca de 15 dp em `AppGargantuaTokens.hot` no centro, contorno de 1,2 dp no raio 10,4 dp (contínuo na
  cor da lente em execução, tracejado 2/2 dp na ociosa) e **um único** arco de cota por fora do disco: o da cota de maior fração (empate: a primeira na ordem), no raio 13,75 dp, traço 2,5 dp, folga 1,5 dp, de −90°, com trilho em volta inteira. Com 10 membros a corda é 2·33·sen 18° = 20,4 dp, menor que o disco de 22 dp: os discos se sobrepõem 1,6 dp (aceito pelo dono). O arco de 5° vai em 10 segmentos: ocioso em `onSurface` alfa 0,2 e 0,8 dp; em execução em
  `AppGargantuaTokens.lens` (espelho de `--gargantua-lens`; `gold` no claro) alfa 0,85 e 1,6 dp, mais halo radial de
  18 dp e anel de 1 dp em 14 dp. A conta em execução diz "em execução" na descrição, então a cor não informa sozinha.
  O relógio só corre com `AppMotionPolicy.continuous` e sem "reduzir animações" (senão t = 0). Os glifos ficam na
  árvore não mesclada; a célula segue um botão só na semântica mesclada.
- **Filamento de maré (#602, AZ2).** Conta do buraco em execução puxa uma fita fina do glifo até o horizonte:
  `hudBlackHoleFilament` (quadro puro) dá 48 passos do raio da órbita (38 dp, #612) a 12,4 dp, sem os que caem abaixo do corte de 12,9 dp (o horizonte), ondulação de 0,035 rad que se desloca a
  2,2 rad/s, alfa 0,75·(1−s)^0,8 e largura 1,1 − 0,5·s dp; cor de `hot` a `gold` no escuro e de `gold` a `dust` no claro.
  É o único sinal de consumo: o usuário recusou a captura de estrelas pelo buraco (`reach` 1,1 no JSON). Desenhado antes
  dos glifos e só com o relógio vivo; com "reduzir animações" não há filamento, e o arco de execução segue indicando.
- **Célula.** `HudBlackHoleCell` desenha o anel Gargantua de 40 dp, sem arcos de cota e sem texto. A contagem fica só na descrição semântica, com o rótulo PT "1 minimizada" / "4 minimizadas" e EN "1 minimized" / "4 minimized" (`hudBlackHoleCountLabel`, por `localized`). Tem `testTag("hudBlackHole")`. O campo estelar trata o buraco como um poço de 20 dp de raio no centro (#612), não como a célula inteira.
- **Lista.** Passar o mouse no buraco abre a lista (#612, pedido do dono em 2026-11-16: "o ideal é passar o mouse e ele já
  abrir"; reverte o "clicar e não colocar o mouse em cima" da #602). Se a lista ou uma conta dela já está aberta, o hover
  não muda nada; um segundo hover mantém a lista aberta. Clique no buraco (ou Enter com foco) abre e fecha a lista. Esc e
  clique no corpo do notch fora do buraco fecham. Há uma linha por membro, com o glifo da marca, o nome, o valor em foco
  e o selo "auto" na auto-minimizada. A linha sob o ponteiro ganha a camada de hover do `AppSurfaceLadders` (a mesma da
  `AppDataRow`, #612); só destaca. O balão da conta abre só por clique ou Enter (a seleção por hover de 160 ms saiu na
  #602). Clique na linha (ou Enter) abre o detalhe **e recoleta aquela conta** (#631, A04; `HudNotchBalloonState.holeRowSelected`,
  como o clique no anel). A volta "← N no buraco" só fecha o detalhe e **não** recoleta.
- **Balão da conta.** Uma linha abre o balão de conta de hoje (`HudAccountBalloonContent`, com `HudMinimizeButton`),
  com a faixa "← N no buraco" no topo; a faixa volta à lista. A cauda aponta o centro do buraco. Restaurar tira só aquela conta da lista e fecha o balão inteiro (`closeHole()`), e o balão não volta à lista. O mesmo vale para qualquer mudança de `minimized` da conta que o balão mostra, seja no balão do anel ou no detalhe aberto a partir da lista (`HudNotchBalloonState.FollowAccounts`, #631: antes o balão voltava à lista sem a conta, ou ficava aberto depois de minimizar pelo anel). Mudança de `minimized` de outra conta não fecha o balão. Buraco esvaziado também fecha. A auto-minimizada não tem botão e diz "volta
  sozinha quando couber" (EN "returns on its own when there is room"). Os rótulos vêm de `localized`.
- **Sumidouro (transição).** Minimizar: a conta encolhe de 64 a 28 dp e desliza ao longo da borda até o centro do
  buraco, em 520 ms (ease-in-out, sem overshoot). A contagem só inclui a conta quando o progresso chega a 1. Restaurar
  faz o inverso: a conta sai do buraco e a contagem desce na saída. "Reduzir animações" = troca direta. O quadro é
  função pura (`hudSinkFrame`), testada em TDD.
- **Janela.** Durante a transição a janela segue o maior tamanho (`hudMinimizeWindowSize`, #576).
- **Estado.** A sentinela do balão do buraco é `accounts.size`, a mesma chave do buraco em `HudRingStrip`.
  `holeSelection` guarda a conta escolhida na lista. Zera em `onRingHovered`, quando o balão fecha e quando a conta mostrada muda de `minimized` (#631). Abrir pela linha passa por `holeRowSelected`, que também recoleta a conta (#631, A04); a volta (`null`) não recoleta.
- **Decisões.** A ordem da lista é a de publicação. "Mais recente primeiro" do protótipo ficou fora, porque exigiria
  persistir quando cada conta entrou.
- **Risco aberto (fora do escopo da #612).** Primeira minimização com o buraco vazio: nos 520 ms do voo a conta fica
  invisível no slot até o buraco nascer (`hasHole` exige um membro com progresso 1), nas quatro bordas.

## Reordenar contas arrastando o anel (#584)

Pressão longa no anel de uma conta vira arrasto. A ordem que sai do gesto vale também para a bandeja.

- **Gesto.** Pressão de 300 ms no anel (`HUD_REORDER_HOLD_MILLIS`) vira arrasto. Clique curto continua recoletando.
- **Troca.** A conta troca de vaga com o vizinho ao passar do meio da caixa dele (`dragTargetIndex`).
- **Vizinhas.** As outras contas deslizam para abrir a vaga por `dragShiftOffsets`, com mola sem rebote.
- **Halo.** O anel capturado ganha halo dourado de 1,5 dp.
- **Soltar.** Grava `cardOrder` por `AppShellState.changeCardOrder`; vale também para a bandeja.
- **Esc.** Cancela; depende de o notch ter foco de teclado.

## Modo flutuante (#619)

Estado no commit `23b00fc4`; decisões e histórico no plano `docs/planos/hud-flutuante-619-execucao.md` (linhas A11*). Existe no Windows e no Linux (Linux desde #623, a medir no beta; macOS fora). O Windows foi medido (#340); o Linux foi liberado sem medição por decisão do dono.

- **Buraco solto.** Minimizado, o buraco fica onde foi largado, fora de qualquer borda. O disco gira atrás de `AppMotionPolicy`. Não há campo circular.
- **Soltar e encaixar.** Botão "Soltar da borda" / "Encaixar na borda", por fora da engrenagem.
- **Expandido.** A coluna de anéis da barra abre ao lado do buraco, no lado com mais espaço, com a íris da barra: 420 ms para abrir, 240 ms para fechar. Se não couber na área útil, a coluna desliza na vertical. As alças (engrenagem e encaixe) ficam abaixo da coluna quando cabem na área útil.
- **Hover por parte.** Buraco, coluna e alças têm hover próprio (`rememberHudHover`); a coluna só recolhe quando nenhuma parte está sob o ponteiro (`hovered = any`).
- **Balão.** A altura segue o conteúdo (conta, lista de minimizadas, engrenagem). Fica além da coluna e preso à área útil. Alfinete, mão e botão de soltar fecham o balão aberto. O balão da engrenagem abre centrado na engrenagem, com a ponta nela (#623); antes centrava na janela. A engrenagem abre o balão dela no hover e no clique, como no notch (#623); o clique só abre, nunca fecha, porque alternar fecharia o que o hover acabou de abrir.
- **Recoleta por clique (#631, A06).** Clique num anel da coluna chama `onRefreshAccount` com a chave da conta dele; clique num glifo em órbita do buraco minimizado faz o mesmo. O hover segue só abrindo o balão, e o clique não inicia arrasto nem fecha o balão. `HudFloatingHud` recebe `onRefreshAccount`; `HudWindowContent` liga em `viewModel.refresh(target)`, como no notch.
- **Janela de tamanho fixo.** Altura de pelo menos 2 × balão, com alças nas duas pontas. Vale também com a coluna curta (todas minimizadas).
- **Área útil.** O buraco fica preso à área útil e não cobre a barra de tarefas (#621). Na medição no Windows 11 desta issue, o buraco sobre a barra sumia atrás dela ao trocar de janela; a versão que deixava o buraco sobre a barra (`1e6824a0`) foi revertida.
- **Janela presa, buraco deslocado (#625).** A janela real fica sempre dentro da área útil. Com o buraco perto da borda, a janela para na borda e o buraco anda dentro dela; o centro gravado continua sendo o do buraco na tela. Caso medido no log da issue: área `0,30 1920×1050`, janela `778×546`, raio 40, centro pedido `1880,10` — antes a janela saía da área; agora fica em `1142,30` com o buraco em `738,40` dentro dela. O arrasto segue o ponteiro pelo centro ao vivo (`hudFloatingLiveCenter`) e a janela é posicionada pela origem presa, nunca pela origem virtual crua.
- **Barra de tarefas.** O botão na barra de tarefas é tratado em #620.
- **Gestos.** Clique direito não tem ação. Clique num glifo em órbita recoleta aquela conta e **não** alterna a lista:
  a lista aberta por hover continua aberta (#631). Clique no centro alterna a lista e não recoleta. Clique numa linha da
  lista (ou Enter) recoleta a conta dela (#631, A04); a volta "← N no buraco" não recoleta. Hover no buraco
  abre a lista (#612). Arrastar o buraco solto não o encaixa em borda.
- **Minimizar pelo balão (A05, #631).** Minimizar ou restaurar a conta que o balão mostra (balão de conta ou detalhe do buraco) fecha o balão inteiro (`hudFloatingBalloonAfterMinimize`). Outra conta, o balão do app e a lista sem conta escolhida não mudam.
- **Lista do buraco (A07, #631).** Clique numa linha da lista abre o detalhe da conta e recoleta a conta dela (`onHoleSelect` em `HudFloatingHud` chama `onRefreshAccount`); a volta "← N no buraco" (`onHoleBack`) não recoleta.

## Em tela cheia (#752)

Configurações › Aparência › "Em tela cheia", com três escolhas (`HudFullScreenMode`): **Manter** (padrão, a HUD de
sempre), **Recolher** e **Esconder**. Plano em [`hud-tela-cheia-752-execucao.md`](planos/hud-tela-cheia-752-execucao.md).

- **Só no Windows** (`hudFullScreenSupported`): foi onde a leitura foi escrita. Nas demais plataformas o controle não existe.
- **O que é tela cheia** (`coversFullScreen`): janela visível de outro processo que cobre o monitor da HUD, com folga de 4 px
  por lado. Área de trabalho, barra de tarefas e janela maximizada com barra de título não contam.
- **Por monitor.** A janela em tela cheia continua valendo quando o foco vai para outro monitor, para a própria HUD ou para
  o shell; uma janela comum no monitor da HUD a solta (`hudFullScreenCovering`).
- **Leitura a cada 400 ms**, fora da EDT, e nenhuma em "Manter". Falha nativa lê "sem tela cheia": a HUD nunca some por erro.
- **Recolher** usa o modo da #400 enquanto durar a tela cheia (`HudAutoRetractState.forced`), sem gravar `hudAutoRetract`.
  Abertura, desenho e área de clique leem `active`: um deles lendo `enabled` deixaria a faixa com o recorte do notch aberto.
  No modo flutuante, não muda nada.
- **Esconder** oculta a janela pelo DWM (`WindowsDwmCloak`), sem destruí-la nem movê-la. Os alertas são adiados pelo caminho
  do silêncio, inclusive os do Telegram, e **só** enquanto a HUD está de fato oculta: se o DWM recusar, a HUD fica e o alerta sai.
  Liberação recusada é tentada de novo a cada leitura.

## Aquecimento da GPU (#627, revertido na #629)

As 3 primeiras expansões depois do arranque engasgam no Windows (Direct3D): pausas de 227 + 354 ms na 1ª, lisas da 4ª em
diante; com `skiko.renderApi=SOFTWARE_FAST` abrem lisas desde a 1ª, e `-Xcomp` não resolve — custo de primeira execução da
GPU, não JIT. Medições no plano `docs/planos/hud-aquecimento-gpu-627-execucao.md`.

- **Tentativa recusada (#627 → #629).** Abrir e fechar a janela 3 vezes no arranque com o conteúdo a alfa 0,01
  (`graphicsLayer` com `CompositingStrategy.ModulateAlpha` na raiz) tirou o engasgo, mas no `v42.3.0-beta.15` a HUD
  apareceu aberta por inteiro, visível, nos ciclos. Usabilidade recusada pelo dono do produto; código revertido.
- **Não repetir sem conferir a tela.** A validação mediu só a cadência dos quadros. Aquecimento futuro precisa provar,
  por captura de tela no app empacotado, que nada aparece. Por que o alfa 0,01 não valeu não foi investigado.
- **Renderizador por preferência (#731, #735).** "Aceleração por hardware" (Configurações → Aparência) nasce
  desligada: `skiko.renderApi=SOFTWARE_FAST` no Windows (medição repetida, 3× por célula, em
  `docs/planos/aceleracao-hardware-731-execucao.md`) e `SOFTWARE` no Linux X11 e no macOS (#735, sem medição); some no
  Wayland, que já força `SOFTWARE`. Ligá-la volta ao renderizador nativo depois de reiniciar.

## Fora do alcance dos testes

Os testes de componente desenham numa cena fora de tela, sem janela AWT e sem gerenciador de
janelas; os de geometria provam a conta, não o que o sistema faz com ela. O que depende do sistema
de janelas só se sabe **medindo na máquina** — como o Codenotch escreve no `TASKS.md` o que o render
fora de tela não enxerga. Esta é a lista a conferir quando um host de janela muda ("Platform
reality" no `CONTRIBUTING.md`, #342). Célula vazia é **não medido**, não "funciona".

| Comportamento | Windows 11 | Linux | macOS |
|---|---|---|---|
| Recorte da janela parada (`Window.shape`) deixa o clique passar e corta a pintura | medido (C11, #294) | quebrado no elementary 6.1/Gala (X11): o `shape = null` não tira o recorte e o balão sai cortado (#340). Ligado **só sem alfa** desde a #426, e a limpeza é o retângulo da janela, nunca `null`; limpar um recorte que nunca foi aplicado corta a pintura (medido) | |
| Alfa da janela ao cruzar de `GraphicsDevice` | | **medido** (#426, Bazzite 44/KDE Plasma/Wayland com XWayland/NVIDIA, dois monitores): a configuração padrão de **todo** monitor é de 24 bits e o AWT troca a da janela ao cruzar — `32 → 24 → 32 → 24 → 32`, inclusive voltando ao primário. A janela nasce na configuração com alfa e renasce quando o monitor muda ou o alfa cai | |
| Posição pedida respeitada na abertura | | KWin: **medido** (#426, `pedido == obtido`). COSMIC (Pop!_OS, XWayland): **ignorada** (#430, pacote do relator da #416) — a janela é centralizada no monitor que o compositor escolhe, às vezes o outro. A adoção do monitor no renascimento é **só** do COSMIC e não foi medida nele: simulada no KWin com `XDG_CURRENT_DESKTOP=COSMIC` e a janela movida por fora. **Medido no COSMIC aninhado** (#434, `cosmic-comp` 1.10.0): ignorada também **depois** da abertura, em toda janela gerenciada; a HUD `POPUP` (override-redirect) fica na posição pedida | |
| Recriar a janela nativa para recuperar o alfa | | **medido** (#426): o Compose **para de emitir quadros** depois — 0 pixels em 75 s com o dashboard publicando a cada 60 s, contra 272 pixels em 80 s sem a travessia. Por isso não há remendo: a janela renasce inteira | |
| Troca de janela no renascimento | | **medido** (#426): descartar a antiga antes de a nova pintar deixa um quadro sem janela, e a barra pisca a cada travessia. A antiga sai `HUD_WINDOW_DISPOSE_DELAY_MILLIS` depois | |
| Clique em pixel transparente é engolido pela janela | medido (C11) | provável no X11, com a janela sem recorte (#340) — custo não medido | |
| Janela transparente que muda de origem mostra quadro antigo | medido (#294, 39–49 de ~668 quadros) | | |
| `alwaysOnTop` perde para a barra de tarefas *topmost* | medido (#288) | | |
| Buraco sobre a barra de tarefas some atrás dela ao trocar de janela | medido no Windows 11 (#619) | o buraco fica preso à área útil (#621) | |
| Monitor sob o ponteiro e encaixe na área útil | medido (#273, #288) | | |
| Modo flutuante com alfa (área transparente da janela flutuante) | medido (#619) | liberado sem medição (#623): com alfa o recorte não vale (#426) e a área transparente pode engolir cliques — medir no beta | |

**Parte disso virou medida automática** (`./gradlew probeHudAlpha`, #426). A sonda abre uma janela
transparente na mesma `GraphicsConfiguration` que o app escolhe, por monitor, e **falha** se ela não
nascer com 32 bits; depois atravessa para cada outro monitor e reporta o que o AWT fez — isso ela só
registra, porque é o comportamento que a HUD contorna renascendo. Precisa de sessão gráfica, e de
dois monitores para a travessia valer, então fica fora do CI e do `allTests`. Saída da máquina de
medição:

```
monitores: 2
  :0.0  padrão=24bpp  alfaPorPixel=true  limites=[x=0,y=1440,width=3440,height=1440]
  :0.1  padrão=24bpp  alfaPorPixel=true  limites=[x=421,y=0,width=2560,height=1440]
ok    :0.0 nasce com 32bpp (esperado 32)
      ao cruzar para :0.1: 24bpp (o AWT troca; a HUD renasce)
ok    :0.1 nasce com 32bpp (esperado 32)
      ao cruzar para :0.0: 24bpp (o AWT troca; a HUD renasce)
RESULTADO: ok
```

**O pacote `--diagnostics` também mede o que não dá para pedir ao relator** (#430). O
`environment.txt` traz uma linha por monitor (`screen.N=id=… bounds=… insets=… default=…bpp
alpha=…`): o pacote da #416 não trazia, e os limites dos monitores do COSMIC tiveram de ser
deduzidos de onde ele centralizou a janela. No `app.log`, `hud-alfa sem orçamento` marca o fim das
tentativas de renascimento (antes só a falta de uma quarta tentativa contava isso), e `hud movida
pelo sistema: pedido … obtido …` registra, só no caminho Linux e fora do arrasto, cada vez que a
janela aparece fora da última posição pedida pelo app, com teto de
`HUD_SYSTEM_MOVE_REPORT_LIMIT` linhas por janela.

O resto da lista continua sendo "abra e olhe": é por isso que ela existe.
| Escalas diferentes por monitor | só em máquina real | | |
| Faixa recolhida de 10dp recebe o ponteiro (modo recolher, #400), com opacidade 55% e 100% | | | |
| "Em tela cheia" com navegador, player e jogo: recolher, esconder e voltar (#752) | | só Windows | só Windows |
| Área vazia da janela sem recorte abre a barra recolhida sem querer (#400) | não se aplica (recorte) | | |
| Maximizar zera o recorte dos cantos (`DesktopWindowFrame`, `shape = null`) | em uso desde maio | risco da #340, sem relato | |

Ao medir um item, preencha a célula com a data, a máquina e a issue, no mesmo commit da mudança.

## Notas da geometria (movidas do código)

Frases de comentário de `HudNotchGeometry.kt` que saíram do código na #647, na ordem do arquivo. Cada frase é literal do original.

- `HudNotchGeometry.kt` (cabeçalho do arquivo): Medir e devolver para a janela fecharia o laço `redimensionar → recompor → medir → redimensionar`; estimar pela métrica da fonte só funciona porque a escala `label*` é **mono**. As medidas saem em dp de composição; quem aplica à janela multiplica por `uiScaleFactor(...)`, como a HUD anterior já fazia.
- `HUD_EMOJI_BADGE_SIZE`: A conta do excesso (#585): o centro da lua fica a (anel/2 + lua/2) do centro do anel, a 45°, encostando por fora da trilha. Logo o excesso é (32 + 9)/√2 + 9 − 32 ≈ 6 dp, com anel 64 dp e lua 18 dp.
- `HudNotchSizes`: O maior, e não o da conta em foco: passar de um anel para outro não pode redimensionar a janela AWT, que é o tranco que a HUD já teve.
- `hudNotchSizes`: O notch mostra, por conta, o anel, uma linha por anel com a janela e o percentual ([HudAccount.stripLines], #286) e a palavra do estado — a palavra porque cor nunca informa sozinha. O detalhe é o balão de **uma** conta, a do anel sob o ponteiro, como no Codenotch. Com seis ou sete APIs numa tela de notebook a faixa completa atravessava a tela inteira; compacta ela mede menos da metade. A palavra não some da HUD: continua no cabeçalho do balão e na descrição do anel, e o tom do anel segue dizendo o estado de relance. Sem contas é a linha de carregamento: a palavra [fallbackLabel] no lugar dos anéis, e nenhum balão.
- `hudMaxAlongFraction`: Nas laterais não há título nem aba, e o teto sobe para 80% (L1): com os 45% de cima, três contas numa tela de notebook compactavam e a segunda janela e a pílula sumiam da faixa.
- `HUD_APP_BALLOON_UPDATE_DETAIL_LINES`: O aviso de atualização no balão da engrenagem é um `AppBanner` (issue #291): a frase solta em duas linhas coloridas não tinha forma de aviso. `HudNotchTextFitTest` mede título e detalhe contra ela.
- `hudAppBalloonHeight`: A altura do balão da engrenagem: título, a linha de versão e contagem (F10), a fileira de ações do rodapé, quando há atualização pendente o banner dela e — com ação — o botão, e por último, sempre, "Sair do Usage Monitor" (#416), os dois botões na altura de controle do sistema.
- `STATUS_PILL_CHROME_WIDTH`: Cada peça arredonda para pixel à parte, e em escala fracionária a soma passava até 0,6dp da conta (`HudNotchTextFitTest`, 110% a 144%): daí a folga de 1dp, a mesma do texto.
- `charWidth`: O Skia devolve a largura da linha arredondada para cima em pixel inteiro, e em densidade fracionária (115% sobre os 125% do Windows) isso passa da conta em até um pixel — que nunca é mais que 1dp com densidade ≥ 1. Sem a folga a faixa somava a diferença de cada texto, e o último item, a contagem, ficava espremido e quebrava em "04:5" (`HudNotchTextFitTest`).
- `hudWindowBounds`: A borda da janela que encosta na tela **não** tem margem — o notch é reto ali e rente —; as outras três têm [HUD_SHADOW_MARGIN] para a sombra. Parado e aberto ele é o notch **com as alças** (`HudNotchSizes.withHandles`): com o mesmo recorte nos dois estados o notch não anda na tela ao abrir, e as alças nunca ficam fora dela.
- `hudDockedWindowBounds`: Janela transparente que muda de origem mostra um ou dois quadros do conteúdo antigo no lugar novo — medido no Windows 11 (E11): o notch pulava e voltava com o redimensionamento do Compose, com `setBounds` numa chamada só e com ele antes do estado. Com a origem fixa, nenhum quadro fora do lugar. A E11 fixou a origem só ao longo da borda, e embaixo e à direita a espessura ainda andava: na direita o notch aparecia 274px para dentro da tela a cada abrir e sumia a cada fechar (issue #294, 39–49 de ~668 quadros no spike). Agora a janela não muda nem de tamanho entre os dois estados; quem muda é a área de clique ([hudRestHitRegion]).
- `hudRestHitRegion`: O host a aplica como `Window.shape`, que no spike da #294 deixou o clique passar fora dela e não tirou quadro nenhum do lugar. O notch é posicionado pela mesma conta do layout de `HudNotch`: centrado em [HudWindowBounds.notchCenterInWindow] e preso dentro da janela.
- `hudDragWindowBounds`: Ele começava da origem da janela aberta — só dá para pegar a mão com o notch aberto — e só encolhia o tamanho. Em cima e à esquerda as duas origens coincidem; embaixo e à direita a aberta fica recuada pelo balão, e o notch saltava 274dp para longe do ponteiro e seguia o arrasto inteiro com esse vão.

## Folga da órbita das luas (A07, #714)

A órbita das luas do anel (`agentMoonGeometry`: raio 38, halo 4,6, traço 1, num anel de 64 dp) passa cerca de 11 dp
para fora do anel. Essa folga é **reservada sempre**, sem depender da contagem de agentes: `agentMoonClearance`
(órbita + halo + meio traço − meio anel, arredondada para cima) dá 12 dp no anel de 64 dp.

- Empilhado (anel sobre o texto, vertical e a cota em foco na compacta): `HUD_AGENT_MOON_CLEARANCE` (12 dp).
- Lado a lado (texto ao lado do anel, horizontal): `HUD_RING_BESIDE_GAP` = max(`HUD_RING_TEXT_GAP` 6 dp, 12 dp) = 12 dp.
- `HudNotchGeometry.kt` (medida) e `HudRingStrip.kt` (desenho) usam as mesmas constantes; mudar uma sem a outra
  faz o notch e o desenho divergirem.

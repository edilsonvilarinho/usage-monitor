const { AppWindowFrame, AppSettingsNav, AppPanel, AppPanelHeader, AppPanelBody, AppSwitch, AppTextField, AppButton, AppKey, AppValue, AppDataRow, AppSourceMark, AppStatusIndicator, AppBanner, AppSegmentedControl, AppIconButton } = DS;

function Slider({ label, value, min, max, unit, onChange }) {
  return (
    <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--s3)' }}>
      <span style={{ fontFamily: 'var(--mono)', fontSize: 'var(--t12)', width: 190 }}>{label}</span>
      <input type="range" min={min} max={max} value={value} onChange={(e) => onChange(Number(e.target.value))}
        style={{ flex: 1, accentColor: 'var(--fg)' }} />
      <AppValue size="sm" style={{ width: 54, textAlign: 'right' }}>{value}{unit}</AppValue>
    </div>
  );
}

const TEAM_ACCOUNT_ROW = { display: 'flex', alignItems: 'center', gap: 'var(--s3)', padding: 'var(--s2) var(--s3)', border: '1px solid var(--border)', borderRadius: 'var(--r2)' };

function TeamStep({ num, title, summary, open = false, children }) {
  const [expanded, setExpanded] = React.useState(open);
  return (
    <div style={{ borderTop: '1px solid var(--border)' }}>
      <div role="button" tabIndex={0} aria-expanded={expanded} onClick={() => setExpanded(!expanded)}
        style={{ display: 'flex', alignItems: 'center', gap: 'var(--s3)', padding: 'var(--s2) 0', cursor: 'pointer' }}>
        <span style={{ fontFamily: 'var(--mono)', color: 'var(--muted)' }}>{expanded ? '▾' : '▸'}</span>
        <span style={{ fontFamily: 'var(--mono)', fontSize: 'var(--t12)' }}>{num}</span>
        <AppValue size="sm" style={{ flex: 1 }}>{title}</AppValue>
        <AppValue size="sm" dim>{summary}</AppValue>
      </div>
      {expanded ? <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--s2)', paddingBottom: 'var(--s3)' }}>{children}</div> : null}
    </div>
  );
}

// Sub-linha sob o DeepSeek (issue #740): moeda do saldo, visível só com a integração ligada.
function MoedaSaldoSubRow({ last }) {
  const [moeda, setMoeda] = React.useState('Automático');
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--s1)', padding: 'var(--s2) var(--s3) var(--s3) calc(var(--s3) + 14px)', borderBottom: last ? 0 : '1px solid var(--border)' }}>
      <AppKey>MOEDA DO SALDO</AppKey>
      <AppSegmentedControl items={['Automático', 'USD', 'CNY']} value={moeda} onChange={setMoeda} />
      <span style={{ fontFamily: 'var(--sans)', fontSize: 'var(--t12)', color: 'var(--muted)' }}>Automático: usa USD, porque a conta tem saldo em dólar.</span>
    </div>
  );
}

const APIS = [
  { nome: 'Anthropic', source: 'anthropic', origem: 'GET api.anthropic.com/api/oauth/usage', req: '~/.claude/.credentials.json', on: true },
  { nome: 'Codex', source: 'codex', origem: 'GET chatgpt.com/backend-api/codex/usage', req: '~/.codex/auth.json + cap_sid', on: true },
  { nome: 'MiniMax', source: 'minimax', origem: 'GET minimax.io/v1/token_plan/remains', req: 'MINIMAX_API_KEY', on: true },
  { nome: 'DeepSeek', source: 'deepseek', origem: 'GET api.deepseek.com/user/balance', req: 'DEEPSEEK_API_KEY', on: true },
  { nome: 'OpenCode Zen Free', source: 'opencode', origem: 'leitura local de opencode.db', req: 'base local do OpenCode', on: true },
  { nome: 'OpenCode Go', source: 'opencode', origem: 'GET opencode.ai/zen/go/v1/usage', req: 'chave da API do OpenCode', on: true },
  { nome: 'Kilo Free', source: 'kilo', origem: 'leitura local de kilo.db', req: 'base local do Kilo', on: false },
  { nome: 'OpenRouter', source: 'openrouter', origem: 'GET openrouter.ai/api/v1/credits', req: 'chave da API do OpenRouter', on: true },
  { nome: 'Gemini CLI', source: 'gemini', origem: 'leitura local de ~/.gemini/tmp/*/chats/*.jsonl', req: 'sessões existentes; tokens não representam quota', on: false },
  { nome: 'Cursor', source: 'cursor', origem: 'GET cursor.com/api/usage-summary (rota pessoal sem contrato público)', req: 'sessão existente em state.vscdb', on: false },
  { nome: 'Antigravity CLI', source: 'gemini', origem: 'agy --print /usage (respondido pelo CLI, sem turno de modelo)', req: 'agy 1.2.9+ instalado e autenticado', on: false }
];

export function Settings() {
  const [sec, setSec] = React.useState('Aparência');
  const [opacity, setOpacity] = React.useState(100);
  const [scale, setScale] = React.useState(115);
  const [autoStart, setAutoStart] = React.useState(true);
  const [dark, setDark] = React.useState(true);
  const [lang, setLang] = React.useState('PT');
  const [spike, setSpike] = React.useState('3×');
  const [team, setTeam] = React.useState(false);
  const [apis, setApis] = React.useState(APIS.map((a) => a.on));

  return (
    <AppWindowFrame title="Configurações" style={{ width: 900 }}>
      <AppPanel style={{ flexDirection: 'row', overflow: 'hidden', minHeight: 420 }}>
        <AppSettingsNav items={['Aparência', 'Sistema', 'Alertas', 'APIs', 'Contas', 'Time']} value={sec} onChange={setSec} />
        <div style={{ flex: 1, padding: 'var(--s4)', display: 'flex', flexDirection: 'column', gap: 'var(--s3)', minWidth: 0 }}>
          {/* Issue #399 (X1): a antiga aba Geral virou Aparência (o que a janela mostra)
              e Sistema (o que o app faz fora dela). */}
          {sec === 'Aparência' ? (
            <React.Fragment>
              {/* Issue #399 (X10): prévia da barra HUD — o próprio notch, fechado e sem gesto. */}
              <AppKey>Prévia da barra HUD</AppKey>
              <div style={{ alignSelf: 'center', background: 'var(--surface)', border: '1px solid var(--border)', borderTop: 'none', borderRadius: '0 0 12px 12px', padding: 'var(--s2) var(--s4)', fontFamily: 'var(--mono)', fontSize: 'var(--t12)', opacity: opacity / 100 }}>
                Claude 7d 41% · 5h 68% · Atenção
              </div>
              <AppSwitch checked={dark} onChange={setDark} label="Tema escuro" />
              <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--s3)' }}>
                <span style={{ fontFamily: 'var(--mono)', fontSize: 'var(--t12)', width: 190 }}>Idioma</span>
                <AppSegmentedControl items={['PT', 'EN']} value={lang} onChange={setLang} />
              </div>
              <Slider label="Opacidade da janela" value={opacity} min={50} max={100} unit="%" onChange={setOpacity} />
              <Slider label="Tamanho da interface" value={scale} min={80} max={150} unit="%" onChange={setScale} />
              <span style={{ fontFamily: 'var(--sans)', fontSize: 'var(--t12)', color: 'var(--muted)', borderLeft: '2px solid var(--border)', paddingLeft: 'var(--s3)' }}>
                Mudar a escala redimensiona a janela principal na mesma razão, para caber o mesmo conteúdo.
              </span>
              <AppSwitch checked={false} label="Reduzir animações"
                hint="Troca telas, barras e menus de uma vez, sem transição, e desliga o que gira ou pulsa para indicar sessão ativa." />
              {/* Issues #731 e #735: Windows, macOS e Linux X11 (some no Wayland); nasce desligada; vale depois de reiniciar. */}
              <AppSwitch checked={false} label="Aceleração por hardware"
                hint="Usa a placa de vídeo para desenhar as janelas. Desligada, o processador desenha e a barra HUD abre sem engasgar desde a primeira vez. Vale depois de reiniciar o Usage Monitor." />
            </React.Fragment>
          ) : null}

          {sec === 'Sistema' ? (
            <React.Fragment>
              <AppKey>Inicialização e bandeja</AppKey>
              {/* Issue #419: com --user-data-dir o interruptor vem desligado, com reason="Indisponível com --user-data-dir: a entrada de inicialização abriria o app na pasta padrão, não nesta." */}
              <AppSwitch checked={autoStart} onChange={setAutoStart} label="Iniciar com o sistema" hint="Registro Run no Windows, .desktop no Linux, LaunchAgent no macOS." />
              {/* Issue #328: desligado por padrão; o anel mostra o maior percentual vigente. */}
              <AppSwitch checked={false} label="Anel de uso na bandeja"
                hint="Desenha em volta do ícone da bandeja o maior percentual entre as cotas vigentes. A dica do ícone continua listando cada conta." />
              {/* Issue #411: ligada por padrão; o mesmo interruptor aparece no modal da dica. */}
              <AppSwitch checked={true} label="Mostrar a dica do dia ao abrir"
                hint="Uma por dia, na primeira abertura do dia, inclusive pelo início com o sistema. Todas as funções continuam na Ajuda." />
              <AppKey>Atualizações</AppKey>
              {/* Issue #419: com --user-data-dir o motivo é a raiz isolada — reason="Indisponível com --user-data-dir: o instalador reabre o app na pasta padrão. Atualize pela instância sem a opção." */}
              <AppSwitch checked={false} disabled label="Atualização automática"
                reason="Instalação .deb: aqueles arquivos pertencem ao gerenciador de pacotes, e escrever por cima deles produz uma árvore que o próximo apt upgrade desfaz." />
              {/* Issue #355: canal beta, desligado por padrão; desligar não faz downgrade. */}
              <AppSwitch checked={false} label="Receber versões beta"
                hint="Oferece também as versões beta, que chegam antes da estável e podem ter defeitos. Desligar não volta para a versão anterior: o app fica na beta até sair uma estável mais nova." />
              <AppKey>Diagnóstico</AppKey>
              <AppButton variant="primary">Reportar um bug</AppButton>
            </React.Fragment>
          ) : null}

          {sec === 'Alertas' ? (
            <React.Fragment>
              <AppKey>Limiares de cota</AppKey>
              <div style={{ display: 'flex', gap: 'var(--s3)' }}>
                <AppTextField label="Atenção" value="75" style={{ width: 90 }} />
                <AppTextField label="Crítico" value="90" style={{ width: 90 }} />
                <AppTextField label="Esgotado" value="100" style={{ width: 90 }} />
              </div>
              {/* O alcance é declarado na tela (issue #194): saldo pré-pago nasce com
                  used = 0 e atividade observada com total = 0, então nessas cinco
                  fontes nenhum limiar é avaliado. Antigravity e Cursor são cotas e
                  entram (issue #267). A frase sai sempre, inclusive com o alerta
                  desligado — ali ela explica o que ligar não vai cobrir. */}
              <span style={{ fontFamily: 'var(--sans)', fontSize: 'var(--t12)', color: 'var(--muted)' }}>
                O limiar mede percentual contra o teto da cota. Saldo pré-pago não tem teto
                (DeepSeek, OpenRouter) e atividade observada não informa limite
                (OpenCode Zen Free, Kilo Free, Gemini CLI): nessas fontes nenhum limiar é avaliado.
              </span>
              <AppSwitch checked label="Alertar quando uma sessão CLI saturar" />
              <AppSwitch checked label="Notificação nativa do sistema" />
              {/* Mede distância até o hábito do usuário, não até o teto da cota: um dia
                  três vezes acima do normal não cruza limiar nenhum enquanto estiver
                  longe do limite. Segmentado porque o múltiplo é escolha única. */}
              <AppSwitch checked label="Avisar quando o consumo do dia fugir do habitual" />
              <AppKey>Múltiplo do habitual</AppKey>
              <AppSegmentedControl items={['2×', '3×', '5×']} value={spike} onChange={setSpike} />
              <AppKey>Período de silêncio</AppKey>
              <div style={{ display: 'flex', gap: 'var(--s3)' }}>
                <AppTextField label="De" value="22:00" style={{ width: 110 }} />
                <AppTextField label="Até" value="08:00" style={{ width: 110 }} />
              </div>
            </React.Fragment>
          ) : null}

          {sec === 'APIs' ? (
            <AppPanel>
              <AppPanelHeader title="APIs monitoradas" subtitle="uma linha por integração · remota ou local" />
              <AppPanelBody flush>
                {APIS.map((a, i) => (
                  <React.Fragment key={a.nome}>
                  <AppDataRow mark={<AppSourceMark source={a.source} />} last={(a.source === 'deepseek' && apis[i]) || i === APIS.length - 1}>
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 0, flex: 1, minWidth: 0 }}>
                      <AppValue size="sm">{a.nome}</AppValue>
                      <AppKey>{a.origem}</AppKey>
                    </div>
                    <AppKey dim>{a.req}</AppKey>
                    <AppSwitch checked={apis[i]} onChange={(v) => setApis((s) => s.map((x, j) => (j === i ? v : x)))} />
                  </AppDataRow>
                    {a.source === 'deepseek' && apis[i] ? <MoedaSaldoSubRow last={i === APIS.length - 1} /> : null}
                  </React.Fragment>
                ))}
              </AppPanelBody>
            </AppPanel>
          ) : null}

          {/* O diálogo da chave, aberto pelo lápis da linha ou ao ligar uma fonte
              sem chave. Não é primitiva própria: é painel sobre o modal do
              sistema. "Testar chave" faz a coleta real pelo repositório da fonte
              (issue #204) e o veredito sai como AppStatusIndicator junto do
              campo — nunca toast, que some antes de ser lido. Âmbar é o terceiro
              veredito: chave válida com plano/assinatura ausente, e também 429 e
              503, em que não houve veredito nenhum sobre a chave. */}
          {sec === 'APIs' ? (
            <AppPanel style={{ maxWidth: 520 }}>
              <AppPanelHeader title="Configurar MiniMax" subtitle="diálogo do lápis · chave nunca vem pré-preenchida" />
              <AppPanelBody>
                <AppKey>A chave é gravada localmente com acesso restrito ao dono.</AppKey>
                <AppTextField label="API key" value="••••••••••••••••" />
                <AppStatusIndicator level="warn">Chave válida, sem plano ativo na MiniMax.</AppStatusIndicator>
                <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 'var(--s2)' }}>
                  <AppButton variant="ghost">Remover chave</AppButton>
                  <AppButton variant="ghost">Cancelar</AppButton>
                  <AppButton variant="ghost">Testar chave</AppButton>
                  <AppButton>Salvar</AppButton>
                </div>
              </AppPanelBody>
            </AppPanel>
          ) : null}

          {sec === 'Contas' ? (
            <React.Fragment>
              <AppBanner level="warn" title="1 perfil detectado aguardando confirmação">
                Perfis novos ficam desabilitados até você confirmar. A app apenas monitora: não executa login/logout e não remove arquivos de credenciais.
              </AppBanner>
              <AppPanel>
                <AppPanelHeader title="Contas Anthropic" subtitle="perfil padrão e CLAUDE_CONFIG_DIR adicionais" actions={<AppButton variant="ghost">Adicionar perfil</AppButton>} />
                <AppPanelBody flush>
                  {[
                    ['Padrão', '~/.claude', 'dev@example.com — Example Org', true, 'ok', 'Habilitado'],
                    ['Sandbox', '~/.claude-sandbox', 'qa@example.com — Example Org (Sandbox)', true, 'ok', 'Habilitado'],
                    ['Detectado', '~/.claude-informata', 'identidade não lida ainda', false, 'warn', 'Aguardando']
                  ].map(([nome, caminho, id, on, lvl, word], i) => (
                    <AppDataRow key={nome} mark={<AppSourceMark source="anthropic" />} last={i === 2}>
                      <div style={{ display: 'flex', flexDirection: 'column', gap: 0, flex: 1, minWidth: 0 }}>
                        <AppValue size="sm">{nome} · {caminho}</AppValue>
                        <AppKey>{id}</AppKey>
                      </div>
                      <AppStatusIndicator level={lvl}>{word}</AppStatusIndicator>
                      <AppIconButton variant="ghost" glyph="×" label={'Remover ' + nome} />
                    </AppDataRow>
                  ))}
                </AppPanelBody>
              </AppPanel>
              {/* Issue #329: contas Codex extras, um diretório CODEX_HOME por conta. */}
              <AppPanel>
                <AppPanelHeader title="Contas Codex extras" subtitle="a padrão (~/.codex) já tem card" actions={<AppButton>Adicionar</AppButton>} />
                <AppPanelBody flush>
                  <AppDataRow mark={<AppSourceMark source="codex" />} last>
                    <div style={{ display: 'flex', flexDirection: 'column', gap: 0, flex: 1, minWidth: 0 }}>
                      <AppValue size="sm">codex-trabalho</AppValue>
                      <AppKey>C:/Users/dev/codex-trabalho</AppKey>
                    </div>
                    <AppSwitch checked />
                    <AppIconButton variant="ghost" glyph="×" label="Remover codex-trabalho" />
                  </AppDataRow>
                </AppPanelBody>
              </AppPanel>
            </React.Fragment>
          ) : null}

          {sec === 'Time' ? (
            <React.Fragment>
              <AppKey>Times</AppKey>
              <AppDataRow mark={<AppSourceMark source="anthropic" />} last>
                <AppValue>Pessoal — {team ? 'ativo' : 'desligado'}</AppValue>
              </AppDataRow>
              <AppSwitch checked={team} onChange={setTeam} label="Integração com time" hint="Recurso opcional, desligado por default. A empresa opera o servidor; não há serviço gerenciado. Mestre-detalhe (#547): a lista acima escolhe o time aberto." />
              <div style={{ display: 'flex', flexDirection: 'column' }}>
                <TeamStep num={1} title="Conexão" summary={team ? 'Não testado' : 'Desligado'}>
                  <AppTextField label="Nome do time" placeholder="Empresa" disabled={!team} />
                  <AppTextField label="Servidor" placeholder="https://usage.example.com" disabled={!team} />
                  <AppTextField label="Seu apelido" placeholder="ana" disabled={!team} />
                  <div><AppButton variant="ghost">Testar conexão</AppButton></div>
                </TeamStep>
                <TeamStep num={2} title="Contas" summary={team ? '2 de 3 ligadas' : 'Desligado'} open>
                  <div style={TEAM_ACCOUNT_ROW}>
                    <div style={{ display: 'flex', flexDirection: 'column', flex: 1, minWidth: 0 }}>
                      <AppValue size="sm">Padrão</AppValue>
                      <AppKey>pessoal@exemplo.com</AppKey>
                    </div>
                    <div style={{ display: 'flex', alignItems: 'flex-end', gap: 'var(--s1)', flex: 1 }}>
                      <AppTextField label="Chave da conta" type="password" value="um_sk_exemplo_nao_use" style={{ flex: 1 }} />
                      <AppIconButton variant="ghost" glyph="◉" label="Mostrar chave" />
                    </div>
                    <AppStatusIndicator level="ok">ligada</AppStatusIndicator>
                    <AppSwitch checked={true} disabled={!team} />
                  </div>
                  <div style={TEAM_ACCOUNT_ROW}>
                    <div style={{ display: 'flex', flexDirection: 'column', flex: 1, minWidth: 0 }}>
                      <AppValue size="sm">TRABALHO</AppValue>
                      <AppKey>dev@empresa.com.br</AppKey>
                    </div>
                    <div style={{ display: 'flex', alignItems: 'flex-end', gap: 'var(--s1)', flex: 1 }}>
                      <AppTextField label="Chave da conta" placeholder="Cole a chave deste e-mail" style={{ flex: 1 }} />
                      <AppIconButton variant="ghost" glyph="◉" label="Mostrar chave" />
                    </div>
                    <AppStatusIndicator level="warn">falta a chave</AppStatusIndicator>
                    <AppSwitch checked={true} disabled={!team} />
                  </div>
                  <div style={TEAM_ACCOUNT_ROW}>
                    <div style={{ display: 'flex', flexDirection: 'column', flex: 1, minWidth: 0 }}>
                      <AppValue size="sm">INFORMATA</AppValue>
                      <AppKey>sem login</AppKey>
                    </div>
                    <AppStatusIndicator level="off">desligada</AppStatusIndicator>
                    <AppSwitch checked={false} disabled={!team} />
                  </div>
                </TeamStep>
                <TeamStep num={3} title="Administração" summary="Desligado">
                  <AppSwitch checked={false} disabled={!team} reason="Ligue a integração com time primeiro." label="Eu administro este servidor" />
                  <div><AppButton variant="ghost">Gerenciar chaves de conta</AppButton></div>
                </TeamStep>
              </div>
            </React.Fragment>
          ) : null}
        </div>
      </AppPanel>
    </AppWindowFrame>
  );
}

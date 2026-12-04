import { z } from 'zod';

const TEXT_MAX = 400;

/** Timestamps chegam em epoch millis, iguais aos que o indice local grava. */
const epochMillis = z.number().int().nonnegative();

const tokenCount = z.number().int().nonnegative().default(0);

const nullableText = z.string().max(TEXT_MAX).nullable().default(null);

const optionalAccountEmail = z
  .string()
  .trim()
  .max(TEXT_MAX)
  .email()
  .transform((value) => value.toLowerCase())
  .nullish()
  .default(null);

export const memberSchema = z.object({
  deviceId: z.string().min(1).max(TEXT_MAX),
  alias: z.string().trim().min(1).max(60),
  hostName: nullableText,
  organizationUuid: nullableText,
  organizationName: nullableText,
});

export const sessionSchema = z.object({
  sessionId: z.string().min(1).max(TEXT_MAX),
  cwd: nullableText,
  gitBranch: nullableText,
  firstTs: epochMillis,
  lastTs: epochMillis,
  liveContextTokens: tokenCount,
  liveContextModel: nullableText,
});

export const turnSchema = z.object({
  sessionId: z.string().min(1).max(TEXT_MAX),
  messageId: z.string().min(1).max(TEXT_MAX),
  ts: epochMillis,
  model: nullableText,
  isSidechain: z.boolean().default(false),
  inputTokens: tokenCount,
  outputTokens: tokenCount,
  cacheReadTokens: tokenCount,
  cacheWrite5mTokens: tokenCount,
  cacheWrite1hTokens: tokenCount,
  // Subagente que produziu o turno. Ausente em cliente antigo: vira null (nao medido), nunca 0.
  agentId: z.string().min(1).max(TEXT_MAX).nullish().default(null),
});

/**
 * O limite de turnos por requisicao e configuravel porque ele define o tamanho
 * do lote de backfill do cliente: o app envia em lotes e o servidor precisa
 * aceitar pelo menos um lote inteiro.
 */
export function createIngestSchema(maxTurnsPerRequest: number) {
  return z.object({
    accountKey: z.string().min(1).max(TEXT_MAX),
    accountEmail: optionalAccountEmail,
    member: memberSchema,
    sessions: z.array(sessionSchema).max(maxTurnsPerRequest).default([]),
    turns: z.array(turnSchema).max(maxTurnsPerRequest).default([]),
  });
}

export type IngestRequestBody = z.infer<ReturnType<typeof createIngestSchema>>;

/**
 * Batida de presenca: "esta maquina esta com o app aberto agora".
 *
 * Reusa [memberSchema] em vez de declarar os campos de novo — e exatamente o
 * membro do ingest, sem sessoes nem turnos, e um schema paralelo divergiria
 * dele no primeiro campo novo de identidade.
 *
 * Sem nenhum campo de timestamp, de proposito: o `last_seen_at` sai do relogio
 * do servidor. Aceitar o do cliente deixaria uma maquina se declarar
 * eternamente online.
 */
export const presenceBodySchema = z.object({
  accountKey: z.string().min(1).max(TEXT_MAX),
  accountEmail: optionalAccountEmail,
  member: memberSchema,
});

export type PresenceRequestBody = z.infer<typeof presenceBodySchema>;

/**
 * `since` fica opcional em vez de anulavel com default: `z.coerce` roda antes de
 * qualquer default e transformaria a ausencia do parametro em `NaN`.
 */
/**
 * Corte entre turnos consecutivos acima do qual a pausa deixa de ser tempo de
 * trabalho, em milissegundos.
 *
 * Quem manda o valor e o cliente, e o default so cobre cliente antigo: a
 * constante mora no dominio do app (`TURN_GAP_CUTOFF_MILLIS`), e duplica-la aqui
 * como fonte da verdade daria duas respostas para a mesma pergunta — o mesmo
 * motivo pelo qual este servidor nao precifica turno.
 */
export const DEFAULT_GAP_CUTOFF_MS = 5 * 60 * 1_000;

/** Um dia como teto: acima disso o "intervalo" ja nao descreve trabalho seguido. */
const GAP_CUTOFF_MAX_MS = 24 * 60 * 60 * 1_000;

/**
 * Recorte semiaberto: `since <= ts < until`.
 *
 * `since` sempre foi inclusivo, entao `until` tem de ser exclusivo — com os dois
 * inclusivos, duas janelas adjacentes contariam duas vezes o turno que cai
 * exatamente na fronteira, e um relatorio mensal somaria mais que o ano.
 *
 * O `path` vai explicito no refino porque sem ele a issue nasce sem caminho e a
 * mensagem de erro das rotas sai como "parametros ausentes".
 */
const withUntilAfterSince = <T extends z.ZodRawShape>(shape: T) =>
  z
    .object(shape)
    .refine(
      (value) =>
        (value as { since?: number; until?: number }).until === undefined ||
        (value as { since?: number; until?: number }).since === undefined ||
        (value as { since: number; until: number }).until >
          (value as { since: number; until: number }).since,
      { message: 'until precisa ser maior que since', path: ['until'] },
    );

export const teamQuerySchema = withUntilAfterSince({
  accountKey: z.string().min(1).max(TEXT_MAX),
  since: z.coerce.number().int().nonnegative().optional(),
  until: z.coerce.number().int().nonnegative().optional(),
  gapCutoffMs: z.coerce.number().int().positive().max(GAP_CUTOFF_MAX_MS).optional(),
});

/**
 * Parametros na query, e nao no corpo: `DELETE` com body e mal suportado por
 * proxy reverso, e o deploy padrao daqui fica atras de um.
 */
export const deleteMemberQuerySchema = z.object({
  accountKey: z.string().min(1).max(TEXT_MAX),
  deviceId: z.string().min(1).max(TEXT_MAX),
});

/**
 * A conta e a credencial no header, mais o e-mail que ela declara.
 *
 * O e-mail e opcional e chega **na query** aqui, ao contrario do ingest: o
 * verify e `GET`. Sem ele o "Testar conexao" aprovaria uma conta que o portao do
 * rotulo recusa no envio seguinte — dizer "autorizada" e falhar depois
 * transformaria um erro de configuracao numa sincronia parada em silencio, que e
 * o defeito que esta rota existe para evitar.
 */
export const verifyQuerySchema = z.object({
  accountKey: z.string().min(1).max(TEXT_MAX),
  accountEmail: optionalAccountEmail,
});

/** Mesmo escopo do verify, mas no corpo: `POST /v1/claim` cria vinculo. */
export const claimBodySchema = z.object({
  accountKey: z.string().min(1).max(TEXT_MAX),
  accountEmail: optionalAccountEmail,
});

/** Recorte opcional da visao global. Mesma semantica de `/v1/team`. */
export const overviewQuerySchema = withUntilAfterSince({
  since: z.coerce.number().int().nonnegative().optional(),
  until: z.coerce.number().int().nonnegative().optional(),
  gapCutoffMs: z.coerce.number().int().positive().max(GAP_CUTOFF_MAX_MS).optional(),
});

/**
 * Teto de linhas por pagina de relatorio.
 *
 * O default cobre a leitura tipica em uma requisicao; o teto existe porque a
 * resposta cresce com sessoes x modelos, e um `limit` sem limite viraria a
 * varredura da tabela inteira a pedido de qualquer portador do token.
 */
export const DEFAULT_REPORT_LIMIT = 500;
const REPORT_LIMIT_MAX = 5000;

const reportWindow = {
  since: z.coerce.number().int().nonnegative().optional(),
  until: z.coerce.number().int().nonnegative().optional(),
  limit: z.coerce.number().int().positive().max(REPORT_LIMIT_MAX).optional(),
  // Opaco para quem chama: e o `base64url` que a resposta anterior devolveu.
  cursor: z.string().min(1).max(TEXT_MAX).optional(),
};

export const reportUsageQuerySchema = withUntilAfterSince(reportWindow);

export const reportActivityQuerySchema = withUntilAfterSince({
  ...reportWindow,
  gapCutoffMs: z.coerce.number().int().positive().max(GAP_CUTOFF_MAX_MS).optional(),
});

/**
 * Teto de contas por chave.
 *
 * O default `1` implementa "uma chave, um time" sem obrigar o admin a pensar
 * nisso; subir para 2 e o caminho da maquina logada em duas contas da empresa,
 * que usa a mesma chave para as duas.
 */
const maxAccounts = z.number().int().min(1).max(50);

export const createKeyBodySchema = z.object({
  label: z.string().trim().min(1).max(TEXT_MAX),
  maxAccounts: maxAccounts.default(1),
});

/**
 * `refine` em vez de campos opcionais soltos: um `PATCH` sem nenhum campo
 * passaria na validacao e responderia 200 sem ter mudado nada.
 */
export const updateKeyBodySchema = z
  .object({
    label: z.string().trim().min(1).max(TEXT_MAX).optional(),
    maxAccounts: maxAccounts.optional(),
  })
  .refine(
    (value) => value.label !== undefined || value.maxAccounts !== undefined,
    'informe label ou maxAccounts',
  );

/**
 * Detalhe de uma sessao.
 *
 * O `deviceId` e obrigatorio junto do `sessionId`: o escopo de uma leitura e
 * sempre `(conta, maquina)`, como no resto da API. Sem ele a rota responderia a
 * sessao de outra maquina da mesma conta a partir do id sozinho.
 */
/**
 * Janela da serie diaria, em dias.
 *
 * O teto existe porque a resposta cresce com dias x maquinas x modelos, e um
 * `days=100000` viraria uma varredura da tabela inteira a pedido de qualquer
 * portador de chave.
 */
export const trendQuerySchema = withUntilAfterSince({
  accountKey: z.string().min(1).max(TEXT_MAX),
  days: z.coerce.number().int().positive().max(365).optional(),
  // `days` continua aceito e continua sendo o que o desktop manda hoje
  // (`RemoteTeamDataSource.kt`). `since` explicito vence: quem pede periodo
  // fechado quer as bordas que pediu, nao uma contagem a partir de agora.
  since: z.coerce.number().int().nonnegative().optional(),
  until: z.coerce.number().int().nonnegative().optional(),
});

export const sessionQuerySchema = z.object({
  accountKey: z.string().min(1).max(TEXT_MAX),
  sessionId: z.string().min(1).max(TEXT_MAX),
  deviceId: z.string().min(1).max(TEXT_MAX),
});

import rateLimit from 'express-rate-limit';
import type { RequestHandler } from 'express';

/** Janela fixa de um minuto, em milissegundos. */
const WINDOW_MS = 60_000;

/**
 * Limite por IP em janela de 60 s, para cortar abuso antes do parser de corpo.
 *
 * A chave e o `req.ip` (padrao da lib), que so reflete o cliente real porque o
 * `trust proxy` ja foi configurado em `app.ts`. O corpo de erro segue o formato
 * dos demais: `{ error, code }`, sem vazar o contador.
 */
export function createRateLimit(perMinute: number): RequestHandler {
  return rateLimit({
    windowMs: WINDOW_MS,
    limit: perMinute,
    standardHeaders: 'draft-7',
    legacyHeaders: false,
    handler: (_req, res) => {
      res.status(429).json({
        error: 'Muitas requisicoes em pouco tempo. Tente de novo em instantes.',
        code: 'rate_limited',
      });
    },
  });
}

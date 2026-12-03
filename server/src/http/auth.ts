import { timingSafeEqual } from 'node:crypto';

export const TEAM_KEY_HEADER = 'x-team-key';

/**
 * Compara a credencial recebida com a esperada em tempo constante.
 *
 * `timingSafeEqual` exige buffers do mesmo tamanho e lanca se diferirem. Quando
 * o tamanho difere, a esperada e comparada com ela mesma so para gastar o mesmo
 * tempo, e a resposta e `false`: o tempo depende apenas do tamanho da chave
 * configurada, nunca do conteudo da recebida. Sem hash intermediario, porque o
 * SHA-256 de ambos os lados so existia para igualar o tamanho.
 *
 * Vale tanto para a chave legada de ambiente quanto para o token de admin — sao
 * segredos configurados, comparados diretamente. As chaves emitidas no banco nao
 * passam por aqui: elas sao localizadas por hash indexado.
 */
export function isValidTeamKey(received: string | undefined, expected: string): boolean {
  if (!received) {
    return false;
  }
  const receivedBytes = Buffer.from(received);
  const expectedBytes = Buffer.from(expected);
  if (receivedBytes.length !== expectedBytes.length) {
    timingSafeEqual(expectedBytes, expectedBytes);
    return false;
  }
  return timingSafeEqual(receivedBytes, expectedBytes);
}

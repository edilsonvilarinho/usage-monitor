/**
 * Forma minima: parte local, um `@` e um dominio, sem espaco. Um unico quantificador
 * por lado do `@` e ancora de inicio, entao o custo e linear no tamanho da entrada.
 */
const EMAIL_SHAPE = /^[^\s@]+@[^\s@]+$/;

/**
 * Exige um `.` no dominio que nao esteja na primeira nem na ultima posicao.
 * Mesma regra que o antigo `[^\s@]+\.[^\s@]+`, sem o backtracking entre os dois
 * lados do ponto, que era quadratico em dominios longos cheios de pontos.
 */
function hasSeparatingDot(normalized: string): boolean {
  const domain = normalized.slice(normalized.indexOf('@') + 1);
  return domain.slice(1, -1).includes('.');
}

/**
 * Normaliza o e-mail reportado pela conta sem transformar texto administrativo
 * arbitrario em identidade. O mesmo criterio atende o fallback de rotulo.
 */
export function normalizeAccountEmail(value: string | null | undefined): string | null {
  if (value == null) {
    return null;
  }

  const normalized = value.trim().toLowerCase();
  if (normalized === '' || !EMAIL_SHAPE.test(normalized) || !hasSeparatingDot(normalized)) {
    return null;
  }

  return normalized;
}

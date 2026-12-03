import { describe, expect, it } from 'vitest';
import { isValidTeamKey } from '../../src/http/auth.js';

describe('isValidTeamKey', () => {
  const EXPECTED = 'segredo-do-time-0123456789abcdef';

  it('aceita a credencial igual', () => {
    expect(isValidTeamKey(EXPECTED, EXPECTED)).toBe(true);
  });

  it('recusa credencial diferente de mesmo tamanho', () => {
    const sameLength = 'segredo-do-time-0123456789abcdeX';

    expect(sameLength.length).toBe(EXPECTED.length);
    expect(isValidTeamKey(sameLength, EXPECTED)).toBe(false);
  });

  it('recusa credencial de tamanho diferente, maior e menor', () => {
    expect(isValidTeamKey(EXPECTED + 'x', EXPECTED)).toBe(false);
    expect(isValidTeamKey(EXPECTED.slice(1), EXPECTED)).toBe(false);
  });

  it('recusa vazio e ausente', () => {
    expect(isValidTeamKey('', EXPECTED)).toBe(false);
    expect(isValidTeamKey(undefined, EXPECTED)).toBe(false);
  });

  /** Comparação por bytes UTF-8: 'ção' tem 6 bytes e 'cao' tem 3. */
  it('recusa multibyte que difere em bytes', () => {
    expect(isValidTeamKey('ção', 'cao')).toBe(false);
    expect(isValidTeamKey('ção', 'ção')).toBe(true);
  });
});

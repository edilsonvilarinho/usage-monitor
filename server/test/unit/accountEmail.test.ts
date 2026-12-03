import { describe, expect, it } from 'vitest';
import { normalizeAccountEmail } from '../../src/domain/accountEmail.js';

describe('normalizeAccountEmail', () => {
  /** Mesma semântica do regex anterior `/^[^\s@]+@[^\s@]+\.[^\s@]+$/`: estes casos não podem mudar. */
  it.each([
    ['a@b.c', 'a@b.c'],
    ['  Ana.Silva@Empresa.COM.br  ', 'ana.silva@empresa.com.br'],
    ['a@b..c', 'a@b..c'],
    ['a@.b.c', 'a@.b.c'],
    ['a@b.c.', 'a@b.c.'],
  ])('aceita %j como %j', (input, expected) => {
    expect(normalizeAccountEmail(input)).toBe(expected);
  });

  it.each([
    'a@b.',
    'a@.b',
    'a@bc',
    'a@',
    '@b.c',
    'a@b@c.d',
    'a b@c.d',
    'a@b c.d',
    'a@.',
    'a@..',
    'a@a.',
    '',
    '   ',
  ])('recusa %j', (input) => {
    expect(normalizeAccountEmail(input)).toBeNull();
  });

  it('recusa null e undefined', () => {
    expect(normalizeAccountEmail(null)).toBeNull();
    expect(normalizeAccountEmail(undefined)).toBeNull();
  });

  /**
   * Entradas adversárias para backtracking: o regex antigo, com `$` falhando depois
   * de muitos pontos, fazia O(n²) por causa de `[^\s@]+\.[^\s@]+`. Precisam terminar rápido.
   */
  it.each([
    ['sem ponto no domínio', 'a@' + 'a'.repeat(50000) + '@'],
    ['pontos seguidos no domínio', 'a@' + '.'.repeat(50000)],
    ['pontos seguidos e espaço no fim', 'a@' + 'a.'.repeat(25000) + ' x'],
  ])('termina em menos de 100 ms: %s', (_label, input) => {
    const started = performance.now();
    normalizeAccountEmail(input);
    const elapsed = performance.now() - started;

    expect(elapsed).toBeLessThan(100);
  });

  it('recusa domínio com pontos e espaço no meio, mesmo com entrada longa', () => {
    expect(normalizeAccountEmail('a@' + 'a.'.repeat(25000) + ' x')).toBeNull();
  });
});

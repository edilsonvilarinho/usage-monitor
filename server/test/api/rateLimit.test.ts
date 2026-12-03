import { afterEach, describe, expect, it } from 'vitest';
import request from 'supertest';
import { createHarness, type Harness } from '../support/harness.js';

describe('limite de requisicoes por IP', () => {
  let harness: Harness | undefined;

  afterEach(() => {
    harness?.cleanup();
    harness = undefined;
  });

  it('responde 429 com code rate_limited depois de estourar o limite da janela', async () => {
    harness = createHarness({ rateLimitPerMinute: 3 });

    for (let i = 0; i < 3; i++) {
      const allowed = await request(harness.app).get('/api/health');
      expect(allowed.status).not.toBe(429);
    }

    const response = await request(harness.app).get('/api/health');

    expect(response.status).toBe(429);
    expect(response.body).toEqual({
      error: 'Muitas requisicoes em pouco tempo. Tente de novo em instantes.',
      code: 'rate_limited',
    });
  });

  it('publica os cabecalhos draft-7 e nao publica os X-RateLimit-* legados', async () => {
    harness = createHarness({ rateLimitPerMinute: 3 });

    const response = await request(harness.app).get('/api/health');

    expect(response.headers['ratelimit-policy']).toBe('3;w=60');
    expect(response.headers['x-ratelimit-limit']).toBeUndefined();
  });

  it('com 0 nao limita, mesmo depois de muitas requisicoes', async () => {
    harness = createHarness({ rateLimitPerMinute: 0 });

    for (let i = 0; i < 10; i++) {
      const response = await request(harness.app).get('/api/health');
      expect(response.status).not.toBe(429);
    }
  });
});

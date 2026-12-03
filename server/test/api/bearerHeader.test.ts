import request from 'supertest';
import { afterEach, describe, expect, it } from 'vitest';
import { createHarness, TEST_REPORT_TOKEN, type Harness } from '../support/harness.js';

let harness: Harness | null = null;

afterEach(() => {
  harness?.cleanup();
  harness = null;
});

/**
 * `readBearerToken` é exercitado pela família de leitura global; `/metrics` é a
 * rota que aceita `Authorization: Bearer` e não exige conta.
 */
describe('leitura do Authorization: Bearer', () => {
  it('aceita espaços e tabulações entre Bearer e o token', async () => {
    harness = createHarness();

    const response = await request(harness.app)
      .get('/metrics')
      .set('authorization', `Bearer \t  ${TEST_REPORT_TOKEN}`);

    expect(response.status).toBe(200);
  });

  /** Nbsp é `\s` em JS mas não é espaço/tab do protocolo: o trim do valor o remove, então o token passa. */
  it('mantém aceito o token precedido de nbsp', async () => {
    harness = createHarness();

    const response = await request(harness.app)
      .get('/metrics')
      .set('authorization', `Bearer  ${TEST_REPORT_TOKEN}`);

    expect(response.status).toBe(200);
  });

  it('recusa Bearer sem token', async () => {
    harness = createHarness();

    const response = await request(harness.app).get('/metrics').set('authorization', 'Bearer    ');

    expect(response.status).toBe(401);
  });

  /** Header longo de espaços não pode levar o parser a tempo quadrático. O Node limita o header a ~16 KB. */
  it('responde rápido a header adversário de muitos espaços', async () => {
    harness = createHarness();
    const adversarial = 'Bearer ' + ' '.repeat(8000) + 'x';

    const started = performance.now();
    const response = await request(harness.app).get('/metrics').set('authorization', adversarial);
    const elapsed = performance.now() - started;

    expect(response.status).toBe(401);
    expect(elapsed).toBeLessThan(1000);
  });
});

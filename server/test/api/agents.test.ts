import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import Database from 'better-sqlite3';
import request from 'supertest';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { DATABASE_FILE_NAME, openDatabase } from '../../src/db/openDatabase.js';
import {
  ACCOUNT_A,
  TEST_TEAM_KEY,
  createHarness,
  makePayload,
  makeSession,
  makeTurn,
  type Harness,
} from '../support/harness.js';

const MINUTE = 60_000;
/** Relogio do harness por padrao: o servidor decide a janela de presenca por ele. */
const NOW = Date.UTC(2026, 7, 11, 12, 0, 0);

interface ActivityRow {
  deviceId: string;
  sessionId: string;
  activeMillis: number;
  activeAgents?: number;
}

describe('agentes ativos por sessao (#710)', () => {
  let harness: Harness;

  beforeEach(() => {
    harness = createHarness();
  });

  afterEach(() => {
    harness.cleanup();
  });

  function post(body: unknown) {
    return request(harness.app).post('/api/v1/ingest').set('x-team-key', TEST_TEAM_KEY).send(body);
  }

  async function activityOf(): Promise<ActivityRow[]> {
    const response = await request(harness.app)
      .get('/api/v1/team')
      .set('x-team-key', TEST_TEAM_KEY)
      .query({ accountKey: ACCOUNT_A });
    expect(response.status).toBe(200);
    return response.body.activity as ActivityRow[];
  }

  it('conta agentes distintos com turno nos ultimos 5 min', async () => {
    await post(
      makePayload({
        turns: [
          makeTurn({ messageId: 'a', ts: NOW - 1 * MINUTE, agentId: 'agent-1' }),
          makeTurn({ messageId: 'b', ts: NOW - 2 * MINUTE, agentId: 'agent-2' }),
          makeTurn({ messageId: 'c', ts: NOW - 3 * MINUTE, agentId: 'agent-1' }),
        ],
      }),
    );

    const row = (await activityOf()).find((item) => item.sessionId === 'session-1');

    expect(row?.activeAgents).toBe(2);
  });

  it('nao conta turno sem agentId', async () => {
    await post(
      makePayload({
        turns: [
          makeTurn({ messageId: 'a', ts: NOW - 2 * MINUTE }),
          makeTurn({ messageId: 'b', ts: NOW - 1 * MINUTE }),
        ],
      }),
    );

    const row = (await activityOf()).find((item) => item.sessionId === 'session-1');

    expect(row?.activeAgents).toBe(0);
  });

  it('nao conta agente cujo ultimo turno ficou fora dos 5 min', async () => {
    await post(
      makePayload({
        turns: [
          makeTurn({ messageId: 'a', ts: NOW - 1 * MINUTE, agentId: 'agent-1' }),
          makeTurn({ messageId: 'b', ts: NOW - 6 * MINUTE, agentId: 'agent-2' }),
          makeTurn({ messageId: 'c', ts: NOW - 7 * MINUTE, agentId: 'agent-2' }),
        ],
      }),
    );

    const row = (await activityOf()).find((item) => item.sessionId === 'session-1');

    expect(row?.activeAgents).toBe(1);
  });

  it('sessao com um turno de agente aparece com 0 ms e o agente contado', async () => {
    await post(
      makePayload({
        turns: [makeTurn({ messageId: 'unico', ts: NOW - 1 * MINUTE, agentId: 'agent-1' })],
      }),
    );

    const row = (await activityOf()).find((item) => item.sessionId === 'session-1');

    expect(row).toEqual({
      deviceId: 'device-1',
      sessionId: 'session-1',
      activeMillis: 0,
      activeAgents: 1,
    });
  });

  it('nao mistura agentes de sessoes diferentes', async () => {
    await post(
      makePayload({
        sessions: [makeSession({ sessionId: 'session-1' }), makeSession({ sessionId: 'session-2' })],
        turns: [
          makeTurn({ sessionId: 'session-1', messageId: 'a', ts: NOW - 1 * MINUTE, agentId: 'agent-1' }),
          makeTurn({ sessionId: 'session-2', messageId: 'b', ts: NOW - 1 * MINUTE, agentId: 'agent-2' }),
          makeTurn({ sessionId: 'session-2', messageId: 'c', ts: NOW - 2 * MINUTE, agentId: 'agent-3' }),
        ],
      }),
    );

    const activity = await activityOf();

    expect(activity.find((item) => item.sessionId === 'session-1')?.activeAgents).toBe(1);
    expect(activity.find((item) => item.sessionId === 'session-2')?.activeAgents).toBe(2);
  });

  it('grava o agentId do turno em agent_id', async () => {
    await post(makePayload({ turns: [makeTurn({ messageId: 'a', agentId: 'agent-1' })] }));

    const row = harness.db
      .prepare('SELECT agent_id AS agentId FROM team_turns WHERE message_id = ?')
      .get('a') as { agentId: string | null };

    expect(row.agentId).toBe('agent-1');
  });

  it('rejeita agentId vazio', async () => {
    const response = await post(makePayload({ turns: [makeTurn({ agentId: '' })] }));

    expect(response.status).toBe(400);
  });

  it('o relogio do servidor decide a janela, nao o ts do cliente', async () => {
    // O turno tem ts de agora. Com o relogio em NOW o agente esta ativo; 10 min depois, o relogio do servidor o tira da janela.
    await post(
      makePayload({
        turns: [makeTurn({ messageId: 'a', ts: NOW - 1 * MINUTE, agentId: 'agent-1' })],
      }),
    );

    const ativo = (await activityOf()).find((item) => item.sessionId === 'session-1');
    expect(ativo?.activeAgents).toBe(1);

    harness.setNow(NOW + 10 * MINUTE);

    const expirado = (await activityOf()).find((item) => item.sessionId === 'session-1');
    expect(expirado?.activeAgents ?? 0).toBe(0);
  });
});

describe('migracao de banco sem agent_id (#710)', () => {
  it('acrescenta agent_id em team_turns sem perder as linhas antigas', () => {
    const dataDir = mkdtempSync(join(tmpdir(), 'usage-monitor-agent-migration-'));
    try {
      const legacy = new Database(join(dataDir, DATABASE_FILE_NAME));
      legacy.exec(`
        CREATE TABLE team_turns (
          account_key           TEXT    NOT NULL,
          session_id            TEXT    NOT NULL,
          message_id            TEXT    NOT NULL,
          ts                    INTEGER NOT NULL,
          model                 TEXT,
          is_sidechain          INTEGER NOT NULL DEFAULT 0,
          input_tokens          INTEGER NOT NULL DEFAULT 0,
          output_tokens         INTEGER NOT NULL DEFAULT 0,
          cache_read_tokens     INTEGER NOT NULL DEFAULT 0,
          cache_write_5m_tokens INTEGER NOT NULL DEFAULT 0,
          cache_write_1h_tokens INTEGER NOT NULL DEFAULT 0,
          PRIMARY KEY (account_key, session_id, message_id)
        );
        INSERT INTO team_turns (account_key, session_id, message_id, ts, model)
          VALUES ('account-uuid-aaa', 'session-1', 'msg-antigo', 1000, 'claude-opus-4-20250514');
      `);
      legacy.close();

      const db = openDatabase(dataDir);
      try {
        const columns = db.prepare('PRAGMA table_info(team_turns)').all() as Array<{ name: string }>;
        expect(columns.map((column) => column.name)).toContain('agent_id');

        const row = db
          .prepare(
            'SELECT message_id AS messageId, model, agent_id AS agentId FROM team_turns',
          )
          .get();
        expect(row).toEqual({ messageId: 'msg-antigo', model: 'claude-opus-4-20250514', agentId: null });
      } finally {
        db.close();
      }

      // Reabrir o banco ja migrado nao pode falhar por coluna duplicada.
      openDatabase(dataDir).close();
    } finally {
      rmSync(dataDir, { recursive: true, force: true });
    }
  });
});

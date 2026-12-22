import { describe, expect, it, vi } from 'vitest';
import worker, { type Env } from '../src/index';
import { computeSnapshotRevision } from '../src/events-sync';

function createSyncEnv(token: string | null = 'super-secret-sync-token') {
  let row: { revision: string; updated_at: number; source_device: string; payload_json: string } | null = null;
  let writeCount = 0;

  const DB = {
    prepare(sql: string) {
      const bound: unknown[] = [];
      const stmt = {
        bind(...values: unknown[]) {
          bound.push(...values);
          return stmt;
        },
        async first() {
          if (sql.includes('SELECT revision, updated_at') && row) {
            return { ...row };
          }
          return null;
        },
        async run() {
          if (sql.includes('INSERT INTO synced_events')) {
            writeCount++;
            row = {
              revision: String(bound[1]),
              updated_at: Number(bound[2]),
              source_device: String(bound[3]),
              payload_json: String(bound[4])
            };
          }
          return {};
        }
      };
      return stmt;
    }
  };

  const env = {
    DB,
    EVENTS: { send: vi.fn(async () => {}) },
    EVENTS_SYNC_TOKEN: token ?? undefined,
    FIREBASE_PROJECT_ID: 'test-project',
    FITBIT_CLIENT_ID: '',
    FITBIT_CLIENT_SECRET: '',
    FITBIT_ALLOWED_ACCOUNT: '',
    FITBIT_VERIFY_CODE: '',
    FITBIT_SUBSCRIBER_ID: '',
    FITBIT_SUBSCRIPTION_ID: '',
    FCM_SERVICE_ACCOUNT: ''
  } as unknown as Env;

  return {
    env,
    getWriteCount: () => writeCount,
    getRow: () => row
  };
}

const samplePayload = {
  schemaVersion: 1,
  publishedAtMillis: 1_760_000_000_000,
  sourceDevice: 'Pixel 9 Pro',
  timeZoneId: 'America/New_York',
  calendarEvents: [
    {
      title: 'Deep Work',
      beginMillis: 1_760_000_000_000,
      endMillis: 1_760_003_600_000,
      allDay: false,
      color: 0xff2f9e95
    }
  ],
  plannedTasks: [
    {
      id: 'task-1',
      name: 'Gym',
      startMinute: 1020,
      durationMinutes: 75,
      color: 0xff63c5da
    }
  ],
  sleepLogs: [
    {
      dateOfSleep: '2026-12-22',
      minutesAsleep: 450,
      isMainSleep: true,
      timeInBed: 480,
      startTime: '2026-12-22T00:15:00.000',
      endTime: '2026-12-22T08:15:00.000'
    }
  ],
  bathyphaseHour: 4.75
};

describe('events snapshot sync', () => {
  it('fails closed when EVENTS_SYNC_TOKEN is not configured and rejects bad auth', async () => {
    const unconfigured = createSyncEnv(null);
    const res503 = await worker.fetch(new Request('https://relay/v1/events/snapshot'), unconfigured.env);
    expect(res503.status).toBe(503);

    const { env } = createSyncEnv();
    expect((await worker.fetch(new Request('https://relay/v1/events/snapshot'), env)).status).toBe(401);
    expect((await worker.fetch(new Request('https://relay/v1/events/snapshot', {
      headers: { Authorization: 'Bearer wrong-token' }
    }), env)).status).toBe(401);
  });

  it('returns 404 before first snapshot, stores on PUT, deduplicates identical PUTs, and serves 304 on matching ETag', async () => {
    const { env, getWriteCount } = createSyncEnv();
    const auth = { Authorization: 'Bearer super-secret-sync-token' };

    const missing = await worker.fetch(new Request('https://relay/v1/events/snapshot', { headers: auth }), env);
    expect(missing.status).toBe(404);

    const put1 = await worker.fetch(new Request('https://relay/v1/events/snapshot', {
      method: 'PUT',
      headers: { ...auth, 'Content-Type': 'application/json' },
      body: JSON.stringify(samplePayload)
    }), env);
    expect(put1.status).toBe(200);
    const put1Body = await put1.json<{ revision: string; updatedAtMillis: number; changed: boolean }>();
    expect(put1Body.changed).toBe(true);
    expect(put1.headers.get('ETag')).toBe(`"${put1Body.revision}"`);
    expect(getWriteCount()).toBe(1);

    // Identical content with newer publishedAtMillis must skip D1 write
    const put2 = await worker.fetch(new Request('https://relay/v1/events/snapshot', {
      method: 'PUT',
      headers: { ...auth, 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...samplePayload, publishedAtMillis: samplePayload.publishedAtMillis + 60_000 })
    }), env);
    expect(put2.status).toBe(200);
    const put2Body = await put2.json<{ revision: string; changed: boolean }>();
    expect(put2Body.changed).toBe(false);
    expect(put2Body.revision).toBe(put1Body.revision);
    expect(getWriteCount()).toBe(1);

    // Conditional GET with matching ETag returns 304
    const notMod = await worker.fetch(new Request('https://relay/v1/events/snapshot', {
      headers: { ...auth, 'If-None-Match': `"${put1Body.revision}"` }
    }), env);
    expect(notMod.status).toBe(304);
    expect(notMod.headers.get('ETag')).toBe(`"${put1Body.revision}"`);

    // Unconditional GET returns full snapshot
    const full = await worker.fetch(new Request('https://relay/v1/events/snapshot', { headers: auth }), env);
    expect(full.status).toBe(200);
    const snapshot = await full.json<typeof samplePayload & { revision: string; updatedAtMillis: number }>();
    expect(snapshot.sourceDevice).toBe('Pixel 9 Pro');
    expect(snapshot.calendarEvents).toEqual(samplePayload.calendarEvents);
    expect(snapshot.plannedTasks).toEqual(samplePayload.plannedTasks);
    expect(snapshot.revision).toBe(await computeSnapshotRevision(
      samplePayload.timeZoneId,
      samplePayload.calendarEvents,
      samplePayload.plannedTasks,
      samplePayload.sleepLogs,
      samplePayload.bathyphaseHour
    ));
    expect(snapshot.sleepLogs).toEqual(samplePayload.sleepLogs);
    expect(snapshot.bathyphaseHour).toBe(4.75);
  });

  it('rejects oversized bodies, bad schema versions, and invalid task bounds', async () => {
    const { env } = createSyncEnv();
    const auth = { Authorization: 'Bearer super-secret-sync-token', 'Content-Type': 'application/json' };

    const huge = await worker.fetch(new Request('https://relay/v1/events/snapshot', {
      method: 'PUT',
      headers: auth,
      body: JSON.stringify({ ...samplePayload, sourceDevice: 'x'.repeat(270_000) })
    }), env);
    expect(huge.status).toBe(413);

    const badVersion = await worker.fetch(new Request('https://relay/v1/events/snapshot', {
      method: 'PUT',
      headers: auth,
      body: JSON.stringify({ ...samplePayload, schemaVersion: 2 })
    }), env);
    expect(badVersion.status).toBe(400);

    const badTask = await worker.fetch(new Request('https://relay/v1/events/snapshot', {
      method: 'PUT',
      headers: auth,
      body: JSON.stringify({
        ...samplePayload,
        plannedTasks: [{ id: 't1', name: 'Bad', startMinute: 1500, durationMinutes: 30, color: 1 }]
      })
    }), env);
    expect(badTask.status).toBe(400);

    const badMethod = await worker.fetch(new Request('https://relay/v1/events/snapshot', {
      method: 'DELETE',
      headers: auth
    }), env);
    expect(badMethod.status).toBe(405);
  });
});

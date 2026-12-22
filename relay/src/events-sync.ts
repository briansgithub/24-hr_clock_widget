export interface EventsSyncEnv {
  DB: D1Database;
  EVENTS_SYNC_TOKEN?: string;
}

export interface SyncedCalendarEvent {
  title: string;
  beginMillis: number;
  endMillis: number;
  allDay: boolean;
  color: number;
}

export interface SyncedPlannedTask {
  id: string;
  name: string;
  startMinute: number;
  durationMinutes: number;
  color: number;
}

interface StoredPayload {
  schemaVersion: 1;
  publishedAtMillis: number;
  timeZoneId: string;
  calendarEvents: SyncedCalendarEvent[];
  plannedTasks: SyncedPlannedTask[];
  sleepLogs?: unknown[];
  bathyphaseHour?: number | null;
}

interface SyncedEventsRow {
  revision: string;
  updated_at: number;
  source_device: string;
  payload_json: string;
}

const STREAM_ID = 'primary';
const MAX_BODY_BYTES = 262_144;
const MAX_CALENDAR_EVENTS = 500;
const MAX_PLANNED_TASKS = 200;
const MAX_SLEEP_LOGS = 60;

class SyncHttpError extends Error {
  constructor(readonly status: number, readonly category: string) {
    super(category);
  }
}

function jsonReply(value: unknown, status = 200, extraHeaders: Record<string, string> = {}): Response {
  return Response.json(value, {
    status,
    headers: { 'Cache-Control': 'no-store', ...extraHeaders }
  });
}

async function sha256Bytes(text: string): Promise<Uint8Array> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
  return new Uint8Array(digest);
}

async function sha256Hex(text: string): Promise<string> {
  const bytes = await sha256Bytes(text);
  return Array.from(bytes, b => b.toString(16).padStart(2, '0')).join('');
}

export async function verifySyncToken(request: Request, expectedToken: string | undefined): Promise<void> {
  if (!expectedToken || !expectedToken.trim()) {
    throw new SyncHttpError(503, 'sync_not_configured');
  }
  const provided = request.headers.get('Authorization')?.match(/^Bearer (\S+)$/)?.[1];
  if (!provided || provided.length > 4096) {
    throw new SyncHttpError(401, 'authentication');
  }
  const [a, b] = await Promise.all([sha256Bytes(provided), sha256Bytes(expectedToken)]);
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i];
  }
  if (diff !== 0) {
    throw new SyncHttpError(401, 'authentication');
  }
}

function parseIfNoneMatch(header: string | null): string[] {
  if (!header) return [];
  return header
    .split(',')
    .map(part => part.trim())
    .map(part => (part.startsWith('W/') ? part.slice(2).trim() : part))
    .map(part => (part.startsWith('"') && part.endsWith('"') && part.length >= 2 ? part.slice(1, -1) : part))
    .filter(Boolean);
}

function validateCalendarEvents(raw: unknown): SyncedCalendarEvent[] {
  if (!Array.isArray(raw) || raw.length > MAX_CALENDAR_EVENTS) {
    throw new SyncHttpError(400, 'invalid_calendar_events');
  }
  return raw.map(item => {
    if (!item || typeof item !== 'object') throw new SyncHttpError(400, 'invalid_calendar_events');
    const obj = item as Record<string, unknown>;
    const title = typeof obj.title === 'string' ? obj.title : null;
    const beginMillis = typeof obj.beginMillis === 'number' && Number.isSafeInteger(obj.beginMillis) ? obj.beginMillis : null;
    const endMillis = typeof obj.endMillis === 'number' && Number.isSafeInteger(obj.endMillis) ? obj.endMillis : null;
    const allDay = obj.allDay === undefined ? false : typeof obj.allDay === 'boolean' ? obj.allDay : null;
    const color = obj.color === undefined ? 0 : typeof obj.color === 'number' && Number.isInteger(obj.color) ? obj.color : null;
    if (title === null || title.length > 500 || beginMillis === null || endMillis === null || endMillis < beginMillis || allDay === null || color === null) {
      throw new SyncHttpError(400, 'invalid_calendar_events');
    }
    return { title, beginMillis, endMillis, allDay, color };
  });
}

function validatePlannedTasks(raw: unknown): SyncedPlannedTask[] {
  if (!Array.isArray(raw) || raw.length > MAX_PLANNED_TASKS) {
    throw new SyncHttpError(400, 'invalid_planned_tasks');
  }
  return raw.map(item => {
    if (!item || typeof item !== 'object') throw new SyncHttpError(400, 'invalid_planned_tasks');
    const obj = item as Record<string, unknown>;
    const id = typeof obj.id === 'string' ? obj.id.trim() : '';
    const name = typeof obj.name === 'string' ? obj.name.trim() : '';
    const startMinute = typeof obj.startMinute === 'number' && Number.isInteger(obj.startMinute) ? obj.startMinute : -1;
    const durationMinutes = typeof obj.durationMinutes === 'number' && Number.isInteger(obj.durationMinutes) ? obj.durationMinutes : -1;
    const color = typeof obj.color === 'number' && Number.isInteger(obj.color) ? obj.color : null;
    if (!id || id.length > 128 || !name || name.length > 200 || startMinute < 0 || startMinute > 1439 || durationMinutes < 1 || durationMinutes > 1440 || color === null) {
      throw new SyncHttpError(400, 'invalid_planned_tasks');
    }
    return { id, name, startMinute, durationMinutes, color };
  });
}

function validateSleepLogs(raw: unknown): unknown[] {
  if (raw === undefined || raw === null) return [];
  if (!Array.isArray(raw) || raw.length > MAX_SLEEP_LOGS) {
    throw new SyncHttpError(400, 'invalid_sleep_logs');
  }
  for (const item of raw) {
    if (!item || typeof item !== 'object' || Array.isArray(item)) {
      throw new SyncHttpError(400, 'invalid_sleep_logs');
    }
    const obj = item as Record<string, unknown>;
    if (typeof obj.dateOfSleep !== 'string' || typeof obj.startTime !== 'string' || typeof obj.endTime !== 'string') {
      throw new SyncHttpError(400, 'invalid_sleep_logs');
    }
  }
  return raw;
}

function validateBathyphaseHour(raw: unknown): number | null {
  if (raw === undefined || raw === null) return null;
  if (typeof raw !== 'number' || !Number.isFinite(raw) || raw < 0 || raw >= 24) {
    throw new SyncHttpError(400, 'invalid_bathyphase');
  }
  return raw;
}

export async function computeSnapshotRevision(
  timeZoneId: string,
  calendarEvents: SyncedCalendarEvent[],
  plannedTasks: SyncedPlannedTask[],
  sleepLogs: unknown[] = [],
  bathyphaseHour: number | null = null
): Promise<string> {
  const canonical = JSON.stringify({
    schemaVersion: 1,
    timeZoneId,
    calendarEvents,
    plannedTasks,
    sleepLogs,
    bathyphaseHour
  });
  return sha256Hex(canonical);
}

async function handlePutSnapshot(request: Request, env: EventsSyncEnv): Promise<Response> {
  const contentLength = Number(request.headers.get('Content-Length') || 0);
  if (contentLength > MAX_BODY_BYTES) {
    throw new SyncHttpError(413, 'too_large');
  }
  const rawBytes = await request.arrayBuffer();
  if (rawBytes.byteLength > MAX_BODY_BYTES) {
    throw new SyncHttpError(413, 'too_large');
  }

  let body: Record<string, unknown>;
  try {
    const parsed = JSON.parse(new TextDecoder().decode(rawBytes));
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      throw new Error('not_object');
    }
    body = parsed as Record<string, unknown>;
  } catch {
    throw new SyncHttpError(400, 'invalid_json');
  }

  if (body.schemaVersion !== 1) {
    throw new SyncHttpError(400, 'unsupported_schema_version');
  }
  const timeZoneId = typeof body.timeZoneId === 'string' ? body.timeZoneId.trim() : '';
  if (!timeZoneId || timeZoneId.length > 100) {
    throw new SyncHttpError(400, 'invalid_timezone');
  }
  const sourceDeviceRaw = typeof body.sourceDevice === 'string' ? body.sourceDevice.trim() : 'unknown';
  if (sourceDeviceRaw.length > 128) {
    throw new SyncHttpError(400, 'invalid_source_device');
  }
  const sourceDevice = sourceDeviceRaw || 'unknown';
  const calendarEvents = validateCalendarEvents(body.calendarEvents ?? []);
  const plannedTasks = validatePlannedTasks(body.plannedTasks ?? []);
  const sleepLogs = validateSleepLogs(body.sleepLogs);
  const bathyphaseHour = validateBathyphaseHour(body.bathyphaseHour);
  const now = Date.now();
  const publishedAtMillis = typeof body.publishedAtMillis === 'number' && Number.isSafeInteger(body.publishedAtMillis) && body.publishedAtMillis > 0
    ? body.publishedAtMillis
    : now;

  const revision = await computeSnapshotRevision(timeZoneId, calendarEvents, plannedTasks, sleepLogs, bathyphaseHour);
  const existing = await env.DB
    .prepare('SELECT revision, updated_at FROM synced_events WHERE stream_id = ?')
    .bind(STREAM_ID)
    .first<{ revision: string; updated_at: number }>();

  if (existing && existing.revision === revision) {
    return jsonReply(
      { revision, updatedAtMillis: existing.updated_at, changed: false },
      200,
      { ETag: `"${revision}"` }
    );
  }

  const stored: StoredPayload = {
    schemaVersion: 1,
    publishedAtMillis,
    timeZoneId,
    calendarEvents,
    plannedTasks,
    sleepLogs,
    bathyphaseHour
  };

  await env.DB
    .prepare(
      `INSERT INTO synced_events(stream_id, revision, updated_at, source_device, payload_json)
       VALUES(?, ?, ?, ?, ?)
       ON CONFLICT(stream_id) DO UPDATE SET
         revision = excluded.revision,
         updated_at = excluded.updated_at,
         source_device = excluded.source_device,
         payload_json = excluded.payload_json`
    )
    .bind(STREAM_ID, revision, now, sourceDevice, JSON.stringify(stored))
    .run();

  return jsonReply(
    { revision, updatedAtMillis: now, changed: true },
    200,
    { ETag: `"${revision}"` }
  );
}

async function handleGetSnapshot(request: Request, env: EventsSyncEnv): Promise<Response> {
  const row = await env.DB
    .prepare('SELECT revision, updated_at, source_device, payload_json FROM synced_events WHERE stream_id = ?')
    .bind(STREAM_ID)
    .first<SyncedEventsRow>();

  if (!row) {
    return jsonReply({ error: 'no_snapshot' }, 404);
  }

  const requestedEtags = parseIfNoneMatch(request.headers.get('If-None-Match'));
  if (requestedEtags.includes(row.revision) || requestedEtags.includes('*')) {
    return new Response(null, {
      status: 304,
      headers: { ETag: `"${row.revision}"`, 'Cache-Control': 'no-store' }
    });
  }

  let payload: StoredPayload;
  try {
    payload = JSON.parse(row.payload_json) as StoredPayload;
  } catch {
    throw new SyncHttpError(500, 'corrupt_snapshot');
  }

  return jsonReply(
    {
      schemaVersion: payload.schemaVersion ?? 1,
      revision: row.revision,
      publishedAtMillis: payload.publishedAtMillis ?? row.updated_at,
      updatedAtMillis: row.updated_at,
      sourceDevice: row.source_device,
      timeZoneId: payload.timeZoneId,
      calendarEvents: payload.calendarEvents ?? [],
      plannedTasks: payload.plannedTasks ?? [],
      sleepLogs: payload.sleepLogs ?? [],
      bathyphaseHour: payload.bathyphaseHour ?? null
    },
    200,
    { ETag: `"${row.revision}"` }
  );
}

export async function handleEventsSync(request: Request, env: EventsSyncEnv): Promise<Response> {
  try {
    await verifySyncToken(request, env.EVENTS_SYNC_TOKEN);
    if (request.method === 'PUT') return await handlePutSnapshot(request, env);
    if (request.method === 'GET') return await handleGetSnapshot(request, env);
    return jsonReply({ error: 'method' }, 405);
  } catch (error) {
    if (error instanceof SyncHttpError) {
      return jsonReply({ error: error.category }, error.status);
    }
    return jsonReply({ error: 'unavailable' }, 503);
  }
}

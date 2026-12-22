CREATE TABLE synced_events (
  stream_id TEXT PRIMARY KEY,
  revision TEXT NOT NULL,
  updated_at INTEGER NOT NULL,
  source_device TEXT NOT NULL,
  payload_json TEXT NOT NULL
);

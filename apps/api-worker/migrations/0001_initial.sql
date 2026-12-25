-- BillSafe Cloudflare D1 Schema (v2 synced vault + email ingest + reminders)
-- Auth stays in Firebase Auth; `uid` is the verified Firebase Auth `sub` claim.

CREATE TABLE IF NOT EXISTS users (
  uid TEXT PRIMARY KEY,
  schema_version INTEGER NOT NULL DEFAULT 2,
  email TEXT NOT NULL DEFAULT '',
  name TEXT NOT NULL DEFAULT '',
  phone TEXT NOT NULL DEFAULT '',
  inbound_email_token TEXT NOT NULL UNIQUE,
  last_verification_code TEXT,
  last_verification_at TEXT,
  plan_tier TEXT NOT NULL DEFAULT 'free',
  email_reminders INTEGER NOT NULL DEFAULT 1,
  push_reminders INTEGER NOT NULL DEFAULT 0,
  local_push_reminders INTEGER NOT NULL DEFAULT 1,
  default_remind_days_json TEXT NOT NULL DEFAULT '[30,7,1]',
  timezone TEXT NOT NULL DEFAULT 'Asia/Kolkata',
  usage_profile_json TEXT NOT NULL DEFAULT '{}',
  updated_at_ms INTEGER NOT NULL DEFAULT 0,
  version INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS vault_records (
  uid TEXT NOT NULL,
  collection TEXT NOT NULL CHECK (collection IN ('assets', 'attachments', 'lifecycles', 'claims', 'analyzed_products')),
  id TEXT NOT NULL,
  schema_version INTEGER NOT NULL DEFAULT 2,
  updated_at_ms INTEGER NOT NULL DEFAULT 0,
  deleted_at_ms INTEGER,
  version INTEGER NOT NULL DEFAULT 1,
  payload_json TEXT NOT NULL,
  PRIMARY KEY (uid, collection, id)
);

CREATE INDEX IF NOT EXISTS idx_vault_records_uid_col
  ON vault_records (uid, collection);

CREATE INDEX IF NOT EXISTS idx_vault_records_lifecycles_active
  ON vault_records (collection, deleted_at_ms);

CREATE TABLE IF NOT EXISTS inbound_tokens (
  token TEXT PRIMARY KEY,
  uid TEXT NOT NULL,
  created_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_inbound_tokens_uid
  ON inbound_tokens (uid);

CREATE TABLE IF NOT EXISTS ingest_events (
  event_id TEXT PRIMARY KEY,
  uid TEXT,
  event_type TEXT NOT NULL,
  status TEXT NOT NULL,
  created_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS feedback (
  id TEXT PRIMARY KEY,
  uid TEXT NOT NULL,
  category TEXT NOT NULL CHECK (category IN ('bug', 'idea', 'data_fix')),
  page_path TEXT NOT NULL,
  message TEXT NOT NULL,
  created_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_feedback_uid
  ON feedback (uid);

CREATE TABLE IF NOT EXISTS reminder_dispatches (
  dedupe_key TEXT PRIMARY KEY,
  uid TEXT NOT NULL,
  channel TEXT NOT NULL,
  sent_at_ms INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_reminder_dispatches_uid
  ON reminder_dispatches (uid);

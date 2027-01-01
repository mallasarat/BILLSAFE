-- Additive roadmap migration (ready to apply after 0005_protect_plan_tier.sql).
-- Supports multi-component warranties, claim event history, claim attachments, and service records.
-- All tables enforce owner-only Row Level Security tied to auth.uid().

CREATE TABLE IF NOT EXISTS public.warranty_coverages (
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  id text NOT NULL,
  asset_id text NOT NULL,
  component_name text NOT NULL,
  coverage_kind text NOT NULL DEFAULT 'standard',
  start_date text,
  end_date text,
  source_document text,
  exclusions text,
  verified boolean NOT NULL DEFAULT false,
  updated_at_ms bigint NOT NULL DEFAULT 0,
  deleted_at_ms bigint,
  version integer NOT NULL DEFAULT 1,
  PRIMARY KEY (user_id, id)
);

CREATE TABLE IF NOT EXISTS public.claim_events (
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  id text NOT NULL,
  claim_id text NOT NULL,
  event_date text NOT NULL,
  event_type text NOT NULL DEFAULT 'note',
  summary text NOT NULL,
  ticket_id text,
  updated_at_ms bigint NOT NULL DEFAULT 0,
  deleted_at_ms bigint,
  version integer NOT NULL DEFAULT 1,
  PRIMARY KEY (user_id, id)
);

CREATE TABLE IF NOT EXISTS public.claim_attachments (
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  id text NOT NULL,
  claim_id text NOT NULL,
  attachment_id text NOT NULL,
  label text,
  updated_at_ms bigint NOT NULL DEFAULT 0,
  deleted_at_ms bigint,
  version integer NOT NULL DEFAULT 1,
  PRIMARY KEY (user_id, id)
);

CREATE TABLE IF NOT EXISTS public.service_records (
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  id text NOT NULL,
  asset_id text NOT NULL,
  service_date text NOT NULL,
  provider_name text,
  cost_paise bigint NOT NULL DEFAULT 0,
  summary text NOT NULL,
  next_service_date text,
  updated_at_ms bigint NOT NULL DEFAULT 0,
  deleted_at_ms bigint,
  version integer NOT NULL DEFAULT 1,
  PRIMARY KEY (user_id, id)
);

ALTER TABLE public.warranty_coverages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.claim_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.claim_attachments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.service_records ENABLE ROW LEVEL SECURITY;

DO $$
DECLARE
  tbl text;
BEGIN
  FOREACH tbl IN ARRAY ARRAY['warranty_coverages', 'claim_events', 'claim_attachments', 'service_records']
  LOOP
    EXECUTE format('DROP POLICY IF EXISTS %I_owner_all ON public.%I', tbl, tbl);
    EXECUTE format(
      'CREATE POLICY %I_owner_all ON public.%I FOR ALL TO authenticated USING (auth.uid() = user_id) WITH CHECK (auth.uid() = user_id)',
      tbl,
      tbl
    );
  END LOOP;
END $$;

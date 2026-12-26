-- BillSafe Supabase-Only Schema (Auth: auth.users / auth.uid(), Postgres, Storage)
-- Replaces Firebase Auth/Firestore completely.
-- Every table and storage bucket enforces Row Level Security using (select auth.uid()).

-- 1. Profiles (1:1 with auth.users; ON DELETE CASCADE ensures full wipe on account deletion)
create table if not exists public.profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  schema_version integer not null default 2,
  email text not null default '',
  name text not null default '',
  phone text not null default '',
  inbound_email_token text not null unique,
  last_verification_code text,
  last_verification_at text,
  plan_tier text not null default 'free',
  email_reminders boolean not null default true,
  push_reminders boolean not null default false,
  local_push_reminders boolean not null default true,
  default_remind_days integer[] not null default array[30, 7, 1],
  timezone text not null default 'Asia/Kolkata',
  usage_profile jsonb not null default '{}'::jsonb,
  updated_at_ms bigint not null default 0,
  version bigint not null default 1 check (version >= 1)
);

alter table public.profiles enable row level security;

create policy "profiles_select_own" on public.profiles
  for select to authenticated using (user_id = (select auth.uid()));
create policy "profiles_insert_own" on public.profiles
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy "profiles_update_own" on public.profiles
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));
create policy "profiles_delete_own" on public.profiles
  for delete to authenticated using (user_id = (select auth.uid()));

-- 2. Assets
create table if not exists public.assets (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  schema_version integer not null default 2,
  updated_at_ms bigint not null default 0,
  deleted_at_ms bigint,
  version bigint not null default 1 check (version >= 1),
  name text not null default '',
  brand text,
  category text not null default 'other',
  seller_name text,
  invoice_number text,
  duplicate_key text,
  gstin text,
  gstin_valid boolean not null default false,
  purchase_date text,
  amount_paise bigint not null default 0,
  warranty_months integer not null default 12,
  warranty_expires_on text,
  expected_lifespan_months integer not null default 60,
  serial_number text,
  ingest_source text not null default 'upload',
  notes text,
  created_at_iso text not null default '',
  last_lifecycle_alert_percent integer not null default 0,
  primary key (user_id, id)
);

create index if not exists idx_assets_user_id on public.assets (user_id);
alter table public.assets enable row level security;

create policy "assets_select_own" on public.assets
  for select to authenticated using (user_id = (select auth.uid()));
create policy "assets_insert_own" on public.assets
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy "assets_update_own" on public.assets
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));
create policy "assets_delete_own" on public.assets
  for delete to authenticated using (user_id = (select auth.uid()));

-- 3. Attachments metadata (actual files stored privately in Storage bucket `billsafe-vault`)
create table if not exists public.attachments (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  schema_version integer not null default 2,
  updated_at_ms bigint not null default 0,
  deleted_at_ms bigint,
  version bigint not null default 1 check (version >= 1),
  asset_id text not null,
  file_name text not null,
  mime_type text not null,
  size_bytes bigint not null default 0 check (size_bytes >= 0),
  storage_path text,
  kind text not null default 'invoice',
  created_at_iso text not null default '',
  primary key (user_id, id)
);

create index if not exists idx_attachments_user_id on public.attachments (user_id);
alter table public.attachments enable row level security;

create policy "attachments_select_own" on public.attachments
  for select to authenticated using (user_id = (select auth.uid()));
create policy "attachments_insert_own" on public.attachments
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy "attachments_update_own" on public.attachments
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));
create policy "attachments_delete_own" on public.attachments
  for delete to authenticated using (user_id = (select auth.uid()));

-- 4. Lifecycles (warranty expiry, Day-300 cutoffs, maintenance, consumables, insurance)
create table if not exists public.lifecycles (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  schema_version integer not null default 2,
  updated_at_ms bigint not null default 0,
  deleted_at_ms bigint,
  version bigint not null default 1 check (version >= 1),
  asset_id text,
  kind text not null default 'maintenance',
  title text not null,
  due_date text not null default '',
  repeat_interval_days integer,
  last_completed_at_iso text,
  remind_days integer[] not null default array[30, 7, 1],
  done_at_iso text,
  last_notified_date text,
  primary key (user_id, id)
);

create index if not exists idx_lifecycles_user_id on public.lifecycles (user_id);
alter table public.lifecycles enable row level security;

create policy "lifecycles_select_own" on public.lifecycles
  for select to authenticated using (user_id = (select auth.uid()));
create policy "lifecycles_insert_own" on public.lifecycles
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy "lifecycles_update_own" on public.lifecycles
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));
create policy "lifecycles_delete_own" on public.lifecycles
  for delete to authenticated using (user_id = (select auth.uid()));

-- 5. Claims
create table if not exists public.claims (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  schema_version integer not null default 2,
  updated_at_ms bigint not null default 0,
  deleted_at_ms bigint,
  version bigint not null default 1 check (version >= 1),
  asset_id text not null,
  stage text not null default 'seller',
  tier text not null default 'free',
  defect_summary text not null default '',
  prior_ticket_id text,
  requested_remedy text not null default 'repair',
  timeline jsonb not null default '[]'::jsonb,
  created_at_iso text not null default '',
  primary key (user_id, id)
);

create index if not exists idx_claims_user_id on public.claims (user_id);
alter table public.claims enable row level security;

create policy "claims_select_own" on public.claims
  for select to authenticated using (user_id = (select auth.uid()));
create policy "claims_insert_own" on public.claims
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy "claims_update_own" on public.claims
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));
create policy "claims_delete_own" on public.claims
  for delete to authenticated using (user_id = (select auth.uid()));

-- 6. Analyzed products (Android product analyzer sync)
create table if not exists public.analyzed_products (
  user_id uuid not null references auth.users(id) on delete cascade,
  id text not null,
  schema_version integer not null default 2,
  updated_at_ms bigint not null default 0,
  deleted_at_ms bigint,
  version bigint not null default 1 check (version >= 1),
  product_name text not null default '',
  category_label text not null default 'Other',
  brand text,
  age_months integer not null default 0,
  estimated_total_months integer not null default 12,
  estimated_remaining_days bigint not null default 0,
  life_used_percent integer not null default 0,
  confidence_note text not null default '',
  answers jsonb not null default '[]'::jsonb,
  daily_plan jsonb not null default '[]'::jsonb,
  powered_by_ai boolean not null default false,
  last_analyzed_iso text not null default '',
  last_lifecycle_alert_percent integer not null default 0,
  last_daily_nudge_date text,
  last_check_in_date text,
  primary key (user_id, id)
);

create index if not exists idx_analyzed_products_user_id on public.analyzed_products (user_id);
alter table public.analyzed_products enable row level security;

create policy "analyzed_products_select_own" on public.analyzed_products
  for select to authenticated using (user_id = (select auth.uid()));
create policy "analyzed_products_insert_own" on public.analyzed_products
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy "analyzed_products_update_own" on public.analyzed_products
  for update to authenticated
  using (user_id = (select auth.uid()))
  with check (user_id = (select auth.uid()));
create policy "analyzed_products_delete_own" on public.analyzed_products
  for delete to authenticated using (user_id = (select auth.uid()));

-- 7. Feedback (users can submit their own; cannot read others' feedback)
create table if not exists public.feedback (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  category text not null check (category in ('bug', 'idea', 'data_fix')),
  page_path text not null check (char_length(page_path) between 1 and 200),
  message text not null check (char_length(message) between 3 and 2000),
  created_at timestamptz not null default now()
);

alter table public.feedback enable row level security;

create policy "feedback_insert_own" on public.feedback
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy "feedback_select_own" on public.feedback
  for select to authenticated using (user_id = (select auth.uid()));

-- 8. Storage quota table (native auth.users UUID, read-only for clients, maintained by trigger)
create table if not exists public.storage_quotas (
  user_id uuid primary key references auth.users(id) on delete cascade,
  storage_bytes_used bigint not null default 0 check (storage_bytes_used >= 0),
  storage_bytes_limit bigint not null default 52428800, -- 50 MiB/user on Free tier
  file_count integer not null default 0 check (file_count >= 0),
  file_limit integer not null default 200,
  updated_at timestamptz not null default now()
);

alter table public.storage_quotas enable row level security;

create policy "storage_quotas_select_own" on public.storage_quotas
  for select to authenticated using (user_id = (select auth.uid()));

revoke insert, update, delete on public.storage_quotas from anon, authenticated;
grant select on public.storage_quotas to authenticated;

-- 9. Switch storage.objects RLS policies from Firebase sub claim to native auth.uid()
drop policy if exists "billsafe_objects_select_own" on storage.objects;
drop policy if exists "billsafe_objects_insert_own" on storage.objects;
drop policy if exists "billsafe_objects_update_own" on storage.objects;
drop policy if exists "billsafe_objects_delete_own" on storage.objects;

create policy "billsafe_objects_select_own" on storage.objects
  for select to authenticated
  using (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.uid())::text
  );

create policy "billsafe_objects_insert_own" on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.uid())::text
  );

create policy "billsafe_objects_update_own" on storage.objects
  for update to authenticated
  using (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.uid())::text
  )
  with check (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.uid())::text
  );

create policy "billsafe_objects_delete_own" on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.uid())::text
  );

-- 10. Server-side Storage Quota Trigger (enforces 10 MiB/file, 200 files, 50 MiB/user in Postgres!)
create or replace function public.enforce_billsafe_storage_quota()
returns trigger
language plpgsql
security definer
set search_path = public, storage
as $$
declare
  v_owner_text text;
  v_owner_uid uuid;
  v_incoming_bytes bigint := 0;
  v_used_bytes bigint := 0;
  v_file_count integer := 0;
  v_max_file_bytes constant bigint := 10485760; -- 10 MiB
  v_max_total_bytes constant bigint := 52428800; -- 50 MiB
  v_max_files constant integer := 200;
begin
  if new.bucket_id <> 'billsafe-vault' then
    return new;
  end if;

  v_owner_text := (storage.foldername(new.name))[1];
  if v_owner_text is null then
    raise exception 'Invalid BillSafe storage path (missing user folder).' using errcode = '42501';
  end if;

  begin
    v_owner_uid := v_owner_text::uuid;
  exception when invalid_text_representation then
    raise exception 'Invalid BillSafe storage owner folder.' using errcode = '42501';
  end;

  v_incoming_bytes := coalesce((new.metadata->>'size')::bigint, 0);
  if v_incoming_bytes > v_max_file_bytes then
    raise exception 'File exceeds 10 MB per-file storage limit.' using errcode = '22023';
  end if;

  select
    coalesce(sum(coalesce((o.metadata->>'size')::bigint, 0)), 0),
    count(*)::integer
  into v_used_bytes, v_file_count
  from storage.objects o
  where o.bucket_id = 'billsafe-vault'
    and (storage.foldername(o.name))[1] = v_owner_text
    and o.id <> new.id;

  if v_file_count >= v_max_files then
    raise exception 'Account file quota exceeded (maximum 200 files).' using errcode = 'P0001';
  end if;

  if v_used_bytes + v_incoming_bytes > v_max_total_bytes then
    raise exception 'Account storage quota exceeded (maximum 50 MB).' using errcode = 'P0001';
  end if;

  return new;
end;
$$;

drop trigger if exists trg_enforce_billsafe_storage_quota on storage.objects;
create trigger trg_enforce_billsafe_storage_quota
  before insert or update on storage.objects
  for each row
  execute function public.enforce_billsafe_storage_quota();

create or replace function public.sync_billsafe_storage_quota()
returns trigger
language plpgsql
security definer
set search_path = public, storage
as $$
declare
  v_owner_text text;
  v_owner_uid uuid;
  v_used_bytes bigint := 0;
  v_file_count integer := 0;
begin
  if (tg_op = 'DELETE') then
    if old.bucket_id <> 'billsafe-vault' then return old; end if;
    v_owner_text := (storage.foldername(old.name))[1];
  else
    if new.bucket_id <> 'billsafe-vault' then return new; end if;
    v_owner_text := (storage.foldername(new.name))[1];
  end if;

  if v_owner_text is null then
    return coalesce(new, old);
  end if;

  begin
    v_owner_uid := v_owner_text::uuid;
  exception when invalid_text_representation then
    return coalesce(new, old);
  end;

  select
    coalesce(sum(coalesce((o.metadata->>'size')::bigint, 0)), 0),
    count(*)::integer
  into v_used_bytes, v_file_count
  from storage.objects o
  where o.bucket_id = 'billsafe-vault'
    and (storage.foldername(o.name))[1] = v_owner_text;

  insert into public.storage_quotas (user_id, storage_bytes_used, file_count, updated_at)
  values (v_owner_uid, v_used_bytes, v_file_count, now())
  on conflict (user_id) do update set
    storage_bytes_used = excluded.storage_bytes_used,
    file_count = excluded.file_count,
    updated_at = now();

  return coalesce(new, old);
end;
$$;

drop trigger if exists trg_sync_billsafe_storage_quota on storage.objects;
create trigger trg_sync_billsafe_storage_quota
  after insert or update or delete on storage.objects
  for each row
  execute function public.sync_billsafe_storage_quota();

-- 11. Auto-create profile row on Supabase Auth signup (keeps unique CSPRNG inbound token)
create or replace function public.handle_new_billsafe_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.profiles (user_id, email, inbound_email_token, updated_at_ms, version)
  values (
    new.id,
    coalesce(new.email, ''),
    'bs-' || replace(gen_random_uuid()::text, '-', ''),
    (extract(epoch from now()) * 1000)::bigint,
    1
  )
  on conflict (user_id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created_billsafe on auth.users;
create trigger on_auth_user_created_billsafe
  after insert on auth.users
  for each row
  execute function public.handle_new_billsafe_user();

-- Lock down SECURITY DEFINER trigger functions from direct RPC execution
revoke execute on function public.enforce_billsafe_storage_quota() from public, anon, authenticated;
revoke execute on function public.sync_billsafe_storage_quota() from public, anon, authenticated;
revoke execute on function public.handle_new_billsafe_user() from public, anon, authenticated;

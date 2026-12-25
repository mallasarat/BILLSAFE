-- Applied live on Supabase project bnroxjfcwuboazwmavui (ap-south-1)
-- Uses Firebase Third-Party Auth: UIDs are TEXT and matched via (select auth.jwt()->>'sub'), NOT auth.uid().

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'billsafe-vault',
  'billsafe-vault',
  false,
  10485760,
  array['application/pdf', 'image/webp', 'image/jpeg', 'image/png']
)
on conflict (id) do nothing;

create policy "billsafe_objects_select_own"
  on storage.objects
  for select
  to authenticated
  using (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.jwt()->>'sub')
  );

create policy "billsafe_objects_insert_own"
  on storage.objects
  for insert
  to authenticated
  with check (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.jwt()->>'sub')
  );

create policy "billsafe_objects_update_own"
  on storage.objects
  for update
  to authenticated
  using (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.jwt()->>'sub')
  )
  with check (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.jwt()->>'sub')
  );

create policy "billsafe_objects_delete_own"
  on storage.objects
  for delete
  to authenticated
  using (
    bucket_id = 'billsafe-vault'
    and (storage.foldername(name))[1] = (select auth.jwt()->>'sub')
  );

create table if not exists public.user_storage_quotas (
  firebase_uid text primary key,
  storage_bytes_used bigint not null default 0 check (storage_bytes_used >= 0),
  storage_bytes_limit bigint not null default 52428800,
  file_count integer not null default 0 check (file_count >= 0),
  file_limit integer not null default 200,
  updated_at timestamptz not null default now()
);

alter table public.user_storage_quotas enable row level security;

create policy "billsafe_quota_select_own"
  on public.user_storage_quotas
  for select
  to authenticated
  using (firebase_uid = (select auth.jwt()->>'sub'));

grant select on public.user_storage_quotas to authenticated;

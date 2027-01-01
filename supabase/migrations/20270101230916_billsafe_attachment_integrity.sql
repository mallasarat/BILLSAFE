set local lock_timeout = '5s';

alter table public.attachments
  add column digest_sha256 text,
  add column is_original boolean,
  add constraint attachments_digest_sha256_format check (
    digest_sha256 is null or (
      char_length(digest_sha256) = 64 and digest_sha256 ~ '^[0-9a-f]{64}$'
    )
  );

comment on column public.attachments.digest_sha256 is 'SHA-256 of the saved receipt bytes when captured by the client.';
comment on column public.attachments.is_original is 'Whether the client preserved the original file bytes. NULL means unknown.';

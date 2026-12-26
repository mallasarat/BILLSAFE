-- BillSafe Faulty Product Analyzer — Server-side usage limits & cost circuit breaker.
-- Zero PII, zero chat content, zero prompts stored. Only hashed device IDs and numeric counters.

-- 1. Per-device daily usage table (service_role only — clients cannot read or tamper)
create table if not exists public.analyzer_usage (
  usage_date date not null default (now() at time zone 'utc')::date,
  device_hash text not null check (char_length(device_hash) = 64),
  user_id uuid references auth.users(id) on delete set null,
  analyses_count integer not null default 0 check (analyses_count >= 0),
  chat_turns_count integer not null default 0 check (chat_turns_count >= 0),
  search_queries_count integer not null default 0 check (search_queries_count >= 0),
  est_cost_micros bigint not null default 0 check (est_cost_micros >= 0),
  updated_at timestamptz not null default now(),
  primary key (usage_date, device_hash)
);

alter table public.analyzer_usage enable row level security;
revoke all on table public.analyzer_usage from public, anon, authenticated;
grant select, insert, update, delete on table public.analyzer_usage to service_role;

create index if not exists idx_analyzer_usage_user_id on public.analyzer_usage (user_id);

-- 2. Global daily circuit-breaker totals (service_role only)
create table if not exists public.analyzer_daily_totals (
  usage_date date primary key default (now() at time zone 'utc')::date,
  analyses_count integer not null default 0 check (analyses_count >= 0),
  chat_turns_count integer not null default 0 check (chat_turns_count >= 0),
  search_queries_count integer not null default 0 check (search_queries_count >= 0),
  est_cost_micros bigint not null default 0 check (est_cost_micros >= 0),
  updated_at timestamptz not null default now()
);

alter table public.analyzer_daily_totals enable row level security;
revoke all on table public.analyzer_daily_totals from public, anon, authenticated;
grant select, insert, update, delete on table public.analyzer_daily_totals to service_role;

-- 3. Atomic quota reservation RPC (service_role only)
create or replace function public.consume_analyzer_quota(
  p_device_hash text,
  p_user_id uuid,
  p_action text,
  p_device_analysis_cap integer default 5,
  p_device_chat_cap integer default 15,
  p_global_analysis_cap integer default 100,
  p_global_cost_cap_micros bigint default 2000000
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_today date := (now() at time zone 'utc')::date;
  v_dev public.analyzer_usage%rowtype;
  v_tot public.analyzer_daily_totals%rowtype;
begin
  if p_action not in ('analyze', 'chat') then
    raise exception 'Invalid analyzer action: %', p_action using errcode = '22023';
  end if;

  if p_device_hash is null or char_length(p_device_hash) <> 64 then
    raise exception 'Invalid device hash' using errcode = '22023';
  end if;

  -- Ensure rows exist and lock them atomically for this transaction.
  insert into public.analyzer_daily_totals (usage_date)
  values (v_today)
  on conflict (usage_date) do nothing;

  select * into v_tot
  from public.analyzer_daily_totals
  where usage_date = v_today
  for update;

  insert into public.analyzer_usage (usage_date, device_hash, user_id)
  values (v_today, p_device_hash, p_user_id)
  on conflict (usage_date, device_hash) do nothing;

  select * into v_dev
  from public.analyzer_usage
  where usage_date = v_today and device_hash = p_device_hash
  for update;

  -- Global daily spend circuit breaker (applies to both analyze & chat)
  if v_tot.est_cost_micros >= p_global_cost_cap_micros then
    return jsonb_build_object(
      'allowed', false,
      'reason', 'global_cost_cap',
      'analysesUsed', v_dev.analyses_count,
      'analysesCap', p_device_analysis_cap,
      'chatUsed', v_dev.chat_turns_count,
      'chatCap', p_device_chat_cap,
      'globalAnalysesUsed', v_tot.analyses_count,
      'globalAnalysesCap', p_global_analysis_cap
    );
  end if;

  if p_action = 'analyze' then
    if v_tot.analyses_count >= p_global_analysis_cap then
      return jsonb_build_object(
        'allowed', false,
        'reason', 'global_daily_cap',
        'analysesUsed', v_dev.analyses_count,
        'analysesCap', p_device_analysis_cap,
        'chatUsed', v_dev.chat_turns_count,
        'chatCap', p_device_chat_cap,
        'globalAnalysesUsed', v_tot.analyses_count,
        'globalAnalysesCap', p_global_analysis_cap
      );
    end if;

    if v_dev.analyses_count >= p_device_analysis_cap then
      return jsonb_build_object(
        'allowed', false,
        'reason', 'device_analysis_cap',
        'analysesUsed', v_dev.analyses_count,
        'analysesCap', p_device_analysis_cap,
        'chatUsed', v_dev.chat_turns_count,
        'chatCap', p_device_chat_cap,
        'globalAnalysesUsed', v_tot.analyses_count,
        'globalAnalysesCap', p_global_analysis_cap
      );
    end if;

    update public.analyzer_usage
    set analyses_count = analyses_count + 1,
        user_id = coalesce(p_user_id, user_id),
        updated_at = now()
    where usage_date = v_today and device_hash = p_device_hash
    returning * into v_dev;

    update public.analyzer_daily_totals
    set analyses_count = analyses_count + 1,
        updated_at = now()
    where usage_date = v_today
    returning * into v_tot;
  else
    if v_dev.chat_turns_count >= p_device_chat_cap then
      return jsonb_build_object(
        'allowed', false,
        'reason', 'device_chat_cap',
        'analysesUsed', v_dev.analyses_count,
        'analysesCap', p_device_analysis_cap,
        'chatUsed', v_dev.chat_turns_count,
        'chatCap', p_device_chat_cap,
        'globalAnalysesUsed', v_tot.analyses_count,
        'globalAnalysesCap', p_global_analysis_cap
      );
    end if;

    update public.analyzer_usage
    set chat_turns_count = chat_turns_count + 1,
        user_id = coalesce(p_user_id, user_id),
        updated_at = now()
    where usage_date = v_today and device_hash = p_device_hash
    returning * into v_dev;

    update public.analyzer_daily_totals
    set chat_turns_count = chat_turns_count + 1,
        updated_at = now()
    where usage_date = v_today
    returning * into v_tot;
  end if;

  return jsonb_build_object(
    'allowed', true,
    'reason', null,
    'analysesUsed', v_dev.analyses_count,
    'analysesCap', p_device_analysis_cap,
    'chatUsed', v_dev.chat_turns_count,
    'chatCap', p_device_chat_cap,
    'globalAnalysesUsed', v_tot.analyses_count,
    'globalAnalysesCap', p_global_analysis_cap
  );
end;
$$;

revoke execute on function public.consume_analyzer_quota(text, uuid, text, integer, integer, integer, bigint) from public, anon, authenticated;
grant execute on function public.consume_analyzer_quota(text, uuid, text, integer, integer, integer, bigint) to service_role;

-- 4. Refund a reserved slot if the upstream AI call fails (e.g., missing key / timeout)
create or replace function public.refund_analyzer_quota(
  p_device_hash text,
  p_action text
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_today date := (now() at time zone 'utc')::date;
begin
  if p_action = 'analyze' then
    update public.analyzer_usage
    set analyses_count = greatest(0, analyses_count - 1), updated_at = now()
    where usage_date = v_today and device_hash = p_device_hash;

    update public.analyzer_daily_totals
    set analyses_count = greatest(0, analyses_count - 1), updated_at = now()
    where usage_date = v_today;
  elsif p_action = 'chat' then
    update public.analyzer_usage
    set chat_turns_count = greatest(0, chat_turns_count - 1), updated_at = now()
    where usage_date = v_today and device_hash = p_device_hash;

    update public.analyzer_daily_totals
    set chat_turns_count = greatest(0, chat_turns_count - 1), updated_at = now()
    where usage_date = v_today;
  end if;
end;
$$;

revoke execute on function public.refund_analyzer_quota(text, text) from public, anon, authenticated;
grant execute on function public.refund_analyzer_quota(text, text) to service_role;

-- 5. Record actual search query count & estimated micro-USD spend after upstream returns
create or replace function public.record_analyzer_cost(
  p_device_hash text,
  p_search_queries integer,
  p_est_cost_micros bigint
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_today date := (now() at time zone 'utc')::date;
  v_sq integer := greatest(0, coalesce(p_search_queries, 0));
  v_cost bigint := greatest(0, coalesce(p_est_cost_micros, 0));
begin
  update public.analyzer_usage
  set search_queries_count = search_queries_count + v_sq,
      est_cost_micros = est_cost_micros + v_cost,
      updated_at = now()
  where usage_date = v_today and device_hash = p_device_hash;

  update public.analyzer_daily_totals
  set search_queries_count = search_queries_count + v_sq,
      est_cost_micros = est_cost_micros + v_cost,
      updated_at = now()
  where usage_date = v_today;
end;
$$;

revoke execute on function public.record_analyzer_cost(text, integer, bigint) from public, anon, authenticated;
grant execute on function public.record_analyzer_cost(text, integer, bigint) to service_role;

-- Prevent authenticated/anon clients from self-upgrading or modifying profiles.plan_tier.
-- Only service_role (or direct SQL admin sessions) may change plan_tier.

alter table public.profiles
  drop constraint if exists profiles_plan_tier_check;

alter table public.profiles
  add constraint profiles_plan_tier_check
  check (plan_tier in ('free', 'family_annual', 'business_annual'));

create or replace function public.protect_profile_plan_tier()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(current_setting('request.jwt.claim.role', true), '');
begin
  if jwt_role in ('authenticated', 'anon') then
    if tg_op = 'INSERT' and new.plan_tier is distinct from 'free' then
      raise exception 'Only server billing may assign a paid plan tier.';
    end if;
    if tg_op = 'UPDATE' and new.plan_tier is distinct from old.plan_tier then
      raise exception 'plan_tier cannot be changed by client requests.';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists trg_protect_profile_plan_tier on public.profiles;
create trigger trg_protect_profile_plan_tier
  before insert or update on public.profiles
  for each row
  execute function public.protect_profile_plan_tier();

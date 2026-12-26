-- Remove BillSafe Product Analyzer completely (tables, RPC functions, and profiles.usage_profile).
-- Verified 0 rows across analyzed_products, analyzer_usage, analyzer_daily_totals, and profiles before applying.

drop function if exists public.consume_analyzer_quota(text, uuid, text, integer, integer, integer, bigint);
drop function if exists public.refund_analyzer_quota(text, text);
drop function if exists public.record_analyzer_cost(text, integer, bigint);

drop table if exists public.analyzer_usage;
drop table if exists public.analyzer_daily_totals;
drop table if exists public.analyzed_products;

alter table if exists public.profiles
  drop column if exists usage_profile;

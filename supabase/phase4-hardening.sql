-- =====================================================================
-- Pool Aim Easy - Phase 4: advisor fixes (security + performance)
-- Safe to run more than once (idempotent).
-- =====================================================================

-- (A) pin search_path on the only helper that was missing it
create or replace function public._premium_now(p_flag boolean, p_until timestamptz)
returns boolean
language sql stable
set search_path = public
as $$ select p_flag or (p_until is not null and p_until > now()); $$;

-- (C) covering index for the FK used by cleanup and key listing
create index if not exists license_keys_redeemed_by_idx on public.license_keys (redeemed_by);

-- (D) RLS perf: evaluate auth.uid() once per query, not per row
drop policy if exists admins_self_select on public.admins;
create policy admins_self_select on public.admins
    for select to authenticated using (user_id = (select auth.uid()));

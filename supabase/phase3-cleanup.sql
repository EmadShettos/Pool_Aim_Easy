-- =====================================================================
-- Pool Aim Easy - Phase 3: database hygiene (remove abandoned free devices)
-- Run AFTER phase1 + phase2 in: Supabase > SQL Editor > New query > Run
-- Safe to run more than once (idempotent).
-- =====================================================================

-- A device is "stale" (eligible for cleanup) only when ALL of these hold:
--   * is_active                      -> banned devices are kept (ban must survive)
--   * NOT premium now and NOT permanent Pro
--   * never redeemed a license key   -> real customers are kept as history
--   * last_seen older than p_days
-- Opening the app even once refreshes last_seen, so active users are never touched.

-- ---- Preview: how many devices WOULD be deleted (changes nothing) ----
drop function if exists public.admin_cleanup_stale_count(integer);

create function public.admin_cleanup_stale_count(p_days integer default 90)
returns integer
language plpgsql stable security definer set search_path = public
as $$
declare
    v_count integer;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_days is null or p_days < 7 or p_days > 3650 then
        raise exception 'days must be 7..3650' using errcode = '22023';
    end if;
    select count(*)::int into v_count
      from public.devices d
     where d.is_active
       and not public._premium_now(d.is_premium, d.premium_until)
       and d.last_seen < now() - make_interval(days => p_days)
       and not exists (select 1 from public.license_keys k where k.redeemed_by = d.device_id);
    return v_count;
end;
$$;

-- ---- Delete the stale devices, return how many were removed ----
drop function if exists public.admin_cleanup_stale(integer);

create function public.admin_cleanup_stale(p_days integer default 90)
returns integer
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_count integer;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_days is null or p_days < 7 or p_days > 3650 then
        raise exception 'days must be 7..3650' using errcode = '22023';
    end if;

    delete from public.devices d
     where d.is_active
       and not public._premium_now(d.is_premium, d.premium_until)
       and d.last_seen < now() - make_interval(days => p_days)
       and not exists (
             select 1 from public.license_keys k where k.redeemed_by = d.device_id
           );

    get diagnostics v_count = row_count;
    return v_count;
end;
$$;

revoke all on function public.admin_cleanup_stale_count(integer) from public, anon;
revoke all on function public.admin_cleanup_stale(integer)       from public, anon;
grant execute on function public.admin_cleanup_stale_count(integer) to authenticated;
grant execute on function public.admin_cleanup_stale(integer)       to authenticated;

notify pgrst, 'reload schema';

-- =====================================================================
-- Automatic daily cleanup at 03:00 UTC (keeps 90-day inactive free devices out).
-- 1) Database > Extensions > enable "pg_cron"
-- 2) Run these two statements once:
--
-- create extension if not exists pg_cron;
-- select cron.schedule('poolaim_cleanup_stale', '0 3 * * *',
--                      $$ select public.admin_cleanup_stale(90); $$);
--
-- To change it later: select cron.unschedule('poolaim_cleanup_stale');
-- =====================================================================

-- =====================================================================
-- Pool Aim Easy - Phase 2: global settings + admin management API
-- Run AFTER phase1-database.sql in: Supabase > SQL Editor > New query > Run
-- Safe to run more than once (idempotent).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) Global settings (single row, id = 1)
-- ---------------------------------------------------------------------
create table if not exists public.app_settings (
    id                  smallint primary key default 1,
    is_pro_free_for_all boolean not null default false,
    updated_at          timestamptz not null default now(),
    updated_by          uuid references auth.users (id) on delete set null
);

alter table public.app_settings drop constraint if exists app_settings_single_row;
alter table public.app_settings add constraint app_settings_single_row check (id = 1);

insert into public.app_settings (id) values (1) on conflict (id) do nothing;

create or replace function public.app_settings_guard()
returns trigger
language plpgsql security definer set search_path = public
as $$
begin
    new.id         := 1;
    new.updated_at := now();
    new.updated_by := auth.uid();
    return new;
end;
$$;

drop trigger if exists app_settings_guard_trg on public.app_settings;
create trigger app_settings_guard_trg
    before update on public.app_settings
    for each row execute function public.app_settings_guard();

alter table public.app_settings enable row level security;

revoke all on public.app_settings from anon, authenticated;
grant select, update (is_pro_free_for_all) on public.app_settings to authenticated;

drop policy if exists app_settings_admin_select on public.app_settings;
drop policy if exists app_settings_admin_update on public.app_settings;

create policy app_settings_admin_select on public.app_settings
    for select to authenticated using (public.is_admin());
create policy app_settings_admin_update on public.app_settings
    for update to authenticated using (public.is_admin()) with check (public.is_admin());

-- internal: is Pro open for everyone right now?
create or replace function public._pro_free_for_all()
returns boolean
language sql stable security definer set search_path = public
as $$
    select coalesce((select s.is_pro_free_for_all from public.app_settings s where s.id = 1), false);
$$;

-- internal: accepts device_id (with or without dashes, any case) or the 6-digit public_id
create or replace function public._resolve_device(p_identifier text)
returns text
language plpgsql stable security definer set search_path = public
as $$
declare
    v_raw text := upper(regexp_replace(coalesce(p_identifier, ''), '[^0-9A-Za-z]', '', 'g'));
    v_id  text;
begin
    if v_raw ~ '^[0-9]{6}$' then
        select d.device_id into v_id from public.devices d where d.public_id = v_raw::int;
    elsif v_raw ~ '^[0-9A-F]{16}$' then
        select d.device_id into v_id from public.devices d
         where d.device_id = substr(v_raw, 1, 4) || '-' || substr(v_raw, 5, 4) || '-'
                          || substr(v_raw, 9, 4) || '-' || substr(v_raw, 13, 4);
    end if;
    return v_id;
end;
$$;

-- ---------------------------------------------------------------------
-- 2) device_heartbeat v2 (adds pro_for_all; banned devices never get Pro)
--    Return type changes, so it must be dropped first.
-- ---------------------------------------------------------------------
drop function if exists public.device_heartbeat(text, text, text);

create function public.device_heartbeat(
    p_device_id   text,
    p_platform    text default 'android',
    p_app_version text default ''
)
returns table (
    public_id integer, user_name text, is_active boolean, is_premium boolean,
    premium_until timestamptz, allowed_features jsonb, server_time timestamptz,
    pro_for_all boolean
)
language plpgsql security definer set search_path = public
as $$
#variable_conflict use_column
declare
    v_id   text := upper(trim(coalesce(p_device_id, '')));
    v_plat text := lower(trim(coalesce(p_platform, 'android')));
    v_free boolean := public._pro_free_for_all();
begin
    if v_id !~ '^[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$' then
        raise exception 'invalid device id' using errcode = '22023';
    end if;
    if v_plat not in ('android', 'windows', 'macos', 'desktop') then
        v_plat := 'android';
    end if;

    insert into public.devices as d (device_id, platform, app_version)
    values (v_id, v_plat, left(coalesce(p_app_version, ''), 32))
    on conflict (device_id) do update
        set last_seen = now(), app_version = left(coalesce(p_app_version, ''), 32);

    return query
        select d.public_id, d.user_name, d.is_active,
               d.is_active and (v_free or public._premium_now(d.is_premium, d.premium_until)),
               d.premium_until, d.allowed_features, now(),
               v_free
        from public.devices d where d.device_id = v_id;
end;
$$;

-- ---------------------------------------------------------------------
-- 3) Admin: cumulative extension for one device
--    select * from public.admin_extend_device('123456', 30);
--    select * from public.admin_extend_device('ABCD-1234-ABCD-1234', 7);
-- ---------------------------------------------------------------------
drop function if exists public.admin_extend_device(text, integer);

create function public.admin_extend_device(p_identifier text, p_days integer)
returns table (device_id text, public_id integer, user_name text, premium_until timestamptz)
language plpgsql volatile security definer set search_path = public
as $$
#variable_conflict use_column
declare
    v_id text;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_days is null or p_days < 1 or p_days > 3650 then
        raise exception 'days must be 1..3650' using errcode = '22023';
    end if;
    v_id := public._resolve_device(p_identifier);
    if v_id is null then
        raise exception 'device not found' using errcode = 'P0002';
    end if;

    return query
        with upd as (
            update public.devices as d
               set premium_until = greatest(coalesce(d.premium_until, now()), now())
                                   + make_interval(days => p_days)
             where d.device_id = v_id
            returning d.device_id, d.public_id, d.user_name, d.premium_until
        )
        select upd.device_id, upd.public_id, upd.user_name, upd.premium_until from upd;
end;
$$;

-- ---------------------------------------------------------------------
-- 4) Admin: cumulative extension for everyone (or active Pro only)
--    select public.admin_extend_all(3, false);  -- all devices
--    select public.admin_extend_all(3, true);   -- active subscribers only
-- ---------------------------------------------------------------------
drop function if exists public.admin_extend_all(integer, boolean);

create function public.admin_extend_all(p_days integer, p_only_active_pro boolean default false)
returns integer
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_count integer;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_days is null or p_days < 1 or p_days > 3650 then
        raise exception 'days must be 1..3650' using errcode = '22023';
    end if;

    update public.devices as d
       set premium_until = greatest(coalesce(d.premium_until, now()), now())
                           + make_interval(days => p_days)
     where (not coalesce(p_only_active_pro, false))
        or (d.premium_until is not null and d.premium_until > now())
        or d.is_premium;

    get diagnostics v_count = row_count;
    return v_count;
end;
$$;

-- ---------------------------------------------------------------------
-- 5) Admin: revoke / reset Pro for one device (device_id or public_id)
--    select public.admin_revoke_pro('123456');
-- ---------------------------------------------------------------------
drop function if exists public.admin_revoke_pro(text);

create function public.admin_revoke_pro(p_device_id text)
returns boolean
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_id text;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    v_id := public._resolve_device(p_device_id);
    if v_id is null then
        raise exception 'device not found' using errcode = 'P0002';
    end if;
    update public.devices as d
       set is_premium = false, premium_until = null
     where d.device_id = v_id;
    return found;
end;
$$;

-- ---------------------------------------------------------------------
-- 6) Admin: ban / unban a device
-- ---------------------------------------------------------------------
drop function if exists public.admin_set_active(text, boolean);

create function public.admin_set_active(p_device_id text, p_active boolean)
returns boolean
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_id text;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_active is null then
        raise exception 'p_active is required' using errcode = '22023';
    end if;
    v_id := public._resolve_device(p_device_id);
    if v_id is null then
        raise exception 'device not found' using errcode = 'P0002';
    end if;
    update public.devices as d set is_active = p_active where d.device_id = v_id;
    return p_active;
end;
$$;

-- ---------------------------------------------------------------------
-- 7) Admin: dashboard statistics (one round trip)
-- ---------------------------------------------------------------------
drop function if exists public.admin_stats();

create function public.admin_stats()
returns table (
    online_now integer, total_devices integer, android_devices integer,
    desktop_devices integer, active_pro integer, banned_devices integer,
    keys_available integer, keys_redeemed integer, pro_free_for_all boolean,
    server_time timestamptz
)
language plpgsql stable security definer set search_path = public
as $$
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    return query
        select
            (count(*) filter (where d.last_seen >= now() - interval '3 minutes'))::int,
            count(*)::int,
            (count(*) filter (where d.platform = 'android'))::int,
            (count(*) filter (where d.platform <> 'android'))::int,
            (count(*) filter (where d.is_active and public._premium_now(d.is_premium, d.premium_until)))::int,
            (count(*) filter (where not d.is_active))::int,
            (select count(*)::int from public.license_keys k where k.redeemed_at is null),
            (select count(*)::int from public.license_keys k where k.redeemed_at is not null),
            public._pro_free_for_all(),
            now()
        from public.devices d;
end;
$$;

-- ---------------------------------------------------------------------
-- 8) Admin: search devices (safe server-side search, no filter injection)
--    p_filter: all | online | pro | free | banned
-- ---------------------------------------------------------------------
drop function if exists public.admin_search_devices(text, text, integer, integer);

create function public.admin_search_devices(
    p_query  text    default '',
    p_filter text    default 'all',
    p_limit  integer default 50,
    p_offset integer default 0
)
returns table (
    device_id text, public_id integer, user_name text, platform text, app_version text,
    is_active boolean, is_premium boolean, premium_until timestamptz, pro_active boolean,
    is_online boolean, last_seen timestamptz, created_at timestamptz,
    server_time timestamptz, total_count bigint
)
language plpgsql stable security definer set search_path = public
as $$
#variable_conflict use_column
declare
    v_q      text := left(trim(coalesce(p_query, '')), 40);
    v_alnum  text := upper(regexp_replace(left(trim(coalesce(p_query, '')), 40), '[^0-9A-Za-z]', '', 'g'));
    v_like   text;
    v_filter text := lower(coalesce(p_filter, 'all'));
    v_limit  int  := least(greatest(coalesce(p_limit, 50), 1), 200);
    v_offset int  := greatest(coalesce(p_offset, 0), 0);
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    v_like := '%' || replace(replace(replace(v_q, '\', '\\'), '%', '\%'), '_', '\_') || '%';

    return query
        select d.device_id, d.public_id, d.user_name, d.platform, d.app_version,
               d.is_active, d.is_premium, d.premium_until,
               public._premium_now(d.is_premium, d.premium_until),
               d.last_seen >= now() - interval '3 minutes',
               d.last_seen, d.created_at, now(),
               count(*) over ()
          from public.devices d
         where (
                 v_q = ''
                 or (v_alnum <> '' and replace(d.device_id, '-', '') like '%' || v_alnum || '%')
                 or (v_alnum ~ '^[0-9]{1,6}$' and d.public_id::text like v_alnum || '%')
                 or d.user_name ilike v_like
               )
           and (
                 v_filter = 'all'
                 or (v_filter = 'online' and d.last_seen >= now() - interval '3 minutes')
                 or (v_filter = 'pro'    and d.is_active and public._premium_now(d.is_premium, d.premium_until))
                 or (v_filter = 'free'   and not public._premium_now(d.is_premium, d.premium_until))
                 or (v_filter = 'banned' and not d.is_active)
               )
         order by d.last_seen desc, d.device_id
         limit v_limit offset v_offset;
end;
$$;

-- ---------------------------------------------------------------------
-- 9) Admin: list license keys with redeemer info
--    p_status: all | available | redeemed
-- ---------------------------------------------------------------------
drop function if exists public.admin_list_keys(text, integer);

create function public.admin_list_keys(p_status text default 'all', p_limit integer default 500)
returns table (
    code text, formatted text, days integer, note text, created_at timestamptz,
    redeemed_by text, redeemed_public_id integer, redeemed_user_name text, redeemed_at timestamptz
)
language plpgsql stable security definer set search_path = public
as $$
#variable_conflict use_column
declare
    v_status text := lower(coalesce(p_status, 'all'));
    v_limit  int  := least(greatest(coalesce(p_limit, 500), 1), 2000);
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    return query
        select k.code,
               substr(k.code, 1, 4) || '-' || substr(k.code, 5, 4) || '-'
                   || substr(k.code, 9, 4) || '-' || substr(k.code, 13, 4),
               k.days, k.note, k.created_at,
               k.redeemed_by, d.public_id, d.user_name, k.redeemed_at
          from public.license_keys k
          left join public.devices d on d.device_id = k.redeemed_by
         where v_status = 'all'
            or (v_status = 'available' and k.redeemed_at is null)
            or (v_status = 'redeemed'  and k.redeemed_at is not null)
         order by k.created_at desc, k.code
         limit v_limit;
end;
$$;

-- ---------------------------------------------------------------------
-- 10) Admin: delete one unused key (used keys are kept as history)
-- ---------------------------------------------------------------------
drop function if exists public.admin_delete_key(text);

create function public.admin_delete_key(p_code text)
returns boolean
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_code text := upper(regexp_replace(coalesce(p_code, ''), '[^A-Za-z0-9]', '', 'g'));
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    delete from public.license_keys k where k.code = v_code and k.redeemed_at is null;
    return found;
end;
$$;

-- ---------------------------------------------------------------------
-- 11) Function permissions
--     Supabase grants EXECUTE to anon directly on new functions, so anon is
--     revoked explicitly (not only PUBLIC). Every admin function also checks
--     public._is_trusted() inside.
-- ---------------------------------------------------------------------
revoke all on function public.app_settings_guard()                                 from public, anon, authenticated;
revoke all on function public._pro_free_for_all()                                  from public, anon, authenticated;
revoke all on function public._resolve_device(text)                                from public, anon, authenticated;
revoke all on function public.device_heartbeat(text, text, text)                   from public;
revoke all on function public.admin_extend_device(text, integer)                   from public, anon;
revoke all on function public.admin_extend_all(integer, boolean)                   from public, anon;
revoke all on function public.admin_revoke_pro(text)                               from public, anon;
revoke all on function public.admin_set_active(text, boolean)                      from public, anon;
revoke all on function public.admin_stats()                                        from public, anon;
revoke all on function public.admin_search_devices(text, text, integer, integer)   from public, anon;
revoke all on function public.admin_list_keys(text, integer)                       from public, anon;
revoke all on function public.admin_delete_key(text)                               from public, anon;

-- hardening for phase-1 functions
revoke all on function public.admin_online_count()                        from anon;
revoke all on function public.admin_generate_keys(integer, integer, text) from anon;
revoke all on function public.devices_guard()                             from anon, authenticated;
revoke all on function public.license_keys_guard()                        from anon, authenticated;
revoke all on function public._new_public_id()                            from anon, authenticated;
revoke all on function public._new_key_code()                             from anon, authenticated;
revoke all on function public._is_trusted()                               from anon;

grant execute on function public.device_heartbeat(text, text, text)                 to anon, authenticated;
grant execute on function public.admin_extend_device(text, integer)                 to authenticated;
grant execute on function public.admin_extend_all(integer, boolean)                 to authenticated;
grant execute on function public.admin_revoke_pro(text)                             to authenticated;
grant execute on function public.admin_set_active(text, boolean)                    to authenticated;
grant execute on function public.admin_stats()                                      to authenticated;
grant execute on function public.admin_search_devices(text, text, integer, integer) to authenticated;
grant execute on function public.admin_list_keys(text, integer)                     to authenticated;
grant execute on function public.admin_delete_key(text)                             to authenticated;
grant execute on function public.admin_online_count()                               to authenticated;
grant execute on function public.admin_generate_keys(integer, integer, text)        to authenticated;

-- PostgREST: reload the schema cache so the new functions are visible at once
notify pgrst, 'reload schema';

-- =====================================================================
-- Quick checks in SQL Editor (runs as owner = trusted):
--   select * from public.admin_stats();
--   update public.app_settings set is_pro_free_for_all = true where id = 1;
--   select * from public.admin_search_devices('', 'all', 20, 0);
-- =====================================================================

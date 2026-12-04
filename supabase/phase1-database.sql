-- =====================================================================
-- Pool Aim Easy - Database (devices + 6-digit IDs + unique names + license keys)
-- Run in: Supabase Dashboard > SQL Editor > New query > paste all > Run
-- Safe to run more than once (idempotent).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) Tables
-- ---------------------------------------------------------------------
create table if not exists public.devices (
    device_id        text primary key,
    user_name        text not null default '',
    platform         text not null default 'android',
    app_version      text not null default '',
    is_active        boolean not null default true,
    is_premium       boolean not null default false,
    allowed_features jsonb not null default '[]'::jsonb,
    last_seen        timestamptz not null default now(),
    created_at       timestamptz not null default now()
);

alter table public.devices add column if not exists public_id           integer;
alter table public.devices add column if not exists premium_until       timestamptz;
alter table public.devices add column if not exists redeem_fail_count   integer not null default 0;
alter table public.devices add column if not exists redeem_locked_until timestamptz;

alter table public.devices drop constraint if exists devices_device_id_check;
alter table public.devices drop constraint if exists devices_device_id_format;
alter table public.devices add constraint devices_device_id_format
    check (device_id ~ '^[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$');

alter table public.devices drop constraint if exists devices_user_name_check;
alter table public.devices drop constraint if exists devices_user_name_len;
alter table public.devices add constraint devices_user_name_len
    check (char_length(user_name) <= 20);

alter table public.devices drop constraint if exists devices_platform_check;
alter table public.devices drop constraint if exists devices_platform_valid;
alter table public.devices add constraint devices_platform_valid
    check (platform in ('android', 'windows', 'macos', 'desktop'));

alter table public.devices drop constraint if exists devices_allowed_features_check;
alter table public.devices drop constraint if exists devices_features_array;
alter table public.devices add constraint devices_features_array
    check (jsonb_typeof(allowed_features) = 'array');

alter table public.devices drop constraint if exists devices_public_id_range;
alter table public.devices add constraint devices_public_id_range
    check (public_id is null or public_id between 100000 and 999999);

-- give a 6-digit ID to any device that existed before this version
do $$
declare r record; v int;
begin
    for r in select device_id from public.devices where public_id is null loop
        loop
            v := 100000 + floor(random() * 900000)::int;
            exit when not exists (select 1 from public.devices where public_id = v);
        end loop;
        update public.devices set public_id = v where device_id = r.device_id;
    end loop;
end $$;

alter table public.devices alter column public_id set not null;

create unique index if not exists devices_public_id_key on public.devices (public_id);
-- names are unique ignoring upper/lower case; empty = not chosen yet
create unique index if not exists devices_user_name_key
    on public.devices (lower(user_name)) where user_name <> '';
create index if not exists devices_last_seen_idx on public.devices (last_seen desc);

create table if not exists public.admins (
    user_id    uuid primary key references auth.users (id) on delete cascade,
    created_at timestamptz not null default now()
);

create table if not exists public.license_keys (
    code        text primary key check (code ~ '^[A-HJ-NP-Z2-9]{16}$'),
    days        integer not null check (days between 1 and 3650),
    note        text not null default '',
    created_at  timestamptz not null default now(),
    redeemed_by text references public.devices (device_id) on delete set null,
    redeemed_at timestamptz
);
create index if not exists license_keys_redeemed_idx on public.license_keys (redeemed_at);

-- ---------------------------------------------------------------------
-- 2) Helpers
-- ---------------------------------------------------------------------
create or replace function public.is_admin()
returns boolean
language sql stable security definer set search_path = public
as $$
    select exists (select 1 from public.admins a where a.user_id = auth.uid());
$$;

-- trusted = service_role key, a logged-in admin, or the owner in the SQL Editor
create or replace function public._is_trusted()
returns boolean
language sql stable security definer set search_path = public
as $$
    select coalesce(auth.role(), '') = 'service_role'
        or public.is_admin()
        or (coalesce(auth.role(), '') = '' and session_user <> 'authenticator');
$$;

create or replace function public._new_public_id()
returns integer
language plpgsql volatile security definer set search_path = public
as $$
declare v int;
begin
    loop
        v := 100000 + floor(random() * 900000)::int;
        exit when not exists (select 1 from public.devices where public_id = v);
    end loop;
    return v;
end;
$$;

-- 16 characters, alphabet without I, O, 0, 1 (easy to read and type)
create or replace function public._new_key_code()
returns text
language plpgsql volatile security definer set search_path = public
as $$
declare
    alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    out_code text := '';
begin
    for i in 1..16 loop
        out_code := out_code || substr(alphabet,
            (get_byte(decode(replace(gen_random_uuid()::text, '-', ''), 'hex'), 0) % 32) + 1, 1);
    end loop;
    return out_code;
end;
$$;

create or replace function public._premium_now(p_flag boolean, p_until timestamptz)
returns boolean
language sql stable
as $$ select p_flag or (p_until is not null and p_until > now()); $$;

-- ---------------------------------------------------------------------
-- 3) Row Level Security: the app key (anon) has NO direct table access
-- ---------------------------------------------------------------------
alter table public.devices      enable row level security;
alter table public.admins       enable row level security;
alter table public.license_keys enable row level security;

revoke all on public.devices      from anon, authenticated;
revoke all on public.admins       from anon, authenticated;
revoke all on public.license_keys from anon, authenticated;
grant select, update, delete on public.devices      to authenticated;
grant select                 on public.admins       to authenticated;
grant select, delete         on public.license_keys to authenticated;

drop policy if exists devices_admin_select on public.devices;
drop policy if exists devices_admin_update on public.devices;
drop policy if exists devices_admin_delete on public.devices;
drop policy if exists admins_self_select  on public.admins;
drop policy if exists keys_admin_select   on public.license_keys;
drop policy if exists keys_admin_delete   on public.license_keys;

create policy devices_admin_select on public.devices
    for select to authenticated using (public.is_admin());
create policy devices_admin_update on public.devices
    for update to authenticated using (public.is_admin()) with check (public.is_admin());
create policy devices_admin_delete on public.devices
    for delete to authenticated using (public.is_admin());
create policy admins_self_select on public.admins
    for select to authenticated using (user_id = auth.uid());
create policy keys_admin_select on public.license_keys
    for select to authenticated using (public.is_admin());
create policy keys_admin_delete on public.license_keys
    for delete to authenticated using (public.is_admin() and redeemed_at is null);

-- ---------------------------------------------------------------------
-- 4) Guard triggers
-- ---------------------------------------------------------------------
create or replace function public.devices_guard()
returns trigger
language plpgsql security definer set search_path = public
as $$
declare
    trusted boolean := public._is_trusted()
                       or coalesce(current_setting('poolaim.redeem', true), '') = 'on';
begin
    if tg_op = 'INSERT' then
        if not public._is_trusted() then
            new.is_active           := true;
            new.is_premium          := false;
            new.premium_until       := null;
            new.allowed_features    := '[]'::jsonb;
            new.redeem_fail_count   := 0;
            new.redeem_locked_until := null;
            new.last_seen           := now();
            new.created_at          := now();
        end if;
        if new.public_id is null then
            new.public_id := public._new_public_id();
        end if;
    elsif tg_op = 'UPDATE' then
        new.device_id  := old.device_id;
        new.public_id  := old.public_id;
        new.created_at := old.created_at;
        if not trusted then
            new.platform            := old.platform;
            new.is_active           := old.is_active;
            new.is_premium          := old.is_premium;
            new.premium_until       := old.premium_until;
            new.allowed_features    := old.allowed_features;
            new.redeem_fail_count   := old.redeem_fail_count;
            new.redeem_locked_until := old.redeem_locked_until;
        end if;
    end if;
    return new;
end;
$$;

drop trigger if exists devices_guard_trg on public.devices;
create trigger devices_guard_trg
    before insert or update on public.devices
    for each row execute function public.devices_guard();

create or replace function public.license_keys_guard()
returns trigger
language plpgsql security definer set search_path = public
as $$
begin
    new.code := old.code;
    new.days := old.days;
    new.created_at := old.created_at;
    if coalesce(current_setting('poolaim.redeem', true), '') <> 'on' then
        new.redeemed_by := old.redeemed_by;
        new.redeemed_at := old.redeemed_at;
    end if;
    return new;
end;
$$;

drop trigger if exists license_keys_guard_trg on public.license_keys;
create trigger license_keys_guard_trg
    before update on public.license_keys
    for each row execute function public.license_keys_guard();

-- ---------------------------------------------------------------------
-- 5) App API (anon key)
-- ---------------------------------------------------------------------
drop function if exists public.device_heartbeat(text, text, text, text);
drop function if exists public.device_heartbeat(text, text, text);
drop function if exists public.device_set_name(text, text);
drop function if exists public.redeem_key(text, text);

create function public.device_heartbeat(
    p_device_id   text,
    p_platform    text default 'android',
    p_app_version text default ''
)
returns table (
    public_id integer, user_name text, is_active boolean, is_premium boolean,
    premium_until timestamptz, allowed_features jsonb, server_time timestamptz
)
language plpgsql security definer set search_path = public
as $$
#variable_conflict use_column
declare
    v_id   text := upper(trim(coalesce(p_device_id, '')));
    v_plat text := lower(trim(coalesce(p_platform, 'android')));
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
               public._premium_now(d.is_premium, d.premium_until),
               d.premium_until, d.allowed_features, now()
        from public.devices d where d.device_id = v_id;
end;
$$;

-- returns: ok | taken | invalid | not_found
create function public.device_set_name(p_device_id text, p_user_name text)
returns text
language plpgsql security definer set search_path = public
as $$
declare
    v_id   text := upper(trim(coalesce(p_device_id, '')));
    v_name text := regexp_replace(trim(coalesce(p_user_name, '')), '\s+', ' ', 'g');
begin
    if char_length(v_name) < 3 or char_length(v_name) > 20
       or v_name !~ '^[A-Za-z0-9ء-ي٠-٩_ .-]+$' then
        return 'invalid';
    end if;
    if exists (select 1 from public.devices
               where lower(user_name) = lower(v_name) and device_id <> v_id) then
        return 'taken';
    end if;
    begin
        update public.devices set user_name = v_name, last_seen = now()
         where device_id = v_id;
        if not found then return 'not_found'; end if;
    exception when unique_violation then
        return 'taken';
    end;
    return 'ok';
end;
$$;

-- status: ok | not_found | used | invalid | locked | inactive | no_device
create function public.redeem_key(p_device_id text, p_code text)
returns table (status text, days_added integer, premium_until timestamptz)
language plpgsql security definer set search_path = public
as $$
#variable_conflict use_column
declare
    v_id    text := upper(trim(coalesce(p_device_id, '')));
    v_code  text := upper(regexp_replace(coalesce(p_code, ''), '[^A-Za-z0-9]', '', 'g'));
    v_dev   public.devices%rowtype;
    v_key   public.license_keys%rowtype;
    v_until timestamptz;
    v_fail  text;
begin
    select * into v_dev from public.devices d where d.device_id = v_id for update;
    if not found then
        return query select 'no_device'::text, 0, null::timestamptz; return;
    end if;
    if not v_dev.is_active then
        return query select 'inactive'::text, 0, v_dev.premium_until; return;
    end if;
    if v_dev.redeem_locked_until is not null and v_dev.redeem_locked_until > now() then
        return query select 'locked'::text, 0, v_dev.premium_until; return;
    end if;

    perform set_config('poolaim.redeem', 'on', true);

    if v_code ~ '^[A-HJ-NP-Z2-9]{16}$' then
        select * into v_key from public.license_keys k where k.code = v_code for update;
    end if;

    if v_key.code is null or v_key.redeemed_at is not null then
        v_fail := case when v_code !~ '^[A-HJ-NP-Z2-9]{16}$' then 'invalid'
                       when v_key.code is null then 'not_found'
                       else 'used' end;
        -- 5 wrong attempts = locked for 10 minutes
        update public.devices d
           set redeem_fail_count = case when v_dev.redeem_fail_count + 1 >= 5 then 0
                                        else v_dev.redeem_fail_count + 1 end,
               redeem_locked_until = case when v_dev.redeem_fail_count + 1 >= 5
                                          then now() + interval '10 minutes'
                                          else v_dev.redeem_locked_until end
         where d.device_id = v_id;
        perform set_config('poolaim.redeem', 'off', true);
        return query select v_fail, 0, v_dev.premium_until;
        return;
    end if;

    v_until := greatest(coalesce(v_dev.premium_until, now()), now()) + make_interval(days => v_key.days);

    update public.license_keys k set redeemed_by = v_id, redeemed_at = now() where k.code = v_code;
    update public.devices d
       set premium_until = v_until, redeem_fail_count = 0, redeem_locked_until = null, last_seen = now()
     where d.device_id = v_id;

    perform set_config('poolaim.redeem', 'off', true);
    return query select 'ok'::text, v_key.days, v_until;
end;
$$;

-- ---------------------------------------------------------------------
-- 6) Admin API (control panel or SQL Editor)
-- ---------------------------------------------------------------------
create or replace function public.admin_online_count()
returns integer
language plpgsql stable security definer set search_path = public
as $$
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    return (select count(*)::int from public.devices where last_seen >= now() - interval '3 minutes');
end;
$$;

-- Example in SQL Editor:  select * from public.admin_generate_keys(5, 30, 'one month');
create or replace function public.admin_generate_keys(p_count integer, p_days integer, p_note text default '')
returns table (code text, days integer, formatted text)
language plpgsql volatile security definer set search_path = public
as $$
#variable_conflict use_variable
declare
    v_code text;
    made int := 0;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_count is null or p_count < 1 or p_count > 500 then
        raise exception 'count must be 1..500' using errcode = '22023';
    end if;
    if p_days is null or p_days < 1 or p_days > 3650 then
        raise exception 'days must be 1..3650' using errcode = '22023';
    end if;
    while made < p_count loop
        v_code := public._new_key_code();
        begin
            insert into public.license_keys as k (code, days, note)
            values (v_code, p_days, left(coalesce(p_note, ''), 100));
            made := made + 1;
            code := v_code;
            days := p_days;
            formatted := substr(v_code, 1, 4) || '-' || substr(v_code, 5, 4) || '-'
                      || substr(v_code, 9, 4) || '-' || substr(v_code, 13, 4);
            return next;
        exception when unique_violation then
            null; -- extremely rare duplicate: generate another one
        end;
    end loop;
end;
$$;

-- ---------------------------------------------------------------------
-- 7) Function permissions
-- ---------------------------------------------------------------------
revoke all on function public.device_heartbeat(text, text, text)          from public;
revoke all on function public.device_set_name(text, text)                 from public;
revoke all on function public.redeem_key(text, text)                      from public;
revoke all on function public.admin_online_count()                        from public;
revoke all on function public.admin_generate_keys(integer, integer, text) from public;
revoke all on function public.devices_guard()                             from public;
revoke all on function public.license_keys_guard()                        from public;
revoke all on function public._new_public_id()                            from public;
revoke all on function public._new_key_code()                             from public;
revoke all on function public._is_trusted()                               from public;

grant execute on function public.device_heartbeat(text, text, text)          to anon, authenticated;
grant execute on function public.device_set_name(text, text)                 to anon, authenticated;
grant execute on function public.redeem_key(text, text)                      to anon, authenticated;
grant execute on function public.admin_online_count()                        to authenticated;
grant execute on function public.admin_generate_keys(integer, integer, text) to authenticated;
grant execute on function public.is_admin()                                  to anon, authenticated;

-- =====================================================================
-- Make yourself admin (after creating your login in Authentication > Users):
--   insert into public.admins (user_id)
--   select id from auth.users where email = 'YOUR_ADMIN_EMAIL';
-- =====================================================================

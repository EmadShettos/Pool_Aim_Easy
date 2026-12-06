-- =====================================================================
-- Pool Aim Easy - Phase 6: announcements, daily stats, admin audit log
-- Run AFTER phase1..phase5 in: Supabase > SQL Editor > New query > Run
-- Safe to run more than once (idempotent).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 0) Day boundary used by all daily statistics (admin's local time).
-- ---------------------------------------------------------------------
create or replace function public._stats_day()
returns date
language sql stable
set search_path = public
as $$ select (now() at time zone 'Asia/Riyadh')::date; $$;

revoke all on function public._stats_day() from public, anon, authenticated;

-- ---------------------------------------------------------------------
-- 1) Tables
-- ---------------------------------------------------------------------
create table if not exists public.announcements (
    id         bigint generated always as identity primary key,
    title      text not null check (char_length(title) between 1 and 80),
    body       text not null check (char_length(body) between 1 and 600),
    audience   text not null default 'all' check (audience in ('all', 'free', 'pro')),
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,
    is_active  boolean not null default true
);
create index if not exists announcements_live_idx
    on public.announcements (id desc) where is_active;

-- one row per device per day it opened the app (kept 120 days)
create table if not exists public.device_daily (
    day       date not null,
    device_id text not null,
    primary key (day, device_id)
);

create table if not exists public.admin_audit (
    id          bigint generated always as identity primary key,
    at          timestamptz not null default now(),
    actor_kind  text not null,                 -- admin | app | system | service
    actor_id    uuid,
    actor_email text,
    action      text not null,
    target      text not null default '',
    details     jsonb not null default '{}'::jsonb
);
create index if not exists admin_audit_at_idx on public.admin_audit (at desc);

-- RLS: nobody writes directly; admins may read. All writes go through
-- SECURITY DEFINER functions and triggers below.
alter table public.announcements enable row level security;
alter table public.device_daily  enable row level security;
alter table public.admin_audit   enable row level security;

revoke all on public.announcements from public, anon, authenticated;
revoke all on public.device_daily  from public, anon, authenticated;
revoke all on public.admin_audit   from public, anon, authenticated;
grant select on public.announcements to authenticated;
grant select on public.device_daily  to authenticated;
grant select on public.admin_audit   to authenticated;

drop policy if exists announcements_admin_select on public.announcements;
create policy announcements_admin_select on public.announcements
    for select to authenticated using (public.is_admin());
drop policy if exists device_daily_admin_select on public.device_daily;
create policy device_daily_admin_select on public.device_daily
    for select to authenticated using (public.is_admin());
drop policy if exists admin_audit_admin_select on public.admin_audit;
create policy admin_audit_admin_select on public.admin_audit
    for select to authenticated using (public.is_admin());

-- ---------------------------------------------------------------------
-- 2) Audit helpers
-- ---------------------------------------------------------------------
create or replace function public._audit(p_action text, p_target text, p_details jsonb)
returns void
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_role  text := coalesce(auth.role(), '');
    v_uid   uuid := auth.uid();
    v_kind  text;
    v_email text;
begin
    v_kind := case v_role
                when 'authenticated' then 'admin'
                when 'anon'          then 'app'
                when 'service_role'  then 'service'
                else 'system'
              end;
    if v_uid is not null then
        begin
            select u.email into v_email from auth.users u where u.id = v_uid;
        exception when others then
            v_email := null;
        end;
    end if;
    insert into public.admin_audit (actor_kind, actor_id, actor_email, action, target, details)
    values (v_kind, v_uid, v_email, p_action, left(coalesce(p_target, ''), 120), coalesce(p_details, '{}'::jsonb));
end;
$$;

-- devices: bans, Pro changes (statement level: one row per admin action, even in bulk)
create or replace function public._audit_devices_upd()
returns trigger
language plpgsql security definer set search_path = public
as $$
declare
    r      record;
    v_role text := coalesce(auth.role(), '');
begin
    for r in
        with x as (
            select case
                     when n.is_active is distinct from o.is_active
                         then case when n.is_active then 'device_unbanned' else 'device_banned' end
                     when coalesce(n.premium_until, '-infinity'::timestamptz)
                          > coalesce(o.premium_until, '-infinity'::timestamptz)
                         then 'pro_extended'
                     when n.premium_until is distinct from o.premium_until
                          or n.is_premium is distinct from o.is_premium
                         then 'pro_revoked'
                     when n.allowed_features is distinct from o.allowed_features
                         then 'features_changed'
                   end as act,
                   n.public_id, n.user_name, o.premium_until as old_until, n.premium_until as new_until
              from old_rows o join new_rows n using (device_id)
        )
        select act, count(*)::int as cnt,
               (array_agg(jsonb_build_object('id', public_id, 'name', user_name,
                                              'from', old_until, 'to', new_until)
                          order by public_id))[1:5] as sample
          from x where act is not null group by act
    loop
        -- key redemption by the app is logged on license_keys (key_redeemed)
        continue when v_role = 'anon' and r.act = 'pro_extended';
        perform public._audit(
            r.act,
            case when r.cnt = 1 then (r.sample[1] ->> 'id') else r.cnt || ' devices' end,
            jsonb_build_object('count', r.cnt, 'sample', to_jsonb(r.sample)));
    end loop;
    return null;
end;
$$;

create or replace function public._audit_devices_del()
returns trigger
language plpgsql security definer set search_path = public
as $$
declare
    v_cnt int;
    v_ids jsonb;
begin
    select count(*)::int, to_jsonb((array_agg(public_id order by public_id))[1:10])
      into v_cnt, v_ids from old_rows;
    if v_cnt > 0 then
        perform public._audit('devices_deleted',
            case when v_cnt = 1 then v_ids ->> 0 else v_cnt || ' devices' end,
            jsonb_build_object('count', v_cnt, 'sample', v_ids));
    end if;
    return null;
end;
$$;

create or replace function public._audit_keys_ins()
returns trigger
language plpgsql security definer set search_path = public
as $$
declare
    v_cnt  int;
    v_days jsonb;
    v_note text;
    v_id   bigint;
    v_prev int;
begin
    select count(*)::int, to_jsonb(array_agg(distinct days)), max(note)
      into v_cnt, v_days, v_note from new_rows;
    if v_cnt = 0 then
        return null;
    end if;
    -- admin_generate_keys inserts one key per statement: merge them into one log row
    -- (same transaction => same now()).
    select l.id, (l.details ->> 'count')::int into v_id, v_prev
      from public.admin_audit l
     where l.action = 'keys_generated' and l.at = now()
     order by l.id desc limit 1;
    if v_id is not null then
        update public.admin_audit
           set target  = (v_prev + v_cnt) || ' keys',
               details = jsonb_build_object('count', v_prev + v_cnt, 'days', v_days, 'note', v_note)
         where id = v_id;
    else
        perform public._audit('keys_generated', v_cnt || ' keys',
            jsonb_build_object('count', v_cnt, 'days', v_days, 'note', v_note));
    end if;
    return null;
end;
$$;

create or replace function public._audit_keys_del()
returns trigger
language plpgsql security definer set search_path = public
as $$
declare
    v_cnt   int;
    v_codes jsonb;
begin
    select count(*)::int, to_jsonb((array_agg(code order by code))[1:10])
      into v_cnt, v_codes from old_rows;
    if v_cnt > 0 then
        perform public._audit('key_deleted',
            case when v_cnt = 1 then v_codes ->> 0 else v_cnt || ' keys' end,
            jsonb_build_object('count', v_cnt, 'codes', v_codes));
    end if;
    return null;
end;
$$;

create or replace function public._audit_keys_upd()
returns trigger
language plpgsql security definer set search_path = public
as $$
declare
    r record;
begin
    for r in
        select n.code, n.days, d.public_id
          from old_rows o
          join new_rows n using (code)
          left join public.devices d on d.device_id = n.redeemed_by
         where o.redeemed_by is null and n.redeemed_by is not null
    loop
        perform public._audit('key_redeemed', r.code,
            jsonb_build_object('days', r.days, 'device', r.public_id));
    end loop;
    return null;
end;
$$;

create or replace function public._audit_settings_upd()
returns trigger
language plpgsql security definer set search_path = public
as $$
begin
    if new.is_pro_free_for_all is distinct from old.is_pro_free_for_all then
        perform public._audit(
            case when new.is_pro_free_for_all then 'pro_for_all_on' else 'pro_for_all_off' end,
            '', '{}'::jsonb);
    end if;
    return null;
end;
$$;

create or replace function public._audit_ann()
returns trigger
language plpgsql security definer set search_path = public
as $$
begin
    if tg_op = 'INSERT' then
        perform public._audit('announcement_sent', new.title,
            jsonb_build_object('id', new.id, 'audience', new.audience, 'expires_at', new.expires_at));
    elsif old.is_active and not new.is_active then
        perform public._audit('announcement_ended', new.title, jsonb_build_object('id', new.id));
    end if;
    return null;
end;
$$;

drop trigger if exists devices_audit_upd  on public.devices;
drop trigger if exists devices_audit_del  on public.devices;
drop trigger if exists keys_audit_ins     on public.license_keys;
drop trigger if exists keys_audit_del     on public.license_keys;
drop trigger if exists keys_audit_upd     on public.license_keys;
drop trigger if exists settings_audit_upd on public.app_settings;
drop trigger if exists ann_audit          on public.announcements;

create trigger devices_audit_upd after update on public.devices
    referencing old table as old_rows new table as new_rows
    for each statement execute function public._audit_devices_upd();
create trigger devices_audit_del after delete on public.devices
    referencing old table as old_rows
    for each statement execute function public._audit_devices_del();
create trigger keys_audit_ins after insert on public.license_keys
    referencing new table as new_rows
    for each statement execute function public._audit_keys_ins();
create trigger keys_audit_del after delete on public.license_keys
    referencing old table as old_rows
    for each statement execute function public._audit_keys_del();
create trigger keys_audit_upd after update on public.license_keys
    referencing old table as old_rows new table as new_rows
    for each statement execute function public._audit_keys_upd();
create trigger settings_audit_upd after update on public.app_settings
    for each row execute function public._audit_settings_upd();
create trigger ann_audit after insert or update on public.announcements
    for each row execute function public._audit_ann();

-- A device that redeemed a key can now be deleted: the FK sets redeemed_by to NULL
-- (the guard used to undo that and block the delete). The redemption stays in redeemed_at.
create or replace function public.license_keys_guard()
returns trigger
language plpgsql security definer set search_path = public
as $$
begin
    new.code := old.code;
    new.days := old.days;
    new.created_at := old.created_at;
    if coalesce(current_setting('poolaim.redeem', true), '') <> 'on' then
        if new.redeemed_by is not null then
            new.redeemed_by := old.redeemed_by;
        end if;
        new.redeemed_at := old.redeemed_at;
    end if;
    return new;
end;
$$;

-- ---------------------------------------------------------------------
-- 3) device_heartbeat v3: + daily activity + current announcement
--    (new columns are ignored by older app versions)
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
    pro_for_all boolean, ann_id bigint, ann_title text, ann_body text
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

    insert into public.device_daily (day, device_id)
    values (public._stats_day(), v_id)
    on conflict do nothing;

    return query
        select d.public_id, d.user_name, d.is_active,
               d.is_active and (v_free or public._premium_now(d.is_premium, d.premium_until)),
               d.premium_until, d.allowed_features, now(),
               v_free,
               a.id, a.title, a.body
          from public.devices d
          left join lateral (
                select an.id, an.title, an.body
                  from public.announcements an
                 where an.is_active
                   and an.expires_at > now()
                   and (an.audience = 'all'
                        or (an.audience = 'pro'  and public._premium_now(d.is_premium, d.premium_until))
                        or (an.audience = 'free' and not public._premium_now(d.is_premium, d.premium_until)))
                 order by an.id desc
                 limit 1
          ) a on true
         where d.device_id = v_id;
end;
$$;

-- ---------------------------------------------------------------------
-- 4) Admin API
-- ---------------------------------------------------------------------
create or replace function public.admin_announce(
    p_title text, p_body text, p_audience text default 'all', p_days integer default 7
)
returns bigint
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_title text := btrim(regexp_replace(coalesce(p_title, ''), '[[:cntrl:]]', ' ', 'g'));
    v_body  text := btrim(regexp_replace(coalesce(p_body, ''), '[\x01-\x09\x0B-\x1F\x7F]', ' ', 'g'));
    v_aud   text := lower(btrim(coalesce(p_audience, 'all')));
    v_id    bigint;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if char_length(v_title) not between 1 and 80 then
        raise exception 'title must be 1..80 characters' using errcode = '22023';
    end if;
    if char_length(v_body) not between 1 and 600 then
        raise exception 'message must be 1..600 characters' using errcode = '22023';
    end if;
    if v_aud not in ('all', 'free', 'pro') then
        raise exception 'audience must be all, free or pro' using errcode = '22023';
    end if;
    if p_days is null or p_days not between 1 and 365 then
        raise exception 'days must be 1..365' using errcode = '22023';
    end if;
    insert into public.announcements (title, body, audience, expires_at)
    values (v_title, v_body, v_aud, now() + make_interval(days => p_days))
    returning id into v_id;
    return v_id;
end;
$$;

create or replace function public.admin_end_announcement(p_id bigint)
returns boolean
language plpgsql volatile security definer set search_path = public
as $$
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    update public.announcements set is_active = false where id = p_id and is_active;
    return found;
end;
$$;

create or replace function public.admin_list_announcements(p_limit integer default 20)
returns table (
    id bigint, title text, body text, audience text,
    created_at timestamptz, expires_at timestamptz, is_live boolean
)
language plpgsql stable security definer set search_path = public
as $$
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    return query
        select a.id, a.title, a.body, a.audience, a.created_at, a.expires_at,
               a.is_active and a.expires_at > now()
          from public.announcements a
         order by a.id desc
         limit least(greatest(coalesce(p_limit, 20), 1), 100);
end;
$$;

create or replace function public.admin_daily_stats(p_days integer default 30)
returns table (day date, active_devices integer, new_devices integer, keys_redeemed integer)
language plpgsql stable security definer set search_path = public
as $$
declare
    v_to   date := public._stats_day();
    v_from date;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_days is null or p_days not between 7 and 120 then
        raise exception 'days must be 7..120' using errcode = '22023';
    end if;
    v_from := v_to - (p_days - 1);
    return query
        with days as (
            select g::date as d from generate_series(v_from, v_to, interval '1 day') g
        ), act as (
            select dd.day as d, count(*)::int as n
              from public.device_daily dd where dd.day between v_from and v_to group by dd.day
        ), neu as (
            select (v.created_at at time zone 'Asia/Riyadh')::date as d, count(*)::int as n
              from public.devices v
             where v.created_at >= (v_from::timestamp at time zone 'Asia/Riyadh')
             group by 1
        ), red as (
            select (k.redeemed_at at time zone 'Asia/Riyadh')::date as d, count(*)::int as n
              from public.license_keys k
             where k.redeemed_at >= (v_from::timestamp at time zone 'Asia/Riyadh')
             group by 1
        )
        select days.d, coalesce(act.n, 0), coalesce(neu.n, 0), coalesce(red.n, 0)
          from days
          left join act on act.d = days.d
          left join neu on neu.d = days.d
          left join red on red.d = days.d
         order by days.d;
end;
$$;

create or replace function public.admin_audit_log(p_limit integer default 50, p_before_id bigint default null)
returns table (
    id bigint, at timestamptz, actor_kind text, actor_email text,
    action text, target text, details jsonb
)
language plpgsql stable security definer set search_path = public
as $$
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    return query
        select l.id, l.at, l.actor_kind, l.actor_email, l.action, l.target, l.details
          from public.admin_audit l
         where p_before_id is null or l.id < p_before_id
         order by l.id desc
         limit least(greatest(coalesce(p_limit, 50), 1), 200);
end;
$$;

-- retention: daily activity 120 days, audit log 1 year, ended announcements 1 year
create or replace function public._retention()
returns void
language plpgsql volatile security definer set search_path = public
as $$
begin
    delete from public.device_daily where day < public._stats_day() - 120;
    delete from public.admin_audit  where at < now() - interval '365 days';
    delete from public.announcements
     where (not is_active or expires_at < now()) and created_at < now() - interval '365 days';
end;
$$;

-- ---------------------------------------------------------------------
-- 5) Privileges
-- ---------------------------------------------------------------------
revoke all on function public._audit(text, text, jsonb)  from public, anon, authenticated;
revoke all on function public._audit_devices_upd()        from public, anon, authenticated;
revoke all on function public._audit_devices_del()        from public, anon, authenticated;
revoke all on function public._audit_keys_ins()           from public, anon, authenticated;
revoke all on function public._audit_keys_del()           from public, anon, authenticated;
revoke all on function public._audit_keys_upd()           from public, anon, authenticated;
revoke all on function public._audit_settings_upd()       from public, anon, authenticated;
revoke all on function public._audit_ann()                from public, anon, authenticated;
revoke all on function public._retention()                from public, anon, authenticated;
revoke all on function public.license_keys_guard()        from public, anon, authenticated;

revoke all on function public.device_heartbeat(text, text, text)               from public;
revoke all on function public.admin_announce(text, text, text, integer)        from public, anon;
revoke all on function public.admin_end_announcement(bigint)                   from public, anon;
revoke all on function public.admin_list_announcements(integer)                from public, anon;
revoke all on function public.admin_daily_stats(integer)                       from public, anon;
revoke all on function public.admin_audit_log(integer, bigint)                 from public, anon;

grant execute on function public.device_heartbeat(text, text, text)            to anon, authenticated;
grant execute on function public.admin_announce(text, text, text, integer)     to authenticated;
grant execute on function public.admin_end_announcement(bigint)                to authenticated;
grant execute on function public.admin_list_announcements(integer)             to authenticated;
grant execute on function public.admin_daily_stats(integer)                    to authenticated;
grant execute on function public.admin_audit_log(integer, bigint)              to authenticated;

-- ---------------------------------------------------------------------
-- 6) Daily retention job (only if pg_cron is enabled)
-- ---------------------------------------------------------------------
do $do$
begin
    if exists (select 1 from pg_extension where extname = 'pg_cron') then
        perform cron.schedule('poolaim_retention', '20 3 * * *', $c$ select public._retention(); $c$);
    end if;
end;
$do$;

notify pgrst, 'reload schema';

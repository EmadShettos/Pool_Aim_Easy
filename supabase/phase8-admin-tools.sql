-- =====================================================================
-- Pool Aim Easy - Phase 8: key hardening, per-device notes,
--                          bulk extend by filter, audit clear/undo
-- Run AFTER phase7 in: Supabase > SQL Editor > New query > Run
-- Safe to run more than once (idempotent).
-- =====================================================================

create extension if not exists pgcrypto;

-- ---------------------------------------------------------------------
-- 1) Key generator hardened to a CSPRNG with no modulo bias.
--    gen_random_bytes is cryptographically secure; (byte & 31) takes the
--    low 5 bits of a uniform byte -> each of the 32 alphabet chars is
--    equally likely. 32^16 = 1.2e24 possibilities; combined with the
--    5-try / 10-minute redeem lock, guessing a key is infeasible.
--    Keys exist ONLY when generated here (admin-only), so a key that was
--    never issued can never be redeemed.
-- ---------------------------------------------------------------------
create or replace function public._new_key_code()
returns text
language plpgsql volatile security definer set search_path = public
as $$
declare
    alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';  -- 32 chars, no I O 0 1
    raw      bytea := gen_random_bytes(16);
    out_code text  := '';
begin
    for i in 0..15 loop
        out_code := out_code || substr(alphabet, (get_byte(raw, i) & 31) + 1, 1);
    end loop;
    return out_code;
end;
$$;

revoke all on function public._new_key_code() from public, anon, authenticated;

-- ---------------------------------------------------------------------
-- 2) Per-device admin note: client channel + customer name.
--    Private to the admin; the app never sends or reads it.
-- ---------------------------------------------------------------------
alter table public.devices add column if not exists admin_note text not null default '';

-- The client must never change its own note. Add it to the fields the
-- guard freezes for non-trusted (app) writers.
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
            new.admin_note          := '';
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
            new.admin_note          := old.admin_note;
        end if;
    end if;
    return new;
end;
$$;
revoke all on function public.devices_guard() from public, anon, authenticated;

create or replace function public.admin_set_note(p_device_id text, p_note text)
returns boolean
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_id   text := upper(trim(coalesce(p_device_id, '')));
    v_note text := btrim(regexp_replace(coalesce(p_note, ''), '[\x01-\x09\x0B-\x1F\x7F]', ' ', 'g'));
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if char_length(v_note) > 200 then
        raise exception 'note must be at most 200 characters' using errcode = '22023';
    end if;
    update public.devices d set admin_note = v_note where d.device_id = v_id;
    return found;
end;
$$;
revoke all on function public.admin_set_note(text, text) from public, anon;
grant execute on function public.admin_set_note(text, text) to authenticated;

-- note changes are low-value for the audit log; keep them out of it on purpose.

-- ---------------------------------------------------------------------
-- 3) admin_search_devices v2: returns admin_note, and searches it too.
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
    is_online boolean, last_seen timestamptz, created_at timestamptz, admin_note text,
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
               d.last_seen, d.created_at, d.admin_note, now(),
               count(*) over ()
          from public.devices d
         where (
                 v_q = ''
                 or (v_alnum <> '' and replace(d.device_id, '-', '') like '%' || v_alnum || '%')
                 or (v_alnum ~ '^[0-9]{1,6}$' and d.public_id::text like v_alnum || '%')
                 or d.user_name ilike v_like
                 or d.admin_note ilike v_like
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
revoke all on function public.admin_search_devices(text, text, integer, integer) from public, anon;
grant execute on function public.admin_search_devices(text, text, integer, integer) to authenticated;

-- ---------------------------------------------------------------------
-- 4) Bulk extend the exact set the admin is viewing (search + filter).
--    Banned devices are skipped. Cumulative, server-time based.
-- ---------------------------------------------------------------------
create or replace function public.admin_extend_filtered(
    p_query text, p_filter text, p_days integer
)
returns integer
language plpgsql volatile security definer set search_path = public
as $$
#variable_conflict use_column
declare
    v_q      text := left(trim(coalesce(p_query, '')), 40);
    v_alnum  text := upper(regexp_replace(left(trim(coalesce(p_query, '')), 40), '[^0-9A-Za-z]', '', 'g'));
    v_like   text;
    v_filter text := lower(coalesce(p_filter, 'all'));
    v_cnt    integer;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_days is null or p_days < 1 or p_days > 3650 then
        raise exception 'days must be 1..3650' using errcode = '22023';
    end if;
    v_like := '%' || replace(replace(replace(v_q, '\', '\\'), '%', '\%'), '_', '\_') || '%';

    update public.devices d
       set premium_until = greatest(coalesce(d.premium_until, now()), now()) + make_interval(days => p_days)
     where d.is_active
       and (
             v_q = ''
             or (v_alnum <> '' and replace(d.device_id, '-', '') like '%' || v_alnum || '%')
             or (v_alnum ~ '^[0-9]{1,6}$' and d.public_id::text like v_alnum || '%')
             or d.user_name ilike v_like
             or d.admin_note ilike v_like
           )
       and (
             v_filter = 'all'
             or (v_filter = 'online' and d.last_seen >= now() - interval '3 minutes')
             or (v_filter = 'pro'    and public._premium_now(d.is_premium, d.premium_until))
             or (v_filter = 'free'   and not public._premium_now(d.is_premium, d.premium_until))
             or (v_filter = 'banned' and false)  -- never extend banned devices
           );
    get diagnostics v_cnt = row_count;
    return v_cnt;
end;
$$;
revoke all on function public.admin_extend_filtered(text, text, integer) from public, anon;
grant execute on function public.admin_extend_filtered(text, text, integer) to authenticated;

-- ---------------------------------------------------------------------
-- 5) Audit log management: delete / clear with a recoverable trash bin.
--    Deleted rows move to a trash table and can be restored for a short
--    window; a daily job purges trash older than 1 day.
-- ---------------------------------------------------------------------
create table if not exists public.admin_audit_trash (
    id          bigint not null,
    at          timestamptz not null,
    actor_kind  text not null,
    actor_id    uuid,
    actor_email text,
    action      text not null,
    target      text not null default '',
    details     jsonb not null default '{}'::jsonb,
    batch       uuid not null,
    deleted_at  timestamptz not null default now(),
    primary key (batch, id)
);
create index if not exists admin_audit_trash_time_idx on public.admin_audit_trash (deleted_at);

alter table public.admin_audit_trash enable row level security;
revoke all on public.admin_audit_trash from public, anon, authenticated;

-- move a set of audit rows to trash, return the batch token + count
create or replace function public.admin_audit_delete(p_ids bigint[])
returns table (batch uuid, moved integer)
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_batch uuid := gen_random_uuid();
    v_cnt   integer;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_ids is null or array_length(p_ids, 1) is null then
        return query select v_batch, 0; return;
    end if;
    with moved as (
        delete from public.admin_audit l where l.id = any (p_ids) returning l.*
    ), ins as (
        insert into public.admin_audit_trash (id, at, actor_kind, actor_id, actor_email, action, target, details, batch)
        select m.id, m.at, m.actor_kind, m.actor_id, m.actor_email, m.action, m.target, m.details, v_batch
          from moved m
        returning 1
    )
    select count(*)::int into v_cnt from ins;
    return query select v_batch, v_cnt;
end;
$$;

-- clear by age: 'all' | 'day' | 'week' | 'month' | 'year' (older than that window; 'all' = everything)
create or replace function public.admin_audit_clear(p_scope text)
returns table (batch uuid, moved integer)
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_batch  uuid := gen_random_uuid();
    v_cutoff timestamptz;
    v_scope  text := lower(btrim(coalesce(p_scope, '')));
    v_cnt    integer;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    v_cutoff := case v_scope
        when 'all'   then 'infinity'::timestamptz
        when 'day'   then now() - interval '1 day'
        when 'week'  then now() - interval '7 days'
        when 'month' then now() - interval '30 days'
        when 'year'  then now() - interval '365 days'
        else null
    end;
    if v_cutoff is null then
        raise exception 'scope must be all, day, week, month or year' using errcode = '22023';
    end if;
    with moved as (
        delete from public.admin_audit l where l.at < v_cutoff returning l.*
    ), ins as (
        insert into public.admin_audit_trash (id, at, actor_kind, actor_id, actor_email, action, target, details, batch)
        select m.id, m.at, m.actor_kind, m.actor_id, m.actor_email, m.action, m.target, m.details, v_batch
          from moved m
        returning 1
    )
    select count(*)::int into v_cnt from ins;
    return query select v_batch, v_cnt;
end;
$$;

-- restore a batch from trash back into the live log
create or replace function public.admin_audit_restore(p_batch uuid)
returns integer
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_cnt integer;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    with back as (
        delete from public.admin_audit_trash t where t.batch = p_batch returning t.*
    ), ins as (
        insert into public.admin_audit (id, at, actor_kind, actor_id, actor_email, action, target, details)
        overriding system value
        select b.id, b.at, b.actor_kind, b.actor_id, b.actor_email, b.action, b.target, b.details
          from back b
        on conflict (id) do nothing
        returning 1
    )
    select count(*)::int into v_cnt from ins;
    -- keep the identity sequence ahead of any restored id
    perform setval(pg_get_serial_sequence('public.admin_audit', 'id'),
                   greatest((select max(id) from public.admin_audit), 1));
    return v_cnt;
end;
$$;

revoke all on function public.admin_audit_delete(bigint[]) from public, anon;
revoke all on function public.admin_audit_clear(text)      from public, anon;
revoke all on function public.admin_audit_restore(uuid)    from public, anon;
grant execute on function public.admin_audit_delete(bigint[]) to authenticated;
grant execute on function public.admin_audit_clear(text)      to authenticated;
grant execute on function public.admin_audit_restore(uuid)    to authenticated;

-- extend retention to purge the audit trash after 1 day
create or replace function public._retention()
returns void
language plpgsql volatile security definer set search_path = public
as $$
begin
    delete from public.device_daily where day < public._stats_day() - 120;
    delete from public.admin_audit  where at < now() - interval '365 days';
    delete from public.admin_audit_trash where deleted_at < now() - interval '1 day';
    delete from public.announcements
     where (not is_active or expires_at < now()) and created_at < now() - interval '365 days';
end;
$$;
revoke all on function public._retention() from public, anon, authenticated;

notify pgrst, 'reload schema';

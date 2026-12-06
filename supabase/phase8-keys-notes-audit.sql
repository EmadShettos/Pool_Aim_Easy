-- =====================================================================
-- Pool Aim Easy - Phase 8:
--   * harden license-key generation (explicit cryptographic randomness)
--   * per-device note (customer source + name)
--   * audit-log management: soft-delete (single / selection / time scope) + undo
-- Run AFTER phase7 in: Supabase > SQL Editor > New query > Run
-- Safe to run more than once (idempotent).
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) Key generation: 16 chars from a 32-symbol alphabet, drawn from one
--    cryptographically strong 16-byte value (gen_random_uuid uses the OS
--    CSPRNG). 256 % 32 = 0, so the mapping is perfectly unbiased.
--    Keys are only ever created here (admin-only, via admin_generate_keys),
--    and redemption validates against the table, so a key made outside the
--    dashboard is worthless. Brute force is stopped by the ~1.2e24 keyspace
--    plus the per-device 5-try / 10-minute lockout in redeem_key.
-- ---------------------------------------------------------------------
create or replace function public._new_key_code()
returns text
language plpgsql volatile security definer set search_path = public
as $$
declare
    alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';   -- 32 حرفاً (بلا I O 0 1)
    bytes    bytea := decode(replace(gen_random_uuid()::text, '-', ''), 'hex');  -- 16 بايت عشوائية تشفيرية
    out_code text  := '';
    i        int;
begin
    for i in 0..15 loop
        out_code := out_code || substr(alphabet, (get_byte(bytes, i) % 32) + 1, 1);
    end loop;
    return out_code;
end;
$$;
revoke all on function public._new_key_code() from public, anon, authenticated;

-- ---------------------------------------------------------------------
-- 2) Per-device note (set only from the dashboard; never by the app)
-- ---------------------------------------------------------------------
alter table public.devices add column if not exists note text not null default '';
alter table public.devices drop constraint if exists devices_note_len;
alter table public.devices add constraint devices_note_len check (char_length(note) <= 120);

-- guard: the app (untrusted) can never set or change the note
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
            new.note                := '';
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
            new.note                := old.note;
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
    v_note text := left(btrim(regexp_replace(coalesce(p_note, ''), '[[:cntrl:]]', ' ', 'g')), 120);
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if v_id !~ '^[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$' then
        raise exception 'invalid device id' using errcode = '22023';
    end if;
    update public.devices d set note = v_note where d.device_id = v_id;
    return found;
end;
$$;
revoke all on function public.admin_set_note(text, text) from public, anon;
grant execute on function public.admin_set_note(text, text) to authenticated;

-- add note to the device search output (return type changes -> drop first)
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
    is_online boolean, last_seen timestamptz, created_at timestamptz, note text,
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
               d.last_seen, d.created_at, d.note, now(),
               count(*) over ()
          from public.devices d
         where (
                 v_q = ''
                 or (v_alnum <> '' and replace(d.device_id, '-', '') like '%' || v_alnum || '%')
                 or (v_alnum ~ '^[0-9]{1,6}$' and d.public_id::text like v_alnum || '%')
                 or d.user_name ilike v_like
                 or d.note ilike v_like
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
-- 3) Audit-log management: soft-delete with undo
--    Hiding only stamps rows; a daily job purges hidden rows after 7 days,
--    so "restore" always works within that window. Hiding/unhiding are log
--    housekeeping and are never themselves written to the log.
-- ---------------------------------------------------------------------
alter table public.admin_audit add column if not exists deleted_at timestamptz;
alter table public.admin_audit add column if not exists del_batch  uuid;
create index if not exists admin_audit_live_idx on public.admin_audit (id desc) where deleted_at is null;

-- audit log reader: only live rows
create or replace function public.admin_audit_log(
    p_limit     integer default 50,
    p_before_id bigint  default null,
    p_group     text    default 'all'
)
returns table (
    id bigint, at timestamptz, actor_kind text, actor_email text,
    action text, target text, details jsonb
)
language plpgsql stable security definer set search_path = public
as $$
declare
    v_actions text[];
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    v_actions := case lower(coalesce(p_group, 'all'))
        when 'all'  then null
        when 'subs' then array['pro_extended', 'pro_revoked', 'features_changed', 'pro_for_all_on', 'pro_for_all_off']
        when 'keys' then array['keys_generated', 'key_deleted', 'key_redeemed']
        when 'bans' then array['device_banned', 'device_unbanned', 'devices_deleted']
        when 'ann'  then array['announcement_sent', 'announcement_ended']
        else array['__invalid__']
    end;
    if v_actions = array['__invalid__'] then
        raise exception 'group must be all, subs, keys, bans or ann' using errcode = '22023';
    end if;
    return query
        select l.id, l.at, l.actor_kind, l.actor_email, l.action, l.target, l.details
          from public.admin_audit l
         where l.deleted_at is null
           and (p_before_id is null or l.id < p_before_id)
           and (v_actions is null or l.action = any (v_actions))
         order by l.id desc
         limit least(greatest(coalesce(p_limit, 50), 1), 200);
end;
$$;

-- live count (for the "N operations" label; respects the category filter)
create or replace function public.admin_audit_count(p_group text default 'all')
returns integer
language plpgsql stable security definer set search_path = public
as $$
declare
    v_actions text[];
    v_n int;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    v_actions := case lower(coalesce(p_group, 'all'))
        when 'all'  then null
        when 'subs' then array['pro_extended', 'pro_revoked', 'features_changed', 'pro_for_all_on', 'pro_for_all_off']
        when 'keys' then array['keys_generated', 'key_deleted', 'key_redeemed']
        when 'bans' then array['device_banned', 'device_unbanned', 'devices_deleted']
        when 'ann'  then array['announcement_sent', 'announcement_ended']
        else array['__invalid__']
    end;
    if v_actions = array['__invalid__'] then
        raise exception 'group must be all, subs, keys, bans or ann' using errcode = '22023';
    end if;
    select count(*)::int into v_n
      from public.admin_audit l
     where l.deleted_at is null and (v_actions is null or l.action = any (v_actions));
    return v_n;
end;
$$;

-- hide specific entries; returns the batch id (for undo) and how many were hidden
create or replace function public.admin_audit_hide(p_ids bigint[])
returns table (batch uuid, hidden integer)
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_batch uuid := gen_random_uuid();
    v_n int;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if p_ids is null or array_length(p_ids, 1) is null then
        return query select v_batch, 0; return;
    end if;
    if array_length(p_ids, 1) > 500 then
        raise exception 'too many ids (max 500)' using errcode = '22023';
    end if;
    update public.admin_audit l
       set deleted_at = now(), del_batch = v_batch
     where l.id = any (p_ids) and l.deleted_at is null;
    get diagnostics v_n = row_count;
    return query select v_batch, v_n;
end;
$$;

-- hide by time scope: all | day | week | month | year
create or replace function public.admin_audit_hide_scope(p_scope text)
returns table (batch uuid, hidden integer)
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_batch uuid := gen_random_uuid();
    v_scope text := lower(btrim(coalesce(p_scope, '')));
    v_from  timestamptz;
    v_n int;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    v_from := case v_scope
        when 'all'   then '-infinity'::timestamptz
        when 'day'   then now() - interval '1 day'
        when 'week'  then now() - interval '7 days'
        when 'month' then now() - interval '30 days'
        when 'year'  then now() - interval '365 days'
        else null
    end;
    if v_from is null then
        raise exception 'scope must be all, day, week, month or year' using errcode = '22023';
    end if;
    update public.admin_audit l
       set deleted_at = now(), del_batch = v_batch
     where l.deleted_at is null and l.at >= v_from;
    get diagnostics v_n = row_count;
    return query select v_batch, v_n;
end;
$$;

-- undo a hide operation by its batch id
create or replace function public.admin_audit_unhide(p_batch uuid)
returns integer
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_n int;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    update public.admin_audit l
       set deleted_at = null, del_batch = null
     where l.del_batch = p_batch;
    get diagnostics v_n = row_count;
    return v_n;
end;
$$;

revoke all on function public.admin_audit_count(text)       from public, anon;
revoke all on function public.admin_audit_hide(bigint[])    from public, anon;
revoke all on function public.admin_audit_hide_scope(text)  from public, anon;
revoke all on function public.admin_audit_unhide(uuid)      from public, anon;
grant execute on function public.admin_audit_count(text)      to authenticated;
grant execute on function public.admin_audit_hide(bigint[])   to authenticated;
grant execute on function public.admin_audit_hide_scope(text) to authenticated;
grant execute on function public.admin_audit_unhide(uuid)     to authenticated;

-- retention: purge soft-deleted audit rows after 7 days (restore window)
create or replace function public._retention()
returns void
language plpgsql volatile security definer set search_path = public
as $$
begin
    delete from public.device_daily where day < public._stats_day() - 120;
    delete from public.admin_audit  where deleted_at is not null and deleted_at < now() - interval '7 days';
    delete from public.admin_audit  where at < now() - interval '365 days';
    delete from public.announcements
     where (not is_active or expires_at < now()) and created_at < now() - interval '365 days';
end;
$$;
revoke all on function public._retention() from public, anon, authenticated;

notify pgrst, 'reload schema';

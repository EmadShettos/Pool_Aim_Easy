-- =====================================================================
-- Pool Aim Easy - Phase 9: bulk "add days" to the devices shown in the
-- dashboard search (same search text + same filter chip).
-- Run AFTER phase8 in: Supabase > SQL Editor > New query > Run
-- Safe to run more than once (idempotent).
--
-- Rules:
--   * matches EXACTLY what the device list shows (one shared matcher)
--   * banned devices are never extended
--   * must be narrowed: a search text or a filter other than "all"
--     (for everyone, use the existing "add days to all")
--   * at most 1000 devices per operation
--   * days 1..3650, added on top of the remaining time (server clock)
--   * logged automatically in the audit log as one "pro_extended" row
-- =====================================================================

-- 1) one matcher for both the list and the bulk extend
create or replace function public._filtered_device_ids(p_query text, p_filter text)
returns setof text
language plpgsql stable security definer set search_path = public
as $$
declare
    v_q      text := left(trim(coalesce(p_query, '')), 40);
    v_alnum  text := upper(regexp_replace(left(trim(coalesce(p_query, '')), 40), '[^0-9A-Za-z]', '', 'g'));
    v_like   text;
    v_filter text := lower(coalesce(p_filter, 'all'));
begin
    v_like := '%' || replace(replace(replace(v_q, '\', '\\'), '%', '\%'), '_', '\_') || '%';
    return query
        select d.device_id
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
               );
end;
$$;
revoke all on function public._filtered_device_ids(text, text) from public, anon, authenticated;

-- 2) device list now uses the shared matcher (same output as phase 8)
create or replace function public.admin_search_devices(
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
    v_limit  int := least(greatest(coalesce(p_limit, 50), 1), 200);
    v_offset int := greatest(coalesce(p_offset, 0), 0);
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    return query
        select d.device_id, d.public_id, d.user_name, d.platform, d.app_version,
               d.is_active, d.is_premium, d.premium_until,
               public._premium_now(d.is_premium, d.premium_until),
               d.last_seen >= now() - interval '3 minutes',
               d.last_seen, d.created_at, d.note, now(),
               count(*) over ()
          from public.devices d
         where d.device_id in (select public._filtered_device_ids(p_query, p_filter))
         order by d.last_seen desc, d.device_id
         limit v_limit offset v_offset;
end;
$$;
revoke all on function public.admin_search_devices(text, text, integer, integer) from public, anon;
grant execute on function public.admin_search_devices(text, text, integer, integer) to authenticated;

-- 3) shared validation: narrowed search required
create or replace function public._extend_filtered_check(p_query text, p_filter text)
returns void
language plpgsql stable security definer set search_path = public
as $$
begin
    if trim(coalesce(p_query, '')) = '' and lower(coalesce(p_filter, 'all')) = 'all' then
        raise exception 'narrow the list first (search or filter); for everyone use add days to all'
            using errcode = '22023';
    end if;
    if lower(coalesce(p_filter, 'all')) not in ('all', 'online', 'pro', 'free', 'banned') then
        raise exception 'filter must be all, online, pro, free or banned' using errcode = '22023';
    end if;
end;
$$;
revoke all on function public._extend_filtered_check(text, text) from public, anon, authenticated;

-- 4) preview: how many devices would be extended (banned excluded)
create or replace function public.admin_extend_filtered_count(p_query text, p_filter text)
returns integer
language plpgsql stable security definer set search_path = public
as $$
declare
    v_n int;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    perform public._extend_filtered_check(p_query, p_filter);
    select count(*)::int into v_n
      from public.devices d
     where d.is_active
       and d.device_id in (select public._filtered_device_ids(p_query, p_filter));
    return v_n;
end;
$$;

-- 5) extend
create or replace function public.admin_extend_filtered(p_query text, p_filter text, p_days integer)
returns integer
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_n int;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    perform public._extend_filtered_check(p_query, p_filter);
    if p_days is null or p_days < 1 or p_days > 3650 then
        raise exception 'days must be 1..3650' using errcode = '22023';
    end if;
    select count(*)::int into v_n
      from public.devices d
     where d.is_active
       and d.device_id in (select public._filtered_device_ids(p_query, p_filter));
    if v_n > 1000 then
        raise exception 'too many devices (%), max 1000: narrow the search', v_n using errcode = '22023';
    end if;

    update public.devices as d
       set premium_until = greatest(coalesce(d.premium_until, now()), now())
                           + make_interval(days => p_days)
     where d.is_active
       and d.device_id in (select public._filtered_device_ids(p_query, p_filter));
    get diagnostics v_n = row_count;
    return v_n;
end;
$$;

revoke all on function public.admin_extend_filtered_count(text, text)    from public, anon;
revoke all on function public.admin_extend_filtered(text, text, integer) from public, anon;
grant execute on function public.admin_extend_filtered_count(text, text)    to authenticated;
grant execute on function public.admin_extend_filtered(text, text, integer) to authenticated;

notify pgrst, 'reload schema';

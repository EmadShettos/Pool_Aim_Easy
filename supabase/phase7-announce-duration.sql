-- =====================================================================
-- Pool Aim Easy - Phase 7: announcement duration in days/hours/minutes,
--                          audit log filtering by category
-- Run AFTER phase6 in: Supabase > SQL Editor > New query > Run
-- Safe to run more than once (idempotent).
-- =====================================================================

-- 1) admin_announce: duration = days + hours + minutes (5 minutes .. 365 days).
--    Calls that send only p_days keep working.
drop function if exists public.admin_announce(text, text, text, integer);
drop function if exists public.admin_announce(text, text, text, integer, integer, integer);

create function public.admin_announce(
    p_title    text,
    p_body     text,
    p_audience text    default 'all',
    p_days     integer default 0,
    p_hours    integer default 0,
    p_minutes  integer default 0
)
returns bigint
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_title text := btrim(regexp_replace(coalesce(p_title, ''), '[[:cntrl:]]', ' ', 'g'));
    v_body  text := btrim(regexp_replace(coalesce(p_body, ''), '[\x01-\x09\x0B-\x1F\x7F]', ' ', 'g'));
    v_aud   text := lower(btrim(coalesce(p_audience, 'all')));
    v_d     integer := coalesce(p_days, 0);
    v_h     integer := coalesce(p_hours, 0);
    v_m     integer := coalesce(p_minutes, 0);
    v_total integer;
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
    if v_d not between 0 and 365 or v_h not between 0 and 23 or v_m not between 0 and 59 then
        raise exception 'duration must be days 0..365, hours 0..23, minutes 0..59' using errcode = '22023';
    end if;
    v_total := v_d * 1440 + v_h * 60 + v_m;
    if v_total not between 5 and 525600 then
        raise exception 'duration must be between 5 minutes and 365 days' using errcode = '22023';
    end if;
    insert into public.announcements (title, body, audience, expires_at)
    values (v_title, v_body, v_aud, now() + make_interval(mins => v_total))
    returning id into v_id;
    return v_id;
end;
$$;

-- 2) admin_audit_log: optional category filter (calls without p_group keep working)
drop function if exists public.admin_audit_log(integer, bigint);
drop function if exists public.admin_audit_log(integer, bigint, text);

create function public.admin_audit_log(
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
         where (p_before_id is null or l.id < p_before_id)
           and (v_actions is null or l.action = any (v_actions))
         order by l.id desc
         limit least(greatest(coalesce(p_limit, 50), 1), 200);
end;
$$;

revoke all on function public.admin_announce(text, text, text, integer, integer, integer) from public, anon;
revoke all on function public.admin_audit_log(integer, bigint, text)                      from public, anon;
grant execute on function public.admin_announce(text, text, text, integer, integer, integer) to authenticated;
grant execute on function public.admin_audit_log(integer, bigint, text)                      to authenticated;

notify pgrst, 'reload schema';

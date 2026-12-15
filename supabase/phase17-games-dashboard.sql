-- =====================================================================
-- Phase 17: التحكم في «الألعاب المدعومة بالتنبؤ التلقائي (شيتو)» من لوحة التحكم أيضاً
-- دالة داخلية واحدة للحفظ يستخدمها البوت واللوحة معاً: نفس التحقق ونفس السجل.
-- اللوحة: المدير المسجّل فقط (_is_trusted). البوت: مدير البوت فقط (_bot_require_admin).
-- آمن للتشغيل أكثر من مرة.
-- =====================================================================

create or replace function public._game_save(p_game text, p_versions jsonb, p_enabled boolean, p_by text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    v_list text[];
    v_row  public.supported_games%rowtype;
    v_bad  text;
begin
    select * into v_row from public.supported_games where id = p_game for update;
    if not found then
        raise exception 'game not found' using errcode = '22023';
    end if;
    if p_versions is not null then
        if jsonb_typeof(p_versions) <> 'array' then
            raise exception 'bad versions' using errcode = '22023';
        end if;
        select string_agg(x, ', ') into v_bad
          from jsonb_array_elements_text(p_versions) x
         where x !~ '^(\*|[0-9]{1,4}(\.([0-9]{1,6}|\*)){0,3})$' or x ~ '\*.';
        if v_bad is not null then
            raise exception 'bad version: %', left(v_bad, 60) using errcode = '22023';
        end if;
        select coalesce(array_agg(x order by ord), '{}') into v_list
          from (select x, min(ord) as ord
                  from jsonb_array_elements_text(p_versions) with ordinality as t(x, ord)
                 group by x) s;
        if cardinality(v_list) > 20 then
            raise exception 'too many versions' using errcode = '22023';
        end if;
    end if;
    update public.supported_games
       set versions = coalesce(v_list, versions),
           enabled = coalesce(p_enabled, enabled),
           updated_at = now(),
           updated_by = left(p_by, 60)
     where id = p_game
    returning * into v_row;
    perform public._audit('game_versions', p_game,
        jsonb_build_object('by', left(p_by, 60), 'enabled', v_row.enabled, 'versions', to_jsonb(v_row.versions)));
    return jsonb_build_object('id', v_row.id, 'name', v_row.name, 'enabled', v_row.enabled,
                              'versions', to_jsonb(v_row.versions), 'updated_at', v_row.updated_at, 'updated_by', v_row.updated_by);
end;
$$;

-- البوت: نفس التوقيع السابق، صار يستدعي الدالة المشتركة
create or replace function public.bot_admin_game_save(p_admin bigint, p_game text, p_versions jsonb, p_enabled boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
begin
    perform public._bot_require_admin(p_admin);
    return public._game_save(p_game, p_versions, p_enabled, 'admin:' || p_admin);
end;
$$;

-- اللوحة: القراءة مع وقت آخر تعديل ومن عدّله
create or replace function public.admin_games()
returns jsonb language plpgsql stable security definer set search_path = public as $$
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    return (select coalesce(jsonb_agg(jsonb_build_object(
                'id', g.id, 'name', g.name, 'enabled', g.enabled, 'versions', to_jsonb(g.versions),
                'updated_at', g.updated_at, 'updated_by', g.updated_by) order by g.id), '[]'::jsonb)
              from public.supported_games g);
end;
$$;

-- اللوحة: الحفظ
create or replace function public.admin_game_save(p_game text, p_versions jsonb, p_enabled boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    return public._game_save(p_game, p_versions, p_enabled, 'dashboard');
end;
$$;

revoke all on function public._game_save(text, jsonb, boolean, text) from public, anon, authenticated;
revoke all on function public.bot_admin_game_save(bigint, text, jsonb, boolean) from public, anon, authenticated;
grant execute on function public.bot_admin_game_save(bigint, text, jsonb, boolean) to service_role;
revoke all on function public.admin_games() from public, anon;
revoke all on function public.admin_game_save(text, jsonb, boolean) from public, anon;
grant execute on function public.admin_games() to authenticated, service_role;
grant execute on function public.admin_game_save(text, jsonb, boolean) to authenticated, service_role;

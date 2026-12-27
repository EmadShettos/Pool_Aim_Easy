-- =====================================================================
-- Phase 16: الألعاب المدعومة وإصداراتها (زر اللعبة في الشاشة الرئيسية)
-- التطبيق يقرأ القائمة (قراءة فقط) ليقرّر هل زر اللعبة مفعّل أم مطفأ.
-- التعديل للمدير فقط من البوت (⚙️ الإعدادات ← 🎮 الألعاب المدعومة)، وكل تعديل يُسجَّل.
-- صيغة الإصدار: 56.36.3 (مطابق تماماً) أو 56.* أو 56.36.* (أي إصدار يبدأ بذلك) أو * (أي إصدار).
-- آمن للتشغيل أكثر من مرة.
-- =====================================================================

create table if not exists public.supported_games (
    id          text primary key check (id ~ '^[a-z0-9]{2,12}$'),
    name        text not null check (length(name) between 1 and 40),
    enabled     boolean not null default true,
    versions    text[] not null default '{}'
                check (cardinality(versions) <= 20),
    updated_at  timestamptz not null default now(),
    updated_by  text
);

alter table public.supported_games enable row level security;
revoke all on public.supported_games from public, anon, authenticated;

insert into public.supported_games (id, name, enabled, versions, updated_by)
values ('8bp', '8 Ball Pool', true, array['56.*'], 'migration')
on conflict (id) do nothing;

-- قائمة عامة يقرؤها التطبيق: لا تحتوي إلا ما يلزم لتفعيل الزر.
create or replace function public.get_supported_games()
returns jsonb language sql stable security definer set search_path = public as $$
    select coalesce(jsonb_agg(jsonb_build_object(
               'id', g.id, 'name', g.name, 'enabled', g.enabled, 'versions', to_jsonb(g.versions))
               order by g.id), '[]'::jsonb)
      from public.supported_games g;
$$;

-- تعديل المدير: p_versions (مصفوفة JSON) و/أو p_enabled. ما يُرسل null يبقى كما هو.
create or replace function public.bot_admin_game_save(p_admin bigint, p_game text, p_versions jsonb, p_enabled boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    v_list text[];
    v_row  public.supported_games%rowtype;
    v_bad  text;
begin
    perform public._bot_require_admin(p_admin);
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
           updated_by = 'admin:' || p_admin
     where id = p_game
    returning * into v_row;
    perform public._audit('game_versions', p_game,
        jsonb_build_object('by', 'admin:' || p_admin, 'enabled', v_row.enabled, 'versions', to_jsonb(v_row.versions)));
    return jsonb_build_object('id', v_row.id, 'name', v_row.name, 'enabled', v_row.enabled, 'versions', to_jsonb(v_row.versions));
end;
$$;

revoke all on function public.get_supported_games() from public;
grant execute on function public.get_supported_games() to anon, authenticated, service_role;
revoke all on function public.bot_admin_game_save(bigint, text, jsonb, boolean) from public, anon, authenticated;
grant execute on function public.bot_admin_game_save(bigint, text, jsonb, boolean) to service_role;

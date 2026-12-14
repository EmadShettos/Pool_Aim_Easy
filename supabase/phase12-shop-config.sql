-- =====================================================================
-- Phase 12: إعدادات المتجر الموحّدة (Pool Aim Easy)
-- ---------------------------------------------------------------------
-- مصدر واحد للأسعار والباقات وأكواد الخصم ووسائل الدفع وروابط التواصل ونصوص البوت.
-- - الموقع يقرأ الجزء العام عبر get_shop_config() (قراءة فقط).
-- - البوت يقرأ كل الإعدادات، والمدير يعدّلها من لوحة البوت فقط (bot_admin_*).
-- - كل قيمة تُفحص بصرامة قبل الحفظ، وكل تعديل يُسجَّل في السجل ويمكن التراجع عنه.
-- - الطلبات المفتوحة تحتفظ بسعرها؛ أي تعديل يطبَّق على الطلبات الجديدة فقط.
-- يتطلب Phase 11. آمن لإعادة التشغيل.
-- =====================================================================

create table if not exists public.shop_config (
    key        text primary key check (key in ('plans', 'custom', 'discounts', 'methods', 'links', 'texts')),
    value      jsonb not null,
    updated_at timestamptz not null default now(),
    updated_by text not null default ''
);

create table if not exists public.shop_config_history (
    id         bigint generated always as identity primary key,
    key        text not null,
    old_value  jsonb,
    new_value  jsonb,
    changed_by text not null default '',
    changed_at timestamptz not null default now()
);
create index if not exists shop_config_history_key_idx on public.shop_config_history (key, id desc);

alter table public.shop_config         enable row level security;
alter table public.shop_config_history enable row level security;
revoke all on public.shop_config, public.shop_config_history from public, anon, authenticated;

-- ---------- أدوات الفحص ----------
create or replace function public._shop_fail(p_msg text)
returns void language plpgsql immutable set search_path = public as $$
begin
    raise exception 'invalid config: %', p_msg using errcode = '22023';
end;
$$;

-- رقم صحيح ضمن مدى
create or replace function public._shop_int(p_v jsonb, p_lo int, p_hi int, p_name text)
returns int language plpgsql immutable set search_path = public as $$
declare
    n numeric;
begin
    if p_v is null or jsonb_typeof(p_v) <> 'number' then
        perform public._shop_fail(p_name || ' must be a number');
    end if;
    n := (p_v #>> '{}')::numeric;
    if n <> trunc(n) or n < p_lo or n > p_hi then
        perform public._shop_fail(p_name || ' must be a whole number between ' || p_lo || ' and ' || p_hi);
    end if;
    return n::int;
end;
$$;

-- مبلغ بالدولار (حتى سنتين)
create or replace function public._shop_money(p_v jsonb, p_hi numeric, p_name text)
returns numeric language plpgsql immutable set search_path = public as $$
declare
    n numeric;
begin
    if p_v is null or jsonb_typeof(p_v) <> 'number' then
        perform public._shop_fail(p_name || ' must be a number');
    end if;
    n := (p_v #>> '{}')::numeric;
    if n < 0 or n > p_hi or n <> round(n, 2) then
        perform public._shop_fail(p_name || ' must be between 0 and ' || p_hi || ' with at most 2 decimals');
    end if;
    return n;
end;
$$;

create or replace function public._shop_bool(p_v jsonb, p_default boolean)
returns boolean language plpgsql immutable set search_path = public as $$
begin
    if p_v is null or jsonb_typeof(p_v) = 'null' then
        return p_default;
    end if;
    if jsonb_typeof(p_v) <> 'boolean' then
        perform public._shop_fail('flag must be true or false');
    end if;
    return (p_v #>> '{}')::boolean;
end;
$$;

-- نص بطول محدود وبدون أحرف تحكم أو وسوم HTML
create or replace function public._shop_text(p_v jsonb, p_min int, p_max int, p_name text, p_multiline boolean default false)
returns text language plpgsql immutable set search_path = public as $$
declare
    s text;
begin
    if p_v is null or jsonb_typeof(p_v) = 'null' then
        s := '';
    elsif jsonb_typeof(p_v) <> 'string' then
        perform public._shop_fail(p_name || ' must be text');
    else
        s := btrim(p_v #>> '{}');
    end if;
    if length(s) < p_min or length(s) > p_max then
        perform public._shop_fail(p_name || ' length must be ' || p_min || '..' || p_max);
    end if;
    if (not p_multiline and s ~ '[\x01-\x1f\x7f]') or (p_multiline and s ~ '[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]') then
        perform public._shop_fail(p_name || ' contains control characters');
    end if;
    if s ~ '[<>]' then
        perform public._shop_fail(p_name || ' must not contain < or >');
    end if;
    return s;
end;
$$;

-- يفحص قيمة إعداد ويعيدها بصيغة موحّدة (أو يرفضها برسالة واضحة)
create or replace function public._shop_check(p_key text, p_value jsonb)
returns jsonb language plpgsql immutable set search_path = public as $$
declare
    e        jsonb;
    k        text;
    v        jsonb;
    ids      text[] := '{}';
    out      jsonb := '[]'::jsonb;
    obj      jsonb := '{}'::jsonb;
    v_id     text;
    v_usd    numeric;
    v_hidden boolean;
    v_any    boolean := false;
    v_min    int;
    v_max    int;
    v_ar     text;
    v_en     text;
    v_link   text;
    v_n      int := 0;
begin
    if p_value is null then
        perform public._shop_fail('value is required');
    end if;

    if p_key = 'plans' then
        if jsonb_typeof(p_value) <> 'array' or jsonb_array_length(p_value) not between 1 and 10 then
            perform public._shop_fail('plans must be a list of 1..10 plans');
        end if;
        for e in select * from jsonb_array_elements(p_value) loop
            if jsonb_typeof(e) <> 'object' then
                perform public._shop_fail('each plan must be an object');
            end if;
            v_id := e ->> 'id';
            if v_id is null or v_id not in ('day', 'week', 'month', 'm3', 'm6', 'year') or v_id = any (ids) then
                perform public._shop_fail('unknown or duplicate plan id');
            end if;
            ids := ids || v_id;
            v_usd := public._shop_money(e -> 'usd', 1000, 'price');
            v_hidden := public._shop_bool(e -> 'hidden', false);
            if not v_hidden and v_usd <= 0 then
                perform public._shop_fail('a visible plan needs a price above 0');
            end if;
            if not v_hidden then
                v_any := true;
            end if;
            out := out || jsonb_build_array(jsonb_build_object(
                'id', v_id,
                'days', public._shop_int(e -> 'days', 1, 3650, 'days'),
                'bonus', public._shop_int(coalesce(e -> 'bonus', '0'::jsonb), 0, 365, 'bonus days'),
                'usd', v_usd,
                'hidden', v_hidden));
        end loop;
        if not v_any then
            perform public._shop_fail('at least one plan must stay visible');
        end if;
        return out;

    elsif p_key = 'custom' then
        if jsonb_typeof(p_value) <> 'object' then
            perform public._shop_fail('custom must be an object');
        end if;
        v_usd := public._shop_money(p_value -> 'perMonthUsd', 1000, 'price per month');
        v_hidden := public._shop_bool(p_value -> 'hidden', false);
        if not v_hidden and v_usd <= 0 then
            perform public._shop_fail('a visible custom plan needs a price above 0');
        end if;
        v_min := public._shop_int(p_value -> 'min', 1, 24, 'minimum months');
        v_max := public._shop_int(p_value -> 'max', 1, 24, 'maximum months');
        if v_max < v_min then
            perform public._shop_fail('maximum months must be >= minimum months');
        end if;
        return jsonb_build_object(
            'perMonthUsd', v_usd,
            'bonus', public._shop_int(coalesce(p_value -> 'bonus', '0'::jsonb), 0, 365, 'bonus days'),
            'min', v_min, 'max', v_max, 'hidden', v_hidden);

    elsif p_key = 'discounts' then
        if jsonb_typeof(p_value) <> 'object' then
            perform public._shop_fail('discounts must be an object');
        end if;
        for k, v in select * from jsonb_each(p_value) loop
            v_n := v_n + 1;
            if v_n > 50 then
                perform public._shop_fail('at most 50 discount codes');
            end if;
            if k !~ '^[A-Z0-9]{3,20}$' then
                perform public._shop_fail('code must be 3..20 capital letters/digits');
            end if;
            if jsonb_typeof(v) <> 'object' then
                perform public._shop_fail('each code needs a percentage');
            end if;
            obj := obj || jsonb_build_object(k, jsonb_build_object(
                'pct', public._shop_int(v -> 'pct', 1, 90, 'discount %'),
                'site', public._shop_bool(v -> 'site', false)));
        end loop;
        return obj;

    elsif p_key = 'methods' then
        if jsonb_typeof(p_value) <> 'array' or jsonb_array_length(p_value) not between 1 and 4 then
            perform public._shop_fail('methods must be a list of 1..4 methods');
        end if;
        for e in select * from jsonb_array_elements(p_value) loop
            if jsonb_typeof(e) <> 'object' then
                perform public._shop_fail('each method must be an object');
            end if;
            v_id := e ->> 'id';
            if v_id is null or v_id not in ('binance', 'paypal', 'redotpay', 'vodafone') or v_id = any (ids) then
                perform public._shop_fail('unknown or duplicate payment method');
            end if;
            ids := ids || v_id;
            v_link := public._shop_text(e -> 'payLink', 0, 300, 'payment link');
            if v_link <> '' and v_link !~ '^https://[^\s"''<>]{4,}$' then
                perform public._shop_fail('payment link must start with https://');
            end if;
            if public._shop_bool(e -> 'enabled', true) then
                v_any := true;
            end if;
            out := out || jsonb_build_array(jsonb_build_object(
                'id', v_id,
                'enabled', public._shop_bool(e -> 'enabled', true),
                'payTo', public._shop_text(e -> 'payTo', 3, 120, 'payment account'),
                'payLink', v_link,
                'payName', public._shop_text(e -> 'payName', 0, 60, 'account name')));
        end loop;
        if not v_any then
            perform public._shop_fail('at least one payment method must stay enabled');
        end if;
        return out;

    elsif p_key = 'links' then
        if jsonb_typeof(p_value) <> 'object' then
            perform public._shop_fail('links must be an object');
        end if;
        if coalesce(p_value ->> 'telegramUser', '') !~ '^[A-Za-z][A-Za-z0-9_]{4,31}$' then
            perform public._shop_fail('support username must be a valid Telegram username');
        end if;
        if coalesce(p_value ->> 'channel', '') !~ '^https://t\.me/[A-Za-z0-9_+/]{3,64}$' then
            perform public._shop_fail('channel must be a https://t.me/... link');
        end if;
        return jsonb_build_object('telegramUser', p_value ->> 'telegramUser', 'channel', p_value ->> 'channel');

    elsif p_key = 'texts' then
        if jsonb_typeof(p_value) <> 'object' then
            perform public._shop_fail('texts must be an object');
        end if;
        for k, v in select * from jsonb_each(p_value) loop
            if k not in ('welcome', 'announce', 'pay_note', 'faq_time', 'faq_keydev', 'faq_devid',
                         'faq_renew', 'faq_problem', 'faq_android') then
                perform public._shop_fail('unknown text ' || k);
            end if;
            if jsonb_typeof(v) <> 'object' then
                perform public._shop_fail('each text needs ar/en values');
            end if;
            v_ar := public._shop_text(v -> 'ar', 0, 1500, 'Arabic text', true);
            v_en := public._shop_text(v -> 'en', 0, 1500, 'English text', true);
            if v_ar <> '' or v_en <> '' then
                obj := obj || jsonb_build_object(k,
                    (case when v_ar <> '' then jsonb_build_object('ar', v_ar) else '{}'::jsonb end) ||
                    (case when v_en <> '' then jsonb_build_object('en', v_en) else '{}'::jsonb end));
            end if;
        end loop;
        return obj;
    end if;

    perform public._shop_fail('unknown setting ' || coalesce(p_key, ''));
    return null;
end;
$$;

-- ---------- القيم الحالية (نفس الموقع والبوت اليوم). لا تغيّر أي قيمة موجودة ----------
insert into public.shop_config (key, value, updated_by) values
    ('plans', public._shop_check('plans', '[
        {"id":"day",   "days":1,   "bonus":0,  "usd":0,  "hidden":true},
        {"id":"week",  "days":7,   "bonus":3,  "usd":1,  "hidden":false},
        {"id":"month", "days":30,  "bonus":3,  "usd":2,  "hidden":false},
        {"id":"m3",    "days":90,  "bonus":3,  "usd":6,  "hidden":false},
        {"id":"m6",    "days":180, "bonus":7,  "usd":10, "hidden":false},
        {"id":"year",  "days":365, "bonus":10, "usd":18, "hidden":false}]'::jsonb), 'seed'),
    ('custom', public._shop_check('custom', '{"perMonthUsd":2, "bonus":3, "min":2, "max":12, "hidden":false}'::jsonb), 'seed'),
    ('discounts', public._shop_check('discounts', '{"POOL20": {"pct":20, "site":true}}'::jsonb), 'seed'),
    ('methods', public._shop_check('methods', '[
        {"id":"binance",  "enabled":true, "payTo":"478981555",                    "payLink":"", "payName":""},
        {"id":"paypal",   "enabled":true, "payTo":"moahmedmahmoudah00@gmail.com", "payLink":"https://paypal.me/MOHAMEDABDELGALIL00", "payName":""},
        {"id":"redotpay", "enabled":true, "payTo":"1323102761",                   "payLink":"", "payName":""},
        {"id":"vodafone", "enabled":true, "payTo":"01093532277",                  "payLink":"", "payName":""}]'::jsonb), 'seed'),
    ('links', public._shop_check('links', '{"telegramUser":"PoolAim_Easy", "channel":"https://t.me/PoolAimEasy"}'::jsonb), 'seed')
on conflict (key) do nothing;

-- ---------- القراءة ----------
-- للموقع (عام، قراءة فقط): الباقات، المدة المخصصة، أكواد الخصم المسموح ظهورها في الموقع، وسائل الدفع المفعّلة، الروابط
create or replace function public.get_shop_config()
returns jsonb language sql stable security definer set search_path = public as $$
    select jsonb_build_object(
        'plans',  (select value from public.shop_config where key = 'plans'),
        'custom', (select value from public.shop_config where key = 'custom'),
        'discounts', (select coalesce((select jsonb_object_agg(d.k, (d.v ->> 'pct')::int)
                                         from jsonb_each(c.value) as d(k, v)
                                        where coalesce((d.v ->> 'site')::boolean, false)), '{}'::jsonb)
                        from public.shop_config c where c.key = 'discounts'),
        'methods', (select coalesce(jsonb_agg(m.e) filter (where coalesce((m.e ->> 'enabled')::boolean, true)), '[]'::jsonb)
                      from public.shop_config c, jsonb_array_elements(c.value) as m(e) where c.key = 'methods'),
        'links', (select value from public.shop_config where key = 'links'),
        'version', (select coalesce(max(id), 0) from public.shop_config_history));
$$;

-- للبوت: كل الإعدادات (بما فيها الأكواد الخاصة والنصوص)
create or replace function public.bot_shop_config()
returns jsonb language sql stable security definer set search_path = public as $$
    select coalesce((select jsonb_object_agg(key, value) from public.shop_config), '{}'::jsonb)
           || jsonb_build_object('version', (select coalesce(max(id), 0) from public.shop_config_history));
$$;

-- ---------- التعديل (المدير فقط) ----------
create or replace function public._shop_save(p_key text, p_value jsonb, p_by text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    v_new jsonb := public._shop_check(p_key, p_value);
    v_old jsonb;
    v_id  bigint;
begin
    select value into v_old from public.shop_config where key = p_key for update;
    if v_old is not distinct from v_new then
        return jsonb_build_object('changed', false);
    end if;
    insert into public.shop_config (key, value, updated_at, updated_by) values (p_key, v_new, now(), p_by)
    on conflict (key) do update set value = excluded.value, updated_at = now(), updated_by = excluded.updated_by;
    insert into public.shop_config_history (key, old_value, new_value, changed_by)
    values (p_key, v_old, v_new, p_by) returning id into v_id;
    perform public._audit('shop_config', p_key, jsonb_build_object('key', p_key, 'by', p_by, 'history_id', v_id));
    return jsonb_build_object('changed', true, 'version', v_id, 'value', v_new);
end;
$$;

create or replace function public.bot_admin_set_config(p_admin bigint, p_key text, p_value jsonb)
returns jsonb language plpgsql security definer set search_path = public as $$
begin
    perform public._bot_require_admin(p_admin);
    return public._shop_save(p_key, p_value, 'admin:' || p_admin);
end;
$$;

create or replace function public.bot_admin_config_history(p_admin bigint, p_limit int default 10)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    r jsonb;
begin
    perform public._bot_require_admin(p_admin);
    select coalesce(jsonb_agg(jsonb_build_object(
               'id', h.id, 'key', h.key, 'changed_by', h.changed_by, 'changed_at', h.changed_at,
               'can_undo', h.old_value is not null) order by h.id desc), '[]'::jsonb)
      into r
      from (select * from public.shop_config_history order by id desc
             limit least(greatest(coalesce(p_limit, 10), 1), 30)) h;
    return r;
end;
$$;

-- التراجع عن تعديل: يعيد القيمة التي كانت قبله (ويُسجَّل هو أيضاً كتعديل جديد)
create or replace function public.bot_admin_config_undo(p_admin bigint, p_history_id bigint)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    h public.shop_config_history;
begin
    perform public._bot_require_admin(p_admin);
    select * into h from public.shop_config_history where id = p_history_id;
    if not found then
        raise exception 'history not found' using errcode = 'P0002';
    end if;
    if h.old_value is null then
        raise exception 'nothing to undo' using errcode = '22023';
    end if;
    return public._shop_save(h.key, h.old_value, 'admin:' || p_admin || ' undo #' || h.id) || jsonb_build_object('key', h.key);
end;
$$;

-- ---------- الصلاحيات ----------
revoke all on function public._shop_fail(text)                                   from public, anon, authenticated;
revoke all on function public._shop_int(jsonb, int, int, text)                   from public, anon, authenticated;
revoke all on function public._shop_money(jsonb, numeric, text)                  from public, anon, authenticated;
revoke all on function public._shop_bool(jsonb, boolean)                         from public, anon, authenticated;
revoke all on function public._shop_text(jsonb, int, int, text, boolean)         from public, anon, authenticated;
revoke all on function public._shop_check(text, jsonb)                           from public, anon, authenticated;
revoke all on function public._shop_save(text, jsonb, text)                      from public, anon, authenticated;
revoke all on function public.get_shop_config()                                  from public;
revoke all on function public.bot_shop_config()                                  from public, anon, authenticated;
revoke all on function public.bot_admin_set_config(bigint, text, jsonb)          from public, anon, authenticated;
revoke all on function public.bot_admin_config_history(bigint, int)              from public, anon, authenticated;
revoke all on function public.bot_admin_config_undo(bigint, bigint)              from public, anon, authenticated;

grant execute on function public.get_shop_config()                               to anon, authenticated, service_role;
grant execute on function public.bot_shop_config()                               to service_role;
grant execute on function public.bot_admin_set_config(bigint, text, jsonb)       to service_role;
grant execute on function public.bot_admin_config_history(bigint, int)           to service_role;
grant execute on function public.bot_admin_config_undo(bigint, bigint)           to service_role;

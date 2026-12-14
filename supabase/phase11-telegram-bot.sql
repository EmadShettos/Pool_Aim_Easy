-- =====================================================================
-- Phase 11: بوت تليجرام للبيع والدعم (Pool Aim Easy)
-- ---------------------------------------------------------------------
-- يستخدمه فقط Edge Function "telegram-bot" بمفتاح الخدمة (service_role).
-- - كل الجداول: RLS مفعّل بلا سياسات، ولا أي صلاحية لـ anon / authenticated.
-- - كل الدوال: SECURITY DEFINER بمسار بحث ثابت، وتنفيذها لـ service_role فقط.
-- - أدوات المدير تتحقق داخلياً أن رقم تليجرام المرسل موجود في bot_admins.
-- - التسليم (مفتاح أو تفعيل مباشر) ذرّي ولا يتكرر: نفس الطلب لا يُسلَّم مرتين،
--   ونفس رقم العملية أو نفس صورة الإيصال لا تُستخدم في طلبين (في كل وسائل الدفع).
-- آمن لإعادة التشغيل.
-- =====================================================================

-- ---------- الجداول ----------
create table if not exists public.bot_admins (
    tg_id    bigint primary key,
    note     text not null default '',
    added_at timestamptz not null default now()
);

create table if not exists public.bot_users (
    tg_id          bigint primary key,
    first_name     text not null default '',
    username       text not null default '',
    lang           text not null default '' check (lang in ('', 'ar', 'en')),
    state          jsonb not null default '{}'::jsonb,
    is_banned      boolean not null default false,
    blocked_bot    boolean not null default false,
    rl_window      timestamptz not null default now(),
    rl_count       int not null default 0,
    lookup_window  timestamptz not null default now(),
    lookup_count   int not null default 0,
    created_at     timestamptz not null default now(),
    last_seen      timestamptz not null default now()
);

create table if not exists public.bot_orders (
    id              bigint generated always as identity primary key,
    tg_id           bigint not null references public.bot_users (tg_id) on delete cascade,
    plan_id         text not null check (plan_id ~ '^[a-z0-9_]{1,20}$'),
    paid_days       int not null check (paid_days between 1 and 3650),
    bonus_days      int not null default 0 check (bonus_days between 0 and 365),
    price_usd       numeric(10, 2) not null check (price_usd > 0),
    discount_code   text not null default '' check (length(discount_code) <= 20),
    discount_pct    int not null default 0 check (discount_pct between 0 and 90),
    method          text not null check (method in ('binance', 'paypal', 'redotpay', 'vodafone')),
    pay_amount      numeric(12, 2) not null check (pay_amount > 0),
    pay_currency    text not null check (pay_currency in ('USD', 'USDT', 'EGP')),
    delivery        text not null check (delivery in ('key', 'device')),
    public_id       int check (public_id between 100000 and 999999),
    status          text not null default 'awaiting_payment'
                    check (status in ('awaiting_payment', 'pending_review', 'delivered', 'rejected', 'cancelled', 'expired')),
    txid            text check (txid ~ '^[A-Z0-9_-]{4,64}$'),
    receipt_file_id text check (length(receipt_file_id) <= 200),
    receipt_uid     text check (length(receipt_uid) <= 100),
    verify_attempts int not null default 0,
    verify_note     text not null default '',
    key_code        text,
    premium_until   timestamptz,
    decided_by      text not null default '',
    decided_at      timestamptz,
    created_at      timestamptz not null default now(),
    updated_at      timestamptz not null default now(),
    check (delivery <> 'device' or public_id is not null)
);
create index if not exists bot_orders_user_idx   on public.bot_orders (tg_id, id desc);
create index if not exists bot_orders_status_idx on public.bot_orders (status, id);
alter table public.bot_orders add column if not exists receipt_uid text check (length(receipt_uid) <= 100);
-- نفس رقم العملية لا يُستخدم مرتين في أي وسيلة دفع (قيد المراجعة أو مُسلَّمة)
drop index if exists public.bot_orders_txid_once;
create unique index if not exists bot_orders_txid_global
    on public.bot_orders (txid) where txid is not null and status in ('pending_review', 'delivered');
-- نفس صورة الإيصال (نفس الملف في تليجرام) لا تُستخدم لطلبين
create unique index if not exists bot_orders_receipt_once
    on public.bot_orders (receipt_uid) where receipt_uid is not null and status in ('pending_review', 'delivered');
create index if not exists bot_orders_txid_idx on public.bot_orders (txid) where txid is not null;
create index if not exists bot_orders_receipt_idx on public.bot_orders (receipt_uid) where receipt_uid is not null;

-- كل تحديث من تليجرام يُعالَج مرة واحدة فقط (تليجرام يعيد الإرسال عند أي تأخير)
create table if not exists public.bot_updates (
    update_id bigint primary key,
    at        timestamptz not null default now()
);

-- إعدادات البوت (مثل إيقاف المبيعات مؤقتاً)
create table if not exists public.bot_settings (
    key        text primary key check (key ~ '^[a-z_]{1,40}$'),
    value      jsonb not null,
    updated_at timestamptz not null default now()
);

-- عدّاد رسائل الدعم من داخل البوت (منع الإغراق)
alter table public.bot_users add column if not exists support_window timestamptz not null default now();
alter table public.bot_users add column if not exists support_count  int not null default 0;

alter table public.bot_settings enable row level security;
revoke all on public.bot_settings from public, anon, authenticated;
alter table public.bot_admins  enable row level security;
alter table public.bot_users   enable row level security;
alter table public.bot_orders  enable row level security;
alter table public.bot_updates enable row level security;
revoke all on public.bot_admins, public.bot_users, public.bot_orders, public.bot_updates from public, anon, authenticated;

-- ---------- مساعدات ----------
create or replace function public._bot_is_admin(p_tg bigint)
returns boolean language sql stable security definer set search_path = public as $$
    select exists (select 1 from public.bot_admins a where a.tg_id = p_tg);
$$;

create or replace function public._bot_require_admin(p_tg bigint)
returns void language plpgsql stable security definer set search_path = public as $$
begin
    if p_tg is null or not public._bot_is_admin(p_tg) then
        raise exception 'not allowed' using errcode = '42501';
    end if;
end;
$$;

create or replace function public._bot_sales_paused()
returns boolean language sql stable security definer set search_path = public as $$
    select coalesce((select value = 'true'::jsonb from public.bot_settings where key = 'sales_paused'), false);
$$;

create or replace function public._bot_norm_txid(p_txid text)
returns text language sql immutable set search_path = public as $$
    select nullif(upper(regexp_replace(coalesce(p_txid, ''), '[^A-Za-z0-9_-]', '', 'g')), '');
$$;

create or replace function public._bot_fmt_key(p_code text)
returns text language sql immutable set search_path = public as $$
    select substr(p_code, 1, 4) || '-' || substr(p_code, 5, 4) || '-' || substr(p_code, 9, 4) || '-' || substr(p_code, 13, 4);
$$;

create or replace function public._bot_order_json(o public.bot_orders)
returns jsonb language sql stable security definer set search_path = public as $$
    select jsonb_build_object(
        'id', o.id, 'tg_id', o.tg_id, 'plan_id', o.plan_id,
        'paid_days', o.paid_days, 'bonus_days', o.bonus_days, 'total_days', o.paid_days + o.bonus_days,
        'price_usd', o.price_usd, 'discount_code', o.discount_code, 'discount_pct', o.discount_pct,
        'method', o.method, 'pay_amount', o.pay_amount, 'pay_currency', o.pay_currency,
        'delivery', o.delivery, 'public_id', o.public_id, 'status', o.status,
        'txid', o.txid, 'has_receipt', o.receipt_file_id is not null, 'receipt_file_id', o.receipt_file_id,
        'verify_attempts', o.verify_attempts,
        'key', case when o.key_code is not null then public._bot_fmt_key(o.key_code) end,
        'premium_until', o.premium_until, 'decided_by', o.decided_by,
        'created_at', o.created_at, 'decided_at', o.decided_at,
        -- تنبيهات للمدير: نفس رقم العملية أو نفس الإيصال ظهر في طلب مرفوض، وسجل العميل
        'warn_tx_rejected', (select coalesce(jsonb_agg(x.id order by x.id), '[]'::jsonb) from public.bot_orders x
                              where o.txid is not null and x.txid = o.txid and x.id <> o.id and x.status = 'rejected'),
        'warn_receipt_rejected', (select coalesce(jsonb_agg(x.id order by x.id), '[]'::jsonb) from public.bot_orders x
                              where o.receipt_uid is not null and x.receipt_uid = o.receipt_uid and x.id <> o.id and x.status = 'rejected'),
        'user_delivered', (select count(*) from public.bot_orders x where x.tg_id = o.tg_id and x.status = 'delivered'),
        'user_rejected', (select count(*) from public.bot_orders x where x.tg_id = o.tg_id and x.status = 'rejected'))
        || coalesce((select jsonb_build_object('lang', u.lang, 'first_name', u.first_name, 'username', u.username)
                       from public.bot_users u where u.tg_id = o.tg_id), '{}'::jsonb);
$$;

-- ---------- دخول كل تحديث ----------
-- يسجّل المستخدم، يمنع تكرار نفس التحديث، ويحدّ من الإغراق (30 تحديثاً في الدقيقة)
create or replace function public.bot_touch(p_tg bigint, p_first text, p_username text, p_update_id bigint)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    u   public.bot_users;
    ins boolean;
begin
    if p_tg is null or p_tg <= 0 then
        raise exception 'invalid user' using errcode = '22023';
    end if;
    if p_update_id is not null then
        insert into public.bot_updates (update_id) values (p_update_id) on conflict do nothing;
        if not found then
            return jsonb_build_object('duplicate', true);
        end if;
    end if;

    insert into public.bot_users (tg_id, first_name, username)
    values (p_tg, left(coalesce(p_first, ''), 64), left(coalesce(p_username, ''), 64))
    on conflict (tg_id) do nothing;
    ins := found;

    update public.bot_users b
       set first_name  = left(coalesce(p_first, ''), 64),
           username    = left(coalesce(p_username, ''), 64),
           last_seen   = now(),
           blocked_bot = false,
           rl_count    = case when now() - b.rl_window > interval '60 seconds' then 1 else b.rl_count + 1 end,
           rl_window   = case when now() - b.rl_window > interval '60 seconds' then now() else b.rl_window end
     where b.tg_id = p_tg
    returning * into u;

    return jsonb_build_object(
        'duplicate', false, 'new_user', ins, 'lang', u.lang, 'state', u.state,
        'is_banned', u.is_banned, 'is_admin', public._bot_is_admin(p_tg),
        'sales_paused', public._bot_sales_paused(),
        'rate_limited', u.rl_count > 30 and not public._bot_is_admin(p_tg));
end;
$$;

create or replace function public.bot_set_lang(p_tg bigint, p_lang text)
returns void language plpgsql security definer set search_path = public as $$
begin
    if p_lang not in ('ar', 'en') then
        raise exception 'invalid language' using errcode = '22023';
    end if;
    update public.bot_users set lang = p_lang where tg_id = p_tg;
end;
$$;

create or replace function public.bot_set_state(p_tg bigint, p_state jsonb)
returns void language plpgsql security definer set search_path = public as $$
begin
    if p_state is null or jsonb_typeof(p_state) <> 'object' or length(p_state::text) > 8000 then
        raise exception 'invalid state' using errcode = '22023';
    end if;
    update public.bot_users set state = p_state where tg_id = p_tg;
end;
$$;

-- ---------- حالة الاشتراك برقم الجهاز (6 أرقام) ----------
-- لا يكشف إلا الحالة وتاريخ الانتهاء، ومحدود بـ 15 استعلاماً في الساعة لكل مستخدم
create or replace function public.bot_device_status(p_tg bigint, p_public_id text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    u public.bot_users;
    d public.devices;
    v_id text := regexp_replace(coalesce(p_public_id, ''), '[^0-9]', '', 'g');
begin
    select * into u from public.bot_users where tg_id = p_tg for update;
    if not found then
        raise exception 'unknown user' using errcode = 'P0002';
    end if;
    if not public._bot_is_admin(p_tg) then
        if now() - u.lookup_window > interval '1 hour' then
            update public.bot_users set lookup_window = now(), lookup_count = 1 where tg_id = p_tg;
        elsif u.lookup_count >= 15 then
            return jsonb_build_object('limited', true);
        else
            update public.bot_users set lookup_count = lookup_count + 1 where tg_id = p_tg;
        end if;
    end if;
    if v_id !~ '^[0-9]{6}$' then
        return jsonb_build_object('found', false, 'invalid', true);
    end if;
    select * into d from public.devices where public_id = v_id::int;
    if not found then
        return jsonb_build_object('found', false);
    end if;
    return jsonb_build_object(
        'found', true, 'public_id', d.public_id, 'active', d.is_active,
        'lifetime', d.is_premium,
        'premium', public._premium_now(d.is_premium, d.premium_until) or public._pro_free_for_all(),
        'free_for_all', public._pro_free_for_all(),
        'premium_until', case when d.premium_until > now() then d.premium_until end);
end;
$$;

-- ---------- الطلبات ----------
create or replace function public.bot_create_order(
    p_tg bigint, p_plan_id text, p_paid_days int, p_bonus_days int, p_price_usd numeric,
    p_discount_code text, p_discount_pct int, p_method text, p_pay_amount numeric, p_pay_currency text,
    p_delivery text, p_public_id int)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    o public.bot_orders;
    v_today int;
begin
    if public._bot_sales_paused() and not public._bot_is_admin(p_tg) then
        raise exception 'sales paused' using errcode = '55000';
    end if;
    if exists (select 1 from public.bot_users where tg_id = p_tg and is_banned) then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    select count(*) into v_today from public.bot_orders where tg_id = p_tg and created_at > now() - interval '24 hours';
    if v_today >= 20 then
        raise exception 'too many orders' using errcode = '54000';
    end if;
    if p_delivery = 'device' and not exists (select 1 from public.devices where public_id = p_public_id) then
        raise exception 'device not found' using errcode = 'P0002';
    end if;
    -- طلب مفتوح واحد فقط لكل مستخدم: أي طلب سابق ينتظر الدفع يُلغى
    update public.bot_orders set status = 'cancelled', updated_at = now()
     where tg_id = p_tg and status = 'awaiting_payment';

    insert into public.bot_orders (tg_id, plan_id, paid_days, bonus_days, price_usd, discount_code, discount_pct,
                                   method, pay_amount, pay_currency, delivery, public_id)
    values (p_tg, p_plan_id, p_paid_days, coalesce(p_bonus_days, 0), p_price_usd,
            upper(left(coalesce(p_discount_code, ''), 20)), coalesce(p_discount_pct, 0),
            p_method, p_pay_amount, p_pay_currency, p_delivery,
            case when p_delivery = 'device' then p_public_id end)
    returning * into o;
    return public._bot_order_json(o);
end;
$$;

-- الطلب لصاحبه فقط (أو للمدير)
create or replace function public.bot_get_order(p_tg bigint, p_order_id bigint)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    o public.bot_orders;
begin
    select * into o from public.bot_orders where id = p_order_id;
    if not found or (o.tg_id <> p_tg and not public._bot_is_admin(p_tg)) then
        return null;
    end if;
    return public._bot_order_json(o);
end;
$$;

create or replace function public.bot_cancel_order(p_tg bigint, p_order_id bigint)
returns boolean language plpgsql security definer set search_path = public as $$
begin
    update public.bot_orders set status = 'cancelled', updated_at = now()
     where id = p_order_id and tg_id = p_tg and status = 'awaiting_payment';
    return found;
end;
$$;

-- محاولة تحقق تلقائي (للحد من المحاولات وتسجيل السبب)
create or replace function public.bot_note_attempt(p_tg bigint, p_order_id bigint, p_note text)
returns int language plpgsql security definer set search_path = public as $$
declare
    n int;
begin
    update public.bot_orders
       set verify_attempts = verify_attempts + 1, verify_note = left(coalesce(p_note, ''), 300), updated_at = now()
     where id = p_order_id and tg_id = p_tg and status = 'awaiting_payment'
    returning verify_attempts into n;
    return coalesce(n, -1);
end;
$$;

-- إرسال الطلب للمراجعة اليدوية بالإيصال ورقم العملية
drop function if exists public.bot_submit_review(bigint, bigint, text, text);
create or replace function public.bot_submit_review(p_tg bigint, p_order_id bigint, p_txid text, p_file_id text, p_file_uid text default null)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    o public.bot_orders;
    v_tx  text := public._bot_norm_txid(p_txid);
    v_uid text := nullif(left(coalesce(p_file_uid, ''), 100), '');
begin
    if v_tx is null or v_tx !~ '^[A-Z0-9_-]{6,64}$' then
        raise exception 'invalid txid' using errcode = '22023';
    end if;
    if p_file_id is null or length(p_file_id) not between 10 and 200 then
        raise exception 'receipt required' using errcode = '22023';
    end if;
    if exists (select 1 from public.bot_orders x
                where x.txid = v_tx and x.status in ('pending_review', 'delivered') and x.id <> p_order_id) then
        raise exception 'txid used' using errcode = '23505';
    end if;
    if v_uid is not null and exists (select 1 from public.bot_orders x
                where x.receipt_uid = v_uid and x.status in ('pending_review', 'delivered') and x.id <> p_order_id) then
        raise exception 'receipt used' using errcode = '23505';
    end if;
    -- لا إغراق للمدير: 3 طلبات قيد المراجعة كحد أقصى لكل عميل
    if (select count(*) from public.bot_orders x where x.tg_id = p_tg and x.status = 'pending_review') >= 3 then
        raise exception 'too many pending' using errcode = '54000';
    end if;
    update public.bot_orders
       set status = 'pending_review', txid = v_tx, receipt_file_id = p_file_id, receipt_uid = v_uid, updated_at = now()
     where id = p_order_id and tg_id = p_tg and status = 'awaiting_payment'
    returning * into o;
    if not found then
        raise exception 'order not open' using errcode = 'P0002';
    end if;
    return public._bot_order_json(o);
end;
$$;

-- التسليم: ذرّي ولا يتكرر. p_actor = 'auto' أو 'admin:<tg_id>'
create or replace function public.bot_fulfill(p_order_id bigint, p_actor text, p_txid text default null, p_note text default '')
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    o       public.bot_orders;
    v_tx    text := public._bot_norm_txid(p_txid);
    v_total int;
    v_code  text;
    v_until timestamptz;
    v_admin bigint;
begin
    if p_actor like 'admin:%' then
        v_admin := nullif(substr(p_actor, 7), '')::bigint;
        perform public._bot_require_admin(v_admin);
    elsif p_actor <> 'auto' then
        raise exception 'invalid actor' using errcode = '22023';
    end if;

    select * into o from public.bot_orders where id = p_order_id for update;
    if not found then
        raise exception 'order not found' using errcode = 'P0002';
    end if;
    if o.status = 'delivered' then
        return public._bot_order_json(o) || jsonb_build_object('already', true);
    end if;
    if o.status not in ('awaiting_payment', 'pending_review') then
        raise exception 'order closed' using errcode = '55000';
    end if;
    if p_actor = 'auto' and (o.method <> 'binance' or v_tx is null) then
        raise exception 'auto delivery needs a verified Binance payment' using errcode = '22023';
    end if;
    if v_tx is not null then
        if exists (select 1 from public.bot_orders x
                    where x.txid = v_tx and x.status in ('pending_review', 'delivered') and x.id <> o.id) then
            raise exception 'txid used' using errcode = '23505';
        end if;
        o.txid := v_tx;
    end if;

    v_total := o.paid_days + o.bonus_days;
    if o.delivery = 'key' then
        loop
            v_code := public._new_key_code();
            begin
                insert into public.license_keys (code, days, note)
                values (v_code, v_total, left('Telegram #' || o.id, 100));
                exit;
            exception when unique_violation then
                null;
            end;
        end loop;
    else
        update public.devices d
           set premium_until = greatest(coalesce(d.premium_until, now()), now()) + make_interval(days => v_total)
         where d.public_id = o.public_id
        returning d.premium_until into v_until;
        if not found then
            raise exception 'device not found' using errcode = 'P0002';
        end if;
    end if;

    update public.bot_orders
       set status = 'delivered', txid = o.txid, key_code = v_code, premium_until = v_until,
           decided_by = p_actor, decided_at = now(), updated_at = now(),
           verify_note = left(coalesce(nullif(p_note, ''), verify_note), 300)
     where id = o.id
    returning * into o;

    perform public._audit('bot_order_delivered', 'order #' || o.id,
        jsonb_build_object('method', o.method, 'usd', o.price_usd, 'days', v_total,
                           'delivery', o.delivery, 'public_id', o.public_id, 'by', p_actor));
    return public._bot_order_json(o) || jsonb_build_object('already', false);
end;
$$;

create or replace function public.bot_reject(p_order_id bigint, p_admin bigint)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    o public.bot_orders;
begin
    perform public._bot_require_admin(p_admin);
    update public.bot_orders
       set status = 'rejected', decided_by = 'admin:' || p_admin, decided_at = now(), updated_at = now()
     where id = p_order_id and status in ('awaiting_payment', 'pending_review')
    returning * into o;
    if not found then
        select * into o from public.bot_orders where id = p_order_id;
        if not found then
            raise exception 'order not found' using errcode = 'P0002';
        end if;
        return public._bot_order_json(o) || jsonb_build_object('changed', false);
    end if;
    perform public._audit('bot_order_rejected', 'order #' || o.id,
        jsonb_build_object('method', o.method, 'usd', o.price_usd, 'by', 'admin:' || p_admin));
    return public._bot_order_json(o) || jsonb_build_object('changed', true);
end;
$$;

create or replace function public.bot_user_orders(p_tg bigint, p_limit int default 5)
returns jsonb language sql stable security definer set search_path = public as $$
    select coalesce(jsonb_agg(public._bot_order_json(o) order by o.id desc), '[]'::jsonb)
      from (select * from public.bot_orders
             where tg_id = p_tg and status in ('awaiting_payment', 'pending_review', 'delivered', 'rejected')
             order by id desc limit least(greatest(coalesce(p_limit, 5), 1), 10)) o;
$$;

-- ---------- أدوات المدير ----------
create or replace function public.bot_admin_ids()
returns bigint[] language sql stable security definer set search_path = public as $$
    select coalesce(array_agg(tg_id order by added_at), '{}') from public.bot_admins;
$$;

create or replace function public.bot_admin_stats(p_admin bigint)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    r jsonb;
begin
    perform public._bot_require_admin(p_admin);
    select jsonb_build_object(
        'users',          (select count(*) from public.bot_users),
        'users_today',    (select count(*) from public.bot_users where created_at > now() - interval '24 hours'),
        'pending',        (select count(*) from public.bot_orders where status = 'pending_review'),
        'awaiting',       (select count(*) from public.bot_orders where status = 'awaiting_payment'),
        'sold_today',     (select count(*) from public.bot_orders where status = 'delivered' and decided_at > now() - interval '24 hours'),
        'usd_today',      (select coalesce(sum(price_usd), 0) from public.bot_orders where status = 'delivered' and decided_at > now() - interval '24 hours'),
        'sold_7d',        (select count(*) from public.bot_orders where status = 'delivered' and decided_at > now() - interval '7 days'),
        'usd_7d',         (select coalesce(sum(price_usd), 0) from public.bot_orders where status = 'delivered' and decided_at > now() - interval '7 days'),
        'sold_30d',       (select count(*) from public.bot_orders where status = 'delivered' and decided_at > now() - interval '30 days'),
        'usd_30d',        (select coalesce(sum(price_usd), 0) from public.bot_orders where status = 'delivered' and decided_at > now() - interval '30 days'),
        'auto_30d',       (select count(*) from public.bot_orders where status = 'delivered' and decided_by = 'auto' and decided_at > now() - interval '30 days'),
        'devices',        (select count(*) from public.devices),
        'devices_pro',    (select count(*) from public.devices where public._premium_now(is_premium, premium_until)),
        'online',         (select count(*) from public.devices where last_seen > now() - interval '10 minutes'),
        'banned',         (select count(*) from public.bot_users where is_banned),
        'blocked',        (select count(*) from public.bot_users where blocked_bot),
        'sales_paused',   public._bot_sales_paused())
    into r;
    return r;
end;
$$;

create or replace function public.bot_admin_pending(p_admin bigint, p_limit int default 10)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    r jsonb;
begin
    perform public._bot_require_admin(p_admin);
    select coalesce(jsonb_agg(public._bot_order_json(o) order by o.id), '[]'::jsonb)
      into r
      from (select * from public.bot_orders where status = 'pending_review'
             order by id limit least(greatest(coalesce(p_limit, 10), 1), 20)) o;
    return r;
end;
$$;

create or replace function public.bot_admin_generate_key(p_admin bigint, p_days int)
returns text language plpgsql security definer set search_path = public as $$
declare
    v_code text;
begin
    perform public._bot_require_admin(p_admin);
    if p_days is null or p_days < 1 or p_days > 3650 then
        raise exception 'days must be 1..3650' using errcode = '22023';
    end if;
    loop
        v_code := public._new_key_code();
        begin
            insert into public.license_keys (code, days, note) values (v_code, p_days, 'Telegram admin');
            exit;
        exception when unique_violation then
            null;
        end;
    end loop;
    return public._bot_fmt_key(v_code);
end;
$$;

create or replace function public.bot_admin_device(p_admin bigint, p_public_id text)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    d public.devices;
    v_id text := regexp_replace(coalesce(p_public_id, ''), '[^0-9]', '', 'g');
begin
    perform public._bot_require_admin(p_admin);
    if v_id !~ '^[0-9]{6}$' then
        return jsonb_build_object('found', false);
    end if;
    select * into d from public.devices where public_id = v_id::int;
    if not found then
        return jsonb_build_object('found', false);
    end if;
    return jsonb_build_object(
        'found', true, 'public_id', d.public_id, 'user_name', d.user_name, 'active', d.is_active,
        'lifetime', d.is_premium, 'premium', public._premium_now(d.is_premium, d.premium_until),
        'premium_until', d.premium_until, 'last_seen', d.last_seen, 'created_at', d.created_at,
        'app_version', d.app_version, 'platform', d.platform, 'note', d.note);
end;
$$;

create or replace function public.bot_admin_extend(p_admin bigint, p_public_id text, p_days int)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    v_id    text := regexp_replace(coalesce(p_public_id, ''), '[^0-9]', '', 'g');
    v_until timestamptz;
begin
    perform public._bot_require_admin(p_admin);
    if p_days is null or p_days < 1 or p_days > 3650 then
        raise exception 'days must be 1..3650' using errcode = '22023';
    end if;
    if v_id !~ '^[0-9]{6}$' then
        raise exception 'device not found' using errcode = 'P0002';
    end if;
    update public.devices d
       set premium_until = greatest(coalesce(d.premium_until, now()), now()) + make_interval(days => p_days)
     where d.public_id = v_id::int
    returning d.premium_until into v_until;
    if not found then
        raise exception 'device not found' using errcode = 'P0002';
    end if;
    return jsonb_build_object('public_id', v_id::int, 'premium_until', v_until);
end;
$$;

create or replace function public.bot_admin_set_ban(p_admin bigint, p_tg bigint, p_banned boolean)
returns boolean language plpgsql security definer set search_path = public as $$
begin
    perform public._bot_require_admin(p_admin);
    if public._bot_is_admin(p_tg) then
        raise exception 'cannot ban an admin' using errcode = '42501';
    end if;
    update public.bot_users set is_banned = coalesce(p_banned, false) where tg_id = p_tg;
    if found then
        perform public._audit(case when coalesce(p_banned, false) then 'bot_user_banned' else 'bot_user_unbanned' end,
            'telegram ' || p_tg, jsonb_build_object('by', 'admin:' || p_admin));
        return true;
    end if;
    return false;
end;
$$;

-- مستلمو الرسالة الجماعية على دفعات
create or replace function public.bot_broadcast_batch(p_admin bigint, p_after bigint, p_limit int)
returns bigint[] language plpgsql stable security definer set search_path = public as $$
declare
    r bigint[];
begin
    perform public._bot_require_admin(p_admin);
    select coalesce(array_agg(tg_id order by tg_id), '{}') into r
      from (select tg_id from public.bot_users
             where tg_id > coalesce(p_after, 0) and not is_banned and not blocked_bot
             order by tg_id limit least(greatest(coalesce(p_limit, 100), 1), 500)) s;
    return r;
end;
$$;

create or replace function public.bot_mark_blocked(p_tg bigint)
returns void language sql security definer set search_path = public as $$
    update public.bot_users set blocked_bot = true where tg_id = p_tg;
$$;

-- ---------- الدعم من داخل البوت ----------
-- 10 رسائل في الساعة لكل عميل (المدير بلا حد)
create or replace function public.bot_support_note(p_tg bigint)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    u public.bot_users;
begin
    if public._bot_is_admin(p_tg) then
        return jsonb_build_object('ok', true);
    end if;
    select * into u from public.bot_users where tg_id = p_tg for update;
    if not found or u.is_banned then
        return jsonb_build_object('ok', false);
    end if;
    if now() - u.support_window > interval '1 hour' then
        update public.bot_users set support_window = now(), support_count = 1 where tg_id = p_tg;
    elsif u.support_count >= 10 then
        return jsonb_build_object('ok', false);
    else
        update public.bot_users set support_count = support_count + 1 where tg_id = p_tg;
    end if;
    return jsonb_build_object('ok', true);
end;
$$;

-- ---------- أدوات المدير: البحث وملف العميل وآخر المبيعات والإعدادات ----------
-- يقبل: رقم تليجرام، @username، أو رقم طلب (#123)
create or replace function public.bot_admin_find(p_admin bigint, p_query text)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    v    text := btrim(coalesce(p_query, ''));
    v_tg bigint;
    o    public.bot_orders;
begin
    perform public._bot_require_admin(p_admin);
    v := regexp_replace(v, '^(order|طلب)\s*', '', 'i');
    if v ~ '^#[0-9]{1,12}$' then
        select * into o from public.bot_orders where id = ltrim(v, '#')::bigint;
        if found then
            return jsonb_build_object('found', true, 'kind', 'order', 'order', public._bot_order_json(o));
        end if;
        return jsonb_build_object('found', false);
    elsif v ~ '^[0-9]{1,15}$' then
        -- رقم فقط: عميل بهذا الرقم، وإلا طلب بهذا الرقم
        select tg_id into v_tg from public.bot_users where tg_id = v::bigint;
        if v_tg is null then
            select * into o from public.bot_orders where id = v::bigint;
            if found then
                return jsonb_build_object('found', true, 'kind', 'order', 'order', public._bot_order_json(o));
            end if;
        end if;
    elsif v ~ '^@?[A-Za-z][A-Za-z0-9_]{2,63}$' then
        select tg_id into v_tg from public.bot_users
         where lower(username) = lower(ltrim(v, '@')) order by last_seen desc limit 1;
    end if;
    if v_tg is null then
        return jsonb_build_object('found', false);
    end if;
    return jsonb_build_object('found', true, 'kind', 'user', 'tg_id', v_tg);
end;
$$;

create or replace function public.bot_admin_user(p_admin bigint, p_tg bigint)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    u public.bot_users;
begin
    perform public._bot_require_admin(p_admin);
    select * into u from public.bot_users where tg_id = p_tg;
    if not found then
        return jsonb_build_object('found', false);
    end if;
    return jsonb_build_object(
        'found', true, 'tg_id', u.tg_id, 'first_name', u.first_name, 'username', u.username, 'lang', u.lang,
        'is_banned', u.is_banned, 'blocked_bot', u.blocked_bot, 'is_admin', public._bot_is_admin(u.tg_id),
        'created_at', u.created_at, 'last_seen', u.last_seen,
        'orders',    (select count(*) from public.bot_orders where tg_id = u.tg_id),
        'delivered', (select count(*) from public.bot_orders where tg_id = u.tg_id and status = 'delivered'),
        'rejected',  (select count(*) from public.bot_orders where tg_id = u.tg_id and status = 'rejected'),
        'pending',   (select count(*) from public.bot_orders where tg_id = u.tg_id and status = 'pending_review'),
        'usd_total', (select coalesce(sum(price_usd), 0) from public.bot_orders where tg_id = u.tg_id and status = 'delivered'),
        'recent', (select coalesce(jsonb_agg(jsonb_build_object(
                        'id', x.id, 'status', x.status, 'plan_id', x.plan_id, 'paid_days', x.paid_days,
                        'bonus_days', x.bonus_days, 'method', x.method, 'price_usd', x.price_usd,
                        'delivery', x.delivery, 'public_id', x.public_id, 'created_at', x.created_at) order by x.id desc), '[]'::jsonb)
                     from (select * from public.bot_orders where tg_id = u.tg_id order by id desc limit 5) x));
end;
$$;

create or replace function public.bot_admin_recent(p_admin bigint, p_limit int default 10)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    r jsonb;
begin
    perform public._bot_require_admin(p_admin);
    select coalesce(jsonb_agg(public._bot_order_json(o) order by o.decided_at desc), '[]'::jsonb)
      into r
      from (select * from public.bot_orders where status = 'delivered'
             order by decided_at desc limit least(greatest(coalesce(p_limit, 10), 1), 20)) o;
    return r;
end;
$$;

drop function if exists public.bot_admin_set_setting(bigint, text, jsonb);
create or replace function public.bot_admin_set_setting(p_admin bigint, p_key text, p_value boolean)
returns jsonb language plpgsql security definer set search_path = public as $$
begin
    perform public._bot_require_admin(p_admin);
    if p_key is null or p_key not in ('sales_paused') or p_value is null then
        raise exception 'invalid setting' using errcode = '22023';
    end if;
    insert into public.bot_settings (key, value, updated_at) values (p_key, to_jsonb(p_value), now())
    on conflict (key) do update set value = excluded.value, updated_at = now();
    perform public._audit('bot_setting', p_key, jsonb_build_object('value', p_value, 'by', 'admin:' || p_admin));
    return jsonb_build_object(p_key, p_value);
end;
$$;

-- ---------- تنظيف يومي ----------
create or replace function public.bot_cleanup()
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    n_upd int;
    n_exp int;
begin
    delete from public.bot_updates where at < now() - interval '3 days';
    get diagnostics n_upd = row_count;
    update public.bot_orders set status = 'expired', updated_at = now()
     where status = 'awaiting_payment' and created_at < now() - interval '48 hours';
    get diagnostics n_exp = row_count;
    return jsonb_build_object('updates_deleted', n_upd, 'orders_expired', n_exp);
end;
$$;

-- ---------- الصلاحيات: service_role فقط ----------
do $$
declare
    f record;
begin
    for f in
        select p.oid::regprocedure as sig
          from pg_proc p join pg_namespace n on n.oid = p.pronamespace
         where n.nspname = 'public' and (p.proname like 'bot\_%' or p.proname like '\_bot\_%')
    loop
        execute format('revoke all on function %s from public, anon, authenticated', f.sig);
        execute format('grant execute on function %s to service_role', f.sig);
    end loop;
end $$;

-- ---------- جدولة التنظيف اليومي (إن وُجد pg_cron) ----------
do $$
begin
    if exists (select 1 from pg_extension where extname = 'pg_cron') then
        perform cron.unschedule(jobid) from cron.job where jobname = 'bot-cleanup';
        perform cron.schedule('bot-cleanup', '23 3 * * *', 'select public.bot_cleanup()');
    end if;
end $$;

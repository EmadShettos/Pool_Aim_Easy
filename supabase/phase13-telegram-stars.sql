-- =====================================================================
-- Phase 13: الدفع بنجوم تليجرام (Telegram Stars) + تسريع البوت
-- ---------------------------------------------------------------------
-- - وسيلة دفع جديدة "stars" (عملة XTR): الفاتورة داخل تليجرام والتسليم تلقائي فوراً.
-- - لا يُسلَّم شيء إلا بعد رسالة الدفع الناجح من تليجرام نفسه (successful_payment)،
--   وكل دفعة تُسجَّل مرة واحدة برقمها (telegram_payment_charge_id) فلا تُسلَّم مرتين.
-- - أي دفعة لا يمكن تسليمها (طلب ملغى بعد الدفع، دفع مكرر، مبلغ أقل) تُعاد نجومها للعميل تلقائياً.
-- - سعر صرف الجنيه يُحفظ في قاعدة البيانات حتى لا ينتظر البوت مواقع الصرف عند كل تشغيل.
-- - موقع الويب لا يتأثر: get_shop_config لا يعرض وسيلة النجوم.
-- يتطلب Phase 11 و Phase 12. آمن لإعادة التشغيل.
-- =====================================================================

-- ---------- الطلبات: وسيلة النجوم ----------
alter table public.bot_orders drop constraint if exists bot_orders_method_check;
alter table public.bot_orders add constraint bot_orders_method_check
    check (method in ('binance', 'paypal', 'redotpay', 'vodafone', 'stars'));
alter table public.bot_orders drop constraint if exists bot_orders_pay_currency_check;
alter table public.bot_orders add constraint bot_orders_pay_currency_check
    check (pay_currency in ('USD', 'USDT', 'EGP', 'XTR'));
alter table public.bot_orders add column if not exists charge_id text;
alter table public.bot_orders drop constraint if exists bot_orders_charge_id_check;
alter table public.bot_orders add constraint bot_orders_charge_id_check
    check (charge_id is null or (length(charge_id) between 1 and 255 and charge_id !~ '[[:space:][:cntrl:]]'));
-- النجوم فقط بعملة XTR وبعدد صحيح من النجوم
alter table public.bot_orders drop constraint if exists bot_orders_stars_check;
alter table public.bot_orders add constraint bot_orders_stars_check
    check ((method = 'stars') = (pay_currency = 'XTR')
           and (pay_currency <> 'XTR' or (pay_amount = trunc(pay_amount) and pay_amount between 1 and 100000)));
create unique index if not exists bot_orders_charge_once on public.bot_orders (charge_id) where charge_id is not null;

-- ---------- سجل دفعات النجوم (كل دفعة مرة واحدة) ----------
create table if not exists public.bot_star_payments (
    id         bigint generated always as identity primary key,
    charge_id  text not null unique check (length(charge_id) between 1 and 255),
    tg_id      bigint not null,
    order_id   bigint references public.bot_orders (id) on delete set null,
    amount     int not null check (amount > 0),
    status     text not null default 'received'
               check (status in ('received', 'delivered', 'refund_needed', 'refunded')),
    reason     text not null default '' check (length(reason) <= 500),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create index if not exists bot_star_payments_user_idx on public.bot_star_payments (tg_id, id desc);
alter table public.bot_star_payments enable row level security;
revoke all on public.bot_star_payments from public, anon, authenticated;

-- ---------- التسليم: يقبل التسليم التلقائي لـ Binance (رقم عملية متحقق) أو النجوم (دفعة مؤكدة من تليجرام) ----------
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
    if p_actor = 'auto' and not ((o.method = 'binance' and v_tx is not null)
                                 or (o.method = 'stars' and o.charge_id is not null)) then
        raise exception 'auto delivery needs a verified payment' using errcode = '22023';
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

-- طلبات النجوم لا تُرسل للمراجعة اليدوية بإيصال (الدفع يتم ويتأكد داخل تليجرام فقط)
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
    if (select count(*) from public.bot_orders x where x.tg_id = p_tg and x.status = 'pending_review') >= 3 then
        raise exception 'too many pending' using errcode = '54000';
    end if;
    update public.bot_orders
       set status = 'pending_review', txid = v_tx, receipt_file_id = p_file_id, receipt_uid = v_uid, updated_at = now()
     where id = p_order_id and tg_id = p_tg and status = 'awaiting_payment' and method <> 'stars'
    returning * into o;
    if not found then
        raise exception 'order not open' using errcode = 'P0002';
    end if;
    return public._bot_order_json(o);
end;
$$;

-- ---------- النجوم: فحص ما قبل الدفع (تليجرام يطلبه قبل خصم النجوم، والرد خلال 10 ثوانٍ) ----------
create or replace function public.bot_stars_precheck(p_tg bigint, p_order_id bigint, p_amount bigint, p_currency text)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    u public.bot_users;
    o public.bot_orders;
begin
    select * into u from public.bot_users where tg_id = p_tg;
    if not found then
        return jsonb_build_object('ok', false, 'reason', 'order');
    end if;
    if u.is_banned then
        return jsonb_build_object('ok', false, 'reason', 'banned', 'lang', u.lang);
    end if;
    if coalesce(p_currency, '') <> 'XTR' then
        return jsonb_build_object('ok', false, 'reason', 'currency', 'lang', u.lang);
    end if;
    select * into o from public.bot_orders where id = p_order_id;
    if not found or o.tg_id <> p_tg or o.method <> 'stars' then
        return jsonb_build_object('ok', false, 'reason', 'order', 'lang', u.lang);
    end if;
    if o.status <> 'awaiting_payment' then
        return jsonb_build_object('ok', false, 'reason', 'closed', 'lang', u.lang);
    end if;
    if p_amount is null or p_amount <> o.pay_amount then
        return jsonb_build_object('ok', false, 'reason', 'amount', 'lang', u.lang);
    end if;
    if o.delivery = 'device' and not exists (select 1 from public.devices where public_id = o.public_id) then
        return jsonb_build_object('ok', false, 'reason', 'device', 'lang', u.lang);
    end if;
    return jsonb_build_object('ok', true, 'lang', u.lang);
end;
$$;

-- ---------- النجوم: الدفع الناجح (يُستدعى عند وصول successful_payment) ----------
-- ذرّي ولا يتكرر: نفس رقم الدفعة يعطي نفس النتيجة دائماً.
-- النتيجة: delivered (تم التسليم) | refund (يجب إعادة النجوم) | already (عولجت من قبل)
create or replace function public.bot_stars_paid(p_tg bigint, p_order_id bigint, p_charge_id text, p_amount bigint, p_currency text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    p        public.bot_star_payments;
    o        public.bot_orders;
    r        jsonb;
    v_reason text := '';
    v_lang   text := coalesce((select lang from public.bot_users where tg_id = p_tg), '');
begin
    if p_tg is null or p_tg <= 0 then
        raise exception 'invalid user' using errcode = '22023';
    end if;
    if p_charge_id is null or length(p_charge_id) not between 1 and 255 or p_charge_id ~ '[[:space:][:cntrl:]]' then
        raise exception 'invalid charge id' using errcode = '22023';
    end if;
    if p_amount is null or p_amount <= 0 or p_amount > 2147483647 then
        raise exception 'invalid amount' using errcode = '22023';
    end if;

    insert into public.bot_star_payments (charge_id, tg_id, order_id, amount)
    values (p_charge_id, p_tg, (select id from public.bot_orders where id = p_order_id), p_amount::int)
    on conflict (charge_id) do nothing
    returning * into p;

    if not found then
        -- نفس الدفعة وصلت من قبل: نعيد نتيجتها السابقة فقط
        select * into p from public.bot_star_payments where charge_id = p_charge_id for update;
        if p.status = 'delivered' then
            select * into o from public.bot_orders where id = p.order_id;
            return jsonb_build_object('result', 'already', 'payment_id', p.id, 'lang', v_lang)
                   || case when o.id is not null then jsonb_build_object('order', public._bot_order_json(o)) else '{}'::jsonb end;
        elsif p.status = 'refunded' then
            return jsonb_build_object('result', 'already', 'payment_id', p.id, 'lang', v_lang);
        elsif p.status = 'refund_needed' then
            return jsonb_build_object('result', 'refund', 'payment_id', p.id, 'reason', p.reason,
                                      'amount', p.amount, 'charge_id', p.charge_id, 'tg_id', p.tg_id, 'lang', v_lang);
        end if;
    end if;

    select * into o from public.bot_orders where id = p_order_id for update;
    if not found or o.tg_id <> p_tg then
        v_reason := 'order not found';
    elsif o.method <> 'stars' then
        v_reason := 'not a stars order';
    elsif coalesce(p_currency, '') <> 'XTR' then
        v_reason := 'wrong currency';
    elsif p_amount < o.pay_amount then
        v_reason := 'amount too low';
    elsif o.status = 'delivered' then
        v_reason := 'order already paid';
    elsif o.status not in ('awaiting_payment', 'cancelled', 'expired') then
        v_reason := 'order ' || o.status;
    end if;

    if v_reason <> '' then
        update public.bot_star_payments
           set status = 'refund_needed', reason = v_reason, updated_at = now()
         where id = p.id
        returning * into p;
        perform public._audit('bot_stars_refund_needed', 'telegram ' || p_tg,
            jsonb_build_object('payment_id', p.id, 'order_id', p_order_id, 'stars', p_amount, 'reason', v_reason));
        return jsonb_build_object('result', 'refund', 'payment_id', p.id, 'reason', v_reason,
                                  'amount', p.amount, 'charge_id', p.charge_id, 'tg_id', p.tg_id, 'lang', v_lang);
    end if;

    -- دُفع ثمنه: يُسلَّم حتى لو أُلغي أو انتهت مهلته بين فحص ما قبل الدفع ووصول الدفعة.
    -- وإن حُذف الجهاز من النظام يُسلَّم مفتاح تفعيل بدلاً من التفعيل المباشر.
    update public.bot_orders
       set status = 'awaiting_payment', charge_id = p_charge_id, updated_at = now(),
           delivery = case when delivery = 'device'
                             and not exists (select 1 from public.devices d where d.public_id = bot_orders.public_id)
                           then 'key' else delivery end
     where id = o.id;
    r := public.bot_fulfill(o.id, 'auto', null, 'stars ' || p_amount || ' XTR');
    update public.bot_star_payments set status = 'delivered', order_id = o.id, updated_at = now() where id = p.id;
    return jsonb_build_object('result', 'delivered', 'payment_id', p.id, 'order', r, 'lang', v_lang);
end;
$$;

-- نتيجة إعادة النجوم (تلقائياً من البوت أو من المدير)
create or replace function public.bot_stars_refund_result(p_payment_id bigint, p_ok boolean, p_note text, p_by text)
returns jsonb language plpgsql security definer set search_path = public as $$
declare
    p public.bot_star_payments;
begin
    if p_by like 'admin:%' then
        perform public._bot_require_admin(nullif(substr(p_by, 7), '')::bigint);
    elsif p_by <> 'auto' then
        raise exception 'invalid actor' using errcode = '22023';
    end if;
    update public.bot_star_payments
       set status = case when coalesce(p_ok, false) then 'refunded' else status end,
           reason = left(reason || case when coalesce(p_note, '') <> '' then ' | ' || p_note else '' end, 500),
           updated_at = now()
     where id = p_payment_id and status = 'refund_needed'
    returning * into p;
    if not found then
        return jsonb_build_object('changed', false);
    end if;
    if coalesce(p_ok, false) then
        perform public._audit('bot_stars_refunded', 'telegram ' || p.tg_id,
            jsonb_build_object('payment_id', p.id, 'stars', p.amount, 'by', p_by));
    end if;
    return jsonb_build_object('changed', true, 'status', p.status);
end;
$$;

-- للمدير: بيانات دفعة نجوم لإعادتها يدوياً إن فشلت الإعادة التلقائية
create or replace function public.bot_admin_star_payment(p_admin bigint, p_payment_id bigint)
returns jsonb language plpgsql stable security definer set search_path = public as $$
declare
    p public.bot_star_payments;
begin
    perform public._bot_require_admin(p_admin);
    select * into p from public.bot_star_payments where id = p_payment_id;
    if not found then
        return jsonb_build_object('found', false);
    end if;
    return jsonb_build_object('found', true, 'id', p.id, 'tg_id', p.tg_id, 'charge_id', p.charge_id,
        'amount', p.amount, 'status', p.status, 'reason', p.reason, 'order_id', p.order_id,
        'lang', coalesce((select lang from public.bot_users where tg_id = p.tg_id), ''));
end;
$$;

-- ---------- سعر صرف الجنيه محفوظ في قاعدة البيانات ----------
create or replace function public.bot_fx_save(p_egp numeric)
returns void language plpgsql security definer set search_path = public as $$
begin
    if p_egp is null or p_egp <= 10 or p_egp >= 1000 then
        raise exception 'invalid rate' using errcode = '22023';
    end if;
    insert into public.bot_settings (key, value, updated_at)
    values ('fx_egp', jsonb_build_object('egp', round(p_egp, 4), 'at', floor(extract(epoch from now()) * 1000)), now())
    on conflict (key) do update set value = excluded.value, updated_at = now();
end;
$$;

-- البوت يقرأ الإعدادات + آخر سعر صرف في طلب واحد
create or replace function public.bot_shop_config()
returns jsonb language sql stable security definer set search_path = public as $$
    select coalesce((select jsonb_object_agg(key, value) from public.shop_config), '{}'::jsonb)
           || jsonb_build_object(
                'version', (select coalesce(max(id), 0) from public.shop_config_history),
                'fx', (select value from public.bot_settings where key = 'fx_egp'));
$$;

-- الموقع: نفس السابق، بدون وسيلة النجوم (الدفع بالنجوم من داخل البوت فقط)
create or replace function public.get_shop_config()
returns jsonb language sql stable security definer set search_path = public as $$
    select jsonb_build_object(
        'plans',  (select value from public.shop_config where key = 'plans'),
        'custom', (select value from public.shop_config where key = 'custom'),
        'discounts', (select coalesce((select jsonb_object_agg(d.k, (d.v ->> 'pct')::int)
                                         from jsonb_each(c.value) as d(k, v)
                                        where coalesce((d.v ->> 'site')::boolean, false)), '{}'::jsonb)
                        from public.shop_config c where c.key = 'discounts'),
        'methods', (select coalesce(jsonb_agg(m.e) filter (where coalesce((m.e ->> 'enabled')::boolean, true)
                                                              and m.e ->> 'id' <> 'stars'), '[]'::jsonb)
                      from public.shop_config c, jsonb_array_elements(c.value) as m(e) where c.key = 'methods'),
        'links', (select value from public.shop_config where key = 'links'),
        'version', (select coalesce(max(id), 0) from public.shop_config_history));
$$;

-- ---------- فحص الإعدادات: وسيلة النجوم بسعر "عدد النجوم لكل 1$" ----------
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
        if jsonb_typeof(p_value) <> 'array' or jsonb_array_length(p_value) not between 1 and 5 then
            perform public._shop_fail('methods must be a list of 1..5 methods');
        end if;
        for e in select * from jsonb_array_elements(p_value) loop
            if jsonb_typeof(e) <> 'object' then
                perform public._shop_fail('each method must be an object');
            end if;
            v_id := e ->> 'id';
            if v_id is null or v_id not in ('binance', 'paypal', 'redotpay', 'vodafone', 'stars') or v_id = any (ids) then
                perform public._shop_fail('unknown or duplicate payment method');
            end if;
            ids := ids || v_id;
            if public._shop_bool(e -> 'enabled', true) then
                v_any := true;
            end if;
            if v_id = 'stars' then
                -- النجوم: لا حساب تحويل، فقط عدد النجوم مقابل كل 1$
                out := out || jsonb_build_array(jsonb_build_object(
                    'id', v_id,
                    'enabled', public._shop_bool(e -> 'enabled', true),
                    'payTo', '', 'payLink', '', 'payName', '',
                    'rate', public._shop_int(coalesce(e -> 'rate', '100'::jsonb), 10, 1000, 'stars per dollar')));
            else
                v_link := public._shop_text(e -> 'payLink', 0, 300, 'payment link');
                if v_link <> '' and v_link !~ '^https://[^\s"''<>]{4,}$' then
                    perform public._shop_fail('payment link must start with https://');
                end if;
                out := out || jsonb_build_array(jsonb_build_object(
                    'id', v_id,
                    'enabled', public._shop_bool(e -> 'enabled', true),
                    'payTo', public._shop_text(e -> 'payTo', 3, 120, 'payment account'),
                    'payLink', v_link,
                    'payName', public._shop_text(e -> 'payName', 0, 60, 'account name')));
            end if;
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
revoke all on function public._shop_check(text, jsonb) from public, anon, authenticated;

-- ---------- إضافة النجوم لوسائل الدفع (مفعّلة، 100 نجمة = 1$) بعد Binance مباشرة ----------
do $$
declare
    v_new jsonb;
begin
    if exists (select 1 from public.shop_config where key = 'methods')
       and not exists (select 1 from public.shop_config c, jsonb_array_elements(c.value) e
                        where c.key = 'methods' and e ->> 'id' = 'stars') then
        select jsonb_agg(x.e order by x.ord) into v_new
          from (select m.e, case when m.e ->> 'id' = 'binance' then 0 else m.n + 1 end::numeric as ord
                  from public.shop_config c, jsonb_array_elements(c.value) with ordinality as m(e, n)
                 where c.key = 'methods'
                union all
                select '{"id":"stars","enabled":true,"rate":100}'::jsonb, 0.5) x;
        perform public._shop_save('methods', v_new, 'migration: telegram stars');
    end if;
end $$;

-- ---------- إحصائيات المدير: + مبيعات النجوم ----------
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
        'stars_30d',      (select coalesce(sum(pay_amount), 0)::bigint from public.bot_orders
                            where status = 'delivered' and method = 'stars' and decided_at > now() - interval '30 days'),
        'stars_refund',   (select count(*) from public.bot_star_payments where status = 'refund_needed'),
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
revoke all on function public.get_shop_config() from public;
grant execute on function public.get_shop_config() to anon, authenticated, service_role;

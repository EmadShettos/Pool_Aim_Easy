-- =====================================================================
-- Pool Aim Easy — Phase 10: editable site policies
--   Privacy / Refund / Terms (Arabic + English) live in the database.
--   * The website reads them (via its /api/policies function), and the app's
--     "Privacy Policy" button opens the website, so an edit shows everywhere at once.
--   * Only an admin can change them (dashboard), every save keeps the previous
--     version (last 30 per policy) and is written to the audit log.
--   * Text is plain lines: "## " = heading, "- " = bullet, blank line = new paragraph.
--     The site escapes everything, so no HTML/script can be injected.
-- Idempotent: safe to run more than once. Seeds never overwrite your edits.
-- =====================================================================

create table if not exists public.site_policies (
    key        text        not null check (key in ('privacy', 'refund', 'terms')),
    lang       text        not null check (lang in ('ar', 'en')),
    title      text        not null check (char_length(title) between 1 and 80),
    body       text        not null check (char_length(body) between 1 and 20000),
    updated_at timestamptz not null default now(),
    updated_by text,
    primary key (key, lang)
);

create table if not exists public.site_policy_history (
    id         bigint generated always as identity primary key,
    key        text        not null,
    lang       text        not null,
    title      text        not null,
    body       text        not null,
    version_at timestamptz not null,               -- when this version was published
    saved_at   timestamptz not null default now(), -- when it was replaced
    saved_by   text                                -- who had published it
);
create index if not exists site_policy_history_doc_idx on public.site_policy_history (key, lang, id desc);

-- Nobody touches the tables directly: reads and writes go through the functions below.
alter table public.site_policies       enable row level security;
alter table public.site_policy_history enable row level security;
revoke all on public.site_policies       from public, anon, authenticated;
revoke all on public.site_policy_history from public, anon, authenticated;

-- Normalise text: unix newlines, no control chars, no trailing spaces, at most one blank line.
create or replace function public._clean_policy_text(p_text text)
returns text
language sql immutable set search_path = public
as $$
    select btrim(
             regexp_replace(
               regexp_replace(
                 regexp_replace(
                   replace(replace(replace(coalesce(p_text, ''), E'\r\n', E'\n'), E'\r', E'\n'), E'\t', ' '),
                   '[\x01-\x09\x0B-\x1F\x7F]', '', 'g'),
                 E'[ ]+\n', E'\n', 'g'),
               E'\n{3,}', E'\n\n', 'g'),
             E' \n');
$$;

-- Public read (website function, anyone).
create or replace function public.get_site_policies()
returns table (key text, lang text, title text, body text, updated_at timestamptz)
language sql stable security definer set search_path = public
as $$
    select p.key, p.lang, p.title, p.body, p.updated_at
      from public.site_policies p
     order by p.key, p.lang;
$$;

-- Shared save logic (admin only). p_expected = the updated_at the editor loaded;
-- if someone saved in between, the save is refused instead of silently overwriting.
create or replace function public._save_policy(
    p_key      text,
    p_lang     text,
    p_title    text,
    p_body     text,
    p_expected timestamptz,
    p_action   text,
    p_details  jsonb
)
returns timestamptz
language plpgsql volatile security definer set search_path = public
as $$
declare
    v_key   text := lower(btrim(coalesce(p_key, '')));
    v_lang  text := lower(btrim(coalesce(p_lang, '')));
    v_title text := btrim(regexp_replace(coalesce(p_title, ''), '[[:cntrl:]]', ' ', 'g'));
    v_body  text := public._clean_policy_text(p_body);
    v_by    text;
    v_cur   public.site_policies%rowtype;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    if v_key not in ('privacy', 'refund', 'terms') then
        raise exception 'policy must be privacy, refund or terms' using errcode = '22023';
    end if;
    if v_lang not in ('ar', 'en') then
        raise exception 'language must be ar or en' using errcode = '22023';
    end if;
    if char_length(v_title) not between 1 and 80 then
        raise exception 'title must be 1..80 characters' using errcode = '22023';
    end if;
    if char_length(v_body) not between 1 and 20000 then
        raise exception 'text must be 1..20000 characters' using errcode = '22023';
    end if;

    begin
        select u.email into v_by from auth.users u where u.id = auth.uid();
    exception when others then
        v_by := null;
    end;
    v_by := coalesce(v_by, 'system');

    select * into v_cur from public.site_policies p where p.key = v_key and p.lang = v_lang for update;
    if found then
        if p_expected is not null and v_cur.updated_at <> p_expected then
            raise exception 'policy was changed elsewhere' using errcode = '40001';
        end if;
        if v_cur.title = v_title and v_cur.body = v_body then
            return v_cur.updated_at;               -- nothing changed: no new version
        end if;
        insert into public.site_policy_history (key, lang, title, body, version_at, saved_by)
        values (v_key, v_lang, v_cur.title, v_cur.body, v_cur.updated_at, v_cur.updated_by);
        update public.site_policies p
           set title = v_title, body = v_body, updated_at = now(), updated_by = v_by
         where p.key = v_key and p.lang = v_lang;
    else
        insert into public.site_policies (key, lang, title, body, updated_at, updated_by)
        values (v_key, v_lang, v_title, v_body, now(), v_by);
    end if;

    -- keep the last 30 versions of each policy
    delete from public.site_policy_history h
     where h.key = v_key and h.lang = v_lang
       and h.id not in (select h2.id from public.site_policy_history h2
                         where h2.key = v_key and h2.lang = v_lang
                         order by h2.id desc limit 30);

    perform public._audit(p_action, v_key || '/' || v_lang,
        jsonb_build_object('key', v_key, 'lang', v_lang, 'title', v_title, 'chars', char_length(v_body))
        || coalesce(p_details, '{}'::jsonb));
    return now();
end;
$$;

create or replace function public.admin_save_policy(
    p_key      text,
    p_lang     text,
    p_title    text,
    p_body     text,
    p_expected timestamptz default null
)
returns timestamptz
language plpgsql volatile security definer set search_path = public
as $$
begin
    return public._save_policy(p_key, p_lang, p_title, p_body, p_expected, 'policy_saved', '{}'::jsonb);
end;
$$;

create or replace function public.admin_policy_history(p_key text, p_lang text)
returns table (id bigint, title text, body text, version_at timestamptz, saved_at timestamptz, saved_by text)
language plpgsql stable security definer set search_path = public
as $$
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    return query
        select h.id, h.title, h.body, h.version_at, h.saved_at, h.saved_by
          from public.site_policy_history h
         where h.key = lower(btrim(coalesce(p_key, ''))) and h.lang = lower(btrim(coalesce(p_lang, '')))
         order by h.id desc
         limit 30;
end;
$$;

-- Restore an older version (the current one is kept in history, so this is reversible too).
create or replace function public.admin_restore_policy(p_id bigint, p_expected timestamptz default null)
returns timestamptz
language plpgsql volatile security definer set search_path = public
as $$
declare
    v public.site_policy_history%rowtype;
begin
    if not public._is_trusted() then
        raise exception 'not allowed' using errcode = '42501';
    end if;
    select * into v from public.site_policy_history h where h.id = p_id;
    if not found then
        raise exception 'version not found' using errcode = 'P0002';
    end if;
    return public._save_policy(v.key, v.lang, v.title, v.body, p_expected, 'policy_restored',
        jsonb_build_object('version_at', v.version_at));
end;
$$;

-- Audit log: policy edits appear under the "announcements" category.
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
        when 'ann'  then array['announcement_sent', 'announcement_ended', 'policy_saved', 'policy_restored']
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
        when 'ann'  then array['announcement_sent', 'announcement_ended', 'policy_saved', 'policy_restored']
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

-- Permissions: only the public read is open; the rest is admin (checked inside) or internal.
revoke all on function public._clean_policy_text(text)                                            from public, anon, authenticated;
revoke all on function public._save_policy(text, text, text, text, timestamptz, text, jsonb)      from public, anon, authenticated;
revoke all on function public.get_site_policies()                                                 from public;
revoke all on function public.admin_save_policy(text, text, text, text, timestamptz)              from public, anon;
revoke all on function public.admin_policy_history(text, text)                                    from public, anon;
revoke all on function public.admin_restore_policy(bigint, timestamptz)                           from public, anon;
grant execute on function public.get_site_policies()                                    to anon, authenticated;
grant execute on function public.admin_save_policy(text, text, text, text, timestamptz) to authenticated;
grant execute on function public.admin_policy_history(text, text)                       to authenticated;
grant execute on function public.admin_restore_policy(bigint, timestamptz)              to authenticated;

-- Initial text (the policies that were on the website). Never overwrites later edits.
insert into public.site_policies (key, lang, title, body, updated_by)
values
    ('privacy', 'ar', $pol$سياسة الخصوصية$pol$, $pol$## ما الذي يجمعه التطبيق

- معرّف جهاز مجهول يُشتق داخل التطبيق، ورقم عرض من 6 أرقام.
- الاسم الذي تكتبه بنفسك (اختياري).
- إصدار التطبيق، ووقت آخر استخدام، وحالة اشتراكك.

## ما الذي لا نجمعه

لا نصل إلى جهات اتصالك أو صورك أو موقعك أو رسائلك، ولا نطلب بريدك أو رقم هاتفك داخل التطبيق.

## لماذا نستخدم البيانات

لتفعيل اشتراكك والتحقق منه، ومنع إساءة الاستخدام، وإظهار إعلانات التحديث داخل التطبيق.

## التخزين والمشاركة

تُحفظ البيانات لدى مزوّد قاعدة بيانات سحابي (Supabase) خلف قواعد حماية لا تسمح بقراءتها إلا للإدارة. لا نبيع بياناتك ولا نشاركها مع معلنين.

## مدة الاحتفاظ وحذف البيانات

تُحذف تلقائياً الأجهزة المجانية غير النشطة منذ 90 يوماً. ويمكنك طلب حذف بيانات جهازك في أي وقت عبر وسائل التواصل.

## بيانات الدفع

رقم العملية وصورة الإيصال اللذان ترسلهما يُستخدمان فقط للتحقق من الدفع ومعالجة الاسترجاع إن طلبته. لا نطلب منك أبداً كلمات مرور أو رموز تحقق أو بيانات بطاقتك.

بيانات الطلب التي ترسلها عبر تليجرام أو واتساب أو البريد تخضع أيضاً لسياسات تلك الخدمات. هذا الموقع لا يحفظ أي بيانات على خوادمنا؛ سجل «طلباتك» محفوظ في متصفحك فقط.$pol$, 'initial'),
    ('refund', 'ar', $pol$سياسة الاسترجاع$pol$, $pol$الاشتراك منتج رقمي يُفعَّل على جهازك فور تأكيد الدفع، لذلك نتعامل مع الاسترجاع بهذه القواعد:

## متى يحق لك الاسترجاع الكامل

- إذا وصلنا المبلغ وتعذّر تفعيل اشتراكك لسبب من جهتنا ولم نحلّ المشكلة خلال 48 ساعة من تواصلك.
- إذا دفعت مرتين للطلب نفسه بالخطأ، نعيد المبلغ المكرر.

## فرق المبلغ

- إذا وصلنا أقل من المطلوب، نطلب منك إكمال الفرق قبل التفعيل، أو نعيد ما وصلنا إن لم ترغب في الإكمال.
- إذا وصلنا أكثر من المطلوب، نعيد الفرق أو نحوّله إلى مدة إضافية حسب اختيارك.
- رسوم التحويل التي تفرضها وسيلة الدفع على المُرسِل يتحملها المُرسِل.

## متى لا يحق الاسترجاع

- بعد تفعيل الاشتراك واستخدامه، أو بعد إرسال مفتاح تفعيل لم يُستخدم بعد طلبك له.
- تغيير الرأي، أو عدم توافق جهازك مع متطلبات التطبيق المذكورة في صفحة التحميل.
- التحويل إلى حساب غير الحساب الظاهر في نافذة الطلب على هذا الموقع.
- الحظر بسبب مخالفة شروط الاستخدام.

الأيام المجانية هدية مع الباقة، ولا تُحتسب لها قيمة عند الاسترجاع.

## كيف تطلب الاسترجاع

راسلنا خلال 7 أيام من الدفع مع رقم الطلب ومعرّف الجهاز ورقم العملية وصورة الإيصال. نرد خلال 48 ساعة، ويُعاد المبلغ بنفس وسيلة الدفع خلال 3 إلى 10 أيام عمل حسب الوسيلة. المبالغ بالجنيه المصري تُعاد بنفس قيمتها بالجنيه التي دفعتها.$pol$, 'initial'),
    ('terms', 'ar', $pol$شروط الاستخدام$pol$, $pol$## الترخيص

كل اشتراك يخص جهازاً واحداً ولمدة الباقة المختارة. لا يجوز بيع المفاتيح أو مشاركتها أو إعادة توزيعها.

## الاستخدام

- التطبيق أداة مساعدة بصرية تُعرض على شاشتك. أنت المسؤول عن طريقة استخدامه.
- التطبيق غير تابع لأي مطوّر ألعاب ولا معتمد منه. قد تمنع بعض الألعاب استخدام أدوات مساعدة؛ راجع شروط اللعبة قبل الاستخدام، فالاستخدام على مسؤوليتك.

## الدفع والتفعيل

- الأسعار محددة بالدولار الأمريكي، والمبالغ بالعملات الأخرى تحويل بسعر صرف يوم الطلب.
- نقبل الدفع فقط عبر الوسائل والحسابات الظاهرة في نافذة الطلب على هذا الموقع، ولا نطلب الدفع لأي حساب آخر.
- يُعالَج الطلب بعد وصول رقم العملية وصورة الإيصال والتحقق من وصول المبلغ. الطلب بلا إثبات لا يُفعَّل.
- الأيام المجانية عرض ترويجي قد يتغير أو يتوقف، ولا يؤثر التغيير على الطلبات المدفوعة قبله.
- كود الخصم واحد لكل طلب، ويُطبَّق على سعر الباقة فقط.

## الإيقاف

يحق لنا إيقاف الاشتراك دون استرجاع عند مشاركة المفاتيح، أو إلغاء الدفع بعد التفعيل، أو إرسال إيصال معدَّل أو مزوَّر، أو محاولة التلاعب بالتطبيق أو بخدماتنا.

## إخلاء المسؤولية

يُقدَّم التطبيق «كما هو». نعمل على دقته واستقراره، لكن لا نضمن خلوّه التام من الأخطاء، ولا نتحمل أي خسارة غير مباشرة ناتجة عن استخدامه.

## التعديلات

قد نحدّث هذه الشروط، ويسري التحديث من تاريخ نشره على هذه الصفحة.$pol$, 'initial'),
    ('privacy', 'en', $pol$Privacy Policy$pol$, $pol$## What the app collects

- An anonymous device ID derived inside the app, and a 6-digit display number.
- A name you type yourself (optional).
- App version, last-active time and your subscription status.

## What we don't collect

No access to your contacts, photos, location or messages. The app does not ask for your email or phone number.

## Why we use it

To activate and verify your subscription, prevent abuse, and show update announcements in the app.

## Storage and sharing

Data is stored with a cloud database provider (Supabase) behind access rules that only admins can read. We don't sell your data or share it with advertisers.

## Retention and deletion

Free devices inactive for 90 days are deleted automatically. You can ask us to delete your device's data at any time.

## Payment details

The transaction ID and receipt screenshot you send are used only to verify your payment and to handle a refund if you ask for one. We never ask for passwords, verification codes or card details.

Order details you send by Telegram, WhatsApp or email are also subject to those services' policies. This website stores nothing on our servers; your "orders" history lives only in your browser.$pol$, 'initial'),
    ('refund', 'en', $pol$Refund Policy$pol$, $pol$A subscription is a digital product activated on your device once payment is confirmed, so refunds follow these rules:

## When you get a full refund

- If we received your payment, cannot activate your plan for a reason on our side, and don't resolve it within 48 hours of your message.
- If you were charged twice for the same order, we refund the duplicate.

## Amount differences

- If we receive less than the order total, we ask you to send the difference before activation, or refund what arrived if you'd rather not.
- If we receive more, we refund the difference or turn it into extra days, as you prefer.
- Transfer fees your payment method charges the sender are paid by the sender.

## When refunds don't apply

- After the plan has been activated and used, or after an activation key you asked for has been sent.
- Change of mind, or a device that doesn't meet the requirements listed on the download page.
- Payment sent to any account other than the one shown in this website's order window.
- Suspension for breaking the Terms of Service.

Bonus days are a free gift with the plan and carry no value in a refund.

## How to ask

Message us within 7 days of payment with your order ref, device ID, transaction ID and receipt screenshot. We reply within 48 hours; refunds go back to the same payment method within 3–10 business days. Payments made in Egyptian pounds are refunded as the same amount in pounds.$pol$, 'initial'),
    ('terms', 'en', $pol$Terms of Service$pol$, $pol$## License

Each subscription covers one device for the chosen period. Keys may not be sold, shared or redistributed.

## Use

- The app is a visual helper drawn on your screen. You are responsible for how you use it.
- The app is not affiliated with or endorsed by any game developer. Some games forbid helper tools; check a game's terms before using it, at your own risk.

## Payment and activation

- Prices are set in US dollars; amounts in other currencies are converted at the day's rate when you order.
- We accept payment only through the methods and accounts shown in this website's order window, and never ask for payment to any other account.
- An order is processed once we have the transaction ID and receipt screenshot and have confirmed the payment arrived. Orders without proof are not activated.
- Bonus days are a promotion that may change or end; changes don't affect orders paid before them.
- One discount code per order, applied to the plan price only.

## Suspension

We may suspend a plan without refund for key sharing, payment reversal after activation, a modified or forged receipt, or attempts to tamper with the app or our services.

## Disclaimer

The app is provided "as is". We work for accuracy and stability but don't guarantee it is error-free, and aren't liable for indirect losses from its use.

## Changes

We may update these terms; changes apply from the date they're posted on this page.$pol$, 'initial')
on conflict (key, lang) do nothing;

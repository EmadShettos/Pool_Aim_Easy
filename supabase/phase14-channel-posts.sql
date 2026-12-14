-- =====================================================================
-- Phase 14: منشورات القناة من البوت (للمدير فقط)
-- يكتب المدير المنشور داخل البوت، ويراه معاينةً بالأزرار، ثم يضغط «نشر».
-- هذا الملف يضمن:
--   1) لا يُنشر نفس المنشور مرتين حتى لو ضُغط زر النشر مرتين بسرعة (حجز ذري).
--   2) سجل لكل منشور (من نشره، في أي قناة، رقم الرسالة، النتيجة).
--   3) لا يستطيع أحد غير المدير استدعاء الدوال، ولا يصل أي عميل للجدول.
-- آمن للتشغيل أكثر من مرة.
-- =====================================================================

create table if not exists public.bot_channel_posts (
    id          bigint generated always as identity primary key,
    admin_tg    bigint      not null,
    src_msg     bigint      not null,
    channel     text        not null check (channel ~ '^@[A-Za-z][A-Za-z0-9_]{4,31}$'),
    buttons     text[]      not null default '{}',
    channel_msg bigint,
    status      text        not null default 'sending' check (status in ('sending', 'sent', 'failed')),
    error       text        check (error is null or length(error) <= 300),
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now(),
    constraint bot_channel_posts_once unique (admin_tg, src_msg)
);

alter table public.bot_channel_posts enable row level security;
revoke all on public.bot_channel_posts from public, anon, authenticated;

-- حجز المنشور قبل إرساله للقناة. يرجع رقم الحجز، أو null إن كان قيد النشر أو نُشر فعلاً.
-- المحاولة الفاشلة (أو المعلّقة أكثر من دقيقتين بسبب انقطاع) يمكن إعادتها.
create or replace function public.bot_channel_claim(p_admin bigint, p_src_msg bigint, p_channel text, p_buttons jsonb)
returns bigint language plpgsql security definer set search_path = public as $$
declare
    v_id bigint;
    v_buttons text[];
begin
    perform public._bot_require_admin(p_admin);
    if p_src_msg is null or p_src_msg < 1 then
        raise exception 'bad message' using errcode = '22023';
    end if;
    if p_channel is null or p_channel !~ '^@[A-Za-z][A-Za-z0-9_]{4,31}$' then
        raise exception 'bad channel' using errcode = '22023';
    end if;
    if p_buttons is not null and jsonb_typeof(p_buttons) <> 'array' then
        raise exception 'bad buttons' using errcode = '22023';
    end if;
    select coalesce(array_agg(b order by b), '{}') into v_buttons
    from (select distinct b from jsonb_array_elements_text(coalesce(p_buttons, '[]'::jsonb)) b
          where b in ('buy', 'prices', 'download', 'support')) s;

    insert into public.bot_channel_posts (admin_tg, src_msg, channel, buttons)
    values (p_admin, p_src_msg, p_channel, v_buttons)
    on conflict on constraint bot_channel_posts_once do update
        set status = 'sending', channel = excluded.channel, buttons = excluded.buttons,
            error = null, channel_msg = null, updated_at = now()
        where bot_channel_posts.status = 'failed'
           or (bot_channel_posts.status = 'sending' and bot_channel_posts.updated_at < now() - interval '2 minutes')
    returning id into v_id;
    return v_id;
end;
$$;

-- نتيجة النشر: sent مع رقم رسالة القناة، أو failed مع سبب مختصر.
create or replace function public.bot_channel_result(p_admin bigint, p_id bigint, p_ok boolean, p_channel_msg bigint, p_error text)
returns boolean language plpgsql security definer set search_path = public as $$
declare
    v_channel text;
begin
    perform public._bot_require_admin(p_admin);
    update public.bot_channel_posts
       set status = case when coalesce(p_ok, false) then 'sent' else 'failed' end,
           channel_msg = case when coalesce(p_ok, false) then p_channel_msg end,
           error = case when coalesce(p_ok, false) then null else left(coalesce(p_error, 'unknown'), 300) end,
           updated_at = now()
     where id = p_id and admin_tg = p_admin and status = 'sending'
    returning channel into v_channel;
    if not found then
        return false;
    end if;
    if coalesce(p_ok, false) then
        perform public._audit('bot_channel_post', v_channel,
            jsonb_build_object('by', 'admin:' || p_admin, 'message', p_channel_msg));
    end if;
    return true;
end;
$$;

drop function if exists public.bot_channel_claim(bigint, bigint, text, text[]);
revoke all on function public.bot_channel_claim(bigint, bigint, text, jsonb) from public, anon, authenticated;
revoke all on function public.bot_channel_result(bigint, bigint, boolean, bigint, text) from public, anon, authenticated;
grant execute on function public.bot_channel_claim(bigint, bigint, text, jsonb) to service_role;
grant execute on function public.bot_channel_result(bigint, bigint, boolean, bigint, text) to service_role;

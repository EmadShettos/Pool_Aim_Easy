-- =====================================================================
-- Phase 15: فهارس للمفاتيح الأجنبية التي نبّه عليها مستشار Supabase
-- تسرّع حذف/تعديل الصف الأصلي (طلب أو مستخدم) بدل فحص الجدول كله، ولا تغيّر أي سلوك.
-- آمن للتشغيل أكثر من مرة.
-- =====================================================================

create index if not exists bot_star_payments_order_idx on public.bot_star_payments (order_id);
create index if not exists app_settings_updated_by_idx on public.app_settings (updated_by);

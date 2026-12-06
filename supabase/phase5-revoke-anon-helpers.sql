-- =====================================================================
-- Pool Aim Easy - Phase 5: remove anon access from internal helpers
-- Safe to run more than once (idempotent).
-- Only the dashboard (signed-in admin) calls is_admin(); the app never does.
-- =====================================================================

revoke execute on function public.is_admin() from public, anon;
grant  execute on function public.is_admin() to authenticated;

revoke execute on function public._premium_now(boolean, timestamptz) from public, anon;
grant  execute on function public._premium_now(boolean, timestamptz) to authenticated;

notify pgrst, 'reload schema';

// /api/shop => إعدادات المتجر الموحّدة (الباقات والأسعار وأكواد الخصم العامة ووسائل الدفع وروابط التواصل)
// كما يحفظها المدير من لوحة بوت تليجرام. نفس المصدر الذي يقرأ منه البوت، فيتطابق الموقع والبوت دائماً.
// إن تعذّر الوصول لقاعدة البيانات تُستخدم آخر نسخة ناجحة، وإلا تعمل الصفحة بقيمها الاحتياطية.
import { callRpc } from "../../lib/supabase.js";

const FRESH_MS = 30 * 1000;            // يمتص الطلبات المتتالية؛ التعديل يظهر خلال دقيقة تقريباً
const STALE_MS = 24 * 60 * 60 * 1000;  // عند تعطل قاعدة البيانات مؤقتاً تُستخدم آخر نسخة ناجحة

let memo = { at: 0, config: null };

const PLAN_IDS = ["day", "week", "month", "m3", "m6", "year"];
const METHOD_IDS = ["binance", "paypal", "redotpay", "vodafone"];
const isInt = (v, lo, hi) => Number.isInteger(v) && v >= lo && v <= hi;
const isMoney = (v) => typeof v === "number" && isFinite(v) && v >= 0 && v <= 1000;
const str = (v, max) => (typeof v === "string" && v.length <= max && !/[<>\x00-\x1f\x7f]/.test(v) ? v.trim() : null);

// فحص صارم لكل قسم؛ القسم غير الصالح يُحذف فتستخدم الصفحة قيمتها الاحتياطية له
export function cleanConfig(c) {
  if (!c || typeof c !== "object") return null;
  const out = {};
  if (Array.isArray(c.plans)) {
    const plans = c.plans.filter((p) => p && PLAN_IDS.includes(p.id) && isInt(p.days, 1, 3650) && isInt(p.bonus, 0, 365) && isMoney(p.usd))
      .map((p) => ({ id: p.id, days: p.days, bonus: p.bonus, usd: p.usd, hidden: p.hidden === true }));
    if (plans.length && plans.some((p) => !p.hidden && p.usd > 0)) out.plans = plans;
  }
  const cu = c.custom;
  if (cu && isMoney(cu.perMonthUsd) && isInt(cu.bonus, 0, 365) && isInt(cu.min, 1, 24) && isInt(cu.max, 1, 24) && cu.max >= cu.min) {
    out.custom = { perMonthUsd: cu.perMonthUsd, bonus: cu.bonus, min: cu.min, max: cu.max, hidden: cu.hidden === true };
  }
  if (c.discounts && typeof c.discounts === "object" && !Array.isArray(c.discounts)) {
    const d = {};
    for (const [k, v] of Object.entries(c.discounts)) if (/^[A-Z0-9]{3,20}$/.test(k) && isInt(v, 1, 90)) d[k] = v;
    out.discounts = d;
  }
  if (Array.isArray(c.methods)) {
    const methods = c.methods.filter((m) => m && METHOD_IDS.includes(m.id) && str(m.payTo, 120) && (m.payLink === "" || /^https:\/\/[^\s"'<>]{4,300}$/.test(String(m.payLink || ""))))
      .map((m) => ({ id: m.id, payTo: str(m.payTo, 120), payLink: m.payLink || "", payName: str(m.payName || "", 60) || "" }));
    if (methods.length) out.methods = methods;
  }
  const l = c.links;
  if (l && /^[A-Za-z][A-Za-z0-9_]{4,31}$/.test(String(l.telegramUser || "")) && /^https:\/\/t\.me\/[A-Za-z0-9_+/]{3,64}$/.test(String(l.channel || ""))) {
    out.links = { telegramUser: l.telegramUser, channel: l.channel };
  }
  return Object.keys(out).length ? out : null;
}

const json = (body, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff"
    }
  });

export async function onRequestGet() {
  const now = Date.now();
  if (memo.config && now - memo.at < FRESH_MS) return json({ ok: true, config: memo.config });
  const config = cleanConfig(await callRpc("get_shop_config"));
  if (config) {
    memo = { at: now, config };
    return json({ ok: true, config });
  }
  if (memo.config && now - memo.at < STALE_MS) return json({ ok: true, config: memo.config, stale: true });
  return json({ ok: false }, 502);
}

// للاختبار فقط
export function _resetCache() {
  memo = { at: 0, config: null };
}

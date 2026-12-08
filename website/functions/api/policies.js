// /api/policies => نصوص السياسات (الخصوصية والاسترجاع والشروط) كما حفظتها من لوحة التحكم.
// الموقع يقرأ من هنا، وزر «سياسة الخصوصية» في التطبيق يفتح الموقع، فيظهر أي تعديل في الاثنين معاً.
import { callRpc } from "../../lib/supabase.js";

const KEYS = new Set(["privacy", "refund", "terms"]);
const LANGS = new Set(["ar", "en"]);
const FRESH_MS = 10 * 1000;            // يمتص الطلبات المتتالية؛ التعديل يظهر خلال ثوانٍ
const STALE_MS = 24 * 60 * 60 * 1000;  // إن تعطّلت قاعدة البيانات مؤقتاً تُستخدم آخر نسخة ناجحة

let memo = { at: 0, items: null };

export function cleanItems(rows) {
  if (!Array.isArray(rows)) return [];
  const out = [];
  for (const r of rows) {
    if (!r || !KEYS.has(r.key) || !LANGS.has(r.lang)) continue;
    const title = typeof r.title === "string" ? r.title.slice(0, 80) : "";
    const body = typeof r.body === "string" ? r.body.slice(0, 20000) : "";
    if (!title || !body) continue;
    out.push({ key: r.key, lang: r.lang, title, body, updated_at: typeof r.updated_at === "string" ? r.updated_at : null });
  }
  return out;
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
  if (memo.items && now - memo.at < FRESH_MS) return json({ ok: true, items: memo.items });
  const items = cleanItems(await callRpc("get_site_policies"));
  if (items.length) {
    memo = { at: now, items };
    return json({ ok: true, items });
  }
  if (memo.items && now - memo.at < STALE_MS) return json({ ok: true, items: memo.items, stale: true });
  return json({ ok: false }, 502);
}

// للاختبار فقط
export function _resetCache() {
  memo = { at: 0, items: null };
}

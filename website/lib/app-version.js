// رقم آخر إصدار رسمي للتطبيق (مثل 1.0.238)، لعرضه في الموقع تلقائياً بعد كل تحديث.
// يُقرأ داخل Cloudflare فقط (اسم المستودع لا يظهر للزوار):
//   1) موجز إصدارات GitHub (releases.atom): ليس من واجهة API فلا يخضع لحدودها.
//   2) احتياطياً واجهة GitHub الرسمية.
// النسخة الرسمية دائماً هي الإصدار ذو الوسم "latest"، ونصّه يحمل build=رقم البناء،
// ورقم الإصدار في التطبيق = 1.0.<رقم البناء> (app/build.gradle.kts).

import { latestFile } from "./mediafire.js";

const REPO = "EmadShettos/Pool_Aim_Easy";
const FEED_URL = `https://github.com/${REPO}/releases.atom`;
const API_URL = `https://api.github.com/repos/${REPO}/releases/tags/latest`;
const TIMEOUT_MS = 5000;
const FRESH_MS = 10 * 60 * 1000; // يظهر الإصدار الجديد خلال دقائق
const STALE_MS = 7 * 24 * 60 * 60 * 1000; // إن تعطّل GitHub تُعرض آخر قيمة معروفة حتى أسبوع
const HEADERS = { "User-Agent": "PoolAimEasy-site", Accept: "application/atom+xml, application/json;q=0.9, */*;q=0.5" };

let memo = { at: 0, value: null };

export const versionFromBuild = (build) => {
  const n = Number(build);
  return Number.isInteger(n) && n > 0 && n < 10_000_000 ? `1.0.${n}` : null;
};

// يجد مدخل الإصدار ذي الوسم latest في الموجز ويستخرج build=N من نصه
export function buildFromFeed(xml) {
  const text = String(xml || "");
  const entries = text.match(/<entry[\s>][\s\S]*?<\/entry>/g) || [];
  for (const e of entries) {
    const links = [...e.matchAll(/<link\b[^>]*\bhref="([^"]+)"/g)].map((m) => m[1]);
    const ids = (e.match(/<id>([^<]+)<\/id>/) || [])[1] || "";
    const isLatest = links.some((h) => /\/releases\/tag\/latest$/.test(h)) || /\/latest$/.test(ids);
    if (!isLatest) continue;
    const m = e.match(/build=(\d{1,7})(?!\d)/);
    return m ? Number(m[1]) : null;
  }
  return null;
}

export function buildFromApi(json) {
  if (!json || json.tag_name !== "latest") return null;
  const m = String(json.body || "").match(/build=(\d{1,7})(?!\d)/);
  return m ? Number(m[1]) : null;
}

async function fetchText(url, fetchImpl) {
  const r = await fetchImpl(url, { headers: HEADERS, signal: AbortSignal.timeout(TIMEOUT_MS) });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.text();
}

// رقم البناء من اسم ملف MediaFire (PoolAimEasy-<build>.apk) — يعمل بعد جعل المستودع خاصاً
export function buildFromName(name) {
  const m = String(name || "").match(/-(\d{1,7})\.apk$/i);
  return m ? Number(m[1]) : null;
}

async function fetchLatest(fetchImpl) {
  // المصدر الأساسي: اسم ملف MediaFire (عام، لا يحتاج GitHub)
  try {
    const f = await latestFile(fetchImpl);
    const v = versionFromBuild(buildFromName(f && f.name));
    if (v) return { version: v, source: "mediafire" };
  } catch (_) {
    // نرجع لموجز GitHub (يعمل ما دام المستودع عاماً)
  }
  try {
    const v = versionFromBuild(buildFromFeed(await fetchText(FEED_URL, fetchImpl)));
    if (v) return { version: v, source: "feed" };
  } catch (_) {
    // نجرّب المصدر الاحتياطي
  }
  try {
    const v = versionFromBuild(buildFromApi(JSON.parse(await fetchText(API_URL, fetchImpl))));
    if (v) return { version: v, source: "api" };
  } catch (_) {
    // لا مصدر متاح الآن
  }
  return null;
}

// يعيد { version, source } أو null. لا يرمي أخطاء أبداً.
export async function latestAppVersion({ fetchImpl = fetch, now = Date.now() } = {}) {
  if (memo.value && now - memo.at < FRESH_MS) return memo.value;
  // بعد فشل نتجنب تكرار الطلب لمدة دقيقة حتى لا نُثقل على GitHub
  const coolingDown = memo.failAt && now - memo.failAt < 60_000;
  const fresh = coolingDown ? null : await fetchLatest(fetchImpl);
  if (fresh) {
    memo = { at: now, value: fresh, failAt: 0 };
    return fresh;
  }
  if (!coolingDown) memo = { ...memo, failAt: now };
  if (memo.value && now - memo.at < STALE_MS) return { ...memo.value, stale: true };
  return null;
}

// للاختبار فقط
export function _resetVersionCache() {
  memo = { at: 0, value: null, failAt: 0 };
}

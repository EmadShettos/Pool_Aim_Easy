// منطق زر التحميل: يقرأ مجلد MediaFire العام ويعيد أحدث ملف APK فيه.
// يعمل داخل Cloudflare Pages Functions (functions/download/*). لا يحتاج تسجيل دخول ولا أسراراً.

export const FOLDER_KEY = "5rysz7yk3nrnd";
// الرابط بالمفتاح فقط: تغيير اسم المجلد في MediaFire لا يؤثر عليه
export const FOLDER_URL = "https://www.mediafire.com/folder/5rysz7yk3nrnd";

const API_URL =
  "https://www.mediafire.com/api/1.5/folder/get_content.php?response_format=json&content_type=files&folder_key=" +
  FOLDER_KEY;
const TIMEOUT_MS = 5000;
const FRESH_MS = 5 * 60 * 1000;        // نتيجة ناجحة تُستخدم 5 دقائق: الملف الجديد يظهر خلال دقائق
const STALE_MS = 24 * 60 * 60 * 1000;  // إن تعطّل MediaFire مؤقتاً تُستخدم آخر نتيجة ناجحة حتى 24 ساعة
const KEY_RE = /^[a-z0-9]{6,32}$/i;

let memo = { at: 0, file: null };

function isMediafireUrl(u) {
  try {
    const x = new URL(u);
    return x.protocol === "https:" && (x.hostname === "www.mediafire.com" || x.hostname === "mediafire.com");
  } catch {
    return false;
  }
}

function createdTime(f) {
  const t = Date.parse(String(f.created || "").replace(" ", "T") + "Z");
  return Number.isFinite(t) ? t : 0;
}

// أحدث ملف APK عام في المجلد (أو أحدث ملف عام إن لم يوجد APK)
export function pickFile(json) {
  const content = (json && (json.response || json).folder_content) || null;
  const files = content && Array.isArray(content.files) ? content.files : [];
  const usable = files.filter(
    (f) => f && KEY_RE.test(String(f.quickkey || "")) && String(f.privacy || "public") === "public"
  );
  if (!usable.length) return null;
  const apks = usable.filter((f) => /\.apk$/i.test(String(f.filename || "")));
  const list = (apks.length ? apks : usable).slice().sort((a, b) => createdTime(b) - createdTime(a));
  const f = list[0];
  const name = String(f.filename || "app.apk");
  const link =
    f.links && typeof f.links.normal_download === "string" && isMediafireUrl(f.links.normal_download)
      ? f.links.normal_download
      : "https://www.mediafire.com/file/" + f.quickkey + "/" + encodeURIComponent(name) + "/file";
  const size = Number(f.size);
  return {
    url: link,
    name,
    sizeMB: Number.isFinite(size) && size > 0 ? Math.max(0.1, size / 1048576).toFixed(1) : "",
    date: String(f.created || "").slice(0, 10)
  };
}

// يعيد الملف أو null (حينها يفتح الزر صفحة المجلد)
export async function latestFile(fetchImpl = fetch, now = Date.now()) {
  if (memo.file && now - memo.at < FRESH_MS) return memo.file;
  const ctl = new AbortController();
  const timer = setTimeout(() => ctl.abort(), TIMEOUT_MS);
  try {
    const r = await fetchImpl(API_URL, { headers: { Accept: "application/json" }, signal: ctl.signal });
    if (r.ok) {
      const file = pickFile(await r.json());
      if (file) {
        memo = { at: now, file };
        return file;
      }
    }
  } catch {
    // يُكمل إلى النتيجة السابقة أو صفحة المجلد
  } finally {
    clearTimeout(timer);
  }
  return memo.file && now - memo.at < STALE_MS ? memo.file : null;
}

// الرابط المباشر لملف APK الأحدث: صفحة MediaFire تحوي الرابط إمّا مُعمّى في data-scrambled-url (Base64)
// أو صريحاً في href زر التحميل. يعيد الرابط أو null (حينها يرجع التطبيق لمصدره الاحتياطي).
export async function directLink(fetchImpl = fetch, now = Date.now()) {
  const f = await latestFile(fetchImpl, now);
  if (!f || !isMediafireUrl(f.url)) return null;
  const ctl = new AbortController();
  const timer = setTimeout(() => ctl.abort(), TIMEOUT_MS);
  try {
    const r = await fetchImpl(f.url, {
      headers: { "User-Agent": "Mozilla/5.0", Accept: "text/html,application/xhtml+xml" },
      redirect: "follow",
      signal: ctl.signal
    });
    if (!r.ok) return null;
    const html = await r.text();
    const direct = (u) => /^https?:\/\/download[^\s"'<>]+\.apk(\?|$)/i.test(u) ? u : null;
    const scrambled = html.match(/data-scrambled-url="([^"]+)"/);
    if (scrambled) {
      try {
        const u = direct(atob(scrambled[1]));
        if (u) return u;
      } catch {
        // تجاهل التعمية غير الصالحة ونجرّب الرابط الصريح
      }
    }
    const href = html.match(/href="(https?:\/\/download[0-9]*\.mediafire\.com\/[^"'<>]+\.apk[^"'<>]*)"/i);
    if (href && direct(href[1])) return href[1];
    return null;
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

// للاختبار فقط
export function _resetCache() {
  memo = { at: 0, file: null };
}

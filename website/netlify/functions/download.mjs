// زر التحميل في الموقع:
//   /download       => يحوّل العميل إلى صفحة تحميل الملف الموجود داخل مجلد MediaFire مباشرة
//   /download/info  => اسم الملف وحجمه وتاريخ رفعه (تعرضها بطاقة التحميل)
// يقرأ المجلد العام عبر واجهة MediaFire العامة (بلا تسجيل دخول ولا أسرار).
// إن تعذّر ذلك لأي سبب يُحوَّل العميل إلى صفحة المجلد نفسها، فلا يتعطل التحميل أبداً.

const FOLDER_KEY = "5rysz7yk3nrnd";
const FOLDER_URL = "https://www.mediafire.com/folder/5rysz7yk3nrnd/Pool+Aim+Shettos+Beta";
const API_URL =
  "https://www.mediafire.com/api/1.5/folder/get_content.php?response_format=json&content_type=files&folder_key=" +
  FOLDER_KEY;
const TIMEOUT_MS = 5000;
const CDN_CACHE = "public, durable, max-age=300, stale-while-revalidate=600"; // 5 دقائق: يظهر الملف الجديد خلال دقائق
const KEY_RE = /^[a-z0-9]{6,32}$/i;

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
  const link = f.links && typeof f.links.normal_download === "string" && isMediafireUrl(f.links.normal_download)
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

async function readFolder() {
  const r = await fetch(API_URL, {
    headers: { Accept: "application/json" },
    signal: AbortSignal.timeout(TIMEOUT_MS)
  });
  if (!r.ok) throw new Error("mediafire " + r.status);
  return pickFile(await r.json());
}

const redirect = (to, cached) =>
  new Response(null, {
    status: 302,
    headers: {
      Location: to,
      "Cache-Control": "no-store",
      ...(cached ? { "Netlify-CDN-Cache-Control": CDN_CACHE } : {})
    }
  });

const json = (body, cached) =>
  new Response(JSON.stringify(body), {
    status: 200,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
      ...(cached ? { "Netlify-CDN-Cache-Control": CDN_CACHE } : {})
    }
  });

export default async (req) => {
  const info = new URL(req.url).pathname.replace(/\/+$/, "").endsWith("/info");
  if (req.method !== "GET" && req.method !== "HEAD") return new Response(null, { status: 405, headers: { Allow: "GET, HEAD" } });
  let file = null;
  try {
    file = await readFolder();
  } catch {
    file = null;
  }
  if (info) return json(file ? { ok: true, name: file.name, sizeMB: file.sizeMB, date: file.date } : { ok: false }, !!file);
  return file ? redirect(file.url, true) : redirect(FOLDER_URL, false);
};

export const config = { path: ["/download", "/download/info"] };

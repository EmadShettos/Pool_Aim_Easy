// رفع نسخة التطبيق الرسمية إلى مجلد MediaFire من داخل Cloudflare.
// MediaFire يتجاهل كل طلبات خوادم GitHub، بينما يجيب Cloudflare بشكل طبيعي؛ لذلك يعمل الرفع هنا
// ويكتفي GitHub بإرسال الإشارة (موقّعة بشهادة OIDC). كل العناوين ثابتة: لا يُقبل أي رابط من الطلب.

import { FOLDER_KEY, pickFile } from "./mediafire.js";

export const REPO = "EmadShettos/Pool_Aim_Easy";
export const MIRROR_API_VERSION = 10;
const ASSET = "EmadShettos-PoolAim.apk";
const VER = "1.5";
const DEFAULT_APP_ID = "42511";
const KEY_RE = /^[a-z0-9]{6,32}$/i;
const API_TIMEOUT_MS = 25_000;
const TRANSFER_TIMEOUT_MS = 180_000;
const MAX_POLLS = 20;
const MAX_DELETE_PER_CALL = 35; // حد Cloudflare المجاني 50 طلباً فرعياً: دخول + شهادة + 5 صفحات قائمة + 35 حذفاً + فحص = 43
const MAX_LIST_CHUNKS = 5;

// وصف آمن لرد غير متوقع: الحالة ورقم مرجع Cloudflare وعنوان/مقتطف الصفحة، بلا أي رموز أو بيانات دخول
export function describeReply(res, text) {
  const title = (String(text).match(/<title[^>]*>([^<]{0,120})<\/title>/i) || [])[1] || "";
  const plain = String(text)
    .replace(/<script[\s\S]*?<\/script>|<style[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]+>/g, " ")
    .replace(/[a-f0-9]{24,}/gi, "…")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, 160);
  return {
    status: res.status,
    type: String(res.headers.get("content-type") || "").split(";")[0],
    ray: String(res.headers.get("cf-ray") || ""),
    server: String(res.headers.get("server") || ""),
    title: title.trim(),
    snippet: plain
  };
}

export class MirrorError extends Error {
  constructor(message, { fatal = false, code = null } = {}) {
    super(message);
    this.fatal = fatal;
    this.code = code;
  }
}

// ---------- MD5 (غير متوفر في WebCrypto، ويحتاجه توقيع طلبات MediaFire) ----------
const MD5_S = [7, 12, 17, 22, 5, 9, 14, 20, 4, 11, 16, 23, 6, 10, 15, 21];
const MD5_K = Array.from({ length: 64 }, (_, i) => Math.floor(Math.abs(Math.sin(i + 1)) * 4294967296) >>> 0);
export function md5(str) {
  const bytes = new TextEncoder().encode(str);
  const len = bytes.length;
  const nWords = (((len + 8) >>> 6) + 1) * 16;
  const w = new Uint32Array(nWords);
  for (let i = 0; i < len; i++) w[i >> 2] |= bytes[i] << ((i % 4) * 8);
  w[len >> 2] |= 0x80 << ((len % 4) * 8);
  w[nWords - 2] = (len * 8) >>> 0;
  w[nWords - 1] = Math.floor((len * 8) / 4294967296) >>> 0;
  let a0 = 0x67452301, b0 = 0xefcdab89, c0 = 0x98badcfe, d0 = 0x10325476;
  for (let blk = 0; blk < nWords; blk += 16) {
    let A = a0, B = b0, C = c0, D = d0;
    for (let i = 0; i < 64; i++) {
      let F, g;
      if (i < 16) { F = (B & C) | (~B & D); g = i; }
      else if (i < 32) { F = (D & B) | (~D & C); g = (5 * i + 1) % 16; }
      else if (i < 48) { F = B ^ C ^ D; g = (3 * i + 5) % 16; }
      else { F = C ^ (B | ~D); g = (7 * i) % 16; }
      const s = MD5_S[(i >> 4) * 4 + (i % 4)];
      const x = (A + F + MD5_K[i] + w[blk + g]) >>> 0;
      A = D; D = C; C = B;
      B = (B + ((x << s) | (x >>> (32 - s)))) >>> 0;
    }
    a0 = (a0 + A) >>> 0; b0 = (b0 + B) >>> 0; c0 = (c0 + C) >>> 0; d0 = (d0 + D) >>> 0;
  }
  let out = "";
  for (const v of [a0, b0, c0, d0]) for (let sh = 0; sh < 32; sh += 8) out += ((v >>> sh) & 0xff).toString(16).padStart(2, "0");
  return out;
}

async function sha1(str) {
  const d = await crypto.subtle.digest("SHA-1", new TextEncoder().encode(str));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

const createdMs = (f) => {
  const t = Date.parse(String(f.created || "").replace(" ", "T") + "Z");
  return Number.isFinite(t) ? t : 0;
};

// يُبقي ملف keepKey دائماً (الجديد)، ومعه (keep - 1) من أحدث ملفات APK الأخرى، والباقي يُحذف
export function planCleanup(apks, keepKey, keep) {
  const others = apks.filter((f) => f.quickkey !== keepKey).sort((a, b) => createdMs(b) - createdMs(a));
  const extra = Math.max(0, keep - 1);
  return { kept: others.slice(0, extra), remove: keep > 0 ? others.slice(extra) : [] };
}

// اسم ثابت: كل نسخة تحل محل السابقة داخل نفس الملف (action_on_duplicate=replace)،
// فيبقى في المجلد ملف واحد دائماً برابط لا يتغير. (MediaFire يحجب طلبات حذف الملفات من الأتمتة.)
export const APK_FILE_NAME = "PoolAimEasy.apk";
// اسم الملف يحمل رقم البناء ليقرأه الموقع والتطبيق من MediaFire مباشرة بلا حاجة إلى GitHub.
// التنظيف يُبقي الأحدث فقط، فيبقى ملف واحد في المجلد.
export const apkName = (build) => {
  const n = Number(build);
  return Number.isInteger(n) && n > 0 && n < 10_000_000 ? `PoolAimEasy-${n}.apk` : APK_FILE_NAME;
};

export function createClient({
  email,
  password,
  appId,
  apiKey,
  apiBase,
  fetchImpl = fetch,
  sleep = (ms) => new Promise((r) => setTimeout(r, ms)),
  pollMs = 3000
} = {}) {
  const API = String(apiBase || "https://www.mediafire.com").replace(/\/+$/, "");
  const APP = String(appId || "").trim() || DEFAULT_APP_ID;
  const KEY = String(apiKey || "").trim();
  let sess = null;

  // MediaFire يرسل أخطاء الـ API برمز HTTP غير معتاد (مثل 900) مع JSON يشرح الخطأ، لذلك نقرأ JSON أولاً دائماً
  async function http(url, init = {}, timeoutMs = API_TIMEOUT_MS) {
    return (await httpText(url, init, timeoutMs)).json;
  }

  async function httpText(url, init = {}, timeoutMs = API_TIMEOUT_MS) {
    let res;
    try {
      res = await fetchImpl(url, { ...init, signal: AbortSignal.timeout(timeoutMs) });
    } catch (e) {
      throw new MirrorError(`network error: ${e && e.name === "TimeoutError" ? "timeout" : (e && e.message) || e}`);
    }
    const text = await res.text();
    let json = null;
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
    if (json && typeof json === "object") return { json, text, status: res.status };
    const d = describeReply(res, text);
    const where = `${new URL(url).pathname}`;
    const detail = `${where} → HTTP ${d.status}${d.ray ? `, ray ${d.ray}` : ""}${d.title ? `, "${d.title}"` : d.snippet ? `, "${d.snippet}"` : ""}`;
    if (res.status === 403 || res.status === 429) {
      // حماية MediaFire رفضت الطلب: لا نعيد المحاولة أبداً (التكرار قد يقفل الحساب أو يطيل الحظر)
      throw new MirrorError(`MediaFire blocked the request (${detail})`, { fatal: true, code: `http${res.status}` });
    }
    if (res.status >= 500 && res.status < 600) throw new MirrorError(`MediaFire server error (${detail})`);
    // رد غير JSON (مثل مسار غير موجود) يعني أن الطلب لم يُنفَّذ، فيمكن تجربة بديل
    throw new MirrorError(`MediaFire returned non-JSON (${detail})`, { code: `http${res.status}` });
  }

  function unwrap(json, action) {
    const r = json && json.response;
    if (!r || typeof r !== "object") throw new MirrorError(`${action}: malformed response`);
    if (r.result !== "Success") {
      const code = Number(r.error) || null;
      throw new MirrorError(`${action}: ${r.message || "error"}${code ? ` (error ${code})` : ""}`, {
        code,
        fatal: code === 110 || code === 112 || code === 114
      });
    }
    return r;
  }

  async function login() {
    if (!email || !password) throw new MirrorError("MediaFire credentials are not configured", { fatal: true });
    const body = new URLSearchParams({
      email,
      password,
      application_id: APP,
      signature: await sha1(email + password + APP + KEY),
      token_version: "2",
      response_format: "json"
    });
    const { json, text } = await httpText(`${API}/api/${VER}/user/get_session_token.php`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: body.toString()
    });
    const r = json && json.response;
    if (r && r.result && r.result !== "Success") {
      throw new MirrorError(
        `login refused: ${r.message || "error"}${r.error ? ` (error ${r.error})` : ""}`,
        { fatal: true, code: Number(r.error) || null }
      );
    }
    const ok = unwrap(json, "login");
    if (!ok.session_token || ok.secret_key === undefined || !ok.time) throw new MirrorError("login: no session token");
    // "time" يدخل في التوقيع حرفياً: نأخذه من النص الخام حتى لا يضيع صفر في نهايته عند تحويله لرقم
    const rawTime = (text.match(/"time"\s*:\s*"?([0-9]+(?:\.[0-9]+)?)"?/) || [])[1];
    const rawSecret = (text.match(/"secret_key"\s*:\s*"?([0-9]+)"?/) || [])[1];
    sess = {
      token: String(ok.session_token),
      secret: BigInt(rawSecret || String(ok.secret_key)),
      time: rawTime || String(ok.time)
    };
  }

  // توقيع جلسة النوع 2: MD5(secret mod 256 + time + URI) ثم تدوير المفتاح عند new_key=yes
  function signedQuery(uri, params) {
    const query = new URLSearchParams({ session_token: sess.token, ...params, response_format: "json" }).toString();
    return `${query}&signature=${md5(String(sess.secret % 256n) + sess.time + uri + "?" + query)}`;
  }

  function afterSigned(json) {
    if (json && json.response && json.response.new_key === "yes") {
      sess.secret = (sess.secret * 16807n) % 2147483647n;
    }
  }

  async function call(action, params = {}, ver = VER) {
    if (!sess) await login();
    const uri = ver ? `/api/${ver}/${action}.php` : `/api/${action}.php`;
    const json = await http(`${API}${uri}?${signedQuery(uri, params)}`);
    afterSigned(json);
    return unwrap(json, action);
  }

  async function folderInfo() {
    const r = await call("folder/get_info", { folder_key: FOLDER_KEY });
    const fi = r.folder_info || {};
    return { name: String(fi.name || ""), privacy: String(fi.privacy || "") };
  }

  async function listApks() {
    const out = [];
    for (let chunk = 1; chunk <= MAX_LIST_CHUNKS; chunk++) {
      const r = await call("folder/get_content", {
        folder_key: FOLDER_KEY,
        content_type: "files",
        chunk: String(chunk),
        chunk_size: "100"
      });
      const fc = r.folder_content || {};
      for (const f of Array.isArray(fc.files) ? fc.files : []) {
        const quickkey = String((f && f.quickkey) || "");
        const filename = String((f && f.filename) || "");
        if (KEY_RE.test(quickkey) && /\.apk$/i.test(filename)) {
          out.push({
            quickkey,
            filename,
            size: Number(f.size) || 0,
            created: String(f.created || ""),
            privacy: String(f.privacy || "")
          });
        }
      }
      if (fc.more_chunks !== "yes") break;
    }
    return out;
  }

  async function pollUpload(key) {
    let signed = false;
    for (let i = 0; i < MAX_POLLS; i++) {
      let d;
      if (!signed) {
        try {
          const json = await http(`${API}/api/${VER}/upload/poll_upload.php?key=${encodeURIComponent(key)}&response_format=json`);
          d = unwrap(json, "upload/poll_upload").doupload || {};
        } catch (e) {
          if (!e.code || e.fatal) throw e;
          signed = true; // MediaFire يطلب جلسة لهذا الطلب
        }
      }
      if (signed) d = (await call("upload/poll_upload", { key })).doupload || {};
      if (d.result !== undefined && String(d.result) !== "0") throw new MirrorError(`upload/poll_upload: result ${d.result}`);
      const fe = Number(d.fileerror || 0);
      if (fe) throw new MirrorError(`MediaFire refused the file (fileerror ${fe})`, { fatal: fe !== 16, code: fe });
      if (String(d.status) === "99") {
        if (!KEY_RE.test(String(d.quickkey || ""))) throw new MirrorError("upload finished without a quickkey");
        return String(d.quickkey);
      }
      await sleep(pollMs);
    }
    throw new MirrorError("MediaFire is still processing the upload");
  }

  // طلبات file/* قد يعترضها جدار حماية MediaFire بصفحة تحقق للمتصفحات على مسار معيّن،
  // فنجرّب نفس الطلب عبر إصدارات الـ API الأخرى قبل الاستسلام (كلها طلبات رسمية موثّقة)
  const FILE_API_PATHS = [VER, "1.4", ""];
  const isBlocked = (e) => e instanceof MirrorError && (e.code === "http403" || e.code === "http429");
  let fileStart = 0; // يتذكر أول مسار نجح حتى لا نكرر المسار المحجوب
  async function callFile(action, params) {
    let last;
    for (let k = 0; k < FILE_API_PATHS.length; k++) {
      const idx = (fileStart + k) % FILE_API_PATHS.length;
      try {
        const r = await call(action, params, FILE_API_PATHS[idx]);
        fileStart = idx;
        return r;
      } catch (e) {
        if (!isBlocked(e)) {
          fileStart = idx; // المسار أجاب (ولو بخطأ عادي)، فهو غير محجوب
          throw e;
        }
        last = e;
      }
    }
    throw last;
  }

  // حالة الملف تُقرأ من قائمة المجلد (تعمل دائماً)، ولا نلمس file/update إلا إن لم يكن عاماً
  async function ensurePublic(quickkey) {
    const mine = (await listApks()).find((f) => f.quickkey === quickkey);
    if (mine && mine.privacy === "public") return;
    await callFile("file/update", { quick_key: quickkey, privacy: "public" });
  }

  // نفس الطلب العام الذي يستخدمه زر التحميل في الموقع
  async function sitePick() {
    try {
      const json = await http(
        `${API}/api/${VER}/folder/get_content.php?response_format=json&content_type=files&folder_key=${FOLDER_KEY}`
      );
      return pickFile(json);
    } catch {
      return null;
    }
  }

  async function downloadRelease(tag) {
    const url = `https://github.com/${REPO}/releases/download/${tag}/${ASSET}`;
    let res;
    try {
      res = await fetchImpl(url, { redirect: "follow", signal: AbortSignal.timeout(TRANSFER_TIMEOUT_MS) });
    } catch (e) {
      throw new MirrorError(`GitHub download failed: ${(e && e.message) || e}`);
    }
    if (!res.ok || !res.body) throw new MirrorError(`GitHub download failed (HTTP ${res.status})`);
    const size = Number(res.headers.get("content-length")) || 0;
    return { res, size };
  }

  // الملف (~2MB) يُقرأ في الذاكرة: نتحقق أنه APK فعلاً، ويمكن إعادة إرساله إن احتجنا طريقة بديلة
  async function readApk(res) {
    const buf = new Uint8Array(await res.arrayBuffer());
    if (buf.length < 100 * 1024 || buf[0] !== 0x50 || buf[1] !== 0x4b) {
      throw new MirrorError("the release file does not look like an APK", { fatal: true });
    }
    return buf;
  }

  // upload/simple بالطريقة الموثّقة (رمز رفع)، ثم بدائل آمنة إن رفضها MediaFire صراحةً.
  // أعطال الشبكة/الخادم لا تُجرَّب لها بدائل (قد يكون الرفع تم)، بل يعيد GitHub العملية كاملة ويكتشف الملف بالاسم.
  async function uploadSimple(buf, name, onDuplicate) {
    const tries = [
      { label: "upload token, API 1.5", ver: VER, auth: "action" },
      { label: "signed session, API 1.5", ver: VER, auth: "signed" },
      { label: "upload token, API 1.4", ver: "1.4", auth: "action" }
    ];
    const errors = [];
    let actionToken = null;
    for (const t of tries) {
      try {
        const uri = `/api/${t.ver}/upload/simple.php`;
        const base = { folder_key: FOLDER_KEY, action_on_duplicate: onDuplicate };
        let query;
        if (t.auth === "action") {
          if (!actionToken) {
            const tok = await call("user/get_action_token", { type: "upload", lifespan: "60" });
            actionToken = String(tok.action_token || "");
            if (!actionToken) throw new MirrorError("no upload token", { code: "token" });
          }
          query = new URLSearchParams({ session_token: actionToken, ...base, response_format: "json" }).toString();
        } else {
          if (!sess) await login();
          query = signedQuery(uri, base);
        }
        const json = await http(
          `${API}${uri}?${query}`,
          {
            method: "POST",
            headers: { "Content-Type": "application/octet-stream", "x-filename": name, "x-filesize": String(buf.length) },
            body: buf
          },
          TRANSFER_TIMEOUT_MS
        );
        if (t.auth === "signed") afterSigned(json);
        const d = unwrap(json, "upload/simple").doupload || {};
        if (String(d.result) !== "0" || !d.key) {
          throw new MirrorError(`rejected (doupload result ${d.result ?? "?"})`, { code: `doupload${d.result}` });
        }
        return String(d.key);
      } catch (e) {
        if (e.fatal || !e.code) throw e;
        errors.push(`${t.label}: ${e.message}`);
      }
    }
    throw new MirrorError(`MediaFire refused every upload method: ${errors.join(" | ")}`);
  }

  return {
    // تشخيص بلا بيانات دخول: هل يجيب MediaFire على Cloudflare؟
    // configured=true: لا داعي لتجربة تسجيل دخول وهمي (diag يسجّل الدخول الحقيقي مرة واحدة)
    async probe({ configured = false } = {}) {
      const t0 = Date.now();
      let info;
      try {
        const j = await http(`${API}/api/${VER}/system/get_info.php?response_format=json`, {}, 15_000);
        info = { answered: !!(j && j.response), ms: Date.now() - t0, result: String((j && j.response && j.response.result) || "") };
      } catch (e) {
        info = { answered: false, ms: Date.now() - t0, error: e.message };
      }
      const t1 = Date.now();
      let auth;
      if (configured) {
        auth = { answered: true, skipped: true, ms: 0 };
      } else try {
        const j = await http(
          `${API}/api/${VER}/user/get_session_token.php`,
          {
            method: "POST",
            headers: { "Content-Type": "application/x-www-form-urlencoded" },
            body: "email=probe%40example.invalid&password=x&application_id=42511&signature=0&token_version=2&response_format=json"
          },
          15_000
        );
        const r = (j && j.response) || {};
        auth = { answered: true, ms: Date.now() - t1, result: String(r.result || ""), error: String(r.error || "") };
      } catch (e) {
        auth = { answered: false, ms: Date.now() - t1, error: e.message };
      }
      // نفس قراءة زر التحميل: يتأكد أن المجلد ما زال يعمل (حتى بعد تغيير اسمه) وما الملف الذي يفتحه الزر
      const picked = await sitePick();
      let fields = [];
      try {
        const j = await http(`${API}/api/${VER}/folder/get_content.php?response_format=json&content_type=files&folder_key=${FOLDER_KEY}`);
        const f0 = (((j || {}).response || {}).folder_content || {}).files || [];
        if (f0[0]) fields = Object.keys(f0[0]).filter((k) => /date|time|created|updated|revision|modified/i.test(k)).map((k) => `${k}=${String(f0[0][k]).slice(0, 25)}`);
      } catch {
        fields = [];
      }
      return {
        listingDateFields: fields,
        systemInfo: info,
        loginEndpoint: auth,
        folder: picked ? { ok: true, sitePicks: picked.name, sizeMB: picked.sizeMB, date: picked.date } : { ok: false }
      };
    },

    // تشخيص بتسجيل دخول واحد فقط: يبيّن أي خطوة فشلت ولماذا، بلا رموز أو بيانات دخول في النتيجة
    async diag() {
      const steps = [];
      const step = async (name, fn) => {
        const t0 = Date.now();
        try {
          const info = await fn();
          steps.push({ step: name, ok: true, ms: Date.now() - t0, ...(info || {}) });
          return true;
        } catch (e) {
          steps.push({ step: name, ok: false, ms: Date.now() - t0, error: String((e && e.message) || e) });
          return false;
        }
      };
      const loggedIn = await step("login", async () => {
        await login();
        return {};
      });
      if (loggedIn) {
        await step("folder/get_info", async () => {
          const f = await folderInfo();
          return { folder: f.name, privacy: f.privacy };
        });
        await step("folder/get_content", async () => ({ apkFiles: (await listApks()).length }));
        await step("user/get_action_token", async () => {
          const tok = await call("user/get_action_token", { type: "upload", lifespan: "5" });
          return { tokenIssued: Boolean(tok.action_token) };
        });
      }
      return { steps };
    },

    async check({ build, keep }) {
      const name = apkName(build);
      const folder = await folderInfo();
      const apks = await listApks();
      const existing = apks.find((f) => f.filename === name) || null;
      const plan = planCleanup(apks, existing ? existing.quickkey : null, keep);
      return {
        name,
        folder,
        exists: !!existing,
        wouldDelete: plan.remove.map((f) => f.filename)
      };
    },

    async upload({ tag, build, keep, apk }) {
      const name = apkName(build);
      const folder = await folderInfo();
      const apks = await listApks();
      const existing = apks.find((f) => f.filename === name) || null;
      let buf;
      if (apk) {
        // الملف أرسله البناء مباشرة في الطلب — يعمل حتى لو كان المستودع خاصاً
        buf = apk instanceof Uint8Array ? apk : new Uint8Array(apk);
        if (buf.length < 100 * 1024 || buf[0] !== 0x50 || buf[1] !== 0x4b) {
          throw new MirrorError("the uploaded file does not look like an APK", { fatal: true });
        }
      } else {
        // احتياطي: سحب النسخة الرسمية من GitHub — يعمل فقط ما دام المستودع عاماً
        const { res, size } = await downloadRelease(tag);
        if (size && size < 100 * 1024) {
          await res.body.cancel().catch(() => {});
          throw new MirrorError("the release file is too small to be an APK", { fatal: true });
        }
        buf = await readApk(res);
      }
      let quickkey, how;
      const key = await uploadSimple(buf, name, existing ? "replace" : "keep");
      try {
        quickkey = await pollUpload(key);
        how = existing ? "replaced" : "uploaded";
      } catch (e) {
        // نفس المحتوى موجود أصلاً بنفس الاسم: لا شيء يتغير
        if (!(existing && e instanceof MirrorError && e.code === 13)) throw e;
        quickkey = existing.quickkey;
        how = "already-there";
      }
      await ensurePublic(quickkey);
      const picked = await sitePick();
      const plan = planCleanup(apks, quickkey, keep);
      return {
        name,
        folder,
        quickkey,
        how,
        url: `https://www.mediafire.com/file/${quickkey}/${encodeURIComponent(name)}/file`,
        sitePicksIt: !!(picked && picked.url.includes(quickkey)),
        pendingDelete: plan.remove.length
      };
    },

    async cleanup({ keepKey, keep }) {
      const apks = await listApks();
      const mine = apks.find((f) => f.quickkey === keepKey);
      if (!mine || mine.privacy !== "public") {
        return { deleted: [], failed: [], more: false, skipped: "new file not visible as public yet" };
      }
      const plan = planCleanup(apks, keepKey, keep);
      const targets = plan.remove.slice(0, MAX_DELETE_PER_CALL);
      const deleted = [];
      const failed = [];
      for (let i = 0; i < targets.length; i++) {
        const f = targets[i];
        try {
          await callFile("file/delete", { quick_key: f.quickkey });
          deleted.push(f.filename);
        } catch (e) {
          if (e.code === 110) continue;
          if (!e.code) throw e;
          failed.push(`${f.filename}: ${e.message}`);
          if (isBlocked(e)) {
            // كل المسارات محجوبة: بقية الملفات ستُحجب أيضاً، فلا نستهلك الطلبات بلا فائدة
            for (const rest of targets.slice(i + 1)) failed.push(`${rest.filename}: not attempted (deletion blocked)`);
            break;
          }
        }
      }
      const picked = await sitePick();
      return {
        deleted,
        failed,
        more: plan.remove.length > targets.length,
        sitePicksIt: !!(picked && picked.url.includes(keepKey))
      };
    }
  };
}

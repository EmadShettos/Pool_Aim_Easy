// يرفع ملف APK الرسمي إلى مجلد MediaFire الذي يقرأ منه زر التحميل في الموقع.
// يعمل داخل GitHub Actions بعد نشر النسخة على GitHub، عبر واجهة MediaFire الرسمية (Core API 1.5).
//
// المتغيرات:
//   MF_EMAIL, MF_PASSWORD   بيانات حساب MediaFire (أسرار المستودع؛ لا تُطبع أبداً)
//   MF_APP_ID, MF_API_KEY   اختياريان. الافتراضي 42511 بلا مفتاح (معرّف حزمة MediaFire المفتوحة)
//   MF_FOLDER_KEY           مفتاح المجلد (الافتراضي: نفس مجلد الموقع)
//   MF_FILE                 مسار ملف APK
//   MF_NAME                 الاسم على MediaFire (مثل PoolAimEasy-1.0.233.apk)
//   MF_MODE                 upload = رفع | check = فحص الاتصال فقط بلا أي تغيير
//
// السلوك:
//   - لا يكرّر الرفع: إن وُجد ملف بنفس الاسم والمحتوى يُكتفى به، وإن اختلف المحتوى يُستبدل بنفس الرابط.
//   - يعيد المحاولة حتى 3 مرات بجلسة جديدة عند أعطال الشبكة أو الخادم، ولا يعيدها عند خطأ البيانات.
//   - يتأكد في النهاية أن الملف عام وأن زر الموقع سيختاره فعلاً (بنفس منطق الموقع).

import { createHash } from "node:crypto";
import { readFile, appendFile } from "node:fs/promises";
import { basename } from "node:path";
import { pathToFileURL } from "node:url";
import { pickFile, FOLDER_KEY as SITE_FOLDER_KEY } from "../../website/lib/mediafire.js";

const API = (process.env.MF_API_BASE || "https://www.mediafire.com").replace(/\/+$/, "");
const VER = "1.5";
const DEFAULT_APP_ID = "42511";
const KEY_RE = /^[a-z0-9]{6,32}$/i;
const NAME_RE = /^[A-Za-z0-9][A-Za-z0-9._ -]{0,180}\.apk$/;
const API_TIMEOUT_MS = 30_000;
const UPLOAD_TIMEOUT_MS = 10 * 60_000;
const POLL_TIMEOUT_MS = 6 * 60_000;
const POLL_EVERY_MS = Number(process.env.MF_POLL_MS || 3000);
const RETRY_WAIT_MS = Number(process.env.MF_RETRY_MS || 10_000);
const MAX_ATTEMPTS = 3;
const FATAL_CODES = new Set([110, 112, 114]);
const MAX_DELETE = 200; // حدّ أمان لعدد الملفات المحذوفة في التشغيلة الواحدة
// انتظار قبل حذف القديم: زر الموقع يحفظ نتيجة المجلد 5 دقائق، فننتظر حتى يرى الجميع الملف الجديد
const CLEANUP_DELAY_MS = Number(process.env.MF_CLEANUP_DELAY_S ?? 360) * 1000;
const IN_CI = process.env.GITHUB_ACTIONS === "true";

const FILE_ERRORS = {
  1: "الملف أكبر من المسموح",
  2: "حجم الملف صفر",
  5: "اكتُشف فيروس",
  7: "الحجم أو البصمة لا تطابق الملف",
  13: "يوجد ملف بنفس الاسم وتم التخطي",
  14: "المجلد غير موجود",
  15: "مساحة الحساب ممتلئة",
  16: "تعارض في النسخ",
  18: "الحساب محظور",
  19: "تعذّر إنشاء المسار"
};

class MfError extends Error {
  constructor(message, { code = null, fatal = false } = {}) {
    super(message);
    this.code = code;
    this.fatal = fatal;
  }
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const hex = (algo, data) => createHash(algo).update(data).digest("hex");
const log = (m) => console.log(m);
const warn = (m) => console.log(IN_CI ? `::warning::${m}` : `WARNING: ${m}`);
const notice = (m) => console.log(IN_CI ? `::notice::${m}` : `NOTICE: ${m}`);
function mask(v) {
  if (IN_CI && v) console.log(`::add-mask::${v}`);
}

async function summary(lines) {
  const f = process.env.GITHUB_STEP_SUMMARY;
  if (f) await appendFile(f, lines.join("\n") + "\n");
}

async function http(url, init = {}, timeoutMs = API_TIMEOUT_MS) {
  let res;
  try {
    res = await fetch(url, { ...init, signal: AbortSignal.timeout(timeoutMs) });
  } catch (e) {
    throw new MfError(`network error: ${e.name === "TimeoutError" ? "timeout" : e.message}`);
  }
  const text = await res.text();
  if (res.status >= 500) throw new MfError(`MediaFire server error HTTP ${res.status}`);
  try {
    return JSON.parse(text);
  } catch {
    throw new MfError(`unexpected non-JSON response (HTTP ${res.status})`);
  }
}

// يعيد كائن response أو يرمي خطأ واضحاً
function unwrap(json, action) {
  const r = json && json.response;
  if (!r || typeof r !== "object") throw new MfError(`${action}: malformed response`);
  if (r.result !== "Success") {
    const code = Number(r.error) || null;
    throw new MfError(`${action}: ${r.message || "error"}${code ? ` (error ${code})` : ""}`, {
      code,
      // أخطاء ثابتة لن تتغير بإعادة المحاولة: ملف/مجلد غير صالح أو رفض صلاحية
      fatal: FATAL_CODES.has(code)
    });
  }
  return r;
}

// جلسة MediaFire من النوع 2: كل طلب موقّع، والمفتاح السري يتغيّر عند new_key=yes
export class Session {
  constructor({ email, password, appId, apiKey }) {
    this.email = email;
    this.password = password;
    this.appId = appId;
    this.apiKey = apiKey;
    this.token = null;
    this.secret = null;
    this.time = null;
  }

  async login() {
    const body = new URLSearchParams({
      email: this.email,
      password: this.password,
      application_id: this.appId,
      signature: hex("sha1", this.email + this.password + this.appId + this.apiKey),
      token_version: "2",
      response_format: "json"
    });
    const json = await http(`${API}/api/${VER}/user/get_session_token.php`, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body
    });
    const res = json && json.response;
    if (res && typeof res === "object" && res.result && res.result !== "Success") {
      // رفض صريح من MediaFire: لا فائدة من إعادة المحاولة (وتكرارها قد يقفل الحساب مؤقتاً)
      throw new MfError(
        `login refused: ${res.message || "error"}${res.error ? ` (error ${res.error})` : ""} — ` +
          "تحقق من MEDIAFIRE_EMAIL و MEDIAFIRE_PASSWORD. " +
          "إن كنت تدخل MediaFire بحساب Google فأنشئ كلمة مرور من إعدادات حسابك هناك أولاً.",
        { code: Number(res.error) || null, fatal: true }
      );
    }
    const r = unwrap(json, "login");
    if (!r.session_token || r.secret_key === undefined || !r.time) {
      throw new MfError("login: session token missing in response");
    }
    this.token = String(r.session_token);
    this.secret = BigInt(String(r.secret_key));
    this.time = String(r.time);
    mask(this.token);
    mask(String(r.secret_key));
  }

  sign(uri, query) {
    return hex("md5", String(this.secret % 256n) + this.time + uri + "?" + query);
  }

  async call(action, params = {}) {
    const uri = `/api/${VER}/${action}.php`;
    const query = new URLSearchParams({ session_token: this.token, ...params, response_format: "json" }).toString();
    const json = await http(`${API}${uri}?${query}&signature=${this.sign(uri, query)}`);
    if (json && json.response && json.response.new_key === "yes") {
      this.secret = (this.secret * 16807n) % 2147483647n;
    }
    return unwrap(json, action);
  }
}

async function uploadSimple(sess, buf, name, folderKey, hash, onDuplicate) {
  const at = await sess.call("user/get_action_token", { type: "upload", lifespan: "60" });
  const action = String(at.action_token || "");
  if (!action) throw new MfError("user/get_action_token: token missing");
  mask(action);
  const q = new URLSearchParams({
    session_token: action,
    folder_key: folderKey,
    action_on_duplicate: onDuplicate,
    response_format: "json"
  });
  const json = await http(
    `${API}/api/${VER}/upload/simple.php?${q}`,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/octet-stream",
        "x-filename": name,
        "x-filesize": String(buf.length),
        "x-filehash": hash
      },
      body: buf
    },
    UPLOAD_TIMEOUT_MS
  );
  const r = unwrap(json, "upload/simple");
  const d = r.doupload || {};
  if (String(d.result) !== "0" || !d.key) {
    throw new MfError(`upload/simple: rejected (doupload result ${d.result ?? "?"})`);
  }
  return String(d.key);
}

async function pollUpload(key) {
  const deadline = Date.now() + POLL_TIMEOUT_MS;
  while (Date.now() < deadline) {
    const json = await http(
      `${API}/api/${VER}/upload/poll_upload.php?key=${encodeURIComponent(key)}&response_format=json`
    );
    const r = unwrap(json, "upload/poll_upload");
    const d = r.doupload || {};
    if (d.result !== undefined && String(d.result) !== "0") {
      throw new MfError(`upload/poll_upload: result ${d.result}`);
    }
    const fe = Number(d.fileerror || 0);
    if (fe) {
      throw new MfError(`MediaFire refused the file: fileerror ${fe} (${FILE_ERRORS[fe] || "خطأ داخلي"})`, {
        fatal: fe !== 16
      });
    }
    if (String(d.status) === "99") {
      if (!KEY_RE.test(String(d.quickkey || ""))) throw new MfError("upload finished without a quickkey");
      return String(d.quickkey);
    }
    await sleep(POLL_EVERY_MS);
  }
  throw new MfError("upload/poll_upload: timed out waiting for MediaFire to finish");
}

async function ensurePublic(sess, quickkey) {
  const info = await sess.call("file/get_info", { quick_key: quickkey });
  const privacy = String((info.file_info && info.file_info.privacy) || "");
  if (privacy !== "public") {
    await sess.call("file/update", { quick_key: quickkey, privacy: "public" });
    log(`made the file public (was: ${privacy || "unknown"})`);
  }
}

// يتأكد من القائمة العامة (نفس طلب الموقع) أن زر التحميل سيفتح هذا الملف
async function verifySitePick(folderKey, quickkey) {
  const url =
    `${API}/api/${VER}/folder/get_content.php?response_format=json&content_type=files&folder_key=` + folderKey;
  for (let i = 0; i < 6; i++) {
    try {
      const picked = pickFile(await http(url));
      if (picked && picked.url.includes(quickkey)) return { ok: true, picked };
      if (i === 5) return { ok: false, picked };
    } catch (e) {
      if (i === 5) return { ok: false, picked: null, error: e.message };
    }
    await sleep(POLL_EVERY_MS * 3);
  }
  return { ok: false, picked: null };
}

// كل ملفات APK في المجلد (العامة والخاصة) عبر الجلسة، صفحةً صفحة
async function listApks(sess, folderKey) {
  const out = [];
  for (let chunk = 1; chunk <= 50; chunk++) {
    const r = await sess.call("folder/get_content", {
      folder_key: folderKey,
      content_type: "files",
      chunk: String(chunk),
      chunk_size: "100"
    });
    const fc = r.folder_content || {};
    for (const f of Array.isArray(fc.files) ? fc.files : []) {
      const quickkey = String((f && f.quickkey) || "");
      const filename = String((f && f.filename) || "");
      if (KEY_RE.test(quickkey) && /\.apk$/i.test(filename)) {
        out.push({ quickkey, filename, created: String(f.created || ""), privacy: String(f.privacy || "") });
      }
    }
    if (fc.more_chunks !== "yes") break;
  }
  return out;
}

const createdMs = (f) => {
  const t = Date.parse(f.created.replace(" ", "T") + "Z");
  return Number.isFinite(t) ? t : 0;
};

// يُبقي الملف الجديد دائماً، ومعه (keep - 1) من أحدث الملفات الأخرى، ويحذف بقية ملفات APK فقط
export function planCleanup(apks, keepKey, keep) {
  const others = apks.filter((f) => f.quickkey !== keepKey).sort((a, b) => createdMs(b) - createdMs(a));
  const extra = Math.max(0, keep - 1); // الملف الجديد نفسه يُحسب ضمن العدد المُبقى
  return { kept: others.slice(0, extra), remove: others.slice(extra) };
}

async function cleanupOnce(cfg, keepKey, waitFirst) {
  let sess = new Session(cfg);
  await sess.login();
  let apks = await listApks(sess, cfg.folderKey);
  const mine = apks.find((f) => f.quickkey === keepKey);
  if (!mine || mine.privacy !== "public") {
    warn("لم يُحذف شيء: الملف الجديد لم يظهر بعد كملف عام في المجلد.");
    return { deleted: [], failed: [], skipped: true };
  }
  let plan = planCleanup(apks, keepKey, cfg.keep);
  if (!plan.remove.length) return { deleted: [], failed: [], kept: plan.kept };

  if (waitFirst && CLEANUP_DELAY_MS > 0) {
    log(`waiting ${Math.round(CLEANUP_DELAY_MS / 60000)} min so every visitor gets the new file before old ones are removed…`);
    await sleep(CLEANUP_DELAY_MS);
    sess = new Session(cfg);
    await sess.login();
    apks = await listApks(sess, cfg.folderKey);
    if (!apks.some((f) => f.quickkey === keepKey)) {
      warn("لم يُحذف شيء: الملف الجديد لم يعد موجوداً في المجلد.");
      return { deleted: [], failed: [], skipped: true };
    }
    plan = planCleanup(apks, keepKey, cfg.keep);
  }

  const targets = plan.remove.slice(0, MAX_DELETE);
  if (plan.remove.length > MAX_DELETE) warn(`سيُحذف ${MAX_DELETE} ملفاً الآن والباقي في التشغيلة القادمة.`);
  const deleted = [];
  const failed = [];
  for (const f of targets) {
    try {
      await sess.call("file/delete", { quick_key: f.quickkey });
      deleted.push(f.filename);
      log(`moved to MediaFire trash: ${f.filename}`);
    } catch (e) {
      if (e.code === 110) continue; // حُذف مسبقاً
      if (!e.code) throw e; // عطل شبكة: تُعاد المحاولة بجلسة جديدة
      failed.push(`${f.filename} (${e.message})`);
    }
  }
  return { deleted, failed, kept: plan.kept };
}

async function cleanup(cfg, keepKey) {
  const all = { deleted: [], failed: [], kept: [] };
  for (let attempt = 1; ; attempt++) {
    try {
      const r = await cleanupOnce(cfg, keepKey, attempt === 1);
      all.deleted.push(...r.deleted);
      all.failed.push(...r.failed);
      all.kept = r.kept || [];
      all.skipped = r.skipped;
      return all;
    } catch (e) {
      if (attempt >= 2) {
        warn(`تعذّر حذف النسخ القديمة: ${e.message}. ستُحذف في الرفع القادم.`);
        all.failed.push(e.message);
        return all;
      }
      warn(`cleanup failed: ${e.message} — retrying`);
      await sleep(RETRY_WAIT_MS);
    }
  }
}

async function once(cfg, file) {
  const sess = new Session(cfg);
  await sess.login();
  log("logged in to MediaFire");

  const folder = await sess.call("folder/get_info", { folder_key: cfg.folderKey });
  const fi = folder.folder_info || {};
  log(`folder: "${fi.name || "?"}" (${fi.privacy || "?"})`);
  if (fi.privacy && fi.privacy !== "public") {
    warn("المجلد ليس عاماً، والموقع لن يستطيع قراءته. اجعله Public من MediaFire.");
  }

  const chk = await sess.call("upload/check", {
    filename: file.name,
    folder_key: cfg.folderKey,
    size: String(file.size),
    hash: file.hash,
    resumable: "no"
  });
  if (chk.storage_limit_exceeded === "yes") {
    throw new MfError("مساحة حساب MediaFire ممتلئة", { fatal: true });
  }
  const sameName = chk.file_exists === "yes";
  const sameContent = sameName && chk.different_hash !== "yes";
  const existingKey = KEY_RE.test(String(chk.duplicate_quickkey || "")) ? String(chk.duplicate_quickkey) : null;

  if (cfg.mode === "check") {
    // معاينة فقط: ما الذي سيُحذف بعد الرفع، بلا أي تغيير
    const keepKey = sameName ? existingKey : null;
    const wouldDelete = cfg.keep > 0 ? planCleanup(await listApks(sess, cfg.folderKey), keepKey, cfg.keep).remove : [];
    return {
      mode: "check",
      folderName: fi.name || "",
      plan: sameContent ? "already-there" : sameName ? "replace" : "upload",
      wouldDelete: wouldDelete.map((f) => f.filename)
    };
  }

  let quickkey = sameContent && existingKey ? existingKey : null;
  let how = quickkey ? "already-there" : "";
  if (!quickkey) {
    const onDuplicate = sameName ? "replace" : "keep";
    if (chk.hash_exists === "yes") {
      try {
        const inst = await sess.call("upload/instant", {
          filename: file.name,
          folder_key: cfg.folderKey,
          size: String(file.size),
          hash: file.hash,
          action_on_duplicate: onDuplicate
        });
        if (KEY_RE.test(String(inst.quickkey || ""))) {
          quickkey = String(inst.quickkey);
          how = "instant";
        }
      } catch (e) {
        if (e.fatal) throw e;
        warn(`instant upload failed, falling back to a normal upload: ${e.message}`);
      }
    }
    if (!quickkey) {
      log(`uploading ${file.name} (${(file.size / 1048576).toFixed(1)} MB)…`);
      const key = await uploadSimple(sess, file.buf, file.name, cfg.folderKey, file.hash, onDuplicate);
      quickkey = await pollUpload(key);
      how = sameName ? "replaced" : "uploaded";
    }
  }
  await ensurePublic(sess, quickkey);
  return { mode: "upload", folderName: fi.name || "", quickkey, how };
}

export async function main(env = process.env) {
  const mode = String(env.MF_MODE || "upload").trim().toLowerCase();
  if (mode !== "upload" && mode !== "check") throw new MfError(`MF_MODE must be upload or check, got "${mode}"`, { fatal: true });

  const email = String(env.MF_EMAIL || "").trim();
  const password = String(env.MF_PASSWORD || "");
  if (!email || !password) {
    notice("لم تُضف أسرار MediaFire بعد (MEDIAFIRE_EMAIL و MEDIAFIRE_PASSWORD)، لذلك تم تخطّي الرفع.");
    await summary(["### MediaFire", "تم التخطي: أضف السرّين MEDIAFIRE_EMAIL و MEDIAFIRE_PASSWORD في إعدادات المستودع."]);
    return { skipped: true };
  }
  mask(email);

  const folderKey = String(env.MF_FOLDER_KEY || SITE_FOLDER_KEY).trim();
  if (!KEY_RE.test(folderKey)) throw new MfError("MF_FOLDER_KEY is not a valid folder key", { fatal: true });
  if (folderKey !== SITE_FOLDER_KEY) warn(`المجلد ${folderKey} ليس مجلد الموقع (${SITE_FOLDER_KEY}).`);

  const path = String(env.MF_FILE || "");
  if (!path) throw new MfError("MF_FILE is required", { fatal: true });
  const name = String(env.MF_NAME || basename(path)).trim();
  if (!NAME_RE.test(name)) throw new MfError(`invalid file name "${name}"`, { fatal: true });
  const buf = await readFile(path);
  if (buf.length < 100 * 1024 || buf[0] !== 0x50 || buf[1] !== 0x4b) {
    throw new MfError(`${path} does not look like an APK`, { fatal: true });
  }
  const file = { buf, name, size: buf.length, hash: hex("sha256", buf) };

  // عدد نسخ APK التي تبقى في المجلد بعد الرفع (0 = لا يُحذف شيء)
  const keep = Number(String(env.MF_KEEP ?? "1").trim() || "1");
  if (!Number.isInteger(keep) || keep < 0 || keep > 10) throw new MfError("MF_KEEP must be 0..10", { fatal: true });

  const cfg = {
    keep,
    email,
    password,
    appId: String(env.MF_APP_ID || "").trim() || DEFAULT_APP_ID,
    apiKey: String(env.MF_API_KEY || "").trim(),
    folderKey,
    mode
  };

  log(`${mode === "check" ? "checking" : "publishing"} ${name} → MediaFire folder ${folderKey}`);
  let result;
  for (let attempt = 1; ; attempt++) {
    try {
      result = await once(cfg, file);
      break;
    } catch (e) {
      if (e.fatal || attempt >= MAX_ATTEMPTS) throw e;
      warn(`attempt ${attempt} failed: ${e.message} — retrying with a new session`);
      await sleep(RETRY_WAIT_MS * attempt);
    }
  }

  if (result.mode === "check") {
    const planText = {
      "already-there": "الملف موجود مسبقاً بنفس المحتوى ولن يُرفع مجدداً",
      replace: "يوجد ملف بنفس الاسم ومحتوى مختلف وسيُستبدل",
      upload: "سيُرفع كملف جديد"
    }[result.plan];
    log(`check OK: login and folder access work. ${name}: ${result.plan}`);
    if (keep > 0) {
      log(`after an upload, ${result.wouldDelete.length} old APK file(s) would move to the MediaFire trash:`);
      for (const n of result.wouldDelete) log(`  - ${n}`);
    }
    await summary([
      "### MediaFire (فحص فقط، لم يتغير شيء)",
      `- تسجيل الدخول: ناجح`,
      `- المجلد: ${result.folderName || folderKey}`,
      `- ${name}: ${planText}`,
      keep > 0
        ? `- عند الرفع الفعلي تُنقل إلى سلة MediaFire ملفات APK القديمة (${result.wouldDelete.length})` +
          (result.wouldDelete.length ? ": " + result.wouldDelete.join("، ") : "")
        : "- حذف النسخ القديمة: متوقف"
    ]);
    return result;
  }

  const fileUrl = `https://www.mediafire.com/file/${result.quickkey}/${encodeURIComponent(name)}/file`;
  log(`done (${result.how}): ${fileUrl}`);
  let v = await verifySitePick(folderKey, result.quickkey);
  let cl = null;
  if (keep > 0) {
    cl = await cleanup(cfg, result.quickkey);
    if (cl.deleted.length || !v.ok) v = await verifySitePick(folderKey, result.quickkey);
  }
  if (v.ok) {
    log("verified: the website download button now opens this file");
  } else {
    warn(
      "رُفع الملف، لكن زر الموقع يختار ملفاً آخر حالياً" +
        (v.picked ? ` (${v.picked.name})` : "") +
        ". ربما ما زالت قائمة MediaFire تتحدّث."
    );
  }
  const lines = [
    "### MediaFire",
    `- الملف: [${name}](${fileUrl})`,
    `- العملية: ${{ "already-there": "موجود مسبقاً", instant: "رفع فوري", uploaded: "رُفع", replaced: "استُبدل" }[result.how]}`,
    `- زر الموقع: ${v.ok ? "يفتح هذا الملف ✅" : "يفتح ملفاً آخر ⚠️"}`
  ];
  if (cl) {
    lines.push(
      cl.deleted.length
        ? `- نُقلت إلى سلة MediaFire (${cl.deleted.length}): ${cl.deleted.join("، ")}`
        : "- لا توجد نسخ قديمة للحذف"
    );
    if (cl.failed.length) lines.push(`- تعذّر حذف: ${cl.failed.join("، ")}`);
  }
  await summary(lines);
  return {
    ...result,
    verified: v.ok,
    url: fileUrl,
    deleted: cl ? cl.deleted : [],
    deleteFailed: cl ? cl.failed : []
  };
}

const isEntry = Boolean(process.argv[1]) && import.meta.url === pathToFileURL(process.argv[1]).href;
if (isEntry) {
  main().catch((e) => {
    console.log(IN_CI ? `::error::MediaFire: ${e.message}` : `ERROR: ${e.message}`);
    summary(["### MediaFire", `فشل: ${e.message}`]).finally(() => process.exit(1));
  });
}

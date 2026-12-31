// يطلب من Cloudflare (/api/mirror) رفع النسخة الرسمية إلى MediaFire، ويثبت هويته بشهادة GitHub OIDC.
// (خوادم GitHub نفسها لا تصل إلى MediaFire، لذلك يتم الرفع من Cloudflare.)
//
// المتغيرات: MF_ENDPOINT, MF_MODE (check|upload), MF_TAG (latest|test), MF_BUILD, MF_KEEP (افتراضي 1),
//            MF_CLEANUP_DELAY_S (افتراضي 360: ينتظر حتى يرى كل الزوار الملف الجديد قبل حذف القديم)

import { appendFile, readFile } from "node:fs/promises";
import { pathToFileURL } from "node:url";

const AUDIENCE = "poolaimeasy-mirror";
const API_VERSION = 10; // يرفعه أي تغيير في دالة Cloudflare حتى ينتظر الفحص نشر النسخة الجديدة
const IN_CI = process.env.GITHUB_ACTIONS === "true";
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const log = (m) => console.log(m);
const warn = (m) => console.log(IN_CI ? `::warning::${m}` : `WARNING: ${m}`);
const notice = (m) => console.log(IN_CI ? `::notice::${m}` : `NOTICE: ${m}`);

class CallError extends Error {
  constructor(message, { fatal = false, status = 0, notConfigured = false, notDeployed = false } = {}) {
    super(message);
    this.fatal = fatal;
    this.status = status;
    this.notConfigured = notConfigured;
    this.notDeployed = notDeployed;
  }
}

async function summary(lines) {
  if (process.env.GITHUB_STEP_SUMMARY) await appendFile(process.env.GITHUB_STEP_SUMMARY, lines.join("\n") + "\n");
}

export async function oidcToken(env = process.env, fetchImpl = fetch) {
  const url = env.ACTIONS_ID_TOKEN_REQUEST_URL;
  const bearer = env.ACTIONS_ID_TOKEN_REQUEST_TOKEN;
  if (!url || !bearer) throw new CallError("GitHub OIDC is not available (needs permissions: id-token: write)", { fatal: true });
  const r = await fetchImpl(`${url}&audience=${AUDIENCE}`, {
    headers: { Authorization: `bearer ${bearer}` },
    signal: AbortSignal.timeout(15000)
  });
  const j = await r.json().catch(() => ({}));
  if (!r.ok || !j.value) throw new CallError(`could not get an OIDC token (HTTP ${r.status})`);
  if (IN_CI) console.log(`::add-mask::${j.value}`);
  return j.value;
}

// طلب واحد إلى Cloudflare، مع انتظار نشر الدالة إن لم تكن منشورة بعد
export async function callMirror(endpoint, body, { env = process.env, fetchImpl = fetch, waitDeployMs = 20000, deployTries = 15 } = {}) {
  for (let i = 0; ; i++) {
    const token = await oidcToken(env, fetchImpl);
    let r, text;
    try {
      r = await fetchImpl(endpoint, {
        method: "POST",
        headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
        body: JSON.stringify(body),
        signal: AbortSignal.timeout(280_000)
      });
      text = await r.text();
    } catch (e) {
      throw new CallError(`network error calling Cloudflare: ${e.message}`);
    }
    let j = null;
    try {
      j = JSON.parse(text);
    } catch {
      j = null;
    }
    const deployed = j && typeof j.api === "number";
    if (!deployed || j.api < API_VERSION) {
      if (i + 1 >= deployTries) {
        throw new CallError(`Cloudflare function not deployed at ${endpoint} (HTTP ${r.status})`, { status: r.status, notDeployed: true });
      }
      log(`waiting for Cloudflare to deploy /api/mirror (HTTP ${r.status})…`);
      await sleep(waitDeployMs);
      continue;
    }
    if (r.status === 503 && j.error === "not_configured") throw new CallError("not_configured", { notConfigured: true, status: 503 });
    if (!j.ok) throw new CallError(j.error || `HTTP ${r.status}`, { fatal: r.status === 401 || r.status === 400 || j.fatal === true, status: r.status });
    return j;
  }
}

async function withRetry(fn, label) {
  for (let attempt = 1; ; attempt++) {
    try {
      return await fn();
    } catch (e) {
      if (e.fatal || e.notConfigured || e.notDeployed || attempt >= 3) throw e;
      warn(`${label} attempt ${attempt} failed: ${e.message} — retrying`);
      await sleep(Number(process.env.MF_RETRY_MS || 15000) * attempt);
    }
  }
}

// يقرأ ملف الـ APK الذي بناه سير العمل ويرمّزه Base64 لإرساله للرافع. يعيد null إن لم يوجد ملف محلي.
export async function readApkB64(env, readFileImpl = readFile) {
  const path = String(env.MF_APK || "EmadShettos-PoolAim.apk");
  let buf;
  try {
    buf = await readFileImpl(path);
  } catch {
    return null; // لا ملف محلي (تشغيل يدوي بلا بناء): يسقط إلى سحب GitHub
  }
  if (buf.length < 100 * 1024 || buf[0] !== 0x50 || buf[1] !== 0x4b) {
    throw new CallError(`${path} is not an APK`, { fatal: true });
  }
  return buf.toString("base64");
}

export async function main(env = process.env, deps = {}) {
  const endpoint = String(env.MF_ENDPOINT || "");
  if (!/^https:\/\/[a-z0-9.-]+\.pages\.dev\/api\/mirror$/.test(endpoint) && !env.MF_ALLOW_ANY_ENDPOINT) {
    throw new CallError(`unexpected endpoint ${endpoint}`, { fatal: true });
  }
  const mode = String(env.MF_MODE || "check");
  if (mode !== "check" && mode !== "upload") throw new CallError("MF_MODE must be check or upload", { fatal: true });
  const tag = String(env.MF_TAG || "latest");
  const build = Number(env.MF_BUILD);
  if (!Number.isInteger(build) || build < 1) throw new CallError("MF_BUILD missing", { fatal: true });
  const keep = Number(env.MF_KEEP ?? 1);
  const delayMs = Number(env.MF_CLEANUP_DELAY_S ?? 360) * 1000;
  // من main يجب أن تكون الدالة منشورة (ننتظرها)، ومن Test يكفي تنبيه إن لم تُدمج بعد
  const strict = String(env.MF_REQUIRE_DEPLOYED ?? "1") !== "0";
  const call = (body) => callMirror(endpoint, body, { env, ...(strict ? {} : { deployTries: 1 }), ...(deps.call || {}) });

  try {
    if (mode === "check") {
      const p = await withRetry(() => call({ mode: "probe" }), "probe");
      const reach = p.systemInfo.answered && p.loginEndpoint.answered;
      log(`Cloudflare → MediaFire: ${reach ? "reachable" : "NOT reachable"} (info ${p.systemInfo.ms}ms, login ${p.loginEndpoint.ms}ms)`);
      if (!reach) throw new CallError(`MediaFire does not answer Cloudflare either: ${JSON.stringify(p)}`, { fatal: true });
      if (p.listingDateFields) log(`listing date fields: ${p.listingDateFields.join(", ") || "-"}`);
      if ("siteVersion" in p) log(`website shows version: ${p.siteVersion || "unknown (falls back to v1.0)"}`);
      if (p.folder && p.folder.ok) log(`folder OK: the website download button opens "${p.folder.sitePicks}" (${p.folder.sizeMB} MB, ${p.folder.date})`);
      else warn("تعذّر قراءة مجلد MediaFire العام: تأكد أن المجلد ما زال موجوداً وأنه عام (Public).");
      if (!p.configured) {
        notice("Cloudflare يصل إلى MediaFire بنجاح. بقي إضافة السرّين MEDIAFIRE_EMAIL و MEDIAFIRE_PASSWORD في إعدادات مشروع Cloudflare.");
        await summary([
          "### MediaFire (فحص)",
          "- Cloudflare يصل إلى MediaFire: ✅",
          `- المجلد العام: ${p.folder && p.folder.ok ? `يعمل ✅ وزر الموقع يفتح ${p.folder.sitePicks}` : "تعذّرت قراءته ⚠️"}`,
          "- بيانات الحساب في Cloudflare: لم تُضف بعد"
        ]);
        return { reachable: true, configured: false };
      }
      // تشخيص بتسجيل دخول واحد (بلا إعادة محاولة): يبيّن أي خطوة تفشل ولماذا
      const dg = await call({ mode: "diag" });
      for (const st of dg.steps) log(`diag ${st.ok ? "OK  " : "FAIL"} ${st.step} (${st.ms}ms)${st.ok ? " " + JSON.stringify(Object.fromEntries(Object.entries(st).filter(([k]) => !["step", "ok", "ms"].includes(k)))) : ": " + st.error}`);
      const bad = dg.steps.find((st) => !st.ok);
      if (bad) {
        await summary(["### MediaFire (فحص)", `- فشلت خطوة ${bad.step}: ${bad.error}`]);
        throw new CallError(`MediaFire ${bad.step} failed: ${bad.error}`, { fatal: true });
      }
      const c = await withRetry(() => call({ mode: "check", build, keep }), "check");
      log(`check OK: folder "${c.folder.name}" (${c.folder.privacy}); ${c.name} ${c.exists ? "exists and would be replaced" : "would be uploaded"}`);
      log(`would move ${c.wouldDelete.length} old APK file(s) to the MediaFire trash: ${c.wouldDelete.join(", ") || "-"}`);
      await summary([
        "### MediaFire (فحص فقط، لم يتغير شيء)",
        "- Cloudflare يصل إلى MediaFire وتسجيل الدخول ناجح ✅",
        `- المجلد: ${c.folder.name} (${c.folder.privacy === "public" ? "عام" : c.folder.privacy})`,
        `- ${c.name}: ${c.exists ? "موجود وسيُستبدل محتواه بالنسخة الجديدة" : "سيُرفع"}`,
        `- عند الرفع تُنقل إلى السلة ملفات APK القديمة (${c.wouldDelete.length})${c.wouldDelete.length ? ": " + c.wouldDelete.join("، ") : ""}`
      ]);
      return { reachable: true, configured: true, ...c };
    }

    if (tag !== "latest") throw new CallError("upload only uses the latest release", { fatal: true });
    // البناء يرسل ملف الـ APK مباشرة للرافع (يعمل حتى لو المستودع خاص). إن غاب الملف (تشغيل يدوي بلا بناء) يسقط لسحب GitHub.
    const apkB64 = await readApkB64(env);
    const u = await withRetry(() => call({ mode: "upload", tag, build, keep, ...(apkB64 ? { apkB64 } : {}) }), "upload");
    log(`${u.how}: ${u.url}`);
    const lines = ["### MediaFire", `- الملف: [${u.name}](${u.url})`,
      `- العملية: ${{ "already-there": "موجود مسبقاً", uploaded: "رُفع", replaced: "استُبدل" }[u.how] || u.how}`];

    const deleted = [];
    const failed = [];
    let sitePicksIt = u.sitePicksIt;
    if (keep > 0 && u.pendingDelete > 0) {
      log(`waiting ${Math.round(delayMs / 60000)} min so every visitor gets the new file before ${u.pendingDelete} old file(s) are removed…`);
      await sleep(delayMs);
      for (let round = 0; round < 10; round++) {
        const c = await withRetry(() => call({ mode: "cleanup", keepKey: u.quickkey, keep }), "cleanup");
        deleted.push(...c.deleted);
        failed.push(...c.failed);
        sitePicksIt = c.sitePicksIt;
        if (c.skipped) warn(`لم يُحذف شيء: ${c.skipped}`);
        if (!c.more) break;
      }
      for (const n of deleted) log(`moved to MediaFire trash: ${n}`);
    }
    if (sitePicksIt) log("verified: the website download button opens the new file");
    else warn("رُفع الملف، لكن زر الموقع لا يختاره حالياً. افحص المجلد في MediaFire.");
    lines.push(`- زر الموقع: ${sitePicksIt ? "يفتح هذا الملف ✅" : "لا يفتحه حالياً ⚠️"}`);
    if (keep > 0) lines.push(deleted.length ? `- نُقلت إلى سلة MediaFire (${deleted.length}): ${deleted.join("، ")}` : "- لا توجد نسخ قديمة للحذف");
    if (failed.length) {
      const names = failed.map((f) => f.split(":")[0]);
      warn(`MediaFire لا يسمح بحذف الملفات آلياً. احذف هذه الملفات يدوياً مرة واحدة من مجلدك: ${names.join("، ")}`);
      lines.push(`- احذف يدوياً مرة واحدة (MediaFire يمنع الحذف الآلي): ${names.join("، ")}`);
    }
    await summary(lines);
    return { ...u, deleted, failed, sitePicksIt };
  } catch (e) {
    if (e.notDeployed && !strict) {
      notice("دالة الرفع ليست على الموقع الرسمي بعد، وتُنشر تلقائياً عند الدمج في main. لم يتغير شيء.");
      await summary(["### MediaFire (فحص)", "- دالة الرفع لم تُنشر على الموقع الرسمي بعد (تُنشر عند الدمج في main)"]);
      return { skipped: true, notDeployed: true };
    }
    if (e.notConfigured) {
      notice("لم تُضف بيانات MediaFire في Cloudflare بعد (MEDIAFIRE_EMAIL و MEDIAFIRE_PASSWORD)، لذلك تم تخطي الرفع.");
      await summary(["### MediaFire", "تم التخطي: أضف السرّين MEDIAFIRE_EMAIL و MEDIAFIRE_PASSWORD في إعدادات مشروع Cloudflare."]);
      return { skipped: true };
    }
    throw e;
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main().catch(async (e) => {
    console.log(IN_CI ? `::error::MediaFire: ${e.message}` : `ERROR: ${e.message}`);
    await summary(["### MediaFire", `فشل: ${e.message}`]).catch(() => {});
    process.exit(1);
  });
}

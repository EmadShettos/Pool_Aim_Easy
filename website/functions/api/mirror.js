// POST /api/mirror — يستدعيه GitHub Actions فقط (بشهادة OIDC) لرفع النسخة الرسمية إلى MediaFire.
// أسرار Cloudflare المطلوبة: MEDIAFIRE_EMAIL و MEDIAFIRE_PASSWORD (واختيارياً MEDIAFIRE_APP_ID و MEDIAFIRE_API_KEY).
// الأوضاع: probe (تشخيص بلا بيانات دخول) | diag (تشخيص بتسجيل دخول واحد) | check (فحص بلا تغيير) | upload | cleanup

import { verifyGithubOidc } from "../../lib/github-oidc.js";
import { createClient, REPO, MIRROR_API_VERSION, MirrorError } from "../../lib/mediafire-mirror.js";
import { latestAppVersion } from "../../lib/app-version.js";

export const AUDIENCE = "poolaimeasy-mirror";
const WORKFLOW = ".github/workflows/mediafire.yml";
const KEY_RE = /^[a-z0-9]{6,32}$/i;

function json(obj, status = 200) {
  return new Response(JSON.stringify({ api: MIRROR_API_VERSION, ...obj }), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff"
    }
  });
}

function intIn(v, min, max) {
  const n = Number(v);
  return Number.isInteger(n) && n >= min && n <= max ? n : null;
}

export async function onRequestPost({ request, env }, deps = {}) {
  const auth = request.headers.get("Authorization") || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
  try {
    await verifyGithubOidc(
      token,
      { audience: AUDIENCE, repository: REPO, workflowPath: WORKFLOW, refs: ["refs/heads/main", "refs/heads/Test"] },
      deps.oidc || {}
    );
  } catch (e) {
    return json({ ok: false, error: `unauthorized: ${e.message}` }, 401);
  }

  // الوضع upload يحمل ملف APK مُرمّزاً Base64 (~2–3MB)؛ باقي الأوضاع صغيرة
  const len = Number(request.headers.get("Content-Length") || 0);
  if (len > 48 * 1024 * 1024) return json({ ok: false, error: "body too large" }, 413);
  let body;
  try {
    body = await request.json();
  } catch {
    return json({ ok: false, error: "invalid JSON" }, 400);
  }
  const mode = String((body && body.mode) || "");
  if (!["probe", "diag", "check", "upload", "cleanup"].includes(mode)) return json({ ok: false, error: "invalid mode" }, 400);

  const configured = Boolean(env.MEDIAFIRE_EMAIL && env.MEDIAFIRE_PASSWORD);
  const client = createClient({
    email: env.MEDIAFIRE_EMAIL,
    password: env.MEDIAFIRE_PASSWORD,
    appId: env.MEDIAFIRE_APP_ID,
    apiKey: env.MEDIAFIRE_API_KEY,
    apiBase: env.MF_API_BASE,
    ...(deps.client || {})
  });

  if (mode === "probe") {
    const [p, rel] = await Promise.all([client.probe({ configured }), latestAppVersion(deps.version || {})]);
    return json({ ok: true, mode, configured, siteVersion: rel ? rel.version + (rel.stale ? " (stale)" : "") + " via " + rel.source : null, ...p });
  }
  if (!configured) return json({ ok: false, error: "not_configured" }, 503);
  if (mode === "diag") return json({ ok: true, mode, ...(await client.diag()) });

  const keep = intIn(body.keep ?? 1, 0, 10);
  if (keep === null) return json({ ok: false, error: "invalid keep" }, 400);

  try {
    if (mode === "cleanup") {
      const keepKey = String(body.keepKey || "");
      if (!KEY_RE.test(keepKey)) return json({ ok: false, error: "invalid keepKey" }, 400);
      if (keep < 1) return json({ ok: false, error: "keep must be at least 1 for cleanup" }, 400);
      return json({ ok: true, mode, ...(await client.cleanup({ keepKey, keep })) });
    }
    const build = intIn(body.build, 1, 9_999_999);
    if (build === null) return json({ ok: false, error: "invalid build" }, 400);
    if (mode === "check") return json({ ok: true, mode, ...(await client.check({ build, keep })) });
    // الرفع دائماً من النسخة الرسمية فقط
    if (body.tag !== "latest") return json({ ok: false, error: "upload only accepts the latest release" }, 400);
    // يفضّل الملف المُرسَل من البناء (Base64)؛ وإلا يسحبه من GitHub (احتياطي، يعمل ما دام المستودع عاماً)
    let apk = null;
    if (typeof body.apkB64 === "string" && body.apkB64) {
      try {
        apk = Uint8Array.from(atob(body.apkB64), (c) => c.charCodeAt(0));
      } catch {
        return json({ ok: false, error: "invalid apkB64" }, 400);
      }
      if (apk.length < 100 * 1024 || apk.length > 48 * 1024 * 1024) {
        return json({ ok: false, error: "apk size out of range" }, 400);
      }
    }
    return json({ ok: true, mode, ...(await client.upload({ tag: "latest", build, keep, apk })) });
  } catch (e) {
    const fatal = e instanceof MirrorError && e.fatal;
    return json({ ok: false, error: String((e && e.message) || e), fatal }, fatal ? 422 : 502);
  }
}

export function onRequest() {
  return json({ ok: false, error: "method not allowed" }, 405);
}

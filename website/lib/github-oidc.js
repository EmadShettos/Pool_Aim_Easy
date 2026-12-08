// التحقق من شهادة GitHub Actions (OIDC) داخل Cloudflare.
// الشهادة يوقّعها GitHub نفسه وتثبت: أي مستودع، أي ملف workflow، وأي فرع أرسل الطلب.
// لا توجد كلمة سر مشتركة: من لا يملك صلاحية تشغيل workflow في المستودع لا يستطيع إصدار شهادة صالحة.

export const OIDC_ISSUER = "https://token.actions.githubusercontent.com";
const JWKS_URL = OIDC_ISSUER + "/.well-known/jwks";
const JWKS_TTL_MS = 60 * 60 * 1000;
const SKEW_S = 60;

let jwksCache = { at: 0, keys: null };

function b64urlToBytes(s) {
  const b64 = s.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((s.length + 3) % 4);
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function b64urlJson(s) {
  return JSON.parse(new TextDecoder().decode(b64urlToBytes(s)));
}

async function getJwks(fetchImpl, now, force) {
  if (!force && jwksCache.keys && now - jwksCache.at < JWKS_TTL_MS) return jwksCache.keys;
  const r = await fetchImpl(JWKS_URL, { headers: { Accept: "application/json" }, signal: AbortSignal.timeout(8000) });
  if (!r.ok) throw new Error("jwks unavailable");
  const j = await r.json();
  if (!j || !Array.isArray(j.keys)) throw new Error("jwks malformed");
  jwksCache = { at: now, keys: j.keys };
  return j.keys;
}

/**
 * يعيد claims إن كانت الشهادة صالحة ومطابقة للشروط، وإلا يرمي خطأ.
 * expect: { audience, repository, workflowPath, refs: [..] }
 */
export async function verifyGithubOidc(token, expect, { fetchImpl = fetch, now = Date.now() } = {}) {
  if (typeof token !== "string" || token.length > 8192) throw new Error("token missing");
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("token malformed");
  let header, claims;
  try {
    header = b64urlJson(parts[0]);
    claims = b64urlJson(parts[1]);
  } catch {
    throw new Error("token malformed");
  }
  if (header.alg !== "RS256" || typeof header.kid !== "string") throw new Error("unsupported token");

  let keys = await getJwks(fetchImpl, now, false);
  let jwk = keys.find((k) => k && k.kid === header.kid && k.kty === "RSA");
  if (!jwk) {
    keys = await getJwks(fetchImpl, now, true); // GitHub بدّل مفاتيحه
    jwk = keys.find((k) => k && k.kid === header.kid && k.kty === "RSA");
  }
  if (!jwk) throw new Error("unknown signing key");

  const key = await crypto.subtle.importKey(
    "jwk",
    { kty: "RSA", n: jwk.n, e: jwk.e, alg: "RS256", ext: true },
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );
  const ok = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    key,
    b64urlToBytes(parts[2]),
    new TextEncoder().encode(parts[0] + "." + parts[1])
  );
  if (!ok) throw new Error("bad signature");

  const t = Math.floor(now / 1000);
  if (claims.iss !== OIDC_ISSUER) throw new Error("wrong issuer");
  const aud = Array.isArray(claims.aud) ? claims.aud : [claims.aud];
  if (!aud.includes(expect.audience)) throw new Error("wrong audience");
  if (typeof claims.exp !== "number" || claims.exp < t - SKEW_S) throw new Error("token expired");
  if (typeof claims.nbf === "number" && claims.nbf > t + SKEW_S) throw new Error("token not yet valid");
  if (claims.repository !== expect.repository) throw new Error("wrong repository");
  const jwr = String(claims.job_workflow_ref || "");
  if (!jwr.startsWith(`${expect.repository}/${expect.workflowPath}@`)) throw new Error("wrong workflow");
  if (!expect.refs.includes(claims.ref)) throw new Error("wrong branch");
  if (String(claims.event_name || "").startsWith("pull_request")) throw new Error("pull requests not allowed");
  return claims;
}

// للاختبار فقط
export function _resetJwks() {
  jwksCache = { at: 0, keys: null };
}

// عملاء الخدمات الخارجية: تليجرام، Binance Pay، وقاعدة البيانات (Supabase RPC).
// لا يُطبع أي سرّ (توكن البوت أو مفاتيح Binance) في السجلات أبداً.

// ---------------- Telegram Bot API ----------------
export function createTelegram(token, { fetchImpl = fetch } = {}) {
  const base = `https://api.telegram.org/bot${token}/`;
  async function call(method, payload, timeoutMs = 12000) {
    let res;
    try {
      res = await fetchImpl(base + method, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload || {}),
        signal: AbortSignal.timeout(timeoutMs)
      });
    } catch (e) {
      return { ok: false, error_code: 0, description: `network error (${e && e.name})` };
    }
    try {
      return await res.json();
    } catch {
      return { ok: false, error_code: res.status, description: "invalid response" };
    }
  }
  const html = { parse_mode: "HTML", link_preview_options: { is_disabled: true } };
  return {
    call,
    send: (chat_id, text, extra = {}) => call("sendMessage", { chat_id, text, ...html, ...extra }),
    sendPlain: (chat_id, text, extra = {}) => call("sendMessage", { chat_id, text, link_preview_options: { is_disabled: true }, ...extra }),
    edit: (chat_id, message_id, text, extra = {}) => call("editMessageText", { chat_id, message_id, text, ...html, ...extra }),
    editCaption: (chat_id, message_id, caption, extra = {}) =>
      call("editMessageCaption", { chat_id, message_id, caption, parse_mode: "HTML", ...extra }),
    answer: (callback_query_id, text = "", show_alert = false) =>
      call("answerCallbackQuery", { callback_query_id, text: String(text).slice(0, 190), show_alert }),
    sendPhoto: (chat_id, photo, caption, extra = {}) => call("sendPhoto", { chat_id, photo, caption, parse_mode: "HTML", ...extra }),
    sendDocument: (chat_id, document, caption, extra = {}) =>
      call("sendDocument", { chat_id, document, caption, parse_mode: "HTML", ...extra }),
    // نسخ رسالة كما هي (نص/صورة/صوت...) من محادثة إلى أخرى بدون «محوّلة من»
    copy: (chat_id, from_chat_id, message_id, extra = {}) => call("copyMessage", { chat_id, from_chat_id, message_id, ...extra }),
    leave: (chat_id) => call("leaveChat", { chat_id })
  };
}

// ---------------- Binance Pay (قراءة سجل التحويلات الواردة فقط) ----------------
const hex = (buf) => [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
async function hmacHex(secret, msg) {
  const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return hex(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(msg)));
}

const alnum = (s) => String(s || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
const digits = (s) => String(s || "").replace(/[^0-9]/g, "");
// رقم الطلب كما يراه العميل قد يختلف شكلياً عن رقم الـ API (بادئة أو فواصل)، لذلك نقارن الحروف والأرقام،
// أو الأرقام فقط إن كانت 10 أرقام على الأقل.
export function sameTx(a, b) {
  const A = alnum(a), B = alnum(b);
  if (A.length >= 6 && A === B) return true;
  const da = digits(a), db = digits(b);
  return da.length >= 10 && da === db;
}

export function createBinance({ apiKey, apiSecret, fetchImpl = fetch, now = () => Date.now(), base = "https://api.binance.com" } = {}) {
  const configured = Boolean(apiKey && apiSecret);
  let memo = { at: 0, from: Infinity, rows: [] };

  async function page(startTime, endTime) {
    const q = new URLSearchParams({
      startTime: String(startTime), endTime: String(endTime), limit: "100", recvWindow: "10000", timestamp: String(now())
    }).toString();
    const sig = await hmacHex(apiSecret, q);
    let res;
    try {
      res = await fetchImpl(`${base}/sapi/v1/pay/transactions?${q}&signature=${sig}`, {
        headers: { "X-MBX-APIKEY": apiKey },
        signal: AbortSignal.timeout(12000)
      });
    } catch (e) {
      throw new Error(`binance network error (${e && e.name})`);
    }
    let j = null;
    try {
      j = await res.json();
    } catch {
      j = null;
    }
    if (!res.ok || !j || (j.code && String(j.code) !== "000000") || !Array.isArray(j.data)) {
      const code = j && (j.code ?? "");
      const msg = j && (j.msg || j.message || "");
      throw new Error(`binance HTTP ${res.status} ${code} ${String(msg).slice(0, 80)}`.trim());
    }
    return j.data;
  }

  // سجل التحويلات منذ وقت معيّن (حتى 3 صفحات = 300 عملية)، مع ذاكرة قصيرة لتخفيف الطلبات
  async function history(fromMs) {
    const t = now();
    if (memo.rows.length && t - memo.at < 15000 && memo.from <= fromMs) return memo.rows;
    const rows = [];
    let end = t;
    for (let i = 0; i < 3; i++) {
      const data = await page(fromMs, end);
      rows.push(...data);
      if (data.length < 100) break;
      const oldest = Math.min(...data.map((r) => Number(r.transactionTime) || end));
      if (!(oldest > fromMs)) break;
      end = oldest - 1;
    }
    memo = { at: t, from: fromMs, rows };
    return rows;
  }

  /**
   * يتحقق أن تحويلاً بهذا الرقم وصل إلى حسابنا بالمبلغ والعملة الصحيحة وبعد إنشاء الطلب.
   * النتيجة: { status: ok | not_found | low | currency | old | unavailable, tx?, error? }
   */
  async function verify({ txid, amount, currencies, orderCreatedMs, earliestMinutes }) {
    if (!configured) return { status: "unavailable", error: "not configured" };
    const from = Math.max(orderCreatedMs - earliestMinutes * 60000 - 24 * 3600000, now() - 89 * 24 * 3600000);
    let rows;
    try {
      rows = await history(from);
    } catch (e) {
      return { status: "unavailable", error: e.message };
    }
    const tx = rows.find((r) => r && sameTx(r.transactionId, txid) && ["C2C", "PAY"].includes(String(r.orderType)));
    if (!tx || !(Number(tx.amount) > 0)) return { status: "not_found" };
    if (!currencies.includes(String(tx.currency).toUpperCase())) return { status: "currency", tx };
    if (Number(tx.amount) + 0.005 < Number(amount)) return { status: "low", tx };
    if (Number(tx.transactionTime) < orderCreatedMs - earliestMinutes * 60000) return { status: "old", tx };
    return { status: "ok", tx };
  }

  return { configured, verify, _resetCache: () => (memo = { at: 0, from: Infinity, rows: [] }) };
}

// ---------------- قاعدة البيانات (Supabase PostgREST RPC) ----------------
export class DbError extends Error {
  constructor(message, code) {
    super(message);
    this.code = code || "";
  }
  is(text) {
    return this.message.toLowerCase().includes(text);
  }
}

export function createDb({ url, key, fetchImpl = fetch }) {
  const jwt = String(key || "").startsWith("eyJ");
  async function rpc(fn, args = {}) {
    let res;
    try {
      res = await fetchImpl(`${url}/rest/v1/rpc/${fn}`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          apikey: key,
          // المفاتيح السرية الجديدة (sb_secret_) تُرسل في apikey فقط؛ المفتاح القديم JWT يُرسل في الاثنين
          ...(jwt ? { Authorization: `Bearer ${key}` } : {})
        },
        body: JSON.stringify(args),
        signal: AbortSignal.timeout(10000)
      });
    } catch (e) {
      throw new DbError(`database unreachable (${e && e.name})`, "net");
    }
    const text = await res.text();
    let j = null;
    try {
      j = text ? JSON.parse(text) : null;
    } catch {
      j = null;
    }
    if (!res.ok) throw new DbError((j && (j.message || j.details)) || `HTTP ${res.status}`, j && j.code);
    return j;
  }
  return { rpc };
}

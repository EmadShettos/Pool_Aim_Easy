// منطق بوت Pool Aim Easy: القوائم، الشراء، التحقق من Binance، المراجعة اليدوية، الأسعار والأسئلة الشائعة،
// الدعم من داخل البوت، حالة الاشتراك، وأدوات المدير.
// كل قرار حساس (من هو المدير، التسليم، منع التكرار) يُتحقق منه في قاعدة البيانات أيضاً، لا في البوت وحده.

import { CONFIG, METHOD_META, TEXT_KEYS, STARS_MAX, buildShop, validFor, priceFor, payAmount, payLinkFor } from "./config.js";
import { tr, esc, ADMIN_TEXT as A } from "./i18n.js";
import { DbError } from "./clients.js";

const FUNCTION_PATH = "/functions/v1/telegram-bot";
const REGION = "eu-central-1"; // Binance لا يقبل الطلبات من خوادم أمريكية
const TXID_RE = /^[A-Za-z0-9_-]{6,64}$/;
const INPUT_TTL = 15 * 60e3; // أوضاع الإدخال الحساسة (رد المدير، رسالة الدعم...) تنتهي بعد 15 دقيقة
const TIMED_STEPS = new Set(["sup", "a_rp", "a_find", "a_msg", "a_dev", "a_keyd", "a_bc", "a_bc_ok", "a_cp", "a_cp_ok", "s_val", "s_confirm", "s_dadd", "s_gv"]);
// إصدار لعبة مدعوم: 56.36.3 أو 56.* أو 56.36.* أو *
const GAME_VERSION_RE = /^(\*|\d{1,4}(\.(\d{1,6}|\*)){0,3})$/;
// منشورات القناة: الأزرار المتاحة تحت المنشور (كلها روابط تفتح البوت على صفحتها) ولغتها
const CP_BUTTONS = ["buy", "prices", "download", "support"];
const CP_LANGS = ["ar", "en", "both"];
const CHANNEL_URL_RE = /^https:\/\/t\.me\/([A-Za-z][A-Za-z0-9_]{4,31})\/?$/;
const BOT_USER_RE = /^[A-Za-z][A-Za-z0-9_]{4,31}$/;
const SHOP_TTL = 30e3; // إعدادات المتجر تُعاد قراءتها من قاعدة البيانات كل 30 ثانية على الأكثر
const START_PAYLOADS = new Set(["buy", "prices", "faq", "support", "status", "download", "guide", "orders"]);
const FX_FRESH = 6 * 3600e3;   // سعر الصرف حديث لمدة 6 ساعات
const FX_STALE = 72 * 3600e3;  // وحتى 3 أيام يُستخدم فوراً ويُحدَّث في الخلفية
const ADMIN_DECISION_RE = /^a:(ok|no):\d{1,12}$/; // أزرار القبول/الرفض تحتاج رداً منبثقاً بالنتيجة
const STARS_PAYLOAD_RE = /^o:(\d{1,12})$/;
export const WEBHOOK_UPDATES = ["message", "callback_query", "pre_checkout_query"];
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// سرّ الـ webhook مشتق من توكن البوت: لا يُخزَّن في أي مكان ولا يعرفه إلا تليجرام والدالة
export async function webhookSecret(token) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode("poolaim-webhook:" + token));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, "0")).join("").slice(0, 48);
}

function safeEqual(a, b) {
  const x = String(a || ""), y = String(b || "");
  if (x.length !== y.length || !x.length) return false;
  let d = 0;
  for (let i = 0; i < x.length; i++) d |= x.charCodeAt(i) ^ y.charCodeAt(i);
  return d === 0;
}

// يستخرج رقم العملية من نص حر مثل "Order ID: 4012..." أو "TXN 8AB12..." (أطول مقطع فيه أرقام)
export const cleanTx = (s) => {
  const toks = String(s || "").split(/[\s:#,;|/\\()[\]{}"'«»“”.]+/).filter((t) => /^[A-Za-z0-9_-]{6,64}$/.test(t) && /\d/.test(t));
  return toks.sort((a, b) => b.length - a.length)[0] || "";
};

// فهم الأسئلة المكتوبة بحرية (عربي/إنجليزي/عامية) وتوجيهها للإجابة المناسبة
const normalize = (s) =>
  String(s || "").toLowerCase().replace(/[\u064B-\u065F\u0640]/g, "").replace(/[أإآ]/g, "ا").replace(/ة/g, "ه").replace(/ى/g, "ي");
const INTENTS = [
  ["paid", /(دفعت|حولت|ارسلت المبلغ|تم الدفع|تم التحويل|\bi paid\b|\bpaid\b|sent the money)/],
  ["status", /(حاله اشتراك|اشتراكي|متي ينتهي|ينتهي|المتبقي|status|expir)/],
  ["prices", /(سعر|اسعار|بكام|بكم|كم السعر|كم الاشتراك|تكلف|price|cost|how much)/],
  ["methods", /(دفع|ادفع|طرق|فودافون|كاش|باي ?بال|بينانس|باينانس|ريدوت|redot|binance|paypal|vodafone|payment|\bpay\b)/],
  ["activate", /(تفعيل|افعل|فعل|كود|مفتاح|activat|\bkey\b|\bcode\b|entry)/],
  ["download", /(تحميل|تنزيل|نزل|رابط|تثبيت|\bapk\b|download|install)/],
  ["support", /(دعم|مساعد|مشكل|ساعد|help|support|problem|issue)/],
  ["buy", /(اشتر|شراء|اشتراك|\bbuy\b|subscri|purchase)/],
  ["greet", /^(سلام|السلام|مرحب|اهلا|هاي|hi\b|hello|hey)/]
];
export function intentOf(text) {
  const t = normalize(text);
  if (!t.trim()) return null;
  for (const [name, re] of INTENTS) if (re.test(t)) return name;
  return null;
}

// الأرقام العربية/الفارسية → أرقام عادية (رقم الجهاز، المبالغ، الأيام...)
export const normDigits = (s) =>
  String(s || "").replace(/[٠-٩]/g, (d) => String("٠١٢٣٤٥٦٧٨٩".indexOf(d))).replace(/[۰-۹]/g, (d) => String("۰۱۲۳۴۵۶۷۸۹".indexOf(d)));

// نص كتبه المدير: يُعرض كنص عادي آمن، مع *عريض* و {name} فقط
export function renderCustom(s, vars = {}) {
  return esc(String(s || ""))
    .replace(/\*([^*\n]{1,300})\*/g, "<b>$1</b>")
    .replace(/\{name\}/g, esc(vars.name || ""));
}

function kindOf(msg) {
  if (typeof msg.text === "string") return "text";
  if (Array.isArray(msg.photo)) return "photo";
  if (msg.voice) return "voice";
  if (msg.document) return "document";
  if (msg.video) return "video";
  if (msg.audio) return "audio";
  return "other";
}

export function createBot({ tg, db, binance, fetchImpl = fetch, now = () => Date.now(), log = console, background = null }) {
  let fx = { at: 0, egp: CONFIG.fallbackEgp };
  let fxJob = null;
  let site = { at: 0, info: null };
  let siteJob = null;
  let shop = buildShop(null);
  let shopAt = 0;

  // عمل في الخلفية بعد الرد (لا يؤخر العميل ولا يُسقط الخطأ)
  const bg = (p) => {
    const q = Promise.resolve(p).catch((e) => log.error("background task failed:", e && e.message ? e.message : e));
    if (background) background(q);
    return q;
  };

  // ---------- السرعة: الرد على الزر فوراً، وحفظ الحالة بالتوازي مع إرسال الشاشة ----------
  // ack: يوقف مؤشر التحميل على الزر (مرة واحدة لكل ضغطة)
  function ack(ctx, text = "", alert = false) {
    if (!ctx || !ctx.cbId || ctx.acked) return Promise.resolve(null);
    ctx.acked = true;
    return tg.answer(ctx.cbId, text, alert);
  }
  // كتابة في قاعدة البيانات تخص هذا التحديث: تبدأ فوراً، بالترتيب، ويُنتظر انتهاؤها قبل نهاية التحديث
  function queue(ctx, fn) {
    const prev = ctx.writes;
    const p = prev ? prev.then(fn, fn) : Promise.resolve().then(fn);
    p.catch(() => {});
    ctx.writes = p;
    return p;
  }
  const flush = async (ctx) => {
    if (ctx && ctx.writes) await ctx.writes;
  };

  // إعدادات المتجر الحالية من قاعدة البيانات (عند أي خطأ تبقى آخر نسخة ناجحة أو القيم الاحتياطية)
  async function loadShop(force = false) {
    if (!force && now() - shopAt < SHOP_TTL) return shop;
    try {
      shop = buildShop(await db.rpc("bot_shop_config", {}));
      shopAt = now();
    } catch (e) {
      log.error("shop config load failed:", e && e.message ? e.message : e);
      shopAt = now() - SHOP_TTL + 10e3; // أعد المحاولة بعد 10 ثوانٍ
    }
    return shop;
  }

  // ---------- بيانات خارجية: تُعرض فوراً من الذاكرة/قاعدة البيانات وتُحدَّث في الخلفية ----------
  // جلب سعر الصرف من المصادر (مرة واحدة في نفس الوقت)، ثم حفظه في قاعدة البيانات لكل نسخ البوت
  function refreshFx(budgetMs = 6000) {
    if (fxJob) return fxJob;
    fxJob = (async () => {
      const deadline = now() + budgetMs;
      for (const u of CONFIG.ratesSources) {
        const left = deadline - now();
        if (left < 300) break;
        try {
          const r = await fetchImpl(u, { signal: AbortSignal.timeout(Math.min(left, 4000)) });
          if (!r.ok) continue;
          const j = await r.json();
          const v = Number((j && j.usd && j.usd.egp) || (j && j.rates && j.rates.EGP));
          if (v > 10 && v < 1000) {
            fx = { at: now(), egp: v };
            bg(db.rpc("bot_fx_save", { p_egp: v }));
            return v;
          }
        } catch (_) {
          // المصدر التالي
        }
      }
      if (now() - fx.at > FX_FRESH) fx = { at: now() - FX_FRESH + 3600e3, egp: fx.egp }; // أعد المحاولة بعد ساعة
      return fx.egp;
    })().finally(() => {
      fxJob = null;
    });
    return fxJob;
  }

  async function egpRate() {
    const saved = shop.fx;
    if (saved && saved.at > fx.at) fx = { at: saved.at, egp: saved.egp };
    const age = now() - fx.at;
    if (age < FX_FRESH) return fx.egp;
    if (age < FX_STALE) {
      bg(refreshFx());
      return fx.egp;
    }
    // لا يوجد سعر حديث إطلاقاً (أول تشغيل): ننتظر قليلاً فقط ثم نستخدم الاحتياطي
    const job = bg(refreshFx());
    return Promise.race([job.then(() => fx.egp), sleep(2500).then(() => fx.egp)]);
  }

  function refreshInfo() {
    if (siteJob) return siteJob;
    siteJob = (async () => {
      try {
        const r = await fetchImpl(CONFIG.downloadInfo, { signal: AbortSignal.timeout(4000) });
        const j = await r.json();
        const v = /^\d{1,3}\.\d{1,3}\.\d{1,7}$/.test(String(j && j.version)) ? String(j.version) : "";
        site = { at: now(), info: v ? { version: v, sizeMB: /^\d{1,4}(\.\d)?$/.test(String(j.sizeMB || "")) ? String(j.sizeMB) : "" } : site.info };
      } catch (_) {
        site = { at: now() - 8 * 60e3, info: site.info };
      }
      return site.info;
    })().finally(() => {
      siteJob = null;
    });
    return siteJob;
  }

  async function appInfo() {
    if (now() - site.at < 10 * 60e3) return site.info;
    if (site.info) {
      bg(refreshInfo());
      return site.info;
    }
    const job = bg(refreshInfo());
    return Promise.race([job.then(() => site.info), sleep(2000).then(() => site.info)]);
  }

  // ---------- أدوات العرض ----------
  const btn = (text, data) => ({ text, callback_data: data });
  const urlBtn = (text, url) => ({ text, url });
  const markup = (rows) => ({ reply_markup: { inline_keyboard: rows } });
  const langRows = () => [[btn("🇸🇦 العربية", "lang:ar"), btn("🇬🇧 English", "lang:en")]];
  const adminBack = () => markup([[btn(A.back, "admin")]]);

  function fmtDate(iso, lang) {
    const d = new Date(iso);
    if (!iso || isNaN(d)) return "-";
    return new Intl.DateTimeFormat(lang === "en" ? "en-GB" : "ar-EG-u-nu-latn", {
      day: "numeric", month: "long", year: "numeric", timeZone: "Asia/Riyadh"
    }).format(d);
  }
  const fmtAr = (iso) => fmtDate(iso, "ar");

  function planOf(draft) {
    if (!draft) return null;
    return draft.pl === "custom" ? shop.customPlan(draft.mo) : shop.planById(draft.pl);
  }
  const customText = (key, lang) => {
    const t = shop.texts[key];
    return t && t[lang === "en" ? "en" : "ar"] ? t[lang === "en" ? "en" : "ar"] : "";
  };
  const announceLine = (lang) => {
    const a = customText("announce", lang);
    return a ? `\n\n📢 ${renderCustom(a)}` : "";
  };
  const welcomeText = (ctx) => {
    const w = customText("welcome", ctx.lang);
    return (w ? renderCustom(w, { name: ctx.firstName }) : ctx.L.welcome(ctx.firstName)) + announceLine(ctx.lang);
  };
  function planText(L, plan) {
    const label = plan.id === "custom" ? L.months(plan.months) : L.plan_label[plan.id] || plan.id;
    return L.plan_text(label, plan.days, plan.bonus);
  }
  function planTextFromOrder(L, o) {
    const label = o.plan_id === "custom" ? L.months(Math.round(o.paid_days / 30)) : L.plan_label[o.plan_id] || o.plan_id;
    return L.plan_text(label, o.paid_days, o.bonus_days);
  }
  const methodName = (id, lang = "ar") => {
    const m = shop.methodById(id) || METHOD_META[id];
    return m ? m[lang] || m.en : String(id || "-");
  };
  // تفعيل فوري تلقائي: النجوم دائماً، وBinance إن كان مفتاح القراءة مضبوطاً
  const isAuto = (m) => Boolean(m && (m.stars || (m.auto && binance.configured)));
  const userLabel = (u) => `${esc(u.first_name || "?")}${u.username ? ` @${esc(u.username)}` : ""} (<code>${esc(u.tg_id)}</code>)`;
  const freshInput = (st) => Number(st && st.at) > now() - INPUT_TTL;

  function homeRows(L, isAdmin) {
    const rows = [
      [btn(L.btn_buy, "buy")],
      [btn(L.btn_prices, "prices"), btn(L.btn_faq, "faq")],
      [btn(L.btn_status, "status"), btn(L.btn_orders, "orders")],
      [btn(L.btn_download, "download"), btn(L.btn_guide, "guide")],
      [btn(L.btn_support, "support"), urlBtn(L.btn_channel, shop.links.channel)],
      [btn(L.btn_lang, L === tr("en") ? "lang:ar" : "lang:en")]
    ];
    if (isAdmin) rows.push([btn(L.btn_admin, "admin")]);
    return rows;
  }

  // يعدّل رسالة الأزرار إن أمكن (قائمة نظيفة)، وإلا يرسل رسالة جديدة
  async function show(ctx, text, rows) {
    const extra = rows ? markup(rows) : {};
    if (ctx.cbMsg && !ctx.cbInvoice) {
      const r = await tg.edit(ctx.chatId, ctx.cbMsg, text, extra);
      if (r && (r.ok || /not modified/i.test(String(r.description)))) return r;
    }
    return tg.send(ctx.chatId, text, extra);
  }

  // لا ينتظر: الحفظ يجري بالتوازي مع إرسال الشاشة التالية، وبالترتيب، ويُنتظر قبل نهاية التحديث
  function setState(ctx, state) {
    ctx.state = state;
    queue(ctx, () => db.rpc("bot_set_state", { p_tg: ctx.userId, p_state: state }));
    return null;
  }

  async function home(ctx, greet = false) {
    if (ctx.state && Object.keys(ctx.state).length) await setState(ctx, {});
    return show(ctx, greet ? welcomeText(ctx) : ctx.L.menu + announceLine(ctx.lang), homeRows(ctx.L, ctx.isAdmin));
  }

  async function adminIds() {
    try {
      const ids = await db.rpc("bot_admin_ids", {});
      return Array.isArray(ids) ? ids.map(Number).filter((n) => n > 0) : [];
    } catch (_) {
      return [];
    }
  }

  // ---------- الأسعار وطرق الدفع والأسئلة الشائعة ----------
  async function showPrices(ctx) {
    const L = ctx.L, rate = await egpRate(), c = shop.custom;
    const lines = shop.plans.map((p) => L.price_line(L.plan_label[p.id], p.usd, p.days, p.bonus, Math.ceil(p.usd * rate)));
    const stars = shop.activeMethods.find((m) => m.stars);
    const note = L.egp_note + (stars ? "\n" + L.stars_note(stars.rate) : "");
    const text = L.prices_text(lines, c ? L.custom_line(c.perMonthUsd, c.bonus, c.min, c.max) : "", note);
    return show(ctx, text, [[btn(L.btn_buy, "buy")], [btn(L.btn_methods, "methods"), btn(L.btn_faq, "faq")], [btn(L.btn_back, "home")]]);
  }

  async function showMethodsInfo(ctx) {
    const L = ctx.L;
    const lines = shop.activeMethods.map((m) => L.method_line(m[ctx.lang] || m.en, m.stars ? "⭐" : m.cur, isAuto(m)));
    return show(ctx, L.methods_text(lines), [[btn(L.btn_buy, "buy")], [btn(L.btn_prices, "prices"), btn(L.btn_faq, "faq")], [btn(L.btn_back, "home")]]);
  }

  async function showFaq(ctx) {
    const L = ctx.L;
    const rows = Object.entries(L.faq).map(([k, v]) => [btn(v[0], `f:${k}`)]);
    rows.push([btn(L.btn_support, "support")], [btn(L.btn_back, "home")]);
    return show(ctx, L.faq_title, rows);
  }

  async function showFaqItem(ctx, key) {
    const L = ctx.L;
    if (key === "prices") return showPrices(ctx);
    if (key === "methods") return showMethodsInfo(ctx);
    if (key === "activate") return showGuide(ctx);
    const item = Object.prototype.hasOwnProperty.call(L.faq, key) ? L.faq[key] : null;
    if (!item || !item[1]) return showFaq(ctx);
    const own = customText("faq_" + key, ctx.lang);
    return show(ctx, own ? renderCustom(own) : item[1], [[btn(L.btn_faq, "faq"), btn(L.btn_support, "support")], [btn(L.btn_home, "home")]]);
  }

  async function showGuide(ctx) {
    const L = ctx.L;
    return show(ctx, L.guide_text, [[btn(L.btn_download, "download"), btn(L.btn_buy, "buy")], [btn(L.btn_faq, "faq"), btn(L.btn_back, "home")]]);
  }

  async function showDownload(ctx) {
    const L = ctx.L, info = await appInfo();
    return show(ctx, L.download_text(info), [
      [urlBtn(L.btn_dl, CONFIG.download)],
      [urlBtn(L.btn_site, CONFIG.site), urlBtn(L.btn_channel, shop.links.channel)],
      [btn(L.btn_guide, "guide"), btn(L.btn_back, "home")]
    ]);
  }

  async function showSupport(ctx) {
    const L = ctx.L;
    if (ctx.state && ctx.state.step) await setState(ctx, {});
    return show(ctx, L.support_title, [
      [btn(L.btn_sup_write, "sup")],
      [urlBtn(L.btn_sup_direct, shop.links.support)],
      [btn(L.btn_faq, "faq"), btn(L.btn_back, "home")]
    ]);
  }

  async function showTerms(ctx) {
    const L = ctx.L;
    return show(ctx, L.terms_text, [[urlBtn(L.btn_site, CONFIG.site)], [btn(L.btn_buy, "buy"), btn(L.btn_back, "home")]]);
  }

  async function showPaySupport(ctx) {
    const L = ctx.L;
    if (ctx.state && ctx.state.step) setState(ctx, {});
    return show(ctx, L.paysupport_text, [
      [btn(L.btn_sup_write, "sup")],
      [urlBtn(L.btn_sup_direct, shop.links.support)],
      [btn(L.btn_orders, "orders"), btn(L.btn_back, "home")]
    ]);
  }

  async function askStatus(ctx) {
    await setState(ctx, { step: "status" });
    return tg.send(ctx.chatId, ctx.L.status_ask, markup([[btn(ctx.L.btn_cancel, "home")]]));
  }

  // ---------- الشراء ----------
  async function salesPausedReply(ctx) {
    const L = ctx.L;
    return show(ctx, L.sales_paused, [[btn(L.btn_support, "support"), urlBtn(L.btn_channel, shop.links.channel)], [btn(L.btn_back, "home")]]);
  }

  async function showPlans(ctx) {
    const L = ctx.L;
    if (ctx.salesPaused && !ctx.isAdmin) return salesPausedReply(ctx);
    const prev = (ctx.state && ctx.state.draft) || {};
    const draft = { dc: prev.dc, dp: prev.dp || 0, ...(prev.dev ? { dev: prev.dev } : {}) };
    await setState(ctx, { step: "buy", draft });
    const rows = shop.plans.map((p) => [btn(L.plan_btn(L.plan_label[p.id], priceFor(p, draft.dp), p.bonus), `p:${p.id}`)]);
    if (shop.custom) rows.push([btn(L.btn_custom, "custom")]);
    if (!draft.dc && Object.keys(shop.discounts).length) rows.push([btn(L.btn_discount, "disc")]);
    rows.push([btn(L.btn_prices, "prices"), btn(L.btn_back, "home")]);
    return show(ctx, L.plans_title(draft.dc ? { code: draft.dc, pct: draft.dp } : null) + (draft.dev ? "\n\n" + L.plans_dev(draft.dev) : ""), rows);
  }

  // الشراء من زر التطبيق: رقم الجهاز معروف، فيختار العميل الباقة ووسيلة الدفع فقط ويُفعَّل الجهاز تلقائياً
  async function startDeviceBuy(ctx, id) {
    const L = ctx.L;
    if (ctx.salesPaused && !ctx.isAdmin) return salesPausedReply(ctx);
    const s = await db.rpc("bot_device_status", { p_tg: ctx.userId, p_public_id: String(id) });
    if (s && !s.limited && !s.found) {
      setState(ctx, {});
      return tg.send(ctx.chatId, L.dev_link_unknown, markup([[btn(L.btn_buy, "buy")], [btn(L.btn_home, "home")]]));
    }
    if (s && s.found && !s.active) {
      setState(ctx, {});
      return tg.send(ctx.chatId, L.status_inactive(String(id)), markup([[btn(L.btn_support, "support")], [btn(L.btn_home, "home")]]));
    }
    ctx.state = { step: "buy", draft: { dev: id } };
    ctx.cbMsg = null;
    return showPlans(ctx);
  }

  async function showCustom(ctx) {
    const L = ctx.L, c = shop.custom, rows = [];
    if (!c) return showPlans(ctx);
    let row = [];
    for (let m = c.min; m <= c.max; m++) {
      row.push(btn(L.months(m), `c:${m}`));
      if (row.length === 3) { rows.push(row); row = []; }
    }
    if (row.length) rows.push(row);
    rows.push([btn(L.btn_back, "buy")]);
    return show(ctx, L.custom_title(c.perMonthUsd, c.bonus), rows);
  }

  async function showMethods(ctx, draft) {
    const L = ctx.L, plan = planOf(draft);
    if (!plan) return showPlans(ctx);
    const usd = priceFor(plan, draft.dp);
    const egp = await egpRate();
    await setState(ctx, { step: "buy", draft });
    const rows = shop.activeMethods
      .map((m) => ({ m, amt: payAmount(m, usd, egp) }))
      .filter((x) => !x.m.stars || x.amt.amount <= STARS_MAX)
      .map(({ m, amt }) => [btn(L.method_btn(m[ctx.lang] || m.en, amt.text, isAuto(m)), `m:${m.id}`)]);
    rows.push([btn(L.btn_back, "buy")]);
    return show(ctx, L.methods_title(planText(L, plan), usd), rows);
  }

  async function showDelivery(ctx, draft) {
    const L = ctx.L;
    await setState(ctx, { step: "buy", draft });
    return show(ctx, L.delivery_title, [[btn(L.btn_key, "d:key")], [btn(L.btn_device, "d:dev")], [btn(L.btn_back, draft.pl === "custom" ? `c:${draft.mo}` : `p:${draft.pl}`)]]);
  }

  async function createOrder(ctx, draft, publicId) {
    const L = ctx.L, plan = planOf(draft), method = shop.methodById(draft && draft.me);
    if (!plan || !method || !method.enabled) return showPlans(ctx);
    const usd = priceFor(plan, draft.dp);
    const amt = payAmount(method, usd, await egpRate());
    let o;
    try {
      o = await db.rpc("bot_create_order", {
        p_tg: ctx.userId, p_plan_id: plan.id, p_paid_days: plan.days, p_bonus_days: plan.bonus, p_price_usd: usd,
        p_discount_code: draft.dc || "", p_discount_pct: draft.dp || 0, p_method: method.id,
        p_pay_amount: amt.amount, p_pay_currency: amt.cur,
        p_delivery: publicId ? "device" : "key", p_public_id: publicId || null
      });
    } catch (e) {
      if (e instanceof DbError && e.is("sales paused")) return salesPausedReply(ctx);
      if (e instanceof DbError && e.is("too many orders")) return tg.send(ctx.chatId, L.too_many_orders);
      if (e instanceof DbError && e.is("device not found")) {
        // من زر التطبيق لا توجد خطوة لإدخال الرقم، فنشرح للعميل ونعيده للقائمة بدل طلب رقم لن يُقرأ
        if (draft && draft.dev) {
          setState(ctx, {});
          return tg.send(ctx.chatId, L.dev_link_unknown, markup([[btn(L.btn_buy, "buy")], [btn(L.btn_home, "home")]]));
        }
        return tg.send(ctx.chatId, L.device_unknown);
      }
      if (e instanceof DbError && e.is("not allowed")) return null;
      throw e;
    }
    return showPayment(ctx, o);
  }

  // تعليمات الدفع لطلب مفتوح (عند إنشائه أو عند متابعته لاحقاً)
  async function showPayment(ctx, o) {
    const L = ctx.L;
    const method = shop.methodById(o.method) || { id: o.method, ...METHOD_META[o.method], payTo: "-", payLink: "" };
    if (o.method === "stars") return sendStarsInvoice(ctx, o);
    const auto = isAuto(method);
    await setState(ctx, { step: "pay", order: o.id, me: method.id });
    const n = Number(o.pay_amount);
    const num = Number.isInteger(n) ? String(n) : n.toFixed(2);
    const amt = { amount: n, cur: o.pay_currency, text: o.pay_currency === "USD" ? `$${num}` : `${num} ${o.pay_currency}` };
    const deliveryText = o.delivery === "device" ? L.deliver_device(o.public_id) : L.deliver_key;
    const note = customText("pay_note", ctx.lang);
    const text = L.order_box(o, planTextFromOrder(L, o), method[ctx.lang] || method.en, amt.text, method.payTo, deliveryText) +
      (auto ? L.pay_steps_auto : L.pay_steps_manual) + (note ? `\n\n📌 ${renderCustom(note)}` : "");
    const rows = [];
    const link = payLinkFor(method, amt);
    if (link) rows.push([urlBtn(L.btn_paylink, link)]);
    if (auto) rows.push([btn(L.btn_manual, `manual:${o.id}`)]);
    rows.push([btn(L.btn_cancel_order, `cancel:${o.id}`)]);
    rows.push([btn(L.btn_support, "support")]);
    return show(ctx, text, rows);
  }

  // فاتورة نجوم تليجرام: زر «ادفع» داخل تليجرام، والتسليم تلقائي عند وصول الدفع الناجح
  async function sendStarsInvoice(ctx, o) {
    const L = ctx.L;
    setState(ctx, { step: "pay", order: o.id, me: "stars" });
    const stars = Math.round(Number(o.pay_amount));
    const label = o.plan_id === "custom" ? L.months(Math.round(o.paid_days / 30)) : L.plan_label[o.plan_id] || o.plan_id;
    const delivery = o.delivery === "device" ? L.inv_device(o.public_id) : L.inv_key;
    const invoice = tg.call("sendInvoice", {
      chat_id: ctx.chatId,
      title: L.inv_title(label).slice(0, 32),
      description: L.inv_desc(o.id, planTextFromOrder(L, o), delivery).slice(0, 255),
      payload: `o:${o.id}`,
      provider_token: "",
      currency: "XTR",
      prices: [{ label: L.inv_label.slice(0, 32), amount: stars }],
      reply_markup: { inline_keyboard: [
        [{ text: L.btn_pay_stars(stars), pay: true }],
        [btn(L.btn_cancel_order, `cancel:${o.id}`)],
        [btn(L.btn_terms, "terms"), btn(L.btn_support, "support")]
      ] }
    });
    // القائمة السابقة تُحذف لتبقى الفاتورة وحدها أمام العميل (بالتوازي مع إرسالها)
    const removeMenu = ctx.cbMsg ? tg.call("deleteMessage", { chat_id: ctx.chatId, message_id: ctx.cbMsg }) : null;
    const [r] = await Promise.all([invoice, removeMenu]);
    if (!r || !r.ok) {
      log.error("sendInvoice failed:", r && r.description);
      setState(ctx, {});
      await db.rpc("bot_cancel_order", { p_tg: ctx.userId, p_order_id: o.id }).catch(() => {});
      return tg.send(ctx.chatId, L.stars_failed, markup([[btn(L.btn_buy, "buy")], [btn(L.btn_support, "support")]]));
    }
    return r;
  }

  async function latestOpenOrder(ctx) {
    const list = await db.rpc("bot_user_orders", { p_tg: ctx.userId, p_limit: 5 });
    return Array.isArray(list) ? list.find((o) => o.status === "awaiting_payment") || null : null;
  }

  // ---------- التسليم ----------
  async function deliverToCustomer(o) {
    const L = tr(o.lang);
    const text = o.delivery === "device" ? L.delivered_device(o, fmtDate(o.premium_until, o.lang)) : L.delivered_key(o);
    const rows = [[btn(L.btn_download, "download"), btn(L.btn_guide, "guide")], [btn(L.btn_home, "home")]];
    const [, sent] = await Promise.all([
      db.rpc("bot_set_state", { p_tg: o.tg_id, p_state: {} }).catch(() => {}),
      sendRetry(o.tg_id, text, markup(rows))
    ]);
    return sent;
  }

  // رسالة مهمة (تسليم/استرجاع): تُعاد المحاولة عند خطأ مؤقت في الشبكة أو ضغط تليجرام
  async function sendRetry(chatId, text, extra) {
    let r = null;
    for (let i = 0; i < 3; i++) {
      r = await tg.send(chatId, text, extra);
      if (r && r.ok) return r;
      if (r && r.error_code === 403) return r; // العميل أوقف البوت
      const wait = r && r.error_code === 429 ? Math.min(Number(r.parameters && r.parameters.retry_after) || 1, 5) * 1000 : 600 * (i + 1);
      await sleep(wait);
    }
    return r;
  }

  // ---------- نجوم تليجرام: فحص ما قبل الدفع ----------
  // تليجرام يسأل البوت قبل خصم النجوم؛ نوافق فقط إن كان الطلب مفتوحاً لنفس العميل وبنفس المبلغ
  async function onPreCheckout(q) {
    const from = q.from || {};
    const m = STARS_PAYLOAD_RE.exec(String(q.invoice_payload || ""));
    let res = { ok: false, reason: "order" };
    if (m && Number(from.id) > 0 && !from.is_bot) {
      try {
        res = await db.rpc("bot_stars_precheck", {
          p_tg: Number(from.id), p_order_id: Number(m[1]), p_amount: Number(q.total_amount) || 0, p_currency: String(q.currency || "")
        });
      } catch (e) {
        log.error("precheck failed:", e && e.message ? e.message : e);
        res = { ok: false, reason: "error" };
      }
    }
    if (res && res.ok) return tg.call("answerPreCheckoutQuery", { pre_checkout_query_id: q.id, ok: true });
    const lang = (res && res.lang) || (String(from.language_code || "").startsWith("ar") || !from.language_code ? "ar" : "en");
    const L = tr(lang);
    return tg.call("answerPreCheckoutQuery", {
      pre_checkout_query_id: q.id, ok: false, error_message: L.pcq[(res && res.reason) || "order"] || L.pcq.order
    });
  }

  // ---------- نجوم تليجرام: الدفع الناجح ----------
  // يُستدعى مباشرة (وليس في الخلفية): إن فشل الحفظ في قاعدة البيانات يرجع خطأ فيعيد تليجرام الإرسال لاحقاً.
  // لا يُكرَّر التسليم أبداً: نفس رقم الدفعة يعطي نفس النتيجة في قاعدة البيانات.
  async function onPaid(msg) {
    const sp = msg.successful_payment || {};
    const from = msg.from || {};
    const userId = Number(from.id);
    if (!(userId > 0) || from.is_bot || !msg.chat || msg.chat.type !== "private") return null;
    const m = STARS_PAYLOAD_RE.exec(String(sp.invoice_payload || ""));
    const chargeId = String(sp.telegram_payment_charge_id || "");
    if (!chargeId) {
      log.error("successful_payment without charge id");
      return null;
    }
    const r = await db.rpc("bot_stars_paid", {
      p_tg: userId, p_order_id: m ? Number(m[1]) : 0, p_charge_id: chargeId,
      p_amount: Number(sp.total_amount) || 0, p_currency: String(sp.currency || "")
    });
    if (r.result === "delivered") {
      await deliverToCustomer(r.order);
      bg(notifyAdminsAutoSale(r.order));
      return r;
    }
    if (r.result === "refund") return refundStars(r, `${esc(from.first_name || "?")}${from.username ? ` @${esc(from.username)}` : ""} (<code>${userId}</code>)`);
    return r; // already: عولجت من قبل
  }

  // إعادة النجوم للعميل (تلقائياً)، مع إبلاغ العميل والمدير
  async function refundStars(r, userText) {
    const res = await tg.call("refundStarPayment", { user_id: Number(r.tg_id), telegram_payment_charge_id: String(r.charge_id) });
    const ok = Boolean(res && (res.ok || /CHARGE_ALREADY_REFUNDED/i.test(String(res.description || ""))));
    await db.rpc("bot_stars_refund_result", {
      p_payment_id: r.payment_id, p_ok: ok, p_note: ok ? "" : String((res && res.description) || "refund failed").slice(0, 200), p_by: "auto"
    }).catch((e) => log.error("refund result save failed:", e && e.message ? e.message : e));
    const L = tr(r.lang);
    await sendRetry(Number(r.tg_id), ok ? L.stars_refunded(r.amount) : L.stars_refund_wait(r.amount),
      markup([[btn(L.btn_buy, "buy"), btn(L.btn_support, "support")]]));
    const rows = ok ? markup([[btn(A.profile, `a:u:${r.tg_id}`)]]) : markup([[btn(A.rf_btn, `a:rf:${r.payment_id}`)], [btn(A.profile, `a:u:${r.tg_id}`)]]);
    for (const id of await adminIds()) await tg.send(id, A.stars_refund_alert(userText, r.amount, r.reason, ok, null), rows);
    return r;
  }

  // المدير يعيد النجوم يدوياً بعد فشل الإعادة التلقائية
  async function adminRefund(ctx, paymentId) {
    const p = await db.rpc("bot_admin_star_payment", { p_admin: ctx.userId, p_payment_id: paymentId });
    if (!p || !p.found || p.status !== "refund_needed") return tg.send(ctx.chatId, A.rf_already, adminBack());
    const res = await tg.call("refundStarPayment", { user_id: Number(p.tg_id), telegram_payment_charge_id: String(p.charge_id) });
    const ok = Boolean(res && (res.ok || /CHARGE_ALREADY_REFUNDED/i.test(String(res.description || ""))));
    await db.rpc("bot_stars_refund_result", {
      p_payment_id: p.id, p_ok: ok, p_note: ok ? "" : String((res && res.description) || "refund failed").slice(0, 200), p_by: `admin:${ctx.userId}`
    });
    if (!ok) return tg.send(ctx.chatId, A.rf_failed(res && res.description), markup([[btn(A.rf_btn, `a:rf:${p.id}`)], [btn(A.back, "admin")]]));
    const L = tr(p.lang);
    await tg.send(Number(p.tg_id), L.stars_refunded(p.amount), markup([[btn(L.btn_buy, "buy"), btn(L.btn_support, "support")]]));
    return tg.send(ctx.chatId, A.rf_done(p.amount), adminBack());
  }

  async function notifyAdminsAutoSale(o) {
    const L = tr("ar");
    for (const id of await adminIds()) {
      await tg.send(id, A.auto_sale(o, userLabel(o), planTextFromOrder(L, o)), markup([[btn(A.msg_user, `a:rp:${o.tg_id}`), btn(A.profile, `a:u:${o.tg_id}`)]]));
    }
  }

  function orderCardRows(o) {
    const rows = [];
    if (o.status === "pending_review" || o.status === "awaiting_payment") rows.push([btn(A.approve, `a:ok:${o.id}`), btn(A.reject, `a:no:${o.id}`)]);
    rows.push([btn(A.msg_user, `a:rp:${o.tg_id}`), btn(A.profile, `a:u:${o.tg_id}`)]);
    if (o.status === "pending_review") rows.push([btn(A.ban, `a:ban:${o.tg_id}`)]);
    return markup(rows);
  }
  const orderCardText = (o) => A.order_card(o, userLabel(o), planTextFromOrder(tr("ar"), o), methodName(o.method)) + A.warnings(o);

  // بطاقة الطلب للمدير: صورة الإيصال + التفاصيل + أزرار القرار
  async function sendOrderCard(chatId, o) {
    const caption = orderCardText(o), rows = orderCardRows(o);
    const f = String(o.receipt_file_id || "");
    const kind = f.slice(0, 2), fileId = f.slice(2);
    let r = null;
    if (kind === "p:") r = await tg.sendPhoto(chatId, fileId, caption, rows);
    if (kind === "d:" || (r && !r.ok)) r = await tg.sendDocument(chatId, fileId, caption, rows);
    if (!r || !r.ok) r = await tg.send(chatId, caption, rows);
    return r;
  }

  async function editCard(ctx, text, extra) {
    const r = await tg.editCaption(ctx.chatId, ctx.cbMsg, text, extra);
    if (r && r.ok) return r;
    return tg.edit(ctx.chatId, ctx.cbMsg, text, extra);
  }

  async function submitReview(ctx, orderId, txid, receipt) {
    const L = ctx.L;
    let o;
    try {
      o = await db.rpc("bot_submit_review", {
        p_tg: ctx.userId, p_order_id: orderId, p_txid: txid, p_file_id: receipt.id, p_file_uid: receipt.uid || null
      });
    } catch (e) {
      if (e instanceof DbError && (e.is("receipt used") || e.is("bot_orders_receipt_once"))) return tg.send(ctx.chatId, L.receipt_used);
      if (e instanceof DbError && (e.is("txid used") || e.is("duplicate key"))) return tg.send(ctx.chatId, L.tx_used);
      if (e instanceof DbError && e.is("too many pending")) {
        await setState(ctx, {});
        return tg.send(ctx.chatId, L.too_many_pending, markup([[btn(L.btn_support, "support")]]));
      }
      if (e instanceof DbError && e.is("invalid txid")) {
        await setState(ctx, { step: "rcpt_tx", order: orderId, rc: receipt.id, ru: receipt.uid });
        return tg.send(ctx.chatId, L.ask_txid_after_receipt);
      }
      if (e instanceof DbError && e.is("order not open")) {
        await setState(ctx, {});
        return tg.send(ctx.chatId, L.expired_order, markup([[btn(L.btn_buy, "buy"), btn(L.btn_orders, "orders")]]));
      }
      throw e;
    }
    await setState(ctx, {});
    await tg.send(ctx.chatId, L.review_sent(o.id), markup([[btn(L.btn_orders, "orders"), btn(L.btn_home, "home")]]));
    for (const id of await adminIds()) await sendOrderCard(id, o);
    return o;
  }

  // ---------- التحقق التلقائي من Binance ----------
  async function checkBinance(ctx, orderId, rawTx) {
    const L = ctx.L;
    const txid = cleanTx(rawTx);
    if (!TXID_RE.test(txid)) return tg.send(ctx.chatId, L.tx_bad);
    const o = await db.rpc("bot_get_order", { p_tg: ctx.userId, p_order_id: orderId });
    if (!o || o.tg_id !== ctx.userId || o.status !== "awaiting_payment") {
      await setState(ctx, {});
      return tg.send(ctx.chatId, L.expired_order, markup([[btn(L.btn_buy, "buy"), btn(L.btn_orders, "orders")]]));
    }
    if (!binance.configured) {
      await setState(ctx, { step: "rcpt", order: orderId, tx: txid });
      return tg.send(ctx.chatId, L.tx_unavailable);
    }
    const attempts = await db.rpc("bot_note_attempt", { p_tg: ctx.userId, p_order_id: orderId, p_note: `check ${txid}` });
    if (attempts < 0) return tg.send(ctx.chatId, L.expired_order);
    if (attempts > CONFIG.binance.maxAttempts) {
      await setState(ctx, { step: "rcpt", order: orderId, tx: txid });
      return tg.send(ctx.chatId, L.too_many_attempts);
    }
    await tg.send(ctx.chatId, L.checking);
    const v = await binance.verify({
      txid, amount: Number(o.pay_amount), currencies: CONFIG.binance.currencies,
      orderCreatedMs: Date.parse(o.created_at), earliestMinutes: CONFIG.binance.earliestMinutes
    });
    const manualRow = [[btn(L.btn_manual, `manual:${orderId}`)], [btn(L.btn_support, "support")]];
    if (v.status === "ok") {
      let done;
      try {
        done = await db.rpc("bot_fulfill", {
          p_order_id: orderId, p_actor: "auto", p_txid: String(v.tx.transactionId),
          p_note: `binance ${v.tx.amount} ${v.tx.currency} @${v.tx.transactionTime}`
        });
      } catch (e) {
        if (e instanceof DbError && (e.is("txid used") || e.is("duplicate key"))) return tg.send(ctx.chatId, L.tx_used);
        if (e instanceof DbError && (e.is("order closed") || e.is("not found"))) return tg.send(ctx.chatId, L.expired_order);
        throw e;
      }
      if (done.already) return null; // رسالة متزامنة سلّمت الطلب بالفعل
      await flush(ctx); // لا تسبق كتابة حالة قديمة رسالة التسليم
      await deliverToCustomer(done);
      ctx.state = {};
      await notifyAdminsAutoSale(done);
      return done;
    }
    if (v.status === "unavailable") {
      log.error("binance verify unavailable:", v.error);
      await setState(ctx, { step: "rcpt", order: orderId, tx: txid });
      return tg.send(ctx.chatId, L.tx_unavailable);
    }
    if (v.status === "not_found") return tg.send(ctx.chatId, L.tx_not_found(CONFIG.binance.maxAttempts - attempts), markup(manualRow));
    if (v.status === "low") return tg.send(ctx.chatId, L.tx_low(`${v.tx.amount} ${v.tx.currency}`, `${o.pay_amount} ${o.pay_currency}`), markup(manualRow));
    if (v.status === "currency") return tg.send(ctx.chatId, L.tx_currency(v.tx.currency), markup(manualRow));
    return tg.send(ctx.chatId, L.tx_old, markup(manualRow));
  }

  // ---------- حالة الاشتراك والطلبات ----------
  async function deviceStatus(ctx, raw) {
    const L = ctx.L;
    const id = String(raw || "").replace(/\D/g, "");
    if (!/^\d{6}$/.test(id)) return tg.send(ctx.chatId, L.device_bad, markup([[btn(L.btn_cancel, "home")]]));
    const s = await db.rpc("bot_device_status", { p_tg: ctx.userId, p_public_id: id });
    await setState(ctx, {});
    const back = markup([[btn(L.btn_buy, "buy")], [btn(L.btn_home, "home")]]);
    if (s.limited) return tg.send(ctx.chatId, L.status_limited, back);
    if (!s.found) return tg.send(ctx.chatId, L.status_not_found, back);
    if (!s.active) return tg.send(ctx.chatId, L.status_inactive(id), markup([[btn(L.btn_support, "support")], [btn(L.btn_home, "home")]]));
    if (s.lifetime) return tg.send(ctx.chatId, L.status_lifetime(id), back);
    if (s.premium_until && Date.parse(s.premium_until) > now()) {
      const days = Math.max(1, Math.ceil((Date.parse(s.premium_until) - now()) / 864e5));
      return tg.send(ctx.chatId, L.status_pro(id, fmtDate(s.premium_until, ctx.lang), days), back);
    }
    if (s.free_for_all) return tg.send(ctx.chatId, L.status_free_all(id), back);
    return tg.send(ctx.chatId, L.status_free(id), back);
  }

  async function showOrders(ctx) {
    const L = ctx.L;
    const list = await db.rpc("bot_user_orders", { p_tg: ctx.userId, p_limit: 5 });
    if (!Array.isArray(list) || !list.length) return show(ctx, `${L.orders_title}\n\n${L.orders_empty}`, [[btn(L.btn_buy, "buy")], [btn(L.btn_back, "home")]]);
    const lines = list.map((o) => {
      let line = `#${o.id} • ${planTextFromOrder(L, o)} • ${L.st[o.status] || esc(o.status)}`;
      if (o.status === "delivered" && o.key) line += `\n🔑 <code>${esc(o.key)}</code>`;
      if (o.status === "delivered" && o.delivery === "device") line += `\n📱 ${esc(o.public_id)} → ${fmtDate(o.premium_until, ctx.lang)}`;
      return line;
    });
    const open = list.find((o) => o.status === "awaiting_payment");
    const rows = open ? [[btn(L.btn_resume(open.id), `resume:${open.id}`)]] : [];
    rows.push([btn(L.btn_support, "support"), btn(L.btn_back, "home")]);
    return show(ctx, `${L.orders_title}\n\n${lines.join("\n\n")}`, rows);
  }

  // ---------- الدعم من داخل البوت ----------
  async function startSupport(ctx) {
    await setState(ctx, { step: "sup", at: now() });
    return tg.send(ctx.chatId, ctx.L.sup_ask, markup([[btn(ctx.L.btn_cancel, "home")]]));
  }

  async function supportMessage(ctx, msg) {
    const L = ctx.L, kind = kindOf(msg);
    if (!["text", "photo", "voice"].includes(kind)) return tg.send(ctx.chatId, L.sup_bad_type);
    const q = await db.rpc("bot_support_note", { p_tg: ctx.userId });
    await setState(ctx, {});
    if (!q || !q.ok) return tg.send(ctx.chatId, L.sup_limited, markup([[urlBtn(L.btn_sup_direct, shop.links.support)], [btn(L.btn_home, "home")]]));
    let last = "";
    try {
      const list = await db.rpc("bot_user_orders", { p_tg: ctx.userId, p_limit: 1 });
      if (Array.isArray(list) && list[0]) last = `#${list[0].id} (${list[0].status})`;
    } catch (_) {
      last = "";
    }
    const who = { tg_id: ctx.userId, first_name: ctx.firstName, username: ctx.username };
    let delivered = 0;
    for (const id of await adminIds()) {
      const c = await tg.copy(id, ctx.chatId, msg.message_id);
      if (!c || !c.ok) continue;
      delivered++;
      await tg.send(id, A.sup_card(userLabel(who), last), {
        reply_parameters: { message_id: c.result.message_id, allow_sending_without_reply: true },
        ...markup([[btn(A.reply, `a:rp:${ctx.userId}`), btn(A.profile, `a:u:${ctx.userId}`)], [btn(A.ban, `a:ban:${ctx.userId}`)]])
      });
    }
    if (!delivered) return tg.send(ctx.chatId, L.sup_failed, markup([[urlBtn(L.btn_sup_direct, shop.links.support)]]));
    return tg.send(ctx.chatId, L.sup_sent, markup([[btn(L.btn_sup_more, "sup"), btn(L.btn_home, "home")]]));
  }

  // ---------- أدوات المدير ----------
  async function adminMenu(ctx) {
    await setState(ctx, {});
    return show(ctx, A.title(ctx.salesPaused), [
      [btn(A.stats, "a:st"), btn(A.pending, "a:pd")],
      [btn(A.recent, "a:rc"), btn(A.find, "a:fd")],
      [btn(A.key, "a:k"), btn(A.device, "a:dv")],
      [btn(A.message, "a:ms"), btn(A.broadcast, "a:bc")],
      [btn(A.chpost, "a:cp")],
      [btn(A.settings, "s:m")],
      [ctx.salesPaused ? btn(A.resume, "a:rs") : btn(A.pause, "a:ps")],
      [btn(ctx.L.btn_home, "home")]
    ]);
  }

  async function adminUser(ctx, tgId) {
    const u = await db.rpc("bot_admin_user", { p_admin: ctx.userId, p_tg: Number(tgId) });
    if (!u || !u.found) return tg.send(ctx.chatId, A.find_none, adminBack());
    const L = tr("ar");
    const recent = (u.recent || []).map((o) => A.user_recent_line(o, planTextFromOrder(L, o)));
    const text = A.user_card(u, fmtAr) + (recent.length ? `\n\n${recent.join("\n")}` : "");
    const rows = [[btn(A.msg_user, `a:rp:${u.tg_id}`)]];
    if (!u.is_admin) rows.push([u.is_banned ? btn(A.unban, `a:ub:${u.tg_id}`) : btn(A.ban, `a:ban:${u.tg_id}`)]);
    rows.push([btn(A.back, "admin")]);
    return tg.send(ctx.chatId, text, markup(rows));
  }

  async function adminFind(ctx, query, purpose) {
    const r = await db.rpc("bot_admin_find", { p_admin: ctx.userId, p_query: String(query || "").slice(0, 80) });
    await setState(ctx, {});
    if (!r || !r.found) return tg.send(ctx.chatId, A.find_none, markup([[btn(A.find, purpose === "msg" ? "a:ms" : "a:fd")], [btn(A.back, "admin")]]));
    if (r.kind === "order") {
      if (purpose === "msg") return startReply(ctx, r.order.tg_id);
      return sendOrderCard(ctx.chatId, r.order);
    }
    if (purpose === "msg") return startReply(ctx, r.tg_id);
    return adminUser(ctx, r.tg_id);
  }

  async function startReply(ctx, tgId) {
    const u = await db.rpc("bot_admin_user", { p_admin: ctx.userId, p_tg: Number(tgId) });
    if (!u || !u.found) return tg.send(ctx.chatId, A.find_none, adminBack());
    await setState(ctx, { step: "a_rp", to: u.tg_id, lang: u.lang || "ar", at: now() });
    return tg.send(ctx.chatId, A.rp_ask(u), markup([[btn(A.cancel, "admin")]]));
  }

  async function adminSendReply(ctx, msg, st) {
    const kind = kindOf(msg);
    if (kind === "other") return tg.send(ctx.chatId, A.rp_bad_type);
    await setState(ctx, {});
    const L = tr(st.lang);
    const head = await tg.send(st.to, L.from_admin);
    let r = head;
    if (head && head.ok) r = await tg.copy(st.to, ctx.chatId, msg.message_id, markup([[btn(L.btn_reply_admin, "sup")]]));
    if (!r || !r.ok) {
      if (r && r.error_code === 403) await db.rpc("bot_mark_blocked", { p_tg: st.to }).catch(() => {});
      return tg.send(ctx.chatId, A.rp_failed(st.to), markup([[btn(A.profile, `a:u:${st.to}`)], [btn(A.back, "admin")]]));
    }
    return tg.send(ctx.chatId, A.rp_sent(st.to), markup([[btn(A.msg_user, `a:rp:${st.to}`), btn(A.profile, `a:u:${st.to}`)], [btn(A.back, "admin")]]));
  }

  async function adminDevice(ctx, raw) {
    const d = await db.rpc("bot_admin_device", { p_admin: ctx.userId, p_public_id: String(raw || "").replace(/\D/g, "") });
    await setState(ctx, {});
    if (!d || !d.found) return tg.send(ctx.chatId, A.device_not_found, markup([[btn(A.device, "a:dv")], [btn(A.back, "admin")]]));
    return tg.send(ctx.chatId, A.device_info(d, fmtAr), markup([
      [7, 30, 90].map((n) => btn(A.extend(n), `a:x:${d.public_id}:${n}`)),
      [180, 365].map((n) => btn(A.extend(n), `a:x:${d.public_id}:${n}`)),
      [btn(A.back, "admin")]
    ]));
  }

  async function adminRecent(ctx) {
    const list = await db.rpc("bot_admin_recent", { p_admin: ctx.userId, p_limit: 10 });
    if (!Array.isArray(list) || !list.length) return show(ctx, A.no_recent, [[btn(A.back, "admin")]]);
    const L = tr("ar");
    const lines = list.map((o) => A.recent_line(o, planTextFromOrder(L, o), methodName(o.method), fmtAr(o.decided_at)));
    return show(ctx, `${A.recent_title}\n\n${lines.join("\n\n")}`, [[btn(A.recent, "a:rc")], [btn(A.back, "admin")]]);
  }

  async function broadcast(ctx, text, after) {
    const started = now();
    let ok = 0, failed = 0, cursor = Number(after) || 0, more = false;
    outer: while (true) {
      const ids = await db.rpc("bot_broadcast_batch", { p_admin: ctx.userId, p_after: cursor, p_limit: 100 });
      if (!Array.isArray(ids) || !ids.length) break;
      for (const id of ids) {
        if (now() - started > 45000) { more = true; break outer; }
        const r = await tg.sendPlain(id, text);
        if (r && r.ok) ok++;
        else {
          failed++;
          if (r && r.error_code === 403) await db.rpc("bot_mark_blocked", { p_tg: id }).catch(() => {});
          if (r && r.error_code === 429) await sleep(1000 * Math.min(Number(r.parameters && r.parameters.retry_after) || 1, 5));
        }
        cursor = id;
        await sleep(40);
      }
      if (ids.length < 100) break;
    }
    await setState(ctx, more ? { step: "bc_more", bc: text, after: cursor } : {});
    const rows = more ? [[btn(A.bc_continue, "a:bcc")], [btn(A.back, "admin")]] : [[btn(A.back, "admin")]];
    return tg.send(ctx.chatId, A.bc_done(ok, failed, more), markup(rows));
  }

  // ---------- منشورات القناة (للمدير فقط) ----------
  // المدير يرسل المنشور للبوت ← معاينة بنفس الأزرار ← «نشر الآن» ينسخه للقناة بالأزرار.
  // النسخ (copyMessage) يحفظ التنسيق والصور كما هي، والحجز في قاعدة البيانات يمنع النشر مرتين.
  let botUser = null;
  async function botUsername() {
    if (botUser) return botUser;
    const r = await tg.call("getMe", {});
    const u = r && r.ok && r.result && r.result.username;
    if (BOT_USER_RE.test(String(u || ""))) botUser = u;
    return botUser;
  }
  const channelHandle = () => {
    const m = String((shop.links && shop.links.channel) || "").match(CHANNEL_URL_RE);
    return m ? "@" + m[1] : null;
  };
  const cpSel = (st) => CP_BUTTONS.filter((id) => Array.isArray(st.sel) && st.sel.includes(id));
  const cpLang = (st) => (CP_LANGS.includes(st.lang) ? st.lang : "ar");

  function channelKeyboard(user, sel, lang) {
    const label = (id) => {
      const b = A.cp_btn[id];
      return lang === "en" ? b.en : lang === "both" ? `${b.ar} | ${b.en.replace(/^\S+\s/, "")}` : b.ar;
    };
    const link = (id) => urlBtn(label(id), `https://t.me/${user}?start=${id}`);
    const rows = sel.includes("buy") ? [[link("buy")]] : [];
    const rest = sel.filter((id) => id !== "buy").map(link);
    for (let i = 0; i < rest.length; i += 2) rows.push(rest.slice(i, i + 2));
    return { inline_keyboard: rows };
  }
  const channelExtra = (user, st) => {
    const kb = channelKeyboard(user, cpSel(st), cpLang(st));
    return kb.inline_keyboard.length ? { reply_markup: kb } : {};
  };

  function channelPanelRows(st) {
    const sel = cpSel(st);
    const tog = CP_BUTTONS.map((id) => btn(`${sel.includes(id) ? "✅" : "⬜"} ${A.cp_btn[id].ar}`, `a:cpt:${id}`));
    return [
      tog.slice(0, 2), tog.slice(2, 4),
      [btn(A.cp_lang_btn(cpLang(st)), "a:cpl"), btn(st.silent ? A.cp_silent_on : A.cp_silent_off, "a:cpn")],
      [btn(A.cp_publish, "a:cps")],
      [btn(A.cancel, "admin")]
    ];
  }

  async function channelStart(ctx) {
    const ch = channelHandle();
    if (!ch) return tg.send(ctx.chatId, A.cp_no_channel, adminBack());
    await setState(ctx, { step: "a_cp", at: now() });
    return tg.send(ctx.chatId, A.cp_ask(ch), markup([[btn(A.cancel, "admin")]]));
  }

  async function channelDraft(ctx, msg) {
    if (msg.media_group_id) return tg.send(ctx.chatId, A.cp_album);
    if (!["text", "photo", "video", "animation", "document"].some((k) => msg[k])) return tg.send(ctx.chatId, A.cp_bad_type);
    const ch = channelHandle();
    if (!ch) return tg.send(ctx.chatId, A.cp_no_channel, adminBack());
    const user = await botUsername();
    if (!user) return tg.send(ctx.chatId, A.cp_failed("getMe"), adminBack());
    const prev = ctx.state && ctx.state.step === "a_cp_ok" ? ctx.state : {};
    const st = { step: "a_cp_ok", src: msg.message_id, sel: prev.sel ? cpSel(prev) : ["buy", "prices"], lang: cpLang(prev), silent: prev.silent === true, at: now() };
    const pv = await tg.copy(ctx.chatId, ctx.chatId, msg.message_id, channelExtra(user, st));
    if (!pv || !pv.ok || !pv.result) return tg.send(ctx.chatId, A.cp_failed(pv && pv.description), adminBack());
    st.pv = pv.result.message_id;
    await setState(ctx, st);
    return tg.send(ctx.chatId, A.cp_panel(ch, st), markup(channelPanelRows(st)));
  }

  async function channelToggle(ctx, st, change, buttonsChanged) {
    if (st.step !== "a_cp_ok" || !st.src || !freshInput(st)) return tg.send(ctx.chatId, A.expired, adminBack());
    const next = { ...st, ...change(st), at: now() };
    next.sel = cpSel(next);
    await setState(ctx, next);
    if (buttonsChanged && st.pv) {
      const user = await botUsername();
      if (user) await tg.call("editMessageReplyMarkup", { chat_id: ctx.chatId, message_id: st.pv, reply_markup: channelKeyboard(user, next.sel, cpLang(next)) });
    }
    return show(ctx, A.cp_panel(channelHandle() || "", next), channelPanelRows(next));
  }

  async function channelPublish(ctx, st) {
    if (st.step !== "a_cp_ok" || !st.src || !freshInput(st)) return tg.send(ctx.chatId, A.expired, adminBack());
    const ch = channelHandle();
    if (!ch) return tg.send(ctx.chatId, A.cp_no_channel, adminBack());
    const user = await botUsername();
    if (!user) return show(ctx, A.cp_failed("getMe"), [[btn(A.cp_retry, "a:cps")], [btn(A.cancel, "admin")]]);
    const sel = cpSel(st);
    const id = await db.rpc("bot_channel_claim", { p_admin: ctx.userId, p_src_msg: st.src, p_channel: ch, p_buttons: sel });
    if (!id) return show(ctx, A.cp_already, [[btn(A.cp_new, "a:cp")], [btn(A.back, "admin")]]);
    const r = await tg.copy(ch, ctx.chatId, st.src, { ...channelExtra(user, st), ...(st.silent ? { disable_notification: true } : {}) });
    const posted = Boolean(r && r.ok && r.result && r.result.message_id);
    try {
      await db.rpc("bot_channel_result", {
        p_admin: ctx.userId, p_id: id, p_ok: posted,
        p_channel_msg: posted ? r.result.message_id : null,
        p_error: posted ? null : String((r && r.description) || "unknown").slice(0, 300)
      });
    } catch (e) {
      log.error("channel result", e && e.message);
    }
    if (!posted) return show(ctx, A.cp_failed(r && r.description), [[btn(A.cp_retry, "a:cps")], [btn(A.cancel, "admin")]]);
    await setState(ctx, {});
    return show(ctx, A.cp_done(ch), [[urlBtn(A.cp_open, `https://t.me/${ch.slice(1)}/${r.result.message_id}`)], [btn(A.cp_new, "a:cp")], [btn(A.back, "admin")]]);
  }

  async function adminDecision(ctx, cb, action, orderId) {
    if (action === "ok") {
      let o;
      try {
        o = await db.rpc("bot_fulfill", { p_order_id: orderId, p_actor: `admin:${ctx.userId}` });
      } catch (e) {
        if (e instanceof DbError && (e.is("order closed") || e.is("not found"))) {
          const cur = await db.rpc("bot_get_order", { p_tg: ctx.userId, p_order_id: orderId });
          return ack(ctx, cur ? A.already(cur) : "-", true);
        }
        if (e instanceof DbError && e.is("device not found")) return ack(ctx, A.device_not_found, true);
        throw e;
      }
      if (o.already) return ack(ctx, A.already(o), true);
      const sent = await deliverToCustomer(o);
      await ack(ctx, "✅");
      const text = `${orderCardText(o)}\n\n${A.done_approved(o, ctx.firstName)}${sent && sent.ok ? "" : `\n${A.notify_failed}`}`;
      return editCard(ctx, text, orderCardRows(o));
    }
    const o = await db.rpc("bot_reject", { p_order_id: orderId, p_admin: ctx.userId });
    if (!o.changed) return ack(ctx, A.already(o), true);
    const L = tr(o.lang);
    await tg.send(o.tg_id, L.rejected(o.id), markup([[btn(L.btn_support, "support")]]));
    await ack(ctx, "❌");
    return editCard(ctx, `${orderCardText(o)}\n\n${A.done_rejected(o.id)}`, orderCardRows(o));
  }

  async function onAdminCallback(ctx, cb, data) {
    const st = ctx.state || {};
    let m;
    // أي زر في لوحة المدير يلغي وضع الإدخال الجاري، حتى لا تذهب رسالة لاحقة لمكان غير مقصود
    const keep = (data === "a:bcs" && st.step === "a_bc_ok") || (data === "s:ok" && st.step === "s_confirm") ||
      (/^s:dv:[01]$/.test(data) && st.step === "s_dadd") || (/^a:cp[tlns](:|$)/.test(data) && st.step === "a_cp_ok");
    if (st.step && /^(a|s)_/.test(st.step) && !keep) {
      await setState(ctx, {});
      ctx.state = {};
    }
    // القرارات تجيب على الضغطة بنفسها (تنبيه منبثق عند الحاجة)
    if ((m = data.match(/^a:(ok|no):(\d{1,12})$/))) return adminDecision(ctx, cb, m[1], Number(m[2]));
    await ack(ctx);
    if (data.startsWith("s:")) return onSettingsCallback(ctx, data, keep ? st : {});

    if (data === "admin") return adminMenu(ctx);
    if (data === "a:st") {
      const s = await db.rpc("bot_admin_stats", { p_admin: ctx.userId });
      return show(ctx, A.stats_text(s), [[btn(A.stats, "a:st")], [btn(A.back, "admin")]]);
    }
    if (data === "a:pd") {
      const list = await db.rpc("bot_admin_pending", { p_admin: ctx.userId, p_limit: 5 });
      if (!Array.isArray(list) || !list.length) return show(ctx, A.no_pending, [[btn(A.back, "admin")]]);
      for (const o of list) await sendOrderCard(ctx.chatId, o);
      return null;
    }
    if (data === "a:rc") return adminRecent(ctx);
    if (data === "a:fd") {
      await setState(ctx, { step: "a_find", at: now() });
      return tg.send(ctx.chatId, A.find_ask, markup([[btn(A.cancel, "admin")]]));
    }
    if (data === "a:ms") {
      await setState(ctx, { step: "a_msg", at: now() });
      return tg.send(ctx.chatId, A.msg_ask_who, markup([[btn(A.cancel, "admin")]]));
    }
    if ((m = data.match(/^a:u:(\d{1,15})$/))) return adminUser(ctx, m[1]);
    if ((m = data.match(/^a:rf:(\d{1,12})$/))) return adminRefund(ctx, Number(m[1]));
    if ((m = data.match(/^a:rp:(\d{1,15})$/))) return startReply(ctx, m[1]);
    if (data === "a:k") {
      return show(ctx, A.key_title, [
        [7, 10, 33].map((n) => btn(String(n), `a:k:${n}`)),
        [93, 187, 375].map((n) => btn(String(n), `a:k:${n}`)),
        [btn("✍️ عدد آخر", "a:kc")], [btn(A.back, "admin")]
      ]);
    }
    if ((m = data.match(/^a:k:(\d{1,4})$/))) {
      const n = Number(m[1]);
      if (n < 1 || n > 3650) return null;
      const k = await db.rpc("bot_admin_generate_key", { p_admin: ctx.userId, p_days: n });
      return tg.send(ctx.chatId, A.key_made(k, n), markup([[btn(A.key, "a:k")], [btn(A.back, "admin")]]));
    }
    if (data === "a:kc") {
      await setState(ctx, { step: "a_keyd", at: now() });
      return tg.send(ctx.chatId, A.key_custom, markup([[btn(A.cancel, "admin")]]));
    }
    if (data === "a:dv") {
      await setState(ctx, { step: "a_dev", at: now() });
      return tg.send(ctx.chatId, A.device_ask, markup([[btn(A.cancel, "admin")]]));
    }
    if ((m = data.match(/^a:x:(\d{6}):(\d{1,4})$/))) {
      try {
        const r = await db.rpc("bot_admin_extend", { p_admin: ctx.userId, p_public_id: m[1], p_days: Number(m[2]) });
        return tg.send(ctx.chatId, A.extended(m[1], fmtAr(r.premium_until)), adminBack());
      } catch (e) {
        if (e instanceof DbError && e.is("device not found")) return tg.send(ctx.chatId, A.device_not_found, adminBack());
        if (e instanceof DbError && e.is("days must be")) return null;
        throw e;
      }
    }
    if (data === "a:cp") return channelStart(ctx);
    if ((m = data.match(/^a:cpt:(buy|prices|download|support)$/))) {
      const id = m[1];
      return channelToggle(ctx, st, (s) => ({ sel: cpSel(s).includes(id) ? cpSel(s).filter((x) => x !== id) : [...cpSel(s), id] }), true);
    }
    if (data === "a:cpl") return channelToggle(ctx, st, (s) => ({ lang: CP_LANGS[(CP_LANGS.indexOf(cpLang(s)) + 1) % CP_LANGS.length] }), true);
    if (data === "a:cpn") return channelToggle(ctx, st, (s) => ({ silent: s.silent !== true }), false);
    if (data === "a:cps") return channelPublish(ctx, st);
    if (data === "a:bc") {
      await setState(ctx, { step: "a_bc", at: now() });
      return tg.send(ctx.chatId, A.bc_ask, markup([[btn(A.cancel, "admin")]]));
    }
    if (data === "a:bcs") {
      if (st.step === "a_bc_ok" && st.bc && freshInput(st)) return broadcast(ctx, st.bc, 0);
      return tg.send(ctx.chatId, A.expired, adminBack());
    }
    if (data === "a:bcc" && st.step === "bc_more" && st.bc) return broadcast(ctx, st.bc, st.after);
    if ((m = data.match(/^a:(ban|ub):(\d{1,15})$/))) {
      try {
        await db.rpc("bot_admin_set_ban", { p_admin: ctx.userId, p_tg: Number(m[2]), p_banned: m[1] === "ban" });
      } catch (e) {
        if (e instanceof DbError && e.is("cannot ban")) return tg.send(ctx.chatId, A.cannot_ban);
        throw e;
      }
      return tg.send(ctx.chatId, m[1] === "ban" ? A.banned(m[2]) : A.unbanned(m[2]),
        markup([[m[1] === "ban" ? btn(A.unban, `a:ub:${m[2]}`) : btn(A.ban, `a:ban:${m[2]}`), btn(A.profile, `a:u:${m[2]}`)]]));
    }
    if (data === "a:ps" || data === "a:rs") {
      const paused = data === "a:ps";
      await db.rpc("bot_admin_set_setting", { p_admin: ctx.userId, p_key: "sales_paused", p_value: paused });
      ctx.salesPaused = paused;
      await tg.send(ctx.chatId, paused ? A.paused_now : A.resumed_now);
      ctx.cbMsg = null;
      return adminMenu(ctx);
    }
    return null;
  }

  // ---------- ⚙️ الإعدادات: الأسعار والخصومات ووسائل الدفع والروابط والنصوص (المدير فقط) ----------
  // كل تعديل: إدخال ← فحص ← معاينة «قبل/بعد» ← تأكيد ← حفظ في قاعدة البيانات (تفحصه مرة أخرى وتسجّله).
  const AR = () => tr("ar");
  const planLabel = (id) => AR().plan_label[id] || id;
  const KEY_NAMES = { plans: "الباقات", custom: "المدة المخصصة", discounts: "أكواد الخصم", methods: "وسائل الدفع", links: "روابط التواصل", texts: "النصوص" };

  // وصف كل حقل قابل للتعديل: نوعه وحدوده وكيف يُقرأ من الإدخال
  function fieldOf(target) {
    let m;
    if ((m = target.match(/^p\.(day|week|month|m3|m6|year)\.(usd|days|bonus)$/))) {
      const p = shop.raw.plans.find((x) => x.id === m[1]);
      if (!p) return null;
      const kind = m[2] === "usd" ? "money" : m[2] === "days" ? "days" : "bonus";
      return { k: "plans", id: m[1], f: m[2], kind, cur: p[m[2]], label: `${planLabel(m[1])} — ${A.cfg_field[m[2]]}` };
    }
    if ((m = target.match(/^c\.(perMonthUsd|bonus|min|max)$/))) {
      const kind = m[1] === "perMonthUsd" ? "money" : m[1] === "bonus" ? "bonus" : "months";
      return { k: "custom", f: m[1], kind, cur: shop.raw.custom[m[1]], label: `${A.cfg_custom} — ${A.cfg_field[m[1]]}` };
    }
    if ((m = target.match(/^m\.(binance|paypal|redotpay|vodafone)\.(payTo|payLink|payName)$/))) {
      const me = shop.raw.methods.find((x) => x.id === m[1]);
      if (!me) return null;
      const kind = m[2] === "payTo" ? "account" : m[2] === "payLink" ? "link" : "name";
      return { k: "methods", id: m[1], f: m[2], kind, cur: me[m[2]], label: `${methodName(m[1])} — ${A.cfg_field[m[2]]}`, sensitive: m[2] !== "payName" };
    }
    if (target === "m.stars.rate") {
      const me = shop.raw.methods.find((x) => x.id === "stars");
      if (!me) return null;
      return { k: "methods", id: "stars", f: "rate", kind: "stars_rate", cur: me.rate, label: `${methodName("stars")} — ${A.cfg_field.rate}` };
    }
    if ((m = target.match(/^l\.(telegramUser|channel)$/))) {
      return { k: "links", f: m[1], kind: m[1] === "telegramUser" ? "tguser" : "tgchannel", cur: shop.raw.links[m[1]], label: A.cfg_field[m[1]], sensitive: true };
    }
    if ((m = target.match(/^x\.([a-z_]{3,20})\.(ar|en)$/)) && TEXT_KEYS.includes(m[1])) {
      const t = shop.raw.texts[m[1]] || {};
      return { k: "texts", key: m[1], lang: m[2], kind: "text", cur: t[m[2]] || "", label: `${A.cfg_text_names[m[1]]} — ${m[2] === "ar" ? "العربية" : "English"}` };
    }
    return null;
  }

  // يقرأ القيمة الجديدة حسب نوع الحقل. يعيد { v } أو { err }
  function parseField(f, raw) {
    const s = String(raw || "").trim();
    const num = normDigits(s).replace(/[$\s]/g, "").replace(/[٫,]/g, ".");
    switch (f.kind) {
      case "money": {
        const n = Number(num);
        if (!/^\d{1,4}(\.\d{1,2})?$/.test(num) || !(n > 0) || n > 1000) return { err: A.cfg_bad.money };
        return { v: n };
      }
      case "days": { const n = Number(num); return /^\d{1,4}$/.test(num) && n >= 1 && n <= 3650 ? { v: n } : { err: A.cfg_bad.days }; }
      case "bonus": { const n = Number(num); return /^\d{1,3}$/.test(num) && n >= 0 && n <= 365 ? { v: n } : { err: A.cfg_bad.bonus }; }
      case "months": { const n = Number(num); return /^\d{1,2}$/.test(num) && n >= 1 && n <= 24 ? { v: n } : { err: A.cfg_bad.months }; }
      case "stars_rate": { const n = Number(num.replace(/⭐/g, "")); return /^\d{2,4}$/.test(num.replace(/⭐/g, "")) && n >= 10 && n <= 1000 ? { v: n } : { err: A.cfg_bad.stars_rate }; }
      case "account":
        return s.length >= 3 && s.length <= 120 && !/[<>\x00-\x1f\x7f]/.test(s) ? { v: s } : { err: A.cfg_bad.account };
      case "name":
        if (s === "-") return { v: "" };
        return s.length <= 60 && !/[<>\x00-\x1f\x7f]/.test(s) ? { v: s } : { err: A.cfg_bad.name };
      case "link":
        if (s === "-") return { v: "" };
        return /^https:\/\/[^\s"'<>]{4,}$/.test(s) && s.length <= 300 ? { v: s } : { err: A.cfg_bad.link };
      case "tguser": {
        const u = s.replace(/^https?:\/\/t\.me\//i, "").replace(/^@/, "");
        return /^[A-Za-z][A-Za-z0-9_]{4,31}$/.test(u) ? { v: u } : { err: A.cfg_bad.tguser };
      }
      case "tgchannel": {
        const c = /^@[A-Za-z0-9_]{3,64}$/.test(s) ? "https://t.me/" + s.slice(1) : s.replace(/^http:\/\//i, "https://");
        return /^https:\/\/t\.me\/[A-Za-z0-9_+/]{3,64}$/.test(c) ? { v: c } : { err: A.cfg_bad.tgchannel };
      }
      case "text": {
        if (s === "-") return { v: "" };
        if (s.length > 1500) return { err: A.cfg_bad.text_long };
        if (/[<>]/.test(s) || /[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(s)) return { err: A.cfg_bad.text_chars };
        return { v: s };
      }
    }
    return { err: A.cfg_bad.generic };
  }

  // يطبّق تغييراً واحداً على نسخة من الإعدادات الحالية ويعيد [المفتاح، القيمة الجديدة]
  function buildChange(op, raw) {
    const c = structuredClone(raw);
    switch (op.t) {
      case "plans": {
        const p = c.plans.find((x) => x.id === op.id);
        if (!p) return null;
        p[op.f] = op.v;
        return ["plans", c.plans];
      }
      case "custom": c.custom[op.f] = op.v; return ["custom", c.custom];
      case "dadd": c.discounts[op.code] = { pct: op.v, site: op.site === true }; return ["discounts", c.discounts];
      case "ddel":
        if (!c.discounts[op.code]) return null;
        delete c.discounts[op.code];
        return ["discounts", c.discounts];
      case "dsite":
        if (!c.discounts[op.code]) return null;
        c.discounts[op.code].site = op.v;
        return ["discounts", c.discounts];
      case "methods": {
        const me = c.methods.find((x) => x.id === op.id);
        if (!me) return null;
        me[op.f] = op.v;
        return ["methods", c.methods];
      }
      case "links": c.links[op.f] = op.v; return ["links", c.links];
      case "texts": {
        const t = { ...(c.texts[op.key] || {}) };
        if (op.v) t[op.lang] = op.v;
        else delete t[op.lang];
        if (Object.keys(t).length) c.texts[op.key] = t;
        else delete c.texts[op.key];
        return ["texts", c.texts];
      }
      case "treset": delete c.texts[op.key]; return ["texts", c.texts];
    }
    return null;
  }

  const fmtVal = (f, v) => {
    if (f.kind === "money") return `${v}$`;
    if (f.kind === "days" || f.kind === "bonus") return `${v} يوم`;
    if (f.kind === "months") return `${v} شهر`;
    if (f.kind === "stars_rate") return `1$ = ${v} ⭐`;
    if (f.kind === "text") return v ? esc(v) : "<i>(النص الافتراضي)</i>";
    return v ? `<code>${esc(v)}</code>` : "<i>(فارغ)</i>";
  };

  async function settingsMenu(ctx) {
    await loadShop(true);
    await setState(ctx, {});
    return show(ctx, A.cfg_title, [
      [btn(A.cfg_plans, "s:pl"), btn(A.cfg_custom, "s:cu")],
      [btn(A.cfg_disc, "s:dc"), btn(A.cfg_methods, "s:me")],
      [btn(A.cfg_links, "s:ln"), btn(A.cfg_texts, "s:tx")],
      [btn(A.cfg_games, "s:gm")],
      [btn(A.cfg_history, "s:hi")],
      [btn(A.back, "admin")]
    ]);
  }

  // ---------- الألعاب المدعومة (زر اللعبة في التطبيق) ----------
  async function loadGame(id) {
    const list = await db.rpc("get_supported_games", {});
    return (Array.isArray(list) ? list : []).find((g) => g && g.id === id) || null;
  }

  async function settingsGames(ctx, prefix) {
    const g = await loadGame("8bp");
    if (!g) return show(ctx, ctx.L.error, [[btn(A.cfg_back, "s:m")]]);
    await setState(ctx, {});
    return show(ctx, (prefix ? prefix + "\n\n" : "") + A.cfg_games_title(g), [
      [btn(A.cfg_games_edit, "s:gv")],
      [btn(g.enabled ? A.cfg_games_off : A.cfg_games_on, "s:gt")],
      [btn(A.cfg_back, "s:m")]
    ]);
  }

  async function onGameVersions(ctx, text) {
    const parts = String(text || "").split(/[\s,،]+/).map((x) => x.trim()).filter(Boolean);
    const bad = parts.find((v) => !GAME_VERSION_RE.test(v) || /\*./.test(v));
    if (!parts.length || parts.length > 20 || bad) return tg.send(ctx.chatId, A.cfg_games_bad(bad || ""));
    try {
      await db.rpc("bot_admin_game_save", { p_admin: ctx.userId, p_game: "8bp", p_versions: parts, p_enabled: null });
    } catch (e) {
      if (e instanceof DbError && e.is("bad version")) return tg.send(ctx.chatId, A.cfg_games_bad(""));
      throw e;
    }
    ctx.cbMsg = null;
    return settingsGames(ctx, A.cfg_games_saved);
  }

  async function settingsPlans(ctx) {
    const lines = shop.raw.plans.map((p) => A.cfg_plan_line(planLabel(p.id), p));
    const btns = shop.raw.plans.map((p) => btn(planLabel(p.id), `s:p:${p.id}`));
    const rows = [];
    for (let i = 0; i < btns.length; i += 3) rows.push(btns.slice(i, i + 3));
    rows.push([btn(A.cfg_back, "s:m")]);
    return show(ctx, `${A.cfg_plans_title}\n\n${lines.join("\n")}`, rows);
  }

  async function settingsPlan(ctx, id) {
    const p = shop.raw.plans.find((x) => x.id === id);
    if (!p) return settingsPlans(ctx);
    return show(ctx, A.cfg_plan_detail(planLabel(id), p), [
      [btn(A.cfg_edit_price, `s:e:p.${id}.usd`)],
      [btn(A.cfg_edit_days, `s:e:p.${id}.days`), btn(A.cfg_edit_bonus, `s:e:p.${id}.bonus`)],
      [btn(p.hidden ? A.cfg_show : A.cfg_hide, `s:t:p.${id}`)],
      [btn(A.cfg_back, "s:pl")]
    ]);
  }

  async function settingsCustom(ctx) {
    const c = shop.raw.custom;
    return show(ctx, A.cfg_custom_detail(c), [
      [btn(A.cfg_edit_price, "s:e:c.perMonthUsd"), btn(A.cfg_edit_bonus, "s:e:c.bonus")],
      [btn(A.cfg_edit_min, "s:e:c.min"), btn(A.cfg_edit_max, "s:e:c.max")],
      [btn(c.hidden ? A.cfg_show : A.cfg_hide, "s:t:c")],
      [btn(A.cfg_back, "s:m")]
    ]);
  }

  async function settingsDiscounts(ctx) {
    const codes = Object.entries(shop.raw.discounts);
    const text = `${A.cfg_disc_title}\n\n${codes.length ? codes.map(([k, d]) => A.cfg_disc_line(k, d)).join("\n") : A.cfg_disc_none}`;
    const rows = codes.slice(0, 20).map(([k, d]) => [btn(`🗑 ${k}`, `s:dd:${k}`), btn(d.site ? A.cfg_disc_site_off : A.cfg_disc_site_on, `s:ds:${k}`)]);
    rows.push([btn(A.cfg_disc_add, "s:da")], [btn(A.cfg_back, "s:m")]);
    return show(ctx, text, rows);
  }

  async function settingsMethods(ctx) {
    const lines = shop.raw.methods.map((m) => A.cfg_method_line(methodName(m.id), m));
    return show(ctx, `${A.cfg_methods_title}\n\n${lines.join("\n\n")}`, [
      ...shop.raw.methods.map((m) => [btn(methodName(m.id), `s:mm:${m.id}`)]),
      [btn(A.cfg_back, "s:m")]
    ]);
  }

  async function settingsMethod(ctx, id) {
    const m = shop.raw.methods.find((x) => x.id === id);
    if (!m) return settingsMethods(ctx);
    if (id === "stars") {
      return show(ctx, A.cfg_stars_detail(methodName(id), m), [
        [btn(A.cfg_edit_rate, "s:e:m.stars.rate")],
        [btn(m.enabled ? A.cfg_disable : A.cfg_enable, "s:t:m.stars")],
        [btn(A.cfg_back, "s:me")]
      ]);
    }
    return show(ctx, A.cfg_method_detail(methodName(id), m, METHOD_META[id]), [
      [btn(A.cfg_edit_account, `s:e:m.${id}.payTo`)],
      [btn(A.cfg_edit_link, `s:e:m.${id}.payLink`), btn(A.cfg_edit_name, `s:e:m.${id}.payName`)],
      [btn(m.enabled ? A.cfg_disable : A.cfg_enable, `s:t:m.${id}`)],
      [btn(A.cfg_back, "s:me")]
    ]);
  }

  async function settingsLinks(ctx) {
    return show(ctx, A.cfg_links_detail(shop.raw.links), [
      [btn(A.cfg_edit_tguser, "s:e:l.telegramUser")],
      [btn(A.cfg_edit_channel, "s:e:l.channel")],
      [btn(A.cfg_back, "s:m")]
    ]);
  }

  async function settingsTexts(ctx) {
    const rows = TEXT_KEYS.map((k) => [btn(`${shop.raw.texts[k] ? "✏️ " : ""}${A.cfg_text_names[k]}`, `s:x:${k}`)]);
    rows.push([btn(A.cfg_back, "s:m")]);
    return show(ctx, A.cfg_texts_title, rows);
  }

  function defaultText(key, lang) {
    const L = tr(lang);
    if (key === "welcome") return L.welcome("{name}");
    if (key.startsWith("faq_")) return (L.faq[key.slice(4)] || [])[1] || "";
    return "";
  }

  async function settingsText(ctx, key) {
    if (!TEXT_KEYS.includes(key)) return settingsTexts(ctx);
    const own = shop.raw.texts[key] || {};
    const show1 = (lang) => (own[lang] ? renderCustom(own[lang], { name: "{name}" }) : defaultText(key, lang) || A.cfg_text_empty);
    const text = `${A.cfg_text_head(A.cfg_text_names[key], A.cfg_text_help[key])}\n\n🇸🇦 <b>العربية${own.ar ? " (معدّل)" : ""}:</b>\n${show1("ar")}\n\n🇬🇧 <b>English${own.en ? " (edited)" : ""}:</b>\n${show1("en")}`;
    const rows = [[btn(A.cfg_edit_ar, `s:e:x.${key}.ar`), btn(A.cfg_edit_en, `s:e:x.${key}.en`)]];
    if (own.ar || own.en) rows.push([btn(A.cfg_text_reset, `s:tr:${key}`)]);
    rows.push([btn(A.cfg_back, "s:tx")]);
    return tg.send(ctx.chatId, text.slice(0, 4000), markup(rows));
  }

  async function settingsHistory(ctx) {
    const list = await db.rpc("bot_admin_config_history", { p_admin: ctx.userId, p_limit: 10 });
    if (!Array.isArray(list) || !list.length) return show(ctx, A.cfg_history_none, [[btn(A.cfg_back, "s:m")]]);
    const lines = list.map((h) => A.cfg_history_line(h, KEY_NAMES[h.key] || h.key, fmtAr(h.changed_at)));
    const rows = list.filter((h) => h.can_undo).slice(0, 5).map((h) => [btn(A.cfg_undo_btn(h.id, KEY_NAMES[h.key] || h.key), `s:u:${h.id}`)]);
    rows.push([btn(A.cfg_back, "s:m")]);
    return show(ctx, `${A.cfg_history_title}\n\n${lines.join("\n")}`, rows);
  }

  // شاشة التأكيد: «قبل ← بعد» مع زر الحفظ
  async function askConfirm(ctx, op, beforeTxt, afterTxt, label, back) {
    await setState(ctx, { step: "s_confirm", op, back, at: now() });
    const warn = op.sensitive ? `\n\n${A.cfg_sensitive_warn}` : "";
    return tg.send(ctx.chatId, A.cfg_confirm(label, beforeTxt, afterTxt) + warn, markup([[btn(op.sensitive ? A.cfg_save_sensitive : A.cfg_save, "s:ok")], [btn(A.cancel, back || "s:m")]]));
  }

  const sectionFor = (op) =>
    op.t === "plans" ? `s:p:${op.id}` : op.t === "custom" ? "s:cu" : ["dadd", "ddel", "dsite"].includes(op.t) ? "s:dc" :
    op.t === "methods" ? `s:mm:${op.id}` : op.t === "links" ? "s:ln" : ["texts", "treset"].includes(op.t) ? `s:x:${op.key}` : "s:m";

  // بداية تعديل حقل
  async function startEdit(ctx, target) {
    await loadShop(true);
    const f = fieldOf(target);
    if (!f) return settingsMenu(ctx);
    await setState(ctx, { step: "s_val", target, at: now() });
    const hint = A.cfg_hint[f.kind] || "";
    return tg.send(ctx.chatId, A.cfg_ask(f.label, fmtVal(f, f.cur), hint), markup([[btn(A.cancel, "s:m")]]));
  }

  // استلام القيمة الجديدة من المدير
  async function onSettingValue(ctx, msg, st) {
    await loadShop(true);
    const f = fieldOf(st.target);
    if (!f) {
      await setState(ctx, {});
      return settingsMenu(ctx);
    }
    const input = typeof msg.text === "string" ? msg.text : "";
    if (!input.trim()) return tg.send(ctx.chatId, A.cfg_bad.generic);
    const r = parseField(f, input);
    if (r.err) return tg.send(ctx.chatId, r.err, markup([[btn(A.cancel, "s:m")]]));
    let op;
    if (f.k === "plans") op = { t: "plans", id: f.id, f: f.f, v: r.v };
    else if (f.k === "custom") op = { t: "custom", f: f.f, v: r.v };
    else if (f.k === "methods") op = { t: "methods", id: f.id, f: f.f, v: r.v, sensitive: f.sensitive };
    else if (f.k === "links") op = { t: "links", f: f.f, v: r.v, sensitive: true };
    else op = { t: "texts", key: f.key, lang: f.lang, v: r.v };
    const ch = buildChange(op, shop.raw);
    if (!ch || !validFor(ch[0], ch[1])) return tg.send(ctx.chatId, A.cfg_bad.rules, markup([[btn(A.cancel, "s:m")]]));
    if (f.k === "texts" && r.v) {
      // معاينة النص كما سيراه العميل تماماً
      const pv = await tg.send(ctx.chatId, `${A.cfg_preview}\n\n${renderCustom(r.v, { name: ctx.firstName })}`);
      if (!pv || !pv.ok) return tg.send(ctx.chatId, A.cfg_bad.text_chars);
    }
    return askConfirm(ctx, op, fmtVal(f, f.cur), fmtVal(f, r.v), f.label, sectionFor(op));
  }

  // الحفظ الفعلي (يُعاد بناء التغيير على أحدث نسخة من الإعدادات)
  async function saveOp(ctx, op) {
    await loadShop(true);
    let res;
    try {
      if (op.t === "undo") {
        res = await db.rpc("bot_admin_config_undo", { p_admin: ctx.userId, p_history_id: op.hid });
      } else {
        const ch = buildChange(op, shop.raw);
        if (!ch) return tg.send(ctx.chatId, A.cfg_bad.rules, markup([[btn(A.cfg_back, "s:m")]]));
        res = await db.rpc("bot_admin_set_config", { p_admin: ctx.userId, p_key: ch[0], p_value: ch[1] });
      }
    } catch (e) {
      if (e instanceof DbError && (e.is("invalid config") || e.is("nothing to undo") || e.is("history not found"))) {
        return tg.send(ctx.chatId, A.cfg_rejected(String(e.message).replace(/^invalid config:\s*/i, "")), markup([[btn(A.cfg_back, "s:m")]]));
      }
      throw e;
    }
    await setState(ctx, {});
    await loadShop(true);
    if (!res || !res.changed) return tg.send(ctx.chatId, A.cfg_nochange, markup([[btn(A.cfg_back, sectionFor(op))]]));
    await tg.send(ctx.chatId, A.cfg_saved, markup([[btn(A.cfg_back, sectionFor(op))], [btn(A.back, "admin")]]));
    // تغيير حساب دفع أو رابط تواصل: إشعار لكل المديرين (للحماية إن تم التغيير من حساب مخترق)
    const key = op.t === "undo" ? res.key : op.t;
    if (["methods", "links"].includes(key) || op.sensitive) {
      const val = typeof op.v === "boolean" ? (op.v ? A.cfg_enabled : A.cfg_disabled) : `<code>${esc(op.v || "-")}</code>`;
      const detail = op.t === "methods" || op.t === "links" ? `${op.id ? esc(methodName(op.id)) + " — " : ""}${A.cfg_field[op.f] || ""}: ${val}` : "";
      for (const id of await adminIds()) {
        await tg.send(id, A.cfg_alert(KEY_NAMES[key] || key, `${esc(ctx.firstName)} (<code>${ctx.userId}</code>)`, detail));
      }
    }
    return null;
  }

  async function onSettingsCallback(ctx, data, st) {
    let m;
    if (data === "s:m") return settingsMenu(ctx);
    await loadShop(true);
    if (data === "s:pl") return settingsPlans(ctx);
    if ((m = data.match(/^s:p:(day|week|month|m3|m6|year)$/))) return settingsPlan(ctx, m[1]);
    if (data === "s:cu") return settingsCustom(ctx);
    if (data === "s:dc") return settingsDiscounts(ctx);
    if (data === "s:me") return settingsMethods(ctx);
    if ((m = data.match(/^s:mm:(binance|stars|paypal|redotpay|vodafone)$/))) return settingsMethod(ctx, m[1]);
    if (data === "s:ln") return settingsLinks(ctx);
    if (data === "s:tx") return settingsTexts(ctx);
    if ((m = data.match(/^s:x:([a-z_]{3,20})$/))) return settingsText(ctx, m[1]);
    if (data === "s:hi") return settingsHistory(ctx);
    if (data === "s:gm") return settingsGames(ctx);
    if (data === "s:gv") {
      const g = await loadGame("8bp");
      await setState(ctx, { step: "s_gv", at: now() });
      return tg.send(ctx.chatId, A.cfg_games_ask(g ? g.versions : []), markup([[btn(A.cancel, "s:gm")]]));
    }
    if (data === "s:gt") {
      const g = await loadGame("8bp");
      if (!g) return settingsGames(ctx);
      await db.rpc("bot_admin_game_save", { p_admin: ctx.userId, p_game: "8bp", p_versions: null, p_enabled: !g.enabled });
      return settingsGames(ctx, A.cfg_games_saved);
    }
    if ((m = data.match(/^s:e:([A-Za-z0-9_.]{3,40})$/))) return startEdit(ctx, m[1]);

    // التبديلات (إظهار/إخفاء، تشغيل/إيقاف، ظهور الكود في الموقع)
    if ((m = data.match(/^s:t:p\.(day|week|month|m3|m6|year)$/))) {
      const p = shop.raw.plans.find((x) => x.id === m[1]);
      if (!p) return settingsPlans(ctx);
      return askConfirm(ctx, { t: "plans", id: m[1], f: "hidden", v: !p.hidden }, p.hidden ? A.cfg_hidden : A.cfg_visible, p.hidden ? A.cfg_visible : A.cfg_hidden, planLabel(m[1]), `s:p:${m[1]}`);
    }
    if (data === "s:t:c") {
      const c = shop.raw.custom;
      return askConfirm(ctx, { t: "custom", f: "hidden", v: !c.hidden }, c.hidden ? A.cfg_hidden : A.cfg_visible, c.hidden ? A.cfg_visible : A.cfg_hidden, A.cfg_custom, "s:cu");
    }
    if ((m = data.match(/^s:t:m\.(binance|stars|paypal|redotpay|vodafone)$/))) {
      const me = shop.raw.methods.find((x) => x.id === m[1]);
      if (!me) return settingsMethods(ctx);
      return askConfirm(ctx, { t: "methods", id: m[1], f: "enabled", v: !me.enabled }, me.enabled ? A.cfg_enabled : A.cfg_disabled, me.enabled ? A.cfg_disabled : A.cfg_enabled, methodName(m[1]), `s:mm:${m[1]}`);
    }
    if ((m = data.match(/^s:ds:([A-Z0-9]{3,20})$/))) {
      const d = shop.raw.discounts[m[1]];
      if (!d) return settingsDiscounts(ctx);
      return askConfirm(ctx, { t: "dsite", code: m[1], v: !d.site }, d.site ? A.cfg_disc_where(true) : A.cfg_disc_where(false), A.cfg_disc_where(!d.site), m[1], "s:dc");
    }
    if ((m = data.match(/^s:dd:([A-Z0-9]{3,20})$/))) {
      const d = shop.raw.discounts[m[1]];
      if (!d) return settingsDiscounts(ctx);
      return askConfirm(ctx, { t: "ddel", code: m[1] }, `${d.pct}%`, A.cfg_deleted, m[1], "s:dc");
    }
    if (data === "s:da") {
      await setState(ctx, { step: "s_dadd", at: now() });
      return tg.send(ctx.chatId, A.cfg_disc_ask, markup([[btn(A.cancel, "s:dc")]]));
    }
    if ((m = data.match(/^s:dv:([01])$/))) {
      if (st.step !== "s_dadd" || !st.code || !freshInput(st)) return tg.send(ctx.chatId, A.expired, adminBack());
      const op = { t: "dadd", code: st.code, v: st.pct, site: m[1] === "1" };
      return askConfirm(ctx, op, shop.raw.discounts[st.code] ? `${shop.raw.discounts[st.code].pct}%` : A.cfg_new, `${st.pct}% • ${A.cfg_disc_where(op.site)}`, st.code, "s:dc");
    }
    if ((m = data.match(/^s:tr:([a-z_]{3,20})$/)) && TEXT_KEYS.includes(m[1])) {
      if (!shop.raw.texts[m[1]]) return settingsText(ctx, m[1]);
      return askConfirm(ctx, { t: "treset", key: m[1] }, A.cfg_text_custom, A.cfg_text_default, A.cfg_text_names[m[1]], `s:x:${m[1]}`);
    }
    if ((m = data.match(/^s:u:(\d{1,12})$/))) {
      return askConfirm(ctx, { t: "undo", hid: Number(m[1]), sensitive: false }, A.cfg_undo_now, A.cfg_undo_before(m[1]), A.cfg_history, "s:hi");
    }
    if (data === "s:ok") {
      if (st.step !== "s_confirm" || !st.op || !freshInput(st)) return tg.send(ctx.chatId, A.expired, adminBack());
      // التغييرات الحساسة (حساب دفع / رابط تواصل) تحتاج تأكيداً ثانياً
      if (st.op.sensitive && !st.armed) {
        await setState(ctx, { ...st, armed: true, at: now() });
        return tg.send(ctx.chatId, A.cfg_confirm2, markup([[btn(A.cfg_save_final, "s:ok")], [btn(A.cancel, st.back || "s:m")]]));
      }
      return saveOp(ctx, st.op);
    }
    return settingsMenu(ctx);
  }

  // إدخال كود خصم جديد: «CODE 15»
  async function onDiscountInput(ctx, text) {
    const mm = normDigits(String(text || "")).trim().toUpperCase().match(/^([A-Z0-9]{3,20})\s*[:=-]?\s*(\d{1,2})\s*%?$/);
    if (!mm || Number(mm[2]) < 1 || Number(mm[2]) > 90) return tg.send(ctx.chatId, A.cfg_disc_bad, markup([[btn(A.cancel, "s:dc")]]));
    await loadShop(true);
    if (!shop.raw.discounts[mm[1]] && Object.keys(shop.raw.discounts).length >= 50) return tg.send(ctx.chatId, A.cfg_disc_full);
    await setState(ctx, { step: "s_dadd", code: mm[1], pct: Number(mm[2]), at: now() });
    return tg.send(ctx.chatId, A.cfg_disc_where_ask(mm[1], Number(mm[2])), markup([[btn(A.cfg_disc_both, "s:dv:1")], [btn(A.cfg_disc_bot, "s:dv:0")], [btn(A.cancel, "s:dc")]]));
  }

  // ---------- معالجة الأزرار ----------
  async function routeTo(ctx, where) {
    switch (where) {
      case "buy": return showPlans(ctx);
      case "prices": return showPrices(ctx);
      case "methods": return showMethodsInfo(ctx);
      case "faq": return showFaq(ctx);
      case "support": return showSupport(ctx);
      case "status": return askStatus(ctx);
      case "download": return showDownload(ctx);
      case "guide": case "activate": return showGuide(ctx);
      case "orders": return showOrders(ctx);
      case "paid": return showFaqItem(ctx, "problem");
      case "terms": return showTerms(ctx);
      case "paysupport": return showPaySupport(ctx);
      default: return home(ctx, where === "greet");
    }
  }

  async function onCallback(ctx, cb) {
    const L = ctx.L;
    const data = String(cb.data || "").slice(0, 64);
    const st = ctx.state || {};
    let m;

    if ((m = data.match(/^lang:(ar|en)$/))) {
      queue(ctx, () => db.rpc("bot_set_lang", { p_tg: ctx.userId, p_lang: m[1] }));
      ctx.lang = m[1];
      ctx.L = tr(m[1]);
      ctx.langSet = true;
      await ack(ctx);
      if (!st.step && st.after === "dev" && /^\d{6}$/.test(String(st.dev))) {
        await tg.send(ctx.chatId, welcomeText(ctx), markup(homeRows(ctx.L, ctx.isAdmin)));
        ctx.cbMsg = null;
        return startDeviceBuy(ctx, Number(st.dev));
      }
      if (!st.step && START_PAYLOADS.has(st.after)) {
        await setState(ctx, {});
        await tg.send(ctx.chatId, welcomeText(ctx), markup(homeRows(ctx.L, ctx.isAdmin)));
        ctx.cbMsg = null;
        return routeTo(ctx, st.after);
      }
      return home(ctx, true);
    }
    if (!ctx.langSet) {
      await ack(ctx);
      return tg.send(ctx.chatId, L.choose_lang, markup(langRows()));
    }

    // أزرار المدير: الصلاحية تُتحقق هنا وفي قاعدة البيانات
    if (data === "admin" || data.startsWith("a:") || data.startsWith("s:")) {
      if (!ctx.isAdmin) return ack(ctx);
      return onAdminCallback(ctx, cb, data);
    }

    await ack(ctx);
    if (["home", "buy", "prices", "methods", "faq", "support", "status", "download", "guide", "orders", "terms", "paysupport"].includes(data)) return routeTo(ctx, data);
    if ((m = data.match(/^f:([a-z]{1,12})$/))) return showFaqItem(ctx, m[1]);
    if (data === "sup") return startSupport(ctx);
    if (data === "custom") {
      if (ctx.salesPaused && !ctx.isAdmin) return salesPausedReply(ctx);
      return showCustom(ctx);
    }
    if (data === "disc") {
      await setState(ctx, { step: "disc", draft: st.draft || {} });
      return tg.send(ctx.chatId, L.ask_discount, markup([[btn(L.btn_cancel, "buy")]]));
    }
    if ((m = data.match(/^p:([a-z0-9]{1,10})$/))) {
      if (ctx.salesPaused && !ctx.isAdmin) return salesPausedReply(ctx);
      if (!shop.planById(m[1])) return showPlans(ctx);
      return showMethods(ctx, { ...(st.draft || {}), pl: m[1], mo: null });
    }
    if ((m = data.match(/^c:(\d{1,2})$/))) {
      if (ctx.salesPaused && !ctx.isAdmin) return salesPausedReply(ctx);
      if (!shop.customPlan(Number(m[1]))) return showCustom(ctx);
      return showMethods(ctx, { ...(st.draft || {}), pl: "custom", mo: Number(m[1]) });
    }
    if ((m = data.match(/^m:([a-z]{1,12})$/))) {
      const me = shop.methodById(m[1]);
      if (!me || !me.enabled || !planOf(st.draft)) return showPlans(ctx);
      if (/^\d{6}$/.test(String(st.draft.dev || ""))) return createOrder(ctx, { ...st.draft, me: m[1] }, Number(st.draft.dev));
      return showDelivery(ctx, { ...st.draft, me: m[1] });
    }
    if (data === "d:key") {
      if (!planOf(st.draft) || !shop.methodById(st.draft && st.draft.me)) return showPlans(ctx);
      return createOrder(ctx, st.draft, null);
    }
    if (data === "d:dev") {
      if (!planOf(st.draft) || !shop.methodById(st.draft && st.draft.me)) return showPlans(ctx);
      await setState(ctx, { step: "dev_order", draft: st.draft });
      return tg.send(ctx.chatId, L.ask_device, markup([[btn(L.btn_back, `m:${st.draft.me}`)]]));
    }
    if ((m = data.match(/^manual:(\d{1,12})$/))) {
      const o = await db.rpc("bot_get_order", { p_tg: ctx.userId, p_order_id: Number(m[1]) });
      if (!o || o.status !== "awaiting_payment" || o.tg_id !== ctx.userId) return tg.send(ctx.chatId, L.expired_order);
      if (o.method === "stars") return tg.send(ctx.chatId, L.stars_use_button, markup([[btn(L.btn_resend_invoice, `resume:${o.id}`)]]));
      await setState(ctx, { step: "rcpt", order: o.id, tx: st.order === o.id ? st.tx || null : null });
      return tg.send(ctx.chatId, L.ask_receipt);
    }
    if ((m = data.match(/^resume:(\d{1,12})$/))) {
      const o = await db.rpc("bot_get_order", { p_tg: ctx.userId, p_order_id: Number(m[1]) });
      if (!o || o.status !== "awaiting_payment" || o.tg_id !== ctx.userId) return tg.send(ctx.chatId, L.expired_order);
      ctx.cbMsg = null;
      return showPayment(ctx, o);
    }
    if ((m = data.match(/^cancel:(\d{1,12})$/))) {
      const removeInvoice = ctx.cbInvoice ? tg.call("deleteMessage", { chat_id: ctx.chatId, message_id: ctx.cbMsg }) : null;
      await Promise.all([db.rpc("bot_cancel_order", { p_tg: ctx.userId, p_order_id: Number(m[1]) }), removeInvoice]);
      setState(ctx, {});
      return show(ctx, L.order_cancelled, homeRows(L, ctx.isAdmin));
    }
    return home(ctx);
  }

  // ---------- معالجة الرسائل ----------
  // الإيصال: معرّف الملف للعرض + بصمته الثابتة في تليجرام (file_unique_id) لمنع إعادة استخدام نفس الصورة
  function receiptOf(msg) {
    if (Array.isArray(msg.photo) && msg.photo.length) {
      const p = msg.photo[msg.photo.length - 1];
      return { id: "p:" + p.file_id, uid: String(p.file_unique_id || "") };
    }
    const d = msg.document;
    if (d && /^(image\/|application\/pdf$)/.test(String(d.mime_type || ""))) return { id: "d:" + d.file_id, uid: String(d.file_unique_id || "") };
    return null;
  }

  async function onMessage(ctx, msg) {
    const L = ctx.L;
    const text = typeof msg.text === "string" ? normDigits(msg.text.trim().slice(0, 1000)) : "";
    let st = ctx.state || {};
    let m;

    // ---- الأوامر ----
    if (/^\/myid\b/.test(text)) return tg.send(ctx.chatId, L.myid(ctx.userId));
    if (/^\/start\b/.test(text)) {
      // زر «اشترِ عبر البوت» في التطبيق: /start dev_123456 → الشراء مباشرة على هذا الجهاز
      const dm = text.match(/^\/start(?:@\w+)?\s+dev_(\d{6})$/);
      if (dm) {
        if (!ctx.langSet) {
          setState(ctx, { after: "dev", dev: Number(dm[1]) });
          return tg.send(ctx.chatId, L.choose_lang, markup(langRows()));
        }
        return startDeviceBuy(ctx, Number(dm[1]));
      }
      m = text.match(/^\/start(?:@\w+)?\s+([A-Za-z]{1,12})$/);
      const payload = m ? m[1].toLowerCase() : "";
      if (!ctx.langSet) {
        await setState(ctx, START_PAYLOADS.has(payload) ? { after: payload } : {});
        return tg.send(ctx.chatId, L.choose_lang, markup(langRows()));
      }
      if (START_PAYLOADS.has(payload)) {
        await setState(ctx, {});
        return routeTo(ctx, payload);
      }
      return home(ctx, true);
    }
    if (!ctx.langSet || /^\/lang\b/.test(text)) return tg.send(ctx.chatId, L.choose_lang, markup(langRows()));
    if (/^\/(menu|cancel)\b/.test(text)) return home(ctx);
    if ((m = text.match(/^\/(buy|prices|faq|support|status|orders|download|guide|help)\b/))) {
      await setState(ctx, {});
      return routeTo(ctx, m[1] === "help" ? "guide" : m[1]);
    }
    if (/^\/(terms|paysupport)\b/.test(text)) {
      setState(ctx, {});
      return routeTo(ctx, text.startsWith("/terms") ? "terms" : "paysupport");
    }
    if (/^\/admin\b/.test(text)) return ctx.isAdmin ? adminMenu(ctx) : home(ctx);
    if (/^\//.test(text)) return home(ctx);

    // ---- انتهاء مهلة أوضاع الإدخال الحساسة ----
    if (TIMED_STEPS.has(st.step) && !freshInput(st)) {
      await setState(ctx, {});
      if (/^(a|s)_/.test(st.step) && ctx.isAdmin) return tg.send(ctx.chatId, A.expired, adminBack());
      st = {};
    }

    const receipt = receiptOf(msg);
    const caption = typeof msg.caption === "string" ? msg.caption : "";

    switch (st.step) {
      case "disc": {
        const code = text.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 20);
        const pct = Object.prototype.hasOwnProperty.call(shop.discounts, code) ? Number(shop.discounts[code]) || 0 : 0;
        if (!pct) {
          await tg.send(ctx.chatId, L.discount_bad);
          ctx.state = { step: "buy", draft: st.draft || {} };
          return showPlans(ctx);
        }
        await tg.send(ctx.chatId, L.discount_ok(code, pct));
        ctx.state = { step: "buy", draft: { ...(st.draft || {}), dc: code, dp: pct } };
        return showPlans(ctx);
      }
      case "dev_order": {
        const id = text.replace(/\D/g, "");
        if (!/^\d{6}$/.test(id)) return tg.send(ctx.chatId, L.device_bad);
        const s = await db.rpc("bot_device_status", { p_tg: ctx.userId, p_public_id: id });
        if (s.limited) return tg.send(ctx.chatId, L.status_limited);
        if (!s.found) return tg.send(ctx.chatId, L.device_unknown);
        return createOrder(ctx, st.draft, Number(id));
      }
      case "status":
        return deviceStatus(ctx, text);
      case "pay": {
        if (st.me === "stars") {
          const intent = text ? intentOf(text) : null;
          if (["prices", "support", "download", "status"].includes(intent)) return routeTo(ctx, intent);
          return tg.send(ctx.chatId, L.stars_use_button, markup([[btn(L.btn_resend_invoice, `resume:${st.order}`)], [btn(L.btn_cancel_order, `cancel:${st.order}`)]]));
        }
        if (receipt) {
          const tx = cleanTx(caption);
          if (TXID_RE.test(tx)) return submitReview(ctx, st.order, tx, receipt);
          await setState(ctx, { step: "rcpt_tx", order: st.order, rc: receipt.id, ru: receipt.uid });
          return tg.send(ctx.chatId, L.ask_txid_after_receipt);
        }
        if (!text) return tg.send(ctx.chatId, L.need_receipt_photo);
        const intent = cleanTx(text) ? null : intentOf(text);
        if (["prices", "support", "download", "status"].includes(intent)) return routeTo(ctx, intent);
        if (st.me === "binance") return checkBinance(ctx, st.order, text);
        const tx = cleanTx(text);
        if (!TXID_RE.test(tx)) return tg.send(ctx.chatId, L.ask_receipt);
        await setState(ctx, { step: "rcpt", order: st.order, tx });
        return tg.send(ctx.chatId, L.ask_receipt);
      }
      case "rcpt": {
        if (!receipt) {
          const tx = cleanTx(text);
          if (TXID_RE.test(tx)) await setState(ctx, { ...st, tx });
          return tg.send(ctx.chatId, L.need_receipt_photo);
        }
        const fromCaption = cleanTx(caption);
        const tx = TXID_RE.test(fromCaption) ? fromCaption : st.tx;
        if (tx && TXID_RE.test(tx)) return submitReview(ctx, st.order, tx, receipt);
        await setState(ctx, { step: "rcpt_tx", order: st.order, rc: receipt.id, ru: receipt.uid });
        return tg.send(ctx.chatId, L.ask_txid_after_receipt);
      }
      case "rcpt_tx": {
        if (receipt) {
          await setState(ctx, { ...st, rc: receipt.id, ru: receipt.uid });
          return tg.send(ctx.chatId, L.ask_txid_after_receipt);
        }
        const tx = cleanTx(text);
        if (!TXID_RE.test(tx)) return tg.send(ctx.chatId, L.ask_txid_after_receipt);
        if (!st.rc) {
          await setState(ctx, { step: "rcpt", order: st.order, tx });
          return tg.send(ctx.chatId, L.need_receipt_photo);
        }
        return submitReview(ctx, st.order, tx, { id: st.rc, uid: st.ru || "" });
      }
      case "sup":
        return supportMessage(ctx, msg);
      case "a_dev":
        if (!ctx.isAdmin) return home(ctx);
        return adminDevice(ctx, text);
      case "a_keyd": {
        if (!ctx.isAdmin) return home(ctx);
        const n = Number(text);
        if (!Number.isInteger(n) || n < 1 || n > 3650) return tg.send(ctx.chatId, A.bad_number);
        await setState(ctx, {});
        const k = await db.rpc("bot_admin_generate_key", { p_admin: ctx.userId, p_days: n });
        return tg.send(ctx.chatId, A.key_made(k, n), markup([[btn(A.key, "a:k")], [btn(A.back, "admin")]]));
      }
      case "a_find":
      case "a_msg":
        if (!ctx.isAdmin) return home(ctx);
        if (!text) return tg.send(ctx.chatId, st.step === "a_msg" ? A.msg_ask_who : A.find_ask);
        return adminFind(ctx, text, st.step === "a_msg" ? "msg" : "find");
      case "a_rp":
        if (!ctx.isAdmin) return home(ctx);
        return adminSendReply(ctx, msg, st);
      case "s_val":
        if (!ctx.isAdmin) return home(ctx);
        return onSettingValue(ctx, msg, st);
      case "s_dadd":
        if (!ctx.isAdmin) return home(ctx);
        if (st.code) return tg.send(ctx.chatId, A.cfg_disc_pick, markup([[btn(A.cfg_disc_both, "s:dv:1")], [btn(A.cfg_disc_bot, "s:dv:0")], [btn(A.cancel, "s:dc")]]));
        return onDiscountInput(ctx, text);
      case "s_gv":
        if (!ctx.isAdmin) return home(ctx);
        return onGameVersions(ctx, text);
      case "a_cp":
      case "a_cp_ok":
        if (!ctx.isAdmin) return home(ctx);
        return channelDraft(ctx, msg);
      case "a_bc": {
        if (!ctx.isAdmin) return home(ctx);
        const t = typeof msg.text === "string" ? msg.text.slice(0, 3500) : "";
        if (!t.trim()) return tg.send(ctx.chatId, A.bc_ask);
        await setState(ctx, { step: "a_bc_ok", bc: t, at: now() });
        return tg.send(ctx.chatId, A.bc_preview(t), markup([[btn(A.bc_send, "a:bcs")], [btn(A.cancel, "admin")]]));
      }
      default: {
        // رقم عملية أو إيصال أُرسل من خارج خطوات الدفع: يذهب لطلب العميل المفتوح إن وجد
        const tx = cleanTx(text);
        if (receipt || (TXID_RE.test(tx) && tx.length >= 8)) {
          const open = await latestOpenOrder(ctx);
          if (open) {
            ctx.state = { step: "pay", order: open.id, me: open.method };
            return onMessage(ctx, msg);
          }
        }
        const intent = intentOf(text || caption);
        if (intent === "paid") {
          const open = await latestOpenOrder(ctx);
          if (open) return showPayment(ctx, open);
        }
        if (intent) return routeTo(ctx, intent);
        return tg.send(ctx.chatId, L.unknown, markup(homeRows(L, ctx.isAdmin)));
      }
    }
  }

  // ---------- نقطة الدخول لكل تحديث ----------
  // نوع التحديث: الدفع يُعالَج مباشرة (وليس في الخلفية) حتى يعيد تليجرام الإرسال إن فشل
  const isPaymentUpdate = (u) => Boolean(u && (u.pre_checkout_query || (u.message && u.message.successful_payment)));

  async function handleUpdate(update) {
    if (update && update.pre_checkout_query) return onPreCheckout(update.pre_checkout_query);
    if (update && update.message && update.message.successful_payment) return onPaid(update.message);

    const started = now();
    const cb = update && update.callback_query;
    const msg = update && (update.message || null);
    const from = (cb && cb.from) || (msg && msg.from);
    const chat = (cb && cb.message && cb.message.chat) || (msg && msg.chat);
    if (!from || !chat || from.is_bot) return;
    if (chat.type !== "private") {
      if (msg && (chat.type === "group" || chat.type === "supergroup")) await tg.leave(chat.id);
      return;
    }
    const userId = Number(from.id);
    if (Number(chat.id) !== userId) return; // في المحادثة الخاصة رقم المحادثة = رقم المستخدم

    // السرعة: إيقاف مؤشر التحميل على الزر فوراً، بالتوازي مع قراءة المستخدم والإعدادات
    const ctx = { cbId: cb ? cb.id : null, acked: false, writes: null, userId, chatId: userId };
    const early = cb && !ADMIN_DECISION_RE.test(String(cb.data || "")) ? ack(ctx) : null;
    try {
      const [t] = await Promise.all([
        db.rpc("bot_touch", {
          p_tg: userId, p_first: String(from.first_name || "").slice(0, 64),
          p_username: String(from.username || "").slice(0, 64), p_update_id: Number(update.update_id) || null
        }),
        loadShop()
      ]);
      if (!t || t.duplicate) return;
      const code = String(from.language_code || "");
      const lang = t.lang || (code && !code.startsWith("ar") ? "en" : "ar");
      Object.assign(ctx, {
        firstName: from.first_name || "", username: from.username || "", lang, L: tr(lang),
        langSet: Boolean(t.lang), state: t.state || {}, isAdmin: Boolean(t.is_admin), salesPaused: Boolean(t.sales_paused),
        cbMsg: cb && cb.message ? cb.message.message_id : null,
        cbInvoice: Boolean(cb && cb.message && cb.message.invoice)
      });
      if (t.is_banned) {
        if (cb) await ack(ctx);
        return;
      }
      if (t.rate_limited) {
        if (cb) await ack(ctx, ctx.L.rate_limited);
        return;
      }
      if (cb) await onCallback(ctx, cb);
      else if (msg) await onMessage(ctx, msg);
      await flush(ctx); // انتظار حفظ الحالة قبل انتهاء التحديث
    } catch (e) {
      log.error("update failed:", e && e.message ? e.message : e);
      try {
        if (cb) await ack(ctx);
        await tg.send(userId, (ctx.L || tr("ar")).error);
      } catch (_) {
        // لا شيء
      }
    } finally {
      if (ctx.writes) await ctx.writes.catch(() => {});
      if (early) await early;
      if (log.info) log.info(`update ${cb ? "button" : "message"} ${now() - started}ms`);
    }
  }

  return { handleUpdate, isPaymentUpdate, _internals: { cleanTx, egpRate, appInfo } };
}

// ---------- طلبات HTTP (webhook + إعداد) ----------
const hookUrl = (supabaseUrl) => `${supabaseUrl}${FUNCTION_PATH}?forceFunctionRegion=${REGION}`;

// تسجيل الـ webhook والأوامر والوصف في تليجرام
async function applySetup(tg, token, hook) {
  const set = await tg.call("setWebhook", {
    url: hook, secret_token: await webhookSecret(token), allowed_updates: WEBHOOK_UPDATES, max_connections: 20
  });
  const cmds = (lang) => {
    const ar = [["start", "القائمة الرئيسية"], ["buy", "شراء اشتراك"], ["prices", "الأسعار"], ["status", "حالة اشتراكي"],
      ["orders", "طلباتي"], ["faq", "الأسئلة الشائعة"], ["support", "الدعم الفني"], ["paysupport", "مشكلة في الدفع"],
      ["terms", "شروط الشراء"], ["lang", "اللغة / Language"]];
    const en = [["start", "Main menu"], ["buy", "Buy a subscription"], ["prices", "Prices"], ["status", "My subscription"],
      ["orders", "My orders"], ["faq", "FAQ"], ["support", "Support"], ["paysupport", "Payment problem"],
      ["terms", "Purchase terms"], ["lang", "Language / اللغة"]];
    return (lang === "en" ? en : ar).map(([command, description]) => ({ command, description }));
  };
  await Promise.all([
    tg.call("setMyCommands", { commands: cmds("ar") }),
    tg.call("setMyCommands", { commands: cmds("ar"), language_code: "ar" }),
    tg.call("setMyCommands", { commands: cmds("en"), language_code: "en" }),
    tg.call("setMyDescription", { description: "البوت الرسمي لتطبيق Pool Aim Easy: اشتراك فوري (نجوم تليجرام، Binance وغيرها)، الأسعار، تحميل التطبيق، حالة اشتراكك، والدعم.\nOfficial Pool Aim Easy bot: instant subscriptions (Telegram Stars, Binance and more), prices, app download, subscription status and support." }),
    tg.call("setMyShortDescription", { short_description: "Pool Aim Easy — اشتراك فوري ودعم | Instant subscriptions & support" })
  ]);
  return set;
}

const missingUpdates = (info) => {
  const au = info && info.result && info.result.allowed_updates;
  return Array.isArray(au) && au.length > 0 && WEBHOOK_UPDATES.some((x) => !au.includes(x));
};

// ترقية تلقائية مرة لكل تشغيل: إن كان الـ webhook مسجلاً لهذه الدالة بأنواع تحديثات قديمة
// (بدون دفع النجوم) يُعاد تسجيله بنفس العنوان والسر. لا يغيّر أي عنوان آخر.
let hookCheck = null;
async function ensureHook(tg, token, supabaseUrl) {
  const hook = hookUrl(supabaseUrl);
  const info = await tg.call("getWebhookInfo", {});
  if (!info || !info.ok) {
    hookCheck = null; // أعد المحاولة في التحديث التالي
    return false;
  }
  if (info.result.url !== hook || !missingUpdates(info)) return false;
  const set = await applySetup(tg, token, hook);
  return Boolean(set && set.ok);
}
export const _resetHookCheck = () => {
  hookCheck = null;
};

export async function handleRequest(req, { token, supabaseUrl, bot, tg, db, binanceConfigured, waitUntil, region = "" }) {
  const url = new URL(req.url);
  const json = (obj, status = 200) => new Response(JSON.stringify(obj), { status, headers: { "Content-Type": "application/json", "Cache-Control": "no-store" } });

  if (req.method === "GET" && url.searchParams.has("health")) {
    let admins = -1;
    try {
      admins = (await db.rpc("bot_admin_ids", {})).length;
    } catch (_) {
      admins = -1;
    }
    return json({ ok: true, token: Boolean(token), binance: Boolean(binanceConfigured), stars: true, admins, region });
  }
  if (req.method === "GET" && url.searchParams.has("setup")) {
    if (!token) return json({ ok: false, error: "TELEGRAM_BOT_TOKEN is not set" }, 503);
    const hook = hookUrl(supabaseUrl);
    const me = await tg.call("getMe", {});
    if (!me || !me.ok) return json({ ok: false, error: "Telegram rejected the token" }, 502);
    const botName = "@" + me.result.username;
    const info = await tg.call("getWebhookInfo", {});
    if (info && info.ok && info.result && info.result.url === hook && !missingUpdates(info) && url.searchParams.get("setup") !== "force") {
      return json({ ok: true, already: true, bot: botName });
    }
    const set = await applySetup(tg, token, hook);
    return json({ ok: Boolean(set && set.ok), already: false, bot: botName, webhook: set && (set.ok ? "set" : set.description) });
  }
  if (req.method !== "POST") return json({ ok: false }, 404);
  if (!token) return json({ ok: false }, 503);
  if (!safeEqual(req.headers.get("x-telegram-bot-api-secret-token"), await webhookSecret(token))) return json({ ok: false }, 401);
  const len = Number(req.headers.get("content-length") || 0);
  if (len > 1_000_000) return json({ ok: false }, 413);
  let update;
  try {
    update = await req.json();
  } catch {
    return json({ ok: false }, 400);
  }
  if (!hookCheck) {
    hookCheck = ensureHook(tg, token, supabaseUrl).catch(() => {
      hookCheck = null;
      return false;
    });
    if (waitUntil) waitUntil(hookCheck);
  }
  // الدفع: يُعالَج قبل الرد؛ إن فشل الحفظ نرد بخطأ فيعيد تليجرام إرسال نفس الدفعة لاحقاً (بلا تكرار للتسليم)
  if (bot.isPaymentUpdate(update)) {
    try {
      await bot.handleUpdate(update);
      return json({ ok: true });
    } catch (e) {
      console.error("payment update failed:", e && e.message ? e.message : e);
      return json({ ok: false }, 500);
    }
  }
  // غير ذلك: نرد على تليجرام فوراً ونكمل المعالجة في الخلفية
  const work = bot.handleUpdate(update);
  if (waitUntil) waitUntil(work);
  else await work;
  return json({ ok: true });
}

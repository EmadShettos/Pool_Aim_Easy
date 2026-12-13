// إعدادات البوت.
// الأسعار والباقات وأكواد الخصم ووسائل الدفع والروابط ونصوص البوت تُقرأ من قاعدة البيانات (جدول shop_config)
// ويعدّلها المدير من لوحة البوت ← «⚙️ الإعدادات»، فتتغير في البوت والموقع معاً.
// القيم في DEFAULTS أدناه احتياطية فقط: تُستخدم إن تعذّر الوصول لقاعدة البيانات أو كانت قيمة فيها غير صالحة.

export const CONFIG = {
  appName: "Pool Aim Easy",
  site: "https://poolaimeasy.pages.dev",
  download: "https://poolaimeasy.pages.dev/download",
  downloadInfo: "https://poolaimeasy.pages.dev/download/info",

  // أسعار الصرف (نفس مصادر الموقع) وسعر احتياطي إن تعذّر جلبها
  ratesSources: [
    "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.min.json",
    "https://latest.currency-api.pages.dev/v1/currencies/usd.min.json",
    "https://open.er-api.com/v6/latest/USD"
  ],
  fallbackEgp: 50.5,

  // التحقق التلقائي من Binance Pay (ثابت في الكود عمداً لأسباب أمنية)
  binance: {
    currencies: ["USDT"],      // العملات المقبولة
    maxAttempts: 6,            // محاولات إدخال رقم العملية قبل اقتراح المراجعة اليدوية
    earliestMinutes: 30        // يُقبل تحويل تم حتى 30 دقيقة قبل إنشاء الطلب
  }
};

// خصائص ثابتة لكل وسيلة دفع (العملة وطريقة التحقق لا تُعدَّل من البوت حتى لا يختل التحقق)
export const METHOD_META = {
  binance:  { cur: "USDT", auto: true,  ar: "Binance Pay", en: "Binance Pay", toAr: "Binance Pay ID", toEn: "Binance Pay ID" },
  paypal:   { cur: "USD",  auto: false, ar: "PayPal", en: "PayPal", toAr: "حساب PayPal", toEn: "PayPal account" },
  redotpay: { cur: "USDT", auto: false, ar: "RedotPay", en: "RedotPay", toAr: "RedotPay ID", toEn: "RedotPay ID" },
  vodafone: { cur: "EGP",  auto: false, ar: "فودافون كاش (مصر)", en: "Vodafone Cash (Egypt)", toAr: "رقم محفظة فودافون كاش", toEn: "Vodafone Cash wallet" },
  // نجوم تليجرام: الدفع والتأكيد داخل تليجرام نفسه، والتسليم تلقائي فوراً
  stars:    { cur: "XTR",  auto: true,  stars: true, ar: "نجوم تليجرام", en: "Telegram Stars", toAr: "نجوم تليجرام", toEn: "Telegram Stars" }
};
export const STARS_MAX = 100000; // أكبر فاتورة نجوم نقبلها (حماية من قيم خاطئة)
export const PLAN_IDS = ["day", "week", "month", "m3", "m6", "year"];
export const TEXT_KEYS = ["welcome", "announce", "pay_note", "faq_time", "faq_keydev", "faq_devid", "faq_renew", "faq_problem", "faq_android"];

// القيم الاحتياطية (مطابقة للموقع ولقاعدة البيانات عند الإنشاء)
export const DEFAULTS = {
  plans: [
    { id: "day",   days: 1,   bonus: 0,  usd: 0,  hidden: true },
    { id: "week",  days: 7,   bonus: 3,  usd: 1,  hidden: false },
    { id: "month", days: 30,  bonus: 3,  usd: 2,  hidden: false },
    { id: "m3",    days: 90,  bonus: 3,  usd: 6,  hidden: false },
    { id: "m6",    days: 180, bonus: 7,  usd: 10, hidden: false },
    { id: "year",  days: 365, bonus: 10, usd: 18, hidden: false }
  ],
  custom: { perMonthUsd: 2, bonus: 3, min: 2, max: 12, hidden: false },
  discounts: { POOL20: { pct: 20, site: true } },
  methods: [
    { id: "binance",  enabled: true, payTo: "478981555", payLink: "", payName: "" },
    { id: "stars",    enabled: true, payTo: "", payLink: "", payName: "", rate: 100 },
    { id: "paypal",   enabled: true, payTo: "moahmedmahmoudah00@gmail.com", payLink: "https://paypal.me/MOHAMEDABDELGALIL00", payName: "" },
    { id: "redotpay", enabled: true, payTo: "1323102761", payLink: "", payName: "" },
    { id: "vodafone", enabled: true, payTo: "01093532277", payLink: "", payName: "" }
  ],
  links: { telegramUser: "PoolAim_Easy", channel: "https://t.me/PoolAimEasy" },
  texts: {}
};

// ---------------- الفحص (نفس قواعد قاعدة البيانات) ----------------
const isInt = (v, lo, hi) => Number.isInteger(v) && v >= lo && v <= hi;
const isMoney = (v, hi) => typeof v === "number" && isFinite(v) && v >= 0 && v <= hi && Math.round(v * 100) === Math.round(v * 100 * 1e6) / 1e6;
const cleanStr = (v, max, multiline = false) =>
  typeof v === "string" && v.trim().length <= max && !/[<>]/.test(v) && !(multiline ? /[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]/ : /[\x01-\x1f\x7f]/).test(v);

export function validPlans(v) {
  if (!Array.isArray(v) || v.length < 1 || v.length > 10) return null;
  const seen = new Set(), out = [];
  for (const p of v) {
    if (!p || typeof p !== "object" || !PLAN_IDS.includes(p.id) || seen.has(p.id)) return null;
    seen.add(p.id);
    const hidden = p.hidden === true;
    if (!isInt(p.days, 1, 3650) || !isInt(p.bonus ?? 0, 0, 365) || !isMoney(p.usd, 1000)) return null;
    if (!hidden && !(p.usd > 0)) return null;
    out.push({ id: p.id, days: p.days, bonus: p.bonus ?? 0, usd: p.usd, hidden });
  }
  return out.some((p) => !p.hidden) ? out : null;
}

export function validCustom(v) {
  if (!v || typeof v !== "object") return null;
  const hidden = v.hidden === true;
  if (!isMoney(v.perMonthUsd, 1000) || (!hidden && !(v.perMonthUsd > 0))) return null;
  if (!isInt(v.bonus ?? 0, 0, 365) || !isInt(v.min, 1, 24) || !isInt(v.max, 1, 24) || v.max < v.min) return null;
  return { perMonthUsd: v.perMonthUsd, bonus: v.bonus ?? 0, min: v.min, max: v.max, hidden };
}

export function validDiscounts(v) {
  if (!v || typeof v !== "object" || Array.isArray(v)) return null;
  const keys = Object.keys(v);
  if (keys.length > 50) return null;
  const out = {};
  for (const k of keys) {
    const d = v[k];
    if (!/^[A-Z0-9]{3,20}$/.test(k) || !d || typeof d !== "object" || !isInt(d.pct, 1, 90)) return null;
    out[k] = { pct: d.pct, site: d.site === true };
  }
  return out;
}

export function validMethods(v) {
  if (!Array.isArray(v) || v.length < 1 || v.length > 5) return null;
  const seen = new Set(), out = [];
  for (const m of v) {
    if (!m || typeof m !== "object" || !METHOD_META[m.id] || seen.has(m.id)) return null;
    seen.add(m.id);
    if (m.id === "stars") {
      const rate = m.rate === undefined || m.rate === null ? 100 : m.rate;
      if (!isInt(rate, 10, 1000)) return null;
      out.push({ id: "stars", enabled: m.enabled !== false, payTo: "", payLink: "", payName: "", rate });
      continue;
    }
    const payTo = typeof m.payTo === "string" ? m.payTo.trim() : "";
    const payLink = typeof m.payLink === "string" ? m.payLink.trim() : "";
    const payName = typeof m.payName === "string" ? m.payName.trim() : "";
    if (!cleanStr(payTo, 120) || payTo.length < 3 || !cleanStr(payLink, 300) || !cleanStr(payName, 60)) return null;
    if (payLink && !/^https:\/\/[^\s"'<>]{4,}$/.test(payLink)) return null;
    out.push({ id: m.id, enabled: m.enabled !== false, payTo, payLink, payName });
  }
  return out.some((m) => m.enabled) ? out : null;
}

export function validLinks(v) {
  if (!v || typeof v !== "object") return null;
  if (!/^[A-Za-z][A-Za-z0-9_]{4,31}$/.test(String(v.telegramUser || ""))) return null;
  if (!/^https:\/\/t\.me\/[A-Za-z0-9_+/]{3,64}$/.test(String(v.channel || ""))) return null;
  return { telegramUser: v.telegramUser, channel: v.channel };
}

export function validTexts(v) {
  if (!v || typeof v !== "object" || Array.isArray(v)) return null;
  const out = {};
  for (const k of Object.keys(v)) {
    if (!TEXT_KEYS.includes(k)) return null;
    const t = v[k];
    if (!t || typeof t !== "object") return null;
    const e = {};
    for (const lang of ["ar", "en"]) {
      if (t[lang] === undefined || t[lang] === null || t[lang] === "") continue;
      if (!cleanStr(t[lang], 1500, true)) return null;
      e[lang] = t[lang].trim();
    }
    if (Object.keys(e).length) out[k] = e;
  }
  return out;
}

const VALIDATORS = { plans: validPlans, custom: validCustom, discounts: validDiscounts, methods: validMethods, links: validLinks, texts: validTexts };
export const validFor = (key, value) => (VALIDATORS[key] ? VALIDATORS[key](value) : null);

// ---------------- بناء إعدادات المتجر الفعّالة ----------------
// remote = ما رجع من قاعدة البيانات (bot_shop_config). أي قسم ناقص أو غير صالح يُستبدل بالقيمة الاحتياطية.
export function buildShop(remote) {
  const r = remote && typeof remote === "object" ? remote : {};
  const raw = {};
  for (const key of Object.keys(VALIDATORS)) {
    const v = r[key] === undefined ? null : validFor(key, r[key]);
    raw[key] = v || structuredClone(DEFAULTS[key]);
  }
  // كل وسائل الدفع المعروفة موجودة دائماً (الناقصة تُضاف متوقفة) حتى تُعرض الطلبات القديمة بشكل صحيح
  for (const d of DEFAULTS.methods) if (!raw.methods.some((m) => m.id === d.id)) raw.methods.push({ ...d, enabled: false });
  const plans = raw.plans.filter((p) => !p.hidden && p.usd > 0);
  const custom = raw.custom.hidden || !(raw.custom.perMonthUsd > 0) ? null : raw.custom;
  const methods = raw.methods.map((m) => ({ ...METHOD_META[m.id], ...m }));
  const discounts = {};
  for (const [k, d] of Object.entries(raw.discounts)) discounts[k] = d.pct;
  const links = {
    supportUser: raw.links.telegramUser,
    support: "https://t.me/" + raw.links.telegramUser,
    channel: raw.links.channel
  };
  // آخر سعر صرف محفوظ في قاعدة البيانات (يغني عن انتظار مواقع الصرف عند كل تشغيل)
  const f = r.fx && typeof r.fx === "object" ? r.fx : null;
  const fx = f && Number(f.egp) > 10 && Number(f.egp) < 1000 && Number(f.at) > 0 ? { egp: Number(f.egp), at: Number(f.at) } : null;
  return {
    version: Number(r.version) || 0,
    fx,
    raw,
    plans,
    custom,
    discounts,
    methods,
    activeMethods: methods.filter((m) => m.enabled),
    links,
    texts: raw.texts,
    planById: (id) => plans.find((p) => p.id === id) || null,
    methodById: (id) => methods.find((m) => m.id === id) || null,
    customPlan(months) {
      if (!custom) return null;
      const m = Number(months);
      if (!Number.isInteger(m) || m < custom.min || m > custom.max) return null;
      return { id: "custom", months: m, days: 30 * m, bonus: custom.bonus, usd: Math.round(custom.perMonthUsd * m * 100) / 100 };
    }
  };
}

// سعر الباقة بعد الخصم (بالدولار، لأقرب سنت)
export function priceFor(plan, discountPct) {
  const pct = Math.min(Math.max(Number(discountPct) || 0, 0), 90);
  return Math.round(plan.usd * (100 - pct)) / 100;
}

// المبلغ بعملة وسيلة الدفع. الجنيه يُقرَّب لأعلى حتى لا يقل عن السعر.
export function payAmount(method, usd, egpRate) {
  if (method.cur === "XTR") {
    // النجوم أعداد صحيحة: تُقرَّب لأعلى حتى لا تقل عن السعر
    const rate = Number.isInteger(method.rate) && method.rate >= 10 && method.rate <= 1000 ? method.rate : 100;
    const v = Math.max(1, Math.ceil(usd * rate - 1e-6));
    return { amount: v, cur: "XTR", text: `${v} ⭐` };
  }
  if (method.cur === "EGP") {
    const v = Math.max(1, Math.ceil(usd * (Number(egpRate) || CONFIG.fallbackEgp) - 1e-6));
    return { amount: v, cur: "EGP", text: `${v} EGP` };
  }
  const v = Math.round(usd * 100) / 100;
  const n = Number.isInteger(v) ? String(v) : v.toFixed(2);
  return { amount: v, cur: method.cur, text: method.cur === "USDT" ? `${n} USDT` : `$${n}` };
}

export function payLinkFor(method, amt) {
  if (!method.payLink) return "";
  if (/^https:\/\/(www\.)?paypal\.me\/[A-Za-z0-9_.-]+\/?$/i.test(method.payLink) && amt.cur === "USD") {
    return method.payLink.replace(/\/$/, "") + "/" + amt.amount + "USD";
  }
  return method.payLink;
}

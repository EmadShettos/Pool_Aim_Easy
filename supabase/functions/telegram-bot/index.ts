// Supabase Edge Function: بوت تليجرام Pool Aim Easy
// الأسرار (Edge Functions > Secrets): TELEGRAM_BOT_TOKEN، و BINANCE_API_KEY + BINANCE_API_SECRET (قراءة فقط) للتحقق التلقائي.
// الدفع بنجوم تليجرام لا يحتاج أي مفتاح إضافي.
// النشر بـ verify_jwt = false: الحماية بسرّ webhook مشتق من توكن البوت (يرسله تليجرام في كل طلب).
// بعد إضافة التوكن افتح مرة واحدة: <SUPABASE_URL>/functions/v1/telegram-bot?setup=1

import { createBot, handleRequest } from "./lib/bot.js";
import { createTelegram, createBinance, createDb } from "./lib/clients.js";

const env = (k: string) => (Deno.env.get(k) ?? "").trim();

function serviceKey(): string {
  try {
    const keys = JSON.parse(env("SUPABASE_SECRET_KEYS") || "{}");
    if (keys && typeof keys.default === "string" && keys.default) return keys.default;
  } catch (_) {
    // المفتاح القديم أدناه
  }
  return env("SUPABASE_SERVICE_ROLE_KEY");
}

const token = env("TELEGRAM_BOT_TOKEN");
const supabaseUrl = env("SUPABASE_URL");
const db = createDb({ url: supabaseUrl, key: serviceKey() });
const tg = createTelegram(token);
const binance = createBinance({ apiKey: env("BINANCE_API_KEY"), apiSecret: env("BINANCE_API_SECRET") });

// EdgeRuntime متاح في Supabase Edge Runtime: يُبقي المعالجة تعمل بعد الرد السريع على تليجرام
declare const EdgeRuntime: { waitUntil(p: Promise<unknown>): void } | undefined;
const waitUntil = (p: Promise<unknown>) => {
  if (typeof EdgeRuntime !== "undefined" && EdgeRuntime) EdgeRuntime.waitUntil(p);
};
const bot = createBot({ tg, db, binance, background: typeof EdgeRuntime !== "undefined" ? waitUntil : null });

Deno.serve((req) =>
  handleRequest(req, {
    token, supabaseUrl, bot, tg, db,
    binanceConfigured: binance.configured,
    waitUntil: typeof EdgeRuntime !== "undefined" ? waitUntil : null,
    region: env("SB_REGION")
  }).catch((e) => {
    console.error("request failed:", e && e.message ? e.message : e);
    return new Response(JSON.stringify({ ok: true }), { status: 200, headers: { "Content-Type": "application/json" } });
  })
);

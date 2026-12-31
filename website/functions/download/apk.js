// /download/apk => الرابط المباشر لملف APK الأحدث (ليحمّله التطبيق تلقائياً من MediaFire).
// التطبيق يتبع التحويل ويتحقق أن الملف APK حقيقي؛ وعند أي فشل هنا يرجع لمصدره الاحتياطي.
import { directLink } from "../../lib/mediafire.js";

const noStore = { "Cache-Control": "no-store", "Referrer-Policy": "no-referrer" };

export async function onRequestGet() {
  try {
    const url = await directLink();
    if (url) {
      return new Response(null, { status: 302, headers: { Location: url, ...noStore } });
    }
  } catch {
    // يسقط إلى 502 ليرجع التطبيق لمصدره الاحتياطي
  }
  return new Response("resolve_failed", { status: 502, headers: noStore });
}

export const onRequestHead = onRequestGet;

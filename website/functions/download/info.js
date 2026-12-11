// /download/info => اسم الملف وحجمه وتاريخ رفعه ورقم آخر إصدار (تعرضها بطاقة التحميل في الموقع)
import { latestFile } from "../../lib/mediafire.js";
import { latestAppVersion } from "../../lib/app-version.js";

export async function onRequestGet() {
  const [file, rel] = await Promise.all([latestFile(), latestAppVersion()]);
  const body = file ? { ok: true, name: file.name, sizeMB: file.sizeMB, date: file.date } : { ok: false };
  if (rel && rel.version) body.version = rel.version;
  return new Response(JSON.stringify(body), {
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff"
    }
  });
}

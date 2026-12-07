// /download => صفحة تحميل الملف داخل مجلد MediaFire مباشرة (أو صفحة المجلد إن تعذّر ذلك)
import { latestFile, FOLDER_URL } from "../../lib/mediafire.js";

const redirect = (to) =>
  new Response(null, {
    status: 302,
    headers: { Location: to, "Cache-Control": "no-store", "Referrer-Policy": "no-referrer" }
  });

export async function onRequestGet() {
  const file = await latestFile();
  return redirect(file ? file.url : FOLDER_URL);
}

export const onRequestHead = onRequestGet;

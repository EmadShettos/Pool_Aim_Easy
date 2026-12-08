// قاعدة البيانات التي تُقرأ منها السياسات (نفس المشروع والمفتاح العام الذي يستخدمه التطبيق).
// المفتاح العام (publishable) آمن للعرض: قواعد الحماية في قاعدة البيانات لا تسمح له إلا بقراءة السياسات.
export const SUPABASE_URL = "https://wnyzgcoakeoekgqcrubp.supabase.co";
export const SUPABASE_KEY = "sb_publishable_RudAFTL3yw6vkTmjPzwlSg_PnKx0AwZ";

const TIMEOUT_MS = 5000;

// يستدعي دالة عامة في قاعدة البيانات ويعيد النتيجة، أو null عند أي خطأ
export async function callRpc(fn, args = {}, fetchImpl = fetch) {
  const ctl = new AbortController();
  const timer = setTimeout(() => ctl.abort(), TIMEOUT_MS);
  try {
    const r = await fetchImpl(SUPABASE_URL + "/rest/v1/rpc/" + fn, {
      method: "POST",
      headers: {
        apikey: SUPABASE_KEY,
        Authorization: "Bearer " + SUPABASE_KEY,
        "Content-Type": "application/json",
        Accept: "application/json"
      },
      body: JSON.stringify(args),
      signal: ctl.signal
    });
    if (!r.ok) return null;
    return await r.json();
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}

package com.example.poolaim

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** حالة الجهاز كما يقرّرها الخادم. التطبيق يقرؤها فقط ولا يستطيع تغييرها. */
data class DeviceState(
    val deviceId: String,
    val userName: String,
    val isActive: Boolean = true,
    val isPremium: Boolean = false,
    val allowedFeatures: List<String> = emptyList(),
    val synced: Boolean = false,
    val lastError: String? = null
) {
    fun hasFeature(key: String): Boolean = isPremium || allowedFeatures.contains(key)
}

/**
 * الاتصال بـ Supabase عبر دوال RPC فقط (بدون مكتبات إضافية).
 * النبضة تعمل فقط وأحد أجزاء التطبيق ظاهر/يعمل (الشاشة الرئيسية أو القائمة العائمة)،
 * وتتوقف تماماً عند خروجها، فلا تستهلك البطارية في الخلفية.
 */
object DeviceRepository {
    private val main = Handler(Looper.getMainLooper())
    private val io: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "pool-aim-heartbeat").apply { isDaemon = true }
    }
    private val inFlight = AtomicBoolean(false)
    private val listeners = LinkedHashSet<(DeviceState) -> Unit>()
    private val holders = HashSet<String>()
    private var appCtx: Context? = null

    @Volatile var state: DeviceState? = null
        private set

    private const val PREFS = "pool_aim_device_state"

    private val tick = object : Runnable {
        override fun run() {
            sync(null)
            main.postDelayed(this, AppConfig.HEARTBEAT_INTERVAL_MS)
        }
    }

    fun init(ctx: Context): DeviceState {
        val app = ctx.applicationContext
        appCtx = app
        state?.let { return it }
        val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val features = runCatching {
            val a = JSONArray(sp.getString("features", "[]"))
            List(a.length()) { a.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
        val s = DeviceState(
            deviceId = DeviceIdentity.deviceId(app),
            userName = DeviceIdentity.userName(app),
            isActive = sp.getBoolean("active", true),
            isPremium = sp.getBoolean("premium", false),
            allowedFeatures = features
        )
        state = s
        return s
    }

    /** المستمع يُستدعى على الخيط الرئيسي. أزِله دائماً في onDestroy لتفادي تسريب الذاكرة. */
    fun addListener(l: (DeviceState) -> Unit) {
        listeners.add(l)
        state?.let(l)
    }

    fun removeListener(l: (DeviceState) -> Unit) {
        listeners.remove(l)
    }

    /** يبدأ النبضة لمالك معيّن (مثلاً "activity" أو "overlay"). */
    fun acquire(ctx: Context, owner: String) {
        init(ctx)
        val wasEmpty = holders.isEmpty()
        holders.add(owner)
        if (wasEmpty) {
            main.removeCallbacks(tick)
            main.post(tick)
        }
    }

    /** يوقف النبضة عندما لا يبقى أي مالك. */
    fun release(owner: String) {
        holders.remove(owner)
        if (holders.isEmpty()) main.removeCallbacks(tick)
    }

    /** يحفظ الاسم محلياً ثم في الخادم. onDone يُستدعى على الخيط الرئيسي. */
    fun updateUserName(ctx: Context, name: String, onDone: (Boolean) -> Unit) {
        val clean = DeviceIdentity.cleanName(name)
        DeviceIdentity.setUserName(ctx, clean)
        val cur = init(ctx)
        publish(cur.copy(userName = clean))
        if (!AppConfig.isSupabaseConfigured()) {
            onDone(false)
            return
        }
        io.execute {
            val ok = runCatching {
                val body = JSONObject().put("p_device_id", cur.deviceId).put("p_user_name", clean)
                rpc("device_set_name", body).trim() == "true"
            }.getOrDefault(false)
            main.post { onDone(ok) }
        }
    }

    fun refreshNow() = sync(null)

    private fun sync(nameOverride: String?) {
        val ctx = appCtx ?: return
        val cur = state ?: init(ctx)
        if (!AppConfig.isSupabaseConfigured()) return
        if (!inFlight.compareAndSet(false, true)) return
        io.execute {
            try {
                val body = JSONObject()
                    .put("p_device_id", cur.deviceId)
                    .put("p_platform", AppConfig.PLATFORM)
                    .put("p_app_version", "${BuildConfig.UPDATE_TAG}-${BuildConfig.BUILD_NUMBER}")
                val name = nameOverride ?: DeviceIdentity.userName(ctx)
                if (name.isNotBlank()) body.put("p_user_name", name) else body.put("p_user_name", JSONObject.NULL)
                val arr = JSONArray(rpc("device_heartbeat", body))
                if (arr.length() == 0) throw IOException("empty response")
                val o = arr.getJSONObject(0)
                val fa = o.optJSONArray("allowed_features") ?: JSONArray()
                val feats = List(fa.length()) { fa.optString(it) }.filter { it.isNotBlank() }
                val serverName = o.optString("user_name", "")
                val next = cur.copy(
                    userName = if (name.isNotBlank()) name else serverName,
                    isActive = o.optBoolean("is_active", true),
                    isPremium = o.optBoolean("is_premium", false),
                    allowedFeatures = feats,
                    synced = true,
                    lastError = null
                )
                if (name.isBlank() && serverName.isNotBlank()) DeviceIdentity.setUserName(ctx, serverName)
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean("active", next.isActive)
                    .putBoolean("premium", next.isPremium)
                    .putString("features", JSONArray(feats).toString())
                    .apply()
                main.post { publish(next) }
            } catch (e: Exception) {
                // انقطاع الإنترنت أو فشل الخادم: نُبقي آخر حالة معروفة ونعيد المحاولة في النبضة التالية
                main.post { publish((state ?: cur).copy(lastError = e.javaClass.simpleName)) }
            } finally {
                inFlight.set(false)
            }
        }
    }

    private fun publish(s: DeviceState) {
        state = s
        for (l in listeners.toList()) runCatching { l(s) }
    }

    @Throws(IOException::class)
    private fun rpc(fn: String, body: JSONObject): String {
        val url = URL(AppConfig.SUPABASE_URL.trimEnd('/') + "/rest/v1/rpc/" + fn)
        val c = url.openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = AppConfig.NETWORK_TIMEOUT_MS
            c.readTimeout = AppConfig.NETWORK_TIMEOUT_MS
            c.doOutput = true
            c.useCaches = false
            c.setRequestProperty("apikey", AppConfig.SUPABASE_ANON_KEY)
            c.setRequestProperty("Authorization", "Bearer " + AppConfig.SUPABASE_ANON_KEY)
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.setRequestProperty("Accept", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("HTTP $code")
            return text
        } finally {
            c.disconnect()
        }
    }
}

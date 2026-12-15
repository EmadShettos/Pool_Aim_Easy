package com.example.poolaim

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** حالة الجهاز كما يقرّرها الخادم. التطبيق يقرؤها فقط ولا يستطيع تغييرها. */
data class DeviceState(
    val deviceId: String,
    val publicId: Int = 0,
    val userName: String,
    val isActive: Boolean = true,
    val isPremium: Boolean = false,
    val premiumUntilMs: Long = 0L,
    val allowedFeatures: List<String> = emptyList(),
    /** true = المدير فتح ميزة «احترافي» مجاناً للجميع من لوحة التحكم */
    val proForAll: Boolean = false,
    /** فرق ساعة الخادم عن ساعة الهاتف؛ العداد يعتمد على وقت الخادم فلا يفيد تغيير ساعة الهاتف */
    val serverOffsetMs: Long = 0L,
    /** آخر إعلان من لوحة التحكم موجّه لهذا الجهاز (0 = لا يوجد) */
    val annId: Long = 0L,
    val annTitle: String = "",
    val annBody: String = "",
    val synced: Boolean = false,
    val lastError: String? = null
) {
    fun hasFeature(key: String): Boolean = isPremium || allowedFeatures.contains(key)

    /** الوقت الحالي حسب ساعة الخادم */
    fun serverNow(): Long = System.currentTimeMillis() + serverOffsetMs

    /** اشتراك شخصي ساري (مدة محددة) بغض النظر عن الفتح المجاني للجميع */
    fun hasOwnSubscription(now: Long = serverNow()): Boolean = premiumUntilMs > now

    /** Pro مفعّل فقط بسبب الفتح المجاني للجميع (لا يوجد اشتراك شخصي ساري) */
    fun isFreeForAllOnly(now: Long = serverNow()): Boolean = isPremium && proForAll && !hasOwnSubscription(now)

    /** المتبقي من الاشتراك بالملّي ثانية حسب وقت الخادم (0 = لا يوجد) */
    fun remainingMs(now: Long = serverNow()): Long = (premiumUntilMs - now).coerceAtLeast(0L)

    /** الرقم الظاهر للمستخدم (6 أرقام). قبل أول اتصال بالخادم يظهر ------ */
    fun shownId(): String = if (publicId in 100000..999999) publicId.toString() else "------"

    /** الأيام المتبقية في الاشتراك المؤقت (0 = لا يوجد). */
    fun daysLeft(now: Long = serverNow()): Int {
        if (premiumUntilMs <= now) return 0
        val day = 86_400_000L
        return ((premiumUntilMs - now + day - 1) / day).toInt()
    }
}

enum class NameResult { OK, TAKEN, INVALID, OFFLINE }

enum class RedeemStatus { OK, NOT_FOUND, USED, INVALID, LOCKED, INACTIVE, NO_DEVICE, OFFLINE }

data class RedeemResult(val status: RedeemStatus, val daysAdded: Int = 0, val premiumUntilMs: Long = 0L)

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
    private val redeemBusy = AtomicBoolean(false)
    private val listeners = LinkedHashSet<(DeviceState) -> Unit>()
    private val holders = HashSet<String>()
    private var appCtx: Context? = null

    @Volatile var state: DeviceState? = null
        private set

    internal const val PREFS = "pool_aim_device_state"

    /** نفس قاعدة الخادم: 3 إلى 20 حرفاً، حروف إنجليزية أو عربية أو أرقام أو _ . - ومسافة */
    private val NAME_RULE = Regex("^[A-Za-z0-9\\u0621-\\u064A\\u0660-\\u0669_ .-]{3,20}$")

    private val tick = object : Runnable {
        override fun run() {
            val ctx = appCtx
            if (ctx == null || screenOn(ctx)) sync()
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
            publicId = sp.getInt("public_id", 0),
            userName = DeviceIdentity.userName(app),
            isActive = sp.getBoolean("active", true),
            isPremium = sp.getBoolean("premium", false),
            premiumUntilMs = sp.getLong("premium_until", 0L),
            allowedFeatures = features,
            proForAll = sp.getBoolean("pro_for_all", false),
            serverOffsetMs = sp.getLong("server_offset", 0L),
            annId = sp.getLong("ann_id", 0L),
            annTitle = sp.getString("ann_title", "") ?: "",
            annBody = sp.getString("ann_body", "") ?: ""
        )
        state = s
        return s
    }

    /** المستمع يُستدعى على الخيط الرئيسي. أزِله دائماً في onStop/onDestroy لتفادي تسريب الذاكرة. */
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

    fun normalizeName(name: String): String =
        name.replace(Regex("\\s+"), " ").trim()

    fun isValidName(name: String): Boolean = NAME_RULE.matches(normalizeName(name))

    /**
     * يطلب حجز الاسم في الخادم. لا يُحفظ الاسم إلا إذا قبله الخادم (غير مكرر).
     * onDone يُستدعى على الخيط الرئيسي.
     */
    fun updateUserName(ctx: Context, name: String, onDone: (NameResult) -> Unit) {
        val clean = normalizeName(name)
        if (!isValidName(clean)) {
            onDone(NameResult.INVALID)
            return
        }
        val cur = init(ctx)
        if (!AppConfig.isSupabaseConfigured()) {
            onDone(NameResult.OFFLINE)
            return
        }
        io.execute {
            val result = try {
                val body = JSONObject().put("p_device_id", cur.deviceId).put("p_user_name", clean)
                when (rpc("device_set_name", body).trim().trim('"')) {
                    "ok" -> NameResult.OK
                    "taken" -> NameResult.TAKEN
                    "invalid" -> NameResult.INVALID
                    else -> NameResult.OFFLINE
                }
            } catch (e: Exception) {
                NameResult.OFFLINE
            }
            if (result == NameResult.OK) DeviceIdentity.setUserName(ctx, clean)
            main.post {
                if (result == NameResult.OK) publish((state ?: cur).copy(userName = clean))
                onDone(result)
            }
        }
    }

    /** تفعيل مفتاح اشتراك (16 خانة). onDone يُستدعى على الخيط الرئيسي. */
    fun redeemKey(ctx: Context, code: String, onDone: (RedeemResult) -> Unit) {
        val clean = code.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
        if (clean.length != 16) {
            onDone(RedeemResult(RedeemStatus.INVALID))
            return
        }
        val cur = init(ctx)
        if (!AppConfig.isSupabaseConfigured()) {
            onDone(RedeemResult(RedeemStatus.OFFLINE))
            return
        }
        // منع الضغط المتكرر: طلب واحد فقط في نفس الوقت
        if (!redeemBusy.compareAndSet(false, true)) return
        io.execute {
            val result = try {
                val body = JSONObject().put("p_device_id", cur.deviceId).put("p_code", clean)
                val arr = JSONArray(rpc("redeem_key", body))
                if (arr.length() == 0) throw IOException("empty response")
                val o = arr.getJSONObject(0)
                val st = when (o.optString("status")) {
                    "ok" -> RedeemStatus.OK
                    "not_found" -> RedeemStatus.NOT_FOUND
                    "used" -> RedeemStatus.USED
                    "invalid" -> RedeemStatus.INVALID
                    "locked" -> RedeemStatus.LOCKED
                    "inactive" -> RedeemStatus.INACTIVE
                    "no_device" -> RedeemStatus.NO_DEVICE
                    else -> RedeemStatus.OFFLINE
                }
                RedeemResult(st, o.optInt("days_added", 0), parseTime(o.opt("premium_until")))
            } catch (e: Exception) {
                RedeemResult(RedeemStatus.OFFLINE)
            } finally {
                redeemBusy.set(false)
            }
            main.post {
                onDone(result)
                // الخادم هو مصدر الحقيقة: نحدّث الحالة منه مباشرة بعد التفعيل
                if (result.status == RedeemStatus.OK || result.status == RedeemStatus.NO_DEVICE) sync()
            }
        }
    }

    fun refreshNow() = sync()

    private fun parseTime(v: Any?): Long {
        if (v == null || v == JSONObject.NULL) return 0L
        val s = v.toString()
        if (s.isBlank() || s == "null") return 0L
        return runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(s.replace(" ", "T")).toInstant().toEpochMilli() }
            .getOrDefault(0L)
    }

    private fun sync() {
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
                val t0 = System.currentTimeMillis()
                val arr = JSONArray(rpc("device_heartbeat", body))
                val t1 = System.currentTimeMillis()
                if (arr.length() == 0) throw IOException("empty response")
                val o = arr.getJSONObject(0)
                val serverMs = parseTime(o.opt("server_time"))
                val offset = if (serverMs > 0L) serverMs - (t0 + t1) / 2 else (state ?: cur).serverOffsetMs
                val fa = o.optJSONArray("allowed_features") ?: JSONArray()
                val feats = List(fa.length()) { fa.optString(it) }.filter { it.isNotBlank() }
                val serverName = str(o, "user_name")
                val annId = if (o.isNull("ann_id")) 0L else o.optLong("ann_id", 0L)
                val annTitle = if (annId > 0L) str(o, "ann_title").take(80) else ""
                val annBody = if (annId > 0L) str(o, "ann_body").take(600) else ""
                val latest = state ?: cur
                val next = latest.copy(
                    publicId = o.optInt("public_id", latest.publicId),
                    userName = serverName,
                    isActive = o.optBoolean("is_active", true),
                    isPremium = o.optBoolean("is_premium", false),
                    premiumUntilMs = parseTime(o.opt("premium_until")),
                    allowedFeatures = feats,
                    proForAll = o.optBoolean("pro_for_all", false),
                    serverOffsetMs = offset,
                    annId = if (annTitle.isBlank()) 0L else annId,
                    annTitle = annTitle,
                    annBody = annBody,
                    synced = true,
                    lastError = null
                )
                // الاسم المعتمد هو المحفوظ في الخادم فقط
                DeviceIdentity.setUserName(ctx, serverName)
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putInt("public_id", next.publicId)
                    .putBoolean("active", next.isActive)
                    .putBoolean("premium", next.isPremium)
                    .putLong("premium_until", next.premiumUntilMs)
                    .putString("features", JSONArray(feats).toString())
                    .putBoolean("pro_for_all", next.proForAll)
                    .putLong("server_offset", next.serverOffsetMs)
                    .putLong("ann_id", next.annId)
                    .putString("ann_title", next.annTitle)
                    .putString("ann_body", next.annBody)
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

    /** قيمة نصية من JSON؛ null من الخادم = نص فارغ (optString يعيد "null" حرفياً). */
    private fun str(o: JSONObject, key: String): String =
        if (o.isNull(key)) "" else o.optString(key, "")

    /** الشاشة مطفأة: لا داعي للاتصال (توفير البطارية). يُستأنف تلقائياً في النبضة التالية بعد التشغيل. */
    private fun screenOn(ctx: Context): Boolean =
        (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true

    private fun publish(s: DeviceState) {
        state = s
        for (l in listeners.toList()) runCatching { l(s) }
    }

    @Throws(IOException::class)
    internal fun rpc(fn: String, body: JSONObject): String {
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

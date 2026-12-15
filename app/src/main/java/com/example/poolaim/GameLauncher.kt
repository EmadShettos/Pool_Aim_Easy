package com.example.poolaim

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * زر اللعبة في الشاشة الرئيسية («الألعاب المدعومة»).
 *
 * - أيقونة اللعبة واسمها ورقم إصدارها تُقرأ من اللعبة المثبتة على هاتف المستخدم نفسه
 *   (لا نضع أي صورة أو شعار للعبة داخل تطبيقنا).
 * - قائمة الإصدارات المدعومة يحددها المدير من البوت (⚙️ ← 🎮 الألعاب المدعومة) وتُقرأ من الخادم
 *   (get_supported_games)، وتُحفظ محلياً لتعمل بدون إنترنت بآخر قائمة معروفة.
 * - الزر يكون مطفأً إذا: اللعبة غير مثبتة، أو أوقفها المدير، أو إصدارها غير مدعوم، أو لا يوجد اشتراك.
 */
object GameLauncher {
    const val GAME_ID = "8bp"
    const val GAME_NAME = "8 Ball Pool"
    const val GAME_PACKAGE = "com.miniclip.eightballpool"

    private const val PREFS_KEY = "games_cfg"
    private const val PREFS_AT = "games_cfg_at"
    /** عمر القائمة المحفوظة قبل إعادة السؤال: قصير حتى يصل تعديل المدير خلال ثوانٍ */
    const val FRESH_MS = 15_000L

    enum class State { READY, NOT_INSTALLED, NO_CONFIG, DISABLED, UNSUPPORTED, NO_SUBSCRIPTION, SUSPENDED, UPDATE_REQUIRED }

    data class Status(
        val state: State,
        val installedVersion: String?,
        val icon: Drawable?,
        val supported: List<String>
    )

    data class Config(val enabled: Boolean, val versions: List<String>)

    private val io = Executors.newSingleThreadExecutor()
    private val inFlight = AtomicBoolean(false)

    // ---------- اللعبة المثبتة ----------

    fun installedVersion(ctx: Context): String? = try {
        val pm = ctx.packageManager
        val info = if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageInfo(GAME_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(GAME_PACKAGE, 0)
        }
        info.versionName?.trim()?.take(32) ?: ""
    } catch (e: PackageManager.NameNotFoundException) {
        null
    } catch (e: Exception) {
        null
    }

    fun gameIcon(ctx: Context): Drawable? = try {
        ctx.packageManager.getApplicationIcon(GAME_PACKAGE)
    } catch (e: Exception) {
        null
    }

    /** يفتح اللعبة. يعيد false إذا تعذر فتحها. */
    fun launchGame(ctx: Context): Boolean {
        val intent = ctx.packageManager.getLaunchIntentForPackage(GAME_PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { ctx.startActivity(intent) }.isSuccess
    }

    /** يفتح صفحة اللعبة في المتجر لتثبيتها أو تحديثها. */
    fun openStore(ctx: Context): Boolean {
        val tries = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$GAME_PACKAGE")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$GAME_PACKAGE"))
        )
        for (i in tries) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { ctx.startActivity(i) }.isSuccess) return true
        }
        return false
    }

    // ---------- مطابقة الإصدار ----------

    /**
     * 56.36.3 = هذا الإصدار فقط • 56.* أو 56.36.* = أي إصدار يبدأ بذلك • * = أي إصدار.
     * تُقارن الأجزاء كأرقام (56.036 = 56.36) ويُتجاهل أي لاحقة غير رقمية (مثل -beta).
     */
    fun versionMatches(pattern: String, version: String): Boolean {
        val p = pattern.trim()
        if (p == "*") return true
        val v = version.trim().split('.').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() }
        val parts = p.split('.')
        for (i in parts.indices) {
            if (parts[i] == "*") return true
            val want = parts[i].toIntOrNull() ?: return false
            if (i >= v.size || v[i] != want) return false
        }
        return v.size == parts.size
    }

    fun isSupported(cfg: Config, version: String): Boolean =
        cfg.versions.any { versionMatches(it, version) }

    // ---------- إعدادات الخادم ----------

    fun cachedConfig(ctx: Context): Config? {
        val raw = ctx.getSharedPreferences(DeviceRepository.PREFS, Context.MODE_PRIVATE).getString(PREFS_KEY, null) ?: return null
        return parse(raw)
    }

    private fun parse(raw: String): Config? = try {
        val arr = JSONArray(raw)
        var out: Config? = null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != GAME_ID) continue
            val va = o.optJSONArray("versions") ?: JSONArray()
            val list = List(va.length()) { va.optString(it).trim() }
                .filter { it.isNotEmpty() && it.length <= 24 }
                .take(20)
            out = Config(enabled = o.optBoolean("enabled", false), versions = list)
        }
        out
    } catch (e: Exception) {
        null
    }

    fun isStale(ctx: Context): Boolean {
        val sp = ctx.getSharedPreferences(DeviceRepository.PREFS, Context.MODE_PRIVATE)
        val age = System.currentTimeMillis() - sp.getLong(PREFS_AT, 0L)
        return !sp.contains(PREFS_KEY) || age !in 0 until FRESH_MS
    }

    /** يحدّث القائمة من الخادم إن كانت أقدم من 15 ثانية أو عند الطلب. onDone على خيط خلفي (true = تغيّرت). */
    fun refresh(ctx: Context, force: Boolean = false, onDone: (Boolean) -> Unit = {}) {
        val app = ctx.applicationContext
        val sp = app.getSharedPreferences(DeviceRepository.PREFS, Context.MODE_PRIVATE)
        val age = System.currentTimeMillis() - sp.getLong(PREFS_AT, 0L)
        if (!force && age in 0 until FRESH_MS && sp.contains(PREFS_KEY)) return
        if (!inFlight.compareAndSet(false, true)) { runCatching { onDone(false) }; return }
        io.execute {
            var changed = false
            try {
                val raw = DeviceRepository.rpc("get_supported_games", JSONObject())
                if (parse(raw) != null) {
                    changed = sp.getString(PREFS_KEY, null) != raw
                    sp.edit().putString(PREFS_KEY, raw).putLong(PREFS_AT, System.currentTimeMillis()).apply()
                }
            } catch (e: Exception) {
                // بدون إنترنت: نبقي آخر قائمة معروفة
            } finally {
                inFlight.set(false)
            }
            runCatching { onDone(changed) }
        }
    }

    // ---------- حالة الزر ----------

    fun status(ctx: Context, s: DeviceState?, updateRequired: Boolean): Status {
        val version = installedVersion(ctx)
        val cfg = cachedConfig(ctx)
        val icon = if (version != null) gameIcon(ctx) else null
        val supported = cfg?.versions ?: emptyList()
        val state = when {
            version == null -> State.NOT_INSTALLED
            updateRequired -> State.UPDATE_REQUIRED
            cfg == null -> State.NO_CONFIG
            !cfg.enabled -> State.DISABLED
            !isSupported(cfg, version) -> State.UNSUPPORTED
            s != null && !s.isActive -> State.SUSPENDED
            s == null || !s.hasFeature(OverlayService.PRO_FEATURE) -> State.NO_SUBSCRIPTION
            else -> State.READY
        }
        return Status(state, version, icon, supported)
    }
}

package com.example.poolaim

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import java.security.MessageDigest
import java.util.UUID

/**
 * معرّف ثابت للجهاز بصيغة XXXX-XXXX-XXXX-XXXX.
 * يُحسب من ANDROID_ID + ملح ثابت عبر SHA-256، فيعطي القيمة نفسها بعد حذف التطبيق
 * وإعادة تثبيته أو مسح بياناته (ما دام التطبيق موقّعاً بالمفتاح نفسه).
 */
object DeviceIdentity {
    private const val PREFS = "pool_aim_identity"
    private const val KEY_ID = "device_id"
    private const val KEY_NAME = "user_name"
    private val FORMAT = Regex("^[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$")

    @Volatile private var cached: String? = null

    fun deviceId(ctx: Context): String {
        cached?.let { return it }
        val id = compute(ctx)
        cached = id
        val sp = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (sp.getString(KEY_ID, null) != id) sp.edit().putString(KEY_ID, id).apply()
        return id
    }

    @SuppressLint("HardwareIds")
    private fun compute(ctx: Context): String {
        val raw = runCatching {
            Settings.Secure.getString(ctx.applicationContext.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()
        val source = if (raw.isNullOrBlank() || raw == "9774d56d682e549c") {
            // حالة نادرة جداً: ANDROID_ID غير متاح. نستخدم معرّفاً محفوظاً محلياً كبديل.
            val sp = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            sp.getString("fallback_seed", null) ?: UUID.randomUUID().toString().also {
                sp.edit().putString("fallback_seed", it).apply()
            }
        } else raw
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((AppConfig.DEVICE_ID_SALT + ":" + source).toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02X".format(it) }.substring(0, 16)
        val id = hex.chunked(4).joinToString("-")
        check(FORMAT.matches(id))
        return id
    }

    fun userName(ctx: Context): String =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NAME, "") ?: ""

    fun setUserName(ctx: Context, name: String) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_NAME, cleanName(name)).apply()
    }

    fun cleanName(name: String): String =
        name.replace(Regex("[\\r\\n\\t]"), " ").trim().take(40)
}

package com.example.poolaim

import android.content.Context
import android.view.WindowManager

/**
 * حماية نوافذ التطبيق العائمة من لقطات الشاشة وتسجيل الشاشة وبث الشاشة (Cast).
 * تعتمد على FLAG_SECURE الرسمي في Android: النظام نفسه يستبعد محتوى النافذة من أي التقاط.
 * الإعداد محفوظ محلياً ومفعّل افتراضياً، ويمكن إيقافه من القائمة العائمة.
 */
object CapturePrivacy {
    const val KEY = "capture_protect"

    fun isEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(Lang.PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(Lang.PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    }

    /** يضيف أو يزيل FLAG_SECURE من خصائص النافذة. يعيد true إذا تغيّرت الخصائص. */
    fun apply(lp: WindowManager.LayoutParams, on: Boolean): Boolean {
        val before = lp.flags
        lp.flags = if (on) {
            lp.flags or WindowManager.LayoutParams.FLAG_SECURE
        } else {
            lp.flags and WindowManager.LayoutParams.FLAG_SECURE.inv()
        }
        return lp.flags != before
    }

    fun apply(ctx: Context, lp: WindowManager.LayoutParams): Boolean = apply(lp, isEnabled(ctx))
}

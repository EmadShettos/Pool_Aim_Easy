package com.example.poolaim

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.graphics.PathMeasure
import android.os.Handler
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * إصبع التسديد التلقائي على طاولة التدريب. إذن اختياري (إمكانية الوصول) يفعّله المستخدم بنفسه من إعدادات الهاتف.
 *
 * يُستخدم لشيئين: تنفيذ حركات AutoShot على طاولة التدريب، وضغط أزرار القوائم وإغلاق الإعلانات في «دخول تلقائي» (QueueControl).
 * لا يطلب أي أحداث ولا يقرأ محتوى الشاشة (canRetrieveWindowContent=false)، ولا يتحرك إلا بطلب من ChetoService أثناء عملها.
 */
class PracticeHands : AccessibilityService() {

    companion object {
        /** الخدمة العاملة الآن، أو null إن لم يُفعَّل الإذن */
        @Volatile
        var live: PracticeHands? = null
            private set

        /** يُستدعى لحظة بدء الخدمة (فُعّل الإذن الآن، أو أعادها الهاتف) */
        @Volatile
        var onLive: (() -> Unit)? = null

        /**
         * الإذن مفعّل في إعدادات الهاتف لكن خدمته لا تعمل: أغلق الهاتف التطبيق ولم يُعدها. لا يصلحه إلا إطفاؤه وتشغيله (انظر KeepAlive).
         * أول ثوانٍ من فتح التطبيق لا تُحسب: الهاتف يعيد الخدمة وقتها
         */
        fun isStopped(ctx: Context): Boolean =
            live == null && SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() > 4000L && isEnabled(ctx)

        /** هل فعّل المستخدم الإذن من إعدادات الهاتف؟ (قد تكون خدمته متوقفة: isStopped) */
        fun isEnabled(ctx: Context): Boolean {
            if (live != null) return true
            val me = ComponentName(ctx, PracticeHands::class.java)
            val on = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return on.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        live = this
        onLive?.invoke()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        // نسخة قديمة تُغلق متأخرة لا تُطفئ النسخة العاملة
        if (live === this) live = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (live === this) live = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) { }

    override fun onInterrupt() { }

    /** زر الرجوع في الهاتف نفسه. للإعلانات أثناء الدخول التلقائي (QueueControl) */
    fun back(): Boolean = runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)

    // آخر حركة ما زال إصبعها على الشاشة، وموضع نهايتها كما يحسبه النظام (التكملة تُرفض إن لم تبدأ منه تماماً)
    private var held: GestureDescription.StrokeDescription? = null
    private val heldAt = FloatArray(2)

    /**
     * يمر على النقاط (بكسلات الشاشة) خلال ms. first: لمسة جديدة. more: يبقى الإصبع على الشاشة. done يُستدعى على h.
     * ترجع false إن رُفضت الحركة ولم تبدأ.
     */
    fun stroke(xs: FloatArray, ys: FloatArray, ms: Long, first: Boolean, more: Boolean, h: Handler, done: (Boolean) -> Unit): Boolean {
        val prev = held
        if (xs.isEmpty() || (!first && prev == null)) return false
        val p = Path()
        if (first) p.moveTo(xs[0].coerceAtLeast(0f), ys[0].coerceAtLeast(0f)) else p.moveTo(heldAt[0], heldAt[1])
        for (i in 1 until xs.size) p.lineTo(xs[i].coerceAtLeast(0f), ys[i].coerceAtLeast(0f))
        val s = runCatching {
            if (first) GestureDescription.StrokeDescription(p, 0L, ms.coerceAtLeast(1L), more)
            else prev!!.continueStroke(p, 0L, ms.coerceAtLeast(1L), more)
        }.getOrNull() ?: return false
        val m = PathMeasure(p, false)
        // النظام يرفض تكملة لا يتحرك فيها الإصبع: هو باقٍ على الشاشة أصلاً، فننتظر الوقت نفسه
        if (!first && more && m.length <= 0f) { h.postDelayed({ done(true) }, ms); return true }
        if (m.length > 0f) m.getPosTan(m.length, heldAt, null) else if (first) { heldAt[0] = xs[0].coerceAtLeast(0f); heldAt[1] = ys[0].coerceAtLeast(0f) }
        held = if (more) s else null
        val cb = object : GestureResultCallback() {
            override fun onCompleted(g: GestureDescription?) { done(true) }
            override fun onCancelled(g: GestureDescription?) { held = null; done(false) }
        }
        val ok = runCatching { dispatchGesture(GestureDescription.Builder().addStroke(s).build(), cb, h) }.getOrDefault(false)
        if (!ok) held = null
        return ok
    }
}

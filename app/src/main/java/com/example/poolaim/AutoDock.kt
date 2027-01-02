package com.example.poolaim

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * أيقونتا التلقائي فوق اللعبة في نافذة واحدة ملتصقتين: مفتاح «الدخول التلقائي» في الأعلى، وتحته مباشرة «تسديد تلقائي» ▶.
 * تظهر كل واحدة إن اختارها المستخدم من القائمة، وتُسحبان معاً.
 */
class AutoDock(private val ctx: Context, private val wm: WindowManager, private val size: () -> Point, private val onQueue: () -> Unit, private val onShot: () -> Unit) {
    private companion object {
        const val PREFS = "pool_aim"
        /** مكان الأيقونتين كنسبة من الشاشة (المفتاح نفسه من النسخ السابقة) */
        const val X = "cheto_suggest_x"
        const val Y = "cheto_suggest_y"
    }

    private val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun dp(v: Float): Int = (v * ctx.resources.displayMetrics.density).roundToInt()

    private var root: LinearLayout? = null
    private var lp: WindowManager.LayoutParams? = null
    private val queue = Toggle(ctx)
    private val shot = SuggestButton(ctx)
    private var showQueue = false
    private var showShot = false
    /** مكان أيقونة شيتو (نسبة ارتفاعها، وهل هي يميناً): المكان الافتراضي لا يقع فوقها */
    var avoid: () -> Pair<Boolean, Float> = { false to 0f }

    val view: View? get() = root
    var queueOn: Boolean get() = queue.on; set(v) { queue.on = v }
    var shotOn: Boolean get() = shot.on; set(v) { shot.on = v }

    private fun height() = (if (showQueue) dp(38f) else 0) + (if (showShot) dp(46f) else 0)

    fun show(q: Boolean, s: Boolean) {
        showQueue = q; showShot = s
        if (!q && !s) { remove(); return }
        if (root == null) add()
        val r = root ?: return
        (queue.parent as? View)?.visibility = if (q) View.VISIBLE else View.GONE
        shot.visibility = if (s) View.VISIBLE else View.GONE
        // إطار واحد حولهما حين تجتمعان
        r.background = if (q) GradientDrawable().apply { cornerRadius = dp(23f).toFloat(); setColor(0xD9111827.toInt()) } else null
        place()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun add() {
        val isAr = Lang.isAr(ctx)
        queue.contentDescription = if (isAr) "الدخول التلقائي للطاولات" else "Auto table entry"
        shot.contentDescription = if (isAr) "تسديد تلقائي" else "Auto shot"
        (queue.parent as? FrameLayout)?.removeView(queue)
        (shot.parent as? LinearLayout)?.removeView(shot)
        // مساحة لمس أكبر من المفتاح المرسوم
        val cell = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(46f), dp(38f))
            addView(queue, FrameLayout.LayoutParams(dp(38f), dp(22f), Gravity.CENTER))
        }
        val r = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(cell); addView(shot, LinearLayout.LayoutParams(dp(46f), dp(46f)))
        }
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT
        ).apply { title = "ChetoAuto"; gravity = Gravity.TOP or Gravity.START }
        queue.setOnClickListener { onQueue() }
        shot.setOnClickListener { onShot() }
        // اللمس على المفتاح نفسه يصل إليه قبل مساحته: المستمع نفسه على الاثنين
        val q = drag(queue)
        cell.setOnTouchListener(q); queue.setOnTouchListener(q); shot.setOnTouchListener(drag(shot))
        runCatching { wm.addView(r, p) }.onSuccess { root = r; lp = p }
    }

    /** السحب من أي من الأيقونتين يحرّكهما معاً، والضغط بلا سحب يشغّل صاحبتها */
    private fun drag(target: View): View.OnTouchListener {
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        return View.OnTouchListener { _, e ->
            val p = lp ?: return@OnTouchListener false
            val real = size()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!moved && hypot(dx, dy) > dp(8f)) moved = true
                    if (moved) {
                        p.x = (startX + dx.roundToInt()).coerceIn(0, (real.x - dp(46f)).coerceAtLeast(0))
                        p.y = (startY + dy.roundToInt()).coerceIn(0, (real.y - height()).coerceAtLeast(0))
                        runCatching { wm.updateViewLayout(root, p) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // المحفوظ مكان ▶ نفسها، فلا تتحرك حين يظهر المفتاح فوقها أو يختفي
                    if (moved) sp.edit().putFloat(X, p.x.toFloat() / (real.x - dp(46f)).coerceAtLeast(1)).putFloat(Y, (p.y + (if (showQueue) dp(38f) else 0)).toFloat() / (real.y - dp(46f)).coerceAtLeast(1)).apply()
                    else if (e.actionMasked == MotionEvent.ACTION_UP) target.performClick()
                }
            }
            true
        }
    }

    /** إعلان مفتوح: تبتعدان عن أركان الشاشة حيث أزرار إغلاقه، ولا يتغير المكان المحفوظ */
    var aside = false
        set(v) { if (field != v) { field = v; place() } }

    /** مكانهما كنسبة من الشاشة (يبقى صحيحاً بعد التدوير). الافتراضي: أسفل اليمين */
    fun place() {
        val p = lp ?: return
        val real = size(); val (right, yf) = avoid()
        p.x = (sp.getFloat(X, 1f).coerceIn(0f, 1f) * (real.x - dp(46f)).coerceAtLeast(0)).roundToInt()
        // قبل أن يحركهما المستخدم: لا تقعان فوق أيقونة شيتو إن كانت أسفل اليمين أيضاً
        val first = if (right && kotlin.math.abs(yf - 0.76f) < 0.17f) yf - 0.18f else 0.76f
        val y = (sp.getFloat(Y, first).coerceIn(0f, 1f) * (real.y - dp(46f)).coerceAtLeast(0)).roundToInt() - (if (showQueue) dp(38f) else 0)
        p.y = y.coerceIn(0, (real.y - height()).coerceAtLeast(0))
        if (aside) p.y = p.y.coerceAtLeast((real.y * 0.32f).roundToInt()).coerceAtMost((real.y - height()).coerceAtLeast(0))
        root?.let { v -> if (v.isAttachedToWindow) runCatching { wm.updateViewLayout(v, p) } }
    }

    /** المستطيل الذي تغطيانه الآن ببكسلات الشاشة: يسار، أعلى، يمين، أسفل. null = لا أيقونة */
    fun bounds(): IntArray? { val p = lp ?: return null; return intArrayOf(p.x, p.y, p.x + dp(46f), p.y + height()) }

    fun remove() { root?.let { v -> runCatching { wm.removeView(v) } }; root = null; lp = null }
}

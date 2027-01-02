package com.example.poolaim

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** ألوان القائمة العائمة وأيقوناتها */
object MenuColors {
    const val PANEL = 0xF5131624.toInt()
    const val RAIL = 0xF50D101B.toInt()
    const val HEAD = 0xFF0D101B.toInt()
    const val ROW = 0xFF1E2235.toInt()
    const val CELL = 0xFF2A2F47.toInt()
    const val ACCENT = 0xFF8B5CF6.toInt()
    const val ACCENT_SOFT = 0xFFC4B5FD.toInt()
    /** يعمل الآن */
    const val ON = 0xFFFDE047.toInt()
    const val OFF = 0xFF565D75.toInt()
    const val TEXT = 0xFFF3F4F6.toInt()
    const val DIM = 0xFF9CA3AF.toInt()
    const val WARN = 0xFFFDE68A.toInt()
    const val INFO = 0xFFA7F3D0.toInt()
}

/** مفتاح: يعمل = أصفر ودائرته يساراً، متوقف = مطفأ ودائرته يميناً */
class Toggle(ctx: Context) : View(ctx) {
    var on = false
        set(v) { if (field != v) { field = v; invalidate() } }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val r = RectF()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val bh = min(h, w * 0.56f); val bw = bh / 0.56f
        if (bh <= 0f) return
        val x = (w - bw) / 2f; val y = (h - bh) / 2f
        r.set(x, y, x + bw, y + bh)
        fill.color = if (on) MenuColors.ON else MenuColors.OFF
        c.drawRoundRect(r, bh / 2f, bh / 2f, fill)
        fill.color = if (on) 0xFF1F2937.toInt() else 0xFF2B3044.toInt()
        c.drawCircle(if (on) x + bh / 2f else x + bw - bh / 2f, y + bh / 2f, bh * 0.40f, fill)
    }
}

/** أيقونات عمود القائمة، مرسومة بخطوط */
class RailIcon(ctx: Context, private val kind: Kind) : View(ctx) {
    /** AIM الخطوط والاقتراح، AUTO التلقائي، POWER إيقاف شيتو، CLOSE إغلاق القائمة */
    enum class Kind { AIM, AUTO, POWER, CLOSE }

    var lit = false
        set(v) { field = v; (background as? GradientDrawable)?.setColor(if (v) MenuColors.CELL else Color.TRANSPARENT); invalidate() }

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val p = Path()
    private val r = RectF()

    init { background = GradientDrawable().apply { cornerRadius = 12f * ctx.resources.displayMetrics.density; setColor(Color.TRANSPARENT) } }

    override fun onDraw(c: Canvas) {
        val s = min(width, height) * 0.50f; if (s <= 0f) return
        val x = width / 2f; val y = height / 2f
        val col = when (kind) { Kind.POWER -> 0xFFF87171.toInt(); Kind.CLOSE -> MenuColors.TEXT; else -> if (lit) MenuColors.ON else MenuColors.ACCENT_SOFT }
        line.color = col; fill.color = col; line.strokeWidth = s * 0.10f
        fun px(v: Float) = x + v * s
        fun py(v: Float) = y + v * s
        p.reset()
        when (kind) {
            // كرة، وخط متقطع، ودائرة الهدف
            Kind.AIM -> {
                c.drawCircle(px(-0.34f), py(0.34f), s * 0.18f, fill)
                for (k in 0..1) { val a = -0.13f + k * 0.17f; c.drawLine(px(a), py(-a), px(a + 0.05f), py(-a - 0.05f), line) }
                c.drawCircle(px(0.28f), py(-0.28f), s * 0.24f, line)
                c.drawCircle(px(0.28f), py(-0.28f), s * 0.07f, fill)
            }
            // ▶ داخل سهمين يدوران: يعيد وحده
            Kind.AUTO -> {
                r.set(px(-0.46f), py(-0.46f), px(0.46f), py(0.46f))
                for (k in 0..1) {
                    c.drawArc(r, -60f + 180f * k, 115f, false, line)
                    // رأس السهم على اتجاه الدوران
                    val e = Math.toRadians(55.0 + 180.0 * k); val ca = cos(e).toFloat(); val sa = sin(e).toFloat()
                    p.moveTo(px(0.46f * ca - 0.24f * sa), py(0.46f * sa + 0.24f * ca)); p.lineTo(px(0.62f * ca), py(0.62f * sa)); p.lineTo(px(0.30f * ca), py(0.30f * sa)); p.close()
                }
                p.moveTo(px(-0.13f), py(-0.21f)); p.lineTo(px(0.23f), py(0f)); p.lineTo(px(-0.13f), py(0.21f)); p.close()
                c.drawPath(p, fill)
            }
            Kind.POWER -> { r.set(px(-0.38f), py(-0.34f), px(0.38f), py(0.42f)); c.drawArc(r, -50f, 280f, false, line); c.drawLine(px(0f), py(-0.50f), px(0f), py(-0.05f), line) }
            Kind.CLOSE -> { c.drawLine(px(-0.28f), py(-0.28f), px(0.28f), py(0.28f), line); c.drawLine(px(0.28f), py(-0.28f), px(-0.28f), py(0.28f), line) }
        }
    }
}

/** قطع القائمة: أسطر بمفاتيح، اختيارات، أزرار − و +، وخانات */
class MenuKit(val ctx: Context, val isAr: Boolean) {
    fun dp(v: Float): Int = (v * ctx.resources.displayMetrics.density).roundToInt()
    fun t(ar: String, en: String) = if (isAr) ar else en

    private fun box(color: Int, r: Float) = GradientDrawable().apply { cornerRadius = dp(r).toFloat(); setColor(color) }
    private fun wide(top: Float = 6f) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }

    fun text(s: String, size: Float = 14f, color: Int = MenuColors.TEXT, bold: Boolean = false): TextView = TextView(ctx).apply {
        text = s; textSize = size; setTextColor(color); if (bold) typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
    }

    /** عنوان قسم داخل المجموعة */
    fun section(s: String): View = text(s, 14f, MenuColors.ACCENT_SOFT, true).apply {
        background = box(MenuColors.HEAD, 10f); setPadding(dp(14f), dp(9f), dp(14f), dp(9f)); layoutParams = wide(10f)
    }

    /** فاصل بين قسمين */
    fun gap(): View = View(ctx).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(10f)) }

    fun note(s: String, color: Int = MenuColors.DIM): TextView = text(s, 13f, color).apply { setPadding(dp(14f), dp(6f), dp(14f), dp(2f)); layoutParams = wide(2f) }

    private fun row(): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = box(MenuColors.ROW, 10f)
        setPadding(dp(14f), dp(6f), dp(12f), dp(6f)); minimumHeight = dp(44f); layoutParams = wide()
    }

    private fun words(title: String, sub: String): View {
        if (sub.isEmpty()) return text(title).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(text(title)); addView(text(sub, 12f, MenuColors.DIM))
        }
    }

    /** سطر بمفتاح. الضغط في أي مكان من السطر */
    fun toggle(title: String, on: Boolean, sub: String = "", act: () -> Unit): View = row().apply {
        addView(words(title, sub))
        addView(Toggle(ctx).apply { this.on = on; layoutParams = LinearLayout.LayoutParams(dp(46f), dp(26f)).apply { marginStart = dp(10f) } })
        contentDescription = title + ": " + (if (on) t("نعم", "on") else t("لا", "off"))
        setOnClickListener { act() }
    }

    private fun cell(s: String, lit: Boolean, act: () -> Unit): TextView = TextView(ctx).apply {
        text = s; textSize = 13f; gravity = Gravity.CENTER; maxLines = 4
        setTextColor(if (lit) 0xFF111827.toInt() else MenuColors.TEXT); if (lit) typeface = Typeface.DEFAULT_BOLD
        background = box(if (lit) MenuColors.ON else MenuColors.CELL, 9f); setPadding(dp(6f), dp(9f), dp(6f), dp(9f)); minimumHeight = dp(40f)
        setOnClickListener { act() }
    }

    private fun cells(v: List<View>, top: Float = 6f): LinearLayout = LinearLayout(ctx).apply {
        // الخانات كلها بارتفاع أطولها، لا بمحاذاة أسطرها
        orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false; layoutParams = wide(top)
        for ((i, x) in v.withIndex()) { x.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { if (i > 0) marginStart = dp(6f) }; addView(x) }
    }

    /** اختيار واحد من عدة */
    fun choice(vararg o: Triple<String, Boolean, () -> Unit>): View = cells(o.map { (s, lit, act) -> cell(s, lit, act) })

    /** شبكة خانات، cols في كل صف */
    fun grid(b: LinearLayout, cols: Int, o: List<Triple<String, Boolean, () -> Unit>>) {
        for (r in o.chunked(cols)) b.addView(cells(r.map { (s, lit, act) -> cell(s, lit, act) as View } + List(cols - r.size) { View(ctx) }))
    }

    fun button(s: String, color: Int = MenuColors.CELL, act: () -> Unit): View = cell(s, false, act).apply { background = box(color, 9f); layoutParams = wide() }

    /** سطر: الاسم، −، القيمة، + */
    fun stepper(title: String, value: String, minus: () -> Unit, plus: () -> Unit): View = row().apply {
        addView(words(title, ""))
        fun b(s: String, act: () -> Unit) = cell(s, false, act).apply { textSize = 18f; layoutParams = LinearLayout.LayoutParams(dp(44f), dp(36f)); setPadding(0, 0, 0, 0); minimumHeight = 0 }
        addView(b("−", minus))
        addView(text(value, 14f, MenuColors.TEXT, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(92f), LinearLayout.LayoutParams.WRAP_CONTENT) })
        addView(b("+", plus))
    }
}

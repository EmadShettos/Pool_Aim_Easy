package com.example.poolaim

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.min

/**
 * أيقونة «تسديد تلقائي»: ▶ متوقف، ⏸ يعمل (الاقتراح يعمل من زره في القائمة، ولا علاقة له بها). لون الإطار يبيّن الحالة:
 * رمادي متوقف، أبيض ينتظر الدور، أصفر يبحث، أخضر الضربة جاهزة، برتقالي لا ضربة سهلة (أسلم لمس).
 */
class SuggestButton(ctx: Context) : View(ctx) {

    var state: ChetoEngine.Suggest = ChetoEngine.Suggest.OFF
        set(v) { if (field != v) { field = v; invalidate() } }

    /** طاولة تدريب، فالتسديد التلقائي يعمل فعلاً: نقطة زرقاء على طرف الأيقونة */
    var auto = false
        set(v) { if (field != v) { field = v; invalidate() } }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glyph = Path()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val r = min(w, h) / 2f
        if (r <= 0f) return
        val cx = w / 2f; val cy = h / 2f
        edge.strokeWidth = r * 0.13f
        fill.color = 0xEB111827.toInt()
        c.drawCircle(cx, cy, r - edge.strokeWidth, fill)
        edge.color = when (state) {
            ChetoEngine.Suggest.OFF -> 0xFF9CA3AF.toInt()
            ChetoEngine.Suggest.WAIT -> 0xFFE5E7EB.toInt()
            ChetoEngine.Suggest.READY -> 0xFF22C55E.toInt()
            ChetoEngine.Suggest.BUSY -> 0xFFFACC15.toInt()
            ChetoEngine.Suggest.HARD, ChetoEngine.Suggest.NONE -> 0xFFFB923C.toInt()
        }
        c.drawCircle(cx, cy, r - edge.strokeWidth, edge)
        fill.color = 0xFFFFFFFF.toInt()
        glyph.reset()
        if (state == ChetoEngine.Suggest.OFF) {
            glyph.moveTo(cx - r * 0.26f, cy - r * 0.42f)
            glyph.lineTo(cx + r * 0.46f, cy)
            glyph.lineTo(cx - r * 0.26f, cy + r * 0.42f)
            glyph.close()
        } else {
            for (s in intArrayOf(-1, 1)) {
                val x = cx + s * r * 0.22f; val hw = r * 0.11f; val hh = r * 0.38f
                glyph.moveTo(x - hw, cy - hh); glyph.lineTo(x + hw, cy - hh); glyph.lineTo(x + hw, cy + hh); glyph.lineTo(x - hw, cy + hh)
                glyph.close()
            }
        }
        c.drawPath(glyph, fill)
        if (auto) {
            fill.color = 0xFF111827.toInt()
            c.drawCircle(cx + r * 0.62f, cy - r * 0.62f, r * 0.27f, fill)
            fill.color = 0xFF38BDF8.toInt()
            c.drawCircle(cx + r * 0.62f, cy - r * 0.62f, r * 0.2f, fill)
        }
    }
}

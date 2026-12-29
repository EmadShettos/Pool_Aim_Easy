package com.example.poolaim

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.min

/** أيقونة «تسديد تلقائي»: ▶ متوقف، ⏸ يعمل. شكلان فقط، ولون الإطار لا يتغير */
class SuggestButton(ctx: Context) : View(ctx) {

    var on = false
        set(v) { if (field != v) { field = v; invalidate() } }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFE5E7EB.toInt() }
    private val glyph = Path()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val r = min(w, h) / 2f
        if (r <= 0f) return
        val cx = w / 2f; val cy = h / 2f
        edge.strokeWidth = r * 0.13f
        fill.color = 0xEB111827.toInt()
        c.drawCircle(cx, cy, r - edge.strokeWidth, fill)
        c.drawCircle(cx, cy, r - edge.strokeWidth, edge)
        fill.color = 0xFFFFFFFF.toInt()
        glyph.reset()
        if (!on) {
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
    }
}

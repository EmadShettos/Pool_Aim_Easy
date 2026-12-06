package com.example.poolaim

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/** نصوص شرح «زر القوة» (الوضع الاحترافي) في صفحة كيف تلعب. */
object ForceHelp {

    fun t(ctx: Context, key: String): String = (if (Lang.isAr(ctx)) AR else EN)[key] ?: EN[key] ?: key

    private val AR = mapOf(
        "title" to "زر القوة — الوضع «احترافي»",
        "intro" to "في الوضع «عادي» يرسم التطبيق خط التصويب بطول ثابت. أما في الوضع «احترافي» فيحسب التطبيق المسار الحقيقي للكرة حسب قوة ضربتك: يمتد الخط وينكسر على الجدران، وينتهي في المكان الذي تتوقف فيه الكرة المستهدفة أو في الجيب الذي ستدخله.\n\nلكي يكون الحساب دقيقاً يحتاج التطبيق منك معلومتين فقط: قوة العصا وقوة السحب.\n\nميزة «احترافي» للمشتركين، وقد يفتحها المطوّر مجاناً للجميع في أوقات معيّنة.",
        "cue_title" to "١) قوة العصا: من 1 إلى 10",
        "cue" to "لكل عصا في اللعبة قوة خاصة بها، تبدأ من 1 (أضعف عصا) وتصل إلى 10 (أقوى عصا)، وتجدها ضمن خصائص العصا داخل اللعبة.\n\nالعصا الأقوى تدفع الكرة مسافة أبعد بنفس السحبة، لذلك اختر في التطبيق الرقم نفسه الذي تحمله عصاك تماماً.\n\nإذا غيّرت العصا داخل اللعبة فغيّر الرقم في التطبيق أيضاً.",
        "pull_title" to "٢) قوة السحب: 25% • 50% • 75% • 100%",
        "pull" to "قوة السحب هي مقدار سحبك للعصا في شريط القوة الذي يظهر على يسار شاشة اللعبة. عند سحب العصا إلى الأسفل تظهر على الشريط 4 تدريجات:\n\n• الخط الأول = قوة 25%\n• الخط الثاني (منتصف الشريط) = قوة 50%\n• الخط الثالث = قوة 75%\n• السحب الكامل إلى أسفل الشريط (نهاية التدريج الرابع) = قوة 100%\n\nاختر في التطبيق النسبة نفسها، ثم اسحب العصا في اللعبة حتى هذا الخط بالضبط.",
        "path_title" to "٣) قراءة المسار على الطاولة",
        "path" to "• الخط الأسود يبدأ من الكرة البيضاء (C) ويمر بالكرة المستهدفة (8)، ثم يكمل المسار المتوقع للكرة المستهدفة بعد الضربة مع ارتداداتها على الجدران.\n• دائرة بداخلها علامة ✕ = المكان الذي ستتوقف فيه الكرة.\n• دائرة حول الجيب = الكرة ستدخل هذا الجيب.",
        "steps_title" to "طريقة الاستخدام خطوة بخطوة",
        "steps" to "١) من القائمة العائمة افتح «القوة (العصا & السحب)» واختر «احترافي».\n٢) اختر «قوة العصا» المطابقة لعصاك (من 1 إلى 10).\n٣) اختر «قوة السحب» التي ستضرب بها (25% أو 50% أو 75% أو 100%).\n٤) فعّل خطاً واحداً أو خطين من زر «خط C-8» ليظهر المسار.\n٥) ضع النقطة C على مركز الكرة البيضاء، والنقطة 8 على مركز الكرة المستهدفة.\n٦) راقب نهاية المسار: علامة ✕ أو دائرة الجيب.\n٧) في اللعبة اسحب العصا حتى خط القوة الذي اخترته ثم اضرب.\n\nيظهر في شريط المعلومات ملخص مثل «عصا 5 • سحب 75%» لتتأكد من إعدادك قبل الضرب.",
        "tips_title" to "نصائح للحصول على أعلى دقة",
        "tips" to "• الدقة تعتمد على تطابق الرقمين مع ما تفعله فعلاً: سحبة أقل أو أكثر من الخط المختار تغيّر مكان توقف الكرة.\n• طابِق المستطيل مع حواف الطاولة جيداً قبل اللعب، فكل الحسابات تعتمد عليه.\n• 50% (منتصف الشريط) و100% (نهاية الشريط) هما الأسهل في الضبط باليد.\n• إذا انتهى اشتراكك يعود الزر تلقائياً إلى الوضع «عادي»."
    )

    private val EN = mapOf(
        "title" to "Force button — Pro mode",
        "intro" to "In Normal mode the app draws an aim line of fixed length. In Pro mode the app calculates the real path of the ball from the strength of your shot: the line extends, bounces off the cushions, and ends where the target ball stops or in the pocket it will enter.\n\nFor an accurate result the app needs only two things from you: the cue force and the pull power.\n\nPro mode is for subscribers, and the developer may open it for everyone at times.",
        "cue_title" to "1) Cue force: 1 to 10",
        "cue" to "Every cue in the game has its own force, from 1 (weakest) up to 10 (strongest). You can find it in the cue's stats inside the game.\n\nA stronger cue sends the ball further with the same pull, so pick exactly the same number your cue has.\n\nIf you change your cue in the game, change the number in the app too.",
        "pull_title" to "2) Pull power: 25% • 50% • 75% • 100%",
        "pull" to "Pull power is how far you pull the cue in the power bar on the left side of the game screen. When you pull the cue down, the bar shows 4 marks:\n\n• First line = 25% power\n• Second line (middle of the bar) = 50% power\n• Third line = 75% power\n• A full pull to the bottom of the bar (end of the fourth section) = 100% power\n\nPick the same percentage in the app, then pull the cue in the game exactly to that line.",
        "path_title" to "3) Reading the path on the table",
        "path" to "• The black line starts at the cue ball (C), passes through the target ball (8), then continues along the expected path of the target ball after the shot, including its bounces off the cushions.\n• A circle with an ✕ = where the ball will stop.\n• A ring around a pocket = the ball will go into that pocket.",
        "steps_title" to "Step by step",
        "steps" to "1) In the floating menu open \"Force (cue & power)\" and choose Pro.\n2) Pick the Cue force that matches your cue (1 to 10).\n3) Pick the Power you will shoot with (25%, 50%, 75% or 100%).\n4) Turn on 1 or 2 lines with the C-8 line button so the path shows.\n5) Put C on the centre of the cue ball and 8 on the centre of the target ball.\n6) Watch the end of the path: the ✕ mark or the pocket ring.\n7) In the game, pull the cue to the power line you picked and shoot.\n\nThe info bar shows a summary such as \"Cue 5 • 75%\" so you can check your setup before shooting.",
        "tips_title" to "Tips for the best accuracy",
        "tips" to "• Accuracy depends on the two numbers matching what you really do: pulling less or more than the chosen line changes where the ball stops.\n• Match the rectangle to the table edges first; every calculation depends on it.\n• 50% (middle of the bar) and 100% (end of the bar) are the easiest to hit by hand.\n• If your subscription ends, the button returns to Normal automatically."
    )
}

/**
 * رسوم توضيحية مرسومة بالكود لشرح زر القوة:
 *  "cue"  = مستويات قوة العصا 1..10
 *  "pull" = شريط القوة على يسار شاشة اللعبة بتدريجاته 25/50/75/100%
 *  "path" = قراءة المسار في الوضع الاحترافي (نقطة التوقف والجيب)
 */
class ForceDiagram(ctx: Context, private val kind: String) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; isFakeBoldText = true }
    private val gold = 0xFFFFD21F.toInt()
    private val rf = RectF()
    private val path = Path()
    private var shaderH = -1
    private var barShader: Shader? = null

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        p.pathEffect = null; p.shader = null
        p.style = Paint.Style.FILL; p.color = Color.rgb(20, 24, 28)
        rf.set(0f, 0f, w, h)
        c.drawRoundRect(rf, 12f * d, 12f * d, p)
        when (kind) {
            "cue" -> drawCue(c, w, h)
            "pull" -> drawPull(c, w, h)
            else -> drawPath(c, w, h)
        }
    }

    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, align: Paint.Align) {
        txt.textSize = size * d; txt.color = col; txt.textAlign = align
        c.drawText(s, x, y, txt)
    }

    // ---------- 1) قوة العصا 1..10 ----------
    private fun drawCue(c: Canvas, w: Float, h: Float) {
        val left = 14f * d
        val right = w - 14f * d
        // العصا
        val cy = 26f * d
        p.style = Paint.Style.STROKE; p.strokeWidth = 7f * d
        p.color = Color.rgb(120, 78, 40); c.drawLine(left + 30f * d, cy, right - 34f * d, cy, p)
        p.color = Color.rgb(230, 210, 170); c.drawLine(right - 34f * d, cy, right - 14f * d, cy, p)
        p.color = Color.rgb(70, 130, 220); p.strokeWidth = 7f * d; c.drawLine(right - 14f * d, cy, right - 8f * d, cy, p)
        p.style = Paint.Style.FILL; p.color = Color.WHITE
        c.drawCircle(right - 1f * d, cy, 6f * d, p)

        // أعمدة القوة 1..10 (المثال: عصا قوتها 6)
        val pick = 6
        val baseY = h - 26f * d
        val top = 50f * d
        val gap = 5f * d
        val bw = (right - left - gap * 9) / 10f
        for (i in 1..10) {
            val x0 = left + (i - 1) * (bw + gap)
            val bh = (baseY - top) * (0.18f + 0.82f * i / 10f)
            p.style = Paint.Style.FILL
            p.color = when {
                i == pick -> gold
                i < pick -> Color.argb(200, 34, 197, 94)
                else -> Color.argb(70, 255, 255, 255)
            }
            rf.set(x0, baseY - bh, x0 + bw, baseY)
            c.drawRoundRect(rf, 3f * d, 3f * d, p)
            text(c, "$i", x0 + bw / 2f, baseY + 15f * d, 11f, if (i == pick) gold else Color.WHITE, Paint.Align.CENTER)
        }
        val px = left + (pick - 1) * (bw + gap) + bw / 2f
        val pTop = baseY - (baseY - top) * (0.18f + 0.82f * pick / 10f)
        text(c, "▼", px, pTop - 4f * d, 12f, gold, Paint.Align.CENTER)
        text(c, "1", left, top - 4f * d, 10f, Color.argb(160, 255, 255, 255), Paint.Align.LEFT)
        text(c, "10", right, top - 4f * d, 10f, Color.argb(160, 255, 255, 255), Paint.Align.RIGHT)
    }

    // ---------- 2) شريط القوة على يسار شاشة اللعبة ----------
    private fun drawPull(c: Canvas, w: Float, h: Float) {
        val m = 10f * d
        // شاشة اللعبة: الطاولة على اليمين
        val tl = 96f * d
        p.style = Paint.Style.FILL; p.color = Color.rgb(112, 72, 42)
        rf.set(tl, m, w - m, h - m); c.drawRoundRect(rf, 8f * d, 8f * d, p)
        p.color = Color.rgb(22, 108, 94)
        rf.set(tl + 7f * d, m + 7f * d, w - m - 7f * d, h - m - 7f * d); c.drawRoundRect(rf, 5f * d, 5f * d, p)
        p.color = Color.BLACK
        for (px in listOf(tl + 7f * d, (tl + w - m) / 2f, w - m - 7f * d))
            for (py in listOf(m + 7f * d, h - m - 7f * d)) c.drawCircle(px, py, 5f * d, p)
        val bx = tl + (w - m - tl) * 0.35f
        val by = h / 2f
        p.color = Color.WHITE; c.drawCircle(bx, by, 6f * d, p)
        p.color = Color.BLACK; c.drawCircle(tl + (w - m - tl) * 0.72f, by - 18f * d, 6f * d, p)

        // شريط القوة
        val barL = m + 4f * d
        val barR = barL + 26f * d
        val barT = m + 6f * d
        val barB = h - m - 6f * d
        val barH = barB - barT
        p.color = Color.rgb(40, 44, 52)
        rf.set(barL, barT, barR, barB); c.drawRoundRect(rf, 8f * d, 8f * d, p)
        // التعبئة حتى 75% (مثال)
        val fillTo = barT + barH * 0.75f
        if (shaderH != height || barShader == null) {
            shaderH = height
            barShader = LinearGradient(0f, barT, 0f, barB,
                intArrayOf(Color.rgb(34, 197, 94), gold, Color.rgb(239, 68, 68)), null, Shader.TileMode.CLAMP)
        }
        p.shader = barShader
        rf.set(barL + 3f * d, barT + 3f * d, barR - 3f * d, fillTo); c.drawRoundRect(rf, 6f * d, 6f * d, p)
        p.shader = null
        // العصا داخل الشريط مسحوبة لأسفل
        p.style = Paint.Style.STROKE; p.strokeWidth = 4f * d; p.color = Color.rgb(230, 210, 170)
        val cx = (barL + barR) / 2f
        c.drawLine(cx, fillTo - 22f * d, cx, fillTo, p)

        // التدريجات الأربعة
        val labels = listOf("25%", "50%", "75%", "100%")
        for (i in 1..4) {
            val y = barT + barH * i / 4f
            val ty = if (i == 4) barB - 2f * d else y
            p.style = Paint.Style.STROKE; p.strokeWidth = 2f * d; p.color = Color.WHITE
            c.drawLine(barL - 2f * d, ty, barR + 6f * d, ty, p)
            text(c, labels[i - 1], barR + 9f * d, ty + 4f * d, 11f, if (i == 3) gold else Color.WHITE, Paint.Align.LEFT)
        }
        // سهم السحب
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f * d; p.color = gold
        val ax = barR + 44f * d
        c.drawLine(ax, barT + 10f * d, ax, barB - 14f * d, p)
        path.reset()
        path.moveTo(ax - 5f * d, barB - 20f * d); path.lineTo(ax, barB - 12f * d); path.lineTo(ax + 5f * d, barB - 20f * d)
        c.drawPath(path, p)
    }

    // ---------- 3) المسار في الوضع الاحترافي ----------
    private fun drawPath(c: Canvas, w: Float, h: Float) {
        val m = 8f * d
        p.style = Paint.Style.FILL; p.color = Color.rgb(112, 72, 42)
        rf.set(m, m, w - m, h - m); c.drawRoundRect(rf, 10f * d, 10f * d, p)
        val l = m + 7f * d; val t = m + 7f * d; val r = w - m - 7f * d; val b = h - m - 7f * d
        p.color = Color.rgb(22, 108, 94)
        rf.set(l, t, r, b); c.drawRoundRect(rf, 6f * d, 6f * d, p)
        fun X(x: Float) = l + (r - l) * x
        fun Y(y: Float) = t + (b - t) * y
        p.color = Color.BLACK
        for (px in listOf(0f, 0.5f, 1f)) for (py in listOf(0f, 1f)) c.drawCircle(X(px), Y(py), 6f * d, p)

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            p.style = Paint.Style.STROKE; p.pathEffect = null
            p.strokeWidth = 7f * d; p.color = Color.argb(70, 255, 255, 255)
            c.drawLine(X(x1), Y(y1), X(x2), Y(y2), p)
            p.strokeWidth = 2.2f * d; p.color = Color.BLACK
            c.drawLine(X(x1), Y(y1), X(x2), Y(y2), p)
        }
        fun ball(x: Float, y: Float, col: Int, label: String) {
            p.style = Paint.Style.FILL; p.color = col; c.drawCircle(X(x), Y(y), 6.5f * d, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1f * d; p.color = Color.argb(200, 255, 255, 255)
            c.drawCircle(X(x), Y(y), 6.5f * d, p)
            text(c, label, X(x), Y(y) - 10f * d, 10f, Color.WHITE, Paint.Align.CENTER)
        }

        // ضربة 1: الكرة تتوقف (✕)
        line(0.08f, 0.82f, 0.24f, 0.58f)
        line(0.24f, 0.58f, 0.42f, 0.30f)
        val sx = X(0.42f); val sy = Y(0.30f)
        p.style = Paint.Style.FILL; p.color = Color.argb(70, 255, 255, 255); c.drawCircle(sx, sy, 7f * d, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * d; p.color = Color.WHITE; c.drawCircle(sx, sy, 7f * d, p)
        p.color = Color.BLACK; p.strokeWidth = 1.4f * d
        val k = 3.2f * d
        c.drawLine(sx - k, sy - k, sx + k, sy + k, p); c.drawLine(sx - k, sy + k, sx + k, sy - k, p)
        ball(0.08f, 0.82f, Color.WHITE, "C")
        ball(0.24f, 0.58f, Color.BLACK, "8")

        // ضربة 2: ارتداد عن الجدار السفلي ثم دخول الجيب العلوي الأيمن (حلقة حول الجيب)
        line(0.63f, 0.33f, 0.69f, 0.60f)
        line(0.69f, 0.60f, 0.78f, 1.0f)
        line(0.78f, 1.0f, 1.0f, 0.0f)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f * d; p.color = Color.WHITE
        c.drawCircle(X(1f), Y(0f), 11f * d, p)
        ball(0.63f, 0.33f, Color.WHITE, "C")
        ball(0.69f, 0.60f, Color.BLACK, "8")
    }
}

package com.example.poolaim

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** ألوان الواجهة بأسلوب Snake: خلفية داكنة، بطاقات رمادية، زر اشتراك بنفسجي، ولمسة ذهبية. */
object HomeTheme {
    val BG = 0xFF0F0F12.toInt()
    val SURFACE = 0xFF1B1B20.toInt()
    val TILE = 0xFF26262D.toInt()
    val STROKE = 0xFF33333B.toInt()
    val TEXT = 0xFFECECF1.toInt()
    val MUTED = 0xFF9A9AA6.toInt()
    val PURPLE = 0xFF5B21D6.toInt()
    val PURPLE_DARK = 0xFF3B1494.toInt()
    val GOLD = 0xFFFFD21F.toInt()
    val GREEN = 0xFF22C55E.toInt()
    val RED = 0xFFEF4444.toInt()
    val BLUE = 0xFF38BDF8.toInt()
}

/** أيقونات مرسومة بالكود (بلا صور خارجية) لكل زر. */
class IconView(ctx: Context, var kind: String, var tint: Int = HomeTheme.TEXT) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val r = RectF()

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val s = min(w, h); val cx = w / 2f; val cy = h / 2f
        val sw = s * 0.08f
        p.reset(); p.isAntiAlias = true; p.color = tint
        p.strokeWidth = sw; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        fun stroke() { p.style = Paint.Style.STROKE }
        fun fill() { p.style = Paint.Style.FILL }
        path.reset()
        when (kind) {
            "play" -> {
                fill(); p.color = HomeTheme.GREEN
                c.drawCircle(cx, cy, s * 0.42f, p)
                p.color = Color.WHITE
                path.moveTo(cx - s * 0.12f, cy - s * 0.2f); path.lineTo(cx + s * 0.22f, cy); path.lineTo(cx - s * 0.12f, cy + s * 0.2f); path.close()
                c.drawPath(path, p)
            }
            "warn" -> {
                // مثلث تحذير أصفر داخل مربع داكن (زر اللعبة المطفأ)
                fill(); p.color = 0xE61B1B20.toInt()
                r.set(cx - s * 0.46f, cy - s * 0.46f, cx + s * 0.46f, cy + s * 0.46f); c.drawRoundRect(r, s * 0.16f, s * 0.16f, p)
                stroke(); p.color = HomeTheme.GOLD; p.strokeWidth = s * 0.07f
                path.moveTo(cx, cy - s * 0.27f); path.lineTo(cx + s * 0.29f, cy + s * 0.24f); path.lineTo(cx - s * 0.29f, cy + s * 0.24f); path.close()
                c.drawPath(path, p)
                c.drawLine(cx, cy - s * 0.1f, cx, cy + s * 0.07f, p)
                fill(); c.drawCircle(cx, cy + s * 0.16f, s * 0.04f, p)
            }
            "ball8" -> {
                // كرة 8 بسيطة مرسومة بالكود (بديل أيقونة اللعبة عندما لا تكون مثبتة)
                fill(); p.color = 0xFF111114.toInt(); c.drawCircle(cx, cy, s * 0.42f, p)
                p.color = Color.WHITE; c.drawCircle(cx - s * 0.06f, cy - s * 0.06f, s * 0.17f, p)
                p.color = 0xFF111114.toInt(); p.textAlign = Paint.Align.CENTER; p.textSize = s * 0.22f; p.isFakeBoldText = true
                c.drawText("8", cx - s * 0.06f, cy - s * 0.06f + s * 0.08f, p)
            }
            "lock" -> {
                fill(); p.color = 0xFF6B7280.toInt(); c.drawCircle(cx, cy, s * 0.42f, p)
                p.color = Color.WHITE; r.set(cx - s * 0.17f, cy - s * 0.02f, cx + s * 0.17f, cy + s * 0.22f); c.drawRoundRect(r, s * 0.04f, s * 0.04f, p)
                stroke(); p.strokeWidth = s * 0.06f; r.set(cx - s * 0.11f, cy - s * 0.2f, cx + s * 0.11f, cy + s * 0.06f); c.drawArc(r, 180f, 180f, false, p)
            }
            "stop" -> {
                fill(); p.color = HomeTheme.RED; c.drawCircle(cx, cy, s * 0.42f, p)
                p.color = Color.WHITE; r.set(cx - s * 0.15f, cy - s * 0.15f, cx + s * 0.15f, cy + s * 0.15f); c.drawRoundRect(r, s * 0.04f, s * 0.04f, p)
            }
            "shield" -> {
                fill(); p.color = HomeTheme.BLUE
                path.moveTo(cx, cy - s * 0.4f); path.lineTo(cx + s * 0.32f, cy - s * 0.26f); path.lineTo(cx + s * 0.28f, cy + s * 0.1f)
                path.quadTo(cx + s * 0.2f, cy + s * 0.32f, cx, cy + s * 0.42f); path.quadTo(cx - s * 0.2f, cy + s * 0.32f, cx - s * 0.28f, cy + s * 0.1f)
                path.lineTo(cx - s * 0.32f, cy - s * 0.26f); path.close(); c.drawPath(path, p)
                stroke(); p.color = Color.WHITE; p.strokeWidth = s * 0.07f
                path.reset(); path.moveTo(cx - s * 0.13f, cy); path.lineTo(cx - s * 0.02f, cy + s * 0.11f); path.lineTo(cx + s * 0.15f, cy - s * 0.1f); c.drawPath(path, p)
            }
            "book" -> {
                fill(); p.color = HomeTheme.GOLD
                r.set(cx - s * 0.38f, cy - s * 0.28f, cx - s * 0.02f, cy + s * 0.32f); c.drawRoundRect(r, s * 0.04f, s * 0.04f, p)
                r.set(cx + s * 0.02f, cy - s * 0.28f, cx + s * 0.38f, cy + s * 0.32f); c.drawRoundRect(r, s * 0.04f, s * 0.04f, p)
                stroke(); p.color = HomeTheme.TILE; p.strokeWidth = s * 0.04f
                for (i in 0..2) {
                    val y = cy - s * 0.14f + i * s * 0.12f
                    c.drawLine(cx - s * 0.3f, y, cx - s * 0.1f, y, p); c.drawLine(cx + s * 0.1f, y, cx + s * 0.3f, y, p)
                }
            }
            "gear" -> {
                fill()
                val teeth = 8
                for (i in 0 until teeth) {
                    val a = Math.toRadians((i * 360.0 / teeth))
                    c.save(); c.rotate(Math.toDegrees(a).toFloat(), cx, cy)
                    r.set(cx - s * 0.07f, cy - s * 0.42f, cx + s * 0.07f, cy - s * 0.24f); c.drawRoundRect(r, s * 0.02f, s * 0.02f, p)
                    c.restore()
                }
                c.drawCircle(cx, cy, s * 0.3f, p)
                p.color = HomeTheme.TILE; c.drawCircle(cx, cy, s * 0.12f, p)
            }
            "privacy" -> {
                stroke(); p.strokeWidth = s * 0.06f
                r.set(cx - s * 0.26f, cy - s * 0.38f, cx + s * 0.26f, cy + s * 0.38f); c.drawRoundRect(r, s * 0.06f, s * 0.06f, p)
                for (i in 0..2) { val y = cy - s * 0.18f + i * s * 0.14f; c.drawLine(cx - s * 0.14f, y, cx + s * 0.14f, y, p) }
                fill(); p.color = HomeTheme.BLUE; c.drawCircle(cx + s * 0.22f, cy + s * 0.28f, s * 0.12f, p)
            }
            "exit" -> {
                stroke(); p.strokeWidth = s * 0.07f
                r.set(cx - s * 0.3f, cy - s * 0.3f, cx + s * 0.3f, cy + s * 0.3f); c.drawArc(r, -60f, 300f, false, p)
                c.drawLine(cx, cy - s * 0.4f, cx, cy - s * 0.05f, p)
            }
            "user" -> {
                fill(); c.drawCircle(cx, cy - s * 0.14f, s * 0.16f, p)
                r.set(cx - s * 0.3f, cy + s * 0.06f, cx + s * 0.3f, cy + s * 0.56f); c.drawArc(r, 180f, 180f, true, p)
            }
            "bell" -> {
                fill()
                path.moveTo(cx - s * 0.28f, cy + s * 0.2f); path.quadTo(cx - s * 0.22f, cy - s * 0.35f, cx, cy - s * 0.35f)
                path.quadTo(cx + s * 0.22f, cy - s * 0.35f, cx + s * 0.28f, cy + s * 0.2f); path.close(); c.drawPath(path, p)
                c.drawCircle(cx, cy + s * 0.3f, s * 0.07f, p)
            }
            "telegram", "send" -> {
                fill(); if (kind == "telegram") { p.color = 0xFF229ED9.toInt(); c.drawCircle(cx, cy, s * 0.44f, p); p.color = Color.WHITE }
                val k = if (kind == "telegram") 0.62f else 1f
                path.moveTo(cx - s * 0.36f * k, cy - s * 0.02f * k); path.lineTo(cx + s * 0.36f * k, cy - s * 0.3f * k)
                path.lineTo(cx + s * 0.2f * k, cy + s * 0.34f * k); path.lineTo(cx - s * 0.02f * k, cy + s * 0.08f * k); path.close(); c.drawPath(path, p)
            }
            "whatsapp" -> {
                fill(); p.color = 0xFF25D366.toInt(); c.drawCircle(cx, cy, s * 0.44f, p)
                stroke(); p.color = Color.WHITE; p.strokeWidth = s * 0.06f; c.drawCircle(cx, cy, s * 0.26f, p)
                fill(); path.moveTo(cx - s * 0.24f, cy + s * 0.12f); path.lineTo(cx - s * 0.3f, cy + s * 0.32f); path.lineTo(cx - s * 0.1f, cy + s * 0.25f); path.close(); c.drawPath(path, p)
            }
            "mail" -> {
                fill(); p.color = 0xFFEA4335.toInt(); c.drawCircle(cx, cy, s * 0.44f, p)
                stroke(); p.color = Color.WHITE; p.strokeWidth = s * 0.05f
                r.set(cx - s * 0.24f, cy - s * 0.16f, cx + s * 0.24f, cy + s * 0.16f); c.drawRoundRect(r, s * 0.03f, s * 0.03f, p)
                path.moveTo(cx - s * 0.24f, cy - s * 0.14f); path.lineTo(cx, cy + s * 0.04f); path.lineTo(cx + s * 0.24f, cy - s * 0.14f); c.drawPath(path, p)
            }
            "crown" -> {
                fill(); p.color = HomeTheme.GOLD
                path.moveTo(cx - s * 0.36f, cy + s * 0.22f); path.lineTo(cx - s * 0.36f, cy - s * 0.2f); path.lineTo(cx - s * 0.16f, cy)
                path.lineTo(cx, cy - s * 0.3f); path.lineTo(cx + s * 0.16f, cy); path.lineTo(cx + s * 0.36f, cy - s * 0.2f)
                path.lineTo(cx + s * 0.36f, cy + s * 0.22f); path.close(); c.drawPath(path, p)
            }
            "home" -> {
                fill()
                path.moveTo(cx, cy - s * 0.36f); path.lineTo(cx + s * 0.36f, cy - s * 0.02f); path.lineTo(cx + s * 0.26f, cy - s * 0.02f)
                path.lineTo(cx + s * 0.26f, cy + s * 0.34f); path.lineTo(cx - s * 0.26f, cy + s * 0.34f); path.lineTo(cx - s * 0.26f, cy - s * 0.02f)
                path.lineTo(cx - s * 0.36f, cy - s * 0.02f); path.close(); c.drawPath(path, p)
            }
            "chat" -> {
                fill(); r.set(cx - s * 0.36f, cy - s * 0.3f, cx + s * 0.36f, cy + s * 0.18f); c.drawRoundRect(r, s * 0.12f, s * 0.12f, p)
                path.moveTo(cx - s * 0.16f, cy + s * 0.14f); path.lineTo(cx - s * 0.24f, cy + s * 0.36f); path.lineTo(cx + s * 0.04f, cy + s * 0.16f); path.close(); c.drawPath(path, p)
            }
            "copy" -> {
                stroke(); p.strokeWidth = s * 0.08f
                r.set(cx - s * 0.12f, cy - s * 0.3f, cx + s * 0.32f, cy + s * 0.14f); c.drawRoundRect(r, s * 0.06f, s * 0.06f, p)
                r.set(cx - s * 0.32f, cy - s * 0.1f, cx + s * 0.12f, cy + s * 0.34f); c.drawRoundRect(r, s * 0.06f, s * 0.06f, p)
            }
            "key" -> {
                stroke(); p.strokeWidth = s * 0.08f
                c.drawCircle(cx - s * 0.16f, cy, s * 0.14f, p)
                c.drawLine(cx - s * 0.02f, cy, cx + s * 0.36f, cy, p)
                c.drawLine(cx + s * 0.26f, cy, cx + s * 0.26f, cy + s * 0.14f, p)
            }
            "web" -> {
                fill(); p.color = 0xFF12894B.toInt(); c.drawCircle(cx, cy, s * 0.44f, p)
                stroke(); p.color = Color.WHITE; p.strokeWidth = s * 0.05f
                c.drawCircle(cx, cy, s * 0.28f, p)
                r.set(cx - s * 0.12f, cy - s * 0.28f, cx + s * 0.12f, cy + s * 0.28f); c.drawOval(r, p)
                c.drawLine(cx - s * 0.28f, cy, cx + s * 0.28f, cy, p)
                c.drawLine(cx - s * 0.24f, cy - s * 0.14f, cx + s * 0.24f, cy - s * 0.14f, p)
                c.drawLine(cx - s * 0.24f, cy + s * 0.14f, cx + s * 0.24f, cy + s * 0.14f, p)
            }
            "lang" -> {
                stroke(); p.strokeWidth = s * 0.06f
                c.drawCircle(cx, cy, s * 0.36f, p)
                r.set(cx - s * 0.16f, cy - s * 0.36f, cx + s * 0.16f, cy + s * 0.36f); c.drawOval(r, p)
                c.drawLine(cx - s * 0.36f, cy, cx + s * 0.36f, cy, p)
            }
            else -> {
                fill(); for (i in 0 until 6) {
                    val a = Math.toRadians(i * 60.0)
                    c.drawCircle(cx + (cos(a) * s * 0.28f).toFloat(), cy + (sin(a) * s * 0.28f).toFloat(), s * 0.06f, p)
                }
            }
        }
    }
}

/** نافذة الملف الشخصي ونافذة الاشتراك. */
object ProfileUi {
    private fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).toInt()
    private fun ar(ctx: Context) = Lang.isAr(ctx)

    private fun round(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0) =
        GradientDrawable().apply {
            setColor(color); cornerRadius = radius
            if (stroke > 0) setStroke(stroke, strokeColor)
        }

    private fun text(ctx: Context, t: String, sp: Float, col: Int, bold: Boolean = false) =
        TextView(ctx).apply {
            text = t; textSize = sp; setTextColor(col)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    fun statusLabel(ctx: Context, s: DeviceState): String {
        val days = s.daysLeft()
        return when {
            !s.isActive -> if (ar(ctx)) "موقوف" else "Suspended"
            s.isPremium && days > 0 -> if (ar(ctx)) "Active - VIP • متبقٍ $days يوم" else "Active - VIP • $days days left"
            s.isFreeForAllOnly() -> if (ar(ctx)) "Active - Pro • مفعّل للجميع" else "Active - Pro • Free for everyone"
            s.isPremium -> "Active - VIP/Premium"
            else -> "Active - Free"
        }
    }

    fun copyId(ctx: Context, s: DeviceState) {
        if (s.publicId !in 100000..999999) {
            Toast.makeText(ctx, if (ar(ctx)) "الـ ID يظهر بعد أول اتصال بالإنترنت" else "Your ID appears after the first online sync", Toast.LENGTH_SHORT).show()
            return
        }
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("ID", s.shownId()))
        Toast.makeText(ctx, if (ar(ctx)) "تم نسخ الـ ID" else "ID copied", Toast.LENGTH_SHORT).show()
    }

    private fun baseDialog(act: Activity, bottom: Boolean): Pair<Dialog, LinearLayout> {
        val d = Dialog(act)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(act, 20), dp(act, 18), dp(act, 20), dp(act, 20))
            val r = dp(act, 22).toFloat()
            background = GradientDrawable().apply {
                setColor(HomeTheme.SURFACE)
                cornerRadii = if (bottom) floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) else floatArrayOf(r, r, r, r, r, r, r, r)
                setStroke(dp(act, 1), HomeTheme.STROKE)
            }
            layoutDirection = if (ar(act)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }
        d.setContentView(box)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val w = (act.resources.displayMetrics.widthPixels * if (bottom) 1f else 0.92f).toInt()
            setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(if (bottom) Gravity.BOTTOM else Gravity.CENTER)
        }
        return d to box
    }

    private fun actionButton(ctx: Context, label: String, bg: Int, fg: Int, onClick: () -> Unit) =
        TextView(ctx).apply {
            text = label; textSize = 15f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(ctx, 12), dp(ctx, 12), dp(ctx, 12), dp(ctx, 12))
            background = round(bg, dp(ctx, 12).toFloat())
            setOnClickListener { onClick() }
        }

    /** زر Entry Key: بنفسجي وعليه مفتاح ذهبي. */
    fun entryKeyButton(act: Activity, compact: Boolean, onClick: () -> Unit): LinearLayout {
        val b = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            val v = if (compact) 9 else 12
            setPadding(dp(act, 12), dp(act, v), dp(act, 14), dp(act, v))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(HomeTheme.PURPLE, HomeTheme.PURPLE_DARK)).apply { cornerRadius = dp(act, 12).toFloat() }
            isClickable = true
            setOnClickListener { onClick() }
        }
        b.addView(IconView(act, "key", HomeTheme.GOLD), LinearLayout.LayoutParams(dp(act, 22), dp(act, 22)))
        b.addView(text(act, "Entry Key", if (compact) 13f else 15f, Color.WHITE, true).apply { setPadding(dp(act, 6), 0, 0, 0) })
        return b
    }

    fun showProfile(act: Activity) {
        if (act.isFinishing) return
        val s = DeviceRepository.init(act)
        val isAr = ar(act)
        val (d, box) = baseDialog(act, false)
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT

        val head = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val avatar = FrameLayout(act).apply { background = round(HomeTheme.PURPLE, dp(act, 28).toFloat()) }
        avatar.addView(IconView(act, "user", Color.WHITE), FrameLayout.LayoutParams(dp(act, 34), dp(act, 34), Gravity.CENTER))
        head.addView(avatar, LinearLayout.LayoutParams(dp(act, 56), dp(act, 56)))
        val headTexts = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(act, 12), 0, dp(act, 12), 0) }
        headTexts.addView(text(act, if (isAr) "الملف الشخصي" else "Profile", 18f, HomeTheme.TEXT, true))
        val badge = text(act, statusLabel(act, s), 12f, if (s.isPremium) Color.BLACK else Color.WHITE, true).apply {
            setPadding(dp(act, 10), dp(act, 3), dp(act, 10), dp(act, 3))
            background = round(if (!s.isActive) HomeTheme.RED else if (s.isPremium) HomeTheme.GOLD else 0xFF15803D.toInt(), dp(act, 10).toFloat())
        }
        headTexts.addView(badge, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(act, 4) })
        head.addView(headTexts, LinearLayout.LayoutParams(0, wrap, 1f))
        box.addView(head)

        box.addView(text(act, if (isAr) "اسم المستخدم" else "User name", 13f, HomeTheme.MUTED),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 18) })
        val nameRow = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val nameEdit = EditText(act).apply {
            setText(s.userName); setSingleLine(true); textSize = 15f
            setTextColor(HomeTheme.TEXT); setHintTextColor(HomeTheme.MUTED)
            hint = if (isAr) "اكتب اسمك" else "Enter your name"
            filters = arrayOf(InputFilter.LengthFilter(20))
            setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10))
            background = round(HomeTheme.TILE, dp(act, 10).toFloat(), dp(act, 1), HomeTheme.STROKE)
        }
        nameRow.addView(nameEdit, LinearLayout.LayoutParams(0, wrap, 1f))
        nameRow.addView(entryKeyButton(act, true) { showKeyEntry(act) },
            LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(act, 8) })
        box.addView(nameRow, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 6) })

        val nameError = text(act, "", 12f, HomeTheme.RED, true).apply { visibility = View.GONE }
        box.addView(nameError, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 6) })
        fun showNameError(msg: String?, color: Int = HomeTheme.RED) {
            if (msg == null) {
                nameError.visibility = View.GONE
                nameEdit.background = round(HomeTheme.TILE, dp(act, 10).toFloat(), dp(act, 1), HomeTheme.STROKE)
            } else {
                nameError.text = msg; nameError.setTextColor(color); nameError.visibility = View.VISIBLE
                nameEdit.background = round(HomeTheme.TILE, dp(act, 10).toFloat(), dp(act, 1), color)
            }
        }
        nameEdit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) { showNameError(null) }
        })

        box.addView(text(act, "ID", 13f, HomeTheme.MUTED),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 10) })
        val idRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10))
            background = round(HomeTheme.TILE, dp(act, 10).toFloat(), dp(act, 1), HomeTheme.STROKE)
            isClickable = true
            setOnClickListener { copyId(act, DeviceRepository.state ?: s) }
        }
        idRow.addView(text(act, s.shownId(), 20f, HomeTheme.GOLD, true).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); letterSpacing = 0.12f
        }, LinearLayout.LayoutParams(0, wrap, 1f))
        idRow.addView(IconView(act, "copy", HomeTheme.TEXT), LinearLayout.LayoutParams(dp(act, 24), dp(act, 24)))
        box.addView(idRow, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 6) })

        if (s.isPremium && s.allowedFeatures.isNotEmpty()) {
            box.addView(text(act, (if (isAr) "الميزات المفعّلة: " else "Enabled features: ") + s.allowedFeatures.joinToString(", "),
                12f, HomeTheme.MUTED), LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 10) })
        }

        val row = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
        var saving = false
        val saveBtn = actionButton(act, if (isAr) "حفظ" else "Save", HomeTheme.PURPLE, Color.WHITE) {}
        saveBtn.setOnClickListener {
            if (saving) return@setOnClickListener
            val wanted = DeviceRepository.normalizeName(nameEdit.text.toString())
            if (wanted == s.userName && wanted.isNotEmpty()) { runCatching { d.dismiss() }; return@setOnClickListener }
            if (!DeviceRepository.isValidName(wanted)) {
                showNameError(if (isAr) "الاسم من 3 إلى 20 حرفاً (حروف وأرقام و _ . - فقط)" else "Name must be 3-20 characters (letters, digits, _ . - only)")
                return@setOnClickListener
            }
            saving = true
            saveBtn.alpha = 0.6f
            showNameError(if (isAr) "جارٍ التحقق من الاسم..." else "Checking name...", HomeTheme.MUTED)
            DeviceRepository.updateUserName(act, wanted) { res ->
                saving = false
                saveBtn.alpha = 1f
                if (act.isFinishing || act.isDestroyed || !d.isShowing) return@updateUserName
                when (res) {
                    NameResult.OK -> {
                        Toast.makeText(act, if (isAr) "تم حفظ الاسم" else "Name saved", Toast.LENGTH_SHORT).show()
                        runCatching { d.dismiss() }
                    }
                    NameResult.TAKEN -> showNameError(if (isAr) "هذا الاسم مستخدم بالفعل، اختر اسماً آخر" else "This name is already taken, choose another one")
                    NameResult.INVALID -> showNameError(if (isAr) "الاسم من 3 إلى 20 حرفاً (حروف وأرقام و _ . - فقط)" else "Name must be 3-20 characters (letters, digits, _ . - only)")
                    NameResult.OFFLINE -> showNameError(if (isAr) "لا يوجد اتصال بالخادم، حاول مرة أخرى" else "No connection to the server, try again")
                }
            }
        }
        row.addView(saveBtn, LinearLayout.LayoutParams(0, wrap, 1f))
        row.addView(View(act), LinearLayout.LayoutParams(dp(act, 10), 1))
        row.addView(actionButton(act, if (isAr) "إغلاق" else "Close", HomeTheme.TILE, HomeTheme.TEXT) { runCatching { d.dismiss() } },
            LinearLayout.LayoutParams(0, wrap, 1f))
        box.addView(row, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 18) })
        d.show()
    }

    /** نافذة «أدخل الكود»: 16 مربعاً (صفّان × 8) ثم زرّا Close و Activate. */
    fun showKeyEntry(act: Activity) {
        if (act.isFinishing || act.isDestroyed) return
        val isAr = ar(act)
        val (d, box) = baseDialog(act, false)
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.background = round(0xFF141418.toInt(), dp(act, 22).toFloat(), dp(act, 1), HomeTheme.STROKE)
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT

        box.addView(text(act, if (isAr) "أدخل الكود" else "Enter your code", 18f, HomeTheme.TEXT, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(match, wrap))
        box.addView(text(act, if (isAr) "اكتب مفتاح الاشتراك المكوّن من 16 خانة" else "Type your 16-character subscription key", 12f, HomeTheme.MUTED).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 4) })

        val holder = FrameLayout(act)
        val grid = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        val cells = ArrayList<TextView>(16)
        for (r in 0 until 2) {
            val line = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in 0 until 8) {
                val cell = text(act, "", 17f, HomeTheme.TEXT, true).apply {
                    gravity = Gravity.CENTER
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                cells.add(cell)
                line.addView(cell, LinearLayout.LayoutParams(0, dp(act, 42), 1f).apply { if (k > 0) marginStart = dp(act, 5) })
            }
            grid.addView(line, LinearLayout.LayoutParams(match, wrap).apply { if (r > 0) topMargin = dp(act, 8) })
        }
        holder.addView(grid, FrameLayout.LayoutParams(match, wrap))

        // حقل إدخال واحد شفاف فوق المربعات: يستقبل الكتابة واللصق ويوزّعها على المربعات
        val input = EditText(act).apply {
            setTextColor(Color.TRANSPARENT); setHintTextColor(Color.TRANSPARENT)
            background = null; isCursorVisible = false; isLongClickable = true
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            filters = arrayOf(InputFilter { src, start, end, _, _, _ ->
                val sb = StringBuilder()
                for (i in start until end) {
                    val ch = src[i].uppercaseChar()
                    if (ch in 'A'..'Z' || ch in '0'..'9') sb.append(ch)
                }
                if (sb.length == end - start && src.subSequence(start, end).toString() == sb.toString()) null else sb.toString()
            }, InputFilter.LengthFilter(16))
        }
        holder.addView(input, FrameLayout.LayoutParams(match, ViewGroup.LayoutParams.MATCH_PARENT))
        box.addView(holder, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 16) })

        val msg = text(act, "", 13f, HomeTheme.MUTED, true).apply { gravity = Gravity.CENTER; visibility = View.GONE }
        box.addView(msg, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 12) })
        fun say(t: String?, color: Int) {
            if (t == null) { msg.visibility = View.GONE; return }
            msg.text = t; msg.setTextColor(color); msg.visibility = View.VISIBLE
        }

        var errorState = false
        fun render() {
            val v = input.text?.toString() ?: ""
            for (i in 0 until 16) {
                val c = cells[i]
                c.text = if (i < v.length) v[i].toString() else ""
                val active = i == v.length.coerceAtMost(15) && input.hasFocus()
                val border = when {
                    errorState -> HomeTheme.RED
                    active -> HomeTheme.PURPLE
                    i < v.length -> 0xFF4B4B57.toInt()
                    else -> HomeTheme.STROKE
                }
                c.background = round(HomeTheme.TILE, dp(act, 8).toFloat(), dp(act, if (active) 2 else 1), border)
            }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) {
                if (errorState) { errorState = false; say(null, HomeTheme.MUTED) }
                render()
                input.setSelection(input.text?.length ?: 0)
            }
        })
        input.setOnFocusChangeListener { _, _ -> render() }
        render()

        val paste = text(act, if (isAr) "لصق" else "Paste", 13f, HomeTheme.BLUE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(act, 10), dp(act, 6), dp(act, 10), dp(act, 6))
            setOnClickListener {
                val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(act)?.toString() }.getOrNull().orEmpty()
                val clean = clip.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(16)
                if (clean.isEmpty()) say(if (isAr) "لا يوجد كود في الحافظة" else "No code in the clipboard", HomeTheme.MUTED)
                else input.setText(clean)
            }
        }
        box.addView(paste, LinearLayout.LayoutParams(wrap, wrap).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(act, 6) })

        val row = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
        var busy = false
        val close = actionButton(act, if (isAr) "إغلاق" else "Close", 0xFF3A3A44.toInt(), HomeTheme.TEXT) { runCatching { d.dismiss() } }
        val activate = actionButton(act, if (isAr) "تفعيل" else "Activate", HomeTheme.PURPLE, Color.WHITE) {}
        activate.setOnClickListener {
            if (busy) return@setOnClickListener
            val code = input.text?.toString() ?: ""
            if (code.length != 16) {
                errorState = true; render()
                say(if (isAr) "الكود يجب أن يكون 16 خانة" else "The code must be 16 characters", HomeTheme.RED)
                return@setOnClickListener
            }
            busy = true
            activate.alpha = 0.6f
            say(if (isAr) "جارٍ التفعيل..." else "Activating...", HomeTheme.MUTED)
            DeviceRepository.redeemKey(act, code) { res ->
                busy = false
                activate.alpha = 1f
                if (act.isFinishing || act.isDestroyed || !d.isShowing) {
                    if (res.status == RedeemStatus.OK && !act.isFinishing && !act.isDestroyed)
                        Toast.makeText(act, if (isAr) "تم التفعيل: أضيف ${res.daysAdded} يوم" else "Activated: ${res.daysAdded} days added", Toast.LENGTH_LONG).show()
                    return@redeemKey
                }
                when (res.status) {
                    RedeemStatus.OK -> {
                        say(if (isAr) "تم التفعيل بنجاح ✓ أضيف ${res.daysAdded} يوم إلى اشتراكك" else "Activated ✓ ${res.daysAdded} days added to your subscription", HomeTheme.GREEN)
                        input.isEnabled = false
                        activate.isEnabled = false; activate.alpha = 0.4f
                        Toast.makeText(act, if (isAr) "تم التفعيل: أضيف ${res.daysAdded} يوم" else "Activated: ${res.daysAdded} days added", Toast.LENGTH_LONG).show()
                    }
                    else -> {
                        errorState = true; render()
                        say(when (res.status) {
                            RedeemStatus.USED -> if (isAr) "هذا المفتاح مستخدم من قبل ولا يمكن إدخاله مرة أخرى" else "This key has already been used"
                            RedeemStatus.NOT_FOUND, RedeemStatus.INVALID -> if (isAr) "المفتاح غير صحيح" else "Invalid key"
                            RedeemStatus.LOCKED -> if (isAr) "محاولات خاطئة كثيرة، حاول بعد 10 دقائق" else "Too many wrong attempts, try again in 10 minutes"
                            RedeemStatus.INACTIVE -> if (isAr) "هذا الجهاز موقوف. تواصل مع المطور" else "This device is suspended. Contact the developer"
                            RedeemStatus.NO_DEVICE -> if (isAr) "لم يُسجَّل جهازك بعد، انتظر ثوانٍ ثم حاول" else "Your device is not registered yet, wait a few seconds and retry"
                            else -> if (isAr) "لا يوجد اتصال بالخادم، حاول مرة أخرى" else "No connection to the server, try again"
                        }, HomeTheme.RED)
                    }
                }
            }
        }
        row.addView(close, LinearLayout.LayoutParams(0, wrap, 1f))
        row.addView(View(act), LinearLayout.LayoutParams(dp(act, 12), 1))
        row.addView(activate, LinearLayout.LayoutParams(0, wrap, 1f))
        box.addView(row, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 14) })

        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        d.show()
        input.requestFocus()
    }

    /** نافذة الأذونات: إذن الظهور فوق التطبيقات + إذن تثبيت التطبيقات (اختياري). */
    fun showPermissions(act: Activity) {
        if (act.isFinishing || act.isDestroyed) return
        val isAr = ar(act)
        val (d, box) = baseDialog(act, false)
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT

        box.addView(text(act, if (isAr) "الأذونات" else "Permissions", 18f, HomeTheme.TEXT, true), LinearLayout.LayoutParams(match, wrap))
        box.addView(text(act, if (isAr) "يمكنك مراجعة أذونات التطبيق وتفعيلها من هنا." else "Review and enable the app permissions here.", 12f, HomeTheme.MUTED),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 4) })

        val refreshers = ArrayList<() -> Unit>()
        // state: نص الحالة ولونه وكلمة الزر حين تكون الحالة غير «مفعّل/غير مفعّل»
        fun permRow(icon: String, title: String, sub: String, granted: () -> Boolean, open: () -> Unit, state: () -> Triple<String, Int, String>? = { null }) {
            val r = LinearLayout(act).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(act, 12), dp(act, 12), dp(act, 12), dp(act, 12))
                background = round(HomeTheme.TILE, dp(act, 14).toFloat(), dp(act, 1), HomeTheme.STROKE)
            }
            r.addView(IconView(act, icon, HomeTheme.TEXT), LinearLayout.LayoutParams(dp(act, 30), dp(act, 30)))
            val t = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(act, 12), 0, dp(act, 12), 0) }
            t.addView(text(act, title, 14f, HomeTheme.TEXT, true))
            t.addView(text(act, sub, 11f, HomeTheme.MUTED))
            val status = text(act, "", 11f, HomeTheme.GREEN, true)
            t.addView(status, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(act, 3) })
            r.addView(t, LinearLayout.LayoutParams(0, wrap, 1f))
            val btn = text(act, "", 13f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(act, 12), dp(act, 8), dp(act, 12), dp(act, 8))
                setOnClickListener { open() }
            }
            r.addView(btn, LinearLayout.LayoutParams(wrap, wrap))
            r.setOnClickListener { open() }
            val refresh: () -> Unit = {
                val ok = runCatching { granted() }.getOrDefault(false)
                status.text = if (ok) (if (isAr) "مفعّل ✓" else "Enabled ✓") else (if (isAr) "غير مفعّل" else "Not enabled")
                status.setTextColor(if (ok) HomeTheme.GREEN else HomeTheme.RED)
                btn.text = if (ok) (if (isAr) "فتح" else "Open") else (if (isAr) "تفعيل" else "Enable")
                btn.background = round(if (ok) 0xFF3A3A44.toInt() else HomeTheme.PURPLE, dp(act, 10).toFloat())
                runCatching { state() }.getOrNull()?.let { (s, c, b) ->
                    status.text = s; status.setTextColor(c); btn.text = b
                    btn.background = round(HomeTheme.PURPLE, dp(act, 10).toFloat())
                }
            }
            refreshers.add(refresh)
            refresh()
            box.addView(r, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 12) })
        }

        permRow("shield",
            if (isAr) "الظهور فوق التطبيقات الأخرى" else "Display over other apps",
            if (isAr) "مطلوب لتشغيل خطوط التصويب فوق اللعبة" else "Required to show the aim lines over the game",
            { Settings.canDrawOverlays(act) },
            { openSettings(act, Settings.ACTION_MANAGE_OVERLAY_PERMISSION) })
        permRow("book",
            if (isAr) "تثبيت التطبيقات من مصادر غير معروفة" else "Install unknown apps",
            if (isAr) "اختياري: يسهّل تثبيت تحديثات التطبيق" else "Optional: makes installing app updates easier",
            { act.packageManager.canRequestPackageInstalls() },
            { openSettings(act, Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES) })
        permRow("play",
            if (isAr) "تسديد تلقائي" else "Auto shot",
            if (isAr) "اختياري: لمن يريد أن يسدد شيتو بنفسه على طاولات التدريب. لا يعمل في المباريات على الإنترنت" else "Optional: lets Cheto take the shot itself on practice tables. Doesn't work in online matches",
            { PracticeHands.isEnabled(act) },
            { showPracticeHands(act) },
            // مفعّل في الهاتف لكن الهاتف أغلق خدمته: لا نقول «مفعّل» وهو لا يعمل
            { if (PracticeHands.isStopped(act)) Triple(if (isAr) "أوقفه الهاتف: أطفئه ثم شغّله" else "Stopped by the phone: turn it off and on", HomeTheme.RED, if (isAr) "إصلاح" else "Fix") else null })
        if (KeepAlive.needed(act)) permRow("shield",
            if (isAr) "التشغيل التلقائي" else "Autostart",
            if (isAr) "لمن يستخدم «تسديد تلقائي»: يمنع الهاتف من إيقاف إذنه، فيكفي تفعيله مرة واحدة" else "For \"Auto shot\": stops the phone from turning its permission off, so allowing it once is enough",
            { KeepAlive.allowed(act) ?: false },
            { showKeepAlive(act) },
            {
                // هواتف لا تخبرنا بالحالة: لا ندّعي أنه مفعّل
                if (KeepAlive.allowed(act) != null) null
                else if (KeepAlive.opened(act)) Triple(if (isAr) "تأكد أنه مُشغَّل لهذا التطبيق" else "Make sure it is on for this app", 0xFFFBBF24.toInt(), if (isAr) "فتح" else "Open")
                else Triple(if (isAr) "غير مؤكد: افتحه وشغّله" else "Unknown: open it and turn it on", 0xFFFBBF24.toInt(), if (isAr) "فتح" else "Open")
            })

        // عند العودة من شاشة الإعدادات تُحدَّث حالة الإذنين تلقائياً
        // وتُراجَع كل ثانيتين ما دامت النافذة ظاهرة: خدمة التسديد تبدأ بعد تفعيل الإذن بلحظات
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { has -> if (has) refreshers.forEach { it() } }
        val again = object : Runnable {
            override fun run() {
                if (!d.isShowing) return
                refreshers.forEach { it() }
                box.postDelayed(this, 2000L)
            }
        }
        d.setOnShowListener { d.window?.decorView?.viewTreeObserver?.addOnWindowFocusChangeListener(focusListener); box.postDelayed(again, 2000L) }
        d.setOnDismissListener { box.removeCallbacks(again); runCatching { d.window?.decorView?.viewTreeObserver?.removeOnWindowFocusChangeListener(focusListener) } }

        box.addView(actionButton(act, if (isAr) "إغلاق" else "Close", 0xFF3A3A44.toInt(), HomeTheme.TEXT) { runCatching { d.dismiss() } },
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 16) })
        d.show()
    }

    /** شرح إذن التسديد التلقائي قبل فتح إعدادات الهاتف */
    private fun showPracticeHands(act: Activity) {
        if (act.isFinishing || act.isDestroyed) return
        val isAr = ar(act)
        val (d, box) = baseDialog(act, false)
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        fun line(s: String, color: Int = HomeTheme.MUTED) = box.addView(text(act, s, 13f, color), LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 10) })
        box.addView(text(act, if (isAr) "تسديد تلقائي" else "Auto shot", 18f, HomeTheme.TEXT, true), LinearLayout.LayoutParams(match, wrap))
        line(if (isAr) "يدير شيتو العصا ويسحبها ويسدد الضربة المقترحة بدلاً منك، على طاولات التدريب فقط: اللعب وحدك، وطاولات «اللاعب الأول / اللاعب الثاني»، والطاولات التي لا يظهر أعلاها لاعبون. لا يعمل في أي مباراة على الإنترنت." else "Cheto turns the cue, pulls it and takes the suggested shot for you, on practice tables only: playing alone, \"Player 1 / Player 2\" tables, and tables with no players shown at the top. It doesn't work in any online match.")
        line(if (isAr) "لذلك يحتاج إذن «إمكانية الوصول» من الهاتف، وهو يسمح بتحريك إصبع على الشاشة. لا نقرأ به محتوى شاشتك ولا كتابتك." else "For that it needs the phone's \"Accessibility\" permission, which allows moving a finger on the screen. We don't use it to read your screen or your typing.")
        line(if (isAr) "المس الشاشة في أي لحظة فيترك لك العصا لحظة ثم يكمل. وللإيقاف اضغط ⏸." else "Touch the screen at any moment and it leaves the cue to you for a moment, then goes on. Tap ⏸ to stop it.")
        line(if (isAr) "قد تعتبر اللعبة أي أداة تلعب بدلاً منك مخالفة لشروطها، حتى في التدريب. الاستخدام على مسؤوليتك." else "The game may treat any tool that plays for you as against its terms, even in practice. Use it at your own risk.", 0xFFFBBF24.toInt())
        if (PracticeHands.isStopped(act)) {
            line(if (isAr) "الإذن مفعّل لكن الهاتف أغلق خدمته من الخلفية. اضغط «متابعة» ← التطبيقات المثبتة ← ${AppConfig.APP_NAME} ← أطفئه ثم شغّله." else "The permission is on, but the phone closed its service in the background. Tap Continue > Installed apps > ${AppConfig.APP_NAME} > turn it off, then on.", HomeTheme.RED)
            KeepAlive.lastClosed(act, isAr)?.let { line(it) }
            if (KeepAlive.needed(act)) line(if (isAr) "وكي لا يتكرر هذا: شغّل «التشغيل التلقائي» من نافذة الأذونات (مرة واحدة)." else "So it doesn't happen again: turn on \"Autostart\" from the Permissions window (once).", HomeTheme.TEXT)
        } else line(if (isAr) "الخطوات: اضغط «متابعة» ← التطبيقات المثبتة ← ${AppConfig.APP_NAME} ← تفعيل." else "Steps: tap Continue > Installed apps > ${AppConfig.APP_NAME} > turn it on.", HomeTheme.TEXT)
        if (android.os.Build.VERSION.SDK_INT >= 33) line(if (isAr) "إن ظهرت رسالة «إعداد محظور»: افتح «معلومات التطبيق» من الزر أدناه ← النقاط الثلاث ⋮ ← «السماح بالإعدادات المحظورة»، ثم أعد المحاولة." else "If you see \"Restricted setting\": open App info with the button below > ⋮ > \"Allow restricted settings\", then try again.")
        box.addView(actionButton(act, if (isAr) "متابعة" else "Continue", HomeTheme.PURPLE, Color.WHITE) {
            runCatching { d.dismiss() }
            if (!tryStart(act, listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))) Toast.makeText(act, if (isAr) "تعذر فتح الإعدادات" else "Could not open settings", Toast.LENGTH_LONG).show()
        }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 16) })
        if (android.os.Build.VERSION.SDK_INT >= 33) box.addView(actionButton(act, if (isAr) "معلومات التطبيق" else "App info", 0xFF3A3A44.toInt(), HomeTheme.TEXT) {
            tryStart(act, listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${act.packageName}"))))
        }, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 8) })
        box.addView(actionButton(act, if (isAr) "إلغاء" else "Cancel", 0xFF3A3A44.toInt(), HomeTheme.TEXT) { runCatching { d.dismiss() } },
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 8) })
        d.show()
    }

    /** «التشغيل التلقائي»: مرة واحدة، ويبقى بعد التحديثات. التطبيق لا يستطيع تشغيله بنفسه، يفتح صفحته فقط */
    private fun showKeepAlive(act: Activity) {
        if (act.isFinishing || act.isDestroyed) return
        val isAr = ar(act)
        val (d, box) = baseDialog(act, false)
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        fun line(s: String, color: Int = HomeTheme.MUTED) = box.addView(text(act, s, 13f, color), LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 10) })
        fun open(pages: List<Intent>) {
            KeepAlive.markOpened(act)
            if (!tryStart(act, pages)) Toast.makeText(act, if (isAr) "تعذر فتح الإعدادات" else "Could not open settings", Toast.LENGTH_LONG).show()
        }
        box.addView(text(act, if (isAr) "التشغيل التلقائي" else "Autostart", 18f, HomeTheme.TEXT, true), LinearLayout.LayoutParams(match, wrap))
        line(if (isAr) "هاتفك يغلق التطبيقات من الخلفية ويمنعها من العودة، فيتوقف إذن «تسديد تلقائي» وهو يبدو مفعّلاً. هذه الخطوات مرة واحدة فقط، وتبقى بعد تحديث التطبيق:" else "Your phone closes apps in the background and stops them from coming back, so the \"Auto shot\" permission stops while it still looks on. These steps are done once and stay after app updates:")
        line(if (isAr) "1. التشغيل التلقائي: ابحث عن ${AppConfig.APP_NAME} وشغّله." else "1. Autostart: find ${AppConfig.APP_NAME} and turn it on.", HomeTheme.TEXT)
        line(if (isAr) "2. البطارية: اختر «بلا قيود»." else "2. Battery: choose \"No restrictions\".", HomeTheme.TEXT)
        line(if (isAr) "3. إن كان الإذن متوقفاً الآن: أطفئه وشغّله مرة أخيرة." else "3. If the permission is stopped now: turn it off and on one last time.", HomeTheme.TEXT)
        line(if (isAr) "ولا تغلق التطبيق من قائمة التطبيقات الأخيرة، أو اقفله فيها 🔒: ضغطة طويلة عليه ثم القفل." else "And don't swipe the app away from recent apps, or lock it there 🔒: press and hold it, then the lock.")
        KeepAlive.lastClosed(act, isAr)?.let { line(it) }
        box.addView(actionButton(act, if (isAr) "1. التشغيل التلقائي" else "1. Autostart", HomeTheme.PURPLE, Color.WHITE) { open(KeepAlive.startPages(act)) },
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 16) })
        box.addView(actionButton(act, if (isAr) "2. البطارية" else "2. Battery", HomeTheme.PURPLE, Color.WHITE) { open(KeepAlive.batteryPages(act)) },
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 8) })
        box.addView(actionButton(act, if (isAr) "إغلاق" else "Close", 0xFF3A3A44.toInt(), HomeTheme.TEXT) { runCatching { d.dismiss() } },
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 8) })
        d.show()
    }

    private fun openSettings(act: Activity, action: String) {
        val ok = tryStart(act, listOf(
            Intent(action, Uri.parse("package:${act.packageName}")),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${act.packageName}"))
        ))
        if (!ok) Toast.makeText(act, if (ar(act)) "تعذر فتح الإعدادات" else "Could not open settings", Toast.LENGTH_LONG).show()
    }

    fun subscribeMessage(ctx: Context, s: DeviceState): String {
        val name = s.userName.ifBlank { if (ar(ctx)) "بدون اسم" else "No name" }
        return if (ar(ctx))
            "مرحباً، أرغب في تفعيل الاشتراك لتطبيق ${AppConfig.APP_NAME}.\nاسمي: $name\nالـ ID الخاص بي: ${s.shownId()}"
        else
            "Hello, I would like to activate the subscription for ${AppConfig.APP_NAME}.\nMy name: $name\nMy ID: ${s.shownId()}"
    }

    private fun tryStart(act: Activity, intents: List<Intent>): Boolean {
        for (i in intents) {
            try { act.startActivity(i); return true } catch (e: Exception) { }
        }
        return false
    }

    fun openWhatsApp(act: Activity, msg: String?) {
        val q = if (msg != null) "?text=" + Uri.encode(msg) else ""
        val uri = Uri.parse("https://wa.me/${AppConfig.WHATSAPP_NUMBER}$q")
        val ok = tryStart(act, listOf(
            Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp"),
            Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp.w4b"),
            Intent(Intent.ACTION_VIEW, uri)
        ))
        if (!ok) Toast.makeText(act, if (ar(act)) "تعذر فتح واتساب" else "Could not open WhatsApp", Toast.LENGTH_LONG).show()
    }

    fun openTelegram(act: Activity, msg: String?) {
        if (!AppConfig.isTelegramConfigured()) {
            Toast.makeText(act, if (ar(act)) "التليجرام غير مضبوط بعد" else "Telegram is not set up yet", Toast.LENGTH_SHORT).show()
            return
        }
        val u = AppConfig.TELEGRAM_USERNAME.removePrefix("@")
        if (msg != null) {
            // التليجرام لا يضمن تعبئة الرسالة في كل الإصدارات، لذلك ننسخها للحافظة احتياطياً
            val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Message", msg))
            Toast.makeText(act, if (ar(act)) "نُسخت الرسالة، الصقها إن لم تظهر" else "Message copied; paste it if it does not appear", Toast.LENGTH_LONG).show()
        }
        val q = if (msg != null) "&text=" + Uri.encode(msg) else ""
        val ok = tryStart(act, listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=$u$q")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$u" + (if (msg != null) "?text=" + Uri.encode(msg) else "")))
        ))
        if (!ok) Toast.makeText(act, if (ar(act)) "تعذر فتح تليجرام" else "Could not open Telegram", Toast.LENGTH_LONG).show()
    }

    /** يفتح بوت الشراء على جهاز المستخدم: يختار الباقة ووسيلة الدفع، ويُفعَّل الاشتراك على هذا الجهاز تلقائياً بعد الدفع. */
    fun openBot(act: Activity, s: DeviceState) {
        if (!AppConfig.isBotConfigured()) {
            Toast.makeText(act, if (ar(act)) "البوت غير مضبوط بعد" else "The bot is not set up yet", Toast.LENGTH_SHORT).show()
            return
        }
        val u = AppConfig.TELEGRAM_BOT_USERNAME.removePrefix("@")
        val start = AppConfig.botStartParam(s.publicId)
        val ok = tryStart(act, listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=$u&start=$start")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$u?start=$start"))
        ))
        if (!ok) Toast.makeText(act, if (ar(act)) "تعذر فتح تليجرام" else "Could not open Telegram", Toast.LENGTH_LONG).show()
    }

    fun openEmail(act: Activity, msg: String) {
        if (!AppConfig.isEmailConfigured()) {
            Toast.makeText(act, if (ar(act)) "البريد غير مضبوط بعد" else "Email is not set up yet", Toast.LENGTH_SHORT).show()
            return
        }
        val subject = if (ar(act)) "تفعيل اشتراك ${AppConfig.APP_NAME}" else "${AppConfig.APP_NAME} subscription"
        val uri = Uri.parse("mailto:${AppConfig.SUPPORT_EMAIL}?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(msg))
        val i = Intent(Intent.ACTION_SENDTO, uri)
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, msg)
        if (!tryStart(act, listOf(i))) Toast.makeText(act, if (ar(act)) "لا يوجد تطبيق بريد" else "No email app found", Toast.LENGTH_LONG).show()
    }

    fun showSubscribe(act: Activity) {
        if (act.isFinishing) return
        val s = DeviceRepository.init(act)
        val isAr = ar(act)
        val (d, box) = baseDialog(act, true)
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT

        box.addView(View(act).apply { background = round(HomeTheme.STROKE, dp(act, 3).toFloat()) },
            LinearLayout.LayoutParams(dp(act, 44), dp(act, 5)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        val title = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        title.addView(IconView(act, "crown"), LinearLayout.LayoutParams(dp(act, 30), dp(act, 30)))
        title.addView(text(act, if (s.isFreeForAllOnly()) (if (isAr) "احترافي مفعّل للجميع حالياً" else "Pro is free for everyone now")
            else if (s.isPremium) (if (isAr) "اشتراكك VIP مفعّل" else "Your VIP is active")
            else (if (isAr) "تفعيل الاشتراك" else "Get Subscription"), 18f, HomeTheme.TEXT, true).apply { setPadding(dp(act, 10), 0, dp(act, 10), 0) })
        box.addView(title, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 14) })
        box.addView(text(act, if (isAr) "اختر وسيلة التواصل، وستصلني رسالة جاهزة فيها اسمك ومعرف جهازك."
            else "Choose a contact method. A ready message with your name and device ID will be prepared.", 13f, HomeTheme.MUTED),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 6) })

        val idRow = text(act, "ID: ${s.shownId()}", 17f, HomeTheme.GOLD, true).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER; layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(act, 10), dp(act, 10), dp(act, 10), dp(act, 10))
            background = round(HomeTheme.TILE, dp(act, 10).toFloat())
            setOnClickListener { copyId(act, DeviceRepository.state ?: s) }
        }
        box.addView(idRow, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 12) })
        box.addView(entryKeyButton(act, false) { runCatching { d.dismiss() }; showKeyEntry(act) },
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 10) })

        val msg = subscribeMessage(act, s)
        fun option(icon: String, label: String, sub: String, go: () -> Unit) {
            val r = LinearLayout(act).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(act, 12), dp(act, 12), dp(act, 12), dp(act, 12))
                background = round(HomeTheme.TILE, dp(act, 14).toFloat(), dp(act, 1), HomeTheme.STROKE)
                setOnClickListener { runCatching { d.dismiss() }; go() }
            }
            r.addView(IconView(act, icon), LinearLayout.LayoutParams(dp(act, 40), dp(act, 40)))
            val t = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(act, 12), 0, dp(act, 12), 0) }
            t.addView(text(act, label, 15f, HomeTheme.TEXT, true))
            t.addView(text(act, sub, 12f, HomeTheme.MUTED))
            r.addView(t, LinearLayout.LayoutParams(0, wrap, 1f))
            box.addView(r, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 10) })
        }
        option("whatsapp", if (isAr) "واتساب" else "WhatsApp", "+${AppConfig.WHATSAPP_NUMBER}") { openWhatsApp(act, msg) }
        if (AppConfig.isTelegramConfigured())
            option("telegram", if (isAr) "تليجرام" else "Telegram", "@${AppConfig.TELEGRAM_USERNAME.removePrefix("@")}") { openTelegram(act, msg) }
        if (AppConfig.isEmailConfigured())
            option("mail", if (isAr) "البريد الإلكتروني" else "Email", AppConfig.SUPPORT_EMAIL) { openEmail(act, msg) }
        // آخر زر: الشراء الفوري من البوت على هذا الجهاز مباشرة (كل وسائل الدفع)
        if (AppConfig.isBotConfigured())
            option("telegram", if (isAr) "اشترِ عبر البوت • تفعيل فوري" else "Buy via bot • Instant activation",
                if (isAr) "@${AppConfig.TELEGRAM_BOT_USERNAME.removePrefix("@")} • كل طرق الدفع"
                else "@${AppConfig.TELEGRAM_BOT_USERNAME.removePrefix("@")} • All payment methods") {
                openBot(act, DeviceRepository.state ?: s)
            }
        d.show()
    }
}

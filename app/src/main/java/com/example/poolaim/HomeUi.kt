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
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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

    fun statusLabel(ctx: Context, s: DeviceState): String = when {
        !s.isActive -> if (ar(ctx)) "موقوف" else "Suspended"
        s.isPremium -> "Active - VIP/Premium"
        else -> "Active - Free"
    }

    fun copyId(ctx: Context, id: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Device ID", id))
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
            val w = (act.resources.displayMetrics.widthPixels * if (bottom) 1f else 0.9f).toInt()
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
        val nameEdit = EditText(act).apply {
            setText(s.userName); setSingleLine(true); textSize = 15f
            setTextColor(HomeTheme.TEXT); setHintTextColor(HomeTheme.MUTED)
            hint = if (isAr) "اكتب اسمك" else "Enter your name"
            filters = arrayOf(InputFilter.LengthFilter(40))
            setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10))
            background = round(HomeTheme.TILE, dp(act, 10).toFloat(), dp(act, 1), HomeTheme.STROKE)
        }
        box.addView(nameEdit, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 6) })

        box.addView(text(act, "Device ID", 13f, HomeTheme.MUTED),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 14) })
        val idRow = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10))
            background = round(HomeTheme.TILE, dp(act, 10).toFloat(), dp(act, 1), HomeTheme.STROKE)
            isClickable = true
            setOnClickListener { copyId(act, s.deviceId) }
        }
        idRow.addView(text(act, s.deviceId, 17f, HomeTheme.GOLD, true).apply { typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) },
            LinearLayout.LayoutParams(0, wrap, 1f))
        idRow.addView(IconView(act, "copy", HomeTheme.TEXT), LinearLayout.LayoutParams(dp(act, 24), dp(act, 24)))
        box.addView(idRow, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 6) })

        if (s.isPremium && s.allowedFeatures.isNotEmpty()) {
            box.addView(text(act, (if (isAr) "الميزات المفعّلة: " else "Enabled features: ") + s.allowedFeatures.joinToString(", "),
                12f, HomeTheme.MUTED), LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 10) })
        }

        val row = LinearLayout(act).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(actionButton(act, if (isAr) "حفظ" else "Save", HomeTheme.PURPLE, Color.WHITE) {
            DeviceRepository.updateUserName(act, nameEdit.text.toString()) { ok ->
                if (!act.isFinishing && !act.isDestroyed) {
                    Toast.makeText(act,
                        if (ok) (if (isAr) "تم حفظ الاسم" else "Name saved")
                        else (if (isAr) "حُفظ الاسم على الجهاز، وسيُرفع للخادم عند الاتصال" else "Saved on device; it will sync when online"),
                        Toast.LENGTH_SHORT).show()
                }
            }
            runCatching { d.dismiss() }
        }, LinearLayout.LayoutParams(0, wrap, 1f))
        row.addView(View(act), LinearLayout.LayoutParams(dp(act, 10), 1))
        row.addView(actionButton(act, if (isAr) "إغلاق" else "Close", HomeTheme.TILE, HomeTheme.TEXT) { runCatching { d.dismiss() } },
            LinearLayout.LayoutParams(0, wrap, 1f))
        box.addView(row, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 18) })
        d.show()
    }

    fun subscribeMessage(ctx: Context, s: DeviceState): String {
        val name = s.userName.ifBlank { if (ar(ctx)) "بدون اسم" else "No name" }
        return if (ar(ctx))
            "مرحباً، أرغب في تفعيل الاشتراك لتطبيق ${AppConfig.APP_NAME}.\nاسمي: $name\nمعرف جهازي هو: ${s.deviceId}"
        else
            "Hello, I would like to activate the subscription for ${AppConfig.APP_NAME}.\nMy name: $name\nMy device ID is: ${s.deviceId}"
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
        title.addView(text(act, if (s.isPremium) (if (isAr) "اشتراكك VIP مفعّل" else "Your VIP is active")
            else (if (isAr) "تفعيل الاشتراك" else "Get Subscription"), 18f, HomeTheme.TEXT, true).apply { setPadding(dp(act, 10), 0, dp(act, 10), 0) })
        box.addView(title, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 14) })
        box.addView(text(act, if (isAr) "اختر وسيلة التواصل، وستصلني رسالة جاهزة فيها اسمك ومعرف جهازك."
            else "Choose a contact method. A ready message with your name and device ID will be prepared.", 13f, HomeTheme.MUTED),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 6) })

        val idRow = text(act, "ID: ${s.deviceId}", 15f, HomeTheme.GOLD, true).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER; layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(act, 10), dp(act, 10), dp(act, 10), dp(act, 10))
            background = round(HomeTheme.TILE, dp(act, 10).toFloat())
            setOnClickListener { copyId(act, s.deviceId) }
        }
        box.addView(idRow, LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(act, 12) })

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
        d.show()
    }
}

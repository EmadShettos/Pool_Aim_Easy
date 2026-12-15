package com.example.poolaim

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.hypot
import kotlin.math.min

object Lang {
    const val PREFS = "pool_aim"
    const val KEY = "lang_ar"

    fun isAr(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun set(ctx: Context, ar: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, ar).apply()
    }

    fun t(ctx: Context, k: String): String {
        val m = if (isAr(ctx)) AR else EN
        return m[k] ?: EN[k] ?: k
    }

    private val EN = mapOf(
        "grant" to "1) Grant overlay permission",
        "start" to "2) Start overlay",
        "stop_overlay" to "Stop overlay",
        "how_to_play" to "How to play",
        "exit" to "Exit",
        "lang_en_btn" to "English",
        "lang_ar_btn" to "Arabic",
        "dev" to "Developed by Emad Shettos",
        "whatsapp" to "WhatsApp: +201093532277",
        "grant_first" to "Grant overlay permission first",
        "help_steps" to "1) Grant overlay permission.  2) Start overlay.  3) Open your table, tap the small ball icon to show the menu, then match the rectangle to the table.",
        "back_top" to "Back to top",
        "h_rect" to "Rectangle",
        "d_rect" to "Drag the two white corner circles until the rectangle matches the table. Use Lock rectangle to freeze it, Hide rect to hide it, and Reset to start over.",
        "h_touch" to "Touch circles",
        "d_touch" to "Drag the red circle beside each dot to move it. The white ring is the grab area. C is the cue ball and 8 is the target ball.",
        "h_single" to "1 Line",
        "d_single" to "A black line runs from C through 8 so you can see your aim direction.",
        "h_bank" to "2 Line",
        "d_bank" to "Extends the aim line off a cushion, up to 2 banks.",
        "h_pockets" to "Pocket lines",
        "d_pockets" to "Drag the center dot. Lines run from it to all six pockets.",
        "h_ghost" to "Ghost ball",
        "d_ghost" to "Open the Ghost ball menu and tick the box to show the best pocket line and the ghost circle. Use Distance and Size to adjust the circle.",
        "m_hide_all" to "Hide all",
        "m_show_all" to "Show",
        "m_rotate" to "Rotate 🔄",
        "m_portrait" to "Portrait 📱",
        "m_stop" to "Stop",
        "m_hide_rect" to "Hide rect",
        "m_show_rect" to "Show rect",
        "m_lock" to "Lock rectangle",
        "m_unlock" to "Unlock rectangle",
        "m_reset" to "Reset",
        "m_theme" to "Theme",
        "m_force" to "Force (cue & power)",
        "m_f_normal" to "Normal",
        "m_f_pro" to "Pro",
        "m_f_pro_locked" to "Pro mode is for subscribers only",
        "m_capture" to "Protection",
        "m_capture_on" to "Hidden from screenshots and screen recording",
        "m_capture_off" to "Visible in screenshots and screen recording",
        "m_f_cue" to "Cue force",
        "m_f_power" to "Power",
        "m_f_hint" to "Put C on the centre of the white ball and 8 on the centre of the target ball. The line ends where the ball stops.",
        "m_line_plus" to "Line +",
        "m_line_minus" to "Line -",
        "m_ghost" to "Ghost ball",
        "m_c8_title" to "C-8 line (Bank Shot)",
        "m_c8" to "C-8 line",
        "m_line" to "Line",
        "m_glow" to "Guide line glow",
        "m_transparency" to "Transparency",
        "m_distance" to "Distance",
        "m_size" to "Size",
        "m_pockets" to "Pocket lines",
        "m_hud" to "HUD",
        "m_snap" to "Snap to pockets",
        "hud_locked" to "Rect locked",
        "hud_unlocked" to "Rect unlocked",
        "hud_cut" to "Cut",
        "hud_pocket" to "pocket",
        "hud_banks" to "bank(s)",
        "hud_pocketed" to "pocketed"
    )

    private val AR = mapOf(
        "grant" to "1) منح إذن العرض فوق التطبيقات",
        "start" to "2) تشغيل العرض",
        "stop_overlay" to "إيقاف العرض",
        "how_to_play" to "كيف تلعب",
        "exit" to "خروج",
        "lang_en_btn" to "الإنجليزية",
        "lang_ar_btn" to "العربية",
        "dev" to "إعداد بواسطة المطور Emad Shettos",
        "whatsapp" to "WhatsApp: +201093532277",
        "grant_first" to "امنح إذن العرض فوق التطبيقات أولاً",
        "help_steps" to "1) امنح إذن العرض فوق التطبيقات.  2) شغّل العرض.  3) افتح الطاولة داخل اللعبة، واضغط على أيقونة الكرة الصغيرة لإظهار القائمة، ثم اضبط المستطيل ليطابق الطاولة.",
        "back_top" to "العودة للأعلى",
        "h_rect" to "المستطيل",
        "d_rect" to "اسحب الدائرتين البيضاوين في الزاويتين حتى يطابق المستطيل الطاولة. استخدم قفل المستطيل لتثبيته، وإخفاء المستطيل لإخفائه، وإعادة الضبط للبدء من جديد.",
        "h_touch" to "دوائر اللمس",
        "d_touch" to "اسحب الدائرة الحمراء بجوار كل نقطة لتحريكها. الحلقة البيضاء هي منطقة اللمس. C هي الكرة البيضاء و8 هي الكرة المستهدفة.",
        "h_single" to "خط 1",
        "d_single" to "خط أسود يمتد من C عبر 8 ليوضح لك اتجاه التصويب.",
        "h_bank" to "خط 2",
        "d_bank" to "يمتد خط التصويب بعد الارتداد عن الجدار، حتى ارتدادين.",
        "h_pockets" to "خطوط الجيوب",
        "d_pockets" to "اسحب النقطة المركزية. تمتد خطوط منها إلى الجيوب الستة.",
        "h_ghost" to "الكرة الشبحية",
        "d_ghost" to "افتح قائمة الكرة الشبحية وعلّم المربع لإظهار أفضل خط للجيب والدائرة الشبحية. استخدم المسافة والحجم لضبط الدائرة.",
        "m_hide_all" to "إخفاء الكل",
        "m_show_all" to "إظهار",
        "m_rotate" to "تدوير 🔄",
        "m_portrait" to "طولي 📱",
        "m_stop" to "إيقاف",
        "m_hide_rect" to "إخفاء المستطيل",
        "m_show_rect" to "إظهار المستطيل",
        "m_lock" to "قفل المستطيل",
        "m_unlock" to "فتح المستطيل",
        "m_reset" to "إعادة ضبط",
        "m_theme" to "المظهر",
        "m_force" to "القوة (العصا & السحب)",
        "m_f_normal" to "عادي",
        "m_f_pro" to "احترافي",
        "m_f_pro_locked" to "ميزة احترافي للمشتركين فقط",
        "m_capture" to "الحماية",
        "m_capture_on" to "مخفي من لقطات الشاشة وتسجيل الشاشة",
        "m_capture_off" to "يظهر في لقطات الشاشة وتسجيل الشاشة",
        "m_f_cue" to "قوة العصا",
        "m_f_power" to "قوة السحب",
        "m_f_hint" to "ضع C على مركز الكرة البيضاء و 8 على مركز الكرة المستهدفة. ينتهي الخط حيث تقف الكرة.",
        "m_line_plus" to "سماكة +",
        "m_line_minus" to "سماكة -",
        "m_ghost" to "الكرة الشبحية",
        "m_c8_title" to "خط C-8 (ضربة مرتدة)",
        "m_c8" to "خط C-8",
        "m_line" to "خط",
        "m_glow" to "هالة الخط",
        "m_transparency" to "الشفافية",
        "m_distance" to "المسافة",
        "m_size" to "الحجم",
        "m_pockets" to "خطوط الجيوب",
        "m_hud" to "الشريط العلوي",
        "m_snap" to "الالتصاق بالجيوب",
        "hud_locked" to "المستطيل مقفل",
        "hud_unlocked" to "المستطيل غير مقفل",
        "hud_cut" to "الزاوية",
        "hud_pocket" to "الجيب",
        "hud_banks" to "ارتداد",
        "hud_pocketed" to "دخلت الجيب"
    )
}

class BallView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) - 2f
        p.style = Paint.Style.FILL; p.color = Color.BLACK; c.drawCircle(cx, cy, r, p)
        p.color = Color.RED; c.drawCircle(cx, cy, r * 0.38f, p)
        p.color = Color.argb(120, 255, 255, 255); c.drawCircle(cx - r * 0.45f, cy - r * 0.45f, r * 0.14f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = Color.argb(160, 255, 255, 255)
        c.drawCircle(cx, cy, r, p)
    }
}

class TickSeekBar(ctx: Context) : SeekBar(ctx) {
    private val tick = Paint().apply { color = Color.argb(210, 255, 255, 255); strokeWidth = 2f }
    override fun onDraw(c: Canvas) {
        val dn = resources.displayMetrics.density
        val l = paddingLeft.toFloat()
        val r = (width - paddingRight).toFloat()
        val cy = height / 2f
        val hh = 7f * dn
        val n = this.max
        if (n > 0) for (i in 0..n) {
            val x = l + (r - l) * i / n
            c.drawLine(x, cy - hh, x, cy + hh, tick)
        }
        super.onDraw(c)
    }
}

class HowToDiagram(ctx: Context, private val kind: String) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val cyan = Color.rgb(0, 229, 255)

    override fun onDraw(c: Canvas) {
        val d = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        p.pathEffect = null
        p.style = Paint.Style.FILL; p.color = Color.rgb(112, 72, 42)
        c.drawRoundRect(0f, 0f, w, h, 10f * d, 10f * d, p)
        val m = 7f * d
        val l = m; val t = m; val r = w - m; val b = h - m
        p.color = Color.rgb(22, 108, 94)
        c.drawRoundRect(l, t, r, b, 6f * d, 6f * d, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * d; p.color = Color.argb(200, 255, 255, 255)
        c.drawRoundRect(l + 3f * d, t + 3f * d, r - 3f * d, b - 3f * d, 4f * d, 4f * d, p)

        fun X(x: Float) = l + (r - l) * x
        fun Y(y: Float) = t + (b - t) * y

        p.style = Paint.Style.FILL; p.color = Color.BLACK
        for (px in listOf(0f, 0.5f, 1f)) for (py in listOf(0f, 1f)) c.drawCircle(X(px), Y(py), 5.5f * d, p)

        fun ln(x1: Float, y1: Float, x2: Float, y2: Float, col: Int, wd: Float, dash: Boolean = false) {
            p.style = Paint.Style.STROKE; p.strokeWidth = wd * d; p.color = col
            p.pathEffect = if (dash) DashPathEffect(floatArrayOf(6f * d, 5f * d), 0f) else null
            c.drawLine(X(x1), Y(y1), X(x2), Y(y2), p)
            p.pathEffect = null
        }
        fun ball(x: Float, y: Float, col: Int) {
            p.style = Paint.Style.FILL; p.color = col; c.drawCircle(X(x), Y(y), 6f * d, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1f * d; p.color = Color.argb(180, 255, 255, 255)
            c.drawCircle(X(x), Y(y), 6f * d, p)
        }
        fun dot(x: Float, y: Float) {
            p.style = Paint.Style.FILL
            p.color = Color.argb(90, 255, 20, 20); c.drawCircle(X(x), Y(y), 5f * d, p)
            p.color = Color.rgb(255, 40, 40); c.drawCircle(X(x), Y(y), 2.2f * d, p)
            p.color = Color.BLACK; c.drawCircle(X(x), Y(y), 1f * d, p)
        }
        fun touch(x: Float, y: Float) {
            p.style = Paint.Style.FILL; p.color = Color.argb(70, 255, 60, 60)
            c.drawCircle(X(x) + 16f * d, Y(y), 7f * d, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * d; p.color = Color.WHITE
            c.drawCircle(X(x) + 16f * d, Y(y), 7f * d, p)
        }
        fun label(s: String, x: Float, y: Float) {
            p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textSize = 9f * d
            p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true
            c.drawText(s, X(x) + 16f * d, Y(y) - 10f * d, p)
            p.isFakeBoldText = false; p.textAlign = Paint.Align.LEFT
        }
        fun aim(pts: List<Pair<Float, Float>>) {
            for (i in 0 until pts.size - 1) {
                ln(pts[i].first, pts[i].second, pts[i + 1].first, pts[i + 1].second, Color.BLACK, 2f)
            }
        }

        when (kind) {
            "pockets" -> {
                for (px in listOf(0f, 0.5f, 1f)) for (py in listOf(0f, 1f)) ln(0.5f, 0.5f, px, py, cyan, 1.6f)
                dot(0.5f, 0.5f); touch(0.5f, 0.5f)
            }
            "single" -> {
                aim(listOf(0.15f to 0.75f, 0.62f to 0.38f))
                ball(0.15f, 0.75f, Color.WHITE); ball(0.62f, 0.38f, Color.BLACK)
            }
            "bank" -> {
                aim(listOf(0.12f to 0.85f, 0.3f to 0.6f, 0.73f to 0.0f, 1.0f to 0.375f))
                ball(0.12f, 0.85f, Color.WHITE); ball(0.3f, 0.6f, Color.BLACK)
            }
            "ghost" -> {
                ln(0.62f, 0.42f, 1.0f, 0.0f, cyan, 1.6f, true)
                ln(0.15f, 0.78f, 0.54f, 0.51f, Color.argb(160, 0, 229, 255), 1.2f, true)
                ball(0.62f, 0.42f, Color.BLACK); ball(0.15f, 0.78f, Color.WHITE)
                p.style = Paint.Style.FILL; p.color = Color.argb(50, 0, 229, 255)
                c.drawCircle(X(0.54f), Y(0.51f), 7f * d, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * d; p.color = cyan
                c.drawCircle(X(0.54f), Y(0.51f), 7f * d, p)
                c.drawCircle(X(1.0f), Y(0.0f), 9f * d, p)
                dot(0.62f, 0.42f)
            }
            "touch" -> {
                ball(0.25f, 0.65f, Color.WHITE); ball(0.65f, 0.4f, Color.BLACK)
                dot(0.25f, 0.65f); dot(0.65f, 0.4f)
                touch(0.25f, 0.65f); touch(0.65f, 0.4f)
                label("C", 0.25f, 0.65f); label("8", 0.65f, 0.4f)
            }
            "rect" -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 2f * d; p.color = Color.WHITE
                c.drawRoundRect(X(0.1f), Y(0.12f), X(0.9f), Y(0.88f), 10f * d, 10f * d, p)
                for ((cx, cy) in listOf(0.1f to 0.12f, 0.9f to 0.88f)) {
                    p.style = Paint.Style.FILL; p.color = Color.argb(90, 255, 255, 255)
                    c.drawCircle(X(cx), Y(cy), 8f * d, p)
                    p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f * d; p.color = Color.WHITE
                    c.drawCircle(X(cx), Y(cy), 8f * d, p)
                }
            }
        }
    }
}

class OverlayService : Service() {

    /** حذف التطبيق من قائمة التطبيقات الأخيرة = إغلاق الأداة وإشعارها */
    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }
    private lateinit var wm: WindowManager
    private lateinit var view: OverlayView
    private lateinit var controls: LinearLayout
    private lateinit var menuScroll: ScrollView
    private lateinit var ghostPanelView: LinearLayout
    private lateinit var c8PanelView: LinearLayout
    private lateinit var glowPanelView: LinearLayout
    private lateinit var forcePanel: LinearLayout
    private lateinit var forceBtnRef: Button
    private lateinit var rotateBtnRef: Button
    private lateinit var controlsParams: WindowManager.LayoutParams
    private lateinit var overlayParams: WindowManager.LayoutParams
    private val handles = mutableListOf<Handle>()
    private val d get() = resources.displayMetrics.density
    private fun prefs(): SharedPreferences = getSharedPreferences(Lang.PREFS, MODE_PRIVATE)
    private fun T(k: String) = Lang.t(this, k)
    private var isPortraitMode = false
    private val dragScale = 0.6f
    private var gate: NetworkGate? = null
    private var overlayStarted = false

    // ===== قفل ميزة «احترافي»: القرار من الخادم فقط (اشتراك ساري أو فتح مجاني للجميع) =====
    private var rbNormalRef: RadioButton? = null
    private var proBoxRef: View? = null
    private val proListener: (DeviceState) -> Unit = { s -> enforcePro(s) }

    private fun proAllowed(): Boolean =
        DeviceRepository.state?.let { it.isActive && it.hasFeature(PRO_FEATURE) } == true

    /** إذا انتهى الاشتراك أو أُغلق الفتح المجاني أثناء التشغيل، يرجع الوضع إلى «عادي» فوراً */
    private fun enforcePro(s: DeviceState) {
        if (!::view.isInitialized) return
        val allowed = s.isActive && s.hasFeature(PRO_FEATURE)
        if (!allowed && view.forcePro) {
            view.forcePro = false
            view.save()
            view.invalidate()
            proBoxRef?.visibility = View.GONE
            rbNormalRef?.isChecked = true
        }
    }

    private val langListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Lang.KEY && ::controls.isInitialized && ::view.isInitialized) {
            rebuildControls()
            view.invalidate()
        } else if (key == CapturePrivacy.KEY) {
            // التغيير قد يأتي من القائمة العائمة أو من إعدادات الواجهة الرئيسية: نطبّقه فوراً ونحدّث الخانة
            val on = CapturePrivacy.isEnabled(this)
            applyCaptureToWindows(on)
            captureCb?.let { cb ->
                if (cb.isChecked != on) {
                    captureSyncing = true
                    cb.isChecked = on
                    captureSyncing = false
                }
            }
        }
    }

    private var captureCb: CheckBox? = null
    private var captureSyncing = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!::view.isInitialized) return
        view.postDelayed({
            if (newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                isPortraitMode = true
                applyGameRect()
            } else {
                isPortraitMode = false
            }
            if (::rotateBtnRef.isInitialized) {
                rotateBtnRef.text = T(if (isPortraitMode) "m_portrait" else "m_rotate")
            }
            saveMenu()
            syncHandles()
        }, 500)
    }

    private fun applyGameRect() {
        if (!::view.isInitialized) return
        if (view.width <= 0 || view.height <= 0) return
        if (view.width > view.height) view.applyGameLayout()
        syncHandles()
    }

    private fun cutoutFull(lp: WindowManager.LayoutParams) {
        if (Build.VERSION.SDK_INT >= 30) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private inner class Handle(val key: String) {
        val size = (36 * resources.displayMetrics.density).toInt()
        val v = View(this@OverlayService)
        val lp = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START; alpha = 0.79f
            CapturePrivacy.apply(this@OverlayService, this)
        }
        var attached = false
        private var sx = 0f
        private var sy = 0f
        private var ox = 0f
        private var oy = 0f

        init {
            cutoutFull(lp)
            v.setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = e.rawX; sy = e.rawY
                        val p = view.pos(key); ox = p.x; oy = p.y
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        view.setPoint(key, ox + (e.rawX - sx) * dragScale, oy + (e.rawY - sy) * dragScale, false)
                        syncHandles(); true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.setPoint(key, ox + (e.rawX - sx) * dragScale, oy + (e.rawY - sy) * dragScale, true)
                        view.save(); syncHandles(); true
                    }
                    else -> false
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val g = NetworkGate(this, wm)
        gate = g
        g.run { ok ->
            if (ok) startOverlay() else g.showNoInternet { stopSelf() }
        }
    }

    private fun startOverlay() {
        if (overlayStarted) return
        overlayStarted = true
        DeviceRepository.acquire(this, "overlay")
        view = OverlayView(this)
        overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        )
        overlayParams.alpha = 0.79f
        CapturePrivacy.apply(this, overlayParams)
        cutoutFull(overlayParams)
        wm.addView(view, overlayParams)
        for (k in listOf("p1", "p2", "marker", "tl", "br")) handles.add(Handle(k))
        view.onChanged = { syncHandles() }
        buildControls()
        DeviceRepository.addListener(proListener)
        prefs().registerOnSharedPreferenceChangeListener(langListener)
        syncHandles()
        view.post { syncHandles() }
    }

    /** يطبّق الحماية فوراً على كل النوافذ العائمة المفتوحة دون إعادة تشغيل الخدمة */
    private fun applyCaptureToWindows(on: Boolean) {
        if (::view.isInitialized && ::overlayParams.isInitialized && CapturePrivacy.apply(overlayParams, on))
            runCatching { wm.updateViewLayout(view, overlayParams) }
        if (::controls.isInitialized && ::controlsParams.isInitialized && CapturePrivacy.apply(controlsParams, on))
            runCatching { wm.updateViewLayout(controls, controlsParams) }
        for (h in handles) {
            if (CapturePrivacy.apply(h.lp, on) && h.attached) runCatching { wm.updateViewLayout(h.v, h.lp) }
        }
    }

    private fun syncHandles() {
        if (!::view.isInitialized) return
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        for (h in handles) {
            val active = if (view.hideAll) false else when (h.key) {
                "tl", "br" -> !view.locked && !view.rectHidden
                "marker" -> view.flags["lines"] == true
                "p1", "p2" -> !view.aimHidden || view.flags["ghost"] == true
                else -> true
            }
            val p = view.touchPos(h.key)
            h.lp.x = (loc[0] + p.x - h.size / 2f).toInt()
            h.lp.y = (loc[1] + p.y - h.size / 2f).toInt()
            if (active && !h.attached) { wm.addView(h.v, h.lp); h.attached = true }
            else if (active) wm.updateViewLayout(h.v, h.lp)
            else if (h.attached) { wm.removeView(h.v); h.attached = false }
        }
    }

    private fun startAsForeground() {
        val ch = "pool_aim"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(ch, AppConfig.APP_NAME, NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle(if (Lang.isAr(this)) "${AppConfig.APP_NAME} يعمل الآن" else "${AppConfig.APP_NAME} is running")
            .setSmallIcon(android.R.drawable.sym_def_app_icon)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(1, n)
    }

    private fun btn(label: CharSequence, action: (Button) -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 9.9f
            minHeight = 0
            minWidth = 0
            minimumHeight = (34.2f * d).toInt()
            minimumWidth = (79f * d).toInt()
            val ph = (14f * d).toInt()
            setPadding(ph, 0, ph, 0)
            setOnClickListener { action(this) }
        }

    private fun tv(t: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = t; textSize = sp; setTextColor(col)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun darkBox(): GradientDrawable = GradientDrawable().apply {
        setColor(Color.argb(235, 15, 17, 23))
        cornerRadius = 10f * d
        setStroke((1.2f * d).toInt().coerceAtLeast(1), Color.argb(150, 0, 229, 255))
    }

    private fun panelBase(open: Boolean): LinearLayout {
        val pad = (8 * d).toInt()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = darkBox()
            visibility = if (open) View.VISIBLE else View.GONE
        }
    }

    private fun checkRow(title: String, checked: Boolean, bold: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        row.addView(tv(title, if (bold) 12f else 11f, Color.WHITE, bold))
        val cb = CheckBox(this).apply {
            isChecked = checked
            buttonTintList = ColorStateList.valueOf(Color.WHITE)
            setOnCheckedChangeListener { _, on -> onChange(on) }
        }
        row.addView(cb)
        return row
    }

    private fun seekRow(title: String, maxV: Int, init: Int, onChange: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        row.addView(tv(title, 11f, Color.WHITE, true))
        val sb = TickSeekBar(this).apply {
            max = maxV
            progress = init
            rotation = 180f
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, pr: Int, fromUser: Boolean) {
                    if (fromUser) onChange(pr)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { view.save() }
            })
        }
        row.addView(sb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (30 * d).toInt()))
        return row
    }

    private fun flagRow(label: String, key: String, bold: Boolean): LinearLayout =
        checkRow(label, view.flags[key] == true, bold) { on ->
            if ((view.flags[key] == true) != on) view.toggle(key)
            syncHandles()
        }

    private fun ghostPanel(open: Boolean): LinearLayout {
        val panel = panelBase(open)
        
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        
        val tvGhost = tv(T("m_ghost"), 11f, Color.WHITE, true)
        val cbGhost = CheckBox(this).apply {
            isChecked = view.flags["ghost"] == true
            buttonTintList = ColorStateList.valueOf(Color.WHITE)
            setOnCheckedChangeListener { _, on ->
                if ((view.flags["ghost"] == true) != on) view.toggle("ghost")
                syncHandles()
            }
        }

        row1.addView(tvGhost)
        row1.addView(cbGhost)
        panel.addView(row1)

        panel.addView(seekRow(T("m_distance"), 10, view.ghostDistStep) { v ->
            view.ghostDistStep = v; view.invalidate()
        })
        panel.addView(seekRow(T("m_size"), 9, view.ghostSizeStep) { v ->
            view.ghostSizeStep = v; view.invalidate()
        })
        return panel
    }

    private fun c8Panel(open: Boolean): LinearLayout {
        val panel = panelBase(open)
        
        val rowTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val tvC8 = tv(T("m_c8"), 11f, Color.WHITE, true)
        val cbC8 = CheckBox(this).apply {
            isChecked = !view.aimHidden
            buttonTintList = ColorStateList.valueOf(Color.WHITE)
            setOnCheckedChangeListener { _, on ->
                view.aimHidden = !on
                view.save(); view.invalidate(); syncHandles()
            }
        }

        val tvSnap = tv(T("m_snap"), 10f, Color.argb(220, 255, 255, 255), false)
        val cbSnap = CheckBox(this).apply {
            isChecked = view.flags["snap"] == true
            buttonTintList = ColorStateList.valueOf(Color.WHITE)
            setOnCheckedChangeListener { _, on ->
                view.flags["snap"] = on
                view.save(); view.invalidate()
            }
        }

        rowTop.addView(tvC8)
        rowTop.addView(cbC8)
        rowTop.addView(View(this), LinearLayout.LayoutParams((12 * d).toInt(), 1))
        rowTop.addView(tvSnap)
        rowTop.addView(cbSnap)
        panel.addView(rowTop)

        val rowLines = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, (4 * d).toInt(), 0, 0)
        }
        rowLines.addView(tv(T("m_line"), 11f, Color.WHITE, true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))

        val checkBoxes = mutableMapOf<String, CheckBox>()

        fun addExclusiveCheck(num: String, key: String) {
            val h = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding((2 * d).toInt(), 0, (2 * d).toInt(), 0)
            }
            h.addView(tv(num, 11f, Color.rgb(0, 229, 255), true))
            val cb = CheckBox(this).apply {
                isChecked = view.flags[key] == true
                buttonTintList = ColorStateList.valueOf(Color.WHITE)
                setOnCheckedChangeListener { _, on ->
                    if (on) {
                        for ((otherK, otherCb) in checkBoxes) {
                            if (otherK != key && otherCb.isChecked) {
                                otherCb.isChecked = false
                                view.flags[otherK] = false
                            }
                        }
                        view.flags[key] = true
                    } else {
                        if (checkBoxes.values.none { it.isChecked }) {
                            isChecked = true
                            view.flags[key] = true
                        } else {
                            view.flags[key] = false
                        }
                    }
                    view.save()
                    view.invalidate()
                    syncHandles()
                }
            }
            checkBoxes[key] = cb
            h.addView(cb)
            rowLines.addView(h, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

        addExclusiveCheck("2", "bank")
        addExclusiveCheck("1", "single")
        panel.addView(rowLines)

        return panel
    }

    private fun glowPanel(open: Boolean): LinearLayout {
        val panel = panelBase(open)
        panel.addView(flagRow(T("m_glow"), "glow", true))
        panel.addView(seekRow(T("m_transparency"), 10, view.glowStep) { v ->
            view.glowStep = v; view.invalidate()
        })
        panel.addView(seekRow(T("m_size"), 10, view.glowSizeStep) { v ->
            view.glowSizeStep = v; view.invalidate()
        })
        return panel
    }

    private fun saveMenu() {
        if (!::controls.isInitialized || !::menuScroll.isInitialized ||
            !::ghostPanelView.isInitialized || !::c8PanelView.isInitialized || !::glowPanelView.isInitialized) return
        prefs().edit()
            .putInt("menu_x", controlsParams.x)
            .putInt("menu_y", controlsParams.y)
            .putBoolean("menu_open", menuScroll.visibility == View.VISIBLE)
            .putBoolean("ghost_open", ghostPanelView.visibility == View.VISIBLE)
            .putBoolean("c8_open", c8PanelView.visibility == View.VISIBLE)
            .putBoolean("glow_open", glowPanelView.visibility == View.VISIBLE)
            .putInt("menu_scroll", menuScroll.scrollY)
            .putBoolean("is_portrait", isPortraitMode)
            .apply()
    }

    private fun rebuildControls() {
        saveMenu()
        runCatching { wm.removeView(controls) }
        buildControls()
    }

    private fun togglePanel(p: View) {
        p.visibility = if (p.visibility == View.GONE) View.VISIBLE else View.GONE
        saveMenu()
    }

    private fun buildControls() {
        val dm = resources.displayMetrics
        val sp = prefs()
        val bs = (44 * d).toInt()
        val startX = sp.getInt("menu_x", 16).coerceIn(0, (dm.widthPixels - bs).coerceAtLeast(0))
        val startY = sp.getInt("menu_y", 120).coerceIn(0, (dm.heightPixels - bs).coerceAtLeast(0))
        val menuOpen = sp.getBoolean("menu_open", false)
        val savedScroll = sp.getInt("menu_scroll", 0)
        isPortraitMode = sp.getBoolean("is_portrait", false)


        controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }
        val scroll = ScrollView(this).apply {
            addView(list)
            visibility = if (menuOpen) View.VISIBLE else View.GONE
            setOnScrollChangeListener { _, _, y, _, _ ->
                prefs().edit().putInt("menu_scroll", y).apply()
            }
        }
        menuScroll = scroll
        val ghost = ghostPanel(sp.getBoolean("ghost_open", false))
        val c8 = c8Panel(sp.getBoolean("c8_open", false))
        val glow = glowPanel(sp.getBoolean("glow_open", false))
        ghostPanelView = ghost
        c8PanelView = c8
        glowPanelView = glow

        controlsParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START; x = startX; y = startY
            CapturePrivacy.apply(this@OverlayService, this)
        }

        val ball = BallView(this)
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f; var downY = 0f; var sx0 = 0; var sy0 = 0; var moved = false
        ball.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    sx0 = controlsParams.x; sy0 = controlsParams.y
                    moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!moved && hypot(dx, dy) > slop) moved = true
                    if (moved) {
                        controlsParams.x = (sx0 + dx).toInt().coerceIn(0, (dm.widthPixels - bs).coerceAtLeast(0))
                        controlsParams.y = (sy0 + dy).toInt().coerceIn(0, (dm.heightPixels - bs).coerceAtLeast(0))
                        wm.updateViewLayout(controls, controlsParams)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        scroll.visibility = if (scroll.visibility == View.GONE) View.VISIBLE else View.GONE
                    } else {
                        val snapLeft = controlsParams.x < dm.widthPixels / 2
                        controlsParams.x = if (snapLeft) 10 else (dm.widthPixels - bs - 10)
                        wm.updateViewLayout(controls, controlsParams)
                    }
                    saveMenu()
                    true
                }
                else -> false
            }
        }

        val panelW = (220 * d).toInt()
        val panelLp = { LinearLayout.LayoutParams(panelW, LinearLayout.LayoutParams.WRAP_CONTENT) }

        val rawTitle = T("m_c8_title")
        val styledC8Title = SpannableString(rawTitle).apply {
            val openIdx = rawTitle.indexOf('(')
            if (openIdx >= 0) {
                setSpan(RelativeSizeSpan(0.82f), openIdx, rawTitle.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        list.addView(btn(T(if (view.hideAll) "m_show_all" else "m_hide_all")) { b ->
            view.hideAll = !view.hideAll
            b.text = T(if (view.hideAll) "m_show_all" else "m_hide_all")
            view.save(); view.invalidate(); syncHandles()
        })

        fun rotateLabel() = T(if (isPortraitMode) "m_portrait" else "m_rotate")
        val rotateBtn = btn(rotateLabel()) { }
        rotateBtnRef = rotateBtn
        rotateBtn.setOnClickListener {
            view.rotateTable()
            isPortraitMode = !isPortraitMode
            rotateBtnRef.text = rotateLabel()
            saveMenu()
            syncHandles()
        }

        val rawForce = T("m_force")
        val styledForce = SpannableString(rawForce).apply {
            val o = rawForce.indexOf('(')
            if (o >= 0) setSpan(RelativeSizeSpan(0.82f), o, rawForce.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val forceBtn = btn(styledForce) { }
        forceBtnRef = forceBtn
        val forceBox = panelBase(false)
        forcePanel = forceBox

        // ---- صف الاختيار: عادي / احترافي (اختيار واحد فقط) ----
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = if (Lang.isAr(this@OverlayService)) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }
        val rbNormal = RadioButton(this).apply {
            text = T("m_f_normal"); textSize = 11f; setTextColor(Color.WHITE)
            buttonTintList = ColorStateList.valueOf(Color.WHITE); id = View.generateViewId()
        }
        val rbPro = RadioButton(this).apply {
            text = T("m_f_pro"); textSize = 11f; setTextColor(Color.WHITE)
            buttonTintList = ColorStateList.valueOf(Color.WHITE); id = View.generateViewId()
        }
        val modeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            layoutDirection = modeRow.layoutDirection
            addView(rbNormal, RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(rbPro, RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        modeRow.addView(modeGroup, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        forceBox.addView(modeRow)

        // ---- لوحة الاحترافي ----
        val proBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (4 * d).toInt(), 0, 0)
        }

        fun pickerRow(title: String, values: List<Int>, label: (Int) -> String, init: Int, cols: Int, onPick: (Int) -> Unit): LinearLayout {
            val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = modeRow.layoutDirection
                setPadding(0, (3 * d).toInt(), 0, (3 * d).toInt())
            }
            row.addView(tv(title, 11f, Color.WHITE, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            val valueTv = tv(label(init), 12f, Color.rgb(0, 229, 255), true).apply {
                setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
            }
            val arrow = tv("\u25BC", 12f, Color.WHITE, true).apply {
                setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
                background = GradientDrawable().apply {
                    setColor(Color.argb(60, 255, 255, 255)); cornerRadius = 6f * d
                }
            }
            row.addView(valueTv)
            row.addView(arrow)
            val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
            for (chunk in values.chunked(cols)) {
                val gr = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutDirection = modeRow.layoutDirection
                }
                for (v in chunk) {
                    val b = Button(this).apply {
                        text = label(v); textSize = 10f; isAllCaps = false
                        typeface = Typeface.DEFAULT_BOLD
                        minWidth = 0; minHeight = 0
                        minimumHeight = (28f * d).toInt(); minimumWidth = 0
                        setPadding(0, 0, 0, 0)
                        setOnClickListener {
                            valueTv.text = label(v)
                            grid.visibility = View.GONE
                            arrow.text = "\u25BC"
                            onPick(v)
                        }
                    }
                    gr.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins((2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt())
                    })
                }
                grid.addView(gr)
            }
            val toggle = View.OnClickListener {
                val open = grid.visibility == View.GONE
                grid.visibility = if (open) View.VISIBLE else View.GONE
                arrow.text = if (open) "\u25B2" else "\u25BC"
            }
            arrow.setOnClickListener(toggle)
            row.setOnClickListener(toggle)
            wrap.addView(row)
            wrap.addView(grid)
            return wrap
        }

        proBox.addView(pickerRow(T("m_f_cue"), (1..10).toList(), { "$it" }, view.proCue, 5) { v ->
            view.proCue = v; view.save(); view.invalidate()
        })
        proBox.addView(pickerRow(T("m_f_power"), listOf(25, 50, 75, 100), { "$it%" }, view.proPower, 4) { v ->
            view.proPower = v; view.save(); view.invalidate()
        })
        proBox.addView(
            tv(T("m_f_hint"), 9.5f, Color.argb(210, 255, 255, 255)).apply { setPadding(0, (4 * d).toInt(), 0, 0) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        forceBox.addView(proBox)

        if (view.forcePro && !proAllowed()) {
            view.forcePro = false
            view.save()
        }
        rbNormalRef = rbNormal
        proBoxRef = proBox
        rbNormal.isChecked = !view.forcePro
        rbPro.isChecked = view.forcePro
        proBox.visibility = if (view.forcePro) View.VISIBLE else View.GONE
        modeGroup.setOnCheckedChangeListener { _, checkedId ->
            val pro = checkedId == rbPro.id
            if (pro && !proAllowed()) {
                Toast.makeText(this, T("m_f_pro_locked"), Toast.LENGTH_SHORT).show()
                rbNormal.isChecked = true
                return@setOnCheckedChangeListener
            }
            view.forcePro = pro
            proBox.visibility = if (pro) View.VISIBLE else View.GONE
            view.save(); view.invalidate()
        }

        forceBtn.setOnClickListener {
            forcePanel.visibility = if (forcePanel.visibility == View.GONE) View.VISIBLE else View.GONE
        }

        // ترتيب الأزرار في القائمة
        list.addView(btn(T("m_pockets")) { view.toggle("lines"); syncHandles() })
        list.addView(forceBtn)
        list.addView(forcePanel, panelLp())
        list.addView(btn(styledC8Title) { togglePanel(c8) })
        list.addView(c8, panelLp())
        list.addView(btn(T("m_ghost")) { togglePanel(ghost) })
        list.addView(ghost, panelLp())
        list.addView(btn(T(if (view.locked) "m_unlock" else "m_lock")) { b ->
            view.locked = !view.locked
            b.text = T(if (view.locked) "m_unlock" else "m_lock")
            view.save(); view.invalidate(); syncHandles()
        })
        list.addView(btn(T(if (view.rectHidden) "m_show_rect" else "m_hide_rect")) { b ->
            view.rectHidden = !view.rectHidden
            b.text = T(if (view.rectHidden) "m_show_rect" else "m_hide_rect")
            view.save(); view.invalidate(); syncHandles()
        })
        list.addView(rotateBtn)
        list.addView(btn(T("m_line_plus")) { view.thicker(0.5f); syncHandles() })
        list.addView(btn(T("m_line_minus")) { view.thicker(-0.5f); syncHandles() })
        list.addView(btn(T("m_glow")) { togglePanel(glow) })
        list.addView(glow, panelLp())
        list.addView(btn(T("m_theme")) { view.nextTheme() })
        list.addView(btn(T("m_hud")) { view.toggle("hud") })
        val captureRow = checkRow(T("m_capture"), CapturePrivacy.isEnabled(this), true) { on ->
            if (!captureSyncing) {
                CapturePrivacy.setEnabled(this, on)
                Toast.makeText(this, T(if (on) "m_capture_on" else "m_capture_off"), Toast.LENGTH_SHORT).show()
            }
        }.apply { setPadding((8 * d).toInt(), (2 * d).toInt(), (8 * d).toInt(), (2 * d).toInt()) }
        captureCb = captureRow.getChildAt(1) as? CheckBox
        list.addView(captureRow)
        list.addView(btn(T("m_reset")) {
            view.resetToDefaults()
            rebuildControls()
            syncHandles()
        })
        list.addView(btn(T("m_stop")) { stopSelf() })

        val scrollH = (min(dm.widthPixels, dm.heightPixels) * 0.63f).toInt()
        controls.addView(ball, LinearLayout.LayoutParams(bs, bs))
        controls.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, scrollH))

        wm.addView(controls, controlsParams)
        if (menuOpen) scroll.post { scroll.scrollTo(0, savedScroll) }
    }

    override fun onDestroy() {
        DeviceRepository.removeListener(proListener)
        DeviceRepository.release("overlay")
        gate?.cancel()
        gate = null
        runCatching { prefs().unregisterOnSharedPreferenceChangeListener(langListener) }
        if (overlayStarted) {
            saveMenu()
            view.save()
            for (h in handles) if (h.attached) runCatching { wm.removeView(h.v) }
            runCatching { wm.removeView(controls) }
            runCatching { wm.removeView(view) }
        }
        super.onDestroy()
    }

    companion object {
        /** مفتاح الميزة في allowed_features (يمكن منحه لجهاز بعينه من الخادم) */
        const val PRO_FEATURE = "pro"
    }
}

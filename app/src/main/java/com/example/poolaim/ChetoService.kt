package com.example.poolaim

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import android.widget.LinearLayout
import android.view.MotionEvent
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.graphics.Color
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * وضع «شيتو»: التنبؤ التلقائي بمسارات كل الكرات فوق اللعبة.
 *
 * يقرأ الشاشة فقط (بإذن تسجيل الشاشة من النظام) ولا يلمس اللعبة إطلاقاً.
 * كل إطار ملتقط يذهب إلى ChetoEngine (ملف Kotlin خالص مختبر على تسجيلات لعب حقيقية)،
 * والنتيجة تُرسم في نافذة شفافة لا تستقبل اللمس، فيلعب المستخدم بشكل طبيعي.
 */
class ChetoService : Service() {

    companion object {
        const val EXTRA_CODE = "cheto_code"
        const val EXTRA_DATA = "cheto_data"
        const val ACTION_STOP = "com.example.poolaim.CHETO_STOP"
        private const val NOTIF_ID = 7
        private const val MAX_LONG_SIDE = 1920
        /** فحص الدقة يظهر في نسخة التجربة وحدها */
        private val CHECK = BuildConfig.UPDATE_TAG == "test"
        /** قوة العصا المقاسة تلقائياً (أقصى سرعة انطلاق) من آخر جلسة */
        // مفتاح جديد: القيم المحفوظة من النسخ السابقة قيست بقراءة شريط قوة خاطئة، فلا نستعيدها
        // v4: القيمة المحفوظة سابقاً قد تكون منحرفة (تعلّمها من طاولات بأبعاد مقروءة خطأ)، فنبدأ من عصا المبتدئين
        // v5: قياسات من إطارين أو ثلاثة فقط كانت مضخّمة (~20%) وقد غيّرت العصا خطأً في 261، فنبدأ من عصا المبتدئين
        private const val PREF_CUE_POWER = "cheto_cue_power_v5"
        /** درجة دوران العصا كما قُرئت آخر مرة من نافذة الدوران */
        private const val PREF_SPIN_LEVEL = "cheto_spin_level"
        /** أبعاد الطاولة المؤكدة: "عرض,ارتفاع,cx,cy,scale,عدد مرات التأكيد" بأبعاد صورة الالتقاط
         *  (v2: ما حُفظ في 259 قد يكون من طاولة قُرئت أبعادها خطأ، فنبدأ من جديد) */
        private const val PREF_TABLE_GEOM = "cheto_table_geom_v2"
        /** وضع قوة العصا القديم: 0 = تلقائي، 1..10 = مستوى يدوي. يُقرأ مرة واحدة لتحويله إلى خانات */
        private const val PREF_POWER_MODE_OLD = "cheto_power_mode"
        private const val PREF_MANUAL_LEVEL_OLD = "cheto_manual_level"
        /** وضع قوة العصا: -1 = تلقائي، 0..13 = يدوي بعدد خانات «قوة الضربة» المضاءة في قائمة اللعبة (الخضراء + البنفسجي) */
        private const val PREF_POWER_BARS = "cheto_power_bars_v1"
        private const val AUTO = -1
        /** إغلاق تلقائي بعد هذه المدة بلا طاولة */
        private const val AUTO_STOP_MS = 15 * 60_000L
        /** آخر عدد خانات اختاره المستخدم يدوياً (يعود إليه عند اختيار «يدوي») */
        private const val PREF_MANUAL_BARS = "cheto_manual_bars_v1"
        /** سؤال خانات العصا مرة واحدة (الوضع الأساسي «يدوي»). v2: الرقم صار عدد الخانات نفسها */
        private const val PREF_CUE_ASKED = "cheto_cue_level_asked_v2"
        /** مكان الأيقونة العائمة: الحافة (يمين/يسار) ونسبة الارتفاع، فيبقى صحيحاً في الوضعين الطولي والعرضي */
        private const val PREF_FAB_RIGHT = "cheto_fab_right"
        private const val PREF_FAB_YF = "cheto_fab_yf"
        // تمييز الأجزاء غير المضمونة من المسارات (متقطعة)
        private const val PREF_MARK_UNCERTAIN = "cheto_mark_uncertain"
        /** إبقاء خطوط الضربة بعد الإفلات حتى تقف الكرات (مطفأ افتراضياً) */
        private const val PREF_KEEP_LINES = "cheto_keep_after_shot"
        /** اقتراح التصويب: يعمل فور تشغيله من القائمة (مطفأ افتراضياً). ومكان أيقونة ▶ (للتسديد التلقائي) كنسبة من الشاشة */
        private const val PREF_SUGGEST = "cheto_suggest"
        private const val PREF_SUG_X = "cheto_suggest_x"
        private const val PREF_SUG_Y = "cheto_suggest_y"
        /** التسديد التلقائي على طاولات التدريب فقط: ظهور أيقونة ▶ (مطفأ افتراضياً، ويحتاج إذناً اختيارياً) */
        private const val PREF_PRACTICE_AUTO = "cheto_practice_auto"
        /** سرعة التسديد التلقائي: سريع (وإلا عادي) */
        private const val PREF_AUTO_FAST = "cheto_auto_fast"
        /** أقصى وقت للبحث عن ضربة */
        private const val ADVISE_MS = 1000L

        @Volatile
        var running = false
            private set

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, ChetoService::class.java)) }
        }
    }

    private val main: Handler = SafeHandler(Looper.getMainLooper())
    private var worker: HandlerThread? = null
    private var workerH: Handler? = null

    private var projection: MediaProjection? = null
    private var vdisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var capW = 0
    private var capH = 0
    private var realW = 0
    private var realH = 0

    private var wm: WindowManager? = null
    private var overlay: ChetoOverlayView? = null

    // حالة الرؤية (تُستخدم على خيط العامل فقط)
    private val busy = AtomicBoolean(false)
    private var bytes = ByteArray(0)
    private var pixels = IntArray(0)
    private var lastFrameAt = 0L
    private val engine = ChetoEngine()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground()
        if (projection != null) return START_NOT_STICKY
        val code = intent?.getIntExtra(EXTRA_CODE, 0) ?: 0
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_DATA)
        }
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val mp = runCatching { mpm.getMediaProjection(code, data) }.getOrNull()
        if (mp == null) { stopSelf(); return START_NOT_STICKY }
        projection = mp
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { main.post { stopSelf() } }
        }, main)
        running = true
        // «تلقائي»: قوة العصا من آخر مرة (إن وُجدت)، ثم من قائمة العصيان عند فتحها، وإلا من الضربات.
        // حساب الضربة على خيط جانبي منخفض الأولوية: لا يؤخر الخطوط
        learnPool = Executors.newSingleThreadExecutor { t -> Thread(t, "cheto-cue").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
        engine.onLearn = { s -> runCatching { learnPool?.execute { runCatching { CueLearn.costs(s) }.getOrNull()?.let { c -> workerH?.post { engine.learned(c) } } } } }
        engine.restoreCuePower(getSharedPreferences("pool_aim", Context.MODE_PRIVATE).getFloat(PREF_CUE_POWER, 0f).toDouble())
        engine.onCuePower = { onCuePowerMeasured(it) }
        engine.onCueDoubt = { main.post { if (running) { refreshFab(); fitPanel() } } }
        engine.restoreSpinLevel(getSharedPreferences("pool_aim", Context.MODE_PRIVATE).getInt(PREF_SPIN_LEVEL, 0))
        engine.onSpinLevel = { getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit().putInt(PREF_SPIN_LEVEL, it).apply() }
        runCatching {
            val t = getSharedPreferences("pool_aim", Context.MODE_PRIVATE).getString(PREF_TABLE_GEOM, null)?.split(',')
            if (t != null && t.size == 6) engine.restoreGeom(t[0].toInt(), t[1].toInt(), t[2].toDouble(), t[3].toDouble(), t[4].toDouble(), t[5].toInt())
        }
        engine.onGeomSaved = { w, h, g, hits ->
            getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit()
                .putString(PREF_TABLE_GEOM, "$w,$h,${g.cx},${g.cy},${g.scale},$hits").apply()
        }
        val t = HandlerThread("cheto-vision").apply { start() }
        worker = t
        workerH = SafeHandler(t.looper)
        addOverlay()
        addFab()
        setupCapture()
        main.postDelayed(rotationWatch, 500L)
        return START_NOT_STICKY
    }

    /** حذف التطبيق من قائمة التطبيقات الأخيرة = إغلاق شيتو بالكامل (الخطوط والأيقونة والإشعار) */
    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        running = false
        // الإشعار يُحذف دائماً عند الإغلاق
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIF_ID) }
        main.removeCallbacks(rotationWatch)
        checkOn = false
        checkPool?.shutdownNow(); checkPool = null
        learnPool?.shutdownNow(); learnPool = null
        runCatching { vdisplay?.release() }
        vdisplay = null
        // خيط الرؤية قد يكون يقرأ صورة من القارئ الآن. إغلاقه من هنا أثناء القراءة يُسقط التطبيق كله (ومعه خدمة التسديد التلقائي)،
        // فيُغلق على الخيط نفسه بعد أن ينتهي
        val rd = reader
        reader = null
        runCatching { rd?.setOnImageAvailableListener(null, null) }
        if (workerH?.post { runCatching { rd?.close() } } != true) runCatching { rd?.close() }
        runCatching { projection?.stop() }
        projection = null
        overlay?.let { v -> runCatching { wm?.removeView(v) } }
        overlay = null
        fab?.let { v -> runCatching { wm?.removeView(v) } }
        fab = null
        PracticeHands.onLive = null
        queue?.close()
        queue = null
        removeAutoButton()
        advId = -1
        advisorT?.quitSafely()
        advisorT = null
        advisorH = null
        worker?.quitSafely()
        worker = null
        workerH = null
        super.onDestroy()
    }

    // ---------- إشعار الخدمة (مع زر إيقاف) ----------

    private fun buildNotification(): Notification {
        val ch = "cheto"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val isAr = Lang.isAr(this)
        nm.createNotificationChannel(NotificationChannel(ch, if (isAr) "شيتو - التنبؤ التلقائي" else "Cheto auto prediction", NotificationManager.IMPORTANCE_LOW))
        val stopPi = PendingIntent.getService(
            this, 0, Intent(this, ChetoService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = when {
            powerMode != AUTO -> if (isAr) "قوة العصا (يدوي): ${barsText(powerMode, true)}" else "Cue power (manual): ${barsText(powerMode, false)}"
            else -> autoCueText(isAr)
        }
        return Notification.Builder(this, ch)
            .setContentTitle(if (isAr) "شيتو يعمل: التنبؤ التلقائي" else "Cheto is running: auto prediction")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, if (isAr) "إيقاف شيتو" else "Stop Cheto", stopPi).build())
            .build()
    }

    private fun startAsForeground() {
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun barsText(b: Int, isAr: Boolean): String =
        if (!isAr) (if (b == 1) "1 bar" else "$b bars")
        else when (b) { 0 -> "بلا خانات (المبتدئين)"; 1 -> "خانة واحدة"; 2 -> "خانتان"; in 3..10 -> "$b خانات"; else -> "$b خانة" }

    /** «تلقائي»: العصا المعروفة الآن ومن أين عُرفت. الأرقام هي خانات اللعبة نفسها (مع بونص اللعبة البنفسجي) */
    private fun autoCueText(isAr: Boolean, inPanel: Boolean = false): String {
        val b = engine.cueBars
        val m = engine.menuCue
        return when {
            b >= 0 && engine.cueFromMenu && m != null -> {
                val extra = if (m.powerBonus > 0) (if (isAr) " (منها ${m.powerBonus} بونص)" else " (${m.powerBonus} bonus)") else ""
                if (isAr) "من قائمة العصيان: القوة $b$extra، التدوير ${m.spin}" else "From the cue list: power $b$extra, spin ${m.spin}"
            }
            b >= 0 && engine.cuePowerMeasured -> if (isAr) "من ضرباتك: القوة $b" else "From your shots: power $b"
            // قائمة التطبيق تغطي خانات العصا: تُغلق أولاً
            b >= 0 -> if (isAr) "من آخر مرة: القوة $b. ${if (inPanel) "للتأكد أغلق هذه القائمة ثم افتح" else "للتأكد افتح"} قائمة العصيان في اللعبة، أو العب ضربة"
                else "From last time: power $b. To confirm, ${if (inPanel) "close this menu, then open" else "open"} the game's cue list, or play a shot"
            isAr -> "لم تُعرف العصا بعد: ${if (inPanel) "أغلق هذه القائمة ثم افتح" else "افتح"} قائمة العصيان في اللعبة، أو العب ضربة"
            else -> "Cue not known yet: ${if (inPanel) "close this menu, then open" else "open"} the game's cue list, or play a shot"
        }
    }

    /** قوة العصا المعروفة تلقائياً: تُحفظ للجلسات القادمة وتظهر في الإشعار */
    private fun onCuePowerMeasured(p: Double) {
        getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit().putFloat(PREF_CUE_POWER, p.toFloat()).apply()
        main.post {
            if (!running) return@post
            refreshFab()
            runCatching {
                (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, buildNotification())
            }
        }
    }

    // ---------- نافذة الرسم (لا تستقبل اللمس) ----------

    private fun addOverlay() {
        val w = getSystemService(WINDOW_SERVICE) as WindowManager
        wm = w
        val v = ChetoOverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        // أندرويد 12+ يمرّر اللمس عبر النوافذ العائمة فقط إذا كانت شفافيتها 0.8 أو أقل
        lp.alpha = 0.8f
        if (Build.VERSION.SDK_INT >= 30) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        lp.title = "Cheto"
        runCatching { w.addView(v, lp) }.onSuccess { overlay = v }
    }

    // ---------- الأيقونة العائمة: أيقونة التطبيق، تلتصق بأقرب حافة (يسار/يمين)، وتفتح قائمة الإعدادات ----------

    private var fab: LinearLayout? = null
    private var fabLp: WindowManager.LayoutParams? = null
    private var fabIcon: View? = null
    private var panel: View? = null
    private var powerText: TextView? = null
    private var linesText: TextView? = null
    private var uncertainText: TextView? = null
    private var keepText: TextView? = null
    private var suggestText: TextView? = null
    private var practiceText: TextView? = null
    private var speedText: TextView? = null
    private var queueText: TextView? = null
    private var markUncertain = true
    private var keepLines = false
    private var linesOn = true
    private var powerMode = AUTO
    private var fabRight = true
    private var fabYFrac = 0.5f
    private var autoChipV: TextView? = null
    private var manualChipV: TextView? = null
    private var levelRowV: LinearLayout? = null
    private var autoInfoV: TextView? = null
    private var askHintV: TextView? = null

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density).roundToInt()

    private fun chip(t: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = t
        setTextColor(Color.WHITE)
        textSize = 14f
        gravity = Gravity.CENTER
        maxLines = 1
        setPadding(dp(10f), dp(7f), dp(10f), dp(7f))
        background = GradientDrawable().apply { cornerRadius = dp(8f).toFloat(); setColor(0xFF374151.toInt()) }
        setOnClickListener { onClick() }
    }

    private fun full(v: View): View {
        v.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        return v
    }

    private fun addFab() {
        val w = wm ?: return
        val sp = getSharedPreferences("pool_aim", Context.MODE_PRIVATE)
        // الوضع الأساسي «يدوي». أول تشغيل بعد التحديث: المستوى القديم يتحول إلى عدد الخانات الذي يعطي القوة نفسها،
        // فلا تتغير خطوط من كانت قوته صحيحة
        if (!sp.contains(PREF_POWER_BARS)) {
            val lv = sp.getInt(PREF_MANUAL_LEVEL_OLD, 1).coerceIn(1, 10)
            val bars = PoolPhysics.barsOf(PoolPhysics.cueMaxPower(lv)).coerceIn(0, CueLearn.MAX_BARS)
            sp.edit().putInt(PREF_MANUAL_BARS, bars).putInt(PREF_POWER_BARS, if (sp.getInt(PREF_POWER_MODE_OLD, lv) == 0) AUTO else bars).apply()
        }
        powerMode = sp.getInt(PREF_POWER_BARS, 0).coerceIn(AUTO, CueLearn.MAX_BARS)
        // نفتح القائمة مرة واحدة ليختار عدد خانات عصاه (من اختار «تلقائي» لا يحتاجها)
        val askCue = powerMode != AUTO && !sp.getBoolean(PREF_CUE_ASKED, false)
        if (askCue) sp.edit().putBoolean(PREF_CUE_ASKED, true).apply()
        fabRight = sp.getBoolean(PREF_FAB_RIGHT, true)
        fabYFrac = sp.getFloat(PREF_FAB_YF, 0.5f).coerceIn(0f, 1f)
        markUncertain = sp.getBoolean(PREF_MARK_UNCERTAIN, true)
        run { val v = markUncertain; workerH?.post { engine.markUncertain = v } }
        keepLines = sp.getBoolean(PREF_KEEP_LINES, false)
        applyKeepLines()
        applyPowerMode()
        val isAr = Lang.isAr(this)

        // الأيقونة: أيقونة التطبيق داخل دائرة
        val icon = android.widget.ImageView(this).apply {
            setImageResource(R.drawable.pool_aim_icon)
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF111827.toInt())
                setStroke(dp(2f), 0xFFA78BFA.toInt())
            }
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            setPadding(dp(2f), dp(2f), dp(2f), dp(2f))
            layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f))
            contentDescription = if (isAr) "قائمة شيتو" else "Cheto menu"
        }

        // القائمة: عرض ثابت مناسب للنص العربي، وتفتح نحو داخل الشاشة
        val pnl = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(10f), dp(12f), dp(12f))
        }
        // أطول من الشاشة (شاشة قصيرة، خط كبير): تُمرَّر بالإصبع ولا يُقص منها زر
        val box = MenuScroll(this) { realSize().y - dp(8f) }.apply {
            background = GradientDrawable().apply { cornerRadius = dp(14f).toFloat(); setColor(0xF0111827.toInt()) }
            layoutParams = LinearLayout.LayoutParams(dp(236f), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(6f); marginEnd = dp(6f)
            }
            visibility = View.GONE
            addView(pnl)
        }
        val hint = TextView(this).apply {
            text = if (isAr) "الرقم هو عدد خانات «قوة الضربة» المضاءة أمام عصاك في قائمة العصيان داخل اللعبة (الخضراء + البنفسجي). عُدّها، واختر الرقم نفسه بزرّي − و +. الأيقونة تغلق هذه القائمة وتفتحها"
            else "The number is how many Force bars are lit for your cue in the game's cue list (green + purple). Count them and set the same number with − and +. The icon closes and opens this menu"
            setTextColor(0xFFFDE68A.toInt())
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(6f))
            visibility = if (askCue) View.VISIBLE else View.GONE
        }
        val title = TextView(this).apply {
            text = if (isAr) "قوة العصا (اختيار واحد فقط)" else "Cue power (one choice)"
            setTextColor(0xFFD1D5DB.toInt())
            textSize = 13f
            gravity = Gravity.CENTER
        }
        // اختيار واحد فقط: تلقائي أو يدوي، والمختار مضاء
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val autoChip = chip(if (isAr) "تلقائي" else "Auto") { setPowerMode(AUTO) }
        val manualChip = chip(if (isAr) "يدوي" else "Manual") {
            if (powerMode == AUTO) setPowerMode(getSharedPreferences("pool_aim", Context.MODE_PRIVATE)
                .getInt(PREF_MANUAL_BARS, PoolPhysics.barsOf(engine.cuePower)).coerceIn(0, CueLearn.MAX_BARS))
        }
        autoChip.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4f) }
        manualChip.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4f) }
        modeRow.addView(autoChip)
        modeRow.addView(manualChip)
        // يدوي: عدد الخانات المضاءة 0..13 بزرّي − و +
        val levelRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val value = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        levelRow.addView(chip("−") { if (powerMode > 0) setPowerMode(powerMode - 1) })
        levelRow.addView(value)
        levelRow.addView(chip("+") { if (powerMode in 0 until CueLearn.MAX_BARS) setPowerMode(powerMode + 1) })
        // تلقائي: المستوى المقاس من ضرباتك (للعرض فقط)
        val autoInfo = TextView(this).apply {
            setTextColor(0xFFA7F3D0.toInt())
            textSize = 13f
            gravity = Gravity.CENTER
        }
        val lines = chip("") {
            linesOn = !linesOn
            overlay?.visibility = if (linesOn) View.VISIBLE else View.INVISIBLE
            refreshFab()
        }
        // ما يتغيّر بفرق تصويب عُشر درجة (بعد ارتدادات أو تصادمات متتالية) يُرسم متقطعاً: لا تعتمد عليه
        val uncertain = chip("") {
            markUncertain = !markUncertain
            getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit().putBoolean(PREF_MARK_UNCERTAIN, markUncertain).apply()
            val v = markUncertain
            workerH?.post { engine.markUncertain = v }
            refreshFab()
        }
        // خطوط الضربة تبقى ثابتة بعد الإفلات حتى تقف الكرات أو يبدأ دور جديد
        val keep = chip("") {
            keepLines = !keepLines
            getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit().putBoolean(PREF_KEEP_LINES, keepLines).apply()
            applyKeepLines()
            refreshFab()
        }.apply { maxLines = 2 }
        // اقتراح التصويب: يعمل ويتوقف من هذا الزر مباشرة، بلا أيقونة
        val sug = chip("") {
            suggestWanted = !suggestWanted
            getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit().putBoolean(PREF_SUGGEST, suggestWanted).apply()
            applySuggest()
            refreshFab()
        }
        // التسديد التلقائي (طاولات التدريب فقط): يُظهر أيقونة ▶ الخاصة به. الضغط عليها يبدأ، والضغط مرة أخرى يوقف
        val auto = chip("") {
            if (!autoWanted && (!PracticeHands.isEnabled(this) || PracticeHands.isStopped(this))) { handsForQueue = false; askHands() } else wantAuto(!autoWanted)
        }.apply { maxLines = 2 }
        // سرعته: عادي، أو سريع (نصف الوقت)
        val speed = chip("") {
            autoFast = !autoFast
            getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit().putBoolean(PREF_AUTO_FAST, autoFast).apply()
            val v = autoFast
            workerH?.post { autoShot?.fast = v }
            refreshFab()
        }
        val sugRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        sug.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        auto.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6f) }
        sugRow.addView(sug)
        sugRow.addView(auto)
        val stop = chip(if (isAr) "إيقاف شيتو" else "Stop Cheto") { stopSelf() }
        // السرعة تحت زر «تسديد تلقائي» وبجانب زر الإيقاف (لا سطر جديد، فلا تطول القائمة عن الشاشة)، وتظهر فقط والتسديد التلقائي مفعّل
        val stopRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        speed.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6f) }
        stop.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        stopRow.addView(stop)
        stopRow.addView(speed)
        // الدخول التلقائي للطاولات: يفتح نافذته، وفيها التشغيل والإيقاف وكل الإعدادات
        val queueChip = chip("") { togglePanel(); queue?.toggleSettings() }.apply { maxLines = 2 }
        queueText = queueChip
        fun gap(): View = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(6f)) }
        pnl.addView(full(hint))
        pnl.addView(full(title))
        pnl.addView(gap()); pnl.addView(full(modeRow))
        pnl.addView(gap()); pnl.addView(full(levelRow)); pnl.addView(full(autoInfo))
        pnl.addView(gap()); pnl.addView(full(if (CHECK) checkRow(lines) else lines))
        if (CHECK) pnl.addView(full(checkBox()))
        pnl.addView(gap()); pnl.addView(full(uncertain))
        pnl.addView(gap()); pnl.addView(full(keep))
        pnl.addView(gap()); pnl.addView(full(sugRow))
        pnl.addView(gap()); pnl.addView(full(queueChip))
        pnl.addView(gap()); pnl.addView(full(stopRow))

        val root = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.title = "ChetoMenu"
        fab = root; fabLp = lp; fabIcon = icon; panel = box; powerText = value; linesText = lines; uncertainText = uncertain; keepText = keep; suggestText = sug; practiceText = auto; speedText = speed
        askHintV = hint
        autoChipV = autoChip; manualChipV = manualChip; levelRowV = levelRow; autoInfoV = autoInfo
        arrangeFab()

        // السحب لأي مكان، وعند رفع الإصبع تلتصق بأقرب حافة (يسار أو يمين)
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        icon.setOnTouchListener { v, e ->
            val p = fabLp ?: return@setOnTouchListener false
            val real = realSize()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; moved = false
                    startX = if (fabRight) real.x - dp(46f) else 0
                    startY = p.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!moved && hypot(dx, dy) > dp(8f)) {
                        moved = true
                        // لا نعيد ترتيب العناصر أثناء اللمس (كان يُغلق شيتو): نخفي القائمة فقط، فتبقى الأيقونة وحدها
                        panel?.visibility = View.GONE
                        askHintV?.visibility = View.GONE
                        queue?.menuOpen = false
                        p.gravity = Gravity.TOP or Gravity.START
                    }
                    if (moved) {
                        p.x = (startX + dx.roundToInt()).coerceIn(0, real.x - dp(46f))
                        p.y = (startY + dy.roundToInt()).coerceIn(0, (real.y - dp(46f)).coerceAtLeast(0))
                        runCatching { wm?.updateViewLayout(fab, p) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) {
                        fabRight = p.x + dp(23f) > real.x / 2
                        fabYFrac = if (real.y > dp(46f)) p.y.toFloat() / (real.y - dp(46f)) else 0.5f
                        getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit()
                            .putBoolean(PREF_FAB_RIGHT, fabRight).putFloat(PREF_FAB_YF, fabYFrac).apply()
                        // بعد انتهاء اللمس (لا أثناءه): الالتصاق بالحافة
                        main.post { arrangeFab() }
                    } else if (e.actionMasked == MotionEvent.ACTION_UP) {
                        v.performClick()
                        main.post { togglePanel() }
                    }
                    true
                }
                else -> false
            }
        }
        icon.setOnClickListener { }
        runCatching { w.addView(root, lp) }.onFailure { fab = null }
        suggestWanted = sp.getBoolean(PREF_SUGGEST, false)
        autoWanted = sp.getBoolean(PREF_PRACTICE_AUTO, false) && PracticeHands.isEnabled(this)
        autoFast = sp.getBoolean(PREF_AUTO_FAST, false)
        // فُعّل الإذن بعد أن طلبه من القائمة: يعمل الزر وتظهر الأيقونة
        PracticeHands.onLive = { main.post { if (running) { if (handsAsked == 2 && !autoWanted && !handsForQueue) wantAuto(true); handsAsked = 0; refreshFab() } } }
        applySuggest()
        if (autoWanted) addAutoButton()
        workerH?.let { h -> queue = QueueControl(this, w, main, h, queueHost) }
        refreshFab()
        if (askCue && fab != null) main.post { if (panel?.visibility != View.VISIBLE) togglePanel() }
        runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, buildNotification()) }
    }

    /** ترتيب الأيقونة والقائمة: القائمة دائماً نحو داخل الشاشة */
    private fun arrangeChildren(right: Boolean) {
        val root = fab ?: return
        val icon = fabIcon ?: return
        val pnl = panel ?: return
        // الترتيب الصحيح موجود: لا نلمس العناصر
        if (root.childCount == 2 && root.getChildAt(if (right) 1 else 0) === icon) return
        root.removeAllViews()
        if (right) { root.addView(pnl); root.addView(icon) } else { root.addView(icon); root.addView(pnl) }
    }

    /** يضع الأيقونة ملتصقة بحافتها، على نفس النسبة من ارتفاع الشاشة (يبقى صحيحاً بعد تدوير الشاشة) */
    private fun arrangeFab() {
        val p = fabLp ?: return
        val real = realSize()
        arrangeChildren(fabRight)
        p.gravity = Gravity.TOP or (if (fabRight) Gravity.END else Gravity.START)
        p.x = 0
        p.y = (fabYFrac * (real.y - dp(46f)).coerceAtLeast(0)).roundToInt()
        if (fab?.isAttachedToWindow == true) runCatching { wm?.updateViewLayout(fab, p) }
        fitPanel()
    }

    /** إن كانت القائمة المفتوحة ستخرج من أسفل الشاشة نرفعها */
    private fun fitPanel() {
        val root = fab ?: return
        val p = fabLp ?: return
        if (panel?.visibility != View.VISIBLE) return
        root.post {
            val real = realSize()
            val over = p.y + root.height - real.y
            if (over > 0) {
                p.y = (p.y - over).coerceAtLeast(0)
                runCatching { wm?.updateViewLayout(root, p) }
            }
        }
    }

    private fun togglePanel() {
        val pnl = panel ?: return
        if (pnl.visibility == View.VISIBLE) {
            pnl.visibility = View.GONE
            askHintV?.visibility = View.GONE
            queue?.menuOpen = false
            arrangeFab()
            return
        }
        refreshFab()
        pnl.visibility = View.VISIBLE
        queue?.menuOpen = true
        fitPanel()
    }

    private fun setPowerMode(m: Int) {
        powerMode = m.coerceIn(AUTO, CueLearn.MAX_BARS)
        val ed = getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit().putInt(PREF_POWER_BARS, powerMode)
        if (powerMode != AUTO) ed.putInt(PREF_MANUAL_BARS, powerMode)
        ed.apply()
        applyPowerMode()
        refreshFab()
        runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, buildNotification()) }
    }

    /** المحرك يعمل على خيط الرؤية: نمرّر له الاختيار هناك */
    private fun applyPowerMode() {
        val mp = if (powerMode != AUTO) PoolPhysics.barPower(powerMode) else Double.NaN
        val h = workerH
        if (h != null) h.post { engine.manualPower = mp } else engine.manualPower = mp
    }

    /** المحرك يعمل على خيط الرؤية. الإطفاء والخطوط مثبتة يزيلها فوراً */
    private fun applyKeepLines() {
        val v = keepLines
        workerH?.post {
            engine.keepAfterShot = v
            if (!v && engine.isFrozen) present(engine.tick(SystemClock.uptimeMillis()))
        }
    }

    // ---------- اقتراح التصويب ----------

    /** اختيار المستخدم من القائمة */
    private var suggestWanted = false
    /** الاقتراح يعمل الآن: شغّله المستخدم، أو يحتاجه التسديد التلقائي أثناء عمله */
    private var suggestOn = false
    // البحث على خيط مستقل بأولوية أقل قليلاً: القراءة والرسم لا يتأخران (أولوية «الخلفية» تحصره أندرويد في جزء صغير من المعالج فيبطؤ)
    private var advisorT: HandlerThread? = null
    private var advisorH: Handler? = null
    @Volatile private var advId = -1

    /** أنوية البحث: نترك نواتين للعبة والرسم */
    private val searchCores = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(1, 4)

    private fun startAdvisor() {
        if (advisorT != null) return
        val t = HandlerThread("cheto-advisor", android.os.Process.THREAD_PRIORITY_DEFAULT + android.os.Process.THREAD_PRIORITY_LESS_FAVORABLE).apply { start() }
        advisorT = t
        val h = SafeHandler(t.looper)
        advisorH = h
        workerH?.post {
            engine.advisor = { table, id ->
                advId = id
                val limit = engine.searchMs(ADVISE_MS)
                h.post {
                    if (advId == id) {
                        val s = runCatching {
                            ShotAdvisor.best(table, limit, { SystemClock.uptimeMillis() }, searchCores) { advId != id }
                        }.getOrNull()
                        if (advId == id) workerH?.post { showSuggestion(engine.setShot(id, s)) }
                    }
                }
            }
        }
    }

    private fun applySuggest() {
        val on = suggestWanted || autoOn
        if (on == suggestOn) return
        suggestOn = on
        if (on) startAdvisor() else advId = -1
        workerH?.post {
            engine.suggest = on
        }
    }

    // ---------- التسديد التلقائي: طاولات التدريب فقط ----------

    /** اختيار المستخدم من القائمة (الأيقونة ظاهرة)، وهل ضغط ▶ */
    private var autoWanted = false
    private var autoOn = false
    private var autoFast = false
    /** الإذن غير مفعّل: 0 لم يُسأل بعد، 1 ظهرت الرسالة، 2 فُتحت صفحة الإذن */
    private var handsAsked = 0
    /** طلبه «دخول تلقائي»: تفعيل الإذن لا يُظهر أيقونة التسديد */
    private var handsForQueue = false
    private var autoBtn: SuggestButton? = null
    private var autoLp: WindowManager.LayoutParams? = null
    // على خيط الرؤية فقط
    private var autoShot: AutoShot? = null
    private var autoTicking = false

    private val fingers = object : AutoShot.Hands {
        override fun stroke(xs: DoubleArray, ys: DoubleArray, ms: Long, first: Boolean, more: Boolean, done: (Boolean) -> Unit): Boolean {
            val hands = PracticeHands.live ?: return false
            val h = workerH ?: return false
            if (capW <= 0 || capH <= 0) return false
            val kx = realW.toDouble() / capW; val ky = realH.toDouble() / capH
            return hands.stroke(FloatArray(xs.size) { (xs[it] * kx).toFloat() }, FloatArray(ys.size) { (ys[it] * ky).toFloat() }, ms, first, more, h) { ok ->
                done(ok)
                // الحركة التالية فوراً، لا بعد موعد الفحص التالي
                if (autoTicking) { h.removeCallbacks(autoTick); h.post(autoTick) }
            }
        }
    }

    private val autoTick = object : Runnable {
        override fun run() {
            autoTicking = false
            val a = autoShot ?: return
            if (!running || (a.state == AutoShot.State.OFF && !a.pending)) return
            // خطأ في قراءة واحدة لا يوقف التسديد ولا يُسقط التطبيق: القراءة التالية تكمل
            try {
                val now = SystemClock.uptimeMillis()
                a.expire(now)
                // القائمة مفتوحة فوق اللعبة: لا تبدأ ضربة
                val menu = panel?.visibility == View.VISIBLE && a.state == AutoShot.State.WAIT
                // الطاولة غير مقروءة (خرج من اللعبة، نافذة): لا حركة، ويكمل حين تعود
                val l = engine.autoLook(now, blockedNow())
                if (l == null) { if (autoBlindAt == 0L) autoBlindAt = now else if (now - autoBlindAt > 400L) a.lost() }
                else { autoBlindAt = 0L; if (!menu) a.step(l) }
                autoWhy = a.why
            } catch (e: Exception) {
                android.util.Log.e("PoolAim", "auto shot step failed", e)
                // العصا المسحوبة تعود إلى مكانها بلا ضربة
                runCatching { a.lost() }
            }
            val acting = a.state == AutoShot.State.AIM || a.state == AutoShot.State.PULL
            engine.handsMoving = acting
            if ((a.state != AutoShot.State.OFF || a.pending) && !autoTicking) { autoTicking = true; workerH?.postDelayed(this, if (acting) 20L else 40L) }
        }
    }
    private var autoBlindAt = 0L
    /** ماذا ينتظر التسديد التلقائي الآن: سطر صغير على زره في القائمة، بلا أي رسالة فوق اللعبة */
    @Volatile private var autoWhy = AutoShot.Why.NONE

    private fun whyText(isAr: Boolean): String = when {
        !autoOn -> if (isAr) "اضغط ▶" else "tap ▶"
        PracticeHands.live == null -> if (isAr) "إذنه متوقف" else "permission stopped"
        else -> when (autoWhy) {
            AutoShot.Why.NONE, AutoShot.Why.TABLE -> tableText(isAr)
            AutoShot.Why.TURN -> if (isAr) "ينتظر الدور" else "waiting for the turn"
            AutoShot.Why.SEARCH -> if (isAr) "يبحث عن ضربة" else "searching"
            AutoShot.Why.TOUCH -> if (isAr) "الهاتف رفض اللمس" else "touch was refused"
            AutoShot.Why.PLAY -> if (isAr) "يلعب" else "playing"
        }
    }

    /** لماذا لا يعمل على هذه الطاولة: ما يراه من شريط المباراة الحقيقية */
    private fun tableText(isAr: Boolean): String {
        val s = engine.tableSigns
        if (s == ChetoEngine.LUCKY) return if (isAr) "متوقف: Lucky Shot" else "off: Lucky Shot"
        if (s == 0) return if (isAr) "يفحص الطاولة" else "checking the table"
        val seen = listOf(BallTypes.RIVAL to (if (isAr) "خصم" else "opponent"), BallTypes.COINS to (if (isAr) "عملات" else "coins"), BallTypes.CHAT to (if (isAr) "دردشة" else "chat"),
            BallTypes.MUTE to (if (isAr) "كتم" else "mute"), BallTypes.LIKE to (if (isAr) "إعجاب" else "like")).filter { s and it.first != 0 }.joinToString(" + ") { it.second }
        return if (BallTypes.isMatch(s)) (if (isAr) "متوقف، مباراة: $seen" else "off, match: $seen") else (if (isAr) "يفحص الطاولة: $seen" else "checking: $seen")
    }

    /** «تسديد تلقائي» من القائمة: ظهور أيقونة ▶ */
    private fun wantAuto(on: Boolean) {
        autoWanted = on
        getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit().putBoolean(PREF_PRACTICE_AUTO, on).apply()
        if (on) addAutoButton() else removeAutoButton()
        refreshFab()
    }

    /** الإذن غير مفعّل: أول ضغطة رسالة واحدة، والتي بعدها تفتح صفحة الإذن مباشرة. الزر لا يعمل قبل تفعيله */
    private fun askHands() {
        val isAr = Lang.isAr(this)
        if (handsAsked == 0) {
            handsAsked = 1
            Toast.makeText(this,
                if (PracticeHands.isEnabled(this)) {
                    if (isAr) "الهاتف أوقف إذن التسديد التلقائي. اضغط مرة أخرى لفتح صفحته، ثم أطفئه وشغّله"
                    else "The phone stopped the \"Auto shot\" permission. Tap again to open its page, then turn it off and on"
                } else if (isAr) "«تسديد تلقائي» يحتاج إذناً يُفعَّل مرة واحدة. اضغط الزر مرة أخرى لفتح صفحة الإذن"
                else "\"Auto shot\" needs a permission, allowed once. Tap the button again to open its page", Toast.LENGTH_LONG).show()
            return
        }
        handsAsked = 2
        if (panel?.visibility == View.VISIBLE) togglePanel()
        val me = android.content.ComponentName(this, PracticeHands::class.java).flattenToString()
        // تنتقل القائمة في معظم الهواتف إلى اسم الإذن نفسه وتضيئه
        val at = android.os.Bundle().apply { putString(":settings:fragment_args_key", me) }
        val i = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(":settings:fragment_args_key", me).putExtra(":settings:show_fragment_args", at)
        runCatching { startActivity(i) }
    }

    /** ▶ أو ⏸ */
    private fun setAuto(on: Boolean) {
        val go = on && autoWanted
        // أُطفئ الإذن من إعدادات الهاتف: نعود إلى طلبه
        if (go && !PracticeHands.isEnabled(this)) { wantAuto(false); askHands(); return }
        // الإذن مفعّل لكن الهاتف أوقف خدمته: لا يتحول الزر إلى ⏸ وهو لا يعمل
        if (go && PracticeHands.isStopped(this)) { askHands(); return }
        autoOn = go
        autoBtn?.on = go
        applySuggest()
        workerH?.post {
            autoBlindAt = 0L
            if (go) {
                engine.practiceAuto = true
                val a = autoShot ?: AutoShot(fingers).also {
                    it.onPocketFixed = { engine.lockPocket() }
                    it.onUnsafe = { engine.rejectShot(); if (!sugTicking) { sugTicking = true; workerH?.postDelayed(sugTick, 60L) } }
                    it.onDoubt = { engine.doubtShot(); if (!sugTicking) { sugTicking = true; workerH?.postDelayed(sugTick, 60L) } }
                    autoShot = it
                }
                a.fast = autoFast
                a.start()
                if (!autoTicking) { autoTicking = true; workerH?.post(autoTick) }
            } else {
                autoShot?.stop()
                engine.practiceAuto = false; engine.handsMoving = false
            }
        }
    }

    // ---------- الدخول التلقائي للطاولات (QueueControl): يضغط أزرار القوائم فقط، بالإذن نفسه ----------

    @Volatile private var queue: QueueControl? = null
    private val queueHost = object : QueueControl.Host {
        override fun size(): Point = realSize()
        override fun handsLive(): Boolean = PracticeHands.live != null
        override fun handsReady(): Boolean {
            if (PracticeHands.isEnabled(this@ChetoService) && !PracticeHands.isStopped(this@ChetoService)) return true
            handsForQueue = true
            askHands()
            // الضغطة الأولى رسالة فقط. الثانية تفتح صفحة الإذن: لا تبقى نافذتنا فوقها
            if (handsAsked == 2) queue?.closeSettings()
            return false
        }
        override fun stroke(xs: FloatArray, ys: FloatArray, ms: Long, first: Boolean, more: Boolean, done: (Boolean) -> Unit): Boolean {
            val h = workerH ?: return false
            return PracticeHands.live?.stroke(xs, ys, ms, first, more, h, done) ?: false
        }
        override fun covers(x: Float, y: Float): Boolean {
            val l = IntArray(2)
            for (v in listOf<View?>(fab, autoBtn)) {
                if (v == null || v.visibility != View.VISIBLE) continue
                v.getLocationOnScreen(l)
                if (x >= l[0] - dp(6f) && x <= l[0] + v.width + dp(6f) && y >= l[1] - dp(6f) && y <= l[1] + v.height + dp(6f)) return true
            }
            return false
        }
        override fun hide(on: Boolean) { val s = if (on) View.GONE else View.VISIBLE; fab?.visibility = s; autoBtn?.visibility = s }
        override fun redraw() { main.post { fabIcon?.invalidate() } }
        override fun changed() { refreshFab() }
    }

    /** أماكن أيقوناتنا على الشاشة (بكسلات الالتقاط): الإصبع لا يلمسها */
    private fun blockedNow(): List<DoubleArray> {
        val w = realW; val h = realH
        if (w <= 0 || h <= 0 || capW <= 0) return emptyList()
        val kx = capW.toDouble() / w; val ky = capH.toDouble() / h
        val out = ArrayList<DoubleArray>()
        autoLp?.let { out.add(doubleArrayOf(it.x * kx, it.y * ky, (it.x + dp(46f)) * kx, (it.y + dp(46f)) * ky)) }
        val fy = fabYFrac * (h - dp(46f))
        val fx = if (fabRight) w - dp(46f) else 0
        out.add(doubleArrayOf(fx * kx, fy * ky, (fx + dp(46f)) * kx, (fy + dp(46f)) * ky))
        return out
    }

    // على خيط الرؤية فقط: الاهتزاز
    private var wasHot = false
    private var wasPullOk = false
    private var hotAt = 0L
    private var sugTicking = false
    private val sugTick = Runnable {
        sugTicking = false
        if (running && engine.suggestPending) showSuggestion(engine.suggestTick(SystemClock.uptimeMillis()))
    }

    private fun showSuggestion(r: ChetoEngine.Result) {
        present(r)
        afterSuggest(r)
    }

    private fun afterSuggest(r: ChetoEngine.Result) {
        if (r.kind == ChetoEngine.Kind.SHOW) feel(r.frame?.hint) else if (r.kind == ChetoEngine.Kind.HIDE) feel(null)
        if (engine.suggestPending && !sugTicking) { sugTicking = true; workerH?.postDelayed(sugTick, 170L) }
    }

    /** اهتزاز خفيف حين يطابق التصويب الاقتراح، وآخر حين يصل السحب إلى العلامة */
    private fun feel(h: ChetoEngine.Hint?) {
        val hot = h != null && h.hot && !engine.isPulling
        val ok = h != null && h.pullOk && h.hot && engine.isPulling
        val st = autoShot?.state
        // التسديد التلقائي يحرّك العصا الآن: لا داعي للاهتزاز
        if (st == AutoShot.State.AIM || st == AutoShot.State.PULL) { wasHot = hot; wasPullOk = ok; return }
        val now = SystemClock.uptimeMillis()
        // التصويب عند حافة النطاق قد يدخل ويخرج منه كل لحظة: اهتزاز واحد يكفي
        if (hot && !wasHot && now - hotAt > 700L) buzz(18L)
        if (hot) hotAt = now
        if (ok && !wasPullOk) buzz(35L)
        wasHot = h?.hot ?: false
        wasPullOk = ok
    }

    private fun buzz(ms: Long) {
        if (!linesOn) return
        runCatching {
            @Suppress("DEPRECATION")
            val v = getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
            v.vibrate(android.os.VibrationEffect.createOneShot(ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun addAutoButton() {
        if (autoBtn != null) return
        val w = wm ?: return
        val b = SuggestButton(this)
        b.contentDescription = if (Lang.isAr(this)) "تسديد تلقائي" else "Auto shot"
        val lp = WindowManager.LayoutParams(
            dp(46f), dp(46f),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.title = "ChetoAuto"
        lp.gravity = Gravity.TOP or Gravity.START
        autoBtn = b; autoLp = lp
        placeAutoButton()
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        b.setOnTouchListener { v, e ->
            val p = autoLp ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!moved && hypot(dx, dy) > dp(8f)) moved = true
                    if (moved) {
                        val real = realSize()
                        p.x = (startX + dx.roundToInt()).coerceIn(0, (real.x - dp(46f)).coerceAtLeast(0))
                        p.y = (startY + dy.roundToInt()).coerceIn(0, (real.y - dp(46f)).coerceAtLeast(0))
                        runCatching { wm?.updateViewLayout(autoBtn, p) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) {
                        val real = realSize()
                        getSharedPreferences("pool_aim", Context.MODE_PRIVATE).edit()
                            .putFloat(PREF_SUG_X, p.x.toFloat() / (real.x - dp(46f)).coerceAtLeast(1))
                            .putFloat(PREF_SUG_Y, p.y.toFloat() / (real.y - dp(46f)).coerceAtLeast(1)).apply()
                    } else if (e.actionMasked == MotionEvent.ACTION_UP) {
                        v.performClick()
                    }
                    true
                }
                else -> false
            }
        }
        b.setOnClickListener { setAuto(!autoOn) }
        runCatching { w.addView(b, lp) }.onFailure { autoBtn = null; autoLp = null }
    }

    /** مكانها كنسبة من الشاشة (يبقى صحيحاً بعد التدوير). الافتراضي: أسفل اليمين */
    private fun placeAutoButton() {
        val p = autoLp ?: return
        val sp = getSharedPreferences("pool_aim", Context.MODE_PRIVATE)
        val real = realSize()
        p.x = (sp.getFloat(PREF_SUG_X, 1f).coerceIn(0f, 1f) * (real.x - dp(46f)).coerceAtLeast(0)).roundToInt()
        // قبل أن يحركها المستخدم: لا تقع فوق أيقونة شيتو إن كانت أسفل اليمين أيضاً
        val first = if (fabRight && kotlin.math.abs(fabYFrac - 0.76f) < 0.17f) fabYFrac - 0.18f else 0.76f
        p.y = (sp.getFloat(PREF_SUG_Y, first).coerceIn(0f, 1f) * (real.y - dp(46f)).coerceAtLeast(0)).roundToInt()
        if (autoBtn?.isAttachedToWindow == true) runCatching { wm?.updateViewLayout(autoBtn, p) }
    }

    private fun removeAutoButton() {
        setAuto(false)
        autoBtn?.let { v -> runCatching { wm?.removeView(v) } }
        autoBtn = null
        autoLp = null
    }

    private fun refreshFab() {
        val isAr = Lang.isAr(this)
        val manual = powerMode != AUTO
        fun paint(v: TextView?, on: Boolean) {
            (v?.background as? GradientDrawable)?.setColor(if (on) 0xFF7C3AED.toInt() else 0xFF374151.toInt())
            v?.alpha = if (on) 1f else 0.75f
        }
        paint(autoChipV, !manual)
        paint(manualChipV, manual)
        levelRowV?.visibility = if (manual) View.VISIBLE else View.GONE
        autoInfoV?.visibility = if (manual) View.GONE else View.VISIBLE
        powerText?.text = if (manual) barsText(powerMode, isAr) else ""
        // الضربات تخالف القوة المقفولة من قائمة العصيان: تنبيه فقط، والقوة كما هي
        val doubt = engine.cueDoubt
        autoInfoV?.text = autoCueText(isAr, true) + when {
            doubt < 0 -> ""
            isAr -> "\nالضربات أقرب إلى ${barsText(doubt, true)}: أغلق هذه القائمة ثم افتح قائمة العصيان للتأكد"
            else -> "\nYour shots look closer to ${barsText(doubt, false)}: close this menu, then open the cue list to check"
        }
        autoInfoV?.setTextColor(if (doubt < 0) 0xFFA7F3D0.toInt() else 0xFFFDE68A.toInt())
        linesText?.text = if (linesOn) {
            if (isAr) "الخطوط: ظاهرة" else "Lines: shown"
        } else {
            if (isAr) "الخطوط: مخفية" else "Lines: hidden"
        }
        uncertainText?.text = if (markUncertain) {
            if (isAr) "غير المضمون: متقطع" else "Uncertain: dashed"
        } else {
            if (isAr) "غير المضمون: كالباقي" else "Uncertain: like the rest"
        }
        paint(uncertainText, markUncertain)
        keepText?.text = if (keepLines) {
            if (isAr) "إبقاء الخطوط بعد التسديدة: نعم" else "Keep lines after the shot: on"
        } else {
            if (isAr) "إبقاء الخطوط بعد التسديدة: لا" else "Keep lines after the shot: off"
        }
        paint(keepText, keepLines)
        suggestText?.text = if (suggestWanted) (if (isAr) "اقتراح: نعم" else "Suggest: on") else (if (isAr) "اقتراح: لا" else "Suggest: off")
        paint(suggestText, suggestWanted)
        practiceText?.text = if (autoWanted) (if (isAr) "تسديد تلقائي: نعم" else "Auto shot: on") + "\n" + whyText(isAr) else (if (isAr) "تسديد تلقائي: لا" else "Auto shot: off")
        paint(practiceText, autoWanted)
        speedText?.text = if (autoFast) (if (isAr) "السرعة: سريع" else "Speed: fast") else (if (isAr) "السرعة: عادي" else "Speed: normal")
        paint(speedText, autoFast)
        val qs = queue?.status().orEmpty()
        queueText?.text = (if (isAr) "دخول تلقائي للطاولات" else "Auto table entry") + (if (qs.isEmpty()) "" else ": $qs")
        paint(queueText, qs.isNotEmpty())
        // أول تشغيل: الشرح ظاهر، فنخفي الخيارات الثانوية كي لا تخرج القائمة من الشاشة
        val first = askHintV?.visibility == View.VISIBLE
        for (v in listOf(uncertainText, keepText, suggestText, practiceText, queueText)) v?.visibility = if (first) View.GONE else View.VISIBLE
        speedText?.visibility = if (first || !autoWanted) View.GONE else View.VISIBLE
        if (CHECK) {
            checkText?.text = if (checkOn) (if (isAr) "فحص الدقة: نعم" else "Accuracy check: on") else (if (isAr) "فحص الدقة: لا" else "Accuracy check: off")
            paint(checkText, checkOn)
            checkText?.visibility = if (first) View.GONE else View.VISIBLE
            checkBoxV?.visibility = if (first || !checkOn) View.GONE else View.VISIBLE
            val rows = checkRows
            checkInfo?.text = if (rows.isEmpty()) (if (isAr) "العب عادي. النتيجة تظهر هنا بعد كل ضربة" else "play normally. results appear here after each shot")
                else ShotCheck.line(rows.size, rows.last(), isAr) + "\n" + ShotCheck.summary(rows, isAr)
            // مكان النتيجة: يختفي الخياران مؤقتاً كي لا تطول القائمة عن الشاشة
            if (checkOn) { uncertainText?.visibility = View.GONE; keepText?.visibility = View.GONE }
        }
    }

    // ---------- فحص الدقة (نسخة التجربة فقط) ----------

    private var checkText: TextView? = null
    private var checkInfo: TextView? = null
    private var checkBoxV: LinearLayout? = null
    /** مطفأ عند كل تشغيل */
    private var checkOn = false
    /** آخر الضربات المفحوصة (تُستبدل القائمة كاملة، ولا تُعدَّل) */
    private var checkRows: List<ShotCheck.Row> = emptyList()
    /** الحساب على خيط وحده بأولوية دنيا: لا يؤخر التنبؤ */
    private var checkPool: ExecutorService? = null
    private var learnPool: ExecutorService? = null

    private fun checkRow(lines: TextView): View {
        val c = chip("") { setCheck(!checkOn) }
        checkText = c
        lines.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        c.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6f) }
        return LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; addView(lines); addView(c) }
    }

    private fun checkBox(): View {
        val isAr = Lang.isAr(this)
        val info = TextView(this).apply { setTextColor(0xFFA7F3D0.toInt()); textSize = 13f; gravity = Gravity.CENTER; maxLines = 4 }
        val copy = chip(if (isAr) "نسخ التقرير" else "Copy report") { copyCheck() }
        val again = chip(if (isAr) "جولة جديدة" else "New round") { checkRows = emptyList(); refreshFab() }
        copy.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        again.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6f) }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; addView(copy); addView(again) }
        checkInfo = info
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(6f), 0, 0); addView(full(info)); addView(full(row)) }.also { checkBoxV = it }
    }

    private fun setCheck(on: Boolean) {
        checkOn = on
        if (on && checkPool == null) checkPool = Executors.newSingleThreadExecutor { t -> Thread(t, "cheto-check").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
        workerH?.post {
            engine.onChecked = if (!on) null else { s ->
                runCatching { checkPool?.execute { runCatching { ShotCheck.judge(s) }.onSuccess { r -> main.post { if (checkOn) { checkRows = (checkRows + r).takeLast(12); refreshFab() } } } } }
            }
            engine.checkShots = on
        }
        refreshFab()
    }

    private fun copyCheck() {
        val isAr = Lang.isAr(this)
        if (checkRows.isEmpty()) { Toast.makeText(this, if (isAr) "لا ضربات بعد" else "no shots yet", Toast.LENGTH_SHORT).show(); return }
        val game = GameLauncher.installedVersion(this) ?: "?"
        val mode = if (powerMode != AUTO) (if (isAr) "يدوي $powerMode" else "manual $powerMode") else (if (isAr) "تلقائي ${engine.cueBars}${if (engine.cueFromMenu) " من القائمة" else " من الضربات"}" else "auto ${engine.cueBars} ${if (engine.cueFromMenu) "list" else "shots"}")
        val head = "Pool Aim Easy ${BuildConfig.UPDATE_TAG}-${BuildConfig.BUILD_NUMBER} | 8BP $game\n" +
            (if (isAr) "القوة: $mode | مستوى التدوير: ${engine.spinLevel} | اقتراح: ${if (suggestWanted) "نعم" else "لا"}" else "power: $mode | spin level: ${engine.spinLevel} | suggest: ${if (suggestWanted) "on" else "off"}") +
            "\n#h ${Build.MANUFACTURER} ${Build.MODEL} sdk${Build.VERSION.SDK_INT} screen ${realW}x$realH capture ${capW}x$capH table ${engine.checkTable}"
        val text = ShotCheck.report(checkRows, head, isAr)
        val ok = runCatching { getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("check", text)) }.isSuccess
        Toast.makeText(this, if (ok) (if (isAr) "اتنسخ التقرير" else "report copied") else (if (isAr) "لم يُنسخ، خذ صورة شاشة" else "not copied, take a screenshot"), Toast.LENGTH_SHORT).show()
    }

    // ---------- التقاط الشاشة ----------

    private fun realSize(): Point {
        val dm = getSystemService(DisplayManager::class.java)
        val d = dm.getDisplay(Display.DEFAULT_DISPLAY)
        val p = Point()
        @Suppress("DEPRECATION")
        d.getRealSize(p)
        return p
    }

    private fun setupCapture() {
        val mp = projection ?: return
        val p = realSize()
        realW = p.x; realH = p.y
        val k = min(1.0, MAX_LONG_SIDE.toDouble() / max(realW, realH))
        capW = (realW * k).roundToInt() and 1.inv()
        capH = (realH * k).roundToInt() and 1.inv()
        val r = ImageReader.newInstance(capW, capH, PixelFormat.RGBA_8888, 2)
        r.setOnImageAvailableListener({ onFrame(it) }, workerH)
        reader = r
        vdisplay = runCatching {
            mp.createVirtualDisplay(
                "cheto", capW, capH, resources.displayMetrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, workerH
            )
        }.getOrNull()
        if (vdisplay == null) stopSelf()
    }

    /** دوران الشاشة (اللعبة أفقية): نعيد ضبط مقاس الالتقاط ليطابق الشاشة دائماً */
    private val rotationWatch = object : Runnable {
        override fun run() {
            if (!running) return
            // لا طاولة 15 دقيقة (خرج من اللعبة ونسي شيتو يعمل): نغلقه تلقائياً توفيراً للبطارية
            if (SystemClock.uptimeMillis() - lastTableAt > AUTO_STOP_MS) { stopSelf(); return }
            try { followRotation() } finally { main.postDelayed(this, 500L) }
        }

        private fun followRotation() {
            val p = realSize()
            if (p.x != realW || p.y != realH) {
                // تدوير الشاشة: الأيقونة العائمة تبقى ملتصقة بحافتها على نفس نسبة الارتفاع
                arrangeFab()
                placeAutoButton()
                queue?.rotated()
                val vd = vdisplay
                if (vd != null) {
                    realW = p.x; realH = p.y
                    val k = min(1.0, MAX_LONG_SIDE.toDouble() / max(realW, realH))
                    val nw = (realW * k).roundToInt() and 1.inv()
                    val nh = (realH * k).roundToInt() and 1.inv()
                    val old = reader
                    val r = ImageReader.newInstance(nw, nh, PixelFormat.RGBA_8888, 2)
                    r.setOnImageAvailableListener({ onFrame(it) }, workerH)
                    capW = nw; capH = nh
                    vd.resize(nw, nh, resources.displayMetrics.densityDpi)
                    vd.surface = r.surface
                    reader = r
                    workerH?.post {
                        engine.reset()
                        runCatching { old?.close() }
                    }
                    overlay?.clear()
                }
            }
        }
    }

    private fun onFrame(r: ImageReader) {
        val img = runCatching { r.acquireLatestImage() }.getOrNull() ?: return
        try {
            val now = SystemClock.uptimeMillis()
            // حتى 15 إطاراً في الثانية أثناء وجود طاولة، و4 فقط خارجها (توفير البطارية)؛
            // ولنصف ثانية بعد كل ضربة كل الإطارات (قياس سرعة البيضاء = قوة العصا)
            // وأثناء سحب العصا، أو حين يحرّكها التسديد التلقائي، 30 إطاراً في الثانية
            val gap = if (engine.wantsFastFrames) 0L else if (engine.isPulling || engine.handsMoving) 33L else if (tableSeen || engine.cueListOpen) 66L else 250L
            if (now - lastFrameAt < gap || !busy.compareAndSet(false, true)) return
            lastFrameAt = now
            try {
                val w = img.width; val h = img.height
                val plane = img.planes[0]
                val buf = plane.buffer
                val ps = plane.pixelStride; val rs = plane.rowStride
                val need = buf.remaining()
                if (bytes.size < need) bytes = ByteArray(need)
                buf.get(bytes, 0, need)
                if (pixels.size != w * h) pixels = IntArray(w * h)
                val px = pixels; val b = bytes
                for (y in 0 until h) {
                    var o = y * rs
                    val row = y * w
                    for (x in 0 until w) {
                        px[row + x] = ((b[o].toInt() and 255) shl 16) or ((b[o + 1].toInt() and 255) shl 8) or (b[o + 2].toInt() and 255)
                        o += ps
                    }
                }
                // طابع الصورة الدقيق (نانوثانية) لقياس السرعة
                process(RgbFrame(w, h, px), now, img.timestamp / 1e9)
            } finally {
                busy.set(false)
            }
        } catch (e: Throwable) {
            // إطار تالف أو تغيّر المقاس أثناء القراءة، أو نفاد ذاكرة لحظي: نتجاهل الإطار ولا تتوقف الخدمة أبداً
            if (e is OutOfMemoryError) { bytes = ByteArray(0); pixels = IntArray(0) }
        } finally {
            runCatching { img.close() }
        }
    }

    // ---------- العقل: ChetoEngine (نفس الكود الذي نختبره على تسجيلات حقيقية) ----------

    private var tableSeen = false

    @Volatile private var lastTableAt = SystemClock.uptimeMillis()

    private fun process(f: RgbFrame, now: Long, frameTime: Double) {
        val r = engine.process(f, now, frameTime)
        tableSeen = engine.hasTable
        if (tableSeen) lastTableAt = now
        present(r)
        if (engine.suggest) afterSuggest(r)
        queue?.onFrame(f, tableSeen, engine.cueListOpen, now)
        // الخطوط مثبتة بعد التسديدة: مراقبة دورية حتى لو توقفت الإطارات (شاشة ساكنة)
        if (engine.isFrozen && !ticking) { ticking = true; workerH?.postDelayed(frozenTick, 200L) }
    }

    // على خيط الرؤية فقط
    private var ticking = false
    private val frozenTick = object : Runnable {
        override fun run() {
            if (!running || !engine.isFrozen) { ticking = false; return }
            try { present(engine.tick(SystemClock.uptimeMillis())) } finally { workerH?.postDelayed(this, 200L) }
        }
    }

    private fun present(r: ChetoEngine.Result) {
        when (r.kind) {
            ChetoEngine.Kind.KEEP -> Unit
            ChetoEngine.Kind.HIDE -> main.post { overlay?.show(null, realW, realH) }
            ChetoEngine.Kind.SHOW -> {
                val fr = r.frame
                main.post { overlay?.show(fr, realW, realH) }
            }
        }
    }
}

/** نافذة الرسم: مسار كل كرة بلونها الحقيقي (البيضاء بالأبيض)، وأماكن توقفها، والجيوب التي ستدخلها. */
class ChetoOverlayView(ctx: Context) : View(ctx) {
    private var fr: ChetoEngine.Frame? = null
    private var realW = 0
    private var realH = 0
    private val loc = IntArray(2)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    // الجزء غير المضمون من المسار (يتغيّر بفرق تصويب عُشر درجة): متقطع وأخف
    private val lineDash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT; strokeJoin = Paint.Join.ROUND
    }
    private val ringDash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var dashFor = -1f
    private val path = Path()
    private val pathDash = Path()
    private val keepOut = Path()
    // علامات اقتراح التصويب
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val markLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val markPath = Path()

    fun show(f: ChetoEngine.Frame?, rw: Int, rh: Int) {
        fr = f; realW = rw; realH = rh
        invalidate()
    }

    fun clear() { fr = null; invalidate() }

    /** خطأ في رسم إطار واحد يُهمل، ولا يُسقط التطبيق */
    override fun onDraw(c: Canvas) {
        val n = c.save()
        try { drawFrame(c) } catch (e: Exception) { android.util.Log.e("PoolAim", "draw failed", e) } finally { c.restoreToCount(n) }
    }

    private fun drawFrame(c: Canvas) {
        val f = fr ?: return
        if (f.capW <= 0 || f.capH <= 0 || realW <= 0) return
        getLocationOnScreen(loc)
        val sx = realW.toFloat() / f.capW
        val sy = realH.toFloat() / f.capH
        val g = f.geom
        val dens = resources.displayMetrics.density
        // خطوط سميكة وواضحة بعرض ثابت (مستقلة عن إعدادات الوضع اليدوي): 3.4dp للمسارات و3dp للحلقات
        line.strokeWidth = max(5f, 3.4f * dens)
        ring.strokeWidth = max(4f, 3.0f * dens)
        if (dashFor != line.strokeWidth) {
            dashFor = line.strokeWidth
            val lw = line.strokeWidth
            lineDash.strokeWidth = lw
            lineDash.pathEffect = android.graphics.DashPathEffect(floatArrayOf(lw * 2.2f, lw * 1.8f), 0f)
            ringDash.strokeWidth = ring.strokeWidth
            ringDash.pathEffect = android.graphics.DashPathEffect(floatArrayOf(ring.strokeWidth * 1.6f, ring.strokeWidth * 1.6f), 0f)
        }
        val rPx = (g.ballR * sx).toFloat()
        fun px(x: Double) = (g.pxX(x) * sx).toFloat() - loc[0]
        fun py(y: Double) = (g.pxY(y) * sy).toFloat() - loc[1]
        // خطوط اللعبة ودائرتها لا نرسم فوقها (يمر خطنا تحتها)، وإلا قطعناها في الصورة الملتقطة فلا تُقرأ
        keepOut.reset()
        val ox = loc[0].toFloat(); val oy = loc[1].toFloat()
        val ks = f.keepSegs
        var i = 0
        while (i + 3 < ks.size) {
            val x1 = ks[i] * sx - ox; val y1 = ks[i + 1] * sy - oy
            val x2 = ks[i + 2] * sx - ox; val y2 = ks[i + 3] * sy - oy
            val len = hypot(x2 - x1, y2 - y1)
            if (len > 0.5f) {
                val hw = f.keepHalf * sx
                val ux = (x2 - x1) / len; val uy = (y2 - y1) / len
                val nx = -uy * hw; val ny = ux * hw
                val ex = ux * hw * 0.5f; val ey = uy * hw * 0.5f
                keepOut.moveTo(x1 - ex + nx, y1 - ey + ny)
                keepOut.lineTo(x2 + ex + nx, y2 + ey + ny)
                keepOut.lineTo(x2 + ex - nx, y2 + ey - ny)
                keepOut.lineTo(x1 - ex - nx, y1 - ey - ny)
                keepOut.close()
            }
            i += 4
        }
        val kc = f.keepCircles
        i = 0
        while (i + 2 < kc.size) {
            keepOut.addCircle(kc[i] * sx - ox, kc[i + 1] * sy - oy, kc[i + 2] * sx, Path.Direction.CW)
            i += 3
        }
        // الجيب المختار: إطار أخضر، ويمتلئ حين يُدخل التصويب الحالي الكرة فعلاً. تحت الخطوط، ولا يغطي كرة قريبة منه
        val hint = f.hint
        if (hint != null && hint.pocket >= 0) {
            val pc = pocketAt(g, hint.pocket)
            val hx = px(pc[0]); val hy = py(pc[1]); val hr = rPx * 1.4f
            markPath.reset()
            var j = 0
            while (j + 2 < hint.clear.size) { markPath.addCircle(hint.clear[j] * sx - ox, hint.clear[j + 1] * sy - oy, hint.clear[j + 2] * sx, Path.Direction.CW); j += 3 }
            val cut = !markPath.isEmpty
            if (cut) { c.save(); c.clipOutPath(markPath) }
            // برتقالي: طاولة الجيب المحدد، وعلى اللاعب أن يختار هذا الجيب في اللعبة أولاً
            mark.color = if (hint.hot) 0xFF16A34A.toInt() else if (hint.tap) 0x59F59E0B else 0x5916A34A
            c.drawCircle(hx, hy, hr, mark)
            markLine.color = if (hint.hot) 0xFFBBF7D0.toInt() else if (hint.tap) 0xFFFBBF24.toInt() else 0xFF22C55E.toInt()
            markLine.strokeWidth = ring.strokeWidth
            c.drawCircle(hx, hy, hr, markLine)
            if (cut) c.restore()
        }
        val clipped = !keepOut.isEmpty
        if (clipped) {
            c.save()
            c.clipOutPath(keepOut)
        }
        for (p in f.pred.paths) {
            if (!p.moved) continue
            val col = if (p.index == f.cue) 0xFFFFFFFF.toInt() else (0xFF000000.toInt() or (f.colors.getOrNull(p.index) ?: 0xFFFFFF))
            line.color = col
            ring.color = col
            lineDash.color = (col and 0x00FFFFFF) or 0xC8000000.toInt()
            ringDash.color = lineDash.color
            // بداية المسار التي ترسمها اللعبة بنفسها (أو تغطيها الكرة) لا نرسم فوقها: نمشي عليها عبر الأضلاع حتى نتجاوزها
            val skip = ((f.skips.getOrNull(p.index) ?: 0.0) * sx).toFloat()
            // ما بعد الطول الموثوق: متقطع
            val tu = f.trust.getOrNull(p.index) ?: Double.POSITIVE_INFINITY
            val trustPx = if (tu.isInfinite()) Float.MAX_VALUE else (tu * g.scale * sx).toFloat()
            var walked = 0f
            path.reset(); pathDash.reset()
            for (leg in p.legs) {
                val n = leg.size / 2
                if (n < 2) continue
                var ax = px(leg[0]); var ay = py(leg[1])
                // خط متصل داخل الضلع الواحد (انحناء سلس وتقطيع منتظم)
                var solidOpen = false; var dashOpen = false
                for (k in 1 until n) {
                    val bx = px(leg[k * 2]); val by = py(leg[k * 2 + 1])
                    val seg = hypot(bx - ax, by - ay)
                    if (seg > 0f) {
                        val e = walked + seg
                        // جزء ثابت: [max(skip, walked), min(trust, e)]
                        val s0 = max(skip, walked); val s1 = min(trustPx, e)
                        if (s1 > s0) {
                            val t0 = (s0 - walked) / seg; val t1 = (s1 - walked) / seg
                            if (!solidOpen || s0 > walked) path.moveTo(ax + (bx - ax) * t0, ay + (by - ay) * t0)
                            path.lineTo(ax + (bx - ax) * t1, ay + (by - ay) * t1)
                            solidOpen = s1 >= e
                        } else solidOpen = false
                        // جزء متقطع: [max(skip, trust, walked), e]
                        val d0 = max(max(skip, trustPx), walked)
                        if (e > d0) {
                            val t0 = (d0 - walked) / seg
                            if (!dashOpen || d0 > walked) pathDash.moveTo(ax + (bx - ax) * t0, ay + (by - ay) * t0)
                            pathDash.lineTo(bx, by)
                            dashOpen = true
                        } else dashOpen = false
                    }
                    walked += seg
                    ax = bx; ay = by
                }
            }
            if (!path.isEmpty) c.drawPath(path, line)
            if (!pathDash.isEmpty) c.drawPath(pathDash, lineDash)
            // مكان توقف الكرة: حلقة بحجم الكرة؛ أو حلقة كبيرة حول الجيب إن دخلته (متقطعة إن لم يكن مضموناً)
            val sure = trustPx >= walked
            val last = if (p.open) p.legs.lastOrNull { it.size >= 4 } else null
            if (last == null) c.drawCircle(px(p.endX), py(p.endY), if (p.pocket < 0) rPx else rPx * 1.6f, if (sure) ring else ringDash)
            else {
                // ضربة البداية: الكرة تكمل بعد هنا إلى مكان غير مضمون. رأس سهم، لا حلقة توقف
                val m = last.size
                val ex = px(last[m - 2]); val ey = py(last[m - 1]); val dx = ex - px(last[m - 4]); val dy = ey - py(last[m - 3])
                val d = hypot(dx, dy)
                if (d > 0f && walked > skip) {
                    val tx = dx / d; val ty = dy / d; val hs = rPx * 0.55f
                    path.reset()
                    path.moveTo(ex - (tx + ty) * hs, ey - (ty - tx) * hs)
                    path.lineTo(ex, ey)
                    path.lineTo(ex - (tx - ty) * hs, ey - (ty + tx) * hs)
                    c.drawPath(path, line)
                }
            }
        }
        // الاتجاه المقترح: دائرة موضع البيضاء عند التلامس، وسهم يبيّن إلى أين تُدار العصا
        if (hint != null && !hint.to.isNaN()) {
            markLine.color = 0xFF4ADE80.toInt()
            markLine.strokeWidth = ring.strokeWidth
            if (!f.pred.ghostX.isNaN()) c.drawCircle(px(f.pred.ghostX), py(f.pred.ghostY), rPx, markLine)
            var d = hint.to - hint.from
            while (d > Math.PI) d -= 2 * Math.PI
            while (d < -Math.PI) d += 2 * Math.PI
            val cue = f.pred.paths.firstOrNull { it.index == f.cue }?.legs?.firstOrNull()
            if (kotlin.math.abs(d) > ChetoEngine.ARC_MIN && cue != null && cue.size >= 2) {
                val qx = px(cue[0]); val qy = py(cue[1]); val rr = rPx * ChetoEngine.ARC_R.toFloat()
                val n = max(2, (kotlin.math.abs(d) * 28).toInt())
                markPath.reset()
                val gap = ChetoEngine.arcGap(d) * (if (d > 0) 1 else -1)
                for (k in 0..n) {
                    val a = hint.from + gap + (d - gap) * k / n
                    val ax = qx + rr * kotlin.math.cos(a).toFloat(); val ay = qy + rr * kotlin.math.sin(a).toFloat()
                    if (k == 0) markPath.moveTo(ax, ay) else markPath.lineTo(ax, ay)
                }
                c.drawPath(markPath, markLine)
                // رأس السهم على اتجاه الدوران
                val s = if (d > 0) 1f else -1f
                val ca = kotlin.math.cos(hint.to).toFloat(); val sa = kotlin.math.sin(hint.to).toFloat()
                val tx = -sa * s; val ty = ca * s
                val ex = qx + rr * ca; val ey = qy + rr * sa; val hs = rPx * 0.95f
                markPath.reset()
                markPath.moveTo(ex + tx * hs * 0.4f, ey + ty * hs * 0.4f)
                markPath.lineTo(ex - tx * hs + ca * hs * 0.8f, ey - ty * hs + sa * hs * 0.8f)
                markPath.lineTo(ex - tx * hs - ca * hs * 0.8f, ey - ty * hs - sa * hs * 0.8f)
                markPath.close()
                mark.color = 0xFF4ADE80.toInt()
                c.drawPath(markPath, mark)
            }
        }
        if (clipped) c.restore()
        // علامة السحب: مثلثان على جانبي شريط القوة، خارج مجراه (رأس العصا داخله يُقرأ منه مقدار السحب)
        if (hint != null && !hint.barX.isNaN() && !hint.barY.isNaN()) {
            val bx = (hint.barX * sx).toFloat() - ox; val by = (hint.barY * sy).toFloat() - oy
            val k = if (hint.pullOk) 1.35f else 1f
            mark.color = if (hint.pullOk) 0xFFBBF7D0.toInt() else 0xFF22C55E.toInt()
            for (s in intArrayOf(-1, 1)) {
                val tip = bx + s * rPx * BAR_GAP
                markPath.reset()
                markPath.moveTo(tip, by)
                markPath.lineTo(tip + s * rPx * 1.15f * k, by - rPx * 0.75f * k)
                markPath.lineTo(tip + s * rPx * 1.15f * k, by + rPx * 0.75f * k)
                markPath.close()
                c.drawPath(markPath, mark)
            }
        }
    }

    /** مركز علامة الجيب (وحدات الطاولة)، نفس ترتيب جيوب المحاكاة */
    private fun pocketAt(g: TableGeom, p: Int): DoubleArray {
        val m = ChetoEngine.pocketMark(g, p)
        return doubleArrayOf(g.tX(m[0]), g.tY(m[1]))
    }

    private companion object {
        /** بُعد رأس المثلث عن محور شريط القوة (بنصف قطر الكرة) */
        const val BAR_GAP = 2.45f
    }
}

/** قائمة تُمرَّر بالإصبع إن زاد طولها عن الحد */
class MenuScroll(ctx: Context, private val cap: () -> Int) : android.widget.ScrollView(ctx) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(cap().coerceAtLeast(1), View.MeasureSpec.AT_MOST))
    }
}

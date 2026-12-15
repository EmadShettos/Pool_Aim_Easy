package com.example.poolaim

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * وضع «شيتو»: التنبؤ التلقائي بمسارات كل الكرات فوق اللعبة.
 *
 * يقرأ الشاشة فقط (بإذن تسجيل الشاشة من النظام) ولا يلمس اللعبة إطلاقاً:
 *  1. يجد الطاولة وحواف الوسائد (TableVision.calibrate) ويتحقق منها كل بضع ثوانٍ.
 *  2. يكتشف الكرات في بداية كل دور قبل أن نرسم شيئاً، ويثبّتها أثناء التصويب (الكرات لا تتحرك أثناء التصويب).
 *  3. في كل إطار يقرأ خط تصويب اللعبة من الكرة البيضاء، ويحاكي الضربة لكل الكرات (PoolPhysics.simulateAll).
 *  4. يرسم المسارات في نافذة شفافة لا تستقبل اللمس، فيلعب المستخدم بشكل طبيعي.
 *
 * ألوان الرسم كلها مشبعة (لا أبيض) حتى لا تختلط بخط اللعبة الأبيض عند قراءة الشاشة.
 */
class ChetoService : Service() {

    companion object {
        const val EXTRA_CODE = "cheto_code"
        const val EXTRA_DATA = "cheto_data"
        const val ACTION_STOP = "com.example.poolaim.CHETO_STOP"
        private const val NOTIF_ID = 7
        private const val MAX_LONG_SIDE = 1920

        @Volatile
        var running = false
            private set

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, ChetoService::class.java)) }
        }
    }

    private val main = Handler(Looper.getMainLooper())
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
    private var geom: TableGeom? = null
    private var geomAt = 0L
    private var geomMissSince = 0L
    private var balls: List<SeenBall> = emptyList()
    private var cueIdx = -1
    private var ballsAt = 0L
    private var lastAimAt = 0L
    private var hiddenAt = 0L
    private var lastKey = ""
    // شريط القوة: عموده على الشاشة، وموضع رأس العصا وهي ساكنة، وقاعدة الشريط، وآخر قوة سحبها اللاعب
    private var barX = -1
    private var restTip = Double.NaN
    private var barBottom = Double.NaN
    private var lastPull = 0.5
    private var settingsAt = 0L
    private var cueLevel = 10
    private var powerPct = 100
    private var thickness = 2f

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
        val t = HandlerThread("cheto-vision").apply { start() }
        worker = t
        workerH = Handler(t.looper)
        addOverlay()
        setupCapture()
        main.postDelayed(rotationWatch, 500L)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        main.removeCallbacks(rotationWatch)
        runCatching { vdisplay?.release() }
        vdisplay = null
        runCatching { reader?.close() }
        reader = null
        runCatching { projection?.stop() }
        projection = null
        overlay?.let { v -> runCatching { wm?.removeView(v) } }
        overlay = null
        worker?.quitSafely()
        worker = null
        workerH = null
        super.onDestroy()
    }

    // ---------- إشعار الخدمة (مع زر إيقاف) ----------

    private fun startAsForeground() {
        val ch = "cheto"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val isAr = Lang.isAr(this)
        nm.createNotificationChannel(NotificationChannel(ch, if (isAr) "شيتو - التنبؤ التلقائي" else "Cheto auto prediction", NotificationManager.IMPORTANCE_LOW))
        val stopPi = PendingIntent.getService(
            this, 0, Intent(this, ChetoService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(this, ch)
            .setContentTitle(if (isAr) "شيتو يعمل: التنبؤ التلقائي" else "Cheto is running: auto prediction")
            .setContentText(if (isAr) "افتح الطاولة وصوّب، والمسارات تظهر تلقائياً" else "Open a table and aim; paths appear automatically")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, if (isAr) "إيقاف شيتو" else "Stop Cheto", stopPi).build())
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, n)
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
            val p = realSize()
            if (p.x != realW || p.y != realH) {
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
                        geom = null; balls = emptyList(); cueIdx = -1
                        runCatching { old?.close() }
                    }
                    overlay?.clear()
                }
            }
            main.postDelayed(this, 500L)
        }
    }

    private fun onFrame(r: ImageReader) {
        val img = runCatching { r.acquireLatestImage() }.getOrNull() ?: return
        try {
            val now = SystemClock.uptimeMillis()
            // حتى 15 إطاراً في الثانية أثناء وجود طاولة، و4 فقط خارجها (توفير البطارية)
            val gap = if (geom != null) 66L else 250L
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
                process(RgbFrame(w, h, px), now)
            } finally {
                busy.set(false)
            }
        } catch (e: Exception) {
            // إطار تالف أو تغيّر المقاس أثناء القراءة: نتجاهله
        } finally {
            runCatching { img.close() }
        }
    }

    // ---------- العقل: من الصورة إلى المسارات ----------

    private fun readSettings(now: Long) {
        if (now - settingsAt < 2000L) return
        settingsAt = now
        val sp = getSharedPreferences("pool_aim", Context.MODE_PRIVATE)
        cueLevel = sp.getInt("pro_cue", 10).coerceIn(1, 10)
        powerPct = sp.getInt("pro_power", 100).coerceIn(5, 100)
        thickness = sp.getFloat("thick", 2f).coerceIn(1f, 10f)
    }

    private fun process(f: RgbFrame, now: Long) {
        readSettings(now)
        // 1) الطاولة
        var g = geom
        if (g == null || now - geomAt > 3000L) {
            val ng = TableVision.calibrate(f)
            if (ng != null) {
                if (g == null || !g.similar(ng)) { balls = emptyList(); cueIdx = -1; barX = -1; restTip = Double.NaN; barBottom = Double.NaN }
                g = ng; geom = ng; geomAt = now; geomMissSince = 0L
            } else if (g == null) {
                publish(null)
                return
            } else {
                // قد تحجب قائمة أو رسالة الطاولة لحظياً؛ نتخلى عنها بعد ثانيتين من الغياب
                if (geomMissSince == 0L) geomMissSince = now
                if (now - geomMissSince > 2000L) { geom = null; balls = emptyList(); cueIdx = -1; publish(null); return }
            }
        }
        val geo = g ?: return
        // 2) شريط القوة (رخيص: العمود محفوظ). الرأس ينزل عند السحب، فأعلى موضع له = وضع السكون
        val pw = TableVision.readPower(f, geo, barX)
        var pull = lastPull
        if (pw != null) {
            if (!pw.pulling) {
                barX = pw.x
                restTip = if (restTip.isNaN()) pw.tipY else min(restTip, pw.tipY)
                barBottom = if (barBottom.isNaN()) pw.bottomY else max(barBottom, pw.bottomY)
            } else if (!restTip.isNaN() && barBottom - restTip > 5.0) {
                // أقصى نزول لرأس العصا ≈ 90% من طول الشريط (مقاس من تسجيل حقيقي عند القوة القصوى)
                pull = ((pw.tipY - restTip) / ((barBottom - restTip) * 0.902)).coerceIn(0.0, 1.0)
                lastPull = pull
            }
        }
        // 3) التصويب بالكرات المثبتة. لا نرسم فوق خط اللعبة أبداً، فقراءته لا تتأثر بخطوطنا
        var aim: SeenAim? = balls.getOrNull(cueIdx)?.let { TableVision.detectAim(f, geo, it) }?.takeIf { it.quality >= 0.5 }
        if (aim == null) {
            if (!lastPublishedEmpty) {
                // ضد الوميض: إطار واحد ضائع لا يخفي الخطوط؛ نخفيها فقط إذا غاب التصويب أكثر من ثلث ثانية
                if (now - lastAimAt < 350L) return
                publish(null)
                hiddenAt = now
                return
            }
            // بعد إخفاء خطوطنا ننتظر حتى يصل الإطار النظيف، ثم نكتشف الكرات من جديد (بين الضربات أو عند نقل البيضاء)
            if (now - hiddenAt < 120L) return
            if (balls.isEmpty() || now - ballsAt > 330L) {
                val sc = TableVision.analyze(f, geo)
                ballsAt = now
                if (sc != null) {
                    balls = sc.balls
                    cueIdx = if (sc.cue != null) sc.balls.indexOf(sc.cue) else -1
                    aim = sc.aim?.takeIf { it.quality >= 0.5 }
                }
            }
            if (aim == null) return
        }
        lastAimAt = now
        val cue = balls.getOrNull(cueIdx) ?: return
        // 4) المحاكاة (فقط إذا تغيّر شيء: الزاوية، البيضاء، الكرات، القوة)
        val key = "%.3f|%.1f|%.1f|%d|%d|%.2f".format(Math.toDegrees(aim.angle), cue.x, cue.y, balls.size, cueLevel, pull)
        if (key == lastKey) return
        lastKey = key
        val xs = DoubleArray(balls.size) { geo.tX(balls[it].x) }
        val ys = DoubleArray(balls.size) { geo.tY(balls[it].y) }
        val v0 = PoolPhysics.shotSpeedFromPull(cueLevel, pull)
        val pr = PoolPhysics.simulateAll(xs, ys, cueIdx, cos(aim.angle), sin(aim.angle), v0)
        val colors = IntArray(balls.size) { balls[it].lineColor }
        // مقاس الإطار نفسه (لا capW/capH) لأن الدوران قد يغيّرهما في نفس اللحظة
        publish(Frame(geo, pr, cueIdx, f.w, f.h, thickness, colors, aim.length))
    }

    /** ما يُرسم: المسارات بوحدات الطاولة + التحويل إلى بكسلات الالتقاط */
    class Frame(
        val geom: TableGeom, val pred: PoolPhysics.Prediction, val cue: Int, val capW: Int, val capH: Int, val thickness: Float,
        /** لون مسار كل كرة = لونها الحقيقي */
        val colors: IntArray,
        /** طول خط اللعبة الظاهر من البيضاء (بكسلات الالتقاط): لا نرسم فوقه */
        val guideLen: Double
    )

    private var lastPublishedEmpty = true
    private fun publish(fr: Frame?) {
        if (fr == null) {
            if (lastPublishedEmpty) return
            lastPublishedEmpty = true
            lastKey = ""
        } else {
            lastPublishedEmpty = false
        }
        main.post { overlay?.show(fr, realW, realH) }
    }
}

/** نافذة الرسم: مسارات كل الكرات بألوان مشبعة، وأماكن توقفها، والجيوب التي ستدخلها. */
class ChetoOverlayView(ctx: Context) : View(ctx) {
    private var fr: ChetoService.Frame? = null
    private var realW = 0
    private var realH = 0
    private val loc = IntArray(2)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val path = Path()

    fun show(f: ChetoService.Frame?, rw: Int, rh: Int) {
        fr = f; realW = rw; realH = rh
        invalidate()
    }

    fun clear() { fr = null; invalidate() }

    override fun onDraw(c: Canvas) {
        val f = fr ?: return
        if (f.capW <= 0 || f.capH <= 0 || realW <= 0) return
        getLocationOnScreen(loc)
        val sx = realW.toFloat() / f.capW
        val sy = realH.toFloat() / f.capH
        val g = f.geom
        val dens = resources.displayMetrics.density
        line.strokeWidth = max(2f, f.thickness * dens * 0.8f)
        ring.strokeWidth = max(1.5f, f.thickness * dens * 0.7f)
        val rPx = (g.ballR * sx).toFloat()
        fun px(x: Double) = (g.pxX(x) * sx).toFloat() - loc[0]
        fun py(y: Double) = (g.pxY(y) * sy).toFloat() - loc[1]
        val guideScreen = (f.guideLen * sx).toFloat()
        for (p in f.pred.paths) {
            if (!p.moved) continue
            // البيضاء بالأبيض، وكل كرة بلونها الحقيقي
            val col = if (p.index == f.cue) 0xFFFFFFFF.toInt() else (0xFF000000.toInt() or (f.colors.getOrNull(p.index) ?: 0xFFFFFF))
            line.color = col
            ring.color = col
            for ((li, leg) in p.legs.withIndex()) {
                val n = leg.size / 2
                if (n < 2) continue
                // نقطة البداية: البيضاء تبدأ بعد نهاية خط اللعبة (اللعبة ترسمه بنفسها ولا نغطيه)؛
                // باقي الكرات تبدأ من حافتها لا من مركزها
                val skip = if (li == 0) (if (p.index == f.cue) guideScreen else rPx * 1.1f) else 0f
                path.reset()
                var started = false
                var walked = 0f
                var ax = px(leg[0]); var ay = py(leg[1])
                for (k in 1 until n) {
                    val bx = px(leg[k * 2]); val by = py(leg[k * 2 + 1])
                    val seg = hypot(bx - ax, by - ay)
                    if (!started) {
                        if (walked + seg > skip) {
                            val t = if (seg > 0f) (skip - walked) / seg else 0f
                            path.moveTo(ax + (bx - ax) * t, ay + (by - ay) * t)
                            path.lineTo(bx, by)
                            started = true
                        }
                        walked += seg
                    } else {
                        path.lineTo(bx, by)
                    }
                    ax = bx; ay = by
                }
                if (started) c.drawPath(path, line)
            }
            // مكان توقف الكرة: حلقة بحجم الكرة؛ أو حلقة كبيرة حول الجيب إن دخلته
            c.drawCircle(px(p.endX), py(p.endY), if (p.pocket < 0) rPx else rPx * 1.6f, ring)
        }
    }
}

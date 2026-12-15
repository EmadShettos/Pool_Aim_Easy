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
    private var noAimSince = 0L
    private var lastKey = ""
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
                if (g == null || !g.similar(ng)) { balls = emptyList(); cueIdx = -1 }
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
        // 2) التصويب بالكرات المثبتة، أو اكتشاف الكرات من جديد إن لم يوجد تصويب
        var aim: SeenAim? = null
        val cached = balls.getOrNull(cueIdx)
        if (cached != null) aim = TableVision.detectAim(f, geo, cached)?.takeIf { it.quality >= 0.5 }
        if (aim == null) {
            if (noAimSince == 0L) noAimSince = now
            // بين الضربات (الكرات تتحرك أو تُوضع البيضاء): نعيد الاكتشاف كل ثلث ثانية
            if (balls.isEmpty() || now - ballsAt > 330L) {
                val sc = TableVision.analyze(f, geo)
                ballsAt = now
                if (sc != null) {
                    balls = sc.balls
                    cueIdx = if (sc.cue != null) sc.balls.indexOf(sc.cue) else -1
                    aim = sc.aim?.takeIf { it.quality >= 0.5 }
                }
            }
            if (aim == null) { publish(null); return }
        }
        noAimSince = 0L
        val cue = balls.getOrNull(cueIdx) ?: run { publish(null); return }
        // 3) المحاكاة (فقط إذا تغيّر شيء)
        val key = "%.3f|%.1f|%.1f|%d|%d|%d".format(Math.toDegrees(aim.angle), cue.x, cue.y, balls.size, cueLevel, powerPct)
        if (key == lastKey) return
        lastKey = key
        val xs = DoubleArray(balls.size) { geo.tX(balls[it].x) }
        val ys = DoubleArray(balls.size) { geo.tY(balls[it].y) }
        val v0 = PoolPhysics.shotSpeed(cueLevel, powerPct)
        val pr = PoolPhysics.simulateAll(xs, ys, cueIdx, cos(aim.angle), sin(aim.angle), v0)
        // مقاس الإطار نفسه (لا capW/capH) لأن الدوران قد يغيّرهما في نفس اللحظة
        publish(Frame(geo, pr, cueIdx, f.w, f.h, thickness))
    }

    /** ما يُرسم: المسارات بوحدات الطاولة + التحويل إلى بكسلات الالتقاط */
    class Frame(val geom: TableGeom, val pred: PoolPhysics.Prediction, val cue: Int, val capW: Int, val capH: Int, val thickness: Float)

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

    // البيضاء سماوي، ثم ألوان مختلفة لكل كرة تتحرك (لا أبيض أبداً)
    private val cueColor = 0xFF00E5FF.toInt()
    private val palette = intArrayOf(0xFFFF3DCB.toInt(), 0xFFFFD21F.toInt(), 0xFF4ADE80.toInt(), 0xFFFF8A3D.toInt(), 0xFFA78BFA.toInt(), 0xFFFF5A5A.toInt())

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
        line.strokeWidth = f.thickness * dens * 1.2f
        ring.strokeWidth = max(1.5f, f.thickness * dens)
        val rPx = (g.ballR * sx).toFloat()
        fun px(x: Double) = (g.pxX(x) * sx).toFloat() - loc[0]
        fun py(y: Double) = (g.pxY(y) * sy).toFloat() - loc[1]
        var ci = 0
        for (p in f.pred.paths) {
            if (!p.moved) continue
            val col = if (p.index == f.cue) cueColor else palette[ci++ % palette.size]
            line.color = col
            ring.color = col
            for ((li, leg) in p.legs.withIndex()) {
                val n = leg.size / 2
                if (n < 2) continue
                path.reset()
                var sxp = px(leg[0]); var syp = py(leg[1])
                // أول ضلع يبدأ من حافة الكرة لا من مركزها (حتى لا نغطي الكرة نفسها)
                if (li == 0) {
                    val dx = px(leg[2]) - sxp; val dy = py(leg[3]) - syp
                    val d = hypot(dx, dy)
                    if (d > rPx * 1.2f) { sxp += dx / d * rPx * 1.1f; syp += dy / d * rPx * 1.1f }
                }
                path.moveTo(sxp, syp)
                for (k in 1 until n) path.lineTo(px(leg[k * 2]), py(leg[k * 2 + 1]))
                c.drawPath(path, line)
            }
            if (p.pocket < 0) {
                // مكان توقف الكرة: حلقة بحجم الكرة
                c.drawCircle(px(p.endX), py(p.endY), rPx, ring)
            } else {
                // دخلت الجيب: حلقة كبيرة حول الجيب
                c.drawCircle(px(p.endX), py(p.endY), rPx * 1.6f, ring)
            }
        }
        // نقطة الاصطدام الأول للبيضاء
        if (!f.pred.ghostX.isNaN()) {
            ring.color = cueColor
            c.drawCircle(px(f.pred.ghostX), py(f.pred.ghostY), rPx, ring)
        }
    }
}

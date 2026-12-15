package com.example.poolaim

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * عقل وضع «شيتو»: من صورة الشاشة إلى ما يُرسم فوق اللعبة.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android، فيُختبر على الكمبيوتر بتسجيلات لعب حقيقية بنفس الكود الذي يعمل على الهاتف.
 * يستدعيه ChetoService لكل إطار ملتقط، ويرسم ChetoOverlayView النتيجة.
 *
 * المبادئ:
 *  - لا نرسم فوق خطوط اللعبة إطلاقاً (خط التصويب، خط انحراف البيضاء، خط الكرة المستهدفة): اللعبة ترسمها بنفسها،
 *    ومساراتنا تبدأ من حيث تنتهي، فتبقى قراءة الشاشة نظيفة ولا ترمش الخطوط.
 *  - أول تصادم يُؤخذ من خطوط اللعبة نفسها (أدق من حسابه من مواضع الكرات في الضربات الرفيعة).
 *  - القوة تُقرأ مباشرة من شريط القوة أثناء السحب.
 */
class ChetoEngine {

    /** ما يُرسم: المسارات بوحدات الطاولة + التحويل إلى بكسلات الالتقاط. */
    class Frame(
        val geom: TableGeom,
        val pred: PoolPhysics.Prediction,
        val cue: Int,
        val capW: Int,
        val capH: Int,
        /** لون مسار كل كرة = لونها الحقيقي (البيضاء تُرسم بالأبيض) */
        val colors: IntArray,
        /** لكل كرة: طول بداية مسارها (بكسلات الالتقاط، من مركزها) الذي ترسمه اللعبة بنفسها أو تغطيه الكرة، فلا نرسم فوقه */
        val skips: DoubleArray
    )

    enum class Kind { KEEP, HIDE, SHOW }

    class Result(val kind: Kind, val frame: Frame? = null)

    private val keep = Result(Kind.KEEP)
    private val hide = Result(Kind.HIDE)

    /** قوة العصا (1..10) من إعدادات المستخدم */
    var cueLevel = 1

    /** معامل السرعة (1 = ثوابت اللعبة). للمعايرة على تسجيلات حقيقية فقط */
    var speedScale = 1.0

    // الطاولة
    private var geom: TableGeom? = null
    private var geomAt = 0L
    private var geomMissSince = 0L

    // الكرات (تُكتشف على صورة نظيفة، وتبقى ثابتة أثناء التصويب)
    private var balls: List<SeenBall> = emptyList()
    private var cueIdx = -1
    private var ballsAt = 0L

    // حالة العرض
    private var shown = false
    private var lastAimAt = 0L
    private var hiddenAt = 0L
    private var lastKey = ""

    // شريط القوة
    private var barX = -1
    private val restTips = DoubleArray(31)
    private var restN = 0
    private var restPos = 0
    private var barBottom = Double.NaN
    private var prevRaw = Double.NaN
    private var pullingAt = -1_000_000L
    private var pullingNow = false
    var lastPull = 0.5
        private set

    /** للاختبار: آخر قراءة */
    var lastAim: SeenAim? = null
        private set
    var lastContact: TableVision.Contact? = null
        private set
    val currentBalls: List<SeenBall> get() = balls
    /** هل الطاولة ظاهرة الآن (لتقليل معدل الالتقاط خارج اللعب) */
    val hasTable: Boolean get() = geom != null
    val currentCue: Int get() = cueIdx

    fun reset() {
        geom = null; balls = emptyList(); cueIdx = -1; shown = false; lastKey = ""
        barX = -1; restN = 0; restPos = 0; barBottom = Double.NaN; prevRaw = Double.NaN
    }

    private fun restTip(): Double {
        if (restN == 0) return Double.NaN
        val a = restTips.copyOf(restN)
        a.sort()
        return a[restN / 2]
    }

    fun process(f: RgbFrame, now: Long): Result {
        // 1) الطاولة (يُعاد التحقق منها كل 3 ثوانٍ)
        var g = geom
        if (g == null || now - geomAt > 3000L) {
            val ng = TableVision.calibrate(f)
            if (ng != null) {
                if (g == null || !g.similar(ng)) {
                    balls = emptyList(); cueIdx = -1
                    barX = -1; restN = 0; restPos = 0; barBottom = Double.NaN
                }
                g = ng; geom = ng; geomAt = now; geomMissSince = 0L
            } else if (g == null) {
                return hideNow(now)
            } else {
                // قد تحجب قائمة أو رسالة الطاولة لحظياً؛ نتخلى عنها بعد ثانيتين من الغياب
                if (geomMissSince == 0L) geomMissSince = now
                if (now - geomMissSince > 2000L) { geom = null; balls = emptyList(); cueIdx = -1; return hideNow(now) }
            }
        }
        val geo = g ?: return keep

        // 2) شريط القوة
        val pull = readPull(f, geo, now)

        // 3) التصويب من البيضاء المعروفة
        val hint = if (shown) lastAim?.angle ?: Double.NaN else Double.NaN
        var aim: SeenAim? = balls.getOrNull(cueIdx)?.let { TableVision.detectAim(f, geo, it, hint) }?.takeIf { ok(it) }
        if (aim == null) {
            if (shown) {
                // انطلقت الضربة (أُفلت شريط القوة للتو): نخفي فوراً؛ وإلا إطار ضائع لا يخفي الخطوط قبل ثلث ثانية
                val released = !pullingNow && now - pullingAt < 450L
                if (!released && now - lastAimAt < 350L) return keep
                return hideNow(now)
            }
            // بعد إخفاء خطوطنا ننتظر الإطار النظيف، ثم نكتشف الكرات من جديد (بين الضربات أو عند نقل البيضاء)
            if (now - hiddenAt < 120L) return keep
            if (balls.isEmpty() || now - ballsAt > 330L) {
                val sc = TableVision.analyze(f, geo)
                ballsAt = now
                if (sc != null) {
                    adoptBalls(sc, geo)
                    aim = sc.aim?.takeIf { ok(it) }
                }
            }
            if (aim == null) return keep
        }
        lastAimAt = now
        lastAim = aim
        val cue = balls.getOrNull(cueIdx) ?: return keep

        // 4) أول تصادم كما ترسمه اللعبة
        val contact = TableVision.measureContact(f, geo, aim, balls, cueIdx)
        lastContact = contact

        // 5) المحاكاة (فقط إذا تغيّر شيء)
        val nAng = if (contact != null) Math.toDegrees(kotlin.math.atan2(contact.ny, contact.nx)) else 0.0
        val key = "%.3f|%.1f|%.1f|%d|%d|%.3f|%d|%.2f".format(
            Math.toDegrees(aim.angle), cue.x, cue.y, balls.size, cueLevel, pull, contact?.obj ?: -1, nAng
        )
        if (key == lastKey && shown) return keep
        lastKey = key
        val n = balls.size
        val xs = DoubleArray(n) { geo.tX(balls[it].x) }
        val ys = DoubleArray(n) { geo.tY(balls[it].y) }
        val ux = cos(aim.angle); val uy = sin(aim.angle)
        if (contact != null && contact.measured && contact.obj in 0 until n) {
            // نضع الكرة المستهدفة حيث يقول خط اللعبة: على بعد قطر كرة من نقطة التلامس، في اتجاه خط اللعبة.
            // نقطة التلامس = إسقاط مركز الدائرة الشبحية على خط التصويب (فتلمسها البيضاء هناك بالضبط)
            val gx = aim.ghostX - cue.x; val gy = aim.ghostY - cue.y
            val along = gx * ux + gy * uy
            val px = cue.x + along * ux; val py = cue.y + along * uy
            val ox = px + 2 * geo.ballR * contact.nx
            val oy = py + 2 * geo.ballR * contact.ny
            // حماية: تصحيح صغير فقط (خطأ قراءة)، لا نقل الكرة إلى مكان آخر
            val o = balls[contact.obj]
            if (hypot(ox - o.x, oy - o.y) <= geo.ballR * 0.5) {
                xs[contact.obj] = geo.tX(ox); ys[contact.obj] = geo.tY(oy)
            }
        }
        val v0 = PoolPhysics.shotSpeedFromPull(cueLevel, pull) * speedScale
        val pr = PoolPhysics.simulateAll(xs, ys, cueIdx, ux, uy, v0)
        val colors = IntArray(n) { balls[it].lineColor }
        val R = geo.ballR
        val skips = DoubleArray(n) { R * 1.1 }
        skips[cueIdx] = max(R * 1.1, (if (aim.fromStick) 0.0 else aim.length) + (contact?.cueLen ?: 0.0))
        if (contact != null && contact.obj in 0 until n) skips[contact.obj] = max(R * 1.1, contact.objLen)
        shown = true
        return Result(Kind.SHOW, Frame(geo, pr, cueIdx, f.w, f.h, colors, skips))
    }

    private fun ok(a: SeenAim) = a.quality >= (if (a.fromStick) 0.35 else 0.5)

    private fun hideNow(now: Long): Result {
        if (!shown) return keep
        shown = false
        lastKey = ""
        hiddenAt = now
        return hide
    }

    /**
     * كرات جديدة من صورة نظيفة. إذا كانت الطاولة ساكنة (معظم الكرات في نفس أماكنها) نُبقي الكرات التي غابت هذه المرة فقط
     * (كرة تحت العصا أو تحت خط اللعبة لحظياً)، فلا تختفي كرة من المحاكاة بسبب إطار واحد.
     */
    private fun adoptBalls(sc: Scene, g: TableGeom) {
        val nb = ArrayList(sc.balls)
        val old = balls
        if (old.isNotEmpty() && nb.isNotEmpty()) {
            val tol = 1.5
            val same = nb.count { b -> old.any { hypot(it.x - b.x, it.y - b.y) <= tol } }
            // كل كرة الآن في مكانها السابق تماماً (لم تُلعب ضربة بين القراءتين؛ البيضاء تتحرك دائماً في أي ضربة)،
            // وغابت كرة أو كرتان فقط: غابتا لحظياً لا أنهما دخلتا جيباً
            if (same == nb.size && old.size - same in 1..2) {
                val aim = sc.aim
                for (o in old) {
                    if (nb.any { hypot(it.x - o.x, it.y - o.y) < g.ballR * 1.5 }) continue
                    if (aim != null && !aim.ghostX.isNaN() && hypot(o.x - aim.ghostX, o.y - aim.ghostY) < g.ballR * 1.2) continue
                    nb.add(o)
                }
            }
        }
        balls = nb
        cueIdx = if (sc.cue != null) nb.indexOf(sc.cue) else -1
    }

    /**
     * القوة من شريط القوة: موضع رأس العصا داخل الشريط بالنسبة لموضعه ساكناً. أقصى نزول ≈ 90.2% من طول الشريط
     * (مقاس من تسجيلات حقيقية). لا نعتمد قراءة إلا إذا قاربت سابقتها: لحظة الإفلات تعطي إطاراً واحداً بقفزة خاطئة.
     */
    private fun readPull(f: RgbFrame, g: TableGeom, now: Long): Double {
        val pw = TableVision.readPower(f, g, barX)
        if (pw == null) { pullingNow = false; return lastPull }
        if (!pw.pulling) {
            pullingNow = false
            barX = pw.x
            restTips[restPos] = pw.tipY
            restPos = (restPos + 1) % restTips.size
            if (restN < restTips.size) restN++
            barBottom = if (barBottom.isNaN()) pw.bottomY else max(barBottom, pw.bottomY)
            prevRaw = Double.NaN
            return lastPull
        }
        pullingNow = true
        pullingAt = now
        val rt = restTip()
        if (rt.isNaN() || barBottom.isNaN() || barBottom - rt < 5.0) return lastPull
        val raw = ((pw.tipY - rt) / ((barBottom - rt) * 0.902)).coerceIn(0.0, 1.0)
        // السحب العادي يتحرك تدريجياً؛ قفزة كبيرة في إطار واحد = لحظة الإفلات (قراءة خاطئة)
        val stable = !prevRaw.isNaN() && abs(raw - prevRaw) <= 0.15
        prevRaw = raw
        if (stable) lastPull = raw
        return lastPull
    }
}

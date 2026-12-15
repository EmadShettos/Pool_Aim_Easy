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

    /**
     * أقصى سرعة انطلاق للعصا الحالية (وحدة/ثانية) = «قوة العصا». تُقاس تلقائياً بعد كل ضربة من حركة البيضاء الفعلية
     * (لا إعدادات يدوية): 666 = عصا المبتدئين (المستوى 1) ... 813 = المستوى 10.
     */
    var cuePower = DEFAULT_CUE_POWER
        private set

    companion object {
        /**
         * القيمة قبل أول قياس (أول تشغيل على الإطلاق): القوة الفعلية لعصا المبتدئين كما قيست من ضربات حقيقية
         * (الوسيط ≈ 700 من 14 ضربة على 4 تسجيلات، لا 666 من جدول المستويات). بعدها تُحفظ القيمة المقاسة وتُستخدم فور الدخول للطاولة.
         */
        const val DEFAULT_CUE_POWER = 700.0
    }

    /** هل قيست قوة العصا الحالية من ضربة حقيقية بعد (وإلا فهي القيمة المحفوظة أو الافتراضية) */
    var cuePowerMeasured = false
        private set

    /** يُستدعى (على نفس الخيط) عند تغيّر قوة العصا المقاسة، لحفظها وعرضها */
    var onCuePower: ((Double) -> Unit)? = null

    /** معامل السرعة (1 = ثوابت اللعبة). للمعايرة على تسجيلات حقيقية فقط */
    var speedScale = 1.0

    /** قيمة محفوظة من جلسة سابقة (تبقى حتى تُقاس من ضربة جديدة) */
    fun restoreCuePower(p: Double) {
        if (p in 500.0..1100.0) { cuePower = p; cuePowerRestored = true }
    }

    /** القيمة الحالية من جلسة سابقة */
    var cuePowerRestored = false
        private set

    /** للاختبار فقط */
    var trackDebug: ((String) -> Unit)? = null

    /** آخر قياسات قوة العصا (لكل ضربة) */
    private val powerHist = ArrayList<Double>()

    // تتبع البيضاء بعد إطلاق الضربة (لقياس قوة العصا)
    private var trk = false
    private var trkX = 0.0
    private var trkY = 0.0
    private var trkA = 0.0
    private var trkMax = 0.0
    private var trkPull = 0.0
    private var trkStart = 0.0
    private var trkMiss = 0
    private val trkT = ArrayList<Double>()
    private val trkS = ArrayList<Double>()

    /** أثناء تتبع البيضاء بعد الضربة نحتاج كل الإطارات (أدق قياس للسرعة) لنصف ثانية فقط */
    val wantsFastFrames: Boolean get() = trk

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
    /** آخر قراءتين للسحب متطابقتان (اليد ثابتة قبل الإفلات) */
    private var pullSteady = false
    private var pullFrames = 0

    /** اللاعب يسحب العصا الآن: نقرأ الإطارات أسرع لتتحرك المسارات بسلاسة مع القوة */
    val isPulling: Boolean get() = pullingNow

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
        trk = false
        geom = null; balls = emptyList(); cueIdx = -1; shown = false; forceSim = true; sAng = Double.NaN
        barX = -1; restN = 0; restPos = 0; barBottom = Double.NaN; prevRaw = Double.NaN
    }

    private fun restTip(): Double {
        if (restN == 0) return Double.NaN
        val a = restTips.copyOf(restN)
        a.sort()
        return a[restN / 2]
    }

    /**
     * now: الوقت بالمللي ثانية. frameTime: وقت التقاط الإطار بالثواني (طابع الصورة الدقيق)؛ إن لم يُعطَ يُستخدم now.
     */
    fun process(f: RgbFrame, now: Long, frameTime: Double = now / 1000.0): Result {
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

        // بعد الضربة مباشرة: نتتبع البيضاء على خط الضربة فقط (لا رسم، حساب قليل)
        if (trk) {
            trackStep(f, geo, frameTime)
            return keep
        }

        // 2) شريط القوة
        val pull = readPull(f, geo, now)

        // 3) التصويب. أثناء سحب القوة لا يتغير التصويب (الإصبع على الشريط): نعيد قراءته كل 3 إطارات فقط
        //    ونحدّث القوة في كل إطار، فتتحرك المسارات بسلاسة مع السحب دون حساب ثقيل
        val quick = pullingNow && shown && lastAim != null && quickFrames < 2
        var aim: SeenAim?
        if (quick) {
            quickFrames++
            aim = lastAim
        } else {
            quickFrames = 0
            val hint = if (shown) lastAim?.angle ?: Double.NaN else Double.NaN
            aim = balls.getOrNull(cueIdx)?.let { TableVision.detectAim(f, geo, it, hint) }?.takeIf { ok(it) }
            if (aim == null) {
                if (shown) {
                    // انطلقت الضربة (أُفلت شريط القوة للتو): نخفي فوراً؛ وإلا إطار ضائع لا يخفي الخطوط قبل ثلث ثانية
                    val released = !pullingNow && now - pullingAt < 450L
                    if (!released && now - lastAimAt < 350L) return keep
                    if (released) startTracking(geo, frameTime)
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
        }
        val cue = balls.getOrNull(cueIdx) ?: return keep
        if (!quick && shown && now - recheckAt > 700L) {
            recheckAt = now
            recheckBalls(f, geo, aim!!, cue)
        }
        if (!quick) {
            lastAimAt = now
            // 4) أول تصادم كما ترسمه اللعبة، ثم تثبيت القراءة إذا كان التصويب ساكناً
            val c = TableVision.measureContact(f, geo, aim!!, balls, cueIdx)
            stabilize(aim, c, cue)
            lastAim = aim
            lastContact = c
        }

        // 5) المحاكاة: فقط إذا تغيّر شيء بقدر يُرى (لا ارتعاش في الخطوط)
        val n = balls.size
        val changed = forceSim || !shown || n != simN || cue.x != simCx || cue.y != simCy || sObj != simObj ||
            abs(angDiff(sAng, simAng)) >= rad(0.008) ||
            (sNorm.isNaN() != simNorm.isNaN()) || (!sNorm.isNaN() && abs(angDiff(sNorm, simNorm)) >= rad(0.08)) ||
            abs(pull - simPull) >= 0.004 || abs(cuePower - simPower) >= 0.5
        if (!changed) return keep
        forceSim = false
        simN = n; simCx = cue.x; simCy = cue.y; simObj = sObj; simAng = sAng; simNorm = sNorm; simPull = pull; simPower = cuePower
        val xs = DoubleArray(n) { geo.tX(balls[it].x) }
        val ys = DoubleArray(n) { geo.tY(balls[it].y) }
        val ux = cos(sAng); val uy = sin(sAng)
        if (sMeasured && !sNorm.isNaN() && sObj in 0 until n && !sGx.isNaN()) {
            // نضع الكرة المستهدفة حيث يقول خط اللعبة: على بعد قطر كرة من نقطة التلامس، في اتجاه خط اللعبة.
            // نقطة التلامس = إسقاط مركز الدائرة الشبحية على خط التصويب (فتلمسها البيضاء هناك بالضبط)
            val gx = sGx - cue.x; val gy = sGy - cue.y
            val along = gx * ux + gy * uy
            val px = cue.x + along * ux; val py = cue.y + along * uy
            val ox = px + 2 * geo.ballR * cos(sNorm)
            val oy = py + 2 * geo.ballR * sin(sNorm)
            // حماية: تصحيح صغير فقط (خطأ قراءة)، لا نقل الكرة إلى مكان آخر
            val o = balls[sObj]
            if (hypot(ox - o.x, oy - o.y) <= geo.ballR * 0.5) {
                xs[sObj] = geo.tX(ox); ys[sObj] = geo.tY(oy)
            }
        }
        val v0 = PoolPhysics.shotSpeedFromPullPower(cuePower, pull) * speedScale
        val pr = PoolPhysics.simulateAll(xs, ys, cueIdx, ux, uy, v0)
        val colors = IntArray(n) { balls[it].lineColor }
        val R = geo.ballR
        val skips = DoubleArray(n) { R * 1.1 }
        // خطانا يبدآن بعد نهاية خطي اللعبة بهامش، ولا يغطيانهما أبداً؛ وإلا غطّى خطنا طرف خط اللعبة فقِسناه أقصر،
        // فيقصر الهامش ويغطي أكثر (حلقة تُفقد القياس). أقل طول متوقع لخطي اللعبة: 4.8 نصف قطر × جيب/جيب تمام زاوية القطع
        val cut = if (sNorm.isNaN()) 0.0 else abs(angDiff(sNorm, sAng))
        val gameObj = R * 4.8 * cos(cut).coerceAtLeast(0.0)
        val gameCue = R * 4.8 * sin(cut).coerceAtLeast(0.0)
        if (sStick) {
            // من العصا (لا دائرة ظاهرة): لا نرسم قرب البيضاء مباشرة، فقد تكون دائرة اللعبة القريبة هناك
            // ولو غطيناها لبقينا على العصا ولما قرأنا خطوط اللعبة أبداً
            skips[cueIdx] = R * 3.5
        } else if (sGx.isNaN()) {
            // الدائرة الشبحية لم تُقرأ هذه المرة: لا نغطي خط التصويب الظاهر إطلاقاً (وإلا غطيناها فلا تُقرأ بعدها)
            skips[cueIdx] = max(R * 1.1, sAimLen + R * 1.6)
        } else {
            skips[cueIdx] = max(R * 1.1, sAimLen + max(if (sCueLen > 0) sCueLen + R * 0.6 else R * 0.6, gameCue))
        }
        if (sObj in 0 until n) skips[sObj] = max(R * 1.1, max(if (sObjLen > 0) sObjLen + R * 0.6 else 0.0, gameObj))
        shown = true
        return Result(Kind.SHOW, Frame(geo, pr, cueIdx, f.w, f.h, colors, skips))
    }

    // ---------- إعادة التحقق من الكرات أثناء التصويب ----------

    private var recheckAt = 0L
    private var pendingAdd: List<SeenBall> = emptyList()

    /**
     * الكرات تُقرأ مرة عند بداية الدور؛ إن صادف ذلك إطاراً انتقالياً (بداية اللعبة، إشعار، رسالة) نقصت الكرات طوال الدور.
     * كل 0.7 ثانية نقرأ الطاولة من جديد: أي كرة جديدة تظهر في قراءتين متتاليتين بنفس المكان تُضاف للمحاكاة.
     */
    private fun recheckBalls(f: RgbFrame, g: TableGeom, aim: SeenAim, cue: SeenBall) {
        val R = g.ballR
        val fresh = TableVision.detectBalls(f, g)
        val add = fresh.filter { b ->
            balls.none { hypot(it.x - b.x, it.y - b.y) < R * 1.5 } &&
                hypot(b.x - cue.x, b.y - cue.y) > R * 1.5 &&
                (aim.ghostX.isNaN() || hypot(b.x - aim.ghostX, b.y - aim.ghostY) > R * 1.2)
        }
        if (add.isEmpty()) { pendingAdd = emptyList(); return }
        val confirmed = add.filter { b -> pendingAdd.any { hypot(it.x - b.x, it.y - b.y) <= 2.0 } }
        pendingAdd = add
        if (confirmed.isNotEmpty()) {
            balls = balls + confirmed
            forceSim = true
        }
    }

    // ---------- تثبيت القراءة ----------

    private var quickFrames = 0
    private var forceSim = true
    private var sAng = Double.NaN
    private var sNorm = Double.NaN
    private var sMeasured = false
    private var sObj = -1
    private var sGx = Double.NaN
    private var sGy = Double.NaN
    private var sAimLen = 0.0
    private var sCueLen = 0.0
    private var sObjLen = 0.0
    private var sStick = false
    private var sCueX = Double.NaN
    private var sCueY = Double.NaN
    private var simN = -1
    private var simCx = Double.NaN
    private var simCy = Double.NaN
    private var simObj = -1
    private var simAng = Double.NaN
    private var simNorm = Double.NaN
    private var simPull = -1.0
    private var simPower = 0.0

    private fun rad(d: Double) = Math.toRadians(d)

    private fun angDiff(a: Double, b: Double): Double {
        if (a.isNaN() || b.isNaN()) return Math.PI
        var d = a - b
        while (d > Math.PI) d -= 2 * Math.PI
        while (d < -Math.PI) d += 2 * Math.PI
        return d
    }

    /**
     * التصويب الساكن يُقرأ في كل إطار بفروق صغيرة (±0.5° في اتجاه الكرة المستهدفة): متوسط متحرك يزيلها.
     * أي حركة حقيقية للتصويب (أكثر من 0.05°) تُعتمد فوراً بلا تأخير.
     */
    private fun stabilize(aim: SeenAim, c: TableVision.Contact?, cue: SeenBall) {
        val obj = c?.obj ?: -1
        // قراءة فاشلة واحدة للتصادم (c == null) لا تُلغي ما قيس من قبل ما دام التصويب ساكناً
        val still = !sAng.isNaN() && abs(angDiff(aim.angle, sAng)) < rad(0.05) &&
            cue.x == sCueX && cue.y == sCueY && (obj == sObj || c == null) && aim.fromStick == sStick
        if (!still) {
            sAng = aim.angle; sGx = aim.ghostX; sGy = aim.ghostY; sAimLen = aim.length; sStick = aim.fromStick
            sObj = obj
            sNorm = if (c != null) kotlin.math.atan2(c.ny, c.nx) else Double.NaN
            sMeasured = c?.measured ?: false
            sCueLen = c?.cueLen ?: 0.0; sObjLen = c?.objLen ?: 0.0
            sCueX = cue.x; sCueY = cue.y
            return
        }
        sAng += angDiff(aim.angle, sAng) * 0.35
        sAimLen += (aim.length - sAimLen) * 0.35
        if (!aim.ghostX.isNaN()) {
            if (sGx.isNaN()) { sGx = aim.ghostX; sGy = aim.ghostY } else { sGx += (aim.ghostX - sGx) * 0.35; sGy += (aim.ghostY - sGy) * 0.35 }
        }
        if (c != null) {
            val nn = kotlin.math.atan2(c.ny, c.nx)
            if (c.measured) {
                sNorm = if (sNorm.isNaN() || !sMeasured) nn else sNorm + angDiff(nn, sNorm) * 0.25
                sMeasured = true
            } else if (!sMeasured) {
                sNorm = nn
            }
            sCueLen += (c.cueLen - sCueLen) * 0.3
            sObjLen += (c.objLen - sObjLen) * 0.3
        }
    }

    private fun ok(a: SeenAim) = a.quality >= (if (a.fromStick) 0.35 else 0.5)

    private fun hideNow(now: Long): Result {
        if (!shown) return keep
        shown = false
        forceSim = true
        sAng = Double.NaN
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

    // ---------- قوة العصا تلقائياً ----------

    /** لحظة إطلاق الضربة: نبدأ تتبع البيضاء من موضعها على خط التصويب حتى قبيل أول تصادم */
    private fun startTracking(g: TableGeom, t: Double) {
        val aim = lastAim ?: return
        val cue = balls.getOrNull(cueIdx) ?: return
        // نقيس فقط إذا كانت القوة معروفة بدقة لحظة الإفلات: اليد ثابتة على الشريط (قوة خاطئة = قياس خاطئ لقوة العصا).
        // السحب الكامل مقبول: الشريط عند نهايته الثابتة يعني أقصى قوة بالضبط (أغلب ضربات اللاعبين بأقصى قوة)
        if (!pullSteady || pullFrames < 3 || lastPull < 0.25) return
        trk = true
        trkX = cue.x; trkY = cue.y; trkA = aim.angle
        // قبل أول تصادم فقط (الدائرة الشبحية = موضع البيضاء لحظة التصادم)
        trkMax = if (!aim.fromStick && !aim.ghostX.isNaN()) aim.length - g.ballR * 1.3 else g.ballR * 30
        trkPull = lastPull
        trkStart = t
        trkMiss = 0
        trkT.clear(); trkS.clear()
    }

    private fun trackStep(f: RgbFrame, g: TableGeom, t: Double) {
        if (t - trkStart > 0.7) { finishTracking(); return }
        val s = TableVision.cueAlong(f, g, trkX, trkY, trkA, trkMax)
        if (s.isNaN()) {
            if (++trkMiss > 3) finishTracking()
            return
        }
        trkMiss = 0
        if (s > trkMax) { finishTracking(); return }
        // البيضاء ما زالت ساكنة (الإطار قبل الانطلاق): لا نسجلها
        if (s < g.ballR * 0.3) return
        trkT.add(t); trkS.add(s / g.scale)
    }

    /**
     * يطابق حركة البيضاء المرصودة (المسافة على خط الضربة مع الزمن) بمحاكاة انطلاقها بنفس الفيزياء:
     * السرعة = (1 − √(1 − السحب)) × قوة العصا. المجهولان: قوة العصا ولحظة الانطلاق بالضبط.
     */
    private fun finishTracking() {
        trk = false
        val k = trkT.size
        trackDebug?.invoke("track pull %.3f pts %d: %s".format(trkPull, k, (0 until k).joinToString(" ") { "%.3f:%.1f".format(trkT[it] - trkStart, trkS[it]) }))
        if (k < 3 || trkT[k - 1] - trkT[0] < 0.05) return
        val steps = 300
        var bestM = Double.NaN; var bestE = Double.MAX_VALUE
        var m = 500.0
        while (m <= 1050.0) {
            val S = PoolPhysics.freeTravel(PoolPhysics.shotSpeedFromPullPower(m, trkPull), steps)
            var t0 = trkT[0] - 0.15
            while (t0 < trkT[0]) {
                var e = 0.0
                for (j in 0 until k) {
                    val tau = trkT[j] - t0
                    val x = tau / PoolPhysics.STEP
                    val i = x.toInt()
                    val sim = if (i >= steps) S[steps] else S[i] + (S[i + 1] - S[i]) * (x - i)
                    val d = sim - trkS[j]
                    e += d * d
                    if (e >= bestE) break
                }
                if (e < bestE) { bestE = e; bestM = m }
                t0 += 0.002
            }
            m += 2.0
        }
        val rms = kotlin.math.sqrt(bestE / k)
        trackDebug?.invoke("  fit power %.0f rms %.2f".format(bestM, rms))
        // قياس غير موثوق (البيضاء انحرفت أو خلطنا بكرة أخرى): نتجاهله
        if (bestM.isNaN() || rms > 2.0 || bestM < 600.0 || bestM > 880.0) return
        addPowerSample(bestM)
    }

    /**
     * قوة العصا = وسيط آخر 7 قياسات (قياس شاذ واحد أو اثنان لا يغيّرانها).
     * تغيير العصا: 3 قياسات متتالية متقاربة فيما بينها وتبعد أكثر من 8% عن الوسيط السابق، فنبدأ منها.
     */
    private fun addPowerSample(m: Double) {
        powerHist.add(m)
        if (powerHist.size > 7) powerHist.removeAt(0)
        val n = powerHist.size
        if (n >= 5) {
            val last3 = powerHist.subList(n - 3, n).toList()
            val before = median(powerHist.subList(0, n - 3))
            val m3 = median(last3)
            if (last3.all { abs(it - before) / before > 0.08 } && last3.all { abs(it - m3) / m3 < 0.05 }) {
                powerHist.clear(); powerHist.addAll(last3)
            }
        }
        val med = median(powerHist)
        if (!cuePowerMeasured || abs(med - cuePower) >= 1.0) {
            cuePower = med
            cuePowerMeasured = true
            forceSim = true
            onCuePower?.invoke(med)
        }
    }

    private fun median(a: List<Double>): Double {
        val b = a.sorted()
        val n = b.size
        return if (n % 2 == 1) b[n / 2] else (b[n / 2 - 1] + b[n / 2]) / 2.0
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
            if (now - pullingAt > 500L) pullFrames = 0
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
        pullFrames++
        val rt = restTip()
        if (rt.isNaN() || barBottom.isNaN() || barBottom - rt < 5.0) return lastPull
        val raw = ((pw.tipY - rt) / ((barBottom - rt) * 0.902)).coerceIn(0.0, 1.0)
        // السحب العادي يتحرك تدريجياً؛ قفزة كبيرة في إطار واحد = لحظة الإفلات (قراءة خاطئة)
        val stable = !prevRaw.isNaN() && abs(raw - prevRaw) <= 0.15
        if (stable) {
            // ثابت تماماً (اللاعب ممسك بالعصا دون تحريك): شرط لقياس قوة العصا بدقة بعد الإفلات.
            // إطار القفزة لحظة الإفلات لا يغيّر هذا الحكم
            pullSteady = abs(raw - prevRaw) <= 0.02
            lastPull = raw
        } else if (prevRaw.isNaN()) {
            pullSteady = false
        }
        prevRaw = raw
        return lastPull
    }
}

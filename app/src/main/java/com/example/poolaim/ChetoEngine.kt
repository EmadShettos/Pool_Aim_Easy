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
    var cuePower = PoolPhysics.cueMaxPower(1)
        private set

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
        trk = false
        geom = null; balls = emptyList(); cueIdx = -1; shown = false; lastKey = ""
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

        // 3) التصويب من البيضاء المعروفة
        val hint = if (shown) lastAim?.angle ?: Double.NaN else Double.NaN
        var aim: SeenAim? = balls.getOrNull(cueIdx)?.let { TableVision.detectAim(f, geo, it, hint) }?.takeIf { ok(it) }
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
        lastAimAt = now
        lastAim = aim
        val cue = balls.getOrNull(cueIdx) ?: return keep

        // 4) أول تصادم كما ترسمه اللعبة
        val contact = TableVision.measureContact(f, geo, aim, balls, cueIdx)
        lastContact = contact

        // 5) المحاكاة (فقط إذا تغيّر شيء)
        val nAng = if (contact != null) Math.toDegrees(kotlin.math.atan2(contact.ny, contact.nx)) else 0.0
        val key = "%.3f|%.1f|%.1f|%d|%.1f|%.3f|%d|%.2f".format(
            Math.toDegrees(aim.angle), cue.x, cue.y, balls.size, cuePower, pull, contact?.obj ?: -1, nAng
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
        val v0 = PoolPhysics.shotSpeedFromPullPower(cuePower, pull) * speedScale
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

    // ---------- قوة العصا تلقائياً ----------

    /** لحظة إطلاق الضربة: نبدأ تتبع البيضاء من موضعها على خط التصويب حتى قبيل أول تصادم */
    private fun startTracking(g: TableGeom, t: Double) {
        val aim = lastAim ?: return
        val cue = balls.getOrNull(cueIdx) ?: return
        if (lastPull < 0.08) return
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
        if (bestM.isNaN() || rms > 2.0 || bestM < 540.0 || bestM > 1000.0) return
        addPowerSample(bestM)
    }

    /** الوسيط لآخر 5 ضربات؛ وإن خالفت آخر قراءتين الوسيط بأكثر من 6% فقد تغيّرت العصا: نبدأ من جديد */
    private fun addPowerSample(m: Double) {
        powerHist.add(m)
        if (powerHist.size > 5) powerHist.removeAt(0)
        val n = powerHist.size
        if (n >= 3) {
            val a = powerHist[n - 1]; val b = powerHist[n - 2]
            val med0 = median(powerHist.subList(0, n - 2))
            if (abs(a - med0) / med0 > 0.06 && abs(b - med0) / med0 > 0.06 && abs(a - b) / b < 0.06) {
                val keepA = a; val keepB = b
                powerHist.clear(); powerHist.add(keepB); powerHist.add(keepA)
            }
        }
        val med = median(powerHist)
        if (!cuePowerMeasured || abs(med - cuePower) >= 1.0) {
            cuePower = med
            cuePowerMeasured = true
            lastKey = ""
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

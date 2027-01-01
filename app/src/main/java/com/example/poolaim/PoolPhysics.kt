package com.example.poolaim

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * محرك فيزياء الوضع الاحترافي.
 *
 * يحاكي الضربة بنفس وحدات وثوابت طاولة اللعبة (طاولة 254 × 127 وحدة، كرة نصف قطرها 3.800475)
 * خطوة بخطوة (0.005 ثانية): انزلاق ثم دحرجة الكرة، تصادم الكرة البيضاء بالكرة المستهدفة،
 * الارتداد عن الوسائد (مع فقد السرعة وأثر الدوران)، فكوك الجيوب، ودخول الجيب.
 *
 * المدخلات: مركز الكرة البيضاء، مركز الكرة المستهدفة، وسرعة انطلاق الكرة البيضاء.
 * المخرجات: مسار الكرة المستهدفة حتى تقف أو تدخل الجيب.
 *
 * ملف Kotlin خالص (بدون أي استيراد من Android) ولا يمس الوضع العادي.
 */
object PoolPhysics {
    const val BALL_R = 3.800475
    const val TABLE_W = 254.0
    const val TABLE_H = 127.0

    private const val R2 = BALL_R * BALL_R
    private const val BOUND_L = -TABLE_W / 2.0 + BALL_R
    private const val BOUND_R = TABLE_W / 2.0 - BALL_R
    private const val BOUND_T = -TABLE_H / 2.0 + BALL_R
    private const val BOUND_B = TABLE_H / 2.0 - BALL_R

    private const val DT = 0.005
    private const val MIN_TIME = 1e-11
    private const val POCKET_R2 = 64.0

    // مراكز الجيوب الستة (x, y)
    private val POCKETS = doubleArrayOf(
        -130.8, -67.3, 0.0, -72.0, 130.8, -67.3,
        130.8, 67.3, 0.0, 72.0, -130.8, 67.3
    )

    // مضلع حواف الطاولة (الوسائد وفكوك الجيوب) — 46 نقطة
    private val SHAPE = doubleArrayOf(
        -127.0, 53.5, -136.9, 64.1, -138.2, 69.2, -136.7, 73.2, -132.7, 74.7, -127.6, 73.4,
        -117.0, 63.5, -7.8, 63.5, -6.1, 68.6, -5.7, 72.7, -3.7, 75.4, 0.0, 76.7,
        3.7, 75.4, 5.7, 72.7, 6.1, 68.6, 7.8, 63.5, 117.0, 63.5, 127.6, 73.4,
        132.7, 74.7, 136.7, 73.2, 138.2, 69.2, 136.9, 64.1, 127.0, 53.5, 127.0, -53.5,
        136.9, -64.1, 138.2, -69.2, 136.7, -73.2, 132.7, -74.7, 127.6, -73.4, 117.0, -63.5,
        7.8, -63.5, 6.1, -68.6, 5.7, -72.7, 3.7, -75.4, 0.0, -76.7, -3.7, -75.4,
        -5.7, -72.7, -6.1, -68.6, -7.8, -63.5, -117.0, -63.5, -127.6, -73.4, -132.7, -74.7,
        -136.7, -73.2, -138.2, -69.2, -136.9, -64.1, -127.0, -53.5
    )
    private const val SHAPE_N = 46

    // أقصى سرعة انطلاق لكل مستوى «قوة الضربة» كما تظهر أشرطتها في بيانات العصا داخل اللعبة (المستوى 1 = عصا المبتدئين).
    // مقاسة من مسار البيضاء الفعلي بعد ضربات حقيقية (مطابقة المسار هندسياً بلا توقيت): المبتدئين 666 (35 ضربة)،
    // قوة 2 = 714 (17 ضربة: 711–720)، قوة 4 ≈ 748 (5 ضربات على 4 تسجيلات: 740–755)، قوة 8 ≈ 805–816.
    // من 4 فما فوق تزيد مع الجذر التربيعي للمستوى: 584 + 82·√المستوى، و3 بين المقاسين
    private val CUE_POWER = doubleArrayOf(
        666.0, 714.0, 732.0, 748.0, 767.0, 785.0, 801.0, 816.0, 830.0, 843.0
    )

    // نسبة سحب شريط القوة الفعلية المقابلة لعلامات 25/50/75/100% (مقاسة من تسجيلات لعب حقيقية)
    private val PULL_PCT = doubleArrayOf(0.0, 25.0, 50.0, 75.0, 100.0)
    private val PULL_FRAC = doubleArrayOf(0.0, 0.296, 0.544, 0.783, 1.0)

    fun pullFraction(powerPct: Int): Double {
        val p = powerPct.coerceIn(0, 100).toDouble()
        for (i in 1 until PULL_PCT.size) {
            if (p <= PULL_PCT[i]) {
                val k = (p - PULL_PCT[i - 1]) / (PULL_PCT[i] - PULL_PCT[i - 1])
                return PULL_FRAC[i - 1] + (PULL_FRAC[i] - PULL_FRAC[i - 1]) * k
            }
        }
        return 1.0
    }

    /** سرعة انطلاق الكرة البيضاء (وحدة/ثانية) حسب قوة العصا (1..10) وقوة السحب (%) */
    fun shotSpeed(cueLevel: Int, powerPct: Int): Double {
        val maxPower = CUE_POWER[cueLevel.coerceIn(1, CUE_POWER.size) - 1]
        return (1.0 - sqrt(1.0 - pullFraction(powerPct))) * maxPower
    }

    /**
     * أقصى سرعة انطلاق حسب عدد خانات «قوة الضربة» المضاءة أمام العصا في قائمة اللعبة (الخضراء + بونص اللعبة البنفسجي).
     * كل خانة تزيد السرعة بالمقدار نفسه. الرقمان من 93 ضربة معاً بعصيان 0 و3 و5 و8 و10 خانات، أوفلاين وأونلاين.
     * الأونلاين يضيف الترقية والبونص، فتختلف خانات العصا نفسها عن الأوفلاين.
     */
    fun barPower(bars: Int): Double = BAR_BASE + BAR_STEP * bars.coerceIn(0, 16)

    /** أقرب عدد خانات لقوة معروفة */
    fun barsOf(power: Double): Int = ((power - BAR_BASE) / BAR_STEP).roundToInt().coerceIn(0, 16)

    private const val BAR_BASE = 666.0
    private const val BAR_STEP = 16.2

    /** أقصى سرعة انطلاق لمستوى قوة العصا (1..10) */
    fun cueMaxPower(cueLevel: Int): Double = CUE_POWER[cueLevel.coerceIn(1, CUE_POWER.size) - 1]

    /** أقرب مستوى قوة عصا (1..10) لأقصى سرعة انطلاق مقاسة */
    fun cueLevelOf(maxPower: Double): Int {
        var best = 1; var bd = Double.MAX_VALUE
        for (i in CUE_POWER.indices) { val d = abs(CUE_POWER[i] - maxPower); if (d < bd) { bd = d; best = i + 1 } }
        return best
    }

    /** سرعة الانطلاق من نسبة السحب (0..1) وأقصى سرعة للعصا (مقاسة تلقائياً) */
    fun shotSpeedFromPullPower(maxPower: Double, pull: Double): Double = (1.0 - sqrt(1.0 - pull.coerceIn(0.0, 1.0))) * maxPower

    /**
     * قوة الدوران عند حافة الكرة (نسبة من دوران الدحرجة الطبيعي) لكل درجة دوران للعصا (عدد الخانات المضاءة)، والحلقة عند الحافة.
     * مقاسة بمطابقة مسار البيضاء الحقيقي مع الزمن: الدرجة 0 = 0.385 (12 ضربة)، 4 = 0.72 (18 ضربة، خطأ 0.4 نصف قطر بعد 4 ثوانٍ)،
     * 5 = 0.75 (ضربتان)، 11 = 0.86 (3 ضربات). الزيادة كبيرة في الدرجات الأولى ثم تتباطأ؛ ما بين المقاسة على المنحنى نفسه.
     * الخانات قد تتجاوز 10 (زيادة بنفسجية).
     */
    private val SPIN_STRENGTH = doubleArrayOf(0.385, 0.59, 0.645, 0.69, 0.72, 0.75, 0.77, 0.79, 0.81, 0.83, 0.845, 0.86, 0.87, 0.88)

    fun spinStrength(spinLevel: Int): Double = SPIN_STRENGTH[spinLevel.coerceIn(0, SPIN_STRENGTH.size - 1)]

    /** سرعة الانطلاق من نسبة سحب العصا الفعلية في شريط القوة (0..1)، كما تقرؤها الشاشة مباشرة */
    fun shotSpeedFromPull(cueLevel: Int, pull: Double): Double {
        val maxPower = CUE_POWER[cueLevel.coerceIn(1, CUE_POWER.size) - 1]
        val p = pull.coerceIn(0.0, 1.0)
        return (1.0 - sqrt(1.0 - p)) * maxPower
    }

    // هامش صغير جدًا (0.001 وحدة) يُبقي الكرة الملاصقة للوسادة داخل حدود اللعب،
    // لأن الكرة الملتصقة بالوسادة تمامًا لا يُكتشف ارتدادها عنها فتخرج من الطاولة.
    private const val EDGE_EPS = 1e-3

    /** حصر مركز الكرة داخل حدود اللعب */
    fun clampX(x: Double) = x.coerceIn(BOUND_L + EDGE_EPS, BOUND_R - EDGE_EPS)
    fun clampY(y: Double) = y.coerceIn(BOUND_T + EDGE_EPS, BOUND_B - EDGE_EPS)

    /** هل النقطة داخل مضلع الطاولة (الوسائد وفكوك الجيوب) */
    private fun insideShape(x: Double, y: Double): Boolean {
        var inside = false
        var j = SHAPE_N - 1
        for (i in 0 until SHAPE_N) {
            val xi = SHAPE[i * 2]
            val yi = SHAPE[i * 2 + 1]
            val xj = SHAPE[j * 2]
            val yj = SHAPE[j * 2 + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * نتيجة المحاكاة.
     * legs: مسار الكرة المستهدفة؛ كل عنصر ضلع متصل (x0,y0,x1,y1,...) ينتهي عند ارتداد أو عند التوقف.
     * banks: عدد ارتدادات الكرة المستهدفة عن الوسائد.
     * hit: هل وصلت الكرة البيضاء إلى الكرة المستهدفة.
     * pocketed: هل دخلت الكرة المستهدفة الجيب.
     * endX/endY: موضع استقرار الكرة المستهدفة (أو موضع توقف البيضاء إذا لم تصل).
     */
    class Shot(
        val legs: List<DoubleArray>,
        val banks: Int,
        val hit: Boolean,
        val pocketed: Boolean,
        val endX: Double,
        val endY: Double
    )

    private class Ball(var x: Double, var y: Double) {
        var vx = 0.0
        var vy = 0.0
        var sx = 0.0
        var sy = 0.0
        var sz = 0.0
        var state = 1
        var on = true
        var pocket = -1

        fun moving() = vx != 0.0 || vy != 0.0 || sx != 0.0 || sy != 0.0 || sz != 0.0

        fun willCollideTable(t: Double): Boolean {
            val px = x + vx * t
            val py = y + vy * t
            val lx: Double
            val rx: Double
            val ty: Double
            val by: Double
            if (vx > 0.0) { lx = x; rx = px } else { lx = px; rx = x }
            if (vy > 0.0) { ty = y; by = py } else { ty = py; by = y }
            return lx < BOUND_L || rx > BOUND_R || ty < BOUND_T || by > BOUND_B
        }

        /** زمن الاصطدام بضلع من المضلع، أو NaN */
        fun lineColl(t: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
            if (vx == 0.0 && vy == 0.0) return Double.NaN
            val dx = bx - ax
            val dy = by - ay
            val v17 = dy * vx - dx * vy
            if (v17 == 0.0) return Double.NaN
            val inv = 1.0 / sqrt(dx * dx + dy * dy)
            val v21 = inv * BALL_R
            val v22 = x - ax - dy * v21
            val v23 = y - ay + dx * v21
            val v24 = (v22 * -vy - v23 * -vx) / v17
            if (v24 <= 0.0 || v24 >= 1.0) return Double.NaN
            val tm = (dx * v23 - dy * v22) / v17
            if (tm <= 0.0 || tm - 1e-11 > t) return Double.NaN
            if (vx * (dy * inv) + vy * -(dx * inv) > 0.0) return Double.NaN
            return tm
        }

        /** زمن الاصطدام برأس من رؤوس المضلع، أو NaN */
        fun pointColl(t: Double, px: Double, py: Double): Double {
            val dx = px - x
            val dy = py - y
            val v16 = -(vx * dx * 2.0) - (vy * dy * 2.0)
            if (v16 >= 0.0) return Double.NaN
            val vs = vx * vx + vy * vy
            val ds = dx * dx + dy * dy
            val us = v16 * v16
            if (ds - us / (vs * 4.0) >= R2) return Double.NaN
            val v22 = (-v16 - sqrt(us - vs * 4.0 * (ds - R2))) / (vs * 2.0)
            if (v22 < 0.0) return Double.NaN
            if (v22 - MIN_TIME > t) return Double.NaN
            return v22
        }

        /** زمن الاصطدام بكرة أخرى، أو NaN */
        fun ballColl(t: Double, o: Ball): Double {
            val rx = o.x - x
            val ry = o.y - y
            val dvx = o.vx - vx
            val dvy = o.vy - vy
            val v24 = (rx * dvx + ry * dvy) * 2.0
            if (v24 >= 0.0) return Double.NaN
            val dv2 = dvx * dvx + dvy * dvy
            val v27 = (rx * rx + ry * ry - R2 * 4) * (dv2 * 4.0)
            val sq = v24 * v24
            if (sq < v27) return Double.NaN
            val v28 = (-v24 - sqrt(sq - v27)) / (dv2 * 2.0)
            if (v28 < 0.0) return Double.NaN
            if (v28 - MIN_TIME > t) return Double.NaN
            return v28
        }

        /** احتكاك القماش لخطوة زمنية واحدة: انزلاق ثم دحرجة */
        fun calcVelocity() {
            if (!moving()) return
            val v15 = BALL_R * sx - vy
            val v16 = -vx - sy * BALL_R
            val v17 = sqrt(v16 * v16 + v15 * v15)
            val v18 = v17 * 0.00145772594752187
            if (v18 > MIN_TIME) {
                val v20 = if (v18 < DT) v18 else DT
                val v21 = 196.0 * v20 / v17
                val v22 = v16 * v21
                val v23 = v15 * v21
                vx += v22
                vy += v23
                sx -= v23 * 0.6578125102783204
                sy += v22 * 0.6578125102783204
            }
            if (v18 < DT) {
                val v24 = vx
                val v25 = vy
                val v27 = (DT - v18) * 10.878
                val sp = sqrt(v25 * v25 + v24 * v24)
                var v28 = if (sp > 0.0) 1.0 - v27 / sp else 0.0
                if (v28 < 0.0) v28 = 0.0
                vx = v24 * v28
                vy = v25 * v28
                sx = v25 * v28 / BALL_R
                sy = -(v24 * v28) / BALL_R
            }
            val v29 = 9.8 * DT
            sz = if (sz > 0.0) maxOf(sz - v29, 0.0) else minOf(sz + v29, 0.0)
        }

        /** الارتداد عن الوسادة: فقد السرعة العمودية وأثر الدوران */
        fun postCollision(angle: Double) {
            val c = cos(angle)
            val sn = sin(angle)
            val vX = c * vx - sn * vy
            val vY = sn * vx + c * vy
            val spinFactor = vX - BALL_R * sz
            val velocityFactor = abs(spinFactor) / 2.5
            val sdir = if (spinFactor > 0.0) 1.0 else -1.0
            var msf = 0.4 * abs(vY)
            if (velocityFactor < msf) msf = velocityFactor
            val spinChange = sdir * msf
            val nvX = vX - spinChange / 2.5
            val nvY = -0.804 * vY
            vx = sn * nvY + c * nvX
            vy = c * nvY - nvX * sn
            val nsX = sn * sx + c * sy
            val nsY = c * sx - sn * sy - vY * 0.1420875022201172
            val nsZ = sz + spinChange * 0.6578125102783204
            sx = sn * nsX + c * nsY
            sy = c * nsX - nsY * sn
            sz = nsZ
        }
    }

    private fun calcAngle(dx: Double, dy: Double): Double {
        if (dx == 0.0) return if (dy >= 0.0) Math.PI / 2 else Math.PI * 1.5
        var a = atan(dy / dx)
        if (dx < 0.0) a += Math.PI
        return a
    }

    /** مسجّل نقاط مسار الكرة المستهدفة */
    private class Recorder {
        val legs = ArrayList<DoubleArray>()
        private var buf = DoubleArray(512)
        private var n = 0

        fun add(x: Double, y: Double, force: Boolean) {
            if (n >= 2) {
                val dx = x - buf[n - 2]
                val dy = y - buf[n - 1]
                val d2 = dx * dx + dy * dy
                if (d2 < 1e-12) return
                if (!force && d2 < 0.0625) return
            }
            if (n + 2 > buf.size) buf = buf.copyOf(buf.size * 2)
            buf[n] = x
            buf[n + 1] = y
            n += 2
        }

        fun close() {
            if (n >= 4) legs.add(simplify(buf, n / 2, 0.04))
            n = 0
        }
    }

    /** تبسيط الخط (Douglas–Peucker) مع الحفاظ على شكل الانحناء */
    private fun simplify(pts: DoubleArray, count: Int, eps: Double): DoubleArray {
        if (count <= 2) return pts.copyOf(count * 2)
        val keep = BooleanArray(count)
        keep[0] = true
        keep[count - 1] = true
        val stack = IntArray(count * 2 + 4)
        var sp = 0
        stack[sp++] = 0
        stack[sp++] = count - 1
        while (sp > 0) {
            val b = stack[--sp]
            val a = stack[--sp]
            if (b - a < 2) continue
            val ax = pts[a * 2]
            val ay = pts[a * 2 + 1]
            val bx = pts[b * 2]
            val by = pts[b * 2 + 1]
            val dx = bx - ax
            val dy = by - ay
            val len = sqrt(dx * dx + dy * dy)
            var best = -1
            var bestD = eps
            for (i in a + 1 until b) {
                val px = pts[i * 2] - ax
                val py = pts[i * 2 + 1] - ay
                val dd = if (len < 1e-12) sqrt(px * px + py * py) else abs(dx * py - dy * px) / len
                if (dd > bestD) { bestD = dd; best = i }
            }
            if (best >= 0) {
                keep[best] = true
                stack[sp++] = a
                stack[sp++] = best
                stack[sp++] = best
                stack[sp++] = b
            }
        }
        var m = 0
        for (i in 0 until count) if (keep[i]) m++
        val out = DoubleArray(m * 2)
        var k = 0
        for (i in 0 until count) if (keep[i]) {
            out[k++] = pts[i * 2]
            out[k++] = pts[i * 2 + 1]
        }
        return out
    }

    /**
     * محاكاة ضربة مستقيمة: الكرة البيضاء عند (cueX, cueY) تنطلق بسرعة v0 نحو مركز الكرة المستهدفة (tgtX, tgtY).
     * كل الإحداثيات بوحدات الطاولة ومركزها (0,0).
     */
    fun simulate(
        cueX: Double, cueY: Double,
        tgtX: Double, tgtY: Double,
        v0: Double,
        maxTime: Double = 60.0
    ): Shot {
        val ddx = tgtX - cueX
        val ddy = tgtY - cueY
        val dist = sqrt(ddx * ddx + ddy * ddy)
        if (dist < 1e-9 || !(v0 > 0.0)) return Shot(emptyList(), 0, false, false, cueX, cueY)
        val ux = ddx / dist
        val uy = ddy / dist

        val tgt = Ball(tgtX, tgtY)
        val cue = Ball(cueX, cueY)
        val balls: Array<Ball>
        val rec = Recorder()
        var hit = false
        if (dist <= 2.0 * BALL_R + 1e-6) {
            // الكرتان متلامستان: تنتقل السرعة كاملة إلى الكرة المستهدفة مباشرة
            tgt.vx = v0 * ux
            tgt.vy = v0 * uy
            balls = arrayOf(tgt)
            hit = true
            rec.add(tgt.x, tgt.y, true)
        } else {
            cue.vx = v0 * ux
            cue.vy = v0 * uy
            balls = arrayOf(cue, tgt)
        }

        var banks = 0
        var pocketed = false
        var t = 0.0
        val n = balls.size
        // آخر موضع سليم للكرة المستهدفة داخل الطاولة
        var safeX = tgt.x
        var safeY = tgt.y

        main@ while (true) {
            var time = DT
            do {
                var time2 = time
                var kind = 0            // 0 لا شيء | 1 كرة-كرة | 2 ضلع | 3 رأس
                var cA: Ball? = null
                var cB: Ball? = null
                var cAngle = 0.0
                var cPx = 0.0
                var cPy = 0.0

                for (i in 0 until n) {
                    val b = balls[i]
                    if (!b.on) continue
                    if (b.state == 1) {
                        for (j in i + 1 until n) {
                            val o = balls[j]
                            if (o.state == 1) {
                                val r = b.ballColl(time2, o)
                                if (!r.isNaN()) { time2 = r; kind = 1; cA = b; cB = o }
                            }
                        }
                    }
                    if (b.willCollideTable(time2)) {
                        if (b.state == 1) {
                            for (p in 0 until 6) {
                                val px = POCKETS[p * 2] - b.x
                                val py = POCKETS[p * 2 + 1] - b.y
                                val d2 = px * px + py * py
                                if (d2 < POCKET_R2) {
                                    val ut = time2 * 120.0
                                    b.vx += px * ut
                                    b.vy += py * ut
                                    if (d2 < R2) { b.state = 2; b.pocket = p }
                                }
                            }
                        }
                        for (k in 0 until SHAPE_N) {
                            val k2 = (k + 1) % SHAPE_N
                            val ax = SHAPE[k * 2]
                            val ay = SHAPE[k * 2 + 1]
                            val bx = SHAPE[k2 * 2]
                            val by = SHAPE[k2 * 2 + 1]
                            var r = b.lineColl(time2, ax, ay, bx, by)
                            if (!r.isNaN()) {
                                time2 = r; kind = 2; cA = b
                                cAngle = -calcAngle(bx - ax, by - ay)
                            } else {
                                r = b.pointColl(time2, ax, ay)
                                if (!r.isNaN()) { time2 = r; kind = 3; cA = b; cPx = ax; cPy = ay }
                            }
                        }
                    }
                    if (b.state == 2) {
                        b.state = 3
                        b.on = false
                        b.vx = 0.0; b.vy = 0.0
                        b.sx = 0.0; b.sy = 0.0; b.sz = 0.0
                    }
                }

                for (b in balls) {
                    if (b.on && b.moving() && (b.vx != 0.0 || b.vy != 0.0)) {
                        b.x += b.vx * time2
                        b.y += b.vy * time2
                    }
                }

                if (!tgt.on) {
                    // دخلت الكرة المستهدفة الجيب
                    pocketed = true
                    if (hit) {
                        rec.add(tgt.x, tgt.y, true)
                        if (tgt.pocket >= 0) rec.add(POCKETS[tgt.pocket * 2], POCKETS[tgt.pocket * 2 + 1], true)
                    }
                    break@main
                }

                when (kind) {
                    1 -> {
                        val a = cA!!
                        val o = cB!!
                        val rx = a.x - o.x
                        val ry = a.y - o.y
                        val inv = 1.0 / sqrt(rx * rx + ry * ry)
                        val nx = rx * inv
                        val ny = ry * inv
                        val ca = a.vx * nx + a.vy * ny
                        val cb = o.vx * nx + o.vy * ny
                        val vax = nx * ca
                        val vay = ny * ca
                        val vbx = nx * cb
                        val vby = ny * cb
                        a.vx = vbx - (vax - a.vx)
                        a.vy = vby - (vay - a.vy)
                        o.vx = vax - (vbx - o.vx)
                        o.vy = vay - (vby - o.vy)
                        // بداية مسار الكرة المستهدفة، أو تغيّر اتجاهها عند اصطدام ثانٍ
                        rec.add(tgt.x, tgt.y, true)
                        if (hit) { rec.close(); rec.add(tgt.x, tgt.y, true) }
                        hit = true
                    }
                    2 -> {
                        val b = cA!!
                        b.postCollision(cAngle)
                        if (b === tgt && hit) {
                            rec.add(tgt.x, tgt.y, true); rec.close(); rec.add(tgt.x, tgt.y, true)
                            banks++
                        }
                    }
                    3 -> {
                        val b = cA!!
                        val dx = cPy - b.y
                        val dy = -(cPx - b.x)
                        b.postCollision(-calcAngle(dx, dy))
                        if (b === tgt && hit) {
                            rec.add(tgt.x, tgt.y, true); rec.close(); rec.add(tgt.x, tgt.y, true)
                            banks++
                        }
                    }
                }
                time -= time2
            } while (time > MIN_TIME)

            t += DT
            var any = false
            for (b in balls) {
                if (b.on) {
                    b.calcVelocity()
                    if (b.moving()) any = true
                }
            }
            if ((tgt.x < BOUND_L || tgt.x > BOUND_R || tgt.y < BOUND_T || tgt.y > BOUND_B) &&
                !insideShape(tgt.x, tgt.y)
            ) {
                // حماية: خرجت الكرة من مضلع الطاولة (حالة عددية شاذة) — يُنهى المسار عند آخر موضع سليم
                tgt.x = safeX
                tgt.y = safeY
                break
            }
            safeX = tgt.x
            safeY = tgt.y
            if (hit) rec.add(tgt.x, tgt.y, false)
            if (!any || t > maxTime) break
        }

        if (!pocketed && hit) rec.add(tgt.x, tgt.y, true)
        rec.close()
        return if (hit) Shot(rec.legs, banks, true, pocketed, tgt.x, tgt.y)
        else Shot(emptyList(), 0, false, false, cue.x, cue.y)
    }

    /**
     * المسافة التي تقطعها كرة منطلقة بسرعة v0 بلا دوران وبلا عوائق، كل DT ثانية (نفس احتكاك المحاكاة: انزلاق ثم دحرجة).
     * out[k] = المسافة بعد k×DT ثانية. تُستخدم لمعرفة قوة العصا تلقائياً من حركة البيضاء الفعلية بعد الضربة.
     */
    fun freeTravel(v0: Double, steps: Int): DoubleArray {
        val out = DoubleArray(steps + 1)
        val b = Ball(0.0, 0.0)
        b.vx = v0
        for (k in 1..steps) {
            b.x += b.vx * DT
            b.calcVelocity()
            out[k] = b.x
        }
        return out
    }

    /** زمن خطوة المحاكاة (ثانية) */
    const val STEP = DT

    // ================= محاكاة كل الكرات (الوضع التلقائي) =================

    /**
     * مسار كرة واحدة: أضلاع متصلة (x0,y0,x1,y1,...) تنتهي عند كل اصطدام، وموضع الاستقرار، والجيب (-1 = لم تدخل).
     * open: المسار مقطوع والكرة ما زالت تتحرك (فآخره ليس مكان توقفها).
     */
    class BallPath(val index: Int, val legs: List<DoubleArray>, val endX: Double, val endY: Double, val pocket: Int, val moved: Boolean, val open: Boolean = false)

    /**
     * نتيجة محاكاة الضربة لكل الكرات.
     * firstHit: رقم أول كرة تلمسها البيضاء (-1 = لم تلمس كرة). ghostX/ghostY: موضع البيضاء لحظة أول تلامس (أو أول وسادة).
     */
    class Prediction(val paths: List<BallPath>, val firstHit: Int, val ghostX: Double, val ghostY: Double, val time: Double)

    /** طول المسار (وحدات الطاولة) عبر كل أضلاعه */
    private fun pathLength(p: BallPath): Double {
        var len = 0.0
        for (leg in p.legs) {
            val n = leg.size / 2
            for (k in 1 until n) len += hypot(leg[k * 2] - leg[k * 2 - 2], leg[k * 2 + 1] - leg[k * 2 - 1])
        }
        return len
    }

    /** نقطة على المسار عند طول قوس s (أو نهايته إن كان أقصر) */
    private class Walker(val p: BallPath) {
        private var leg = 0; private var k = 1; private var acc = 0.0
        private var lastX = p.endX; private var lastY = p.endY
        init {
            val l0 = p.legs.firstOrNull()
            if (l0 != null && l0.size >= 2) { lastX = l0[0]; lastY = l0[1] }
        }
        val out = DoubleArray(2)
        /** s يجب أن يتزايد بين الاستدعاءات */
        fun at(s: Double): DoubleArray {
            while (leg < p.legs.size) {
                val L = p.legs[leg]
                val n = L.size / 2
                while (k < n) {
                    val ax = L[k * 2 - 2]; val ay = L[k * 2 - 1]; val bx = L[k * 2]; val by = L[k * 2 + 1]
                    val seg = hypot(bx - ax, by - ay)
                    if (acc + seg >= s) {
                        val t = if (seg > 0) (s - acc) / seg else 0.0
                        out[0] = ax + (bx - ax) * t; out[1] = ay + (by - ay) * t
                        return out
                    }
                    acc += seg; k++
                    lastX = bx; lastY = by
                }
                leg++; k = 1
            }
            out[0] = lastX; out[1] = lastY
            return out
        }
    }

    /**
     * طول الجزء الموثوق من مسار كل كرة: حتى أول نقطة يبتعد عندها مسار أي محاكاة بديلة (تصويب مختلف قليلاً، أي في حدود
     * دقة قراءة الشاشة) عن المسار الأساسي بأكثر من thr. ما بعدها يتغيّر بفرق لا تراه العين، فلا يُعتمد عليه.
     * Double.POSITIVE_INFINITY = المسار كله موثوق.
     */
    fun trustLengths(base: Prediction, variants: List<Prediction>, thr: Double): DoubleArray {
        val n = base.paths.size
        val out = DoubleArray(n) { Double.POSITIVE_INFINITY }
        for (i in 0 until n) {
            val bp = base.paths[i]
            if (!bp.moved) continue
            val len = pathLength(bp)
            for (v in variants) {
                val vp = v.paths.getOrNull(i) ?: continue
                if (!vp.moved) { out[i] = 0.0; break }
                if ((bp.pocket >= 0) != (vp.pocket >= 0) || (bp.pocket >= 0 && bp.pocket != vp.pocket)) {
                    // جيب في أحدهما فقط: على الأقل نهاية المسار غير مضمونة
                    out[i] = min(out[i], max(0.0, len - 1e-6))
                }
                val wb = Walker(bp); val wv = Walker(vp)
                val vlen = pathLength(vp)
                var s = 0.0
                val end = max(len, vlen)
                while (s <= end) {
                    val a = wb.at(min(s, len)); val ax = a[0]; val ay = a[1]
                    val b = wv.at(min(s, vlen))
                    if (hypot(ax - b[0], ay - b[1]) > thr) { out[i] = min(out[i], min(s, len)); break }
                    s += 0.5
                }
            }
        }
        return out
    }

    /**
     * يحاكي الضربة لكل الكرات معاً بنفس فيزياء اللعبة: كل التصادمات بين الكرات، الوسائد وفكوك الجيوب، الاحتكاك، الدوران، الجيوب.
     * xs/ys: مواضع الكرات بوحدات الطاولة، cue: رقم البيضاء، (ux,uy): اتجاه الضربة، v0: سرعة الانطلاق.
     * spinTop: دوران أمامي (+) أو خلفي (-)، وspinSide: دوران جانبي يمين (+) أو يسار (-)، كلاهما نسبة من دوران الدحرجة
     * الطبيعي (السرعة ÷ نصف القطر). القيمة = موضع حلقة الدوران (-1..1) × spinStrength(درجة دوران العصا).
     */
    fun simulateAll(
        xs: DoubleArray, ys: DoubleArray, cue: Int,
        ux: Double, uy: Double, v0: Double,
        spinTop: Double = 0.0, spinSide: Double = 0.0,
        maxTime: Double = 25.0,
        onStep: ((Double, DoubleArray, DoubleArray) -> Unit)? = null
    ): Prediction {
        val n = xs.size
        val ul = sqrt(ux * ux + uy * uy)
        if (n == 0 || cue !in 0 until n || ul < 1e-9 || !(v0 > 0.0)) return Prediction(emptyList(), -1, 0.0, 0.0, 0.0)
        val dx0 = ux / ul
        val dy0 = uy / ul
        val balls = Array(n) { Ball(clampX(xs[it]), clampY(ys[it])) }
        // فصل الكرات المتداخلة قليلاً (خطأ قراءة بكسل) حتى تكون الكرات متلامسة على الأكثر
        repeat(4) {
            for (i in 0 until n) for (j in i + 1 until n) {
                val a = balls[i]; val b = balls[j]
                val ddx = b.x - a.x; val ddy = b.y - a.y
                val d = sqrt(ddx * ddx + ddy * ddy)
                val need = 2.0 * BALL_R + 1e-4
                if (d < need) {
                    val nx = if (d > 1e-9) ddx / d else 1.0
                    val ny = if (d > 1e-9) ddy / d else 0.0
                    // البيضاء لا تتحرك (موضعها أدق قراءة)؛ وإلا تتحرك الكرتان بالتساوي
                    val gap = need - d
                    when (cue) {
                        i -> { b.x = clampX(b.x + nx * gap); b.y = clampY(b.y + ny * gap) }
                        j -> { a.x = clampX(a.x - nx * gap); a.y = clampY(a.y - ny * gap) }
                        else -> {
                            a.x = clampX(a.x - nx * gap / 2); a.y = clampY(a.y - ny * gap / 2)
                            b.x = clampX(b.x + nx * gap / 2); b.y = clampY(b.y + ny * gap / 2)
                        }
                    }
                    // المزاحة ملاصقة لوسادة فلم تتحرك: تبتعد الأخرى (وإلا بقيتا متداخلتين، فتعبر إحداهما الأخرى بلا اصطدام)
                    val ex = b.x - a.x; val ey = b.y - a.y
                    val left = need - sqrt(ex * ex + ey * ey)
                    if (left > 1e-9) {
                        if (cue != j) { a.x = clampX(a.x - nx * left); a.y = clampY(a.y - ny * left) }
                        if (cue != i) { b.x = clampX(b.x + nx * left); b.y = clampY(b.y + ny * left) }
                    }
                }
            }
        }
        val c = balls[cue]
        c.vx = v0 * dx0
        c.vy = v0 * dy0
        // الدوران الأمامي/الخلفي حول محور أفقي، والجانبي حول المحور الرأسي (y للأسفل، فاليمين سالب)
        val roll = v0 / BALL_R
        c.sx = dy0 * roll * spinTop
        c.sy = -dx0 * roll * spinTop
        c.sz = -roll * spinSide

        val recs = Array(n) { Recorder() }
        val started = BooleanArray(n)
        started[cue] = true
        recs[cue].add(c.x, c.y, true)
        var firstHit = -1
        var ghostX = Double.NaN
        var ghostY = Double.NaN
        val safeX = DoubleArray(n) { balls[it].x }
        val safeY = DoubleArray(n) { balls[it].y }

        fun mark(b: Ball, i: Int) {
            if (!started[i]) { started[i] = true; recs[i].add(b.x, b.y, true); return }
            recs[i].add(b.x, b.y, true); recs[i].close(); recs[i].add(b.x, b.y, true)
        }

        var t = 0.0
        main@ while (true) {
            var time = DT
            do {
                var time2 = time
                var kind = 0
                var ia = -1
                var ib = -1
                var cAngle = 0.0
                var cPx = 0.0
                var cPy = 0.0
                for (i in 0 until n) {
                    val b = balls[i]
                    if (!b.on) continue
                    if (b.state == 1) {
                        for (j in i + 1 until n) {
                            val o = balls[j]
                            if (o.state == 1 && o.on && (b.moving() || o.moving())) {
                                val r = b.ballColl(time2, o)
                                if (!r.isNaN()) { time2 = r; kind = 1; ia = i; ib = j }
                            }
                        }
                    }
                    if (b.moving() && b.willCollideTable(time2)) {
                        if (b.state == 1) {
                            for (p in 0 until 6) {
                                val px = POCKETS[p * 2] - b.x
                                val py = POCKETS[p * 2 + 1] - b.y
                                val d2 = px * px + py * py
                                if (d2 < POCKET_R2) {
                                    val ut = time2 * 120.0
                                    b.vx += px * ut
                                    b.vy += py * ut
                                    if (d2 < R2) { b.state = 2; b.pocket = p }
                                }
                            }
                        }
                        for (k in 0 until SHAPE_N) {
                            val k2 = (k + 1) % SHAPE_N
                            val ax = SHAPE[k * 2]
                            val ay = SHAPE[k * 2 + 1]
                            val bx = SHAPE[k2 * 2]
                            val by = SHAPE[k2 * 2 + 1]
                            var r = b.lineColl(time2, ax, ay, bx, by)
                            if (!r.isNaN()) {
                                time2 = r; kind = 2; ia = i
                                cAngle = -calcAngle(bx - ax, by - ay)
                            } else {
                                r = b.pointColl(time2, ax, ay)
                                if (!r.isNaN()) { time2 = r; kind = 3; ia = i; cPx = ax; cPy = ay }
                            }
                        }
                    }
                    if (b.state == 2) {
                        b.state = 3
                        b.on = false
                        b.vx = 0.0; b.vy = 0.0
                        b.sx = 0.0; b.sy = 0.0; b.sz = 0.0
                        if (b.pocket >= 0) {
                            recs[i].add(b.x, b.y, true)
                            recs[i].add(POCKETS[b.pocket * 2], POCKETS[b.pocket * 2 + 1], true)
                        }
                    }
                }
                for (b in balls) {
                    if (b.on && (b.vx != 0.0 || b.vy != 0.0)) {
                        b.x += b.vx * time2
                        b.y += b.vy * time2
                    }
                }
                when (kind) {
                    1 -> {
                        val a = balls[ia]
                        val o = balls[ib]
                        if (firstHit < 0 && (ia == cue || ib == cue)) {
                            firstHit = if (ia == cue) ib else ia
                            if (ghostX.isNaN()) { ghostX = c.x; ghostY = c.y }
                        }
                        val rx = a.x - o.x
                        val ry = a.y - o.y
                        val inv = 1.0 / sqrt(rx * rx + ry * ry)
                        val nx = rx * inv
                        val ny = ry * inv
                        val ca = a.vx * nx + a.vy * ny
                        val cb = o.vx * nx + o.vy * ny
                        val vax = nx * ca
                        val vay = ny * ca
                        val vbx = nx * cb
                        val vby = ny * cb
                        a.vx = vbx - (vax - a.vx)
                        a.vy = vby - (vay - a.vy)
                        o.vx = vax - (vbx - o.vx)
                        o.vy = vay - (vby - o.vy)
                        mark(a, ia); mark(o, ib)
                    }
                    2 -> {
                        val b = balls[ia]
                        if (ia == cue && ghostX.isNaN()) { ghostX = b.x; ghostY = b.y }
                        b.postCollision(cAngle)
                        mark(b, ia)
                    }
                    3 -> {
                        val b = balls[ia]
                        if (ia == cue && ghostX.isNaN()) { ghostX = b.x; ghostY = b.y }
                        val ddx = cPy - b.y
                        val ddy = -(cPx - b.x)
                        b.postCollision(-calcAngle(ddx, ddy))
                        mark(b, ia)
                    }
                }
                time -= time2
            } while (time > MIN_TIME)

            t += DT
            var any = false
            for (i in 0 until n) {
                val b = balls[i]
                if (!b.on) continue
                b.calcVelocity()
                if ((b.x < BOUND_L || b.x > BOUND_R || b.y < BOUND_T || b.y > BOUND_B) && !insideShape(b.x, b.y)) {
                    // حماية من حالة عددية شاذة: تتوقف الكرة عند آخر موضع سليم
                    b.x = safeX[i]; b.y = safeY[i]
                    b.vx = 0.0; b.vy = 0.0; b.sx = 0.0; b.sy = 0.0; b.sz = 0.0
                    continue
                }
                safeX[i] = b.x; safeY[i] = b.y
                if (b.moving()) {
                    any = true
                    if (started[i]) recs[i].add(b.x, b.y, false)
                }
            }
            if (onStep != null) onStep(t, DoubleArray(n) { balls[it].x }, DoubleArray(n) { balls[it].y })
            if (!any || t > maxTime) break
        }
        val paths = ArrayList<BallPath>(n)
        for (i in 0 until n) {
            val b = balls[i]
            if (started[i] && b.on) recs[i].add(b.x, b.y, true)
            recs[i].close()
            paths.add(BallPath(i, recs[i].legs, b.x, b.y, if (b.on) -1 else b.pocket, started[i], b.on && b.moving()))
        }
        return Prediction(paths, firstHit, ghostX, ghostY, t)
    }
}

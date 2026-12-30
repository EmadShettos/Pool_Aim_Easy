package com.example.poolaim

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * ضربة البداية (الكسرة): كرات ملتصقة في مثلث، أو معيّن لعبة 9 كرات.
 *
 * الفيزياء نفسها صحيحة: خمس كسرات مسجّلة أُعيد حسابها حتى توقف الكرات وطابقت الفيديو. الخطأ كان في المدخلات: الكرات متباعدة
 * 0.013–0.039 وحدة فقط، فخطأ قراءة 0.05 وحدة يقلب ترتيب التصادمات كله. لذلك:
 * 1) شكل المثلث معروف (SHAPE)، ولا نقرأ من الشاشة إلا إزاحته كله (يتغير من لعبة لأخرى ± 0.035 وحدة) من أقراص الأرقام البيضاء.
 * 2) تبقى فروق لا تراها الشاشة (نحو 0.003 وحدة لكل كرة)، وهي تغيّر آخر المسارات. فنحسب الكسرة مرات كثيرة بفروق بهذا القدر،
 *    ونعرض من مسار كل كرة الجزء الذي تتفق عليه معظم المرات فقط. ما بعده لا يُعرف، فلا يُرسم.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android.
 */
object BreakShot {
    /** مواضع خانات المثلث نسبةً إلى رأسه (وحدات الطاولة)، صفاً صفاً من الرأس. مقيسة من 10 ألعاب، ومؤكدة بمسارات 5 كسرات */
    private val SHAPE = doubleArrayOf(
        -0.0025, -0.0043, 6.5959, -3.8209, 6.6117, 3.8216,
        13.2031, -7.6378, 13.2042, -0.0015, 13.2264, 7.6373,
        19.8171, -11.4570, 19.7987, -3.8191, 19.8209, 3.8185,
        19.8366, 11.4576, 26.4271, -15.2784, 26.4099, -7.6344,
        26.4103, -0.0018, 26.4327, 7.6388, 26.4479, 15.2814
    )
    private const val ROW = 6.606
    private const val COL = 7.639
    private const val HEAD_X = 63.4
    /** إزاحة المثلث المعتادة حين تُغطى الأقراص */
    val NOMINAL = doubleArrayOf(63.38, 0.025)

    // معيّن 9 كرات: نفس خانات المثلث عدا الأطراف
    private val DIAMOND = intArrayOf(0, 1, 2, 3, 4, 5, 7, 8, 12)

    /**
     * slot[i]: خانة الكرة i في المثلث، أو -1 لما هو خارجه (البيضاء). exact: شكل مقيس (15 كرة)، وإلا فالخانات تقريبية.
     * hidden: خانات لم تُقرأ كراتها (تحت خط أو دائرة). لا تُعتمد قبل أن يُرى قرص الرقم فيها (confirm).
     */
    class Rack(val slot: IntArray, val exact: Boolean, val hidden: IntArray) {
        val full: Boolean get() = hidden.isEmpty()
    }

    private fun slotRow(s: Int): Int = if (s >= 10) 4 else if (s >= 6) 3 else if (s >= 3) 2 else if (s >= 1) 1 else 0
    private fun slotCol(s: Int): Int { val r = slotRow(s); return s - r * (r + 1) / 2 }

    /**
     * هل الكرات الآن في وضع البداية؟ كل الكرات في خاناتها، ولا شيء خارجها سوى البيضاء (أو لا شيء إن لم تُقرأ البيضاء).
     * loose: يُقبل نقص حتى 3 كرات من 15 (hidden)، وما يزيد خارج المثلث.
     */
    fun find(xs: DoubleArray, ys: DoubleArray, loose: Boolean = false): Rack? {
        val n = xs.size
        if (n < 9 || n > 17) return null
        val big = fill(xs, ys, HEAD_X, 0.0)
        if (big != null) {
            val have = Integer.bitCount(big.second); val out = big.first.count { it < 0 }
            if (have == 15 && out <= 1) return Rack(big.first, true, IntArray(0))
            if (loose && have >= 12) return Rack(big.first, true, (0 until 15).filter { (big.second shr it) and 1 == 0 }.toIntArray())
        }
        // 10 كرات (مثلث أصغر) و9 كرات (معيّن): نفس الشبكة، ورأسها الكرة الأولى المقروءة
        if (n > 11) return null
        for (h in 0 until n) {
            if (abs(xs[h] - HEAD_X) > 2.0 || abs(ys[h]) > 2.0) continue
            val r = fill(xs, ys, xs[h], ys[h]) ?: continue
            if (r.first.count { it < 0 } <= 1 && (r.second == 0x3FF || r.second == DIAMOND.sumOf { 1 shl it })) return Rack(r.first, false, IntArray(0))
        }
        return null
    }

    /** كل كرة في خانتها، والخانات الممتلئة. null = كرتان في خانة */
    private fun fill(xs: DoubleArray, ys: DoubleArray, hx: Double, hy: Double): Pair<IntArray, Int>? {
        val slot = IntArray(xs.size) { -1 }; var mask = 0
        for (i in xs.indices) {
            val r = ((xs[i] - hx) / ROW).roundToInt(); val c = ((ys[i] - hy) / COL + r / 2.0).roundToInt()
            if (r !in 0..4 || c !in 0..r || hypot(xs[i] - hx - r * ROW, ys[i] - hy - (c - r / 2.0) * COL) > 2.4) continue
            val s = r * (r + 1) / 2 + c
            if ((mask shr s) and 1 == 1) return null
            mask = mask or (1 shl s); slot[i] = s
        }
        return slot to mask
    }

    /** الخانات التي لم تُقرأ كراتها فيها كرات فعلاً: قرص الرقم ظاهر في مكانه */
    fun confirm(f: RgbFrame, g: TableGeom, rack: Rack): Boolean =
        rack.hidden.all { disc(f, g.pxX(HEAD_X + slotX(it, true)), g.pxY(slotY(it, true)), g.scale / 4.594) != null }

    // صورة اللعبة أقصر رأسياً بهذا القدر من مقياسها الأفقي، ومركزها أبعد بهذا (من مواضع البيضاء على حدود اللعب: ‎-63.5، ± 59.70)
    private const val Y_FIX = 1.0007
    private const val X_FIX = -0.02
    /** قرص الرقم مرسوم أعلى من مركز الكرة في خطوط اللعبة بهذا القدر (من اتجاه الضربة الحقيقي في الكسرات المستقيمة) */
    private const val DISC_Y = 0.025

    fun trueX(x: Double) = x + X_FIX
    fun trueY(y: Double) = y * Y_FIX

    /** الاتجاه الصحيح من الاتجاه المقروء على الشاشة (راديان) */
    fun trueAngle(a: Double) = atan2(sin(a) * Y_FIX, cos(a))

    /** البيضاء في وضع البداية تكون غالباً على خط البداية أو على حد اللعب: هناك موضعها معروف تماماً */
    fun cueX(x: Double): Double { val t = trueX(x); for (k in CUE_X) if (abs(t - k) < 0.2) return k; return t }
    fun cueY(y: Double): Double { val t = trueY(y); for (k in CUE_Y) if (abs(t - k) < 0.2) return k; return t }
    private val CUE_X = doubleArrayOf(-63.5, -(PoolPhysics.TABLE_W / 2 - PoolPhysics.BALL_R))
    private val CUE_Y = doubleArrayOf(0.0, PoolPhysics.TABLE_H / 2 - PoolPhysics.BALL_R, -(PoolPhysics.TABLE_H / 2 - PoolPhysics.BALL_R))

    // ---------- إزاحة المثلث من أقراص الأرقام ----------

    private const val RAYS = 60
    private val COS = DoubleArray(RAYS) { cos(2 * Math.PI * it / RAYS) }
    private val SIN = DoubleArray(RAYS) { sin(2 * Math.PI * it / RAYS) }

    /**
     * مركز قرص الرقم الأبيض وسط الكرة، بدقة نحو 0.05 بكسل (حافة الكرة نفسها تغطيها جاراتها وظلها). النتيجة بالبكسل أو null إن غُطي.
     * u: مقياس الشاشة نسبةً إلى ارتفاع 864.
     */
    fun disc(f: RgbFrame, x0: Double, y0: Double, u: Double): DoubleArray? {
        val ra = 5.6 * u; val step = 0.1 * u; val m = 69
        if (x0 < 20 * u || y0 < 20 * u || x0 > f.w - 20 * u || y0 > f.h - 20 * u) return null
        fun lum(px: Double, py: Double): Double {
            val ix = px.toInt(); val iy = py.toInt(); val fx = px - ix; val fy = py - iy
            fun v(a: Int, b: Int): Double { val c = f.px[b * f.w + a]; return 0.299 * ((c shr 16) and 255) + 0.587 * ((c shr 8) and 255) + 0.114 * (c and 255) }
            return (v(ix, iy) * (1 - fx) + v(ix + 1, iy) * fx) * (1 - fy) + (v(ix, iy + 1) * (1 - fx) + v(ix + 1, iy + 1) * fx) * fy
        }
        var x = x0; var y = y0; var rad = 0.0; var err = 0.0; var used = 0
        val row = DoubleArray(m); val sum = DoubleArray(m + 1); val ex = DoubleArray(RAYS); val ey = DoubleArray(RAYS); val on = BooleanArray(RAYS)
        for (iter in 0 until 4) {
            var n = 0
            for (a in 0 until RAYS) {
                for (k in 0 until m) { row[k] = lum(x + (ra + k * step) * COS[a], y + (ra + k * step) * SIN[a]); sum[k + 1] = sum[k] + row[k] }
                fun drop(k: Int): Double = (sum[k] - sum[k - 9]) - (sum[k + 10] - sum[k + 1])
                // أقوى هبوط من الأبيض إلى لون الكرة، بمتوسط 0.9 بكسل على كل جانب
                var bi = -1; var bv = 0.0
                for (k in 9 until m - 9) { val s = drop(k); if (s > bv) { bv = s; bi = k } }
                if (bi < 11 || bi > m - 12 || bv < 9 * 18.0) continue
                // قمة الهبوط بين العينات
                val l = drop(bi - 1); val r = drop(bi + 1); val den = l - 2 * bv + r
                val rr = ra + (bi + (if (den < -1e-9) (0.5 * (l - r) / den).coerceIn(-1.0, 1.0) else 0.0)) * step
                ex[n] = x + rr * COS[a]; ey[n] = y + rr * SIN[a]; on[n] = true; n++
            }
            if (n < 24) return null
            // دائرة بالمربعات الصغرى، مع حذف ما يخالفها (رقم، لمعة، خط مرسوم)
            var cx = x; var cy = y; var cr = 0.0
            for (round in 0 until 5) {
                var sx = 0.0; var sy = 0.0; var c = 0
                for (i in 0 until n) if (on[i]) { sx += ex[i]; sy += ey[i]; c++ }
                if (c < 20) return null
                sx /= c; sy /= c
                var suu = 0.0; var svv = 0.0; var suv = 0.0; var suz = 0.0; var svz = 0.0; var sz = 0.0
                for (i in 0 until n) if (on[i]) { val a = ex[i] - sx; val b = ey[i] - sy; val z = a * a + b * b; suu += a * a; svv += b * b; suv += a * b; suz += a * z; svz += b * z; sz += z }
                val det = suu * svv - suv * suv
                if (det < 1e-9) return null
                val a = (suz * svv - svz * suv) / det / 2; val b = (suu * svz - suv * suz) / det / 2
                cx = sx + a; cy = sy + b; cr = sqrt(sz / c + a * a + b * b)
                val e = DoubleArray(n) { abs(hypot(ex[it] - cx, ey[it] - cy) - cr) }
                val so = e.copyOf(); so.sort(); val lim = max(0.22 * u, 2 * so[n / 2])
                err = 0.0; used = 0
                for (i in 0 until n) { on[i] = e[i] < lim; if (on[i]) { err += e[i]; used++ } }
                err /= max(1, used)
            }
            x = cx; y = cy; rad = cr
            if (hypot(x - x0, y - y0) > 5 * u) return null
        }
        if (used < 34 || err > 0.12 * u || abs(rad / u - 9.6) > 0.3) return null
        return doubleArrayOf(x, y)
    }

    /** إزاحة المثلث كله (وحدات الطاولة الصحيحة): وسيط ما تقوله الأقراص الظاهرة، أو null إن غُطي أكثرها */
    fun shift(f: RgbFrame, g: TableGeom, rack: Rack): DoubleArray? {
        val dx = ArrayList<Double>(15); val dy = ArrayList<Double>(15)
        for (s in rack.slot) {
            if (s < 0) continue
            val d = disc(f, g.pxX(HEAD_X + slotX(s, rack.exact)), g.pxY(slotY(s, rack.exact)), g.scale / 4.594) ?: continue
            dx.add(trueX(g.tX(d[0])) - slotX(s, rack.exact)); dy.add(trueY(g.tY(d[1])) + DISC_Y - slotY(s, rack.exact))
        }
        if (dx.size < 5) return null
        dx.sort(); dy.sort()
        val n = dx.size
        val a = (dx[(n - 1) / 2] + dx[n / 2]) / 2; val b = (dy[(n - 1) / 2] + dy[n / 2]) / 2
        // معظم الأقراص على الشكل نفسه، وإلا فالقراءة لا تُعتمد
        if (dx.count { abs(it - a) < 0.05 } < n * 0.6 || dy.count { abs(it - b) < 0.05 } < n * 0.6) return null
        return doubleArrayOf(a, b)
    }

    private fun slotX(s: Int, exact: Boolean) = if (exact) SHAPE[2 * s] else slotRow(s) * ROW
    private fun slotY(s: Int, exact: Boolean) = if (exact) SHAPE[2 * s + 1] else (slotCol(s) - slotRow(s) / 2.0) * COL

    // ---------- المسارات المضمونة ----------

    private const val GRID = 2.0
    private const val TOL = 3.0
    private const val AGREE = 0.7
    private const val SAMPLES = 48
    /** بعد الاصطدام: ما يمكن الوثوق به ينتهي قبل ذلك */
    private const val WATCH = 2.0

    /**
     * كسرة واحدة بمدخلات معيّنة. تُحسب على دفعات قصيرة (run) كي لا يتوقف باقي العمل، وتتحسن النتيجة مع كل دفعة.
     * (cx، cy): البيضاء، (sx، sy): إزاحة المثلث، كلها بوحدات الطاولة الصحيحة. ang: الاتجاه الصحيح (راديان). loose: قوة غير مؤكدة (سحب ناقص).
     * seen: إزاحة المثلث مقروءة، وإلا فالمعتادة (NOMINAL) بشك أكبر.
     */
    class Cast(
        private val rack: Rack, private val cue: Int, private val cx: Double, private val cy: Double, private val sx: Double, private val sy: Double,
        private val ang: Double, private val v0: Double, private val spinTop: Double, private val spinSide: Double, private val loose: Boolean, private val seen: Boolean = true
    ) {
        private val n = rack.slot.size
        /** ما يُحاكى: البيضاء وكرات المثلث كلها، ومعها المخفية. who[k]: رقم الكرة عند صاحب الطلب، أو -1 */
        private val who = (listOf(cue) + rack.slot.indices.filter { it != cue && rack.slot[it] >= 0 } + rack.hidden.map { -1 }).toIntArray()
        private val at = IntArray(who.size) { if (it == 0) -1 else if (who[it] >= 0) rack.slot[who[it]] else rack.hidden[it - (who.size - rack.hidden.size)] }
        private val rnd = java.util.Random(7)
        private val preds = ArrayList<PoolPhysics.Prediction>(SAMPLES)
        /** لكل عينة ولكل كرة: نقاط على المسار كل وحدتين (x,y,...) */
        private val lines = ArrayList<Array<DoubleArray>>(SAMPLES)
        val size: Int get() = preds.size
        val done: Boolean get() = preds.size >= SAMPLES

        private fun sample(first: Boolean) {
            fun z(s: Double) = if (first) 0.0 else rnd.nextGaussian() * s
            // ما لا تراه الشاشة: مكان كل كرة، وإزاحة المثلث، والاتجاه، والقوة، والدوران
            val jit = if (rack.exact) 0.003 else 0.010
            val off = if (seen) 0.008 else 0.03; val dx = z(off); val dy = z(off); val a = ang + z(0.007) * Math.PI / 180; val v = v0 * (1 + z(if (loose) 0.006 else 0.0015))
            val top = spinTop * (1 + z(0.015)); val side = spinSide * (1 + z(0.015))
            val xs = DoubleArray(who.size); val ys = DoubleArray(who.size)
            for (k in who.indices) {
                val s = at[k]
                if (s < 0) { xs[k] = cx; ys[k] = cy } else { xs[k] = sx + dx + slotX(s, rack.exact) + z(jit); ys[k] = sy + dy + slotY(s, rack.exact) + z(jit) }
            }
            val reach = hypot(sx - cx, sy - cy) / max(60.0, v * 0.85)
            val p = PoolPhysics.simulateAll(xs, ys, 0, cos(a), sin(a), v, top, side, maxTime = reach + WATCH)
            preds.add(p); lines.add(Array(who.size) { even(p.paths[it]) })
        }

        /** يضيف عينات حتى least على الأقل، ثم ما يتسع له الوقت. true = تغيّر عدد العينات */
        fun run(least: Int, budgetNs: Long): Boolean {
            if (done) return false
            val t0 = System.nanoTime()
            do sample(preds.isEmpty()) while (!done && (preds.size < least || System.nanoTime() - t0 < budgetNs))
            return true
        }

        /** لكل كرة: المسار الذي توافقه معظم العينات أطول مسافة، مقصوصاً عند آخر ما اتفقت عليه */
        fun result(): PoolPhysics.Prediction {
            val m = preds.size; val need = ((m - 1) * AGREE).roundToInt().coerceAtLeast(1)
            val out = arrayOfNulls<PoolPhysics.BallPath>(n); val ag = IntArray(m)
            for (k in who.indices) {
                val i = who[k]; if (i < 0) continue
                var bl = 0; var bs = -1
                for (s in 0 until min(m, 24)) {
                    val a = lines[s][k]; if (a.size / 2 <= max(2, bl)) continue
                    for (o in 0 until m) ag[o] = if (o == s) -1 else common(a, lines[o][k])
                    ag.sort()
                    val l = ag[m - need]
                    if (l > bl) { bl = l; bs = s }
                }
                if (bs < 0 || bl < 3) continue
                val p = preds[bs].paths[k]
                out[i] = if (bl >= lines[bs][k].size / 2) PoolPhysics.BallPath(i, p.legs, p.endX, p.endY, p.pocket, true, p.open) else cut(i, p, (bl - 1) * GRID)
            }
            val b = preds[0]
            return PoolPhysics.Prediction(List(n) { out[it] ?: PoolPhysics.BallPath(it, emptyList(), Double.NaN, Double.NaN, -1, false) }, if (b.firstHit >= 0) who[b.firstHit] else -1, b.ghostX, b.ghostY, b.time)
        }
    }

    /** عدد النقاط الأولى المشتركة بين مسارين */
    private fun common(a: DoubleArray, b: DoubleArray): Int {
        val n = min(a.size, b.size) / 2; var i = 0
        while (i < n) { val dx = a[2 * i] - b[2 * i]; val dy = a[2 * i + 1] - b[2 * i + 1]; if (dx * dx + dy * dy > TOL * TOL) break; i++ }
        return i
    }

    /** نقاط على المسار كل GRID وحدة، من بدايته */
    private fun even(p: PoolPhysics.BallPath): DoubleArray {
        if (!p.moved || p.legs.isEmpty()) return DoubleArray(0)
        val out = ArrayList<Double>(128); var acc = 0.0
        out.add(p.legs[0][0]); out.add(p.legs[0][1])
        for (leg in p.legs) for (k in 1 until leg.size / 2) {
            val ax = leg[2 * k - 2]; val ay = leg[2 * k - 1]; val dx = leg[2 * k] - ax; val dy = leg[2 * k + 1] - ay
            val d = hypot(dx, dy); if (d < 1e-12) continue
            var s = GRID - acc
            while (s <= d) { out.add(ax + dx * s / d); out.add(ay + dy * s / d); s += GRID }
            acc = d - (s - GRID)
        }
        return out.toDoubleArray()
    }

    /** المسار حتى طول len فقط. نهايته مفتوحة: الكرة تكمل، ولا نعرف إلى أين */
    private fun cut(index: Int, p: PoolPhysics.BallPath, len: Double): PoolPhysics.BallPath {
        val legs = ArrayList<DoubleArray>(); var left = len; var ex = p.endX; var ey = p.endY
        for (leg in p.legs) {
            val pts = ArrayList<Double>(leg.size); pts.add(leg[0]); pts.add(leg[1])
            for (k in 1 until leg.size / 2) {
                val ax = leg[2 * k - 2]; val ay = leg[2 * k - 1]; val bx = leg[2 * k]; val by = leg[2 * k + 1]; val d = hypot(bx - ax, by - ay)
                if (d >= left) { val t = if (d > 0) left / d else 0.0; ex = ax + (bx - ax) * t; ey = ay + (by - ay) * t; pts.add(ex); pts.add(ey); legs.add(pts.toDoubleArray()); return PoolPhysics.BallPath(index, legs, ex, ey, -1, true, true) }
                left -= d; pts.add(bx); pts.add(by)
            }
            legs.add(pts.toDoubleArray())
        }
        return PoolPhysics.BallPath(index, legs, ex, ey, p.pocket, true, p.open)
    }
}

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
 *    ونعرض من مسار كل كرة الجزء الذي تتفق عليه معظم المرات خطاً متصلاً، وما تتفق عليه أكثرها خطاً متقطعاً. ما بعده لا يُعرف، فلا يُرسم.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android.
 */
object BreakShot {
    /** مواضع خانات المثلث نسبةً إلى رأسه (وحدات الطاولة)، صفاً صفاً من الرأس. مقيسة من 10 ألعاب، ومصححة بمسارات 6 كسرات */
    private val SHAPE = doubleArrayOf(
        -0.0004, -0.0054, 6.5957, -3.8194, 6.6125, 3.8183,
        13.2028, -7.6319, 13.2041, -0.0040, 13.2294, 7.6322,
        19.8163, -11.4509, 19.7985, -3.8166, 19.8207, 3.8172,
        19.8365, 11.4500, 26.4280, -15.2686, 26.4081, -7.6293,
        26.4099, -0.0023, 26.4309, 7.6362, 26.4472, 15.2744
    )
    private const val ROW = 6.606
    private const val COL = 7.639
    /** معيّن 9 كرات أوسع قليلاً */
    private const val COL9 = 7.88
    private const val HEAD_X = 63.4
    /** إزاحة المثلث المعتادة حين تُغطى الأقراص */
    val NOMINAL = doubleArrayOf(63.38, 0.025)

    // معيّن 9 كرات: خانات المثلث عدا الأطراف. الواحدة في الرأس (0) والتاسعة في الوسط (4) دائماً، وكلتاهما صفراء
    private val DIAMOND = intArrayOf(0, 1, 2, 3, 4, 5, 7, 8, 12)

    /**
     * slot[i]: خانة الكرة i في المثلث، أو -1 لما هو خارجه (البيضاء). exact: شكل ثابت (15 كرة)، وإلا فمواضع الكرات تتغير قليلاً من لعبة
     * لأخرى وتُقرأ واحدة واحدة. hidden: خانات لم تُقرأ كراتها (تحت خط أو دائرة). لا تُعتمد قبل أن يُرى قرص الرقم فيها (confirm).
     * (hx، hy): رأس المثلث تقريباً.
     */
    class Rack(val slot: IntArray, val exact: Boolean, val hidden: IntArray, val hx: Double = HEAD_X, val hy: Double = 0.0) {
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
        if (n < (if (loose) 7 else 9) || n > 17) return null
        val big = fill(xs, ys, HEAD_X, 0.0, COL, 2.4)
        if (big != null) {
            val have = Integer.bitCount(big.second); val out = big.first.count { it < 0 }
            if (have == 15 && out <= 1) return Rack(big.first, true, IntArray(0))
            if (loose && have >= 9) return Rack(big.first, true, (0 until 15).filter { (big.second shr it) and 1 == 0 }.toIntArray())
        }
        // معيّن 9 كرات ومثلث 10 كرات: رأسهما يتغير مكانه من لعبة لأخرى (قيس من 58 إلى 66)، فنجرّب كل كرة في كل خانة
        if (n > (if (loose) 13 else 11)) return null
        val dia = DIAMOND.sumOf { 1 shl it }; var best: Rack? = null
        for (i in 0 until n) for (s in 0 until 10 + 3) {
            if (s >= 10 && s != 12) continue
            val hx = xs[i] - slotRow(s) * ROW; val hy = ys[i] - (slotCol(s) - slotRow(s) / 2.0) * COL9
            if (hx !in 45.0..92.0 || abs(hy) > 2.0) continue
            val r = fill(xs, ys, hx, hy, COL9, 2.0) ?: continue
            for (want in intArrayOf(dia, 0x3FF)) {
                val have = r.second and want; val miss = (want and have.inv())
                // loose: كرتان زائدتان على الأكثر (يد اللعبة قرب البيضاء تُقرأ كرة)
                if (r.second != have || r.first.count { it < 0 } > 1 + Integer.bitCount(miss) + (if (loose) 2 else 0)) continue
                if (Integer.bitCount(miss) > (if (loose) 3 else 0) || best != null && best.hidden.size <= Integer.bitCount(miss)) continue
                best = Rack(r.first, false, (0 until 15).filter { (miss shr it) and 1 == 1 }.toIntArray(), hx, hy)
            }
        }
        return best
    }

    /** كل كرة في خانتها، والخانات الممتلئة. null = كرتان في خانة */
    private fun fill(xs: DoubleArray, ys: DoubleArray, hx: Double, hy: Double, col: Double, lim: Double): Pair<IntArray, Int>? {
        val slot = IntArray(xs.size) { -1 }; var mask = 0
        for (i in xs.indices) {
            val r = ((xs[i] - hx) / ROW).roundToInt(); val c = ((ys[i] - hy) / col + r / 2.0).roundToInt()
            if (r !in 0..4 || c !in 0..r || hypot(xs[i] - hx - r * ROW, ys[i] - hy - (c - r / 2.0) * col) > lim) continue
            val s = r * (r + 1) / 2 + c
            if ((mask shr s) and 1 == 1) return null
            mask = mask or (1 shl s); slot[i] = s
        }
        return slot to mask
    }

    /** الخانات التي لم تُقرأ كراتها فيها كرات فعلاً: قرص الرقم ظاهر في مكانه */
    fun confirm(f: RgbFrame, g: TableGeom, rack: Rack): Boolean = rack.hidden.all {
        val x = g.pxX(rack.hx + slotX(it, rack.exact)); val y = g.pxY(rack.hy + slotY(it, rack.exact)); val u = g.scale / 4.594
        // spot يكفيه نصف حافة القرص: خط اللعبة يمر فوق كرات الوسط في الضربة المستقيمة
        (if (rack.exact) disc(f, x, y, u) else null) != null || spot(f, x, y, u) != null
    }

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
        var x = x0; var y = y0; var rad = 0.0; var err = 0.0; var used = 0
        val row = DoubleArray(m); val sum = DoubleArray(m + 1); val ex = DoubleArray(RAYS); val ey = DoubleArray(RAYS); val on = BooleanArray(RAYS)
        for (iter in 0 until 4) {
            var n = 0
            for (a in 0 until RAYS) {
                for (k in 0 until m) { row[k] = lum(f, x + (ra + k * step) * COS[a], y + (ra + k * step) * SIN[a]); sum[k + 1] = sum[k] + row[k] }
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

    /**
     * مثل disc، لكن نصف القطر معروف (9.6): يكفي أن يظهر نحو نصف الحافة. للكرات التي يمر فوقها خط اللعبة، وللصفراء (فرقها عن الأبيض أقل).
     * النتيجة: المركز بالبكسل، ثم عيب القراءة: قرص نظيف ≈ 0.05، وقرص يمر فوقه خط أكثر من 0.1. أو null
     */
    fun spot(f: RgbFrame, x0: Double, y0: Double, u: Double): DoubleArray? {
        if (x0 < 20 * u || y0 < 20 * u || x0 > f.w - 20 * u || y0 > f.h - 20 * u) return null
        val want = 9.6 * u; val step = 0.12 * u; val h = 8
        var x = x0; var y = y0; var err = 9.0; var seen = 0
        val ex = DoubleArray(RAYS); val ey = DoubleArray(RAYS); val on = BooleanArray(RAYS)
        for (iter in 0 until 5) {
            val win = (if (iter < 2) 2.8 else 1.45) * u; val r0 = want - win - (h + 1) * step; val m = ((2 * win) / step).toInt() + 2 * h + 3
            val sum = DoubleArray(m + 1); var n = 0
            for (a in 0 until RAYS) {
                on[a] = false
                for (k in 0 until m) sum[k + 1] = sum[k] + lum(f, x + (r0 + k * step) * COS[a], y + (r0 + k * step) * SIN[a])
                fun drop(k: Int): Double = (sum[k] - sum[k - h]) - (sum[k + h] - sum[k])
                var bi = -1; var bv = 0.0
                for (k in h..m - h) { val s = drop(k); if (s > bv) { bv = s; bi = k } }
                if (bi <= h || bi >= m - h || bv < h * 18.0 || (sum[bi] - sum[bi - h]) < h * 130.0) continue
                val l = drop(bi - 1); val r = drop(bi + 1); val den = l - 2 * bv + r
                val rr = r0 + (bi - 0.5 + (if (den < -1e-9) (0.5 * (l - r) / den).coerceIn(-1.0, 1.0) else 0.0)) * step
                ex[a] = x + rr * COS[a]; ey[a] = y + rr * SIN[a]; on[a] = true; n++
            }
            if (n < 22) return null
            seen = n
            // المركز ونصف القطر (قريب من المعروف)، مع إضعاف ما يخالف الدائرة
            var cx = x; var cy = y; var cr = want; val e = DoubleArray(RAYS)
            for (round in 0 until 10) {
                val abs1 = DoubleArray(n); var c = 0
                for (a in 0 until RAYS) if (on[a]) { e[a] = hypot(ex[a] - cx, ey[a] - cy) - cr; abs1[c++] = abs(e[a]) }
                abs1.sort(); err = abs1[n / 2]; val s = max(0.10 * u, 1.5 * err)
                var hxx = 1e-6; var hxy = 0.0; var hyy = 1e-6; var hxr = 0.0; var hyr = 0.0; var hrr = 0.0; var gx = 0.0; var gy = 0.0; var gr = 0.0
                for (a in 0 until RAYS) if (on[a] && abs(e[a]) < 3 * s) {
                    val w = 1 / (1 + (e[a] / s) * (e[a] / s)); val dx = ex[a] - cx; val dy = ey[a] - cy; val d = max(1e-9, hypot(dx, dy)); val jx = -dx / d; val jy = -dy / d
                    hxx += w * jx * jx; hxy += w * jx * jy; hyy += w * jy * jy; hxr -= w * jx; hyr -= w * jy; hrr += w; gx += w * jx * e[a]; gy += w * jy * e[a]; gr -= w * e[a]
                }
                gr += 2 * hrr * (cr - want); hrr *= 3
                // نحذف نصف القطر ثم نحل للمركز
                val axx = hxx - hxr * hxr / hrr; val axy = hxy - hxr * hyr / hrr; val ayy = hyy - hyr * hyr / hrr; val bx = gx - hxr * gr / hrr; val by = gy - hyr * gr / hrr
                val det = axx * ayy - axy * axy; if (det < 1e-9) return null
                val sx = (bx * ayy - by * axy) / det; val sy = (by * axx - bx * axy) / det
                cx -= sx; cy -= sy; cr -= (gr - hxr * sx - hyr * sy) / hrr
            }
            x = cx; y = cy
            if (hypot(x - x0, y - y0) > 5 * u) return null
        }
        return if (err > 0.4 * u) null else doubleArrayOf(x, y, err / u + 0.3 * (1 - seen / RAYS.toDouble()))
    }

    private fun lum(f: RgbFrame, px: Double, py: Double): Double {
        val ix = px.toInt(); val iy = py.toInt(); val fx = px - ix; val fy = py - iy
        fun v(a: Int, b: Int): Double { val c = f.px[b * f.w + a]; return 0.299 * ((c shr 16) and 255) + 0.587 * ((c shr 8) and 255) + 0.114 * (c and 255) }
        return (v(ix, iy) * (1 - fx) + v(ix + 1, iy) * fx) * (1 - fy) + (v(ix, iy + 1) * (1 - fx) + v(ix + 1, iy + 1) * fx) * fy
    }

    /** إزاحة المثلث كله (وحدات الطاولة الصحيحة): وسيط ما تقوله الأقراص الظاهرة، أو null إن غُطي أكثرها */
    private fun shift(f: RgbFrame, g: TableGeom, rack: Rack): DoubleArray? {
        val dx = ArrayList<Double>(15); val dy = ArrayList<Double>(15)
        for (s in rack.slot) {
            if (s < 0) continue
            val x = g.pxX(HEAD_X + slotX(s, true)); val y = g.pxY(slotY(s, true)); val u = g.scale / 4.594
            val d = disc(f, x, y, u) ?: spot(f, x, y, u) ?: continue
            dx.add(trueX(g.tX(d[0])) - slotX(s, true)); dy.add(trueY(g.tY(d[1])) + DISC_Y - slotY(s, true))
        }
        if (dx.size < 5) return null
        val a = median(dx); val b = median(dy)
        // معظم الأقراص على الشكل نفسه، وإلا فالقراءة لا تُعتمد
        if (dx.count { abs(it - a) < 0.05 } < dx.size * 0.6 || dy.count { abs(it - b) < 0.05 } < dy.size * 0.6) return null
        return doubleArrayOf(a, b, median(dx.indices.map { hypot(dx[it] - a, dy[it] - b) }) + 0.02 * (1 - dx.size / 15.0))
    }

    private fun median(v: List<Double>): Double { val s = v.sorted(); return (s[(s.size - 1) / 2] + s[s.size / 2]) / 2 }

    /**
     * مواضع كرات البداية من قراءات كثيرة متتابعة، يُعتمد منها الأنظف: خط فوق رقم الكرة (خطنا أو خط اللعبة) أو صورة مشوشة يحرفان القراءة
     * حتى 0.1 وحدة، والقراءة النظيفة تتكرر بفرق 0.003.
     * 15 كرة: الشكل ثابت فنقرأ إزاحته فقط. 9 و10 كرات: كل كرة تُقرأ وحدها.
     */
    class Eye {
        /** لكل خانة: x، y، عيب القراءة */
        private val seen = Array(15) { ArrayList<DoubleArray>() }
        private var used: Array<DoubleArray?> = arrayOfNulls(15)
        private var doubt = DoubleArray(15)
        private var lastAt = 0L
        private var hx = Double.NaN
        /** مواضع الخانات المعتمدة الآن. null = لم تُقرأ */
        fun at(s: Int): DoubleArray? = used[s]

        /** قدر الشك في الموضع المعتمد (وحدات)، من تشتت قراءاته النظيفة ومن عيبها */
        fun doubt(s: Int): Double = doubt[s]

        fun clear() { for (l in seen) l.clear(); used = arrayOfNulls(15); doubt = DoubleArray(15); lastAt = 0L; hx = Double.NaN }

        /** قراءة جديدة إن حان وقتها. true = تغيّر المعتمد بقدر يغيّر الكسرة */
        fun look(f: RgbFrame, g: TableGeom, rack: Rack, now: Long): Boolean {
            // مثلث في مكان آخر (لعبة أخرى): نبدأ من جديد
            if (!hx.isNaN() && abs(rack.hx - hx) > 1.5) clear()
            hx = rack.hx
            val n = seen.maxOf { it.size }
            if (n >= 5 && now - lastAt in 0 until (if (n >= KEEP) 400L else 80L)) return false
            lastAt = now
            if (rack.exact) shift(f, g, rack)?.let { add(0, it) }
            else {
                val u = g.scale / 4.594; val got = ArrayList<Pair<Int, DoubleArray>>(9)
                for (s in slots(rack)) {
                    val d = spot(f, g.pxX(rack.hx + slotX(s, false)), g.pxY(rack.hy + slotY(s, false)), u) ?: continue
                    got.add(s to doubleArrayOf(trueX(g.tX(d[0])), trueY(g.tY(d[1])) + DISC_Y, d[2]))
                }
                // كرات البداية في صفوفها: ما خرج عنها كثيراً حافة شيء آخر (دائرة اللعبة أو خط)، لا قرص الكرة
                if (got.size >= 5) {
                    val ax = median(got.map { it.second[0] - slotX(it.first, false) }); val ay = median(got.map { it.second[1] - slotY(it.first, false) })
                    for ((s, p) in got) if (hypot(p[0] - ax - slotX(s, false), p[1] - ay - slotY(s, false)) < 0.45) add(s, p)
                }
            }
            var changed = false
            for (s in 0 until 15) {
                if (seen[s].isEmpty()) continue
                val l = best(seen[s]); val x = median(l.map { it[0] }); val y = median(l.map { it[1] }); val o = used[s]
                doubt[s] = max(if (l.size < 3) 0.01 else median(l.map { hypot(it[0] - x, it[1] - y) }), 0.15 * median(l.map { it[2] }))
                if (o == null || hypot(o[0] - x, o[1] - y) > (if (rack.exact) 0.004 else 0.006)) { used[s] = doubleArrayOf(x, y); changed = true }
            }
            return changed
        }

        /** أنظف القراءات: القريبة من أنظفها، وثلاث على الأقل */
        private fun best(l: List<DoubleArray>): List<DoubleArray> {
            val o = l.sortedBy { it[2] }; val lim = o[0][2] * 1.25 + 0.01
            return o.filterIndexed { i, p -> i < 3 || p[2] <= lim }
        }

        private fun add(s: Int, p: DoubleArray) {
            val l = seen[s]; l.add(p)
            // الامتلاء يُخرج أسوأ قراءة، لا أقدمها
            if (l.size > KEEP) l.removeAt(l.indices.maxByOrNull { l[it][2] } ?: 0)
        }
    }

    private const val KEEP = 24

    private fun slots(rack: Rack): List<Int> = rack.slot.filter { it >= 0 } + rack.hidden.toList()

    private fun slotX(s: Int, exact: Boolean) = if (exact) SHAPE[2 * s] else slotRow(s) * ROW
    private fun slotY(s: Int, exact: Boolean) = if (exact) SHAPE[2 * s + 1] else (slotCol(s) - slotRow(s) / 2.0) * COL9

    // ---------- المسارات المضمونة ----------

    private const val GRID = 2.0
    private const val TOL = 3.0
    /** اتفاق العينات على الجزء المؤكد (خط متصل)، وعلى الجزء المحتمل بعده (خط متقطع) */
    private const val AGREE = 0.8
    private const val LIKELY = 0.6
    private const val SAMPLES = 48
    private const val STRICT = 2.0
    /** خطأ قراءة الاتجاه (راديان) */
    private const val ANG = 0.007 * Math.PI / 180
    /** بعد الاصطدام: ما يمكن الوثوق به ينتهي قبل ذلك */
    private const val WATCH = 4.0

    /**
     * كسرة واحدة بمدخلات معيّنة. تُحسب على دفعات قصيرة (run) كي لا يتوقف باقي العمل، وتتحسن النتيجة مع كل دفعة.
     * (cx، cy): البيضاء بوحدات الطاولة الصحيحة. ang: الاتجاه الصحيح (راديان). loose: قوة غير مؤكدة (سحب ناقص).
     * eye: مواضع كرات البداية المقروءة. ما لم يُقرأ يوضع في مكانه المعتاد بشك أكبر.
     * hit وline: أول كرة تُصدم، وبُعد مركزها عن خط سير البيضاء كما يقوله خط اللعبة المرسوم من تلك الكرة (NaN إن لم يُقرأ).
     * هذا الخط أدق من قراءة المواضع (فرقه عن 7 كسرات محلولة 0.00–0.02 وحدة)، وأول اصطدام يحدد كل ما بعده.
     */
    class Cast(
        private val rack: Rack, private val cue: Int, private val cx: Double, private val cy: Double, eye: Eye,
        private val ang: Double, private val v0: Double, private val spinTop: Double, private val spinSide: Double, private val loose: Boolean,
        hit: Int = -1, line: Double = Double.NaN
    ) {
        private val n = rack.slot.size
        /** ما يُحاكى: البيضاء وكرات المثلث كلها، ومعها المخفية. who[k]: رقم الكرة عند صاحب الطلب، أو -1 */
        private val who = (listOf(cue) + rack.slot.indices.filter { it != cue && rack.slot[it] >= 0 } + rack.hidden.map { -1 }).toIntArray()
        private val at = IntArray(who.size) { if (it == 0) -1 else if (who[it] >= 0) rack.slot[who[it]] else rack.hidden[it - (who.size - rack.hidden.size)] }
        /** موضع كل كرة، وقدر الشك فيه، والشك المشترك */
        private val bx = DoubleArray(who.size); private val by = DoubleArray(who.size); private val jit = DoubleArray(who.size)
        private val off: Double
        private val rnd = java.util.Random(7)
        private val preds = ArrayList<PoolPhysics.Prediction>(SAMPLES)
        /** لكل عينة ولكل كرة: نقاط على المسار كل وحدتين (x,y,...) */
        private val lines = ArrayList<Array<DoubleArray>>(SAMPLES)
        val size: Int get() = preds.size
        val done: Boolean get() = preds.size >= SAMPLES

        init {
            val sh = if (rack.exact) eye.at(0) else null
            off = if (!rack.exact || sh != null) 0.008 else 0.03
            // ما لم يُقرأ من كرات المعيّن: مكانه المعتاد بالنسبة لما قُرئ
            val got = if (rack.exact) emptyList() else at.filter { it >= 0 && eye.at(it) != null }
            val ax = if (got.isEmpty()) rack.hx else median(got.map { eye.at(it)!![0] - slotX(it, false) }); val ay = if (got.isEmpty()) rack.hy else median(got.map { eye.at(it)!![1] - slotY(it, false) })
            for (k in who.indices) {
                val s = at[k]; val p = if (s < 0 || rack.exact) null else eye.at(s)
                if (s < 0) { bx[k] = cx; by[k] = cy }
                else if (rack.exact) { bx[k] = (sh ?: NOMINAL)[0] + slotX(s, true); by[k] = (sh ?: NOMINAL)[1] + slotY(s, true); jit[k] = 0.003 }
                else if (p != null) { bx[k] = p[0]; by[k] = p[1]; jit[k] = max(if (s == 0 || s == 4) 0.015 else 0.008, eye.doubt(s)) }
                else { bx[k] = ax + slotX(s, false); by[k] = ay + slotY(s, false); jit[k] = 0.06 }
            }
        }

        /** رقم الكرة المصدومة أولاً في who إن اعتُمد خط اللعبة، وإلا -1 */
        private val hk: Int
        private val hb = line
        /** أثر كل مجهول في البُعد، وخطأ خط اللعبة */
        private val ux = cos(ang); private val uy = sin(ang)
        private val along: Double
        private val lineErr: Double
        private val total: Double

        init {
            val k = if (line.isNaN() || hit < 0) -1 else who.indexOf(hit)
            along = if (k > 0) (bx[k] - cx) * ux + (by[k] - cy) * uy else 0.0
            lineErr = 0.004 + 0.025 * sqrt(max(0.0, 1 - (line / (2 * PoolPhysics.BALL_R)).let { if (it.isNaN()) 1.0 else it * it }))
            total = if (k > 0) jit[k] * jit[k] + off * off + (ANG * along) * (ANG * along) + lineErr * lineErr else 1.0
            // قراءة بعيدة جداً عن المواضع: خط كرة أخرى أو قراءة خاطئة، فلا تُعتمد
            hk = if (k > 0 && abs(line - gap(bx[k], by[k], ang)) < 4 * sqrt(total)) k else -1
        }

        /** بُعد النقطة عن خط سير البيضاء */
        private fun gap(x: Double, y: Double, a: Double) = -(x - cx) * sin(a) + (y - cy) * cos(a)

        private fun sample(first: Boolean) {
            fun z(s: Double) = if (first) 0.0 else rnd.nextGaussian() * s
            // ما لا تراه الشاشة: مكان كل كرة، وإزاحة المثلث، والاتجاه، والقوة، والدوران
            var dx = z(off); var dy = z(off); var a = ang + z(ANG); val v = v0 * (1 + z(if (loose) 0.006 else 0.003))
            val top = spinTop * (1 + z(0.015)); val side = spinSide * (1 + z(0.015))
            val jx = DoubleArray(who.size) { if (it == 0) 0.0 else z(jit[it]) }; val jy = DoubleArray(who.size) { if (it == 0) 0.0 else z(jit[it]) }
            if (hk > 0) {
                // نوزّع الفرق بين البُعد الذي يقوله خط اللعبة وبُعد هذه العينة على المجاهيل، كلٌّ بقدر شكّه
                val r = (hb + z(lineErr) - gap(bx[hk] + dx + jx[hk], by[hk] + dy + jy[hk], a)) / total
                jx[hk] -= jit[hk] * jit[hk] * uy * r; jy[hk] += jit[hk] * jit[hk] * ux * r
                dx -= off * off * uy * r; dy += off * off * ux * r; a -= ANG * ANG * along * r
            }
            val xs = DoubleArray(who.size) { if (it == 0) bx[0] else bx[it] + dx + jx[it] }; val ys = DoubleArray(who.size) { if (it == 0) by[0] else by[it] + dy + jy[it] }
            val reach = hypot(rack.hx - cx, rack.hy - cy) / max(60.0, v * 0.85)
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

        /** كم عينة يجب أن تتفق. العينات القليلة (أول لحظات الحساب) تتفق بالصدفة أكثر، فنطلب منها نسبة أعلى */
        private fun votes(m: Int, share: Double): Int {
            val more = STRICT * sqrt(share * (1 - share)) * (1 / sqrt(m.toDouble()) - 1 / sqrt(SAMPLES.toDouble()))
            return ((m - 1) * min(1.0, share + max(0.0, more))).roundToInt().coerceIn(1, max(1, m - 1))
        }

        /** طول الجزء المؤكد من مسار كل كرة (وحدات)، بعد result(true). ما بعده محتمل. لا نهائي = المسار كله مؤكد */
        val sure = DoubleArray(n) { Double.POSITIVE_INFINITY }

        /**
         * لكل كرة: المسار الذي توافقه معظم العينات (AGREE) أطول مسافة، مقصوصاً عند آخر ما اتفقت عليه.
         * likely: ومعه بعد ذلك ما تتفق عليه أكثر العينات فقط (LIKELY).
         */
        fun result(likely: Boolean): PoolPhysics.Prediction {
            val m = preds.size; val c = min(m, 24)
            val need = votes(m, AGREE); val some = votes(m, LIKELY)
            val out = arrayOfNulls<PoolPhysics.BallPath>(n); val ag = IntArray(m); val long = IntArray(c)
            for (k in who.indices) {
                val i = who[k]; if (i < 0) continue
                var bl = 0; var bs = -1
                for (s in 0 until c) {
                    long[s] = 0
                    val a = lines[s][k]; if (a.size < 6) continue
                    for (o in 0 until m) ag[o] = if (o == s) -1 else common(a, lines[o][k])
                    ag.sort()
                    long[s] = ag[m - some]
                    val l = ag[m - need]
                    if (l > bl) { bl = l; bs = s }
                }
                var len = bl; val sureLen = bl
                if (likely) {
                    // التكملة المحتملة: من عينة تمر بالجزء المؤكد نفسه (إن وُجد)
                    val a = if (bs >= 0 && bl >= 3) lines[bs][k] else null; var t = if (a != null) bs else -1
                    if (a != null) len = max(bl, long[bs])
                    for (s in 0 until c) if (long[s] > len && (a == null || common(a, lines[s][k]) >= bl - 1)) { len = long[s]; t = s }
                    bs = t
                }
                if (bs < 0 || len < 3) continue
                val p = preds[bs].paths[k]; val whole = len >= lines[bs][k].size / 2
                sure[i] = if (whole && sureLen >= len) Double.POSITIVE_INFINITY else if (sureLen < 3) 0.0 else (sureLen - 1) * GRID
                out[i] = if (whole) PoolPhysics.BallPath(i, p.legs, p.endX, p.endY, p.pocket, true, p.open) else cut(i, p, (len - 1) * GRID)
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

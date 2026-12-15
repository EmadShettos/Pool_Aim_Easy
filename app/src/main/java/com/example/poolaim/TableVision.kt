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
 * رؤية الطاولة من لقطة الشاشة (الوضع التلقائي).
 *
 * ملف Kotlin خالص بلا أي استيراد من Android، فيُختبر على الكمبيوتر بنفس الكود الذي يعمل على الهاتف.
 * يقرأ الصورة فقط ولا يلمس اللعبة: يجد الطاولة وحواف الوسائد، ثم الكرات، ثم اتجاه التصويب من خط اللعبة نفسها.
 *
 * وحدات الطاولة نفس وحدات محرك الفيزياء (PoolPhysics): الطاولة 254 × 127 ومركزها (0,0)،
 * وحافة الوسادة الطويلة عند y = ±63.5 والقصيرة عند x = ±127.
 */

/** إطار صورة: كل بكسل 0xRRGGBB. */
class RgbFrame(val w: Int, val h: Int, val px: IntArray)

/** التحويل بين بكسلات الصورة ووحدات الطاولة. */
class TableGeom(
    val cx: Double,
    val cy: Double,
    val scale: Double,
    val feltHue: Int,
    val feltSat: Int,
    val feltVal: Int
) {
    fun pxX(x: Double) = cx + x * scale
    fun pxY(y: Double) = cy + y * scale
    fun tX(px: Double) = (px - cx) / scale
    fun tY(py: Double) = (py - cy) / scale
    val ballR: Double get() = PoolPhysics.BALL_R * scale
    val left: Double get() = cx - 127.0 * scale
    val right: Double get() = cx + 127.0 * scale
    val top: Double get() = cy - 63.5 * scale
    val bottom: Double get() = cy + 63.5 * scale

    fun similar(o: TableGeom): Boolean =
        abs(cx - o.cx) < scale * 0.8 && abs(cy - o.cy) < scale * 0.8 && abs(scale - o.scale) / scale < 0.01
}

/** كرة مرئية (بكسلات). lineColor: لون الكرة الحقيقي لرسم مسارها (الأبيض للبيضاء، الأسود للثمانية). */
class SeenBall(val x: Double, val y: Double, val color: Int, val white: Double, val score: Double, val lineColor: Int = 0xFFFFFF)

/** شريط القوة: موضع رأس العصا داخل الشريط (بكسلات)، وهل يسحب اللاعب الآن (خلفية صفراء/برتقالية/حمراء). */
class PowerRead(val x: Int, val tipY: Double, val bottomY: Double, val pulling: Boolean)

/** خط تصويب اللعبة: من مركز البيضاء بزاوية angle (راديان، محور الصورة) حتى الدائرة الشبحية. */
class SeenAim(val angle: Double, val endX: Double, val endY: Double, val length: Double, val quality: Double)

class Scene(val geom: TableGeom, val balls: List<SeenBall>, val cue: SeenBall?, val aim: SeenAim?)

object TableVision {

    // ---------- ألوان ----------

    /** HSV بمقاييس OpenCV: H من 0 إلى 180، S و V من 0 إلى 255. */
    private fun hue(c: Int): Int {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
        if (d == 0) return 0
        val h = when (mx) {
            r -> 30 * (g - b) / d
            g -> 60 + 30 * (b - r) / d
            else -> 120 + 30 * (r - g) / d
        }
        return if (h < 0) h + 180 else h
    }

    private fun sat(c: Int): Int {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        return if (mx == 0) 0 else (mx - mn) * 255 / mx
    }

    private fun value(c: Int): Int = max((c shr 16) and 255, max((c shr 8) and 255, c and 255))

    private fun hueDist(a: Int, b: Int): Int { val d = abs(a - b); return min(d, 180 - d) }

    private fun isFelt(c: Int, g: TableGeom, hueTol: Int = 12): Boolean {
        val v = value(c)
        if (v < 50) return false
        val s = sat(c)
        if (s < max(35, g.feltSat - 100)) return false
        return hueDist(hue(c), g.feltHue) <= hueTol
    }

    private fun isWhite(c: Int): Boolean = value(c) >= 200 && sat(c) <= 60

    // ---------- معايرة الطاولة ----------

    /**
     * يجد الطاولة: لون القماش من وسط الصورة، ثم المنطقة المتصلة بنفس اللون، ثم حواف الوسائد الأربع بدقة.
     * يعيد null إذا لم تكن طاولة لعب واضحة في الصورة (قائمة، تحميل، إلخ).
     */
    fun calibrate(f: RgbFrame, debug: ((String) -> Unit)? = null): TableGeom? {
        val w = f.w; val h = f.h
        if (w < 200 || h < 100) return null
        // 1) لون القماش: أكثر تدرج لوني تكراراً في وسط الصورة
        val hist = IntArray(181)
        val x0 = (w * 0.3).toInt(); val x1 = (w * 0.7).toInt(); val y0 = (h * 0.35).toInt(); val y1 = (h * 0.65).toInt()
        var samples = 0
        for (y in y0 until y1 step 3) for (x in x0 until x1 step 3) {
            val c = f.px[y * w + x]
            if (sat(c) >= 60 && value(c) >= 60) { hist[hue(c)]++; samples++ }
        }
        if (samples < 200) return null
        var bestH = 0; var bestN = -1
        for (hh in 0 until 180) {
            var n = 0
            for (d in -3..3) n += hist[(hh + d + 180) % 180]
            if (n > bestN) { bestN = n; bestH = hh }
        }
        debug?.invoke("felt hue $bestH share ${bestN * 100 / samples}%")
        if (bestN < samples * 0.45) return null
        val sats = ArrayList<Int>(); val vals = ArrayList<Int>()
        for (y in y0 until y1 step 3) for (x in x0 until x1 step 3) {
            val c = f.px[y * w + x]
            if (sat(c) >= 60 && value(c) >= 60 && hueDist(hue(c), bestH) <= 4) { sats.add(sat(c)); vals.add(value(c)) }
        }
        sats.sort(); vals.sort()
        val proto = TableGeom(w / 2.0, h / 2.0, 1.0, bestH, sats[sats.size / 2], vals[vals.size / 2])

        // 2) المنطقة المتصلة بلون القماش (على شبكة مخفّضة) لمعرفة حدود الطاولة التقريبية
        val step = 4
        val gw = w / step; val gh = h / step
        val mask = BooleanArray(gw * gh)
        for (gy in 0 until gh) for (gx in 0 until gw) mask[gy * gw + gx] = isFelt(f.px[(gy * step) * w + gx * step], proto)
        val seen = BooleanArray(gw * gh)
        var bestArea = 0; var bl = 0; var bt = 0; var br = 0; var bb = 0
        val queue = IntArray(gw * gh)
        for (sy in gh / 3 until gh * 2 / 3 step 3) for (sx in gw / 3 until gw * 2 / 3 step 3) {
            val s0 = sy * gw + sx
            if (!mask[s0] || seen[s0]) continue
            var head = 0; var tail = 0
            queue[tail++] = s0; seen[s0] = true
            var l = sx; var r = sx; var t = sy; var b = sy; var area = 0
            while (head < tail) {
                val i = queue[head++]; area++
                val qx = i % gw; val qy = i / gw
                if (qx < l) l = qx; if (qx > r) r = qx; if (qy < t) t = qy; if (qy > b) b = qy
                if (qx > 0 && mask[i - 1] && !seen[i - 1]) { seen[i - 1] = true; queue[tail++] = i - 1 }
                if (qx < gw - 1 && mask[i + 1] && !seen[i + 1]) { seen[i + 1] = true; queue[tail++] = i + 1 }
                if (qy > 0 && mask[i - gw] && !seen[i - gw]) { seen[i - gw] = true; queue[tail++] = i - gw }
                if (qy < gh - 1 && mask[i + gw] && !seen[i + gw]) { seen[i + gw] = true; queue[tail++] = i + gw }
            }
            if (area > bestArea) { bestArea = area; bl = l; bt = t; br = r; bb = b }
        }
        val boxL = bl * step; val boxR = br * step + step; val boxT = bt * step; val boxB = bb * step + step
        val boxW = boxR - boxL; val boxH = boxB - boxT
        debug?.invoke("box $boxL,$boxT ${boxW}x$boxH")
        if (boxW < w * 0.3 || boxH < h * 0.3) return null
        val ratio = boxW.toDouble() / boxH
        if (ratio < 1.5 || ratio > 2.6) return null

        // 3) حافة كل وسادة: من القماش للخارج، ظل داكن ثم خط لامع حاد (حافة الوسادة)
        fun v(x: Int, y: Int): Int = if (x in 0 until w && y in 0 until h) value(f.px[y * w + x]) else 0
        // من خارج الطاولة نحو الداخل: أول بكسل لامع يليه ظل داكن = شفة الوسادة.
        // البحث من الخارج يجعل أي خط مرسوم على القماش (خط التصويب أو خطوطنا) لا يؤثر، لأنه داخل الشفة.
        val dark = proto.feltVal - 40
        fun edge(fromOut: Int, toIn: Int, fixed: Int, horizontalScan: Boolean): Double? {
            val dir = if (toIn > fromOut) 1 else -1
            var i = fromOut
            while (i != toIn) {
                val cur = if (horizontalScan) v(i, fixed) else v(fixed, i)
                if (cur >= 175) {
                    val in1 = if (horizontalScan) v(i + dir, fixed) else v(fixed, i + dir)
                    val in2 = if (horizontalScan) v(i + 2 * dir, fixed) else v(fixed, i + 2 * dir)
                    // بعد الشفة ظل يبقى أغمق بوضوح من القماش لعدة بكسلات؛
                    // أما حدود الوسادة الخارجية فخط داكن رفيع يعود بعده اللون لامعاً
                    var shade = 0
                    for (k in 3..6) shade += if (horizontalScan) v(i + k * dir, fixed) else v(fixed, i + k * dir)
                    if (shade / 4 <= dark) {
                        if (cur - in1 >= 55 && in1 <= dark) return i + dir * 0.5
                        if (cur - in2 >= 55 && in2 <= dark && in1 < cur) return i + dir * 1.0
                    }
                }
                i += dir
            }
            return null
        }
        fun median(a: ArrayList<Double>): Double? {
            if (a.size < 4) return null
            a.sort()
            val m = a[a.size / 2]
            val near = a.filter { abs(it - m) <= 2.0 }
            if (near.size < a.size * 0.6) return null
            return near.average()
        }
        val depthX = (boxW * 0.09).toInt(); val depthY = (boxH * 0.16).toInt()
        val tops = ArrayList<Double>(); val bots = ArrayList<Double>(); val lefts = ArrayList<Double>(); val rights = ArrayList<Double>()
        for (k in 0 until 14) {
            val fx = 0.14 + 0.72 * k / 13.0
            if (abs(fx - 0.5) < 0.07) continue // تجنب الجيب الأوسط
            val x = (boxL + boxW * fx).toInt()
            edge(boxT - 6, boxT + depthY, x, false)?.let { tops.add(it) }
            edge(boxB + 6, boxB - depthY, x, false)?.let { bots.add(it) }
        }
        for (k in 0 until 9) {
            val y = (boxT + boxH * (0.22 + 0.56 * k / 8.0)).toInt()
            edge(boxL - 6, boxL + depthX, y, true)?.let { lefts.add(it) }
            edge(boxR + 6, boxR - depthX, y, true)?.let { rights.add(it) }
        }
        debug?.invoke("edges top=$tops bottom=$bots left=$lefts right=$rights")
        val t = median(tops) ?: return null
        val b = median(bots) ?: return null
        val l = median(lefts) ?: return null
        val r = median(rights) ?: return null
        val sx = (r - l) / 254.0
        val sy = (b - t) / 127.0
        if (sx <= 0 || sy <= 0 || abs(sx - sy) / sx > 0.025) return null
        val scale = (sx * 254.0 + sy * 127.0) / (254.0 + 127.0)
        return TableGeom((l + r) / 2.0, (t + b) / 2.0, scale, proto.feltHue, proto.feltSat, proto.feltVal)
    }

    // ---------- الكرات ----------

    /**
     * الكرات: تصويت دائري بنصف قطر الكرة المعروف على حواف الصورة (يعمل مع كل الألوان، حتى الكرة الزرقاء على قماش أزرق)،
     * ثم تحقق أن داخل الدائرة ليس قماشاً، ثم تحسين المركز لأقل من بكسل.
     */
    fun detectBalls(f: RgbFrame, g: TableGeom, debug: ((String) -> Unit)? = null): List<SeenBall> {
        val w = f.w
        val R = g.ballR
        val l = max(1, (g.left - R).toInt()); val r = min(f.w - 2, (g.right + R).toInt())
        val t = max(1, (g.top - R).toInt()); val b = min(f.h - 2, (g.bottom + R).toInt())
        val rw = r - l + 1; val rh = b - t + 1
        // إضاءة كل بكسل
        val lum = IntArray(rw * rh)
        for (y in 0 until rh) for (x in 0 until rw) {
            val c = f.px[(y + t) * w + (x + l)]
            lum[y * rw + x] = (((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8
        }
        val acc = FloatArray(rw * rh)
        val rIn = R * 0.97
        for (y in 1 until rh - 1) for (x in 1 until rw - 1) {
            val i = y * rw + x
            val gx = (lum[i - rw + 1] + 2 * lum[i + 1] + lum[i + rw + 1]) - (lum[i - rw - 1] + 2 * lum[i - 1] + lum[i + rw - 1])
            val gy = (lum[i + rw - 1] + 2 * lum[i + rw] + lum[i + rw + 1]) - (lum[i - rw - 1] + 2 * lum[i - rw] + lum[i - rw + 1])
            val mag = sqrt((gx * gx + gy * gy).toDouble())
            if (mag < 60.0) continue
            val ux = gx / mag; val uy = gy / mag
            val wgt = 1f
            for (sgn in intArrayOf(-1, 1)) {
                val vx = x + sgn * ux * rIn; val vy = y + sgn * uy * rIn
                val ix = vx.toInt(); val iy = vy.toInt()
                if (ix < 0 || iy < 0 || ix >= rw - 1 || iy >= rh - 1) continue
                val fx = (vx - ix).toFloat(); val fy = (vy - iy).toFloat()
                acc[iy * rw + ix] += wgt * (1 - fx) * (1 - fy)
                acc[iy * rw + ix + 1] += wgt * fx * (1 - fy)
                acc[(iy + 1) * rw + ix] += wgt * (1 - fx) * fy
                acc[(iy + 1) * rw + ix + 1] += wgt * fx * fy
            }
        }
        // تنعيم بسيط 3×3 ثم القمم
        val sm = FloatArray(rw * rh)
        for (y in 1 until rh - 1) for (x in 1 until rw - 1) {
            val i = y * rw + x
            sm[i] = acc[i - rw - 1] + acc[i - rw] + acc[i - rw + 1] + acc[i - 1] + acc[i] + acc[i + 1] + acc[i + rw - 1] + acc[i + rw] + acc[i + rw + 1]
        }
        val circum = (2 * Math.PI * R).toFloat()
        val minVotes = circum * 0.5f
        data class Peak(val x: Int, val y: Int, val v: Float)
        val peaks = ArrayList<Peak>()
        for (y in 2 until rh - 2) for (x in 2 until rw - 2) {
            val i = y * rw + x
            val s = sm[i]
            if (s < minVotes) continue
            var isMax = true
            loop@ for (dy in -2..2) for (dx in -2..2) {
                if (dx == 0 && dy == 0) continue
                if (sm[i + dy * rw + dx] > s) { isMax = false; break@loop }
            }
            if (isMax) peaks.add(Peak(x, y, s))
        }
        peaks.sortByDescending { it.v }
        val out = ArrayList<SeenBall>()
        val minSep = R * 1.55
        for (p in peaks) {
            // تحسين المركز: مركز ثقل الأصوات حول القمة
            var sw = 0.0; var sx = 0.0; var sy = 0.0
            for (dy in -2..2) for (dx in -2..2) {
                val a = acc[(p.y + dy) * rw + p.x + dx].toDouble()
                sw += a; sx += a * dx; sy += a * dy
            }
            val cx = l + p.x + 0.5 + (if (sw > 0) sx / sw else 0.0)
            val cy = t + p.y + 0.5 + (if (sw > 0) sy / sw else 0.0)
            if (cx < g.left + R * 0.6 || cx > g.right - R * 0.6 || cy < g.top + R * 0.6 || cy > g.bottom - R * 0.6) continue
            if (out.any { hypot(it.x - cx, it.y - cy) < minSep }) continue
            // داخل الدائرة: نسبة ما ليس قماشاً، ونسبة البياض، واللون الغالب
            var n = 0; var notFelt = 0; var white = 0; var rs = 0L; var gs = 0L; var bs = 0L
            var nSat = 0; var srs = 0L; var sgs = 0L; var sbs = 0L; var dark = 0
            val rr = R * 0.72
            val r2 = rr * rr
            for (yy in (cy - rr).toInt()..(cy + rr).toInt()) for (xx in (cx - rr).toInt()..(cx + rr).toInt()) {
                if (xx < 0 || yy < 0 || xx >= f.w || yy >= f.h) continue
                val ddx = xx + 0.5 - cx; val ddy = yy + 0.5 - cy
                if (ddx * ddx + ddy * ddy > r2) continue
                val c = f.px[yy * w + xx]
                n++
                if (!isFelt(c, g, 7)) notFelt++
                if (value(c) >= 185 && sat(c) <= 70) white++
                if (value(c) < 70) dark++
                if (sat(c) >= 90 && value(c) >= 60 && !isFelt(c, g, 7)) {
                    nSat++; srs += (c shr 16) and 255; sgs += (c shr 8) and 255; sbs += c and 255
                }
                rs += (c shr 16) and 255; gs += (c shr 8) and 255; bs += c and 255
            }
            if (n == 0) continue
            val nf = notFelt.toDouble() / n
            debug?.invoke("cand (%.1f,%.1f) votes %.2f notFelt %.2f white %.2f".format(cx, cy, p.v / circum, nf, white.toDouble() / n))
            if (nf < 0.45) continue // دائرة شبحية أو حلقة: داخلها قماش
            val col = ((rs / n).toInt() shl 16) or ((gs / n).toInt() shl 8) or (bs / n).toInt()
            out.add(SeenBall(cx, cy, col, white.toDouble() / n, p.v / circum.toDouble(), lineColorOf(n, white, dark, nSat, srs, sgs, sbs)))
            if (out.size >= 16) break
        }
        return out
    }

    /**
     * لون مسار الكرة = لونها الحقيقي: متوسط بكسلاتها الملوّنة (يتجاهل الرقم الأبيض ولمعة الضوء).
     * بيضاء في الغالب = أبيض، داكنة في الغالب = أسود (الثمانية). نرفع الإضاءة قليلاً فقط ليُرى الخط على القماش.
     */
    private fun lineColorOf(n: Int, white: Int, dark: Int, nSat: Int, r: Long, g: Long, b: Long): Int {
        if (nSat >= n * 0.18 && nSat > 0) {
            var rr = (r / nSat).toInt(); var gg = (g / nSat).toInt(); var bb = (b / nSat).toInt()
            val mx = max(rr, max(gg, bb))
            if (mx in 1 until 170) {
                val k = 170.0 / mx
                rr = min(255, (rr * k).toInt()); gg = min(255, (gg * k).toInt()); bb = min(255, (bb * k).toInt())
            }
            return (rr shl 16) or (gg shl 8) or bb
        }
        if (dark >= n * 0.4) return 0x101010
        return 0xFFFFFF
    }

    // ---------- شريط القوة ----------

    /**
     * شريط القوة على يسار الطاولة: بداخله صورة عصا لونها خشبي فاتح؛ عند السحب تنزل العصا وتصبح خلفية الشريط
     * صفراء ثم برتقالية. نجد العمود الذي فيه أطول خط بلون العصا، فرأس العصا = أعلى الخط، والقاعدة = أسفله.
     */
    fun readPower(f: RgbFrame, g: TableGeom, hintX: Int = -1): PowerRead? {
        val R = g.ballR
        val x1 = (g.left - R * 3).toInt().coerceAtMost(f.w - 1)
        if (x1 < 4) return null
        val y0 = max(0, (g.top - R * 8).toInt()); val y1 = min(f.h - 1, (g.bottom + R * 8).toInt())
        fun stick(c: Int): Boolean {
            val h = hue(c); val sv = sat(c); val v = value(c)
            return h in 6..24 && sv in 80..200 && v >= 180
        }
        fun ferrule(c: Int): Boolean = sat(c) <= 70 && value(c) >= 180
        // موضع الشريط ثابت على الشاشة: نستخدم العمود المعروف إن وُجد، وإلا العمود الذي فيه أكثر بكسلات بلون العصا
        var bestX = hintX
        if (bestX !in 0 until x1) {
            var bestCnt = 0
            for (x in 0 until x1) {
                var cnt = 0
                var y = y0
                while (y <= y1) { if (stick(f.px[y * f.w + x])) cnt++; y++ }
                if (cnt > bestCnt) { bestCnt = cnt; bestX = x }
            }
            if (bestX < 0 || bestCnt < (g.bottom - g.top) * 0.18) return null
        }
        val col = { y: Int -> f.px[y * f.w + bestX] }
        // قاعدة الشريط: أدنى بكسل بلون العصا
        var bottom = -1
        run { var y = y1; while (y >= y0) { if (stick(col(y))) { bottom = y; break }; y-- } }
        if (bottom < 0) return null
        // رأس العصا: أول بكسل أبيض من الأعلى (الحلقة البيضاء عند رأس العصا) وتحته العصا مباشرة
        val look = max(6, (R * 2.2).toInt())
        var tip = -1
        run {
            var y = y0
            while (y < bottom) {
                if (ferrule(col(y))) {
                    var sticks = 0
                    for (k in 1..look) { val yy = y + k; if (yy <= bottom && stick(col(yy))) sticks++ }
                    if (sticks >= max(4, look / 3)) { tip = y; break }
                }
                y++
            }
        }
        if (tip < 0) {
            // احتياطي: من أسفل العصا صعوداً مع تخطي فجوات قصيرة
            val maxGap = max(6, (R * 2.5).toInt())
            var top = bottom; var gap = 0
            var y = bottom
            while (y >= y0) {
                if (stick(col(y))) { top = y; gap = 0 } else { gap++; if (gap > maxGap) break }
                y--
            }
            tip = top
        }
        if (bottom - tip < 3) return null
        // الخلفية على جانبي العصا: صفراء/برتقالية/حمراء مشبعة = اللاعب يسحب الآن
        var hot = 0; var cnt = 0
        val offs = intArrayOf(-(R * 1.0).roundToInt(), -(R * 0.8).roundToInt(), (R * 0.8).roundToInt(), (R * 1.0).roundToInt())
        for (dx in offs) {
            val xx = bestX + dx
            if (xx !in 0 until f.w) continue
            var yy = y0
            while (yy <= bottom) {
                val c = f.px[yy * f.w + xx]
                if (sat(c) >= 200 && value(c) >= 150 && (hue(c) <= 32 || hue(c) >= 170)) hot++
                cnt++
                yy += 3
            }
        }
        return PowerRead(bestX, tip.toDouble(), bottom.toDouble(), cnt > 0 && hot >= cnt * 0.3)
    }

    // ---------- خط التصويب ----------

    private fun whiteAt(f: RgbFrame, x: Double, y: Double): Boolean {
        val ix = x.roundToInt(); val iy = y.roundToInt()
        if (ix < 0 || iy < 0 || ix >= f.w || iy >= f.h) return false
        return isWhite(f.px[iy * f.w + ix])
    }

    /** نسبة البياض على شعاع من (cx,cy) بزاوية a بين r0 و r1، مع شريط عرضي ±band. */
    private fun rayScore(f: RgbFrame, cx: Double, cy: Double, a: Double, r0: Double, r1: Double, band: Int): Double {
        val ca = cos(a); val sa = sin(a); val nx = -sa; val ny = ca
        var hit = 0; var n = 0
        var r = r0
        while (r < r1) {
            var any = false
            for (o in -band..band) if (whiteAt(f, cx + r * ca + o * nx, cy + r * sa + o * ny)) { any = true; break }
            if (any) hit++
            n++
            r += 1.0
        }
        return if (n == 0) 0.0 else hit.toDouble() / n
    }

    /**
     * خط التصويب: من الكرة البيضاء يخرج خط أبيض طويل إلى دائرة شبحية. نبحث عن الشعاع الأقوى ثم نحسّن الزاوية،
     * ثم نتتبع الخط حتى نهايته (مركز الدائرة الشبحية). يعيد null إذا لم يكن اللاعب يصوّب الآن.
     */
    fun detectAim(f: RgbFrame, g: TableGeom, cue: SeenBall): SeenAim? {
        val R = g.ballR
        var bestA = 0.0; var bestS = -1.0
        var a = 0.0
        val stepCoarse = Math.toRadians(0.5)
        while (a < 2 * Math.PI) {
            val s = rayScore(f, cue.x, cue.y, a, R * 1.25, R * 1.25 + R * 5, 1)
            if (s > bestS) { bestS = s; bestA = a }
            a += stepCoarse
        }
        if (bestS < 0.6) return null
        // تحسين الزاوية على مسافة أطول
        var fineA = bestA; var fineS = -1.0
        var b = bestA - Math.toRadians(0.8)
        while (b <= bestA + Math.toRadians(0.8)) {
            val s = rayScore(f, cue.x, cue.y, b, R * 1.25, R * 14, 0)
            if (s > fineS) { fineS = s; fineA = b }
            b += Math.toRadians(0.04)
        }
        // تتبع الخط حتى نهايته (فجوة أطول من 1.6 نصف قطر = النهاية)
        val ca = cos(fineA); val sa = sin(fineA); val nx = -sa; val ny = ca
        var r = R * 1.25
        var end = r; var gap = 0.0
        val maxR = hypot(f.w.toDouble(), f.h.toDouble())
        while (r < maxR) {
            var any = false
            for (o in -2..2) if (whiteAt(f, cue.x + r * ca + o * nx, cue.y + r * sa + o * ny)) { any = true; break }
            if (any) { end = r; gap = 0.0 } else { gap += 1.0; if (gap > R * 1.6) break }
            r += 1.0
        }
        var ex = cue.x + end * ca; var ey = cue.y + end * sa
        // الدائرة الشبحية: مركزها قرب نهاية الخط؛ ملاءمة حلقة بيضاء لتحسين المركز والاتجاه
        var bestRing = 0.0; var rx = ex; var ry = ey
        val sr = R * 0.6
        var oy = -sr
        while (oy <= sr) {
            var ox = -sr
            while (ox <= sr) {
                for (rad in doubleArrayOf(R * 0.8, R * 0.88, R * 0.96)) {
                    var hit = 0
                    for (k in 0 until 48) {
                        val ang = k * Math.PI * 2 / 48
                        if (whiteAt(f, ex + ox + rad * cos(ang), ey + oy + rad * sin(ang))) hit++
                    }
                    val sc = hit / 48.0
                    if (sc > bestRing) { bestRing = sc; rx = ex + ox; ry = ey + oy }
                }
                ox += 1.0
            }
            oy += 1.0
        }
        // الاتجاه الدقيق: مركز الخط الأبيض عرضياً على طوله كله، ثم ملاءمة خط مستقيم يمر بمركز البيضاء.
        // (الخط عرضه عدة بكسلات، فأخذ أول زاوية «بيضاء» يعطي انحرافاً؛ المركز هو الصحيح)
        var angle = fineA
        run {
            var sw = 0.0; var swr = 0.0; var swo = 0.0; var swrr = 0.0; var swro = 0.0
            var rr = R * 1.6
            val stopR = end - R * 1.3
            while (rr < stopR) {
                var cnt = 0; var sum = 0.0
                for (o10 in -40..40) {
                    val o = o10 / 10.0
                    if (whiteAt(f, cue.x + rr * ca + o * nx, cue.y + rr * sa + o * ny)) { cnt++; sum += o }
                }
                // عرض الخط الحقيقي بضعة بكسلات؛ أعرض من ذلك يعني تقاطعاً مع شيء آخر فنتجاهله
                if (cnt in 6..60) {
                    val off = sum / cnt
                    sw += 1.0; swr += rr; swo += off; swrr += rr * rr; swro += rr * off
                }
                rr += 3.0
            }
            if (sw >= 8) {
                // خط يمر بمركز البيضاء: الإزاحة = k × المسافة (بدون ثابت)
                val k = swro / swrr
                angle = fineA + kotlin.math.atan(k)
            }
        }
        // الدائرة الشبحية (إن وجدت): مركزها على امتداد الخط؛ نستخدمها للتحقق ولتحسين نقطة النهاية
        if (bestRing >= 0.55) {
            val d = hypot(rx - cue.x, ry - cue.y)
            if (d > R * 2.5) {
                val ringAngle = atan2(ry - cue.y, rx - cue.x)
                if (abs(angDiff(ringAngle, angle)) < Math.toRadians(0.6)) {
                    // متوسط مرجّح: الحلقة البعيدة دقيقة جداً في الزاوية
                    val wRing = min(1.0, d / (R * 20))
                    angle += angDiff(ringAngle, angle) * 0.5 * wRing
                    ex = rx; ey = ry
                }
            }
        }
        return SeenAim(angle, ex, ey, hypot(ex - cue.x, ey - cue.y), fineS)
    }

    private fun angDiff(a: Double, b: Double): Double {
        var d = a - b
        while (d > Math.PI) d -= 2 * Math.PI
        while (d < -Math.PI) d += 2 * Math.PI
        return d
    }

    /** تحليل إطار كامل. geomHint: آخر معايرة ناجحة (تُعاد المعايرة إن تغيرت الطاولة). */
    fun analyze(f: RgbFrame, geomHint: TableGeom?): Scene? {
        val g = geomHint ?: calibrate(f) ?: return null
        val balls = detectBalls(f, g)
        // البيضاء: الكرة البيضاء التي يخرج منها خط تصويب اللعبة. نجرب أكثر 3 كرات بياضاً ونختار أقوى خط،
        // فلا تخدعنا أي دائرة بيضاء أخرى مرسومة على الطاولة.
        val whites = balls.filter { it.white >= 0.45 }.sortedByDescending { it.white }.take(3)
        var cue: SeenBall? = whites.firstOrNull()
        var aim: SeenAim? = null
        for (c in whites) {
            val a = detectAim(f, g, c) ?: continue
            if (aim == null || a.quality > aim.quality) { aim = a; cue = c }
        }
        return Scene(g, balls, cue, aim)
    }
}

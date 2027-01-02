package com.example.poolaim

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * الإعلانات التي تفتحها اللعبة: هل الشاشة إعلان، وأين زر إغلاقه الذي وضعه الإعلان نفسه (✕، رمز التخطي ▷|، كلمة «إغلاق» أو «تخطي»).
 * من شكل الزر وحده، فيعمل مع أي إعلان. ما ليس زر إغلاق معروف الشكل لا يُعاد أبداً: «تثبيت» و«المزيد» و«Download» تفتح المتجر.
 * ملف Kotlin خالص بلا أي استيراد من Android.
 */
object AdEyes {
    /** CROSS وCLOSE إغلاق، SKIP تخطٍّ، KEY زر علّمه المستخدم */
    enum class Kind { CROSS, CLOSE, SKIP, KEY }
    class Button(val x: Double, val y: Double, val size: Double, val kind: Kind)

    /** الذاكرة الكبيرة تُحرَّر حين يتوقف الدخول التلقائي */
    fun release() { AdWords.release() }

    private fun luma(c: Int) = (((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8

    private fun inside(r: List<DoubleArray>, x: Double, y: Double, m: Double = 0.0): Boolean { for (o in r) if (x >= o[0] - m && x <= o[2] + m && y >= o[1] - m && y <= o[3] + m) return true; return false }

    // ---------- شريط أزرار الهاتف ----------

    /** أين شريط أزرار الهاتف الآن. اللعبة تخفيه، والإعلانات تظهره */
    enum class Bar { NONE, LEFT, RIGHT, BOTTOM }

    /** سُمك الشريط نسبة إلى ضلع الشاشة القصير: المقروء منه */
    private const val BAR = 0.105

    /**
     * ثلاث أيقونات صغيرة على خط واحد بمسافتين متساويتين حول منتصف الحافة، فوق لون واحد. ours: نوافذ شيتو، لا تُقرأ، وقد تغطي أيقونة منها
     */
    fun bar(f: RgbFrame, ours: List<DoubleArray>): Bar {
        val tall = f.h > f.w
        if (tall) return if (strip(f, ours, 2)) Bar.BOTTOM else Bar.NONE
        return if (strip(f, ours, 1)) Bar.RIGHT else if (strip(f, ours, 0)) Bar.LEFT else if (f.w < f.h * 1.7 && strip(f, ours, 2)) Bar.BOTTOM else Bar.NONE
    }

    /** side: 0 يسار، 1 يمين، 2 أسفل. a على طول الحافة، وd العمق منها */
    /** آخر أماكن مقروءة كاملة لأزرار الهاتف: الحافة، طولها، الثلاثة، وعمقها */
    @Volatile private var known: DoubleArray? = null

    private fun strip(f: RgbFrame, ours: List<DoubleArray>, side: Int): Boolean {
        val short = min(f.w, f.h); val deep = (short * BAR).toInt(); val long = if (side == 2) f.w else f.h
        val st = max(1, short / 432)
        val nd = deep / st; val na = long / st
        if (nd < 8 || na < 60) return false
        fun at(a: Int, d: Int): Int { val p = a * st; val q = d * st + 1; return when (side) { 0 -> luma(f.px[p * f.w + q]); 1 -> luma(f.px[p * f.w + f.w - 1 - q]); else -> luma(f.px[(f.h - 1 - q) * f.w + p]) } }
        fun hid(a: Int, d: Int): Boolean { val p = (a * st).toDouble(); val q = (d * st + 1).toDouble(); return when (side) { 0 -> inside(ours, q, p, 3.0); 1 -> inside(ours, f.w - 1 - q, p, 3.0); else -> inside(ours, p, f.h - 1 - q, 3.0) } }
        // لون الشريط: الأكثر تكراراً. فحص سريع أولاً
        val hist = IntArray(32); var n = 0
        for (a in 0 until na step 5) for (d in 0 until nd step 4) { hist[at(a, d) shr 3]++; n++ }
        val bin = hist.indices.maxByOrNull { hist[it] }!!
        if (hist[bin] + (if (bin > 0) hist[bin - 1] else 0) + (if (bin < 31) hist[bin + 1] else 0) < n * 0.70) return false
        val bg = bin * 8 + 4
        val map = BooleanArray(na * nd); var on = 0; var all = 0; var veil = 0
        for (a in 0 until na) for (d in 0 until nd) { if (hid(a, d)) { veil++; continue }; all++; if (abs(at(a, d) - bg) > 34) { map[a * nd + d] = true; on++ } }
        if (all < na * nd * 0.5 || on > all * 0.10) return false
        // البقع: مركزها على طول الحافة وعمقه
        val seen = BooleanArray(map.size); val stack = IntArray(map.size); val u = short.toDouble() / st
        val blobs = ArrayList<DoubleArray>()
        for (i in map.indices) if (map[i] && !seen[i]) {
            var top = 0; stack[top++] = i; seen[i] = true
            var a0 = na; var a1 = 0; var d0 = nd; var d1 = 0; var c = 0
            while (top > 0) {
                val k = stack[--top]; val a = k / nd; val d = k % nd; c++
                if (a < a0) a0 = a; if (a > a1) a1 = a; if (d < d0) d0 = d; if (d > d1) d1 = d
                for (x in -1..1) for (y in -1..1) { val p = a + x; val q = d + y; if (p in 0 until na && q in 0 until nd) { val j = p * nd + q; if (map[j] && !seen[j]) { seen[j] = true; stack[top++] = j } } }
            }
            if (c >= 4) blobs.add(doubleArrayOf((a0 + a1) / 2.0, (d0 + d1) / 2.0, (a1 - a0 + 1.0), (d1 - d0 + 1.0)))
        }
        // الأيقونة قد تكون حلقة داخلها نقطة: مركز واحد
        val icons = blobs.filter { it[2] in u * 0.018..u * 0.085 && it[3] in u * 0.018..u * 0.085 }
        val mid = na / 2.0
        fun under(a: Double, d: Double) = a in 0.0..(na - 1.0) && hid(a.roundToInt().coerceIn(0, na - 1), d.roundToInt().coerceIn(0, nd - 1))
        // مكان الأزرار معروف من صورة سابقة: يكفي واحد ظاهر إن كان الباقي تحت نوافذنا
        known?.takeIf { it[0] == side.toDouble() && it[1] == na.toDouble() }?.let { k ->
            var seenOnes = 0
            if ((2..4).all { i -> if (icons.any { abs(it[0] - k[i]) < u * 0.02 && abs(it[1] - k[5]) < u * 0.014 }) { seenOnes++; true } else under(k[i], k[5]) } && seenOnes > 0) return true
        }
        for (m in icons) {
            if (abs(m[0] - mid) > u * 0.035) continue
            for (o in icons) {
                val gap = abs(o[0] - m[0])
                if (gap < na * 0.11 || gap > na * 0.36 || abs(o[1] - m[1]) > u * 0.014) continue
                val third = 2 * m[0] - o[0]
                if (icons.any { abs(it[0] - third) < u * 0.02 && abs(it[1] - m[1]) < u * 0.014 }) { known = doubleArrayOf(side.toDouble(), na.toDouble(), o[0], m[0], third, m[1]); return true }
                // الثالثة تحت نافذة من نوافذنا
                if (under(third, m[1])) return true
            }
        }
        // الوسطى تحت نافذة من نوافذنا
        for (m in icons) for (o in icons) {
            val gap = (o[0] - m[0]) / 2
            if (gap >= na * 0.11 && gap <= na * 0.36 && abs((o[0] + m[0]) / 2 - mid) <= u * 0.035 && abs(o[1] - m[1]) <= u * 0.014 && under((o[0] + m[0]) / 2, m[1])) return true
        }
        return false
    }

    // ---------- ✕ ورمز التخطي ----------

    private class Pic(val l: ByteArray, val w: Int, val h: Int) {
        fun at(x: Int, y: Int): Int = if (x < 0 || y < 0 || x >= w || y >= h) -1000 else l[y * w + x].toInt() and 255
        fun at(x: Double, y: Double): Int = at(x.roundToInt(), y.roundToInt())
    }

    /** ذراعا ✕ على القطرين */
    private val ARM = doubleArrayOf(0.35, 0.62, 0.85)

    /**
     * ✕ نصف حجمه r ومركزه (x, y): ذراعان بلون واحد، وما بينهما وما بعدهما لون آخر كله في جهة واحدة (أفتح أو أغمق).
     * ترجع فرق اللون، أو 0
     */
    private fun cross(p: Pic, x: Int, y: Int, r: Double): Int {
        val s = p.at(x, y)
        val g = r * 0.56
        val a = p.at(x + g, y.toDouble()) - s
        if (abs(a) < 34) return 0
        val sg = if (a > 0) 1 else -1
        var least = 999
        for (k in 0..1) { val q = g + k * r * 0.24; for (i in 0..3) { val v = (when (i) { 0 -> p.at(x + q, y.toDouble()); 1 -> p.at(x - q, y.toDouble()); 2 -> p.at(x.toDouble(), y + q); else -> p.at(x.toDouble(), y - q) } - s) * sg; if (v < 34 || v > 400) return 0; if (v < least) least = v } }
        val tol = max(20, least * 42 / 100)
        for (t in ARM) { val d = t * r; for (i in 0..3) { val v = p.at(x + (if (i and 1 == 0) d else -d), y + (if (i and 2 == 0) d else -d)); if (abs(v - s) > tol) return 0 } }
        // بين الذراعين على بعد طرفيهما، ثم بعد الطرفين: ليس تقاطع خطوط طويلة
        var far = 0
        for (i in 0..7) { val u = if (i and 1 == 0) 0.34 else 0.92; val v = if (i and 1 == 0) 0.92 else 0.34; val q = p.at(x + (if (i and 2 == 0) u else -u) * r, y + (if (i and 4 == 0) v else -v) * r); if ((q - s) * sg >= least * 0.55) far++ }
        if (far < 7) return 0
        var ends = 0
        for (i in 0..3) { val d = 1.36 * r; val q = p.at(x + (if (i and 1 == 0) d else -d), y + (if (i and 2 == 0) d else -d)); if ((q - s) * sg >= least * 0.45) ends++ }
        if (ends >= 3) return least
        // ✕ يملأ دائرته وما حولها بلون ✕ نفسه: خارج الدائرة لون واحد من كل الجهات
        var round = 0
        for (i in 0..3) { val d = 1.6 * r; val q = when (i) { 0 -> p.at(x + d, y.toDouble()); 1 -> p.at(x - d, y.toDouble()); 2 -> p.at(x.toDouble(), y + d); else -> p.at(x.toDouble(), y - d) }; if ((q - s) * sg < least * 0.45) round++ }
        return if (round >= 3) least else 0
    }

    /** ▷| : عمود بلون واحد، وعلى يساره ضلعان يلتقيان عند رأس قريب منه (المثلث ممتلئ أو مفرغ). h نصف طول العمود */
    private fun skip(p: Pic, x: Int, y: Int, h: Double): Int {
        val s = p.at(x, y)
        val yy = y.toDouble(); val xx = x.toDouble()
        val a = p.at(xx + 0.46 * h, yy) - s
        if (abs(a) < 30) return 0
        val sg = if (a > 0) 1 else -1
        var least = 999
        for (t in doubleArrayOf(-0.8, -0.4, 0.0, 0.4, 0.8)) { val v = (p.at(xx + 0.46 * h, yy + t * h) - s) * sg; if (v < 30 || v > 400) return 0; if (v < least) least = v }
        val tol = max(18, least * 42 / 100)
        for (t in doubleArrayOf(-0.86, -0.45, 0.45, 0.86)) if (abs(p.at(xx, yy + t * h) - s) > tol) return 0
        // يسار العمود بعيداً عن الرأس، وفوقه وتحته
        for (t in doubleArrayOf(-0.72, 0.72)) if ((p.at(xx - 0.36 * h, yy + t * h) - s) * sg < least * 0.5) return 0
        var over = 0
        for (t in doubleArrayOf(-1.5, 1.5)) if ((p.at(xx, yy + t * h) - s) * sg >= least * 0.45) over++
        if (over < 2) return 0
        fun on(px: Double, py: Double): Boolean { for (dx in -1..1) if (abs(p.at(px + dx, py) - s) <= tol) return true; return false }
        fun off(px: Double, py: Double) = (p.at(px, py) - s) * sg >= least * 0.5
        for (gi in 0..3) for (wi in 0..3) for (hi in 0..2) {
            val tip = xx - (0.40 + 0.14 * gi) * h; val wide = (1.05 + 0.20 * wi) * h; val ht = (0.74 + 0.13 * hi) * h
            var ok = true
            for (t in doubleArrayOf(0.14, 0.38, 0.62, 0.88)) { val ex = tip - t * wide; val ey = t * ht * 0.94; if (!on(ex, yy - ey) || !on(ex, yy + ey)) { ok = false; break } }
            if (!ok) continue
            var out = 0
            for (t in doubleArrayOf(0.10, 0.34, 0.58)) { val ex = tip - t * wide; val ey = t * ht + 0.34 * h; if (off(ex, yy - ey)) out++; if (off(ex, yy + ey)) out++ }
            for (t in doubleArrayOf(-0.5, 0.0, 0.5)) if (off(tip - wide - 0.34 * h, yy + t * ht)) out++
            if (out >= 8) return least
        }
        return 0
    }

    /**
     * الأزرار المرسومة في ركني الشاشة العلويين: ✕ ثم ▷|. bar: شريط أزرار الهاتف لا يُبحث فيه. أوضحها أولاً
     */
    fun icons(f: RgbFrame, ours: List<DoubleArray>, bar: Bar): List<Button> {
        val short = min(f.w, f.h); val k = short / 864.0
        val cut = (short * 0.115).toInt()
        val x0 = if (bar == Bar.LEFT) cut else 0; val x1 = if (bar == Bar.RIGHT) f.w - cut else f.w
        val zw = (short * 0.50).toInt().coerceAtMost((x1 - x0) / 2); val zh = (short * 0.24).toInt()
        val out = ArrayList<Button>()
        for (side in 0..1) {
            val a = if (side == 0) x0 else x1 - zw
            val l = ByteArray(zw * zh)
            for (y in 0 until zh) for (x in 0 until zw) l[y * zw + x] = luma(f.px[y * f.w + a + x]).toByte()
            val p = Pic(l, zw, zh)
            val found = ArrayList<DoubleArray>()
            for (y in (7 * k).toInt() until zh - (7 * k).toInt()) for (x in (7 * k).toInt() until zw - (7 * k).toInt()) {
                var r = 7.5 * k
                while (r <= 26 * k) { val c = cross(p, x, y, r); if (c > 0) found.add(doubleArrayOf(x.toDouble(), y.toDouble(), r, c.toDouble(), 0.0)); r += max(1.0, r * 0.10) }
                r = 8.5 * k
                while (r <= 24 * k) { val c = skip(p, x, y, r); if (c > 0) found.add(doubleArrayOf(x - 0.9 * r, y.toDouble(), r, c.toDouble(), 1.0)); r += max(1.0, r * 0.10) }
            }
            // الشكل الواحد يُرى من مواضع متجاورة: متوسطها. موضع واحد لا يكفي
            val used = BooleanArray(found.size)
            for (i in found.indices.sortedByDescending { found[it][3] }) if (!used[i]) {
                val m = found[i]; var n = 0; var sx = 0.0; var sy = 0.0; var sr = 0.0
                for (j in found.indices) if (!used[j] && found[j][4] == m[4] && abs(found[j][0] - m[0]) < m[2] * 1.2 && abs(found[j][1] - m[1]) < m[2] * 1.2) { used[j] = true; n++; sx += found[j][0]; sy += found[j][1]; sr += found[j][2] }
                if (n < 2) continue
                val b = Button(a + sx / n, sy / n, 2 * sr / n, if (m[4] == 0.0) Kind.CROSS else Kind.SKIP)
                if (!inside(ours, b.x, b.y, b.size * 0.5)) out.add(b)
            }
        }
        return out.sortedBy { it.kind }
    }

    // ---------- الكل معاً ----------

    /** كل أزرار الإغلاق الظاهرة: المرسومة في الركنين، وإن لم توجد فالكلمات في أي مكان */
    fun buttons(f: RgbFrame, ours: List<DoubleArray>, bar: Bar): List<Button> {
        val out = ArrayList(icons(f, ours, bar))
        // ✕ أبيض داخل دائرة حمراء، كنوافذ اللعبة
        QueueEyes.close(f)?.let { c -> if (!inside(ours, c.x, c.y, 10.0) && out.none { abs(it.x - c.x) < 30 && abs(it.y - c.y) < 30 }) out.add(Button(c.x, c.y, 30.0, Kind.CROSS)) }
        if (out.isNotEmpty()) return out
        val cut = (min(f.w, f.h) * 0.115).toInt()
        val x0 = if (bar == Bar.LEFT) cut else 0; val x1 = (if (bar == Bar.RIGHT) f.w - cut else f.w) - 1
        for (o in AdWords.find(f, x0, x1)) {
            val w = o.word; val b = Button(w.cx, w.cy, w.h.toDouble(), if (o.kind == 1 || o.kind == 3) Kind.CLOSE else Kind.SKIP)
            // الكلمة نفسها تُقص مرتين أحياناً
            if (!inside(ours, b.x, b.y, 4.0) && out.none { abs(it.x - b.x) < 24 && abs(it.y - b.y) < 24 }) out.add(b)
        }
        return out
    }

    /**
     * شاشة «فاصل إعلاني» من اللعبة نفسها قبل الإعلان وبعده: كرة 8 سوداء صغيرة في الوسط، وتحتها شريط كتابة معتم متوسط.
     * لا تعتمد على الخلفية، فهي تتغير مع المواسم
     */
    fun breaking(f: RgbFrame): Boolean {
        if (f.w < f.h * 1.3) return false
        val u = f.h / 864.0; val cx = f.w / 2.0
        fun l(x: Double, y: Double): Int = luma(f.px[y.toInt().coerceIn(0, f.h - 1) * f.w + x.toInt().coerceIn(0, f.w - 1)])
        fun ball(cy: Double): Boolean {
            var dark = 0; var out = 0; var white = 0
            for (i in 0..15) { val t = i * Math.PI / 8; val c = kotlin.math.cos(t); val s = kotlin.math.sin(t); if (l(cx + 23 * u * c, cy + 23 * u * s) < 62) dark++; if (l(cx + 36 * u * c, cy + 36 * u * s) >= l(cx + 23 * u * c, cy + 23 * u * s) + 14) out++ }
            var y = -14.0; while (y <= 14) { var x = -14.0; while (x <= 14) { if (l(cx + x * u, cy + y * u) > 150) white++; x += 3 }; y += 3 }
            return dark >= 14 && out >= 13 && white in 6..70
        }
        if ((-3..3).none { ball((629 + it * 3) * u) }) return false
        // حافتا الشريط العليا والسفلى: أغمق من فوقه وتحته على امتداده كله، ومثله يمين الوسط ويساره
        var on = 0; var n = 0
        for (d in 20..230 step 10) for (g in intArrayOf(-1, 1)) { n++; val x = cx + g * d * u; val a = l(x, 746 * u); val b = l(x, 768 * u); if (b < a * 0.80) on++ }
        return on >= n * 0.75
    }
}

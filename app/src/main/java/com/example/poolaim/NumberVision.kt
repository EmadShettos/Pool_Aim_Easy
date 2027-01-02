package com.example.poolaim

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * قراءة المبالغ المكتوبة على شاشات اللعبة: الرصيد ورسوم الطاولات والجوائز («80 083»، «250,000»، «2.5M»، «50K»).
 *
 * اللعبة تكتب الأرقام بالأرقام الإنجليزية في كل اللغات، فالقراءة لا تعتمد على لغة اللعبة. الشكل: نفصل الحروف المضيئة عن
 * خلفيتها، ونجمعها في سطور، ثم شبكة عصبية صغيرة (NumberNet) تعرف كل حرف. سطر فيه حرف غير مفهوم يُرفض كله.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android.
 */
object NumberVision {
    /** مبلغ مقروء ومكانه في الصورة */
    class Num(val value: Long, val text: String, val x0: Int, val y0: Int, val x1: Int, val y1: Int, val sure: Float) {
        val cx: Double get() = (x0 + x1) / 2.0
        val cy: Double get() = (y0 + y1) / 2.0
        val h: Int get() = y1 - y0 + 1
        override fun toString() = "$text@(${cx.toInt()},${cy.toInt()})h$h"
    }

    const val SIDE = 16
    const val FEATURES = SIDE * SIDE
    /** ترتيب فئات الشبكة. X = ليس رقماً */
    const val CLASSES = "0123456789KMBX"

    class Box(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val area: Int) {
        val w: Int get() = x1 - x0 + 1
        val h: Int get() = y1 - y0 + 1
    }
    /** سطر: حروفه من اليسار، وأي فراغ فيه نقطة أو فاصلة بعد الحرف رقم i */
    class Line(val glyphs: List<Box>, val dotAfter: BooleanArray, val map: ByteArray)

    /** ثلاث صور رمادية: الإضاءة (كتابة صفراء أو بيضاء على داكن)، وأقل الألوان (بيضاء على زر ملون)، ومقلوب الإضاءة (داكنة على فاتح) */
    private fun gray(f: RgbFrame, kind: Int, out: ByteArray) {
        for (i in 0 until f.w * f.h) {
            val c = f.px[i]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            out[i] = when (kind) {
                0 -> (r * 77 + g * 151 + b * 28) shr 8
                1 -> min(r, min(g, b))
                else -> 255 - ((r * 77 + g * 151 + b * 28) shr 8)
            }.toByte()
        }
    }

    // ذاكرة العمل تُستخدم من جديد في كل قراءة (نحو 15 ميجابايت)، فالقراءة على خيط واحد فقط (خيط الرؤية)
    private const val CAP = 200_000
    private val maps = arrayOfNulls<ByteArray>(3)
    private var total = IntArray(0)
    private val runs = arrayOfNulls<IntArray>(4)
    private fun run(i: Int): IntArray = runs[i] ?: IntArray(CAP).also { runs[i] = it }

    /** تفريغ ذاكرة العمل حين يتوقف الدخول التلقائي */
    fun release() { maps.fill(null); total = IntArray(0); runs.fill(null) }

    /** الحروف المضيئة عن محيطها، مجمعة في سطور */
    fun lines(f: RgbFrame, kind: Int): List<Line> {
        val w = f.w; val h = f.h
        val g = maps[kind]?.takeIf { it.size == w * h } ?: ByteArray(w * h).also { maps[kind] = it }
        gray(f, kind, g)
        // متوسط المحيط بجدول تراكمي
        if (total.size != (w + 1) * (h + 1)) total = IntArray((w + 1) * (h + 1))
        val sum = total
        for (y in 0 until h) {
            var row = 0; val a = (y + 1) * (w + 1); val p = y * (w + 1)
            for (x in 0 until w) { row += g[y * w + x].toInt() and 255; sum[a + x + 1] = sum[p + x + 1] + row }
        }
        val rad = max(8, h / 36)
        // مقاطع أفقية مضيئة، ثم وصلها في مساحات
        val rx0 = run(0); val rx1 = run(1); val ry = run(2); val par = run(3); var n = 0
        fun find(a: Int): Int { var k = a; while (par[k] != k) { par[k] = par[par[k]]; k = par[k] }; return k }
        var prevA = 0; var prevB = 0
        for (y in 0 until h) {
            val curA = n
            val y0 = max(0, y - rad); val y1 = min(h, y + rad + 1)
            var x = 0; var s = -1
            while (x <= w) {
                val on = x < w && run {
                    val v = g[y * w + x].toInt() and 255
                    if (v < 70) false else {
                        val x0 = max(0, x - rad); val x1 = min(w, x + rad + 1)
                        val t = sum[y1 * (w + 1) + x1] - sum[y0 * (w + 1) + x1] - sum[y1 * (w + 1) + x0] + sum[y0 * (w + 1) + x0]
                        (v - 22) * (y1 - y0) * (x1 - x0) > t
                    }
                }
                if (on) { if (s < 0) s = x } else if (s >= 0) {
                    if (n < CAP) { rx0[n] = s; rx1[n] = x - 1; ry[n] = y; par[n] = n; n++ }
                    s = -1
                }
                x++
            }
            // التلامس المائل وصل أيضاً
            var i = prevA; var j = curA
            while (i < prevB && j < n) {
                if (rx0[i] <= rx1[j] + 1 && rx0[j] <= rx1[i] + 1) { val a = find(i); val b = find(j); if (a != b) par[max(a, b)] = min(a, b) }
                if (rx1[i] < rx1[j]) i++ else j++
            }
            prevA = curA; prevB = n
        }
        val bx0 = IntArray(n) { Int.MAX_VALUE }; val bx1 = IntArray(n); val by0 = IntArray(n) { Int.MAX_VALUE }; val by1 = IntArray(n); val ar = IntArray(n)
        for (i in 0 until n) {
            val r = find(i)
            bx0[r] = min(bx0[r], rx0[i]); bx1[r] = max(bx1[r], rx1[i]); by0[r] = min(by0[r], ry[i]); by1[r] = max(by1[r], ry[i]); ar[r] += rx1[i] - rx0[i] + 1
        }
        val minH = max(8, (h * 0.0115).toInt()); val maxH = (h * 0.085).toInt()
        val big = ArrayList<Box>(); val small = ArrayList<Box>()
        for (i in 0 until n) {
            if (par[i] != i) continue
            val b = Box(bx0[i], by0[i], bx1[i], by1[i], ar[i])
            if (b.h in minH..maxH && b.w <= b.h * 1.45 && b.w >= b.h * 0.13 && b.area >= b.w * b.h * 0.16) {
                // «08» ملتصقتان بعرض حرف M: نفصلهما إن انفصلتا بوضوح
                val parts = if (b.w > b.h * 0.95) split(g, w, b) else null
                if (parts != null) big.addAll(parts) else big.add(b)
            } else if (b.h in minH..maxH && b.w > b.h * 1.45 && b.w < b.h * 14) {
                val parts = split(g, w, b)
                if (parts != null) big.addAll(parts) else if (b.w <= b.h * 3.2) big.add(b)
            }
            else if (b.h < minH && b.w < minH && b.h >= 2 && b.w >= 2) small.add(b)
        }
        big.sortBy { it.x0 }
        val used = BooleanArray(big.size)
        val out = ArrayList<Line>()
        for (i in big.indices) {
            if (used[i]) continue
            val l = arrayListOf(big[i]); used[i] = true
            var last = big[i]; var k = i + 1
            while (k < big.size) {
                val b = big[k]
                if (b.x0 - last.x1 > last.h * 0.95) break
                val hh = max(b.h, last.h)
                if (!used[k] && b.x0 > last.x0 + last.w / 2 && b.x0 - last.x1 >= -hh * 0.12 && min(b.h, last.h) >= hh * 0.78 &&
                    abs((b.y0 + b.y1) - (last.y0 + last.y1)) <= hh * 0.28 && l.size < 16) { l.add(b); used[k] = true; last = b }
                k++
            }
            val dots = BooleanArray(l.size)
            for (q in 0 until l.size - 1) {
                val a = l[q]; val b = l[q + 1]
                dots[q] = small.any { it.x0 > a.x1 - a.h * 0.1 && it.x1 < b.x0 + a.h * 0.1 && it.h <= a.h * 0.5 && it.h >= a.h * 0.08 && it.y1 >= a.y1 - a.h * 0.22 && it.y1 <= a.y1 + a.h * 0.3 }
            }
            out.add(Line(l, dots, g))
        }
        return out
    }

    /**
     * أرقام صغيرة يلمس بعضها بعضاً (الرصيد مكتوب بارتفاع 12 بكسلاً): نعيد الفصل داخل المساحة بحد أعلى فأعلى.
     * null إن لم تنفصل إلى حروف متقاربة الارتفاع
     */
    private fun split(g: ByteArray, w: Int, b: Box): List<Box>? {
        var lo = 255; var hi = 0
        for (y in b.y0..b.y1) for (x in b.x0..b.x1) { val v = g[y * w + x].toInt() and 255; if (v < lo) lo = v; if (v > hi) hi = v }
        if (hi - lo < 50) return null
        for (t in floatArrayOf(0.5f, 0.62f, 0.74f, 0.84f)) {
            val cut = lo + (hi - lo) * t
            // أعمدة بلا أي بكسل فوق الحد تفصل بين الحروف
            val out = ArrayList<Box>()
            var s = -1
            for (x in b.x0..b.x1 + 1) {
                var on = false
                if (x <= b.x1) for (y in b.y0..b.y1) if ((g[y * w + x].toInt() and 255) > cut) { on = true; break }
                if (on) { if (s < 0) s = x } else if (s >= 0) {
                    var y0 = b.y1; var y1 = b.y0; var n = 0
                    for (y in b.y0..b.y1) for (q in s until x) if ((g[y * w + q].toInt() and 255) > cut) { if (y < y0) y0 = y; if (y > y1) y1 = y; n++ }
                    out.add(Box(s, y0, x - 1, y1, n)); s = -1
                }
            }
            val tall = out.filter { it.h >= b.h * 0.72 }
            if (tall.size >= 2 && tall.all { it.w <= it.h * 1.35 && it.w >= it.h * 0.13 } && out.all { it.h >= b.h * 0.72 || it.h <= b.h * 0.45 }) {
                // ما زال فيها ملتصقتان: نجرب حداً أعلى
                if (t < 0.84f && tall.any { it.w > it.h * 0.98 }) continue
                return tall
            }
        }
        return null
    }

    /** «44» يلمس خطها الأفقي ما بعدها بسطوع كامل: نقطع عند أعتم عمود قرب الموضع المتوقع لكل رقم. القطع الخاطئ لا تفهمه الشبكة فيُرفض */
    private fun valley(g: ByteArray, w: Int, b: Box): List<Box>? {
        val n = (b.w / (b.h * 0.74)).roundToInt()
        if (n !in 2..4 || b.w < b.h * 1.1) return null
        val step = b.w.toDouble() / n
        val cuts = IntArray(n + 1); cuts[0] = b.x0; cuts[n] = b.x1 + 1
        for (i in 1 until n) {
            var best = Int.MAX_VALUE; val mid = b.x0 + step * i
            for (x in (mid - step * 0.28).toInt()..(mid + step * 0.28).toInt()) {
                var t = 0; for (y in b.y0..b.y1) t += g[y * w + x].toInt() and 255
                if (t < best) { best = t; cuts[i] = x }
            }
        }
        return List(n) { Box(cuts[it], b.y0, cuts[it + 1] - 1, b.y1, b.area / n) }.takeIf { l -> l.all { it.w >= b.h * 0.13 } }
    }

    /** الحرف في مربع 16×16 بنسبته الأصلية، من 0 (خلفية) إلى 1 (مضيء) */
    fun features(map: ByteArray, w: Int, b: Box, out: FloatArray) {
        var lo = 255; var hi = 0
        for (y in b.y0..b.y1) for (x in b.x0..b.x1) { val v = map[y * w + x].toInt() and 255; if (v < lo) lo = v; if (v > hi) hi = v }
        val span = max(1, hi - lo).toFloat()
        val s = b.h.toFloat() / SIDE
        val cols = min(SIDE.toFloat(), b.w / s)
        val sx = b.w / cols
        val off = (SIDE - cols) / 2f
        out.fill(0f)
        for (r in 0 until SIDE) {
            val ya = b.y0 + r * s; val yb = ya + s
            for (c in 0 until SIDE) {
                // تقاطع عمود الشبكة مع عرض الحرف
                val ca = max(c.toFloat(), off); val cb = min(c + 1f, off + cols)
                if (cb <= ca) continue
                val xa = b.x0 + (ca - off) * sx; val xb = b.x0 + (cb - off) * sx
                var t = 0f; var n = 0f
                var y = ya.toInt()
                while (y < yb && y <= b.y1) {
                    val wy = min(yb, y + 1f) - max(ya, y.toFloat())
                    var x = xa.toInt()
                    while (x < xb && x <= b.x1) {
                        val k = wy * (min(xb, x + 1f) - max(xa, x.toFloat()))
                        if (k > 0f) { t += k * ((map[y * w + x].toInt() and 255) - lo); n += k }
                        x++
                    }
                    y++
                }
                if (n > 0f) out[r * SIDE + c] = t / n / span * (cb - ca)
            }
        }
    }

    private const val MIN_ONE = 0.55f
    private const val MIN_MEAN = 0.80f

    /** كل المبالغ الواضحة في الصورة */
    fun read(f: RgbFrame): List<Num> {
        val out = ArrayList<Num>()
        val feat = FloatArray(FEATURES); val p = FloatArray(CLASSES.length)
        for (kind in 0..2) for (l0 in lines(f, kind)) {
            fun know(b: Box): Int {
                features(l0.map, f.w, b, feat); NumberNet.run(feat, p)
                var k = 0; for (q in p.indices) if (p[q] > p[k]) k = q
                return k
            }
            val bs = ArrayList<Box>(); val ds = ArrayList<Boolean>(); val cl = ArrayList<Char>(); val pl = ArrayList<Float>()
            for (i in l0.glyphs.indices) {
                val b = l0.glyphs[i]; val k = know(b); val pk = p[k]
                val c = if (pk < MIN_ONE) 'X' else CLASSES[k]
                // رقمان ملتصقان: يُقبل القطع فقط إن فهمت الشبكة كل جزء بوضوح
                val parts = if (b.w >= b.h * 1.1 && (c == 'X' || b.w > b.h * 1.35)) valley(l0.map, f.w, b) else null
                val read = parts?.map { q -> val j = know(q); if (p[j] >= 0.85f && j < 10) CLASSES[j] to p[j] else null }
                if (read != null && read.all { it != null }) for (j in parts.indices) { bs.add(parts[j]); ds.add(j == parts.size - 1 && l0.dotAfter[i]); cl.add(read[j]!!.first); pl.add(read[j]!!.second) }
                else { bs.add(b); ds.add(l0.dotAfter[i]); cl.add(c); pl.add(pk) }
            }
            val n = bs.size; val l = Line(bs, ds.toBooleanArray(), l0.map); val cs = cl.toCharArray(); val ps = pl.toFloatArray()
            // أيقونة العملة أو إطار بعيد عن الرقم يُقص. حرف غير مفهوم ملاصق له من الارتفاع نفسه = جزء من المبلغ لم نفهمه: يُرفض كله
            fun glued(a: Int, b: Int): Boolean {
                // العملة بجوار الرقم: دائرة ممتلئة
                val x = l.glyphs[a]
                if (cs[a] == 'X' && x.w > x.h * 0.85 && x.area > x.w * x.h * 0.66) return false
                val p1 = l.glyphs[a]; val p2 = l.glyphs[b]; val hh = max(p1.h, p2.h)
                return p2.x0 - p1.x1 < hh * 0.62f && min(p1.h, p2.h) > hh * 0.84f
            }
            var i = 0
            while (i < n) {
                if (cs[i] == 'X') { i++; continue }
                var j = i; while (j + 1 < n && cs[j + 1] != 'X') j++
                if ((i == 0 || !glued(i - 1, i)) && (j == n - 1 || !glued(j, j + 1)) && !lost(l, f.w, i, j, cs[j] in "KMB")) parse(l, cs, ps, i, j)?.let { add(out, it) }
                i = j + 1
            }
        }
        return out
    }

    /** حرف مقروء ومكانه. X = رسم غير مفهوم */
    class Glyph(val c: Char, val x: Double, val y: Double)

    /** كل الحروف المضيئة في الصورة كما فُهمت، بلا تجميع في مبالغ */
    fun glyphs(f: RgbFrame): List<Glyph> {
        val feat = FloatArray(FEATURES); val p = FloatArray(CLASSES.length); val out = ArrayList<Glyph>()
        for (l in lines(f, 0)) for (b in l.glyphs) {
            features(l.map, f.w, b, feat); NumberNet.run(feat, p)
            var k = 0; for (q in p.indices) if (p[q] > p[k]) k = q
            out.add(Glyph(if (p[k] >= 0.85f) CLASSES[k] else 'X', (b.x0 + b.x1) / 2.0, (b.y0 + b.y1) / 2.0))
        }
        return out
    }

    /** ثلاثة أرقام متتالية فأكثر داخل المستطيل: مبلغ أو سعر («250,000»، «18.99»). «1 ضد 1» ليس منها */
    fun priced(f: RgbFrame, x0: Double, y0: Double, x1: Double, y1: Double): Boolean {
        val feat = FloatArray(FEATURES); val p = FloatArray(CLASSES.length)
        for (kind in 0..2) for (l in lines(f, kind)) {
            var run = 0
            for (b in l.glyphs) {
                if (b.x1 < x0 || b.x0 > x1 || b.y1 < y0 || b.y0 > y1) { run = 0; continue }
                features(l.map, f.w, b, feat); NumberNet.run(feat, p)
                var k = 0; for (q in p.indices) if (p[q] > p[k]) k = q
                if (k < 10 && p[k] >= 0.85f) { if (++run >= 3) return true } else run = 0
            }
        }
        return false
    }

    /**
     * هل بجوار المبلغ خط قائم بسطوع أرقامه لم يدخل في القراءة؟ («15K» ضاع منها الـ1، أو «200M» ضاع منها الـM)
     * المبلغ الناقص أخطر من عدم القراءة: يُرفض، ويُقرأ في صورة تالية
     */
    private fun lost(l: Line, w: Int, a: Int, b: Int, unit: Boolean): Boolean {
        val first = l.glyphs[a]; val last = l.glyphs[b]
        // بعد K وM وB لا يأتي شيء
        for (side in 0..(if (unit) 0 else 1)) {
            val g = if (side == 0) first else last
            var lo = 255; var hi = 0
            for (y in g.y0..g.y1) for (x in g.x0..g.x1) { val v = l.map[y * w + x].toInt() and 255; if (v < lo) lo = v; if (v > hi) hi = v }
            val cut = lo + (hi - lo) * 0.60
            val reach = (g.h * 1.1).toInt()
            fun share(x: Int): Double { var n = 0; for (y in g.y0..g.y1) if ((l.map[y * w + x].toInt() and 255) > cut) n++; return n.toDouble() / g.h }
            val dir = if (side == 0) -1 else 1
            // طرف الحرف نفسه قد يمتد عموداً: نبدأ البحث بعد أول عمود داكن
            var far = false
            for (d in 1..reach) {
                val x = if (side == 0) g.x0 - d else g.x1 + d
                if (x < 0 || x >= w) break
                val t = share(x)
                if (!far) { if (t < 0.25) far = true; continue }
                if (t < 0.15) continue
                // كتلة بجوار المبلغ: أيقونة العملة عريضة ممتلئة. غير ذلك، وفيها خط قائم = رقم أو حرف لم يُقرأ
                var wide = 0; var fill = 0.0; var tall = 0.0; var q = x
                while (q in 0 until w && wide < g.h * 1.6) { val m = share(q); if (m < 0.10) break; wide++; fill += m; tall = max(tall, m); q += dir }
                if (tall < 0.62) continue
                // يمتد فوق السطر أو تحته: إطار أو أيقونة أو رسمة، لا حرف من المبلغ
                if (beyond(l.map, w, g, x, wide, dir, cut)) break
                if (!(wide > g.h * 0.85 && fill / wide >= 0.66)) return true
                break
            }
        }
        return false
    }

    private fun beyond(map: ByteArray, w: Int, g: Box, from: Int, wide: Int, dir: Int, cut: Double): Boolean {
        val h = map.size / w; val a = max(1, (g.h * 0.08f).roundToInt()); val z = max(a + 1, (g.h * 0.20f).roundToInt())
        for (i in 0 until wide) {
            val x = from + i * dir
            if (x !in 0 until w) break
            var up = 0; var dn = 0
            for (k in a..z) {
                if (g.y0 - k >= 0 && (map[(g.y0 - k) * w + x].toInt() and 255) > cut) up++
                if (g.y1 + k < h && (map[(g.y1 + k) * w + x].toInt() and 255) > cut) dn++
            }
            if (up == z - a + 1 || dn == z - a + 1) return true
        }
        return false
    }

    /** المبلغ نفسه قد يُقرأ من أكثر من صورة رمادية: تبقى الأوضح. قراءتان مختلفتان للمكان نفسه: لا نثق بأي منهما إلا بفرق كبير */
    private fun add(out: ArrayList<Num>, a: Num) {
        val it = out.iterator()
        while (it.hasNext()) {
            val b = it.next()
            if (min(a.x1, b.x1) - max(a.x0, b.x0) <= 0 || min(a.y1, b.y1) - max(a.y0, b.y0) <= 0) continue
            // الأطول (كل المبلغ) أولى من جزء منه
            val better = if (a.text.length != b.text.length) a.text.length > b.text.length else a.sure > b.sure
            if (!better) return
            it.remove()
        }
        out.add(a)
    }

    private fun parse(l: Line, cs: CharArray, ps: FloatArray, a: Int, b: Int): Num? {
        var mean = 0f
        val sb = StringBuilder()
        var x1 = 0; var y0 = Int.MAX_VALUE; var y1 = 0
        val unit = cs[b] in "KMB"
        // بين الأرقام نقطة أو فاصلة أو فراغ واسع. «1» نحيف فحوله فراغ أصلاً
        fun dot(i: Int) = l.dotAfter[i]
        fun gap(i: Int): Float {
            val g = l.glyphs[i]
            return (l.glyphs[i + 1].x0 - g.x1).toFloat() / g.h - (if (cs[i] == '1') 0.13f else 0f) - (if (cs[i + 1] == '1') 0.13f else 0f)
        }
        for (i in a..b) {
            val g = l.glyphs[i]; val c = cs[i]
            if (c in "KMB" && i != b) return null
            sb.append(c); mean += ps[i]
            x1 = max(x1, g.x1); y0 = min(y0, g.y0); y1 = max(y1, g.y1)
        }
        mean /= (b - a + 1)
        if (mean < MIN_MEAN) return null
        var t = sb.toString()
        if (unit) {
            // مع حرف: نقطة واحدة هي الكسر
            val at = (a until b).filter { dot(it) }
            if (at.size > 1 || (a until b - 1).any { !dot(it) && gap(it) > 0.36f }) return null
            if (at.size == 1) t = t.substring(0, at[0] - a + 1) + "." + t.substring(at[0] - a + 1)
        } else {
            // بلا حرف: كل الفواصل ألوف، ومكانها معروف: كل ثلاثة أرقام من اليمين. فاصل في غير مكانه = رقم ناقص أو رقمان متجاوران
            val place = (a until b).filter { (b - it) % 3 == 0 }
            if ((a until b).any { it !in place && (dot(it) || gap(it) > 0.36f) }) return null
            val marked = place.count { dot(it) || gap(it) > 0.36f }
            if (marked > 0) {
                // الفاصلة قد تلتصق بالرقم الذي قبلها («4.») فيبدو أعرض من أي رقم
                if (place.any { !dot(it) && gap(it) < 0.14f && l.glyphs[it].w < l.glyphs[it].h * 0.85f }) return null
                for (i in place.reversed()) t = t.substring(0, i - a + 1) + " " + t.substring(i - a + 1)
            }
        }
        val v = TableQueue.amount(t) ?: return null
        return Num(v, t, l.glyphs[a].x0, y0, x1, y1, mean)
    }
}

/** شبكة صغيرة بطبقة خفية واحدة. الأوزان تُدرَّب خارج التطبيق (spin-tools/queue) على أشكال الأرقام في مئات الخطوط */
object NumberNet {
    private val w1: FloatArray; private val b1: FloatArray; private val w2: FloatArray; private val b2: FloatArray
    private const val IN = NumberVision.FEATURES
    private val OUT = NumberVision.CLASSES.length
    private val hid: Int

    init {
        val raw = decode(NumberWeights.DATA)
        hid = NumberWeights.HIDDEN
        fun part(from: Int, n: Int, scale: Float) = FloatArray(n) { raw[from + it] * scale }
        var at = 0
        w1 = part(at, IN * hid, NumberWeights.S_W1); at += IN * hid
        b1 = part(at, hid, NumberWeights.S_B1); at += hid
        w2 = part(at, hid * OUT, NumberWeights.S_W2); at += hid * OUT
        b2 = part(at, OUT, NumberWeights.S_B2)
    }

    /** كل وزن بايت واحد مكتوب بخانتين ست عشريتين */
    private fun decode(s: String): ByteArray = ByteArray(s.length / 2) { ((Character.digit(s[2 * it], 16) shl 4) or Character.digit(s[2 * it + 1], 16)).toByte() }

    fun run(x: FloatArray, out: FloatArray) {
        val h = FloatArray(hid)
        for (j in 0 until hid) { var s = b1[j]; val o = j * IN; for (i in 0 until IN) s += w1[o + i] * x[i]; h[j] = if (s > 0f) s else 0f }
        var mx = -1e9f
        for (k in 0 until OUT) { var s = b2[k]; val o = k * hid; for (j in 0 until hid) s += w2[o + j] * h[j]; out[k] = s; if (s > mx) mx = s }
        var t = 0f
        for (k in 0 until OUT) { out[k] = exp(out[k] - mx); t += out[k] }
        for (k in 0 until OUT) out[k] /= t
    }
}

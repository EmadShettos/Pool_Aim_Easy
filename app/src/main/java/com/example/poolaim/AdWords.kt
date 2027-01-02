package com.example.poolaim

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * كلمات إغلاق الإعلان: «إغلاق»، «تخطي»، Close، Skip، بأي خط وعلى أي زر. تُقص كل كلمة من الصورة وتُعرض على شبكة صغيرة (AdWeights).
 * ملف Kotlin خالص بلا أي استيراد من Android.
 */
object AdWords {
    const val W = 40
    const val H = 16
    /** كلمة مقصوصة: حدودها، وهل هي فاتحة على غامق */
    class Word(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val light: Boolean) { val w get() = x1 - x0 + 1; val h get() = y1 - y0 + 1; val cx get() = (x0 + x1) / 2.0; val cy get() = (y0 + y1) / 2.0 }

    private var lum = ByteArray(0)
    private var sum = IntArray(0)
    private var lw = 0
    private var lh = 0

    fun release() { lum = ByteArray(0); sum = IntArray(0); net = null }

    private fun prepare(f: RgbFrame) {
        val n = f.w * f.h; lw = f.w; lh = f.h
        if (lum.size != n) { lum = ByteArray(n); sum = IntArray((f.w + 1) * (f.h + 1)) }
        val s = f.w + 1
        for (y in 0 until f.h) {
            var run = 0; val o = y * f.w
            for (x in 0 until f.w) { val c = f.px[o + x]; val v = (((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8; lum[o + x] = v.toByte(); run += v; sum[(y + 1) * s + x + 1] = sum[y * s + x + 1] + run }
        }
    }

    private fun mean(x0: Int, y0: Int, x1: Int, y1: Int): Int { val s = lw + 1; return (sum[(y1 + 1) * s + x1 + 1] - sum[y0 * s + x1 + 1] - sum[(y1 + 1) * s + x0] + sum[y0 * s + x0]) / ((x1 - x0 + 1) * (y1 - y0 + 1)) }

    /** كل ما يشبه كلمة قصيرة في المستطيل (x0..x1, y0..y1) */
    fun words(f: RgbFrame, x0: Int = 0, y0: Int = 0, x1: Int = f.w - 1, y1: Int = f.h - 1): List<Word> {
        prepare(f)
        val out = ArrayList<Word>()
        val k = min(f.w, f.h) / 864.0
        // نافذتان: واسعة للخط العريض، وضيقة لزر صغير حوله لون بعيد عن لونه
        for (r in SCALES) for (light in listOf(true, false)) group(rings(parts(light, r, x0, y0, x1, y1)), k, light, out)
        return out
    }

    /** القطع المتصلة الأفتح (أو الأغمق) مما حولها */
    private fun parts(light: Boolean, r: IntArray, ax: Int, ay: Int, zx: Int, zy: Int): List<IntArray> {
        val k = min(lw, lh) / 864.0; val rx = (r[0] * k).toInt(); val ry = (r[1] * k).toInt(); val cut = 24
        val par = ArrayList<Int>(); val box = ArrayList<IntArray>()
        fun find(i: Int): Int { var a = i; while (par[a] != a) { par[a] = par[par[a]]; a = par[a] }; return a }
        fun join(i: Int, j: Int): Int { val a = find(i); val b = find(j); if (a == b) return a; val p = box[a]; val q = box[b]; p[0] = min(p[0], q[0]); p[1] = min(p[1], q[1]); p[2] = max(p[2], q[2]); p[3] = max(p[3], q[3]); p[4] += q[4]; par[b] = a; return a }
        var prev = IntArray(3 * (lw / 2 + 2)); var cur = IntArray(prev.size); var np = 0
        for (y in ay..zy) {
            var nc = 0; var x = ax; val o = y * lw; val t = max(0, y - ry); val b = min(lh - 1, y + ry)
            var start = -1
            while (x <= zx + 1) {
                val on = x <= zx && run { val m = mean(max(0, x - rx), t, min(lw - 1, x + rx), b); val v = lum[o + x].toInt() and 255; if (light) v - m >= cut else m - v >= cut }
                if (on) { if (start < 0) start = x } else if (start >= 0) {
                    val e = x - 1; var id = -1
                    var i = 0
                    while (i < np) { if (prev[i * 3] > e + 1) break; if (prev[i * 3 + 1] >= start - 1) id = if (id < 0) find(prev[i * 3 + 2]) else join(id, prev[i * 3 + 2]); i++ }
                    if (id < 0) { id = par.size; par.add(id); box.add(intArrayOf(start, y, e, y, 0)) }
                    val p = box[id]; if (start < p[0]) p[0] = start; if (e > p[2]) p[2] = e; p[3] = max(p[3], y); p[1] = min(p[1], y); p[4] += e - start + 1
                    cur[nc * 3] = start; cur[nc * 3 + 1] = e; cur[nc * 3 + 2] = id; nc++
                    start = -1
                }
                x++
            }
            val s = prev; prev = cur; cur = s; np = nc
        }
        val out = ArrayList<IntArray>()
        for (i in par.indices) if (par[i] == i) { val p = box[i]; val w = p[2] - p[0] + 1; val h = p[3] - p[1] + 1; if (p[4] >= 4 * k && h <= 64 * k && w <= 190 * k && (h >= 3 || w >= 3)) out.add(p) }
        return out
    }

    private val SCALES = arrayOf(intArrayOf(30, 18), intArrayOf(11, 8))

    /** إطار الزر يحيط بالحروف: يُحذف، وإلا صار هو والكلمة قطعة واحدة */
    private fun rings(l: List<IntArray>): List<IntArray> {
        if (l.size > 6000) return emptyList()
        val s = l.sortedBy { it[0] }; val out = ArrayList<IntArray>()
        for (i in s.indices) {
            val a = s[i]; val w = a[2] - a[0] + 1; val h = a[3] - a[1] + 1
            var n = 0
            if (w >= 24 && h >= 14 && a[4] < w * h * 0.5) { var j = i + 1; while (j < s.size && s[j][0] < a[2] && n < 2) { val b = s[j]; if (b[2] < a[2] && b[1] > a[1] && b[3] < a[3]) { val bw = b[2] - b[0] + 1; val bh = b[3] - b[1] + 1; if (bh >= h * 0.35 && bw >= w * 0.40) n = 2 else if (bh >= h * 0.28) n++ }; j++ } }
            if (n < 2) out.add(a)
        }
        return out
    }

    /** الحروف المتجاورة على سطر واحد كلمة، ثم نقطها وهمزاتها */
    private fun group(l: List<IntArray>, k: Double, light: Boolean, out: ArrayList<Word>) {
        val s = l.sortedBy { it[0] }; val par = IntArray(s.size) { it }
        fun find(i: Int): Int { var a = i; while (par[a] != a) { par[a] = par[par[a]]; a = par[a] }; return a }
        fun tall(p: IntArray) = p[3] - p[1] + 1
        val least = 6 * k
        for (i in s.indices) {
            val a = s[i]; val ha = tall(a); if (ha < least) continue
            var j = i + 1
            while (j < s.size && s[j][0] - a[2] <= 20 * k) {
                val b = s[j]; val hb = tall(b); val big = max(ha, hb); val low = min(ha, hb)
                // ارتفاعان متقاربان، وأغلب القصير بمحاذاة الطويل
                if (low >= least && low >= big * 0.42 && b[0] - a[2] <= big * 0.30 + 1 && min(a[3], b[3]) - max(a[1], b[1]) + 1 >= low * 0.5) { val p = find(i); val q = find(j); if (p != q) par[q] = p }
                j++
            }
        }
        val g = HashMap<Int, IntArray>()
        for (i in s.indices) if (tall(s[i]) >= least) { val p = s[i]; val e = g.getOrPut(find(i)) { intArrayOf(99999, 99999, -1, -1, 0, 0) }; e[0] = min(e[0], p[0]); e[1] = min(e[1], p[1]); e[2] = max(e[2], p[2]); e[3] = max(e[3], p[3]); e[4]++; e[5] += p[4] }
        for (m in g.values) {
            val w0 = m[2] - m[0] + 1; val h0 = m[3] - m[1] + 1
            if (h0 < 9 * k || h0 > 60 * k || w0 < h0 || w0 > h0 * 6.5 || m[4] > 12) continue
            val e = m.copyOf(); var dots = 0
            for (p in s) {
                if (p[0] > m[2]) break
                val h = tall(p); val w = p[2] - p[0] + 1
                if (p[0] < m[0] - 1 || p[2] > m[2] + 1 || h >= h0 * 0.45 || w > h0 * 0.8) continue
                if (p[1] >= m[1] && p[3] <= m[3]) { dots++; continue }
                if (p[3] < m[1] - h0 * 0.40 || p[1] > m[3] + h0 * 0.40) continue
                dots++; e[1] = min(e[1], p[1]); e[3] = max(e[3], p[3]); e[5] += p[4]
            }
            val w = e[2] - e[0] + 1; val h = e[3] - e[1] + 1
            if (h < 11 * k || h > 62 * k || w < h * 1.15 || w > h * 5.2 || e[4] + dots < 2 || dots > 8) continue
            val fill = e[5].toDouble() / (w * h); if (fill < 0.10 || fill > 0.66) continue
            out.add(Word(e[0], e[1], e[2], e[3], light))
        }
    }

    /** صورة الكلمة للشبكة: 40×16، الخلفية 0 والكتابة 1، ثم نسبة عرضها إلى ارتفاعها */
    fun features(o: Word, x: FloatArray) {
        val ix = o.w / W.toDouble(); val iy = o.h / H.toDouble()
        var lo = 255f; var hi = 0f
        for (j in 0 until H) for (i in 0 until W) {
            val a = (o.x0 + i * ix).toInt(); val b = max(a, (o.x0 + (i + 1) * ix).toInt() - 1).coerceAtMost(lw - 1); val c = (o.y0 + j * iy).toInt(); val d = max(c, (o.y0 + (j + 1) * iy).toInt() - 1).coerceAtMost(lh - 1)
            var v = mean(a, c, b, d).toFloat(); if (!o.light) v = 255 - v
            x[j * W + i] = v; if (v < lo) lo = v; if (v > hi) hi = v
        }
        val s = max(8f, hi - lo)
        for (i in 0 until W * H) x[i] = (x[i] - lo) / s
        x[W * H] = (o.w.toFloat() / o.h / 5f).coerceAtMost(1f)
    }

    private var net: Net? = null

    private class Net {
        val n = W * H + 1; val h = AdWeights.HIDDEN; val c = AdWeights.CLASSES
        private val raw = AdWeights.DATA.let { s -> ByteArray(s.length / 2) { ((Character.digit(s[2 * it], 16) shl 4) or Character.digit(s[2 * it + 1], 16)).toByte() } }
        private fun part(from: Int, n: Int, scale: Float) = FloatArray(n) { raw[from + it] * scale }
        private val w1 = part(0, h * n, AdWeights.S_W1); private val b1 = part(h * n, h, AdWeights.S_B1)
        private val w2 = part(h * n + h, c * h, AdWeights.S_W2); private val b2 = part(h * n + h + c * h, c, AdWeights.S_B2)
        private val y = FloatArray(h)
        fun run(x: FloatArray, out: FloatArray) {
            for (i in 0 until h) { var s = b1[i]; for (k in 0 until n) s += w1[i * n + k] * x[k]; y[i] = if (s > 0) s else 0f }
            var top = -1e9f
            for (i in 0 until c) { var s = b2[i]; for (k in 0 until h) s += w2[i * h + k] * y[k]; out[i] = s; if (s > top) top = s }
            var sum = 0f
            for (i in 0 until c) { out[i] = kotlin.math.exp((out[i] - top).toDouble()).toFloat(); sum += out[i] }
            for (i in 0 until c) out[i] /= sum
        }
    }

    /** الفئات: 0 غير ذلك، 1 Close، 2 Skip، 3 إغلاق، 4 تخطي */
    class Found(val word: Word, val kind: Int, val sure: Float)

    fun find(f: RgbFrame, x0: Int, x1: Int, min: Float = 0.97f): List<Found> {
        val n = net ?: Net().also { net = it }
        val x = FloatArray(W * H + 1); val p = FloatArray(n.c); val out = ArrayList<Found>()
        for (o in words(f, x0, 0, x1, f.h - 1)) { features(o, x); n.run(x, p); var b = 0; for (i in 1 until n.c) if (p[i] > p[b]) b = i; if (b > 0 && p[b] >= min) out.add(Found(o, b, p[b])) }
        return out.sortedByDescending { it.sure }
    }
}

package com.example.poolaim

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * أزرار تعلمها شيتو من لمسة واحدة من المستخدم: «اللعب 1 ضد 1»، «متابعة»، إغلاق عرض...
 * لكل زر صورة صغيرة لمكانه. يُضغط فقط حين تظهر الصورة نفسها في المكان نفسه.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android.
 */
class ScreenMemory {
    /** x وy نسبة من الشاشة. nine: تعلمناه والقسم المختار «9 كرات» (زر القسم يختلف). pic: 24×24 لوناً */
    class Key(val x: Double, val y: Double, val nine: Boolean, val pic: ByteArray)

    val keys = ArrayList<Key>()

    companion object {
        private const val N = 24
        /** نصف عرض الصورة نسبة إلى ارتفاع الشاشة */
        private const val HALF = 0.050
        const val MAX_KEYS = 40
        private const val MIN_LIKE = 0.90

        private fun grab(f: RgbFrame, cx: Double, cy: Double): ByteArray {
            val out = ByteArray(N * N * 3)
            val half = HALF * f.h; val s = 2 * half / N
            for (j in 0 until N) for (i in 0 until N) {
                // متوسط أربع نقاط في كل خلية
                var r = 0; var g = 0; var b = 0
                for (q in 0..3) {
                    val x = (cx - half + (i + 0.25 + 0.5 * (q and 1)) * s).toInt().coerceIn(0, f.w - 1)
                    val y = (cy - half + (j + 0.25 + 0.5 * (q shr 1)) * s).toInt().coerceIn(0, f.h - 1)
                    val c = f.px[y * f.w + x]; r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255
                }
                val o = (j * N + i) * 3
                out[o] = (r / 4).toByte(); out[o + 1] = (g / 4).toByte(); out[o + 2] = (b / 4).toByte()
            }
            return out
        }

        /** تشابه الشكل (ارتباط الإضاءة) مشروطاً بقرب الألوان. 1 = مطابق */
        private fun like(a: ByteArray, b: ByteArray): Double {
            val n = N * N
            var ma = 0.0; var mb = 0.0; var d = 0.0
            val la = DoubleArray(n); val lb = DoubleArray(n)
            for (i in 0 until n) {
                var x = 0.0; var y = 0.0
                for (k in 0..2) { val p = a[i * 3 + k].toInt() and 255; val q = b[i * 3 + k].toInt() and 255; x += p; y += q; d += abs(p - q) }
                la[i] = x; lb[i] = y; ma += x; mb += y
            }
            d /= n * 3
            if (d > 26) return 0.0
            ma /= n; mb /= n
            var sab = 0.0; var saa = 0.0; var sbb = 0.0
            for (i in 0 until n) { val p = la[i] - ma; val q = lb[i] - mb; sab += p * q; saa += p * p; sbb += q * q }
            if (saa < 1 || sbb < 1) return 0.0
            return sab / sqrt(saa * sbb)
        }

        /** تفاوت الإضاءة في الصورة: مكان فارغ أو متدرج بلا شكل لا يصلح علامة */
        private fun busy(a: ByteArray): Double {
            val n = N * N; val l = DoubleArray(n) { i -> ((a[i * 3].toInt() and 255) + (a[i * 3 + 1].toInt() and 255) + (a[i * 3 + 2].toInt() and 255)) / 3.0 }
            val m = l.average(); var s = 0.0
            for (v in l) s += (v - m) * (v - m)
            return sqrt(s / n)
        }
    }

    /** الزر الذي لمسه المستخدم (بكسلات الصورة). false = المكان فارغ فلا يُميَّز */
    fun learn(f: RgbFrame, x: Double, y: Double, nine: Boolean): Boolean {
        val pic = grab(f, x, y)
        if (busy(pic) < 12.0) return false
        val k = Key(x / f.w, y / f.h, nine, pic)
        // الزر نفسه بشكل جديد (اللعبة غيّرت صورته): القديم يُستبدل
        keys.removeAll { it.nine == nine && hypot((it.x - k.x) * f.w, (it.y - k.y) * f.h) < HALF * f.h && like(it.pic, pic) > 0.6 }
        keys.add(k)
        while (keys.size > MAX_KEYS) keys.removeAt(0)
        return true
    }

    /** زر نعرفه ظاهر الآن: مكانه في الصورة. الأحدث تعلماً أولاً */
    fun find(f: RgbFrame, nine: Boolean): TableQueue.Spot? {
        for (i in keys.indices.reversed()) {
            val k = keys[i]
            if (k.nine != nine) continue
            val x = k.x * f.w; val y = k.y * f.h
            var best = 0.0
            val d = f.h * 0.004
            for (dy in -1..1) for (dx in -1..1) best = max(best, like(k.pic, grab(f, x + dx * d, y + dy * d)))
            if (best >= MIN_LIKE) return TableQueue.Spot(x, y)
        }
        return null
    }

    fun save(): String = keys.joinToString("\n") { k ->
        "${k.x};${k.y};${if (k.nine) 1 else 0};" + buildString(k.pic.size * 2) { for (b in k.pic) { val v = b.toInt() and 255; append("0123456789abcdef"[v shr 4]); append("0123456789abcdef"[v and 15]) } }
    }

    fun load(s: String) {
        keys.clear()
        for (l in s.split('\n')) {
            val p = l.split(';')
            if (p.size != 4 || p[3].length != N * N * 6) continue
            val x = p[0].toDoubleOrNull() ?: continue; val y = p[1].toDoubleOrNull() ?: continue
            if (x !in 0.0..1.0 || y !in 0.0..1.0) continue
            keys.add(Key(x, y, p[2] == "1", ByteArray(N * N * 3) { ((Character.digit(p[3][2 * it], 16) shl 4) or Character.digit(p[3][2 * it + 1], 16)).toByte() }))
        }
        while (keys.size > MAX_KEYS) keys.removeAt(0)
    }
}

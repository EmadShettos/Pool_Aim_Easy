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

        /** إضاءة الصورة الصغيرة حول النقطة */
        fun gray(f: RgbFrame, x: Double, y: Double): IntArray { val p = grab(f, x, y); return IntArray(N * N) { i -> ((p[i * 3].toInt() and 255) + (p[i * 3 + 1].toInt() and 255) + (p[i * 3 + 2].toInt() and 255)) / 3 } }

        /** كلمة «تأكيد» على الزر الأخضر كما في نافذة رهان اللعبة */
        private const val CONFIRM = "4f4f4f4f504f4f4f4f4f4f504f4f4f4f4f4f50504f4f4f4f504f4f4f4f4f50504f4f4f4f4f5050504f4f4f4f5050504f5050504f4f4f505050504f4f4f505050504f4e4f505050504e4e4e4e4e4e4e4e4e4e4e4e4e51525252524749555353534d4d4d4d4d4d4d4d4d4d4d4d4e545454506aaa92535453524d4d4d4d4d4d4d4d4d4d4d4d4e545554458b756c4e4a4b4c4d4d4e4e4e4e4e4e4e4e4e4e57504158729db89c534a484c4d4d50535555555554535456505398cfa164ac6b535051604c4c4f525657575756565675adcdb25c4041bf3f549c8fae4c4c4d4d4f55555555564ca89054463e434bc144547257494c4c548e415656565657499dcd773d4a4a49c04d504246554d4d52b84b5b5c5b5951494f69b1c6504949b74a4f3d9f8e4f4d47bb6c535356535d464b4d4ba99b484c973c4e3d84ab4e4b4594ad625e665ebf594b4e4e2fab53508d454a3e4f976c6f7291ee66394e9fd68d575963c69c544a7b6f344fa36fafc6c5be8ba8d4bd8e6dbfd3cdc4ab414444549ac2b6975b393839393b38333439435356493a3a3f403f3e3a333749533c3c3c3d3e3c36625eaa9a574f494a49494a49474f4b4d4d3c3c3c3c3c3e386f5e5f56514c49494949494949494949493d3d3d3d3d3f3834353c41484542424242424242424242423d3d3d3d3d3f3c3a3a404143413f3f3f3f3f3f3f3f3f3f3f434343434343434343434343434343434343434343434343434343434343434343434343434343434343434343434343414141414141414141414141414141414141414141414141"

        /** الزر الأخضر هو زر «تأكيد» المعروف (كتابته نفسها)، لا زر اشتراك أو شراء بالشكل نفسه */
        fun isConfirm(f: RgbFrame, x: Double, y: Double): Boolean {
            val t = DoubleArray(N * N) { ((Character.digit(CONFIRM[2 * it], 16) shl 4) or Character.digit(CONFIRM[2 * it + 1], 16)).toDouble() }
            val mt = t.average()
            var best = 0.0; val d = f.h * 0.004
            for (dy in -2..2) for (dx in -2..2) {
                val g = gray(f, x + dx * d, y + dy * d); val mg = g.average()
                var ab = 0.0; var aa = 0.0; var bb = 0.0
                for (i in t.indices) { val p = t[i] - mt; val q = g[i] - mg; ab += p * q; aa += p * p; bb += q * q }
                if (bb > 1) best = max(best, ab / sqrt(aa * bb))
            }
            return best >= 0.88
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

package com.example.poolaim

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * قراءة «قائمة العصيان» في اللعبة: العصا التي أمامها «قيد الاستخدام» وخانات خصائصها الأربع
 * (قوة الضربة، التصويب، التدوير، الوقت).
 *
 * لا نقرأ أي كلام، فتعمل بكل لغات اللعبة: العصا المستخدمة زرّها رمادي بنفسجي هادئ، وباقي العصيان زرّها أزرق (استخدام)
 * أو أخضر (شراء). والخانة المضاءة خضراء، أو بنفسجية (بونص اللعبة، وتزيد القوة فعلاً)؛ والصفراء معاينة للترقية لا تُحسب.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android. يقرأ الصورة فقط ولا يلمس اللعبة.
 */
object CueMenu {
    /** العصا المستخدمة: عدد الخانات المضاءة (مع البنفسجي)، وكم منها بنفسجي في القوة والتدوير */
    class Cue(val power: Int, val aim: Int, val spin: Int, val time: Int, val powerBonus: Int, val spinBonus: Int, val y: Int) {
        fun same(o: Cue?) = o != null && power == o.power && aim == o.aim && spin == o.spin && time == o.time
        override fun toString() = "power $power (+$powerBonus) aim $aim spin $spin (+$spinBonus) time $time"
    }

    /** المسافات نسبة إلى ارتفاع الصورة (الواجهة تتناسب معه) */
    private const val PITCH = 0.01229
    private const val BAR_H = 0.0259
    private const val BAR_GAP = 0.0341

    private const val OFF = 0; private const val GREEN = 1; private const val PURPLE = 2; private const val YELLOW = 3

    private fun light(c: Int): Int {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        if (g >= 150 && r <= 120 && b <= 120 && g - r >= 70) return GREEN
        if (b >= 165 && r in 105..215 && g <= 135 && b - g >= 70 && r - g >= 22) return PURPLE
        if (r >= 160 && g >= 160 && b <= 120) return YELLOW
        return OFF
    }

    /** خلفية القائمة: رمادي داكن مائل للزرقة في معظم الشاشة تحت الشريط العلوي. فحص رخيص قبل أي بحث */
    fun looksOpen(f: RgbFrame): Boolean {
        var n = 0; var ok = 0
        for (j in 0 until 12) for (i in 0 until 20) {
            val x = ((i + 0.5) / 20 * f.w).toInt(); val y = ((0.24 + 0.74 * (j + 0.5) / 12) * f.h).toInt()
            if (x !in 0 until f.w || y !in 0 until f.h) continue
            val c = f.px[y * f.w + x]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            n++
            if (r in 40..95 && abs(r - g) <= 6 && b - g in 6..26) ok++
        }
        return n > 0 && ok * 100 >= n * 45
    }

    private class Row(val x0: Double, val cells: IntArray)

    /**
     * صف خانات عند هذا السطر: عشر خانات متساوية المسافات، كل واحدة أفتح من الفراغين حولها (أو مضاءة).
     * نقارن بالفراغ المجاور لا بلون ثابت، فلا يهم تفاوت الألوان بين الهواتف
     */
    private fun rowAt(f: RgbFrame, y: Int, from: Int = -1): Row? {
        val p = PITCH * f.h
        val base = y * f.w
        // الخضرة تكفي للرمادي (الخلفية مائلة للزرقة)، والمضاءة أعلى ما يمكن
        fun v(x: Double): Int {
            val i = x.roundToInt()
            if (i !in 1 until f.w - 1) return 0
            val c = f.px[base + i]
            return if (light(c) != OFF) 255 else ((f.px[base + i - 1] shr 8) and 255) + ((c shr 8) and 255) + ((f.px[base + i + 1] shr 8) and 255)
        }
        // أظلم نقطة في الفراغ بين خانتين (عرضه بكسلان أو ثلاثة في الشاشات الصغيرة)
        fun dark(x: Double): Int {
            val i = x.roundToInt()
            if (i !in 1 until f.w - 1) return 0
            return 3 * min((f.px[base + i - 1] shr 8) and 255, min((f.px[base + i] shr 8) and 255, (f.px[base + i + 1] shr 8) and 255))
        }
        fun lit(x: Double): Int { val i = x.roundToInt(); return if (i in 0 until f.w) light(f.px[base + i]) else OFF }
        val a = if (from >= 0) from - 1 else (f.w * 0.35).toInt()
        val b = if (from >= 0) from + 1 else (f.w * 0.95 - p * 9).toInt()
        var best: Row? = null; var bestQ = 0
        for (x in a..b) {
            val x0 = x.toDouble()
            var q = 0; var bad = 0
            val kind = IntArray(14)
            for (i in 0 until 10) {
                val c = x0 + i * p
                kind[i] = lit(c)
                val m = if (kind[i] != OFF) 400 else v(c)
                // الفراغ: أظلم نقطة قرب منتصف المسافة
                val d = if (kind[i] != OFF) 60 else m - max(dark(c - p / 2), dark(c + p / 2))
                if (d < 15) { bad++; if (bad > 1 || i == 0 || i == 9) { bad = 9; break } }
                // مساحة خضراء متصلة (زر الشراء) ليست خانات: بين كل خضراوين فراغ أظلم
                if (i > 0 && kind[i] == GREEN && kind[i - 1] == GREEN && dark(c - p / 2) > 3 * 215) { bad = 9; break }
                q += min(d, 60)
            }
            if (bad > 1 || q <= bestQ || (bad == 1 && q < 200)) continue
            // قبل الأولى خلفية لا خانة: وإلا بدأنا من الثانية ونقص العدد واحداً
            if (lit(x0 - p) != OFF || abs(v(x0) - v(x0 - p)) < 12 && lit(x0) == OFF) continue
            fun rank(k: Int) = when (k) { GREEN -> 0; PURPLE -> 1; YELLOW -> 2; else -> 3 }
            // المضاءة متصلة من البداية: خضراء ثم بنفسجية ثم صفراء ثم فارغة
            if ((1 until 10).any { rank(kind[it]) < rank(kind[it - 1]) }) continue
            var n = 10
            // أكثر من عشر خانات مضاءة
            while (n < 14 && kind[n - 1] != OFF && lit(x0 + n * p) != OFF) { kind[n] = lit(x0 + n * p); n++ }
            best = Row(x0, kind.copyOf(n)); bestQ = q
        }
        return best
    }

    private class Bar(val y: Double, val x0: Double, val x1: Double, val green: Int, val purple: Int)

    /** كل الأشرطة الظاهرة، من أعلى لأسفل */
    private fun bars(f: RgbFrame): List<Bar> {
        val out = ArrayList<Bar>()
        val need = BAR_H * f.h * 0.6
        var y = (f.h * 0.15).toInt()
        val step = max(2, (BAR_H * f.h / 8).roundToInt())
        while (y < f.h) {
            val r = rowAt(f, y)
            if (r == null) { y += step; continue }
            val lit = r.cells.count { it == GREEN } * 20 + r.cells.count { it == PURPLE }
            fun like(q: Row?) = q != null && q.cells.count { it == GREEN } * 20 + q.cells.count { it == PURPLE } == lit
            var a = y; var b = y
            while (a > 0 && like(rowAt(f, a - 1, r.x0.toInt()))) a--
            while (b < f.h - 1 && like(rowAt(f, b + 1, r.x0.toInt()))) b++
            if (b - a + 1 >= need && b - a + 1 <= BAR_H * f.h * 1.35) out.add(Bar((a + b) / 2.0, r.x0, r.x0 + PITCH * f.h * 9, lit / 20, lit % 20))
            y = b + step
        }
        return out
    }

    /** زر «قيد الاستخدام»: مساحة رمادية بنفسجية أفتح من خلفية الصف، فوق الكلام وتحته */
    private fun inUse(f: RgbFrame, barEnd: Double, yTop: Double): Boolean {
        for (dy in doubleArrayOf(0.0115, 0.0820)) {
            val y = (yTop + dy * f.h).roundToInt()
            if (y !in 0 until f.h) return false
            val xa = (barEnd + 0.03 * f.h).toInt(); val xb = min(f.w - 1, (barEnd + 0.50 * f.h).toInt())
            var run = 0; var best = 0
            for (x in xa..xb) {
                val c = f.px[y * f.w + x]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                if (r in 90..135 && abs(r - g) <= 12 && b - g in 14..46) { run++; if (run > best) best = run } else run = 0
            }
            if (best < 0.15 * f.h) return false
        }
        return true
    }

    /** العصا المستخدمة الآن، أو null إن لم تكن القائمة مفتوحة أو لم تظهر العصا المستخدمة كاملة فيها */
    fun read(f: RgbFrame): Cue? {
        if (!looksOpen(f)) return null
        val bs = bars(f)
        val gap = BAR_GAP * f.h
        fun next(a: Bar, b: Bar) = abs(b.y - a.y - gap) <= gap * 0.15 && abs(a.x0 - b.x0) <= PITCH * f.h * 0.4
        var found: Cue? = null
        var i = 0
        while (i + 3 < bs.size) {
            // أربعة أشرطة متتالية بالضبط = عصا كاملة (المقطوعة عند حافة القائمة تُترك)
            if (next(bs[i], bs[i + 1]) && next(bs[i + 1], bs[i + 2]) && next(bs[i + 2], bs[i + 3])) {
                if (inUse(f, bs[i].x1, bs[i].y)) {
                    if (found != null) return null
                    val p = bs[i]; val a = bs[i + 1]; val s = bs[i + 2]; val t = bs[i + 3]
                    found = Cue(p.green + p.purple, a.green + a.purple, s.green + s.purple, t.green + t.purple, p.purple, s.purple, p.y.roundToInt())
                }
                i += 4
            } else i++
        }
        return found
    }
}

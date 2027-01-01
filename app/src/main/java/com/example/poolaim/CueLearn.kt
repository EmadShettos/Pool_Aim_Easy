package com.example.poolaim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * الوضع «تلقائي»: معرفة قوة العصا من الضربة الأولى أو الثانية.
 *
 * بعد كل ضربة نعرف مواضع الكرات قبلها وبعد وقوفها. نعيد حساب الضربة نفسها بكل قوة ممكنة (عدد خانات «قوة الضربة»
 * في اللعبة)، والصحيحة هي التي توقف الكرات حيث وقفت فعلاً. أدق بكثير من قياس سرعة البيضاء في أول نصف ثانية، الذي
 * يخطئ بعدة درجات مع السحب الخفيف؛ وتبقى السرعة دليلاً مساعداً مع السحب القوي فقط.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android. لا يغيّر الفيزياء: يختار القوة التي تُعطى لها فقط.
 */
class CueLearn {
    companion object {
        /** خانات القوة الممكنة: 10 في اللعبة + 3 زيادة بنفسجية */
        const val MAX_BARS = 13
        /** خطأ القراءة الطبيعي للتصويب (راديان) وللسحب: نسمح به قبل الحكم على قوة بالخطأ */
        private const val EPS_A = 0.03 * PI / 180
        private const val EPS_P = 0.002
        /** أقصى ما تضيفه ضربة واحدة ضد أي قوة (بقطر الكرة): ضربة شاذة لا تحكم وحدها */
        private const val CAP = 1.5
        private const val BALL_CAP = 1.5

        /** فرق مواضع الوقوف (بقطر الكرة) بين ما حُسب وما حدث، بلا اعتماد على تمييز البيضاء بعد الضربة */
        private fun miss(s: ShotCheck.Shot, p: PoolPhysics.Prediction): Double {
            val d = 2 * PoolPhysics.BALL_R
            val n = s.endXs.size
            class Pair3(val d: Double, val b: Int, val k: Int)
            val al = ArrayList<Pair3>()
            var left = 0
            for (b in p.paths) {
                if (b.pocket >= 0) continue
                left++
                for (k in 0 until n) {
                    val q = hypot(b.endX - s.endXs[k], b.endY - s.endYs[k]) / d
                    if (q < BALL_CAP) al.add(Pair3(q, b.index, k))
                }
            }
            al.sortBy { it.d }
            val ub = HashSet<Int>(); val uk = HashSet<Int>()
            var sum = 0.0
            for (x in al) if (x.b !in ub && x.k !in uk) { ub.add(x.b); uk.add(x.k); sum += x.d }
            return sum + BALL_CAP * max(left - ub.size, n - uk.size)
        }

        /** كلفة كل عدد خانات لهذه الضربة (بقطر الكرة). null = لا تصلح للحكم */
        fun costs(s: ShotCheck.Shot): DoubleArray? {
            val n = s.xs.size
            if (s.rack != 0 || n == 0 || s.cue !in 0 until n || s.endXs.isEmpty() || s.pull < 0.12) return null
            // كرات كثيرة اختفت: قراءة ناقصة (نافذة أو رسالة فوق الطاولة)
            if (s.endXs.size < n - 4 || s.endXs.size > n) return null
            return DoubleArray(MAX_BARS + 1) { b ->
                val pw = PoolPhysics.barPower(b)
                var best = Double.MAX_VALUE
                for (j in 0 until 5) {
                    val a = s.angle + (if (j == 1) EPS_A else if (j == 2) -EPS_A else 0.0)
                    val pl = if (s.pull >= 0.995) s.pull else s.pull + (if (j == 3) EPS_P else if (j == 4) -EPS_P else 0.0)
                    if (j >= 3 && s.pull >= 0.995) break
                    val m = miss(s, PoolPhysics.simulateAll(s.xs, s.ys, s.cue, cos(a), sin(a), PoolPhysics.shotSpeedFromPullPower(pw, pl), s.spinTop, s.spinSide))
                    if (m < best) best = m
                }
                // سرعة البيضاء المقاسة: موثوقة مع السحب القوي فقط
                if (!s.measured.isNaN() && s.pull >= 0.52) best += min(0.5, abs(s.measured - pw) / 60.0)
                best
            }
        }
    }

    /** آخر الضربات الصالحة: كلفة كل قوة فوق أفضلها */
    private val recent = ArrayList<DoubleArray>()
    /** ضربات متتالية تخالف القوة المعروفة */
    private val against = ArrayList<DoubleArray>()

    /** عدد الخانات المعروف الآن (-1 = لم يُعرف بعد) */
    var bars = -1
        private set
    /** معروف من قائمة العصيان (لا من الضربات) */
    var fromMenu = false
        private set
    /** عدد الضربات التي بُني عليها المعروف الآن */
    val shots: Int get() = recent.size
    /** ثابت: فرق واضح عن كل القوى الأخرى */
    var sure = false
        private set

    fun clear() { recent.clear(); against.clear(); bars = -1; fromMenu = false; sure = false }

    /** العصا من القائمة: مكتوبة وواضحة، فتُقفل عليها. لا تغيّرها أي ضربة، بل قراءة جديدة من القائمة فقط */
    fun menu(b: Int) {
        recent.clear(); against.clear()
        bars = b.coerceIn(0, MAX_BARS); fromMenu = true; sure = true
    }

    /** قيمة محفوظة من جلسة سابقة: تُستخدم حتى تُعرف من جديد */
    fun restore(b: Int) { recent.clear(); against.clear(); bars = b.coerceIn(0, MAX_BARS); fromMenu = false; sure = false }

    private fun sum(l: List<DoubleArray>) = DoubleArray(MAX_BARS + 1) { b -> l.sumOf { it[b] } }
    private fun bestOf(c: DoubleArray): Int { var k = 0; for (i in c.indices) if (c[i] < c[k]) k = i; return k }
    /** فرق الأفضل عن أقرب منافس ليس جاره المباشر */
    private fun gap(c: DoubleArray, k: Int): Double { var m = Double.MAX_VALUE; for (i in c.indices) if (abs(i - k) > 1 && c[i] < m) m = c[i]; return m - c[k] }

    /** ضربة جديدة. true = تغيّر عدد الخانات المعروف */
    fun add(raw: DoubleArray): Boolean {
        if (fromMenu) return false
        val k0 = bestOf(raw); val lo = raw[k0]
        // لا قوة تفسّر الضربة: قراءة خاطئة أو ضربة شديدة الحساسية
        if (lo > 1.2) return false
        val c = DoubleArray(raw.size) { min(CAP, raw[it] - lo) }
        // كل القوى سواء (ضربة قصيرة أو كرة ملاصقة): لا معلومة فيها
        if (c.maxOrNull()!! < 0.35) return false
        val old = bars
        if (sure) {
            if (c[bars] < 0.45) {
                // ضربة خفيفة لا تفرّق بين القوتين لا تمسح دليل ما قبلها؛ التي تؤيد المعروف بوضوح تمسحه
                if (against.isNotEmpty() && c[bestOf(sum(against))] - c[bars] > 0.15) against.clear()
                recent.add(c); if (recent.size > 6) recent.removeAt(0)
                return refine(old)
            }
            against.add(c)
            if (against.size < 2) return false
            if (against.size > 3) against.removeAt(0)
            val t = sum(against); val k = bestOf(t)
            if (gap(t, k) < 0.6 || t[bars] - t[k] < 1.0) return false
            recent.clear(); recent.addAll(against); against.clear()
            bars = k
            return bars != old
        }
        recent.add(c); if (recent.size > 6) recent.removeAt(0)
        val t = sum(recent); val k = bestOf(t); val g = gap(t, k)
        if (g < 0.35) return false
        bars = k
        sure = g >= 0.9 && recent.size >= 2
        return bars != old
    }

    /** معروفة من الضربات: جار أوضح يصححها */
    private fun refine(old: Int): Boolean {
        if (recent.size < 3) return false
        val t = sum(recent); val k = bestOf(t)
        if (k == bars || t[bars] - t[k] < 0.25) return false
        bars = k
        return bars != old
    }
}

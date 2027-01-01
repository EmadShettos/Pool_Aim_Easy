package com.example.poolaim

import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * فحص الدقة (نسخة التجربة فقط): يقارن ما توقّعه التطبيق بمكان وقوف الكرات فعلاً، ويقول سبب الفرق المحتمل.
 * يقرأ فقط: لا يغيّر قوة ولا فيزياء ولا خطوطاً، ولا يرسل شيئاً. الحساب خارج خيط الرؤية.
 */
object ShotCheck {
    /** ضربة واحدة بوحدات الطاولة: المواضع والمدخلات لحظة الإفلات، ثم المواضع بعد وقوف الكرات */
    class Shot(
        val xs: DoubleArray, val ys: DoubleArray, val cue: Int, val angle: Double, val pull: Double, val pullSure: Boolean,
        val spinTop: Double, val spinSide: Double, val spinLevel: Int, val power: Double
    ) {
        /** قوة العصا كما قيست من حركة البيضاء نفسها، أو NaN */
        var measured = Double.NaN
        /** ضربة البداية: 8 أو 9 أو 10 كرات، و0 لغيرها. extra: مواضع كرات المثلث من أنظف القراءات */
        var rack = 0
        var extra = ""
        var endXs = DoubleArray(0)
        var endYs = DoubleArray(0)
        /** البيضاء في مواضع النهاية، أو -1 */
        var endCue = -1
        fun with(pull: Double, sure: Boolean) = Shot(xs, ys, cue, angle, pull, sure, spinTop, spinSide, spinLevel, power).also { it.rack = rack; it.extra = extra }
    }

    /** نتيجة ضربة. الأبعاد بقطر الكرة، والمنحنيات: الخطأ لكل قيمة مجرّبة (وحدات الطاولة) */
    class Row(val shot: Shot, val whiteOff: Double, val ballsOff: Double, val judged: Int, val base: Double,
              val byPower: DoubleArray, val byAngle: DoubleArray, val bySpin: DoubleArray)

    enum class Cause { FEW, FINE, POWER, ANGLE, SPIN, UNKNOWN }
    class Verdict(val cause: Cause, val value: Double, val before: Double, val after: Double, val used: Int)

    private val POWERS = DoubleArray(53) { 640.0 + 5 * it }
    private val ANGLES = DoubleArray(41) { -1.0 + 0.05 * it }
    /** مستويات التدوير 0..13 إن استُعمل التدوير؛ وإلا تدوير لم يقرأه التطبيق (أمامي، خلفي، يمين، يسار) */
    private const val SPINS = 14
    private const val CAP = 25.0
    private const val BALL = 2 * PoolPhysics.BALL_R

    private fun spun(s: Shot) = hypot(s.spinTop, s.spinSide) > 0.05

    private fun sim(s: Shot, power: Double, degrees: Double, spin: Int): PoolPhysics.Prediction {
        var t = s.spinTop; var d = s.spinSide
        if (spin >= 0) {
            if (spun(s)) { val k = PoolPhysics.spinStrength(spin) / PoolPhysics.spinStrength(s.spinLevel); t *= k; d *= k }
            else { val k = 0.2 + 0.2 * (spin / 4); when (spin % 4) { 0 -> t += k; 1 -> t -= k; 2 -> d += k; else -> d -= k } }
        }
        val a = s.angle + Math.toRadians(degrees)
        return PoolPhysics.simulateAll(s.xs.copyOf(), s.ys.copyOf(), s.cue, cos(a), sin(a), PoolPhysics.shotSpeedFromPullPower(power, s.pull), t, d)
    }

    fun judge(s: Shot): Row {
        // ضربة البداية تُسجَّل بنوعها وأرقامها فقط: آخر مساراتها لا يُعرف من الشاشة، فلا يُحكم بها
        if (s.rack > 0) return Row(s, Double.NaN, Double.NaN, 0, 0.0, DoubleArray(POWERS.size), DoubleArray(ANGLES.size), DoubleArray(SPINS))
        val n = s.xs.size
        val base = sim(s, s.power, 0.0, -1)
        fun byIndex(p: PoolPhysics.Prediction): Array<PoolPhysics.BallPath?> { val a = arrayOfNulls<PoolPhysics.BallPath>(n); for (b in p.paths) if (b.index in 0 until n) a[b.index] = b; return a }
        val b0 = byIndex(base)
        // نحكم بالكرات التي لا يتغير مصيرها بخطأ قراءة صغير فقط. الباقي حظ، لا يدل على سبب
        val near = listOf(byIndex(sim(s, s.power, 0.05, -1)), byIndex(sim(s, s.power, -0.05, -1)), byIndex(sim(s, s.power * 1.006, 0.0, -1)), byIndex(sim(s, s.power * 0.994, 0.0, -1)))
        val use = (0 until n).filter { i ->
            val p = b0[i] ?: return@filter false
            p.moved && near.all { q -> val o = q[i]; o != null && o.pocket == p.pocket && hypot(o.endX - p.endX, o.endY - p.endY) < 6.0 }
        }
        fun toReal(i: Int, p: PoolPhysics.BallPath): Double {
            var d = CAP
            if (i == s.cue) { if (s.endCue >= 0) d = hypot(p.endX - s.endXs[s.endCue], p.endY - s.endYs[s.endCue]) }
            else for (k in s.endXs.indices) if (k != s.endCue) d = min(d, hypot(p.endX - s.endXs[k], p.endY - s.endYs[k]))
            return min(CAP, d)
        }
        fun cost(p: PoolPhysics.Prediction): Double {
            val a = byIndex(p); var sum = 0.0; var m = 0
            for (i in use) {
                val q = a[i] ?: continue
                // كرة دخلت الجيب: يُحكم عليها بعدد الباقي على الطاولة
                if (q.pocket >= 0) { if (i == s.cue) { sum += if (s.endCue < 0) 0.0 else CAP; m++ }; continue }
                if (i == s.cue && s.endCue < 0) continue
                sum += toReal(i, q); m++
            }
            val left = a.count { it != null && it.pocket < 0 }
            return (if (m == 0) 0.0 else sum / m) + 6.0 * abs(left - s.endXs.size)
        }
        val white = b0[s.cue]?.takeIf { it.pocket < 0 && s.endCue >= 0 }?.let { hypot(it.endX - s.endXs[s.endCue], it.endY - s.endYs[s.endCue]) / BALL } ?: Double.NaN
        var worst = Double.NaN
        for (i in use) { val p = b0[i] ?: continue; if (i != s.cue && p.pocket < 0) { val d = toReal(i, p) / BALL; if (worst.isNaN() || d > worst) worst = d } }
        return Row(s, white, worst, use.size, cost(base),
            DoubleArray(POWERS.size) { cost(sim(s, POWERS[it], 0.0, -1)) },
            DoubleArray(ANGLES.size) { cost(sim(s, s.power, ANGLES[it], -1)) },
            DoubleArray(SPINS) { cost(sim(s, s.power, 0.0, it)) })
    }

    /** السبب الذي يفسر كل الضربات معاً. ضربة واحدة لا تكفي للحكم */
    fun verdict(rows: List<Row>): Verdict {
        val r = rows.filter { it.judged > 0 }
        if (r.size < 3) return Verdict(Cause.FEW, 0.0, 0.0, 0.0, r.size)
        val before = r.sumOf { it.base } / r.size
        if (before < BALL * 0.5) return Verdict(Cause.FINE, 0.0, before, before, r.size)
        fun best(pick: List<Row>, size: Int, f: (Row) -> DoubleArray): Pair<Int, Double> {
            if (pick.size < 3) return -1 to Double.MAX_VALUE
            var bi = -1; var bv = Double.MAX_VALUE
            for (k in 0 until size) { val v = pick.sumOf { f(it)[k] } / pick.size; if (v < bv) { bv = v; bi = k } }
            // الحكم بنسبة التحسن على نفس الضربات
            return bi to bv / (pick.sumOf { it.base } / pick.size) * before
        }
        val same = r.filter { it.shot.pullSure && it.shot.power == r.last().shot.power }
        val (pi, pv) = best(same, POWERS.size) { it.byPower }
        val (ai, av) = best(r, ANGLES.size) { it.byAngle }
        val sp = r.filter { spun(it.shot) }
        val (si, sv) = if (sp.size * 2 >= r.size) best(sp, SPINS) { it.bySpin } else best(r.filter { !spun(it.shot) }, SPINS) { it.bySpin }
        val after = min(pv, min(av, sv))
        if (after > before * 0.6 || before - after < 2.0) {
            // أغلب الضربات صحيحة وواحدة شاذة: حظ أو قراءة خاطئة لضربة، لا خطأ ثابت
            val mid = r.map { it.base }.sorted()[r.size / 2]
            // أقل من 5 ضربات: واحدة شاذة تكفي لإفساد الحكم، فنطلب المزيد بدل أن نقول «غير واضح»
            return Verdict(if (mid < BALL * 0.5) Cause.FINE else if (r.size < 5) Cause.FEW else Cause.UNKNOWN, 0.0, before, after, r.size)
        }
        return when (after) {
            pv -> Verdict(Cause.POWER, POWERS[pi], before, pv, r.size)
            av -> Verdict(Cause.ANGLE, ANGLES[ai], before, av, r.size)
            else -> Verdict(Cause.SPIN, if (sp.size * 2 >= r.size) si.toDouble() else -1.0, before, sv, r.size)
        }
    }

    private fun n1(v: Double) = String.format(Locale.US, "%.1f", v)

    /** مستوى العصا المقابل لسرعة مقيسة، ولو زاد عن 10 (نفس معادلة الجدول: 584 + 82·√المستوى) */
    private fun levelText(p: Double): String {
        if (p <= PoolPhysics.cueMaxPower(10) + 6) return PoolPhysics.cueLevelOf(p).toString()
        val l = (p - 584.0) / 82.0
        return String.format(Locale.US, "%.0f", l * l)
    }

    fun line(i: Int, r: Row, isAr: Boolean): String {
        if (r.shot.rack > 0) return if (isAr) "ضربة $i: كسرة ${r.shot.rack} كرات (مسجلة، لا تدخل في الحكم)" else "Shot $i: ${r.shot.rack}-ball break (recorded, not judged)"
        val w = r.whiteOff; val b = r.ballsOff
        fun far(v: Double) = if (v.isNaN()) "-" else n1(v)
        return if (isAr) "ضربة $i: البيضاء بعدت ${far(w)} كرة، وباقي الكرات ${far(b)}" + (if (r.judged == 0) " (لا تصلح للحكم)" else "")
        else "Shot $i: white off ${far(w)} balls, others ${far(b)}" + (if (r.judged == 0) " (not usable)" else "")
    }

    /** إعدادات الضربة كما كانت لحظة لعبها (قد تتغير العصا بين ضربة وأخرى) */
    private fun setup(s: Shot, isAr: Boolean): String {
        val pull = (s.pull * 100).roundToInt().toString() + "%" + (if (s.pullSure) "" else "?")
        return if (isAr) "   القوة ${levelText(s.power)}، السحب $pull، مستوى التدوير ${s.spinLevel}، " + (if (spun(s)) "بتدوير" else "بلا تدوير") + (if (s.measured.isNaN()) "" else "، القوة المقيسة ${levelText(s.measured)}")
        else "   power ${levelText(s.power)}, pull $pull, spin level ${s.spinLevel}, " + (if (spun(s)) "with spin" else "no spin") + (if (s.measured.isNaN()) "" else ", measured ${levelText(s.measured)}")
    }

    fun summary(rows: List<Row>, isAr: Boolean): String {
        val v = verdict(rows)
        return when (v.cause) {
            Cause.FEW -> { val more = if (v.used < 3) 3 - v.used else 5 - v.used; if (isAr) "محتاج ضربات كمان للحكم ($more على الأقل)" else "play at least $more more shots" }
            Cause.FINE -> if (isAr) "التنبؤ سليم (${v.used} ضربات)" else "prediction is fine (${v.used} shots)"
            Cause.POWER -> { val now = levelText(rows.last().shot.power); val real = levelText(v.value)
                if (isAr) "السبب المحتمل: القوة. المختارة $now والأقرب للحقيقة $real" else "likely cause: power. chosen $now, closest to real $real" }
            Cause.ANGLE -> if (isAr) "السبب المحتمل: قراءة الاتجاه (${n1(v.value)} درجة)" else "likely cause: aim reading (${n1(v.value)} deg)"
            Cause.SPIN -> if (isAr) (if (v.value < 0) "السبب المحتمل: تدوير لم يُقرأ" else "السبب المحتمل: مستوى التدوير، الأقرب ${v.value.toInt()}") else "likely cause: spin"
            Cause.UNKNOWN -> if (isAr) "فيه فرق، والسبب غير واضح. انسخ التقرير وابعته" else "off, cause unclear. copy the report"
        }
    }

    /** التقرير كاملاً: الملخص، ثم أرقام كل ضربة لإعادة حسابها */
    fun report(rows: List<Row>, head: String, isAr: Boolean): String {
        val o = StringBuilder(head).append('\n')
        rows.forEachIndexed { i, r -> o.append(line(i + 1, r, isAr)).append('\n').append(setup(r.shot, isAr)).append('\n') }
        o.append(summary(rows, isAr)).append('\n')
        val v = verdict(rows)
        o.append("#v1 ${v.cause} ${n1(v.value)} ${n1(v.before)}>${n1(v.after)}\n")
        fun pts(x: DoubleArray, y: DoubleArray) = x.indices.joinToString(" ") { String.format(Locale.US, "%.2f,%.2f", x[it], y[it]) }
        for (r in rows) { val s = r.shot
            if (s.rack > 0) o.append("#k${s.rack} ${s.extra}\n")
            o.append(String.format(Locale.US, "#s p%.0f m%s pull%.3f%s a%.3f t%.3f r%.3f l%d c%d e%d j%d b%.1f|", s.power, if (s.measured.isNaN()) "-" else String.format(Locale.US, "%.0f", s.measured), s.pull, if (s.pullSure) "" else "?",
                Math.toDegrees(s.angle), s.spinTop, s.spinSide, s.spinLevel, s.cue, s.endCue, r.judged, r.base)).append(pts(s.xs, s.ys)).append('|').append(pts(s.endXs, s.endYs)).append('\n') }
        return o.toString()
    }
}

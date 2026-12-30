package com.example.poolaim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * «اقتراح التصويب»: أفضل كرة وجيب واتجاه وقوة لوضع الطاولة الحالي، بقواعد 8 كرات و9 كرات (و10)، والجيب المحدد، والارتداد الإلزامي.
 *
 * يقترح فقط: اللاعب هو من يصوّب ويسحب. كل ضربة تُجرَّب في محاكاة اللعبة نفسها (PoolPhysics)، ويُفضَّل ما يتحمّل أكبر خطأ في
 * التصويب، ثم ما يترك البيضاء في موضع جيد للضربة التالية.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android، فيُختبر على الكمبيوتر بنفس الكود الذي يعمل على الهاتف.
 */
object ShotAdvisor {

    /**
     * قواعد هذه الطاولة وهذا الدور، كما تظهرها اللعبة على الشاشة.
     * nine: 0 = 8 كرات. 9 أو 10 = تُلمس أصغر كرة أولاً، وأي كرة تدخل بعدها محسوبة، وإدخال الأخيرة (9 أو 10) فوز فوري.
     * call: يجب اختيار الجيب قبل الضربة. called: الجيب المختار الآن (-1 = لم يُختر).
     * bank: الكرة لا تُحسب إلا بعد ارتداد عن وسادة لا تلامس الجيب المختار (اللعبة تضيئها بالأخضر).
     * locked: الجيب المختار لا يتغير في اللعبة، فالضربة إليه وحده.
     */
    data class Rule(val nine: Int = 0, val call: Boolean = false, val called: Int = -1, val bank: Boolean = false, val locked: Boolean = false)

    /**
     * وضع الطاولة (وحدات الطاولة). ids: رقم كل كرة (0 البيضاء، 8 السوداء، -1 غير معروف). group: مجموعة اللاعب
     * (null = لا خانات لاعبين، أي طاولة التدريب). maxV: أقصى سرعة للعصا المختارة.
     */
    class Table(
        val xs: DoubleArray, val ys: DoubleArray, val cue: Int, val ids: IntArray, val group: BallTypes.Group?,
        val maxV: Double, val spinTop: Double = 0.0, val spinSide: Double = 0.0,
        /** الاقتراح السابق في نفس الدور: يبقى المفضل ما لم يوجد أفضل منه بوضوح، فلا يقفز الاقتراح بين ضربتين متقاربتين */
        val keep: Shot? = null,
        val rule: Rule = Rule(),
        /** كرات قالت اللعبة إنها ممنوعة الآن (دائرة حمراء): لا تُلمس أولاً */
        val refused: BooleanArray? = null,
        /** ضربات تبيّن أنها لا تُنفَّذ بأمان على هذا الوضع (البيضاء تدخل جيباً): لا تُقترح ثانية */
        val avoid: List<Shot> = emptyList(),
        /** التسديد التلقائي شغال: الضربة التي تتحمل خطأ صغيراً في الاتجاه والقوة تُقدَّم على غيرها بوضوح */
        val firmFirst: Boolean = false,
        /** ضربات لم يثبت عند تنفيذها أنها تُدخل الكرة: لا تُختار إلا إن لم يوجد غيرها */
        val doubt: List<Shot> = emptyList(),
        /** الوضع نفسه، وقُرئت المواضع بفرق أجزاء من البكسل: تكفي مراجعة الاقتراح السابق (keep)، فلا يقفز إلى ضربة أخرى */
        val stay: Boolean = false
    )

    /**
     * ضربة مقترحة. ball/pocket: الكرة التي تدخل والجيب (-1 = لا ضربة تُدخل كرة، والمقترح أسلم لمس قانوني).
     * first: أول كرة تلمسها البيضاء. window: عرض نطاق التصويب الناجح كله (درجات). direct: بلا ارتداد ولا كرة وسيطة.
     */
    class Shot(
        val angle: Double, val v0: Double, val pull: Double, val ball: Int, val pocket: Int, val first: Int,
        val window: Double, val score: Double, val direct: Boolean, val pred: PoolPhysics.Prediction,
        /** تتحمل خطأ صغيراً في الاتجاه والقوة: التسديد التلقائي لا يطلقها إلا والتنبؤ بما يُقرأ فعلاً يُدخل الكرة */
        val firm: Boolean = true,
        /** نسبة النجاح المتوقعة (0–1) مع أخطاء تنفيذ واقعية */
        val odds: Double = 1.0
    )

    /** نقطة الدخول في كل جيب، بترتيب جيوب المحاكاة (0 أعلى يسار، 1 أعلى وسط، 2 أعلى يمين، 3 أسفل يمين، 4 أسفل وسط، 5 أسفل يسار) */
    val MOUTH = arrayOf(
        doubleArrayOf(-124.5, -61.0), doubleArrayOf(0.0, -66.0), doubleArrayOf(124.5, -61.0),
        doubleArrayOf(124.5, 61.0), doubleArrayOf(0.0, 66.0), doubleArrayOf(-124.5, 61.0)
    )

    /** أضيق نطاق (درجات) تُعد فيه الضربة مضمونة التنفيذ: قراءة الاتجاه من الشاشة لها خطأ بضعة أجزاء من مئة */
    private const val MIN_FIRM = 0.16

    private const val R = PoolPhysics.BALL_R
    private fun deg(r: Double) = r * 180.0 / PI
    private fun rad(d: Double) = d * PI / 180.0

    /** السحب (0–1) الذي يعطي هذه السرعة */
    fun pullFor(v0: Double, maxV: Double): Double { val q = 1.0 - (v0 / maxV).coerceIn(0.0, 1.0); return 1.0 - q * q }

    /** الكرات التي يجوز أن تلمسها البيضاء أولاً */
    fun targets(t: Table): List<Int> {
        val all = t.ids.indices.filter { it != t.cue && t.refused?.getOrNull(it) != true }
        if (t.rule.nine > 0) return lowest(t, all)
        val black = all.filter { t.ids[it] == 8 }
        val rest = all.filter { t.ids[it] != 8 }
        return when (t.group) {
            BallTypes.Group.SOLID -> all.filter { t.ids[it] in 1..7 }.ifEmpty { black }
            BallTypes.Group.STRIPE -> all.filter { t.ids[it] in 9..15 }.ifEmpty { black }
            BallTypes.Group.BLACK -> black
            BallTypes.Group.OPEN, null -> rest.ifEmpty { black }
        }
    }

    /** 9 كرات: أصغر رقم باقٍ. كرة لم يُعرف رقمها تُهمل ما دام غيرها معروفاً */
    private fun lowest(t: Table, on: List<Int>): List<Int> {
        val known = on.filter { t.ids[it] > 0 }
        val b = known.minByOrNull { t.ids[it] } ?: return on
        return listOf(b)
    }

    private const val TOP = 1
    private const val RIGHT = 2
    private const val BOTTOM = 4
    private const val LEFT = 8
    /** الوسائد التي تلامس كل جيب (لا يُحسب الارتداد عنها) */
    private val BESIDE = intArrayOf(TOP or LEFT, TOP, TOP or RIGHT, BOTTOM or RIGHT, BOTTOM, BOTTOM or LEFT)
    private const val XC = 127.0 - R
    private const val YC = 63.5 - R

    /** الوسائد التي لمستها كرة في هذه النقطة من مسارها (0 = لا وسادة، أو فك جيب) */
    private fun railAt(x: Double, y: Double): Int {
        for (m in MOUTH) if (hypot(x - m[0], y - m[1]) < 3.2 * R) return 0
        var r = 0
        if (y < -YC + 0.35) r = r or TOP
        if (y > YC - 0.35) r = r or BOTTOM
        if (x < -XC + 0.35) r = r or LEFT
        if (x > XC - 0.35) r = r or RIGHT
        return r
    }

    /** الارتداد الإلزامي: هل لمست الكرة، أو البيضاء قبل أن تلمس أول كرة، وسادة لا تلامس الجيب؟ */
    private fun viaRail(t: Table, p: PoolPhysics.Prediction, ball: Int, pocket: Int): Boolean {
        val want = BESIDE[pocket].inv()
        p.paths.firstOrNull { it.index == ball }?.legs?.let { l ->
            for (k in 0 until l.size - 1) { val e = l[k]; if (railAt(e[e.size - 2], e[e.size - 1]) and want != 0) return true }
        }
        val f = p.firstHit
        val c = p.paths.firstOrNull { it.index == t.cue }?.legs ?: return false
        for (k in 0 until c.size - 1) {
            val x = c[k][c[k].size - 2]; val y = c[k][c[k].size - 1]
            if (f in t.xs.indices && hypot(x - t.xs[f], y - t.ys[f]) < 2 * R + 0.6) return false
            if (railAt(x, y) and want != 0) return true
        }
        return false
    }

    /** هل الكرات ما زالت مرصوصة قبل ضربة البداية؟ */
    private fun racked(t: Table): Boolean {
        val o = t.xs.indices.filter { it != t.cue }
        val full = if (t.rule.nine > 0) t.rule.nine else 9
        if (o.size < full) return false
        val w = o.maxOf { t.xs[it] } - o.minOf { t.xs[it] }; val h = o.maxOf { t.ys[it] } - o.minOf { t.ys[it] }
        return w < 11.0 * R && h < 11.0 * R
    }

    /** الجيب الذي تُدخل فيه هذه المحاكاة كرة للاعب بلا خطأ (الكرة المقترحة prefer أولاً)، أو -1 (للتصويب الحي) */
    fun potted(t: Table, p: PoolPhysics.Prediction, prefer: Int = -1): Int {
        val tg = targets(t)
        val mine = BooleanArray(t.xs.size); for (i in tg) mine[i] = true
        val r = judge(t, mine, tg.all { t.ids[it] == 8 }, p, prefer)
        // الجيب المختار في اللعبة غير هذا: لن تُحسب
        if (!r.ok || (t.rule.called >= 0 && r.pocket != t.rule.called)) return -1
        return r.pocket
    }

    /** هذه المحاكاة خطأ على اللاعب: البيضاء تدخل جيباً، أو تلمس أولاً كرة ليست له، أو تدخل السوداء قبل وقتها */
    fun foul(t: Table, p: PoolPhysics.Prediction): Boolean {
        val tg = targets(t)
        val mine = BooleanArray(t.xs.size); for (i in tg) mine[i] = true
        return !judge(t, mine, tg.all { t.ids[it] == 8 }, p, -1).legal
    }

    /** ضربة البداية: الكرات مرصوصة */
    fun isRack(t: Table) = racked(t)

    private fun avoided(t: Table, a: Double, v: Double, width: Double) = near(t.avoid, a, v, width)

    private fun near(l: List<Shot>, a: Double, v: Double, width: Double) = l.any {
        abs(deg(atan2(sin(a - it.angle), cos(a - it.angle)))) < max(0.5, min(width, it.window) * 0.5) && abs(v / it.v0 - 1.0) < 0.12
    }

    /** هل يكفي خطأ صغير في الاتجاه أو القوة لتدخل البيضاء جيباً (أو لأي خطأ آخر)؟ */
    private fun risky(t: Table, mine: BooleanArray, black: Boolean, a: Double, v: Double, width: Double, vmax: Double): Boolean {
        val d = rad(min(0.12, max(0.06, width * 0.3)))
        return !attempt(t, mine, black, a - d, v).legal || !attempt(t, mine, black, a + d, v).legal ||
            !attempt(t, mine, black, a, v * 0.95).legal || !attempt(t, mine, black, a, min(v * 1.08, vmax)).legal
    }

    /**
     * كم تبعد البيضاء عن الدخول؟ طريقها بعد اللمسة الأولى أقل دقة من طريق الكرة (دورانها ودفعها)، فنجرب أخطاء أكبر.
     * 1 = لا تدخل في أيٍّ منها، وأقل كلما دخلت في أكثر.
     */
    private fun clearOfPocket(t: Table, a: Double, v: Double, vmax: Double): Double {
        var k = 1.0
        fun go(d: Double, q: Double, top: Double) {
            val p = PoolPhysics.simulateAll(t.xs, t.ys, t.cue, cos(a + rad(d)), sin(a + rad(d)), min(v * q, vmax), (t.spinTop + top).coerceIn(-1.0, 1.0), t.spinSide, maxTime = 14.0)
            if (p.paths.any { it.index == t.cue && it.pocket >= 0 }) k *= 0.72
        }
        go(0.0, 0.9, 0.0); go(0.0, 1.14, 0.0); go(0.0, 1.0, -0.12); go(0.0, 1.0, 0.12); go(-0.2, 1.0, 0.0); go(0.2, 1.0, 0.0)
        return k
    }

    /** هل دخلت الكرة هذا الجيب بعد ارتداد (البيضاء عن وسادة قبل أول كرة، أو الكرة نفسها في طريقها)؟ */
    fun banked(p: PoolPhysics.Prediction, pocket: Int, xs: DoubleArray, ys: DoubleArray): Boolean {
        val f = p.firstHit
        if (f !in xs.indices || p.ghostX.isNaN()) return false
        // ghost = أول ما لمسته البيضاء، كرة أو وسادة
        if (hypot(p.ghostX - xs[f], p.ghostY - ys[f]) > 2 * R + 0.6) return true
        val b = p.paths.firstOrNull { it.pocket == pocket && it.legs.isNotEmpty() } ?: return false
        // مسارها ينحرف عن الخط المستقيم إلى الجيب (عدا لمس فكّيه عند الدخول)
        val m = MOUTH[pocket]; val x0 = xs[b.index]; val y0 = ys[b.index]
        val dx = m[0] - x0; val dy = m[1] - y0; val d = hypot(dx, dy)
        if (d < 4 * R) return false
        for (l in b.legs) for (k in 0 until l.size / 2) {
            val x = l[2 * k]; val y = l[2 * k + 1]
            if (hypot(x - m[0], y - m[1]) < 4.5 * R) continue
            if (abs((x - x0) * dy - (y - y0) * dx) / d > 0.8 * R) return true
        }
        return false
    }

    /** نفس الاقتراح على مواضع مصححة قليلاً: يبقى إن كان ما زال يُدخل الكرة نفسها بهامش، وإلا null */
    fun recheck(t: Table, s: Shot): Shot? {
        if (s.pocket < 0) return null
        val m = rad(min(0.15, s.window * 0.25))
        var mid: PoolPhysics.Prediction? = null
        for (d in doubleArrayOf(-m, m, 0.0)) {
            val p = PoolPhysics.simulateAll(t.xs, t.ys, t.cue, cos(s.angle + d), sin(s.angle + d), s.v0, t.spinTop, t.spinSide)
            val tg = targets(t); val mine = BooleanArray(t.xs.size); for (i in tg) mine[i] = true
            val r = judge(t, mine, tg.all { t.ids[it] == 8 }, p, s.ball)
            if (!r.ok || r.ball != s.ball || r.pocket != s.pocket) return null
            mid = p
        }
        val tg = targets(t); val mine = BooleanArray(t.xs.size); for (i in tg) mine[i] = true
        if (s.score >= 0.1 && risky(t, mine, t.rule.nine == 0 && tg.all { t.ids[it] == 8 }, s.angle, s.v0, s.window, t.maxV)) return null
        return Shot(s.angle, s.v0, s.pull, s.ball, s.pocket, s.first, s.window, s.score, s.direct, mid!!, s.firm, s.odds)
    }

    /**
     * الاقتراح السابق على وضع قُرئ بفرق صغير: الكرة والجيب والسرعة نفسها، والاتجاه يُضبط قليلاً إن لزم. null إن لم تعد الضربة ممكنة.
     * بدونها كان كل فرق صغير في القراءة يبدّل الضربة، فتترك العصا هدفها إلى هدف آخر.
     */
    private fun refit(t: Table, s: Shot, mine: BooleanArray, black: Boolean, vmax: Double): Shot? {
        if (s.pocket < 0 || s.ball !in t.xs.indices || avoided(t, s.angle, s.v0, s.window)) return null
        fun hit(a: Double): Try? = attempt(t, mine, black, a, s.v0).takeIf { it.ok && it.ball == s.ball && it.pocket == s.pocket }
        val step = rad(max(0.03, min(0.12, s.window * 0.2)))
        var a0 = Double.NaN; var r0: Try? = null
        // نقطة اللمس نفسها من الموضع الجديد للبيضاء: قرب الكرة يغيّر فرق صغير في موضعها الاتجاه عدة درجات
        val gx = s.pred.ghostX - t.xs[t.cue]; val gy = s.pred.ghostY - t.ys[t.cue]
        val base = if (s.direct && hypot(gx, gy) > 0.5 * R) atan2(gy, gx) else s.angle
        for (k in 0..14) { val a = (if (k < 2) s.angle + k * step * 0.5 else base) + (if (k % 2 == 0) k / 2 else -(k + 1) / 2) * step; val r = hit(a); if (r != null) { a0 = a; r0 = r; break } }
        if (r0 == null) return null
        var lo = a0; var hi = a0
        for (k in 1..8) { if (hit(a0 - k * step) == null) break; lo = a0 - k * step }
        for (k in 1..8) { if (hit(a0 + k * step) == null) break; hi = a0 + k * step }
        val width = min(s.window, deg(hi - lo) + deg(step) * 0.5)
        // ما زال الاتجاه السابق داخل النطاق بهامش: لا يتغير أبداً
        val a = if (s.angle - lo >= rad(width * 0.25) && hi - s.angle >= rad(width * 0.25)) s.angle else (lo + hi) / 2
        val p = hit(a)?.pred ?: r0.pred
        val od = odds(t, mine, black, a, s.v0, p, s.pocket, vmax)
        if (od[0] < 0.3 || od[1] > 0.0 && s.score >= 0.1 || risky(t, mine, black, a, s.v0, width, vmax) && s.score >= 0.1) return null
        return Shot(a, s.v0, s.pull, s.ball, s.pocket, p.firstHit, max(width, s.window * 0.5), s.score, s.direct, p, s.firm && od[0] >= 0.7, od[0])
    }

    /** نتيجة تجربة: ok = ضربة قانونية أدخلت كرة لي. ball/pocket: ما دخل. win: دخلت كرة الفوز في 9 كرات */
    private class Try(val ok: Boolean, val legal: Boolean, val ball: Int, val pocket: Int, val bad: Double, val pred: PoolPhysics.Prediction, val win: Boolean = false)

    private fun attempt(t: Table, mine: BooleanArray, black: Boolean, a: Double, v: Double, xs: DoubleArray = t.xs, ys: DoubleArray = t.ys): Try {
        val p = PoolPhysics.simulateAll(xs, ys, t.cue, cos(a), sin(a), v, t.spinTop, t.spinSide, maxTime = 14.0)
        return judge(t, mine, black, p, -1)
    }

    // أخطاء تنفيذ واقعية: الاتجاه (درجات) والسرعة، ومعهما خطأ قراءة مواضع الكرات (أجزاء من البكسل)
    private val SLIP_A = doubleArrayOf(0.05, -0.05, 0.02, -0.02, 0.08, -0.08, 0.035, -0.035, 0.0, 0.0)
    private val SLIP_V = doubleArrayOf(1.01, 0.99, 0.98, 1.02, 0.995, 1.005, 0.985, 1.015, 1.03, 0.97)
    private const val SLIPS = 10
    private const val SLIP_XY = 0.04
    private val JIT = java.util.Random(7L).let { q -> Array(SLIPS) { DoubleArray(64) { (q.nextGaussian() * SLIP_XY).coerceIn(-0.09, 0.09) } } }

    /** نسبة نجاح الضربة مع هذه الأخطاء، ونسبة الخطأ على اللاعب (البيضاء تدخل، ...). أساس الذكاء: ضربة تنجح على الورق وحده لا تُختار */
    private fun odds(t: Table, mine: BooleanArray, black: Boolean, a: Double, v: Double, pred: PoolPhysics.Prediction, pocket: Int, vmax: Double): DoubleArray {
        var ok = 0; var bad = 0; val n = t.xs.size
        // أول لمسة ملاصقة للبيضاء (كرة أو وسادة): خط التصويب في اللعبة قصير جداً أو مغطى، فالاتجاه يُضبط بدقة أقل
        val gd = hypot(pred.ghostX - t.xs[t.cue], pred.ghostY - t.ys[t.cue]) / R
        val rough = if (gd.isNaN()) 1.0 else if (gd < 0.6) 5.0 else if (gd < 1.6) 2.5 else if (gd < 3.0) 1.5 else 1.0
        for (k in 0 until SLIPS) {
            val j = JIT[k]
            val xs = DoubleArray(n) { t.xs[it] + j[(2 * it) and 63] }; val ys = DoubleArray(n) { t.ys[it] + j[(2 * it + 1) and 63] }
            val r = attempt(t, mine, black, a + rad(SLIP_A[k] * rough), min(v * SLIP_V[k], vmax), xs, ys)
            if (r.ok && (t.rule.called < 0 && !t.rule.call || r.pocket == pocket)) ok++
            if (!r.legal) bad++
            // لا أمل: لا داعي لبقية التجارب
            if (k == 4 && ok == 0) return doubleArrayOf(0.0, bad / 5.0)
        }
        return doubleArrayOf(ok.toDouble() / SLIPS, bad.toDouble() / SLIPS)
    }

    /** الحكم على ضربة بقواعد هذه الطاولة. prefer: كرة تُقدَّم إن دخل أكثر من كرة */
    private fun judge(t: Table, mine: BooleanArray, black: Boolean, p: PoolPhysics.Prediction, prefer: Int): Try {
        val nine = t.rule.nine
        val first = p.firstHit
        if (first !in mine.indices || !mine[first]) return Try(false, false, -1, -1, 0.0, p)
        var ball = -1; var pk = -1; var other = 0; var win = false
        for (b in p.paths) {
            if (b.pocket < 0) continue
            if (b.index == t.cue) return Try(false, false, -1, -1, 0.0, p)
            // السوداء قبل وقتها خسارة
            if (nine == 0 && t.ids[b.index] == 8 && !black) return Try(false, false, -1, -1, 0.0, p)
            // 9 كرات: أي كرة تدخل بعد لمس الأصغر محسوبة، وكرة الفوز أهمها
            if (nine > 0 && t.ids[b.index] == nine) { win = true; ball = b.index; pk = b.pocket; continue }
            if (nine > 0 || mine[b.index]) {
                if (!win && (ball < 0 || b.index == prefer || (b.index == first && ball != prefer))) { ball = b.index; pk = b.pocket }
            } else other++
        }
        var ok = ball >= 0; var legal = true
        // الجيب المحدد: كل ما يدخل من كراتي يجب أن يدخل فيه (ترتيب الدخول غير مضمون)
        if (ok && t.rule.call && p.paths.any { it.pocket >= 0 && it.pocket != pk && (nine > 0 || mine[it.index]) }) ok = false
        if (ok && t.rule.bank && !viaRail(t, p, ball, pk)) { ok = false; if (black) legal = false }
        return Try(ok, legal, ball, pk, min(0.3, other * 0.1), p, win)
    }

    /** هل الطريق من (ax,ay) إلى (bx,by) خالٍ لكرة نصف قطرها R (عدا الكرتين المستثنيتين)؟ */
    private fun clear(xs: DoubleArray, ys: DoubleArray, on: BooleanArray, ax: Double, ay: Double, bx: Double, by: Double, s1: Int, s2: Int, slack: Double = 0.15): Boolean {
        val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy
        for (i in xs.indices) {
            if (!on[i] || i == s1 || i == s2) continue
            val k = if (l2 < 1e-9) 0.0 else (((xs[i] - ax) * dx + (ys[i] - ay) * dy) / l2).coerceIn(0.0, 1.0)
            if (hypot(xs[i] - ax - k * dx, ys[i] - ay - k * dy) < 2 * R - slack) return false
        }
        return true
    }

    private class Geo(val ball: Int, val pocket: Int, val angle: Double, val width: Double, val gd: Double, val od: Double, val cut: Double)

    /** ضربة مباشرة هندسياً: الاتجاه، وعرض النطاق المتوقع (درجات)، أو null إن كانت مستحيلة أو مسدودة */
    private fun direct(xs: DoubleArray, ys: DoubleArray, on: BooleanArray, cue: Int, b: Int, p: Int): Geo? {
        val m = MOUTH[p]
        val ox = m[0] - xs[b]; val oy = m[1] - ys[b]; val od = hypot(ox, oy)
        if (od < 1e-6) return null
        val nx = ox / od; val ny = oy / od
        // زاوية الدخول للجيب الأوسط: من الجانب الحاد لا تدخل
        if ((p == 1 || p == 4) && abs(ny) < 0.42 && od > 2.5 * R) return null
        val gx = xs[b] - 2 * R * nx; val gy = ys[b] - 2 * R * ny
        val cx = gx - xs[cue]; val cy = gy - ys[cue]; val gd = hypot(cx, cy)
        // البيضاء ملاصقة تقريباً: الاتجاه من خط المركزين
        val cc = if (gd < 0.6) 1.0 else (cx * nx + cy * ny) / gd
        if (cc < 0.2) return null
        // نقطة الالتقاء داخل الوسادة؟
        if (abs(gx) > 127.0 - R + 0.4 || abs(gy) > 63.5 - R + 0.4) return null
        if (!clear(xs, ys, on, xs[cue], ys[cue], gx, gy, cue, b)) return null
        if (!clear(xs, ys, on, xs[b], ys[b], m[0], m[1], b, cue)) return null
        // فتحة الجيب بنصف قطر الكرة: كم تتحمل زاوية الكرة، ثم كم تتحمل زاوية البيضاء
        val open = if (p == 1 || p == 4) 4.6 * abs(ny) else 6.5
        val tol = atan2(open, max(od, 1.0))
        val w = deg(2.0 * tol * 2 * R * cc / max(gd, 2.0))
        return Geo(b, p, atan2(cy, cx), min(w, 25.0), gd, od, acos(cc.coerceIn(-1.0, 1.0)))
    }

    /** جودة هامش خطأ: 0.1° ≈ ربع، 0.4° ≈ ثلثان، درجة فأكثر ≈ مضمونة */
    private fun ease(window: Double) = 1.0 - exp(-window / 0.38)

    /** الطاولة بعد ضربة: المواضع، وما بقي عليها */
    private class After(val xs: DoubleArray, val ys: DoubleArray, val on: BooleanArray)

    private fun after(t: Table, xs0: DoubleArray, ys0: DoubleArray, on0: BooleanArray?, idx: IntArray?, p: PoolPhysics.Prediction): After {
        val xs = xs0.copyOf(); val ys = ys0.copyOf(); val on = on0?.copyOf() ?: BooleanArray(t.xs.size) { true }
        for (q in p.paths) { val i = idx?.get(q.index) ?: q.index; if (q.pocket >= 0) on[i] = false else if (q.moved) { xs[i] = q.endX; ys[i] = q.endY } }
        return After(xs, ys, on)
    }

    /** ما يجوز لمسه في الضربة التالية. فارغة = انتهت اللعبة لصالحي */
    private fun nextTargets(t: Table, black: Boolean, on: BooleanArray): List<Int> {
        if (t.rule.nine > 0) { val rest = t.xs.indices.filter { on[it] && it != t.cue }; return if (rest.isEmpty()) rest else lowest(t, rest) }
        val left = targets(t).filter { on[it] }
        return if (left.isNotEmpty()) left else if (black) emptyList() else t.ids.indices.filter { t.ids[it] == 8 && on[it] }
    }

    /** أفضل فرصة هندسية من هذا الوضع (0–1)، لتقييم موضع البيضاء بعد الضربة */
    private fun nextChance(t: Table, black: Boolean, p: PoolPhysics.Prediction): Double {
        val s = after(t, t.xs, t.ys, null, null, p)
        val next = nextTargets(t, black, s.on)
        return if (next.isEmpty()) 1.0 else chance(t, s.xs, s.ys, s.on, next)
    }

    /**
     * التفكير للأمام (0–1): بعد هذه الضربة، هل توجد ضربة سهلة تترك هي أيضاً ضربة سهلة بعدها؟
     * نجرّب أسهل ثلاث ضربات تالية بثلاث سرعات في المحاكاة، وننظر أين تقف البيضاء بعد كل منها.
     */
    private fun plan(t: Table, black: Boolean, p: PoolPhysics.Prediction, vmax: Double, out: () -> Boolean): Double {
        val s = after(t, t.xs, t.ys, null, null, p)
        val next = nextTargets(t, black, s.on)
        if (next.isEmpty()) return 1.0
        val geos = ArrayList<Pair<Geo, Double>>()
        for (b in next) for (k in 0 until 6) { val g = direct(s.xs, s.ys, s.on, t.cue, b, k) ?: continue; geos.add(g to ease(g.width * 0.7) * (if (g.cut > 1.05) 0.75 else 1.0)) }
        if (geos.isEmpty()) return 0.0
        geos.sortByDescending { it.second }
        val now = 0.8 * geos[0].second + 0.2 * (geos.getOrNull(1)?.second ?: 0.0)
        // الكرات الباقية وحدها في المحاكاة
        val idx = t.xs.indices.filter { s.on[it] }.toIntArray()
        val xs = DoubleArray(idx.size) { s.xs[idx[it]] }; val ys = DoubleArray(idx.size) { s.ys[idx[it]] }
        val c = idx.indexOf(t.cue); if (c < 0) return 0.0
        var best = 0.0
        for ((g, e) in geos.take(3)) {
            val need = sqrt(2.0 * 14.0 * (g.gd + g.od + 25.0) / max(0.12, cos(g.cut) * cos(g.cut))) + 70.0
            for (k in doubleArrayOf(1.0, 1.5, 2.1)) {
                if (out()) return 0.55 * now + 0.45 * max(best, now * 0.5)
                val v = (need * k).coerceIn(150.0, vmax)
                val q = PoolPhysics.simulateAll(xs, ys, c, cos(g.angle), sin(g.angle), v, 0.0, 0.0, maxTime = 14.0)
                if (q.paths.any { idx[it.index] == t.cue && it.pocket >= 0 }) continue
                val u = after(t, s.xs, s.ys, s.on, idx, q)
                // الاتجاه الهندسي تقريبي: نعدّ الكرة داخلة، ويهمنا مكان البيضاء
                u.on[g.ball] = false
                val n2 = nextTargets(t, black, u.on)
                val w = e * (if (n2.isEmpty()) 1.0 else chance(t, u.xs, u.ys, u.on, n2))
                if (w > best) best = w
                if (v >= vmax) break
            }
        }
        return 0.55 * now + 0.45 * best
    }

    private fun chance(t: Table, xs: DoubleArray, ys: DoubleArray, on: BooleanArray, next: List<Int>): Double {
        var best = 0.0; var second = 0.0
        for (b in next) for (k in 0 until 6) {
            val g = direct(xs, ys, on, t.cue, b, k) ?: continue
            val e = ease(g.width * 0.7) * (if (g.cut > 1.05) 0.75 else 1.0)
            if (e > best) { second = best; best = e } else if (e > second) second = e
        }
        return 0.8 * best + 0.2 * second
    }

    /** ضربات ارتداد الكرة عن وسادة إلى الجيب: من صورة الجيب في المرآة، ثم تصحيح الزاوية بالمحاكاة حتى تمر الكرة بالجيب */
    private fun banks(t: Table, tg: List<Int>, on: BooleanArray, vmax: Double, workers: Int, out: () -> Boolean, found: (Double, Double, Try) -> Unit) {
        class B(val ball: Int, val pocket: Int, val side: Int, val angle: Double, val cost: Double, val len: Double, val cc: Double)
        val xs = t.xs; val ys = t.ys; val c = t.cue
        val mine = BooleanArray(xs.size); for (i in tg) mine[i] = true
        val black = t.rule.nine == 0 && tg.all { t.ids[it] == 8 }
        val list = ArrayList<B>()
        for (b in tg) for (p in 0 until 6) for (side in intArrayOf(TOP, RIGHT, BOTTOM, LEFT)) {
            if (BESIDE[p] and side != 0) continue
            val m = MOUTH[p]
            val tall = side == TOP || side == BOTTOM
            val line = when (side) { TOP -> -YC; BOTTOM -> YC; LEFT -> -XC; else -> XC }
            // نقطة الارتداد: زاوية الخروج أقرب إلى الوسادة قليلاً من زاوية الدخول
            val hit = if (tall) {
                val a = abs(line - ys[b]); val q = abs(line - m[1]) * 1.12; if (a < 0.5) continue
                doubleArrayOf(xs[b] + (m[0] - xs[b]) * a / (a + q), line)
            } else {
                val a = abs(line - xs[b]); val q = abs(line - m[0]) * 1.12; if (a < 0.5) continue
                doubleArrayOf(line, ys[b] + (m[1] - ys[b]) * a / (a + q))
            }
            if (railAt(hit[0], hit[1]) and side == 0) continue
            val ox = hit[0] - xs[b]; val oy = hit[1] - ys[b]; val od = hypot(ox, oy)
            val gx = xs[b] - 2 * R * ox / od; val gy = ys[b] - 2 * R * oy / od
            if (abs(gx) > XC + 0.4 || abs(gy) > YC + 0.4) continue
            val gd = hypot(gx - xs[c], gy - ys[c])
            val cc = if (gd < 0.6) 1.0 else ((gx - xs[c]) * ox + (gy - ys[c]) * oy) / (gd * od)
            if (cc < 0.25) continue
            if (!clear(xs, ys, on, xs[c], ys[c], gx, gy, c, b) || !clear(xs, ys, on, xs[b], ys[b], hit[0], hit[1], b, c) || !clear(xs, ys, on, hit[0], hit[1], m[0], m[1], b, c)) continue
            val len = od + hypot(m[0] - hit[0], m[1] - hit[1])
            list.add(B(b, p, side, atan2(gy - ys[c], gx - xs[c]), (len + 30.0) * (gd + 20.0) / cc, len + gd, cc))
        }
        list.sortWith(compareByDescending<B> { it.pocket == t.rule.called }.thenBy { it.cost })
        spread(min(36, list.size), workers) { li ->
            val k = list[li]
            val m = MOUTH[k.pocket]
            val need = sqrt(2.0 * 14.0 * (k.len + 40.0) / max(0.15, k.cc * k.cc)) + 130.0
            for (v0 in doubleArrayOf(need, need * 1.25, need * 1.6)) {
                if (out()) return@spread false
                val v = v0.coerceIn(200.0, vmax)
                // بُعد مسار الكرة بعد الوسادة عن فم الجيب (بإشارة)
                fun miss(r: Try): Double {
                    val legs = r.pred.paths.firstOrNull { it.index == k.ball }?.legs ?: return Double.NaN
                    for (i in 0 until legs.size - 1) {
                        val e = legs[i]
                        if (railAt(e[e.size - 2], e[e.size - 1]) and k.side == 0) continue
                        val n = legs[i + 1]; val dx = n[n.size - 2] - n[0]; val dy = n[n.size - 1] - n[1]; val d = hypot(dx, dy)
                        return if (d < 2.0) Double.NaN else ((m[0] - n[0]) * dy - (m[1] - n[1]) * dx) / d
                    }
                    return Double.NaN
                }
                var a0 = k.angle; var r0 = attempt(t, mine, black, a0, v); var f0 = miss(r0)
                var a1 = a0 + rad(0.25)
                var done = false
                for (step in 0 until 8) {
                    if (r0.ok && r0.ball == k.ball && r0.pocket == k.pocket) { found(a0, v, r0); done = true; break }
                    if (f0.isNaN() || out()) break
                    val r1 = attempt(t, mine, black, a1, v); val f1 = miss(r1)
                    if (r1.ok && r1.ball == k.ball && r1.pocket == k.pocket) { found(a1, v, r1); done = true; break }
                    if (f1.isNaN() || abs(f1 - f0) < 1e-6) break
                    val a2 = a1 - (f1 * (a1 - a0) / (f1 - f0)).coerceIn(-rad(4.0), rad(4.0))
                    a0 = a1; r0 = r1; f0 = f1; a1 = a2
                    if (abs(a1 - a0) < rad(0.002)) break
                }
                if (done || v >= vmax) break
            }
            true
        }
    }

    /** البيضاء ترتد عن وسادة أولاً ثم تلمس الكرة فتدخل: من صورة نقطة اللمس في المرآة، ثم تصحيح الزاوية بالمحاكاة حتى تمر البيضاء بها */
    private fun kicks(t: Table, tg: List<Int>, on: BooleanArray, vmax: Double, workers: Int, out: () -> Boolean, found: (Double, Double, Try) -> Unit) {
        class K(val ball: Int, val pocket: Int, val side: Int, val angle: Double, val gx: Double, val gy: Double, val cost: Double, val len: Double, val cc: Double)
        val xs = t.xs; val ys = t.ys; val c = t.cue
        val mine = BooleanArray(xs.size); for (i in tg) mine[i] = true
        val black = t.rule.nine == 0 && tg.all { t.ids[it] == 8 }
        val list = ArrayList<K>()
        for (b in tg) for (p in 0 until 6) {
            val m = MOUTH[p]
            val nx0 = m[0] - xs[b]; val ny0 = m[1] - ys[b]; val od = hypot(nx0, ny0); if (od < 1e-6) continue
            val nx = nx0 / od; val ny = ny0 / od
            if ((p == 1 || p == 4) && abs(ny) < 0.42 && od > 2.5 * R) continue
            val gx = xs[b] - 2 * R * nx; val gy = ys[b] - 2 * R * ny
            if (abs(gx) > XC + 0.4 || abs(gy) > YC + 0.4) continue
            if (!clear(xs, ys, on, xs[b], ys[b], m[0], m[1], b, c)) continue
            for (side in intArrayOf(TOP, RIGHT, BOTTOM, LEFT)) {
                val tall = side == TOP || side == BOTTOM
                val line = when (side) { TOP -> -YC; BOTTOM -> YC; LEFT -> -XC; else -> XC }
                val hit = if (tall) { val a = abs(line - ys[c]); val q = abs(line - gy) * 1.12; if (a + q < 1.0) continue; doubleArrayOf(xs[c] + (gx - xs[c]) * a / (a + q), line) }
                else { val a = abs(line - xs[c]); val q = abs(line - gx) * 1.12; if (a + q < 1.0) continue; doubleArrayOf(line, ys[c] + (gy - ys[c]) * a / (a + q)) }
                if (railAt(hit[0], hit[1]) and side == 0) continue
                val d1 = hypot(hit[0] - xs[c], hit[1] - ys[c]); val ix = gx - hit[0]; val iy = gy - hit[1]; val d2 = hypot(ix, iy)
                if (d2 < 0.5) continue
                val cc = (ix * nx + iy * ny) / d2
                if (cc < 0.25) continue
                if ((d1 > 0.6 && !clear(xs, ys, on, xs[c], ys[c], hit[0], hit[1], c, -1)) || !clear(xs, ys, on, hit[0], hit[1], gx, gy, c, b)) continue
                val ang = if (d1 > 0.6) atan2(hit[1] - ys[c], hit[0] - xs[c]) else atan2(if (tall) -iy else iy, if (tall) ix else -ix)
                list.add(K(b, p, side, ang, gx, gy, (od + 20.0) * (d1 + d2 + 20.0) / cc, d1 + d2 + od, cc))
            }
        }
        list.sortWith(compareByDescending<K> { it.pocket == t.rule.called }.thenBy { it.cost })
        spread(min(30, list.size), workers) { li ->
            val k = list[li]
            val need = sqrt(2.0 * 14.0 * (k.len + 40.0) / max(0.15, k.cc * k.cc)) + 130.0
            for (v0 in doubleArrayOf(need, need * 1.35, need * 1.8)) {
                if (out()) return@spread false
                val v = v0.coerceIn(200.0, vmax)
                // بُعد مسار البيضاء بعد الوسادة عن نقطة اللمس المطلوبة (بإشارة)
                fun miss(r: Try): Double {
                    val legs = r.pred.paths.firstOrNull { it.index == t.cue }?.legs ?: return Double.NaN
                    val e = legs.getOrNull(0) ?: return Double.NaN
                    if (railAt(e[e.size - 2], e[e.size - 1]) and k.side == 0) return Double.NaN
                    val n = legs.getOrNull(1) ?: return Double.NaN
                    if (n.size < 4) return Double.NaN
                    val dx = n[n.size - 2] - n[0]; val dy = n[n.size - 1] - n[1]; val d = hypot(dx, dy)
                    return if (d < 1.0) Double.NaN else ((k.gx - n[0]) * dy - (k.gy - n[1]) * dx) / d
                }
                var a0 = k.angle; var r0 = attempt(t, mine, black, a0, v); var f0 = miss(r0); var a1 = a0 + rad(0.25); var done = false
                for (step in 0 until 7) {
                    if (r0.ok && r0.ball == k.ball) { found(a0, v, r0); done = true; break }
                    if (f0.isNaN() || out()) break
                    val r1 = attempt(t, mine, black, a1, v); val f1 = miss(r1)
                    if (r1.ok && r1.ball == k.ball) { found(a1, v, r1); done = true; break }
                    if (f1.isNaN() || abs(f1 - f0) < 1e-6) break
                    val a2 = a1 - (f1 * (a1 - a0) / (f1 - f0)).coerceIn(-rad(4.0), rad(4.0))
                    a0 = a1; r0 = r1; f0 = f1; a1 = a2
                    if (abs(a1 - a0) < rad(0.002)) break
                }
                // اللمس صحيح هندسياً، لكن الاحتكاك يحرف الكرة قليلاً: نجرب حوله
                if (!done && !f0.isNaN() && abs(f0) < 0.6) for (q in 1..8) {
                    if (out()) break
                    val a = a0 + rad(0.06) * (if (q % 2 == 0) q / 2 else -(q + 1) / 2)
                    val r = attempt(t, mine, black, a, v)
                    if (r.ok && r.ball == k.ball) { found(a, v, r); done = true; break }
                }
                if (done || v >= vmax) break
            }
            true
        }
    }

    /** كرتي تدفع كرة أخرى إلى الجيب: كرة الفوز في 9 كرات، أو كرة ثانية لي */
    private fun combos(t: Table, b: Int, on: BooleanArray, vmax: Double, mine: BooleanArray, out: () -> Boolean, found: (Double, Double, Try) -> Unit) {
        class C(val ball: Int, val pocket: Int, val angle: Double, val cost: Double, val len: Double, val cc: Double)
        val xs = t.xs; val ys = t.ys; val c = t.cue
        val list = ArrayList<C>()
        for (o in xs.indices) {
            if (o == c || o == b || (if (t.rule.nine > 0) t.ids[o] != t.rule.nine else !mine[o])) continue
            for (p in 0 until 6) {
                val m = MOUTH[p]
                val nx = m[0] - xs[o]; val ny = m[1] - ys[o]; val d2 = hypot(nx, ny); if (d2 < 1e-6) continue
                // موضع الأصغر لحظة دفعها، ثم موضع البيضاء لحظة دفع الأصغر
                val qx = xs[o] - 2 * R * nx / d2; val qy = ys[o] - 2 * R * ny / d2
                val ox = qx - xs[b]; val oy = qy - ys[b]; val d1 = hypot(ox, oy); if (d1 < 0.3) continue
                val c2 = (ox * nx + oy * ny) / (d1 * d2); if (c2 < 0.35) continue
                val gx = xs[b] - 2 * R * ox / d1; val gy = ys[b] - 2 * R * oy / d1
                val gd = hypot(gx - xs[c], gy - ys[c])
                val c1 = if (gd < 0.6) 1.0 else ((gx - xs[c]) * ox + (gy - ys[c]) * oy) / (gd * d1); if (c1 < 0.35) continue
                if (!clear(xs, ys, on, xs[c], ys[c], gx, gy, c, b) || !clear(xs, ys, on, xs[b], ys[b], qx, qy, b, o) || !clear(xs, ys, on, xs[o], ys[o], m[0], m[1], o, b)) continue
                list.add(C(o, p, atan2(gy - ys[c], gx - xs[c]), (gd + 15) * (d1 + 5) * (d2 + 15) / (c1 * c2), gd + d1 + d2, c1 * c2))
            }
        }
        list.sortBy { it.cost }
        for (k in list.take(4)) {
            val v = (sqrt(2.0 * 14.0 * (k.len + 25.0) / max(0.1, k.cc * k.cc)) + 90.0).coerceIn(150.0, vmax)
            for (i in 0..24) {
                if (out()) return
                val a = k.angle + (if (i % 2 == 0) i / 2 else -(i + 1) / 2) * rad(0.05)
                val r = attempt(t, mine, false, a, v)
                if (r.ok && r.ball == k.ball) { found(a, v, r); break }
            }
        }
    }

    /** لا ضربة قانونية وُجدت (كرتي محجوبة من كل جهة): ضربة نحو أقرب كرة لي لا تدخل فيها البيضاء، كي لا يضيع الدور واقفاً */
    private fun anything(t: Table, tg: List<Int>, vmax: Double): Shot? {
        val b = tg.minByOrNull { hypot(t.xs[it] - t.xs[t.cue], t.ys[it] - t.ys[t.cue]) } ?: return null
        val a = atan2(t.ys[b] - t.ys[t.cue], t.xs[b] - t.xs[t.cue])
        for (k in 0..24) {
            val an = a + rad(3.0) * (if (k % 2 == 0) k / 2 else -(k + 1) / 2); val v = vmax * 0.6
            val p = PoolPhysics.simulateAll(t.xs, t.ys, t.cue, cos(an), sin(an), v, t.spinTop, t.spinSide, maxTime = 14.0)
            if (p.paths.none { it.pocket >= 0 && (it.index == t.cue || t.ids[it.index] == 8) }) return Shot(an, v, pullFor(v, t.maxV), -1, -1, p.firstHit, 0.0, 0.0, false, p, false, 0.0)
        }
        return null
    }

    private class Win(val a: Double, val width: Double, val v: Double, val tr: Try, val direct: Boolean)

    // خيوط البحث (تنام وتُغلق وحدها بعد 20 ثانية بلا عمل)
    private val pool by lazy {
        java.util.concurrent.ThreadPoolExecutor(0, 8, 20L, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.SynchronousQueue()) { r ->
            Thread(r, "cheto-search").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
        }
    }

    /** ينفذ 0 حتى n-1 على عدة خيوط معاً. go(i) ترجع false لإيقاف الباقي */
    private fun spread(n: Int, workers: Int, go: (Int) -> Boolean) {
        val next = java.util.concurrent.atomic.AtomicInteger(0); val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        val err = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
        fun run() { try { while (!stop.get()) { val i = next.getAndIncrement(); if (i >= n || !go(i)) break } } catch (e: Throwable) { err.set(e); stop.set(true) } }
        val extra = min(workers, n) - 1
        val tasks = ArrayList<java.util.concurrent.Future<*>>()
        // خيط لم يُتح (الهاتف مشغول): الباقي يكمل العمل كله
        for (k in 0 until extra) runCatching { tasks.add(pool.submit { run() }) }
        run()
        for (t in tasks) runCatching { t.get() }
        err.get()?.let { throw it }
    }

    /**
     * أفضل ضربة. budgetMs: أقصى وقت. cancelled: يوقف البحث فوراً (تغيّرت الطاولة).
     * أولاً الضربات المباشرة، ثم إن لم توجد ضربة مريحة: مسح كل الاتجاهات (ارتداد عن وسادة أو كرة وسيطة)، ثم أسلم لمس قانوني.
     */
    fun best(t: Table, budgetMs: Long, clock: () -> Long, workers: Int = 1, cancelled: () -> Boolean = { false }): Shot? {
        val n = t.xs.size
        if (t.cue !in 0 until n || n < 2) return null
        val tg = targets(t)
        if (tg.isEmpty()) return null
        val nine = t.rule.nine
        val black = nine == 0 && tg.all { t.ids[it] == 8 }
        val mine = BooleanArray(n); for (i in tg) mine[i] = true
        val on = BooleanArray(n) { true }
        val t0 = clock()
        fun out() = cancelled() || clock() - t0 > budgetMs
        val vmax = t.maxV * 0.985
        // ضربة البداية: الكرات مرصوصة، فلا كرة تُختار. المقترح: كسر قوي نحو أقرب كرة
        if (racked(t)) {
            val b = t.xs.indices.filter { it != t.cue }.minByOrNull { hypot(t.xs[it] - t.xs[t.cue], t.ys[it] - t.ys[t.cue]) } ?: return null
            val a = atan2(t.ys[b] - t.ys[t.cue], t.xs[b] - t.xs[t.cue])
            fun shot(d: Double, k: Double) = Shot(a + rad(d), t.maxV * k, pullFor(t.maxV * k, t.maxV), -1, -1, b, 0.0, 0.0, true, PoolPhysics.simulateAll(t.xs, t.ys, t.cue, cos(a + rad(d)), sin(a + rad(d)), t.maxV * k, t.spinTop, t.spinSide))
            // كسر لا تدخل فيه البيضاء، أقرب ما يكون إلى الكسر الممتلئ بأقصى قوة
            for (k in doubleArrayOf(1.0, 0.93, 0.86)) for (d in doubleArrayOf(0.0, 0.4, -0.4, 0.8, -0.8, 1.2, -1.2)) {
                if (cancelled()) return null
                if (t.avoid.any { abs(deg(it.angle - a) - d) < 0.1 && abs(it.v0 / t.maxV - k) < 0.02 }) continue
                val s = shot(d, k)
                if (s.pred.paths.none { it.index == t.cue && it.pocket >= 0 }) return s
            }
            return shot(0.0, 1.0)
        }
        if (t.stay && t.keep != null) refit(t, t.keep, mine, black, vmax)?.let { return it }
        val wins = java.util.Collections.synchronizedList(ArrayList<Win>())
        fun easyWins(w: Double) = synchronized(wins) { wins.count { it.width >= w } }

        /** نطاق النجاح حول زاوية ناجحة: خطوات إلى الجانبين حتى أول فشل، ثم تنصيف الخطوة الأخيرة */
        fun widen(a0: Double, v: Double, step: Double, tr0: Try, direct: Boolean, steps: Int = 60): Win {
            fun good(a: Double): Boolean { val r = attempt(t, mine, black, a, v); return r.ok && r.ball == tr0.ball && r.pocket == tr0.pocket }
            fun side(d: Double): Double {
                var e = a0
                for (k in 1..steps) { if (!good(a0 + d * k * step)) { if (good(a0 + d * (k - 0.5) * step)) e = a0 + d * (k - 0.5) * step; break }; e = a0 + d * k * step; if (out()) break }
                return e
            }
            val lo = side(-1.0); val hi = side(1.0)
            val mid = (lo + hi) / 2
            val tr = if (abs(mid - a0) < step * 0.25) tr0 else attempt(t, mine, black, mid, v)
            val w = if (tr.ok) Win(mid, deg(hi - lo) + deg(step) * 0.5, v, tr, direct) else Win(a0, deg(step) * 0.5, v, tr0, direct)
            wins.add(w)
            return w
        }

        // 1) الضربات المباشرة، الأسهل أولاً. كل ضربة بعدة سرعات: السرعة هي ما يحدد أين تقف البيضاء للكرة التالية
        val geos = ArrayList<Geo>()
        // الارتداد الإلزامي: لا فائدة من المباشرة
        if (!t.rule.bank) for (b in tg) for (p in 0 until 6) direct(t.xs, t.ys, on, t.cue, b, p)?.let { geos.add(it) }
        // الجيب الذي اختاره اللاعب أولاً، ثم الأسهل
        geos.sortWith(compareByDescending<Geo> { it.pocket == t.rule.called }.thenByDescending { it.width })
        spread(min(14, geos.size), workers) { gi ->
            val g = geos[gi]
            // وُجدت ضربات سهلة كافية للمفاضلة بينها: لا داعي لتجربة الأصعب
            if (out() || easyWins(0.4) >= 60) return@spread false
            // سرعة تكفي للوصول (المسافة، والقطع الرفيع ينقل سرعة أقل)، ثم أقوى منها
            val need = sqrt(2.0 * 14.0 * (g.gd + g.od + 25.0) / max(0.12, cos(g.cut) * cos(g.cut))) + 70.0
            var from = Double.NaN
            for (v in doubleArrayOf(need, need * 1.2, need * 1.42, need * 1.7, need * 2.0, need * 2.4, need * 2.9)) {
                val vv = v.coerceIn(150.0, vmax)
                if (out()) break
                // ابحث عن زاوية ناجحة قرب الهندسية: التصادم والدوران يحرفان الكرة قليلاً
                val step = rad(max(0.03, g.width / 7.0))
                var hit: Try? = null; var ha = 0.0
                for (k in 0..8) {
                    val a = (if (from.isNaN()) g.angle else from) + (if (k % 2 == 0) k / 2 else -(k + 1) / 2) * step
                    val r = attempt(t, mine, black, a, vv)
                    if (r.ok && r.ball == g.ball) { hit = r; ha = a; break }
                    if (out()) break
                }
                hit?.let {
                    val w = widen(ha, vv, rad(max(0.03, g.width / 7.0)), it, true, 12); from = w.a
                    // نطاق واسع: طرفاه يُدخلان الكرة أيضاً، والبيضاء تقف في مكان آخر
                    if (w.width >= 1.2 && !black) for (d in doubleArrayOf(-0.3, 0.3)) {
                        val q = attempt(t, mine, black, w.a + rad(d * w.width), vv)
                        if (q.ok && q.ball == w.tr.ball && q.pocket == w.tr.pocket) wins.add(Win(w.a + rad(d * w.width), w.width * 0.4, vv, q, true))
                    }
                }
                if (vv >= vmax) break
            }
            true
        }

        if (t.rule.bank) banks(t, tg, on, vmax, workers, ::out) { a, v, r -> widen(a, v, rad(0.03), r, false) }
        // 9 كرات: كرة الفوز بكرة وسيطة تنهي اللعبة فوراً
        if (nine > 0 && !t.rule.bank) combos(t, tg[0], on, vmax, mine, ::out) { a, v, r -> widen(a, v, rad(0.03), r, false) }

        val seen = java.util.IdentityHashMap<Win, Shot?>()
        fun rate(w: Win): Shot? {
            if (avoided(t, w.a, w.v, w.width)) return null
            val od = odds(t, mine, black, w.a, w.v, w.tr.pred, w.tr.pocket, vmax)
            // تنجح على الورق وحده: آخر الخيارات
            if (od[0] <= 0.0) return Shot(w.a, w.v, pullFor(w.v, t.maxV), w.tr.ball, w.tr.pocket, w.tr.pred.firstHit, w.width, 0.002 * ease(w.width), false, w.tr.pred, false, 0.0)
            val next = if (black || w.tr.win) 1.0 else plan(t, black, w.tr.pred, vmax, ::out)
            // الأقوى أصعب ضبطاً، وارتداد أو كرة وسيطة أقل دقة من المباشرة
            val soft = 1.0 - 0.12 * (w.v / vmax)
            val bank = banked(w.tr.pred, w.tr.pocket, t.xs, t.ys)
            val plain = w.tr.ball == w.tr.pred.firstHit && !bank
            val firmly = !near(t.doubt, w.a, w.v, w.width) && w.width >= MIN_FIRM && od[0] >= 0.85 &&
                (!bank || (attempt(t, mine, black, w.a, w.v * 0.95).ok && attempt(t, mine, black, w.a, min(w.v * 1.05, vmax)).ok))
            val same = t.keep != null && t.keep.ball == w.tr.ball && t.keep.pocket == w.tr.pocket
            var q = (if (w.tr.win) 1.25 else 1.0) * od[0] * (0.7 + 0.3 * ease(w.width)) * soft * (if (plain) 1.0 else 0.85) * (0.2 + 0.8 * next) * (1.0 - w.tr.bad) *
                (if (same) (if (abs(w.v - t.keep!!.v0) < 0.08 * w.v) 1.12 else 1.06) * (if (t.stay) 1.15 else 1.0) else 1.0) * (if (firmly || !t.firmFirst) 1.0 else 0.6)
            // البيضاء قريبة من الدخول: لا تُختار ما دام غيرها موجوداً
            q *= if (od[1] > 0.0 || risky(t, mine, black, w.a, w.v, w.width, vmax)) 0.15 else clearOfPocket(t, w.a, w.v, vmax)
            return Shot(w.a, w.v, pullFor(w.v, t.maxV), w.tr.ball, w.tr.pocket, w.tr.pred.firstHit, w.width, q, plain, w.tr.pred, firmly, od[0])
        }
        fun pickFrom(some: List<Win>): Shot? {
            val all = synchronized(wins) { some.toList() }
            // ترتيب سريع بالهندسة وحدها، ثم التقييم الكامل لأفضلها
            val top = all.map { it to ease(it.width) * (if (it.direct) 1.0 else 0.8) * (0.45 + 0.55 * (if (black || it.tr.win) 1.0 else nextChance(t, black, it.tr.pred))) }.sortedByDescending { it.second }.map { it.first }.take(24)
            val todo = synchronized(seen) { top.filter { !seen.containsKey(it) } }
            spread(todo.size, workers) { k -> val r = if (cancelled()) null else rate(todo[k]); synchronized(seen) { seen[todo[k]] = r }; !cancelled() }
            return synchronized(seen) { all.mapNotNull { seen[it] }.maxByOrNull { it.score } }
        }
        // الجيب الذي اختاره اللاعب يُحترم ما لم يكن غيره أسهل بوضوح (عندها عليه أن يختار الجيب المقترح)
        fun pick(): Shot? {
            val best = pickFrom(wins) ?: return null
            if (t.rule.called < 0 || best.pocket == t.rule.called) return best
            val his = pickFrom(synchronized(wins) { wins.filter { it.tr.pocket == t.rule.called } }) ?: return if (t.rule.locked) null else best
            if (t.rule.locked) return his
            return if (his.score >= best.score * 0.75) his else best
        }
        var easy = pick()
        if (cancelled()) return null
        if (easy != null && easy.score >= (if (t.rule.bank) 0.2 else 0.34)) return easy

        // 2) لا ضربة مريحة: ارتداد الكرة عن وسادة، أو البيضاء عن وسادة أولاً، أو كرتي تدفع كرة لي
        if (!t.rule.bank) {
            banks(t, tg, on, vmax, workers, ::out) { a, v, r -> widen(a, v, rad(0.05), r, false, 16) }
            if (nine == 0 && !black) for (b in tg) combos(t, b, on, vmax, mine, ::out) { a, v, r -> widen(a, v, rad(0.05), r, false, 16) }
        }
        kicks(t, tg, on, vmax, workers, ::out) { a, v, r -> widen(a, v, rad(0.05), r, false, 16) }
        easy = pick()
        if (cancelled()) return null
        if (easy != null && easy.firm && easy.score >= (if (t.rule.bank) 0.2 else 0.3)) return easy

        // 3) مسح: كل الاتجاهات التي تلمس كرة لي أولاً، مباشرة أو بعد وسادة
        var safe: Win? = null; var safeQ = -1.0; val lock = Any()
        // كل لمس قانوني قريب من إدخال البيضاء: أفضلها، إن لم يوجد غيره
        var last: Win? = null; var lastQ = -1.0
        val near = tg.map { b -> val d = hypot(t.xs[b] - t.xs[t.cue], t.ys[b] - t.ys[t.cue]); Pair(atan2(t.ys[b] - t.ys[t.cue], t.xs[b] - t.xs[t.cue]), asin(min(1.0, 2 * R / max(d, 2 * R)))) }
        val dirs = ArrayList<Double>()
        for ((a, h) in near) { val m = max(8, (deg(2 * h) / 0.35).toInt()).coerceAtMost(110); for (k in 1 until m) dirs.add(a - h + 2 * h * k / m) }
        val cone = dirs.size
        for (k in 0 until 720) { val a = -PI + 2 * PI * k / 720; if (near.none { abs(atan2(sin(a - it.first), cos(a - it.first))) < it.second }) dirs.add(a) }
        // بترتيب متباعد: لو انتهى الوقت قبل نهاية المسح نكون قد جرّبنا كل النواحي لا ناحية واحدة
        val stride = intArrayOf(97, 101, 103).first { dirs.size % it != 0 }
        // نترك وقتاً لتقييم ما وُجد
        fun late() = cancelled() || clock() - t0 > budgetMs * 0.8
        spread(dirs.size, workers) { q ->
            val i = (q * stride) % dirs.size; val a = dirs[i]
            if (late()) return@spread false
            if (t.rule.bank && easyWins(0.8) >= 4) return@spread false
            for (v in if (i < cone) doubleArrayOf(min(420.0, vmax), vmax * 0.85) else doubleArrayOf(min(560.0, vmax))) {
                val r = attempt(t, mine, black, a, v)
                if (r.ok) widen(a, v, rad(0.05), r, false, 16)
                else if (r.legal) {
                    // لمس قانوني بلا إدخال: الأفضل ما يلمس الكرة ممتلئة (يتحمل الخطأ) ويترك فرصة أصعب للخصم
                    val sq = (if (i < cone) 1.0 else 0.3) - 0.5 * nextChance(t, black, r.pred)
                    if (sq > synchronized(lock) { safeQ } && !avoided(t, a, v, 1.0)) {
                        val edge = risky(t, mine, black, a, v, 0.4, vmax)
                        synchronized(lock) {
                            if (edge) { if (sq > lastQ) { lastQ = sq; last = Win(a, 0.0, v, r, i < cone) } }
                            else if (sq > safeQ) { safeQ = sq; safe = Win(a, 0.0, v, r, i < cone) }
                        }
                    }
                }
            }
            true
        }
        if (cancelled()) return null
        val hard = pick() ?: easy
        // فرصة ضئيلة: لمسة قانونية آمنة أفضل من ضربة يغلب عليها الضياع
        if (hard != null && (hard.odds >= 0.1 && hard.score >= 0.004 || safe == null)) return hard
        val s = safe ?: last ?: return hard ?: anything(t, tg, vmax)
        return Shot(s.a, s.v, pullFor(s.v, t.maxV), -1, -1, s.tr.pred.firstHit, 0.0, 0.0, s.direct, s.tr.pred)
    }
}

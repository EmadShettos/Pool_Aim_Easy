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
 * «اقتراح التصويب»: أفضل كرة وجيب واتجاه وقوة لوضع الطاولة الحالي، بقواعد 8 كرات.
 *
 * يقترح فقط: اللاعب هو من يصوّب ويسحب. كل ضربة تُجرَّب في محاكاة اللعبة نفسها (PoolPhysics)، ويُفضَّل ما يتحمّل أكبر خطأ في
 * التصويب، ثم ما يترك البيضاء في موضع جيد للضربة التالية.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android، فيُختبر على الكمبيوتر بنفس الكود الذي يعمل على الهاتف.
 */
object ShotAdvisor {

    /**
     * وضع الطاولة (وحدات الطاولة). ids: رقم كل كرة (0 البيضاء، 8 السوداء، -1 غير معروف). group: مجموعة اللاعب
     * (null = لا خانات لاعبين، أي طاولة التدريب). maxV: أقصى سرعة للعصا المختارة.
     */
    class Table(
        val xs: DoubleArray, val ys: DoubleArray, val cue: Int, val ids: IntArray, val group: BallTypes.Group?,
        val maxV: Double, val spinTop: Double = 0.0, val spinSide: Double = 0.0,
        /** الاقتراح السابق في نفس الدور: يبقى المفضل ما لم يوجد أفضل منه بوضوح، فلا يقفز الاقتراح بين ضربتين متقاربتين */
        val keep: Shot? = null
    )

    /**
     * ضربة مقترحة. ball/pocket: الكرة التي تدخل والجيب (-1 = لا ضربة تُدخل كرة، والمقترح أسلم لمس قانوني).
     * first: أول كرة تلمسها البيضاء. window: عرض نطاق التصويب الناجح كله (درجات). direct: بلا ارتداد ولا كرة وسيطة.
     */
    class Shot(
        val angle: Double, val v0: Double, val pull: Double, val ball: Int, val pocket: Int, val first: Int,
        val window: Double, val score: Double, val direct: Boolean, val pred: PoolPhysics.Prediction
    )

    /** نقطة الدخول في كل جيب، بترتيب جيوب المحاكاة (0 أعلى يسار، 1 أعلى وسط، 2 أعلى يمين، 3 أسفل يمين، 4 أسفل وسط، 5 أسفل يسار) */
    val MOUTH = arrayOf(
        doubleArrayOf(-124.5, -61.0), doubleArrayOf(0.0, -66.0), doubleArrayOf(124.5, -61.0),
        doubleArrayOf(124.5, 61.0), doubleArrayOf(0.0, 66.0), doubleArrayOf(-124.5, 61.0)
    )

    private const val R = PoolPhysics.BALL_R
    private fun deg(r: Double) = r * 180.0 / PI
    private fun rad(d: Double) = d * PI / 180.0

    /** السحب (0–1) الذي يعطي هذه السرعة */
    fun pullFor(v0: Double, maxV: Double): Double { val q = 1.0 - (v0 / maxV).coerceIn(0.0, 1.0); return 1.0 - q * q }

    /** الكرات التي يجوز أن تلمسها البيضاء أولاً */
    fun targets(t: Table): List<Int> {
        val all = t.ids.indices.filter { it != t.cue }
        val black = all.filter { t.ids[it] == 8 }
        val rest = all.filter { t.ids[it] != 8 }
        return when (t.group) {
            BallTypes.Group.SOLID -> all.filter { t.ids[it] in 1..7 }.ifEmpty { black }
            BallTypes.Group.STRIPE -> all.filter { t.ids[it] in 9..15 }.ifEmpty { black }
            BallTypes.Group.BLACK -> black
            BallTypes.Group.OPEN, null -> rest.ifEmpty { black }
        }
    }

    /** هل الكرات ما زالت مرصوصة قبل ضربة البداية؟ */
    private fun racked(t: Table): Boolean {
        val o = t.xs.indices.filter { it != t.cue }
        if (o.size < 9) return false
        val w = o.maxOf { t.xs[it] } - o.minOf { t.xs[it] }; val h = o.maxOf { t.ys[it] } - o.minOf { t.ys[it] }
        return w < 11.0 * R && h < 11.0 * R
    }

    /** الجيب الذي تُدخل فيه هذه المحاكاة كرة للاعب بلا خطأ (الكرة المقترحة prefer أولاً)، أو -1 (للتصويب الحي) */
    fun potted(t: Table, p: PoolPhysics.Prediction, prefer: Int = -1): Int {
        val tg = targets(t)
        if (p.firstHit !in tg) return -1
        val black = tg.all { t.ids[it] == 8 }
        if (p.paths.any { it.pocket >= 0 && (it.index == t.cue || (t.ids.getOrNull(it.index) == 8 && !black)) }) return -1
        val mine = p.paths.filter { it.pocket >= 0 && it.index in tg }
        return (mine.firstOrNull { it.index == prefer } ?: mine.firstOrNull())?.pocket ?: -1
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
            if (potted(t, p) < 0 || p.paths.none { it.index == s.ball && it.pocket == s.pocket }) return null
            mid = p
        }
        return Shot(s.angle, s.v0, s.pull, s.ball, s.pocket, s.first, s.window, s.score, s.direct, mid!!)
    }

    /** نتيجة تجربة: ok = ضربة قانونية أدخلت كرة لي. ball/pocket: ما دخل */
    private class Try(val ok: Boolean, val legal: Boolean, val ball: Int, val pocket: Int, val bad: Double, val pred: PoolPhysics.Prediction)

    private fun attempt(t: Table, mine: BooleanArray, black: Boolean, a: Double, v: Double): Try {
        val p = PoolPhysics.simulateAll(t.xs, t.ys, t.cue, cos(a), sin(a), v, t.spinTop, t.spinSide, maxTime = 14.0)
        val first = p.firstHit
        if (first !in mine.indices || !mine[first]) return Try(false, false, -1, -1, 0.0, p)
        var ball = -1; var pk = -1; var other = 0
        for (b in p.paths) {
            if (b.pocket < 0) continue
            if (b.index == t.cue) return Try(false, false, -1, -1, 0.0, p)
            // السوداء قبل وقتها خسارة
            if (t.ids[b.index] == 8 && !black) return Try(false, false, -1, -1, 0.0, p)
            if (mine[b.index]) { if (ball < 0 || b.index == first) { ball = b.index; pk = b.pocket } } else other++
        }
        return Try(ball >= 0, true, ball, pk, min(0.3, other * 0.1), p)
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

    /** أفضل فرصة هندسية من هذا الوضع (0–1)، لتقييم موضع البيضاء بعد الضربة */
    private fun nextChance(t: Table, black: Boolean, p: PoolPhysics.Prediction): Double {
        val n = t.xs.size
        val xs = t.xs.copyOf(); val ys = t.ys.copyOf(); val on = BooleanArray(n) { true }
        for (q in p.paths) { if (q.pocket >= 0) on[q.index] = false else if (q.moved) { xs[q.index] = q.endX; ys[q.index] = q.endY } }
        val left = targets(t).filter { on[it] }
        val next = if (left.isNotEmpty()) left else if (black) return 1.0 else t.ids.indices.filter { t.ids[it] == 8 && on[it] }
        if (next.isEmpty()) return 1.0
        var best = 0.0; var second = 0.0
        for (b in next) for (k in 0 until 6) {
            val g = direct(xs, ys, on, t.cue, b, k) ?: continue
            val e = ease(g.width * 0.7) * (if (g.cut > 1.05) 0.75 else 1.0)
            if (e > best) { second = best; best = e } else if (e > second) second = e
        }
        return 0.8 * best + 0.2 * second
    }

    private class Win(val a: Double, val width: Double, val v: Double, val tr: Try, val direct: Boolean)

    /**
     * أفضل ضربة. budgetMs: أقصى وقت. cancelled: يوقف البحث فوراً (تغيّرت الطاولة).
     * أولاً الضربات المباشرة، ثم إن لم توجد ضربة مريحة: مسح كل الاتجاهات (ارتداد عن وسادة أو كرة وسيطة)، ثم أسلم لمس قانوني.
     */
    fun best(t: Table, budgetMs: Long, clock: () -> Long, cancelled: () -> Boolean = { false }): Shot? {
        val n = t.xs.size
        if (t.cue !in 0 until n || n < 2) return null
        val tg = targets(t)
        if (tg.isEmpty()) return null
        val black = tg.all { t.ids[it] == 8 }
        val mine = BooleanArray(n); for (i in tg) mine[i] = true
        val on = BooleanArray(n) { true }
        val t0 = clock()
        fun out() = cancelled() || clock() - t0 > budgetMs
        val vmax = t.maxV * 0.985
        // ضربة البداية: الكرات مرصوصة، فلا كرة تُختار. المقترح: كسر قوي نحو أقرب كرة
        if (racked(t)) {
            val b = t.xs.indices.filter { it != t.cue }.minByOrNull { hypot(t.xs[it] - t.xs[t.cue], t.ys[it] - t.ys[t.cue]) } ?: return null
            val a = atan2(t.ys[b] - t.ys[t.cue], t.xs[b] - t.xs[t.cue])
            return Shot(a, t.maxV, 1.0, -1, -1, b, 0.0, 0.0, true, PoolPhysics.simulateAll(t.xs, t.ys, t.cue, cos(a), sin(a), t.maxV, t.spinTop, t.spinSide))
        }
        val wins = ArrayList<Win>()

        /** نطاق النجاح حول زاوية ناجحة: خطوات صغيرة إلى الجانبين حتى أول فشل */
        fun widen(a0: Double, v: Double, step: Double, tr0: Try, direct: Boolean) {
            var lo = a0; var hi = a0
            for (k in 1..60) { val r = attempt(t, mine, black, a0 - k * step, v); if (!r.ok || r.ball != tr0.ball || r.pocket != tr0.pocket) break; lo = a0 - k * step; if (out()) break }
            for (k in 1..60) { val r = attempt(t, mine, black, a0 + k * step, v); if (!r.ok || r.ball != tr0.ball || r.pocket != tr0.pocket) break; hi = a0 + k * step; if (out()) break }
            val mid = (lo + hi) / 2
            val tr = if (abs(mid - a0) < step * 0.25) tr0 else attempt(t, mine, black, mid, v)
            if (tr.ok) wins.add(Win(mid, deg(hi - lo) + deg(step), v, tr, direct)) else wins.add(Win(a0, deg(step), v, tr0, direct))
        }

        // 1) الضربات المباشرة، الأسهل أولاً
        val geos = ArrayList<Geo>()
        for (b in tg) for (p in 0 until 6) direct(t.xs, t.ys, on, t.cue, b, p)?.let { geos.add(it) }
        geos.sortByDescending { it.width }
        for (g in geos.take(14)) {
            // وُجدت ضربات سهلة كافية للمفاضلة بينها: لا داعي لتجربة الأصعب
            if (out() || wins.count { it.width >= 1.5 } >= 12) break
            // سرعة تكفي للوصول (المسافة، والقطع الرفيع ينقل سرعة أقل)، ثم أقوى منها
            val need = sqrt(2.0 * 14.0 * (g.gd + g.od + 25.0) / max(0.12, cos(g.cut) * cos(g.cut))) + 70.0
            for (v in doubleArrayOf(need, need * 1.55, need * 2.2)) {
                val vv = v.coerceIn(150.0, vmax)
                if (out()) break
                // ابحث عن زاوية ناجحة قرب الهندسية: التصادم والدوران يحرفان الكرة قليلاً
                val step = rad(max(0.03, g.width / 7.0))
                var hit: Try? = null; var ha = 0.0
                for (k in 0..8) {
                    val a = g.angle + (if (k % 2 == 0) k / 2 else -(k + 1) / 2) * step
                    val r = attempt(t, mine, black, a, vv)
                    if (r.ok && r.ball == g.ball) { hit = r; ha = a; break }
                    if (out()) break
                }
                hit?.let { widen(ha, vv, rad(max(0.02, g.width / 14.0)), it, true) }
                if (vv >= vmax) break
            }
        }

        fun pick(): Shot? {
            var top: Shot? = null
            for (w in wins.sortedByDescending { it.width }.take(18)) {
                val e = ease(w.width)
                val next = if (black) 1.0 else nextChance(t, black, w.tr.pred)
                // خطأ في السحب ±6%: تبقى الضربة ناجحة؟
                var firm = 1.0
                for (k in doubleArrayOf(0.94, 1.06)) if (!attempt(t, mine, black, w.a, min(w.v * k, vmax)).ok) firm -= 0.18
                // الأقوى أصعب ضبطاً، وارتداد أو كرة وسيطة أقل دقة من المباشرة
                val soft = 1.0 - 0.12 * (w.v / vmax)
                val plain = w.tr.ball == w.tr.pred.firstHit && !banked(w.tr.pred, w.tr.pocket, t.xs, t.ys)
                val same = t.keep != null && t.keep.ball == w.tr.ball && t.keep.pocket == w.tr.pocket
                val score = e * firm * soft * (if (plain) 1.0 else 0.75) * (0.72 + 0.28 * next) * (1.0 - w.tr.bad) * (if (same) (if (abs(w.v - t.keep!!.v0) < 0.08 * w.v) 1.16 else 1.12) else 1.0)
                if (score > (top?.score ?: -1.0)) top = Shot(w.a, w.v, pullFor(w.v, t.maxV), w.tr.ball, w.tr.pocket, w.tr.pred.firstHit, w.width, score, plain, w.tr.pred)
            }
            return top
        }
        val easy = pick()
        if (cancelled()) return null
        if (easy != null && easy.score >= 0.38) return easy

        // 2) مسح: كل الاتجاهات التي تلمس كرة لي أولاً، مباشرة أو بعد وسادة
        var safe: Win? = null; var safeQ = -1.0
        val near = tg.map { b -> val d = hypot(t.xs[b] - t.xs[t.cue], t.ys[b] - t.ys[t.cue]); Pair(atan2(t.ys[b] - t.ys[t.cue], t.xs[b] - t.xs[t.cue]), asin(min(1.0, 2 * R / max(d, 2 * R)))) }
        val dirs = ArrayList<Double>()
        for ((a, h) in near) { val m = max(8, (deg(2 * h) / 0.35).toInt()).coerceAtMost(110); for (k in 1 until m) dirs.add(a - h + 2 * h * k / m) }
        val cone = dirs.size
        for (k in 0 until 720) { val a = -PI + 2 * PI * k / 720; if (near.none { abs(atan2(sin(a - it.first), cos(a - it.first))) < it.second }) dirs.add(a) }
        // بترتيب متباعد: لو انتهى الوقت قبل نهاية المسح نكون قد جرّبنا كل النواحي لا ناحية واحدة
        val stride = intArrayOf(97, 101, 103).first { dirs.size % it != 0 }
        for (q in dirs.indices) {
            val i = (q * stride) % dirs.size; val a = dirs[i]
            if (out()) break
            for (v in if (i < cone) doubleArrayOf(min(420.0, vmax), vmax * 0.85) else doubleArrayOf(min(560.0, vmax))) {
                val r = attempt(t, mine, black, a, v)
                if (r.ok) widen(a, v, rad(0.05), r, false)
                else if (r.legal) {
                    // لمس قانوني بلا إدخال: الأفضل ما يلمس الكرة ممتلئة (يتحمل الخطأ) ويترك فرصة أصعب للخصم
                    val q = (if (i < cone) 1.0 else 0.3) - 0.5 * nextChance(t, black, r.pred)
                    if (q > safeQ) { safeQ = q; safe = Win(a, 0.0, v, r, i < cone) }
                }
            }
        }
        if (cancelled()) return null
        (pick() ?: easy)?.let { return it }
        val s = safe ?: return null
        return Shot(s.a, s.v, pullFor(s.v, t.maxV), -1, -1, s.tr.pred.firstHit, 0.0, 0.0, s.direct, s.tr.pred)
    }
}

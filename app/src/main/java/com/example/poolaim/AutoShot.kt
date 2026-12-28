package com.example.poolaim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * التسديد التلقائي على طاولة التدريب فقط: ينفّذ ضربة «اقتراح التصويب» بإصبع افتراضي.
 *
 * لا يعمل في أي مباراة على الإنترنت. كل حركة، ومنها ترك العصا، تحتاج إثباتاً حاضراً في آخر صورة أن الطاولة طاولة تدريب (BallTypes.isPractice)،
 * وأي شك يوقفه: يعيد العصا إلى مكانها ولا يطلقها.
 *
 * لا يفترض شيئاً عن حساسية اللعبة: يحرّك، ينظر إلى الشاشة، يصحّح، حتى يطابق الاتجاه والقوة المقترحين.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android، فيُختبر على الكمبيوتر بنفس الكود الذي يعمل على الهاتف.
 */
class AutoShot(private val hands: Hands) {

    /** الإصبع. الإحداثيات بكسلات الصورة الملتقطة */
    interface Hands {
        /**
         * يمر على النقاط بسرعة ثابتة خلال ms. first: لمسة جديدة (وإلا فهي تكملة لإصبع باقٍ على الشاشة). more: يبقى الإصبع على الشاشة بعدها.
         * done(false): لم تتم (المستخدم لمس الشاشة، أو رُفضت). ترجع false إن لم تبدأ أصلاً (ولا يُستدعى done).
         */
        fun stroke(xs: DoubleArray, ys: DoubleArray, ms: Long, first: Boolean, more: Boolean, done: (Boolean) -> Unit): Boolean
    }

    /** ما تراه القراءة الآن. bar: مواضع شريط القوة (NaN = غير معروف). practice: آخر صورة تثبت أنها طاولة تدريب */
    class Look(
        val now: Long, val practice: Boolean, val shown: Boolean, val pulling: Boolean,
        /** الاتجاه الحالي (راديان)، ومقدار السحب الحالي (0–1) */
        val aim: Double, val pull: Double,
        val shot: ShotAdvisor.Shot?, val shotId: Int,
        /** التصويب الحالي (وبالسحب الحالي أثناء السحب) يُدخل كرة بهامش أمان */
        val sure: Boolean,
        val geom: TableGeom, val cueX: Double, val cueY: Double,
        val barX: Double, val barRest: Double, val barEnd: Double,
        /** مستطيلات لا تُلمس (أيقونات التطبيق): x0, y0, x1, y1 */
        val blocked: List<DoubleArray> = emptyList()
    )

    enum class State { OFF, WAIT, AIM, PULL, SHOT }

    /** سبب التوقف، لعرضه للمستخدم */
    enum class Stop { USER, NOT_PRACTICE, CANNOT_AIM, CANNOT_PULL, REFUSED }

    var state = State.OFF
        private set

    /** يُستدعى مرة واحدة حين يتوقف من نفسه */
    var onStop: ((Stop) -> Unit)? = null

    private var busy = false
    private var gen = 0
    private var readyAt = 0L
    private var waitUntil = 0L
    private var readyId = -1
    private var moves = 0
    private var fixes = 0
    private var misses = 0
    private var down = false
    private var fingerY = 0.0
    private var pullStep = 0
    private var shotAt = 0L
    private var last: Look? = null

    // ما تعلّمه عن حساسية اللعبة: درجات لكل بكسل على عجلة الضبط (بطيئة / سريعة)، ودرجات لكل درجة على الطاولة، ونسبة السحب لحركة الإصبع
    private val wheel = doubleArrayOf(0.004, 0.015)
    private var sweep = 1.0
    /** العصا تتجه فوراً نحو موضع اللمس (خيار في بعض الإعدادات)، بدل أن تدور بمقدار دوران الإصبع فقط */
    private var jumps = false
    private var fromDir = 0.0
    private var draw = 1.0
    private var wheelDead = 0
    private var before = Double.NaN
    private var kind = 0
    private var amount = 0.0

    private var stopping = false

    private var again = false

    fun start() {
        if (state != State.OFF) return
        // إيقاف سابق ما زال يعيد العصا إلى مكانها: يبدأ بعده
        if (stopping) { again = true; return }
        state = State.WAIT; readyId = -1; readyAt = 0L; misses = 0; wheelDead = 0; waitUntil = 0L
    }

    /** إيقاف فوري. إن كان الإصبع ساحباً العصا يعيدها إلى مكانها أولاً ثم يرفعه، فلا تُطلق */
    fun stop() {
        again = false
        if (state == State.OFF) return
        val l = last
        state = State.OFF
        // حركة السحب جارية الآن: تكتمل أولاً، فقطعها في منتصفها قد يُطلق العصا
        if (busy && down) { stopping = true; return }
        gen++; busy = false
        if (down && l != null) letGo(l)
        down = false
    }

    private fun fail(why: Stop) { stop(); onStop?.invoke(why) }

    /** يعيد العصا إلى أول الشريط ثم يرفع الإصبع: إلغاء بلا ضربة */
    private fun letGo(l: Look) {
        val x = l.barX; val y0 = fingerY; val y1 = l.barRest - 12.0
        down = false
        hands.stroke(doubleArrayOf(x, x), doubleArrayOf(y0, y1), 220L, first = false, more = false) { }
    }

    private fun send(xs: DoubleArray, ys: DoubleArray, ms: Long, first: Boolean, more: Boolean, then: () -> Unit) {
        val g = gen
        busy = true
        val ok = hands.stroke(xs, ys, ms, first, more) { fine ->
            val l = last
            if (g == gen && stopping) {
                stopping = false; busy = false; gen++
                if (fine && down && l != null) letGo(l)
                down = false
                if (again) { again = false; start(); waitUntil = (l?.now ?: 0L) + 900L }
            } else if (g == gen) {
                busy = false
                if (fine) then() else { down = false; fail(Stop.USER) }
            }
        }
        if (!ok && g == gen) { busy = false; down = false; stopping = false; fail(Stop.REFUSED) }
    }

    private fun deg(r: Double) = r * 180.0 / PI
    private fun diff(a: Double, b: Double) = atan2(sin(a - b), cos(a - b))

    /** يُستدعى كل 50–100 ملّي ثانية تقريباً، على خيط القراءة نفسه */
    fun step(l: Look) {
        last = l
        if (state == State.OFF || busy) return
        // الإثبات قبل كل حركة
        if (!l.practice && state != State.WAIT && state != State.SHOT) { fail(Stop.NOT_PRACTICE); return }
        if (l.now < waitUntil) return
        when (state) {
            State.WAIT -> waiting(l)
            State.AIM -> aiming(l)
            State.PULL -> pulling(l)
            State.SHOT -> {
                if (!l.shown) { state = State.WAIT; readyId = -1; misses = 0 }
                else if (l.now - shotAt > 2500L) {
                    // تُرك الإصبع ولم تتحرك الكرات
                    if (++misses >= 2) fail(Stop.CANNOT_PULL) else { state = State.WAIT; readyId = -1 }
                }
            }
            State.OFF -> Unit
        }
    }

    private fun waiting(l: Look) {
        val s = l.shot
        if (!l.practice || !l.shown || l.pulling || s == null || l.barX.isNaN() || l.barRest.isNaN()) { readyId = -1; return }
        if (readyId != l.shotId) { readyId = l.shotId; readyAt = l.now; return }
        // الاقتراح ثابت منذ لحظات (وفرصة لمن يريد أن يوقفه)
        if (l.now - readyAt < 700L) return
        state = State.AIM; moves = 0; before = Double.NaN; kind = 0
    }

    private fun tolerance(s: ShotAdvisor.Shot) = if (s.pocket < 0) 0.3 else (s.window * 0.2).coerceIn(0.03, 0.12)

    private fun aiming(l: Look) {
        val s = l.shot
        if (!l.shown || s == null || l.pulling) { state = State.WAIT; readyId = -1; return }
        learn(l)
        val err = deg(diff(s.angle, l.aim))
        // بعد عدة محاولات يُكتفى بمطابقة الاتجاه المقترح: ضربة ارتداد ضيقة قد لا تبلغ هامش الأمان أبداً، والتدريب لا يخسر شيئاً
        if (abs(err) <= tolerance(s) && (s.pocket < 0 || l.sure || moves >= 8)) { state = State.PULL; pullStep = 0; fixes = 0; return }
        if (++moves > 18) { fail(Stop.CANNOT_AIM); return }
        // قريب جداً من الاتجاه لكن المحاكاة لا تضمن الضربة بعد: خطوة صغيرة نحو المنتصف
        val want = if (abs(err) < 0.02) 0.02 * (if (err < 0) -1 else 1) else err
        before = l.aim
        if (abs(want) > 3.0 || wheelDead >= 2) turnOnTable(l, want) else turnWheel(l, want)
    }

    /** مقارنة ما حدث بما طُلب في الحركة السابقة */
    private fun learn(l: Look) {
        if (before.isNaN() || kind == 0) return
        val got = deg(diff(l.aim, before))
        when (kind) {
            1, 2 -> {
                val k = got / amount
                if (abs(got) < 0.004 && abs(amount) >= 12.0) { wheelDead++; wheel[kind - 1] = wheel[kind - 1] * 0.6 }
                else if (abs(k) in 0.0004..0.12) { wheelDead = 0; wheel[kind - 1] = if (k * wheel[kind - 1] < 0) k else wheel[kind - 1] * 0.35 + k * 0.65 }
            }
            3 -> {
                val k = got / amount
                val j = deg(diff(l.aim, fromDir)) / amount
                if (jumps) {
                    if (j in 0.3..3.0) sweep = sweep * 0.3 + j * 0.7
                    else if (abs(deg(diff(l.aim, fromDir))) > 25.0) { jumps = false; sweep = 1.0 }
                } else if (k !in 0.55..1.7 && j in 0.55..1.7 && abs(deg(diff(fromDir, before))) > 12.0) jumps = true
                // حركة صغيرة: دقة القراءة لا تكفي لقياس النسبة
                else if (abs(amount) > 2.0 && k in 0.3..3.0) sweep = sweep * 0.3 + k * 0.7
            }
        }
        before = Double.NaN; kind = 0
    }

    private fun hits(l: Look, x: Double, y: Double) = l.blocked.any { x >= it[0] - 6 && x <= it[2] + 6 && y >= it[1] - 6 && y <= it[3] + 6 }

    /** عجلة الضبط الدقيق بجانب الطاولة: الإصبع للأسفل يزيد الزاوية. الحركة البطيئة أدق */
    private fun turnWheel(l: Look, err: Double) {
        val g = l.geom
        val fast = abs(err) > 0.8
        val k = if (fast) 1 else 0
        val speed = if (fast) 350.0 else 110.0
        val lim = 105.0 * g.scale * 0.8
        // لا نتجاوز الهدف: الباقي تكمله حركة أصغر
        var dy = err * (if (abs(err) > 0.25) 0.85 else 1.0) / wheel[k]
        dy = dy.coerceIn(-lim, lim)
        if (abs(dy) < 5.0) dy = if (dy < 0) -5.0 else 5.0
        // العجلة على الجانب المقابل لشريط القوة
        val x = g.cx + (if (l.barX > g.cx) -173.8 else 173.8) * g.scale
        val top = g.pxY(-50.0); val bottom = g.pxY(54.0)
        // أول موضع لا يمر بأيقونة
        var y0 = Double.NaN
        for (c in doubleArrayOf(0.5, 0.35, 0.65, 0.2, 0.8, 0.08, 0.92)) {
            val m = top + (bottom - top) * c; val a = m - dy / 2; val b = m + dy / 2
            if (min(a, b) < top || max(a, b) > bottom) continue
            if ((0..8).none { hits(l, x, a + (b - a) * it / 8.0) }) { y0 = a; break }
        }
        if (y0.isNaN()) { wheelDead = 2; turnOnTable(l, err); return }
        kind = k + 1; amount = dy
        val n = 7
        send(DoubleArray(n) { x }, DoubleArray(n) { y0 + dy * it / (n - 1) }, (abs(dy) / speed * 1000).toLong().coerceIn(120L, 2500L), first = true, more = false) { waitUntil = (last?.now ?: 0L) + 320L }
    }

    /** سحب على الطاولة حول البيضاء: العصا تدور بمقدار ما يدور الإصبع حولها */
    private fun turnOnTable(l: Look, err: Double) {
        val g = l.geom; val R = g.ballR
        // العصا تتبع موضع اللمس: لمسة قصيرة تنتهي عند الاتجاه المطلوب نفسه
        val turn = if (jumps) (if (err < 0) -8.0 else 8.0) else (err / sweep).coerceIn(-170.0, 170.0)
        val aimTo = l.aim + err * PI / 180.0
        var path: Pair<DoubleArray, DoubleArray>? = null
        val x0 = g.pxX(-127.0) + 1.5 * R; val x1 = g.pxX(127.0) - 1.5 * R; val y0 = g.pxY(-63.5) + 1.5 * R; val y1 = g.pxY(63.5) - 1.5 * R
        // قد يكون الاتجاه نحو وسادة قريبة جداً: اللمس على إطار الطاولة مقبول هنا
        val pad = if (jumps) 5.0 * R else 0.0
        search@ for (r in doubleArrayOf(17.0, 13.0, 10.0, 7.5, 6.0, 4.5)) for (off in 0..(if (jumps) 0 else 11)) {
            // نبدأ من اتجاه العصا نفسه إن أمكن: لو كانت اللعبة تدير العصا نحو موضع اللمس فلن يتغير شيء
            val a0 = if (jumps) aimTo - turn * sweep * PI / 180.0 else l.aim + (if (off % 2 == 0) 1 else -1) * ((off + 1) / 2) * PI / 6
            val n = max(3, (abs(turn) / 4).toInt() + 2)
            val xs = DoubleArray(n); val ys = DoubleArray(n)
            var ok = true
            for (i in 0 until n) {
                val a = a0 + turn * PI / 180.0 * i / (n - 1)
                xs[i] = l.cueX + r * R * cos(a); ys[i] = l.cueY + r * R * sin(a)
                if (xs[i] < x0 - pad || xs[i] > x1 + pad || ys[i] < y0 - pad || ys[i] > y1 + pad || hits(l, xs[i], ys[i])) { ok = false; break }
            }
            if (ok) { path = Pair(xs, ys); fromDir = a0; break@search }
        }
        val p = path
        if (p == null) {
            // لا متسع لكل الدوران: نصفه الآن والباقي بعده
            if (abs(turn) > 12.0 && !jumps) turnOnTable(l, err / 2) else fail(Stop.CANNOT_AIM)
            return
        }
        kind = 3; amount = turn
        var len = 0.0; for (i in 1 until p.first.size) len += hypot(p.first[i] - p.first[i - 1], p.second[i] - p.second[i - 1])
        send(p.first, p.second, (len / 0.9).toLong().coerceIn(260L, 1100L), first = true, more = false) { waitUntil = (last?.now ?: 0L) + 320L }
    }

    private fun pulling(l: Look) {
        val s = l.shot
        val goal = s?.pull ?: 0.0
        val travel = l.barEnd - l.barRest
        if (!down) {
            if (s == null || travel < 40.0) { state = State.WAIT; readyId = -1; return }
            fingerY = l.barRest + 4.0
            val y1 = l.barRest + 4.0 + goal * travel * draw
            down = true
            val from = fingerY; fingerY = y1
            send(doubleArrayOf(l.barX, l.barX), doubleArrayOf(from, y1), (260 + 420 * goal).toLong(), first = true, more = true) { waitUntil = (last?.now ?: 0L) + 300L }
            return
        }
        // الإصبع على الشريط والعصا مسحوبة
        if (s == null || !l.pulling) {
            // لم يستجب الشريط (أو اختفت القراءة): ننتظر قليلاً ثم نلغي
            if (++pullStep > 6) { letGo(l); waitUntil = l.now + 700L; if (++misses >= 2) fail(Stop.CANNOT_PULL) else { state = State.WAIT; readyId = -1 } } else waitUntil = l.now + 120L
            return
        }
        val e = goal - l.pull
        val full = goal > 0.985 && l.pull > 0.975
        if (abs(e) > 0.012 && !full && fixes < 7) {
            fixes++
            val moved = fingerY - (l.barRest + 4.0)
            // نسبة حركة الإصبع إلى السحب، من هذه السحبة نفسها
            if (fixes == 1 && l.pull > 0.15 && moved > 30) draw = (moved / (l.pull * travel)).coerceIn(0.5, 1.8)
            val y1 = (fingerY + (if (fixes < 4) e else e * 0.6) * travel * draw).coerceIn(l.barRest - 5.0, l.barEnd + travel * 0.25)
            val from = fingerY; fingerY = y1
            send(doubleArrayOf(l.barX, l.barX), doubleArrayOf(from, y1), (abs(y1 - from) * 6).toLong().coerceIn(120L, 500L), first = false, more = true) { waitUntil = (last?.now ?: 0L) + 280L }
            return
        }
        val err = deg(diff(s.angle, l.aim))
        val good = (abs(e) <= 0.03 || full) && abs(err) <= tolerance(s) * 1.6 + 0.01 && (s.pocket < 0 || l.sure || moves >= 8)
        if (!good) {
            letGo(l); waitUntil = l.now + 700L
            if (++misses >= 3) fail(Stop.CANNOT_PULL) else { state = State.WAIT; readyId = -1 }
            return
        }
        // رفع الإصبع = إطلاق الضربة. الإثبات فُحص في أول step لهذه اللحظة
        down = false
        state = State.SHOT; shotAt = l.now
        send(doubleArrayOf(l.barX, l.barX), doubleArrayOf(fingerY, fingerY), 40L, first = false, more = false) { shotAt = last?.now ?: 0L; waitUntil = shotAt + 200L }
    }
}

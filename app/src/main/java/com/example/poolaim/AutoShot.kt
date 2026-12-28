package com.example.poolaim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * التسديد التلقائي على طاولات التدريب فقط: ينفّذ ضربة «اقتراح التصويب» بإصبع افتراضي.
 *
 * لا يعمل في أي مباراة على الإنترنت. كل حركة، ومنها ترك العصا، تحتاج إثباتاً حاضراً في آخر صورة أن الطاولة طاولة تدريب
 * (BallTypes.isPractice). بلا إثبات لا يتحرك، وإن كانت العصا مسحوبة يعيدها إلى مكانها ولا يطلقها.
 *
 * لا يتوقف من نفسه: خط اختفى، أو لمسة من المستخدم، أو حركة لم تنجح = ينتظر لحظة ويكمل. يوقفه زر ⏸ وحده (أو إلغاء الإذن).
 *
 * الحركة تُحسب ولا تُجرَّب: قيس على هاتف حقيقي أن العجلة تدير العصا بسرعة تتناسب مع مربع سرعة الإصبع، وأن السحب على الطاولة
 * يديرها بقدر دوران الإصبع حول البيضاء. ثم تُصحَّح بما يُقرأ من الشاشة بعد كل حركة.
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
        val blocked: List<DoubleArray> = emptyList(),
        /** دور اللاعب والكرات ساكنة، لكن خط التصويب لا يُقرأ الآن */
        val quiet: Boolean = false,
        /** اللعبة تنتظر اختيار جيب */
        val choosing: Boolean = false,
        /** الجيب المختار في اللعبة: -2 = لا يلزم اختيار، -1 = لم يُختر بعد */
        val called: Int = -2
    )

    enum class State { OFF, WAIT, AIM, PULL, SHOT }

    var state = State.OFF
        private set

    /** الإذن غير مفعّل: السبب الوحيد لتوقفه من نفسه */
    var onRefused: (() -> Unit)? = null
    /** لُمس جيب آخر مرتين ولم يتغير الاختيار: الضربة يجب أن تكون إلى الجيب المختار وحده */
    var onPocketFixed: (() -> Unit)? = null

    private var busy = false
    private var gen = 0
    private var readyAt = 0L
    private var waitUntil = 0L
    private var readyId = -1
    private var last: Look? = null
    private var refusals = 0

    // الإصبع على شريط القوة
    private var down = false
    private var fingerY = 0.0
    private var stopping = false
    private var again = false

    // ما تعلّمه عن حساسية اللعبة
    /** العجلة: زاوية الدوران (درجات) = c × المسافة² ÷ الزمن (بكسل، ثانية). [0] للحركات الصغيرة و[1] للكبيرة */
    private val wheel = doubleArrayOf(WHEEL, WHEEL)
    private var wheelSign = 1.0
    private var wheelWrong = 0
    private var wheelDead = 0
    /** السحب على الطاولة: درجات العصا لكل درجة يدورها الإصبع */
    private var sweep = 1.0
    /** العصا تتجه فوراً نحو موضع اللمس (خيار في بعض الإعدادات)، بدل أن تدور بمقدار دوران الإصبع فقط */
    private var jumps = false
    private var fromDir = 0.0
    /** حركة الإصبع على شريط القوة لكل سحب مقروء */
    private var draw = 1.0

    // الضربة الحالية
    private var moves = 0
    private var before = Double.NaN
    private var kind = 0
    private var amount = 0.0
    private var dist = 0.0
    private var secs = 0.0
    private var expect = 0.0
    /** الاتجاه المتوقع: آخر ما قُرئ، ومعه ما يُنتظر من الحركات التي لم تُقرأ نتيجتها */
    private var est = Double.NaN
    private var endAt = 0L
    private var seenAim = Double.NaN
    private var steady = 0
    private var blindAt = 0L
    private var nudges = 0
    private var blindMoves = 0
    private var blind = false
    private var goal = 0.0
    private var aimGoal = 0.0
    private var fixes = 0
    private var misses = 0
    private var strokeAt = 0L
    private var seenPull = Double.NaN
    private var pullSteady = 0
    private var noProofAt = 0L
    private var shotAt = 0L
    private var taps = 0
    private var tapped = -1
    private var fixed = false
    private var chooseFrom = 0L

    fun start() {
        if (state != State.OFF) return
        // إيقاف سابق ما زال يعيد العصا إلى مكانها: يبدأ بعده
        if (stopping) { again = true; return }
        rest(); waitUntil = 0L; refusals = 0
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

    /** الطاولة لم تعد تُقرأ (خرج من اللعبة، أو نافذة فوقها): لا حركة. وإن كانت العصا مسحوبة تعود إلى مكانها */
    fun lost() {
        if (state == State.OFF || busy) return
        val l = last
        if (down && l != null) letGo(l)
        down = false
        rest(); est = Double.NaN
    }

    /** انتظار ضربة جديدة */
    private fun rest() {
        state = State.WAIT; readyId = -1; moves = 0; nudges = 0; blindMoves = 0; blind = false; blindAt = 0L; misses = 0; before = Double.NaN; kind = 0
    }

    /** يعيد العصا إلى أول الشريط ثم يرفع الإصبع: إلغاء بلا ضربة */
    private fun letGo(l: Look) {
        val x = l.barX; val y0 = fingerY; val y1 = l.barRest - 12.0
        down = false
        val g = gen
        busy = true
        if (!hands.stroke(doubleArrayOf(x, x), doubleArrayOf(y0, y1), 180L, first = false, more = false) { if (g == gen) busy = false }) busy = false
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
                if (again) { again = false; start(); waitUntil = (l?.now ?: 0L) + 700L }
            } else if (g == gen) {
                busy = false; refusals = 0
                if (fine) then()
                // المستخدم لمس الشاشة: نترك له اللعب لحظة ثم نكمل
                else { down = false; rest(); est = Double.NaN; waitUntil = (l?.now ?: 0L) + USER_PAUSE }
            }
        }
        if (!ok && g == gen) {
            busy = false; down = false; stopping = false
            rest(); waitUntil = (last?.now ?: 0L) + 500L
            if (++refusals >= 4) { state = State.OFF; onRefused?.invoke() }
        }
    }

    private fun deg(r: Double) = r * 180.0 / PI
    private fun rad(d: Double) = d * PI / 180.0
    private fun diff(a: Double, b: Double) = atan2(sin(a - b), cos(a - b))
    private fun nowIs() = last?.now ?: 0L

    /** يُستدعى كل 30–70 ملّي ثانية تقريباً، على خيط القراءة نفسه */
    fun step(l: Look) {
        last = l
        if (l.shown) {
            steady = if (!seenAim.isNaN() && abs(deg(diff(l.aim, seenAim))) < 0.05) steady + 1 else 0
            seenAim = l.aim
            // أثناء الحركة وبعدها بلحظة تبقى القيمة المتوقعة كما هي: الصورة تصل متأخرة قليلاً، فما يُقرأ عندها ليس النهاية
            if (!busy && l.now - endAt >= 200L) est = l.aim
        } else { steady = 0; seenAim = Double.NaN }
        if (l.pulling) { pullSteady = if (!seenPull.isNaN() && abs(l.pull - seenPull) < 0.008) pullSteady + 1 else 0; seenPull = l.pull } else { pullSteady = 0; seenPull = Double.NaN }
        if (state == State.OFF || busy) return
        // الإثبات قبل كل حركة. لحظة بلا إثبات (العصا تمر فوق صورة اللاعب): ننتظر. أطول منها: نلغي السحب ولا نتحرك
        if (!l.practice) {
            if (noProofAt == 0L) noProofAt = l.now
            if (l.now - noProofAt > 400L) { if (down) letGo(l); if (state != State.WAIT) rest() }
            return
        }
        noProofAt = 0L
        if (l.now < waitUntil) return
        when (state) {
            State.WAIT -> waiting(l)
            State.AIM -> aiming(l)
            State.PULL -> pulling(l)
            State.SHOT -> if ((!l.shown && !l.quiet) || l.now - shotAt > 1800L) { rest(); fixed = false; taps = 0; tapped = -1 }
            State.OFF -> Unit
        }
    }

    private fun waiting(l: Look) {
        val s = l.shot
        if (l.choosing) {
            if (chooseFrom == 0L) chooseFrom = l.now
            // الجيب المقترح، أو بعد خمس ثوانٍ بلا اقتراح أي جيب كي تستمر اللعبة
            if (s != null && s.pocket >= 0) tapPocket(l, s.pocket) else if (l.now - chooseFrom > (if (s != null) 600L else 5000L)) tapPocket(l, s?.let { nearest(l, it) } ?: 4)
            return
        }
        chooseFrom = 0L
        if (s == null || l.pulling || (!l.shown && !l.quiet) || l.barX.isNaN() || l.barRest.isNaN()) { readyId = -1; return }
        if (readyId != l.shotId) { readyId = l.shotId; readyAt = l.now }
        if (l.now - readyAt < 100L) return
        if (otherPocket(l, s)) return
        state = State.AIM; moves = 0; nudges = 0; blindMoves = 0; blind = false; blindAt = 0L; before = Double.NaN; kind = 0
        aiming(l)
    }

    /** الجيب المختار في اللعبة غير جيب الضربة: نلمس الصحيح. إن لم يتغير بعد مرتين فالضربة إلى المختار نفسه */
    private fun otherPocket(l: Look, s: ShotAdvisor.Shot): Boolean {
        if (l.called < 0 || s.pocket < 0 || l.called == s.pocket || fixed) return false
        if (tapped != s.pocket) { tapped = s.pocket; taps = 0 }
        if (taps >= 2) { fixed = true; readyId = -1; onPocketFixed?.invoke(); return true }
        taps++
        tapPocket(l, s.pocket)
        return true
    }

    private fun nearest(l: Look, s: ShotAdvisor.Shot): Int {
        val p = s.pred.paths.firstOrNull { it.index == s.first } ?: return 4
        return ShotAdvisor.MOUTH.indices.minByOrNull { hypot(ShotAdvisor.MOUTH[it][0] - p.endX, ShotAdvisor.MOUTH[it][1] - p.endY) } ?: 4
    }

    private fun tapPocket(l: Look, p: Int) {
        val c = ChetoEngine.pocketMark(l.geom, p); val r = l.geom.ballR
        // وسط الجيب، أو قربه إن غطته إحدى أيقوناتنا
        val at = listOf(0.0 to 0.0, -0.7 to 0.0, 0.7 to 0.0, 0.0 to -0.7, 0.0 to 0.7).map { doubleArrayOf(c[0] + it.first * r, c[1] + it.second * r) }.firstOrNull { !hits(l, it[0], it[1]) } ?: return
        send(doubleArrayOf(at[0], at[0] + 1.0), doubleArrayOf(at[1], at[1]), 60L, first = true, more = false) { waitUntil = nowIs() + 450L }
    }

    private fun tolerance(s: ShotAdvisor.Shot) = if (s.pocket < 0) 0.35 else (s.window * 0.16).coerceIn(0.03, 0.2)

    /** انتهت آخر حركة وثبتت العصا على اتجاه واحد؟ */
    private fun settled(l: Look): Boolean {
        val t = l.now - endAt
        if (t >= 380L) return true
        if (t < 90L || steady < 1) return false
        // الاتجاه كما كان قبل الحركة: الصورة الجديدة لم تصل بعد
        return before.isNaN() || abs(expect) < 0.1 || abs(deg(diff(l.aim, before))) > abs(expect) * 0.2
    }

    private fun aiming(l: Look) {
        val s = l.shot
        if (s == null || l.pulling || (!l.shown && !l.quiet)) {
            // الاقتراح يُحسب من جديد، أو الكرات تتحرك: ننتظر قليلاً بدل البدء من الصفر
            if (blindAt == 0L) blindAt = l.now
            if (l.now - blindAt > 700L) rest()
            return
        }
        if (otherPocket(l, s)) { state = State.WAIT; return }
        if (!l.shown) { unseen(l, s); return }
        blindAt = 0L
        if (!settled(l)) return
        learn(l)
        val err = deg(diff(s.angle, l.aim))
        // المحاكاة تضمن الضربة، أو طابقنا الاتجاه المقترح نفسه، أو جرّبنا بما يكفي: ضربة ارتداد ضيقة قد لا تبلغ هامش الأمان أبداً
        if (abs(err) <= tolerance(s) && (s.pocket < 0 || l.sure || abs(err) <= 0.02 || moves >= 5)) { startPull(l, s, false); return }
        if (++moves > 12) {
            // ما تعلمناه خاطئ على الأرجح: نبدأ من القيم المقيسة
            moves = 0; wheel.fill(WHEEL); wheelSign = 1.0; wheelDead = 0; sweep = 1.0; jumps = false
        }
        val want = if (abs(err) < 0.015) 0.015 * (if (err < 0) -1 else 1) else err
        before = l.aim
        // اللمس على الطاولة لم يصل بعد عدة محاولات: العجلة وحدها، ولو على مراحل
        if (moves >= 5 && abs(want) > 4.0 && wheelDead < 2) turnWheel(l, l.aim, want.coerceIn(-14.0, 14.0))
        else if (abs(want) > 4.0 || wheelDead >= 2) turnOnTable(l, l.aim, want) else turnWheel(l, l.aim, want)
    }

    /**
     * خط التصويب لا يُقرأ (الدائرة فوق البيضاء، أو كرة ملاصقة لها). غالباً يعود وحده. وإلا نحرك العصا حتى يظهر،
     * وإن كان لا يظهر عند هذا الاتجاه نفسه نكمل بالحساب من آخر اتجاه قُرئ.
     */
    private fun unseen(l: Look, s: ShotAdvisor.Shot) {
        if (blindAt == 0L) blindAt = l.now
        if (l.now - max(blindAt, endAt) < 420L) return
        before = Double.NaN; kind = 0
        val e = if (est.isNaN()) Double.NaN else deg(diff(s.angle, est))
        if (!e.isNaN() && (abs(e) < 0.35 || (nudges >= 3 && blindMoves >= 3))) { startPull(l, s, true); return }
        if (!e.isNaN() && nudges >= 2) {
            blindMoves++
            if (abs(e) > 4.0) turnOnTable(l, est, e) else turnWheel(l, est, e)
            return
        }
        val by = doubleArrayOf(14.0, -30.0, 55.0, -80.0)[nudges % 4]
        nudges++
        turnOnTable(l, if (est.isNaN()) 0.0 else est, by)
    }

    /** مقارنة ما حدث بما طُلب في الحركة السابقة */
    private fun learn(l: Look) {
        if (before.isNaN() || kind == 0) return
        val got = deg(diff(l.aim, before))
        when (kind) {
            1, 2 -> {
                if (abs(amount) > 0.08 && abs(got) < abs(amount) * 0.12) wheelDead++
                else if (abs(got) > 0.02) {
                    wheelDead = 0
                    if (got * amount < 0) { if (++wheelWrong >= 2) { wheelSign = -wheelSign; wheelWrong = 0 } }
                    else {
                        wheelWrong = 0
                        val c = abs(got) * secs / (dist * dist)
                        // قراءة حركة صغيرة جداً لا تكفي للقياس
                        if (abs(got) > 0.04 && c > WHEEL * 0.12 && c < WHEEL * 9) wheel[kind - 1] = wheel[kind - 1] * 0.4 + c * 0.6
                    }
                }
            }
            3 -> {
                val k = got / amount
                val j = deg(diff(l.aim, fromDir)) / amount
                if (jumps) {
                    if (j in 0.3..3.0) sweep = sweep * 0.3 + j * 0.7
                    else if (abs(deg(diff(l.aim, fromDir))) > 25.0) { jumps = false; sweep = 1.0 }
                } else if (k !in 0.55..1.7 && j in 0.55..1.7 && abs(deg(diff(fromDir, before))) > 12.0) jumps = true
                // حركة صغيرة: دقة القراءة لا تكفي لقياس النسبة
                else if (abs(amount) > 4.0 && k in 0.4..2.5) sweep = sweep * 0.4 + k * 0.6
            }
        }
        before = Double.NaN; kind = 0
    }

    private fun hits(l: Look, x: Double, y: Double) = l.blocked.any { x >= it[0] - 6 && x <= it[2] + 6 && y >= it[1] - 6 && y <= it[3] + 6 }

    private fun moved(by: Double) { expect = by; est = if (est.isNaN()) est else est + rad(by); endAt = nowIs(); steady = 0; seenAim = Double.NaN }

    /** عجلة الضبط الدقيق بجانب الطاولة: الإصبع للأسفل يزيد الزاوية */
    private fun turnWheel(l: Look, from: Double, err: Double) {
        val g = l.geom
        val k = if (abs(err) > 0.45) 1 else 0
        val lim = 105.0 * g.scale * 0.8
        // المسافة من الزاوية المطلوبة والزمن: حركة قصيرة الزمن وكافية الطول
        var t = if (abs(err) < 0.3) 0.16 else if (abs(err) < 1.5) 0.2 else if (abs(err) < 6.0) 0.3 else 0.45
        val c = wheel[k]
        var d = sqrt(abs(err) * t / c)
        if (d < 6.0) { d = 6.0; t = (c * d * d / abs(err)).coerceIn(0.16, 0.6) }
        if (d > lim) { d = lim; t = (c * d * d / abs(err)).coerceAtLeast(0.12) }
        val dy = d * (if (err < 0) -1 else 1) * wheelSign
        // العجلة على الجانب المقابل لشريط القوة
        val x = g.cx + (if (l.barX > g.cx) -173.8 else 173.8) * g.scale
        val top = g.pxY(-50.0); val bottom = g.pxY(54.0)
        // أول موضع لا يمر بأيقونة
        var y0 = Double.NaN
        for (q in doubleArrayOf(0.5, 0.35, 0.65, 0.2, 0.8, 0.08, 0.92)) {
            val m = top + (bottom - top) * q; val a = m - dy / 2; val b = m + dy / 2
            if (min(a, b) < top || max(a, b) > bottom) continue
            if ((0..8).none { hits(l, x, a + (b - a) * it / 8.0) }) { y0 = a; break }
        }
        if (y0.isNaN()) { wheelDead = 2; turnOnTable(l, from, err); return }
        kind = k + 1; amount = err; dist = d; secs = t
        val n = 7
        send(DoubleArray(n) { x }, DoubleArray(n) { y0 + dy * it / (n - 1) }, (t * 1000).toLong(), first = true, more = false) { moved(err) }
    }

    /** سحب على الطاولة حول البيضاء: العصا تدور بمقدار ما يدور الإصبع حولها */
    private fun turnOnTable(l: Look, from: Double, err: Double) {
        val g = l.geom; val R = g.ballR
        // العصا تتبع موضع اللمس: لمسة قصيرة تنتهي عند الاتجاه المطلوب نفسه
        val turn = if (jumps) (if (err < 0) -8.0 else 8.0) else (err / sweep).coerceIn(-179.0, 179.0)
        val aimTo = from + rad(err)
        var path: Pair<DoubleArray, DoubleArray>? = null
        val x0 = g.pxX(-127.0) + 1.5 * R; val x1 = g.pxX(127.0) - 1.5 * R; val y0 = g.pxY(-63.5) + 1.5 * R; val y1 = g.pxY(63.5) - 1.5 * R
        // قرب البيضاء ممنوع: حين تكون بيد اللاعب يحركها السحب هناك بدل أن يدير العصا (دائرة نصف قطرها نحو 6 كرات)
        val radii = if (jumps) doubleArrayOf(17.0, 13.0, 10.0, 7.5, 6.0, 4.5, 17.0, 10.0, 6.0) else doubleArrayOf(17.0, 14.0, 11.5, 9.0)
        search@ for ((ri, r) in radii.withIndex()) for (off in 0..(if (jumps) 0 else 23)) {
            // قد يكون الاتجاه نحو وسادة قريبة جداً: اللمس على إطار الطاولة مقبول عندها
            val pad = if (jumps && ri >= 6) 5.0 * R else 0.0
            // نبدأ من اتجاه العصا نفسه إن أمكن: لو كانت اللعبة تدير العصا نحو موضع اللمس فلن يتغير شيء
            val a0 = if (jumps) aimTo - rad(turn * sweep) else from + (if (off % 2 == 0) 1 else -1) * ((off + 1) / 2) * PI / 12
            val n = max(3, (abs(turn) / 4).toInt() + 2)
            val xs = DoubleArray(n); val ys = DoubleArray(n)
            var ok = true
            for (i in 0 until n) {
                val a = a0 + rad(turn) * i / (n - 1)
                xs[i] = l.cueX + r * R * cos(a); ys[i] = l.cueY + r * R * sin(a)
                if (xs[i] < x0 - pad || xs[i] > x1 + pad || ys[i] < y0 - pad || ys[i] > y1 + pad || hits(l, xs[i], ys[i])) { ok = false; break }
            }
            if (ok) { path = Pair(xs, ys); fromDir = a0; break@search }
        }
        val p = path
        if (p == null) {
            // لا متسع لكل الدوران: نصفه الآن والباقي بعده
            if (abs(turn) > 12.0 && !jumps) turnOnTable(l, from, err / 2) else { kind = 0; waitUntil = l.now + 200L; if (wheelDead < 2) turnWheel(l, from, err.coerceIn(-6.0, 6.0)) else wheelDead = 0 }
            return
        }
        kind = 3; amount = turn
        var len = 0.0; for (i in 1 until p.first.size) len += hypot(p.first[i] - p.first[i - 1], p.second[i] - p.second[i - 1])
        val by = if (jumps) err else turn * sweep
        send(p.first, p.second, (len / 1.7).toLong().coerceIn(140L, 700L), first = true, more = false) { moved(by) }
    }

    private fun startPull(l: Look, s: ShotAdvisor.Shot, noLine: Boolean) {
        state = State.PULL; goal = s.pull; aimGoal = s.angle; blind = noLine; fixes = 0; down = false
        pulling(l)
    }

    private fun slide(l: Look, y1: Double, ms: Long, first: Boolean) {
        val from = fingerY; fingerY = y1
        send(doubleArrayOf(l.barX, l.barX), doubleArrayOf(from, y1), ms, first, more = true) { strokeAt = nowIs(); pullSteady = 0; seenPull = Double.NaN }
    }

    private fun pulling(l: Look) {
        val travel = l.barEnd - l.barRest
        if (!down) {
            if (l.barX.isNaN() || travel.isNaN() || travel < 40.0) { rest(); return }
            fingerY = l.barRest + 4.0
            down = true
            slide(l, l.barRest + 4.0 + goal * travel * draw, (150 + 190 * goal).toLong(), true)
            return
        }
        val since = l.now - strokeAt
        // الإصبع على الشريط والعصا مسحوبة
        if (!l.pulling) {
            // لم تُقرأ القوة: ننتظر، ثم نعيد السحب. وإن تكرر نعتمد على نسبة الحركة التي تعلمناها
            if (since > 650L) { if (misses >= 2) release(l) else { misses++; letGo(l); state = State.AIM; waitUntil = l.now + 350L } }
            return
        }
        if (!((since >= 60L && pullSteady >= 1) || since >= 300L)) return
        val e = goal - l.pull
        val full = goal > 0.985 && l.pull > 0.97
        if (abs(e) > 0.014 && !full && fixes < 5) {
            fixes++
            val gone = fingerY - (l.barRest + 4.0)
            // نسبة حركة الإصبع إلى السحب، من هذه السحبة نفسها
            if (fixes == 1 && l.pull > 0.15 && gone > 30) draw = (gone / (l.pull * travel)).coerceIn(0.5, 1.8)
            val y1 = (fingerY + (if (fixes < 4) e else e * 0.6) * travel * draw).coerceIn(l.barRest - 5.0, l.barEnd + travel * 0.25)
            slide(l, y1, (abs(y1 - fingerY) * 4).toLong().coerceIn(90L, 350L), false)
            return
        }
        // أثناء السحب لا يتغير الاتجاه. إن قُرئ بعيداً عن المطلوب فقد تحركت العصا قبل السحب: نعيدها ونصوّب من جديد
        val err = if (l.shown) deg(diff(aimGoal, l.aim)) else 0.0
        val s = l.shot
        val good = blind || misses >= 3 || ((abs(e) <= 0.035 || full) && abs(err) <= (if (s != null) tolerance(s) else 0.1) * 1.6 + 0.01 && (s == null || s.pocket < 0 || l.sure || moves >= 3))
        if (!good) { misses++; moves = max(moves, 1); letGo(l); state = State.AIM; waitUntil = l.now + 350L; return }
        release(l)
    }

    /** رفع الإصبع = إطلاق الضربة. الإثبات فُحص في أول step لهذه اللحظة */
    private fun release(l: Look) {
        down = false
        state = State.SHOT; shotAt = l.now
        send(doubleArrayOf(l.barX, l.barX), doubleArrayOf(fingerY, fingerY), 30L, first = false, more = false) { shotAt = nowIs(); waitUntil = shotAt + 150L; est = Double.NaN }
    }

    private companion object {
        /** قيس من تسجيل على هاتف حقيقي (صورة ملتقطة بعرض 1920): 110 بكسل/ث ← نحو 1.2 درجة/ث، و350 بكسل/ث ← نحو 10 درجات/ث */
        const val WHEEL = 9.0e-5
        /** بعد لمسة من المستخدم */
        const val USER_PAUSE = 1800L
    }
}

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
 * التسديد التلقائي على طاولات التدريب فقط: ينفّذ ضربة «اقتراح التصويب» بإصبع افتراضي.
 *
 * لا يعمل في أي مباراة على الإنترنت. كل حركة، ومنها ترك العصا، تحتاج إثباتاً أن الطاولة طاولة تدريب (BallTypes.isPractice).
 * بلا إثبات لا يتحرك، وإن كانت العصا مسحوبة يعيدها إلى مكانها ولا يطلقها.
 *
 * لا يتوقف من نفسه: خط اختفى، أو لمسة من المستخدم، أو حركة لم تنجح = ينتظر لحظة ويكمل. يوقفه زر ⏸ وحده.
 *
 * كيف يصوّب: لمسة واحدة على الطاولة يبقى فيها الإصبع. قيس على هاتف حقيقي أن اللعبة تهمل حركة الإصبع في أول 0.15 ثانية من
 * اللمس، ثم تدير العصا بقدر دوران الإصبع حول البيضاء تماماً. فالإصبع يلمس وينتظر، ثم يدور إلى الهدف دفعة واحدة، وتُقرأ النتيجة
 * ويُصحَّح الباقي وهو ما زال على الشاشة. (الحركات القصيرة المنفصلة كانت تضيع كلها تقريباً في تلك اللحظة المهملة، فتتكرر عشرات المرات)
 *
 * ولا يترك العصا أبداً إن كان التنبؤ بالتصويب والقوة الفعليين يُدخل البيضاء في جيب.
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

    /** ما تراه القراءة الآن. bar: مواضع شريط القوة (NaN = غير معروف). practice: ثبت أنها طاولة تدريب */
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
        val called: Int = -2,
        /** التصويب الحالي بالقوة الحالية خطأ في التنبؤ: البيضاء تدخل جيباً، أو تلمس كرة ليست للاعب أولاً */
        val foul: Boolean = false,
        /** رقم الصورة التي جاءت منها هذه القراءة: قراءتان من الصورة نفسها ليستا تأكيداً */
        val frame: Long = now
    )

    enum class State { OFF, WAIT, AIM, PULL, SHOT }

    private enum class Grip { NONE, TABLE, WHEEL, BAR }

    var state = State.OFF
        private set

    /** السرعة: عادي، أو سريع (نصف الوقت) */
    var fast = false

    /** لُمس جيب آخر مرتين ولم يتغير الاختيار: الضربة يجب أن تكون إلى الجيب المختار وحده */
    var onPocketFixed: (() -> Unit)? = null
    /** هذه الضربة لا تُنفَّذ بأمان (البيضاء تدخل): مطلوب ضربة أخرى */
    var onUnsafe: (() -> Unit)? = null

    private var busy = false
    private var busyUntil = 0L
    private var gen = 0
    private var readyAt = 0L
    private var waitUntil = 0L
    private var readyId = -1
    private var last: Look? = null

    // الإصبع على الشاشة الآن، وأين
    private var grip = Grip.NONE
    private var fx = 0.0
    private var fy = 0.0
    /** على الطاولة: زاوية الإصبع حول البيضاء، وبعده عنها، ومركزها لحظة اللمس */
    private var fa = 0.0
    private var fr = 0.0
    private var fcx = 0.0
    private var fcy = 0.0
    private var stopping = false
    private var again = false

    // ما تعلّمه عن هذا الهاتف (يبقى من ضربة إلى أخرى)
    /** الوقت الذي تهمل فيه اللعبة حركة الإصبع بعد لمس الطاولة */
    private var hold = HOLD
    /** درجات العصا لكل درجة يدورها الإصبع على الطاولة */
    private var sweep = 1.0
    /** عجلة الضبط الدقيق: درجات العصا لكل بكسل، عند سرعة إصبع ثابتة */
    private var wheel = WHEEL
    private var wheelSign = 1.0
    private var wheelWrong = 0
    private var wheelDead = 0
    /** لمسات على الطاولة لم تحرك العصا: نجرب مكاناً آخر */
    private var deadGrabs = 0
    /** اللعبة توجّه العصا إلى موضع اللمسة نفسه (بدل أن تديرها بقدر دوران الإصبع) */
    private var snap = false
    private var snapSure = false
    /** حركة الإصبع على شريط القوة لكل سحب مقروء */
    private var draw = 1.0

    // الضربة الحالية
    private var tries = 0
    private var before = Double.NaN
    private var turned = 0.0
    private var slid = 0.0
    private var firstSlide = false
    private var expect = 0.0
    /** الاتجاه المتوقع: آخر ما قُرئ، ومعه ما يُنتظر من الحركات التي لم تُقرأ نتيجتها */
    private var est = Double.NaN
    /** est مؤكد: قُرئ الاتجاه، ولم تتحرك العصا بعده إلا بدوران قليل والإصبع باقٍ على الشاشة (بالدرجات منذ آخر قراءة) */
    private var drift = 1e9
    private var endAt = 0L
    private var seenAim = Double.NaN
    private var seenFrame = -1L
    private var steady = 0
    private var blindAt = 0L
    private var nudges = 0
    private var peeks = 0
    private var blind = false
    /** الخط لا يُقرأ عند اتجاه الهدف نفسه */
    private var hidden = false
    /** لمسات جديدة على الطاولة في هذه الضربة */
    private var grabs = 0
    /** مرات انتهت فيها كل المحاولات لهذه الضربة نفسها */
    private var rounds = 0
    private var roundOf = -1
    private var lined = false
    private var goal = 0.0
    private var aimGoal = 0.0
    private var fixes = 0
    private var misses = 0
    private var fouls = 0
    private var strokeAt = 0L
    private var seenPull = Double.NaN
    private var pullFrame = -1L
    private var pullSteady = 0
    /** السحب المقروء قبل آخر حركة على الشريط، ومقدار التغيّر المطلوب منها */
    private var pullWas = 0.0
    private var pullBy = 0.0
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
        rest(); waitUntil = 0L
    }

    /** إيقاف فوري. إن كان الإصبع ساحباً العصا يعيدها إلى مكانها أولاً ثم يرفعه، فلا تُطلق */
    fun stop() {
        again = false
        if (state == State.OFF) return
        state = State.OFF
        // حركة جارية الآن: تكتمل أولاً، فقطعها في منتصفها قد يُطلق العصا
        if (busy && grip != Grip.NONE) { stopping = true; return }
        gen++; busy = false
        drop()
    }

    /** الطاولة لم تعد تُقرأ (خرج من اللعبة، أو نافذة فوقها): لا حركة. وإن كانت العصا مسحوبة تعود إلى مكانها */
    fun lost() {
        if (state == State.OFF || busy) return
        drop()
        rest(); est = Double.NaN
    }

    /** انتظار ضربة جديدة */
    private fun rest() {
        state = State.WAIT; readyId = -1; tries = 0; nudges = 0; peeks = 0; blind = false; blindAt = 0L; misses = 0
        before = Double.NaN; turned = 0.0; slid = 0.0; lined = false
    }

    /** يرفع الإصبع أينما كان، بلا تسديد */
    private fun drop() {
        when (grip) {
            Grip.NONE -> Unit
            Grip.BAR -> last?.let { letGo(it) }
            else -> lift()
        }
        grip = Grip.NONE
    }

    /** يعيد العصا إلى أول الشريط ثم يرفع الإصبع: إلغاء بلا ضربة */
    private fun letGo(l: Look) {
        val y0 = fy; val y1 = if (l.barRest.isNaN()) y0 else l.barRest - 12.0
        grip = Grip.NONE
        val g = gen
        busy = true; busyUntil = nowIs() + 180L + LATE
        if (!hands.stroke(doubleArrayOf(fx, fx), doubleArrayOf(y0, y1), 180L, first = false, more = false) { if (g == gen) busy = false }) busy = false
    }

    /** يرفع الإصبع عن الطاولة أو العجلة */
    private fun lift() {
        val g = gen
        grip = Grip.NONE
        busy = true; busyUntil = nowIs() + LATE
        if (!hands.stroke(doubleArrayOf(fx, fx), doubleArrayOf(fy, fy), 12L, first = false, more = false) { if (g == gen) { busy = false; endAt = nowIs(); steady = 0 } }) busy = false
    }

    private fun send(xs: DoubleArray, ys: DoubleArray, ms: Long, first: Boolean, more: Boolean, then: () -> Unit) {
        val g = gen
        busy = true; busyUntil = nowIs() + ms + LATE
        fx = xs.last(); fy = ys.last()
        val ok = hands.stroke(xs, ys, ms, first, more) { fine ->
            if (g == gen && stopping) {
                stopping = false; busy = false; gen++
                if (fine && more) drop()
                grip = Grip.NONE
                if (again) { again = false; start(); waitUntil = nowIs() + 700L }
            } else if (g == gen) {
                busy = false
                if (!more) grip = Grip.NONE
                if (fine) then()
                // المستخدم لمس الشاشة: نترك له اللعب لحظة ثم نكمل
                else { grip = Grip.NONE; rest(); est = Double.NaN; waitUntil = nowIs() + USER_PAUSE }
            }
        }
        // لم تبدأ (الهاتف مشغول، أو خدمة اللمس تعود الآن): نعيد بعد لحظة
        if (!ok && g == gen) {
            busy = false; stopping = false; grip = Grip.NONE
            rest(); est = Double.NaN; waitUntil = nowIs() + 400L
        }
    }

    private fun deg(r: Double) = r * 180.0 / PI
    private fun rad(d: Double) = d * PI / 180.0
    private fun diff(a: Double, b: Double) = atan2(sin(a - b), cos(a - b))
    private fun nowIs() = last?.now ?: 0L

    /** أُوقف وما زال ينتظر نهاية آخر حركة */
    val pending: Boolean get() = stopping

    /** حركة لم يصل خبر نهايتها أبداً (خدمة اللمس توقفت في منتصفها): لا ننتظرها إلى الأبد. يُستدعى حتى حين لا تُقرأ الطاولة */
    fun expire(now: Long) {
        if (!busy || now <= busyUntil) return
        gen++; busy = false; stopping = false; grip = Grip.NONE; est = Double.NaN
        if (state != State.OFF) rest() else if (again) { again = false; start() }
    }

    /** يُستدعى كل 20–40 ملّي ثانية تقريباً، على خيط القراءة نفسه */
    fun step(l: Look) {
        last = l
        if (l.shown) {
            if (l.frame != seenFrame) {
                steady = if (!seenAim.isNaN() && abs(deg(diff(l.aim, seenAim))) < 0.04) steady + 1 else 0
                seenAim = l.aim; seenFrame = l.frame
            }
            // أثناء الحركة وبعدها بلحظة تبقى القيمة المتوقعة كما هي: الصورة تصل متأخرة قليلاً، فما يُقرأ عندها ليس النهاية
            if (!busy && l.now - endAt >= 200L) { est = l.aim; drift = 0.0 }
        } else { steady = 0; seenAim = Double.NaN }
        if (l.pulling) {
            if (l.frame != pullFrame) { pullSteady = if (!seenPull.isNaN() && abs(l.pull - seenPull) < 0.008) pullSteady + 1 else 0; seenPull = l.pull; pullFrame = l.frame }
        } else { pullSteady = 0; seenPull = Double.NaN }
        expire(l.now)
        if (state == State.OFF || busy) return
        // الإثبات قبل كل حركة. لحظة بلا إثبات: ننتظر. أطول منها: نرفع الإصبع ولا نتحرك
        if (!l.practice) {
            if (noProofAt == 0L) noProofAt = l.now
            if (l.now - noProofAt > 400L) { drop(); if (state != State.WAIT) rest() }
            return
        }
        noProofAt = 0L
        if (l.now < waitUntil) return
        when (state) {
            State.WAIT -> waiting(l)
            State.AIM -> aiming(l)
            State.PULL -> pulling(l)
            State.SHOT -> if ((!l.shown && !l.quiet) || l.now - shotAt > 1800L) { rest(); fixed = false; taps = 0; tapped = -1; fouls = 0 }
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
        if (l.now - readyAt < (if (fast) 30L else 120L)) return
        if (otherPocket(l, s)) return
        if (roundOf != l.shotId) { roundOf = l.shotId; rounds = 0 }
        state = State.AIM; tries = 0; nudges = 0; peeks = 0; blind = false; blindAt = 0L; before = Double.NaN; lined = false; endAt = 0L; hidden = false; grabs = 0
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

    // ---------- التصويب ----------

    private fun tolerance(s: ShotAdvisor.Shot): Double {
        val t = if (s.pocket < 0) 0.35 else (s.window * 0.16).coerceIn(0.03, 0.2)
        // محاولات كاملة لم تبلغ هذه الدقة: نقبل أوسع قليلاً كل مرة (وداخل نطاق النجاح) بدل أن تبقى العصا تتحرك بلا ضربة
        return if (rounds == 0) t else min(t * (1 + rounds), max(t, s.window * 0.42))
    }

    /** الاتجاه جيد كفاية للتسديد؟ (وإن كان التنبؤ نفسه يضمن دخول الكرة فربع النطاق يكفي) */
    private fun onTarget(l: Look, s: ShotAdvisor.Shot, err: Double, slack: Double = 1.0): Boolean {
        val e = abs(err); val t = tolerance(s) * slack
        return e <= t && (s.pocket < 0 || l.sure || e <= 0.02 * slack || tries >= 5) || s.pocket >= 0 && l.sure && !l.foul && e <= s.window * 0.25
    }

    /** انتهت آخر حركة وثبتت العصا على اتجاه واحد في صورتين جديدتين؟ */
    private fun settled(l: Look): Boolean {
        val t = l.now - endAt
        if (t >= 420L) return true
        if (t < 60L || steady < 1) return false
        if (before.isNaN()) return true
        if (abs(expect) < 0.1) return t >= 130L
        // الاتجاه كما كان قبل الحركة: الصورة الجديدة لم تصل بعد
        return abs(deg(diff(l.aim, before))) > abs(expect) * 0.15
    }

    private fun aiming(l: Look) {
        val s = l.shot
        if (s == null || l.pulling || (!l.shown && !l.quiet)) {
            // الاقتراح يُحسب من جديد، أو الكرات تتحرك: ننتظر قليلاً بدل البدء من الصفر
            if (blindAt == 0L) blindAt = l.now
            if (l.now - blindAt > 700L) { drop(); rest() }
            return
        }
        if (grip == Grip.NONE && otherPocket(l, s)) { state = State.WAIT; return }
        if (!l.shown) { unseen(l, s); return }
        blindAt = 0L
        // سريع: رُفع الإصبع والعصا على الهدف. السحب يبدأ الآن، والاتجاه يُفحص مرة أخرى قبل ترك العصا
        if (fast && lined && grip == Grip.NONE && l.now - endAt >= 20L) { startPull(l, s, false); return }
        if (!settled(l)) return
        learn(l)
        est = l.aim; drift = 0.0
        val err = deg(diff(s.angle, l.aim))
        if (onTarget(l, s, err, if (lined) 1.5 else 1.0)) {
            lined = true
            if (grip != Grip.NONE) lift() else startPull(l, s, false)
            return
        }
        lined = false; peeks = 0
        if (++tries > (if (snapSure) 40 else 16)) { rounds++; forget(); drop(); rest(); return }
        when (grip) {
            // الإصبع على الطاولة: يكمل من مكانه ما دام الفرق أكبر من دقة الشاشة
            Grip.TABLE -> if (deadGrabs > 0 || abs(rad(err)) * fr < 0.45 || !slideTable(l, err)) lift()
            Grip.WHEEL -> if (abs(err) > 3.0 && !snapSure || !slideWheel(l, err, false)) lift()
            else -> if (hidden && abs(err) > 3.0 && !snap) {
                    // الهدف لا يُقرأ عنده الخط: حركة صغيرة أولاً، ثم من اتجاه مقروء إلى الهدف مباشرة والإصبع باقٍ
                    val sg = if (err < 0) -1.0 else 1.0
                    if (!grabTable(l, l.aim, -2.0 * sg, reach = err + 2.0 * sg)) grabTable(l, l.aim, err)
                } else if (abs(err) > 0.8 || wheelDead >= 3) { if (!grabTable(l, l.aim, err) && !slideWheel(l, err.coerceIn(-6.0, 6.0), true)) waitUntil = l.now + 200L }
                else if (!slideWheel(l, err, true)) grabTable(l, l.aim, err)
        }
    }

    /** ما تعلمناه لا يعمل على هذه الطاولة: نبدأ من القيم المقيسة */
    private fun forget() { hold = HOLD; sweep = 1.0; wheel = WHEEL; wheelSign = 1.0; wheelDead = 0; deadGrabs = 0; draw = 1.0; snap = false; snapSure = false }

    /**
     * خط التصويب لا يُقرأ (الدائرة فوق البيضاء، أو كرة ملاصقة لها). غالباً يعود وحده. وإلا نحرك العصا حتى يظهر،
     * وإن كان لا يظهر عند هذا الاتجاه نفسه نبتعد عنه قليلاً لنقرأ، ثم نعود إليه بحركة محسوبة ونسدد.
     */
    private fun unseen(l: Look, s: ShotAdvisor.Shot) {
        if (blindAt == 0L) blindAt = l.now
        if (l.now - max(blindAt, endAt) < (if (fast) 260L else 340L)) return
        before = Double.NaN
        if (++tries > 16) { forget(); drop(); rest(); return }
        val e = if (est.isNaN()) Double.NaN else deg(diff(s.angle, est))
        if (!e.isNaN() && abs(e) < 0.3 && drift < 40.0) { if (grip != Grip.NONE) lift() else startPull(l, s, true); return }
        val by = when {
            e.isNaN() -> doubleArrayOf(14.0, -30.0, 55.0, -80.0)[nudges++ % 4]
            // على الهدف، لكن بحساب غير مؤكد: نبتعد حتى يُقرأ الاتجاه (كل مرة أبعد)، ثم نعود
            abs(e) < 0.3 || peeks > 0 -> { hidden = true; e + (9.0 + 5.0 * (peeks / 2)) * (if (peeks++ % 2 == 0) 1 else -1) }
            else -> e
        }
        if (grip == Grip.TABLE) { if (!slideTable(l, by)) lift() }
        else if (grip != Grip.NONE) lift()
        else if (!grabTable(l, if (est.isNaN()) 0.0 else est, by, room = 16.0) && !grabTable(l, if (est.isNaN()) 0.0 else est, by)) waitUntil = l.now + 200L
    }

    /** مقارنة ما حدث بما طُلب في الحركة السابقة */
    private fun learn(l: Look) {
        if (before.isNaN()) return
        val got = deg(diff(l.aim, before))
        // أين يشير الإصبع، وأين كان المتوقع أن تصل العصا؟
        if (grip == Grip.TABLE && firstSlide) {
            val finger = abs(deg(diff(l.aim, fa))); val plain = abs(deg(diff(l.aim, before + rad(turned * sweep))))
            val room = 1.0 + abs(turned) * 0.12
            if (snap) { snapSure = finger <= 3.0 + room; snap = snapSure } else if (finger < room && plain > 3.0 + 2 * room) snap = true
            if (snap) { before = Double.NaN; return }
        }
        before = Double.NaN
        when (grip) {
            Grip.TABLE -> if (abs(turned) >= 2.5) {
                val k = got / turned
                if (abs(k) < 0.12) { deadGrabs++; hold = min(hold + 40.0, 340.0) }
                else {
                    deadGrabs = 0
                    if (firstSlide) {
                        // جزء من الدوران ضاع: اللعبة كانت ما زالت تهمل الحركة، فالانتظار أطول قليلاً في المرة القادمة
                        if (k < 0.85) hold = min(hold + 25.0, 340.0) else if (hold > HOLD - 40.0) hold -= 4.0
                    } else if (k in 0.4..2.5) sweep = (sweep * 0.5 + k * sweep * 0.5).coerceIn(0.4, 2.5)
                }
            }
            Grip.WHEEL -> if (abs(slid) >= 8.0) {
                val k = got / (slid * wheelSign)
                if (abs(got) < 0.012) { if (++wheelDead < 3) wheel = max(wheel * 0.6, WHEEL * 0.1) }
                else if (k < 0) { if (++wheelWrong >= 2) { wheelSign = -wheelSign; wheelWrong = 0 } }
                else { wheelDead = 0; wheelWrong = 0; wheel = (wheel * 0.25 + k * 0.75).coerceIn(WHEEL * 0.08, WHEEL * 14) }
            }
            else -> Unit
        }
    }

    private fun hits(l: Look, x: Double, y: Double) = l.blocked.any { x >= it[0] - 6 && x <= it[2] + 6 && y >= it[1] - 6 && y <= it[3] + 6 }

    private fun moved(by: Double) { expect = by; drift += if (grip == Grip.TABLE && !firstSlide) abs(by) else 1e6; est = if (est.isNaN()) est else est + rad(by); endAt = nowIs(); steady = 0; seenAim = Double.NaN }

    /** كل نقاط القوس داخل الطاولة وبعيدة عن أيقوناتنا؟ */
    private fun arcFits(l: Look, cx: Double, cy: Double, r: Double, a0: Double, turn: Double): Boolean {
        val g = l.geom; val m = 1.4 * g.ballR
        val x0 = g.pxX(-127.0) + m; val x1 = g.pxX(127.0) - m; val y0 = g.pxY(-63.5) + m; val y1 = g.pxY(63.5) - m
        val n = max(2, (abs(turn) / 4).toInt() + 1)
        for (i in 0..n) {
            val a = a0 + rad(turn) * i / n
            val x = cx + r * cos(a); val y = cy + r * sin(a)
            if (x < x0 || x > x1 || y < y0 || y > y1 || hits(l, x, y)) return false
        }
        return true
    }

    /**
     * لمسة جديدة على الطاولة، ثم انتظار اللحظة المهملة، ثم الدوران المطلوب والإصبع باقٍ. room: متسع على الجانبين للتصحيح دون رفع
     * الإصبع. reach: ومتسع لحركة ثانية بهذا القدر.
     * الأفضل أن يبدأ الإصبع على خط التصويب الحالي: فينتهي على خط الهدف نفسه، وإن عدّت اللعبة اللمسة «ضغطاً للتصويب» وجّهت العصا إلى الهدف أيضاً.
     */
    private fun grabTable(l: Look, from: Double, err: Double, room: Double = min(8.0, 3.0 + abs(err) * 0.08), reach: Double = 0.0): Boolean {
        val R = l.geom.ballR
        val turn = err / sweep
        val sg = if (turn < 0) -1.0 else 1.0
        // الأبعد عن البيضاء أدق. وقربها ممنوع: حين تكون بيد اللاعب يحركها السحب هناك بدل أن يدير العصا
        var radii = doubleArrayOf(34.0, 28.0, 23.0, 19.0, 16.0, 13.5, 11.0, 9.0)
        // لمسات سابقة لم تحرك العصا: مكان آخر
        if (deadGrabs % 2 == 1) radii = radii.reversedArray()
        // ثلاث لمسات ولم تصل العصا: ربما تتبع موضع اللمسة نفسه
        if (++grabs % 4 == 0 && !hidden) snap = true
        fun go(r: Double, a0: Double, t: Double, pad: Double): Boolean {
            if (reach != 0.0 && !arcFits(l, l.cueX, l.cueY, r * R, a0, reach / sweep)) return false
            if (!arcFits(l, l.cueX, l.cueY, r * R, a0 - rad(pad * sg), t + 2 * pad * sg)) return false
            val x = l.cueX + r * R * cos(a0); val y = l.cueY + r * R * sin(a0)
            // لمسة قرب جيب قد تعني اختياره
            for (p in 0 until 6) { val c = ChetoEngine.pocketMark(l.geom, p); if (hypot(x - c[0], y - c[1]) < 4.5 * R) return false }
            fcx = l.cueX; fcy = l.cueY; fr = r * R; fa = a0; grip = Grip.TABLE; firstSlide = true
            before = l.aim.takeIf { l.shown } ?: Double.NaN
            send(doubleArrayOf(x, x + 0.6), doubleArrayOf(y, y), hold.toLong(), first = true, more = true) { turn(t) }
            return true
        }
        // العصا تتبع اللمسة: نلمس الهدف مباشرة
        if (snap) {
            for (r in radii) if (go(r, from + rad(err), 0.0, 3.0)) return true
            if (go(7.0, from + rad(err), 0.0, 0.0)) return true
            // لا متسع للمسة هناك: أقرب اتجاه ممكن، ثم العجلة
            for (k in 1..24) { val o = (if (k % 2 == 0) 1 else -1) * ((k + 1) / 2) * 6.0; if (snapSure && abs(o) > abs(err) - 4.0) break; for (r in radii) if (go(r, from + rad(err + o), 0.0, 0.0)) return true }
            if (snapSure) return false
            snap = false
        }
        if (deadGrabs == 0 && l.shown) for (r in radii) if (r >= 11.0 && go(r, from, turn, room)) return true
        // لا متسع لكل الدوران: جزء منه الآن والباقي بلمسة أخرى
        for (part in doubleArrayOf(1.0, 0.65, 0.4, 0.2)) {
            if (part < 1.0 && (abs(turn) < 8.0 || room > 8.0 || reach != 0.0)) break
            for (r in radii) for (k in 0 until 36) {
                val o = (if (k % 2 == 0) 1 else -1) * ((k + 1 + deadGrabs * 9) / 2) * 10.0
                if (go(r, from + rad(o), turn * part, if (part == 1.0) room else 0.0)) return true
            }
        }
        return false
    }

    private fun slideTable(l: Look, err: Double): Boolean {
        val t = err / sweep
        if (!arcFits(l, fcx, fcy, fr, fa, t)) return false
        firstSlide = false
        before = l.aim.takeIf { l.shown } ?: Double.NaN
        turn(t)
        return true
    }

    /** الإصبع يدور حول البيضاء t درجة من مكانه */
    private fun turn(t: Double) {
        val n = max(1, (abs(t) / 3).toInt() + 1)
        val xs = DoubleArray(n + 1) { fcx + fr * cos(fa + rad(t) * it / n) }; val ys = DoubleArray(n + 1) { fcy + fr * sin(fa + rad(t) * it / n) }
        val ms = if (fast) (24 + abs(t) * 0.5).coerceAtMost(110.0) else (70 + abs(t) * 5.0).coerceAtMost(750.0)
        turned = t
        send(xs, ys, ms.toLong(), first = false, more = true) { fa += rad(t); moved(t * sweep) }
    }

    /** عجلة الضبط الدقيق بجانب الطاولة، بسرعة إصبع ثابتة: الدوران يتناسب مع المسافة. الإصبع للأسفل يزيد الزاوية */
    private fun slideWheel(l: Look, err: Double, first: Boolean): Boolean {
        val g = l.geom
        if (l.barX.isNaN()) return false
        // العجلة على الجانب المقابل لشريط القوة
        val x = g.cx + (if (l.barX > g.cx) -173.8 else 173.8) * g.scale
        val top = g.pxY(-50.0); val bottom = g.pxY(54.0); val lim = bottom - top
        var d = err / wheel * wheelSign
        if (abs(d) < 2.0) d = if (d < 0) -2.0 else 2.0
        d = d.coerceIn(-lim * 0.85, lim * 0.85)
        val y0: Double
        if (first) {
            // أول موضع لا يمر بأيقونة، وفيه متسع للعودة
            y0 = doubleArrayOf(0.5, 0.35, 0.65, 0.2, 0.8, 0.08, 0.92).map { top + lim * it - d / 2 }.firstOrNull { a ->
                min(a, a + d) >= top && max(a, a + d) <= bottom && (0..8).none { hits(l, x, a + d * it / 8.0) }
            } ?: return false
        } else {
            y0 = fy
            if (y0 + d < top || y0 + d > bottom || (0..8).any { hits(l, x, y0 + d * it / 8.0) }) return false
        }
        grip = Grip.WHEEL; slid = d; before = l.aim.takeIf { l.shown } ?: Double.NaN
        val ms = max(16L, (abs(d) / WHEEL_V).toLong())
        val by = d * wheelSign * wheel
        send(doubleArrayOf(x, x), doubleArrayOf(y0, y0 + d), ms, first, more = true) { moved(by) }
        return true
    }

    // ---------- السحب والإطلاق ----------

    private fun startPull(l: Look, s: ShotAdvisor.Shot, noLine: Boolean) {
        state = State.PULL; goal = s.pull; aimGoal = s.angle; blind = noLine; fixes = 0
        pulling(l)
    }

    private fun slide(l: Look, y1: Double, ms: Long, first: Boolean) {
        val from = if (first) l.barRest + 4.0 else fy
        grip = Grip.BAR
        send(doubleArrayOf(l.barX, l.barX), doubleArrayOf(from, y1), ms, first, more = true) { strokeAt = nowIs(); pullSteady = 0; seenPull = Double.NaN }
    }

    private fun pulling(l: Look) {
        val travel = l.barEnd - l.barRest
        if (grip != Grip.BAR) {
            if (l.barX.isNaN() || travel.isNaN() || travel < 40.0) { rest(); return }
            pullWas = 0.0; pullBy = goal
            slide(l, l.barRest + 4.0 + goal * travel * draw, (if (fast) 60 + 70 * goal else 260 + 300 * goal).toLong(), true)
            return
        }
        val since = l.now - strokeAt
        val s = l.shot
        // الاقتراح أُلغي (تغيّر الوضع): العصا تعود إلى مكانها
        if (s == null) { letGo(l); rest(); waitUntil = l.now + 300L; return }
        // الإصبع على الشريط والعصا مسحوبة
        if (!l.pulling) {
            // لم تُقرأ القوة: ننتظر، ثم نعيد السحب. وإن تكرر نعتمد على نسبة الحركة التي تعلمناها
            if (since > 650L) { if (misses >= 2) release(l) else { misses++; letGo(l); state = State.AIM; waitUntil = l.now + 350L } }
            return
        }
        // صورة قديمة تُظهر السحب كما كان قبل الحركة: ننتظر الجديدة
        val fresh = abs(l.pull - pullWas) > abs(pullBy) * 0.4
        if (!((since >= 60L && pullSteady >= 1 && fresh) || since >= 320L)) return
        val e = goal - l.pull
        val full = goal > 0.985 && l.pull > 0.97
        if (abs(e) > 0.014 && !full && fixes < 5) {
            fixes++
            val gone = fy - (l.barRest + 4.0)
            // نسبة حركة الإصبع إلى السحب، من هذه السحبة نفسها
            if (fixes == 1 && l.pull > 0.15 && gone > 30) draw = (gone / (l.pull * travel)).coerceIn(0.5, 1.8)
            val y1 = (fy + (if (fixes < 4) e else e * 0.6) * travel * draw).coerceIn(l.barRest - 5.0, l.barEnd + travel * 0.25)
            pullWas = l.pull; pullBy = e
            slide(l, y1, (abs(y1 - fy) * (if (fast) 1.2 else 4.0)).toLong().coerceIn(if (fast) 24L else 90L, 360L), false)
            return
        }
        // التنبؤ بهذا التصويب وهذه القوة يُدخل البيضاء (أو يلمس كرة الخصم أولاً): لا تُطلق أبداً. نعيد التصويب، ثم نطلب ضربة أخرى
        if (l.foul && !blind) {
            misses++; tries = 0; letGo(l); state = State.AIM; lined = false; waitUntil = l.now + (if (fast) 260L else 350L)
            if (++fouls >= 2) { fouls = 0; rest(); onUnsafe?.invoke() }
            return
        }
        // أثناء السحب لا يتغير الاتجاه. إن قُرئ بعيداً عن المطلوب فقد تحركت العصا قبل السحب: نعيدها ونصوّب من جديد
        val err = if (l.shown) deg(diff(aimGoal, l.aim)) else 0.0
        val good = blind || misses >= 3 || ((abs(e) <= 0.035 || full) &&
            (s.pocket >= 0 && l.sure || abs(err) <= tolerance(s) * 1.6 + 0.01 && (s.pocket < 0 || tries >= 3)))
        if (!good) { misses++; tries = max(tries, 1); letGo(l); state = State.AIM; lined = false; waitUntil = l.now + (if (fast) 260L else 350L); return }
        release(l)
    }

    /** رفع الإصبع = إطلاق الضربة. الإثبات فُحص في أول step لهذه اللحظة */
    private fun release(l: Look) {
        state = State.SHOT; shotAt = l.now
        send(doubleArrayOf(fx, fx), doubleArrayOf(fy, fy), if (fast) 16L else 30L, first = false, more = false) { shotAt = nowIs(); waitUntil = shotAt + 150L; est = Double.NaN }
    }

    private companion object {
        /** قيس من تسجيل على هاتف حقيقي: اللعبة تهمل حركة الإصبع في أول 0.11–0.18 ثانية من لمس الطاولة */
        const val HOLD = 175.0
        /** درجات لكل بكسل (صورة بعرض 1920) عند السرعة WHEEL_V، من التسجيل نفسه */
        const val WHEEL = 0.006
        /** بكسل لكل ملّي ثانية */
        const val WHEEL_V = 0.6
        /** بعد لمسة من المستخدم */
        const val USER_PAUSE = 1500L
        /** أقصى تأخر لخبر نهاية حركة بعد وقتها */
        const val LATE = 1500L
    }
}

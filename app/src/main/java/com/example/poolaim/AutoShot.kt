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
 * لا يعمل في أي مباراة على الإنترنت. كل حركة، ومنها ترك العصا، تحتاج أن تكون الطاولة طاولة تدريب (ChetoEngine.notePractice).
 * بلا إثبات لا يتحرك، وإن كانت العصا مسحوبة يعيدها إلى مكانها ولا يطلقها.
 *
 * لا يتوقف من نفسه: خط اختفى، أو لمسة من المستخدم، أو حركة لم تنجح = ينتظر لحظة ويكمل. يوقفه زر ⏸ وحده.
 *
 * كيف يصوّب: لمسة كاملة لكل حركة، يُرفع الإصبع في آخرها (الطريقة التي ثبت أنها تعمل على هاتف حقيقي). قيس هناك أن اللعبة تدير العصا
 * بقدر دوران الإصبع حول البيضاء تماماً، لكنها تهمل حركته في أول اللمسة وقتاً يتغير من لمسة إلى أخرى (0.02 إلى 0.18 ثانية). كان يُعوَّض
 * بمقدار ثابت، فتتجاوز العصا الهدف ثم تعود مرات كثيرة. الآن يبدأ الإصبع بحركة على خط واحد مع البيضاء (لا تدير العصا) حتى تمر تلك
 * اللحظة، ثم يدور بقدر المطلوب تماماً.
 *
 * والوقت: يعرف كم بقي من الدور (المؤقت حول صورة اللاعب). كلما قلّ الوقت قبل أول ضربة جيدة بدل البحث عن الأفضل، فلا يضيع الدور.
 *
 * ولا يترك العصا أبداً إن كان التنبؤ بالتصويب والقوة الفعليين يُدخل البيضاء في جيب.
 * ولا يتركها إلا إن كان هذا التنبؤ يُدخل الكرة (sure): في تسجيل حقيقي من 16 ضربة دخلت كل ضربة كان فيها مؤكداً، وكل ضربة
 * ضاعت لم يكن مؤكداً فيها. غير المؤكدة تُصوَّب من جديد مرة، ثم تُطلب ضربة أضمن منها.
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
        /** الاتجاه الحالي (راديان)، ومقدار السحب الحالي (0–1، أو NaN: العصا مسحوبة ولم يُقرأ مقدار هذه السحبة بعد) */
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
        val frame: Long = now,
        /** الثواني الباقية من الدور، أو NaN إن لم يظهر مؤقت */
        val left: Double = Double.NaN
    )

    enum class State { OFF, WAIT, AIM, PULL, SHOT }

    /** ماذا ينتظر الآن (يظهر في القائمة فقط) */
    enum class Why { NONE, TABLE, TURN, SEARCH, TOUCH, PLAY }

    var why = Why.NONE
        private set

    private enum class Grip { NONE, TABLE, WHEEL, BAR }

    var state = State.OFF
        private set

    /** السرعة: عادي، أو سريع (نصف الوقت) */
    var fast = false

    /** لُمس جيب آخر مرتين ولم يتغير الاختيار: الضربة يجب أن تكون إلى الجيب المختار وحده */
    var onPocketFixed: (() -> Unit)? = null
    /** هذه الضربة لا تُنفَّذ بأمان (البيضاء تدخل): مطلوب ضربة أخرى */
    var onUnsafe: (() -> Unit)? = null
    /** لم يثبت أن هذه الضربة تُدخل الكرة: مطلوب ضربة أضمن إن وُجدت */
    var onDoubt: (() -> Unit)? = null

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
    /** حركات متتالية بدأت ثم أُلغيت */
    private var cancels = 0
    private var stopping = false
    private var again = false

    // ما تعلّمه عن هذا الهاتف (يبقى من ضربة إلى أخرى)
    /** دوران العصا لكل دوران للإصبع حول البيضاء */
    private var sweep = 1.0
    /** عجلة الضبط الدقيق: درجات العصا لكل بكسل في أول الحركة (وتزيد قليلاً كلما طالت) */
    private var wheel = WHEEL
    private var wheelSign = 1.0
    private var wheelWrong = 0
    private var wheelDead = 0
    /** بداية اللمسة على خط البيضاء لم تنفع على هذا الهاتف (العصا لا تصل حيث يُطلب مرات متتالية): دوران مباشر، ويُعوَّض ما يضيع في أوله */
    private var plain = false
    private var offs = 0
    /** آخر دوران صغير على الطاولة لم يحرك العصا: العجلة بدلاً منه */
    private var stuck = 0
    /** لمسات على الطاولة لم تحرك العصا: نجرب مكاناً آخر */
    private var deadGrabs = 0
    /** حركة الإصبع على شريط القوة لكل سحب مقروء */
    private var draw = 1.0

    // الضربة الحالية
    private var tries = 0
    private var before = Double.NaN
    private var turned = 0.0
    private var slid = 0.0
    /** على أي شيء كانت آخر حركة */
    private var moved = Grip.NONE
    private var expect = 0.0
    /** الاتجاه المتوقع: آخر ما قُرئ، ومعه ما يُنتظر من الحركات التي لم تُقرأ نتيجتها */
    private var est = Double.NaN
    /** est مؤكد: قُرئ الاتجاه، ولم تتحرك العصا بعده إلا بدوران قليل (بالدرجات منذ آخر قراءة) */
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
    /** مرات انتهت فيها كل المحاولات لهذه الضربة نفسها */
    private var rounds = 0
    private var roundOf = -1
    private var lined = false
    private var goal = 0.0
    private var aimGoal = 0.0
    private var fixes = 0
    private var misses = 0
    private var fouls = 0
    /** مرات وصل فيها إلى الإطلاق ولم يكن دخول الكرة مؤكداً */
    private var doubts = 0
    /** بداية هذه الضربة: من أول لحظة أمكن فيها اللعب، ويشمل كل اقتراح تغيّر بعدها */
    private var turnFrom = 0L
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
        // كل تشغيل بداية جديدة: لا يبقى شيء من محاولات سابقة لم تنجح
        forget(); est = Double.NaN; noProofAt = 0L; fouls = 0; doubts = 0; fixed = false; taps = 0; tapped = -1; roundOf = -1; rounds = 0; turnFrom = 0L; plain = false; offs = 0; stuck = 0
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

    /** إن كان الإصبع على شريط القوة يعيد العصا إلى مكانها ويرفعه، بلا تسديد */
    private fun drop() {
        if (grip == Grip.BAR) last?.let { letGo(it) }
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
                cancels = if (fine) 0 else cancels + 1
                why = if (cancels >= 2) Why.TOUCH else Why.PLAY
                if (fine) then()
                // المستخدم لمس الشاشة: نترك له اللعب لحظة ثم نكمل
                else { grip = Grip.NONE; rest(); est = Double.NaN; waitUntil = nowIs() + USER_PAUSE }
            }
        }
        // لم تبدأ (الهاتف مشغول، أو خدمة اللمس تعود الآن): نعيد بعد لحظة
        if (!ok && g == gen) {
            busy = false; stopping = false; grip = Grip.NONE; why = Why.TOUCH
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
        if (l.pulling && !l.pull.isNaN()) {
            if (l.frame != pullFrame) { pullSteady = if (!seenPull.isNaN() && abs(l.pull - seenPull) < 0.008) pullSteady + 1 else 0; seenPull = l.pull; pullFrame = l.frame }
        } else { pullSteady = 0; seenPull = Double.NaN }
        expire(l.now)
        // انتهى الدور أو تتحرك الكرات: الضربة التالية بوقت جديد
        if (!l.shown && !l.quiet && !l.pulling) { if (goneAt == 0L) goneAt = l.now else if (l.now - goneAt > 900L) turnFrom = 0L } else { goneAt = 0L; if (turnFrom == 0L) turnFrom = l.now }
        hurry = haste(l)
        if (state == State.OFF || busy) return
        // الإثبات قبل كل حركة. لحظة بلا إثبات: ننتظر. أطول منها: نرفع الإصبع ولا نتحرك
        if (!l.practice) {
            if (noProofAt == 0L) noProofAt = l.now
            why = Why.TABLE
            if (l.now - noProofAt > 400L) { drop(); if (state != State.WAIT) rest() }
            return
        }
        noProofAt = 0L
        if (l.now < waitUntil) return
        when (state) {
            State.WAIT -> waiting(l)
            State.AIM -> aiming(l)
            State.PULL -> pulling(l)
            State.SHOT -> if ((!l.shown && !l.quiet) || l.now - shotAt > 1800L) { rest(); fixed = false; taps = 0; tapped = -1; fouls = 0; doubts = 0; turnFrom = 0L }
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
        if (s == null || l.pulling || (!l.shown && !l.quiet) || l.barX.isNaN() || l.barRest.isNaN()) {
            readyId = -1
            why = if (s == null && (l.shown || l.quiet)) Why.SEARCH else Why.TURN
            return
        }
        if (why != Why.TOUCH) why = Why.PLAY
        if (readyId != l.shotId) { readyId = l.shotId; readyAt = l.now }
        if (l.now - readyAt < (if (fast) 30L else 120L)) return
        if (otherPocket(l, s)) return
        if (roundOf != l.shotId) { roundOf = l.shotId; rounds = 0; doubts = 0 }
        state = State.AIM; tries = 0; nudges = 0; peeks = 0; blind = false; blindAt = 0L; before = Double.NaN; lined = false; endAt = 0L; hidden = false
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

    /** haste عند آخر خطوة */
    private var hurry = 0

    private fun tolerance(s: ShotAdvisor.Shot): Double {
        val t = if (s.pocket < 0) 0.35 else (s.window * 0.16).coerceIn(0.03, 0.2)
        // محاولات كاملة لم تبلغ هذه الدقة: نقبل أوسع قليلاً كل مرة (وداخل نطاق النجاح) بدل أن تبقى العصا تتحرك بلا ضربة
        return if (hurry >= 2) max(t, min(s.window * 0.42, 0.6)) else if (rounds == 0) t else min(t * (1 + rounds), max(t, s.window * 0.42))
    }

    private var goneAt = 0L

    /**
     * كم يستعجل: 0 = الوقت كافٍ. 1 = لا بحث عن ضربة أخرى، تكفي أدق محاولة لهذه. 2 = الدور يكاد ينتهي: يسدد حالما يكون الاتجاه مقبولاً.
     * بلا مؤقت ظاهر يُحسب الوقت من بداية الضربة.
     */
    private fun haste(l: Look): Int {
        val spent = if (turnFrom == 0L) 0L else l.now - turnFrom
        return when {
            !l.left.isNaN() && l.left < 5.5 || spent > 15000L -> 2
            !l.left.isNaN() && l.left < 11.0 || spent > 8000L -> 1
            else -> 0
        }
    }

    /** لا تُطلق هذه الضربة إلا ودخول الكرة مؤكد في التنبؤ. (غير المضمونة أصلاً، ولا يوجد أفضل منها، أو الوقت قليل: تكفي أدق محاولة) */
    private fun mustBeSure(l: Look, s: ShotAdvisor.Shot) = s.pocket >= 0 && s.firm && haste(l) == 0

    /** الاتجاه جيد كفاية للتسديد؟ (وإن كان التنبؤ نفسه يضمن دخول الكرة فربع النطاق يكفي) */
    private fun onTarget(l: Look, s: ShotAdvisor.Shot, err: Double, slack: Double = 1.0): Boolean {
        val e = abs(err); val t = tolerance(s) * slack
        if (s.pocket >= 0 && l.sure && !l.foul && e <= max(t, s.window * 0.25)) return true
        if (mustBeSure(l, s)) return false
        return e <= t && (s.pocket < 0 || e <= 0.025 * slack || tries >= 4 || hurry >= 1)
    }

    /** دخول الكرة غير مؤكد: مرة أخرى بتصويب جديد، ثم ضربة أضمن */
    private fun doubted(l: Look) {
        if (++doubts < 2) return
        doubts = 0; rest(); waitUntil = l.now + 60L; onDoubt?.invoke()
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
        if (otherPocket(l, s)) { state = State.WAIT; return }
        if (!l.shown) { unseen(l, s); return }
        blindAt = 0L
        if (!settled(l)) return
        learn(l)
        est = l.aim; drift = 0.0
        val err = deg(diff(s.angle, l.aim))
        if (onTarget(l, s, err, if (lined) 1.5 else 1.0)) { lined = true; startPull(l, s, false); return }
        lined = false; peeks = 0
        // العصا على الاتجاه المطلوب تماماً والتنبؤ لا يؤكد دخول الكرة: ليست ضربة مضمونة على هذه الطاولة
        if (mustBeSure(l, s) && abs(err) <= 0.025 && !l.sure && (steady >= 2 || l.now - endAt >= 420L)) { doubts = 1; doubted(l); return }
        if (++tries > 8 && mustBeSure(l, s)) { forget(); doubts = 1; doubted(l); return }
        if (tries > 16) { rounds++; forget(); rest(); return }
        // العجلة للضبط الدقيق، والطاولة لما فوقه. وإن لم ينجح أحدهما فالآخر
        if ((abs(err) > 0.6 && !(stuck > 0 && abs(err) <= 9.0)) || wheelDead >= 3) { if (!turnTable(l, l.aim, err) && !turnWheel(l, err.coerceIn(-2.4, 2.4))) waitUntil = l.now + 200L }
        else if (!turnWheel(l, err.coerceIn(-2.4, 2.4)) && !turnTable(l, l.aim, err)) waitUntil = l.now + 200L
    }

    /** ما تعلمناه لا يعمل على هذه الطاولة: نبدأ من القيم المقيسة */
    private fun forget() { sweep = 1.0; wheel = WHEEL; wheelWrong = 0; wheelSign = 1.0; wheelDead = 0; deadGrabs = 0; draw = 1.0 }

    /**
     * خط التصويب لا يُقرأ (الدائرة فوق البيضاء، أو كرة ملاصقة لها). غالباً يعود وحده. وإلا نحرك العصا حتى يظهر،
     * وإن كان لا يظهر عند هذا الاتجاه نفسه نبتعد عنه قليلاً لنقرأ، ثم نعود إليه بحركة محسوبة ونسدد.
     */
    private fun unseen(l: Look, s: ShotAdvisor.Shot) {
        if (blindAt == 0L) blindAt = l.now
        if (l.now - max(blindAt, endAt) < (if (fast) 260L else 340L)) return
        before = Double.NaN
        if (++tries > 16) { forget(); rest(); return }
        val e = if (est.isNaN()) Double.NaN else deg(diff(s.angle, est))
        if (!e.isNaN() && abs(e) < 0.3 && drift < 40.0) {
            // نطاق النجاح أضيق من خطأ الحركة المحسوبة: ضربة أخرى يُقرأ خطها
            if (mustBeSure(l, s) && 0.15 + 0.01 * drift > s.window * 0.5) { doubts = 1; doubted(l); return }
            startPull(l, s, true); return
        }
        val by = when {
            e.isNaN() -> doubleArrayOf(14.0, -30.0, 55.0, -80.0)[nudges++ % 4]
            // على الهدف، لكن بحساب غير مؤكد: نبتعد حتى يُقرأ الاتجاه (كل مرة أبعد)، ثم نعود
            abs(e) < 0.3 || peeks > 0 -> { hidden = true; e + (9.0 + 5.0 * (peeks / 2)) * (if (peeks++ % 2 == 0) 1 else -1) }
            else -> e
        }
        if (!turnTable(l, if (est.isNaN()) 0.0 else est, by)) waitUntil = l.now + 200L
    }

    /** مقارنة ما حدث بما طُلب في الحركة السابقة */
    private fun learn(l: Look) {
        if (before.isNaN()) return
        val got = deg(diff(l.aim, before))
        before = Double.NaN
        when (moved) {
            Grip.TABLE -> if (abs(turned) < 5.0) stuck = if (got / turned < 0.3) stuck + 1 else 0
            else {
                val k = got / turned
                if (!plain) { if (k < 0.6 || k > 1.4) { if (++offs >= 3) { plain = true; sweep = 1.0 } } else offs = 0 }
                if (k < 0.05) deadGrabs++
                else { deadGrabs = 0; if (abs(turned) >= 12.0) sweep = (sweep * 0.5 + k * 0.5).coerceIn(0.7, 1.3) }
            }
            Grip.WHEEL -> if (abs(slid) >= 8.0) {
                val k = got / (reach(slid) * wheelSign)
                if (abs(got) < 0.012) { if (++wheelDead < 3) wheel = max(wheel * 0.6, WHEEL * 0.1) }
                else if (k < 0) { if (++wheelWrong >= 2) { wheelSign = -wheelSign; wheelWrong = 0 } }
                else { wheelDead = 0; wheelWrong = 0; wheel = (wheel * 0.25 + k * 0.75).coerceIn(WHEEL * 0.08, WHEEL * 14) }
            }
            else -> Unit
        }
    }

    private fun hits(l: Look, x: Double, y: Double) = l.blocked.any { x >= it[0] - 6 && x <= it[2] + 6 && y >= it[1] - 6 && y <= it[3] + 6 }

    private fun turnedBy(by: Double) { expect = by; drift += abs(by); est = if (est.isNaN()) est else est + rad(by); endAt = nowIs(); steady = 0; seenAim = Double.NaN }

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
     * لمسة واحدة كاملة على الطاولة تدير العصا err درجة. أولها ذهاب وإياب على الخط نفسه بين البيضاء والإصبع: لا يدير العصا، ويمر معه الوقت
     * الذي تهمله اللعبة (وهو متغير)، ثم دوران بالقدر المطلوب. واللمسة كلها بسرعة واحدة.
     * الأفضل أن يبدأ الإصبع على خط التصويب الحالي: وإن عدّت اللعبة اللمسة «ضغطاً للتصويب» وجّهت العصا قرب الهدف أيضاً.
     */
    private fun turnTable(l: Look, from: Double, err: Double): Boolean {
        val R = l.geom.ballR
        // الأبعد عن البيضاء أدق. وقربها ممنوع: حين تكون بيد اللاعب يحركها السحب هناك بدل أن يدير العصا
        var radii = doubleArrayOf(34.0, 28.0, 23.0, 19.0, 16.0, 13.5, 11.0, 9.0)
        // لمسات سابقة لم تحرك العصا: مكان آخر
        if (deadGrabs % 2 == 1) radii = radii.reversedArray()
        val quick = fast || hurry >= 1
        fun go(r: Double, a0: Double, want: Double): Boolean {
            val slow = if (quick) 300.0 + abs(want) * 1.2 else 430.0 + abs(want) * 3.0
            val t = want / sweep * (if (plain) slow / (slow - 100.0) else 1.0)
            // إلى الداخل قليلاً ثم عودة: يبقى داخل الطاولة ما دام القوس داخلها
            val dip = 1.6
            if (!arcFits(l, l.cueX, l.cueY, r * R, a0, t) || !arcFits(l, l.cueX, l.cueY, (r - dip) * R, a0, 0.0)) return false
            val arc = abs(rad(t)) * r * R
            val turnMs = (if (quick) 70.0 + abs(t) * 1.3 else 120.0 + abs(t) * 2.0).coerceAtMost(if (quick) 260.0 else 420.0)
            // سرعة الإصبع: يكمل القوس في وقته، ولا تقل عن حركة واضحة في أول اللمسة
            val v = if (plain) max(arc / slow, 0.001) else max(arc / turnMs, 0.25)
            val lead = if (plain) 0.0 else v * LEAD
            val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
            fun at(q: Double, a: Double) { xs.add(l.cueX + q * cos(a)); ys.add(l.cueY + q * sin(a)) }
            // عدد زوجي من الأنصاف كي ينتهي حيث يبدأ القوس
            val legs = 2 * max(1, kotlin.math.ceil(lead / (2 * dip * R)).toInt()); val dep = lead / legs
            at(r * R, a0)
            if (lead > 0.0) for (k in 1..legs) at(r * R - (if (k % 2 == 1) dep else 0.0), a0)
            val n = max(1, (abs(t) / 3).toInt() + 1)
            for (k in 1..n) at(r * R, a0 + rad(t) * k / n)
            // لمسة قرب جيب قد تعني اختياره
            for (p in 0 until 6) { val c = ChetoEngine.pocketMark(l.geom, p); if (hypot(xs[0] - c[0], ys[0] - c[1]) < 4.5 * R) return false }
            before = l.aim.takeIf { l.shown } ?: Double.NaN
            turned = if (plain) want / sweep else t; moved = Grip.TABLE
            send(xs.toDoubleArray(), ys.toDoubleArray(), ((lead + arc) / v).toLong(), first = true, more = false) { turnedBy(want) }
            return true
        }
        if (deadGrabs == 0 && l.shown) for (r in radii) if (r >= 11.0 && go(r, from, err)) return true
        // لا متسع على خط التصويب: أي مكان آخر يتسع للدوران كله، الأبعد أولاً. وإلا فجزء منه الآن والباقي بلمسة أخرى
        for (part in doubleArrayOf(1.0, 0.65, 0.4, 0.2)) {
            if (part < 1.0 && abs(err) < 8.0) break
            for (r in radii) for (k in 0 until 36) {
                val o = (if (k % 2 == 0) 1 else -1) * ((k + 1 + deadGrabs * 9) / 2) * 10.0
                if (go(r, from + rad(o), err * part)) return true
            }
        }
        return false
    }

    /** أثر حركة طولها d بكسل على العجلة (بوحدة أول الحركة): تزيد قليلاً كلما طالت. قيس من تسجيل على هاتف حقيقي */
    private fun reach(d: Double) = d * (1.0 + abs(d) / WHEEL_GROW)

    /** عجلة الضبط الدقيق بجانب الطاولة، بسرعة إصبع ثابتة: الدوران يتناسب مع المسافة. الإصبع للأسفل يزيد الزاوية */
    private fun turnWheel(l: Look, err: Double): Boolean {
        val g = l.geom
        if (l.barX.isNaN()) return false
        // العجلة على الجانب المقابل لشريط القوة
        val x = g.cx + (if (l.barX > g.cx) -173.8 else 173.8) * g.scale
        val top = g.pxY(-50.0); val bottom = g.pxY(54.0); val lim = bottom - top
        // طول الحركة التي أثرها err: حل reach(d) = err / wheel
        val q = err / wheel
        var d = (if (q < 0) -1 else 1) * WHEEL_GROW / 2 * (kotlin.math.sqrt(1.0 + 4.0 * abs(q) / WHEEL_GROW) - 1.0) * wheelSign
        if (abs(d) < 2.0) d = if (d < 0) -2.0 else 2.0
        d = d.coerceIn(-lim * 0.85, lim * 0.85)
        // أول موضع لا يمر بأيقونة
        val y0 = doubleArrayOf(0.5, 0.35, 0.65, 0.2, 0.8, 0.08, 0.92).map { top + lim * it - d / 2 }.firstOrNull { a ->
            min(a, a + d) >= top && max(a, a + d) <= bottom && (0..8).none { hits(l, x, a + d * it / 8.0) }
        } ?: return false
        slid = d; moved = Grip.WHEEL; before = l.aim.takeIf { l.shown } ?: Double.NaN
        val by = reach(d) * wheelSign * wheel
        send(doubleArrayOf(x, x), doubleArrayOf(y0, y0 + d), max(24L, (abs(d) / WHEEL_V).toLong()), first = true, more = false) { turnedBy(by) }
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
        if (!l.pulling || l.pull.isNaN()) {
            // لم تُقرأ القوة: ننتظر، ثم نعيد السحب. وإن تكرر نعتمد على نسبة الحركة التي تعلمناها
            if (since > 650L) { if (misses >= 2) release(l) else { misses++; letGo(l); state = State.AIM; waitUntil = l.now + 350L } }
            return
        }
        // صورة قديمة تُظهر السحب كما كان قبل الحركة: ننتظر الجديدة
        val fresh = abs(l.pull - pullWas) > abs(pullBy) * 0.4
        if (!((since >= 60L && pullSteady >= 1 && fresh) || since >= 320L)) return
        val e = goal - l.pull
        val full = goal > 0.985 && l.pull > 0.97
        if (abs(e) > (if (hurry >= 2) 0.035 else 0.014) && !full && fixes < 5) {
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
            if (++fouls >= 2 || hurry >= 1) { fouls = 0; rest(); onUnsafe?.invoke() }
            return
        }
        // أثناء السحب لا يتغير الاتجاه. إن قُرئ بعيداً عن المطلوب فقد تحركت العصا قبل السحب: نعيدها ونصوّب من جديد
        val err = if (l.shown) deg(diff(aimGoal, l.aim)) else 0.0
        val must = mustBeSure(l, s) && !blind
        // التأكيد يُحسب من صورة بعد نهاية السحب: لحظة أخرى قبل الحكم
        if (must && !l.sure && since < 450L) return
        val good = blind || (if (must) l.sure && (abs(e) <= 0.035 || full) else misses >= 3 || hurry >= 2 && abs(err) <= max(1.0, s.window) || ((abs(e) <= 0.035 || full) &&
            (s.pocket >= 0 && l.sure || abs(err) <= tolerance(s) * 1.6 + 0.01 && (s.pocket < 0 || tries >= 3 || !s.firm || hurry >= 1))))
        if (!good) {
            misses++; tries = max(tries, 1); letGo(l); state = State.AIM; lined = false; waitUntil = l.now + (if (fast) 260L else 350L)
            if (must) doubted(l)
            return
        }
        release(l)
    }

    /** رفع الإصبع = إطلاق الضربة. الإثبات فُحص في أول step لهذه اللحظة */
    private fun release(l: Look) {
        state = State.SHOT; shotAt = l.now
        send(doubleArrayOf(fx, fx), doubleArrayOf(fy, fy), if (fast) 16L else 30L, first = false, more = false) { shotAt = nowIs(); waitUntil = shotAt + 150L; est = Double.NaN }
    }

    private companion object {
        /** قيس من تسجيلات على هاتف حقيقي: اللعبة تهمل حركة الإصبع في أول 0.02–0.18 ثانية من لمس الطاولة. نقضيها في حركة لا تدير العصا */
        const val LEAD = 190.0
        /** طول الحركة على العجلة (بكسل) الذي يتضاعف عنده أثرها */
        const val WHEEL_GROW = 200.0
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

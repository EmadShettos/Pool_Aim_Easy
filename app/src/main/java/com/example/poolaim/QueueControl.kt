package com.example.poolaim

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * «الدخول التلقائي للطاولات» على الهاتف: إعداداته داخل القائمة العائمة، وشريط الحالة الصغير، وتعلّم زر بلمسة، وتنفيذ أوامر
 * TableQueue بالإذن نفسه الذي يستخدمه «تسديد تلقائي». لا تُرسل لمسة واحدة أثناء البحث عن خصم أو أثناء المباراة.
 * الإعلانات التي تفتحها اللعبة بين المباريات يغلقها من زر إغلاقها حين يظهر (AdPass)، فلا تقف الدورة عندها.
 */
class QueueControl(private val ctx: Context, private val wm: WindowManager, private val main: Handler, private val vision: Handler, private val host: Host) {

    /** ما يحتاجه من خدمة شيتو */
    interface Host {
        fun size(): Point
        /** false = الإذن غير مفعّل، وقد طُلب من المستخدم */
        fun handsReady(): Boolean
        /** خدمة الإذن تعمل الآن */
        fun handsLive(): Boolean
        /** حركة إصبع ببكسلات الشاشة */
        fun stroke(xs: FloatArray, ys: FloatArray, ms: Long, first: Boolean, more: Boolean, done: (Boolean) -> Unit): Boolean
        /** أماكن نوافذ شيتو الأخرى الآن (بكسلات الشاشة)، وإخفاؤها لحظة اللمس إن كانت فوق الزر */
        fun covers(x: Float, y: Float): Boolean
        fun hide(on: Boolean)
        /** مستطيلات نوافذ شيتو الظاهرة (بكسلات الشاشة): يسار، أعلى، يمين، أسفل */
        fun windows(): List<IntArray>
        /** إعلان مفتوح: أيقونات شيتو تبتعد عن أركان الشاشة حيث أزرار الإغلاق، وتعود بعده */
        fun aside(on: Boolean)
        /** زر الرجوع في الهاتف */
        fun back(): Boolean
        /** شاشة ساكنة لا ترسل صوراً: إعادة رسم نافذة من نوافذنا تطلب صورة جديدة */
        fun redraw()
        /** تغيّرت الحالة أو الإعدادات: المفتاح العائم والقائمة */
        fun changed()
        /** خطوط التنبؤ: تختفي فوق قوائم اللعبة (كانت ترسم فوق أزرارها) وتعود مع المباراة */
        fun lines(show: Boolean)
        /** القائمة العائمة على إعداداته */
        fun openMenu()
    }

    private companion object {
        const val PREFS = "pool_aim"
        const val P = "queue_"
        val PERCENTS = intArrayOf(1, 2, 5, 10, 15, 20, 25, 30, 40, 50, 75, 100)
        val MATCHES = intArrayOf(0, 1, 5, 10, 20, 30, 50, 75, 100, 150, 200, 300, 500)
        /** 0 ثم 100، 250، 500، 1K ... 100B */
        val AMOUNTS: LongArray = ArrayList<Long>().apply { add(0L); var u = 100L; while (u < 100_000_000_000L) { add(u); add(u * 5 / 2); add(u * 5); u *= 10 }; add(u) }.toLongArray()
        const val EYES_MS = 300L
        const val EYES_SEARCH_MS = 900L
        /** آخر قائمة معروفة مضى عليها هذا الوقت: الخطوط تعود. وبعد المباراة تنتظر المباراة التالية */
        const val HUSH_MS = 2_500L
        const val AD_LOST_MS = 4_000L
    }

    private val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val isAr get() = Lang.isAr(ctx)
    private fun t(ar: String, en: String) = if (isAr) ar else en

    // ---------- الإعدادات ----------

    private var mode = TableQueue.Mode.values()[sp.getInt(P + "mode", 0).coerceIn(0, 3)]
    private var order = TableQueue.Order.values()[sp.getInt(P + "order", 0).coerceIn(0, 2)]
    private fun list(key: String, ok: (Long) -> Boolean): ArrayList<Long> = ArrayList((sp.getString(P + key, "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.filter(ok).distinct())
    /** الطاولات المختارة في «1 ضد 1» (برسوم دخولها)، ورهانات «9 كرات» المختارة */
    private val tables = list("tables") { it == TableList.ALL_IN || TableList.of(it) != null }
    private val bets = list("bets") { it in TableList.BETS }
    private var percent = sp.getInt(P + "percent", 25)
    private var reserve = sp.getLong(P + "reserve", 0L)
    private var target = sp.getLong(P + "target", 0L)
    private var maxMatches = sp.getInt(P + "matches", 50)
    private var delayRandom = sp.getBoolean(P + "random", true)
    private var delayMin = sp.getInt(P + "min", 3)
    private var delayMax = sp.getInt(P + "max", 8)
    private var resultSec = sp.getInt(P + "result", 3)
    private var nine = sp.getBoolean(P + "nine", false)
    private var member = sp.getBoolean(P + "member", false)
    private var nineTable = sp.getInt(P + "nine_table", 0).coerceIn(0, TableList.NINE.size - 1)
    private val chosen get() = if (nine) bets else tables

    private fun save() {
        sp.edit().putInt(P + "mode", mode.ordinal).putInt(P + "order", order.ordinal).putString(P + "tables", tables.joinToString(",")).putString(P + "bets", bets.joinToString(","))
            .putInt(P + "percent", percent).putLong(P + "reserve", reserve).putLong(P + "target", target).putInt(P + "matches", maxMatches)
            .putBoolean(P + "random", delayRandom).putInt(P + "min", delayMin).putInt(P + "max", delayMax).putInt(P + "result", resultSec)
            .putBoolean(P + "nine", nine).putBoolean(P + "member", member).putInt(P + "nine_table", nineTable).apply()
    }

    private fun config() = TableQueue.Config(
        mode, if (mode == TableQueue.Mode.FIXED) chosen.take(1) else chosen.toList(), order, percent, reserve, target, maxMatches,
        delayMin, if (delayRandom) delayMax else delayMin, resultSec, member, nine, nineTable
    )

    // ---------- الحالة ----------

    /** يعمل الآن (خيط الواجهة) */
    var on = false
        private set
    private var closed = false
    private var last: TableQueue.Why? = null
    private var endLine = ""

    // على خيط الرؤية فقط
    private var queue: TableQueue? = null
    /** إعدادات التشغيل الجاري: ما يغيّره المستخدم أثناءه يسري من التشغيل التالي */
    private var live = TableQueue.Config(TableQueue.Mode.FIXED)
    private val keys = ScreenMemory()
    private var keysLoaded = false
    private var eyesAt = 0L
    private var seen: TableQueue.Seen? = null
    private var width = 0.0
    private var teachAt = 0L
    private var teachX = 0.0
    private var teachY = 0.0
    private var acting = false
    private var actingAt = 0L
    private var shown = ""
    /** آخر لحظة رُئيت فيها قائمة معروفة من قوائم اللعبة. 0 = الخطوط ظاهرة */
    private var hushAt = 0L

    /** القائمة العائمة مفتوحة فوق اللعبة، أو المستخدم يعلّمه زراً: لا خطوات */
    @Volatile private var paused = false
    @Volatile var menuOpen = false

    /** سطر تنبيه واحد فوق إعداداته، يختفي مع أول تغيير */
    private var message = ""
    private fun note(s: String) { message = s; host.openMenu(); host.changed() }

    fun start() {
        if (closed || on) return
        val c = config()
        if ((c.mode == TableQueue.Mode.FIXED || c.mode == TableQueue.Mode.LIST) && c.fees.isEmpty()) {
            note(if (nine) t("اختر الرهان أولاً", "choose a bet first") else t("اختر الطاولة أولاً", "choose a table first")); return
        }
        if (!host.handsReady()) return
        on = true; last = null; endLine = ""; message = ""
        addPill()
        vision.post {
            if (!keysLoaded) { keysLoaded = true; keys.load(sp.getString(P + "keys", "") ?: "") }
            live = c; queue = TableQueue(c); seen = null; eyesAt = 0L; acting = false; shown = ""; hushAt = 0L; QueueEyes.reset(); oursAt = 0L; left = false; adAt = 0L
            vision.removeCallbacks(tick); vision.postDelayed(tick, 300L)
        }
        host.changed()
    }

    fun stop() { finish(TableQueue.Why.USER, "") }

    private fun finish(why: TableQueue.Why, line: String) {
        if (!on) return
        on = false; last = why; endLine = line
        endTeach()
        vision.post { queue?.stop(why); queue = null; seen = null; teachAt = 0L; free(); hush(false) }
        if (why == TableQueue.Why.USER) removePill() else setPill(whyText(why) + line, false)
        host.changed()
    }

    fun close() {
        closed = true; on = false
        vision.post { queue = null; free() }
        endTeach(); removePill()
    }

    private fun free() { NumberVision.release(); AdEyes.release(); if (away) { away = false; main.post { host.aside(false) } } }

    private fun whyText(w: TableQueue.Why): String = when (w) {
        TableQueue.Why.USER -> t("توقف", "stopped")
        TableQueue.Why.TARGET -> t("توقف: وصلت إلى هدف الربح", "stopped: target reached")
        TableQueue.Why.RESERVE -> t("توقف: الرصيد عند الحد الأدنى", "stopped: balance at the minimum")
        TableQueue.Why.NO_TABLE -> t("توقف: لا طاولة تناسب الرصيد والإعدادات", "stopped: no table fits the balance and settings")
        TableQueue.Why.LOCKED -> t("توقف: الطاولة مقفلة في حسابك", "stopped: the table is locked on your account")
        TableQueue.Why.MAX_MATCHES -> t("توقف: اكتمل عدد المباريات", "stopped: match count reached")
    }

    // ---------- خيط الرؤية ----------

    /**
     * كل صورة جديدة. table: طاولة اللعب مقروءة، وsigns: ما يظهر من شريط المباراة فوقها. الاثنان معاً بلا زر رجوع أحمر = مباراة حقيقية،
     * فالطاولة وحدها قد تبقى من المباراة السابقة على شاشتي البحث والفائز، وفيهما رصيد قد يشبه عملات الشريط.
     * وخارج المباراة لا تُحسب صورة إعلان مباراة. cues: قائمة العصيان مفتوحة، وهي أثناء المباراة جزء منها
     */
    fun onFrame(f: RgbFrame, table: Boolean, cues: Boolean, now: Long, signs: () -> Int) {
        val q = queue ?: return
        width = f.w.toDouble()
        val playing = table && signs() != 0 && QueueEyes.back(f) == null
        if ((cues && q.phase == TableQueue.Phase.MATCH) || (playing && (q.phase == TableQueue.Phase.MATCH || !QueueEyes.overlaid(f, ours)))) {
            // إعلان مفتوح قبل لحظة: لا مباراة تبدأ من إعلان. صورته قد تشبه الطاولة، فننتظر بلا أي لمسة
            if (q.ads.open && q.phase != TableQueue.Phase.MATCH && now - adAt < AD_LOST_MS) return
            if (seen?.match != true) { seen = TableQueue.Seen(true); eyesAt = 0L }
            teachAt = 0L; left = false
            hush(false)
            if (now - eyesAt < EYES_MS) return
            eyesAt = now
            run(q.step(seen!!, now, width), q)
            return
        }
        // مباراة ظهر فوقها شريط أزرار الهاتف لحظة: لا لمسة واحدة حتى تتضح
        if (playing) { seen = null; return }
        if (seen?.match == true) { seen = null; eyesAt = 0L }
        if (teachAt > 0L) { if (now >= teachAt) { teachAt = 0L; learn(f) }; return }
        if (paused || menuOpen || acting) { seen = null; return }
        // اللعبة أفقية: شاشة رأسية = خرج منها، ننتظر عودته. إلا إعلاناً رأسياً، أو متجراً فتحه الإعلان
        if (f.w < f.h * 1.3 && !q.tallIsOurs(now)) { seen = null; left = true; return }
        if (!host.handsLive()) { seen = null; say(t("إذن «تسديد تلقائي» متوقف", "the \"Auto shot\" permission is off"), false); eyesAt = now; return }
        if (now - eyesAt < (if (q.phase == TableQueue.Phase.ENTERED) EYES_SEARCH_MS else EYES_MS)) return
        var s = QueueEyes.look(f, keys, live.nine, ours, q.ads.open, q.hunting(now), q.ads.due(now))
        // خرج المستخدم من اللعبة بنفسه: ما يظهر بعدها تطبيق آخر لا إعلان، حتى نرى شاشة من اللعبة
        if (left) when (s.view) {
            QueueEyes.View.AD -> s = TableQueue.Seen(false)
            QueueEyes.View.NONE, QueueEyes.View.DIALOG, QueueEyes.View.KEY -> Unit
            else -> left = false
        }
        val t = SystemClock.uptimeMillis()
        eyesAt = t; seen = s
        if (s.view != QueueEyes.View.NONE) hush(true) else if (hushAt > 0L && t - hushAt > HUSH_MS && q.phase != TableQueue.Phase.RESULT && !q.ads.open) hush(false)
        run(q.step(s, t, width), q)
        if (s.view == QueueEyes.View.AD || s.view == QueueEyes.View.BREAK) adAt = t
        // الأيقونات تبتعد عن الركنين العلويين أثناء الإعلان، وأثناء البحث عن زر إغلاق في شاشة لا نعرفها
        val ad = s.view == QueueEyes.View.AD || s.view == QueueEyes.View.BREAK || q.ads.open || q.hunting(t)
        if (ad != away) { away = ad; main.post { host.aside(ad); where() } } else if (t - oursAt > 1_500L) { oursAt = t; main.post { where() } }
    }

    /** أماكن نوافذ شيتو على الصورة: لا يقرؤها شيتو ظناً أنها من الإعلان (كلمة «الإغلاق» في شريطه مثلاً) */
    @Volatile private var ours: List<DoubleArray> = emptyList()
    private var oursAt = 0L
    /** خرج المستخدم من اللعبة ولم يعد إليها بعد */
    private var left = false
    /** آخر صورة إعلان */
    private var adAt = 0L
    /** الأيقونات مبتعدة عن الأركان */
    private var away = false
    private fun where() {
        val w = width; if (w <= 0) return
        val k = w / host.size().x; val l = ArrayList<DoubleArray>()
        for (r in host.windows()) l.add(DoubleArray(4) { r[it] * k })
        pill?.let { v -> if (v.visibility == View.VISIBLE) { val a = IntArray(2); v.getLocationOnScreen(a); l.add(doubleArrayOf(a[0] * k, a[1] * k, (a[0] + v.width) * k, (a[1] + v.height) * k)) } }
        ours = l
    }

    private fun hush(on: Boolean) {
        val was = hushAt > 0L
        hushAt = if (on) SystemClock.uptimeMillis() else 0L
        if (was != on) main.post { host.lines(!on) }
    }

    /** الصور تأتي فقط حين تتغير الشاشة: إن سكنت نطلب واحدة. لا خطوة أبداً على صورة قديمة */
    private val tick = object : Runnable {
        override fun run() {
            if (queue == null) return
            val now = SystemClock.uptimeMillis()
            // النظام لم يُبلغ بانتهاء الحركة (أُعيد تشغيل الإذن أثناءها)
            if (acting && now - actingAt > 5_000L) after(true)
            if (now - eyesAt > 700L) host.redraw()
            vision.postDelayed(this, 300L)
        }
    }

    private fun run(d: TableQueue.Do, q: TableQueue) {
        when (d) {
            is TableQueue.Do.Nothing -> Unit
            is TableQueue.Do.Tap -> touch(d.x, d.y)
            is TableQueue.Do.Drag -> drag(d.dx)
            is TableQueue.Do.Back -> goBack()
            // السؤال يظهر في الشريط من Note
            is TableQueue.Do.Ask -> Unit
            is TableQueue.Do.Stop -> {
                val line = profit(q); queue = null
                main.post { finish(d.why, line) }
                return
            }
        }
        show(q)
    }

    private fun profit(q: TableQueue): String {
        if (q.firstCoins < 0 || q.matches == 0) return ""
        val p = q.lastCoins - q.firstCoins
        return t(" · المباريات ${q.matches} · الربح ", " · matches ${q.matches} · profit ") + "\u200E" + (if (p < 0) "−" else "+") + TableList.short(abs(p))
    }

    /** الشريط يُخفى أثناء البحث والمباراة */
    private fun show(q: TableQueue) {
        val n = q.note
        if (n == TableQueue.Note.SEARCH || n == TableQueue.Note.MATCH) { say("", false); return }
        if (n == TableQueue.Note.UNKNOWN) { say(t("شاشة لا أعرف زرها. اضغط هنا ثم المس الزر", "I don't know this screen. Tap here, then tap the button"), true); return }
        if (n == TableQueue.Note.APPROVE) { say(t("نافذة موافقة جديدة. اضغط هنا ثم المس زر الموافقة، مرة واحدة فقط", "A new approval window. Tap here, then tap its approve button, just this once"), true); return }
        say(when (n) {
            TableQueue.Note.WAITING -> name(q.goal) + (if (q.leftMs <= 0L) t(" · يدخل الآن", " · entering now") else t(" · يدخل بعد ${(q.leftMs + 999) / 1000} ث", " · enters in ${(q.leftMs + 999) / 1000} s"))
            TableQueue.Note.RESULT -> t("انتهت المباراة", "match ended")
            TableQueue.Note.NO_COINS -> t("لا أرى الرصيد", "I can't see the balance")
            TableQueue.Note.TWO_WINS -> t("ماوي مباراتان: أكمل أنت حتى قائمة الطاولات", "Maui is two matches: continue yourself until the tables list")
            TableQueue.Note.AD -> t("إعلان · ينتظر زر الإغلاق", "ad · waiting for its close button")
            TableQueue.Note.AD_CLOSE -> t("يغلق الإعلان", "closing the ad")
            TableQueue.Note.AD_HELP -> t("لا أرى زر إغلاق هذا الإعلان. أغلقه أنت وأكمل أنا", "I can't see this ad's close button. Close it and I'll carry on")
            TableQueue.Note.RETRY -> t("الدخول لم يفتح، أعيد المحاولة بعد قليل", "entry did not open, retrying soon")
            else -> when (seen?.view) {
                QueueEyes.View.BET -> t("يختار الرهان", "choosing the bet")
                QueueEyes.View.DIALOG, QueueEyes.View.KEY -> t("يكمل من النافذة", "passing the window")
                else -> t("يبحث عن الطاولة", "looking for the table")
            }
        } + (if (live.maxMatches > 0) " · ${q.matches}/${live.maxMatches}" else ""), false)
    }

    private fun say(s: String, ask: Boolean) {
        if (s == shown) return
        shown = s
        main.post { if (on) setPill(s, ask) }
    }

    private fun nineName(i: Int) = TableList.NINE[i].let { if (isAr) it.first else it.second }

    private fun name(fee: Long): String = when {
        live.nine -> nineName(live.nineTable) + " " + TableList.short(fee)
        fee == TableList.ALL_IN -> t("موناكو", "Monaco")
        else -> TableList.of(fee)?.let { it.name(isAr) + " " + TableList.short(it.prize) } ?: TableList.short(fee)
    }

    private fun kx() = host.size().x / width
    /** زر تحت نافذة من نوافذ شيتو: تُخفى لحظة ثم تعود */
    private fun touch(x: Double, y: Double) {
        if (acting) return
        acting = true; actingAt = SystemClock.uptimeMillis()
        val px = (x * kx()).toFloat(); val py = (y * kx()).toFloat()
        main.post {
            val under = host.covers(px, py) || pillCovers(px, py)
            if (under) { host.hide(true); pill?.visibility = View.GONE }
            vision.postDelayed({
                val ok = allowedNow() && host.stroke(floatArrayOf(px, px + 1f), floatArrayOf(py, py), 70L, true, false) { after(under) }
                if (!ok) after(under)
            }, if (under) 180L else 0L)
        }
    }

    /** زر الرجوع في الهاتف. على الإعلان نفسه فقط: آخر صورة قُرئت إعلان، لا شاشة من اللعبة */
    private fun goBack() {
        if (acting || !allowedNow() || seen?.view != QueueEyes.View.AD) return
        host.back()
        seen = null; eyesAt = SystemClock.uptimeMillis()
    }

    /** آخر فحص قبل اللمس نفسه: لم تبدأ مباراة ولم يوقفه المستخدم */
    private fun allowedNow(): Boolean { val q = queue ?: return false; return q.phase != TableQueue.Phase.MATCH && seen?.match != true && !paused && !menuOpen }

    private fun after(under: Boolean) {
        acting = false; seen = null; eyesAt = SystemClock.uptimeMillis()
        if (under) main.postDelayed({ host.hide(false); if (on) pill?.visibility = if (pill?.text.isNullOrEmpty()) View.GONE else View.VISIBLE }, 250L)
    }

    /** سحب أفقي ثم ثبات قصير، كي تقف القائمة حيث تركها الإصبع */
    private fun drag(dx: Double) {
        if (acting) return
        acting = true; actingAt = SystemClock.uptimeMillis()
        val k = kx(); val size = host.size()
        val y = (size.y * 0.5).toFloat()
        val d = (dx * k).coerceIn(-size.x * 0.6, size.x * 0.6)
        val x0 = size.x / 2 + d / 2
        val n = 14
        val xs = FloatArray(n) { val u = it / (n - 1.0); (x0 - d * (u * (2 - u))).toFloat() }
        val ys = FloatArray(n) { y }
        val ok = allowedNow() && host.stroke(xs, ys, 420L, true, true) { went ->
            val end = went && host.stroke(floatArrayOf(xs[n - 1], xs[n - 1] + 2f), floatArrayOf(y, y), 180L, false, false) { after(false) }
            if (!end) after(false)
        }
        if (!ok) after(false)
    }

    // ---------- تعلّم زر من لمسة ----------

    private var teachView: View? = null

    private fun teach() {
        if (!on || teachView != null) return
        paused = true
        pill?.visibility = View.GONE
        val v = TextView(ctx).apply {
            text = t("المس الآن الزر الذي يكمل الدورة\n(موافقة، متابعة، أو إغلاق ✕)\nلا تلمس زر شراء أو اشتراك", "Now tap the button that continues the cycle\n(approve, continue, or close ✕)\nDo not tap a purchase or subscription button")
            setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(0x66000000) }
        }
        v.setOnTouchListener { w, e ->
            if (e.actionMasked == MotionEvent.ACTION_UP) {
                w.performClick()
                val x = e.rawX; val y = e.rawY
                endTeach()
                vision.post {
                    val k = kx()
                    teachX = x / k; teachY = y / k
                    // تُزال النافذة من الصورة أولاً
                    teachAt = SystemClock.uptimeMillis() + 450L
                    vision.postDelayed({ host.redraw() }, 600L)
                }
            }
            true
        }
        val lp = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, "ChetoTeach")
        runCatching { wm.addView(v, lp) }.onSuccess { teachView = v }.onFailure { paused = false }
    }

    private fun endTeach() {
        teachView?.let { v -> runCatching { wm.removeView(v) } }
        teachView = null
        paused = false
    }

    private fun learn(f: RgbFrame) {
        val q = queue ?: return
        val view = QueueEyes.see(f, keys, live.nine).view
        val msg = if (view == QueueEyes.View.TABLES || view == QueueEyes.View.NINE || view == QueueEyes.View.BET) t("هذه أدخلها وحدي", "I enter these by myself")
        else if (QueueEyes.priced(NumberVision.read(f), f, teachX, teachY)) t("هذا زر عليه مبلغ، لا أضغطه", "that button has an amount on it, I won't press it")
        else if (keys.learn(f, teachX, teachY, live.nine)) {
            sp.edit().putString(P + "keys", keys.save()).apply()
            t("تعلّمت الزر", "learned the button")
        } else t("المكان فارغ، المس الزر نفسه", "that spot is empty, tap the button itself")
        seen = null; eyesAt = SystemClock.uptimeMillis() + 900L
        q.taught(SystemClock.uptimeMillis())
        say(msg, false)
    }

    /** نسيان الأزرار (تغيّر شكل اللعبة أو تعلّم زراً خطأ) */
    private fun forget() {
        vision.post { keys.keys.clear(); keysLoaded = true; sp.edit().remove(P + "keys").apply() }
        message = t("مُسحت الأزرار", "buttons cleared"); host.changed()
    }

    // ---------- شريط الحالة ----------

    private var pill: TextView? = null
    private var pillAsk = false

    private fun dp(v: Float): Int = (v * ctx.resources.displayMetrics.density).roundToInt()

    private fun params(w: Int, h: Int, name: String) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT
    ).apply {
        title = name
        gravity = Gravity.TOP or Gravity.START
        if (android.os.Build.VERSION.SDK_INT >= 30) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        else if (android.os.Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    private fun addPill() {
        if (pill != null) return
        // المفتاح الأصفر هو التشغيل والإيقاف. الشريط للحالة فقط: الضغط عليه يعلّمه الزر، أو يفتح الإعدادات، أو يزيل رسالة التوقف
        val text = TextView(ctx).apply {
            setTextColor(Color.WHITE); textSize = 12f; gravity = Gravity.CENTER; maxLines = 2; maxWidth = dp(260f); setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            background = GradientDrawable().apply { cornerRadius = dp(14f).toFloat(); setColor(0xE6111827.toInt()) }
            setOnClickListener { if (pillAsk) teach() else if (on) host.openMenu() else removePill() }
            visibility = View.GONE
        }
        val lp = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, "ChetoQueue").apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(4f) }
        runCatching { wm.addView(text, lp) }.onSuccess { pill = text }
    }

    private fun setPill(s: String, ask: Boolean) {
        if (s.isNotEmpty() && pill == null) addPill()
        pillAsk = ask
        pill?.text = s
        (pill?.background as? GradientDrawable)?.setColor(if (ask) 0xF07C3AED.toInt() else 0xE6111827.toInt())
        pill?.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun removePill() { pill?.let { v -> runCatching { wm.removeView(v) } }; pill = null }

    private fun pillCovers(x: Float, y: Float): Boolean {
        val v = pill ?: return false
        if (v.visibility != View.VISIBLE) return false
        val a = IntArray(2); v.getLocationOnScreen(a)
        val m = dp(6f)
        return x >= a[0] - m && x <= a[0] + v.width + m && y >= a[1] - m && y <= a[1] + v.height + m
    }

    /** تدوير الشاشة */
    fun rotated() { endTeach() }

    // ---------- إعداداته داخل القائمة العائمة ----------

    private fun next(a: IntArray, v: Int, d: Int): Int { val i = a.indices.minByOrNull { abs(a[it] - v) } ?: 0; return a[(i + d).coerceIn(0, a.size - 1)] }
    private fun next(a: LongArray, v: Long, d: Int): Long { val i = a.indices.minByOrNull { abs(a[it] - v) } ?: 0; return a[(i + d).coerceIn(0, a.size - 1)] }

    fun fill(k: MenuKit, b: LinearLayout) {
        fun set(act: () -> Unit): () -> Unit = { act(); message = ""; last = null; save(); host.changed() }
        if (message.isNotEmpty()) b.addView(k.note(message, MenuColors.WARN))
        else last?.let { if (!on && it != TableQueue.Why.USER) b.addView(k.note(whyText(it) + endLine, MenuColors.WARN)) }
        // تغيير الإعدادات أثناء العمل يسري من التشغيل التالي
        if (on) b.addView(k.note(t("يعمل الآن. أي تعديل يسري بعد إيقافه وتشغيله", "Running now. Changes apply after you stop and start it"), MenuColors.INFO))

        b.addView(k.choice(Triple(t("1 ضد 1", "1 on 1"), !nine, set { nine = false }), Triple(t("9 كرات", "9 ball"), nine, set { nine = true })))
        fun m(v: TableQueue.Mode, ar: String, en: String) = Triple(t(ar, en), mode == v, set { mode = v })
        b.addView(k.choice(m(TableQueue.Mode.FIXED, "طاولة واحدة", "One table"), m(TableQueue.Mode.LIST, "قائمة", "List"), m(TableQueue.Mode.HIGHEST, "الأعلى المتاح", "Highest"), m(TableQueue.Mode.RANDOM, "عشوائي", "Random")))
        val pick = mode == TableQueue.Mode.FIXED || mode == TableQueue.Mode.LIST
        if (mode == TableQueue.Mode.LIST) {
            fun o(v: TableQueue.Order, ar: String, en: String) = Triple(t(ar, en), order == v, set { order = v })
            b.addView(k.choice(o(TableQueue.Order.FIRST, "بالأولوية", "By priority"), o(TableQueue.Order.ROTATE, "بالتناوب", "Rotate"), o(TableQueue.Order.SHUFFLE, "عشوائي", "Random")))
        }
        if (nine) {
            b.addView(k.note(t("الطاولة", "Table")))
            k.grid(b, 4, TableList.NINE.indices.map { i -> Triple(nineName(i), nineTable == i, set { nineTable = i }) })
        }
        if (pick) {
            b.addView(k.note(when {
                nine -> t("رسوم الدخول", "Entry fee")
                else -> t("الطاولة بجائزتها المكتوبة على لوحتها", "The table, by the prize written on it")
            } + (if (mode == TableQueue.Mode.LIST) t(" (الرقم = الترتيب)", " (number = order)") else "")))
            // بترتيب اللعبة: موناكو أولاً وماوي أخيراً
            val all = if (nine) TableList.BETS.toList() else listOf(TableList.ALL_IN) + TableList.ALL.map { it.fee }
            val l = chosen
            k.grid(b, if (nine) 3 else 4, all.map { f ->
                val i = l.indexOf(f); val lit = if (mode == TableQueue.Mode.FIXED) i == 0 else i >= 0
                val table = TableList.of(f)
                val name = when {
                    nine || table == null && f != TableList.ALL_IN -> TableList.short(f)
                    table == null -> t("موناكو\nكل الرصيد", "Monaco\nall in")
                    else -> table.name(isAr) + (if (table.kind == TableList.Kind.MEMBER) " ★" else "") + "\n" + TableList.short(table.prize)
                }
                Triple((if (lit && mode == TableQueue.Mode.LIST) "(${i + 1}) " else "") + name, lit, set { if (mode == TableQueue.Mode.FIXED) { l.clear(); l.add(f) } else if (i >= 0) l.remove(f) else l.add(f) })
            })
            if (!nine) b.addView(k.note(t("★ تحتاج عضوية في حسابك داخل اللعبة", "★ needs a membership on your game account")))
            hintFor()?.let { b.addView(k.note(it, MenuColors.WARN)) }
        } else if (!nine) b.addView(k.toggle(t("طاولات العضوية ★", "Member tables ★"), member, act = set { member = !member }))

        b.addView(k.section(t("الرصيد", "Balance")))
        b.addView(k.stepper(t("أقصى دخول من الرصيد", "Max entry of balance"), "$percent%", set { percent = next(PERCENTS, percent, -1) }, set { percent = next(PERCENTS, percent, 1) }))
        b.addView(k.stepper(t("لا ينزل الرصيد عن", "Never go below"), if (reserve == 0L) t("بلا", "none") else TableList.short(reserve), set { reserve = next(AMOUNTS, reserve, -1) }, set { reserve = next(AMOUNTS, reserve, 1) }))
        b.addView(k.stepper(t("يتوقف عند رصيد", "Stop at balance"), if (target == 0L) t("بلا", "none") else TableList.short(target), set { target = next(AMOUNTS, target, -1) }, set { target = next(AMOUNTS, target, 1) }))
        b.addView(k.stepper(t("عدد المباريات", "Matches"), if (maxMatches == 0) t("بلا حد", "no limit") else "$maxMatches", set { maxMatches = next(MATCHES, maxMatches, -1) }, set { maxMatches = next(MATCHES, maxMatches, 1) }))

        b.addView(k.section(t("التوقيت", "Timing")))
        b.addView(k.choice(Triple(t("تأخير ثابت", "Fixed delay"), !delayRandom, set { delayRandom = false }), Triple(t("تأخير عشوائي", "Random delay"), delayRandom, set { delayRandom = true; if (delayMax <= delayMin) delayMax = delayMin + 5 })))
        fun s(v: Int) = t("$v ث", "$v s")
        b.addView(k.stepper(if (delayRandom) t("من", "From") else t("قبل الدخول", "Before entry"), s(delayMin), set { delayMin = (delayMin - 1).coerceAtLeast(0) }, set { delayMin = (delayMin + 1).coerceAtMost(60); if (delayMax < delayMin) delayMax = delayMin }))
        if (delayRandom) b.addView(k.stepper(t("إلى", "To"), s(delayMax), set { delayMax = (delayMax - 1).coerceAtLeast(delayMin) }, set { delayMax = (delayMax + 1).coerceAtMost(60) }))
        b.addView(k.stepper(t("بعد انتهاء المباراة", "After a match"), s(resultSec), set { resultSec = (resultSec - 1).coerceAtLeast(0) }, set { resultSec = (resultSec + 1).coerceAtMost(30) }))

        b.addView(k.button(t("نسيان الأزرار التي تعلّمها", "Forget learned buttons")) { forget() })
        b.addView(k.note(t("يستخدم إذن «تسديد تلقائي» نفسه لضغط أزرار القوائم فقط. لا يلمس الشاشة أثناء البحث عن خصم ولا أثناء المباراة.",
            "It uses the same \"Auto shot\" permission, only to press menu buttons. It never touches the screen while searching or during a match.")))
    }

    /** الرصيد الذي تحتاجه الطاولة المختارة بهذه النسبة، كي لا يتوقف ولا يعرف السبب */
    private fun hintFor(): String? {
        val f = chosen.firstOrNull() ?: return if (nine) t("اختر الرهان", "Choose a bet") else t("اختر الطاولة", "Choose a table")
        if (TableList.ALL_IN in chosen && !nine && percent < 100 && (mode == TableQueue.Mode.LIST || f == TableList.ALL_IN))
            return t("موناكو تدخل بكل الرصيد: لا يدخلها إلا وأقصى دخول 100%", "Monaco is all in: it is entered only when the max entry is 100%")
        if (mode != TableQueue.Mode.FIXED || f == TableList.ALL_IN) return null
        val need = maxOf((f * 100 + percent - 1) / percent, f + reserve)
        return t("رسوم الدخول ${TableList.short(f)}، ويدخلها ورصيدك ${TableList.short(need)} أو أكثر", "Entry fee ${TableList.short(f)}; entered when your balance is ${TableList.short(need)} or more")
    }
}

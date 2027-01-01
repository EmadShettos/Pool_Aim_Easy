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
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * «دخول تلقائي» على الهاتف: نافذة الإعدادات، وشريط الحالة الصغير، وتعلّم الأزرار بلمسة، وتنفيذ أوامر TableQueue
 * بالإذن نفسه الذي يستخدمه «تسديد تلقائي». لا تُرسل لمسة واحدة أثناء البحث عن خصم أو أثناء المباراة.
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
        /** شاشة ساكنة لا ترسل صوراً: إعادة رسم نافذة من نوافذنا تطلب صورة جديدة */
        fun redraw()
        fun changed()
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
    }

    private val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val isAr get() = Lang.isAr(ctx)
    private fun t(ar: String, en: String) = if (isAr) ar else en

    // ---------- الإعدادات ----------

    private var mode = TableQueue.Mode.values()[sp.getInt(P + "mode", 0).coerceIn(0, 3)]
    private var order = TableQueue.Order.values()[sp.getInt(P + "order", 0).coerceIn(0, 2)]
    private val fees: ArrayList<Long> = ArrayList((sp.getString(P + "fees", "") ?: "").split(',').mapNotNull { it.toLongOrNull() })
    private var percent = sp.getInt(P + "percent", 25)
    private var reserve = sp.getLong(P + "reserve", 0L)
    private var target = sp.getLong(P + "target", 0L)
    private var maxMatches = sp.getInt(P + "matches", 50)
    private var delayRandom = sp.getBoolean(P + "random", true)
    private var delayMin = sp.getInt(P + "min", 3)
    private var delayMax = sp.getInt(P + "max", 8)
    private var resultSec = sp.getInt(P + "result", 3)
    @Volatile private var nine = sp.getBoolean(P + "nine", false)
    private var member = sp.getBoolean(P + "member", false)
    private var other = sp.getBoolean(P + "other", false)

    private fun save() {
        sp.edit().putInt(P + "mode", mode.ordinal).putInt(P + "order", order.ordinal).putString(P + "fees", fees.joinToString(","))
            .putInt(P + "percent", percent).putLong(P + "reserve", reserve).putLong(P + "target", target).putInt(P + "matches", maxMatches)
            .putBoolean(P + "random", delayRandom).putInt(P + "min", delayMin).putInt(P + "max", delayMax).putInt(P + "result", resultSec)
            .putBoolean(P + "nine", nine).putBoolean(P + "member", member).putBoolean(P + "other", other).apply()
    }

    private fun config() = TableQueue.Config(
        mode, if (mode == TableQueue.Mode.FIXED) fees.take(1) else fees.toList(), order, percent, reserve, target, maxMatches,
        delayMin, if (delayRandom) delayMax else delayMin, resultSec, member, other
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
    private val keys = ScreenMemory()
    private var keysLoaded = false
    private var entryDx = sp.getFloat(P + "dx", 0f).toDouble()
    private var entryDy = sp.getFloat(P + "dy", 0f).toDouble()
    private var eyesAt = 0L
    private var seen: TableQueue.Seen? = null
    private var width = 0.0
    private var teachAt = 0L
    private var teachX = 0.0
    private var teachY = 0.0
    private var askEntry = false
    private var acting = false
    private var actingAt = 0L
    private var shown = ""

    /** نافذة أو قائمة من شيتو مفتوحة فوق اللعبة، أو المستخدم يعلّمه زراً: لا خطوات */
    @Volatile private var paused = false
    @Volatile var menuOpen = false

    fun start() {
        if (closed || on) return
        val c = config()
        if ((c.mode == TableQueue.Mode.FIXED || c.mode == TableQueue.Mode.LIST) && c.fees.isEmpty()) { note(t("اختر طاولة أولاً", "choose a table first")); return }
        if (!host.handsReady()) return
        on = true; last = null; endLine = ""
        closeSettings()
        addPill()
        vision.post {
            if (!keysLoaded) { keysLoaded = true; keys.load(sp.getString(P + "keys", "") ?: "") }
            queue = TableQueue(c); seen = null; eyesAt = 0L; askEntry = false; acting = false; shown = ""
            vision.removeCallbacks(tick); vision.postDelayed(tick, 300L)
        }
        host.changed()
    }

    fun stop() { finish(TableQueue.Why.USER, "") }

    private fun finish(why: TableQueue.Why, line: String) {
        if (!on) return
        on = false; last = why; endLine = line
        endTeach()
        vision.post { queue?.stop(why); queue = null; seen = null; teachAt = 0L; NumberVision.release() }
        if (why == TableQueue.Why.USER) removePill() else setPill(whyText(why) + line, false)
        host.changed()
        fillSettings()
    }

    fun close() {
        closed = true; on = false
        vision.post { queue = null; NumberVision.release() }
        endTeach(); removePill(); closeSettings()
    }

    /** سطر الحالة على زر القائمة */
    fun status(): String = if (on) t("يعمل", "running") else ""

    private fun whyText(w: TableQueue.Why): String = when (w) {
        TableQueue.Why.USER -> t("توقف", "stopped")
        TableQueue.Why.TARGET -> t("توقف: وصلت إلى هدف الربح", "stopped: target reached")
        TableQueue.Why.RESERVE -> t("توقف: الرصيد عند الحد الأدنى", "stopped: balance at the minimum")
        TableQueue.Why.NO_TABLE -> t("توقف: لا طاولة تناسب الرصيد والإعدادات", "stopped: no table fits the balance and settings")
        TableQueue.Why.MAX_MATCHES -> t("توقف: اكتمل عدد المباريات", "stopped: match count reached")
    }

    // ---------- خيط الرؤية ----------

    /** كل صورة جديدة. table: طاولة اللعب ظاهرة. cues: قائمة العصيان مفتوحة، وهي أثناء المباراة جزء منها */
    fun onFrame(f: RgbFrame, table: Boolean, cues: Boolean, now: Long) {
        val q = queue ?: return
        width = f.w.toDouble()
        if (table || (cues && q.phase == TableQueue.Phase.MATCH)) {
            seen = TableQueue.Seen(true)
            teachAt = 0L; askEntry = false; eyesAt = now
            run(q.step(seen!!, now, width), q)
            return
        }
        if (teachAt > 0L) { if (now >= teachAt) { teachAt = 0L; learn(f) }; return }
        if (paused || menuOpen || acting) { seen = null; return }
        // اللعبة أفقية: شاشة رأسية = خرج منها، ننتظر عودته
        if (f.w < f.h * 1.3) { seen = null; return }
        if (!host.handsLive()) { seen = null; say(t("إذن «تسديد تلقائي» متوقف", "the \"Auto shot\" permission is off"), false); eyesAt = now; return }
        if (now - eyesAt < (if (q.phase == TableQueue.Phase.ENTERED) EYES_SEARCH_MS else EYES_MS)) return
        val s = QueueEyes.see(f, keys, q.phase, nine, entryDx, entryDy)
        val t = SystemClock.uptimeMillis()
        eyesAt = t; seen = s
        run(q.step(s, t, width), q)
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
            is TableQueue.Do.Ask -> if (d.entry) askEntry = true
            is TableQueue.Do.Stop -> {
                val line = profit(q); queue = null
                main.post { finish(d.why, line) }
                return
            }
        }
        show(q)
    }

    private fun profit(q: TableQueue): String {
        if (q.firstCoins < 0) return ""
        val p = q.lastCoins - q.firstCoins
        return t(" · ${q.matches} مباراة · ", " · ${q.matches} matches · ") + (if (p < 0) "−" else "+") + TableList.short(abs(p))
    }

    /** الشريط يُخفى أثناء البحث والمباراة */
    private fun show(q: TableQueue) {
        val n = q.note
        if (n == TableQueue.Note.SEARCH || n == TableQueue.Note.MATCH) { say("", false); return }
        if (n == TableQueue.Note.UNKNOWN) { say(t("شاشة لا أعرف زرها. اضغط هنا ثم المس الزر", "I don't know this screen. Tap here, then tap the button"), true); return }
        if (askEntry) { say(t("الدخول لم يفتح. اضغط هنا ثم المس زر الدخول في بطاقة الطاولة", "Entry did not open. Tap here, then tap the entry button on the table card"), true); return }
        say(when (n) {
            TableQueue.Note.WAITING -> name(q.goal) + (if (q.leftMs <= 0L) t(" · يدخل الآن", " · entering now") else t(" · يدخل بعد ${(q.leftMs + 999) / 1000} ث", " · enters in ${(q.leftMs + 999) / 1000} s"))
            TableQueue.Note.RESULT -> t("انتهت المباراة", "match ended")
            TableQueue.Note.NO_COINS -> t("لا أرى الرصيد", "I can't see the balance")
            TableQueue.Note.TWO_WINS -> t("ماوي مباراتان: أكمل أنت حتى قائمة الطاولات", "Maui is two matches: continue yourself until the tables list")
            TableQueue.Note.RETRY -> t("الدخول لم يفتح، أعيد المحاولة بعد قليل", "entry did not open, retrying soon")
            else -> t("يبحث عن الطاولة", "looking for the table")
        } + (if (cfgMax > 0) " · ${q.matches}/$cfgMax" else ""), false)
    }

    private fun say(s: String, ask: Boolean) {
        if (s == shown) return
        shown = s
        main.post { if (on) setPill(s, ask) }
    }
    private val cfgMax get() = maxMatches

    private fun name(fee: Long): String { val t = TableList.of(fee); return (if (t != null) t.name(isAr) + " " else "") + TableList.short(fee) }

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

    /** آخر فحص قبل اللمس نفسه: لم تبدأ مباراة ولم يوقفه المستخدم */
    private fun allowedNow(): Boolean { val q = queue ?: return false; return q.phase != TableQueue.Phase.MATCH && seen?.match != true && !paused && !menuOpen }

    private fun after(under: Boolean) {
        acting = false; seen = null; eyesAt = SystemClock.uptimeMillis()
        if (under) main.postDelayed({ host.hide(false); if (on) pill?.visibility = if (pillText?.text.isNullOrEmpty()) View.GONE else View.VISIBLE }, 250L)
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
            text = t("المس الآن الزر الذي يكمل الدورة\n(اللعب 1 ضد 1، متابعة، إغلاق ✕، أو زر الدخول)\nلا تلمس أزرار الشراء", "Now tap the button that continues the cycle\n(Play 1 on 1, Continue, close ✕, or the entry button)\nDo not tap purchase buttons")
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
        val nums = NumberVision.read(f)
        val coins = QueueEyes.coins(f, nums)
        val cards = if (coins != null) QueueEyes.cards(f, nums, coins) else emptyList()
        val near = cards.filter { abs(it.x - teachX) < f.w * 0.12 && abs(it.y - teachY) < f.h * 0.40 && teachY > f.h * 0.30 }.minByOrNull { abs(it.x - teachX) }
        val msg = if (near != null) {
            // زر الدخول في بطاقة طاولة: نحفظ مكانه من رقم الرسوم
            entryDx = (teachX - near.x) / f.h; entryDy = (teachY - near.y) / f.h
            sp.edit().putFloat(P + "dx", entryDx.toFloat()).putFloat(P + "dy", entryDy.toFloat()).apply()
            t("تعلّمت زر الدخول", "learned the entry button")
        } else if (QueueEyes.priced(nums, f, teachX, teachY)) t("هذا زر عليه مبلغ، لا أضغطه", "that button has an amount on it, I won't press it")
        else if (keys.learn(f, teachX, teachY, nine)) {
            sp.edit().putString(P + "keys", keys.save()).apply()
            t("تعلّمت الزر", "learned the button")
        } else t("المكان فارغ، المس الزر نفسه", "that spot is empty, tap the button itself")
        askEntry = false; seen = null; eyesAt = SystemClock.uptimeMillis() + 900L
        q.taught(SystemClock.uptimeMillis())
        say(msg, false)
    }

    /** نسيان الأزرار (تغيّر شكل اللعبة أو تعلّم زراً خطأ) */
    private fun forget() {
        vision.post { keys.keys.clear(); keysLoaded = true; entryDx = 0.0; entryDy = 0.0; sp.edit().remove(P + "keys").remove(P + "dx").remove(P + "dy").apply() }
        note(t("مُسحت الأزرار", "buttons cleared"))
    }

    // ---------- شريط الحالة ----------

    private var pill: LinearLayout? = null
    private var pillText: TextView? = null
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
        val text = TextView(ctx).apply { setTextColor(Color.WHITE); textSize = 12f; gravity = Gravity.CENTER; maxLines = 2; maxWidth = dp(230f); setPadding(dp(10f), dp(5f), dp(6f), dp(5f)) }
        val x = TextView(ctx).apply {
            this.text = "⏹"; setTextColor(0xFFFCA5A5.toInt()); textSize = 15f; gravity = Gravity.CENTER; setPadding(dp(8f), dp(5f), dp(10f), dp(5f))
            contentDescription = t("إيقاف الدخول التلقائي", "Stop auto entry")
            setOnClickListener { if (on) stop() else removePill() }
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply { cornerRadius = dp(14f).toFloat(); setColor(0xE6111827.toInt()) }
            addView(text); addView(x)
        }
        text.setOnClickListener { if (pillAsk) teach() else if (on) openSettings() else { removePill(); openSettings() } }
        val lp = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, "ChetoQueue").apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(4f) }
        runCatching { wm.addView(root, lp) }.onSuccess { pill = root; pillText = text }
    }

    private fun setPill(s: String, ask: Boolean) {
        if (s.isNotEmpty() && pill == null) addPill()
        pillAsk = ask
        pillText?.text = s
        (pill?.background as? GradientDrawable)?.setColor(if (ask) 0xF07C3AED.toInt() else 0xE6111827.toInt())
        pill?.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun removePill() { pill?.let { v -> runCatching { wm.removeView(v) } }; pill = null; pillText = null }

    private fun pillCovers(x: Float, y: Float): Boolean {
        val v = pill ?: return false
        if (v.visibility != View.VISIBLE) return false
        val a = IntArray(2); v.getLocationOnScreen(a)
        val m = dp(6f)
        return x >= a[0] - m && x <= a[0] + v.width + m && y >= a[1] - m && y <= a[1] + v.height + m
    }

    // ---------- نافذة الإعدادات ----------

    private var win: LinearLayout? = null
    private var body: LinearLayout? = null
    private var message = ""

    private fun note(s: String) { message = s; if (win == null) openSettings() else fillSettings() }

    private fun chip(s: String, lit: Boolean, weight: Float = 1f, act: () -> Unit): TextView = TextView(ctx).apply {
        text = s; setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.CENTER; maxLines = 2
        setPadding(dp(6f), dp(7f), dp(6f), dp(7f))
        background = GradientDrawable().apply { cornerRadius = dp(8f).toFloat(); setColor(if (lit) 0xFF7C3AED.toInt() else 0xFF374151.toInt()) }
        alpha = if (lit) 1f else 0.8f
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply { marginStart = dp(3f); marginEnd = dp(3f) }
        setOnClickListener { act(); message = ""; save(); fillSettings() }
    }

    private fun line(vararg v: View): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(3f), 0, dp(3f))
        for (x in v) addView(x)
    }

    private fun label(s: String, color: Int = 0xFFD1D5DB.toInt(), weight: Float = 0f): TextView = TextView(ctx).apply {
        text = s; setTextColor(color); textSize = 13f; gravity = if (weight > 0f) Gravity.CENTER else Gravity.START
        setPadding(dp(4f), dp(4f), dp(4f), dp(2f))
        if (weight > 0f) layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
    }

    /** سطر: الاسم، −، القيمة، + */
    private fun stepper(name: String, value: String, minus: () -> Unit, plus: () -> Unit): LinearLayout =
        line(label(name, weight = 2.2f), chip("−", false, 0.7f, minus), label(value, Color.WHITE, 1.4f), chip("+", false, 0.7f, plus))

    private fun next(a: IntArray, v: Int, d: Int): Int { val i = a.indices.minByOrNull { abs(a[it] - v) } ?: 0; return a[(i + d).coerceIn(0, a.size - 1)] }
    private fun next(a: LongArray, v: Long, d: Int): Long { val i = a.indices.minByOrNull { abs(a[it] - v) } ?: 0; return a[(i + d).coerceIn(0, a.size - 1)] }

    fun toggleSettings() { if (win != null) closeSettings() else openSettings() }

    private fun openSettings() {
        if (closed || win != null) return
        val b = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val real = host.size()
        val w = min(dp(430f), (real.x * 0.92).toInt()); val h = min(dp(520f), (real.y * 0.92).toInt())
        val scroll = ScrollView(ctx).apply { addView(b); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            background = GradientDrawable().apply { cornerRadius = dp(14f).toFloat(); setColor(0xF5111827.toInt()) }
            addView(scroll)
        }
        val lp = params(w, h, "ChetoQueueSettings").apply { gravity = Gravity.CENTER }
        runCatching { wm.addView(root, lp) }.onSuccess { win = root; body = b; paused = true; fillSettings() }
    }

    fun closeSettings() {
        val v = win ?: return
        runCatching { wm.removeView(v) }
        win = null; body = null; message = ""
        if (teachView == null) paused = false
    }

    /** تدوير الشاشة: تُغلق النافذة، ويعود الشريط إلى مكانه وحده */
    fun rotated() { closeSettings(); endTeach() }

    private fun fillSettings() {
        val b = body ?: return
        b.removeAllViews()
        b.addView(line(label(t("الدخول التلقائي للطاولات", "Auto table entry"), Color.WHITE, 3f), chip("✕", false, 0.6f) { main.post { closeSettings() } }))
        b.addView(line(if (on) chip(t("⏹ إيقاف", "⏹ Stop"), true) { main.post { stop() } } else chip(t("▶ ابدأ", "▶ Start"), true) { main.post { start() } }))
        if (message.isNotEmpty()) b.addView(label(message, 0xFFFDE68A.toInt()))
        else last?.let { if (!on && it != TableQueue.Why.USER) b.addView(label(whyText(it) + endLine, 0xFFFDE68A.toInt())) }
        // تغيير الإعدادات أثناء العمل يسري من التشغيل التالي
        if (on) b.addView(label(t("التعديلات تسري بعد الإيقاف والتشغيل", "Changes apply after stop and start"), 0xFFFDE68A.toInt()))

        b.addView(label(t("وضع التشغيل", "Mode")))
        fun m(v: TableQueue.Mode, ar: String, en: String) = chip(t(ar, en), mode == v) { mode = v; if (v == TableQueue.Mode.FIXED && fees.size > 1) { val f = fees[0]; fees.clear(); fees.add(f) } }
        b.addView(line(m(TableQueue.Mode.FIXED, "طاولة محددة", "One table"), m(TableQueue.Mode.LIST, "قائمة طاولات", "Table list")))
        b.addView(line(m(TableQueue.Mode.HIGHEST, "أعلى طاولة متاحة", "Highest affordable"), m(TableQueue.Mode.RANDOM, "عشوائي ضمن الحد", "Random in range")))
        if (mode == TableQueue.Mode.LIST) {
            fun o(v: TableQueue.Order, ar: String, en: String) = chip(t(ar, en), order == v) { order = v }
            b.addView(label(t("ترتيب القائمة", "List order")))
            b.addView(line(o(TableQueue.Order.FIRST, "حسب الأولوية", "By priority"), o(TableQueue.Order.ROTATE, "بالتناوب", "Rotate"), o(TableQueue.Order.SHUFFLE, "عشوائي", "Random")))
        }
        b.addView(label(t("القسم", "Section")))
        b.addView(line(chip(t("1 ضد 1", "1 on 1"), !nine) { nine = false }, chip(t("9 كرات", "9 ball"), nine) { nine = true }))
        // «طاولة محددة» و«قائمة» تختار منها بنفسك
        if (mode == TableQueue.Mode.HIGHEST || mode == TableQueue.Mode.RANDOM)
            b.addView(line(chip(t("طاولات العضوية: ", "Member tables: ") + yes(member), member) { member = !member }, chip(t("الفعاليات والرهان المتغير: ", "Events, variable bet: ") + yes(other), other) { other = !other }))

        if (mode == TableQueue.Mode.FIXED || mode == TableQueue.Mode.LIST) {
            b.addView(label(if (mode == TableQueue.Mode.FIXED) t("الطاولة", "Table") else t("الطاولات (الرقم = الأولوية)", "Tables (number = priority)")))
            // بترتيب اللعبة: موناكو أولاً وماوي أخيراً
            val all = listOf(TableList.ALL_IN) + TableList.ALL.map { it.fee }
            for (r in all.chunked(3)) {
                val cells = r.map { f ->
                    val i = fees.indexOf(f)
                    val n = if (f == TableList.ALL_IN) t("موناكو\nكل الرصيد", "Monaco\nall in") else TableList.of(f)!!.let { it.name(isAr) + (if (it.kind == TableList.Kind.MEMBER) " ★" else "") + "\n" + TableList.short(it.fee) + " → " + TableList.short(it.prize) }
                    chip((if (i >= 0 && mode == TableQueue.Mode.LIST) "${i + 1}. " else "") + n, i >= 0) {
                        if (mode == TableQueue.Mode.FIXED) { fees.clear(); fees.add(f) } else if (i >= 0) fees.remove(f) else fees.add(f)
                    } as View
                } + List(3 - r.size) { View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(3f); marginEnd = dp(3f) } } }
                b.addView(line(*cells.toTypedArray()))
            }
        }
        if (mode == TableQueue.Mode.FIXED || mode == TableQueue.Mode.LIST) b.addView(label(t("★ تحتاج عضوية في حسابك داخل اللعبة", "★ needs a membership on your game account"), 0xFF9CA3AF.toInt()))
        if (TableList.ALL_IN in fees && percent < 100 && (mode == TableQueue.Mode.FIXED || mode == TableQueue.Mode.LIST))
            b.addView(label(t("موناكو تدخل بكل الرصيد: لا يدخلها إلا وأقصى دخول 100%", "Monaco is all in: it is entered only when the max entry is 100%"), 0xFFFDE68A.toInt()))
        b.addView(label(t("إدارة الرصيد", "Bankroll")))
        b.addView(stepper(t("أقصى دخول من الرصيد", "Max entry of balance"), "$percent%", { percent = next(PERCENTS, percent, -1) }, { percent = next(PERCENTS, percent, 1) }))
        b.addView(stepper(t("الحد الأدنى للرصيد", "Minimum balance"), if (reserve == 0L) t("بلا", "none") else TableList.short(reserve), { reserve = next(AMOUNTS, reserve, -1) }, { reserve = next(AMOUNTS, reserve, 1) }))
        b.addView(stepper(t("يتوقف عند رصيد", "Stop at balance"), if (target == 0L) t("بلا", "none") else TableList.short(target), { target = next(AMOUNTS, target, -1) }, { target = next(AMOUNTS, target, 1) }))
        b.addView(stepper(t("أقصى عدد مباريات", "Max matches"), if (maxMatches == 0) t("بلا حد", "no limit") else "$maxMatches", { maxMatches = next(MATCHES, maxMatches, -1) }, { maxMatches = next(MATCHES, maxMatches, 1) }))

        b.addView(label(t("التوقيت", "Timing")))
        b.addView(line(chip(t("تأخير ثابت", "Fixed delay"), !delayRandom) { delayRandom = false }, chip(t("تأخير عشوائي", "Random delay"), delayRandom) { delayRandom = true; if (delayMax <= delayMin) delayMax = delayMin + 5 }))
        fun s(v: Int) = t("$v ث", "$v s")
        b.addView(stepper(if (delayRandom) t("من", "From") else t("قبل الدخول", "Before entry"), s(delayMin), { delayMin = (delayMin - 1).coerceAtLeast(0) }, { delayMin = (delayMin + 1).coerceAtMost(60); if (delayMax < delayMin) delayMax = delayMin }))
        if (delayRandom) b.addView(stepper(t("إلى", "To"), s(delayMax), { delayMax = (delayMax - 1).coerceAtLeast(delayMin) }, { delayMax = (delayMax + 1).coerceAtMost(60) }))
        b.addView(stepper(t("بعد انتهاء المباراة", "After a match"), s(resultSec), { resultSec = (resultSec - 1).coerceAtLeast(0) }, { resultSec = (resultSec + 1).coerceAtMost(30) }))

        b.addView(line(chip(t("نسيان الأزرار التي تعلّمها", "Forget learned buttons"), false) { main.post { forget() } }))
        b.addView(label(t("يستخدم إذن «تسديد تلقائي» نفسه لضغط أزرار القوائم فقط. لا يلمس الشاشة أثناء البحث عن خصم ولا أثناء المباراة.",
            "It uses the same \"Auto shot\" permission, only to press menu buttons. It never touches the screen while searching or during a match."), 0xFF9CA3AF.toInt()))
    }

    private fun yes(v: Boolean) = if (v) t("نعم", "on") else t("لا", "off")
}

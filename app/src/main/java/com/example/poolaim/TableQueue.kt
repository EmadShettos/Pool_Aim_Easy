package com.example.poolaim

import com.example.poolaim.QueueEyes.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * عقل «الدخول التلقائي للطاولات»: دورة كاملة من القائمة إلى المباراة إلى شاشة الفائز ثم من جديد.
 *
 * - القسم: «1 ضد 1» (الطاولة تُعرف من الجائزة على لوحتها)، أو «9 كرات» (الرهان يُختار من نافذته ثم يُؤكَّد).
 * - الأوضاع: طاولة محددة، قائمة طاولات (بالترتيب أو بالتناوب أو عشوائياً)، أعلى طاولة متاحة، عشوائي.
 * - إدارة الرصيد: نسبة الدخول القصوى، الحد الأدنى للرصيد، هدف الربح، أقصى عدد مباريات.
 * - التوقيت: تأخير ثابت أو عشوائي قبل كل دخول، ومهلة قابلة للضبط على شاشة الفائز.
 * - أثناء البحث عن خصم وأثناء المباراة: سكون تام، لا لمسة واحدة.
 * - إعلان فوق اللعبة: AdPass ينتظر زر إغلاقه ويضغطه، ثم تكمل الدورة من حيث كانت.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android: يرى ما تصفه له القراءة (Seen) ويعيد أمراً واحداً (Do).
 */
class TableQueue(private val cfg: Config) {

    enum class Mode { FIXED, LIST, HIGHEST, RANDOM }
    enum class Order { FIRST, ROTATE, SHUFFLE }

    /**
     * nine: قسم «9 كرات»، وnineTable طاولته (مكانها من اليسار). fees: رسوم الطاولات أو الرهانات المختارة (FIXED وLIST)،
     * وTableList.ALL_IN = موناكو بكل الرصيد. maxPercent: أقصى رسوم كنسبة من الرصيد. reserve: رصيد نتوقف عنده أو تحته.
     * target: رصيد نتوقف عند بلوغه (0 = بلا هدف). maxMatches: 0 = بلا حد. delayMin وdelayMax: التأخير قبل الدخول بالثواني
     * (متساويان = ثابت). resultSec: مهلة شاشة الفائز. member: طاولات العضوية متاحة للحساب.
     */
    class Config(
        val mode: Mode, fees: List<Long> = emptyList(), val order: Order = Order.FIRST, maxPercent: Int = 25, reserve: Long = 0L, target: Long = 0L,
        maxMatches: Int = 50, delayMin: Int = 3, delayMax: Int = 8, resultSec: Int = 3, val member: Boolean = false, val nine: Boolean = false, nineTable: Int = 0
    ) {
        val fees: List<Long> = fees.filter { if (nine) it in TableList.BETS else TableList.of(it) != null || it == TableList.ALL_IN }.distinct()
        val maxPercent = maxPercent.coerceIn(1, 100)
        val reserve = max(0L, reserve)
        val target = max(0L, target)
        val maxMatches = max(0, maxMatches)
        val delayMin = delayMin.coerceIn(0, 120)
        val delayMax = max(this.delayMin, delayMax.coerceIn(0, 120))
        val resultMs = resultSec.coerceIn(0, 30) * 1000L
        val nineTable = nineTable.coerceIn(0, TableList.NINE.size - 1)
    }

    /** مرحلة الدورة. LOBBY القوائم قبل الدخول، ENTERED من ضغط الطاولة حتى المباراة، MATCH المباراة، RESULT ما بعدها حتى القوائم */
    enum class Phase { LOBBY, ENTERED, MATCH, RESULT }

    /** لوحة ظاهرة: جائزتها ومكان رقمها وارتفاعه (لوحة المنتصف أكبر) */
    class Card(val prize: Long, val x: Double, val y: Double, val size: Double)
    /** خانة في نافذة الرهان. on: المختارة الآن */
    class Bet(val fee: Long, val x: Double, val y: Double, val on: Boolean)
    class Spot(val x: Double, val y: Double)

    /**
     * ما قُرئ من الشاشة. match: شريط مباراة حقيقية ظاهر. spot: زر الشاشة الذي نعرفه (القسم في الرئيسية، زر علّمنا المستخدم إياه،
     * أو الموافقة المعروفة في نافذة). ok: زر أخضر في وسط النافذة. close: زر ×. locked: لوحة المنتصف مقفلة.
     * left وright وtone: جوار لوحة «9 كرات» ولونها. won: كلمة الفائز على شاشة اللاعبين. slot: ألوان مكان صورة الخصم فيها.
     * ad: الشاشة إعلان (AD)
     */
    class Seen(
        val match: Boolean, val view: View = View.NONE, val coins: Long? = null, val cards: List<Card> = emptyList(), val bets: List<Bet> = emptyList(),
        val spot: Spot? = null, val ok: Spot? = null, val close: Spot? = null, val back: Spot? = null,
        val locked: Boolean = false, val left: Boolean = false, val right: Boolean = false, val tone: Int = 0,
        val won: Boolean = false, val slot: IntArray? = null, val ad: AdPass.Look? = null
    )

    enum class Why { USER, TARGET, RESERVE, NO_TABLE, LOCKED, MAX_MATCHES }
    /** ماذا يفعل الآن (للعرض فقط) */
    enum class Note { NONE, LOOKING, WAITING, SEARCH, MATCH, RESULT, NO_COINS, UNKNOWN, APPROVE, RETRY, TWO_WINS, AD, AD_CLOSE, AD_HELP }

    sealed class Do {
        object Nothing : Do()
        class Tap(val x: Double, val y: Double, val fee: Long = 0L) : Do()
        /** سحب القائمة أفقياً: الموجب يأتي بما على اليمين */
        class Drag(val dx: Double) : Do()
        /** شاشة لا نعرف زرها: يلمسه المستخدم مرة فنتعلمه. approve: نافذة ظهرت بعد ضغط الطاولة */
        class Ask(val approve: Boolean) : Do()
        class Stop(val why: Why) : Do()
        /** زر الرجوع في الهاتف: لإعلان لا يظهر زر إغلاقه، أو متجر فتحه الإعلان */
        object Back : Do()
    }

    companion object {
        private const val LOOK_GAP_MS = 250L
        private const val TAP_WAIT_MS = 5_000L
        private const val DRAG_WAIT_MS = 1_000L
        /** شريط المباراة غاب هذه المدة وظهرت شاشة أخرى معروفة = انتهت المباراة */
        private const val GONE_MS = 1_500L
        /** غاب ولا شيء معروف مكانه (نافذة التدوير، قائمة العصيان): ننتظر أطول */
        private const val LOST_MS = 25_000L
        /** غاب وظهر إعلان: المباراة انتهت */
        private const val AD_AFTER_MATCH_MS = 4_000L
        /** شاشة مجهولة هذه المدة: قد تكون إعلاناً يخفي شريط أزرار الهاتف */
        private const val HUNT_MS = 2_500L
        private const val TALL_MS = 6_000L
        private const val ASK_MS = 6_000L
        private const val SEARCH_MS = 120_000L
        /** شاشة اللاعبين بلا كلمة الفائز: بحث عن خصم. لا نضغط رجوع إلا إن سكنت صورة الخصم هذه المدة كلها، فليس بحثاً */
        private const val IDLE_VS_MS = 25_000L
        /** نافذة بعد ضغط الطاولة ولم يعلّمنا المستخدم زرها: نغلقها ونجرب غير هذه الطاولة */
        private const val APPROVE_MS = 30_000L
        private const val NO_COINS_MS = 10_000L
        private const val MAX_DRAGS = 80
        /** محاولات دخول لم تفتح الطاولة قبل تجربة غيرها، ثم مهلة ومحاولة من جديد */
        private const val MAX_FAILS = 3
        private const val RETRY_MS = 30_000L
        private const val MAX_RETRIES = 3
        /** المسافة بين لوحتين متجاورتين نسبة إلى عرض الشاشة */
        private const val PITCH = 0.40
        /** لوحة موناكو رسومها الرصيد كله، ولا جائزة مكتوبة عليها: مكانها قبل لندن */
        private const val MONACO = -1

        /** «10,000» و«1 193 997 400» و«2.5M» و«٢٥٠ ألف» بأرقام عربية، إلى رقم. null إن لم يكن مبلغاً واضحاً */
        fun amount(raw: String): Long? {
            val s = buildString {
                for (ch in raw.trim()) append(when (ch) {
                    in '٠'..'٩' -> '0' + (ch - '٠')
                    in '۰'..'۹' -> '0' + (ch - '۰')
                    '٫' -> '.'
                    '٬', '،', ',', '\u00A0', '\u202F', '\u2009' -> ' '
                    else -> ch.uppercaseChar()
                })
            }.trim()
            if (s.isEmpty() || !s[0].isDigit()) return null
            val k = when (s.last()) { 'K' -> 1_000L; 'M' -> 1_000_000L; 'B' -> 1_000_000_000L; else -> 1L }
            val n = (if (k > 1) s.dropLast(1) else s).trim()
            if (n.any { !it.isDigit() && it != '.' && it != ' ' } || n.count { it == '.' } > 1) return null
            val dot = n.indexOf('.')
            val whole = if (dot < 0) n else n.substring(0, dot)
            val part = if (dot < 0) "" else n.substring(dot + 1)
            if (part.any { !it.isDigit() } || (dot >= 0 && (part.isEmpty() || whole.isEmpty()))) return null
            // المسافات فواصل آلاف فقط: بعد الأولى كل مجموعة ثلاثة أرقام. غير ذلك قراءة ناقصة
            val g = whole.split(' ')
            if (g.any { it.isEmpty() } || g.drop(1).any { it.length != 3 } || (g.size > 1 && g[0].length > 3)) return null
            // كسر بلا حرف: لا توجد كسور عملة
            if (k == 1L && dot >= 0) return null
            val w = g.joinToString("").toLongOrNull() ?: return null
            // اللعبة لا تكتب «2.00M»: نقطة وهمية داخل «200M»
            if (part.length > 9 || part.endsWith('0')) return null
            var f = k; var add = 0L
            for (c in part) { if (f % 10 != 0L) return null; f /= 10; add += (c - '0') * f }
            if (w > (Long.MAX_VALUE - add) / k) return null
            return w * k + add
        }
    }

    /** أعلى رسوم مسموحة بهذا الرصيد: الرصيد × النسبة ÷ 100، ولا ينزل الدخول بالرصيد تحت الحد الأدنى */
    fun limit(coins: Long): Long = min(coins / 100 * cfg.maxPercent + coins % 100 * cfg.maxPercent / 100, coins - cfg.reserve)

    var phase = Phase.LOBBY
        private set
    var note = Note.NONE
        private set
    /** الباقي من التأخير قبل الدخول، ورسوم الطاولة المقصودة (موناكو: ALL_IN) */
    var leftMs = 0L
        private set
    var goal = 0L
        private set
    var matches = 0
        private set
    /** الرصيد عند أول قراءة، وآخر قراءة: الربح الصافي بعد ضريبة الطاولة كما حسبتها اللعبة */
    var firstCoins = -1L
        private set
    var lastCoins = -1L
        private set
    var stopped: Why? = null
        private set

    /** الإعلانات */
    val ads = AdPass()

    /** نبحث عن زر إغلاق إعلان في هذه الشاشة المجهولة؟ في القوائم وبعد المباراة فقط */
    fun hunting(now: Long): Boolean = ads.open || ads.due(now) || ((phase == Phase.LOBBY || phase == Phase.RESULT) && view == View.NONE && viewAt > 0L && now - viewAt >= HUNT_MS)

    /** شاشة رأسية: إعلان أو متجر فتحه، لا تطبيق فتحه المستخدم بنفسه. وإعلان رأسي قد يفتحه زر الرجوع من شاشة الفائز مباشرة */
    fun tallIsOurs(now: Long): Boolean = ads.tallIsOurs(now) || (phase == Phase.RESULT && tapAt > 0L && now - tapAt < TALL_MS)

    private val rnd = java.util.Random()
    private var turn = 0
    /** طاولات مررنا على القائمة كلها ولم نجدها، أو عليها قفل، ومرات فشل الدخول */
    private val missing = HashSet<Long>()
    private val shut = HashSet<Long>()
    private val fails = HashMap<Long, Int>()
    private var noFit = 0

    private var prev: Seen? = null
    private var prevAt = 0L
    private var matchAt = 0L
    private var matchRun = 0
    /** آخر لحظة دارت فيها صور الخصوم */
    private var spinAt = 0L
    private var view = View.NONE
    private var viewAt = 0L
    private var enteredAt = 0L
    private var enteredFee = 0L
    /** الرهان ضُغط تأكيده */
    private var sure = false
    private var tapAt = 0L
    private var tries = 0
    private var tapped: Spot? = null
    /** ضُغط زر بعد انتهاء المباراة: الطاولة التالية مباراة جديدة */
    private var pressed = false
    /** طاولة الدخول الواحد فيها مباراتان (ماوي): بعد الأولى لا نضغط شيئاً، فالخروج بينهما يضيع الرسوم */
    private var duo = false
    private var delayMs = -1L
    private var readyAt = 0L
    private var seenGoalAt = 0L
    private var noCoinsAt = 0L
    private var dragAt = 0L
    private var drags = 0
    private var dir = 1
    private var ends = 0
    private var stuck = 0
    private var blind = false
    private var blinds = 0
    private var beforeDrag: String? = null
    private var retryAt = 0L
    private var retries = 0
    private var homeDrags = 0
    /** مكان لوحة «9 كرات» التي في المنتصف. ‎-1 = غير معروف: نعدّ من أقصى اليسار */
    private var nineAt = -1
    private var nineTone = 0
    private var nineStep = 0

    fun stop(why: Why = Why.USER): Do { if (stopped == null) stopped = why; return Do.Stop(stopped!!) }

    /** المستخدم علّمنا الزر الآن: نبدأ من جديد على هذه الشاشة */
    fun taught(now: Long) { note = Note.LOOKING; view = View.NONE; viewAt = now; tries = 0; tapAt = 0L; prev = null }

    private fun cost(fee: Long, coins: Long) = if (fee == TableList.ALL_IN) min(coins, TableList.ALL_IN_CAP) else fee

    /** الطاولات التي يقبلها الرصيد والإعدادات الآن */
    private fun fits(coins: Long): List<Long> {
        val top = limit(coins)
        val all = when (cfg.mode) {
            Mode.FIXED -> cfg.fees.take(1)
            Mode.LIST -> cfg.fees
            else -> if (cfg.nine) TableList.BETS.toList() else TableList.ALL.filter { it.kind == TableList.Kind.STANDARD || cfg.member }.map { it.fee }
        }
        return all.filter { cost(it, coins) in 1..top }
    }

    private fun open(fee: Long) = fee !in missing && fee !in shut && (fails[fee] ?: 0) < MAX_FAILS

    /** اختيار الطاولة. 0 = لا طاولة */
    private fun pick(coins: Long): Long {
        val l = fits(coins).filter(::open)
        if (l.isEmpty()) return 0L
        return when (cfg.mode) {
            Mode.FIXED -> l[0]
            Mode.LIST -> when (cfg.order) {
                Order.FIRST -> l[0]
                Order.ROTATE -> l[turn % l.size]
                Order.SHUFFLE -> l[rnd.nextInt(l.size)]
            }
            Mode.HIGHEST -> l.max()
            Mode.RANDOM -> l[rnd.nextInt(l.size)]
        }
    }

    private fun near(a: Spot?, b: Spot?) = if (a == null || b == null) a == b else abs(a.x - b.x) <= 6 && abs(a.y - b.y) <= 6

    /** قراءتان متتاليتان تقولان الشيء نفسه، والشاشة ساكنة. الرصيد يُقارن في قوائم الطاولات فقط، فهو يُعدّ متحركاً على شاشة الفائز */
    private fun agree(a: Seen, b: Seen): Boolean {
        if (a.match != b.match || a.view != b.view || (a.coins != b.coins && (b.view == View.TABLES || b.view == View.NINE || b.view == View.LIST)) || a.cards.size != b.cards.size || a.bets.size != b.bets.size) return false
        for (i in a.cards.indices) { val p = a.cards[i]; val q = b.cards[i]; if (p.prize != q.prize || abs(p.x - q.x) > 6 || abs(p.y - q.y) > 6) return false }
        for (i in a.bets.indices) { val p = a.bets[i]; val q = b.bets[i]; if (p.fee != q.fee || p.on != q.on || abs(p.x - q.x) > 6 || abs(p.y - q.y) > 6) return false }
        return a.won == b.won && a.locked == b.locked && a.left == b.left && a.right == b.right && near(a.spot, b.spot) && near(a.close, b.close) && near(a.ok, b.ok)
    }

    /** width: عرض الصورة. يُستدعى مع كل قراءة للشاشة */
    fun step(s: Seen, now: Long, width: Double): Do {
        stopped?.let { return Do.Stop(it) }
        if (s.match) {
            matchAt = now; prev = s; prevAt = now
            // شريط المباراة وحده يكفي للسكون فوراً. ولتُحسب مباراة يلزم ثباته
            if (++matchRun >= 2 && phase != Phase.MATCH) {
                // المباراة نفسها غاب شريطها وعاد: لا تُحسب مرتين. وطاولة دخلها المستخدم بنفسه لا تُحسب
                played(if (phase == Phase.RESULT) pressed else enteredFee != 0L)
                phase = Phase.MATCH; view = View.NONE; tries = 0
            }
            note = Note.MATCH
            ads.game()
            return Do.Nothing
        }
        matchRun = 0
        if (s.view == View.BREAK || s.view == View.AD) return advert(s, now)
        if (s.view == View.NONE) ads.absent(now) else resumed(now)
        val p = prev
        if (s.view == View.VS && spins(p?.slot, s.slot)) { spinAt = now; if (!s.won) note = Note.SEARCH }
        if (p == null || !agree(p, s)) { prev = s; prevAt = now; return Do.Nothing }
        if (now - prevAt < LOOK_GAP_MS) return Do.Nothing
        prevAt = now; prev = s
        if (phase == Phase.MATCH) {
            // شاشة معروفة بعد المباراة، لا مجرد غياب الشريط
            val known = s.view == View.VS || s.view == View.TABLES || s.view == View.NINE || s.view == View.LIST || s.view == View.HOME
            if (now - matchAt < (if (known) GONE_MS else LOST_MS)) return Do.Nothing
            phase = Phase.RESULT; view = View.NONE
        }
        if (s.view != view || viewAt == 0L) { view = s.view; viewAt = now; tries = 0; tapAt = 0L; tapped = null; if (s.view != View.TABLES && s.view != View.NINE && s.view != View.LIST) delayMs = -1L }
        // شاشة الفائز بعد دخولنا، وشريط المباراة لم يُقرأ فيها كلها
        if (enteredFee != 0L && phase != Phase.RESULT && s.view == View.VS && s.won) { played(true); phase = Phase.RESULT }
        if (phase == Phase.ENTERED) entered(s, now)?.let { return it }
        if (phase == Phase.RESULT && (s.view == View.TABLES || s.view == View.NINE || s.view == View.LIST || s.view == View.HOME)) { phase = Phase.LOBBY; duo = false }
        if (duo && phase == Phase.RESULT && !(s.view == View.DIALOG && s.close != null)) { note = Note.TWO_WINS; return Do.Nothing }
        return when (s.view) {
            View.TABLES -> if (cfg.nine) press(s.back, now, 700L) else checked(s, now) ?: tables(s, now, width)
            // لوحة معتمة لا تُقرأ: نكمل البحث من بعدها
            View.LIST -> if (cfg.nine) press(s.back, now, 2_500L) else if (now - viewAt < 1_200L) Do.Nothing else checked(s, now) ?: tables(s, now, width)
            View.NINE -> if (!cfg.nine) press(s.back, now, 700L) else checked(s, now) ?: nine(s, now, width)
            View.BET -> if (cfg.nine && goal > 0L && phase == Phase.LOBBY) bet(s, now) else press(s.close, now, 700L)
            View.VS -> if (s.won) { note = Note.RESULT; if (full()) stop(Why.MAX_MATCHES) else press(s.spot, now, cfg.resultMs) }
                else { note = if (phase == Phase.RESULT && spinAt < matchAt) Note.RESULT else Note.SEARCH; if (now - spinAt < IDLE_VS_MS) Do.Nothing else press(s.spot, now, IDLE_VS_MS) }
            // عروض ومكافآت: تُغلق من ×. وبلا × زر الموافقة المعروف فقط
            View.DIALOG -> press(s.close ?: s.spot, now, 900L)
            View.HOME -> home(s, now, width)
            View.SHEET -> if (cfg.nine) press(s.spot, now, 600L) else ask(now)
            View.KEY -> press(s.spot, now, 600L)
            View.NONE -> ask(now)
            // عولجا في advert
            View.BREAK, View.AD -> Do.Nothing
        }
    }

    /** «فاصل إعلاني» أو إعلان: المراحل والمهل تقف حتى ينتهي */
    private fun advert(s: Seen, now: Long): Do {
        prev = null; note = Note.AD
        if (s.ad == null) ads.onBreak(now)
        if (phase == Phase.MATCH) {
            if (now - matchAt < AD_AFTER_MATCH_MS) { note = Note.MATCH; return Do.Nothing }
            phase = Phase.RESULT
        }
        if (view != s.view) { view = s.view; viewAt = now; tries = 0; tapAt = 0L; tapped = null; delayMs = -1L }
        val l = s.ad ?: return Do.Nothing
        val d = ads.step(l, now)
        note = if (ads.help) Note.AD_HELP else if (ads.ready) Note.AD_CLOSE else Note.AD
        return when (d) { is AdPass.Act.Wait -> Do.Nothing; is AdPass.Act.Back -> Do.Back; is AdPass.Act.Tap -> Do.Tap(d.x, d.y) }
    }

    /** انتهى الإعلان وظهرت شاشة من اللعبة: وقته لا يُحسب من مهلة الدخول */
    private fun resumed(now: Long) { if (ads.open && phase == Phase.ENTERED) enteredAt += (now - ads.startAt).coerceAtLeast(0L); ads.game() }

    private fun spins(a: IntArray?, b: IntArray?) = a != null && b != null && a.size == b.size && a.indices.count { abs(a[it] - b[it]) > 12 } >= 2

    /** لُعبت مباراة. ours: دخلناها نحن فتُحسب */
    private fun played(ours: Boolean) {
        if (ours) { matches++; turn++ }
        if (enteredFee != 0L) duo = TableList.of(enteredFee)?.rule == TableList.Rule.TWO_WINS_BANK_ALL && !cfg.nine
        enteredFee = 0L; sure = false; goal = 0L; pressed = false
        fails.clear(); missing.clear(); retries = 0; retryAt = 0L; nineAt = -1
    }

    /** بعد ضغط الطاولة وقبل المباراة. null = أكمل بالمسار العادي */
    private fun entered(s: Seen, now: Long): Do? {
        val t = now - enteredAt
        when (s.view) {
            // بقينا في القائمة: لم يُفتح الدخول
            View.TABLES, View.NINE, View.LIST -> { if (t < TAP_WAIT_MS) return Do.Nothing; failed() }
            View.BET -> if (sure) { if (t < TAP_WAIT_MS) return Do.Nothing; failed() } else return bet(s, now)
            // نافذة تنبيه بخواص الطاولة: نوافق بالزر الذي نعرفه، وإلا يعلّمنا المستخدم إياه مرة. لا نضغط زراً لا نعرفه، فقد يكون عرض شراء
            View.DIALOG -> {
                if (s.spot != null) return press(s.spot, now, 700L)
                if (now - viewAt < APPROVE_MS) { note = Note.APPROVE; return if (now - viewAt > 900L) Do.Ask(true) else Do.Nothing }
                failed()
            }
            View.HOME -> if (t < TAP_WAIT_MS) return Do.Nothing else phase = Phase.LOBBY
            else -> { if (t < SEARCH_MS) { note = Note.SEARCH; return Do.Nothing }; phase = Phase.LOBBY }
        }
        return null
    }

    private fun failed() { fails[enteredFee] = (fails[enteredFee] ?: 0) + 1; phase = Phase.LOBBY; enteredFee = 0L; sure = false; viewAt = prevAt; tries = 0 }

    private fun full() = cfg.maxMatches > 0 && matches >= cfg.maxMatches

    /** شاشة لا نعرف زرها. اكتمل العدد = لا حاجة للمتابعة، نتوقف هنا */
    private fun ask(now: Long): Do {
        note = if (phase == Phase.RESULT) Note.RESULT else Note.LOOKING
        if (ads.open) { note = Note.AD; viewAt = now; return Do.Nothing }
        if (now - viewAt < ASK_MS) return Do.Nothing
        if (full()) return stop(Why.MAX_MATCHES)
        note = Note.UNKNOWN
        return Do.Ask(false)
    }

    /** شروط التوقف في قائمة الطاولات قبل كل دخول. null = أكمل */
    private fun checked(s: Seen, now: Long): Do? {
        val c = s.coins
        if (full()) return stop(Why.MAX_MATCHES)
        if (c == null) {
            if (noCoinsAt == 0L) noCoinsAt = now
            if (now - noCoinsAt > NO_COINS_MS) note = Note.NO_COINS
            return Do.Nothing
        }
        noCoinsAt = 0L
        if (firstCoins < 0) firstCoins = c
        lastCoins = c
        if (cfg.target > 0 && c >= cfg.target) return stop(Why.TARGET)
        if (c <= cfg.reserve) return stop(Why.RESERVE)
        return null
    }

    /** زر في هذه الشاشة: ضغطة بعد المهلة، ثم ننتظر تغيّر الشاشة */
    private fun press(b: Spot?, now: Long, wait: Long): Do {
        if (b == null) return ask(now)
        if (note != Note.RESULT && note != Note.SEARCH) note = Note.LOOKING
        // الضغطة السابقة فتحت شاشة أخرى من النوع نفسه
        tapped?.let { if (tries > 0 && !near(it, b)) { tries = 0; viewAt = now } }
        if (now - viewAt < wait) return Do.Nothing
        if (tries > 0 && now - tapAt < TAP_WAIT_MS) return Do.Nothing
        // ضُغط ثلاث مرات ولم يتغير شيء: الإنترنت مقطوع، أو ليس هو الزر. نسأل، ونعيد كل نصف دقيقة
        if (tries >= 3 && now - tapAt < RETRY_MS) { note = Note.UNKNOWN; return Do.Ask(false) }
        tries++; tapAt = now; tapped = b; if (phase == Phase.RESULT) pressed = true
        return Do.Tap(b.x, b.y)
    }

    /** الرئيسية: بطاقة القسم. إن لم تظهر فهي أبعد في صف البطاقات */
    private fun home(s: Seen, now: Long, width: Double): Do {
        if (s.spot != null) { homeDrags = 0; return press(s.spot, now, 700L) }
        note = Note.LOOKING
        if (now - max(viewAt, dragAt) < 1_200L) return Do.Nothing
        if (homeDrags >= 8) return ask(now)
        dragAt = now
        // «1 ضد 1» أول البطاقات من اليسار، و«اللعب خاص» بعدها: نجرب اتجاهاً ثم الآخر
        val first = if (cfg.nine) 1 else -1
        return Do.Drag((if (homeDrags++ < 4) first else -first) * width * 0.45)
    }

    private fun sign(s: Seen) = s.cards.joinToString(",") { "${it.prize}@${(it.x / 12).toInt()}" } + "|${s.left}${s.right}"

    private fun drag(s: Seen, dx: Double, now: Long): Do { beforeDrag = sign(s); dragAt = now; drags++; return Do.Drag(dx) }

    /** الطاولة أو الرهان التالي. null = الهدف معروف فأكمل */
    private fun choose(coins: Long, now: Long): Do? {
        if (goal != 0L && cost(goal, coins) <= limit(coins) && open(goal)) return null
        goal = pick(coins); delayMs = -1L; ends = 0; drags = 0; stuck = 0; blinds = 0; blind = false
        if (goal != 0L) { noFit = 0; return null }
        val l = fits(coins)
        // الرصيد نفسه لا يسمح بأي طاولة: نتأكد بأربع قراءات ثم نتوقف
        if (l.isEmpty()) return if (++noFit >= 4) stop(Why.NO_TABLE) else Do.Nothing
        if (l.all { it in shut }) return stop(Why.LOCKED)
        if (retries >= MAX_RETRIES) return stop(Why.NO_TABLE)
        if (retryAt == 0L) retryAt = now + RETRY_MS
        if (now >= retryAt) { retryAt = 0L; retries++; fails.clear(); missing.clear() }
        note = Note.RETRY
        return Do.Nothing
    }

    /** التأخير قبل الدخول. true = حان الوقت */
    private fun ready(now: Long): Boolean {
        if (delayMs < 0) { delayMs = cfg.delayMin * 1000L + (if (cfg.delayMax > cfg.delayMin) rnd.nextInt((cfg.delayMax - cfg.delayMin) * 1000 + 1) else 0); readyAt = now }
        leftMs = max(0L, delayMs - (now - readyAt))
        note = Note.WAITING
        return leftMs <= 0
    }

    private fun enter(x: Double, y: Double, now: Long): Do {
        phase = Phase.ENTERED; enteredAt = now; enteredFee = goal; sure = false; delayMs = -1L; viewAt = now
        return Do.Tap(x, y, goal)
    }

    /** «1 ضد 1»: نبحث عن الجائزة يميناً ويساراً حتى تقف لوحتها في المنتصف */
    private fun tables(s: Seen, now: Long, width: Double): Do {
        val coins = s.coins ?: return Do.Nothing
        note = Note.LOOKING
        if (now - dragAt < DRAG_WAIT_MS) return Do.Nothing
        // لم تتحرك القائمة بعد السحب: وصلنا إلى طرفها. ثلاث سحبات، فسحبة واحدة قد تضيع
        val still = beforeDrag != null && s.cards.isNotEmpty() && beforeDrag == sign(s)
        if (beforeDrag != null) { if (!still) stuck = 0 else if (++stuck >= 3) { stuck = 0; ends = ends or (if (dir > 0) 2 else 1); dir = -dir }; beforeDrag = null }
        choose(coins, now)?.let { return it }

        val mid = s.cards.filter { abs(it.x - width / 2) < width * 0.10 }.maxByOrNull { it.size }
        val want = if (goal == TableList.ALL_IN) MONACO else TableList.place(goal * 2)
        // موناكو بلا جائزة مكتوبة: لا رقم في المنتصف، ولندن على يمينها
        val here = if (want == MONACO) mid == null && s.cards.any { TableList.place(it.prize) == 0 && it.x > width * 0.70 } else mid != null && mid.prize == goal * 2
        if (here) {
            seenGoalAt = now
            if (s.locked) { shut.add(goal); goal = 0L; return Do.Nothing }
            if (!ready(now)) return Do.Nothing
            // آخر فحص على القراءة نفسها التي سنضغط عليها
            if (cost(goal, coins) > limit(coins)) { goal = 0L; return Do.Nothing }
            return enter(width / 2, (mid ?: s.cards[0]).y, now)
        }
        // قراءة واحدة بلا الطاولة لا تعيد التأخير من أوله
        if (seenGoalAt > 0L && now - seenGoalAt < 1_500L) return Do.Nothing
        delayMs = -1L
        if (ends == 3 || drags > MAX_DRAGS) { ends = 0; drags = 0; missing.add(goal); goal = 0L; return Do.Nothing }
        // القائمة مرتبة بالجائزة: نعرف الاتجاه وعدد اللوحات من أي لوحة ظاهرة
        val ref = s.cards.minByOrNull { abs(it.x - width / 2) }
        if (ref == null) {
            // لوحات معتمة متتالية: المقفلة كلها جهة اليمين، فنعود يساراً حتى أول لوحة مقروءة. وإن عدنا إليها فالمطلوبة بينها
            if (!blind) { blind = true; if (++blinds >= 3) { blinds = 0; blind = false; missing.add(goal); goal = 0L; return Do.Nothing } }
            dir = -1
            return drag(s, -2 * width * PITCH, now)
        }
        blind = false
        val at = TableList.place(ref.prize) + (if (ref.x > width * 0.70) -1 else if (ref.x < width * 0.30) 1 else 0)
        val off = want - at
        if (off == 0) return if (abs(ref.x - width / 2) < width * 0.30) drag(s, ref.x - width / 2, now) else drag(s, dir * width * PITCH, now)
        // عند طرف القائمة وما زلنا نريد الاتجاه نفسه: الطاولة ليست في هذا الحساب
        if (stuck == 0 && ends == 0) dir = if (off > 0) 1 else -1
        return drag(s, dir * min(2, abs(off)) * width * PITCH, now)
    }

    private fun far(a: Int, b: Int) = abs((a shr 16) - (b shr 16)) + abs(((a shr 8) and 255) - ((b shr 8) and 255)) + abs((a and 255) - (b and 255)) > 40

    /** «9 كرات»: اللوحات بلا جوائز، فنعدّها من أقصى اليسار. الرهان يُختار في نافذته */
    private fun nine(s: Seen, now: Long, width: Double): Do {
        val coins = s.coins ?: return Do.Nothing
        note = Note.LOOKING
        if (now - dragAt < DRAG_WAIT_MS) return Do.Nothing
        if (nineStep != 0) {
            // تحركت اللوحات؟ لون لوحة المنتصف تغيّر
            if (far(s.tone, nineTone)) { if (nineAt >= 0) nineAt += nineStep; stuck = 0 } else stuck++
            nineStep = 0
        }
        if (!s.left) nineAt = 0
        choose(coins, now)?.let { return it }
        if (nineAt == cfg.nineTable) {
            stuck = 0
            if (s.locked) return stop(Why.LOCKED)
            if (!ready(now)) return Do.Nothing
            return enter(width / 2, width * 0.24, now)
        }
        delayMs = -1L
        // الطاولة المطلوبة أبعد من آخر القائمة
        if (stuck >= 4) return stop(Why.NO_TABLE)
        val d = if (nineAt in 0 until cfg.nineTable) 1 else -1
        nineStep = d; nineTone = s.tone; dragAt = now
        return Do.Drag(d * width * PITCH)
    }

    /** نافذة الرهان: نضغط خانة المبلغ، ونتأكد أنها المختارة، ثم «تأكيد» */
    private fun bet(s: Seen, now: Long): Do {
        note = Note.LOOKING
        if (now - viewAt < 500L) return Do.Nothing
        val b = s.bets.firstOrNull { it.fee == goal }
        if (b == null || lastCoins < 0 || goal > limit(lastCoins)) { missing.add(goal); failed(); return press(s.close, now, 0L) }
        if (!b.on) {
            if (tries > 0 && now - tapAt < 1_500L) return Do.Nothing
            if (tries >= 4) { failed(); return press(s.close, now, 0L) }
            tries++; tapAt = now; tapped = null
            return Do.Tap(b.x, b.y)
        }
        // مختارة واحدة فقط، وهي خانتنا
        if (s.bets.count { it.on } != 1 || s.ok == null) return ask(now)
        if (tapAt > 0L && now - tapAt < 700L) return Do.Nothing
        phase = Phase.ENTERED; enteredAt = now; enteredFee = goal; sure = true
        return Do.Tap(s.ok.x, s.ok.y, goal)
    }
}

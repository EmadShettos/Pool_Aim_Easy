package com.example.poolaim

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * عقل «الدخول التلقائي للطاولات»: دورة كاملة من القائمة إلى المباراة إلى شاشة النتيجة ثم من جديد.
 *
 * - الأوضاع: طاولة محددة، قائمة طاولات (بالترتيب أو بالتناوب أو عشوائياً)، أعلى طاولة متاحة، عشوائي.
 * - إدارة الرصيد: نسبة الدخول القصوى، الحد الأدنى للرصيد، هدف الربح، أقصى عدد مباريات.
 * - التوقيت: تأخير ثابت أو عشوائي قبل كل دخول، ومهلة قابلة للضبط على شاشة النتيجة.
 * - أثناء البحث عن خصم وأثناء المباراة: سكون تام، لا لمسة واحدة.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android: يرى ما تصفه له القراءة (Seen) ويعيد أمراً واحداً (Do).
 */
class TableQueue(private val cfg: Config) {

    enum class Mode { FIXED, LIST, HIGHEST, RANDOM }
    enum class Order { FIRST, ROTATE, SHUFFLE }

    /**
     * fees: رسوم الطاولات المختارة (FIXED وLIST)، وTableList.ALL_IN = موناكو بكل الرصيد. maxPercent: أقصى رسوم كنسبة من الرصيد.
     * reserve: رصيد نتوقف عنده أو تحته. target: رصيد نتوقف عند بلوغه (0 = بلا هدف). maxMatches: 0 = بلا حد.
     * delayMin وdelayMax: التأخير قبل الدخول بالثواني (متساويان = ثابت). resultSec: مهلة شاشة النتيجة.
     * member: طاولات العضوية متاحة للحساب. other: طاولات الفعاليات والرهان المتغير، بالمبلغ المكتوب على زرها.
     */
    class Config(
        val mode: Mode, fees: List<Long> = emptyList(), val order: Order = Order.FIRST, maxPercent: Int = 25, reserve: Long = 0L, target: Long = 0L,
        maxMatches: Int = 50, delayMin: Int = 3, delayMax: Int = 8, resultSec: Int = 3, val member: Boolean = false, val other: Boolean = false
    ) {
        val fees: List<Long> = fees.filter { it > 0 || it == TableList.ALL_IN }.distinct()
        val maxPercent = maxPercent.coerceIn(1, 100)
        val reserve = max(0L, reserve)
        val target = max(0L, target)
        val maxMatches = max(0, maxMatches)
        val delayMin = delayMin.coerceIn(0, 120)
        val delayMax = max(this.delayMin, delayMax.coerceIn(0, 120))
        val resultMs = resultSec.coerceIn(0, 30) * 1000L
    }

    /** مرحلة الدورة. LOBBY القوائم قبل الدخول، ENTERED البحث عن خصم، MATCH المباراة، RESULT ما بعدها حتى قائمة الطاولات */
    enum class Phase { LOBBY, ENTERED, MATCH, RESULT }

    /** طاولة ظاهرة: رسومها وجائزتها (0 = غير مكتوبة) ومكان زر دخولها */
    class Card(val fee: Long, val x: Double, val y: Double, val prize: Long = 0L)
    class Spot(val x: Double, val y: Double)

    /** ما قُرئ من الشاشة: طاولة اللعب ظاهرة؟ الرصيد، الطاولات، وزر نعرفه في هذه الشاشة */
    class Seen(val match: Boolean, val coins: Long? = null, val cards: List<Card> = emptyList(), val button: Spot? = null)

    enum class Why { USER, TARGET, RESERVE, NO_TABLE, MAX_MATCHES }
    /** ماذا يفعل الآن (للعرض فقط) */
    enum class Note { NONE, LOOKING, WAITING, SEARCH, MATCH, RESULT, NO_COINS, UNKNOWN, RETRY, TWO_WINS }

    sealed class Do {
        object Nothing : Do()
        class Tap(val x: Double, val y: Double, val fee: Long = 0L) : Do()
        /** سحب قائمة الطاولات أفقياً: الموجب يأتي بما على اليمين */
        class Drag(val dx: Double) : Do()
        /** شاشة لا نعرف زرها: يلمسه المستخدم مرة فنتعلمه. entry: زر الدخول في بطاقة الطاولة */
        class Ask(val entry: Boolean) : Do()
        class Stop(val why: Why) : Do()
    }

    companion object {
        private const val LOOK_GAP_MS = 250L
        private const val TAP_WAIT_MS = 5_000L
        private const val DRAG_WAIT_MS = 1_100L
        /** طاولة اللعب اختفت هذه المدة = انتهت المباراة (نافذة التدوير وقائمة العصيان أقصر غالباً، ولا نلمس فيها شيئاً) */
        private const val GONE_MS = 3_000L
        private const val ASK_MS = 6_000L
        private const val SEARCH_MS = 120_000L
        /** زر نعرفه ظهر بعد الدخول: قد يكون على شاشة البحث نفسها، فلا يُضغط إلا بعد هذه المدة (انقطع البحث أو الطاولة مقفلة) */
        private const val BACK_MS = 20_000L
        private const val NO_COINS_MS = 10_000L
        private const val MAX_DRAGS = 80
        /** محاولات دخول لم تفتح الطاولة قبل تجربة غيرها، ثم مهلة ومحاولة من جديد */
        private const val MAX_FAILS = 3
        private const val RETRY_MS = 30_000L
        private const val MAX_RETRIES = 3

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
            if (part.length > 9) return null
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
    /** الباقي من التأخير قبل الدخول، ورسوم الطاولة المقصودة */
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

    private val rnd = java.util.Random()
    private var turn = 0
    /** رسوم رأيناها في القائمة وليست في الجدول (فعاليات)، وطاولات مررنا على القائمة كلها ولم نجدها، ومرات فشل الدخول (مقفلة) */
    private val extra = LinkedHashSet<Long>()
    private val missing = HashSet<Long>()
    private val fails = HashMap<Long, Int>()
    private var scanned = false
    private var noFit = 0

    private var prev: Seen? = null
    private var prevAt = 0L
    private var matchAt = 0L
    private var kind = 0
    private var kindAt = 0L
    private var enteredAt = 0L
    private var enteredFee = 0L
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
    private var retryAt = 0L
    private var retries = 0
    private var centering = 0
    private var beforeDrag: String? = null

    fun stop(why: Why = Why.USER): Do { if (stopped == null) stopped = why; return Do.Stop(stopped!!) }

    /** المستخدم علّمنا الزر الآن: نبدأ من جديد على هذه الشاشة */
    fun taught(now: Long) { note = Note.LOOKING; kind = 0; kindAt = now; tries = 0; tapAt = 0L; prev = null; if (phase == Phase.ENTERED) phase = Phase.LOBBY; fails.clear(); missing.clear() }

    private fun allowed(fee: Long): Boolean = when (TableList.of(fee)?.kind) {
        TableList.Kind.STANDARD -> true
        TableList.Kind.MEMBER -> cfg.member
        null -> cfg.other
    }

    /** الطاولات التي يقبلها الرصيد والإعدادات الآن */
    private fun fits(coins: Long): List<Long> {
        val top = limit(coins)
        val all = when (cfg.mode) {
            Mode.FIXED -> cfg.fees.take(1)
            Mode.LIST -> cfg.fees
            else -> TableList.ALL.map { it.fee }.filter(::allowed) + extra.filter(::allowed)
        }
        // موناكو: رسومها كل الرصيد حتى 20 مليوناً
        return all.map { if (it == TableList.ALL_IN) min(coins, TableList.ALL_IN_CAP) else it }.filter { it in 1..top }.distinct()
    }

    private fun open(fee: Long) = fee !in missing && (fails[fee] ?: 0) < MAX_FAILS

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

    /** قراءتان متتاليتان تقولان الشيء نفسه، والقائمة ساكنة */
    private fun agree(a: Seen, b: Seen): Boolean {
        if (a.match != b.match || a.coins != b.coins || a.cards.size != b.cards.size) return false
        for (i in a.cards.indices) {
            val p = a.cards[i]; val q = b.cards[i]
            if (p.fee != q.fee || abs(p.x - q.x) > 6 || abs(p.y - q.y) > 6) return false
        }
        val p = a.button; val q = b.button
        if ((p == null) != (q == null)) return false
        return p == null || q == null || (abs(p.x - q.x) <= 6 && abs(p.y - q.y) <= 6)
    }

    /** width: عرض الصورة. يُستدعى مع كل قراءة للشاشة */
    fun step(s: Seen, now: Long, width: Double): Do {
        stopped?.let { return Do.Stop(it) }
        if (s.match) {
            // ظهور الطاولة وحده يكفي للسكون: لا ننتظر قراءة ثانية
            matchAt = now; prev = s; prevAt = now
            if (phase != Phase.MATCH) {
                // نافذة فوق الطاولة أُغلقت: المباراة نفسها، لا جديدة. وطاولة دخلها المستخدم بنفسه لا تُحسب
                if (if (phase == Phase.RESULT) pressed else enteredFee > 0L) { matches++; turn++ }
                if (enteredFee > 0L) duo = TableList.of(enteredFee)?.rule == TableList.Rule.TWO_WINS_BANK_ALL
                phase = Phase.MATCH; kind = 0; tries = 0; enteredFee = 0L; goal = 0L; fails.clear(); missing.clear(); retries = 0; retryAt = 0L; pressed = false
            }
            note = Note.MATCH
            return Do.Nothing
        }
        if (phase == Phase.MATCH) {
            if (now - matchAt < GONE_MS) return Do.Nothing
            phase = Phase.RESULT; kind = 0; tries = 0
        }
        val p = prev; val same = p != null && agree(p, s)
        if (!same) { prev = s; prevAt = now; return Do.Nothing }
        if (now - prevAt < LOOK_GAP_MS) return Do.Nothing
        prevAt = now; prev = s

        val k = if (s.cards.isNotEmpty()) 1 else if (s.button != null) 2 else 3
        if (k != kind) { kind = k; kindAt = now; if (k != 1 || phase != Phase.ENTERED) { tries = 0; tapAt = 0L }; if (k != 1) delayMs = -1L }

        if (phase == Phase.ENTERED) {
            val t = now - enteredAt
            if (k == 1 && t > TAP_WAIT_MS) {
                // بقينا في قائمة الطاولات: لم يُفتح الدخول
                phase = Phase.LOBBY
                fails[enteredFee] = (fails[enteredFee] ?: 0) + 1
                if (fails.values.sum() == 2) { note = Note.UNKNOWN; return Do.Ask(true) }
            } else if (k == 2 && t > BACK_MS && now - kindAt > TAP_WAIT_MS || t > SEARCH_MS) phase = Phase.LOBBY
            else { note = Note.SEARCH; return Do.Nothing }
        }
        if (k == 1 && phase == Phase.RESULT) { phase = Phase.LOBBY; duo = false }
        if (duo && phase == Phase.RESULT) { note = Note.TWO_WINS; return Do.Nothing }
        return when (k) {
            1 -> checked(s, now) ?: tables(s, now, width)
            2 -> press(s, now)
            else -> {
                note = if (phase == Phase.RESULT) Note.RESULT else Note.LOOKING
                if (now - kindAt > ASK_MS) ask() else Do.Nothing
            }
        }
    }

    /** شاشة لا نعرف زرها. اكتمل العدد = لا حاجة للمتابعة، نتوقف هنا */
    private fun ask(): Do {
        if (full()) return stop(Why.MAX_MATCHES)
        note = Note.UNKNOWN
        return Do.Ask(false)
    }

    private fun full() = cfg.maxMatches > 0 && matches >= cfg.maxMatches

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

    /** زر نعرفه في هذه الشاشة: ضغطة، ثم ننتظر تغيّر الشاشة */
    private fun press(s: Seen, now: Long): Do {
        val b = s.button ?: return Do.Nothing
        note = if (phase == Phase.RESULT) Note.RESULT else Note.LOOKING
        // الضغطة السابقة فتحت شاشة أخرى نعرف زرها أيضاً
        tapped?.let { if (tries > 0 && (abs(it.x - b.x) > 12 || abs(it.y - b.y) > 12)) { tries = 0; kindAt = now; if (phase == Phase.RESULT) phase = Phase.LOBBY } }
        if (now - max(kindAt, if (phase == Phase.RESULT) matchAt else 0L) < (if (phase == Phase.RESULT) cfg.resultMs else 500L)) return Do.Nothing
        if (tries > 0 && now - tapAt < TAP_WAIT_MS) return Do.Nothing
        // ضُغط ثلاث مرات ولم يتغير شيء: قد لا يكون الزر الصحيح، أو الإنترنت مقطوع. نسأل، ونعيد كل نصف دقيقة
        if (tries >= 3 && now - tapAt < RETRY_MS) return ask()
        tries++; tapAt = now; tapped = b; if (phase == Phase.RESULT) pressed = true
        return Do.Tap(b.x, b.y)
    }

    private fun sign(s: Seen) = s.cards.joinToString(",") { "${it.fee}@${(it.x / 12).toInt()}" }

    private fun drag(s: Seen, dx: Double, now: Long): Do { beforeDrag = sign(s); dragAt = now; drags++; return Do.Drag(dx) }

    private fun tables(s: Seen, now: Long, width: Double): Do {
        val coins = s.coins ?: return Do.Nothing
        note = Note.LOOKING
        for (c in s.cards) { missing.remove(c.fee); if (TableList.of(c.fee) == null) extra.add(c.fee) }
        if (now - dragAt < DRAG_WAIT_MS) return Do.Nothing
        // لم تتحرك القائمة بعد السحب: وصلنا إلى طرفها
        val still = beforeDrag != null && beforeDrag == sign(s)
        if (beforeDrag != null) {
            // ثلاث سحبات بلا حركة: سحبة واحدة قد تضيع فلا تُحسب طرفاً
            if (!still) stuck = 0 else if (centering == 0 && ++stuck >= 3) { stuck = 0; ends = ends or (if (dir > 0) 2 else 1); dir = -dir }
            beforeDrag = null
        }

        if (goal == 0L || goal > limit(coins) || !open(goal)) {
            // رسوم الفعاليات لا تُعرف مسبقاً: «أعلى طاولة» و«عشوائي» معها يحتاجان رؤية القائمة كلها مرة
            val look = cfg.other && !scanned && (cfg.mode == Mode.HIGHEST || cfg.mode == Mode.RANDOM)
            goal = if (look) 0L else pick(coins)
            delayMs = -1L; centering = 0
            if (goal == 0L && !look) {
                // الرصيد نفسه لا يسمح بأي طاولة: نتأكد بأربع قراءات ثم نتوقف
                if (fits(coins).isEmpty()) return if (++noFit >= 4) stop(Why.NO_TABLE) else Do.Nothing
                if (retries >= MAX_RETRIES) return stop(Why.NO_TABLE)
                if (retryAt == 0L) retryAt = now + RETRY_MS
                if (now >= retryAt) { retryAt = 0L; retries++; fails.clear(); missing.clear() }
                note = Note.RETRY
                return Do.Nothing
            }
            noFit = 0
            if (goal > 0L) {
                ends = 0; drags = 0; stuck = 0
                // القائمة مرتبة بالرسوم من اليسار إلى اليمين: نبدأ بالاتجاه الذي فيه الطاولة. موناكو أقصى اليسار ورسومها
                // الرصيد نفسه، فلا تدخل في المقارنة
                val l = s.cards.filter { TableList.of(it.fee) != null }.map { it.fee }
                if (TableList.of(goal) == null && goal == min(coins, TableList.ALL_IN_CAP)) dir = -1
                else if (l.isNotEmpty()) { val up = l.last() >= l.first(); if (goal > l.max()) dir = if (up) 1 else -1 else if (goal < l.min()) dir = if (up) -1 else 1 }
            }
        }
        // الرسوم نفسها في بطاقتين: التي جائزتها الضعف هي طاولة الجدول
        val card = s.cards.filter { it.fee == goal }.let { l -> if (l.size > 1) l.firstOrNull { it.prize == goal * 2 } ?: l[0] else l.firstOrNull() }
        if (goal > 0L && card != null) {
            seenGoalAt = now
            // تتمركز الطاولة المختارة في منتصف الشاشة، إلا إن كانت عند طرف القائمة
            val off = card.x - width / 2
            if (abs(off) > width * 0.10 && centering < 3 && !(still && centering > 0)) { centering++; return drag(s, off, now) }
            if (delayMs < 0) { delayMs = cfg.delayMin * 1000L + (if (cfg.delayMax > cfg.delayMin) rnd.nextInt((cfg.delayMax - cfg.delayMin) * 1000 + 1) else 0); readyAt = now }
            leftMs = max(0L, delayMs - (now - readyAt))
            note = Note.WAITING
            if (leftMs > 0) return Do.Nothing
            // آخر فحص على القراءة نفسها التي سنضغط عليها
            if (card.fee > limit(coins)) { goal = 0L; return Do.Nothing }
            phase = Phase.ENTERED; enteredAt = now; enteredFee = card.fee; delayMs = -1L; centering = 0
            return Do.Tap(card.x, card.y, card.fee)
        }
        // قراءة واحدة بلا الطاولة لا تعيد التأخير من أوله
        if (goal > 0L && seenGoalAt > 0L && now - seenGoalAt < 1_500L) return Do.Nothing
        centering = 0
        if (ends == 3 || drags > MAX_DRAGS) {
            // مررنا على القائمة كلها
            ends = 0; drags = 0
            scanned = true
            if (goal > 0L) { missing.add(goal); goal = 0L }
            return Do.Nothing
        }
        return drag(s, dir * width * 0.45, now)
    }
}

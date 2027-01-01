package com.example.poolaim

import kotlin.math.max
import kotlin.math.min

/**
 * عقل «الدخول التلقائي»: يقرر ماذا يُضغط في قوائم اللعبة بين مباراة وأخرى، ومتى يتوقف.
 *
 * قواعد لا استثناء لها:
 * 1. أثناء البحث عن خصم وأثناء المباراة لا لمسة واحدة: المستخدم وحده يلعب.
 * 2. لا ضغط إلا على زر عُرف بوضوح في قراءتين متتاليتين. شاشة غير معروفة = لا لمس، ثم توقف.
 * 3. رسوم الدخول تُقرأ من بطاقة الطاولة نفسها لحظة الضغط، لا من جدول محفوظ، وتُقارن بالرصيد المقروء من الشاشة.
 * 4. قبل كل دخول عدّ تنازلي يستطيع المستخدم إلغاءه. ومباراة لم يلعب فيها = غائب: نتوقف فلا ينتظره خصم ولا يخسر عملاته.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android: يرى ما تصفه له القراءة (Seen) ويعيد أمراً واحداً (Do).
 */
class TableQueue(private val cfg: Config) {

    enum class Mode { FIXED, LIST, HIGHEST, RANDOM }
    enum class Order { FIRST, ROTATE, SHUFFLE }

    /**
     * fees: رسوم الطاولات المختارة (وضعا FIXED وLIST). maxPercent: أقصى رسوم كنسبة من الرصيد.
     * reserve: رصيد لا ننزل تحته. target: رصيد نتوقف عنده (0 = بلا هدف). maxMatches: 0 = بلا حد.
     * waitSec: العد التنازلي قبل الدخول. resultSec: مهلة رؤية النتيجة قبل الرجوع.
     */
    class Config(
        val mode: Mode, fees: List<Long> = emptyList(), val order: Order = Order.FIRST,
        maxPercent: Int = 25, reserve: Long = 0L, target: Long = 0L, maxMatches: Int = 20, waitSec: Int = 5, resultSec: Int = 3
    ) {
        val fees: List<Long> = fees.filter { it > 0 }.distinct()
        val maxPercent = maxPercent.coerceIn(1, 100)
        val reserve = max(0L, reserve)
        val target = max(0L, target)
        val maxMatches = max(0, maxMatches)
        val waitMs = waitSec.coerceIn(MIN_WAIT_SEC, 60) * 1000L
        val resultMs = resultSec.coerceIn(1, 15) * 1000L
    }

    enum class Place { HOME, TABLES, SEARCH, MATCH, RESULT, NOTICE, UNKNOWN }

    /** طاولة ظاهرة: رسومها كما كُتبت عليها، وموضع زر دخولها (بكسلات الشاشة)، وهل هي مفتوحة */
    class Card(val fee: Long, val x: Float, val y: Float, val open: Boolean = true)
    class Spot(val x: Float, val y: Float)

    /** ما قُرئ من الشاشة. button: الزر المعروف في هذه الشاشة (اللعب في الرئيسية، الرجوع في النتيجة، الإغلاق في الإشعار) */
    class Seen(
        val place: Place, val coins: Long? = null, val cards: List<Card> = emptyList(), val button: Spot? = null,
        val firstEnd: Boolean = false, val lastEnd: Boolean = false
    )

    enum class Why { USER, TARGET, RESERVE, NO_TABLE, MAX_MATCHES, AWAY, LOST_COINS, NO_COINS_READ, STUCK, UNKNOWN_SCREEN, LONG_SEARCH, CONNECTION }

    sealed class Do {
        object Nothing : Do()
        class Tap(val x: Float, val y: Float, val fee: Long = 0L) : Do()
        /** تمرير قائمة الطاولات: 1 = نحو آخرها، -1 = نحو أولها */
        class Swipe(val dir: Int) : Do()
        /** عدّ تنازلي ظاهر للمستخدم قبل الدخول */
        class Count(val leftMs: Long, val fee: Long) : Do()
        class Stop(val why: Why) : Do()
    }

    companion object {
        const val MIN_WAIT_SEC = 3
        private const val LOOK_GAP_MS = 250L
        private const val TAP_WAIT_MS = 6_000L
        private const val SWIPE_WAIT_MS = 900L
        private const val UNKNOWN_MS = 25_000L
        private const val NO_COINS_MS = 12_000L
        private const val SEARCH_MS = 90_000L
        private const val MAX_SWIPES = 60
        private const val BLINK_MS = 1_200L
        private const val TABLES_MS = 150_000L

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

    /** أعلى رسوم مسموحة بهذا الرصيد: النسبة، ولا ننزل تحت الاحتياطي */
    fun limit(coins: Long): Long = min(coins / 100 * cfg.maxPercent + coins % 100 * cfg.maxPercent / 100, coins - cfg.reserve)

    var matches = 0
        private set
    /** الرصيد عند أول قراءة، وآخر قراءة */
    var firstCoins = -1L
        private set
    var lastCoins = -1L
        private set
    var stopped: Why? = null
        private set

    private val rnd = java.util.Random()
    private var turn = 0
    private var goal = 0L
    /** الطاولات التي رأيناها في القائمة: الرسوم وهل هي مفتوحة */
    private val known = LinkedHashMap<Long, Boolean>()
    private var scanned = false
    private var sweep = 1
    private var ends = 0
    private var swipes = 0
    private var resweeps = 0
    private var sureNone = false

    private var prev: Seen? = null
    private var prevAt = 0L
    private var place = Place.UNKNOWN
    private var placeAt = 0L
    private var inMatch = false
    private var played = false
    private var hadTurn = false
    /** مباريات متتالية انتهت ولم يأتِ فيها دوره (الخصم أنهى الطاولة أو انسحب) */
    private var noTurns = 0
    private var away = false
    private var countAt = 0L
    private var goalSeenAt = 0L
    private var tapAt = 0L
    private var tapPlace: Place? = null
    private var tries = 0
    private var swipeAt = 0L
    private var noCoinsAt = 0L
    private var paidFee = 0L
    private var floor = -1L
    private var drops = 0
    private var notices = 0

    /** سدد المستخدم ضربة بنفسه في المباراة الحالية */
    fun played() { played = true }

    /** جاء دور المستخدم في المباراة الحالية (تصويبه ظاهر على الطاولة) */
    fun myTurn() { hadTurn = true }

    fun stop(why: Why = Why.USER): Do { if (stopped == null) stopped = why; return Do.Stop(stopped!!) }

    /** اختيار الطاولة من المعروف. 0 = لا طاولة تناسب الرصيد والشروط */
    private fun pick(coins: Long): Long {
        val top = limit(coins)
        val ok = known.filter { it.value && it.key in 1..top }.keys
        return when (cfg.mode) {
            Mode.FIXED -> cfg.fees.firstOrNull()?.takeIf { it in ok } ?: 0L
            Mode.LIST -> {
                val l = cfg.fees.filter { it in ok }
                if (l.isEmpty()) 0L else when (cfg.order) {
                    Order.FIRST -> l[0]
                    Order.ROTATE -> l[turn % l.size]
                    Order.SHUFFLE -> l[rnd.nextInt(l.size)]
                }
            }
            Mode.HIGHEST -> ok.maxOrNull() ?: 0L
            Mode.RANDOM -> if (ok.isEmpty()) 0L else ok.elementAt(rnd.nextInt(ok.size))
        }
    }

    /** قراءتان متتاليتان تقولان الشيء نفسه */
    private fun agree(a: Seen, b: Seen): Boolean {
        if (a.place != b.place || a.coins != b.coins || a.cards.size != b.cards.size) return false
        for (i in a.cards.indices) {
            val p = a.cards[i]; val q = b.cards[i]
            if (p.fee != q.fee || p.open != q.open || kotlin.math.abs(p.x - q.x) > 6f || kotlin.math.abs(p.y - q.y) > 6f) return false
        }
        val p = a.button; val q = b.button
        if ((p == null) != (q == null)) return false
        return p == null || q == null || (kotlin.math.abs(p.x - q.x) <= 6f && kotlin.math.abs(p.y - q.y) <= 6f)
    }

    private fun tap(x: Float, y: Float, now: Long, fee: Long = 0L): Do { tapAt = now; tapPlace = place; tries++; return Do.Tap(x, y, fee) }

    fun step(s: Seen, now: Long): Do {
        stopped?.let { return Do.Stop(it) }
        val p = prev; val same = p != null && agree(p, s)
        if (p == null || !same || now - prevAt >= LOOK_GAP_MS) { prev = s; if (!same) { prevAt = now; return soft(s, now) }; prevAt = now } else return soft(s, now)

        if (s.place != place) {
            val from = place
            place = s.place; placeAt = now; countAt = 0L; tries = 0; tapPlace = null; noCoinsAt = 0L
            enter(from)
        }
        return when (place) {
            Place.MATCH -> Do.Nothing
            Place.SEARCH -> if (now - placeAt > SEARCH_MS) stop(Why.LONG_SEARCH) else Do.Nothing
            Place.UNKNOWN -> if (now - placeAt > UNKNOWN_MS) stop(Why.UNKNOWN_SCREEN) else Do.Nothing
            Place.NOTICE -> press(s, now, 0L)
            Place.RESULT -> if (now - placeAt < cfg.resultMs) Do.Nothing else press(s, now, 0L)
            Place.HOME -> checked(s, now) ?: press(s, now, 400L)
            Place.TABLES -> checked(s, now) ?: tables(s, now)
        }
    }

    /** قراءة لم تتأكد بعد: لا لمس. يبقى حساب المهلات حتى لا نعلق على شاشة ترتجف */
    private fun soft(s: Seen, now: Long): Do {
        if (countAt > 0L) {
            // قراءة واحدة خاطئة لا تعيد العد من أوله؛ اختفاء الطاولة أو إغلاق القائمة يعيده
            if (s.place == Place.TABLES && s.cards.any { it.fee == goal }) goalSeenAt = now
            else if (now - goalSeenAt > BLINK_MS) countAt = 0L
        }
        if (place != Place.MATCH && placeAt > 0L && s.place == Place.UNKNOWN && now - placeAt > UNKNOWN_MS + TAP_WAIT_MS && place == Place.UNKNOWN) return stop(Why.UNKNOWN_SCREEN)
        return Do.Nothing
    }

    private fun enter(from: Place) {
        when (place) {
            Place.MATCH -> if (!inMatch) { inMatch = true; matches++; turn++; notices = 0; drops = 0 }
            Place.RESULT, Place.HOME, Place.TABLES -> {
                if (inMatch) {
                    inMatch = false; floor = -1L
                    // جاء دوره ولم يسدد = غائب. لم يأتِ دوره أصلاً = الخصم أنهى الطاولة: لا ذنب له، إلا إن تكرر ثلاث مرات
                    if (played) noTurns = 0 else if (hadTurn || ++noTurns >= 3) away = true
                }
                // عاد من البحث بلا مباراة: انقطاع أو لا خصم
                else if (from == Place.SEARCH) { drops++; floor = -1L }
                // المباراة التالية تبدأ حسابها من هنا (ضربة أول لحظة قد تسبق تأكيد شاشة المباراة)
                played = false; hadTurn = false
                if (place == Place.TABLES) { ends = 0; swipes = 0; goal = 0L }
                if (place != Place.RESULT && from != Place.NOTICE) notices = 0
            }
            Place.NOTICE -> notices++
            else -> Unit
        }
    }

    /** شروط التوقف قبل أي خطوة نحو مباراة جديدة. null = أكمل */
    private fun checked(s: Seen, now: Long): Do? {
        if (away) return stop(Why.AWAY)
        if (drops >= 3) return stop(Why.CONNECTION)
        val c = s.coins
        if (c == null) {
            if (noCoinsAt == 0L) noCoinsAt = now
            return if (now - noCoinsAt > NO_COINS_MS) stop(Why.NO_COINS_READ) else Do.Nothing
        }
        noCoinsAt = 0L
        if (firstCoins < 0) firstCoins = c
        // الرصيد نقص ونحن في القوائم ولم ندخل مباراة: شيء لا نعرفه صرف عملات
        if (floor >= 0 && c < floor) return stop(Why.LOST_COINS)
        // بعد مباراة أو بحث: أقصى ما يمكن أن ينقص هو رسوم الدخول
        if (floor < 0 && lastCoins >= 0 && c < lastCoins - paidFee) return stop(Why.LOST_COINS)
        if (floor < 0) paidFee = 0L
        floor = c; lastCoins = c
        if (cfg.target > 0 && c >= cfg.target) return stop(Why.TARGET)
        if (c <= cfg.reserve) return stop(Why.RESERVE)
        if (cfg.maxMatches > 0 && matches >= cfg.maxMatches) return stop(Why.MAX_MATCHES)
        return null
    }

    /** زر الشاشة المعروف: ضغطة واحدة، ثم ننتظر تغيّر الشاشة؛ ومحاولة ثانية فقط */
    private fun press(s: Seen, now: Long, settle: Long): Do {
        if (place == Place.NOTICE && notices > 6) return stop(Why.STUCK)
        if (now - placeAt < settle) return Do.Nothing
        val b = s.button
        if (b == null) return if (now - placeAt > UNKNOWN_MS) stop(Why.STUCK) else Do.Nothing
        if (tapPlace == place && now - tapAt < TAP_WAIT_MS) return Do.Nothing
        if (tries >= 2) return stop(Why.STUCK)
        return tap(b.x, b.y, now)
    }

    private fun tables(s: Seen, now: Long): Do {
        val coins = s.coins ?: return Do.Nothing
        // مهما كان السبب: لا نبقى في القائمة بلا دخول
        if (now - placeAt > TABLES_MS) return stop(Why.STUCK)
        for (c in s.cards) if (c.fee > 0) known[c.fee] = c.open
        if (tapPlace == place) {
            if (now - tapAt < TAP_WAIT_MS) return Do.Nothing
            if (tries >= 2) return stop(Why.STUCK)
        }
        if (now - swipeAt < SWIPE_WAIT_MS) return Do.Nothing

        // «أعلى طاولة» و«عشوائي» يحتاجان رؤية القائمة كلها مرة؛ «طاولة محددة» تكفيها رؤيتها
        if (goal == 0L || goal > limit(coins)) {
            val needAll = cfg.mode == Mode.HIGHEST || cfg.mode == Mode.RANDOM || (cfg.mode == Mode.LIST && cfg.order != Order.FIRST)
            goal = if (needAll && !scanned) 0L else pick(coins)
            if (goal == 0L && scanned) {
                // نتأكد بمسح ثانٍ قبل أن نقول لا توجد طاولة مناسبة
                if (sureNone) return stop(Why.NO_TABLE)
                sureNone = true; known.clear(); scanned = false; ends = 0; swipes = 0
                return Do.Nothing
            }
            if (goal > 0L) sureNone = false
        }
        val card = s.cards.filter { it.fee == goal && it.open }.let { if (it.size == 1) it[0] else null }
        if (goal > 0L && card != null) {
            if (countAt == 0L) countAt = now
            goalSeenAt = now
            val left = cfg.waitMs - (now - countAt)
            if (left > 0) return Do.Count(left, goal)
            countAt = 0L
            // آخر فحص على القراءة نفسها التي سنضغط عليها
            if (card.fee > limit(coins) || card.fee > coins) { goal = 0L; return Do.Nothing }
            paidFee = card.fee; floor = -1L; resweeps = 0
            return tap(card.x, card.y, now, card.fee)
        }
        if (countAt > 0L && now - goalSeenAt <= BLINK_MS) return Do.Nothing
        countAt = 0L
        if (s.firstEnd) ends = ends or 1
        if (s.lastEnd) ends = ends or 2
        if (ends == 3) {
            if (!scanned) { scanned = true; ends = 0; swipes = 0; return Do.Nothing }
            // مررنا على القائمة كلها والطاولة المطلوبة ليست فيها: رسومها قُرئت خطأ أو تغيرت. نختار غيرها،
            // وبعد مرات نمسح القائمة من جديد
            known.remove(goal); goal = 0L; ends = 0; swipes = 0
            if (++resweeps > 4) return stop(Why.NO_TABLE)
            if (resweeps == 2) { known.clear(); scanned = false }
            return Do.Nothing
        }
        if (++swipes > MAX_SWIPES) return stop(Why.STUCK)
        if (s.lastEnd) sweep = -1 else if (s.firstEnd) sweep = 1
        swipeAt = now
        return Do.Swipe(sweep)
    }
}

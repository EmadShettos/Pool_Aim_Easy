package com.example.poolaim

/**
 * جدول طاولات 8 Ball Pool: الاسم، رسوم الدخول، الجائزة، والقاعدة. الطاولة تُعرف على الشاشة برسومها (أرقام بكل اللغات).
 * الرسوم قد تغيّرها اللعبة: الرقم المكتوب على الشاشة هو ما يُقارن بالرصيد دائماً.
 */
object TableList {
    enum class Kind { STANDARD, MEMBER }
    enum class Rule(val ar: String, val en: String) {
        PLAIN("قواعد قياسية", "standard rules"),
        CALL_8("تحديد الجيب للسوداء", "call pocket on the 8"),
        CALL_ALL("تحديد الجيب لكل الكرات", "call pocket on all shots"),
        BANK_8("ضربة مرتدة للسوداء", "cushion shot on the 8"),
        CALL_ALL_BANK_8("تحديد الجيب للكل وضربة مرتدة للسوداء", "call pocket on all, cushion on the 8"),
        /** ماوي: الدخول الواحد مباراتان، والفوز بالاثنتين شرط الجائزة */
        TWO_WINS_BANK_ALL("الفوز بمباراتين متتاليتين وضربة مرتدة لكل الكرات", "two wins in a row, cushion shot on all")
    }

    class Table(val ar: String, val en: String, val fee: Long, val rule: Rule, val kind: Kind = Kind.STANDARD) {
        val prize: Long get() = fee * 2
        fun name(isAr: Boolean) = if (isAr) ar else en
    }

    /** موناكو: الدخول بكل الرصيد (حتى 20 مليون). رقم رمزي في الاختيارات لأن رسومها هي الرصيد نفسه */
    const val ALL_IN = -1L
    const val ALL_IN_CAP = 20_000_000L

    /**
     * كلها في نافذة «1 ضد 1» نفسها، من اليسار إلى اليمين بترتيب الرسوم، وطاولات العضوية بينها. موناكو قبل أولها وماوي آخرها.
     * اسم الطاولة في اللعبة مرسوم بزخرفة فلا يُقرأ: رسومها المكتوبة على لوحتها هي ما يعرّفها
     */
    val ALL = listOf(
        Table("لندن", "London", 25, Rule.PLAIN),
        Table("سيدني", "Sydney", 100, Rule.PLAIN),
        Table("موسكو", "Moscow", 500, Rule.PLAIN),
        Table("طوكيو", "Tokyo", 2_500, Rule.PLAIN),
        Table("كانكون", "Cancun", 7_500, Rule.CALL_ALL, Kind.MEMBER),
        Table("لاس فيغاس", "Las Vegas", 10_000, Rule.CALL_8),
        Table("جاكرتا", "Jakarta", 50_000, Rule.CALL_8),
        Table("مونت كارلو", "Monte Carlo", 75_000, Rule.BANK_8, Kind.MEMBER),
        Table("تورونتو", "Toronto", 100_000, Rule.CALL_8),
        Table("القاهرة", "Cairo", 250_000, Rule.CALL_8),
        Table("دبي", "Dubai", 500_000, Rule.CALL_8),
        Table("كان", "Cannes", 750_000, Rule.BANK_8, Kind.MEMBER),
        Table("شنغهاي", "Shanghai", 1_000_000, Rule.CALL_8),
        Table("باريس", "Paris", 2_500_000, Rule.CALL_8),
        Table("روما", "Rome", 4_000_000, Rule.BANK_8),
        Table("بانكوك", "Bangkok", 5_000_000, Rule.CALL_ALL),
        Table("الدوحة", "Doha", 7_500_000, Rule.BANK_8, Kind.MEMBER),
        Table("سيول", "Seoul", 10_000_000, Rule.CALL_ALL),
        Table("مومباي", "Mumbai", 15_000_000, Rule.CALL_ALL),
        Table("برلين", "Berlin", 25_000_000, Rule.BANK_8),
        Table("فينيسيا", "Venice", 75_000_000, Rule.CALL_ALL_BANK_8, Kind.MEMBER),
        Table("أوساكا", "Osaka", 100_000_000, Rule.CALL_ALL_BANK_8),
        Table("ماوي", "Maui", 1_000_000_000, Rule.TWO_WINS_BANK_ALL, Kind.MEMBER)
    )

    private val byFee = ALL.associateBy { it.fee }
    fun of(fee: Long): Table? = byFee[fee]

    /** المبلغ مختصراً كما تكتبه اللعبة: 2.5M، 50K، 25 */
    fun short(v: Long): String {
        fun cut(d: Long, u: String): String {
            val a = v / d; val b = (v % d) * 100 / d
            return if (b == 0L) "$a$u" else if (b % 10 == 0L) "$a.${b / 10}$u" else "$a.${if (b < 10) "0$b" else "$b"}$u"
        }
        return when {
            v >= 1_000_000_000L -> cut(1_000_000_000L, "B")
            v >= 1_000_000L -> cut(1_000_000L, "M")
            v >= 1_000L -> cut(1_000L, "K")
            else -> v.toString()
        }
    }
}

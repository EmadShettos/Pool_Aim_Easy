package com.example.poolaim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * أي شاشة من شاشات اللعبة ظاهرة الآن خارج المباراة، وأين أزرارها. من الأرقام والألوان والأشكال وحدها، فتعمل بكل لغات اللعبة.
 * المقاسات من تسجيلات حقيقية (صورة 1920×864)، وتُحسب نسبةً إلى ارتفاع الشاشة ووسطها.
 * ملف Kotlin خالص بلا أي استيراد من Android.
 */
object QueueEyes {
    /**
     * TABLES طاولات «1 ضد 1»، NINE طاولات «9 كرات»، BET نافذة الرهان، DIALOG أي نافذة أخرى فوق اللعبة، VS شاشة اللاعبين (البحث
     * عن خصم قبل المباراة، والفائز بعدها)، HOME الرئيسية، SHEET درج «اللعب الخاص»، KEY شاشة علّمنا المستخدم زرها،
     * LIST قائمة طاولات تتحرك أو لوحتها غير مقروءة (معتمة بقفلها)، BREAK شاشة «فاصل إعلاني»، AD إعلان فوق اللعبة.
     */
    enum class View { NONE, LIST, TABLES, NINE, BET, DIALOG, VS, HOME, SHEET, KEY, BREAK, AD }

    private fun r(c: Int) = (c shr 16) and 255
    private fun g(c: Int) = (c shr 8) and 255
    private fun b(c: Int) = c and 255

    /** حصة بكسلات المستطيل التي تحقق الشرط */
    private inline fun share(f: RgbFrame, x0: Double, y0: Double, x1: Double, y1: Double, step: Int = 2, ok: (Int) -> Boolean): Double {
        val a = max(0, x0.toInt()); val z = min(f.w, x1.toInt()); val t = max(0, y0.toInt()); val e = min(f.h, y1.toInt())
        var n = 0; var all = 0
        var y = t
        while (y < e) { var x = a; while (x < z) { all++; if (ok(f.px[y * f.w + x])) n++; x += step }; y += step }
        return if (all == 0) 0.0 else n.toDouble() / all
    }

    // ---------- الرصيد ----------

    class Coins(val value: Long, val lobby: Boolean)

    private fun gold(c: Int) = r(c) >= 140 && g(c) in 70..225 && r(c) - b(c) >= 80 && r(c) >= g(c) + 8

    /**
     * الرصيد: في القوائم تحت كومة العملات الذهبية في الشريط العلوي، وفي شاشة اللاعبين بجوار عملة ذهبية. آخر رقم من اليمين.
     * النقود الورقية الخضراء بجواره لا ذهب معها
     */
    fun coins(f: RgbFrame, nums: List<NumberVision.Num>): Coins? {
        for (n in nums.filter { it.value >= 25 && it.cx > f.w * 0.55 && it.cy < f.h * 0.16 && !cut(f, it) }.sortedByDescending { it.cx }) {
            val u = n.h.toDouble()
            if (n.cy > f.h * 0.07 && share(f, n.cx - 2.6 * u, n.cy - 4.4 * u, n.cx + 2.6 * u, n.cy - 1.0 * u) { gold(it) } >= 0.16) return Coins(n.value, true)
            if (gear(f, n) >= 0.10) return Coins(n.value, false)
        }
        return null
    }

    /** نسبة اللون الذهبي في أفضل مربع بارتفاع الأيقونة على يسار الرقم، على السطر نفسه */
    private fun gear(f: RgbFrame, n: NumberVision.Num): Double {
        val side = (n.h * 1.6).coerceAtLeast(10.0)
        var x = n.x0 - side; val end = (n.x0 - f.w * 0.12).coerceAtLeast(0.0)
        var best = 0.0
        while (x >= end) { best = max(best, share(f, x, n.cy - side / 2, x + side, n.cy + side / 2) { gold(it) }); x -= side / 2 }
        return best
    }

    /** رقم عند حافة الشاشة قد يكون نصفه خارجها: «100» من «100,000» */
    private fun cut(f: RgbFrame, n: NumberVision.Num) = n.x0 < n.h * 0.5 || n.x1 > f.w - n.h * 0.5

    // ---------- طاولات «1 ضد 1» ----------

    /**
     * اللوحات الظاهرة من جوائزها. الجائزة على سطر واحد في كل اللوحات، وبجوارها أرقام أخرى (نقاط الدوري «+158»، الجواهر «80») أصغر
     * منها أو ليست جائزة أي طاولة
     */
    fun cards(f: RgbFrame, nums: List<NumberVision.Num>): List<TableQueue.Card> {
        val l = nums.filter { TableList.place(it.value) >= 0 && it.cy > f.h * 0.44 && it.cy < f.h * 0.64 && it.h > f.h * 0.016 && !cut(f, it) }
        val top = l.maxByOrNull { it.h } ?: return emptyList()
        val out = ArrayList<NumberVision.Num>()
        for (a in l.filter { abs(it.cy - top.cy) < f.h * 0.018 }.sortedByDescending { it.h }) if (out.none { abs(it.cx - a.cx) < f.w * 0.17 * (max(it.h, a.h) / (f.h * 0.037)).coerceAtMost(1.0) }) out.add(a)
        out.sortBy { it.cx }
        return out.map { TableQueue.Card(it.value, it.cx, it.cy, it.h.toDouble()) }
    }

    private fun pale(c: Int): Boolean { val lo = min(r(c), min(g(c), b(c))); return lo > 175 && max(r(c), max(g(c), b(c))) - lo < 34 }

    /** اللوحة في منتصف الشاشة مقفلة: قفل كبير فوقها (كؤوس ناقصة)، أو شريط ذهبي أسفلها (عضوية) */
    fun locked(f: RgbFrame, y: Double): Boolean {
        val u = f.h / 864.0; val cx = f.w / 2.0
        if (share(f, cx + 110 * u, y - 81 * u, cx + 230 * u, y - 51 * u) { pale(it) } > 0.35 && share(f, cx + 110 * u, y + 39 * u, cx + 230 * u, y + 62 * u) { pale(it) } > 0.25) return true
        return share(f, cx - 80 * u, y + 124 * u, cx + 100 * u, y + 146 * u) { r(it) > 130 && r(it) - b(it) > 50 } > 0.55 &&
            share(f, cx - 160 * u, y + 54 * u, cx + 220 * u, y + 79 * u) { max(r(it), max(g(it), b(it))) < 75 } > 0.6
    }

    // ---------- طاولات «9 كرات» ----------

    private fun ribbon(c: Int) = r(c) >= 85 && g(c) >= r(c) * 0.72 && g(c) <= r(c) * 1.04 && b(c) < r(c) * 0.42

    /** شريط «9 BALL» الأصفر المائل على ركن لوحة ركنها العلوي الأيسر عند (x, y) وحجمها k: أصفر على الشريط وغير أصفر حوله */
    private fun ribbonAt(f: RgbFrame, x: Double, y: Double, k: Double): Boolean {
        var on = 0; var all = 0; var off = 0; var rest = 0
        for (i in 0..14) {
            // على امتداد حافتي الشريط (لا وسطه حيث الكتابة)
            val t = i / 14.0
            for ((a, d) in listOf(52.0 to 1, 84.0 to 1, 118.0 to 0)) {
                val px = (x + (a * t + 2) * k).toInt(); val py = (y + (a * (1 - t) + 2) * k).toInt()
                if (px !in 0 until f.w || py !in 0 until f.h) continue
                val hit = ribbon(f.px[py * f.w + px])
                if (d == 1) { all++; if (hit) on++ } else { rest++; if (hit) off++ }
            }
        }
        return all >= 20 && on >= all * 0.62 && off <= rest * 0.35
    }

    class Nine(val left: Boolean, val right: Boolean, val tone: Int)

    /** طاولات «9 كرات» واقفة ولوحة منها في المنتصف. left وright: لوحة على يسارها ويمينها. tone: لون لوحتها لنعرف أنها تغيّرت */
    fun nine(f: RgbFrame): Nine? {
        val u = f.h / 864.0; val cx = f.w / 2.0
        fun near(x: Double, y: Double, k: Double): Boolean { for (dy in -2..2) for (dx in -2..2) if (ribbonAt(f, x + dx * 4 * u, y + dy * 4 * u, k)) return true; return false }
        if (!near(cx - 308 * u, 137 * u, u)) return null
        // هامش اللوحة الأيسر: لونها بلا كتابة ولا رسم
        var a = 0; var c = 0; var d = 0; var n = 0
        for (y in (230 * u).toInt()..(330 * u).toInt() step 3) for (x in (cx - 298 * u).toInt()..(cx - 286 * u).toInt() step 2) { val p = f.px[y * f.w + x]; a += r(p); c += g(p); d += b(p); n++ }
        return Nine(near(cx - 953 * u, 259 * u, 0.63 * u), near(cx + 562 * u, 259 * u, 0.63 * u), ((a / n) shl 16) or ((c / n) shl 8) or (d / n))
    }

    // ---------- النوافذ ----------

    /** زر الإغلاق: دائرة حمراء فيها × أبيض، أعلى يمين النافذة */
    fun close(f: RgbFrame): TableQueue.Spot? {
        val q = f.h / 864.0 * 29
        fun red(x: Int, y: Int): Boolean { if (x !in 0 until f.w || y !in 0 until f.h) return false; val c = f.px[y * f.w + x]; return r(c) >= 115 && r(c) - g(c) >= 75 && r(c) - b(c) >= 70 }
        fun white(x: Int, y: Int): Boolean { if (x !in 0 until f.w || y !in 0 until f.h) return false; val c = f.px[y * f.w + x]; return min(r(c), min(g(c), b(c))) > 170 }
        val a = (q * 0.36).toInt(); val d = (q * 0.62).toInt()
        var sx = 0.0; var sy = 0.0; var n = 0
        var y = q.toInt()
        while (y < f.h * 0.5) {
            var x = (f.w * 0.35).toInt()
            while (x < f.w - q) {
                if (white(x, y) && white(x + a, y + a) && white(x - a, y + a) && white(x + a, y - a) && white(x - a, y - a) &&
                    red(x + d, y) && red(x - d, y) && red(x, y + d) && red(x, y - d)) {
                    var c = 0
                    for (k in 0..7) { val t = PI / 8 + k * PI / 4; if (red((x + q * 0.82 * cos(t)).toInt(), (y + q * 0.82 * sin(t)).toInt())) c++ }
                    // الأولى تكفي: النوافذ فوق بعضها لكل منها زر، والأعلى هو الأمامي غالباً
                    if (c >= 6 && (n == 0 || (abs(sx / n - x) < q && abs(sy / n - y) < q))) { sx += x; sy += y; n++ }
                }
                x += 2
            }
            y += 2
        }
        return if (n == 0) null else TableQueue.Spot(sx / n, sy / n)
    }

    private fun green(c: Int) = g(c) >= 140 && g(c) - r(c) >= 85 && g(c) - b(c) >= 85

    /** الزر الأخضر الكبير في وسط النافذة (تأكيد). null = لا زر في الوسط */
    fun ok(f: RgbFrame): TableQueue.Spot? {
        val cx = f.w / 2
        // عمودان على جانبي الكتابة: كلاهما أخضر على طول ارتفاع الزر
        val dx = (f.h * 0.135).toInt()
        var best = 0; var at = -1; var run = 0
        var y = (f.h * 0.30).toInt()
        while (y <= f.h) {
            val on = y < f.h && green(f.px[y * f.w + cx - dx]) && green(f.px[y * f.w + cx + dx])
            if (on) run += 2 else { if (run > best) { best = run; at = y - run }; run = 0 }
            y += 2
        }
        if (at < 0 || best < f.h * 0.06 || best > f.h * 0.17) return null
        val my = at + best / 2
        var a = cx - dx; while (a > 0 && green(f.px[my * f.w + a])) a--
        var z = cx + dx; while (z < f.w - 1 && green(f.px[my * f.w + z])) z++
        if (z - a < f.h * 0.28 || z - a > f.h * 0.55 || abs((a + z) / 2 - cx) > f.w * 0.05) return null
        return TableQueue.Spot((a + z) / 2.0, my.toDouble())
    }

    /** الأرقام الظاهرة في كل خانة رهان، والحرف بعدها */
    private val CELLS = arrayOf("100", "500", "25K", "10K", "50K", "100K", "500K", "25M", "10M")

    /**
     * نافذة الرهان في «9 كرات»: تسع خانات ثابتة فوق زر «تأكيد»، واحدة في كل الطاولات. كل خانة تُقرأ أرقامها وتُقارن بمبلغها، ولا تُعرف
     * النافذة إلا إن طابقت ست خانات على الأقل. المختارة خانتها أغمق
     */
    fun bets(f: RgbFrame, ok: TableQueue.Spot): List<TableQueue.Bet> {
        val u = f.h / 864.0; val cx = f.w / 2.0
        val xs = doubleArrayOf(cx - 391 * u, cx - 34 * u, cx + 325 * u); val ys = doubleArrayOf(ok.y - 477 * u, ok.y - 363 * u, ok.y - 249 * u)
        if (ys[0] < 0) return emptyList()
        // الخانة رمادية محايدة: أرخص فحص قبل القراءة
        fun tone(i: Int): Double { var s = 0; var n = 0; for (dy in -12..12 step 3) for (dx in -116..-88 step 4) { val x = (xs[i % 3] + dx * u).toInt().coerceIn(0, f.w - 1); val y = (ys[i / 3] + dy * u).toInt().coerceIn(0, f.h - 1); val c = f.px[y * f.w + x]; if (max(r(c), max(g(c), b(c))) - min(r(c), min(g(c), b(c))) > 40) return -1.0; s += r(c) + g(c) + b(c); n++ }; return s / 3.0 / n }
        val dark = DoubleArray(9) { tone(it) }
        if (dark.count { it < 0 } > 1) return emptyList()
        val all = NumberVision.glyphs(f)
        var same = 0
        for (i in 0..8) {
            val t = all.filter { abs(it.y - ys[i / 3]) < 14 * u && it.x > xs[i % 3] - 82 * u && it.x < xs[i % 3] + 60 * u }.sortedBy { it.x }.joinToString("") { it.c.toString() }
            val num = CELLS[i].trimEnd('K', 'M'); val unit = CELLS[i].drop(num.length)
            // مبلغ آخر في هذه الخانة: ليست النافذة التي نعرفها، فلا نضغط فيها شيئاً
            if (t.isNotEmpty() && t[0].isDigit() && t[0] != num[0]) return emptyList()
            if (!t.startsWith(num)) continue
            val next = t.drop(num.length).firstOrNull()
            // غير المفهوم (X) بعد الأرقام مقبول: الحرف الصغير قد ينقسم
            if (next != null && (next.isDigit() || (next != 'X' && unit != next.toString()))) continue
            if (unit == "K" && next == null) continue
            same++
        }
        if (same < 6) return emptyList()
        val mid = dark.sorted()[5]
        return List(9) { TableQueue.Bet(TableList.BETS[it], xs[it % 3], ys[it / 3], dark[it] in 0.0..(mid * 0.6)) }
    }

    // ---------- الرئيسية ----------

    /** أعرض مقطع أفقي متصل بلون البطاقة على هذا الصف: منتصفه، أو ‎-1 */
    private inline fun band(f: RgbFrame, y: Int, least: Double, ok: (Int) -> Boolean): Int {
        var run = 0; var best = 0; var end = 0
        for (x in 0..f.w) { if (x < f.w && ok(f.px[y * f.w + x])) run++ else { if (run > best) { best = run; end = x }; run = 0 } }
        return if (best >= least) end - best / 2 else -1
    }

    private fun play(c: Int) = g(c) in 105..190 && r(c) < 62 && b(c) < 26 && g(c) - r(c) > 80
    private fun special(c: Int) = r(c) <= 16 && g(c) in 50..92 && b(c) >= 138 && b(c) - g(c) >= 72
    private fun violet(c: Int) = r(c) in 50..125 && g(c) < 48 && b(c) in 125..205

    /** بطاقة «اللعب 1 ضد 1» الخضراء، أو «اللعب خاص» الزرقاء (nine) في الرئيسية. home: الرئيسية ظاهرة ولو لم تظهر بطاقتنا */
    fun home(f: RgbFrame, nine: Boolean): Pair<Boolean, TableQueue.Spot?> {
        val least = f.h * 0.20; var seen = 0; var at = -1; var hits = 0
        // أعلى البطاقة بلا كتابة. ثلاثة صفوف متجاورة على الأقل
        var y = (f.h * 0.372).toInt(); val z = (f.h * 0.402).toInt()
        while (y <= z) {
            val a = band(f, y, least) { play(it) }; val b = band(f, y, least) { special(it) }; val c = band(f, y, least) { violet(it) }
            if (a >= 0 || b >= 0 || c >= 0) seen++
            val want = if (nine) b else a
            if (want >= 0 && (at < 0 || abs(want - at) < f.h * 0.05)) { at = want; hits++ }
            y += 4
        }
        return (seen >= 4) to (if (hits >= 4) TableQueue.Spot(at.toDouble(), f.h * 0.49) else null)
    }

    /** درج «اللعب الخاص»: «9 كرات» بنفسجية وبجوارها حمراء داكنة على الصف نفسه */
    fun sheet(f: RgbFrame): TableQueue.Spot? {
        var at = -1; var hits = 0
        var y = (f.h * 0.746).toInt(); val z = (f.h * 0.772).toInt(); val least = f.h * 0.18
        while (y <= z) {
            val a = band(f, y, least) { violet(it) }
            val b = band(f, y, least) { r(it) in 120..200 && g(it) < 28 && b(it) in 20..80 }
            if (a >= 0 && b > a) { at = a; hits++ }
            y += 4
        }
        return if (hits >= 3) TableQueue.Spot(at.toDouble(), f.h * 0.84) else null
    }

    // ---------- الوصف الكامل ----------

    /** شكل كلمة VS الذهبية بين اللاعبين: # ذهبي دائماً، . ليس ذهبياً أبداً. الخانة 3 بكسل على شاشة ارتفاعها 864 */
    private const val VS_W = 40
    private const val VS =
        "......................................??" +
        "...??????.......??????...??????????????." +
        "..?####??......?#####?..??##########??.." +
        "..?######......?#####?.?############...." +
        "..??#####?.....######.??###########?...." +
        "...??#####....?#####?.??###########?...." +
        "...?######?...?#####?.############?....." +
        "...?######?...######?.#######?????......" +
        "....######?..?######..###########?......" +
        "....######?..?#####?..############?....." +
        "....?######..######?..?############?...." +
        "....?######.?######?..?#############?..." +
        ".....?#####?#######....?#############..." +
        ".....?############?....??############?.." +
        ".....?############.......????########?.." +
        "......###########?.....?.....?#######?.." +
        "......?##########......###??#########?.." +
        "......???#######?......#############?..." +
        ".......??????????.....?#############?..." +
        ".......?#######?......?############?...." +
        ".......?#######?......?##########?......" +
        "........???????........?????????........"
    private val VS_ON = IntArray(VS.count { it == '#' }).also { var n = 0; for (i in VS.indices) if (VS[i] == '#') it[n++] = i }
    private val VS_OFF = IntArray(VS.count { it == '.' }).also { var n = 0; for (i in VS.indices) if (VS[i] == '.') it[n++] = i }
    private val VS_ROWS = VS.length / VS_W

    /** شاشة اللاعبين (البحث عن خصم، أو الفائز): كلمة VS في وسطها. تنزلق رأسياً حين يُعثر على الخصم */
    fun versus(f: RgbFrame): Boolean {
        if (f.w < f.h * 1.3) return false
        val u = f.h / 864.0; val k = 3 * u
        fun on(x0: Double, y0: Double, i: Int): Boolean {
            val x = (x0 + (i % VS_W) * k).toInt(); val y = (y0 + (i / VS_W) * k).toInt()
            if (x !in 0 until f.w || y !in 0 until f.h) return false
            val c = f.px[y * f.w + x]
            return r(c) >= 165 && g(c) in 80..240 && r(c) - b(c) >= 95 && r(c) >= g(c) + 5
        }
        var dy = 286.0
        while (dy <= 426.0) {
            val y0 = (dy - VS_ROWS * 1.5 + 1.5) * u
            for (dx in -1..1) {
                val x0 = f.w / 2.0 + (1 + dx * 3 - VS_W * 1.5 + 1.5) * u
                // أغلب المواضع يُرفض من عينات قليلة
                var n = 0; var i = 0
                while (i < VS_ON.size) { if (on(x0, y0, VS_ON[i])) n++; i += 29 }
                if (n * 29 < VS_ON.size * 0.7) continue
                if (VS_ON.count { on(x0, y0, it) } >= VS_ON.size * 0.86 && VS_OFF.count { on(x0, y0, it) } <= VS_OFF.size * 0.14) return true
            }
            dy += 2.0
        }
        return false
    }

    /** شاشة من قوائم اللعبة لا طاولة فيها: زر الرجوع الأحمر، أو شاشة اللاعبين. خلفيتها صورة طاولة قد يقرؤها التنبؤ طاولة حقيقية */
    fun menu(f: RgbFrame): Boolean = back(f) != null || versus(f)

    /** شريط أزرار الهاتف يظهر مع شاشات اللعبة نفسها في هذا الهاتف، فلا يدل على إعلان */
    private var barInGame = 0
    /** رأينا شاشة من اللعبة بلا شريط الأزرار. قبلها لا نعرف عادة هذا الهاتف، فلا يُعد الشريط دليلاً */
    private var hides = false
    fun reset() { barInGame = 0; hides = false }
    /** شريط أزرار الهاتف ظاهر، واللعبة تخفيه: شاشة فوق اللعبة */
    fun overlaid(f: RgbFrame, ours: List<DoubleArray>) = hides && barInGame < 3 && AdEyes.bar(f, ours) != AdEyes.Bar.NONE

    /**
     * وصف الشاشة للعقل، ومعها الإعلانات. ours: نوافذ شيتو على الصورة، لا تُقرأ. adOpen: الإعلان مفتوح من القراءة السابقة.
     * hunt: شاشة مجهولة منذ مدة، نبحث فيها عن زر إغلاق ولو بلا دليل آخر. due: اللعبة أعلنت إعلاناً ولم تعد بعده
     */
    fun look(f: RgbFrame, keys: ScreenMemory, nineSection: Boolean, ours: List<DoubleArray>, adOpen: Boolean, hunt: Boolean, due: Boolean): TableQueue.Seen {
        val short = min(f.w, f.h).toDouble(); val tall = f.h > f.w
        val bar = AdEyes.bar(f, ours)
        val sure = bar != AdEyes.Bar.NONE && hides && barInGame < 3
        fun ad(l: List<AdEyes.Button>) = TableQueue.Seen(false, View.AD, ad = AdPass.Look(due || sure, tall, l, short))
        fun buttons(): List<AdEyes.Button> { val l = AdEyes.buttons(f, ours, bar); return if (l.isNotEmpty() || tall) l else keys.find(f, nineSection)?.let { listOf(AdEyes.Button(it.x, it.y, 40.0, AdEyes.Kind.KEY)) } ?: l }
        if (tall) return ad(buttons())
        if (AdEyes.breaking(f)) { if (bar == AdEyes.Bar.NONE) hides = true; return TableQueue.Seen(false, View.BREAK) }
        // الإعلان مستمر: لا حاجة لقراءة شاشات اللعبة
        if (sure && adOpen) return ad(buttons())
        val s = see(f, keys, nineSection)
        val game = s.view == View.TABLES || s.view == View.NINE || s.view == View.BET || s.view == View.HOME
        if (game) { if (bar != AdEyes.Bar.NONE) { if (barInGame < 3) barInGame++ } else if (barInGame in 1..2) barInGame-- }
        if (bar == AdEyes.Bar.NONE && (game || s.view == View.VS)) hides = true
        if (sure && !game) return ad(buttons())
        // إعلان يخفي شريط الأزرار: يُعرف من زر إغلاقه في شاشة لا نعرفها
        if (s.view == View.NONE && (hunt || due)) { val l = AdEyes.buttons(f, ours, bar); if (l.isNotEmpty() || due) return ad(l) }
        return s
    }

    /** شاشات اللعبة. nineSection: القسم المختار «9 كرات» */
    fun see(f: RgbFrame, keys: ScreenMemory, nineSection: Boolean): TableQueue.Seen {
        val nums = NumberVision.read(f)
        val x = close(f); val g = ok(f)
        val bets = if (g != null) bets(f, g) else emptyList()
        if (bets.isNotEmpty()) return TableQueue.Seen(false, View.BET, bets = bets, ok = g, close = x)
        if (x != null) {
            return TableQueue.Seen(false, View.DIALOG, spot = keys.find(f, nineSection) ?: g?.takeIf { ScreenMemory.isConfirm(f, it.x, it.y) }, ok = g, close = x)
        }
        val c = coins(f, nums); val back = back(f)
        if (c != null && c.lobby || back != null) {
            val l = cards(f, nums)
            // في شاشة اللاعبين مبلغ واحد في الوسط: اللوحات تحتاج شريط القوائم العلوي أو لوحتين
            if (l.isNotEmpty() && (c?.lobby == true || l.size >= 2)) return TableQueue.Seen(false, View.TABLES, c?.value, l, back = back, locked = locked(f, l.maxByOrNull { it.size }!!.y))
            nine(f)?.let { return TableQueue.Seen(false, View.NINE, c?.value, back = back, locked = locked(f, f.h * 0.539), left = it.left, right = it.right, tone = it.tone) }
        }
        sheet(f)?.let { return TableQueue.Seen(false, View.SHEET, c?.value, spot = it) }
        if (back == null) { val (on, at) = home(f, nineSection); if (on) return TableQueue.Seen(false, View.HOME, c?.value, spot = at) }
        keys.find(f, nineSection)?.let { return TableQueue.Seen(false, View.KEY, c?.value, spot = it, back = back) }
        if (back != null) return if (c?.lobby == true) TableQueue.Seen(false, View.LIST, c.value, back = back)
            else TableQueue.Seen(false, View.VS, c?.value, spot = back, back = back, won = winner(f), slot = slot(f))
        g?.let { return TableQueue.Seen(false, View.DIALOG, c?.value, spot = it.takeIf { s -> ScreenMemory.isConfirm(f, s.x, s.y) }, ok = it) }
        return TableQueue.Seen(false, View.NONE, c?.value)
    }

    /** كلمة الفائز الذهبية فوق صورة أحد اللاعبين: المباراة انتهت. في شاشة البحث عن خصم مكانها خلفية داكنة */
    private fun winner(f: RgbFrame): Boolean {
        val u = f.h / 864.0; val cx = f.w / 2.0
        fun side(a: Int, z: Int) = share(f, cx + a * u, 154 * u, cx + z * u, 216 * u) { r(it) >= 150 && g(it) in 100..235 && r(it) - b(it) >= 90 && r(it) >= g(it) + 8 } >= 0.11
        return side(-514, -226) || side(226, 514)
    }

    /** لون 24 خانة حيث صورة الخصم: أثناء البحث تدور الصور بلا توقف */
    private fun slot(f: RgbFrame): IntArray {
        val u = f.h / 864.0; val cx = f.w / 2.0
        return IntArray(24) { i ->
            val x0 = (cx + (40 + i % 8 * 80) * u).toInt(); val y0 = ((270 + i / 8 * 87) * u).toInt(); var s = 0; var n = 0
            for (y in y0 until min(f.h, y0 + (87 * u).toInt()) step 4) for (x in x0 until min(f.w, x0 + (80 * u).toInt()) step 4) { val c = f.px[y * f.w + x]; s += r(c) + g(c) + b(c); n++ }
            if (n == 0) 0 else s / 3 / n
        }
    }

    /** زر الرجوع: مربع أحمر أسفل اليسار فيه سهم أبيض. في قوائم الطاولات وفي شاشة اللاعبين */
    fun back(f: RgbFrame): TableQueue.Spot? {
        val x1 = (f.w * 0.16).toInt(); val y0 = (f.h * 0.78).toInt()
        fun red(c: Int): Boolean = r(c) >= 150 && r(c) - g(c) >= 110 && r(c) - b(c) >= 110
        // أكبر صف أعمدة متصلة فيها أحمر كافٍ، ثم حدوده الرأسية
        val need = f.h * 0.045
        var s = -1; var a = -1; var e = -1
        for (x in 0..x1) {
            var n = 0
            if (x < x1) { var y = y0; while (y < f.h) { if (red(f.px[y * f.w + x])) n += 2; y += 2 } }
            if (n >= need) { if (s < 0) s = x } else if (s >= 0) { if (x - s > e - a) { a = s; e = x }; s = -1 }
        }
        val w = e - a
        if (a < 0 || w < f.h * 0.06 || w > f.h * 0.18) return null
        var top = f.h; var bot = 0
        for (y in y0 until f.h) { var n = 0; for (x in a until e) if (red(f.px[y * f.w + x])) n++; if (n > w * 0.45) { if (y < top) top = y; if (y > bot) bot = y } }
        val h = bot - top + 1
        if (h < w * 0.75 || h > w * 1.35) return null
        // السهم: أبيض في وسط المربع، والباقي أحمر
        var white = 0; var reds = 0; var sx = 0.0
        for (y in top..bot) for (x in a until e) { val c = f.px[y * f.w + x]; if (red(c)) reds++ else if (r(c) > 190 && g(c) > 170 && b(c) > 170) { white++; sx += x } }
        val all = w * h
        if (white < all * 0.05 || white > all * 0.35 || reds < all * 0.45 || abs(sx / white - (a + e) / 2.0) > w * 0.18) return null
        return TableQueue.Spot((a + e) / 2.0, (top + bot) / 2.0)
    }

    /** مبلغ مكتوب على الزر أو ملاصق له (ومعه حرف K/M/B أو بلا حرف): زر دخول أو شراء، لا يُحفظ كزر تنقّل */
    fun priced(nums: List<NumberVision.Num>, f: RgbFrame, x: Double, y: Double): Boolean {
        val dx = f.w * 0.07; val dy = f.h * 0.05
        return nums.any { it.value >= 1000 && it.x0 - dx < x && it.x1 + dx > x && it.y0 - dy < y && it.y1 + dy > y } || NumberVision.priced(f, x - dx, y - dy, x + dx, y + dy)
    }
}

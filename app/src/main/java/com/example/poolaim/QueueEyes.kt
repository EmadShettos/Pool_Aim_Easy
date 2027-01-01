package com.example.poolaim

import kotlin.math.abs

/**
 * ماذا يوجد على الشاشة خارج المباراة: الرصيد، وبطاقات الطاولات برسومها. من الأرقام وحدها، فتعمل بكل لغات اللعبة.
 * ملف Kotlin خالص بلا أي استيراد من Android.
 */
object QueueEyes {
    /** الرصيد: رقم في أعلى يمين الشاشة قبله أيقونة العملة الذهبية (لا رزمة النقد الخضراء) */
    fun coins(f: RgbFrame, nums: List<NumberVision.Num>): Long? {
        var best: NumberVision.Num? = null
        for (n in nums) {
            // أقل من رسوم أصغر طاولة: رقم آخر (مستوى، عدد صناديق)
            if (n.value < 25 || n.cy > f.h * 0.22 || n.cx < f.w * 0.5 || cut(f, n)) continue
            if (gold(f, n) < 0.10) continue
            if (best == null || n.cx > best.cx) best = n
        }
        return best?.value
    }

    /** رقم عند حافة الشاشة قد يكون نصفه خارجها: «100» من «100,000» */
    private fun cut(f: RgbFrame, n: NumberVision.Num) = n.x0 < n.h * 1.2 || n.x1 > f.w - n.h * 1.2

    /** وصف الشاشة للعقل. dx وdy: مكان زر الدخول من رقم الرسوم (نسبة من ارتفاع الشاشة)، صفر = الرسوم مكتوبة على الزر نفسه */
    fun see(f: RgbFrame, keys: ScreenMemory, phase: TableQueue.Phase, nine: Boolean, dx: Double, dy: Double): TableQueue.Seen {
        val nums = NumberVision.read(f)
        val c = coins(f, nums)
        val l = cards(f, nums, c)
        val tables = TableQueue.Seen(false, c, if (dx == 0.0 && dy == 0.0) l else l.map { TableQueue.Card(it.fee, it.x + dx * f.h, it.y + dy * f.h, it.prize) })
        // قائمة الطاولات أولاً: قد يكون فيها زر الرجوع نفسه الذي يُضغط في شاشة النتيجة. وقبل المباراة تكفي بطاقة واحدة
        // الرصيد غير المقروء لا يُضغط معه شيء، فلا يضر أن تبقى قائمة طاولات
        if (l.size >= 2 || (l.size == 1 && c != null && phase != TableQueue.Phase.RESULT)) return tables
        keys.find(f, nine)?.let { return TableQueue.Seen(false, c, emptyList(), it) }
        if (phase == TableQueue.Phase.RESULT) back(f)?.let { return TableQueue.Seen(false, c, emptyList(), it) }
        // بطاقة واحدة بعد المباراة قد تكون مبالغ شاشة النتيجة
        return if (l.isEmpty() || (phase == TableQueue.Phase.RESULT && l.size < 2)) TableQueue.Seen(false, c) else tables
    }

    /** زر الرجوع في شاشة «الفائز» بعد المباراة: مربع أحمر أسفل اليسار فيه سهم أبيض. يُستخدم بعد المباراة فقط */
    fun back(f: RgbFrame): TableQueue.Spot? {
        val x1 = (f.w * 0.16).toInt(); val y0 = (f.h * 0.78).toInt()
        fun red(c: Int): Boolean { val r = (c shr 16) and 255; return r >= 150 && r - ((c shr 8) and 255) >= 110 && r - (c and 255) >= 110 }
        // أكبر صف أعمدة متصلة فيها أحمر كافٍ، ثم حدوده الرأسية
        val need = f.h * 0.045
        var s = -1; var a = -1; var b = -1
        for (x in 0..x1) {
            var n = 0
            if (x < x1) { var y = y0; while (y < f.h) { if (red(f.px[y * f.w + x])) n += 2; y += 2 } }
            if (n >= need) { if (s < 0) s = x } else if (s >= 0) { if (x - s > b - a) { a = s; b = x }; s = -1 }
        }
        val w = b - a
        if (a < 0 || w < f.h * 0.06 || w > f.h * 0.18) return null
        var top = f.h; var bot = 0
        for (y in y0 until f.h) { var n = 0; for (x in a until b) if (red(f.px[y * f.w + x])) n++; if (n > w * 0.45) { if (y < top) top = y; if (y > bot) bot = y } }
        val h = bot - top + 1
        if (h < w * 0.75 || h > w * 1.35) return null
        // السهم: أبيض في وسط المربع، والباقي أحمر
        var white = 0; var reds = 0; var sx = 0.0
        for (y in top..bot) for (x in a until b) { val c = f.px[y * f.w + x]; if (red(c)) reds++ else if (((c shr 16) and 255) > 190 && ((c shr 8) and 255) > 170 && (c and 255) > 170) { white++; sx += x } }
        val all = w * h
        if (white < all * 0.05 || white > all * 0.35 || reds < all * 0.45 || abs(sx / white - (a + b) / 2.0) > w * 0.18) return null
        return TableQueue.Spot((a + b) / 2.0, (top + bot) / 2.0)
    }

    /** مبلغ مكتوب على الزر أو ملاصق له (ومعه حرف K/M/B أو بلا حرف): زر دخول أو شراء، لا يُحفظ كزر تنقّل */
    fun priced(nums: List<NumberVision.Num>, f: RgbFrame, x: Double, y: Double): Boolean {
        val dx = f.w * 0.07; val dy = f.h * 0.05
        return nums.any { it.value >= 1000 && it.x0 - dx < x && it.x1 + dx > x && it.y0 - dy < y && it.y1 + dy > y } || NumberVision.priced(f, x - dx, y - dy, x + dx, y + dy)
    }

    /** نسبة اللون الذهبي في أفضل مربع بارتفاع الأيقونة على يسار الرقم، على السطر نفسه */
    private fun gold(f: RgbFrame, n: NumberVision.Num): Double {
        val side = (n.h * 1.6).toInt().coerceAtLeast(10)
        val y0 = (n.cy - side / 2).toInt().coerceAtLeast(0); val y1 = (y0 + side).coerceAtMost(f.h)
        var x = n.x0 - side; val end = (n.x0 - f.w * 0.12).toInt().coerceAtLeast(0)
        var best = 0.0
        while (x >= end) {
            var t = 0; var all = 0
            var y = y0
            while (y < y1) {
                var q = x
                while (q < x + side && q < f.w) {
                    val c = f.px[y * f.w + q]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                    all++
                    if (r >= 150 && g in 75..225 && r - b >= 90 && r >= g + 12) t++
                    q += 2
                }
                y += 2
            }
            if (all > 0) best = maxOf(best, t.toDouble() / all)
            x -= side / 2
        }
        return best
    }

    /**
     * رسوم القائمة مرتبة بترتيب الجدول، ومتباعدة بعرض بطاقة، والمتجاورتان على الشاشة متجاورتان في الجدول (طاولة العضوية
     * بينهما قد لا تظهر). هكذا لا تُحسب حزم العملات في المتجر «10M، 25M، 100M» قائمةَ طاولات
     */
    private fun inOrder(row: List<NumberVision.Num>, w: Int): Boolean {
        if (row.size < 2) return true
        val gaps = row.zipWithNext { p, q -> q.cx - p.cx }
        val pitch = gaps.min()
        if (pitch < w * 0.10) return false
        val up = row.last().value > row.first().value
        return row.zipWithNext().withIndex().all { (i, e) ->
            val (p, q) = e
            val lo = minOf(p.value, q.value); val hi = maxOf(p.value, q.value)
            (q.value > p.value) == up && p.value != q.value &&
                TableList.ALL.count { it.kind == TableList.Kind.STANDARD && it.fee > lo && it.fee < hi } <= Math.round(gaps[i] / pitch) - 1
        }
    }

    private fun round(v: Long): Boolean { var q = v; while (q >= 1000 && q % 10 == 0L) q /= 10; return q < 1000 }

    /**
     * بطاقات الطاولات: في كل بطاقة رسوم وجائزة (ضعف الرسوم، أو أقل قليلاً بعد الضريبة) فوق بعضهما. أو صف من رسوم الجدول
     * المعروفة على سطر واحد إن لم تُكتب الجوائز. الزر في مكان كتابة الرسوم
     */
    fun cards(f: RgbFrame, nums: List<NumberVision.Num>, coins: Long? = null): List<TableQueue.Card> {
        // موناكو: رسومها الرصيد كله (حتى 20 مليوناً)، وقد تُكتب مختصرة «3.69M»
        val all = if (coins == null) 0L else minOf(coins, TableList.ALL_IN_CAP)
        fun allIn(v: Long) = all > 0L && TableList.of(v) == null && abs(v - all) * 100 <= all
        // الرسوم والجوائز أرقام مدوّرة: عدد اللاعبين (52,176) ونحوه ليس منها
        val l = nums.filter { it.value >= 25 && !cut(f, it) && (round(it.value) || allIn(it.value) || allIn(it.value / 2)) && it.cy > f.h * 0.16 && it.cy < f.h * 0.98 }
        val out = ArrayList<TableQueue.Card>()
        val used = HashSet<NumberVision.Num>()
        for (a in l.sortedByDescending { it.cy }) {
            if (a in used) continue
            val p = l.filter { it !== a && it !in used && abs(it.cx - a.cx) < f.w * 0.10 && it.value > a.value && it.value <= a.value * 2 + (if (allIn(a.value)) a.value / 50 else 0L) && it.value >= a.value / 5 * 8 }
                .minByOrNull { abs(it.cx - a.cx) + abs(it.cy - a.cy) * 0.3 } ?: continue
            // الرسوم نفسها مكتوبة مرتين في البطاقة (وصف وزر): الأسفل هو الزر
            used.add(a); used.add(p)
            l.filter { it !== a && it.value == a.value && abs(it.cx - a.cx) < f.w * 0.10 }.forEach { used.add(it) }
            out.add(TableQueue.Card(if (allIn(a.value)) all else a.value, a.cx, a.cy, p.value))
        }
        // بطاقة لم تُقرأ جائزتها ورسومها على سطر رسوم البطاقات الأخرى
        if (out.isNotEmpty()) {
            val y = out.map { it.y }.sorted()[out.size / 2]
            for (a in l) if (a !in used && TableList.of(a.value) != null && abs(a.cy - y) < f.h * 0.015 && out.none { abs(it.x - a.cx) < f.w * 0.10 }) out.add(TableQueue.Card(a.value, a.cx, a.cy))
        }
        if (out.isEmpty()) {
            // صف واحد من رسوم الجدول
            val t = l.filter { TableList.of(it.value) != null }
            val row = t.map { a -> t.filter { abs(it.cy - a.cy) < f.h * 0.02 } }.maxByOrNull { it.size } ?: return out
            val fees = row.sortedBy { it.cx }
            // «200K، 2M، 8M» ليست رسوم أي طاولة بل جوائز: السطر سطر جوائز، و«100K» فيه ليست تورونتو
            if (l.any { a -> TableList.of(a.value) == null && !allIn(a.value) && a.value % 2 == 0L && TableList.of(a.value / 2) != null && abs(a.cy - fees[0].cy) < f.h * 0.02 }) return out
            val mon = l.filter { allIn(it.value) && abs(it.cy - fees[0].cy) < f.h * 0.02 && it.cx < fees[0].cx - f.w * 0.10 }.maxByOrNull { it.cx }
            if (fees.size + (if (mon != null) 1 else 0) >= 2 && inOrder(fees, f.w))
            {
                mon?.let { out.add(TableQueue.Card(all, it.cx, it.cy)) }
                for (a in fees) out.add(TableQueue.Card(a.value, a.cx, a.cy))
            }
        }
        out.sortBy { it.x }
        return out
    }
}

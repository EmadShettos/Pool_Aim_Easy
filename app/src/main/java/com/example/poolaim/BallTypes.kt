package com.example.poolaim

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * أرقام الكرات ومجموعة اللاعب (سادة 1–7، السوداء 8، مخططة 9–15) من الصورة.
 *
 * أعلى الشاشة 7 خانات لكل لاعب فيها كراته الباقية، واللاعب الذي عليه الدور مضاء والآخر معتم. فالباقي على الطاولة معروف تماماً،
 * ومطابقة كل كرة بالرقم الأقرب لها من هذه القائمة أدق بكثير من تصنيف كل كرة وحدها (الكرة المخططة قد لا يظهر منها إلا حزامها).
 *
 * ملف Kotlin خالص بلا أي استيراد من Android، فيُختبر على الكمبيوتر بنفس الكود الذي يعمل على الهاتف.
 */
object BallTypes {

    enum class Group { OPEN, SOLID, STRIPE, BLACK }

    /**
     * كرات لاعب واحد كما تظهر في خاناته. kind: SOLID أو STRIPE أو BLACK (السوداء وحدها) أو OPEN (كل الخانات فارغة)، أو null إن لم يُعرف.
     * ids: أرقامها بالضبط، أو null إن غطت العصا خانة منها (يبقى النوع معروفاً).
     */
    class Side(val kind: Group?, val ids: List<Int>?)

    /** leftActive: الدور على الأيسر (null = غير واضح) */
    class Hud(val left: Side, val right: Side, val leftActive: Boolean?) {
        /** مجموعة صاحب الدور، أو null إن لم تُعرف يقيناً. لا كرات عند الطرفين = الطاولة مفتوحة */
        val group: Group? get() {
            if (left.kind == Group.OPEN && right.kind == Group.OPEN) return Group.OPEN
            if (left.kind == Group.BLACK && right.kind == Group.BLACK) return Group.BLACK
            val (m, o) = when (leftActive) { true -> left to right; false -> right to left; null -> return null }
            return when (m.kind) {
                // خاناته فارغة وخانات خصمه مملوءة: أدخل كل كراته
                Group.OPEN -> if (o.kind != null) Group.BLACK else null
                else -> m.kind
            }
        }

        /** كل ما بقي على الطاولة عدا البيضاء، أو null إن لم يُعرف كله */
        val remaining: List<Int>? get() {
            val l = left.ids ?: return null; val r = right.ids ?: return null
            return if (l.isEmpty() && r.isEmpty()) null else (l + r + 8).distinct().sorted()
        }
    }

    /** ملامح لون كرة: تدرج اللون (0–359)، التشبع، السطوع، ونسبة الأبيض */
    class Look(val hue: Double, val sat: Double, val v: Double, val white: Double, val dark: Double)

    // خانات اللاعبين (وحدات الطاولة من مركزها): الأولى عند طرف اللوحة، والمسافة بين الخانات ثابتة
    private const val SLOT_X = 126.5
    private const val SLOT_STEP = 12.34
    private const val SLOT_Y = -84.3
    private const val SLOT_R = 4.3
    private const val ROW_STEP = 11.2

    /** اللون المرجعي لكل لون (1 أصفر، 2 أزرق، 3 أحمر، 4 بنفسجي، 5 برتقالي، 6 أخضر، 7 عنابي): تدرج، سطوع نسبي */
    private val HUE = doubleArrayOf(0.0, 42.0, 216.0, 354.0, 264.0, 22.0, 135.0, 2.0)
    private val VAL = doubleArrayOf(0.0, 0.95, 0.75, 0.92, 0.58, 0.95, 0.55, 0.45)

    private fun hueDist(a: Double, b: Double): Double { val d = abs(a - b) % 360.0; return min(d, 360.0 - d) }

    /** ملامح قرص حول (x, y). white/dark: نسبة البكسلات البيضاء/السوداء */
    fun look(f: RgbFrame, x: Double, y: Double, r: Double): Look {
        val x0 = max(0, (x - r).roundToInt()); val x1 = min(f.w - 1, (x + r).roundToInt())
        val y0 = max(0, (y - r).roundToInt()); val y1 = min(f.h - 1, (y + r).roundToInt())
        val hist = DoubleArray(72); val vals = IntArray(256); val sats = IntArray(256)
        var n = 0; var wh = 0; var dk = 0; var col = 0
        for (yy in y0..y1) for (xx in x0..x1) {
            val dx = xx - x; val dy = yy - y
            if (dx * dx + dy * dy > r * r) continue
            val c = f.px[yy * f.w + xx]
            val rr = (c shr 16) and 255; val gg = (c shr 8) and 255; val bb = c and 255
            val mx = max(rr, max(gg, bb)); val mn = min(rr, min(gg, bb)); val s = if (mx == 0) 0 else (mx - mn) * 255 / mx
            n++
            if (s < 85 && mx > 105) { wh++; continue }
            if (mx < 48) { dk++; continue }
            if (s < 95) continue
            val d = (mx - mn).toDouble()
            var h = when (mx) { rr -> 60.0 * ((gg - bb) / d); gg -> 60.0 * ((bb - rr) / d) + 120.0; else -> 60.0 * ((rr - gg) / d) + 240.0 }
            if (h < 0) h += 360.0
            hist[(h / 5.0).toInt().coerceIn(0, 71)] += 1.0
            vals[mx]++; sats[s]++; col++
        }
        if (n == 0) return Look(0.0, 0.0, 0.0, 0.0, 0.0)
        // قمة التدرج بمتوسط حولها (دائري)
        var bi = 0; var bs = -1.0
        for (i in 0 until 72) { val t = hist[i] * 2 + hist[(i + 1) % 72] + hist[(i + 71) % 72]; if (t > bs) { bs = t; bi = i } }
        var sw = 0.0; var so = 0.0
        for (k in -3..3) { val w = hist[(bi + k + 72) % 72]; sw += w; so += w * k }
        val hue = ((bi + 0.5 + if (sw > 0) so / sw else 0.0) * 5.0 + 360.0) % 360.0
        fun q(a: IntArray, p: Double): Double { var t = 0; for (i in 0..255) { t += a[i]; if (t >= col * p) return i.toDouble() }; return 0.0 }
        return Look(hue, q(sats, 0.5), if (col < n * 0.06) 0.0 else q(vals, 0.6), wh.toDouble() / n, dk.toDouble() / n)
    }

    /** لون الكرة 1–7 (بلا تمييز سادة/مخططة): التكلفة لكل لون */
    private fun colorCost(l: Look, k: Int, gain: Double): Double {
        var c = hueDist(l.hue, HUE[k]) / 14.0
        val v = min(1.2, l.v / 255.0 * gain)
        c += abs(v - VAL[k]) * (if (k == 3 || k == 7) 5.0 else 1.5)
        return c
    }

    /** عدد الخانات الـ14 التي ليست خانات: كلها تقريباً في طاولة التدريب، وواحدة أو اثنتان حين تمر العصا فوقها */
    fun badSlots(f: RgbFrame, g: TableGeom): Int {
        val r = SLOT_R * g.scale; val y = g.pxY(SLOT_Y)
        if (y - r < 0) return 14
        var bad = 0
        for (s in intArrayOf(-1, 1)) for (k in 0 until 7) {
            val x = g.pxX(s * (SLOT_X - SLOT_STEP * k))
            if (x - r < 0 || x + r >= f.w || slot(f, x, y, r) == null) bad++
        }
        return bad
    }

    /**
     * خانات اللاعبين أعلى الشاشة، أو null إن لم تكن ظاهرة (طاولة التدريب وحدك: لا خانات، أو الشاشة مغطاة).
     *
     * النوع (سادة أو مخططة) لا يحتاج قراءة كل خانة: عصا تمر فوق خانة أو اثنتين لا تمنع معرفته.
     */
    fun readHud(f: RgbFrame, g: TableGeom): Hud? {
        val r = SLOT_R * g.scale
        val y = g.pxY(SLOT_Y)
        if (y - r < 0) return null
        val lit = DoubleArray(2)
        var covered = 0
        fun side(sign: Int): Side? {
            val sl = Array(7) { k ->
                val x = g.pxX(sign * (SLOT_X - SLOT_STEP * k))
                if (x - r < 0 || x + r >= f.w) return null
                slot(f, x, y, r)
            }
            val filled = sl.filter { it != null && it.white > 0.0 }.map { it!! }
            val hidden = sl.count { it == null }
            covered += hidden
            // العصا تغطي خانة أو اثنتين. أكثر من ذلك: ليست خانات (أزرار طاولة التدريب، نافذة)
            if (hidden > 3 || covered > 4) return null
            if (filled.isEmpty()) return Side(if (hidden <= 2) Group.OPEN else null, if (hidden == 0) emptyList() else null)
            lit[if (sign < 0) 0 else 1] = filled.sumOf { it.white } / filled.size
            // المملوءة متتابعة من طرف اللوحة. خانة مملوءة بعد فارغة، أو خانة لا تُقرأ = عصا اللعبة فوقها: النوع فقط
            val firstGap = sl.indexOfFirst { it == null || it.white <= 0.0 }.let { if (it < 0) 7 else it }
            val whole = hidden == 0 && (firstGap until 7).all { sl[it]!!.white <= 0.0 }
            // السوداء تظهر وحدها فقط، وفي أول خانة (بعد إدخال كل كرات اللاعب)
            val first = sl[0]
            if (first != null && first.black && filled.size <= 2 && (1 until 7).count { sl[it] != null && sl[it]!!.white <= 0.0 } >= 4) return Side(Group.BLACK, if (whole) listOf(8) else null)
            val st = filled.count { it.stripe }; val n = filled.size
            val kind = if (st * 3 >= n * 2) Group.STRIPE else if (st * 3 <= n) Group.SOLID else null
            if (kind == null || !whole) return Side(kind, null)
            // مرتبة تصاعدياً من طرف اللوحة: نختار الترتيب الأقل اختلافاً، فلا يفسده لون واحد معتم
            val best = Array(n + 1) { DoubleArray(8) { 1e9 } }; val from = Array(n + 1) { IntArray(8) }
            best[0][0] = 0.0
            for (i in 1..n) for (c in i..7) for (q in 0 until c) {
                val t = best[i - 1][q] + min(4.0, filled[i - 1].cost[c])
                if (t < best[i][c]) { best[i][c] = t; from[i][c] = q }
            }
            var c = (1..7).minByOrNull { best[n][it] } ?: return Side(kind, null)
            if (best[n][c] / n > 2.6) return Side(kind, null)
            val out = IntArray(n)
            for (i in n downTo 1) { out[i - 1] = if (kind == Group.STRIPE) c + 8 else c; c = from[i][c] }
            return Side(kind, out.toList())
        }
        var l = side(-1) ?: return null
        var rr = side(1) ?: return null
        // لاعب سادة وخصمه مخططة دائماً: قراءتان متساويتان تعنيان أن إحداهما خطأ
        if (l.kind == rr.kind && (l.kind == Group.SOLID || l.kind == Group.STRIPE)) { l = Side(null, null); rr = Side(null, null) }
        return Hud(l, rr, activeLeft(f, g, lit[0], lit[1]))
    }

    /**
     * على من الدور؟ اللعبة تعتم اسم اللاعب الآخر ونجمته وأرقام كراته إلى نحو الثلث. نقارن الجهتين بالنسبة بينهما لا بحد ثابت:
     * كل هاتف يصغّر الصورة بحدّة مختلفة، وكان الحد الثابت يفشل على بعضها فلا يُعرف صاحب الدور.
     */
    private fun activeLeft(f: RgbFrame, g: TableGeom, slotsL: Double, slotsR: Double): Boolean? {
        // متوسط أسطع البكسلات (بعد تنعيم 3×3) في لوحة الاسم
        fun name(sign: Int): Double {
            val v = ArrayList<Int>(400)
            var y = -96.4
            while (y <= -91.4) {
                var x = 48.0
                while (x <= 104.0) { val px = g.pxX(sign * x).roundToInt(); val py = g.pxY(y).roundToInt(); v.add(mean3(f, px, py)); x += 0.45 }
                y += 0.45
            }
            v.sortDescending()
            var s = 0; val n = 24; for (i in 0 until n) s += v[i + 2]
            return s.toDouble() / n
        }
        fun star(sign: Int): Double {
            var s = 0; var n = 0
            for (dy in -3..3) for (dx in -3..3) { val px = g.pxX(sign * (108.2 + dx * 0.55)).roundToInt(); val py = g.pxY(-94.2 + dy * 0.55).roundToInt(); if (px in 1 until f.w - 1 && py in 1 until f.h - 1) { val c = f.px[py * f.w + px]; s += max((c shr 16) and 255, max((c shr 8) and 255, c and 255)); n++ } }
            return if (n == 0) 0.0 else s.toDouble() / n
        }
        var vote = 0.0; var sure = 0
        fun add(a: Double, b: Double, w: Double) {
            if (a <= 0.0 || b <= 0.0) return
            val q = kotlin.math.ln((a + 8.0) / (b + 8.0))
            if (abs(q) > 0.3) { vote += w * (if (q > 0) 1 else -1); sure++ }
        }
        add(name(-1), name(1), 1.0); add(star(-1), star(1), 0.8); add(slotsL, slotsR, 1.0)
        return if (sure == 0 || abs(vote) < 0.7) null else vote > 0
    }

    /** أصغر قناة لونية بمتوسط 3×3 (بياض البكسل، بلا حدّة زائدة) */
    private fun mean3(f: RgbFrame, x: Int, y: Int): Int {
        if (x < 1 || y < 1 || x >= f.w - 1 || y >= f.h - 1) return 0
        var r = 0; var g = 0; var b = 0
        for (j in -1..1) for (i in -1..1) { val c = f.px[(y + j) * f.w + x + i]; r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255 }
        return min(r, min(g, b)) / 9
    }

    /** صف كرات لعبة 9 (أو 10) كرات أعلى الشاشة. n: عدد الكرات. remaining: الباقي منها على الطاولة */
    class Row(val n: Int, val remaining: List<Int>)

    /**
     * صف واحد في وسط أعلى الشاشة: الخانة رقم k لكرة k، وتفرغ حين تدخل. null = ليست لعبة 9 كرات (أو الصف مغطى).
     * كل خانة مملوءة يجب أن تكون بلون كرتها، وكرة الفوز (الأخيرة) باقية دائماً، فلا يُقرأ غيره صفاً بالخطأ.
     */
    fun readRow(f: RgbFrame, g: TableGeom): Row? {
        val r = SLOT_R * g.scale; val y = g.pxY(SLOT_Y)
        if (y - r < 0) return null
        for (n in intArrayOf(10, 9)) {
            val left = ArrayList<Int>(); var ok = true; var sum = 0.0
            for (k in 1..n) {
                val x = g.pxX((k - (n + 1) / 2.0) * ROW_STEP)
                val sl = slot(f, x, y, r)
                if (sl == null) { ok = false; break }
                if (sl.white <= 0.0) continue
                val c = when { k == 8 -> if (sl.black) 0.0 else 9.0; sl.black && k != 7 -> 9.0; k > 8 -> sl.cost[k - 8] + (if (sl.stripe) 0.0 else 1.5); else -> sl.cost[k] }
                if (c > 5.0) { ok = false; break }
                sum += c; left.add(k)
            }
            if (ok && left.isNotEmpty() && left.last() == n && sum / left.size < 3.2) return Row(n, left)
        }
        return null
    }

    /** علامات اللعبة الخضراء. pocket: الجيب المختار (-1 = لا قوس). bank: وسائد مضاءة، أي أن الارتداد إلزامي */
    class Marks(val pocket: Int, val bank: Boolean)

    private fun isGreen(c: Int): Boolean {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        return g > 140 && g - r > 80 && g - b > 80
    }

    /** القوس الأخضر حول الجيب المختار، والوسائد التي تضيئها اللعبة بالأخضر حين يكون الارتداد إلزامياً */
    fun readMarks(f: RgbFrame, g: TableGeom): Marks {
        fun at(x: Double, y: Double): Int {
            val px = g.pxX(x).roundToInt(); val py = g.pxY(y).roundToInt()
            return if (px in 0 until f.w && py in 0 until f.h) f.px[py * f.w + px] else 0
        }
        var pocket = -1; var bestN = 0.0
        for (p in 0 until 6) {
            val side = p == 1 || p == 4
            val sx = if (side) 0.0 else if (p == 0 || p == 5) -1.0 else 1.0; val sy = if (p < 3) -1.0 else 1.0
            // مركز القوس ونصف قطره (مقيسان من لقطات حقيقية)، ومن اتجاه خارج الطاولة إلى الجانبين
            val cx = 130.4 * sx; val cy = (if (side) 69.8 else 67.1) * sy; val rad = if (side) 6.35 else 7.6
            val out = kotlin.math.atan2(sy, sx); val span = if (side) 1.25 else 2.0
            var hit = 0; val n = 25
            for (i in 0 until n) {
                val a = out + span * (2.0 * i / (n - 1) - 1.0)
                if (isGreen(at(cx + rad * kotlin.math.cos(a), cy + rad * kotlin.math.sin(a)))) hit++
            }
            val q = hit.toDouble() / n
            if (q > bestN) { bestN = q; pocket = p }
        }
        if (bestN < 0.6) pocket = -1
        // الوسائد: شريط أخضر ساطع متصل عند حافة القماش. القماش الأخضر نفسه لا يخدعها: تُقارن بداخل الطاولة
        fun lit(x0: Double, y0: Double, x1: Double, y1: Double, nx: Double, ny: Double): Boolean {
            var on = 0; val n = 21
            for (i in 0 until n) {
                val u = i / (n - 1.0); val x = x0 + (x1 - x0) * u; val y = y0 + (y1 - y0) * u
                val c = at(x + nx, y + ny); val o = at(x - nx * 5, y - ny * 5)
                if (isGreen(c) && ((c shr 8) and 255) > 200 && !(isGreen(o) && ((o shr 8) and 255) > 185)) on++
            }
            return on >= n * 0.8
        }
        val k = 1.6
        val sides = listOf(
            lit(-105.0, -63.5, -16.0, -63.5, 0.0, -k) && lit(16.0, -63.5, 105.0, -63.5, 0.0, -k),
            lit(-105.0, 63.5, -16.0, 63.5, 0.0, k) && lit(16.0, 63.5, 105.0, 63.5, 0.0, k),
            lit(-127.0, -44.0, -127.0, 44.0, -k, 0.0), lit(127.0, -44.0, 127.0, 44.0, k, 0.0)
        ).count { it }
        return Marks(pocket, sides >= 2)
    }

    /**
     * اللعبة تطلب اختيار جيب قبل الضربة: حلقة بيضاء تنبض في الجيوب الستة، ولا عصا ولا خط تصويب حتى يُختار أحدها.
     * (الحلقة تخفت كل نبضة، فتكفي رؤيتها في بعض الصور.) يُسمح بغياب واحدة: قد تغطيها علامتنا على الجيب المقترح.
     */
    fun isChoosing(f: RgbFrame, g: TableGeom): Boolean {
        var seen = 0
        for (p in 0 until 6) {
            val side = p == 1 || p == 4
            val cx = if (side) 0.3 else if (p == 0 || p == 5) -130.2 else 130.2
            val cy = (if (side) 70.2 else 67.4) * (if (p < 3) -1 else 1)
            fun lum(x: Double, y: Double) = mean3(f, g.pxX(x).roundToInt(), g.pxY(y).roundToInt())
            var ring = 0; var low = 255; var out = 0
            for (k in 0 until 16) {
                val a = k * Math.PI / 8; val c = kotlin.math.cos(a); val s = kotlin.math.sin(a)
                val v = lum(cx + 3.45 * c, cy + 3.45 * s); ring += v; low = min(low, v)
                out += lum(cx + 5.7 * c, cy + 5.7 * s)
            }
            val r = ring / 16; val o = out / 16; val mid = lum(cx, cy)
            if (r - mid >= 32 && r - o >= 28 && low > max(mid, o) + 12) seen++
            else if (p - seen >= 1) return false
        }
        return seen >= 5
    }

    /**
     * إثبات فوري أنها طاولة تدريب:
     * SOLO: وحدك، ومعك الأزرار الزرقاء أعلى اليمين (تعديل، مشاركة، تنزيل). زر «إعادة محاولة الضربة» البرتقالي لا يُعتمد عليه.
     * NAMES: الاسمان «اللاعب الأول» و«اللاعب الثاني» معاً. يكفيان وحدهما، ولو ظهر شريط المباراة كله: ليسا اسمي لاعبين حقيقيين.
     * LOCAL: الصورتان الافتراضيتان بلا عملات ولا دردشة (لأي لغة للعبة).
     * OTHER: ليس فيها شريط المباراة الحقيقية (يقرره المحرك مع الوقت، انظر signs).
     */
    enum class Practice { NONE, SOLO, LOCAL, NAMES, OTHER }

    fun practice(f: RgbFrame, g: TableGeom): Practice = when {
        isSolo(f, g) -> Practice.SOLO
        isLocal(f, g) -> Practice.LOCAL
        areNames(f, g) -> Practice.NAMES
        else -> Practice.NONE
    }

    /**
     * عناصر شريط المباراة الحقيقية الظاهرة الآن. مكانها ثابت في كل الطاولات، ويتغير فيها الاسم والصورة والمبلغ فقط.
     * المباراة الحقيقية: خصم (RIVAL) ومعه واحد على الأقل من الباقي. لا تُشترط كلها معاً: من إعدادات اللعبة يمكن إطفاء الدردشة، وقد يغطي شيء أحدها.
     */
    const val COINS = 1; const val MUTE = 2; const val CHAT = 4; const val LIKE = 8; const val RIVAL = 16

    fun signs(f: RgbFrame, g: TableGeom): Int = onlineSigns(f, g) or (if (hasOpponent(f, g)) RIVAL else 0)

    fun isMatch(signs: Int): Boolean = signs and RIVAL != 0 && signs != RIVAL

    /** لون خلفية الشريط العلوي كما هو على هذه الشاشة، فلا يهم لون الطاولة ولا شكلها */
    private class Back(val f: RgbFrame, val g: TableGeom) {
        private val far = doubleArrayOf(-158.0, -152.0, -146.0, -140.0, 140.0, 146.0, 152.0, 158.0).map { at(f, g, it, -102.2) }.filter { it >= 0 }
        private val near = (0..110).map { at(f, g, -14.0 + it, -102.2) }.filter { it >= 0 }
        private fun mid(l: List<Int>, shift: Int) = l.map { (it shr shift) and 255 }.sorted()[l.size / 2]
        // طرفا الشاشة لا يغطيهما إشعار فوق وسط الشريط. شاشة أقصر بلا طرفين: وسط الشريط نفسه
        private val l = if (far.size >= 4) far else near
        val known = l.isNotEmpty()
        private val r = if (known) mid(l, 16) else 0
        private val q = if (known) mid(l, 8) else 0
        private val b = if (known) mid(l, 0) else 0
        fun has(x: Double, y: Double): Boolean { val c = at(f, g, x, y); return c >= 0 && abs(((c shr 16) and 255) - r) <= 16 && abs(((c shr 8) and 255) - q) <= 16 && abs((c and 255) - b) <= 16 }
        /** حصة الخلفية على خط من (x0، y0) إلى (x1، y1) */
        fun share(x0: Double, x1: Double, y0: Double, y1: Double): Double { var on = 0; for (i in 0..30) if (has(x0 + (x1 - x0) * i / 30, y0 + (y1 - y0) * i / 30)) on++; return on / 31.0 }
    }

    /** خانات كرات الخصم الظاهرة، ولو جزئياً. ما كان كله بلون الخلفية ليس خانة */
    private fun rivalSlots(f: RgbFrame, g: TableGeom, k: Back): Int {
        val r = SLOT_R * g.scale; val y = g.pxY(SLOT_Y); if (y - r < 0) return 0
        val d = SLOT_R * 0.75
        return (0 until 7).count {
            val u = SLOT_X - SLOT_STEP * it; val x = g.pxX(u)
            x - r >= 0 && x + r < f.w && !(k.has(u, SLOT_Y) && k.has(u - d, SLOT_Y) && k.has(u + d, SLOT_Y) && k.has(u, SLOT_Y - d) && k.has(u, SLOT_Y + d)) && slot(f, x, y, r) != null
        }
    }

    /** إطار صورة الخصم في مكانه الثابت (أضلاعه الأربعة، وحوله خلفية)، أو خانات كراته. موجود في كل لعب ضد شخص: عادي أو حدث أو صديق */
    fun hasOpponent(f: RgbFrame, g: TableGeom): Boolean {
        val k = Back(f, g); if (!k.known) return false
        if (rivalSlots(f, g, k) >= 5) return true
        fun side(inner: Double, outer: Double) = inner <= 0.4 && outer >= 0.6
        var n = 0
        if (side(k.share(20.0, 39.0, -104.5, -104.5), k.share(20.0, 39.0, -106.3, -106.3))) n++
        if (side(k.share(20.0, 39.0, -81.0, -81.0), k.share(20.0, 39.0, -79.2, -79.2))) n++
        if (side(k.share(17.9, 17.9, -102.0, -84.0), k.share(15.6, 15.6, -102.0, -84.0))) n++
        if (side(k.share(41.4, 41.4, -102.0, -84.0), k.share(43.9, 43.9, -102.0, -84.0))) n++
        return n >= 3
    }

    // شعار «Lucky Shot» وسط الأعلى (سطوعه): a الأغمق
    private val luckyLogo = arrayOf(
        "ddddddddddddddddddddddddddddddd", "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeee", "ilmmiglmmmffimmmmihmmmkglmmmmmm",
        "lfggljfggdklgfjjfipegghmegohggf", "kijkjlejjepemjjkjndgjjegnkmekjk", "kotsjlettgdtstnotsgittarstghctt",
        "krzxjlezzgmzzkbckecjzzpzzkengoz", "kputjleuugquvcmnekojuuuuscmhmbs", "kklljlellfllmdkknonhlllllinghif",
        "cijjeghiichjjlfeljggjjhkjjdkgle", "idtttttttbbpttttttnjttaettugjig", "janzzyrhinpngogvzuejzzcbkzzjljg",
        "dpddcpwsrrssrwrkecpeddhstdddgjh", "jlngvrsqsvvtrzrnkmkljarrvlhingm", "ffmnttyjdcusvvtkhomiktsusvmhfef",
        "demntvuwwqmpdtuwwdsvuxxuvhhiedd", "dejhnvvttuuvguvutqtutvtuuvumfdd", "ddgnqwsrsztutvtvtvststptsskledd",
        "ddfmvrsssstrktrrutuvujgktohgedd", "ddekemsuvupgmgeifeiiknjmlmheddd", "ddeflligggkmijmikkihgfffgfedddd",
        "dddeefggggffeeeeeeeeeddddeddddd", "ddddddddddddddddddddddddddddddd", "ddddddddddddddddddddddddddddddd",
        "dddddddddddddddcddddddcddddddcd"
    )

    /** «Lucky Shot»: المطلوب فيها إيقاف كرة على هدف لا إدخالها، فالتسديد التلقائي يضيع المحاولة */
    fun isLuckyShot(f: RgbFrame, g: TableGeom): Boolean = likeShape(f, g, -15.0, -104.0, 1.0, luckyLogo) >= 0.5

    // شكل الاسمين كما تكتبهما اللعبة (متوسط تسجيلات كثيرة، مضيئاً ومعتماً): a الأغمق
    private val nameOne = arrayOf(
        "jjjjjjjjjjjjjjjjjjjjjjjjjjjjjjjiiiihon", "ihhhhhhhhhhhhhhhhhhhhhhhhiijjjjjiiihon", "eeeeeeeeeeeeeefhefhfegieeeefijjiiiihon",
        "cccccccccbbcccgqbdnfcjsbbbbchiiiiiihon", "cccbbbbbbdcbbcjvbcqfbkwbbbabgiiiiiihon", "cccccccccvqfcclxccogcktbbbaafiiiiiihon",
        "dddeffdcdrxpednxccohcktbbbaafiiiiiihnn", "ddeqvtiddfnvkeoxdcnicktcbbaafiiiiiihnn", "ddmnhggddddkrjstdcljdktcbbaafiiijjihmn",
        "edonfdegeddemrrredkkdktcbbaafiijjiihmm", "jhowqmprjdefnxnpjgnjdjscbbaafiiijjihmm", "vvwzywsmgjnsvofkuvtgdhpbbbaagijjjjiimm",
        "effeedcbbdeedcccefdbbdebbbaagijjjjiilm", "fffffffffeeddeeeeeeeeeeeeeccgjjjjjiilm", "hhhhhhhhhgggggggggggggggggefhjjjjjihlm",
        "iiiiiiiiiihhhhiiiiiiijiiiiiiijjjjjihkm", "jjjjjjjjjiiiihhhhiiijkkjjjjjjjjjjjjhkm", "jjjjjjjjihhggfeeeefgijjjjjjjjjjjjjjikm"
    )
    private val nameTwo = arrayOf(
        "lhhiiiiiiiijjjjjjjjjjjjjjjjjjjjjjjjjjj", "lhhiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiiii", "lhhiiiiihfdeddeeeeeeeeeeeeefifeeeeefgi",
        "lhhiiiiihdcbaabbbbbbbbbcedcgqgcccccckq", "lhhiiiiigcbaaabbbbbbbbbdrldhuhbceeccmt", "lhhiiiihgcbbbbcccccccccdnidgtidfpofdjt",
        "lhhiiiihgcbbbbcdddddddddfgegsjeolomdit", "lhhiiiihgcbbbbddddddddddhohgsjesljidht", "khiiiiiigcbbbcddddddddddivlfqkdddffdfr",
        "khiiiiiigcbbbcdddcccddddgtnfplddelhdfr", "khiiiiiigcbbbbcddccdggghjsmeoohhlulgjs", "jhiiiiiigcbbbbedccchuvvwuqhdktvvvvwwvr",
        "jhiiiiiigccbbbmgcccekwpgeccbcdfeedfgfc", "jhiiiiiihedeeerlffeffpqgeeeeeeeeeeeeee", "jhiiiiiiigfgggtvmijkotnhgggggggggggggg",
        "jhiiiiiiiiihhhktzzywsjhhhhhhiiiiiiiiii", "jhiiiijiiiiiiiikmnmkihhhhhiiiiiiiijjjj", "jiiijjjjjjjjjjiiihgfeefffghiijjjjjjjjj"
    )

    /** تشابه مكان الاسم مع شكله المعروف (‎-1 إلى 1)، أياً كان سطوعه: الاسم يعتم في دور الآخر */
    private fun likeName(f: RgbFrame, g: TableGeom, x0: Double, shape: Array<String>): Double = likeShape(f, g, x0, -98.0, 0.5, shape)

    private fun likeShape(f: RgbFrame, g: TableGeom, x0: Double, y0: Double, step: Double, shape: Array<String>): Double {
        val n = shape.size * shape[0].length; val v = DoubleArray(n); val w = DoubleArray(n); var k = 0
        for (r in shape.indices) for (c in shape[0].indices) {
            val px = g.cx + (x0 + c * step) * g.scale; val py = g.cy + (y0 + r * step) * g.scale
            val ix = px.roundToInt(); val iy = py.roundToInt()
            if (ix < 1 || iy < 1 || ix >= f.w - 1 || iy >= f.h - 1) return 0.0
            var a = 0; var b = 0; var d = 0
            for (dy in -1..1) for (dx in -1..1) { val p = f.px[(iy + dy) * f.w + ix + dx]; a += (p shr 16) and 255; b += (p shr 8) and 255; d += p and 255 }
            v[k] = max(a, max(b, d)) / 9.0; w[k] = (shape[r][c] - 'a').toDouble(); k++
        }
        val mv = v.average(); val mw = w.average(); var vw = 0.0; var vv = 0.0; var ww = 0.0
        for (i in 0 until n) { val p = v[i] - mv; val q = w[i] - mw; vw += p * q; vv += p * p; ww += q * q }
        return if (vv < n * 4.0) 0.0 else vw / sqrt(vv * ww)
    }

    /** الاسمان معاً. أسماء اللاعبين الحقيقيين في 11 تسجيل مباراة لم تتجاوز 0.4 للاسمين معاً */
    fun areNames(f: RgbFrame, g: TableGeom): Boolean = likeName(f, g, -60.0, nameOne) >= 0.62 && likeName(f, g, 42.0, nameTwo) >= 0.62

    private fun at(f: RgbFrame, g: TableGeom, x: Double, y: Double): Int {
        val px = g.pxX(x).roundToInt(); val py = g.pxY(y).roundToInt()
        return if (px in 0 until f.w && py in 0 until f.h) f.px[py * f.w + px] else -1
    }

    private fun buttonBlue(c: Int): Boolean {
        val r = (c shr 16) and 255; val q = (c shr 8) and 255; val b = c and 255
        return c >= 0 && b > 130 && b - r > 100 && b - q > 55 && q > r
    }

    /** ثلاثة أزرار زرقاء متجاورة بعرضها وفراغاتها المعروفة، أينما كانت في النصف الأيمن من الشريط */
    fun isSolo(f: RgbFrame, g: TableGeom): Boolean {
        val y0 = -98.0; val y1 = -87.2; val step = 0.4; val n = 400
        // مقاطع زرقاء على السطر العلوي للأزرار (فوق النص والرسوم)
        val from = ArrayList<Double>(); val to = ArrayList<Double>()
        var start = Double.NaN; var end = 0.0
        for (i in 0..n) {
            val x = i * step
            if (i < n && buttonBlue(at(f, g, x, y0))) { if (start.isNaN()) start = x; end = x }
            else if (!start.isNaN() && (i == n || x - end > 1.6)) { from.add(start); to.add(end); start = Double.NaN }
        }
        fun dark(x: Double, y: Double): Boolean { val c = at(f, g, x, y); return c >= 0 && max((c shr 16) and 255, max((c shr 8) and 255, c and 255)) <= 110 }
        for (i in 0..from.size - 3) {
            // «تعديل» عريض (قد يختلف عرضه مع لغة اللعبة)، ثم زران متساويان
            if (to[i] - from[i] !in 22.0..45.0 || to[i + 1] - from[i + 1] !in 12.5..17.5 || to[i + 2] - from[i + 2] !in 12.5..17.5) continue
            if (from[i + 1] - to[i] !in 3.0..7.5 || from[i + 2] - to[i + 1] !in 3.0..7.5) continue
            var on = 0; var all = 0
            for (k in i..i + 2) for (j in 0..12) { all++; if (buttonBlue(at(f, g, from[k] + 1.0 + (to[k] - from[k] - 2.0) * j / 12.0, y1))) on++ }
            if (on < all * 0.8) continue
            // الفراغ بين الأزرار داكن: أزرار منفصلة لا شريط واحد
            if (dark((to[i] + from[i + 1]) / 2, -92.8) && dark((to[i + 1] + from[i + 2]) / 2, -92.8)) return true
        }
        return soloUnderCue(f, g)
    }

    /**
     * العصا تمر فوق الأزرار نفسها (التصويب نحو الأسفل من أعلى اليمين): كان الزر يُقرأ قطعتين فلا تُعرف الطاولة، ويثبت التسديد.
     * القياس بالمواضع المعروفة: زران متساويان بينهما فراغ، وقبلهما «تعديل» العريض. يُقبل أن يُغطى جزء من زر واحد وفراغ واحد فقط.
     */
    private fun soloUnderCue(f: RgbFrame, g: TableGeom): Boolean {
        fun blue(x: Double) = (if (buttonBlue(at(f, g, x, -98.0))) 1 else 0) + (if (buttonBlue(at(f, g, x, -87.2))) 1 else 0)
        fun dark(x: Double, y: Double): Boolean { val c = at(f, g, x, y); return c >= 0 && max((c shr 16) and 255, max((c shr 8) and 255, c and 255)) <= 110 }
        fun fill(x0: Double, x1: Double, n: Int): Double { var on = 0; for (i in 0..n) on += blue(x0 + (x1 - x0) * i / n); return on / (2.0 * (n + 1)) }
        // الفراغ بين زرين: لا أزرق على السطرين، وداكن في الوسط
        fun gap(x: Double): Boolean {
            for (d in doubleArrayOf(-0.8, 0.0, 0.8)) if (blue(x + d) > 0) return false
            return dark(x, -95.5) && dark(x, -92.8) && dark(x, -90.0)
        }
        var l = 50.0
        while (l < 125.0) {
            l += 0.4
            // l: الحافة اليسرى للزر الأوسط
            if (blue(l + 1.2) == 0 && blue(l + 14.3) == 0) continue
            val fills = doubleArrayOf(fill(l - 5.05 - 21.0, l - 5.05 - 1.2, 24), fill(l + 1.2, l + 14.3, 16), fill(l + 21.8, l + 34.9, 16))
            fills.sort()
            if (fills[0] < 0.45 || fills[1] < 0.93) continue
            val gaps = (if (gap(l - 2.5)) 1 else 0) + (if (gap(l + 18.05)) 1 else 0) + (if (gap(l + 38.6)) 1 else 0)
            if (gaps >= 2 && (gaps == 3 || fills[0] >= 0.93)) return true
        }
        return false
    }

    /** ما لا يظهر إلا في اللعب على الإنترنت: الرهان الذهبي، زر كتم الخصم، فقاعة دردشتي، زر الإعجاب */
    private fun onlineSigns(f: RgbFrame, g: TableGeom): Int {
        fun share(x0: Double, x1: Double, y0: Double, y1: Double, test: (Int, Int, Int) -> Boolean): Double {
            var on = 0
            for (i in 0..15) for (j in 0..15) {
                val c = at(f, g, x0 + (x1 - x0) * i / 15.0, y0 + (y1 - y0) * j / 15.0); if (c < 0) continue
                if (test((c shr 16) and 255, (c shr 8) and 255, c and 255)) on++
            }
            return on / 256.0
        }
        val gold = { r: Int, q: Int, b: Int -> r > 160 && q > 110 && b < 95 }
        var m = 0
        // (زر «إعادة محاولة الضربة» البرتقالي في طاولة التدريب يبدأ بعد 4.9)
        if (share(-10.4, 3.6, -102.4, -82.4, gold) >= 0.09) m = m or COINS
        if (share(88.0, 95.9, -105.9, -100.6) { r, q, b -> min(r, min(q, b)) > 160 } >= 0.15) m = m or MUTE
        if (share(-95.2, -87.8, -105.9, -100.6, gold) >= 0.3) m = m or CHAT
        // إبهام أصفر على أزرق
        if (share(117.0, 129.0, -104.5, -92.5, gold) >= 0.12 && share(117.0, 129.0, -104.5, -92.5) { r, q, b -> b > 150 && b - r > 80 && b - q > 40 } >= 0.25) m = m or LIKE
        return m
    }

    fun isOnline(f: RgbFrame, g: TableGeom): Boolean = onlineSigns(f, g) != 0

    // الصورة الافتراضية (ظل رأس أزرق وعلامة استفهام): L فاتح، D ظل، . حافة أو علامة الاستفهام
    private val silhouette = arrayOf(
        "LL.DDDDDD..LL", "LLDDDDDDDD.LL", "LLDDDDDDDDDLL", "L.DDDDDDDDDLL", "LLDDDDDDDDDLL", "L.DDDDDDDDDLL", "LL.DDDDDDD.LL",
        "LLL.DDDDD.LLL", "LLLL.DDD.LLLL", "LLLL.DDD.LLLL", "LLLLD...DLLLL", "LLLLD...DLLLL", "LLLLD...DLLLL"
    )

    private fun isGuest(f: RgbFrame, g: TableGeom, cx: Double): Boolean {
        var light = 0; var lightAll = 0; var shade = 0; var shadeAll = 0
        for (r in silhouette.indices) for (k in 0..12) {
            val t = silhouette[r][k]; if (t == '.') continue
            val c = at(f, g, cx + (k - 6) * 1.306, -92.59 + (r - 6) * 1.306); if (c < 0) return false
            val rd = (c shr 16) and 255; val gr = (c shr 8) and 255; val b = c and 255
            if (t == 'L') { lightAll++; if (b > 215 && gr in 145..235 && rd in 35..180 && b - rd > 75) light++ }
            else { shadeAll++; if (rd < 45 && gr in 100..150 && b in 165..228) shade++ }
        }
        // هامش لعصا تمر فوق الصورة. صور اللاعبين الأخرى لا تبلغ 5%
        return light >= lightAll * 0.5 && shade >= shadeAll * 0.5
    }

    /**
     * لاعبان على الهاتف نفسه بلا إنترنت. أربعة شروط معاً: صورتا اللاعبين كلتاهما الصورة الافتراضية، ولا رهان بالعملات بينهما،
     * ولا فقاعة دردشة، ولا زر كتم الخصم. المباراة على الإنترنت فيها دائماً رهان ودردشة.
     */
    private fun isLocal(f: RgbFrame, g: TableGeom): Boolean {
        if (!isGuest(f, g, -29.5) || !isGuest(f, g, 29.7)) return false
        fun share(x0: Double, x1: Double, y0: Double, y1: Double, test: (Int, Int, Int) -> Boolean): Double {
            var on = 0
            for (i in 0..15) for (j in 0..15) {
                val c = at(f, g, x0 + (x1 - x0) * i / 15.0, y0 + (y1 - y0) * j / 15.0); if (c < 0) return 1.0
                if (test((c shr 16) and 255, (c shr 8) and 255, c and 255)) on++
            }
            return on / 256.0
        }
        val gold = { r: Int, q: Int, b: Int -> r > 160 && q > 110 && b < 95 }
        return share(-10.4, 10.6, -102.4, -82.4, gold) < 0.09 &&
            share(-95.2, -87.8, -105.9, -100.6, gold) < 0.15 &&
            share(88.0, 95.9, -105.9, -100.6) { r, q, b -> min(r, min(q, b)) > 160 } < 0.15
    }

    /**
     * الباقي من وقت الدور (0–1)، أو NaN إن لم يظهر مؤقت. إطار مضيء حول صورة صاحب الدور (أخضر ثم برتقالي، ويومض بالأبيض)، ينقص من منتصف
     * أعلاه مع عقارب الساعة. فالباقي متصل دائماً بمنتصف الأعلى من جهة اليسار.
     */
    fun timeLeft(f: RgbFrame, g: TableGeom): Double {
        var best = Double.NaN
        for (cx in doubleArrayOf(-29.5, 29.7)) {
            val n = 80; val h = 9.9; val cy = -92.45
            var total = 0; val lit = BooleanArray(n)
            for (i in 0 until n) {
                // المحيط كله 8h من منتصف الأعلى: يساراً، ثم نزولاً، ثم يميناً، ثم صعوداً
                val d = (i + 0.5) / n * 8.0
                val x: Double; val y: Double
                if (d < 1) { x = -d; y = -1.0 } else if (d < 3) { x = -1.0; y = d - 2 } else if (d < 5) { x = d - 4; y = 1.0 } else if (d < 7) { x = 1.0; y = 6 - d } else { x = 8 - d; y = -1.0 }
                val c = at(f, g, cx + x * h, cy + y * h)
                if (c < 0) return Double.NaN
                val r = (c shr 16) and 255; val q = (c shr 8) and 255; val b = c and 255
                // مضيء: أخضر أو برتقالي أو أبيض. الصورة الافتراضية زرقاء فاتحة، والجزء المنتهي كحلي داكن
                lit[i] = r >= 200 || (q >= 180 && b < 120)
                if (lit[i]) total++
            }
            if (total < 1) continue
            // أفضل موضع نهاية: قبله مضيء وبعده مظلم. (عصا تمر فوق الإطار تغطي جزءاً صغيراً منه)
            var on = 0; var top = -1; var end = 0
            for (m in 0..n) { val fit = on + (n - m) - (total - on); if (fit > top) { top = fit; end = m }; if (m < n && lit[m]) on++ }
            if (top < n * 0.86 || end == 0) continue
            val v = end.toDouble() / n
            if (best.isNaN() || v > best) best = v
        }
        return best
    }

    /** خانة: بياض رقمها (0 = فارغة)، اختلافها عن كل لون 1–7، وهل هي مخططة أو تشبه السوداء */
    private class Slot(val white: Double, val cost: DoubleArray, val stripe: Boolean, val black: Boolean)

    private val EMPTY_SLOT = Slot(0.0, DoubleArray(8), false, false)

    /** قراءة خانة واحدة، أو null إن لم تكن خانة (طاولة التدريب، أو مرّت العصا فوقها) */
    private fun slot(f: RgbFrame, x: Double, y: Double, r: Double): Slot? {
        fun mean(dx: Double, dy: Double, rad: Double): IntArray {
            var a = 0; var b = 0; var c = 0; var n = 0
            val rr = max(1, (rad * r).roundToInt()); val xx = (x + dx * r).roundToInt(); val yy = (y + dy * r).roundToInt()
            for (j in -rr..rr) for (i in -rr..rr) {
                if (i * i + j * j > rr * rr || xx + i !in 0 until f.w || yy + j !in 0 until f.h) continue
                val p = f.px[(yy + j) * f.w + xx + i]; a += (p shr 16) and 255; b += (p shr 8) and 255; c += p and 255; n++
            }
            return if (n == 0) intArrayOf(0, 0, 0) else intArrayOf(a / n, b / n, c / n)
        }
        fun mx(p: IntArray) = max(p[0], max(p[1], p[2]))
        fun mn(p: IntArray) = min(p[0], min(p[1], p[2]))
        // أبيض دائرة الرقم: أسطع موضع قليل التشبع قرب المركز، بمتوسط 3×3 (حدّة التصغير تختلف من هاتف إلى آخر)
        var wc = 0.0
        val rc = (r * 0.42).roundToInt()
        for (j in -rc..rc) for (i in -rc..rc) {
            val m = mean(i / r, j / r, 1.0 / r); val a = mx(m); val b = mn(m)
            if (a - b < a * 0.3) wc = max(wc, b.toDouble())
        }
        val body = listOf(mean(-0.68, 0.0, 0.14), mean(0.68, 0.0, 0.14), mean(-0.6, 0.3, 0.14), mean(0.6, 0.3, 0.14))
        val bodyMax = body.maxOf { mx(it) }
        if (wc < 55) {
            if (bodyMax >= 80) return null
            // الخانة الفارغة دائرة أعتم مما حولها بإطار أفتح. خلفية الشاشة الملساء (لا خانات) ليست خانة فارغة
            var rim = 0
            for (k in 0 until 16) { val a = k * Math.PI / 8; rim += mx(mean(1.16 * kotlin.math.cos(a), 1.16 * kotlin.math.sin(a), 0.05)) }
            return if (bodyMax < rim / 16.0 * 0.78) EMPTY_SLOT else null
        }
        val gain = 235.0 / wc
        val l = look2(body)
        // العنابي (7) داكن أيضاً لكنه مشبع اللون، والسوداء بلا لون
        val round = body + listOf(mean(-0.5, -0.5, 0.12), mean(0.5, -0.5, 0.12), mean(-0.5, 0.52, 0.12), mean(0.5, 0.52, 0.12))
        val black = round.count { val v = mx(it) * gain; v < 62 || (v < 100 && (mx(it) - mn(it) < mx(it) * 0.45 || mx(it) - mn(it) < 14)) } >= 6
        // المخططة بيضاء أعلاها وأسفلها، والسادة ملوّنة
        val caps = listOf(mean(0.0, -0.76, 0.1), mean(0.0, 0.74, 0.1)).count { mx(it) - mn(it) < mx(it) * 0.42 && mx(it) * gain > 110 }
        return Slot(wc, DoubleArray(8) { if (it == 0) 99.0 else colorCost(l, it, gain) }, caps >= 1, black)
    }

    private fun look2(ps: List<IntArray>): Look {
        val p = ps.sortedByDescending { max(it[0], max(it[1], it[2])) - min(it[0], min(it[1], it[2])) }.first()
        val mx = max(p[0], max(p[1], p[2])); val mn = min(p[0], min(p[1], p[2])); val d = max(1, mx - mn).toDouble()
        var h = when (mx) { p[0] -> 60.0 * ((p[1] - p[2]) / d); p[1] -> 60.0 * ((p[2] - p[0]) / d) + 120.0; else -> 60.0 * ((p[0] - p[1]) / d) + 240.0 }
        if (h < 0) h += 360.0
        return Look(h, d * 255 / max(1, mx), mx.toDouble(), 0.0, 0.0)
    }

    /**
     * رقم كل كرة على الطاولة (0 = البيضاء، -1 = غير معروف). remaining: الأرقام الباقية من الخانات (null = كل الأرقام ممكنة).
     * المطابقة شاملة: كل رقم لكرة واحدة، بأقل مجموع اختلافات (لون + بياض الكرات المخططة).
     */
    fun identify(f: RgbFrame, g: TableGeom, balls: List<SeenBall>, cue: Int, remaining: List<Int>?): IntArray {
        return match(balls.indices.map { if (it == cue) null else costs(f, g, balls[it]) }, cue, remaining)
    }

    /** اختلاف كرة واحدة عن كل رقم 1–15 (الخانة 0 لا تُستخدم) */
    fun costs(f: RgbFrame, g: TableGeom, b: SeenBall): DoubleArray {
        val l = look(f, b.x, b.y, g.ballR * 0.86)
        val s = striped(f, b.x, b.y, g.ballR)
        return DoubleArray(16) { if (it == 0) 99.0 else ballCost(l, it, s) }
    }

    /**
     * سادة أم مخططة؟ موجب = مخططة. نسبة البياض وحدها تخلط بينهما (دائرة الرقم في السادة بيضاء أيضاً، فكانت 10 تُقرأ 2). الفرق الحقيقي:
     * المخططة لها طرفان أبيضان متقابلان بلا رقم داخلهما، والسادة لها دائرة واحدة صغيرة داخلها رقم أسود.
     * الأوزان من 115 كرة على 17 طاولة وتسجيلاً.
     */
    fun striped(f: RgbFrame, x: Double, y: Double, ballR: Double): Double {
        val h = ballR.toInt() + 2; val n = 2 * h + 1; val ix = x.roundToInt(); val iy = y.roundToInt()
        if (ix - h < 0 || iy - h < 0 || ix + h >= f.w || iy + h >= f.h) return 0.0
        val white = BooleanArray(n * n); val dark = BooleanArray(n * n); val dist = DoubleArray(n * n)
        val sect = 24; val rimAll = IntArray(sect); val rimOn = IntArray(sect)
        var disc = 0; var on = 0
        for (j in 0 until n) for (i in 0 until n) {
            val c = f.px[(iy - h + j) * f.w + ix - h + i]; val k = j * n + i
            val r = (c shr 16) and 255; val q = (c shr 8) and 255; val b = c and 255
            val mx = max(r, max(q, b)); val mn = min(r, min(q, b))
            val dx = ix - h + i - x; val dy = iy - h + j - y; val d = kotlin.math.hypot(dx, dy) / ballR
            dist[k] = d
            val w = mn >= 150 && (mx - mn) * 255 < 70 * mx
            white[k] = w && d < 0.95
            dark[k] = mx < 115 && mx - mn < 50 && d < 0.86
            if (d < 0.9) { disc++; if (w) on++ }
            if (d > 0.84 && d < 0.94) { val z = (((kotlin.math.atan2(dy, dx) + Math.PI) / (2 * Math.PI) * sect).toInt()).coerceIn(0, sect - 1); rimAll[z]++; if (w) rimOn[z]++ }
        }
        if (disc == 0) return 0.0
        val share = on.toDouble() / disc
        // أكبر دائرة بيضاء خالصة: أبعد بكسل أبيض عن أي بكسل غير أبيض
        val far = IntArray(n * n)
        for (j in 0 until n) for (i in 0 until n) { val k = j * n + i; if (white[k]) far[k] = if (i == 0 || j == 0 || i == n - 1 || j == n - 1) 5 else min(min(far[k - 1], far[k - n]) + 5, min(far[k - n - 1], far[k - n + 1]) + 7) }
        var most = 0
        for (j in n - 1 downTo 0) for (i in n - 1 downTo 0) { val k = j * n + i; if (white[k]) { if (i < n - 1 && j < n - 1 && i > 0) far[k] = min(far[k], min(min(far[k + 1], far[k + n]) + 5, min(far[k + n + 1], far[k + n - 1]) + 7)); most = max(most, far[k]) } }
        val hole = most / 5.0 / ballR
        // بياض عند الحافة في جهتين متقابلتين
        fun rim(z: Int) = rimOn[(z + sect) % sect].toDouble() / max(1, rimAll[(z + sect) % sect])
        var facing = 0.0
        for (z in 0 until sect) facing = max(facing, min(rim(z), max(rim(z + 11), max(rim(z + 12), rim(z + 13)))))
        // سواد الرقم: بكسلات داكنة محاطة بالبياض (توسيع ثم تضييق)
        val m = max(1, (ballR * 0.17).roundToInt())
        fun spread(a: BooleanArray, to: Boolean): BooleanArray {
            val t = BooleanArray(n * n); val o = BooleanArray(n * n)
            for (j in 0 until n) for (i in 0 until n) { var v = !to; for (e in -m..m) { val u = i + e; if (u in 0 until n && a[j * n + u] == to) { v = to; break } }; t[j * n + i] = v }
            for (j in 0 until n) for (i in 0 until n) { var v = !to; for (e in -m..m) { val u = j + e; if (u in 0 until n && t[u * n + i] == to) { v = to; break } }; o[j * n + i] = v }
            return o
        }
        val full = spread(spread(white, true), false)
        var digit = 0; for (k in full.indices) if (full[k] && dark[k]) digit++
        val ink = digit.toDouble() / disc
        var s = (hole - 0.255) * (if (hole > 0.255) 14.0 else 4.0) + min(facing, 0.5) * 8.0
        if (share > 0.34) s += (share - 0.34) * 12.0 else if (share < 0.105) s += (share - 0.105) * 20.0
        if (share < 0.36) s -= min(ink, 0.04) * 25.0
        return s
    }

    /** المطابقة من اختلافات محسوبة (متوسط عدة قراءات مثلاً). null = لم تُقرأ الكرة بعد */
    fun match(costs: List<DoubleArray?>, cue: Int, remaining: List<Int>?): IntArray {
        val out = IntArray(costs.size) { -1 }
        if (cue in out.indices) out[cue] = 0
        val idx = costs.indices.filter { it != cue }
        val ids = remaining ?: (1..15).toList()
        if (idx.isEmpty() || ids.isEmpty()) return out
        val big = 60.0
        val n = max(idx.size, ids.size)
        val cost = Array(n) { a -> DoubleArray(n) { b -> if (a < idx.size && b < ids.size) costs[idx[a]]?.get(ids[b]) ?: 5.0 else big } }
        val m = assign(cost)
        for (a in idx.indices) { val b = m[a]; if (b in ids.indices && cost[a][b] < 9.0) out[idx[a]] = ids[b] }
        return out
    }

    /** اختلاف كرة عن رقم: لونها، وهل هي مخططة (انظر striped) */
    fun ballCost(l: Look, id: Int, striped: Double): Double {
        if (id == 8) return if (l.v <= 0.0 || l.dark > 0.45) l.white * 2.0 else 3.0 + (1.0 - l.dark) * 6.0
        val stripe = id > 8
        val k = if (stripe) id - 8 else id
        var c = if (l.v <= 0.0) 6.0 + (if (l.dark > 0.45) 4.0 else 0.0) else min(8.0, colorCost(l, k, 1.0))
        c += min(6.0, max(0.0, 0.8 + (if (stripe) -striped else striped)) * 1.8)
        return c
    }

    /** أقل تكلفة لمطابقة كاملة (الطريقة المجرية، n صغير) */
    private fun assign(a: Array<DoubleArray>): IntArray {
        val n = a.size
        val u = DoubleArray(n + 1); val v = DoubleArray(n + 1); val p = IntArray(n + 1); val way = IntArray(n + 1)
        for (i in 1..n) {
            p[0] = i
            var j0 = 0
            val minv = DoubleArray(n + 1) { Double.MAX_VALUE }
            val used = BooleanArray(n + 1)
            do {
                used[j0] = true
                val i0 = p[j0]; var delta = Double.MAX_VALUE; var j1 = 0
                for (j in 1..n) if (!used[j]) {
                    val cur = a[i0 - 1][j - 1] - u[i0] - v[j]
                    if (cur < minv[j]) { minv[j] = cur; way[j] = j0 }
                    if (minv[j] < delta) { delta = minv[j]; j1 = j }
                }
                for (j in 0..n) if (used[j]) { u[p[j]] += delta; v[j] -= delta } else minv[j] -= delta
                j0 = j1
            } while (p[j0] != 0)
            do { val j1 = way[j0]; p[j0] = p[j1]; j0 = j1 } while (j0 != 0)
        }
        val res = IntArray(n)
        for (j in 1..n) if (p[j] > 0) res[p[j] - 1] = j - 1
        return res
    }
}

package com.example.poolaim

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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

    /** left/right: أرقام الكرات الباقية لكل لاعب. leftActive: الدور على الأيسر (null = غير واضح) */
    class Hud(val left: List<Int>, val right: List<Int>, val leftActive: Boolean?) {
        private val mine: List<Int>? get() = when (leftActive) { true -> left; false -> right; null -> null }

        /** مجموعة صاحب الدور. لا كرات عند الطرفين = الطاولة مفتوحة */
        val group: Group? get() {
            if (left.isEmpty() && right.isEmpty()) return Group.OPEN
            val m = mine ?: return null
            if (m.isEmpty()) {
                // خاناته فارغة وخانات خصمه مملوءة: أدخل كل كراته
                return Group.BLACK
            }
            return when {
                m.all { it == 8 } -> Group.BLACK
                m.first { it != 8 } < 8 -> Group.SOLID
                else -> Group.STRIPE
            }
        }

        /** كل ما بقي على الطاولة عدا البيضاء، أو null إن كانت الطاولة مفتوحة (الخانات فارغة) */
        val remaining: List<Int>? get() = if (left.isEmpty() && right.isEmpty()) null else (left + right + 8).distinct().sorted()
    }

    /** ملامح لون كرة: تدرج اللون (0–359)، التشبع، السطوع، ونسبة الأبيض */
    class Look(val hue: Double, val sat: Double, val v: Double, val white: Double, val dark: Double)

    // خانات اللاعبين (وحدات الطاولة من مركزها): الأولى عند طرف اللوحة، والمسافة بين الخانات ثابتة
    private const val SLOT_X = 126.5
    private const val SLOT_STEP = 12.34
    private const val SLOT_Y = -84.3
    private const val SLOT_R = 4.3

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
     * خانات اللاعبين أعلى الشاشة، أو null إن لم تكن ظاهرة (طاولة التدريب: لا خانات، أو الشاشة مغطاة).
     */
    fun readHud(f: RgbFrame, g: TableGeom): Hud? {
        val r = SLOT_R * g.scale
        val y = g.pxY(SLOT_Y)
        if (y - r < 0) return null
        fun side(sign: Int): Pair<List<Int>, Double>? {
            val filled = ArrayList<Slot>()
            for (k in 0 until 7) {
                val x = g.pxX(sign * (SLOT_X - SLOT_STEP * k))
                if (x - r < 0 || x + r >= f.w) return null
                val sl = slot(f, x, y, r) ?: return null
                if (sl.white > 0.0) filled.add(sl)
            }
            if (filled.isEmpty()) return Pair(emptyList(), 0.0)
            val bright = filled.maxOf { it.white }
            // السوداء تظهر وحدها فقط (بعد إدخال كل كرات اللاعب)
            if (filled.size == 1 && filled[0].black) return Pair(listOf(8), bright)
            // الكرات من مجموعة واحدة ومرتبة تصاعدياً من طرف اللوحة: نختار الترتيب الأقل اختلافاً، فلا يفسده لون واحد معتم
            val stripe = filled.count { it.stripe } * 2 > filled.size
            val n = filled.size
            val best = Array(n + 1) { DoubleArray(8) { 1e9 } }; val from = Array(n + 1) { IntArray(8) }
            best[0][0] = 0.0
            for (i in 1..n) for (c in i..7) for (q in 0 until c) {
                val t = best[i - 1][q] + min(4.0, filled[i - 1].cost[c])
                if (t < best[i][c]) { best[i][c] = t; from[i][c] = q }
            }
            var c = (1..7).minByOrNull { best[n][it] } ?: return null
            if (best[n][c] / n > 2.6) return null
            val out = IntArray(n)
            for (i in n downTo 1) { out[i - 1] = if (stripe) c + 8 else c; c = from[i][c] }
            return Pair(out.toList(), bright)
        }
        val l = side(-1) ?: return null
        val rr = side(1) ?: return null
        val active = when {
            l.first.isEmpty() && rr.first.isEmpty() -> null
            // صاحب الدور مضاء: بياض أرقامه 230 فأكثر، والآخر نحو ثلثه
            l.second >= 165 && rr.second < 150 -> true
            rr.second >= 165 && l.second < 150 -> false
            else -> null
        }
        return Hud(l.first, rr.first, active)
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
        // أبيض دائرة الرقم: أسطع بكسل قليل التشبع قرب المركز
        var wc = 0.0
        val rc = (r * 0.42).roundToInt()
        for (j in -rc..rc) for (i in -rc..rc) {
            val xx = x.roundToInt() + i; val yy = y.roundToInt() + j
            if (xx !in 0 until f.w || yy !in 0 until f.h) continue
            val p = f.px[yy * f.w + xx]; val a = max((p shr 16) and 255, max((p shr 8) and 255, p and 255)); val b = min((p shr 16) and 255, min((p shr 8) and 255, p and 255))
            if (a - b < a * 0.3) wc = max(wc, b.toDouble())
        }
        val body = listOf(mean(-0.68, 0.0, 0.14), mean(0.68, 0.0, 0.14), mean(-0.6, 0.3, 0.14), mean(0.6, 0.3, 0.14))
        val bodyMax = body.maxOf { mx(it) }
        if (wc < 62) return if (bodyMax < 75) EMPTY_SLOT else null
        val gain = 235.0 / wc
        val l = look2(body)
        val black = body.count { mx(it) * gain < 95 } >= 3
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
        return DoubleArray(16) { if (it == 0) 99.0 else ballCost(l, it) }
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

    /** اختلاف كرة عن رقم. السادة: بياضها دائرة الرقم فقط (حتى خُمس القرص). المخططة: من طرف أبيض صغير إلى ثلاثة أرباع القرص */
    fun ballCost(l: Look, id: Int): Double {
        if (id == 8) return if (l.v <= 0.0 || l.dark > 0.45) l.white * 2.0 else 3.0 + (1.0 - l.dark) * 6.0
        val stripe = id > 8
        val k = if (stripe) id - 8 else id
        var c = if (l.v <= 0.0) 6.0 + (if (l.dark > 0.45) 4.0 else 0.0) else min(8.0, colorCost(l, k, 1.0))
        val w = l.white
        c += if (stripe) (if (w < 0.24) (0.24 - w) * 16.0 else 0.0) else (if (w > 0.15) (w - 0.15) * 16.0 else 0.0)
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

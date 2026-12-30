package com.example.poolaim

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * رؤية الطاولة من لقطة الشاشة (الوضع التلقائي).
 *
 * ملف Kotlin خالص بلا أي استيراد من Android، فيُختبر على الكمبيوتر بنفس الكود الذي يعمل على الهاتف.
 * يقرأ الصورة فقط ولا يلمس اللعبة: يجد الطاولة وحواف الوسائد، ثم الكرات، ثم اتجاه التصويب من خط اللعبة نفسها.
 *
 * وحدات الطاولة نفس وحدات محرك الفيزياء (PoolPhysics): الطاولة 254 × 127 ومركزها (0,0)،
 * وحافة الوسادة الطويلة عند y = ±63.5 والقصيرة عند x = ±127.
 */

/** إطار صورة: كل بكسل 0xRRGGBB. */
class RgbFrame(val w: Int, val h: Int, val px: IntArray)

/** التحويل بين بكسلات الصورة ووحدات الطاولة. */
class TableGeom(
    val cx: Double,
    val cy: Double,
    val scale: Double,
    val feltHue: Int,
    val feltSat: Int,
    val feltVal: Int,
    /** الأبعاد مأخوذة من معايرة محفوظة سابقة (حواف هذه الطاولة لم تُقرأ)؛ لا تُحفظ مرة أخرى */
    val fromSaved: Boolean = false,
    /** الحواف قُرئت عبر زخارف الإطار (تجميع المواضع، لا أول شفة واضحة): صحيحة لكن قد تختلف بكسلاً عن طاولة حوافها واضحة */
    val fromClusters: Boolean = false
) {
    /** أغمق من القماش بوضوح (حواف خطوط اللعبة والحلقة): نسبة من سطوع القماش، فتعمل على القماش الفاتح والداكن */
    val darkVal: Int get() = max((feltVal * 0.6).toInt(), feltVal - 35)
    /** قماش بلا لون واضح (رمادي/أسود): يُميَّز بالسطوع لا بالتدرج اللوني */
    val achromatic: Boolean get() = feltSat < 60
    fun pxX(x: Double) = cx + x * scale
    fun pxY(y: Double) = cy + y * scale
    fun tX(px: Double) = (px - cx) / scale
    fun tY(py: Double) = (py - cy) / scale
    val ballR: Double get() = PoolPhysics.BALL_R * scale
    val left: Double get() = cx - 127.0 * scale
    val right: Double get() = cx + 127.0 * scale
    val top: Double get() = cy - 63.5 * scale
    val bottom: Double get() = cy + 63.5 * scale

    fun similar(o: TableGeom): Boolean =
        abs(cx - o.cx) < scale * 0.8 && abs(cy - o.cy) < scale * 0.8 && abs(scale - o.scale) / scale < 0.01
}

/** كرة مرئية (بكسلات). lineColor: لون الكرة الحقيقي لرسم مسارها (الأبيض للبيضاء، الأسود للثمانية). */
class SeenBall(val x: Double, val y: Double, val color: Int, val white: Double, val score: Double, val lineColor: Int = 0xFFFFFF)

/** شريط القوة: موضع رأس العصا داخل الشريط (بكسلات)، وهل يسحب اللاعب الآن (خلفية صفراء/برتقالية/حمراء). */
/** restBottomY: قاعدة العصا الطويلة المتصلة (لمرجع السكون)، أو -1 */
/**
 * قراءة شريط القوة. kind: نوع الشريط في إعدادات اللعبة: 0 «حديث» (صورة عصا في شريط داكن)، 1 «كلاسيكي» (عصا في شريط
 * متدرج أصفر/أحمر)، 2 «شريط التمرير» (مقبض رمادي يُسحب)، -1 غير معروف (أثناء السحب). في الشريط المنزلق tipY أعلى المقبض
 * وrestBottomY أدنى موضع ممكن لأعلاه.
 */
class PowerRead(val x: Int, val tipY: Double, val bottomY: Double, val pulling: Boolean, val restBottomY: Double = -1.0, val kind: Int = 0,
                val pullTop: Boolean = pulling, val tipRelaxedY: Double = tipY)

/**
 * خط تصويب اللعبة: من مركز البيضاء بزاوية angle (راديان، محور الصورة) حتى الدائرة الشبحية.
 * ghostX/ghostY: مركز الدائرة الشبحية (موضع البيضاء لحظة التلامس) إن ظهرت، وإلا NaN.
 * fromStick: الاتجاه مأخوذ من العصا (لا خط ظاهر لأن الكرتين متلامستان).
 */
class SeenAim(
    val angle: Double, val endX: Double, val endY: Double, val length: Double, val quality: Double,
    val ghostX: Double = Double.NaN, val ghostY: Double = Double.NaN, val fromStick: Boolean = false,
    /** مركز البيضاء مصححاً على خط اللعبة نفسه (الخط يمر بمركزها الحقيقي)، أو NaN إن لم يُقس */
    val cueFixX: Double = Double.NaN, val cueFixY: Double = Double.NaN,
    /** اللعبة رسمت دائرة «ممنوع» الحمراء: أول كرة على الخط غير مسموح ضربها (الضربة خطأ، لكن الكرات تتحرك فعلاً) */
    val forbidden: Boolean = false,
    /** البيضاء ملاصقة للوسادة والتصويب نحوها: لا خط تصويب، والاتجاه من محور العصا، وendX/endY مركز الدائرة (نقطة الارتداد) */
    val cushion: Boolean = false,
    /** نقاط حافتي العصا (x, y, لون) لمعرفة أنها لم تتحرك حين تغطيها خطوطنا */
    val stickEdges: IntArray? = null,
    /** عرض العصا (بكسل) عند كل بُعد عن مركز الدائرة (كل بكسلين)، 0 = غير معروف: يكفي بعده رؤية حافة واحدة */
    val stickWidth: FloatArray? = null,
    /** البيضاء ملاصقة للكرة المستهدفة: الدائرة فوق البيضاء نفسها ولا خط تصويب، والاتجاه من محور العصا */
    val touch: Boolean = false
)

class Scene(val geom: TableGeom, val balls: List<SeenBall>, val cue: SeenBall?, val aim: SeenAim?)

object TableVision {

    // ---------- ألوان ----------

    /** HSV بمقاييس OpenCV: H من 0 إلى 180، S و V من 0 إلى 255. */
    private fun hue(c: Int): Int {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
        if (d == 0) return 0
        val h = when (mx) {
            r -> 30 * (g - b) / d
            g -> 60 + 30 * (b - r) / d
            else -> 120 + 30 * (r - g) / d
        }
        return if (h < 0) h + 180 else h
    }

    private fun sat(c: Int): Int {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        return if (mx == 0) 0 else (mx - mn) * 255 / mx
    }

    private fun value(c: Int): Int = max((c shr 16) and 255, max((c shr 8) and 255, c and 255))

    /** لون القماش (أحمر، أخضر، أزرق) من تدرجه وتشبعه وسطوعه المقاسة */
    private fun feltRgb(g: TableGeom): Triple<Int, Int, Int> {
        val v = g.feltVal.coerceIn(0, 255) / 255.0
        val s = g.feltSat.coerceIn(0, 255) / 255.0
        val h = (g.feltHue.coerceIn(0, 179) * 2.0) / 60.0
        val c = v * s
        val x = c * (1 - abs(h % 2.0 - 1))
        val m = v - c
        val (r, gg, b) = when (h.toInt()) { 0 -> Triple(c, x, 0.0); 1 -> Triple(x, c, 0.0); 2 -> Triple(0.0, c, x); 3 -> Triple(0.0, x, c); 4 -> Triple(x, 0.0, c); else -> Triple(c, 0.0, x) }
        fun q(z: Double) = ((z + m) * 255).roundToInt().coerceIn(0, 255)
        return Triple(q(r), q(gg), q(b))
    }

    private fun hueDist(a: Int, b: Int): Int { val d = abs(a - b); return min(d, 180 - d) }

    private fun isFelt(c: Int, g: TableGeom, hueTol: Int = 12): Boolean {
        val v = value(c)
        val s = sat(c)
        if (g.achromatic) {
            // قماش رمادي/أسود: تشبع منخفض وسطوع قريب من سطوع القماش (الكرة البيضاء أسطع بكثير، والثقوب أغمق)
            // القماش الداكن مضاء من الوسط (طاولة ضربة الحظ: ~70 في الوسط و~15 قرب الوسائد): مدى سطوع واسع نسبياً
            if (s > g.feltSat + 45) return false
            // (على القماش الرمادي المتوسط كان 1.7× يشمل الكرة البيضاء نفسها فتضيع البيضاء والخطوط: لا يزيد عن القماش بأكثر من 60)
            return v >= max(10, (g.feltVal * 0.25).toInt()) && v <= min(g.feltVal * 1.7 + 10, g.feltVal + 60.0)
        }
        if (v < min(50, g.feltVal / 3)) return false
        // قماش ملوّن داكن (الطاولة السوداء/الزرقاء الداكنة): كرة زاهية من نفس عائلة اللون (الزرقاء 2 على قماش أزرق داكن)
        // أسطع منه بكثير؛ كانت تُحسب قماشاً فلا تُقرأ. على القماش الفاتح الحد أعلى من أي بكسل فلا يتغير شيء
        if (v > g.feltVal * 1.9 + 25) return false
        if (s < max(35, g.feltSat - 100)) return false
        return hueDist(hue(c), g.feltHue) <= hueTol
    }

    private fun isWhite(c: Int): Boolean = value(c) >= 200 && sat(c) <= 60
    /** أبيض أو يكاد (خطنا الأبيض نصف الشفاف فوق القماش الأزرق) */
    private fun isPale(c: Int): Boolean = value(c) >= 200 && sat(c) <= 85

    // ---------- معايرة الطاولة ----------

    /**
     * يجد الطاولة: لون القماش من وسط الصورة، ثم المنطقة المتصلة بنفس اللون، ثم حواف الوسائد الأربع بدقة.
     * يعيد null إذا لم تكن طاولة لعب واضحة في الصورة (قائمة، تحميل، إلخ).
     */
    fun calibrate(f: RgbFrame, debug: ((String) -> Unit)? = null, saved: TableGeom? = null): TableGeom? {
        val w = f.w; val h = f.h
        if (w < 200 || h < 100) return null
        // 1) لون القماش: أكثر تدرج لوني تكراراً في وسط الصورة
        // كل طاولات اللعبة بنفس الأبعاد، ويختلف اللون والزخارف: القماش ملوّن (أزرق، أخضر، أحمر...) أو داكن أو رمادي/أسود
        val hist = IntArray(181)
        val x0 = (w * 0.3).toInt(); val x1 = (w * 0.7).toInt(); val y0 = (h * 0.35).toInt(); val y1 = (h * 0.65).toInt()
        var samples = 0; var all = 0
        for (y in y0 until y1 step 3) for (x in x0 until x1 step 3) {
            val c = f.px[y * w + x]
            all++
            if (sat(c) >= 60 && value(c) >= 35) { hist[hue(c)]++; samples++ }
        }
        var bestH = 0; var bestN = -1
        for (hh in 0 until 180) {
            var n = 0
            for (d in -3..3) n += hist[(hh + d + 180) % 180]
            if (n > bestN) { bestN = n; bestH = hh }
        }
        debug?.invoke("felt hue $bestH share ${if (samples > 0) bestN * 100 / samples else 0}% of $samples/$all")
        val proto: TableGeom
        if (samples >= 200 && bestN >= samples * 0.4 && bestN >= all * 0.28) {
            val sats = ArrayList<Int>(); val vals = ArrayList<Int>()
            for (y in y0 until y1 step 3) for (x in x0 until x1 step 3) {
                val c = f.px[y * w + x]
                if (sat(c) >= 60 && value(c) >= 35 && hueDist(hue(c), bestH) <= 4) { sats.add(sat(c)); vals.add(value(c)) }
            }
            sats.sort(); vals.sort()
            proto = TableGeom(w / 2.0, h / 2.0, 1.0, bestH, sats[sats.size / 2], vals[vals.size / 2])
        } else {
            // قماش بلا لون واضح: أكثر سطوع تكراراً بين البكسلات قليلة التشبع
            val vh = IntArray(256); var low = 0
            for (y in y0 until y1 step 3) for (x in x0 until x1 step 3) {
                val c = f.px[y * w + x]
                if (sat(c) < 60) { vh[value(c)]++; low++ }
            }
            if (low < 200) return null
            var bv = 0; var bn = -1
            for (vv in 20 until 236) {
                var n = 0
                val win = max(12, (vv * 0.3).toInt())
                for (d in -win..win) n += vh[(vv + d).coerceIn(0, 255)]
                if (n > bn) { bn = n; bv = vv }
            }
            debug?.invoke("felt achromatic v $bv share ${bn * 100 / max(1, all)}%")
            if (bn < all * 0.4 || bv >= 175) return null  // قماش فاتح جداً: خطوط اللعبة البيضاء لا تتميز عنه، فلا نخمّن
            val sats = ArrayList<Int>(); val vals = ArrayList<Int>()
            for (y in y0 until y1 step 3) for (x in x0 until x1 step 3) {
                val c = f.px[y * w + x]
                if (sat(c) < 60 && abs(value(c) - bv) <= max(12, (bv * 0.3).toInt())) { sats.add(sat(c)); vals.add(value(c)) }
            }
            sats.sort(); vals.sort()
            proto = TableGeom(w / 2.0, h / 2.0, 1.0, 0, min(59, sats[sats.size / 2]), vals[vals.size / 2])
        }

        // 2) المنطقة المتصلة بلون القماش (على شبكة مخفّضة) لمعرفة حدود الطاولة التقريبية
        val step = 4
        val gw = w / step; val gh = h / step
        val mask = BooleanArray(gw * gh)
        val seen = BooleanArray(gw * gh)
        val queue = IntArray(gw * gh)
        // vFloor: أدنى سطوع يُعد قماشاً (0 = حسب isFelt وحده)
        fun feltBox(vFloor: Int): IntArray {
            for (gy in 0 until gh) for (gx in 0 until gw) {
                val c = f.px[(gy * step) * w + gx * step]
                mask[gy * gw + gx] = isFelt(c, proto) && value(c) >= vFloor
            }
            java.util.Arrays.fill(seen, false)
            var bestArea = 0; var bl = 0; var bt = 0; var br = 0; var bb = 0
            for (sy in gh / 3 until gh * 2 / 3 step 3) for (sx in gw / 3 until gw * 2 / 3 step 3) {
                val s0 = sy * gw + sx
                if (!mask[s0] || seen[s0]) continue
                var head = 0; var tail = 0
                queue[tail++] = s0; seen[s0] = true
                var l = sx; var r = sx; var t = sy; var b = sy; var area = 0
                while (head < tail) {
                    val i = queue[head++]; area++
                    val qx = i % gw; val qy = i / gw
                    if (qx < l) l = qx; if (qx > r) r = qx; if (qy < t) t = qy; if (qy > b) b = qy
                    if (qx > 0 && mask[i - 1] && !seen[i - 1]) { seen[i - 1] = true; queue[tail++] = i - 1 }
                    if (qx < gw - 1 && mask[i + 1] && !seen[i + 1]) { seen[i + 1] = true; queue[tail++] = i + 1 }
                    if (qy > 0 && mask[i - gw] && !seen[i - gw]) { seen[i - gw] = true; queue[tail++] = i - gw }
                    if (qy < gh - 1 && mask[i + gw] && !seen[i + gw]) { seen[i + gw] = true; queue[tail++] = i + gw }
                }
                if (area > bestArea) { bestArea = area; bl = l; bt = t; br = r; bb = b }
            }
            return intArrayOf(bl * step, bt * step, br * step + step, bb * step + step)
        }
        var box = feltBox(0)
        var leaked = false
        debug?.invoke("box ${box[0]},${box[1]} ${box[2] - box[0]}x${box[3] - box[1]}")
        // القماش «تسرّب» إلى خلفية الشاشة (طاولة لشبونة: خلفية كحلية بنفس تدرج القماش الأزرق وأغمق منه، وإطار مزخرف بالأزرق):
        // نعيد المنطقة بحد أدنى للسطوع نسبةً إلى القماش، فتقف عند الإطار
        if (!proto.achromatic && (box[2] - box[0] > w * 0.9 || box[3] - box[1] > h * 0.93)) {
            box = feltBox((proto.feltVal * 0.42).toInt()); leaked = true
            debug?.invoke("box (bright felt) ${box[0]},${box[1]} ${box[2] - box[0]}x${box[3] - box[1]}")
        }
        val boxL = box[0]; val boxT = box[1]; val boxR = box[2]; val boxB = box[3]
        val boxW = boxR - boxL; val boxH = boxB - boxT
        if (boxW < w * 0.3 || boxH < h * 0.3) return null
        val ratio = boxW.toDouble() / boxH
        if (ratio < 1.5 || ratio > 2.6) return null

        // 3) حافة كل وسادة: من القماش للخارج، ظل داكن ثم خط لامع حاد (حافة الوسادة)
        fun v(x: Int, y: Int): Int = if (x in 0 until w && y in 0 until h) value(f.px[y * w + x]) else 0
        // من خارج الطاولة نحو الداخل: أول بكسل لامع يليه ظل داكن = شفة الوسادة.
        // البحث من الخارج يجعل أي خط مرسوم على القماش (خط التصويب أو خطوطنا) لا يؤثر، لأنه داخل الشفة.
        // العتبات نسبة إلى سطوع القماش (الطاولة الزرقاء: قماش 204 → شفة ≥175، ظل ≤164، قفزة ≥55 كما كانت)
        val dark = max((proto.feltVal * 0.55).toInt(), proto.feltVal - 40)
        val lipMin = min(175, (proto.feltVal * 0.86).toInt())
        val jump = min(55, (proto.feltVal * 0.27).toInt())
        // كل مواضع «شفة» على خط المسح من الخارج للداخل (الأول منها هو المعتاد؛ البقية لحالة الإطار المزخرف)
        fun edges(fromOut: Int, toIn: Int, fixed: Int, horizontalScan: Boolean, minLip: Int, cap: Int): ArrayList<Double> {
            val found = ArrayList<Double>(cap)
            val dir = if (toIn > fromOut) 1 else -1
            var i = fromOut
            while (i != toIn) {
                val cur = if (horizontalScan) v(i, fixed) else v(fixed, i)
                if (cur >= minLip) {
                    val in1 = if (horizontalScan) v(i + dir, fixed) else v(fixed, i + dir)
                    val in2 = if (horizontalScan) v(i + 2 * dir, fixed) else v(fixed, i + 2 * dir)
                    // بعد الشفة ظل يبقى أغمق بوضوح من القماش لعدة بكسلات؛
                    // أما حدود الوسادة الخارجية فخط داكن رفيع يعود بعده اللون لامعاً
                    var shade = 0
                    for (k in 3..6) shade += if (horizontalScan) v(i + k * dir, fixed) else v(fixed, i + k * dir)
                    if (shade / 4 <= dark) {
                        var at = Double.NaN
                        if (cur - in1 >= jump && in1 <= dark) at = i + dir * 0.5
                        else if (cur - in2 >= jump && in2 <= dark && in1 < cur) at = i + dir * 1.0
                        if (!at.isNaN()) {
                            found.add(at)
                            if (found.size >= cap) return found
                            i += 3 * dir
                            if ((toIn - i) * dir <= 0) return found
                            continue
                        }
                    }
                }
                i += dir
            }
            return found
        }
        fun median(a: ArrayList<Double>): Double? {
            if (a.size < 4) return null
            a.sort()
            val m = a[a.size / 2]
            val near = a.filter { abs(it - m) <= 2.0 }
            if (near.size < a.size * 0.6) return null
            return near.average()
        }
        // مواضع الشفة التي تتفق عليها خطوط مسح كثيرة (عنقود ±2 بكسل) مع عدد الخطوط الداعمة لكل منها
        fun clusters(all: List<ArrayList<Double>>): List<DoubleArray> {
            val need = max(4, ceil(all.size * 0.6).toInt())
            val out = ArrayList<DoubleArray>()
            for (line in all) for (p in line) {
                if (out.any { abs(it[0] - p) <= 2.0 }) continue
                var sum = 0.0; var n = 0
                for (o in all) o.minByOrNull { abs(it - p) }?.let { if (abs(it - p) <= 2.0) { sum += it; n++ } }
                if (n >= need) out.add(doubleArrayOf(sum / n, n.toDouble()))
            }
            return out
        }
        // الجيوب الستة ثقوب داكنة في مواضعها المتوقعة لهذه الأبعاد (تحقق مستقل عن الحواف)
        val pk = doubleArrayOf(-130.8, -67.3, 0.0, -72.0, 130.8, -67.3, 130.8, 67.3, 0.0, 72.0, -130.8, 67.3)
        fun pocketVal(gcx: Double, gcy: Double, gs: Double, p: Int): Int {
            val px = (gcx + pk[p * 2] * gs).roundToInt(); val py = (gcy + pk[p * 2 + 1] * gs).roundToInt()
            var sum = 0; var n = 0
            for (dy in -3..3) for (dx in -3..3) {
                val x = px + dx; val y = py + dy
                if (x in 0 until w && y in 0 until h) { sum += value(f.px[y * w + x]); n++ }
            }
            return if (n > 0) sum / n else 255
        }
        fun darkPockets(gcx: Double, gcy: Double, gs: Double): Int {
            var dp = 0
            for (p in 0 until 6) if (pocketVal(gcx, gcy, gs, p) < max(70, (proto.feltVal * 0.45).toInt())) dp++
            return dp
        }
        // تحقق أقوى للأبعاد المستنتجة من مسح الإطار: الجيوب الزاوية سوداء فعلاً (≤ 35 على كل الطاولات المسجلة)،
        // أما زوايا مستطيل الإطار المزخرف فتقع على خلفية الشاشة الكحلية (~60–75) فتُرفض
        fun pocketsOk(gcx: Double, gcy: Double, gs: Double): Boolean {
            var corners = 0
            for (p in intArrayOf(0, 2, 3, 5)) if (pocketVal(gcx, gcy, gs, p) <= 35) corners++
            return corners >= 3 && darkPockets(gcx, gcy, gs) >= 5
        }
        val depthX = (boxW * 0.09).toInt(); val depthY = (boxH * 0.16).toInt()
        // خطوط المسح: 12 عموداً للأعلى والأسفل (تجنب الجيب الأوسط) و9 صفوف لليسار واليمين
        val colsX = ArrayList<Int>(); val rowsY = ArrayList<Int>()
        for (k in 0 until 14) {
            val fx = 0.14 + 0.72 * k / 13.0
            if (abs(fx - 0.5) < 0.07) continue // تجنب الجيب الأوسط
            colsX.add((boxL + boxW * fx).toInt())
        }
        for (k in 0 until 9) rowsY.add((boxT + boxH * (0.22 + 0.56 * k / 8.0)).toInt())
        // الحالة المعتادة: أول شفة من الخارج على كل خط، ثم الوسيط
        val tops = ArrayList<Double>(); val bots = ArrayList<Double>(); val lefts = ArrayList<Double>(); val rights = ArrayList<Double>()
        for (x in colsX) {
            edges(boxT - 6, boxT + depthY, x, false, lipMin, 1).firstOrNull()?.let { tops.add(it) }
            edges(boxB + 6, boxB - depthY, x, false, lipMin, 1).firstOrNull()?.let { bots.add(it) }
        }
        for (y in rowsY) {
            edges(boxL - 6, boxL + depthX, y, true, lipMin, 1).firstOrNull()?.let { lefts.add(it) }
            edges(boxR + 6, boxR - depthX, y, true, lipMin, 1).firstOrNull()?.let { rights.add(it) }
        }
        debug?.invoke("edges top=$tops bottom=$bots left=$lefts right=$rights")
        val t = median(tops); val b = median(bots); val l = median(lefts); val r = median(rights)
        if (t != null && b != null && l != null && r != null) {
            val sx = (r - l) / 254.0
            val sy = (b - t) / 127.0
            if (sx > 0 && sy > 0 && abs(sx - sy) / sx <= 0.025) {
                val scale = (sx * 254.0 + sy * 127.0) / (254.0 + 127.0)
                // منطقة القماش أُعيدت لأنها تسربت للخلفية: أول شفة من الخارج قد تكون حافة الإطار نفسه، فنتحقق بالجيوب
                if (!leaked || pocketsOk((l + r) / 2.0, (t + b) / 2.0, scale))
                    return TableGeom((l + r) / 2.0, (t + b) / 2.0, scale, proto.feltHue, proto.feltSat, proto.feltVal)
            }
        }
        // الإطار المزخرف يعطي «شفة» كاذبة قبل الحافة الحقيقية في بعض خطوط المسح أو كلها (زخارف الطاولة الخضراء، إطار لشبونة):
        // الحافة الحقيقية تظهر بعدها في معظم الخطوط. نجرب كل تركيبة من المواضع المتفق عليها لكل جانب، ونقبل فقط ما يطابق
        // نسبة الطاولة (2:1) وتقع الجيوب الستة في مواضعها ثقوباً داكنة؛ وعند التعدد الأكثر دعماً
        // الشفة على بعض الطاولات أخفت من عتبة الحالة المعتادة (لشبونة: إضاءة من الوسط تخفت عند الإطار): عتبة أخف هنا،
        // والتحقق بالنسبة والجيوب يمنع أي شفة كاذبة إضافية
        val lip2 = min(lipMin, (proto.feltVal * 0.76).toInt())
        val allT = colsX.map { edges(boxT - 6, boxT + depthY, it, false, lip2, 8) }
        val allB = colsX.map { edges(boxB + 6, boxB - depthY, it, false, lip2, 8) }
        val allL = rowsY.map { edges(boxL - 6, boxL + depthX, it, true, lip2, 8) }
        val allR = rowsY.map { edges(boxR + 6, boxR - depthX, it, true, lip2, 8) }
        val cT = clusters(allT); val cB = clusters(allB); val cL = clusters(allL); val cR = clusters(allR)
        debug?.invoke("clusters top=${cT.map { "%.1f/%d".format(it[0], it[1].toInt()) }} bottom=${cB.map { "%.1f/%d".format(it[0], it[1].toInt()) }} left=${cL.map { "%.1f/%d".format(it[0], it[1].toInt()) }} right=${cR.map { "%.1f/%d".format(it[0], it[1].toInt()) }}")
        // نسبة الطاولة الحقيقية مطابقة بأقل من 0.3% على كل الطاولات المسجلة؛ تركيبة من زخرفة الإطار تخالفها عادة بأكثر من 1%
        // (الجيوب كبيرة فلا تكشف وحدها إزاحة 15 بكسلاً). الأكثر دعماً، ثم الأدق نسبةً
        var bestG: TableGeom? = null; var bestSup = -1.0; var bestErr = 1.0
        for (a in cT) for (bb in cB) for (ll in cL) for (rr in cR) {
            val sx = (rr[0] - ll[0]) / 254.0; val sy = (bb[0] - a[0]) / 127.0
            if (sx <= 0 || sy <= 0) continue
            val err = abs(sx - sy) / sx
            if (err > 0.01) continue
            val sup = a[1] + bb[1] + ll[1] + rr[1]
            if (sup < bestSup || (sup == bestSup && err >= bestErr)) continue
            val scale = (sx * 254.0 + sy * 127.0) / (254.0 + 127.0)
            val gx = (ll[0] + rr[0]) / 2.0; val gy = (a[0] + bb[0]) / 2.0
            if (!pocketsOk(gx, gy, scale)) continue
            bestSup = sup; bestErr = err; bestG = TableGeom(gx, gy, scale, proto.feltHue, proto.feltSat, proto.feltVal, fromClusters = true)
        }
        if (bestG != null) {
            debug?.invoke("edges from clusters: cx %.2f cy %.2f scale %.4f".format(bestG.cx, bestG.cy, bestG.scale))
            return bestG
        }
        // حواف هذه الطاولة لم تُقرأ (زخارف أو إضاءة مختلفة): كل الطاولات بنفس الأبعاد وفي نفس مكان الشاشة،
        // فنأخذ أبعاداً محفوظة من معايرة سابقة على نفس الشاشة، بشرط أن يطابقها القماش الظاهر وأن تكون الجيوب الستة ثقوباً داكنة
        val sg = saved
        if (sg != null) {
            // القماش يغطي مساحة اللعب المحفوظة كلها، ومنطقته ليست أصغر منها (منطقة أكبر = إطار بلون قريب من القماش، لا بأس)
            val pw = sg.right - sg.left; val ph = sg.bottom - sg.top
            val boxOk = boxL <= sg.left + 0.02 * pw && boxR >= sg.right - 0.02 * pw && boxT <= sg.top + 0.04 * ph && boxB >= sg.bottom - 0.04 * ph
            var feltPts = 0; var allPts = 0
            for (iy in 0 until 12) for (ix in 0 until 24) {
                val x = (sg.left + pw * (0.03 + 0.94 * ix / 23.0)).roundToInt(); val y = (sg.top + ph * (0.05 + 0.90 * iy / 11.0)).roundToInt()
                if (x !in 0 until w || y !in 0 until h) continue
                allPts++
                if (isFelt(f.px[y * w + x], proto)) feltPts++
            }
            debug?.invoke("saved geom: box ok $boxOk, felt inside $feltPts/$allPts")
            if (boxOk && allPts > 0 && feltPts >= allPts * 0.6) {
                val darkPk = darkPockets(sg.cx, sg.cy, sg.scale)
                debug?.invoke("saved geom: box ok, dark pockets $darkPk/6")
                if (darkPk >= 5) return TableGeom(sg.cx, sg.cy, sg.scale, proto.feltHue, proto.feltSat, proto.feltVal, fromSaved = true)
            }
        }
        // 4) لا أبعاد محفوظة تطابق (أول تشغيل على جهاز جديد) وحواف هذه الطاولة خافتة: إضاءة من الوسط تجعل القماش عند الوسائد
        // أغمق بكثير من وسطه (البنفسجية، الرمادية ذات الخطوط البرتقالية)، أو الوسادة نفسها ملونة (الوسائد الخضراء في ضربة
        // الثمانية الأخيرة). الشفة هنا: قمة سطوع (أو هضبة) يليها نحو الداخل هبوط حاد نسبةً إلى القمة نفسها ثم ظل يستمر
        // (لا خط رفيع داكن يعود بعده اللون لامعاً)، والعتبات من سطوع القماش قرب الوسادة لا من وسط الطاولة. كل المواضع تُجمع كما
        // في الإطار المزخرف، ولا تُقبل إلا تركيبة بنسبة الطاولة والجيوب الستة في مواضعها. على كل الطاولات المسجلة التي تُقرأ
        // حوافها بالطريقة المعتادة تعطي نفس الأبعاد (فرق ≤ 0.4 بكسل). نتيجة أقل يقيناً: تُعلَّم مثل حواف الإطار المزخرف فتحل
        // محلها الأبعاد المؤكدة متى وُجدت
        fun softEdges(fromOut: Int, toIn: Int, fixed: Int, horizontalScan: Boolean, extra: Int): ArrayList<Double> {
            val found = ArrayList<Double>(12)
            val dir = if (toIn > fromOut) 1 else -1
            val n0 = abs(toIn - fromOut) + 1
            if (n0 < 6) return found
            val n = n0 + extra
            val prof = IntArray(n + 24) { k -> val p = fromOut + dir * k; if (horizontalScan) v(p, fixed) else v(fixed, p) }
            // سطوع القماش قرب هذه الوسادة: وسيط الثلث الداخلي من المدى المعتاد (لا من وسط الطاولة الأسطع)
            val tail = prof.copyOfRange(n0 * 2 / 3, n0).sorted()
            val localFelt = tail[tail.size / 2]
            var k = 1
            // كل المواضع (لا حد صغير): من خارج الطاولة قد يعبر المسح أنبوب الكرات وشريط القوة قبل الوسادة
            while (k < n - 1 && found.size < 24) {
                if (prof[k] <= prof[k + 1]) { k++; continue }
                // بداية هبوط: القمة الحقيقية خلفه (قد تكون هضبة لامعة كالوسادة الخضراء)، والقاع حيث يتوقف الهبوط
                var pk = k
                while (pk > 0 && k - pk < 6 && prof[pk - 1] >= prof[pk]) pk--
                var tk = k + 1
                while (tk < n + 12 && tk - k < 8 && prof[tk + 1] <= prof[tk]) tk++
                val pv = prof[pk]; val tv = prof[tk]
                val drop = pv - tv
                // الهبوط حاد (لا تدرج إضاءة القماش): نصفه على الأقل خلال 3 بكسلات متتالية
                var steep = 0
                for (j in pk until tk) { var d = 0; for (q in 0 until 3) if (j + q < tk) d += prof[j + q] - prof[j + q + 1]; if (d > steep) steep = d }
                if (pv >= localFelt * 0.8 + 8 && drop >= max(12, (pv * 0.25).toInt()) && steep * 2 >= drop && tv <= localFelt * 1.2 + 6) {
                    var sh = 0
                    for (j in 1..4) sh += prof[tk + j]
                    if (sh / 4.0 <= tv + drop * 0.5) {
                        val mid = (pv + tv) / 2.0
                        var at = (pk + tk) / 2.0
                        for (j in pk until tk) {
                            val a0 = prof[j]; val b0 = prof[j + 1]
                            if (a0 >= mid && b0 < mid) { at = j + (a0 - mid) / (a0 - b0).toDouble(); break }
                        }
                        found.add(fromOut + dir * at)
                    }
                }
                k = tk + 1
            }
            return found
        }
        // مدى مسح أوسع لليسار واليمين: منطقة القماش قد تمتد خارج الطاولة (أنبوب الكرات الرمادي بجانب قماش رمادي)
        val marX = max(6, (boxW * 0.06).toInt()); val marY = max(6, (boxH * 0.1).toInt())
        val sT = colsX.map { softEdges(boxT - marY, boxT + depthY, it, false, 0) }
        val sB = colsX.map { softEdges(boxB + marY, boxB - depthY, it, false, 0) }
        val sL = rowsY.map { softEdges(boxL - marX, boxL + depthX, it, true, depthX) }
        val sR = rowsY.map { softEdges(boxR + marX, boxR - depthX, it, true, depthX) }
        val qT = clusters(sT); val qB = clusters(sB); val qL = clusters(sL); val qR = clusters(sR)
        debug?.invoke("soft clusters top=${qT.map { "%.1f/%d".format(it[0], it[1].toInt()) }} bottom=${qB.map { "%.1f/%d".format(it[0], it[1].toInt()) }} left=${qL.map { "%.1f/%d".format(it[0], it[1].toInt()) }} right=${qR.map { "%.1f/%d".format(it[0], it[1].toInt()) }}")
        var softG: TableGeom? = null; var softSup = -1.0; var softErr = 1.0
        for (a in qT) for (bb in qB) for (ll in qL) for (rr in qR) {
            val sx = (rr[0] - ll[0]) / 254.0; val sy = (bb[0] - a[0]) / 127.0
            if (sx <= 0 || sy <= 0) continue
            val err = abs(sx - sy) / sx
            if (err > 0.01) continue
            val sup = a[1] + bb[1] + ll[1] + rr[1]
            if (sup < softSup || (sup == softSup && err >= softErr)) continue
            val scale = (sx * 254.0 + sy * 127.0) / (254.0 + 127.0)
            val gx = (ll[0] + rr[0]) / 2.0; val gy = (a[0] + bb[0]) / 2.0
            if (!pocketsOk(gx, gy, scale)) continue
            softSup = sup; softErr = err; softG = TableGeom(gx, gy, scale, proto.feltHue, proto.feltSat, proto.feltVal, fromClusters = true)
        }
        if (softG != null) debug?.invoke("edges from soft clusters: cx %.2f cy %.2f scale %.4f".format(softG.cx, softG.cy, softG.scale))
        return softG
    }

    // ---------- الكرات ----------

    /**
     * الكرات: تصويت دائري بنصف قطر الكرة المعروف على حواف الصورة (يعمل مع كل الألوان، حتى الكرة الزرقاء على قماش أزرق)،
     * ثم تحقق أن داخل الدائرة ليس قماشاً، ثم تحسين المركز لأقل من بكسل.
     */
    /** نسبة بكسلات القماش داخل قرص نصف قطره r حول (x,y): مكان خالٍ ≈ 1 (خطوطنا المرسومة فوقه لا تتجاوز نصفه)، كرة ≈ 0 */
    fun feltRatio(f: RgbFrame, g: TableGeom, x: Double, y: Double, r: Double): Double {
        var n = 0; var felt = 0
        val r2 = r * r
        for (yy in (y - r).toInt()..(y + r).toInt()) for (xx in (x - r).toInt()..(x + r).toInt()) {
            if (xx < 0 || yy < 0 || xx >= f.w || yy >= f.h) continue
            val dx = xx + 0.5 - x; val dy = yy + 0.5 - y
            if (dx * dx + dy * dy > r2) continue
            n++
            if (isFelt(f.px[yy * f.w + xx], g, 12)) felt++
        }
        return if (n == 0) 0.0 else felt.toDouble() / n
    }

    fun detectBalls(f: RgbFrame, g: TableGeom, debug: ((String) -> Unit)? = null): List<SeenBall> {
        val w = f.w
        val R = g.ballR
        val l = max(1, (g.left - R).toInt()); val r = min(f.w - 2, (g.right + R).toInt())
        val t = max(1, (g.top - R).toInt()); val b = min(f.h - 2, (g.bottom + R).toInt())
        val rw = r - l + 1; val rh = b - t + 1
        // إضاءة كل بكسل
        val lum = IntArray(rw * rh)
        // بُعد لون كل بكسل عن لون القماش: حافة كرة لونها قريب من سطوع القماش (البنفسجية والزرقاء على القماش الداكن،
        // الحمراء والعنابية على القماش الأحمر، الخضراء على الأخضر) ضعيفة في الإضاءة وواضحة في اللون. لا تُستعمل إلا حيث
        // تكون حافة الإضاءة ضعيفة، فلا يتغير شيء حيث كانت الكرة تُقرأ أصلاً
        val (fr0, fg0, fb0) = feltRgb(g)
        val dch = IntArray(rw * rh)
        for (y in 0 until rh) {
            var j = (y + t) * w + l; var k = y * rw
            for (x in 0 until rw) {
                val c = f.px[j]
                val cr = (c shr 16) and 255; val cg = (c shr 8) and 255; val cb = c and 255
                lum[k] = (cr * 77 + cg * 150 + cb * 29) shr 8
                dch[k] = (abs(cr - fr0) + abs(cg - fg0) + abs(cb - fb0)) shr 1
                j++; k++
            }
        }
        val acc = FloatArray(rw * rh)
        val accC = FloatArray(rw * rh)
        val rIn = R * 0.97
        for (y in 1 until rh - 1) for (x in 1 until rw - 1) {
            val i = y * rw + x
            var gx = (lum[i - rw + 1] + 2 * lum[i + 1] + lum[i + rw + 1]) - (lum[i - rw - 1] + 2 * lum[i - 1] + lum[i + rw - 1])
            var gy = (lum[i + rw - 1] + 2 * lum[i + rw] + lum[i + rw + 1]) - (lum[i - rw - 1] + 2 * lum[i - rw] + lum[i - rw + 1])
            // المقارنة بالمربع (60² = 3600) والجذر لبكسلات الحافة فقط: أسرع بكثير على الهاتف، والنتيجة نفسها
            var dst = acc
            if (gx * gx + gy * gy < 3600) {
                gx = (dch[i - rw + 1] + 2 * dch[i + 1] + dch[i + rw + 1]) - (dch[i - rw - 1] + 2 * dch[i - 1] + dch[i + rw - 1])
                gy = (dch[i + rw - 1] + 2 * dch[i + rw] + dch[i + rw + 1]) - (dch[i - rw - 1] + 2 * dch[i - rw] + dch[i - rw + 1])
                if (gx * gx + gy * gy < 3600) continue
                dst = accC
            }
            val mag = sqrt((gx * gx + gy * gy).toDouble())
            val ux = gx / mag; val uy = gy / mag
            val wgt = 1f
            for (sgn in intArrayOf(-1, 1)) {
                val vx = x + sgn * ux * rIn; val vy = y + sgn * uy * rIn
                val ix = vx.toInt(); val iy = vy.toInt()
                if (ix < 0 || iy < 0 || ix >= rw - 1 || iy >= rh - 1) continue
                val fx = (vx - ix).toFloat(); val fy = (vy - iy).toFloat()
                dst[iy * rw + ix] += wgt * (1 - fx) * (1 - fy)
                dst[iy * rw + ix + 1] += wgt * fx * (1 - fy)
                dst[(iy + 1) * rw + ix] += wgt * (1 - fx) * fy
                dst[(iy + 1) * rw + ix + 1] += wgt * fx * fy
            }
        }
        // تنعيم بسيط 3×3 ثم القمم
        val sm = FloatArray(rw * rh)
        for (y in 1 until rh - 1) for (x in 1 until rw - 1) {
            val i = y * rw + x
            sm[i] = acc[i - rw - 1] + acc[i - rw] + acc[i - rw + 1] + acc[i - 1] + acc[i] + acc[i + 1] + acc[i + rw - 1] + acc[i + rw] + acc[i + rw + 1]
        }
        val circum = (2 * Math.PI * R).toFloat()
        // كرة زرقاء/بنفسجية على القماش الأزرق، أو ملاصقة للوسادة، أو صورة مضغوطة: حوافها أضعف (0.36–0.5 من المحيط).
        // ما دون 0.3 لم يكن كرة في التسجيلات (داخلها قماش)، وفحص «ما ليس قماشاً» بعده يرفض الدوائر والحلقات
        val minVotes = circum * 0.3f
        data class Peak(val x: Int, val y: Int, val v: Float)
        fun peaksOf(smv: FloatArray, minV: Float): ArrayList<Peak> {
            val pk = ArrayList<Peak>()
            for (y in 2 until rh - 2) for (x in 2 until rw - 2) {
                val i = y * rw + x
                val s = smv[i]
                if (s < minV) continue
                var isMax = true
                loop@ for (dy in -2..2) for (dx in -2..2) {
                    if (dx == 0 && dy == 0) continue
                    if (smv[i + dy * rw + dx] > s) { isMax = false; break@loop }
                }
                if (isMax) pk.add(Peak(x, y, s))
            }
            pk.sortByDescending { it.v }
            return pk
        }
        val peaks = peaksOf(sm, minVotes)
        val out = ArrayList<SeenBall>()
        val rings = ArrayList<DoubleArray>()
        val minSep = R * 1.55
        // المرور الأول: حواف الإضاءة (كما كان). المرور الثاني: حواف الإضاءة واللون معاً لكرة لم تُقرأ في الأول
        // (حافتها لونية فقط)، بشروط صارمة: داخلها كله ليس قماشاً، وحولها قماش، وبعيدة عن خطوط الوسائد
        var accP = acc
        var peaksP = peaks
        for (pass in 0..1) {
        if (pass == 1) {
            if (out.size >= 16) break
            // بلا مصفوفات جديدة (الذاكرة على الهاتف): أصوات اللون تُضاف إليها أصوات الإضاءة في مكانها،
            // والتنعيم يُكتب في مصفوفة المرور الأول (قممه حُسبت ولم تعد تُستعمل؛ حوافها صفر ولا تُكتب)
            val accAll = accC
            var anyC = false
            for (i in accAll.indices) { if (accAll[i] > 0f) anyC = true; accAll[i] += acc[i] }
            if (!anyC) break
            val smAll = sm
            for (y in 1 until rh - 1) for (x in 1 until rw - 1) {
                val i = y * rw + x
                smAll[i] = accAll[i - rw - 1] + accAll[i - rw] + accAll[i - rw + 1] + accAll[i - 1] + accAll[i] + accAll[i + 1] + accAll[i + rw - 1] + accAll[i + rw] + accAll[i + rw + 1]
            }
            accP = accAll
            peaksP = peaksOf(smAll, circum * 0.4f)
        }
        for (p in peaksP) {
            // تحسين المركز: مركز ثقل الأصوات حول القمة
            var sw = 0.0; var sx = 0.0; var sy = 0.0
            for (dy in -2..2) for (dx in -2..2) {
                val a = accP[(p.y + dy) * rw + p.x + dx].toDouble()
                sw += a; sx += a * dx; sy += a * dy
            }
            val cx = l + p.x + 0.5 + (if (sw > 0) sx / sw else 0.0)
            val cy = t + p.y + 0.5 + (if (sw > 0) sy / sw else 0.0)
            // داخل خطوط الوسائد، أو عند فوهة جيب (الكرة هناك قد تتجاوز خط الوسادة): بيضاء بجانب الجيب كانت تُهمل فتختفي الخطوط
            val inside = cx >= g.left + R * 0.6 && cx <= g.right - R * 0.6 && cy >= g.top + R * 0.6 && cy <= g.bottom - R * 0.6
            var atMouth = false
            if (!inside) {
                val within = cx >= g.left - R * 0.3 && cx <= g.right + R * 0.3 && cy >= g.top - R * 0.3 && cy <= g.bottom + R * 0.3
                val corner = min(cx - g.left, g.right - cx) < R * 3 && min(cy - g.top, g.bottom - cy) < R * 3
                val side = abs(cx - (g.left + g.right) / 2) < R * 2 && min(cy - g.top, g.bottom - cy) < R
                atMouth = within && (corner || side)
                if (!atMouth) continue
            }
            // شروط المرور الثاني الرخيصة أولاً (تُشترط في نهايته أيضاً) قبل حساب الإحصاءات المكلفة
            if (pass == 1 && (!inside || cx < g.left + R * 0.9 || cx > g.right - R * 0.9 || cy < g.top + R * 0.9 || cy > g.bottom - R * 0.9)) continue
            if (out.any { hypot(it.x - cx, it.y - cy) < minSep }) continue
            // لون القماش حول الدائرة (مرجع محلي): كرة بلون القماش نفسه (خضراء على أخضر، حمراء على أحمر، بنفسجية على بنفسجي)
            // يصنّفها التدرج اللوني قماشاً، لكنها تختلف عن القماش المجاور بالسطوع والتشبع. نأخذ الوسيط لتجاهل كرة ملاصقة
            val lr = IntArray(36); val lg = IntArray(36); val lb = IntArray(36); var ln = 0
            for (k in 0 until 18) for (rf in doubleArrayOf(1.45, 1.6)) {
                val a = k * Math.PI / 9
                val x = (cx + rf * R * cos(a)).roundToInt(); val y = (cy + rf * R * sin(a)).roundToInt()
                if (x < 0 || y < 0 || x >= f.w || y >= f.h) continue
                val c = f.px[y * w + x]
                if (isFelt(c, g, 12)) { lr[ln] = (c shr 16) and 255; lg[ln] = (c shr 8) and 255; lb[ln] = c and 255; ln++ }
            }
            val hasLocal = ln >= 8
            var mr = 0; var mg = 0; var mb = 0
            if (hasLocal) {
                val a1 = lr.copyOf(ln); a1.sort(); mr = a1[ln / 2]
                val a2 = lg.copyOf(ln); a2.sort(); mg = a2[ln / 2]
                val a3 = lb.copyOf(ln); a3.sort(); mb = a3[ln / 2]
            }
            // داخل الدائرة: نسبة ما ليس قماشاً، ونسبة البياض، واللون الغالب
            var n = 0; var notFelt = 0; var white = 0; var rs = 0L; var gs = 0L; var bs = 0L
            var nSat = 0; var srs = 0L; var sgs = 0L; var sbs = 0L; var dark = 0
            var far = 0; var farSat = 0; var frs = 0L; var fgs = 0L; var fbs = 0L
            val rr = R * 0.72
            val r2 = rr * rr
            for (yy in (cy - rr).toInt()..(cy + rr).toInt()) for (xx in (cx - rr).toInt()..(cx + rr).toInt()) {
                if (xx < 0 || yy < 0 || xx >= f.w || yy >= f.h) continue
                val ddx = xx + 0.5 - cx; val ddy = yy + 0.5 - cy
                if (ddx * ddx + ddy * ddy > r2) continue
                val c = f.px[yy * w + xx]
                n++
                if (!isFelt(c, g, 7)) notFelt++
                if (value(c) >= 185 && sat(c) <= 70) white++
                if (value(c) < 70) dark++
                if (sat(c) >= 90 && value(c) >= 60 && !isFelt(c, g, 7)) {
                    nSat++; srs += (c shr 16) and 255; sgs += (c shr 8) and 255; sbs += c and 255
                }
                if (hasLocal) {
                    val dr = ((c shr 16) and 255) - mr; val dg = ((c shr 8) and 255) - mg; val db = (c and 255) - mb
                    if (dr * dr + dg * dg + db * db > 28 * 28) {
                        far++
                        if (sat(c) >= 90 && value(c) >= 60) { farSat++; frs += (c shr 16) and 255; fgs += (c shr 8) and 255; fbs += c and 255 }
                    }
                }
                rs += (c shr 16) and 255; gs += (c shr 8) and 255; bs += c and 255
            }
            if (n == 0) continue
            val nf = notFelt.toDouble() / n
            // دائرة التصويب فوق جزء من البيضاء (أو كرة أخرى): كانت تُقرأ كرة في مكان الدائرة، فتُهمل البيضاء الظاهرة من خلفها
            // لقربها منها، وتُحسب كرة مخططة مكانها. الدائرة ليست كرة: نتركها فتُقرأ الكرة التي تحتها في مكانها الصحيح
            if (nf < 0.92) {
                if (rings.any { hypot(it[0] - cx, it[1] - cy) < R * 0.4 }) continue
                val thin = thinRing(f, g, cx, cy)
                if (thin >= 0.6 || (thin >= 0.45 && ghostRing(f, g, cx, cy) >= 0.7)) { rings.add(doubleArrayOf(cx, cy)); continue }
            }
            val nfLocal = if (hasLocal) far.toDouble() / n else 0.0
            // دائرة شبحية أو حلقة: داخلها قماش. الكرة بلون القماش: داخلها يختلف بوضوح عن القماش المجاور (لا يكفي التدرج)
            // شروط صارمة (لا كرات وهمية على الطاولة الزرقاء): دائرة حادة، بعيدة عن الوسائد، القماش حولها متجانس،
            // وداخلها مختلف عنه بمعظمه وبإزاحة لونية واضحة (لا ظل ولا انعكاس)
            val awayFromCushion = cx >= g.left + R * 1.3 && cx <= g.right - R * 1.3 && cy >= g.top + R * 1.3 && cy <= g.bottom - R * 1.3
            val meanShift = if (hasLocal) {
                val dr = rs.toDouble() / n - mr; val dg = gs.toDouble() / n - mg; val db = bs.toDouble() / n - mb
                sqrt(dr * dr + dg * dg + db * db)
            } else 0.0
            debug?.invoke("cand (%.1f,%.1f) votes %.2f notFelt %.2f local %.2f white %.2f ln %d farSat %.2f shift %.0f nSat %.2f dark %.2f ghostG %.2f ghostL %.2f red %.2f lv %d thin %.2f".format(cx, cy, p.v / circum, nf, nfLocal, white.toDouble() / n, ln, farSat.toDouble() / n, meanShift, nSat.toDouble() / n, dark.toDouble() / n, ghostRing(f, g, cx, cy), ghostRing(f, g, cx, cy, min(g.darkVal, max(mr, max(mg, mb)) - 35)), redRing(f, g, cx, cy), max(mr, max(mg, mb)), thinRing(f, g, cx, cy)))
            // الدائرة الشبحية وحلقاتنا المرسومة (نهاية مسار البيضاء): حلقة بيضاء رفيعة حول المحيط كله، أما الكرة بلون القماش
            // فمحيطها ملوّن، والمخططة بياضها غطاء سميك يمتد للداخل. والدائرة الشبحية داخلها قماش أغمق قليلاً وحولها حافة داكنة؛
            // «داكن» نسبةً إلى القماش المجاور: القماش المضاء من الوسط (لشبونة، سيدني) أغمق من العتبة العامة قرب الوسائد.
            // والكرة المخططة (أزرق وأبيض على قماش أزرق) بياضها داخل الدائرة، والدائرة الشبحية مفرغة
            // الكرة الحمراء على القماش الأحمر حافتها ضعيفة (أصوات 0.45–0.55 من المحيط) فكانت تُقرأ نصف الوقت فقط، فيمر
            // خط البيضاء عبرها أبيض كأنها غير موجودة. نقبل أصواتاً أقل حين يكون داخلها مختلفاً عن القماش المجاور بالكامل تقريباً
            val votesOk = p.v >= circum * 0.55 || (p.v >= circum * 0.45 && nfLocal >= 0.75 && farSat >= n * 0.55)
            val sameHueBall = nf < 0.45 && awayFromCushion && ln >= 28 && votesOk &&
                nfLocal >= 0.75 && farSat >= n * 0.4 && meanShift >= 30.0 &&
                redRing(f, g, cx, cy) < 0.4 && run {
                    val thin = thinRing(f, g, cx, cy)
                    val ghostL = ghostRing(f, g, cx, cy, min(g.darkVal, max(mr, max(mg, mb)) - 35))
                    // (الكرة الحمراء ورقمها في دائرة بيضاء تشبه الحلقة قليلاً: داخلها لون مشبع مختلف عن القماش، أما الدائرة الشبحية
                    // وحلقاتنا المرسومة فداخلها قماش)
                    (thin <= 0.3 && (white >= n * 0.25 || ghostL < 0.4 || (ghostL < 0.5 && farSat >= n * 0.55 && nfLocal >= 0.8))) ||
                        // الكرة المخططة وحزامها الملوّن مواجه للكاميرا: غطاءاها هلالان رفيعان على حافتين متقابلتين (يشبهان حلقة جزئية).
                        // داخلها لون الحزام بعيد جداً عن القماش (إزاحة ≥ 70 وكل داخلها تقريباً)، أما الدائرة الشبحية (958 حالة مسجلة)
                        // فداخلها قماش أغمق قليلاً (إزاحة ≤ 76 وحلقتها كاملة ≥ 0.6)، وحلقاتنا المرسومة داخلها قماش (≤ 0.86)
                        (nfLocal >= 0.9 && meanShift >= 70.0 && thin <= 0.5 && ghostL < 0.6)
                }
            if (nf < 0.45 && !sameHueBall) continue
            if (sameHueBall && nSat < farSat) { nSat = farSat; srs = frs; sgs = fgs; sbs = fbs }
            // علامة «ممنوع» الحمراء (⊘) ليست كرة: حلقة حمراء كاملة (≥ 0.9 في التسجيلات؛ الكرات الحمراء ≤ 0.5) وداخلها قماش ظاهر.
            // كانت تُقرأ كرة حمراء فتصطدم بها البيضاء في المحاكاة ويفسد التنبؤ كله
            // (قمة ثانية بجانب مركزها تُرفض أيضاً: نبحث عن الحلقة حتى 0.45 نصف قطر حول المرشح، للمرشح الأحمر فقط)
            if (nf < 0.95 && nSat > 0 && srs > max(sgs, sbs) && forbiddenNear(f, g, cx, cy)) continue
            // ليست كرة إطلاقاً: لا بيضاء ولا ملوّنة ولا سوداء. هذه دائرة اللعبة الشبحية حين تلامس كرة حقيقية
            // (حلقة بيضاء + قماش + طرف الكرة المجاورة)، ولو قبلناها لاصطدمت البيضاء في المحاكاة بكرة غير موجودة
            if (white < n * 0.3 && dark < n * 0.4 && nSat < n * 0.18) continue
            // دائرة اللعبة الشبحية (أو حلقة نرسمها) فوق قماش داكن قرب الوسادة (الطاولات ذات الأطراف المعتمة): داخلها داكن فكانت
            // تُقرأ كرة سوداء تصطدم بها البيضاء. الكرة السوداء لا حلقة بيضاء رفيعة حولها (≤ 0.18 في 1000 قراءة، والحلقات ≥ 0.3)
            if (nSat < n * 0.06 && dark >= n * 0.4 && thinRing(f, g, cx, cy) >= 0.28) continue
            // الكرة السوداء (الثمانية) عند فوهة الجيب، ملاصقة لزاوية الوسادة: آخر كرة في طاولات ضربة الارتداد (الوسائد الخضراء)
            // تكون هناك كثيراً، وكانت تُرفض كأنها ظلام الجيب فتختفي. نقبلها فقط إن كان مركزها خارج دائرة سقوط الجيب (8 وحدات من
            // مركزه، كما في المحاكاة) فلا تكون الجيب نفسه، ودائرتها حادة وداخلها أسود بمعظمه وحولها قماش، ولا حلقة رفيعة حولها
            // (حلقة نهاية مسار نرسمها فوق الجيب داخلها ظلام الجيب)
            val blackAtMouth = atMouth && dark >= n * 0.6 && p.v >= circum * 0.6 && ln >= 16 &&
                pocketDist(g, cx, cy) >= 8.5 * g.scale && thinRing(f, g, cx, cy) <= 0.2
            // عند فوهة الجيب: الدائرة الداكنة قد تكون الجيب نفسه، فلا نقبل هناك إلا كرة بيضاء أو ملونة واضحة
            if (atMouth && !blackAtMouth && white < n * 0.3 && nSat < n * 0.18) continue
            // وداخلها ظلام الجيب في معظمه: حلقة مرسومة فوق الجيب (حلقة نهاية مسار كرة تدخله)، لا كرة
            if (atMouth && !blackAtMouth && dark >= n * 0.35) continue
            if (pass == 1) {
                // كرة حقيقية لا يُرى إلا لونها: داخلها كله ليس قماشاً (الحلقات المرسومة والدائرة الشبحية داخلها قماش)،
                // وليست ملاصقة لخط الوسادة أكثر مما تسمح به الكرة (حواف زخرفة الوسادة)، وحولها قماش (لا أيقونة فوق الطاولة)،
                // ولا حلقة رفيعة حول محيطها
                if (!inside || atMouth) continue
                if (cx < g.left + R * 0.9 || cx > g.right - R * 0.9 || cy < g.top + R * 0.9 || cy > g.bottom - R * 0.9) continue
                if (nf < 0.8 && !sameHueBall) continue
                if (thinRing(f, g, cx, cy) > 0.3 || redRing(f, g, cx, cy) >= 0.4) continue
                if (white >= n * 0.5) continue
                if (ln < 12) continue
                debug?.invoke("  colour-pass ball (%.1f,%.1f)".format(cx, cy))
            }
            val col = ((rs / n).toInt() shl 16) or ((gs / n).toInt() shl 8) or (bs / n).toInt()
            out.add(SeenBall(cx, cy, col, white.toDouble() / n, p.v / circum.toDouble(), lineColorOf(n, white, dark, nSat, srs, sgs, sbs, farSat, frs, fgs, fbs)))
            if (out.size >= 16) break
        }
        }
        return out
    }

    /** لون الصورة بين البكسلات (مركز البكسل عند +0.5): أحمر/أخضر/أزرق في out */
    private fun rgbAt(f: RgbFrame, x: Double, y: Double, out: DoubleArray) {
        val fx = (x - 0.5).coerceIn(0.0, f.w - 1.001); val fy = (y - 0.5).coerceIn(0.0, f.h - 1.001)
        val ix = fx.toInt(); val iy = fy.toInt(); val ax = fx - ix; val ay = fy - iy
        val a = f.px[iy * f.w + ix]; val b = f.px[iy * f.w + ix + 1]; val c = f.px[(iy + 1) * f.w + ix]; val d = f.px[(iy + 1) * f.w + ix + 1]
        val wa = (1 - ax) * (1 - ay); val wb = ax * (1 - ay); val wc = (1 - ax) * ay; val wd = ax * ay
        out[0] = ((a shr 16) and 255) * wa + ((b shr 16) and 255) * wb + ((c shr 16) and 255) * wc + ((d shr 16) and 255) * wd
        out[1] = ((a shr 8) and 255) * wa + ((b shr 8) and 255) * wb + ((c shr 8) and 255) * wc + ((d shr 8) and 255) * wd
        out[2] = (a and 255) * wa + (b and 255) * wb + (c and 255) * wc + (d and 255) * wd
    }

    private const val FINE_RAYS = 72
    private val FINE_COS = DoubleArray(FINE_RAYS) { cos(it * 2 * Math.PI / FINE_RAYS) }
    private val FINE_SIN = DoubleArray(FINE_RAYS) { sin(it * 2 * Math.PI / FINE_RAYS) }

    /**
     * مركز كرة ملوّنة بدقة نصف بكسل: ظل الكرة على القماش كان يُحسب جزءاً منها فيبتعد مركزها حتى 3 بكسلات (الكرات الداكنة خصوصاً).
     * الظل قماش أغمق بنفس لونه، فحافة الكرة حيث ينتهي ما ليس «قماشاً مظللاً»؛ ثم دائرة بنصف قطر الكرة المعروف. السوداء لا يميزها
     * اللون عن الظل فتُؤخذ حافتها من السطوع. مقيسة على 1187 قراءة من 22 تسجيلاً مقابل خطوط اللعبة: الخطأ الوسيط 1.09 ← 0.43 بكسل، وأسوأ العُشر 2.56 ← 1.0.
     * skip: بكسلات لا تُقرأ (خطوطنا المرسومة). النتيجة (x, y) أو null.
     */
    fun fineCenter(f: RgbFrame, g: TableGeom, bx: Double, by: Double, skip: (Double, Double) -> Boolean): DoubleArray? {
        val R = g.ballR
        if (bx < R * 2 || by < R * 2 || bx > f.w - R * 2 || by > f.h - R * 2) return null
        val c = DoubleArray(3)
        // لون القماش حول الكرة
        val fr = DoubleArray(FINE_RAYS * 3); val fg = DoubleArray(FINE_RAYS * 3); val fb = DoubleArray(FINE_RAYS * 3); var fn = 0
        for (q in doubleArrayOf(1.5, 1.65, 1.8)) for (a in 0 until FINE_RAYS) {
            val x = bx + q * R * FINE_COS[a]; val y = by + q * R * FINE_SIN[a]
            if (skip(x, y)) continue
            rgbAt(f, x, y, c); fr[fn] = c[0]; fg[fn] = c[1]; fb[fn] = c[2]; fn++
        }
        if (fn < 30) return null
        java.util.Arrays.sort(fr, 0, fn); java.util.Arrays.sort(fg, 0, fn); java.util.Arrays.sort(fb, 0, fn)
        var ur = fr[fn / 2]; var ug = fg[fn / 2]; var ub = fb[fn / 2]
        val fl = sqrt(ur * ur + ug * ug + ub * ub)
        if (fl < 20) return null
        ur /= fl; ug /= fl; ub /= fl
        // كرة سوداء: داخلها داكن وبلا لون
        val vs = DoubleArray(FINE_RAYS * 13); val ds = DoubleArray(FINE_RAYS * 13); var vn = 0
        for (k in 0 until 13) for (a in 0 until FINE_RAYS) {
            val q = (0.2 + k * 0.05) * R
            rgbAt(f, bx + q * FINE_COS[a], by + q * FINE_SIN[a], c)
            val l = c[0] * ur + c[1] * ug + c[2] * ub
            val e0 = c[0] - l * ur; val e1 = c[1] - l * ug; val e2 = c[2] - l * ub
            vs[vn] = max(c[0], max(c[1], c[2])); ds[vn] = sqrt(e0 * e0 + e1 * e1 + e2 * e2); vn++
        }
        java.util.Arrays.sort(vs); java.util.Arrays.sort(ds)
        val black = vs[vn / 2] < 75 && ds[vn / 2] < 30
        // حد منخفض للحافة: رقم الكرة الأبيض قرب حافتها كان يجعل حدّه أعلى من لون الكرة نفسها
        val rim = (if (black) 1.0 else 0.995) * R
        val r0 = 0.70 * R; val dr = 0.25; val nr = ((1.32 - 0.70) * R / dr).toInt() + 1
        val nh = (0.18 * R / dr).toInt()
        val row = DoubleArray(nr); val bad = BooleanArray(nr)
        val ea = IntArray(FINE_RAYS); val ev = DoubleArray(FINE_RAYS)
        var x = bx; var y = by; var good = 0
        for (iter in 0 until 7) {
            var n = 0
            for (a in 0 until FINE_RAYS) {
                var hi = 0.0; var masked = 0
                for (k in 0 until nr) {
                    val r = r0 + k * dr
                    val px = x + r * FINE_COS[a]; val py = y + r * FINE_SIN[a]
                    bad[k] = skip(px, py); if (bad[k] && k < nh) masked++
                    rgbAt(f, px, py, c)
                    val l = c[0] * ur + c[1] * ug + c[2] * ub
                    row[k] = if (black) max(0.0, fl - l) else {
                        val e0 = c[0] - l * ur; val e1 = c[1] - l * ug; val e2 = c[2] - l * ub
                        sqrt(e0 * e0 + e1 * e1 + e2 * e2) + 0.8 * max(0.0, l - fl)
                    }
                    if (k < nh) hi += row[k]
                }
                if (masked > 0) continue
                hi /= nh
                val lvl = if (black) 0.8 * fl else max(26.0, 0.55 * min(hi, 60.0))
                if (hi < (if (black) lvl else 26.0)) continue
                // أقرب نزول تحت الحد إلى محيط الكرة المتوقع
                var best = Double.NaN
                for (k in 0 until nr - 1) if (row[k] >= lvl && row[k + 1] < lvl) {
                    if (bad[k] || bad[k + 1]) { best = Double.NaN; break }
                    val e = r0 + k * dr + dr * (row[k] - lvl) / (row[k] - row[k + 1]) - rim
                    if (best.isNaN() || abs(e) < abs(best)) best = e
                }
                if (best.isNaN()) continue
                ea[n] = a; ev[n] = best; n++
            }
            if (n < 14) return null
            // دائرة بنصف قطر الكرة (يتغير قليلاً: حافة الكرات الفاتحة تبدو أوسع): الإزاحة التي توافق معظم الحافة، وما خالفها
            // (كرة ملاصقة، عصا، ظل) يفقد وزنه
            var dx = 0.0; var dy = 0.0; var dq = 0.0; var s0 = 2.0
            for (round in 0 until 14) {
                var a = 0.3; var b = 0.0; var d = 0.3; var u = 0.0; var v = 0.0; var p = 0.0; var q1 = 0.0; var sw = if (black) 1e9 else 8.0; var t1 = 0.0
                for (i in 0 until n) {
                    val co = FINE_COS[ea[i]]; val si = FINE_SIN[ea[i]]
                    var q = (ev[i] - dx * co - dy * si - dq) / s0
                    if (black && q > 0) q *= 2.5
                    val t = 1 / (1 + q * q); val w = t * t
                    a += w * co * co; b += w * co * si; d += w * si * si; u += w * co * ev[i]; v += w * si * ev[i]
                    p += w * co; q1 += w * si; sw += w; t1 += w * ev[i]
                }
                // حذف مجهول نصف القطر ثم حل الإزاحة
                val a2 = a - p * p / sw; val b2 = b - p * q1 / sw; val d2 = d - q1 * q1 / sw
                val u2 = u - p * t1 / sw; val v2 = v - q1 * t1 / sw
                val det = a2 * d2 - b2 * b2
                if (det < 1e-9) return null
                dx = (u2 * d2 - v2 * b2) / det; dy = (a2 * v2 - b2 * u2) / det
                dq = (t1 - p * dx - q1 * dy) / sw
                s0 = max(0.9, s0 * 0.8)
            }
            good = 0
            for (i in 0 until n) if (abs(ev[i] - dx * FINE_COS[ea[i]] - dy * FINE_SIN[ea[i]] - dq) < 0.8) good++
            x += dx; y += dy
            if (iter >= 2 && hypot(dx, dy) < 0.05) break
        }
        if (good < 14 || hypot(x - bx, y - by) > R * 0.55) return null
        return doubleArrayOf(x, y)
    }

    /** داخل مكان الكرة قماش مكشوف موحد اللون: لا كرة هناك يقيناً (الكرة بلون القماش عليها لمعة ورقم وظل، فلونها غير موحد) */
    fun bareFelt(f: RgbFrame, g: TableGeom, cx: Double, cy: Double): Boolean {
        val rr = g.ballR * 0.75; val r2 = rr * rr
        var n = 0; var rs = 0L; var gs = 0L; var bs = 0L
        for (pass in 0..1) {
            var far = 0
            for (yy in (cy - rr).toInt()..(cy + rr).toInt()) for (xx in (cx - rr).toInt()..(cx + rr).toInt()) {
                if (xx < 0 || yy < 0 || xx >= f.w || yy >= f.h) return false
                val dx = xx + 0.5 - cx; val dy = yy + 0.5 - cy
                if (dx * dx + dy * dy > r2) continue
                val c = f.px[yy * f.w + xx]
                val r = (c shr 16) and 255; val gg = (c shr 8) and 255; val b = c and 255
                if (pass == 0) { if (!isFelt(c, g, 7)) far++; n++; rs += r; gs += gg; bs += b }
                else {
                    val a = r - rs.toDouble() / n; val d = gg - gs.toDouble() / n; val e = b - bs.toDouble() / n
                    if (a * a + d * d + e * e > 18.0 * 18.0) far++
                }
            }
            if (n == 0 || far > n * 0.04) return false
        }
        return true
    }

    /** بُعد لون الكرة عن القماش حولها (وسيط 36 نقطة على دائرة 1.6 نصف قطر): الكرات الحقيقية ≥ 60، وشعار الطاولة ≤ 37 */
    fun feltShift(f: RgbFrame, g: TableGeom, b: SeenBall): Double {
        val rs = IntArray(36); val gs = IntArray(36); val bs = IntArray(36); var n = 0
        for (i in 0 until 36) {
            val a = Math.PI * i / 18
            val x = (b.x + cos(a) * g.ballR * 1.6).toInt(); val y = (b.y + sin(a) * g.ballR * 1.6).toInt()
            if (x < 0 || y < 0 || x >= f.w || y >= f.h) continue
            val c = f.px[y * f.w + x]
            rs[n] = (c shr 16) and 255; gs[n] = (c shr 8) and 255; bs[n] = c and 255; n++
        }
        if (n == 0) return 0.0
        java.util.Arrays.sort(rs, 0, n); java.util.Arrays.sort(gs, 0, n); java.util.Arrays.sort(bs, 0, n)
        val dr = ((b.color shr 16) and 255) - rs[n / 2]; val dg = ((b.color shr 8) and 255) - gs[n / 2]; val db = (b.color and 255) - bs[n / 2]
        return sqrt((dr * dr + dg * dg + db * db).toDouble())
    }

    /** سطوع القماش الآن: وسيط 77 نقطة موزعة على الطاولة (الكرات والخطوط لا تؤثر في الوسيط). لكشف التعتيم (نافذة مفتوحة) */
    fun feltBrightness(f: RgbFrame, g: TableGeom): Int {
        val v = IntArray(77); var n = 0
        for (i in 0 until 11) for (j in 0 until 7) {
            val x = g.pxX(-105.0 + 21.0 * i).toInt(); val y = g.pxY(-51.0 + 17.0 * j).toInt()
            if (x !in 0 until f.w || y !in 0 until f.h) continue
            val c = f.px[y * f.w + x]
            v[n++] = max((c shr 16) and 255, max((c shr 8) and 255, c and 255))
        }
        if (n == 0) return 0
        java.util.Arrays.sort(v, 0, n)
        return v[n / 2]
    }

    /** عدد نقاط شبكة الحركة (كل 3 بكسلات داخل الطاولة) لهذه الأبعاد */
    fun motionSize(f: RgbFrame, g: TableGeom): Int {
        val w = min(f.w - 1, g.right.toInt()) - max(0, g.left.toInt()) + 1
        val h = min(f.h - 1, g.bottom.toInt()) - max(0, g.top.toInt()) + 1
        return if (w <= 0 || h <= 0) 0 else ((w + 2) / 3) * ((h + 2) / 3)
    }

    /**
     * كم نقطة على القماش تغيّرت عن المرجع ref (إضاءة كل نقطة)، ثم يصير هذا الإطار هو المرجع. خطوطنا المثبتة لا تتغير فلا تُحسب،
     * والكرة المتحركة تغيّر حوافها حتى لو تحركت بكسلاً أو اثنين
     */
    fun motion(f: RgbFrame, g: TableGeom, ref: ByteArray): Int {
        val x0 = max(0, g.left.toInt()); val x1 = min(f.w - 1, g.right.toInt())
        val y0 = max(0, g.top.toInt()); val y1 = min(f.h - 1, g.bottom.toInt())
        var k = 0; var n = 0
        var y = y0
        while (y <= y1) {
            var i = y * f.w + x0
            val e = y * f.w + x1
            while (i <= e && k < ref.size) {
                val c = f.px[i]
                val v = (((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 4 + (c and 255)) shr 3
                if (abs(v - (ref[k].toInt() and 255)) > 28) n++
                ref[k++] = v.toByte()
                i += 3
            }
            y += 3
        }
        return n
    }

    /** مواضع الجيوب الستة (وحدات الطاولة، كما في المحاكاة) */
    private val POCKET_AT = doubleArrayOf(-130.8, -67.3, 0.0, -72.0, 130.8, -67.3, 130.8, 67.3, 0.0, 72.0, -130.8, 67.3)

    /** بعد نقطة (بكسلات) عن أقرب مركز جيب، بالبكسلات */
    private fun pocketDist(g: TableGeom, x: Double, y: Double): Double {
        var best = Double.MAX_VALUE
        for (p in 0 until 6) best = min(best, hypot(x - g.pxX(POCKET_AT[p * 2]), y - g.pxY(POCKET_AT[p * 2 + 1])))
        return best
    }

    /**
     * لون مسار الكرة = لونها الحقيقي: متوسط بكسلاتها الملوّنة (يتجاهل الرقم الأبيض ولمعة الضوء).
     * بيضاء في الغالب = أبيض، داكنة في الغالب = أسود (الثمانية). نرفع الإضاءة قليلاً فقط ليُرى الخط على القماش.
     */
    private fun lineColorOf(n: Int, white: Int, dark: Int, nSat: Int, r: Long, g: Long, b: Long,
                            farSat: Int = 0, fr: Long = 0L, fg: Long = 0L, fb: Long = 0L): Int {
        // الكرة المخططة قد يظهر منها شريط ملوّن صغير فقط: يكفي 6% ملوّنة حتى لا يُرسم مسارها أبيض كالبيضاء
        if (nSat >= n * 0.06 && nSat >= 3) return brighten(r / nSat, g / nSat, b / nSat)
        if (dark >= n * 0.4) return 0x101010
        // كرة لونها قريب من لون القماش (11 و15 و7 الحمراء/البنية على طاولة طوكيو الحمراء...): ألوانها تُعدّ «قماشاً»
        // فكان مسارها يُرسم أبيض كأنها البيضاء. لونها = بكسلاتها الملوّنة المختلفة بوضوح عن القماش المجاور لها
        if (farSat >= n * 0.06 && farSat >= 3) return brighten(fr / farSat, fg / farSat, fb / farSat)
        return 0xFFFFFF
    }

    /** نرفع الإضاءة قليلاً فقط ليُرى الخط على القماش */
    private fun brighten(r0: Long, g0: Long, b0: Long): Int {
        var rr = r0.toInt(); var gg = g0.toInt(); var bb = b0.toInt()
        val mx = max(rr, max(gg, bb))
        if (mx in 1 until 170) {
            val k = 170.0 / mx
            rr = min(255, (rr * k).toInt()); gg = min(255, (gg * k).toInt()); bb = min(255, (bb * k).toInt())
        }
        return (rr shl 16) or (gg shl 8) or bb
    }

    // ---------- شريط القوة ----------

    /**
     * شريط القوة على يسار الطاولة: بداخله صورة عصا لونها خشبي فاتح؛ عند السحب تنزل العصا وتصبح خلفية الشريط
     * صفراء ثم برتقالية. نجد العمود الذي فيه أطول خط بلون العصا، فرأس العصا = أعلى الخط، والقاعدة = أسفله.
     */
    private fun barStick(c: Int): Boolean {
        val h = hue(c); val sv = sat(c); val v = value(c)
        return h in 6..24 && sv in 80..200 && v >= 180
    }

    /**
     * عمود منتصف صورة العصا داخل شريط القوة (بحث كامل)، أو -1.
     * نعدّ في كل عمود البكسلات بلون العصا التي ليس على جانبيها (±0.55 نصف قطر) لون العصا: العصا ضيقة،
     * أما الأسهم الفاتحة المرسومة في الشريط الأصفر/البرتقالي فعريضة. ثم منتصف الأعمدة القوية (لا حافة العصا).
     */
    /**
     * أقرب بعد ممكن لشريط القوة عن منتصف الطاولة (وحدات الطاولة). مقيس من 51 تسجيلاً و15 صورة طاولة، بكل أنواع الشريط يميناً
     * ويساراً: منتصف الشريط عند 170..175 دائماً. وما قبل ذلك ليس شريطاً: إطار الطاولة الخشبي حتى 141.5، ومجرى الكرات الساقطة 148..160.
     * كان البحث يشمل طرف الإطار (138..141)، فعلى طاولة إطارها خشب فاتح يُؤخذ طرف الإطار مكان الشريط حين يغيب الشريط في دور الخصم
     */
    private const val BAR_MIN = 161.0

    /** أعمدة الشاشة خارج الطاولة حيث قد يكون شريط القوة: يسارها أو يمينها (إعداد «مكان شريط قوة الضربة» في اللعبة) */
    private fun barColumns(f: RgbFrame, g: TableGeom): IntArray {
        val x1 = g.pxX(-BAR_MIN).toInt().coerceIn(0, f.w)
        val x2 = g.pxX(BAR_MIN).toInt().coerceIn(0, f.w)
        val out = IntArray(max(0, x1) + max(0, f.w - x2))
        var k = 0
        for (x in 0 until x1) out[k++] = x
        for (x in x2 until f.w) out[k++] = x
        return out
    }

    private fun barColumn(f: RgbFrame, g: TableGeom, x: Int): Boolean {
        return x in 0 until f.w && (x < g.pxX(-BAR_MIN) || x >= g.pxX(BAR_MIN))
    }

    fun findPowerBarX(f: RgbFrame, g: TableGeom): Int {
        val R = g.ballR
        val cols = barColumns(f, g)
        if (cols.size < 4) return -1
        val y0 = max(0, (g.top - R * 8).toInt()); val y1 = min(f.h - 1, (g.bottom + R * 8).toInt())
        val side = max(4, (R * 0.55).toInt())
        val cnt = IntArray(f.w)
        val runTop = IntArray(f.w)
        // أطول امتداد متصل (فجوات ≤2) لا مجموع البكسلات: عصا الشريط خط متصل طويل، أما زخارف إطار الطاولة الخشبية
        // (سيدني، لشبونة) فقطع متفرقة كان مجموعها يتفوق أحياناً فينتقل عمود الشريط إليها وتتجمد القوة
        for (x in cols) {
            var best = 0; var run = 0; var gap = 0; var start = y0; var bestStart = y0
            var y = y0
            while (y <= y1) {
                val row = y * f.w
                if (barStick(f.px[row + x]) && !(x - side >= 0 && barStick(f.px[row + x - side])) && !(x + side < f.w && barStick(f.px[row + x + side]))) {
                    if (run == 0) start = y
                    run += 1 + gap; gap = 0
                    if (run > best) { best = run; bestStart = start }
                } else if (run > 0) {
                    gap++
                    if (gap > 2) { run = 0; gap = 0 }
                }
                y++
            }
            cnt[x] = best; runTop[x] = bestStart
        }
        val minRun = (g.bottom - g.top) * 0.18
        fun centre(bx: Int): Int {
            val bc = cnt[bx]
            var l = bx; var r = bx
            while (l - 1 >= 0 && cnt[l - 1] >= bc * 0.7) l--
            while (r + 1 < f.w && cnt[r + 1] >= bc * 0.7) r++
            return (l + r) / 2
        }
        // يسار الطاولة أولاً (المكان الافتراضي، وكما كان تماماً)
        var bx = -1; var bc = 0
        for (x in cols) if (x < g.left && cnt[x] > bc) { bc = cnt[x]; bx = x }
        if (bx >= 0 && bc >= minRun) return centre(bx)
        // يمين الطاولة (إن نُقل الشريط هناك من الإعدادات): يُشترط رأس العصا الأبيض الضيق أعلى الامتداد، لأن إطارات بعض
        // الطاولات الخشبية ومجرى الكرات الساقطة على اليمين تعطي امتداداً بنياً طويلاً بلا رأس
        bx = -1; bc = 0
        for (x in cols) if (x > g.right && cnt[x] > bc) { bc = cnt[x]; bx = x }
        if (bx < 0 || bc < minRun) return -1
        val cx = centre(bx)
        val top = runTop[bx]
        val maxW = max(6, (R * 0.9).toInt())
        // (بين الرأس الأبيض والخشب حلقة سوداء ≈ 1.1 نصف قطر: هامش يكفي كل أحجام الشاشات)
        var y = max(0, top - (R * 1.9).toInt())
        while (y <= min(f.h - 1, top + (R * 0.3).toInt())) {
            val c = f.px[y * f.w + cx]
            if (sat(c) <= 70 && value(c) >= 180) {
                var l = cx; var r = cx
                while (l - 1 >= 0 && cx - (l - 1) <= maxW && sat(f.px[y * f.w + l - 1]) <= 70 && value(f.px[y * f.w + l - 1]) >= 180) l--
                while (r + 1 < f.w && (r + 1) - cx <= maxW && sat(f.px[y * f.w + r + 1]) <= 70 && value(f.px[y * f.w + r + 1]) >= 180) r++
                if (r - l + 1 <= maxW) return cx
            }
            y++
        }
        return -1
    }

    fun readPower(f: RgbFrame, g: TableGeom, hintX: Int = -1): PowerRead? =
        readStick(f, g, hintX) ?: readSlider(f, g, hintX)

    private fun readStick(f: RgbFrame, g: TableGeom, hintX: Int): PowerRead? {
        val R = g.ballR
        val y0 = max(0, (g.top - R * 8).toInt()); val y1 = min(f.h - 1, (g.bottom + R * 8).toInt())
        fun stick(c: Int): Boolean = barStick(c)
        fun ferrule(c: Int): Boolean = sat(c) <= 70 && value(c) >= 180
        // موضع الشريط ثابت على الشاشة: العمود المعروف كما هو (لا نزحزحه إطاراً بعد إطار)، وإلا بحث كامل
        val bestX = if (barColumn(f, g, hintX)) hintX else findPowerBarX(f, g)
        if (bestX < 0) return null
        // قاعدة الشريط: أدنى بكسل بلون العصا في العمود
        var bottom = -1
        run {
            var y = y1
            while (y >= y0) { if (stick(f.px[y * f.w + bestX])) { bottom = y; break }; y-- }
        }
        // قاعدة العصا لمرجع السكون: أدنى بكسل تعلوه عصا متصلة طويلة (العصا في السكون تملأ الشريط). عصا اللعبة المائلة حين
        // تعبر هذا العمود تحت الشريط قطعة قصيرة فيه، فلا تُحسب قاعدة (كانت تُطيل الشريط فتُقرأ القوة أقل من الحقيقية)
        var restBottom = -1
        if (bottom >= 0) run {
            val minRun = max(12, (R * 3.0).toInt())
            var y = bottom
            while (y >= y0) {
                if (!stick(f.px[y * f.w + bestX])) { y--; continue }
                var top = y; var gap = 0; var yy = y - 1
                while (yy >= y0 && gap <= 2) {
                    if (stick(f.px[yy * f.w + bestX])) { top = yy; gap = 0 } else gap++
                    yy--
                }
                if (y - top + 1 >= minRun) { restBottom = y; break }
                y = top - 1
            }
        }
        if (bottom < 0) return null
        // العصا ضيقة: لونها في العمود ولا يتكرر على جانبيها (الأسهم الفاتحة المرسومة في الشريط عريضة بعرضه)
        val side = max(4, (R * 0.55).toInt())
        val look = max(6, (R * 2.2).toInt())
        // الحلقة البيضاء لرأس العصا ضيقة بعرض العصا؛ دائرة اللمس البيضاء (تسجيل الشاشة) والأسهم المرسومة عريضة
        val maxW = max(6, (R * 0.9).toInt())
        fun tipAt(cx: Int, relaxed: Boolean): Int {
            if (cx < 0 || cx >= f.w) return -1
            fun narrow(y: Int): Boolean {
                if (!stick(f.px[y * f.w + cx])) return false
                val l = cx - side; val r = cx + side
                val sl = l >= 0 && stick(f.px[y * f.w + l])
                val sr = r < f.w && stick(f.px[y * f.w + r])
                return !(sl && sr)
            }
            fun narrowWhite(y: Int): Boolean {
                var l = cx; var r = cx
                while (l - 1 >= 0 && cx - (l - 1) <= maxW && ferrule(f.px[y * f.w + l - 1])) l--
                while (r + 1 < f.w && (r + 1) - cx <= maxW && ferrule(f.px[y * f.w + r + 1])) r++
                return r - l + 1 <= maxW
            }
            // رأس العصا: أول بكسل أبيض من الأعلى (الحلقة البيضاء عند رأس العصا) وتحته العصا مباشرة
            var y = y0
            while (y < bottom) {
                if (ferrule(f.px[y * f.w + cx]) && narrowWhite(y)) {
                    // تحت الحلقة البيضاء: العصا، وقد تسبقها حلقة سوداء. في السحب الكامل للشريط الكلاسيكي لا يظهر تحتها إلا
                    // الحلقة السوداء وقطعة قصيرة من العصا: كانت تُرفض فيُقرأ أعلى القطعة البنية بدل رأس العصا (705 بدل 678)
                    var sticks = 0; var dark = 0
                    for (k in 1..look) {
                        val yy = y + k
                        if (yy > bottom) break
                        val c = f.px[yy * f.w + cx]
                        if (stick(c)) sticks++ else if (value(c) < 130 && sat(c) < 70) dark++
                    }
                    if (sticks >= max(4, look / 3) || (relaxed && sticks >= 3 && sticks + dark >= max(4, look / 3))) return y
                }
                y++
            }
            // احتياطي: من أسفل العصا صعوداً مع تخطي فجوات قصيرة (العصا الضيقة فقط، لا رسومات الشريط العريضة)
            val maxGap = max(6, (R * 2.5).toInt())
            var top = bottom; var gap = 0
            y = bottom
            while (y >= y0) {
                if (narrow(y)) { top = y; gap = 0 } else { gap++; if (gap > maxGap) break }
                y--
            }
            return top
        }
        // وسيط ثلاثة أعمدة متجاورة: قراءة عمود واحد خاطئة (سهم مرسوم، دائرة لمس) لا تحرك الرأس
        val t0 = tipAt(bestX - 1, false); val t1 = tipAt(bestX, false); val t2 = tipAt(bestX + 1, false)
        val tip = max(min(t0, t1), min(max(t0, t1), t2))
        // للشريط الكلاسيكي (يختاره المحرك): رأس العصا مع قبول الحلقة الداكنة تحته (السحب الكامل). الحديث يبقى بالقراءة الأصلية
        val r0 = tipAt(bestX - 1, true); val r1 = tipAt(bestX, true); val r2 = tipAt(bestX + 1, true)
        val tipRelaxed = max(min(r0, r1), min(max(r0, r1), r2))
        if (bottom - tip < 3) return null
        // الخلفية على جانبي العصا: صفراء/برتقالية/حمراء مشبعة = اللاعب يسحب الآن. الشريط الكلاسيكي أضيق (عرضه ≈1.6 نصف قطر):
        // أعمدة قريبة من العصا (±0.45..0.6) تقع داخله، والبعيدة (±0.8..1.0) داخل الشريط الحديث العريض
        var hot = 0; var cnt = 0
        var warm = 0; var wcnt = 0
        // فوق رأس العصا مباشرة: مضاء أثناء السحب (تعبئة الحديث وتدرج الكلاسيكي)، وخلفية اللوحة الداكنة في السكون.
        // litTop: تدرج الكلاسيكي يضيء تدريجياً عند بدء السحب (سطوع ≈55 في السكون ثم 110..150 في أول عُشر ثانية)، فالسحبة الضعيفة
        // أو البطيئة لا تبلغ «اللامع» (150) أبداً وكانت لا تُقرأ. المضاء = دافئ مشبع أسطع بوضوح من سكونه (السكون ≤ 110)،
        // في الأعمدة القريبة فقط (الكلاسيكي ضيق: البعيدة تقع على إطاره). وتعبئة الحديث تبدأ صفراء (تدرج ≈36) ثم تحمرّ مع السحب
        var hotTop = 0; var tcnt = 0; var litTop = 0; var lcnt = 0
        val ty0 = max(y0, tip - (R * 3).toInt()); val ty1 = tip - 2
        val offs = intArrayOf(-(R * 1.0).roundToInt(), -(R * 0.8).roundToInt(), -(R * 0.6).roundToInt(), -(R * 0.45).roundToInt(),
            (R * 0.45).roundToInt(), (R * 0.6).roundToInt(), (R * 0.8).roundToInt(), (R * 1.0).roundToInt())
        val wy0 = (tip + R).toInt(); val wy1 = (bottom - R).toInt()
        for ((k, dx) in offs.withIndex()) {
            val xx = bestX + dx
            if (xx !in 0 until f.w) continue
            val inner = k in 2..5
            var yy = y0
            while (yy <= bottom) {
                val c = f.px[yy * f.w + xx]
                val h = hue(c); val sv = sat(c); val v = value(c)
                val isHot = sv >= 200 && v >= 150 && (h <= 32 || h >= 170)
                if (!inner) { if (isHot) hot++; cnt++ }
                if (yy in ty0..ty1) {
                    tcnt++; if (isHot) hotTop++
                    if (inner) { lcnt++; if (sv >= 170 && v >= 115 && (h <= 42 || h >= 170)) litTop++ }
                }
                // الكلاسيكي في السكون: تدرجه معتم (أحمر/برتقالي مشبع داكن) بجانب العصا؛ الحديث أزرق داكن
                if (inner && yy in wy0..wy1) { wcnt++; if (sv >= 170 && v in 25..110 && (h <= 35 || h >= 170)) warm++ }
                yy += 3
            }
        }
        // pulling: الشرط الأصلي (أعمدة الشريط الحديث العريض على طوله) كما هو. pullTop: ما فوق الرأس مضاء، للشريط الكلاسيكي،
        // وللحديث في السحبة الضعيفة فقط (يقرره المحرك): في الحديث لحظة الإفلات تختفي العصا فيُقرأ رأس كاذب من الأسهم المرسومة
        val pulling = cnt > 0 && hot >= cnt * 0.3
        val pullTop = tcnt >= 8 && (hotTop >= tcnt * 0.3 || (lcnt >= 6 && litTop >= lcnt * 0.5))
        val kind = if (pulling || pullTop) -1 else if (wcnt > 0 && warm >= wcnt * 0.5) 1 else 0
        return PowerRead(bestX, tip.toDouble(), bottom.toDouble(), pulling, restBottom.toDouble(), kind, pullTop, tipRelaxed.toDouble())
    }

    /**
     * «شريط التمرير»: لا صورة عصا، بل مقبض رمادي فاتح عريض (بعرض المجرى) يُسحب داخل مجرى داكن، وفوقه تعبئة صفراء/حمراء
     * أثناء السحب. نبحث عن المقبض: صف علوي وصف سفلي رماديان بعرض المجرى (≥3.3 نصف قطر؛ دائرة اللمس أضيق) بينهما
     * 1.8..4.6 نصف قطر (≈3.7)، وتحته لا تعبئة ولا رمادي فاتح، وفوقه ليس رمادياً (عجلة التصويب رمادية فوق وتحت).
     * قاع المجرى: آخر صف داكن قبل حافة الإطار الفاتحة الرفيعة، يُقرأ في السكون فقط ولا يُقرأ إن غطاه إصبع اللاعب.
     */
    private fun readSlider(f: RgbFrame, g: TableGeom, hintX: Int): PowerRead? {
        val R = g.ballR
        val y0 = max(0, (g.top - R * 8).toInt()); val y1 = min(f.h - 1, (g.bottom + R * 8).toInt())
        fun grey(c: Int) = sat(c) <= 60 && value(c) >= 140
        fun hotPx(c: Int) = sat(c) >= 150 && value(c) >= 140 && (hue(c) <= 35 || hue(c) >= 170)
        // أطول امتداد رمادي أفقي يمر بالعمود x في الصف y (فجوات ≤2): يعيد (يسار، يمين) أو null
        fun greyRun(x: Int, y: Int): IntArray? {
            val row = y * f.w
            if (!grey(f.px[row + x])) return null
            var l = x; var gap = 0; var xx = x - 1
            while (xx >= 0 && x - xx <= R * 5) { if (grey(f.px[row + xx])) { l = xx; gap = 0 } else if (++gap > 2) break; xx-- }
            var r = x; gap = 0; xx = x + 1
            while (xx < f.w && xx - x <= R * 5) { if (grey(f.px[row + xx])) { r = xx; gap = 0 } else if (++gap > 2) break; xx++ }
            return intArrayOf(l, r)
        }
        val minW = R * 3.3; val maxW = R * 5.0
        class Cand(val x: Int, val top: Int, val bot: Int, val l: Int, val r: Int)
        fun handleAt(x: Int): Cand? {
            if (x !in 0 until f.w) return null
            var y = y0
            while (y < y1) {
                val a = greyRun(x, y)
                if (a != null && a[1] - a[0] + 1 >= minW && a[1] - a[0] + 1 <= maxW) {
                    // الحافة السفلية للمقبض: صف رمادي عريض بنفس الامتداد تقريباً
                    var bot = -1
                    var yy = y + (R * 1.8).toInt()
                    val ye = min(y1, y + (R * 4.6).toInt())
                    while (yy <= ye) {
                        val b = greyRun(x, yy)
                        if (b != null && abs(b[0] - a[0]) <= R * 0.4 && abs(b[1] - a[1]) <= R * 0.4) bot = yy
                        yy++
                    }
                    if (bot > 0) {
                        // تحت المقبض: لا تعبئة (المجرى الداكن، أو إطار المجرى عند السحب الكامل). فوقه: ليس رمادياً فاتحاً
                        // (تعبئة السحب، أو غطاء المجرى المعتم في السكون)؛ عجلة التصويب الرمادية المخططة رمادية فوق وتحت
                        var bad = 0; var n = 0; var light = 0
                        var q = bot + 3
                        while (q <= min(y1, bot + (R * 1.2).toInt())) {
                            val c = f.px[q * f.w + x]; if (hotPx(c)) bad++; if (value(c) >= 100) light++; n++; q += 2
                        }
                        if (light >= n * 0.4) bad = n
                        // يمين الطاولة: يُشترط مجرى داكن تحت المقبض (لا عناصر الواجهة الأخرى هناك)
                        if (x > g.right) {
                            var dk = 0; var nd = 0; var qq = bot + 3
                            while (qq <= min(y1, bot + (R * 1.2).toInt())) { if (value(f.px[qq * f.w + x]) <= 56) dk++; nd++; qq += 2 }
                            if (nd > 0 && dk < nd / 2) bad = n
                        }
                        var gAbove = 0; var na = 0
                        q = max(y0, y - (R * 1.2).toInt())
                        while (q <= y - 3) { if (grey(f.px[q * f.w + x])) gAbove++; na++; q += 2 }
                        if ((n == 0 || bad <= n / 4) && (na == 0 || gAbove < na / 2)) return Cand(x, y, bot, a[0], a[1])
                    }
                    y = y + (R * 0.5).toInt() + 1
                    continue
                }
                y++
            }
            return null
        }
        var best: Cand? = null
        if (barColumn(f, g, hintX)) {
            for (dx in intArrayOf(0, -2, 2)) { best = handleAt(hintX + dx); if (best != null) break }
        } else {
            val cols = barColumns(f, g)
            val step = max(2, (R * 0.8).toInt())
            var k = 4
            while (k < cols.size && best == null) { best = handleAt(cols[k]); k += step }
        }
        val h = best ?: return null
        val cx = (h.l + h.r) / 2
        val hh = h.bot - h.top
        // التعبئة فوق المقبض = سحب
        var hot = 0; var n = 0
        for (dx in intArrayOf(-(R * 0.8).toInt(), 0, (R * 0.8).toInt())) {
            if (cx + dx !in 0 until f.w) continue
            var q = max(y0, h.top - (R * 1.6).toInt())
            while (q < h.top - 2) { val c = f.px[q * f.w + cx + dx]; if (hotPx(c)) hot++; n++; q += 2 }
        }
        val pulling = n > 0 && hot >= n * 0.5
        // قاع المجرى في السكون: المجرى داكن جداً وينتهي بحافة إطار فاتحة رفيعة (≤نصف قطر) تحتها خلفية اللوحة الداكنة.
        // دائرة اللمس البيضاء (إصبع اللاعب) قد تقطع المجرى: كتلة بيضاء (≥140) مع حلقتها المتوسطة تُتخطى ولا تُعد إطاراً
        var trackBottom = -1
        if (!pulling) {
            var q = h.bot + 2; var last = -1
            val maxMid = max(2, (R * 1.0).toInt())
            while (q <= y1) {
                // (خطوط التقسيم الباهتة داخل المجرى ≈51 تُحسب من المجرى)
                val v = value(f.px[q * f.w + cx])
                if (v <= 56) { last = q; q++; continue }
                // صفوف غير داكنة: طولها ووجود بياض فيها
                var e = q; var white = false
                while (e <= y1 && value(f.px[e * f.w + cx]) > 56) { if (value(f.px[e * f.w + cx]) >= 140) white = true; e++ }
                if (!white && e - q <= maxMid && last > 0) break   // حافة الإطار السفلية
                if (e - q > R * 3.2) { if (white) last = -1; break } // إصبع فوق قاع المجرى: لا قاع موثوق من هذا الإطار
                q = e
            }
            trackBottom = last
        }
        val restBottom = if (trackBottom > 0) (trackBottom - hh).toDouble() else -1.0
        return PowerRead(cx, h.top.toDouble(), trackBottom.toDouble(), pulling, restBottom, 2)
    }

    // ---------- خط التصويب ----------

    private fun whiteAt(f: RgbFrame, x: Double, y: Double): Boolean {
        val ix = x.roundToInt(); val iy = y.roundToInt()
        if (ix < 0 || iy < 0 || ix >= f.w || iy >= f.h) return false
        return isWhite(f.px[iy * f.w + ix])
    }

    private fun valueAt(f: RgbFrame, x: Double, y: Double): Int {
        val ix = x.roundToInt(); val iy = y.roundToInt()
        if (ix < 0 || iy < 0 || ix >= f.w || iy >= f.h) return 0
        return value(f.px[iy * f.w + ix])
    }

    private fun rad(deg: Double) = Math.toRadians(deg)

    /** للاختبار فقط */
    var aimDebug: ((String) -> Unit)? = null

    /** نسبة البياض على شعاع من (cx,cy) بزاوية a بين r0 و r1، مع شريط عرضي ±band. */
    private fun rayScore(f: RgbFrame, cx: Double, cy: Double, a: Double, r0: Double, r1: Double, band: Int): Double {
        val ca = cos(a); val sa = sin(a); val nx = -sa; val ny = ca
        var hit = 0; var n = 0
        var r = r0
        while (r < r1) {
            var any = false
            for (o in -band..band) if (whiteAt(f, cx + r * ca + o * nx, cy + r * sa + o * ny)) { any = true; break }
            if (any) hit++
            n++
            r += 1.0
        }
        return if (n == 0) 0.0 else hit.toDouble() / n
    }

    /**
     * طول الخط الأبيض المتصل على شعاع يبدأ قرب r0 (بكسلات).
     * lead: المسافة المسموحة قبل أول بكسل أبيض (ظل الكرة)، maxGap: أطول فجوة داخل الخط.
     */
    private fun whiteRun(f: RgbFrame, cx: Double, cy: Double, a: Double, r0: Double, rMax: Double, band: Int, maxGap: Double, lead: Double = 2.0): Double {
        val ca = cos(a); val sa = sin(a); val nx = -sa; val ny = ca
        var r = r0
        var first = -1.0; var end = r0; var gap = 0.0
        while (r < rMax) {
            var any = false
            for (o in -band..band) if (whiteAt(f, cx + r * ca + o * nx, cy + r * sa + o * ny)) { any = true; break }
            if (any) {
                if (first < 0) first = r
                end = r; gap = 0.0
            } else if (first < 0) {
                if (r - r0 > lead) return 0.0
            } else {
                gap += 1.0
                if (gap > maxGap) break
            }
            r += 1.0
        }
        return if (first < 0) 0.0 else end - r0
    }

    /**
     * خط من خطوط اللعبة نفسها: قلب أبيض تحيط به حافة داكنة من الجهتين. خطوطنا المرسومة بلا حافة، فلا تُحسب أبداً
     * (وإلا لقسنا خطنا نحن بدل خط اللعبة، فيتأرجح القياس بين إطار وآخر).
     */
    private fun outlinedAt(f: RgbFrame, x: Double, y: Double, nx: Double, ny: Double, dark: Int): Boolean {
        if (!whiteAt(f, x, y)) return false
        var a = false; var b = false
        for (o in doubleArrayOf(2.0, 3.0, 4.0)) {
            if (!a) { val v = valueAt(f, x + o * nx, y + o * ny); if (v in 1 until dark) a = true }
            if (!b) { val v = valueAt(f, x - o * nx, y - o * ny); if (v in 1 until dark) b = true }
        }
        return a && b
    }

    private fun gameLineRun(f: RgbFrame, g: TableGeom, cx: Double, cy: Double, a: Double, r0: Double, rMax: Double, maxGap: Double, lead: Double): Double {
        val ca = cos(a); val sa = sin(a); val nx = -sa; val ny = ca
        val dark = g.darkVal
        var r = r0
        var first = -1.0; var end = r0; var gap = 0.0
        while (r < rMax) {
            var any = false
            for (o in doubleArrayOf(0.0, -1.0, 1.0)) if (outlinedAt(f, cx + r * ca + o * nx, cy + r * sa + o * ny, nx, ny, dark)) { any = true; break }
            if (any) {
                if (first < 0) first = r
                end = r; gap = 0.0
            } else if (first < 0) {
                if (r - r0 > lead) return 0.0
            } else {
                gap += 1.0
                if (gap > maxGap) break
            }
            r += 1.0
        }
        return if (first < 0) 0.0 else end - r0
    }

    /**
     * خط اللعبة الأبيض بملاءمة حرة (ميل + إزاحة)، دون افتراض أنه يمر بمركزنا للبيضاء.
     * الخط هو مسار مركز البيضاء الحقيقي، ودقته (مئات العينات، انحراف ~0.05 بكسل) أعلى بكثير من مركز أي دائرة نقيسها:
     * خطأ أقل من بكسل في مركز البيضاء كان يحرف التصويب حتى 0.4 درجة (قيس على تسجيلات حقيقية: 19 من 54 ضربة > 0.1 درجة).
     * العينة = منتصف القلب الأبيض بين عبورين مستكملين لنصف المسافة بين قمته والحافة الداكنة، ويُشترط وجود الحافتين الداكنتين
     * (خطوطنا المرسومة بلا حواف داكنة فلا تُحتسب). ثم ملاءمة بالمربعات الصغرى مع إسقاط الشواذ.
     * يعيد [الزاوية، إزاحة الخط عمودياً على a عند r=0، عدد العينات، جذر متوسط مربع البواقي] أو null.
     */
    private fun fitLineFree(f: RgbFrame, cx: Double, cy: Double, a: Double, rA: Double, rB: Double, dark: Int, win: Double = 6.0): DoubleArray? {
        if (rB - rA < 24.0) return null
        val ca = cos(a); val sa = sin(a); val nx = -sa; val ny = ca
        // عينة كل 1.5 بكسل، وعلى الخطوط الطويلة ~240 عينة تكفي (الدقة لا تتغير، والحساب أقل على الهاتف)
        val step = max(1.5, (rB - rA) / 240.0)
        val cap = ((rB - rA) / step).toInt() + 2
        val rrs = DoubleArray(cap); val offs = DoubleArray(cap); var m = 0
        val nK = (win * 4).toInt()
        val vals = DoubleArray(2 * nK + 1)
        var rr = rA
        while (rr < rB && m < cap) {
            val bx = cx + rr * ca; val by = cy + rr * sa
            var peak = -1; var pv = -1.0
            for (k in 0..2 * nK) {
                val o = (k - nK) * 0.25
                val v = minChannelAt(f, bx + o * nx, by + o * ny)
                vals[k] = v
                if (v > pv) { pv = v; peak = k }
            }
            if (pv >= 170.0 && peak > 4 && peak < 2 * nK - 4 &&
                whiteAt(f, bx + (peak - nK) * 0.25 * nx, by + (peak - nK) * 0.25 * ny)) {
                // أدنى قيمة على كل جانب قرب القلب (الحافة الداكنة)
                var loK = peak; while (loK > 0 && vals[loK - 1] < vals[loK] + 0.01) loK--
                var hiK = peak; while (hiK < 2 * nK && vals[hiK + 1] < vals[hiK] + 0.01) hiK++
                val vLo = vals[loK]; val vHi = vals[hiK]
                val oLo = (loK - nK) * 0.25; val oHi = (hiK - nK) * 0.25
                // الحافتان داكنتان فعلاً (سطوع أقل من القماش): خط اللعبة، لا خطوطنا المرسومة ولا حافة كرة
                val okEdges = loK > 0 && hiK < 2 * nK && oHi - oLo <= 9.0 &&
                    valueAt(f, bx + oLo * nx, by + oLo * ny) in 1 until dark &&
                    valueAt(f, bx + oHi * nx, by + oHi * ny) in 1 until dark
                if (okEdges) {
                    val tL = (pv + vLo) / 2; val tH = (pv + vHi) / 2
                    var k1 = peak; while (k1 > loK && vals[k1 - 1] >= tL) k1--
                    var k2 = peak; while (k2 < hiK && vals[k2 + 1] >= tH) k2++
                    if (k1 > loK && k2 < hiK) {
                        val eL = (k1 - nK) * 0.25 - 0.25 * (vals[k1] - tL) / (vals[k1] - vals[k1 - 1])
                        val eH = (k2 - nK) * 0.25 + 0.25 * (vals[k2] - tH) / (vals[k2] - vals[k2 + 1])
                        val width = eH - eL
                        if (width in 0.75..5.0) { rrs[m] = rr; offs[m] = (eL + eH) / 2; m++ }
                    }
                }
            }
            rr += step
        }
        if (m < 12) return null
        val use = BooleanArray(m) { true }
        var s = 0.0; var c0 = 0.0; var rms = 0.0; var used = m
        for (iter in 0 until 4) {
            var n = 0.0; var sr = 0.0; var srr = 0.0; var so = 0.0; var sro = 0.0
            for (i in 0 until m) if (use[i]) { n += 1; sr += rrs[i]; srr += rrs[i] * rrs[i]; so += offs[i]; sro += rrs[i] * offs[i] }
            val den = n * srr - sr * sr
            if (n < 12 || abs(den) < 1e-9) return null
            s = (n * sro - sr * so) / den
            c0 = (so - s * sr) / n
            var ss = 0.0
            for (i in 0 until m) if (use[i]) { val r = offs[i] - c0 - s * rrs[i]; ss += r * r }
            rms = sqrt(ss / n)
            val lim = max(0.3, 3 * rms)
            var changed = false; used = 0
            for (i in 0 until m) {
                val r = abs(offs[i] - c0 - s * rrs[i])
                val u = r <= lim
                if (u != use[i]) { use[i] = u; changed = true }
                if (u) used++
            }
            if (!changed) break
        }
        if (used < max(12, (m * 0.6).toInt())) return null
        return doubleArrayOf(a + kotlin.math.atan(s), c0, used.toDouble(), rms)
    }

    /** يحسّن زاوية خط أبيض يمر بالنقطة (cx,cy): مركز الخط عرضياً على طوله، ثم ملاءمة خط مستقيم يمر بالنقطة. */
    private fun refineThrough(f: RgbFrame, cx: Double, cy: Double, a: Double, rA: Double, rB: Double, dark: Int = -1): Double {
        val ca = cos(a); val sa = sin(a); val nx = -sa; val ny = ca
        var sw = 0.0; var swrr = 0.0; var swro = 0.0
        var rr = rA
        if (dark > 0) {
            // خط اللعبة فقط: قلب أبيض محاط بحافة داكنة من الجهتين. حيث تلمسه خطوطنا (بلا حافة) نتجاهل الموضع،
            // فلا تنحرف الزاوية حين يعبر أحد مساراتنا خط التصويب
            val wb = BooleanArray(33)
            while (rr < rB) {
                for (k in 0..32) { val o = (k - 16) * 0.25; wb[k] = whiteAt(f, cx + rr * ca + o * nx, cy + rr * sa + o * ny) }
                var c = -1
                for (d in 0..16) { if (wb[16 - d]) { c = 16 - d; break }; if (wb[16 + d]) { c = 16 + d; break } }
                if (c >= 0) {
                    var lo = c; var hi = c
                    while (lo > 0 && wb[lo - 1]) lo--
                    while (hi < 32 && wb[hi + 1]) hi++
                    val oLo = (lo - 16) * 0.25 - 1.5; val oHi = (hi - 16) * 0.25 + 1.5
                    val vLo = valueAt(f, cx + rr * ca + oLo * nx, cy + rr * sa + oLo * ny)
                    val vHi = valueAt(f, cx + rr * ca + oHi * nx, cy + rr * sa + oHi * ny)
                    val width = (hi - lo) * 0.25
                    if (lo > 0 && hi < 32 && width in 0.75..5.0 && vLo in 1 until dark && vHi in 1 until dark) {
                        val off = ((lo + hi) / 2.0 - 16) * 0.25
                        sw += 1.0; swrr += rr * rr; swro += rr * off
                    }
                }
                rr += 1.5
            }
            if (sw >= 6 && swrr > 0.0) return a + kotlin.math.atan(swro / swrr)
            sw = 0.0; swrr = 0.0; swro = 0.0; rr = rA
        }
        while (rr < rB) {
            var cnt = 0; var sum = 0.0
            for (o10 in -40..40) {
                val o = o10 / 10.0
                if (whiteAt(f, cx + rr * ca + o * nx, cy + rr * sa + o * ny)) { cnt++; sum += o }
            }
            // عرض الخط الحقيقي بضعة بكسلات؛ أعرض من ذلك يعني تقاطعاً مع شيء آخر فنتجاهله
            if (cnt in 6..60) {
                val off = sum / cnt
                sw += 1.0; swrr += rr * rr; swro += rr * off
            }
            rr += 1.5
        }
        if (sw < 4 || swrr <= 0.0) return a
        return a + kotlin.math.atan(swro / swrr)
    }

    /**
     * دائرة اللعبة الشبحية عند (x,y): حلقة بيضاء بنصف قطر الكرة تقريباً، تحيط بها حافة داكنة.
     * الحافة الداكنة تميّزها عن حلقاتنا المرسومة (لا حافة لها). يعيد 0..1.
     */
    /**
     * نسبة البياض «الرفيع» على محيط الدائرة (أفضل نصف قطر قرب R): بياض على المحيط لا يمتد للداخل.
     * الدائرة الشبحية وحلقاتنا المرسومة حلقة رفيعة حول المحيط (≥ 0.33 في التسجيلات)، أما الكرة بلون القماش فلا بياض على
     * محيطها إلا لمعة أو خط يمسّها (≤ 0.25)، وغطاء الكرة المخططة الأبيض سميك يمتد للداخل فلا يُعد (≤ 0.10)
     */
    private fun thinRing(f: RgbFrame, g: TableGeom, x: Double, y: Double): Double {
        val R = g.ballR
        var best = 0
        for (rad in doubleArrayOf(0.84, 0.92, 1.0)) {
            var hit = 0
            for (k in 0 until 40) {
                val ang = k * Math.PI * 2 / 40; val c = cos(ang); val s = sin(ang)
                if (whiteAt(f, x + rad * R * c, y + rad * R * s) && !whiteAt(f, x + (rad - 0.3) * R * c, y + (rad - 0.3) * R * s)) hit++
            }
            if (hit > best) best = hit
        }
        return best / 40.0
    }

    private fun ghostRing(f: RgbFrame, g: TableGeom, x: Double, y: Double, dark: Int = g.darkVal): Double {
        val R = g.ballR
        // داخل الحلقة قماش (تعبره خطوط اللعبة فقط): إن كان أبيض في معظمه فهذه كرة بيضاء لا حلقة
        var inner = 0
        for (k in 0 until 24) {
            val ang = k * Math.PI * 2 / 24
            if (whiteAt(f, x + 0.5 * R * cos(ang), y + 0.5 * R * sin(ang))) inner++
        }
        if (inner > 10) return 0.0
        var best = 0.0
        for (rad in doubleArrayOf(0.84, 0.92, 1.0)) {
            var hit = 0; var edge = 0
            for (k in 0 until 40) {
                val ang = k * Math.PI * 2 / 40
                val c = cos(ang); val s = sin(ang)
                if (whiteAt(f, x + rad * R * c, y + rad * R * s)) hit++
                for (e in doubleArrayOf(0.14, 0.22, 0.30)) {
                    val v = valueAt(f, x + (rad + e) * R * c, y + (rad + e) * R * s)
                    if (v in 1 until dark) { edge++; break }
                }
            }
            val sc = (hit + edge * 0.5) / 60.0
            if (sc > best) best = sc
        }
        return best
    }

    /**
     * دائرة «ممنوع» الحمراء (⊘): ترسمها اللعبة بدل الدائرة البيضاء حين تكون أول كرة على خط التصويب غير مسموحة
     * (الكرة السوداء مبكراً أو كرة الخصم). حلقة حمراء بنصف قطر الكرة وداخلها قماش يعبره خط مائل،
     * لا قرص أحمر ممتلئ (الكرة الحمراء). لا خطوط بعدها (لا خط للكرة المستهدفة ولا لانحراف البيضاء).
     */
    private fun redRing(f: RgbFrame, g: TableGeom, x: Double, y: Double): Double {
        val R = g.ballR
        fun red(px: Double, py: Double): Boolean {
            val ix = px.roundToInt(); val iy = py.roundToInt()
            if (ix < 0 || iy < 0 || ix >= f.w || iy >= f.h) return false
            val c = f.px[iy * f.w + ix]
            val r = (c shr 16) and 255; val gg = (c shr 8) and 255; val b = c and 255
            // على القماش الأحمر (طوكيو) القماش نفسه «أحمر»: كان أي موضع على خط التصويب يُقرأ دائرة «ممنوع» فتختفي الخطوط
            // أو يُقرأ تصويب قصير خاطئ. لون القماش ليس حلقة
            return r >= 120 && r - max(gg, b) >= 80 && !isFelt(c, g, 12)
        }
        var inner = 0
        for (k in 0 until 16) { val a = k * Math.PI / 8 + 0.1; if (red(x + 0.5 * R * cos(a), y + 0.5 * R * sin(a))) inner++ }
        if (inner > 6) return 0.0
        var best = 0.0
        for (rad in doubleArrayOf(0.9, 0.97, 1.04)) {
            var hit = 0
            for (k in 0 until 40) { val a = k * Math.PI / 20; if (red(x + rad * R * cos(a), y + rad * R * sin(a))) hit++ }
            best = max(best, hit / 40.0)
        }
        return best
    }

    /** هل المرشح جزء من علامة «ممنوع» (⊘) مركزها هنا أو قريب جداً */
    private fun forbiddenNear(f: RgbFrame, g: TableGeom, x: Double, y: Double): Boolean {
        // الحلقة رفيعة: خطوة 1/14 نصف قطر (≈ بكسل واحد) كي لا تفلت بين موضعين
        val st = g.ballR / 14.0
        for (i in -6..6) for (j in -6..6) {
            if (i * i + j * j > 38) continue
            if (redRing(f, g, x + i * st, y + j * st) >= 0.75 && signInside(f, g, x + i * st, y + j * st)) return true
        }
        return false
    }

    /**
     * داخل علامة «ممنوع»: خط أحمر مائل يمر بالمركز، وعلى جانبيه قماش. الكرة الحمراء أو العنابية ورقمها الأبيض مواجه للكاميرا
     * محيطها أحمر كامل أيضاً، لكن داخلها رقم أبيض لا قماش (كرة 7 في كسر البداية كانت ستُحذف خطأ)
     */
    private fun signInside(f: RgbFrame, g: TableGeom, x: Double, y: Double): Boolean {
        val R = g.ballR
        fun at(px: Double, py: Double): Int {
            val ix = px.roundToInt(); val iy = py.roundToInt()
            return if (ix < 0 || iy < 0 || ix >= f.w || iy >= f.h) 0 else f.px[iy * f.w + ix]
        }
        // الخط من أسفل اليسار إلى أعلى اليمين
        var line = 0
        for (k in -2..2) {
            val c = at(x + k * 0.1 * R, y - k * 0.1 * R)
            if (((c shr 16) and 255) - max((c shr 8) and 255, c and 255) >= 60) line++
        }
        if (line < 2) return false
        var felt = 0
        for (base in doubleArrayOf(Math.PI / 4, Math.PI * 1.25)) for (da in doubleArrayOf(-0.5, 0.0, 0.5)) for (r in doubleArrayOf(0.35, 0.48, 0.6))
            if (isFelt(at(x + r * R * cos(base + da), y + r * R * sin(base + da)), g, 14)) felt++
        // خطنا المرسوم قد يغطي جزءاً من الخط الأحمر: يكفي نصفه إن كان القماش ظاهراً بوضوح على الجانبين
        return felt >= (if (line >= 3) 6 else 10)
    }

    /** أفضل مركز لدائرة «ممنوع» حمراء على خط التصويب قرب نهايته (rA..rB من الأصل) */
    private fun redRingOnLine(f: RgbFrame, g: TableGeom, ox: Double, oy: Double, a: Double, rA: Double, rB: Double): Ring? {
        val ua = cos(a); val va = sin(a)
        // مسح خشن أولاً (أرخص بكثير): أغلب الحالات لا دائرة حمراء فيها
        var cs = 0.0; var cr = 0.0
        var rr = max(rA, g.ballR * 1.5)
        while (rr <= rB) {
            val sc = redRing(f, g, ox + rr * ua, oy + rr * va)
            if (sc > cs) { cs = sc; cr = rr }
            rr += 2.0
        }
        if (cs < 0.35) return null
        var bs = 0.0; var bx = 0.0; var by = 0.0
        rr = max(max(rA, g.ballR * 1.5), cr - 2.5)
        while (rr <= min(rB, cr + 2.5)) {
            for (o in doubleArrayOf(-1.5, -0.75, 0.0, 0.75, 1.5)) {
                val x = ox + rr * ua - o * va; val y = oy + rr * va + o * ua
                val sc = redRing(f, g, x, y)
                if (sc > bs) { bs = sc; bx = x; by = y }
            }
            rr += 0.5
        }
        return if (bs >= 0.6) Ring(bx, by, bs) else null
    }

    private class Ring(val x: Double, val y: Double, val score: Double)

    /**
     * مركز الكرة البيضاء بدقة أقل من بكسل: حافة القرص الأبيض على 48 شعاعاً (عبور منتصف المسافة بين بياض الكرة
     * ولون القماش، مستكملاً)، ثم مطابقة دائرة بالمربعات الصغرى مع إهمال الأشعة الشاذة (خط التصويب، العصا، كرة ملاصقة).
     * كل زوايا التصويب تُقاس من هذا المركز: نصف بكسل خطأ = ثلث درجة على خط قصير.
     */
    fun refineCueCenter(f: RgbFrame, g: TableGeom, b: SeenBall, maxMove: Double = 0.45): SeenBall {
        val R = g.ballR
        var cx = b.x; var cy = b.y
        val n = 48
        val rs = DoubleArray(n); val ok = BooleanArray(n)
        var rFit = R
        // مراحل خشنة بعتبة واحدة للكرة كلها (تجد الحافة حتى من مركز بعيد نسبياً)، ثم مراحل دقيقة بعتبة لكل شعاع:
        // أسفل الكرة أغمق (ظلال اللعبة ثلاثية الأبعاد)، فالعتبة الواحدة تعبر داخل الحافة هناك وتنقل المركز للأعلى ~0.75 بكسل
        for (pass in 0 until 6) {
            val local = pass >= 3
            var thrG = 0.0
            if (!local) {
                val inner = DoubleArray(n); val outer = DoubleArray(n)
                for (k in 0 until n) {
                    val a = k * Math.PI * 2 / n
                    inner[k] = minChannelAt(f, cx + 0.45 * R * cos(a), cy + 0.45 * R * sin(a))
                    outer[k] = minChannelAt(f, cx + 1.45 * R * cos(a), cy + 1.45 * R * sin(a))
                }
                val inS = inner.sortedArray(); val outS = outer.sortedArray()
                val vin = inS[n / 2]; val vout = outS[n / 2]
                if (vin - vout < 60) return b
                thrG = (vin + vout) / 2
            }
            var good = 0
            for (k in 0 until n) {
                val a = k * Math.PI * 2 / n
                val c = cos(a); val s = sin(a)
                ok[k] = false
                var r: Double; val rEnd: Double; val thr: Double
                if (local) {
                    // نصف المسافة بين لون الكرة عند حافتها ولون القماش خارجها، على هذا الشعاع نفسه
                    val vIn = minChannelAt(f, cx + (rFit - 2.0) * c, cy + (rFit - 2.0) * s)
                    val vOut = minChannelAt(f, cx + (rFit + 2.5) * c, cy + (rFit + 2.5) * s)
                    if (vIn - vOut < 50) continue
                    thr = (vIn + vOut) / 2
                    r = rFit - 2.0; rEnd = rFit + 2.5
                } else {
                    thr = thrG; r = R * 0.55; rEnd = R * 1.45
                }
                var prev = minChannelAt(f, cx + r * c, cy + r * s)
                while (r < rEnd) {
                    val r2 = r + 0.25
                    val v = minChannelAt(f, cx + r2 * c, cy + r2 * s)
                    if (prev >= thr && v < thr) {
                        rs[k] = r + 0.25 * (prev - thr) / (prev - v)
                        ok[k] = true; good++
                        break
                    }
                    prev = v; r = r2
                }
            }
            if (good < 24) return if (local && pass > 3) SeenBall(cx, cy, b.color, b.white, b.score, b.lineColor) else b
            // دائرة بالمربعات الصغرى (نموذج خطي: r = r0 + ex·cos + ey·sin)، ثم إسقاط الأشعة الشاذة بحسب بقاياها
            // (الخط، العصا، كرة ملاصقة) وإعادة الملاءمة. البقايا لا الوسيط: من مركز بعيد تختلف الأنصاف أقطار كثيراً
            val use = BooleanArray(n) { ok[it] }
            if (local) {
                // قرب المركز الصحيح: البداية من الأشعة القريبة من الوسيط (أقوى أمام كرة ملاصقة أو وسادة قريبة)
                val sorted = DoubleArray(good); var j = 0
                for (k in 0 until n) if (ok[k]) sorted[j++] = rs[k]
                sorted.sort()
                val med = sorted[good / 2]
                for (k in 0 until n) if (ok[k] && abs(rs[k] - med) > R * 0.06) use[k] = false
            }
            var r0 = 0.0; var ex = 0.0; var ey = 0.0
            for (iter in 0 until 3) {
                var s11 = 0.0; var s12 = 0.0; var s13 = 0.0; var s22 = 0.0; var s23 = 0.0; var s33 = 0.0
                var b1 = 0.0; var b2 = 0.0; var b3 = 0.0; var m = 0
                for (k in 0 until n) {
                    if (!use[k]) continue
                    val a = k * Math.PI * 2 / n
                    val c = cos(a); val s = sin(a)
                    s11 += 1.0; s12 += c; s13 += s; s22 += c * c; s23 += c * s; s33 += s * s
                    b1 += rs[k]; b2 += rs[k] * c; b3 += rs[k] * s; m++
                }
                if (m < 20) return b
                val det = s11 * (s22 * s33 - s23 * s23) - s12 * (s12 * s33 - s23 * s13) + s13 * (s12 * s23 - s22 * s13)
                if (abs(det) < 1e-9) return b
                r0 = (b1 * (s22 * s33 - s23 * s23) - s12 * (b2 * s33 - s23 * b3) + s13 * (b2 * s23 - s22 * b3)) / det
                ex = (s11 * (b2 * s33 - s23 * b3) - b1 * (s12 * s33 - s23 * s13) + s13 * (s12 * b3 - b2 * s13)) / det
                ey = (s11 * (s22 * b3 - b2 * s23) - s12 * (s12 * b3 - b2 * s13) + b1 * (s12 * s23 - s22 * s13)) / det
                var ss = 0.0; var cnt = 0
                for (k in 0 until n) if (use[k]) {
                    val a = k * Math.PI * 2 / n
                    val res = rs[k] - r0 - ex * cos(a) - ey * sin(a); ss += res * res; cnt++
                }
                val lim = max(R * (if (local) 0.05 else 0.08), 2.5 * sqrt(ss / max(1, cnt)))
                var changed = false
                for (k in 0 until n) if (ok[k]) {
                    val a = k * Math.PI * 2 / n
                    val u = abs(rs[k] - r0 - ex * cos(a) - ey * sin(a)) <= lim
                    if (u != use[k]) { use[k] = u; changed = true }
                }
                if (!changed) break
            }
            cx += ex; cy += ey
            if (r0 in R * 0.8..R * 1.2) rFit = r0
            // مركز محفوظ قديم (البيضاء نُقلت باليد) قد يبعد عدة بكسلات: نسمح بتصحيح حتى 0.45 نصف قطر
            if (hypot(cx - b.x, cy - b.y) > R * maxMove) return b
            if (local && hypot(ex, ey) < 0.01) break
        }
        return SeenBall(cx, cy, b.color, b.white, b.score, b.lineColor)
    }

    /** أصغر قنوات اللون مستكملة خطياً بين البكسلات (الأبيض عالٍ في القنوات الثلاث، القماش والكرات الملونة لا) */
    private fun minChannelAt(f: RgbFrame, x: Double, y: Double): Double {
        val x0 = kotlin.math.floor(x).toInt(); val y0 = kotlin.math.floor(y).toInt()
        if (x0 < 0 || y0 < 0 || x0 + 1 >= f.w || y0 + 1 >= f.h) return 0.0
        val fx = x - x0; val fy = y - y0
        fun mc(c: Int) = min((c shr 16) and 255, min((c shr 8) and 255, c and 255)).toDouble()
        val i = y0 * f.w + x0
        val a = mc(f.px[i]); val b = mc(f.px[i + 1]); val c = mc(f.px[i + f.w]); val d = mc(f.px[i + f.w + 1])
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
    }

    /**
     * مركز الدائرة الشبحية بدقة أقل من بكسل: على 48 شعاعاً نأخذ موضع الحلقة البيضاء (متوسط موزون بالبياض)،
     * ثم نطابق دائرة بالمربعات الصغرى مع إهمال الأشعة الشاذة (خط التصويب الداخل إليها، كرة ملاصقة).
     * درجة الحلقة (ghostRing) مشبعة في نطاق ±1.5 بكسل حول المركز، وهذا وحده كان يحرف زاوية الخط القصير حتى درجة كاملة.
     */
    private fun refineRingCenter(f: RgbFrame, g: TableGeom, x0: Double, y0: Double): DoubleArray? {
        val R = g.ballR
        var cx = x0; var cy = y0
        val n = 48
        val th = DoubleArray(n) { it * Math.PI * 2 / n }
        val rs = DoubleArray(n); val ok = BooleanArray(n)
        repeat(3) {
            var good = 0
            for (k in 0 until n) {
                val c = cos(th[k]); val s = sin(th[k])
                var sw = 0.0; var swr = 0.0
                var r = R * 0.62
                while (r <= R * 1.3) {
                    val w = minChannelAt(f, cx + r * c, cy + r * s) - 165.0
                    if (w > 0) { sw += w; swr += w * r }
                    r += 0.25
                }
                ok[k] = sw > 40.0
                if (ok[k]) { rs[k] = swr / sw; good++ }
            }
            if (good < 20) return null
            val sorted = DoubleArray(good); var j = 0
            for (k in 0 until n) if (ok[k]) sorted[j++] = rs[k]
            sorted.sort()
            val med = sorted[good / 2]
            // المربعات الصغرى: r = ρ + ex·cosθ + ey·sinθ
            var s11 = 0.0; var s12 = 0.0; var s13 = 0.0; var s22 = 0.0; var s23 = 0.0; var s33 = 0.0
            var b1 = 0.0; var b2 = 0.0; var b3 = 0.0; var m = 0
            for (k in 0 until n) {
                if (!ok[k] || abs(rs[k] - med) > R * 0.12) continue
                val c = cos(th[k]); val s = sin(th[k])
                s11 += 1.0; s12 += c; s13 += s; s22 += c * c; s23 += c * s; s33 += s * s
                b1 += rs[k]; b2 += rs[k] * c; b3 += rs[k] * s; m++
            }
            if (m < 18) return null
            // حل نظام 3×3 (قاعدة كرامر)
            val det = s11 * (s22 * s33 - s23 * s23) - s12 * (s12 * s33 - s23 * s13) + s13 * (s12 * s23 - s22 * s13)
            if (abs(det) < 1e-9) return null
            val ex = (s11 * (b2 * s33 - s23 * b3) - b1 * (s12 * s33 - s23 * s13) + s13 * (s12 * b3 - b2 * s13)) / det
            val ey = (s11 * (s22 * b3 - b2 * s23) - s12 * (s12 * b3 - b2 * s13) + b1 * (s12 * s23 - s22 * s13)) / det
            cx += ex; cy += ey
            if (hypot(cx - x0, cy - y0) > R * 0.25) return null
        }
        return doubleArrayOf(cx, cy)
    }

    private fun bestRingNear(f: RgbFrame, g: TableGeom, x: Double, y: Double, span: Double, step: Double): Ring {
        var bs = -1.0; var bx = x; var by = y
        var oy = -span
        while (oy <= span + 1e-9) {
            var ox = -span
            while (ox <= span + 1e-9) {
                val s = ghostRing(f, g, x + ox, y + oy)
                if (s > bs) { bs = s; bx = x + ox; by = y + oy }
                ox += step
            }
            oy += step
        }
        return Ring(bx, by, bs)
    }

    /** البيضاء ما زالت في مكانها (لم تنطلق الضربة): نعدّ نقاط القماش داخلها لا نقاط البياض (خطوط اللعبة تغطي جزءاً منها) */
    private fun cuePresent(f: RgbFrame, g: TableGeom, cue: SeenBall): Boolean {
        val R = g.ballR
        var felt = 0; var n = 0
        fun probe(x: Double, y: Double) {
            val ix = x.roundToInt(); val iy = y.roundToInt()
            if (ix < 0 || iy < 0 || ix >= f.w || iy >= f.h) return
            n++
            if (isFelt(f.px[iy * f.w + ix], g, 12)) felt++
        }
        probe(cue.x, cue.y)
        for (k in 0 until 8) { val a = k * Math.PI / 4; probe(cue.x + 0.35 * R * cos(a), cue.y + 0.35 * R * sin(a)) }
        for (k in 0 until 12) { val a = k * Math.PI / 6 + 0.13; probe(cue.x + 0.65 * R * cos(a), cue.y + 0.65 * R * sin(a)) }
        if (n > 0 && felt >= n * 0.6) { aimDebug?.invoke("nocue felt=$felt/$n at %.1f,%.1f".format(cue.x, cue.y)); return false }
        return true
    }

    /**
     * خط التصويب من الكرة البيضاء. يعمل في الحالات الثلاث:
     *  1. خط طويل إلى الدائرة الشبحية (الحالة العادية).
     *  2. خط قصير: الكرة المستهدفة قريبة من البيضاء، فالدائرة الشبحية ملاصقة تقريباً للبيضاء.
     *  3. لا خط ظاهر (الكرتان متلامستان): يُستخدم اتجاه العصا (detectStick).
     * يعيد null إذا لم يكن اللاعب يصوّب الآن.
     */
    fun detectAim(f: RgbFrame, g: TableGeom, cue: SeenBall, hint: Double = Double.NaN): SeenAim? {
        val R = g.ballR
        val r0 = R * 1.08
        // البيضاء يجب أن تكون في مكانها الآن؛ إن تحركت (انطلقت الضربة) صار مكانها القديم قماشاً،
        // وأي «تصويب» يُقرأ منه وهمي (كانت العصا تُقرأ من الموضع القديم فتتجمد الخطوط عبر عدة ضربات).
        // نعدّ نقاط القماش لا نقاط البياض: خط اللعبة ونقطة الدوران وظل الكرة تغطي جزءاً من البيضاء الحقيقية
        if (!cuePresent(f, g, cue)) return null
        // مسار سريع أثناء التصويب: الاتجاه يتغير قليلاً بين إطار وآخر، فنبحث حول الاتجاه السابق أولاً (أرخص بكثير للبطارية)
        if (!hint.isNaN()) {
            var bestA = hint; var bestRun = -1.0
            var a = hint - rad(6.0)
            while (a <= hint + rad(6.0)) {
                val run = whiteRun(f, cue.x, cue.y, a, r0, r0 + R * 14, 1, R * 0.6, R * 0.4)
                if (run > bestRun) { bestRun = run; bestA = a }
                a += rad(0.5)
            }
            if (bestRun >= R * 5.0) {
                val c = longAim(f, g, cue, bestA)
                if (c != null && c.quality >= 0.8) return c
            }
        }
        // 1) طول الخط الأبيض المتصل في كل اتجاه (كل نصف درجة)
        val nA = 720
        val runs = DoubleArray(nA)
        // فجوة حتى 0.6 نصف قطر داخل الخط مسموحة: خطوطنا الملوّنة (مسارات كرات أخرى) قد تعبر خط اللعبة
        for (i in 0 until nA) runs[i] = whiteRun(f, cue.x, cue.y, i * Math.PI * 2 / nA, r0, r0 + R * 14, 1, R * 0.6, R * 0.4)
        val cands = ArrayList<Int>()
        for (i in 0 until nA) {
            val v = runs[i]
            if (v >= R * 0.45 && v >= runs[(i + 1) % nA] && v > runs[(i + nA - 1) % nA]) cands.add(i)
        }
        cands.sortByDescending { runs[it] }
        aimDebug?.invoke("cands " + cands.take(6).joinToString { "%.1f°:%.0f".format(it * 0.5, runs[it]) })
        var best: SeenAim? = null
        for (i in cands.take(4)) {
            val a = i * Math.PI * 2 / nA
            val c = if (runs[i] >= R * 5.0) longAim(f, g, cue, a) else shortAim(f, g, cue, a, runs[i])
            if (c != null && (best == null || c.quality > best.quality)) best = c
        }
        if (best != null && best.quality >= 0.5) return best
        // 2) لا خط واضح: الكرتان متلامستان أو الخط مختفٍ تحت الكرة المستهدفة؛ نأخذ اتجاه العصا،
        //    ثم نبحث على امتداده عن الدائرة الشبحية القريبة (لنقرأ أول تصادم من خطوط اللعبة)
        val st = detectStick(f, g, cue) ?: return best
        val ca = cos(st.angle); val sa = sin(st.angle)
        var bs = -1.0; var br = 0.0; var bo = 0.0
        var r = R * 1.5
        while (r <= R * 10) {
            for (o in -3..3) {
                val s0 = ghostRing(f, g, cue.x + r * ca - o * sa, cue.y + r * sa + o * ca)
                if (s0 > bs) { bs = s0; br = r; bo = o.toDouble() }
            }
            r += 1.0
        }
        if (bs >= 0.55) {
            val rg1 = bestRingNear(f, g, cue.x + br * ca - bo * sa, cue.y + br * sa + bo * ca, 1.5, 0.25)
            val rc1 = if (rg1.score >= 0.6) refineRingCenter(f, g, rg1.x, rg1.y) else null
            val rg = if (rc1 != null) Ring(rc1[0], rc1[1], rg1.score) else rg1
            val d = hypot(rg.x - cue.x, rg.y - cue.y)
            val ang = atan2(rg.y - cue.y, rg.x - cue.x)
            if (rg.score >= 0.6 && d >= R * 1.5 && abs(angDiff(ang, st.angle)) < rad(4.0)) {
                return SeenAim(ang, rg.x, rg.y, d, min(1.0, rg.score), rg.x, rg.y)
            }
        }
        return st
    }

    /**
     * البيضاء قريبة جداً من الكرة المستهدفة أو من الوسادة: خط التصويب الظاهر شبه معدوم والدائرة الشبحية ملاصقة للبيضاء
     * أو تغطي جزءاً منها، فلا يُقرأ تصويب من الخط (كانت الخطوط تختفي، ثم تُقرأ كرة مخططة بجانبها خط اللعبة الطويل «بيضاء»).
     *  1) الدائرة الشبحية حول البيضاء مباشرة (1.6–4.5 نصف قطر)
     *  2) وإلا من خط الكرة المستهدفة: يبدأ من مركزها باتجاه التلامس n، فمركز الدائرة الشبحية = مركزها − قطر كرة × n
     *     (العصا ذات درجة Aim العالية ترسمه طويلاً فيُقاس بدقة). يُشترط دليل ثانٍ: خط انحراف البيضاء، أو ضربة مستقيمة
     */
    fun nearAim(f: RgbFrame, g: TableGeom, cue: SeenBall, balls: List<SeenBall>): SeenAim? {
        val R = g.ballR
        // لا يحدث إلا والبيضاء قرب كرة أو وسادة (وإلا فخط التصويب ظاهر دائماً): لا حساب بلا داعٍ
        val nearBall = balls.any { it !== cue && hypot(it.x - cue.x, it.y - cue.y) <= R * 4.6 }
        val nearCushion = min(min(cue.x - g.left, g.right - cue.x), min(cue.y - g.top, g.bottom - cue.y)) <= R * 4.6
        if (!nearBall && !nearCushion) return null
        // الضربة انطلقت والبيضاء غادرت مكانها: أي «حلقة» حولها الآن كرة متحركة أو حلقة مرسومة، لا تصويب
        if (!cuePresent(f, g, cue)) return null
        // 1) الدائرة الشبحية حول البيضاء
        var bs = 0.0; var bx = 0.0; var by = 0.0
        var r = R * 1.6
        while (r <= R * 4.5) {
            val n = max(24, (2 * Math.PI * r / 1.5).toInt())
            for (k in 0 until n) {
                val a = k * 2 * Math.PI / n
                val x = cue.x + r * cos(a); val y = cue.y + r * sin(a)
                // فحص سريع (8 نقاط على محيط الحلقة) قبل الفحص الكامل
                var quick = 0
                for (q in 0 until 8) {
                    val qa = q * Math.PI / 4 + 0.2
                    if (whiteAt(f, x + 0.96 * R * cos(qa), y + 0.96 * R * sin(qa))) quick++
                }
                if (quick < 4) continue
                val sc = ghostRing(f, g, x, y)
                if (sc > bs) { bs = sc; bx = x; by = y }
            }
            r += 1.0
        }
        if (bs >= 0.6) {
            val rc = refineRingCenter(f, g, bx, by)
            val gx = rc?.get(0) ?: bx
            val gy = rc?.get(1) ?: by
            val d = hypot(gx - cue.x, gy - cue.y)
            // حلقة تلامس كرة حقيقية (أول تصادم) واللعبة ترسم معها خط تلك الكرة، أو حلقة واضحة جداً عند الوسادة.
            // (حرف «o» في لافتة «You are Solids!» بجانب كرة كان يُقرأ دائرة شبحية)
            val touching = balls.any { o ->
                o !== cue && abs(hypot(o.x - gx, o.y - gy) - 2 * R) <= R * 0.45 && run {
                    val n0 = atan2(o.y - gy, o.x - gx)
                    var best = 0.0
                    var a = n0 - rad(4.0)
                    while (a <= n0 + rad(4.0)) { best = max(best, gameLineRun(f, g, o.x, o.y, a, R * 1.1, R * 1.1 + R * 6, 1.0, R * 0.25)); a += rad(0.5) }
                    best >= R * 0.6
                }
            }
            // كرة أخرى تحت الحلقة نفسها = هي البيضاء الحقيقية والحلقة دائرتها (وهذه الكرة هي المستهدفة لا البيضاء)
            // (كرة «مكتشفة» في مركز الحلقة نفسه هي الحلقة لا كرة حقيقية)
            val overlapped = balls.any { it !== cue && hypot(it.x - gx, it.y - gy).let { d0 -> d0 > R * 0.5 && d0 < R * 1.6 } }
            if (d >= R * 1.5 && !overlapped && (bs >= 0.85 || touching)) {
                aimDebug?.invoke("nearAim ring (%.1f,%.1f) s %.2f d %.1f touch %s".format(gx, gy, bs, d, touching))
                return SeenAim(atan2(gy - cue.y, gx - cue.x), gx, gy, d, min(0.9, bs), gx, gy)
            }
        }
        // 2) من خط الكرة المستهدفة (الدائرة الشبحية تغطي البيضاء)
        var best: SeenAim? = null
        var bestRun = 0.0
        for (o in balls) {
            if (o === cue) continue
            val dco = hypot(o.x - cue.x, o.y - cue.y)
            if (dco > R * 4.2 || dco < R * 1.6) continue
            val base = atan2(o.y - cue.y, o.x - cue.x)
            var objA = base
            var run = 0.0
            // بحث خشن (كل 2 درجة) ثم دقيق حول أفضلها: ربع الحساب
            var a = base - rad(85.0)
            while (a <= base + rad(85.0)) {
                val rn = gameLineRun(f, g, o.x, o.y, a, R * 1.1, R * 1.1 + R * 12, 1.0, R * 0.25)
                if (rn > run) { run = rn; objA = a }
                a += rad(2.0)
            }
            if (run < R * 1.0) continue
            val c0 = objA
            a = c0 - rad(1.75)
            while (a <= c0 + rad(1.75)) {
                val rn = gameLineRun(f, g, o.x, o.y, a, R * 1.1, R * 1.1 + R * 12, 1.0, R * 0.25)
                if (rn > run) { run = rn; objA = a }
                a += rad(0.25)
            }
            if (run < R * 2.5) continue
            objA = refineThrough(f, o.x, o.y, objA, R * 1.2, R * 1.1 + run - 1.0)
            val nx = cos(objA); val ny = sin(objA)
            val gx = o.x - 2 * R * nx; val gy = o.y - 2 * R * ny
            val d = hypot(gx - cue.x, gy - cue.y)
            if (d > R * 2.6) continue
            // ملاصقة تماماً: التصويب على خط التلامس نفسه
            val ang = if (d < R * 0.3) objA else atan2(gy - cue.y, gx - cue.x)
            // التصويب نحو الكرة لا من خلفها
            if (cos(ang - objA) < 0.05) continue
            val cut = angDiff(ang, objA)
            var evidence = abs(cut) < rad(4.0) && run >= R * 4.0
            if (!evidence) {
                val side = if (cut > 0) Math.PI / 2 else -Math.PI / 2
                var dr = 0.0
                var b2 = objA + side - rad(10.0)
                while (b2 <= objA + side + rad(10.0)) {
                    dr = max(dr, gameLineRun(f, g, gx, gy, b2, R * 1.25, R * 1.25 + R * 8, 1.0, R * 0.4))
                    b2 += rad(0.5)
                }
                evidence = dr >= R * 1.2
            }
            if (!evidence) continue
            if (run > bestRun) { bestRun = run; best = SeenAim(ang, gx, gy, d, 0.8, gx, gy) }
        }
        best?.let { aimDebug?.invoke("nearAim objLine ang %.2f ghost (%.1f,%.1f) len %.1f run %.0f".format(Math.toDegrees(it.angle), it.ghostX, it.ghostY, it.length, bestRun)) }
        return best
    }

    /** الخط الطويل: تحسين الزاوية، تتبع الخط حتى نهايته، ثم الدائرة الشبحية لتحسين النهاية والاتجاه. */
    private fun longAim(f: RgbFrame, g: TableGeom, cue: SeenBall, bestA: Double): SeenAim? {
        val R = g.ballR
        if (rayScore(f, cue.x, cue.y, bestA, R * 1.25, R * 1.25 + R * 5, 1) < 0.6) return null
        var fineA = bestA; var fineS = -1.0
        var b = bestA - rad(0.8)
        while (b <= bestA + rad(0.8)) {
            val s = rayScore(f, cue.x, cue.y, b, R * 1.25, R * 14, 0)
            if (s > fineS) { fineS = s; fineA = b }
            b += rad(0.04)
        }
        // تتبع الخط حتى نهايته (فجوة أطول من 1.6 نصف قطر = النهاية)
        val maxR = hypot(f.w.toDouble(), f.h.toDouble())
        fun trackEnd(ox: Double, oy: Double, a: Double): Double {
            val ca = cos(a); val sa = sin(a); val nx = -sa; val ny = ca
            var r = R * 1.25
            var end = r; var gap = 0.0
            while (r < maxR) {
                var any = false
                for (o in -2..2) if (whiteAt(f, ox + r * ca + o * nx, oy + r * sa + o * ny)) { any = true; break }
                if (any) { end = r; gap = 0.0 } else { gap += 1.0; if (gap > R * 2.4) break }
                r += 1.0
            }
            return end
        }
        var end = trackEnd(cue.x, cue.y, fineA)
        // الاتجاه الدقيق: مركز الخط الأبيض عرضياً على طوله كله، ثم خط يمر بمركز البيضاء
        var angle = refineThrough(f, cue.x, cue.y, fineA, R * 1.6, end - R * 1.3, g.darkVal)
        // الاتجاه من الخط نفسه (ملاءمة حرة) لا من مركزنا للبيضاء؛ ومركز البيضاء الحقيقي على هذا الخط
        var fixX = Double.NaN; var fixY = Double.NaN
        val fl = fitLineFree(f, cue.x, cue.y, fineA, R * 1.6, end - R * 1.3, g.darkVal)
        if (fl != null && fl[2] >= 15 && abs(fl[1]) <= R * 0.45 && abs(angDiff(fl[0], angle)) < rad(2.0)) {
            angle = fl[0]
            fixX = cue.x - sin(fineA) * fl[1]; fixY = cue.y + cos(fineA) * fl[1]
            // مركز قديم أو منحرف: التتبع من المركز الخاطئ ينقطع قبل نهاية الخط الحقيقية؛ نعيده على الخط المصحح
            if (abs(angDiff(angle, fineA)) > rad(0.05) || abs(fl[1]) > 0.5) end = max(end, trackEnd(fixX, fixY, angle))
        }
        val ox = if (fixX.isNaN()) cue.x else fixX
        val oy = if (fixX.isNaN()) cue.y else fixY
        var ex = ox + end * cos(angle); var ey = oy + end * sin(angle)
        aimDebug?.invoke("longAim cue(%.2f,%.2f) R %.2f bestA %.3f fineA %.3f fineS %.2f end %.1f -> %.3f free %s".format(cue.x, cue.y, R, Math.toDegrees(bestA), Math.toDegrees(fineA), fineS, end, Math.toDegrees(angle),
            fl?.let { "%.3f off %.2f n %.0f rms %.2f".format(Math.toDegrees(it[0]), it[1], it[2], it[3]) } ?: "-"))
        // الدائرة الشبحية: مركزها على خط التصويب نفسه (الخط يدخلها حتى مركزها). في الضربة الممتلئة يكمل خط الكرة المستهدفة
        // على نفس الاستقامة، فنهاية الخط الأبيض ليست بالضرورة الدائرة: نبحث على طول الخط كله عن أقوى حلقة.
        // البحث على الخط فقط: إن تداخلت الحلقة مع الكرة المستهدفة قد تنحرف ملاءمة حرة عدة بكسلات، أما الخط فدقيق جداً
        var gx = Double.NaN; var gy = Double.NaN; var ringS = 0.0
        // خط اللعبة المنتهي بدائرته قد يكون أقصر من المسافة التي تُقاس عليها الثقة (14 نصف قطر): مع كرة أو وسادة على بُعد
        // 5–8 أنصاف أقطار كانت ثقته 0.4 فتختفي خطوطنا وهو ظاهر تماماً. تُقاس على طوله هو، من البيضاء حتى الدائرة
        fun ownScore(x: Double, y: Double, a: Double): Double {
            val sx = if (fixX.isNaN()) ox else fixX; val sy = if (fixY.isNaN()) oy else fixY
            return rayScore(f, sx, sy, a, R * 1.25, max(R * 2.5, hypot(x - sx, y - sy) - R * 1.2), 0)
        }
        run {
            val ua = cos(angle); val va = sin(angle)
            var bestS = -1.0; var bestR = end
            var rr = R * 2.5
            while (rr <= end + R * 3.0) {
                val x = ox + rr * ua; val y = oy + rr * va
                // فحص سريع (8 نقاط) قبل الفحص الكامل: يوفر معظم الحساب على طول الخط
                var quick = 0
                for (k in 0 until 8) {
                    val ang = k * Math.PI / 4 + 0.2
                    if (whiteAt(f, x + 0.96 * R * cos(ang), y + 0.96 * R * sin(ang))) quick++
                }
                if (quick >= 4) {
                    val s = ghostRing(f, g, x, y)
                    if (s > bestS) { bestS = s; bestR = rr }
                }
                rr += 1.0
            }
            val c0 = bestR
            rr = c0 - 1.5
            while (rr <= c0 + 1.5) {
                for (o in doubleArrayOf(-0.5, 0.0, 0.5)) {
                    val s = ghostRing(f, g, ox + rr * ua - o * va, oy + rr * va + o * ua)
                    if (s > bestS) { bestS = s; bestR = rr }
                }
                rr += 0.25
            }
            aimDebug?.invoke("long end=%.1f ringOnLine r=%.2f score %.2f".format(end, bestR, bestS))
            if (bestS >= 0.5 && bestR > R * 2.5) {
                // درجة الحلقة مشبعة ±1.5 بكسل على طول الخط: نأخذ موضعها على الخط من ملاءمة الدائرة الدقيقة
                // (نقطة التلامس، ومنها موضع الكرة المستهدفة وخط انحراف البيضاء، تعتمد عليه)
                var along = bestR
                refineRingCenter(f, g, ox + bestR * ua, oy + bestR * va)?.let { rc ->
                    val a2 = (rc[0] - ox) * ua + (rc[1] - oy) * va
                    val perp = -(rc[0] - ox) * va + (rc[1] - oy) * ua
                    if (abs(a2 - bestR) <= 2.5 && abs(perp) <= 2.0) along = a2
                }
                ex = ox + along * ua; ey = oy + along * va
                gx = ex; gy = ey; ringS = bestS
                // ضربة شبه ممتلئة: خط الكرة المستهدفة يكمل بعد الدائرة بزاوية صغيرة فيحني الملاءمة؛ نعيدها حتى الدائرة فقط
                if (!fixX.isNaN() && end > along + R * 1.5) {
                    val f2 = fitLineFree(f, ox, oy, angle, R * 1.6, along - R * 1.3, g.darkVal)
                    aimDebug?.invoke("long refit to ghost %.1f: %s".format(along, f2?.let { "%.3f off %.2f n %.0f rms %.2f".format(Math.toDegrees(it[0]), it[1], it[2], it[3]) } ?: "-"))
                    // قطعة خط التصويب وحدها (من البيضاء حتى الدائرة) أصدق من ملاءمة شملت خط الكرة المستهدفة بعدها:
                    // في ضربة شبه مستقيمة كان ذلك يحرف الاتجاه حتى 0.8 درجة
                    // (الملاءمة الكاملة منحنية بوضوح والقطعة مستقيمة تماماً: الفرق بينهما قد يزيد على درجتين حين يكمل خطنا بعد الدائرة)
                    val lim = if (fl != null && fl[3] > 0.3 && f2 != null && f2[3] < 0.15) 4.0 else 2.0
                    if (f2 != null && f2[2] >= 15 && f2[3] <= 0.3 && abs(f2[1]) <= R * 0.45 && abs(angDiff(f2[0], angle)) < rad(lim)) {
                        angle = f2[0]
                        fixX = ox - va * f2[1]; fixY = oy + ua * f2[1]
                        ex = fixX + along * cos(angle); ey = fixY + along * sin(angle)
                        gx = ex; gy = ey
                        return SeenAim(angle, ex, ey, along, if (ringS < 0.8) fineS else max(fineS, ownScore(gx, gy, angle)), gx, gy, cueFixX = fixX, cueFixY = fixY)
                    }
                    // الاتجاه غير مؤكد (خط يكمل بعد الدائرة ولم تُقرأ قطعته وحدها): بلا رفع للثقة
                    ringS = 0.0
                }
            }
        }
        // لا دائرة بيضاء: هل تنتهي الخط بدائرة «ممنوع» الحمراء؟ الخط القصير المنتهي بها دليل قوي على التصويب
        if (gx.isNaN()) {
            redRingOnLine(f, g, ox, oy, angle, end - R * 0.5, end + R * 2.2)?.let { rg ->
                val along = (rg.x - ox) * cos(angle) + (rg.y - oy) * sin(angle)
                val ux = ox + along * cos(angle); val uy = oy + along * sin(angle)
                aimDebug?.invoke("long red ring at %.1f score %.2f".format(along, rg.score))
                return SeenAim(angle, ux, uy, along, max(fineS, 0.85), ux, uy, cueFixX = fixX, cueFixY = fixY, forbidden = true)
            }
        }
        // خط بلا حافتين داكنتين ليس خط اللعبة (قد يكون خطنا الأبيض المرسوم): نخفض ثقته كي يغلبه خط اللعبة الحقيقي
        val q = if (fl == null) fineS * 0.75 else if (gx.isNaN() || ringS < 0.8) fineS else max(fineS, ownScore(gx, gy, angle))
        return SeenAim(angle, ex, ey, hypot(ex - ox, ey - oy), q, gx, gy, cueFixX = fixX, cueFixY = fixY)
    }

    /** الخط القصير: الدائرة الشبحية قريبة من البيضاء؛ نجدها على امتداد الخط ونأخذ الاتجاه من مركزها. */
    private fun shortAim(f: RgbFrame, g: TableGeom, cue: SeenBall, a: Double, run: Double): SeenAim? {
        val R = g.ballR
        val ca = cos(a); val sa = sin(a)
        var bs = -1.0; var bx = 0.0; var by = 0.0
        var r = max(R * 1.5, R * 1.08 + run - R * 1.4)
        val rEnd = R * 1.08 + run + R * 1.4
        while (r <= rEnd) {
            for (o in -2..2) {
                val x = cue.x + r * ca - o * sa; val y = cue.y + r * sa + o * ca
                val s = ghostRing(f, g, x, y)
                if (s > bs) { bs = s; bx = x; by = y }
            }
            r += 1.0
        }
        var forbidden = false
        val rg: Ring
        val rg0 = if (bs >= 0.55) bestRingNear(f, g, bx, by, 1.5, 0.25) else null
        if (rg0 != null && rg0.score >= 0.6) {
            val rc = refineRingCenter(f, g, rg0.x, rg0.y)
            rg = if (rc != null) Ring(rc[0], rc[1], rg0.score) else rg0
        } else {
            // دائرة «ممنوع» الحمراء بدل البيضاء (أول كرة غير مسموحة)
            rg = redRingOnLine(f, g, cue.x, cue.y, a, max(R * 1.5, R * 1.08 + run - R * 0.5), R * 1.08 + run + R * 2.2) ?: return null
            forbidden = true
        }
        aimDebug?.invoke("shortAim a %.3f ring (%.2f,%.2f) s %.2f%s".format(Math.toDegrees(a), rg.x, rg.y, rg.score, if (forbidden) " red" else ""))
        val d = hypot(rg.x - cue.x, rg.y - cue.y)
        if (d < R * 1.5) return null
        var ang = atan2(rg.y - cue.y, rg.x - cue.x)
        if (abs(angDiff(ang, a)) > rad(6.0)) return null
        // الخط القصير الظاهر بين البيضاء والدائرة يمر بمركز البيضاء الحقيقي: نصحح به موضعها عمودياً ثم نأخذ الاتجاه
        // من المركز المصحح إلى مركز الدائرة (نقطتان دقيقتان) بدل مركز الدائرة المرسومة حول البيضاء (خطؤه حتى بكسل)
        var fixX = Double.NaN; var fixY = Double.NaN
        val fl = fitLineFree(f, cue.x, cue.y, ang, R * 1.5, d - R * 1.35, g.darkVal, 4.0)
        if (fl != null) {
            val nx = -sin(ang); val ny = cos(ang)
            val offAtRing = fl[1] + kotlin.math.tan(fl[0] - ang) * d
            if (abs(fl[1]) <= R * 0.3 && abs(offAtRing) <= 1.2) {
                fixX = cue.x + nx * fl[1]; fixY = cue.y + ny * fl[1]
                ang = atan2(rg.y - fixY, rg.x - fixX)
            }
        }
        return SeenAim(ang, rg.x, rg.y, d, min(1.0, rg.score), rg.x, rg.y, cueFixX = fixX, cueFixY = fixY, forbidden = forbidden)
    }

    /**
     * عصا اللعبة على الطاولة (لون خشبي فاتح، عصا المبتدئين): اتجاه التصويب = من العصا نحو مركز البيضاء.
     * يُستخدم حين لا يظهر خط اللعبة (الكرة المستهدفة ملاصقة للبيضاء).
     */
    fun detectStick(f: RgbFrame, g: TableGeom, cue: SeenBall): SeenAim? {
        val R = g.ballR
        fun wood(x: Double, y: Double): Boolean {
            val ix = x.roundToInt(); val iy = y.roundToInt()
            if (ix < 0 || iy < 0 || ix >= f.w || iy >= f.h) return false
            val c = f.px[iy * f.w + ix]
            val v = value(c); if (v < 150) return false
            val s = sat(c); if (s < 60 || s > 215) return false
            return hue(c) in 7..26
        }
        val xmin = g.left - R * 6; val xmax = g.right + R * 6; val ymin = g.top - R * 6; val ymax = g.bottom + R * 6
        val r0 = R * 1.3; val r1 = R * 22
        val nA = 720
        val cnt = IntArray(nA)
        val samples = ((r1 - r0) / 1.5).toInt()
        for (i in 0 until nA) {
            val a = i * Math.PI * 2 / nA; val ca = cos(a); val sa = sin(a)
            var r = r0; var c = 0
            while (r < r1) {
                val x = cue.x + r * ca; val y = cue.y + r * sa
                if (x in xmin..xmax && y in ymin..ymax && wood(x, y)) c++
                r += 1.5
            }
            cnt[i] = c
        }
        var bi = 0; var bc = -1
        for (i in 0 until nA) {
            val c = cnt[i] * 2 + cnt[(i + 1) % nA] + cnt[(i + nA - 1) % nA]
            if (c > bc) { bc = c; bi = i }
        }
        if (cnt[bi] < samples * 0.25) return null
        // تحسين: مركز العصا عرضياً على طولها، ثم خط يمر بمركز البيضاء
        val a0 = bi * Math.PI * 2 / nA
        val ca = cos(a0); val sa = sin(a0); val nx = -sa; val ny = ca
        var swrr = 0.0; var swro = 0.0; var swr = 0.0; var swo = 0.0; var used = 0
        var r = r0
        while (r < r1) {
            var c = 0; var sum = 0.0
            var o = -R * 0.7
            while (o <= R * 0.7) {
                if (wood(cue.x + r * ca + o * nx, cue.y + r * sa + o * ny)) { c++; sum += o }
                o += 0.5
            }
            if (c >= 3) { val off = sum / c; swrr += r * r; swro += r * off; swr += r; swo += off; used++ }
            r += 2.0
        }
        if (used < 8 || swrr <= 0.0) return null
        // محور العصا يمر بمركز البيضاء: إن لم يمر (كرة بيضاء أخرى قرب العصا) فليست هذه البيضاء
        val den = used * swrr - swr * swr
        if (den > 0.0) {
            val b0 = (swo * swrr - swr * swro) / den
            if (abs(b0) > R * 0.35) return null
        }
        val stickA = a0 + kotlin.math.atan(swro / swrr)
        var aim = stickA + Math.PI
        while (aim > Math.PI) aim -= 2 * Math.PI
        // جودة العصا أقل من الخط عمداً: تُستخدم فقط إن لم يوجد خط
        return SeenAim(aim, Double.NaN, Double.NaN, 0.0, min(0.6, cnt[bi].toDouble() / samples), Double.NaN, Double.NaN, true)
    }

    /**
     * دائرة اللعبة الشبحية فوق البيضاء: حلقة بيضاء بحافتين داكنتين، داخلية وخارجية. البيضاء وحدها لا حافة داكنة داخلها.
     * يعيد نسبة المحيط المطابقة (0..1): ≥ 0.88 مع الدائرة، و0 بدونها في كل التسجيلات.
     */
    private fun ringOverCue(f: RgbFrame, g: TableGeom, x: Double, y: Double): Double {
        val R = g.ballR
        var hit = 0
        for (k in 0 until 32) {
            val a = k * Math.PI / 16; val c = cos(a); val s = sin(a)
            var w = 0
            for (r in RING_WHITE) w = max(w, minChannelAt(f, x + r * R * c, y + r * R * s).toInt())
            if (w < 170) continue
            var inn = 255; var out = 255
            for (r in RING_IN) inn = min(inn, valueAt(f, x + r * R * c, y + r * R * s))
            for (r in RING_OUT) out = min(out, valueAt(f, x + r * R * c, y + r * R * s))
            if (inn < w - 70 && out < w - 90) hit++
        }
        return hit / 32.0
    }
    private val RING_WHITE = doubleArrayOf(0.90, 0.97, 1.04)
    private val RING_IN = doubleArrayOf(0.70, 0.76, 0.82)
    private val RING_OUT = doubleArrayOf(1.12, 1.19, 1.26)

    /** مركز الدائرة الشبحية حين تغطي البيضاء (حتى 1.6 نصف قطر)، والبيضاء قرب وسادة أو كرة. null إن لم توجد */
    fun ringNearCue(f: RgbFrame, g: TableGeom, cue: SeenBall, balls: List<SeenBall>): DoubleArray? {
        val R = g.ballR
        val gap = min(min(cue.x - g.left, g.right - cue.x), min(cue.y - g.top, g.bottom - cue.y)) - R
        if (gap > R * 1.6 && balls.none { it !== cue && hypot(it.x - cue.x, it.y - cue.y).let { d -> d > R && d < R * 3.9 } }) return null
        val n = (R * 1.6).toInt()
        var best = 0.0; var sw = 0.0; var sx = 0.0; var sy = 0.0
        for (iy in -n..n) for (ix in -n..n) {
            if (ix * ix + iy * iy > n * n) continue
            val x = cue.x + ix; val y = cue.y + iy
            var quick = 0
            for (q in 0 until 8) {
                val qa = q * Math.PI / 4 + 0.2
                if (whiteAt(f, x + 0.97 * R * cos(qa), y + 0.97 * R * sin(qa))) quick++
                if (quick + 7 - q < 6) break
            }
            if (quick < 6) continue
            val v = ringOverCue(f, g, x, y)
            if (v < 0.7 || v < best - 0.06) continue
            if (v > best + 0.06) { sw = 0.0; sx = 0.0; sy = 0.0 }
            if (v > best) best = v
            val w = v * v
            sw += w; sx += w * x; sy += w * y
        }
        return if (sw > 0.0) doubleArrayOf(sx / sw, sy / sw, best) else redOver(f, g, cue)
    }

    /**
     * دائرة «ممنوع» الحمراء فوق البيضاء نفسها: البيضاء قريبة جداً من كرة لا يجوز لمسها. كانت البيضاء تختفي تحتها فتُحسب كرة أخرى
     * مكانها، فتختفي الخطوط ويقف التسديد التلقائي. (العنصر الرابع = حمراء)
     */
    private fun redOver(f: RgbFrame, g: TableGeom, b: SeenBall): DoubleArray? {
        val R = g.ballR; val n = (R * 1.75).toInt()
        fun red(x: Double, y: Double): Boolean {
            val ix = x.roundToInt(); val iy = y.roundToInt()
            if (ix < 0 || iy < 0 || ix >= f.w || iy >= f.h) return false
            val c = f.px[iy * f.w + ix]
            val r = (c shr 16) and 255
            return r >= 120 && r - max((c shr 8) and 255, c and 255) >= 80 && !isFelt(c, g, 12)
        }
        var best = 0.0; var sw = 0.0; var sx = 0.0; var sy = 0.0
        for (iy in -n..n) for (ix in -n..n) {
            if (ix * ix + iy * iy > n * n) continue
            val x = b.x + ix; val y = b.y + iy
            var quick = 0
            for (q in 0 until 8) {
                val qa = q * Math.PI / 4 + 0.2
                if (red(x + 0.97 * R * cos(qa), y + 0.97 * R * sin(qa))) quick++
                if (quick + 7 - q < 7) break
            }
            if (quick < 7) continue
            val v = redRing(f, g, x, y)
            if (v < 0.85 || v < best - 0.04) continue
            if (v > best + 0.04) { sw = 0.0; sx = 0.0; sy = 0.0 }
            if (v > best) best = v
            sw += v; sx += v * x; sy += v * y
        }
        return if (sw > 0.0) doubleArrayOf(sx / sw, sy / sw, best, 1.0) else null
    }

    /**
     * البيضاء تحت دائرة «ممنوع» الحمراء، ومعها الدائرة. الدائرة لا تقع فوق أي كرة سوى البيضاء (هي موضعها لحظة اللمس)، وما يظهر من
     * الكرة خارجها أبيض كله. null إن لم توجد
     */
    fun coveredCue(f: RgbFrame, g: TableGeom, balls: List<SeenBall>): Pair<SeenBall, DoubleArray>? {
        val R = g.ballR
        for (b in balls) {
            if (b.white < 0.05 || balls.none { it !== b && hypot(it.x - b.x, it.y - b.y) < R * 4 }) continue
            val rg = redOver(f, g, b) ?: continue
            var n = 0; var pale = 0
            val m = (R * 0.86).toInt()
            for (iy in -m..m) for (ix in -m..m) {
                if (ix * ix + iy * iy > m * m || hypot(b.x + ix - rg[0], b.y + iy - rg[1]) < R * 1.3) continue
                val c = pxAt(f, b.x + ix, b.y + iy); n++
                if (value(c) >= 150 && sat(c) <= 80) pale++
            }
            aimDebug?.invoke("covered? (%.0f,%.0f) ring (%.1f,%.1f) %.2f pale %d/%d".format(b.x, b.y, rg[0], rg[1], rg[2], pale, n))
            if (n >= R * R * 0.12 && pale >= n * 0.75) return b to rg
        }
        return null
    }

    /** الاتجاه من البيضاء إلى دائرة «ممنوع» القريبة منها. أقرب من 0.6 نصف قطر: المركزان متطابقان تقريباً، فالاتجاه تخمين (قيس خطأ 33 درجة) */
    fun redAim(g: TableGeom, cue: SeenBall, ring: DoubleArray): SeenAim? {
        val d = hypot(ring[0] - cue.x, ring[1] - cue.y)
        if (ring.size < 4 || d < g.ballR * 0.6) return null
        return SeenAim(atan2(ring[1] - cue.y, ring[0] - cue.x), ring[0], ring[1], d, 0.8, ring[0], ring[1], forbidden = true)
    }

    /**
     * اتجاه الوسادة التي تلاصقها الدائرة (متجه وحدة نحوها)، أو null إن لم تلاصق وسادة. عندها لا ترسم اللعبة خط تصويب إطلاقاً.
     * خارج حدود الوسائد (داخل فم جيب) لا يُعد ملاصقة لوسادة
     */
    fun cushionOf(g: TableGeom, ring: DoubleArray): DoubleArray? {
        val R = g.ballR; val x = ring[0]; val y = ring[1]
        val l = x - g.left - R; val r = g.right - R - x; val t = y - g.top - R; val b = g.bottom - R - y
        val m = min(min(l, r), min(t, b))
        if (m > R * 0.16 || m < -R * 0.2) return null
        return if (m == l) doubleArrayOf(-1.0, 0.0) else if (m == r) doubleArrayOf(1.0, 0.0) else if (m == t) doubleArrayOf(0.0, -1.0) else doubleArrayOf(0.0, 1.0)
    }

    /**
     * البيضاء ملاصقة للوسادة والتصويب نحوها: اللعبة لا ترسم خط تصويب، بل الدائرة فوق البيضاء نفسها، فكانت خطوطنا
     * تختفي. الاتجاه من محور عصا اللعبة على الطاولة. ring: من ringNearCue. near: آخر قراءة أو null. full: البحث في كل الاتجاهات إن لم توجد قرب near (أثقل).
     * skip: نقاط لا تُقرأ (خطوطنا المرسومة، الكرات). يعيد null إن كانت الدائرة ليست على وسادة (تلامس كرة)
     */
    fun cushionAim(f: RgbFrame, g: TableGeom, cue: SeenBall, ring: DoubleArray, near: SeenAim?, full: Boolean, skip: (Double, Double) -> Boolean): SeenAim? {
        val R = g.ballR
        val x = ring[0]; val y = ring[1]
        val toward = cushionOf(g, ring) ?: return null
        val wd = near?.stickWidth
        var st = if (near == null) null else axisAt(f, g, x, y, near.angle + Math.PI, wd, skip)?.takeIf { stickOk(g, it) }
        if (st == null && full) st = stickAxis(f, g, x, y, toward, wd, skip)
        val d = hypot(x - cue.x, y - cue.y)
        if (st == null) {
            // عصا المبتدئين الخشبية والظاهر منها قصير: القراءة القديمة بلونها
            val w = (if (full && near == null) detectStick(f, g, cue) else null) ?: return null
            if (cos(w.angle) * toward[0] + sin(w.angle) * toward[1] < 0.02) return null
            val e = ArrayList<Int>(300)
            val ca = -cos(w.angle); val sa = -sin(w.angle)
            var r = R * 1.6
            while (r < R * 40) {
                val px = x + r * ca; val py = y + r * sa
                if (px < g.left || px > g.right || py < g.top || py > g.bottom) break
                for (o in intArrayOf(-5, -3, 0, 3, 5)) {
                    val ex = (px - o * sa).roundToInt().coerceIn(0, f.w - 1); val ey = (py + o * ca).roundToInt().coerceIn(0, f.h - 1)
                    if (!skip(ex.toDouble(), ey.toDouble())) { e.add(ex); e.add(ey); e.add(f.px[ey * f.w + ex]) }
                }
                r += 3.0
            }
            return SeenAim(w.angle, x, y, d, max(0.4, w.quality), fromStick = true, cushion = true, stickEdges = e.toIntArray())
        }
        if (cos(st.angle) * toward[0] + sin(st.angle) * toward[1] < 0.005) return null
        aimDebug?.invoke("cushionAim %.3f span %.0f off %.2f rms %.2f n %d".format(Math.toDegrees(st.angle), st.span, st.off, st.rms, st.used))
        return SeenAim(st.angle, x, y, d, 0.8, fromStick = true, cushion = true, stickEdges = st.edges, stickWidth = st.width)
    }

    /** أقل بُعد (بنصف قطر الكرة) بين البيضاء ودائرتها يُعرف منه الاتجاه حين لا تُقرأ العصا */
    const val NEAR_D = 0.5

    /** الكرة التي تلامسها الدائرة (بُعدها قطر كرة)، وأقربها إلى التلامس */
    fun ringTouches(g: TableGeom, ring: DoubleArray, cue: SeenBall?, balls: List<SeenBall>): SeenBall? {
        val R = g.ballR
        return balls.filter { it !== cue && abs(hypot(it.x - ring[0], it.y - ring[1]) - 2 * R) <= R * 0.35 && (cue == null || hypot(it.x - cue.x, it.y - cue.y) > R) }
            .minByOrNull { abs(hypot(it.x - ring[0], it.y - ring[1]) - 2 * R) }
    }

    /**
     * البيضاء ملاصقة للكرة المستهدفة o: الدائرة فوق البيضاء نفسها، فلا خط تصويب إطلاقاً. الخطان الظاهران هما اتجاه المستهدفة
     * وانحراف البيضاء، وكانا يُقرآن تصويباً (اتجاه خاطئ بعشرات الدرجات) أو تختفي خطوطنا. الاتجاه من محور عصا اللعبة.
     */
    fun touchAim(f: RgbFrame, g: TableGeom, cue: SeenBall, ring: DoubleArray, o: SeenBall, near: SeenAim?, full: Boolean, skip: (Double, Double) -> Boolean): SeenAim? {
        val R = g.ballR
        val x = ring[0]; val y = ring[1]
        val dn = hypot(o.x - x, o.y - y)
        val toward = doubleArrayOf((o.x - x) / dn, (o.y - y) / dn)
        val wd = near?.stickWidth
        var st = if (near == null) null else axisAt(f, g, x, y, near.angle + Math.PI, wd, skip)?.takeIf { stickOk(g, it, 0.25) }
        if (st == null && full) st = stickAxis(f, g, x, y, toward, wd, skip)
        val d = hypot(x - cue.x, y - cue.y)
        val ang: Double; val edges: IntArray?; val width: FloatArray?
        if (st != null) { ang = st.angle; edges = st.edges; width = st.width } else {
            val w = (if (full && near == null) detectStick(f, g, cue) else null) ?: return null
            ang = w.angle; edges = null; width = null
        }
        // العصا خلف البيضاء: الضربة نحو الكرة لا بعيداً عنها
        if (cos(ang) * toward[0] + sin(ang) * toward[1] < 0.02) return null
        // دائرة «ممنوع»: تعلو العصا والبيضاء، فقراءة العصا وحدها لا تكفي. يجب أن توافق اتجاه الدائرة نفسها
        if (ring.size > 3) { val ra = redAim(g, cue, ring) ?: return null; if (cos(ra.angle - ang) < 0.9) return null }
        aimDebug?.invoke("touchAim %.3f d %.1f %s".format(Math.toDegrees(ang), d, st?.let { "span %.0f off %.2f rms %.2f n %d".format(it.span, it.off, it.rms, it.used) } ?: "wood"))
        val a = SeenAim(ang, x, y, d, 0.9, x, y, touch = true, forbidden = ring.size > 3)
        return withAngle(cue, a, ang, edges, width)
    }

    /**
     * خط تصويب قصير ينتهي عند وسادة (البيضاء قريبة منها): اتجاه من نقطتين بينهما بكسلات قليلة، فخطأ نصف بكسل = درجة.
     * العصا أطول بكثير وتمر بمركز الدائرة نفسها، فنأخذ الاتجاه منها (في التسجيلات: ثابت في حدود 0.03 درجة، والخط يتذبذب
     * حتى درجتين)، ونضع البيضاء على المحور. near: آخر قراءة مثلها أو null. يعيد null إن لم تُقرأ العصا أو لم تنطبق الحالة
     */
    fun refineShort(f: RgbFrame, g: TableGeom, cue: SeenBall, aim: SeenAim, near: SeenAim?, skip: (Double, Double) -> Boolean): SeenAim? {
        if (!isShortToCushion(g, aim, near != null)) return null
        val R = g.ballR
        val d = max(aim.length, R)
        var st = if (near == null) null else axisAt(f, g, aim.ghostX, aim.ghostY, near.angle + Math.PI, near.stickWidth, skip)?.takeIf { stickOk(g, it, 0.2) }
        if (st == null) st = axisAt(f, g, aim.ghostX, aim.ghostY, aim.angle + Math.PI, near?.stickWidth, skip)?.takeIf { stickOk(g, it, 0.2) } ?: return null
        // عصا اللاعب نفسه: لا تبعد عن الخط أكثر من خطأ قراءته الممكن (بكسلان على طوله)
        if (st.used < 40 || abs(angDiff(st.angle, aim.angle)) > rad(0.5) + 2.0 / d) return null
        return withAngle(cue, aim, st.angle, st.edges, st.width)
    }

    /** الخط ينتهي عند وسادة وطوله حتى 4 أنصاف أقطار (4.5 إن كنا نقرأ من العصا، حتى لا تتناوب القراءتان عند الحد) */
    fun isShortToCushion(g: TableGeom, aim: SeenAim, was: Boolean): Boolean =
        !aim.fromStick && !aim.forbidden && !aim.ghostX.isNaN() && aim.length <= g.ballR * (if (was) 4.5 else 4.0) &&
            cushionOf(g, doubleArrayOf(aim.ghostX, aim.ghostY)) != null

    /** نفس التصويب بزاوية أدق، والبيضاء مُسقطة على الخط المار بمركز الدائرة بهذه الزاوية */
    fun withAngle(cue: SeenBall, aim: SeenAim, angle: Double, edges: IntArray?, width: FloatArray?): SeenAim {
        val ca = cos(angle); val sa = sin(angle)
        val t = (cue.x - aim.ghostX) * ca + (cue.y - aim.ghostY) * sa
        return SeenAim(angle, aim.endX, aim.endY, aim.length, aim.quality, aim.ghostX, aim.ghostY, aim.fromStick,
            aim.ghostX + t * ca, aim.ghostY + t * sa, aim.forbidden, aim.cushion, edges, width, aim.touch)
    }

    /** محور العصا: زاوية التصويب، طول الجزء المقروء (بكسل)، بُعد المحور عن مركز الدائرة، التشتت، عدد القياسات، ونقاط الحافتين */
    private class StickAxis(val angle: Double, val span: Double, val off: Double, val rms: Double, val used: Int, val edges: IntArray, val width: FloatArray)

    /**
     * عصا حقيقية: محورها يمر بمركز البيضاء، ومتصلة، وأطول من قطري كرة (ظل الوسادة وخطوط الطاولة لا تحقق هذا).
     * cover: أقل نسبة مقروءة من طولها (تكفي 0.2 حين يؤكد خط اللعبة الاتجاه: الكرات وخطوطنا تغطي أجزاء منها)
     */
    private fun stickOk(g: TableGeom, s: StickAxis, cover: Double = 0.4): Boolean =
        abs(s.off) <= g.ballR * 0.17 && s.rms <= 0.9 && s.span >= g.ballR * 4 && s.used * 2.0 >= s.span * cover

    private fun rgbDiff(a: Int, b: Int): Int =
        abs(((a shr 16) and 255) - ((b shr 16) and 255)) + abs(((a shr 8) and 255) - ((b shr 8) and 255)) + abs((a and 255) - (b and 255))

    private fun pxAt(f: RgbFrame, x: Double, y: Double): Int =
        f.px[y.roundToInt().coerceIn(0, f.h - 1) * f.w + x.roundToInt().coerceIn(0, f.w - 1)]

    /**
     * محور عصا اللعبة أياً كان شكلها ولونها: شريط ضيق يختلف عن القماش على جانبيه ويمر امتداده بمركز البيضاء.
     * toward: الوسادة التي نصوّب نحوها (متجه وحدة): العصا في الجهة المقابلة لها.
     */
    private fun stickAxis(f: RgbFrame, g: TableGeom, cx: Double, cy: Double, toward: DoubleArray, known: FloatArray?, skip: (Double, Double) -> Boolean): StickAxis? {
        val R = g.ballR
        val x0 = g.left + 2; val x1 = g.right - 2; val y0 = g.top + 2; val y1 = g.bottom - 2
        // 1) الاتجاه التقريبي: أكثر شعاع نقاطه تختلف عن الجانبين (والجانبان متشابهان: قماش)
        val cnt = 900
        val step = Math.PI * 2 / cnt
        val sc = IntArray(cnt)
        for (i in 0 until cnt) {
            val ca = cos(i * step); val sa = sin(i * step)
            if (-(ca * toward[0] + sa * toward[1]) < 0.005) continue
            val ox = -sa * R * 1.15; val oy = ca * R * 1.15
            var n = 0; var r = R * 1.5
            while (r < R * 48) {
                val x = cx + r * ca; val y = cy + r * sa
                if (x < x0 || x > x1 || y < y0 || y > y1) break
                val l = pxAt(f, x + ox, y + oy); val q = pxAt(f, x - ox, y - oy)
                if (rgbDiff(l, q) <= 45) { val m = pxAt(f, x, y); if (skip(x, y) || (rgbDiff(m, l) >= 60 && rgbDiff(m, q) >= 60)) n++ }
                r += 3.0
            }
            sc[i] = n
        }
        // 2) أقوى 10 اتجاهات متباعدة تُقاس كلها بدقة، ويفوز أكثرها قياساً
        var res: StickAxis? = null
        for (t in 0 until 10) {
            var bi = -1
            for (i in 0 until cnt) if (sc[i] >= 14 && (bi < 0 || sc[i] > sc[bi])) bi = i
            if (bi < 0) break
            val c = axisAt(f, g, cx, cy, bi * step, known, skip)
            if (c != null && stickOk(g, c) && (res == null || c.used > res.used)) res = c
            for (d in -6..6) sc[(bi + d + cnt) % cnt] = 0
        }
        return res
    }

    /**
     * المحور بدقة: منتصف حافتي العصا على طولها، ثم مستقيم يمر بمركز البيضاء. a0: اتجاه العصا التقريبي من البيضاء.
     * خطؤه عن خط اللعبة في التسجيلات: 0.02 درجة حين يظهر من العصا 400 بكسل، 0.04 لـ250، 0.1 لأقل من 150.
     */
    private fun axisAt(f: RgbFrame, g: TableGeom, cx: Double, cy: Double, a0: Double, known: FloatArray?, skip: (Double, Double) -> Boolean): StickAxis? {
        val R = g.ballR
        val x0 = g.left + 2; val x1 = g.right - 2; val y0 = g.top + 2; val y1 = g.bottom - 2
        val cap = 420
        val rs = DoubleArray(cap); val os = DoubleArray(cap); val los = DoubleArray(cap); val his = DoubleArray(cap)
        val width = known?.copyOf() ?: FloatArray((R * 24).toInt() + 2)
        var ang = a0
        var res: StickAxis? = null
        for (pass in 0..1) {
            val ca = cos(ang); val sa = sin(ang); val nx = -sa; val ny = ca
            var n = 0
            val lim = if (pass == 0) R * 1.5 else R * 1.1
            val m = (lim * 2).toInt()
            var r = R * 1.5 - 2.0
            while (r < R * 48 && n < cap) {
                r += 2.0
                val x = cx + r * ca; val y = cy + r * sa
                if (x < x0 || x > x1 || y < y0 || y > y1) break
                // لون القماش على الجانبين (بعيداً عن خطوطنا والكرات)
                var ol = lim + 3; while (ol < lim + 22 && skip(x - ol * nx, y - ol * ny)) ol += 4
                var oq = lim + 3; while (oq < lim + 22 && skip(x + oq * nx, y + oq * ny)) oq += 4
                val bl = pxAt(f, x - ol * nx, y - ol * ny); val bq = pxAt(f, x + oq * nx, y + oq * ny)
                if (rgbDiff(bl, bq) > 60) continue
                // أول وآخر نقطة تختلف عن القماش على الجانبين. نقاط خطوطنا وسط العصا لا تضر، أما بجانب حافتها فتُسقط الصف
                var lo = -1; var hi = -1; var c = 0; var hidden = 0
                var masked = -99; var loBad = false; var hiBad = false
                for (i in 0..2 * m) {
                    val o = (i - m) * 0.5
                    val sx = x + o * nx; val sy = y + o * ny
                    if (skip(sx, sy)) { masked = i; if (lo >= 0) { hidden++; if (i - hi <= 3) hiBad = true }; continue }
                    val p = pxAt(f, sx, sy)
                    if (min(rgbDiff(p, bl), rgbDiff(p, bq)) >= 48) {
                        if (lo < 0) { lo = i; loBad = i - masked <= 3 }
                        hi = i; c++; hiBad = false
                    }
                }
                if (lo < 0 || (loBad && hiBad)) continue
                val wi = (r / 2).toInt()
                var w = (hi - lo) * 0.5
                if (loBad || hiBad) {
                    // خطنا يغطي إحدى الحافتين: الأخرى + عرض العصا المعروف عند هذا البعد
                    val wk = width.getOrElse(wi) { 0f }.toDouble()
                    if (wk <= 0.0 || c < 3 || w > wk + 1.5 || (if (loBad) hi >= 2 * m - 1 else lo <= 1)) continue
                    rs[n] = r
                    if (loBad) { his[n] = (hi - m) * 0.5; los[n] = his[n] - wk } else { los[n] = (lo - m) * 0.5; his[n] = los[n] + wk }
                    os[n] = (los[n] + his[n]) / 2; n++
                    continue
                }
                if (w < 2.5 || w > R * 1.25 || lo <= 1 || hi >= 2 * m - 1 || (c + hidden) < w * 1.2) continue
                if (pass == 1 && wi < width.size) width[wi] = w.toFloat()
                rs[n] = r; los[n] = (lo - m) * 0.5; his[n] = (hi - m) * 0.5; os[n] = (los[n] + his[n]) / 2; n++
            }
            if (n < 14) return null
            // ملاءمة متينة: o = b + r·t مع b قريب من الصفر (المحور يمر بمركز البيضاء)، ونبذ القياسات البعيدة
            val ts = DoubleArray(n) { os[it] / rs[it] }
            java.util.Arrays.sort(ts)
            var t = ts[n / 2]; var b = 0.0
            var used = 0; var sq = 0.0; var rMin = 1e9; var rMax = 0.0; var b0 = 0.0
            for (round in 0 until 4) {
                var srr = 0.0; var sro = 0.0; var sr = 0.0; var so = 0.0; used = 0; sq = 0.0; rMin = 1e9; rMax = 0.0
                for (i in 0 until n) {
                    val e = os[i] - b - rs[i] * t
                    if (abs(e) > 1.6) continue
                    srr += rs[i] * rs[i]; sro += rs[i] * os[i]; sr += rs[i]; so += os[i]; used++; sq += e * e
                    rMin = min(rMin, rs[i]); rMax = max(rMax, rs[i])
                }
                if (used < 12) return null
                val den0 = used * srr - sr * sr
                b0 = if (den0 > 0) (so * srr - sr * sro) / den0 else 0.0
                val k = used + 3.0
                val den = k * srr - sr * sr
                t = (k * sro - sr * so) / den
                b = (so * srr - sr * sro) / den
            }
            if (pass == 1) {
                // خط أبيض ثابت العرض = مسار مرسوم لا عصا (العصا يزداد عرضها من رأسها إلى قاعدتها)
                var white = 0
                for (i in 0 until n) if (isPale(pxAt(f, cx + rs[i] * ca + os[i] * nx, cy + rs[i] * sa + os[i] * ny))) white++
                if (white >= n * 0.7) {
                    val k = max(4, n / 3)
                    val near = DoubleArray(k) { his[it] - los[it] }; val far = DoubleArray(k) { his[n - 1 - it] - los[n - 1 - it] }
                    java.util.Arrays.sort(near); java.util.Arrays.sort(far)
                    if (far[k / 2] - near[k / 2] < 2.0) return null
                }
                val e = ArrayList<Int>(n * 12)
                var i = 0
                while (i < n) {
                    for (o in doubleArrayOf(los[i] - 1.5, los[i] + 1.0, his[i] - 1.0, his[i] + 1.5)) {
                        val ex = (cx + rs[i] * ca + o * nx).roundToInt().coerceIn(0, f.w - 1); val ey = (cy + rs[i] * sa + o * ny).roundToInt().coerceIn(0, f.h - 1)
                        if (skip(ex.toDouble(), ey.toDouble())) continue
                        e.add(ex); e.add(ey); e.add(f.px[ey * f.w + ex])
                    }
                    i += 2
                }
                var aim = ang + kotlin.math.atan(t) + Math.PI
                while (aim > Math.PI) aim -= 2 * Math.PI
                while (aim < -Math.PI) aim += 2 * Math.PI
                res = StickAxis(aim, rMax - rMin, b0, sqrt(sq / used), used, e.toIntArray(), width)
            }
            ang += kotlin.math.atan(t)
        }
        return res
    }

    /**
     * العصا لم تتحرك منذ آخر قراءة: ألوان نقاط حافتيها هي نفسها (نتجاهل ما تغطيه خطوطنا الآن).
     * إن غطت خطوطنا الحافتين كلتيهما على طولهما فالعصا تحتها ما زالت في مكانها (أي دوران أكبر من نصف درجة يكشفها).
     * strict: لا نفترض ذلك، بل نشترط رؤية الحافتين
     */
    fun stickStill(f: RgbFrame, edges: IntArray, strict: Boolean, skip: (Double, Double) -> Boolean): Boolean {
        var n = 0; var same = 0
        var i = 0
        while (i + 2 < edges.size) {
            val x = edges[i]; val y = edges[i + 1]
            if (!skip(x.toDouble(), y.toDouble())) { n++; if (rgbDiff(f.px[y * f.w + x], edges[i + 2]) <= 50) same++ }
            i += 3
        }
        return if (n < 24) !strict else same >= n * 0.88
    }

    /**
     * موضع البيضاء على خط الضربة بعد انطلاقها: نبحث على الشعاع من موضعها الأصلي عن أطول امتداد أبيض بعرض الكرة،
     * ومركزه = مركز الكرة. يعيد المسافة من الموضع الأصلي (بكسلات) أو NaN إن لم تُرَ.
     */
    fun cueAlong(f: RgbFrame, g: TableGeom, x: Double, y: Double, a: Double, maxS: Double): Double {
        val R = g.ballR
        val ca = cos(a); val sa = sin(a); val nx = -sa; val ny = ca
        var bestLen = 0.0; var bestMid = Double.NaN
        var runStart = Double.NaN
        var s = -R * 0.5
        val end = maxS + R * 1.2
        while (s <= end + 1.0) {
            var w = 0
            if (s <= end) for (o in -2..2) {
                val off = o * R * 0.25
                if (whiteAt(f, x + s * ca + off * nx, y + s * sa + off * ny)) w++
            }
            if (w >= 3) {
                if (runStart.isNaN()) runStart = s
            } else if (!runStart.isNaN()) {
                val len = s - runStart
                if (len > bestLen) { bestLen = len; bestMid = (runStart + s - 1.0) / 2.0 }
                runStart = Double.NaN
            }
            s += 1.0
        }
        // امتداد أقصر من قطر الكرة تقريباً ليس الكرة (أو أطول بكثير: خط أبيض)
        if (bestLen < R * 1.1 || bestLen > R * 2.6) return Double.NaN
        return bestMid
    }

    // ---------- أول تصادم كما ترسمه اللعبة ----------

    /**
     * أول تصادم: الكرة المستهدفة (obj) واتجاه انطلاقها (nx,ny) كما يرسمه خط اللعبة نفسها.
     * objLen: طول خط اللعبة من مركز الكرة المستهدفة، cueLen: طول خط انحراف البيضاء من مركز الدائرة الشبحية (لا نرسم فوقهما).
     * measured: الاتجاه مقروء من خطوط اللعبة (وإلا فهو محسوب من المواضع).
     */
    class Contact(val obj: Int, val nx: Double, val ny: Double, val objLen: Double, val cueLen: Double, val measured: Boolean)

    /**
     * الضربات الرفيعة حساسة جداً: بكسل واحد في موضع الكرة يغيّر اتجاهها عدة درجات.
     * اللعبة ترسم الاتجاه الصحيح بنفسها: خط يخرج من الكرة المستهدفة، وخط انحراف البيضاء من الدائرة الشبحية (عمودي عليه).
     * نقرأ الخطين ونعتمدهما بدل الحساب.
     */
    fun measureContact(f: RgbFrame, g: TableGeom, aim: SeenAim, balls: List<SeenBall>, cueIdx: Int): Contact? {
        if (aim.ghostX.isNaN()) return null
        val R = g.ballR
        val gx = aim.ghostX; val gy = aim.ghostY
        val ux = cos(aim.angle); val uy = sin(aim.angle)
        var obj = -1; var bestErr = R * 0.45
        for ((i, b) in balls.withIndex()) {
            if (i == cueIdx) continue
            val dx = b.x - gx; val dy = b.y - gy
            if (dx * ux + dy * uy < -R * 0.2) continue // خلف نقطة التلامس
            val e = abs(hypot(dx, dy) - 2 * R)
            if (e < bestErr) { bestErr = e; obj = i }
        }
        if (obj < 0) return null
        val o = balls[obj]
        val n0 = atan2(o.y - gy, o.x - gx)
        // خط الكرة المستهدفة: يبدأ من مركزها، والظاهر منه ما بعد حافتها
        var objA = n0; var objRun = 0.0
        run {
            var a = n0 - rad(25.0)
            while (a <= n0 + rad(25.0)) {
                val r = gameLineRun(f, g, o.x, o.y, a, R * 1.1, R * 1.1 + R * 12, 1.0, R * 0.25)
                if (r > objRun) { objRun = r; objA = a }
                a += rad(0.25)
            }
        }
        if (objRun >= R * 0.6) objA = refineThrough(f, o.x, o.y, objA, R * 1.2, R * 1.1 + objRun - 1.0)
        // خط انحراف البيضاء من مركز الدائرة الشبحية: عمودي على اتجاه الكرة المستهدفة وفي جهة الضربة (لا للخلف)
        val side = if (cos(n0 + Math.PI / 2 - aim.angle) >= 0) Math.PI / 2 else -Math.PI / 2
        var cueA = n0 + side; var cueRun = 0.0
        run {
            var a = n0 + side - rad(25.0)
            while (a <= n0 + side + rad(25.0)) {
                // نتجاهل خط التصويب القادم نفسه
                if (abs(angDiff(a, aim.angle + Math.PI)) > rad(8.0)) {
                    val r = gameLineRun(f, g, gx, gy, a, R * 1.25, R * 1.25 + R * 12, 1.0, R * 0.25)
                    if (r > cueRun) { cueRun = r; cueA = a }
                }
                a += rad(0.25)
            }
        }
        if (cueRun >= R * 0.6) cueA = refineThrough(f, gx, gy, cueA, R * 1.3, R * 1.25 + cueRun - 1.0)
        // اتجاه الكرة المستهدفة من خطوط اللعبة: كل تقدير بوزن عكس مربع خطئه المتوقع (درجات، مقيس على ضربات حقيقية).
        // الملاءمة الحرة للخط أدق بكثير من خط يُجبر على المرور بمركز كرة مكتشفة (مركز الكرة الملونة يخطئ حتى 1.5 بكسل).
        // خط الكرة المستهدفة على استقامة مركز الدائرة الشبحية (خط المراكز)، وخط انحراف البيضاء يبدأ منه أيضاً
        val dark = g.darkVal
        var sumW = 0.0; var sumD = 0.0
        fun add(a: Double, sigmaDeg: Double) { val w = 1.0 / (sigmaDeg * sigmaDeg); sumW += w; sumD += w * angDiff(a, n0) }
        var objFree = false; var cueFree = false
        if (objRun >= R * 1.6) {
            val rB = R * 1.1 + objRun - 1.0
            val fo = fitLineFree(f, o.x, o.y, objA, R * 1.2, rB, dark, 4.0)
            aimDebug?.invoke("contact obj through %.2f free %s".format(Math.toDegrees(objA), fo?.let { "%.2f off %.2f n %.0f rms %.2f".format(Math.toDegrees(it[0]), it[1], it[2], it[3]) } ?: "-"))
            if (fo != null && fo[2] >= 12 && abs(fo[1]) <= R * 0.2 && abs(angDiff(fo[0], objA)) < rad(4.0) && abs(angDiff(fo[0], n0)) <= rad(20.0)) {
                add(fo[0], if (rB - R * 1.2 >= 40.0) 0.15 else 0.3); objFree = true
            }
        }
        if (!objFree && objRun >= R * 0.6) {
            val viaGhost = refineThrough(f, gx, gy, objA, R * 3.2, R * 3.1 + objRun - 1.0)
            aimDebug?.invoke("contact obj viaGhost %.2f".format(Math.toDegrees(viaGhost)))
            if (abs(angDiff(viaGhost, n0)) <= rad(20.0)) add(viaGhost, 0.4)
        }
        if (cueRun >= R * 1.6) {
            val rB = R * 1.25 + cueRun - 1.0
            val fc = fitLineFree(f, gx, gy, cueA, R * 1.3, rB, dark, 4.0)
            aimDebug?.invoke("contact defl through %.2f free %s".format(Math.toDegrees(cueA - side), fc?.let { "%.2f off %.2f n %.0f rms %.2f".format(Math.toDegrees(it[0] - side), it[1], it[2], it[3]) } ?: "-"))
            if (fc != null && fc[2] >= 12 && abs(fc[1]) <= R * 0.2 && abs(angDiff(fc[0], cueA)) < rad(4.0) && abs(angDiff(fc[0] - side, n0)) <= rad(20.0)) {
                add(fc[0] - side, if (rB - R * 1.3 >= 40.0) 0.25 else 0.4); cueFree = true
            }
        }
        if (!cueFree && cueRun >= R * 0.6 && abs(angDiff(cueA - side, n0)) <= rad(20.0)) add(cueA - side, 0.45)
        var nAng = n0
        var measured = false
        if (sumW > 0.0) { nAng = n0 + sumD / sumW; measured = true }
        return Contact(
            obj, cos(nAng), sin(nAng),
            if (objRun > 0) R * 1.1 + objRun else 0.0,
            if (cueRun > 0) R * 1.25 + cueRun else 0.0,
            measured
        )
    }

    private fun angDiff(a: Double, b: Double): Double {
        var d = a - b
        while (d > Math.PI) d -= 2 * Math.PI
        while (d < -Math.PI) d += 2 * Math.PI
        return d
    }

    /** الدائرة الشبحية ليست كرة: نحذف أي «كرة» مكتشفة في موضعها. */
    fun withoutGhost(balls: List<SeenBall>, aim: SeenAim?, cue: SeenBall?, g: TableGeom): List<SeenBall> {
        if (aim == null || aim.ghostX.isNaN()) return balls
        val lim = g.ballR * 0.75
        return balls.filter { it === cue || hypot(it.x - aim.ghostX, it.y - aim.ghostY) > lim }
    }

    /** حافة البيضاء بلا لون (≤ 0.16 في التسجيلات، حتى تحت الدائرة)، وحافة المخططة ملوّنة (≥ 0.34) */
    const val CLEAN_RIM = 0.2
    const val COLOR_RIM = 0.34

    /** نسبة البكسلات الملوّنة على حافة الكرة من الداخل (0.62–0.9 من نصف قطرها) */
    fun rimColor(f: RgbFrame, g: TableGeom, bx: Double, by: Double): Double {
        val R = g.ballR; var n = 0; var on = 0
        for (r in doubleArrayOf(0.62, 0.72, 0.82, 0.9)) for (k in 0 until 40) {
            val t = k * Math.PI / 20
            val x = (bx + r * R * cos(t)).roundToInt(); val y = (by + r * R * sin(t)).roundToInt()
            if (x !in 0 until f.w || y !in 0 until f.h) continue
            val c = f.px[y * f.w + x]; val v = value(c); n++
            if (v > 60 && sat(c) > 115) on++
        }
        return if (n == 0) 1.0 else on.toDouble() / n
    }

    /** تحليل إطار كامل. geomHint: آخر معايرة ناجحة (تُعاد المعايرة إن تغيرت الطاولة). */
    fun analyze(f: RgbFrame, geomHint: TableGeom?): Scene? {
        val g = geomHint ?: calibrate(f) ?: return null
        val balls = detectBalls(f, g)
        // البيضاء: الكرة البيضاء التي يخرج منها خط تصويب اللعبة. نجرب أكثر 3 كرات بياضاً ونختار أقوى خط،
        // فلا تخدعنا أي دائرة بيضاء أخرى مرسومة على الطاولة.
        // كرة مخططة غطاؤها الأبيض نحونا تُقرأ «أشد بياضاً» من البيضاء حين تغطيها الدائرة أو العصا. حافتها ملوّنة دائماً، وحافة
        // البيضاء لا: إن وُجدت كرة بيضاء الحافة فالملوّنة ليست البيضاء، والبيضاء الحافة تُجرَّب وإن كانت أقل بياضاً من غيرها
        // وضع البداية: البيضاء خارج المثلث حتماً (كانت السوداء وسطه تُؤخذ مكانها حين تغطي يد اللعبة البيضاء، ثم يبقى الخطأ)
        val rack = BreakShot.find(DoubleArray(balls.size) { g.tX(balls[it].x) }, DoubleArray(balls.size) { g.tY(balls[it].y) })
        fun racked(b: SeenBall): Boolean = rack != null && balls.indexOfFirst { it === b }.let { it >= 0 && rack.slot[it] >= 0 }
        coveredCue(f, g, balls)?.takeIf { !racked(it.first) }?.let { (c, rg) ->
            val o = ringTouches(g, rg, c, balls)
            val a = o?.let { touchAim(f, g, c, rg, it, null, true) { x, y -> balls.any { b -> b !== c && hypot(b.x - x, b.y - y) < g.ballR * 1.15 } } } ?: redAim(g, c, rg)
            return Scene(g, withoutGhost(balls, a, c, g), c, a)
        }
        val rims = balls.map { if (it.white >= 0.25) rimColor(f, g, it.x, it.y) else 1.0 }
        fun rim(b: SeenBall) = rims[balls.indexOfFirst { it === b }]
        val pure = balls.filter { it.white >= 0.4 && !racked(it) && rim(it) <= CLEAN_RIM }.sortedByDescending { it.white }.take(3)
        fun striped(b: SeenBall): Boolean = pure.isNotEmpty() && rim(b) >= COLOR_RIM
        val top = balls.filter { it.white >= 0.45 && !racked(it) }.sortedByDescending { it.white }.take(3).filter { !striped(it) }
        val whites0 = (top + pure.filter { b -> top.none { it === b } }).sortedByDescending { it.white }
        val whites = whites0.map { refineCueCenter(f, g, it) }
        var cue: SeenBall? = whites.firstOrNull()
        var aim: SeenAim? = null
        for ((wi, c) in whites.withIndex()) {
            val own0 = whites0[wi]
            // الدائرة فوق هذه الكرة وتلامس أخرى: هي البيضاء، وما يخرج منها ليس خط تصويب
            val rt = ringNearCue(f, g, c, balls.filter { it !== own0 })
            val to = if (rt == null || hypot(rt[0] - c.x, rt[1] - c.y) > g.ballR * 1.5) null else ringTouches(g, rt, c, balls.filter { it !== own0 })
            if (rt != null && to != null) {
                val ta = touchAim(f, g, c, rt, to, null, true) { x, y -> balls.any { it !== own0 && hypot(it.x - x, it.y - y) < g.ballR * 1.15 } }
                // العصا لا تُقرأ (معظمها خارج الطاولة) والبيضاء ليست ملاصقة تماماً: الاتجاه من البيضاء إلى الدائرة
                cue = c; aim = ta ?: if (hypot(rt[0] - c.x, rt[1] - c.y) >= g.ballR * NEAR_D) nearAim(f, g, c, balls) else null
                break
            }
            var a = detectAim(f, g, c)
            // البيضاء ملاصقة للكرة المستهدفة أو للوسادة: لا خط ظاهر، نقرأ الدائرة الشبحية أو خط الكرة المستهدفة
            if ((a == null || a.quality < 0.5 || a.fromStick) && c.white >= 0.4) {
                val na = nearAim(f, g, c, balls)
                if (na != null) a = na
                if (a == null || a.fromStick) {
                    val rg = rt
                    val own = whites0[wi]
                    val ca = if (rg == null) null else cushionAim(f, g, c, rg, null, true) { x, y -> balls.any { it !== own && hypot(it.x - x, it.y - y) < g.ballR * 1.15 } }
                    if (ca != null) a = ca
                }
            }
            if (a == null) continue
            if (aim == null || a.quality > aim.quality) { aim = a; cue = c }
        }
        // البيضاء الحقيقية أشد بياضاً بوضوح: لا نستبدلها بكرة مخططة لمجرد خط طويل يخرج منها بلا دائرة شبحية
        // (خط الكرة المستهدفة الطويل للعصا ذات Aim العالي يبدأ من الكرة المخططة نفسها)
        val whitest = whites.firstOrNull()
        if (whitest != null && cue !== whitest && aim != null && aim.ghostX.isNaN() && !aim.forbidden && !aim.fromStick &&
            aim.length >= g.ballR * 3 && aim.quality < 0.6 && whitest.white >= 0.6 && (cue?.white ?: 0.0) < whitest.white - 0.15) {
            cue = whitest; aim = null
        }
        // لا خط من أكثر 3 كرات بياضاً: البيضاء قد تكون أقل بياضاً من كرات مخططة (تحت عصا اللعبة أو خطوطنا). نجرب 4 أخرى
        // (كانت تُختار كرة مخططة «بيضاء» فلا يُقرأ التصويب ثوانٍ في بداية دورك)
        var extraOrig: SeenBall? = null
        if (aim == null) {
            val more = balls.filter { it.white >= 0.25 && !racked(it) && !striped(it) && whites0.none { w -> w === it } }.sortedByDescending { it.white }.take(4)
            for (c0 in more) {
                val c = refineCueCenter(f, g, c0)
                // خط اللعبة كاملاً فقط (لا قراءة من العصا ولا خط قصير): كرة مخططة بجانب خط ما قد تُقرأ «بيضاء» خطأً
                val a = detectAim(f, g, c)?.takeIf { !it.fromStick && it.quality >= 0.9 && it.length >= g.ballR * 4 } ?: continue
                if (aim == null || a.quality > aim.quality) { aim = a; cue = c; extraOrig = c0 }
            }
        }
        // خط قصير نحو وسادة: الاتجاه من العصا أدق
        val sc0 = cue; val sa0 = aim
        if (sc0 != null && sa0 != null && isShortToCushion(g, sa0, false)) {
            refineShort(f, g, sc0, sa0, null) { x, y -> balls.any { hypot(it.x - sc0.x, it.y - sc0.y) > g.ballR && hypot(it.x - x, it.y - y) < g.ballR * 1.15 } }?.let { aim = it }
        }
        // خط اللعبة يمر بمركز البيضاء الحقيقي: نضعها عليه إن قيس (أدق من ملاءمة دائرتها)
        val cue0 = cue
        val a0 = aim
        if (cue0 != null && a0 != null && !a0.cueFixX.isNaN() && hypot(a0.cueFixX - cue0.x, a0.cueFixY - cue0.y) <= g.ballR * 0.25) {
            cue = SeenBall(a0.cueFixX, a0.cueFixY, cue0.color, cue0.white, cue0.score, cue0.lineColor)
        }
        // البيضاء بمركزها المحسّن داخل قائمة الكرات (نفس الكائن، فالمحرك يجد رقمها)
        val all = balls.map { b0 ->
            val i = whites0.indexOfFirst { it === b0 }
            if (b0 === extraOrig && cue != null) cue
            else if (i < 0) b0 else if (whites[i] === cue0 && cue != null) cue else whites[i]
        }
        return Scene(g, withoutGhost(all, aim, cue, g), cue, aim)
    }
}

package com.example.poolaim

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * قراءة الدوران (Spin) من واجهة اللعبة: موضع الحلقة الحمراء على أيقونة الكرة البيضاء أعلى اليمين،
 * ودرجة دوران العصا من خانات شريط «التدوير» التي تظهر عندما يفتح اللاعب نافذة الدوران.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android (يُختبر على الكمبيوتر بنفس الكود). يقرأ الصورة فقط.
 */
object SpinVision {
    /** أيقونة الكرة البيضاء أعلى اليمين (بكسلات الالتقاط) */
    class Icon(val cx: Double, val cy: Double, val r: Double)

    /** موضع الحلقة: right يمين (+) / يسار (-)، top أعلى (+) / أسفل (-)، من -1 إلى 1 */
    class Ring(val right: Double, val top: Double)

    /** نصف قطر الأيقونة بوحدات الطاولة (كل واجهة اللعبة تتناسب مع الطاولة) */
    private const val ICON_R = 8.1
    /** أقصى إزاحة لمركز الحلقة نسبة إلى نصف قطر الأيقونة */
    private const val RING_MAX = 0.79
    private const val ANGLES = 48

    private fun lum(c: Int): Int = (((c shr 16) and 255) + ((c shr 8) and 255) + (c and 255)) / 3

    private fun whiteish(c: Int): Boolean {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        return mx >= 135 && mx - mn <= 70
    }

    private fun ringRed(c: Int): Boolean {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        return r > 140 && r - g > 65 && r - b > 45
    }

    /** يبحث عن أيقونة الكرة البيضاء في المنطقة أعلى يمين الطاولة. null = غير ظاهرة (نافذة، شاشة معتمة) */
    fun findIcon(f: RgbFrame, g: TableGeom): Icon? {
        val r = ICON_R * g.scale
        val x0 = max(0, (g.cx + 138.0 * g.scale).toInt()); val x1 = f.w - 1
        val y0 = 0; val y1 = min(f.h - 1, (g.cy - 74.0 * g.scale).toInt())
        val step = max(2, (r / 8.0).roundToInt())
        if (x1 - x0 < r * 1.6 || y1 - y0 < r * 1.6) return null
        // أفضل مركز تقريبي: أكثر نسبة بياض داخل القرص مع قلة البياض خارجه مباشرة
        var best = -1.0; var bx = 0.0; var by = 0.0
        var cy = y0 + r * 0.9
        while (cy <= y1 - r * 0.8) {
            var cx = x0 + r * 0.8
            while (cx <= x1 - r * 0.8) {
                var inN = 0; var inW = 0; var outN = 0; var outW = 0
                for (k in 0 until 16) {
                    val a = k * PI / 8
                    for (q in RADII.indices) {
                        val px = (cx + r * RADII[q] * cos(a)).toInt(); val py = (cy + r * RADII[q] * sin(a)).toInt()
                        if (px !in 0 until f.w || py !in 0 until f.h) continue
                        val c = f.px[py * f.w + px]
                        val w = whiteish(c) || (q < 3 && ringRed(c))
                        if (q < 3) { inN++; if (w) inW++ } else { outN++; if (w) outW++ }
                    }
                }
                if (inN >= 40 && outN >= 8) {
                    val sc = inW.toDouble() / inN - outW.toDouble() / outN
                    if (sc > best) { best = sc; bx = cx; by = cy }
                }
                cx += step
            }
            cy += step
        }
        if (best < 0.7) return null
        // ملاءمة الحافة: أشد هبوط للسطوع على كل شعاع (القرص الأبيض تحيط به حلقة داكنة)، مرتين مع حذف الشاذ
        var ox = bx; var oy = by; var or = r
        repeat(3) {
            val ex = DoubleArray(ANGLES); val ey = DoubleArray(ANGLES); var n = 0
            for (k in 0 until ANGLES) {
                val a = k * 2 * PI / ANGLES
                val ca = cos(a); val sa = sin(a)
                var bd = 45; var bs = -1.0
                var s = r * 0.7
                while (s <= r * 1.35) {
                    val i = sampleLum(f, ox + ca * (s - 1.0), oy + sa * (s - 1.0)); val o = sampleLum(f, ox + ca * (s + 1.0), oy + sa * (s + 1.0))
                    if (i >= 0 && o >= 0 && i - o > bd && i >= 100) { bd = i - o; bs = s }
                    s += 0.5
                }
                if (bs > 0) { ex[n] = ox + ca * bs; ey[n] = oy + sa * bs; n++ }
            }
            if (n < ANGLES * 2 / 3) return null
            val c = fitCircle(ex, ey, n) ?: return null
            ox = c[0]; oy = c[1]; or = c[2]
        }
        if (or < r * 0.85 || or > r * 1.15) return null
        return Icon(ox, oy, or)
    }

    private val RADII = doubleArrayOf(0.35, 0.6, 0.85, 1.18)

    private fun sampleLum(f: RgbFrame, x: Double, y: Double): Int {
        val xi = x.roundToInt(); val yi = y.roundToInt()
        return if (xi !in 0 until f.w || yi !in 0 until f.h) -1 else lum(f.px[yi * f.w + xi])
    }

    /** دائرة بالمربعات الصغرى مع حذف النقاط البعيدة أكثر من 1.5 بكسل عن الملاءمة الأولى */
    private fun fitCircle(ex: DoubleArray, ey: DoubleArray, n0: Int): DoubleArray? {
        var use = BooleanArray(n0) { true }
        var out: DoubleArray? = null
        for (pass in 0 until 3) {
            var n = 0; var mx = 0.0; var my = 0.0
            for (i in 0 until n0) if (use[i]) { n++; mx += ex[i]; my += ey[i] }
            if (n < 16) return null
            mx /= n; my /= n
            var suu = 0.0; var svv = 0.0; var suv = 0.0; var suuu = 0.0; var svvv = 0.0; var suvv = 0.0; var svuu = 0.0
            for (i in 0 until n0) if (use[i]) {
                val u = ex[i] - mx; val v = ey[i] - my
                suu += u * u; svv += v * v; suv += u * v; suuu += u * u * u; svvv += v * v * v; suvv += u * v * v; svuu += v * u * u
            }
            val det = suu * svv - suv * suv
            if (abs(det) < 1e-6) return null
            val a = (suuu + suvv) / 2; val b = (svvv + svuu) / 2
            val uc = (a * svv - b * suv) / det; val vc = (b * suu - a * suv) / det
            val r = sqrt(uc * uc + vc * vc + (suu + svv) / n)
            out = doubleArrayOf(uc + mx, vc + my, r)
            use = BooleanArray(n0) { abs(hypot(ex[it] - uc - mx, ey[it] - vc - my) - r) <= 1.5 }
        }
        return out
    }

    /** موضع الحلقة الحمراء داخل الأيقونة، أو null إن لم تُقرأ بوضوح (الأيقونة مغطاة أو معتمة) */
    fun readRing(f: RgbFrame, ic: Icon): Ring? {
        val x0 = max(0, (ic.cx - ic.r - 1).toInt()); val x1 = min(f.w - 1, (ic.cx + ic.r + 1).toInt())
        val y0 = max(0, (ic.cy - ic.r - 1).toInt()); val y1 = min(f.h - 1, (ic.cy + ic.r + 1).toInt())
        var n = 0; var lx = Int.MAX_VALUE; var hx = -1; var ly = Int.MAX_VALUE; var hy = -1
        var inside = 0; var white = 0
        val r2 = (ic.r + 0.5) * (ic.r + 0.5)
        for (y in y0..y1) for (x in x0..x1) {
            val dx = x - ic.cx; val dy = y - ic.cy
            if (dx * dx + dy * dy > r2) continue
            val c = f.px[y * f.w + x]
            inside++
            if (ringRed(c)) { n++; if (x < lx) lx = x; if (x > hx) hx = x; if (y < ly) ly = y; if (y > hy) hy = y } else if (whiteish(c)) white++
        }
        if (inside == 0 || white < inside * 0.6) return null
        val w = hx - lx + 1; val h = hy - ly + 1
        // قطر الحلقة ≈ 0.38 نصف قطر الأيقونة؛ أصغر أو أكبر بكثير = لون آخر فوق الأيقونة
        if (n < ic.r * 0.8 || w < ic.r * 0.22 || h < ic.r * 0.22 || w > ic.r * 0.62 || h > ic.r * 0.62) return null
        val m = ic.r * RING_MAX
        val rx = ((lx + hx) / 2.0 - ic.cx) / m; val ry = -((ly + hy) / 2.0 - ic.cy) / m
        val len = hypot(rx, ry)
        if (len > 1.2) return null
        val k = if (len > 1.0) 1.0 / len else 1.0
        return Ring(rx * k, ry * k)
    }

    /**
     * موضع الحلقة من مركز ثقل لونها الأحمر: أدق من حدودها (بكسل واحد في حدودها = 0.03 من الدوران الجانبي، يغيّر الارتداد عن
     * وسادة ملاصقة ربع درجة). تُطرح قراءته والحلقة في المنتصف تماماً. النتيجة (يمين، أعلى) كما في readRing.
     */
    fun ringCentroid(f: RgbFrame, ic: Icon): Ring? {
        var sw = 0.0; var sx = 0.0; var sy = 0.0
        val r2 = (ic.r + 0.5) * (ic.r + 0.5)
        for (y in max(0, (ic.cy - ic.r).toInt())..min(f.h - 1, (ic.cy + ic.r).toInt())) for (x in max(0, (ic.cx - ic.r).toInt())..min(f.w - 1, (ic.cx + ic.r).toInt())) {
            val dx = x + 0.5 - ic.cx; val dy = y + 0.5 - ic.cy
            if (dx * dx + dy * dy > r2) continue
            val c = f.px[y * f.w + x]
            val r = (c shr 16) and 255
            val v = r - max((c shr 8) and 255, c and 255) - 40
            if (v <= 0 || r <= 120) continue
            sw += v; sx += v * dx; sy += v * dy
        }
        if (sw < 400) return null
        val m = ic.r * RING_MAX
        val rx = sx / sw / m - 0.025; val ry = -sy / sw / m + 0.025
        val len = hypot(rx, ry)
        if (len > 1.25) return null
        val k = if (len > 1.0) 1.0 / len else 1.0
        return Ring(rx * k, ry * k)
    }

    /**
     * درجة دوران العصا من نافذة الدوران المفتوحة: عدد الخانات المضاءة (خضراء + بنفسجية) من 10 خانات أو أكثر
     * بمسافات متساوية. -1 = النافذة غير ظاهرة.
     */
    fun readLevel(f: RgbFrame, g: TableGeom): Int {
        val pitch = 4.18 * g.scale
        val xa = max(0, (g.cx - 30.0 * g.scale).toInt()); val xb = min(f.w - 1, (g.cx + 75.0 * g.scale).toInt())
        var agree = -1; var votes = 0
        for (dy in ROWS) {
            val y = (g.cy + dy * g.scale).roundToInt()
            if (y !in 0 until f.h) continue
            val lv = rowLevel(f, y, xa, xb, pitch)
            if (lv < 0) continue
            if (lv == agree) votes++ else if (votes == 0) { agree = lv; votes = 1 } else votes--
        }
        return if (votes >= 2) agree else -1
    }

    private val ROWS = doubleArrayOf(-79.3, -78.1, -76.9, -75.7, -74.5)

    /** 0 = ليست خانة، 1 = مطفأة (رمادية)، 2 = مضاءة خضراء، 3 = مضاءة بنفسجية */
    private fun cellKind(c: Int): Int {
        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
        if (g >= 170 && g - r >= 90 && g - b >= 90) return 2
        if (b >= 170 && r >= 110 && b - g >= 70 && r - g >= 25) return 3
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        return if (mx in 62..150 && mx - mn <= 34) 1 else 0
    }

    private fun rowLevel(f: RgbFrame, y: Int, xa: Int, xb: Int, pitch: Double): Int {
        val mid = DoubleArray(64); val kind = IntArray(64); var n = 0
        var x = xa
        while (x <= xb && n < 64) {
            val k = cellKind(f.px[y * f.w + x])
            if (k == 0) { x++; continue }
            var e = x
            while (e + 1 <= xb && cellKind(f.px[y * f.w + e + 1]) == k) e++
            val w = e - x + 1
            if (w >= pitch * 0.42 && w <= pitch * 0.95) { mid[n] = (x + e) / 2.0; kind[n] = k; n++ }
            x = e + 1
        }
        // أطول سلسلة خانات متتالية بالمسافة نفسها
        var i = 0
        while (i < n) {
            var j = i
            while (j + 1 < n && abs(mid[j + 1] - mid[j] - pitch) <= pitch * 0.16) j++
            val cnt = j - i + 1
            if (cnt in 10..15) {
                var lit = 0; var off = false; var ok = true
                for (q in i..j) if (kind[q] >= 2) { if (off) ok = false; lit++ } else off = true
                if (ok) return lit
            }
            i = j + 1
        }
        return -1
    }
}

package com.example.poolaim

import com.example.poolaim.AdEyes.Kind
import kotlin.math.hypot

/**
 * عقل تخطي الإعلان: ينتظر حتى يُظهر الإعلان زر إغلاقه، يتأكد أنه ثابت في مكانه، يضغطه، ثم يتأكد أنه أُغلق.
 *
 * - لا يلمس الإعلان نفسه أبداً: زر إغلاق معروف الشكل، أو زر الرجوع في الهاتف.
 * - بعض الإعلانات تفتح المتجر من زر التخطي: يرجع منه، ويفضّل أي زر آخر يظهر بعده.
 * - إعلان بلا زر ظاهر (أو زره مغطى): زر الرجوع بعد مهلة طويلة، ثم يطلب من المستخدم إغلاقه.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android.
 */
class AdPass {
    /**
     * صورة واحدة أثناء الإعلان. bar: شريط أزرار الهاتف ظاهر (اللعبة تخفيه)، أو اللعبة أعلنت الإعلان قبله. tall: الشاشة صارت رأسية.
     * buttons: أزرار الإغلاق الظاهرة. size: الضلع القصير للشاشة
     */
    class Look(val bar: Boolean, val tall: Boolean, val buttons: List<AdEyes.Button>, val size: Double)

    sealed class Act {
        object Wait : Act()
        class Tap(val x: Double, val y: Double) : Act()
        object Back : Act()
    }

    private companion object {
        /** زر ثابت في مكانه هذه المدة وهذا العدد من القراءات. بلا شريط أزرار الهاتف نتأكد أكثر */
        const val HOLD_MS = 800L
        const val HOLD = 3
        const val HOLD_BLIND_MS = 1_600L
        const val HOLD_BLIND = 4
        /** قراءة فاتها الزر (خلفيته تتحرك) لا تعيد العدّ */
        const val MISS_MS = 1_300L
        const val AFTER_TAP_MS = 1_200L
        const val SAME_TAP_MS = 3_500L
        const val MAX_TAPS = 3
        /** بعدها نتمهل: قد يكون زر المرحلة التالية من الإعلان في المكان نفسه */
        const val SLOW_TAP_MS = 9_000L
        const val MAX_ALL = 12
        /** بعد ضغطة غيّرت الشاشة ولا زر: متجر مفتوح، أو شاشة أخيرة زرها لم يظهر */
        const val LEFT_MS = 9_000L
        /** لا زر منذ بداية الإعلان */
        const val BLIND_MS = 45_000L
        const val BACK_GAP_MS = 12_000L
        const val HELP_MS = 150_000L
        /** الشاشة صارت رأسية بعد ضغطتنا: المتجر أو المتصفح */
        const val STORE_WITHIN_MS = 6_000L
        const val STORE_WAIT_MS = 1_500L
        const val STORE_GAP_MS = 2_500L
        const val MAX_STORE_BACKS = 5
        /** زر فتح المتجر: يُجرَّب بعد مهلة تزيد كل مرة إن لم يظهر غيره، ثم يُترك */
        const val AGAIN_MS = 6_000L
        const val MAX_STORES = 6
        /** اختفى الإعلان هذه المدة = انتهى */
        const val GONE_MS = 4_000L
    }

    private class Track(var x: Double, var y: Double, val kind: Kind, var hits: Int, val first: Long, var last: Long)
    private class Tried(val x: Double, val y: Double, val kind: Kind, var taps: Int, var at: Long, var stores: Int)

    /** إعلان مفتوح الآن، منذ متى */
    var open = false
        private set
    var startAt = 0L
        private set
    /** طال ولم نجد زراً: نطلب من المستخدم إغلاقه */
    var help = false
        private set
    /** زر الإغلاق ظاهر الآن */
    var ready = false
        private set
    private var seenAt = 0L
    private val tracks = ArrayList<Track>()
    private val tried = ArrayList<Tried>()
    private var tapAt = 0L
    private var backAt = 0L
    private var buttonAt = 0L
    private var tallAt = 0L
    private var store = false
    private var storeBacks = 0
    /** شاشة «فاصل إعلاني»: الإعلان قادم أو انتهى للتو */
    private var breakAt = 0L

    fun onBreak(now: Long) { if (open && now - startAt > 2_000L) { end(); after = true }; breakAt = now }
    private var after = false

    /** «فاصل إعلاني» ظهرت قبل الإعلان ولم تظهر بعدها شاشة من اللعبة: ما نراه إعلان ولو لم نعرف فيه شيئاً */
    fun due(now: Long) = breakAt > 0L && !after && now - breakAt in 600L..180_000L

    /** شاشة من اللعبة */
    fun game() { breakAt = 0L; after = false; if (open) end() }

    /** الشاشة الرأسية جزء من الإعلان أو المتجر الذي فتحه، لا تطبيق فتحه المستخدم بنفسه */
    fun tallIsOurs(now: Long): Boolean = tallAt > 0L || (open && now - tapAt < STORE_WITHIN_MS) || (open && now - startAt < STORE_WITHIN_MS) || (breakAt > 0L && now - breakAt < STORE_WITHIN_MS)

    /** الإعلان انتهى: ظهرت شاشة من اللعبة */
    fun end() { open = false; help = false; ready = false; tracks.clear(); tried.clear(); tapAt = 0L; backAt = 0L; buttonAt = 0L; tallAt = 0L; store = false; storeBacks = 0 }

    /** لا إعلان في هذه الصورة ولا شاشة معروفة */
    fun absent(now: Long) { if (open && now - seenAt > GONE_MS) end() }

    private fun near(a: Double, b: Double, x: Double, y: Double, d: Double) = hypot(a - x, b - y) < d

    fun step(l: Look, now: Long): Act {
        if (!open) { end(); open = true; startAt = now; buttonAt = now }
        seenAt = now
        val d = l.size * 0.022
        // تتبع كل زر في مكانه
        for (b in l.buttons) {
            val t = tracks.firstOrNull { it.kind == b.kind && near(it.x, it.y, b.x, b.y, d) }
            if (t == null) tracks.add(Track(b.x, b.y, b.kind, 1, now, now)) else { t.hits++; t.last = now; t.x += (b.x - t.x) * 0.3; t.y += (b.y - t.y) * 0.3 }
        }
        tracks.removeAll { now - it.last > MISS_MS }

        // خرجنا من اللعبة بسبب ضغطتنا: نرجع
        if (l.tall && tallAt == 0L) { tallAt = now; if (tapAt > 0L && now - tapAt < STORE_WITHIN_MS) { store = true; storeBacks = 0; tried.maxByOrNull { it.at }?.let { it.stores++; it.taps = 0 } } }
        if (!l.tall && tallAt > 0L) { tallAt = 0L; store = false; tracks.clear(); buttonAt = now; ready = false; return Act.Wait }

        val need = if (l.bar) HOLD else HOLD_BLIND; val hold = if (l.bar) HOLD_MS else HOLD_BLIND_MS
        fun of(t: Track) = tried.firstOrNull { it.kind == t.kind && near(it.x, it.y, t.x, t.y, d * 1.5) }
        val best = tracks.filter { it.last == now && it.hits >= need && now - it.first >= hold }
            .filter { t -> of(t)?.let { (it.taps < MAX_TAPS || (it.taps < MAX_ALL && now - it.at > SLOW_TAP_MS)) && (it.stores == 0 || (it.stores < MAX_STORES && now - it.at > AGAIN_MS * it.stores)) } ?: true }
            .minWithOrNull(compareBy<Track> { of(it)?.stores ?: 0 }.thenBy { of(it)?.taps ?: 0 }.thenBy { it.kind.ordinal }.thenByDescending { it.hits })
        ready = best != null
        if (best != null) {
            buttonAt = now; help = false
            val o = of(best)
            if (now - tapAt < AFTER_TAP_MS || (o != null && now - o.at < SAME_TAP_MS)) return Act.Wait
            if (o == null) tried.add(Tried(best.x, best.y, best.kind, 1, now, 0)) else { o.taps++; o.at = now }
            tapAt = now; tracks.clear()
            return Act.Tap(best.x, best.y)
        }
        if (store) {
            if (now - tallAt < STORE_WAIT_MS || now - backAt < STORE_GAP_MS) return Act.Wait
            if (storeBacks >= MAX_STORE_BACKS) { help = true; return Act.Wait }
            storeBacks++; backAt = now
            return Act.Back
        }
        // زر الرجوع في الهاتف: فقط والإعلان مؤكد، فهو في اللعبة يخرج من الشاشة
        val quiet = now - maxOf(buttonAt, tapAt, startAt)
        if (now - startAt > HELP_MS) help = true
        if (!l.bar && !l.tall) return Act.Wait
        if (quiet >= (if (tapAt > 0L) LEFT_MS else BLIND_MS) && now - backAt >= BACK_GAP_MS) { backAt = now; return Act.Back }
        return Act.Wait
    }
}

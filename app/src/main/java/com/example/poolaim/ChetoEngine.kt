package com.example.poolaim

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * عقل وضع «شيتو»: من صورة الشاشة إلى ما يُرسم فوق اللعبة.
 *
 * ملف Kotlin خالص بلا أي استيراد من Android، فيُختبر على الكمبيوتر بتسجيلات لعب حقيقية بنفس الكود الذي يعمل على الهاتف.
 * يستدعيه ChetoService لكل إطار ملتقط، ويرسم ChetoOverlayView النتيجة.
 *
 * المبادئ:
 *  - لا نرسم فوق خطوط اللعبة إطلاقاً (خط التصويب، خط انحراف البيضاء، خط الكرة المستهدفة): اللعبة ترسمها بنفسها،
 *    ومساراتنا تبدأ من حيث تنتهي، فتبقى قراءة الشاشة نظيفة ولا ترمش الخطوط.
 *  - أول تصادم يُؤخذ من خطوط اللعبة نفسها (أدق من حسابه من مواضع الكرات في الضربات الرفيعة).
 *  - القوة تُقرأ مباشرة من شريط القوة أثناء السحب.
 */
class ChetoEngine {

    /** ما يُرسم: المسارات بوحدات الطاولة + التحويل إلى بكسلات الالتقاط. */
    class Frame(
        val geom: TableGeom,
        val pred: PoolPhysics.Prediction,
        val cue: Int,
        val capW: Int,
        val capH: Int,
        /** لون مسار كل كرة = لونها الحقيقي (البيضاء تُرسم بالأبيض) */
        val colors: IntArray,
        /** لكل كرة: طول بداية مسارها (بكسلات الالتقاط، من مركزها) الذي ترسمه اللعبة بنفسها أو تغطيه الكرة، فلا نرسم فوقه */
        val skips: DoubleArray,
        /**
         * مناطق لا نرسم فوقها أبداً (بكسلات الالتقاط): خطوط اللعبة نفسها ودائرتها الشبحية.
         * keepSegs: لكل خط (x1, y1, x2, y2)، بعرض keepHalf على كل جانب. keepCircles: لكل دائرة (x, y, r).
         * لو عبر مسار كرة أخرى خط التصويب لقطعه في الصورة الملتقطة فلا يُقرأ الخط (اختفاء/اهتزاز)؛ هكذا يمر خطنا «تحت» خط اللعبة
         */
        val keepSegs: FloatArray = FloatArray(0),
        val keepHalf: Float = 0f,
        val keepCircles: FloatArray = FloatArray(0),
        /**
         * لكل كرة: طول الجزء الموثوق من مسارها (وحدات الطاولة). بعده يتغيّر المسار بفرق تصويب عُشر درجة
         * (حدود دقة قراءة الشاشة)، فيُرسم متقطعاً. لا نهائي = المسار كله موثوق.
         */
        val trust: DoubleArray = DoubleArray(0),
        /** اقتراح التصويب: الجيب المختار وعلامة السحب وسهم التدوير، أو null */
        val hint: Hint? = null
    )

    /**
     * علامات اقتراح التصويب. pocket: الجيب (-1 = لا جيب). hot: التصويب الحالي يُدخل الكرة فعلاً في المحاكاة.
     * barX/barY: علامة السحب بجانب شريط القوة (بكسلات الالتقاط، NaN = لا تُرسم). pullOk: السحب الحالي عند العلامة.
     * from/to: اتجاه العصا الآن والاتجاه المطلوب (راديان، NaN = لا سهم). clear: كرات قرب الجيب لا نغطيها (x, y, r).
     * tap: طاولة الجيب المحدد، واللاعب لم يختر هذا الجيب في اللعبة بعد.
     */
    class Hint(
        val pocket: Int, val hot: Boolean, val barX: Double, val barY: Double, val pullOk: Boolean,
        val from: Double, val to: Double, val clear: FloatArray, val tap: Boolean = false
    )

    /** حالة الاقتراح (للأيقونة): متوقف، ينتظر تصويباً، يبحث، جاهز، لا ضربة سهلة (أسلم لمس)، لا شيء */
    enum class Suggest { OFF, WAIT, BUSY, READY, HARD, NONE }

    enum class Kind { KEEP, HIDE, SHOW }

    class Result(val kind: Kind, val frame: Frame? = null)

    private val keep = Result(Kind.KEEP)
    private val hide = Result(Kind.HIDE)

    /**
     * أقصى سرعة انطلاق للعصا الحالية (وحدة/ثانية) = «قوة العصا» في الوضع التلقائي: من خانات العصا المستخدمة في قائمة
     * العصيان، وإلا من مواضع وقوف الكرات بعد الضربة (CueLearn). PoolPhysics.barPower: 666 للمبتدئين (بلا خانات) ثم زيادة ثابتة لكل خانة.
     */
    var cuePower = DEFAULT_CUE_POWER
        private set

    companion object {
        /** tableSigns: طاولة Lucky Shot */
        const val LUCKY = 32
        /** سهم التدوير: قوس حول البيضاء بهذا النصف قطر (بنصف قطر الكرة)، ولا يُرسم لفرق أصغر من ARC_MIN (راديان) */
        const val ARC_R = 5.5
        const val ARC_MIN = 0.05
        /** يبدأ القوس بعد خط اللعبة بقليل فلا يغطيه (راديان) */
        fun arcGap(d: Double) = min(0.09, abs(d) / 3)

        /** مركز علامة الجيب ونصف قطرها (بكسلات الالتقاط) */
        fun pocketMark(g: TableGeom, p: Int): DoubleArray {
            val x = when (p) { 0, 5 -> -130.8; 1, 4 -> 0.0; else -> 130.8 }
            val y = (if (p < 3) -1 else 1) * (if (p == 1 || p == 4) 69.8 else 67.3)
            return doubleArrayOf(g.pxX(x), g.pxY(y), g.ballR * 1.4)
        }

        /**
         * القيمة قبل أول قياس (أول تشغيل على الإطلاق): القوة الفعلية لعصا المبتدئين كما قيست من ضربات حقيقية
         * (سرعة البيضاء الفعلية في أكثر من 30 ضربة على 5 تسجيلات تطابق 640–666 = المستوى 1). بعدها تُحفظ القيمة المقاسة وتُستخدم فور الدخول للطاولة.
         */
        const val DEFAULT_CUE_POWER = 666.0

        /** قراءتان للحلقة أقرب من هذا (≈ بكسلان على الأيقونة) تُعدّان الدوران نفسه */
        private const val SPIN_NEAR = 0.07

        /** نصف قطر الكرة (بكسل) الذي قيست عنده الإزاحات التالية */
        private const val REF_R = 17.48
        /** حساب الكسرة: أقل عينات قبل أول عرض، ثم الوقت المسموح في كل صورة (نانو ثانية) */
        private const val CAST_FIRST = 8
        private const val CAST_NS = 20_000_000L

        /** إزاحة صورة الكرة عن خطوط اللعبة (بكسل): وسيط 1169 تلامساً في 22 تسجيلاً، نفسها لكل الألوان والمواضع */
        private const val BALL_DX = 0.74
        private const val BALL_DY = 0.42
    }

    /**
     * درجة دوران العصا (عدد الخانات المضاءة في نافذة الدوران). تُقرأ تلقائياً كلما فتح اللاعب النافذة ليختار الدوران؛
     * ولا دوران بلا فتحها، فتكون معروفة دائماً قبل أول ضربة بدوران.
     */
    var spinLevel = 0
        private set

    /** يُستدعى (على نفس الخيط) عند قراءة درجة دوران جديدة، لحفظها */
    var onSpinLevel: ((Int) -> Unit)? = null

    fun restoreSpinLevel(level: Int) { if (level in 0..15) spinLevel = level }

    // الدوران المختار كما تعرضه أيقونة البيضاء أعلى اليمين (-1..1)
    private var spinIcon: SpinVision.Icon? = null
    private var spinIconAt = 0L
    private var spinIconAlt: SpinVision.Icon? = null
    private var spinR = 0.0
    private var spinT = 0.0
    private var spinPendR = 0.0
    private var spinPendT = 0.0
    private var spinPendN = 0
    // متوسط أول القراءات بعد كل اختيار (يصقل أقل من بكسل)، ثم يُجمَّد
    private var spinSumR = 0.0
    private var spinSumT = 0.0
    private var spinSumN = 0
    private var levelPend = -1
    /** آخر إطار ظهرت فيه نافذة الدوران */
    private var popupAt = 0L
    /** سطوع القماش عند آخر معايرة، ومتى بدأ التعتيم الحالي (0 = الطاولة مضيئة) */
    private var feltBase = 0
    private var dimSince = 0L

    /** نافذة الدوران مفتوحة: درجة دوران العصا من خاناتها (قراءتان متتاليتان متفقتان) */
    private fun readSpinLevel(f: RgbFrame) {
        val g = geom ?: (if (savedW == f.w && savedH == f.h) savedGeom else null) ?: return
        val lv = SpinVision.readLevel(f, g)
        if (lv < 0) return
        popupAt = lastNow
        spinSumR = 0.0; spinSumT = 0.0; spinSumN = 0
        if (lv == levelPend && lv != spinLevel) {
            spinLevel = lv
            forceSim = true
            trackDebug?.invoke("spin level $lv")
            onSpinLevel?.invoke(lv)
        }
        levelPend = lv
    }

    /**
     * الدوران المختار من حلقة الأيقونة. لا يتغير في اللعبة إلا من نافذة الدوران، فنثبّته (لا ارتعاش في الخطوط): التغيير
     * الواضح يُعتمد بعد إطارين متفقين، ثم تصحيح دقيق واحد من متوسط 8 قراءات، ثم يُجمَّد. إن لم تُقرأ الأيقونة (رسالة أو نافذة فوقها) يبقى آخر دوران معروف؛ وإن لم توجد أصلاً فلا دوران كما كان.
     */
    private fun readSpin(f: RgbFrame, g: TableGeom, now: Long) {
        val wait = if (spinIcon == null) 400L else 3000L
        if (spinIconAt == 0L || now - spinIconAt >= wait) {
            spinIconAt = now
            val ni = SpinVision.findIcon(f, g)
            val cur = spinIcon
            fun near(a: SpinVision.Icon, b: SpinVision.Icon) = hypot(a.cx - b.cx, a.cy - b.cy) <= a.r * 0.06 && abs(a.r - b.r) <= a.r * 0.05
            if (ni != null) {
                if (cur == null) spinIcon = ni
                // متوسط متحرك يصقل المركز أقل من بكسل؛ موضع آخر لا يُعتمد إلا إذا تكرر
                else if (near(cur, ni)) { spinIcon = SpinVision.Icon(cur.cx * 0.7 + ni.cx * 0.3, cur.cy * 0.7 + ni.cy * 0.3, cur.r * 0.7 + ni.r * 0.3); spinIconAlt = null }
                else { val alt = spinIconAlt; if (alt != null && near(alt, ni)) { spinIcon = ni; spinIconAlt = null } else spinIconAlt = ni }
            }
        }
        val ring = spinIcon?.let { SpinVision.readRing(f, it) } ?: return
        noteFineSpin(f)
        // الحلقة في المنتصف تقريباً = بلا دوران. حد الخروج من الصفر أعلى من حد الدخول إليه، فلا تتبدل القراءة بينهما
        val zero = hypot(ring.right, ring.top) < (if (spinR == 0.0 && spinT == 0.0) 0.08 else 0.055)
        val r = if (zero) 0.0 else ring.right
        val t = if (zero) 0.0 else ring.top
        if (hypot(r - spinR, t - spinT) <= SPIN_NEAR && zero == (spinR == 0.0 && spinT == 0.0)) {
            spinPendN = 0
            if (!zero && spinSumN < 8) {
                spinSumR += r; spinSumT += t; spinSumN++
                if (spinSumN == 8) { spinR = spinSumR / 8; spinT = spinSumT / 8 }
            }
            return
        }
        if (spinPendN > 0 && hypot(r - spinPendR, t - spinPendT) <= SPIN_NEAR) spinPendN++ else spinPendN = 1
        spinPendR = r; spinPendT = t
        if (spinPendN >= 2) {
            spinR = r; spinT = t; spinPendN = 0; fineSpinN = 0
            spinSumR = 0.0; spinSumT = 0.0; spinSumN = 0
            trackDebug?.invoke("spin right %.3f top %.3f level %d".format(r, t, spinLevel))
        }
    }

    /** آخر قراءات الدوران الدقيقة (تُستعمل للضربة المرتدة عن وسادة ملاصقة: الدوران الجانبي هناك يغيّر الاتجاه نفسه) */
    private val fineSpinR = DoubleArray(15)
    private val fineSpinT = DoubleArray(15)
    private var fineSpinN = 0

    private fun noteFineSpin(f: RgbFrame) {
        if (spinR == 0.0 && spinT == 0.0) { fineSpinN = 0; return }
        val c = SpinVision.ringCentroid(f, spinIcon ?: return) ?: return
        // الحلقة ما زالت تتحرك إلى موضعها بعد إغلاق النافذة
        if (hypot(c.right - spinR, c.top - spinT) > 0.12) return
        fineSpinR[fineSpinN % 15] = c.right; fineSpinT[fineSpinN % 15] = c.top; fineSpinN++
    }

    /** الدوران الدقيق (يمين، أعلى): وسيط آخر القراءات، وإلا القراءة العادية */
    private fun fineSpin(): DoubleArray {
        if ((spinR == 0.0 && spinT == 0.0) || fineSpinN < 5) return doubleArrayOf(spinR, spinT)
        val m = min(fineSpinN, 15)
        return doubleArrayOf(median(fineSpinR.take(m)), median(fineSpinT.take(m)))
    }

    /** هل قيست قوة العصا الحالية من ضربة حقيقية بعد (وإلا فهي القيمة المحفوظة أو الافتراضية) */
    var cuePowerMeasured = false
        private set

    /** يُستدعى (على نفس الخيط) عند تغيّر قوة العصا المقاسة، لحفظها وعرضها */
    var onCuePower: ((Double) -> Unit)? = null

    /**
     * أبعاد الطاولة من آخر معايرة ناجحة على نفس حجم الالتقاط. كل طاولات اللعبة بنفس الأبعاد وفي نفس مكان الشاشة؛
     * إن لم تُقرأ حواف طاولة (زخارف أو ألوان مختلفة) نستعملها بعد التحقق من القماش والجيوب.
     */
    private var savedGeom: TableGeom? = null
    private var savedW = 0
    private var savedH = 0
    /** عدد المعايرات من الحواف التي طابقت الأبعاد المحفوظة (تأكيدها). أبعاد مؤكدة لا تستبدلها طاولة واحدة مقروءة خطأ */
    private var savedHits = 0
    /** المحفوظة مأخوذة من طاولة حوافها واضحة (لا من زخارف إطار)؛ إن لم تكن، تستبدلها أول قراءة واضحة مطابقة */
    private var savedClean = true
    /** معايرات متتالية متطابقة فيما بينها تخالف المحفوظة (مرشح بديل) */
    private var altGeom: TableGeom? = null
    private var altHits = 0
    var onGeomSaved: ((Int, Int, TableGeom, Int) -> Unit)? = null

    fun restoreGeom(w: Int, h: Int, cx: Double, cy: Double, scale: Double, hits: Int) {
        if (w <= 0 || h <= 0 || scale <= 0.0 || cx.isNaN() || cy.isNaN()) return
        savedW = w; savedH = h
        savedGeom = TableGeom(cx, cy, scale, 0, 0, 0)
        savedHits = hits.coerceIn(0, 1000)
        savedClean = true
    }

    private fun sameLayout(a: TableGeom, b: TableGeom) =
        abs(a.cx - b.cx) <= 1.5 && abs(a.cy - b.cy) <= 1.5 && abs(a.scale / b.scale - 1.0) <= 0.004

    /** معايرة جديدة من حواف الطاولة: تؤكد المحفوظة، أو تستبدلها فقط إن تكررت طويلاً (تغيّر الشاشة أو تخطيط اللعبة) */
    private fun noteEdgeGeom(w: Int, h: Int, ng: TableGeom) {
        val sg = if (savedW == w && savedH == h) savedGeom else null
        if (sg != null && sameLayout(sg, ng)) {
            altGeom = null; altHits = 0
            var cur: TableGeom = sg; var persist = false
            // أبعاد مؤكدة من طاولة مزخرفة الإطار: أول قراءة من طاولة حوافها واضحة (التدريب الزرقاء مثلاً) تحل محلها بنفس التأكيد
            if (!savedClean && !ng.fromClusters) { savedGeom = ng; savedClean = true; cur = ng; persist = true }
            if (savedHits < 1000) {
                savedHits++
                // نحفظ التأكيد أحياناً فقط (لا كتابة كل 3 ثوانٍ)
                if (savedHits <= 10 || savedHits % 20 == 0) persist = true
            }
            if (persist) onGeomSaved?.invoke(w, h, cur, savedHits)
            return
        }
        val alt = altGeom
        if (alt != null && sameLayout(alt, ng)) altHits++ else { altGeom = ng; altHits = 1 }
        // أبعاد غير مؤكدة (أول تشغيل) تُستبدل بسرعة؛ المؤكدة لا تُستبدل إلا بعد ~5 دقائق متواصلة من الأبعاد الجديدة
        if (sg == null || (savedHits < 5 && altHits >= 10) || altHits >= 100) {
            savedGeom = ng; savedW = w; savedH = h; savedHits = 1; savedClean = !ng.fromClusters
            altGeom = null; altHits = 0
            onGeomSaved?.invoke(w, h, ng, 1)
        }
    }

    /** معامل السرعة (1 = ثوابت اللعبة). للمعايرة على تسجيلات حقيقية فقط */
    var speedScale = 1.0

    /** قيمة محفوظة من جلسة سابقة (تبقى حتى تُقاس من ضربة جديدة) */
    fun restoreCuePower(p: Double) {
        if (p in 600.0..900.0) {
            learn.restore(PoolPhysics.barsOf(p))
            cuePower = PoolPhysics.barPower(learn.bars); cuePowerRestored = true
        }
    }

    // ---------- «تلقائي»: العصا من قائمة اللعبة، وإلا من الضربات ----------

    private val learn = CueLearn()
    /** عدد خانات القوة المعروف الآن (-1 = لم يُعرف) */
    val cueBars: Int get() = learn.bars
    /** معروف من قائمة العصيان */
    val cueFromMenu: Boolean get() = learn.fromMenu
    /** آخر عصا قُرئت «قيد الاستخدام» */
    var menuCue: CueMenu.Cue? = null
        private set
    private var menuPend: CueMenu.Cue? = null
    private var menuAt = 0L

    /** ضربة انتهت ومواضع وقوفها معروفة: تُحسب كلفتها على خيط جانبي (CueLearn.costs) ثم تعود إلى learned */
    var onLearn: ((ShotCheck.Shot) -> Unit)? = null

    fun learned(c: DoubleArray) {
        if (!learn.fromMenu) { if (learn.add(c)) useBars("shots"); return }
        // القوة مقفولة على قائمة العصيان: الضربات لا تغيّرها، تنبّه فقط إن دلّت على عدد خانات آخر
        // (مثلاً انتقل بين الأوفلاين والأونلاين، فتغيرت خانات العصا نفسها، ولم يفتح القائمة)
        watch.add(c)
        val d = abs(watch.bars - learn.bars)
        setDoubt(if (watch.sure && (d >= 2 || d == 1 && watch.shots >= 4)) watch.bars else -1)
    }

    private val watch = CueLearn()
    /** عدد الخانات الذي تدل عليه الضربات حين يخالف المقفول من القائمة. -1 = لا خلاف */
    var cueDoubt = -1
        private set
    var onCueDoubt: (() -> Unit)? = null

    private fun setDoubt(b: Int) {
        if (b == cueDoubt) return
        cueDoubt = b
        trackDebug?.invoke("cue doubt $b (locked ${learn.bars})")
        onCueDoubt?.invoke()
    }

    private fun useBars(from: String) {
        val np = PoolPhysics.barPower(learn.bars)
        val first = !cuePowerMeasured
        cuePowerMeasured = true
        trackDebug?.invoke("cue bars ${learn.bars} from $from power $np")
        if (np != cuePower) { cuePower = np; if (manualPower.isNaN()) forceSim = true } else if (!first && from == "shots") return
        onCuePower?.invoke(np)
    }

    /** قائمة العصيان ظاهرة الآن (تحتاج صوراً أسرع: قد يختار عصا ويغلقها فوراً) */
    var cueListOpen = false
        private set

    /**
     * قائمة العصيان مفتوحة: العصا «قيد الاستخدام» وخاناتها. قراءتان متتاليتان متفقتان (القائمة قد تكون في حركة)،
     * أو آخر قراءة إن أُغلقت القائمة قبل الثانية: اختيار عصا وإغلاق سريع لا يُترك على العصا القديمة
     */
    private fun readCueMenu(f: RgbFrame, now: Long) {
        if (now - menuAt < (if (cueListOpen) 90L else 200L)) return
        menuAt = now
        cueListOpen = CueMenu.looksOpen(f)
        val p = menuPend
        if (!cueListOpen) { menuPend = null; if (p != null) takeCue(p); return }
        // العصا المستخدمة خارج الجزء الظاهر من القائمة: تبقى آخر قراءة
        val c = CueMenu.read(f) ?: return
        menuPend = c
        if (c.same(p) && abs(c.y - p!!.y) <= f.h / 200) takeCue(c)
    }

    private fun takeCue(c: CueMenu.Cue) {
        // فُتحت القائمة وتأكدت العصا: التنبيه السابق انتهى
        watch.clear(); setDoubt(-1)
        val old = menuCue
        if (c.same(old) && learn.fromMenu && learn.bars == c.power && spinLevel == c.spin) return
        menuCue = c
        trackDebug?.invoke("cue menu: $c")
        learn.menu(c.power)
        useBars("menu")
        if (c.spin != spinLevel && c.spin in 0..15) { spinLevel = c.spin; forceSim = true; onSpinLevel?.invoke(c.spin) }
    }

    /** قوة يختارها المستخدم من القائمة العائمة (NaN = تلقائي: القوة المقاسة) */
    var manualPower = Double.NaN

    /** القوة المستخدمة في المحاكاة */
    val effectivePower: Double get() = if (manualPower.isNaN()) cuePower else manualPower

    /** القيمة الحالية من جلسة سابقة */
    var cuePowerRestored = false
        private set

    /** للاختبار فقط */
    var trackDebug: ((String) -> Unit)? = null

    /** تمييز الأجزاء غير المضمونة من المسارات (تُرسم متقطعة) */
    var markUncertain = true
        set(v) { if (field != v) { field = v; forceSim = true; trustArr = DoubleArray(0) } }
    private var trustArr = DoubleArray(0)
    private var trustAt = 0L
    var debugPull = false

    // تتبع البيضاء بعد إطلاق الضربة (لقياس قوة العصا)
    private var trk = false
    private var trkX = 0.0
    private var trkY = 0.0
    private var trkA = 0.0
    private var trkMax = 0.0
    private var trkPull = 0.0
    private var trkStart = 0.0
    private var trkMiss = 0
    private val trkT = ArrayList<Double>()
    private val trkS = ArrayList<Double>()

    /** أثناء تتبع البيضاء بعد الضربة نحتاج كل الإطارات (أدق قياس للسرعة) لنصف ثانية فقط */
    val wantsFastFrames: Boolean get() = trk

    // الطاولة
    private var geom: TableGeom? = null
    private var geomAt = 0L
    private var geomMissSince = 0L

    // الكرات (تُكتشف على صورة نظيفة، وتبقى ثابتة أثناء التصويب)
    private var balls: List<SeenBall> = emptyList()
    private var cueIdx = -1
    /** مركز البيضاء الحالي مأخوذ من خط اللعبة (أدق من ملاءمة دائرتها) */
    private var cueOnLine = false
    private var ballsAt = 0L

    // حالة العرض
    private var shown = false
    private var lastAimAt = 0L
    private var hiddenAt = 0L

    // شريط القوة
    private var barX = -1
    // مرجع الشريط في السكون (رأس العصا وأسفلها): تصويت على قراءات السكون طوال الجلسة، لا أول قراءات فقط.
    // كان المرجع يُبنى من أول 5 قراءات ثم تُرفض كل قراءة بعيدة عنه؛ فإن بدأت الجلسة (أو أُعيد الضبط) أثناء حركة الشريط أو
    // مرور عصا اللعبة فوق عموده، ثبت مرجع خاطئ طوال الجلسة فتُقرأ القوة أقل من الحقيقية وتخطئ الارتدادات
    private val restVoteKey = LongArray(48)
    private val restVoteCnt = IntArray(48)
    // نوع شريط القوة المعتمد (0 حديث، 1 كلاسيكي، 2 شريط التمرير، -1 لم يُعرف بعد) ونسبة أقصى نزول لكل نوع (مقاسة بسحب كامل):
    // الحديث 90.2% من طول الشريط، الكلاسيكي 92.7% (رأس العصا الأبيض يقف عند 680 من 285..711 في تسجيلين، وضربة بسحب كامل
    // بعصا المبتدئين تطابق مسارها عند 660 ≈ 666)، والمقبض 98.9% من مداه حتى قاع المجرى (يقف عند 680 من 239..685)
    private var barKind = -1
    private var kindVotes = 0
    private var kindTip = Double.NaN
    /** رأس العصا في آخر قراءة عند موضع سكونه (لا سحب ولا سحبة ضعيفة لم تُقرأ) */
    private var tipAtRest = false
    /** السحب الذي رُسم به التنبؤ آخر مرة */
    private var drawPull = 1.0
    /** اعتُمدت قراءة من السحب الحالي (lastPull ليس قوة الضربة السابقة) */
    private var pullOk = false
    /** تُقرأ السحبة الضعيفة للشريط الحديث: آخر ما رُئي سكون أو سحبة ضعيفة (لا إفلات من سحبة قوية) */
    private var weakArm = false
    /** السحبة الضعيفة للحديث في هذا الإطار (للرسم فقط)، أو NaN */
    private var weakNow = Double.NaN
    /** بداية السحبة الحالية، وآخر قراءة ثابتة لمقدارها ومتى */
    private var pullBeganAt = 0L
    private var pullReadAt = -1L
    private var pullLast = 0.0
    private var weakPrev = Double.NaN
    private var restVoteN = 0
    private var restRefTip = Double.NaN
    private var barBottom = Double.NaN
    // الشريط ينزلق من حافة الشاشة عند تبدّل الدور: العمود المرشح من قراءة سابقة، وعدد الإطارات المتتالية بلا قراءة في العمود المعتمد
    private var barCandX = -1
    private var barMiss = 0
    private var barSeekX = -1
    // آخر لحظة قُرئ فيها شريط القوة في عموده المعروف قراءة سليمة: غيابه = ليس دورك (دور الخصم، نافذة فوق اللعبة)
    private var barSeenAt = 0L
    private var prevRaw = Double.NaN
    private var pullingAt = -1_000_000L
    private var pullingNow = false
    var lastPull = 0.5
        private set
    /** آخر قراءتين للسحب متطابقتان (اليد ثابتة قبل الإفلات) */
    private var pullSteady = false
    /** متى تغيّر السحب المرسوم آخر مرة، ومتى بدأ نزوله المفاجئ (لحظة الإفلات) */
    private var drawPullAt = 0L
    private var dropAt = 0L
    private var steadyPull = Double.NaN
    private var steadyAt = 0L
    private var lastNow = 0L
    private var bigJump = 0
    private var pullFrames = 0

    /** اللاعب يسحب العصا الآن: نقرأ الإطارات أسرع لتتحرك المسارات بسلاسة مع القوة */
    val isPulling: Boolean get() = pullingNow

    /** للاختبار: آخر قراءة */
    var lastAim: SeenAim? = null
        private set
    var lastContact: TableVision.Contact? = null
        private set
    val currentBalls: List<SeenBall> get() = balls
    /** هل الطاولة ظاهرة الآن (لتقليل معدل الالتقاط خارج اللعب) */
    val hasTable: Boolean get() = geom != null
    /** ما يُرى من شريط المباراة في هذه الصورة. قراءة فقط، لا تغيّر شيئاً في المحرك. 0 = لا شيء */
    fun liveSigns(f: RgbFrame): Int = geom?.let { BallTypes.signs(f, lineGeom(it, f.w, f.h)) } ?: 0
    val currentCue: Int get() = cueIdx

    fun reset() {
        trk = false
        geom = null; balls = emptyList(); cueIdx = -1; cueOnLine = false; shown = false; frozen = null; pullHist.clear(); forceSim = true; sAng = Double.NaN
        clearShot(); clearRules(); clearIds()
        barX = -1; clearRestRef(); prevRaw = Double.NaN; drawPull = 1.0; drawPullAt = 0L; dropAt = 0L; pullOk = false; weakArm = false; weakNow = Double.NaN; weakPrev = Double.NaN
        spinIcon = null; spinIconAlt = null; spinIconAt = 0L; spinR = 0.0; spinT = 0.0; spinPendN = 0; levelPend = -1; popupAt = 0L; feltBase = 0; dimSince = 0L
    }

    private fun clearRestRef() {
        restVoteN = 0; restRefTip = Double.NaN; barBottom = Double.NaN; barCandX = -1; barMiss = 0; barSeekX = -1
    }

    /**
     * قراءة سكون للشريط: طولها (من رأس العصا إلى أسفلها) ثابت بالنسبة لمقياس الطاولة (≈106 وحدة على كل الطاولات)؛
     * القراءات العابرة (حركة الشريط، لمسة، رسالة، عصا اللعبة فوق العمود) أقصر أو أطول بكثير فلا تُحتسب.
     * المرجع = أكثر زوج (رأس، أسفل) تكراراً مع جيرانه ±2 بكسل؛ فيصحح نفسه إن بدأ خاطئاً.
     */
    private fun voteRest(tip: Double, bottom: Double, g: TableGeom): Boolean {
        val len = (bottom - tip) / g.scale
        if (len < 70.0 || len > 150.0) return false
        val key = tip.roundToInt().toLong() * 100000L + bottom.roundToInt().toLong()
        var i = 0
        while (i < restVoteN && restVoteKey[i] != key) i++
        if (i < restVoteN) {
            restVoteCnt[i]++
            if (restVoteCnt[i] >= 1_000_000) for (j in 0 until restVoteN) restVoteCnt[j] = (restVoteCnt[j] + 1) / 2
        } else {
            if (restVoteN == restVoteKey.size) {
                var mi = 0
                for (j in 1 until restVoteN) if (restVoteCnt[j] < restVoteCnt[mi]) mi = j
                restVoteN--
                restVoteKey[mi] = restVoteKey[restVoteN]; restVoteCnt[mi] = restVoteCnt[restVoteN]
            }
            restVoteKey[restVoteN] = key; restVoteCnt[restVoteN] = 1; restVoteN++
        }
        var best = -1; var bestScore = 0; var bestCnt = 0
        for (j in 0 until restVoteN) {
            val tj = restVoteKey[j] / 100000L; val bj = restVoteKey[j] % 100000L
            var sc = 0
            for (q in 0 until restVoteN) {
                val tq = restVoteKey[q] / 100000L; val bq = restVoteKey[q] % 100000L
                if (abs(tq - tj) <= 2L && abs(bq - bj) <= 2L) sc += restVoteCnt[q]
            }
            if (sc > bestScore || (sc == bestScore && restVoteCnt[j] > bestCnt)) { bestScore = sc; bestCnt = restVoteCnt[j]; best = j }
        }
        if (best >= 0 && bestScore >= 3) {
            restRefTip = (restVoteKey[best] / 100000L).toDouble()
            barBottom = (restVoteKey[best] % 100000L).toDouble()
        }
        return true
    }

    // ---------- إبقاء الخطوط بعد التسديدة (زر في القائمة العائمة، مطفأ افتراضياً) ----------

    /** الخطوط المرسومة لحظة الإفلات تبقى ثابتة حتى تقف الكرات أو يبدأ دور جديد. مطفأ = تختفي لحظة الإفلات */
    var keepAfterShot = false

    /** خطوط الضربة المثبتة الآن، أو null */
    private var frozen: Frame? = null
    private var frozenAt = 0L
    /** أقصى مدة للتثبيت: مدة الضربة في المحاكاة وهامش (احتياط فقط) */
    private var frozenMax = 0L
    /** ما رُسم أثناء السحب (الأحدث أخيراً) وبأي قوة: منها خطوط الضربة نفسها، لا قراءة عابرة لحظة الإفلات أو بعدها */
    private class PullFrame(val frame: Frame, val pull: Double)
    private val pullHist = ArrayDeque<PullFrame>()
    private var pullFrameAt = 0L
    // حركة الكرات أثناء التثبيت: مقارنة القماش كل 0.12 ثانية
    private var motRef = ByteArray(0)
    private var motRefAt = 0L
    private var motAt = 0L
    private var motFrom = 0L
    private var motLow = 0
    private var motJump = 0
    private var motSeen = false
    private var barGone = false
    private var barOn = 0
    private var barPullAt = 0L

    val isFrozen: Boolean get() = frozen != null

    /** إخفاء، وإن كان بسبب ضربة (سحب قبل لحظات) والزر مفعّل: تبقى خطوطها كما رُسمت آخر مرة أثناء السحب */
    private fun leaveShot(now: Long): Result {
        val last = pullHist.lastOrNull()
        if (!keepAfterShot || checkShots || !shown || last == null || now - pullFrameAt > 1200L) return hideNow(now)
        // لحظة الإفلات تنطلق عصا الشريط فتُقرأ القوة خطأ لإطار أو إطارين (0.87 ← 1.00): خطوط الضربة هي المرسومة بآخر قوة ثابتة
        val best = if (!steadyPull.isNaN() && pullFrameAt - steadyAt <= 250L) pullHist.minByOrNull { abs(it.pull - steadyPull) }?.takeIf { abs(it.pull - steadyPull) <= 0.006 } ?: last else last
        val fr = best.frame
        hideNow(now)
        pullHist.clear()
        // أثناء قياس قوة العصا (نصف ثانية، في الوضع التلقائي) تبقى الخطوط كما هي، فلا تغطي طريق البيضاء. ثم تُرسم كاملة:
        // خطوط اللعبة اختفت مع الضربة فلا داعي لفراغاتها
        val z = if (trk) fr else fullFrame(fr)
        frozen = z; lastFrame = z
        frozenAt = now; frozenMax = (fr.pred.time * 1500.0).toLong().coerceIn(2500L, 21000L) + 4000L
        motRef = ByteArray(0); motRefAt = 0L; motAt = now; motFrom = 0L; motSeen = false; motLow = 0; motJump = 0
        barGone = false; barOn = 0; barPullAt = 0L
        trackDebug?.invoke("freeze: %.1fs pull %.3f, steady %.3f (%d ms ago), last pull %.3f, pulling %d ms ago".format(fr.pred.time, best.pull, steadyPull, now - steadyAt, lastPull, now - pullFrameAt))
        return Result(Kind.SHOW, z)
    }

    private fun fullFrame(fr: Frame): Frame {
        val r = fr.geom.ballR * 1.05
        return Frame(fr.geom, fr.pred, fr.cue, fr.capW, fr.capH, fr.colors, DoubleArray(fr.skips.size) { r }, trust = fr.trust)
    }

    /** الضربة انتهت؟ عاد شريط القوة (بدأ دورك)، أو وقفت الكرات، أو لم تكن ضربة أصلاً */
    private fun frozenStep(f: RgbFrame, g: TableGeom, now: Long): Result {
        val since = now - frozenAt
        val n = TableVision.motionSize(f, g)
        // (بعد قياس قوة العصا إن وُجد: المراقبة تبدأ الآن لا لحظة الإفلات)
        if (motRef.size != n) { motRef = ByteArray(n); TableVision.motion(f, g, motRef); motRefAt = now; motFrom = now; motAt = now }
        else if (now - motRefAt >= 120L) {
            val c = TableVision.motion(f, g, motRef)
            motRefAt = now
            // تغيّر ثلث الشاشة دفعة واحدة (أعنف حركة على الطاولة أقل من 10%): خرج من اللعبة أو فتح نافذة، فلا تبقى الخطوط فوق شيء آخر
            if (c > n * 0.33) { trackDebug?.invoke("unfreeze: screen changed after $since ms"); return hideNow(now) }
            if (c >= 4) { motAt = now; motSeen = true }
            // بقيت كرة بطيئة أو لا شيء، ثم تحرّك شيء أكبر من ثلاث كرات: عصا الخصم أو رسالة من اللعبة، لا الكرات (سرعتها تنقص فقط)
            val area = Math.PI * g.ballR * g.ballR / 9.0
            if (c > area * 3.3 && motLow >= 2) motJump++ else { motJump = 0; if (c < area * 0.6) motLow++ else motLow = 0 }
            if (debugPull) trackDebug?.invoke("motion $c")
        }
        // شريط القوة ينزلق خارج الشاشة مع الضربة، ويعود لحظة تقف الكرات ويبدأ دورك. وإن لم يغب أصلاً فلم تكن ضربة
        var barBack = false
        if (barX >= 0) {
            if (barSeenAt == now && !pullingNow) { barOn++; if (barOn >= 2) barBack = barGone || since > 700L }
            else { barOn = 0; if (now - barSeenAt > 150L) barGone = true }
        }
        // اللاعب ما زال يسحب (خفّف السحب ثم زاده، وفُقد التصويب لحظة): لم تُلعب ضربة، فنعود إلى الخطوط الحية فوراً
        if (barX >= 0 && pullingNow && barSeenAt == now) { if (barPullAt == 0L) barPullAt = now } else barPullAt = 0L
        val why = if (barBack) "bar" else if (barPullAt > 0L && now - barPullAt >= 130L) "pulling again" else if (motJump >= 2 && motSeen && since > 1000L) "new turn" else frozenOver(now)
        if (why == null) return keep
        trackDebug?.invoke("unfreeze: $why after $since ms")
        return hideNow(now)
    }

    private fun frozenOver(now: Long): String? {
        val since = now - frozenAt
        return when {
            motSeen && now - motAt > 350L -> "still"
            !motSeen && motFrom > 0L && now - motFrom > 700L -> "no shot"
            since > frozenMax -> "timeout"
            else -> null
        }
    }

    /** يُستدعى دورياً أثناء التثبيت: شاشة ساكنة تماماً قد لا ترسل إطارات جديدة، فلا تبقى الخطوط معلّقة */
    fun tick(now: Long): Result {
        if (frozen == null) return keep
        if (!keepAfterShot) return hideNow(now)
        // إطارات تصل: القرار لها
        if (now - lastNow < 300L) return keep
        return if (now - lastNow > 600L || frozenOver(now) != null) hideNow(now) else keep
    }

    // ---------- اقتراح التصويب (زر ▶ / ⏸، متوقف افتراضياً) ----------

    /** يقترح كرة وجيباً واتجاهاً وقوة لكل وضع. اللاعب هو من يصوّب ويسحب. متوقف = لا يتغير أي شيء */
    var suggest = false
        set(v) { if (field != v) { field = v; clearShot(); clearRules(); clearIds(); forceSim = true } }

    /** يُستدعى على خيط الرؤية حين يتغير الوضع: يُحسب الاقتراح على خيط آخر ثم يعود بـ setShot بنفس الرقم */
    var advisor: ((ShotAdvisor.Table, Int) -> Unit)? = null

    private var rawXs = DoubleArray(0); private var rawYs = DoubleArray(0)
    private var simXs = DoubleArray(0); private var simYs = DoubleArray(0)
    private var hud: BallTypes.Hud? = null
    private var hudAt = 0L
    private var hudBadAt = 0L
    /** صف كرات لعبة 9 (أو 10) كرات، بدل خانات اللاعبين */
    private var row: BallTypes.Row? = null
    private var marks = BallTypes.Marks(-1, false)
    private var marksAt = 0L
    // قواعد هذه الطاولة كما ظهرت حتى الآن، للسوداء ([1]) ولغيرها ([0]): اختيار الجيب، والارتداد الإلزامي
    private val callSeen = BooleanArray(2)
    private val bankSeen = BooleanArray(2)

    // كرات من؟ لا اقتراح في الدور الجديد قبل أن تُقرأ مجموعة صاحبه في هذا الدور نفسه: قراءة الدور السابق قد تكون للخصم
    private var turnKnown = false
    private var turnAt = 0L
    private var turnNewAt = 0L
    private var hudPend: BallTypes.Group? = null
    /** الأرقام الباقية كما قُرئت كاملة في هذا الدور (null = خانة مغطاة، فكل الأرقام ممكنة) */
    private var hudIds: List<Int>? = null
    private var hudIdsPend: List<Int>? = null
    /** كرات قالت اللعبة نفسها إنها ليست لي في هذا الدور (دائرة حمراء «ممنوع» عند التصويب نحوها): مواضعها بوحدات الطاولة */
    private val refused = ArrayList<DoubleArray>()
    private var refuseX = Double.NaN; private var refuseY = Double.NaN; private var refuseN = 0
    /** آخر لحظة ظهرت فيها حلقات اختيار الجيب */
    private var chooseAt = 0L
    /** الجيب المختار لا يتغير في هذه الطاولة (لُمس غيره مرتين ولم يتغير): الاقتراح إليه وحده حتى نهاية الدور */
    private var pocketLocked = false

    /** من التسديد التلقائي، على خيط الرؤية */
    fun lockPocket() { if (marks.pocket >= 0) pocketLocked = true }

    private fun newTurn(now: Long) { pocketLocked = false; turnKnown = false; turnAt = now; turnNewAt = now; hudAt = 0L; hudPend = null; hudIds = null; refused.clear(); refuseN = 0; avoid.clear(); doubt.clear(); lastResort = false }

    private fun clearRules() {
        hud = null; row = null; hudAt = 0L; hudBadAt = 0L; marks = BallTypes.Marks(-1, false); marksAt = 0L
        callSeen.fill(false); bankSeen.fill(false); chooseAt = 0L; newTurn(0L)
    }

    /** أرقام الكرات الباقية على الطاولة، أو null إن لم تُعرف */
    private val leftIds: List<Int>? get() = row?.remaining ?: hudIds

    private fun rule(): ShotAdvisor.Rule {
        val k = if (row == null && hud?.group == BallTypes.Group.BLACK) 1 else 0
        return ShotAdvisor.Rule(row?.n ?: 0, callSeen[k], marks.pocket, bankSeen[k], pocketLocked && marks.pocket >= 0)
    }
    // أرقام الكرات: متوسط عدة قراءات لكل كرة (خط أو عصا فوق الكرة لحظة لا يغيّر رقمها)
    private var ids = IntArray(0)
    private var idBalls: List<SeenBall> = emptyList()
    private var idSum: List<DoubleArray> = emptyList()
    private var idN = IntArray(0)
    private var idAt = 0L
    private var idHud: List<Int>? = null
    private var shotId = 0
    private var shot: ShotAdvisor.Shot? = null
    private var shotTable: ShotAdvisor.Table? = null
    private var shotBusy = false
    private var shotNew = false
    /** أول لحظة اختلف فيها الوضع عن وضع الاقتراح (يُنتظر حتى يستقر) */
    private var shotDiffAt = 0L
    /** آخر خطوط حية كاملة من step، قبل علامات الاقتراح */
    private var liveFrame: Frame? = null

    val suggestState: Suggest get() = when {
        !suggest -> Suggest.OFF
        !shown && !aimless -> Suggest.WAIT
        shotBusy || shotTable == null -> Suggest.BUSY
        shot == null -> Suggest.NONE
        // لا ضربة مباشرة: أسلم لمس، أو ارتداد/كرة وسيطة (أقل ضماناً)
        shot!!.pocket < 0 || !shot!!.direct -> Suggest.HARD
        else -> Suggest.READY
    }

    private fun clearShot() { shotId++; shot = null; shotTable = null; shotBusy = false; shotNew = false; shotDiffAt = 0L; liveFrame = null; sureNow = false; lostN = 0 }

    // ---------- الخطوط اختفت لحظة، أو لم تظهر بعد (اختيار الجيب) ----------

    /** دور اللاعب والكرات ساكنة، لكن لا خط تصويب يُقرأ الآن: الاقتراح يبقى ظاهراً، ويُحسب إن لم يكن محسوباً */
    private var aimless = false
    /** آخر مسح بلا خطوط وجد الكرات في أماكنها (0 = تحركت) */
    private var stillAt = 0L
    /** كم مرة اختفت خطوط هذه الضربة والاقتراح مرسوم. بعد أول مرة لا نرسم مسار البيضاء المقترح (كان يمر فوق خط اللعبة القصير فلا يُقرأ) */
    private var lostN = 0
    /** التسديد التلقائي يحرّك العصا الآن: الصورة قرب البيضاء تبقى نظيفة كي تُقرأ الخطوط دائماً */
    var handsMoving = false

    /** اللعبة تنتظر اختيار جيب (الحلقات تنبض، فلحظة بلا حلقات لا تعني شيئاً) */
    val choosing: Boolean get() = suggest && chooseAt > 0L && lastNow - chooseAt < 900L

    private val still: Boolean get() = stillAt > 0L && lastNow - stillAt <= 800L
    private var rawOf: List<SeenBall>? = null
    private var chooseWas = false
    private var barWas = false

    /** كل مسح جديد يعيد الكرات بترتيب آخر وبفروق أجزاء من البكسل: إن كانت هي نفسها نبقي القائمة السابقة، فلا يُعاد البحث */
    private fun sameBalls() {
        val h = holdBalls
        if (h !== balls && h.size == balls.size && holdCue in h.indices && cueIdx in balls.indices) {
            val lim = (geom?.ballR ?: 0.0) * 0.3
            fun near(a: SeenBall, b: SeenBall) = hypot(a.x - b.x, a.y - b.y) <= lim
            if (near(h[holdCue], balls[cueIdx]) && h.indices.all { i -> i == holdCue || balls.indices.any { it != cueIdx && near(h[i], balls[it]) } }) { balls = h; cueIdx = holdCue; return }
        }
        holdBalls = balls; holdCue = cueIdx
    }
    private var holdBalls: List<SeenBall> = emptyList()
    private var holdCue = -1

    /** بلا خط تصويب: مواضع الكرات كما تظهر */
    private fun rawFromBalls(f: RgbFrame, g: TableGeom) {
        val sg = lineGeom(g, f.w, f.h); val k = g.ballR / REF_R; val n = balls.size
        val xs = DoubleArray(n) { sg.tX(balls[it].x - (if (it == cueIdx && cueOnLine) 0.0 else BALL_DX * k)) }
        val ys = DoubleArray(n) { sg.tY(balls[it].y - (if (it == cueIdx && cueOnLine) 0.0 else BALL_DY * k)) }
        rawXs = xs; rawYs = ys; simXs = xs.copyOf(); simYs = ys.copyOf(); rawOf = balls
    }

    // ---------- التسديد التلقائي: طاولة التدريب فقط ----------

    /** مفعّل: يُفحص نوع الطاولة (تدريب أم مباراة) في كل صورة. مطفأ (الافتراضي) = لا يتغير أي شيء */
    var practiceAuto = false
        set(v) { if (field != v) { field = v; practiceRun = 0; practiceOn = false; clockEnd = 0L; clockLast = Double.NaN; clockFrom = Double.NaN } }
    /** عدد الصور المتتالية التي ثبت فيها أنها طاولة تدريب */
    private var practiceRun = 0
    /** آخر صورة فُحصت، وآخر صورة ثبت فيها النوع */
    private var practiceSeenAt = 0L
    private var practiceProofAt = 0L
    /** ثبت أنها طاولة تدريب، وما زالت الطاولة نفسها ظاهرة */
    private var practiceOn = false
    /** نوع آخر إثبات */
    private var practiceBy = BallTypes.Practice.NONE
    /** ثبتت مباراة حقيقية على هذه الطاولة، وعدد الصور المتتالية التي أثبتتها */
    private var matchSeen = false
    private var matchRun = 0
    /** منذ متى: لا شيء من شريط المباراة / لا عملات ولا دردشة ولا أزرارها / ليست مباراة. صفر = طاولة جديدة */
    private var emptyFrom = 0L
    private var quietFrom = 0L
    private var openFrom = 0L
    /** ما يُرى الآن من شريط المباراة (BallTypes.signs)، أو LUCKY */
    @Volatile var tableSigns = 0
        private set
    private var tableGoneAt = 0L

    /**
     * الإثبات في ثلاث صور متتالية. ثم يبقى ما دامت الطاولة نفسها ظاهرة، حتى لو غطت العصا أو إشعار الأزرار بضع ثوانٍ (كان التسديد
     * يثبت عندها). ويسقط فوراً بأي علامة مباراة على الإنترنت، أو بغياب الطاولة لحظة.
     */
    private fun notePractice(f: RgbFrame, now: Long) {
        val g = geom; practiceSeenAt = now
        if (g == null || !suggest || (feltBase > 0 && TableVision.feltBrightness(f, g) < feltBase * 0.3)) {
            if (tableGoneAt == 0L) tableGoneAt = now
            practiceRun = 0
            if (g == null || now - tableGoneAt > 1000L) { practiceOn = false; matchSeen = false; matchRun = 0; emptyFrom = 0L; quietFrom = 0L; openFrom = 0L; tableSigns = 0 }
            return
        }
        tableGoneAt = 0L
        if (openFrom == 0L) { emptyFrom = now; quietFrom = now; openFrom = now }
        val sg = lineGeom(g, f.w, f.h)
        var kind = BallTypes.practice(f, sg)
        val signs = BallTypes.signs(f, sg); val match = BallTypes.isMatch(signs)
        val lucky = kind == BallTypes.Practice.NONE && !match && BallTypes.isLuckyShot(f, sg)
        tableSigns = if (lucky) LUCKY else signs
        // مباراة حقيقية ظهرت على هذه الطاولة: تبقى معروفة ولو غطى شيء شريطها أو تغيّر، حتى تنتهي الطاولة أو يختفي الشريط كله 10 ثوانٍ
        matchRun = if (match && kind == BallTypes.Practice.NONE) matchRun + 1 else 0
        if (matchRun >= 3) matchSeen = true
        if (signs != 0) emptyFrom = now
        if (signs and BallTypes.RIVAL.inv() != 0) quietFrom = now
        if (match || lucky) { emptyFrom = now; quietFrom = now; openFrom = now }
        if (matchSeen && now - emptyFrom > 10000L) matchSeen = false
        // غير ذلك طاولة تدريب. مهلة قصيرة لأن الشريط قد يظهر بعد الطاولة بلحظة، وأطول إن ظهر بعضه: قد يغطي إشعار باقيه
        if (kind == BallTypes.Practice.NONE && !match && !lucky && !matchSeen &&
            (now - emptyFrom >= 2000L || now - quietFrom >= 6000L || now - openFrom >= 8000L)) kind = BallTypes.Practice.OTHER
        if (kind != BallTypes.Practice.NONE) {
            practiceRun = min(practiceRun + 1, 1000); practiceProofAt = now; practiceBy = kind
            if (practiceRun >= 3) practiceOn = true
        } else {
            practiceRun = 0
            // الاسمان قد يغيبان لحظة (عصا فوقهما) ومعهما شريط مباراة كامل
            if (lucky || now - practiceProofAt > 12000L || (match && (practiceBy != BallTypes.Practice.NAMES || now - practiceProofAt > 1500L))) practiceOn = false
        }
    }

    // مؤقت الدور (الإطار المضيء حول صورة اللاعب): نهاية الدور المتوقعة، ومدة الدور الكاملة بالثواني كما قيست على هذه الطاولة
    private var clockEnd = 0L
    private var clockAt = 0L
    private var clockFull = 30.0
    private var clockFrom = Double.NaN
    private var clockFromAt = 0L
    private var clockLast = Double.NaN
    private var clockOdd = 0

    private fun noteClock(f: RgbFrame, now: Long) {
        val g = geom ?: return
        if (now - clockAt < 120L) return
        val v = BallTypes.timeLeft(f, lineGeom(g, f.w, f.h))
        if (v.isNaN()) { if (now - clockAt > 1500L) { clockEnd = 0L; clockFrom = Double.NaN }; return }
        val jump = !clockLast.isNaN() && abs(v - clockLast) > 0.06
        // قراءة شاذة واحدة (العصا فوق الإطار) لا تُعتمد
        if (jump && clockEnd > 0L && ++clockOdd < 3) return
        // المؤقت يقف أثناء حركة الكرات: القياس من التصويب وحده
        if (jump || clockFrom.isNaN() || !shown) { clockFrom = v; clockFromAt = now }
        else if (clockFrom - v >= 0.12) { val t = (now - clockFromAt) / 1000.0 / (clockFrom - v); if (t in 6.0..70.0) clockFull = t }
        clockOdd = 0; clockLast = v; clockAt = now; clockEnd = now + (v * clockFull * 1000).toLong()
    }

    /** الثواني الباقية من الدور، أو NaN إن لم يظهر مؤقت */
    private fun turnLeft(now: Long): Double = if (clockEnd == 0L || now - clockAt > 3000L) Double.NaN else max(0.0, (clockEnd - now) / 1000.0)

    /** أقصى وقت للبحث عن ضربة: أقصر حين يقل وقت الدور */
    fun searchMs(normal: Long): Long { val t = turnLeft(lastNow); return if (t.isNaN() || t > 12.0) normal else if (t > 7.0) min(normal, 800L) else min(normal, 400L) }

    /** التصويب والسحب الحاليان خطأ في التنبؤ؟ مع هامش صغير لخطأ القراءة. يُحسب مرة لكل قراءة */
    private var foulKey: List<Any?> = emptyList()
    private var foulNow = false

    private fun foulCheck(pull: Double): Boolean {
        val t = shotTable ?: return false
        val s = shot ?: return false
        if ((t.xs.size != simXs.size && ballGoneAt == 0L) || simXs.size != balls.size) return true
        val c = nowCue(t); val px = nowXs(t); val py = nowYs(t)
        val a = if (shown && !sAng.isNaN()) sAng else s.angle
        val key = listOf(shotId, a, pull, simSpinT, simSpinS)
        if (key == foulKey) return foulNow
        val v = PoolPhysics.shotSpeedFromPullPower(effectivePower, pull.coerceIn(0.0, 1.0)) * speedScale
        fun bad(d: Double, k: Double) = ShotAdvisor.foul(t, PoolPhysics.simulateAll(px, py, c, cos(a + d), sin(a + d), v * k, simSpinT, simSpinS))
        val m = rad(0.05)
        foulKey = key
        // الكسر لا يُحسب بدقة، فيكفي التصويب نفسه. و1.08: قوة العصا المضبوطة قد تقل عن الحقيقية درجة، فتكمل البيضاء طريقها إلى الجيب
        foulNow = bad(0.0, 1.0) || (!ShotAdvisor.isRack(t) && !lastResort && (bad(-m, 1.0) || bad(m, 1.0) || bad(0.0, 0.97) || bad(0.0, 1.03) || bad(0.0, 1.08)))
        return foulNow
    }

    /** ضربات رُفضت على هذا الوضع لأنها لا تُنفَّذ بأمان */
    private val avoid = ArrayList<ShotAdvisor.Shot>()
    /** رُفضت كل الضربات على هذا الوضع: نقبل ما لا تدخل فيه البيضاء في التنبؤ نفسه، بلا الهامش */
    private var lastResort = false

    /** من التسديد التلقائي، على خيط الرؤية: هذه الضربة تُدخل البيضاء، فالمطلوب غيرها */
    fun rejectShot() {
        avoid.add(shot ?: return); if (avoid.size > 12) avoid.removeAt(0)
        searchAgain()
    }

    /** ضربات صوّب إليها التسديد التلقائي ولم يثبت أنها تُدخل الكرة بالاتجاه والقوة الفعليين */
    private val doubt = ArrayList<ShotAdvisor.Shot>()

    /** من التسديد التلقائي: المطلوب ضربة أضمن، وهذه تبقى آخر الخيارات */
    fun doubtShot() {
        doubt.add(shot ?: return); if (doubt.size > 12) doubt.removeAt(0)
        searchAgain()
    }

    private fun searchAgain() { shotId++; shot = null; shotTable = null; shotBusy = true; shotNew = true; shotDiffAt = lastNow }

    /** التصويب الحالي يُدخل كرة بهامش أمان (كما يمتلئ الجيب بالأخضر) */
    private var sureNow = false

    /** ما يراه التسديد التلقائي الآن، أو null إن لم تُقرأ الطاولة. الشاشة الساكنة لا ترسل صوراً جديدة، فآخر صورة تبقى صحيحة */
    fun autoLook(now: Long, blocked: List<DoubleArray>): AutoShot.Look? {
        val g = geom ?: return null
        val c = balls.getOrNull(cueIdx) ?: return null
        val pulling = pullingNow || !weakNow.isNaN()
        // أول السحب يبقى المرسوم قيمة قديمة (100% أو السحبة السابقة) حتى تُقرأ العصا: كان التسديد التلقائي يصححها فيفسد السحب ويضيع الوقت
        val pullNow = if (!pulling) 0.0 else if (!weakNow.isNaN()) weakNow else if (pullReadAt >= pullBeganAt && abs(simPull - pullLast) < 0.01) pullLast else Double.NaN
        val rest = restRefTip
        val grip = if (barKind == 2) sliderHalf() else 0.0
        return AutoShot.Look(
            // الشاشة الساكنة لا ترسل صوراً، فآخر صورة ما زالت صحيحة (وكل حركة تجلب صوراً جديدة تُفحص قبل ترك العصا)
            now, practiceAuto && practiceOn && now - practiceSeenAt < 20000L,
            shown && !trk && frozen == null && !sAng.isNaN(), pulling, sAng, pullNow,
            if (shotBusy) null else shot, shotId, sureNow, g, c.x, c.y,
            // شريط التمرير: الإصبع يمسك منتصف المقبض، لا حافته
            if (barX >= 0) barX.toDouble() else Double.NaN, rest + grip, rest + grip + (barBottom - rest) * barTravel(), blocked,
            aimless && !trk && frozen == null, choosing, if (rule().call) marks.pocket else -2,
            pulling && !pullNow.isNaN() && foulCheck(simPull), lastNow, turnLeft(now)
        )
    }

    /** نتيجة البحث (على خيط الرؤية)، ويُعرض ما ترجعه فوراً: الشاشة الساكنة قد لا ترسل إطاراً جديداً. رقم قديم = تغيّرت الطاولة، فتُهمل */
    fun setShot(id: Int, s: ShotAdvisor.Shot?): Result {
        if (id != shotId || !suggest) return keep
        // كل الضربات رُفضت: نبدأ من جديد بدل التوقف
        if (s == null && avoid.isNotEmpty()) { avoid.clear(); lastResort = true; shotTable = null; shotDiffAt = lastNow; return keep }
        shot = s; shotBusy = false; shotNew = true
        return if (canSuggest()) decorate(keep) else keep
    }

    /** الوضع تغيّر وننتظر استقراره لحظة قبل بحث جديد */
    val suggestPending: Boolean get() = suggest && shotDiffAt != 0L

    /** يُستدعى بعد لحظة من suggestPending: يبدأ البحث حتى لو لم تصل إطارات جديدة (شاشة ساكنة) */
    fun suggestTick(now: Long): Result {
        if (!suggestPending || !canSuggest() || pullingNow || !weakNow.isNaN()) return keep
        consider(now)
        return decorate(keep)
    }

    private fun canSuggest() = frozen == null && !trk && geom != null && (shown || aimless) && cueIdx in balls.indices && liveFrame != null &&
        rawXs.size == balls.size && simXs.size == balls.size && ids.size == balls.size

    /** علامة الجيب الخضراء تغطي سواده، والمعايرة تتحقق منه: نعيده داكناً في الصورة الملتقطة قبل أي قراءة */
    private fun hidePocketMark(f: RgbFrame) {
        fun paint(fr: Frame?) {
            val h = fr?.hint ?: return
            if (h.pocket < 0) return
            val c = pocketMark(fr.geom, h.pocket); val r = c[2] + 3.0
            for (y in max(0, (c[1] - r).toInt())..min(f.h - 1, (c[1] + r).toInt())) for (x in max(0, (c[0] - r).toInt())..min(f.w - 1, (c[0] + r).toInt())) {
                if ((x - c[0]) * (x - c[0]) + (y - c[1]) * (y - c[1]) > r * r) continue
                var skip = false; var i = 0
                while (i + 2 < h.clear.size) { val dx = x - h.clear[i]; val dy = y - h.clear[i + 1]; if (dx * dx + dy * dy < h.clear[i + 2] * h.clear[i + 2]) skip = true; i += 3 }
                if (!skip) f.px[y * f.w + x] = 0x0C0A0A
            }
        }
        paint(lastFrame)
        for ((fr, until) in oldFrames) if (lastNow - until < 200L) paint(fr)
    }

    private fun clearIds() { ids = IntArray(0); idBalls = emptyList(); idSum = emptyList(); idN = IntArray(0); idAt = 0L; idHud = null }

    /** أرقام الكرات: 8 قراءات لكل كرة (كل 200 ملّي ثانية) ثم تثبت حتى تتغير الكرات */
    private fun updateIds(f: RgbFrame, g: TableGeom, now: Long) {
        val R = g.ballR
        var changed = ids.size != balls.size || ids.getOrNull(cueIdx) != 0 || idHud != leftIds
        // الرقم الذي عُرف للكرة نفسها قبل هذه القراءة: لا يتغير لفرق ضئيل (كرتان بلون واحد كانتا تتبادلان الرقم ذهاباً وإياباً)
        var was = ids
        if (idBalls !== balls) {
            // قريب جداً من مكانها السابق فقط: كرة أخرى وقفت بعد الضربة بجوار مكان قديم كانت ترث رقمها
            val map = IntArray(balls.size) { i -> idBalls.indexOfFirst { hypot(it.x - balls[i].x, it.y - balls[i].y) < R * 0.3 } }
            if (map.size != idBalls.size || map.indices.any { map[it] != it }) changed = true
            was = IntArray(balls.size) { ids.getOrElse(map[it]) { -1 } }
            val s = idSum; val n = idN
            idSum = balls.indices.map { if (map[it] >= 0) s[map[it]] else DoubleArray(16) }
            idN = IntArray(balls.size) { if (map[it] >= 0) n[map[it]] else 0 }
            idBalls = balls
        }
        if (changed || (now - idAt >= 200L && idN.indices.any { it != cueIdx && idN[it] < 8 })) {
            idAt = now
            val drawn = lastFrame
            for (i in balls.indices) {
                if (i == cueIdx || idN[i] >= 8) continue
                // تحت أحد خطوطنا الآن: ننتظر قراءة نظيفة (إلا إن لم تُقرأ أبداً)
                if (idN[i] > 0 && drawn != null && nearDrawn(drawn, balls[i], R * 1.15)) continue
                val c = BallTypes.costs(f, g, balls[i])
                for (k in c.indices) idSum[i][k] += c[k]
                idN[i]++
            }
            idHud = leftIds
            ids = BallTypes.match(balls.indices.map { i -> if (i == cueIdx || idN[i] == 0) null else DoubleArray(16) { k -> idSum[i][k] / idN[i] - (if (k > 0 && was.getOrNull(i) == k) 0.25 else 0.0) } }, cueIdx, leftIds)
        }
    }

    /** قراءة قواعد الدور: كرات من، والجيب المختار، والارتداد الإلزامي */
    private fun readRules(f: RgbFrame, sg: TableGeom, now: Long, begins: Boolean) {
        // المجموعة لم تُعرف بعد في هذا الدور: نقرأ كل صورة حتى تُعرف
        // وفي أول ثانيتين من الدور، أو إن خالفت آخر قراءة ما نعرفه: كل صورة أيضاً (تمييز صاحب الدور قد يتأخر لحظة عن ظهور العصا)
        val sure = turnKnown && now - turnNewAt > 2000L && (hudPend == null || hudPend == hud?.group)
        if (begins || now - hudAt >= (if (sure) 400L else 40L)) {
            hudAt = now
            val solo = BallTypes.isSolo(f, sg) || (BallTypes.signs(f, sg) == 0 && BallTypes.badSlots(f, sg) >= 12 && BallTypes.readRow(f, sg) == null)
            val h = if (solo) null else BallTypes.readHud(f, sg)
            val grp = h?.group
            val nine = if (solo || grp != null) null else BallTypes.readRow(f, sg)
            if (solo) {
                // طاولة التدريب وحدك: لا خصم ولا مجموعات، كل الكرات متاحة
                if (hud != null || row != null) clearRules()
                turnKnown = true; hudBadAt = 0L
            } else if (h != null && grp != null) {
                // تغيير المجموعة يحتاج قراءتين متتاليتين متفقتين
                if (hudPend == grp || (turnKnown && hud?.group == grp)) {
                    val o = hud
                    if (o == null || o.group != grp) hud = h
                    // رقم واحد قد يُقرأ خطأ لحظة: تغيير القائمة يحتاج قراءتين متطابقتين أيضاً
                    val m = h.remaining
                    if (m != null) { if (hudIds == null || !turnKnown || hudIdsPend == m) { if (hudIds != m) hudIds = m }; hudIdsPend = m } else if (!turnKnown) hudIds = null
                    if (grp == BallTypes.Group.OPEN) hudIds = null
                    row = null; hudBadAt = 0L; turnKnown = true
                    // بداية مباراة جديدة: قد تكون طاولة بقواعد أخرى
                    if (grp == BallTypes.Group.OPEN) { callSeen.fill(false); bankSeen.fill(false) }
                }
                hudPend = grp
            } else if (nine != null) {
                val o = row
                if (o == null || o.n != nine.n || o.remaining != nine.remaining) row = nine
                hud = null; hudBadAt = 0L; turnKnown = true
                if (nine.remaining.size == nine.n) { callSeen.fill(false); bankSeen.fill(false) }
            } else {
                hudPend = null
                if ((hud != null || row != null || !turnKnown) && BallTypes.badSlots(f, sg) >= 5) {
                    // لا خانات منذ ثانية ونصف: طاولة بلا خانات لاعبين
                    if (hudBadAt == 0L) hudBadAt = now else if (now - hudBadAt > 1500L) { clearRules(); turnKnown = true }
                }
            }
        }
        // حلقات اختيار الجيب، ثم الجيب الذي اختاره اللاعب، والوسائد المضاءة (الارتداد الإلزامي)
        if (begins || now - marksAt >= 120L) {
            marksAt = now
            val k = if (row == null && hud?.group == BallTypes.Group.BLACK) 1 else 0
            if (BallTypes.isChoosing(f, sg)) {
                // بداية دور: ما قُرئ قبله قد يكون للخصم
                if (now - chooseAt > 2000L) newTurn(now)
                chooseAt = now; for (i in k..1) callSeen[i] = true
            }
            if (shown) {
                marks = BallTypes.readMarks(f, sg)
                // ما يلزم لغير السوداء يلزم للسوداء أيضاً، لا العكس
                if (marks.pocket >= 0) { chooseAt = 0L; for (i in k..1) callSeen[i] = true }
                if (marks.bank) for (i in k..1) bankSeen[i] = true
            } else if (choosing) marks = BallTypes.Marks(-1, false)
        }
    }

    /** اللعبة ترسم دائرة حمراء «ممنوع» حين تكون أول كرة على خط التصويب ليست للاعب: أصدق مصدر، فلا تُقترح هذه الكرة مرة أخرى في هذا الدور */
    private fun noteRefused() {
        if (!shown || !sForbidden || sObj !in balls.indices || rawXs.size != balls.size) { refuseN = 0; return }
        val x = rawXs[sObj]; val y = rawYs[sObj]
        if (!refuseX.isNaN() && hypot(x - refuseX, y - refuseY) < 1.0) refuseN++ else refuseN = 1
        refuseX = x; refuseY = y
        if (refuseN >= 3 && refused.none { hypot(it[0] - x, it[1] - y) < 1.0 }) refused.add(doubleArrayOf(x, y))
    }

    /** المجموعة من الخانات، إلا إن قالت اللعبة نفسها غير ذلك (كرتان ممنوعتان من المجموعة نفسها) */
    private fun groupNow(no: BooleanArray?): BallTypes.Group? {
        val g = if (turnKnown) hud?.group else null
        if (no == null || row != null || ids.size != no.size) return g
        val so = no.indices.count { no[it] && ids[it] in 1..7 }; val st = no.indices.count { no[it] && ids[it] in 9..15 }
        return when {
            g == BallTypes.Group.SOLID && so >= 2 && st == 0 -> BallTypes.Group.STRIPE
            g == BallTypes.Group.STRIPE && st >= 2 && so == 0 -> BallTypes.Group.SOLID
            g == null && so > 0 && st > 0 -> BallTypes.Group.BLACK
            g == null && so > 0 -> BallTypes.Group.STRIPE
            g == null && st > 0 -> BallTypes.Group.SOLID
            else -> g
        }
    }

    private fun refusedNow(): BooleanArray? {
        if (refused.isEmpty()) return null
        val b = BooleanArray(rawXs.size) { i -> i != cueIdx && refused.any { hypot(it[0] - rawXs[i], it[1] - rawYs[i]) < 1.0 } }
        return if (b.any { it }) b else null
    }

    /** يضيف الاقتراح فوق نتيجة القراءة العادية */
    private fun advise(r: Result, f: RgbFrame, now: Long): Result {
        val geo = geom ?: run { aimless = false; return r }
        if (frozen != null || trk) { liveFrame = null; aimless = false; if (turnKnown) newTurn(now) else turnAt = now; return r }
        val pulling = pullingNow || !weakNow.isNaN()
        val sg = lineGeom(geo, f.w, f.h)
        // غاب شريط القوة (انتهى الدور، أو لُعبت ضربة): من يلعب بعدها يُقرأ من جديد
        val bar = barX >= 0 && now - barSeenAt <= 700L
        if (bar && !barWas && !choosing) newTurn(now)
        barWas = bar
        if (!pulling && (shown || still)) readRules(f, sg, now, shown && liveFrame == null && !aimless) else if (!turnKnown) turnAt = now
        // لا خط تصويب، لكن الدور ما زال للاعب والكرات في أماكنها
        val was = aimless
        aimless = !shown && still && cueIdx in balls.indices && (choosing || (bar && (pulling || now - pullingAt > 900L)))
        if (aimless) {
            if (!was && shot != null && !choosing) lostN++
            val redraw = !was || chooseWas != choosing || pulling
            chooseWas = choosing
            sameBalls()
            if (rawXs.size != balls.size || rawOf !== balls) rawFromBalls(f, geo)
            liveFrame = Frame(sg, PoolPhysics.Prediction(emptyList(), -1, Double.NaN, Double.NaN, 0.0), cueIdx, f.w, f.h, IntArray(balls.size) { balls[it].lineColor }, DoubleArray(balls.size) { geo.ballR * 1.1 })
            if (!pulling || ids.size != balls.size) { updateIds(f, geo, now); consider(now) }
            if (!canSuggest()) return r
            val out = decorate(if (redraw) hide else keep)
            return if (out.kind == Kind.KEEP && r.kind == Kind.HIDE) r else out
        }
        if (!shown || cueIdx !in balls.indices) {
            liveFrame = null
            // الاقتراح كان ظاهراً بلا خطوط، ثم تحركت الكرات أو انتهى الدور
            if (was && !shown && r.kind == Kind.KEEP) { retireFrame(); lastFrame = null; return hide }
            return r
        }
        if (r.kind == Kind.SHOW) { liveFrame = r.frame; rawOf = null; holdBalls = balls; holdCue = cueIdx }
        if (liveFrame == null || rawXs.size != balls.size || simXs.size != balls.size) return r
        if (!pulling) { noteRefused(); updateIds(f, geo, now); consider(now) }
        return if (canSuggest()) decorate(r) else r
    }

    /**
     * كل مسح كامل يعيد الكرات بترتيب آخر. الاقتراح يُنقل إلى الترتيب الجديد بدل أن يُعدّ وضعاً جديداً فتتبدل الضربة.
     */
    private fun realign() {
        val t = shotTable ?: return
        val n = rawXs.size
        if (t.xs.size != n || cueIdx !in 0 until n || ids.size != n) return
        if (t.cue == cueIdx && (0 until n).all { hypot(rawXs[it] - t.xs[it], rawYs[it] - t.ys[it]) < 1.6 }) return
        // من القديم إلى الجديد
        val to = IntArray(n) { -1 }; val used = BooleanArray(n)
        for (i in 0 until n) {
            val j = if (i == t.cue) cueIdx else (0 until n).filter { !used[it] && it != cueIdx }.minByOrNull { hypot(rawXs[it] - t.xs[i], rawYs[it] - t.ys[i]) } ?: return
            if (hypot(rawXs[j] - t.xs[i], rawYs[j] - t.ys[i]) >= 1.6) return
            to[i] = j; used[j] = true
        }
        val xs = DoubleArray(n); val ys = DoubleArray(n); val id = IntArray(n); val no = t.refused?.let { BooleanArray(n) }
        for (i in 0 until n) { xs[to[i]] = t.xs[i]; ys[to[i]] = t.ys[i]; id[to[i]] = t.ids[i]; if (no != null) no[to[i]] = t.refused[i] }
        fun move(s: ShotAdvisor.Shot) = ShotAdvisor.Shot(s.angle, s.v0, s.pull, if (s.ball in 0 until n) to[s.ball] else s.ball, s.pocket, if (s.first in 0 until n) to[s.first] else s.first, s.window, s.score, s.direct,
            PoolPhysics.Prediction(s.pred.paths.map { PoolPhysics.BallPath(if (it.index in 0 until n) to[it.index] else it.index, it.legs, it.endX, it.endY, it.pocket, it.moved) }, if (s.pred.firstHit in 0 until n) to[s.pred.firstHit] else s.pred.firstHit, s.pred.ghostX, s.pred.ghostY, s.pred.time), s.firm, s.odds)
        shotTable = ShotAdvisor.Table(xs, ys, cueIdx, id, t.group, t.maxV, t.spinTop, t.spinSide, t.keep?.let { move(it) }, t.rule, no, t.avoid, t.firmFirst, t.doubt)
        shot = shot?.let { move(it) }
    }

    /** أرقام الكرات كما هي، إلا كرة لم يُعرف رقمها لحظة (أو عُرف الآن أنها ليست لي) وليست كرة الاقتراح */
    private fun sameIds(t: ShotAdvisor.Table): Boolean {
        val s = shot
        fun notMine(id: Int) = t.rule.nine == 0 && when (t.group) { BallTypes.Group.SOLID -> id !in 1..7; BallTypes.Group.STRIPE -> id !in 9..15; else -> false }
        return t.ids.size == ids.size && ids.indices.all { t.ids[it] == ids[it] || (s != null && it != s.ball && it != s.first && (ids[it] == -1 || (t.ids[it] == -1 && notMine(ids[it])))) }
    }

    /** كرة واحدة لم تُقرأ (غطتها دائرة التصويب أو العصا) والباقي في مكانه: لا كرة تختفي بلا ضربة. ننتظر عودتها قبل أن نبدّل الضربة */
    private fun oneHidden(t: ShotAdvisor.Table): Boolean {
        val n = rawXs.size
        if (t.xs.size != n + 1 || cueIdx !in 0 until n) return false
        if (hypot(rawXs[cueIdx] - t.xs[t.cue], rawYs[cueIdx] - t.ys[t.cue]) >= 2.6) return false
        return (0 until n).all { j -> j == cueIdx || t.xs.indices.any { it != t.cue && hypot(rawXs[j] - t.xs[it], rawYs[j] - t.ys[it]) < 1.6 } }
    }
    private var ballGoneAt = 0L
    // مواضع الحساب: كما تُقرأ الآن، أو مواضع الاقتراح إن كانت كرة مغطاة لحظة
    private fun nowXs(t: ShotAdvisor.Table) = if (t.xs.size != simXs.size) t.xs else simXs.copyOf()
    private fun nowYs(t: ShotAdvisor.Table) = if (t.xs.size != simXs.size) t.ys else simYs.copyOf()
    private fun nowCue(t: ShotAdvisor.Table) = if (t.xs.size != simXs.size) t.cue else cueIdx

    /** هل تغيّر الوضع عن وضع الاقتراح؟ (كرة تحركت، البيضاء باليد، مجموعة أو عصا أو دوران آخر) إن استقر التغيّر يبدأ بحث جديد */
    private fun consider(now: Long) {
        realign()
        val t = shotTable
        if (t != null && shot != null && oneHidden(t)) {
            if (ballGoneAt == 0L) ballGoneAt = now
            if (now - ballGoneAt < 1500L) return
        } else ballGoneAt = 0L
        // لم تُعرف كرات صاحب هذا الدور بعد: لا نقترح كرة قد تكون للخصم. (بعد 4 ثوانٍ بلا أي قراءة: دائرة اللعبة الحمراء وحدها تكفي)
        if (!turnKnown) {
            if (turnAt == 0L) turnAt = now
            if (now - turnAt < 4000L) {
                if (shot != null) { shotId++; shot = null; shotTable = null; shotBusy = true; shotNew = true }
                return
            }
        }
        val no = refusedNow()
        val grp = groupNow(no)
        val rl = rule()
        val under = shown && (sTouch || sCush)
        // اللاعب اختار الجيب المقترح نفسه: ليس وضعاً جديداً
        val pocketOk = t != null && (t.rule.called == rl.called || rl.called < 0 || shot?.pocket == rl.called)
        val setup = t != null && t.xs.size == rawXs.size && t.cue == cueIdx && t.group == grp && abs(t.maxV - effectivePower) < 0.5 &&
            abs(t.spinTop - simSpinT) < 0.03 && abs(t.spinSide - simSpinS) < 0.03 && t.rule.nine == rl.nine && t.rule.bank == rl.bank && pocketOk &&
            (if (no == null) t.refused == null else t.refused != null && t.refused.contentEquals(no))
        fun moved(cueLim: Double, lim: Double) = rawXs.indices.any { hypot(rawXs[it] - t!!.xs[it], rawYs[it] - t.ys[it]) >= (if (it == cueIdx) cueLim else lim) }
        val same = setup && t!!.rule == rl && sameIds(t) && !moved(if (under) 2.6 else 0.5, 0.35)
        if (same) shotDiffAt = 0L
        else {
            if (debugPull && shotDiffAt == 0L) trackDebug?.invoke("shot differs: n ${t?.xs?.size}/${rawXs.size} cue ${t?.cue}/$cueIdx grp ${t?.group}/$grp v ${t?.maxV}/$effectivePower spin ${t?.spinTop}/$simSpinT ${t?.spinSide}/$simSpinS ids ${t?.ids?.toList()}/${ids.toList()} rem $leftIds rule ${t?.rule}/$rl move " +
                (if (t != null && t.xs.size == rawXs.size) rawXs.indices.joinToString(" ") { "%.2f".format(hypot(rawXs[it] - t.xs[it], rawYs[it] - t.ys[it])) } else "-"))
            if (shotDiffAt == 0L) shotDiffAt = now
            val old = shot
            // كرة زادت أو نقصت أو تحركت، أو البيضاء تُنقل باليد: الاقتراح القديم مرسوم لوضع آخر، فيختفي فوراً
            if ((avoid.isNotEmpty() || doubt.isNotEmpty() || lastResort) && t != null && !(t.xs.size == rawXs.size && !moved(2.6, 1.6))) { avoid.clear(); doubt.clear(); lastResort = false }
            if (old != null && !(setup && !moved(2.6, 1.6))) { shotId++; shot = null; shotBusy = true; shotNew = true }
            if (now - shotDiffAt >= 150L || t == null) {
                val q = ShotAdvisor.Table(rawXs.copyOf(), rawYs.copyOf(), cueIdx, ids.copyOf(), grp, effectivePower, simSpinT, simSpinS,
                    if (t != null && t.group == grp && t.xs.size == rawXs.size && t.cue == cueIdx && t.rule.nine == rl.nine && t.rule.bank == rl.bank) old ?: t.keep else null, rl, no, avoid.toList(), practiceAuto, doubt.toList(),
                    setup && old != null && shot === old && !shotBusy && !moved(1.6, 1.6) && sameIds(t!!) && (!rl.locked || old.pocket == rl.called))
                // تصحيح مواضع صغير (كرة قُرئت أدق بعد ابتعاد خط عنها): الاقتراح نفسه يبقى إن كان ما زال ناجحاً
                // (كرة تغيّر رقمها: قد تكون الأسهل كرة لم نكن نعرف أنها لي، فالبحث من جديد)
                val s2 = if (setup && old != null && shot === old && !shotBusy && !moved(0.8, 1.6) && sameIds(t!!) &&
                    (!rl.locked || old.pocket == rl.called)) ShotAdvisor.recheck(q, old) else null
                if (s2 != null) { shotTable = q; shot = s2; shotNew = true; shotDiffAt = 0L }
                else {
                    val live = liveFrame; val gone = shotNew || old != null; val lost = if (setup) lostN else 0
                    clearShot(); liveFrame = live; lostN = lost
                    shotTable = q; shotBusy = true; shotNew = gone
                    advisor?.invoke(q, shotId)
                }
            }
        }
    }

    /** علامات الاقتراح فوق آخر خطوط حية */
    private fun decorate(r: Result): Result {
        val live = liveFrame ?: return r
        val geo = geom ?: return r
        val pulling = pullingNow || !weakNow.isNaN()
        if (r.kind == Kind.KEEP && !shotNew) return r
        shotNew = false
        val s = shot
        val t = shotTable
        if (s != null && t != null && ballGoneAt > 0L && t.xs.size == balls.size + 1 && shown && !sAng.isNaN()) {
            val v = if (pulling) simV0 else s.v0
            sureNow = surePocket(t, s, PoolPhysics.simulateAll(t.xs, t.ys, t.cue, cos(sAng), sin(sAng), v, simSpinT, simSpinS), v) >= 0
        }
        if (s == null || t == null || t.xs.size != balls.size) {
            // الاقتراح أُلغي ولا جديد من القراءة: نعيد الخطوط الحية مكان خطوطه
            if (r.kind != Kind.KEEP || lastFrame?.hint == null) return r
            retireFrame(); lastFrame = live
            return Result(Kind.SHOW, live)
        }
        val by = pullMarkY(s.pull)
        val bx = if (barX >= 0 && !by.isNaN()) barX.toDouble() else Double.NaN
        fun hint(pocket: Int, hot: Boolean, ok: Boolean, from: Double, to: Double): Hint {
            val clear = ArrayList<Float>()
            if (pocket >= 0) {
                val c = pocketMark(live.geom, pocket)
                for (b in balls) if (hypot(b.x - c[0], b.y - c[1]) < c[2] + geo.ballR * 1.3) clear += listOf(b.x.toFloat(), b.y.toFloat(), (geo.ballR * 1.12).toFloat())
            }
            return Hint(pocket, hot, bx, by, ok, from, to, clear.toFloatArray(), pocket >= 0 && t.rule.call && t.rule.called != pocket)
        }
        // المسار المقترح للبيضاء يُخفى إن كان يشوش على قراءة خط اللعبة
        val quiet = handsMoving || lostN > 0
        val out = if (aimless) {
            // لا خط تصويب يُقرأ: الجيب والكرة، ومعهما مسار البيضاء وقت اختيار الجيب فقط (بعد الاختيار يظهر خط اللعبة مكانه)
            sureNow = false
            val paths = s.pred.paths.filter { it.index == s.ball || (choosing && it.index == cueIdx) }
            live.with(PoolPhysics.Prediction(paths, s.pred.firstHit, Double.NaN, Double.NaN, s.pred.time), DoubleArray(balls.size) { geo.ballR * (if (it == cueIdx) 2.3 else 1.1) }, DoubleArray(0), hint(s.pocket, false, pulling && abs(drawPull - s.pull) <= 0.025, Double.NaN, Double.NaN))
        } else if (pulling) {
            // أثناء السحب: الخطوط الحية بالقوة الفعلية، والجيب يمتلئ حين تُدخل هذه القوة الكرة فعلاً
            val pk = surePocket(t, s, live.pred, simV0)
            sureNow = pk >= 0
            live.with(live.pred, live.skips, live.trust, hint(if (pk >= 0) pk else s.pocket, pk >= 0, abs(simPull - s.pull) <= 0.025, Double.NaN, Double.NaN))
        } else {
            val d = angDiff(s.angle, sAng)
            // قريب من الاتجاه المقترح: نجرب التصويب الحالي نفسه بالقوة المقترحة
            val near = abs(d) < rad(max(1.5, s.window))
            val pr = if (near) PoolPhysics.simulateAll(simXs.copyOf(), simYs.copyOf(), cueIdx, cos(sAng), sin(sAng), s.v0, simSpinT, simSpinS) else null
            val pk = if (pr != null) surePocket(t, s, pr, s.v0) else -1
            sureNow = pk >= 0
            if (pr != null && (pk >= 0 || (s.pocket < 0 && abs(d) < rad(0.6)))) live.with(pr, live.skips, DoubleArray(0), hint(pk, pk >= 0, false, Double.NaN, Double.NaN))
            else {
                val keepPaths = s.pred.paths.filter { (it.index == cueIdx && !quiet) || it.index == s.first || it.index == s.ball }
                // خط البيضاء المقترح يبدأ بعيداً عنها قليلاً: خط اللعبة يُقرأ من عند حافتها، فلا يُقرأ خطنا مكانه أبداً.
                // والكرة قريبة جداً من البيضاء: دائرتنا وخطنا يقعان فوق دائرة اللعبة الصغيرة نفسها فلا تُقرأ، فلا نرسم الدائرة ونبدأ الخط بعدها
                val R = PoolPhysics.BALL_R
                val gd = hypot(s.pred.ghostX - t.xs[cueIdx], s.pred.ghostY - t.ys[cueIdx])
                val tight = gd < 4 * R || quiet
                val pred = PoolPhysics.Prediction(keepPaths, s.pred.firstHit, if (tight) Double.NaN else s.pred.ghostX, if (tight) Double.NaN else s.pred.ghostY, s.pred.time)
                live.with(pred, DoubleArray(balls.size) { geo.ballR * (if (it != cueIdx) 1.1 else if (tight) gd / R + 2.4 else 2.3) }, DoubleArray(0), hint(s.pocket, false, false, sAng, s.angle))
            }
        }
        if (r.kind == Kind.KEEP) retireFrame()
        lastFrame = out
        return Result(Kind.SHOW, out)
    }

    /**
     * الجيب الذي تدخله الكرة بهذا التصويب بهامش أمان، أو -1. «تدخل» في المحاكاة لا يكفي: قراءة الاتجاه والسحب من الشاشة لها خطأ صغير.
     * قيس على 22 ضربة حقيقية: المباشرة دخلت كلها، والتي بعد ارتداد أخطأت 4 منها، وكلها كانت لا تتحمل فرق 0.07 درجة أو 5% من السرعة
     */
    private fun surePocket(t: ShotAdvisor.Table, s: ShotAdvisor.Shot, p: PoolPhysics.Prediction, v: Double): Int {
        val pk = ShotAdvisor.potted(t, p, s.ball)
        if (pk < 0) return -1
        fun goes(d: Double, k: Double) =
            ShotAdvisor.potted(t, PoolPhysics.simulateAll(nowXs(t), nowYs(t), nowCue(t), cos(sAng + d), sin(sAng + d), v * k, simSpinT, simSpinS), s.ball) >= 0
        val bank = ShotAdvisor.banked(p, pk, nowXs(t), nowYs(t))
        val base = if (bank) 0.08 else 0.04
        // الاقتراح نفسه: وسط نطاقه الضيق مقبول
        val m = rad(if (s.window > 0 && pk == s.pocket) min(base, s.window * 0.3) else base)
        if (!goes(-m, 1.0) || !goes(m, 1.0)) return -1
        return if (bank && (!goes(0.0, 0.95) || !goes(0.0, 1.05))) -1 else pk
    }

    private fun Frame.with(p: PoolPhysics.Prediction, sk: DoubleArray, tr: DoubleArray, h: Hint) =
        Frame(geom, p, cue, capW, capH, colors, sk, keepSegs, keepHalf, keepCircles, tr, h)

    /**
     * موضع العلامة بجانب شريط القوة عند هذا السحب (بكسلات الالتقاط)، أو NaN إن لم يُعرف الشريط بعد: عند رأس العصا في الشريط الحديث
     * والكلاسيكي، وعند منتصف المقبض (السهم المرسوم عليه) في شريط التمرير
     */
    private fun pullMarkY(p: Double): Double {
        val rt = restRefTip
        if (barX < 0 || rt.isNaN() || barBottom.isNaN() || barBottom - rt < 5.0) return Double.NaN
        return rt + p * (barBottom - rt) * barTravel() + (if (barKind == 2) sliderHalf() else 0.0)
    }

    /** نصف ارتفاع مقبض شريط التمرير (بكسلات الالتقاط)؛ القراءة تعطي حافته العليا */
    private fun sliderHalf() = (geom?.ballR ?: 0.0) * 2.0

    private fun barTravel() = when (barKind) { 1 -> 0.927; 2 -> 0.989; else -> 0.902 }

    /**
     * now: الوقت بالمللي ثانية. frameTime: وقت التقاط الإطار بالثواني (طابع الصورة الدقيق)؛ إن لم يُعطَ يُستخدم now.
     */
    fun process(f: RgbFrame, now: Long, frameTime: Double = now / 1000.0): Result {
        if (suggest) hidePocketMark(f)
        runCatching { readCueMenu(f, now) }
        val was = shown
        val r = if (suggest) advise(step(f, now, frameTime), f, now) else step(f, now, frameTime)
        // الفحص وحده يقف إن أخطأ، والتنبؤ يكمل
        if (checkShots || learning) runCatching { checkStep(f, now, was) }.onFailure { checkPend = null; checkSnap = null }
        if (practiceAuto) { notePractice(f, now); noteClock(f, now) }
        val lf = lastFrame
        if (keepAfterShot && shown && lf != null && (pullingNow || !weakNow.isNaN())) {
            if (now - pullFrameAt > 1200L) pullHist.clear()
            if (pullHist.lastOrNull()?.frame !== lf) { pullHist.addLast(PullFrame(lf, simPull)); if (pullHist.size > 16) pullHist.removeFirst() }
            pullFrameAt = now
        } else if (pullHist.isNotEmpty() && barX >= 0 && barSeenAt == now && now - pullFrameAt > 500L) {
            // الشريط ما زال في مكانه بعد نصف ثانية من السحب: أُلغي السحب ولم تُلعب ضربة (الضربة تُخرج الشريط من الشاشة)
            pullHist.clear()
        }
        return r
    }

    private fun step(f: RgbFrame, now: Long, frameTime: Double): Result {
        lastNow = now
        if (frozen != null && !keepAfterShot) return hideNow(now)
        readSpinLevel(f)
        // 1) الطاولة (يُعاد التحقق منها كل 3 ثوانٍ)
        var g = geom
        // نافذة الدوران (وأي نافذة) تُعتّم الطاولة: القراءة أثناءها أو أثناء تلاشيها تحفظ لون القماش المعتم وتقرأ كرات ناقصة أو وهمية
        // (كرة النافذة نفسها كانت تُقرأ البيضاء). الطاولة لم تتغير، فنجمّد كل القراءات حتى تعود الإضاءة ثم نكمل فوراً
        val bright = if (g != null) TableVision.feltBrightness(f, g) else 0
        if (g != null && !trk) {
            val popup = popupAt > 0L && now - popupAt < 250L
            if (feltBase > 0 && bright < feltBase * 0.9) { if (dimSince == 0L) dimSince = now } else dimSince = 0L
            // تعتيم طويل بلا نافذة دوران: إضاءة جديدة للطاولة، نعايرها كأي طاولة
            if (popup || (dimSince > 0L && now - dimSince < 2500L)) {
                return if ((shown || frozen != null) && (popup || now - dimSince >= 300L)) hideNow(now) else keep
            }
            // عادت الإضاءة وكانت المعايرة على طاولة معتمة
            if (feltBase > 0 && bright > feltBase * 1.25) geomAt = 0L
        }
        // والخطوط مثبتة بعد التسديدة: الطاولة لا تتغير أثناء الضربة، والكرات المتحركة مع خطوط كثيرة (كسر) قد تُفشل المعايرة فتختفي الخطوط.
        // (الخروج من اللعبة يوقف الحركة فتُزال الخطوط فوراً)
        if (g == null || (frozen == null && now - geomAt > 3000L)) {
            // الأبعاد المحفوظة احتياطاً للطاولات التي لا تُقرأ حوافها، بعد تأكيدها على طاولة مقروءة عدة مرات
            val sg = if (savedW == f.w && savedH == f.h && savedHits >= 3) savedGeom else null
            var ng = TableVision.calibrate(f, null, sg)
            if (ng != null && !ng.fromSaved) {
                noteEdgeGeom(f.w, f.h, ng)
                // طاولة حوافها واضحة (التدريب الزرقاء...): تُستعمل قراءتها كما هي (كما في 260).
                // طاولة مزخرفة الإطار (لشبونة، سيدني) قُرئت حوافها بتجميع المواضع: نستعمل الأبعاد المؤكدة إن وُجدت (كل الطاولات بنفس
                // الأبعاد)، فلا تهتز الأبعاد ولا تغيّرها قراءة خاطئة لزخرفة. وتُعلَّم «محفوظة» فلا تُقاس عليها قوة العصا
                if (ng.fromClusters) {
                    val cg = if (savedW == f.w && savedH == f.h && savedHits >= 5) savedGeom else null
                    ng = if (cg != null) TableGeom(cg.cx, cg.cy, cg.scale, ng.feltHue, ng.feltSat, ng.feltVal, fromSaved = true)
                    else TableGeom(ng.cx, ng.cy, ng.scale, ng.feltHue, ng.feltSat, ng.feltVal, fromSaved = true)
                }
            }
            if (ng != null) {
                if (g == null || !g.similar(ng)) {
                    balls = emptyList(); cueIdx = -1
                    barX = -1; clearRestRef()
                    spinIcon = null; spinIconAlt = null; spinIconAt = 0L
                }
                g = ng; geom = ng; geomAt = now; geomMissSince = 0L
                feltBase = TableVision.feltBrightness(f, ng); dimSince = 0L
                // عمود صورة العصا في شريط القوة ثابت؛ نتحقق منه كل 3 ثوانٍ (خارج السحب) ولا نغيّره إلا إذا تكرر الاختلاف
                if (!pullingNow && barX >= 0) {
                    val nx = TableVision.findPowerBarX(f, ng)
                    if (nx >= 0 && abs(nx - barX) > 2) {
                        // لا ينتقل إلا إلى عمود فيه عصا الشريط كاملة في السكون (لا زخرفة إطار الطاولة)
                        val q = TableVision.readPower(f, ng, nx)
                        if (q != null && !q.pulling && (q.restBottomY - q.tipY) / ng.scale in 70.0..150.0) {
                            if (++barMoved >= 2) { barX = nx; barMoved = 0; clearRestRef() }
                        }
                    } else if (nx >= 0) barMoved = 0
                }
            } else if (g == null) {
                return hideNow(now)
            } else {
                // قد تحجب قائمة أو رسالة الطاولة لحظياً؛ نتخلى عنها بعد ثانيتين من الغياب
                if (geomMissSince == 0L) geomMissSince = now
                if (now - geomMissSince > 2000L) { geom = null; balls = emptyList(); cueIdx = -1; return hideNow(now) }
            }
        }
        val geo: TableGeom = g

        // بعد الضربة مباشرة: نتتبع البيضاء على خط الضربة فقط (لا رسم، حساب قليل)
        if (trk) {
            trackStep(f, geo, frameTime)
            val z = frozen
            if (z != null && !trk) { val full = fullFrame(z); retireFrame(); frozen = full; lastFrame = full; return Result(Kind.SHOW, full) }
            return keep
        }
        readSpin(f, geo, now)

        // 2) شريط القوة. قبل السحب (العصا في موضع سكونها، ولا سحب منذ نصف ثانية تقريباً) نرسم التنبؤ بأقصى سحب 100%:
        // يرى اللاعب أبعد ما تصل إليه الضربة، ثم يتغير المسار مع السحب الفعلي. أثناء السحب وبعد الإفلات مباشرة: السحب المقروء.
        // والسحبة الضعيفة للحديث تُرسم بقيمتها. وأول إطارات السحب قبل اعتماد قراءته، أو العصا تحركت قليلاً ولم يُقرأ السحب بعد،
        // أو الشريط غائب: يبقى المرسوم كما هو
        // (كانت تظهر لحظةً قوة الضربة السابقة)
        val pullRead = readPull(f, geo, now)
        if (frozen != null) return frozenStep(f, geo, now)
        var pull = when {
            pullingNow || now - pullingAt < 450L -> if (pullOk) pullRead else drawPull
            !weakNow.isNaN() -> weakNow
            tipAtRest -> 1.0
            else -> drawPull
        }
        // أعلى من 0.995 = أقصى سحب: الفرق أقل من بكسلين في الشريط (خطأ القراءة)، لكنه يُنقص السرعة حتى 7% لأن السرعة تزيد
        // بشدة في آخر الشريط
        if (pull >= 0.995) pull = 1.0
        // لحظة الإفلات ترتد عصا الشريط لأعلى قبل أن تختفي الخطوط بإطار أو إطارين، فكان التنبؤ يقصر فجأة في آخر لحظة.
        // نزول مفاجئ بعد ثبات السحب: يبقى المرسوم 0.1 ثانية (إن كان اللاعب يخفف القوة فعلاً يتبعه الرسم بعدها مباشرة)
        if (shown && pull < drawPull - 0.015 && now - pullingAt < 450L && now - drawPullAt >= 90L &&
            !steadyPull.isNaN() && now - steadyAt <= 250L && steadyPull >= drawPull - 0.01) {
            if (dropAt == 0L) dropAt = now
            if (now - dropAt < 100L) pull = drawPull
        } else dropAt = 0L
        if (abs(pull - drawPull) > 0.005) { drawPullAt = now; dropAt = 0L }
        drawPull = pull

        // ليس دورك: شريط القوة المعروف غائب (دور الخصم، نافذة التدوير، رسالة). التصويب الظاهر عندها تصويب الخصم ويصل
        // بقفزات الشبكة، فكانت الخطوط تتذبذب في اتجاهات عشوائية بعيدة عن لعبك. لا خطوط ولا قراءة تصويب حتى يعود الشريط؛
        // نقرأ الكرات فقط كل ثلث ثانية لتكون جاهزة لحظة عودة دورك (وحساب أقل = بطارية أقل)
        if (barX >= 0 && now - barSeenAt > 700L) {
            if (shown) {
                trackDebug?.invoke("hide: no power bar (not your turn)")
                return leaveShot(now)
            }
            if (now - hiddenAt >= 120L && (balls.isEmpty() || now - ballsAt > 330L)) {
                val sc = TableVision.analyze(f, geo)
                ballsAt = now
                if (sc != null) { tableStill(sc, geo, now); adoptBalls(sc, geo) }
            }
            return keep
        }

        // 3) التصويب. أثناء سحب القوة لا يتغير التصويب (الإصبع على الشريط): نعيد قراءته كل 3 إطارات فقط
        //    ونحدّث القوة في كل إطار، فتتحرك المسارات بسلاسة مع السحب دون حساب ثقيل
        val quick = pullingNow && shown && lastAim != null && quickFrames < 2
        var aim: SeenAim?
        if (quick) {
            quickFrames++
            aim = lastAim
        } else {
            quickFrames = 0
            val hint = if (shown) lastAim?.angle ?: Double.NaN else Double.NaN
            // الدائرة الشبحية فوق البيضاء (ملاصقة للوسادة والتصويب نحوها): لا خط تصويب، والاتجاه من العصا
            val c1 = balls.getOrNull(cueIdx)
            val ring = if (c1 != null) TableVision.ringNearCue(f, geo, c1, balls) else null
            // الدائرة تلامس كرة أخرى (البيضاء ملاصقة للكرة المستهدفة): الخطان الظاهران ليسا خط تصويب
            val tBall = if (ring != null && c1 != null && hypot(ring[0] - c1.x, ring[1] - c1.y) <= geo.ballR * 1.5) TableVision.ringTouches(geo, ring, c1, balls) else null
            // في الحالتين: الدائرة تغطي البيضاء، والاتجاه من العصا
            val onCush = ring != null && (tBall != null || TableVision.cushionOf(geo, ring) != null)
            val cush = if (c1 != null && ring != null && onCush) readStick(f, geo, c1, ring, tBall, now, pullingNow) else null
            // مركز البيضاء المحفوظ قد يكون من لحظة وضعها (آخر إطار من سحبها باليد): نصححه من الصورة الحالية بدقة أقل من بكسل.
            // بكسل واحد خطأ = درجة كاملة على خط تصويب قصير نحو الوسادة. لا نغيّره لأقل من 0.2 بكسل (لا ارتعاش)
            // (الدائرة فوق البيضاء تحرف مركزها: لا نصححه منها)
            // (البيضاء قُرئت أول مرة تحت الدائرة: مركزها المحفوظ هو مركز الدائرة، وقد يبعد أكثر من نصف نصف قطر؛ يُصحح فور ابتعاد الدائرة)
            if (onCush) cueUnderRing = true
            if (!onCush) balls.getOrNull(cueIdx)?.let { c ->
                val rc = TableVision.refineCueCenter(f, geo, c, if (cueUnderRing) 0.8 else 0.45)
                // مركز وُضع على خط اللعبة نفسه أدق من ملاءمة الدائرة (خطؤها حتى بكسل): لا تعيده إلا حركة حقيقية للكرة
                if (rc !== c && hypot(rc.x - c.x, rc.y - c.y) > (if (cueOnLine) 1.2 else 0.2)) {
                    val nb = balls.toMutableList(); nb[cueIdx] = rc; balls = nb
                    cueOnLine = false
                }
            }
            // على الوسادة لا خط للعبة: أي «خط» يُقرأ عندها خطنا نحن
            aim = if (onCush) cush else balls.getOrNull(cueIdx)?.let { TableVision.detectAim(f, geo, it, hint) }?.takeIf { ok(it) }
            // كرة مخططة ملاصقة للبيضاء تشبه دائرة صغيرة: أثناء تدوير العصا بسرعة (إطار بلا خط) كانت تُقرأ تصويباً نحوها فتقفز الخطوط
            // لحظة. الدائرة لا تقع فوق كرة أبداً، فنتجاهل القراءة بضعة إطارات (لا دائماً: قد تكون الكرة المحفوظة هي الخطأ)
            val a0 = aim
            if (a0 != null && shown && !a0.touch && !a0.cushion && a0.length < geo.ballR * 3 && a0.quality < 0.85 && !a0.ghostX.isNaN() &&
                balls.withIndex().any { it.index != cueIdx && hypot(it.value.x - a0.ghostX, it.value.y - a0.ghostY) < geo.ballR * 0.7 }) {
                if (++ghostOnBall <= 4) aim = null
            } else ghostOnBall = 0
            // البيضاء ملاصقة للكرة المستهدفة أو للوسادة: الدائرة الشبحية تغطي خط التصويب، نقرأها هي أو خط الكرة المستهدفة
            // (محاولة فاشلة لا تُعاد قبل ربع ثانية: الكرات تتحرك أو لا تصويب، فلا حساب بلا فائدة)
            // (الدائرة فوقها والعصا لا تُقرأ لأن معظمها خارج الطاولة: الاتجاه من البيضاء إلى الدائرة، ما لم تكن قراءة العصا متاحة قبل لحظة)
            val nearRing = tBall != null && cush == null && ring != null && c1 != null && !(shown && lastAim?.touch == true) &&
                hypot(ring[0] - c1.x, ring[1] - c1.y) >= geo.ballR * TableVision.NEAR_D
            if ((!onCush || nearRing) && (aim == null || aim.fromStick) && (nearOk || now - nearAt >= 250L)) {
                val c0 = balls.getOrNull(cueIdx)
                var na = if (c0 == null) null else if (ring != null && ring.size > 3) TableVision.redAim(geo, c0, ring) else TableVision.nearAim(f, geo, c0, balls)
                // الدائرة فوق البيضاء نفسها: اتجاه من مركزين بينهما بكسلات قليلة، فثلث بكسل خطأ = درجة وترتعش الخطوط. ما دامت في مكانها
                // فالاتجاه كما هو. (أبعد من ذلك لا: كل حركة صغيرة للعصا يجب أن تُرى)
                val la = lastAim
                if (na != null && shown && la != null && !la.fromStick && la.length < geo.ballR && na.length < geo.ballR && la.forbidden == na.forbidden &&
                    hypot(na.ghostX - la.ghostX, na.ghostY - la.ghostY) < 0.35) na = la
                // حلقة توقف رسمناها نحن قرب البيضاء ليست دائرة اللعبة الشبحية
                val fr = lastFrame
                if (na != null && shown && fr != null && atDrawnRing(fr, SeenBall(na.ghostX, na.ghostY, 0, 0.0, 0.0), geo.ballR * 0.8)) na = null
                nearAt = now; nearOk = na != null
                if (na != null) aim = na
            }
            if (aim != null && !onCush && !aim.fromStick) cueUnderRing = false
            // خط قصير نحو وسادة قريبة: الاتجاه من العصا أدق من خط طوله بكسلات قليلة
            if (aim != null && c1 != null && !aim.cushion && !aim.touch) aim = readShort(f, geo, balls.getOrNull(cueIdx) ?: c1, aim, pullingNow)
            // خط اللعبة يمر بمركز البيضاء الحقيقي: نضعها عليه (إسقاط عمودي). مع تغيّر اتجاه التصويب تتقاطع الخطوط في المركز الحقيقي
            aim?.let { a ->
                val c = balls.getOrNull(cueIdx)
                if (c != null && !a.cueFixX.isNaN()) {
                    val d = hypot(a.cueFixX - c.x, a.cueFixY - c.y)
                    if (d <= geo.ballR * 0.25) {
                        if (d > 0.12) {
                            val nb = balls.toMutableList()
                            nb[cueIdx] = SeenBall(a.cueFixX, a.cueFixY, c.color, c.white, c.score, c.lineColor)
                            balls = nb
                        }
                        cueOnLine = true
                    }
                }
            }
            // كرة سوداء محفوظة في موضع الدائرة الشبحية نفسه: هي الدائرة قُرئت كرة فوق قماش داكن قبل ظهور خط التصويب كاملاً
            // (الدائرة موضع البيضاء لحظة التلامس، فلا يمكن أن تكون هناك كرة). بقاؤها يجعل البيضاء تصطدم بكرة غير موجودة
            aim?.let { a ->
                if (!a.ghostX.isNaN()) {
                    val c = balls.getOrNull(cueIdx)
                    val gb = balls.firstOrNull { it !== c && it.lineColor == 0x101010 && hypot(it.x - a.ghostX, it.y - a.ghostY) < geo.ballR * 0.6 }
                    if (gb != null) {
                        balls = balls.filter { it !== gb }; misses.remove(gb)
                        cueIdx = if (c != null) balls.indexOf(c) else -1
                        sObj = -1; sAng = Double.NaN; forceSim = true
                    }
                }
            }
            if (debugPull) trackDebug?.invoke("det " + (aim?.let { "%.3f q%.2f len %.0f st=%s".format(Math.toDegrees(it.angle), it.quality, it.length, it.fromStick) } ?: "null") + " hint %.3f sAng %.3f".format(Math.toDegrees(hint), Math.toDegrees(sAng)))
            // أي قراءة (حتى الأضعف) تعني أن اللاعب ما زال يصوّب
            if (aim == null) aimMiss++ else aimMiss = 0
            if (aim != null && shown && !sAng.isNaN()) {
                val d = abs(angDiff(aim.angle, sAng))
                val worse = !aim.cushion && !aim.touch && ((aim.fromStick && !sStick) || (aim.ghostX.isNaN() && !sGx.isNaN()))
                if (worse && d > rad(60.0)) {
                    // اتجاه معكوس أو بعيد من قراءة أضعف (مثلاً خطنا البرتقالي قُرئ كعصا): نتجاهل بضعة إطارات فقط.
                    // إن استمر فالحالة تغيّرت فعلاً (ضربة، دور جديد): نعاملها كفقد للتصويب، فلا تتجمد الخطوط القديمة أبداً
                    if (++reversedFrames <= 8) return keep
                    aim = null
                } else if (worse && d < rad(1.0) && ++worseFrames < 12) {
                    // قراءة أضعف من الحالية وتكاد تطابقها (خطوطنا قطعت خط اللعبة في هذا الإطار): لا نغيّر شيئاً
                    lastAimAt = now
                    return keep
                }
            }
            // أثناء سحب القوة لا يمكن تغيير التصويب في اللعبة: قراءة تبتعد عنه أكثر من 0.3 درجة خاطئة
            // (دائرة شبحية ملاصقة للبيضاء تكاد تختفي، أو خطوطنا تعبر خط اللعبة). نبقي التصويب ونحدّث القوة فقط
            if (pullingNow && shown && aim != null && lastAim != null && !sAng.isNaN() && abs(angDiff(aim.angle, sAng)) > rad(0.3)) {
                aim = lastAim
            }
            if (aim != null && !(aim.fromStick && !sStick) && !(aim.ghostX.isNaN() && !sGx.isNaN())) { worseFrames = 0; reversedFrames = 0 }
            // شبكة أمان: تغيّرت الطاولة (تحركت معظم الكرات) والخطوط ما زالت ظاهرة = خطوط قديمة: نخفيها ونقرأ من جديد
            if (tableChanged) {
                tableChanged = false
                balls = emptyList(); cueIdx = -1; ballsAt = 0L
                trackDebug?.invoke("hide: table changed")
                return leaveShot(now)
            }
            if (aim == null) {
                if (shown) {
                    // انطلقت الضربة (أُفلت شريط القوة للتو): نخفي فوراً؛ وإلا إطار ضائع لا يخفي الخطوط قبل ثلث ثانية.
                    // إطاران متتاليان على الأقل: قراءة واحدة خاطئة للشريط مع إطار ضائع كانت تُخفي الخطوط لحظة (وميض)
                    val released = !pullingNow && now - pullingAt < 450L && aimMiss >= 2
                    // أثناء سحب القوة لا يتغير التصويب: لا نخفي الخطوط بسبب إطار لم يُقرأ فيه الخط، بل عند الإفلات فقط
                    if (pullingNow) return keep
                    // (نحو الوسادة: العصا دارت تحت خطنا فلم تُقرأ، نخفي أسرع ونقرأ من صورة نظيفة)
                    if (!released && now - lastAimAt < (if (onCush) 200L else 350L)) return keep
                    // الزر مفعّل والقوة يدوية: لا حاجة للقياس، فتُثبت الخطوط كاملة فوراً
                    if (released && (checkShots || !(keepAfterShot && !manualPower.isNaN()))) startTracking(geo, frameTime)
                    trackDebug?.invoke("hide: aim lost released=$released miss=$aimMiss")
                    // الشريط في مكانه ولا سحب: الكرات لم تتحرك، الخط وحده لم يُقرأ
                    stillAt = if (!released && barX >= 0 && now - barSeenAt < 200L && now - pullingAt > 900L) now else 0L
                    return leaveShot(now)
                }
                // بعد إخفاء خطوطنا ننتظر الإطار النظيف، ثم نكتشف الكرات من جديد (بين الضربات أو عند نقل البيضاء)
                if (now - hiddenAt < 120L) return keep
                if (balls.isEmpty() || now - ballsAt > 330L) {
                    val sc = TableVision.analyze(f, geo)
                    ballsAt = now
                    if (sc != null) {
                        // لا نظهر الخطوط والكرات ما زالت تتحرك: كرة متدحرجة بجانب البيضاء قد تُقرأ «تصويباً» وهمياً.
                        // نطلب قراءتين متتاليتين والكرات في نفس أماكنها
                        val still = tableStill(sc, geo, now)
                        adoptBalls(sc, geo)
                        aim = if (still) sc.aim?.takeIf { ok(it) } else null
                        // قراءة أولى أو طاولة تتحرك ومعها خط: نعيد القراءة بعد ~0.1 ثانية بدل ثلث ثانية
                        if (!still && sc.aim != null) ballsAt = now - 230L
                    }
                }
                if (aim == null) return keep
            }
        }
        val cue = balls.getOrNull(cueIdx) ?: return keep
        if (!quick && shown && now - recheckAt > 700L) {
            recheckAt = now
            recheckBalls(f, geo, aim!!, cue)
        }
        if (!quick) {
            lastAimAt = now
            // 4) أول تصادم كما ترسمه اللعبة، ثم تثبيت القراءة إذا كان التصويب ساكناً
            // نحو الوسادة الملاصقة: أول تصادم هو الوسادة نفسها، لا كرة على امتداد الاتجاه
            val c = if (aim!!.cushion) null else TableVision.measureContact(f, geo, aim, balls, cueIdx)
            stabilize(aim, c, cue)
            lastAim = aim
            lastContact = c
            if (measureFine(f, geo, cue, now)) forceSim = true
        }

        // 5) المحاكاة: فقط إذا تغيّر شيء بقدر يُرى (لا ارتعاش في الخطوط)
        val n = balls.size
        val strength = PoolPhysics.spinStrength(spinLevel)
        // نحو وسادة ملاصقة أو قريبة جداً: الدوران الجانبي يغيّر الاتجاه من أول لحظة، فيُستعمل بقراءته الدقيقة
        val bank = bankShot(geo)
        var spTop = spinT * strength; var spSide = spinR * strength
        if (bank) {
            val q = fineSpin()
            spTop = q[1] * strength; spSide = q[0] * strength
            // لا ارتعاش: فرق لا يُرى لا يعيد الرسم
            if (simBank && shown && abs(spTop - simSpinT) < 0.008 && abs(spSide - simSpinS) < 0.008) { spTop = simSpinT; spSide = simSpinS }
        }
        val v0 = PoolPhysics.shotSpeedFromPullPower(effectivePower, pull) * speedScale
        val changed = forceSim || !shown || sCush != simCush || bank != simBank || spTop != simSpinT || spSide != simSpinS || n != simN || cue.x != simCx || cue.y != simCy || sObj != simObj ||
            (sTouch && !(hypot(sGx - simGx, sGy - simGy) < 0.3)) ||
            abs(angDiff(sAng, simAng)) >= rad(0.008) ||
            (sNorm.isNaN() != simNorm.isNaN()) || (!sNorm.isNaN() && abs(angDiff(sNorm, simNorm)) >= rad(0.08)) ||
            // قرب أقصى سحب يغيّر فرق صغير في السحب السرعة كثيراً (0.998 بدل 1 = 5%): المقارنة بالسرعة أيضاً
            abs(pull - simPull) >= 0.004 || abs(v0 - simV0) >= effectivePower * 0.015 || abs(effectivePower - simPower) >= 0.5
        // كسرة تُحسب على دفعات: نكمل ولو لم يتغير شيء
        val casting = cast?.done == false && breakNow()
        // مواضع كرات البداية تُقرأ مرة بعد مرة. إن غيّرت قراءة جديدة وسيطها نبدأ الحساب من جديد
        val moved = cast != null && breakNow() && castRack?.let { eye.look(f, lineGeom(geo, f.w, f.h), it, now) } == true
        val fresh = changed || moved
        if (!fresh && !casting) return keep
        if (!fresh) {
            val c0 = cast!!; val was = c0.size
            c0.run(1, CAST_NS)
            // إعادة الرسم عند 16 و32 ونهاية العينات فقط
            if (!c0.done && was / 16 == c0.size / 16) return keep
        }
        forceSim = false
        simN = n; simCx = cue.x; simCy = cue.y; simObj = sObj; simAng = sAng; simNorm = sNorm; simPull = pull; simPower = effectivePower; simV0 = v0; simCush = sCush; simBank = bank; simGx = sGx; simGy = sGy
        simSpinT = spTop; simSpinS = spSide
        // خط اللعبة يصحح موضع أول كرة فقط؛ ما بعدها (كرة ثانية، كرة بعد وسادة) يعتمد على دقة المواضع نفسها
        val sg = lineGeom(geo, f.w, f.h)
        val k = geo.ballR / REF_R
        val xs = DoubleArray(n); val ys = DoubleArray(n)
        for (i in 0 until n) if (i != cueIdx) {
            val e = fineOf(balls[i], geo)
            xs[i] = sg.tX((e?.x ?: balls[i].x) - BALL_DX * k); ys[i] = sg.tY((e?.y ?: balls[i].y) - BALL_DY * k)
        }
        // البيضاء على خط التصويب نفسه، وهو من خطوط اللعبة: بلا إزاحة
        xs[cueIdx] = sg.tX(cue.x); ys[cueIdx] = sg.tY(cue.y)
        if (sCush) {
            // الضربة تبدأ من نقطة الارتداد عن الوسادة الملاصقة (مركز دائرة اللعبة): على حد الوسادة تماماً، وموضعها عليها من الدائرة
            val cn = TableVision.cushionOf(geo, doubleArrayOf(sEndX, sEndY, 1.0))
            xs[cueIdx] = if (cn != null && abs(cn[0]) > 0.5) PoolPhysics.clampX(cn[0] * 1e3) else sg.tX(sEndX)
            ys[cueIdx] = if (cn != null && abs(cn[1]) > 0.5) PoolPhysics.clampY(cn[1] * 1e3) else sg.tY(sEndY)
        }
        // البيضاء ملاصقة للكرة المستهدفة: الدائرة فوقها تحرف قراءة مركزها 3 بكسل (= 2–3 درجات في اتجاه التصادم)،
        // ومركز الدائرة هو موضع البيضاء لحظة التلامس بالضبط
        if (sTouch && !sGx.isNaN()) { xs[cueIdx] = sg.tX(sGx); ys[cueIdx] = sg.tY(sGy) }
        // للاقتراح: المواضع كما قُرئت، قبل ربطها بالتصويب الحالي
        if (suggest) { rawXs = xs.copyOf(); rawYs = ys.copyOf(); rawXs[cueIdx] = sg.tX(cue.x); rawYs[cueIdx] = sg.tY(cue.y) }
        val ux = cos(sAng); val uy = sin(sAng)
        if (sMeasured && !sNorm.isNaN() && sObj in 0 until n && !sGx.isNaN()) {
            // نضع الكرة المستهدفة حيث يقول خط اللعبة: على بعد قطر كرة من نقطة التلامس، في اتجاه خط اللعبة.
            // نقطة التلامس = إسقاط مركز الدائرة الشبحية على خط التصويب (فتلمسها البيضاء هناك بالضبط)
            val gx = sGx - cue.x; val gy = sGy - cue.y
            val along = gx * ux + gy * uy
            val px = if (sTouch) sGx else cue.x + along * ux; val py = if (sTouch) sGy else cue.y + along * uy
            val ox = px + 2 * geo.ballR * cos(sNorm)
            val oy = py + 2 * geo.ballR * sin(sNorm)
            // حماية: تصحيح صغير فقط (خطأ قراءة)، لا نقل الكرة إلى مكان آخر
            if (hypot(sg.tX(ox) - xs[sObj], sg.tY(oy) - ys[sObj]) <= PoolPhysics.BALL_R * 0.5) {
                xs[sObj] = sg.tX(ox); ys[sObj] = sg.tY(oy)
            }
        }
        if (suggest) { simXs = xs; simYs = ys }
        // ضربة البداية: شكل المثلث المعروف مكان القراءة، والجزء المضمون من المسارات فقط (BreakShot)
        val rack = if (sCush || sTouch || bank) null else BreakShot.find(xs, ys, true)?.takeIf { it.slot[cueIdx] < 0 && (it.full || (castBalls === balls && castRack?.hidden.contentEquals(it.hidden)) || BreakShot.confirm(f, sg, it)) }
        if (rack == null) { cast = null; castRack = null; castBalls = null; eye.clear() }
        else if (fresh || cast == null) {
            castRack = rack; castBalls = balls
            if (!moved) eye.look(f, sg, rack, now)
            cast = BreakShot.Cast(rack, cueIdx, BreakShot.cueX(xs[cueIdx]), BreakShot.cueY(ys[cueIdx]), eye,
                BreakShot.trueAngle(sAng), v0, spTop, spSide, pull < 0.995,
                if (sMeasured && !sNorm.isNaN()) sObj else -1, if (sNorm.isNaN()) Double.NaN else 2 * PoolPhysics.BALL_R * sin(BreakShot.trueAngle(sNorm) - BreakShot.trueAngle(sAng))
            ).also { it.run(CAST_FIRST, CAST_NS) }
        }
        if (checkShots || learning) checkSnap = ShotCheck.Shot(xs.copyOf(), ys.copyOf(), cueIdx, sAng, pull, false, spTop, spSide, spinLevel, effectivePower).also { s ->
            // ضربة البداية: نوعها من شكل الكرات (مثلث 15 أو 10، معيّن 9)، ومواضعها من أنظف القراءات
            castRack?.takeIf { cast != null }?.let { rk ->
                s.rack = if (rk.exact) 8 else rk.slot.count { it >= 0 } + rk.hidden.size
                s.extra = (0 until 15).mapNotNull { k -> eye.at(k)?.let { String.format(java.util.Locale.US, "%d:%.3f,%.3f", k, it[0], it[1]) } }.joinToString(" ")
            }
        }
        val pr = cast?.result(markUncertain) ?: PoolPhysics.simulateAll(xs, ys, cueIdx, ux, uy, v0, spTop, spSide)
        // الثقة: نفس الضربة بتصويب ±0.1 درجة؛ حيث تفترق المسارات أكثر من 3 وحدات (≈ ثلاثة أرباع قطر كرة) يبدأ الجزء غير المضمون.
        // أثناء سحب القوة تكفي إعادة حسابها كل 150 ملّي ثانية (ثلاث محاكاة بدل واحدة)
        if (!markUncertain) {
            trustArr = DoubleArray(0)
        } else if (cast != null) {
            // الكسرة تحسب المؤكد والمحتمل بنفسها
            trustArr = cast!!.sure.copyOf()
        } else if (trustArr.size != n || !pullingNow || now - trustAt >= 150L) {
            val d = rad(0.1)
            val va = PoolPhysics.simulateAll(xs.copyOf(), ys.copyOf(), cueIdx, cos(sAng + d), sin(sAng + d), v0, spTop, spSide)
            val vb = PoolPhysics.simulateAll(xs.copyOf(), ys.copyOf(), cueIdx, cos(sAng - d), sin(sAng - d), v0, spTop, spSide)
            trustArr = PoolPhysics.trustLengths(pr, listOf(va, vb), 3.0)
            trustAt = now
        }
        val colors = IntArray(n) { balls[it].lineColor }
        val R = geo.ballR
        val skips = DoubleArray(n) { R * 1.1 }
        // خطانا يبدآن بعد نهاية خطي اللعبة بهامش، ولا يغطيانهما أبداً؛ وإلا غطّى خطنا طرف خط اللعبة فقِسناه أقصر،
        // فيقصر الهامش ويغطي أكثر (حلقة تُفقد القياس). أقل طول متوقع لخطي اللعبة: 4.8 نصف قطر × جيب/جيب تمام زاوية القطع
        val cut = if (sNorm.isNaN()) 0.0 else abs(angDiff(sNorm, sAng))
        // مع دائرة «ممنوع» لا خطوط للعبة بعد الدائرة: خطانا يبدآن من الكرتين مباشرة. (كان يُفترض خط للمستهدفة بطول
        // 4.8 نصف قطر فيُخفى من خطها هذا القدر؛ الكرة القريبة من الجيب أو من كرة أخرى مسارها أقصر فيختفي خطها كله)
        val gameObj = if (sForbidden) 0.0 else R * 4.8 * cos(cut).coerceAtLeast(0.0)
        val gameCue = if (sForbidden) 0.0 else R * 4.8 * sin(cut).coerceAtLeast(0.0)
        val objLenShown = if (sForbidden) 0.0 else sObjLen
        val cueLenShown = if (sForbidden) 0.0 else sCueLen
        if (sStick) {
            // من العصا (لا دائرة ظاهرة): لا نرسم قرب البيضاء مباشرة، فقد تكون دائرة اللعبة القريبة هناك
            // ولو غطيناها لبقينا على العصا ولما قرأنا خطوط اللعبة أبداً
            // (مع الوسادة الملاصقة الدائرة فوق البيضاء نفسها: يكفي الابتعاد عنها)
            skips[cueIdx] = if (sCush) R * 2.2 else R * 3.5
        } else if (sGx.isNaN()) {
            // الدائرة الشبحية لم تُقرأ هذه المرة: لا نغطي خط التصويب الظاهر إطلاقاً (وإلا غطيناها فلا تُقرأ بعدها)
            skips[cueIdx] = max(R * 1.1, sAimLen + R * 1.6)
        } else {
            skips[cueIdx] = max(R * 1.1, sAimLen + max(if (cueLenShown > 0) cueLenShown + R * 0.6 else R * 0.6, gameCue))
        }
        if (sObj in 0 until n) skips[sObj] = max(R * 1.1, max(if (objLenShown > 0) objLenShown + R * 0.6 else 0.0, gameObj))
        // مناطق خطوط اللعبة التي لا نغطيها (بكسلات الالتقاط)
        val segs = ArrayList<Float>(12)
        val circles = ArrayList<Float>(3)
        if (sCush) circles += listOf(sEndX.toFloat(), sEndY.toFloat(), (R * 1.5).toFloat())
        // مسارنا بعد الارتداد عن وسادة قريبة يمر ملاصقاً للبيضاء، فكان يُقرأ خط تصويب يخرج منها: لا نرسم حولها مباشرة
        if (sCush || (!sGx.isNaN() && sNorm.isNaN() && sAimLen <= R * 4.5)) circles += listOf(cue.x.toFloat(), cue.y.toFloat(), (R * 1.9).toFloat())
        if (!sStick) {
            val a0 = R * 1.05
            val endX: Double; val endY: Double
            if (!sGx.isNaN()) { endX = sGx; endY = sGy } else { endX = cue.x + sAimLen * ux; endY = cue.y + sAimLen * uy }
            segs += listOf((cue.x + a0 * ux).toFloat(), (cue.y + a0 * uy).toFloat(), endX.toFloat(), endY.toFloat())
            if (!sGx.isNaN()) {
                circles += listOf(sGx.toFloat(), sGy.toFloat(), (R * 1.4).toFloat())
                if (!sForbidden && !sNorm.isNaN() && sObj in 0 until n) {
                    val o = balls[sObj]
                    val nx = cos(sNorm); val ny = sin(sNorm)
                    val lo = max(sObjLen, gameObj) + R * 0.4
                    segs += listOf(o.x.toFloat(), o.y.toFloat(), (o.x + lo * nx).toFloat(), (o.y + lo * ny).toFloat())
                    // اتجاه انحراف البيضاء = مركبة التصويب العمودية على خط التلامس
                    val dot = ux * nx + uy * ny
                    var tx = ux - dot * nx; var ty = uy - dot * ny
                    val tl = hypot(tx, ty)
                    if (tl > 1e-3) {
                        tx /= tl; ty /= tl
                        val lc = max(sCueLen, gameCue) + R * 0.4
                        segs += listOf(sGx.toFloat(), sGy.toFloat(), (sGx + lc * tx).toFloat(), (sGy + lc * ty).toFloat())
                    }
                }
            }
        }
        // خطانا يبدآن حيث يبتعدان فعلاً عن خطوط اللعبة، لا بعد طولها كاملاً: خط انحراف البيضاء مستقيم أما البيضاء فتنحني،
        // وقد ترتد عن الوسادة قبل نهاية خط اللعبة (العصا ذات Aim العالي ترسم خطوطاً طويلة): كان جزء خطنا بعد الارتداد
        // أو بعد الانحناء يُخفى فيبدو الخط مختفياً أو يبدأ بعيداً عن رأس السهم. لا نخفي أبداً أكثر من قبل
        if (!sStick && !sGx.isNaN() && segs.isNotEmpty()) {
            for (p in pr.paths) {
                if (!p.moved || (p.index != cueIdx && p.index != sObj)) continue
                val lim = skips[p.index]
                if (lim <= R * 1.1) continue
                skips[p.index] = min(lim, leaveGameLines(p, sg, segs, circles, R))
            }
        }
        // ضربة البداية: خطوطنا تمر تحت كرات المثلث، فلا تغطي أرقامها التي نقرأ منها مواضعها
        if (cast != null) castRack?.let { rk ->
            for (i in 0 until n) if (rk.slot[i] >= 0) { circles.add((balls[i].x).toFloat()); circles.add((balls[i].y).toFloat()); circles.add((R * 0.98).toFloat()) }
        }
        shown = true
        retireFrame()
        val frame = Frame(sg, pr, cueIdx, f.w, f.h, colors, skips, segs.toFloatArray(), (R * 0.5).toFloat(), circles.toFloatArray(), trustArr)
        lastFrame = frame
        return Result(Kind.SHOW, frame)
    }

    // ---------- فحص الدقة (نسخة التجربة) ----------

    /** مفعّل: بعد كل ضربة تُقرأ مواضع وقوف الكرات وتُسلَّم مع المدخلات إلى onChecked. لا يغيّر الخطوط ولا القوة */
    var checkShots = false
        set(v) { field = v; checkSnap = null; checkPend = null }
    var onChecked: ((ShotCheck.Shot) -> Unit)? = null
    /** «تلقائي»: نتابع كل ضربة لنعرف قوة العصا منها؛ وإن كانت مقفولة على قائمة العصيان فللتنبيه فقط. لا يغيّر الخطوط */
    private val learning: Boolean get() = manualPower.isNaN() && onLearn != null
    /** أبعاد الطاولة كما قُرئت، للتقرير: المقياس والمركز ونصف قطر الكرة */
    val checkTable: String get() = geom?.let { String.format(java.util.Locale.US, "%.4f %.2f %.2f R%.2f h%d", it.scale, it.cx, it.cy, it.ballR, savedHits) } ?: "-"
    /** مدخلات الخطوط المرسومة الآن */
    private var checkSnap: ShotCheck.Shot? = null
    /** ضربة أُطلقت وننتظر وقوف كراتها */
    private var checkPend: ShotCheck.Shot? = null
    private var checkFrom = 0L
    private var checkScanAt = 0L
    private var checkShownAt = 0L
    private var checkPrev: List<SeenBall>? = null

    private fun checkStep(f: RgbFrame, now: Long, wasShown: Boolean) {
        // أثناء حركة الكرات قد يُقرأ تصويب عابر ثم يختفي: لا يبدّل الضربة التي ننتظرها
        if (wasShown && !shown && now - pullingAt < 900L && (checkPend == null || now - checkFrom > 2500L)) checkSnap?.let { s ->
            // قوة الإفلات: آخر قراءة ثابتة (لحظة الإفلات تنطلق عصا الشريط فتُقرأ أعلى)
            val steady = !steadyPull.isNaN() && now - steadyAt <= 900L
            val q = s.with(if (steady) steadyPull else s.pull, steady)
            checkSnap = null
            if (q.pull >= 0.03) { checkPend = q; checkFrom = now; checkPrev = null; checkScanAt = now; checkShownAt = 0L }
        }
        val p = checkPend ?: return
        val g = geom ?: return
        if (now - checkFrom > 25000L) { checkPend = null; return }
        if (!shown) checkShownAt = 0L else if (checkShownAt == 0L) checkShownAt = now
        if (trk || now - checkFrom < 900L || now - checkScanAt < 350L || (shown && now - checkShownAt < 700L)) return
        // الخطوط مثبتة بعد التسديدة: تغطي الكرات، فننتظر التصويب التالي
        if (frozen != null) return
        // بدأ التصويب التالي: الكرات وقفت، ومواضعها معروفة. وإلا مسحان متتاليان متطابقان
        val bs: List<SeenBall>; val c: Int
        if (shown && cueIdx in balls.indices) { bs = balls; c = cueIdx }
        else {
            checkScanAt = now
            val sc = TableVision.analyze(f, g) ?: return
            val old = checkPrev; checkPrev = sc.balls
            if (old == null || old.size != sc.balls.size || sc.balls.any { b -> old.none { hypot(it.x - b.x, it.y - b.y) < g.ballR * 0.2 } }) return
            bs = sc.balls; c = sc.cue?.let { q -> bs.indexOfFirst { hypot(it.x - q.x, it.y - q.y) < g.ballR * 0.5 } } ?: -1
        }
        checkPend = null
        // في البداية قد تكون كرات من المثلث تحت خط اللعبة فلم تُعدّ، فيزيد العدد بعدها
        if (bs.isEmpty() || (p.rack == 0 && bs.size > p.xs.size)) return
        val sg = lineGeom(g, f.w, f.h); val k = g.ballR / REF_R
        p.endXs = DoubleArray(bs.size) { sg.tX(bs[it].x - (if (it == c) 0.0 else BALL_DX * k)) }
        p.endYs = DoubleArray(bs.size) { sg.tY(bs[it].y - (if (it == c) 0.0 else BALL_DY * k)) }
        p.endCue = c
        // لم تتحرك البيضاء: أُلغي السحب، لا ضربة
        if (c >= 0 && hypot(p.endXs[c] - p.xs[p.cue], p.endYs[c] - p.ys[p.cue]) < PoolPhysics.BALL_R * 0.3) return
        // كل الكرات في أماكنها والبيضاء لم تُقرأ، أو اختفى معظم الكرات: نافذة فوق الطاولة، لا ضربة
        fun still(i: Int) = p.xs.indices.any { it != p.cue && hypot(p.endXs[i] - p.xs[it], p.endYs[i] - p.ys[it]) < PoolPhysics.BALL_R * 0.25 }
        if (c < 0 && bs.indices.all { still(it) } && bs.size < p.xs.size && p.pull < 0.12) return
        if (bs.size < p.xs.size - 6) return
        // كرة ملونة لم تتحرك قُرئت «بيضاء» (البيضاء دخلت أو لم تظهر بعد)
        if (c >= 0 && still(c)) p.endCue = -1
        if (learning) onLearn?.invoke(p)
        if (checkShots) onChecked?.invoke(p)
    }

    // ---------- ضربة البداية ----------

    private var cast: BreakShot.Cast? = null
    private var castRack: BreakShot.Rack? = null
    /** قائمة الكرات التي أُثبت عليها المثلث: ما دامت هي نفسها لا يُعاد الإثبات */
    private var castBalls: List<SeenBall>? = null
    /** مواضع كرات البداية في هذه اللعبة من قراءات متتابعة */
    private val eye = BreakShot.Eye()

    private fun breakNow(): Boolean = balls.size == simN && cueIdx >= 0 && frozen == null

    /** أول نقطة على المسار (بكسلات، طول على المسار) تبتعد فيها عن كل خطوط اللعبة ودائرتها أكثر من 0.9 نصف قطر */
    private fun leaveGameLines(p: PoolPhysics.BallPath, g: TableGeom, segs: List<Float>, circles: List<Float>, R: Double): Double {
        fun far(x: Double, y: Double): Boolean {
            var i = 0
            while (i + 3 < segs.size) {
                val ax = segs[i].toDouble(); val ay = segs[i + 1].toDouble()
                val dx = segs[i + 2] - ax; val dy = segs[i + 3] - ay
                val l2 = dx * dx + dy * dy
                val t = if (l2 < 1e-9) 0.0 else (((x - ax) * dx + (y - ay) * dy) / l2).coerceIn(0.0, 1.0)
                if (hypot(ax + dx * t - x, ay + dy * t - y) <= R * 0.9) return false
                i += 4
            }
            i = 0
            while (i + 2 < circles.size) {
                if (hypot(x - circles[i], y - circles[i + 1]) <= circles[i + 2] + R * 0.3) return false
                i += 3
            }
            return true
        }
        var walked = 0.0
        for (leg in p.legs) {
            val m = leg.size / 2
            if (m < 2) continue
            var ax = g.pxX(leg[0]); var ay = g.pxY(leg[1])
            for (k in 1 until m) {
                val bx = g.pxX(leg[k * 2]); val by = g.pxY(leg[k * 2 + 1])
                val seg = hypot(bx - ax, by - ay)
                var s = 0.0
                while (s < seg) {
                    val at = walked + s
                    if (at >= R * 1.1) {
                        val t = s / seg
                        if (far(ax + (bx - ax) * t, ay + (by - ay) * t)) return at
                    }
                    s += 2.0
                }
                walked += seg
                ax = bx; ay = by
            }
        }
        return Double.MAX_VALUE
    }

    // ---------- إعادة التحقق من الكرات أثناء التصويب ----------

    private var recheckAt = 0L
    private var pendingAdd: List<SeenBall> = emptyList()
    private var pendingN = IntArray(0)
    private var pendingSame = 0
    private val misses = HashMap<SeenBall, Int>()

    /**
     * الكرات تُقرأ مرة عند بداية الدور؛ إن صادف ذلك إطاراً انتقالياً نقصت كرات أو بقيت كرات وهمية طوال الدور.
     * كل 0.7 ثانية نقرأ الطاولة من جديد:
     *  - كرة جديدة تُضاف إذا ظهرت في نفس المكان 3 قراءات متتالية (وليست كرة سوداء ثانية).
     *  - كرة محفوظة تُحذف إذا غابت 6 قراءات متتالية (≈4 ثوانٍ) والقراءة سليمة (معظم الكرات الأخرى موجودة)،
     *    أو قراءتين فقط إن كان مكانها قماشاً مكشوفاً.
     */
    private fun recheckBalls(f: RgbFrame, g: TableGeom, aim: SeenAim, cue: SeenBall) {
        val R = g.ballR
        val fresh = TableVision.detectBalls(f, g)
        val obj = balls.getOrNull(sObj)
        // الحذف
        // كرة تحت أحد خطوطنا المرسومة قد لا تُقرأ: لا نحسبها غائبة (وإلا حذفنا كرات حقيقية أثناء التصويب)
        val drawn = lastFrame
        val seen = balls.map { b -> fresh.any { hypot(it.x - b.x, it.y - b.y) < R * 0.6 } || (drawn != null && nearDrawn(drawn, b, R * 1.6)) }
        // مكانها قماش مكشوف بوضوح: غير موجودة يقيناً (حروف لافتة «You are Stripes!» قُرئت كرات ثم اختفت اللافتة وبقيت الكرات
        // الوهمية أكثر من 10 ثوانٍ). تُحذف بعد قراءتين بدل ست، ولا تمنع حذفُها اعتبار القراءة سليمة
        val bare = balls.indices.map { i -> balls[i] !== cue && balls[i] !== obj && fresh.none { hypot(it.x - balls[i].x, it.y - balls[i].y) < R * 0.6 } && TableVision.bareFelt(f, g, balls[i].x, balls[i].y) }
        val healthy = balls.size > 1 && seen.indices.count { seen[it] && !bare[it] } >= (balls.size - bare.count { it }) * 0.6
        // معظم الكرات المحفوظة غير موجودة في أماكنها: الطاولة تغيّرت (ضربة مضت والخطوط عالقة)
        if (balls.size >= 3 && fresh.size >= 3 && seen.count { it } < balls.size * 0.5) { tableChanged = true; return }
        // الكرة التي نعدّها البيضاء حافتها ملوّنة (مخططة)، والبيضاء الحقيقية ظاهرة في مكان آخر: كان الخطأ يبقى حتى نهاية الدور
        // فتثبت الخطوط والعصا. بعد قراءتين نقرأ الطاولة من جديد
        val realWhite = TableVision.rimColor(f, g, cue.x, cue.y) >= TableVision.COLOR_RIM && fresh.any { b ->
            b.white >= 0.45 && hypot(b.x - cue.x, b.y - cue.y) > R * 1.5 &&
                TableVision.rimColor(f, g, b.x, b.y) <= TableVision.CLEAN_RIM
        } || TableVision.coveredCue(f, g, fresh)?.let { hypot(it.first.x - cue.x, it.first.y - cue.y) > R * 1.5 } == true
        wrongCue = if (realWhite) wrongCue + 1 else 0
        if (wrongCue >= 2) { trackDebug?.invoke("wrong cue ball"); wrongCue = 0; tableChanged = true; return }
        if (realWhite) recheckAt -= 450L
        // كرة نُقلت باليد (تعديل طاولة التدريب، «إعادة محاولة الضربة»): غابت تماماً من مكانها وظهرت كرة بلونها في مكان آخر.
        // كانت تبقى في مكانها القديم ثوانٍ (6 قراءات للحذف و3 للإضافة)، وإلى الأبد إن كانت الكرة المستهدفة (خطوطنا تمر
        // فوق مكانها فتُعدّ «موجودة»). الآن تُستبدل بعد قراءتين متتاليتين متطابقتين
        if (moveSwap(f, g, fresh, cue, aim, drawn)) return
        var removed = false
        if (healthy) {
            val keepList = ArrayList<SeenBall>(balls.size)
            for ((i, b) in balls.withIndex()) {
                if ((seen[i] && !bare[i]) || b === cue || b === obj) { misses.remove(b); keepList.add(b); continue }
                val m = (misses[b] ?: 0) + (if (bare[i]) 3 else 1)
                if (m >= 6) {
                    misses.remove(b); removed = true
                    trackDebug?.invoke("ball dropped (%.0f,%.0f %06x) bare=%s".format(b.x, b.y, b.lineColor, bare[i]))
                } else { misses[b] = m; keepList.add(b) }
            }
            if (removed) {
                balls = keepList
                cueIdx = balls.indexOf(cue)
                sObj = -1; sAng = Double.NaN; forceSim = true
            }
        }
        // الإضافة
        val hasBlack = balls.any { it.lineColor == 0x101010 }
        val add = fresh.filter { b ->
            balls.none { hypot(it.x - b.x, it.y - b.y) < R * 1.5 } &&
                // حلقة توقف رسمناها نحن (نهاية مسار، أو حلقة جيب) تظهر في الصورة الملتقطة كدائرة: لا تُضاف كرة في مركزها
                (drawn == null || !atDrawnRing(drawn, b, R * 0.5)) &&
                hypot(b.x - cue.x, b.y - cue.y) > R * 1.5 &&
                (aim.ghostX.isNaN() || hypot(b.x - aim.ghostX, b.y - aim.ghostY) > R * 1.2) &&
                !(hasBlack && b.lineColor == 0x101010)
        }
        // كل كرة تُحسب وحدها: قراءة عابرة في مكان آخر لا تؤخر إضافة كرة ثابتة. إلا ما كان لونه قريباً من القماش حوله (قد يكون
        // شعار الطاولة): لا يُضاف إلا إذا كانت القراءات كلها متطابقة
        val sameSet = add.size == pendingAdd.size
        val seenBefore = add.map { b -> pendingAdd.indices.firstOrNull { hypot(pendingAdd[it].x - b.x, pendingAdd[it].y - b.y) <= 2.0 }?.let { pendingN[it] } ?: 0 }
        val allSame = sameSet && seenBefore.all { it > 0 }
        pendingSame = if (allSame) pendingSame + 1 else 1
        val ready = add.filterIndexed { i, b -> seenBefore[i] >= 2 && (pendingSame >= 3 || TableVision.feltShift(f, g, b) >= 45.0) }
        pendingAdd = add; pendingN = IntArray(add.size) { seenBefore[it] + 1 }
        if (ready.isNotEmpty()) {
            balls = (balls + ready).take(16)
            trackDebug?.invoke("balls added " + ready.joinToString(" ") { "(%.0f,%.0f %06x)".format(it.x, it.y, it.lineColor) })
            pendingAdd = emptyList(); pendingN = IntArray(0); pendingSame = 0
            sObj = -1; sAng = Double.NaN; forceSim = true
        }
    }

    private var lastFrame: Frame? = null
    private var movePend: List<SeenBall> = emptyList()
    /** قراءات متتالية بدت فيها كرة أخرى هي البيضاء */
    private var wrongCue = 0

    private fun colorNear(a: Int, b: Int): Boolean {
        val dr = ((a shr 16) and 255) - ((b shr 16) and 255)
        val dg = ((a shr 8) and 255) - ((b shr 8) and 255)
        val db = (a and 255) - (b and 255)
        return dr * dr + dg * dg + db * db <= 70 * 70
    }

    /** استبدال كرة نُقلت: كل كرة مفقودة (عدا البيضاء) تقابلها كرة جديدة بنفس اللون، مرتين متتاليتين في نفس المكان */
    private fun moveSwap(f: RgbFrame, g: TableGeom, fresh: List<SeenBall>, cue: SeenBall, aim: SeenAim, drawn: Frame?): Boolean {
        val R = g.ballR
        // مفقودة فعلاً: لا تُقرأ في مكانها، ومكانها قماش في معظمه (لا كرة تحت خطوطنا المرسومة)
        val missing = balls.indices.filter { i ->
            val b = balls[i]
            b !== cue && fresh.none { hypot(it.x - b.x, it.y - b.y) < R * 0.6 } &&
                TableVision.feltRatio(f, g, b.x, b.y, R * 0.7) >= 0.45
        }
        // جديدة: لا تقابل أي كرة محفوظة، وليست ملاصقة لكرة محفوظة ما زالت في مكانها (قراءة مزدوجة)
        val present = balls.filter { b -> fresh.any { hypot(it.x - b.x, it.y - b.y) < R * 0.6 } }
        val news = fresh.filter { b ->
            balls.none { hypot(it.x - b.x, it.y - b.y) < R * 0.6 } &&
                present.none { hypot(it.x - b.x, it.y - b.y) < R * 1.5 } &&
                (drawn == null || !atDrawnRing(drawn, b, R * 0.5)) &&
                hypot(b.x - cue.x, b.y - cue.y) > R * 1.5 &&
                (aim.ghostX.isNaN() || hypot(b.x - aim.ghostX, b.y - aim.ghostY) > R * 1.2)
        }
        if (missing.isEmpty() || news.isEmpty()) { movePend = emptyList(); return false }
        // أزواج بنفس اللون (الأقرب لوناً أولاً)
        val pairs = ArrayList<Pair<Int, SeenBall>>()
        val used = HashSet<SeenBall>()
        for (i in missing) {
            val m = news.filter { it !in used && colorNear(it.lineColor, balls[i].lineColor) }
                .minByOrNull { hypot(it.x - balls[i].x, it.y - balls[i].y) } ?: continue
            used.add(m); pairs.add(i to m)
        }
        if (pairs.isEmpty()) { movePend = emptyList(); return false }
        val cand = pairs.map { it.second }
        val same = cand.size == movePend.size && cand.all { b -> movePend.any { hypot(it.x - b.x, it.y - b.y) <= 2.0 } }
        if (!same) {
            movePend = cand
            recheckAt -= 450L   // تأكيد سريع بعد ربع ثانية
            return false
        }
        val nb = balls.toMutableList()
        for ((i, b) in pairs) { misses.remove(nb[i]); nb[i] = b }
        balls = nb
        cueIdx = balls.indexOf(cue)
        movePend = emptyList(); pendingAdd = emptyList(); pendingN = IntArray(0); pendingSame = 0
        sObj = -1; sAng = Double.NaN; forceSim = true
        trackDebug?.invoke("moved balls: ${pairs.size}")
        return true
    }

    /** هل الكرة المقروءة في مركز إحدى حلقات التوقف التي رسمناها (أي قراءة لرسمنا نحن لا لكرة) */
    private fun atDrawnRing(fr: Frame, b: SeenBall, lim: Double): Boolean {
        val g = fr.geom
        for (p in fr.pred.paths) {
            if (!p.moved) continue
            if (hypot(g.pxX(p.endX) - b.x, g.pxY(p.endY) - b.y) < lim) return true
        }
        // دائرة التلامس ورأس السهم في الاقتراح
        val h = fr.hint
        if (h != null && !h.to.isNaN()) {
            if (hypot(g.pxX(fr.pred.ghostX) - b.x, g.pxY(fr.pred.ghostY) - b.y) < lim) return true
            val c = balls.getOrNull(fr.cue)
            if (c != null && hypot(c.x + g.ballR * ARC_R * cos(h.to) - b.x, c.y + g.ballR * ARC_R * sin(h.to) - b.y) < max(lim, g.ballR)) return true
        }
        return false
    }

    /** هل يمر أحد مساراتنا المرسومة (أو حلقة توقف) قرب الكرة */
    private fun nearDrawn(fr: Frame, b: SeenBall, lim: Double): Boolean {
        val g = fr.geom
        val h = fr.hint
        if (h != null && !h.to.isNaN()) {
            if (hypot(g.pxX(fr.pred.ghostX) - b.x, g.pxY(fr.pred.ghostY) - b.y) < lim + g.ballR) return true
            val c = balls.getOrNull(fr.cue)
            if (c != null) {
                // القوس: على بُعده عن البيضاء، وبين الاتجاهين
                val a = atan2(b.y - c.y, b.x - c.x); val d = angDiff(h.to, h.from); val k = angDiff(a, h.from)
                if (abs(hypot(b.x - c.x, b.y - c.y) - g.ballR * ARC_R) < lim + g.ballR * 0.6 && (k * d >= -0.3 && abs(k) <= abs(d) + 0.35)) return true
            }
        }
        for (p in fr.pred.paths) {
            if (!p.moved) continue
            if (hypot(g.pxX(p.endX) - b.x, g.pxY(p.endY) - b.y) < lim + g.ballR) return true
            for (leg in p.legs) {
                val n = leg.size / 2
                for (k in 0 until n - 1) {
                    val ax = g.pxX(leg[k * 2]); val ay = g.pxY(leg[k * 2 + 1])
                    val bx = g.pxX(leg[k * 2 + 2]); val by = g.pxY(leg[k * 2 + 3])
                    val dx = bx - ax; val dy = by - ay
                    val l2 = dx * dx + dy * dy
                    val t = if (l2 > 0) (((b.x - ax) * dx + (b.y - ay) * dy) / l2).coerceIn(0.0, 1.0) else 0.0
                    if (hypot(ax + t * dx - b.x, ay + t * dy - b.y) < lim) return true
                }
            }
        }
        return false
    }

    // ---------- التصويب نحو الوسادة الملاصقة ----------

    /** بكسلات لا تُقرأ منها العصا: خطوطنا المرسومة الآن والكرات الأخرى (تُملأ عند الحاجة فقط، وتُمسح بما كُتب فيها) */
    private var mask = ByteArray(0)
    private var maskIdx = IntArray(0)
    private var maskN = 0

    private fun buildMask(f: RgbFrame, g: TableGeom, cue: SeenBall, withBalls: Boolean = true): (Double, Double) -> Boolean {
        if (mask.size != f.w * f.h) { mask = ByteArray(f.w * f.h); maskN = 0 }
        for (i in 0 until maskN) mask[maskIdx[i]] = 0
        maskN = 0
        fun disc(cx: Double, cy: Double, r: Double) {
            val r2 = r * r
            for (y in (cy - r).toInt()..(cy + r).toInt() + 1) {
                if (y !in 0 until f.h) continue
                for (x in (cx - r).toInt()..(cx + r).toInt() + 1) {
                    if (x !in 0 until f.w || (x - cx) * (x - cx) + (y - cy) * (y - cy) > r2) continue
                    val k = y * f.w + x
                    if (mask[k].toInt() != 0) continue
                    mask[k] = 1
                    if (maskN == maskIdx.size) maskIdx = maskIdx.copyOf(max(4096, maskN * 2))
                    maskIdx[maskN++] = k
                }
            }
        }
        val R = g.ballR
        if (withBalls) for (b in balls) if (b !== cue) disc(b.x, b.y, R * 1.15)
        // الصورة الملتقطة متأخرة: قد تظهر فيها خطوط رُسمت قبل لحظات واستُبدلت
        if (shown) lastFrame?.let { maskFrame(it, R, ::disc) }
        for ((fr, until) in oldFrames) if (lastNow - until < 150L) maskFrame(fr, R, ::disc)
        val w = f.w; val h = f.h
        return { x, y ->
            val ix = Math.round(x).toInt(); val iy = Math.round(y).toInt()
            ix in 0 until w && iy in 0 until h && mask[iy * w + ix].toInt() != 0
        }
    }

    /** الأطر المرسومة قبل الحالي ومتى استُبدلت أو أُخفيت */
    private val oldFrames = ArrayDeque<Pair<Frame, Long>>()

    private fun retireFrame() {
        val fr = lastFrame ?: return
        if (oldFrames.lastOrNull()?.first === fr) return
        oldFrames.addLast(fr to lastNow)
        while (oldFrames.size > 6) oldFrames.removeFirst()
    }

    private fun maskFrame(fr: Frame, R: Double, disc: (Double, Double, Double) -> Unit) {
        val hw = R * 0.32
        fun seg(ax: Double, ay: Double, bx: Double, by: Double) {
            val n = max(1, (hypot(bx - ax, by - ay) / (hw * 0.6)).toInt())
            for (i in 0..n) disc(ax + (bx - ax) * i / n, ay + (by - ay) * i / n, hw)
        }
        for (p in fr.pred.paths) {
            if (!p.moved) continue
            for (leg in p.legs) for (k in 0 until leg.size / 2 - 1)
                seg(fr.geom.pxX(leg[k * 2]), fr.geom.pxY(leg[k * 2 + 1]), fr.geom.pxX(leg[k * 2 + 2]), fr.geom.pxY(leg[k * 2 + 3]))
            // حلقة التوقف
            val ex = fr.geom.pxX(p.endX); val ey = fr.geom.pxY(p.endY)
            for (i in 0 until 40) { val a = i * Math.PI / 20; disc(ex + R * cos(a), ey + R * sin(a), hw) }
        }
        // دائرة التلامس وسهم التدوير في الاقتراح
        val h = fr.hint
        if (h != null && !h.to.isNaN()) {
            val gx = fr.geom.pxX(fr.pred.ghostX); val gy = fr.geom.pxY(fr.pred.ghostY)
            if (!gx.isNaN()) for (i in 0 until 40) { val a = i * Math.PI / 20; disc(gx + R * cos(a), gy + R * sin(a), hw) }
            val b = balls.getOrNull(fr.cue)
            if (b != null) {
                val d = angDiff(h.to, h.from); val rr = R * ARC_R; val n = max(2, (abs(d) * rr / (hw * 0.8)).toInt())
                if (abs(d) > ARC_MIN) for (i in 0..n) disc(b.x + rr * cos(h.from + d * i / n), b.y + rr * sin(h.from + d * i / n), if (i > n - 5) hw * 3.6 else hw)
            }
        }
    }

    /**
     * الدائرة فوق البيضاء (نحو وسادة ملاصقة، أو كرة ملاصقة touch): اتجاه التصويب من محور العصا. أثناء السحب لا يتغير التصويب في اللعبة، فيبقى آخر اتجاه.
     * خطوطنا قد تنطبق على العصا (ضربة عمودية على الوسادة ترتد نحوها) فلا تُقاس: ما دامت حافتاها كما هما فالاتجاه كما هو
     */
    private fun readStick(f: RgbFrame, g: TableGeom, cue: SeenBall, ring: DoubleArray, touch: SeenBall?, now: Long, pulling: Boolean): SeenAim? {
        // الخطوط أُخفيت للتو: ما زالت في الصورة الملتقطة
        if (!shown && now - hiddenAt < 120L) return null
        val la = lastAim?.takeIf { shown && (it.cushion || it.stickEdges != null) }
        val same = la != null && (if (touch != null) la.touch else la.cushion)
        if (same && pulling) return la
        // البحث في كل الاتجاهات أثقل: لا يُعاد أكثر من مرة كل 0.1 ثانية
        val full = now - cushFullAt >= 100L
        if (la == null && !full) return null
        val skip = buildMask(f, g, cue)
        val a = if (touch != null) TableVision.touchAim(f, g, cue, ring, touch, la, full, skip) else TableVision.cushionAim(f, g, cue, ring, la, full, skip)
        val e = la?.stickEdges
        if (e != null && same && (a == null || abs(angDiff(a.angle, la.angle)) < rad(0.12)) && TableVision.stickStill(f, e, false, skip)) return la
        if (a == null && full) cushFullAt = now
        return a
    }

    // ---------- مواضع الكرات الدقيقة ----------

    /** البيضاء ملاصقة للوسادة ومصوّبة نحوها، أو خط اللعبة قصير جداً وينتهي عند وسادة */
    private fun bankShot(g: TableGeom): Boolean =
        sCush || (!sStick && !sGx.isNaN() && sNorm.isNaN() && sAimLen <= g.ballR * 4.5 && TableVision.cushionOf(g, doubleArrayOf(sGx, sGy, 1.0)) != null)

    /** موضع كرة بدقة نصف بكسل: وسيط حتى 9 قراءات */
    private class FineBall(val color: Int) {
        val xs = DoubleArray(9); val ys = DoubleArray(9); var n = 0; var x = 0.0; var y = 0.0; var off = 0
        fun add(px: Double, py: Double) {
            xs[n] = px; ys[n] = py; n++
            val a = xs.copyOf(n); val b = ys.copyOf(n); a.sort(); b.sort()
            x = (a[(n - 1) / 2] + a[n / 2]) / 2; y = (b[(n - 1) / 2] + b[n / 2]) / 2
        }
    }

    private val fine = ArrayList<FineBall>()
    /** كرات لا تُقرأ بدقة (مغطاة، عند فوهة جيب): ثلاث محاولات ثم يُكتفى بموضعها العادي */
    private val fineFail = HashMap<SeenBall, Int>()
    private var fineAt = 0
    private var fineCheckAt = 0L

    private fun fineOf(b: SeenBall, g: TableGeom): FineBall? =
        fine.firstOrNull { it.n > 0 && it.color == b.lineColor && hypot(it.x - b.x, it.y - b.y) < g.ballR * 0.6 }

    /**
     * يقيس مواضع الكرات الدقيقة: كلها أول مرة، ثم ثلاث كرات في كل إطار حتى 9 قراءات لكل كرة، ثم كرة كل ربع ثانية للتأكد أنها لم تُنقل.
     * يعيد true إذا تغيّر موضع مستعمل بأكثر من 0.15 بكسل (تُعاد المحاكاة).
     */
    private fun measureFine(f: RgbFrame, g: TableGeom, cue: SeenBall, now: Long): Boolean {
        fine.removeAll { e -> balls.none { it !== cue && it.lineColor == e.color && hypot(it.x - e.x, it.y - e.y) < g.ballR * 0.6 } }
        val todo = balls.filter { it !== cue }
        if (todo.isEmpty()) return false
        val verify = todo.all { (fineOf(it, g)?.n ?: 0) >= 9 || (fineFail[it] ?: 0) >= 3 }
        if (verify && now - fineCheckAt < 250L) return false
        fineCheckAt = now
        val skip = buildMask(f, g, cue, false)
        var budget = if (verify) 1 else 3
        var changed = false
        val from = fineAt
        for (k in todo.indices) {
            val b = todo[(from + k) % todo.size]
            val e = fineOf(b, g)
            if (e != null) {
                if (budget == 0 || (!verify && e.n >= 9)) continue
                budget--
                if (budget == 0) fineAt = (from + k + 1) % todo.size
            } else if ((fineFail[b] ?: 0) >= 3) continue
            val fx = e?.x ?: b.x; val fy = e?.y ?: b.y
            // خطوطنا تغطي معظم حافة الكرة: القراءة بلا إخفائها (الملاءمة تنبذ ما يخالف الدائرة) أفضل من لا شيء، للمرة الأولى فقط
            val c = TableVision.fineCenter(f, g, fx, fy, skip) ?: (if (e == null) TableVision.fineCenter(f, g, fx, fy) { _, _ -> false } else null)
            if (c == null) { if (e == null) fineFail[b] = (fineFail[b] ?: 0) + 1; continue }
            if (e == null) { fine.add(FineBall(b.lineColor).also { it.add(c[0], c[1]) }); changed = true; continue }
            // كرة نُقلت باليد مسافة صغيرة: ثلاث قراءات بعيدة عن المحفوظ تبدأ من جديد
            if (hypot(c[0] - e.x, c[1] - e.y) > 2.0) {
                if (++e.off >= 3) { e.n = 0; e.off = 0; e.add(c[0], c[1]); changed = true }
                continue
            }
            e.off = 0
            if (e.n < 9) { val ox = e.x; val oy = e.y; e.add(c[0], c[1]); if (hypot(e.x - ox, e.y - oy) > 0.15) changed = true }
        }
        return changed
    }

    /**
     * أبعاد الطاولة كما ترسم بها اللعبة خطوطها ودائرتها، وبها تقع نقاط الارتداد ومواضع الكرات في إطار واحد. حواف الوسائد المقروءة
     * تختلف عنها قليلاً (حتى 0.27% في الطاولات المزخرفة)، أما الدائرة عند الوسائد الأربع فواقعة على نفس البكسل (± 0.1) في كل
     * التسجيلات الـ28 وكل الطاولات: الطاولة لا تتغير مع ارتفاع الشاشة. فإن وافقت القراءة هذه الأبعاد أُخذت بها تماماً، وإلا (شاشة
     * بترتيب آخر) تُصحح القراءة بالفرق المعتاد.
     */
    private fun lineGeom(g: TableGeom, w: Int, h: Int): TableGeom {
        val k = g.ballR / REF_R
        val u = h / 864.0
        val s0 = 4.594 * u; val x0 = (w - 1920 * u) / 2 + 959.54 * u; val y0 = 496.36 * u
        if (abs(g.scale / s0 - 1) < 0.004 && abs(g.cx - x0) < 1.6 * u && abs(g.cy - y0) < 1.6 * u)
            return TableGeom(x0, y0, s0, g.feltHue, g.feltSat, g.feltVal, g.fromSaved, g.fromClusters)
        return TableGeom(g.cx + 0.55 * k, g.cy + 0.41 * k, g.scale * 0.9988, g.feltHue, g.feltSat, g.feltVal, g.fromSaved, g.fromClusters)
    }

    /** خط قصير ينتهي عند وسادة: نفس التصويب باتجاه العصا (إن قُرئت)، وإلا كما هو */
    private fun readShort(f: RgbFrame, g: TableGeom, cue: SeenBall, aim: SeenAim, pulling: Boolean): SeenAim {
        val la = lastAim?.takeIf { shown && it.stickEdges != null }
        val short = TableVision.isShortToCushion(g, aim, la != null)
        // خط ليس قصيراً: لا شأن للعصا به، إلا إن كان قراءة خاطئة لخطنا نحن والعصا ما زالت مكانها
        if (!short && (la == null || la.cushion || la.touch)) return aim
        // آخر قراءة ما زالت صالحة لهذا الخط: زاويتها قريبة منه بقدر خطأ قراءته
        val near = la != null && short && abs(angDiff(la.angle, aim.angle)) <= rad(0.5) + 2.0 / max(aim.length, g.ballR)
        // أثناء السحب لا يتغير التصويب
        if (near && la != null && pulling) return TableVision.withAngle(cue, aim, la.angle, la.stickEdges, la.stickWidth)
        val skip = buildMask(f, g, cue)
        val a = if (short) TableVision.refineShort(f, g, cue, aim, la, skip) else null
        val e = la?.stickEdges
        // العصا لم تتحرك: الزاوية كما هي (لا ارتعاش، وخطوطنا قد تغطيها)
        if (la != null && e != null && (a == null || abs(angDiff(a.angle, la.angle)) < rad(0.12))) {
            if (near && TableVision.stickStill(f, e, false, skip)) return TableVision.withAngle(cue, aim, la.angle, e, la.stickWidth)
            if (!near && !la.cushion && !la.touch && TableVision.stickStill(f, e, true, skip)) return la
        }
        return a ?: aim
    }

    // ---------- تثبيت القراءة ----------

    private var quickFrames = 0
    private var worseFrames = 0
    private var aimMiss = 0
    private var nearAt = 0L
    private var nearOk = false
    private var reversedFrames = 0
    private var barMoved = 0
    private var tableChanged = false
    private var forceSim = true
    private var sAng = Double.NaN
    private var sNorm = Double.NaN
    private var sMeasured = false
    private var sObj = -1
    private var sGx = Double.NaN
    private var sGy = Double.NaN
    private var sAimLen = 0.0
    private var sCueLen = 0.0
    private var sObjLen = 0.0
    private var sStick = false
    /** التصويب نحو الوسادة الملاصقة للبيضاء، ومركز دائرة اللعبة عندها (نقطة الارتداد) */
    private var sCush = false
    /** البيضاء ملاصقة للكرة المستهدفة (الدائرة فوقها): الضربة تبدأ من مركز الدائرة */
    private var sTouch = false
    private var ghostOnBall = 0
    private var cueUnderRing = false
    private var simCush = false
    private var simGx = Double.NaN
    private var simGy = Double.NaN
    private var simBank = false
    private var sEndX = 0.0
    private var sEndY = 0.0
    private var cushFullAt = 0L
    // اللعبة رسمت دائرة «ممنوع» (⊘): لا ترسم عندها خط الكرة المستهدفة ولا خط انحراف البيضاء
    private var sForbidden = false
    private var sCueX = Double.NaN
    private var sCueY = Double.NaN
    private var simN = -1
    private var simCx = Double.NaN
    private var simCy = Double.NaN
    private var simObj = -1
    private var simAng = Double.NaN
    private var simNorm = Double.NaN
    private var simPull = -1.0
    private var simV0 = -1.0
    private var simSpinT = 0.0
    private var simSpinS = 0.0
    private var simPower = 0.0

    private fun rad(d: Double) = Math.toRadians(d)

    private fun angDiff(a: Double, b: Double): Double {
        if (a.isNaN() || b.isNaN()) return Math.PI
        var d = a - b
        while (d > Math.PI) d -= 2 * Math.PI
        while (d < -Math.PI) d += 2 * Math.PI
        return d
    }

    /**
     * التصويب الساكن يُقرأ في كل إطار بفروق صغيرة (±0.5° في اتجاه الكرة المستهدفة): متوسط متحرك يزيلها.
     * أي حركة حقيقية للتصويب (أكثر من 0.05°) تُعتمد فوراً بلا تأخير.
     */
    private fun stabilize(aim: SeenAim, c: TableVision.Contact?, cue: SeenBall) {
        val obj = c?.obj ?: -1
        // قراءة فاشلة واحدة للتصادم (c == null) لا تُلغي ما قيس من قبل ما دام التصويب ساكناً
        val still = !sAng.isNaN() && abs(angDiff(aim.angle, sAng)) < rad(0.05) &&
            cue.x == sCueX && cue.y == sCueY && (obj == sObj || c == null) && aim.fromStick == sStick && aim.cushion == sCush && aim.touch == sTouch
        if (!still) {
            sAng = aim.angle; sGx = aim.ghostX; sGy = aim.ghostY; sAimLen = aim.length; sStick = aim.fromStick
            sObj = obj
            sNorm = if (c != null) kotlin.math.atan2(c.ny, c.nx) else Double.NaN
            sMeasured = c?.measured ?: false
            sCueLen = c?.cueLen ?: 0.0; sObjLen = c?.objLen ?: 0.0
            sCueX = cue.x; sCueY = cue.y
            sForbidden = aim.forbidden
            sCush = aim.cushion; sTouch = aim.touch; sEndX = aim.endX; sEndY = aim.endY
            return
        }
        // دائرة «ممنوع» قد لا تُقرأ في إطار عابر: ما دام التصويب ساكناً تبقى كما رُئيت (لا يومض خط الكرة المستهدفة)
        if (aim.forbidden) sForbidden = true
        sAng += angDiff(aim.angle, sAng) * 0.35
        sAimLen += (aim.length - sAimLen) * 0.35
        if (!aim.ghostX.isNaN()) {
            if (sGx.isNaN()) { sGx = aim.ghostX; sGy = aim.ghostY } else { sGx += (aim.ghostX - sGx) * 0.35; sGy += (aim.ghostY - sGy) * 0.35 }
        }
        if (c != null) {
            val nn = kotlin.math.atan2(c.ny, c.nx)
            if (c.measured) {
                sNorm = if (sNorm.isNaN() || !sMeasured) nn else sNorm + angDiff(nn, sNorm) * 0.25
                sMeasured = true
            } else if (!sMeasured) {
                sNorm = nn
            }
            sCueLen += (c.cueLen - sCueLen) * 0.3
            sObjLen += (c.objLen - sObjLen) * 0.3
        }
    }

    private fun ok(a: SeenAim) = a.quality >= (if (a.fromStick) 0.35 else 0.5)

    private fun hideNow(now: Long): Result {
        if (!shown && frozen == null) return keep
        retireFrame()
        shown = false; frozen = null
        fine.clear(); fineFail.clear()
        forceSim = true
        sAng = Double.NaN
        hiddenAt = now
        return hide
    }

    private var scanXs = DoubleArray(0)
    private var scanYs = DoubleArray(0)
    private var scanCx = Double.NaN
    private var scanCy = Double.NaN
    private var scanAt = 0L

    /** هل الكرات (والبيضاء خصوصاً) في نفس أماكنها في القراءة السابقة القريبة */
    private fun tableStill(sc: Scene, g: TableGeom, now: Long): Boolean {
        val R = g.ballR
        val c = sc.cue
        var still = c != null && !scanCx.isNaN() && now - scanAt <= 900L && hypot(c.x - scanCx, c.y - scanCy) <= R * 0.15
        if (still) {
            var matched = 0
            for (b in sc.balls) {
                for (k in scanXs.indices) if (hypot(b.x - scanXs[k], b.y - scanYs[k]) <= R * 0.2) { matched++; break }
            }
            still = matched >= sc.balls.size * 0.8
        }
        scanXs = DoubleArray(sc.balls.size) { sc.balls[it].x }
        scanYs = DoubleArray(sc.balls.size) { sc.balls[it].y }
        scanCx = c?.x ?: Double.NaN; scanCy = c?.y ?: Double.NaN
        scanAt = now
        // للاقتراح: مسح واحد يكفي إن كانت كل الكرات حيث كانت آخر مرة
        val c0 = balls.getOrNull(cueIdx)
        stillAt = if (still || (c != null && c0 != null && hypot(c.x - c0.x, c.y - c0.y) <= R * 0.3 &&
                sc.balls.count { b -> balls.any { hypot(it.x - b.x, it.y - b.y) <= R * 0.25 } } >= max(sc.balls.size, balls.size) * 0.8)) now else 0L
        return still
    }

    /**
     * كرات جديدة من صورة نظيفة. إذا كانت الطاولة ساكنة (معظم الكرات في نفس أماكنها) نُبقي الكرات التي غابت هذه المرة فقط
     * (كرة تحت العصا أو تحت خط اللعبة لحظياً)، فلا تختفي كرة من المحاكاة بسبب إطار واحد.
     */
    private fun adoptBalls(sc: Scene, g: TableGeom) {
        val nb = ArrayList(sc.balls)
        val old = balls
        if (old.isNotEmpty() && nb.isNotEmpty()) {
            val tol = 1.5
            val same = nb.count { b -> old.any { hypot(it.x - b.x, it.y - b.y) <= tol } }
            // كل كرة الآن في مكانها السابق تماماً (لم تُلعب ضربة بين القراءتين؛ البيضاء تتحرك دائماً في أي ضربة)،
            // وغابت كرة أو كرتان فقط: غابتا لحظياً لا أنهما دخلتا جيباً
            if (same == nb.size && old.size - same in 1..2) {
                val aim = sc.aim
                for (o in old) {
                    if (nb.any { hypot(it.x - o.x, it.y - o.y) < g.ballR * 1.5 }) continue
                    if (aim != null && !aim.ghostX.isNaN() && hypot(o.x - aim.ghostX, o.y - aim.ghostY) < g.ballR * 1.2) continue
                    nb.add(o)
                }
            }
        }
        balls = nb
        tableChanged = false
        misses.clear(); pendingAdd = emptyList(); pendingN = IntArray(0); pendingSame = 0; movePend = emptyList()
        cueIdx = if (sc.cue != null) nb.indexOf(sc.cue) else -1
        cueOnLine = sc.aim != null && !sc.aim.cueFixX.isNaN()
    }

    // ---------- قوة العصا تلقائياً ----------

    /** لحظة إطلاق الضربة: نبدأ تتبع البيضاء من موضعها على خط التصويب حتى قبيل أول تصادم */
    private fun startTracking(g: TableGeom, t: Double) {
        // القياس بوحدات الطاولة: أبعاد خاطئة قليلاً (طاولة لم تُقرأ حوافها جيداً) تعطي قوة خاطئة بنفس النسبة.
        // نقيس على طاولة مقروءة من حوافها وتطابق الأبعاد المحفوظة، أو على الأبعاد المحفوظة نفسها بعد تأكيدها 5 مرات
        // (الطاولات المزخرفة مثل طوكيو لا تُقرأ حوافها لكن أبعادها هي نفسها: كل الطاولات بنفس الأبعاد)
        val sg = savedGeom ?: return
        if (savedHits < 5 || !sameLayout(sg, g)) return
        val aim = lastAim ?: return
        // الضربة ترتد عن الوسادة فوراً: البيضاء لا تسير في اتجاه التصويب، فلا تُقاس عليها قوة العصا
        if (aim.cushion || aim.touch) return
        val cue = balls.getOrNull(cueIdx) ?: return
        // نقيس فقط إذا كانت القوة معروفة بدقة لحظة الإفلات: اليد ثابتة على الشريط (قوة خاطئة = قياس خاطئ لقوة العصا).
        // السحب الكامل مقبول: الشريط عند نهايته الثابتة يعني أقصى قوة بالضبط (أغلب ضربات اللاعبين بأقصى قوة)
        // لحظة الإفلات تنطلق العصا فتُقرأ القوة في الإطار الأخير أعلى من حقيقتها (مثلاً 0.90 ← 1.00):
        // نعتمد آخر قوة ثابتة خلال ربع الثانية الأخيرة، فهي القوة التي أُطلقت بها الضربة
        val pullAtRelease = if (!steadyPull.isNaN() && lastNow - steadyAt <= 250L) steadyPull else if (pullSteady) lastPull else Double.NaN
        if (pullAtRelease.isNaN() || pullFrames < 3 || pullAtRelease < 0.25) return
        // دوران أمامي قوي: البيضاء تصل إلى الدحرجة مبكراً فيقل تباطؤها عن المفترض في القياس: لا نقيس عليها
        if (spinT * PoolPhysics.spinStrength(spinLevel) > 0.25) return
        trk = true
        trkX = cue.x; trkY = cue.y; trkA = aim.angle
        // قبل أول تصادم فقط (الدائرة الشبحية = موضع البيضاء لحظة التصادم)
        trkMax = if (!aim.fromStick && !aim.ghostX.isNaN()) aim.length - g.ballR * 1.3 else g.ballR * 30
        trkPull = pullAtRelease
        trkStart = t
        trkMiss = 0
        trkT.clear(); trkS.clear()
    }

    private fun trackStep(f: RgbFrame, g: TableGeom, t: Double) {
        if (t - trkStart > 0.7) { finishTracking(); return }
        val s = TableVision.cueAlong(f, g, trkX, trkY, trkA, trkMax)
        if (s.isNaN()) {
            if (++trkMiss > 3) finishTracking()
            return
        }
        trkMiss = 0
        if (s > trkMax) { finishTracking(); return }
        // البيضاء ما زالت ساكنة (الإطار قبل الانطلاق): لا نسجلها
        if (s < g.ballR * 0.3) return
        trkT.add(t); trkS.add(s / g.scale)
    }

    /**
     * سرعة الانطلاق من حركة البيضاء المرصودة قبل أول تصادم، بلا الاعتماد على انتظام الإطارات:
     * - الإطار الذي لم تتحرك فيه الكرة = اللعبة لم ترسم إطاراً جديداً ووقته متأخر عن موضعه: يُحذف
     * - مطابقة بالمربعات الصغرى لكل النقاط معاً مع تباطؤ الانزلاق المعروف (196 وحدة/ث² كما في المحاكاة)،
     *   وحذف نقطة شاذة واحدة أو اثنتين (إطار متأخر أو قراءة خاطئة)، ولا يُقبل إلا قياس دقيق (خطأ ≤ مستوى عصا واحد)
     * - يعتمد على وقت التقاط الإطار الحقيقي من الجهاز (التسجيلات تعيد توقيت الإطارات فلا تصلح للتحقق)
     * ثم قوة العصا = السرعة ÷ نسبة السحب، وتُقرّب لأقرب مستوى عصا حقيقي.
     */
    private fun finishTracking() {
        trk = false
        val k = trkT.size
        trackDebug?.invoke("track pull %.3f pts %d: %s".format(trkPull, k, (0 until k).joinToString(" ") { "%.3f:%.1f".format(trkT[it] - trkStart, trkS[it]) }))
        // قرب السحب الكامل (0.95..0.995) يتضخم خطأ قراءة الشريط عشرات المرات في السرعة: لا قياس.
        // عند نهاية الشريط تماماً السحب = 1 بالضبط
        val pull = when {
            trkPull >= 0.995 -> 1.0
            trkPull >= 0.35 && trkPull <= 0.95 -> trkPull
            else -> return
        }
        val ts = DoubleArray(k)
        val ss = DoubleArray(k)
        var n = 0
        for (i in 0 until k) {
            val sv = trkS[i]
            if (n > 0) {
                if (sv < ss[n - 1] - 0.5) break        // رجوع للخلف: فُقدت الكرة أو تصادمت
                if (sv - ss[n - 1] < 0.5) continue     // إطار مكرر
            }
            ts[n] = trkT[i] - trkStart; ss[n] = sv; n++
        }
        var b: Double; var c: Double; var se: Double; var sxx: Double
        var tries = 0
        while (true) {
            if (n < 4) return
            var mt = 0.0; var my = 0.0
            for (i in 0 until n) { mt += ts[i]; my += ss[i] + 98.0 * ts[i] * ts[i] }
            mt /= n; my /= n
            sxx = 0.0
            var sxy = 0.0
            for (i in 0 until n) { val dt = ts[i] - mt; sxx += dt * dt; sxy += dt * (ss[i] + 98.0 * ts[i] * ts[i] - my) }
            if (sxx <= 1e-9) return
            b = sxy / sxx; c = my - b * mt
            var worst = -1; var wv = 0.0
            se = 0.0
            val ab = DoubleArray(n)
            for (i in 0 until n) {
                val r = abs(ss[i] + 98.0 * ts[i] * ts[i] - (b * ts[i] + c))
                ab[i] = r; se += r * r
                if (r > wv) { wv = r; worst = i }
            }
            ab.sort()
            val med = ab[n / 2]
            if (tries < 2 && n > 4 && wv > 2.0 && wv > med * 3.0) {
                for (i in worst until n - 1) { ts[i] = ts[i + 1]; ss[i] = ss[i + 1] }
                n--; tries++
                continue
            }
            break
        }
        if (ts[n - 1] - ts[0] < 0.06 || b <= 20.0) return
        // دقة السرعة المقاسة (الخطأ المعياري للميل): اهتزاز الإطارات يُقبل إن كانت النقاط كثيرة ومتباعدة بما يكفي.
        // 2.5% ≈ مستوى عصا واحد
        val slopeErr = sqrt(se / (n - 2) / sxx)
        if (slopeErr / b > 0.025) return
        // لحظة الانطلاق (المسافة صفر) قبل أول نقطة مرصودة
        val tr = (-c / b).coerceIn(-0.5, 0.2)
        val v0 = b - 196.0 * tr
        val f = PoolPhysics.shotSpeedFromPullPower(1.0, pull)
        if (f <= 0.05) return
        val m = v0 / f
        trackDebug?.invoke("  v0 %.0f n %d err %.3f -> power %.0f (level %d)".format(v0, n, slopeErr / b, m, PoolPhysics.cueLevelOf(m)))
        // السحب الخفيف يقيس أعلى من الحقيقة بعدة درجات: لا يُعتمد
        if (pull < 0.52) return
        checkPend?.measured = m
        if (m < 640.0 || m > 890.0 || learn.bars >= 0) return
        // لم تُعرف العصا بعد: تقدير فوري من السرعة حتى تقف الكرات فتُعرف بدقة
        learn.restore(PoolPhysics.barsOf(m).coerceAtMost(CueLearn.MAX_BARS))
        useBars("speed")
    }

    private fun median(a: List<Double>): Double {
        val b = a.sorted()
        val n = b.size
        return if (n % 2 == 1) b[n / 2] else (b[n / 2 - 1] + b[n / 2]) / 2.0
    }

    /**
     * القوة من شريط القوة: موضع رأس العصا داخل الشريط بالنسبة لموضعه ساكناً. أقصى نزول ≈ 90.2% من طول الشريط
     * (مقاس من تسجيلات حقيقية). لا نعتمد قراءة إلا إذا قاربت سابقتها: لحظة الإفلات تعطي إطاراً واحداً بقفزة خاطئة.
     */
    private fun readPull(f: RgbFrame, g: TableGeom, now: Long): Double {
        val pw = TableVision.readPower(f, g, barX)
        if (pw == null && barX >= 0) {
            // لا عصا في العمود المعتمد عدة إطارات متتالية: اعتُمد العمود أثناء انزلاق الشريط، أو تحرك الشريط. بحث كامل
            // (كان العمود الخاطئ يبقى حتى فحص كل 3 ثوانٍ، وهذا الفحص يفشل أثناء السحب، فتبقى القوة القديمة طوال اللعب).
            // لا يُنقل العمود إلا إلى موضع ثابت: قراءتا سكون سليمتان في بحثين متتاليين بنفس العمود (لا أثناء الانزلاق)
            if (++barMiss >= 8) {
                val q = TableVision.readPower(f, g, -1)
                if (q != null && !q.pulling && abs(q.x - barX) > 2 && (q.restBottomY - q.tipY) / g.scale in 70.0..150.0) {
                    if (barSeekX >= 0 && abs(q.x - barSeekX) <= 2) { barX = q.x; barSeekX = -1; barMoved = 0; barMiss = 0; barSeenAt = now }
                    else { barSeekX = q.x; barMiss = 4 }
                } else {
                    // لا شريط ظاهر (دور الخصم مثلاً): البحث الكامل كل 30 إطاراً فقط، لا كل 4، توفيراً للبطارية
                    barSeekX = -1; barMiss = -22
                }
            }
        } else if (pw != null) { barMiss = 0; barSeekX = -1 }
        tipAtRest = pw != null && !restRefTip.isNaN() && abs(pw.tipY - restRefTip) <= max(4.0, g.ballR * 0.3)
        if (pw == null) { pullingNow = false; weakNow = Double.NaN; weakPrev = Double.NaN; return lastPull }
        // الحديث: السحبة الضعيفة (أقل من ≈20%) لا تملأ الشريط فلا تُقرأ بالشرط الأصلي، لكن ما فوق رأس العصا يضيء فيها.
        // تُقرأ للرسم فقط (لا تغيّر كشف الإفلات وقياس قوة العصا)، في أول ثلث الشريط، وفقط بعد سكون أو سحبة ضعيفة:
        // لحظة الإفلات من سحبة أقوى تختفي العصا فيُقرأ رأس كاذب. وتُعتمد إذا قاربت القراءة السابقة (لا قفزة إطار واحد)
        if (tipAtRest) weakArm = true
        weakNow = Double.NaN
        if (barKind == 0 && !pw.pulling && pw.pullTop && weakArm && !restRefTip.isNaN() && !barBottom.isNaN() &&
            pw.tipY > restRefTip + 2.0 && pw.tipY <= restRefTip + (barBottom - restRefTip) * 0.3) {
            val w = ((pw.tipY - restRefTip) / ((barBottom - restRefTip) * 0.902)).coerceIn(0.0, 1.0)
            if (!weakPrev.isNaN() && abs(w - weakPrev) <= 0.15) weakNow = w
            weakPrev = w
        } else weakPrev = Double.NaN
        val isPulling = pw.pulling || (barKind == 1 && pw.pullTop)
        if (!isPulling) {
            if (debugPull) trackDebug?.invoke("rest x=${pw.x} tip=${pw.tipY} bottom=${pw.restBottomY} low=${pw.bottomY} kind=${pw.kind}")
            // تغيير نوع الشريط من إعدادات اللعبة: لا يُعتمد إلا بعد 5 قراءات سكون متتالية بالنوع الجديد، ثم تُعاد مرجعية السكون.
            // والقراءات من عصا ثابتة في مكانها فقط: في بداية سحب بطيء للكلاسيكي تتغير خلفيته قبل أن تضيء فتُقرأ «حديث» عدة إطارات
            // والعصا نازلة، فكان النوع يتحول إلى الحديث ولا يُقرأ السحب كله
            if (pw.kind >= 0 && pw.kind != barKind) {
                if (kindVotes == 0 || kindTip.isNaN() || abs(pw.tipY - kindTip) > 3.0) { kindTip = pw.tipY; kindVotes = 0 }
                if (barKind < 0 || ++kindVotes >= 5) {
                    if (barKind >= 0) clearRestRef()
                    barKind = pw.kind; kindVotes = 0
                }
            } else if (pw.kind == barKind) kindVotes = 0
            pullingNow = false
            if (now - pullingAt > 500L) { pullFrames = 0; pullOk = false }
            // عمود الشريط يُعتمد من قراءة سكون سليمة الطول فقط (لا من عمود خاطئ في إطار عابر)
            // وأثناء انزلاقه يتغير عموده من إطار لآخر: لا يُعتمد إلا إذا ثبت في قراءتين سليمتين متتاليتين
            if (barX < 0) {
                if (voteRest(pw.tipY, pw.restBottomY, g)) {
                    if (barCandX >= 0 && abs(pw.x - barCandX) <= 2) { barX = pw.x; barSeenAt = now }
                    barCandX = pw.x
                }
            } else {
                if (voteRest(pw.tipY, pw.restBottomY, g)) barSeenAt = now
                else if (!restRefTip.isNaN() && abs(pw.restBottomY - barBottom) <= 6.0 &&
                    pw.tipY >= restRefTip - (barBottom - restRefTip) * 0.1 && pw.tipY <= barBottom - g.ballR * 3.0) {
                    // بداية سحب بطيء (الشريط لم يتلون بعد): العصا نازلة في الشريط نفسه، فالشريط ظاهر ودورك مستمر
                    barSeenAt = now
                }
            }
            prevRaw = Double.NaN
            return lastPull
        }
        if (!pullingNow) pullBeganAt = now
        pullingNow = true
        pullingAt = now
        pullFrames++
        val rt = restRefTip
        // لا قراءة سحب قبل تأكيد عمود الشريط: البحث الكامل أثناء السحب قد يقع على زخرفة الإطار أو شريط ينزلق
        if (barX < 0) return lastPull
        if (rt.isNaN() || barBottom.isNaN() || barBottom - rt < 5.0) return lastPull
        // رأس العصا داخل الشريط المعروف: الشريط ظاهر فعلاً (لا عصا اللعبة تعبر عموده)
        val tipY = if (barKind == 1) pw.tipRelaxedY else pw.tipY
        if (tipY >= rt - (barBottom - rt) * 0.1 && tipY <= barBottom + 3.0) barSeenAt = now
        val travel = barTravel()
        val raw = ((tipY - rt) / ((barBottom - rt) * travel)).coerceIn(0.0, 1.0)
        if (raw > 0.35) weakArm = false
        if (debugPull) trackDebug?.invoke("pull x=${pw.x} tip=$tipY rt=$rt bottom=$barBottom raw=%.3f last=%.3f prev=%.3f".format(raw, lastPull, prevRaw))
        // السحب العادي يتحرك تدريجياً؛ قفزة كبيرة في إطار واحد = لحظة الإفلات (قراءة خاطئة)
        val stable = !prevRaw.isNaN() && abs(raw - prevRaw) <= 0.15
        if (stable && abs(raw - lastPull) > 0.3) {
            // قفزة كبيرة عن القوة الحالية (قراءة خاطئة لإطار، مثلاً 0 فجأة): لا تُعتمد إلا إذا تكررت 3 إطارات
            bigJump = if (abs(raw - prevRaw) <= 0.05) bigJump + 1 else 1
            prevRaw = raw
            if (bigJump < 3) return lastPull
        } else {
            bigJump = 0
        }
        if (stable) {
            // ثابت تماماً (اللاعب ممسك بالعصا دون تحريك): شرط لقياس قوة العصا بدقة بعد الإفلات
            pullSteady = abs(raw - prevRaw) <= 0.02
            if (pullSteady) { steadyPull = raw; steadyAt = now }
            lastPull = raw
            pullLast = if (raw >= 0.995) 1.0 else raw; pullReadAt = now
            pullOk = true
        } else if (prevRaw.isNaN()) {
            pullSteady = false
        }
        prevRaw = raw
        return lastPull
    }
}

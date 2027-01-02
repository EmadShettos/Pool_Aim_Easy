package com.example.poolaim

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.min

/**
 * القائمة العائمة: عمود أيقونات، لكل مجموعة أيقونة، وبجواره محتوى المجموعة المختارة يُمرَّر بالإصبع لأعلى ولأسفل.
 * المحتوى يُبنى من جديد مع كل تغيير، فيطابق الحالة دائماً. وكل مجموعة تعود إلى حيث تُركت، ولو أُغلقت القائمة.
 */
class ChetoMenu(
    private val ctx: Context, private val wm: WindowManager, private val size: () -> Point, private val groups: List<Group>,
    private val onStop: () -> Unit, private val onOpen: (Boolean) -> Unit
) {
    /** name: لقارئ الشاشة فقط، لا يُكتب في القائمة */
    class Group(val icon: RailIcon.Kind, val name: String, val fill: (MenuKit, LinearLayout) -> Unit)

    private class Page(val scroll: ScrollView, val body: LinearLayout, val icon: RailIcon?)

    private var root: LinearLayout? = null
    private var isAr = false
    /** صفحة لكل مجموعة، ثم صفحة سؤال الإيقاف */
    private val pages = ArrayList<Page>()
    private var at = 0
    var isOpen = false
        private set

    fun toggle() { if (isOpen) close() else open() }

    fun open(group: Int = if (at < groups.size) at else 0) {
        if (!isOpen) {
            if (root == null || isAr != Lang.isAr(ctx)) root = build()
            val v = root ?: return
            val kit = MenuKit(ctx, isAr); val real = size()
            val w = min(kit.dp(620f), (real.x * (if (real.x > real.y) 0.76 else 0.96)).toInt()); val h = min(kit.dp(430f), (real.y * 0.90).toInt())
            val lp = WindowManager.LayoutParams(
                w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT
            ).apply { title = "ChetoMenu"; gravity = Gravity.CENTER }
            if (runCatching { wm.addView(v, lp) }.isFailure) return
            isOpen = true
            onOpen(true)
        }
        show(group.coerceIn(0, groups.size - 1))
    }

    fun close() {
        if (!isOpen) return
        root?.let { v -> runCatching { wm.removeView(v) } }
        isOpen = false
        onOpen(false)
    }

    private fun build(): LinearLayout {
        isAr = Lang.isAr(ctx)
        val kit = MenuKit(ctx, isAr)
        val dp = { v: Float -> kit.dp(v) }
        val round = dp(18f).toFloat()
        fun box(color: Int) = GradientDrawable().apply { cornerRadius = round; setColor(color) }

        val panel = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; background = box(MenuColors.PANEL)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        panel.addView(kit.text("Pool Aim Easy", 15f, MenuColors.TEXT, true).apply {
            gravity = Gravity.CENTER; background = GradientDrawable().apply { cornerRadii = floatArrayOf(round, round, round, round, 0f, 0f, 0f, 0f); setColor(MenuColors.HEAD) }
            setPadding(dp(14f), dp(9f), dp(14f), dp(9f)); layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        })

        val rail = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; background = box(MenuColors.RAIL); setPadding(dp(8f), dp(10f), dp(8f), dp(4f))
            layoutParams = LinearLayout.LayoutParams(dp(64f), LinearLayout.LayoutParams.MATCH_PARENT).apply { marginEnd = dp(8f) }
        }
        rail.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.pool_aim_icon); scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(MenuColors.RAIL); setStroke(dp(2f), MenuColors.ACCENT) }
            clipToOutline = true; outlineProvider = ViewOutlineProvider.BACKGROUND; setPadding(dp(2f), dp(2f), dp(2f), dp(2f))
            layoutParams = LinearLayout.LayoutParams(dp(42f), dp(42f)).apply { bottomMargin = dp(10f) }
        })
        fun icon(k: RailIcon.Kind, name: String, act: () -> Unit) = RailIcon(ctx, k).apply {
            layoutParams = LinearLayout.LayoutParams(dp(48f), dp(48f)).apply { bottomMargin = dp(6f) }; contentDescription = name; setOnClickListener { act() }
        }
        pages.clear()
        for (i in 0..groups.size) {
            val b = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12f), dp(4f), dp(12f), dp(14f)) }
            val s = ScrollView(ctx).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f); visibility = View.GONE; addView(b) }
            val v = if (i < groups.size) icon(groups[i].icon, groups[i].name) { show(i) } else null
            if (v != null) rail.addView(v)
            panel.addView(s); pages.add(Page(s, b, v))
        }
        rail.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, 0, 1f) })
        // الأيقونة بلا اسم، وتشغيل شيتو من جديد يحتاج إذن تسجيل الشاشة: سؤال واحد قبل الإيقاف
        rail.addView(icon(RailIcon.Kind.POWER, kit.t("إيقاف شيتو", "Stop Cheto")) { show(groups.size) })
        rail.addView(icon(RailIcon.Kind.CLOSE, kit.t("إغلاق القائمة", "Close the menu")) { close() })

        // العمود جهة البداية: يمين القائمة بالعربية ويسارها بالإنجليزية
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; layoutDirection = if (isAr) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            addView(rail); addView(panel)
        }
    }

    private fun show(i: Int) {
        at = i
        for ((k, p) in pages.withIndex()) { p.scroll.visibility = if (k == i) View.VISIBLE else View.GONE; p.icon?.lit = k == i }
        refresh()
    }

    /** إعادة بناء المحتوى بالحالة الحالية، ومكان التمرير كما هو */
    fun refresh() {
        if (!isOpen) return
        val b = pages[at].body; val kit = MenuKit(ctx, isAr)
        b.removeAllViews()
        if (at < groups.size) { groups[at].fill(kit, b); return }
        b.addView(kit.note(kit.t("إيقاف شيتو وإخفاء الخطوط والأيقونات؟", "Stop Cheto and remove its lines and icons?"), MenuColors.TEXT))
        b.addView(kit.choice(Triple(kit.t("إيقاف شيتو", "Stop Cheto"), true) { onStop() }, Triple(kit.t("رجوع", "Back"), false) { show(0) }))
    }
}

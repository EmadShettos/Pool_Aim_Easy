package com.example.poolaim

import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings

/**
 * إبقاء إذن «التسديد التلقائي» شغالاً بعد تفعيله مرة واحدة.
 *
 * بعض الهواتف (شاومي وريدمي وبوكو وغيرها) تغلق التطبيق من الخلفية ثم تمنعه من العودة وحده. وقتها يبقى الإذن «مفعّلاً» في إعدادات
 * الهاتف لكن «الخدمة لا تعمل»، ولا يعيدها إلا إطفاؤه وتشغيله. السماح بـ«التشغيل التلقائي» من صفحة الهاتف يجعل الهاتف يعيدها بنفسه،
 * ويبقى بعد تحديث التطبيق. التطبيق لا يستطيع تغييره بنفسه: نفتح صفحته فقط.
 */
object KeepAlive {

    private const val PREFS = "pool_aim"
    private const val PREF_OPENED = "keep_alive_opened"
    /** رقم إذن «التشغيل التلقائي» عند شاومي */
    private const val MIUI_AUTO_START = 10008

    /** صفحات «التشغيل التلقائي» عند الشركات: أول صفحة موجودة على هذا الهاتف */
    private val PAGES = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oplus.safecenter" to "com.oplus.safecenter.startupapp.view.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity"
    )

    private fun page(ctx: Context): Intent? {
        for ((pkg, cls) in PAGES) {
            val i = Intent().setComponent(ComponentName(pkg, cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { i.resolveActivity(ctx.packageManager) }.getOrNull() != null) return i
        }
        return null
    }

    private fun isXiaomi() = listOf(Build.MANUFACTURER, Build.BRAND).any { b ->
        listOf("xiaomi", "redmi", "poco").any { b.orEmpty().contains(it, ignoreCase = true) }
    }

    /**
     * آخر مرة أُغلق فيها التطبيق ولماذا، كما سجّلها الهاتف نفسه (أندرويد 11 فأحدث)، أو null. الرقم في الآخر هو رمز السبب عند أندرويد:
     * يثبت هل أغلقه الهاتف أم سقط التطبيق بخطأ منه.
     */
    fun lastClosed(ctx: Context, isAr: Boolean): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        return runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val e = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 1).firstOrNull() ?: return null
            val why = when (e.reason) {
                4, 5 -> if (isAr) "خطأ في التطبيق" else "an error in the app"
                6 -> if (isAr) "التطبيق لم يستجب" else "the app didn't respond"
                3, 9 -> if (isAr) "الهاتف وفّر الذاكرة أو البطارية" else "the phone saved memory or battery"
                10 -> if (isAr) "أُغلق من التطبيقات الأخيرة أو من الهاتف" else "closed from recent apps or by the phone"
                15, 16 -> if (isAr) "تحديث التطبيق" else "an app update"
                else -> if (isAr) "أغلقه الهاتف" else "closed by the phone"
            }
            val at = java.text.SimpleDateFormat("d/M HH:mm", java.util.Locale.US).format(java.util.Date(e.timestamp))
            if (isAr) "آخر إغلاق للتطبيق: $why ($at، رمز ${e.reason})" else "Last time the app was closed: $why ($at, code ${e.reason})"
        }.getOrNull()
    }

    /** هل في هذا الهاتف «تشغيل تلقائي» يجب السماح به؟ */
    fun needed(ctx: Context): Boolean = isXiaomi() || page(ctx) != null

    /** مسموح؟ null = الهاتف لا يخبرنا */
    fun allowed(ctx: Context): Boolean? {
        if (!isXiaomi()) return null
        return runCatching {
            val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val m = AppOpsManager::class.java.getMethod("checkOpNoThrow", Integer.TYPE, Integer.TYPE, String::class.java)
            (m.invoke(ops, MIUI_AUTO_START, Process.myUid(), ctx.packageName) as Int) == AppOpsManager.MODE_ALLOWED
        }.getOrNull()
    }

    /** فتح المستخدم الصفحة من قبل (حين لا يخبرنا الهاتف بحالته) */
    fun opened(ctx: Context): Boolean = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PREF_OPENED, false)

    fun markOpened(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF_OPENED, true).apply()

    private fun details(ctx: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** صفحة «التشغيل التلقائي»، وإلا فصفحة معلومات التطبيق (فيها المفتاح نفسه عند شاومي) */
    fun startPages(ctx: Context): List<Intent> = listOfNotNull(page(ctx), details(ctx))

    /** البطارية: «بلا قيود» */
    fun batteryPages(ctx: Context): List<Intent> {
        val out = ArrayList<Intent>()
        if (isXiaomi()) out.add(Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
            .putExtra("package_name", ctx.packageName).putExtra("package_label", AppConfig.APP_NAME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        else out.add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        out.add(details(ctx))
        return out
    }
}

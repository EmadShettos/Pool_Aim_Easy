package com.example.poolaim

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

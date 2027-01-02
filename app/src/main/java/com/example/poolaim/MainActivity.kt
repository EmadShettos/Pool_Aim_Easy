package com.example.poolaim

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Outline
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.text.util.Linkify
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread
import kotlin.math.min

class BannerView(ctx: Context) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val gold = 0xFFFFD21F.toInt()
    private val topC = 0xFF12894B.toInt()
    private val botC = 0xFF05301B.toInt()
    private val logo: Bitmap? by lazy {
        val id = resources.getIdentifier("pool_aim_icon", "drawable", context.packageName)
        if (id != 0) BitmapFactory.decodeResource(resources, id) else null
    }

    private fun lerp(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt()
        return Color.rgb(r, g, bl)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = RectF(0f, 0f, w, h)
        val clip = Path().apply { addRoundRect(r, 24 * d, 24 * d, Path.Direction.CW) }
        c.save()
        c.clipPath(clip)

        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, 0f, 0f, h, topC, botC, Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        p.shader = null

        val bmp = logo
        val imgTop = h - w
        if (bmp != null) {
            val dst = RectF(0f, imgTop, w, h)
            c.drawBitmap(bmp, null, dst, bmpPaint)
            val bg = lerp(topC, botC, imgTop / h)
            val fadeH = w * 0.30f
            p.shader = LinearGradient(
                0f, imgTop, 0f, imgTop + fadeH,
                bg, (bg and 0x00FFFFFF), Shader.TileMode.CLAMP
            )
            c.drawRect(0f, imgTop, w, imgTop + fadeH, p)
            p.shader = null
        }
        c.restore()

        p.style = Paint.Style.FILL
        p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        p.textAlign = Paint.Align.LEFT
        p.textSize = 100f
        // اسم التطبيق على صورة اللوحة: «Pool Aim » بالأبيض و«Easy» بالذهبي
        val partA = "Pool Aim "
        val partB = "Easy"
        val full = p.measureText(partA + partB)
        val size = min(100f * (w * 0.86f) / full, w * 0.11f)
        p.textSize = size
        val wA = p.measureText(partA)
        val wB = p.measureText(partB)
        val x0 = (w - (wA + wB)) / 2f
        val base = size * 1.25f + 6 * d
        p.color = Color.WHITE
        c.drawText(partA, x0, base, p)
        p.color = gold
        c.drawText(partB, x0 + wA, base, p)
    }
}

class MainActivity : Activity() {
    private fun markFailed(msg: String) {
        isDownloading = false
        updateFailed = true
        statusText = msg
        runOnUiThread {
            if (!isFinishing) build(scroll?.scrollY ?: 0)
        }
    }

    // ---------- تثبيت التحديث عبر شاشة تثبيت النظام مباشرة (بدون متصفح أو أي رابط خارجي) ----------

    private fun installHint(): String =
        if (ar()) "اضغط «تحديث» في نافذة التثبيت. إذا ظهر تحذير Play Protect فاختر «التثبيت على أي حال»"
        else "Tap Update in the install window. If a Play Protect warning appears, choose Install anyway"

    /** يفتح شاشة تثبيت النظام لملف APK. يعيد false إذا تعذر فتحها. */
    private fun launchInstaller(uri: Uri): Boolean {
        fun viewIntent(pkg: String?): Intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (pkg != null) setPackage(pkg)
        }
        val installers = listOf("com.google.android.packageinstaller", "com.android.packageinstaller")
            .filter { pkg -> runCatching { packageManager.getPackageInfo(pkg, 0) }.isSuccess }
        val candidates = installers.map { viewIntent(it) } + viewIntent(null)
        for (intent in candidates) {
            try {
                startActivity(intent)
                return true
            } catch (e: Exception) {
            }
        }
        return false
    }

    /** يفتح شاشة التثبيت الآن، أو عند العودة إلى التطبيق إذا لم يكن ظاهراً على الشاشة */
    private fun openInstaller(uri: Uri, manual: Boolean) {
        if (!resumed) {
            pendingInstallUri = uri
            pendingInstallManual = manual
            setStatus(
                if (ar()) "اكتمل التنزيل. ارجع إلى التطبيق لإكمال التثبيت"
                else "Download complete. Return to the app to finish installing"
            )
            return
        }
        pendingInstallUri = null
        if (launchInstaller(uri)) {
            awaitingInstall = true
            setStatus(installHint())
        } else if (manual) {
            markFailed(
                if (ar()) "اكتمل التنزيل لكن تعذر فتح شاشة التثبيت. اضغط إشعار اكتمال التنزيل لفتح الملف وتثبيته"
                else "Downloaded, but the installer could not be opened. Tap the download notification to open and install it"
            )
        } else {
            markFailed(if (ar()) "تعذر فتح شاشة التثبيت" else "Could not open the installer screen")
        }
    }

    // ---------- التنزيل والتثبيت اليدوي عبر مدير تنزيلات النظام ----------

    private fun downloadManager() = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private fun cancelManualDownload() {
        ui.removeCallbacks(manualPoll)
        val id = manualId
        manualId = -1L
        if (id != -1L) runCatching { downloadManager().remove(id) }
    }

    private fun startManualDownload() {
        if (isDownloading) {
            Toast.makeText(
                this,
                if (ar()) "التنزيل جارٍ بالفعل، انتظر قليلاً" else "A download is already in progress, please wait",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (!packageManager.canRequestPackageInstalls()) {
            pendingManual = true
            Toast.makeText(
                this,
                if (ar()) "فعّل إذن تثبيت التطبيقات لهذا التطبيق ثم ارجع" else "Allow Install unknown apps for this app, then come back",
                Toast.LENGTH_LONG
            ).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        pendingManual = false
        awaitingInstall = false
        pendingInstallUri = null
        try {
            val dm = downloadManager()
            cancelManualDownload()
            val sp = getSharedPreferences(Lang.PREFS, MODE_PRIVATE)
            val old = sp.getLong(KEY_DM_ID, -1L)
            if (old != -1L) runCatching { dm.remove(old) }
            val req = DownloadManager.Request(Uri.parse(apkUrl ?: FALLBACK_APK)).apply {
                setTitle(if (ar()) "تحديث ${AppConfig.APP_NAME}" else "${AppConfig.APP_NAME} update")
                setDescription(if (ar()) "اضغط بعد اكتمال التنزيل للتثبيت" else "Tap when finished to install")
                setMimeType(APK_MIME)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                addRequestHeader("User-Agent", "PoolAimApp")
                if (Build.VERSION.SDK_INT >= 29) {
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, MANUAL_APK_NAME)
                } else {
                    runCatching { File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), MANUAL_APK_NAME).delete() }
                    setDestinationInExternalFilesDir(this@MainActivity, Environment.DIRECTORY_DOWNLOADS, MANUAL_APK_NAME)
                }
            }
            val id = dm.enqueue(req)
            sp.edit().putLong(KEY_DM_ID, id).apply()
            manualId = id
            setStatus(if (ar()) "جارٍ التنزيل... 0%" else "Downloading... 0%")
            ui.post(manualPoll)
        } catch (e: Exception) {
            // مدير التنزيلات غير متاح على هذا الجهاز: نزّل داخل التطبيق ثم افتح شاشة التثبيت
            manualId = -1L
            startUpdateFlow()
        }
    }

    /** متابعة تقدّم التنزيل اليدوي، وعند اكتماله تُفتح شاشة التثبيت تلقائياً */
    private val manualPoll = object : Runnable {
        override fun run() {
            val id = manualId
            if (id == -1L || isFinishing || isDestroyed) return
            var again = false
            try {
                val dm = downloadManager()
                val c = dm.query(DownloadManager.Query().setFilterById(id))
                if (c == null || !c.moveToFirst()) {
                    c?.close()
                    manualId = -1L
                    markFailed(
                        if (ar()) "أُلغي التنزيل. اضغط الزر للمحاولة مجدداً"
                        else "Download cancelled. Tap the button to try again"
                    )
                    return
                }
                val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                c.close()
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        manualId = -1L
                        val uri = runCatching { dm.getUriForDownloadedFile(id) }.getOrNull()
                        if (uri != null) {
                            openInstaller(uri, true)
                        } else {
                            markFailed(
                                if (ar()) "اكتمل التنزيل. اضغط إشعار اكتمال التنزيل لفتح الملف وتثبيته"
                                else "Download complete. Tap the download notification to open and install it"
                            )
                        }
                    }
                    DownloadManager.STATUS_FAILED -> {
                        manualId = -1L
                        runCatching { dm.remove(id) }
                        markFailed(
                            if (ar()) "فشل التنزيل ($reason). اضغط إعادة المحاولة"
                            else "Download failed ($reason). Tap Retry"
                        )
                    }
                    else -> {
                        val pct = if (total > 0L) (done * 100 / total).toInt().coerceIn(0, 100) else 0
                        setStatus(
                            if (status == DownloadManager.STATUS_PAUSED) {
                                if (ar()) "في انتظار الشبكة... $pct%" else "Waiting for network... $pct%"
                            } else {
                                if (ar()) "جارٍ التنزيل... $pct%" else "Downloading... $pct%"
                            }
                        )
                        again = true
                    }
                }
            } catch (e: Exception) {
                manualId = -1L
                markFailed(
                    if (ar()) "تعذر متابعة التنزيل. اضغط إعادة المحاولة"
                    else "Could not track the download. Tap Retry"
                )
            }
            if (again) ui.postDelayed(this, 700L)
        }
    }

    /** حذف ملفات التحديث القديمة بعد أن يصبح التطبيق محدَّثاً */
    private fun cleanupUpdateFiles() {
        if (isDownloading || manualId != -1L) return
        runCatching { File(cacheDir, "update.apk").delete() }
        runCatching {
            val sp = getSharedPreferences(Lang.PREFS, MODE_PRIVATE)
            val old = sp.getLong(KEY_DM_ID, -1L)
            if (old != -1L) {
                downloadManager().remove(old)
                sp.edit().remove(KEY_DM_ID).apply()
            }
        }
    }

    private val gold = 0xFFFFD21F.toInt()
    private var scroll: ScrollView? = null
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun T(k: String) = Lang.t(this, k)

    private var isUpdateRequired = false
    private var isDownloading = false
    private var pendingStart = false
    /** زر اللعبة ضُغط قبل منح إذن الظهور فوق التطبيقات: نكمل بعد العودة */
    private var pendingGame = false
    private var gamesBox: LinearLayout? = null
    private var pendingUpdate = false
    private var pendingManual = false
    private var autoTried = false
    private var updateFailed = false
    // هل التطبيق ظاهر على الشاشة الآن
    private var resumed = false
    // فُتحت شاشة التثبيت وننتظر نتيجتها
    private var awaitingInstall = false
    // ملف جاهز للتثبيت ينتظر عودة المستخدم إلى التطبيق
    private var pendingInstallUri: Uri? = null
    private var pendingInstallManual = false
    // رقم التنزيل اليدوي الجاري في مدير التنزيلات (-1 = لا يوجد)
    private var manualId = -1L
    private val ui = Handler(Looper.getMainLooper())
    private var apkUrl: String? = null
    private var statusText: String = ""
    private var statusView: TextView? = null
    private var videoSlider: VideoSliderView? = null

    private val RELEASE_API = "https://api.github.com/repos/EmadShettos/Pool_Aim_Easy/releases/tags/${BuildConfig.UPDATE_TAG}"
    private val FALLBACK_APK = "https://github.com/EmadShettos/Pool_Aim_Easy/releases/download/${BuildConfig.UPDATE_TAG}/EmadShettos-PoolAim.apk"
    // النسخة الرسمية تحدّث نفسها من الموقع (رقم النسخة والملف من MediaFire)، فلا تعتمد على المستودع بعد جعله خاصاً.
    private val SITE_INFO = AppConfig.WEBSITE_URL.trimEnd('/') + "/download/info"
    private val SITE_APK = AppConfig.WEBSITE_URL.trimEnd('/') + "/download/apk"
    private val isOfficial = BuildConfig.UPDATE_TAG == "latest"
    private val APK_MIME = "application/vnd.android.package-archive"
    private val MANUAL_APK_NAME = "PoolAimEasy-update.apk"
    private val KEY_DM_ID = "update_dm_id"

    private fun ar() = Lang.isAr(this)

    private fun setStatus(s: String) {
        statusText = s
        runOnUiThread { statusView?.text = s }
    }

    private fun parseTime(s: String): Long {
        val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return f.parse(s)?.time ?: 0L
    }

    // رقم آخر نسخة رسمية من الموقع (/download/info) ورابط تحميلها (/download/apk). يعيد null عند أي فشل.
    private fun siteLatest(): Pair<Int, String>? {
        return try {
            val conn = (URL(SITE_INFO).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "PoolAimApp")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode != 200) return null
            val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            if (!j.optBoolean("ok", false)) return null
            val b = Regex("^1\\.0\\.(\\d{1,7})$").find(j.optString("version", ""))
                ?.groupValues?.get(1)?.toIntOrNull() ?: return null
            Pair(b, SITE_APK)
        } catch (e: Exception) {
            null
        }
    }

    private fun checkForUpdates() {
        if (isDownloading) return
        thread {
            try {
                var url: String? = null
                var remoteBuild: Int? = null
                var assetTime = 0L
                // النسخة الرسمية: اسأل الموقع أولاً. عند أي فشل ارجع لمسار المستودع القديم (يعمل ما دام عاماً).
                if (isOfficial) {
                    val site = siteLatest()
                    if (site != null) {
                        remoteBuild = site.first
                        url = site.second
                    }
                }
                if (url == null) {
                    val conn = (URL(RELEASE_API).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "PoolAimApp")
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("Cache-Control", "no-cache")
                        connectTimeout = 8000
                        readTimeout = 8000
                    }
                    if (conn.responseCode != 200) return@thread
                    val resp = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(resp)
                    val assets = json.getJSONArray("assets")
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.getString("name").endsWith(".apk")) {
                            url = a.optString("browser_download_url", FALLBACK_APK)
                            assetTime = runCatching { parseTime(a.getString("updated_at")) }.getOrDefault(0L)
                            break
                        }
                    }
                    if (url == null) return@thread
                    remoteBuild = Regex("build=(\\d+)").find(json.optString("body", ""))
                        ?.groupValues?.get(1)?.toIntOrNull()
                }
                val need = if (remoteBuild != null) {
                    remoteBuild!! > BuildConfig.BUILD_NUMBER
                } else {
                    val installedAt = packageManager.getPackageInfo(packageName, 0).lastUpdateTime
                    assetTime > 0L && assetTime > (installedAt + 300_000L)
                }
                apkUrl = url
                if (!need) cleanupUpdateFiles()
                runOnUiThread {
                    if (!need) updateFailed = false
                    if (need != isUpdateRequired) {
                        isUpdateRequired = need
                        if (need) statusText = if (ar()) "تم العثور على تحديث، جارٍ التجهيز..." else "Update found, preparing..."
                        build(scroll?.scrollY ?: 0)
                    }
                    if (need && !autoTried) {
                        autoTried = true
                        startUpdateFlow()
                    }
                }
            } catch (e: Exception) {
            } finally {
                runOnUiThread { onUpdateCheckFinished() }
            }
        }
    }

    private fun startUpdateFlow() {
        if (isDownloading) return
        if (!packageManager.canRequestPackageInstalls()) {
            pendingUpdate = true
            Toast.makeText(
                this,
                if (ar()) "فعّل إذن تثبيت التطبيقات لهذا التطبيق ثم ارجع" else "Allow Install unknown apps for this app, then come back",
                Toast.LENGTH_LONG
            ).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        pendingUpdate = false
        awaitingInstall = false
        pendingInstallUri = null
        cancelManualDownload()
        if (updateFailed) {
            updateFailed = false
            build(scroll?.scrollY ?: 0)
        }
        isDownloading = true
        setStatus(if (ar()) "جارٍ تنزيل التحديث... 0%" else "Downloading update... 0%")
        val links = listOfNotNull(apkUrl, FALLBACK_APK).distinct()
        thread {
            val out = File(cacheDir, "update.apk")
            val tmp = File(cacheDir, "update.apk.part")
            var ok = false
            var lastError = ""
            loop@ for (link in links) {
                for (attempt in 1..2) {
                    try {
                        if (tmp.exists()) tmp.delete()
                        download(link, tmp)
                        ok = true
                        break@loop
                    } catch (e: Exception) {
                        lastError = e.message ?: "error"
                        Thread.sleep(1500)
                    }
                }
            }
            if (!ok) {
                markFailed(
                    if (ar()) "فشل التنزيل ($lastError). اضغط إعادة المحاولة أو نزّل يدوياً"
                    else "Download failed ($lastError). Tap Retry or download manually"
                )
                return@thread
            }
            if (out.exists()) out.delete()
            if (!tmp.renameTo(out)) {
                markFailed(if (ar()) "تعذر حفظ ملف التحديث" else "Could not save the update file")
                return@thread
            }
            runOnUiThread {
                isDownloading = false
                // فتح شاشة تثبيت النظام مباشرة (نفس مسار تثبيت الملفات المنزَّلة الذي يتجاوز تحذير Play Protect بنجاح)
                openInstaller(Uri.parse("content://$packageName.apkprovider/update.apk"), false)
            }
        }
    }

    private fun download(link: String, tmp: File) {
        val conn = (URL(link).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PoolAimApp")
            connectTimeout = 15000
            readTimeout = 30000
        }
        try {
            if (conn.responseCode != 200) throw Exception("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            var done = 0L
            var lastPct = -1
            conn.inputStream.use { input ->
                tmp.outputStream().use { os ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        os.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                setStatus(if (ar()) "جارٍ تنزيل التحديث... $pct%" else "Downloading update... $pct%")
                            }
                        }
                    }
                }
            }
            if (total > 0 && tmp.length() != total) throw Exception("incomplete")
            if (tmp.length() < 100_000L) throw Exception("file too small")
            tmp.inputStream().use { ins ->
                val head = ByteArray(2)
                if (ins.read(head) != 2 || head[0] != 'P'.code.toByte() || head[1] != 'K'.code.toByte()) {
                    throw Exception("not an APK")
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun styled(label: String, bg: Int, fg: Int, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            setTextColor(fg)
            background = GradientDrawable().apply {
                setColor(bg)
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), gold)
            }
            setOnClickListener { onClick() }
        }

    private fun smallBtn(label: String, bg: Int, fg: Int, onClick: () -> Unit): Button =
        styled(label, bg, fg, onClick).apply {
            textSize = 13f
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }

    private fun label(t: String, sp: Float, col: Int, bold: Boolean = false, center: Boolean = false) =
        TextView(this).apply {
            text = t; textSize = sp; setTextColor(col)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            if (center) gravity = Gravity.CENTER
        }

    private fun launchOverlay() {
        // وضع واحد فقط في نفس الوقت: تشغيل الأداة اليدوية يوقف شيتو
        ChetoService.stop(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        startForegroundService(Intent(this, OverlayService::class.java))
    }

    private fun openPrivacyPolicy() =
        openLink(AppConfig.privacyUrl(ar()), "تعذر فتح سياسة الخصوصية", "Could not open the privacy policy")

    /** يفتح رابطاً خارجياً (الموقع الرسمي أو قناة التليجرام) في المتصفح أو التطبيق المناسب. */
    private fun openLink(url: String, failAr: String, failEn: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (e: Exception) {
            Toast.makeText(this, if (ar()) failAr else failEn, Toast.LENGTH_LONG).show()
        }
    }

    private fun openWebsite() = openLink(AppConfig.WEBSITE_URL, "تعذر فتح الموقع", "Could not open the website")

    private fun openTelegramChannel() =
        openLink(AppConfig.TELEGRAM_CHANNEL_URL, "تعذر فتح قناة التليجرام", "Could not open the Telegram channel")

    private fun helpCard(onTop: () -> Unit): LinearLayout {
        val isAr = Lang.isAr(this)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(16), dp(14), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF12894B.toInt(), 0xFF05301B.toInt())
            ).apply {
                cornerRadius = dp(20).toFloat()
                setStroke(dp(2), gold)
            }
        }
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val soft = Color.argb(235, 230, 240, 235)

        card.addView(label(if (isAr) "كيف تثبت التطبيق وكيف تلعب" else "How to install & play", 22f, Color.WHITE, true, true),
            LinearLayout.LayoutParams(match, wrap))

        card.addView(label(if (isAr) "أولاً: تثبيت التطبيق" else "Step 1: Install the app", 16f, gold, true, true),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(16) })
        val installText = if (isAr) {
            "١) افتح ملف APK واسمح للهاتف بالتثبيت من هذا المصدر إذا طلب ذلك.\n" +
            "٢) في أول تشغيل لأي وضع ينقلك التطبيق إلى إعدادات «الظهور فوق التطبيقات». فعّل الإذن ثم ارجع للتطبيق.\n" +
            "٣) عند صدور تحديث يظهر كرت التحديث ويبدأ التنزيل تلقائياً ثم تُفتح نافذة التثبيت. اضغط «تحديث»، وإذا ظهر تحذير Play Protect فاختر «التثبيت على أي حال»."
        } else {
            "1) Open the APK and allow installing from this source if asked.\n" +
            "2) The first time you start either mode, the app opens the 'Display over other apps' settings. Enable it and come back.\n" +
            "3) When an update is released, the update card appears, the download starts automatically, then the install window opens. Tap Update, and if a Play Protect warning appears choose Install anyway."
        }
        card.addView(label(installText, 13f, soft, false, false),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })

        // ===== التنبؤ التلقائي «شيتو» أولاً، ثم التصويب اليدوي =====
        card.addView(label(if (isAr) "ثانياً: التنبؤ التلقائي «شيتو»" else "Step 2: Auto prediction (Cheto)", 16f, gold, true, true),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(20) })
        card.addView(label(if (isAr) "متاح مع «احترافي»" else "Included with Pro", 12f, Color.WHITE, true, true),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(4) })
        val chetoText = if (isAr) {
            "١) من قسم «الألعاب المدعومة بالتنبؤ التلقائي» في الرئيسية اضغط أيقونة لعبتك. الرقم على الأيقونة هو إصدار اللعبة عندك: بنفسجي = مدعوم، أحمر = غير مدعوم بعد.\n" +
            "٢) اسمح بتسجيل الشاشة واضغط «ابدأ الآن». شيتو يرى الطاولة فقط، ولا يُحفظ ولا يُرسل أي شيء. بعدها تُفتح اللعبة تلقائياً.\n" +
            "٣) في أول مرة تظهر قائمة شيتو: عُدّ خانات «قوة الضربة» المضاءة أمام عصاك في قائمة العصيان داخل اللعبة (الخضراء + البنفسجي)، واختر الرقم نفسه بزرّي − و +. أو اختر «تلقائي» وافتح قائمة العصيان مرة، فيقرأ العصا المستخدمة وحده. خانات العصا نفسها تختلف بين اللعب بلا إنترنت وبحسابك: عند الانتقال بينهما عُدّها (أو افتح القائمة) من جديد.\n" +
            "٤) صوّب كالمعتاد، وشيتو يرسم مسار الكرة البيضاء والكرة المستهدفة والارتدادات تلقائياً حسب قوة السحب.\n" +
            "٥) اضغط أيقونة شيتو العائمة لفتح القائمة. بجانبها عمود أيقونات: الأولى للخطوط وقوة العصا واقتراح التصويب، والثانية للتسديد التلقائي والدخول التلقائي للطاولات، والحمراء لإيقاف شيتو، و✕ لإغلاق القائمة. اسحب داخلها بإصبعك لأعلى ولأسفل لبقية الخيارات، ولا تُرسم الخطوط وهي مفتوحة. ويمكنك سحب الأيقونة لأي مكان.\n" +
            "٦) «اقتراح»: شغّله من القائمة فيعمل فوراً. في كل دور يختار شيتو أفضل ضربة من كراتك أنت فقط، ويرسمها، ويضع إطاراً أخضر حول الجيب وعلامتين خضراوين بجانب شريط القوة. أدر العصا مع السهم: عند الاتجاه الصحيح يهتز الهاتف ويمتلئ الجيب بالأخضر، ثم اسحب القوة إلى العلامتين واترك.\n" +
            "٧) الاقتراح يعرف قواعد الطاولة وحده: 8 كرات، و9 كرات (يلمس أصغر كرة أولاً)، وطاولات اختيار الجيب، وطاولات الارتداد الإلزامي. في طاولات اختيار الجيب يظهر لك الجيب قبل أن تختار: اضغط في اللعبة على الجيب ذي الإطار البرتقالي، فيصبح أخضر، ثم سدد.\n" +
            "٨) «تسديد تلقائي» (اختياري): يعمل على طاولات التدريب فقط (وحدك، أو «اللاعب الأول / اللاعب الثاني»، أو طاولة لا يظهر أعلاها خصم). يحتاج إذناً يُفعَّل مرة واحدة: اضغط زره في القائمة مرتين فتفتح صفحة الإذن. بعد تفعيله تظهر أيقونة ▶ أسفل يمين الشاشة. اضغطها فيختار شيتو الجيب إن طُلب، ويدير العصا ويسحبها ويسدد بنفسه دوراً بعد دور. إن لمست الشاشة يترك لك العصا لحظة ثم يكمل، واضغط ⏸ لإيقافه. ومن القائمة اختر سرعته: عادي أو سريع. بعض الهواتف توقف إذنه وحدها: من الإعدادات ← الأذونات ← «التشغيل التلقائي» اسمح به مرة واحدة فلا يتكرر. في المباريات أنت من يصوّب ويسحب دائماً.\n" +
            "٩) «الدخول التلقائي للطاولات»: شغّله من القائمة، واختر «1 ضد 1» والطاولة بجائزتها المكتوبة على لوحتها، أو «9 كرات» والطاولة ورسوم الدخول، ثم أقصى نسبة من رصيدك وبقية الإعدادات. يظهر مفتاح صغير ملتصق بأعلى أيقونة ▶ ويتحرك معها: اضغطه فيصير أصفر ويبدأ، واضغطه مرة أخرى فينطفئ ويتوقف. يبحث عن الطاولة يميناً ويساراً، ويقرأ رصيدك قبل كل دخول، وبعد المباراة يعود ويدخل التالية، ولا يلمس الشاشة أثناء البحث عن خصم ولا أثناء المباراة. يستخدم إذن «تسديد تلقائي» نفسه. إن ظهرت نافذة موافقة أو شاشة لا يعرف زرها يظهر شريط بنفسجي: اضغطه ثم المس الزر مرة واحدة فيحفظه. لا تعلّمه زر شراء أو اشتراك. وإن فتحت اللعبة إعلاناً بين المباريات ينتظر زر إغلاقه أو تخطيه ويضغطه وحده ثم يكمل، ولا يضغط الإعلان نفسه."
        } else {
            "1) In \"Auto-Prediction Games\" on the home screen, tap your game's icon. The number on the icon is your game version: purple = supported, red = not supported yet.\n" +
            "2) Allow screen capture and tap Start now. Cheto only looks at the table; nothing is saved or sent. The game then opens automatically.\n" +
            "3) The first time, the Cheto menu appears: count the lit Force bars of your cue in the game's cue list (green + purple) and set the same number with − and +. Or choose Auto and open the cue list once, and it reads the cue in use by itself. The same cue has different bars offline and on your account: count them (or open the list) again when you switch.\n" +
            "4) Aim as usual, and Cheto draws the cue ball path, the target ball path and the bounces automatically from how far you pull.\n" +
            "5) Tap the floating Cheto icon to open its menu. Beside it is a column of icons: the first for lines, cue power and shot suggestion, the second for auto shot and auto table entry, the red one stops Cheto and ✕ closes the menu. Drag inside it with your finger to see the rest; the lines are not drawn while it is open. You can drag the icon anywhere.\n" +
            "6) \"Suggest\": turn it on in the menu and it works right away. Every turn Cheto picks the best shot among your own balls only, draws it, puts a green ring around the pocket and two green marks beside the power bar. Turn the cue the way the arrow points: at the right direction the phone vibrates and the pocket fills green, then pull to the marks and release.\n" +
            "7) The suggestion knows the table's rules by itself: 8-ball, 9-ball (lowest ball first), call-pocket tables and bank-shot tables. On call-pocket tables the pocket is shown before you choose: tap the pocket with the orange ring in the game, it turns green, then shoot.\n" +
            "8) \"Auto shot\" (optional): works on practice tables only (alone, \"Player 1 / Player 2\", or a table with no opponent shown at the top). It needs a permission, allowed once: tap its button in the menu twice to open the permission page. Once allowed, a ▶ icon appears at the bottom right. Tap it, and Cheto chooses the pocket if asked, turns the cue, pulls it and shoots by itself, turn after turn. If you touch the screen it leaves the cue to you for a moment, then goes on; tap ⏸ to stop it. Choose its speed in the menu: normal or fast. Some phones stop its permission by themselves: allow \"Autostart\" once in Settings > Permissions. In matches you always aim and shoot yourself.\n" +
            "9) \"Auto table entry\": turn it on in the menu, choose \"1 on 1\" and the table by the prize written on it, or \"9 ball\" with the table and the entry fee, then the highest percent of your balance and the other settings. A small switch appears attached above the ▶ icon and moves with it: tap it and it turns yellow and starts; tap it again and it goes dim and stops. It looks for the table left and right, reads your balance before every entry, goes back after a match and enters the next one, and never touches the screen while searching or during a match. It uses the same \"Auto shot\" permission. If an approval window or a screen with an unknown button appears, a purple strip shows: tap it, then tap the button once, and it remembers it. Never teach it a purchase or subscription button. If the game opens an ad between matches, it waits for the ad's close or skip button, taps it and carries on. It never taps the ad itself."
        }
        card.addView(label(chetoText, 13f, soft, false, false),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(8) })

        card.addView(label(if (isAr) "ثالثاً: التصويب اليدوي" else "Step 3: Manual Aim", 16f, gold, true, true),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(22) })
        card.addView(label(T("help_steps"), 13f, soft, false, true),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(8) })

        val items = listOf(
            Triple("h_rect", "rect", "d_rect"),
            Triple("h_touch", "touch", "d_touch"),
            Triple("h_single", "single", "d_single"),
            Triple("h_bank", "bank", "d_bank"),
            Triple("h_pockets", "pockets", "d_pockets"),
            Triple("h_ghost", "ghost", "d_ghost")
        )
        for ((name, kind, desc) in items) {
            card.addView(label(T(name), 16f, gold, true, true),
                LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(16) })
            card.addView(HowToDiagram(this, kind),
                LinearLayout.LayoutParams(match, dp(170)).apply { topMargin = dp(6) })
            card.addView(label(T(desc), 13f, soft, false, true),
                LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
        }
        // ===== زر القوة: الوضع الاحترافي =====
        fun fh(k: String) = ForceHelp.t(this, k)
        card.addView(label(fh("title"), 18f, gold, true, true),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(26) })
        card.addView(label(fh("intro"), 13f, soft, false, false),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(8) })
        for ((sec, diagram) in listOf("cue" to "cue", "pull" to "pull", "path" to "path")) {
            card.addView(label(fh(sec + "_title"), 15f, gold, true, false),
                LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(16) })
            card.addView(ForceDiagram(this, diagram),
                LinearLayout.LayoutParams(match, dp(if (diagram == "pull") 190 else 170)).apply { topMargin = dp(6) })
            card.addView(label(fh(sec), 13f, soft, false, false),
                LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
        }
        for (sec in listOf("steps", "tips")) {
            card.addView(label(fh(sec + "_title"), 15f, gold, true, false),
                LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(16) })
            card.addView(label(fh(sec), 13f, soft, false, false),
                LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(6) })
        }

        card.addView(label(if (isAr) "ملاحظة: يعمل وضع واحد فقط في نفس الوقت، فتشغيل التنبؤ التلقائي يوقف التصويب اليدوي والعكس."
            else "Note: only one mode runs at a time. Starting auto prediction stops Manual Aim, and the other way round.",
            12f, Color.WHITE, false, true),
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(20) })
        card.addView(styled(T("back_top"), 0xFF0B0B0B.toInt(), gold) { onTop() },
            LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(18) })
        return card
    }

    private fun openWhatsApp() {
        val uri = Uri.parse("https://wa.me/201093532277")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp"))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (e2: Exception) {
                Toast.makeText(
                    this,
                    if (Lang.isAr(this)) "تعذر فتح واتساب" else "Could not open WhatsApp",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun switchLang(ar: Boolean) {
        val y = scroll?.scrollY ?: 0
        Lang.set(this, ar)
        build(y)
    }

    // ===== الواجهة الرئيسية بأسلوب Snake: شريط علوي + محتوى + زر اشتراك + شريط سفلي =====
    private var currentTab = "home"
    private var idChip: TextView? = null
    private var subscribeBtn: TextView? = null
    private val deviceListener: (DeviceState) -> Unit = { s -> applyDeviceState(s) }

    // ===== تنبيهات الشاشة الرئيسية: قرب انتهاء الاشتراك + إعلانات المطوّر =====
    private var noticeBox: LinearLayout? = null
    private var noticeSig = ""

    private fun uiPrefs() = getSharedPreferences(Lang.PREFS, MODE_PRIVATE)

    private fun renderNotices(s: DeviceState) {
        val box = noticeBox ?: return
        val isAr = ar()
        val now = s.serverNow()
        val today = now / 86_400_000L
        val left = if (s.isActive && s.hasOwnSubscription(now)) s.remainingMs(now) else 0L
        val warnDays = if (left > 0L) s.daysLeft(now) else 0
        val showWarn = warnDays in 1..AppConfig.EXPIRY_WARN_DAYS &&
            uiPrefs().getLong("expiry_hidden_day", -1L) != today
        val showAnn = s.annId > 0L && s.annTitle.isNotBlank() &&
            uiPrefs().getLong("ann_dismissed", 0L) != s.annId
        val sig = "$isAr|$showWarn|$warnDays|${left < 86_400_000L}|$showAnn|${s.annId}|${s.annTitle.hashCode()}|${s.annBody.hashCode()}"
        if (sig == noticeSig) return
        noticeSig = sig
        box.removeAllViews()

        if (showWarn) {
            val title = if (isAr) "اشتراكك على وشك الانتهاء" else "Your subscription is ending soon"
            val arDays = when (warnDays) { 1 -> "يوم واحد"; 2 -> "يومان"; else -> "$warnDays أيام" }
            val body = when {
                left < 86_400_000L -> if (isAr) "ينتهي اشتراك «احترافي» خلال أقل من يوم. جدّده الآن حتى لا تتوقف الميزات."
                    else "Your Pro subscription ends in less than a day. Renew now to keep the features."
                isAr -> "يتبقى $arDays على انتهاء اشتراك «احترافي». جدّده الآن حتى لا تتوقف الميزات."
                else -> "$warnDays days left on your Pro subscription. Renew now to keep the features."
            }
            box.addView(noticeCard(HomeTheme.GOLD, title, body,
                if (isAr) "تجديد الاشتراك" else "Renew",
                { ProfileUi.showSubscribe(this) },
                {
                    uiPrefs().edit().putLong("expiry_hidden_day", today).apply()
                    noticeSig = ""
                    renderNotices(DeviceRepository.state ?: s)
                }), noticeLp())
        }
        if (showAnn) {
            val id = s.annId
            box.addView(noticeCard(HomeTheme.BLUE, s.annTitle, s.annBody, null, null) {
                uiPrefs().edit().putLong("ann_dismissed", id).apply()
                noticeSig = ""
                renderNotices(DeviceRepository.state ?: s)
            }, noticeLp())
        }
        box.visibility = if (box.childCount > 0) View.VISIBLE else View.GONE
    }

    private fun noticeLp() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(10) }

    private fun noticeCard(
        accent: Int, title: String, body: String,
        action: String?, onAction: (() -> Unit)?, onClose: () -> Unit
    ): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = roundBg(HomeTheme.SURFACE, 14, 1, accent)
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(View(this).apply { background = roundBg(accent, 5) },
            LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) })
        head.addView(TextView(this).apply {
            text = title; textSize = 15f; setTextColor(HomeTheme.TEXT); typeface = Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(TextView(this).apply {
            text = "\u2715"; textSize = 16f; setTextColor(HomeTheme.MUTED); gravity = Gravity.CENTER
            contentDescription = if (ar()) "إغلاق" else "Close"
            setOnClickListener { onClose() }
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        card.addView(head)
        if (body.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = body; textSize = 13f; setTextColor(HomeTheme.MUTED)
                setLineSpacing(0f, 1.15f)
                Linkify.addLinks(this, Linkify.WEB_URLS)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            })
        }
        if (action != null && onAction != null) {
            card.addView(TextView(this).apply {
                text = action; textSize = 14f; setTextColor(0xFF111111.toInt()); typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = roundBg(accent, 10)
                setOnClickListener { onAction() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            })
        }
        return card
    }

    private fun applyDeviceState(s: DeviceState) {
        renderNotices(s)
        renderGames()
        idChip?.text = s.shownId()
        subscribeBtn?.text = if (s.isFreeForAllOnly()) {
            if (ar()) "احترافي مفعّل للجميع" else "Pro free for all"
        } else if (s.isPremium) {
            if (ar()) "VIP مفعّل" else "VIP Active"
        } else {
            if (ar()) "احصل على اشتراك" else "Get Subscription"
        }
    }

    private fun roundBg(color: Int, r: Int, stroke: Int = 0, strokeColor: Int = 0) =
        GradientDrawable().apply {
            setColor(color); cornerRadius = dp(r).toFloat()
            if (stroke > 0) setStroke(dp(stroke), strokeColor)
        }

    private fun iconButton(kind: String, tint: Int, onClick: () -> Unit): FrameLayout =
        FrameLayout(this).apply {
            background = roundBg(HomeTheme.TILE, 12)
            addView(IconView(this@MainActivity, kind, tint), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            setOnClickListener { onClick() }
        }

    private fun topBar(): LinearLayout {
        val s = DeviceRepository.init(this)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundBg(HomeTheme.SURFACE, 16)
        }
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(8), dp(6), dp(12), dp(6))
            background = roundBg(HomeTheme.TILE, 12)
            setOnClickListener { ProfileUi.showProfile(this@MainActivity) }
        }
        chip.addView(IconView(this, "user", HomeTheme.TEXT), LinearLayout.LayoutParams(dp(20), dp(20)))
        val idText = TextView(this).apply {
            text = s.shownId(); textSize = 15f; setTextColor(HomeTheme.GOLD); letterSpacing = 0.08f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(8), 0, 0, 0)
        }
        idChip = idText
        chip.addView(idText)
        bar.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(iconButton("send", HomeTheme.TEXT) {
            if (AppConfig.isTelegramConfigured()) ProfileUi.openTelegram(this, null) else ProfileUi.openWhatsApp(this, null)
        }, LinearLayout.LayoutParams(dp(38), dp(38)))
        bar.addView(iconButton("gear", HomeTheme.TEXT) { selectTab("settings") },
            LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginStart = dp(8) })
        return bar
    }

    private fun tile(kind: String, title: String, locked: Boolean, onClick: () -> Unit): LinearLayout {
        val t = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(8), dp(6), dp(10))
            background = roundBg(HomeTheme.TILE, 16)
            setOnClickListener { onClick() }
        }
        val art = FrameLayout(this).apply { background = roundBg(0xFF31313A.toInt(), 14) }
        art.addView(IconView(this, kind, HomeTheme.TEXT), FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
        if (locked) {
            art.addView(IconView(this, "lock"), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(4); marginEnd = dp(4)
            })
        }
        t.addView(art, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(86)))
        t.addView(TextView(this).apply {
            text = title; textSize = 12f; setTextColor(HomeTheme.TEXT)
            gravity = Gravity.CENTER; maxLines = 2
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        return t
    }

    // ---------- زر اللعبة (الألعاب المدعومة) ----------

    /** تحديث دوري لقائمة الإصدارات أثناء ظهور الشاشة الرئيسية، فيصل تعديل المدير خلال ثوانٍ */
    private val gamesTicker = object : Runnable {
        override fun run() {
            if (gamesBox != null && resumed) {
                GameLauncher.refresh(this@MainActivity) { changed -> if (changed) runOnUiThread { renderGames() } }
            }
            gamesHandler.postDelayed(this, 20_000L)
        }
    }
    private val gamesHandler = Handler(Looper.getMainLooper())

    private fun renderGames() {
        val box = gamesBox ?: return
        val st = GameLauncher.status(this, DeviceRepository.state, isUpdateRequired)
        box.removeAllViews()
        box.addView(tileGrid(listOf(gameTile(st))))
    }

    private fun gameTile(st: GameLauncher.Status): LinearLayout {
        val ready = st.state == GameLauncher.State.READY
        val t = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(8), dp(6), dp(10))
            background = roundBg(HomeTheme.TILE, 16)
            setOnClickListener { onGamePressed() }
            contentDescription = GameLauncher.GAME_NAME
        }
        val art = FrameLayout(this).apply {
            background = roundBg(0xFF31313A.toInt(), 14)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, dp(14).toFloat()) }
            }
            clipToOutline = true
        }
        val icon = st.icon
        if (icon != null) {
            art.addView(ImageView(this).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.CENTER_CROP
                if (!ready) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                if (!ready) alpha = 0.75f
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        } else {
            art.addView(IconView(this, "ball8"), FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
        }
        when (st.state) {
            GameLauncher.State.NOT_INSTALLED, GameLauncher.State.NO_CONFIG, GameLauncher.State.DISABLED, GameLauncher.State.UNSUPPORTED ->
                art.addView(IconView(this, "warn"), FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER))
            GameLauncher.State.NO_SUBSCRIPTION, GameLauncher.State.SUSPENDED, GameLauncher.State.UPDATE_REQUIRED ->
                art.addView(IconView(this, "lock"), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(4); marginEnd = dp(4)
                })
            GameLauncher.State.READY -> {}
        }
        val v = st.installedVersion
        if (!v.isNullOrBlank()) {
            val bad = st.state == GameLauncher.State.UNSUPPORTED
            art.addView(TextView(this).apply {
                text = v; textSize = 11f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER; maxLines = 1
                setPadding(dp(8), dp(2), dp(8), dp(2))
                background = roundBg(if (bad) HomeTheme.RED else HomeTheme.PURPLE, 10)
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(5) })
        }
        t.addView(art, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(86)))
        t.addView(TextView(this).apply {
            text = GameLauncher.GAME_NAME; textSize = 12f; setTextColor(HomeTheme.TEXT)
            gravity = Gravity.CENTER; maxLines = 2
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        return t
    }

    private var gameCheckPending = false

    private fun onGamePressed() {
        if (GameLauncher.isStale(this) && !gameCheckPending) {
            // نتأكد من آخر قائمة إصدارات قبل القرار، ثم نكمل تلقائياً (بدون انتظار إن كان الخادم بطيئاً)
            gameCheckPending = true
            var done = false
            val finish = Runnable {
                if (done) return@Runnable
                done = true
                gameCheckPending = false
                renderGames()
                onGamePressedNow()
            }
            GameLauncher.refresh(this, force = true) { runOnUiThread(finish) }
            gamesHandler.postDelayed(finish, 2_000L)
            return
        }
        onGamePressedNow()
    }

    private fun onGamePressedNow() {
        val isAr = ar()
        val st = GameLauncher.status(this, DeviceRepository.state, isUpdateRequired)
        fun toast(a: String, e: String) = Toast.makeText(this, if (isAr) a else e, Toast.LENGTH_LONG).show()
        when (st.state) {
            GameLauncher.State.NOT_INSTALLED -> {
                toast("ثبّت لعبة 8 Ball Pool أولاً", "Install 8 Ball Pool first")
                GameLauncher.openStore(this)
            }
            GameLauncher.State.NO_CONFIG -> {
                toast("تحقق من اتصالك بالإنترنت ثم حاول مرة أخرى", "Check your internet connection and try again")
                GameLauncher.refresh(this, force = true) { runOnUiThread { renderGames() } }
            }
            GameLauncher.State.DISABLED ->
                toast("اللعبة متوقفة مؤقتاً لتحديث الدعم. تابع قناة التليجرام للتحديثات",
                    "This game is paused while support is updated. Follow the Telegram channel for news")
            GameLauncher.State.UNSUPPORTED ->
                toast("إصدار اللعبة عندك (${st.installedVersion}) غير مدعوم حالياً. سيُدعم قريباً، تابع قناة التليجرام",
                    "Your game version (${st.installedVersion}) isn't supported yet. Support is coming soon — follow the Telegram channel")
            GameLauncher.State.UPDATE_REQUIRED ->
                toast("جارٍ تحديث التطبيق، انتظر اكتمال التثبيت", "Updating, please wait for the install to finish")
            GameLauncher.State.SUSPENDED ->
                toast("هذا الجهاز موقوف. تواصل مع المطور", "This device is suspended. Contact the developer")
            GameLauncher.State.NO_SUBSCRIPTION -> ProfileUi.showSubscribe(this)
            GameLauncher.State.READY -> {
                if (!Settings.canDrawOverlays(this)) {
                    pendingGame = true
                    Toast.makeText(this, T("grant_first"), Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    return
                }
                if (ChetoService.running) {
                    if (!GameLauncher.launchGame(this)) toast("تعذر فتح اللعبة", "Could not open the game")
                    return
                }
                requestCheto()
            }
        }
    }

    // ---------- شيتو: إذن تسجيل الشاشة ثم تشغيل الخدمة وفتح اللعبة ----------

    private val reqCheto = 4711

    private fun requestCheto() {
        val mpm = getSystemService(MediaProjectionManager::class.java)
        // أندرويد 14+: نطلب الشاشة كاملة مباشرة (بدل اختيار تطبيق واحد) لأن اللعبة لم تُفتح بعد
        val intent = if (Build.VERSION.SDK_INT >= 34) {
            mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            mpm.createScreenCaptureIntent()
        }
        Toast.makeText(this,
            if (ar()) "شيتو يحتاج إذن تسجيل الشاشة ليرى الطاولة فقط (لا يُحفظ ولا يُرسل أي شيء). اضغط «ابدأ الآن»"
            else "Cheto needs screen capture only to see the table (nothing is saved or sent). Tap Start now",
            Toast.LENGTH_LONG).show()
        try {
            startActivityForResult(intent, reqCheto)
        } catch (e: Exception) {
            Toast.makeText(this, if (ar()) "تعذر طلب إذن تسجيل الشاشة" else "Could not request screen capture", Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != reqCheto) return
        val isAr = ar()
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this,
                if (isAr) "لم يُسمح بتسجيل الشاشة، وشيتو يحتاجه ليرى الطاولة" else "Screen capture wasn't allowed; Cheto needs it to see the table",
                Toast.LENGTH_LONG).show()
            return
        }
        // وضع واحد فقط في نفس الوقت: نوقف أداة التصويب اليدوية
        stopService(Intent(this, OverlayService::class.java))
        val i = Intent(this, ChetoService::class.java)
            .putExtra(ChetoService.EXTRA_CODE, resultCode)
            .putExtra(ChetoService.EXTRA_DATA, data)
        try {
            startForegroundService(i)
        } catch (e: Exception) {
            Toast.makeText(this, if (isAr) "تعذر تشغيل شيتو" else "Could not start Cheto", Toast.LENGTH_LONG).show()
            return
        }
        if (!GameLauncher.launchGame(this)) {
            Toast.makeText(this, if (isAr) "تعذر فتح اللعبة" else "Could not open the game", Toast.LENGTH_LONG).show()
        }
    }

    private fun tileGrid(items: List<View>): LinearLayout {
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        items.chunked(3).forEachIndexed { i, rowItems ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in 0 until 3) {
                val v = rowItems.getOrNull(k) ?: View(this)
                row.addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (k > 0) marginStart = dp(10)
                })
            }
            grid.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                if (i > 0) topMargin = dp(10)
            })
        }
        return grid
    }

    private fun onStartPressed() {
        val isAr = ar()
        if (isUpdateRequired) {
            Toast.makeText(
                this,
                if (isAr) "جارٍ التحديث، انتظر اكتمال التثبيت" else "Updating, please wait for the install to finish",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val st = DeviceRepository.state
        if (st != null && !st.isActive) {
            Toast.makeText(this, if (isAr) "هذا الجهاز موقوف. تواصل مع المطور" else "This device is suspended. Contact the developer", Toast.LENGTH_LONG).show()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            pendingStart = true
            Toast.makeText(this, T("grant_first"), Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            launchOverlay()
        }
    }

    private fun sectionHeader(title: String, count: Int?): LinearLayout {
        val h = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = roundBg(HomeTheme.SURFACE, 12)
        }
        h.addView(TextView(this).apply { text = title; textSize = 13f; setTextColor(HomeTheme.TEXT); typeface = Typeface.DEFAULT_BOLD },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (count != null) h.addView(TextView(this).apply { text = count.toString(); textSize = 13f; setTextColor(HomeTheme.MUTED) })
        return h
    }

    private fun updateBox(isAr: Boolean): LinearLayout {
        val updateBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = roundBg(0xFF1E293B.toInt(), 14, 2, HomeTheme.BLUE)
        }
        updateBox.addView(label(
            if (isAr) "⚠️ يتوفر تحديث جديد للتطبيق!" else "⚠️ New update available!",
            16f, HomeTheme.BLUE, true, true
        ))
        val st = label(
            if (statusText.isNotEmpty()) statusText else if (isAr) "جارٍ التجهيز..." else "Preparing...",
            12f, Color.WHITE, false, true
        )
        statusView = st
        updateBox.addView(st, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })
        updateBox.addView(styled(
            if (isAr) "إعادة المحاولة / تحديث الآن 🚀" else "Retry / Update now 🚀",
            0xFF10B981.toInt(), Color.WHITE
        ) { startUpdateFlow() }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
        })
        if (updateFailed) {
            updateBox.addView(
                styled(if (isAr) "تنزيل وتثبيت يدوي" else "Download & install manually", 0xFF0B0B0B.toInt(), gold) { startManualDownload() },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            )
        }
        return updateBox
    }

    private fun settingsRow(kind: String, title: String, sub: String?, onClick: () -> Unit): LinearLayout {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = roundBg(HomeTheme.SURFACE, 14)
            setOnClickListener { onClick() }
        }
        r.addView(IconView(this, kind, HomeTheme.TEXT), LinearLayout.LayoutParams(dp(26), dp(26)))
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), 0) }
        t.addView(TextView(this).apply { text = title; textSize = 14f; setTextColor(HomeTheme.TEXT); typeface = Typeface.DEFAULT_BOLD })
        if (sub != null) t.addView(TextView(this).apply { text = sub; textSize = 12f; setTextColor(HomeTheme.MUTED) })
        r.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(TextView(this).apply { text = if (ar()) "‹" else "›"; textSize = 20f; setTextColor(HomeTheme.MUTED) })
        return r
    }

    private fun bottomNav(): LinearLayout {
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = roundBg(HomeTheme.SURFACE, 18)
        }
        val tabs = listOf("home" to "home", "help" to "book", "contact" to "chat", "settings" to "gear")
        for ((key, icon) in tabs) {
            val on = key == currentTab
            val cell = FrameLayout(this).apply {
                background = if (on) roundBg(HomeTheme.TILE, 14) else null
                setOnClickListener { selectTab(key) }
            }
            cell.addView(IconView(this, icon, if (on) HomeTheme.GOLD else HomeTheme.MUTED),
                FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            nav.addView(cell, LinearLayout.LayoutParams(0, dp(46), 1f))
        }
        return nav
    }

    private fun selectTab(tab: String) {
        if (tab == "contact") {
            ProfileUi.showSubscribe(this)
            return
        }
        if (tab == currentTab) {
            scroll?.smoothScrollTo(0, 0)
            return
        }
        currentTab = tab
        build(0)
    }

    // ===== شاشة البداية: اسم التطبيق في المنتصف ودائرة تدور أثناء فحص التحديث =====
    private var splashActive = false
    private var splashStartedAt = 0L
    private var updateCheckDone = false
    private val SPLASH_MIN_MS = 1200L
    private val SPLASH_MAX_MS = 6000L
    private val splashTimeout = Runnable { endSplash() }

    private fun showSplash() {
        splashActive = true
        splashStartedAt = System.currentTimeMillis()
        updateCheckDone = false
        val root = FrameLayout(this).apply { setBackgroundColor(HomeTheme.BG) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        col.addView(TextView(this).apply {
            text = AppConfig.APP_NAME; textSize = 28f; setTextColor(HomeTheme.TEXT)
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        col.addView(SpinnerView(this), LinearLayout.LayoutParams(dp(30), dp(30)).apply {
            topMargin = dp(18); gravity = Gravity.CENTER_HORIZONTAL
        })
        root.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        setContentView(root)
        ui.postDelayed(splashTimeout, SPLASH_MAX_MS)
    }

    private fun onUpdateCheckFinished() {
        updateCheckDone = true
        if (!splashActive) return
        val left = SPLASH_MIN_MS - (System.currentTimeMillis() - splashStartedAt)
        ui.removeCallbacks(splashTimeout)
        if (left > 0) ui.postDelayed(splashTimeout, left) else endSplash()
    }

    private fun endSplash() {
        if (!splashActive || isFinishing || isDestroyed) return
        splashActive = false
        ui.removeCallbacks(splashTimeout)
        build(0)
    }

    /** عند وجود تحديث: شاشة التحديث فقط قبل الدخول إلى الواجهة. */
    private fun buildUpdateOnly(isAr: Boolean) {
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(HomeTheme.BG)
            setPadding(dp(20), dp(28), dp(20), dp(20))
            layoutDirection = if (isAr) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }
        screen.addView(TextView(this).apply {
            text = AppConfig.APP_NAME; textSize = 28f; setTextColor(HomeTheme.TEXT)
            typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        screen.addView(updateBox(isAr), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(24)
        })
        setContentView(screen)
    }

    private fun build(restoreY: Int) {
        val isAr = isArSafe()
        if (splashActive) return
        gamesBox = null
        videoSlider?.release()
        videoSlider = null
        statusView = null
        noticeBox = null
        noticeSig = ""
        if (isUpdateRequired) {
            scroll = null
            idChip = null
            subscribeBtn = null
            buildUpdateOnly(isAr)
            return
        }

        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(HomeTheme.BG)
            setPadding(dp(12), dp(28), dp(12), dp(10))
            layoutDirection = if (isAr) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }
        screen.addView(topBar(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val sv = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
        scroll = sv
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(10), 0, dp(10)) }
        fun lp(top: Int = 10) = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(top) }

        when (currentTab) {
            "help" -> {
                content.addView(BannerView(this), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(300)))
                content.addView(helpCard { sv.smoothScrollTo(0, 0) }, lp(12))
            }
            "settings" -> {
                content.addView(sectionHeader(if (isAr) "الإعدادات" else "Settings", null), lp(0))
                content.addView(settingsRow("user", if (isAr) "الملف الشخصي" else "Profile",
                    "ID: " + DeviceRepository.init(this).shownId()) { ProfileUi.showProfile(this) }, lp())
                content.addView(settingsRow("lang", if (isAr) "اللغة" else "Language",
                    if (isAr) "العربية ← اضغط للتبديل إلى English" else "English → tap to switch to العربية") {
                    switchLang(!isAr)
                }, lp())
                val captureOn = CapturePrivacy.isEnabled(this)
                content.addView(settingsRow("lock", if (isAr) "الحماية" else "Protection",
                    if (captureOn) (if (isAr) "مفعّل • اضغط للإيقاف" else "On • tap to turn off")
                    else (if (isAr) "متوقف • اضغط للتفعيل" else "Off • tap to turn on")) {
                    val next = !CapturePrivacy.isEnabled(this)
                    CapturePrivacy.setEnabled(this, next)
                    Toast.makeText(this, T(if (next) "m_capture_on" else "m_capture_off"), Toast.LENGTH_SHORT).show()
                    build(scroll?.scrollY ?: 0)
                }, lp())
                content.addView(settingsRow("shield", if (isAr) "الأذونات" else "Permissions",
                    if (isAr) "الظهور فوق التطبيقات • تثبيت التطبيقات" else "Display over apps • Install unknown apps") {
                    ProfileUi.showPermissions(this)
                }, lp())
                content.addView(settingsRow("web", if (isAr) "الموقع الرسمي" else "Official website",
                    AppConfig.WEBSITE_URL.removePrefix("https://")) { openWebsite() }, lp())
                content.addView(settingsRow("telegram", if (isAr) "قناة التليجرام" else "Telegram channel",
                    "@" + AppConfig.TELEGRAM_CHANNEL_URL.substringAfterLast('/')) { openTelegramChannel() }, lp())
                content.addView(settingsRow("privacy", if (isAr) "سياسة الخصوصية" else "Privacy Policy", null) { openPrivacyPolicy() }, lp())
                content.addView(settingsRow("whatsapp", T("dev"), T("whatsapp")) { ProfileUi.openWhatsApp(this, null) }, lp())
                content.addView(settingsRow("exit", T("exit"), null) {
                    stopService(Intent(this, OverlayService::class.java))
                    ChetoService.stop(this)
                    finishAndRemoveTask()
                }, lp())
                content.addView(TextView(this).apply {
                    text = AppConfig.APP_NAME + " • " + (if (isAr) "الإصدار " else "Version ") + BuildConfig.VERSION_NAME
                    textSize = 12f; setTextColor(HomeTheme.MUTED); gravity = Gravity.CENTER
                }, lp(16))
            }
            else -> {
                val notices = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
                noticeBox = notices
                content.addView(notices, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                val slider = VideoSliderView(this)
                videoSlider = slider
                content.addView(slider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                if (isUpdateRequired) content.addView(updateBox(isAr), lp())
                // الألعاب المدعومة بالتنبؤ التلقائي (شيتو): زر اللعبة بأيقونتها وإصدارها
                content.addView(sectionHeader(if (isAr) "الألعاب المدعومة بالتنبؤ التلقائي (شيتو)" else "Auto-Prediction Games (Cheto)", 1), lp())
                val games = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                gamesBox = games
                content.addView(games, lp())
                renderGames()
                GameLauncher.refresh(this) { changed -> if (changed) runOnUiThread { renderGames() } }
                val tools = listOf(
                    tile(if (isUpdateRequired) "lock" else "play", if (isAr) "التصويب اليدوي" else "Manual Aim", isUpdateRequired) { onStartPressed() },
                    tile("stop", T("stop_overlay"), false) { stopService(Intent(this, OverlayService::class.java)); ChetoService.stop(this) },
                    tile("book", if (isAr) "كيف تثبت وتلعب" else "How to install & play", false) { selectTab("help") },
                    tile("user", if (isAr) "الملف الشخصي" else "Profile", false) { ProfileUi.showProfile(this) }
                )
                content.addView(sectionHeader(if (isAr) "أدوات التطبيق" else "App tools", tools.size), lp())
                content.addView(tileGrid(tools), lp())
            }
        }
        sv.addView(content)
        screen.addView(sv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val sub = TextView(this).apply {
            textSize = 15f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(13), dp(12), dp(13))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(HomeTheme.PURPLE, HomeTheme.PURPLE_DARK)).apply { cornerRadius = dp(12).toFloat() }
            setOnClickListener { ProfileUi.showSubscribe(this@MainActivity) }
        }
        subscribeBtn = sub
        screen.addView(sub, lp(8))
        screen.addView(bottomNav(), lp(8))

        applyDeviceState(DeviceRepository.init(this))
        setContentView(screen)
        if (restoreY > 0) sv.post { sv.scrollTo(0, restoreY) }
    }

    private fun isArSafe() = Lang.isAr(this)

    override fun onStart() {
        super.onStart()
        DeviceRepository.addListener(deviceListener)
        DeviceRepository.acquire(this, "activity")
    }

    override fun onStop() {
        super.onStop()
        DeviceRepository.release("activity")
        DeviceRepository.removeListener(deviceListener)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showSplash()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (pendingStart) {
            pendingStart = false
            if (!isUpdateRequired && Settings.canDrawOverlays(this)) {
                launchOverlay()
            }
        }
        if (pendingGame) {
            pendingGame = false
            if (Settings.canDrawOverlays(this)) onGamePressed()
        }
        // قد يكون المستخدم ثبّت اللعبة أو حدّثها أثناء غيابه
        renderGames()
        gamesHandler.removeCallbacks(gamesTicker)
        gamesHandler.post(gamesTicker)
        if (awaitingInstall) {
            // عدنا من شاشة التثبيت والنسخة الحالية ما زالت تعمل: التثبيت لم يكتمل (أُلغي أو حُظر)
            awaitingInstall = false
            markFailed(
                if (ar()) "لم يكتمل التثبيت. اضغط إعادة المحاولة، وإذا ظهر تحذير Play Protect فاختر «التثبيت على أي حال»"
                else "The install was not completed. Tap Retry, and if a Play Protect warning appears choose Install anyway"
            )
        }
        if (pendingUpdate && packageManager.canRequestPackageInstalls()) {
            pendingUpdate = false
            startUpdateFlow()
        }
        if (pendingManual && packageManager.canRequestPackageInstalls()) {
            pendingManual = false
            startManualDownload()
        }
        pendingInstallUri?.let { openInstaller(it, pendingInstallManual) }
        checkForUpdates()
        videoSlider?.resume()
    }

    override fun onPause() {
        gamesHandler.removeCallbacks(gamesTicker)
        super.onPause()
        resumed = false
        videoSlider?.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        ui.removeCallbacks(manualPoll)
        ui.removeCallbacks(splashTimeout)
        videoSlider?.release()
    }
}

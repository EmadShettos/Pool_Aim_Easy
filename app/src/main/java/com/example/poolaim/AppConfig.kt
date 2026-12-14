package com.example.poolaim

/**
 * ملف الثوابت: ضع هنا رابط Supabase ومفتاحه ووسائل التواصل الخاصة بك.
 * المفتاح المطلوب هو مفتاح anon / publishable فقط. لا تضع مفتاح service_role هنا أبداً.
 */
object AppConfig {
    // ===== Supabase =====
    // Supabase > Project Settings > API > Project URL
    const val SUPABASE_URL = "https://wnyzgcoakeoekgqcrubp.supabase.co"
    // Supabase > Project Settings > API Keys > Publishable key (sb_publishable_...)
    const val SUPABASE_ANON_KEY = "sb_publishable_RudAFTL3yw6vkTmjPzwlSg_PnKx0AwZ"

    // ===== وسائل التواصل =====
    // رقم الواتساب بالصيغة الدولية بدون + ولا مسافات
    const val WHATSAPP_NUMBER = "201093532277"
    // يوزر التليجرام بدون @ (الرابط: t.me/PoolAim_Easy)
    const val TELEGRAM_USERNAME = "PoolAim_Easy"
    // البريد الإلكتروني
    const val SUPPORT_EMAIL = "YOUR_EMAIL@example.com"

    // ===== الموقع الرسمي وقناة التليجرام =====
    const val WEBSITE_URL = "https://poolaimeasy.pages.dev"
    const val TELEGRAM_CHANNEL_URL = "https://t.me/PoolAimEasy"
    // بوت الشراء والدعم بدون @ (الرابط: t.me/PoolAimEasyBot)
    const val TELEGRAM_BOT_USERNAME = "PoolAimEasyBot"

    // سياسة الخصوصية: نفس النص المنشور في الموقع (مصدر واحد: POLICIES في website/public/index.html)
    fun privacyUrl(arabic: Boolean) = "$WEBSITE_URL/?lang=" + (if (arabic) "ar" else "en") + "#privacy"

    // ===== هوية التطبيق =====
    const val APP_NAME = "Pool Aim Easy"
    const val PLATFORM = "android"
    // ملح ثابت لتوليد معرّف الجهاز. لا تغيّره بعد النشر، وإلا تتغير معرّفات كل المستخدمين.
    const val DEVICE_ID_SALT = "PoolAimEasy::EmadShettos::v1"

    // ===== النبضة =====
    const val HEARTBEAT_INTERVAL_MS = 120_000L
    const val NETWORK_TIMEOUT_MS = 8_000

    // ===== التنبيهات =====
    // يظهر تنبيه قرب انتهاء الاشتراك عندما يتبقى هذا العدد من الأيام أو أقل
    const val EXPIRY_WARN_DAYS = 3

    fun isSupabaseConfigured(): Boolean =
        SUPABASE_URL.startsWith("https://") && !SUPABASE_URL.contains("YOUR_") &&
            SUPABASE_ANON_KEY.isNotBlank() && !SUPABASE_ANON_KEY.contains("YOUR_")

    fun isTelegramConfigured(): Boolean =
        TELEGRAM_USERNAME.isNotBlank() && !TELEGRAM_USERNAME.contains("YOUR_")

    fun isBotConfigured(): Boolean =
        TELEGRAM_BOT_USERNAME.isNotBlank() && !TELEGRAM_BOT_USERNAME.contains("YOUR_")

    /** بداية البوت: رقم الجهاز إن كان معروفاً (شراء مباشر على هذا الجهاز)، وإلا صفحة الشراء العادية. */
    fun botStartParam(publicId: Int): String = if (publicId in 100000..999999) "dev_$publicId" else "buy"

    fun isEmailConfigured(): Boolean =
        SUPPORT_EMAIL.contains("@") && !SUPPORT_EMAIL.contains("YOUR_")
}

package com.example.poolaim

import android.os.Handler
import android.os.Looper
import android.os.Message

/**
 * خطأ في مهمة واحدة يُهمل ولا يُسقط التطبيق كله. سقوط التطبيق يوقف معه خدمة «التسديد التلقائي»: يبقى إذنها «مفعّلاً» في الهاتف
 * وهي لا تعمل، ولا يعيدها كثير من الهواتف إلا بإطفاء الإذن وتشغيله.
 */
class SafeHandler(looper: Looper) : Handler(looper) {
    override fun dispatchMessage(msg: Message) {
        try { super.dispatchMessage(msg) } catch (e: Throwable) { android.util.Log.e("PoolAim", "task failed", e) }
    }
}

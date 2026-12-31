# ---------------------------------------------------------------------
# Pool Aim Easy - قواعد R8 لنسخة النشر
# ---------------------------------------------------------------------

# VideoSliderView يقرأ حقول R.raw بالانعكاس (R.raw::class.java.fields) ويرتّبها بأسمائها (v1, v2, ...)،
# لذلك يجب أن يبقى الصنف وأسماء حقوله كما هي، وإلا اختفت الفيديوهات أو تغيّر ترتيبها.
-keep class com.example.poolaim.R$raw { *; }

# تبقى أرقام الأسطر في تقارير الأعطال، مع إخفاء اسم الملف الأصلي.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# تشويش أقوى: نقل كل الأصناف المشوَّشة إلى حزمة واحدة.
-repackageclasses ''

# حذف رسائل التتبّع (debug/verbose/info) من نسخة النشر تلقائياً — احتياط للمستقبل:
# أي Log.d/v/i يُكتب لاحقاً لا يصل الملف المنشور، فلا يتسرّب منه تفصيل داخلي.
# تبقى رسائل الخطأ (Log.e/w) لأنها تُفيد في معرفة الأعطال. لا تضع عملاً ذا أثر جانبي داخل وسيط Log.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}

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

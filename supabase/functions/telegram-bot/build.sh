#!/bin/bash
# يبني ملف النشر الواحد للبوت من الملفات المصدرية (index.ts + lib/*.js) بدون أي تغيير في المنطق:
# يدمجها في ملف واحد ويزيل التعليقات والمسافات حتى يكون الرفع إلى Supabase أصغر.
# الاستخدام: bash supabase/functions/telegram-bot/build.sh  → dist/index.js
# ثم يُنشر dist/index.js كدالة telegram-bot بنقطة دخول index.js و verify_jwt = false.
set -euo pipefail
cd "$(dirname "$0")"
npx --yes esbuild@0.28.2 index.ts --bundle --format=esm --platform=neutral --target=es2022 \
  --charset=utf8 --legal-comments=none --minify --line-limit=400 --outfile=dist/index.js
echo "built: $(pwd)/dist/index.js"

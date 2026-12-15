// نصوص البوت (HTML). نصوص العملاء بالعربية والإنجليزية، ونصوص المدير بالعربية.
// كل ما يأتي من المستخدم يُمرَّر عبر esc() قبل إدراجه.

export const esc = (s) =>
  String(s ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");

// المبلغ المدفوع كما يُعرض (النجوم بأيقونتها)
export const payTxt = (o) =>
  o.pay_currency === "XTR" ? `${Number(o.pay_amount)} ⭐` : `${esc(o.pay_amount)} ${esc(o.pay_currency)}`;

// ============================== العربية ==============================
const AR = {
  choose_lang: "🌐 اختر اللغة / Choose your language",
  welcome: (name) =>
    `👋 أهلاً <b>${esc(name)}</b>!\n\nمرحباً بك في البوت الرسمي لتطبيق <b>Pool Aim Easy</b> 🎱\nخطوط تصويب دقيقة لـ 8 Ball Pool على أندرويد.\n\nمن هنا تشتري اشتراكك وتستلمه فوراً، وتتابع حالته، وتحمّل التطبيق، وتتواصل معنا.\n\nاختر من القائمة:`,
  menu: "📋 القائمة الرئيسية — اختر ما تريد:",
  btn_buy: "🛒 شراء اشتراك",
  btn_prices: "💰 الأسعار",
  btn_faq: "❓ الأسئلة الشائعة",
  btn_status: "🔎 حالة اشتراكي",
  btn_orders: "🧾 طلباتي",
  btn_download: "📥 تحميل التطبيق",
  btn_guide: "📖 طريقة التفعيل",
  btn_support: "💬 الدعم الفني",
  btn_channel: "📢 القناة الرسمية",
  btn_lang: "🌐 English",
  btn_admin: "👑 لوحة المدير",
  btn_back: "⬅️ رجوع",
  btn_home: "🏠 القائمة الرئيسية",
  btn_cancel: "❌ إلغاء",
  btn_methods: "💳 طرق الدفع",

  // ---------- الشراء ----------
  plans_title: (disc) =>
    `🛒 <b>اختر الباقة</b>\n\nكل باقة تأتي مع أيام هدية مجانية 🎁${disc ? `\n✅ كود الخصم <b>${esc(disc.code)}</b> مُطبّق (خصم ${disc.pct}%)` : ""}`,
  plans_dev: (id) => `📱 سيُفعَّل الاشتراك مباشرة على جهازك <b>${esc(id)}</b> بعد الدفع.`,
  dev_link_unknown: "❌ لم نجد جهازك بعد. افتح التطبيق مرة واحدة وهو متصل بالإنترنت، ثم اضغط زر «اشترِ عبر البوت» مرة أخرى.",
  plan_label: { day: "يوم", week: "أسبوع", month: "شهر", m3: "3 أشهر", m6: "6 أشهر", year: "سنة" },
  plan_btn: (name, price, bonus) => `${name} • ${price}$${bonus ? ` (+${bonus} يوم هدية)` : ""}`,
  btn_custom: "📅 مدة مخصصة (بالأشهر)",
  btn_discount: "🎟 لدي كود خصم",
  custom_title: (per, bonus) => `📅 <b>اختر عدد الأشهر</b>\n\nسعر الشهر ${per}$ + ${bonus} أيام هدية.`,
  months: (n) => `${n} أشهر`,
  ask_discount: "🎟 أرسل كود الخصم:",
  discount_ok: (code, pct) => `✅ تم تطبيق الكود <b>${esc(code)}</b> — خصم ${pct}%`,
  discount_bad: "❌ هذا الكود غير صحيح.",
  methods_title: (planText, price) => `💳 <b>اختر وسيلة الدفع</b>\n\nالباقة: ${planText}\nالسعر: <b>${price}$</b>\n\n⚡ = تفعيل فوري تلقائي`,
  method_btn: (name, amt, auto) => `${auto ? "⚡ " : ""}${name} • ${amt}${auto ? " (تفعيل فوري)" : ""}`,
  delivery_title:
    "🎁 <b>كيف تريد استلام الاشتراك؟</b>\n\n🔑 <b>مفتاح تفعيل:</b> تُدخله في التطبيق متى شئت (يصلح أيضاً كهدية لشخص آخر).\n📱 <b>رقم الجهاز:</b> يُفعَّل الاشتراك على جهازك مباشرة بدون أي خطوة.",
  btn_key: "🔑 مفتاح تفعيل",
  btn_device: "📱 تفعيل مباشر برقم جهازي (ID)",
  ask_device: "📱 أرسل <b>رقم جهازك (ID)</b> المكوّن من 6 أرقام.\n\nتجده في التطبيق داخل «الملف الشخصي» بجانب كلمة ID.",
  device_bad: "❌ الرقم يجب أن يكون 6 أرقام. أرسله مرة أخرى:",
  device_unknown: "❌ لم نجد جهازاً بهذا الرقم. افتح التطبيق مرة واحدة على الأقل ثم أرسل الرقم الظاهر فيه:",
  plan_text: (label, days, bonus) => `${label} (${days} يوم${bonus ? ` + ${bonus} هدية` : ""})`,
  sales_paused: "⏸ البيع متوقف مؤقتاً. تابع القناة الرسمية أو تواصل مع الدعم.",

  order_box: (o, planText, method, amtText, payTo, deliveryText) =>
    `🧾 <b>طلب رقم #${o.id}</b>\n\n` +
    `📦 الباقة: ${planText}\n` +
    `💰 المبلغ المطلوب: <b>${esc(amtText)}</b>\n` +
    `💳 وسيلة الدفع: ${esc(method)}\n` +
    `📥 ${deliveryText}\n\n` +
    `حوّل المبلغ إلى:\n<code>${esc(payTo)}</code>\n<i>(اضغط على الرقم لنسخه)</i>`,
  deliver_key: "الاستلام: مفتاح تفعيل",
  deliver_device: (id) => `الاستلام: تفعيل مباشر للجهاز <b>${esc(id)}</b>`,
  pay_steps_auto:
    "\n\n⚡ <b>بعد التحويل:</b> افتح تفاصيل التحويل في Binance وانسخ <b>رقم الطلب (Order ID)</b> ثم أرسله هنا في رسالة.\nسنتحقق منه تلقائياً ونسلّمك فوراً ✅\n\n⚠️ حوّل المبلغ كاملاً بعملة USDT.",
  pay_steps_manual:
    "\n\n📸 <b>بعد التحويل:</b> أرسل هنا <b>صورة إيصال الدفع</b>، واكتب <b>رقم العملية</b> في تعليق الصورة (أو أرسله بعدها في رسالة).\nستتم المراجعة وتسليمك هنا في أقرب وقت ✅",
  btn_paylink: "💳 ادفع الآن عبر PayPal",
  // ---------- نجوم تليجرام ----------
  btn_pay_stars: (n) => `ادفع ${n} ⭐`,
  btn_resend_invoice: "⭐ إرسال فاتورة النجوم مرة أخرى",
  inv_title: (label) => `Pool Aim Easy • ${label}`,
  inv_label: "اشتراك Pool Aim Easy",
  inv_desc: (id, planText, delivery) =>
    `طلب #${id}\n${planText}\n${delivery}\nيصلك الاشتراك هنا فوراً بعد الدفع.\nبالدفع أنت توافق على شروط الشراء (/terms).`,
  inv_key: "الاستلام: مفتاح تفعيل",
  inv_device: (id) => `الاستلام: تفعيل الجهاز ${id}`,
  stars_use_button: "⭐ هذا الطلب يُدفع بنجوم تليجرام: اضغط زر «ادفع» في الفاتورة وسيصلك الاشتراك هنا فوراً.\nلا حاجة لإرسال صور أو أرقام عمليات.",
  stars_failed: "⚠️ تعذّر إنشاء فاتورة النجوم الآن. حاول بعد قليل أو اختر وسيلة دفع أخرى.",
  stars_note: (rate) => `⭐ الدفع بنجوم تليجرام متاح: كل 1$ = ${rate} ⭐ (تفعيل فوري).`,
  stars_refunded: (n) => `↩️ أعدنا ${n} ⭐ إلى حسابك، لأن هذا الطلب لم يعد متاحاً للدفع (أُلغي أو دُفع من قبل).\nيمكنك بدء طلب جديد في أي وقت.`,
  stars_refund_wait: (n) => `⚠️ وصلتنا ${n} ⭐ لكن هذا الطلب لم يعد متاحاً. أبلغنا فريق الدعم وستُعاد النجوم إلى حسابك قريباً.`,
  pcq: {
    order: "هذا الطلب غير موجود. ابدأ طلباً جديداً من «شراء اشتراك».",
    closed: "هذا الطلب لم يعد مفتوحاً (أُلغي أو دُفع أو انتهت مهلته). ابدأ طلباً جديداً.",
    amount: "قيمة الطلب تغيّرت. ابدأ طلباً جديداً.",
    device: "رقم الجهاز في هذا الطلب لم يعد موجوداً. ابدأ طلباً جديداً.",
    banned: "لا يمكن إتمام هذا الدفع.",
    currency: "عملة الدفع غير صحيحة.",
    error: "تعذّر التحقق من الطلب الآن. حاول مرة أخرى بعد قليل."
  },
  btn_terms: "📜 شروط الشراء",
  terms_text:
    "📜 <b>شروط الشراء</b>\n\n" +
    "• الاشتراك منتج رقمي يُسلَّم فوراً بعد تأكيد الدفع: مفتاح تفعيل أو تفعيل مباشر لرقم جهازك.\n" +
    "• المفتاح يعمل مرة واحدة على جهاز واحد، والاشتراك مرتبط بالجهاز المفعَّل عليه.\n" +
    "• عند التجديد تُضاف الأيام فوق مدتك المتبقية.\n" +
    "• لا يُسترجع المبلغ بعد التسليم، إلا إذا لم يعمل الاشتراك وتعذّر علينا حل المشكلة.\n" +
    "• إن وصلنا دفع بالنجوم لطلب لم يعد متاحاً تُعاد النجوم تلقائياً.\n" +
    "• يُمنع بيع المفاتيح أو مشاركتها، ويحق لنا إيقاف الاشتراك عند المخالفة أو التلاعب بالدفع.\n\n" +
    "الشروط الكاملة على الموقع الرسمي. لمشكلات الدفع: /paysupport",
  paysupport_text:
    "💳 <b>دعم المدفوعات</b>\n\n" +
    "لأي مشكلة في الدفع أو التسليم (بالنجوم أو بأي وسيلة أخرى) راسلنا من زر «اكتب رسالتك هنا»، واذكر <b>رقم الطلب</b> من «طلباتي».\n\n" +
    "ℹ️ دعم تليجرام لا يستطيع المساعدة في مشتريات هذا البوت؛ فريقنا هو من يتابعها مباشرة.",
  btn_cancel_order: "❌ إلغاء الطلب",
  btn_manual: "📸 إرسال الإيصال للمراجعة اليدوية",
  btn_resume: (id) => `💳 متابعة دفع الطلب #${id}`,
  order_cancelled: "تم إلغاء الطلب.",

  // ---------- التحقق والمراجعة ----------
  checking: "⏳ جارِ التحقق من الدفع...",
  tx_bad: "❌ هذا لا يبدو رقم عملية صحيحاً. انسخ <b>رقم الطلب (Order ID)</b> من تفاصيل التحويل وأرسله هنا:",
  tx_not_found: (left) =>
    `🔎 لم نجد هذا التحويل في حسابنا بعد.\n\n• تأكد أنك نسخت <b>رقم الطلب (Order ID)</b> وليس رقماً آخر.\n• إن حوّلت للتو، انتظر دقيقة وأرسله مرة أخرى.${left > 0 ? `\n\nالمحاولات المتبقية: ${left}` : ""}`,
  tx_low: (got, need) => `⚠️ المبلغ الذي وصلنا (${esc(got)}) أقل من المطلوب (${esc(need)}). أرسل الإيصال للمراجعة اليدوية أو تواصل مع الدعم.`,
  tx_currency: (cur) => `⚠️ وصلنا التحويل بعملة ${esc(cur)} والمطلوب USDT. أرسل الإيصال للمراجعة اليدوية.`,
  tx_old: "⚠️ هذا التحويل أقدم من الطلب. أرسل الإيصال للمراجعة اليدوية.",
  tx_used: "⛔ رقم العملية هذا استُخدم من قبل.",
  tx_unavailable: "⚠️ التحقق التلقائي غير متاح الآن. أرسل <b>صورة الإيصال</b> مع <b>رقم العملية</b> وسنراجعه يدوياً بسرعة.",
  too_many_attempts: "⚠️ تجاوزت عدد المحاولات. أرسل <b>صورة الإيصال</b> مع <b>رقم العملية</b> للمراجعة اليدوية.",
  ask_receipt: "📸 أرسل الآن <b>صورة إيصال الدفع</b> واكتب <b>رقم العملية</b> في تعليق الصورة:",
  ask_txid_after_receipt: "✍️ تم استلام الصورة. أرسل الآن <b>رقم العملية</b> (Transaction ID) في رسالة (6 أحرف أو أرقام على الأقل):",
  review_sent: (id) => `✅ تم إرسال طلبك <b>#${id}</b> للمراجعة.\nسيصلك الاشتراك هنا فور تأكيد الدفع. يمكنك متابعة حالته من «طلباتي».`,
  need_receipt_photo: "📸 أرسل صورة الإيصال (صورة أو ملف صورة/PDF).",
  receipt_used: "⛔ صورة الإيصال هذه استُخدمت في طلب آخر. أرسل إيصال هذه الدفعة.",
  too_many_pending: "⏳ لديك 3 طلبات قيد المراجعة بالفعل. انتظر حتى تتم مراجعتها أو تواصل مع الدعم.",

  delivered_key: (o) =>
    `🎉 <b>تم تأكيد الدفع! طلب #${o.id}</b>\n\n🔑 مفتاح التفعيل (${o.total_days} يوم):\n<code>${esc(o.key)}</code>\n<i>(اضغط على المفتاح لنسخه)</i>\n\n` +
    `<b>طريقة التفعيل:</b>\n1. افتح تطبيق Pool Aim Easy.\n2. اضغط زر «Entry Key» (من «الملف الشخصي» أو نافذة الاشتراك).\n3. الصق المفتاح واضغط تفعيل ✅\n\n⚠️ المفتاح يعمل مرة واحدة على جهاز واحد.`,
  delivered_device: (o, until) =>
    `🎉 <b>تم تأكيد الدفع! طلب #${o.id}</b>\n\n✅ تم تفعيل اشتراك جهازك <b>${esc(o.public_id)}</b>\nصالح حتى: <b>${esc(until)}</b>\n\nأعد فتح التطبيق ليظهر الاشتراك.`,
  rejected: (id) => `❌ تم رفض طلبك <b>#${id}</b> لعدم تأكيد الدفع.\nإن كنت دفعت فعلاً تواصل مع الدعم وأرسل الإيصال.`,

  // ---------- الحالة والطلبات ----------
  status_ask: "🔎 أرسل <b>رقم جهازك (ID)</b> المكوّن من 6 أرقام لمعرفة حالة اشتراكك:",
  status_pro: (id, until, days) => `✅ الجهاز <b>${esc(id)}</b>: <b>مشترك</b>\nينتهي في: <b>${esc(until)}</b> (باقي ${days} يوم)`,
  status_lifetime: (id) => `✅ الجهاز <b>${esc(id)}</b>: <b>اشتراك دائم</b> ♾️`,
  status_free_all: (id) => `🎁 الجهاز <b>${esc(id)}</b>: كل الميزات مفتوحة مجاناً للجميع حالياً.`,
  status_free: (id) => `❌ الجهاز <b>${esc(id)}</b>: <b>غير مشترك</b>`,
  status_inactive: (id) => `⛔ الجهاز <b>${esc(id)}</b> موقوف. تواصل مع الدعم.`,
  status_not_found: "❌ لم نجد جهازاً بهذا الرقم. تأكد من الرقم الظاهر في التطبيق.",
  status_limited: "⏳ حاولت كثيراً. انتظر ساعة ثم حاول مرة أخرى.",
  orders_title: "🧾 <b>آخر طلباتك</b>",
  orders_empty: "لا توجد طلبات بعد.",
  st: {
    awaiting_payment: "⏳ بانتظار الدفع", pending_review: "🕐 قيد المراجعة", delivered: "✅ تم التسليم",
    rejected: "❌ مرفوض", cancelled: "🚫 ملغي", expired: "⌛ انتهت مهلته"
  },

  // ---------- التحميل والتفعيل ----------
  download_text: (info) =>
    `📥 <b>تحميل Pool Aim Easy</b>\n\n${info ? `الإصدار: <b>v${esc(info.version)}</b>${info.sizeMB ? ` • ${esc(info.sizeMB)} MB` : ""}\n` : ""}يعمل على Android 8.0 فما فوق.\n\nاضغط الزر لفتح صفحة التحميل، ثم زر Download.`,
  btn_dl: "📥 تحميل APK",
  btn_site: "🌐 الموقع الرسمي",
  guide_text:
    "📖 <b>طريقة التثبيت والتفعيل</b>\n\n" +
    "1️⃣ حمّل التطبيق من زر «تحميل التطبيق» وثبّته (اسمح بالتثبيت من هذا المصدر إن طُلب).\n" +
    "2️⃣ افتح التطبيق، وامنحه صلاحية الظهور فوق التطبيقات.\n" +
    "3️⃣ اشترِ اشتراكاً من هنا واختر:\n   🔑 <b>مفتاح</b>: الصقه في التطبيق من زر «Entry Key».\n   📱 <b>رقم الجهاز</b>: يُفعَّل اشتراكك تلقائياً دون أي خطوة.\n" +
    "4️⃣ افتح 8 Ball Pool واضغط «تشغيل» في التطبيق 🎱\n\n" +
    "رقم جهازك (ID) تجده في «الملف الشخصي» داخل التطبيق.",

  // ---------- الأسعار وطرق الدفع والأسئلة الشائعة ----------
  prices_text: (lines, custom, egpNote) =>
    `💰 <b>أسعار الاشتراك</b>\n\n${lines.join("\n")}${custom ? `\n\n📅 <b>مدة مخصصة:</b> ${custom}` : ""}\n${egpNote}\n\n🎟 إن كان لديك كود خصم أدخله أثناء الشراء.\n♻️ عند التجديد تُضاف الأيام فوق مدتك المتبقية.`,
  price_line: (label, usd, days, bonus, egp) => `• <b>${label}</b>: ${usd}$ — ${days} يوم${bonus ? ` + ${bonus} هدية 🎁` : ""} (≈ ${egp} جنيه)`,
  custom_line: (per, bonus, min, max) => `${per}$ للشهر + ${bonus} أيام هدية (من ${min} إلى ${max} أشهر)`,
  egp_note: "💱 السعر بالجنيه تقريبي حسب سعر الصرف الحالي، ويظهر المبلغ الدقيق عند الدفع.",
  methods_text: (lines) =>
    `💳 <b>طرق الدفع المتاحة</b>\n\n${lines.join("\n")}\n\n<b>الخطوات:</b>\n1. «شراء اشتراك» ← اختر الباقة ← وسيلة الدفع ← طريقة الاستلام.\n2. تظهر لك بيانات التحويل والمبلغ الدقيق.\n3. بعد التحويل: أرسل <b>رقم الطلب</b> (Binance)، أو <b>صورة الإيصال + رقم العملية</b> (باقي الوسائل).\n4. يصلك الاشتراك هنا في نفس المحادثة ✅`,
  method_line: (name, cur, auto) => `• <b>${esc(name)}</b> (${cur}) — ${auto ? "⚡ تفعيل فوري تلقائي" : "📸 مراجعة الإيصال"}`,
  faq_title: "❓ <b>الأسئلة الشائعة</b>\n\nاختر سؤالك:",
  faq: {
    prices: ["💰 كم الأسعار؟", null],
    methods: ["💳 ما طرق الدفع؟", null],
    activate: ["📖 كيف أفعّل الاشتراك؟", null],
    time: ["⏱ متى يصلني الاشتراك؟",
      "⏱ <b>متى يصلني الاشتراك؟</b>\n\n⭐ <b>نجوم تليجرام:</b> فوراً بعد الدفع مباشرة.\n⚡ <b>Binance Pay:</b> فوراً خلال ثوانٍ بعد إرسال رقم الطلب.\n📸 <b>باقي الوسائل:</b> بعد مراجعة الإيصال يدوياً، ويصلك هنا مباشرة.\n\nتابع حالة طلبك من «طلباتي»."],
    keydev: ["🔑 الفرق بين المفتاح ورقم الجهاز؟",
      "🔑 <b>المفتاح أم رقم الجهاز؟</b>\n\n🔑 <b>المفتاح:</b> كود تُدخله في التطبيق من زر «Entry Key» متى شئت، ويصلح هدية لشخص آخر. يعمل مرة واحدة على جهاز واحد.\n\n📱 <b>رقم الجهاز (ID):</b> نفعّل الاشتراك على جهازك مباشرة بعد تأكيد الدفع، بدون أي خطوة منك."],
    devid: ["📱 أين أجد رقم جهازي؟",
      "📱 <b>رقم الجهاز (ID)</b>\n\nافتح التطبيق ← «الملف الشخصي» ← الرقم المكوّن من 6 أرقام بجانب كلمة ID.\n\nالاشتراك مرتبط بهذا الجهاز. إن غيّرت هاتفك تواصل مع الدعم."],
    renew: ["♻️ ماذا يحدث عند التجديد؟",
      "♻️ <b>التجديد</b>\n\nعند شراء اشتراك جديد وأنت مشترك، تُضاف الأيام الجديدة فوق مدتك المتبقية، فلا تخسر أي يوم."],
    problem: ["⚠️ دفعت ولم يصلني شيء",
      "⚠️ <b>دفعت ولم يصلني الاشتراك</b>\n\n1. افتح «طلباتي» وتأكد من حالة الطلب.\n2. <b>بانتظار الدفع:</b> أرسل رقم الطلب (Binance) أو صورة الإيصال مع رقم العملية.\n3. <b>قيد المراجعة:</b> سيصلك قريباً.\n4. <b>مرفوض</b> أو أي مشكلة أخرى: راسل الدعم وأرسل الإيصال."],
    android: ["🤖 ما متطلبات التطبيق؟",
      "🤖 <b>المتطلبات</b>\n\n• هاتف أندرويد بإصدار 8.0 فما فوق.\n• السماح للتطبيق بالظهور فوق التطبيقات.\n• التحميل من الموقع الرسمي فقط."]
  },

  // ---------- الدعم ----------
  support_title:
    "💬 <b>الدعم الفني</b>\n\n✉️ اكتب رسالتك هنا وسيرد عليك فريق الدعم داخل البوت.\n💬 أو راسلنا مباشرة على تليجرام.",
  btn_sup_write: "✉️ اكتب رسالتك هنا",
  btn_sup_direct: "💬 محادثة مباشرة",
  sup_ask: "✉️ اكتب رسالتك الآن (نص، أو صورة مع وصف، أو رسالة صوتية).\n\nلإلغاء الرسالة اضغط «إلغاء».",
  sup_sent: "✅ وصلت رسالتك للدعم، وسيصلك الرد هنا.",
  sup_limited: "⏳ أرسلت رسائل كثيرة. انتظر قليلاً ثم حاول مرة أخرى، أو راسلنا مباشرة.",
  sup_bad_type: "📝 أرسل نصاً أو صورة أو رسالة صوتية فقط.",
  sup_failed: "⚠️ تعذّر إرسال رسالتك الآن. راسلنا مباشرة من زر «محادثة مباشرة».",
  from_admin: "💬 <b>رسالة من فريق الدعم:</b>",
  btn_reply_admin: "↩️ رد على الدعم",
  btn_sup_more: "✉️ إرسال رسالة أخرى",

  // ---------- عام ----------
  unknown: "لم أفهم رسالتك 🤔\nاختر من القائمة، أو اضغط «الأسئلة الشائعة»، أو «الدعم الفني» لتراسلنا:",
  rate_limited: "⏳ رسائل كثيرة جداً، انتظر دقيقة.",
  error: "⚠️ حدث خطأ مؤقت. حاول مرة أخرى بعد قليل.",
  too_many_orders: "⚠️ أنشأت طلبات كثيرة اليوم. تواصل مع الدعم إن احتجت مساعدة.",
  myid: (id) => `🆔 رقمك في تليجرام: <code>${id}</code>`,
  expired_order: "⏳ هذا الطلب لم يعد مفتوحاً. ابدأ طلباً جديداً من «شراء اشتراك»."
};

// ============================== English ==============================
const EN = {
  choose_lang: "🌐 اختر اللغة / Choose your language",
  welcome: (name) =>
    `👋 Hi <b>${esc(name)}</b>!\n\nWelcome to the official <b>Pool Aim Easy</b> bot 🎱\nAccurate aim lines for 8 Ball Pool on Android.\n\nBuy your subscription and get it instantly, check its status, download the app and contact us — all here.\n\nPick an option:`,
  menu: "📋 Main menu — pick an option:",
  btn_buy: "🛒 Buy a subscription",
  btn_prices: "💰 Prices",
  btn_faq: "❓ FAQ",
  btn_status: "🔎 My subscription",
  btn_orders: "🧾 My orders",
  btn_download: "📥 Download the app",
  btn_guide: "📖 How to activate",
  btn_support: "💬 Support",
  btn_channel: "📢 Official channel",
  btn_lang: "🌐 العربية",
  btn_admin: "👑 Admin panel",
  btn_back: "⬅️ Back",
  btn_home: "🏠 Main menu",
  btn_cancel: "❌ Cancel",
  btn_methods: "💳 Payment methods",

  plans_title: (disc) =>
    `🛒 <b>Choose a plan</b>\n\nEvery plan comes with free bonus days 🎁${disc ? `\n✅ Code <b>${esc(disc.code)}</b> applied (${disc.pct}% off)` : ""}`,
  plans_dev: (id) => `📱 Your subscription will be activated directly on device <b>${esc(id)}</b> after payment.`,
  dev_link_unknown: "❌ We can't find your device yet. Open the app once while online, then tap “Buy via bot” again.",
  plan_label: { day: "1 day", week: "1 week", month: "1 month", m3: "3 months", m6: "6 months", year: "1 year" },
  plan_btn: (name, price, bonus) => `${name} • $${price}${bonus ? ` (+${bonus} free days)` : ""}`,
  btn_custom: "📅 Custom length (months)",
  btn_discount: "🎟 I have a discount code",
  custom_title: (per, bonus) => `📅 <b>Choose the number of months</b>\n\n$${per} per month + ${bonus} free days.`,
  months: (n) => `${n} months`,
  ask_discount: "🎟 Send your discount code:",
  discount_ok: (code, pct) => `✅ Code <b>${esc(code)}</b> applied — ${pct}% off`,
  discount_bad: "❌ That code isn't valid.",
  methods_title: (planText, price) => `💳 <b>Choose a payment method</b>\n\nPlan: ${planText}\nPrice: <b>$${price}</b>\n\n⚡ = instant automatic activation`,
  method_btn: (name, amt, auto) => `${auto ? "⚡ " : ""}${name} • ${amt}${auto ? " (instant)" : ""}`,
  delivery_title:
    "🎁 <b>How would you like to receive it?</b>\n\n🔑 <b>Activation key:</b> enter it in the app whenever you like (works as a gift too).\n📱 <b>Device ID:</b> we activate your device directly, no steps needed.",
  btn_key: "🔑 Activation key",
  btn_device: "📱 Activate my device ID directly",
  ask_device: "📱 Send your <b>6-digit device ID</b>.\n\nYou'll find it in the app under “Profile”, next to “ID”.",
  device_bad: "❌ The ID must be 6 digits. Send it again:",
  device_unknown: "❌ No device has that ID. Open the app at least once, then send the ID it shows:",
  plan_text: (label, days, bonus) => `${label} (${days} days${bonus ? ` + ${bonus} free` : ""})`,
  sales_paused: "⏸ Sales are paused for now. Follow the official channel or contact support.",

  order_box: (o, planText, method, amtText, payTo, deliveryText) =>
    `🧾 <b>Order #${o.id}</b>\n\n` +
    `📦 Plan: ${planText}\n` +
    `💰 Amount to pay: <b>${esc(amtText)}</b>\n` +
    `💳 Method: ${esc(method)}\n` +
    `📥 ${deliveryText}\n\n` +
    `Send the payment to:\n<code>${esc(payTo)}</code>\n<i>(tap to copy)</i>`,
  deliver_key: "Delivery: activation key",
  deliver_device: (id) => `Delivery: direct activation of device <b>${esc(id)}</b>`,
  pay_steps_auto:
    "\n\n⚡ <b>After paying:</b> open the transfer details in Binance, copy the <b>Order ID</b> and send it here as a message.\nWe'll verify it automatically and deliver instantly ✅\n\n⚠️ Send the full amount in USDT.",
  pay_steps_manual:
    "\n\n📸 <b>After paying:</b> send a <b>screenshot of the receipt</b> here with the <b>transaction ID</b> in the photo caption (or send it right after).\nWe'll review it and deliver here as soon as possible ✅",
  btn_paylink: "💳 Pay now with PayPal",
  // ---------- Telegram Stars ----------
  btn_pay_stars: (n) => `Pay ${n} ⭐`,
  btn_resend_invoice: "⭐ Send the Stars invoice again",
  inv_title: (label) => `Pool Aim Easy • ${label}`,
  inv_label: "Pool Aim Easy subscription",
  inv_desc: (id, planText, delivery) =>
    `Order #${id}\n${planText}\n${delivery}\nYour subscription arrives here right after payment.\nBy paying you accept the purchase terms (/terms).`,
  inv_key: "Delivery: activation key",
  inv_device: (id) => `Delivery: activate device ${id}`,
  stars_use_button: "⭐ This order is paid with Telegram Stars: tap “Pay” on the invoice and your subscription arrives here instantly.\nNo screenshots or transaction IDs needed.",
  stars_failed: "⚠️ Couldn't create the Stars invoice right now. Try again shortly or pick another payment method.",
  stars_note: (rate) => `⭐ Telegram Stars accepted: $1 = ${rate} ⭐ (instant activation).`,
  stars_refunded: (n) => `↩️ We returned ${n} ⭐ to your account because this order was no longer open for payment (cancelled or already paid).\nYou can start a new order anytime.`,
  stars_refund_wait: (n) => `⚠️ We received ${n} ⭐ but this order is no longer open. Our support team has been notified and will return your Stars shortly.`,
  pcq: {
    order: "This order doesn't exist. Start a new one from “Buy a subscription”.",
    closed: "This order is no longer open (cancelled, paid or expired). Please start a new order.",
    amount: "The order amount has changed. Please start a new order.",
    device: "The device ID in this order no longer exists. Please start a new order.",
    banned: "This payment can't be completed.",
    currency: "Wrong payment currency.",
    error: "Couldn't verify the order right now. Please try again shortly."
  },
  btn_terms: "📜 Purchase terms",
  terms_text:
    "📜 <b>Purchase terms</b>\n\n" +
    "• The subscription is a digital product delivered right after payment is confirmed: an activation key or direct activation of your device ID.\n" +
    "• A key works once, on one device, and the subscription stays with the device it was activated on.\n" +
    "• When you renew, the new days are added on top of your remaining time.\n" +
    "• Payments aren't refunded after delivery, unless the subscription doesn't work and we can't fix it.\n" +
    "• If a Stars payment arrives for an order that's no longer open, the Stars are returned automatically.\n" +
    "• Keys may not be sold or shared; we may suspend a subscription for abuse or payment fraud.\n\n" +
    "Full terms are on the official website. Payment problems: /paysupport",
  paysupport_text:
    "💳 <b>Payment support</b>\n\n" +
    "For any payment or delivery problem (Stars or any other method), message us with “Write your message here” and include your <b>order number</b> from “My orders”.\n\n" +
    "ℹ️ Telegram support can't help with purchases made in this bot; our team handles them directly.",
  btn_cancel_order: "❌ Cancel order",
  btn_manual: "📸 Send the receipt for manual review",
  btn_resume: (id) => `💳 Continue paying order #${id}`,
  order_cancelled: "Order cancelled.",

  checking: "⏳ Checking your payment...",
  tx_bad: "❌ That doesn't look like a transaction ID. Copy the <b>Order ID</b> from the transfer details and send it here:",
  tx_not_found: (left) =>
    `🔎 We can't find this transfer in our account yet.\n\n• Make sure you copied the <b>Order ID</b>, not another number.\n• If you just paid, wait a minute and send it again.${left > 0 ? `\n\nAttempts left: ${left}` : ""}`,
  tx_low: (got, need) => `⚠️ The amount we received (${esc(got)}) is less than required (${esc(need)}). Send the receipt for manual review or contact support.`,
  tx_currency: (cur) => `⚠️ The transfer arrived in ${esc(cur)} but USDT is required. Send the receipt for manual review.`,
  tx_old: "⚠️ This transfer is older than the order. Send the receipt for manual review.",
  tx_used: "⛔ This transaction ID has already been used.",
  tx_unavailable: "⚠️ Automatic checking isn't available right now. Send a <b>receipt screenshot</b> with the <b>transaction ID</b> and we'll review it quickly.",
  too_many_attempts: "⚠️ Too many attempts. Send a <b>receipt screenshot</b> with the <b>transaction ID</b> for manual review.",
  ask_receipt: "📸 Now send a <b>screenshot of the receipt</b> with the <b>transaction ID</b> in the caption:",
  ask_txid_after_receipt: "✍️ Screenshot received. Now send the <b>transaction ID</b> as a message (at least 6 letters/digits):",
  review_sent: (id) => `✅ Order <b>#${id}</b> was sent for review.\nYour subscription will arrive here once the payment is confirmed. Track it from “My orders”.`,
  need_receipt_photo: "📸 Please send the receipt (a photo, or an image/PDF file).",
  receipt_used: "⛔ This receipt image was already used for another order. Send the receipt of this payment.",
  too_many_pending: "⏳ You already have 3 orders under review. Please wait for them or contact support.",

  delivered_key: (o) =>
    `🎉 <b>Payment confirmed! Order #${o.id}</b>\n\n🔑 Your activation key (${o.total_days} days):\n<code>${esc(o.key)}</code>\n<i>(tap to copy)</i>\n\n` +
    `<b>How to activate:</b>\n1. Open Pool Aim Easy.\n2. Tap the “Entry Key” button (in “Profile” or the subscription window).\n3. Paste the key and confirm ✅\n\n⚠️ The key works once, on one device.`,
  delivered_device: (o, until) =>
    `🎉 <b>Payment confirmed! Order #${o.id}</b>\n\n✅ Device <b>${esc(o.public_id)}</b> is now subscribed\nValid until: <b>${esc(until)}</b>\n\nReopen the app to see it.`,
  rejected: (id) => `❌ Order <b>#${id}</b> was rejected because the payment couldn't be confirmed.\nIf you did pay, contact support with your receipt.`,

  status_ask: "🔎 Send your <b>6-digit device ID</b> to check your subscription:",
  status_pro: (id, until, days) => `✅ Device <b>${esc(id)}</b>: <b>subscribed</b>\nExpires: <b>${esc(until)}</b> (${days} days left)`,
  status_lifetime: (id) => `✅ Device <b>${esc(id)}</b>: <b>lifetime subscription</b> ♾️`,
  status_free_all: (id) => `🎁 Device <b>${esc(id)}</b>: all features are currently free for everyone.`,
  status_free: (id) => `❌ Device <b>${esc(id)}</b>: <b>not subscribed</b>`,
  status_inactive: (id) => `⛔ Device <b>${esc(id)}</b> is disabled. Contact support.`,
  status_not_found: "❌ No device has that ID. Check the ID shown in the app.",
  status_limited: "⏳ Too many lookups. Please wait an hour.",
  orders_title: "🧾 <b>Your recent orders</b>",
  orders_empty: "No orders yet.",
  st: {
    awaiting_payment: "⏳ Awaiting payment", pending_review: "🕐 Under review", delivered: "✅ Delivered",
    rejected: "❌ Rejected", cancelled: "🚫 Cancelled", expired: "⌛ Expired"
  },

  download_text: (info) =>
    `📥 <b>Download Pool Aim Easy</b>\n\n${info ? `Version: <b>v${esc(info.version)}</b>${info.sizeMB ? ` • ${esc(info.sizeMB)} MB` : ""}\n` : ""}Works on Android 8.0 and newer.\n\nTap the button to open the download page, then tap Download.`,
  btn_dl: "📥 Download APK",
  btn_site: "🌐 Official website",
  guide_text:
    "📖 <b>Install and activate</b>\n\n" +
    "1️⃣ Download the app with “Download the app” and install it (allow installs from this source if asked).\n" +
    "2️⃣ Open the app and allow it to display over other apps.\n" +
    "3️⃣ Buy a subscription here and choose:\n   🔑 <b>Key</b>: paste it in the app with the “Entry Key” button.\n   📱 <b>Device ID</b>: your subscription turns on by itself.\n" +
    "4️⃣ Open 8 Ball Pool and tap “Start” in the app 🎱\n\n" +
    "Your device ID is in “Profile” inside the app.",

  prices_text: (lines, custom, egpNote) =>
    `💰 <b>Subscription prices</b>\n\n${lines.join("\n")}${custom ? `\n\n📅 <b>Custom length:</b> ${custom}` : ""}\n${egpNote}\n\n🎟 Have a discount code? Enter it while buying.\n♻️ When you renew, the new days are added on top of your remaining time.`,
  price_line: (label, usd, days, bonus, egp) => `• <b>${label}</b>: $${usd} — ${days} days${bonus ? ` + ${bonus} free 🎁` : ""} (≈ ${egp} EGP)`,
  custom_line: (per, bonus, min, max) => `$${per} per month + ${bonus} free days (${min} to ${max} months)`,
  egp_note: "💱 EGP prices are approximate (live exchange rate); the exact amount is shown at checkout.",
  methods_text: (lines) =>
    `💳 <b>Payment methods</b>\n\n${lines.join("\n")}\n\n<b>Steps:</b>\n1. “Buy a subscription” → plan → payment method → delivery.\n2. You'll see the payment details and the exact amount.\n3. After paying: send the <b>Order ID</b> (Binance), or the <b>receipt screenshot + transaction ID</b> (other methods).\n4. Your subscription arrives right here ✅`,
  method_line: (name, cur, auto) => `• <b>${esc(name)}</b> (${cur}) — ${auto ? "⚡ instant automatic activation" : "📸 receipt review"}`,
  faq_title: "❓ <b>Frequently asked questions</b>\n\nPick a question:",
  faq: {
    prices: ["💰 How much does it cost?", null],
    methods: ["💳 How can I pay?", null],
    activate: ["📖 How do I activate?", null],
    time: ["⏱ When will I get it?",
      "⏱ <b>When will I get my subscription?</b>\n\n⭐ <b>Telegram Stars:</b> instantly, right after you pay.\n⚡ <b>Binance Pay:</b> within seconds after you send the Order ID.\n📸 <b>Other methods:</b> after we review your receipt, delivered right here.\n\nTrack your order from “My orders”."],
    keydev: ["🔑 Key or device ID?",
      "🔑 <b>Key or device ID?</b>\n\n🔑 <b>Key:</b> a code you enter in the app with “Entry Key” whenever you like; works as a gift too. Works once, on one device.\n\n📱 <b>Device ID:</b> we activate your device directly after the payment is confirmed, no steps needed."],
    devid: ["📱 Where is my device ID?",
      "📱 <b>Device ID</b>\n\nOpen the app → “Profile” → the 6-digit number next to “ID”.\n\nYour subscription is linked to this device. If you change phones, contact support."],
    renew: ["♻️ What happens when I renew?",
      "♻️ <b>Renewing</b>\n\nIf you buy while still subscribed, the new days are added on top of your remaining time, so you never lose a day."],
    problem: ["⚠️ I paid but got nothing",
      "⚠️ <b>I paid but didn't get my subscription</b>\n\n1. Open “My orders” and check the status.\n2. <b>Awaiting payment:</b> send the Order ID (Binance) or the receipt with the transaction ID.\n3. <b>Under review:</b> it will arrive soon.\n4. <b>Rejected</b> or any other problem: message support with your receipt."],
    android: ["🤖 What are the requirements?",
      "🤖 <b>Requirements</b>\n\n• An Android phone running 8.0 or newer.\n• Allow the app to display over other apps.\n• Download only from the official website."]
  },

  support_title:
    "💬 <b>Support</b>\n\n✉️ Write your message here and our team will reply inside the bot.\n💬 Or chat with us directly on Telegram.",
  btn_sup_write: "✉️ Write your message here",
  btn_sup_direct: "💬 Direct chat",
  sup_ask: "✉️ Type your message now (text, a photo with a caption, or a voice message).\n\nTap “Cancel” to stop.",
  sup_sent: "✅ Your message reached support. The reply will arrive here.",
  sup_limited: "⏳ You've sent many messages. Please wait a bit, or chat with us directly.",
  sup_bad_type: "📝 Please send text, a photo or a voice message only.",
  sup_failed: "⚠️ Couldn't deliver your message right now. Please use “Direct chat”.",
  from_admin: "💬 <b>Message from support:</b>",
  btn_reply_admin: "↩️ Reply to support",
  btn_sup_more: "✉️ Send another message",

  unknown: "I didn't get that 🤔\nPick from the menu, open the FAQ, or tap Support to message us:",
  rate_limited: "⏳ Too many messages, please wait a minute.",
  error: "⚠️ Temporary error. Please try again shortly.",
  too_many_orders: "⚠️ You've created many orders today. Contact support if you need help.",
  myid: (id) => `🆔 Your Telegram ID: <code>${id}</code>`,
  expired_order: "⏳ This order is no longer open. Start a new one from “Buy a subscription”."
};

// ============================== المدير (عربي) ==============================
const ADM = {
  title: (paused) => `👑 <b>لوحة المدير</b>${paused ? "\n\n⏸ <b>البيع متوقف حالياً</b> (العملاء لا يستطيعون إنشاء طلبات جديدة)" : ""}`,
  stats: "📊 الإحصائيات",
  pending: "🧾 الطلبات المعلقة",
  recent: "💰 آخر المبيعات",
  find: "🔎 بحث عن عميل أو طلب",
  key: "🔑 توليد مفتاح",
  device: "📱 جهاز: بحث وتمديد",
  message: "✉️ مراسلة عميل",
  broadcast: "📣 رسالة جماعية",
  chpost: "📢 منشور للقناة",
  pause: "⏸ إيقاف البيع مؤقتاً",
  resume: "▶️ تشغيل البيع",
  paused_now: "⏸ تم إيقاف البيع. الطلبات المفتوحة الحالية يمكن دفعها، لكن لا طلبات جديدة.",
  resumed_now: "▶️ تم تشغيل البيع.",
  back: "⬅️ لوحة المدير",
  cancel: "❌ إلغاء",

  stats_text: (s) =>
    `📊 <b>الإحصائيات</b>\n\n👥 مستخدمو البوت: <b>${s.users}</b> (جدد آخر 24 ساعة: ${s.users_today})\n🚫 محظورون: ${s.banned} • أوقفوا البوت: ${s.blocked}\n🧾 بانتظار مراجعتك: <b>${s.pending}</b> • بانتظار الدفع: ${s.awaiting}\n\n` +
    `💰 آخر 24 ساعة: <b>${s.sold_today}</b> طلب • <b>${s.usd_today}$</b>\n💰 7 أيام: <b>${s.sold_7d}</b> طلب • <b>${s.usd_7d}$</b>\n💰 30 يوماً: <b>${s.sold_30d}</b> طلب • <b>${s.usd_30d}$</b> (تلقائي: ${s.auto_30d})\n⭐ نجوم آخر 30 يوماً: <b>${s.stars_30d || 0}</b>${s.stars_refund ? `\n⚠️ دفعات نجوم تنتظر الإعادة: <b>${s.stars_refund}</b>` : ""}\n\n` +
    `📱 الأجهزة: <b>${s.devices}</b> • مشتركون الآن: <b>${s.devices_pro}</b> • متصلون: ${s.online}${s.sales_paused ? "\n\n⏸ البيع متوقف حالياً" : ""}`,
  no_pending: "✅ لا توجد طلبات معلقة.",
  no_recent: "لا توجد مبيعات بعد.",
  recent_title: "💰 <b>آخر المبيعات</b>",
  recent_line: (o, planText, method, when) =>
    `#${o.id} • ${planText}\n   ${payTxt(o)} عبر ${esc(method)} • ${o.decided_by === "auto" ? "⚡ تلقائي" : "👤 يدوي"} • ${esc(when)}\n   👤 ${esc(o.first_name || "?")}${o.username ? ` @${esc(o.username)}` : ""} (<code>${o.tg_id}</code>)`,

  order_card: (o, user, planText, method) =>
    `🧾 <b>طلب #${o.id}</b> — ${({ pending_review: "قيد المراجعة", awaiting_payment: "بانتظار الدفع", delivered: "تم التسليم", rejected: "مرفوض", cancelled: "ملغي", expired: "منتهي" })[o.status] || esc(o.status)}\n\n` +
    `👤 ${user}\n📦 ${planText}\n💰 <b>${payTxt(o)}</b> (${esc(o.price_usd)}$) عبر ${esc(method)}\n` +
    `${o.method === "stars" ? "⭐ دفع بنجوم تليجرام (مؤكَّد من تليجرام)" : `🔢 رقم العملية: <code>${esc(o.txid || "-")}</code>`}\n📥 ${o.delivery === "device" ? `تفعيل الجهاز <b>${esc(o.public_id)}</b>` : "مفتاح تفعيل"}`,
  warnings: (o) => {
    const w = [];
    if (o.warn_tx_rejected && o.warn_tx_rejected.length) w.push(`⚠️ نفس رقم العملية رُفض سابقاً في: ${o.warn_tx_rejected.map((i) => "#" + i).join(" ")}`);
    if (o.warn_receipt_rejected && o.warn_receipt_rejected.length) w.push(`⚠️ نفس صورة الإيصال رُفضت سابقاً في: ${o.warn_receipt_rejected.map((i) => "#" + i).join(" ")}`);
    if (o.user_rejected > 0) w.push(`⚠️ لهذا العميل ${o.user_rejected} طلب مرفوض سابقاً`);
    w.push(`🧾 سجل العميل: ${o.user_delivered || 0} مقبول • ${o.user_rejected || 0} مرفوض`);
    if (o.status === "pending_review") w.push("🔍 قبل القبول: تأكد من وصول المبلغ فعلاً إلى حسابك برقم العملية هذا.");
    return "\n\n" + w.join("\n");
  },
  approve: "✅ قبول وتسليم",
  reject: "❌ رفض",
  ban: "🚫 حظر",
  unban: "✅ رفع الحظر",
  msg_user: "✉️ مراسلة",
  profile: "👤 ملف العميل",
  done_approved: (o, by) => `✅ تم تسليم الطلب #${o.id}${by ? ` (${esc(by)})` : ""}${o.key ? `\n🔑 <code>${esc(o.key)}</code>` : ""}`,
  done_rejected: (id) => `❌ تم رفض الطلب #${id}`,
  notify_failed: "⚠️ تعذّر إرسال الرسالة للعميل (ربما أوقف البوت). أرسل له المفتاح يدوياً إن لزم.",
  already: (o) => `الطلب #${o.id} حالته الآن: ${o.status}`,
  auto_sale: (o, user, planText) =>
    `💰 <b>بيع تلقائي #${o.id}</b>\n👤 ${user}\n📦 ${planText}\n💵 ${payTxt(o)}${o.delivery === "device" ? `\n📱 الجهاز ${esc(o.public_id)}` : ""}`,
  banned: (id) => `🚫 تم حظر المستخدم <code>${id}</code>. لن يستطيع استخدام البوت.`,
  unbanned: (id) => `✅ تم رفع الحظر عن المستخدم <code>${id}</code>.`,
  cannot_ban: "لا يمكن حظر مدير.",

  // ---------- نجوم تليجرام ----------
  stars_refund_alert: (user, n, reason, ok, orderId) =>
    `${ok ? "↩️ <b>أُعيدت نجوم تلقائياً</b>" : "⚠️ <b>دفعة نجوم تحتاج إعادة يدوية</b>"}\n👤 ${user}\n⭐ ${n} نجمة${orderId ? ` • طلب #${orderId}` : ""}\nالسبب: ${esc(STARS_REASONS[reason] || reason)}` +
    (ok ? "" : "\n\nفشلت الإعادة التلقائية. اضغط الزر لإعادة المحاولة."),
  rf_btn: "↩️ إعادة النجوم للعميل",
  rf_done: (n) => `✅ أُعيدت ${n} ⭐ للعميل.`,
  rf_failed: (d) => `⚠️ تعذّرت الإعادة: ${esc(d || "خطأ غير معروف")}`,
  rf_already: "ℹ️ هذه الدفعة عولجت من قبل.",

  key_title: "🔑 <b>توليد مفتاح</b>\nاختر عدد الأيام:",
  key_custom: "✍️ أرسل عدد الأيام (1 إلى 3650):",
  key_made: (k, d) => `🔑 مفتاح جديد (${d} يوم):\n<code>${esc(k)}</code>\n<i>(اضغط لنسخه)</i>`,
  device_ask: "📱 أرسل رقم الجهاز (6 أرقام):",
  device_info: (d, f) =>
    `📱 <b>الجهاز ${esc(d.public_id)}</b>\n👤 الاسم: ${esc(d.user_name || "-")}\n⭐ ${d.lifetime ? "اشتراك دائم" : d.premium ? `مشترك حتى ${f(d.premium_until)}` : "غير مشترك"}\n` +
    `${d.active ? "🟢 مفعّل" : "⛔ موقوف"} • آخر ظهور: ${f(d.last_seen)}\n📦 إصدار: ${esc(d.app_version || "-")}${d.note ? `\n📝 ${esc(d.note)}` : ""}`,
  device_not_found: "❌ لا يوجد جهاز بهذا الرقم.",
  extend: (n) => `➕ ${n} يوم`,
  extended: (id, until) => `✅ تم تمديد الجهاز ${esc(id)} حتى ${esc(until)}`,

  find_ask: "🔎 أرسل أحد التالي:\n• رقم تليجرام للعميل\n• اسم المستخدم مثل @name\n• رقم الطلب مثل #25",
  msg_ask_who: "✉️ لمن تريد إرسال الرسالة؟ أرسل:\n• رقم تليجرام للعميل\n• اسم المستخدم مثل @name\n• رقم الطلب مثل #25",
  find_none: "❌ لم أجد عميلاً أو طلباً بهذا. (العميل يجب أن يكون قد بدأ البوت)",
  user_card: (u, f) =>
    `👤 <b>${esc(u.first_name || "?")}</b>${u.username ? ` @${esc(u.username)}` : ""}\n🆔 <code>${u.tg_id}</code> • اللغة: ${u.lang || "-"}\n` +
    `📅 انضم: ${f(u.created_at)} • آخر نشاط: ${f(u.last_seen)}\n` +
    `${u.is_banned ? "🚫 محظور" : "🟢 غير محظور"}${u.blocked_bot ? " • ⛔ أوقف البوت" : ""}${u.is_admin ? " • 👑 مدير" : ""}\n\n` +
    `🧾 الطلبات: ${u.orders} • مقبول: ${u.delivered} • مرفوض: ${u.rejected} • قيد المراجعة: ${u.pending}\n💵 إجمالي المدفوع: ${u.usd_total}$`,
  user_recent_line: (o, planText) => `#${o.id} • ${planText} • ${esc(o.status)}`,
  rp_ask: (u) => `✍️ اكتب رسالتك إلى <b>${esc(u.first_name || "?")}</b>${u.username ? ` @${esc(u.username)}` : ""} (<code>${u.tg_id}</code>)\nنص أو صورة أو ملف أو رسالة صوتية.\n\n⏱ ينتهي هذا الوضع بعد 15 دقيقة.`,
  rp_sent: (id) => `✅ تم إرسال رسالتك إلى <code>${id}</code>.`,
  rp_failed: (id) => `⚠️ تعذّر الإرسال إلى <code>${id}</code> (ربما أوقف البوت).`,
  rp_bad_type: "📝 أرسل نصاً أو صورة أو ملفاً أو رسالة صوتية أو فيديو.",
  sup_card: (user, last) => `📩 <b>رسالة دعم</b>\n👤 ${user}${last ? `\n🧾 آخر طلب: ${last}` : ""}\n\n⬆️ الرسالة أعلاه. اضغط «رد» للرد عليه داخل البوت.`,
  reply: "↩️ رد",

  bc_ask: "📣 أرسل نص الرسالة الجماعية (يصل لكل مستخدمي البوت غير المحظورين):",
  bc_preview: (t) => `📣 <b>معاينة:</b>\n\n${esc(t)}\n\nإرسال لكل المستخدمين؟`,
  // منشورات القناة
  cp_btn: {
    buy: { ar: "🛒 اشترِ الآن", en: "🛒 Buy now" },
    prices: { ar: "💰 الأسعار", en: "💰 Prices" },
    download: { ar: "📥 تحميل التطبيق", en: "📥 Download the app" },
    support: { ar: "💬 الدعم الفني", en: "💬 Support" }
  },
  cp_ask: (ch) => `📢 <b>منشور للقناة ${esc(ch)}</b>\n\nأرسل المنشور الآن كما تريده أن يظهر في القناة:\n• نص، أو صورة / فيديو / GIF / ملف مع وصف.\n• رسالة واحدة فقط (لا ترسل ألبوم صور).\n• التنسيق محفوظ كما هو (عريض، مائل، روابط، إيموجي).\n\nبعدها ستظهر لك معاينة بالأزرار قبل النشر.`,
  cp_album: "🖼 أرسل صورة واحدة فقط مع الوصف (الألبوم لا يُنشر بالأزرار). أعد الإرسال:",
  cp_bad_type: "📝 أرسل نصاً أو صورة أو فيديو أو GIF أو ملفاً فقط:",
  cp_no_channel: "⚠️ رابط القناة في الإعدادات ليس قناة عامة (مثل https://t.me/PoolAimEasy). عدّله من ⚙️ الإعدادات ← الروابط.",
  cp_panel: (ch, st) => `👆 <b>هذه معاينة المنشور</b> كما سيظهر في القناة ${esc(ch)}.\n\nاختر الأزرار التي تظهر تحت المنشور (كل زر يفتح البوت مباشرة على صفحته)، ثم اضغط «نشر الآن».\n\n${st.silent ? "🔕 سيُنشر بدون إشعار للمشتركين." : "🔔 سيصل إشعار للمشتركين."}\n\n<i>لتغيير المحتوى أرسل رسالة جديدة الآن.</i>`,
  cp_lang_btn: (lang) => `🌐 لغة الأزرار: ${lang === "en" ? "English" : lang === "both" ? "عربي + English" : "عربي"}`,
  cp_silent_on: "🔕 بدون إشعار",
  cp_silent_off: "🔔 بإشعار",
  cp_publish: "📢 نشر الآن في القناة",
  cp_retry: "🔁 إعادة المحاولة",
  cp_already: "ℹ️ هذا المنشور نُشر بالفعل أو قيد النشر الآن، فلن يُنشر مرة ثانية.",
  cp_failed: (d) => {
    const t = String(d || "");
    const rights = /not enough rights|administrator|CHAT_WRITE_FORBIDDEN|not a member|kicked|chat not found|CHAT_ADMIN_REQUIRED|need administrator/i.test(t);
    return `⚠️ <b>تعذّر النشر في القناة.</b>\n${rights ? "تأكد أن البوت مشرف في القناة ومعه صلاحية «نشر الرسائل» (Post Messages)." : "حاول مرة أخرى بعد قليل."}${t ? `\n\n<code>${esc(t.slice(0, 200))}</code>` : ""}`;
  },
  cp_done: (ch) => `✅ <b>تم النشر في القناة ${esc(ch)}</b>`,
  cp_open: "👁 فتح المنشور",
  cp_new: "📢 منشور جديد",
  bc_send: "✅ إرسال الآن",
  bc_done: (ok, failed, more) => `📣 تم الإرسال: ${ok} • تعذّر: ${failed}${more ? "\nلم ينتهِ الإرسال لكل المستخدمين بعد، اضغط «متابعة الإرسال»." : ""}`,
  bc_continue: "▶️ متابعة الإرسال",
  bad_number: "❌ رقم غير صحيح. أرسل عدداً من 1 إلى 3650.",
  expired: "⏱ انتهت مهلة هذا الإجراء. ابدأه من جديد من لوحة المدير.",

  // ---------- ⚙️ الإعدادات ----------
  settings: "⚙️ الإعدادات (الأسعار، الخصومات، الدفع، النصوص)",
  cfg_title: "⚙️ <b>الإعدادات</b>\n\nأي تعديل هنا يظهر في <b>البوت خلال ثوانٍ، والموقع خلال دقيقة أو دقيقتين</b>.\nالطلبات المفتوحة تحتفظ بسعرها، والتعديل يُطبَّق على الطلبات الجديدة.\nكل تعديل يُسجَّل ويمكن التراجع عنه من «سجل التغييرات».",
  cfg_plans: "💰 الباقات والأسعار",
  cfg_custom: "📅 المدة المخصصة",
  cfg_disc: "🎟 أكواد الخصم",
  cfg_methods: "💳 وسائل الدفع",
  cfg_links: "🔗 روابط التواصل",
  cfg_texts: "📝 نصوص البوت",
  cfg_history: "📜 سجل التغييرات والتراجع",
  cfg_games: "🎮 الألعاب المدعومة (شيتو)",
  cfg_games_title: (g) => `🎮 <b>الألعاب المدعومة بالتنبؤ التلقائي (شيتو)</b>\n\n🎱 <b>${esc(g.name)}</b>: ${g.enabled ? "✅ الزر مفعّل" : "⏸ الزر متوقف مؤقتاً"}\nالإصدارات المدعومة: ${g.versions.length ? g.versions.map((v) => `<code>${esc(v)}</code>`).join("، ") : "لا يوجد (الزر مطفأ عند الجميع)"}\n\n• زر اللعبة في التطبيق يكون <b>مطفأً</b> إذا كان إصدار اللعبة عند المستخدم غير موجود هنا.\n• <code>56.36.3</code> = هذا الإصدار فقط • <code>56.*</code> = أي إصدار يبدأ بـ 56 • <code>*</code> = أي إصدار.\n• التعديل يصل للتطبيقات خلال ثوانٍ، بدون تحديث التطبيق. ويمكن تعديله أيضاً من لوحة التحكم.`,
  cfg_games_edit: "✏️ تعديل الإصدارات",
  cfg_games_off: "⏸ إيقاف الزر مؤقتاً",
  cfg_games_on: "▶️ تشغيل الزر",
  cfg_games_ask: (cur) => `✏️ أرسل الإصدارات المدعومة مفصولة بفاصلة أو مسافة، مثل:\n<code>56.36.3, 56.27.*</code>\n\nالحالية: ${cur.length ? cur.map((v) => `<code>${esc(v)}</code>`).join("، ") : "لا يوجد"}\nحتى 20 إصداراً. أرسل <code>*</code> لقبول أي إصدار.`,
  cfg_games_bad: (v) => `❌ صيغة غير صحيحة${v ? `: <code>${esc(v)}</code>` : ""}\nأمثلة صحيحة: <code>56.36.3</code> أو <code>56.*</code> أو <code>*</code>. أعد الإرسال:`,
  cfg_games_saved: "✅ تم الحفظ، ويصل للتطبيقات خلال ثوانٍ.",
  cfg_back: "⬅️ رجوع",
  cfg_field: {
    usd: "السعر", days: "المدة المدفوعة", bonus: "أيام الهدية", perMonthUsd: "سعر الشهر", min: "أقل عدد أشهر", max: "أكبر عدد أشهر",
    payTo: "حساب التحويل", payLink: "رابط الدفع", payName: "اسم صاحب الحساب", enabled: "الحالة",
    telegramUser: "معرّف الدعم في تليجرام", channel: "رابط القناة", rate: "عدد النجوم لكل 1$"
  },
  cfg_plans_title: "💰 <b>الباقات والأسعار</b>\nاختر باقة لتعديلها:",
  cfg_plan_line: (label, p) => `• <b>${label}</b>: ${p.usd}$ — ${p.days} يوم${p.bonus ? ` + ${p.bonus} هدية` : ""} — ${p.hidden ? "🙈 مخفية" : "👁 ظاهرة"}`,
  cfg_plan_detail: (label, p) => `💰 <b>باقة ${label}</b>\n\nالسعر: <b>${p.usd}$</b>\nالمدة المدفوعة: <b>${p.days} يوم</b>\nأيام الهدية: <b>${p.bonus}</b>\nمدة المفتاح الكلية: ${p.days + p.bonus} يوم\nالحالة: ${p.hidden ? "🙈 مخفية" : "👁 ظاهرة"}`,
  cfg_edit_price: "💵 تعديل السعر",
  cfg_edit_days: "📆 المدة المدفوعة",
  cfg_edit_bonus: "🎁 أيام الهدية",
  cfg_edit_min: "⬇️ أقل عدد أشهر",
  cfg_edit_max: "⬆️ أكبر عدد أشهر",
  cfg_show: "👁 إظهار",
  cfg_hide: "🙈 إخفاء",
  cfg_hidden: "🙈 مخفية",
  cfg_visible: "👁 ظاهرة",
  cfg_custom_detail: (c) => `📅 <b>المدة المخصصة</b>\n\nسعر الشهر: <b>${c.perMonthUsd}$</b>\nأيام الهدية: <b>${c.bonus}</b>\nعدد الأشهر: من <b>${c.min}</b> إلى <b>${c.max}</b>\nالحالة: ${c.hidden ? "🙈 مخفية" : "👁 ظاهرة"}`,
  cfg_disc_title: "🎟 <b>أكواد الخصم</b>\n🌐 = يعمل في البوت والموقع • 🤖 = في البوت فقط (لا يظهر في كود الموقع)",
  cfg_disc_line: (k, d) => `• <code>${k}</code> — ${d.pct}% ${d.site ? "🌐" : "🤖"}`,
  cfg_disc_none: "لا توجد أكواد.",
  cfg_disc_site_on: "🌐 تفعيل في الموقع",
  cfg_disc_site_off: "🤖 البوت فقط",
  cfg_disc_add: "➕ إضافة أو تعديل كود",
  cfg_disc_ask: "🎟 أرسل الكود ونسبة الخصم، مثل:\n<code>SUMMER 15</code>\n\nالكود: 3 إلى 20 حرفاً إنجليزياً كبيراً أو أرقاماً. النسبة: 1 إلى 90.\nإن كان الكود موجوداً تتغير نسبته.",
  cfg_disc_bad: "❌ الصيغة غير صحيحة. مثال: <code>SUMMER 15</code>",
  cfg_disc_full: "❌ وصلت للحد الأقصى (50 كوداً). احذف كوداً أولاً.",
  cfg_disc_where_ask: (code, pct) => `🎟 الكود <code>${code}</code> بخصم ${pct}%\nأين يعمل؟`,
  cfg_disc_pick: "اختر أين يعمل الكود من الأزرار:",
  cfg_disc_both: "🌐 في البوت والموقع",
  cfg_disc_bot: "🤖 في البوت فقط",
  cfg_disc_where: (site) => (site ? "🌐 البوت والموقع" : "🤖 البوت فقط"),
  cfg_deleted: "🗑 محذوف",
  cfg_new: "(كود جديد)",
  cfg_methods_title: "💳 <b>وسائل الدفع</b>\nاختر وسيلة لتعديلها:",
  cfg_method_line: (name, m) => m.id === "stars"
    ? `• <b>${name}</b> ${m.enabled ? "🟢 مفعّلة" : "⛔ متوقفة"}\n   السعر: 1$ = ${m.rate} ⭐ • تسليم تلقائي`
    : `• <b>${name}</b> ${m.enabled ? "🟢 مفعّلة" : "⛔ متوقفة"}\n   الحساب: <code>${esc(m.payTo)}</code>${m.payLink ? `\n   الرابط: ${esc(m.payLink)}` : ""}`,
  cfg_method_detail: (name, m, meta) =>
    `💳 <b>${name}</b>\n\nالحالة: ${m.enabled ? "🟢 مفعّلة" : "⛔ متوقفة"}\nالعملة: ${meta.cur} (ثابتة)\nالتحقق: ${meta.auto ? "⚡ تلقائي" : "📸 مراجعة الإيصال"}\nحساب التحويل: <code>${esc(m.payTo)}</code>\nرابط الدفع: ${m.payLink ? esc(m.payLink) : "—"}\nاسم صاحب الحساب: ${m.payName ? esc(m.payName) : "—"}`,
  cfg_stars_detail: (name, m) =>
    `⭐ <b>${name}</b>\n\nالحالة: ${m.enabled ? "🟢 مفعّلة" : "⛔ متوقفة"}\nالسعر: <b>1$ = ${m.rate} ⭐</b>\nالتحقق والتسليم: ⚡ تلقائي من تليجرام\n\nمثال: باقة 2$ = ${Math.ceil(2 * m.rate)} ⭐\n\nℹ️ تُجمَع النجوم في رصيد البوت، ويمكن سحبها عبر Fragment بعد 21 يوماً من وصولها (حد أدنى 1000 نجمة).`,
  cfg_edit_rate: "⭐ عدد النجوم لكل 1$",
  cfg_edit_account: "✏️ حساب التحويل",
  cfg_edit_link: "🔗 رابط الدفع",
  cfg_edit_name: "👤 اسم صاحب الحساب",
  cfg_enable: "🟢 تشغيل الوسيلة",
  cfg_disable: "⛔ إيقاف الوسيلة",
  cfg_enabled: "🟢 مفعّلة",
  cfg_disabled: "⛔ متوقفة",
  cfg_links_detail: (l) => `🔗 <b>روابط التواصل</b>\n\nمعرّف الدعم: @${esc(l.telegramUser)}\nالقناة: ${esc(l.channel)}\n\nتُستخدم في البوت والموقع.`,
  cfg_edit_tguser: "✏️ معرّف الدعم",
  cfg_edit_channel: "✏️ رابط القناة",
  cfg_texts_title: "📝 <b>نصوص البوت</b>\nاختر النص الذي تريد تعديله (✏️ = معدّل):",
  cfg_text_names: {
    welcome: "رسالة الترحيب", announce: "إعلان أعلى القائمة", pay_note: "ملاحظة صفحة الدفع",
    faq_time: "سؤال: متى يصلني الاشتراك", faq_keydev: "سؤال: المفتاح أم رقم الجهاز", faq_devid: "سؤال: أين رقم جهازي",
    faq_renew: "سؤال: التجديد", faq_problem: "سؤال: دفعت ولم يصلني", faq_android: "سؤال: المتطلبات"
  },
  cfg_text_help: {
    welcome: "يظهر عند /start. اكتب {name} ليظهر اسم العميل.",
    announce: "سطر يظهر أسفل الترحيب والقائمة (مثل عرض أو تنبيه). اتركه فارغاً لإخفائه.",
    pay_note: "ملاحظة تظهر أسفل تعليمات الدفع في كل طلب.",
    faq_time: "", faq_keydev: "", faq_devid: "", faq_renew: "", faq_problem: "", faq_android: ""
  },
  cfg_text_head: (name, help) => `📝 <b>${name}</b>${help ? `\n<i>${help}</i>` : ""}`,
  cfg_text_empty: "<i>(لا يوجد)</i>",
  cfg_edit_ar: "✏️ تعديل العربي",
  cfg_edit_en: "✏️ Edit English",
  cfg_text_reset: "↩️ استعادة النص الأصلي",
  cfg_text_custom: "نص معدّل",
  cfg_text_default: "النص الأصلي",
  cfg_hint: {
    money: "أرسل المبلغ بالدولار، مثل <code>2</code> أو <code>1.5</code>",
    days: "أرسل عدد الأيام (1 إلى 3650)",
    bonus: "أرسل عدد أيام الهدية (0 إلى 365)",
    months: "أرسل عدد الأشهر (1 إلى 24)",
    account: "أرسل الحساب أو الرقم الجديد (3 إلى 120 حرفاً)",
    stars_rate: "أرسل عدد النجوم مقابل كل 1$ (من 10 إلى 1000)، مثل <code>100</code>",
    name: "أرسل الاسم، أو <code>-</code> لحذفه",
    link: "أرسل رابطاً يبدأ بـ https://، أو <code>-</code> لحذفه",
    tguser: "أرسل المعرّف مثل <code>@PoolAim_Easy</code>",
    tgchannel: "أرسل رابط القناة مثل <code>https://t.me/PoolAimEasy</code>",
    text: "أرسل النص الجديد (حتى 1500 حرف). للخط العريض: <code>*كلمة*</code>. أرسل <code>-</code> للرجوع للنص الأصلي."
  },
  cfg_ask: (label, cur, hint) => `✏️ <b>${label}</b>\n\nالقيمة الحالية: ${cur}\n\n${hint}\n\n⏱ ينتهي هذا الوضع بعد 15 دقيقة.`,
  cfg_bad: {
    money: "❌ مبلغ غير صحيح. أرسل رقماً أكبر من 0 وحتى 1000، بحد أقصى رقمين بعد الفاصلة (مثل 2 أو 1.5).",
    days: "❌ أرسل عدداً صحيحاً من 1 إلى 3650.",
    bonus: "❌ أرسل عدداً صحيحاً من 0 إلى 365.",
    months: "❌ أرسل عدداً صحيحاً من 1 إلى 24.",
    account: "❌ الحساب يجب أن يكون من 3 إلى 120 حرفاً، بدون الرموز < >.",
    stars_rate: "❌ أرسل رقماً صحيحاً من 10 إلى 1000.",
    name: "❌ الاسم حتى 60 حرفاً، بدون الرموز < >.",
    link: "❌ الرابط يجب أن يبدأ بـ https://",
    tguser: "❌ معرّف تليجرام غير صحيح (5 إلى 32 حرفاً إنجليزياً أو أرقاماً أو _ ويبدأ بحرف).",
    tgchannel: "❌ رابط القناة يجب أن يكون مثل https://t.me/PoolAimEasy",
    text_long: "❌ النص أطول من 1500 حرف.",
    text_chars: "❌ النص يحتوي رموزاً غير مسموحة (< أو >).",
    rules: "❌ هذا التعديل يخالف القواعد (مثلاً: يجب أن تبقى باقة ظاهرة ووسيلة دفع مفعّلة، وأكبر عدد أشهر ≥ أقل عدد، والباقة الظاهرة سعرها أكبر من 0).",
    generic: "❌ أرسل القيمة المطلوبة كنص."
  },
  cfg_preview: "👁 <b>معاينة — هكذا سيراه العميل:</b>",
  cfg_confirm: (label, before, after) => `📝 <b>تأكيد التعديل</b>\n${label}\n\nقبل: ${before}\nبعد: ${after}`,
  cfg_save: "✅ حفظ",
  cfg_save_sensitive: "⚠️ متابعة",
  cfg_sensitive_warn: "⚠️ <b>تعديل حساس:</b> هذا الحساب يحوّل إليه العملاء أموالهم في البوت والموقع. تأكد منه حرفاً حرفاً.",
  cfg_confirm2: "⚠️ <b>تأكيد نهائي</b>\n\nهل راجعت القيمة الجديدة وتأكدت أنها صحيحة؟ ستظهر فوراً للعملاء في البوت والموقع.",
  cfg_save_final: "✅ نعم، احفظ التعديل",
  cfg_saved: "✅ تم الحفظ. يظهر التعديل في البوت خلال ثوانٍ، وفي الموقع خلال دقيقة أو دقيقتين.",
  cfg_nochange: "ℹ️ لا يوجد تغيير، القيمة كما هي.",
  cfg_rejected: (msg) => `❌ رفضت قاعدة البيانات التعديل: ${esc(CFG_REASONS[msg] || msg)}`,
  cfg_alert: (keyName, who, detail) => `🔔 <b>تم تعديل ${keyName}</b>\nبواسطة: ${who}${detail ? `\n${detail}` : ""}\n\nإن لم تكن أنت من قام بذلك، غيّر الحساب فوراً من الإعدادات وأمّن حساب تليجرام.`,
  cfg_history_title: "📜 <b>آخر التغييرات</b>",
  cfg_history_none: "لا توجد تغييرات بعد.",
  cfg_history_line: (h, keyName, when) => `#${h.id} • ${keyName} • ${esc(when)} • ${esc(h.changed_by)}`,
  cfg_undo_btn: (id, keyName) => `↩️ تراجع عن #${id} (${keyName})`,
  cfg_undo_now: "القيمة الحالية",
  cfg_undo_before: (id) => `القيمة التي كانت قبل التعديل #${id}`
};

// أسباب إعادة دفعات النجوم (للمدير)
const STARS_REASONS = {
  "order not found": "الطلب غير موجود",
  "not a stars order": "الطلب ليس بالنجوم",
  "wrong currency": "عملة غير صحيحة",
  "amount too low": "المبلغ أقل من المطلوب",
  "order already paid": "دفع مكرر لطلب مدفوع",
  "order rejected": "الطلب مرفوض",
  "order pending_review": "الطلب قيد المراجعة"
};

// شرح أسباب الرفض الشائعة من قاعدة البيانات
const CFG_REASONS = {
  "stars per dollar must be a whole number between 10 and 1000": "عدد النجوم لكل 1$ يجب أن يكون رقماً صحيحاً من 10 إلى 1000.",
  "at least one plan must stay visible": "يجب أن تبقى باقة واحدة ظاهرة على الأقل.",
  "a visible plan needs a price above 0": "الباقة الظاهرة يجب أن يكون سعرها أكبر من 0. عدّل السعر أولاً ثم أظهرها.",
  "a visible custom plan needs a price above 0": "المدة المخصصة الظاهرة يجب أن يكون سعر شهرها أكبر من 0.",
  "maximum months must be >= minimum months": "أكبر عدد أشهر يجب أن يكون أكبر من أو يساوي أقل عدد أشهر.",
  "at least one payment method must stay enabled": "يجب أن تبقى وسيلة دفع واحدة مفعّلة على الأقل.",
  "at most 50 discount codes": "الحد الأقصى 50 كود خصم.",
  "nothing to undo": "لا يوجد ما يمكن التراجع عنه في هذا التعديل.",
  "history not found": "هذا التعديل غير موجود في السجل."
};

export const T = { ar: AR, en: EN };
export const ADMIN_TEXT = ADM;
export const tr = (lang) => T[lang === "en" ? "en" : "ar"];

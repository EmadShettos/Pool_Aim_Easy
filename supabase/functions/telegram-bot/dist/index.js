var H={appName:"Pool Aim Easy",site:"https://poolaimeasy.pages.dev",download:"https://poolaimeasy.pages.dev/download",downloadInfo:"https://poolaimeasy.pages.dev/download/info",ratesSources:["https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.min.json","https://latest.currency-api.pages.dev/v1/currencies/usd.min.json",
"https://open.er-api.com/v6/latest/USD"],fallbackEgp:50.5,binance:{currencies:["USDT"],maxAttempts:6,earliestMinutes:30}},ne={binance:{cur:"USDT",auto:!0,ar:"Binance Pay",en:"Binance Pay",toAr:"Binance Pay ID",toEn:"Binance Pay ID"},paypal:{cur:"USD",auto:!1,ar:"PayPal",en:"PayPal",toAr:"حساب PayPal",
toEn:"PayPal account"},redotpay:{cur:"USDT",auto:!1,ar:"RedotPay",en:"RedotPay",toAr:"RedotPay ID",toEn:"RedotPay ID"},vodafone:{cur:"EGP",auto:!1,ar:"فودافون كاش (مصر)",en:"Vodafone Cash (Egypt)",toAr:"رقم محفظة فودافون كاش",toEn:"Vodafone Cash wallet"},stars:{cur:"XTR",auto:!0,stars:!0,ar:"نجوم تليجرام",
en:"Telegram Stars",toAr:"نجوم تليجرام",toEn:"Telegram Stars"}},Pn=1e5,Ht=["day","week","month","m3","m6","year"],te=["welcome","announce","pay_note","faq_time","faq_keydev","faq_devid","faq_renew","faq_problem","faq_android"],An={plans:[{id:"day",days:1,bonus:0,usd:0,hidden:!0},{id:"week",days:7,bonus:3,
usd:1,hidden:!1},{id:"month",days:30,bonus:3,usd:2,hidden:!1},{id:"m3",days:90,bonus:3,usd:6,hidden:!1},{id:"m6",days:180,bonus:7,usd:10,hidden:!1},{id:"year",days:365,bonus:10,usd:18,hidden:!1}],custom:{perMonthUsd:2,bonus:3,min:2,max:12,hidden:!1},discounts:{POOL20:{pct:20,site:!0}},methods:[{id:"binance",
enabled:!0,payTo:"478981555",payLink:"",payName:""},{id:"stars",enabled:!0,payTo:"",payLink:"",payName:"",rate:100},{id:"paypal",enabled:!0,payTo:"moahmedmahmoudah00@gmail.com",payLink:"https://paypal.me/MOHAMEDABDELGALIL00",payName:""},{id:"redotpay",enabled:!0,payTo:"1323102761",payLink:"",payName:""},
{id:"vodafone",enabled:!0,payTo:"01093532277",payLink:"",payName:""}],links:{telegramUser:"PoolAim_Easy",channel:"https://t.me/PoolAimEasy"},texts:{}},J=(n,o,l)=>Number.isInteger(n)&&n>=o&&n<=l,Tn=(n,o)=>typeof n=="number"&&isFinite(n)&&n>=0&&n<=o&&Math.round(n*100)===Math.round(n*100*1e6)/1e6,$e=(n,
o,l=!1)=>typeof n=="string"&&n.trim().length<=o&&!/[<>]/.test(n)&&!(l?/[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]/:/[\x01-\x1f\x7f]/).test(n);function Wt(n){if(!Array.isArray(n)||n.length<1||n.length>10)return null;let o=new Set,l=[];for(let _ of n){if(!_||typeof _!="object"||!Ht.includes(_.id)||o.has(_.id))return null;
o.add(_.id);let b=_.hidden===!0;if(!J(_.days,1,3650)||!J(_.bonus??0,0,365)||!Tn(_.usd,1e3)||!b&&!(_.usd>0))return null;l.push({id:_.id,days:_.days,bonus:_.bonus??0,usd:_.usd,hidden:b})}return l.some(_=>!_.hidden)?l:null}function zt(n){if(!n||typeof n!="object")return null;let o=n.hidden===!0;return!Tn(n.perMonthUsd,
1e3)||!o&&!(n.perMonthUsd>0)||!J(n.bonus??0,0,365)||!J(n.min,1,24)||!J(n.max,1,24)||n.max<n.min?null:{perMonthUsd:n.perMonthUsd,bonus:n.bonus??0,min:n.min,max:n.max,hidden:o}}function Gt(n){if(!n||typeof n!="object"||Array.isArray(n))return null;let o=Object.keys(n);if(o.length>50)return null;let l={};
for(let _ of o){let b=n[_];if(!/^[A-Z0-9]{3,20}$/.test(_)||!b||typeof b!="object"||!J(b.pct,1,90))return null;l[_]={pct:b.pct,site:b.site===!0}}return l}function Yt(n){if(!Array.isArray(n)||n.length<1||n.length>5)return null;let o=new Set,l=[];for(let _ of n){if(!_||typeof _!="object"||!ne[_.id]||o.has(_.id))return null;
if(o.add(_.id),_.id==="stars"){let v=_.rate===void 0||_.rate===null?100:_.rate;if(!J(v,10,1e3))return null;l.push({id:"stars",enabled:_.enabled!==!1,payTo:"",payLink:"",payName:"",rate:v});continue}let b=typeof _.payTo=="string"?_.payTo.trim():"",g=typeof _.payLink=="string"?_.payLink.trim():"",S=typeof _.payName=="string"?_.payName.trim():"";
if(!$e(b,120)||b.length<3||!$e(g,300)||!$e(S,60)||g&&!/^https:\/\/[^\s"'<>]{4,}$/.test(g))return null;l.push({id:_.id,enabled:_.enabled!==!1,payTo:b,payLink:g,payName:S})}return l.some(_=>_.enabled)?l:null}function Kt(n){return!n||typeof n!="object"||!/^[A-Za-z][A-Za-z0-9_]{4,31}$/.test(String(n.telegramUser||""))||!/^https:\/\/t\.me\/[A-Za-z0-9_+/]{3,64}$/.test(String(n.channel||""))?null:{telegramUser:n.telegramUser,
channel:n.channel}}function Zt(n){if(!n||typeof n!="object"||Array.isArray(n))return null;let o={};for(let l of Object.keys(n)){if(!te.includes(l))return null;let _=n[l];if(!_||typeof _!="object")return null;let b={};for(let g of["ar","en"])if(!(_[g]===void 0||_[g]===null||_[g]==="")){if(!$e(_[g],1500,
!0))return null;b[g]=_[g].trim()}Object.keys(b).length&&(o[l]=b)}return o}var ze={plans:Wt,custom:zt,discounts:Gt,methods:Yt,links:Kt,texts:Zt},Ge=(n,o)=>ze[n]?ze[n](o):null;function Ye(n){let o=n&&typeof n=="object"?n:{},l={};for(let k of Object.keys(ze)){let m=o[k]===void 0?null:Ge(k,o[k]);l[k]=m||structuredClone(An[k])}for(let k of An.methods)l.methods.some(m=>m.id===k.id)||l.methods.push({...k,
enabled:!1});let _=l.plans.filter(k=>!k.hidden&&k.usd>0),b=l.custom.hidden||!(l.custom.perMonthUsd>0)?null:l.custom,g=l.methods.map(k=>({...ne[k.id],...k})),S={};for(let[k,m]of Object.entries(l.discounts))S[k]=m.pct;let v={supportUser:l.links.telegramUser,support:"https://t.me/"+l.links.telegramUser,
channel:l.links.channel},T=o.fx&&typeof o.fx=="object"?o.fx:null,D=T&&Number(T.egp)>10&&Number(T.egp)<1e3&&Number(T.at)>0?{egp:Number(T.egp),at:Number(T.at)}:null;return{version:Number(o.version)||0,fx:D,raw:l,plans:_,custom:b,discounts:S,methods:g,activeMethods:g.filter(k=>k.enabled),links:v,texts:l.texts,
planById:k=>_.find(m=>m.id===k)||null,methodById:k=>g.find(m=>m.id===k)||null,customPlan(k){if(!b)return null;let m=Number(k);return!Number.isInteger(m)||m<b.min||m>b.max?null:{id:"custom",months:m,days:30*m,bonus:b.bonus,usd:Math.round(b.perMonthUsd*m*100)/100}}}}function we(n,o){let l=Math.min(Math.max(Number(o)||0,
0),90);return Math.round(n.usd*(100-l))/100}function Ke(n,o,l){if(n.cur==="XTR"){let g=Number.isInteger(n.rate)&&n.rate>=10&&n.rate<=1e3?n.rate:100,S=Math.max(1,Math.ceil(o*g-1e-6));return{amount:S,cur:"XTR",text:`${S} ⭐`}}if(n.cur==="EGP"){let g=Math.max(1,Math.ceil(o*(Number(l)||H.fallbackEgp)-1e-6));
return{amount:g,cur:"EGP",text:`${g} EGP`}}let _=Math.round(o*100)/100,b=Number.isInteger(_)?String(_):_.toFixed(2);return{amount:_,cur:n.cur,text:n.cur==="USDT"?`${b} USDT`:`$${b}`}}function Dn(n,o){return n.payLink?/^https:\/\/(www\.)?paypal\.me\/[A-Za-z0-9_.-]+\/?$/i.test(n.payLink)&&o.cur==="USD"?n.payLink.replace(/\/$/,
"")+"/"+o.amount+"USD":n.payLink:""}var f=n=>String(n??"").replace(/&/g,"&amp;").replace(/</g,"&lt;").replace(/>/g,"&gt;").replace(/"/g,"&quot;"),Ze=n=>n.pay_currency==="XTR"?`${Number(n.pay_amount)} ⭐`:`${f(n.pay_amount)} ${f(n.pay_currency)}`,Xt={choose_lang:"🌐 اختر اللغة / Choose your language",
welcome:n=>`👋 أهلاً <b>${f(n)}</b>!

مرحباً بك في البوت الرسمي لتطبيق <b>Pool Aim Easy</b> 🎱
خطوط تصويب دقيقة لـ 8 Ball Pool على أندرويد.

من هنا تشتري اشتراكك وتستلمه فوراً، وتتابع حالته، وتحمّل التطبيق، وتتواصل معنا.

اختر من القائمة:`,menu:"📋 القائمة الرئيسية — اختر ما تريد:",btn_buy:"🛒 شراء اشتراك",btn_prices:"💰 الأسعار",btn_faq:"❓ الأسئلة الشائعة",btn_status:"🔎 حالة اشتراكي",btn_orders:"🧾 طلباتي",btn_download:"📥 تحميل التطبيق",btn_guide:"📖 طريقة التفعيل",btn_support:"💬 الدعم الفني",btn_channel:"📢 القناة الرسمية",
btn_lang:"🌐 English",btn_admin:"👑 لوحة المدير",btn_back:"⬅️ رجوع",btn_home:"🏠 القائمة الرئيسية",btn_cancel:"❌ إلغاء",btn_methods:"💳 طرق الدفع",plans_title:n=>`🛒 <b>اختر الباقة</b>

كل باقة تأتي مع أيام هدية مجانية 🎁${n?`
✅ كود الخصم <b>${f(n.code)}</b> مُطبّق (خصم ${n.pct}%)`:""}`,plans_dev:n=>`📱 سيُفعَّل الاشتراك مباشرة على جهازك <b>${f(n)}</b> بعد الدفع.`,dev_link_unknown:"❌ لم نجد جهازك بعد. افتح التطبيق مرة واحدة وهو متصل بالإنترنت، ثم اضغط زر «اشترِ عبر البوت» مرة أخرى.",plan_label:{day:"يوم",week:"أسبوع",month:"شهر",
m3:"3 أشهر",m6:"6 أشهر",year:"سنة"},plan_btn:(n,o,l)=>`${n} • ${o}$${l?` (+${l} يوم هدية)`:""}`,btn_custom:"📅 مدة مخصصة (بالأشهر)",btn_discount:"🎟 لدي كود خصم",custom_title:(n,o)=>`📅 <b>اختر عدد الأشهر</b>

سعر الشهر ${n}$ + ${o} أيام هدية.`,months:n=>`${n} أشهر`,ask_discount:"🎟 أرسل كود الخصم:",discount_ok:(n,o)=>`✅ تم تطبيق الكود <b>${f(n)}</b> — خصم ${o}%`,discount_bad:"❌ هذا الكود غير صحيح.",methods_title:(n,o)=>`💳 <b>اختر وسيلة الدفع</b>

الباقة: ${n}
السعر: <b>${o}$</b>

⚡ = تفعيل فوري تلقائي`,method_btn:(n,o,l)=>`${l?"⚡ ":""}${n} • ${o}${l?" (تفعيل فوري)":""}`,delivery_title:`🎁 <b>كيف تريد استلام الاشتراك؟</b>

🔑 <b>مفتاح تفعيل:</b> تُدخله في التطبيق متى شئت (يصلح أيضاً كهدية لشخص آخر).
📱 <b>رقم الجهاز:</b> يُفعَّل الاشتراك على جهازك مباشرة بدون أي خطوة.`,btn_key:"🔑 مفتاح تفعيل",btn_device:"📱 تفعيل مباشر برقم جهازي (ID)",ask_device:`📱 أرسل <b>رقم جهازك (ID)</b> المكوّن من 6 أرقام.

تجده في التطبيق داخل «الملف الشخصي» بجانب كلمة ID.`,device_bad:"❌ الرقم يجب أن يكون 6 أرقام. أرسله مرة أخرى:",device_unknown:"❌ لم نجد جهازاً بهذا الرقم. افتح التطبيق مرة واحدة على الأقل ثم أرسل الرقم الظاهر فيه:",plan_text:(n,o,l)=>`${n} (${o} يوم${l?` + ${l} هدية`:""})`,sales_paused:"⏸ البيع متوقف مؤقتاً. تابع القناة الرسمية أو تواصل مع الدعم.",
order_box:(n,o,l,_,b,g)=>`🧾 <b>طلب رقم #${n.id}</b>

📦 الباقة: ${o}
💰 المبلغ المطلوب: <b>${f(_)}</b>
💳 وسيلة الدفع: ${f(l)}
📥 ${g}

حوّل المبلغ إلى:
<code>${f(b)}</code>
<i>(اضغط على الرقم لنسخه)</i>`,deliver_key:"الاستلام: مفتاح تفعيل",deliver_device:n=>`الاستلام: تفعيل مباشر للجهاز <b>${f(n)}</b>`,pay_steps_auto:`

⚡ <b>بعد التحويل:</b> افتح تفاصيل التحويل في Binance وانسخ <b>رقم الطلب (Order ID)</b> ثم أرسله هنا في رسالة.
سنتحقق منه تلقائياً ونسلّمك فوراً ✅

⚠️ حوّل المبلغ كاملاً بعملة USDT.`,pay_steps_manual:`

📸 <b>بعد التحويل:</b> أرسل هنا <b>صورة إيصال الدفع</b>، واكتب <b>رقم العملية</b> في تعليق الصورة (أو أرسله بعدها في رسالة).
ستتم المراجعة وتسليمك هنا في أقرب وقت ✅`,btn_paylink:"💳 ادفع الآن عبر PayPal",btn_pay_stars:n=>`ادفع ${n} ⭐`,btn_resend_invoice:"⭐ إرسال فاتورة النجوم مرة أخرى",inv_title:n=>`Pool Aim Easy • ${n}`,inv_label:"اشتراك Pool Aim Easy",inv_desc:(n,o,l)=>`طلب #${n}
${o}
${l}
يصلك الاشتراك هنا فوراً بعد الدفع.
بالدفع أنت توافق على شروط الشراء (/terms).`,inv_key:"الاستلام: مفتاح تفعيل",inv_device:n=>`الاستلام: تفعيل الجهاز ${n}`,stars_use_button:`⭐ هذا الطلب يُدفع بنجوم تليجرام: اضغط زر «ادفع» في الفاتورة وسيصلك الاشتراك هنا فوراً.
لا حاجة لإرسال صور أو أرقام عمليات.`,stars_failed:"⚠️ تعذّر إنشاء فاتورة النجوم الآن. حاول بعد قليل أو اختر وسيلة دفع أخرى.",stars_note:n=>`⭐ الدفع بنجوم تليجرام متاح: كل 1$ = ${n} ⭐ (تفعيل فوري).`,stars_refunded:n=>`↩️ أعدنا ${n} ⭐ إلى حسابك، لأن هذا الطلب لم يعد متاحاً للدفع (أُلغي أو دُفع من قبل).
يمكنك بدء طلب جديد في أي وقت.`,stars_refund_wait:n=>`⚠️ وصلتنا ${n} ⭐ لكن هذا الطلب لم يعد متاحاً. أبلغنا فريق الدعم وستُعاد النجوم إلى حسابك قريباً.`,pcq:{order:"هذا الطلب غير موجود. ابدأ طلباً جديداً من «شراء اشتراك».",closed:"هذا الطلب لم يعد مفتوحاً (أُلغي أو دُفع أو انتهت مهلته). ابدأ طلباً جديداً.",
amount:"قيمة الطلب تغيّرت. ابدأ طلباً جديداً.",device:"رقم الجهاز في هذا الطلب لم يعد موجوداً. ابدأ طلباً جديداً.",banned:"لا يمكن إتمام هذا الدفع.",currency:"عملة الدفع غير صحيحة.",error:"تعذّر التحقق من الطلب الآن. حاول مرة أخرى بعد قليل."},btn_terms:"📜 شروط الشراء",terms_text:`📜 <b>شروط الشراء</b>

• الاشتراك منتج رقمي يُسلَّم فوراً بعد تأكيد الدفع: مفتاح تفعيل أو تفعيل مباشر لرقم جهازك.
• المفتاح يعمل مرة واحدة على جهاز واحد، والاشتراك مرتبط بالجهاز المفعَّل عليه.
• عند التجديد تُضاف الأيام فوق مدتك المتبقية.
• لا يُسترجع المبلغ بعد التسليم، إلا إذا لم يعمل الاشتراك وتعذّر علينا حل المشكلة.
• إن وصلنا دفع بالنجوم لطلب لم يعد متاحاً تُعاد النجوم تلقائياً.
• يُمنع بيع المفاتيح أو مشاركتها، ويحق لنا إيقاف الاشتراك عند المخالفة أو التلاعب بالدفع.

الشروط الكاملة على الموقع الرسمي. لمشكلات الدفع: /paysupport`,paysupport_text:`💳 <b>دعم المدفوعات</b>

لأي مشكلة في الدفع أو التسليم (بالنجوم أو بأي وسيلة أخرى) راسلنا من زر «اكتب رسالتك هنا»، واذكر <b>رقم الطلب</b> من «طلباتي».

ℹ️ دعم تليجرام لا يستطيع المساعدة في مشتريات هذا البوت؛ فريقنا هو من يتابعها مباشرة.`,btn_cancel_order:"❌ إلغاء الطلب",btn_manual:"📸 إرسال الإيصال للمراجعة اليدوية",btn_resume:n=>`💳 متابعة دفع الطلب #${n}`,order_cancelled:"تم إلغاء الطلب.",checking:"⏳ جارِ التحقق من الدفع...",tx_bad:"❌ هذا لا يبدو رقم عملية صحيحاً. انسخ <b>رقم الطلب (Order ID)</b> من تفاصيل التحويل وأرسله هنا:",
tx_not_found:n=>`🔎 لم نجد هذا التحويل في حسابنا بعد.

• تأكد أنك نسخت <b>رقم الطلب (Order ID)</b> وليس رقماً آخر.
• إن حوّلت للتو، انتظر دقيقة وأرسله مرة أخرى.${n>0?`

المحاولات المتبقية: ${n}`:""}`,tx_low:(n,o)=>`⚠️ المبلغ الذي وصلنا (${f(n)}) أقل من المطلوب (${f(o)}). أرسل الإيصال للمراجعة اليدوية أو تواصل مع الدعم.`,tx_currency:n=>`⚠️ وصلنا التحويل بعملة ${f(n)} والمطلوب USDT. أرسل الإيصال للمراجعة اليدوية.`,tx_old:"⚠️ هذا التحويل أقدم من الطلب. أرسل الإيصال للمراجعة اليدوية.",
tx_used:"⛔ رقم العملية هذا استُخدم من قبل.",tx_unavailable:"⚠️ التحقق التلقائي غير متاح الآن. أرسل <b>صورة الإيصال</b> مع <b>رقم العملية</b> وسنراجعه يدوياً بسرعة.",too_many_attempts:"⚠️ تجاوزت عدد المحاولات. أرسل <b>صورة الإيصال</b> مع <b>رقم العملية</b> للمراجعة اليدوية.",ask_receipt:"📸 أرسل الآن <b>صورة إيصال الدفع</b> واكتب <b>رقم العملية</b> في تعليق الصورة:",
ask_txid_after_receipt:"✍️ تم استلام الصورة. أرسل الآن <b>رقم العملية</b> (Transaction ID) في رسالة (6 أحرف أو أرقام على الأقل):",review_sent:n=>`✅ تم إرسال طلبك <b>#${n}</b> للمراجعة.
سيصلك الاشتراك هنا فور تأكيد الدفع. يمكنك متابعة حالته من «طلباتي».`,need_receipt_photo:"📸 أرسل صورة الإيصال (صورة أو ملف صورة/PDF).",receipt_used:"⛔ صورة الإيصال هذه استُخدمت في طلب آخر. أرسل إيصال هذه الدفعة.",too_many_pending:"⏳ لديك 3 طلبات قيد المراجعة بالفعل. انتظر حتى تتم مراجعتها أو تواصل مع الدعم.",
delivered_key:n=>`🎉 <b>تم تأكيد الدفع! طلب #${n.id}</b>

🔑 مفتاح التفعيل (${n.total_days} يوم):
<code>${f(n.key)}</code>
<i>(اضغط على المفتاح لنسخه)</i>

<b>طريقة التفعيل:</b>
1. افتح تطبيق Pool Aim Easy.
2. اضغط زر «Entry Key» (من «الملف الشخصي» أو نافذة الاشتراك).
3. الصق المفتاح واضغط تفعيل ✅

⚠️ المفتاح يعمل مرة واحدة على جهاز واحد.`,delivered_device:(n,o)=>`🎉 <b>تم تأكيد الدفع! طلب #${n.id}</b>

✅ تم تفعيل اشتراك جهازك <b>${f(n.public_id)}</b>
صالح حتى: <b>${f(o)}</b>

أعد فتح التطبيق ليظهر الاشتراك.`,rejected:n=>`❌ تم رفض طلبك <b>#${n}</b> لعدم تأكيد الدفع.
إن كنت دفعت فعلاً تواصل مع الدعم وأرسل الإيصال.`,status_ask:"🔎 أرسل <b>رقم جهازك (ID)</b> المكوّن من 6 أرقام لمعرفة حالة اشتراكك:",status_pro:(n,o,l)=>`✅ الجهاز <b>${f(n)}</b>: <b>مشترك</b>
ينتهي في: <b>${f(o)}</b> (باقي ${l} يوم)`,status_lifetime:n=>`✅ الجهاز <b>${f(n)}</b>: <b>اشتراك دائم</b> ♾️`,status_free_all:n=>`🎁 الجهاز <b>${f(n)}</b>: كل الميزات مفتوحة مجاناً للجميع حالياً.`,status_free:n=>`❌ الجهاز <b>${f(n)}</b>: <b>غير مشترك</b>`,status_inactive:n=>`⛔ الجهاز <b>${f(n)}</b> موقوف. تواصل مع الدعم.`,
status_not_found:"❌ لم نجد جهازاً بهذا الرقم. تأكد من الرقم الظاهر في التطبيق.",status_limited:"⏳ حاولت كثيراً. انتظر ساعة ثم حاول مرة أخرى.",orders_title:"🧾 <b>آخر طلباتك</b>",orders_empty:"لا توجد طلبات بعد.",st:{awaiting_payment:"⏳ بانتظار الدفع",pending_review:"🕐 قيد المراجعة",delivered:"✅ تم التسليم",
rejected:"❌ مرفوض",cancelled:"🚫 ملغي",expired:"⌛ انتهت مهلته"},download_text:n=>`📥 <b>تحميل Pool Aim Easy</b>

${n?`الإصدار: <b>v${f(n.version)}</b>${n.sizeMB?` • ${f(n.sizeMB)} MB`:""}
`:""}يعمل على Android 8.0 فما فوق.

اضغط الزر لفتح صفحة التحميل، ثم زر Download.`,btn_dl:"📥 تحميل APK",btn_site:"🌐 الموقع الرسمي",guide_text:`📖 <b>طريقة التثبيت والتفعيل</b>

1️⃣ حمّل التطبيق من زر «تحميل التطبيق» وثبّته (اسمح بالتثبيت من هذا المصدر إن طُلب).
2️⃣ افتح التطبيق، وامنحه صلاحية الظهور فوق التطبيقات.
3️⃣ اشترِ اشتراكاً من هنا واختر:
   🔑 <b>مفتاح</b>: الصقه في التطبيق من زر «Entry Key».
   📱 <b>رقم الجهاز</b>: يُفعَّل اشتراكك تلقائياً دون أي خطوة.
4️⃣ افتح 8 Ball Pool واضغط «تشغيل» في التطبيق 🎱

رقم جهازك (ID) تجده في «الملف الشخصي» داخل التطبيق.`,prices_text:(n,o,l)=>`💰 <b>أسعار الاشتراك</b>

${n.join(`
`)}${o?`

📅 <b>مدة مخصصة:</b> ${o}`:""}
${l}

🎟 إن كان لديك كود خصم أدخله أثناء الشراء.
♻️ عند التجديد تُضاف الأيام فوق مدتك المتبقية.`,price_line:(n,o,l,_,b)=>`• <b>${n}</b>: ${o}$ — ${l} يوم${_?` + ${_} هدية 🎁`:""} (≈ ${b} جنيه)`,custom_line:(n,o,l,_)=>`${n}$ للشهر + ${o} أيام هدية (من ${l} إلى ${_} أشهر)`,egp_note:"💱 السعر بالجنيه تقريبي حسب سعر الصرف الحالي، ويظهر المبلغ الدقيق عند الدفع.",
methods_text:n=>`💳 <b>طرق الدفع المتاحة</b>

${n.join(`
`)}

<b>الخطوات:</b>
1. «شراء اشتراك» ← اختر الباقة ← وسيلة الدفع ← طريقة الاستلام.
2. تظهر لك بيانات التحويل والمبلغ الدقيق.
3. بعد التحويل: أرسل <b>رقم الطلب</b> (Binance)، أو <b>صورة الإيصال + رقم العملية</b> (باقي الوسائل).
4. يصلك الاشتراك هنا في نفس المحادثة ✅`,method_line:(n,o,l)=>`• <b>${f(n)}</b> (${o}) — ${l?"⚡ تفعيل فوري تلقائي":"📸 مراجعة الإيصال"}`,faq_title:`❓ <b>الأسئلة الشائعة</b>

اختر سؤالك:`,faq:{prices:["💰 كم الأسعار؟",null],methods:["💳 ما طرق الدفع؟",null],activate:["📖 كيف أفعّل الاشتراك؟",null],time:["⏱ متى يصلني الاشتراك؟",`⏱ <b>متى يصلني الاشتراك؟</b>

⭐ <b>نجوم تليجرام:</b> فوراً بعد الدفع مباشرة.
⚡ <b>Binance Pay:</b> فوراً خلال ثوانٍ بعد إرسال رقم الطلب.
📸 <b>باقي الوسائل:</b> بعد مراجعة الإيصال يدوياً، ويصلك هنا مباشرة.

تابع حالة طلبك من «طلباتي».`],keydev:["🔑 الفرق بين المفتاح ورقم الجهاز؟",`🔑 <b>المفتاح أم رقم الجهاز؟</b>

🔑 <b>المفتاح:</b> كود تُدخله في التطبيق من زر «Entry Key» متى شئت، ويصلح هدية لشخص آخر. يعمل مرة واحدة على جهاز واحد.

📱 <b>رقم الجهاز (ID):</b> نفعّل الاشتراك على جهازك مباشرة بعد تأكيد الدفع، بدون أي خطوة منك.`],devid:["📱 أين أجد رقم جهازي؟",`📱 <b>رقم الجهاز (ID)</b>

افتح التطبيق ← «الملف الشخصي» ← الرقم المكوّن من 6 أرقام بجانب كلمة ID.

الاشتراك مرتبط بهذا الجهاز. إن غيّرت هاتفك تواصل مع الدعم.`],renew:["♻️ ماذا يحدث عند التجديد؟",`♻️ <b>التجديد</b>

عند شراء اشتراك جديد وأنت مشترك، تُضاف الأيام الجديدة فوق مدتك المتبقية، فلا تخسر أي يوم.`],problem:["⚠️ دفعت ولم يصلني شيء",`⚠️ <b>دفعت ولم يصلني الاشتراك</b>

1. افتح «طلباتي» وتأكد من حالة الطلب.
2. <b>بانتظار الدفع:</b> أرسل رقم الطلب (Binance) أو صورة الإيصال مع رقم العملية.
3. <b>قيد المراجعة:</b> سيصلك قريباً.
4. <b>مرفوض</b> أو أي مشكلة أخرى: راسل الدعم وأرسل الإيصال.`],android:["🤖 ما متطلبات التطبيق؟",`🤖 <b>المتطلبات</b>

• هاتف أندرويد بإصدار 8.0 فما فوق.
• السماح للتطبيق بالظهور فوق التطبيقات.
• التحميل من الموقع الرسمي فقط.`]},support_title:`💬 <b>الدعم الفني</b>

✉️ اكتب رسالتك هنا وسيرد عليك فريق الدعم داخل البوت.
💬 أو راسلنا مباشرة على تليجرام.`,btn_sup_write:"✉️ اكتب رسالتك هنا",btn_sup_direct:"💬 محادثة مباشرة",sup_ask:`✉️ اكتب رسالتك الآن (نص، أو صورة مع وصف، أو رسالة صوتية).

لإلغاء الرسالة اضغط «إلغاء».`,sup_sent:"✅ وصلت رسالتك للدعم، وسيصلك الرد هنا.",sup_limited:"⏳ أرسلت رسائل كثيرة. انتظر قليلاً ثم حاول مرة أخرى، أو راسلنا مباشرة.",sup_bad_type:"📝 أرسل نصاً أو صورة أو رسالة صوتية فقط.",sup_failed:"⚠️ تعذّر إرسال رسالتك الآن. راسلنا مباشرة من زر «محادثة مباشرة».",from_admin:"💬 <b>رسالة من فريق الدعم:</b>",
btn_reply_admin:"↩️ رد على الدعم",btn_sup_more:"✉️ إرسال رسالة أخرى",unknown:`لم أفهم رسالتك 🤔
اختر من القائمة، أو اضغط «الأسئلة الشائعة»، أو «الدعم الفني» لتراسلنا:`,rate_limited:"⏳ رسائل كثيرة جداً، انتظر دقيقة.",error:"⚠️ حدث خطأ مؤقت. حاول مرة أخرى بعد قليل.",too_many_orders:"⚠️ أنشأت طلبات كثيرة اليوم. تواصل مع الدعم إن احتجت مساعدة.",myid:n=>`🆔 رقمك في تليجرام: <code>${n}</code>`,expired_order:"⏳ هذا الطلب لم يعد مفتوحاً. ابدأ طلباً جديداً من «شراء اشتراك»."},
Vt={choose_lang:"🌐 اختر اللغة / Choose your language",welcome:n=>`👋 Hi <b>${f(n)}</b>!

Welcome to the official <b>Pool Aim Easy</b> bot 🎱
Accurate aim lines for 8 Ball Pool on Android.

Buy your subscription and get it instantly, check its status, download the app and contact us — all here.

Pick an option:`,menu:"📋 Main menu — pick an option:",btn_buy:"🛒 Buy a subscription",btn_prices:"💰 Prices",btn_faq:"❓ FAQ",btn_status:"🔎 My subscription",btn_orders:"🧾 My orders",btn_download:"📥 Download the app",btn_guide:"📖 How to activate",btn_support:"💬 Support",btn_channel:"📢 Official channel",
btn_lang:"🌐 العربية",btn_admin:"👑 Admin panel",btn_back:"⬅️ Back",btn_home:"🏠 Main menu",btn_cancel:"❌ Cancel",btn_methods:"💳 Payment methods",plans_title:n=>`🛒 <b>Choose a plan</b>

Every plan comes with free bonus days 🎁${n?`
✅ Code <b>${f(n.code)}</b> applied (${n.pct}% off)`:""}`,plans_dev:n=>`📱 Your subscription will be activated directly on device <b>${f(n)}</b> after payment.`,dev_link_unknown:"❌ We can't find your device yet. Open the app once while online, then tap “Buy via bot” again.",plan_label:{day:"1 day",week:"1 week",
month:"1 month",m3:"3 months",m6:"6 months",year:"1 year"},plan_btn:(n,o,l)=>`${n} • $${o}${l?` (+${l} free days)`:""}`,btn_custom:"📅 Custom length (months)",btn_discount:"🎟 I have a discount code",custom_title:(n,o)=>`📅 <b>Choose the number of months</b>

$${n} per month + ${o} free days.`,months:n=>`${n} months`,ask_discount:"🎟 Send your discount code:",discount_ok:(n,o)=>`✅ Code <b>${f(n)}</b> applied — ${o}% off`,discount_bad:"❌ That code isn't valid.",methods_title:(n,o)=>`💳 <b>Choose a payment method</b>

Plan: ${n}
Price: <b>$${o}</b>

⚡ = instant automatic activation`,method_btn:(n,o,l)=>`${l?"⚡ ":""}${n} • ${o}${l?" (instant)":""}`,delivery_title:`🎁 <b>How would you like to receive it?</b>

🔑 <b>Activation key:</b> enter it in the app whenever you like (works as a gift too).
📱 <b>Device ID:</b> we activate your device directly, no steps needed.`,btn_key:"🔑 Activation key",btn_device:"📱 Activate my device ID directly",ask_device:`📱 Send your <b>6-digit device ID</b>.

You'll find it in the app under “Profile”, next to “ID”.`,device_bad:"❌ The ID must be 6 digits. Send it again:",device_unknown:"❌ No device has that ID. Open the app at least once, then send the ID it shows:",plan_text:(n,o,l)=>`${n} (${o} days${l?` + ${l} free`:""})`,sales_paused:"⏸ Sales are paused for now. Follow the official channel or contact support.",
order_box:(n,o,l,_,b,g)=>`🧾 <b>Order #${n.id}</b>

📦 Plan: ${o}
💰 Amount to pay: <b>${f(_)}</b>
💳 Method: ${f(l)}
📥 ${g}

Send the payment to:
<code>${f(b)}</code>
<i>(tap to copy)</i>`,deliver_key:"Delivery: activation key",deliver_device:n=>`Delivery: direct activation of device <b>${f(n)}</b>`,pay_steps_auto:`

⚡ <b>After paying:</b> open the transfer details in Binance, copy the <b>Order ID</b> and send it here as a message.
We'll verify it automatically and deliver instantly ✅

⚠️ Send the full amount in USDT.`,pay_steps_manual:`

📸 <b>After paying:</b> send a <b>screenshot of the receipt</b> here with the <b>transaction ID</b> in the photo caption (or send it right after).
We'll review it and deliver here as soon as possible ✅`,btn_paylink:"💳 Pay now with PayPal",btn_pay_stars:n=>`Pay ${n} ⭐`,btn_resend_invoice:"⭐ Send the Stars invoice again",inv_title:n=>`Pool Aim Easy • ${n}`,inv_label:"Pool Aim Easy subscription",inv_desc:(n,o,l)=>`Order #${n}
${o}
${l}
Your subscription arrives here right after payment.
By paying you accept the purchase terms (/terms).`,inv_key:"Delivery: activation key",inv_device:n=>`Delivery: activate device ${n}`,stars_use_button:`⭐ This order is paid with Telegram Stars: tap “Pay” on the invoice and your subscription arrives here instantly.
No screenshots or transaction IDs needed.`,stars_failed:"⚠️ Couldn't create the Stars invoice right now. Try again shortly or pick another payment method.",stars_note:n=>`⭐ Telegram Stars accepted: $1 = ${n} ⭐ (instant activation).`,stars_refunded:n=>`↩️ We returned ${n} ⭐ to your account because this order was no longer open for payment (cancelled or already paid).
You can start a new order anytime.`,stars_refund_wait:n=>`⚠️ We received ${n} ⭐ but this order is no longer open. Our support team has been notified and will return your Stars shortly.`,pcq:{order:"This order doesn't exist. Start a new one from “Buy a subscription”.",closed:"This order is no longer open (cancelled, paid or expired). Please start a new order.",
amount:"The order amount has changed. Please start a new order.",device:"The device ID in this order no longer exists. Please start a new order.",banned:"This payment can't be completed.",currency:"Wrong payment currency.",error:"Couldn't verify the order right now. Please try again shortly."},btn_terms:"📜 Purchase terms",
terms_text:`📜 <b>Purchase terms</b>

• The subscription is a digital product delivered right after payment is confirmed: an activation key or direct activation of your device ID.
• A key works once, on one device, and the subscription stays with the device it was activated on.
• When you renew, the new days are added on top of your remaining time.
• Payments aren't refunded after delivery, unless the subscription doesn't work and we can't fix it.
• If a Stars payment arrives for an order that's no longer open, the Stars are returned automatically.
• Keys may not be sold or shared; we may suspend a subscription for abuse or payment fraud.

Full terms are on the official website. Payment problems: /paysupport`,paysupport_text:`💳 <b>Payment support</b>

For any payment or delivery problem (Stars or any other method), message us with “Write your message here” and include your <b>order number</b> from “My orders”.

ℹ️ Telegram support can't help with purchases made in this bot; our team handles them directly.`,btn_cancel_order:"❌ Cancel order",btn_manual:"📸 Send the receipt for manual review",btn_resume:n=>`💳 Continue paying order #${n}`,order_cancelled:"Order cancelled.",checking:"⏳ Checking your payment...",
tx_bad:"❌ That doesn't look like a transaction ID. Copy the <b>Order ID</b> from the transfer details and send it here:",tx_not_found:n=>`🔎 We can't find this transfer in our account yet.

• Make sure you copied the <b>Order ID</b>, not another number.
• If you just paid, wait a minute and send it again.${n>0?`

Attempts left: ${n}`:""}`,tx_low:(n,o)=>`⚠️ The amount we received (${f(n)}) is less than required (${f(o)}). Send the receipt for manual review or contact support.`,tx_currency:n=>`⚠️ The transfer arrived in ${f(n)} but USDT is required. Send the receipt for manual review.`,tx_old:"⚠️ This transfer is older than the order. Send the receipt for manual review.",
tx_used:"⛔ This transaction ID has already been used.",tx_unavailable:"⚠️ Automatic checking isn't available right now. Send a <b>receipt screenshot</b> with the <b>transaction ID</b> and we'll review it quickly.",too_many_attempts:"⚠️ Too many attempts. Send a <b>receipt screenshot</b> with the <b>transaction ID</b> for manual review.",
ask_receipt:"📸 Now send a <b>screenshot of the receipt</b> with the <b>transaction ID</b> in the caption:",ask_txid_after_receipt:"✍️ Screenshot received. Now send the <b>transaction ID</b> as a message (at least 6 letters/digits):",review_sent:n=>`✅ Order <b>#${n}</b> was sent for review.
Your subscription will arrive here once the payment is confirmed. Track it from “My orders”.`,need_receipt_photo:"📸 Please send the receipt (a photo, or an image/PDF file).",receipt_used:"⛔ This receipt image was already used for another order. Send the receipt of this payment.",too_many_pending:"⏳ You already have 3 orders under review. Please wait for them or contact support.",
delivered_key:n=>`🎉 <b>Payment confirmed! Order #${n.id}</b>

🔑 Your activation key (${n.total_days} days):
<code>${f(n.key)}</code>
<i>(tap to copy)</i>

<b>How to activate:</b>
1. Open Pool Aim Easy.
2. Tap the “Entry Key” button (in “Profile” or the subscription window).
3. Paste the key and confirm ✅

⚠️ The key works once, on one device.`,delivered_device:(n,o)=>`🎉 <b>Payment confirmed! Order #${n.id}</b>

✅ Device <b>${f(n.public_id)}</b> is now subscribed
Valid until: <b>${f(o)}</b>

Reopen the app to see it.`,rejected:n=>`❌ Order <b>#${n}</b> was rejected because the payment couldn't be confirmed.
If you did pay, contact support with your receipt.`,status_ask:"🔎 Send your <b>6-digit device ID</b> to check your subscription:",status_pro:(n,o,l)=>`✅ Device <b>${f(n)}</b>: <b>subscribed</b>
Expires: <b>${f(o)}</b> (${l} days left)`,status_lifetime:n=>`✅ Device <b>${f(n)}</b>: <b>lifetime subscription</b> ♾️`,status_free_all:n=>`🎁 Device <b>${f(n)}</b>: all features are currently free for everyone.`,status_free:n=>`❌ Device <b>${f(n)}</b>: <b>not subscribed</b>`,status_inactive:n=>`⛔ Device <b>${f(n)}</b> is disabled. Contact support.`,
status_not_found:"❌ No device has that ID. Check the ID shown in the app.",status_limited:"⏳ Too many lookups. Please wait an hour.",orders_title:"🧾 <b>Your recent orders</b>",orders_empty:"No orders yet.",st:{awaiting_payment:"⏳ Awaiting payment",pending_review:"🕐 Under review",delivered:"✅ Delivered",
rejected:"❌ Rejected",cancelled:"🚫 Cancelled",expired:"⌛ Expired"},download_text:n=>`📥 <b>Download Pool Aim Easy</b>

${n?`Version: <b>v${f(n.version)}</b>${n.sizeMB?` • ${f(n.sizeMB)} MB`:""}
`:""}Works on Android 8.0 and newer.

Tap the button to open the download page, then tap Download.`,btn_dl:"📥 Download APK",btn_site:"🌐 Official website",guide_text:`📖 <b>Install and activate</b>

1️⃣ Download the app with “Download the app” and install it (allow installs from this source if asked).
2️⃣ Open the app and allow it to display over other apps.
3️⃣ Buy a subscription here and choose:
   🔑 <b>Key</b>: paste it in the app with the “Entry Key” button.
   📱 <b>Device ID</b>: your subscription turns on by itself.
4️⃣ Open 8 Ball Pool and tap “Start” in the app 🎱

Your device ID is in “Profile” inside the app.`,prices_text:(n,o,l)=>`💰 <b>Subscription prices</b>

${n.join(`
`)}${o?`

📅 <b>Custom length:</b> ${o}`:""}
${l}

🎟 Have a discount code? Enter it while buying.
♻️ When you renew, the new days are added on top of your remaining time.`,price_line:(n,o,l,_,b)=>`• <b>${n}</b>: $${o} — ${l} days${_?` + ${_} free 🎁`:""} (≈ ${b} EGP)`,custom_line:(n,o,l,_)=>`$${n} per month + ${o} free days (${l} to ${_} months)`,egp_note:"💱 EGP prices are approximate (live exchange rate); the exact amount is shown at checkout.",
methods_text:n=>`💳 <b>Payment methods</b>

${n.join(`
`)}

<b>Steps:</b>
1. “Buy a subscription” → plan → payment method → delivery.
2. You'll see the payment details and the exact amount.
3. After paying: send the <b>Order ID</b> (Binance), or the <b>receipt screenshot + transaction ID</b> (other methods).
4. Your subscription arrives right here ✅`,method_line:(n,o,l)=>`• <b>${f(n)}</b> (${o}) — ${l?"⚡ instant automatic activation":"📸 receipt review"}`,faq_title:`❓ <b>Frequently asked questions</b>

Pick a question:`,faq:{prices:["💰 How much does it cost?",null],methods:["💳 How can I pay?",null],activate:["📖 How do I activate?",null],time:["⏱ When will I get it?",`⏱ <b>When will I get my subscription?</b>

⭐ <b>Telegram Stars:</b> instantly, right after you pay.
⚡ <b>Binance Pay:</b> within seconds after you send the Order ID.
📸 <b>Other methods:</b> after we review your receipt, delivered right here.

Track your order from “My orders”.`],keydev:["🔑 Key or device ID?",`🔑 <b>Key or device ID?</b>

🔑 <b>Key:</b> a code you enter in the app with “Entry Key” whenever you like; works as a gift too. Works once, on one device.

📱 <b>Device ID:</b> we activate your device directly after the payment is confirmed, no steps needed.`],devid:["📱 Where is my device ID?",`📱 <b>Device ID</b>

Open the app → “Profile” → the 6-digit number next to “ID”.

Your subscription is linked to this device. If you change phones, contact support.`],renew:["♻️ What happens when I renew?",`♻️ <b>Renewing</b>

If you buy while still subscribed, the new days are added on top of your remaining time, so you never lose a day.`],problem:["⚠️ I paid but got nothing",`⚠️ <b>I paid but didn't get my subscription</b>

1. Open “My orders” and check the status.
2. <b>Awaiting payment:</b> send the Order ID (Binance) or the receipt with the transaction ID.
3. <b>Under review:</b> it will arrive soon.
4. <b>Rejected</b> or any other problem: message support with your receipt.`],android:["🤖 What are the requirements?",`🤖 <b>Requirements</b>

• An Android phone running 8.0 or newer.
• Allow the app to display over other apps.
• Download only from the official website.`]},support_title:`💬 <b>Support</b>

✉️ Write your message here and our team will reply inside the bot.
💬 Or chat with us directly on Telegram.`,btn_sup_write:"✉️ Write your message here",btn_sup_direct:"💬 Direct chat",sup_ask:`✉️ Type your message now (text, a photo with a caption, or a voice message).

Tap “Cancel” to stop.`,sup_sent:"✅ Your message reached support. The reply will arrive here.",sup_limited:"⏳ You've sent many messages. Please wait a bit, or chat with us directly.",sup_bad_type:"📝 Please send text, a photo or a voice message only.",sup_failed:"⚠️ Couldn't deliver your message right now. Please use “Direct chat”.",
from_admin:"💬 <b>Message from support:</b>",btn_reply_admin:"↩️ Reply to support",btn_sup_more:"✉️ Send another message",unknown:`I didn't get that 🤔
Pick from the menu, open the FAQ, or tap Support to message us:`,rate_limited:"⏳ Too many messages, please wait a minute.",error:"⚠️ Temporary error. Please try again shortly.",too_many_orders:"⚠️ You've created many orders today. Contact support if you need help.",myid:n=>`🆔 Your Telegram ID: <code>${n}</code>`,
expired_order:"⏳ This order is no longer open. Start a new one from “Buy a subscription”."},Jt={title:n=>`👑 <b>لوحة المدير</b>${n?`

⏸ <b>البيع متوقف حالياً</b> (العملاء لا يستطيعون إنشاء طلبات جديدة)`:""}`,stats:"📊 الإحصائيات",pending:"🧾 الطلبات المعلقة",recent:"💰 آخر المبيعات",find:"🔎 بحث عن عميل أو طلب",key:"🔑 توليد مفتاح",device:"📱 جهاز: بحث وتمديد",message:"✉️ مراسلة عميل",broadcast:"📣 رسالة جماعية",chpost:"📢 منشور للقناة",
pause:"⏸ إيقاف البيع مؤقتاً",resume:"▶️ تشغيل البيع",paused_now:"⏸ تم إيقاف البيع. الطلبات المفتوحة الحالية يمكن دفعها، لكن لا طلبات جديدة.",resumed_now:"▶️ تم تشغيل البيع.",back:"⬅️ لوحة المدير",cancel:"❌ إلغاء",stats_text:n=>`📊 <b>الإحصائيات</b>

👥 مستخدمو البوت: <b>${n.users}</b> (جدد آخر 24 ساعة: ${n.users_today})
🚫 محظورون: ${n.banned} • أوقفوا البوت: ${n.blocked}
🧾 بانتظار مراجعتك: <b>${n.pending}</b> • بانتظار الدفع: ${n.awaiting}

💰 آخر 24 ساعة: <b>${n.sold_today}</b> طلب • <b>${n.usd_today}$</b>
💰 7 أيام: <b>${n.sold_7d}</b> طلب • <b>${n.usd_7d}$</b>
💰 30 يوماً: <b>${n.sold_30d}</b> طلب • <b>${n.usd_30d}$</b> (تلقائي: ${n.auto_30d})
⭐ نجوم آخر 30 يوماً: <b>${n.stars_30d||0}</b>${n.stars_refund?`
⚠️ دفعات نجوم تنتظر الإعادة: <b>${n.stars_refund}</b>`:""}

📱 الأجهزة: <b>${n.devices}</b> • مشتركون الآن: <b>${n.devices_pro}</b> • متصلون: ${n.online}${n.sales_paused?`

⏸ البيع متوقف حالياً`:""}`,no_pending:"✅ لا توجد طلبات معلقة.",no_recent:"لا توجد مبيعات بعد.",recent_title:"💰 <b>آخر المبيعات</b>",recent_line:(n,o,l,_)=>`#${n.id} • ${o}
   ${Ze(n)} عبر ${f(l)} • ${n.decided_by==="auto"?"⚡ تلقائي":"👤 يدوي"} • ${f(_)}
   👤 ${f(n.first_name||"?")}${n.username?` @${f(n.username)}`:""} (<code>${n.tg_id}</code>)`,order_card:(n,o,l,_)=>`🧾 <b>طلب #${n.id}</b> — ${{pending_review:"قيد المراجعة",awaiting_payment:"بانتظار الدفع",delivered:"تم التسليم",rejected:"مرفوض",cancelled:"ملغي",expired:"منتهي"}[n.status]||f(n.status)}

👤 ${o}
📦 ${l}
💰 <b>${Ze(n)}</b> (${f(n.price_usd)}$) عبر ${f(_)}
${n.method==="stars"?"⭐ دفع بنجوم تليجرام (مؤكَّد من تليجرام)":`🔢 رقم العملية: <code>${f(n.txid||"-")}</code>`}
📥 ${n.delivery==="device"?`تفعيل الجهاز <b>${f(n.public_id)}</b>`:"مفتاح تفعيل"}`,warnings:n=>{let o=[];return n.warn_tx_rejected&&n.warn_tx_rejected.length&&o.push(`⚠️ نفس رقم العملية رُفض سابقاً في: ${n.warn_tx_rejected.map(l=>"#"+l).join(" ")}`),n.warn_receipt_rejected&&n.warn_receipt_rejected.length&&o.push(`⚠️ نفس صورة الإيصال رُفضت سابقاً في: ${n.warn_receipt_rejected.map(l=>"#"+l).join(" ")}`),
n.user_rejected>0&&o.push(`⚠️ لهذا العميل ${n.user_rejected} طلب مرفوض سابقاً`),o.push(`🧾 سجل العميل: ${n.user_delivered||0} مقبول • ${n.user_rejected||0} مرفوض`),n.status==="pending_review"&&o.push("🔍 قبل القبول: تأكد من وصول المبلغ فعلاً إلى حسابك برقم العملية هذا."),`

`+o.join(`
`)},approve:"✅ قبول وتسليم",reject:"❌ رفض",ban:"🚫 حظر",unban:"✅ رفع الحظر",msg_user:"✉️ مراسلة",profile:"👤 ملف العميل",done_approved:(n,o)=>`✅ تم تسليم الطلب #${n.id}${o?` (${f(o)})`:""}${n.key?`
🔑 <code>${f(n.key)}</code>`:""}`,done_rejected:n=>`❌ تم رفض الطلب #${n}`,notify_failed:"⚠️ تعذّر إرسال الرسالة للعميل (ربما أوقف البوت). أرسل له المفتاح يدوياً إن لزم.",already:n=>`الطلب #${n.id} حالته الآن: ${n.status}`,auto_sale:(n,o,l)=>`💰 <b>بيع تلقائي #${n.id}</b>
👤 ${o}
📦 ${l}
💵 ${Ze(n)}${n.delivery==="device"?`
📱 الجهاز ${f(n.public_id)}`:""}`,banned:n=>`🚫 تم حظر المستخدم <code>${n}</code>. لن يستطيع استخدام البوت.`,unbanned:n=>`✅ تم رفع الحظر عن المستخدم <code>${n}</code>.`,cannot_ban:"لا يمكن حظر مدير.",stars_refund_alert:(n,o,l,_,b)=>`${_?"↩️ <b>أُعيدت نجوم تلقائياً</b>":"⚠️ <b>دفعة نجوم تحتاج إعادة يدوية</b>"}
👤 ${n}
⭐ ${o} نجمة${b?` • طلب #${b}`:""}
السبب: ${f(Qt[l]||l)}`+(_?"":`

فشلت الإعادة التلقائية. اضغط الزر لإعادة المحاولة.`),rf_btn:"↩️ إعادة النجوم للعميل",rf_done:n=>`✅ أُعيدت ${n} ⭐ للعميل.`,rf_failed:n=>`⚠️ تعذّرت الإعادة: ${f(n||"خطأ غير معروف")}`,rf_already:"ℹ️ هذه الدفعة عولجت من قبل.",key_title:`🔑 <b>توليد مفتاح</b>
اختر عدد الأيام:`,key_custom:"✍️ أرسل عدد الأيام (1 إلى 3650):",key_made:(n,o)=>`🔑 مفتاح جديد (${o} يوم):
<code>${f(n)}</code>
<i>(اضغط لنسخه)</i>`,device_ask:"📱 أرسل رقم الجهاز (6 أرقام):",device_info:(n,o)=>`📱 <b>الجهاز ${f(n.public_id)}</b>
👤 الاسم: ${f(n.user_name||"-")}
⭐ ${n.lifetime?"اشتراك دائم":n.premium?`مشترك حتى ${o(n.premium_until)}`:"غير مشترك"}
${n.active?"🟢 مفعّل":"⛔ موقوف"} • آخر ظهور: ${o(n.last_seen)}
📦 إصدار: ${f(n.app_version||"-")}${n.note?`
📝 ${f(n.note)}`:""}`,device_not_found:"❌ لا يوجد جهاز بهذا الرقم.",extend:n=>`➕ ${n} يوم`,extended:(n,o)=>`✅ تم تمديد الجهاز ${f(n)} حتى ${f(o)}`,find_ask:`🔎 أرسل أحد التالي:
• رقم تليجرام للعميل
• اسم المستخدم مثل @name
• رقم الطلب مثل #25`,msg_ask_who:`✉️ لمن تريد إرسال الرسالة؟ أرسل:
• رقم تليجرام للعميل
• اسم المستخدم مثل @name
• رقم الطلب مثل #25`,find_none:"❌ لم أجد عميلاً أو طلباً بهذا. (العميل يجب أن يكون قد بدأ البوت)",user_card:(n,o)=>`👤 <b>${f(n.first_name||"?")}</b>${n.username?` @${f(n.username)}`:""}
🆔 <code>${n.tg_id}</code> • اللغة: ${n.lang||"-"}
📅 انضم: ${o(n.created_at)} • آخر نشاط: ${o(n.last_seen)}
${n.is_banned?"🚫 محظور":"🟢 غير محظور"}${n.blocked_bot?" • ⛔ أوقف البوت":""}${n.is_admin?" • 👑 مدير":""}

🧾 الطلبات: ${n.orders} • مقبول: ${n.delivered} • مرفوض: ${n.rejected} • قيد المراجعة: ${n.pending}
💵 إجمالي المدفوع: ${n.usd_total}$`,user_recent_line:(n,o)=>`#${n.id} • ${o} • ${f(n.status)}`,rp_ask:n=>`✍️ اكتب رسالتك إلى <b>${f(n.first_name||"?")}</b>${n.username?` @${f(n.username)}`:""} (<code>${n.tg_id}</code>)
نص أو صورة أو ملف أو رسالة صوتية.

⏱ ينتهي هذا الوضع بعد 15 دقيقة.`,rp_sent:n=>`✅ تم إرسال رسالتك إلى <code>${n}</code>.`,rp_failed:n=>`⚠️ تعذّر الإرسال إلى <code>${n}</code> (ربما أوقف البوت).`,rp_bad_type:"📝 أرسل نصاً أو صورة أو ملفاً أو رسالة صوتية أو فيديو.",sup_card:(n,o)=>`📩 <b>رسالة دعم</b>
👤 ${n}${o?`
🧾 آخر طلب: ${o}`:""}

⬆️ الرسالة أعلاه. اضغط «رد» للرد عليه داخل البوت.`,reply:"↩️ رد",bc_ask:"📣 أرسل نص الرسالة الجماعية (يصل لكل مستخدمي البوت غير المحظورين):",bc_preview:n=>`📣 <b>معاينة:</b>

${f(n)}

إرسال لكل المستخدمين؟`,cp_btn:{buy:{ar:"🛒 اشترِ الآن",en:"🛒 Buy now"},prices:{ar:"💰 الأسعار",en:"💰 Prices"},download:{ar:"📥 تحميل التطبيق",en:"📥 Download the app"},support:{ar:"💬 الدعم الفني",en:"💬 Support"}},cp_ask:n=>`📢 <b>منشور للقناة ${f(n)}</b>

أرسل المنشور الآن كما تريده أن يظهر في القناة:
• نص، أو صورة / فيديو / GIF / ملف مع وصف.
• رسالة واحدة فقط (لا ترسل ألبوم صور).
• التنسيق محفوظ كما هو (عريض، مائل، روابط، إيموجي).

بعدها ستظهر لك معاينة بالأزرار قبل النشر.`,cp_album:"🖼 أرسل صورة واحدة فقط مع الوصف (الألبوم لا يُنشر بالأزرار). أعد الإرسال:",cp_bad_type:"📝 أرسل نصاً أو صورة أو فيديو أو GIF أو ملفاً فقط:",cp_no_channel:"⚠️ رابط القناة في الإعدادات ليس قناة عامة (مثل https://t.me/PoolAimEasy). عدّله من ⚙️ الإعدادات ← الروابط.",
cp_panel:(n,o)=>`👆 <b>هذه معاينة المنشور</b> كما سيظهر في القناة ${f(n)}.

اختر الأزرار التي تظهر تحت المنشور (كل زر يفتح البوت مباشرة على صفحته)، ثم اضغط «نشر الآن».

${o.silent?"🔕 سيُنشر بدون إشعار للمشتركين.":"🔔 سيصل إشعار للمشتركين."}

<i>لتغيير المحتوى أرسل رسالة جديدة الآن.</i>`,cp_lang_btn:n=>`🌐 لغة الأزرار: ${n==="en"?"English":n==="both"?"عربي + English":"عربي"}`,cp_silent_on:"🔕 بدون إشعار",cp_silent_off:"🔔 بإشعار",cp_publish:"📢 نشر الآن في القناة",cp_retry:"🔁 إعادة المحاولة",cp_already:"ℹ️ هذا المنشور نُشر بالفعل أو قيد النشر الآن، فلن يُنشر مرة ثانية.",
cp_failed:n=>{let o=String(n||"");return`⚠️ <b>تعذّر النشر في القناة.</b>
${/not enough rights|administrator|CHAT_WRITE_FORBIDDEN|not a member|kicked|chat not found|CHAT_ADMIN_REQUIRED|need administrator/i.test(o)?"تأكد أن البوت مشرف في القناة ومعه صلاحية «نشر الرسائل» (Post Messages).":"حاول مرة أخرى بعد قليل."}${o?`

<code>${f(o.slice(0,200))}</code>`:""}`},cp_done:n=>`✅ <b>تم النشر في القناة ${f(n)}</b>`,cp_open:"👁 فتح المنشور",cp_new:"📢 منشور جديد",bc_send:"✅ إرسال الآن",bc_done:(n,o,l)=>`📣 تم الإرسال: ${n} • تعذّر: ${o}${l?`
لم ينتهِ الإرسال لكل المستخدمين بعد، اضغط «متابعة الإرسال».`:""}`,bc_continue:"▶️ متابعة الإرسال",bad_number:"❌ رقم غير صحيح. أرسل عدداً من 1 إلى 3650.",expired:"⏱ انتهت مهلة هذا الإجراء. ابدأه من جديد من لوحة المدير.",settings:"⚙️ الإعدادات (الأسعار، الخصومات، الدفع، النصوص)",cfg_title:`⚙️ <b>الإعدادات</b>

أي تعديل هنا يظهر في <b>البوت خلال ثوانٍ، والموقع خلال دقيقة أو دقيقتين</b>.
الطلبات المفتوحة تحتفظ بسعرها، والتعديل يُطبَّق على الطلبات الجديدة.
كل تعديل يُسجَّل ويمكن التراجع عنه من «سجل التغييرات».`,cfg_plans:"💰 الباقات والأسعار",cfg_custom:"📅 المدة المخصصة",cfg_disc:"🎟 أكواد الخصم",cfg_methods:"💳 وسائل الدفع",cfg_links:"🔗 روابط التواصل",cfg_texts:"📝 نصوص البوت",cfg_history:"📜 سجل التغييرات والتراجع",cfg_games:"🎮 الألعاب المدعومة (شيتو)",
cfg_games_title:n=>`🎮 <b>الألعاب المدعومة بالتنبؤ التلقائي (شيتو)</b>

🎱 <b>${f(n.name)}</b>: ${n.enabled?"✅ الزر مفعّل":"⏸ الزر متوقف مؤقتاً"}
الإصدارات المدعومة: ${n.versions.length?n.versions.map(o=>`<code>${f(o)}</code>`).join("، "):"لا يوجد (الزر مطفأ عند الجميع)"}

• زر اللعبة في التطبيق يكون <b>مطفأً</b> إذا كان إصدار اللعبة عند المستخدم غير موجود هنا.
• <code>56.36.3</code> = هذا الإصدار فقط • <code>56.*</code> = أي إصدار يبدأ بـ 56 • <code>*</code> = أي إصدار.
• التعديل يصل للتطبيقات خلال ثوانٍ، بدون تحديث التطبيق. ويمكن تعديله أيضاً من لوحة التحكم.`,cfg_games_edit:"✏️ تعديل الإصدارات",cfg_games_off:"⏸ إيقاف الزر مؤقتاً",cfg_games_on:"▶️ تشغيل الزر",cfg_games_ask:n=>`✏️ أرسل الإصدارات المدعومة مفصولة بفاصلة أو مسافة، مثل:
<code>56.36.3, 56.27.*</code>

الحالية: ${n.length?n.map(o=>`<code>${f(o)}</code>`).join("، "):"لا يوجد"}
حتى 20 إصداراً. أرسل <code>*</code> لقبول أي إصدار.`,cfg_games_bad:n=>`❌ صيغة غير صحيحة${n?`: <code>${f(n)}</code>`:""}
أمثلة صحيحة: <code>56.36.3</code> أو <code>56.*</code> أو <code>*</code>. أعد الإرسال:`,cfg_games_saved:"✅ تم الحفظ، ويصل للتطبيقات خلال ثوانٍ.",cfg_back:"⬅️ رجوع",cfg_field:{usd:"السعر",days:"المدة المدفوعة",bonus:"أيام الهدية",perMonthUsd:"سعر الشهر",min:"أقل عدد أشهر",max:"أكبر عدد أشهر",payTo:"حساب التحويل",
payLink:"رابط الدفع",payName:"اسم صاحب الحساب",enabled:"الحالة",telegramUser:"معرّف الدعم في تليجرام",channel:"رابط القناة",rate:"عدد النجوم لكل 1$"},cfg_plans_title:`💰 <b>الباقات والأسعار</b>
اختر باقة لتعديلها:`,cfg_plan_line:(n,o)=>`• <b>${n}</b>: ${o.usd}$ — ${o.days} يوم${o.bonus?` + ${o.bonus} هدية`:""} — ${o.hidden?"🙈 مخفية":"👁 ظاهرة"}`,cfg_plan_detail:(n,o)=>`💰 <b>باقة ${n}</b>

السعر: <b>${o.usd}$</b>
المدة المدفوعة: <b>${o.days} يوم</b>
أيام الهدية: <b>${o.bonus}</b>
مدة المفتاح الكلية: ${o.days+o.bonus} يوم
الحالة: ${o.hidden?"🙈 مخفية":"👁 ظاهرة"}`,cfg_edit_price:"💵 تعديل السعر",cfg_edit_days:"📆 المدة المدفوعة",cfg_edit_bonus:"🎁 أيام الهدية",cfg_edit_min:"⬇️ أقل عدد أشهر",cfg_edit_max:"⬆️ أكبر عدد أشهر",cfg_show:"👁 إظهار",cfg_hide:"🙈 إخفاء",cfg_hidden:"🙈 مخفية",cfg_visible:"👁 ظاهرة",cfg_custom_detail:n=>`📅 <b>المدة المخصصة</b>

سعر الشهر: <b>${n.perMonthUsd}$</b>
أيام الهدية: <b>${n.bonus}</b>
عدد الأشهر: من <b>${n.min}</b> إلى <b>${n.max}</b>
الحالة: ${n.hidden?"🙈 مخفية":"👁 ظاهرة"}`,cfg_disc_title:`🎟 <b>أكواد الخصم</b>
🌐 = يعمل في البوت والموقع • 🤖 = في البوت فقط (لا يظهر في كود الموقع)`,cfg_disc_line:(n,o)=>`• <code>${n}</code> — ${o.pct}% ${o.site?"🌐":"🤖"}`,cfg_disc_none:"لا توجد أكواد.",cfg_disc_site_on:"🌐 تفعيل في الموقع",cfg_disc_site_off:"🤖 البوت فقط",cfg_disc_add:"➕ إضافة أو تعديل كود",cfg_disc_ask:`🎟 أرسل الكود ونسبة الخصم، مثل:
<code>SUMMER 15</code>

الكود: 3 إلى 20 حرفاً إنجليزياً كبيراً أو أرقاماً. النسبة: 1 إلى 90.
إن كان الكود موجوداً تتغير نسبته.`,cfg_disc_bad:"❌ الصيغة غير صحيحة. مثال: <code>SUMMER 15</code>",cfg_disc_full:"❌ وصلت للحد الأقصى (50 كوداً). احذف كوداً أولاً.",cfg_disc_where_ask:(n,o)=>`🎟 الكود <code>${n}</code> بخصم ${o}%
أين يعمل؟`,cfg_disc_pick:"اختر أين يعمل الكود من الأزرار:",cfg_disc_both:"🌐 في البوت والموقع",cfg_disc_bot:"🤖 في البوت فقط",cfg_disc_where:n=>n?"🌐 البوت والموقع":"🤖 البوت فقط",cfg_deleted:"🗑 محذوف",cfg_new:"(كود جديد)",cfg_methods_title:`💳 <b>وسائل الدفع</b>
اختر وسيلة لتعديلها:`,cfg_method_line:(n,o)=>o.id==="stars"?`• <b>${n}</b> ${o.enabled?"🟢 مفعّلة":"⛔ متوقفة"}
   السعر: 1$ = ${o.rate} ⭐ • تسليم تلقائي`:`• <b>${n}</b> ${o.enabled?"🟢 مفعّلة":"⛔ متوقفة"}
   الحساب: <code>${f(o.payTo)}</code>${o.payLink?`
   الرابط: ${f(o.payLink)}`:""}`,cfg_method_detail:(n,o,l)=>`💳 <b>${n}</b>

الحالة: ${o.enabled?"🟢 مفعّلة":"⛔ متوقفة"}
العملة: ${l.cur} (ثابتة)
التحقق: ${l.auto?"⚡ تلقائي":"📸 مراجعة الإيصال"}
حساب التحويل: <code>${f(o.payTo)}</code>
رابط الدفع: ${o.payLink?f(o.payLink):"—"}
اسم صاحب الحساب: ${o.payName?f(o.payName):"—"}`,cfg_stars_detail:(n,o)=>`⭐ <b>${n}</b>

الحالة: ${o.enabled?"🟢 مفعّلة":"⛔ متوقفة"}
السعر: <b>1$ = ${o.rate} ⭐</b>
التحقق والتسليم: ⚡ تلقائي من تليجرام

مثال: باقة 2$ = ${Math.ceil(2*o.rate)} ⭐

ℹ️ تُجمَع النجوم في رصيد البوت، ويمكن سحبها عبر Fragment بعد 21 يوماً من وصولها (حد أدنى 1000 نجمة).`,cfg_edit_rate:"⭐ عدد النجوم لكل 1$",cfg_edit_account:"✏️ حساب التحويل",cfg_edit_link:"🔗 رابط الدفع",cfg_edit_name:"👤 اسم صاحب الحساب",cfg_enable:"🟢 تشغيل الوسيلة",cfg_disable:"⛔ إيقاف الوسيلة",cfg_enabled:"🟢 مفعّلة",
cfg_disabled:"⛔ متوقفة",cfg_links_detail:n=>`🔗 <b>روابط التواصل</b>

معرّف الدعم: @${f(n.telegramUser)}
القناة: ${f(n.channel)}

تُستخدم في البوت والموقع.`,cfg_edit_tguser:"✏️ معرّف الدعم",cfg_edit_channel:"✏️ رابط القناة",cfg_texts_title:`📝 <b>نصوص البوت</b>
اختر النص الذي تريد تعديله (✏️ = معدّل):`,cfg_text_names:{welcome:"رسالة الترحيب",announce:"إعلان أعلى القائمة",pay_note:"ملاحظة صفحة الدفع",faq_time:"سؤال: متى يصلني الاشتراك",faq_keydev:"سؤال: المفتاح أم رقم الجهاز",faq_devid:"سؤال: أين رقم جهازي",faq_renew:"سؤال: التجديد",faq_problem:"سؤال: دفعت ولم يصلني",
faq_android:"سؤال: المتطلبات"},cfg_text_help:{welcome:"يظهر عند /start. اكتب {name} ليظهر اسم العميل.",announce:"سطر يظهر أسفل الترحيب والقائمة (مثل عرض أو تنبيه). اتركه فارغاً لإخفائه.",pay_note:"ملاحظة تظهر أسفل تعليمات الدفع في كل طلب.",faq_time:"",faq_keydev:"",faq_devid:"",faq_renew:"",faq_problem:"",
faq_android:""},cfg_text_head:(n,o)=>`📝 <b>${n}</b>${o?`
<i>${o}</i>`:""}`,cfg_text_empty:"<i>(لا يوجد)</i>",cfg_edit_ar:"✏️ تعديل العربي",cfg_edit_en:"✏️ Edit English",cfg_text_reset:"↩️ استعادة النص الأصلي",cfg_text_custom:"نص معدّل",cfg_text_default:"النص الأصلي",cfg_hint:{money:"أرسل المبلغ بالدولار، مثل <code>2</code> أو <code>1.5</code>",days:"أرسل عدد الأيام (1 إلى 3650)",
bonus:"أرسل عدد أيام الهدية (0 إلى 365)",months:"أرسل عدد الأشهر (1 إلى 24)",account:"أرسل الحساب أو الرقم الجديد (3 إلى 120 حرفاً)",stars_rate:"أرسل عدد النجوم مقابل كل 1$ (من 10 إلى 1000)، مثل <code>100</code>",name:"أرسل الاسم، أو <code>-</code> لحذفه",link:"أرسل رابطاً يبدأ بـ https://، أو <code>-</code> لحذفه",
tguser:"أرسل المعرّف مثل <code>@PoolAim_Easy</code>",tgchannel:"أرسل رابط القناة مثل <code>https://t.me/PoolAimEasy</code>",text:"أرسل النص الجديد (حتى 1500 حرف). للخط العريض: <code>*كلمة*</code>. أرسل <code>-</code> للرجوع للنص الأصلي."},cfg_ask:(n,o,l)=>`✏️ <b>${n}</b>

القيمة الحالية: ${o}

${l}

⏱ ينتهي هذا الوضع بعد 15 دقيقة.`,cfg_bad:{money:"❌ مبلغ غير صحيح. أرسل رقماً أكبر من 0 وحتى 1000، بحد أقصى رقمين بعد الفاصلة (مثل 2 أو 1.5).",days:"❌ أرسل عدداً صحيحاً من 1 إلى 3650.",bonus:"❌ أرسل عدداً صحيحاً من 0 إلى 365.",months:"❌ أرسل عدداً صحيحاً من 1 إلى 24.",account:"❌ الحساب يجب أن يكون من 3 إلى 120 حرفاً، بدون الرموز < >.",
stars_rate:"❌ أرسل رقماً صحيحاً من 10 إلى 1000.",name:"❌ الاسم حتى 60 حرفاً، بدون الرموز < >.",link:"❌ الرابط يجب أن يبدأ بـ https://",tguser:"❌ معرّف تليجرام غير صحيح (5 إلى 32 حرفاً إنجليزياً أو أرقاماً أو _ ويبدأ بحرف).",tgchannel:"❌ رابط القناة يجب أن يكون مثل https://t.me/PoolAimEasy",text_long:"❌ النص أطول من 1500 حرف.",
text_chars:"❌ النص يحتوي رموزاً غير مسموحة (< أو >).",rules:"❌ هذا التعديل يخالف القواعد (مثلاً: يجب أن تبقى باقة ظاهرة ووسيلة دفع مفعّلة، وأكبر عدد أشهر ≥ أقل عدد، والباقة الظاهرة سعرها أكبر من 0).",generic:"❌ أرسل القيمة المطلوبة كنص."},cfg_preview:"👁 <b>معاينة — هكذا سيراه العميل:</b>",cfg_confirm:(n,
o,l)=>`📝 <b>تأكيد التعديل</b>
${n}

قبل: ${o}
بعد: ${l}`,cfg_save:"✅ حفظ",cfg_save_sensitive:"⚠️ متابعة",cfg_sensitive_warn:"⚠️ <b>تعديل حساس:</b> هذا الحساب يحوّل إليه العملاء أموالهم في البوت والموقع. تأكد منه حرفاً حرفاً.",cfg_confirm2:`⚠️ <b>تأكيد نهائي</b>

هل راجعت القيمة الجديدة وتأكدت أنها صحيحة؟ ستظهر فوراً للعملاء في البوت والموقع.`,cfg_save_final:"✅ نعم، احفظ التعديل",cfg_saved:"✅ تم الحفظ. يظهر التعديل في البوت خلال ثوانٍ، وفي الموقع خلال دقيقة أو دقيقتين.",cfg_nochange:"ℹ️ لا يوجد تغيير، القيمة كما هي.",cfg_rejected:n=>`❌ رفضت قاعدة البيانات التعديل: ${f(xt[n]||n)}`,
cfg_alert:(n,o,l)=>`🔔 <b>تم تعديل ${n}</b>
بواسطة: ${o}${l?`
${l}`:""}

إن لم تكن أنت من قام بذلك، غيّر الحساب فوراً من الإعدادات وأمّن حساب تليجرام.`,cfg_history_title:"📜 <b>آخر التغييرات</b>",cfg_history_none:"لا توجد تغييرات بعد.",cfg_history_line:(n,o,l)=>`#${n.id} • ${o} • ${f(l)} • ${f(n.changed_by)}`,cfg_undo_btn:(n,o)=>`↩️ تراجع عن #${n} (${o})`,cfg_undo_now:"القيمة الحالية",
cfg_undo_before:n=>`القيمة التي كانت قبل التعديل #${n}`},Qt={"order not found":"الطلب غير موجود","not a stars order":"الطلب ليس بالنجوم","wrong currency":"عملة غير صحيحة","amount too low":"المبلغ أقل من المطلوب","order already paid":"دفع مكرر لطلب مدفوع","order rejected":"الطلب مرفوض","order pending_review":"الطلب قيد المراجعة"},
xt={"stars per dollar must be a whole number between 10 and 1000":"عدد النجوم لكل 1$ يجب أن يكون رقماً صحيحاً من 10 إلى 1000.","at least one plan must stay visible":"يجب أن تبقى باقة واحدة ظاهرة على الأقل.","a visible plan needs a price above 0":"الباقة الظاهرة يجب أن يكون سعرها أكبر من 0. عدّل السعر أولاً ثم أظهرها.",
"a visible custom plan needs a price above 0":"المدة المخصصة الظاهرة يجب أن يكون سعر شهرها أكبر من 0.","maximum months must be >= minimum months":"أكبر عدد أشهر يجب أن يكون أكبر من أو يساوي أقل عدد أشهر.","at least one payment method must stay enabled":"يجب أن تبقى وسيلة دفع واحدة مفعّلة على الأقل.",
"at most 50 discount codes":"الحد الأقصى 50 كود خصم.","nothing to undo":"لا يوجد ما يمكن التراجع عنه في هذا التعديل.","history not found":"هذا التعديل غير موجود في السجل."},er={ar:Xt,en:Vt},i=Jt,B=n=>er[n==="en"?"en":"ar"];function Mn(n,{fetchImpl:o=fetch}={}){let l=`https://api.telegram.org/bot${n}/`;
async function _(g,S,v=12e3){let T;try{T=await o(l+g,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(S||{}),signal:AbortSignal.timeout(v)})}catch(D){return{ok:!1,error_code:0,description:`network error (${D&&D.name})`}}try{return await T.json()}catch{return{ok:!1,error_code:T.status,
description:"invalid response"}}}let b={parse_mode:"HTML",link_preview_options:{is_disabled:!0}};return{call:_,send:(g,S,v={})=>_("sendMessage",{chat_id:g,text:S,...b,...v}),sendPlain:(g,S,v={})=>_("sendMessage",{chat_id:g,text:S,link_preview_options:{is_disabled:!0},...v}),edit:(g,S,v,T={})=>_("editMessageText",
{chat_id:g,message_id:S,text:v,...b,...T}),editCaption:(g,S,v,T={})=>_("editMessageCaption",{chat_id:g,message_id:S,caption:v,parse_mode:"HTML",...T}),answer:(g,S="",v=!1)=>_("answerCallbackQuery",{callback_query_id:g,text:String(S).slice(0,190),show_alert:v}),sendPhoto:(g,S,v,T={})=>_("sendPhoto",{chat_id:g,
photo:S,caption:v,parse_mode:"HTML",...T}),sendDocument:(g,S,v,T={})=>_("sendDocument",{chat_id:g,document:S,caption:v,parse_mode:"HTML",...T}),copy:(g,S,v,T={})=>_("copyMessage",{chat_id:g,from_chat_id:S,message_id:v,...T}),leave:g=>_("leaveChat",{chat_id:g})}}var nr=n=>[...new Uint8Array(n)].map(o=>o.toString(16).padStart(2,
"0")).join("");async function tr(n,o){let l=await crypto.subtle.importKey("raw",new TextEncoder().encode(n),{name:"HMAC",hash:"SHA-256"},!1,["sign"]);return nr(await crypto.subtle.sign("HMAC",l,new TextEncoder().encode(o)))}var En=n=>String(n||"").toUpperCase().replace(/[^A-Z0-9]/g,""),Nn=n=>String(n||"").replace(/[^0-9]/g,
"");function rr(n,o){let l=En(n),_=En(o);if(l.length>=6&&l===_)return!0;let b=Nn(n),g=Nn(o);return b.length>=10&&b===g}function Ln({apiKey:n,apiSecret:o,fetchImpl:l=fetch,now:_=()=>Date.now(),base:b="https://api.binance.com"}={}){let g=!!(n&&o),S={at:0,from:1/0,rows:[]};async function v(k,m){let O=new URLSearchParams({startTime:String(k),
endTime:String(m),limit:"100",recvWindow:"10000",timestamp:String(_())}).toString(),L=await tr(o,O),A;try{A=await l(`${b}/sapi/v1/pay/transactions?${O}&signature=${L}`,{headers:{"X-MBX-APIKEY":n},signal:AbortSignal.timeout(12e3)})}catch(R){throw new Error(`binance network error (${R&&R.name})`)}let E=null;
try{E=await A.json()}catch{E=null}if(!A.ok||!E||E.code&&String(E.code)!=="000000"||!Array.isArray(E.data)){let R=E&&(E.code??""),N=E&&(E.msg||E.message||"");throw new Error(`binance HTTP ${A.status} ${R} ${String(N).slice(0,80)}`.trim())}return E.data}async function T(k){let m=_();if(S.rows.length&&m-S.at<15e3&&S.from<=k)return S.rows;
let O=[],L=m;for(let A=0;A<3;A++){let E=await v(k,L);if(O.push(...E),E.length<100)break;let R=Math.min(...E.map(N=>Number(N.transactionTime)||L));if(!(R>k))break;L=R-1}return S={at:m,from:k,rows:O},O}async function D({txid:k,amount:m,currencies:O,orderCreatedMs:L,earliestMinutes:A}){if(!g)return{status:"unavailable",
error:"not configured"};let E=Math.max(L-A*6e4-24*36e5,_()-2136*36e5),R;try{R=await T(E)}catch(q){return{status:"unavailable",error:q.message}}let N=R.find(q=>q&&rr(q.transactionId,k)&&["C2C","PAY"].includes(String(q.orderType)));return!N||!(Number(N.amount)>0)?{status:"not_found"}:O.includes(String(N.currency).toUpperCase())?Number(N.amount)+.005<Number(m)?{status:"low",
tx:N}:Number(N.transactionTime)<L-A*6e4?{status:"old",tx:N}:{status:"ok",tx:N}:{status:"currency",tx:N}}return{configured:g,verify:D,_resetCache:()=>S={at:0,from:1/0,rows:[]}}}var M=class extends Error{constructor(o,l){super(o),this.code=l||""}is(o){return this.message.toLowerCase().includes(o)}};function On({url:n,
key:o,fetchImpl:l=fetch}){let _=String(o||"").startsWith("eyJ");async function b(g,S={}){let v;try{v=await l(`${n}/rest/v1/rpc/${g}`,{method:"POST",headers:{"Content-Type":"application/json",apikey:o,..._?{Authorization:`Bearer ${o}`}:{}},body:JSON.stringify(S),signal:AbortSignal.timeout(1e4)})}catch(k){throw new M(`database unreachable (${k&&k.name})`,
"net")}let T=await v.text(),D=null;try{D=T?JSON.parse(T):null}catch{D=null}if(!v.ok)throw new M(D&&(D.message||D.details)||`HTTP ${v.status}`,D&&D.code);return D}return{rpc:b}}var ar="/functions/v1/telegram-bot",sr="eu-central-1",X=/^[A-Za-z0-9_-]{6,64}$/,ir=15*6e4,or=new Set(["sup","a_rp","a_find",
"a_msg","a_dev","a_keyd","a_bc","a_bc_ok","a_cp","a_cp_ok","s_val","s_confirm","s_dadd","s_gv"]),dr=/^(\*|\d{1,4}(\.(\d{1,6}|\*)){0,3})$/,Cn=["buy","prices","download","support"],ke=["ar","en","both"],cr=/^https:\/\/t\.me\/([A-Za-z][A-Za-z0-9_]{4,31})\/?$/,ur=/^[A-Za-z][A-Za-z0-9_]{4,31}$/,jn=3e4,Xe=new Set(["buy",
"prices","faq","support","status","download","guide","orders"]),Ve=6*36e5,lr=72*36e5,_r=/^a:(ok|no):\d{1,12}$/,Bn=/^o:(\d{1,12})$/,Un=["message","callback_query","pre_checkout_query"],ue=n=>new Promise(o=>setTimeout(o,n));async function qn(n){let o=await crypto.subtle.digest("SHA-256",new TextEncoder().encode("poolaim-webhook:"+n));
return[...new Uint8Array(o)].map(l=>l.toString(16).padStart(2,"0")).join("").slice(0,48)}function pr(n,o){let l=String(n||""),_=String(o||"");if(l.length!==_.length||!l.length)return!1;let b=0;for(let g=0;g<l.length;g++)b|=l.charCodeAt(g)^_.charCodeAt(g);return b===0}var Y=n=>String(n||"").split(/[\s:#,;|/\\()[\]{}"'«»“”.]+/).filter(l=>/^[A-Za-z0-9_-]{6,64}$/.test(l)&&/\d/.test(l)).sort((l,
_)=>_.length-l.length)[0]||"",fr=n=>String(n||"").toLowerCase().replace(/[\u064B-\u065F\u0640]/g,"").replace(/[أإآ]/g,"ا").replace(/ة/g,"ه").replace(/ى/g,"ي"),br=[["paid",/(دفعت|حولت|ارسلت المبلغ|تم الدفع|تم التحويل|\bi paid\b|\bpaid\b|sent the money)/],["status",/(حاله اشتراك|اشتراكي|متي ينتهي|ينتهي|المتبقي|status|expir)/],
["prices",/(سعر|اسعار|بكام|بكم|كم السعر|كم الاشتراك|تكلف|price|cost|how much)/],["methods",/(دفع|ادفع|طرق|فودافون|كاش|باي ?بال|بينانس|باينانس|ريدوت|redot|binance|paypal|vodafone|payment|\bpay\b)/],["activate",/(تفعيل|افعل|فعل|كود|مفتاح|activat|\bkey\b|\bcode\b|entry)/],["download",/(تحميل|تنزيل|نزل|رابط|تثبيت|\bapk\b|download|install)/],
["support",/(دعم|مساعد|مشكل|ساعد|help|support|problem|issue)/],["buy",/(اشتر|شراء|اشتراك|\bbuy\b|subscri|purchase)/],["greet",/^(سلام|السلام|مرحب|اهلا|هاي|hi\b|hello|hey)/]];function Je(n){let o=fr(n);if(!o.trim())return null;for(let[l,_]of br)if(_.test(o))return l;return null}var Qe=n=>String(n||"").replace(/[٠-٩]/g,
o=>String("٠١٢٣٤٥٦٧٨٩".indexOf(o))).replace(/[۰-۹]/g,o=>String("۰۱۲۳۴۵۶۷۸۹".indexOf(o)));function re(n,o={}){return f(String(n||"")).replace(/\*([^*\n]{1,300})\*/g,"<b>$1</b>").replace(/\{name\}/g,f(o.name||""))}function Rn(n){return typeof n.text=="string"?"text":Array.isArray(n.photo)?"photo":n.voice?"voice":n.document?"document":n.video?"video":n.audio?"audio":"other"}function Fn({tg:n,
db:o,binance:l,fetchImpl:_=fetch,now:b=()=>Date.now(),log:g=console,background:S=null}){let v={at:0,egp:H.fallbackEgp},T=null,D={at:0,info:null},k=null,m=Ye(null),O=0,L=e=>{let t=Promise.resolve(e).catch(r=>g.error("background task failed:",r&&r.message?r.message:r));return S&&S(t),t};function A(e,t="",
r=!1){return!e||!e.cbId||e.acked?Promise.resolve(null):(e.acked=!0,n.answer(e.cbId,t,r))}function E(e,t){let r=e.writes,a=r?r.then(t,t):Promise.resolve().then(t);return a.catch(()=>{}),e.writes=a,a}let R=async e=>{e&&e.writes&&await e.writes};async function N(e=!1){if(!e&&b()-O<jn)return m;try{m=Ye(await o.rpc("bot_shop_config",
{})),O=b()}catch(t){g.error("shop config load failed:",t&&t.message?t.message:t),O=b()-jn+1e4}return m}function q(e=6e3){return T||(T=(async()=>{let t=b()+e;for(let r of H.ratesSources){let a=t-b();if(a<300)break;try{let s=await _(r,{signal:AbortSignal.timeout(Math.min(a,4e3))});if(!s.ok)continue;let u=await s.json(),
c=Number(u&&u.usd&&u.usd.egp||u&&u.rates&&u.rates.EGP);if(c>10&&c<1e3)return v={at:b(),egp:c},L(o.rpc("bot_fx_save",{p_egp:c})),c}catch{}}return b()-v.at>Ve&&(v={at:b()-Ve+36e5,egp:v.egp}),v.egp})().finally(()=>{T=null}),T)}async function _e(){let e=m.fx;e&&e.at>v.at&&(v={at:e.at,egp:e.egp});let t=b()-v.at;
if(t<Ve)return v.egp;if(t<lr)return L(q()),v.egp;let r=L(q());return Promise.race([r.then(()=>v.egp),ue(2500).then(()=>v.egp)])}function xe(){return k||(k=(async()=>{try{let t=await(await _(H.downloadInfo,{signal:AbortSignal.timeout(4e3)})).json(),r=/^\d{1,3}\.\d{1,3}\.\d{1,7}$/.test(String(t&&t.version))?String(t.version):"";
D={at:b(),info:r?{version:r,sizeMB:/^\d{1,4}(\.\d)?$/.test(String(t.sizeMB||""))?String(t.sizeMB):""}:D.info}}catch{D={at:b()-8*6e4,info:D.info}}return D.info})().finally(()=>{k=null}),k)}async function en(){if(b()-D.at<10*6e4)return D.info;if(D.info)return L(xe()),D.info;let e=L(xe());return Promise.race([e.then(()=>D.info),
ue(2e3).then(()=>D.info)])}let d=(e,t)=>({text:e,callback_data:t}),F=(e,t)=>({text:e,url:t}),y=e=>({reply_markup:{inline_keyboard:e}}),pe=()=>[[d("🇸🇦 العربية","lang:ar"),d("🇬🇧 English","lang:en")]],C=()=>y([[d(i.back,"admin")]]);function fe(e,t){let r=new Date(e);return!e||isNaN(r)?"-":new Intl.DateTimeFormat(t==="en"?"en-GB":"ar-EG-u-nu-latn",
{day:"numeric",month:"long",year:"numeric",timeZone:"Asia/Riyadh"}).format(r)}let ae=e=>fe(e,"ar");function se(e){return e?e.pl==="custom"?m.customPlan(e.mo):m.planById(e.pl):null}let be=(e,t)=>{let r=m.texts[e];return r&&r[t==="en"?"en":"ar"]?r[t==="en"?"en":"ar"]:""},nn=e=>{let t=be("announce",e);
return t?`

📢 ${re(t)}`:""},ve=e=>{let t=be("welcome",e.lang);return(t?re(t,{name:e.firstName}):e.L.welcome(e.firstName))+nn(e.lang)};function Qn(e,t){let r=t.id==="custom"?e.months(t.months):e.plan_label[t.id]||t.id;return e.plan_text(r,t.days,t.bonus)}function V(e,t){let r=t.plan_id==="custom"?e.months(Math.round(t.paid_days/30)):e.plan_label[t.plan_id]||t.plan_id;
return e.plan_text(r,t.paid_days,t.bonus_days)}let z=(e,t="ar")=>{let r=m.methodById(e)||ne[e];return r?r[t]||r.en:String(e||"-")},Ie=e=>!!(e&&(e.stars||e.auto&&l.configured)),Se=e=>`${f(e.first_name||"?")}${e.username?` @${f(e.username)}`:""} (<code>${f(e.tg_id)}</code>)`,x=e=>Number(e&&e.at)>b()-ir;
function ie(e,t){let r=[[d(e.btn_buy,"buy")],[d(e.btn_prices,"prices"),d(e.btn_faq,"faq")],[d(e.btn_status,"status"),d(e.btn_orders,"orders")],[d(e.btn_download,"download"),d(e.btn_guide,"guide")],[d(e.btn_support,"support"),F(e.btn_channel,m.links.channel)],[d(e.btn_lang,e===B("en")?"lang:ar":"lang:en")]];
return t&&r.push([d(e.btn_admin,"admin")]),r}async function I(e,t,r){let a=r?y(r):{};if(e.cbMsg&&!e.cbInvoice){let s=await n.edit(e.chatId,e.cbMsg,t,a);if(s&&(s.ok||/not modified/i.test(String(s.description))))return s}return n.send(e.chatId,t,a)}function w(e,t){return e.state=t,E(e,()=>o.rpc("bot_set_state",
{p_tg:e.userId,p_state:t})),null}async function U(e,t=!1){return e.state&&Object.keys(e.state).length&&await w(e,{}),I(e,t?ve(e):e.L.menu+nn(e.lang),ie(e.L,e.isAdmin))}async function oe(){try{let e=await o.rpc("bot_admin_ids",{});return Array.isArray(e)?e.map(Number).filter(t=>t>0):[]}catch{return[]}}async function tn(e){let t=e.L,
r=await _e(),a=m.custom,s=m.plans.map(h=>t.price_line(t.plan_label[h.id],h.usd,h.days,h.bonus,Math.ceil(h.usd*r))),u=m.activeMethods.find(h=>h.stars),c=t.egp_note+(u?`
`+t.stars_note(u.rate):""),p=t.prices_text(s,a?t.custom_line(a.perMonthUsd,a.bonus,a.min,a.max):"",c);return I(e,p,[[d(t.btn_buy,"buy")],[d(t.btn_methods,"methods"),d(t.btn_faq,"faq")],[d(t.btn_back,"home")]])}async function rn(e){let t=e.L,r=m.activeMethods.map(a=>t.method_line(a[e.lang]||a.en,a.stars?"⭐":a.cur,
Ie(a)));return I(e,t.methods_text(r),[[d(t.btn_buy,"buy")],[d(t.btn_prices,"prices"),d(t.btn_faq,"faq")],[d(t.btn_back,"home")]])}async function an(e){let t=e.L,r=Object.entries(t.faq).map(([a,s])=>[d(s[0],`f:${a}`)]);return r.push([d(t.btn_support,"support")],[d(t.btn_back,"home")]),I(e,t.faq_title,
r)}async function sn(e,t){let r=e.L;if(t==="prices")return tn(e);if(t==="methods")return rn(e);if(t==="activate")return on(e);let a=Object.prototype.hasOwnProperty.call(r.faq,t)?r.faq[t]:null;if(!a||!a[1])return an(e);let s=be("faq_"+t,e.lang);return I(e,s?re(s):a[1],[[d(r.btn_faq,"faq"),d(r.btn_support,
"support")],[d(r.btn_home,"home")]])}async function on(e){let t=e.L;return I(e,t.guide_text,[[d(t.btn_download,"download"),d(t.btn_buy,"buy")],[d(t.btn_faq,"faq"),d(t.btn_back,"home")]])}async function xn(e){let t=e.L,r=await en();return I(e,t.download_text(r),[[F(t.btn_dl,H.download)],[F(t.btn_site,
H.site),F(t.btn_channel,m.links.channel)],[d(t.btn_guide,"guide"),d(t.btn_back,"home")]])}async function et(e){let t=e.L;return e.state&&e.state.step&&await w(e,{}),I(e,t.support_title,[[d(t.btn_sup_write,"sup")],[F(t.btn_sup_direct,m.links.support)],[d(t.btn_faq,"faq"),d(t.btn_back,"home")]])}async function nt(e){let t=e.L;
return I(e,t.terms_text,[[F(t.btn_site,H.site)],[d(t.btn_buy,"buy"),d(t.btn_back,"home")]])}async function tt(e){let t=e.L;return e.state&&e.state.step&&w(e,{}),I(e,t.paysupport_text,[[d(t.btn_sup_write,"sup")],[F(t.btn_sup_direct,m.links.support)],[d(t.btn_orders,"orders"),d(t.btn_back,"home")]])}async function rt(e){return await w(e,
{step:"status"}),n.send(e.chatId,e.L.status_ask,y([[d(e.L.btn_cancel,"home")]]))}async function ee(e){let t=e.L;return I(e,t.sales_paused,[[d(t.btn_support,"support"),F(t.btn_channel,m.links.channel)],[d(t.btn_back,"home")]])}async function W(e){let t=e.L;if(e.salesPaused&&!e.isAdmin)return ee(e);let r=e.state&&e.state.draft||{},
a={dc:r.dc,dp:r.dp||0,...r.dev?{dev:r.dev}:{}};await w(e,{step:"buy",draft:a});let s=m.plans.map(u=>[d(t.plan_btn(t.plan_label[u.id],we(u,a.dp),u.bonus),`p:${u.id}`)]);return m.custom&&s.push([d(t.btn_custom,"custom")]),!a.dc&&Object.keys(m.discounts).length&&s.push([d(t.btn_discount,"disc")]),s.push([d(t.btn_prices,
"prices"),d(t.btn_back,"home")]),I(e,t.plans_title(a.dc?{code:a.dc,pct:a.dp}:null)+(a.dev?`

`+t.plans_dev(a.dev):""),s)}async function dn(e,t){let r=e.L;if(e.salesPaused&&!e.isAdmin)return ee(e);let a=await o.rpc("bot_device_status",{p_tg:e.userId,p_public_id:String(t)});return a&&!a.limited&&!a.found?(w(e,{}),n.send(e.chatId,r.dev_link_unknown,y([[d(r.btn_buy,"buy")],[d(r.btn_home,"home")]]))):a&&a.found&&!a.active?(w(e,
{}),n.send(e.chatId,r.status_inactive(String(t)),y([[d(r.btn_support,"support")],[d(r.btn_home,"home")]]))):(e.state={step:"buy",draft:{dev:t}},e.cbMsg=null,W(e))}async function cn(e){let t=e.L,r=m.custom,a=[];if(!r)return W(e);let s=[];for(let u=r.min;u<=r.max;u++)s.push(d(t.months(u),`c:${u}`)),s.length===3&&(a.push(s),
s=[]);return s.length&&a.push(s),a.push([d(t.btn_back,"buy")]),I(e,t.custom_title(r.perMonthUsd,r.bonus),a)}async function un(e,t){let r=e.L,a=se(t);if(!a)return W(e);let s=we(a,t.dp),u=await _e();await w(e,{step:"buy",draft:t});let c=m.activeMethods.map(p=>({m:p,amt:Ke(p,s,u)})).filter(p=>!p.m.stars||p.amt.amount<=Pn).map(({m:p,
amt:h})=>[d(r.method_btn(p[e.lang]||p.en,h.text,Ie(p)),`m:${p.id}`)]);return c.push([d(r.btn_back,"buy")]),I(e,r.methods_title(Qn(r,a),s),c)}async function at(e,t){let r=e.L;return await w(e,{step:"buy",draft:t}),I(e,r.delivery_title,[[d(r.btn_key,"d:key")],[d(r.btn_device,"d:dev")],[d(r.btn_back,t.pl==="custom"?`c:${t.mo}`:`p:${t.pl}`)]])}async function Ae(e,
t,r){let a=e.L,s=se(t),u=m.methodById(t&&t.me);if(!s||!u||!u.enabled)return W(e);let c=we(s,t.dp),p=Ke(u,c,await _e()),h;try{h=await o.rpc("bot_create_order",{p_tg:e.userId,p_plan_id:s.id,p_paid_days:s.days,p_bonus_days:s.bonus,p_price_usd:c,p_discount_code:t.dc||"",p_discount_pct:t.dp||0,p_method:u.id,
p_pay_amount:p.amount,p_pay_currency:p.cur,p_delivery:r?"device":"key",p_public_id:r||null})}catch($){if($ instanceof M&&$.is("sales paused"))return ee(e);if($ instanceof M&&$.is("too many orders"))return n.send(e.chatId,a.too_many_orders);if($ instanceof M&&$.is("device not found"))return t&&t.dev?(w(e,
{}),n.send(e.chatId,a.dev_link_unknown,y([[d(a.btn_buy,"buy")],[d(a.btn_home,"home")]]))):n.send(e.chatId,a.device_unknown);if($ instanceof M&&$.is("not allowed"))return null;throw $}return Pe(e,h)}async function Pe(e,t){let r=e.L,a=m.methodById(t.method)||{id:t.method,...ne[t.method],payTo:"-",payLink:""};
if(t.method==="stars")return st(e,t);let s=Ie(a);await w(e,{step:"pay",order:t.id,me:a.id});let u=Number(t.pay_amount),c=Number.isInteger(u)?String(u):u.toFixed(2),p={amount:u,cur:t.pay_currency,text:t.pay_currency==="USD"?`$${c}`:`${c} ${t.pay_currency}`},h=t.delivery==="device"?r.deliver_device(t.public_id):r.deliver_key,
$=be("pay_note",e.lang),P=r.order_box(t,V(r,t),a[e.lang]||a.en,p.text,a.payTo,h)+(s?r.pay_steps_auto:r.pay_steps_manual)+($?`

📌 ${re($)}`:""),j=[],Sn=Dn(a,p);return Sn&&j.push([F(r.btn_paylink,Sn)]),s&&j.push([d(r.btn_manual,`manual:${t.id}`)]),j.push([d(r.btn_cancel_order,`cancel:${t.id}`)]),j.push([d(r.btn_support,"support")]),I(e,P,j)}async function st(e,t){let r=e.L;w(e,{step:"pay",order:t.id,me:"stars"});let a=Math.round(Number(t.pay_amount)),
s=t.plan_id==="custom"?r.months(Math.round(t.paid_days/30)):r.plan_label[t.plan_id]||t.plan_id,u=t.delivery==="device"?r.inv_device(t.public_id):r.inv_key,c=n.call("sendInvoice",{chat_id:e.chatId,title:r.inv_title(s).slice(0,32),description:r.inv_desc(t.id,V(r,t),u).slice(0,255),payload:`o:${t.id}`,
provider_token:"",currency:"XTR",prices:[{label:r.inv_label.slice(0,32),amount:a}],reply_markup:{inline_keyboard:[[{text:r.btn_pay_stars(a),pay:!0}],[d(r.btn_cancel_order,`cancel:${t.id}`)],[d(r.btn_terms,"terms"),d(r.btn_support,"support")]]}}),p=e.cbMsg?n.call("deleteMessage",{chat_id:e.chatId,message_id:e.cbMsg}):null,
[h]=await Promise.all([c,p]);return!h||!h.ok?(g.error("sendInvoice failed:",h&&h.description),w(e,{}),await o.rpc("bot_cancel_order",{p_tg:e.userId,p_order_id:t.id}).catch(()=>{}),n.send(e.chatId,r.stars_failed,y([[d(r.btn_buy,"buy")],[d(r.btn_support,"support")]]))):h}async function ln(e){let t=await o.rpc("bot_user_orders",
{p_tg:e.userId,p_limit:5});return Array.isArray(t)&&t.find(r=>r.status==="awaiting_payment")||null}async function Te(e){let t=B(e.lang),r=e.delivery==="device"?t.delivered_device(e,fe(e.premium_until,e.lang)):t.delivered_key(e),a=[[d(t.btn_download,"download"),d(t.btn_guide,"guide")],[d(t.btn_home,"home")]],
[,s]=await Promise.all([o.rpc("bot_set_state",{p_tg:e.tg_id,p_state:{}}).catch(()=>{}),_n(e.tg_id,r,y(a))]);return s}async function _n(e,t,r){let a=null;for(let s=0;s<3;s++){if(a=await n.send(e,t,r),a&&a.ok||a&&a.error_code===403)return a;let u=a&&a.error_code===429?Math.min(Number(a.parameters&&a.parameters.retry_after)||1,
5)*1e3:600*(s+1);await ue(u)}return a}async function it(e){let t=e.from||{},r=Bn.exec(String(e.invoice_payload||"")),a={ok:!1,reason:"order"};if(r&&Number(t.id)>0&&!t.is_bot)try{a=await o.rpc("bot_stars_precheck",{p_tg:Number(t.id),p_order_id:Number(r[1]),p_amount:Number(e.total_amount)||0,p_currency:String(e.currency||"")})}catch(c){g.error("precheck failed:",
c&&c.message?c.message:c),a={ok:!1,reason:"error"}}if(a&&a.ok)return n.call("answerPreCheckoutQuery",{pre_checkout_query_id:e.id,ok:!0});let s=a&&a.lang||(String(t.language_code||"").startsWith("ar")||!t.language_code?"ar":"en"),u=B(s);return n.call("answerPreCheckoutQuery",{pre_checkout_query_id:e.id,
ok:!1,error_message:u.pcq[a&&a.reason||"order"]||u.pcq.order})}async function ot(e){let t=e.successful_payment||{},r=e.from||{},a=Number(r.id);if(!(a>0)||r.is_bot||!e.chat||e.chat.type!=="private")return null;let s=Bn.exec(String(t.invoice_payload||"")),u=String(t.telegram_payment_charge_id||"");if(!u)return g.error("successful_payment without charge id"),
null;let c=await o.rpc("bot_stars_paid",{p_tg:a,p_order_id:s?Number(s[1]):0,p_charge_id:u,p_amount:Number(t.total_amount)||0,p_currency:String(t.currency||"")});return c.result==="delivered"?(await Te(c.order),L(pn(c.order)),c):c.result==="refund"?dt(c,`${f(r.first_name||"?")}${r.username?` @${f(r.username)}`:""} (<code>${a}</code>)`):c}async function dt(e,
t){let r=await n.call("refundStarPayment",{user_id:Number(e.tg_id),telegram_payment_charge_id:String(e.charge_id)}),a=!!(r&&(r.ok||/CHARGE_ALREADY_REFUNDED/i.test(String(r.description||""))));await o.rpc("bot_stars_refund_result",{p_payment_id:e.payment_id,p_ok:a,p_note:a?"":String(r&&r.description||"refund failed").slice(0,
200),p_by:"auto"}).catch(c=>g.error("refund result save failed:",c&&c.message?c.message:c));let s=B(e.lang);await _n(Number(e.tg_id),a?s.stars_refunded(e.amount):s.stars_refund_wait(e.amount),y([[d(s.btn_buy,"buy"),d(s.btn_support,"support")]]));let u=y(a?[[d(i.profile,`a:u:${e.tg_id}`)]]:[[d(i.rf_btn,
`a:rf:${e.payment_id}`)],[d(i.profile,`a:u:${e.tg_id}`)]]);for(let c of await oe())await n.send(c,i.stars_refund_alert(t,e.amount,e.reason,a,null),u);return e}async function ct(e,t){let r=await o.rpc("bot_admin_star_payment",{p_admin:e.userId,p_payment_id:t});if(!r||!r.found||r.status!=="refund_needed")return n.send(e.chatId,
i.rf_already,C());let a=await n.call("refundStarPayment",{user_id:Number(r.tg_id),telegram_payment_charge_id:String(r.charge_id)}),s=!!(a&&(a.ok||/CHARGE_ALREADY_REFUNDED/i.test(String(a.description||""))));if(await o.rpc("bot_stars_refund_result",{p_payment_id:r.id,p_ok:s,p_note:s?"":String(a&&a.description||"refund failed").slice(0,
200),p_by:`admin:${e.userId}`}),!s)return n.send(e.chatId,i.rf_failed(a&&a.description),y([[d(i.rf_btn,`a:rf:${r.id}`)],[d(i.back,"admin")]]));let u=B(r.lang);return await n.send(Number(r.tg_id),u.stars_refunded(r.amount),y([[d(u.btn_buy,"buy"),d(u.btn_support,"support")]])),n.send(e.chatId,i.rf_done(r.amount),
C())}async function pn(e){let t=B("ar");for(let r of await oe())await n.send(r,i.auto_sale(e,Se(e),V(t,e)),y([[d(i.msg_user,`a:rp:${e.tg_id}`),d(i.profile,`a:u:${e.tg_id}`)]]))}function De(e){let t=[];return(e.status==="pending_review"||e.status==="awaiting_payment")&&t.push([d(i.approve,`a:ok:${e.id}`),
d(i.reject,`a:no:${e.id}`)]),t.push([d(i.msg_user,`a:rp:${e.tg_id}`),d(i.profile,`a:u:${e.tg_id}`)]),e.status==="pending_review"&&t.push([d(i.ban,`a:ban:${e.tg_id}`)]),y(t)}let Ee=e=>i.order_card(e,Se(e),V(B("ar"),e),z(e.method))+i.warnings(e);async function Ne(e,t){let r=Ee(t),a=De(t),s=String(t.receipt_file_id||""),
u=s.slice(0,2),c=s.slice(2),p=null;return u==="p:"&&(p=await n.sendPhoto(e,c,r,a)),(u==="d:"||p&&!p.ok)&&(p=await n.sendDocument(e,c,r,a)),(!p||!p.ok)&&(p=await n.send(e,r,a)),p}async function fn(e,t,r){let a=await n.editCaption(e.chatId,e.cbMsg,t,r);return a&&a.ok?a:n.edit(e.chatId,e.cbMsg,t,r)}async function Me(e,
t,r,a){let s=e.L,u;try{u=await o.rpc("bot_submit_review",{p_tg:e.userId,p_order_id:t,p_txid:r,p_file_id:a.id,p_file_uid:a.uid||null})}catch(c){if(c instanceof M&&(c.is("receipt used")||c.is("bot_orders_receipt_once")))return n.send(e.chatId,s.receipt_used);if(c instanceof M&&(c.is("txid used")||c.is("duplicate key")))return n.send(e.chatId,
s.tx_used);if(c instanceof M&&c.is("too many pending"))return await w(e,{}),n.send(e.chatId,s.too_many_pending,y([[d(s.btn_support,"support")]]));if(c instanceof M&&c.is("invalid txid"))return await w(e,{step:"rcpt_tx",order:t,rc:a.id,ru:a.uid}),n.send(e.chatId,s.ask_txid_after_receipt);if(c instanceof M&&c.is("order not open"))return await w(e,
{}),n.send(e.chatId,s.expired_order,y([[d(s.btn_buy,"buy"),d(s.btn_orders,"orders")]]));throw c}await w(e,{}),await n.send(e.chatId,s.review_sent(u.id),y([[d(s.btn_orders,"orders"),d(s.btn_home,"home")]]));for(let c of await oe())await Ne(c,u);return u}async function ut(e,t,r){let a=e.L,s=Y(r);if(!X.test(s))return n.send(e.chatId,
a.tx_bad);let u=await o.rpc("bot_get_order",{p_tg:e.userId,p_order_id:t});if(!u||u.tg_id!==e.userId||u.status!=="awaiting_payment")return await w(e,{}),n.send(e.chatId,a.expired_order,y([[d(a.btn_buy,"buy"),d(a.btn_orders,"orders")]]));if(!l.configured)return await w(e,{step:"rcpt",order:t,tx:s}),n.send(e.chatId,
a.tx_unavailable);let c=await o.rpc("bot_note_attempt",{p_tg:e.userId,p_order_id:t,p_note:`check ${s}`});if(c<0)return n.send(e.chatId,a.expired_order);if(c>H.binance.maxAttempts)return await w(e,{step:"rcpt",order:t,tx:s}),n.send(e.chatId,a.too_many_attempts);await n.send(e.chatId,a.checking);let p=await l.verify({txid:s,
amount:Number(u.pay_amount),currencies:H.binance.currencies,orderCreatedMs:Date.parse(u.created_at),earliestMinutes:H.binance.earliestMinutes}),h=[[d(a.btn_manual,`manual:${t}`)],[d(a.btn_support,"support")]];if(p.status==="ok"){let $;try{$=await o.rpc("bot_fulfill",{p_order_id:t,p_actor:"auto",p_txid:String(p.tx.transactionId),
p_note:`binance ${p.tx.amount} ${p.tx.currency} @${p.tx.transactionTime}`})}catch(P){if(P instanceof M&&(P.is("txid used")||P.is("duplicate key")))return n.send(e.chatId,a.tx_used);if(P instanceof M&&(P.is("order closed")||P.is("not found")))return n.send(e.chatId,a.expired_order);throw P}return $.already?null:(await R(e),
await Te($),e.state={},await pn($),$)}return p.status==="unavailable"?(g.error("binance verify unavailable:",p.error),await w(e,{step:"rcpt",order:t,tx:s}),n.send(e.chatId,a.tx_unavailable)):p.status==="not_found"?n.send(e.chatId,a.tx_not_found(H.binance.maxAttempts-c),y(h)):p.status==="low"?n.send(e.chatId,
a.tx_low(`${p.tx.amount} ${p.tx.currency}`,`${u.pay_amount} ${u.pay_currency}`),y(h)):p.status==="currency"?n.send(e.chatId,a.tx_currency(p.tx.currency),y(h)):n.send(e.chatId,a.tx_old,y(h))}async function lt(e,t){let r=e.L,a=String(t||"").replace(/\D/g,"");if(!/^\d{6}$/.test(a))return n.send(e.chatId,
r.device_bad,y([[d(r.btn_cancel,"home")]]));let s=await o.rpc("bot_device_status",{p_tg:e.userId,p_public_id:a});await w(e,{});let u=y([[d(r.btn_buy,"buy")],[d(r.btn_home,"home")]]);if(s.limited)return n.send(e.chatId,r.status_limited,u);if(!s.found)return n.send(e.chatId,r.status_not_found,u);if(!s.active)return n.send(e.chatId,
r.status_inactive(a),y([[d(r.btn_support,"support")],[d(r.btn_home,"home")]]));if(s.lifetime)return n.send(e.chatId,r.status_lifetime(a),u);if(s.premium_until&&Date.parse(s.premium_until)>b()){let c=Math.max(1,Math.ceil((Date.parse(s.premium_until)-b())/864e5));return n.send(e.chatId,r.status_pro(a,
fe(s.premium_until,e.lang),c),u)}return s.free_for_all?n.send(e.chatId,r.status_free_all(a),u):n.send(e.chatId,r.status_free(a),u)}async function _t(e){let t=e.L,r=await o.rpc("bot_user_orders",{p_tg:e.userId,p_limit:5});if(!Array.isArray(r)||!r.length)return I(e,`${t.orders_title}

${t.orders_empty}`,[[d(t.btn_buy,"buy")],[d(t.btn_back,"home")]]);let a=r.map(c=>{let p=`#${c.id} • ${V(t,c)} • ${t.st[c.status]||f(c.status)}`;return c.status==="delivered"&&c.key&&(p+=`
🔑 <code>${f(c.key)}</code>`),c.status==="delivered"&&c.delivery==="device"&&(p+=`
📱 ${f(c.public_id)} → ${fe(c.premium_until,e.lang)}`),p}),s=r.find(c=>c.status==="awaiting_payment"),u=s?[[d(t.btn_resume(s.id),`resume:${s.id}`)]]:[];return u.push([d(t.btn_support,"support"),d(t.btn_back,"home")]),I(e,`${t.orders_title}

${a.join(`

`)}`,u)}async function pt(e){return await w(e,{step:"sup",at:b()}),n.send(e.chatId,e.L.sup_ask,y([[d(e.L.btn_cancel,"home")]]))}async function ft(e,t){let r=e.L,a=Rn(t);if(!["text","photo","voice"].includes(a))return n.send(e.chatId,r.sup_bad_type);let s=await o.rpc("bot_support_note",{p_tg:e.userId});
if(await w(e,{}),!s||!s.ok)return n.send(e.chatId,r.sup_limited,y([[F(r.btn_sup_direct,m.links.support)],[d(r.btn_home,"home")]]));let u="";try{let h=await o.rpc("bot_user_orders",{p_tg:e.userId,p_limit:1});Array.isArray(h)&&h[0]&&(u=`#${h[0].id} (${h[0].status})`)}catch{u=""}let c={tg_id:e.userId,first_name:e.firstName,
username:e.username},p=0;for(let h of await oe()){let $=await n.copy(h,e.chatId,t.message_id);!$||!$.ok||(p++,await n.send(h,i.sup_card(Se(c),u),{reply_parameters:{message_id:$.result.message_id,allow_sending_without_reply:!0},...y([[d(i.reply,`a:rp:${e.userId}`),d(i.profile,`a:u:${e.userId}`)],[d(i.ban,
`a:ban:${e.userId}`)]])}))}return p?n.send(e.chatId,r.sup_sent,y([[d(r.btn_sup_more,"sup"),d(r.btn_home,"home")]])):n.send(e.chatId,r.sup_failed,y([[F(r.btn_sup_direct,m.links.support)]]))}async function Le(e){return await w(e,{}),I(e,i.title(e.salesPaused),[[d(i.stats,"a:st"),d(i.pending,"a:pd")],[d(i.recent,
"a:rc"),d(i.find,"a:fd")],[d(i.key,"a:k"),d(i.device,"a:dv")],[d(i.message,"a:ms"),d(i.broadcast,"a:bc")],[d(i.chpost,"a:cp")],[d(i.settings,"s:m")],[e.salesPaused?d(i.resume,"a:rs"):d(i.pause,"a:ps")],[d(e.L.btn_home,"home")]])}async function bn(e,t){let r=await o.rpc("bot_admin_user",{p_admin:e.userId,
p_tg:Number(t)});if(!r||!r.found)return n.send(e.chatId,i.find_none,C());let a=B("ar"),s=(r.recent||[]).map(p=>i.user_recent_line(p,V(a,p))),u=i.user_card(r,ae)+(s.length?`

${s.join(`
`)}`:""),c=[[d(i.msg_user,`a:rp:${r.tg_id}`)]];return r.is_admin||c.push([r.is_banned?d(i.unban,`a:ub:${r.tg_id}`):d(i.ban,`a:ban:${r.tg_id}`)]),c.push([d(i.back,"admin")]),n.send(e.chatId,u,y(c))}async function bt(e,t,r){let a=await o.rpc("bot_admin_find",{p_admin:e.userId,p_query:String(t||"").slice(0,
80)});return await w(e,{}),!a||!a.found?n.send(e.chatId,i.find_none,y([[d(i.find,r==="msg"?"a:ms":"a:fd")],[d(i.back,"admin")]])):a.kind==="order"?r==="msg"?Oe(e,a.order.tg_id):Ne(e.chatId,a.order):r==="msg"?Oe(e,a.tg_id):bn(e,a.tg_id)}async function Oe(e,t){let r=await o.rpc("bot_admin_user",{p_admin:e.userId,
p_tg:Number(t)});return!r||!r.found?n.send(e.chatId,i.find_none,C()):(await w(e,{step:"a_rp",to:r.tg_id,lang:r.lang||"ar",at:b()}),n.send(e.chatId,i.rp_ask(r),y([[d(i.cancel,"admin")]])))}async function mt(e,t,r){if(Rn(t)==="other")return n.send(e.chatId,i.rp_bad_type);await w(e,{});let s=B(r.lang),
u=await n.send(r.to,s.from_admin),c=u;return u&&u.ok&&(c=await n.copy(r.to,e.chatId,t.message_id,y([[d(s.btn_reply_admin,"sup")]]))),!c||!c.ok?(c&&c.error_code===403&&await o.rpc("bot_mark_blocked",{p_tg:r.to}).catch(()=>{}),n.send(e.chatId,i.rp_failed(r.to),y([[d(i.profile,`a:u:${r.to}`)],[d(i.back,
"admin")]]))):n.send(e.chatId,i.rp_sent(r.to),y([[d(i.msg_user,`a:rp:${r.to}`),d(i.profile,`a:u:${r.to}`)],[d(i.back,"admin")]]))}async function ht(e,t){let r=await o.rpc("bot_admin_device",{p_admin:e.userId,p_public_id:String(t||"").replace(/\D/g,"")});return await w(e,{}),!r||!r.found?n.send(e.chatId,
i.device_not_found,y([[d(i.device,"a:dv")],[d(i.back,"admin")]])):n.send(e.chatId,i.device_info(r,ae),y([[7,30,90].map(a=>d(i.extend(a),`a:x:${r.public_id}:${a}`)),[180,365].map(a=>d(i.extend(a),`a:x:${r.public_id}:${a}`)),[d(i.back,"admin")]]))}async function yt(e){let t=await o.rpc("bot_admin_recent",
{p_admin:e.userId,p_limit:10});if(!Array.isArray(t)||!t.length)return I(e,i.no_recent,[[d(i.back,"admin")]]);let r=B("ar"),a=t.map(s=>i.recent_line(s,V(r,s),z(s.method),ae(s.decided_at)));return I(e,`${i.recent_title}

${a.join(`

`)}`,[[d(i.recent,"a:rc")],[d(i.back,"admin")]])}async function mn(e,t,r){let a=b(),s=0,u=0,c=Number(r)||0,p=!1;e:for(;;){let $=await o.rpc("bot_broadcast_batch",{p_admin:e.userId,p_after:c,p_limit:100});if(!Array.isArray($)||!$.length)break;for(let P of $){if(b()-a>45e3){p=!0;break e}let j=await n.sendPlain(P,
t);j&&j.ok?s++:(u++,j&&j.error_code===403&&await o.rpc("bot_mark_blocked",{p_tg:P}).catch(()=>{}),j&&j.error_code===429&&await ue(1e3*Math.min(Number(j.parameters&&j.parameters.retry_after)||1,5))),c=P,await ue(40)}if($.length<100)break}await w(e,p?{step:"bc_more",bc:t,after:c}:{});let h=p?[[d(i.bc_continue,
"a:bcc")],[d(i.back,"admin")]]:[[d(i.back,"admin")]];return n.send(e.chatId,i.bc_done(s,u,p),y(h))}let me=null;async function Ce(){if(me)return me;let e=await n.call("getMe",{}),t=e&&e.ok&&e.result&&e.result.username;return ur.test(String(t||""))&&(me=t),me}let he=()=>{let e=String(m.links&&m.links.channel||"").match(cr);
return e?"@"+e[1]:null},K=e=>Cn.filter(t=>Array.isArray(e.sel)&&e.sel.includes(t)),de=e=>ke.includes(e.lang)?e.lang:"ar";function hn(e,t,r){let a=p=>{let h=i.cp_btn[p];return r==="en"?h.en:r==="both"?`${h.ar} | ${h.en.replace(/^\S+\s/,"")}`:h.ar},s=p=>F(a(p),`https://t.me/${e}?start=${p}`),u=t.includes("buy")?[[s("buy")]]:[],
c=t.filter(p=>p!=="buy").map(s);for(let p=0;p<c.length;p+=2)u.push(c.slice(p,p+2));return{inline_keyboard:u}}let yn=(e,t)=>{let r=hn(e,K(t),de(t));return r.inline_keyboard.length?{reply_markup:r}:{}};function gn(e){let t=K(e),r=Cn.map(a=>d(`${t.includes(a)?"✅":"⬜"} ${i.cp_btn[a].ar}`,`a:cpt:${a}`));
return[r.slice(0,2),r.slice(2,4),[d(i.cp_lang_btn(de(e)),"a:cpl"),d(e.silent?i.cp_silent_on:i.cp_silent_off,"a:cpn")],[d(i.cp_publish,"a:cps")],[d(i.cancel,"admin")]]}async function gt(e){let t=he();return t?(await w(e,{step:"a_cp",at:b()}),n.send(e.chatId,i.cp_ask(t),y([[d(i.cancel,"admin")]]))):n.send(e.chatId,
i.cp_no_channel,C())}async function $t(e,t){if(t.media_group_id)return n.send(e.chatId,i.cp_album);if(!["text","photo","video","animation","document"].some(p=>t[p]))return n.send(e.chatId,i.cp_bad_type);let r=he();if(!r)return n.send(e.chatId,i.cp_no_channel,C());let a=await Ce();if(!a)return n.send(e.chatId,
i.cp_failed("getMe"),C());let s=e.state&&e.state.step==="a_cp_ok"?e.state:{},u={step:"a_cp_ok",src:t.message_id,sel:s.sel?K(s):["buy","prices"],lang:de(s),silent:s.silent===!0,at:b()},c=await n.copy(e.chatId,e.chatId,t.message_id,yn(a,u));return!c||!c.ok||!c.result?n.send(e.chatId,i.cp_failed(c&&c.description),
C()):(u.pv=c.result.message_id,await w(e,u),n.send(e.chatId,i.cp_panel(r,u),y(gn(u))))}async function je(e,t,r,a){if(t.step!=="a_cp_ok"||!t.src||!x(t))return n.send(e.chatId,i.expired,C());let s={...t,...r(t),at:b()};if(s.sel=K(s),await w(e,s),a&&t.pv){let u=await Ce();u&&await n.call("editMessageReplyMarkup",
{chat_id:e.chatId,message_id:t.pv,reply_markup:hn(u,s.sel,de(s))})}return I(e,i.cp_panel(he()||"",s),gn(s))}async function wt(e,t){if(t.step!=="a_cp_ok"||!t.src||!x(t))return n.send(e.chatId,i.expired,C());let r=he();if(!r)return n.send(e.chatId,i.cp_no_channel,C());let a=await Ce();if(!a)return I(e,
i.cp_failed("getMe"),[[d(i.cp_retry,"a:cps")],[d(i.cancel,"admin")]]);let s=K(t),u=await o.rpc("bot_channel_claim",{p_admin:e.userId,p_src_msg:t.src,p_channel:r,p_buttons:s});if(!u)return I(e,i.cp_already,[[d(i.cp_new,"a:cp")],[d(i.back,"admin")]]);let c=await n.copy(r,e.chatId,t.src,{...yn(a,t),...t.silent?{disable_notification:!0}:{}}),
p=!!(c&&c.ok&&c.result&&c.result.message_id);try{await o.rpc("bot_channel_result",{p_admin:e.userId,p_id:u,p_ok:p,p_channel_msg:p?c.result.message_id:null,p_error:p?null:String(c&&c.description||"unknown").slice(0,300)})}catch(h){g.error("channel result",h&&h.message)}return p?(await w(e,{}),I(e,i.cp_done(r),
[[F(i.cp_open,`https://t.me/${r.slice(1)}/${c.result.message_id}`)],[d(i.cp_new,"a:cp")],[d(i.back,"admin")]])):I(e,i.cp_failed(c&&c.description),[[d(i.cp_retry,"a:cps")],[d(i.cancel,"admin")]])}async function kt(e,t,r,a){if(r==="ok"){let c;try{c=await o.rpc("bot_fulfill",{p_order_id:a,p_actor:`admin:${e.userId}`})}catch($){if($ instanceof M&&($.is("order closed")||$.is("not found"))){let P=await o.rpc("bot_get_order",
{p_tg:e.userId,p_order_id:a});return A(e,P?i.already(P):"-",!0)}if($ instanceof M&&$.is("device not found"))return A(e,i.device_not_found,!0);throw $}if(c.already)return A(e,i.already(c),!0);let p=await Te(c);await A(e,"✅");let h=`${Ee(c)}

${i.done_approved(c,e.firstName)}${p&&p.ok?"":`
${i.notify_failed}`}`;return fn(e,h,De(c))}let s=await o.rpc("bot_reject",{p_order_id:a,p_admin:e.userId});if(!s.changed)return A(e,i.already(s),!0);let u=B(s.lang);return await n.send(s.tg_id,u.rejected(s.id),y([[d(u.btn_support,"support")]])),await A(e,"❌"),fn(e,`${Ee(s)}

${i.done_rejected(s.id)}`,De(s))}async function vt(e,t,r){let a=e.state||{},s,u=r==="a:bcs"&&a.step==="a_bc_ok"||r==="s:ok"&&a.step==="s_confirm"||/^s:dv:[01]$/.test(r)&&a.step==="s_dadd"||/^a:cp[tlns](:|$)/.test(r)&&a.step==="a_cp_ok";if(a.step&&/^(a|s)_/.test(a.step)&&!u&&(await w(e,{}),e.state={}),
s=r.match(/^a:(ok|no):(\d{1,12})$/))return kt(e,t,s[1],Number(s[2]));if(await A(e),r.startsWith("s:"))return jt(e,r,u?a:{});if(r==="admin")return Le(e);if(r==="a:st"){let c=await o.rpc("bot_admin_stats",{p_admin:e.userId});return I(e,i.stats_text(c),[[d(i.stats,"a:st")],[d(i.back,"admin")]])}if(r==="a:pd"){let c=await o.rpc("bot_admin_pending",
{p_admin:e.userId,p_limit:5});if(!Array.isArray(c)||!c.length)return I(e,i.no_pending,[[d(i.back,"admin")]]);for(let p of c)await Ne(e.chatId,p);return null}if(r==="a:rc")return yt(e);if(r==="a:fd")return await w(e,{step:"a_find",at:b()}),n.send(e.chatId,i.find_ask,y([[d(i.cancel,"admin")]]));if(r==="a:ms")return await w(e,
{step:"a_msg",at:b()}),n.send(e.chatId,i.msg_ask_who,y([[d(i.cancel,"admin")]]));if(s=r.match(/^a:u:(\d{1,15})$/))return bn(e,s[1]);if(s=r.match(/^a:rf:(\d{1,12})$/))return ct(e,Number(s[1]));if(s=r.match(/^a:rp:(\d{1,15})$/))return Oe(e,s[1]);if(r==="a:k")return I(e,i.key_title,[[7,10,33].map(c=>d(String(c),
`a:k:${c}`)),[93,187,375].map(c=>d(String(c),`a:k:${c}`)),[d("✍️ عدد آخر","a:kc")],[d(i.back,"admin")]]);if(s=r.match(/^a:k:(\d{1,4})$/)){let c=Number(s[1]);if(c<1||c>3650)return null;let p=await o.rpc("bot_admin_generate_key",{p_admin:e.userId,p_days:c});return n.send(e.chatId,i.key_made(p,c),y([[d(i.key,
"a:k")],[d(i.back,"admin")]]))}if(r==="a:kc")return await w(e,{step:"a_keyd",at:b()}),n.send(e.chatId,i.key_custom,y([[d(i.cancel,"admin")]]));if(r==="a:dv")return await w(e,{step:"a_dev",at:b()}),n.send(e.chatId,i.device_ask,y([[d(i.cancel,"admin")]]));if(s=r.match(/^a:x:(\d{6}):(\d{1,4})$/))try{let c=await o.rpc("bot_admin_extend",
{p_admin:e.userId,p_public_id:s[1],p_days:Number(s[2])});return n.send(e.chatId,i.extended(s[1],ae(c.premium_until)),C())}catch(c){if(c instanceof M&&c.is("device not found"))return n.send(e.chatId,i.device_not_found,C());if(c instanceof M&&c.is("days must be"))return null;throw c}if(r==="a:cp")return gt(e);
if(s=r.match(/^a:cpt:(buy|prices|download|support)$/)){let c=s[1];return je(e,a,p=>({sel:K(p).includes(c)?K(p).filter(h=>h!==c):[...K(p),c]}),!0)}if(r==="a:cpl")return je(e,a,c=>({lang:ke[(ke.indexOf(de(c))+1)%ke.length]}),!0);if(r==="a:cpn")return je(e,a,c=>({silent:c.silent!==!0}),!1);if(r==="a:cps")return wt(e,
a);if(r==="a:bc")return await w(e,{step:"a_bc",at:b()}),n.send(e.chatId,i.bc_ask,y([[d(i.cancel,"admin")]]));if(r==="a:bcs")return a.step==="a_bc_ok"&&a.bc&&x(a)?mn(e,a.bc,0):n.send(e.chatId,i.expired,C());if(r==="a:bcc"&&a.step==="bc_more"&&a.bc)return mn(e,a.bc,a.after);if(s=r.match(/^a:(ban|ub):(\d{1,15})$/)){try{await o.rpc("bot_admin_set_ban",
{p_admin:e.userId,p_tg:Number(s[2]),p_banned:s[1]==="ban"})}catch(c){if(c instanceof M&&c.is("cannot ban"))return n.send(e.chatId,i.cannot_ban);throw c}return n.send(e.chatId,s[1]==="ban"?i.banned(s[2]):i.unbanned(s[2]),y([[s[1]==="ban"?d(i.unban,`a:ub:${s[2]}`):d(i.ban,`a:ban:${s[2]}`),d(i.profile,
`a:u:${s[2]}`)]]))}if(r==="a:ps"||r==="a:rs"){let c=r==="a:ps";return await o.rpc("bot_admin_set_setting",{p_admin:e.userId,p_key:"sales_paused",p_value:c}),e.salesPaused=c,await n.send(e.chatId,c?i.paused_now:i.resumed_now),e.cbMsg=null,Le(e)}return null}let It=()=>B("ar"),ce=e=>It().plan_label[e]||e,
Be={plans:"الباقات",custom:"المدة المخصصة",discounts:"أكواد الخصم",methods:"وسائل الدفع",links:"روابط التواصل",texts:"النصوص"};function $n(e){let t;if(t=e.match(/^p\.(day|week|month|m3|m6|year)\.(usd|days|bonus)$/)){let r=m.raw.plans.find(s=>s.id===t[1]);if(!r)return null;let a=t[2]==="usd"?"money":t[2]==="days"?"days":"bonus";
return{k:"plans",id:t[1],f:t[2],kind:a,cur:r[t[2]],label:`${ce(t[1])} — ${i.cfg_field[t[2]]}`}}if(t=e.match(/^c\.(perMonthUsd|bonus|min|max)$/)){let r=t[1]==="perMonthUsd"?"money":t[1]==="bonus"?"bonus":"months";return{k:"custom",f:t[1],kind:r,cur:m.raw.custom[t[1]],label:`${i.cfg_custom} — ${i.cfg_field[t[1]]}`}}if(t=e.match(/^m\.(binance|paypal|redotpay|vodafone)\.(payTo|payLink|payName)$/)){let r=m.raw.methods.find(s=>s.id===t[1]);
if(!r)return null;let a=t[2]==="payTo"?"account":t[2]==="payLink"?"link":"name";return{k:"methods",id:t[1],f:t[2],kind:a,cur:r[t[2]],label:`${z(t[1])} — ${i.cfg_field[t[2]]}`,sensitive:t[2]!=="payName"}}if(e==="m.stars.rate"){let r=m.raw.methods.find(a=>a.id==="stars");return r?{k:"methods",id:"stars",
f:"rate",kind:"stars_rate",cur:r.rate,label:`${z("stars")} — ${i.cfg_field.rate}`}:null}if(t=e.match(/^l\.(telegramUser|channel)$/))return{k:"links",f:t[1],kind:t[1]==="telegramUser"?"tguser":"tgchannel",cur:m.raw.links[t[1]],label:i.cfg_field[t[1]],sensitive:!0};if((t=e.match(/^x\.([a-z_]{3,20})\.(ar|en)$/))&&te.includes(t[1])){let r=m.raw.texts[t[1]]||{};
return{k:"texts",key:t[1],lang:t[2],kind:"text",cur:r[t[2]]||"",label:`${i.cfg_text_names[t[1]]} — ${t[2]==="ar"?"العربية":"English"}`}}return null}function St(e,t){let r=String(t||"").trim(),a=Qe(r).replace(/[$\s]/g,"").replace(/[٫,]/g,".");switch(e.kind){case"money":{let s=Number(a);return!/^\d{1,4}(\.\d{1,2})?$/.test(a)||!(s>0)||s>1e3?{err:i.cfg_bad.money}:{v:s}}case"days":{let s=Number(a);
return/^\d{1,4}$/.test(a)&&s>=1&&s<=3650?{v:s}:{err:i.cfg_bad.days}}case"bonus":{let s=Number(a);return/^\d{1,3}$/.test(a)&&s>=0&&s<=365?{v:s}:{err:i.cfg_bad.bonus}}case"months":{let s=Number(a);return/^\d{1,2}$/.test(a)&&s>=1&&s<=24?{v:s}:{err:i.cfg_bad.months}}case"stars_rate":{let s=Number(a.replace(/⭐/g,
""));return/^\d{2,4}$/.test(a.replace(/⭐/g,""))&&s>=10&&s<=1e3?{v:s}:{err:i.cfg_bad.stars_rate}}case"account":return r.length>=3&&r.length<=120&&!/[<>\x00-\x1f\x7f]/.test(r)?{v:r}:{err:i.cfg_bad.account};case"name":return r==="-"?{v:""}:r.length<=60&&!/[<>\x00-\x1f\x7f]/.test(r)?{v:r}:{err:i.cfg_bad.name};
case"link":return r==="-"?{v:""}:/^https:\/\/[^\s"'<>]{4,}$/.test(r)&&r.length<=300?{v:r}:{err:i.cfg_bad.link};case"tguser":{let s=r.replace(/^https?:\/\/t\.me\//i,"").replace(/^@/,"");return/^[A-Za-z][A-Za-z0-9_]{4,31}$/.test(s)?{v:s}:{err:i.cfg_bad.tguser}}case"tgchannel":{let s=/^@[A-Za-z0-9_]{3,64}$/.test(r)?"https://t.me/"+r.slice(1):r.replace(/^http:\/\//i,
"https://");return/^https:\/\/t\.me\/[A-Za-z0-9_+/]{3,64}$/.test(s)?{v:s}:{err:i.cfg_bad.tgchannel}}case"text":return r==="-"?{v:""}:r.length>1500?{err:i.cfg_bad.text_long}:/[<>]/.test(r)||/[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(r)?{err:i.cfg_bad.text_chars}:{v:r}}return{err:i.cfg_bad.generic}}function wn(e,
t){let r=structuredClone(t);switch(e.t){case"plans":{let a=r.plans.find(s=>s.id===e.id);return a?(a[e.f]=e.v,["plans",r.plans]):null}case"custom":return r.custom[e.f]=e.v,["custom",r.custom];case"dadd":return r.discounts[e.code]={pct:e.v,site:e.site===!0},["discounts",r.discounts];case"ddel":return r.discounts[e.code]?(delete r.discounts[e.code],
["discounts",r.discounts]):null;case"dsite":return r.discounts[e.code]?(r.discounts[e.code].site=e.v,["discounts",r.discounts]):null;case"methods":{let a=r.methods.find(s=>s.id===e.id);return a?(a[e.f]=e.v,["methods",r.methods]):null}case"links":return r.links[e.f]=e.v,["links",r.links];case"texts":{let a={...r.texts[e.key]||{}};
return e.v?a[e.lang]=e.v:delete a[e.lang],Object.keys(a).length?r.texts[e.key]=a:delete r.texts[e.key],["texts",r.texts]}case"treset":return delete r.texts[e.key],["texts",r.texts]}return null}let Re=(e,t)=>e.kind==="money"?`${t}$`:e.kind==="days"||e.kind==="bonus"?`${t} يوم`:e.kind==="months"?`${t} شهر`:e.kind==="stars_rate"?`1$ = ${t} ⭐`:e.kind==="text"?t?f(t):"<i>(النص الافتراضي)</i>":t?`<code>${f(t)}</code>`:"<i>(فارغ)</i>";
async function ye(e){return await N(!0),await w(e,{}),I(e,i.cfg_title,[[d(i.cfg_plans,"s:pl"),d(i.cfg_custom,"s:cu")],[d(i.cfg_disc,"s:dc"),d(i.cfg_methods,"s:me")],[d(i.cfg_links,"s:ln"),d(i.cfg_texts,"s:tx")],[d(i.cfg_games,"s:gm")],[d(i.cfg_history,"s:hi")],[d(i.back,"admin")]])}async function Ue(e){let t=await o.rpc("get_supported_games",
{});return(Array.isArray(t)?t:[]).find(r=>r&&r.id===e)||null}async function ge(e,t){let r=await Ue("8bp");return r?(await w(e,{}),I(e,(t?t+`

`:"")+i.cfg_games_title(r),[[d(i.cfg_games_edit,"s:gv")],[d(r.enabled?i.cfg_games_off:i.cfg_games_on,"s:gt")],[d(i.cfg_back,"s:m")]])):I(e,e.L.error,[[d(i.cfg_back,"s:m")]])}async function At(e,t){let r=String(t||"").split(/[\s,،]+/).map(s=>s.trim()).filter(Boolean),a=r.find(s=>!dr.test(s)||/\*./.test(s));
if(!r.length||r.length>20||a)return n.send(e.chatId,i.cfg_games_bad(a||""));try{await o.rpc("bot_admin_game_save",{p_admin:e.userId,p_game:"8bp",p_versions:r,p_enabled:null})}catch(s){if(s instanceof M&&s.is("bad version"))return n.send(e.chatId,i.cfg_games_bad(""));throw s}return e.cbMsg=null,ge(e,
i.cfg_games_saved)}async function qe(e){let t=m.raw.plans.map(s=>i.cfg_plan_line(ce(s.id),s)),r=m.raw.plans.map(s=>d(ce(s.id),`s:p:${s.id}`)),a=[];for(let s=0;s<r.length;s+=3)a.push(r.slice(s,s+3));return a.push([d(i.cfg_back,"s:m")]),I(e,`${i.cfg_plans_title}

${t.join(`
`)}`,a)}async function Pt(e,t){let r=m.raw.plans.find(a=>a.id===t);return r?I(e,i.cfg_plan_detail(ce(t),r),[[d(i.cfg_edit_price,`s:e:p.${t}.usd`)],[d(i.cfg_edit_days,`s:e:p.${t}.days`),d(i.cfg_edit_bonus,`s:e:p.${t}.bonus`)],[d(r.hidden?i.cfg_show:i.cfg_hide,`s:t:p.${t}`)],[d(i.cfg_back,"s:pl")]]):qe(e)}async function Tt(e){let t=m.raw.custom;
return I(e,i.cfg_custom_detail(t),[[d(i.cfg_edit_price,"s:e:c.perMonthUsd"),d(i.cfg_edit_bonus,"s:e:c.bonus")],[d(i.cfg_edit_min,"s:e:c.min"),d(i.cfg_edit_max,"s:e:c.max")],[d(t.hidden?i.cfg_show:i.cfg_hide,"s:t:c")],[d(i.cfg_back,"s:m")]])}async function Fe(e){let t=Object.entries(m.raw.discounts),
r=`${i.cfg_disc_title}

${t.length?t.map(([s,u])=>i.cfg_disc_line(s,u)).join(`
`):i.cfg_disc_none}`,a=t.slice(0,20).map(([s,u])=>[d(`🗑 ${s}`,`s:dd:${s}`),d(u.site?i.cfg_disc_site_off:i.cfg_disc_site_on,`s:ds:${s}`)]);return a.push([d(i.cfg_disc_add,"s:da")],[d(i.cfg_back,"s:m")]),I(e,r,a)}async function He(e){let t=m.raw.methods.map(r=>i.cfg_method_line(z(r.id),r));return I(e,
`${i.cfg_methods_title}

${t.join(`

`)}`,[...m.raw.methods.map(r=>[d(z(r.id),`s:mm:${r.id}`)]),[d(i.cfg_back,"s:m")]])}async function Dt(e,t){let r=m.raw.methods.find(a=>a.id===t);return r?t==="stars"?I(e,i.cfg_stars_detail(z(t),r),[[d(i.cfg_edit_rate,"s:e:m.stars.rate")],[d(r.enabled?i.cfg_disable:i.cfg_enable,"s:t:m.stars")],[d(i.cfg_back,
"s:me")]]):I(e,i.cfg_method_detail(z(t),r,ne[t]),[[d(i.cfg_edit_account,`s:e:m.${t}.payTo`)],[d(i.cfg_edit_link,`s:e:m.${t}.payLink`),d(i.cfg_edit_name,`s:e:m.${t}.payName`)],[d(r.enabled?i.cfg_disable:i.cfg_enable,`s:t:m.${t}`)],[d(i.cfg_back,"s:me")]]):He(e)}async function Et(e){return I(e,i.cfg_links_detail(m.raw.links),
[[d(i.cfg_edit_tguser,"s:e:l.telegramUser")],[d(i.cfg_edit_channel,"s:e:l.channel")],[d(i.cfg_back,"s:m")]])}async function kn(e){let t=te.map(r=>[d(`${m.raw.texts[r]?"✏️ ":""}${i.cfg_text_names[r]}`,`s:x:${r}`)]);return t.push([d(i.cfg_back,"s:m")]),I(e,i.cfg_texts_title,t)}function Nt(e,t){let r=B(t);
return e==="welcome"?r.welcome("{name}"):e.startsWith("faq_")&&(r.faq[e.slice(4)]||[])[1]||""}async function vn(e,t){if(!te.includes(t))return kn(e);let r=m.raw.texts[t]||{},a=c=>r[c]?re(r[c],{name:"{name}"}):Nt(t,c)||i.cfg_text_empty,s=`${i.cfg_text_head(i.cfg_text_names[t],i.cfg_text_help[t])}

🇸🇦 <b>العربية${r.ar?" (معدّل)":""}:</b>
${a("ar")}

🇬🇧 <b>English${r.en?" (edited)":""}:</b>
${a("en")}`,u=[[d(i.cfg_edit_ar,`s:e:x.${t}.ar`),d(i.cfg_edit_en,`s:e:x.${t}.en`)]];return(r.ar||r.en)&&u.push([d(i.cfg_text_reset,`s:tr:${t}`)]),u.push([d(i.cfg_back,"s:tx")]),n.send(e.chatId,s.slice(0,4e3),y(u))}async function Mt(e){let t=await o.rpc("bot_admin_config_history",{p_admin:e.userId,p_limit:10});
if(!Array.isArray(t)||!t.length)return I(e,i.cfg_history_none,[[d(i.cfg_back,"s:m")]]);let r=t.map(s=>i.cfg_history_line(s,Be[s.key]||s.key,ae(s.changed_at))),a=t.filter(s=>s.can_undo).slice(0,5).map(s=>[d(i.cfg_undo_btn(s.id,Be[s.key]||s.key),`s:u:${s.id}`)]);return a.push([d(i.cfg_back,"s:m")]),I(e,
`${i.cfg_history_title}

${r.join(`
`)}`,a)}async function G(e,t,r,a,s,u){await w(e,{step:"s_confirm",op:t,back:u,at:b()});let c=t.sensitive?`

${i.cfg_sensitive_warn}`:"";return n.send(e.chatId,i.cfg_confirm(s,r,a)+c,y([[d(t.sensitive?i.cfg_save_sensitive:i.cfg_save,"s:ok")],[d(i.cancel,u||"s:m")]]))}let We=e=>e.t==="plans"?`s:p:${e.id}`:e.t==="custom"?"s:cu":["dadd","ddel","dsite"].includes(e.t)?"s:dc":e.t==="methods"?`s:mm:${e.id}`:e.t==="links"?"s:ln":["texts",
"treset"].includes(e.t)?`s:x:${e.key}`:"s:m";async function Lt(e,t){await N(!0);let r=$n(t);if(!r)return ye(e);await w(e,{step:"s_val",target:t,at:b()});let a=i.cfg_hint[r.kind]||"";return n.send(e.chatId,i.cfg_ask(r.label,Re(r,r.cur),a),y([[d(i.cancel,"s:m")]]))}async function Ot(e,t,r){await N(!0);
let a=$n(r.target);if(!a)return await w(e,{}),ye(e);let s=typeof t.text=="string"?t.text:"";if(!s.trim())return n.send(e.chatId,i.cfg_bad.generic);let u=St(a,s);if(u.err)return n.send(e.chatId,u.err,y([[d(i.cancel,"s:m")]]));let c;a.k==="plans"?c={t:"plans",id:a.id,f:a.f,v:u.v}:a.k==="custom"?c={t:"custom",
f:a.f,v:u.v}:a.k==="methods"?c={t:"methods",id:a.id,f:a.f,v:u.v,sensitive:a.sensitive}:a.k==="links"?c={t:"links",f:a.f,v:u.v,sensitive:!0}:c={t:"texts",key:a.key,lang:a.lang,v:u.v};let p=wn(c,m.raw);if(!p||!Ge(p[0],p[1]))return n.send(e.chatId,i.cfg_bad.rules,y([[d(i.cancel,"s:m")]]));if(a.k==="texts"&&u.v){let h=await n.send(e.chatId,
`${i.cfg_preview}

${re(u.v,{name:e.firstName})}`);if(!h||!h.ok)return n.send(e.chatId,i.cfg_bad.text_chars)}return G(e,c,Re(a,a.cur),Re(a,u.v),a.label,We(c))}async function Ct(e,t){await N(!0);let r;try{if(t.t==="undo")r=await o.rpc("bot_admin_config_undo",{p_admin:e.userId,p_history_id:t.hid});else{let s=wn(t,m.raw);
if(!s)return n.send(e.chatId,i.cfg_bad.rules,y([[d(i.cfg_back,"s:m")]]));r=await o.rpc("bot_admin_set_config",{p_admin:e.userId,p_key:s[0],p_value:s[1]})}}catch(s){if(s instanceof M&&(s.is("invalid config")||s.is("nothing to undo")||s.is("history not found")))return n.send(e.chatId,i.cfg_rejected(String(s.message).replace(/^invalid config:\s*/i,
"")),y([[d(i.cfg_back,"s:m")]]));throw s}if(await w(e,{}),await N(!0),!r||!r.changed)return n.send(e.chatId,i.cfg_nochange,y([[d(i.cfg_back,We(t))]]));await n.send(e.chatId,i.cfg_saved,y([[d(i.cfg_back,We(t))],[d(i.back,"admin")]]));let a=t.t==="undo"?r.key:t.t;if(["methods","links"].includes(a)||t.sensitive){let s=typeof t.v=="boolean"?t.v?i.cfg_enabled:i.cfg_disabled:`<code>${f(t.v||"-")}</code>`,
u=t.t==="methods"||t.t==="links"?`${t.id?f(z(t.id))+" — ":""}${i.cfg_field[t.f]||""}: ${s}`:"";for(let c of await oe())await n.send(c,i.cfg_alert(Be[a]||a,`${f(e.firstName)} (<code>${e.userId}</code>)`,u))}return null}async function jt(e,t,r){let a;if(t==="s:m")return ye(e);if(await N(!0),t==="s:pl")return qe(e);
if(a=t.match(/^s:p:(day|week|month|m3|m6|year)$/))return Pt(e,a[1]);if(t==="s:cu")return Tt(e);if(t==="s:dc")return Fe(e);if(t==="s:me")return He(e);if(a=t.match(/^s:mm:(binance|stars|paypal|redotpay|vodafone)$/))return Dt(e,a[1]);if(t==="s:ln")return Et(e);if(t==="s:tx")return kn(e);if(a=t.match(/^s:x:([a-z_]{3,20})$/))return vn(e,
a[1]);if(t==="s:hi")return Mt(e);if(t==="s:gm")return ge(e);if(t==="s:gv"){let s=await Ue("8bp");return await w(e,{step:"s_gv",at:b()}),n.send(e.chatId,i.cfg_games_ask(s?s.versions:[]),y([[d(i.cancel,"s:gm")]]))}if(t==="s:gt"){let s=await Ue("8bp");return s?(await o.rpc("bot_admin_game_save",{p_admin:e.userId,
p_game:"8bp",p_versions:null,p_enabled:!s.enabled}),ge(e,i.cfg_games_saved)):ge(e)}if(a=t.match(/^s:e:([A-Za-z0-9_.]{3,40})$/))return Lt(e,a[1]);if(a=t.match(/^s:t:p\.(day|week|month|m3|m6|year)$/)){let s=m.raw.plans.find(u=>u.id===a[1]);return s?G(e,{t:"plans",id:a[1],f:"hidden",v:!s.hidden},s.hidden?i.cfg_hidden:i.cfg_visible,
s.hidden?i.cfg_visible:i.cfg_hidden,ce(a[1]),`s:p:${a[1]}`):qe(e)}if(t==="s:t:c"){let s=m.raw.custom;return G(e,{t:"custom",f:"hidden",v:!s.hidden},s.hidden?i.cfg_hidden:i.cfg_visible,s.hidden?i.cfg_visible:i.cfg_hidden,i.cfg_custom,"s:cu")}if(a=t.match(/^s:t:m\.(binance|stars|paypal|redotpay|vodafone)$/)){let s=m.raw.methods.find(u=>u.id===a[1]);
return s?G(e,{t:"methods",id:a[1],f:"enabled",v:!s.enabled},s.enabled?i.cfg_enabled:i.cfg_disabled,s.enabled?i.cfg_disabled:i.cfg_enabled,z(a[1]),`s:mm:${a[1]}`):He(e)}if(a=t.match(/^s:ds:([A-Z0-9]{3,20})$/)){let s=m.raw.discounts[a[1]];return s?G(e,{t:"dsite",code:a[1],v:!s.site},s.site?i.cfg_disc_where(!0):i.cfg_disc_where(!1),
i.cfg_disc_where(!s.site),a[1],"s:dc"):Fe(e)}if(a=t.match(/^s:dd:([A-Z0-9]{3,20})$/)){let s=m.raw.discounts[a[1]];return s?G(e,{t:"ddel",code:a[1]},`${s.pct}%`,i.cfg_deleted,a[1],"s:dc"):Fe(e)}if(t==="s:da")return await w(e,{step:"s_dadd",at:b()}),n.send(e.chatId,i.cfg_disc_ask,y([[d(i.cancel,"s:dc")]]));
if(a=t.match(/^s:dv:([01])$/)){if(r.step!=="s_dadd"||!r.code||!x(r))return n.send(e.chatId,i.expired,C());let s={t:"dadd",code:r.code,v:r.pct,site:a[1]==="1"};return G(e,s,m.raw.discounts[r.code]?`${m.raw.discounts[r.code].pct}%`:i.cfg_new,`${r.pct}% • ${i.cfg_disc_where(s.site)}`,r.code,"s:dc")}return(a=t.match(/^s:tr:([a-z_]{3,20})$/))&&te.includes(a[1])?m.raw.texts[a[1]]?G(e,
{t:"treset",key:a[1]},i.cfg_text_custom,i.cfg_text_default,i.cfg_text_names[a[1]],`s:x:${a[1]}`):vn(e,a[1]):(a=t.match(/^s:u:(\d{1,12})$/))?G(e,{t:"undo",hid:Number(a[1]),sensitive:!1},i.cfg_undo_now,i.cfg_undo_before(a[1]),i.cfg_history,"s:hi"):t==="s:ok"?r.step!=="s_confirm"||!r.op||!x(r)?n.send(e.chatId,
i.expired,C()):r.op.sensitive&&!r.armed?(await w(e,{...r,armed:!0,at:b()}),n.send(e.chatId,i.cfg_confirm2,y([[d(i.cfg_save_final,"s:ok")],[d(i.cancel,r.back||"s:m")]]))):Ct(e,r.op):ye(e)}async function Bt(e,t){let r=Qe(String(t||"")).trim().toUpperCase().match(/^([A-Z0-9]{3,20})\s*[:=-]?\s*(\d{1,2})\s*%?$/);
return!r||Number(r[2])<1||Number(r[2])>90?n.send(e.chatId,i.cfg_disc_bad,y([[d(i.cancel,"s:dc")]])):(await N(!0),!m.raw.discounts[r[1]]&&Object.keys(m.raw.discounts).length>=50?n.send(e.chatId,i.cfg_disc_full):(await w(e,{step:"s_dadd",code:r[1],pct:Number(r[2]),at:b()}),n.send(e.chatId,i.cfg_disc_where_ask(r[1],
Number(r[2])),y([[d(i.cfg_disc_both,"s:dv:1")],[d(i.cfg_disc_bot,"s:dv:0")],[d(i.cancel,"s:dc")]]))))}async function Z(e,t){switch(t){case"buy":return W(e);case"prices":return tn(e);case"methods":return rn(e);case"faq":return an(e);case"support":return et(e);case"status":return rt(e);case"download":return xn(e);
case"guide":case"activate":return on(e);case"orders":return _t(e);case"paid":return sn(e,"problem");case"terms":return nt(e);case"paysupport":return tt(e);default:return U(e,t==="greet")}}async function Rt(e,t){let r=e.L,a=String(t.data||"").slice(0,64),s=e.state||{},u;if(u=a.match(/^lang:(ar|en)$/))return E(e,
()=>o.rpc("bot_set_lang",{p_tg:e.userId,p_lang:u[1]})),e.lang=u[1],e.L=B(u[1]),e.langSet=!0,await A(e),!s.step&&s.after==="dev"&&/^\d{6}$/.test(String(s.dev))?(await n.send(e.chatId,ve(e),y(ie(e.L,e.isAdmin))),e.cbMsg=null,dn(e,Number(s.dev))):!s.step&&Xe.has(s.after)?(await w(e,{}),await n.send(e.chatId,
ve(e),y(ie(e.L,e.isAdmin))),e.cbMsg=null,Z(e,s.after)):U(e,!0);if(!e.langSet)return await A(e),n.send(e.chatId,r.choose_lang,y(pe()));if(a==="admin"||a.startsWith("a:")||a.startsWith("s:"))return e.isAdmin?vt(e,t,a):A(e);if(await A(e),["home","buy","prices","methods","faq","support","status","download",
"guide","orders","terms","paysupport"].includes(a))return Z(e,a);if(u=a.match(/^f:([a-z]{1,12})$/))return sn(e,u[1]);if(a==="sup")return pt(e);if(a==="custom")return e.salesPaused&&!e.isAdmin?ee(e):cn(e);if(a==="disc")return await w(e,{step:"disc",draft:s.draft||{}}),n.send(e.chatId,r.ask_discount,y([[d(r.btn_cancel,
"buy")]]));if(u=a.match(/^p:([a-z0-9]{1,10})$/))return e.salesPaused&&!e.isAdmin?ee(e):m.planById(u[1])?un(e,{...s.draft||{},pl:u[1],mo:null}):W(e);if(u=a.match(/^c:(\d{1,2})$/))return e.salesPaused&&!e.isAdmin?ee(e):m.customPlan(Number(u[1]))?un(e,{...s.draft||{},pl:"custom",mo:Number(u[1])}):cn(e);
if(u=a.match(/^m:([a-z]{1,12})$/)){let c=m.methodById(u[1]);return!c||!c.enabled||!se(s.draft)?W(e):/^\d{6}$/.test(String(s.draft.dev||""))?Ae(e,{...s.draft,me:u[1]},Number(s.draft.dev)):at(e,{...s.draft,me:u[1]})}if(a==="d:key")return!se(s.draft)||!m.methodById(s.draft&&s.draft.me)?W(e):Ae(e,s.draft,
null);if(a==="d:dev")return!se(s.draft)||!m.methodById(s.draft&&s.draft.me)?W(e):(await w(e,{step:"dev_order",draft:s.draft}),n.send(e.chatId,r.ask_device,y([[d(r.btn_back,`m:${s.draft.me}`)]])));if(u=a.match(/^manual:(\d{1,12})$/)){let c=await o.rpc("bot_get_order",{p_tg:e.userId,p_order_id:Number(u[1])});
return!c||c.status!=="awaiting_payment"||c.tg_id!==e.userId?n.send(e.chatId,r.expired_order):c.method==="stars"?n.send(e.chatId,r.stars_use_button,y([[d(r.btn_resend_invoice,`resume:${c.id}`)]])):(await w(e,{step:"rcpt",order:c.id,tx:s.order===c.id&&s.tx||null}),n.send(e.chatId,r.ask_receipt))}if(u=a.match(/^resume:(\d{1,12})$/)){let c=await o.rpc("bot_get_order",
{p_tg:e.userId,p_order_id:Number(u[1])});return!c||c.status!=="awaiting_payment"||c.tg_id!==e.userId?n.send(e.chatId,r.expired_order):(e.cbMsg=null,Pe(e,c))}if(u=a.match(/^cancel:(\d{1,12})$/)){let c=e.cbInvoice?n.call("deleteMessage",{chat_id:e.chatId,message_id:e.cbMsg}):null;return await Promise.all([o.rpc("bot_cancel_order",
{p_tg:e.userId,p_order_id:Number(u[1])}),c]),w(e,{}),I(e,r.order_cancelled,ie(r,e.isAdmin))}return U(e)}function Ut(e){if(Array.isArray(e.photo)&&e.photo.length){let r=e.photo[e.photo.length-1];return{id:"p:"+r.file_id,uid:String(r.file_unique_id||"")}}let t=e.document;return t&&/^(image\/|application\/pdf$)/.test(String(t.mime_type||""))?{id:"d:"+t.file_id,
uid:String(t.file_unique_id||"")}:null}async function In(e,t){let r=e.L,a=typeof t.text=="string"?Qe(t.text.trim().slice(0,1e3)):"",s=e.state||{},u;if(/^\/myid\b/.test(a))return n.send(e.chatId,r.myid(e.userId));if(/^\/start\b/.test(a)){let h=a.match(/^\/start(?:@\w+)?\s+dev_(\d{6})$/);if(h)return e.langSet?dn(e,
Number(h[1])):(w(e,{after:"dev",dev:Number(h[1])}),n.send(e.chatId,r.choose_lang,y(pe())));u=a.match(/^\/start(?:@\w+)?\s+([A-Za-z]{1,12})$/);let $=u?u[1].toLowerCase():"";return e.langSet?Xe.has($)?(await w(e,{}),Z(e,$)):U(e,!0):(await w(e,Xe.has($)?{after:$}:{}),n.send(e.chatId,r.choose_lang,y(pe())))}if(!e.langSet||/^\/lang\b/.test(a))return n.send(e.chatId,
r.choose_lang,y(pe()));if(/^\/(menu|cancel)\b/.test(a))return U(e);if(u=a.match(/^\/(buy|prices|faq|support|status|orders|download|guide|help)\b/))return await w(e,{}),Z(e,u[1]==="help"?"guide":u[1]);if(/^\/(terms|paysupport)\b/.test(a))return w(e,{}),Z(e,a.startsWith("/terms")?"terms":"paysupport");
if(/^\/admin\b/.test(a))return e.isAdmin?Le(e):U(e);if(/^\//.test(a))return U(e);if(or.has(s.step)&&!x(s)){if(await w(e,{}),/^(a|s)_/.test(s.step)&&e.isAdmin)return n.send(e.chatId,i.expired,C());s={}}let c=Ut(t),p=typeof t.caption=="string"?t.caption:"";switch(s.step){case"disc":{let h=a.toUpperCase().replace(/[^A-Z0-9]/g,
"").slice(0,20),$=Object.prototype.hasOwnProperty.call(m.discounts,h)&&Number(m.discounts[h])||0;return $?(await n.send(e.chatId,r.discount_ok(h,$)),e.state={step:"buy",draft:{...s.draft||{},dc:h,dp:$}},W(e)):(await n.send(e.chatId,r.discount_bad),e.state={step:"buy",draft:s.draft||{}},W(e))}case"dev_order":{let h=a.replace(/\D/g,
"");if(!/^\d{6}$/.test(h))return n.send(e.chatId,r.device_bad);let $=await o.rpc("bot_device_status",{p_tg:e.userId,p_public_id:h});return $.limited?n.send(e.chatId,r.status_limited):$.found?Ae(e,s.draft,Number(h)):n.send(e.chatId,r.device_unknown)}case"status":return lt(e,a);case"pay":{if(s.me==="stars"){let P=a?Je(a):null;
return["prices","support","download","status"].includes(P)?Z(e,P):n.send(e.chatId,r.stars_use_button,y([[d(r.btn_resend_invoice,`resume:${s.order}`)],[d(r.btn_cancel_order,`cancel:${s.order}`)]]))}if(c){let P=Y(p);return X.test(P)?Me(e,s.order,P,c):(await w(e,{step:"rcpt_tx",order:s.order,rc:c.id,ru:c.uid}),
n.send(e.chatId,r.ask_txid_after_receipt))}if(!a)return n.send(e.chatId,r.need_receipt_photo);let h=Y(a)?null:Je(a);if(["prices","support","download","status"].includes(h))return Z(e,h);if(s.me==="binance")return ut(e,s.order,a);let $=Y(a);return X.test($)&&await w(e,{step:"rcpt",order:s.order,tx:$}),
n.send(e.chatId,r.ask_receipt)}case"rcpt":{if(!c){let P=Y(a);return X.test(P)&&await w(e,{...s,tx:P}),n.send(e.chatId,r.need_receipt_photo)}let h=Y(p),$=X.test(h)?h:s.tx;return $&&X.test($)?Me(e,s.order,$,c):(await w(e,{step:"rcpt_tx",order:s.order,rc:c.id,ru:c.uid}),n.send(e.chatId,r.ask_txid_after_receipt))}case"rcpt_tx":{if(c)return await w(e,
{...s,rc:c.id,ru:c.uid}),n.send(e.chatId,r.ask_txid_after_receipt);let h=Y(a);return X.test(h)?s.rc?Me(e,s.order,h,{id:s.rc,uid:s.ru||""}):(await w(e,{step:"rcpt",order:s.order,tx:h}),n.send(e.chatId,r.need_receipt_photo)):n.send(e.chatId,r.ask_txid_after_receipt)}case"sup":return ft(e,t);case"a_dev":return e.isAdmin?ht(e,
a):U(e);case"a_keyd":{if(!e.isAdmin)return U(e);let h=Number(a);if(!Number.isInteger(h)||h<1||h>3650)return n.send(e.chatId,i.bad_number);await w(e,{});let $=await o.rpc("bot_admin_generate_key",{p_admin:e.userId,p_days:h});return n.send(e.chatId,i.key_made($,h),y([[d(i.key,"a:k")],[d(i.back,"admin")]]))}case"a_find":case"a_msg":return e.isAdmin?a?bt(e,
a,s.step==="a_msg"?"msg":"find"):n.send(e.chatId,s.step==="a_msg"?i.msg_ask_who:i.find_ask):U(e);case"a_rp":return e.isAdmin?mt(e,t,s):U(e);case"s_val":return e.isAdmin?Ot(e,t,s):U(e);case"s_dadd":return e.isAdmin?s.code?n.send(e.chatId,i.cfg_disc_pick,y([[d(i.cfg_disc_both,"s:dv:1")],[d(i.cfg_disc_bot,
"s:dv:0")],[d(i.cancel,"s:dc")]])):Bt(e,a):U(e);case"s_gv":return e.isAdmin?At(e,a):U(e);case"a_cp":case"a_cp_ok":return e.isAdmin?$t(e,t):U(e);case"a_bc":{if(!e.isAdmin)return U(e);let h=typeof t.text=="string"?t.text.slice(0,3500):"";return h.trim()?(await w(e,{step:"a_bc_ok",bc:h,at:b()}),n.send(e.chatId,
i.bc_preview(h),y([[d(i.bc_send,"a:bcs")],[d(i.cancel,"admin")]]))):n.send(e.chatId,i.bc_ask)}default:{let h=Y(a);if(c||X.test(h)&&h.length>=8){let P=await ln(e);if(P)return e.state={step:"pay",order:P.id,me:P.method},In(e,t)}let $=Je(a||p);if($==="paid"){let P=await ln(e);if(P)return Pe(e,P)}return $?Z(e,
$):n.send(e.chatId,r.unknown,y(ie(r,e.isAdmin)))}}}let qt=e=>!!(e&&(e.pre_checkout_query||e.message&&e.message.successful_payment));async function Ft(e){if(e&&e.pre_checkout_query)return it(e.pre_checkout_query);if(e&&e.message&&e.message.successful_payment)return ot(e.message);let t=b(),r=e&&e.callback_query,
a=e&&(e.message||null),s=r&&r.from||a&&a.from,u=r&&r.message&&r.message.chat||a&&a.chat;if(!s||!u||s.is_bot)return;if(u.type!=="private"){a&&(u.type==="group"||u.type==="supergroup")&&await n.leave(u.id);return}let c=Number(s.id);if(Number(u.id)!==c)return;let p={cbId:r?r.id:null,acked:!1,writes:null,
userId:c,chatId:c},h=r&&!_r.test(String(r.data||""))?A(p):null;try{let[$]=await Promise.all([o.rpc("bot_touch",{p_tg:c,p_first:String(s.first_name||"").slice(0,64),p_username:String(s.username||"").slice(0,64),p_update_id:Number(e.update_id)||null}),N()]);if(!$||$.duplicate)return;let P=String(s.language_code||""),
j=$.lang||(P&&!P.startsWith("ar")?"en":"ar");if(Object.assign(p,{firstName:s.first_name||"",username:s.username||"",lang:j,L:B(j),langSet:!!$.lang,state:$.state||{},isAdmin:!!$.is_admin,salesPaused:!!$.sales_paused,cbMsg:r&&r.message?r.message.message_id:null,cbInvoice:!!(r&&r.message&&r.message.invoice)}),
$.is_banned){r&&await A(p);return}if($.rate_limited){r&&await A(p,p.L.rate_limited);return}r?await Rt(p,r):a&&await In(p,a),await R(p)}catch($){g.error("update failed:",$&&$.message?$.message:$);try{r&&await A(p),await n.send(c,(p.L||B("ar")).error)}catch{}}finally{p.writes&&await p.writes.catch(()=>{}),
h&&await h,g.info&&g.info(`update ${r?"button":"message"} ${b()-t}ms`)}}return{handleUpdate:Ft,isPaymentUpdate:qt,_internals:{cleanTx:Y,egpRate:_e,appInfo:en}}}var Hn=n=>`${n}${ar}?forceFunctionRegion=${sr}`;async function Wn(n,o,l){let _=await n.call("setWebhook",{url:l,secret_token:await qn(o),allowed_updates:Un,
max_connections:20}),b=g=>(g==="en"?[["start","Main menu"],["buy","Buy a subscription"],["prices","Prices"],["status","My subscription"],["orders","My orders"],["faq","FAQ"],["support","Support"],["paysupport","Payment problem"],["terms","Purchase terms"],["lang","Language / اللغة"]]:[["start","القائمة الرئيسية"],
["buy","شراء اشتراك"],["prices","الأسعار"],["status","حالة اشتراكي"],["orders","طلباتي"],["faq","الأسئلة الشائعة"],["support","الدعم الفني"],["paysupport","مشكلة في الدفع"],["terms","شروط الشراء"],["lang","اللغة / Language"]]).map(([T,D])=>({command:T,description:D}));return await Promise.all([n.call("setMyCommands",
{commands:b("ar")}),n.call("setMyCommands",{commands:b("ar"),language_code:"ar"}),n.call("setMyCommands",{commands:b("en"),language_code:"en"}),n.call("setMyDescription",{description:`البوت الرسمي لتطبيق Pool Aim Easy: اشتراك فوري (نجوم تليجرام، Binance وغيرها)، الأسعار، تحميل التطبيق، حالة اشتراكك، والدعم.
Official Pool Aim Easy bot: instant subscriptions (Telegram Stars, Binance and more), prices, app download, subscription status and support.`}),n.call("setMyShortDescription",{short_description:"Pool Aim Easy — اشتراك فوري ودعم | Instant subscriptions & support"})]),_}var zn=n=>{let o=n&&n.result&&n.result.allowed_updates;
return Array.isArray(o)&&o.length>0&&Un.some(l=>!o.includes(l))},le=null;async function mr(n,o,l){let _=Hn(l),b=await n.call("getWebhookInfo",{});if(!b||!b.ok)return le=null,!1;if(b.result.url!==_||!zn(b))return!1;let g=await Wn(n,o,_);return!!(g&&g.ok)}async function Gn(n,{token:o,supabaseUrl:l,bot:_,
tg:b,db:g,binanceConfigured:S,waitUntil:v,region:T=""}){let D=new URL(n.url),k=(A,E=200)=>new Response(JSON.stringify(A),{status:E,headers:{"Content-Type":"application/json","Cache-Control":"no-store"}});if(n.method==="GET"&&D.searchParams.has("health")){let A=-1;try{A=(await g.rpc("bot_admin_ids",{})).length}catch{A=-1}return k({ok:!0,
token:!!o,binance:!!S,stars:!0,admins:A,region:T})}if(n.method==="GET"&&D.searchParams.has("setup")){if(!o)return k({ok:!1,error:"TELEGRAM_BOT_TOKEN is not set"},503);let A=Hn(l),E=await b.call("getMe",{});if(!E||!E.ok)return k({ok:!1,error:"Telegram rejected the token"},502);let R="@"+E.result.username,
N=await b.call("getWebhookInfo",{});if(N&&N.ok&&N.result&&N.result.url===A&&!zn(N)&&D.searchParams.get("setup")!=="force")return k({ok:!0,already:!0,bot:R});let q=await Wn(b,o,A);return k({ok:!!(q&&q.ok),already:!1,bot:R,webhook:q&&(q.ok?"set":q.description)})}if(n.method!=="POST")return k({ok:!1},404);
if(!o)return k({ok:!1},503);if(!pr(n.headers.get("x-telegram-bot-api-secret-token"),await qn(o)))return k({ok:!1},401);if(Number(n.headers.get("content-length")||0)>1e6)return k({ok:!1},413);let O;try{O=await n.json()}catch{return k({ok:!1},400)}if(le||(le=mr(b,o,l).catch(()=>(le=null,!1)),v&&v(le)),
_.isPaymentUpdate(O))try{return await _.handleUpdate(O),k({ok:!0})}catch(A){return console.error("payment update failed:",A&&A.message?A.message:A),k({ok:!1},500)}let L=_.handleUpdate(O);return v?v(L):await L,k({ok:!0})}var Q=n=>(Deno.env.get(n)??"").trim();function hr(){try{let n=JSON.parse(Q("SUPABASE_SECRET_KEYS")||"{}");
if(n&&typeof n.default=="string"&&n.default)return n.default}catch{}return Q("SUPABASE_SERVICE_ROLE_KEY")}var Yn=Q("TELEGRAM_BOT_TOKEN"),Kn=Q("SUPABASE_URL"),Zn=On({url:Kn,key:hr()}),Xn=Mn(Yn),Vn=Ln({apiKey:Q("BINANCE_API_KEY"),apiSecret:Q("BINANCE_API_SECRET")}),Jn=n=>{typeof EdgeRuntime<"u"&&EdgeRuntime&&EdgeRuntime.waitUntil(n)},
yr=Fn({tg:Xn,db:Zn,binance:Vn,background:typeof EdgeRuntime<"u"?Jn:null});Deno.serve(n=>Gn(n,{token:Yn,supabaseUrl:Kn,bot:yr,tg:Xn,db:Zn,binanceConfigured:Vn.configured,waitUntil:typeof EdgeRuntime<"u"?Jn:null,region:Q("SB_REGION")}).catch(o=>(console.error("request failed:",o&&o.message?o.message:o),
new Response(JSON.stringify({ok:!0}),{status:200,headers:{"Content-Type":"application/json"}}))));

var U={appName:"Pool Aim Easy",site:"https://poolaimeasy.pages.dev",download:"https://poolaimeasy.pages.dev/download",downloadInfo:"https://poolaimeasy.pages.dev/download/info",ratesSources:["https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.min.json","https://latest.currency-api.pages.dev/v1/currencies/usd.min.json",
"https://open.er-api.com/v6/latest/USD"],fallbackEgp:50.5,binance:{currencies:["USDT"],maxAttempts:6,earliestMinutes:30}},Q={binance:{cur:"USDT",auto:!0,ar:"Binance Pay",en:"Binance Pay",toAr:"Binance Pay ID",toEn:"Binance Pay ID"},paypal:{cur:"USD",auto:!1,ar:"PayPal",en:"PayPal",toAr:"حساب PayPal",
toEn:"PayPal account"},redotpay:{cur:"USDT",auto:!1,ar:"RedotPay",en:"RedotPay",toAr:"RedotPay ID",toEn:"RedotPay ID"},vodafone:{cur:"EGP",auto:!1,ar:"فودافون كاش (مصر)",en:"Vodafone Cash (Egypt)",toAr:"رقم محفظة فودافون كاش",toEn:"Vodafone Cash wallet"},stars:{cur:"XTR",auto:!0,stars:!0,ar:"نجوم تليجرام",
en:"Telegram Stars",toAr:"نجوم تليجرام",toEn:"Telegram Stars"}},fn=1e5,It=["day","week","month","m3","m6","year"],x=["welcome","announce","pay_note","faq_time","faq_keydev","faq_devid","faq_renew","faq_problem","faq_android"],pn={plans:[{id:"day",days:1,bonus:0,usd:0,hidden:!0},{id:"week",days:7,bonus:3,
usd:1,hidden:!1},{id:"month",days:30,bonus:3,usd:2,hidden:!1},{id:"m3",days:90,bonus:3,usd:6,hidden:!1},{id:"m6",days:180,bonus:7,usd:10,hidden:!1},{id:"year",days:365,bonus:10,usd:18,hidden:!1}],custom:{perMonthUsd:2,bonus:3,min:2,max:12,hidden:!1},discounts:{POOL20:{pct:20,site:!0}},methods:[{id:"binance",
enabled:!0,payTo:"478981555",payLink:"",payName:""},{id:"stars",enabled:!0,payTo:"",payLink:"",payName:"",rate:100},{id:"paypal",enabled:!0,payTo:"moahmedmahmoudah00@gmail.com",payLink:"https://paypal.me/MOHAMEDABDELGALIL00",payName:""},{id:"redotpay",enabled:!0,payTo:"1323102761",payLink:"",payName:""},
{id:"vodafone",enabled:!0,payTo:"01093532277",payLink:"",payName:""}],links:{telegramUser:"PoolAim_Easy",channel:"https://t.me/PoolAimEasy"},texts:{}},J=(n,i,l)=>Number.isInteger(n)&&n>=i&&n<=l,bn=(n,i)=>typeof n=="number"&&isFinite(n)&&n>=0&&n<=i&&Math.round(n*100)===Math.round(n*100*1e6)/1e6,fe=(n,
i,l=!1)=>typeof n=="string"&&n.trim().length<=i&&!/[<>]/.test(n)&&!(l?/[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]/:/[\x01-\x1f\x7f]/).test(n);function St(n){if(!Array.isArray(n)||n.length<1||n.length>10)return null;let i=new Set,l=[];for(let _ of n){if(!_||typeof _!="object"||!It.includes(_.id)||i.has(_.id))return null;
i.add(_.id);let f=_.hidden===!0;if(!J(_.days,1,3650)||!J(_.bonus??0,0,365)||!bn(_.usd,1e3)||!f&&!(_.usd>0))return null;l.push({id:_.id,days:_.days,bonus:_.bonus??0,usd:_.usd,hidden:f})}return l.some(_=>!_.hidden)?l:null}function At(n){if(!n||typeof n!="object")return null;let i=n.hidden===!0;return!bn(n.perMonthUsd,
1e3)||!i&&!(n.perMonthUsd>0)||!J(n.bonus??0,0,365)||!J(n.min,1,24)||!J(n.max,1,24)||n.max<n.min?null:{perMonthUsd:n.perMonthUsd,bonus:n.bonus??0,min:n.min,max:n.max,hidden:i}}function Pt(n){if(!n||typeof n!="object"||Array.isArray(n))return null;let i=Object.keys(n);if(i.length>50)return null;let l={};
for(let _ of i){let f=n[_];if(!/^[A-Z0-9]{3,20}$/.test(_)||!f||typeof f!="object"||!J(f.pct,1,90))return null;l[_]={pct:f.pct,site:f.site===!0}}return l}function Tt(n){if(!Array.isArray(n)||n.length<1||n.length>5)return null;let i=new Set,l=[];for(let _ of n){if(!_||typeof _!="object"||!Q[_.id]||i.has(_.id))return null;
if(i.add(_.id),_.id==="stars"){let v=_.rate===void 0||_.rate===null?100:_.rate;if(!J(v,10,1e3))return null;l.push({id:"stars",enabled:_.enabled!==!1,payTo:"",payLink:"",payName:"",rate:v});continue}let f=typeof _.payTo=="string"?_.payTo.trim():"",y=typeof _.payLink=="string"?_.payLink.trim():"",I=typeof _.payName=="string"?_.payName.trim():"";
if(!fe(f,120)||f.length<3||!fe(y,300)||!fe(I,60)||y&&!/^https:\/\/[^\s"'<>]{4,}$/.test(y))return null;l.push({id:_.id,enabled:_.enabled!==!1,payTo:f,payLink:y,payName:I})}return l.some(_=>_.enabled)?l:null}function Dt(n){return!n||typeof n!="object"||!/^[A-Za-z][A-Za-z0-9_]{4,31}$/.test(String(n.telegramUser||""))||!/^https:\/\/t\.me\/[A-Za-z0-9_+/]{3,64}$/.test(String(n.channel||""))?null:{telegramUser:n.telegramUser,
channel:n.channel}}function Nt(n){if(!n||typeof n!="object"||Array.isArray(n))return null;let i={};for(let l of Object.keys(n)){if(!x.includes(l))return null;let _=n[l];if(!_||typeof _!="object")return null;let f={};for(let y of["ar","en"])if(!(_[y]===void 0||_[y]===null||_[y]==="")){if(!fe(_[y],1500,
!0))return null;f[y]=_[y].trim()}Object.keys(f).length&&(i[l]=f)}return i}var Le={plans:St,custom:At,discounts:Pt,methods:Tt,links:Dt,texts:Nt},Oe=(n,i)=>Le[n]?Le[n](i):null;function je(n){let i=n&&typeof n=="object"?n:{},l={};for(let k of Object.keys(Le)){let b=i[k]===void 0?null:Oe(k,i[k]);l[k]=b||structuredClone(pn[k])}for(let k of pn.methods)l.methods.some(b=>b.id===k.id)||l.methods.push({...k,
enabled:!1});let _=l.plans.filter(k=>!k.hidden&&k.usd>0),f=l.custom.hidden||!(l.custom.perMonthUsd>0)?null:l.custom,y=l.methods.map(k=>({...Q[k.id],...k})),I={};for(let[k,b]of Object.entries(l.discounts))I[k]=b.pct;let v={supportUser:l.links.telegramUser,support:"https://t.me/"+l.links.telegramUser,
channel:l.links.channel},T=i.fx&&typeof i.fx=="object"?i.fx:null,D=T&&Number(T.egp)>10&&Number(T.egp)<1e3&&Number(T.at)>0?{egp:Number(T.egp),at:Number(T.at)}:null;return{version:Number(i.version)||0,fx:D,raw:l,plans:_,custom:f,discounts:I,methods:y,activeMethods:y.filter(k=>k.enabled),links:v,texts:l.texts,
planById:k=>_.find(b=>b.id===k)||null,methodById:k=>y.find(b=>b.id===k)||null,customPlan(k){if(!f)return null;let b=Number(k);return!Number.isInteger(b)||b<f.min||b>f.max?null:{id:"custom",months:b,days:30*b,bonus:f.bonus,usd:Math.round(f.perMonthUsd*b*100)/100}}}}function be(n,i){let l=Math.min(Math.max(Number(i)||0,
0),90);return Math.round(n.usd*(100-l))/100}function Ce(n,i,l){if(n.cur==="XTR"){let y=Number.isInteger(n.rate)&&n.rate>=10&&n.rate<=1e3?n.rate:100,I=Math.max(1,Math.ceil(i*y-1e-6));return{amount:I,cur:"XTR",text:`${I} ⭐`}}if(n.cur==="EGP"){let y=Math.max(1,Math.ceil(i*(Number(l)||U.fallbackEgp)-1e-6));
return{amount:y,cur:"EGP",text:`${y} EGP`}}let _=Math.round(i*100)/100,f=Number.isInteger(_)?String(_):_.toFixed(2);return{amount:_,cur:n.cur,text:n.cur==="USDT"?`${f} USDT`:`$${f}`}}function mn(n,i){return n.payLink?/^https:\/\/(www\.)?paypal\.me\/[A-Za-z0-9_.-]+\/?$/i.test(n.payLink)&&i.cur==="USD"?n.payLink.replace(/\/$/,
"")+"/"+i.amount+"USD":n.payLink:""}var p=n=>String(n??"").replace(/&/g,"&amp;").replace(/</g,"&lt;").replace(/>/g,"&gt;").replace(/"/g,"&quot;"),Be=n=>n.pay_currency==="XTR"?`${Number(n.pay_amount)} ⭐`:`${p(n.pay_amount)} ${p(n.pay_currency)}`,Et={choose_lang:"🌐 اختر اللغة / Choose your language",
welcome:n=>`👋 أهلاً <b>${p(n)}</b>!

مرحباً بك في البوت الرسمي لتطبيق <b>Pool Aim Easy</b> 🎱
خطوط تصويب دقيقة لـ 8 Ball Pool على أندرويد.

من هنا تشتري اشتراكك وتستلمه فوراً، وتتابع حالته، وتحمّل التطبيق، وتتواصل معنا.

اختر من القائمة:`,menu:"📋 القائمة الرئيسية — اختر ما تريد:",btn_buy:"🛒 شراء اشتراك",btn_prices:"💰 الأسعار",btn_faq:"❓ الأسئلة الشائعة",btn_status:"🔎 حالة اشتراكي",btn_orders:"🧾 طلباتي",btn_download:"📥 تحميل التطبيق",btn_guide:"📖 طريقة التفعيل",btn_support:"💬 الدعم الفني",btn_channel:"📢 القناة الرسمية",
btn_lang:"🌐 English",btn_admin:"👑 لوحة المدير",btn_back:"⬅️ رجوع",btn_home:"🏠 القائمة الرئيسية",btn_cancel:"❌ إلغاء",btn_methods:"💳 طرق الدفع",plans_title:n=>`🛒 <b>اختر الباقة</b>

كل باقة تأتي مع أيام هدية مجانية 🎁${n?`
✅ كود الخصم <b>${p(n.code)}</b> مُطبّق (خصم ${n.pct}%)`:""}`,plan_label:{day:"يوم",week:"أسبوع",month:"شهر",m3:"3 أشهر",m6:"6 أشهر",year:"سنة"},plan_btn:(n,i,l)=>`${n} • ${i}$${l?` (+${l} يوم هدية)`:""}`,btn_custom:"📅 مدة مخصصة (بالأشهر)",btn_discount:"🎟 لدي كود خصم",custom_title:(n,i)=>`📅 <b>اختر عدد الأشهر</b>

سعر الشهر ${n}$ + ${i} أيام هدية.`,months:n=>`${n} أشهر`,ask_discount:"🎟 أرسل كود الخصم:",discount_ok:(n,i)=>`✅ تم تطبيق الكود <b>${p(n)}</b> — خصم ${i}%`,discount_bad:"❌ هذا الكود غير صحيح.",methods_title:(n,i)=>`💳 <b>اختر وسيلة الدفع</b>

الباقة: ${n}
السعر: <b>${i}$</b>

⚡ = تفعيل فوري تلقائي`,method_btn:(n,i,l)=>`${l?"⚡ ":""}${n} • ${i}${l?" (تفعيل فوري)":""}`,delivery_title:`🎁 <b>كيف تريد استلام الاشتراك؟</b>

🔑 <b>مفتاح تفعيل:</b> تُدخله في التطبيق متى شئت (يصلح أيضاً كهدية لشخص آخر).
📱 <b>رقم الجهاز:</b> يُفعَّل الاشتراك على جهازك مباشرة بدون أي خطوة.`,btn_key:"🔑 مفتاح تفعيل",btn_device:"📱 تفعيل مباشر برقم جهازي (ID)",ask_device:`📱 أرسل <b>رقم جهازك (ID)</b> المكوّن من 6 أرقام.

تجده في التطبيق داخل «الملف الشخصي» بجانب كلمة ID.`,device_bad:"❌ الرقم يجب أن يكون 6 أرقام. أرسله مرة أخرى:",device_unknown:"❌ لم نجد جهازاً بهذا الرقم. افتح التطبيق مرة واحدة على الأقل ثم أرسل الرقم الظاهر فيه:",plan_text:(n,i,l)=>`${n} (${i} يوم${l?` + ${l} هدية`:""})`,sales_paused:"⏸ البيع متوقف مؤقتاً. تابع القناة الرسمية أو تواصل مع الدعم.",
order_box:(n,i,l,_,f,y)=>`🧾 <b>طلب رقم #${n.id}</b>

📦 الباقة: ${i}
💰 المبلغ المطلوب: <b>${p(_)}</b>
💳 وسيلة الدفع: ${p(l)}
📥 ${y}

حوّل المبلغ إلى:
<code>${p(f)}</code>
<i>(اضغط على الرقم لنسخه)</i>`,deliver_key:"الاستلام: مفتاح تفعيل",deliver_device:n=>`الاستلام: تفعيل مباشر للجهاز <b>${p(n)}</b>`,pay_steps_auto:`

⚡ <b>بعد التحويل:</b> افتح تفاصيل التحويل في Binance وانسخ <b>رقم الطلب (Order ID)</b> ثم أرسله هنا في رسالة.
سنتحقق منه تلقائياً ونسلّمك فوراً ✅

⚠️ حوّل المبلغ كاملاً بعملة USDT.`,pay_steps_manual:`

📸 <b>بعد التحويل:</b> أرسل هنا <b>صورة إيصال الدفع</b>، واكتب <b>رقم العملية</b> في تعليق الصورة (أو أرسله بعدها في رسالة).
ستتم المراجعة وتسليمك هنا في أقرب وقت ✅`,btn_paylink:"💳 ادفع الآن عبر PayPal",btn_pay_stars:n=>`ادفع ${n} ⭐`,btn_resend_invoice:"⭐ إرسال فاتورة النجوم مرة أخرى",inv_title:n=>`Pool Aim Easy • ${n}`,inv_label:"اشتراك Pool Aim Easy",inv_desc:(n,i,l)=>`طلب #${n}
${i}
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

المحاولات المتبقية: ${n}`:""}`,tx_low:(n,i)=>`⚠️ المبلغ الذي وصلنا (${p(n)}) أقل من المطلوب (${p(i)}). أرسل الإيصال للمراجعة اليدوية أو تواصل مع الدعم.`,tx_currency:n=>`⚠️ وصلنا التحويل بعملة ${p(n)} والمطلوب USDT. أرسل الإيصال للمراجعة اليدوية.`,tx_old:"⚠️ هذا التحويل أقدم من الطلب. أرسل الإيصال للمراجعة اليدوية.",
tx_used:"⛔ رقم العملية هذا استُخدم من قبل.",tx_unavailable:"⚠️ التحقق التلقائي غير متاح الآن. أرسل <b>صورة الإيصال</b> مع <b>رقم العملية</b> وسنراجعه يدوياً بسرعة.",too_many_attempts:"⚠️ تجاوزت عدد المحاولات. أرسل <b>صورة الإيصال</b> مع <b>رقم العملية</b> للمراجعة اليدوية.",ask_receipt:"📸 أرسل الآن <b>صورة إيصال الدفع</b> واكتب <b>رقم العملية</b> في تعليق الصورة:",
ask_txid_after_receipt:"✍️ تم استلام الصورة. أرسل الآن <b>رقم العملية</b> (Transaction ID) في رسالة (6 أحرف أو أرقام على الأقل):",review_sent:n=>`✅ تم إرسال طلبك <b>#${n}</b> للمراجعة.
سيصلك الاشتراك هنا فور تأكيد الدفع. يمكنك متابعة حالته من «طلباتي».`,need_receipt_photo:"📸 أرسل صورة الإيصال (صورة أو ملف صورة/PDF).",receipt_used:"⛔ صورة الإيصال هذه استُخدمت في طلب آخر. أرسل إيصال هذه الدفعة.",too_many_pending:"⏳ لديك 3 طلبات قيد المراجعة بالفعل. انتظر حتى تتم مراجعتها أو تواصل مع الدعم.",
delivered_key:n=>`🎉 <b>تم تأكيد الدفع! طلب #${n.id}</b>

🔑 مفتاح التفعيل (${n.total_days} يوم):
<code>${p(n.key)}</code>
<i>(اضغط على المفتاح لنسخه)</i>

<b>طريقة التفعيل:</b>
1. افتح تطبيق Pool Aim Easy.
2. اضغط زر «Entry Key» (من «الملف الشخصي» أو نافذة الاشتراك).
3. الصق المفتاح واضغط تفعيل ✅

⚠️ المفتاح يعمل مرة واحدة على جهاز واحد.`,delivered_device:(n,i)=>`🎉 <b>تم تأكيد الدفع! طلب #${n.id}</b>

✅ تم تفعيل اشتراك جهازك <b>${p(n.public_id)}</b>
صالح حتى: <b>${p(i)}</b>

أعد فتح التطبيق ليظهر الاشتراك.`,rejected:n=>`❌ تم رفض طلبك <b>#${n}</b> لعدم تأكيد الدفع.
إن كنت دفعت فعلاً تواصل مع الدعم وأرسل الإيصال.`,status_ask:"🔎 أرسل <b>رقم جهازك (ID)</b> المكوّن من 6 أرقام لمعرفة حالة اشتراكك:",status_pro:(n,i,l)=>`✅ الجهاز <b>${p(n)}</b>: <b>مشترك</b>
ينتهي في: <b>${p(i)}</b> (باقي ${l} يوم)`,status_lifetime:n=>`✅ الجهاز <b>${p(n)}</b>: <b>اشتراك دائم</b> ♾️`,status_free_all:n=>`🎁 الجهاز <b>${p(n)}</b>: كل الميزات مفتوحة مجاناً للجميع حالياً.`,status_free:n=>`❌ الجهاز <b>${p(n)}</b>: <b>غير مشترك</b>`,status_inactive:n=>`⛔ الجهاز <b>${p(n)}</b> موقوف. تواصل مع الدعم.`,
status_not_found:"❌ لم نجد جهازاً بهذا الرقم. تأكد من الرقم الظاهر في التطبيق.",status_limited:"⏳ حاولت كثيراً. انتظر ساعة ثم حاول مرة أخرى.",orders_title:"🧾 <b>آخر طلباتك</b>",orders_empty:"لا توجد طلبات بعد.",st:{awaiting_payment:"⏳ بانتظار الدفع",pending_review:"🕐 قيد المراجعة",delivered:"✅ تم التسليم",
rejected:"❌ مرفوض",cancelled:"🚫 ملغي",expired:"⌛ انتهت مهلته"},download_text:n=>`📥 <b>تحميل Pool Aim Easy</b>

${n?`الإصدار: <b>v${p(n.version)}</b>${n.sizeMB?` • ${p(n.sizeMB)} MB`:""}
`:""}يعمل على Android 8.0 فما فوق.

اضغط الزر لفتح صفحة التحميل، ثم زر Download.`,btn_dl:"📥 تحميل APK",btn_site:"🌐 الموقع الرسمي",guide_text:`📖 <b>طريقة التثبيت والتفعيل</b>

1️⃣ حمّل التطبيق من زر «تحميل التطبيق» وثبّته (اسمح بالتثبيت من هذا المصدر إن طُلب).
2️⃣ افتح التطبيق، وامنحه صلاحية الظهور فوق التطبيقات.
3️⃣ اشترِ اشتراكاً من هنا واختر:
   🔑 <b>مفتاح</b>: الصقه في التطبيق من زر «Entry Key».
   📱 <b>رقم الجهاز</b>: يُفعَّل اشتراكك تلقائياً دون أي خطوة.
4️⃣ افتح 8 Ball Pool واضغط «تشغيل» في التطبيق 🎱

رقم جهازك (ID) تجده في «الملف الشخصي» داخل التطبيق.`,prices_text:(n,i,l)=>`💰 <b>أسعار الاشتراك</b>

${n.join(`
`)}${i?`

📅 <b>مدة مخصصة:</b> ${i}`:""}
${l}

🎟 إن كان لديك كود خصم أدخله أثناء الشراء.
♻️ عند التجديد تُضاف الأيام فوق مدتك المتبقية.`,price_line:(n,i,l,_,f)=>`• <b>${n}</b>: ${i}$ — ${l} يوم${_?` + ${_} هدية 🎁`:""} (≈ ${f} جنيه)`,custom_line:(n,i,l,_)=>`${n}$ للشهر + ${i} أيام هدية (من ${l} إلى ${_} أشهر)`,egp_note:"💱 السعر بالجنيه تقريبي حسب سعر الصرف الحالي، ويظهر المبلغ الدقيق عند الدفع.",
methods_text:n=>`💳 <b>طرق الدفع المتاحة</b>

${n.join(`
`)}

<b>الخطوات:</b>
1. «شراء اشتراك» ← اختر الباقة ← وسيلة الدفع ← طريقة الاستلام.
2. تظهر لك بيانات التحويل والمبلغ الدقيق.
3. بعد التحويل: أرسل <b>رقم الطلب</b> (Binance)، أو <b>صورة الإيصال + رقم العملية</b> (باقي الوسائل).
4. يصلك الاشتراك هنا في نفس المحادثة ✅`,method_line:(n,i,l)=>`• <b>${p(n)}</b> (${i}) — ${l?"⚡ تفعيل فوري تلقائي":"📸 مراجعة الإيصال"}`,faq_title:`❓ <b>الأسئلة الشائعة</b>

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
Mt={choose_lang:"🌐 اختر اللغة / Choose your language",welcome:n=>`👋 Hi <b>${p(n)}</b>!

Welcome to the official <b>Pool Aim Easy</b> bot 🎱
Accurate aim lines for 8 Ball Pool on Android.

Buy your subscription and get it instantly, check its status, download the app and contact us — all here.

Pick an option:`,menu:"📋 Main menu — pick an option:",btn_buy:"🛒 Buy a subscription",btn_prices:"💰 Prices",btn_faq:"❓ FAQ",btn_status:"🔎 My subscription",btn_orders:"🧾 My orders",btn_download:"📥 Download the app",btn_guide:"📖 How to activate",btn_support:"💬 Support",btn_channel:"📢 Official channel",
btn_lang:"🌐 العربية",btn_admin:"👑 Admin panel",btn_back:"⬅️ Back",btn_home:"🏠 Main menu",btn_cancel:"❌ Cancel",btn_methods:"💳 Payment methods",plans_title:n=>`🛒 <b>Choose a plan</b>

Every plan comes with free bonus days 🎁${n?`
✅ Code <b>${p(n.code)}</b> applied (${n.pct}% off)`:""}`,plan_label:{day:"1 day",week:"1 week",month:"1 month",m3:"3 months",m6:"6 months",year:"1 year"},plan_btn:(n,i,l)=>`${n} • $${i}${l?` (+${l} free days)`:""}`,btn_custom:"📅 Custom length (months)",btn_discount:"🎟 I have a discount code",custom_title:(n,
i)=>`📅 <b>Choose the number of months</b>

$${n} per month + ${i} free days.`,months:n=>`${n} months`,ask_discount:"🎟 Send your discount code:",discount_ok:(n,i)=>`✅ Code <b>${p(n)}</b> applied — ${i}% off`,discount_bad:"❌ That code isn't valid.",methods_title:(n,i)=>`💳 <b>Choose a payment method</b>

Plan: ${n}
Price: <b>$${i}</b>

⚡ = instant automatic activation`,method_btn:(n,i,l)=>`${l?"⚡ ":""}${n} • ${i}${l?" (instant)":""}`,delivery_title:`🎁 <b>How would you like to receive it?</b>

🔑 <b>Activation key:</b> enter it in the app whenever you like (works as a gift too).
📱 <b>Device ID:</b> we activate your device directly, no steps needed.`,btn_key:"🔑 Activation key",btn_device:"📱 Activate my device ID directly",ask_device:`📱 Send your <b>6-digit device ID</b>.

You'll find it in the app under “Profile”, next to “ID”.`,device_bad:"❌ The ID must be 6 digits. Send it again:",device_unknown:"❌ No device has that ID. Open the app at least once, then send the ID it shows:",plan_text:(n,i,l)=>`${n} (${i} days${l?` + ${l} free`:""})`,sales_paused:"⏸ Sales are paused for now. Follow the official channel or contact support.",
order_box:(n,i,l,_,f,y)=>`🧾 <b>Order #${n.id}</b>

📦 Plan: ${i}
💰 Amount to pay: <b>${p(_)}</b>
💳 Method: ${p(l)}
📥 ${y}

Send the payment to:
<code>${p(f)}</code>
<i>(tap to copy)</i>`,deliver_key:"Delivery: activation key",deliver_device:n=>`Delivery: direct activation of device <b>${p(n)}</b>`,pay_steps_auto:`

⚡ <b>After paying:</b> open the transfer details in Binance, copy the <b>Order ID</b> and send it here as a message.
We'll verify it automatically and deliver instantly ✅

⚠️ Send the full amount in USDT.`,pay_steps_manual:`

📸 <b>After paying:</b> send a <b>screenshot of the receipt</b> here with the <b>transaction ID</b> in the photo caption (or send it right after).
We'll review it and deliver here as soon as possible ✅`,btn_paylink:"💳 Pay now with PayPal",btn_pay_stars:n=>`Pay ${n} ⭐`,btn_resend_invoice:"⭐ Send the Stars invoice again",inv_title:n=>`Pool Aim Easy • ${n}`,inv_label:"Pool Aim Easy subscription",inv_desc:(n,i,l)=>`Order #${n}
${i}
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

Attempts left: ${n}`:""}`,tx_low:(n,i)=>`⚠️ The amount we received (${p(n)}) is less than required (${p(i)}). Send the receipt for manual review or contact support.`,tx_currency:n=>`⚠️ The transfer arrived in ${p(n)} but USDT is required. Send the receipt for manual review.`,tx_old:"⚠️ This transfer is older than the order. Send the receipt for manual review.",
tx_used:"⛔ This transaction ID has already been used.",tx_unavailable:"⚠️ Automatic checking isn't available right now. Send a <b>receipt screenshot</b> with the <b>transaction ID</b> and we'll review it quickly.",too_many_attempts:"⚠️ Too many attempts. Send a <b>receipt screenshot</b> with the <b>transaction ID</b> for manual review.",
ask_receipt:"📸 Now send a <b>screenshot of the receipt</b> with the <b>transaction ID</b> in the caption:",ask_txid_after_receipt:"✍️ Screenshot received. Now send the <b>transaction ID</b> as a message (at least 6 letters/digits):",review_sent:n=>`✅ Order <b>#${n}</b> was sent for review.
Your subscription will arrive here once the payment is confirmed. Track it from “My orders”.`,need_receipt_photo:"📸 Please send the receipt (a photo, or an image/PDF file).",receipt_used:"⛔ This receipt image was already used for another order. Send the receipt of this payment.",too_many_pending:"⏳ You already have 3 orders under review. Please wait for them or contact support.",
delivered_key:n=>`🎉 <b>Payment confirmed! Order #${n.id}</b>

🔑 Your activation key (${n.total_days} days):
<code>${p(n.key)}</code>
<i>(tap to copy)</i>

<b>How to activate:</b>
1. Open Pool Aim Easy.
2. Tap the “Entry Key” button (in “Profile” or the subscription window).
3. Paste the key and confirm ✅

⚠️ The key works once, on one device.`,delivered_device:(n,i)=>`🎉 <b>Payment confirmed! Order #${n.id}</b>

✅ Device <b>${p(n.public_id)}</b> is now subscribed
Valid until: <b>${p(i)}</b>

Reopen the app to see it.`,rejected:n=>`❌ Order <b>#${n}</b> was rejected because the payment couldn't be confirmed.
If you did pay, contact support with your receipt.`,status_ask:"🔎 Send your <b>6-digit device ID</b> to check your subscription:",status_pro:(n,i,l)=>`✅ Device <b>${p(n)}</b>: <b>subscribed</b>
Expires: <b>${p(i)}</b> (${l} days left)`,status_lifetime:n=>`✅ Device <b>${p(n)}</b>: <b>lifetime subscription</b> ♾️`,status_free_all:n=>`🎁 Device <b>${p(n)}</b>: all features are currently free for everyone.`,status_free:n=>`❌ Device <b>${p(n)}</b>: <b>not subscribed</b>`,status_inactive:n=>`⛔ Device <b>${p(n)}</b> is disabled. Contact support.`,
status_not_found:"❌ No device has that ID. Check the ID shown in the app.",status_limited:"⏳ Too many lookups. Please wait an hour.",orders_title:"🧾 <b>Your recent orders</b>",orders_empty:"No orders yet.",st:{awaiting_payment:"⏳ Awaiting payment",pending_review:"🕐 Under review",delivered:"✅ Delivered",
rejected:"❌ Rejected",cancelled:"🚫 Cancelled",expired:"⌛ Expired"},download_text:n=>`📥 <b>Download Pool Aim Easy</b>

${n?`Version: <b>v${p(n.version)}</b>${n.sizeMB?` • ${p(n.sizeMB)} MB`:""}
`:""}Works on Android 8.0 and newer.

Tap the button to open the download page, then tap Download.`,btn_dl:"📥 Download APK",btn_site:"🌐 Official website",guide_text:`📖 <b>Install and activate</b>

1️⃣ Download the app with “Download the app” and install it (allow installs from this source if asked).
2️⃣ Open the app and allow it to display over other apps.
3️⃣ Buy a subscription here and choose:
   🔑 <b>Key</b>: paste it in the app with the “Entry Key” button.
   📱 <b>Device ID</b>: your subscription turns on by itself.
4️⃣ Open 8 Ball Pool and tap “Start” in the app 🎱

Your device ID is in “Profile” inside the app.`,prices_text:(n,i,l)=>`💰 <b>Subscription prices</b>

${n.join(`
`)}${i?`

📅 <b>Custom length:</b> ${i}`:""}
${l}

🎟 Have a discount code? Enter it while buying.
♻️ When you renew, the new days are added on top of your remaining time.`,price_line:(n,i,l,_,f)=>`• <b>${n}</b>: $${i} — ${l} days${_?` + ${_} free 🎁`:""} (≈ ${f} EGP)`,custom_line:(n,i,l,_)=>`$${n} per month + ${i} free days (${l} to ${_} months)`,egp_note:"💱 EGP prices are approximate (live exchange rate); the exact amount is shown at checkout.",
methods_text:n=>`💳 <b>Payment methods</b>

${n.join(`
`)}

<b>Steps:</b>
1. “Buy a subscription” → plan → payment method → delivery.
2. You'll see the payment details and the exact amount.
3. After paying: send the <b>Order ID</b> (Binance), or the <b>receipt screenshot + transaction ID</b> (other methods).
4. Your subscription arrives right here ✅`,method_line:(n,i,l)=>`• <b>${p(n)}</b> (${i}) — ${l?"⚡ instant automatic activation":"📸 receipt review"}`,faq_title:`❓ <b>Frequently asked questions</b>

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
expired_order:"⏳ This order is no longer open. Start a new one from “Buy a subscription”."},Lt={title:n=>`👑 <b>لوحة المدير</b>${n?`

⏸ <b>البيع متوقف حالياً</b> (العملاء لا يستطيعون إنشاء طلبات جديدة)`:""}`,stats:"📊 الإحصائيات",pending:"🧾 الطلبات المعلقة",recent:"💰 آخر المبيعات",find:"🔎 بحث عن عميل أو طلب",key:"🔑 توليد مفتاح",device:"📱 جهاز: بحث وتمديد",message:"✉️ مراسلة عميل",broadcast:"📣 رسالة جماعية",pause:"⏸ إيقاف البيع مؤقتاً",
resume:"▶️ تشغيل البيع",paused_now:"⏸ تم إيقاف البيع. الطلبات المفتوحة الحالية يمكن دفعها، لكن لا طلبات جديدة.",resumed_now:"▶️ تم تشغيل البيع.",back:"⬅️ لوحة المدير",cancel:"❌ إلغاء",stats_text:n=>`📊 <b>الإحصائيات</b>

👥 مستخدمو البوت: <b>${n.users}</b> (جدد آخر 24 ساعة: ${n.users_today})
🚫 محظورون: ${n.banned} • أوقفوا البوت: ${n.blocked}
🧾 بانتظار مراجعتك: <b>${n.pending}</b> • بانتظار الدفع: ${n.awaiting}

💰 آخر 24 ساعة: <b>${n.sold_today}</b> طلب • <b>${n.usd_today}$</b>
💰 7 أيام: <b>${n.sold_7d}</b> طلب • <b>${n.usd_7d}$</b>
💰 30 يوماً: <b>${n.sold_30d}</b> طلب • <b>${n.usd_30d}$</b> (تلقائي: ${n.auto_30d})
⭐ نجوم آخر 30 يوماً: <b>${n.stars_30d||0}</b>${n.stars_refund?`
⚠️ دفعات نجوم تنتظر الإعادة: <b>${n.stars_refund}</b>`:""}

📱 الأجهزة: <b>${n.devices}</b> • مشتركون الآن: <b>${n.devices_pro}</b> • متصلون: ${n.online}${n.sales_paused?`

⏸ البيع متوقف حالياً`:""}`,no_pending:"✅ لا توجد طلبات معلقة.",no_recent:"لا توجد مبيعات بعد.",recent_title:"💰 <b>آخر المبيعات</b>",recent_line:(n,i,l,_)=>`#${n.id} • ${i}
   ${Be(n)} عبر ${p(l)} • ${n.decided_by==="auto"?"⚡ تلقائي":"👤 يدوي"} • ${p(_)}
   👤 ${p(n.first_name||"?")}${n.username?` @${p(n.username)}`:""} (<code>${n.tg_id}</code>)`,order_card:(n,i,l,_)=>`🧾 <b>طلب #${n.id}</b> — ${{pending_review:"قيد المراجعة",awaiting_payment:"بانتظار الدفع",delivered:"تم التسليم",rejected:"مرفوض",cancelled:"ملغي",expired:"منتهي"}[n.status]||p(n.status)}

👤 ${i}
📦 ${l}
💰 <b>${Be(n)}</b> (${p(n.price_usd)}$) عبر ${p(_)}
${n.method==="stars"?"⭐ دفع بنجوم تليجرام (مؤكَّد من تليجرام)":`🔢 رقم العملية: <code>${p(n.txid||"-")}</code>`}
📥 ${n.delivery==="device"?`تفعيل الجهاز <b>${p(n.public_id)}</b>`:"مفتاح تفعيل"}`,warnings:n=>{let i=[];return n.warn_tx_rejected&&n.warn_tx_rejected.length&&i.push(`⚠️ نفس رقم العملية رُفض سابقاً في: ${n.warn_tx_rejected.map(l=>"#"+l).join(" ")}`),n.warn_receipt_rejected&&n.warn_receipt_rejected.length&&i.push(`⚠️ نفس صورة الإيصال رُفضت سابقاً في: ${n.warn_receipt_rejected.map(l=>"#"+l).join(" ")}`),
n.user_rejected>0&&i.push(`⚠️ لهذا العميل ${n.user_rejected} طلب مرفوض سابقاً`),i.push(`🧾 سجل العميل: ${n.user_delivered||0} مقبول • ${n.user_rejected||0} مرفوض`),n.status==="pending_review"&&i.push("🔍 قبل القبول: تأكد من وصول المبلغ فعلاً إلى حسابك برقم العملية هذا."),`

`+i.join(`
`)},approve:"✅ قبول وتسليم",reject:"❌ رفض",ban:"🚫 حظر",unban:"✅ رفع الحظر",msg_user:"✉️ مراسلة",profile:"👤 ملف العميل",done_approved:(n,i)=>`✅ تم تسليم الطلب #${n.id}${i?` (${p(i)})`:""}${n.key?`
🔑 <code>${p(n.key)}</code>`:""}`,done_rejected:n=>`❌ تم رفض الطلب #${n}`,notify_failed:"⚠️ تعذّر إرسال الرسالة للعميل (ربما أوقف البوت). أرسل له المفتاح يدوياً إن لزم.",already:n=>`الطلب #${n.id} حالته الآن: ${n.status}`,auto_sale:(n,i,l)=>`💰 <b>بيع تلقائي #${n.id}</b>
👤 ${i}
📦 ${l}
💵 ${Be(n)}${n.delivery==="device"?`
📱 الجهاز ${p(n.public_id)}`:""}`,banned:n=>`🚫 تم حظر المستخدم <code>${n}</code>. لن يستطيع استخدام البوت.`,unbanned:n=>`✅ تم رفع الحظر عن المستخدم <code>${n}</code>.`,cannot_ban:"لا يمكن حظر مدير.",stars_refund_alert:(n,i,l,_,f)=>`${_?"↩️ <b>أُعيدت نجوم تلقائياً</b>":"⚠️ <b>دفعة نجوم تحتاج إعادة يدوية</b>"}
👤 ${n}
⭐ ${i} نجمة${f?` • طلب #${f}`:""}
السبب: ${p(Ot[l]||l)}`+(_?"":`

فشلت الإعادة التلقائية. اضغط الزر لإعادة المحاولة.`),rf_btn:"↩️ إعادة النجوم للعميل",rf_done:n=>`✅ أُعيدت ${n} ⭐ للعميل.`,rf_failed:n=>`⚠️ تعذّرت الإعادة: ${p(n||"خطأ غير معروف")}`,rf_already:"ℹ️ هذه الدفعة عولجت من قبل.",key_title:`🔑 <b>توليد مفتاح</b>
اختر عدد الأيام:`,key_custom:"✍️ أرسل عدد الأيام (1 إلى 3650):",key_made:(n,i)=>`🔑 مفتاح جديد (${i} يوم):
<code>${p(n)}</code>
<i>(اضغط لنسخه)</i>`,device_ask:"📱 أرسل رقم الجهاز (6 أرقام):",device_info:(n,i)=>`📱 <b>الجهاز ${p(n.public_id)}</b>
👤 الاسم: ${p(n.user_name||"-")}
⭐ ${n.lifetime?"اشتراك دائم":n.premium?`مشترك حتى ${i(n.premium_until)}`:"غير مشترك"}
${n.active?"🟢 مفعّل":"⛔ موقوف"} • آخر ظهور: ${i(n.last_seen)}
📦 إصدار: ${p(n.app_version||"-")}${n.note?`
📝 ${p(n.note)}`:""}`,device_not_found:"❌ لا يوجد جهاز بهذا الرقم.",extend:n=>`➕ ${n} يوم`,extended:(n,i)=>`✅ تم تمديد الجهاز ${p(n)} حتى ${p(i)}`,find_ask:`🔎 أرسل أحد التالي:
• رقم تليجرام للعميل
• اسم المستخدم مثل @name
• رقم الطلب مثل #25`,msg_ask_who:`✉️ لمن تريد إرسال الرسالة؟ أرسل:
• رقم تليجرام للعميل
• اسم المستخدم مثل @name
• رقم الطلب مثل #25`,find_none:"❌ لم أجد عميلاً أو طلباً بهذا. (العميل يجب أن يكون قد بدأ البوت)",user_card:(n,i)=>`👤 <b>${p(n.first_name||"?")}</b>${n.username?` @${p(n.username)}`:""}
🆔 <code>${n.tg_id}</code> • اللغة: ${n.lang||"-"}
📅 انضم: ${i(n.created_at)} • آخر نشاط: ${i(n.last_seen)}
${n.is_banned?"🚫 محظور":"🟢 غير محظور"}${n.blocked_bot?" • ⛔ أوقف البوت":""}${n.is_admin?" • 👑 مدير":""}

🧾 الطلبات: ${n.orders} • مقبول: ${n.delivered} • مرفوض: ${n.rejected} • قيد المراجعة: ${n.pending}
💵 إجمالي المدفوع: ${n.usd_total}$`,user_recent_line:(n,i)=>`#${n.id} • ${i} • ${p(n.status)}`,rp_ask:n=>`✍️ اكتب رسالتك إلى <b>${p(n.first_name||"?")}</b>${n.username?` @${p(n.username)}`:""} (<code>${n.tg_id}</code>)
نص أو صورة أو ملف أو رسالة صوتية.

⏱ ينتهي هذا الوضع بعد 15 دقيقة.`,rp_sent:n=>`✅ تم إرسال رسالتك إلى <code>${n}</code>.`,rp_failed:n=>`⚠️ تعذّر الإرسال إلى <code>${n}</code> (ربما أوقف البوت).`,rp_bad_type:"📝 أرسل نصاً أو صورة أو ملفاً أو رسالة صوتية أو فيديو.",sup_card:(n,i)=>`📩 <b>رسالة دعم</b>
👤 ${n}${i?`
🧾 آخر طلب: ${i}`:""}

⬆️ الرسالة أعلاه. اضغط «رد» للرد عليه داخل البوت.`,reply:"↩️ رد",bc_ask:"📣 أرسل نص الرسالة الجماعية (يصل لكل مستخدمي البوت غير المحظورين):",bc_preview:n=>`📣 <b>معاينة:</b>

${p(n)}

إرسال لكل المستخدمين؟`,bc_send:"✅ إرسال الآن",bc_done:(n,i,l)=>`📣 تم الإرسال: ${n} • تعذّر: ${i}${l?`
لم ينتهِ الإرسال لكل المستخدمين بعد، اضغط «متابعة الإرسال».`:""}`,bc_continue:"▶️ متابعة الإرسال",bad_number:"❌ رقم غير صحيح. أرسل عدداً من 1 إلى 3650.",expired:"⏱ انتهت مهلة هذا الإجراء. ابدأه من جديد من لوحة المدير.",settings:"⚙️ الإعدادات (الأسعار، الخصومات، الدفع، النصوص)",cfg_title:`⚙️ <b>الإعدادات</b>

أي تعديل هنا يظهر في <b>البوت خلال ثوانٍ، والموقع خلال دقيقة أو دقيقتين</b>.
الطلبات المفتوحة تحتفظ بسعرها، والتعديل يُطبَّق على الطلبات الجديدة.
كل تعديل يُسجَّل ويمكن التراجع عنه من «سجل التغييرات».`,cfg_plans:"💰 الباقات والأسعار",cfg_custom:"📅 المدة المخصصة",cfg_disc:"🎟 أكواد الخصم",cfg_methods:"💳 وسائل الدفع",cfg_links:"🔗 روابط التواصل",cfg_texts:"📝 نصوص البوت",cfg_history:"📜 سجل التغييرات والتراجع",cfg_back:"⬅️ رجوع",cfg_field:{usd:"السعر",
days:"المدة المدفوعة",bonus:"أيام الهدية",perMonthUsd:"سعر الشهر",min:"أقل عدد أشهر",max:"أكبر عدد أشهر",payTo:"حساب التحويل",payLink:"رابط الدفع",payName:"اسم صاحب الحساب",enabled:"الحالة",telegramUser:"معرّف الدعم في تليجرام",channel:"رابط القناة",rate:"عدد النجوم لكل 1$"},cfg_plans_title:`💰 <b>الباقات والأسعار</b>
اختر باقة لتعديلها:`,cfg_plan_line:(n,i)=>`• <b>${n}</b>: ${i.usd}$ — ${i.days} يوم${i.bonus?` + ${i.bonus} هدية`:""} — ${i.hidden?"🙈 مخفية":"👁 ظاهرة"}`,cfg_plan_detail:(n,i)=>`💰 <b>باقة ${n}</b>

السعر: <b>${i.usd}$</b>
المدة المدفوعة: <b>${i.days} يوم</b>
أيام الهدية: <b>${i.bonus}</b>
مدة المفتاح الكلية: ${i.days+i.bonus} يوم
الحالة: ${i.hidden?"🙈 مخفية":"👁 ظاهرة"}`,cfg_edit_price:"💵 تعديل السعر",cfg_edit_days:"📆 المدة المدفوعة",cfg_edit_bonus:"🎁 أيام الهدية",cfg_edit_min:"⬇️ أقل عدد أشهر",cfg_edit_max:"⬆️ أكبر عدد أشهر",cfg_show:"👁 إظهار",cfg_hide:"🙈 إخفاء",cfg_hidden:"🙈 مخفية",cfg_visible:"👁 ظاهرة",cfg_custom_detail:n=>`📅 <b>المدة المخصصة</b>

سعر الشهر: <b>${n.perMonthUsd}$</b>
أيام الهدية: <b>${n.bonus}</b>
عدد الأشهر: من <b>${n.min}</b> إلى <b>${n.max}</b>
الحالة: ${n.hidden?"🙈 مخفية":"👁 ظاهرة"}`,cfg_disc_title:`🎟 <b>أكواد الخصم</b>
🌐 = يعمل في البوت والموقع • 🤖 = في البوت فقط (لا يظهر في كود الموقع)`,cfg_disc_line:(n,i)=>`• <code>${n}</code> — ${i.pct}% ${i.site?"🌐":"🤖"}`,cfg_disc_none:"لا توجد أكواد.",cfg_disc_site_on:"🌐 تفعيل في الموقع",cfg_disc_site_off:"🤖 البوت فقط",cfg_disc_add:"➕ إضافة أو تعديل كود",cfg_disc_ask:`🎟 أرسل الكود ونسبة الخصم، مثل:
<code>SUMMER 15</code>

الكود: 3 إلى 20 حرفاً إنجليزياً كبيراً أو أرقاماً. النسبة: 1 إلى 90.
إن كان الكود موجوداً تتغير نسبته.`,cfg_disc_bad:"❌ الصيغة غير صحيحة. مثال: <code>SUMMER 15</code>",cfg_disc_full:"❌ وصلت للحد الأقصى (50 كوداً). احذف كوداً أولاً.",cfg_disc_where_ask:(n,i)=>`🎟 الكود <code>${n}</code> بخصم ${i}%
أين يعمل؟`,cfg_disc_pick:"اختر أين يعمل الكود من الأزرار:",cfg_disc_both:"🌐 في البوت والموقع",cfg_disc_bot:"🤖 في البوت فقط",cfg_disc_where:n=>n?"🌐 البوت والموقع":"🤖 البوت فقط",cfg_deleted:"🗑 محذوف",cfg_new:"(كود جديد)",cfg_methods_title:`💳 <b>وسائل الدفع</b>
اختر وسيلة لتعديلها:`,cfg_method_line:(n,i)=>i.id==="stars"?`• <b>${n}</b> ${i.enabled?"🟢 مفعّلة":"⛔ متوقفة"}
   السعر: 1$ = ${i.rate} ⭐ • تسليم تلقائي`:`• <b>${n}</b> ${i.enabled?"🟢 مفعّلة":"⛔ متوقفة"}
   الحساب: <code>${p(i.payTo)}</code>${i.payLink?`
   الرابط: ${p(i.payLink)}`:""}`,cfg_method_detail:(n,i,l)=>`💳 <b>${n}</b>

الحالة: ${i.enabled?"🟢 مفعّلة":"⛔ متوقفة"}
العملة: ${l.cur} (ثابتة)
التحقق: ${l.auto?"⚡ تلقائي":"📸 مراجعة الإيصال"}
حساب التحويل: <code>${p(i.payTo)}</code>
رابط الدفع: ${i.payLink?p(i.payLink):"—"}
اسم صاحب الحساب: ${i.payName?p(i.payName):"—"}`,cfg_stars_detail:(n,i)=>`⭐ <b>${n}</b>

الحالة: ${i.enabled?"🟢 مفعّلة":"⛔ متوقفة"}
السعر: <b>1$ = ${i.rate} ⭐</b>
التحقق والتسليم: ⚡ تلقائي من تليجرام

مثال: باقة 2$ = ${Math.ceil(2*i.rate)} ⭐

ℹ️ تُجمَع النجوم في رصيد البوت، ويمكن سحبها عبر Fragment بعد 21 يوماً من وصولها (حد أدنى 1000 نجمة).`,cfg_edit_rate:"⭐ عدد النجوم لكل 1$",cfg_edit_account:"✏️ حساب التحويل",cfg_edit_link:"🔗 رابط الدفع",cfg_edit_name:"👤 اسم صاحب الحساب",cfg_enable:"🟢 تشغيل الوسيلة",cfg_disable:"⛔ إيقاف الوسيلة",cfg_enabled:"🟢 مفعّلة",
cfg_disabled:"⛔ متوقفة",cfg_links_detail:n=>`🔗 <b>روابط التواصل</b>

معرّف الدعم: @${p(n.telegramUser)}
القناة: ${p(n.channel)}

تُستخدم في البوت والموقع.`,cfg_edit_tguser:"✏️ معرّف الدعم",cfg_edit_channel:"✏️ رابط القناة",cfg_texts_title:`📝 <b>نصوص البوت</b>
اختر النص الذي تريد تعديله (✏️ = معدّل):`,cfg_text_names:{welcome:"رسالة الترحيب",announce:"إعلان أعلى القائمة",pay_note:"ملاحظة صفحة الدفع",faq_time:"سؤال: متى يصلني الاشتراك",faq_keydev:"سؤال: المفتاح أم رقم الجهاز",faq_devid:"سؤال: أين رقم جهازي",faq_renew:"سؤال: التجديد",faq_problem:"سؤال: دفعت ولم يصلني",
faq_android:"سؤال: المتطلبات"},cfg_text_help:{welcome:"يظهر عند /start. اكتب {name} ليظهر اسم العميل.",announce:"سطر يظهر أسفل الترحيب والقائمة (مثل عرض أو تنبيه). اتركه فارغاً لإخفائه.",pay_note:"ملاحظة تظهر أسفل تعليمات الدفع في كل طلب.",faq_time:"",faq_keydev:"",faq_devid:"",faq_renew:"",faq_problem:"",
faq_android:""},cfg_text_head:(n,i)=>`📝 <b>${n}</b>${i?`
<i>${i}</i>`:""}`,cfg_text_empty:"<i>(لا يوجد)</i>",cfg_edit_ar:"✏️ تعديل العربي",cfg_edit_en:"✏️ Edit English",cfg_text_reset:"↩️ استعادة النص الأصلي",cfg_text_custom:"نص معدّل",cfg_text_default:"النص الأصلي",cfg_hint:{money:"أرسل المبلغ بالدولار، مثل <code>2</code> أو <code>1.5</code>",days:"أرسل عدد الأيام (1 إلى 3650)",
bonus:"أرسل عدد أيام الهدية (0 إلى 365)",months:"أرسل عدد الأشهر (1 إلى 24)",account:"أرسل الحساب أو الرقم الجديد (3 إلى 120 حرفاً)",stars_rate:"أرسل عدد النجوم مقابل كل 1$ (من 10 إلى 1000)، مثل <code>100</code>",name:"أرسل الاسم، أو <code>-</code> لحذفه",link:"أرسل رابطاً يبدأ بـ https://، أو <code>-</code> لحذفه",
tguser:"أرسل المعرّف مثل <code>@PoolAim_Easy</code>",tgchannel:"أرسل رابط القناة مثل <code>https://t.me/PoolAimEasy</code>",text:"أرسل النص الجديد (حتى 1500 حرف). للخط العريض: <code>*كلمة*</code>. أرسل <code>-</code> للرجوع للنص الأصلي."},cfg_ask:(n,i,l)=>`✏️ <b>${n}</b>

القيمة الحالية: ${i}

${l}

⏱ ينتهي هذا الوضع بعد 15 دقيقة.`,cfg_bad:{money:"❌ مبلغ غير صحيح. أرسل رقماً أكبر من 0 وحتى 1000، بحد أقصى رقمين بعد الفاصلة (مثل 2 أو 1.5).",days:"❌ أرسل عدداً صحيحاً من 1 إلى 3650.",bonus:"❌ أرسل عدداً صحيحاً من 0 إلى 365.",months:"❌ أرسل عدداً صحيحاً من 1 إلى 24.",account:"❌ الحساب يجب أن يكون من 3 إلى 120 حرفاً، بدون الرموز < >.",
stars_rate:"❌ أرسل رقماً صحيحاً من 10 إلى 1000.",name:"❌ الاسم حتى 60 حرفاً، بدون الرموز < >.",link:"❌ الرابط يجب أن يبدأ بـ https://",tguser:"❌ معرّف تليجرام غير صحيح (5 إلى 32 حرفاً إنجليزياً أو أرقاماً أو _ ويبدأ بحرف).",tgchannel:"❌ رابط القناة يجب أن يكون مثل https://t.me/PoolAimEasy",text_long:"❌ النص أطول من 1500 حرف.",
text_chars:"❌ النص يحتوي رموزاً غير مسموحة (< أو >).",rules:"❌ هذا التعديل يخالف القواعد (مثلاً: يجب أن تبقى باقة ظاهرة ووسيلة دفع مفعّلة، وأكبر عدد أشهر ≥ أقل عدد، والباقة الظاهرة سعرها أكبر من 0).",generic:"❌ أرسل القيمة المطلوبة كنص."},cfg_preview:"👁 <b>معاينة — هكذا سيراه العميل:</b>",cfg_confirm:(n,
i,l)=>`📝 <b>تأكيد التعديل</b>
${n}

قبل: ${i}
بعد: ${l}`,cfg_save:"✅ حفظ",cfg_save_sensitive:"⚠️ متابعة",cfg_sensitive_warn:"⚠️ <b>تعديل حساس:</b> هذا الحساب يحوّل إليه العملاء أموالهم في البوت والموقع. تأكد منه حرفاً حرفاً.",cfg_confirm2:`⚠️ <b>تأكيد نهائي</b>

هل راجعت القيمة الجديدة وتأكدت أنها صحيحة؟ ستظهر فوراً للعملاء في البوت والموقع.`,cfg_save_final:"✅ نعم، احفظ التعديل",cfg_saved:"✅ تم الحفظ. يظهر التعديل في البوت خلال ثوانٍ، وفي الموقع خلال دقيقة أو دقيقتين.",cfg_nochange:"ℹ️ لا يوجد تغيير، القيمة كما هي.",cfg_rejected:n=>`❌ رفضت قاعدة البيانات التعديل: ${p(jt[n]||n)}`,
cfg_alert:(n,i,l)=>`🔔 <b>تم تعديل ${n}</b>
بواسطة: ${i}${l?`
${l}`:""}

إن لم تكن أنت من قام بذلك، غيّر الحساب فوراً من الإعدادات وأمّن حساب تليجرام.`,cfg_history_title:"📜 <b>آخر التغييرات</b>",cfg_history_none:"لا توجد تغييرات بعد.",cfg_history_line:(n,i,l)=>`#${n.id} • ${i} • ${p(l)} • ${p(n.changed_by)}`,cfg_undo_btn:(n,i)=>`↩️ تراجع عن #${n} (${i})`,cfg_undo_now:"القيمة الحالية",
cfg_undo_before:n=>`القيمة التي كانت قبل التعديل #${n}`},Ot={"order not found":"الطلب غير موجود","not a stars order":"الطلب ليس بالنجوم","wrong currency":"عملة غير صحيحة","amount too low":"المبلغ أقل من المطلوب","order already paid":"دفع مكرر لطلب مدفوع","order rejected":"الطلب مرفوض","order pending_review":"الطلب قيد المراجعة"},
jt={"stars per dollar must be a whole number between 10 and 1000":"عدد النجوم لكل 1$ يجب أن يكون رقماً صحيحاً من 10 إلى 1000.","at least one plan must stay visible":"يجب أن تبقى باقة واحدة ظاهرة على الأقل.","a visible plan needs a price above 0":"الباقة الظاهرة يجب أن يكون سعرها أكبر من 0. عدّل السعر أولاً ثم أظهرها.",
"a visible custom plan needs a price above 0":"المدة المخصصة الظاهرة يجب أن يكون سعر شهرها أكبر من 0.","maximum months must be >= minimum months":"أكبر عدد أشهر يجب أن يكون أكبر من أو يساوي أقل عدد أشهر.","at least one payment method must stay enabled":"يجب أن تبقى وسيلة دفع واحدة مفعّلة على الأقل.",
"at most 50 discount codes":"الحد الأقصى 50 كود خصم.","nothing to undo":"لا يوجد ما يمكن التراجع عنه في هذا التعديل.","history not found":"هذا التعديل غير موجود في السجل."},Ct={ar:Et,en:Mt},o=Lt,C=n=>Ct[n==="en"?"en":"ar"];function gn(n,{fetchImpl:i=fetch}={}){let l=`https://api.telegram.org/bot${n}/`;
async function _(y,I,v=12e3){let T;try{T=await i(l+y,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(I||{}),signal:AbortSignal.timeout(v)})}catch(D){return{ok:!1,error_code:0,description:`network error (${D&&D.name})`}}try{return await T.json()}catch{return{ok:!1,error_code:T.status,
description:"invalid response"}}}let f={parse_mode:"HTML",link_preview_options:{is_disabled:!0}};return{call:_,send:(y,I,v={})=>_("sendMessage",{chat_id:y,text:I,...f,...v}),sendPlain:(y,I,v={})=>_("sendMessage",{chat_id:y,text:I,link_preview_options:{is_disabled:!0},...v}),edit:(y,I,v,T={})=>_("editMessageText",
{chat_id:y,message_id:I,text:v,...f,...T}),editCaption:(y,I,v,T={})=>_("editMessageCaption",{chat_id:y,message_id:I,caption:v,parse_mode:"HTML",...T}),answer:(y,I="",v=!1)=>_("answerCallbackQuery",{callback_query_id:y,text:String(I).slice(0,190),show_alert:v}),sendPhoto:(y,I,v,T={})=>_("sendPhoto",{chat_id:y,
photo:I,caption:v,parse_mode:"HTML",...T}),sendDocument:(y,I,v,T={})=>_("sendDocument",{chat_id:y,document:I,caption:v,parse_mode:"HTML",...T}),copy:(y,I,v,T={})=>_("copyMessage",{chat_id:y,from_chat_id:I,message_id:v,...T}),leave:y=>_("leaveChat",{chat_id:y})}}var Bt=n=>[...new Uint8Array(n)].map(i=>i.toString(16).padStart(2,
"0")).join("");async function qt(n,i){let l=await crypto.subtle.importKey("raw",new TextEncoder().encode(n),{name:"HMAC",hash:"SHA-256"},!1,["sign"]);return Bt(await crypto.subtle.sign("HMAC",l,new TextEncoder().encode(i)))}var hn=n=>String(n||"").toUpperCase().replace(/[^A-Z0-9]/g,""),yn=n=>String(n||"").replace(/[^0-9]/g,
"");function Rt(n,i){let l=hn(n),_=hn(i);if(l.length>=6&&l===_)return!0;let f=yn(n),y=yn(i);return f.length>=10&&f===y}function $n({apiKey:n,apiSecret:i,fetchImpl:l=fetch,now:_=()=>Date.now(),base:f="https://api.binance.com"}={}){let y=!!(n&&i),I={at:0,from:1/0,rows:[]};async function v(k,b){let O=new URLSearchParams({startTime:String(k),
endTime:String(b),limit:"100",recvWindow:"10000",timestamp:String(_())}).toString(),L=await qt(i,O),S;try{S=await l(`${f}/sapi/v1/pay/transactions?${O}&signature=${L}`,{headers:{"X-MBX-APIKEY":n},signal:AbortSignal.timeout(12e3)})}catch(B){throw new Error(`binance network error (${B&&B.name})`)}let N=null;
try{N=await S.json()}catch{N=null}if(!S.ok||!N||N.code&&String(N.code)!=="000000"||!Array.isArray(N.data)){let B=N&&(N.code??""),E=N&&(N.msg||N.message||"");throw new Error(`binance HTTP ${S.status} ${B} ${String(E).slice(0,80)}`.trim())}return N.data}async function T(k){let b=_();if(I.rows.length&&b-I.at<15e3&&I.from<=k)return I.rows;
let O=[],L=b;for(let S=0;S<3;S++){let N=await v(k,L);if(O.push(...N),N.length<100)break;let B=Math.min(...N.map(E=>Number(E.transactionTime)||L));if(!(B>k))break;L=B-1}return I={at:b,from:k,rows:O},O}async function D({txid:k,amount:b,currencies:O,orderCreatedMs:L,earliestMinutes:S}){if(!y)return{status:"unavailable",
error:"not configured"};let N=Math.max(L-S*6e4-24*36e5,_()-2136*36e5),B;try{B=await T(N)}catch(q){return{status:"unavailable",error:q.message}}let E=B.find(q=>q&&Rt(q.transactionId,k)&&["C2C","PAY"].includes(String(q.orderType)));return!E||!(Number(E.amount)>0)?{status:"not_found"}:O.includes(String(E.currency).toUpperCase())?Number(E.amount)+.005<Number(b)?{status:"low",
tx:E}:Number(E.transactionTime)<L-S*6e4?{status:"old",tx:E}:{status:"ok",tx:E}:{status:"currency",tx:E}}return{configured:y,verify:D,_resetCache:()=>I={at:0,from:1/0,rows:[]}}}var M=class extends Error{constructor(i,l){super(i),this.code=l||""}is(i){return this.message.toLowerCase().includes(i)}};function wn({url:n,
key:i,fetchImpl:l=fetch}){let _=String(i||"").startsWith("eyJ");async function f(y,I={}){let v;try{v=await l(`${n}/rest/v1/rpc/${y}`,{method:"POST",headers:{"Content-Type":"application/json",apikey:i,..._?{Authorization:`Bearer ${i}`}:{}},body:JSON.stringify(I),signal:AbortSignal.timeout(1e4)})}catch(k){throw new M(`database unreachable (${k&&k.name})`,
"net")}let T=await v.text(),D=null;try{D=T?JSON.parse(T):null}catch{D=null}if(!v.ok)throw new M(D&&(D.message||D.details)||`HTTP ${v.status}`,D&&D.code);return D}return{rpc:f}}var Ut="/functions/v1/telegram-bot",Ft="eu-central-1",Z=/^[A-Za-z0-9_-]{6,64}$/,Wt=15*6e4,Ht=new Set(["sup","a_rp","a_find",
"a_msg","a_dev","a_keyd","a_bc","a_bc_ok","s_val","s_confirm","s_dadd"]),kn=3e4,qe=new Set(["buy","prices","faq","support","status","download","guide","orders"]),Re=6*36e5,zt=72*36e5,Yt=/^a:(ok|no):\d{1,12}$/,vn=/^o:(\d{1,12})$/,Sn=["message","callback_query","pre_checkout_query"],ie=n=>new Promise(i=>setTimeout(i,
n));async function An(n){let i=await crypto.subtle.digest("SHA-256",new TextEncoder().encode("poolaim-webhook:"+n));return[...new Uint8Array(i)].map(l=>l.toString(16).padStart(2,"0")).join("").slice(0,48)}function Kt(n,i){let l=String(n||""),_=String(i||"");if(l.length!==_.length||!l.length)return!1;
let f=0;for(let y=0;y<l.length;y++)f|=l.charCodeAt(y)^_.charCodeAt(y);return f===0}var K=n=>String(n||"").split(/[\s:#,;|/\\()[\]{}"'«»“”.]+/).filter(l=>/^[A-Za-z0-9_-]{6,64}$/.test(l)&&/\d/.test(l)).sort((l,_)=>_.length-l.length)[0]||"",Gt=n=>String(n||"").toLowerCase().replace(/[\u064B-\u065F\u0640]/g,
"").replace(/[أإآ]/g,"ا").replace(/ة/g,"ه").replace(/ى/g,"ي"),Zt=[["paid",/(دفعت|حولت|ارسلت المبلغ|تم الدفع|تم التحويل|\bi paid\b|\bpaid\b|sent the money)/],["status",/(حاله اشتراك|اشتراكي|متي ينتهي|ينتهي|المتبقي|status|expir)/],["prices",/(سعر|اسعار|بكام|بكم|كم السعر|كم الاشتراك|تكلف|price|cost|how much)/],
["methods",/(دفع|ادفع|طرق|فودافون|كاش|باي ?بال|بينانس|باينانس|ريدوت|redot|binance|paypal|vodafone|payment|\bpay\b)/],["activate",/(تفعيل|افعل|فعل|كود|مفتاح|activat|\bkey\b|\bcode\b|entry)/],["download",/(تحميل|تنزيل|نزل|رابط|تثبيت|\bapk\b|download|install)/],["support",/(دعم|مساعد|مشكل|ساعد|help|support|problem|issue)/],
["buy",/(اشتر|شراء|اشتراك|\bbuy\b|subscri|purchase)/],["greet",/^(سلام|السلام|مرحب|اهلا|هاي|hi\b|hello|hey)/]];function Ue(n){let i=Gt(n);if(!i.trim())return null;for(let[l,_]of Zt)if(_.test(i))return l;return null}var Fe=n=>String(n||"").replace(/[٠-٩]/g,i=>String("٠١٢٣٤٥٦٧٨٩".indexOf(i))).replace(/[۰-۹]/g,
i=>String("۰۱۲۳۴۵۶۷۸۹".indexOf(i)));function ee(n,i={}){return p(String(n||"")).replace(/\*([^*\n]{1,300})\*/g,"<b>$1</b>").replace(/\{name\}/g,p(i.name||""))}function In(n){return typeof n.text=="string"?"text":Array.isArray(n.photo)?"photo":n.voice?"voice":n.document?"document":n.video?"video":n.audio?"audio":"other"}function Pn({tg:n,
db:i,binance:l,fetchImpl:_=fetch,now:f=()=>Date.now(),log:y=console,background:I=null}){let v={at:0,egp:U.fallbackEgp},T=null,D={at:0,info:null},k=null,b=je(null),O=0,L=e=>{let t=Promise.resolve(e).catch(r=>y.error("background task failed:",r&&r.message?r.message:r));return I&&I(t),t};function S(e,t="",
r=!1){return!e||!e.cbId||e.acked?Promise.resolve(null):(e.acked=!0,n.answer(e.cbId,t,r))}function N(e,t){let r=e.writes,a=r?r.then(t,t):Promise.resolve().then(t);return a.catch(()=>{}),e.writes=a,a}let B=async e=>{e&&e.writes&&await e.writes};async function E(e=!1){if(!e&&f()-O<kn)return b;try{b=je(await i.rpc("bot_shop_config",
{})),O=f()}catch(t){y.error("shop config load failed:",t&&t.message?t.message:t),O=f()-kn+1e4}return b}function q(e=6e3){return T||(T=(async()=>{let t=f()+e;for(let r of U.ratesSources){let a=t-f();if(a<300)break;try{let s=await _(r,{signal:AbortSignal.timeout(Math.min(a,4e3))});if(!s.ok)continue;let u=await s.json(),
c=Number(u&&u.usd&&u.usd.egp||u&&u.rates&&u.rates.EGP);if(c>10&&c<1e3)return v={at:f(),egp:c},L(i.rpc("bot_fx_save",{p_egp:c})),c}catch{}}return f()-v.at>Re&&(v={at:f()-Re+36e5,egp:v.egp}),v.egp})().finally(()=>{T=null}),T)}async function de(){let e=b.fx;e&&e.at>v.at&&(v={at:e.at,egp:e.egp});let t=f()-v.at;
if(t<Re)return v.egp;if(t<zt)return L(q()),v.egp;let r=L(q());return Promise.race([r.then(()=>v.egp),ie(2500).then(()=>v.egp)])}function We(){return k||(k=(async()=>{try{let t=await(await _(U.downloadInfo,{signal:AbortSignal.timeout(4e3)})).json(),r=/^\d{1,3}\.\d{1,3}\.\d{1,7}$/.test(String(t&&t.version))?String(t.version):"";
D={at:f(),info:r?{version:r,sizeMB:/^\d{1,4}(\.\d)?$/.test(String(t.sizeMB||""))?String(t.sizeMB):""}:D.info}}catch{D={at:f()-8*6e4,info:D.info}}return D.info})().finally(()=>{k=null}),k)}async function He(){if(f()-D.at<10*6e4)return D.info;if(D.info)return L(We()),D.info;let e=L(We());return Promise.race([e.then(()=>D.info),
ie(2e3).then(()=>D.info)])}let d=(e,t)=>({text:e,callback_data:t}),F=(e,t)=>({text:e,url:t}),g=e=>({reply_markup:{inline_keyboard:e}}),me=()=>[[d("🇸🇦 العربية","lang:ar"),d("🇬🇧 English","lang:en")]],W=()=>g([[d(o.back,"admin")]]);function ce(e,t){let r=new Date(e);return!e||isNaN(r)?"-":new Intl.DateTimeFormat(t==="en"?"en-GB":"ar-EG-u-nu-latn",
{day:"numeric",month:"long",year:"numeric",timeZone:"Asia/Riyadh"}).format(r)}let ne=e=>ce(e,"ar");function te(e){return e?e.pl==="custom"?b.customPlan(e.mo):b.planById(e.pl):null}let ue=(e,t)=>{let r=b.texts[e];return r&&r[t==="en"?"en":"ar"]?r[t==="en"?"en":"ar"]:""},ze=e=>{let t=ue("announce",e);
return t?`

📢 ${ee(t)}`:""},Ye=e=>{let t=ue("welcome",e.lang);return(t?ee(t,{name:e.firstName}):e.L.welcome(e.firstName))+ze(e.lang)};function qn(e,t){let r=t.id==="custom"?e.months(t.months):e.plan_label[t.id]||t.id;return e.plan_text(r,t.days,t.bonus)}function X(e,t){let r=t.plan_id==="custom"?e.months(Math.round(t.paid_days/30)):e.plan_label[t.plan_id]||t.plan_id;
return e.plan_text(r,t.paid_days,t.bonus_days)}let H=(e,t="ar")=>{let r=b.methodById(e)||Q[e];return r?r[t]||r.en:String(e||"-")},he=e=>!!(e&&(e.stars||e.auto&&l.configured)),ye=e=>`${p(e.first_name||"?")}${e.username?` @${p(e.username)}`:""} (<code>${p(e.tg_id)}</code>)`,le=e=>Number(e&&e.at)>f()-Wt;
function _e(e,t){let r=[[d(e.btn_buy,"buy")],[d(e.btn_prices,"prices"),d(e.btn_faq,"faq")],[d(e.btn_status,"status"),d(e.btn_orders,"orders")],[d(e.btn_download,"download"),d(e.btn_guide,"guide")],[d(e.btn_support,"support"),F(e.btn_channel,b.links.channel)],[d(e.btn_lang,e===C("en")?"lang:ar":"lang:en")]];
return t&&r.push([d(e.btn_admin,"admin")]),r}async function A(e,t,r){let a=r?g(r):{};if(e.cbMsg&&!e.cbInvoice){let s=await n.edit(e.chatId,e.cbMsg,t,a);if(s&&(s.ok||/not modified/i.test(String(s.description))))return s}return n.send(e.chatId,t,a)}function w(e,t){return e.state=t,N(e,()=>i.rpc("bot_set_state",
{p_tg:e.userId,p_state:t})),null}async function R(e,t=!1){return e.state&&Object.keys(e.state).length&&await w(e,{}),A(e,t?Ye(e):e.L.menu+ze(e.lang),_e(e.L,e.isAdmin))}async function re(){try{let e=await i.rpc("bot_admin_ids",{});return Array.isArray(e)?e.map(Number).filter(t=>t>0):[]}catch{return[]}}async function Ke(e){let t=e.L,
r=await de(),a=b.custom,s=b.plans.map(h=>t.price_line(t.plan_label[h.id],h.usd,h.days,h.bonus,Math.ceil(h.usd*r))),u=b.activeMethods.find(h=>h.stars),c=t.egp_note+(u?`
`+t.stars_note(u.rate):""),m=t.prices_text(s,a?t.custom_line(a.perMonthUsd,a.bonus,a.min,a.max):"",c);return A(e,m,[[d(t.btn_buy,"buy")],[d(t.btn_methods,"methods"),d(t.btn_faq,"faq")],[d(t.btn_back,"home")]])}async function Ge(e){let t=e.L,r=b.activeMethods.map(a=>t.method_line(a[e.lang]||a.en,a.stars?"⭐":a.cur,
he(a)));return A(e,t.methods_text(r),[[d(t.btn_buy,"buy")],[d(t.btn_prices,"prices"),d(t.btn_faq,"faq")],[d(t.btn_back,"home")]])}async function Ze(e){let t=e.L,r=Object.entries(t.faq).map(([a,s])=>[d(s[0],`f:${a}`)]);return r.push([d(t.btn_support,"support")],[d(t.btn_back,"home")]),A(e,t.faq_title,
r)}async function Xe(e,t){let r=e.L;if(t==="prices")return Ke(e);if(t==="methods")return Ge(e);if(t==="activate")return Je(e);let a=Object.prototype.hasOwnProperty.call(r.faq,t)?r.faq[t]:null;if(!a||!a[1])return Ze(e);let s=ue("faq_"+t,e.lang);return A(e,s?ee(s):a[1],[[d(r.btn_faq,"faq"),d(r.btn_support,
"support")],[d(r.btn_home,"home")]])}async function Je(e){let t=e.L;return A(e,t.guide_text,[[d(t.btn_download,"download"),d(t.btn_buy,"buy")],[d(t.btn_faq,"faq"),d(t.btn_back,"home")]])}async function Rn(e){let t=e.L,r=await He();return A(e,t.download_text(r),[[F(t.btn_dl,U.download)],[F(t.btn_site,
U.site),F(t.btn_channel,b.links.channel)],[d(t.btn_guide,"guide"),d(t.btn_back,"home")]])}async function Un(e){let t=e.L;return e.state&&e.state.step&&await w(e,{}),A(e,t.support_title,[[d(t.btn_sup_write,"sup")],[F(t.btn_sup_direct,b.links.support)],[d(t.btn_faq,"faq"),d(t.btn_back,"home")]])}async function Fn(e){let t=e.L;
return A(e,t.terms_text,[[F(t.btn_site,U.site)],[d(t.btn_buy,"buy"),d(t.btn_back,"home")]])}async function Wn(e){let t=e.L;return e.state&&e.state.step&&w(e,{}),A(e,t.paysupport_text,[[d(t.btn_sup_write,"sup")],[F(t.btn_sup_direct,b.links.support)],[d(t.btn_orders,"orders"),d(t.btn_back,"home")]])}async function Hn(e){return await w(e,
{step:"status"}),n.send(e.chatId,e.L.status_ask,g([[d(e.L.btn_cancel,"home")]]))}async function ae(e){let t=e.L;return A(e,t.sales_paused,[[d(t.btn_support,"support"),F(t.btn_channel,b.links.channel)],[d(t.btn_back,"home")]])}async function z(e){let t=e.L;if(e.salesPaused&&!e.isAdmin)return ae(e);let r=e.state&&e.state.draft||{},
a={dc:r.dc,dp:r.dp||0};await w(e,{step:"buy",draft:a});let s=b.plans.map(u=>[d(t.plan_btn(t.plan_label[u.id],be(u,a.dp),u.bonus),`p:${u.id}`)]);return b.custom&&s.push([d(t.btn_custom,"custom")]),!a.dc&&Object.keys(b.discounts).length&&s.push([d(t.btn_discount,"disc")]),s.push([d(t.btn_prices,"prices"),
d(t.btn_back,"home")]),A(e,t.plans_title(a.dc?{code:a.dc,pct:a.dp}:null),s)}async function Ve(e){let t=e.L,r=b.custom,a=[];if(!r)return z(e);let s=[];for(let u=r.min;u<=r.max;u++)s.push(d(t.months(u),`c:${u}`)),s.length===3&&(a.push(s),s=[]);return s.length&&a.push(s),a.push([d(t.btn_back,"buy")]),A(e,
t.custom_title(r.perMonthUsd,r.bonus),a)}async function Qe(e,t){let r=e.L,a=te(t);if(!a)return z(e);let s=be(a,t.dp),u=await de();await w(e,{step:"buy",draft:t});let c=b.activeMethods.map(m=>({m,amt:Ce(m,s,u)})).filter(m=>!m.m.stars||m.amt.amount<=fn).map(({m,amt:h})=>[d(r.method_btn(m[e.lang]||m.en,
h.text,he(m)),`m:${m.id}`)]);return c.push([d(r.btn_back,"buy")]),A(e,r.methods_title(qn(r,a),s),c)}async function zn(e,t){let r=e.L;return await w(e,{step:"buy",draft:t}),A(e,r.delivery_title,[[d(r.btn_key,"d:key")],[d(r.btn_device,"d:dev")],[d(r.btn_back,t.pl==="custom"?`c:${t.mo}`:`p:${t.pl}`)]])}async function xe(e,
t,r){let a=e.L,s=te(t),u=b.methodById(t&&t.me);if(!s||!u||!u.enabled)return z(e);let c=be(s,t.dp),m=Ce(u,c,await de()),h;try{h=await i.rpc("bot_create_order",{p_tg:e.userId,p_plan_id:s.id,p_paid_days:s.days,p_bonus_days:s.bonus,p_price_usd:c,p_discount_code:t.dc||"",p_discount_pct:t.dp||0,p_method:u.id,
p_pay_amount:m.amount,p_pay_currency:m.cur,p_delivery:r?"device":"key",p_public_id:r||null})}catch($){if($ instanceof M&&$.is("sales paused"))return ae(e);if($ instanceof M&&$.is("too many orders"))return n.send(e.chatId,a.too_many_orders);if($ instanceof M&&$.is("device not found"))return n.send(e.chatId,
a.device_unknown);if($ instanceof M&&$.is("not allowed"))return null;throw $}return ge(e,h)}async function ge(e,t){let r=e.L,a=b.methodById(t.method)||{id:t.method,...Q[t.method],payTo:"-",payLink:""};if(t.method==="stars")return Yn(e,t);let s=he(a);await w(e,{step:"pay",order:t.id,me:a.id});let u=Number(t.pay_amount),
c=Number.isInteger(u)?String(u):u.toFixed(2),m={amount:u,cur:t.pay_currency,text:t.pay_currency==="USD"?`$${c}`:`${c} ${t.pay_currency}`},h=t.delivery==="device"?r.deliver_device(t.public_id):r.deliver_key,$=ue("pay_note",e.lang),P=r.order_box(t,X(r,t),a[e.lang]||a.en,m.text,a.payTo,h)+(s?r.pay_steps_auto:r.pay_steps_manual)+($?`

📌 ${ee($)}`:""),j=[],_n=mn(a,m);return _n&&j.push([F(r.btn_paylink,_n)]),s&&j.push([d(r.btn_manual,`manual:${t.id}`)]),j.push([d(r.btn_cancel_order,`cancel:${t.id}`)]),j.push([d(r.btn_support,"support")]),A(e,P,j)}async function Yn(e,t){let r=e.L;w(e,{step:"pay",order:t.id,me:"stars"});let a=Math.round(Number(t.pay_amount)),
s=t.plan_id==="custom"?r.months(Math.round(t.paid_days/30)):r.plan_label[t.plan_id]||t.plan_id,u=t.delivery==="device"?r.inv_device(t.public_id):r.inv_key,c=n.call("sendInvoice",{chat_id:e.chatId,title:r.inv_title(s).slice(0,32),description:r.inv_desc(t.id,X(r,t),u).slice(0,255),payload:`o:${t.id}`,
provider_token:"",currency:"XTR",prices:[{label:r.inv_label.slice(0,32),amount:a}],reply_markup:{inline_keyboard:[[{text:r.btn_pay_stars(a),pay:!0}],[d(r.btn_cancel_order,`cancel:${t.id}`)],[d(r.btn_terms,"terms"),d(r.btn_support,"support")]]}}),m=e.cbMsg?n.call("deleteMessage",{chat_id:e.chatId,message_id:e.cbMsg}):null,
[h]=await Promise.all([c,m]);return!h||!h.ok?(y.error("sendInvoice failed:",h&&h.description),w(e,{}),await i.rpc("bot_cancel_order",{p_tg:e.userId,p_order_id:t.id}).catch(()=>{}),n.send(e.chatId,r.stars_failed,g([[d(r.btn_buy,"buy")],[d(r.btn_support,"support")]]))):h}async function en(e){let t=await i.rpc("bot_user_orders",
{p_tg:e.userId,p_limit:5});return Array.isArray(t)&&t.find(r=>r.status==="awaiting_payment")||null}async function $e(e){let t=C(e.lang),r=e.delivery==="device"?t.delivered_device(e,ce(e.premium_until,e.lang)):t.delivered_key(e),a=[[d(t.btn_download,"download"),d(t.btn_guide,"guide")],[d(t.btn_home,"home")]],
[,s]=await Promise.all([i.rpc("bot_set_state",{p_tg:e.tg_id,p_state:{}}).catch(()=>{}),nn(e.tg_id,r,g(a))]);return s}async function nn(e,t,r){let a=null;for(let s=0;s<3;s++){if(a=await n.send(e,t,r),a&&a.ok||a&&a.error_code===403)return a;let u=a&&a.error_code===429?Math.min(Number(a.parameters&&a.parameters.retry_after)||1,
5)*1e3:600*(s+1);await ie(u)}return a}async function Kn(e){let t=e.from||{},r=vn.exec(String(e.invoice_payload||"")),a={ok:!1,reason:"order"};if(r&&Number(t.id)>0&&!t.is_bot)try{a=await i.rpc("bot_stars_precheck",{p_tg:Number(t.id),p_order_id:Number(r[1]),p_amount:Number(e.total_amount)||0,p_currency:String(e.currency||"")})}catch(c){y.error("precheck failed:",
c&&c.message?c.message:c),a={ok:!1,reason:"error"}}if(a&&a.ok)return n.call("answerPreCheckoutQuery",{pre_checkout_query_id:e.id,ok:!0});let s=a&&a.lang||(String(t.language_code||"").startsWith("ar")||!t.language_code?"ar":"en"),u=C(s);return n.call("answerPreCheckoutQuery",{pre_checkout_query_id:e.id,
ok:!1,error_message:u.pcq[a&&a.reason||"order"]||u.pcq.order})}async function Gn(e){let t=e.successful_payment||{},r=e.from||{},a=Number(r.id);if(!(a>0)||r.is_bot||!e.chat||e.chat.type!=="private")return null;let s=vn.exec(String(t.invoice_payload||"")),u=String(t.telegram_payment_charge_id||"");if(!u)return y.error("successful_payment without charge id"),
null;let c=await i.rpc("bot_stars_paid",{p_tg:a,p_order_id:s?Number(s[1]):0,p_charge_id:u,p_amount:Number(t.total_amount)||0,p_currency:String(t.currency||"")});return c.result==="delivered"?(await $e(c.order),L(tn(c.order)),c):c.result==="refund"?Zn(c,`${p(r.first_name||"?")}${r.username?` @${p(r.username)}`:""} (<code>${a}</code>)`):c}async function Zn(e,
t){let r=await n.call("refundStarPayment",{user_id:Number(e.tg_id),telegram_payment_charge_id:String(e.charge_id)}),a=!!(r&&(r.ok||/CHARGE_ALREADY_REFUNDED/i.test(String(r.description||""))));await i.rpc("bot_stars_refund_result",{p_payment_id:e.payment_id,p_ok:a,p_note:a?"":String(r&&r.description||"refund failed").slice(0,
200),p_by:"auto"}).catch(c=>y.error("refund result save failed:",c&&c.message?c.message:c));let s=C(e.lang);await nn(Number(e.tg_id),a?s.stars_refunded(e.amount):s.stars_refund_wait(e.amount),g([[d(s.btn_buy,"buy"),d(s.btn_support,"support")]]));let u=g(a?[[d(o.profile,`a:u:${e.tg_id}`)]]:[[d(o.rf_btn,
`a:rf:${e.payment_id}`)],[d(o.profile,`a:u:${e.tg_id}`)]]);for(let c of await re())await n.send(c,o.stars_refund_alert(t,e.amount,e.reason,a,null),u);return e}async function Xn(e,t){let r=await i.rpc("bot_admin_star_payment",{p_admin:e.userId,p_payment_id:t});if(!r||!r.found||r.status!=="refund_needed")return n.send(e.chatId,
o.rf_already,W());let a=await n.call("refundStarPayment",{user_id:Number(r.tg_id),telegram_payment_charge_id:String(r.charge_id)}),s=!!(a&&(a.ok||/CHARGE_ALREADY_REFUNDED/i.test(String(a.description||""))));if(await i.rpc("bot_stars_refund_result",{p_payment_id:r.id,p_ok:s,p_note:s?"":String(a&&a.description||"refund failed").slice(0,
200),p_by:`admin:${e.userId}`}),!s)return n.send(e.chatId,o.rf_failed(a&&a.description),g([[d(o.rf_btn,`a:rf:${r.id}`)],[d(o.back,"admin")]]));let u=C(r.lang);return await n.send(Number(r.tg_id),u.stars_refunded(r.amount),g([[d(u.btn_buy,"buy"),d(u.btn_support,"support")]])),n.send(e.chatId,o.rf_done(r.amount),
W())}async function tn(e){let t=C("ar");for(let r of await re())await n.send(r,o.auto_sale(e,ye(e),X(t,e)),g([[d(o.msg_user,`a:rp:${e.tg_id}`),d(o.profile,`a:u:${e.tg_id}`)]]))}function we(e){let t=[];return(e.status==="pending_review"||e.status==="awaiting_payment")&&t.push([d(o.approve,`a:ok:${e.id}`),
d(o.reject,`a:no:${e.id}`)]),t.push([d(o.msg_user,`a:rp:${e.tg_id}`),d(o.profile,`a:u:${e.tg_id}`)]),e.status==="pending_review"&&t.push([d(o.ban,`a:ban:${e.tg_id}`)]),g(t)}let ke=e=>o.order_card(e,ye(e),X(C("ar"),e),H(e.method))+o.warnings(e);async function ve(e,t){let r=ke(t),a=we(t),s=String(t.receipt_file_id||""),
u=s.slice(0,2),c=s.slice(2),m=null;return u==="p:"&&(m=await n.sendPhoto(e,c,r,a)),(u==="d:"||m&&!m.ok)&&(m=await n.sendDocument(e,c,r,a)),(!m||!m.ok)&&(m=await n.send(e,r,a)),m}async function rn(e,t,r){let a=await n.editCaption(e.chatId,e.cbMsg,t,r);return a&&a.ok?a:n.edit(e.chatId,e.cbMsg,t,r)}async function Ie(e,
t,r,a){let s=e.L,u;try{u=await i.rpc("bot_submit_review",{p_tg:e.userId,p_order_id:t,p_txid:r,p_file_id:a.id,p_file_uid:a.uid||null})}catch(c){if(c instanceof M&&(c.is("receipt used")||c.is("bot_orders_receipt_once")))return n.send(e.chatId,s.receipt_used);if(c instanceof M&&(c.is("txid used")||c.is("duplicate key")))return n.send(e.chatId,
s.tx_used);if(c instanceof M&&c.is("too many pending"))return await w(e,{}),n.send(e.chatId,s.too_many_pending,g([[d(s.btn_support,"support")]]));if(c instanceof M&&c.is("invalid txid"))return await w(e,{step:"rcpt_tx",order:t,rc:a.id,ru:a.uid}),n.send(e.chatId,s.ask_txid_after_receipt);if(c instanceof M&&c.is("order not open"))return await w(e,
{}),n.send(e.chatId,s.expired_order,g([[d(s.btn_buy,"buy"),d(s.btn_orders,"orders")]]));throw c}await w(e,{}),await n.send(e.chatId,s.review_sent(u.id),g([[d(s.btn_orders,"orders"),d(s.btn_home,"home")]]));for(let c of await re())await ve(c,u);return u}async function Jn(e,t,r){let a=e.L,s=K(r);if(!Z.test(s))return n.send(e.chatId,
a.tx_bad);let u=await i.rpc("bot_get_order",{p_tg:e.userId,p_order_id:t});if(!u||u.tg_id!==e.userId||u.status!=="awaiting_payment")return await w(e,{}),n.send(e.chatId,a.expired_order,g([[d(a.btn_buy,"buy"),d(a.btn_orders,"orders")]]));if(!l.configured)return await w(e,{step:"rcpt",order:t,tx:s}),n.send(e.chatId,
a.tx_unavailable);let c=await i.rpc("bot_note_attempt",{p_tg:e.userId,p_order_id:t,p_note:`check ${s}`});if(c<0)return n.send(e.chatId,a.expired_order);if(c>U.binance.maxAttempts)return await w(e,{step:"rcpt",order:t,tx:s}),n.send(e.chatId,a.too_many_attempts);await n.send(e.chatId,a.checking);let m=await l.verify({txid:s,
amount:Number(u.pay_amount),currencies:U.binance.currencies,orderCreatedMs:Date.parse(u.created_at),earliestMinutes:U.binance.earliestMinutes}),h=[[d(a.btn_manual,`manual:${t}`)],[d(a.btn_support,"support")]];if(m.status==="ok"){let $;try{$=await i.rpc("bot_fulfill",{p_order_id:t,p_actor:"auto",p_txid:String(m.tx.transactionId),
p_note:`binance ${m.tx.amount} ${m.tx.currency} @${m.tx.transactionTime}`})}catch(P){if(P instanceof M&&(P.is("txid used")||P.is("duplicate key")))return n.send(e.chatId,a.tx_used);if(P instanceof M&&(P.is("order closed")||P.is("not found")))return n.send(e.chatId,a.expired_order);throw P}return $.already?null:(await B(e),
await $e($),e.state={},await tn($),$)}return m.status==="unavailable"?(y.error("binance verify unavailable:",m.error),await w(e,{step:"rcpt",order:t,tx:s}),n.send(e.chatId,a.tx_unavailable)):m.status==="not_found"?n.send(e.chatId,a.tx_not_found(U.binance.maxAttempts-c),g(h)):m.status==="low"?n.send(e.chatId,
a.tx_low(`${m.tx.amount} ${m.tx.currency}`,`${u.pay_amount} ${u.pay_currency}`),g(h)):m.status==="currency"?n.send(e.chatId,a.tx_currency(m.tx.currency),g(h)):n.send(e.chatId,a.tx_old,g(h))}async function Vn(e,t){let r=e.L,a=String(t||"").replace(/\D/g,"");if(!/^\d{6}$/.test(a))return n.send(e.chatId,
r.device_bad,g([[d(r.btn_cancel,"home")]]));let s=await i.rpc("bot_device_status",{p_tg:e.userId,p_public_id:a});await w(e,{});let u=g([[d(r.btn_buy,"buy")],[d(r.btn_home,"home")]]);if(s.limited)return n.send(e.chatId,r.status_limited,u);if(!s.found)return n.send(e.chatId,r.status_not_found,u);if(!s.active)return n.send(e.chatId,
r.status_inactive(a),g([[d(r.btn_support,"support")],[d(r.btn_home,"home")]]));if(s.lifetime)return n.send(e.chatId,r.status_lifetime(a),u);if(s.premium_until&&Date.parse(s.premium_until)>f()){let c=Math.max(1,Math.ceil((Date.parse(s.premium_until)-f())/864e5));return n.send(e.chatId,r.status_pro(a,
ce(s.premium_until,e.lang),c),u)}return s.free_for_all?n.send(e.chatId,r.status_free_all(a),u):n.send(e.chatId,r.status_free(a),u)}async function Qn(e){let t=e.L,r=await i.rpc("bot_user_orders",{p_tg:e.userId,p_limit:5});if(!Array.isArray(r)||!r.length)return A(e,`${t.orders_title}

${t.orders_empty}`,[[d(t.btn_buy,"buy")],[d(t.btn_back,"home")]]);let a=r.map(c=>{let m=`#${c.id} • ${X(t,c)} • ${t.st[c.status]||p(c.status)}`;return c.status==="delivered"&&c.key&&(m+=`
🔑 <code>${p(c.key)}</code>`),c.status==="delivered"&&c.delivery==="device"&&(m+=`
📱 ${p(c.public_id)} → ${ce(c.premium_until,e.lang)}`),m}),s=r.find(c=>c.status==="awaiting_payment"),u=s?[[d(t.btn_resume(s.id),`resume:${s.id}`)]]:[];return u.push([d(t.btn_support,"support"),d(t.btn_back,"home")]),A(e,`${t.orders_title}

${a.join(`

`)}`,u)}async function xn(e){return await w(e,{step:"sup",at:f()}),n.send(e.chatId,e.L.sup_ask,g([[d(e.L.btn_cancel,"home")]]))}async function et(e,t){let r=e.L,a=In(t);if(!["text","photo","voice"].includes(a))return n.send(e.chatId,r.sup_bad_type);let s=await i.rpc("bot_support_note",{p_tg:e.userId});
if(await w(e,{}),!s||!s.ok)return n.send(e.chatId,r.sup_limited,g([[F(r.btn_sup_direct,b.links.support)],[d(r.btn_home,"home")]]));let u="";try{let h=await i.rpc("bot_user_orders",{p_tg:e.userId,p_limit:1});Array.isArray(h)&&h[0]&&(u=`#${h[0].id} (${h[0].status})`)}catch{u=""}let c={tg_id:e.userId,first_name:e.firstName,
username:e.username},m=0;for(let h of await re()){let $=await n.copy(h,e.chatId,t.message_id);!$||!$.ok||(m++,await n.send(h,o.sup_card(ye(c),u),{reply_parameters:{message_id:$.result.message_id,allow_sending_without_reply:!0},...g([[d(o.reply,`a:rp:${e.userId}`),d(o.profile,`a:u:${e.userId}`)],[d(o.ban,
`a:ban:${e.userId}`)]])}))}return m?n.send(e.chatId,r.sup_sent,g([[d(r.btn_sup_more,"sup"),d(r.btn_home,"home")]])):n.send(e.chatId,r.sup_failed,g([[F(r.btn_sup_direct,b.links.support)]]))}async function Se(e){return await w(e,{}),A(e,o.title(e.salesPaused),[[d(o.stats,"a:st"),d(o.pending,"a:pd")],[d(o.recent,
"a:rc"),d(o.find,"a:fd")],[d(o.key,"a:k"),d(o.device,"a:dv")],[d(o.message,"a:ms"),d(o.broadcast,"a:bc")],[d(o.settings,"s:m")],[e.salesPaused?d(o.resume,"a:rs"):d(o.pause,"a:ps")],[d(e.L.btn_home,"home")]])}async function an(e,t){let r=await i.rpc("bot_admin_user",{p_admin:e.userId,p_tg:Number(t)});
if(!r||!r.found)return n.send(e.chatId,o.find_none,W());let a=C("ar"),s=(r.recent||[]).map(m=>o.user_recent_line(m,X(a,m))),u=o.user_card(r,ne)+(s.length?`

${s.join(`
`)}`:""),c=[[d(o.msg_user,`a:rp:${r.tg_id}`)]];return r.is_admin||c.push([r.is_banned?d(o.unban,`a:ub:${r.tg_id}`):d(o.ban,`a:ban:${r.tg_id}`)]),c.push([d(o.back,"admin")]),n.send(e.chatId,u,g(c))}async function nt(e,t,r){let a=await i.rpc("bot_admin_find",{p_admin:e.userId,p_query:String(t||"").slice(0,
80)});return await w(e,{}),!a||!a.found?n.send(e.chatId,o.find_none,g([[d(o.find,r==="msg"?"a:ms":"a:fd")],[d(o.back,"admin")]])):a.kind==="order"?r==="msg"?Ae(e,a.order.tg_id):ve(e.chatId,a.order):r==="msg"?Ae(e,a.tg_id):an(e,a.tg_id)}async function Ae(e,t){let r=await i.rpc("bot_admin_user",{p_admin:e.userId,
p_tg:Number(t)});return!r||!r.found?n.send(e.chatId,o.find_none,W()):(await w(e,{step:"a_rp",to:r.tg_id,lang:r.lang||"ar",at:f()}),n.send(e.chatId,o.rp_ask(r),g([[d(o.cancel,"admin")]])))}async function tt(e,t,r){if(In(t)==="other")return n.send(e.chatId,o.rp_bad_type);await w(e,{});let s=C(r.lang),
u=await n.send(r.to,s.from_admin),c=u;return u&&u.ok&&(c=await n.copy(r.to,e.chatId,t.message_id,g([[d(s.btn_reply_admin,"sup")]]))),!c||!c.ok?(c&&c.error_code===403&&await i.rpc("bot_mark_blocked",{p_tg:r.to}).catch(()=>{}),n.send(e.chatId,o.rp_failed(r.to),g([[d(o.profile,`a:u:${r.to}`)],[d(o.back,
"admin")]]))):n.send(e.chatId,o.rp_sent(r.to),g([[d(o.msg_user,`a:rp:${r.to}`),d(o.profile,`a:u:${r.to}`)],[d(o.back,"admin")]]))}async function rt(e,t){let r=await i.rpc("bot_admin_device",{p_admin:e.userId,p_public_id:String(t||"").replace(/\D/g,"")});return await w(e,{}),!r||!r.found?n.send(e.chatId,
o.device_not_found,g([[d(o.device,"a:dv")],[d(o.back,"admin")]])):n.send(e.chatId,o.device_info(r,ne),g([[7,30,90].map(a=>d(o.extend(a),`a:x:${r.public_id}:${a}`)),[180,365].map(a=>d(o.extend(a),`a:x:${r.public_id}:${a}`)),[d(o.back,"admin")]]))}async function at(e){let t=await i.rpc("bot_admin_recent",
{p_admin:e.userId,p_limit:10});if(!Array.isArray(t)||!t.length)return A(e,o.no_recent,[[d(o.back,"admin")]]);let r=C("ar"),a=t.map(s=>o.recent_line(s,X(r,s),H(s.method),ne(s.decided_at)));return A(e,`${o.recent_title}

${a.join(`

`)}`,[[d(o.recent,"a:rc")],[d(o.back,"admin")]])}async function sn(e,t,r){let a=f(),s=0,u=0,c=Number(r)||0,m=!1;e:for(;;){let $=await i.rpc("bot_broadcast_batch",{p_admin:e.userId,p_after:c,p_limit:100});if(!Array.isArray($)||!$.length)break;for(let P of $){if(f()-a>45e3){m=!0;break e}let j=await n.sendPlain(P,
t);j&&j.ok?s++:(u++,j&&j.error_code===403&&await i.rpc("bot_mark_blocked",{p_tg:P}).catch(()=>{}),j&&j.error_code===429&&await ie(1e3*Math.min(Number(j.parameters&&j.parameters.retry_after)||1,5))),c=P,await ie(40)}if($.length<100)break}await w(e,m?{step:"bc_more",bc:t,after:c}:{});let h=m?[[d(o.bc_continue,
"a:bcc")],[d(o.back,"admin")]]:[[d(o.back,"admin")]];return n.send(e.chatId,o.bc_done(s,u,m),g(h))}async function st(e,t,r,a){if(r==="ok"){let c;try{c=await i.rpc("bot_fulfill",{p_order_id:a,p_actor:`admin:${e.userId}`})}catch($){if($ instanceof M&&($.is("order closed")||$.is("not found"))){let P=await i.rpc("bot_get_order",
{p_tg:e.userId,p_order_id:a});return S(e,P?o.already(P):"-",!0)}if($ instanceof M&&$.is("device not found"))return S(e,o.device_not_found,!0);throw $}if(c.already)return S(e,o.already(c),!0);let m=await $e(c);await S(e,"✅");let h=`${ke(c)}

${o.done_approved(c,e.firstName)}${m&&m.ok?"":`
${o.notify_failed}`}`;return rn(e,h,we(c))}let s=await i.rpc("bot_reject",{p_order_id:a,p_admin:e.userId});if(!s.changed)return S(e,o.already(s),!0);let u=C(s.lang);return await n.send(s.tg_id,u.rejected(s.id),g([[d(u.btn_support,"support")]])),await S(e,"❌"),rn(e,`${ke(s)}

${o.done_rejected(s.id)}`,we(s))}async function it(e,t,r){let a=e.state||{},s,u=r==="a:bcs"&&a.step==="a_bc_ok"||r==="s:ok"&&a.step==="s_confirm"||/^s:dv:[01]$/.test(r)&&a.step==="s_dadd";if(a.step&&/^(a|s)_/.test(a.step)&&!u&&(await w(e,{}),e.state={}),s=r.match(/^a:(ok|no):(\d{1,12})$/))return st(e,
t,s[1],Number(s[2]));if(await S(e),r.startsWith("s:"))return yt(e,r,u?a:{});if(r==="admin")return Se(e);if(r==="a:st"){let c=await i.rpc("bot_admin_stats",{p_admin:e.userId});return A(e,o.stats_text(c),[[d(o.stats,"a:st")],[d(o.back,"admin")]])}if(r==="a:pd"){let c=await i.rpc("bot_admin_pending",{p_admin:e.userId,
p_limit:5});if(!Array.isArray(c)||!c.length)return A(e,o.no_pending,[[d(o.back,"admin")]]);for(let m of c)await ve(e.chatId,m);return null}if(r==="a:rc")return at(e);if(r==="a:fd")return await w(e,{step:"a_find",at:f()}),n.send(e.chatId,o.find_ask,g([[d(o.cancel,"admin")]]));if(r==="a:ms")return await w(e,
{step:"a_msg",at:f()}),n.send(e.chatId,o.msg_ask_who,g([[d(o.cancel,"admin")]]));if(s=r.match(/^a:u:(\d{1,15})$/))return an(e,s[1]);if(s=r.match(/^a:rf:(\d{1,12})$/))return Xn(e,Number(s[1]));if(s=r.match(/^a:rp:(\d{1,15})$/))return Ae(e,s[1]);if(r==="a:k")return A(e,o.key_title,[[7,10,33].map(c=>d(String(c),
`a:k:${c}`)),[93,187,375].map(c=>d(String(c),`a:k:${c}`)),[d("✍️ عدد آخر","a:kc")],[d(o.back,"admin")]]);if(s=r.match(/^a:k:(\d{1,4})$/)){let c=Number(s[1]);if(c<1||c>3650)return null;let m=await i.rpc("bot_admin_generate_key",{p_admin:e.userId,p_days:c});return n.send(e.chatId,o.key_made(m,c),g([[d(o.key,
"a:k")],[d(o.back,"admin")]]))}if(r==="a:kc")return await w(e,{step:"a_keyd",at:f()}),n.send(e.chatId,o.key_custom,g([[d(o.cancel,"admin")]]));if(r==="a:dv")return await w(e,{step:"a_dev",at:f()}),n.send(e.chatId,o.device_ask,g([[d(o.cancel,"admin")]]));if(s=r.match(/^a:x:(\d{6}):(\d{1,4})$/))try{let c=await i.rpc("bot_admin_extend",
{p_admin:e.userId,p_public_id:s[1],p_days:Number(s[2])});return n.send(e.chatId,o.extended(s[1],ne(c.premium_until)),W())}catch(c){if(c instanceof M&&c.is("device not found"))return n.send(e.chatId,o.device_not_found,W());if(c instanceof M&&c.is("days must be"))return null;throw c}if(r==="a:bc")return await w(e,
{step:"a_bc",at:f()}),n.send(e.chatId,o.bc_ask,g([[d(o.cancel,"admin")]]));if(r==="a:bcs")return a.step==="a_bc_ok"&&a.bc&&le(a)?sn(e,a.bc,0):n.send(e.chatId,o.expired,W());if(r==="a:bcc"&&a.step==="bc_more"&&a.bc)return sn(e,a.bc,a.after);if(s=r.match(/^a:(ban|ub):(\d{1,15})$/)){try{await i.rpc("bot_admin_set_ban",
{p_admin:e.userId,p_tg:Number(s[2]),p_banned:s[1]==="ban"})}catch(c){if(c instanceof M&&c.is("cannot ban"))return n.send(e.chatId,o.cannot_ban);throw c}return n.send(e.chatId,s[1]==="ban"?o.banned(s[2]):o.unbanned(s[2]),g([[s[1]==="ban"?d(o.unban,`a:ub:${s[2]}`):d(o.ban,`a:ban:${s[2]}`),d(o.profile,
`a:u:${s[2]}`)]]))}if(r==="a:ps"||r==="a:rs"){let c=r==="a:ps";return await i.rpc("bot_admin_set_setting",{p_admin:e.userId,p_key:"sales_paused",p_value:c}),e.salesPaused=c,await n.send(e.chatId,c?o.paused_now:o.resumed_now),e.cbMsg=null,Se(e)}return null}let ot=()=>C("ar"),se=e=>ot().plan_label[e]||e,
Pe={plans:"الباقات",custom:"المدة المخصصة",discounts:"أكواد الخصم",methods:"وسائل الدفع",links:"روابط التواصل",texts:"النصوص"};function on(e){let t;if(t=e.match(/^p\.(day|week|month|m3|m6|year)\.(usd|days|bonus)$/)){let r=b.raw.plans.find(s=>s.id===t[1]);if(!r)return null;let a=t[2]==="usd"?"money":t[2]==="days"?"days":"bonus";
return{k:"plans",id:t[1],f:t[2],kind:a,cur:r[t[2]],label:`${se(t[1])} — ${o.cfg_field[t[2]]}`}}if(t=e.match(/^c\.(perMonthUsd|bonus|min|max)$/)){let r=t[1]==="perMonthUsd"?"money":t[1]==="bonus"?"bonus":"months";return{k:"custom",f:t[1],kind:r,cur:b.raw.custom[t[1]],label:`${o.cfg_custom} — ${o.cfg_field[t[1]]}`}}if(t=e.match(/^m\.(binance|paypal|redotpay|vodafone)\.(payTo|payLink|payName)$/)){let r=b.raw.methods.find(s=>s.id===t[1]);
if(!r)return null;let a=t[2]==="payTo"?"account":t[2]==="payLink"?"link":"name";return{k:"methods",id:t[1],f:t[2],kind:a,cur:r[t[2]],label:`${H(t[1])} — ${o.cfg_field[t[2]]}`,sensitive:t[2]!=="payName"}}if(e==="m.stars.rate"){let r=b.raw.methods.find(a=>a.id==="stars");return r?{k:"methods",id:"stars",
f:"rate",kind:"stars_rate",cur:r.rate,label:`${H("stars")} — ${o.cfg_field.rate}`}:null}if(t=e.match(/^l\.(telegramUser|channel)$/))return{k:"links",f:t[1],kind:t[1]==="telegramUser"?"tguser":"tgchannel",cur:b.raw.links[t[1]],label:o.cfg_field[t[1]],sensitive:!0};if((t=e.match(/^x\.([a-z_]{3,20})\.(ar|en)$/))&&x.includes(t[1])){let r=b.raw.texts[t[1]]||{};
return{k:"texts",key:t[1],lang:t[2],kind:"text",cur:r[t[2]]||"",label:`${o.cfg_text_names[t[1]]} — ${t[2]==="ar"?"العربية":"English"}`}}return null}function dt(e,t){let r=String(t||"").trim(),a=Fe(r).replace(/[$\s]/g,"").replace(/[٫,]/g,".");switch(e.kind){case"money":{let s=Number(a);return!/^\d{1,4}(\.\d{1,2})?$/.test(a)||!(s>0)||s>1e3?{err:o.cfg_bad.money}:{v:s}}case"days":{let s=Number(a);
return/^\d{1,4}$/.test(a)&&s>=1&&s<=3650?{v:s}:{err:o.cfg_bad.days}}case"bonus":{let s=Number(a);return/^\d{1,3}$/.test(a)&&s>=0&&s<=365?{v:s}:{err:o.cfg_bad.bonus}}case"months":{let s=Number(a);return/^\d{1,2}$/.test(a)&&s>=1&&s<=24?{v:s}:{err:o.cfg_bad.months}}case"stars_rate":{let s=Number(a.replace(/⭐/g,
""));return/^\d{2,4}$/.test(a.replace(/⭐/g,""))&&s>=10&&s<=1e3?{v:s}:{err:o.cfg_bad.stars_rate}}case"account":return r.length>=3&&r.length<=120&&!/[<>\x00-\x1f\x7f]/.test(r)?{v:r}:{err:o.cfg_bad.account};case"name":return r==="-"?{v:""}:r.length<=60&&!/[<>\x00-\x1f\x7f]/.test(r)?{v:r}:{err:o.cfg_bad.name};
case"link":return r==="-"?{v:""}:/^https:\/\/[^\s"'<>]{4,}$/.test(r)&&r.length<=300?{v:r}:{err:o.cfg_bad.link};case"tguser":{let s=r.replace(/^https?:\/\/t\.me\//i,"").replace(/^@/,"");return/^[A-Za-z][A-Za-z0-9_]{4,31}$/.test(s)?{v:s}:{err:o.cfg_bad.tguser}}case"tgchannel":{let s=/^@[A-Za-z0-9_]{3,64}$/.test(r)?"https://t.me/"+r.slice(1):r.replace(/^http:\/\//i,
"https://");return/^https:\/\/t\.me\/[A-Za-z0-9_+/]{3,64}$/.test(s)?{v:s}:{err:o.cfg_bad.tgchannel}}case"text":return r==="-"?{v:""}:r.length>1500?{err:o.cfg_bad.text_long}:/[<>]/.test(r)||/[\x01-\x08\x0b\x0c\x0e-\x1f\x7f]/.test(r)?{err:o.cfg_bad.text_chars}:{v:r}}return{err:o.cfg_bad.generic}}function dn(e,
t){let r=structuredClone(t);switch(e.t){case"plans":{let a=r.plans.find(s=>s.id===e.id);return a?(a[e.f]=e.v,["plans",r.plans]):null}case"custom":return r.custom[e.f]=e.v,["custom",r.custom];case"dadd":return r.discounts[e.code]={pct:e.v,site:e.site===!0},["discounts",r.discounts];case"ddel":return r.discounts[e.code]?(delete r.discounts[e.code],
["discounts",r.discounts]):null;case"dsite":return r.discounts[e.code]?(r.discounts[e.code].site=e.v,["discounts",r.discounts]):null;case"methods":{let a=r.methods.find(s=>s.id===e.id);return a?(a[e.f]=e.v,["methods",r.methods]):null}case"links":return r.links[e.f]=e.v,["links",r.links];case"texts":{let a={...r.texts[e.key]||{}};
return e.v?a[e.lang]=e.v:delete a[e.lang],Object.keys(a).length?r.texts[e.key]=a:delete r.texts[e.key],["texts",r.texts]}case"treset":return delete r.texts[e.key],["texts",r.texts]}return null}let Te=(e,t)=>e.kind==="money"?`${t}$`:e.kind==="days"||e.kind==="bonus"?`${t} يوم`:e.kind==="months"?`${t} شهر`:e.kind==="stars_rate"?`1$ = ${t} ⭐`:e.kind==="text"?t?p(t):"<i>(النص الافتراضي)</i>":t?`<code>${p(t)}</code>`:"<i>(فارغ)</i>";
async function pe(e){return await E(!0),await w(e,{}),A(e,o.cfg_title,[[d(o.cfg_plans,"s:pl"),d(o.cfg_custom,"s:cu")],[d(o.cfg_disc,"s:dc"),d(o.cfg_methods,"s:me")],[d(o.cfg_links,"s:ln"),d(o.cfg_texts,"s:tx")],[d(o.cfg_history,"s:hi")],[d(o.back,"admin")]])}async function De(e){let t=b.raw.plans.map(s=>o.cfg_plan_line(se(s.id),
s)),r=b.raw.plans.map(s=>d(se(s.id),`s:p:${s.id}`)),a=[];for(let s=0;s<r.length;s+=3)a.push(r.slice(s,s+3));return a.push([d(o.cfg_back,"s:m")]),A(e,`${o.cfg_plans_title}

${t.join(`
`)}`,a)}async function ct(e,t){let r=b.raw.plans.find(a=>a.id===t);return r?A(e,o.cfg_plan_detail(se(t),r),[[d(o.cfg_edit_price,`s:e:p.${t}.usd`)],[d(o.cfg_edit_days,`s:e:p.${t}.days`),d(o.cfg_edit_bonus,`s:e:p.${t}.bonus`)],[d(r.hidden?o.cfg_show:o.cfg_hide,`s:t:p.${t}`)],[d(o.cfg_back,"s:pl")]]):De(e)}async function ut(e){let t=b.raw.custom;
return A(e,o.cfg_custom_detail(t),[[d(o.cfg_edit_price,"s:e:c.perMonthUsd"),d(o.cfg_edit_bonus,"s:e:c.bonus")],[d(o.cfg_edit_min,"s:e:c.min"),d(o.cfg_edit_max,"s:e:c.max")],[d(t.hidden?o.cfg_show:o.cfg_hide,"s:t:c")],[d(o.cfg_back,"s:m")]])}async function Ne(e){let t=Object.entries(b.raw.discounts),
r=`${o.cfg_disc_title}

${t.length?t.map(([s,u])=>o.cfg_disc_line(s,u)).join(`
`):o.cfg_disc_none}`,a=t.slice(0,20).map(([s,u])=>[d(`🗑 ${s}`,`s:dd:${s}`),d(u.site?o.cfg_disc_site_off:o.cfg_disc_site_on,`s:ds:${s}`)]);return a.push([d(o.cfg_disc_add,"s:da")],[d(o.cfg_back,"s:m")]),A(e,r,a)}async function Ee(e){let t=b.raw.methods.map(r=>o.cfg_method_line(H(r.id),r));return A(e,
`${o.cfg_methods_title}

${t.join(`

`)}`,[...b.raw.methods.map(r=>[d(H(r.id),`s:mm:${r.id}`)]),[d(o.cfg_back,"s:m")]])}async function lt(e,t){let r=b.raw.methods.find(a=>a.id===t);return r?t==="stars"?A(e,o.cfg_stars_detail(H(t),r),[[d(o.cfg_edit_rate,"s:e:m.stars.rate")],[d(r.enabled?o.cfg_disable:o.cfg_enable,"s:t:m.stars")],[d(o.cfg_back,
"s:me")]]):A(e,o.cfg_method_detail(H(t),r,Q[t]),[[d(o.cfg_edit_account,`s:e:m.${t}.payTo`)],[d(o.cfg_edit_link,`s:e:m.${t}.payLink`),d(o.cfg_edit_name,`s:e:m.${t}.payName`)],[d(r.enabled?o.cfg_disable:o.cfg_enable,`s:t:m.${t}`)],[d(o.cfg_back,"s:me")]]):Ee(e)}async function _t(e){return A(e,o.cfg_links_detail(b.raw.links),
[[d(o.cfg_edit_tguser,"s:e:l.telegramUser")],[d(o.cfg_edit_channel,"s:e:l.channel")],[d(o.cfg_back,"s:m")]])}async function cn(e){let t=x.map(r=>[d(`${b.raw.texts[r]?"✏️ ":""}${o.cfg_text_names[r]}`,`s:x:${r}`)]);return t.push([d(o.cfg_back,"s:m")]),A(e,o.cfg_texts_title,t)}function pt(e,t){let r=C(t);
return e==="welcome"?r.welcome("{name}"):e.startsWith("faq_")&&(r.faq[e.slice(4)]||[])[1]||""}async function un(e,t){if(!x.includes(t))return cn(e);let r=b.raw.texts[t]||{},a=c=>r[c]?ee(r[c],{name:"{name}"}):pt(t,c)||o.cfg_text_empty,s=`${o.cfg_text_head(o.cfg_text_names[t],o.cfg_text_help[t])}

🇸🇦 <b>العربية${r.ar?" (معدّل)":""}:</b>
${a("ar")}

🇬🇧 <b>English${r.en?" (edited)":""}:</b>
${a("en")}`,u=[[d(o.cfg_edit_ar,`s:e:x.${t}.ar`),d(o.cfg_edit_en,`s:e:x.${t}.en`)]];return(r.ar||r.en)&&u.push([d(o.cfg_text_reset,`s:tr:${t}`)]),u.push([d(o.cfg_back,"s:tx")]),n.send(e.chatId,s.slice(0,4e3),g(u))}async function ft(e){let t=await i.rpc("bot_admin_config_history",{p_admin:e.userId,p_limit:10});
if(!Array.isArray(t)||!t.length)return A(e,o.cfg_history_none,[[d(o.cfg_back,"s:m")]]);let r=t.map(s=>o.cfg_history_line(s,Pe[s.key]||s.key,ne(s.changed_at))),a=t.filter(s=>s.can_undo).slice(0,5).map(s=>[d(o.cfg_undo_btn(s.id,Pe[s.key]||s.key),`s:u:${s.id}`)]);return a.push([d(o.cfg_back,"s:m")]),A(e,
`${o.cfg_history_title}

${r.join(`
`)}`,a)}async function Y(e,t,r,a,s,u){await w(e,{step:"s_confirm",op:t,back:u,at:f()});let c=t.sensitive?`

${o.cfg_sensitive_warn}`:"";return n.send(e.chatId,o.cfg_confirm(s,r,a)+c,g([[d(t.sensitive?o.cfg_save_sensitive:o.cfg_save,"s:ok")],[d(o.cancel,u||"s:m")]]))}let Me=e=>e.t==="plans"?`s:p:${e.id}`:e.t==="custom"?"s:cu":["dadd","ddel","dsite"].includes(e.t)?"s:dc":e.t==="methods"?`s:mm:${e.id}`:e.t==="links"?"s:ln":["texts",
"treset"].includes(e.t)?`s:x:${e.key}`:"s:m";async function bt(e,t){await E(!0);let r=on(t);if(!r)return pe(e);await w(e,{step:"s_val",target:t,at:f()});let a=o.cfg_hint[r.kind]||"";return n.send(e.chatId,o.cfg_ask(r.label,Te(r,r.cur),a),g([[d(o.cancel,"s:m")]]))}async function mt(e,t,r){await E(!0);
let a=on(r.target);if(!a)return await w(e,{}),pe(e);let s=typeof t.text=="string"?t.text:"";if(!s.trim())return n.send(e.chatId,o.cfg_bad.generic);let u=dt(a,s);if(u.err)return n.send(e.chatId,u.err,g([[d(o.cancel,"s:m")]]));let c;a.k==="plans"?c={t:"plans",id:a.id,f:a.f,v:u.v}:a.k==="custom"?c={t:"custom",
f:a.f,v:u.v}:a.k==="methods"?c={t:"methods",id:a.id,f:a.f,v:u.v,sensitive:a.sensitive}:a.k==="links"?c={t:"links",f:a.f,v:u.v,sensitive:!0}:c={t:"texts",key:a.key,lang:a.lang,v:u.v};let m=dn(c,b.raw);if(!m||!Oe(m[0],m[1]))return n.send(e.chatId,o.cfg_bad.rules,g([[d(o.cancel,"s:m")]]));if(a.k==="texts"&&u.v){let h=await n.send(e.chatId,
`${o.cfg_preview}

${ee(u.v,{name:e.firstName})}`);if(!h||!h.ok)return n.send(e.chatId,o.cfg_bad.text_chars)}return Y(e,c,Te(a,a.cur),Te(a,u.v),a.label,Me(c))}async function ht(e,t){await E(!0);let r;try{if(t.t==="undo")r=await i.rpc("bot_admin_config_undo",{p_admin:e.userId,p_history_id:t.hid});else{let s=dn(t,b.raw);
if(!s)return n.send(e.chatId,o.cfg_bad.rules,g([[d(o.cfg_back,"s:m")]]));r=await i.rpc("bot_admin_set_config",{p_admin:e.userId,p_key:s[0],p_value:s[1]})}}catch(s){if(s instanceof M&&(s.is("invalid config")||s.is("nothing to undo")||s.is("history not found")))return n.send(e.chatId,o.cfg_rejected(String(s.message).replace(/^invalid config:\s*/i,
"")),g([[d(o.cfg_back,"s:m")]]));throw s}if(await w(e,{}),await E(!0),!r||!r.changed)return n.send(e.chatId,o.cfg_nochange,g([[d(o.cfg_back,Me(t))]]));await n.send(e.chatId,o.cfg_saved,g([[d(o.cfg_back,Me(t))],[d(o.back,"admin")]]));let a=t.t==="undo"?r.key:t.t;if(["methods","links"].includes(a)||t.sensitive){let s=typeof t.v=="boolean"?t.v?o.cfg_enabled:o.cfg_disabled:`<code>${p(t.v||"-")}</code>`,
u=t.t==="methods"||t.t==="links"?`${t.id?p(H(t.id))+" — ":""}${o.cfg_field[t.f]||""}: ${s}`:"";for(let c of await re())await n.send(c,o.cfg_alert(Pe[a]||a,`${p(e.firstName)} (<code>${e.userId}</code>)`,u))}return null}async function yt(e,t,r){let a;if(t==="s:m")return pe(e);if(await E(!0),t==="s:pl")return De(e);
if(a=t.match(/^s:p:(day|week|month|m3|m6|year)$/))return ct(e,a[1]);if(t==="s:cu")return ut(e);if(t==="s:dc")return Ne(e);if(t==="s:me")return Ee(e);if(a=t.match(/^s:mm:(binance|stars|paypal|redotpay|vodafone)$/))return lt(e,a[1]);if(t==="s:ln")return _t(e);if(t==="s:tx")return cn(e);if(a=t.match(/^s:x:([a-z_]{3,20})$/))return un(e,
a[1]);if(t==="s:hi")return ft(e);if(a=t.match(/^s:e:([A-Za-z0-9_.]{3,40})$/))return bt(e,a[1]);if(a=t.match(/^s:t:p\.(day|week|month|m3|m6|year)$/)){let s=b.raw.plans.find(u=>u.id===a[1]);return s?Y(e,{t:"plans",id:a[1],f:"hidden",v:!s.hidden},s.hidden?o.cfg_hidden:o.cfg_visible,s.hidden?o.cfg_visible:o.cfg_hidden,
se(a[1]),`s:p:${a[1]}`):De(e)}if(t==="s:t:c"){let s=b.raw.custom;return Y(e,{t:"custom",f:"hidden",v:!s.hidden},s.hidden?o.cfg_hidden:o.cfg_visible,s.hidden?o.cfg_visible:o.cfg_hidden,o.cfg_custom,"s:cu")}if(a=t.match(/^s:t:m\.(binance|stars|paypal|redotpay|vodafone)$/)){let s=b.raw.methods.find(u=>u.id===a[1]);
return s?Y(e,{t:"methods",id:a[1],f:"enabled",v:!s.enabled},s.enabled?o.cfg_enabled:o.cfg_disabled,s.enabled?o.cfg_disabled:o.cfg_enabled,H(a[1]),`s:mm:${a[1]}`):Ee(e)}if(a=t.match(/^s:ds:([A-Z0-9]{3,20})$/)){let s=b.raw.discounts[a[1]];return s?Y(e,{t:"dsite",code:a[1],v:!s.site},s.site?o.cfg_disc_where(!0):o.cfg_disc_where(!1),
o.cfg_disc_where(!s.site),a[1],"s:dc"):Ne(e)}if(a=t.match(/^s:dd:([A-Z0-9]{3,20})$/)){let s=b.raw.discounts[a[1]];return s?Y(e,{t:"ddel",code:a[1]},`${s.pct}%`,o.cfg_deleted,a[1],"s:dc"):Ne(e)}if(t==="s:da")return await w(e,{step:"s_dadd",at:f()}),n.send(e.chatId,o.cfg_disc_ask,g([[d(o.cancel,"s:dc")]]));
if(a=t.match(/^s:dv:([01])$/)){if(r.step!=="s_dadd"||!r.code||!le(r))return n.send(e.chatId,o.expired,W());let s={t:"dadd",code:r.code,v:r.pct,site:a[1]==="1"};return Y(e,s,b.raw.discounts[r.code]?`${b.raw.discounts[r.code].pct}%`:o.cfg_new,`${r.pct}% • ${o.cfg_disc_where(s.site)}`,r.code,"s:dc")}return(a=t.match(/^s:tr:([a-z_]{3,20})$/))&&x.includes(a[1])?b.raw.texts[a[1]]?Y(e,
{t:"treset",key:a[1]},o.cfg_text_custom,o.cfg_text_default,o.cfg_text_names[a[1]],`s:x:${a[1]}`):un(e,a[1]):(a=t.match(/^s:u:(\d{1,12})$/))?Y(e,{t:"undo",hid:Number(a[1]),sensitive:!1},o.cfg_undo_now,o.cfg_undo_before(a[1]),o.cfg_history,"s:hi"):t==="s:ok"?r.step!=="s_confirm"||!r.op||!le(r)?n.send(e.chatId,
o.expired,W()):r.op.sensitive&&!r.armed?(await w(e,{...r,armed:!0,at:f()}),n.send(e.chatId,o.cfg_confirm2,g([[d(o.cfg_save_final,"s:ok")],[d(o.cancel,r.back||"s:m")]]))):ht(e,r.op):pe(e)}async function gt(e,t){let r=Fe(String(t||"")).trim().toUpperCase().match(/^([A-Z0-9]{3,20})\s*[:=-]?\s*(\d{1,2})\s*%?$/);
return!r||Number(r[2])<1||Number(r[2])>90?n.send(e.chatId,o.cfg_disc_bad,g([[d(o.cancel,"s:dc")]])):(await E(!0),!b.raw.discounts[r[1]]&&Object.keys(b.raw.discounts).length>=50?n.send(e.chatId,o.cfg_disc_full):(await w(e,{step:"s_dadd",code:r[1],pct:Number(r[2]),at:f()}),n.send(e.chatId,o.cfg_disc_where_ask(r[1],
Number(r[2])),g([[d(o.cfg_disc_both,"s:dv:1")],[d(o.cfg_disc_bot,"s:dv:0")],[d(o.cancel,"s:dc")]]))))}async function G(e,t){switch(t){case"buy":return z(e);case"prices":return Ke(e);case"methods":return Ge(e);case"faq":return Ze(e);case"support":return Un(e);case"status":return Hn(e);case"download":return Rn(e);
case"guide":case"activate":return Je(e);case"orders":return Qn(e);case"paid":return Xe(e,"problem");case"terms":return Fn(e);case"paysupport":return Wn(e);default:return R(e,t==="greet")}}async function $t(e,t){let r=e.L,a=String(t.data||"").slice(0,64),s=e.state||{},u;if(u=a.match(/^lang:(ar|en)$/))return N(e,
()=>i.rpc("bot_set_lang",{p_tg:e.userId,p_lang:u[1]})),e.lang=u[1],e.L=C(u[1]),e.langSet=!0,await S(e),!s.step&&qe.has(s.after)?(await w(e,{}),await n.send(e.chatId,Ye(e),g(_e(e.L,e.isAdmin))),e.cbMsg=null,G(e,s.after)):R(e,!0);if(!e.langSet)return await S(e),n.send(e.chatId,r.choose_lang,g(me()));if(a==="admin"||a.startsWith("a:")||a.startsWith("s:"))return e.isAdmin?it(e,
t,a):S(e);if(await S(e),["home","buy","prices","methods","faq","support","status","download","guide","orders","terms","paysupport"].includes(a))return G(e,a);if(u=a.match(/^f:([a-z]{1,12})$/))return Xe(e,u[1]);if(a==="sup")return xn(e);if(a==="custom")return e.salesPaused&&!e.isAdmin?ae(e):Ve(e);if(a==="disc")return await w(e,
{step:"disc",draft:s.draft||{}}),n.send(e.chatId,r.ask_discount,g([[d(r.btn_cancel,"buy")]]));if(u=a.match(/^p:([a-z0-9]{1,10})$/))return e.salesPaused&&!e.isAdmin?ae(e):b.planById(u[1])?Qe(e,{...s.draft||{},pl:u[1],mo:null}):z(e);if(u=a.match(/^c:(\d{1,2})$/))return e.salesPaused&&!e.isAdmin?ae(e):b.customPlan(Number(u[1]))?Qe(e,
{...s.draft||{},pl:"custom",mo:Number(u[1])}):Ve(e);if(u=a.match(/^m:([a-z]{1,12})$/)){let c=b.methodById(u[1]);return!c||!c.enabled||!te(s.draft)?z(e):zn(e,{...s.draft,me:u[1]})}if(a==="d:key")return!te(s.draft)||!b.methodById(s.draft&&s.draft.me)?z(e):xe(e,s.draft,null);if(a==="d:dev")return!te(s.draft)||!b.methodById(s.draft&&s.draft.me)?z(e):(await w(e,
{step:"dev_order",draft:s.draft}),n.send(e.chatId,r.ask_device,g([[d(r.btn_back,`m:${s.draft.me}`)]])));if(u=a.match(/^manual:(\d{1,12})$/)){let c=await i.rpc("bot_get_order",{p_tg:e.userId,p_order_id:Number(u[1])});return!c||c.status!=="awaiting_payment"||c.tg_id!==e.userId?n.send(e.chatId,r.expired_order):c.method==="stars"?n.send(e.chatId,
r.stars_use_button,g([[d(r.btn_resend_invoice,`resume:${c.id}`)]])):(await w(e,{step:"rcpt",order:c.id,tx:s.order===c.id&&s.tx||null}),n.send(e.chatId,r.ask_receipt))}if(u=a.match(/^resume:(\d{1,12})$/)){let c=await i.rpc("bot_get_order",{p_tg:e.userId,p_order_id:Number(u[1])});return!c||c.status!=="awaiting_payment"||c.tg_id!==e.userId?n.send(e.chatId,
r.expired_order):(e.cbMsg=null,ge(e,c))}if(u=a.match(/^cancel:(\d{1,12})$/)){let c=e.cbInvoice?n.call("deleteMessage",{chat_id:e.chatId,message_id:e.cbMsg}):null;return await Promise.all([i.rpc("bot_cancel_order",{p_tg:e.userId,p_order_id:Number(u[1])}),c]),w(e,{}),A(e,r.order_cancelled,_e(r,e.isAdmin))}return R(e)}function wt(e){if(Array.isArray(e.photo)&&e.photo.length){let r=e.photo[e.photo.length-1];
return{id:"p:"+r.file_id,uid:String(r.file_unique_id||"")}}let t=e.document;return t&&/^(image\/|application\/pdf$)/.test(String(t.mime_type||""))?{id:"d:"+t.file_id,uid:String(t.file_unique_id||"")}:null}async function ln(e,t){let r=e.L,a=typeof t.text=="string"?Fe(t.text.trim().slice(0,1e3)):"",s=e.state||{},
u;if(/^\/myid\b/.test(a))return n.send(e.chatId,r.myid(e.userId));if(/^\/start\b/.test(a)){u=a.match(/^\/start(?:@\w+)?\s+([A-Za-z]{1,12})$/);let h=u?u[1].toLowerCase():"";return e.langSet?qe.has(h)?(await w(e,{}),G(e,h)):R(e,!0):(await w(e,qe.has(h)?{after:h}:{}),n.send(e.chatId,r.choose_lang,g(me())))}if(!e.langSet||/^\/lang\b/.test(a))return n.send(e.chatId,
r.choose_lang,g(me()));if(/^\/(menu|cancel)\b/.test(a))return R(e);if(u=a.match(/^\/(buy|prices|faq|support|status|orders|download|guide|help)\b/))return await w(e,{}),G(e,u[1]==="help"?"guide":u[1]);if(/^\/(terms|paysupport)\b/.test(a))return w(e,{}),G(e,a.startsWith("/terms")?"terms":"paysupport");
if(/^\/admin\b/.test(a))return e.isAdmin?Se(e):R(e);if(/^\//.test(a))return R(e);if(Ht.has(s.step)&&!le(s)){if(await w(e,{}),/^(a|s)_/.test(s.step)&&e.isAdmin)return n.send(e.chatId,o.expired,W());s={}}let c=wt(t),m=typeof t.caption=="string"?t.caption:"";switch(s.step){case"disc":{let h=a.toUpperCase().replace(/[^A-Z0-9]/g,
"").slice(0,20),$=Object.prototype.hasOwnProperty.call(b.discounts,h)&&Number(b.discounts[h])||0;return $?(await n.send(e.chatId,r.discount_ok(h,$)),e.state={step:"buy",draft:{...s.draft||{},dc:h,dp:$}},z(e)):(await n.send(e.chatId,r.discount_bad),e.state={step:"buy",draft:s.draft||{}},z(e))}case"dev_order":{let h=a.replace(/\D/g,
"");if(!/^\d{6}$/.test(h))return n.send(e.chatId,r.device_bad);let $=await i.rpc("bot_device_status",{p_tg:e.userId,p_public_id:h});return $.limited?n.send(e.chatId,r.status_limited):$.found?xe(e,s.draft,Number(h)):n.send(e.chatId,r.device_unknown)}case"status":return Vn(e,a);case"pay":{if(s.me==="stars"){let P=a?Ue(a):null;
return["prices","support","download","status"].includes(P)?G(e,P):n.send(e.chatId,r.stars_use_button,g([[d(r.btn_resend_invoice,`resume:${s.order}`)],[d(r.btn_cancel_order,`cancel:${s.order}`)]]))}if(c){let P=K(m);return Z.test(P)?Ie(e,s.order,P,c):(await w(e,{step:"rcpt_tx",order:s.order,rc:c.id,ru:c.uid}),
n.send(e.chatId,r.ask_txid_after_receipt))}if(!a)return n.send(e.chatId,r.need_receipt_photo);let h=K(a)?null:Ue(a);if(["prices","support","download","status"].includes(h))return G(e,h);if(s.me==="binance")return Jn(e,s.order,a);let $=K(a);return Z.test($)&&await w(e,{step:"rcpt",order:s.order,tx:$}),
n.send(e.chatId,r.ask_receipt)}case"rcpt":{if(!c){let P=K(a);return Z.test(P)&&await w(e,{...s,tx:P}),n.send(e.chatId,r.need_receipt_photo)}let h=K(m),$=Z.test(h)?h:s.tx;return $&&Z.test($)?Ie(e,s.order,$,c):(await w(e,{step:"rcpt_tx",order:s.order,rc:c.id,ru:c.uid}),n.send(e.chatId,r.ask_txid_after_receipt))}case"rcpt_tx":{if(c)return await w(e,
{...s,rc:c.id,ru:c.uid}),n.send(e.chatId,r.ask_txid_after_receipt);let h=K(a);return Z.test(h)?s.rc?Ie(e,s.order,h,{id:s.rc,uid:s.ru||""}):(await w(e,{step:"rcpt",order:s.order,tx:h}),n.send(e.chatId,r.need_receipt_photo)):n.send(e.chatId,r.ask_txid_after_receipt)}case"sup":return et(e,t);case"a_dev":return e.isAdmin?rt(e,
a):R(e);case"a_keyd":{if(!e.isAdmin)return R(e);let h=Number(a);if(!Number.isInteger(h)||h<1||h>3650)return n.send(e.chatId,o.bad_number);await w(e,{});let $=await i.rpc("bot_admin_generate_key",{p_admin:e.userId,p_days:h});return n.send(e.chatId,o.key_made($,h),g([[d(o.key,"a:k")],[d(o.back,"admin")]]))}case"a_find":case"a_msg":return e.isAdmin?a?nt(e,
a,s.step==="a_msg"?"msg":"find"):n.send(e.chatId,s.step==="a_msg"?o.msg_ask_who:o.find_ask):R(e);case"a_rp":return e.isAdmin?tt(e,t,s):R(e);case"s_val":return e.isAdmin?mt(e,t,s):R(e);case"s_dadd":return e.isAdmin?s.code?n.send(e.chatId,o.cfg_disc_pick,g([[d(o.cfg_disc_both,"s:dv:1")],[d(o.cfg_disc_bot,
"s:dv:0")],[d(o.cancel,"s:dc")]])):gt(e,a):R(e);case"a_bc":{if(!e.isAdmin)return R(e);let h=typeof t.text=="string"?t.text.slice(0,3500):"";return h.trim()?(await w(e,{step:"a_bc_ok",bc:h,at:f()}),n.send(e.chatId,o.bc_preview(h),g([[d(o.bc_send,"a:bcs")],[d(o.cancel,"admin")]]))):n.send(e.chatId,o.bc_ask)}default:{let h=K(a);
if(c||Z.test(h)&&h.length>=8){let P=await en(e);if(P)return e.state={step:"pay",order:P.id,me:P.method},ln(e,t)}let $=Ue(a||m);if($==="paid"){let P=await en(e);if(P)return ge(e,P)}return $?G(e,$):n.send(e.chatId,r.unknown,g(_e(r,e.isAdmin)))}}}let kt=e=>!!(e&&(e.pre_checkout_query||e.message&&e.message.successful_payment));
async function vt(e){if(e&&e.pre_checkout_query)return Kn(e.pre_checkout_query);if(e&&e.message&&e.message.successful_payment)return Gn(e.message);let t=f(),r=e&&e.callback_query,a=e&&(e.message||null),s=r&&r.from||a&&a.from,u=r&&r.message&&r.message.chat||a&&a.chat;if(!s||!u||s.is_bot)return;if(u.type!=="private"){a&&(u.type==="group"||u.type==="supergroup")&&await n.leave(u.id);
return}let c=Number(s.id);if(Number(u.id)!==c)return;let m={cbId:r?r.id:null,acked:!1,writes:null,userId:c,chatId:c},h=r&&!Yt.test(String(r.data||""))?S(m):null;try{let[$]=await Promise.all([i.rpc("bot_touch",{p_tg:c,p_first:String(s.first_name||"").slice(0,64),p_username:String(s.username||"").slice(0,
64),p_update_id:Number(e.update_id)||null}),E()]);if(!$||$.duplicate)return;let P=String(s.language_code||""),j=$.lang||(P&&!P.startsWith("ar")?"en":"ar");if(Object.assign(m,{firstName:s.first_name||"",username:s.username||"",lang:j,L:C(j),langSet:!!$.lang,state:$.state||{},isAdmin:!!$.is_admin,salesPaused:!!$.sales_paused,
cbMsg:r&&r.message?r.message.message_id:null,cbInvoice:!!(r&&r.message&&r.message.invoice)}),$.is_banned){r&&await S(m);return}if($.rate_limited){r&&await S(m,m.L.rate_limited);return}r?await $t(m,r):a&&await ln(m,a),await B(m)}catch($){y.error("update failed:",$&&$.message?$.message:$);try{r&&await S(m),
await n.send(c,(m.L||C("ar")).error)}catch{}}finally{m.writes&&await m.writes.catch(()=>{}),h&&await h,y.info&&y.info(`update ${r?"button":"message"} ${f()-t}ms`)}}return{handleUpdate:vt,isPaymentUpdate:kt,_internals:{cleanTx:K,egpRate:de,appInfo:He}}}var Tn=n=>`${n}${Ut}?forceFunctionRegion=${Ft}`;
async function Dn(n,i,l){let _=await n.call("setWebhook",{url:l,secret_token:await An(i),allowed_updates:Sn,max_connections:20}),f=y=>(y==="en"?[["start","Main menu"],["buy","Buy a subscription"],["prices","Prices"],["status","My subscription"],["orders","My orders"],["faq","FAQ"],["support","Support"],
["paysupport","Payment problem"],["terms","Purchase terms"],["lang","Language / اللغة"]]:[["start","القائمة الرئيسية"],["buy","شراء اشتراك"],["prices","الأسعار"],["status","حالة اشتراكي"],["orders","طلباتي"],["faq","الأسئلة الشائعة"],["support","الدعم الفني"],["paysupport","مشكلة في الدفع"],["terms",
"شروط الشراء"],["lang","اللغة / Language"]]).map(([T,D])=>({command:T,description:D}));return await Promise.all([n.call("setMyCommands",{commands:f("ar")}),n.call("setMyCommands",{commands:f("ar"),language_code:"ar"}),n.call("setMyCommands",{commands:f("en"),language_code:"en"}),n.call("setMyDescription",
{description:`البوت الرسمي لتطبيق Pool Aim Easy: اشتراك فوري (نجوم تليجرام، Binance وغيرها)، الأسعار، تحميل التطبيق، حالة اشتراكك، والدعم.
Official Pool Aim Easy bot: instant subscriptions (Telegram Stars, Binance and more), prices, app download, subscription status and support.`}),n.call("setMyShortDescription",{short_description:"Pool Aim Easy — اشتراك فوري ودعم | Instant subscriptions & support"})]),_}var Nn=n=>{let i=n&&n.result&&n.result.allowed_updates;
return Array.isArray(i)&&i.length>0&&Sn.some(l=>!i.includes(l))},oe=null;async function Xt(n,i,l){let _=Tn(l),f=await n.call("getWebhookInfo",{});if(!f||!f.ok)return oe=null,!1;if(f.result.url!==_||!Nn(f))return!1;let y=await Dn(n,i,_);return!!(y&&y.ok)}async function En(n,{token:i,supabaseUrl:l,bot:_,
tg:f,db:y,binanceConfigured:I,waitUntil:v,region:T=""}){let D=new URL(n.url),k=(S,N=200)=>new Response(JSON.stringify(S),{status:N,headers:{"Content-Type":"application/json","Cache-Control":"no-store"}});if(n.method==="GET"&&D.searchParams.has("health")){let S=-1;try{S=(await y.rpc("bot_admin_ids",{})).length}catch{S=-1}return k({ok:!0,
token:!!i,binance:!!I,stars:!0,admins:S,region:T})}if(n.method==="GET"&&D.searchParams.has("setup")){if(!i)return k({ok:!1,error:"TELEGRAM_BOT_TOKEN is not set"},503);let S=Tn(l),N=await f.call("getMe",{});if(!N||!N.ok)return k({ok:!1,error:"Telegram rejected the token"},502);let B="@"+N.result.username,
E=await f.call("getWebhookInfo",{});if(E&&E.ok&&E.result&&E.result.url===S&&!Nn(E)&&D.searchParams.get("setup")!=="force")return k({ok:!0,already:!0,bot:B});let q=await Dn(f,i,S);return k({ok:!!(q&&q.ok),already:!1,bot:B,webhook:q&&(q.ok?"set":q.description)})}if(n.method!=="POST")return k({ok:!1},404);
if(!i)return k({ok:!1},503);if(!Kt(n.headers.get("x-telegram-bot-api-secret-token"),await An(i)))return k({ok:!1},401);if(Number(n.headers.get("content-length")||0)>1e6)return k({ok:!1},413);let O;try{O=await n.json()}catch{return k({ok:!1},400)}if(oe||(oe=Xt(f,i,l).catch(()=>(oe=null,!1)),v&&v(oe)),
_.isPaymentUpdate(O))try{return await _.handleUpdate(O),k({ok:!0})}catch(S){return console.error("payment update failed:",S&&S.message?S.message:S),k({ok:!1},500)}let L=_.handleUpdate(O);return v?v(L):await L,k({ok:!0})}var V=n=>(Deno.env.get(n)??"").trim();function Jt(){try{let n=JSON.parse(V("SUPABASE_SECRET_KEYS")||"{}");
if(n&&typeof n.default=="string"&&n.default)return n.default}catch{}return V("SUPABASE_SERVICE_ROLE_KEY")}var Mn=V("TELEGRAM_BOT_TOKEN"),Ln=V("SUPABASE_URL"),On=wn({url:Ln,key:Jt()}),jn=gn(Mn),Cn=$n({apiKey:V("BINANCE_API_KEY"),apiSecret:V("BINANCE_API_SECRET")}),Bn=n=>{typeof EdgeRuntime<"u"&&EdgeRuntime&&EdgeRuntime.waitUntil(n)},
Vt=Pn({tg:jn,db:On,binance:Cn,background:typeof EdgeRuntime<"u"?Bn:null});Deno.serve(n=>En(n,{token:Mn,supabaseUrl:Ln,bot:Vt,tg:jn,db:On,binanceConfigured:Cn.configured,waitUntil:typeof EdgeRuntime<"u"?Bn:null,region:V("SB_REGION")}).catch(i=>(console.error("request failed:",i&&i.message?i.message:i),
new Response(JSON.stringify({ok:!0}),{status:200,headers:{"Content-Type":"application/json"}}))));

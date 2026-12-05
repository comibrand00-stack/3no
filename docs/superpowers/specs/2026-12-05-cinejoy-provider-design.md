# تصميم استبدال BingeBang بـ Cinejoy

## الهدف

تحويل module الحالي `BingeBang` إلى provider باسم `cinejoy` يستخدم
`https://cinejoy.pk/` بدل `bingebang.sx`، مع الحفاظ على واجهة CloudStream
والدعم الموجود للقوائم والبحث والتفاصيل والحلقات وروابط التشغيل.

## ما تم اكتشافه

- Cinejoy موقع SvelteKit SPA؛ صفحات `/`, `/movies`, `/series`, والبحث تعيد
  shell HTML ولا تعيد البطاقات مباشرة.
- اسم الموقع الظاهر هو Cinejoy، والـ manifest يؤكد الاسم والنطاق.
- لا يجوز افتراض أن API BingeBang متوافق؛ يجب استخراج endpoints الحالية من
  JavaScript المنشور أو من طلبات الموقع read-only.

## التصميم المقترح

- إعادة تسمية provider وmetadata إلى `Cinejoy`/`cinejoy`.
- تغيير `mainUrl` إلى `https://cinejoy.pk`.
- استبدال مسارات BingeBang وحقول payload فقط بعد تثبيت schema Cinejoy.
- استخدام parser JSON/HTML صغير داخل نفس الملف، دون إضافة dependency.
- الإبقاء على التحقق HTTPS/host والحدود الأمنية الموجودة.
- تمرير كل مصادر التشغيل والترجمات والمسارات الصوتية التي يعيدها Cinejoy،
  دون اختلاق مصادر غير موجودة.
- رفع إصدار module إلى 1 باعتباره provider جديدًا، وتحديث README وplugins
  metadata.

## خارج النطاق

- عدم تغيير NovaHD أو AlooyTV أو Qesset أو CineHDLive.
- عدم إبقاء BingeBang كإضافة مستقلة؛ طلب المستخدم هو الاستبدال.
- عدم تجاوز Cloudflare أو حماية الموقع أو تنفيذ probing هجومي.
- إذا لم يعرض Cinejoy resolver صالحًا أو مصادر تشغيل read-only، لن يتم
  اختلاق resolver؛ سيُوثّق العائق بدل نشر provider مكسور.

## التحقق

1. اختبار RED يثبت أن parser الحالي لا يقرأ Cinejoy.
2. اختبارات parsing للـ endpoints والبطاقات والحلقات وروابط المصادر.
3. بناء `:BingeBang:make` مع metadata باسم Cinejoy.
4. smoke checks read-only للقائمة والبحث والتفاصيل ومصدر تشغيل متاح.

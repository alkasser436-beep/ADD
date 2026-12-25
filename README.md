# دفتر الورشات (Workshop Ledger Archive)

تطبيق أندرويد أصيل (Kotlin + Jetpack Compose + Material 3) لإدارة وأرشفة صور صفحات دفتر الورشات باللغتين العربية والإنجليزية والأرقام، مع دعم تحسين الصورة، توحيد أسماء الورشات، المراجعة جنباً إلى جنب، قاعدة بيانات SQLite محلية (Room)، وتصدير Excel / CSV / SQLite.

## المزايا الرئيسية
- **التقاط ورفع الصور:** التقاط مباشر بالكاميرا أو اختيار من المعرض عبر Android Photo Picker (بدون أذونات تخزين واسعة)، بالإضافة إلى نموذج صفحة سريع للتجربة الفورية.
- **أداة تحسين الصورة قبل القراءة:** رفع التباين، إزالة الميلان (`-15°..+15°`)، تدوير `90°`، قص حواف الصفحة، تحويل لرمادي أو أبيض وأسود واضح، مع مقارنة قبل/بعد.
- **تنظيم المجلدات تلقائياً:**
  - `/Workshops/{Workshop_Name}/images/`
  - تسمية تلقائية: `YYYY-MM-DD_HH-MM_page01.jpg`
  - نقل الصورة تلقائياً وتحديث القاموس عند تغيير ورشة الصفحة أو دمج ورشتين.
- **قاموس أسماء الورشات (Alias / Fuzzy Matching):** توحيد التهجئات العربية والإنجليزية (إزالة التشكيل، توحيد الهمزات والتاء المربوطة والألف المقصورة والأرقام الهندية `٠-٩`) مع حساب نسبة التشابه (Levenshtein) واختبار حي.
- **المراجعة جنباً إلى جنب:** عرض الصورة الأصلية أو المحسّنة (قابلة للتكبير باللمس) بجانب البنود المستخرجة، مع نسبة ثقة لكل حقل وتمييز البنود التي تحمل علامة **`[مراجعة]`** لونياً مع زر **اعتماد بضغطة واحدة**.
- **تصدير البيانات:**
  - **Excel (`.xlsx`):** ملف OpenXML حقيقي متعدد الأوراق باتجاه RTL عربي (`ملخص الورشات` + ورقة مستقلة لكل ورشة + ورقة `تحتاج مراجعة`).
  - **CSV (`.csv`):** بترميز UTF-8 BOM متوافق مع Excel.
  - **SQLite (`.db`):** نسخة احتياطية كاملة ومغلقة من قاعدة البيانات المحلية.

## البنية المعمارية
```text
app/src/main/java/com/example/
├── MainActivity.kt                  # الواجهة الرئيسية والتنقل المتجاوب (RTL)
├── AppCheckInit.kt                  # تهيئة Firebase App Check (Debug / reCAPTCHA)
├── data/
│   ├── ai/
│   │   ├── AiRepository.kt          # واجهة وقواعد قراءة الدفتر بالذكاء الاصطناعي
│   │   └── FirebaseAiRepository.kt  # تنفيذ Gemini Vision عبر Firebase AI Logic
│   ├── local/                       # Room SQLite (Entities, DAO, Database, SampleSeedHelper)
│   ├── repository/                  # LedgerRepository (دمج SQLite والقاموس والأرشفة)
│   └── util/                        # ArabicTextNormalizer, ImageProcessor, ExportManager
└── ui/
    ├── theme/                       # Material 3 High-Contrast Royal/Emerald + Cairo & IBM Plex Sans Arabic
    ├── components/                  # مكونات مشتركة (ConfidenceBadge, ReviewStatusBadge, Sheets)
    ├── screens/                     # Workshops, EntriesTable, AliasDictionary, ScanEnhance, PageReview
    └── viewmodel/                   # LedgerViewModel (StateFlow / MVVM)
```

## الذكاء الاصطناعي (Gemini Vision عبر Firebase AI Logic)
التطبيق متصل مباشرة بنموذج **Gemini Vision** عبر **Firebase AI Logic** مع **App Check** (بدون الحاجة لمفتاح API داخل الكود):
- **النموذج الأساسي:** `gemini-4-hydrogen` مع `ThinkingLevel.LOW` ومخطط JSON صارم (`responseSchema`).
- **النموذج البديل التلقائي:** `gemini-3.5-flash-lite` مع `ThinkingLevel.MINIMAL` عند أي مهلة أو ضغط مؤقت (429 / 503 / 504).
- **فهم رمز `عـــ`:** يتضمن موجّه النظام قاعدة صريحة لتحويل الأرقام المكتوبة فوق ذيل **`عـــ`** (أو `عـ` أو `عدد`) في نفس السطر إلى خانة العدد/الكمية بالأرقام القياسية (`0-9`)، وتمييز الأسطر التي لا تحتوي على عدد (مثل `جوان عـــ`) للمراجعة دون اختلاق رقم.
- **شفافية الثقة:** يُرجع النموذج نسبة ثقة (`0-100`) لكل حقل ويضع علامة **`[مراجعة]`** على أي كلمة أو رقم غير واضح للمراجعة جنباً إلى جنب مع الصورة.

## بناء وتحميل ملف APK عبر GitHub Actions
يحتوي المشروع على ملف جاهز `.github/workflows/main.yml`:
1. ارفع المشروع إلى مستودع GitHub (عبر زر **GitHub** في المنصة).
2. أضف ملف `app/google-services.json` لتهيئة Firebase أثناء البناء عبر إحدى الطريقتين:
   - **الطريقة الموصى بها (Secret):** في GitHub ادخل إلى **Settings → Secrets and variables → Actions → New repository secret**، وأضف سراً باسم `GOOGLE_SERVICES_JSON` يحتوي على نص ملف `app/google-services.json` (يمكنك أيضاً إضافة `GOOGLE_SERVICES_JSON_BASE64` أو `FIREBASE_APPLET_CONFIG_XML` لنسخ Release).
   - **أو رفع مباشر (للمستودعات الخاصة):** ارفع `app/google-services.json` داخل مجلد `app/` في المستودع.
3. افتح تبويب **Actions** في GitHub، وسيبدأ سير العمل **Build Android APK** تلقائياً (أو اضغط **Run workflow**).
4. بعد اكتمال البناء، انزل إلى قسم **Artifacts** وحمّل ملف `workshop-ledger-debug-apk` وفك ضغطه لتثبيت `app-debug.apk` على هاتفك.

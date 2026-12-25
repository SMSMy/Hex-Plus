# Hex+ — لوحة مفاتيح عربية/إنجليزية وإملاء صوتي محلي لأندرويد

هذا المستودع هو **نسخة (fork) محلية** مطوّرة من مشروع Hex الأصلي:
- الأصل / Upstream: https://github.com/anomalyco/hex
- الفرع الأصلي: `dev`
- آخر قاعدة (base commit) أُخذت منها هذه النسخة: `3eb05cff34877db34231d1c8716417e89bd5cdaa` (2026-12-23)
- فرع العمل المحلي: `main` (نقل من `hex-ar` إلى `main`)
- ريموت `upstream` يشير إلى مستودع الأصل.

## القاعدة الثابتة لهذه النسخة

**ندعم العربية والإنجليزية فقط — لا نُعيد أي لغة أخرى إطلاقاً في هذا الـ fork.**

تفاصيل ذلك:
- **الإملاء (Dictation):** العربية `ar` والإنجليزية `en` فقط. `DictationLanguage.supported = [English, Arabic]`، و`DictationLanguage.matching()` لا يعيد غير `en`/`ar`.
- **تخطيط لوحة المفاتيح:** الإنجليزية والعربية فقط، والكيبورد العربي متاح مباشرة **بدون** مفتاح Labs (`Spoken.available() = [English, Arabic]`).
- **واجهة التطبيق:** إنجليزية افتراضياً + ترجمة عربية كاملة في `android/app/src/main/res/values-ar/`؛ بقية ترجمات `values-de/es/fr/it/nb/ru/tr/zh-rCN` محذوفة عمداً، والواجهة تتبع لغة النظام (عربي/إنجليزي) مع `locales_config` عربي/إنجليزي.
- **بقية لغات الكود** قد تبقى في enums/اختبارات الأصل للتوافق البرمجي، لكن يجب أن تبقى **مخفية وغير قابلة للاختيار** في كل واجهات التطبيق.
- **جميع الميزات كما هي:** لم تُحذف أي ميزة؛ تجارب Labs باقية كما هي (أُزيل فقط مفتاحا Labs لكيبورد العربية/الكورية لأن العربية صارت أساسية ولأن الكورية مخفية).

## هوية النسخة والتثبيت بجانب Google Play

- Package / applicationId: `ly.anoma.hex.plus` (بجانب `ly.anoma.hex` الرسمي و`ly.anoma.hex.preview` و`ly.anoma.hex.ar` القديم)
- اسم التطبيق: **Hex+**
- versionName: `0.3.1-plus` (base `0.3.1` + لاحقة `-plus`)، versionCode: 9
- الأيقونة: شعار Hex المزدوج السداسي بإطار معدني مصقول وقلب زمردي، مستخرج مباشرةً من `hex-ar-icon-emerald.svg` (أيقونات متكيّفة + `monochrome` + رأس الرئيسية وشاشة البدء وزر Hex Key وبلاطة الإعدادات السريعة).
- التوقيع: مفتاح محلي في `.keystore-ar/hex-ar.jks` وإعداداته في `.keystore-ar/keystore.properties` (غير مُتتبَّع في git — احتفظ بنسخة احتياطية منه؛ بدونه لن تستطيع تحديث التطبيق المثبّت دون حذف بياناته).
- شهادة التوقيع SHA-256: `18cbaa3c1cba4200f362243a40c6b602c471056e9827a85e2edf28bf9dc7e8ad`
- التحديث: **تحديث داخلي مباشر من GitHub Releases** (`SMSMy/Hex-Plus`) عبر HTTPS مع التحقق من SHA-256 والتثبيت بمثبّت Android الأصلي دون مغادرة التطبيق، مع زر تحديث صغير اختياري في شريط الكيبورد.

## البناء (Windows)

المتطلبات:
- JDK 21 (`<JDK21-HOME>`)
- Android SDK (`<ANDROID-SDK>`: platform `android-36`، build-tools `36.0.0`، cmake `3.22.1`، NDK `27.2.12479018`)
- GNU patch من Git for Windows (`C:\Program Files\Git\usr\bin\patch.exe`)
- `android/local.properties` يحدد `sdk.dir` (غير مُتتبَّع).

أمر البناء الجاهز (يضبط PATH وkeystore ويبني وينسخ الـ APK):

```powershell
.\build-hex-ar.ps1
```

الناتج:
- `dist\Hex-Plus-<version>-plus.apk` (حالياً `Hex-Plus-0.3.1-plus.apk`)

أو يدوياً:

```powershell
cd android
$env:PATH = 'C:\Program Files\Git\usr\bin;' + $env:PATH   # لـ patch المستخدم في CMake
$env:HEX_ANDROID_KEYSTORE_PROPERTIES = '<repo-root>\.keystore-ar\keystore.properties'
.\gradlew.bat :app:assembleRelease --console=plain
```

ملاحظة: أول بناء ينزّل تبعيات Gradle وwhisper.cpp/transcribe.cpp (تحتاج إنترنت) ثم يُخزّنها.

## ماذا تغيّر عن الأصل؟ (ملفات الـ fork)

1. `android/app/build.gradle.kts`
   - `release`: `applicationIdSuffix = ".plus"` و`versionNameSuffix = "-plus"` للتثبيت بجانب Play، وقناة تحديث GitHub Releases (`SMSMy/Hex-Plus`).
   - إصلاح بناء ويندوز: إيجاد `cmake.exe` و`llvm-nm.exe` في فحص المكتبات الأصلية (`merge*NativeLibs`).
2. `android/app/src/main/AndroidManifest.xml` + `android/app/src/main/res/xml/locales_config.xml`
   - دعم RTL موجود أصلاً (`supportsRtl=true`)، وإضافة `android:localeConfig` بلغتين `ar` و`en`.
3. `android/app/src/main/java/ly/anoma/hex/speech/SpeechOptions.kt`
   - إضافة `DictationLanguage.Arabic("ar", "العربية", Spoken.Arabic)`.
   - `DictationLanguage.supported = [English, Arabic]` وقصر `matching/automatic/candidates/recentFirst/recorded` عليها.
   - `Spoken.available()` يعيد `[English, Arabic]` فقط (العربية بلا شرط Labs).
   - تفعيل «Translate what I say» للعربية: `translatable` للعربية، و`writtenIn` يترجم فقط عندما تكون اللغة المُختارة العربية.
4. `android/app/src/main/java/ly/anoma/hex/HexSettings.kt`
   - قائمة لغة الإملاء = `DictationLanguage.supported`، قائمة التخطيط = `Spoken.available()`.
   - إزالة صفَّي Labs للكيبورد العربي والكوري فقط.
   - نصوص الترجمة/التنظيف تشير للعربية بدل الإسبانية.
5. `android/app/src/main/java/ly/anoma/hex/keyboard/SpeechMenu.kt`
   - قائمة اللغة في قائمة Hex = اللغة المدعومة فقط.
6. `android/app/src/main/java/ly/anoma/hex/keyboard/KeyPlaneView.kt`
   - لافتة مفتاح المسافة عند الترجمة تستخدم `DictationLanguage.Arabic.label`.
7. `android/app/src/main/cpp/hexspeech.cpp`
   - `hex_whisper_state_set_languages(..., translate ? whisper_lang_id("ar") : -1)` بدل `"es"` حتى يترجم Whisper العربية إلى الإنجليزية عند اختيارها ضمن Automatic listens.
8. `android/app/src/main/res/values/strings.xml` و`strings_keyboard.xml`
   - `app_name` = `Hex AR`.
   - تحديث نصوص الترجمة والتنظيف لتناسب العربية/الإنجليزية فقط.
   - `keyboard_space_translate` صار قابلاً للترجمة (وفي `values-ar`: `%1$s ← الإنجليزية`).
9. `android/app/src/main/res/values-ar/` (جديد)
   - ترجمة عربية كاملة لكل النصوص: 920 مدخلاً (`667` string/plurals في `strings.xml` + `170` في `strings_keyboard.xml` + `39` في `strings_diagnostics.xml` + `34` في `strings_feedback.xml` + `10` في `strings_emoji.xml`) في 5 ملفات.
   - كل `<plurals>` يحتوي صيغ الجمع العربية الست (`zero`, `one`, `two`, `few`, `many`, `other`) مع إبقاء كل الـ placeholders في جميع الصيغ.
10. حذف مجلدات الترجمات الأخرى: `values-de`, `values-es`, `values-fr`, `values-it`, `values-nb`, `values-ru`, `values-tr`, `values-zh-rCN`.
11. `android/app/src/main/java/ly/anoma/hex/speech/OpenCode.kt` (جديد) + `android/app/src/main/java/ly/anoma/hex/AiSettings.kt` (جديد) + تعديل `HexSettings.kt`/`SpeechOptions.kt`/`MicCapture.kt`:
    - **Labs › OpenCode AI**: تفعيل تحسين صياغة الإملاء عبر OpenCode.
    - مفتاح API يُخزَّن مشفّراً عبر Android Keystore (AES/GCM) في SharedPreferences باسم `ai`.
    - اختيار OpenCode Models أو **OpenCode Go** (نقطة النهاية `/inference/go/openai/v1` مع ترويسة `x-opencode-session` وUser-Agent خاص `HexAR-Android/...`).
    - جلب النماذج من `/inference/v1/models` أو `/inference/go/v1/models` (نماذج chat-completions فقط) واختيار النموذج.
    - حقل «تعليمات المهارة (اختياري)» يضاف إلى System prompt.
    - خطوة التحسين بعد `SpokenText.format` في `MicCapture.transcribe`؛ عند أي فشل/مهلة/انقطاع يُدرج النص الأصلي كما هو، ولا يُرسل الصوت أبداً.
12. `HEX_AR_README.md`، `HEX_AR_TRANSLATIONS.md`، `HEX_AR_IDEAS.md`، `build-hex-ar.ps1`، `check-hex-ar-translations.ps1`، `update-hex-ar-translations.ps1`، `.gitignore`.
13. تطبيق مراجعة الترجمة الكاملة (`التعليق على الترجمة.md`):
    - إصلاح تهريب `keyboard_page_symbols` (`=\\&lt;`) وإضافة علامتي التنصيص في `language_list_separator` (`"، "`).
    - تحويل كل `<plurals>` إلى الصيغ الست الكاملة بدل `one`/`other` فقط.
    - تغيير `learn_fixes_count` إلى `عدد التصحيحات: %1$d` لتصحيح القواعد لكل الأعداد.
    - توحيد المصطلحات (التصحيحات، تفعيل، تنقيح ما أقوله، انبثاق المفاتيح، النص الناتج، منقّح، التعرّف على الكلام للتطبيقات، الاستجابة لطلبات الكلام من التطبيقات).
    - إصلاح التذكير/التأنيث (`#590`, `#591`, `words_count_there`)، وإصلاح صياغات `#14`, `#86`, `#121`, `#188`, `#226`, `#250`, `#341`, `#503`, وغيرها كما في المراجعة.
    - تعريب أوصاف المفاتيح لقارئ الشاشة (`Shift`, `Caps lock`, `Tab`) مع إبقاء الاسم الفني بين قوسين.
    - تحديث `check-hex-ar-translations.ps1` ليتحقق من وجود الصيغ الست ومن كل الـ placeholders في كل صيغة، وإضافة `update-hex-ar-translations.ps1` لتوليد `HEX_AR_TRANSLATIONS.md`.

## OpenCode AI (Labs › OpenCode AI)

- المسار في التطبيق: **الرئيسية ← الذكاء الاصطناعي (OpenCode)** (تم ترقيته من المختبرات إلى الصفحة الرئيسية لسهولة الوصول إليه).
- الخطوات:
  1. الصق مفتاح API من OpenCode Console (`oc_sk_...`) واضغط «حفظ المفتاح».
  2. اختر «استخدام OpenCode Go» إذا كان لديك اشتراك Go (وإلا اتركه لـ OpenCode Models).
  3. اضغط «النموذج» ليجلب القائمة من OpenCode ويختار نموذج chat-completions مناسب (الافتراضي `deepseek-v4.1-flash`، وليس أي نموذج `-fast`).
  4. فعّل «تحسين صياغة الإملاء عبر OpenCode»، ويمكن كتابة «تعليمات المهارة» اختيارياً.
- **مساعد الكتابة داخل لوحة المفاتيح (✨):** تفعيله من الرئيسية ← «الذكاء الاصطناعي (OpenCode)» ثم «مساعد الكتابة داخل لوحة المفاتيح» يضيف زر **✨** إلى الشريط وقائمة Hex. يتيح:
  - **أدوات الحقل (12 أداة):** صحّح، أعد الصياغة، رسمي، ودّي، اختصر، وسّع، ترجم، شكّل، فصحى، عامية، إيموجي، كابشن.
  - **أدوات المنسوخ (3 أدوات):** رد ذكي، لخّص المنسوخ، اشرح المنسوخ.
  - **«اكتب لي»:** شريط طلب فوق المفاتيح الظاهرة مع كتابة مباشرة بإملاء/مفاتيح العربية والإنجليزية.
  - **تخصيص الأدوات (16 أداة):** إظهار/إخفاء أي أداة، تعديل البرومبت مع استعادة الأصل، وإضافة/تعديل/حذف حتى 20 أداة مخصّصة (اسم ≤40 حرفًا، برومبت ≤2000 حرف).
  - **التدقيق التلقائي (Auto-check):** بعد 2 ثانية سكون عند نهاية السطر يُرسل السطر إلى OpenCode لإظهار شريحة تصحيح مقترحة في الشريط (بحد أقصى طلب كل 10 ثوانٍ؛ يُلغى في الحقول الآمنة ومع علامات القرآن، ويمكن استبداله أو تجاهله).
  - **تعلّم أسلوبي (Learn my style، مطفأ افتراضيًا):** يحفظ حتى 12 مثالًا محليًا في `noBackupFilesDir/ai-examples.json` (خارج النسخ الاحتياطي) ويُرفق حتى 3 أمثلة مع أدوات الصياغة فقط (باستثناء الترجمة والتشكيل والتلخيص والشرح).
  - **نبذة عني (≤500 حرف)** و**عدّاد الاستخدام الشهري** (طلبات ورموز إدخال/إخراج مع تصفير محلي) و**اختبار الاتصال** (يرسل جملة تجريبية قصيرة ويحتسب كطلب واحد).
- **الخصوصية والسلوك:**
  - لا يُرسل أي نص إلا عند تخزين مفتاح OpenCode + التفعيل + اختيار النموذج + عدم كون الحقل آمنًا/مانعًا للتعلّم؛ **ولا يُرسل أي صوت إلى OpenCode أبدًا**.
  - حقول كلمات المرور (`secure`) والحقول الممنوعة من التعلّم والحافظة الموسومة بـ `EXTRA_IS_SENSITIVE` محمية بالكامل.
  - كل طلب قابل للإلغاء فوريًا عبر `CancelToken` مع اتصال keep-alive (بلا `disconnect()` في مسار النجاح).
  - **التشخيص (`HexOpenCode:`):** يسجّل المدد والنوع/رمز HTTP فقط، **ولا يسجّل أبدًا** نص المستخدم أو الرد أو المفتاح أو جسم خطأ HTTP خام.
- **تحسين الإملاء عبر OpenCode:** بعد الإملاء وتنسيقه يُرسل النص فقط (وليس الصوت) إلى `/chat/completions` مع تعليمات لتحسين الصياغة والترقيم والحفاظ على المعنى، ثم يُدرج الناتج. أي خطأ → يُدرج النص الأصلي.
- مستوحى من نسخة الكمبيوتر في نفس المستودع (`src/dictation/processor.rs`, `src/dictation/apple_cleanup.rs`):
  - **البروتوكول:** يُعاد النص فقط؛ الأرقام تبقى كما قيلت؛ التعداد اللفظي يتحول إلى قائمة مرقمة؛ النص يوضع داخل `<transcript>` ويُعامل كمحتوى للتنظيف لا كرسالة — لا يجيب النموذج على الأسئلة/الطلبات الواردة فيه ولا ينفذها.
  - **المفردات:** تُرسل المفردات المخصصة ومخرجات استبدال الكلمات مع الطلب ليُكتب تهجئتها الصحيحة.
  - **تخطي الأرقام فقط:** النص المكوّن من أرقام/رموز دون حروف لا يُرسل للتحسين.
  - **السرعة:** يُرسل `reasoning_effort: "none"` (إن رفضه الموديل يُعاد الطلب بدونه) — نفس تفضيل نسخة الكمبيوتر (`preferred_variants: none/minimal/low`). المهلة: اتصال 6 ثوانٍ وقراءة 15 ثانية (و8 ثوانٍ بلا إعادة محاولة للتدقيق التلقائي).
- ملاحظات:
  - النماذج المجانية في OpenCode (مثل `...-free`) غالباً ترفض العملاء الخارجيين (HTTP 403)؛ استخدم نموذجاً مدفوعاً أو نموذج Go.
  - عند تبديل OpenCode Models ↔ Go، أعد اختيار النموذج إذا لم يكن متاحاً في الطرف الآخر.
  - عند تعطيل الميزات لا يحدث أي اتصال شبكي.

## رموز التحقق (OTP) من الحافظة

- عند تفعيل **سجل الحافظة** (`Labs › Keyboard › Clipboard history`) يكون خيار **«رموز التحقق من الحافظة»** مفعّلًا افتراضيًا (`otpFromClipboard = true`).
- عند نسخ نص يحتوي رمز تحقق من 4–8 أرقام (يدعم الأرقام العربية الشرقية `٠..٩` والفارسية `۰..۹`، وأمثلة عربية وإنجليزية مثل «رمز التحقق: ٤٨٢٩١٣» أو `G-482913 is your code`) تظهر في الشريط شريحة **«إدراج الرمز 482913»** لمدة **5 دقائق**، والنقر عليها يُدرج الرمز مباشرة (وليس عبر `READ_SMS` أو Play Services).
- **حماية من الإيجابيات الكاذبة:** تُرفض السنوات (`2026`)، والتواريخ (`2026-12-24`)، وأرقام الهواتف والبطاقات، والنصوص غير المرتبطة برمز تحقق، وحقول كلمات المرور.
- **قيد خصوصية مقصود (Android 13+):** إذا وسم تطبيق الرسائل أو مدير كلمات المرور الحافظة بـ `EXTRA_IS_SENSITIVE = true` فإن `ClipboardRules.keeps` يتجاهلها عمدًا (ولا تُوضع في سجل الحافظة أبدًا)؛ رموز SMS الواردة تغطيها اقتراحات Autofill النظامية.

## نظام الإملاء العربي — كيف يعمل وما حدوده

- النماذج الموجودة أصلاً في تطبيق أندرويد هي **Whisper multilingual**:
  - `whisper-tiny.bin` (ggml-tiny-q5_1) مدمج داخل APK.
  - `whisper-small-q5_1` (~190MB) يُحمَّل عند الإعداد (النموذج الافتراضي).
  - كلاهما يدعم العربية نظرياً؛ التطبيق سابقاً لم يكن يمرر `language="ar"` أبداً.
- الآن عند اختيار العربية أو Automatic على جهاز عربي تُمرَّر `ar` إلى Whisper، فيكتب النص العربي.
- **Translate what I say** مع العربية يستخدم مهمة الترجمة في Whisper (عربي → إنجليزي).
- **حدود يجب تذكرها:**
  - دقة الإملاء العربي تعتمد على النموذج (small أفضل من tiny) وجودة الصوت.
  - الكيبورد العربي يدعم **النص التنبؤي المحلي** واستيراد الكلمات، لكن لا يدعم الكتابة بالسحب (swipe typing) بعد.
  - «تنقيح ما أقوله» (SpokenCleanup) و«علامات الترقيم المنطوقة» و«تنسيق القوائم» لها قواعد إنجليزية فقط؛ مع العربية تمر كما هي (الميزات موجودة وتعمل للإنجليزية).
  - Whisper قد يخرج علامات ترقيم لاتينية `.` `,` في النص العربي؛ هذا متوقع حالياً.

## التحديث من المشروع الأصلي (مهم للمستقبل)

المستودع الحالي مستنسخ بعمق 1 (shallow) لتسريع أول بناء. **قبل أول دمج لتحديث من upstream** نفّذ مرة واحدة لجلب التاريخ الكامل (وإلا لن يجد Git سلفاً مشتركاً):

```powershell
git fetch --unshallow upstream dev
```

ثم لكل تحديث:

```powershell
git status                       # يجب أن يكون نظيفاً أو اعمل commit لتغييراتك
git fetch upstream dev
git log --oneline HEAD..upstream/dev | Select-Object -First 30   # شوف الجديد
git merge upstream/dev           # أو git rebase upstream/dev (أنظف تاريخاً؛ حل التعارضات)
```

قواعد حل التعارضات والحفاظ على الـ fork:
1. **لا تُرجِع اللغات الأخرى:** لا تعِد `values-de/es/fr/...` ولا `Spoken.available` متعدد اللغات ولا قوائم `DictationLanguage.entries` غير المقيّدة ولا صفوف Labs للكيبورد العربي/الكوري.
2. حافظ على `applicationIdSuffix = ".plus"` و`versionNameSuffix = "-plus"` وعلى إصلاحات ويندوز في `build.gradle.kts`.
3. حافظ على `Spoken.Arabic` و`DictationLanguage.Arabic` و`DictationLanguage.supported` وترتيب `matching()` وقصر `automatic/candidates/recentFirst/recorded`.
4. حافظ على تحويل الترجمة العربية في `SpeechOptions.kt` (`translatable`/`writtenIn`) وفي `hexspeech.cpp` (`whisper_lang_id("ar")`).
5. إذا أضاف upstream نصوصاً جديدة إلى `res/values/strings*.xml`:
   - أضف ترجمتها إلى `res/values-ar/strings*.xml` بنفس أسماء المفاتيح والـ placeholders.
   - شغّل `.\check-hex-ar-translations.ps1` لمعرفة الناقص أو عدم تطابق الـ placeholders.
   - النص غير المترجم يسقط تلقائياً إلى الإنجليزية، لكن الأفضل ترجمته.
6. إذا أضاف upstream لغات/خيارات/إعدادات تخص لغات أخرى، أخفها من الواجهة مع إبقاء الكود متماسكاً (أو أبقها غير قابلة للاختيار).
7. راجع `git diff upstream/dev --stat` وتأكد أن ملفات `values-ar` الجديدة ما زالت كاملة.
8. اختبر يدوياً على الهاتف (أو المحاكي إذا توفرت صورة arm64):
   - التطبيق يظهر باسم **Hex+** بجانب **Hex** ولا يستبدله.
   - الواجهة عربية عند لغة النظام العربية، وإنجليزية عند الإنجليزية.
   - قائمة لغة الإملاء: Automatic / العربية / English فقط.
   - قائمة تخطيط الكيبورد: Automatic / العربية / English فقط، والعربية تظهر بدون Labs.
   - الإملاء بالعربية يكتب نصاً عربياً (بعد تحميل نموذج small أو بالنموذج المدمج).
   - الترجمة (Translate what I say) مع العربية تكتب الإنجليزية.
9. ابنِ ووزّع:
   ```powershell
   .\build-hex-ar.ps1
   ```
   عند رفع إصدار جديد: عدّل `versionName`/`versionCode` في `android/app/build.gradle.kts` (يبقى `-plus` تلقائياً) ثم أعد البناء؛ وثبّت فوق القديم (نفس مفتاح التوقيع) أو شغّل `.\publish-hex-ar-release.ps1` لنشر التحديث على GitHub Releases.

## أدوات مساعدة

- `build-hex-ar.ps1`: بناء APK منسوخ إلى `dist`.
- `publish-hex-ar-release.ps1`: حساب SHA-256، توليد `latest.json` بقناة `SMSMy/Hex-Plus`، ورفع الإصدار على GitHub Releases.
- `check-hex-ar-translations.ps1`: يقارن مفاتيح `values/strings*.xml` مع `values-ar/strings*.xml` ويبلّغ عن المفاتيح الناقصة/الزائدة وعدم تطابق placeholders، ويتحقق من وجود صيغ الجمع العربية الست (`zero`, `one`, `two`, `few`, `many`, `other`) ومن كل الـ placeholders في كل صيغة (شغّله بعد كل دمج من upstream).
- `update-hex-ar-translations.ps1`: يولّد `HEX_AR_TRANSLATIONS.md` من ملفات `values` و`values-ar` (بما فيها صيغ الجمع الست) بعد أي تعديل على الترجمة.
- `HEX_AR_TRANSLATIONS.md`: جدول مراجعة الترجمة العربية كاملاً (920 مدخلاً: المفتاح + الإنجليزية + العربية، 980 صفاً مع صيغ الجمع الست) لتعديل وتحسين الترجمة.
- `HEX_AR_IDEAS.md`: أفكار التطوير القادمة (منها نموذج لغوي بمفتاح API لتحسين الصياغة + مهارات).
- `HEX_AR_README.md`: هذا الملف.

## اختبار الواجهة بدون هاتف (x86_64 + apksim في WSL)

`apksim` (droidsim) المدمج في Android CLI يعمل على Linux x86_64 / macOS arm64 فقط، ولا يقبل APK يحوي مكتبات arm64 فقط. لذلك تبقى نسخة التوزيع arm64-v8a، ويُبنى للاختبار فقط APK يضم x86_64 (مجلد `lib/x86_64/`):

1. مؤقتاً في `android/app/build.gradle.kts`: `ndk { abiFilters += listOf("arm64-v8a", "x86_64") }`.
2. من `android`: `.\gradlew.bat :app:assembleRelease --console=plain` مع `HEX_ANDROID_KEYSTORE_PROPERTIES=.keystore-ar\keystore.properties` و`C:\Program Files\Git\usr\bin` في PATH (كما في `build-hex-ar.ps1`)، ثم انسخ `app-release.apk` إلى مسار اختبار وأعد `build.gradle.kts` بـ `git checkout --`.
3. من WSL (فيه `android` CLI ‏1.1.17205650 وapksim مثبتان مسبقاً):
   - ملف جهاز عربي: انسخ profile الهاتف إلى `~/.config/droidsim/profiles/phone-ar.json` مع `"locale": "ar"`.
   - التشغيل: `ANDROID_CLI_APKSIM=1 android apksim -- /mnt/c/.../HexAR-x86.apk --headless --instance hexar-ar --fresh --profile phone-ar --timeout 900`.
   - لقطة: `ANDROID_CLI_APKSIM=1 android apksim -- screenshot hexar-ar out.png`؛ تفاعل: `... -- input hexar-ar tap X Y` / `swipe X1 Y1 X2 Y2 MS` / `text "..."`؛ شجرة الواجهة: `... -- ctl hexar-ar dump-views`.
   - لفتح شاشة الإعدادات مباشرة (تخطي معالج الإعداد): ضع في `~/.apksim/run/hexar-ar/data/data/ly.anoma.hex.ar/shared_prefs/setup.xml` القيمة `<int name="page" value="3" />` قبل تشغيل المثيل دون `--fresh`.
4. حدود apksim: لا يشغّل لوحة مفاتيح Hex كلوحة مفاتيح نظام (لا IME)، ولا يختبر الإملاء/الميكروفون الفعلي؛ اختبرهما على هاتف حقيقي. محاكي Pixel_9 على ويندوز (WHPX + x86_64) شغّل النسخة x86_64 لكنه علّق بـ `QEMU2 main loop` عند الانتقال إلى شاشة الاختبار، فلا يُعتمد عليه.

## سجل التغييرات

### 0.3.1-plus (2026-12-25)
- **إصلاحات تدقيق الـ Swarm (P1/P2/P3):**
  - منع تحسين الإملاء بالذكاء الاصطناعي في الحقول الممنوعة من التعلّم (`learnsTyping=false` / incognito) عبر `aiAllowed(secure, learnsTyping)` وتمرير `allowAi` عبر `SpeechOptions` و`HexKeyboard`.
  - تمرير `learned.displays` عند إعادة تحميل القاموس العربي (`buildArabicPredictor`) للحفاظ على تهجئة المستخدم المحفوظة.
  - حذف نسخة `clipboard-undo-backup` من `noBackupFilesDir` عند إغلاق/إلغاء تراجع مساعد الإعدادات أو مسح الحافظة.
  - عدم كتم رسالة فشل فتح الميكروفون بسبب `cancelled` في `MicCapture`.
  - تمرير `contextBefore` وتتبع `selectionSeq` في `KeyboardEngine.replaceDictation` مع rollback عند فشل `commit`.
  - حماية تهجئة القاموس الثرية من وزن اللهجة (150) وإصلاح سباق `clear()`/`record()` في `ArabicPredictor`.
  - منع فتح المتصفح (`ACTION_VIEW` على رابط الإصدار) في `Updates.kt` والاكتفاء بمثبّت Android الأصلي عبر `FileProvider`.
  - إكمال توافق `src/preview/java/ly/anoma/hex/updates/Updates.kt` مع `src/main` وإصلاح `compilePreviewKotlin`.
  - تحصين `publish-hex-ar-release.ps1` بفحص `aapt2`/`apksigner` وبصمة `.keystore-ar` وكتابة `latest.json` بعد نجاح النشر.
  - اشتراط تفعيل الذكاء الاصطناعي (`ai.enabled || ai.assistant`) لمساعد الإعدادات، وإصلاح `extractJsonObject` ومشاركة الأقفال في `OpenCode.kt`.
  - إصلاح ترويسة RTL لـ Hex+ في `HexSettings.kt`/`MainActivity.kt` وتنظيف تحذيرات `StripView.kt`.

### 0.3.0-ar (2026-12-24)
- **Epic A (فلتر هلوسات Whisper):** إضافة `SpeechHallucinations.kt` بفلتر نقي يزيل عبارات الهلوسة العربية/الإنجليزية الشائعة على أطراف النص والمقاطع المحاطة بصمت مع تطبيع التشكيل والهمزات (دون حذف الكلام الحقيقي) وحفظ فشل التفريغ `null` منفصلًا عن «لم يُسمع كلام».
- **Epic B (سحب المسافة الأفقي وزر 🌐):** سحب المسافة أفقيًا يبدّل العربية/الإنجليزية (`SpaceSlide.Language` افتراضيًا مع إمكانية الاستعادة من الإعدادات)، الضغط المطوّل + السحب يحرّك المؤشر (`HoldSpace.Cursor` افتراضيًا)، زر 🌐 افتراضيًا مكان الإيموجي على صفحة الحروف (نقرة تبدّل اللغة، ضغط مطوّل يفتح الإيموجي مع الحفاظ على `1234` في `?123`)، والحفاظ على وضع `Automatic` في الإملاء عند كونه افتراضيًا.
- **Epic C (مساعد الكتابة عبر OpenCode):**
  - عميل `OpenCodeClient` منضبط (`CancelToken` لكل طلب، keep-alive بلا `disconnect()` في مسار النجاح، مهلة/إعادة محاولة 5xx محدودة، وتصفية `aiDiag`/`HexOpenCode:` من أي نص أو رد أو مفتاح أو جسم خطأ HTTP خام).
  - برومبتات وأدوات (16 أداة مدمجة + حتى 20 أداة مخصّصة) ونماذج JSON نقية وعدّاد استخدام شهري وحفظ أمثلة أسلوبي في `noBackupFilesDir/ai-examples.json`.
  - لوحة `AssistantPanel` داخل الكيبورد + زر ✨ في الشريط وقائمة Hex + شريط «اكتب لي» (`AssistantRequestBar` + `AssistantQuery`) + استبدال آمن بتحقق كامل وحماية >4000 حرف و`EXTRA_IS_SENSITIVE`.
  - التدقيق التلقائي (`AutoCheckRules`): 2 ثانية سكون، 10 ثانية تهدئة، 8 ثوانٍ مهلة، صفر IPC أثناء الكتابة، حارس آيات القرآن، وحفظ المسافات الطرفية.
  - إعدادات كاملة (`AiSettingsPage` + `AiToolsPage` + شفافية في `Page.Privacy`).
- **Epic D (OTP من الحافظة):** شريحة «إدراج الرمز» من أحدث نص منسوخ خلال 5 دقائق (`OtpCode.kt` يدعم الأرقام العربية-الهندية والفارسية ويستثني السنوات/التواريخ/الهواتف)، بلا صلاحيات `READ_SMS` أو Play Services، مع احترام `EXTRA_IS_SENSITIVE`.
- **Epic E (تحسين زمن الاستجابة):**
  - **E0:** قياس مرجعي حقيقي على هاتف Android رائد (Snapdragon 8 Gen 3): `decodeMs` لـ 3/6/8/20/35ث عربي/إنجليزي، و`HEAD` keep-alive لـ `opencode.ai`، واجتياز بوابة E3 (`−63.2%` لـ 20ث و`−86.3%` لـ 35ث في `finish→إدراج` مع جودة عربية مكافئة).
  - **E1:** إظهار النص الخام فور التفريغ ثم تحسينه في الخلفية (`PolishPatch` + `polishExecutor` + `DictationTracker.discard()` + `replaceDictation` محروس في وضع Voice-only و`ticket.left`).
  - **E2:** اتصال دافئ `OpenCodeClient.warm` (HEAD بلا مفتاح، فاصل 30ث مشترك مع الطلبات، مهلة 4ث) + خيط Polish مستقل.
  - **E3:** تفريغ Whisper تدريجي أثناء التسجيل (`DictationPipeline.kt` + `MicCapture.kt`): قطع عند السكوت (350ms) وقطع قسري عند 8ث بتراكب 700ms وإزالة تكرار عربي/استرجاع الكلمة المبتورة، حارس بطء للهواتف الأبطأ، ضغط رجعي، `abort` فوري عند الإلغاء، واستبعاد الجلسات المقسّمة من `ModelChoiceStore` مع fallback كامل على `pcm`.
  - **E4:** تثبيت حراس تخطي العمل غير المجدي (`VOICE_RMS_THRESHOLD`، `hasEnoughSpeech`، تخطي الأرقام فقط، وتخطي `polished == raw`) مع `SkipWorkTest`.
- **قائمة الإعدادات (RTL):** إصلاح اتجاه `SpeechMenu` (`LAYOUT_DIRECTION_LOCALE`) بتصميم بطاقات ومفاتيح تبديل واضحة، وتقديم «ترجمة ما أقوله» مع شريط اختيار «لصق بالإنجليزية / لصق كما نُطق» وزر «تم» منفصل في الترويسة.
- **الكيبورد العربي (5 تخطيطات جاهزة + تلميحات + أرقام لاتينية + ترقيم ذكي):**
  - 5 تخطيطات عربية جاهزة مستوحاة من Keyboard Pro (`العربي (الافتراضي)` 11/11/10، `آيفون` 11/11/9، `مايكروسوفت` 12/11/9، `الكمبيوتر` 12/11/9، `العربية 2 (PC)` 10/10/9) مع إزالة زر Shift غير المستخدم في العربية بالكامل.
  - مفتاح تشكيل ظاهر اختياري (`◌َ` مع تلميح `◌ُ` في نهاية الصف الثالث، والضغط المطوّل يفتح جميع الحركات؛ مفعّل افتراضيًا).
  - تلميحات عربية مدفوعة بالحرف (الهمزات `أ إ آ ؤ ئ لا`، الأرقام، الرموز، والترقيم) مع لوحة تبديل في الإعدادات، ودعم الضغط المطوّل لـ `ء ؤ ى` على `ا و ي` في تخطيط «العربية 2» حتى عند إيقاف التلميحات.
  - خيار «أرقام لاتينية في الكيبورد العربي» (يقودها افتراضيًا إلى العربية، وعند تفعيلها تتغير الأرقام فقط `1..0` مع رمز النسبة `%`، وتبقى ترقيم `، ؛ ؟` عربية).
  - ترقيم ذكي: `؟ ، ؛` تتبع لغة الكيبورد، ورمز النسبة `٪` / `%` يتبع لغة الأرقام في `?123` و`=<` و`1234` وتلميحات المفاتيح.
- **معاينة ومختبر التخطيطات:** معاينات مصغّرة حيّة لكل تخطيط من التخطيطات العربية الخمسة داخل صفحة اختيار التخطيط (بترتيب مفاتيح LTR مطابق للكيبورد الفعلي) مع تطبيق فوري دون مغادرة الصفحة، وزر عائم «جرّب الكيبورد» في صفحات إعدادات الكيبورد لفتح شريط تجربة مباشر بالكيبورد الحقيقي.
- **تنظيم الإعدادات والمختبرات:** ترقية **الذكاء الاصطناعي (OpenCode)** مباشرة إلى الصفحة الرئيسية للإعدادات، وتقسيم **المختبرات** من قائمة طويلة (>50 خيارًا) إلى 5 أقسام مرتبة مع عدّاد ميزات مفعّلة لكل قسم (`الإملاء والصوت`، `المفاتيح والمظهر`، `الحافظة والأدوات والإيموجي`، `الكتابة الذكية والإيماءات`، `لوحة المفاتيح الخارجية والتجربة`)، وإخفاء مفتاحي الألمانية/المجرية غير المستخدمين في Hex AR.
- **الاقتراح الفوري للمنسوخ (نص + صورة مصغّرة):** شريحة منسوخ متوسّطة أعلى الكيبورد تعمل تلقائيًا لمدة دقيقتين (حتى في لوحة الأرقام وبلا الحاجة لتفعيل سجل الحافظة أو أدوات الكيبورد) بزر نسخ مدمج في الوسط، مع معاينة مصغّرة للصور المنسوخة وإدراجها عبر `InputConnectionCompat.commitContent` (مع بديل `paste` وحماية `EXTRA_IS_SENSITIVE` وحقول كلمات المرور).
- **دعم المزوّدين المتعددين للذكاء الاصطناعي:** `OpenCode Models`، `OpenCode Go`، `Google Gemini` (واجهة أصلية بمفتاح في ترويسة `x-goog-api-key`)، `OpenAI`، `Anthropic Claude` (واجهة أصلية `x-api-key`)، `OpenRouter`، `DeepSeek`، `Groq`، و`مزوّد مخصّص HTTPS فقط`، مع مفتاح مشفّر ونموذج مستقل لكل مزوّد وخيار إدخال اسم النموذج يدويًا.
- **مساعد الإعدادات الذكي داخل الإعدادات:** صفحة «مساعد الإعدادات الذكي» في الرئيسية وفي صفحة الذكاء الاصطناعي تعدّل 44 إعدادًا آمنًا بقائمة بيضاء (تلميحات العربية، الرموز تحت الأزرار، التخطيط، الحركات، الأرقام، الإملاء، الصوت، الحافظة، المظهر، ومفاتيح الذكاء الاصطناعي) بأمر طبيعي عبر أي من المزوّدين التسعة، مع معاينة كاملة قبل التطبيق وزر تراجع بنقرة واحدة، ورفض صريح للميزات غير المتاحة في Hex AR، وحظر مفاتيح API والروابط والتغييرات التدميرية واللغات غير العربية/الإنجليزية، مع زر «جرّب الكيبورد» العائم للاختبار المباشر.
- **النص التنبؤي العربي واستيراد الكلمات ومفتاح الإيقاف:** قاموس ترددات عربي مدمج (43,987 كلمة في `assets/arabic/dict_ar.txt`) + 200 عبارة شائعة (`phrases_ar.txt` بتعزيز توالي كلمتين وكلمة) + 5 ملفات لهجات + تعلّم محلي لـ unigrams/bigrams + استيراد من Gboard (`dictionary.txt`/ZIP) وSwiftKey (`sync_words.json`/ZIP) والنصوص العادية + مفتاح **«النص التنبؤي»** في الإعدادات ← لوحة المفاتيح لتفعيله أو إيقافه للعربية والإنجليزية معًا.
- **الحافظة الكاملة والصور المنسوخة ومدة الاحتفاظ:** زر حافظة **📋** مباشر بنقرة واحدة في شريط الكيبورد، دعم نسخ ومعاينة وإدراج **الصور** محليًا عبر `FileProvider` و`commitContent` (مع تنبيه واضح في الحقول النصية فقط)، وصفحة **الإعدادات ← لوحة المفاتيح ← الحافظة** لاختيار مدة الاحتفاظ بين **دائم (مثل سامسونج)** أو **مؤقت (ساعة مثل SwiftKey/Gboard، أو يوم، أو أسبوع)**، وإضافة هذه الإعدادات الثلاثة إلى قائمة مساعد الإعدادات الذكي (47 إعدادًا).
- **إعادة التسمية إلى Hex+ والأيقونة النهائية (`hex-ar-icon-emerald.svg`):** تغيير اسم التطبيق إلى `Hex+` والحزمة الداخلية إلى `ly.anoma.hex.plus`، وتطبيق أيقونة SVG الزمردية في كل الأيقونات المتكيّفة (`foreground`/`background`/`monochrome`) بكثافات `mipmap-*` وفي واجهة التطبيق الداخلية (رأس الرئيسية، شاشة البدء، زر Hex في الكيبورد، شريط الصوت، وبلاطة الإعدادات السريعة).
- **المحدّث الداخلي المباشر وزر التحديث في شريط الكيبورد:** `Channel.kt` و`Updates.kt` (تحميل APK مباشر عبر HTTPS من `SMSMy/Hex-Plus`، فحص الحجم وSHA-256، إدراج آمن عبر `FileProvider` إلى مثبّت Android بلا متصفح، وزر «تحديث» صغير في شريط الكيبورد يعرض التقدّم ثم «تثبيت» ويُخفى بالضغط المطوّل).
- **إعداد الاختبارات:** مواءمة `ArabicLayoutTest` (اختبار `arabicIsALabLayoutThatTypesAsTapped`) مع قاعدة Hex AR (`Spoken.available() == [English, Arabic]`) وإضافة 11 ملف اختبار وحدة جديدًا (مجموع 705+ اختبارًا، 0 إخفاقات جديدة).

### 0.2.4-ar (2026-12-24)
- أول بناء: قاعدة `dev` عند `3eb05cf`.
- دعم العربية والإنجليزية فقط في الواجهة والإملاء والكيبورد.
- ترجمة عربية كاملة للواجهة (652 مدخلاً الآن) + `HEX_AR_TRANSLATIONS.md` للمراجعة.
- إضافة الإملاء العربي عبر Whisper الموجود أصلاً + ترجمة عربية→إنجليزية.
- كيبورد عربي متاح مباشرة بدون Labs.
- نسخة مستقلة `ly.anoma.hex.ar` باسم Hex AR.
- إضافة Labs › OpenCode AI (تحسين الصياغة عبر OpenCode / OpenCode Go بمفتاح مشفر).
- تطبيق مراجعة الترجمة العربية الكاملة: صيغ جمع عربية كاملة (6 لكل جمع)، إصلاحات XML والاقتباسات والمصطلحات والتذكير/التأنيث، وتعريب أوصاف المفاتيح لقارئ الشاشة.
- `update-hex-ar-translations.ps1` لتوليد جدول المراجعة، وتحديث `HEX_AR_TRANSLATIONS.md` (652 مدخلاً / 712 صفاً).
- اختبار الواجهة في WSL عبر apksim بنسخة اختبار x86_64: تأكيد RTL والترجمة في الإعداد والرئيسية والمختبرات وصفحة OpenCode AI (حفظ المفتاح مشفّراً عبر Keystore وتبديل OpenCode Go).

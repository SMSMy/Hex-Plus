# Hex AR — نسخة أندرويد محلية تدعم العربية والإنجليزية فقط

هذا المجلد هو **نسخة (fork) محلية** من مشروع Hex الأصلي:
- الأصل / Upstream: https://github.com/anomalyco/hex
- الفرع الأصلي: `dev`
- آخر قاعدة (base commit) أُخذت منها هذه النسخة: `3eb05cff34877db34231d1c8716417e89bd5cdaa` (2026-12-23)
- فرع العمل المحلي: `hex-ar` (من `dev`)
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

- Package / applicationId: `ly.anoma.hex.ar` (بجانب `ly.anoma.hex` الرسمي و`ly.anoma.hex.preview`)
- اسم التطبيق: **Hex AR**
- versionName: `0.2.4-ar` (base `0.2.4` + لاحقة `-ar`)، versionCode: 7
- التوقيع: مفتاح محلي في `.keystore-ar/hex-ar.jks` وإعداداته في `.keystore-ar/keystore.properties` (غير مُتتبَّع في git — احتفظ بنسخة احتياطية منه؛ بدونه لن تستطيع تحديث التطبيق المثبّت دون حذف بياناته).
- شهادة التوقيع SHA-256: `18cbaa3c1cba4200f362243a40c6b602c471056e9827a85e2edf28bf9dc7e8ad`
- لا يستخدم التطبيق تحديثات Google Play ولا Hex Preview الرسمية؛ يُحدَّث ببناء APK جديد بنفس المفتاح وتثبيته فوق القديم.

## البناء (Windows)

المتطلبات (موجودة على هذا الجهاز):
- JDK 21 (`C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot`)
- Android SDK: `C:\Users\hshli\AppData\Local\Android\Sdk` (platform `android-36`، build-tools `36.0.0`، cmake `3.22.1`، NDK `27.2.12479018`)
- GNU patch من Git for Windows: `C:\Program Files\Git\usr\bin\patch.exe`
- `android/local.properties` يحدد `sdk.dir` (غير مُتتبَّع).

أمر البناء الجاهز (يضبط PATH وkeystore ويبني وينسخ الـ APK):

```powershell
cd C:\Code-backup\Hex-AR
.\build-hex-ar.ps1
```

الناتج:
- `C:\Code-backup\Hex-AR\dist\Hex-AR-<version>-ar.apk` (حالياً `Hex-AR-0.2.4-ar.apk`)
- نسخة أيضاً في `C:\Code-backup\Hex-AR-<version>-ar.apk`

أو يدوياً:

```powershell
cd C:\Code-backup\Hex-AR\android
$env:PATH = 'C:\Program Files\Git\usr\bin;' + $env:PATH   # لـ patch المستخدم في CMake
$env:HEX_ANDROID_KEYSTORE_PROPERTIES = 'C:\Code-backup\Hex-AR\.keystore-ar\keystore.properties'
.\gradlew.bat :app:assembleRelease --console=plain
```

ملاحظة: أول بناء ينزّل تبعيات Gradle وwhisper.cpp/transcribe.cpp (تحتاج إنترنت) ثم يُخزّنها.

## ماذا تغيّر عن الأصل؟ (ملفات الـ fork)

1. `android/app/build.gradle.kts`
   - `release`: `applicationIdSuffix = ".ar"` و`versionNameSuffix = "-ar"` للتثبيت بجانب Play.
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
   - ترجمة عربية كاملة لكل النصوص: 652 مدخلاً (640 string + 12 plurals) في 5 ملفات (`strings.xml`, `strings_keyboard.xml`, `strings_diagnostics.xml`, `strings_feedback.xml`, `strings_emoji.xml`).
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
13. تطبيق مراجعة الترجمة الكاملة (`C:\Code-backup\التعليق على الترجمة.md`):
    - إصلاح تهريب `keyboard_page_symbols` (`=\\&lt;`) وإضافة علامتي التنصيص في `language_list_separator` (`"، "`).
    - تحويل كل `<plurals>` إلى الصيغ الست الكاملة بدل `one`/`other` فقط.
    - تغيير `learn_fixes_count` إلى `عدد التصحيحات: %1$d` لتصحيح القواعد لكل الأعداد.
    - توحيد المصطلحات (التصحيحات، تفعيل، تنقيح ما أقوله، انبثاق المفاتيح، النص الناتج، منقّح، التعرّف على الكلام للتطبيقات، الاستجابة لطلبات الكلام من التطبيقات).
    - إصلاح التذكير/التأنيث (`#590`, `#591`, `words_count_there`)، وإصلاح صياغات `#14`, `#86`, `#121`, `#188`, `#226`, `#250`, `#341`, `#503`, وغيرها كما في المراجعة.
    - تعريب أوصاف المفاتيح لقارئ الشاشة (`Shift`, `Caps lock`, `Tab`) مع إبقاء الاسم الفني بين قوسين.
    - تحديث `check-hex-ar-translations.ps1` ليتحقق من وجود الصيغ الست ومن كل الـ placeholders في كل صيغة، وإضافة `update-hex-ar-translations.ps1` لتوليد `HEX_AR_TRANSLATIONS.md`.

## OpenCode AI (Labs › OpenCode AI)

- المسار في التطبيق: **الإعدادات → Labs → OpenCode AI → Polish with OpenCode / تحسين الصياغة عبر OpenCode**.
- الخطوات:
  1. الصق مفتاح API من OpenCode Console (`oc_sk_...`) واضغط «حفظ المفتاح».
  2. اختر «استخدام OpenCode Go» إذا كان لديك اشتراك Go (وإلا اتركه لـ OpenCode Models).
  3. اضغط «النموذج» ليجلب القائمة من OpenCode ويختار نموذج chat-completions مناسب (مثل `deepseek-v4.1-flash` لـ Go).
  4. فعّل «تحسين صياغة الإملاء عبر OpenCode»، ويمكن كتابة «تعليمات المهارة» اختيارياً.
- سلوك التشغيل: بعد الإملاء وتنسيقه يُرسل النص فقط (وليس الصوت) إلى `/chat/completions` مع تعليمات لتحسين الصياغة والترقيم والحفاظ على المعنى، ثم يُدرج الناتج. أي خطأ → يُدرج النص الأصلي.
- مستوحى من نسخة الكمبيوتر في نفس المستودع (`src/dictation/processor.rs`, `src/dictation/apple_cleanup.rs`):
  - **البروتوكول:** يُعاد النص فقط؛ الأرقام تبقى كما قيلت؛ التعداد اللفظي يتحول إلى قائمة مرقمة؛ النص يوضع داخل `<transcript>` ويُعامل كمحتوى للتنظيف لا كرسالة — لا يجيب النموذج على الأسئلة/الطلبات الواردة فيه ولا ينفذها.
  - **المفردات:** تُرسل المفردات المخصصة ومخرجات استبدال الكلمات مع الطلب ليُكتب تهجئتها الصحيحة.
  - **تخطي الأرقام فقط:** النص المكوّن من أرقام/رموز دون حروف لا يُرسل للتحسين.
  - **السرعة:** يُرسل `reasoning_effort: "none"` (إن رفضه الموديل يُعاد الطلب بدونه) — نفس تفضيل نسخة الكمبيوتر (`preferred_variants: none/minimal/low`). المهلة: اتصال 6 ثوانٍ وقراءة 15 ثانية.
  - **التشخيص:** سطور `HexOpenCode:` في logcat (عبر `System.err`؛ لأن R8 يحذف `Log.*` في release) تعرض مدد `decode` و`polish` وحجم النص ونتيجة التحسين دون تسجيل نص الكلام.
- ملاحظات:
  - النماذج المجانية في OpenCode (المثل `...-free`) غالباً ترفض العملاء الخارجيين (HTTP 403)؛ استخدم نموذجاً مدفوعاً أو نموذج Go.
  - عند تبديل OpenCode Models ↔ Go، أعد اختيار النموذج إذا لم يكن متاحاً في الطرف الآخر.
  - عند تعطيل الميزة لا يحدث أي اتصال شبكي.

## نظام الإملاء العربي — كيف يعمل وما حدوده

- النماذج الموجودة أصلاً في تطبيق أندرويد هي **Whisper multilingual**:
  - `whisper-tiny.bin` (ggml-tiny-q5_1) مدمج داخل APK.
  - `whisper-small-q5_1` (~190MB) يُحمَّل عند الإعداد (النموذج الافتراضي).
  - كلاهما يدعم العربية نظرياً؛ التطبيق سابقاً لم يكن يمرر `language="ar"` أبداً.
- الآن عند اختيار العربية أو Automatic على جهاز عربي تُمرَّر `ar` إلى Whisper، فيكتب النص العربي.
- **Translate what I say** مع العربية يستخدم مهمة الترجمة في Whisper (عربي → إنجليزي).
- **حدود يجب تذكرها:**
  - دقة الإملاء العربي تعتمد على النموذج (small أفضل من tiny) وجودة الصوت.
  - الكيبورد العربي **للكتابة فقط** حالياً: لا يوجد نموذج كتابة عربي (لا تنبؤات/تصحيح تلقائي/سحب) — كما في الأصل.
  - «تنقيح ما أقوله» (SpokenCleanup) و«علامات الترقيم المنطوقة» و«تنسيق القوائم» لها قواعد إنجليزية فقط؛ مع العربية تمر كما هي (الميزات موجودة وتعمل للإنجليزية).
  - Whisper قد يخرج علامات ترقيم لاتينية `.` `,` في النص العربي؛ هذا متوقع حالياً.

## التحديث من المشروع الأصلي (مهم للمستقبل)

المستودع الحالي مستنسخ بعمق 1 (shallow) لتسريع أول بناء. **قبل أول دمج لتحديث من upstream** نفّذ مرة واحدة لجلب التاريخ الكامل (وإلا لن يجد Git سلفاً مشتركاً):

```powershell
cd C:\Code-backup\Hex-AR
git fetch --unshallow upstream dev
```

ثم لكل تحديث:

```powershell
cd C:\Code-backup\Hex-AR
git status                       # يجب أن يكون نظيفاً أو اعمل commit لتغييراتك
git fetch upstream dev
git log --oneline HEAD..upstream/dev | Select-Object -First 30   # شوف الجديد
git merge upstream/dev           # أو git rebase upstream/dev (أنظف تاريخاً؛ حل التعارضات)
```

قواعد حل التعارضات والحفاظ على الـ fork:
1. **لا تُرجِع اللغات الأخرى:** لا تعِد `values-de/es/fr/...` ولا `Spoken.available` متعدد اللغات ولا قوائم `DictationLanguage.entries` غير المقيّدة ولا صفوف Labs للكيبورد العربي/الكوري.
2. حافظ على `applicationIdSuffix = ".ar"` و`versionNameSuffix = "-ar"` وعلى إصلاحات ويندوز في `build.gradle.kts`.
3. حافظ على `Spoken.Arabic` و`DictationLanguage.Arabic` و`DictationLanguage.supported` وترتيب `matching()` وقصر `automatic/candidates/recentFirst/recorded`.
4. حافظ على تحويل الترجمة العربية في `SpeechOptions.kt` (`translatable`/`writtenIn`) وفي `hexspeech.cpp` (`whisper_lang_id("ar")`).
5. إذا أضاف upstream نصوصاً جديدة إلى `res/values/strings*.xml`:
   - أضف ترجمتها إلى `res/values-ar/strings*.xml` بنفس أسماء المفاتيح والـ placeholders.
   - شغّل `.\check-hex-ar-translations.ps1` لمعرفة الناقص أو عدم تطابق الـ placeholders.
   - النص غير المترجم يسقط تلقائياً إلى الإنجليزية، لكن الأفضل ترجمته.
6. إذا أضاف upstream لغات/خيارات/إعدادات تخص لغات أخرى، أخفها من الواجهة مع إبقاء الكود متماسكاً (أو أبقها غير قابلة للاختيار).
7. راجع `git diff upstream/dev --stat` وتأكد أن ملفات `values-ar` الجديدة ما زالت كاملة.
8. اختبر يدوياً على الهاتف (أو المحاكي إذا توفرت صورة arm64):
   - التطبيق يظهر باسم **Hex AR** بجانب **Hex** ولا يستبدله.
   - الواجهة عربية عند لغة النظام العربية، وإنجليزية عند الإنجليزية.
   - قائمة لغة الإملاء: Automatic / العربية / English فقط.
   - قائمة تخطيط الكيبورد: Automatic / العربية / English فقط، والعربية تظهر بدون Labs.
   - الإملاء بالعربية يكتب نصاً عربياً (بعد تحميل نموذج small أو بالنموذج المدمج).
   - الترجمة (Translate what I say) مع العربية تكتب الإنجليزية.
9. ابنِ ووزّع:
   ```powershell
   .\build-hex-ar.ps1
   ```
   عند رفع إصدار جديد: عدّل `versionName`/`versionCode` في `android/app/build.gradle.kts` (يبقى `-ar` تلقائياً) ثم أعد البناء؛ ثبّت فوق القديم (نفس مفتاح التوقيع) لتحافظ على البيانات.

## أدوات مساعدة

- `build-hex-ar.ps1`: بناء APK منسوخ إلى `dist` وإلى `C:\Code-backup`.
- `check-hex-ar-translations.ps1`: يقارن مفاتيح `values/strings*.xml` مع `values-ar/strings*.xml` ويبلّغ عن المفاتيح الناقصة/الزائدة وعدم تطابق placeholders، ويتحقق من وجود صيغ الجمع العربية الست (`zero`, `one`, `two`, `few`, `many`, `other`) ومن كل الـ placeholders في كل صيغة (شغّله بعد كل دمج من upstream).
- `update-hex-ar-translations.ps1`: يولّد `HEX_AR_TRANSLATIONS.md` من ملفات `values` و`values-ar` (بما فيها صيغ الجمع الست) بعد أي تعديل على الترجمة.
- `HEX_AR_TRANSLATIONS.md`: جدول مراجعة الترجمة العربية كاملاً (652 مدخلاً: المفتاح + الإنجليزية + العربية، 712 صفاً مع صيغ الجمع الست) لتعديل وتحسين الترجمة.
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

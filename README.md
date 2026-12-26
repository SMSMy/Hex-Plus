<div align="center">

# Hex+

**لوحة مفاتيح عربية/إنجليزية وإملاء صوتي محلي لأندرويد — بلا سحابة، بلا تتبّع، وبتحديث مباشر داخل التطبيق.**

[![Android](https://img.shields.io/badge/Android-12%2B%20(API%2031%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Release](https://img.shields.io/github/v/release/SMSMy/Hex-Plus?display_name=tag&color=10b981)](https://github.com/SMSMy/Hex-Plus/releases/latest)
[![License](https://img.shields.io/badge/License-Upstream%20anomalyco%2Fhex-blue)](https://github.com/anomalyco/hex)
[![Languages](https://img.shields.io/badge/Languages-العربية%20%7C%20English-0a8f63)]()

<p align="center">
  <img src="docs/screenshots/hex-plus-hero.gif" width="560" alt="Hex+ — لوحة مفاتيح عربية/إنجليزية وإملاء صوتي محلي"/>
</p>

[⬇️ تحميل أحدث إصدار (APK)](https://github.com/SMSMy/Hex-Plus/releases/latest) · [النسخة الإنجليزية ↓](#english)

</div>

---

## ✨ ماذا يقدّم Hex+؟

Hex+ نسخة أندرويد محلية مطوّرة من مشروع [anomalyco/hex](https://github.com/anomalyco/hex)، تركّز على **العربية والإنجليزية فقط** وتعمل محليًا بالكامل في الإملاء والنص التنبؤي، مع دعم اختياري لـ 9 مزوّدين للذكاء الاصطناعي عندما تختار أنت تفعيلها بمفتاحك الخاص.

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="240" alt="الرئيسية Hex+"/><br/><sub><b>الرئيسية</b></sub></td>
    <td align="center"><img src="docs/screenshots/arabic-layouts.png" width="240" alt="تخطيطات الكيبورد العربي"/><br/><sub><b>5 تخطيطات عربية بمعاينة حيّة</b></sub></td>
    <td align="center"><img src="docs/screenshots/arabic-keyboard.png" width="240" alt="الكيبورد العربي والنص التنبؤي"/><br/><sub><b>الكيبورد العربي + النص التنبؤي</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/keyboard-settings.png" width="240" alt="إعدادات لوحة المفاتيح"/><br/><sub><b>إعدادات الكيبورد</b></sub></td>
    <td align="center"><img src="docs/screenshots/clipboard-settings.png" width="240" alt="إعدادات الحافظة"/><br/><sub><b>الحافظة وأوضاع الاحتفاظ</b></sub></td>
    <td align="center"><img src="docs/screenshots/labs-hub.png" width="240" alt="قائمة المختبرات المنظمة"/><br/><sub><b>المختبرات المنظّمة</b></sub></td>
  </tr>
</table>

---

## الميزات الرئيسية

### ⌨️ لوحة مفاتيح عربية وإنجليزية متكاملة
- **5 تخطيطات عربية جاهزة** بمعاينات مصغّرة حيّة داخل الإعدادات وتطبيق فوري: `العربي (الافتراضي)` 11/11/10، `آيفون` 11/11/9، `مايكروسوفت` 12/11/9، `الكمبيوتر` 12/11/9، و`العربية 2 (PC)` 10/10/9 — وكلّها ** بدون زر Shift** غير المستخدم في العربية.
- **مفتاح تشكيل ظاهر** (`◌َ` بتلميح `◌ُ`، والضغط المطوّل يفتح جميع الحركات) قابل للإظهار والإخفاء.
- **تلميحات ذكية مدفوعة بالحرف** للهمزات (`أ إ آ ؤ ئ لا`) والأرقام والرموز وعلامات الترقيم، مع خيار **أرقام لاتينية (123)** في العربية و**ترقيم ذكي** (`؟ ، ؛` و`٪`/`%`).
- **إيماءات مدروسة:** سحب المسافة أفقيًا لتبديل العربية/الإنجليزية، الضغط المطوّل + السحب لتحريك المؤشر، وزر **🌐** بنقرة للتبديل وضغط مطوّل للإيموجي.
- **زر «جرّب الكيبورد» العائم** داخل صفحات إعدادات الكيبورد لتجربة أي تعديل فورًا دون مغادرة التطبيق.

### 🔮 النص التنبؤي العربي (محلي بالكامل) + استيراد الكلمات
- **قاموس عربي مدمج (43,987 كلمة)** بترددات + **200 عبارة شائعة** (بتعزيز توالي كلمتين وكلمة، مثل: `إن شاء` ← `الله`، `السلام` ← `عليكم`) + **5 ملفات لهجات** (خليجية، مصرية، عراقية، شامية، ومشتركة).
- **تعلّم محلي** للكلمات وأزواج الكلمات (`noBackupFilesDir/ar-learned.json`) مع خيار مسح ما تعلّمه.
- **استيراد الكلمات** من **Gboard** (`dictionary.txt` / ZIP)، **SwiftKey** (`sync_words.json` / ZIP)، وملفات النصوص العادية — بالعربية والإنجليزية.
- **مفتاح تفعيل/إيقاف «النص التنبؤي»** في الإعدادات ← لوحة المفاتيح للتحكم بالنص التنبؤي للعربية والإنجليزية معًا.

### 📋 الحافظة الكاملة (نصوص وصور)
- **شريحة المنسوخ الفورية** أعلى الكيبورد: تعرض أحدث نص منسوخ (`[ 5344 📋 ]`) أو **صورة مصغّرة** للصور المنسوخة خلال دقيقتين دون حاجة لفتح لوحة الحافظة.
- **زر حافظة 📋 بنقرة واحدة** في شريط الكيبورد فضلًا عن قائمة Hex.
- **إدراج الصور** عبر `InputConnectionCompat.commitContent` باستخدام تخزين محلي آمن عبر `FileProvider` (مع تنبيه واضح في الحقول النصية فقط).
- **أوضاع احتفاظ مرنة** (الإعدادات ← لوحة المفاتيح ← الحافظة):
  - **دائم (مثل سامسونج):** يبقي العناصر حتى تحذفها يدويًا.
  - **مؤقت · ساعة واحدة (مثل SwiftKey / Gboard)**، أو **يوم واحد**، أو **أسبوع واحد**.
- **رموز التحقق (OTP)** من الحافظة لمدة 5 دقائق (بدون صلاحيات `READ_SMS`)، مع احترام كامل لـ `EXTRA_IS_SENSITIVE` وحقول كلمات المرور.

### 🎙️ إملاء صوتي محلي (Cohere Transcribe 2 Nano + Whisper احتياطي) + ترجمة
- **النموذج الرئيسي:** **Cohere Transcribe 2 Nano** (`528 MB`، Apache 2.0، عبر `transcribe.cpp`) للعربية والإنجليزية والكشف التلقائي للغة (`العربية + الإنجليزية`)، مع فك كامل للجملة بسياق متصل واستيراد محلي موثّق لملف `.gguf` دون إعادة تنزيل.
- **احتياطي مدمج وتلقائي:** **Whisper** للعمل الفوري قبل تنزيل النموذج، وعند انخفاض الذاكرة، وللترجمة **العربية ← الإنجليزية**، مع خيار **إملاء إنجليزي أسرع (Parakeet)** في المختبرات.
- **دقة عربية محسّنة:** يُدخَل النص المحسَّن بواسطة الذكاء الاصطناعي مباشرةً دون ضياعه عند حركة المؤشر، مع تعليمات صريحة لإصلاح أخطاء التعرّف الصوتي والنقاط الزائفة مع الحفاظ الكامل على اللهجة، وفلتر هلوسات مخصّص للعربية والإنجليزية.

### 🤖 9 مزوّدين للذكاء الاصطناعي + مساعد الكتابة + مساعد الإعدادات
- **المزوّدون المدعومون:** `OpenCode Models`، `OpenCode Go`، `Google Gemini` (واجهة أصلية بمفتاح في الترويسة `x-goog-api-key`)، `OpenAI`، `Anthropic Claude` (واجهة أصلية `x-api-key`)، `OpenRouter`، `DeepSeek`، `Groq`، و`مزوّد مخصّص HTTPS فقط`.
- لكل مزوّد **مفتاح مشفّر مستقل عبر Android Keystore** ونموذج مستقل مع جلب تلقائي للنماذج **وإدخال يدوي لمعرّف النموذج**.
- **مساعد الكتابة (✨) داخل الكيبورد:** 16 أداة مدمجة (تصحيح، إعادة صياغة، رسمي، ودّي، اختصر، وسّع، ترجم، شكّل، فصحى، عامية، إيموجي، كابشن، رد ذكي، تلخيص، شرح، و«اكتب لي») + تخصيص البرومبتات وحتى 20 أداة مخصّصة + تدقيق تلقائي بعد السكون.
- **مساعد الإعدادات الذكي داخل الإعدادات:** عدّل **47 إعدادًا آمنًا** بقائمة بيضاء بأمر طبيعي («أظهر علامات الترقيم المخفية تحت الأزرار»، «غيّر التخطيط إلى آيفون»…) مع **معاينة كل التغييرات قبل التطبيق**، وزر **تراجع بنقرة واحدة**، ورفض صريح لأي ميزة غير متوفرة في Hex+.

### 🔄 تحديث مباشر داخل التطبيق + زر صغير في الكيبورد
- يتحقق Hex+ من `latest.json` على GitHub عبر HTTPS عند الفتح ومرة يوميًا من الكيبورد (قابل للإيقاف، ولا يعمل في حقول كلمات المرور).
- **زر «تحديث» صغير في شريط الكيبورد** يظهر عند توفّر إصدار أحدث — النقر عليه ينزّل APK عبر HTTPS، يتحقق من **الحجم وSHA-256**، ويفتح **مثبّت حزم Android الرسمي مباشرة دون مغادرة التطبيق أو فتح المتصفح** (والضغط المطوّل يخفي الزر).

### 🏦 تبديل كيبورد آمن للبنوك (مثل مصرف الراجحي)
- بعض تطبيقات البنوك (الراجحي، urpay، وغيرها) ترفض الكيبوردات الخارجية بفحص نظام الأمان (مثل OneSpan App Shielding) وتطلب كيبورد الهاتف الموثوق. Hex+ **لا ينتحل هوية كيبورد النظام ولا يتجاوز حماية البنك**، بل يوفّر تبديلًا حقيقيًا وآمنًا:
  - **الإعدادات ← لوحة المفاتيح ← تطبيقات البنوك:** اختر تطبيقات البنوك (مع بحث وإضافة اسم الحزمة وعرض جميع التطبيقات)، واختر كيبورد الهاتف الهدف (Samsung Keyboard أو Gboard أو غيره).
  - **التبديل التلقائي:** عند فتح تطبيق بنكي مختار، يتحوّل الكيبورد فورًا إلى كيبورد الهاتف قبل الإدخال.
  - **اختصار «فتح آمن» على الشاشة الرئيسية:** أيقونة لكل تطبيق بنكي مختار تبدّل إلى كيبورد الهاتف **قبل** تشغيل البنك، مع استعادة الاختصارات تلقائيًا بعد تحديث التطبيق.
  - **إشعار «الرجوع إلى Hex+»:** بعد الخروج من البنك يمكن العودة بنقرة عبر منتقي الكيبورد، أو بزر الكرة الأرضية 🌐.

---

## الخصوصية والأذونات

- **العربية والإنجليزية فقط** في الواجهة والكيبورد والإملاء.
- **لا تُرسل أي بيانات للذكاء الاصطناعي** إلا إذا أضفت مفتاحك الخاص وفعّلت الميزة واخترت النموذج، ولا يُرسل الصوت أبدًا.
- **حقول كلمات المرور** والحقول الممنوعة من التعلّم (`noLearning`) والمقتطفات الموسومة بـ `EXTRA_IS_SENSITIVE` محمية بالكامل.
- **الأذونات في `AndroidManifest.xml`:**
  - `RECORD_AUDIO` (الإملاء عند الضغط على Hex)، `INTERNET` + `ACCESS_NETWORK_STATE` (نموذج الكلام + المزوّدين المختارين + فحص التحديث)، `VIBRATE` + `MODIFY_AUDIO_SETTINGS`، و`REQUEST_INSTALL_PACKAGES` (لتثبيت التحديثات بنقرة من داخل التطبيق عبر مثبّت Android الرسمي بعد تحقق التوقيع)، و`POST_NOTIFICATIONS` (اختياري لظهور إشعار «الرجوع إلى Hex+» بعد تبديل البنك).
- `allowBackup="false"` و`usesCleartextTraffic="false"` و`data_extraction_rules.xml` يستبعد كل الملفات من النسخ السحابي والنقل.

---

## التثبيت والبناء

1. حمّل أحدث ملف `Hex-Plus-<version>-plus.apk` من [صفحة الإصدارات](https://github.com/SMSMy/Hex-Plus/releases/latest).
2. ثبّته على أندرويد 12+ (API 31+) وفعّله من **الإعدادات ← لوحة المفاتيح ← Hex+**.

### البناء من المصدر (Windows)
```powershell
.\scripts\build.ps1
```
يتطلب JDK 21، Android SDK (API 36 + NDK 27.2)، وGNU `patch` من Git for Windows. لنشر إصدار جديد وتحديث `latest.json`:
```powershell
.\scripts\publish-release.ps1
```

---

<a id="english"></a>

## English Summary

**Hex+** is an Arabic & English-only Android fork of [anomalyco/hex](https://github.com/anomalyco/hex) featuring:

- **Arabic & English Keyboard:** 5 ready-made Arabic layouts with live mini previews, no unused Shift key, visible Harakat key, character-driven Arabic hints, smart punctuation, Latin-digit option, and a floating live *Try keyboard* bar.
- **Offline Arabic Predictive Text:** 43,987-word frequency dictionary, 200 common phrases (1- and 2-word continuations), 5 dialect lists, local bigram learning, Gboard / SwiftKey / plain-text import, and a global *Predictive text* toggle.
- **Full Clipboard Manager (Text + Images):** Instant top-strip copied pill with image thumbnail, 1-tap `📋` strip button, local `FileProvider` `commitContent` image pasting, OTP chips, and Samsung-style permanent vs SwiftKey/Gboard 1h / 24h / 7d retention modes.
- **On-Device Dictation & Translation:** Powered by **Cohere Transcribe 2 Nano** (`528 MB`, Apache-2.0, via `transcribe.cpp`) as the primary Arabic, English, and Automatic `[Arabic, English]` language-detection speech model, with built-in Whisper fallback (first launch, low memory, and Arabic→English translation), optional local `.gguf` import, Labs Parakeet fast English, and hallucination filtering.
- **9 AI Providers + Writing & Settings Assistants:** OpenCode Models, OpenCode Go, Google Gemini, OpenAI, Anthropic Claude, OpenRouter, DeepSeek, Groq, and HTTPS Custom — each with its own encrypted Keystore API key and model, plus the natural-language **AI Settings Assistant** (47 whitelisted settings, preview-before-apply, 1-tap Undo).
- **Direct In-App Updater & Keyboard Update Pill:** Downloads SHA-256-verified releases over HTTPS from GitHub Releases and launches Android's native package installer directly, with a compact update pill in the keyboard strip and a distinct embedded Hex+ icon.
- **Banking-Apps Safe Keyboard Switch:** Lets you select banking apps (e.g., Al Rajhi) that switch automatically to the phone's own keyboard on open, pick the target keyboard, and pin "Safe Open" home-screen shortcuts — without spoofing system keyboard identity or bypassing bank security checks.
- **Privacy-first:** No cloud backup, no cleartext traffic, no telemetry, strict AR/EN-only exposure.

---

## Attribution

Forked from [anomalyco/hex](https://github.com/anomalyco/hex) (base commit `3eb05cf`). All upstream licences and credits remain under `android/app/src/main/assets/licenses/`.

# Hex AR — مراجعة الترجمة العربية

هذا الملف يعرض كل النصوص العربية المستخدمة في واجهة **Hex AR** مقابل النص الإنجليزي الأصلي، لتسهيل المراجعة والتحسين.

- المصدر: `android/app/src/main/res/values/` (الإنجليزية) و `android/app/src/main/res/values-ar/` (العربية).
- عدد المدخلات: **652** مدخلاً (640 نصًا + 12 صيغة جمع) موزعة على 5 ملفات (إجمالي 712 صفاً: 640 نصًا + 72 صيغة جمع عربية بالصيغ الست).
- بعد تعديل أي نص هنا، أرسل التعديلات وسأطبقها على ملفات `values-ar/*.xml` ثم أفحصها بـ `check-hex-ar-translations.ps1` وأعيد بناء الـ APK، أو ولّد هذا الملف بـ `update-hex-ar-translations.ps1`.
- Placeholders مثل `%1$s` و`%2$d` و`%1$d%%` يجب أن تبقى كما هي بالضبط في كل صيغة. صيغ الجمع العربية تستخدم الصيغ الست: `zero`, `one`, `two`, `few`, `many`, `other`.

## مصطلحات موحّدة مستخدمة

| المصطلح | الترجمة المعتمدة |
|---|---|
| Dictation / Dictate | الإملاء / بدء الإملاء (أو إملاء) |
| Labs | المختبرات (الميزات التجريبية؛ مع إبقاء اسم Labs في النصوص التقنية) |
| Keyboard layout | تخطيط لوحة المفاتيح |
| Clean up what I say | تنقيح ما أقوله |
| Translate what I say | ترجمة ما أقوله |
| Custom vocabulary | المفردات المخصصة |
| Word replacements | استبدال الكلمات |
| Haptics | الاهتزاز اللمسي |
| Typing feedback | استجابة الكتابة |
| Personal dictionary | القاموس الشخصي |
| Voice only | الصوت فقط |
| Clipboard history | سجل الحافظة |
| Auto / Automatic | تلقائي |
| Output | النص الناتج |
| Polished | منقّح |
| Key pop-ups | انبثاق المفاتيح |
| Speech recognizer for apps | التعرّف على الكلام للتطبيقات |
| Answer apps' speech requests | الاستجابة لطلبات الكلام من التطبيقات |
| Fixes (word fixes) | التصحيحات |
| Turn on | تفعيل |
| OpenCode AI polish | تحسين الصياغة عبر OpenCode |
| Skill instruction | تعليمات المهارة |

## 1. `strings.xml` — نصوص التطبيق الرئيسية

| # | المفتاح (key) | English | العربية |
|---:|---|---|---|
| 1 | `app_name` | Hex AR | Hex AR |
| 2 | `full_keyboard` | Full keyboard | لوحة مفاتيح كاملة |
| 3 | `voice_only` | Voice only | الصوت فقط |
| 4 | `back` | Back | رجوع |
| 5 | `setup_on_device` | 100% on device | 100% على الجهاز |
| 6 | `setup_welcome_title` | Talk instead of type,\nin any app. | تحدّث بدلًا من الكتابة،\nفي أي تطبيق. |
| 7 | `setup_microphone` | Microphone | الميكروفون |
| 8 | `setup_microphone_note` | Only while you hold the Hex key | فقط أثناء ضغطك على مفتاح Hex |
| 9 | `setup_microphone_blocked` | In Settings: Permissions › Microphone | في الإعدادات: الأذونات › الميكروفون |
| 10 | `setup_keyboard` | Hex keyboard | لوحة مفاتيح Hex |
| 11 | `setup_keyboard_chosen` | Current keyboard | لوحة المفاتيح الحالية |
| 12 | `setup_keyboard_enabled` | Choose Hex in the list | اختر Hex من القائمة |
| 13 | `setup_keyboard_off` | Turn it on in Android’s list, then come back | فعّلها من قائمة Android، ثم عُد |
| 14 | `setup_keyboard_warning` | Android warns about every keyboard you turn on. Hex keeps what you type on this phone. | يحذّر Android من كل لوحة مفاتيح تفعّلها. لكن Hex يُبقي ما تكتبه داخل هذا الهاتف فقط ولا يرسله لأي مكان. |
| 15 | `setup_model_size` | 190 MB, the only download Hex needs | 190 ميجابايت، التنزيل الوحيد الذي يحتاجه Hex |
| 16 | `setup_language` | Language | اللغة |
| 17 | `setup_language_phone` | %1$s, your phone’s language | %1$s، لغة هاتفك |
| 18 | `setup_language_first` | %1$s, your phone’s first language. To dictate in %2$s, hold the space bar. | %1$s، اللغة الأولى لهاتفك. للإملاء بـ %2$s، اضغط مطولًا على مفتاح المسافة. |
| 19 | `setup_language_or` | %1$s or %2$s | %1$s أو %2$s |
| 20 | `setup_language_unsupported` | %1$s. Hex can’t dictate in %2$s yet. | %1$s. لا يدعم Hex الإملاء بـ %2$s بعد. |
| 21 | `setup_settings` | Settings | الإعدادات |
| 22 | `setup_ready` | Ready | جاهز |
| 23 | `setup_next_microphone` | Allow microphone | السماح بالميكروفون |
| 24 | `setup_next_settings` | Open Settings | فتح الإعدادات |
| 25 | `setup_next_keyboard` | Turn on keyboard | تفعيل لوحة المفاتيح |
| 26 | `setup_next_choose` | Choose keyboard | اختيار لوحة المفاتيح |
| 27 | `setup_next_try` | Try it | جرّبه |
| 28 | `setup_try_title` | Try the keyboard | جرّب لوحة المفاتيح |
| 29 | `setup_try_detail` | Hold the Hex key, say a few words, then let go. | اضغط مطولًا على مفتاح Hex، قل بضع كلمات، ثم ارفع إصبعك. |
| 30 | `setup_try_hint` | Your words appear here | ستظهر كلماتك هنا |
| 31 | `setup_try_model_loading` | Speech model %1$d%%. Until it’s done, Hex uses the smaller built-in one. | نموذج الكلام %1$d%%. إلى أن يكتمل، يستخدم Hex النموذج المدمج الأصغر. |
| 32 | `setup_try_done` | That’s Hex. Hold the Hex key in any app. | هذا هو Hex. اضغط مطولًا على مفتاح Hex في أي تطبيق. |
| 33 | `setup_try_built_in` | This try used the smaller built-in model. | اعتمدت هذه التجربة على النموذج المدمج الأصغر. |
| 34 | `setup_try_built_in_loading` | This try used the smaller built-in model. The full one is %1$d%% downloaded. | اعتمدت هذه التجربة على النموذج المدمج الأصغر. اكتمل تنزيل النموذج الكامل بنسبة %1$d%%. |
| 35 | `setup_try_built_in_ready` | This try used the smaller built-in model. The full one is ready, so try once more. | اعتمدت هذه التجربة على النموذج المدمج الأصغر. النموذج الكامل جاهز، لذا جرّب مرة أخرى. |
| 36 | `setup_choose_hex` | Choose Hex keyboard | اختر لوحة مفاتيح Hex |
| 37 | `setup_skip` | Skip for now | التخطي الآن |
| 38 | `setup_done` | Done | تم |
| 39 | `model_title` | Speech model | نموذج الكلام |
| 40 | `model_ready` | Runs on this phone, even offline | يعمل على هذا الهاتف، حتى دون اتصال |
| 41 | `model_available` | Using the smaller built-in model | يتم استخدام النموذج المدمج الأصغر |
| 42 | `model_stopped` | Download stopped. Using the smaller built-in model. | توقف التنزيل. يتم استخدام النموذج المدمج الأصغر. |
| 43 | `model_no_connection` | No connection. Using the smaller built-in model. | لا يوجد اتصال. يتم استخدام النموذج المدمج الأصغر. |
| 44 | `model_no_space` | Not enough storage. Using the smaller built-in model. | المساحة غير كافية. يتم استخدام النموذج المدمج الأصغر. |
| 45 | `model_loading` | Downloading 190 MB · %1$d%% | جارٍ تنزيل 190 ميجابايت · %1$d%% |
| 46 | `model_waiting_wifi` | 190 MB. Starts by itself on Wi-Fi. | 190 ميجابايت. يبدأ تلقائيًا عبر Wi-Fi. |
| 47 | `model_use_mobile_data` | Use mobile data | استخدام بيانات الجوال |
| 48 | `model_download` | Download | تنزيل |
| 49 | `model_try_again` | Try again | إعادة المحاولة |
| 50 | `home_ready` | Ready | جاهز |
| 51 | `home_ready_downloading` | Ready · speech model %1$d%% | جاهز · نموذج الكلام %1$d%% |
| 52 | `home_finish_setup` [one] | Finish setup · %d step | إكمال الإعداد · خطوة واحدة (%d) |
| 53 | `home_finish_setup` [other] | Finish setup · %d steps | إكمال الإعداد · %d خطوة |
| 54 | `home_finish_setup` [zero] | — (other: Finish setup · %d steps) | إكمال الإعداد · %d خطوة |
| 55 | `home_finish_setup` [two] | — (other: Finish setup · %d steps) | إكمال الإعداد · خطوتان (%d) |
| 56 | `home_finish_setup` [few] | — (other: Finish setup · %d steps) | إكمال الإعداد · %d خطوات |
| 57 | `home_finish_setup` [many] | — (other: Finish setup · %d steps) | إكمال الإعداد · %d خطوة |
| 58 | `home_dictate` | Dictate | بدء الإملاء |
| 59 | `home_finish` | Finish dictation | إنهاء الإملاء |
| 60 | `home_transcribing` | Transcribing… | جارٍ تحويل الكلام إلى نص… |
| 61 | `home_cancel` | Cancel | إلغاء |
| 62 | `home_copy` | Copy | نسخ |
| 63 | `home_copied` | Copied | تم النسخ |
| 64 | `home_clear` | Clear | مسح |
| 65 | `home_keyboard_settings` | Keyboard settings | إعدادات لوحة المفاتيح |
| 66 | `home_run_setup` | Run setup again | إعادة الإعداد |
| 67 | `settings_dictation` | Dictation | الإملاء |
| 68 | `settings_keyboard` | Keyboard | لوحة المفاتيح |
| 69 | `settings_privacy` | Privacy | الخصوصية |
| 70 | `settings_style` | Style | النمط |
| 71 | `style_polished` | Polished | منقّح |
| 72 | `style_casual` | Casual | عفوي |
| 73 | `style_notes` | Notes | ملاحظات |
| 74 | `style_verbatim` | Verbatim | حرفي |
| 75 | `settings_automatic` | Automatic | تلقائي |
| 76 | `settings_dictation_language` | Dictation language | لغة الإملاء |
| 77 | `dictation_language_automatic_detail` | Follows the keyboard layout, else the phone’s language | يتبع تخطيط لوحة المفاتيح، أو لغة الهاتف افتراضيًا |
| 78 | `language_list_separator` | ", " | "، " |
| 79 | `dictation_lowercase` | Lowercase | أحرف صغيرة |
| 80 | `dictation_lowercase_detail` | Lowercases everything | يحوّل كل شيء إلى أحرف صغيرة |
| 81 | `dictation_format_lists` | Format lists | تنسيق القوائم |
| 82 | `dictation_format_lists_detail` | Say “first, second” or “bullet” for a list | قل «first, second» أو «bullet» لإنشاء قائمة |
| 83 | `dictation_spoken_punctuation` | Spoken punctuation | علامات الترقيم المنطوقة |
| 84 | `dictation_spoken_punctuation_detail` | Say “comma” or “question mark” for the mark | قل «comma» أو «question mark» لكتابة العلامة |
| 85 | `dictation_end_with_period` | End with a period | إنهاء بنقطة |
| 86 | `dictation_end_with_period_detail` | Off drops the final period, keeps ? and ! | عند الإيقاف تُحذف النقطة الأخيرة، مع الإبقاء على ? و! |
| 87 | `settings_translate` | Translate what I say | ترجمة ما أقوله |
| 88 | `settings_translate_detail` | Speak Arabic, Hex writes English | تحدّث بالعربية، ويكتب Hex بالإنجليزية |
| 89 | `settings_translate_heard` | Arabic Hex hears is written in English; English stays as spoken | العربية التي يسمعها Hex تُكتب بالإنجليزية؛ أما الإنجليزية فتبقى كما تُنطق |
| 90 | `settings_translate_needs_spanish` | Arabic to English only. Set Dictation language to العربية to use it | من العربية إلى الإنجليزية فقط. اضبط لغة الإملاء على «العربية» لاستخدام هذه الميزة |
| 91 | `settings_clean` | Clean up what I say | تنقيح ما أقوله |
| 92 | `settings_clean_detail` | Drops ums, repeats and corrected words | يحذف كلمات التردد والحشو والتكرارات والكلمات المُستدرَكة |
| 93 | `settings_clean_unavailable` | Available for English | متاح للإنجليزية فقط |
| 94 | `dictation_vocabulary` | Custom vocabulary | المفردات المخصصة |
| 95 | `dictation_vocabulary_detail` | Spell names and terms your way | اكتب الأسماء والمصطلحات بطريقتك |
| 96 | `dictation_vocabulary_hint` | One name or term per line | اسم أو مصطلح واحد في كل سطر |
| 97 | `settings_keyboard_layout` | Keyboard layout | تخطيط لوحة المفاتيح |
| 98 | `settings_layout_follows` | Follows dictation · %1$s | يتبع الإملاء · %1$s |
| 99 | `settings_layout_automatic_detail` | Follows your dictation language | يتبع لغة الإملاء لديك |
| 100 | `settings_keyboard_height` | Height | الارتفاع |
| 101 | `keyboard_height_extra_short` | Extra short | قصير جدًا |
| 102 | `keyboard_height_short` | Short | قصير |
| 103 | `keyboard_height_mid_short` | Mid-short | دون المتوسط |
| 104 | `keyboard_height_normal` | Normal | عادي |
| 105 | `keyboard_height_mid_tall` | Mid-tall | فوق المتوسط |
| 106 | `keyboard_height_tall` | Tall | طويل |
| 107 | `keyboard_height_extra_tall` | Extra tall | طويل جدًا |
| 108 | `settings_autocorrect` | Autocorrect | التصحيح التلقائي |
| 109 | `settings_autocorrect_detail` | Fixes typos when you press space | يصحح الأخطاء المطبعية عند الضغط على مفتاح المسافة |
| 110 | `settings_spatial` | Spatial autocorrect | التصحيح التلقائي المكاني |
| 111 | `settings_spatial_detail` | Uses where you tap to fix typos | يستخدم مكان نقرك لتصحيح الأخطاء المطبعية |
| 112 | `settings_swipe` | Swipe typing | الكتابة بالسحب |
| 113 | `settings_swipe_detail` | Slide across a word’s letters to type it | اسحب إصبعك عبر أحرف الكلمة لكتابتها |
| 114 | `settings_swear_words` | Suggest swear words | اقتراح الشتائم |
| 115 | `settings_swear_words_detail` | Slurs are never suggested | لا تُقترح الألفاظ العنصرية أو المهينة أبدًا |
| 116 | `settings_personal_dictionary` | Personal dictionary | القاموس الشخصي |
| 117 | `settings_personal_dictionary_detail` | Words autocorrect keeps and suggests | الكلمات التي يحتفظ بها التصحيح التلقائي ويقترحها |
| 118 | `settings_popups` | Key pop-ups | انبثاق المفاتيح |
| 119 | `settings_popups_detail` | Shows the letter above your finger | يعرض الحرف فوق إصبعك |
| 120 | `settings_haptics` | Haptics | الاهتزاز اللمسي |
| 121 | `settings_haptics_detail` | A light tap as you press Hex’s keys | اهتزازة خفيفة عند الضغط على مفاتيح Hex |
| 122 | `settings_test_keyboard` | Test keyboard… | اختبار لوحة المفاتيح… |
| 123 | `settings_privacy_line` | Your voice and words stay on this phone | يبقى صوتك وكلماتك على هذا الهاتف |
| 124 | `settings_privacy_detail` | Hex turns speech into text on this phone and never uploads your voice or what you type with its keyboard. It keeps no keystrokes or transcripts. | يحوّل Hex الكلام إلى نص على هذا الهاتف ولا يرفع صوتك أو ما تكتبه بلوحة مفاتيحه إلى أي مكان، ولا يحتفظ بأي ضغطات مفاتيح أو نصوص. |
| 125 | `settings_privacy_labs` | Some labs keep something on this phone, only once you turn them on, and never send it: | تحتفظ بعض الميزات التجريبية في المختبرات ببيانات على هذا الهاتف بعد تفعيلها فقط، ولا ترسلها أبدًا: |
| 126 | `settings_privacy_lab_fixes` | The word pairs you corrected after dictating. Delete what Hex learned in Labs removes them. | أزواج الكلمات التي صحّحتها بعد الإملاء. يمكن إزالتها عبر «حذف ما تعلّمه Hex» في المختبرات. |
| 127 | `settings_privacy_lab_touch` | An average of where you tap each key. Delete what Hex learned in Labs removes it. | متوسط موضع نقرك على كل مفتاح. يمكن إزالته عبر «حذف ما تعلّمه Hex» في المختبرات. |
| 128 | `settings_privacy_lab_fast_taps` | One number for how much looser fast taps are read, tuned from the autocorrections you undo and the fixes you pick. Turning it off, or Delete what Hex learned in Labs, resets it. | رقم واحد لمقدار التسامح في قراءة النقرات السريعة، يُضبط من التصحيحات التلقائية التي تتراجع عنها والتصحيحات التي تختارها. يؤدي إيقاف الميزة، أو «حذف ما تعلّمه Hex» في المختبرات، إلى إعادة ضبطه. |
| 129 | `settings_privacy_lab_model` | Only how long your recent dictations took to transcribe against how long you spoke, and a few counts, never words or audio. Turning it off deletes them. | فقط المدة التي استغرقتها إملاءاتك الأخيرة في التحويل إلى نص مقارنة بمدة تحدثك، وبعض الإحصاءات الرقمية، دون حفظ أي كلمات أو صوت أبدًا. يؤدي إيقاف الميزة إلى حذفها. |
| 130 | `settings_privacy_lab_clipboard` | Reads what you copy and keeps the last 20 texts, each for an hour unless you pin it, skipping text an app marks as sensitive and anything copied while a password field is open. Turning it off deletes them. | يقرأ ما تنسخه ويحتفظ بآخر 20 نصًا، لمدة ساعة لكل نص ما لم تثبّته، مع تجاهل النص الذي يحدده أي تطبيق على أنه حساس وأي شيء يُنسخ أثناء فتح حقل كلمة مرور. يؤدي إيقاف الميزة إلى حذفها. |
| 131 | `settings_privacy_lab_words` | The words from a file you choose to import. Turning it off stops the suggestions; Remove imported words deletes them. | الكلمات من ملف تختار استيراده. يؤدي إيقافه إلى إيقاف الاقتراحات؛ ويؤدي «إزالة الكلمات المستوردة» إلى حذفها. |
| 132 | `settings_privacy_lab_learned` | Words you keep as typed, added to Android’s personal dictionary, which other keyboards can read too. Remove them there, or tap the line Hex shows when it adds one; uninstalling Hex leaves them. | الكلمات التي تُبقيها كما كتبتها، وتُضاف إلى القاموس الشخصي في Android، الذي يمكن للوحات المفاتيح الأخرى قراءته أيضًا. أزلها من هناك، أو انقر على الشريط الذي يعرضه Hex عند إضافة كلمة؛ إلغاء تثبيت Hex لا يحذفها. |
| 133 | `settings_privacy_speech_recognizer` | Speech recognizer for apps, in Labs, dictates on this phone when an app asks Android’s speech recognizer for Hex, and gives the text to that app, which handles it under its own policy. Hex keeps no recording or copy. | ميزة «التعرّف على الكلام للتطبيقات» في المختبرات تُملي على هذا الهاتف عندما يطلب تطبيق من محرّك التعرّف على الكلام في Android استخدام Hex، وتسلّم النص لذلك التطبيق ليتعامل معه وفق سياسته الخاصة. لا يحتفظ Hex بأي تسجيل أو نسخة. |
| 134 | `settings_privacy_speech_requests` | Answer apps’ speech requests, in Labs, dictates on this phone when an app or another keyboard asks for voice input and gives the text to that app, which handles it under its own policy. Hex keeps no recording or copy. | ميزة «الاستجابة لطلبات الكلام من التطبيقات» في المختبرات تُملي على هذا الهاتف عندما يطلب تطبيق أو لوحة مفاتيح أخرى إدخالًا صوتيًا، وتسلّم النص لذلك التطبيق ليتعامل معه وفق سياسته الخاصة. لا يحتفظ Hex بأي تسجيل أو نسخة. |
| 135 | `settings_privacy_feedback` | Feedback leaves the phone only when you tap Send in Send feedback: then your message, the pictures you keep, your email if you add one and details about Hex and this phone go to Anomaly’s feedback inbox (Bellhop). Your dictations, recordings, vocabulary and corrections are never included. | تغادر الملاحظات الهاتف فقط عند النقر على «إرسال» في «إرسال ملاحظات»: عندئذ تُرسل رسالتك، والصور التي تُبقيها، وبريدك الإلكتروني إذا أضفته، وتفاصيل عن Hex وهذا الهاتف إلى صندوق ملاحظات Anomaly (Bellhop). لا تُضمَّن إملاءاتك وتسجيلاتك ومفرداتك وتصحيحاتك أبدًا. |
| 136 | `settings_privacy_updates` |  |  |
| 137 | `settings_privacy_policy` | Privacy policy | سياسة الخصوصية |
| 138 | `settings_licences` | Open-source licences | تراخيص المصادر المفتوحة |
| 139 | `settings_labs` | Labs | المختبرات |
| 140 | `labs_dictation` | Dictation | الإملاء |
| 141 | `fast_english` | Faster English dictation | إملاء إنجليزي أسرع |
| 142 | `fast_english_detail` | Several times faster after a one-time %1$d MB download. Other languages are unchanged. | أسرع بعدة أضعاف بعد تنزيل لمرة واحدة بحجم %1$d ميجابايت. اللغات الأخرى دون تغيير. |
| 143 | `fast_english_download` | Download %1$d MB | تنزيل %1$d ميجابايت |
| 144 | `fast_english_loading` | Downloading %1$d MB · %2$d%% | جارٍ تنزيل %1$d ميجابايت · %2$d%% |
| 145 | `fast_english_ready` | Ready · %1$d MB | جاهز · %1$d ميجابايت |
| 146 | `fast_english_delete` | Delete download | حذف التنزيل |
| 147 | `fast_english_stopped` | Download stopped | توقف التنزيل |
| 148 | `fast_english_no_connection` | No connection | لا يوجد اتصال |
| 149 | `fast_english_no_space` | Not enough storage | المساحة غير كافية |
| 150 | `fast_english_in_use` | English uses faster dictation (Labs). | تستخدم الإنجليزية الإملاء الأسرع (المختبرات). |
| 151 | `fast_english_waiting_wifi` | %1$d MB. Starts by itself on Wi-Fi. | %1$d ميجابايت. يبدأ تلقائيًا عبر Wi-Fi. |
| 152 | `fast_english_chosen` | English uses faster dictation, chosen for this phone. | تستخدم الإنجليزية الإملاء الأسرع (تم اختياره تلقائيًا لهذا الهاتف). |
| 153 | `fast_english_chosen_waiting` | Faster English dictation chosen for this phone: %1$d MB, starts by itself on Wi-Fi. | تم اختيار الإملاء الإنجليزي الأسرع لهذا الهاتف: %1$d ميجابايت، يبدأ تلقائيًا عبر Wi-Fi. |
| 154 | `fast_english_chosen_loading` | Faster English dictation chosen for this phone: downloading %1$d MB · %2$d%% | تم اختيار الإملاء الإنجليزي الأسرع لهذا الهاتف: جارٍ تنزيل %1$d ميجابايت · %2$d%% |
| 155 | `fast_english_chosen_problem` | Faster English dictation chosen for this phone: %1$s | تم اختيار الإملاء الإنجليزي الأسرع لهذا الهاتف: %1$s |
| 156 | `pick_model` | Pick the English model for this phone | اختيار النموذج الإنجليزي لهذا الهاتف |
| 157 | `pick_model_detail` | If English dictation is slow here, Hex downloads its faster English model (%1$d MB) on Wi-Fi and uses it. | إذا كان الإملاء الإنجليزي بطيئًا هنا، ينزّل Hex نموذجه الإنجليزي الأسرع (%1$d ميجابايت) عبر Wi-Fi ويستخدمه. |
| 158 | `listen_for_language` | Automatic listens for the language | تعرّف الوضع «تلقائي» على اللغة |
| 159 | `listen_for_language_detail` | Dictates in the language you speak, out of your keyboard’s and phone’s languages. | يملي باللغة التي تتحدث بها، من ضمن لغات لوحة المفاتيح والهاتف. |
| 160 | `learn_fixes` | Learn from my fixes | التعلّم من تصحيحاتي |
| 161 | `learn_fixes_detail` | Learns from words you correct right after dictating. Stays on this phone; only word pairs, counts and when you last made each fix are kept. | يتعلّم من الكلمات التي تصحّحها فور الإملاء. يبقى على هذا الهاتف؛ ولا تُحفظ سوى أزواج الكلمات وعدد مرات تكرارها ووقت آخر تصحيح لكل منها. |
| 162 | `learn_fixes_count` | Corrected %1$d times | عدد التصحيحات: %1$d |
| 163 | `learn_fixes_empty` | Nothing learned yet. Fix the same word twice and Hex remembers it. | لم يتعلّم Hex شيئًا بعد. صحّح الكلمة نفسها مرتين وسيتذكرها. |
| 164 | `learn_fixes_delete` | Delete what Hex learned | حذف ما تعلّمه Hex |
| 165 | `learn_fixes_delete_confirm` | Delete everything Hex learned? | حذف كل ما تعلّمه Hex؟ |
| 166 | `learn_fixes_delete_action` | Delete | حذف |
| 167 | `learn_fixes_cancel` | Cancel | إلغاء |
| 168 | `labs_output` | Output | النص الناتج |
| 169 | `labs_keyboard` | Keyboard | لوحة المفاتيح |
| 170 | `emoji_suggestions` | Emoji suggestions | اقتراحات الرموز التعبيرية |
| 171 | `emoji_suggestions_detail` | Show an emoji for the English word you type, such as 😊 for “smile” | إظهار رمز تعبيري للكلمة الإنجليزية التي تكتبها، مثل 😊 لكلمة «smile» |
| 172 | `signature` | Signature | التوقيع |
| 173 | `signature_detail` | Add a line to the end of each dictation, such as “Sent from Hex” | إضافة سطر إلى نهاية كل إملاء، مثل «Sent from Hex» |
| 174 | `signature_one_line` | Use one line | استخدم سطرًا واحدًا |
| 175 | `signature_too_long` | Use 200 characters or fewer | استخدم 200 حرف أو أقل |
| 176 | `signature_same_line` | Put it on the same line | وضعه على السطر نفسه |
| 177 | `letter_symbols` | Symbols on letter keys | رموز على مفاتيح الأحرف |
| 178 | `letter_symbols_detail` | Hold a letter to type a symbol, like m for ? | اضغط مطولًا على حرف لكتابة رمز، مثل m لكتابة ? |
| 179 | `number_row` | Number row | صف الأرقام |
| 180 | `number_row_detail` | Shows 1–0 above the letters | يعرض 1–0 فوق الأحرف |
| 181 | `local_currency` | Local currency | العملة المحلية |
| 182 | `local_currency_detail` | Uses your region’s currency on the ?123 page and d’s held symbol instead of $ | يستخدم عملة منطقتك في صفحة ?123 ورمز الضغط المطوّل على حرف d بدلًا من $ |
| 183 | `keyboard_tools` | Keyboard tools | أدوات لوحة المفاتيح |
| 184 | `keyboard_tools_detail` | Emoji, paste, settings and undo in the suggestion strip | الرموز التعبيرية واللصق والإعدادات والتراجع في شريط الاقتراحات |
| 185 | `tools_between_words` | Keyboard tools between words | أدوات لوحة المفاتيح بين الكلمات |
| 186 | `tools_between_words_detail` | With Keyboard tools on, the tools show after a sentence ends instead of words to start the next one, and a key at the start of the strip swaps the next words for the tools. Typing brings the words back. | عند تفعيل «أدوات لوحة المفاتيح»، تظهر الأدوات بعد انتهاء الجملة بدلًا من اقتراحات بداية الجملة التالية، ويتيح مفتاح في بداية الشريط التبديل بين الاقتراحات والأدوات. وتعود الاقتراحات تلقائيًا عند الكتابة. |
| 187 | `smart_quotes` | Smart quotes | علامات الاقتباس الذكية |
| 188 | `smart_quotes_detail` | Types ’ ‘ “ ” for \' and \" | يكتب ’ ‘ “ ” بدلًا من \' و\" |
| 189 | `swipe_delete_letters` | Delete swiped words letter by letter | حذف كلمات السحب حرفًا بحرف |
| 190 | `swipe_delete_letters_detail` | Delete after a swipe removes one letter, not the word | مفتاح الحذف بعد الكتابة بالسحب يزيل حرفًا واحدًا بدلًا من الكلمة كاملة |
| 191 | `hold_space` | Hold space | الضغط المطول على المسافة |
| 192 | `hold_space_detail` | What holding the space bar still does, then slide to move the cursor as before | ما يفعله الضغط المطوّل الثابت على مفتاح المسافة، مع بقاء السحب لتحريك المؤشر كما كان |
| 193 | `hold_space_languages` | Change language | تغيير اللغة |
| 194 | `hold_space_languages_detail` | The dictation language list opens as you hold, as before | تُفتح قائمة لغات الإملاء أثناء الضغط المطول، كما كان |
| 195 | `hold_space_cursor_choice` | Move the cursor | تحريك المؤشر |
| 196 | `hold_space_cursor_detail_choice` | The key is a trackpad while you hold it. Change language from the Hex menu | يصبح المفتاح لوحة تتبع أثناء الضغط المطول. غيّر اللغة من قائمة Hex |
| 197 | `hold_space_dictation` | Dictate | الإملاء |
| 198 | `hold_space_dictation_detail` | Hex listens while you hold the key and writes when you lift | يستمع Hex أثناء ضغطك على المفتاح ويكتب عند رفع إصبعك |
| 199 | `hold_delay` | Hold delay | مدة الضغط المطوّل |
| 200 | `hold_delay_detail` | How long to hold a key before its accents and symbols, or the space bar’s hold, kick in | مدة الضغط المطوّل على مفتاح قبل ظهور أحرفه البديلة ورموزه، أو تفعيل الضغط المطوّل على مفتاح المسافة |
| 201 | `hold_delay_very_short` | Very short | قصير جدًا |
| 202 | `hold_delay_short` | Short | قصير |
| 203 | `hold_delay_default` | Default | افتراضي |
| 204 | `hold_delay_long` | Long | طويل |
| 205 | `hold_delay_custom` | Custom | مخصص |
| 206 | `hold_delay_millis` | %d ms | %d مللي ثانية |
| 207 | `emoji_search` | Emoji search | البحث عن الرموز التعبيرية |
| 208 | `emoji_search_detail` | Adds a search bar to the emoji panel: type an English word, like “laugh”, to find one | يضيف شريط بحث إلى لوحة الرموز التعبيرية: اكتب كلمة إنجليزية، مثل «laugh»، للعثور على رمز |
| 209 | `emoji_favourites` | Emoji favourites | الرموز التعبيرية المفضلة |
| 210 | `emoji_favourites_detail` | A row above the emoji picker: the emoji you pin first, then the ones you use most. Hold an emoji in the row to pin it or unpin it | صف فوق لوحة الرموز التعبيرية: الرموز التي تثبّتها أولًا، ثم الأكثر استخدامًا. اضغط مطولًا على رمز في الصف لتثبيته أو إلغاء تثبيته |
| 211 | `emoji_favourites_hold_pin` | %1$s, hold to pin | %1$s، اضغط مطولًا للتثبيت |
| 212 | `emoji_favourites_hold_unpin` | %1$s, favourite, hold to unpin | %1$s، مفضل، اضغط مطولًا لإلغاء التثبيت |
| 213 | `imported_words` | SwiftKey words | كلمات SwiftKey |
| 214 | `imported_words_detail` | Suggests the words SwiftKey learned from you, from its export. Stays on this phone. | يقترح الكلمات التي تعلّمها SwiftKey منك عبر ملف التصدير الخاص به. تبقى على هذا الهاتف. |
| 215 | `imported_words_import` | Import words… | استيراد الكلمات… |
| 216 | `imported_words_import_detail` | The ZIP from SwiftKey’s data portal (View data › Export all), or a plain list of words | ملف ZIP من بوابة بيانات SwiftKey (عرض البيانات › تصدير الكل)، أو قائمة كلمات عادية |
| 217 | `imported_words_none` | No words found in this file | لم يُعثر على كلمات في هذا الملف |
| 218 | `imported_words_remove` | Remove imported words | إزالة الكلمات المستوردة |
| 219 | `imported_words_remove_confirm` | Remove imported words? | إزالة الكلمات المستوردة؟ |
| 220 | `imported_words_remove_action` | Remove | إزالة |
| 221 | `imported_words_added` [one] | Added %s new word. | تمت إضافة كلمة جديدة واحدة (%s). |
| 222 | `imported_words_added` [other] | Added %s new words. | تمت إضافة %s كلمة جديدة. |
| 223 | `imported_words_added` [zero] | — (other: Added %s new words.) | تمت إضافة %s كلمة جديدة. |
| 224 | `imported_words_added` [two] | — (other: Added %s new words.) | تمت إضافة كلمتين جديدتين (%s). |
| 225 | `imported_words_added` [few] | — (other: Added %s new words.) | تمت إضافة %s كلمات جديدة. |
| 226 | `imported_words_added` [many] | — (other: Added %s new words.) | تمت إضافة %s كلمة جديدة. |
| 227 | `imported_words_already` [one] | %s was already here. | كلمة واحدة (%s) موجودة مسبقًا. |
| 228 | `imported_words_already` [other] | %s were already here. | %s كلمة موجودة مسبقًا. |
| 229 | `imported_words_already` [zero] | — (other: %s were already here.) | %s كلمة موجودة مسبقًا. |
| 230 | `imported_words_already` [two] | — (other: %s were already here.) | كلمتان (%s) موجودتان مسبقًا. |
| 231 | `imported_words_already` [few] | — (other: %s were already here.) | %s كلمات موجودة مسبقًا. |
| 232 | `imported_words_already` [many] | — (other: %s were already here.) | %s كلمة موجودة مسبقًا. |
| 233 | `imported_words_full` [one] | %s left out: the list is full. | تم استبعاد كلمة واحدة (%s): القائمة ممتلئة. |
| 234 | `imported_words_full` [other] | %s left out: the list is full. | تم استبعاد %s كلمة: القائمة ممتلئة. |
| 235 | `imported_words_full` [zero] | — (other: %s left out: the list is full.) | تم استبعاد %s كلمة: القائمة ممتلئة. |
| 236 | `imported_words_full` [two] | — (other: %s left out: the list is full.) | تم استبعاد كلمتين (%s): القائمة ممتلئة. |
| 237 | `imported_words_full` [few] | — (other: %s left out: the list is full.) | تم استبعاد %s كلمات: القائمة ممتلئة. |
| 238 | `imported_words_full` [many] | — (other: %s left out: the list is full.) | تم استبعاد %s كلمة: القائمة ممتلئة. |
| 239 | `imported_words_kept` [one] | %s word imported | تم استيراد كلمة واحدة (%s) |
| 240 | `imported_words_kept` [other] | %s words imported | تم استيراد %s كلمة |
| 241 | `imported_words_kept` [zero] | — (other: %s words imported) | تم استيراد %s كلمة |
| 242 | `imported_words_kept` [two] | — (other: %s words imported) | تم استيراد كلمتين (%s) |
| 243 | `imported_words_kept` [few] | — (other: %s words imported) | تم استيراد %s كلمات |
| 244 | `imported_words_kept` [many] | — (other: %s words imported) | تم استيراد %s كلمة |
| 245 | `delete_words` | Delete words when held | حذف الكلمات عند الضغط المطول |
| 246 | `delete_words_detail` | A held Delete removes whole words, faster the longer you hold it | الضغط المطوّل على مفتاح الحذف (Delete) يزيل كلمات كاملة، وتزداد السرعة كلما طال الضغط |
| 247 | `delete_words_delay` | Initial delay | التأخير الأولي |
| 248 | `delete_words_delay_ms` | %1$d ms | %1$d مللي ثانية |
| 249 | `delete_words_speedup` | Acceleration | التسارع |
| 250 | `delete_words_speedup_percent` | %1$d%% | %1$d%% |
| 251 | `marks_take_fix_space` | Punctuation after autocorrect | الترقيم بعد التصحيح التلقائي |
| 252 | `marks_take_fix_space_detail` | A period or comma right after an autocorrection goes against the word | توضع النقطة أو الفاصلة مباشرة بعد التصحيح التلقائي ملاصقةً للكلمة |
| 253 | `marks_keep_space` | Space after punctuation | مسافة بعد الترقيم |
| 254 | `marks_keep_space_detail` | A comma or period right after a picked word goes against it with a space after it | توضع الفاصلة أو النقطة مباشرة بعد الكلمة المختارة ملاصقةً لها مع مسافة بعدها |
| 255 | `hold_click` | Click when a hold opens | نقرة عند ظهور خيارات الضغط المطوّل |
| 256 | `hold_click_detail` | With Haptics on, a held key clicks as its symbols or accents appear | عند تفعيل الاهتزاز اللمسي، يصدر المفتاح المضغوط مطولًا نقرة عند ظهور رموزه أو أحرفه البديلة |
| 257 | `slide_ticks` | Tick while sliding | نبضة أثناء السحب |
| 258 | `slide_ticks_detail` | With Haptics on, sliding on the space bar ticks for each character the cursor moves, and sliding from Delete for each word selected | عند تفعيل الاهتزاز اللمسي، يصدر السحب على مفتاح المسافة نبضة لكل حرف يتحركه المؤشر، والسحب من مفتاح الحذف (Delete) لكل كلمة يتم تحديدها |
| 259 | `closing_quote_takes_space` | Closing quotes take the space | إلصاق علامة الاقتباس الختامية بالكلمة |
| 260 | `closing_quote_takes_space_detail` | A closing quote typed while a quote is open goes against the word before it | علامة الاقتباس الختامية التي تُكتب أثناء فتح اقتباس تلتصق بالكلمة التي قبلها |
| 261 | `swiftkey_layout` | SwiftKey layout | تخطيط SwiftKey |
| 262 | `swiftkey_layout_detail` | SwiftKey\'s held symbols, bottom row and symbol pages; hold comma to talk | رموز الضغط المطوّل في SwiftKey، والصف السفلي، وصفحات الرموز؛ اضغط مطولًا على الفاصلة للتحدث |
| 263 | `compact_german` | Compact German layout | تخطيط ألماني مدمج |
| 264 | `compact_german_detail` | German QWERTZ without the ü, ö and ä keys; hold a, o or u for them | QWERTZ ألماني بدون مفاتيح ü وö وä؛ اضغط مطولًا على a أو o أو u لكتابتها |
| 265 | `hungarian_qwerty` | Hungarian QWERTY layout | تخطيط QWERTY هنغاري |
| 266 | `hungarian_qwerty_detail` | Hungarian on QWERTY instead of QWERTZ, the same held accents | الهنغارية على QWERTY بدلًا من QWERTZ، مع الأحرف المشكّلة نفسها عند الضغط المطوّل |
| 267 | `arabic_layout` | Arabic layout | التخطيط العربي |
| 268 | `arabic_layout_detail` | Adds العربية to Keyboard › Keyboard layout, with Apple\'s Arabic keys; letters type as tapped (no typing model yet) | يضيف العربية إلى لوحة المفاتيح › تخطيط لوحة المفاتيح، مع مفاتيح Apple العربية؛ تُكتب الأحرف مباشرة كما تضغط عليها (لا يوجد نموذج كتابة بعد) |
| 269 | `korean_layout` | Korean layout | التخطيط الكوري |
| 270 | `korean_layout_detail` | Adds 한국어 to Keyboard › Keyboard layout, with the 두벌식 keys; jamo join into syllables as you type (no typing model yet) | يضيف 한국어 إلى لوحة المفاتيح › تخطيط لوحة المفاتيح، مع مفاتيح 두벌식؛ تندمج أحرف «جامو» لتكوين مقاطع أثناء الكتابة (لا يوجد نموذج كتابة بعد) |
| 271 | `learn_words` | Learn new words | تعلّم كلمات جديدة |
| 272 | `learn_words_detail` | A word you keep as typed, when no dictionary knows it, joins your personal dictionary | الكلمة التي تُبقيها كما كتبتها، عندما لا يعرفها أي قاموس، تُضاف إلى قاموسك الشخصي |
| 273 | `fast_taps` | Looser fast taps | نقرات سريعة أكثر تسامحًا |
| 274 | `fast_taps_detail` | Reads quick taps with more room around each key. Tunes itself from the autocorrections you undo and the fixes you pick, on this phone. | يقرأ النقرات السريعة بمساحة أكبر حول كل مفتاح. يضبط نفسه من التصحيحات التلقائية التي تتراجع عنها والتصحيحات التي تختارها، على هذا الهاتف. |
| 275 | `letter_spaces` | Letters over the space bar as spaces | اعتبار الأحرف فوق المسافة مسافات |
| 276 | `letter_spaces_detail` | A letter tapped just above the space bar can be the space you missed, even several times in one word | يمكن اعتبار الحرف المضغوط فوق مفتاح المسافة مباشرةً مسافةً فاتتك، حتى لو تكرر ذلك عدة مرات في الكلمة نفسها |
| 277 | `shifted_words` | Whole word one key off | كلمة كاملة بإزاحة مفتاح واحد |
| 278 | `shifted_words_detail` | A word typed with your whole hand one key to the side can still be read as the word you meant | إذا كتبت كلمةً كاملةً ويدك مزاحة بمقدار مفتاح واحد إلى الجانب، يظل بإمكان Hex التعرّف على الكلمة التي قصدتها |
| 279 | `adaptive_touch` | Adaptive touch | اللمس التكيفي |
| 280 | `adaptive_touch_detail` | Learns where you tap each key. Stays on this phone and keeps averages, never what you type. | يتعلّم مواضع نقرك على كل مفتاح. تبقى البيانات على هذا الهاتف كمتوسطات فقط، ولا يحتفظ بما تكتبه أبدًا. |
| 281 | `adaptive_touch_learning` | Learning: %1$d of %2$d taps | التعلّم: %1$d من %2$d نقرة |
| 282 | `adaptive_touch_active` | Active, using your own key centres | نشط، ويعتمد على مراكز نقرك للمفاتيح |
| 283 | `adaptive_touch_reset` | Reset touch learning | إعادة ضبط تعلّم اللمس |
| 284 | `adaptive_touch_reset_confirm` | Reset touch learning? | إعادة ضبط تعلّم اللمس؟ |
| 285 | `adaptive_touch_reset_action` | Reset | إعادة ضبط |
| 286 | `clipboard_history` | Clipboard history | سجل الحافظة |
| 287 | `clipboard_history_detail` | Reads what you copy and keeps the last 20 texts on this phone, each for an hour unless you pin it. Skips text an app marks as sensitive. Turning it off deletes them. | يقرأ ما تنسخه ويحتفظ بآخر 20 نصًا على هذا الهاتف، لمدة ساعة لكل نص ما لم تثبّته. يتجاهل النص الذي يحدده أي تطبيق على أنه حساس. يؤدي إيقاف الميزة إلى حذفها. |
| 288 | `offer_copied` | Offer what I just copied | اقتراح ما نسخته للتو |
| 289 | `offer_copied_detail` | With Clipboard history and Keyboard tools on, a text copied in the last 2 minutes shows once in the strip of an empty field. Tap it to type it, or ✕ to hide it. | عند تفعيل «سجل الحافظة» و«أدوات لوحة المفاتيح»، يظهر النص المنسوخ خلال آخر دقيقتين مرة واحدة في شريط الحقل الفارغ. انقر عليه لإدراجه، أو ✕ لإخفائه. |
| 290 | `clipboard_keys` | Clipboard keys | مفاتيح الحافظة |
| 291 | `clipboard_keys_detail` | Copy, paste and clipboard icons beside the Hex key. Copy takes the selected text, or the whole field when nothing is selected. Clipboard shows with Clipboard history on. Never in password fields. | أيقونات النسخ واللصق والحافظة بجوار مفتاح Hex. ينسخ زر النسخ النص المحدد، أو الحقل كاملًا عند عدم تحديد شيء. تظهر الحافظة عند تفعيل «سجل الحافظة»، ولا تظهر أبدًا في حقول كلمات المرور. |
| 292 | `password_manager_suggestions` | Password manager suggestions | اقتراحات مدير كلمات المرور |
| 293 | `password_manager_suggestions_detail` | Show logins, codes and cards from your autofill service in the suggestion strip | إظهار بيانات تسجيل الدخول والرموز والبطاقات من خدمة الملء التلقائي في شريط الاقتراحات |
| 294 | `voice_only_mode` | Voice-only mode | وضع الصوت فقط |
| 295 | `voice_only_detail` | Lets you switch to Hex just to dictate from another keyboard, such as Gboard, then switches back. Pick Voice only in Android’s keyboard switcher; if it isn’t listed, tick it under Hex in Android’s on-screen keyboard settings. | يتيح لك التبديل إلى Hex للإملاء فقط من لوحة مفاتيح أخرى، مثل Gboard، ثم العودة. اختر «الصوت فقط» في مبدّل لوحات المفاتيح في Android؛ وإذا لم يكن مدرجًا، ففعّله ضمن Hex في إعدادات لوحة المفاتيح على الشاشة في Android. |
| 296 | `speech_requests` | Answer apps’ speech requests | الاستجابة لطلبات الكلام من التطبيقات |
| 297 | `speech_requests_detail` | When another keyboard’s mic, such as SwiftKey’s, or an app asks Android for voice input, Hex listens and sends back the text. The first time, Android asks which app to use: choose Hex and Always. Gboard’s mic doesn’t ask Android, so it keeps Google’s voice typing: use Voice-only mode above instead. | عندما يطلب ميكروفون لوحة مفاتيح أخرى، مثل SwiftKey، أو تطبيق ما إدخالًا صوتيًا من Android، يستمع Hex ويعيد النص. في المرة الأولى، يسألك Android عن التطبيق الذي تريد استخدامه: اختر Hex ثم «دائمًا». ميكروفون Gboard لا يطلب ذلك من Android، فيبقى على الكتابة الصوتية من Google: استخدم «وضع الصوت فقط» أعلاه بدلًا من ذلك. |
| 298 | `voice_bar_from_menu` | Voice bar from the Hex menu | شريط الصوت من قائمة Hex |
| 299 | `voice_bar_from_menu_detail` | Adds Voice only to the Hex menu, which folds the keys into a small dictation bar in the same field | يضيف «الصوت فقط» إلى قائمة Hex، والذي يطوي المفاتيح إلى شريط إملاء صغير في الحقل نفسه |
| 300 | `voice_bar_first` | Open as the voice bar | الفتح كشريط صوت |
| 301 | `voice_bar_first_detail` | With Voice bar from the Hex menu on, the keyboard opens as the small dictation bar. Show keyboard brings the keys back until the keyboard closes. Password fields always get their keys. | عند تفعيل «شريط الصوت من قائمة Hex»، تُفتح لوحة المفاتيح كشريط إملاء صغير. يعيد زر «إظهار لوحة المفاتيح» المفاتيح إلى الظهور حتى إغلاقها. وتظهر لوحة المفاتيح كاملةً دائمًا في حقول كلمات المرور. |
| 302 | `hardware_keyboard` | Hardware keyboard | لوحة مفاتيح خارجية |
| 303 | `hardware_keyboard_detail` | With a Bluetooth or USB keyboard connected, keeps a strip with the mic and suggestions instead of hiding the keyboard, and corrects what you type on it | عند توصيل لوحة مفاتيح Bluetooth أو USB، يُبقي شريطًا يحتوي على الميكروفون والاقتراحات بدلًا من إخفاء لوحة المفاتيح، ويصحح ما تكتبه عليها |
| 304 | `hardware_shortcut` | Dictation shortcut | اختصار الإملاء |
| 305 | `hardware_shortcut_detail` | The keys that start and stop a dictation. Ctrl+Space is also Android\'s shortcut for switching keyboards, so pick another to keep that | المفاتيح التي تبدأ الإملاء وتوقفه. Ctrl+Space هو أيضًا اختصار Android لتبديل لوحات المفاتيح، لذا اختر اختصارًا آخر إن أردت الإبقاء عليه |
| 306 | `hardware_shortcut_ctrl_space` | Ctrl+Space | Ctrl+Space |
| 307 | `hardware_shortcut_ctrl_shift_space` | Ctrl+Shift+Space | Ctrl+Shift+Space |
| 308 | `hardware_shortcut_shift_space` | Shift+Space | Shift+Space |
| 309 | `hardware_shortcut_off` | None | بلا |
| 310 | `hardware_shortcut_hold` | Hold the shortcut to talk | اضغط مطولًا على الاختصار للتحدث |
| 311 | `hardware_shortcut_hold_detail` | Hold the shortcut while you speak and let go to put the text in. A quick press still starts hands-free dictation | اضغط مطولًا على الاختصار أثناء التحدث وارفع إصبعك لإدراج النص. الضغطة السريعة تبدأ الإملاء بدون استخدام اليدين |
| 312 | `hex_key_left` | Hex key on the left | مفتاح Hex على اليسار |
| 313 | `hex_key_left_detail` | Moves the Hex key you hold to talk to the left end of the suggestion strip | ينقل مفتاح Hex الذي تضغط عليه مطولًا للتحدث إلى الطرف الأيسر من شريط الاقتراحات |
| 314 | `volume_in_menu` | Volume in the Hex menu | مستوى الصوت في قائمة Hex |
| 315 | `volume_in_menu_detail` | Adds Volume to the Hex menu, which opens the phone’s volume controls | يضيف «مستوى الصوت» إلى قائمة Hex، الذي يفتح عناصر التحكم في مستوى صوت الهاتف |
| 316 | `recent_languages_first` | Recent languages first | اللغات الأخيرة أولًا |
| 317 | `recent_languages_first_detail` | Lists the languages you last picked in the Hex menu first, after Automatic | يعرض اللغات التي اخترتها مؤخرًا في قائمة Hex أولًا، بعد «تلقائي» |
| 318 | `silent_keys` | Silent keys | مفاتيح صامتة |
| 319 | `silent_keys_detail` | The keys make no click. Haptics and dictation sounds stay | لا تصدر المفاتيح صوت نقر. يبقى الاهتزاز اللمسي وأصوات الإملاء |
| 320 | `key_click_volume` | Key click volume | مستوى صوت نقر المفاتيح |
| 321 | `key_click_volume_detail` | Plays the key click at the level you set instead of the phone’s. Follows Touch sounds | يشغّل نقر المفاتيح بالمستوى الذي تحدده بدلًا من مستوى الهاتف. يتبع إعداد «أصوات اللمس» |
| 322 | `key_click_volume_percent` | %1$d%% | %1$d%% |
| 323 | `key_vibration` | Keypress vibration strength | قوة اهتزاز ضغطات المفاتيح |
| 324 | `key_vibration_detail` | Vibrates keypresses at the strength you set instead of the phone’s. Follows Haptics and touch feedback | يهتز مع ضغطات المفاتيح بالقوة التي تحددها بدلًا من قوة الهاتف. يتبع إعداد الاهتزاز والاستجابة اللمسية |
| 325 | `key_vibration_unsupported` | This phone can’t change vibration strength, so keys keep the default tap | لا يستطيع هذا الهاتف تغيير قوة الاهتزاز، لذا تحتفظ المفاتيح بالاهتزاز الافتراضي |
| 326 | `key_vibration_percent` | %1$d%% | %1$d%% |
| 327 | `custom_height` | Custom height | ارتفاع مخصص |
| 328 | `custom_height_detail` | Sets the keys’ height in 1% steps instead of Height’s steps, to match another keyboard exactly | يضبط ارتفاع المفاتيح بخطوات 1% بدلًا من خطوات «الارتفاع»، لمطابقة لوحة مفاتيح أخرى بدقة |
| 329 | `custom_height_percent` | %1$d%% | %1$d%% |
| 330 | `key_colors` | Key colors | ألوان المفاتيح |
| 331 | `key_color` | Color | اللون |
| 332 | `key_color_black` | Black | أسود |
| 333 | `key_color_white` | White | أبيض |
| 334 | `key_color_navy` | Navy | كحلي |
| 335 | `key_color_forest` | Forest | أخضر غابي |
| 336 | `key_color_ember` | Ember | جمري |
| 337 | `key_color_burgundy` | Burgundy | عنابي |
| 338 | `test_keyboard_on_home` | Test keyboard on Home | اختبار لوحة المفاتيح في الرئيسية |
| 339 | `test_keyboard_on_home_detail` | Puts the Test keyboard field on Home instead of the Keyboard page | يضع حقل «اختبار لوحة المفاتيح» في الرئيسية بدلًا من صفحة لوحة المفاتيح |
| 340 | `words_open_label` | Add to Hex | إضافة إلى Hex |
| 341 | `words_replacements` | Word replacements | استبدال الكلمات |
| 342 | `words_replacements_none` | Words Hex hears, and what to write instead | الكلمات التي يسمعها Hex، وما يُكتب بدلًا منها |
| 343 | `words_replacements_intro` | Hex writes these instead of the words it hears, matching whole words, up to 8. Yours win over fixes Hex learned. | يكتب Hex هذه الكلمات بدلًا مما يسمعه، بمطابقة كلمات كاملة (حتى 8 كلمات). وتكون الأولوية لقواعدك على التصحيحات التي تعلّمها Hex. |
| 344 | `words_heard_hint` | Words Hex hears | الكلمات التي يسمعها Hex |
| 345 | `words_write_hint` | What to write | ما يُكتب |
| 346 | `words_add` | Add | إضافة |
| 347 | `words_remove` | Remove | إزالة |
| 348 | `words_problem_no_letters` | The words Hex hears need a letter or digit. | تحتاج الكلمات التي يسمعها Hex إلى حرف أو رقم. |
| 349 | `words_problem_hidden` | This has a hidden character in it. | يحتوي هذا النص على حرف مخفي. |
| 350 | `words_problem_too_long` | Too long: up to 128 characters heard and 1,000 written. | طويل جدًا: حتى 128 حرفًا مسموعًا و1,000 حرف مكتوب. |
| 351 | `words_problem_too_many_words` | Up to 8 words heard. | حتى 8 كلمات مسموعة. |
| 352 | `words_problem_blank` | Write something. Removing words isn’t supported yet. | اكتب نصًا. حذف الكلمات بالاستبدال غير مدعوم بعد. |
| 353 | `words_problem_duplicate` | You already replace these words. | أنت تستبدل هذه الكلمات بالفعل. |
| 354 | `words_problem_full` | The list holds 1,000 replacements. | تستوعب القائمة 1,000 استبدال. |
| 355 | `words_file` | Words file | ملف الكلمات |
| 356 | `words_file_detail` | Open, share or save your words | افتح كلماتك أو شاركها أو احفظها |
| 357 | `words_open` | Open a words file… | فتح ملف كلمات… |
| 358 | `words_open_detail` | Check what a .hexwords file adds before anything changes | تحقق مما يضيفه ملف .hexwords قبل تغيير أي شيء |
| 359 | `words_export` | Export | تصدير |
| 360 | `words_include_learned` | Include fixes Hex learned | تضمين التصحيحات التي تعلّمها Hex |
| 361 | `words_include_learned_detail` | Adds the learned fixes in use, marked as learned | يضيف التصحيحات المتعلَّمة قيد الاستخدام، مع تمييزها بأنها متعلَّمة تلقائيًا |
| 362 | `words_share` | Share… | مشاركة… |
| 363 | `words_save` | Save to… | حفظ في… |
| 364 | `words_export_detail` | Exports your Custom vocabulary terms and Word replacements as hex-words.hexwords, which Hex on a Mac, a PC, an iPhone or an Android phone can open. | يصدّر مصطلحات «المفردات المخصصة» و«استبدال الكلمات» كملف hex-words.hexwords، الذي يمكن لـ Hex على Mac أو PC أو iPhone أو هاتف Android فتحه. |
| 365 | `words_exported` | Exported %1$s and %2$s. | تم تصدير %1$s و%2$s. |
| 366 | `words_left_out` | Left out %1$d: %2$s. | تم استبعاد %1$d: %2$s. |
| 367 | `words_export_failed` | Hex couldn’t write the file. | تعذّر على Hex كتابة الملف. |
| 368 | `words_undo_last` | Undo last import | التراجع عن آخر استيراد |
| 369 | `words_sheet_title` | Words from a file | كلمات من ملف |
| 370 | `words_reading` | Reading the file… | جارٍ قراءة الملف… |
| 371 | `words_made_by` | Made by %1$s, as the file says | أُنشئ بواسطة %1$s، بحسب بيانات الملف |
| 372 | `words_newer` | Made by a newer Hex. Anything this version doesn’t know is left out. | أُنشئ بإصدار أحدث من Hex. سيُستبعد أي عنصر لا يدعمه هذا الإصدار. |
| 373 | `words_turn_on` | Turn on Custom vocabulary | تفعيل المفردات المخصصة |
| 374 | `words_turn_on_detail` | Off, the words are added but Hex doesn’t use them until you turn it on. | عند الإيقاف، تُضاف الكلمات لكن Hex لا يستخدمها حتى تفعّل الميزة. |
| 375 | `words_part_vocabulary` | Vocabulary | المفردات |
| 376 | `words_count_new` | %1$d new | %1$d جديد |
| 377 | `words_count_there` | %1$d already there | %1$d موجود مسبقًا |
| 378 | `words_count_clash` | %1$d different from yours | %1$d مختلف عن كلماتك |
| 379 | `words_more` | and %1$d more | و%1$d أخرى |
| 380 | `words_yours` | Yours: %1$s | كلماتك: %1$s |
| 381 | `words_theirs` | This file: %1$s | هذا الملف: %1$s |
| 382 | `words_keep_mine` | Keep mine | الإبقاء على كلماتي |
| 383 | `words_use_this` | Use this one | استخدام نسخة الملف |
| 384 | `words_not_usable` | Not usable on this phone | غير قابلة للاستخدام على هذا الهاتف |
| 385 | `words_not_usable_short` [one] | %1$d term has fewer than 2 letters or digits, too short for this phone: %2$s | مصطلح واحد (%1$d) يحتوي على أقل من حرفين أو رقمين، وهو قصير جدًا لهذا الهاتف: %2$s |
| 386 | `words_not_usable_short` [other] | %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s | %1$d مصطلح تحتوي على أقل من حرفين أو رقمين، وهي قصيرة جدًا لهذا الهاتف: %2$s |
| 387 | `words_not_usable_short` [zero] | — (other: %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s) | %1$d مصطلح يحتوي على أقل من حرفين أو رقمين، وهو قصير جدًا لهذا الهاتف: %2$s |
| 388 | `words_not_usable_short` [two] | — (other: %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s) | مصطلحان (%1$d) يحتويان على أقل من حرفين أو رقمين، وهما قصيران جدًا لهذا الهاتف: %2$s |
| 389 | `words_not_usable_short` [few] | — (other: %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s) | %1$d مصطلحات تحتوي على أقل من حرفين أو رقمين، وهي قصيرة جدًا لهذا الهاتف: %2$s |
| 390 | `words_not_usable_short` [many] | — (other: %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s) | %1$d مصطلحًا تحتوي على أقل من حرفين أو رقمين، وهي قصيرة جدًا لهذا الهاتف: %2$s |
| 391 | `words_not_usable_full` [one] | %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s | عنصر واحد (%1$d) لم يتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 392 | `words_not_usable_full` [other] | %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s | %1$d عنصر لم تتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 393 | `words_not_usable_full` [zero] | — (other: %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s) | %1$d عنصر لم يتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 394 | `words_not_usable_full` [two] | — (other: %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s) | عنصران (%1$d) لم يتّسعا، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 395 | `words_not_usable_full` [few] | — (other: %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s) | %1$d عناصر لم تتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 396 | `words_not_usable_full` [many] | — (other: %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s) | %1$d عنصرًا لم تتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 397 | `words_not_usable_deletion` [one] | %1$d replacement writes nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s | استبدال واحد (%1$d) لا يكتب شيئًا، أو يقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 398 | `words_not_usable_deletion` [other] | %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s | %1$d استبدال لا تكتب شيئًا، أو تقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 399 | `words_not_usable_deletion` [zero] | — (other: %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s) | %1$d استبدال لا يكتب شيئًا، أو يقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 400 | `words_not_usable_deletion` [two] | — (other: %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s) | استبدالان (%1$d) لا يكتبان شيئًا، أو يقتصران على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 401 | `words_not_usable_deletion` [few] | — (other: %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s) | %1$d استبدالات لا تكتب شيئًا، أو تقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 402 | `words_not_usable_deletion` [many] | — (other: %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s) | %1$d استبدالًا لا تكتب شيئًا، أو تقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 403 | `words_not_usable_duplicate` [one] | %1$d spelling repeats words the file already replaces, so the first one is used: %2$s | تهجئة واحدة (%1$d) تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 404 | `words_not_usable_duplicate` [other] | %1$d spellings repeat words the file already replaces, so the first one is used: %2$s | %1$d تهجئة تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 405 | `words_not_usable_duplicate` [zero] | — (other: %1$d spellings repeat words the file already replaces, so the first one is used: %2$s) | %1$d تهجئة تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 406 | `words_not_usable_duplicate` [two] | — (other: %1$d spellings repeat words the file already replaces, so the first one is used: %2$s) | تهجئتان (%1$d) تكرران كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 407 | `words_not_usable_duplicate` [few] | — (other: %1$d spellings repeat words the file already replaces, so the first one is used: %2$s) | %1$d تهجئات تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 408 | `words_not_usable_duplicate` [many] | — (other: %1$d spellings repeat words the file already replaces, so the first one is used: %2$s) | %1$d تهجئة تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 409 | `words_skipped_title` | Skipped in the file | تم تخطيه في الملف |
| 410 | `words_skipped` | %1$d skipped: %2$s | تم تخطي %1$d: %2$s |
| 411 | `words_skip_bad_part` | a part that isn’t a list | قسم ليس بصيغة قائمة |
| 412 | `words_skip_bad_entry` | entries of the wrong shape | إدخالات غير صالحة |
| 413 | `words_skip_bad_field` | fields of the wrong shape | حقول غير صالحة |
| 414 | `words_skip_unknown_field` | fields this Hex doesn’t know | حقول لا يعرفها هذا الإصدار من Hex |
| 415 | `words_skip_hidden` | hidden characters | أحرف مخفية |
| 416 | `words_skip_no_letters` | no letters or digits | بلا أحرف أو أرقام |
| 417 | `words_skip_too_long` | longer than the limit | أطول من الحد |
| 418 | `words_skip_too_many_words` | more than 8 words | أكثر من 8 كلمات |
| 419 | `words_skip_duplicate` | already in the file | موجودة في الملف مسبقًا |
| 420 | `words_skip_same_as_term` | a spelling the same as its term | تهجئة مطابقة لمصطلحها |
| 421 | `words_skip_over_limit` | past the file’s limit | تتجاوز حد الملف |
| 422 | `words_cancel` | Cancel | إلغاء |
| 423 | `words_done` | Done | تم |
| 424 | `words_undo` | Undo | تراجع |
| 425 | `words_added_title` | Words added | الكلمات المضافة |
| 426 | `words_terms` [one] | %d term | مصطلح واحد (%d) |
| 427 | `words_terms` [other] | %d terms | %d مصطلح |
| 428 | `words_terms` [zero] | — (other: %d terms) | %d مصطلح |
| 429 | `words_terms` [two] | — (other: %d terms) | مصطلحين (%d) |
| 430 | `words_terms` [few] | — (other: %d terms) | %d مصطلحات |
| 431 | `words_terms` [many] | — (other: %d terms) | %d مصطلحًا |
| 432 | `words_replacement_count` [one] | %d replacement | استبدال واحد (%d) |
| 433 | `words_replacement_count` [other] | %d replacements | %d استبدال |
| 434 | `words_replacement_count` [zero] | — (other: %d replacements) | %d استبدال |
| 435 | `words_replacement_count` [two] | — (other: %d replacements) | استبدالين (%d) |
| 436 | `words_replacement_count` [few] | — (other: %d replacements) | %d استبدالات |
| 437 | `words_replacement_count` [many] | — (other: %d replacements) | %d استبدالًا |
| 438 | `words_added` | Added %1$s | تمت إضافة %1$s |
| 439 | `words_added_both` | Added %1$s and %2$s | تمت إضافة %1$s و%2$s |
| 440 | `words_kept_yours` | kept yours for %1$d | أُبقيت كلماتك لـ %1$d منها |
| 441 | `words_used_theirs` | used the file’s for %1$d | استُخدمت كلمات الملف لـ %1$d منها |
| 442 | `words_nothing_new` | No new words in that file | لا توجد كلمات جديدة في ذلك الملف |
| 443 | `words_undone` | Your lists are back as they were. | عادت قوائمك كما كانت. |
| 444 | `words_refused_too_large` | Hex didn’t open this file: it’s larger than 8 MB. | لم يفتح Hex هذا الملف: حجمه أكبر من 8 ميجابايت. |
| 445 | `words_refused_not_utf8` | Hex didn’t open this file: it isn’t text Hex can read. | لم يفتح Hex هذا الملف: ليس نصًا يستطيع Hex قراءته. |
| 446 | `words_refused_empty` | Hex didn’t open this file: it’s empty. | لم يفتح Hex هذا الملف: الملف فارغ. |
| 447 | `words_refused_too_deep` | Hex didn’t open this file: it’s nested too deeply to be a words file. | لم يفتح Hex هذا الملف: بنيته متداخلة أكثر من اللازم ليكون ملف كلمات. |
| 448 | `words_refused_duplicate_key` | Hex didn’t open this file: it names the same field twice. | لم يفتح Hex هذا الملف: يتكرر فيه اسم الحقل نفسه مرتين. |
| 449 | `words_refused_not_json` | Hex didn’t open this file: it’s damaged or isn’t a words file. | لم يفتح Hex هذا الملف: الملف تالف أو ليس ملف كلمات. |
| 450 | `words_refused_not_hex_words` | Hex didn’t open this file: it isn’t a Hex words file. | لم يفتح Hex هذا الملف: ليس ملف كلمات خاصًا بـ Hex. |
| 451 | `words_refused_bad_version` | Hex didn’t open this file: its version isn’t one Hex understands. | لم يفتح Hex هذا الملف: إصداره غير مدعوم في هذا الإصدار من Hex. |
| 452 | `words_refused_cant_open` | Hex couldn’t open that file. | تعذّر على Hex فتح ذلك الملف. |
| 453 | `quick_dictation` | Dictate from Quick Settings | الإملاء من الإعدادات السريعة |
| 454 | `speech_recognizer` | Speech recognizer for apps | التعرّف على الكلام للتطبيقات |
| 455 | `speech_recognizer_detail` | Apps that use Android’s speech recognizer, such as a voice assistant or the app for your smart glasses, can use Hex instead of Google. Hex listens until you stop talking, through your Bluetooth headset when one is connected, even with the screen off, and sends back the text. Choose Hex in that app, or as the phone’s voice input where Android offers it. Gboard’s mic doesn’t ask Android, so it keeps Google’s voice typing: to dictate with Hex while Gboard types, turn on Voice-only mode in Keyboard below. | يمكن للتطبيقات التي تستخدم محرّك التعرّف على الكلام في Android، مثل مساعد صوتي أو تطبيق نظاراتك الذكية، استخدام Hex بدلًا من Google. يستمع Hex حتى تتوقف عن الكلام، عبر سماعة Bluetooth عند توصيلها، حتى مع إيقاف الشاشة، ثم يعيد النص. اختر Hex في ذلك التطبيق، أو كإدخال صوتي للهاتف حيث يوفره Android. ميكروفون Gboard لا يطلب ذلك من Android، فيبقى على الكتابة الصوتية من Google: للإملاء باستخدام Hex أثناء الكتابة بـ Gboard، فعّل «وضع الصوت فقط» في «لوحة المفاتيح» أدناه. |
| 456 | `quick_dictation_detail` | Adds a Hex tile to Quick Settings. Tap it in any app, speak, and Hex copies the text for you to paste. For apps where Hex can’t be your keyboard, such as work apps. | يضيف مربع Hex إلى الإعدادات السريعة. انقر عليه في أي تطبيق، وتحدّث، وسينسخ Hex النص لتلصقه. للتطبيقات التي لا يمكن فيها استخدام Hex كلوحة مفاتيح، مثل تطبيقات العمل. |
| 457 | `dictation_sounds` | Dictation sounds | أصوات الإملاء |
| 458 | `dictation_sounds_detail` | A sound when Hex starts listening, when you finish, when you cancel and when a dictation fails, and another when slow text arrives. Silent and vibrate mute them. | صوت عندما يبدأ Hex الاستماع، وعند الانتهاء، وعند الإلغاء، وعند فشل الإملاء، وآخر عندما يتأخر وصول النص. يكتمها الوضع الصامت ووضع الاهتزاز. |
| 459 | `dictation_sound` | Sound | الصوت |
| 460 | `sound_set_classic` | Classic keys | مفاتيح كلاسيكية |
| 461 | `sound_set_classic_detail` | Two clicks to start, a swish to stop | نقرتان للبدء، وهمسة للإيقاف |
| 462 | `sound_set_signature` | Kalimba | كاليمبا |
| 463 | `sound_set_signature_detail` | A kalimba motif that rises and comes home | لحن كاليمبا يصعد ثم يعود |
| 464 | `sound_set_click` | Click | نقرة |
| 465 | `sound_set_click_detail` | Mechanical key clicks | نقرات مفاتيح ميكانيكية |
| 466 | `sound_set_soft` | Soft tone | نغمة ناعمة |
| 467 | `sound_set_soft_detail` | Warm, rounded blips | نغمات قصيرة دافئة وناعمة |
| 468 | `sound_set_wood` | Wood | خشب |
| 469 | `sound_set_wood_detail` | Soft marimba and hollow wood blocks | ماريمبا ناعمة وكتل خشبية مجوفة |
| 470 | `sound_set_analog` | Warm synth | سينث دافئ |
| 471 | `sound_set_analog_detail` | A mellow analogue synth | سينث تناظري ناعم |
| 472 | `sound_set_thock` | Thock | ثوك |
| 473 | `sound_set_thock_detail` | A deep, creamy keyboard key | ضغطة مفتاح عميقة ودافئة |
| 474 | `quick_tile` | Hex dictation | إملاء Hex |
| 475 | `quick_hint` | Speak, then tap Finish dictation | تحدّث، ثم انقر على «إنهاء الإملاء» |
| 476 | `quick_copied` | Copied. Paste it where you were typing. | تم النسخ. الصقه حيث كنت تكتب. |
| 477 | `quick_close` | Close | إغلاق |
| 478 | `labs_ai` | OpenCode AI | OpenCode AI |
| 479 | `ai_title` | Polish with OpenCode | تحسين الصياغة عبر OpenCode |
| 480 | `ai_status_off` | Off | متوقف |
| 481 | `ai_enable` | Polish dictation with OpenCode | تحسين صياغة الإملاء عبر OpenCode |
| 482 | `ai_enable_detail` | Sends the transcript text (never audio) to OpenCode after dictation to improve wording and punctuation. Falls back to the original text on failure. | يرسل نص الإملاء فقط (وليس الصوت أبداً) إلى OpenCode بعد الإملاء لتحسين الصياغة وعلامات الترقيم. عند الفشل يبقى النص الأصلي. |
| 483 | `ai_go` | Use OpenCode Go | استخدام OpenCode Go |
| 484 | `ai_go_detail` | Use your OpenCode Go subscription endpoint instead of OpenCode Models. | استخدم نقطة نهاية اشتراك OpenCode Go بدلاً من OpenCode Models. |
| 485 | `ai_model` | Model | النموذج |
| 486 | `ai_model_choose` | Choose | اختيار |
| 487 | `ai_model_none_selected` | Not selected | لم يُختر نموذج |
| 488 | `ai_model_loading` | Fetching models… | جارٍ جلب النماذج… |
| 489 | `ai_model_failed` | Couldn’t fetch models. Check the API key and connection. | تعذّر جلب النماذج. تحقق من مفتاح API والاتصال. |
| 490 | `ai_model_none` | No chat models available. | لا توجد نماذج محادثة متاحة. |
| 491 | `ai_key` | OpenCode API key | مفتاح API الخاص بـ OpenCode |
| 492 | `ai_key_saved` | Saved and encrypted on this phone | محفوظ ومشفّر على هذا الهاتف |
| 493 | `ai_key_missing` | No key saved | لا يوجد مفتاح محفوظ |
| 494 | `ai_key_hint` | Paste your API key here | الصق مفتاح API هنا |
| 495 | `ai_key_save` | Save key | حفظ المفتاح |
| 496 | `ai_key_clear` | Remove key | إزالة المفتاح |
| 497 | `ai_instruction` | Skill instruction (optional) | تعليمات المهارة (اختياري) |
| 498 | `ai_instruction_detail` | Extra instructions added to the polish request, such as a writing style or a task. | تعليمات إضافية تُضاف إلى طلب تحسين الصياغة، مثل أسلوب الكتابة أو مهمة معيّنة. |
| 499 | `ai_instruction_hint` | Example: Rewrite in a formal tone… | مثال: أعد الصياغة بأسلوب رسمي… |

## 2. `strings_keyboard.xml` — نصوص لوحة المفاتيح

| # | المفتاح (key) | English | العربية |
|---:|---|---|---|
| 500 | `keyboard_hint_hold` | Hold Hex to talk | اضغط مطولًا على Hex للتحدث |
| 501 | `keyboard_hint_password` | Dictation off in password fields | الإملاء متوقف في حقول كلمات المرور |
| 502 | `keyboard_hint_microphone` | Allow the microphone in Hex | السماح بالميكروفون في Hex |
| 503 | `keyboard_hint_hardware` | Tap Hex or press %1$s to dictate | انقر على Hex أو اضغط %1$s للإملاء |
| 504 | `keyboard_hint_hardware_tap` | Tap Hex to dictate | انقر على Hex للإملاء |
| 505 | `voice_only_hint` | Say what you want to type | قل ما تريد كتابته |
| 506 | `voice_only_listening` | Listening… | جارٍ الاستماع… |
| 507 | `voice_only_unavailable` | Dictation can’t start here | لا يمكن بدء الإملاء هنا |
| 508 | `voice_only_back` | Back to your keyboard | العودة إلى لوحة مفاتيحك |
| 509 | `voice_bar_hint` | Tap Hex to talk | انقر على Hex للتحدث |
| 510 | `voice_bar_show_keyboard` | Show keyboard | إظهار لوحة المفاتيح |
| 511 | `voice_bar_kept` | Dictation waiting. Show keyboard to insert it | الإملاء في الانتظار. أظهر لوحة المفاتيح لإدراجه |
| 512 | `keyboard_note_microphone` | Microphone unavailable. Try again. | الميكروفون غير متاح. حاول مرة أخرى. |
| 513 | `keyboard_note_transcribe` | Couldn’t transcribe. Try again. | تعذّر تحويل الكلام إلى نص. حاول مرة أخرى. |
| 514 | `keyboard_note_no_speech` | No speech heard | لم يُسمع كلام |
| 515 | `keyboard_note_mic_muted` | The phone muted the microphone. Check its Modes and microphone access | كتم الهاتف الميكروفون. تحقق من «الأوضاع» ووصول الميكروفون |
| 516 | `keyboard_note_model` | Speech model unavailable | نموذج الكلام غير متاح |
| 517 | `keyboard_note_minute` | Stopped at 1 minute | توقف عند دقيقة واحدة |
| 518 | `keyboard_note_swipe` | Swipe typing isn’t available in %1$s yet | الكتابة بالسحب غير متاحة لـ %1$s بعد |
| 519 | `keyboard_note_dismiss` | Dismiss | إغلاق |
| 520 | `keyboard_note_learned` | Added “%1$s” to your dictionary. Tap to remove | تمت إضافة «%1$s» إلى قاموسك. انقر للإزالة |
| 521 | `keyboard_note_low_memory` | Low on memory: used standard dictation. | الذاكرة منخفضة: تم استخدام الإملاء القياسي. |
| 522 | `keyboard_cancel_dictation` | Cancel dictation | إلغاء الإملاء |
| 523 | `keyboard_finish_dictation` | Finish dictation | إنهاء الإملاء |
| 524 | `keyboard_undo_dictation` | Undo dictation | التراجع عن الإملاء |
| 525 | `keyboard_kept` | Insert dictation | إدراج الإملاء |
| 526 | `keyboard_kept_discard` | Discard dictation | تجاهل الإملاء |
| 527 | `keyboard_pane` | Hex keyboard, %1$s | لوحة مفاتيح Hex، %1$s |
| 528 | `keyboard_shift_on` | Shift enabled | تفعيل الأحرف الكبيرة (Shift) |
| 529 | `keyboard_caps_lock_on` | Caps lock enabled | تفعيل قفل الأحرف الكبيرة (Caps lock) |
| 530 | `keyboard_more_characters` | Show more characters | إظهار المزيد من الأحرف |
| 531 | `keyboard_type_held` | Type %1$s | كتابة %1$s |
| 532 | `keyboard_space_language_action` | Dictation language, %1$s | لغة الإملاء، %1$s |
| 533 | `keyboard_space_dictate_action` | Dictate | إملاء |
| 534 | `keyboard_transcribing` | Transcribing | جارٍ تحويل الكلام إلى نص |
| 535 | `keyboard_recording` | Recording | جارٍ التسجيل |
| 536 | `keyboard_literal` | “%1$s” | «%1$s» |
| 537 | `keyboard_keep` | Keep %1$s | الإبقاء على %1$s |
| 538 | `keyboard_suggest` | Suggest %1$s | اقتراح %1$s |
| 539 | `keyboard_suggest_emoji` | Suggest emoji %1$s | اقتراح الرمز التعبيري %1$s |
| 540 | `keyboard_menu` | Hex menu | قائمة Hex |
| 541 | `keyboard_menu_open` | Hex menu | قائمة Hex |
| 542 | `keyboard_menu_done` | Done | تم |
| 543 | `keyboard_menu_more` | ⋯ | ⋯ |
| 544 | `keyboard_numbers_label` | \?123 | \?123 |
| 545 | `keyboard_numbers_label_arabic` | ١٢٣ | ١٢٣ |
| 546 | `keyboard_numbers` | Numbers and symbols | الأرقام والرموز |
| 547 | `keyboard_letters_label` | ABC | ABC |
| 548 | `keyboard_letters_label_arabic` | أبج | أبج |
| 549 | `keyboard_letters` | Letters | الأحرف |
| 550 | `keyboard_emoji` | Emoji | الرموز التعبيرية |
| 551 | `emoji_search_hint` | Search emoji | البحث عن رمز تعبيري |
| 552 | `emoji_search_none` | No emoji | لا توجد رموز تعبيرية |
| 553 | `emoji_search_close` | Close search | إغلاق البحث |
| 554 | `keyboard_tool_paste` | Paste | لصق |
| 555 | `keyboard_tool_copy` | Copy | نسخ |
| 556 | `keyboard_tool_settings` | Keyboard settings | إعدادات لوحة المفاتيح |
| 557 | `keyboard_tool_undo` | Undo autocorrection | التراجع عن التصحيح التلقائي |
| 558 | `keyboard_tools_show` | Show keyboard tools | إظهار أدوات لوحة المفاتيح |
| 559 | `keyboard_tools_hide` | Show suggestions | إظهار الاقتراحات |
| 560 | `keyboard_next` | Next keyboard | لوحة المفاتيح التالية |
| 561 | `keyboard_hex` | Hex dictation | إملاء Hex |
| 562 | `keyboard_space` | Space | مسافة |
| 563 | `keyboard_space_translate` | %1$s → English | %1$s ← الإنجليزية |
| 564 | `keyboard_period` | Period | نقطة |
| 565 | `keyboard_comma` | Comma | فاصلة |
| 566 | `keyboard_at` | At sign | علامة @ |
| 567 | `keyboard_slash` | Slash | شرطة مائلة |
| 568 | `keyboard_correction` | Correction %1$s | تصحيح %1$s |
| 569 | `keyboard_return` | Return | إدخال |
| 570 | `keyboard_page_numbers` | 123 | 123 |
| 571 | `keyboard_page_symbols` | =\\&lt; | =\\&lt; |
| 572 | `keyboard_more_symbols` | More symbols | المزيد من الرموز |
| 573 | `keyboard_page_swiftkey_symbols` | {&amp;= | {&amp;= |
| 574 | `keyboard_tab_label` | Tab | Tab |
| 575 | `keyboard_tab` | Tab | مفتاح الجدولة (Tab) |
| 576 | `keyboard_pad_symbols` | !?# | !?# |
| 577 | `keyboard_pad` | Number pad | لوحة الأرقام |
| 578 | `keyboard_pad_label` | 12\n34 | 12\n34 |
| 579 | `keyboard_phone_symbols` | Phone symbols | رموز الهاتف |
| 580 | `keyboard_phone_keypad` | Phone keypad | لوحة مفاتيح الهاتف |
| 581 | `keyboard_symbols` | Symbols | الرموز |
| 582 | `keyboard_pause` | Pause | إيقاف مؤقت |
| 583 | `keyboard_wait` | Wait | انتظار |
| 584 | `keyboard_caps_lock` | Caps lock | قفل الأحرف الكبيرة (Caps lock) |
| 585 | `keyboard_shift` | Shift | مفتاح الأحرف الكبيرة (Shift) |
| 586 | `keyboard_delete` | Delete | حذف |
| 587 | `keyboard_action_done` | Done | تم |
| 588 | `keyboard_action_go` | Go | انتقال |
| 589 | `keyboard_action_next` | Next | التالي |
| 590 | `keyboard_action_previous` | Previous | السابق |
| 591 | `keyboard_action_search` | Search | بحث |
| 592 | `keyboard_action_send` | Send | إرسال |
| 593 | `keyboard_menu_style` | Style | النمط |
| 594 | `keyboard_menu_language` | Language | اللغة |
| 595 | `keyboard_menu_next_dictation` | Next dictation | الإملاء التالي |
| 596 | `keyboard_menu_feedback` | Typing feedback | استجابة الكتابة |
| 597 | `keyboard_menu_accents` | More characters | المزيد من الأحرف |
| 598 | `keyboard_menu_clipboard` | Clipboard | الحافظة |
| 599 | `keyboard_paste_copied` | Paste “%1$s” | لصق «%1$s» |
| 600 | `keyboard_menu_volume` | Volume | مستوى الصوت |
| 601 | `keyboard_clipboard_empty` | Text you copy shows here for an hour | يظهر النص الذي تنسخه هنا لمدة ساعة |
| 602 | `keyboard_clipboard_hint` | Tap to paste, hold to pin or delete | انقر للصق، واضغط مطولًا للتثبيت أو الحذف |
| 603 | `keyboard_clipboard_clear_confirm` [one] | Clear %d copied text? Pinned ones stay. | مسح نص منسوخ واحد (%d)؟ تبقى النصوص المثبّتة. |
| 604 | `keyboard_clipboard_clear_confirm` [other] | Clear %d copied texts? Pinned ones stay. | مسح %d نص منسوخ؟ تبقى النصوص المثبّتة. |
| 605 | `keyboard_clipboard_clear_confirm` [zero] | — (other: Clear %d copied texts? Pinned ones stay.) | مسح %d نص منسوخ؟ تبقى النصوص المثبّتة. |
| 606 | `keyboard_clipboard_clear_confirm` [two] | — (other: Clear %d copied texts? Pinned ones stay.) | مسح نصّين منسوخين (%d)؟ تبقى النصوص المثبّتة. |
| 607 | `keyboard_clipboard_clear_confirm` [few] | — (other: Clear %d copied texts? Pinned ones stay.) | مسح %d نصوص منسوخة؟ تبقى النصوص المثبّتة. |
| 608 | `keyboard_clipboard_clear_confirm` [many] | — (other: Clear %d copied texts? Pinned ones stay.) | مسح %d نصًا منسوخًا؟ تبقى النصوص المثبّتة. |
| 609 | `keyboard_clipboard_pin` | Pin | تثبيت |
| 610 | `keyboard_clipboard_unpin` | Unpin | إلغاء التثبيت |
| 611 | `keyboard_clipboard_pinned` | Pinned | مثبّت |
| 612 | `keyboard_clipboard_delete` | Delete | حذف |
| 613 | `keyboard_clipboard_cancel` | Cancel | إلغاء |
| 614 | `keyboard_clipboard_clear` | Clear | مسح |
| 615 | `keyboard_menu_automatic` | Automatic | تلقائي |
| 616 | `keyboard_paste_english` | Paste in English | لصق بالإنجليزية |
| 617 | `keyboard_paste_spoken` | Paste as spoken | لصق كما نُطق |
| 618 | `keyboard_menu_clean` | Clean up what I say | تنقيح ما أقوله |
| 619 | `keyboard_menu_clean_unavailable` | Not for this language | غير متاح لهذه اللغة |
| 620 | `keyboard_menu_translate` | Translate what I say | ترجمة ما أقوله |
| 621 | `keyboard_menu_popups` | Key pop-ups | انبثاق المفاتيح |
| 622 | `keyboard_menu_haptics` | Key haptics | الاهتزاز اللمسي للمفاتيح |
| 623 | `keyboard_on` | On | مفعّل |
| 624 | `keyboard_off` | Off | متوقف |
| 625 | `keyboard_menu_chosen` | ✓ | ✓ |
| 626 | `keyboard_menu_arrow` | › | › |
| 627 | `keyboard_menu_more_value` | "%1$s  ›" | "%1$s  ›" |
| 628 | `settings_auto_capitalisation` | Auto-capitalisation | الكتابة بحرف كبير تلقائيًا |
| 629 | `settings_auto_capitalisation_detail` | Capitalises the start of sentences | يكتب بداية الجمل بحرف كبير |

## 3. `strings_diagnostics.xml` — نصوص التشخيص (Labs)

| # | المفتاح (key) | English | العربية |
|---:|---|---|---|
| 630 | `labs_troubleshooting` | Troubleshooting | استكشاف الأخطاء وإصلاحها |
| 631 | `diagnostics` | Diagnostics | التشخيص |
| 632 | `diagnostics_detail` | A report on how Hex runs on this phone | تقرير عن كيفية عمل Hex على هذا الهاتف |
| 633 | `diagnostics_contents` | The report has this phone’s model, Android version, memory, processor and vibration support, and Hex’s version, settings, test times and how long your last dictation took. Nothing you typed or said, and nothing is sent. | يتضمن التقرير طراز هذا الهاتف، وإصدار Android، والذاكرة، والمعالج، ودعم الاهتزاز، وإصدار Hex، والإعدادات، وأوقات الاختبارات، ومدة آخر إملاء لك. ولا يتضمن أي شيء مما كتبته أو قلته، ولا يُرسل أي شيء. |
| 634 | `diagnostics_check` | Check this phone | فحص هذا الهاتف |
| 635 | `diagnostics_none` | Tap Check this phone or a test to make the report. | انقر على «فحص هذا الهاتف» أو على اختبار لإنشاء التقرير. |
| 636 | `diagnostics_copy` | Copy report | نسخ التقرير |
| 637 | `diagnostics_speed` | Speed test | اختبار السرعة |
| 638 | `diagnostics_speed_detail` | Transcribes a bundled 11-second English clip twice each way Hex can run it. It can take a few minutes. | يحوّل مقطعًا إنجليزيًا مضمّنًا مدته 11 ثانية إلى نص مرتين بكل طريقة يمكن لـ Hex تشغيله بها. قد يستغرق ذلك بضع دقائق. |
| 639 | `diagnostics_run_app` | Run in the app | التشغيل في التطبيق |
| 640 | `diagnostics_run_keyboard` | Run in the keyboard | التشغيل في لوحة المفاتيح |
| 641 | `diagnostics_run_keyboard_detail` | Then open a text field in another app | ثم افتح حقل نص في تطبيق آخر |
| 642 | `diagnostics_waiting` | Open a text field in another app to start it | افتح حقل نص في تطبيق آخر لبدء ذلك |
| 643 | `diagnostics_running` | Running %1$d of %2$d | جارٍ تشغيل %1$d من %2$d |
| 644 | `diagnostics_done` | Done. The times are in the report. | تم. الأوقات موجودة في التقرير. |
| 645 | `diagnostics_failed` | The speech model didn’t load | لم يتم تحميل نموذج الكلام |
| 646 | `diagnostics_haptics` | Haptics | الاهتزاز اللمسي |
| 647 | `diagnostics_haptics_detail` | Type a few letters in another app, like Messages, then come back here. | اكتب بضعة أحرف في تطبيق آخر، مثل الرسائل، ثم عُد إلى هنا. |
| 648 | `diagnostics_tick` | Tap through the vibrator | اهتزاز عبر الهزّاز |
| 649 | `diagnostics_tick_detail` | What a key press plays, with Hex’s switches | ما يُشغَّل عند ضغط المفتاح، وفق إعدادات التفعيل في Hex |
| 650 | `diagnostics_android_tap` | Tap the way Android does for keyboards | الاهتزاز بالطريقة التي يستخدمها Android للوحات المفاتيح |
| 651 | `diagnostics_android_tap_detail` | Android’s own keyboard tap, which its settings control | الاستجابة اللمسية الخاصة بلوحة المفاتيح في Android، والتي تتحكم فيها إعداداته |
| 652 | `diagnostics_tap_press` | Key press | ضغط المفتاح |
| 653 | `diagnostics_tap_release` | Held key lifting | رفع الإصبع عن المفتاح المضغوط مطوّلًا |
| 654 | `diagnostics_tap_start` | Dictation start | بدء الإملاء |
| 655 | `diagnostics_tap_end` | Dictation end | انتهاء الإملاء |
| 656 | `diagnostics_tap_word` | Held Delete’s word | حذف كلمة بالضغط المطوّل على Delete |
| 657 | `diagnostics_tap_heavy_click` | heavy click | نقرة قوية |
| 658 | `diagnostics_tap_click` | click | نقرة |
| 659 | `diagnostics_tap_tick` | tick | نبضة |
| 660 | `diagnostics_tap_predefined` | %1$s: Android’s %2$s | %1$s: تأثير «%2$s» في Android |
| 661 | `diagnostics_tap_pulse` | %1$s: a %2$d ms pulse %3$s, because this phone doesn’t offer Android’s %4$s | %1$s: نبضة مدتها %2$d مللي ثانية %3$s، لأن هذا الهاتف لا يدعم تأثير «%4$s» في Android |
| 662 | `diagnostics_tap_default_strength` | at the phone’s default strength | بالقوة الافتراضية للهاتف |
| 663 | `diagnostics_tap_strength` | at %1$d%% strength | بقوة %1$d%% |
| 664 | `diagnostics_pulse` | Stronger pulse | نبضة أقوى |
| 665 | `diagnostics_pulse_detail` | A long, full-strength pulse, whatever the switches say | نبضة طويلة بكامل القوة، بغض النظر عن إعدادات التفعيل |
| 666 | `diagnostics_strip_running` | Running Hex’s speed test… | جارٍ تشغيل اختبار سرعة Hex… |
| 667 | `diagnostics_strip_done` | Speed test done. Tap to see it | انتهى اختبار السرعة. انقر لعرضه |
| 668 | `diagnostics_dismiss` | Dismiss | إغلاق |

## 4. `strings_feedback.xml` — نصوص إرسال الملاحظات

| # | المفتاح (key) | English | العربية |
|---:|---|---|---|
| 669 | `feedback_send_feedback` | Send feedback | إرسال ملاحظات |
| 670 | `feedback_problem` | Problem | مشكلة |
| 671 | `feedback_idea` | Idea | فكرة |
| 672 | `feedback_question` | Question | سؤال |
| 673 | `feedback_other` | Other | غير ذلك |
| 674 | `feedback_subject` | Subject (optional) | الموضوع (اختياري) |
| 675 | `feedback_message` | What happened, or what would you like? | ماذا حدث، أو ماذا تريد؟ |
| 676 | `feedback_count` | %1$s of %2$s characters | %1$s من %2$s حرف |
| 677 | `feedback_pictures` | Pictures | الصور |
| 678 | `feedback_add` | Add | إضافة |
| 679 | `feedback_add_picture` | Add a picture | إضافة صورة |
| 680 | `feedback_picture` | Picture %1$d | الصورة %1$d |
| 681 | `feedback_remove_picture` | Remove picture %1$d | إزالة الصورة %1$d |
| 682 | `feedback_window_note` | The first picture is Hex as it was when you opened this. A dictation shown on Home is left out of it. | الصورة الأولى هي لقطة لشاشة Hex عند فتح هذه النافذة، ويُستبعد منها أي نص إملاء معروض في الرئيسية. |
| 683 | `feedback_picture_unreadable` | That picture couldn’t be opened. | تعذّر فتح تلك الصورة. |
| 684 | `feedback_email` | Email for a reply (optional) | البريد الإلكتروني للرد (اختياري) |
| 685 | `feedback_sends_email` | When you tap Send, Hex sends your message, the pictures above, your email, Hex’s version and the language and speech model it dictates with, your phone’s model, Android version and language, the screen you opened this from, and a random install ID that keeps your reports together, to Anomaly’s feedback inbox (Bellhop). Nothing you dictate or type elsewhere is sent. | عند النقر على «إرسال»، يرسل Hex رسالتك، والصور أعلاه، وبريدك الإلكتروني، وإصدار Hex، واللغة ونموذج الكلام الذي يملي به، وطراز هاتفك، وإصدار Android ولغته، والشاشة التي فتحت هذه النافذة منها، ومعرّف تثبيت عشوائي لربط تقاريرك ببعضها، إلى صندوق ملاحظات Anomaly (Bellhop). لا يُرسل أي شيء تمليه أو تكتبه في مكان آخر. |
| 686 | `feedback_sends_anonymous` | When you tap Send, Hex sends your message, the pictures above, Hex’s version and the language and speech model it dictates with, your phone’s model, Android version and language, and the screen you opened this from to Anomaly’s feedback inbox (Bellhop). Without an email it’s anonymous: no install ID is sent, and it can’t be answered. Nothing you dictate or type elsewhere is sent. | عند النقر على «إرسال»، يرسل Hex رسالتك، والصور أعلاه، وإصدار Hex، واللغة ونموذج الكلام الذي يملي به، وطراز هاتفك، وإصدار Android ولغته، والشاشة التي فتحت هذه النافذة منها إلى صندوق ملاحظات Anomaly (Bellhop). بدون بريد إلكتروني تكون الرسالة مجهولة الهوية: لا يُرسل معرّف تثبيت، ولا يمكن الرد عليها. لا يُرسل أي شيء تمليه أو تكتبه في مكان آخر. |
| 687 | `feedback_send` | Send | إرسال |
| 688 | `feedback_sending` | Sending… %1$d%% | جارٍ الإرسال… %1$d%% |
| 689 | `feedback_retrying` | Sending… trying again | جارٍ الإرسال… إعادة المحاولة |
| 690 | `feedback_message_too_long` | The message is too long. Keep it under 20,000 characters. | الرسالة طويلة جدًا. اجعلها أقل من 20,000 حرف. |
| 691 | `feedback_pictures_too_large` | The pictures are too large together. Remove one and try again. | الصور كبيرة جدًا معًا. أزل واحدة وحاول مرة أخرى. |
| 692 | `feedback_invalid_email` | That email doesn’t look right. Fix it, or clear it to send without one. | يبدو أن هذا البريد الإلكتروني غير صحيح. صححه، أو امسحه للإرسال بدونه. |
| 693 | `feedback_offline` | Couldn’t send: your phone seems to be offline. Your message is still here; try again when you’re connected. | تعذّر الإرسال: يبدو أن هاتفك غير متصل. رسالتك لا تزال هنا؛ حاول مرة أخرى عند الاتصال. |
| 694 | `feedback_too_large` | That’s too large to send. Remove a picture, or add a smaller one, and try again. | الحجم كبير جدًا للإرسال. أزل صورة، أو أضف صورة أصغر، وحاول مرة أخرى. |
| 695 | `feedback_unsupported_image` | One of the pictures couldn’t be read. Remove it and try again. | تعذّرت قراءة إحدى الصور. أزلها وحاول مرة أخرى. |
| 696 | `feedback_try_later` | Too many reports right now. Try again in a little while. | هناك تقارير كثيرة جدًا الآن. حاول مرة أخرى بعد قليل. |
| 697 | `feedback_unavailable` | Feedback is unavailable in this version of Hex. | الملاحظات غير متاحة في هذا الإصدار من Hex. |
| 698 | `feedback_failed` | Couldn’t send your feedback. Try again in a little while. | تعذّر إرسال ملاحظاتك. حاول مرة أخرى بعد قليل. |
| 699 | `feedback_thanks_title` | Thanks for your feedback | شكرًا على ملاحظاتك |
| 700 | `feedback_thanks_email` | It’s with the Hex team. If they reply, you’ll get an email at %1$s, and you’ll need to confirm your address once from that email. Nothing has been emailed yet. | وصلت إلى فريق Hex. إذا ردوا، ستتلقى بريدًا إلكترونيًا على %1$s، وستحتاج إلى تأكيد عنوانك مرة واحدة من ذلك البريد. لم يُرسل أي بريد إلكتروني بعد. |
| 701 | `feedback_thanks_anonymous` | It’s with the Hex team. You didn’t add an email, so it was sent anonymously and can’t be answered. | وصلت إلى فريق Hex. لم تضف بريدًا إلكترونيًا، لذا أُرسلت مجهولة الهوية ولا يمكن الرد عليها. |
| 702 | `feedback_thanks` | It’s with the Hex team. | وصلت إلى فريق Hex. |

## 5. `strings_emoji.xml` — عناوين أقسام الرموز التعبيرية

| # | المفتاح (key) | English | العربية |
|---:|---|---|---|
| 703 | `emoji_category_recent` | Recently used | المستخدمة مؤخرًا |
| 704 | `emoji_category_emotions` | Smileys and emotions | الوجوه المبتسمة والمشاعر |
| 705 | `emoji_category_people` | People | الأشخاص |
| 706 | `emoji_category_animals_nature` | Animals and nature | الحيوانات والطبيعة |
| 707 | `emoji_category_food_drink` | Food and drink | الطعام والشراب |
| 708 | `emoji_category_travel_places` | Travel and places | السفر والأماكن |
| 709 | `emoji_category_activity` | Activities and events | الأنشطة والفعاليات |
| 710 | `emoji_category_objects` | Objects | الأشياء |
| 711 | `emoji_category_symbols` | Symbols | الرموز |
| 712 | `emoji_category_flags` | Flags | الأعلام |

---

## ملاحظات المراجعة

- طُبّقت مراجعة الترجمة الكاملة (مراجعة «التعليق على الترجمة»): تهريب XML في مفاتيح مثل `keyboard_page_symbols`، وعلامتا التنصيص في `language_list_separator`، وصيغ الجمع الست لكل `<plurals>`، وتوحيد المصطلحات (التصحيحات، تفعيل، تنقيح ما أقوله، انبثاق المفاتيح، النص الناتج، منقّح…)، وإصلاح التذكير/التأنيث والتراكيب الحرفية.
- أضيفت صيغ الجمع الكاملة (`zero`, `one`, `two`, `few`, `many`, `other`) لكل صيغ الجمع العربية مع إبقاء كل الـ placeholders في جميع الصيغ؛ الجدول أعلاه يعرض صيغ الإنجليزية مع مقابلها العربي لكل صيغة متاحة في الإنجليزية.
- النصوص التي بقيت بالإنجليزية عمدًا: أسماء العلامات والمنتجات (`Hex`, `OpenCode`, `OpenCode Go`, `OpenCode Models`, `Labs`, `Whisper`, `SwiftKey`, `Gboard`, `Android`, `Wi-Fi`)، وأسماء المفاتيح الفنية (`Shift`, `Caps lock`, `Tab`)، ورموز لوحات المفاتيح (`ABC`, `123`, `=<`, `{&=`) — إن رغبت بتعريب أسماء المفاتيح يمكن تعديلها.
- الأوامر الصوتية في `dictation_format_lists_detail` و`dictation_spoken_punctuation_detail` بقيت بالإنجليزية (`first, second`, `bullet`, `comma`, `question mark`) لأن محرك الإملاء يتعرّف عليها بالإنجليزية؛ إذا أضيف دعم لأوامر عربية لاحقًا فلتُحدَّث هذان النصان.
- أسماء المفاتيح لقارئ الشاشة (`keyboard_shift_on`, `keyboard_caps_lock_on`, `keyboard_tab`, `keyboard_caps_lock`, `keyboard_shift`) صارت معرّبة مع إبقاء الاسم الفني بين قوسين، بينما بقي النص الظاهر على زر Tab كما هو (`Tab`).
- النصوص الطويلة جدًا (سياسات الخصوصية، التشخيص) ترجمتها تفسيرية وقد تحتاج صياغة أدق من متحدث أصلي.


# Hex AR — مراجعة الترجمة العربية

هذا الملف يعرض كل النصوص العربية المستخدمة في واجهة **Hex AR** مقابل النص الإنجليزي الأصلي، لتسهيل المراجعة والتحسين.

- المصدر: `android/app/src/main/res/values/` (الإنجليزية) و `android/app/src/main/res/values-ar/` (العربية).
- عدد المدخلات: **979** مدخلاً (966 نصًا + 13 صيغة جمع) موزعة على 5 ملفات (إجمالي 1044 صفاً: 966 نصًا + 78 صيغة جمع عربية بالصيغ الست).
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
| 1 | `app_name` | Hex+ | Hex+ |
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
| 98 | `settings_arabic_layout` | Arabic keyboard layout | تخطيط لوحة المفاتيح العربية |
| 99 | `arabic_layout_default` | Arabic (Default) | العربي (الافتراضي) |
| 100 | `arabic_layout_default_detail` | Keyboard Pro default rows (11 / 11 / 10) with ط on row 2, ة and ى on row 3, and no Shift key | صفوف Keyboard Pro الافتراضية (11 / 11 / 10) مع ط في الصف الثاني وة وى في الثالث وبلا زر أحرف كبيرة |
| 101 | `arabic_layout_iphone` | iPhone | آيفون |
| 102 | `arabic_layout_iphone_detail` | Apple’s Arabic rows (11 / 11 / 9) with ة on row 2, ء at the start of row 3, and no Shift key | صفوف Apple العربية (11 / 11 / 9) مع ة في الثاني وء في بداية الثالث وبلا زر أحرف كبيرة |
| 103 | `arabic_layout_microsoft` | Microsoft | مايكروسوفت |
| 104 | `arabic_layout_microsoft_detail` | 12 / 11 / 9 rows with د at the end of row 1, ذ on row 2, ط on row 3, and no Shift key | صفوف 12 / 11 / 9 مع د في نهاية الأول وذ في الثاني وط في الثالث وبلا زر أحرف كبيرة |
| 105 | `arabic_layout_pc` | PC | الكمبيوتر |
| 106 | `arabic_layout_pc_detail` | 12 / 11 / 9 computer rows with د on row 1, ط on row 2, ذ on row 3, and ئ / لا hints, no Shift key | صفوف الكمبيوتر 12 / 11 / 9 مع د في الأول وط في الثاني وذ في الثالث وتلميحات ئ و لا وبلا زر أحرف كبيرة |
| 107 | `arabic_layout_arabic2` | Arabic 2 (PC) | العربية 2 (PC) |
| 108 | `arabic_layout_arabic2_detail` | 10 / 10 / 9 compact rows (ث at row 3 end); ء، ؤ، ى on long-press of ا، و، ي, no Shift key | صفوف مدمجة 10 / 10 / 9 (ث في نهاية الثالث)؛ ء و ؤ و ى بالضغط المطوّل على ا و و و ي، وبلا زر أحرف كبيرة |
| 109 | `settings_arabic_harakat_key` | Arabic diacritics key (◌َ / ◌ُ) | مفتاح التشكيل (◌َ / ◌ُ) |
| 110 | `settings_arabic_harakat_key_detail` | Shows the visible ◌َ key (with ◌ُ hint) at the end of row 3; long-press opens all harakat | إظهار مفتاح التشكيل الظاهر ◌َ (بتلميح ◌ُ) في نهاية الصف الثالث؛ الضغط المطوّل يفتح جميع الحركات |
| 111 | `settings_arabic_key_hints` | Arabic key hints | تلميحات المفاتيح العربية |
| 112 | `settings_arabic_key_hints_detail` | Show hamzas (أ، ؤ، ئ، لا), digits, symbols and punctuation hints on Arabic keys | إظهار الهمزات (أ، ؤ، ئ، لا) والأرقام والرموز وعلامات الترقيم في أعلى المفاتيح العربية |
| 113 | `settings_arabic_latin_digits` | Latin digits on Arabic keyboard | أرقام لاتينية في الكيبورد العربي |
| 114 | `settings_arabic_latin_digits_detail` | Use 1234567890 and % on the Arabic keyboard instead of ١٢٣٤٥٦٧٨٩٠ and ٪ (digits only; Arabic punctuation ، ؛ ؟ stays) | استخدام 1234567890 و % بدلًا من ١٢٣٤٥٦٧٨٩٠ و ٪ في الأرقام فقط؛ مع بقاء علامات الترقيم العربية ، ؛ ؟ |
| 115 | `settings_layout_follows` | Follows dictation · %1$s | يتبع الإملاء · %1$s |
| 116 | `settings_layout_automatic_detail` | Follows your dictation language | يتبع لغة الإملاء لديك |
| 117 | `settings_keyboard_height` | Height | الارتفاع |
| 118 | `keyboard_height_extra_short` | Extra short | قصير جدًا |
| 119 | `keyboard_height_short` | Short | قصير |
| 120 | `keyboard_height_mid_short` | Mid-short | دون المتوسط |
| 121 | `keyboard_height_normal` | Normal | عادي |
| 122 | `keyboard_height_mid_tall` | Mid-tall | فوق المتوسط |
| 123 | `keyboard_height_tall` | Tall | طويل |
| 124 | `keyboard_height_extra_tall` | Extra tall | طويل جدًا |
| 125 | `settings_space_slide` | Space bar slide | سحب شريط المسافة |
| 126 | `space_slide_language` | Switch language | تبديل اللغة |
| 127 | `space_slide_language_detail` | Slide horizontally to switch between Arabic and English. Hold still to move the cursor | اسحب أفقيًا للتبديل بين العربية والإنجليزية، واضغط مطوّلًا لتحريك المؤشر |
| 128 | `space_slide_cursor` | Move the cursor | تحريك المؤشر |
| 129 | `space_slide_cursor_detail` | Slide across the space bar to move the cursor along the line | اسحب على شريط المسافة لتحريك المؤشر على السطر |
| 130 | `settings_globe_key` | Globe key in place of emoji | زر الكرة الأرضية مكان الإيموجي |
| 131 | `settings_globe_key_detail` | Tap to switch language, hold to open emoji | انقر لتبديل اللغة، واضغط مطوّلًا لفتح الإيموجي |
| 132 | `settings_autocorrect` | Autocorrect | التصحيح التلقائي |
| 133 | `settings_autocorrect_detail` | Fixes typos when you press space | يصحح الأخطاء المطبعية عند الضغط على مفتاح المسافة |
| 134 | `settings_spatial` | Spatial autocorrect | التصحيح التلقائي المكاني |
| 135 | `settings_spatial_detail` | Uses where you tap to fix typos | يستخدم مكان نقرك لتصحيح الأخطاء المطبعية |
| 136 | `settings_swipe` | Swipe typing | الكتابة بالسحب |
| 137 | `settings_swipe_detail` | Slide across a word’s letters to type it | اسحب إصبعك عبر أحرف الكلمة لكتابتها |
| 138 | `settings_swear_words` | Suggest swear words | اقتراح الشتائم |
| 139 | `settings_swear_words_detail` | Slurs are never suggested | لا تُقترح الألفاظ العنصرية أو المهينة أبدًا |
| 140 | `settings_personal_dictionary` | Personal dictionary | القاموس الشخصي |
| 141 | `settings_personal_dictionary_detail` | Words autocorrect keeps and suggests | الكلمات التي يحتفظ بها التصحيح التلقائي ويقترحها |
| 142 | `settings_popups` | Key pop-ups | انبثاق المفاتيح |
| 143 | `settings_popups_detail` | Shows the letter above your finger | يعرض الحرف فوق إصبعك |
| 144 | `settings_haptics` | Haptics | الاهتزاز اللمسي |
| 145 | `settings_haptics_detail` | A light tap as you press Hex’s keys | اهتزازة خفيفة عند الضغط على مفاتيح Hex |
| 146 | `settings_test_keyboard` | Test keyboard… | اختبار لوحة المفاتيح… |
| 147 | `settings_privacy_line` | Your voice and words stay on this phone | يبقى صوتك وكلماتك على هذا الهاتف |
| 148 | `settings_privacy_detail` | Hex turns speech into text on this phone and never uploads your voice or what you type with its keyboard. It keeps no keystrokes or transcripts. | يحوّل Hex الكلام إلى نص على هذا الهاتف ولا يرفع صوتك أو ما تكتبه بلوحة مفاتيحه إلى أي مكان، ولا يحتفظ بأي ضغطات مفاتيح أو نصوص. |
| 149 | `settings_privacy_labs` | Some labs keep something on this phone, only once you turn them on, and never send it: | تحتفظ بعض الميزات التجريبية في المختبرات ببيانات على هذا الهاتف بعد تفعيلها فقط، ولا ترسلها أبدًا: |
| 150 | `settings_privacy_lab_fixes` | The word pairs you corrected after dictating. Delete what Hex learned in Labs removes them. | أزواج الكلمات التي صحّحتها بعد الإملاء. يمكن إزالتها عبر «حذف ما تعلّمه Hex» في المختبرات. |
| 151 | `settings_privacy_lab_touch` | An average of where you tap each key. Delete what Hex learned in Labs removes it. | متوسط موضع نقرك على كل مفتاح. يمكن إزالته عبر «حذف ما تعلّمه Hex» في المختبرات. |
| 152 | `settings_privacy_lab_fast_taps` | One number for how much looser fast taps are read, tuned from the autocorrections you undo and the fixes you pick. Turning it off, or Delete what Hex learned in Labs, resets it. | رقم واحد لمقدار التسامح في قراءة النقرات السريعة، يُضبط من التصحيحات التلقائية التي تتراجع عنها والتصحيحات التي تختارها. يؤدي إيقاف الميزة، أو «حذف ما تعلّمه Hex» في المختبرات، إلى إعادة ضبطه. |
| 153 | `settings_privacy_lab_model` | Only how long your recent dictations took to transcribe against how long you spoke, and a few counts, never words or audio. Turning it off deletes them. | فقط المدة التي استغرقتها إملاءاتك الأخيرة في التحويل إلى نص مقارنة بمدة تحدثك، وبعض الإحصاءات الرقمية، دون حفظ أي كلمات أو صوت أبدًا. يؤدي إيقاف الميزة إلى حذفها. |
| 154 | `settings_privacy_lab_clipboard` | Reads what you copy and keeps the last 20 texts, each for an hour unless you pin it, skipping text an app marks as sensitive and anything copied while a password field is open. Turning it off deletes them. | يقرأ ما تنسخه ويحتفظ بآخر 20 نصًا، لمدة ساعة لكل نص ما لم تثبّته، مع تجاهل النص الذي يحدده أي تطبيق على أنه حساس وأي شيء يُنسخ أثناء فتح حقل كلمة مرور. يؤدي إيقاف الميزة إلى حذفها. |
| 155 | `settings_privacy_lab_words` | The words from a file you choose to import. Turning it off stops the suggestions; Remove imported words deletes them. | الكلمات من ملف تختار استيراده. يؤدي إيقافه إلى إيقاف الاقتراحات؛ ويؤدي «إزالة الكلمات المستوردة» إلى حذفها. |
| 156 | `settings_privacy_lab_learned` | Words you keep as typed, added to Android’s personal dictionary, which other keyboards can read too. Remove them there, or tap the line Hex shows when it adds one; uninstalling Hex leaves them. | الكلمات التي تُبقيها كما كتبتها، وتُضاف إلى القاموس الشخصي في Android، الذي يمكن للوحات المفاتيح الأخرى قراءته أيضًا. أزلها من هناك، أو انقر على الشريط الذي يعرضه Hex عند إضافة كلمة؛ إلغاء تثبيت Hex لا يحذفها. |
| 157 | `settings_privacy_speech_recognizer` | Speech recognizer for apps, in Labs, dictates on this phone when an app asks Android’s speech recognizer for Hex, and gives the text to that app, which handles it under its own policy. Hex keeps no recording or copy. | ميزة «التعرّف على الكلام للتطبيقات» في المختبرات تُملي على هذا الهاتف عندما يطلب تطبيق من محرّك التعرّف على الكلام في Android استخدام Hex، وتسلّم النص لذلك التطبيق ليتعامل معه وفق سياسته الخاصة. لا يحتفظ Hex بأي تسجيل أو نسخة. |
| 158 | `settings_privacy_speech_requests` | Answer apps’ speech requests, in Labs, dictates on this phone when an app or another keyboard asks for voice input and gives the text to that app, which handles it under its own policy. Hex keeps no recording or copy. | ميزة «الاستجابة لطلبات الكلام من التطبيقات» في المختبرات تُملي على هذا الهاتف عندما يطلب تطبيق أو لوحة مفاتيح أخرى إدخالًا صوتيًا، وتسلّم النص لذلك التطبيق ليتعامل معه وفق سياسته الخاصة. لا يحتفظ Hex بأي تسجيل أو نسخة. |
| 159 | `settings_privacy_feedback` | Feedback leaves the phone only when you tap Send in Send feedback: then your message, the pictures you keep, your email if you add one and details about Hex and this phone go to Anomaly’s feedback inbox (Bellhop). Your dictations, recordings, vocabulary and corrections are never included. | تغادر الملاحظات الهاتف فقط عند النقر على «إرسال» في «إرسال ملاحظات»: عندئذ تُرسل رسالتك، والصور التي تُبقيها، وبريدك الإلكتروني إذا أضفته، وتفاصيل عن Hex وهذا الهاتف إلى صندوق ملاحظات Anomaly (Bellhop). لا تُضمَّن إملاءاتك وتسجيلاتك ومفرداتك وتصحيحاتك أبدًا. |
| 160 | `settings_privacy_updates` | To find updates, Hex+ checks its GitHub release metadata when you open the app and at most once a day from the keyboard. That check sends no personal data or settings (GitHub sees your connection address, as with any website). Updates download directly inside Hex+ over HTTPS, are verified by SHA-256, and install through Android’s own package installer after checking the app signature. Turn automatic checks off with “Check for updates automatically”. | للبحث عن التحديثات، يتحقق Hex+ من بيانات إصداره على GitHub عند فتح التطبيق وبحد أقصى مرة واحدة يوميًا من لوحة المفاتيح. لا يُرسل هذا الفحص أي بيانات شخصية أو إعدادات (يرى GitHub عنوان الاتصال كما في أي موقع ويب). تُنزَّل التحديثات مباشرةً داخل Hex+ عبر HTTPS، وتُتحقق عبر SHA-256، ثم تُثبَّت من مثبّت حزم Android الرسمي بعد التحقق من توقيع التطبيق. يمكن إيقاف الفحص التلقائي من «التحقق من التحديثات تلقائيًا». |
| 161 | `settings_privacy_banking` | Banking apps, in Settings › Keyboard, switch temporarily to the phone’s keyboard when a chosen banking app opens so the bank’s security check accepts input. Hex+ remembers only the package names you choose and the target keyboard id, on this phone; it never sends them and does not read what you type in the bank. | ميزة «تطبيقات البنوك» في الإعدادات › لوحة المفاتيح تبدّل مؤقتًا إلى كيبورد الهاتف عند فتح تطبيق بنكي مختار حتى يقبل البنك الإدخال. لا يحفظ Hex+ سوى أسماء الحزم التي تختارها ومعرّف الكيبورد الهدف على هذا الهاتف، ولا يرسلها ولا يقرأ ما تكتبه في البنك. |
| 162 | `settings_privacy_policy` | Privacy policy | سياسة الخصوصية |
| 163 | `settings_licences` | Open-source licences | تراخيص المصادر المفتوحة |
| 164 | `settings_ai` | AI | الذكاء الاصطناعي |
| 165 | `settings_labs` | Labs | المختبرات |
| 166 | `labs_intro` | Experimental features grouped by category — enable only what you need. | ميزات تجريبية اختيارية مقسّمة حسب الوظيفة — فعّل ما تحتاجه فقط. |
| 167 | `labs_active_count` | %1$d on | مفعّل: %1$d |
| 168 | `labs_cat_dictation` | Dictation &amp; voice | الإملاء والصوت |
| 169 | `labs_cat_dictation_detail` | Models, learned fixes, signature, sounds &amp; voice modes | النماذج، التعلّم من التصحيحات، التوقيع، الأصوات وأوضاع الصوت |
| 170 | `labs_cat_appearance` | Keys &amp; appearance | المفاتيح والمظهر |
| 171 | `labs_cat_appearance_detail` | Number row, letter symbols, colors, height, click &amp; vibration | صف الأرقام، رموز الحروف، الألوان، الارتفاع، الصوت والاهتزاز |
| 172 | `labs_cat_clipboard` | Clipboard, tools &amp; emoji | الحافظة والأدوات والإيموجي |
| 173 | `labs_cat_clipboard_detail` | Clipboard history, OTP codes, strip tools &amp; emoji search | سجل الحافظة، رموز التحقق، أدوات الشريط، وبحث الإيموجي |
| 174 | `labs_cat_typing` | Smart typing &amp; gestures | الكتابة الذكية والإيماءات |
| 175 | `labs_cat_typing_detail` | Hold delay, hold space, delete words, punctuation &amp; adaptive touch | مدة الضغط، المسافة، حذف الكلمات، الترقيم، واللمس المتكيّف |
| 176 | `labs_cat_hardware` | Hardware keyboard &amp; extras | لوحة المفاتيح الخارجية والتجربة |
| 177 | `labs_cat_hardware_detail` | Bluetooth/USB keyboard shortcuts &amp; Home practice box | كيبورد Bluetooth/USB وتجربة الكتابة في الشاشة الرئيسية |
| 178 | `labs_section_dictation_models` | Dictation &amp; models | الإملاء والنماذج |
| 179 | `labs_section_voice_modes` | Voice modes &amp; apps | أوضاع الصوت والتطبيقات |
| 180 | `labs_section_keys_layout` | Keys &amp; layout | المفاتيح والتخطيط |
| 181 | `labs_section_look_feel` | Appearance, sound &amp; haptics | المظهر والصوت والاهتزاز |
| 182 | `labs_section_clipboard` | Clipboard &amp; autofill | الحافظة والملء التلقائي |
| 183 | `labs_section_strip_tools` | Strip tools | أدوات الشريط |
| 184 | `labs_section_emoji` | Emoji | الإيموجي |
| 185 | `labs_section_gestures` | Gestures &amp; long press | الإيماءات والضغط المطوّل |
| 186 | `labs_section_punctuation` | Punctuation &amp; spacing | الترقيم والمسافات |
| 187 | `labs_section_learning` | Learning &amp; touch accuracy | التعلّم ودقة اللمس |
| 188 | `labs_dictation` | Dictation | الإملاء |
| 189 | `fast_english` | Faster English dictation | إملاء إنجليزي أسرع |
| 190 | `fast_english_detail` | Several times faster after a one-time %1$d MB download. Other languages are unchanged. | أسرع بعدة أضعاف بعد تنزيل لمرة واحدة بحجم %1$d ميجابايت. اللغات الأخرى دون تغيير. |
| 191 | `fast_english_download` | Download %1$d MB | تنزيل %1$d ميجابايت |
| 192 | `fast_english_loading` | Downloading %1$d MB · %2$d%% | جارٍ تنزيل %1$d ميجابايت · %2$d%% |
| 193 | `fast_english_ready` | Ready · %1$d MB | جاهز · %1$d ميجابايت |
| 194 | `fast_english_delete` | Delete download | حذف التنزيل |
| 195 | `fast_english_stopped` | Download stopped | توقف التنزيل |
| 196 | `fast_english_no_connection` | No connection | لا يوجد اتصال |
| 197 | `fast_english_no_space` | Not enough storage | المساحة غير كافية |
| 198 | `fast_english_in_use` | English uses faster dictation (Labs). | تستخدم الإنجليزية الإملاء الأسرع (المختبرات). |
| 199 | `fast_english_waiting_wifi` | %1$d MB. Starts by itself on Wi-Fi. | %1$d ميجابايت. يبدأ تلقائيًا عبر Wi-Fi. |
| 200 | `fast_english_chosen` | English uses faster dictation, chosen for this phone. | تستخدم الإنجليزية الإملاء الأسرع (تم اختياره تلقائيًا لهذا الهاتف). |
| 201 | `fast_english_chosen_waiting` | Faster English dictation chosen for this phone: %1$d MB, starts by itself on Wi-Fi. | تم اختيار الإملاء الإنجليزي الأسرع لهذا الهاتف: %1$d ميجابايت، يبدأ تلقائيًا عبر Wi-Fi. |
| 202 | `fast_english_chosen_loading` | Faster English dictation chosen for this phone: downloading %1$d MB · %2$d%% | تم اختيار الإملاء الإنجليزي الأسرع لهذا الهاتف: جارٍ تنزيل %1$d ميجابايت · %2$d%% |
| 203 | `fast_english_chosen_problem` | Faster English dictation chosen for this phone: %1$s | تم اختيار الإملاء الإنجليزي الأسرع لهذا الهاتف: %1$s |
| 204 | `pick_model` | Pick the English model for this phone | اختيار النموذج الإنجليزي لهذا الهاتف |
| 205 | `pick_model_detail` | If English dictation is slow here, Hex downloads its faster English model (%1$d MB) on Wi-Fi and uses it. | إذا كان الإملاء الإنجليزي بطيئًا هنا، ينزّل Hex نموذجه الإنجليزي الأسرع (%1$d ميجابايت) عبر Wi-Fi ويستخدمه. |
| 206 | `listen_for_language` | Automatic listens for the language | تعرّف الوضع «تلقائي» على اللغة |
| 207 | `listen_for_language_detail` | Dictates in the language you speak, out of your keyboard’s and phone’s languages. | يملي باللغة التي تتحدث بها، من ضمن لغات لوحة المفاتيح والهاتف. |
| 208 | `learn_fixes` | Learn from my fixes | التعلّم من تصحيحاتي |
| 209 | `learn_fixes_detail` | Learns from words you correct right after dictating. Stays on this phone; only word pairs, counts and when you last made each fix are kept. | يتعلّم من الكلمات التي تصحّحها فور الإملاء. يبقى على هذا الهاتف؛ ولا تُحفظ سوى أزواج الكلمات وعدد مرات تكرارها ووقت آخر تصحيح لكل منها. |
| 210 | `learn_fixes_count` | Corrected %1$d times | عدد التصحيحات: %1$d |
| 211 | `learn_fixes_empty` | Nothing learned yet. Fix the same word twice and Hex remembers it. | لم يتعلّم Hex شيئًا بعد. صحّح الكلمة نفسها مرتين وسيتذكرها. |
| 212 | `learn_fixes_delete` | Delete what Hex learned | حذف ما تعلّمه Hex |
| 213 | `learn_fixes_delete_confirm` | Delete everything Hex learned? | حذف كل ما تعلّمه Hex؟ |
| 214 | `learn_fixes_delete_action` | Delete | حذف |
| 215 | `learn_fixes_cancel` | Cancel | إلغاء |
| 216 | `labs_output` | Output | النص الناتج |
| 217 | `labs_keyboard` | Keyboard | لوحة المفاتيح |
| 218 | `emoji_suggestions` | Emoji suggestions | اقتراحات الرموز التعبيرية |
| 219 | `emoji_suggestions_detail` | Show an emoji for the English word you type, such as 😊 for “smile” | إظهار رمز تعبيري للكلمة الإنجليزية التي تكتبها، مثل 😊 لكلمة «smile» |
| 220 | `signature` | Signature | التوقيع |
| 221 | `signature_detail` | Add a line to the end of each dictation, such as “Sent from Hex” | إضافة سطر إلى نهاية كل إملاء، مثل «Sent from Hex» |
| 222 | `signature_one_line` | Use one line | استخدم سطرًا واحدًا |
| 223 | `signature_too_long` | Use 200 characters or fewer | استخدم 200 حرف أو أقل |
| 224 | `signature_same_line` | Put it on the same line | وضعه على السطر نفسه |
| 225 | `letter_symbols` | Symbols on letter keys | رموز على مفاتيح الأحرف |
| 226 | `letter_symbols_detail` | Hold a letter to type a symbol, like m for ? | اضغط مطولًا على حرف لكتابة رمز، مثل m لكتابة ? |
| 227 | `number_row` | Number row | صف الأرقام |
| 228 | `number_row_detail` | Shows 1–0 above the letters | يعرض 1–0 فوق الأحرف |
| 229 | `local_currency` | Local currency | العملة المحلية |
| 230 | `local_currency_detail` | Uses your region’s currency on the ?123 page and d’s held symbol instead of $ | يستخدم عملة منطقتك في صفحة ?123 ورمز الضغط المطوّل على حرف d بدلًا من $ |
| 231 | `keyboard_tools` | Keyboard tools | أدوات لوحة المفاتيح |
| 232 | `keyboard_tools_detail` | Emoji, paste, settings and undo in the suggestion strip | الرموز التعبيرية واللصق والإعدادات والتراجع في شريط الاقتراحات |
| 233 | `tools_between_words` | Keyboard tools between words | أدوات لوحة المفاتيح بين الكلمات |
| 234 | `tools_between_words_detail` | With Keyboard tools on, the tools show after a sentence ends instead of words to start the next one, and a key at the start of the strip swaps the next words for the tools. Typing brings the words back. | عند تفعيل «أدوات لوحة المفاتيح»، تظهر الأدوات بعد انتهاء الجملة بدلًا من اقتراحات بداية الجملة التالية، ويتيح مفتاح في بداية الشريط التبديل بين الاقتراحات والأدوات. وتعود الاقتراحات تلقائيًا عند الكتابة. |
| 235 | `smart_quotes` | Smart quotes | علامات الاقتباس الذكية |
| 236 | `smart_quotes_detail` | Types ’ ‘ “ ” for \' and \" | يكتب ’ ‘ “ ” بدلًا من \' و\" |
| 237 | `swipe_delete_letters` | Delete swiped words letter by letter | حذف كلمات السحب حرفًا بحرف |
| 238 | `swipe_delete_letters_detail` | Delete after a swipe removes one letter, not the word | مفتاح الحذف بعد الكتابة بالسحب يزيل حرفًا واحدًا بدلًا من الكلمة كاملة |
| 239 | `hold_space` | Hold space | الضغط المطول على المسافة |
| 240 | `hold_space_detail` | What holding the space bar still does, then slide to move the cursor as before | ما يفعله الضغط المطوّل الثابت على مفتاح المسافة، مع بقاء السحب لتحريك المؤشر كما كان |
| 241 | `hold_space_languages` | Change language | تغيير اللغة |
| 242 | `hold_space_languages_detail` | The dictation language list opens as you hold, as before | تُفتح قائمة لغات الإملاء أثناء الضغط المطول، كما كان |
| 243 | `hold_space_cursor_choice` | Move the cursor | تحريك المؤشر |
| 244 | `hold_space_cursor_detail_choice` | The key is a trackpad while you hold it. Change language from the Hex menu | يصبح المفتاح لوحة تتبع أثناء الضغط المطول. غيّر اللغة من قائمة Hex |
| 245 | `hold_space_dictation` | Dictate | الإملاء |
| 246 | `hold_space_dictation_detail` | Hex listens while you hold the key and writes when you lift | يستمع Hex أثناء ضغطك على المفتاح ويكتب عند رفع إصبعك |
| 247 | `hold_delay` | Hold delay | مدة الضغط المطوّل |
| 248 | `hold_delay_detail` | How long to hold a key before its accents and symbols, or the space bar’s hold, kick in | مدة الضغط المطوّل على مفتاح قبل ظهور أحرفه البديلة ورموزه، أو تفعيل الضغط المطوّل على مفتاح المسافة |
| 249 | `hold_delay_very_short` | Very short | قصير جدًا |
| 250 | `hold_delay_short` | Short | قصير |
| 251 | `hold_delay_default` | Default | افتراضي |
| 252 | `hold_delay_long` | Long | طويل |
| 253 | `hold_delay_custom` | Custom | مخصص |
| 254 | `hold_delay_millis` | %d ms | %d مللي ثانية |
| 255 | `emoji_search` | Emoji search | البحث عن الرموز التعبيرية |
| 256 | `emoji_search_detail` | Adds a search bar to the emoji panel: type an English word, like “laugh”, to find one | يضيف شريط بحث إلى لوحة الرموز التعبيرية: اكتب كلمة إنجليزية، مثل «laugh»، للعثور على رمز |
| 257 | `emoji_favourites` | Emoji favourites | الرموز التعبيرية المفضلة |
| 258 | `emoji_favourites_detail` | A row above the emoji picker: the emoji you pin first, then the ones you use most. Hold an emoji in the row to pin it or unpin it | صف فوق لوحة الرموز التعبيرية: الرموز التي تثبّتها أولًا، ثم الأكثر استخدامًا. اضغط مطولًا على رمز في الصف لتثبيته أو إلغاء تثبيته |
| 259 | `emoji_favourites_hold_pin` | %1$s, hold to pin | %1$s، اضغط مطولًا للتثبيت |
| 260 | `emoji_favourites_hold_unpin` | %1$s, favourite, hold to unpin | %1$s، مفضل، اضغط مطولًا لإلغاء التثبيت |
| 261 | `imported_words` | SwiftKey words | كلمات SwiftKey |
| 262 | `imported_words_detail` | Suggests the words SwiftKey learned from you, from its export. Stays on this phone. | يقترح الكلمات التي تعلّمها SwiftKey منك عبر ملف التصدير الخاص به. تبقى على هذا الهاتف. |
| 263 | `imported_words_import` | Import words… | استيراد الكلمات… |
| 264 | `imported_words_import_detail` | The ZIP from SwiftKey’s data portal (View data › Export all), or a plain list of words | ملف ZIP من بوابة بيانات SwiftKey (عرض البيانات › تصدير الكل)، أو قائمة كلمات عادية |
| 265 | `imported_words_none` | No words found in this file | لم يُعثر على كلمات في هذا الملف |
| 266 | `imported_words_remove` | Remove imported words | إزالة الكلمات المستوردة |
| 267 | `imported_words_remove_confirm` | Remove imported words? | إزالة الكلمات المستوردة؟ |
| 268 | `imported_words_remove_action` | Remove | إزالة |
| 269 | `imported_words_added` [one] | Added %s new word. | تمت إضافة كلمة جديدة واحدة (%s). |
| 270 | `imported_words_added` [other] | Added %s new words. | تمت إضافة %s كلمة جديدة. |
| 271 | `imported_words_added` [zero] | — (other: Added %s new words.) | تمت إضافة %s كلمة جديدة. |
| 272 | `imported_words_added` [two] | — (other: Added %s new words.) | تمت إضافة كلمتين جديدتين (%s). |
| 273 | `imported_words_added` [few] | — (other: Added %s new words.) | تمت إضافة %s كلمات جديدة. |
| 274 | `imported_words_added` [many] | — (other: Added %s new words.) | تمت إضافة %s كلمة جديدة. |
| 275 | `imported_words_already` [one] | %s was already here. | كلمة واحدة (%s) موجودة مسبقًا. |
| 276 | `imported_words_already` [other] | %s were already here. | %s كلمة موجودة مسبقًا. |
| 277 | `imported_words_already` [zero] | — (other: %s were already here.) | %s كلمة موجودة مسبقًا. |
| 278 | `imported_words_already` [two] | — (other: %s were already here.) | كلمتان (%s) موجودتان مسبقًا. |
| 279 | `imported_words_already` [few] | — (other: %s were already here.) | %s كلمات موجودة مسبقًا. |
| 280 | `imported_words_already` [many] | — (other: %s were already here.) | %s كلمة موجودة مسبقًا. |
| 281 | `imported_words_full` [one] | %s left out: the list is full. | تم استبعاد كلمة واحدة (%s): القائمة ممتلئة. |
| 282 | `imported_words_full` [other] | %s left out: the list is full. | تم استبعاد %s كلمة: القائمة ممتلئة. |
| 283 | `imported_words_full` [zero] | — (other: %s left out: the list is full.) | تم استبعاد %s كلمة: القائمة ممتلئة. |
| 284 | `imported_words_full` [two] | — (other: %s left out: the list is full.) | تم استبعاد كلمتين (%s): القائمة ممتلئة. |
| 285 | `imported_words_full` [few] | — (other: %s left out: the list is full.) | تم استبعاد %s كلمات: القائمة ممتلئة. |
| 286 | `imported_words_full` [many] | — (other: %s left out: the list is full.) | تم استبعاد %s كلمة: القائمة ممتلئة. |
| 287 | `imported_words_kept` [one] | %s word imported | تم استيراد كلمة واحدة (%s) |
| 288 | `imported_words_kept` [other] | %s words imported | تم استيراد %s كلمة |
| 289 | `imported_words_kept` [zero] | — (other: %s words imported) | تم استيراد %s كلمة |
| 290 | `imported_words_kept` [two] | — (other: %s words imported) | تم استيراد كلمتين (%s) |
| 291 | `imported_words_kept` [few] | — (other: %s words imported) | تم استيراد %s كلمات |
| 292 | `imported_words_kept` [many] | — (other: %s words imported) | تم استيراد %s كلمة |
| 293 | `delete_words` | Delete words when held | حذف الكلمات عند الضغط المطول |
| 294 | `delete_words_detail` | A held Delete removes whole words, faster the longer you hold it | الضغط المطوّل على مفتاح الحذف (Delete) يزيل كلمات كاملة، وتزداد السرعة كلما طال الضغط |
| 295 | `delete_words_delay` | Initial delay | التأخير الأولي |
| 296 | `delete_words_delay_ms` | %1$d ms | %1$d مللي ثانية |
| 297 | `delete_words_speedup` | Acceleration | التسارع |
| 298 | `delete_words_speedup_percent` | %1$d%% | %1$d%% |
| 299 | `marks_take_fix_space` | Punctuation after autocorrect | الترقيم بعد التصحيح التلقائي |
| 300 | `marks_take_fix_space_detail` | A period or comma right after an autocorrection goes against the word | توضع النقطة أو الفاصلة مباشرة بعد التصحيح التلقائي ملاصقةً للكلمة |
| 301 | `marks_keep_space` | Space after punctuation | مسافة بعد الترقيم |
| 302 | `marks_keep_space_detail` | A comma or period right after a picked word goes against it with a space after it | توضع الفاصلة أو النقطة مباشرة بعد الكلمة المختارة ملاصقةً لها مع مسافة بعدها |
| 303 | `hold_click` | Click when a hold opens | نقرة عند ظهور خيارات الضغط المطوّل |
| 304 | `hold_click_detail` | With Haptics on, a held key clicks as its symbols or accents appear | عند تفعيل الاهتزاز اللمسي، يصدر المفتاح المضغوط مطولًا نقرة عند ظهور رموزه أو أحرفه البديلة |
| 305 | `slide_ticks` | Tick while sliding | نبضة أثناء السحب |
| 306 | `slide_ticks_detail` | With Haptics on, sliding on the space bar ticks for each character the cursor moves, and sliding from Delete for each word selected | عند تفعيل الاهتزاز اللمسي، يصدر السحب على مفتاح المسافة نبضة لكل حرف يتحركه المؤشر، والسحب من مفتاح الحذف (Delete) لكل كلمة يتم تحديدها |
| 307 | `closing_quote_takes_space` | Closing quotes take the space | إلصاق علامة الاقتباس الختامية بالكلمة |
| 308 | `closing_quote_takes_space_detail` | A closing quote typed while a quote is open goes against the word before it | علامة الاقتباس الختامية التي تُكتب أثناء فتح اقتباس تلتصق بالكلمة التي قبلها |
| 309 | `swiftkey_layout` | SwiftKey layout | تخطيط SwiftKey |
| 310 | `swiftkey_layout_detail` | SwiftKey\'s held symbols, bottom row and symbol pages; hold comma to talk | رموز الضغط المطوّل في SwiftKey، والصف السفلي، وصفحات الرموز؛ اضغط مطولًا على الفاصلة للتحدث |
| 311 | `compact_german` | Compact German layout | تخطيط ألماني مدمج |
| 312 | `compact_german_detail` | German QWERTZ without the ü, ö and ä keys; hold a, o or u for them | QWERTZ ألماني بدون مفاتيح ü وö وä؛ اضغط مطولًا على a أو o أو u لكتابتها |
| 313 | `hungarian_qwerty` | Hungarian QWERTY layout | تخطيط QWERTY هنغاري |
| 314 | `hungarian_qwerty_detail` | Hungarian on QWERTY instead of QWERTZ, the same held accents | الهنغارية على QWERTY بدلًا من QWERTZ، مع الأحرف المشكّلة نفسها عند الضغط المطوّل |
| 315 | `arabic_layout` | Arabic layout | التخطيط العربي |
| 316 | `arabic_layout_detail` | Adds العربية to Keyboard › Keyboard layout, with Apple\'s Arabic keys; letters type as tapped (no typing model yet) | يضيف العربية إلى لوحة المفاتيح › تخطيط لوحة المفاتيح، مع مفاتيح Apple العربية؛ تُكتب الأحرف مباشرة كما تضغط عليها (لا يوجد نموذج كتابة بعد) |
| 317 | `korean_layout` | Korean layout | التخطيط الكوري |
| 318 | `korean_layout_detail` | Adds 한국어 to Keyboard › Keyboard layout, with the 두벌식 keys; jamo join into syllables as you type (no typing model yet) | يضيف 한국어 إلى لوحة المفاتيح › تخطيط لوحة المفاتيح، مع مفاتيح 두벌식؛ تندمج أحرف «جامو» لتكوين مقاطع أثناء الكتابة (لا يوجد نموذج كتابة بعد) |
| 319 | `learn_words` | Learn new words | تعلّم كلمات جديدة |
| 320 | `learn_words_detail` | A word you keep as typed, when no dictionary knows it, joins your personal dictionary | الكلمة التي تُبقيها كما كتبتها، عندما لا يعرفها أي قاموس، تُضاف إلى قاموسك الشخصي |
| 321 | `fast_taps` | Looser fast taps | نقرات سريعة أكثر تسامحًا |
| 322 | `fast_taps_detail` | Reads quick taps with more room around each key. Tunes itself from the autocorrections you undo and the fixes you pick, on this phone. | يقرأ النقرات السريعة بمساحة أكبر حول كل مفتاح. يضبط نفسه من التصحيحات التلقائية التي تتراجع عنها والتصحيحات التي تختارها، على هذا الهاتف. |
| 323 | `letter_spaces` | Letters over the space bar as spaces | اعتبار الأحرف فوق المسافة مسافات |
| 324 | `letter_spaces_detail` | A letter tapped just above the space bar can be the space you missed, even several times in one word | يمكن اعتبار الحرف المضغوط فوق مفتاح المسافة مباشرةً مسافةً فاتتك، حتى لو تكرر ذلك عدة مرات في الكلمة نفسها |
| 325 | `shifted_words` | Whole word one key off | كلمة كاملة بإزاحة مفتاح واحد |
| 326 | `shifted_words_detail` | A word typed with your whole hand one key to the side can still be read as the word you meant | إذا كتبت كلمةً كاملةً ويدك مزاحة بمقدار مفتاح واحد إلى الجانب، يظل بإمكان Hex التعرّف على الكلمة التي قصدتها |
| 327 | `adaptive_touch` | Adaptive touch | اللمس التكيفي |
| 328 | `adaptive_touch_detail` | Learns where you tap each key. Stays on this phone and keeps averages, never what you type. | يتعلّم مواضع نقرك على كل مفتاح. تبقى البيانات على هذا الهاتف كمتوسطات فقط، ولا يحتفظ بما تكتبه أبدًا. |
| 329 | `adaptive_touch_learning` | Learning: %1$d of %2$d taps | التعلّم: %1$d من %2$d نقرة |
| 330 | `adaptive_touch_active` | Active, using your own key centres | نشط، ويعتمد على مراكز نقرك للمفاتيح |
| 331 | `adaptive_touch_reset` | Reset touch learning | إعادة ضبط تعلّم اللمس |
| 332 | `adaptive_touch_reset_confirm` | Reset touch learning? | إعادة ضبط تعلّم اللمس؟ |
| 333 | `adaptive_touch_reset_action` | Reset | إعادة ضبط |
| 334 | `clipboard_history` | Clipboard history | سجل الحافظة |
| 335 | `clipboard_history_detail` | Reads what you copy and keeps the last 20 texts on this phone, each for an hour unless you pin it. Skips text an app marks as sensitive. Turning it off deletes them. | يقرأ ما تنسخه ويحتفظ بآخر 20 نصًا على هذا الهاتف، لمدة ساعة لكل نص ما لم تثبّته. يتجاهل النص الذي يحدده أي تطبيق على أنه حساس. يؤدي إيقاف الميزة إلى حذفها. |
| 336 | `offer_copied` | Offer what I just copied | اقتراح ما نسخته للتو |
| 337 | `offer_copied_detail` | Shows the latest copied text or image thumbnail directly above the keyboard for 2 minutes. Tap to insert, or ✕ to hide. Works automatically without needing Clipboard history. | يعرض النص أو صورة (معاينة مصغّرة) المنسوخة خلال آخر دقيقتين مباشرة أعلى الكيبورد. انقر للإدراج، أو ✕ للإخفاء. يعمل تلقائيًا دون الحاجة لسجل الحافظة. |
| 338 | `clipboard_keys` | Clipboard keys | مفاتيح الحافظة |
| 339 | `clipboard_keys_detail` | Copy, paste and clipboard icons beside the Hex key. Copy takes the selected text, or the whole field when nothing is selected. Clipboard shows with Clipboard history on. Never in password fields. | أيقونات النسخ واللصق والحافظة بجوار مفتاح Hex. ينسخ زر النسخ النص المحدد، أو الحقل كاملًا عند عدم تحديد شيء. تظهر الحافظة عند تفعيل «سجل الحافظة»، ولا تظهر أبدًا في حقول كلمات المرور. |
| 340 | `password_manager_suggestions` | Password manager suggestions | اقتراحات مدير كلمات المرور |
| 341 | `password_manager_suggestions_detail` | Show logins, codes and cards from your autofill service in the suggestion strip | إظهار بيانات تسجيل الدخول والرموز والبطاقات من خدمة الملء التلقائي في شريط الاقتراحات |
| 342 | `voice_only_mode` | Voice-only mode | وضع الصوت فقط |
| 343 | `voice_only_detail` | Lets you switch to Hex just to dictate from another keyboard, such as Gboard, then switches back. Pick Voice only in Android’s keyboard switcher; if it isn’t listed, tick it under Hex in Android’s on-screen keyboard settings. | يتيح لك التبديل إلى Hex للإملاء فقط من لوحة مفاتيح أخرى، مثل Gboard، ثم العودة. اختر «الصوت فقط» في مبدّل لوحات المفاتيح في Android؛ وإذا لم يكن مدرجًا، ففعّله ضمن Hex في إعدادات لوحة المفاتيح على الشاشة في Android. |
| 344 | `speech_requests` | Answer apps’ speech requests | الاستجابة لطلبات الكلام من التطبيقات |
| 345 | `speech_requests_detail` | When another keyboard’s mic, such as SwiftKey’s, or an app asks Android for voice input, Hex listens and sends back the text. The first time, Android asks which app to use: choose Hex and Always. Gboard’s mic doesn’t ask Android, so it keeps Google’s voice typing: use Voice-only mode above instead. | عندما يطلب ميكروفون لوحة مفاتيح أخرى، مثل SwiftKey، أو تطبيق ما إدخالًا صوتيًا من Android، يستمع Hex ويعيد النص. في المرة الأولى، يسألك Android عن التطبيق الذي تريد استخدامه: اختر Hex ثم «دائمًا». ميكروفون Gboard لا يطلب ذلك من Android، فيبقى على الكتابة الصوتية من Google: استخدم «وضع الصوت فقط» أعلاه بدلًا من ذلك. |
| 346 | `voice_bar_from_menu` | Voice bar from the Hex menu | شريط الصوت من قائمة Hex |
| 347 | `voice_bar_from_menu_detail` | Adds Voice only to the Hex menu, which folds the keys into a small dictation bar in the same field | يضيف «الصوت فقط» إلى قائمة Hex، والذي يطوي المفاتيح إلى شريط إملاء صغير في الحقل نفسه |
| 348 | `voice_bar_first` | Open as the voice bar | الفتح كشريط صوت |
| 349 | `voice_bar_first_detail` | With Voice bar from the Hex menu on, the keyboard opens as the small dictation bar. Show keyboard brings the keys back until the keyboard closes. Password fields always get their keys. | عند تفعيل «شريط الصوت من قائمة Hex»، تُفتح لوحة المفاتيح كشريط إملاء صغير. يعيد زر «إظهار لوحة المفاتيح» المفاتيح إلى الظهور حتى إغلاقها. وتظهر لوحة المفاتيح كاملةً دائمًا في حقول كلمات المرور. |
| 350 | `hardware_keyboard` | Hardware keyboard | لوحة مفاتيح خارجية |
| 351 | `hardware_keyboard_detail` | With a Bluetooth or USB keyboard connected, keeps a strip with the mic and suggestions instead of hiding the keyboard, and corrects what you type on it | عند توصيل لوحة مفاتيح Bluetooth أو USB، يُبقي شريطًا يحتوي على الميكروفون والاقتراحات بدلًا من إخفاء لوحة المفاتيح، ويصحح ما تكتبه عليها |
| 352 | `hardware_shortcut` | Dictation shortcut | اختصار الإملاء |
| 353 | `hardware_shortcut_detail` | The keys that start and stop a dictation. Ctrl+Space is also Android\'s shortcut for switching keyboards, so pick another to keep that | المفاتيح التي تبدأ الإملاء وتوقفه. Ctrl+Space هو أيضًا اختصار Android لتبديل لوحات المفاتيح، لذا اختر اختصارًا آخر إن أردت الإبقاء عليه |
| 354 | `hardware_shortcut_ctrl_space` | Ctrl+Space | Ctrl+Space |
| 355 | `hardware_shortcut_ctrl_shift_space` | Ctrl+Shift+Space | Ctrl+Shift+Space |
| 356 | `hardware_shortcut_shift_space` | Shift+Space | Shift+Space |
| 357 | `hardware_shortcut_off` | None | بلا |
| 358 | `hardware_shortcut_hold` | Hold the shortcut to talk | اضغط مطولًا على الاختصار للتحدث |
| 359 | `hardware_shortcut_hold_detail` | Hold the shortcut while you speak and let go to put the text in. A quick press still starts hands-free dictation | اضغط مطولًا على الاختصار أثناء التحدث وارفع إصبعك لإدراج النص. الضغطة السريعة تبدأ الإملاء بدون استخدام اليدين |
| 360 | `hex_key_left` | Hex key on the left | مفتاح Hex على اليسار |
| 361 | `hex_key_left_detail` | Moves the Hex key you hold to talk to the left end of the suggestion strip | ينقل مفتاح Hex الذي تضغط عليه مطولًا للتحدث إلى الطرف الأيسر من شريط الاقتراحات |
| 362 | `volume_in_menu` | Volume in the Hex menu | مستوى الصوت في قائمة Hex |
| 363 | `volume_in_menu_detail` | Adds Volume to the Hex menu, which opens the phone’s volume controls | يضيف «مستوى الصوت» إلى قائمة Hex، الذي يفتح عناصر التحكم في مستوى صوت الهاتف |
| 364 | `recent_languages_first` | Recent languages first | اللغات الأخيرة أولًا |
| 365 | `recent_languages_first_detail` | Lists the languages you last picked in the Hex menu first, after Automatic | يعرض اللغات التي اخترتها مؤخرًا في قائمة Hex أولًا، بعد «تلقائي» |
| 366 | `silent_keys` | Silent keys | مفاتيح صامتة |
| 367 | `silent_keys_detail` | The keys make no click. Haptics and dictation sounds stay | لا تصدر المفاتيح صوت نقر. يبقى الاهتزاز اللمسي وأصوات الإملاء |
| 368 | `key_click_volume` | Key click volume | مستوى صوت نقر المفاتيح |
| 369 | `key_click_volume_detail` | Plays the key click at the level you set instead of the phone’s. Follows Touch sounds | يشغّل نقر المفاتيح بالمستوى الذي تحدده بدلًا من مستوى الهاتف. يتبع إعداد «أصوات اللمس» |
| 370 | `key_click_volume_percent` | %1$d%% | %1$d%% |
| 371 | `key_vibration` | Keypress vibration strength | قوة اهتزاز ضغطات المفاتيح |
| 372 | `key_vibration_detail` | Vibrates keypresses at the strength you set instead of the phone’s. Follows Haptics and touch feedback | يهتز مع ضغطات المفاتيح بالقوة التي تحددها بدلًا من قوة الهاتف. يتبع إعداد الاهتزاز والاستجابة اللمسية |
| 373 | `key_vibration_unsupported` | This phone can’t change vibration strength, so keys keep the default tap | لا يستطيع هذا الهاتف تغيير قوة الاهتزاز، لذا تحتفظ المفاتيح بالاهتزاز الافتراضي |
| 374 | `key_vibration_percent` | %1$d%% | %1$d%% |
| 375 | `custom_height` | Custom height | ارتفاع مخصص |
| 376 | `custom_height_detail` | Sets the keys’ height in 1% steps instead of Height’s steps, to match another keyboard exactly | يضبط ارتفاع المفاتيح بخطوات 1% بدلًا من خطوات «الارتفاع»، لمطابقة لوحة مفاتيح أخرى بدقة |
| 377 | `custom_height_percent` | %1$d%% | %1$d%% |
| 378 | `key_colors` | Key colors | ألوان المفاتيح |
| 379 | `key_color` | Color | اللون |
| 380 | `key_color_black` | Black | أسود |
| 381 | `key_color_white` | White | أبيض |
| 382 | `key_color_navy` | Navy | كحلي |
| 383 | `key_color_forest` | Forest | أخضر غابي |
| 384 | `key_color_ember` | Ember | جمري |
| 385 | `key_color_burgundy` | Burgundy | عنابي |
| 386 | `test_keyboard_on_home` | Test keyboard on Home | اختبار لوحة المفاتيح في الرئيسية |
| 387 | `test_keyboard_on_home_detail` | Puts the Test keyboard field on Home instead of the Keyboard page | يضع حقل «اختبار لوحة المفاتيح» في الرئيسية بدلًا من صفحة لوحة المفاتيح |
| 388 | `words_open_label` | Add to Hex | إضافة إلى Hex |
| 389 | `words_replacements` | Word replacements | استبدال الكلمات |
| 390 | `words_replacements_none` | Words Hex hears, and what to write instead | الكلمات التي يسمعها Hex، وما يُكتب بدلًا منها |
| 391 | `words_replacements_intro` | Hex writes these instead of the words it hears, matching whole words, up to 8. Yours win over fixes Hex learned. | يكتب Hex هذه الكلمات بدلًا مما يسمعه، بمطابقة كلمات كاملة (حتى 8 كلمات). وتكون الأولوية لقواعدك على التصحيحات التي تعلّمها Hex. |
| 392 | `words_heard_hint` | Words Hex hears | الكلمات التي يسمعها Hex |
| 393 | `words_write_hint` | What to write | ما يُكتب |
| 394 | `words_add` | Add | إضافة |
| 395 | `words_remove` | Remove | إزالة |
| 396 | `words_problem_no_letters` | The words Hex hears need a letter or digit. | تحتاج الكلمات التي يسمعها Hex إلى حرف أو رقم. |
| 397 | `words_problem_hidden` | This has a hidden character in it. | يحتوي هذا النص على حرف مخفي. |
| 398 | `words_problem_too_long` | Too long: up to 128 characters heard and 1,000 written. | طويل جدًا: حتى 128 حرفًا مسموعًا و1,000 حرف مكتوب. |
| 399 | `words_problem_too_many_words` | Up to 8 words heard. | حتى 8 كلمات مسموعة. |
| 400 | `words_problem_blank` | Write something. Removing words isn’t supported yet. | اكتب نصًا. حذف الكلمات بالاستبدال غير مدعوم بعد. |
| 401 | `words_problem_duplicate` | You already replace these words. | أنت تستبدل هذه الكلمات بالفعل. |
| 402 | `words_problem_full` | The list holds 1,000 replacements. | تستوعب القائمة 1,000 استبدال. |
| 403 | `words_file` | Words file | ملف الكلمات |
| 404 | `words_file_detail` | Open, share or save your words | افتح كلماتك أو شاركها أو احفظها |
| 405 | `words_open` | Open a words file… | فتح ملف كلمات… |
| 406 | `words_open_detail` | Check what a .hexwords file adds before anything changes | تحقق مما يضيفه ملف .hexwords قبل تغيير أي شيء |
| 407 | `words_export` | Export | تصدير |
| 408 | `words_include_learned` | Include fixes Hex learned | تضمين التصحيحات التي تعلّمها Hex |
| 409 | `words_include_learned_detail` | Adds the learned fixes in use, marked as learned | يضيف التصحيحات المتعلَّمة قيد الاستخدام، مع تمييزها بأنها متعلَّمة تلقائيًا |
| 410 | `words_share` | Share… | مشاركة… |
| 411 | `words_save` | Save to… | حفظ في… |
| 412 | `words_export_detail` | Exports your Custom vocabulary terms and Word replacements as hex-words.hexwords, which Hex on a Mac, a PC, an iPhone or an Android phone can open. | يصدّر مصطلحات «المفردات المخصصة» و«استبدال الكلمات» كملف hex-words.hexwords، الذي يمكن لـ Hex على Mac أو PC أو iPhone أو هاتف Android فتحه. |
| 413 | `words_exported` | Exported %1$s and %2$s. | تم تصدير %1$s و%2$s. |
| 414 | `words_left_out` | Left out %1$d: %2$s. | تم استبعاد %1$d: %2$s. |
| 415 | `words_export_failed` | Hex couldn’t write the file. | تعذّر على Hex كتابة الملف. |
| 416 | `words_undo_last` | Undo last import | التراجع عن آخر استيراد |
| 417 | `words_sheet_title` | Words from a file | كلمات من ملف |
| 418 | `words_reading` | Reading the file… | جارٍ قراءة الملف… |
| 419 | `words_made_by` | Made by %1$s, as the file says | أُنشئ بواسطة %1$s، بحسب بيانات الملف |
| 420 | `words_newer` | Made by a newer Hex. Anything this version doesn’t know is left out. | أُنشئ بإصدار أحدث من Hex. سيُستبعد أي عنصر لا يدعمه هذا الإصدار. |
| 421 | `words_turn_on` | Turn on Custom vocabulary | تفعيل المفردات المخصصة |
| 422 | `words_turn_on_detail` | Off, the words are added but Hex doesn’t use them until you turn it on. | عند الإيقاف، تُضاف الكلمات لكن Hex لا يستخدمها حتى تفعّل الميزة. |
| 423 | `words_part_vocabulary` | Vocabulary | المفردات |
| 424 | `words_count_new` | %1$d new | %1$d جديد |
| 425 | `words_count_there` | %1$d already there | %1$d موجود مسبقًا |
| 426 | `words_count_clash` | %1$d different from yours | %1$d مختلف عن كلماتك |
| 427 | `words_more` | and %1$d more | و%1$d أخرى |
| 428 | `words_yours` | Yours: %1$s | كلماتك: %1$s |
| 429 | `words_theirs` | This file: %1$s | هذا الملف: %1$s |
| 430 | `words_keep_mine` | Keep mine | الإبقاء على كلماتي |
| 431 | `words_use_this` | Use this one | استخدام نسخة الملف |
| 432 | `words_not_usable` | Not usable on this phone | غير قابلة للاستخدام على هذا الهاتف |
| 433 | `words_not_usable_short` [one] | %1$d term has fewer than 2 letters or digits, too short for this phone: %2$s | مصطلح واحد (%1$d) يحتوي على أقل من حرفين أو رقمين، وهو قصير جدًا لهذا الهاتف: %2$s |
| 434 | `words_not_usable_short` [other] | %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s | %1$d مصطلح تحتوي على أقل من حرفين أو رقمين، وهي قصيرة جدًا لهذا الهاتف: %2$s |
| 435 | `words_not_usable_short` [zero] | — (other: %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s) | %1$d مصطلح يحتوي على أقل من حرفين أو رقمين، وهو قصير جدًا لهذا الهاتف: %2$s |
| 436 | `words_not_usable_short` [two] | — (other: %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s) | مصطلحان (%1$d) يحتويان على أقل من حرفين أو رقمين، وهما قصيران جدًا لهذا الهاتف: %2$s |
| 437 | `words_not_usable_short` [few] | — (other: %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s) | %1$d مصطلحات تحتوي على أقل من حرفين أو رقمين، وهي قصيرة جدًا لهذا الهاتف: %2$s |
| 438 | `words_not_usable_short` [many] | — (other: %1$d terms have fewer than 2 letters or digits, too short for this phone: %2$s) | %1$d مصطلحًا تحتوي على أقل من حرفين أو رقمين، وهي قصيرة جدًا لهذا الهاتف: %2$s |
| 439 | `words_not_usable_full` [one] | %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s | عنصر واحد (%1$d) لم يتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 440 | `words_not_usable_full` [other] | %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s | %1$d عنصر لم تتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 441 | `words_not_usable_full` [zero] | — (other: %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s) | %1$d عنصر لم يتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 442 | `words_not_usable_full` [two] | — (other: %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s) | عنصران (%1$d) لم يتّسعا، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 443 | `words_not_usable_full` [few] | — (other: %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s) | %1$d عناصر لم تتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 444 | `words_not_usable_full` [many] | — (other: %1$d didn’t fit, as this phone keeps up to 100 terms and 1,000 replacements: %2$s) | %1$d عنصرًا لم تتّسع، لأن هذا الهاتف يحتفظ بما يصل إلى 100 مصطلح و1,000 استبدال: %2$s |
| 445 | `words_not_usable_deletion` [one] | %1$d replacement writes nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s | استبدال واحد (%1$d) لا يكتب شيئًا، أو يقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 446 | `words_not_usable_deletion` [other] | %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s | %1$d استبدال لا تكتب شيئًا، أو تقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 447 | `words_not_usable_deletion` [zero] | — (other: %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s) | %1$d استبدال لا يكتب شيئًا، أو يقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 448 | `words_not_usable_deletion` [two] | — (other: %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s) | استبدالان (%1$d) لا يكتبان شيئًا، أو يقتصران على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 449 | `words_not_usable_deletion` [few] | — (other: %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s) | %1$d استبدالات لا تكتب شيئًا، أو تقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 450 | `words_not_usable_deletion` [many] | — (other: %1$d replacements write nothing, or only spaces or line breaks, which this phone can\'t do yet: %2$s) | %1$d استبدالًا لا تكتب شيئًا، أو تقتصر على مسافات أو فواصل أسطر، وهذا غير مدعوم على هذا الهاتف بعد: %2$s |
| 451 | `words_not_usable_duplicate` [one] | %1$d spelling repeats words the file already replaces, so the first one is used: %2$s | تهجئة واحدة (%1$d) تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 452 | `words_not_usable_duplicate` [other] | %1$d spellings repeat words the file already replaces, so the first one is used: %2$s | %1$d تهجئة تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 453 | `words_not_usable_duplicate` [zero] | — (other: %1$d spellings repeat words the file already replaces, so the first one is used: %2$s) | %1$d تهجئة تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 454 | `words_not_usable_duplicate` [two] | — (other: %1$d spellings repeat words the file already replaces, so the first one is used: %2$s) | تهجئتان (%1$d) تكرران كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 455 | `words_not_usable_duplicate` [few] | — (other: %1$d spellings repeat words the file already replaces, so the first one is used: %2$s) | %1$d تهجئات تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 456 | `words_not_usable_duplicate` [many] | — (other: %1$d spellings repeat words the file already replaces, so the first one is used: %2$s) | %1$d تهجئة تكرر كلمات يستبدلها الملف بالفعل، لذا تُستخدم الأولى: %2$s |
| 457 | `words_skipped_title` | Skipped in the file | تم تخطيه في الملف |
| 458 | `words_skipped` | %1$d skipped: %2$s | تم تخطي %1$d: %2$s |
| 459 | `words_skip_bad_part` | a part that isn’t a list | قسم ليس بصيغة قائمة |
| 460 | `words_skip_bad_entry` | entries of the wrong shape | إدخالات غير صالحة |
| 461 | `words_skip_bad_field` | fields of the wrong shape | حقول غير صالحة |
| 462 | `words_skip_unknown_field` | fields this Hex doesn’t know | حقول لا يعرفها هذا الإصدار من Hex |
| 463 | `words_skip_hidden` | hidden characters | أحرف مخفية |
| 464 | `words_skip_no_letters` | no letters or digits | بلا أحرف أو أرقام |
| 465 | `words_skip_too_long` | longer than the limit | أطول من الحد |
| 466 | `words_skip_too_many_words` | more than 8 words | أكثر من 8 كلمات |
| 467 | `words_skip_duplicate` | already in the file | موجودة في الملف مسبقًا |
| 468 | `words_skip_same_as_term` | a spelling the same as its term | تهجئة مطابقة لمصطلحها |
| 469 | `words_skip_over_limit` | past the file’s limit | تتجاوز حد الملف |
| 470 | `words_cancel` | Cancel | إلغاء |
| 471 | `words_done` | Done | تم |
| 472 | `words_undo` | Undo | تراجع |
| 473 | `words_added_title` | Words added | الكلمات المضافة |
| 474 | `words_terms` [one] | %d term | مصطلح واحد (%d) |
| 475 | `words_terms` [other] | %d terms | %d مصطلح |
| 476 | `words_terms` [zero] | — (other: %d terms) | %d مصطلح |
| 477 | `words_terms` [two] | — (other: %d terms) | مصطلحين (%d) |
| 478 | `words_terms` [few] | — (other: %d terms) | %d مصطلحات |
| 479 | `words_terms` [many] | — (other: %d terms) | %d مصطلحًا |
| 480 | `words_replacement_count` [one] | %d replacement | استبدال واحد (%d) |
| 481 | `words_replacement_count` [other] | %d replacements | %d استبدال |
| 482 | `words_replacement_count` [zero] | — (other: %d replacements) | %d استبدال |
| 483 | `words_replacement_count` [two] | — (other: %d replacements) | استبدالين (%d) |
| 484 | `words_replacement_count` [few] | — (other: %d replacements) | %d استبدالات |
| 485 | `words_replacement_count` [many] | — (other: %d replacements) | %d استبدالًا |
| 486 | `words_added` | Added %1$s | تمت إضافة %1$s |
| 487 | `words_added_both` | Added %1$s and %2$s | تمت إضافة %1$s و%2$s |
| 488 | `words_kept_yours` | kept yours for %1$d | أُبقيت كلماتك لـ %1$d منها |
| 489 | `words_used_theirs` | used the file’s for %1$d | استُخدمت كلمات الملف لـ %1$d منها |
| 490 | `words_nothing_new` | No new words in that file | لا توجد كلمات جديدة في ذلك الملف |
| 491 | `words_undone` | Your lists are back as they were. | عادت قوائمك كما كانت. |
| 492 | `words_refused_too_large` | Hex didn’t open this file: it’s larger than 8 MB. | لم يفتح Hex هذا الملف: حجمه أكبر من 8 ميجابايت. |
| 493 | `words_refused_not_utf8` | Hex didn’t open this file: it isn’t text Hex can read. | لم يفتح Hex هذا الملف: ليس نصًا يستطيع Hex قراءته. |
| 494 | `words_refused_empty` | Hex didn’t open this file: it’s empty. | لم يفتح Hex هذا الملف: الملف فارغ. |
| 495 | `words_refused_too_deep` | Hex didn’t open this file: it’s nested too deeply to be a words file. | لم يفتح Hex هذا الملف: بنيته متداخلة أكثر من اللازم ليكون ملف كلمات. |
| 496 | `words_refused_duplicate_key` | Hex didn’t open this file: it names the same field twice. | لم يفتح Hex هذا الملف: يتكرر فيه اسم الحقل نفسه مرتين. |
| 497 | `words_refused_not_json` | Hex didn’t open this file: it’s damaged or isn’t a words file. | لم يفتح Hex هذا الملف: الملف تالف أو ليس ملف كلمات. |
| 498 | `words_refused_not_hex_words` | Hex didn’t open this file: it isn’t a Hex words file. | لم يفتح Hex هذا الملف: ليس ملف كلمات خاصًا بـ Hex. |
| 499 | `words_refused_bad_version` | Hex didn’t open this file: its version isn’t one Hex understands. | لم يفتح Hex هذا الملف: إصداره غير مدعوم في هذا الإصدار من Hex. |
| 500 | `words_refused_cant_open` | Hex couldn’t open that file. | تعذّر على Hex فتح ذلك الملف. |
| 501 | `quick_dictation` | Dictate from Quick Settings | الإملاء من الإعدادات السريعة |
| 502 | `speech_recognizer` | Speech recognizer for apps | التعرّف على الكلام للتطبيقات |
| 503 | `speech_recognizer_detail` | Apps that use Android’s speech recognizer, such as a voice assistant or the app for your smart glasses, can use Hex instead of Google. Hex listens until you stop talking, through your Bluetooth headset when one is connected, even with the screen off, and sends back the text. Choose Hex in that app, or as the phone’s voice input where Android offers it. Gboard’s mic doesn’t ask Android, so it keeps Google’s voice typing: to dictate with Hex while Gboard types, turn on Voice-only mode in Keyboard below. | يمكن للتطبيقات التي تستخدم محرّك التعرّف على الكلام في Android، مثل مساعد صوتي أو تطبيق نظاراتك الذكية، استخدام Hex بدلًا من Google. يستمع Hex حتى تتوقف عن الكلام، عبر سماعة Bluetooth عند توصيلها، حتى مع إيقاف الشاشة، ثم يعيد النص. اختر Hex في ذلك التطبيق، أو كإدخال صوتي للهاتف حيث يوفره Android. ميكروفون Gboard لا يطلب ذلك من Android، فيبقى على الكتابة الصوتية من Google: للإملاء باستخدام Hex أثناء الكتابة بـ Gboard، فعّل «وضع الصوت فقط» في «لوحة المفاتيح» أدناه. |
| 504 | `quick_dictation_detail` | Adds a Hex tile to Quick Settings. Tap it in any app, speak, and Hex copies the text for you to paste. For apps where Hex can’t be your keyboard, such as work apps. | يضيف مربع Hex إلى الإعدادات السريعة. انقر عليه في أي تطبيق، وتحدّث، وسينسخ Hex النص لتلصقه. للتطبيقات التي لا يمكن فيها استخدام Hex كلوحة مفاتيح، مثل تطبيقات العمل. |
| 505 | `dictation_sounds` | Dictation sounds | أصوات الإملاء |
| 506 | `dictation_sounds_detail` | A sound when Hex starts listening, when you finish, when you cancel and when a dictation fails, and another when slow text arrives. Silent and vibrate mute them. | صوت عندما يبدأ Hex الاستماع، وعند الانتهاء، وعند الإلغاء، وعند فشل الإملاء، وآخر عندما يتأخر وصول النص. يكتمها الوضع الصامت ووضع الاهتزاز. |
| 507 | `dictation_sound` | Sound | الصوت |
| 508 | `sound_set_classic` | Classic keys | مفاتيح كلاسيكية |
| 509 | `sound_set_classic_detail` | Two clicks to start, a swish to stop | نقرتان للبدء، وهمسة للإيقاف |
| 510 | `sound_set_signature` | Kalimba | كاليمبا |
| 511 | `sound_set_signature_detail` | A kalimba motif that rises and comes home | لحن كاليمبا يصعد ثم يعود |
| 512 | `sound_set_click` | Click | نقرة |
| 513 | `sound_set_click_detail` | Mechanical key clicks | نقرات مفاتيح ميكانيكية |
| 514 | `sound_set_soft` | Soft tone | نغمة ناعمة |
| 515 | `sound_set_soft_detail` | Warm, rounded blips | نغمات قصيرة دافئة وناعمة |
| 516 | `sound_set_wood` | Wood | خشب |
| 517 | `sound_set_wood_detail` | Soft marimba and hollow wood blocks | ماريمبا ناعمة وكتل خشبية مجوفة |
| 518 | `sound_set_analog` | Warm synth | سينث دافئ |
| 519 | `sound_set_analog_detail` | A mellow analogue synth | سينث تناظري ناعم |
| 520 | `sound_set_thock` | Thock | ثوك |
| 521 | `sound_set_thock_detail` | A deep, creamy keyboard key | ضغطة مفتاح عميقة ودافئة |
| 522 | `quick_tile` | Hex dictation | إملاء Hex |
| 523 | `quick_hint` | Speak, then tap Finish dictation | تحدّث، ثم انقر على «إنهاء الإملاء» |
| 524 | `quick_copied` | Copied. Paste it where you were typing. | تم النسخ. الصقه حيث كنت تكتب. |
| 525 | `quick_close` | Close | إغلاق |
| 526 | `labs_ai` | OpenCode AI | OpenCode AI |
| 527 | `ai_title` | Polish with OpenCode | تحسين الصياغة عبر OpenCode |
| 528 | `ai_status_off` | Off | متوقف |
| 529 | `ai_provider` | Provider | المزوّد |
| 530 | `ai_provider_saved_key` | Key saved | مفتاح محفوظ |
| 531 | `ai_provider_opencode` | OpenCode Models | OpenCode Models |
| 532 | `ai_provider_opencode_detail` | Standard OpenCode endpoint (default deepseek-v4.1-flash). | نقطة نهاية OpenCode القياسية (deepseek-v4.1-flash افتراضيًا). |
| 533 | `ai_provider_opencode_go` | OpenCode Go | OpenCode Go |
| 534 | `ai_provider_opencode_go_detail` | OpenCode Go subscription endpoint. | نقطة نهاية اشتراك OpenCode Go. |
| 535 | `ai_provider_gemini` | Google Gemini | Google Gemini |
| 536 | `ai_provider_gemini_detail` | Native Google Generative Language API (default gemini-2.5-flash). | واجهة Google Generative Language أصلية (gemini-2.5-flash افتراضيًا). |
| 537 | `ai_provider_openai` | OpenAI | OpenAI |
| 538 | `ai_provider_openai_detail` | OpenAI chat models (default gpt-4o-mini). | نماذج OpenAI (gpt-4o-mini افتراضيًا). |
| 539 | `ai_provider_anthropic` | Anthropic Claude | Anthropic Claude |
| 540 | `ai_provider_anthropic_detail` | Native Anthropic Messages API (default claude-haiku-4-5). | واجهة Anthropic Messages (claude-haiku-4-5 افتراضيًا). |
| 541 | `ai_provider_openrouter` | OpenRouter | OpenRouter |
| 542 | `ai_provider_openrouter_detail` | Unified access to many models via OpenRouter. | وصول موحّد لكثير من النماذج عبر OpenRouter. |
| 543 | `ai_provider_deepseek` | DeepSeek | DeepSeek |
| 544 | `ai_provider_deepseek_detail` | Direct DeepSeek models (default deepseek-chat). | نماذج DeepSeek المباشرة (deepseek-chat افتراضيًا). |
| 545 | `ai_provider_groq` | Groq | Groq |
| 546 | `ai_provider_groq_detail` | Fast open models via Groq (default llama-3.3-70b-versatile). | نماذج مفتوحة سريعة عبر Groq (llama-3.3-70b-versatile افتراضيًا). |
| 547 | `ai_provider_custom` | Custom provider (OpenAI-compatible) | مزوّد مخصّص (OpenAI-compatible) |
| 548 | `ai_provider_custom_detail` | Any HTTPS OpenAI-compatible endpoint. | أي نقطة نهاية HTTPS متوافقة مع OpenAI. |
| 549 | `ai_custom_url` | Base URL (HTTPS) | عنوان Base URL (HTTPS) |
| 550 | `ai_custom_url_detail` | Example: https://api.example.com/v1 (must start with https://) | مثال: https://api.example.com/v1 (يجب أن يبدأ بـ https://) |
| 551 | `ai_custom_url_invalid` | Enter a valid HTTPS URL without spaces | أدخل عنوان HTTPS صالحًا بدون مسافات |
| 552 | `ai_custom_url_missing` | Enter a custom provider URL first | أدخل عنوان المزوّد المخصّص أولًا |
| 553 | `ai_model_manual` | Custom model ID | إدخال اسم النموذج يدويًا |
| 554 | `ai_model_manual_hint` | e.g. gemini-2.5-flash or gpt-4o-mini | مثال: gemini-2.5-flash أو gpt-4o-mini |
| 555 | `ai_model_manual_save` | Save | حفظ |
| 556 | `ai_enable` | Polish dictation with OpenCode | تحسين صياغة الإملاء عبر OpenCode |
| 557 | `ai_enable_detail` | Sends the transcript text (never audio) to OpenCode after dictation to improve wording and punctuation. Falls back to the original text on failure. | يرسل نص الإملاء فقط (وليس الصوت أبداً) إلى OpenCode بعد الإملاء لتحسين الصياغة وعلامات الترقيم. عند الفشل يبقى النص الأصلي. |
| 558 | `ai_go` | Use OpenCode Go | استخدام OpenCode Go |
| 559 | `ai_go_detail` | Use your OpenCode Go subscription endpoint instead of OpenCode Models. | استخدم نقطة نهاية اشتراك OpenCode Go بدلاً من OpenCode Models. |
| 560 | `ai_model` | Model | النموذج |
| 561 | `ai_model_choose` | Choose | اختيار |
| 562 | `ai_model_none_selected` | Not selected | لم يُختر نموذج |
| 563 | `ai_model_loading` | Fetching models… | جارٍ جلب النماذج… |
| 564 | `ai_model_failed` | Couldn’t fetch models. Check the API key and connection. | تعذّر جلب النماذج. تحقق من مفتاح API والاتصال. |
| 565 | `ai_model_none` | No chat models available. | لا توجد نماذج محادثة متاحة. |
| 566 | `ai_key` | API key | مفتاح API |
| 567 | `ai_key_saved` | Saved and encrypted on this phone | محفوظ ومشفّر على هذا الهاتف |
| 568 | `ai_key_missing` | No key saved | لا يوجد مفتاح محفوظ |
| 569 | `ai_key_hint` | Paste your API key here | الصق مفتاح API هنا |
| 570 | `ai_key_save` | Save key | حفظ المفتاح |
| 571 | `ai_key_clear` | Remove key | إزالة المفتاح |
| 572 | `ai_instruction` | Skill instruction (optional) | تعليمات المهارة (اختياري) |
| 573 | `ai_instruction_detail` | Extra instructions added to the polish request, such as a writing style or a task. | تعليمات إضافية تُضاف إلى طلب تحسين الصياغة، مثل أسلوب الكتابة أو مهمة معيّنة. |
| 574 | `ai_instruction_hint` | Example: Rewrite in a formal tone… | مثال: أعد الصياغة بأسلوب رسمي… |
| 575 | `ai_tool_fix` | Fix | صحّح |
| 576 | `ai_tool_rephrase` | Rephrase | أعد الصياغة |
| 577 | `ai_tool_formal` | Formal | رسمي |
| 578 | `ai_tool_friendly` | Friendly | ودّي |
| 579 | `ai_tool_shorten` | Shorter | اختصر |
| 580 | `ai_tool_expand` | Longer | وسّع |
| 581 | `ai_tool_translate` | Translate | ترجم |
| 582 | `ai_tool_tashkeel` | Add tashkeel | شكّل |
| 583 | `ai_tool_fusha` | Standard Arabic | فصحى |
| 584 | `ai_tool_dialect` | Colloquial | عامية |
| 585 | `ai_tool_emoji` | Emoji | إيموجي |
| 586 | `ai_tool_caption` | Caption | كابشن |
| 587 | `ai_tool_reply` | Smart reply | رد ذكي |
| 588 | `ai_tool_summarize` | Summarize copied | لخّص المنسوخ |
| 589 | `ai_tool_explain` | Explain copied | اشرح المنسوخ |
| 590 | `ai_tool_write` | Write for me | اكتب لي |
| 591 | `ai_error_bad_request` | Request wasn’t accepted by the model | لم يقبل النموذج هذا الطلب |
| 592 | `ai_error_auth` | Check the API key for your selected provider | تحقّق من مفتاح API للمزوّد المختار |
| 593 | `ai_error_not_found` | Selected model wasn’t found | لم يُعثر على النموذج المختار |
| 594 | `ai_error_rate_limit` | Rate limit reached. Try again soon | تم بلوغ حد الطلبات. حاول بعد قليل |
| 595 | `ai_error_server_busy` | The AI service is busy. Try again | خدمة الذكاء الاصطناعي مشغولة حاليًا. حاول مرة أخرى |
| 596 | `ai_error_network` | No internet connection | لا يوجد اتصال بالإنترنت |
| 597 | `ai_error_timeout` | Request timed out. Try again | انتهت مهلة الطلب. حاول مرة أخرى |
| 598 | `ai_error_empty_reply` | No reply from the model | لم يُعِد النموذج نصًا |
| 599 | `ai_error_not_configured` | Set up your key and model in Home › AI | اضبط المفتاح والنموذج من الرئيسية › الذكاء الاصطناعي |
| 600 | `ai_error_cancelled` | Cancelled | تم الإلغاء |
| 601 | `ai_error_quran_tashkeel` | Quranic verses are kept as written | تُترك الآيات القرآنية كما هي دون تعديل |
| 602 | `settings_privacy_lab_ai` | Off by default. Sends nothing unless enabled with your own API key and model. Sends only text (never audio) to OpenCode for dictation polish or the writing assistant. Optional style examples stay on this phone only and are excluded from backups. | متوقف افتراضيًا. لا يُرسل أي شيء إلا عند تفعيله بمفتاح API ونموذج من اختيارك. يُرسل النص فقط (وليس الصوت أبدًا) إلى OpenCode لتحسين الإملاء أو مساعد الكتابة. الأمثلة الاختيارية لأسلوبك تُحفظ محليًا على هذا الهاتف فقط وخارج النسخ الاحتياطي. |
| 603 | `ai_assistant_section` | Writing assistant | مساعد الكتابة |
| 604 | `ai_assistant_enable` | Writing assistant in keyboard | مساعد الكتابة داخل لوحة المفاتيح |
| 605 | `ai_assistant_enable_detail` | Adds the ✨ button to the keyboard strip and Hex menu to fix, rephrase, translate, reply or write text using your OpenCode model. Sends only the text you choose (never audio, never in password fields). | يضيف زر ✨ إلى شريط لوحة المفاتيح وقائمة Hex للتصحيح وإعادة الصياغة والترجمة والرد والكتابة عبر نموذج OpenCode المختار. يُرسل النص الذي تختاره فقط (لا صوت أبدًا، ولا يعمل في حقول كلمات المرور). |
| 606 | `ai_tools_title` | Assistant tools | أدوات المساعد |
| 607 | `ai_tools_summary` | %1$s of %2$s enabled | %1$s من %2$s مفعّلة |
| 608 | `ai_autocheck_enable` | Auto-check typing | التدقيق التلقائي أثناء الكتابة |
| 609 | `ai_autocheck_enable_detail` | After a 2-second pause at the end of a line, sends that line to OpenCode to suggest a fix in the strip (at most once every 10 seconds). Off in password fields. | بعد توقّف ثانيتين عند نهاية السطر، يُرسل ذلك السطر إلى OpenCode لاقتراح تصحيح في الشريط (بحد أقصى طلب كل 10 ثوانٍ). متوقف في حقول كلمات المرور. |
| 610 | `ai_autocheck_needs_assistant` | Turn on Writing assistant above first | فعّل «مساعد الكتابة داخل لوحة المفاتيح» أعلاه أولًا |
| 611 | `ai_learn_enable` | Learn my style | تعلّم أسلوبي |
| 612 | `ai_learn_enable_detail` | Keeps up to 12 recent phrasing edits on this phone (excluded from backups) and includes up to 3 matching examples with phrasing tools only (not Translate, Add tashkeel, Summarize or Explain). | يحفظ حتى 12 مثالًا حديثًا على هذا الهاتف (خارج النسخ الاحتياطي) ويُرفق حتى 3 أمثلة مطابقة مع أدوات الصياغة فقط (باستثناء الترجمة والتشكيل والتلخيص والشرح). |
| 613 | `ai_examples_clear` | Clear saved examples | مسح الأمثلة المحفوظة |
| 614 | `ai_examples_count` | %1$s saved on this phone | المحفوظ على هذا الهاتف: %1$s |
| 615 | `ai_examples_clear_confirm` | Delete all saved style examples? | حذف جميع أمثلة الأسلوب المحفوظة؟ |
| 616 | `ai_examples_clear_action` | Clear | مسح |
| 617 | `ai_about` | About me (optional) | نبذة عني (اختياري) |
| 618 | `ai_about_detail` | Short notes about your dialect, role or preferred tone sent with assistant requests (up to 500 characters). | ملاحظات قصيرة عن لهجتك أو عملك أو نبرتك المفضّلة تُرسل مع طلبات المساعد (حتى 500 حرف). |
| 619 | `ai_about_hint` | Example: Saudi dialect, concise polite tone… | مثال: لهجة سعودية، أسلوب مهذّب ومختصر… |
| 620 | `ai_about_counter` | %1$s / %2$s | %1$s / %2$s |
| 621 | `ai_usage_section` | Monthly usage | الاستخدام الشهري |
| 622 | `ai_usage_month` | This month (%1$s) | هذا الشهر (%1$s) |
| 623 | `ai_usage_detail` | Requests: %1$s · Input tokens: %2$s · Output tokens: %3$s | الطلبات: %1$s · رموز الإدخال: %2$s · رموز الإخراج: %3$s |
| 624 | `ai_usage_reset` | Reset local counter | تصفير العدّاد المحلي |
| 625 | `ai_usage_reset_confirm` | Reset this month’s local usage counter? | تصفير عدّاد الاستخدام المحلي لهذا الشهر؟ |
| 626 | `ai_usage_reset_action` | Reset | تصفير |
| 627 | `ai_test_section` | Connection test | اختبار الاتصال |
| 628 | `ai_test_button` | Test assistant | اختبار المساعد |
| 629 | `ai_test_running` | Testing… | جارٍ الاختبار… |
| 630 | `ai_test_detail` | Sends a short sample sentence to verify your key and model. Counts as 1 request in monthly usage. | يُرسل جملة تجريبية قصيرة للتحقق من المفتاح والنموذج. يُحتسب كطلب واحد في الاستخدام الشهري. |
| 631 | `ai_test_ok` | Working ✓ · %1$s · %2$sms | يعمل ✓ · %1$s · %2$s مللي ثانية |
| 632 | `ai_cancel` | Cancel | إلغاء |
| 633 | `ai_tools_custom_section` | Custom tools | أدوات مخصّصة |
| 634 | `ai_tools_builtin_section` | Built-in tools | الأدوات المدمجة |
| 635 | `ai_tool_source_field` | Text in field | نص الحقل |
| 636 | `ai_tool_source_clipboard` | Copied text | النص المنسوخ |
| 637 | `ai_tool_source_request` | Write request | طلب كتابة |
| 638 | `ai_tool_prompt_edited` | Custom prompt | برومبت مخصّص |
| 639 | `ai_tool_edit_prompt` | Edit prompt | تعديل البرومبت |
| 640 | `ai_tool_restore_prompt` | Restore original | استعادة الأصل |
| 641 | `ai_tool_save` | Save | حفظ |
| 642 | `ai_tool_translate_hint` | Use {target} where the target language should go. | استخدم {target} في موضع اللغة المستهدفة. |
| 643 | `ai_tool_add_custom` | Add custom tool | إضافة أداة مخصّصة |
| 644 | `ai_tool_custom_limit` | Maximum of %1$s custom tools reached | تم بلوغ الحد الأقصى (%1$s أداة مخصّصة) |
| 645 | `ai_tool_custom_name_hint` | Tool name (up to 40 characters) | اسم الأداة (حتى 40 حرفًا) |
| 646 | `ai_tool_custom_prompt_hint` | Instruction for this tool (up to 2,000 characters) | تعليمات هذه الأداة (حتى 2000 حرف) |
| 647 | `ai_tool_custom_invalid` | Enter a unique name (1–40 chars) and an instruction (1–2,000 chars). | أدخل اسمًا غير مكرر (1–40 حرفًا) وتعليمات (1–2000 حرف). |
| 648 | `ai_tool_edit` | Edit | تعديل |
| 649 | `ai_tool_delete` | Delete | حذف |
| 650 | `ai_tool_delete_confirm` | Delete “%1$s”? | حذف «%1$s»؟ |
| 651 | `ai_tools_reset_all` | Restore defaults | استعادة الافتراضي |
| 652 | `ai_tools_reset_confirm` | Show all built-in tools, reset prompts, and delete custom tools? | إظهار كل الأدوات المدمجة، استعادة البرومبتات الأصلية، وحذف الأدوات المخصّصة؟ |
| 653 | `ai_tools_reset_action` | Restore | استعادة |
| 654 | `otp_from_clipboard` | Verification codes from clipboard | رموز التحقق من الحافظة |
| 655 | `otp_from_clipboard_detail` | Offers a copied 4–8 digit verification code in the strip for 5 minutes (needs Clipboard history; skips password fields and clips marked sensitive by Android). | يعرض رمز التحقق المنسوخ (4–8 أرقام) في الشريط لمدة 5 دقائق (يتطلب سجل الحافظة؛ يتجاهل حقول كلمات المرور والنصوص الموسومة كحساسة في Android). |
| 656 | `ai_settings_agent_title` | AI settings assistant | مساعد الإعدادات الذكي |
| 657 | `ai_settings_agent_detail` | Change keyboard and dictation settings with natural language, always previewed before applying | عدّل إعدادات الكيبورد والإملاء بأوامر طبيعية مع معاينة وتأكيد قبل التطبيق |
| 658 | `ai_settings_agent_home_ready` | Ask %1$s to change settings | اطلب من %1$s تعديل الإعدادات |
| 659 | `ai_settings_agent_home_setup` | Set up an AI provider first | اضبط مزوّد الذكاء الاصطناعي أولًا |
| 660 | `ai_settings_agent_needs_setup` | Add an API key and select a model in AI settings to use the settings assistant. | أضف مفتاح API واختر نموذجًا من إعدادات الذكاء الاصطناعي لاستخدام مساعد الإعدادات. |
| 661 | `ai_settings_agent_open_ai` | Open AI settings | فتح إعدادات الذكاء الاصطناعي |
| 662 | `ai_settings_agent_open_providers` | Choose provider | اختيار المزوّد |
| 663 | `ai_settings_agent_open_models` | Choose model | اختيار النموذج |
| 664 | `ai_settings_agent_pill_ready` | Ready | جاهز |
| 665 | `ai_settings_agent_pill_enable` | Enable | تفعيل |
| 666 | `ai_settings_agent_pill_setup` | Setup | إعداد |
| 667 | `ai_settings_agent_hero_ready` | Describe any change and %1$s will preview &amp; apply it with undo | اكتب ما تريد تغييره وسيتولّاه %1$s مع معاينة وتراجع |
| 668 | `ai_settings_agent_hero_switches_off` | Key &amp; model saved — tap to enable right here | المفتاح والنموذج جاهزان — اضغط للتفعيل هنا |
| 669 | `ai_settings_agent_hero_missing_url` | Add a valid HTTPS server URL to get started | أضف رابط HTTPS للمزوّد المخصّص للبدء |
| 670 | `ai_settings_agent_hero_missing_key` | Add an API key to change settings with one sentence | أضف مفتاح API لتعديل الإعدادات بجملة واحدة |
| 671 | `ai_settings_agent_hero_missing_model` | Choose a model to start changing settings | اختر نموذجًا لبدء تعديل الإعدادات |
| 672 | `ai_settings_agent_switches_off_title` | One step left to enable the assistant | خطوة واحدة لتفعيل المساعد |
| 673 | `ai_settings_agent_switches_off_detail` | Your key and model (%1$s · %2$s) are already saved. Turn on one option below to use the settings assistant right away. | المفتاح والنموذج (%1$s · %2$s) محفوظان بالفعل. فعّل أحد الخيارين بالأسفل لتشغيل مساعد الإعدادات فورًا دون مغادرة الصفحة. |
| 674 | `ai_settings_agent_enable_and_start` | Enable &amp; start | تفعيل والبدء |
| 675 | `ai_settings_agent_toggle_assistant_note` | Enables the ✨ writing assistant in the keyboard and this settings assistant. | يفعّل مساعد الكتابة ✨ داخل الكيبورد ومساعد الإعدادات الذكي. |
| 676 | `ai_settings_agent_toggle_polish_note` | Polishes dictation text with AI and enables this settings assistant. | ينقّح الإملاء بالذكاء الاصطناعي ويفعّل مساعد الإعدادات الذكي. |
| 677 | `ai_settings_agent_missing_url` | Custom provider URL is missing or invalid. Set a valid HTTPS URL first. | رابط المزوّد المخصّص غير مضاف أو غير صالح. أدخل رابط HTTPS أولًا. |
| 678 | `ai_settings_agent_missing_key` | Your %1$s API key isn’t saved yet. Add it in AI settings first. | لم يُحفظ مفتاح API لمزوّد %1$s بعد. أضفه من إعدادات الذكاء الاصطناعي. |
| 679 | `ai_settings_agent_missing_model` | Your API key is saved, but no model is selected for %1$s yet. | المفتاح محفوظ، لكن لم يُختَر نموذج لمزوّد %1$s بعد. |
| 680 | `ai_settings_agent_ready_badge` | %1$s · %2$s | %1$s · %2$s |
| 681 | `ai_settings_agent_steps_hint` | Type a request → Preview changes → Apply or Undo | اكتب طلبك ← عاين التغيير ← طبّق أو تراجع |
| 682 | `ai_settings_agent_highlight_title` | Highlight settings assistant card | تمييز بطاقة مساعد الإعدادات بلون خاص |
| 683 | `ai_settings_agent_highlight_detail` | Tint only the AI settings assistant card on Home and AI settings. | يلوّن بطاقة مساعد الإعدادات الذكي فقط في الرئيسية وإعدادات الذكاء الاصطناعي. |
| 684 | `ai_settings_agent_banner` | Using %1$s · %2$s. Every change is shown for your confirmation before applying. | يعمل عبر %1$s · %2$s. تُعرض كل التعديلات لتأكيدك قبل تطبيقها. |
| 685 | `ai_settings_agent_input_title` | What would you like to change? | ماذا تريد أن تعدّل؟ |
| 686 | `ai_settings_agent_hint` | Example: Show punctuation hidden under keys, or switch to iPhone Arabic layout… | مثال: أظهر علامات الترقيم المخفية تحت الأزرار، أو غيّر التخطيط إلى آيفون… |
| 687 | `ai_settings_agent_send` | Analyze request | تحليل الطلب |
| 688 | `ai_settings_agent_thinking` | Analyzing… | جارٍ التحليل… |
| 689 | `ai_settings_agent_examples` | Try an example | أمثلة سريعة |
| 690 | `ai_settings_agent_ex_1` | Show punctuation and symbols hidden under keys | أظهر علامات الترقيم والرموز المخفية تحت الأزرار |
| 691 | `ai_settings_agent_ex_2` | Switch Arabic keyboard to iPhone layout and show the number row | غيّر الكيبورد العربي إلى تخطيط آيفون وأظهر صف الأرقام |
| 692 | `ai_settings_agent_ex_3` | Use Latin digits (123) on the Arabic keyboard | استخدم الأرقام الإنجليزية في الكيبورد العربي |
| 693 | `ai_settings_agent_ex_4` | Turn on Arabic-to-English dictation translation | فعّل ترجمة كلامي العربي إلى الإنجليزية |
| 694 | `ai_settings_agent_preview_title` | Proposed changes | التعديلات المقترحة |
| 695 | `ai_settings_agent_apply` | Apply changes | تطبيق التعديلات |
| 696 | `ai_settings_agent_already_set` | Already set | مضبوط بالفعل |
| 697 | `ai_settings_agent_unsupported` | Not available in Hex+ | غير متاح في Hex+ |
| 698 | `ai_settings_agent_unsupported_fallback` | Sorry, Hex+ doesn’t have a setting for that. | عذرًا، لا يتوفّر إعداد لهذه الميزة في Hex+. |
| 699 | `ai_settings_agent_parse_error` | Could not understand the model’s response. Try rephrasing or another model. | تعذّر فهم رد النموذج. جرّب إعادة الصياغة أو نموذجًا آخر. |
| 700 | `ai_settings_agent_applied` | Applied (%1$s) | تم تطبيق التعديلات (%1$s) |
| 701 | `ai_settings_agent_undo` | Undo | تراجع |
| 702 | `ai_settings_agent_undone` | Changes reverted | تم التراجع عن التعديلات |
| 703 | `ai_settings_agent_on` | On | مفعّل |
| 704 | `ai_settings_agent_off` | Off | متوقف |
| 705 | `settings_clipboard` | Clipboard | الحافظة |
| 706 | `clipboard_history_on_detail` | Keeps copied texts and images locally on this phone (excluded from backups) and offers them from the 📋 button above the keyboard. | يحفظ النصوص والصور المنسوخة محليًا على هذا الهاتف (خارج النسخ الاحتياطي) ويعرضها من زر 📋 أعلى لوحة المفاتيح. |
| 707 | `clipboard_images` | Keep copied images | حفظ الصور المنسوخة |
| 708 | `clipboard_images_detail` | Saves copied images locally so you can preview and insert them from the clipboard pill or 📋 panel. | يحفظ الصور المنسوخة محليًا لمعاينتها وإدراجها من شريحة المنسوخ أو لوحة الحافظة 📋. |
| 709 | `clipboard_retention_title` | Keep copied items | مدة الاحتفاظ بالمنسوخ |
| 710 | `clipboard_retention_permanent` | Permanent (Samsung style) | دائم (مثل سامسونج) |
| 711 | `clipboard_retention_permanent_detail` | Keeps items until you delete or clear them. | يبقي العناصر حتى تحذفها أو تمسحها يدويًا. |
| 712 | `clipboard_retention_temporary` | Temporary · 1 hour (SwiftKey / Gboard) | مؤقت · ساعة واحدة (مثل SwiftKey / Gboard) |
| 713 | `clipboard_retention_temporary_detail` | Unpinned items expire automatically 1 hour after copying. | تنتهي العناصر غير المثبّتة تلقائيًا بعد ساعة من نسخها. |
| 714 | `clipboard_retention_day` | 1 day | يوم واحد |
| 715 | `clipboard_retention_day_detail` | Unpinned items expire automatically after 24 hours. | تنتهي العناصر غير المثبّتة تلقائيًا بعد 24 ساعة. |
| 716 | `clipboard_retention_week` | 1 week | أسبوع واحد |
| 717 | `clipboard_retention_week_detail` | Unpinned items expire automatically after 7 days. | تنتهي العناصر غير المثبّتة تلقائيًا بعد 7 أيام. |
| 718 | `clipboard_retention_permanent_short` | Permanent | دائم |
| 719 | `clipboard_retention_temporary_short` | Temporary · 1 hour | مؤقت · ساعة |
| 720 | `clipboard_retention_day_short` | Temporary · 1 day | مؤقت · يوم |
| 721 | `clipboard_retention_week_short` | Temporary · 1 week | مؤقت · أسبوع |
| 722 | `predictive_text` | Predictive text | النص التنبؤي |
| 723 | `predictive_text_detail` | Show word suggestions and next-word predictions above the keys (Arabic &amp; English). | إظهار إكمال الكلمات والتوقّع للكلمة التالية أعلى المفاتيح (العربية والإنجليزية). |
| 724 | `arabic_learn_words` | Learn Arabic words locally | تعلّم الكلمات العربية محليًا |
| 725 | `arabic_learn_words_detail` | Adapts Arabic predictions and next-word pairs to your typing on this phone (excluded from backups). | يطوّر تنبؤات العربية وتوالي الكلمات حسب كتابتك على هذا الهاتف (خارج النسخ الاحتياطي). |
| 726 | `arabic_learn_words_clear` | Clear learned Arabic words | مسح الكلمات العربية المتعلّمة |
| 727 | `arabic_learn_words_clear_confirm` | Clear all locally learned Arabic words and word pairs? | مسح جميع الكلمات العربية وأزواج الكلمات المتعلّمة محليًا؟ |
| 728 | `arabic_learn_words_clear_action` | Clear | مسح |
| 729 | `updates_available` | Hex+ %1$s (build %2$d) is available | يتوفّر Hex+ %1$s (إصدار %2$d) |
| 730 | `updates_download_install` | Download &amp; install update | تنزيل التحديث وتثبيته |
| 731 | `updates_downloading` | Downloading Hex+ %1$s · %2$d%% | جارٍ تنزيل Hex+ %1$s · %2$d%% |
| 732 | `updates_install_now` | Install update now | تثبيت التحديث الآن |
| 733 | `updates_ready_detail` | Hex+ %1$s is downloaded, verified (SHA-256), and ready to install. | تم تنزيل Hex+ %1$s والتحقق منه (SHA-256) وأصبح جاهزًا للتثبيت. |
| 734 | `updates_permission_note` | Android will ask once to allow Hex+ to install updates. Enable it, go back, and tap Install again. | سيطلب Android مرةً واحدة السماح لـ Hex+ بتثبيت التحديثات. فعّل السماح ثم عُد واضغط «تثبيت» مرة أخرى. |
| 735 | `updates_keyboard_note` | Also shown as a compact update pill in the keyboard strip. Android confirms the app signature before updating while keeping your settings and data. | يظهر أيضًا كزر صغير للتحديث في شريط الكيبورد. يتحقق Android من توقيع التطبيق قبل التحديث مع حفظ جميع إعداداتك وبياناتك. |
| 736 | `updates_download_failed` | Couldn’t download the update. Check your connection and try again. | تعذّر تنزيل التحديث. تحقّق من اتصالك وحاول مجددًا. |
| 737 | `updates_verify_failed` | Update verification (SHA-256) failed. Nothing was installed. | فشل التحقق من التحديث (SHA-256). لم يُثبَّت أي شيء. |
| 738 | `updates_auto` | Check for updates automatically | التحقق من التحديثات تلقائيًا |
| 739 | `updates_auto_detail` | Checks Hex+ releases when the app opens and once a day from the keyboard (never in password fields). | يتحقق من إصدارات Hex+ عند فتح التطبيق ومرة واحدة يوميًا من الكيبورد (لا يعمل في حقول كلمات المرور). |
| 740 | `updates_check_now` | Check for updates now | التحقق من التحديثات الآن |
| 741 | `updates_installed` | Installed: Hex+ %1$s · build %2$d | المثبَّت: Hex+ %1$s · إصدار %2$d |
| 742 | `updates_checking` | Checking… | جارٍ التحقق… |
| 743 | `updates_current` | Up to date | محدَّث |
| 744 | `updates_check_failed` | Couldn’t check | تعذّر التحقق |
| 745 | `updates_ready` | Update available | يتوفّر تحديث |
| 746 | `settings_banking` | Banking apps | تطبيقات البنوك |
| 747 | `banking_enabled_count` [one] | %d app enabled | %d تطبيق مفعّل |
| 748 | `banking_enabled_count` [other] | %d apps enabled | %d تطبيق مفعّل |
| 749 | `banking_enabled_count` [zero] | — (other: %d apps enabled) | %d تطبيق مفعّل |
| 750 | `banking_enabled_count` [two] | — (other: %d apps enabled) | %d تطبيقان مفعّلان |
| 751 | `banking_enabled_count` [few] | — (other: %d apps enabled) | %d تطبيقات مفعّلة |
| 752 | `banking_enabled_count` [many] | — (other: %d apps enabled) | %d تطبيقًا مفعّلًا |
| 753 | `banking_intro` | Some banks (such as Al Rajhi) refuse any keyboard other than the phone’s own. Choose these apps and the phone switches to its keyboard as you open them. Hex+ never copies the phone keyboard’s or Microsoft SwiftKey’s identity, and does not try to bypass the bank’s security check. | بعض البنوك (مثل الراجحي) ترفض أي كيبورد غير كيبورد الهاتف. اختر هذه التطبيقات فيتحوّل الهاتف لكيبورده عند فتحها. لا ينتحل Hex+ هوية كيبورد النظام أو Microsoft SwiftKey، ولا يحاول تجاوز فحص بنكي. |
| 754 | `banking_target_title` | Phone keyboard used | كيبورد الهاتف المستخدم |
| 755 | `banking_target_explainer` | Pick the keyboard to switch to when a chosen banking app opens. Samsung Keyboard or Gboard is preferred when enabled. | اختر الكيبورد الذي يتحوّل إليه الهاتف عند فتح تطبيق بنكي مختار. يُفضَّل Samsung Keyboard أو Gboard إذا كان مفعّلًا. |
| 756 | `banking_change_action` | Change | تغيير |
| 757 | `banking_enable_ime_action` | Enable | تفعيل |
| 758 | `banking_no_other_ime` | No other keyboard is enabled. Turn on Samsung Keyboard or Gboard from Android’s keyboard list first. | لا توجد لوحة مفاتيح أخرى مفعّلة. فعّل كيبورد سامسونج أو Google من قائمة لوحات المفاتيح في Android أولًا. |
| 759 | `banking_ime_system` | System keyboard | كيبورد النظام |
| 760 | `banking_search_hint` | Search apps… | ابحث عن التطبيقات… |
| 761 | `banking_no_matching_app` | Add a package by name | إضافة حزمة بالاسم |
| 762 | `banking_no_matching_app_detail` | No launcher app matched. Tap to add the typed package name to the switch list. | لم ينطبق أي تطبيق. انقر لإضافة اسم الحزمة المكتوب إلى القائمة. |
| 763 | `banking_show_all_apps` | Show all apps | إظهار جميع التطبيقات |
| 764 | `banking_show_more_apps` | Show %d more apps | إظهار %d تطبيقًا إضافيًا |
| 765 | `banking_show_suggested_only` | Show suggested banking apps only | إظهار تطبيقات البنوك المقترحة فقط |
| 766 | `banking_safe_open_note` | If the bank still refuses Hex+ before auto-switch runs, open it from a Safe open icon on the home screen so the phone switches first. | إذا رفض البنك Hex+ قبل أن يتحوّل تلقائيًا، افتحه من أيقونة «فتح آمن» على الشاشة الرئيسية ليتحوّل الكيبورد أولًا. |
| 767 | `banking_pin_shortcut` | Add shortcut | إضافة اختصار |
| 768 | `banking_pin_unavailable` | The home screen didn’t allow adding the shortcut | لم تسمح الشاشة الرئيسية بإضافة الاختصار |
| 769 | `banking_shortcut_label` | %s (Safe Open) | %s (فتح آمن) |
| 770 | `banking_shortcut_short_suffix` | (Safe) | (آمن) |
| 771 | `banking_shortcut_pinned` | Shortcut pinned ✓ | الاختصار مثبّت ✓ |
| 772 | `banking_shortcut_update` | Update icon | تحديث الأيقونة |
| 773 | `banking_shortcut_updated` | Safe Open shortcut updated | تم تحديث اختصار الفتح الآمن |
| 774 | `banking_safe_open_aborted` | Keyboard wasn’t switched — bank not opened to avoid the untrusted keyboard warning | لم يتم تغيير لوحة المفاتيح — لم يُفتح البنك لتجنّب رسالة لوحة المفاتيح غير الموثوقة |
| 775 | `banking_loading_apps` | Loading apps… | جارٍ تحميل التطبيقات… |
| 776 | `banking_no_matching_app_hint` | No app matched. To add manually, enter a package name like com.alrajhiretailapp. | لم يطابق أي تطبيق. للإضافة اليدوية أدخل اسم الحزمة مثل com.alrajhiretailapp. |
| 777 | `banking_app_not_installed` | App not installed | التطبيق غير مثبّت |
| 778 | `banking_footer` | After leaving the bank, tap the “Back to Hex+” notification, use the keyboard switch button in the navigation bar, or the globe key to return to Hex+. | بعد الخروج من البنك، اضغط إشعار «الرجوع إلى Hex+» أو استخدم زر تبديل لوحة المفاتيح في شريط التنقل أو زر الكرة للعودة إلى Hex+. |
| 779 | `banking_notifications_title` | Allow notifications | السماح بالإشعارات |
| 780 | `banking_notifications_note` | So the “Back to Hex+” notification can appear after using the phone keyboard in a bank. | ليظهر إشعار «الرجوع إلى Hex+» بعد استخدام كيبورد الهاتف في البنك. |
| 781 | `banking_allow_action` | Allow | السماح |
| 782 | `bank_notification_channel` | Back to Hex+ | الرجوع إلى Hex+ |
| 783 | `bank_notification_title` | Back to Hex+ | الرجوع إلى Hex+ |
| 784 | `bank_notification_text` | Tap here and choose Hex+ from the keyboard list | اضغط هنا واختر Hex+ من قائمة الكيبوردات |
| 785 | `bank_notification_text_for_app` | Switched for %1$s — tap to choose Hex+ | تم التبديل مؤقتًا لأجل %1$s — اضغط لاختيار Hex+ |
| 786 | `banking_no_target_ime` | No other keyboard is enabled for banking apps | لا توجد لوحة مفاتيح أخرى مفعّلة لتطبيقات البنوك |

## 2. `strings_keyboard.xml` — نصوص لوحة المفاتيح

| # | المفتاح (key) | English | العربية |
|---:|---|---|---|
| 787 | `keyboard_hint_hold` | Hold Hex to talk | اضغط مطولًا على Hex للتحدث |
| 788 | `keyboard_hint_password` | Dictation off in password fields | الإملاء متوقف في حقول كلمات المرور |
| 789 | `keyboard_hint_microphone` | Allow the microphone in Hex | السماح بالميكروفون في Hex |
| 790 | `keyboard_hint_hardware` | Tap Hex or press %1$s to dictate | انقر على Hex أو اضغط %1$s للإملاء |
| 791 | `keyboard_hint_hardware_tap` | Tap Hex to dictate | انقر على Hex للإملاء |
| 792 | `voice_only_hint` | Say what you want to type | قل ما تريد كتابته |
| 793 | `voice_only_listening` | Listening… | جارٍ الاستماع… |
| 794 | `voice_only_unavailable` | Dictation can’t start here | لا يمكن بدء الإملاء هنا |
| 795 | `voice_only_back` | Back to your keyboard | العودة إلى لوحة مفاتيحك |
| 796 | `voice_bar_hint` | Tap Hex to talk | انقر على Hex للتحدث |
| 797 | `voice_bar_show_keyboard` | Show keyboard | إظهار لوحة المفاتيح |
| 798 | `voice_bar_kept` | Dictation waiting. Show keyboard to insert it | الإملاء في الانتظار. أظهر لوحة المفاتيح لإدراجه |
| 799 | `keyboard_note_microphone` | Microphone unavailable. Try again. | الميكروفون غير متاح. حاول مرة أخرى. |
| 800 | `keyboard_note_transcribe` | Couldn’t transcribe. Try again. | تعذّر تحويل الكلام إلى نص. حاول مرة أخرى. |
| 801 | `keyboard_note_no_speech` | No speech heard | لم يُسمع كلام |
| 802 | `keyboard_note_mic_muted` | The phone muted the microphone. Check its Modes and microphone access | كتم الهاتف الميكروفون. تحقق من «الأوضاع» ووصول الميكروفون |
| 803 | `keyboard_note_model` | Speech model unavailable | نموذج الكلام غير متاح |
| 804 | `keyboard_note_minute` | Stopped at 1 minute | توقف عند دقيقة واحدة |
| 805 | `keyboard_note_swipe` | Swipe typing isn’t available in %1$s yet | الكتابة بالسحب غير متاحة لـ %1$s بعد |
| 806 | `keyboard_note_dismiss` | Dismiss | إغلاق |
| 807 | `keyboard_note_learned` | Added “%1$s” to your dictionary. Tap to remove | تمت إضافة «%1$s» إلى قاموسك. انقر للإزالة |
| 808 | `keyboard_note_low_memory` | Low on memory: used standard dictation. | الذاكرة منخفضة: تم استخدام الإملاء القياسي. |
| 809 | `keyboard_cancel_dictation` | Cancel dictation | إلغاء الإملاء |
| 810 | `keyboard_finish_dictation` | Finish dictation | إنهاء الإملاء |
| 811 | `keyboard_undo_dictation` | Undo dictation | التراجع عن الإملاء |
| 812 | `keyboard_kept` | Insert dictation | إدراج الإملاء |
| 813 | `keyboard_kept_discard` | Discard dictation | تجاهل الإملاء |
| 814 | `keyboard_pane` | Hex keyboard, %1$s | لوحة مفاتيح Hex، %1$s |
| 815 | `keyboard_shift_on` | Shift enabled | تفعيل الأحرف الكبيرة (Shift) |
| 816 | `keyboard_caps_lock_on` | Caps lock enabled | تفعيل قفل الأحرف الكبيرة (Caps lock) |
| 817 | `keyboard_more_characters` | Show more characters | إظهار المزيد من الأحرف |
| 818 | `keyboard_type_held` | Type %1$s | كتابة %1$s |
| 819 | `keyboard_space_language_action` | Dictation language, %1$s | لغة الإملاء، %1$s |
| 820 | `keyboard_space_dictate_action` | Dictate | إملاء |
| 821 | `keyboard_transcribing` | Transcribing | جارٍ تحويل الكلام إلى نص |
| 822 | `keyboard_recording` | Recording | جارٍ التسجيل |
| 823 | `keyboard_literal` | “%1$s” | «%1$s» |
| 824 | `keyboard_keep` | Keep %1$s | الإبقاء على %1$s |
| 825 | `keyboard_suggest` | Suggest %1$s | اقتراح %1$s |
| 826 | `keyboard_suggest_emoji` | Suggest emoji %1$s | اقتراح الرمز التعبيري %1$s |
| 827 | `keyboard_menu` | Hex menu | قائمة Hex |
| 828 | `keyboard_menu_open` | Hex menu | قائمة Hex |
| 829 | `keyboard_menu_done` | Done | تم |
| 830 | `keyboard_menu_more` | ⋯ | ⋯ |
| 831 | `keyboard_numbers_label` | \?123 | \?123 |
| 832 | `keyboard_numbers_label_arabic` | ١٢٣ | ١٢٣ |
| 833 | `keyboard_numbers` | Numbers and symbols | الأرقام والرموز |
| 834 | `keyboard_letters_label` | ABC | ABC |
| 835 | `keyboard_letters_label_arabic` | أبج | أبج |
| 836 | `keyboard_letters` | Letters | الأحرف |
| 837 | `keyboard_emoji` | Emoji | الرموز التعبيرية |
| 838 | `keyboard_switch_language` | Switch language | تبديل اللغة |
| 839 | `emoji_search_hint` | Search emoji | البحث عن رمز تعبيري |
| 840 | `emoji_search_none` | No emoji | لا توجد رموز تعبيرية |
| 841 | `emoji_search_close` | Close search | إغلاق البحث |
| 842 | `keyboard_tool_paste` | Paste | لصق |
| 843 | `keyboard_tool_copy` | Copy | نسخ |
| 844 | `keyboard_tool_settings` | Keyboard settings | إعدادات لوحة المفاتيح |
| 845 | `keyboard_tool_undo` | Undo autocorrection | التراجع عن التصحيح التلقائي |
| 846 | `keyboard_tools_show` | Show keyboard tools | إظهار أدوات لوحة المفاتيح |
| 847 | `keyboard_tools_hide` | Show suggestions | إظهار الاقتراحات |
| 848 | `keyboard_next` | Next keyboard | لوحة المفاتيح التالية |
| 849 | `keyboard_hex` | Hex dictation | إملاء Hex |
| 850 | `keyboard_space` | Space | مسافة |
| 851 | `keyboard_space_translate` | %1$s → English | %1$s ← الإنجليزية |
| 852 | `keyboard_period` | Period | نقطة |
| 853 | `keyboard_comma` | Comma | فاصلة |
| 854 | `keyboard_at` | At sign | علامة @ |
| 855 | `keyboard_slash` | Slash | شرطة مائلة |
| 856 | `keyboard_correction` | Correction %1$s | تصحيح %1$s |
| 857 | `keyboard_return` | Return | إدخال |
| 858 | `keyboard_page_numbers` | 123 | 123 |
| 859 | `keyboard_page_symbols` | =\\&lt; | =\\&lt; |
| 860 | `keyboard_more_symbols` | More symbols | المزيد من الرموز |
| 861 | `keyboard_page_swiftkey_symbols` | {&amp;= | {&amp;= |
| 862 | `keyboard_tab_label` | Tab | Tab |
| 863 | `keyboard_tab` | Tab | مفتاح الجدولة (Tab) |
| 864 | `keyboard_pad_symbols` | !?# | !?# |
| 865 | `keyboard_pad_symbols_arabic` | !؟# | !؟# |
| 866 | `keyboard_pad` | Number pad | لوحة الأرقام |
| 867 | `keyboard_pad_label` | 12\n34 | 12\n34 |
| 868 | `keyboard_pad_label_arabic` | ١٢\n٣٤ | ١٢\n٣٤ |
| 869 | `keyboard_phone_symbols` | Phone symbols | رموز الهاتف |
| 870 | `keyboard_phone_keypad` | Phone keypad | لوحة مفاتيح الهاتف |
| 871 | `keyboard_symbols` | Symbols | الرموز |
| 872 | `keyboard_pause` | Pause | إيقاف مؤقت |
| 873 | `keyboard_wait` | Wait | انتظار |
| 874 | `keyboard_caps_lock` | Caps lock | قفل الأحرف الكبيرة (Caps lock) |
| 875 | `keyboard_shift` | Shift | مفتاح الأحرف الكبيرة (Shift) |
| 876 | `keyboard_delete` | Delete | حذف |
| 877 | `keyboard_action_done` | Done | تم |
| 878 | `keyboard_action_go` | Go | انتقال |
| 879 | `keyboard_action_next` | Next | التالي |
| 880 | `keyboard_action_previous` | Previous | السابق |
| 881 | `keyboard_action_search` | Search | بحث |
| 882 | `keyboard_action_send` | Send | إرسال |
| 883 | `keyboard_menu_style` | Style | النمط |
| 884 | `keyboard_menu_language` | Language | اللغة |
| 885 | `keyboard_menu_next_dictation` | Next dictation | الإملاء التالي |
| 886 | `keyboard_menu_feedback` | Typing feedback | استجابة الكتابة |
| 887 | `keyboard_menu_accents` | More characters | المزيد من الأحرف |
| 888 | `keyboard_menu_clipboard` | Clipboard | الحافظة |
| 889 | `keyboard_paste_copied` | Paste “%1$s” | لصق «%1$s» |
| 890 | `keyboard_menu_volume` | Volume | مستوى الصوت |
| 891 | `keyboard_clipboard_empty` | Text you copy shows here for an hour | يظهر النص الذي تنسخه هنا لمدة ساعة |
| 892 | `keyboard_clipboard_hint` | Tap to paste, hold to pin or delete | انقر للصق، واضغط مطولًا للتثبيت أو الحذف |
| 893 | `keyboard_clipboard_clear_confirm` [one] | Clear %d copied text? Pinned ones stay. | مسح نص منسوخ واحد (%d)؟ تبقى النصوص المثبّتة. |
| 894 | `keyboard_clipboard_clear_confirm` [other] | Clear %d copied texts? Pinned ones stay. | مسح %d نص منسوخ؟ تبقى النصوص المثبّتة. |
| 895 | `keyboard_clipboard_clear_confirm` [zero] | — (other: Clear %d copied texts? Pinned ones stay.) | مسح %d نص منسوخ؟ تبقى النصوص المثبّتة. |
| 896 | `keyboard_clipboard_clear_confirm` [two] | — (other: Clear %d copied texts? Pinned ones stay.) | مسح نصّين منسوخين (%d)؟ تبقى النصوص المثبّتة. |
| 897 | `keyboard_clipboard_clear_confirm` [few] | — (other: Clear %d copied texts? Pinned ones stay.) | مسح %d نصوص منسوخة؟ تبقى النصوص المثبّتة. |
| 898 | `keyboard_clipboard_clear_confirm` [many] | — (other: Clear %d copied texts? Pinned ones stay.) | مسح %d نصًا منسوخًا؟ تبقى النصوص المثبّتة. |
| 899 | `keyboard_clipboard_pin` | Pin | تثبيت |
| 900 | `keyboard_clipboard_unpin` | Unpin | إلغاء التثبيت |
| 901 | `keyboard_clipboard_pinned` | Pinned | مثبّت |
| 902 | `keyboard_clipboard_delete` | Delete | حذف |
| 903 | `keyboard_clipboard_cancel` | Cancel | إلغاء |
| 904 | `keyboard_clipboard_clear` | Clear | مسح |
| 905 | `keyboard_menu_automatic` | Automatic | تلقائي |
| 906 | `keyboard_paste_english` | Paste in English | لصق بالإنجليزية |
| 907 | `keyboard_paste_spoken` | Paste as spoken | لصق كما نُطق |
| 908 | `keyboard_menu_clean` | Clean up what I say | تنقيح ما أقوله |
| 909 | `keyboard_menu_clean_hint` | Removes filler words and self-corrections | يحذف كلمات الحشو والتصحيح الذاتي |
| 910 | `keyboard_menu_clean_unavailable` | Not for this language | غير متاح لهذه اللغة |
| 911 | `keyboard_menu_translate` | Translate what I say | ترجمة ما أقوله |
| 912 | `keyboard_menu_translate_hint` | Speak Arabic, type in English | تحدّث بالعربية ليُكتب بالإنجليزية |
| 913 | `keyboard_menu_translate_active` | Active · Arabic → English | نشط · العربية ← الإنجليزية |
| 914 | `keyboard_menu_popups` | Key pop-ups | انبثاق المفاتيح |
| 915 | `keyboard_menu_popups_hint` | Shows a magnified key preview when pressed | إظهار معاينة مكبّرة للحرف عند الضغط |
| 916 | `keyboard_menu_haptics` | Key haptics | الاهتزاز اللمسي للمفاتيح |
| 917 | `keyboard_menu_haptics_hint` | Short vibration feedback on key presses | اهتزاز خفيف عند الضغط على المفاتيح |
| 918 | `keyboard_on` | On | مفعّل |
| 919 | `keyboard_off` | Off | متوقف |
| 920 | `keyboard_menu_chosen` | ✓ | ✓ |
| 921 | `keyboard_menu_arrow` | › | › |
| 922 | `keyboard_menu_more_value` | "%1$s  ›" | "%1$s  ›" |
| 923 | `settings_auto_capitalisation` | Auto-capitalisation | الكتابة بحرف كبير تلقائيًا |
| 924 | `settings_auto_capitalisation_detail` | Capitalises the start of sentences | يكتب بداية الجمل بحرف كبير |
| 925 | `ai_assistant_title` | Writing assistant | مساعد الكتابة |
| 926 | `ai_assistant_menu_row` | Writing assistant ✨ | مساعد الكتابة ✨ |
| 927 | `ai_assistant_section_field` | Text in field | أدوات الحقل |
| 928 | `ai_assistant_section_clipboard` | Copied text | أدوات المنسوخ |
| 929 | `ai_assistant_source_selected` | Selected: %1$s | المحدد: %1$s |
| 930 | `ai_assistant_source_field` | Field: %1$s | الحقل: %1$s |
| 931 | `ai_assistant_source_empty` | Type or select text first | اكتب أو حدّد نصًا أولًا |
| 932 | `ai_assistant_source_unavailable` | This field can’t be read | لا يمكن قراءة هذا الحقل |
| 933 | `ai_assistant_truncated_note` | Over 4,000 characters: copy result or select a smaller part to replace | يتجاوز النص 4000 حرف: انسخ النتيجة أو حدّد جزءًا للاستبدال |
| 934 | `ai_assistant_no_clipboard` | No valid copied text | لا يوجد نص منسوخ صالح |
| 935 | `ai_assistant_loading` | Writing… | جارٍ الكتابة… |
| 936 | `ai_assistant_cancel` | Cancel | إلغاء |
| 937 | `ai_assistant_replace` | Replace | استبدال |
| 938 | `ai_assistant_insert` | Insert | إدراج |
| 939 | `ai_assistant_retry` | Try again | إعادة المحاولة |
| 940 | `ai_assistant_copy` | Copy | نسخ |
| 941 | `ai_assistant_copied` | Copied | تم النسخ |
| 942 | `ai_assistant_back` | Back | رجوع |
| 943 | `ai_assistant_text_changed` | Text changed; try again | تغيّر النص؛ أعد المحاولة |
| 944 | `ai_write_hint` | What should I write? | ماذا أكتب لك؟ |
| 945 | `ai_write_action` | Write | اكتب |
| 946 | `ai_write_close` | Close write bar | إغلاق شريط الطلب |
| 947 | `ai_autocheck_chip` | Fix: %1$s | تصحيح: %1$s |
| 948 | `ai_autocheck_apply` | Apply suggested fix: %1$s | تطبيق التصحيح المقترح: %1$s |
| 949 | `ai_autocheck_dismiss` | Dismiss suggested fix | تجاهل التصحيح المقترح |
| 950 | `keyboard_otp_chip` | Insert code %1$s | إدراج الرمز %1$s |
| 951 | `keyboard_arabic_harakat` | Arabic diacritics | التشكيل والحركات |
| 952 | `keyboard_copied_image` | Copied image | صورة منسوخة |
| 953 | `keyboard_image_not_supported` | This field doesn’t support pasting images | هذا الحقل لا يدعم لصق الصور |
| 954 | `keyboard_update_chip` | Update | تحديث |
| 955 | `keyboard_update_install` | Install | تثبيت |
| 956 | `keyboard_update_desc` | Update Hex+ (long-press to hide) | تحديث Hex+ (ضغط مطوّل للإخفاء) |
| 957 | `keyboard_try_fab` | Try keyboard | جرّب الكيبورد |
| 958 | `keyboard_try_hint` | Type here to test live… | اكتب هنا لتجربة الكيبورد مباشرة… |
| 959 | `keyboard_try_close` | Hide test keyboard | إخفاء شريط التجربة |
| 960 | `arabic_layout_selected` | Selected | مُختار |
| 961 | `arabic_layout_picker_hint` | Tap any layout to apply it immediately, or tap Try keyboard below to test live. | انقر على أي تخطيط لتطبيقه فورًا، أو اضغط «جرّب الكيبورد» بالأسفل لتجربته مباشرة. |

## 3. `strings_diagnostics.xml` — نصوص التشخيص (Labs)

| # | المفتاح (key) | English | العربية |
|---:|---|---|---|
| 962 | `labs_troubleshooting` | Troubleshooting | استكشاف الأخطاء وإصلاحها |
| 963 | `diagnostics` | Diagnostics | التشخيص |
| 964 | `diagnostics_detail` | A report on how Hex runs on this phone | تقرير عن كيفية عمل Hex على هذا الهاتف |
| 965 | `diagnostics_contents` | The report has this phone’s model, Android version, memory, processor and vibration support, and Hex’s version, settings, test times and how long your last dictation took. Nothing you typed or said, and nothing is sent. | يتضمن التقرير طراز هذا الهاتف، وإصدار Android، والذاكرة، والمعالج، ودعم الاهتزاز، وإصدار Hex، والإعدادات، وأوقات الاختبارات، ومدة آخر إملاء لك. ولا يتضمن أي شيء مما كتبته أو قلته، ولا يُرسل أي شيء. |
| 966 | `diagnostics_check` | Check this phone | فحص هذا الهاتف |
| 967 | `diagnostics_none` | Tap Check this phone or a test to make the report. | انقر على «فحص هذا الهاتف» أو على اختبار لإنشاء التقرير. |
| 968 | `diagnostics_copy` | Copy report | نسخ التقرير |
| 969 | `diagnostics_speed` | Speed test | اختبار السرعة |
| 970 | `diagnostics_speed_detail` | Transcribes a bundled 11-second English clip twice each way Hex can run it. It can take a few minutes. | يحوّل مقطعًا إنجليزيًا مضمّنًا مدته 11 ثانية إلى نص مرتين بكل طريقة يمكن لـ Hex تشغيله بها. قد يستغرق ذلك بضع دقائق. |
| 971 | `diagnostics_run_app` | Run in the app | التشغيل في التطبيق |
| 972 | `diagnostics_run_keyboard` | Run in the keyboard | التشغيل في لوحة المفاتيح |
| 973 | `diagnostics_run_keyboard_detail` | Then open a text field in another app | ثم افتح حقل نص في تطبيق آخر |
| 974 | `diagnostics_waiting` | Open a text field in another app to start it | افتح حقل نص في تطبيق آخر لبدء ذلك |
| 975 | `diagnostics_running` | Running %1$d of %2$d | جارٍ تشغيل %1$d من %2$d |
| 976 | `diagnostics_done` | Done. The times are in the report. | تم. الأوقات موجودة في التقرير. |
| 977 | `diagnostics_failed` | The speech model didn’t load | لم يتم تحميل نموذج الكلام |
| 978 | `diagnostics_haptics` | Haptics | الاهتزاز اللمسي |
| 979 | `diagnostics_haptics_detail` | Type a few letters in another app, like Messages, then come back here. | اكتب بضعة أحرف في تطبيق آخر، مثل الرسائل، ثم عُد إلى هنا. |
| 980 | `diagnostics_tick` | Tap through the vibrator | اهتزاز عبر الهزّاز |
| 981 | `diagnostics_tick_detail` | What a key press plays, with Hex’s switches | ما يُشغَّل عند ضغط المفتاح، وفق إعدادات التفعيل في Hex |
| 982 | `diagnostics_android_tap` | Tap the way Android does for keyboards | الاهتزاز بالطريقة التي يستخدمها Android للوحات المفاتيح |
| 983 | `diagnostics_android_tap_detail` | Android’s own keyboard tap, which its settings control | الاستجابة اللمسية الخاصة بلوحة المفاتيح في Android، والتي تتحكم فيها إعداداته |
| 984 | `diagnostics_tap_press` | Key press | ضغط المفتاح |
| 985 | `diagnostics_tap_release` | Held key lifting | رفع الإصبع عن المفتاح المضغوط مطوّلًا |
| 986 | `diagnostics_tap_start` | Dictation start | بدء الإملاء |
| 987 | `diagnostics_tap_end` | Dictation end | انتهاء الإملاء |
| 988 | `diagnostics_tap_word` | Held Delete’s word | حذف كلمة بالضغط المطوّل على Delete |
| 989 | `diagnostics_tap_heavy_click` | heavy click | نقرة قوية |
| 990 | `diagnostics_tap_click` | click | نقرة |
| 991 | `diagnostics_tap_tick` | tick | نبضة |
| 992 | `diagnostics_tap_predefined` | %1$s: Android’s %2$s | %1$s: تأثير «%2$s» في Android |
| 993 | `diagnostics_tap_pulse` | %1$s: a %2$d ms pulse %3$s, because this phone doesn’t offer Android’s %4$s | %1$s: نبضة مدتها %2$d مللي ثانية %3$s، لأن هذا الهاتف لا يدعم تأثير «%4$s» في Android |
| 994 | `diagnostics_tap_default_strength` | at the phone’s default strength | بالقوة الافتراضية للهاتف |
| 995 | `diagnostics_tap_strength` | at %1$d%% strength | بقوة %1$d%% |
| 996 | `diagnostics_pulse` | Stronger pulse | نبضة أقوى |
| 997 | `diagnostics_pulse_detail` | A long, full-strength pulse, whatever the switches say | نبضة طويلة بكامل القوة، بغض النظر عن إعدادات التفعيل |
| 998 | `diagnostics_strip_running` | Running Hex’s speed test… | جارٍ تشغيل اختبار سرعة Hex… |
| 999 | `diagnostics_strip_done` | Speed test done. Tap to see it | انتهى اختبار السرعة. انقر لعرضه |
| 1000 | `diagnostics_dismiss` | Dismiss | إغلاق |

## 4. `strings_feedback.xml` — نصوص إرسال الملاحظات

| # | المفتاح (key) | English | العربية |
|---:|---|---|---|
| 1001 | `feedback_send_feedback` | Send feedback | إرسال ملاحظات |
| 1002 | `feedback_problem` | Problem | مشكلة |
| 1003 | `feedback_idea` | Idea | فكرة |
| 1004 | `feedback_question` | Question | سؤال |
| 1005 | `feedback_other` | Other | غير ذلك |
| 1006 | `feedback_subject` | Subject (optional) | الموضوع (اختياري) |
| 1007 | `feedback_message` | What happened, or what would you like? | ماذا حدث، أو ماذا تريد؟ |
| 1008 | `feedback_count` | %1$s of %2$s characters | %1$s من %2$s حرف |
| 1009 | `feedback_pictures` | Pictures | الصور |
| 1010 | `feedback_add` | Add | إضافة |
| 1011 | `feedback_add_picture` | Add a picture | إضافة صورة |
| 1012 | `feedback_picture` | Picture %1$d | الصورة %1$d |
| 1013 | `feedback_remove_picture` | Remove picture %1$d | إزالة الصورة %1$d |
| 1014 | `feedback_window_note` | The first picture is Hex as it was when you opened this. A dictation shown on Home is left out of it. | الصورة الأولى هي لقطة لشاشة Hex عند فتح هذه النافذة، ويُستبعد منها أي نص إملاء معروض في الرئيسية. |
| 1015 | `feedback_picture_unreadable` | That picture couldn’t be opened. | تعذّر فتح تلك الصورة. |
| 1016 | `feedback_email` | Email for a reply (optional) | البريد الإلكتروني للرد (اختياري) |
| 1017 | `feedback_sends_email` | When you tap Send, Hex sends your message, the pictures above, your email, Hex’s version and the language and speech model it dictates with, your phone’s model, Android version and language, the screen you opened this from, and a random install ID that keeps your reports together, to Anomaly’s feedback inbox (Bellhop). Nothing you dictate or type elsewhere is sent. | عند النقر على «إرسال»، يرسل Hex رسالتك، والصور أعلاه، وبريدك الإلكتروني، وإصدار Hex، واللغة ونموذج الكلام الذي يملي به، وطراز هاتفك، وإصدار Android ولغته، والشاشة التي فتحت هذه النافذة منها، ومعرّف تثبيت عشوائي لربط تقاريرك ببعضها، إلى صندوق ملاحظات Anomaly (Bellhop). لا يُرسل أي شيء تمليه أو تكتبه في مكان آخر. |
| 1018 | `feedback_sends_anonymous` | When you tap Send, Hex sends your message, the pictures above, Hex’s version and the language and speech model it dictates with, your phone’s model, Android version and language, and the screen you opened this from to Anomaly’s feedback inbox (Bellhop). Without an email it’s anonymous: no install ID is sent, and it can’t be answered. Nothing you dictate or type elsewhere is sent. | عند النقر على «إرسال»، يرسل Hex رسالتك، والصور أعلاه، وإصدار Hex، واللغة ونموذج الكلام الذي يملي به، وطراز هاتفك، وإصدار Android ولغته، والشاشة التي فتحت هذه النافذة منها إلى صندوق ملاحظات Anomaly (Bellhop). بدون بريد إلكتروني تكون الرسالة مجهولة الهوية: لا يُرسل معرّف تثبيت، ولا يمكن الرد عليها. لا يُرسل أي شيء تمليه أو تكتبه في مكان آخر. |
| 1019 | `feedback_send` | Send | إرسال |
| 1020 | `feedback_sending` | Sending… %1$d%% | جارٍ الإرسال… %1$d%% |
| 1021 | `feedback_retrying` | Sending… trying again | جارٍ الإرسال… إعادة المحاولة |
| 1022 | `feedback_message_too_long` | The message is too long. Keep it under 20,000 characters. | الرسالة طويلة جدًا. اجعلها أقل من 20,000 حرف. |
| 1023 | `feedback_pictures_too_large` | The pictures are too large together. Remove one and try again. | الصور كبيرة جدًا معًا. أزل واحدة وحاول مرة أخرى. |
| 1024 | `feedback_invalid_email` | That email doesn’t look right. Fix it, or clear it to send without one. | يبدو أن هذا البريد الإلكتروني غير صحيح. صححه، أو امسحه للإرسال بدونه. |
| 1025 | `feedback_offline` | Couldn’t send: your phone seems to be offline. Your message is still here; try again when you’re connected. | تعذّر الإرسال: يبدو أن هاتفك غير متصل. رسالتك لا تزال هنا؛ حاول مرة أخرى عند الاتصال. |
| 1026 | `feedback_too_large` | That’s too large to send. Remove a picture, or add a smaller one, and try again. | الحجم كبير جدًا للإرسال. أزل صورة، أو أضف صورة أصغر، وحاول مرة أخرى. |
| 1027 | `feedback_unsupported_image` | One of the pictures couldn’t be read. Remove it and try again. | تعذّرت قراءة إحدى الصور. أزلها وحاول مرة أخرى. |
| 1028 | `feedback_try_later` | Too many reports right now. Try again in a little while. | هناك تقارير كثيرة جدًا الآن. حاول مرة أخرى بعد قليل. |
| 1029 | `feedback_unavailable` | Feedback is unavailable in this version of Hex. | الملاحظات غير متاحة في هذا الإصدار من Hex. |
| 1030 | `feedback_failed` | Couldn’t send your feedback. Try again in a little while. | تعذّر إرسال ملاحظاتك. حاول مرة أخرى بعد قليل. |
| 1031 | `feedback_thanks_title` | Thanks for your feedback | شكرًا على ملاحظاتك |
| 1032 | `feedback_thanks_email` | It’s with the Hex team. If they reply, you’ll get an email at %1$s, and you’ll need to confirm your address once from that email. Nothing has been emailed yet. | وصلت إلى فريق Hex. إذا ردوا، ستتلقى بريدًا إلكترونيًا على %1$s، وستحتاج إلى تأكيد عنوانك مرة واحدة من ذلك البريد. لم يُرسل أي بريد إلكتروني بعد. |
| 1033 | `feedback_thanks_anonymous` | It’s with the Hex team. You didn’t add an email, so it was sent anonymously and can’t be answered. | وصلت إلى فريق Hex. لم تضف بريدًا إلكترونيًا، لذا أُرسلت مجهولة الهوية ولا يمكن الرد عليها. |
| 1034 | `feedback_thanks` | It’s with the Hex team. | وصلت إلى فريق Hex. |

## 5. `strings_emoji.xml` — عناوين أقسام الرموز التعبيرية

| # | المفتاح (key) | English | العربية |
|---:|---|---|---|
| 1035 | `emoji_category_recent` | Recently used | المستخدمة مؤخرًا |
| 1036 | `emoji_category_emotions` | Smileys and emotions | الوجوه المبتسمة والمشاعر |
| 1037 | `emoji_category_people` | People | الأشخاص |
| 1038 | `emoji_category_animals_nature` | Animals and nature | الحيوانات والطبيعة |
| 1039 | `emoji_category_food_drink` | Food and drink | الطعام والشراب |
| 1040 | `emoji_category_travel_places` | Travel and places | السفر والأماكن |
| 1041 | `emoji_category_activity` | Activities and events | الأنشطة والفعاليات |
| 1042 | `emoji_category_objects` | Objects | الأشياء |
| 1043 | `emoji_category_symbols` | Symbols | الرموز |
| 1044 | `emoji_category_flags` | Flags | الأعلام |

---

## ملاحظات المراجعة

- طُبّقت مراجعة الترجمة الكاملة (مراجعة «التعليق على الترجمة»): تهريب XML في مفاتيح مثل `keyboard_page_symbols`، وعلامتا التنصيص في `language_list_separator`، وصيغ الجمع الست لكل `<plurals>`، وتوحيد المصطلحات (التصحيحات، تفعيل، تنقيح ما أقوله، انبثاق المفاتيح، النص الناتج، منقّح…)، وإصلاح التذكير/التأنيث والتراكيب الحرفية.
- أضيفت صيغ الجمع الكاملة (`zero`, `one`, `two`, `few`, `many`, `other`) لكل صيغ الجمع العربية مع إبقاء كل الـ placeholders في جميع الصيغ؛ الجدول أعلاه يعرض صيغ الإنجليزية مع مقابلها العربي لكل صيغة متاحة في الإنجليزية.
- النصوص التي بقيت بالإنجليزية عمدًا: أسماء العلامات والمنتجات (`Hex`, `OpenCode`, `OpenCode Go`, `OpenCode Models`, `Labs`, `Whisper`, `SwiftKey`, `Gboard`, `Android`, `Wi-Fi`)، وأسماء المفاتيح الفنية (`Shift`, `Caps lock`, `Tab`)، ورموز لوحات المفاتيح (`ABC`, `123`, `=<`, `{&=`) — إن رغبت بتعريب أسماء المفاتيح يمكن تعديلها.
- الأوامر الصوتية في `dictation_format_lists_detail` و`dictation_spoken_punctuation_detail` بقيت بالإنجليزية (`first, second`, `bullet`, `comma`, `question mark`) لأن محرك الإملاء يتعرّف عليها بالإنجليزية؛ إذا أضيف دعم لأوامر عربية لاحقًا فلتُحدَّث هذان النصان.
- أسماء المفاتيح لقارئ الشاشة (`keyboard_shift_on`, `keyboard_caps_lock_on`, `keyboard_tab`, `keyboard_caps_lock`, `keyboard_shift`) صارت معرّبة مع إبقاء الاسم الفني بين قوسين، بينما بقي النص الظاهر على زر Tab كما هو (`Tab`).
- النصوص الطويلة جدًا (سياسات الخصوصية، التشخيص) ترجمتها تفسيرية وقد تحتاج صياغة أدق من متحدث أصلي.


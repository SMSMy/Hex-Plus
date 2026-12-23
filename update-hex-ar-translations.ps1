# Regenerates HEX_AR_TRANSLATIONS.md from res/values (English) and res/values-ar (Arabic).
# Run after editing any Arabic string: .\update-hex-ar-translations.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$base = Join-Path $root 'android\app\src\main\res\values'
$ar = Join-Path $root 'android\app\src\main\res\values-ar'
$files = @(
    @{ Name = 'strings.xml'; Title = 'نصوص التطبيق الرئيسية' },
    @{ Name = 'strings_keyboard.xml'; Title = 'نصوص لوحة المفاتيح' },
    @{ Name = 'strings_diagnostics.xml'; Title = 'نصوص التشخيص (Labs)' },
    @{ Name = 'strings_feedback.xml'; Title = 'نصوص إرسال الملاحظات' },
    @{ Name = 'strings_emoji.xml'; Title = 'عناوين أقسام الرموز التعبيرية' }
)

function Esc([string]$s) {
    if ($null -eq $s) { return '' }
    return $s.Replace('&', '&amp;').Replace('<', '&lt;').Replace('>', '&gt;').Replace('|', '\|').Replace("`r`n", '<br>').Replace("`n", '<br>').Replace("`r", '<br>')
}

$stringsCount = 0; $pluralCount = 0; $pluralItems = 0; $keyCount = 0
foreach ($f in $files) {
    [xml]$bx = [System.IO.File]::ReadAllText((Join-Path $base $f.Name), [System.Text.Encoding]::UTF8)
    [xml]$ax = [System.IO.File]::ReadAllText((Join-Path $ar $f.Name), [System.Text.Encoding]::UTF8)
    $stringsCount += @($bx.resources.ChildNodes | Where-Object { $_.NodeType -eq [System.Xml.XmlNodeType]::Element -and $_.LocalName -eq 'string' }).Count
    $plurals = @($bx.resources.ChildNodes | Where-Object { $_.NodeType -eq [System.Xml.XmlNodeType]::Element -and $_.LocalName -eq 'plurals' })
    $pluralCount += $plurals.Count
    foreach ($p in $plurals) {
        $name = $p.GetAttribute('name')
        $arPlural = $ax.resources.ChildNodes | Where-Object { $_.NodeType -eq [System.Xml.XmlNodeType]::Element -and $_.LocalName -eq 'plurals' -and $_.GetAttribute('name') -eq $name } | Select-Object -First 1
        if ($arPlural) { $pluralItems += @($arPlural.SelectNodes('item')).Count }
    }
    $keyCount += @($bx.resources.ChildNodes | Where-Object { $_.NodeType -eq [System.Xml.XmlNodeType]::Element -and $_.GetAttribute('name') }).Count
}

$sb = [System.Text.StringBuilder]::new()
function Line([string]$s = '') { [void]$sb.AppendLine($s) }

Line '# Hex AR — مراجعة الترجمة العربية'
Line ''
Line 'هذا الملف يعرض كل النصوص العربية المستخدمة في واجهة **Hex AR** مقابل النص الإنجليزي الأصلي، لتسهيل المراجعة والتحسين.'
Line ''
Line '- المصدر: `android/app/src/main/res/values/` (الإنجليزية) و `android/app/src/main/res/values-ar/` (العربية).'
Line "- عدد المدخلات: **$keyCount** مدخلاً ($stringsCount نصًا + $pluralCount صيغة جمع) موزعة على 5 ملفات (إجمالي $($stringsCount + $pluralItems) صفاً: $stringsCount نصًا + $pluralItems صيغة جمع عربية بالصيغ الست)."
Line '- بعد تعديل أي نص هنا، أرسل التعديلات وسأطبقها على ملفات `values-ar/*.xml` ثم أفحصها بـ `check-hex-ar-translations.ps1` وأعيد بناء الـ APK، أو ولّد هذا الملف بـ `update-hex-ar-translations.ps1`.'
Line '- Placeholders مثل `%1$s` و`%2$d` و`%1$d%%` يجب أن تبقى كما هي بالضبط في كل صيغة. صيغ الجمع العربية تستخدم الصيغ الست: `zero`, `one`, `two`, `few`, `many`, `other`.'
Line ''
Line '## مصطلحات موحّدة مستخدمة'
Line ''
Line '| المصطلح | الترجمة المعتمدة |'
Line '|---|---|'
Line '| Dictation / Dictate | الإملاء / بدء الإملاء (أو إملاء) |'
Line '| Labs | المختبرات (الميزات التجريبية؛ مع إبقاء اسم Labs في النصوص التقنية) |'
Line '| Keyboard layout | تخطيط لوحة المفاتيح |'
Line '| Clean up what I say | تنقيح ما أقوله |'
Line '| Translate what I say | ترجمة ما أقوله |'
Line '| Custom vocabulary | المفردات المخصصة |'
Line '| Word replacements | استبدال الكلمات |'
Line '| Haptics | الاهتزاز اللمسي |'
Line '| Typing feedback | استجابة الكتابة |'
Line '| Personal dictionary | القاموس الشخصي |'
Line '| Voice only | الصوت فقط |'
Line '| Clipboard history | سجل الحافظة |'
Line '| Auto / Automatic | تلقائي |'
Line '| Output | النص الناتج |'
Line '| Polished | منقّح |'
Line '| Key pop-ups | انبثاق المفاتيح |'
Line '| Speech recognizer for apps | التعرّف على الكلام للتطبيقات |'
Line '| Answer apps'' speech requests | الاستجابة لطلبات الكلام من التطبيقات |'
Line '| Fixes (word fixes) | التصحيحات |'
Line '| Turn on | تفعيل |'
Line '| OpenCode AI polish | تحسين الصياغة عبر OpenCode |'
Line '| Skill instruction | تعليمات المهارة |'
Line ''

$total = 0; $idx = 1; $problems = @()
foreach ($f in $files) {
    $bp = Join-Path $base $f.Name; $ap = Join-Path $ar $f.Name
    [xml]$bx = [System.IO.File]::ReadAllText($bp, [System.Text.Encoding]::UTF8)
    [xml]$ax = [System.IO.File]::ReadAllText($ap, [System.Text.Encoding]::UTF8)
    $am = @{}
    foreach ($n in $ax.resources.ChildNodes) {
        if ($n.NodeType -ne [System.Xml.XmlNodeType]::Element) { continue }
        $k = $n.GetAttribute('name'); if (-not $k) { continue }
        if ($n.LocalName -eq 'string') { $am[$k] = $n.InnerText }
        elseif ($n.LocalName -eq 'plurals') {
            foreach ($it in $n.SelectNodes('item')) { $am["$k [$($it.GetAttribute('quantity'))]"] = $it.InnerText }
        }
    }
    Line "## $idx. ``$($f.Name)`` — $($f.Title)"
    Line ''
    Line '| # | المفتاح (key) | English | العربية |'
    Line '|---:|---|---|---|'
    $rows = 0
    foreach ($n in $bx.resources.ChildNodes) {
        if ($n.NodeType -ne [System.Xml.XmlNodeType]::Element) { continue }
        $k = $n.GetAttribute('name'); if (-not $k) { continue }
        if ($n.LocalName -eq 'string') {
            $total++; $rows++; $arText = $am[$k]
            if (-not $am.ContainsKey($k)) { $problems += "MISSING Arabic: $($f.Name) $k" }
            Line "| $total | ``$k`` | $(Esc $n.InnerText) | $(Esc $arText) |"
        } elseif ($n.LocalName -eq 'plurals') {
            $shown = @()
            foreach ($it in $n.SelectNodes('item')) {
                $q = $it.GetAttribute('quantity'); $total++; $rows++; $shown += $q
                $arKey = "$k [$q]"
                if (-not $am.ContainsKey($arKey)) { $problems += "MISSING Arabic plural: $($f.Name) $arKey" }
                Line "| $total | ``$k`` [$q] | $(Esc $it.InnerText) | $(Esc $am[$arKey]) |"
            }
            # Extra Arabic-only plural forms (zero, two, few, many) are shown with the English `other` text for context.
            $otherText = ($n.SelectNodes('item') | Where-Object { $_.GetAttribute('quantity') -eq 'other' } | Select-Object -First 1).InnerText
            foreach ($q in @('zero', 'one', 'two', 'few', 'many', 'other')) {
                if ($shown -contains $q) { continue }
                $arKey = "$k [$q]"
                if (-not $am.ContainsKey($arKey)) { $problems += "MISSING Arabic plural: $($f.Name) $arKey"; continue }
                $total++; $rows++
                Line "| $total | ``$k`` [$q] | — (other: $(Esc $otherText)) | $(Esc $am[$arKey]) |"
            }
        }
    }
    Line ''
    $idx++
}

Line '---'
Line ''
Line '## ملاحظات المراجعة'
Line ''
Line '- طُبّقت مراجعة الترجمة الكاملة (مراجعة «التعليق على الترجمة»): تهريب XML في مفاتيح مثل `keyboard_page_symbols`، وعلامتا التنصيص في `language_list_separator`، وصيغ الجمع الست لكل `<plurals>`، وتوحيد المصطلحات (التصحيحات، تفعيل، تنقيح ما أقوله، انبثاق المفاتيح، النص الناتج، منقّح…)، وإصلاح التذكير/التأنيث والتراكيب الحرفية.'
Line '- أضيفت صيغ الجمع الكاملة (`zero`, `one`, `two`, `few`, `many`, `other`) لكل صيغ الجمع العربية مع إبقاء كل الـ placeholders في جميع الصيغ؛ الجدول أعلاه يعرض صيغ الإنجليزية مع مقابلها العربي لكل صيغة متاحة في الإنجليزية.'
Line '- النصوص التي بقيت بالإنجليزية عمدًا: أسماء العلامات والمنتجات (`Hex`, `OpenCode`, `OpenCode Go`, `OpenCode Models`, `Labs`, `Whisper`, `SwiftKey`, `Gboard`, `Android`, `Wi-Fi`)، وأسماء المفاتيح الفنية (`Shift`, `Caps lock`, `Tab`)، ورموز لوحات المفاتيح (`ABC`, `123`, `=<`, `{&=`) — إن رغبت بتعريب أسماء المفاتيح يمكن تعديلها.'
Line '- الأوامر الصوتية في `dictation_format_lists_detail` و`dictation_spoken_punctuation_detail` بقيت بالإنجليزية (`first, second`, `bullet`, `comma`, `question mark`) لأن محرك الإملاء يتعرّف عليها بالإنجليزية؛ إذا أضيف دعم لأوامر عربية لاحقًا فلتُحدَّث هذان النصان.'
Line '- أسماء المفاتيح لقارئ الشاشة (`keyboard_shift_on`, `keyboard_caps_lock_on`, `keyboard_tab`, `keyboard_caps_lock`, `keyboard_shift`) صارت معرّبة مع إبقاء الاسم الفني بين قوسين، بينما بقي النص الظاهر على زر Tab كما هو (`Tab`).'
Line '- النصوص الطويلة جدًا (سياسات الخصوصية، التشخيص) ترجمتها تفسيرية وقد تحتاج صياغة أدق من متحدث أصلي.'
Line ''

if ($problems.Count) {
    Write-Host 'WARNING: missing Arabic entries:' -ForegroundColor Yellow
    $problems | ForEach-Object { Write-Host "  $_" }
}
$out = Join-Path $root 'HEX_AR_TRANSLATIONS.md'
[System.IO.File]::WriteAllText($out, $sb.ToString(), [System.Text.UTF8Encoding]::new($false))
Write-Output "Generated $out | keys=$keyCount strings=$stringsCount plurals=$pluralCount items=$pluralItems rows=$total"

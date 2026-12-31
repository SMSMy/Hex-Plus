package ly.anoma.hex

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import ly.anoma.hex.typing.ArabicPredictor

/** Pure-JVM help topic payload for offline search/filtering (JVM-testable without Android resources). */
internal data class HelpItemText(
    val id: String,
    val category: String,
    val title: String,
    val body: String,
    val keywords: String = "",
)

/** Offline help search across title, body, category and keywords (English lowercase + Arabic orthography fold). */
internal object HelpCatalog {
    fun filter(items: List<HelpItemText>, query: String): List<HelpItemText> {
        val q = query.trim()
        if (q.isEmpty()) return items
        val lower = q.lowercase(Locale.ROOT)
        val norm = ArabicPredictor.normalize(q)
        return items.filter { item ->
            val hayLower = (item.title + " " + item.body + " " + item.category + " " + item.keywords).lowercase(Locale.ROOT)
            if (hayLower.contains(lower)) return@filter true
            if (norm.isNotEmpty()) {
                val hayNorm = ArabicPredictor.normalize(item.title + " " + item.body + " " + item.category + " " + item.keywords)
                if (hayNorm.contains(norm)) return@filter true
            }
            false
        }
    }
}

private data class HelpEntry(
    val id: String,
    val categoryRes: Int,
    val titleRes: Int,
    val bodyRes: Int,
    val keywordsRes: Int,
)

private val HELP_ENTRIES: List<HelpEntry> = listOf(
    // 1. Arabic typing & layouts
    HelpEntry("arabic_layouts", R.string.help_cat_typing, R.string.help_arabic_layouts_title, R.string.help_arabic_layouts_body, R.string.help_arabic_layouts_kw),
    HelpEntry("arabic_hints", R.string.help_cat_typing, R.string.help_arabic_hints_title, R.string.help_arabic_hints_body, R.string.help_arabic_hints_kw),
    HelpEntry("arabic_shortcuts", R.string.help_cat_typing, R.string.help_arabic_shortcuts_title, R.string.help_arabic_shortcuts_body, R.string.help_arabic_shortcuts_kw),
    HelpEntry("arabic_hamza_fix", R.string.help_cat_typing, R.string.help_arabic_hamza_fix_title, R.string.help_arabic_hamza_fix_body, R.string.help_arabic_hamza_fix_kw),
    HelpEntry("fix_layout", R.string.help_cat_typing, R.string.help_fix_layout_title, R.string.help_fix_layout_body, R.string.help_fix_layout_kw),
    // 2. Local voice dictation
    HelpEntry("dictation_local", R.string.help_cat_dictation, R.string.help_dictation_local_title, R.string.help_dictation_local_body, R.string.help_dictation_local_kw),
    HelpEntry("dictation_models", R.string.help_cat_dictation, R.string.help_dictation_models_title, R.string.help_dictation_models_body, R.string.help_dictation_models_kw),
    HelpEntry("dictation_translate", R.string.help_cat_dictation, R.string.help_dictation_translate_title, R.string.help_dictation_translate_body, R.string.help_dictation_translate_kw),
    // 3. Encrypted clipboard & Smart Paste
    HelpEntry("clipboard_encrypted", R.string.help_cat_clipboard, R.string.help_clipboard_encrypted_title, R.string.help_clipboard_encrypted_body, R.string.help_clipboard_encrypted_kw),
    HelpEntry("clipboard_smart", R.string.help_cat_clipboard, R.string.help_clipboard_smart_title, R.string.help_clipboard_smart_body, R.string.help_clipboard_smart_kw),
    HelpEntry("clipboard_search", R.string.help_cat_clipboard, R.string.help_clipboard_search_title, R.string.help_clipboard_search_body, R.string.help_clipboard_search_kw),
    HelpEntry("backup_widget", R.string.help_cat_clipboard, R.string.help_backup_widget_title, R.string.help_backup_widget_body, R.string.help_backup_widget_kw),
    // 4. Services hub & quick tools
    HelpEntry("gestures_guide", R.string.help_cat_typing, R.string.help_gestures_guide_title, R.string.help_gestures_guide_body, R.string.help_gestures_guide_kw),
    HelpEntry("services_hub", R.string.help_cat_tools, R.string.help_services_hub_title, R.string.help_services_hub_body, R.string.help_services_hub_kw),
    HelpEntry("selection_enter", R.string.help_cat_tools, R.string.help_selection_and_enter_title, R.string.help_selection_and_enter_body, R.string.help_selection_and_enter_kw),
    HelpEntry("inline_calc", R.string.help_cat_tools, R.string.help_inline_calc_title, R.string.help_inline_calc_body, R.string.help_inline_calc_kw),
    HelpEntry("undo_profiles", R.string.help_cat_tools, R.string.help_undo_profiles_title, R.string.help_undo_profiles_body, R.string.help_undo_profiles_kw),
    HelpEntry("keyboard_shape", R.string.help_cat_typing, R.string.help_keyboard_shape_title, R.string.help_keyboard_shape_body, R.string.help_keyboard_shape_kw),
    HelpEntry("smart_spacing", R.string.help_cat_typing, R.string.help_smart_spacing_title, R.string.help_smart_spacing_body, R.string.help_smart_spacing_kw),
    // 5. Themes & Material You
    HelpEntry("themes_material", R.string.help_cat_themes, R.string.help_themes_material_title, R.string.help_themes_material_body, R.string.help_themes_material_kw),
    HelpEntry("themes_font_shape", R.string.help_cat_themes, R.string.help_themes_font_shape_title, R.string.help_themes_font_shape_body, R.string.help_themes_font_shape_kw),
    // 6. AI Writing & Settings Assistant
    HelpEntry("ai_writing", R.string.help_cat_ai, R.string.help_ai_writing_title, R.string.help_ai_writing_body, R.string.help_ai_writing_kw),
    HelpEntry("settings_assistant", R.string.help_cat_ai, R.string.help_settings_assistant_title, R.string.help_settings_assistant_body, R.string.help_settings_assistant_kw),
    // 7. Banking apps & privacy
    HelpEntry("banking_safe", R.string.help_cat_privacy, R.string.help_banking_safe_title, R.string.help_banking_safe_body, R.string.help_banking_safe_kw),
    HelpEntry("privacy_local", R.string.help_cat_privacy, R.string.help_privacy_local_title, R.string.help_privacy_local_body, R.string.help_privacy_local_kw),
)

@Composable
internal fun HelpSettingsPage() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val allItems = remember {
        val list = ArrayList<Pair<HelpEntry, HelpItemText>>(HELP_ENTRIES.size)
        for (e in HELP_ENTRIES) {
            val text = HelpItemText(
                id = e.id,
                category = context.getString(e.categoryRes),
                title = context.getString(e.titleRes),
                body = context.getString(e.bodyRes),
                keywords = context.getString(e.keywordsRes),
            )
            list.add(e to text)
        }
        list
    }
    var query by remember { mutableStateOf("") }
    val filtered = remember(allItems, query) {
        val texts = allItems.map { it.second }
        val allowed = HelpCatalog.filter(texts, query).mapTo(HashSet()) { it.id }
        allItems.filter { it.first.id in allowed }
    }
    val ink = colorResource(R.color.ink)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 15.sp),
                cursorBrush = SolidColor(ink),
                decorationBox = { field ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Label(stringResource(R.string.help_search_hint), muted = true, size = 14)
                            field()
                        }
                        if (query.isNotEmpty()) {
                            Label(stringResource(R.string.help_search_clear), size = 14, weight = FontWeight.Medium,
                                mod = Modifier.clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) { query = "" }
                                    .padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                },
            )
        }

        if (filtered.isEmpty()) {
            Label(
                stringResource(R.string.help_search_empty),
                muted = true,
                size = 14,
                lines = Int.MAX_VALUE,
                mod = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        } else {
            var lastCategoryRes: Int? = null
            for ((entry, text) in filtered) {
                if (entry.categoryRes != lastCategoryRes) {
                    lastCategoryRes = entry.categoryRes
                    Label(
                        text.category,
                        muted = true,
                        size = 14,
                        mod = Modifier.padding(start = 16.dp, top = 4.dp),
                    )
                }
                Card {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Label(text.title, weight = FontWeight.SemiBold, size = 15, lines = 2)
                        Label(text.body, muted = true, size = 13, lines = Int.MAX_VALUE, direction = TextDirection.Unspecified)
                    }
                }
            }
        }
    }
}

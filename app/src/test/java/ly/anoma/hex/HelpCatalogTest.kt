package ly.anoma.hex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpCatalogTest {
    private val items = listOf(
        HelpItemText(
            id = "themes",
            category = "الثيمات وألوان النظام",
            title = "14 ثيمًا مدمجًا وألوان النظام",
            body = "أوبسيديان وزمردي وجرافيت Material You",
            keywords = "ثيمات ماتيريال ألوان",
        ),
        HelpItemText(
            id = "clipboard",
            category = "Encrypted clipboard & Smart Paste",
            title = "Smart Paste actions",
            body = "IBAN and clean link with AES-256-GCM",
            keywords = "clipboard search",
        ),
    )

    @Test fun blankQueryReturnsAllItems() {
        assertEquals(items, HelpCatalog.filter(items, ""))
        assertEquals(items, HelpCatalog.filter(items, "   "))
    }

    @Test fun englishQueryMatchesCaseInsensitive() {
        val result = HelpCatalog.filter(items, "iban")
        assertEquals(listOf("clipboard"), result.map { it.id })
        assertEquals(listOf("clipboard"), HelpCatalog.filter(items, "CLIPBOARD").map { it.id })
    }

    @Test
    fun arabicQueryUsesNormalization() {
        // "ماتيريال" matches keyword; "الثيمات" matches category/title; unhamzated "الووان" test normalizing
        assertEquals(listOf("themes"), HelpCatalog.filter(items, "ثيمات").map { it.id })
        val normalized = HelpCatalog.filter(items, "ماتيريال")
        assertEquals(listOf("themes"), normalized.map { it.id })
        assertEquals(listOf("themes"), HelpCatalog.filter(items, "الوان").map { it.id })
        assertTrue(HelpCatalog.filter(items, "لا يوجد شيء").isEmpty())
    }
}

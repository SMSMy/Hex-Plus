package ly.anoma.hex.speech

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechHallucinationsTest {
    private val arabicOptions = SpeechOptions(Style.Polished, DictationLanguage.Arabic, true, false)
    private val englishOptions = SpeechOptions(Style.Polished, DictationLanguage.English, true, false)

    @Test fun standaloneArabicHallucinationsBecomeEmpty() {
        val cases = listOf(
            "شكرًا على المشاهدة",
            "شكراً لكم على المشاهدة.",
            "شكرا على المشاهده",
            "شُكْرًا لَكُمْ عَلَى المُشَاهَدَةِ؟",
            "إشتركوا في القناة",
            "اشتركوا في القناة!",
            "اشتركو في القناة",
            "شـــكـــرًا على المشاهدة",
            "ترجمة نانسي قنقر",
            "تَرْجَمَةُ نَانْسِي قَنْقَرْ...",
            "«شكرًا على المشاهدة»",
        )
        for (input in cases) {
            assertEquals(input, "", SpeechHallucinations.clean(input))
        }
    }

    @Test fun standaloneEnglishHallucinationsBecomeEmpty() {
        val cases = listOf(
            "Thanks for watching!",
            "Thank you for watching.",
            "THANKS FOR WATCHING",
            "Please subscribe",
            "\"Please subscribe!\"",
            "(Thanks for watching)",
            "Subtitles by Amara",
            "Subtitles by the Amara.org community",
            "Subtitles by the Amara.org community.",
        )
        for (input in cases) {
            assertEquals(input, "", SpeechHallucinations.clean(input))
        }
    }

    @Test fun englishPatternsAreLocaleIndependentUnderTurkishDefault() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("", SpeechHallucinations.clean("SUBTITLES BY AMARA.ORG"))
            assertEquals("", SpeechHallucinations.clean("PLEASE SUBSCRIBE"))
            assertEquals("", SpeechHallucinations.clean("THANK YOU FOR WATCHING"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun repeatedAndMultiLineHallucinationsBecomeEmpty() {
        val cases = listOf(
            "شكرًا على المشاهدة. شكرًا على المشاهدة.",
            "شكرًا على المشاهدة\nاشتركوا في القناة",
            "شكرًا على المشاهدة، اشتركوا في القناة",
            "Thanks for watching, please subscribe.",
            "... شكرًا على المشاهدة",
            "شكرًا على المشاهدة. ...",
        )
        for (input in cases) {
            assertEquals(input, "", SpeechHallucinations.clean(input))
        }
    }

    @Test fun leadingAndTrailingHallucinationsAreStrippedPreservingOriginalText() {
        assertEquals(
            "سنتحدث عن المشروع.",
            SpeechHallucinations.clean("سنتحدث عن المشروع. شكرًا على المشاهدة"),
        )
        assertEquals(
            "سَنَتَحَدَّثُ عَنِ المَشْرُوعِ.",
            SpeechHallucinations.clean("سَنَتَحَدَّثُ عَنِ المَشْرُوعِ. شُكْرًا لَكُمْ عَلَى المُشَاهَدَةِ."),
        )
        assertEquals(
            "سنتحدث عن المشروع.",
            SpeechHallucinations.clean("شكرًا على المشاهدة. سنتحدث عن المشروع."),
        )
        assertEquals(
            "سنتحدث عن المشروع",
            SpeechHallucinations.clean("سنتحدث عن المشروع\nشكرًا على المشاهدة"),
        )
        assertEquals(
            "Hello world!",
            SpeechHallucinations.clean("Thanks for watching.\nHello world! Please subscribe."),
        )
        assertEquals(
            "السعر 3.5 ريال.",
            SpeechHallucinations.clean("السعر 3.5 ريال. شكرًا على المشاهدة"),
        )
        assertEquals(
            "أهلاً!",
            SpeechHallucinations.clean("أهلاً! ... شكرًا على المشاهدة"),
        )
        assertEquals(
            "Visit example.com.",
            SpeechHallucinations.clean("Visit example.com. Subtitles by the Amara.org community"),
        )
    }

    @Test fun realSpeechAndMidSentenceOccurrencesStayUnchanged() {
        val unchanged = listOf(
            "مرحبا، كيف حالك؟",
            "please subscribe to my newsletter",
            "اشتركوا في القناة ثم سنبدأ",
            "subtitles bypass the filter",
            "Subtitles by " + "a".repeat(70),
            "Subtitles by default are turned off.",
            "Subtitles by the way are out of sync.",
            "Subtitles by Amara, let's fix the audio.",
            "أولًا. شكرًا على المشاهدة. ثانيًا.",
            "...",
        )
        for (input in unchanged) {
            assertEquals(input, input, SpeechHallucinations.clean(input))
        }
        assertEquals("", SpeechHallucinations.clean(""))
        assertEquals("", SpeechHallucinations.clean("   "))
    }

    @Test fun prepareTranscriptPreservesNullFailureAndStripsHallucinationsBeforeFormatting() {
        val failed = prepareTranscript(null, arabicOptions)
        assertNull(failed.cleaned)
        assertNull(failed.formatted)
        assertFalse(failed.stripped)

        val hallucinationOnly = prepareTranscript("شكرًا على المشاهدة", arabicOptions)
        assertEquals("", hallucinationOnly.cleaned)
        assertEquals("", hallucinationOnly.formatted)
        assertTrue(hallucinationOnly.stripped)

        val blank = prepareTranscript("   ", arabicOptions)
        assertEquals("", blank.cleaned)
        assertEquals("", blank.formatted)
        assertFalse(blank.stripped)

        val mixed = prepareTranscript("سنتحدث عن المشروع. شكرًا على المشاهدة", arabicOptions)
        assertEquals("سنتحدث عن المشروع.", mixed.cleaned)
        assertEquals("سنتحدث عن المشروع.", mixed.formatted)
        assertTrue(mixed.stripped)
        val edit = DictationEdits.classify(mixed.cleaned, mixed.formatted!!, "سنتحدث عن المشروع.")
        assertEquals(DictationOutcome.Kept, edit?.outcome)
        val keptWords = edit?.keptHeard?.flatten().orEmpty()
        assertTrue(keptWords.none { it.contains("شكر") || it.contains("مشاهد") })

        val clean = prepareTranscript("مرحبا، كيف حالك؟", arabicOptions)
        assertEquals("مرحبا، كيف حالك؟", clean.cleaned)
        assertEquals(SpokenText.format("مرحبا، كيف حالك؟", arabicOptions), clean.formatted)
        assertFalse(clean.stripped)

        val english = prepareTranscript("Thanks for watching!", englishOptions)
        assertEquals("", english.cleaned)
        assertEquals("", english.formatted)
        assertTrue(english.stripped)
    }
}

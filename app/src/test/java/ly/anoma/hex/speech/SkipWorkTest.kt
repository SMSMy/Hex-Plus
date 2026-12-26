package ly.anoma.hex.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipWorkTest {
    @Test fun voiceThresholdConstantMatchesBenchmarks() {
        assertEquals(0.004, VOICE_RMS_THRESHOLD, 0.0)
    }

    @Test fun enoughSpeechRequiresBothVoicedAndDurationMinimums() {
        val rate = 16_000
        // Below voiced minimum (rate/10 = 1600 samples = 100ms).
        assertFalse(hasEnoughSpeech(voicedSamples = 1_599, totalSamples = 10_000, rate = rate))
        // Below total duration minimum (rate/4 = 4000 samples = 250ms).
        assertFalse(hasEnoughSpeech(voicedSamples = 3_999, totalSamples = 3_999, rate = rate))
        // Exactly at both minimums passes.
        assertTrue(hasEnoughSpeech(voicedSamples = 1_600, totalSamples = 4_000, rate = rate))
        // Clearly voiced recording passes.
        assertTrue(hasEnoughSpeech(voicedSamples = 8_000, totalSamples = 32_000, rate = rate))
    }

    @Test fun polishableTranscriptSkipsNumbersAndPunctuationOnly() {
        assertFalse(isPolishableTranscript(null))
        assertFalse(isPolishableTranscript(""))
        assertFalse(isPolishableTranscript("   "))
        assertFalse(isPolishableTranscript("12345"))
        assertFalse(isPolishableTranscript("١٢٣٤٥٦٧٨٩٠"))
        assertFalse(isPolishableTranscript("050-123-4567"))
        assertFalse(isPolishableTranscript("12:30! ..."))
        assertTrue(isPolishableTranscript("مرحبا"))
        assertTrue(isPolishableTranscript("hello"))
        assertTrue(isPolishableTranscript("رقم 42"))
    }

    @Test fun shouldApplyPolishedSkipsUnchangedAndBlank() {
        assertFalse(shouldApplyPolished("مرحبا بكم", "مرحبا بكم"))
        assertFalse(shouldApplyPolished("مرحبا بكم", ""))
        assertFalse(shouldApplyPolished("مرحبا بكم", "   "))
        assertTrue(shouldApplyPolished("مرحبا بكم", "مرحباً بكم."))
        assertTrue(shouldApplyPolished("hello world", "Hello, world."))
    }
}

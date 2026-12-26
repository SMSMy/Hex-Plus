package ly.anoma.hex.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** MicCapture microphone-open failure (SecurityException / Exception) must never be dropped as a silent cancel. */
class MicCaptureFailureTest {
    @Test fun securityExceptionProducesPermissionNoteAndGenericFailureIsSurfaceable() {
        assertEquals("Allow the microphone in Hex", micOpenFailureNote(SecurityException("denied")))
        assertEquals("Microphone unavailable. Try again.", micOpenFailureNote(IllegalStateException("busy")))
    }

    @Test fun failedOpenNoteIsSurfaceableWhenNotUserCancelled() {
        assertTrue(failOpenIsSurfaceable(failed = true, note = "Allow the microphone in Hex", cancelled = false))
        assertTrue(failOpenIsSurfaceable(failed = true, note = "Microphone unavailable. Try again.", cancelled = false))
        assertFalse(failOpenIsSurfaceable(failed = true, note = null, cancelled = false))
        assertFalse(failOpenIsSurfaceable(failed = false, note = "No speech heard", cancelled = false))
        assertFalse(failOpenIsSurfaceable(failed = true, note = "Allow the microphone in Hex", cancelled = true))
    }
}

package ly.anoma.hex.speech

/** Snapshot of a raw-first dictation inserted before OpenCode polish returns, enough to safely patch it in place. */
internal data class InstalledDictation(
    val field: Int,
    val requestId: Long,
    val editSeq: Int,
    val rawBody: String,
    val insertedText: String,
    val beforeSnapshot: String?,
    val afterSnapshot: String,
    val standalone: Boolean,
    val language: String?,
    val signed: Boolean,
    val signatureText: String,
    val signatureSameLine: Boolean,
    val heard: String?,
    val learn: Boolean,
)

internal enum class PatchDecision { Replace, KeepRaw }

/** Pure JVM guard for replacing the raw dictation with its polished text without losing user edits. */
internal object PolishPatch {
    fun decide(
        installed: InstalledDictation?,
        incomingField: Int,
        incomingRequestId: Long,
        currentEditSeq: Int,
        secure: Boolean,
        hasSelection: Boolean,
        textBefore: String?,
        textAfter: String?,
        contextBefore: String? = null,
    ): PatchDecision {
        if (installed == null) return PatchDecision.KeepRaw
        if (installed.field != incomingField) return PatchDecision.KeepRaw
        if (installed.requestId != incomingRequestId) return PatchDecision.KeepRaw
        if (installed.editSeq != currentEditSeq) return PatchDecision.KeepRaw
        if (secure || hasSelection) return PatchDecision.KeepRaw
        if (installed.insertedText.isEmpty()) return PatchDecision.KeepRaw
        if (textBefore != installed.insertedText) return PatchDecision.KeepRaw
        val expectedBefore = installed.beforeSnapshot
        if (contextBefore != null && expectedBefore != null) {
            if (!contextBefore.endsWith(expectedBefore) && !expectedBefore.endsWith(contextBefore)) {
                return PatchDecision.KeepRaw
            }
        }
        val after = textAfter.orEmpty()
        val expected = installed.afterSnapshot
        if (expected.isEmpty()) {
            if (after.isNotEmpty()) return PatchDecision.KeepRaw
        } else {
            if (after.isEmpty() || (!after.startsWith(expected) && !expected.startsWith(after))) return PatchDecision.KeepRaw
        }
        return PatchDecision.Replace
    }
}

package ly.anoma.hex.speech

import ly.anoma.hex.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiToolsTest {
    @Test fun builtInCatalogHasAllSixteenToolsWithExpectedSourcesAndLearnStyle() {
        val builtIn = AiToolCatalog.builtIn
        assertEquals(16, builtIn.size)
        assertEquals(
            listOf(
                "fix", "rephrase", "formal", "friendly", "shorten", "expand",
                "translate", "tashkeel", "fusha", "dialect", "emoji", "caption",
                "reply", "summarize", "explain", "write",
            ),
            builtIn.map { it.id },
        )
        assertEquals(listOf("translate", "tashkeel", "summarize", "explain"), builtIn.filterNot { it.learnStyle }.map { it.id })
        assertEquals(12, builtIn.count { it.learnStyle })
        assertEquals(listOf("reply", "summarize", "explain"),
            builtIn.filter { it.source == AiToolSource.Clipboard }.map { it.id })
        assertEquals(listOf("write"), builtIn.filter { it.source == AiToolSource.Request }.map { it.id })
        assertEquals(listOf("reply", "summarize", "explain", "write"),
            builtIn.filterNot { it.replacesField }.map { it.id })
    }

    @Test fun visibleFiltersHiddenAndIncludesCustomTools() {
        val custom = listOf(CustomAiTool("custom-1", "Email", "Rewrite as a short email."))
        val config = AiToolConfig(hidden = setOf("fix", "emoji"), custom = custom)
        val visible = AiToolCatalog.visible(config)
        assertEquals(15, visible.size)
        assertTrue(visible.none { it.id == "fix" || it.id == "emoji" })
        assertEquals("Email", visible.last().customName)
        assertEquals(AiToolSource.Field, visible.last().source)
        assertTrue(visible.last().replacesField)
        assertTrue(visible.last().learnStyle)
        assertNull(AiToolCatalog.byId("fix", AiToolConfig.EMPTY)?.takeIf { it.id != "fix" })
        assertNotNull(AiToolCatalog.byId("custom-1", config))
    }

    @Test fun promptForSubstitutesTargetAndHonorsOverride() {
        val translate = AiToolCatalog.byId("translate")!!
        val arabic = AiToolCatalog.promptFor(translate, AiToolConfig.EMPTY, "Arabic")
        assertTrue(arabic.contains("Translate the user's text into Arabic"))
        assertFalse(arabic.contains(AiPrompts.TARGET_PLACEHOLDER))

        val fixed = AiToolCatalog.byId("fix")!!
        val override = AiToolConfig(prompts = mapOf("fix" to "Custom fix prompt."))
        assertEquals("Custom fix prompt.", AiToolCatalog.promptFor(fixed, override))
        assertEquals(fixed.prompt, AiToolCatalog.promptFor(fixed, AiToolConfig.EMPTY))
    }

    @Test fun configEncodeDecodeRoundTripAndToleratesCorruptInput() {
        val config = AiToolConfig(
            hidden = setOf("formal", "emoji"),
            prompts = mapOf("fix" to "Keep it concise."),
            custom = listOf(CustomAiTool("c1", "Tweet", "Write a tweet.")),
        )
        val decoded = AiToolConfig.decode(AiToolConfig.encode(config))
        assertEquals(config, decoded)
        assertEquals(AiToolConfig.EMPTY, AiToolConfig.decode(null))
        assertEquals(AiToolConfig.EMPTY, AiToolConfig.decode(""))
        assertEquals(AiToolConfig.EMPTY, AiToolConfig.decode("{not json"))
        assertEquals(AiToolConfig.EMPTY, AiToolConfig.decode("[]"))
    }

    @Test fun customToolValidationEnforcesLimitsAndUniqueNames() {
        val existing = List(AiToolCatalog.MAX_CUSTOM_TOOLS) { CustomAiTool("id$it", "Tool $it", "Prompt $it") }
        assertFalse(AiToolCatalog.isValidCustom("Extra", "Prompt", existing, editingId = null))
        assertTrue(AiToolCatalog.isValidCustom("Tool 0", "Revised prompt", existing, editingId = "id0"))
        assertFalse(AiToolCatalog.isValidCustom("", "Prompt", emptyList()))
        assertFalse(AiToolCatalog.isValidCustom("a".repeat(41), "Prompt", emptyList()))
        assertFalse(AiToolCatalog.isValidCustom("Name", "", emptyList()))
        assertFalse(AiToolCatalog.isValidCustom("Name", "p".repeat(2001), emptyList()))
        val builtInNames = setOf("fix")
        assertFalse(AiToolCatalog.isValidCustom("FIX", "Prompt", emptyList(), existingBuiltInNames = builtInNames))
        assertFalse(AiToolCatalog.isValidCustom("tool 1", "Prompt", existing, editingId = "id0"))
        assertTrue(AiToolCatalog.isValidCustom("a".repeat(40), "p".repeat(2000), emptyList()))
        // Built-in labels in both English and Arabic locales are rejected as duplicate custom names.
        val builtInBoth = builtInNames + "صحّح"
        assertFalse(AiToolCatalog.isValidCustom("صحّح", "Prompt", emptyList(), existingBuiltInNames = builtInBoth))
        assertFalse(AiToolCatalog.isValidCustom("Fix", "Prompt", emptyList(), existingBuiltInNames = builtInBoth))
        assertTrue(AiToolCatalog.isValidCustom("Custom Check", "Prompt", emptyList(), editingId = null, existingBuiltInNames = builtInBoth))
        assertTrue(R.string.ai_tool_fix != 0)
    }

    @Test fun examplesTruncationDoesNotSplitSurrogatePairs() {
        val fix = AiToolCatalog.byId("fix")!!
        val longInput = "a".repeat(AiExamples.MAX_CHARS - 1) + "😀"
        val longOutput = "b".repeat(AiExamples.MAX_CHARS - 1) + "🚀"
        val added = AiExamples.add(emptyList(), fix, longInput, longOutput)
        assertEquals(1, added.size)
        assertFalse(Character.isHighSurrogate(added.first().input.last()))
        assertFalse(Character.isHighSurrogate(added.first().output.last()))
        val decoded = AiExamples.decode(AiExamples.encode(added))
        assertEquals(added, decoded)
    }
}

package com.oyunyama.patcher

import com.oyunyama.patcher.core.GlossaryProcessor
import com.oyunyama.patcher.core.PlaceholderProtector
import com.oyunyama.patcher.model.GlossaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreProcessorsTest {

    @Test
    fun maskAndUnmaskVariousGamePlaceholders() {
        val input = "Hello {player}! Restore %1\$d HP with <color=#FFD166>Potion</color>\\nPress [E] now."
        val masked = PlaceholderProtector.mask(input)

        assertEquals(5, masked.tokens.size)
        assertTrue(!masked.masked.contains("{player}"))
        assertTrue(!masked.masked.contains("%1\$d"))

        // Simulate translator adding spaces and lowercasing marker tokens
        val simulatedTranslated = masked.masked
            .replace("__OY0__", "__ oy 0 __")
            .replace("__OY2__", "__oy2__")
            .replace("Hello", "Merhaba")

        val restored = PlaceholderProtector.unmask(simulatedTranslated, masked.tokens)
        assertTrue(restored.contains("Merhaba {player}!"))
        assertTrue(restored.contains("%1\$d"))
        assertTrue(restored.contains("<color=#FFD166>"))
        assertTrue(restored.contains("\\n"))
        assertTrue(restored.contains("[E]"))
        assertTrue(PlaceholderProtector.missingPlaceholders(input, restored).isEmpty())
    }

    @Test
    fun detectsMissingPlaceholder() {
        val src = "You earned %d gold, {player}!"
        val broken = "Kazandın, {player}!"
        val missing = PlaceholderProtector.missingPlaceholders(src, broken)
        assertEquals(listOf("%d"), missing)
    }

    @Test
    fun glossaryPrefersLongerTermsAndRestores() {
        val glossary = listOf(
            GlossaryEntry("1", "Potion", "İksir"),
            GlossaryEntry("2", "Health Potion", "Can İksiri")
        )
        val result = GlossaryProcessor.applyBeforeTranslation("Drink a Health Potion and a Potion.", glossary)
        assertEquals(2, result.replacements.size)
        val restored = GlossaryProcessor.restoreAfterTranslation(result.text, result.replacements)
        assertEquals("Drink a Can İksiri and a İksir.", restored)
    }
}

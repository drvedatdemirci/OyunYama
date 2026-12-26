package com.oyunyama.patcher

import com.oyunyama.patcher.core.ConsoleAdaptOptions
import com.oyunyama.patcher.core.ConsoleAdapter
import com.oyunyama.patcher.core.ConsoleLineEnding
import com.oyunyama.patcher.core.DualSenseStyle
import com.oyunyama.patcher.core.ExportEncoding
import com.oyunyama.patcher.model.EntryStatus
import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleAdapterTest {

    @Test
    fun convertsKeyPromptsWhileProtectingFormatPlaceholders() {
        val file = LanguageFile(
            fileName = "ui.json",
            format = FileFormat.JSON,
            originalContent = "{}",
            entries = mutableListOf(
                TranslationEntry(
                    id = "1",
                    keyLabel = "prompt",
                    source = "Press [E] to heal {player} (%d HP)",
                    translated = "{player} iyileşmek için [E] bas, [Left Click] ile saldır (%d HP)",
                    status = EntryStatus.TRANSLATED
                )
            )
        )

        val report = ConsoleAdapter.adapt(
            file,
            ConsoleAdaptOptions(
                convertKeyPrompts = true,
                keyStyle = DualSenseStyle.SYMBOLS
            )
        )

        val out = file.entries[0].translated
        assertEquals(2, report.keyPromptReplacements)
        assertTrue(out.contains("[✕]"))
        assertTrue(out.contains("[R2]"))
        assertTrue(out.contains("{player}"))
        assertTrue(out.contains("%d"))
        assertEquals(EntryStatus.EDITED, file.entries[0].status)
    }

    @Test
    fun flagsPcOnlyTermsAndWrapsLongLines() {
        val file = LanguageFile(
            fileName = "menu.srt",
            format = FileFormat.SRT,
            originalContent = "",
            entries = mutableListOf(
                TranslationEntry(
                    id = "1",
                    keyLabel = "exit",
                    source = "Exit to Desktop",
                    translated = "Masaüstüne çık",
                    status = EntryStatus.TRANSLATED
                ),
                TranslationEntry(
                    id = "2",
                    keyLabel = "sub",
                    source = "Long subtitle",
                    translated = "Bu televizyon ekranında okunması zor çok uzun bir altyazı cümlesidir.",
                    status = EntryStatus.TRANSLATED
                )
            )
        )

        val report = ConsoleAdapter.adapt(
            file,
            ConsoleAdaptOptions(
                wrapLongLines = true,
                maxLineLength = 35
            )
        )

        assertEquals(1, report.pcSpecificWarnings.size)
        assertTrue(report.pcSpecificWarnings[0].contains("Masaüstüne çık"))
        assertEquals(1, report.wrappedLinesCount)
        assertTrue(file.entries[1].translated.contains("\n"))
        assertTrue(file.entries[1].translated.split("\n").all { it.length <= 35 })
    }

    @Test
    fun appliesAsciiFallbackAndEncodesUtf8BomAndUtf16Le() {
        val file = LanguageFile(
            fileName = "tr.txt",
            format = FileFormat.TXT,
            originalContent = "",
            entries = mutableListOf(
                TranslationEntry(
                    id = "1",
                    keyLabel = "line1",
                    source = "Hello",
                    translated = "Çağrı ışığı söndü",
                    status = EntryStatus.TRANSLATED
                )
            )
        )

        val report = ConsoleAdapter.adapt(
            file,
            ConsoleAdaptOptions(
                convertKeyPrompts = false,
                asciiFallbackForTurkish = true
            )
        )
        assertTrue(report.turkishCharCount > 0)
        assertEquals(1, report.asciiConvertedCount)
        assertEquals("Cagri isigi sondu", file.entries[0].translated)

        val utf8Bom = ConsoleAdapter.encodeBytes("a\nb", ExportEncoding.UTF8_BOM)
        assertEquals(0xEF.toByte(), utf8Bom[0])
        assertEquals(0xBB.toByte(), utf8Bom[1])
        assertEquals(0xBF.toByte(), utf8Bom[2])

        val utf16 = ConsoleAdapter.encodeBytes("OK", ExportEncoding.UTF16_LE)
        assertEquals(0xFF.toByte(), utf16[0])
        assertEquals(0xFE.toByte(), utf16[1])

        assertEquals("a\r\nb", ConsoleAdapter.applyLineEnding("a\nb", ConsoleLineEnding.CRLF))
        assertEquals("game_ps5_tr.json", ConsoleAdapter.suggestedConsoleOutputName("game.json", "tr"))
    }
}

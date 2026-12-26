package com.oyunyama.patcher

import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.parser.LanguageFileCodec
import com.oyunyama.patcher.translator.GeminiTranslator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageParsersTest {

    @Test
    fun jsonRoundTripPreservesStructureAndOrder() {
        val raw = """
            {
              "ui": { "start": "Start Game", "count": 3 },
              "lines": ["Hello", "Goodbye"]
            }
        """.trimIndent()
        val parsed = LanguageFileCodec.parse("game.json", raw)
        assertEquals(FileFormat.JSON, parsed.format)
        assertEquals(3, parsed.entries.size)
        parsed.entries[0].translated = "Oyuna Başla"
        parsed.entries[1].translated = "Merhaba"
        parsed.entries[2].translated = "Hoşça kal"

        val out = LanguageFileCodec.serialize(parsed)
        assertTrue(out.contains("\"start\": \"Oyuna Başla\""))
        assertTrue(out.contains("\"count\": 3"))
        assertTrue(out.contains("\"Merhaba\""))
        assertTrue(out.contains("\"Hoşça kal\""))
    }

    @Test
    fun srtRoundTripPreservesTimecodes() {
        val raw = """
            1
            00:00:01,000 --> 00:00:03,000
            Watch out!

            2
            00:00:04,000 --> 00:00:06,500
            <i>The gate opens.</i>
        """.trimIndent()
        val parsed = LanguageFileCodec.parse("cutscene.srt", raw)
        assertEquals(2, parsed.entries.size)
        parsed.entries[0].translated = "Dikkat et!"
        parsed.entries[1].translated = "<i>Kapı açılıyor.</i>"

        val out = LanguageFileCodec.serialize(parsed)
        assertTrue(out.contains("00:00:01,000 --> 00:00:03,000\nDikkat et!"))
        assertTrue(out.contains("00:00:04,000 --> 00:00:06,500\n<i>Kapı açılıyor.</i>"))
    }

    @Test
    fun csvAutoDetectsSemicolonAndUpdatesTargetColumn() {
        val raw = "id;en;tr\nhero_1;\"Run, hero!\";\nhero_2;Stay here;Burada kal"
        val parsed = LanguageFileCodec.parse("dialog.csv", raw)
        assertEquals(FileFormat.CSV, parsed.format)
        assertEquals(2, parsed.entries.size)
        assertEquals("Run, hero!", parsed.entries[0].source)
        parsed.entries[0].translated = "Koş, kahraman!"

        val out = LanguageFileCodec.serialize(parsed)
        assertTrue("Unexpected CSV output: $out", out.contains("hero_1;Run, hero!;Koş, kahraman!"))
        assertTrue(out.contains("hero_2;Stay here;Burada kal"))
    }

    @Test
    fun xmlPreservesAttributesCdataAndInlineTags() {
        val raw = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="play">Play</string>
                <string name="skip" translatable="false">DEBUG</string>
                <string name="hint">Press <b>E</b></string>
                <entry key="desc"><![CDATA[Ancient <i>Sword</i>]]></entry>
            </resources>
        """.trimIndent()
        val parsed = LanguageFileCodec.parse("strings.xml", raw)
        assertEquals(3, parsed.entries.size)
        parsed.entries[0].translated = "Oyna"
        parsed.entries[1].translated = "<b>E</b> tuşuna bas"
        parsed.entries[2].translated = "Kadim <i>Kılıç</i>"

        val out = LanguageFileCodec.serialize(parsed)
        assertTrue(out.contains("<string name=\"play\">Oyna</string>"))
        assertTrue(out.contains("<string name=\"skip\" translatable=\"false\">DEBUG</string>"))
        assertTrue(out.contains("<string name=\"hint\"><b>E</b> tuşuna bas</string>"))
        assertTrue(out.contains("<![CDATA[Kadim <i>Kılıç</i>]]>"))
    }

    @Test
    fun poRoundTripHandlesMultilineAndComments() {
        val raw = """
            # Game header
            msgid ""
            msgstr "Content-Type: text/plain; charset=UTF-8\n"

            #: menu.c:12
            msgid "Start\nGame"
            msgstr ""
        """.trimIndent()
        val parsed = LanguageFileCodec.parse("tr.po", raw)
        assertEquals(1, parsed.entries.size)
        assertEquals("Start\nGame", parsed.entries[0].source)
        parsed.entries[0].translated = "Oyunu\nBaşlat"

        val out = LanguageFileCodec.serialize(parsed)
        assertTrue(out.contains("# Game header"))
        assertTrue(out.contains("\"Oyunu\\n\""))
        assertTrue(out.contains("\"Başlat\""))
    }

    @Test
    fun iniAndRenPyRoundTripsWork() {
        val iniRaw = "; comment\n[Menu]\nplay=\"Play Now\""
        val iniParsed = LanguageFileCodec.parse("lang.ini", iniRaw)
        assertEquals(1, iniParsed.entries.size)
        assertEquals("Menu.play", iniParsed.entries[0].keyLabel)
        iniParsed.entries[0].translated = "Hemen Oyna"
        assertTrue(LanguageFileCodec.serialize(iniParsed).contains("play=\"Hemen Oyna\""))

        val rpyRaw = """
            translate turkish strings:
                old "New Game"
                new "New Game"
        """.trimIndent()
        val rpyParsed = LanguageFileCodec.parse("screens.rpy", rpyRaw)
        assertEquals(1, rpyParsed.entries.size)
        rpyParsed.entries[0].translated = "Yeni Oyun"
        assertTrue(LanguageFileCodec.serialize(rpyParsed).contains("new \"Yeni Oyun\""))
    }

    @Test
    fun preservesBomAndCrlfLineEndings() {
        val raw = "\uFEFFline1=Hello\r\nline2=World"
        val parsed = LanguageFileCodec.parse("messages.properties", raw)
        parsed.entries[0].translated = "Merhaba"
        val out = LanguageFileCodec.serialize(parsed)
        assertTrue(out.startsWith("\uFEFF"))
        assertTrue(out.contains("line1=Merhaba\r\nline2=World"))
    }

    @Test
    fun parsesFencedAiJsonArrayResponse() {
        val raw = "```json\n[\"Merhaba\", \"Dünya\"]\n```"
        val result = GeminiTranslator.parseJsonArrayResult(raw, 2)
        assertEquals(listOf("Merhaba", "Dünya"), result)
        assertFalse(result.isEmpty())
    }
}

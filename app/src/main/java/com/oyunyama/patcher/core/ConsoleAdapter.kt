package com.oyunyama.patcher.core

import com.oyunyama.patcher.model.EntryStatus
import com.oyunyama.patcher.model.LanguageFile
import java.nio.charset.StandardCharsets

enum class DualSenseStyle(val displayName: String) {
    SYMBOLS("Sembol (✕ □ △ ○)"),
    TEXT_TR("Türkçe Metin (Çarpı, Kare...)")
}

enum class ExportEncoding(val displayName: String) {
    UTF8("UTF-8"),
    UTF8_BOM("UTF-8 (BOM)"),
    UTF16_LE("UTF-16 LE (BOM)")
}

enum class ConsoleLineEnding(val displayName: String, val value: String) {
    LF("LF (Unix / Konsol)", "\n"),
    CRLF("CRLF (Windows)", "\r\n")
}

data class ConsoleAdaptOptions(
    val convertKeyPrompts: Boolean = true,
    val keyStyle: DualSenseStyle = DualSenseStyle.SYMBOLS,
    val wrapLongLines: Boolean = false,
    val maxLineLength: Int = 42,
    val asciiFallbackForTurkish: Boolean = false,
    val exportEncoding: ExportEncoding = ExportEncoding.UTF8,
    val lineEnding: ConsoleLineEnding = ConsoleLineEnding.LF
)

data class ConsoleAdaptReport(
    val adaptedEntriesCount: Int,
    val keyPromptReplacements: Int,
    val wrappedLinesCount: Int,
    val asciiConvertedCount: Int,
    val turkishCharCount: Int,
    val pcSpecificWarnings: List<String>,
    val longLineWarnings: List<String>,
    val missingPlaceholderWarnings: List<String>
) {
    fun toSummaryText(): String = buildString {
        appendLine("• Uyarlanan satır: $adaptedEntriesCount")
        appendLine("• DualSense tuş dönüşümü: $keyPromptReplacements")
        appendLine("• Bölünen uzun satır: $wrappedLinesCount")
        appendLine("• Tespit edilen Türkçe karakter: $turkishCharCount")
        if (asciiConvertedCount > 0) {
            appendLine("• ASCII'ye dönüştürülen satır: $asciiConvertedCount")
        }
        if (pcSpecificWarnings.isNotEmpty()) {
            appendLine()
            appendLine("PC'ye özel ifade uyarıları (${pcSpecificWarnings.size}):")
            pcSpecificWarnings.take(8).forEach { appendLine("  - $it") }
            if (pcSpecificWarnings.size > 8) appendLine("  ... ve ${pcSpecificWarnings.size - 8} satır daha")
        }
        if (longLineWarnings.isNotEmpty()) {
            appendLine()
            appendLine("Uzun altyazı satırı uyarıları (${longLineWarnings.size}):")
            longLineWarnings.take(5).forEach { appendLine("  - $it") }
            if (longLineWarnings.size > 5) appendLine("  ... ve ${longLineWarnings.size - 5} satır daha")
        }
        if (missingPlaceholderWarnings.isNotEmpty()) {
            appendLine()
            appendLine("Eksik kod/değişken uyarıları (${missingPlaceholderWarnings.size}):")
            missingPlaceholderWarnings.take(5).forEach { appendLine("  - $it") }
        }
        if (pcSpecificWarnings.isEmpty() && longLineWarnings.isEmpty() && missingPlaceholderWarnings.isEmpty()) {
            appendLine()
            appendLine("Ek uyumluluk uyarısı bulunamadı.")
        }
    }.trimEnd()
}

/**
 * Adapts translated PC localization entries for console/PS5 targets:
 * - Maps keyboard/mouse prompts to DualSense labels/symbols without touching format placeholders.
 * - Flags PC-only phrases (e.g., "Masaüstüne çık", "Alt+F4", "DLSS").
 * - Checks Turkish diacritics and optionally applies ASCII fallback for limited console fonts.
 * - Checks/wraps long subtitle lines for TV readability.
 * - Encodes output bytes as UTF-8, UTF-8 BOM, or UTF-16 LE with selectable LF/CRLF line endings.
 */
object ConsoleAdapter {

    private val TURKISH_CHARS = setOf('ğ', 'Ğ', 'ı', 'İ', 'ş', 'Ş', 'ç', 'Ç', 'ö', 'Ö', 'ü', 'Ü')

    private val ASCII_MAP = mapOf(
        'ğ' to 'g', 'Ğ' to 'G',
        'ı' to 'i', 'İ' to 'I',
        'ş' to 's', 'Ş' to 'S',
        'ç' to 'c', 'Ç' to 'C',
        'ö' to 'o', 'Ö' to 'O',
        'ü' to 'u', 'Ü' to 'U'
    )

    private data class PromptRule(
        val regex: Regex,
        val symbolReplacement: String,
        val textReplacement: String
    )

    private val KEY_PROMPT_RULES = listOf(
        PromptRule(Regex("""\[Left\s*Click]|\[LMB]""", RegexOption.IGNORE_CASE), "[R2]", "[R2]"),
        PromptRule(Regex("""\[Right\s*Click]|\[RMB]""", RegexOption.IGNORE_CASE), "[L2]", "[L2]"),
        PromptRule(Regex("""\b(?:Left\s+Click|Sol\s+Tık(?:la(?:yın)?)?|Sol\s+Fare\s+Tuşu)\b""", RegexOption.IGNORE_CASE), "R2", "R2"),
        PromptRule(Regex("""\b(?:Right\s+Click|Sağ\s+Tık(?:la(?:yın)?)?|Sağ\s+Fare\s+Tuşu)\b""", RegexOption.IGNORE_CASE), "L2", "L2"),
        PromptRule(Regex("""\b(?:Mouse\s+Wheel|Fare\s+Tekerleği)\b""", RegexOption.IGNORE_CASE), "L1 / R1", "L1 / R1"),
        PromptRule(Regex("""\[SPACE(?:BAR)?]|\[BOŞLUK]""", RegexOption.IGNORE_CASE), "[✕]", "[Çarpı]"),
        PromptRule(Regex("""\[ESC(?:APE)?]""", RegexOption.IGNORE_CASE), "[Options]", "[Options]"),
        PromptRule(Regex("""\[ENTER]|\[RETURN]""", RegexOption.IGNORE_CASE), "[✕]", "[Çarpı]"),
        PromptRule(Regex("""\[BACKSPACE]""", RegexOption.IGNORE_CASE), "[○]", "[Daire]"),
        PromptRule(Regex("""\[TAB]""", RegexOption.IGNORE_CASE), "[Touchpad]", "[Dokunmatik Yüzey]"),
        PromptRule(Regex("""\[SHIFT]|\[LSHIFT]""", RegexOption.IGNORE_CASE), "[L3]", "[L3]"),
        PromptRule(Regex("""\[CTRL]|\[LCTRL]""", RegexOption.IGNORE_CASE), "[○]", "[Daire]"),
        PromptRule(Regex("""\[WASD]""", RegexOption.IGNORE_CASE), "[Sol Analog]", "[Sol Analog]"),
        PromptRule(Regex("""\[E]"""), "[✕]", "[Çarpı]"),
        PromptRule(Regex("""\[F]"""), "[□]", "[Kare]"),
        PromptRule(Regex("""\[R]"""), "[□]", "[Kare]"),
        PromptRule(Regex("""\[Q]"""), "[L1]", "[L1]"),
        PromptRule(Regex("""\[C]"""), "[○]", "[Daire]"),
        PromptRule(Regex("""\[I]"""), "[△]", "[Üçgen]"),
        PromptRule(Regex("""\b(?:Boşluk\s+[Tt]uşu(?:na)?|Spacebar|Space\s+[Kk]ey)\b""", RegexOption.IGNORE_CASE), "✕", "Çarpı"),
        PromptRule(Regex("""\bESC\s+[Tt]uşu(?:na)?\b""", RegexOption.IGNORE_CASE), "Options", "Options")
    )

    private val PC_ONLY_REGEX = Regex(
        """\b(Masaüstüne\s+çık|Masaüstüne\s+dön|Exit\s+to\s+Desktop|Alt\+F4|Alt\s*\+\s*F4|DLSS|FSR|V-?Sync|Ekran\s+Kartı|GPU\s+Driver|Pencere\s+Modu|Windowed\s+Mode|Borderless|Fare\s+Hassasiyeti|Mouse\s+Sensitivity|Keyboard\s+Bindings|Tuş\s+Atamaları|Klavye\s+ve\s+Fare|Steam\s+Overlay|Ctrl\+Alt)\b""",
        RegexOption.IGNORE_CASE
    )

    fun adapt(file: LanguageFile, options: ConsoleAdaptOptions): ConsoleAdaptReport {
        var adaptedCount = 0
        var keyReplacements = 0
        var wrappedCount = 0
        var asciiCount = 0
        var turkishCharCount = 0
        val pcWarnings = mutableListOf<String>()
        val longWarnings = mutableListOf<String>()
        val missingWarnings = mutableListOf<String>()

        file.entries.forEach { entry ->
            val current = entry.translated.ifBlank { return@forEach }
            var updated = current
            var changed = false

            // 1. Convert PC keyboard/mouse prompts to DualSense labels
            if (options.convertKeyPrompts) {
                val (converted, count) = replaceKeyPromptsSafely(updated, options.keyStyle)
                if (count > 0) {
                    updated = converted
                    keyReplacements += count
                    changed = true
                }
            }

            // 2. Count Turkish chars and optionally apply ASCII fallback
            val trChars = updated.count { it in TURKISH_CHARS }
            turkishCharCount += trChars
            if (options.asciiFallbackForTurkish && trChars > 0) {
                updated = updated.map { ASCII_MAP[it] ?: it }.joinToString("")
                asciiCount++
                changed = true
            }

            // 3. Detect PC-specific phrases before wrapping so phrases like "Masaüstüne çık" stay on one line
            PC_ONLY_REGEX.find(updated)?.let { match ->
                val cleanPhrase = match.value.replace(Regex("""\s+"""), " ")
                pcWarnings.add("${entry.keyLabel}: \"$cleanPhrase\"")
            }

            // 4. Check or wrap long lines for TV readability
            val maxLen = options.maxLineLength.coerceIn(20, 120)
            if (hasLineLongerThan(updated, maxLen)) {
                if (options.wrapLongLines) {
                    val wrapped = wrapSubtitleLines(updated, maxLen)
                    if (wrapped != updated) {
                        updated = wrapped
                        wrappedCount++
                        changed = true
                    }
                } else {
                    val longest = updated.split("\n").maxOfOrNull { it.length } ?: 0
                    longWarnings.add("${entry.keyLabel} ($longest karakter)")
                }
            }

            // 5. Verify format placeholders weren't broken
            val missing = PlaceholderProtector.missingPlaceholders(entry.source, updated)
            if (missing.isNotEmpty()) {
                missingWarnings.add("${entry.keyLabel}: ${missing.joinToString(", ")}")
            }

            if (changed) {
                entry.translated = updated
                entry.status = EntryStatus.EDITED
                adaptedCount++
            }
        }

        return ConsoleAdaptReport(
            adaptedEntriesCount = adaptedCount,
            keyPromptReplacements = keyReplacements,
            wrappedLinesCount = wrappedCount,
            asciiConvertedCount = asciiCount,
            turkishCharCount = turkishCharCount,
            pcSpecificWarnings = pcWarnings,
            longLineWarnings = longWarnings,
            missingPlaceholderWarnings = missingWarnings
        )
    }

    private fun replaceKeyPromptsSafely(
        text: String,
        style: DualSenseStyle
    ): Pair<String, Int> {
        // Protect non-key placeholders ({player}, %s, <color=...>, etc.) while allowing [E], [SPACE] prompt rules
        val protectedTokens = mutableListOf<String>()
        val protectRegex = Regex(
            """</?[A-Za-z][A-Za-z0-9:_-]*(?:\s+[^<>]*)?/?\s*>|\{\{[^{}\r\n]+\}\}|\{[^{}\r\n]+\}|%%|%(?:\d+\$)?[-+#0 (]*\d*(?:\.\d+)?[bcdeEfFgGhHosSxX]|\\[NnCcVvIiPpGg]\[\d+]"""
        )
        var working = protectRegex.replace(text) { m ->
            val idx = protectedTokens.size
            protectedTokens.add(m.value)
            "__KP${idx}__"
        }

        var totalCount = 0
        for (rule in KEY_PROMPT_RULES) {
            val replacement = if (style == DualSenseStyle.SYMBOLS) {
                rule.symbolReplacement
            } else {
                rule.textReplacement
            }
            val matches = rule.regex.findAll(working).count()
            if (matches > 0) {
                working = rule.regex.replace(working, replacement)
                totalCount += matches
            }
        }

        if (protectedTokens.isNotEmpty()) {
            val restoreRegex = Regex("""__KP(\d+)__""")
            working = restoreRegex.replace(working) { m ->
                val idx = m.groupValues[1].toIntOrNull()
                if (idx != null && idx in protectedTokens.indices) protectedTokens[idx] else m.value
            }
        }
        return working to totalCount
    }

    private fun hasLineLongerThan(text: String, maxLen: Int): Boolean {
        val normalized = text.replace("\\n", "\n")
        return normalized.split("\n").any { visibleLength(it) > maxLen }
    }

    private fun visibleLength(line: String): Int =
        line.replace(Regex("""</?[A-Za-z][^>]*>"""), "").length

    internal fun wrapSubtitleLines(text: String, maxLen: Int): String {
        val usesEscapedNewline = text.contains("\\n") && !text.contains("\n")
        val sep = if (usesEscapedNewline) "\\n" else "\n"
        val paragraphs = text.split(sep)
        return paragraphs.joinToString(sep) { paragraph ->
            if (visibleLength(paragraph) <= maxLen) {
                paragraph
            } else {
                wrapParagraph(paragraph, maxLen, sep)
            }
        }
    }

    private fun wrapParagraph(paragraph: String, maxLen: Int, sep: String): String {
        val words = paragraph.trim().split(Regex("""\s+"""))
        if (words.size <= 1) return paragraph
        val lines = mutableListOf<String>()
        val current = StringBuilder()

        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (visibleLength(candidate) <= maxLen || current.isEmpty()) {
                current.clear()
                current.append(candidate)
            } else {
                lines.add(current.toString())
                current.clear()
                current.append(word)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines.joinToString(sep)
    }

    fun applyLineEnding(text: String, lineEnding: ConsoleLineEnding): String {
        val lf = text.replace("\r\n", "\n").replace("\r", "\n")
        return if (lineEnding == ConsoleLineEnding.CRLF) lf.replace("\n", "\r\n") else lf
    }

    fun encodeBytes(text: String, encoding: ExportEncoding): ByteArray {
        val clean = text.removePrefix("\uFEFF")
        return when (encoding) {
            ExportEncoding.UTF8 -> clean.toByteArray(StandardCharsets.UTF_8)
            ExportEncoding.UTF8_BOM -> {
                val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
                bom + clean.toByteArray(StandardCharsets.UTF_8)
            }
            ExportEncoding.UTF16_LE -> {
                val bom = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
                bom + clean.toByteArray(StandardCharsets.UTF_16LE)
            }
        }
    }

    fun suggestedConsoleOutputName(fileName: String, targetLang: String): String {
        val dot = fileName.lastIndexOf('.')
        val suffix = "_ps5_${targetLang.lowercase()}"
        return if (dot > 0) {
            val base = fileName.substring(0, dot)
            val ext = fileName.substring(dot)
            if (base.endsWith(suffix)) fileName else "$base$suffix$ext"
        } else {
            if (fileName.endsWith(suffix)) fileName else "$fileName$suffix"
        }
    }
}

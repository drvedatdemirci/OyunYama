package com.oyunyama.patcher.parser

import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEntry

/**
 * Parser for INI, Java .properties, .cfg, and Minecraft/game .lang key=value files.
 * Preserves [Sections], comments (#, ;, //), surrounding whitespace, and quotes.
 */
class IniKeyValueParser : FormatParser {
    override val format: FileFormat = FileFormat.INI

    private val sectionRegex = Regex("""^\s*\[([^\]]+)]\s*$""")
    private val kvRegex = Regex("""^(\s*[^=:#;\s][^=:]*?)(\s*[=:]\s*)(.*)$""")

    override fun parse(fileName: String, content: String): LanguageFile {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val entries = mutableListOf<TranslationEntry>()
        var currentSection = ""

        normalized.lines().forEachIndexed { lineIdx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";") || trimmed.startsWith("//")) {
                return@forEachIndexed
            }
            sectionRegex.matchEntire(line)?.let {
                currentSection = it.groupValues[1].trim()
                return@forEachIndexed
            }
            val match = kvRegex.matchEntire(line) ?: return@forEachIndexed
            val key = match.groupValues[1].trim()
            val rawValue = match.groupValues[3]
            val value = stripOuterQuotes(rawValue)
            if (value.isBlank()) return@forEachIndexed
            val label = if (currentSection.isNotEmpty()) "$currentSection.$key" else key
            entries.add(
                TranslationEntry(
                    id = "ini_$lineIdx",
                    keyLabel = label,
                    source = value,
                    meta = if (currentSection.isNotEmpty()) "[$currentSection]" else "Satır ${lineIdx + 1}"
                )
            )
        }

        return LanguageFile(
            fileName = fileName,
            format = format,
            originalContent = normalized,
            entries = entries
        )
    }

    override fun serialize(file: LanguageFile): String {
        val replacements = file.entries
            .filter { it.translated.isNotBlank() }
            .associate { it.id to it.translated }

        return file.originalContent.lines().mapIndexed { lineIdx, line ->
            val replacement = replacements["ini_$lineIdx"] ?: return@mapIndexed line
            val match = kvRegex.matchEntire(line) ?: return@mapIndexed line
            val prefix = match.groupValues[1]
            val sep = match.groupValues[2]
            val rawValue = match.groupValues[3]
            val newValue = when {
                rawValue.length >= 2 && rawValue.startsWith("\"") && rawValue.endsWith("\"") ->
                    "\"${replacement.replace("\"", "\\\"")}\""
                rawValue.length >= 2 && rawValue.startsWith("'") && rawValue.endsWith("'") ->
                    "'${replacement.replace("'", "\\'")}'"
                else -> replacement
            }
            "$prefix$sep$newValue"
        }.joinToString("\n")
    }

    private fun stripOuterQuotes(value: String): String {
        val t = value.trim()
        return if (t.length >= 2 && ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'")))) {
            t.substring(1, t.length - 1)
                .replace("\\\"", "\"")
                .replace("\\'", "'")
        } else {
            value
        }
    }
}

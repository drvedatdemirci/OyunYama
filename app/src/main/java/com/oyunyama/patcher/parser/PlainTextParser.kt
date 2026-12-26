package com.oyunyama.patcher.parser

import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEntry

class PlainTextParser : FormatParser {
    override val format: FileFormat = FileFormat.TXT

    override fun parse(fileName: String, content: String): LanguageFile {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val entries = mutableListOf<TranslationEntry>()
        normalized.lines().forEachIndexed { idx, line ->
            if (line.isNotBlank()) {
                entries.add(
                    TranslationEntry(
                        id = "txt_$idx",
                        keyLabel = "Satır ${idx + 1}",
                        source = line
                    )
                )
            }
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
        return file.originalContent.lines().mapIndexed { idx, line ->
            replacements["txt_$idx"] ?: line
        }.joinToString("\n")
    }
}

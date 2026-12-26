package com.oyunyama.patcher.parser

import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEntry

class SrtParser : FormatParser {
    override val format: FileFormat = FileFormat.SRT

    private val timecodeRegex = Regex(
        """^\d{2}:\d{2}:\d{2}[,.]\d{3}\s*-->\s*\d{2}:\d{2}:\d{2}[,.]\d{3}.*$"""
    )

    override fun parse(fileName: String, content: String): LanguageFile {
        val entries = mutableListOf<TranslationEntry>()
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        val blocks = normalized.split(Regex("""\n{2,}"""))

        blocks.forEachIndexed { blockIdx, block ->
            val lines = block.lines()
            if (lines.isEmpty()) return@forEachIndexed
            val tcIndex = lines.indexOfFirst { timecodeRegex.matches(it.trim()) }
            if (tcIndex < 0) return@forEachIndexed

            val cueNumber = if (tcIndex > 0) lines[tcIndex - 1].trim() else "${blockIdx + 1}"
            val timecode = lines[tcIndex].trim()
            val textLines = lines.drop(tcIndex + 1)
            val text = textLines.joinToString("\n")
            if (text.isNotBlank()) {
                entries.add(
                    TranslationEntry(
                        id = "srt_$blockIdx",
                        keyLabel = "#$cueNumber",
                        source = text,
                        meta = timecode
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
        val normalized = file.originalContent.replace("\r\n", "\n").replace("\r", "\n")
        val blocks = normalized.split(Regex("""\n{2,}"""))

        return blocks.mapIndexed { blockIdx, block ->
            val id = "srt_$blockIdx"
            val replacement = replacements[id] ?: return@mapIndexed block
            val lines = block.lines()
            val tcIndex = lines.indexOfFirst { timecodeRegex.matches(it.trim()) }
            if (tcIndex < 0) return@mapIndexed block
            val header = lines.take(tcIndex + 1)
            (header + replacement).joinToString("\n")
        }.joinToString("\n\n")
    }
}

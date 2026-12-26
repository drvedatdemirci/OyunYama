package com.oyunyama.patcher.parser

import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEntry

/**
 * Parser for Ren'Py translation scripts (.rpy), handling both `old`/`new` UI string pairs
 * and character dialogue lines.
 */
class RenPyParser : FormatParser {
    override val format: FileFormat = FileFormat.RENPY

    private val oldRegex = Regex("""^(\s*old\s+)"((?:\\.|[^"\\])*)"\s*$""")
    private val newRegex = Regex("""^(\s*new\s+)"((?:\\.|[^"\\])*)"\s*$""")
    private val dialogueRegex = Regex("""^(\s*(?:[A-Za-z_][A-Za-z0-9_]*\s+)?)"((?:\\.|[^"\\])*)"(\s*(?:#.*)?)$""")

    override fun parse(fileName: String, content: String): LanguageFile {
        val lines = content.replace("\r\n", "\n").replace("\r", "\n").lines()
        val entries = mutableListOf<TranslationEntry>()
        var pendingOld: String? = null
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("translate ")) {
                i++
                continue
            }

            val oldMatch = oldRegex.matchEntire(line)
            if (oldMatch != null) {
                pendingOld = unescapeRenPy(oldMatch.groupValues[2])
                i++
                continue
            }

            val newMatch = newRegex.matchEntire(line)
            if (newMatch != null) {
                val src = pendingOld ?: unescapeRenPy(newMatch.groupValues[2])
                pendingOld = null
                if (src.isNotBlank()) {
                    entries.add(
                        TranslationEntry(
                            id = "rpy_$i",
                            keyLabel = "UI #${entries.size + 1}",
                            source = src,
                            meta = "Satır ${i + 1}"
                        )
                    )
                }
                i++
                continue
            }

            if (!trimmed.startsWith("label ") && !trimmed.startsWith("init ") && !trimmed.startsWith("define ")) {
                dialogueRegex.matchEntire(line)?.let {
                    val text = unescapeRenPy(it.groupValues[2])
                    val speaker = it.groupValues[1].trim().ifEmpty { "Anlatıcı" }
                    if (text.isNotBlank()) {
                        entries.add(
                            TranslationEntry(
                                id = "rpy_$i",
                                keyLabel = speaker,
                                source = text,
                                meta = "Satır ${i + 1}"
                            )
                        )
                    }
                }
            }
            i++
        }

        return LanguageFile(
            fileName = fileName,
            format = format,
            originalContent = lines.joinToString("\n"),
            entries = entries
        )
    }

    override fun serialize(file: LanguageFile): String {
        val replacements = file.entries
            .filter { it.translated.isNotBlank() }
            .associate { it.id to it.translated }

        return file.originalContent.lines().mapIndexed { i, line ->
            val replacement = replacements["rpy_$i"] ?: return@mapIndexed line
            val escaped = escapeRenPy(replacement)
            newRegex.matchEntire(line)?.let {
                return@mapIndexed "${it.groupValues[1]}\"$escaped\""
            }
            dialogueRegex.matchEntire(line)?.let {
                return@mapIndexed "${it.groupValues[1]}\"$escaped\"${it.groupValues[3]}"
            }
            line
        }.joinToString("\n")
    }

    private fun unescapeRenPy(s: String): String =
        s.replace("\\\"", "\"").replace("\\n", "\n").replace("\\\\", "\\")

    private fun escapeRenPy(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
}

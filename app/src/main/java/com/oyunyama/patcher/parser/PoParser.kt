package com.oyunyama.patcher.parser

import com.oyunyama.patcher.model.EntryStatus
import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEntry

/**
 * Gettext PO/POT parser supporting multiline msgid/msgstr entries and preserving comments/headers.
 */
class PoParser : FormatParser {
    override val format: FileFormat = FileFormat.PO

    private data class PoBlock(
        val startLine: Int,
        val endLine: Int,
        val msgId: String,
        val msgStr: String,
        val msgStrStartLine: Int,
        val msgStrEndLine: Int
    )

    private val quotedRegex = Regex(""""((?:\\.|[^"\\])*)"""")

    override fun parse(fileName: String, content: String): LanguageFile {
        val lines = content.replace("\r\n", "\n").replace("\r", "\n").lines()
        val blocks = parseBlocks(lines)
        val entries = mutableListOf<TranslationEntry>()

        blocks.forEachIndexed { idx, block ->
            if (block.msgId.isBlank()) return@forEachIndexed // skip header
            val entry = TranslationEntry(
                id = "po_$idx",
                keyLabel = "#${idx + 1}",
                source = block.msgId,
                translated = block.msgStr,
                meta = "Satır ${block.startLine + 1}"
            )
            if (block.msgStr.isNotBlank()) {
                entry.status = EntryStatus.TRANSLATED
            }
            entries.add(entry)
        }

        return LanguageFile(
            fileName = fileName,
            format = format,
            originalContent = content.replace("\r\n", "\n").replace("\r", "\n"),
            entries = entries
        )
    }

    override fun serialize(file: LanguageFile): String {
        val lines = file.originalContent.lines().toMutableList()
        val blocks = parseBlocks(lines)
        val replacements = file.entries
            .filter { it.translated.isNotBlank() }
            .associate { it.id to it.translated }

        // Apply bottom-up so line indices stay valid
        for (idx in blocks.indices.reversed()) {
            val replacement = replacements["po_$idx"] ?: continue
            val block = blocks[idx]
            val formatted = formatPoString("msgstr", replacement)
            for (lineIdx in block.msgStrEndLine downTo block.msgStrStartLine) {
                lines.removeAt(lineIdx)
            }
            lines.addAll(block.msgStrStartLine, formatted)
        }
        return lines.joinToString("\n")
    }

    private fun parseBlocks(lines: List<String>): List<PoBlock> {
        val blocks = mutableListOf<PoBlock>()
        var i = 0
        while (i < lines.size) {
            val trimmed = lines[i].trim()
            if (trimmed.startsWith("msgid ")) {
                val idStart = i
                val idBuilder = StringBuilder(extractQuoted(trimmed.removePrefix("msgid ")))
                i++
                while (i < lines.size && lines[i].trim().startsWith("\"")) {
                    idBuilder.append(extractQuoted(lines[i].trim()))
                    i++
                }
                if (i < lines.size && lines[i].trim().startsWith("msgstr ")) {
                    val strStart = i
                    val strBuilder = StringBuilder(extractQuoted(lines[i].trim().removePrefix("msgstr ")))
                    i++
                    while (i < lines.size && lines[i].trim().startsWith("\"")) {
                        strBuilder.append(extractQuoted(lines[i].trim()))
                        i++
                    }
                    blocks.add(
                        PoBlock(
                            startLine = idStart,
                            endLine = i - 1,
                            msgId = unescapePo(idBuilder.toString()),
                            msgStr = unescapePo(strBuilder.toString()),
                            msgStrStartLine = strStart,
                            msgStrEndLine = i - 1
                        )
                    )
                    continue
                }
            }
            i++
        }
        return blocks
    }

    private fun extractQuoted(raw: String): String =
        quotedRegex.find(raw)?.groupValues?.get(1).orEmpty()

    private fun unescapePo(value: String): String = buildString {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    '"' -> append('"')
                    '\\' -> append('\\')
                    else -> {
                        append('\\')
                        append(next)
                    }
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }

    private fun escapePo(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\t", "\\t")
            .replace("\r", "")

    private fun formatPoString(keyword: String, value: String): List<String> {
        val parts = value.replace("\r\n", "\n").split("\n")
        return if (parts.size == 1) {
            listOf("$keyword \"${escapePo(parts[0])}\"")
        } else {
            val out = mutableListOf("$keyword \"\"")
            parts.forEachIndexed { idx, part ->
                val suffix = if (idx < parts.lastIndex) "\\n" else ""
                out.add("\"${escapePo(part)}$suffix\"")
            }
            out
        }
    }
}

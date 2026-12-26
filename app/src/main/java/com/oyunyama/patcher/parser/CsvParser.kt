package com.oyunyama.patcher.parser

import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEntry

/**
 * RFC-4180 compliant CSV parser that auto-detects delimiter (comma, semicolon, or tab),
 * identifies key/source/target columns when headers exist, and preserves untouched columns.
 */
class CsvParser : FormatParser {
    override val format: FileFormat = FileFormat.CSV

    override fun parse(fileName: String, content: String): LanguageFile {
        val delimiter = detectDelimiter(content)
        val rows = parseRows(content, delimiter)
        val entries = mutableListOf<TranslationEntry>()
        if (rows.isEmpty()) {
            return LanguageFile(fileName, format, content, entries)
        }

        val (hasHeader, keyCol, srcCol, dstCol) = detectColumns(rows)
        val startRow = if (hasHeader) 1 else 0

        for (r in startRow until rows.size) {
            val row = rows[r]
            val source = row.getOrNull(srcCol).orEmpty()
            if (source.isBlank()) continue
            val existingTarget = if (dstCol != null && dstCol != srcCol) {
                row.getOrNull(dstCol).orEmpty()
            } else ""
            val key = if (keyCol != null && keyCol != srcCol) {
                row.getOrNull(keyCol).orEmpty().ifBlank { "Satır ${r + 1}" }
            } else {
                "Satır ${r + 1}"
            }
            val entry = TranslationEntry(
                id = "csv_$r",
                keyLabel = key,
                source = source,
                translated = existingTarget,
                meta = "Sütun ${srcCol + 1}"
            )
            if (existingTarget.isNotBlank()) {
                entry.status = com.oyunyama.patcher.model.EntryStatus.TRANSLATED
            }
            entries.add(entry)
        }

        return LanguageFile(
            fileName = fileName,
            format = format,
            originalContent = content,
            entries = entries
        )
    }

    override fun serialize(file: LanguageFile): String {
        val delimiter = detectDelimiter(file.originalContent)
        val rows = parseRows(file.originalContent, delimiter).map { it.toMutableList() }.toMutableList()
        if (rows.isEmpty()) return file.originalContent

        val (_, _, srcCol, dstCol) = detectColumns(rows)
        val targetCol = dstCol ?: srcCol

        for (entry in file.entries) {
            if (entry.translated.isBlank()) continue
            val rowIndex = entry.id.removePrefix("csv_").toIntOrNull() ?: continue
            if (rowIndex !in rows.indices) continue
            val row = rows[rowIndex]
            while (row.size <= targetCol) row.add("")
            row[targetCol] = entry.translated
        }

        return rows.joinToString("\n") { row ->
            row.joinToString(delimiter.toString()) { cell -> escapeCell(cell, delimiter) }
        }
    }

    private data class ColumnMapping(
        val hasHeader: Boolean,
        val keyCol: Int?,
        val sourceCol: Int,
        val targetCol: Int?
    )

    private fun detectColumns(rows: List<List<String>>): ColumnMapping {
        val first = rows.first().map { it.trim().lowercase() }
        val keyHints = setOf("key", "id", "name", "tag", "string_id", "anahtar")
        val srcHints = setOf("en", "eng", "english", "source", "original", "text", "default", "value", "msg", "dialogue", "subtitle", "kaynak")
        val dstHints = setOf("tr", "tur", "turkish", "target", "translation", "turkce", "türkçe", "ceviri", "çeviri")

        val keyCol = first.indexOfFirst { it in keyHints }.takeIf { it >= 0 }
        val srcCol = first.indexOfFirst { it in srcHints }.takeIf { it >= 0 }
        val dstCol = first.indexOfFirst { it in dstHints }.takeIf { it >= 0 }

        if (keyCol != null || srcCol != null || dstCol != null) {
            val resolvedSrc = srcCol ?: if (first.size >= 2) 1 else 0
            return ColumnMapping(
                hasHeader = true,
                keyCol = keyCol,
                sourceCol = resolvedSrc,
                targetCol = dstCol
            )
        }

        // No explicit header found: pick the column with the longest average text length
        val maxCols = rows.maxOf { it.size }
        var bestCol = if (maxCols >= 2) 1 else 0
        var bestScore = -1.0
        for (c in 0 until maxCols) {
            val avgLen = rows.mapNotNull { it.getOrNull(c) }.map { it.length }.average()
            if (avgLen > bestScore) {
                bestScore = avgLen
                bestCol = c
            }
        }
        return ColumnMapping(
            hasHeader = false,
            keyCol = if (maxCols >= 2 && bestCol != 0) 0 else null,
            sourceCol = bestCol,
            targetCol = null
        )
    }

    internal fun detectDelimiter(content: String): Char {
        val sampleLines = content.lineSequence().take(10).toList()
        val candidates = listOf(',', ';', '\t')
        return candidates.maxByOrNull { delim ->
            sampleLines.sumOf { line -> countUnquoted(line, delim) }
        } ?: ','
    }

    private fun countUnquoted(line: String, delimiter: Char): Int {
        var inQuotes = false
        var count = 0
        for (ch in line) {
            if (ch == '"') inQuotes = !inQuotes
            else if (ch == delimiter && !inQuotes) count++
        }
        return count
    }

    internal fun parseRows(content: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")

        while (i < normalized.length) {
            val ch = normalized[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < normalized.length && normalized[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        if (currentRow.any { it.isNotEmpty() }) {
                            rows.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotEmpty() }) {
                rows.add(currentRow.toList())
            }
        }
        return rows
    }

    private fun escapeCell(value: String, delimiter: Char): String {
        val needsQuote = value.contains(delimiter) || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}

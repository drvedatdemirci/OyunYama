package com.oyunyama.patcher.parser

import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile

object LanguageFileCodec {

    private val parsers: Map<FileFormat, FormatParser> = listOf(
        JsonLanguageParser(),
        SrtParser(),
        CsvParser(),
        XmlLanguageParser(),
        PoParser(),
        IniKeyValueParser(),
        RenPyParser(),
        PlainTextParser()
    ).associateBy { it.format }

    fun parse(fileName: String, rawContent: String, explicitFormat: FileFormat? = null): LanguageFile {
        val hasBom = rawContent.startsWith("\uFEFF")
        val withoutBom = if (hasBom) rawContent.removePrefix("\uFEFF") else rawContent
        val lineEnding = if (withoutBom.contains("\r\n")) "\r\n" else "\n"
        val format = explicitFormat ?: FileFormat.fromFileName(fileName, withoutBom)
        val parser = parsers.getValue(format)
        return parser.parse(fileName, withoutBom).copy(
            lineEnding = lineEnding,
            hasBom = hasBom
        )
    }

    fun serialize(file: LanguageFile): String {
        val parser = parsers.getValue(file.format)
        var output = parser.serialize(file)
        if (file.lineEnding == "\r\n") {
            output = output.replace("\r\n", "\n").replace("\n", "\r\n")
        }
        if (file.hasBom && !output.startsWith("\uFEFF")) {
            output = "\uFEFF$output"
        }
        return output
    }

    fun suggestedOutputName(fileName: String, targetLang: String): String {
        val dot = fileName.lastIndexOf('.')
        val suffix = "_${targetLang.lowercase()}"
        return if (dot > 0) {
            val base = fileName.substring(0, dot)
            val ext = fileName.substring(dot)
            if (base.endsWith(suffix)) fileName else "$base$suffix$ext"
        } else {
            if (fileName.endsWith(suffix)) fileName else "$fileName$suffix"
        }
    }
}

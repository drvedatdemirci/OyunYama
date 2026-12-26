package com.oyunyama.patcher.parser

import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile

interface FormatParser {
    val format: FileFormat
    fun parse(fileName: String, content: String): LanguageFile
    fun serialize(file: LanguageFile): String
}

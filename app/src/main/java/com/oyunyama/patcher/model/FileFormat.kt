package com.oyunyama.patcher.model

enum class FileFormat(
    val displayName: String,
    val extensions: List<String>,
    val mimeType: String
) {
    JSON("JSON", listOf("json"), "application/json"),
    SRT("SRT Altyazı", listOf("srt"), "application/x-subrip"),
    CSV("CSV Tablo", listOf("csv"), "text/csv"),
    XML("XML / Strings", listOf("xml"), "application/xml"),
    PO("PO / Gettext", listOf("po", "pot"), "text/x-gettext-translation"),
    INI("INI / Properties", listOf("ini", "properties", "cfg", "lang"), "text/plain"),
    RENPY("Ren'Py Betik", listOf("rpy"), "text/plain"),
    TXT("Düz Metin", listOf("txt"), "text/plain");

    companion object {
        fun fromFileName(fileName: String, contentSample: String = ""): FileFormat {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            if (ext.isNotEmpty()) {
                entries.firstOrNull { ext in it.extensions }?.let { return it }
            }
            val trimmed = contentSample.trimStart()
            return when {
                trimmed.startsWith("{") || trimmed.startsWith("[") -> JSON
                trimmed.startsWith("<?xml") || trimmed.startsWith("<resources") -> XML
                Regex("""^\d+\r?\n\d{2}:\d{2}:\d{2},\d{3}\s*-->\s*\d{2}:\d{2}:\d{2},\d{3}""")
                    .containsMatchIn(trimmed) -> SRT
                trimmed.contains("msgid ") && trimmed.contains("msgstr ") -> PO
                Regex("""(?m)^translate\s+\w+\s+""").containsMatchIn(trimmed) -> RENPY
                else -> TXT
            }
        }
    }
}

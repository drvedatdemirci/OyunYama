package com.oyunyama.patcher.model

data class TranslationEntry(
    val id: String,
    val keyLabel: String,
    val source: String,
    var translated: String = "",
    var status: EntryStatus = EntryStatus.UNTRANSLATED,
    var lastError: String? = null,
    val meta: String = ""
) {
    val isTranslated: Boolean
        get() = translated.isNotBlank() && status == EntryStatus.TRANSLATED
}

enum class EntryStatus {
    UNTRANSLATED,
    TRANSLATED,
    EDITED,
    ERROR,
    SKIPPED
}

data class LanguageFile(
    val fileName: String,
    val format: FileFormat,
    val originalContent: String,
    val entries: MutableList<TranslationEntry>,
    val lineEnding: String = "\n",
    val hasBom: Boolean = false
) {
    val totalCount: Int get() = entries.size
    val completedCount: Int
        get() = entries.count { it.status == EntryStatus.TRANSLATED || it.status == EntryStatus.EDITED }
    val untranslatedCount: Int
        get() = entries.count { it.status == EntryStatus.UNTRANSLATED }
    val errorCount: Int
        get() = entries.count { it.status == EntryStatus.ERROR }
    val progressPercent: Int
        get() = if (totalCount == 0) 0 else ((completedCount * 100.0) / totalCount).toInt().coerceIn(0, 100)
}

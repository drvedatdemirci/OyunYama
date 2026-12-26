package com.oyunyama.patcher.core

import com.oyunyama.patcher.model.GlossaryEntry

data class GlossaryMaskResult(
    val text: String,
    val replacements: Map<String, String>
)

object GlossaryProcessor {

    private val RESTORE_REGEX = Regex("""__?\s*GL\s*(\d+)\s*__?""", RegexOption.IGNORE_CASE)

    /**
     * Replaces glossary source terms with protected tokens holding their desired Turkish target,
     * preferring longer phrases first to avoid partial match collisions.
     */
    fun applyBeforeTranslation(text: String, glossary: List<GlossaryEntry>): GlossaryMaskResult {
        val active = glossary
            .filter { it.sourceTerm.isNotBlank() }
            .sortedByDescending { it.sourceTerm.length }
        if (active.isEmpty()) return GlossaryMaskResult(text, emptyMap())

        var working = text
        val replacements = linkedMapOf<String, String>()
        var counter = 0

        for (entry in active) {
            val escaped = Regex.escape(entry.sourceTerm)
            val pattern = buildString {
                if (entry.sourceTerm.first().isLetterOrDigit()) append("""\b""")
                append(escaped)
                if (entry.sourceTerm.last().isLetterOrDigit()) append("""\b""")
            }
            val options = if (entry.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            val regex = Regex(pattern, options)
            if (regex.containsMatchIn(working)) {
                val target = entry.targetTerm.ifBlank { entry.sourceTerm }
                working = regex.replace(working) {
                    val token = "__GL${counter}__"
                    counter++
                    replacements[token] = target
                    token
                }
            }
        }
        return GlossaryMaskResult(working, replacements)
    }

    fun restoreAfterTranslation(text: String, replacements: Map<String, String>): String {
        if (replacements.isEmpty()) return text
        return RESTORE_REGEX.replace(text) { match ->
            val key = "__GL${match.groupValues[1]}__"
            replacements[key] ?: match.value
        }
    }

    fun formatForPrompt(glossary: List<GlossaryEntry>): String {
        val active = glossary.filter { it.sourceTerm.isNotBlank() && it.targetTerm.isNotBlank() }
        if (active.isEmpty()) return ""
        return active.joinToString("\n") { "- \"${it.sourceTerm}\" => \"${it.targetTerm}\"" }
    }
}

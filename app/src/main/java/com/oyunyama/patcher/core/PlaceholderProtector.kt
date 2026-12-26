package com.oyunyama.patcher.core

data class MaskedText(
    val masked: String,
    val tokens: List<String>
)

/**
 * Masks game engine placeholders, formatting specifiers, RichText tags, and escape sequences
 * before translation and restores them accurately afterwards—even if the translator inserts
 * spaces or changes casing around the generated marker tokens.
 */
object PlaceholderProtector {

    private val PLACEHOLDER_PATTERNS = listOf(
        // Escaped sequences like \n, \r, \t, RPG Maker codes like \N[1], \C[2], \V[10], \G
        """\\[NnCcVvIiPpGg]\[\d+\]""",
        """\\(?:r\n|n|r|t)""",
        // Double curly braces {{variable}}
        """\{\{[^{}\r\n]+\}\}""",
        // Single curly braces {player}, {0}, {value:0.0}, {item|plural}
        """\{[^{}\r\n]+\}""",
        // XML / HTML / Unity RichText tags <color=#FF0000>, </color>, <b>, <br/>, <sprite name="x">
        """</?[A-Za-z][A-Za-z0-9:_-]*(?:\s+[^<>]*)?/?\s*>""",
        // BBCode / Unreal / Game bracket tags [color=#fff], [/color], [NAME], [KEY_E]
        """\[/?[A-Za-z0-9_#:=.,-]{1,32}\]""",
        // Printf / Android format specifiers %1$s, %s, %02d, %.2f, %%
        """%%|%(?:\d+\$)?[-+#0 (]*\d*(?:\.\d+)?[bcdeEfFgGhHosSxX]""",
        // Dollar templates $PLAYER$, ${player}
        """\$\{[^{}\r\n]+\}""",
        """\$[A-Za-z_][A-Za-z0-9_]*\$"""
    )

    private val COMBINED_REGEX = Regex(
        PLACEHOLDER_PATTERNS.joinToString("|") { "(?:$it)" }
    )

    private val RESTORE_TOKEN_REGEX = Regex(
        """__?\s*OY\s*(\d+)\s*__?""",
        RegexOption.IGNORE_CASE
    )

    fun hasPlaceholders(text: String): Boolean = COMBINED_REGEX.containsMatchIn(text)

    fun extractPlaceholders(text: String): List<String> =
        COMBINED_REGEX.findAll(text).map { it.value }.toList()

    fun mask(text: String): MaskedText {
        val tokens = mutableListOf<String>()
        val masked = COMBINED_REGEX.replace(text) { match ->
            val index = tokens.size
            tokens.add(match.value)
            "__OY${index}__"
        }
        return MaskedText(masked = masked, tokens = tokens)
    }

    fun unmask(translated: String, tokens: List<String>): String {
        if (tokens.isEmpty()) return translated
        val foundIndices = mutableSetOf<Int>()
        var result = RESTORE_TOKEN_REGEX.replace(translated) { match ->
            val idx = match.groupValues[1].toIntOrNull()
            if (idx != null && idx in tokens.indices) {
                foundIndices.add(idx)
                tokens[idx]
            } else {
                match.value
            }
        }
        // Fallback: if an external engine dropped a token completely, preserve original order hint
        // only when it's a literal newline escape or keep safe without corrupting sentence structure.
        // We check exact missing tokens for diagnostics via validatePlaceholders().
        if (result.contains("__OY", ignoreCase = true)) {
            val looseRegex = Regex("""OY\s*(\d+)""", RegexOption.IGNORE_CASE)
            result = looseRegex.replace(result) { match ->
                val idx = match.groupValues[1].toIntOrNull()
                if (idx != null && idx in tokens.indices && idx !in foundIndices) {
                    foundIndices.add(idx)
                    tokens[idx]
                } else {
                    match.value
                }
            }
        }
        return result
    }

    fun missingPlaceholders(source: String, translated: String): List<String> {
        val expected = extractPlaceholders(source)
        if (expected.isEmpty()) return emptyList()
        val missing = mutableListOf<String>()
        var remaining = translated
        for (token in expected) {
            val idx = remaining.indexOf(token)
            if (idx >= 0) {
                remaining = remaining.removeRange(idx, idx + token.length)
            } else {
                missing.add(token)
            }
        }
        return missing
    }
}

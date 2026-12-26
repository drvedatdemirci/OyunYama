package com.oyunyama.patcher.parser

import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEntry

/**
 * Structure-preserving XML parser supporting Android strings.xml and common game localization XML
 * schemas (<string>, <entry>, <text>, <line>, <value>, <item>, <msg>, <label>, <translation>).
 * Preserves comments, declarations, attributes, CDATA blocks, and indentation verbatim.
 */
class XmlLanguageParser : FormatParser {
    override val format: FileFormat = FileFormat.XML

    private val translatableTags = listOf(
        "string", "entry", "text", "line", "value", "item", "msg", "message",
        "label", "caption", "title", "description", "dialogue", "subtitle", "t", "s"
    )
    private val translatableTagsSet = translatableTags.toSet()

    private val leafTagRegex = Regex(
        """<(${translatableTags.joinToString("|")})(\s[^>]*)?>([\s\S]*?)</\1\s*>""",
        RegexOption.IGNORE_CASE
    )

    private val attrRegex = Regex("""(?:name|id|key|tag)\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val nonTranslatableAttr = Regex("""translatable\s*=\s*["']false["']""", RegexOption.IGNORE_CASE)
    private val cdataRegex = Regex("""^\s*<!\[CDATA\[([\s\S]*?)]]>\s*$""")

    override fun parse(fileName: String, content: String): LanguageFile {
        val entries = mutableListOf<TranslationEntry>()
        var matchIndex = 0

        for (match in leafTagRegex.findAll(content)) {
            val tagName = match.groupValues[1]
            val attrs = match.groupValues[2]
            val rawInner = match.groupValues[3]

            // Skip container nodes containing nested element tags (allow inline formatting only when inside string/text)
            if (tagName.lowercase() !in translatableTagsSet) continue
            if (nonTranslatableAttr.containsMatchIn(attrs)) continue
            // Avoid matching outer tags that wrap child <string> or other elements
            if (Regex("""<(?!/?(?:b|i|u|font|color|br|size|em|strong)\b)[A-Za-z_][A-Za-z0-9_.:-]*\b""").containsMatchIn(rawInner)
                && !cdataRegex.matches(rawInner)
            ) {
                continue
            }

            val cdataMatch = cdataRegex.matchEntire(rawInner)
            val text = if (cdataMatch != null) {
                cdataMatch.groupValues[1]
            } else {
                unescapeXml(rawInner)
            }

            if (text.isBlank()) continue
            val keyAttr = attrRegex.find(attrs)?.groupValues?.get(1)
            val keyLabel = keyAttr ?: "$tagName#${matchIndex + 1}"

            entries.add(
                TranslationEntry(
                    id = "xml_$matchIndex",
                    keyLabel = keyLabel,
                    source = text,
                    meta = "<$tagName>"
                )
            )
            matchIndex++
        }

        return LanguageFile(
            fileName = fileName,
            format = format,
            originalContent = content,
            entries = entries
        )
    }

    override fun serialize(file: LanguageFile): String {
        val replacements = file.entries
            .filter { it.translated.isNotBlank() }
            .associate { it.id to it.translated }

        var matchIndex = 0
        return leafTagRegex.replace(file.originalContent) { match ->
            val tagName = match.groupValues[1]
            val attrs = match.groupValues[2]
            val rawInner = match.groupValues[3]

            if (tagName.lowercase() !in translatableTagsSet) return@replace match.value
            if (nonTranslatableAttr.containsMatchIn(attrs)) return@replace match.value
            if (Regex("""<(?!/?(?:b|i|u|font|color|br|size|em|strong)\b)[A-Za-z_][A-Za-z0-9_.:-]*\b""").containsMatchIn(rawInner)
                && !cdataRegex.matches(rawInner)
            ) {
                return@replace match.value
            }

            val cdataMatch = cdataRegex.matchEntire(rawInner)
            val originalText = if (cdataMatch != null) cdataMatch.groupValues[1] else unescapeXml(rawInner)
            if (originalText.isBlank()) return@replace match.value

            val id = "xml_$matchIndex"
            matchIndex++
            val replacement = replacements[id] ?: return@replace match.value

            val newInner = if (cdataMatch != null) {
                "<![CDATA[$replacement]]>"
            } else if (hasLiteralInlineTag(rawInner)) {
                escapeXmlPreservingInlineTags(replacement)
            } else {
                escapeXml(replacement)
            }
            "<$tagName$attrs>$newInner</$tagName>"
        }
    }

    private fun hasLiteralInlineTag(raw: String): Boolean =
        Regex("""</?(?:b|i|u|font|color|br|size|em|strong)\b[^>]*>""", RegexOption.IGNORE_CASE)
            .containsMatchIn(raw)

    private fun unescapeXml(value: String): String =
        value
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")

    private fun escapeXml(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

    private fun escapeXmlPreservingInlineTags(value: String): String {
        val inlineTag = Regex("""</?(?:b|i|u|font|color|br|size|em|strong)\b[^>]*>""", RegexOption.IGNORE_CASE)
        val result = StringBuilder()
        var lastEnd = 0
        for (match in inlineTag.findAll(value)) {
            result.append(escapeXml(value.substring(lastEnd, match.range.first)))
            result.append(match.value)
            lastEnd = match.range.last + 1
        }
        result.append(escapeXml(value.substring(lastEnd)))
        return result.toString()
    }
}

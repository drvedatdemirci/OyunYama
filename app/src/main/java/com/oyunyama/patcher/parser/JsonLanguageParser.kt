package com.oyunyama.patcher.parser

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.oyunyama.patcher.model.FileFormat
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEntry

class JsonLanguageParser : FormatParser {
    override val format: FileFormat = FileFormat.JSON

    private val gson = GsonBuilder()
        .setPrettyPrinting()
        .disableHtmlEscaping()
        .serializeNulls()
        .create()

    override fun parse(fileName: String, content: String): LanguageFile {
        val root = JsonParser.parseString(content)
        val entries = mutableListOf<TranslationEntry>()
        collectStrings(root, "", entries)
        return LanguageFile(
            fileName = fileName,
            format = format,
            originalContent = content,
            entries = entries
        )
    }

    private fun collectStrings(
        element: JsonElement,
        path: String,
        out: MutableList<TranslationEntry>
    ) {
        when {
            element.isJsonObject -> {
                for ((key, value) in element.asJsonObject.entrySet()) {
                    val nextPath = if (path.isEmpty()) escapePath(key) else "$path.${escapePath(key)}"
                    collectStrings(value, nextPath, out)
                }
            }
            element.isJsonArray -> {
                element.asJsonArray.forEachIndexed { index, item ->
                    val nextPath = "$path[$index]"
                    collectStrings(item, nextPath, out)
                }
            }
            element.isJsonPrimitive && element.asJsonPrimitive.isString -> {
                val value = element.asJsonPrimitive.asString
                if (value.isNotBlank()) {
                    out.add(
                        TranslationEntry(
                            id = path.ifEmpty { "root" },
                            keyLabel = path.ifEmpty { "root" },
                            source = value
                        )
                    )
                }
            }
        }
    }

    override fun serialize(file: LanguageFile): String {
        val root = JsonParser.parseString(file.originalContent)
        val replacements = file.entries
            .filter { it.translated.isNotBlank() }
            .associate { it.id to it.translated }
        val updated = replaceStrings(root, "", replacements)
        return gson.toJson(updated)
    }

    private fun replaceStrings(
        element: JsonElement,
        path: String,
        replacements: Map<String, String>
    ): JsonElement {
        return when {
            element.isJsonObject -> {
                val obj = JsonObject()
                for ((key, value) in element.asJsonObject.entrySet()) {
                    val nextPath = if (path.isEmpty()) escapePath(key) else "$path.${escapePath(key)}"
                    obj.add(key, replaceStrings(value, nextPath, replacements))
                }
                obj
            }
            element.isJsonArray -> {
                val arr = JsonArray()
                element.asJsonArray.forEachIndexed { index, item ->
                    arr.add(replaceStrings(item, "$path[$index]", replacements))
                }
                arr
            }
            element.isJsonPrimitive && element.asJsonPrimitive.isString -> {
                val id = path.ifEmpty { "root" }
                val newValue = replacements[id]
                if (newValue != null) JsonPrimitive(newValue) else element
            }
            else -> element
        }
    }

    private fun escapePath(segment: String): String =
        segment.replace("\\", "\\\\").replace(".", "\\.")
}

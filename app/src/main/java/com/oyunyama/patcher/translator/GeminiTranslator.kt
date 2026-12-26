package com.oyunyama.patcher.translator

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.oyunyama.patcher.core.GlossaryProcessor
import com.oyunyama.patcher.model.GlossaryEntry
import com.oyunyama.patcher.model.TranslationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GeminiTranslator : TranslatorEngine {
    override val supportsNativeBatch: Boolean = true
    private val gson = Gson()

    override suspend fun translateBatch(
        texts: List<String>,
        sourceLang: String,
        targetLang: String,
        settings: TranslationSettings,
        glossary: List<GlossaryEntry>
    ): List<String> = withContext(Dispatchers.IO) {
        if (settings.apiKey.isBlank()) {
            throw TranslationException("Gemini API anahtarı ayarlanmamış. Ayarlar sekmesinden girin.")
        }
        val model = settings.modelName.ifBlank { "gemini-2.0-flash" }.trim()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=${settings.apiKey.trim()}"

        val systemInstruction = buildGamePrompt(sourceLang, targetLang, settings, glossary)
        val inputArray = JsonArray().apply { texts.forEach { add(it) } }
        val userMessage = "Çevrilecek JSON dizisi (aynı sırada ve aynı uzunlukta JSON string dizisi döndür):\n${gson.toJson(inputArray)}"

        val payload = JsonObject().apply {
            add("systemInstruction", JsonObject().apply {
                add("parts", JsonArray().apply {
                    add(JsonObject().apply { addProperty("text", systemInstruction) })
                })
            })
            add("contents", JsonArray().apply {
                add(JsonObject().apply {
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply { addProperty("text", userMessage) })
                    })
                })
            })
            add("generationConfig", JsonObject().apply {
                addProperty("temperature", 0.2)
                addProperty("responseMimeType", "application/json")
            })
        }

        val response = HttpClientHelper.postJson(url, gson.toJson(payload))
        val root = JsonParser.parseString(response).asJsonObject
        val text = root.getAsJsonArray("candidates")
            ?.firstOrNull()?.asJsonObject
            ?.getAsJsonObject("content")
            ?.getAsJsonArray("parts")
            ?.firstOrNull()?.asJsonObject
            ?.get("text")?.asString
            ?: throw TranslationException("Gemini boş yanıt döndürdü")

        parseJsonArrayResult(text, texts.size)
    }

    companion object {
        fun buildGamePrompt(
            sourceLang: String,
            targetLang: String,
            settings: TranslationSettings,
            glossary: List<GlossaryEntry>
        ): String = buildString {
            appendLine("Sen uzman bir bilgisayar oyunu yerelleştirme çevirmenisin.")
            appendLine("Metinleri '$sourceLang' dilinden '$targetLang' diline doğal, akıcı ve oyun atmosferine uygun şekilde çevir.")
            appendLine("Kurallar:")
            appendLine("1. __OY0__, __OY1__ gibi yer tutucuları, format kodlarını (%s, {name}, <color=...>, \\n vb.) ASLA değiştirme, silme veya çevirme.")
            appendLine("2. Sadece girdiyle aynı uzunlukta ve aynı sırada bir JSON string dizisi döndür. Açıklama ekleme.")
            if (settings.gameContextPrompt.isNotBlank()) {
                appendLine("Oyun bağlamı / tonu: ${settings.gameContextPrompt.trim()}")
            }
            if (settings.applyGlossary) {
                val g = GlossaryProcessor.formatForPrompt(glossary)
                if (g.isNotEmpty()) {
                    appendLine("Zorunlu terim sözlüğü:")
                    appendLine(g)
                }
            }
        }

        fun parseJsonArrayResult(rawText: String, expectedSize: Int): List<String> {
            val cleaned = rawText
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val arr = try {
                JsonParser.parseString(cleaned).asJsonArray
            } catch (e: Exception) {
                throw TranslationException("Yapay zeka yanıtı JSON dizisi olarak okunamadı", e)
            }
            if (arr.size() != expectedSize) {
                throw TranslationException("Beklenen satır sayısı ($expectedSize), gelen (${arr.size()}). Paket boyutunu küçültün.")
            }
            return arr.map { if (it.isJsonNull) "" else it.asString }
        }
    }
}

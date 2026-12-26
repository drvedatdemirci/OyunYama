package com.oyunyama.patcher.translator

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.oyunyama.patcher.model.GlossaryEntry
import com.oyunyama.patcher.model.TranslationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OpenAiCompatibleTranslator : TranslatorEngine {
    override val supportsNativeBatch: Boolean = true
    private val gson = Gson()

    override suspend fun translateBatch(
        texts: List<String>,
        sourceLang: String,
        targetLang: String,
        settings: TranslationSettings,
        glossary: List<GlossaryEntry>
    ): List<String> = withContext(Dispatchers.IO) {
        val baseUrl = settings.apiBaseUrl.trim().trimEnd('/').ifEmpty { "https://api.openai.com/v1" }
        val isLocal = baseUrl.contains("localhost") || baseUrl.contains("127.0.0.1") || baseUrl.contains("192.168.") || baseUrl.contains("10.0.")
        if (settings.apiKey.isBlank() && !isLocal) {
            throw TranslationException("API anahtarı ayarlanmamış. Ayarlar sekmesinden girin.")
        }

        val url = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
        val model = settings.openAiModelName.ifBlank { "gpt-4o-mini" }.trim()

        val systemPrompt = GeminiTranslator.buildGamePrompt(sourceLang, targetLang, settings, glossary)
        val inputArray = JsonArray().apply { texts.forEach { add(it) } }
        val userPrompt = "Translate each element of this JSON string array and return ONLY a JSON array of the exact same length:\n${gson.toJson(inputArray)}"

        val payload = JsonObject().apply {
            addProperty("model", model)
            addProperty("temperature", 0.2)
            add("messages", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "system")
                    addProperty("content", systemPrompt)
                })
                add(JsonObject().apply {
                    addProperty("role", "user")
                    addProperty("content", userPrompt)
                })
            })
        }

        val headers = if (settings.apiKey.isNotBlank()) {
            mapOf("Authorization" to "Bearer ${settings.apiKey.trim()}")
        } else emptyMap()

        val response = HttpClientHelper.postJson(url, gson.toJson(payload), headers)
        val root = JsonParser.parseString(response).asJsonObject
        val content = root.getAsJsonArray("choices")
            ?.firstOrNull()?.asJsonObject
            ?.getAsJsonObject("message")
            ?.get("content")?.asString
            ?: throw TranslationException("OpenAI uyumlu API boş yanıt döndürdü")

        GeminiTranslator.parseJsonArrayResult(content, texts.size)
    }
}

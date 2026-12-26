package com.oyunyama.patcher.translator

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.oyunyama.patcher.model.GlossaryEntry
import com.oyunyama.patcher.model.TranslationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DeepLTranslator : TranslatorEngine {
    override val supportsNativeBatch: Boolean = false
    private val gson = Gson()

    override suspend fun translateBatch(
        texts: List<String>,
        sourceLang: String,
        targetLang: String,
        settings: TranslationSettings,
        glossary: List<GlossaryEntry>
    ): List<String> = withContext(Dispatchers.IO) {
        val key = settings.apiKey.trim()
        if (key.isBlank()) {
            throw TranslationException("DeepL API anahtarı ayarlanmamış. Ayarlar sekmesinden girin.")
        }
        val endpoint = if (key.endsWith(":fx")) {
            "https://api-free.deepl.com/v2/translate"
        } else {
            "https://api.deepl.com/v2/translate"
        }

        val payload = JsonObject().apply {
            add("text", JsonArray().apply { texts.forEach { add(it) } })
            if (!sourceLang.equals("auto", ignoreCase = true)) {
                addProperty("source_lang", sourceLang.uppercase())
            }
            addProperty("target_lang", mapTargetLang(targetLang))
        }

        val headers = mapOf("Authorization" to "DeepL-Auth-Key $key")
        val response = HttpClientHelper.postJson(endpoint, gson.toJson(payload), headers)
        val root = JsonParser.parseString(response).asJsonObject
        val translations = root.getAsJsonArray("translations")
            ?: throw TranslationException("DeepL yanıtı çözümlenemedi")
        translations.map { it.asJsonObject.get("text").asString }
    }

    private fun mapTargetLang(code: String): String = when (code.lowercase()) {
        "en" -> "EN"
        "pt" -> "PT-BR"
        "zh" -> "ZH-HANS"
        else -> code.uppercase()
    }
}

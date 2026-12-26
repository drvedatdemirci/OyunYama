package com.oyunyama.patcher.translator

import com.google.gson.JsonParser
import com.oyunyama.patcher.model.GlossaryEntry
import com.oyunyama.patcher.model.TranslationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

class MyMemoryTranslator : TranslatorEngine {
    override suspend fun translateBatch(
        texts: List<String>,
        sourceLang: String,
        targetLang: String,
        settings: TranslationSettings,
        glossary: List<GlossaryEntry>
    ): List<String> = withContext(Dispatchers.IO) {
        val sl = if (sourceLang.equals("auto", ignoreCase = true)) "en" else sourceLang
        texts.map { text ->
            val encoded = URLEncoder.encode(text, "UTF-8")
            val langPair = URLEncoder.encode("$sl|$targetLang", "UTF-8")
            val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=$langPair"
            val response = HttpClientHelper.get(url)
            val root = JsonParser.parseString(response).asJsonObject
            val translated = root.getAsJsonObject("responseData")
                ?.get("translatedText")
                ?.takeIf { !it.isJsonNull }
                ?.asString
                ?: throw TranslationException("MyMemory yanıtı çözümlenemedi")
            translated
        }
    }
}

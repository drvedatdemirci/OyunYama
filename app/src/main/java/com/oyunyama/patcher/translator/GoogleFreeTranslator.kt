package com.oyunyama.patcher.translator

import com.google.gson.JsonParser
import com.oyunyama.patcher.model.GlossaryEntry
import com.oyunyama.patcher.model.TranslationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

class GoogleFreeTranslator : TranslatorEngine {
    override suspend fun translateBatch(
        texts: List<String>,
        sourceLang: String,
        targetLang: String,
        settings: TranslationSettings,
        glossary: List<GlossaryEntry>
    ): List<String> = withContext(Dispatchers.IO) {
        val sl = if (sourceLang.equals("auto", ignoreCase = true)) "auto" else sourceLang
        texts.map { text ->
            translateSingle(text, sl, targetLang)
        }
    }

    private fun translateSingle(text: String, sourceLang: String, targetLang: String): String {
        val encoded = URLEncoder.encode(text, "UTF-8")
        val url = "https://translate.googleapis.com/translate_a/single" +
            "?client=gtx&sl=$sourceLang&tl=$targetLang&dt=t&q=$encoded"
        val response = HttpClientHelper.get(url)
        val root = JsonParser.parseString(response).asJsonArray
        val sentences = root.get(0)?.takeIf { it.isJsonArray }?.asJsonArray
            ?: throw TranslationException("Google Translate yanıtı çözümlenemedi")
        val out = StringBuilder()
        for (item in sentences) {
            if (item.isJsonArray && item.asJsonArray.size() > 0) {
                val part = item.asJsonArray.get(0)
                if (!part.isJsonNull) out.append(part.asString)
            }
        }
        return out.toString()
    }
}

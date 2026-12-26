package com.oyunyama.patcher.model

data class GlossaryEntry(
    val id: String,
    val sourceTerm: String,
    val targetTerm: String,
    val caseSensitive: Boolean = false
)

enum class TranslationEngineType(
    val displayName: String,
    val requiresApiKey: Boolean,
    val subtitle: String
) {
    GOOGLE_FREE(
        "Google Translate (Ücretsiz)",
        false,
        "API anahtarı gerekmez, hızlı ve genel kullanım için ideal"
    ),
    MYMEMORY_FREE(
        "MyMemory (Ücretsiz)",
        false,
        "API anahtarı gerekmez, yedek ücretsiz çeviri servisi"
    ),
    GEMINI(
        "Google Gemini API",
        true,
        "Oyun bağlamını koruyan doğal Türkçe çeviri"
    ),
    OPENAI_COMPATIBLE(
        "OpenAI / Uyumlu API",
        true,
        "OpenAI, OpenRouter, DeepSeek veya yerel Ollama sunucuları"
    ),
    DEEPL(
        "DeepL API",
        true,
        "Free veya Pro anahtar ile yüksek kaliteli makine çevirisi"
    )
}

data class TranslationSettings(
    val sourceLang: String = "en",
    val targetLang: String = "tr",
    val engineType: TranslationEngineType = TranslationEngineType.GOOGLE_FREE,
    val apiKey: String = "",
    val apiBaseUrl: String = "https://api.openai.com/v1",
    val modelName: String = "gemini-2.0-flash",
    val openAiModelName: String = "gpt-4o-mini",
    val protectPlaceholders: Boolean = true,
    val applyGlossary: Boolean = true,
    val preserveUnchangedSkip: Boolean = true,
    val batchSize: Int = 8,
    val delayMs: Long = 250L,
    val gameContextPrompt: String = ""
)

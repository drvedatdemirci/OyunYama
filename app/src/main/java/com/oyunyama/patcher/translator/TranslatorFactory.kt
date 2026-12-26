package com.oyunyama.patcher.translator

import com.oyunyama.patcher.model.TranslationEngineType

object TranslatorFactory {
    fun create(type: TranslationEngineType): TranslatorEngine = when (type) {
        TranslationEngineType.GOOGLE_FREE -> GoogleFreeTranslator()
        TranslationEngineType.MYMEMORY_FREE -> MyMemoryTranslator()
        TranslationEngineType.GEMINI -> GeminiTranslator()
        TranslationEngineType.OPENAI_COMPATIBLE -> OpenAiCompatibleTranslator()
        TranslationEngineType.DEEPL -> DeepLTranslator()
    }
}

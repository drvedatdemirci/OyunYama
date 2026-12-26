package com.oyunyama.patcher.translator

import com.oyunyama.patcher.core.GlossaryProcessor
import com.oyunyama.patcher.core.PlaceholderProtector
import com.oyunyama.patcher.model.GlossaryEntry
import com.oyunyama.patcher.model.TranslationSettings
import kotlinx.coroutines.delay

interface TranslatorEngine {
    suspend fun translateBatch(
        texts: List<String>,
        sourceLang: String,
        targetLang: String,
        settings: TranslationSettings,
        glossary: List<GlossaryEntry>
    ): List<String>

    val supportsNativeBatch: Boolean get() = false
}

/**
 * Wraps any TranslatorEngine with placeholder protection, glossary locking, and retry logic.
 */
object SafeTranslationPipeline {

    suspend fun translateTexts(
        engine: TranslatorEngine,
        sources: List<String>,
        settings: TranslationSettings,
        glossary: List<GlossaryEntry>
    ): List<String> {
        if (sources.isEmpty()) return emptyList()

        // Step 1: mask placeholders first, then lock glossary terms
        val prepared = sources.map { original ->
            val placeholderMasked = if (settings.protectPlaceholders) {
                PlaceholderProtector.mask(original)
            } else {
                com.oyunyama.patcher.core.MaskedText(original, emptyList())
            }
            val glossaryMasked = if (settings.applyGlossary && !engine.supportsNativeBatch) {
                GlossaryProcessor.applyBeforeTranslation(placeholderMasked.masked, glossary)
            } else {
                com.oyunyama.patcher.core.GlossaryMaskResult(placeholderMasked.masked, emptyMap())
            }
            Triple(original, placeholderMasked, glossaryMasked)
        }

        val inputs = prepared.map { it.third.text }

        // Step 2: invoke translator with simple retry on transient errors
        val rawResults = retry(times = 2, initialDelayMs = 600L) {
            engine.translateBatch(
                texts = inputs,
                sourceLang = settings.sourceLang,
                targetLang = settings.targetLang,
                settings = settings,
                glossary = glossary
            )
        }

        // Step 3: restore glossary tokens then placeholder tokens
        return prepared.mapIndexed { idx, (original, phMasked, glMasked) ->
            val raw = rawResults.getOrNull(idx) ?: original
            val afterGlossary = if (glMasked.replacements.isNotEmpty()) {
                GlossaryProcessor.restoreAfterTranslation(raw, glMasked.replacements)
            } else raw
            val afterPlaceholders = if (settings.protectPlaceholders) {
                PlaceholderProtector.unmask(afterGlossary, phMasked.tokens)
            } else afterGlossary
            afterPlaceholders.trim().ifEmpty { original }
        }
    }

    private suspend fun <T> retry(
        times: Int,
        initialDelayMs: Long,
        block: suspend () -> T
    ): T {
        var currentDelay = initialDelayMs
        var lastError: Exception? = null
        repeat(times + 1) { attempt ->
            try {
                return block()
            } catch (e: TranslationException) {
                lastError = e
                val msg = e.message.orEmpty()
                if (msg.contains("401") || msg.contains("403") || msg.contains("anahtarı")) throw e
                if (attempt < times) {
                    delay(currentDelay)
                    currentDelay *= 2
                }
            } catch (e: Exception) {
                lastError = e
                if (attempt < times) {
                    delay(currentDelay)
                    currentDelay *= 2
                }
            }
        }
        throw lastError ?: TranslationException("Bilinmeyen çeviri hatası")
    }
}

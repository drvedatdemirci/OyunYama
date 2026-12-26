package com.oyunyama.patcher.core

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.oyunyama.patcher.model.GlossaryEntry
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEngineType
import com.oyunyama.patcher.model.TranslationSettings
import java.io.File
import java.util.UUID

class ProjectStorage(private val context: Context) {
    private val prefs = context.getSharedPreferences("oyunyama_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val projectFile = File(context.filesDir, "active_project.json")

    fun loadSettings(): TranslationSettings {
        val engineName = prefs.getString("engine_type", TranslationEngineType.GOOGLE_FREE.name)
        val engineType = runCatching { TranslationEngineType.valueOf(engineName!!) }
            .getOrDefault(TranslationEngineType.GOOGLE_FREE)

        return TranslationSettings(
            sourceLang = prefs.getString("source_lang", "en") ?: "en",
            targetLang = prefs.getString("target_lang", "tr") ?: "tr",
            engineType = engineType,
            apiKey = prefs.getString("api_key", "") ?: "",
            apiBaseUrl = prefs.getString("api_base_url", "https://api.openai.com/v1") ?: "https://api.openai.com/v1",
            modelName = prefs.getString("gemini_model", "gemini-2.0-flash") ?: "gemini-2.0-flash",
            openAiModelName = prefs.getString("openai_model", "gpt-4o-mini") ?: "gpt-4o-mini",
            protectPlaceholders = prefs.getBoolean("protect_placeholders", true),
            applyGlossary = prefs.getBoolean("apply_glossary", true),
            preserveUnchangedSkip = prefs.getBoolean("preserve_skip", true),
            batchSize = prefs.getInt("batch_size", 8).coerceIn(1, 30),
            delayMs = prefs.getLong("delay_ms", 250L).coerceIn(0L, 5000L),
            gameContextPrompt = prefs.getString("game_context", "") ?: ""
        )
    }

    fun saveSettings(settings: TranslationSettings) {
        prefs.edit()
            .putString("source_lang", settings.sourceLang)
            .putString("target_lang", settings.targetLang)
            .putString("engine_type", settings.engineType.name)
            .putString("api_key", settings.apiKey)
            .putString("api_base_url", settings.apiBaseUrl)
            .putString("gemini_model", settings.modelName)
            .putString("openai_model", settings.openAiModelName)
            .putBoolean("protect_placeholders", settings.protectPlaceholders)
            .putBoolean("apply_glossary", settings.applyGlossary)
            .putBoolean("preserve_skip", settings.preserveUnchangedSkip)
            .putInt("batch_size", settings.batchSize)
            .putLong("delay_ms", settings.delayMs)
            .putString("game_context", settings.gameContextPrompt)
            .apply()
    }

    fun loadGlossary(): MutableList<GlossaryEntry> {
        val raw = prefs.getString("glossary_json", null)
        if (raw.isNullOrBlank()) {
            return defaultGlossary()
        }
        return runCatching {
            val type = object : TypeToken<MutableList<GlossaryEntry>>() {}.type
            gson.fromJson<MutableList<GlossaryEntry>>(raw, type) ?: defaultGlossary()
        }.getOrDefault(defaultGlossary())
    }

    fun saveGlossary(entries: List<GlossaryEntry>) {
        prefs.edit().putString("glossary_json", gson.toJson(entries)).apply()
    }

    fun saveActiveProject(file: LanguageFile) {
        runCatching {
            projectFile.writeText(gson.toJson(file), Charsets.UTF_8)
        }
    }

    fun loadActiveProject(): LanguageFile? {
        if (!projectFile.exists()) return null
        return runCatching {
            gson.fromJson(projectFile.readText(Charsets.UTF_8), LanguageFile::class.java)
        }.getOrNull()
    }

    fun clearActiveProject() {
        runCatching { if (projectFile.exists()) projectFile.delete() }
    }

    fun defaultGlossary(): MutableList<GlossaryEntry> = mutableListOf(
        GlossaryEntry(UUID.randomUUID().toString(), "Health Potion", "Can İksiri"),
        GlossaryEntry(UUID.randomUUID().toString(), "Mana Potion", "Mana İksiri"),
        GlossaryEntry(UUID.randomUUID().toString(), "Save Game", "Oyunu Kaydet"),
        GlossaryEntry(UUID.randomUUID().toString(), "Load Game", "Oyunu Yükle"),
        GlossaryEntry(UUID.randomUUID().toString(), "Inventory", "Envanter"),
        GlossaryEntry(UUID.randomUUID().toString(), "Quest Log", "Görev Günlüğü")
    )
}

package com.oyunyama.patcher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.oyunyama.patcher.R
import com.oyunyama.patcher.core.ConsoleAdaptOptions
import com.oyunyama.patcher.core.ConsoleAdapter
import com.oyunyama.patcher.core.ConsoleLineEnding
import com.oyunyama.patcher.core.DualSenseStyle
import com.oyunyama.patcher.core.ExportEncoding
import com.oyunyama.patcher.core.PlaceholderProtector
import com.oyunyama.patcher.core.ProjectStorage
import com.oyunyama.patcher.core.SampleGameFiles
import com.oyunyama.patcher.databinding.ActivityMainBinding
import com.oyunyama.patcher.databinding.DialogAddGlossaryBinding
import com.oyunyama.patcher.databinding.DialogEditEntryBinding
import com.oyunyama.patcher.databinding.DialogPs5AdaptBinding
import com.oyunyama.patcher.model.EntryStatus
import com.oyunyama.patcher.model.GlossaryEntry
import com.oyunyama.patcher.model.LanguageFile
import com.oyunyama.patcher.model.TranslationEngineType
import com.oyunyama.patcher.model.TranslationEntry
import com.oyunyama.patcher.model.TranslationSettings
import com.oyunyama.patcher.parser.LanguageFileCodec
import com.oyunyama.patcher.translator.SafeTranslationPipeline
import com.oyunyama.patcher.translator.TranslatorFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var storage: ProjectStorage
    private lateinit var settings: TranslationSettings
    private lateinit var glossary: MutableList<GlossaryEntry>
    private var activeFile: LanguageFile? = null
    private var translationJob: Job? = null

    private lateinit var entryAdapter: EntryAdapter
    private lateinit var glossaryAdapter: GlossaryAdapter

    private enum class FilterMode { ALL, UNTRANSLATED, TRANSLATED, PLACEHOLDERS, ERROR }
    private var filterMode = FilterMode.ALL
    private var searchQuery = ""
    private var selectedEngineInForm: TranslationEngineType = TranslationEngineType.GOOGLE_FREE
    private var pendingExportEncoding: ExportEncoding? = null
    private var pendingExportLineEnding: ConsoleLineEnding? = null

    private val openFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) loadFromUri(uri)
    }

    private val createFileLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) exportToUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        storage = ProjectStorage(this)
        settings = storage.loadSettings()
        glossary = storage.loadGlossary()
        activeFile = storage.loadActiveProject()

        setupNavigation()
        setupTranslateTab()
        setupGlossaryTab()
        setupSettingsTab()

        refreshHeaderBadge()
        renderProjectState()
        glossaryAdapter.submitList(glossary.toList())
    }

    private fun setupNavigation() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            binding.panelTranslate.visibility = if (item.itemId == R.id.nav_translate) View.VISIBLE else View.GONE
            binding.panelGlossary.visibility = if (item.itemId == R.id.nav_glossary) View.VISIBLE else View.GONE
            binding.panelSettings.visibility = if (item.itemId == R.id.nav_settings) View.VISIBLE else View.GONE
            true
        }
    }

    private fun setupTranslateTab() {
        entryAdapter = EntryAdapter { entry -> showEditEntryDialog(entry) }
        binding.rvEntries.layoutManager = LinearLayoutManager(this)
        binding.rvEntries.adapter = entryAdapter

        binding.btnOpenFileTop.setOnClickListener { openFileLauncher.launch(arrayOf("*/*")) }
        binding.btnPickEmpty.setOnClickListener { openFileLauncher.launch(arrayOf("*/*")) }
        binding.btnSampleJson.setOnClickListener {
            loadRawContent(SampleGameFiles.SAMPLE_JSON_NAME, SampleGameFiles.SAMPLE_JSON_CONTENT)
        }
        binding.btnSampleSrt.setOnClickListener {
            loadRawContent(SampleGameFiles.SAMPLE_SRT_NAME, SampleGameFiles.SAMPLE_SRT_CONTENT)
        }

        binding.btnTranslateAll.setOnClickListener {
            if (translationJob?.isActive == true) {
                translationJob?.cancel()
            } else {
                startBatchTranslation()
            }
        }

        binding.btnExport.setOnClickListener {
            val file = activeFile
            if (file == null) {
                toast("Önce bir dil dosyası yükleyin.")
                return@setOnClickListener
            }
            pendingExportEncoding = null
            pendingExportLineEnding = null
            val suggested = LanguageFileCodec.suggestedOutputName(file.fileName, settings.targetLang)
            createFileLauncher.launch(suggested)
        }

        binding.btnShare.setOnClickListener { shareExportedFile() }
        binding.btnPs5Adapt.setOnClickListener { showPs5AdaptDialog() }

        binding.etSearch.doAfterTextChanged { text ->
            searchQuery = text?.toString()?.trim().orEmpty()
            applyFilter()
        }

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            filterMode = when (checkedIds.firstOrNull()) {
                R.id.chipUntranslated -> FilterMode.UNTRANSLATED
                R.id.chipTranslated -> FilterMode.TRANSLATED
                R.id.chipPlaceholders -> FilterMode.PLACEHOLDERS
                R.id.chipError -> FilterMode.ERROR
                else -> FilterMode.ALL
            }
            applyFilter()
        }
    }

    private fun setupGlossaryTab() {
        glossaryAdapter = GlossaryAdapter(
            onEdit = { entry -> showGlossaryDialog(entry) },
            onDelete = { entry ->
                glossary.removeAll { it.id == entry.id }
                storage.saveGlossary(glossary)
                glossaryAdapter.submitList(glossary.toList())
                toast("Terim silindi.")
            }
        )
        binding.rvGlossary.layoutManager = LinearLayoutManager(this)
        binding.rvGlossary.adapter = glossaryAdapter
        binding.btnAddGlossary.setOnClickListener { showGlossaryDialog(null) }
    }

    private fun setupSettingsTab() {
        val engineLabels = TranslationEngineType.entries.map { it.displayName }
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, engineLabels)
        binding.actEngine.setAdapter(adapter)

        selectedEngineInForm = settings.engineType
        binding.etSourceLang.setText(settings.sourceLang)
        binding.etTargetLang.setText(settings.targetLang)
        binding.actEngine.setText(settings.engineType.displayName, false)
        binding.etApiKey.setText(settings.apiKey)
        binding.etBaseUrl.setText(settings.apiBaseUrl)
        binding.etModelName.setText(
            if (settings.engineType == TranslationEngineType.OPENAI_COMPATIBLE) {
                settings.openAiModelName
            } else {
                settings.modelName
            }
        )
        binding.etGameContext.setText(settings.gameContextPrompt)
        binding.switchProtectPlaceholders.isChecked = settings.protectPlaceholders
        binding.switchApplyGlossary.isChecked = settings.applyGlossary
        binding.etBatchSize.setText(settings.batchSize.toString())
        binding.etDelayMs.setText(settings.delayMs.toString())

        updateEngineUiFields(selectedEngineInForm)

        binding.actEngine.setOnItemClickListener { _, _, position, _ ->
            val picked = TranslationEngineType.entries[position]
            selectedEngineInForm = picked
            if (picked == TranslationEngineType.OPENAI_COMPATIBLE) {
                binding.etModelName.setText(settings.openAiModelName)
            } else if (picked == TranslationEngineType.GEMINI) {
                binding.etModelName.setText(settings.modelName)
            }
            updateEngineUiFields(picked)
        }

        binding.btnSaveSettings.setOnClickListener {
            val src = binding.etSourceLang.text?.toString()?.trim().orEmpty().ifEmpty { "en" }
            val dst = binding.etTargetLang.text?.toString()?.trim().orEmpty().ifEmpty { "tr" }
            val batch = binding.etBatchSize.text?.toString()?.toIntOrNull()?.coerceIn(1, 30) ?: 8
            val delayMs = binding.etDelayMs.text?.toString()?.toLongOrNull()?.coerceIn(0L, 5000L) ?: 250L
            val modelInput = binding.etModelName.text?.toString()?.trim().orEmpty()

            settings = settings.copy(
                sourceLang = src,
                targetLang = dst,
                engineType = selectedEngineInForm,
                apiKey = binding.etApiKey.text?.toString()?.trim().orEmpty(),
                apiBaseUrl = binding.etBaseUrl.text?.toString()?.trim().orEmpty().ifEmpty { "https://api.openai.com/v1" },
                modelName = if (selectedEngineInForm == TranslationEngineType.GEMINI && modelInput.isNotEmpty()) modelInput else settings.modelName,
                openAiModelName = if (selectedEngineInForm == TranslationEngineType.OPENAI_COMPATIBLE && modelInput.isNotEmpty()) modelInput else settings.openAiModelName,
                protectPlaceholders = binding.switchProtectPlaceholders.isChecked,
                applyGlossary = binding.switchApplyGlossary.isChecked,
                batchSize = batch,
                delayMs = delayMs,
                gameContextPrompt = binding.etGameContext.text?.toString()?.trim().orEmpty()
            )
            storage.saveSettings(settings)
            refreshHeaderBadge()
            toast("Ayarlar kaydedildi.")
        }

        binding.btnClearProject.setOnClickListener {
            translationJob?.cancel()
            activeFile = null
            storage.clearActiveProject()
            renderProjectState()
            toast("Yüklü proje temizlendi.")
        }
    }

    private fun updateEngineUiFields(type: TranslationEngineType) {
        binding.tvEngineHint.text = type.subtitle
        binding.apiConfigGroup.visibility = if (type.requiresApiKey) View.VISIBLE else View.GONE
        binding.tilBaseUrl.visibility = if (type == TranslationEngineType.OPENAI_COMPATIBLE) View.VISIBLE else View.GONE
        binding.tilModelName.visibility = if (
            type == TranslationEngineType.GEMINI || type == TranslationEngineType.OPENAI_COMPATIBLE
        ) View.VISIBLE else View.GONE
    }

    private fun refreshHeaderBadge() {
        binding.tvEngineBadge.text =
            "${settings.engineType.displayName} · ${settings.sourceLang.uppercase()} → ${settings.targetLang.uppercase()}"
    }

    private fun loadFromUri(uri: Uri) {
        lifecycleScope.launch {
            try {
                val (fileName, content) = withContext(Dispatchers.IO) {
                    val name = queryDisplayName(uri) ?: "dil_dosyasi.txt"
                    val text = contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IllegalStateException("Dosya okunamadı.")
                    name to text
                }
                loadRawContent(fileName, content)
            } catch (e: Exception) {
                toast("Dosya açılırken hata: ${e.message}")
            }
        }
    }

    private fun loadRawContent(fileName: String, content: String) {
        try {
            translationJob?.cancel()
            val parsed = LanguageFileCodec.parse(fileName, content)
            if (parsed.entries.isEmpty()) {
                toast("Bu dosyada çevrilebilir metin bulunamadı.")
                return
            }
            activeFile = parsed
            storage.saveActiveProject(parsed)
            filterMode = FilterMode.ALL
            binding.chipAll.isChecked = true
            binding.etSearch.setText("")
            renderProjectState()
            toast("${parsed.totalCount} satır yüklendi (${parsed.format.displayName}).")
        } catch (e: Exception) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Dosya Çözümlenemedi")
                .setMessage("Seçilen dosya geçerli bir dil dosyası olarak okunamadı:\n${e.message}")
                .setPositiveButton("Tamam", null)
                .show()
        }
    }

    private fun renderProjectState() {
        val file = activeFile
        if (file == null) {
            binding.tvFileName.text = "Henüz dosya yüklenmedi"
            binding.tvFormatBadge.text = "JSON / SRT / CSV"
            binding.tvStats.text = "Başlamak için bir oyun dil dosyası seçin veya örnek dosya yükleyin."
            binding.progressBar.progress = 0
            binding.emptyState.visibility = View.VISIBLE
            binding.listContainer.visibility = View.GONE
            binding.btnTranslateAll.isEnabled = false
            binding.btnExport.isEnabled = false
            binding.btnShare.isEnabled = false
            binding.btnPs5Adapt.isEnabled = false
            return
        }

        binding.emptyState.visibility = View.GONE
        binding.listContainer.visibility = View.VISIBLE
        binding.btnTranslateAll.isEnabled = true
        binding.btnExport.isEnabled = true
        binding.btnShare.isEnabled = true
        binding.btnPs5Adapt.isEnabled = true

        binding.tvFileName.text = file.fileName
        binding.tvFormatBadge.text = file.format.displayName
        val pct = file.progressPercent
        binding.progressBar.progress = pct
        binding.tvStats.text = buildString {
            append("${file.completedCount}/${file.totalCount} çevrildi (%$pct)")
            if (file.errorCount > 0) append(" · ${file.errorCount} hata")
        }
        applyFilter()
    }

    private fun applyFilter() {
        val file = activeFile ?: return
        val q = searchQuery.lowercase()
        val filtered = file.entries.filter { entry ->
            val matchesMode = when (filterMode) {
                FilterMode.ALL -> true
                FilterMode.UNTRANSLATED -> entry.status == EntryStatus.UNTRANSLATED
                FilterMode.TRANSLATED -> entry.status == EntryStatus.TRANSLATED || entry.status == EntryStatus.EDITED
                FilterMode.PLACEHOLDERS -> PlaceholderProtector.hasPlaceholders(entry.source)
                FilterMode.ERROR -> entry.status == EntryStatus.ERROR
            }
            if (!matchesMode) return@filter false
            if (q.isEmpty()) return@filter true
            entry.keyLabel.lowercase().contains(q) ||
                entry.source.lowercase().contains(q) ||
                entry.translated.lowercase().contains(q)
        }
        entryAdapter.submitList(filtered)
    }

    private fun startBatchTranslation() {
        val file = activeFile ?: return
        val pending = file.entries.filter {
            it.status == EntryStatus.UNTRANSLATED || it.status == EntryStatus.ERROR
        }
        if (pending.isEmpty()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Tüm Satırlar Çevrilmiş")
                .setMessage("Çevrilmemiş satır kalmadı. Yine de tüm dosyayı baştan çevirmek ister misiniz?")
                .setPositiveButton("Baştan Çevir") { _, _ ->
                    file.entries.forEach {
                        it.status = EntryStatus.UNTRANSLATED
                        it.lastError = null
                    }
                    renderProjectState()
                    startBatchTranslation()
                }
                .setNegativeButton("İptal", null)
                .show()
            return
        }

        val engine = TranslatorFactory.create(settings.engineType)
        val chunkSize = if (engine.supportsNativeBatch) settings.batchSize.coerceIn(1, 30) else 1

        binding.btnTranslateAll.text = "Durdur"
        binding.tvProgressStatus.visibility = View.VISIBLE
        binding.tvProgressStatus.text = "Çeviri başlatılıyor... (${pending.size} satır)"

        translationJob = lifecycleScope.launch {
            var processed = 0
            var successCount = 0
            var failCount = 0
            try {
                val chunks = pending.chunked(chunkSize)
                for (chunk in chunks) {
                    binding.tvProgressStatus.text =
                        "Çevriliyor: $processed / ${pending.size} · ${settings.engineType.displayName}"
                    try {
                        val results = SafeTranslationPipeline.translateTexts(
                            engine = engine,
                            sources = chunk.map { it.source },
                            settings = settings,
                            glossary = glossary
                        )
                        chunk.forEachIndexed { idx, entry ->
                            entry.translated = results.getOrElse(idx) { entry.source }
                            entry.status = EntryStatus.TRANSLATED
                            entry.lastError = null
                            successCount++
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        chunk.forEach { entry ->
                            entry.status = EntryStatus.ERROR
                            entry.lastError = e.message ?: "Çeviri başarısız"
                            failCount++
                        }
                        if (e.message?.contains("anahtarı") == true || e.message?.contains("401") == true) {
                            toast(e.message ?: "API anahtarı hatası")
                            break
                        }
                    }
                    processed += chunk.size
                    storage.saveActiveProject(file)
                    renderProjectState()
                    if (settings.delayMs > 0L && processed < pending.size) {
                        delay(settings.delayMs)
                    }
                }
                toast("Tamamlandı: $successCount başarılı" + if (failCount > 0) ", $failCount hatalı." else ".")
            } catch (_: CancellationException) {
                storage.saveActiveProject(file)
                toast("Çeviri durduruldu. İlerleme kaydedildi.")
            } finally {
                binding.btnTranslateAll.text = "Tümünü Çevir"
                binding.tvProgressStatus.visibility = View.GONE
                renderProjectState()
            }
        }
    }

    private fun showEditEntryDialog(entry: TranslationEntry) {
        val dialogBinding = DialogEditEntryBinding.inflate(layoutInflater)
        dialogBinding.tvDialogKey.text = buildString {
            append(entry.keyLabel)
            if (entry.meta.isNotBlank()) append("  ·  ${entry.meta}")
        }
        dialogBinding.tvDialogSource.text = entry.source
        dialogBinding.etDialogTarget.setText(entry.translated)

        val placeholders = PlaceholderProtector.extractPlaceholders(entry.source)
        if (placeholders.isNotEmpty()) {
            dialogBinding.tvDialogPlaceholders.visibility = View.VISIBLE
            dialogBinding.tvDialogPlaceholders.text =
                "Korunacak kodlar: ${placeholders.distinct().joinToString("  ")}"
        }

        dialogBinding.btnDialogCopy.setOnClickListener {
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("source", entry.source))
            toast("Orijinal metin kopyalandı.")
        }

        dialogBinding.btnDialogRetranslate.setOnClickListener {
            dialogBinding.btnDialogRetranslate.isEnabled = false
            dialogBinding.btnDialogRetranslate.text = "Çevriliyor..."
            lifecycleScope.launch {
                try {
                    val engine = TranslatorFactory.create(settings.engineType)
                    val res = SafeTranslationPipeline.translateTexts(
                        engine = engine,
                        sources = listOf(entry.source),
                        settings = settings,
                        glossary = glossary
                    )
                    dialogBinding.etDialogTarget.setText(res.firstOrNull().orEmpty())
                } catch (e: Exception) {
                    toast("Çeviri hatası: ${e.message}")
                } finally {
                    dialogBinding.btnDialogRetranslate.isEnabled = true
                    dialogBinding.btnDialogRetranslate.text = "Yeniden Çevir"
                }
            }
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Satırı Düzenle")
            .setView(dialogBinding.root)
            .setPositiveButton("Kaydet") { _, _ ->
                val newText = dialogBinding.etDialogTarget.text?.toString().orEmpty()
                entry.translated = newText
                entry.status = if (newText.isNotBlank()) EntryStatus.EDITED else EntryStatus.UNTRANSLATED
                entry.lastError = null
                activeFile?.let { storage.saveActiveProject(it) }
                renderProjectState()
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun showGlossaryDialog(existing: GlossaryEntry?) {
        val db = DialogAddGlossaryBinding.inflate(layoutInflater)
        if (existing != null) {
            db.etGlossarySrc.setText(existing.sourceTerm)
            db.etGlossaryDst.setText(existing.targetTerm)
            db.switchGlossaryCase.isChecked = existing.caseSensitive
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) "Yeni Terim Ekle" else "Terimi Düzenle")
            .setView(db.root)
            .setPositiveButton("Kaydet") { _, _ ->
                val src = db.etGlossarySrc.text?.toString()?.trim().orEmpty()
                val dst = db.etGlossaryDst.text?.toString()?.trim().orEmpty()
                if (src.isEmpty() || dst.isEmpty()) {
                    toast("Hem orijinal hem Türkçe terimi girin.")
                    return@setPositiveButton
                }
                val item = GlossaryEntry(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    sourceTerm = src,
                    targetTerm = dst,
                    caseSensitive = db.switchGlossaryCase.isChecked
                )
                if (existing != null) {
                    val idx = glossary.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) glossary[idx] = item
                } else {
                    glossary.add(0, item)
                }
                storage.saveGlossary(glossary)
                glossaryAdapter.submitList(glossary.toList())
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun showPs5AdaptDialog() {
        val file = activeFile
        if (file == null) {
            toast("Önce bir dil dosyası yükleyin.")
            return
        }
        val db = DialogPs5AdaptBinding.inflate(layoutInflater)

        val keyStyles = DualSenseStyle.entries
        db.actKeyStyle.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, keyStyles.map { it.displayName }))
        db.actKeyStyle.setText(keyStyles.first().displayName, false)
        var pickedStyle = DualSenseStyle.SYMBOLS
        db.actKeyStyle.setOnItemClickListener { _, _, pos, _ -> pickedStyle = keyStyles[pos] }

        val encodings = ExportEncoding.entries
        db.actEncoding.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, encodings.map { it.displayName }))
        db.actEncoding.setText(ExportEncoding.UTF8.displayName, false)
        var pickedEncoding = ExportEncoding.UTF8
        db.actEncoding.setOnItemClickListener { _, _, pos, _ -> pickedEncoding = encodings[pos] }

        val endings = ConsoleLineEnding.entries
        db.actLineEnding.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, endings.map { it.displayName }))
        db.actLineEnding.setText(ConsoleLineEnding.LF.displayName, false)
        var pickedEnding = ConsoleLineEnding.LF
        db.actLineEnding.setOnItemClickListener { _, _, pos, _ -> pickedEnding = endings[pos] }

        MaterialAlertDialogBuilder(this)
            .setTitle("PS5 / Konsol Uyarlama")
            .setView(db.root)
            .setPositiveButton("Uyarla ve Raporla") { _, _ ->
                val maxLen = db.etMaxLineLen.text?.toString()?.toIntOrNull()?.coerceIn(20, 120) ?: 42
                val options = ConsoleAdaptOptions(
                    convertKeyPrompts = db.switchConvertKeys.isChecked,
                    keyStyle = pickedStyle,
                    wrapLongLines = db.switchWrapLines.isChecked,
                    maxLineLength = maxLen,
                    asciiFallbackForTurkish = db.switchAsciiFallback.isChecked,
                    exportEncoding = pickedEncoding,
                    lineEnding = pickedEnding
                )
                val report = ConsoleAdapter.adapt(file, options)
                storage.saveActiveProject(file)
                renderProjectState()

                MaterialAlertDialogBuilder(this)
                    .setTitle("PS5 / Konsol Uyumluluk Raporu")
                    .setMessage(report.toSummaryText())
                    .setPositiveButton("PS5 Uyumlu Kaydet") { _, _ ->
                        pendingExportEncoding = options.exportEncoding
                        pendingExportLineEnding = options.lineEnding
                        val suggested = ConsoleAdapter.suggestedConsoleOutputName(file.fileName, settings.targetLang)
                        createFileLauncher.launch(suggested)
                    }
                    .setNegativeButton("Kapat", null)
                    .show()
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun exportToUri(uri: Uri) {
        val file = activeFile ?: return
        val encoding = pendingExportEncoding
        val lineEnding = pendingExportLineEnding
        pendingExportEncoding = null
        pendingExportLineEnding = null
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val rawSerialized = LanguageFileCodec.serialize(file)
                    val finalText = if (lineEnding != null) {
                        ConsoleAdapter.applyLineEnding(rawSerialized, lineEnding)
                    } else rawSerialized
                    val bytes = if (encoding != null) {
                        ConsoleAdapter.encodeBytes(finalText, encoding)
                    } else {
                        finalText.toByteArray(Charsets.UTF_8)
                    }
                    contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(bytes)
                        stream.flush()
                    } ?: throw IllegalStateException("Çıktı dosyası açılamadı.")
                }
                toast(
                    if (encoding != null) "PS5 uyumlu dosya kaydedildi (${encoding.displayName})!"
                    else "Yama dosyası başarıyla kaydedildi!"
                )
            } catch (e: Exception) {
                toast("Kaydetme hatası: ${e.message}")
            }
        }
    }

    private fun shareExportedFile() {
        val file = activeFile ?: return
        lifecycleScope.launch {
            try {
                val outName = LanguageFileCodec.suggestedOutputName(file.fileName, settings.targetLang)
                val sharedFile = withContext(Dispatchers.IO) {
                    val dir = File(cacheDir, "exports").apply { mkdirs() }
                    val target = File(dir, outName)
                    target.writeText(LanguageFileCodec.serialize(file), Charsets.UTF_8)
                    target
                }
                val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", sharedFile)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = file.format.mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intent, "Yama Dosyasını Paylaş"))
            } catch (e: Exception) {
                toast("Paylaşım hatası: ${e.message}")
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}

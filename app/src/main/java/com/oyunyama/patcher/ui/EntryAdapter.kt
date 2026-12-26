package com.oyunyama.patcher.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.oyunyama.patcher.R
import com.oyunyama.patcher.core.PlaceholderProtector
import com.oyunyama.patcher.databinding.ItemEntryBinding
import com.oyunyama.patcher.model.EntryStatus
import com.oyunyama.patcher.model.TranslationEntry

class EntryAdapter(
    private val onClick: (TranslationEntry) -> Unit
) : RecyclerView.Adapter<EntryAdapter.ViewHolder>() {

    private var items: List<TranslationEntry> = emptyList()

    fun submitList(newItems: List<TranslationEntry>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemEntryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val b: ItemEntryBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(entry: TranslationEntry) {
            val ctx = b.root.context
            b.tvKey.text = entry.keyLabel
            if (entry.meta.isNotBlank()) {
                b.tvMeta.visibility = View.VISIBLE
                b.tvMeta.text = entry.meta
            } else {
                b.tvMeta.visibility = View.GONE
            }

            b.tvSource.text = entry.source
            if (entry.translated.isNotBlank()) {
                b.tvTarget.text = entry.translated
                b.tvTarget.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
            } else {
                b.tvTarget.text = "— Çeviri bekleniyor —"
                b.tvTarget.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
            }

            val hasTags = PlaceholderProtector.hasPlaceholders(entry.source)
            b.tvTagBadge.visibility = if (hasTags) View.VISIBLE else View.GONE

            val (statusLabel, fgRes, bgRes) = when (entry.status) {
                EntryStatus.TRANSLATED -> Triple("Çevrildi", R.color.status_done, R.color.status_done_bg)
                EntryStatus.EDITED -> Triple("Düzenlendi", R.color.status_edited, R.color.status_edited_bg)
                EntryStatus.ERROR -> Triple("Hata", R.color.status_error, R.color.status_error_bg)
                EntryStatus.SKIPPED -> Triple("Atlandı", R.color.tag_amber, R.color.tag_amber_bg)
                EntryStatus.UNTRANSLATED -> Triple("Bekliyor", R.color.status_pending, R.color.status_pending_bg)
            }
            b.tvStatus.text = statusLabel
            b.tvStatus.setTextColor(ContextCompat.getColor(ctx, fgRes))
            b.tvStatus.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, bgRes))

            val missingTags = if (entry.translated.isNotBlank()) {
                PlaceholderProtector.missingPlaceholders(entry.source, entry.translated)
            } else emptyList()

            when {
                entry.status == EntryStatus.ERROR && !entry.lastError.isNullOrBlank() -> {
                    b.tvError.visibility = View.VISIBLE
                    b.tvError.text = entry.lastError
                }
                missingTags.isNotEmpty() -> {
                    b.tvError.visibility = View.VISIBLE
                    b.tvError.text = "Eksik değişken/etiket: ${missingTags.joinToString(", ")}"
                }
                else -> {
                    b.tvError.visibility = View.GONE
                }
            }

            b.root.setOnClickListener { onClick(entry) }
        }
    }
}

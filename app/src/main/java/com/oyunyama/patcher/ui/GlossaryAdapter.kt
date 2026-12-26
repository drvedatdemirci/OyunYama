package com.oyunyama.patcher.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.oyunyama.patcher.databinding.ItemGlossaryBinding
import com.oyunyama.patcher.model.GlossaryEntry

class GlossaryAdapter(
    private val onEdit: (GlossaryEntry) -> Unit,
    private val onDelete: (GlossaryEntry) -> Unit
) : RecyclerView.Adapter<GlossaryAdapter.ViewHolder>() {

    private var items: List<GlossaryEntry> = emptyList()

    fun submitList(newItems: List<GlossaryEntry>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemGlossaryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(private val b: ItemGlossaryBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(entry: GlossaryEntry) {
            val caseLabel = if (entry.caseSensitive) " (harf duyarlı)" else ""
            b.tvGlossarySource.text = "${entry.sourceTerm}$caseLabel"
            b.tvGlossaryTarget.text = "→ ${entry.targetTerm}"
            b.root.setOnClickListener { onEdit(entry) }
            b.btnDeleteGlossary.setOnClickListener { onDelete(entry) }
        }
    }
}

package com.faroapp.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.faroapp.databinding.ItemSearchResultBinding
import com.faroapp.db.PersonRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SearchResultsAdapter : ListAdapter<PersonRecord, SearchResultsAdapter.ViewHolder>(
    PersonRecordDiffCallback()
) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSearchResultBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(private val binding: ItemSearchResultBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(record: PersonRecord) {
            val context = binding.root.context
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

            binding.apply {
                nameText.text = record.name
                zoneText.text = "Zona: ${record.zone}"
                timeText.text = sdf.format(Date(record.timestamp))

                if (record.note.isNotEmpty()) {
                    noteText.text = record.note
                    noteText.visibility = android.view.View.VISIBLE
                } else {
                    noteText.visibility = android.view.View.GONE
                }

                // Status styling
                val statusText = when (record.type) {
                    "A_SALVO" -> "A Salvo"
                    "HERIDO" -> "Herido"
                    "ATRAPADO" -> "Atrapado"
                    "BUSQUEDA" -> "Búsqueda"
                    else -> record.type
                }
                statusBadge.text = statusText

                val statusColor = when (record.type) {
                    "A_SALVO" -> context.getColor(com.faroapp.R.color.status_safe)
                    "HERIDO" -> context.getColor(com.faroapp.R.color.status_injured)
                    "ATRAPADO" -> context.getColor(com.faroapp.R.color.status_trapped)
                    "BUSQUEDA" -> context.getColor(com.faroapp.R.color.status_search)
                    else -> context.getColor(com.faroapp.R.color.text_secondary)
                }
                statusBadge.setTextColor(statusColor)

                // Action buttons
                copyButton.setOnClickListener {
                    // Copy zone coordinates or public key
                }
                replyButton.setOnClickListener {
                    // Send reply
                }

                hopCount.text = "Saltos: ${record.hopCount}"
            }
        }
    }
}

// PersonRecordDiffCallback is defined in ActivityTimelineAdapter.kt

package com.faroapp.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.faroapp.databinding.ItemActivityBinding
import com.faroapp.db.PersonRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ActivityTimelineAdapter : ListAdapter<PersonRecord, ActivityTimelineAdapter.ViewHolder>(
    PersonRecordDiffCallback()
) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemActivityBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(private val binding: ItemActivityBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(record: PersonRecord) {
            val context = binding.root.context
            val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

            binding.apply {
                nameText.text = record.name
                zoneText.text = "Zona: ${record.zone}"
                timeText.text = sdf.format(Date(record.timestamp))

                // Status badge color
                val statusColor = when (record.type) {
                    "A_SALVO" -> context.getColor(com.faroapp.R.color.status_safe)
                    "HERIDO" -> context.getColor(com.faroapp.R.color.status_injured)
                    "ATRAPADO" -> context.getColor(com.faroapp.R.color.status_trapped)
                    "BUSQUEDA" -> context.getColor(com.faroapp.R.color.status_search)
                    else -> context.getColor(com.faroapp.R.color.text_secondary)
                }
                statusBadge.setBackgroundColor(statusColor)

                // Display status type in readable form
                val statusLabel = when (record.type) {
                    "A_SALVO" -> "A Salvo"
                    "HERIDO" -> "Herido"
                    "ATRAPADO" -> "Atrapado"
                    "BUSQUEDA" -> "Búsqueda"
                    else -> record.type
                }
                statusText.text = statusLabel
            }
        }
    }
}

class PersonRecordDiffCallback : DiffUtil.ItemCallback<PersonRecord>() {
    override fun areItemsTheSame(oldItem: PersonRecord, newItem: PersonRecord) =
        oldItem.hash == newItem.hash

    override fun areContentsTheSame(oldItem: PersonRecord, newItem: PersonRecord) =
        oldItem == newItem
}

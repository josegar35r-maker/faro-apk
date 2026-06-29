package com.faroapp.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.faroapp.databinding.ItemRefugeBinding

class RefugeAdapter : ListAdapter<Refuge, RefugeAdapter.ViewHolder>(
    RefugeDiffCallback()
) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRefugeBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(private val binding: ItemRefugeBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(refuge: Refuge) {
            binding.apply {
                refugeName.text = refuge.name
                refugeZone.text = refuge.zone

                // Distance
                refugeDistance.text = String.format("%.1f km", refuge.distance)

                // Capacity (only show for refuges)
                if (refuge.capacity > 0) {
                    refugeCapacity.text = "${refuge.capacity} personas"
                    refugeCapacity.visibility = android.view.View.VISIBLE
                } else {
                    refugeCapacity.visibility = android.view.View.GONE
                }

                // Type badge
                val typeText = when (refuge.type) {
                    "refuge" -> "Refugio"
                    "hospital" -> "Hospital"
                    "water" -> "Agua"
                    else -> refuge.type
                }
                refugeType.text = typeText

                val typeColor = when (refuge.type) {
                    "refuge" -> itemView.context.getColor(com.faroapp.R.color.safe_teal)
                    "hospital" -> itemView.context.getColor(com.faroapp.R.color.alert_red)
                    "water" -> itemView.context.getColor(com.faroapp.R.color.beacon_amber)
                    else -> itemView.context.getColor(com.faroapp.R.color.text_secondary)
                }
                refugeType.setTextColor(typeColor)
            }
        }
    }
}

class RefugeDiffCallback : DiffUtil.ItemCallback<Refuge>() {
    override fun areItemsTheSame(oldItem: Refuge, newItem: Refuge) =
        oldItem.name == newItem.name

    override fun areContentsTheSame(oldItem: Refuge, newItem: Refuge) =
        oldItem == newItem
}

package com.pusacoffee.pusatrack.ui.inventory

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.StockMovement
import com.pusacoffee.pusatrack.databinding.ItemStockMovementBinding
import java.util.Locale

class StockMovementAdapter(
    private var usageUnit: String = ""
) : ListAdapter<StockMovement, StockMovementAdapter.ViewHolder>(DiffCallback) {

    fun updateUnit(unit: String) {
        usageUnit = unit.trim()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemStockMovementBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemStockMovementBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: StockMovement) {
            val ctx = binding.root.context
            val safeTypeLabel = item.movementType?.displayLabel?.takeIf { it.isNotBlank() }
                ?: item.movementType?.name
                ?: "Penyesuaian Stok"
            val safeReference = item.referenceLabel?.takeIf { it.isNotBlank() }
                ?: item.description?.takeIf { it.isNotBlank() }
                ?: "-"
            val safeDateTime = item.dateTimeLabel?.takeIf { it.isNotBlank() } ?: "-"
            val safeUser = item.userName?.takeIf { it.isNotBlank() } ?: "Sistem"
            val unitLabel = usageUnit.trim()

            binding.tvMovementTitle.text = "$safeTypeLabel · $safeReference"
            binding.tvMovementMeta.text = "$safeDateTime · $safeUser"

            val typeKey = item.movementType?.name?.uppercase(Locale.US).orEmpty()
            val labelKey = safeTypeLabel.uppercase(Locale.US)
            val isOutgoingByType = listOf(
                "OUT", "SALE", "USAGE", "DEDUCT", "USED", "CONSUME", "PENJUALAN", "PEMAKAIAN", "KELUAR"
            ).any { key -> typeKey.contains(key) || labelKey.contains(key) }

            val isDecreasedByStock = item.stockAfter < item.stockBefore
            val isPositive = when {
                item.quantity < 0.0 -> false
                isOutgoingByType -> false
                isDecreasedByStock && item.quantity > 0.0 -> false
                else -> true
            }

            val sign = if (isPositive) "+" else "-"
            val absQty = kotlin.math.abs(item.quantity)

            binding.tvDeltaQty.text = if (unitLabel.isNotBlank()) {
                "$sign${Ingredient.formatNumber(absQty)} $unitLabel"
            } else {
                "$sign${Ingredient.formatNumber(absQty)}"
            }
            binding.tvDeltaQty.setTextColor(
                ContextCompat.getColor(
                    ctx,
                    if (isPositive) R.color.primary_forest else R.color.tertiary_berry
                )
            )
            binding.tvStockAfter.text = if (unitLabel.isNotBlank()) {
                "Stok: ${Ingredient.formatNumber(item.stockAfter)} $unitLabel"
            } else {
                "Stok: ${Ingredient.formatNumber(item.stockAfter)}"
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<StockMovement>() {
        override fun areItemsTheSame(oldItem: StockMovement, newItem: StockMovement): Boolean =
            oldItem.movementId == newItem.movementId

        override fun areContentsTheSame(oldItem: StockMovement, newItem: StockMovement): Boolean =
            oldItem == newItem
    }
}
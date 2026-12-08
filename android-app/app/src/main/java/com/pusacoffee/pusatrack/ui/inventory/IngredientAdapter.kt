package com.pusacoffee.pusatrack.ui.inventory

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.IngredientCategory
import com.pusacoffee.pusatrack.data.model.StockStatus
import com.pusacoffee.pusatrack.databinding.ItemIngredientBinding
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.ImageLoader

class IngredientAdapter(
    private val onItemClick: (Ingredient) -> Unit
) : ListAdapter<Ingredient, IngredientAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemIngredientBinding.inflate(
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
        private val binding: ItemIngredientBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: Ingredient) {
            val ctx = binding.root.context
            binding.tvInitial.text = buildInitials(item.ingredientName)
            ImageLoader.loadPhoto(
                imageView = binding.ivIngredientPhoto,
                rawPath = item.imagePath,
                fallbackView = binding.cardInitialBadge
            )

            binding.tvIngredientName.text = item.ingredientName
            binding.tvStockPrimary.text = if (item.category == IngredientCategory.UNIT_ITEM) {
                "${item.formatCurrentStockUsage()} · ${item.formatPackageBreakdown()}"
            } else {
                "${item.formatCurrentStockUsage()} (${item.formatPackageBreakdown()})"
            }
            binding.tvProcurementLabel.text =
                "${item.procurementType.displayLabel} · ${CurrencyFormatter.format(item.packagePrice)}/${item.purchaseUnit} (${item.formatUnitCost()})"
            binding.tvMinStockLabel.text = item.formatMinimumLabel()
            binding.progressStock.progress = item.stockProgressPercent()

            when (item.stockStatus) {
                StockStatus.SAFE -> {
                    val strokeColor = ContextCompat.getColor(ctx, R.color.accent_latte_stroke)
                    binding.cardInitialBadge.setCardBackgroundColor(
                        ContextCompat.getColor(ctx, R.color.accent_latte_bg)
                    )
                    binding.cardInitialBadge.strokeColor = strokeColor
                    binding.ivIngredientPhoto.strokeColor = ColorStateList.valueOf(strokeColor)
                    binding.tvInitial.setTextColor(
                        ContextCompat.getColor(ctx, R.color.accent_latte_ink_deep)
                    )
                    binding.tvStatusChip.text = StockStatus.SAFE.label
                    binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_safe)
                    binding.tvStatusChip.setTextColor(
                        ContextCompat.getColor(ctx, R.color.accent_sage_ink)
                    )
                    binding.progressStock.progressTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.primary_forest)
                    )
                }

                StockStatus.LOW -> {
                    val strokeColor = ContextCompat.getColor(ctx, R.color.accent_honey_stroke)
                    binding.cardInitialBadge.setCardBackgroundColor(
                        ContextCompat.getColor(ctx, R.color.accent_honey_bg)
                    )
                    binding.cardInitialBadge.strokeColor = strokeColor
                    binding.ivIngredientPhoto.strokeColor = ColorStateList.valueOf(strokeColor)
                    binding.tvInitial.setTextColor(
                        ContextCompat.getColor(ctx, R.color.accent_honey_ink)
                    )
                    binding.tvStatusChip.text = StockStatus.LOW.label
                    binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_low)
                    binding.tvStatusChip.setTextColor(
                        ContextCompat.getColor(ctx, R.color.accent_honey_ink)
                    )
                    binding.progressStock.progressTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.secondary_caramel)
                    )
                }

                StockStatus.OUT -> {
                    val strokeColor = ContextCompat.getColor(ctx, R.color.accent_rose_stroke)
                    binding.cardInitialBadge.setCardBackgroundColor(
                        ContextCompat.getColor(ctx, R.color.accent_rose_bg)
                    )
                    binding.cardInitialBadge.strokeColor = strokeColor
                    binding.ivIngredientPhoto.strokeColor = ColorStateList.valueOf(strokeColor)
                    binding.tvInitial.setTextColor(
                        ContextCompat.getColor(ctx, R.color.accent_rose_ink)
                    )
                    binding.tvStatusChip.text = StockStatus.OUT.label
                    binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_out)
                    binding.tvStatusChip.setTextColor(
                        ContextCompat.getColor(ctx, R.color.accent_rose_ink)
                    )
                    binding.progressStock.progressTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.accent_rose_ink)
                    )
                }
            }

            binding.root.setOnClickListener { onItemClick(item) }
        }

        private fun buildInitials(name: String): String {
            val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                words.size >= 2 -> "${words[0][0]}${words[1][0]}".uppercase()
                words.size == 1 -> words[0].take(2).uppercase()
                else -> "BH"
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<Ingredient>() {
        override fun areItemsTheSame(oldItem: Ingredient, newItem: Ingredient): Boolean =
            oldItem.ingredientId == newItem.ingredientId

        override fun areContentsTheSame(oldItem: Ingredient, newItem: Ingredient): Boolean =
            oldItem == newItem
    }
}
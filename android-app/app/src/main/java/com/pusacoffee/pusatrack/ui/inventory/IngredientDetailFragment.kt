package com.pusacoffee.pusatrack.ui.inventory

import android.content.res.ColorStateList
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.IngredientCategory
import com.pusacoffee.pusatrack.data.model.ProcurementType
import com.pusacoffee.pusatrack.data.model.StockStatus
import com.pusacoffee.pusatrack.data.repository.InventoryRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentIngredientDetailBinding
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.ImageLoader
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class IngredientDetailFragment : Fragment() {

    private var _binding: FragmentIngredientDetailBinding? = null
    private val binding get() = _binding!!

    private var ingredientId: Int = -1
    private val movementAdapter = StockMovementAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisXTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentIngredientDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        RetrofitClient.getApiService(requireContext())
        ingredientId = arguments?.getInt("ingredientId", -1) ?: -1
        if (ingredientId <= 0) {
            findNavController().navigateUp()
            return
        }

        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        binding.rvMovements.layoutManager = LinearLayoutManager(requireContext())
        binding.rvMovements.adapter = movementAdapter

        binding.btnEditIngredient.setOnClickListener {
            findNavController().navigatePush(
                R.id.editIngredientFragment,
                bundleOf("ingredientId" to ingredientId)
            )
        }

        binding.btnDeleteIngredient.setOnClickListener {
            val currentIngredient = InventoryRepository.getIngredientById(ingredientId)
            val labelName = currentIngredient?.ingredientName ?: "bahan baku ini"

            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Hapus Bahan Baku")
                .setMessage("Yakin ingin menghapus \"$labelName\"?")
                .setNegativeButton("Batal", null)
                .setPositiveButton("Hapus") { _, _ ->
                    viewLifecycleOwner.lifecycleScope.launch {
                        binding.btnDeleteIngredient.isEnabled = false
                        try {
                            when (
                                val res = InventoryRepository.deleteIngredientFromApi(
                                    ingredientId = ingredientId,
                                    context = requireContext()
                                )
                            ) {
                                is RepoResult.Success -> {
                                    if (_binding != null && isAdded) {
                                        Toast.makeText(
                                            requireContext(),
                                            "Bahan baku berhasil dihapus",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        findNavController().navigateUp()
                                    }
                                }

                                is RepoResult.Error -> {
                                    if (_binding != null && isAdded) {
                                        Toast.makeText(
                                            requireContext(),
                                            res.message,
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        } finally {
                            _binding?.btnDeleteIngredient?.isEnabled = true
                        }
                    }
                }
                .show()
        }

        observeData()

        viewLifecycleOwner.lifecycleScope.launch {
            val ctx = context ?: return@launch
            InventoryRepository.fetchIngredientsFromApi(ctx)
            if (isAdded && _binding != null) {
                InventoryRepository.fetchIngredientMovementsFromApi(
                    ingredientId = ingredientId,
                    context = ctx
                )
            }
        }
    }

    private fun observeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    InventoryRepository.ingredients,
                    InventoryRepository.movements
                ) { ingredients, movements ->
                    val ingredient = ingredients.find { it.ingredientId == ingredientId }
                    val history = movements.filter { it.ingredientId == ingredientId }
                    ingredient to history
                }.collect { (ingredient, history) ->
                    if (!isAdded || _binding == null) return@collect
                    if (ingredient == null) {
                        if (InventoryRepository.getAllIngredients().isNotEmpty()) {
                            findNavController().navigateUp()
                        }
                        return@collect
                    }

                    try {
                        bindIngredient(ingredient)
                        movementAdapter.updateUnit(ingredient.usageUnit)
                        movementAdapter.submitList(history)
                        binding.tvEmptyMovements.isVisible = history.isEmpty()
                        binding.rvMovements.isVisible = history.isNotEmpty()
                    } catch (e: Exception) {
                        Log.e("IngredientDetailFrag", "Gagal bind detail bahan: ${e.message}", e)
                    }
                }
            }
        }
    }

    private fun bindIngredient(item: Ingredient) {
        val ctx = context ?: return
        val cleanPurchase = item.purchaseUnit.trim().ifEmpty { "kemasan" }
        val cleanUsage = item.usageUnit.trim().ifEmpty { "unit" }

        binding.tvIngredientInitial.text = buildInitials(item.ingredientName)
        ImageLoader.loadPhoto(
            imageView = binding.ivIngredientPhoto,
            rawPath = item.imagePath,
            fallbackView = binding.cardIngredientPhoto,
            enableCrossfade = true
        )

        binding.tvTitle.text = item.ingredientName
        binding.tvSubtitle.text =
            "1 $cleanPurchase = ${Ingredient.formatNumber(item.packageSize)} $cleanUsage · ${item.procurementType.displayLabel}"

        binding.tvStockUsage.text = item.formatCurrentStockUsage()
        binding.tvStockPackages.text = when (item.category) {
            IngredientCategory.UNIT_ITEM -> "Rincian: ${item.formatPackageBreakdown()}"
            else -> "Setara ${item.formatPackageBreakdown()}"
        }
        binding.progressStock.progress = item.stockProgressPercent()

        binding.tvPackagePrice.text =
            "${CurrencyFormatter.format(item.packagePrice)} / $cleanPurchase"
        binding.tvUnitCost.text =
            "${Ingredient.formatUnitCostValue(item.unitCostDecimal)} / $cleanUsage"

        binding.tvMinPackages.text =
            "${Ingredient.formatNumber(item.minimumStockPackages)} $cleanPurchase"
        binding.tvMinUsage.text =
            "= ${Ingredient.formatNumber(item.minimumStockUsage)} $cleanUsage"

        when (item.stockStatus) {
            StockStatus.SAFE -> {
                val strokeColor = ContextCompat.getColor(ctx, R.color.accent_latte_stroke)
                binding.cardIngredientPhoto.setCardBackgroundColor(
                    ContextCompat.getColor(ctx, R.color.accent_latte_bg)
                )
                binding.cardIngredientPhoto.strokeColor = strokeColor
                binding.ivIngredientPhoto.strokeColor = ColorStateList.valueOf(strokeColor)
                binding.tvIngredientInitial.setTextColor(
                    ContextCompat.getColor(ctx, R.color.accent_latte_ink_deep)
                )
                binding.tvStatusChip.text = StockStatus.SAFE.label
                binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_safe)
                binding.tvStatusChip.setTextColor(ContextCompat.getColor(ctx, R.color.accent_sage_ink))
                binding.progressStock.progressTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.primary_forest)
                )
            }

            StockStatus.LOW -> {
                val strokeColor = ContextCompat.getColor(ctx, R.color.accent_honey_stroke)
                binding.cardIngredientPhoto.setCardBackgroundColor(
                    ContextCompat.getColor(ctx, R.color.accent_honey_bg)
                )
                binding.cardIngredientPhoto.strokeColor = strokeColor
                binding.ivIngredientPhoto.strokeColor = ColorStateList.valueOf(strokeColor)
                binding.tvIngredientInitial.setTextColor(
                    ContextCompat.getColor(ctx, R.color.accent_honey_ink)
                )
                binding.tvStatusChip.text = StockStatus.LOW.label
                binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_low)
                binding.tvStatusChip.setTextColor(ContextCompat.getColor(ctx, R.color.accent_honey_ink))
                binding.progressStock.progressTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.secondary_caramel)
                )
            }

            StockStatus.OUT -> {
                val strokeColor = ContextCompat.getColor(ctx, R.color.accent_rose_stroke)
                binding.cardIngredientPhoto.setCardBackgroundColor(
                    ContextCompat.getColor(ctx, R.color.accent_rose_bg)
                )
                binding.cardIngredientPhoto.strokeColor = strokeColor
                binding.ivIngredientPhoto.strokeColor = ColorStateList.valueOf(strokeColor)
                binding.tvIngredientInitial.setTextColor(
                    ContextCompat.getColor(ctx, R.color.accent_rose_ink)
                )
                binding.tvStatusChip.text = StockStatus.OUT.label
                binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_out)
                binding.tvStatusChip.setTextColor(ContextCompat.getColor(ctx, R.color.accent_rose_ink))
                binding.progressStock.progressTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.accent_rose_ink)
                )
            }
        }

        val isDirect = item.procurementType == ProcurementType.DIRECT
        binding.bannerSuppliedNote.isVisible = !isDirect
    }

    private fun buildInitials(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            words.size >= 2 -> "${words[0][0]}${words[1][0]}".uppercase()
            words.size == 1 -> words[0].take(2).uppercase()
            else -> "BH"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
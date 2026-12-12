package com.pusacoffee.pusatrack.ui.products

import android.os.Bundle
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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.Product
import com.pusacoffee.pusatrack.data.repository.InventoryRepository
import com.pusacoffee.pusatrack.data.repository.ProductRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentProductDetailBinding
import com.pusacoffee.pusatrack.databinding.ItemRecipeRowBinding
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.ImageLoader
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.performLightHaptic
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ProductDetailFragment : Fragment() {

    private var _binding: FragmentProductDetailBinding? = null
    private val binding get() = _binding!!

    private var productId: Int = -1
    private var currentProduct: Product? = null
    private var isFetchingDetail: Boolean = false
    private var isDeleting: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisXTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProductDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        productId = arguments?.getInt("productId", -1) ?: -1

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnEditRecipe.setOnClickListener {
            findNavController().navigatePush(
                R.id.editRecipeFragment,
                bundleOf("productId" to productId)
            )
        }
        binding.btnDeleteProduct.setOnSafeClickListener { btn ->
            btn.performLightHaptic()
            confirmDeleteProduct()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            if (productId > 0) {
                isFetchingDetail = true
                InventoryRepository.fetchIngredientsFromApi()
                val res = ProductRepository.fetchProductDetailFromApi(productId)
                isFetchingDetail = false
                if (res is RepoResult.Error && ProductRepository.getProductById(productId) == null) {
                    Toast.makeText(requireContext(), res.message, Toast.LENGTH_SHORT).show()
                    findNavController().navigateUp()
                }
            } else {
                findNavController().navigateUp()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    ProductRepository.products,
                    InventoryRepository.ingredients
                ) { products, ingredients ->
                    val product = products.find { it.productId == productId }
                    val map = ingredients.associateBy { it.ingredientId }
                    product to map
                }.collect { (product, ingredientsMap) ->
                    if (product == null) {
                        if (!isFetchingDetail && !isDeleting && ProductRepository.getAllProducts().isNotEmpty()) {
                            findNavController().navigateUp()
                        }
                        return@collect
                    }
                    currentProduct = product
                    bindProduct(product, ingredientsMap)
                }
            }
        }
    }

    private fun confirmDeleteProduct() {
        if (isDeleting || productId <= 0) return
        val productName = currentProduct?.productName ?: "produk ini"

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Hapus Produk")
            .setMessage("Yakin ingin menghapus \"$productName\" beserta resepnya?")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ ->
                deleteProduct()
            }
            .show()
    }

    private fun deleteProduct() {
        if (isDeleting || productId <= 0) return

        isDeleting = true
        binding.btnDeleteProduct.isEnabled = false
        binding.btnEditRecipe.isEnabled = false
        binding.btnDeleteProduct.text = "Menghapus..."

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = ProductRepository.deleteProduct(productId)
                if (_binding == null) return@launch

                when (result) {
                    is RepoResult.Success -> {
                        Toast.makeText(
                            requireContext(),
                            "Produk berhasil dihapus.",
                            Toast.LENGTH_SHORT
                        ).show()
                        findNavController().navigateUp()
                    }
                    is RepoResult.Error -> {
                        Toast.makeText(requireContext(), result.message, Toast.LENGTH_SHORT).show()
                    }
                }
            } finally {
                isDeleting = false
                _binding?.btnDeleteProduct?.isEnabled = true
                _binding?.btnEditRecipe?.isEnabled = true
                _binding?.btnDeleteProduct?.text = "Hapus"
            }
        }
    }

    private fun bindProduct(product: Product, ingredientsMap: Map<Int, Ingredient>) {
        val ctx = requireContext()
        binding.tvProductName.text = product.productName
        binding.tvSellingPrice.text = CurrencyFormatter.format(product.sellingPrice)
        ImageLoader.loadPhoto(
            imageView = binding.ivProductPhoto,
            rawPath = product.imagePath,
            fallbackView = binding.layoutPhotoFallback,
            enableCrossfade = true
        )

        if (product.isActive) {
            binding.tvStatusChip.text = "Aktif"
            binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_safe)
            binding.tvStatusChip.setTextColor(ContextCompat.getColor(ctx, R.color.primary_forest))
        } else {
            binding.tvStatusChip.text = "Nonaktif"
            binding.tvStatusChip.setBackgroundResource(R.drawable.bg_status_neutral)
            binding.tvStatusChip.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
        }

        val cost = ProductRepository.calculateProductCost(product)
        binding.tvEstimatedHpp.text = CurrencyFormatter.format(cost.estimatedHpp)
        binding.tvMarginSummary.text =
            "${CurrencyFormatter.format(cost.marginAmount)} (${cost.formatMarginPercent()})"

        binding.containerRecipeRows.removeAllViews()
        binding.tvEmptyRecipes.isVisible = product.recipes.isEmpty()

        for (recipe in product.recipes) {
            val ingredient = ingredientsMap[recipe.ingredientId] ?: continue
            val rowBinding = ItemRecipeRowBinding.inflate(
                layoutInflater,
                binding.containerRecipeRows,
                false
            )
            val itemCost = ingredient.unitCostDecimal
                .multiply(BigDecimal.valueOf(recipe.quantityRequired.toLong()))
                .setScale(0, RoundingMode.HALF_UP)
                .toLong()

            rowBinding.tvIngredientName.text = ingredient.ingredientName
            rowBinding.tvItemCost.text = "Biaya bahan: ${CurrencyFormatter.format(itemCost)}"
            rowBinding.tvQuantity.text =
                "${Ingredient.formatNumber(recipe.quantityRequired)} ${ingredient.usageUnit}"
            rowBinding.btnDeleteRow.isVisible = false
            binding.containerRecipeRows.addView(rowBinding.root)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
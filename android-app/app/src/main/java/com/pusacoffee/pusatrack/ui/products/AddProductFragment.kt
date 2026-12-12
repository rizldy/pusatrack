package com.pusacoffee.pusatrack.ui.products

import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.data.model.RecipeItem
import com.pusacoffee.pusatrack.data.repository.ProductRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import kotlinx.coroutines.launch

class AddProductFragment : BaseProductFormFragment() {

    override val screenTitle: String = "Tambah Produk"
    override val submitButtonLabel: String = "Simpan Produk"

    override fun initializeFormState() {
        binding.switchActive.isChecked = true
        selectedPhotoPath = null
        photoModified = false
        recipeItems.clear()
    }

    override fun onSubmitForm(
        name: String,
        sellingPrice: Long,
        isActive: Boolean,
        recipes: List<RecipeItem>
    ) {
        viewLifecycleOwner.lifecycleScope.launch {
            binding.btnSubmit.isEnabled = false
            binding.layoutErrorBanner.isVisible = false
            try {
                when (
                    val result = ProductRepository.createProductToApi(
                        name = name,
                        sellingPrice = sellingPrice,
                        isActive = isActive,
                        recipes = recipes,
                        imagePath = selectedPhotoPath,
                        context = requireContext()
                    )
                ) {
                    is RepoResult.Success -> findNavController().navigateUp()
                    is RepoResult.Error -> showError(result.message)
                }
            } finally {
                _binding?.btnSubmit?.isEnabled = true
            }
        }
    }
}
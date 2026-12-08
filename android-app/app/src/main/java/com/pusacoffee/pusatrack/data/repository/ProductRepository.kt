package com.pusacoffee.pusatrack.data.repository

import com.pusacoffee.pusatrack.data.model.Product
import com.pusacoffee.pusatrack.data.model.ProductCostSummary
import com.pusacoffee.pusatrack.data.model.RecipeCalculator
import com.pusacoffee.pusatrack.data.model.RecipeItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared in-memory repository for MS-1 Products & Recipes (L29-L32).
 */
object ProductRepository {

    private val _products = MutableStateFlow(seedProducts())
    val products: StateFlow<List<Product>> = _products.asStateFlow()

    private var nextProductId = 3

    fun getAllProducts(): List<Product> = _products.value

    fun getProductById(id: Int): Product? =
        _products.value.find { it.productId == id }

    suspend fun fetchProductsFromApi(): RepoResult<List<Product>> {
        val apiService = com.pusacoffee.pusatrack.data.api.RetrofitClient.getInstance()
            ?: return RepoResult.Success(_products.value)
        return try {
            val response = apiService.getProducts()
            val body = response.body()
            if (response.isSuccessful && body?.isSuccess == true && body.data != null) {
                _products.value = body.data
                RepoResult.Success(body.data)
            } else {
                RepoResult.Success(_products.value)
            }
        } catch (_: Exception) {
            RepoResult.Success(_products.value)
        }
    }

    fun calculateProductCost(product: Product): ProductCostSummary {
        return RecipeCalculator.calculate(
            sellingPrice = product.sellingPrice,
            recipes = product.recipes,
            ingredientsById = InventoryRepository.getIngredientsMap()
        )
    }

    fun calculatePreviewCost(sellingPrice: Long, recipes: List<RecipeItem>): ProductCostSummary {
        return RecipeCalculator.calculate(
            sellingPrice = sellingPrice,
            recipes = recipes,
            ingredientsById = InventoryRepository.getIngredientsMap()
        )
    }

    fun validateProductInput(
        name: String,
        sellingPrice: Long,
        recipes: List<RecipeItem>
    ): String? {
        if (name.trim().isEmpty()) {
            return "Nama produk wajib diisi."
        }
        if (sellingPrice <= 0L) {
            return "Harga jual harus lebih dari Rp 0."
        }
        val seenIds = mutableSetOf<Int>()
        for (item in recipes) {
            if (item.quantityRequired <= 0) {
                return "Jumlah bahan pada resep harus lebih dari 0."
            }
            if (!seenIds.add(item.ingredientId)) {
                return "Bahan yang sama tidak boleh duplikat dalam satu resep."
            }
        }
        return null
    }

    fun addProduct(
        name: String,
        sellingPrice: Long,
        isActive: Boolean,
        recipes: List<RecipeItem>,
        imagePath: String? = null
    ): RepoResult<Product> {
        val error = validateProductInput(name, sellingPrice, recipes)
        if (error != null) return RepoResult.Error(error)

        val newProduct = Product(
            productId = nextProductId++,
            productName = name.trim(),
            sellingPrice = sellingPrice,
            isActive = isActive,
            recipes = recipes.toList(),
            imagePath = imagePath
        )
        _products.value = _products.value + newProduct
        return RepoResult.Success(newProduct)
    }

    fun updateProduct(
        productId: Int,
        name: String,
        sellingPrice: Long,
        isActive: Boolean,
        recipes: List<RecipeItem>,
        imagePath: String? = null,
        updateImage: Boolean = false
    ): RepoResult<Product> {
        val existing = getProductById(productId)
            ?: return RepoResult.Error("Produk tidak ditemukan.")

        val error = validateProductInput(name, sellingPrice, recipes)
        if (error != null) return RepoResult.Error(error)

        val updated = existing.copy(
            productName = name.trim(),
            sellingPrice = sellingPrice,
            isActive = isActive,
            recipes = recipes.toList(),
            imagePath = if (updateImage) imagePath else existing.imagePath
        )
        _products.value = _products.value.map {
            if (it.productId == productId) updated else it
        }
        return RepoResult.Success(updated)
    }

    fun resetForTesting() {
        _products.value = seedProducts()
        nextProductId = 3
    }

    private fun seedProducts(): List<Product> = emptyList()
}

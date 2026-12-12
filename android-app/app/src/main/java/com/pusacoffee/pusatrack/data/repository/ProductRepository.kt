package com.pusacoffee.pusatrack.data.repository

import android.content.Context
import android.util.Log
import com.pusacoffee.pusatrack.data.api.ApiResponse
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.Product
import com.pusacoffee.pusatrack.data.model.ProductCostSummary
import com.pusacoffee.pusatrack.data.model.ProductUpsertRequest
import com.pusacoffee.pusatrack.data.model.RecipeCalculator
import com.pusacoffee.pusatrack.data.model.RecipeItem
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody

/**
 * Pure API-backed repository for Products & Recipes.
 */
object ProductRepository {

    private const val TAG = "ProductRepository"

    private val _products = MutableStateFlow<List<Product>>(emptyList())
    val products: StateFlow<List<Product>> = _products.asStateFlow()

    fun getAllProducts(): List<Product> = _products.value

    fun getProductById(id: Int): Product? =
        _products.value.find { it.productId == id }

    suspend fun ensureProductsLoaded(context: Context? = null): RepoResult<List<Product>> {
        if (_products.value.isNotEmpty()) {
            return RepoResult.Success(_products.value)
        }
        return fetchProductsFromApi(context)
    }

    private fun resolveError(
        code: Int,
        bodyMessage: String?,
        rawErrorBody: String?,
        fallback: String
    ): String {
        return ApiResponse.parseError(
            code = code,
            bodyMessage = bodyMessage,
            rawErrorBody = rawErrorBody,
            fallback = fallback
        )
    }

    private fun isHttpUrl(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return path.startsWith("http://", ignoreCase = true) ||
                path.startsWith("https://", ignoreCase = true)
    }

    private fun guessImageMimeType(file: File): String {
        return when (file.extension.lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
    }

    suspend fun uploadProductImage(
        productId: Int,
        filePath: String,
        context: Context? = null
    ): RepoResult<Product> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        val file = File(filePath)
        if (!file.exists() || !file.isFile) {
            return RepoResult.Error("File foto produk tidak ditemukan.")
        }

        return try {
            val requestBody = file.asRequestBody(guessImageMimeType(file).toMediaTypeOrNull())
            val part = MultipartBody.Part.createFormData("image", file.name, requestBody)

            val response = apiService.uploadProductImage(id = productId, image = part)
            val body = response.body()
            if (!response.isSuccessful) {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal mengunggah foto produk"
                )
                Log.e(TAG, "POST products/$productId/image gagal -> $msg")
                return RepoResult.Error(msg)
            }

            if (body == null || !body.isSuccess) {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = null,
                    fallback = "Gagal mengunggah foto produk"
                )
                Log.e(TAG, "POST products/$productId/image gagal -> $msg")
                return RepoResult.Error(msg)
            }

            fetchProductsFromApi(context)

            val updated = body.data
                ?: getProductById(productId)
                ?: return RepoResult.Error("Foto terunggah, tetapi data produk kosong dari server.")

            _products.value = if (_products.value.any { it.productId == productId }) {
                _products.value.map { if (it.productId == productId) updated else it }
            } else {
                listOf(updated) + _products.value
            }

            Log.d(TAG, "POST products/$productId/image sukses -> image=${updated.imagePath}")
            RepoResult.Success(updated)
        } catch (e: Exception) {
            Log.e(TAG, "uploadProductImage exception: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server saat mengunggah foto produk.")
        }
    }

    suspend fun fetchProductsFromApi(context: Context? = null): RepoResult<List<Product>> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        return try {
            val response = apiService.getProducts()
            val body = response.body()
            if (response.isSuccessful && body != null && body.isSuccess) {
                val data = body.data ?: emptyList()
                _products.value = data
                Log.d(TAG, "fetchProductsFromApi: Loaded ${data.size} products from API")
                RepoResult.Success(data)
            } else {
                val errorMsg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal mengambil data produk"
                )
                Log.e(TAG, "fetchProductsFromApi error: $errorMsg")
                RepoResult.Error(errorMsg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchProductsFromApi exception: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server. Periksa koneksi jaringan Anda.")
        }
    }

    suspend fun fetchProductDetailFromApi(
        productId: Int,
        context: Context? = null
    ): RepoResult<Product> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        return try {
            val response = apiService.getProductDetail(productId)
            val body = response.body()
            if (response.isSuccessful && body != null && body.isSuccess && body.data != null) {
                val detailed = body.data
                _products.value = if (_products.value.any { it.productId == productId }) {
                    _products.value.map { if (it.productId == productId) detailed else it }
                } else {
                    listOf(detailed) + _products.value
                }
                RepoResult.Success(detailed)
            } else {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal mengambil detail produk"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            RepoResult.Error("Gagal terhubung ke server. Periksa koneksi jaringan Anda.")
        }
    }

    suspend fun createProductToApi(
        name: String,
        sellingPrice: Long,
        isActive: Boolean,
        recipes: List<RecipeItem>,
        imagePath: String? = null,
        context: Context? = null
    ): RepoResult<Product> {
        val error = validateProductInput(name, sellingPrice, recipes)
        if (error != null) return RepoResult.Error(error)

        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        return try {
            val request = ProductUpsertRequest(
                productName = name.trim(),
                sellingPrice = sellingPrice,
                isActive = isActive,
                recipes = recipes,
                imageUrl = if (isHttpUrl(imagePath)) imagePath else null
            )
            val response = apiService.createProduct(request)
            val body = response.body()
            if (response.isSuccessful && body != null && body.isSuccess && body.data != null) {
                val createdBase = body.data

                val finalProduct = if (!imagePath.isNullOrBlank() && !isHttpUrl(imagePath)) {
                    when (val uploadRes = uploadProductImage(createdBase.productId, imagePath, context)) {
                        is RepoResult.Success -> uploadRes.data
                        is RepoResult.Error -> return RepoResult.Error(uploadRes.message)
                    }
                } else {
                    _products.value = listOf(createdBase) +
                            _products.value.filterNot { it.productId == createdBase.productId }
                    createdBase
                }

                fetchProductsFromApi(context)
                RepoResult.Success(finalProduct)
            } else {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal menambahkan produk"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            RepoResult.Error("Gagal terhubung ke server. Periksa koneksi jaringan Anda.")
        }
    }

    suspend fun updateProductToApi(
        productId: Int,
        name: String,
        sellingPrice: Long,
        isActive: Boolean,
        recipes: List<RecipeItem>,
        imagePath: String? = null,
        updateImage: Boolean = false,
        context: Context? = null
    ): RepoResult<Product> {
        val error = validateProductInput(name, sellingPrice, recipes)
        if (error != null) return RepoResult.Error(error)

        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        return try {
            val existing = getProductById(productId)
            val shouldRemovePhoto = updateImage && imagePath.isNullOrBlank()
            val shouldUploadNewPhoto = updateImage && !imagePath.isNullOrBlank() && !isHttpUrl(imagePath)

            val imageUrlToSend: String? = when {
                shouldRemovePhoto -> null
                isHttpUrl(imagePath) -> imagePath
                else -> existing?.imagePath
            }

            val request = ProductUpsertRequest(
                productName = name.trim(),
                sellingPrice = sellingPrice,
                isActive = isActive,
                recipes = recipes,
                imageUrl = imageUrlToSend
            )
            val response = apiService.updateProduct(productId, request)
            val body = response.body()
            if (response.isSuccessful && body != null && body.isSuccess && body.data != null) {
                val finalProduct = if (shouldUploadNewPhoto && imagePath != null) {
                    when (val uploadRes = uploadProductImage(productId, imagePath, context)) {
                        is RepoResult.Success -> uploadRes.data
                        is RepoResult.Error -> return RepoResult.Error(uploadRes.message)
                    }
                } else {
                    val base = body.data
                    val resolved = if (shouldRemovePhoto && !base.imagePath.isNullOrBlank()) {
                        base.copy(imagePath = null)
                    } else {
                        base
                    }
                    _products.value = if (_products.value.any { it.productId == productId }) {
                        _products.value.map { if (it.productId == productId) resolved else it }
                    } else {
                        listOf(resolved) + _products.value
                    }
                    fetchProductsFromApi(context)
                    resolved
                }

                RepoResult.Success(finalProduct)
            } else {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memperbarui produk"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            RepoResult.Error("Gagal terhubung ke server. Periksa koneksi jaringan Anda.")
        }
    }

    suspend fun deleteProduct(
        productId: Int,
        context: Context? = null
    ): RepoResult<Unit> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        return try {
            val response = apiService.deleteProduct(productId)
            val body = response.body()
            val isDeletedOk = response.isSuccessful && (body == null || body.isSuccess)
            if (isDeletedOk) {
                _products.value = _products.value.filterNot { it.productId == productId }
                RepoResult.Success(Unit)
            } else {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal menghapus produk"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            RepoResult.Error("Gagal terhubung ke server. Periksa koneksi jaringan Anda.")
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
}
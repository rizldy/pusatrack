package com.pusacoffee.pusatrack.data.repository

import android.content.Context
import android.util.Log
import com.pusacoffee.pusatrack.data.api.ApiResponse
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.ActivityType
import com.pusacoffee.pusatrack.data.model.CreateStockCountRequest
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.IngredientUpsertRequest
import com.pusacoffee.pusatrack.data.model.ProcurementType
import com.pusacoffee.pusatrack.data.model.PurchaseOrderDetail
import com.pusacoffee.pusatrack.data.model.StockCountAdjustment
import com.pusacoffee.pusatrack.data.model.StockCountEntry
import com.pusacoffee.pusatrack.data.model.StockCountItemRequest
import com.pusacoffee.pusatrack.data.model.StockCountRecord
import com.pusacoffee.pusatrack.data.model.StockEffect
import com.pusacoffee.pusatrack.data.model.StockInRequest
import com.pusacoffee.pusatrack.data.model.StockMovement
import com.pusacoffee.pusatrack.data.model.StockMovementType
import com.pusacoffee.pusatrack.data.model.StockStatus
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody

sealed class RepoResult<out T> {
    data class Success<T>(val data: T) : RepoResult<T>()
    data class Error(val message: String) : RepoResult<Nothing>()
}

object InventoryRepository {

    private const val TAG = "PUSATRACK_API"

    private val _ingredients = MutableStateFlow(seedIngredients())
    val ingredients: StateFlow<List<Ingredient>> = _ingredients.asStateFlow()

    private val _movements = MutableStateFlow(seedMovements())
    val movements: StateFlow<List<StockMovement>> = _movements.asStateFlow()

    private var nextIngredientId = 5
    private var nextMovementId = 10
    private var nextStockCountId = 1

    fun getAllIngredients(): List<Ingredient> = _ingredients.value

    fun getIngredientById(id: Int): Ingredient? =
        _ingredients.value.find { it.ingredientId == id }

    fun getIngredientsMap(): Map<Int, Ingredient> =
        _ingredients.value.associateBy { it.ingredientId }

    fun getMovementsForIngredient(ingredientId: Int): List<StockMovement> =
        _movements.value.filter { it.ingredientId == ingredientId }

    fun getLowOrOutIngredients(): List<Ingredient> =
        _ingredients.value.filter {
            it.isActive && (it.stockStatus == StockStatus.LOW || it.stockStatus == StockStatus.OUT)
        }

    private fun resolveApiError(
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

    suspend fun uploadIngredientImage(
        ingredientId: Int,
        filePath: String,
        context: Context? = null
    ): RepoResult<Ingredient> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        val file = File(filePath)
        if (!file.exists() || !file.isFile) {
            return RepoResult.Error("File foto bahan tidak ditemukan.")
        }

        return try {
            val requestBody = file.asRequestBody(guessImageMimeType(file).toMediaTypeOrNull())
            val part = MultipartBody.Part.createFormData("image", file.name, requestBody)

            val response = apiService.uploadIngredientImage(id = ingredientId, image = part)
            val body = response.body()
            if (!response.isSuccessful) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal mengunggah foto bahan"
                )
                Log.e(TAG, "POST ingredients/$ingredientId/image gagal -> $msg")
                return RepoResult.Error(msg)
            }

            if (body == null || !body.isSuccess) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = null,
                    fallback = "Gagal mengunggah foto bahan"
                )
                Log.e(TAG, "POST ingredients/$ingredientId/image gagal -> $msg")
                return RepoResult.Error(msg)
            }

            fetchIngredientsFromApi(context)

            val updated = body.data
                ?: getIngredientById(ingredientId)
                ?: return RepoResult.Error("Foto terunggah, tetapi data bahan kosong dari server.")

            _ingredients.value = _ingredients.value.map {
                if (it.ingredientId == ingredientId) updated else it
            }
            Log.d(TAG, "POST ingredients/$ingredientId/image sukses -> image=${updated.imagePath}")
            RepoResult.Success(updated)
        } catch (e: Exception) {
            val msg = "Gagal terhubung ke server saat mengunggah foto bahan."
            Log.e(TAG, "Error POST ingredients/$ingredientId/image: ${e.javaClass.simpleName} - ${e.message}", e)
            RepoResult.Error(msg)
        }
    }

    suspend fun fetchIngredientsFromApi(
        context: Context? = null,
        status: String? = null,
        query: String? = null
    ): RepoResult<List<Ingredient>> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }

        if (apiService == null) {
            val msg = "Koneksi API belum siap. Silakan login ulang."
            Log.e(TAG, "GET ingredients gagal -> $msg")
            return RepoResult.Error(msg)
        }

        return try {
            val response = apiService.getIngredients(status = status, query = query)
            val body = response.body()
            if (!response.isSuccessful) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal mengambil data bahan baku"
                )
                Log.e(TAG, "GET ingredients gagal -> $msg")
                return RepoResult.Error(msg)
            }

            if (body == null || !body.isSuccess) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = null,
                    fallback = "Gagal memuat data bahan baku dari server"
                )
                Log.e(TAG, "GET ingredients gagal -> $msg")
                return RepoResult.Error(msg)
            }

            val items = body.data.orEmpty()
            _ingredients.value = items
            NotificationRepository.refresh()
            Log.d(TAG, "GET ingredients sukses, jumlah item: ${items.size}")
            RepoResult.Success(items)
        } catch (e: Exception) {
            val msg = "Gagal terhubung ke server. Periksa koneksi jaringan Anda."
            Log.e(TAG, "Error GET ingredients: ${e.javaClass.simpleName} - ${e.message}", e)
            RepoResult.Error(msg)
        }
    }

    suspend fun fetchIngredientMovementsFromApi(
        ingredientId: Int,
        context: Context? = null
    ): RepoResult<List<StockMovement>> {
        if (ingredientId <= 0) {
            return RepoResult.Error("ID bahan baku tidak valid.")
        }

        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        return try {
            val response = apiService.getIngredientMovements(ingredientId)
            val body = try {
                response.body()
            } catch (parseEx: Exception) {
                Log.e(TAG, "Gagal parse body GET ingredients/$ingredientId/movements: ${parseEx.message}", parseEx)
                return RepoResult.Error("Format data riwayat stok tidak sesuai.")
            }

            if (!response.isSuccessful || body == null || !body.isSuccess) {
                val rawErr = try {
                    response.errorBody()?.string()
                } catch (_: Exception) {
                    null
                }
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = rawErr,
                    fallback = "Gagal mengambil riwayat pergerakan stok"
                )
                Log.e(TAG, "GET ingredients/$ingredientId/movements gagal -> $msg")
                return RepoResult.Error(msg)
            }

            val safeRemoteList = mutableListOf<StockMovement>()
            for (rawItem in body.data.orEmpty()) {
                try {
                    val normalized = if (rawItem.ingredientId == 0) {
                        rawItem.copy(ingredientId = ingredientId)
                    } else {
                        rawItem
                    }
                    if (normalized.ingredientId == ingredientId) {
                        safeRemoteList.add(normalized)
                    }
                } catch (itemEx: Exception) {
                    Log.w(TAG, "Lewati 1 item movement bermasalah: ${itemEx.message}")
                }
            }

            val others = _movements.value.filterNot { it.ingredientId == ingredientId }
            _movements.value = (safeRemoteList + others).distinctBy { it.movementId }
            Log.d(TAG, "GET ingredients/$ingredientId/movements sukses -> ${safeRemoteList.size} item")
            RepoResult.Success(safeRemoteList)
        } catch (e: Exception) {
            val msg = "Gagal terhubung ke server saat memuat riwayat stok."
            Log.e(TAG, "Error GET ingredients/$ingredientId/movements: ${e.localizedMessage}", e)
            RepoResult.Error(msg)
        }
    }

    suspend fun createIngredientToApi(
        name: String,
        purchaseUnit: String,
        usageUnit: String,
        packageSize: Int,
        openingStockPackages: Int,
        packagePrice: Long,
        minimumStockPackages: Int,
        procurementType: ProcurementType,
        imagePath: String? = null,
        context: Context? = null
    ): RepoResult<Ingredient> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        val trimmedName = name.trim()
        val request = IngredientUpsertRequest(
            ingredientName = trimmedName,
            purchaseUnit = purchaseUnit.trim(),
            usageUnit = usageUnit.trim(),
            packageSize = packageSize,
            packagePrice = packagePrice,
            minimumStockPackages = minimumStockPackages,
            procurementType = procurementType,
            openingStockPackages = openingStockPackages,
            imageUrl = if (isHttpUrl(imagePath)) imagePath else null
        )

        return try {
            val response = apiService.createIngredient(request)
            val body = response.body()
            if (!response.isSuccessful) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal menambahkan bahan baku"
                )
                return RepoResult.Error(msg)
            }

            if (body == null || !body.isSuccess) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = null,
                    fallback = "Gagal menambahkan bahan baku"
                )
                return RepoResult.Error(msg)
            }

            fetchIngredientsFromApi(context)

            val createdBase = body.data
                ?: _ingredients.value.lastOrNull {
                    it.ingredientName.equals(trimmedName, ignoreCase = true)
                }
                ?: return RepoResult.Error("Data bahan tersimpan, tetapi respons data kosong dari server.")

            val finalIngredient = if (!imagePath.isNullOrBlank() && !isHttpUrl(imagePath)) {
                when (val uploadRes = uploadIngredientImage(createdBase.ingredientId, imagePath, context)) {
                    is RepoResult.Success -> uploadRes.data
                    is RepoResult.Error -> return RepoResult.Error(uploadRes.message)
                }
            } else {
                createdBase
            }

            RepoResult.Success(finalIngredient)
        } catch (e: Exception) {
            RepoResult.Error("Gagal terhubung ke server. Periksa koneksi jaringan Anda.")
        }
    }

    suspend fun updateIngredientToApi(
        ingredientId: Int,
        name: String,
        purchaseUnit: String,
        usageUnit: String,
        packageSize: Int,
        packagePrice: Long,
        minimumStockPackages: Int,
        procurementType: ProcurementType,
        imagePath: String? = null,
        updateImage: Boolean = false,
        context: Context? = null
    ): RepoResult<Ingredient> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        val existing = getIngredientById(ingredientId)
        val trimmedName = name.trim()

        val shouldRemovePhoto = updateImage && imagePath.isNullOrBlank()
        val shouldUploadNewPhoto = updateImage && !imagePath.isNullOrBlank() && !isHttpUrl(imagePath)

        val imageUrlToSend: String? = when {
            shouldRemovePhoto -> null
            isHttpUrl(imagePath) -> imagePath
            else -> existing?.imagePath
        }

        val request = IngredientUpsertRequest(
            ingredientName = trimmedName,
            purchaseUnit = purchaseUnit.trim(),
            usageUnit = usageUnit.trim(),
            packageSize = packageSize,
            packagePrice = packagePrice,
            minimumStockPackages = minimumStockPackages,
            procurementType = procurementType,
            openingStockPackages = 0,
            imageUrl = imageUrlToSend
        )

        return try {
            val response = apiService.updateIngredient(ingredientId, request)
            val body = response.body()
            if (!response.isSuccessful) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memperbarui bahan baku"
                )
                return RepoResult.Error(msg)
            }

            if (body == null || !body.isSuccess) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = null,
                    fallback = "Gagal memperbarui bahan baku"
                )
                return RepoResult.Error(msg)
            }

            val finalIngredient = if (shouldUploadNewPhoto && imagePath != null) {
                when (val uploadRes = uploadIngredientImage(ingredientId, imagePath, context)) {
                    is RepoResult.Success -> uploadRes.data
                    is RepoResult.Error -> return RepoResult.Error(uploadRes.message)
                }
            } else {
                fetchIngredientsFromApi(context)
                val base = body.data
                    ?: getIngredientById(ingredientId)
                    ?: return RepoResult.Error("Perubahan tersimpan, tetapi respons data kosong dari server.")

                if (shouldRemovePhoto && !base.imagePath.isNullOrBlank()) {
                    base.copy(imagePath = null).also { cleared ->
                        _ingredients.value = _ingredients.value.map {
                            if (it.ingredientId == ingredientId) cleared else it
                        }
                    }
                } else {
                    base
                }
            }

            RepoResult.Success(finalIngredient)
        } catch (e: Exception) {
            RepoResult.Error("Gagal terhubung ke server. Periksa koneksi jaringan Anda.")
        }
    }

    suspend fun deleteIngredientFromApi(
        ingredientId: Int,
        context: Context? = null
    ): RepoResult<Unit> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        return try {
            val response = apiService.deleteIngredient(ingredientId)
            val body = response.body()
            if (!response.isSuccessful) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal menghapus bahan baku"
                )
                return RepoResult.Error(msg)
            }

            if (body != null && !body.isSuccess) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body.message,
                    rawErrorBody = null,
                    fallback = "Gagal menghapus bahan baku"
                )
                return RepoResult.Error(msg)
            }

            _ingredients.value = _ingredients.value.filterNot { it.ingredientId == ingredientId }
            _movements.value = _movements.value.filterNot { it.ingredientId == ingredientId }
            NotificationRepository.refresh()
            RepoResult.Success(Unit)
        } catch (e: Exception) {
            RepoResult.Error("Gagal terhubung ke server. Periksa koneksi jaringan Anda.")
        }
    }

    suspend fun addDirectStockToApi(
        ingredientId: Int,
        packageQuantity: Int,
        packagePrice: Long,
        purchasePlace: String?,
        userName: String,
        dateTimeLabel: String,
        isFutureDate: Boolean = false,
        context: Context? = null
    ): RepoResult<Ingredient> {
        val existing = getIngredientById(ingredientId)
            ?: return RepoResult.Error("Bahan baku tidak ditemukan.")

        if (isFutureDate) {
            return RepoResult.Error("Tanggal pembelian tidak boleh di masa depan.")
        }
        if (packageQuantity <= 0) {
            return RepoResult.Error("Jumlah kemasan harus lebih dari 0.")
        }
        if (packagePrice < 0L) {
            return RepoResult.Error("Harga per kemasan tidak boleh negatif.")
        }

        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        val placeText = purchasePlace?.trim().takeUnless { it.isNullOrEmpty() } ?: "Beli langsung"
        val request = StockInRequest(
            packageQuantity = packageQuantity,
            packagePrice = packagePrice,
            purchasePlace = placeText,
            dateTime = dateTimeLabel
        )

        return try {
            val response = apiService.addDirectStock(ingredientId, request)
            val body = response.body()
            if (!response.isSuccessful || body == null || !body.isSuccess) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal menambah stok bahan baku"
                )
                Log.e(TAG, "POST ingredients/$ingredientId/stock-in gagal -> $msg")
                return RepoResult.Error(msg)
            }

            fetchIngredientsFromApi(context)
            fetchIngredientMovementsFromApi(ingredientId, context)

            val updated = body.data ?: getIngredientById(ingredientId) ?: existing.copy(
                currentStock = existing.currentStock + (packageQuantity * existing.packageSize),
                packagePrice = packagePrice
            )

            val addedUsage = packageQuantity * existing.packageSize
            ActivityHistoryRepository.record(
                userId = 0,
                userName = userName,
                activityType = ActivityType.STOCK,
                title = "Stok ditambah",
                subtitle = "${existing.ingredientName} · $placeText (+$packageQuantity ${existing.purchaseUnit})",
                amountOrDelta = "+${Ingredient.formatNumber(addedUsage)} ${existing.usageUnit}",
                isNegativeDelta = false
            )

            RepoResult.Success(updated)
        } catch (e: Exception) {
            val msg = "Gagal terhubung ke server saat menambah stok."
            Log.e(TAG, "Error POST ingredients/$ingredientId/stock-in: ${e.localizedMessage}", e)
            RepoResult.Error(msg)
        }
    }

    suspend fun submitStockCountToApi(
        entries: List<StockCountEntry>,
        reason: String,
        description: String?,
        userId: Int,
        userName: String,
        dateTimeLabel: String,
        context: Context? = null
    ): RepoResult<StockCountRecord> {
        if (entries.any { it.countedWholePackages < 0 }) {
            return RepoResult.Error("Jumlah kemasan fisik tidak boleh negatif.")
        }

        val discrepancies = entries.filter { it.isDiscrepancy }
        if (discrepancies.isEmpty()) {
            return RepoResult.Error("Tidak ada selisih stok yang perlu disesuaikan.")
        }

        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        val cleanReason = reason.trim().ifEmpty { "Selisih pemeriksaan fisik" }
        val cleanDesc = description?.trim()?.ifEmpty { null }

        val request = CreateStockCountRequest(
            reason = cleanReason,
            description = cleanDesc,
            notes = cleanDesc ?: cleanReason,
            items = discrepancies.map { entry ->
                StockCountItemRequest(
                    ingredientId = entry.ingredient.ingredientId,
                    countedWholePackages = entry.countedWholePackages,
                    hasOpenPackage = entry.hasOpenPackage,
                    actualStock = entry.physicalStock.coerceAtLeast(0),
                    reason = cleanReason
                )
            }
        )

        return try {
            val response = apiService.submitStockCount(request)
            val body = response.body()
            if (!response.isSuccessful || body == null || !body.isSuccess) {
                val msg = resolveApiError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal menyimpan stock opname"
                )
                Log.e(TAG, "POST stock-counts gagal -> $msg")
                return RepoResult.Error(msg)
            }

            fetchIngredientsFromApi(context)
            for (entry in discrepancies) {
                fetchIngredientMovementsFromApi(entry.ingredient.ingredientId, context)
            }

            val record = body.data ?: StockCountRecord(
                countId = nextStockCountId++,
                userName = userName,
                dateTimeLabel = dateTimeLabel,
                reason = cleanReason,
                description = cleanDesc,
                adjustments = discrepancies.map { entry ->
                    val after = entry.physicalStock.coerceAtLeast(0)
                    val before = entry.ingredient.currentStock
                    StockCountAdjustment(
                        ingredientId = entry.ingredient.ingredientId,
                        ingredientName = entry.ingredient.ingredientName,
                        usageUnit = entry.ingredient.usageUnit,
                        stockBefore = before,
                        stockAfter = after,
                        delta = after - before
                    )
                }
            )

            for (entry in discrepancies) {
                val after = entry.physicalStock.coerceAtLeast(0)
                val diff = after - entry.ingredient.currentStock
                val sign = if (diff >= 0) "+" else "-"
                val absDelta = kotlin.math.abs(diff)
                ActivityHistoryRepository.record(
                    userId = userId,
                    userName = userName,
                    activityType = ActivityType.STOCK,
                    title = "Stok disesuaikan",
                    subtitle = "${entry.ingredient.ingredientName} · $cleanReason",
                    amountOrDelta = "$sign${Ingredient.formatNumber(absDelta)} ${entry.ingredient.usageUnit}",
                    isNegativeDelta = diff < 0
                )
            }

            Log.d(TAG, "POST stock-counts sukses -> countId=${record.countId}")
            RepoResult.Success(record)
        } catch (e: Exception) {
            val msg = "Gagal terhubung ke server saat menyimpan stock opname."
            Log.e(TAG, "Error POST stock-counts: ${e.localizedMessage}", e)
            RepoResult.Error(msg)
        }
    }

    fun addIngredient(
        name: String,
        purchaseUnit: String,
        usageUnit: String,
        packageSize: Int,
        openingStockPackages: Int,
        packagePrice: Long,
        minimumStockPackages: Int,
        procurementType: ProcurementType,
        userName: String,
        dateTimeLabel: String,
        imagePath: String? = null
    ): RepoResult<Ingredient> {
        val trimmedName = name.trim()
        val trimmedPurchaseUnit = purchaseUnit.trim()
        val trimmedUsageUnit = usageUnit.trim()

        if (trimmedName.isEmpty()) {
            return RepoResult.Error("Nama bahan baku wajib diisi.")
        }
        val duplicate = _ingredients.value.any {
            it.isActive && it.ingredientName.equals(trimmedName, ignoreCase = true)
        }
        if (duplicate) {
            return RepoResult.Error("Nama bahan baku sudah digunakan.")
        }
        if (trimmedPurchaseUnit.isEmpty() || trimmedUsageUnit.isEmpty()) {
            return RepoResult.Error("Satuan pembelian dan satuan penggunaan wajib diisi.")
        }
        if (packageSize <= 0) {
            return RepoResult.Error("Isi per kemasan harus lebih dari 0.")
        }
        if (openingStockPackages < 0) {
            return RepoResult.Error("Jumlah stok awal tidak boleh negatif.")
        }
        if (packagePrice < 0L) {
            return RepoResult.Error("Harga per kemasan tidak boleh negatif.")
        }
        if (minimumStockPackages < 0) {
            return RepoResult.Error("Batas minimum tidak boleh negatif.")
        }

        val openingStockUsage = openingStockPackages * packageSize
        val newIngredient = Ingredient(
            ingredientId = nextIngredientId++,
            ingredientName = trimmedName,
            purchaseUnit = trimmedPurchaseUnit,
            packageSize = packageSize,
            usageUnit = trimmedUsageUnit,
            currentStock = openingStockUsage,
            minimumStockPackages = minimumStockPackages,
            packagePrice = packagePrice,
            procurementType = procurementType,
            isActive = true,
            imagePath = imagePath
        )

        _ingredients.value = _ingredients.value + newIngredient
        NotificationRepository.refresh()

        if (openingStockUsage > 0) {
            val openingMovement = StockMovement(
                movementId = nextMovementId++,
                ingredientId = newIngredient.ingredientId,
                movementType = StockMovementType.OPENING_STOCK,
                quantity = openingStockUsage,
                stockBefore = 0,
                stockAfter = openingStockUsage,
                referenceLabel = "Stok awal ($openingStockPackages $trimmedPurchaseUnit)",
                userName = userName,
                dateTimeLabel = dateTimeLabel,
                description = "Pencatatan stok awal bahan baru"
            )
            _movements.value = listOf(openingMovement) + _movements.value
            ActivityHistoryRepository.record(
                userId = 0,
                userName = userName,
                activityType = ActivityType.STOCK,
                title = "Bahan baru ditambahkan",
                subtitle = "$trimmedName · Stok awal $openingStockPackages $trimmedPurchaseUnit",
                amountOrDelta = "+${Ingredient.formatNumber(openingStockUsage)} $trimmedUsageUnit",
                isNegativeDelta = false
            )
        }

        return RepoResult.Success(newIngredient)
    }

    fun updateIngredient(
        ingredientId: Int,
        name: String,
        purchaseUnit: String,
        usageUnit: String,
        packageSize: Int,
        packagePrice: Long,
        minimumStockPackages: Int,
        procurementType: ProcurementType,
        imagePath: String? = null,
        updateImage: Boolean = false
    ): RepoResult<Ingredient> {
        val existing = getIngredientById(ingredientId)
            ?: return RepoResult.Error("Bahan baku tidak ditemukan.")

        val trimmedName = name.trim()
        val trimmedPurchaseUnit = purchaseUnit.trim()
        val trimmedUsageUnit = usageUnit.trim()

        if (trimmedName.isEmpty()) {
            return RepoResult.Error("Nama bahan baku wajib diisi.")
        }
        val duplicate = _ingredients.value.any {
            it.isActive &&
                    it.ingredientId != ingredientId &&
                    it.ingredientName.equals(trimmedName, ignoreCase = true)
        }
        if (duplicate) {
            return RepoResult.Error("Nama bahan baku sudah digunakan.")
        }
        if (trimmedPurchaseUnit.isEmpty() || trimmedUsageUnit.isEmpty()) {
            return RepoResult.Error("Satuan pembelian dan satuan penggunaan wajib diisi.")
        }
        if (packageSize <= 0) {
            return RepoResult.Error("Isi per kemasan harus lebih dari 0.")
        }
        if (packagePrice < 0L) {
            return RepoResult.Error("Harga per kemasan tidak boleh negatif.")
        }
        if (minimumStockPackages < 0) {
            return RepoResult.Error("Batas minimum tidak boleh negatif.")
        }

        val updated = existing.copy(
            ingredientName = trimmedName,
            purchaseUnit = trimmedPurchaseUnit,
            usageUnit = trimmedUsageUnit,
            packageSize = packageSize,
            packagePrice = packagePrice,
            minimumStockPackages = minimumStockPackages,
            procurementType = procurementType,
            imagePath = if (updateImage) imagePath else existing.imagePath
        )

        _ingredients.value = _ingredients.value.map {
            if (it.ingredientId == ingredientId) updated else it
        }
        NotificationRepository.refresh()
        return RepoResult.Success(updated)
    }

    fun addDirectStock(
        ingredientId: Int,
        packageQuantity: Int,
        packagePrice: Long,
        purchasePlace: String?,
        userName: String,
        dateTimeLabel: String,
        isFutureDate: Boolean = false
    ): RepoResult<Ingredient> {
        val existing = getIngredientById(ingredientId)
            ?: return RepoResult.Error("Bahan baku tidak ditemukan.")

        if (isFutureDate) {
            return RepoResult.Error("Tanggal pembelian tidak boleh di masa depan.")
        }
        if (packageQuantity <= 0) {
            return RepoResult.Error("Jumlah kemasan harus lebih dari 0.")
        }
        if (packagePrice < 0L) {
            return RepoResult.Error("Harga per kemasan tidak boleh negatif.")
        }

        val addedUsage = packageQuantity * existing.packageSize
        val newStock = existing.currentStock + addedUsage
        val updated = existing.copy(
            currentStock = newStock,
            packagePrice = packagePrice
        )

        _ingredients.value = _ingredients.value.map {
            if (it.ingredientId == ingredientId) updated else it
        }
        NotificationRepository.refresh()

        val placeText = purchasePlace?.trim().takeUnless { it.isNullOrEmpty() }
            ?: "Beli langsung"
        val movement = StockMovement(
            movementId = nextMovementId++,
            ingredientId = ingredientId,
            movementType = StockMovementType.DIRECT_PURCHASE,
            quantity = addedUsage,
            stockBefore = existing.currentStock,
            stockAfter = newStock,
            referenceLabel = "$placeText (+$packageQuantity ${existing.purchaseUnit})",
            userName = userName,
            dateTimeLabel = dateTimeLabel,
            description = "Beli langsung $packageQuantity ${existing.purchaseUnit}"
        )
        _movements.value = listOf(movement) + _movements.value

        ActivityHistoryRepository.record(
            userId = 0,
            userName = userName,
            activityType = ActivityType.STOCK,
            title = "Stok ditambah",
            subtitle = "${existing.ingredientName} · $placeText (+$packageQuantity ${existing.purchaseUnit})",
            amountOrDelta = "+${Ingredient.formatNumber(addedUsage)} ${existing.usageUnit}",
            isNegativeDelta = false
        )

        return RepoResult.Success(updated)
    }

    fun deductStockForSale(
        deductions: Map<Int, Int>,
        saleNumber: String,
        userName: String,
        dateTimeLabel: String
    ): List<StockEffect> {
        if (deductions.isEmpty()) return emptyList()

        val effects = mutableListOf<StockEffect>()
        val newMovements = mutableListOf<StockMovement>()
        val updatedList = _ingredients.value.map { ingredient ->
            val used = deductions[ingredient.ingredientId] ?: 0
            if (used > 0) {
                val stockBefore = ingredient.currentStock
                val stockAfter = (stockBefore - used).coerceAtLeast(0)
                effects.add(
                    StockEffect(
                        ingredientId = ingredient.ingredientId,
                        ingredientName = ingredient.ingredientName,
                        usedQuantity = used,
                        usageUnit = ingredient.usageUnit,
                        stockAfter = stockAfter
                    )
                )
                newMovements.add(
                    StockMovement(
                        movementId = nextMovementId++,
                        ingredientId = ingredient.ingredientId,
                        movementType = StockMovementType.SALE,
                        quantity = -used,
                        stockBefore = stockBefore,
                        stockAfter = stockAfter,
                        referenceLabel = saleNumber,
                        userName = userName,
                        dateTimeLabel = dateTimeLabel,
                        description = "Pengurangan otomatis dari $saleNumber"
                    )
                )
                ingredient.copy(currentStock = stockAfter)
            } else {
                ingredient
            }
        }

        _ingredients.value = updatedList
        if (newMovements.isNotEmpty()) {
            _movements.value = newMovements + _movements.value
        }
        NotificationRepository.refresh()
        return effects
    }

    fun receivePurchaseOrderStock(
        details: List<PurchaseOrderDetail>,
        orderNumber: String,
        userName: String,
        dateTimeLabel: String
    ) {
        if (details.isEmpty()) return
        val detailByIngredient = details.associateBy { it.ingredientId }
        val newMovements = mutableListOf<StockMovement>()

        val updatedList = _ingredients.value.map { ingredient ->
            val detail = detailByIngredient[ingredient.ingredientId]
            if (detail != null) {
                val addedUsage = detail.totalUsageQuantity
                val stockBefore = ingredient.currentStock
                val stockAfter = stockBefore + addedUsage
                newMovements.add(
                    StockMovement(
                        movementId = nextMovementId++,
                        ingredientId = ingredient.ingredientId,
                        movementType = StockMovementType.PURCHASE,
                        quantity = addedUsage,
                        stockBefore = stockBefore,
                        stockAfter = stockAfter,
                        referenceLabel = orderNumber,
                        userName = userName,
                        dateTimeLabel = dateTimeLabel,
                        description = "Penerimaan $orderNumber (+${detail.quantity} ${detail.purchaseUnit})"
                    )
                )
                ingredient.copy(
                    currentStock = stockAfter,
                    packagePrice = detail.packagePriceSnapshot
                )
            } else {
                ingredient
            }
        }

        _ingredients.value = updatedList
        if (newMovements.isNotEmpty()) {
            _movements.value = newMovements + _movements.value
        }
        NotificationRepository.refresh()
    }

    fun applyStockCount(
        entries: List<StockCountEntry>,
        reason: String,
        description: String?,
        userId: Int,
        userName: String,
        dateTimeLabel: String
    ): RepoResult<StockCountRecord> {
        if (entries.any { it.countedWholePackages < 0 }) {
            return RepoResult.Error("Jumlah kemasan fisik tidak boleh negatif.")
        }

        val discrepancies = entries.filter { it.isDiscrepancy }
        if (discrepancies.isEmpty()) {
            return RepoResult.Error("Tidak ada selisih stok yang perlu disesuaikan.")
        }

        val cleanReason = reason.trim().ifEmpty { "Selisih pemeriksaan fisik" }
        val cleanDesc = description?.trim()?.ifEmpty { null }
        val discrepancyById = discrepancies.associateBy { it.ingredient.ingredientId }
        val adjustments = mutableListOf<StockCountAdjustment>()
        val newMovements = mutableListOf<StockMovement>()

        val updatedList = _ingredients.value.map { ing ->
            val entry = discrepancyById[ing.ingredientId]
            if (entry != null) {
                val stockBefore = ing.currentStock
                val stockAfter = entry.physicalStock.coerceAtLeast(0)
                val delta = stockAfter - stockBefore
                adjustments.add(
                    StockCountAdjustment(
                        ingredientId = ing.ingredientId,
                        ingredientName = ing.ingredientName,
                        usageUnit = ing.usageUnit,
                        stockBefore = stockBefore,
                        stockAfter = stockAfter,
                        delta = delta
                    )
                )
                newMovements.add(
                    StockMovement(
                        movementId = nextMovementId++,
                        ingredientId = ing.ingredientId,
                        movementType = StockMovementType.ADJUSTMENT,
                        quantity = delta,
                        stockBefore = stockBefore,
                        stockAfter = stockAfter,
                        referenceLabel = cleanReason,
                        userName = userName,
                        dateTimeLabel = dateTimeLabel,
                        description = cleanDesc ?: cleanReason
                    )
                )
                ing.copy(currentStock = stockAfter)
            } else {
                ing
            }
        }

        _ingredients.value = updatedList
        _movements.value = newMovements + _movements.value
        NotificationRepository.refresh()

        for (adj in adjustments) {
            val sign = if (adj.delta >= 0) "+" else "-"
            val absDelta = kotlin.math.abs(adj.delta)
            ActivityHistoryRepository.record(
                userId = userId,
                userName = userName,
                activityType = ActivityType.STOCK,
                title = "Stok disesuaikan",
                subtitle = "${adj.ingredientName} · $cleanReason",
                amountOrDelta = "$sign${Ingredient.formatNumber(absDelta)} ${adj.usageUnit}",
                isNegativeDelta = adj.delta < 0
            )
        }

        return RepoResult.Success(
            StockCountRecord(
                countId = nextStockCountId++,
                userName = userName,
                dateTimeLabel = dateTimeLabel,
                reason = cleanReason,
                description = cleanDesc,
                adjustments = adjustments
            )
        )
    }

    fun resetForTesting() {
        _ingredients.value = seedIngredients()
        _movements.value = seedMovements()
        nextIngredientId = 5
        nextMovementId = 10
    }

    private fun seedIngredients(): List<Ingredient> = emptyList()

    private fun seedMovements(): List<StockMovement> = emptyList()
}
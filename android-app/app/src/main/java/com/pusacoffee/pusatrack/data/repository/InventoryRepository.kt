package com.pusacoffee.pusatrack.data.repository

import android.content.Context
import android.util.Log
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.ActivityType
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.IngredientUpsertRequest
import com.pusacoffee.pusatrack.data.model.ProcurementType
import com.pusacoffee.pusatrack.data.model.PurchaseOrderDetail
import com.pusacoffee.pusatrack.data.model.StockCountAdjustment
import com.pusacoffee.pusatrack.data.model.StockCountEntry
import com.pusacoffee.pusatrack.data.model.StockCountRecord
import com.pusacoffee.pusatrack.data.model.StockEffect
import com.pusacoffee.pusatrack.data.model.StockMovement
import com.pusacoffee.pusatrack.data.model.StockMovementType
import com.pusacoffee.pusatrack.data.model.StockStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class RepoResult<out T> {
    data class Success<T>(val data: T) : RepoResult<T>()
    data class Error(val message: String) : RepoResult<Nothing>()
}

/**
 * Shared repository for MS-1 Inventory (L10-L14).
 * Uses singleton state so changes propagate immediately across Inventory, Products (HPP), and Home.
 */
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

    suspend fun fetchIngredientsFromApi(
        context: Context? = null,
        status: String? = null,
        query: String? = null
    ): RepoResult<List<Ingredient>> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }

        if (apiService == null) {
            val msg = "RetrofitClient belum terinisialisasi"
            Log.e(TAG, "GET ingredients gagal -> $msg")
            return RepoResult.Error(msg)
        }

        return try {
            val response = apiService.getIngredients(status = status, query = query)
            if (!response.isSuccessful) {
                val errBody = response.errorBody()?.string()
                val msg = "HTTP ${response.code()}: ${errBody ?: response.message()}"
                Log.e(TAG, "GET ingredients gagal -> $msg")
                return RepoResult.Error(msg)
            }

            val body = response.body()
            if (body == null) {
                val msg = "Response body null saat GET ingredients (cek struktur JSON / deserialisasi)"
                Log.e(TAG, "GET ingredients gagal -> $msg")
                return RepoResult.Error(msg)
            }

            if (!body.isSuccess) {
                val msg = body.message ?: "API mengembalikan status bukan success"
                Log.e(TAG, "GET ingredients gagal -> $msg")
                return RepoResult.Error(msg)
            }

            val items = body.data.orEmpty()
            _ingredients.value = items
            NotificationRepository.refresh()
            Log.d(TAG, "GET ingredients sukses, jumlah item: ${items.size}")
            RepoResult.Success(items)
        } catch (e: Exception) {
            val msg = "Error GET ingredients: ${e.javaClass.simpleName} - ${e.message}"
            Log.e(TAG, msg, e)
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
        context: Context? = null
    ): RepoResult<Ingredient> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("RetrofitClient belum terinisialisasi").also {
                Log.e(TAG, "POST ingredients gagal -> RetrofitClient null")
            }

        val trimmedName = name.trim()
        val request = IngredientUpsertRequest(
            ingredientName = trimmedName,
            purchaseUnit = purchaseUnit.trim(),
            usageUnit = usageUnit.trim(),
            packageSize = packageSize,
            packagePrice = packagePrice,
            minimumStockPackages = minimumStockPackages,
            procurementType = procurementType,
            openingStockPackages = openingStockPackages
        )

        return try {
            val response = apiService.createIngredient(request)
            if (!response.isSuccessful) {
                val errBody = response.errorBody()?.string()
                val msg = "HTTP ${response.code()}: ${errBody ?: response.message()}"
                Log.e(TAG, "POST ingredients gagal -> $msg")
                return RepoResult.Error(msg)
            }

            val body = response.body()
            if (body == null || !body.isSuccess) {
                val msg = body?.message ?: "Response POST ingredients tidak valid"
                Log.e(TAG, "POST ingredients gagal -> $msg")
                return RepoResult.Error(msg)
            }

            // Sinkronkan ulang dari GET agar current_stock, minimum_stock, dan unit_cost sesuai DB
            fetchIngredientsFromApi(context)

            val created = body.data
                ?: _ingredients.value.lastOrNull {
                    it.ingredientName.equals(trimmedName, ignoreCase = true)
                }
                ?: return RepoResult.Error("Data bahan tersimpan, tetapi respons data kosong dari server.")

            Log.d(
                TAG,
                "POST ingredients sukses -> id=${created.ingredientId}, name=${created.ingredientName}, stock=${created.currentStock}, minPkg=${created.minimumStockPackages}, price=${created.packagePrice}"
            )
            RepoResult.Success(created)
        } catch (e: Exception) {
            val msg = "Error POST ingredients: ${e.javaClass.simpleName} - ${e.message}"
            Log.e(TAG, msg, e)
            RepoResult.Error(msg)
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
        context: Context? = null
    ): RepoResult<Ingredient> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("RetrofitClient belum terinisialisasi").also {
                Log.e(TAG, "PUT ingredients/$ingredientId gagal -> RetrofitClient null")
            }

        val trimmedName = name.trim()
        val request = IngredientUpsertRequest(
            ingredientName = trimmedName,
            purchaseUnit = purchaseUnit.trim(),
            usageUnit = usageUnit.trim(),
            packageSize = packageSize,
            packagePrice = packagePrice,
            minimumStockPackages = minimumStockPackages,
            procurementType = procurementType,
            openingStockPackages = 0
        )

        return try {
            val response = apiService.updateIngredient(ingredientId, request)
            if (!response.isSuccessful) {
                val errBody = response.errorBody()?.string()
                val msg = "HTTP ${response.code()}: ${errBody ?: response.message()}"
                Log.e(TAG, "PUT ingredients/$ingredientId gagal -> $msg")
                return RepoResult.Error(msg)
            }

            val body = response.body()
            if (body == null || !body.isSuccess) {
                val msg = body?.message ?: "Response PUT ingredients tidak valid"
                Log.e(TAG, "PUT ingredients/$ingredientId gagal -> $msg")
                return RepoResult.Error(msg)
            }

            // Sinkronkan ulang dari GET agar nilai terbaru di DB langsung terbaca
            fetchIngredientsFromApi(context)

            val updated = body.data
                ?: getIngredientById(ingredientId)
                ?: return RepoResult.Error("Perubahan tersimpan, tetapi respons data kosong dari server.")

            Log.d(
                TAG,
                "PUT ingredients/$ingredientId sukses -> name=${updated.ingredientName}, stock=${updated.currentStock}, minPkg=${updated.minimumStockPackages}, price=${updated.packagePrice}"
            )
            RepoResult.Success(updated)
        } catch (e: Exception) {
            val msg = "Error PUT ingredients/$ingredientId: ${e.javaClass.simpleName} - ${e.message}"
            Log.e(TAG, msg, e)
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

        // Current stock is NEVER changed in Edit Bahan (L14 rule).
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

    /**
     * Atomically deducts ingredient stock for a confirmed sale (R-02) and writes SALE StockMovements.
     */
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

    /**
     * Atomically receives a purchase order: increases currentStock by quantity * packageSizeSnapshot,
     * updates packagePrice (HPP) from snapshot, and records PURCHASE StockMovements.
     */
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

    /**
     * Applies physical stock count (M6d, L15-L16).
     * Only ingredients with delta != 0 are updated, recorded as ADJUSTMENT movements, and logged to ActivityHistory.
     */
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
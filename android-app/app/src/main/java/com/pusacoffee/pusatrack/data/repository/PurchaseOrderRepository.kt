package com.pusacoffee.pusatrack.data.repository

import android.content.Context
import android.util.Log
import com.pusacoffee.pusatrack.data.api.ApiResponse
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.ActivityType
import com.pusacoffee.pusatrack.data.model.CreatePurchaseOrderItemRequest
import com.pusacoffee.pusatrack.data.model.CreatePurchaseOrderRequest
import com.pusacoffee.pusatrack.data.model.LeadTimeFormatter
import com.pusacoffee.pusatrack.data.model.LeadTimeStats
import com.pusacoffee.pusatrack.data.model.OrderStatus
import com.pusacoffee.pusatrack.data.model.ProcurementType
import com.pusacoffee.pusatrack.data.model.PurchaseOrder
import com.pusacoffee.pusatrack.data.model.PurchaseOrderDetail
import com.pusacoffee.pusatrack.data.model.ReceiveOrderRequest
import com.pusacoffee.pusatrack.utils.DateFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PurchaseOrderRepository {

    private const val TAG = "PurchaseOrderRepository"

    private val _orders = MutableStateFlow(seedOrders())
    val orders: StateFlow<List<PurchaseOrder>> = _orders.asStateFlow()

    private var nextOrderId = 15

    fun getAllOrders(): List<PurchaseOrder> = _orders.value

    fun getOrderById(orderId: Int): PurchaseOrder? =
        _orders.value.find { it.orderId == orderId }

    fun getActiveOrders(): List<PurchaseOrder> =
        _orders.value.filter { it.status == OrderStatus.ORDERED }

    fun getReceivedOrders(): List<PurchaseOrder> =
        _orders.value.filter { it.status == OrderStatus.RECEIVED }

    fun getLeadTimeStats(): LeadTimeStats {
        val completed = _orders.value.mapNotNull {
            if (it.status == OrderStatus.RECEIVED) it.leadTimeSeconds else null
        }
        if (completed.isEmpty()) {
            return LeadTimeStats(0L, 0L, 0L, 0)
        }
        return LeadTimeStats(
            avgSeconds = completed.sum() / completed.size,
            fastestSeconds = completed.min(),
            slowestSeconds = completed.max(),
            completedCount = completed.size
        )
    }

    private fun parseDateMillis(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val patterns = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd")
        for (pattern in patterns) {
            try {
                val parsed = SimpleDateFormat(pattern, Locale.getDefault()).apply {
                    timeZone = DateFormatter.WITA_TIMEZONE
                }.parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Coba format berikutnya
            }
        }
        return 0L
    }

    private fun normalizeRemoteOrder(raw: PurchaseOrder, fallbackOrderDate: String? = null): PurchaseOrder {
        val safeId = raw.orderId.takeIf { it > 0 } ?: (nextOrderId++)
        val safeCode = runCatching { raw.orderNumber }.getOrNull()
            ?.takeIf { !it.isNullOrBlank() }
            ?: String.format("PSN-%03d", safeId)

        val orderMillis = if (raw.orderDateMillis > 0L) {
            raw.orderDateMillis
        } else {
            parseDateMillis(fallbackOrderDate).takeIf { it > 0L } ?: System.currentTimeMillis()
        }
        val orderDate = Date(orderMillis)

        val safeOrderDateLabel = runCatching { raw.orderDateLabel }.getOrNull()
            ?.takeIf { !it.isNullOrBlank() }
            ?: DateFormatter.formatDate(orderDate)
        val safeOrderTimeLabel = runCatching { raw.orderTimeLabel }.getOrNull()
            ?.takeIf { !it.isNullOrBlank() }
            ?: DateFormatter.formatTime(orderDate)

        val safeDetails = runCatching { raw.details }.getOrNull().orEmpty()

        return raw.copy(
            orderId = safeId,
            orderNumber = safeCode,
            supplierName = raw.supplierName.ifBlank { "Pemasok" },
            userName = runCatching { raw.userName }.getOrNull()?.takeIf { !it.isNullOrBlank() } ?: "Karyawan",
            orderDateMillis = orderMillis,
            orderDateLabel = safeOrderDateLabel,
            orderTimeLabel = safeOrderTimeLabel,
            details = safeDetails
        )
    }

    suspend fun syncOrdersFromApi(context: Context? = null): RepoResult<List<PurchaseOrder>> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.getPurchaseOrders()
            val body = response.body()
            if (response.isSuccessful && body?.isSuccess == true && body.data != null) {
                val normalized = body.data.map { normalizeRemoteOrder(it) }
                _orders.value = normalized
                val maxId = normalized.maxOfOrNull { it.orderId } ?: 14
                if (maxId >= nextOrderId) {
                    nextOrderId = maxId + 1
                }
                NotificationRepository.refresh()
                RepoResult.Success(normalized)
            } else {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memuat daftar purchase order"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "syncOrdersFromApi error: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server.")
        }
    }

    fun createOrder(
        supplierName: String,
        orderDateMillis: Long,
        items: Map<Int, Int>,
        userId: Int,
        userName: String
    ): RepoResult<PurchaseOrder> {
        val trimmedSupplier = supplierName.trim()
        if (trimmedSupplier.isEmpty()) {
            return RepoResult.Error("Nama pemasok wajib diisi.")
        }
        if (items.isEmpty()) {
            return RepoResult.Error("Pilih minimal 1 bahan baku untuk dipesan.")
        }

        val details = mutableListOf<PurchaseOrderDetail>()
        for ((ingredientId, qty) in items) {
            if (qty < 1) {
                return RepoResult.Error("Jumlah kemasan tiap bahan minimal 1.")
            }
            val ingredient = InventoryRepository.getIngredientById(ingredientId)
                ?: return RepoResult.Error("Bahan baku tidak ditemukan.")
            if (ingredient.procurementType != ProcurementType.SUPPLIED) {
                return RepoResult.Error(
                    "\"${ingredient.ingredientName}\" adalah bahan Beli langsung. Gunakan Tambah stok di Detail Bahan."
                )
            }
            details.add(
                PurchaseOrderDetail(
                    ingredientId = ingredient.ingredientId,
                    ingredientName = ingredient.ingredientName,
                    purchaseUnit = ingredient.purchaseUnit,
                    usageUnit = ingredient.usageUnit,
                    quantity = qty,
                    packageSizeSnapshot = ingredient.packageSize,
                    packagePriceSnapshot = ingredient.packagePrice
                )
            )
        }

        val orderId = nextOrderId++
        val orderNumber = String.format("PSN-%03d", orderId)
        val orderDate = Date(orderDateMillis)
        val dateLabel = DateFormatter.formatDate(orderDate)
        val timeLabel = DateFormatter.formatTime(orderDate)

        val order = PurchaseOrder(
            orderId = orderId,
            orderNumber = orderNumber,
            supplierName = trimmedSupplier,
            userId = userId,
            userName = userName,
            orderDateMillis = orderDateMillis,
            orderDateLabel = dateLabel,
            orderTimeLabel = timeLabel,
            receivedAtMillis = null,
            receivedDateLabel = null,
            status = OrderStatus.ORDERED,
            leadTimeSeconds = null,
            details = details
        )

        _orders.value = listOf(order) + _orders.value
        NotificationRepository.refresh()

        ActivityHistoryRepository.record(
            userId = userId,
            userName = userName,
            activityType = ActivityType.ORDER,
            title = "Pesanan $orderNumber dibuat",
            subtitle = "$trimmedSupplier · ${details.size} bahan baku (${order.totalPackages} kemasan)",
            amountOrDelta = orderNumber,
            isNegativeDelta = false,
            timestampMillis = orderDateMillis
        )

        return RepoResult.Success(order)
    }

    suspend fun createOrderToApi(
        supplierName: String,
        orderDateMillis: Long,
        items: Map<Int, Int>,
        userId: Int,
        userName: String,
        context: Context? = null
    ): RepoResult<PurchaseOrder> {
        val localResult = createOrder(supplierName, orderDateMillis, items, userId, userName)
        if (localResult !is RepoResult.Success) return localResult

        val createdOrder = localResult.data
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Success(createdOrder)

        val formattedDate = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).apply {
            timeZone = DateFormatter.WITA_TIMEZONE
        }.format(Date(orderDateMillis))

        return try {
            val request = CreatePurchaseOrderRequest(
                supplierName = createdOrder.supplierName,
                orderDate = formattedDate,
                items = createdOrder.details.map {
                    CreatePurchaseOrderItemRequest(
                        ingredientId = it.ingredientId,
                        quantity = it.quantity
                    )
                }
            )
            val response = apiService.createPurchaseOrder(request)
            val body = response.body()
            if (response.isSuccessful && body?.isSuccess == true) {
                syncOrdersFromApi(context)
            }
            val synced = getOrderById(createdOrder.orderId)
                ?: _orders.value.firstOrNull { it.supplierName == createdOrder.supplierName }
                ?: createdOrder
            RepoResult.Success(synced)
        } catch (e: Exception) {
            Log.e(TAG, "createOrderToApi sync warning: ${e.localizedMessage}", e)
            RepoResult.Success(createdOrder)
        }
    }

    fun receiveOrder(
        orderId: Int,
        receivedAtMillis: Long,
        confirmedMatch: Boolean,
        userId: Int,
        userName: String
    ): RepoResult<PurchaseOrder> {
        val existing = getOrderById(orderId)
            ?: return RepoResult.Error("Pesanan tidak ditemukan.")

        if (existing.status == OrderStatus.RECEIVED) {
            return RepoResult.Error("Pesanan ${existing.orderNumber} sudah dikonfirmasi diterima.")
        }
        if (!confirmedMatch) {
            return RepoResult.Error("Centang konfirmasi kesesuaian jumlah dan ukuran kemasan terlebih dahulu.")
        }
        if (receivedAtMillis < existing.orderDateMillis) {
            return RepoResult.Error("Waktu terima tidak boleh sebelum waktu pemesanan.")
        }

        val leadTimeSeconds = (receivedAtMillis - existing.orderDateMillis) / 1000L
        val receivedDate = Date(receivedAtMillis)
        val receivedDateLabel = DateFormatter.formatDate(receivedDate)
        val receivedTimeLabel = DateFormatter.formatTime(receivedDate)
        val dateTimeLabel = "$receivedDateLabel · $receivedTimeLabel"

        InventoryRepository.receivePurchaseOrderStock(
            details = existing.details,
            orderNumber = existing.orderNumber,
            userName = userName,
            dateTimeLabel = dateTimeLabel
        )

        val updated = existing.copy(
            receivedAtMillis = receivedAtMillis,
            receivedDateLabel = receivedDateLabel,
            status = OrderStatus.RECEIVED,
            leadTimeSeconds = leadTimeSeconds
        )

        _orders.value = _orders.value.map {
            if (it.orderId == orderId) updated else it
        }
        NotificationRepository.refresh()

        ActivityHistoryRepository.record(
            userId = userId,
            userName = userName,
            activityType = ActivityType.ORDER,
            title = "Penerimaan ${existing.orderNumber} dikonfirmasi",
            subtitle = "Lead time ${LeadTimeFormatter.formatLong(leadTimeSeconds)} · ${existing.details.size} bahan diterima",
            amountOrDelta = LeadTimeFormatter.formatShort(leadTimeSeconds),
            isNegativeDelta = false,
            timestampMillis = receivedAtMillis
        )

        return RepoResult.Success(updated)
    }

    suspend fun receiveOrderToApi(
        orderId: Int,
        receivedAtMillis: Long,
        confirmedMatch: Boolean,
        userId: Int,
        userName: String,
        context: Context? = null
    ): RepoResult<PurchaseOrder> {
        val localRes = receiveOrder(orderId, receivedAtMillis, confirmedMatch, userId, userName)
        if (localRes !is RepoResult.Success) return localRes

        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Success(localRes.data)

        val formattedReceivedAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).apply {
            timeZone = DateFormatter.WITA_TIMEZONE
        }.format(Date(receivedAtMillis))

        return try {
            val response = apiService.receivePurchaseOrder(
                id = orderId,
                request = ReceiveOrderRequest(
                    receivedAt = formattedReceivedAt,
                    confirmedMatch = confirmedMatch
                )
            )
            val body = response.body()
            if (response.isSuccessful && body?.isSuccess == true) {
                InventoryRepository.fetchIngredientsFromApi(context)
                syncOrdersFromApi(context)
            }
            RepoResult.Success(getOrderById(orderId) ?: localRes.data)
        } catch (e: Exception) {
            Log.e(TAG, "receiveOrderToApi sync warning: ${e.localizedMessage}", e)
            RepoResult.Success(localRes.data)
        }
    }

    fun resetForTesting() {
        _orders.value = seedOrders()
        nextOrderId = 15
    }

    private fun seedOrders(): List<PurchaseOrder> = emptyList()
}
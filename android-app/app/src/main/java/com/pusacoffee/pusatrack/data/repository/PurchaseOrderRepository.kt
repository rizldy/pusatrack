package com.pusacoffee.pusatrack.data.repository

import com.pusacoffee.pusatrack.data.model.ActivityType
import com.pusacoffee.pusatrack.data.model.LeadTimeFormatter
import com.pusacoffee.pusatrack.data.model.LeadTimeStats
import com.pusacoffee.pusatrack.data.model.OrderStatus
import com.pusacoffee.pusatrack.data.model.ProcurementType
import com.pusacoffee.pusatrack.data.model.PurchaseOrder
import com.pusacoffee.pusatrack.data.model.PurchaseOrderDetail
import com.pusacoffee.pusatrack.utils.DateFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Date

/**
 * Shared singleton repository for Purchase Orders & Lead Time Monitoring (M7, L17-L22).
 */
object PurchaseOrderRepository {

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

    /**
     * Creates a new central purchase order.
     * Validates: >= 1 item, qty >= 1, and ONLY SUPPLIED ingredients allowed.
     * Stock is NOT increased yet until receiveOrder() is confirmed.
     */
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

    /**
     * Confirms receipt of an ordered purchase order:
     * - Rejects already-RECEIVED orders (409 conflict rule)
     * - Validates confirmedMatch == true and receivedAtMillis >= orderDateMillis
     * - Computes leadTimeSeconds, increases stock & updates HPP in InventoryRepository
     * - Records PURCHASE stock movements and ActivityHistory entry
     */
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

        // Update stock & HPP atomically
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

    fun resetForTesting() {
        _orders.value = seedOrders()
        nextOrderId = 15
    }

    private fun seedOrders(): List<PurchaseOrder> = emptyList()
}

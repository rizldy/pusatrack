package com.pusacoffee.pusatrack.data.repository

import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.AppNotification
import com.pusacoffee.pusatrack.data.model.LeadTimeFormatter
import com.pusacoffee.pusatrack.data.model.NotificationType
import com.pusacoffee.pusatrack.data.model.StockStatus
import com.pusacoffee.pusatrack.utils.DateFormatter
import java.util.Date
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Operational Notification repository (M5, L09).
 * Dynamically evaluates low/out-of-stock ingredients (TC-12) and purchase order statuses.
 */
object NotificationRepository {

    private val readIds = mutableSetOf<String>()

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val fallbackTimeLabel = runCatching { DateFormatter.formatDate(Date()) }
            .getOrNull()
            ?.takeIf { !it.isNullOrBlank() }
            ?: "Hari ini"
        val list = mutableListOf<AppNotification>()

        // 1. Evaluate ingredient stock alerts (TC-12: currentStock <= minimumStock)
        for (ing in InventoryRepository.getAllIngredients().filter { it.isActive }) {
            when (ing.stockStatus) {
                StockStatus.OUT -> {
                    val id = "stock_out_${ing.ingredientId}"
                    list.add(
                        AppNotification(
                            id = id,
                            type = NotificationType.OUT_OF_STOCK,
                            title = "${ing.ingredientName} habis",
                            message = "Stok 0 ${ing.usageUnit} (batas min. ${ing.minimumStockPackages} ${ing.purchaseUnit}). Segera lakukan pengadaan.",
                            timeLabel = "Stok Kritis",
                            isRead = id in readIds,
                            targetIngredientId = ing.ingredientId
                        )
                    )
                }

                StockStatus.LOW -> {
                    val id = "stock_low_${ing.ingredientId}"
                    list.add(
                        AppNotification(
                            id = id,
                            type = NotificationType.LOW_STOCK,
                            title = "Stok ${ing.ingredientName} menipis",
                            message = "Sisa ${ing.formatCurrentStockUsage()} (${ing.formatPackageBreakdown()}), batas min. ${ing.minimumStockPackages} ${ing.purchaseUnit}.",
                            timeLabel = "Perlu Distok",
                            isRead = id in readIds,
                            targetIngredientId = ing.ingredientId
                        )
                    )
                }

                StockStatus.SAFE -> {
                    readIds.remove("stock_low_${ing.ingredientId}")
                    readIds.remove("stock_out_${ing.ingredientId}")
                }
            }
        }

        // 2. Evaluate active purchase orders
        for (order in PurchaseOrderRepository.getActiveOrders()) {
            val id = "order_pending_${order.orderId}"
            val safeMillis = runCatching { order.orderDateMillis }.getOrDefault(0L)
            val baseMillis = if (safeMillis > 0L) {
                safeMillis
            } else {
                System.currentTimeMillis()
            }
            val elapsedSec = ((System.currentTimeMillis() - baseMillis) / 1000L)
                .coerceAtLeast(60L)
            val safeOrderTime = runCatching { order.orderDateLabel }
                .getOrNull()
                ?.takeIf { !it.isNullOrBlank() }
                ?: fallbackTimeLabel
            val orderCode = runCatching { order.orderNumber }
                .getOrNull()
                ?.takeIf { !it.isNullOrBlank() }
                ?: "PSN-${order.orderId}"
            val supplier = runCatching { order.supplierName }
                .getOrNull()
                ?.takeIf { !it.isNullOrBlank() }
                ?: "Pemasok"

            list.add(
                AppNotification(
                    id = id,
                    type = NotificationType.ORDER_PENDING,
                    title = "Pesanan $orderCode sedang berjalan",
                    message = "$supplier · berjalan ${LeadTimeFormatter.formatShort(elapsedSec)}. Konfirmasi saat barang tiba.",
                    timeLabel = safeOrderTime,
                    isRead = id in readIds,
                    targetOrderId = order.orderId
                )
            )
        }

        // 3. Most recent received order (informational)
        PurchaseOrderRepository.getReceivedOrders().firstOrNull()?.let { recent ->
            val id = "order_received_${recent.orderId}"
            val safeReceivedLabel = runCatching { recent.receivedDateLabel }
                .getOrNull()
                ?.takeIf { !it.isNullOrBlank() }
                ?: runCatching { recent.orderDateLabel }
                    .getOrNull()
                    ?.takeIf { !it.isNullOrBlank() }
                ?: fallbackTimeLabel
            val orderCode = runCatching { recent.orderNumber }
                .getOrNull()
                ?.takeIf { !it.isNullOrBlank() }
                ?: "PSN-${recent.orderId}"

            list.add(
                AppNotification(
                    id = id,
                    type = NotificationType.ORDER_RECEIVED,
                    title = "Pesanan $orderCode telah diterima",
                    message = "Lead time ${LeadTimeFormatter.formatLong(recent.leadTimeSeconds ?: 0L)}. Stok telah diperbarui.",
                    timeLabel = safeReceivedLabel,
                    isRead = true,
                    targetOrderId = recent.orderId
                )
            )
        }

        _notifications.value = list
        _unreadCount.value = list.count { !it.isRead }
    }

    fun markAsRead(notificationId: String) {
        readIds.add(notificationId)
        refresh()
    }

    fun markAllAsRead() {
        _notifications.value.forEach { readIds.add(it.id) }
        refresh()
    }

    suspend fun fetchNotificationsFromApi(): RepoResult<List<AppNotification>> {
        val apiService = RetrofitClient.getInstance()
            ?: return RepoResult.Success(_notifications.value)
        return try {
            val response = apiService.getNotifications()
            val body = response.body()
            if (response.isSuccessful && body?.isSuccess == true && body.data != null) {
                val sanitized = body.data.map { item ->
                    val safeTime = runCatching { item.timeLabel }
                        .getOrNull()
                        ?.takeIf { !it.isNullOrBlank() }
                        ?: "Baru saja"
                    item.copy(timeLabel = safeTime)
                }
                _notifications.value = sanitized
                _unreadCount.value = sanitized.count { !it.isRead }
                RepoResult.Success(sanitized)
            } else {
                RepoResult.Success(_notifications.value)
            }
        } catch (_: Exception) {
            RepoResult.Success(_notifications.value)
        }
    }

    fun resetForTesting() {
        readIds.clear()
        refresh()
    }
}
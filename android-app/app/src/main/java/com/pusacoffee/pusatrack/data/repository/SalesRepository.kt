package com.pusacoffee.pusatrack.data.repository

import android.content.Context
import android.util.Log
import com.pusacoffee.pusatrack.data.api.ApiResponse
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.ActivityType
import com.pusacoffee.pusatrack.data.model.CreateSaleItemRequest
import com.pusacoffee.pusatrack.data.model.CreateSaleRequest
import com.pusacoffee.pusatrack.data.model.PaymentMethod
import com.pusacoffee.pusatrack.data.model.Sale
import com.pusacoffee.pusatrack.data.model.SaleDetail
import com.pusacoffee.pusatrack.data.model.SaleStatus
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.DateFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared repository for Cashier Sales (L03-L06 & L08).
 * Confirmed sales are strictly immutable (R-06): no edit, cancel, or delete methods.
 */
object SalesRepository {

    private const val TAG = "SalesRepository"

    private val _sales = MutableStateFlow<List<Sale>>(emptyList())
    val sales: StateFlow<List<Sale>> = _sales.asStateFlow()

    private val _dashboardSummaryOverride = MutableStateFlow<TodaySalesSummary?>(null)
    val dashboardSummaryOverride: StateFlow<TodaySalesSummary?> = _dashboardSummaryOverride.asStateFlow()

    private var nextSaleId = 16

    fun getAllSales(): List<Sale> = _sales.value

    fun getSaleById(saleId: Int): Sale? =
        _sales.value.find { it.saleId == saleId }

    fun getLatestSale(): Sale? = _sales.value.firstOrNull()

    fun getTodaySummary(): TodaySalesSummary {
        val todayLabel = DateFormatter.formatDate(Date())
        val todaySales = _sales.value.filter {
            it.status == SaleStatus.CONFIRMED &&
                    (it.confirmedDateLabel == todayLabel || it.confirmedDateLabel.isBlank())
        }

        if (todaySales.isNotEmpty()) {
            val cashTotal = todaySales
                .filter { it.paymentMethod == PaymentMethod.CASH }
                .sumOf { it.totalAmount }
            val qrisTotal = todaySales
                .filter { it.paymentMethod == PaymentMethod.QRIS }
                .sumOf { it.totalAmount }
            return TodaySalesSummary(
                totalAmount = cashTotal + qrisTotal,
                transactionCount = todaySales.size,
                cashAmount = cashTotal,
                qrisAmount = qrisTotal,
                latestSale = todaySales.firstOrNull() ?: _sales.value.firstOrNull()
            )
        }

        val overrideSummary = _dashboardSummaryOverride.value
        return if (overrideSummary != null) {
            overrideSummary.copy(
                latestSale = overrideSummary.latestSale ?: _sales.value.firstOrNull()
            )
        } else {
            TodaySalesSummary(
                totalAmount = 0L,
                transactionCount = 0,
                cashAmount = 0L,
                qrisAmount = 0L,
                latestSale = _sales.value.firstOrNull()
            )
        }
    }

    private fun normalizeSale(sale: Sale): Sale {
        val rawDateStr = sale.confirmedAt?.takeIf { it.isNotBlank() }
            ?: sale.saleDate?.takeIf { it.isNotBlank() }

        val parsedDate: Date? = rawDateStr?.let { str ->
            val patterns = listOf(
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd"
            )
            patterns.firstNotNullOfOrNull { pattern ->
                try {
                    SimpleDateFormat(pattern, Locale.getDefault()).apply {
                        timeZone = DateFormatter.WITA_TIMEZONE
                    }.parse(str)
                } catch (_: Exception) {
                    null
                }
            }
        }

        val resolvedMillis = if (sale.confirmedAtMillis > 0L) {
            sale.confirmedAtMillis
        } else {
            parsedDate?.time ?: 0L
        }

        val resolvedDateLabel = if (sale.confirmedDateLabel.isNotBlank()) {
            sale.confirmedDateLabel
        } else {
            parsedDate?.let { DateFormatter.formatDate(it) } ?: ""
        }

        val resolvedTimeLabel = if (sale.confirmedTimeLabel.isNotBlank()) {
            sale.confirmedTimeLabel
        } else {
            parsedDate?.let { DateFormatter.formatTime(it) } ?: ""
        }

        return sale.copy(
            confirmedAtMillis = resolvedMillis,
            confirmedDateLabel = resolvedDateLabel,
            confirmedTimeLabel = resolvedTimeLabel
        )
    }

    suspend fun syncSalesFromApi(context: Context? = null): RepoResult<List<Sale>> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.getSales()
            val body = response.body()
            if (response.isSuccessful && body != null && body.isSuccess && body.data != null) {
                val normalized = body.data
                    .map(::normalizeSale)
                    .sortedByDescending { it.confirmedAtMillis }
                _sales.value = normalized
                _dashboardSummaryOverride.value?.let { current ->
                    _dashboardSummaryOverride.value = current.copy(
                        latestSale = normalized.firstOrNull()
                    )
                }
                RepoResult.Success(normalized)
            } else {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memuat daftar transaksi penjualan"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "syncSalesFromApi exception: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server.")
        }
    }

    suspend fun syncTodaySummaryFromApi(
        date: String? = null,
        context: Context? = null
    ): RepoResult<TodaySalesSummary> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.getDashboardSummary(date = date)
            val body = response.body()
            if (response.isSuccessful && body != null && body.isSuccess && body.data != null) {
                val data = body.data
                val summary = TodaySalesSummary(
                    totalAmount = data.totalSales,
                    transactionCount = data.transactionCount,
                    cashAmount = data.cashSales,
                    qrisAmount = data.qrisSales,
                    latestSale = _sales.value.firstOrNull()
                )
                _dashboardSummaryOverride.value = summary
                RepoResult.Success(summary)
            } else {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memuat ringkasan penjualan"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "syncTodaySummaryFromApi exception: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server.")
        }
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

    suspend fun confirmSaleToApi(
        cartItems: Map<Int, Int>,
        paymentMethod: PaymentMethod,
        amountReceived: Long,
        userId: Int,
        userName: String,
        context: Context? = null
    ): RepoResult<Sale> {
        if (cartItems.isEmpty()) {
            return RepoResult.Error("Keranjang masih kosong. Pilih minimal 1 produk.")
        }

        val details = mutableListOf<SaleDetail>()
        val ingredientDeductions = linkedMapOf<Int, Int>()
        val requestItems = mutableListOf<CreateSaleItemRequest>()

        for ((productId, qty) in cartItems) {
            if (qty < 1) {
                return RepoResult.Error("Jumlah produk minimal 1.")
            }
            val product = ProductRepository.getProductById(productId)
                ?: return RepoResult.Error("Produk tidak ditemukan.")
            if (!product.isActive) {
                return RepoResult.Error("Produk \"${product.productName}\" sedang nonaktif dan tidak dapat dijual.")
            }

            val costSummary = ProductRepository.calculateProductCost(product)
            val subtotal = product.sellingPrice * qty
            details.add(
                SaleDetail(
                    productId = product.productId,
                    productName = product.productName,
                    quantity = qty,
                    sellingPriceSnapshot = product.sellingPrice,
                    hppSnapshot = costSummary.estimatedHpp,
                    subtotal = subtotal
                )
            )
            requestItems.add(
                CreateSaleItemRequest(
                    productId = product.productId,
                    quantity = qty
                )
            )

            for (recipe in product.recipes) {
                val totalNeeded = recipe.quantityRequired * qty
                if (totalNeeded > 0) {
                    ingredientDeductions[recipe.ingredientId] =
                        (ingredientDeductions[recipe.ingredientId] ?: 0) + totalNeeded
                }
            }
        }

        val totalAmount = details.sumOf { it.subtotal }
        val effectiveReceived: Long
        val changeAmount: Long

        if (paymentMethod == PaymentMethod.CASH) {
            if (amountReceived < totalAmount) {
                return RepoResult.Error("Uang diterima kurang dari total pembayaran.")
            }
            effectiveReceived = amountReceived
            changeAmount = amountReceived - totalAmount
        } else {
            effectiveReceived = totalAmount
            changeAmount = 0L
        }

        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        return try {
            val response = apiService.createSale(
                CreateSaleRequest(
                    paymentMethod = paymentMethod.apiValue,
                    amountReceived = effectiveReceived,
                    items = requestItems
                )
            )
            val body = response.body()
            if (!response.isSuccessful || body == null || !body.isSuccess) {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memproses transaksi penjualan"
                )
                Log.e(TAG, "POST sales gagal -> $msg")
                return RepoResult.Error(msg)
            }

            val nowMillis = System.currentTimeMillis()
            val nowDate = Date(nowMillis)
            val dateLabel = DateFormatter.formatDate(nowDate)
            val timeLabel = DateFormatter.formatTime(nowDate)

            val remoteSale = body.data
            val resolvedSaleId = remoteSale?.saleId?.takeIf { it > 0 } ?: nextSaleId++
            val resolvedSaleNumber = remoteSale?.saleNumber?.takeIf { it.isNotBlank() }
                ?: String.format("TRX-%04d", resolvedSaleId)
            val resolvedTotal = remoteSale?.totalAmount?.takeIf { it > 0L } ?: totalAmount
            val resolvedReceived = remoteSale?.amountReceived?.takeIf { it > 0L } ?: effectiveReceived
            val resolvedChange = if (paymentMethod == PaymentMethod.CASH) {
                (resolvedReceived - resolvedTotal).coerceAtLeast(0L)
            } else {
                0L
            }

            val stockEffects = InventoryRepository.deductStockForSale(
                deductions = ingredientDeductions,
                saleNumber = resolvedSaleNumber,
                userName = userName,
                dateTimeLabel = "$dateLabel · $timeLabel"
            )

            val sale = normalizeSale(
                (remoteSale ?: Sale(
                    saleId = resolvedSaleId,
                    saleNumber = resolvedSaleNumber,
                    userId = userId,
                    userName = userName,
                    paymentMethod = paymentMethod,
                    totalAmount = resolvedTotal,
                    amountReceived = resolvedReceived,
                    changeAmount = resolvedChange,
                    status = SaleStatus.CONFIRMED,
                    confirmedAtMillis = nowMillis,
                    confirmedDateLabel = dateLabel,
                    confirmedTimeLabel = timeLabel,
                    details = details,
                    stockEffects = stockEffects
                )).copy(
                    saleId = resolvedSaleId,
                    saleNumber = resolvedSaleNumber,
                    userId = if (remoteSale != null && remoteSale.userId > 0) remoteSale.userId else userId,
                    userName = remoteSale?.userName?.ifBlank { userName } ?: userName,
                    paymentMethod = remoteSale?.paymentMethod ?: paymentMethod,
                    totalAmount = resolvedTotal,
                    amountReceived = resolvedReceived,
                    changeAmount = resolvedChange,
                    status = remoteSale?.status ?: SaleStatus.CONFIRMED,
                    confirmedAtMillis = if (remoteSale != null && remoteSale.confirmedAtMillis > 0L) {
                        remoteSale.confirmedAtMillis
                    } else {
                        nowMillis
                    },
                    confirmedDateLabel = remoteSale?.confirmedDateLabel?.ifBlank { dateLabel } ?: dateLabel,
                    confirmedTimeLabel = remoteSale?.confirmedTimeLabel?.ifBlank { timeLabel } ?: timeLabel,
                    details = if (remoteSale?.details.isNullOrEmpty()) details else remoteSale.details,
                    stockEffects = if (remoteSale?.stockEffects.isNullOrEmpty()) stockEffects else remoteSale.stockEffects
                )
            )

            _sales.value = listOf(sale) + _sales.value.filterNot { it.saleId == sale.saleId }
            _dashboardSummaryOverride.value = null

            InventoryRepository.fetchIngredientsFromApi(context)

            val itemsSummary = sale.details.joinToString(", ") { "${it.productName} ×${it.quantity}" }
            ActivityHistoryRepository.record(
                userId = userId,
                userName = userName,
                activityType = ActivityType.SALE,
                title = "Transaksi dicatat",
                subtitle = "${sale.saleNumber} · ${sale.paymentMethod.displayLabel} · $itemsSummary",
                amountOrDelta = CurrencyFormatter.format(sale.totalAmount),
                isNegativeDelta = false,
                timestampMillis = sale.confirmedAtMillis,
                referenceSaleId = sale.saleId
            )

            RepoResult.Success(sale)
        } catch (e: Exception) {
            Log.e(TAG, "confirmSaleToApi exception: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server saat memproses transaksi.")
        }
    }

    /**
     * Atomically validates and confirms a sale locally.
     */
    fun confirmSale(
        cartItems: Map<Int, Int>,
        paymentMethod: PaymentMethod,
        amountReceived: Long,
        userId: Int,
        userName: String
    ): RepoResult<Sale> {
        if (cartItems.isEmpty()) {
            return RepoResult.Error("Keranjang masih kosong. Pilih minimal 1 produk.")
        }

        val details = mutableListOf<SaleDetail>()
        val ingredientDeductions = linkedMapOf<Int, Int>()

        for ((productId, qty) in cartItems) {
            if (qty < 1) {
                return RepoResult.Error("Jumlah produk minimal 1.")
            }
            val product = ProductRepository.getProductById(productId)
                ?: return RepoResult.Error("Produk tidak ditemukan.")
            if (!product.isActive) {
                return RepoResult.Error("Produk \"${product.productName}\" sedang nonaktif dan tidak dapat dijual.")
            }

            val costSummary = ProductRepository.calculateProductCost(product)
            val subtotal = product.sellingPrice * qty
            details.add(
                SaleDetail(
                    productId = product.productId,
                    productName = product.productName,
                    quantity = qty,
                    sellingPriceSnapshot = product.sellingPrice,
                    hppSnapshot = costSummary.estimatedHpp,
                    subtotal = subtotal
                )
            )

            for (recipe in product.recipes) {
                val totalNeeded = recipe.quantityRequired * qty
                if (totalNeeded > 0) {
                    ingredientDeductions[recipe.ingredientId] =
                        (ingredientDeductions[recipe.ingredientId] ?: 0) + totalNeeded
                }
            }
        }

        val totalAmount = details.sumOf { it.subtotal }
        val effectiveReceived: Long
        val changeAmount: Long

        if (paymentMethod == PaymentMethod.CASH) {
            if (amountReceived < totalAmount) {
                return RepoResult.Error("Uang diterima kurang dari total pembayaran.")
            }
            effectiveReceived = amountReceived
            changeAmount = amountReceived - totalAmount
        } else {
            effectiveReceived = totalAmount
            changeAmount = 0L
        }

        val saleId = nextSaleId++
        val saleNumber = String.format("TRX-%04d", saleId)
        val nowMillis = System.currentTimeMillis()
        val nowDate = Date(nowMillis)
        val dateLabel = DateFormatter.formatDate(nowDate)
        val timeLabel = DateFormatter.formatTime(nowDate)
        val dateTimeLabel = "$dateLabel · $timeLabel"

        val stockEffects = InventoryRepository.deductStockForSale(
            deductions = ingredientDeductions,
            saleNumber = saleNumber,
            userName = userName,
            dateTimeLabel = dateTimeLabel
        )

        val sale = Sale(
            saleId = saleId,
            saleNumber = saleNumber,
            userId = userId,
            userName = userName,
            paymentMethod = paymentMethod,
            totalAmount = totalAmount,
            amountReceived = effectiveReceived,
            changeAmount = changeAmount,
            status = SaleStatus.CONFIRMED,
            confirmedAtMillis = nowMillis,
            confirmedDateLabel = dateLabel,
            confirmedTimeLabel = timeLabel,
            details = details,
            stockEffects = stockEffects
        )

        _sales.value = listOf(sale) + _sales.value
        _dashboardSummaryOverride.value = null

        val itemsSummary = details.joinToString(", ") { "${it.productName} ×${it.quantity}" }
        ActivityHistoryRepository.record(
            userId = userId,
            userName = userName,
            activityType = ActivityType.SALE,
            title = "Transaksi dicatat",
            subtitle = "$saleNumber · ${paymentMethod.displayLabel} · $itemsSummary",
            amountOrDelta = CurrencyFormatter.format(totalAmount),
            isNegativeDelta = false,
            timestampMillis = nowMillis,
            referenceSaleId = saleId
        )

        return RepoResult.Success(sale)
    }

    fun resetForTesting() {
        _sales.value = emptyList()
        _dashboardSummaryOverride.value = null
        nextSaleId = 16
    }

    data class TodaySalesSummary(
        val totalAmount: Long,
        val transactionCount: Int,
        val cashAmount: Long,
        val qrisAmount: Long,
        val latestSale: Sale?
    )
}
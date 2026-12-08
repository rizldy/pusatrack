package com.pusacoffee.pusatrack.data.repository

import com.pusacoffee.pusatrack.data.model.ActivityType
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.PaymentMethod
import com.pusacoffee.pusatrack.data.model.Sale
import com.pusacoffee.pusatrack.data.model.SaleDetail
import com.pusacoffee.pusatrack.data.model.SaleStatus
import com.pusacoffee.pusatrack.data.model.StockEffect
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.DateFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Date

/**
 * Shared singleton repository for Cashier Sales (L03-L06 & L08).
 * Confirmed sales are strictly immutable (R-06): no edit, cancel, or delete methods.
 */
object SalesRepository {

    private val _sales = MutableStateFlow(seedSales())
    val sales: StateFlow<List<Sale>> = _sales.asStateFlow()

    private var nextSaleId = 16

    fun getAllSales(): List<Sale> = _sales.value

    fun getSaleById(saleId: Int): Sale? =
        _sales.value.find { it.saleId == saleId }

    fun getLatestSale(): Sale? = _sales.value.firstOrNull()

    fun getTodaySummary(): TodaySalesSummary {
        val todayLabel = DateFormatter.formatDate(Date())
        val todaySales = _sales.value.filter { it.confirmedDateLabel == todayLabel }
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

    /**
     * Atomically validates and confirms a sale:
     * 1. Validates non-empty cart, qty >= 1, active products, and cash amountReceived >= total.
     * 2. Captures sellingPriceSnapshot & hppSnapshot (R-03).
     * 3. Deducts ingredients in InventoryRepository & writes SALE StockMovements (R-02).
     * 4. Records immutable Sale & ActivityHistory entry (R-06, R-07).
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

        // Atomic stock deduction & StockMovement recording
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
        _sales.value = seedSales()
        nextSaleId = 16
    }

    data class TodaySalesSummary(
        val totalAmount: Long,
        val transactionCount: Int,
        val cashAmount: Long,
        val qrisAmount: Long,
        val latestSale: Sale?
    )

    private fun seedSales(): List<Sale> = emptyList()
}

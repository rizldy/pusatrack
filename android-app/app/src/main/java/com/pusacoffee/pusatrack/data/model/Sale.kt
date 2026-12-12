package com.pusacoffee.pusatrack.data.model

import com.google.gson.annotations.SerializedName

enum class PaymentMethod(val apiValue: String, val displayLabel: String) {
    @SerializedName("CASH")
    CASH("CASH", "Tunai"),

    @SerializedName("QRIS")
    QRIS("QRIS", "QRIS")
}

enum class SaleStatus(val apiValue: String, val displayLabel: String) {
    @SerializedName("CONFIRMED")
    CONFIRMED("CONFIRMED", "Terkonfirmasi")
}

data class SaleDetail(
    @SerializedName("product_id")
    val productId: Int = 0,
    @SerializedName("product_name")
    val productName: String = "",
    @SerializedName("quantity")
    val quantity: Int = 0,
    @SerializedName("selling_price_snapshot")
    val sellingPriceSnapshot: Long = 0L,
    @SerializedName("hpp_snapshot")
    val hppSnapshot: Long = 0L,
    @SerializedName("subtotal")
    val subtotal: Long = 0L
)

data class StockEffect(
    @SerializedName("ingredient_id")
    val ingredientId: Int = 0,
    @SerializedName("ingredient")
    val ingredientName: String = "",
    @SerializedName("used")
    val usedQuantity: Int = 0,
    @SerializedName("unit")
    val usageUnit: String = "",
    @SerializedName("stock_after")
    val stockAfter: Int = 0
)

data class Sale(
    @SerializedName("sale_id")
    val saleId: Int = 0,
    @SerializedName("sale_number")
    val saleNumber: String = "",
    @SerializedName("user_id")
    val userId: Int = 0,
    @SerializedName("user_name")
    val userName: String = "",
    @SerializedName("payment_method")
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    @SerializedName("total_amount")
    val totalAmount: Long = 0L,
    @SerializedName("amount_received")
    val amountReceived: Long = 0L,
    @SerializedName("change_amount")
    val changeAmount: Long = 0L,
    @SerializedName("status")
    val status: SaleStatus = SaleStatus.CONFIRMED,
    @SerializedName("sale_date")
    val saleDate: String? = null,
    @SerializedName("confirmed_at")
    val confirmedAt: String? = null,
    @SerializedName("confirmed_at_millis")
    val confirmedAtMillis: Long = 0L,
    @SerializedName("confirmed_date_label")
    val confirmedDateLabel: String = "",
    @SerializedName("confirmed_time_label")
    val confirmedTimeLabel: String = "",
    @SerializedName(value = "details", alternate = ["items"])
    val details: List<SaleDetail> = emptyList(),
    @SerializedName("stock_effects")
    val stockEffects: List<StockEffect> = emptyList()
)

data class CreateSaleItemRequest(
    @SerializedName("product_id")
    val productId: Int,
    @SerializedName("quantity")
    val quantity: Int
)

data class CreateSaleRequest(
    @SerializedName("payment_method")
    val paymentMethod: String,
    @SerializedName("amount_received")
    val amountReceived: Long,
    @SerializedName("items")
    val items: List<CreateSaleItemRequest>
)

data class DashboardSummary(
    @SerializedName("total_sales")
    val totalSales: Long = 0L,
    @SerializedName("transaction_count")
    val transactionCount: Int = 0,
    @SerializedName("cash_sales")
    val cashSales: Long = 0L,
    @SerializedName("qris_sales")
    val qrisSales: Long = 0L
)
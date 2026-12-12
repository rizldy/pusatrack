package com.pusacoffee.pusatrack.data.model

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class ProcurementType(val apiValue: String, val displayLabel: String) {
    @SerializedName("SUPPLIED")
    SUPPLIED("SUPPLIED", "Dipesan ke pusat"),

    @SerializedName("DIRECT")
    DIRECT("DIRECT", "Beli langsung")
}

enum class StockStatus(val label: String) {
    SAFE("Aman"),
    LOW("Menipis"),
    OUT("Habis")
}

enum class IngredientCategory {
    LIQUID,
    SOLID,
    UNIT_ITEM
}

enum class StockMovementType(val apiValue: String, val displayLabel: String) {
    @SerializedName("SALE")
    SALE("SALE", "Penjualan"),

    @SerializedName("PURCHASE")
    PURCHASE("PURCHASE", "Penerimaan pesanan"),

    @SerializedName("DIRECT_PURCHASE")
    DIRECT_PURCHASE("DIRECT_PURCHASE", "Beli langsung"),

    @SerializedName("OPENING_STOCK")
    OPENING_STOCK("OPENING_STOCK", "Stok awal"),

    @SerializedName("ADJUSTMENT")
    ADJUSTMENT("ADJUSTMENT", "Pemeriksaan fisik")
}

data class Ingredient(
    @SerializedName("ingredient_id")
    val ingredientId: Int,
    @SerializedName("ingredient_name")
    val ingredientName: String,
    @SerializedName("purchase_unit")
    val purchaseUnit: String,
    @SerializedName("package_size")
    val packageSize: Int,
    @SerializedName("usage_unit")
    val usageUnit: String,
    @SerializedName("current_stock")
    val currentStock: Int,
    @SerializedName("minimum_stock_packages")
    val minimumStockPackages: Int,
    @SerializedName("package_price")
    val packagePrice: Long,
    @SerializedName("procurement_type")
    val procurementType: ProcurementType,
    @SerializedName("is_active")
    val isActive: Boolean = true,
    @SerializedName(value = "image_url", alternate = ["image_path"])
    val imagePath: String? = null
) {
    val category: IngredientCategory
        get() = classifyUnit(usageUnit, purchaseUnit)

    /** Minimum stock expressed in usage unit (minimum_stock_packages * package_size). */
    val minimumStockUsage: Int
        get() = minimumStockPackages * packageSize

    /** Full packages = currentStock / packageSize. */
    val fullPackages: Int
        get() = if (packageSize > 0) currentStock / packageSize else 0

    /** Open remainder = currentStock % packageSize. */
    val remainderUsage: Int
        get() = if (packageSize > 0) currentStock % packageSize else 0

    /** Status: Habis (<= 0), Menipis (0 < stock <= min), Aman (> min). */
    val stockStatus: StockStatus
        get() = when {
            currentStock <= 0 -> StockStatus.OUT
            currentStock <= minimumStockUsage -> StockStatus.LOW
            else -> StockStatus.SAFE
        }

    /** Exact BigDecimal cost per 1 usage unit = packagePrice / packageSize. */
    val unitCostDecimal: BigDecimal
        get() = if (packageSize > 0) {
            BigDecimal.valueOf(packagePrice).divide(
                BigDecimal.valueOf(packageSize.toLong()),
                6,
                RoundingMode.HALF_UP
            )
        } else {
            BigDecimal.ZERO
        }

    /** Formats stock in usage unit, with helpful higher-unit hint for liquid/solid when >= 1000. */
    fun formatCurrentStockUsage(): String {
        val cleanUsage = usageUnit.trim()
        val base = "${formatNumber(currentStock)} $cleanUsage"
        return when (category) {
            IngredientCategory.LIQUID -> {
                val u = cleanUsage.lowercase(Locale.ROOT)
                if ((u == "ml" || u == "milliliter") && currentStock >= 1000) {
                    val liters = BigDecimal.valueOf(currentStock.toLong())
                        .divide(BigDecimal.valueOf(1000), 2, RoundingMode.HALF_UP)
                        .stripTrailingZeros()
                        .toPlainString()
                        .replace('.', ',')
                    "$base ($liters L)"
                } else {
                    base
                }
            }
            IngredientCategory.SOLID -> {
                val u = cleanUsage.lowercase(Locale.ROOT)
                if ((u == "g" || u == "gr" || u == "gram") && currentStock >= 1000) {
                    val kg = BigDecimal.valueOf(currentStock.toLong())
                        .divide(BigDecimal.valueOf(1000), 2, RoundingMode.HALF_UP)
                        .stripTrailingZeros()
                        .toPlainString()
                        .replace('.', ',')
                    "$base ($kg kg)"
                } else {
                    base
                }
            }
            IngredientCategory.UNIT_ITEM -> base
        }
    }

    /**
     * Formats breakdown relevant to item type:
     * - UNIT_ITEM (cup, pcs, dll): emphasizes total pieces/units and package count clearly.
     * - LIQUID & SOLID: shows full packages + remainder in usage unit.
     */
    fun formatPackageBreakdown(): String {
        val cleanPurchase = purchaseUnit.trim()
        val cleanUsage = usageUnit.trim()

        if (category == IngredientCategory.UNIT_ITEM) {
            return if (packageSize > 1 && fullPackages > 0) {
                "${formatNumber(fullPackages)} $cleanPurchase (${formatNumber(currentStock)} $cleanUsage)"
            } else {
                "${formatNumber(currentStock)} $cleanUsage"
            }
        }

        return when {
            currentStock <= 0 -> "0 $cleanPurchase"
            fullPackages > 0 && remainderUsage > 0 ->
                "${formatNumber(fullPackages)} $cleanPurchase + ${formatNumber(remainderUsage)} $cleanUsage"
            fullPackages > 0 ->
                "${formatNumber(fullPackages)} $cleanPurchase"
            else ->
                "${formatNumber(remainderUsage)} $cleanUsage"
        }
    }

    /** Formats minimum stock clearly for both package and usage unit. */
    fun formatMinimumLabel(): String {
        val cleanPurchase = purchaseUnit.trim()
        val cleanUsage = usageUnit.trim()
        return if (category == IngredientCategory.UNIT_ITEM && minimumStockUsage > 0) {
            "min. ${formatNumber(minimumStockUsage)} $cleanUsage"
        } else {
            "min. ${formatNumber(minimumStockPackages)} $cleanPurchase"
        }
    }

    /** Formats unit cost per usage unit, e.g., "Rp 150/g" or "Rp 13,33/ml". */
    fun formatUnitCost(): String = "${formatUnitCostValue(unitCostDecimal)}/${usageUnit.trim()}"

    /** Progress percentage relative to 2x minimum stock (capped 0..100) for visual bar. */
    fun stockProgressPercent(): Int {
        val referenceMax = (minimumStockUsage * 2).coerceAtLeast(packageSize).coerceAtLeast(1)
        return ((currentStock.toDouble() / referenceMax.toDouble()) * 100.0)
            .toInt()
            .coerceIn(0, 100)
    }

    companion object {
        private val idSymbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }

        private val intFormatter = DecimalFormat("#,##0", idSymbols)
        private val decFormatter = DecimalFormat("#,##0.##", idSymbols)

        fun classifyUnit(usageUnit: String, purchaseUnit: String = ""): IngredientCategory {
            val u = usageUnit.trim().lowercase(Locale.ROOT)
            val p = purchaseUnit.trim().lowercase(Locale.ROOT)

            val liquidUnits = setOf("ml", "milliliter", "l", "liter", "cc")
            val solidUnits = setOf("g", "gr", "gram", "kg", "kilogram", "ons")
            val itemUnits = setOf("cup", "pcs", "pc", "buah", "lembar", "pack", "pak", "box", "kotak", "botol", "sachet", "pouch", "kaleng")

            return when {
                u in liquidUnits -> IngredientCategory.LIQUID
                u in solidUnits -> IngredientCategory.SOLID
                u in itemUnits || p in itemUnits -> IngredientCategory.UNIT_ITEM
                else -> IngredientCategory.SOLID
            }
        }

        fun formatNumber(value: Int): String = intFormatter.format(value)

        fun formatUnitCostValue(cost: BigDecimal): String {
            if (cost.compareTo(BigDecimal.ZERO) <= 0) return "Rp 0"
            val rounded = if (cost.compareTo(BigDecimal.ONE) < 0) {
                cost.round(MathContext(3, RoundingMode.HALF_UP)).stripTrailingZeros()
            } else {
                cost.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
            }
            val plain = rounded.toPlainString()
            return if (!plain.contains('.')) {
                "Rp ${intFormatter.format(plain.toLongOrNull() ?: 0L)}"
            } else {
                val parts = plain.split('.')
                val intPart = intFormatter.format(parts[0].toLongOrNull() ?: 0L)
                "Rp $intPart,${parts[1]}"
            }
        }
    }
}

data class StockMovement(
    @SerializedName("movement_id")
    val movementId: Int,
    @SerializedName("ingredient_id")
    val ingredientId: Int,
    @SerializedName("movement_type")
    val movementType: StockMovementType,
    @SerializedName("quantity")
    val quantity: Int,
    @SerializedName("stock_before")
    val stockBefore: Int,
    @SerializedName("stock_after")
    val stockAfter: Int,
    @SerializedName("reference_label")
    val referenceLabel: String,
    @SerializedName("user_name")
    val userName: String,
    @SerializedName("date_time_label")
    val dateTimeLabel: String,
    @SerializedName("description")
    val description: String? = null
)

data class StockInRequest(
    @SerializedName("purchase_place")
    val purchasePlace: String?,
    @SerializedName("date_time")
    val dateTime: String,
    @SerializedName("package_quantity")
    val packageQuantity: Int,
    @SerializedName("package_price")
    val packagePrice: Long
)

data class IngredientUpsertRequest(
    @SerializedName("ingredient_name")
    val ingredientName: String,
    @SerializedName("purchase_unit")
    val purchaseUnit: String,
    @SerializedName("usage_unit")
    val usageUnit: String,
    @SerializedName("package_size")
    val packageSize: Int,
    @SerializedName("package_price")
    val packagePrice: Long,
    @SerializedName("minimum_stock_packages")
    val minimumStockPackages: Int,
    @SerializedName("procurement_type")
    val procurementType: ProcurementType,
    @SerializedName("opening_stock_packages")
    val openingStockPackages: Int = 0,
    @SerializedName("image_url")
    val imageUrl: String? = null
)
package com.pusacoffee.pusatrack.data.model

import com.google.gson.annotations.SerializedName

data class StockCountEntry(
    val ingredient: Ingredient,
    val countedWholePackages: Int,
    val hasOpenPackage: Boolean
) {
    val systemWholePackages: Int
        get() = ingredient.fullPackages

    val systemRemainder: Int
        get() = ingredient.remainderUsage

    /**
     * Physical stock calculation (PRD M6d):
     * - If hasOpenPackage == true: keep system remainder -> countedWhole * packageSize + systemRemainder
     * - If hasOpenPackage == false: open remainder treated as 0 -> countedWhole * packageSize
     */
    val physicalStock: Int
        get() = if (hasOpenPackage) {
            (countedWholePackages * ingredient.packageSize) + systemRemainder
        } else {
            countedWholePackages * ingredient.packageSize
        }

    val delta: Int
        get() = physicalStock - ingredient.currentStock

    val isDiscrepancy: Boolean
        get() = delta != 0
}

data class StockCountAdjustment(
    @SerializedName("ingredient_id")
    val ingredientId: Int = 0,
    @SerializedName("ingredient_name")
    val ingredientName: String = "",
    @SerializedName("usage_unit")
    val usageUnit: String = "",
    @SerializedName("stock_before")
    val stockBefore: Int = 0,
    @SerializedName("stock_after")
    val stockAfter: Int = 0,
    @SerializedName(value = "delta", alternate = ["diff"])
    val delta: Int = 0
)

data class StockCountRecord(
    @SerializedName(value = "count_id", alternate = ["id"])
    val countId: Int = 0,
    @SerializedName("user_name")
    val userName: String = "",
    @SerializedName(value = "date_time_label", alternate = ["count_date"])
    val dateTimeLabel: String = "",
    @SerializedName(value = "reason", alternate = ["notes"])
    val reason: String = "",
    @SerializedName("description")
    val description: String? = null,
    @SerializedName("adjustments")
    val adjustments: List<StockCountAdjustment> = emptyList()
)

data class StockCountItemRequest(
    @SerializedName("ingredient_id")
    val ingredientId: Int,
    @SerializedName("counted_whole_packages")
    val countedWholePackages: Int,
    @SerializedName("has_open_package")
    val hasOpenPackage: Boolean,
    @SerializedName("actual_stock")
    val actualStock: Int? = null,
    @SerializedName("reason")
    val reason: String? = null
)

data class CreateStockCountRequest(
    @SerializedName("reason")
    val reason: String,
    @SerializedName("description")
    val description: String?,
    @SerializedName("notes")
    val notes: String? = reason,
    @SerializedName("items")
    val items: List<StockCountItemRequest>
)
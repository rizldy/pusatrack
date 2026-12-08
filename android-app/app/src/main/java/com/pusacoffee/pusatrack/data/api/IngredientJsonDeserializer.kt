package com.pusacoffee.pusatrack.data.api

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.ProcurementType
import java.lang.reflect.Type
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.ceil

class IngredientJsonDeserializer : JsonDeserializer<Ingredient> {

    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): Ingredient {
        val obj = if (json != null && json.isJsonObject) json.asJsonObject else JsonObject()

        val ingredientId = obj.getSafeInt("ingredient_id", "id", default = 0)
        val ingredientName = obj.getSafeString("ingredient_name", "name").orEmpty().trim()
        val purchaseUnit = obj.getSafeString("purchase_unit").orEmpty().trim()
        val usageUnit = obj.getSafeString("usage_unit").orEmpty().trim()

        val packageSize = obj.getSafeInt("package_size", default = 1).coerceAtLeast(1)
        val currentStock = obj.getSafeInt("current_stock", "stock", default = 0)

        val minimumStockPackages = when {
            obj.hasKeyAndNotNull("minimum_stock_packages") ->
                obj.getSafeInt("minimum_stock_packages", default = 0).coerceAtLeast(0)
            obj.hasKeyAndNotNull("minimum_stock") -> {
                val minRaw = obj.getSafeDecimal("minimum_stock")
                if (minRaw > BigDecimal.ZERO) {
                    val pkgDecimal = minRaw.divide(
                        BigDecimal.valueOf(packageSize.toLong()),
                        4,
                        RoundingMode.HALF_UP
                    )
                    ceil(pkgDecimal.toDouble()).toInt().coerceAtLeast(1)
                } else {
                    0
                }
            }
            else -> 0
        }

        val packagePrice = when {
            obj.hasKeyAndNotNull("package_price") ->
                obj.getSafeLong("package_price", default = 0L).coerceAtLeast(0L)
            obj.hasKeyAndNotNull("unit_cost") -> {
                val unitCostDec = obj.getSafeDecimal("unit_cost")
                if (unitCostDec > BigDecimal.ZERO) {
                    val rawPrice = unitCostDec
                        .multiply(BigDecimal.valueOf(packageSize.toLong()))
                        .setScale(0, RoundingMode.HALF_UP)
                        .toLong()
                        .coerceAtLeast(0L)
                    snapDecimalArtifact(rawPrice)
                } else {
                    0L
                }
            }
            else -> 0L
        }

        val procurementType = parseProcurementType(obj.getSafeString("procurement_type"))
        val isActive = obj.getSafeBoolean("is_active", default = true)
        val imagePath = obj.getSafeString("image_path", "image_url")

        return Ingredient(
            ingredientId = ingredientId,
            ingredientName = ingredientName,
            purchaseUnit = purchaseUnit,
            packageSize = packageSize,
            usageUnit = usageUnit,
            currentStock = currentStock,
            minimumStockPackages = minimumStockPackages,
            packagePrice = packagePrice,
            procurementType = procurementType,
            isActive = isActive,
            imagePath = imagePath
        )
    }

    /**
     * Merapikan artefak pembulatan 2 desimal (DECIMAL(12,2)) saat unit_cost * packageSize
     * meleset tipis (maksimal 10) dari kelipatan 500/1000, seperti 49995 -> 50000 atau 25005 -> 25000.
     */
    private fun snapDecimalArtifact(value: Long): Long {
        if (value <= 0L) return 0L
        val step = 500L
        val nearestStep = ((value.toDouble() / step.toDouble()) * step).let {
            kotlin.math.round(it).toLong()
        }
        return if (nearestStep > 0L && abs(value - nearestStep) <= 10L) {
            nearestStep
        } else {
            value
        }
    }

    private fun parseProcurementType(raw: String?): ProcurementType {
        if (raw.isNullOrBlank()) return ProcurementType.SUPPLIED
        return when (raw.trim().uppercase()) {
            "DIRECT", "BELI_LANGSUNG", "DIRECT_PURCHASE" -> ProcurementType.DIRECT
            "SUPPLIED", "CENTRAL_PO", "PUSAT" -> ProcurementType.SUPPLIED
            else -> ProcurementType.SUPPLIED
        }
    }

    private fun JsonObject.hasKeyAndNotNull(vararg keys: String): Boolean {
        return keys.any { key -> this.has(key) && !this.get(key).isJsonNull }
    }

    private fun JsonObject.getSafeString(vararg keys: String): String? {
        for (key in keys) {
            if (!this.has(key) || this.get(key).isJsonNull) continue
            val el = this.get(key)
            if (el.isJsonPrimitive) {
                return el.asString
            }
        }
        return null
    }

    private fun JsonObject.getSafeDecimal(vararg keys: String): BigDecimal {
        val raw = getSafeString(*keys)?.trim()
        if (raw.isNullOrEmpty()) return BigDecimal.ZERO
        return raw.replace(",", ".").toBigDecimalOrNull() ?: BigDecimal.ZERO
    }

    private fun JsonObject.getSafeInt(vararg keys: String, default: Int): Int {
        val dec = getSafeDecimal(*keys)
        if (dec.compareTo(BigDecimal.ZERO) == 0 && getSafeString(*keys).isNullOrBlank()) {
            return default
        }
        return dec.setScale(0, RoundingMode.HALF_UP)
            .coerceIn(BigDecimal.valueOf(Int.MIN_VALUE.toLong()), BigDecimal.valueOf(Int.MAX_VALUE.toLong()))
            .toInt()
    }

    private fun JsonObject.getSafeLong(vararg keys: String, default: Long): Long {
        val dec = getSafeDecimal(*keys)
        if (dec.compareTo(BigDecimal.ZERO) == 0 && getSafeString(*keys).isNullOrBlank()) {
            return default
        }
        return dec.setScale(0, RoundingMode.HALF_UP)
            .coerceIn(BigDecimal.valueOf(Long.MIN_VALUE), BigDecimal.valueOf(Long.MAX_VALUE))
            .toLong()
    }

    private fun JsonObject.getSafeBoolean(vararg keys: String, default: Boolean): Boolean {
        val raw = getSafeString(*keys)?.trim()?.lowercase()
        if (raw.isNullOrEmpty()) return default
        return when (raw) {
            "1", "true", "yes", "y", "aktif", "active" -> true
            "0", "false", "no", "n", "nonaktif", "inactive" -> false
            else -> default
        }
    }
}
package com.pusacoffee.pusatrack.data.api

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.ProcurementType
import java.lang.reflect.Type
import kotlin.math.ceil
import kotlin.math.roundToInt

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

        // Prioritaskan minimum_stock_packages jika ada; jika hanya ada minimum_stock (mis. "1000.00"), konversi ke paket
        val minimumStockPackages = when {
            obj.hasKeyAndNotNull("minimum_stock_packages") ->
                obj.getSafeInt("minimum_stock_packages", default = 0).coerceAtLeast(0)
            obj.hasKeyAndNotNull("minimum_stock") -> {
                val minRaw = obj.getSafeDouble("minimum_stock", default = 0.0)
                if (minRaw > 0.0) {
                    ceil(minRaw / packageSize.toDouble()).toInt().coerceAtLeast(1)
                } else {
                    0
                }
            }
            else -> 0
        }

        // Prioritaskan package_price jika ada; jika API mengirim unit_cost (mis. "150.00"), pakai unit_cost
        val packagePrice = when {
            obj.hasKeyAndNotNull("package_price") ->
                obj.getSafeLong("package_price", default = 0L).coerceAtLeast(0L)
            obj.hasKeyAndNotNull("unit_cost") ->
                obj.getSafeLong("unit_cost", default = 0L).coerceAtLeast(0L)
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

    private fun JsonObject.getSafeDouble(vararg keys: String, default: Double): Double {
        val raw = getSafeString(*keys)?.trim()
        if (raw.isNullOrEmpty()) return default
        return raw.replace(",", ".").toDoubleOrNull() ?: default
    }

    private fun JsonObject.getSafeInt(vararg keys: String, default: Int): Int {
        val raw = getSafeString(*keys)?.trim()
        if (raw.isNullOrEmpty()) return default
        val parsedDouble = raw.replace(",", ".").toDoubleOrNull()
        return parsedDouble?.roundToInt() ?: default
    }

    private fun JsonObject.getSafeLong(vararg keys: String, default: Long): Long {
        val raw = getSafeString(*keys)?.trim()
        if (raw.isNullOrEmpty()) return default
        val parsedDouble = raw.replace(",", ".").toDoubleOrNull()
        return parsedDouble?.roundToInt()?.toLong() ?: parsedDouble?.toLong() ?: default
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
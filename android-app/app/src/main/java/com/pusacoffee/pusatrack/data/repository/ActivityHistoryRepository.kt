package com.pusacoffee.pusatrack.data.repository

import android.content.Context
import android.util.Log
import com.pusacoffee.pusatrack.data.api.ApiResponse
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.ActivityHistoryItem
import com.pusacoffee.pusatrack.data.model.ActivityType
import com.pusacoffee.pusatrack.utils.DateFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Immutable (append-only) Activity History repository (R-06 / TC-11).
 * Only exposes record(), sync from API, and read/filter queries — no update or delete operations exist.
 */
object ActivityHistoryRepository {

    private const val TAG = "ActivityHistoryRepo"

    private val _items = MutableStateFlow(seedActivities())
    val items: StateFlow<List<ActivityHistoryItem>> = _items.asStateFlow()

    private var nextActivityId = 100

    fun getAll(): List<ActivityHistoryItem> = _items.value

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

    private fun parseTimestampMillis(rawDate: String?): Long {
        if (rawDate.isNullOrBlank()) return System.currentTimeMillis()
        val trimmed = rawDate.trim()
        val patterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = DateFormatter.WITA_TIMEZONE
                }
                val parsed = sdf.parse(trimmed)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Coba format berikutnya
            }
        }
        return System.currentTimeMillis()
    }

    private fun mapActivityType(raw: String, description: String): ActivityType {
        val upper = "${raw.uppercase(Locale.US)} ${description.uppercase(Locale.US)}"
        return when {
            upper.contains("SALE") || upper.contains("PENJUALAN") || upper.contains("INV-") -> ActivityType.SALE
            upper.contains("ORDER") || upper.contains("PO-") || upper.contains("PESANAN") -> ActivityType.ORDER
            upper.contains("EXPENSE") || upper.contains("BIAYA") || upper.contains("PENGELUARAN") -> ActivityType.EXPENSE
            else -> ActivityType.STOCK
        }
    }

    private fun extractSaleId(description: String): Int? {
        val match = Regex("""#(\d+)""").find(description) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()
    }

    suspend fun fetchHistoryFromApi(context: Context? = null): RepoResult<List<ActivityHistoryItem>> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        return try {
            val response = apiService.getActivityHistory()
            val body = response.body()
            if (response.isSuccessful && body != null && body.isSuccess) {
                val remoteItems = (body.data ?: emptyList()).map { item ->
                    val rawDateStr = item.dateLabel.takeIf { it.isNotBlank() } ?: item.timeLabel
                    val ts = if (item.timestampMillis > 0L) {
                        item.timestampMillis
                    } else {
                        parseTimestampMillis(rawDateStr)
                    }
                    val date = Date(ts)
                    val resolvedType = mapActivityType(item.rawActivityType, item.subtitle)
                    val resolvedTitle = item.title.ifBlank {
                        item.rawActivityType.ifBlank { resolvedType.displayLabel }
                    }
                    val resolvedSaleId = item.referenceSaleId ?: if (resolvedType == ActivityType.SALE) {
                        extractSaleId(item.subtitle)
                    } else {
                        null
                    }

                    item.copy(
                        activityType = resolvedType,
                        title = resolvedTitle,
                        userName = item.userName.ifBlank { "Karyawan" },
                        timestampMillis = ts,
                        dateLabel = DateFormatter.formatDate(date),
                        timeLabel = item.timeLabel.ifBlank { DateFormatter.formatTime(date) },
                        referenceSaleId = resolvedSaleId
                    )
                }

                val remoteIds = remoteItems.map { it.activityId }.toSet()
                val localOnly = _items.value.filter { it.activityId !in remoteIds && it.activityId >= 100 }
                val merged = (remoteItems + localOnly).distinctBy { it.activityId }

                _items.value = merged
                Log.d(TAG, "fetchHistoryFromApi: Loaded ${merged.size} items")
                RepoResult.Success(merged)
            } else {
                val msg = resolveError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memuat riwayat aktivitas"
                )
                Log.e(TAG, "fetchHistoryFromApi error: $msg")
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchHistoryFromApi exception: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server untuk memuat riwayat aktivitas.")
        }
    }

    fun record(
        userId: Int,
        userName: String,
        activityType: ActivityType,
        title: String,
        subtitle: String,
        amountOrDelta: String,
        isNegativeDelta: Boolean = false,
        timestampMillis: Long = System.currentTimeMillis(),
        referenceSaleId: Int? = null
    ): ActivityHistoryItem {
        val date = Date(timestampMillis)
        val entry = ActivityHistoryItem(
            activityId = nextActivityId++,
            userId = userId,
            userName = userName,
            rawActivityType = activityType.apiValue,
            activityType = activityType,
            title = title,
            subtitle = subtitle,
            amountOrDelta = amountOrDelta,
            isNegativeDelta = isNegativeDelta,
            timestampMillis = timestampMillis,
            dateLabel = DateFormatter.formatDate(date),
            timeLabel = DateFormatter.formatTime(date),
            referenceSaleId = referenceSaleId
        )
        _items.value = listOf(entry) + _items.value
        return entry
    }

    fun query(
        type: ActivityType? = null,
        userName: String? = null,
        fromMillis: Long? = null,
        toMillis: Long? = null,
        newestFirst: Boolean = true
    ): List<ActivityHistoryItem> {
        val filtered = _items.value.filter { item ->
            val matchesType = type == null || item.activityType == type
            val matchesUser = userName.isNullOrBlank() ||
                    item.userName.equals(userName, ignoreCase = true)
            val matchesFrom = fromMillis == null || item.timestampMillis >= fromMillis
            val matchesTo = toMillis == null || item.timestampMillis <= toMillis
            matchesType && matchesUser && matchesFrom && matchesTo
        }
        return if (newestFirst) {
            filtered.sortedByDescending { it.timestampMillis }
        } else {
            filtered.sortedBy { it.timestampMillis }
        }
    }

    fun getDistinctUserNames(): List<String> =
        _items.value.map { it.userName }.distinct().sorted()

    fun resetForTesting() {
        _items.value = seedActivities()
        nextActivityId = 100
    }

    private fun seedActivities(): List<ActivityHistoryItem> = emptyList()
}
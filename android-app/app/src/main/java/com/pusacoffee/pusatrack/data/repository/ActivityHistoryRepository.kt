package com.pusacoffee.pusatrack.data.repository

import com.pusacoffee.pusatrack.data.model.ActivityHistoryItem
import com.pusacoffee.pusatrack.data.model.ActivityType
import com.pusacoffee.pusatrack.utils.DateFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Date

/**
 * Immutable (append-only) Activity History repository (R-06 / TC-11).
 * Only exposes record() and read/filter queries — no update or delete operations exist.
 */
object ActivityHistoryRepository {

    private val _items = MutableStateFlow(seedActivities())
    val items: StateFlow<List<ActivityHistoryItem>> = _items.asStateFlow()

    private var nextActivityId = 100

    fun getAll(): List<ActivityHistoryItem> = _items.value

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

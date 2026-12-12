package com.pusacoffee.pusatrack.data.repository

import android.content.Context
import android.util.Log
import com.pusacoffee.pusatrack.data.api.ApiResponse
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.ActivityType
import com.pusacoffee.pusatrack.data.model.CreateExpenseItemRequest
import com.pusacoffee.pusatrack.data.model.CreateExpensesRequest
import com.pusacoffee.pusatrack.data.model.ExpenseBatch
import com.pusacoffee.pusatrack.data.model.ExpenseCategory
import com.pusacoffee.pusatrack.data.model.ExpenseItem
import com.pusacoffee.pusatrack.data.model.ExpenseRecord
import com.pusacoffee.pusatrack.data.model.FinancePeriod
import com.pusacoffee.pusatrack.data.model.PaymentMethod
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.DateFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ExpenseRepository {

    private const val TAG = "ExpenseRepository"

    val categories: List<ExpenseCategory> = listOf(
        ExpenseCategory(1, "Es Batu"),
        ExpenseCategory(2, "Konsumsi"),
        ExpenseCategory(3, "Listrik & Air"),
        ExpenseCategory(4, "Perawatan Alat"),
        ExpenseCategory(5, "Operasional Lainnya")
    )

    private val _batches = MutableStateFlow(seedBatches())
    val batches: StateFlow<List<ExpenseBatch>> = _batches.asStateFlow()

    private val _todaySummaryOverride = MutableStateFlow<TodayExpenseSummary?>(null)
    val todaySummaryOverride: StateFlow<TodayExpenseSummary?> = _todaySummaryOverride.asStateFlow()

    private var nextBatchId = 2

    fun getAllBatches(): List<ExpenseBatch> = _batches.value

    suspend fun fetchCategoriesFromApi(context: Context? = null): RepoResult<List<ExpenseCategory>> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Success(categories)
        return try {
            val response = apiService.getExpenseCategories()
            val body = response.body()
            if (response.isSuccessful && body?.isSuccess == true && body.data != null) {
                RepoResult.Success(body.data)
            } else {
                RepoResult.Success(categories)
            }
        } catch (_: Exception) {
            RepoResult.Success(categories)
        }
    }

    suspend fun syncExpensesFromApi(context: Context? = null): RepoResult<List<ExpenseBatch>> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.getExpenses()
            val body = response.body()
            if (response.isSuccessful && body?.isSuccess == true && body.data != null) {
                val mapped = mapRecordsToBatches(body.data)
                _batches.value = mapped
                _todaySummaryOverride.value = null
                RepoResult.Success(mapped)
            } else {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memuat daftar pengeluaran"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "syncExpensesFromApi error: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server.")
        }
    }

    private fun mapRecordsToBatches(records: List<ExpenseRecord>): List<ExpenseBatch> {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).apply {
            timeZone = DateFormatter.WITA_TIMEZONE
        }
        return records.mapIndexed { idx, rec ->
            val parsedDate = rec.expenseDate?.let {
                try {
                    formatter.parse(it)
                } catch (_: Exception) {
                    null
                }
            } ?: Date()
            val method = runCatching {
                PaymentMethod.valueOf(rec.paymentMethod.uppercase(Locale.getDefault()))
            }.getOrDefault(PaymentMethod.CASH)

            val label = rec.expenseName.ifBlank { rec.description.orEmpty().ifBlank { "Pengeluaran" } }
            ExpenseBatch(
                batchId = rec.expenseId.takeIf { it > 0 } ?: (idx + 1),
                userId = rec.userId,
                userName = "Karyawan",
                paymentMethod = method,
                expenseDateMillis = parsedDate.time,
                dateLabel = DateFormatter.formatDate(parsedDate),
                timeLabel = DateFormatter.formatTime(parsedDate),
                items = listOf(
                    ExpenseItem(
                        categoryId = 0,
                        expenseName = label,
                        categoryName = label,
                        amount = rec.amount.toLong(),
                        description = rec.description
                    )
                ),
                status = rec.status.ifBlank { "SAVED" }
            )
        }
    }

    suspend fun syncTodaySummaryFromApi(
        date: String? = null,
        context: Context? = null
    ): RepoResult<TodayExpenseSummary> {
        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.getFinanceSummary(
                period = FinancePeriod.DAILY.name.lowercase(),
                date = date
            )
            val body = response.body()
            if (response.isSuccessful && body != null && body.isSuccess && body.data != null) {
                val summary = TodayExpenseSummary(
                    totalAmount = body.data.totalExpenses,
                    cashAmount = body.data.cashSales.coerceAtMost(body.data.totalExpenses),
                    itemCount = _todaySummaryOverride.value?.itemCount ?: 0
                )
                _todaySummaryOverride.value = summary
                RepoResult.Success(summary)
            } else {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memuat ringkasan pengeluaran"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "syncTodaySummaryFromApi error: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server.")
        }
    }

    fun getTodaySummary(): TodayExpenseSummary {
        val todayLabel = DateFormatter.formatDate(Date())
        val todayBatches = _batches.value.filter { it.dateLabel == todayLabel }
        if (todayBatches.isNotEmpty()) {
            val total = todayBatches.sumOf { it.totalAmount }
            val cashTotal = todayBatches
                .filter { it.paymentMethod == PaymentMethod.CASH }
                .sumOf { it.totalAmount }
            val itemCount = todayBatches.sumOf { it.items.size }
            return TodayExpenseSummary(
                totalAmount = total,
                cashAmount = cashTotal,
                itemCount = itemCount
            )
        }

        return _todaySummaryOverride.value ?: TodayExpenseSummary(
            totalAmount = 0L,
            cashAmount = 0L,
            itemCount = 0
        )
    }

    suspend fun recordExpensesToApi(
        paymentMethod: PaymentMethod,
        expenseDateMillis: Long,
        items: List<ExpenseItem>,
        userId: Int,
        userName: String,
        context: Context? = null
    ): RepoResult<ExpenseBatch> {
        if (items.isEmpty()) {
            return RepoResult.Error("Tambahkan minimal 1 baris pengeluaran.")
        }

        for (item in items) {
            val name = item.expenseName.ifBlank { item.categoryName }.trim()
            if (name.isBlank()) {
                return RepoResult.Error("Nama pengeluaran wajib diisi.")
            }
            if (item.amount <= 0L) {
                return RepoResult.Error("Nominal pengeluaran harus lebih dari Rp 0.")
            }
        }

        val apiService = RetrofitClient.getInstance()
            ?: context?.let { RetrofitClient.getApiService(it) }
            ?: return RepoResult.Error("Koneksi API belum siap. Silakan login ulang.")

        val date = Date(expenseDateMillis)
        val formattedDate = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).apply {
            timeZone = DateFormatter.WITA_TIMEZONE
        }.format(date)

        val requestItems = items.map { item ->
            val name = item.expenseName.ifBlank { item.categoryName }.trim()
            CreateExpenseItemRequest(
                expenseName = name,
                amount = item.amount,
                description = item.description
            )
        }

        return try {
            val response = apiService.createExpenses(
                CreateExpensesRequest(
                    paymentMethod = paymentMethod.apiValue,
                    expenseDate = formattedDate,
                    items = requestItems
                )
            )
            val body = response.body()
            if (!response.isSuccessful || body == null || !body.isSuccess) {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal menyimpan pengeluaran ke server"
                )
                Log.e(TAG, "POST expenses gagal -> $msg")
                return RepoResult.Error(msg)
            }

            val normalizedItems = items.map {
                val name = it.expenseName.ifBlank { it.categoryName }.trim()
                it.copy(expenseName = name, categoryName = name)
            }

            val batch = ExpenseBatch(
                batchId = nextBatchId++,
                userId = userId,
                userName = userName,
                paymentMethod = paymentMethod,
                expenseDateMillis = expenseDateMillis,
                dateLabel = DateFormatter.formatDate(date),
                timeLabel = DateFormatter.formatTime(date),
                items = normalizedItems,
                status = "SAVED"
            )

            _batches.value = listOf(batch) + _batches.value
            _todaySummaryOverride.value = null

            val namesText = normalizedItems.map { it.expenseName }.distinct().joinToString(" & ")
            ActivityHistoryRepository.record(
                userId = userId,
                userName = userName,
                activityType = ActivityType.EXPENSE,
                title = "Pengeluaran dicatat",
                subtitle = "${paymentMethod.displayLabel} · $namesText",
                amountOrDelta = "-${CurrencyFormatter.format(batch.totalAmount)}",
                isNegativeDelta = true,
                timestampMillis = expenseDateMillis
            )

            RepoResult.Success(batch)
        } catch (e: Exception) {
            Log.e(TAG, "recordExpensesToApi error: ${e.localizedMessage}", e)
            RepoResult.Error("Gagal terhubung ke server saat menyimpan pengeluaran.")
        }
    }

    fun resetForTesting() {
        _batches.value = seedBatches()
        _todaySummaryOverride.value = null
        nextBatchId = 2
    }

    data class TodayExpenseSummary(
        val totalAmount: Long,
        val cashAmount: Long,
        val itemCount: Int
    )

    private fun seedBatches(): List<ExpenseBatch> = emptyList()
}
package com.pusacoffee.pusatrack.ui.finance

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.DailySalesBar
import com.pusacoffee.pusatrack.data.model.ExpenseBatch
import com.pusacoffee.pusatrack.data.model.FinancePeriod
import com.pusacoffee.pusatrack.data.model.FinanceSummary
import com.pusacoffee.pusatrack.data.model.PaymentMethod
import com.pusacoffee.pusatrack.data.model.Sale
import com.pusacoffee.pusatrack.data.model.SaleStatus
import com.pusacoffee.pusatrack.data.repository.ExpenseRepository
import com.pusacoffee.pusatrack.data.repository.InventoryRepository
import com.pusacoffee.pusatrack.data.repository.ProductRepository
import com.pusacoffee.pusatrack.data.repository.SalesRepository
import com.pusacoffee.pusatrack.databinding.FragmentFinanceSummaryBinding
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.DateFormatter
import com.pusacoffee.pusatrack.utils.applyPusaFont
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupAxisYTransition
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

class FinanceSummaryFragment : Fragment() {

    private var _binding: FragmentFinanceSummaryBinding? = null
    private val binding get() = _binding!!

    private var currentPeriod: FinancePeriod = FinancePeriod.MONTHLY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisYTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFinanceSummaryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.btnPeriodDaily.setOnClickListener { selectPeriod(FinancePeriod.DAILY) }
        binding.btnPeriodWeekly.setOnClickListener { selectPeriod(FinancePeriod.WEEKLY) }
        binding.btnPeriodMonthly.setOnClickListener { selectPeriod(FinancePeriod.MONTHLY) }

        binding.swipeRefresh.setOnRefreshListener {
            loadFinanceSummary(showRefreshing = true)
        }

        binding.fabRecordExpense.setOnSafeClickListener {
            findNavController().navigatePush(R.id.expensesFragment)
        }

        updatePeriodUi()
        loadFinanceSummary(showRefreshing = false)
    }

    private fun selectPeriod(period: FinancePeriod) {
        if (currentPeriod == period) return
        currentPeriod = period
        updatePeriodUi()
        loadFinanceSummary(showRefreshing = true)
    }

    private fun updatePeriodUi() {
        val ctx = context ?: return

        fun applyTabStyle(view: TextView, selected: Boolean) {
            view.setBackgroundResource(if (selected) R.drawable.bg_chip_selected else 0)
            view.setTextColor(
                ContextCompat.getColor(ctx, if (selected) R.color.bg_white else R.color.text_muted)
            )
        }

        applyTabStyle(binding.btnPeriodDaily, currentPeriod == FinancePeriod.DAILY)
        applyTabStyle(binding.btnPeriodWeekly, currentPeriod == FinancePeriod.WEEKLY)
        applyTabStyle(binding.btnPeriodMonthly, currentPeriod == FinancePeriod.MONTHLY)
    }

    private fun loadFinanceSummary(showRefreshing: Boolean) {
        val ctx = context ?: return
        if (showRefreshing) {
            binding.swipeRefresh.isRefreshing = true
        }

        renderSummary(buildLiveSummaryFromRepositories(currentPeriod))

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                InventoryRepository.fetchIngredientsFromApi(ctx)
                ProductRepository.ensureProductsLoaded(ctx)
                SalesRepository.syncSalesFromApi(ctx)
                ExpenseRepository.syncExpensesFromApi(ctx)

                val apiService = RetrofitClient.getInstance()
                    ?: RetrofitClient.getApiService(ctx)

                if (apiService != null) {
                    val response = apiService.getFinanceSummary(
                        period = currentPeriod.apiValue.lowercase(Locale.getDefault())
                    )
                    val body = response.body()
                    if (response.isSuccessful && body != null && body.isSuccess && body.data != null) {
                        val apiSummary = body.data
                        val resolvedSummary = if (apiSummary.totalHpp == 0L && apiSummary.totalSales > 0L) {
                            val local = buildLiveSummaryFromRepositories(currentPeriod)
                            apiSummary.copy(
                                totalHpp = local.totalHpp,
                                grossProfit = apiSummary.totalSales - local.totalHpp,
                                netProfit = (apiSummary.totalSales - local.totalHpp) - apiSummary.totalExpenses,
                                netMarginPercent = if (apiSummary.totalSales > 0L) {
                                    (((apiSummary.totalSales - local.totalHpp) - apiSummary.totalExpenses).toDouble() /
                                            apiSummary.totalSales.toDouble()) * 100.0
                                } else {
                                    0.0
                                }
                            )
                        } else {
                            apiSummary
                        }
                        renderSummary(resolvedSummary)
                        return@launch
                    }
                }

                renderSummary(buildLiveSummaryFromRepositories(currentPeriod))
            } catch (_: Exception) {
                renderSummary(buildLiveSummaryFromRepositories(currentPeriod))
            } finally {
                _binding?.swipeRefresh?.isRefreshing = false
            }
        }
    }

    private fun resolveSaleHpp(sale: Sale): Long {
        if (sale.details.isNotEmpty()) {
            val detailHpp = sale.details.sumOf { detail ->
                val unitHpp = if (detail.hppSnapshot > 0L) {
                    detail.hppSnapshot
                } else {
                    val product = ProductRepository.getProductById(detail.productId)
                        ?: ProductRepository.getAllProducts().firstOrNull {
                            it.productName.equals(detail.productName, ignoreCase = true)
                        }
                    product?.let { ProductRepository.calculateProductCost(it).estimatedHpp } ?: 0L
                }
                unitHpp * detail.quantity
            }
            if (detailHpp > 0L) return detailHpp
        }

        val products = ProductRepository.getAllProducts().filter { it.isActive && it.sellingPrice > 0L }
        if (products.isEmpty() || sale.totalAmount <= 0L) return 0L

        val matchedProduct = products.firstOrNull { sale.totalAmount % it.sellingPrice == 0L }
        if (matchedProduct != null) {
            val estimatedQty = sale.totalAmount / matchedProduct.sellingPrice
            return ProductRepository.calculateProductCost(matchedProduct).estimatedHpp * estimatedQty
        }

        return 0L
    }

    private fun buildLiveSummaryFromRepositories(period: FinancePeriod): FinanceSummary {
        val nowCal = Calendar.getInstance(DateFormatter.WITA_TIMEZONE)
        val confirmedSales = SalesRepository.getAllSales().filter { it.status == SaleStatus.CONFIRMED }
        val expenseBatches = ExpenseRepository.getAllBatches()

        return when (period) {
            FinancePeriod.DAILY -> buildDailySummary(nowCal, confirmedSales, expenseBatches)
            FinancePeriod.WEEKLY -> buildWeeklySummary(nowCal, confirmedSales, expenseBatches)
            FinancePeriod.MONTHLY -> buildMonthlySummary(nowCal, confirmedSales, expenseBatches)
        }
    }

    private fun buildDailySummary(
        nowCal: Calendar,
        sales: List<Sale>,
        expenses: List<ExpenseBatch>
    ): FinanceSummary {
        val todayLabel = DateFormatter.formatDate(nowCal.time)
        val daySales = sales.filter { resolveSaleDateLabel(it) == todayLabel }
        val dayExpenses = expenses.filter { it.dateLabel == todayLabel }

        val totalSales = daySales.sumOf { it.totalAmount }
        val cashSales = daySales.filter { it.paymentMethod == PaymentMethod.CASH }.sumOf { it.totalAmount }
        val qrisSales = daySales.filter { it.paymentMethod == PaymentMethod.QRIS }.sumOf { it.totalAmount }
        val totalHpp = daySales.sumOf { resolveSaleHpp(it) }
        val totalExpenses = dayExpenses.sumOf { it.totalAmount }
        val grossProfit = totalSales - totalHpp
        val netProfit = grossProfit - totalExpenses
        val marginPercent = if (totalSales > 0L) {
            (netProfit.toDouble() / totalSales.toDouble()) * 100.0
        } else {
            0.0
        }

        val shortDayFormatter = SimpleDateFormat("dd MMM", Locale("id", "ID")).apply {
            timeZone = DateFormatter.WITA_TIMEZONE
        }
        val bars = listOf(
            DailySalesBar(
                dayLabel = shortDayFormatter.format(nowCal.time).replace(".", ""),
                amount = totalSales
            )
        )

        return FinanceSummary(
            period = FinancePeriod.DAILY,
            periodLabel = todayLabel,
            totalSales = totalSales,
            totalHpp = totalHpp,
            grossProfit = grossProfit,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            netMarginPercent = marginPercent,
            cashSales = cashSales,
            qrisSales = qrisSales,
            openingCashBalance = 0L,
            cashChange = cashSales - dayExpenses.filter { it.paymentMethod == PaymentMethod.CASH }.sumOf { it.totalAmount },
            dailyBars = bars,
            averageDailySales = totalSales,
            highestDayLabel = if (totalSales > 0L) todayLabel else "-",
            highestDayAmount = totalSales
        )
    }

    private fun buildWeeklySummary(
        nowCal: Calendar,
        sales: List<Sale>,
        expenses: List<ExpenseBatch>
    ): FinanceSummary {
        val startCal = (nowCal.clone() as Calendar).apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = (startCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 6)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }

        val startMillis = startCal.timeInMillis
        val endMillis = endCal.timeInMillis

        val weekSales = sales.filter {
            val ms = resolveSaleMillis(it)
            ms in startMillis..endMillis
        }
        val weekExpenses = expenses.filter {
            it.expenseDateMillis in startMillis..endMillis
        }

        val dayNames = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
        val bars = mutableListOf<DailySalesBar>()
        val dayFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply {
            timeZone = DateFormatter.WITA_TIMEZONE
        }

        for (i in 0 until 7) {
            val dayCursor = (startCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, i)
            }
            val key = dayFormatter.format(dayCursor.time)
            val amountForDay = weekSales
                .filter { dayFormatter.format(Date(resolveSaleMillis(it))) == key }
                .sumOf { it.totalAmount }
            bars.add(DailySalesBar(dayLabel = dayNames[i], amount = amountForDay))
        }

        val totalSales = weekSales.sumOf { it.totalAmount }
        val cashSales = weekSales.filter { it.paymentMethod == PaymentMethod.CASH }.sumOf { it.totalAmount }
        val qrisSales = weekSales.filter { it.paymentMethod == PaymentMethod.QRIS }.sumOf { it.totalAmount }
        val totalHpp = weekSales.sumOf { resolveSaleHpp(it) }
        val totalExpenses = weekExpenses.sumOf { it.totalAmount }
        val grossProfit = totalSales - totalHpp
        val netProfit = grossProfit - totalExpenses
        val marginPercent = if (totalSales > 0L) {
            (netProfit.toDouble() / totalSales.toDouble()) * 100.0
        } else {
            0.0
        }

        val highestBar = bars.maxByOrNull { it.amount }
        val hasHighest = (highestBar?.amount ?: 0L) > 0L

        return FinanceSummary(
            period = FinancePeriod.WEEKLY,
            periodLabel = "${DateFormatter.formatDate(startCal.time)} – ${DateFormatter.formatDate(endCal.time)}",
            totalSales = totalSales,
            totalHpp = totalHpp,
            grossProfit = grossProfit,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            netMarginPercent = marginPercent,
            cashSales = cashSales,
            qrisSales = qrisSales,
            openingCashBalance = 0L,
            cashChange = cashSales - weekExpenses.filter { it.paymentMethod == PaymentMethod.CASH }.sumOf { it.totalAmount },
            dailyBars = bars,
            averageDailySales = totalSales / 7L,
            highestDayLabel = if (hasHighest) highestBar!!.safeLabel else "-",
            highestDayAmount = if (hasHighest) highestBar!!.amount else 0L
        )
    }

    private fun buildMonthlySummary(
        nowCal: Calendar,
        sales: List<Sale>,
        expenses: List<ExpenseBatch>
    ): FinanceSummary {
        val targetYear = nowCal.get(Calendar.YEAR)
        val targetMonth = nowCal.get(Calendar.MONTH)

        val monthSales = sales.filter {
            val cal = Calendar.getInstance(DateFormatter.WITA_TIMEZONE).apply {
                timeInMillis = resolveSaleMillis(it)
            }
            cal.get(Calendar.YEAR) == targetYear && cal.get(Calendar.MONTH) == targetMonth
        }
        val monthExpenses = expenses.filter {
            val cal = Calendar.getInstance(DateFormatter.WITA_TIMEZONE).apply {
                timeInMillis = it.expenseDateMillis
            }
            cal.get(Calendar.YEAR) == targetYear && cal.get(Calendar.MONTH) == targetMonth
        }

        val shortMonthFormatter = SimpleDateFormat("MMM", Locale("id", "ID")).apply {
            timeZone = DateFormatter.WITA_TIMEZONE
        }
        val monthBuckets = LongArray(6)
        val monthLabels = Array(6) { "" }

        for (offset in 5 downTo 0) {
            val idx = 5 - offset
            val mCal = (nowCal.clone() as Calendar).apply {
                add(Calendar.MONTH, -offset)
            }
            val mYear = mCal.get(Calendar.YEAR)
            val mIdx = mCal.get(Calendar.MONTH)

            monthLabels[idx] = shortMonthFormatter.format(mCal.time)
                .replace(".", "")
                .replaceFirstChar { it.titlecase(Locale("id", "ID")) }

            monthBuckets[idx] = sales.filter {
                val sCal = Calendar.getInstance(DateFormatter.WITA_TIMEZONE).apply {
                    timeInMillis = resolveSaleMillis(it)
                }
                sCal.get(Calendar.YEAR) == mYear && sCal.get(Calendar.MONTH) == mIdx
            }.sumOf { it.totalAmount }
        }

        val bars = (0 until 6).map { idx ->
            DailySalesBar(dayLabel = monthLabels[idx], amount = monthBuckets[idx])
        }

        val totalSales = monthSales.sumOf { it.totalAmount }
        val cashSales = monthSales.filter { it.paymentMethod == PaymentMethod.CASH }.sumOf { it.totalAmount }
        val qrisSales = monthSales.filter { it.paymentMethod == PaymentMethod.QRIS }.sumOf { it.totalAmount }
        val totalHpp = monthSales.sumOf { resolveSaleHpp(it) }
        val totalExpenses = monthExpenses.sumOf { it.totalAmount }
        val grossProfit = totalSales - totalHpp
        val netProfit = grossProfit - totalExpenses
        val marginPercent = if (totalSales > 0L) {
            (netProfit.toDouble() / totalSales.toDouble()) * 100.0
        } else {
            0.0
        }

        val monthFormatter = SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).apply {
            timeZone = DateFormatter.WITA_TIMEZONE
        }
        val highestIdx = monthBuckets.indices.maxByOrNull { monthBuckets[it] } ?: 5
        val highestAmount = monthBuckets.getOrElse(highestIdx) { 0L }

        return FinanceSummary(
            period = FinancePeriod.MONTHLY,
            periodLabel = monthFormatter.format(nowCal.time).replaceFirstChar { it.titlecase(Locale("id", "ID")) },
            totalSales = totalSales,
            totalHpp = totalHpp,
            grossProfit = grossProfit,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            netMarginPercent = marginPercent,
            cashSales = cashSales,
            qrisSales = qrisSales,
            openingCashBalance = 0L,
            cashChange = cashSales - monthExpenses.filter { it.paymentMethod == PaymentMethod.CASH }.sumOf { it.totalAmount },
            dailyBars = bars,
            averageDailySales = totalSales / 6L,
            highestDayLabel = if (highestAmount > 0L) monthLabels[highestIdx] else "-",
            highestDayAmount = highestAmount
        )
    }

    private fun resolveSaleMillis(sale: Sale): Long {
        if (sale.confirmedAtMillis > 0L) return sale.confirmedAtMillis
        val raw = sale.confirmedAt?.takeIf { it.isNotBlank() }
            ?: sale.saleDate?.takeIf { it.isNotBlank() }
            ?: return 0L
        val patterns = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd")
        for (pattern in patterns) {
            try {
                val parsed = SimpleDateFormat(pattern, Locale.getDefault()).apply {
                    timeZone = DateFormatter.WITA_TIMEZONE
                }.parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Coba format berikutnya
            }
        }
        return 0L
    }

    private fun resolveSaleDateLabel(sale: Sale): String {
        if (sale.confirmedDateLabel.isNotBlank()) return sale.confirmedDateLabel
        val millis = resolveSaleMillis(sale)
        return if (millis > 0L) DateFormatter.formatDate(Date(millis)) else ""
    }

    private fun renderSummary(data: FinanceSummary) {
        val b = _binding ?: return
        val ctx = context ?: return

        b.tvPeriodLabel.text = data.safePeriodLabel.ifBlank { currentPeriod.displayLabel }

        val symbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
            decimalSeparator = ','
        }
        val marginText = DecimalFormat("0.0", symbols).format(data.netMarginPercent)
        b.tvNetMarginBadge.text = "$marginText% dari penjualan"
        b.tvNetProfit.text = CurrencyFormatter.format(data.netProfit)

        renderBarChart(ctx, data.safeDailyBars)

        b.tvAvgSales.text = "Rata-rata: ${CurrencyFormatter.format(data.averageDailySales)}"
        val highestLabel = data.safeHighestDayLabel
        b.tvHighestSales.text = if (highestLabel != "-") {
            "Tertinggi: $highestLabel (${CurrencyFormatter.format(data.highestDayAmount)})"
        } else {
            "Tertinggi: - (${CurrencyFormatter.format(data.highestDayAmount)})"
        }

        b.tvBreakdownSales.text = CurrencyFormatter.format(data.totalSales)
        b.tvBreakdownHpp.text = "-${CurrencyFormatter.format(data.totalHpp)}"
        b.tvBreakdownGross.text = CurrencyFormatter.format(data.grossProfit)
        b.tvBreakdownExpenses.text = "-${CurrencyFormatter.format(data.totalExpenses)}"

        val salesBase = data.totalSales.coerceAtLeast(1L)
        b.barSales.progress = if (data.totalSales > 0L) 100 else 0
        b.barHpp.progress = ((data.totalHpp * 100L) / salesBase).toInt().coerceIn(0, 100)
        b.barExpenses.progress = ((data.totalExpenses * 100L) / salesBase).toInt().coerceIn(0, 100)

        val totalPayment = (data.cashSales + data.qrisSales).coerceAtLeast(1L)
        val cashWeight = if (data.cashSales + data.qrisSales > 0L) {
            ((data.cashSales * 100f) / totalPayment).coerceIn(0f, 100f)
        } else {
            0f
        }
        val qrisWeight = if (data.cashSales + data.qrisSales > 0L) {
            (100f - cashWeight).coerceIn(0f, 100f)
        } else {
            0f
        }
        b.viewCashSegment.layoutParams = LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.MATCH_PARENT,
            cashWeight
        )
        b.viewQrisSegment.layoutParams = LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.MATCH_PARENT,
            qrisWeight
        )

        b.tvCashSalesValue.text = CurrencyFormatter.format(data.cashSales)
        b.tvQrisSalesValue.text = CurrencyFormatter.format(data.qrisSales)
    }

    private fun renderBarChart(ctx: android.content.Context, bars: List<DailySalesBar>) {
        val container = _binding?.containerBarChart ?: return
        container.removeAllViews()

        if (bars.isEmpty()) return

        val maxAmount = bars.maxOfOrNull { it.amount }?.coerceAtLeast(1L) ?: 1L
        val maxBarHeightPx = (82 * resources.displayMetrics.density).toInt()

        for (bar in bars) {
            val column = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            }

            val ratio = (bar.amount.toFloat() / maxAmount.toFloat()).coerceIn(0f, 1f)
            val barHeight = if (bar.amount > 0L) {
                (ratio * maxBarHeightPx).toInt().coerceAtLeast(6)
            } else {
                2
            }

            val barView = View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    (20 * resources.displayMetrics.density).toInt(),
                    barHeight
                )
                setBackgroundResource(
                    if (bar.amount > 0L) R.drawable.bg_chip_selected else R.drawable.bg_segmented_track
                )
            }

            val labelView = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (6 * resources.displayMetrics.density).toInt()
                }
                text = bar.safeLabel
                textSize = 11f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                applyPusaFont(R.font.plus_jakarta_sans)
            }

            column.addView(barView)
            column.addView(labelView)
            container.addView(column)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
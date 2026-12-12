package com.pusacoffee.pusatrack.data.model

import com.google.gson.annotations.SerializedName
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

enum class FinancePeriod(val apiValue: String, val displayLabel: String) {
    @SerializedName(value = "DAILY", alternate = ["daily", "Daily"])
    DAILY("DAILY", "Harian"),

    @SerializedName(value = "WEEKLY", alternate = ["weekly", "Weekly"])
    WEEKLY("WEEKLY", "Mingguan"),

    @SerializedName(value = "MONTHLY", alternate = ["monthly", "Monthly"])
    MONTHLY("MONTHLY", "Bulanan");

    companion object {
        fun fromRaw(raw: String?): FinancePeriod {
            return when (raw?.trim()?.uppercase(Locale.ROOT)) {
                "WEEKLY" -> WEEKLY
                "MONTHLY" -> MONTHLY
                else -> DAILY
            }
        }
    }
}

data class DailySalesBar(
    @SerializedName("day_label")
    val dayLabel: String? = "",
    @SerializedName("amount")
    val amount: Long = 0L
) {
    val safeLabel: String
        get() = dayLabel.orEmpty()
}

data class FinanceSummary(
    @SerializedName("period")
    val period: FinancePeriod = FinancePeriod.DAILY,
    @SerializedName("period_label")
    val periodLabel: String? = "",
    @SerializedName("total_sales")
    val totalSales: Long = 0L,
    @SerializedName("total_hpp")
    val totalHpp: Long = 0L,
    @SerializedName("gross_profit")
    val grossProfit: Long = 0L,
    @SerializedName("total_expenses")
    val totalExpenses: Long = 0L,
    @SerializedName("net_profit")
    val netProfit: Long = 0L,
    @SerializedName("net_margin_percent")
    val netMarginPercent: Double = 0.0,
    @SerializedName("cash_sales")
    val cashSales: Long = 0L,
    @SerializedName("qris_sales")
    val qrisSales: Long = 0L,
    @SerializedName("opening_cash_balance")
    val openingCashBalance: Long = 0L,
    @SerializedName("cash_change")
    val cashChange: Long = 0L,
    @SerializedName("daily_bars")
    val dailyBars: List<DailySalesBar>? = emptyList(),
    @SerializedName("average_daily_sales")
    val averageDailySales: Long = 0L,
    @SerializedName("highest_day_label")
    val highestDayLabel: String? = "-",
    @SerializedName("highest_day_amount")
    val highestDayAmount: Long = 0L
) {
    val safePeriodLabel: String
        get() = periodLabel.orEmpty()

    val safeDailyBars: List<DailySalesBar>
        get() = dailyBars.orEmpty()

    val safeHighestDayLabel: String
        get() = highestDayLabel.orEmpty().ifBlank { "-" }

    fun formatNetMarginPercent(): String {
        val cleanPercent = if (netMarginPercent.isNaN() || netMarginPercent.isInfinite()) 0.0 else netMarginPercent
        val symbols = DecimalFormatSymbols(Locale.forLanguageTag("id-ID")).apply {
            decimalSeparator = ','
        }
        val df = DecimalFormat("0.0", symbols)
        return "${df.format(cleanPercent)}%"
    }
}

data class CashBalanceRequest(
    @SerializedName("date")
    val date: String,
    @SerializedName("opening_balance")
    val openingBalance: Long
)

data class CashBalanceData(
    @SerializedName("date")
    val date: String? = "",
    @SerializedName("opening_balance")
    val openingBalance: Long = 0L
)
package com.pusacoffee.pusatrack.ui.reports

import android.app.DatePickerDialog
import android.os.Bundle
import android.util.Base64
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.api.ApiResponse
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.ReportExportRequest
import com.pusacoffee.pusatrack.data.repository.FinanceRepository
import com.pusacoffee.pusatrack.databinding.FragmentReportsBinding
import com.pusacoffee.pusatrack.utils.DateFormatter
import com.pusacoffee.pusatrack.utils.applyPusaTheme
import com.pusacoffee.pusatrack.utils.performLightHaptic
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReportsFragment : Fragment() {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = _binding!!

    private enum class PeriodPreset { TODAY, LAST_7_DAYS, THIS_MONTH, CUSTOM }

    private data class ReportOptionItem(
        val apiKey: String,
        val title: String,
        val filePrefix: String,
        val defaultChecked: Boolean = true
    )

    private val reportOptions = listOf(
        ReportOptionItem(
            apiKey = "daily_transactions",
            title = "Transaksi Harian",
            filePrefix = "Transaksi_Harian",
            defaultChecked = true
        ),
        ReportOptionItem(
            apiKey = "finance_summary",
            title = "Rekap Keuangan",
            filePrefix = "Rekap_Keuangan",
            defaultChecked = true
        ),
        ReportOptionItem(
            apiKey = "sales_products",
            title = "Produk Terjual",
            filePrefix = "Produk_Terjual",
            defaultChecked = true
        ),
        ReportOptionItem(
            apiKey = "expenses",
            title = "Pengeluaran",
            filePrefix = "Pengeluaran",
            defaultChecked = true
        )
    )

    private var activePreset: PeriodPreset = PeriodPreset.THIS_MONTH
    private val startCal: Calendar = Calendar.getInstance(DateFormatter.WITA_TIMEZONE)
    private val endCal: Calendar = Calendar.getInstance(DateFormatter.WITA_TIMEZONE)
    private val selectedKeys = linkedSetOf<String>()
    private var refreshJob: Job? = null
    private var isExporting = false
    private val gson = Gson()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisXTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.swipeRefresh.applyPusaTheme { refreshData() }

        selectedKeys.clear()
        reportOptions.filter { it.defaultChecked }.forEach { selectedKeys.add(it.apiKey) }

        setupPresetChips()
        setupDatePickers()
        buildSheetCheckboxes()
        applyPreset(PeriodPreset.THIS_MONTH)

        binding.btnExportXlsx.setOnSafeClickListener {
            it.performLightHaptic()
            exportReport()
        }
    }

    private fun setupPresetChips() {
        binding.chipToday.setOnClickListener { it.performLightHaptic(); applyPreset(PeriodPreset.TODAY) }
        binding.chip7Days.setOnClickListener { it.performLightHaptic(); applyPreset(PeriodPreset.LAST_7_DAYS) }
        binding.chipThisMonth.setOnClickListener { it.performLightHaptic(); applyPreset(PeriodPreset.THIS_MONTH) }
        binding.chipCustom.setOnClickListener { it.performLightHaptic(); applyPreset(PeriodPreset.CUSTOM) }
    }

    private fun applyPreset(preset: PeriodPreset) {
        activePreset = preset
        val now = Calendar.getInstance(DateFormatter.WITA_TIMEZONE)
        endCal.timeInMillis = now.timeInMillis

        when (preset) {
            PeriodPreset.TODAY -> startCal.timeInMillis = now.timeInMillis
            PeriodPreset.LAST_7_DAYS -> {
                startCal.timeInMillis = now.timeInMillis
                startCal.add(Calendar.DAY_OF_YEAR, -6)
            }
            PeriodPreset.THIS_MONTH -> {
                startCal.timeInMillis = now.timeInMillis
                startCal.set(Calendar.DAY_OF_MONTH, 1)
            }
            PeriodPreset.CUSTOM -> Unit
        }
        updatePresetChipStyles()
        updateDateLabels()
        binding.layoutErrorBanner.isVisible = false
    }

    private fun updatePresetChipStyles() {
        styleChip(binding.chipToday, activePreset == PeriodPreset.TODAY)
        styleChip(binding.chip7Days, activePreset == PeriodPreset.LAST_7_DAYS)
        styleChip(binding.chipThisMonth, activePreset == PeriodPreset.THIS_MONTH)
        styleChip(binding.chipCustom, activePreset == PeriodPreset.CUSTOM)
    }

    private fun styleChip(chip: TextView, selected: Boolean) {
        val ctx = requireContext()
        chip.setBackgroundResource(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
        chip.setTextColor(ContextCompat.getColor(ctx, if (selected) R.color.bg_white else R.color.text_chip_inactive))
    }

    private fun setupDatePickers() {
        binding.btnStartDate.setOnClickListener {
            DatePickerDialog(
                requireContext(),
                { _, y, m, d ->
                    startCal.set(y, m, d, 0, 0, 0)
                    activePreset = PeriodPreset.CUSTOM
                    updatePresetChipStyles()
                    updateDateLabels()
                    binding.layoutErrorBanner.isVisible = false
                },
                startCal.get(Calendar.YEAR),
                startCal.get(Calendar.MONTH),
                startCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        binding.btnEndDate.setOnClickListener {
            DatePickerDialog(
                requireContext(),
                { _, y, m, d ->
                    endCal.set(y, m, d, 23, 59, 59)
                    activePreset = PeriodPreset.CUSTOM
                    updatePresetChipStyles()
                    updateDateLabels()
                    binding.layoutErrorBanner.isVisible = false
                },
                endCal.get(Calendar.YEAR),
                endCal.get(Calendar.MONTH),
                endCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }
    }

    private fun updateDateLabels() {
        binding.tvStartDate.text = DateFormatter.formatDate(Date(startCal.timeInMillis))
        binding.tvEndDate.text = DateFormatter.formatDate(Date(endCal.timeInMillis))
    }

    private fun buildSheetCheckboxes() {
        val ctx = requireContext()
        binding.containerSheetCheckboxes.removeAllViews()
        for (option in reportOptions) {
            val cb = MaterialCheckBox(ctx).apply {
                text = option.title
                isChecked = option.apiKey in selectedKeys
                textSize = 14f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_ink))
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedKeys.add(option.apiKey) else selectedKeys.remove(option.apiKey)
                    binding.layoutErrorBanner.isVisible = false
                }
            }
            binding.containerSheetCheckboxes.addView(cb)
        }
    }

    private fun exportReport() {
        if (isExporting) return
        val sheets = reportOptions.filter { it.apiKey in selectedKeys }
        if (sheets.isEmpty()) {
            showError("Pilih minimal satu isi laporan terlebih dahulu.")
            return
        }

        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = DateFormatter.WITA_TIMEZONE }
        val startDate = fmt.format(Date(startCal.timeInMillis))
        val endDate = fmt.format(Date(endCal.timeInMillis))
        if (startDate > endDate) {
            showError("Tanggal awal tidak boleh melebihi tanggal akhir.")
            return
        }

        val appCtx = requireContext().applicationContext
        val api = RetrofitClient.getApiService(appCtx)
        val exportDir = File(appCtx.cacheDir, "exports").apply { mkdirs() }
        val defaultName = buildDefaultFileName(startDate, endDate, sheets)
        val startMillis = startCal.timeInMillis
        val endMillis = endCal.timeInMillis
        val apiKeys = sheets.map { it.apiKey }
        val includeFinance = "finance_summary" in apiKeys

        isExporting = true
        setControlsEnabled(false)
        binding.layoutErrorBanner.isVisible = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val outFile = withContext(Dispatchers.IO) {
                    if (includeFinance) {
                        runCatching { FinanceRepository.getSummaryForRange(startMillis, endMillis) }
                    }
                    val res = api.exportReport(
                        ReportExportRequest(
                            startDate = startDate,
                            endDate = endDate,
                            sheets = apiKeys
                        )
                    )
                    val body = res.body()
                    if (!res.isSuccessful || body?.isSuccess != true || body.data == null) {
                        error(
                            ApiResponse.parseError(
                                res.code(),
                                body?.message,
                                res.errorBody()?.string(),
                                "Gagal ekspor laporan"
                            )
                        )
                    }

                    val json = JsonParser.parseString(gson.toJson(body.data))
                        .takeIf { it.isJsonObject }
                        ?.asJsonObject
                    val base64 = json?.get("base64_xlsx")?.takeIf { !it.isJsonNull }?.asString
                    val url = json?.get("download_url")?.takeIf { !it.isJsonNull }?.asString

                    val bytes = when {
                        !base64.isNullOrBlank() -> Base64.decode(base64, Base64.DEFAULT)
                        !url.isNullOrBlank() -> downloadBytes(url)
                        else -> error("File laporan kosong dari server.")
                    }
                    if (bytes.isEmpty()) error("File laporan kosong dari server.")

                    File(exportDir, defaultName).apply {
                        if (exists()) delete()
                        writeBytes(bytes)
                    }
                }

                if (_binding == null || !isAdded) return@launch
                ExportReadyBottomSheet.newInstance(
                    filePath = outFile.absolutePath,
                    fileName = outFile.name,
                    sheetCount = sheets.size,
                    fileSizeLabel = formatSize(outFile.length())
                ).show(childFragmentManager, ExportReadyBottomSheet.TAG)
            } catch (e: Exception) {
                if (_binding != null && isAdded) {
                    showError(e.message ?: "Gagal mengekspor laporan.")
                }
            } finally {
                isExporting = false
                if (_binding != null) setControlsEnabled(true)
            }
        }
    }

    private fun downloadBytes(urlString: String): ByteArray {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 25000
            requestMethod = "GET"
        }
        return try {
            if (conn.responseCode !in 200..299) error("Gagal mengunduh file (HTTP ${conn.responseCode})")
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun setControlsEnabled(enabled: Boolean) {
        binding.btnExportXlsx.isEnabled = enabled
        binding.btnStartDate.isEnabled = enabled
        binding.btnEndDate.isEnabled = enabled
        binding.chipToday.isEnabled = enabled
        binding.chip7Days.isEnabled = enabled
        binding.chipThisMonth.isEnabled = enabled
        binding.chipCustom.isEnabled = enabled
    }

    private fun showError(msg: String) {
        binding.tvErrorMessage.text = msg
        binding.layoutErrorBanner.isVisible = true
    }

    private fun buildDefaultFileName(
        startDate: String,
        endDate: String,
        sheets: List<ReportOptionItem>
    ): String {
        val periodPart = if (startDate == endDate) startDate else "${startDate}_sd_${endDate}"
        val prefix = if (sheets.size == 1) sheets.first().filePrefix else "Laporan"
        return "${prefix}_${periodPart}.xlsx"
    }

    private fun formatSize(bytes: Long): String {
        val kb = bytes / 1024.0
        return if (kb < 1024.0) String.format(Locale.US, "%.1f KB", kb.coerceAtLeast(0.1))
        else String.format(Locale.US, "%.2f MB", kb / 1024.0)
    }

    private fun refreshData() {
        refreshJob?.cancel()
        refreshJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                delay(200L)
                if (_binding != null) applyPreset(activePreset)
            } finally {
                _binding?.swipeRefresh?.isRefreshing = false
            }
        }
    }

    override fun onDestroyView() {
        refreshJob?.cancel()
        _binding?.swipeRefresh?.setOnRefreshListener(null)
        _binding?.swipeRefresh?.isRefreshing = false
        super.onDestroyView()
        _binding = null
    }
}
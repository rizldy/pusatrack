package com.pusacoffee.pusatrack.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pusacoffee.pusatrack.MainActivity
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.LeadTimeFormatter
import com.pusacoffee.pusatrack.data.model.OrderStatus
import com.pusacoffee.pusatrack.data.model.PurchaseOrder
import com.pusacoffee.pusatrack.data.model.StockStatus
import com.pusacoffee.pusatrack.data.repository.AuthRepository
import com.pusacoffee.pusatrack.data.repository.ExpenseRepository
import com.pusacoffee.pusatrack.data.repository.InventoryRepository
import com.pusacoffee.pusatrack.data.repository.NotificationRepository
import com.pusacoffee.pusatrack.data.repository.PurchaseOrderRepository
import com.pusacoffee.pusatrack.data.repository.SalesRepository
import com.pusacoffee.pusatrack.databinding.FragmentHomeBinding
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.DateFormatter
import com.pusacoffee.pusatrack.utils.MotionHelper
import com.pusacoffee.pusatrack.utils.applyPusaTheme
import com.pusacoffee.pusatrack.utils.navigateFade
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.performLightHaptic
import com.pusacoffee.pusatrack.utils.setupTabTransition
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private lateinit var sessionManager: SessionManager
    private lateinit var authRepository: AuthRepository
    private var latestSaleId: Int? = null
    private var refreshJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupTabTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        sessionManager = SessionManager(requireContext())
        authRepository = AuthRepository(requireContext())

        bindAllFromCurrentState()
        binding.swipeRefresh.applyPusaTheme { refreshData() }
        observeLiveSummaries()
        setupClickListeners()
        fetchInitialHomeData()
    }

    private suspend fun syncRemoteHomeSummaries() {
        val ctx = context ?: return

        withTimeoutOrNull(6_000L) {
            InventoryRepository.fetchIngredientsFromApi(ctx)
        }
        if (_binding == null || !isAdded) return

        withTimeoutOrNull(6_000L) {
            ExpenseRepository.syncExpensesFromApi(ctx)
        }
        if (_binding == null || !isAdded) return

        withTimeoutOrNull(6_000L) {
            SalesRepository.syncSalesFromApi(ctx)
        }
        if (_binding == null || !isAdded) return

        withTimeoutOrNull(6_000L) {
            NotificationRepository.refresh()
        }
    }

    private fun fetchInitialHomeData() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                syncRemoteHomeSummaries()
                if (_binding == null || !isAdded) return@launch
                bindAllFromCurrentState()
            } catch (_: Exception) {
                // Tetap gunakan state lokal yang sudah ada jika fetch awal gagal
            }
        }
    }

    private fun bindAllFromCurrentState() {
        if (_binding == null || !isAdded) return
        bindHeader()
        bindTodaySales()
        bindLowStock(InventoryRepository.ingredients.value)
        bindTodayExpenses()
        bindActiveOrders(PurchaseOrderRepository.orders.value)
    }

    private fun refreshData() {
        refreshJob?.cancel()
        refreshJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                _binding?.swipeRefresh?.isRefreshing = true
                bindAllFromCurrentState()
                syncRemoteHomeSummaries()
                if (_binding == null || !isAdded) return@launch
                bindAllFromCurrentState()
            } finally {
                _binding?.swipeRefresh?.isRefreshing = false
            }
        }
    }

    private fun bindHeader() {
        val currentBinding = _binding ?: return
        val fullName = sessionManager.getFullName().orEmpty().ifBlank { "Karyawan" }
        currentBinding.tvGreeting.text = DateFormatter.getGreeting()
        currentBinding.tvUserName.text = fullName
        currentBinding.tvHeroDate.text = DateFormatter.formatDate()

        val words = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        currentBinding.tvProfileInitials.text = when {
            words.size >= 2 -> "${words[0][0]}${words[1][0]}".uppercase()
            words.size == 1 -> words[0].take(2).uppercase()
            else -> "KR"
        }
    }

    private fun observeLiveSummaries() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    SalesRepository.sales.collect {
                        if (_binding != null && isAdded) {
                            bindTodaySales()
                        }
                    }
                }

                launch {
                    NotificationRepository.unreadCount.collect { unread ->
                        val currentBinding = _binding ?: return@collect
                        if (!isAdded) return@collect
                        currentBinding.tvNotificationBadge.isVisible = unread > 0
                        currentBinding.tvNotificationBadge.text = unread.toString()
                    }
                }

                launch {
                    InventoryRepository.ingredients.collect { ingredients ->
                        if (_binding != null && isAdded) {
                            bindLowStock(ingredients)
                        }
                    }
                }

                launch {
                    ExpenseRepository.batches.collect {
                        if (_binding != null && isAdded) {
                            bindTodayExpenses()
                        }
                    }
                }

                launch {
                    PurchaseOrderRepository.orders.collect { orders ->
                        if (_binding != null && isAdded) {
                            bindActiveOrders(orders)
                        }
                    }
                }
            }
        }
    }

    private fun bindTodaySales() {
        val currentBinding = _binding ?: return
        val summary = SalesRepository.getTodaySummary()
        currentBinding.tvTodaySales.text = CurrencyFormatter.format(summary.totalAmount)
        currentBinding.tvSalesBreakdown.text =
            "${summary.transactionCount} transaksi · Tunai ${CurrencyFormatter.format(summary.cashAmount)} · QRIS ${CurrencyFormatter.format(summary.qrisAmount)}"

        val latest = summary.latestSale
        latestSaleId = latest?.saleId
        if (latest != null) {
            currentBinding.tvLastTrxCode.text = latest.saleNumber
            currentBinding.tvLastTrxMeta.text =
                "${latest.confirmedTimeLabel} · ${CurrencyFormatter.format(latest.totalAmount)}"
        } else {
            currentBinding.tvLastTrxCode.text = "-"
            currentBinding.tvLastTrxMeta.text = "Belum ada transaksi"
        }
    }

    private fun bindLowStock(ingredients: List<Ingredient>) {
        val currentBinding = _binding ?: return
        val lowOrOut = ingredients.filter {
            it.isActive &&
                    (it.stockStatus == StockStatus.LOW || it.stockStatus == StockStatus.OUT)
        }
        val count = lowOrOut.size
        currentBinding.bannerLowStock.isVisible = count > 0
        if (count > 0) {
            val names = lowOrOut.joinToString(", ") { it.ingredientName }
            currentBinding.tvLowStockDesc.text =
                "$count bahan baku di bawah batas minimum ($names)"
            currentBinding.tvLowStockCount.text = "$count bahan"
            currentBinding.tvLowStockNames.text = names
        } else {
            currentBinding.tvLowStockCount.text = "0 bahan"
            currentBinding.tvLowStockNames.text = "Semua stok aman"
        }
    }

    private fun bindTodayExpenses() {
        val currentBinding = _binding ?: return
        val todayExp = ExpenseRepository.getTodaySummary()
        currentBinding.tvExpenseTodayValue.text = CurrencyFormatter.format(todayExp.totalAmount)
        currentBinding.tvExpenseTodayMeta.text = "${todayExp.itemCount} catatan hari ini"
    }

    private fun bindActiveOrders(orders: List<PurchaseOrder>) {
        val currentBinding = _binding ?: return
        val active = orders.filter { it.status == OrderStatus.ORDERED }
        val firstActive = active.firstOrNull()
        if (firstActive != null) {
            val elapsedSec = ((System.currentTimeMillis() - firstActive.orderDateMillis) / 1000L)
                .coerceAtLeast(60L)
            currentBinding.tvActiveOrderCode.text = firstActive.orderNumber
            currentBinding.tvActiveOrderMeta.text =
                "${active.size} aktif · ${LeadTimeFormatter.formatShort(elapsedSec)}"
        } else {
            currentBinding.tvActiveOrderCode.text = "0 pesanan"
            currentBinding.tvActiveOrderMeta.text = "Semua pesanan diterima"
        }
    }

    private fun setupClickListeners() {
        val mainActivity = activity as? MainActivity

        MotionHelper.attachPressScale(binding.btnOpenCashier)
        MotionHelper.attachPressScale(binding.btnProfileAvatar, 0.94f)

        binding.btnNotifications.setOnClickListener {
            findNavController().navigatePush(R.id.notificationsFragment)
        }

        binding.btnProfileAvatar.setOnClickListener {
            findNavController().navigatePush(R.id.accountsFragment)
        }

        binding.btnOpenCashier.setOnClickListener {
            it.performLightHaptic()
            mainActivity?.navigateToTab(R.id.cashierFragment)
        }

        binding.btnViewLowStock.setOnClickListener {
            mainActivity?.navigateToTab(R.id.inventoryFragment)
        }

        binding.cardExpenseToday.setOnClickListener {
            findNavController().navigatePush(R.id.financeFragment)
        }

        binding.cardLastTransaction.setOnClickListener {
            val saleId = latestSaleId
            if (saleId != null) {
                val args = Bundle().apply { putInt("saleId", saleId) }
                findNavController().navigatePush(R.id.transactionDetailFragment, args)
            } else {
                mainActivity?.navigateToTab(R.id.historyFragment)
            }
        }

        binding.cardLowStockTile.setOnClickListener {
            mainActivity?.navigateToTab(R.id.inventoryFragment)
        }

        binding.cardActiveOrderTile.setOnClickListener {
            mainActivity?.navigateToTab(R.id.ordersFragment)
        }

        // Menu Lainnya
        binding.menuFinance.setOnClickListener {
            findNavController().navigatePush(R.id.financeFragment)
        }

        binding.menuReports.setOnClickListener {
            findNavController().navigatePush(R.id.reportsFragment)
        }

        binding.menuExpenses.setOnClickListener {
            findNavController().navigatePush(R.id.expensesFragment)
        }

        binding.menuProducts.setOnClickListener {
            findNavController().navigatePush(R.id.productsFragment)
        }

        binding.menuStockCheck.setOnClickListener {
            findNavController().navigatePush(R.id.stockCheckFragment)
        }

        binding.menuAccounts.setOnClickListener {
            findNavController().navigatePush(R.id.accountsFragment)
        }

        binding.menuLogout.setOnClickListener {
            showLogoutConfirmationDialog()
        }
    }

    private fun showLogoutConfirmationDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.logout_dialog_title)
            .setMessage(R.string.logout_dialog_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.logout_confirm) { _, _ ->
                performLogout()
            }
            .show()
    }

    private fun performLogout() {
        viewLifecycleOwner.lifecycleScope.launch {
            authRepository.logout()
            findNavController().navigateFade(
                destinationId = R.id.loginFragment,
                popUpToId = R.id.nav_graph,
                inclusive = true
            )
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
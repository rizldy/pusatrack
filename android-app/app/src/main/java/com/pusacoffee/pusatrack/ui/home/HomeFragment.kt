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
import androidx.navigation.NavOptions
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

        bindHeader()
        binding.swipeRefresh.applyPusaTheme { refreshData() }
        observeLiveSummaries()
        setupClickListeners()
    }

    private fun refreshData() {
        refreshJob?.cancel()
        refreshJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                binding.swipeRefresh.isRefreshing = true
                InventoryRepository.fetchIngredientsFromApi()
                ProductRepository.fetchProductsFromApi()
                if (_binding == null) return@launch
                NotificationRepository.refresh()
                bindHeader()
                bindTodaySales()
                bindLowStock(InventoryRepository.ingredients.value)
                bindTodayExpenses()
                bindActiveOrders(PurchaseOrderRepository.orders.value)
            } finally {
                _binding?.swipeRefresh?.isRefreshing = false
            }
        }
    }

    private fun bindHeader() {
        val fullName = sessionManager.getFullName().orEmpty().ifBlank { "Karyawan" }
        binding.tvGreeting.text = DateFormatter.getGreeting()
        binding.tvUserName.text = fullName
        binding.tvHeroDate.text = DateFormatter.formatDate()

        val words = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        binding.tvProfileInitials.text = when {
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
                        bindTodaySales()
                    }
                }

                launch {
                    NotificationRepository.unreadCount.collect { unread ->
                        binding.tvNotificationBadge.isVisible = unread > 0
                        binding.tvNotificationBadge.text = unread.toString()
                    }
                }

                launch {
                    InventoryRepository.ingredients.collect { ingredients ->
                        bindLowStock(ingredients)
                    }
                }

                launch {
                    ExpenseRepository.batches.collect {
                        bindTodayExpenses()
                    }
                }

                launch {
                    PurchaseOrderRepository.orders.collect { orders ->
                        bindActiveOrders(orders)
                    }
                }
            }
        }
    }

    private fun bindTodaySales() {
        val summary = SalesRepository.getTodaySummary()
        binding.tvTodaySales.text = CurrencyFormatter.format(summary.totalAmount)
        binding.tvSalesBreakdown.text =
            "${summary.transactionCount} transaksi · Tunai ${CurrencyFormatter.format(summary.cashAmount)} · QRIS ${CurrencyFormatter.format(summary.qrisAmount)}"

        val latest = summary.latestSale
        latestSaleId = latest?.saleId
        if (latest != null) {
            binding.tvLastTrxCode.text = latest.saleNumber
            binding.tvLastTrxMeta.text =
                "${latest.confirmedTimeLabel} · ${CurrencyFormatter.format(latest.totalAmount)}"
        } else {
            binding.tvLastTrxCode.text = "-"
            binding.tvLastTrxMeta.text = "Belum ada transaksi"
        }
    }

    private fun bindLowStock(ingredients: List<Ingredient>) {
        val lowOrOut = ingredients.filter {
            it.isActive &&
                (it.stockStatus == StockStatus.LOW || it.stockStatus == StockStatus.OUT)
        }
        val count = lowOrOut.size
        binding.bannerLowStock.isVisible = count > 0
        if (count > 0) {
            val names = lowOrOut.joinToString(", ") { it.ingredientName }
            binding.tvLowStockDesc.text =
                "$count bahan baku di bawah batas minimum ($names)"
            binding.tvLowStockCount.text = "$count bahan"
            binding.tvLowStockNames.text = names
        } else {
            binding.tvLowStockCount.text = "0 bahan"
            binding.tvLowStockNames.text = "Semua stok aman"
        }
    }

    private fun bindTodayExpenses() {
        val todayExp = ExpenseRepository.getTodaySummary()
        binding.tvExpenseTodayValue.text = CurrencyFormatter.format(todayExp.totalAmount)
        binding.tvExpenseTodayMeta.text = "${todayExp.itemCount} catatan hari ini"
    }

    private fun bindActiveOrders(orders: List<PurchaseOrder>) {
        val active = orders.filter { it.status == OrderStatus.ORDERED }
        val firstActive = active.firstOrNull()
        if (firstActive != null) {
            val elapsedSec = ((System.currentTimeMillis() - firstActive.orderDateMillis) / 1000L)
                .coerceAtLeast(60L)
            binding.tvActiveOrderCode.text = firstActive.orderNumber
            binding.tvActiveOrderMeta.text =
                "${active.size} aktif · ${LeadTimeFormatter.formatShort(elapsedSec)}"
        } else {
            binding.tvActiveOrderCode.text = "0 pesanan"
            binding.tvActiveOrderMeta.text = "Semua pesanan diterima"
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

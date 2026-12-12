package com.pusacoffee.pusatrack.ui.orders

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.model.LeadTimeFormatter
import com.pusacoffee.pusatrack.data.model.OrderStatus
import com.pusacoffee.pusatrack.data.model.PurchaseOrder
import com.pusacoffee.pusatrack.data.repository.InventoryRepository
import com.pusacoffee.pusatrack.data.repository.NotificationRepository
import com.pusacoffee.pusatrack.data.repository.PurchaseOrderRepository
import com.pusacoffee.pusatrack.databinding.FragmentOrdersBinding
import com.pusacoffee.pusatrack.databinding.ItemActiveOrderBinding
import com.pusacoffee.pusatrack.databinding.ItemReceivedOrderBinding
import com.pusacoffee.pusatrack.utils.applyPusaTheme
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.setupTabTransition
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class OrdersFragment : Fragment() {

    private var _binding: FragmentOrdersBinding? = null
    private val binding get() = _binding!!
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
        _binding = FragmentOrdersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.swipeRefresh.applyPusaTheme { refreshData() }

        binding.btnNotifications.setOnClickListener {
            findNavController().navigatePush(R.id.notificationsFragment)
        }

        binding.fabCreateOrder.setOnClickListener {
            findNavController().navigatePush(R.id.createOrderFragment)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    PurchaseOrderRepository.orders.collect { orders ->
                        renderOrdersScreen(orders)
                    }
                }
                launch {
                    NotificationRepository.unreadCount.collect { unread ->
                        binding.tvNotificationBadge.isVisible = unread > 0
                        binding.tvNotificationBadge.text = unread.toString()
                    }
                }
            }
        }

        refreshData()
    }

    private fun renderOrdersScreen(orders: List<PurchaseOrder>) {
        val stats = PurchaseOrderRepository.getLeadTimeStats()
        binding.tvAvgLeadTime.text = if (stats.completedCount > 0) {
            LeadTimeFormatter.formatLong(stats.avgSeconds)
        } else {
            "-"
        }
        binding.tvCompletedCount.text = "dari ${stats.completedCount} pesanan diterima"
        binding.tvFastestLeadTime.text = if (stats.completedCount > 0) {
            LeadTimeFormatter.formatShort(stats.fastestSeconds)
        } else {
            "-"
        }
        binding.tvSlowestLeadTime.text = if (stats.completedCount > 0) {
            LeadTimeFormatter.formatShort(stats.slowestSeconds)
        } else {
            "-"
        }

        val activeOrders = orders.filter { it.status == OrderStatus.ORDERED }
        val receivedOrders = orders.filter { it.status == OrderStatus.RECEIVED }

        binding.containerActiveOrders.removeAllViews()
        binding.layoutEmptyActive.isVisible = activeOrders.isEmpty()

        val avgShort = if (stats.completedCount > 0) {
            LeadTimeFormatter.formatShort(stats.avgSeconds)
        } else {
            "-"
        }

        for (order in activeOrders) {
            val itemBinding = ItemActiveOrderBinding.inflate(
                layoutInflater,
                binding.containerActiveOrders,
                false
            )
            itemBinding.tvOrderNumber.text = order.orderNumber
            itemBinding.tvSupplier.text = "${order.supplierName} · oleh ${order.userName}"
            itemBinding.tvStepOrdered.text =
                "Dipesan · ${order.orderDateLabel} ${order.orderTimeLabel}"

            val elapsedSec = ((System.currentTimeMillis() - order.orderDateMillis) / 1000L)
                .coerceAtLeast(60L)
            itemBinding.tvStepInTransit.text =
                "Dalam perjalanan · ${LeadTimeFormatter.formatShort(elapsedSec)} (rata-rata $avgShort)"

            itemBinding.tvItemsSummary.text = order.details.joinToString(", ") {
                "${it.ingredientName} (${it.quantity} ${it.purchaseUnit})"
            }

            itemBinding.btnConfirmReceive.setOnClickListener {
                val args = Bundle().apply { putInt("orderId", order.orderId) }
                findNavController().navigatePush(R.id.receiveOrderFragment, args)
            }

            binding.containerActiveOrders.addView(itemBinding.root)
        }

        binding.containerReceivedOrders.removeAllViews()
        if (receivedOrders.isEmpty()) {
            val emptyTv = TextView(requireContext()).apply {
                text = "Belum ada riwayat pesanan yang diterima."
                setTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted))
                textSize = 13f
                setPadding(4, 8, 4, 12)
            }
            binding.containerReceivedOrders.addView(emptyTv)
        } else {
            for (order in receivedOrders) {
                val recBinding = ItemReceivedOrderBinding.inflate(
                    layoutInflater,
                    binding.containerReceivedOrders,
                    false
                )
                recBinding.tvOrderNumber.text = "${order.orderNumber} · ${order.supplierName}"
                recBinding.tvReceivedDate.text = "Diterima ${order.receivedDateLabel ?: "-"}"
                recBinding.tvLeadTimeChip.text = LeadTimeFormatter.formatShort(order.leadTimeSeconds ?: 0L)
                binding.containerReceivedOrders.addView(recBinding.root)
            }
        }
    }

    private fun refreshData() {
        val ctx = context ?: return
        refreshJob?.cancel()
        refreshJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                PurchaseOrderRepository.syncOrdersFromApi(ctx)
                InventoryRepository.fetchIngredientsFromApi(ctx)
                NotificationRepository.refresh()
                if (_binding != null) {
                    renderOrdersScreen(PurchaseOrderRepository.orders.value)
                }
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
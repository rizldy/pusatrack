package com.pusacoffee.pusatrack.ui.cashier

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.data.repository.NotificationRepository
import com.pusacoffee.pusatrack.data.repository.ProductRepository
import com.pusacoffee.pusatrack.databinding.FragmentCashierBinding
import com.pusacoffee.pusatrack.databinding.ItemCartRowBinding
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.DateFormatter
import com.pusacoffee.pusatrack.utils.MotionHelper
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.performLightHaptic
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupTabTransition
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class CashierFragment : Fragment() {

    private var _binding: FragmentCashierBinding? = null
    private val binding get() = _binding!!

    private val cashierViewModel: CashierViewModel by activityViewModels()
    private lateinit var menuAdapter: CashierProductAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupTabTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCashierBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val fullName = SessionManager(requireContext()).getFullName().orEmpty().ifBlank { "Karyawan" }
        binding.tvCashierSubtitle.text = "Kasir: $fullName · ${DateFormatter.formatDate()}"

        binding.btnNotifications.setOnClickListener {
            findNavController().navigatePush(R.id.notificationsFragment)
        }

        menuAdapter = CashierProductAdapter { product ->
            binding.rvMenuProducts.performLightHaptic()
            cashierViewModel.addItem(product.productId)
        }
        binding.rvMenuProducts.layoutManager = GridLayoutManager(requireContext(), 2)
        binding.rvMenuProducts.adapter = menuAdapter

        binding.btnClearCart.setOnClickListener {
            it.performLightHaptic()
            cashierViewModel.clearCart()
        }

        MotionHelper.attachPressScale(binding.btnProceedPayment)
        binding.btnProceedPayment.setOnSafeClickListener {
            if (cashierViewModel.getTotalItemCount() > 0) {
                it.performLightHaptic()
                findNavController().navigatePush(R.id.paymentFragment)
            }
        }

        observeMenuAndCart()
        refreshProductsIfNeeded()
    }

    private fun refreshProductsIfNeeded() {
        viewLifecycleOwner.lifecycleScope.launch {
            val ctx = context ?: return@launch
            runCatching {
                ProductRepository.fetchProductsFromApi(ctx)
            }
        }
    }

    private fun observeMenuAndCart() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(
                        ProductRepository.products,
                        cashierViewModel.cart
                    ) { products, cartMap ->
                        val activeProducts = products.filter { it.isActive }
                        val menuItems = activeProducts.map { p ->
                            CashierMenuItem(p, cartMap[p.productId] ?: 0)
                        }
                        menuItems to cartMap
                    }.collect { (menuItems, _) ->
                        if (_binding == null || !isAdded) return@collect
                        menuAdapter.submitList(menuItems)
                        binding.tvEmptyMenu.isVisible = menuItems.isEmpty()
                        binding.rvMenuProducts.isVisible = menuItems.isNotEmpty()
                        renderCartSection()
                    }
                }
                launch {
                    NotificationRepository.unreadCount.collect { unread ->
                        if (_binding == null || !isAdded) return@collect
                        binding.tvNotificationBadge.isVisible = unread > 0
                        binding.tvNotificationBadge.text = unread.toString()
                    }
                }
            }
        }
    }

    private fun renderCartSection() {
        val ctx = context ?: return
        val currentBinding = _binding ?: return

        val lines = cashierViewModel.getCartLines()
        val hasItems = lines.isNotEmpty()

        currentBinding.btnClearCart.isVisible = hasItems
        currentBinding.tvEmptyCart.isVisible = !hasItems
        currentBinding.btnProceedPayment.isEnabled = hasItems
        currentBinding.btnProceedPayment.alpha = 1.0f
        currentBinding.btnProceedPayment.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                ctx,
                if (hasItems) R.color.primary_forest else R.color.btn_disabled_bg
            )
        )

        currentBinding.containerCartItems.removeAllViews()
        for (line in lines) {
            val rowBinding = ItemCartRowBinding.inflate(
                layoutInflater,
                currentBinding.containerCartItems,
                false
            )
            rowBinding.tvItemName.text = line.product.productName
            rowBinding.tvItemSubtotal.text =
                "${CurrencyFormatter.format(line.product.sellingPrice)} · Subtotal ${CurrencyFormatter.format(line.subtotal)}"
            rowBinding.tvQty.text = line.quantity.toString()

            rowBinding.btnMinus.setOnClickListener {
                it.performLightHaptic()
                cashierViewModel.decrementItem(line.product.productId)
            }
            rowBinding.btnPlus.setOnClickListener {
                it.performLightHaptic()
                cashierViewModel.addItem(line.product.productId)
            }
            currentBinding.containerCartItems.addView(rowBinding.root)
        }

        val totalItems = lines.sumOf { it.quantity }
        val totalAmount = lines.sumOf { it.subtotal }
        currentBinding.tvCartTotalLabel.text = "Total · $totalItems item"
        currentBinding.tvCartTotalAmount.text = CurrencyFormatter.format(totalAmount)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
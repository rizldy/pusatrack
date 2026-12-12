package com.pusacoffee.pusatrack.ui.orders

import android.os.Bundle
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
import com.pusacoffee.pusatrack.data.model.PurchaseOrder
import com.pusacoffee.pusatrack.data.repository.PurchaseOrderRepository
import com.pusacoffee.pusatrack.databinding.FragmentOrderCreatedBinding
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.MotionHelper
import com.pusacoffee.pusatrack.utils.applyPusaFont
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import kotlinx.coroutines.launch

class OrderCreatedFragment : Fragment() {

    private var _binding: FragmentOrderCreatedBinding? = null
    private val binding get() = _binding!!

    private var currentOrder: PurchaseOrder? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisXTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOrderCreatedBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val orderId = arguments?.getInt("orderId", -1) ?: -1
        val resolvedOrder = PurchaseOrderRepository.getOrderById(orderId)
            ?: PurchaseOrderRepository.getAllOrders().firstOrNull()

        if (resolvedOrder == null) {
            findNavController().navigateUp()
            return
        }

        renderOrder(resolvedOrder)

        val ctx = context
        if (ctx != null) {
            viewLifecycleOwner.lifecycleScope.launch {
                PurchaseOrderRepository.syncOrdersFromApi(ctx)
                val synced = PurchaseOrderRepository.getOrderById(orderId)
                    ?: PurchaseOrderRepository.getOrderById(resolvedOrder.orderId)
                    ?: PurchaseOrderRepository.getAllOrders().firstOrNull()
                if (synced != null && _binding != null) {
                    renderOrder(synced)
                }
            }
        }
    }

    private fun renderOrder(order: PurchaseOrder) {
        val b = _binding ?: return
        val ctx = context ?: return
        currentOrder = order

        val code = order.orderNumber.ifBlank { "PSN-${order.orderId}" }
        b.tvOrderCreatedSubtitle.text =
            "$code · ${CurrencyFormatter.format(order.totalAmount)}"

        b.containerOrderItems.removeAllViews()
        for (detail in order.details) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 6, 0, 6)
            }
            val left = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = detail.ingredientName
                setTextColor(ContextCompat.getColor(ctx, R.color.text_ink))
                textSize = 14f
                applyPusaFont(R.font.plus_jakarta_sans_medium)
            }
            val right = TextView(ctx).apply {
                text = "${detail.quantity} ${detail.purchaseUnit}"
                setTextColor(ContextCompat.getColor(ctx, R.color.primary_forest))
                textSize = 14f
                applyPusaFont(R.font.plus_jakarta_sans_semibold, tabularNumbers = true)
            }
            row.addView(left)
            row.addView(right)
            b.containerOrderItems.addView(row)
        }

        b.btnSendToWhatsApp.setOnClickListener {
            val targetOrder = currentOrder ?: order
            val args = Bundle().apply { putInt("orderId", targetOrder.orderId) }
            findNavController().navigatePush(R.id.whatsAppOrderFragment, args)
        }

        b.btnViewOrders.setOnClickListener {
            val navOptions = MotionHelper.fadeNavOptions(
                popUpToId = R.id.ordersFragment,
                inclusive = false,
                launchSingleTop = true
            )
            findNavController().navigate(R.id.ordersFragment, null, navOptions)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
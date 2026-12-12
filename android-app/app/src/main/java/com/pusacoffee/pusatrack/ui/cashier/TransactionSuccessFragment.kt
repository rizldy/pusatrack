package com.pusacoffee.pusatrack.ui.cashier

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.Sale
import com.pusacoffee.pusatrack.data.repository.SalesRepository
import com.pusacoffee.pusatrack.databinding.FragmentTransactionSuccessBinding
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.MotionHelper
import com.pusacoffee.pusatrack.utils.applyPusaFont
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import kotlinx.coroutines.launch

class TransactionSuccessFragment : Fragment() {

    private var _binding: FragmentTransactionSuccessBinding? = null
    private val binding get() = _binding!!

    private var currentSale: Sale? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisXTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTransactionSuccessBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val saleId = arguments?.getInt("saleId", -1) ?: -1
        if (saleId <= 0) {
            findNavController().navigateUp()
            return
        }

        val cachedSale = SalesRepository.getSaleById(saleId)
        if (cachedSale != null) {
            bindSale(cachedSale)
        } else {
            viewLifecycleOwner.lifecycleScope.launch {
                val apiService = RetrofitClient.getInstance() ?: RetrofitClient.getApiService(requireContext())
                val fetched = runCatching {
                    val res = apiService.getSaleDetail(saleId)
                    if (res.isSuccessful && res.body()?.isSuccess == true) res.body()?.data else null
                }.getOrNull()

                if (_binding == null) return@launch
                if (fetched != null) {
                    bindSale(fetched)
                } else {
                    findNavController().navigateUp()
                }
            }
        }

        binding.btnNewTransaction.setOnClickListener {
            val navOptions = MotionHelper.fadeNavOptions(
                popUpToId = R.id.cashierFragment,
                inclusive = false,
                launchSingleTop = true
            )
            findNavController().navigate(R.id.cashierFragment, null, navOptions)
        }

        binding.btnViewSaleDetail.setOnClickListener {
            val targetId = currentSale?.saleId ?: saleId
            findNavController().navigatePush(
                R.id.transactionDetailFragment,
                bundleOf("saleId" to targetId)
            )
        }
    }

    private fun bindSale(sale: Sale) {
        currentSale = sale
        binding.tvSuccessSubtitle.text =
            "${sale.saleNumber} · ${CurrencyFormatter.format(sale.totalAmount)} · ${sale.paymentMethod.displayLabel}"

        val ctx = requireContext()
        binding.containerStockEffects.removeAllViews()
        if (sale.stockEffects.isEmpty()) {
            val emptyTv = TextView(ctx).apply {
                text = "Tidak ada bahan baku yang berkurang pada transaksi ini."
                setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                textSize = 13f
            }
            binding.containerStockEffects.addView(emptyTv)
        } else {
            for (effect in sale.stockEffects) {
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 8, 0, 8)
                }
                val nameTv = TextView(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    text = effect.ingredientName
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_ink))
                    textSize = 14f
                    applyPusaFont(R.font.plus_jakarta_sans_medium)
                }
                val deltaTv = TextView(ctx).apply {
                    text = "-${Ingredient.formatNumber(effect.usedQuantity)} ${effect.usageUnit} · sisa ${Ingredient.formatNumber(effect.stockAfter)} ${effect.usageUnit}"
                    setTextColor(ContextCompat.getColor(ctx, R.color.tertiary_text))
                    textSize = 12f
                    applyPusaFont(R.font.plus_jakarta_sans_semibold, tabularNumbers = true)
                }
                row.addView(nameTv)
                row.addView(deltaTv)
                binding.containerStockEffects.addView(row)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
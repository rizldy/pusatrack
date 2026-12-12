package com.pusacoffee.pusatrack.ui.history

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.MainActivity
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.PaymentMethod
import com.pusacoffee.pusatrack.data.model.Sale
import com.pusacoffee.pusatrack.data.repository.SalesRepository
import com.pusacoffee.pusatrack.databinding.FragmentTransactionDetailBinding
import com.pusacoffee.pusatrack.utils.CurrencyFormatter
import com.pusacoffee.pusatrack.utils.applyPusaFont
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import kotlinx.coroutines.launch

class TransactionDetailFragment : Fragment() {

    private var _binding: FragmentTransactionDetailBinding? = null
    private val binding get() = _binding!!

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisXTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTransactionDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnBackToHistory.setOnClickListener {
            (activity as? MainActivity)?.navigateToTab(R.id.historyFragment)
                ?: findNavController().navigateUp()
        }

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
                val apiService = RetrofitClient.getInstance()
                    ?: RetrofitClient.getApiService(requireContext())
                val fetched = runCatching {
                    val res = apiService.getSaleDetail(saleId)
                    if (res.isSuccessful && res.body()?.isSuccess == true) res.body()?.data else null
                }.getOrNull()

                if (_binding == null) return@launch
                if (fetched != null) {
                    bindSale(fetched)
                } else {
                    Toast.makeText(
                        requireContext(),
                        "Detail transaksi tidak ditemukan.",
                        Toast.LENGTH_SHORT
                    ).show()
                    findNavController().navigateUp()
                }
            }
        }
    }

    private fun bindSale(sale: Sale) {
        binding.tvSaleNumber.text = sale.saleNumber.ifBlank { "TRX-${sale.saleId}" }
        val metaParts = listOfNotNull(
            sale.confirmedDateLabel.takeIf { it.isNotBlank() } ?: sale.saleDate,
            sale.confirmedTimeLabel.takeIf { it.isNotBlank() },
            sale.userName.takeIf { it.isNotBlank() }
        )
        binding.tvSaleMeta.text = metaParts.joinToString(" · ")

        val ctx = requireContext()
        binding.containerOrderDetails.removeAllViews()
        for (detail in sale.details) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 6, 0, 6)
            }
            val leftCol = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                orientation = LinearLayout.VERTICAL
            }
            val nameTv = TextView(ctx).apply {
                text = detail.productName.ifBlank { "Produk #${detail.productId}" }
                setTextColor(ContextCompat.getColor(ctx, R.color.text_ink))
                textSize = 14f
                applyPusaFont(R.font.plus_jakarta_sans_medium)
            }
            val qtyPriceTv = TextView(ctx).apply {
                text = "${detail.quantity} × ${CurrencyFormatter.format(detail.sellingPriceSnapshot)}"
                setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                textSize = 12f
                applyPusaFont(R.font.plus_jakarta_sans, tabularNumbers = true)
            }
            leftCol.addView(nameTv)
            leftCol.addView(qtyPriceTv)

            val subtotalTv = TextView(ctx).apply {
                text = CurrencyFormatter.format(detail.subtotal)
                setTextColor(ContextCompat.getColor(ctx, R.color.text_ink))
                textSize = 14f
                applyPusaFont(R.font.plus_jakarta_sans_semibold, tabularNumbers = true)
            }
            row.addView(leftCol)
            row.addView(subtotalTv)
            binding.containerOrderDetails.addView(row)
        }

        binding.tvOrderTotal.text = CurrencyFormatter.format(sale.totalAmount)
        binding.tvPaymentMethod.text = sale.paymentMethod.displayLabel

        val isCash = sale.paymentMethod == PaymentMethod.CASH
        binding.rowReceived.isVisible = isCash && sale.amountReceived > 0L
        binding.rowChange.isVisible = isCash && sale.amountReceived > 0L
        if (isCash && sale.amountReceived > 0L) {
            binding.tvAmountReceived.text = CurrencyFormatter.format(sale.amountReceived)
            binding.tvChangeAmount.text = CurrencyFormatter.format(sale.changeAmount)
        }

        binding.containerIngredientsUsed.removeAllViews()
        if (sale.stockEffects.isEmpty()) {
            val emptyTv = TextView(ctx).apply {
                text = "Tidak ada bahan baku terpakai."
                setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                textSize = 13f
            }
            binding.containerIngredientsUsed.addView(emptyTv)
        } else {
            for (effect in sale.stockEffects) {
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 6, 0, 6)
                }
                val nameTv = TextView(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    text = effect.ingredientName
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_ink))
                    textSize = 14f
                    applyPusaFont(R.font.plus_jakarta_sans_medium)
                }
                val usedTv = TextView(ctx).apply {
                    text = "-${Ingredient.formatNumber(effect.usedQuantity)} ${effect.usageUnit}"
                    setTextColor(ContextCompat.getColor(ctx, R.color.tertiary_text))
                    textSize = 14f
                    applyPusaFont(R.font.plus_jakarta_sans_semibold, tabularNumbers = true)
                }
                row.addView(nameTv)
                row.addView(usedTv)
                binding.containerIngredientsUsed.addView(row)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
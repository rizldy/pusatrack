package com.pusacoffee.pusatrack.ui.products

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.repository.InventoryRepository
import com.pusacoffee.pusatrack.data.repository.ProductRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentProductsBinding
import com.pusacoffee.pusatrack.utils.applyPusaTheme
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ProductsFragment : Fragment() {

    private var _binding: FragmentProductsBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: ProductAdapter
    private var refreshJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisXTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProductsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        RetrofitClient.getApiService(requireContext())

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.swipeRefresh.applyPusaTheme { refreshData() }
        binding.fabAddProduct.setOnClickListener {
            findNavController().navigatePush(R.id.addProductFragment)
        }

        adapter = ProductAdapter { product ->
            findNavController().navigatePush(
                R.id.productDetailFragment,
                bundleOf("productId" to product.productId)
            )
        }
        binding.rvProducts.setHasFixedSize(true)
        binding.rvProducts.layoutManager = LinearLayoutManager(requireContext())
        binding.rvProducts.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    ProductRepository.products,
                    InventoryRepository.ingredients
                ) { products, _ ->
                    products.map { product ->
                        ProductListItem(
                            product = product,
                            costSummary = ProductRepository.calculateProductCost(product)
                        )
                    }
                }.collect { list ->
                    adapter.submitList(list)
                    binding.tvEmptyProducts.isVisible = list.isEmpty()
                    binding.rvProducts.isVisible = list.isNotEmpty()
                }
            }
        }

        refreshData()
    }

    private fun refreshData() {
        refreshJob?.cancel()
        refreshJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                binding.swipeRefresh.isRefreshing = true
                RetrofitClient.getApiService(requireContext())
                InventoryRepository.fetchIngredientsFromApi()
                val productResult = ProductRepository.fetchProductsFromApi()
                if (_binding == null) return@launch

                if (productResult is RepoResult.Error) {
                    Toast.makeText(requireContext(), productResult.message, Toast.LENGTH_SHORT).show()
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
package com.pusacoffee.pusatrack.ui.inventory

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.StockStatus
import com.pusacoffee.pusatrack.data.repository.InventoryRepository
import com.pusacoffee.pusatrack.data.repository.NotificationRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentInventoryBinding
import com.pusacoffee.pusatrack.utils.applyPusaTheme
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.performLightHaptic
import com.pusacoffee.pusatrack.utils.setupTabTransition
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class InventoryFragment : Fragment() {

    private var _binding: FragmentInventoryBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: IngredientAdapter
    private var selectedFilter: StockStatus? = null
    private var searchQuery: String = ""
    private var allIngredients: List<Ingredient> = emptyList()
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
        _binding = FragmentInventoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupControls()
        observeIngredients()
        fetchIngredientsInitial()
    }

    private fun setupRecyclerView() {
        adapter = IngredientAdapter { ingredient ->
            findNavController().navigatePush(
                R.id.ingredientDetailFragment,
                bundleOf("ingredientId" to ingredient.ingredientId)
            )
        }
        binding.rvIngredients.setHasFixedSize(true)
        binding.rvIngredients.layoutManager = LinearLayoutManager(requireContext())
        binding.rvIngredients.adapter = adapter
    }

    private fun setupControls() {
        binding.swipeRefresh.applyPusaTheme { refreshData() }

        binding.btnStockCheck.setOnClickListener {
            findNavController().navigatePush(R.id.stockCheckFragment)
        }

        binding.btnNotifications.setOnClickListener {
            findNavController().navigatePush(R.id.notificationsFragment)
        }

        binding.fabAddIngredient.setOnClickListener {
            findNavController().navigatePush(R.id.addIngredientFragment)
        }

        binding.etSearch.setOnFocusChangeListener { _, hasFocus ->
            binding.containerSearch.isActivated = hasFocus
        }

        binding.etSearch.doAfterTextChanged { editable ->
            searchQuery = editable?.toString().orEmpty().trim()
            applyFilterAndRender()
        }

        binding.chipAll.setOnClickListener { it.performLightHaptic(); selectFilter(null) }
        binding.chipSafe.setOnClickListener { it.performLightHaptic(); selectFilter(StockStatus.SAFE) }
        binding.chipLow.setOnClickListener { it.performLightHaptic(); selectFilter(StockStatus.LOW) }
        binding.chipOut.setOnClickListener { it.performLightHaptic(); selectFilter(StockStatus.OUT) }
    }

    private fun selectFilter(status: StockStatus?) {
        selectedFilter = status
        updateChipStyles()
        applyFilterAndRender()
    }

    private fun updateChipStyles() {
        if (_binding == null || !isAdded) return
        styleChip(binding.chipAll, selectedFilter == null)
        styleChip(binding.chipSafe, selectedFilter == StockStatus.SAFE)
        styleChip(binding.chipLow, selectedFilter == StockStatus.LOW)
        styleChip(binding.chipOut, selectedFilter == StockStatus.OUT)
    }

    private fun styleChip(chip: TextView, selected: Boolean) {
        val ctx = context ?: return
        if (selected) {
            chip.setBackgroundResource(R.drawable.bg_chip_selected)
            chip.setTextColor(ContextCompat.getColor(ctx, R.color.bg_white))
        } else {
            chip.setBackgroundResource(R.drawable.bg_chip_unselected)
            chip.setTextColor(ContextCompat.getColor(ctx, R.color.text_chip_inactive))
        }
    }

    private fun observeIngredients() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    InventoryRepository.ingredients.collect { list ->
                        if (_binding == null || !isAdded) return@collect
                        allIngredients = list.filter { it.isActive }
                        updateCountsAndBanner()
                        updateChipStyles()
                        applyFilterAndRender()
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

    private fun fetchIngredientsInitial() {
        viewLifecycleOwner.lifecycleScope.launch {
            _binding?.swipeRefresh?.isRefreshing = true
            try {
                when (val result = InventoryRepository.fetchIngredientsFromApi(context)) {
                    is RepoResult.Success -> Unit
                    is RepoResult.Error -> {
                        val ctx = context
                        if (_binding != null && isAdded && ctx != null) {
                            Toast.makeText(ctx, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } finally {
                _binding?.swipeRefresh?.isRefreshing = false
            }
        }
    }

    private fun updateCountsAndBanner() {
        val currentBinding = _binding ?: return
        val total = allIngredients.size
        val safeCount = allIngredients.count { it.stockStatus == StockStatus.SAFE }
        val lowCount = allIngredients.count { it.stockStatus == StockStatus.LOW }
        val outCount = allIngredients.count { it.stockStatus == StockStatus.OUT }

        currentBinding.chipAll.text = "Semua ($total)"
        currentBinding.chipSafe.text = "Aman ($safeCount)"
        currentBinding.chipLow.text = "Menipis ($lowCount)"
        currentBinding.chipOut.text = "Habis ($outCount)"

        val attentionCount = lowCount + outCount
        currentBinding.bannerLowStock.isVisible = attentionCount > 0
        if (attentionCount > 0) {
            currentBinding.tvLowStockBanner.text = when {
                outCount > 0 && lowCount > 0 ->
                    "$outCount bahan habis dan $lowCount bahan menipis — segera lakukan pengadaan."
                outCount > 0 ->
                    "$outCount bahan baku habis — segera lakukan pengadaan."
                else ->
                    "$lowCount bahan baku berada di bawah batas minimum."
            }
        }
    }

    private fun applyFilterAndRender() {
        val currentBinding = _binding ?: return
        val filtered = allIngredients.filter { item ->
            val matchesStatus = selectedFilter == null || item.stockStatus == selectedFilter
            val matchesQuery = searchQuery.isEmpty() ||
                    item.ingredientName.contains(searchQuery, ignoreCase = true)
            matchesStatus && matchesQuery
        }
        adapter.submitList(filtered)
        currentBinding.layoutEmpty.isVisible = filtered.isEmpty()
        currentBinding.rvIngredients.isVisible = filtered.isNotEmpty()
    }

    private fun refreshData() {
        refreshJob?.cancel()
        refreshJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                when (val result = InventoryRepository.fetchIngredientsFromApi(context)) {
                    is RepoResult.Success -> Unit
                    is RepoResult.Error -> {
                        val ctx = context
                        if (_binding != null && isAdded && ctx != null) {
                            Toast.makeText(ctx, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                if (_binding == null || !isAdded) return@launch
                NotificationRepository.refresh()
                allIngredients = InventoryRepository.ingredients.value.filter { it.isActive }
                updateCountsAndBanner()
                updateChipStyles()
                applyFilterAndRender()
            } finally {
                _binding?.swipeRefresh?.isRefreshing = false
            }
        }
    }

    override fun onDestroyView() {
        refreshJob?.cancel()
        _binding?.swipeRefresh?.setOnRefreshListener(null)
        _binding?.swipeRefresh?.isRefreshing = false
        _binding = null
        super.onDestroyView()
    }
}
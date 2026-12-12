package com.pusacoffee.pusatrack.ui.accounts

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.data.model.User
import com.pusacoffee.pusatrack.data.repository.AccountRepository
import com.pusacoffee.pusatrack.databinding.FragmentAccountsBinding
import com.pusacoffee.pusatrack.utils.applyPusaTheme
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.performLightHaptic
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class AccountsFragment : Fragment() {

    private var _binding: FragmentAccountsBinding? = null
    private val binding get() = _binding!!

    private enum class StatusFilter { ALL, ACTIVE, INACTIVE }

    private lateinit var adapter: AccountAdapter
    private var selectedFilter: StatusFilter = StatusFilter.ALL
    private var searchQuery: String = ""
    private var allUsers: List<User> = emptyList()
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
        _binding = FragmentAccountsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val ctx = context ?: return
        val currentUserId = SessionManager(ctx).getUserId()
        adapter = AccountAdapter(currentUserId) { user ->
            val args = Bundle().apply { putInt("userId", user.userId) }
            findNavController().navigatePush(R.id.accountDetailFragment, args)
        }

        binding.rvAccounts.setHasFixedSize(true)
        binding.rvAccounts.layoutManager = LinearLayoutManager(ctx)
        binding.rvAccounts.adapter = adapter

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.swipeRefresh.applyPusaTheme { refreshData() }
        binding.fabAddAccount.setOnClickListener {
            findNavController().navigatePush(R.id.addAccountFragment)
        }

        binding.etSearch.setOnFocusChangeListener { _, hasFocus ->
            _binding?.containerSearch?.isActivated = hasFocus
        }
        binding.etSearch.doAfterTextChanged { editable ->
            searchQuery = editable?.toString().orEmpty().trim()
            applyFilterAndRender()
        }

        binding.chipAll.setOnClickListener { it.performLightHaptic(); selectFilter(StatusFilter.ALL) }
        binding.chipActive.setOnClickListener { it.performLightHaptic(); selectFilter(StatusFilter.ACTIVE) }
        binding.chipInactive.setOnClickListener { it.performLightHaptic(); selectFilter(StatusFilter.INACTIVE) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                AccountRepository.users.collect { list ->
                    allUsers = list
                    updateCountsAndSummary()
                    updateChipStyles()
                    applyFilterAndRender()
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            AccountRepository.fetchUsersFromApi(ctx)
        }
    }

    private fun selectFilter(filter: StatusFilter) {
        selectedFilter = filter
        updateChipStyles()
        applyFilterAndRender()
    }

    private fun updateCountsAndSummary() {
        val b = _binding ?: return
        val total = allUsers.size
        val activeCount = allUsers.count { it.isActive }
        val inactiveCount = total - activeCount

        b.tvSubtitleSummary.text = "$activeCount akun aktif · $inactiveCount nonaktif"
        b.chipAll.text = "Semua ($total)"
        b.chipActive.text = "Aktif ($activeCount)"
        b.chipInactive.text = "Nonaktif ($inactiveCount)"
    }

    private fun updateChipStyles() {
        val b = _binding ?: return
        styleChip(b.chipAll, selectedFilter == StatusFilter.ALL)
        styleChip(b.chipActive, selectedFilter == StatusFilter.ACTIVE)
        styleChip(b.chipInactive, selectedFilter == StatusFilter.INACTIVE)
    }

    private fun styleChip(chip: TextView, selected: Boolean) {
        val ctx = context ?: return
        chip.setBackgroundResource(if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected)
        chip.setTextColor(ContextCompat.getColor(ctx, if (selected) R.color.bg_white else R.color.text_chip_inactive))
    }

    private fun applyFilterAndRender() {
        val b = _binding ?: return
        val filtered = allUsers.filter { user ->
            val matchesStatus = when (selectedFilter) {
                StatusFilter.ALL -> true
                StatusFilter.ACTIVE -> user.isActive
                StatusFilter.INACTIVE -> !user.isActive
            }
            val matchesQuery = searchQuery.isEmpty() ||
                    user.fullName.contains(searchQuery, ignoreCase = true) ||
                    user.username.contains(searchQuery, ignoreCase = true)
            matchesStatus && matchesQuery
        }
        adapter.submitList(filtered)
        b.tvEmptyAccounts.isVisible = filtered.isEmpty()
        b.rvAccounts.isVisible = filtered.isNotEmpty()
    }

    private fun refreshData() {
        val ctx = context
        refreshJob?.cancel()
        refreshJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                AccountRepository.fetchUsersFromApi(ctx)
                if (_binding == null) return@launch
                allUsers = AccountRepository.users.value
                updateCountsAndSummary()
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
        super.onDestroyView()
        _binding = null
    }
}
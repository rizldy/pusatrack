package com.pusacoffee.pusatrack.ui.notifications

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
import androidx.recyclerview.widget.LinearLayoutManager
import com.pusacoffee.pusatrack.MainActivity
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.model.AppNotification
import com.pusacoffee.pusatrack.data.repository.NotificationRepository
import com.pusacoffee.pusatrack.databinding.FragmentNotificationsBinding
import com.pusacoffee.pusatrack.utils.applyPusaTheme
import com.pusacoffee.pusatrack.utils.navigateFade
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class NotificationsFragment : Fragment() {

    private var _binding: FragmentNotificationsBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: NotificationAdapter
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
        _binding = FragmentNotificationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        NotificationRepository.refresh()

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.swipeRefresh.applyPusaTheme { refreshData() }
        binding.btnMarkAllRead.setOnClickListener {
            NotificationRepository.markAllAsRead()
        }

        adapter = NotificationAdapter { item ->
            handleNotificationClick(item)
        }
        binding.rvNotifications.setHasFixedSize(true)
        binding.rvNotifications.layoutManager = LinearLayoutManager(requireContext())
        binding.rvNotifications.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                NotificationRepository.notifications.collect { list ->
                    adapter.submitList(list)
                    binding.layoutEmpty.isVisible = list.isEmpty()
                    binding.rvNotifications.isVisible = list.isNotEmpty()
                }
            }
        }
    }

    private fun handleNotificationClick(item: AppNotification) {
        NotificationRepository.markAsRead(item.id)
        val ingredientId = item.targetIngredientId
        val orderId = item.targetOrderId

        when {
            ingredientId != null -> {
                val args = Bundle().apply { putInt("ingredientId", ingredientId) }
                findNavController().navigatePush(R.id.ingredientDetailFragment, args)
            }

            orderId != null -> {
                (activity as? MainActivity)?.navigateToTab(R.id.ordersFragment)
                    ?: findNavController().navigateFade(R.id.ordersFragment)
            }

            else -> {
                (activity as? MainActivity)?.navigateToTab(R.id.inventoryFragment)
                    ?: findNavController().navigateFade(R.id.inventoryFragment)
            }
        }
    }

    private fun refreshData() {
        refreshJob?.cancel()
        refreshJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                // TODO: Replace with Retrofit API sync call when CI4 backend hosting is live
                delay(300L)
                if (_binding == null) return@launch
                NotificationRepository.refresh()
                val list = NotificationRepository.notifications.value
                adapter.submitList(list)
                binding.layoutEmpty.isVisible = list.isEmpty()
                binding.rvNotifications.isVisible = list.isNotEmpty()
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

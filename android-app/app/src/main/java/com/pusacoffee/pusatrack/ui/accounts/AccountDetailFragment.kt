package com.pusacoffee.pusatrack.ui.accounts

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.data.model.User
import com.pusacoffee.pusatrack.data.repository.AccountRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentAccountDetailBinding
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupAxisXTransition
import kotlinx.coroutines.launch

class AccountDetailFragment : Fragment() {

    private var _binding: FragmentAccountDetailBinding? = null
    private val binding get() = _binding!!

    private var targetUserId: Int = -1
    private var currentUser: User? = null
    private var isTogglingActive = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisXTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAccountDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val ctx = context ?: return
        targetUserId = arguments?.getInt("userId", -1) ?: -1
        val actingUserId = SessionManager(ctx).getUserId()

        val baseHeaderTop = binding.layoutAccountProfileHeader.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            _binding?.layoutAccountProfileHeader?.updatePadding(top = baseHeaderTop + systemBars.top)
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.btnEditAccount.setOnClickListener {
            val args = Bundle().apply { putInt("userId", targetUserId) }
            findNavController().navigatePush(R.id.editAccountFragment, args)
        }

        binding.btnResetPassword.setOnClickListener {
            val args = Bundle().apply { putInt("userId", targetUserId) }
            findNavController().navigatePush(R.id.resetPasswordFragment, args)
        }

        binding.btnToggleActive.setOnSafeClickListener {
            if (isTogglingActive) return@setOnSafeClickListener
            val user = currentUser ?: return@setOnSafeClickListener
            if (user.userId == actingUserId) return@setOnSafeClickListener

            if (user.isActive) {
                if (childFragmentManager.findFragmentByTag(DeactivateAccountDialogFragment.TAG) == null) {
                    DeactivateAccountDialogFragment.newInstance(user.fullName, user.username)
                        .show(childFragmentManager, DeactivateAccountDialogFragment.TAG)
                }
            } else {
                isTogglingActive = true
                _binding?.btnToggleActive?.isEnabled = false
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        when (val result = AccountRepository.reactivateAccount(user.userId, context)) {
                            is RepoResult.Success -> {
                                context?.let { appCtx ->
                                    Toast.makeText(
                                        appCtx,
                                        "Akun ${result.data.fullName} diaktifkan kembali.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            is RepoResult.Error -> {
                                context?.let { appCtx ->
                                    Toast.makeText(
                                        appCtx,
                                        result.message,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    } finally {
                        isTogglingActive = false
                        _binding?.btnToggleActive?.isEnabled = true
                    }
                }
            }
        }

        // L39 -> L38 flow
        childFragmentManager.setFragmentResultListener(
            DeactivateAccountDialogFragment.RESULT_KEY,
            viewLifecycleOwner
        ) { _, bundle ->
            if (bundle.getBoolean(DeactivateAccountDialogFragment.KEY_PROCEED, false)) {
                if (childFragmentManager.findFragmentByTag(VerifyPasswordDialogFragment.TAG) == null) {
                    VerifyPasswordDialogFragment()
                        .show(childFragmentManager, VerifyPasswordDialogFragment.TAG)
                }
            }
        }

        // L38 verified -> execute deactivation
        childFragmentManager.setFragmentResultListener(
            VerifyPasswordDialogFragment.RESULT_KEY,
            viewLifecycleOwner
        ) { _, bundle ->
            val verifiedPassword = bundle.getString(VerifyPasswordDialogFragment.KEY_PASSWORD).orEmpty()
            if (verifiedPassword.isNotEmpty() && !isTogglingActive) {
                isTogglingActive = true
                _binding?.btnToggleActive?.isEnabled = false
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        when (
                            val result = AccountRepository.deactivateAccount(
                                targetUserId = targetUserId,
                                actingUserId = actingUserId,
                                actingUserPassword = verifiedPassword,
                                context = context
                            )
                        ) {
                            is RepoResult.Success -> {
                                context?.let { appCtx ->
                                    Toast.makeText(
                                        appCtx,
                                        "Akun ${result.data.fullName} telah dinonaktifkan.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }

                            is RepoResult.Error -> {
                                context?.let { appCtx ->
                                    Toast.makeText(
                                        appCtx,
                                        result.message,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    } finally {
                        isTogglingActive = false
                        _binding?.btnToggleActive?.isEnabled = true
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                AccountRepository.users.collect { list ->
                    val user = list.find { it.userId == targetUserId }
                    if (user == null) {
                        if (_binding != null && isAdded) {
                            findNavController().navigateUp()
                        }
                        return@collect
                    }
                    currentUser = user
                    bindUser(user, actingUserId)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            AccountRepository.fetchUsersFromApi(ctx)
        }
    }

    private fun bindUser(user: User, actingUserId: Int) {
        val b = _binding ?: return
        val appCtx = context ?: return
        val isSelf = user.userId == actingUserId

        val words = user.fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        b.tvInitials.text = when {
            words.size >= 2 -> "${words[0][0]}${words[1][0]}".uppercase()
            words.size == 1 -> words[0].take(2).uppercase()
            else -> "KR"
        }

        b.tvFullName.text = user.fullName
        b.tvUsername.text = "@${user.username}"
        b.tvYouBadge.isVisible = isSelf
        b.tvInfoCreatedAt.text = user.createdAtLabel

        if (user.isActive) {
            b.tvStatusBadge.text = "Aktif"
            b.tvStatusBadge.setBackgroundResource(R.drawable.bg_status_safe)
            b.tvStatusBadge.setTextColor(ContextCompat.getColor(appCtx, R.color.primary_forest))
            b.tvInfoStatus.text = "Aktif · Bisa login"
        } else {
            b.tvStatusBadge.text = "Nonaktif"
            b.tvStatusBadge.setBackgroundResource(R.drawable.bg_status_out)
            b.tvStatusBadge.setTextColor(ContextCompat.getColor(appCtx, R.color.tertiary_text))
            b.tvInfoStatus.text = "Nonaktif · Diblokir login"
        }

        if (isSelf) {
            b.btnToggleActive.text = "Nonaktifkan Akun"
            b.btnToggleActive.isEnabled = false
            b.btnToggleActive.alpha = 0.45f
            b.btnToggleActive.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(appCtx, R.color.tertiary_berry)
            )
            b.tvSelfProtectNote.isVisible = true
        } else if (user.isActive) {
            b.btnToggleActive.text = "Nonaktifkan Akun"
            b.btnToggleActive.isEnabled = !isTogglingActive
            b.btnToggleActive.alpha = 1.0f
            b.btnToggleActive.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(appCtx, R.color.tertiary_berry)
            )
            b.tvSelfProtectNote.isVisible = false
        } else {
            b.btnToggleActive.text = "Aktifkan Kembali"
            b.btnToggleActive.isEnabled = !isTogglingActive
            b.btnToggleActive.alpha = 1.0f
            b.btnToggleActive.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(appCtx, R.color.primary_forest)
            )
            b.tvSelfProtectNote.isVisible = false
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
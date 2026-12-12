package com.pusacoffee.pusatrack.ui.accounts

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.data.repository.AccountRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentEditAccountBinding
import com.pusacoffee.pusatrack.utils.hideKeyboard
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupAxisYTransition
import kotlinx.coroutines.launch

class EditAccountFragment : Fragment() {

    private var _binding: FragmentEditAccountBinding? = null
    private val binding get() = _binding!!

    private var targetUserId: Int = -1
    private var isSubmitting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupAxisYTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentEditAccountBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        targetUserId = arguments?.getInt("userId", -1) ?: -1
        val user = AccountRepository.getUserById(targetUserId)
        if (user == null) {
            findNavController().navigateUp()
            return
        }

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.etFullName.setText(user.fullName)
        binding.etUsername.setText(user.username)

        binding.etFullName.doAfterTextChanged { _binding?.layoutErrorBanner?.isVisible = false }
        binding.etUsername.doAfterTextChanged { _binding?.layoutErrorBanner?.isVisible = false }

        binding.etUsername.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard()
                binding.btnSaveAccount.performClick()
                true
            } else {
                false
            }
        }

        binding.btnSaveAccount.setOnSafeClickListener {
            if (isSubmitting) return@setOnSafeClickListener
            hideKeyboard()

            val ctx = context
            val fullName = binding.etFullName.text?.toString().orEmpty()
            val username = binding.etUsername.text?.toString().orEmpty()

            isSubmitting = true
            binding.btnSaveAccount.isEnabled = false

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    when (
                        val result = AccountRepository.updateAccount(
                            userId = targetUserId,
                            fullName = fullName,
                            username = username,
                            context = ctx
                        )
                    ) {
                        is RepoResult.Success -> {
                            val appCtx = context
                            if (appCtx != null) {
                                val session = SessionManager(appCtx)
                                if (session.getUserId() == targetUserId) {
                                    session.saveSession(result.data)
                                }
                            }
                            if (_binding != null && isAdded) {
                                findNavController().navigateUp()
                            }
                        }

                        is RepoResult.Error -> {
                            _binding?.let { b ->
                                b.tvErrorMessage.text = result.message
                                b.layoutErrorBanner.isVisible = true
                            }
                        }
                    }
                } finally {
                    isSubmitting = false
                    _binding?.btnSaveAccount?.isEnabled = true
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
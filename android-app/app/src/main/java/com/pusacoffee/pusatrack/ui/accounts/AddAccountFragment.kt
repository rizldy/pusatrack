package com.pusacoffee.pusatrack.ui.accounts

import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.repository.AccountRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentAddAccountBinding
import com.pusacoffee.pusatrack.utils.hideKeyboard
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupAxisYTransition
import kotlinx.coroutines.launch

class AddAccountFragment : Fragment() {

    private var _binding: FragmentAddAccountBinding? = null
    private val binding get() = _binding!!

    private var passwordVisible = false
    private var confirmVisible = false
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
        _binding = FragmentAddAccountBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.etPassword.setOnFocusChangeListener { _, hasFocus ->
            _binding?.containerPassword?.isActivated = hasFocus
        }
        binding.etConfirmPassword.setOnFocusChangeListener { _, hasFocus ->
            _binding?.containerConfirmPassword?.isActivated = hasFocus
        }

        val hideError = { _binding?.layoutErrorBanner?.isVisible = false }
        binding.etFullName.doAfterTextChanged { hideError() }
        binding.etUsername.doAfterTextChanged { hideError() }
        binding.etPassword.doAfterTextChanged { hideError() }
        binding.etConfirmPassword.doAfterTextChanged { hideError() }

        binding.btnTogglePassword.setOnClickListener {
            passwordVisible = !passwordVisible
            applyVisibility(binding.etPassword, binding.btnTogglePassword, passwordVisible)
        }
        binding.btnToggleConfirmPassword.setOnClickListener {
            confirmVisible = !confirmVisible
            applyVisibility(binding.etConfirmPassword, binding.btnToggleConfirmPassword, confirmVisible)
        }

        binding.etConfirmPassword.setOnEditorActionListener { _, actionId, _ ->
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
            val password = binding.etPassword.text?.toString().orEmpty()
            val confirm = binding.etConfirmPassword.text?.toString().orEmpty()

            isSubmitting = true
            binding.btnSaveAccount.isEnabled = false

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    when (
                        val result = AccountRepository.createAccount(
                            fullName = fullName,
                            username = username,
                            password = password,
                            confirmPassword = confirm,
                            context = ctx
                        )
                    ) {
                        is RepoResult.Success -> {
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

    private fun applyVisibility(field: EditText, toggle: ImageButton, visible: Boolean) {
        val sel = field.selectionEnd
        field.transformationMethod = if (visible) {
            HideReturnsTransformationMethod.getInstance()
        } else {
            PasswordTransformationMethod.getInstance()
        }
        toggle.setImageResource(if (visible) R.drawable.ic_visibility else R.drawable.ic_visibility_off)
        if (sel >= 0) field.setSelection(sel)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
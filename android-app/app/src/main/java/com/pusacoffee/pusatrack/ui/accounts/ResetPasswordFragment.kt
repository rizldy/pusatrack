package com.pusacoffee.pusatrack.ui.accounts

import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.data.repository.AccountRepository
import com.pusacoffee.pusatrack.data.repository.RepoResult
import com.pusacoffee.pusatrack.databinding.FragmentResetPasswordBinding
import com.pusacoffee.pusatrack.utils.hideKeyboard
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupAxisYTransition
import kotlinx.coroutines.launch

class ResetPasswordFragment : Fragment() {

    private var _binding: FragmentResetPasswordBinding? = null
    private val binding get() = _binding!!

    private var targetUserId: Int = -1
    private var newVisible = false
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
        _binding = FragmentResetPasswordBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        targetUserId = arguments?.getInt("userId", -1) ?: -1
        val targetUser = AccountRepository.getUserById(targetUserId)
        if (targetUserId <= 0 || targetUser == null) {
            findNavController().navigateUp()
            return
        }

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.tvTargetUser.text = "${targetUser.fullName} (@${targetUser.username})"

        binding.etNewPassword.setOnFocusChangeListener { _, hasFocus ->
            _binding?.containerNewPassword?.isActivated = hasFocus
        }
        binding.etConfirmPassword.setOnFocusChangeListener { _, hasFocus ->
            _binding?.containerConfirmPassword?.isActivated = hasFocus
        }

        binding.etNewPassword.doAfterTextChanged { _binding?.layoutErrorBanner?.isVisible = false }
        binding.etConfirmPassword.doAfterTextChanged { _binding?.layoutErrorBanner?.isVisible = false }

        binding.btnToggleNewPassword.setOnClickListener {
            newVisible = !newVisible
            applyVisibility(binding.etNewPassword, binding.btnToggleNewPassword, newVisible)
        }
        binding.btnToggleConfirmPassword.setOnClickListener {
            confirmVisible = !confirmVisible
            applyVisibility(binding.etConfirmPassword, binding.btnToggleConfirmPassword, confirmVisible)
        }

        binding.etConfirmPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard()
                binding.btnProceedVerify.performClick()
                true
            } else {
                false
            }
        }

        binding.btnProceedVerify.setOnSafeClickListener {
            if (isSubmitting) return@setOnSafeClickListener
            hideKeyboard()
            val newPass = binding.etNewPassword.text?.toString().orEmpty()
            val confirmPass = binding.etConfirmPassword.text?.toString().orEmpty()
            val validationError = AccountRepository.validatePasswordPair(newPass, confirmPass)
            if (validationError != null) {
                binding.tvErrorMessage.text = validationError
                binding.layoutErrorBanner.isVisible = true
                return@setOnSafeClickListener
            }

            if (childFragmentManager.findFragmentByTag(VerifyPasswordDialogFragment.TAG) == null) {
                VerifyPasswordDialogFragment()
                    .show(childFragmentManager, VerifyPasswordDialogFragment.TAG)
            }
        }

        childFragmentManager.setFragmentResultListener(
            VerifyPasswordDialogFragment.RESULT_KEY,
            viewLifecycleOwner
        ) { _, bundle ->
            val verifiedPassword = bundle.getString(VerifyPasswordDialogFragment.KEY_PASSWORD).orEmpty()
            Log.d("ResetPasswordFragment", "Received verified password length=${verifiedPassword.length}")
            if (verifiedPassword.isNotEmpty() && !isSubmitting) {
                val ctx = context ?: return@setFragmentResultListener
                val actingUserId = SessionManager(ctx).getUserId()
                val newPass = _binding?.etNewPassword?.text?.toString().orEmpty()
                val confirmPass = _binding?.etConfirmPassword?.text?.toString().orEmpty()

                isSubmitting = true
                _binding?.btnProceedVerify?.isEnabled = false

                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        when (
                            val result = AccountRepository.resetPassword(
                                targetUserId = targetUserId,
                                newPassword = newPass,
                                confirmPassword = confirmPass,
                                actingUserId = actingUserId,
                                actingUserPassword = verifiedPassword,
                                context = ctx
                            )
                        ) {
                            is RepoResult.Success -> {
                                context?.let { appCtx ->
                                    Toast.makeText(
                                        appCtx,
                                        "Password ${targetUser.fullName} berhasil diperbarui.",
                                        Toast.LENGTH_SHORT
                                    ).show()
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
                        _binding?.btnProceedVerify?.isEnabled = true
                    }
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
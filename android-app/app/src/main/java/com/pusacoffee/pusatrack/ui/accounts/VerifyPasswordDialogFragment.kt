package com.pusacoffee.pusatrack.ui.accounts

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.lifecycleScope
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.data.api.ApiResponse
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.data.model.LoginRequest
import com.pusacoffee.pusatrack.data.repository.AccountRepository
import com.pusacoffee.pusatrack.databinding.DialogVerifyPasswordBinding
import com.pusacoffee.pusatrack.utils.MotionHelper
import com.pusacoffee.pusatrack.utils.hideKeyboard
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import kotlinx.coroutines.launch

class VerifyPasswordDialogFragment : DialogFragment() {

    private var _binding: DialogVerifyPasswordBinding? = null
    private val binding get() = _binding!!

    private var passwordVisible = false
    private var isVerifying = false

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogVerifyPasswordBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        MotionHelper.applyDialogAnimation(dialog)
        dialog?.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val width = (resources.displayMetrics.widthPixels * 0.92).toInt()
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val ctx = context ?: return
        val session = SessionManager(ctx)
        val currentUserId = session.getUserId()
        val currentUsername = session.getUsername().orEmpty().trim()
        val fullName = session.getFullName().orEmpty().ifBlank { "Karyawan" }

        binding.tvVerifySubtitle.text =
            "Masukkan password akunmu ($fullName) untuk konfirmasi keamanan."

        binding.etCurrentPassword.setOnFocusChangeListener { _, hasFocus ->
            _binding?.containerPassword?.isActivated = hasFocus
        }
        binding.etCurrentPassword.doAfterTextChanged {
            _binding?.tvVerifyError?.isVisible = false
        }

        binding.btnTogglePassword.setOnClickListener {
            passwordVisible = !passwordVisible
            val sel = binding.etCurrentPassword.selectionEnd
            binding.etCurrentPassword.transformationMethod = if (passwordVisible) {
                HideReturnsTransformationMethod.getInstance()
            } else {
                PasswordTransformationMethod.getInstance()
            }
            binding.btnTogglePassword.setImageResource(
                if (passwordVisible) R.drawable.ic_visibility else R.drawable.ic_visibility_off
            )
            if (sel >= 0) binding.etCurrentPassword.setSelection(sel)
        }

        binding.btnCancelVerify.setOnClickListener {
            if (!isVerifying) dismiss()
        }

        binding.etCurrentPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard()
                binding.btnConfirmVerify.performClick()
                true
            } else {
                false
            }
        }

        binding.btnConfirmVerify.setOnSafeClickListener {
            if (isVerifying) return@setOnSafeClickListener
            hideKeyboard()

            val entered = binding.etCurrentPassword.text?.toString().orEmpty()
            if (entered.isEmpty()) {
                _binding?.tvVerifyError?.text = "Masukkan password akun aktif terlebih dahulu."
                _binding?.tvVerifyError?.isVisible = true
                return@setOnSafeClickListener
            }

            if (AccountRepository.hasCachedPassword(currentUserId)) {
                if (AccountRepository.verifyCurrentUserPassword(currentUserId, entered)) {
                    submitVerifiedPassword(entered)
                } else {
                    _binding?.tvVerifyError?.text = "Password tidak sesuai. Periksa kembali dan coba lagi."
                    _binding?.tvVerifyError?.isVisible = true
                }
                return@setOnSafeClickListener
            }

            if (currentUsername.isEmpty()) {
                _binding?.tvVerifyError?.text = "Sesi akun tidak ditemukan. Silakan login ulang."
                _binding?.tvVerifyError?.isVisible = true
                return@setOnSafeClickListener
            }

            verifyPasswordViaApi(ctx, currentUsername, entered)
        }
    }

    private fun verifyPasswordViaApi(
        ctx: android.content.Context,
        username: String,
        password: String
    ) {
        val apiService = RetrofitClient.getApiService(ctx)
        isVerifying = true
        setLoadingState(true)

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = apiService.login(
                    LoginRequest(
                        username = username,
                        password = password
                    )
                )
                val body = response.body()
                if (response.isSuccessful && body?.isSuccess == true && body.data != null) {
                    val verifiedUser = body.data.toUser()
                    AccountRepository.cacheAuthenticatedUser(verifiedUser, password = password)
                    submitVerifiedPassword(password)
                } else {
                    val msg = ApiResponse.parseError(
                        code = response.code(),
                        bodyMessage = body?.message,
                        rawErrorBody = response.errorBody()?.string(),
                        fallback = "Password tidak sesuai. Periksa kembali dan coba lagi.",
                        genericAuthMessage = true
                    )
                    _binding?.tvVerifyError?.text = if (response.code() in listOf(400, 401, 403, 404, 422)) {
                        "Password tidak sesuai. Periksa kembali dan coba lagi."
                    } else {
                        msg
                    }
                    _binding?.tvVerifyError?.isVisible = true
                }
            } catch (_: Exception) {
                _binding?.tvVerifyError?.text = AccountRepository.GENERIC_NETWORK_ERROR
                _binding?.tvVerifyError?.isVisible = true
            } finally {
                isVerifying = false
                setLoadingState(false)
            }
        }
    }

    private fun submitVerifiedPassword(password: String) {
        val result = Bundle().apply { putString(KEY_PASSWORD, password) }
        setFragmentResult(RESULT_KEY, result)
        dismiss()
    }

    private fun setLoadingState(loading: Boolean) {
        _binding?.btnConfirmVerify?.isEnabled = !loading
        _binding?.btnCancelVerify?.isEnabled = !loading
        _binding?.etCurrentPassword?.isEnabled = !loading
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "VerifyPasswordDialogFragment"
        const val RESULT_KEY = "verify_password_result"
        const val KEY_PASSWORD = "verified_password"
    }
}
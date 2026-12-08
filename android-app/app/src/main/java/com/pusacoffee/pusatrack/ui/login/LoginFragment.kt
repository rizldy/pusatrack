package com.pusacoffee.pusatrack.ui.login

import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.pusacoffee.pusatrack.R
import com.pusacoffee.pusatrack.databinding.FragmentLoginBinding
import com.pusacoffee.pusatrack.utils.MotionHelper
import com.pusacoffee.pusatrack.utils.hideKeyboard
import com.pusacoffee.pusatrack.utils.navigateFade
import com.pusacoffee.pusatrack.utils.navigatePush
import com.pusacoffee.pusatrack.utils.performLightHaptic
import com.pusacoffee.pusatrack.utils.setOnSafeClickListener
import com.pusacoffee.pusatrack.utils.setupTabTransition
import kotlinx.coroutines.launch

class LoginFragment : Fragment() {

    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!

    private val viewModel: LoginViewModel by viewModels()
    private var isPasswordVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupTabTransition()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupEdgeToEdgeInsets()
        setupInputs()
        prefillLastUsername()
        setupActions()
        observeUiState()
    }

    private fun prefillLastUsername() {
        if (binding.etUsername.text.isNullOrBlank()) {
            val lastUsername = viewModel.getLastUsername()
            if (!lastUsername.isNullOrBlank()) {
                binding.etUsername.setText(lastUsername)
                binding.etUsername.setSelection(lastUsername.length)
            }
        }
    }

    private fun setupEdgeToEdgeInsets() {
        val baseHeaderTop = binding.layoutLoginBrandHeader.paddingTop
        val baseFooterBottom = binding.layoutLoginFooter.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

            binding.layoutLoginBrandHeader.updatePadding(top = baseHeaderTop + systemBars.top)
            binding.layoutLoginFooter.updatePadding(bottom = baseFooterBottom + systemBars.bottom)
            binding.scrollLogin.updatePadding(bottom = ime.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun setupInputs() {
        binding.etUsername.setOnFocusChangeListener { _, hasFocus ->
            binding.containerUsername.isActivated = hasFocus
            val tint = if (hasFocus) R.color.primary_forest else R.color.icon_secondary
            binding.ivUsernameIcon.setColorFilter(ContextCompat.getColor(requireContext(), tint))
        }

        binding.etPassword.setOnFocusChangeListener { _, hasFocus ->
            binding.containerPassword.isActivated = hasFocus
            val tint = if (hasFocus) R.color.primary_forest else R.color.icon_secondary
            binding.ivPasswordIcon.setColorFilter(ContextCompat.getColor(requireContext(), tint))
        }

        binding.etUsername.doAfterTextChanged { viewModel.clearError() }
        binding.etPassword.doAfterTextChanged { viewModel.clearError() }

        binding.btnTogglePassword.setOnClickListener {
            togglePasswordVisibility()
        }

        binding.etUsername.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_NEXT) {
                binding.etPassword.requestFocus()
                true
            } else {
                false
            }
        }

        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard()
                attemptLogin()
                true
            } else {
                false
            }
        }
    }

    private fun togglePasswordVisibility() {
        isPasswordVisible = !isPasswordVisible
        val selection = binding.etPassword.selectionEnd
        binding.etPassword.transformationMethod = if (isPasswordVisible) {
            HideReturnsTransformationMethod.getInstance()
        } else {
            PasswordTransformationMethod.getInstance()
        }
        binding.btnTogglePassword.setImageResource(
            if (isPasswordVisible) R.drawable.ic_visibility else R.drawable.ic_visibility_off
        )
        if (selection >= 0) {
            binding.etPassword.setSelection(selection)
        }
    }

    private fun setupActions() {
        MotionHelper.attachPressScale(binding.btnLogin)
        binding.btnLogin.setOnSafeClickListener {
            it.performLightHaptic()
            hideKeyboard()
            attemptLogin()
        }
    }

    private fun attemptLogin() {
        val username = binding.etUsername.text?.toString().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()
        viewModel.login(username, password)
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    when (state) {
                        is LoginUiState.Idle -> {
                            setLoading(false)
                            binding.layoutErrorBanner.isVisible = false
                        }

                        is LoginUiState.Loading -> {
                            setLoading(true)
                            binding.layoutErrorBanner.isVisible = false
                        }

                        is LoginUiState.Error -> {
                            setLoading(false)
                            binding.tvErrorMessage.text = state.message
                            binding.layoutErrorBanner.isVisible = true
                        }

                        is LoginUiState.Success -> {
                            setLoading(false)
                            viewModel.consumeSuccessState()
                            navigateAfterLogin()
                        }
                    }
                }
            }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        binding.btnLogin.isEnabled = !isLoading
        binding.etUsername.isEnabled = !isLoading
        binding.etPassword.isEnabled = !isLoading
        binding.btnTogglePassword.isEnabled = !isLoading
        binding.progressLogin.isVisible = isLoading
        binding.btnLogin.setText(
            if (isLoading) R.string.login_button_loading else R.string.login_button
        )
    }

    private fun navigateAfterLogin() {
        val navController = findNavController()
        val shouldOpenNotifications = viewModel.consumePendingOpenNotifications()

        navController.navigateFade(
            destinationId = R.id.homeFragment,
            popUpToId = R.id.loginFragment,
            inclusive = true
        )

        if (shouldOpenNotifications && navController.currentDestination?.id == R.id.homeFragment) {
            navController.navigatePush(R.id.notificationsFragment)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

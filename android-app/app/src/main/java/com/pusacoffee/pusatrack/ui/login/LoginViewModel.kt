package com.pusacoffee.pusatrack.ui.login

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pusacoffee.pusatrack.data.model.User
import com.pusacoffee.pusatrack.data.repository.AccountRepository
import com.pusacoffee.pusatrack.data.repository.AuthRepository
import com.pusacoffee.pusatrack.data.repository.AuthResult
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class LoginUiState {
    data object Idle : LoginUiState()
    data object Loading : LoginUiState()
    data class Success(val user: User) : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}

class LoginViewModel(application: Application) : AndroidViewModel(application) {

    private val authRepository = AuthRepository(application)

    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Idle)
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun getLastUsername(): String? = authRepository.getLastUsername()

    fun consumePendingOpenNotifications(): Boolean =
        authRepository.consumePendingOpenNotifications()

    fun login(username: String, password: String) {
        if (_uiState.value is LoginUiState.Loading) return

        val cleanUsername = username.trim()
        if (cleanUsername.isEmpty() || password.isEmpty()) {
            _uiState.value = LoginUiState.Error("Username dan password wajib diisi.")
            return
        }

        viewModelScope.launch {
            _uiState.value = LoginUiState.Loading
            when (val result = authRepository.login(cleanUsername, password)) {
                is AuthResult.Success -> _uiState.value = LoginUiState.Success(result.user)
                is AuthResult.Error -> _uiState.value = LoginUiState.Error(sanitizeLoginError(result.message))
            }
        }
    }

    private fun sanitizeLoginError(rawMessage: String): String {
        val msg = rawMessage.trim()
        val lower = msg.lowercase()

        if (
            msg.isEmpty() ||
            lower.contains("http") ||
            lower.contains("sql") ||
            lower.contains("exception") ||
            lower.contains("trace") ||
            lower.contains("codeigniter") ||
            lower.contains("192.168.") ||
            lower.contains(":8080") ||
            lower.contains("unable to resolve host") ||
            lower.contains("failed to connect") ||
            lower.contains("socket") ||
            lower.contains("timeout")
        ) {
            return if (
                lower.contains("unable to resolve host") ||
                lower.contains("failed to connect") ||
                lower.contains("socket") ||
                lower.contains("timeout") ||
                lower.contains("jaringan") ||
                lower.contains("koneksi") ||
                lower.contains("server")
            ) {
                AccountRepository.GENERIC_NETWORK_ERROR
            } else {
                AccountRepository.GENERIC_LOGIN_ERROR
            }
        }

        if (
            lower.contains("nonaktif") ||
            lower.contains("inactive") ||
            lower.contains("diblokir") ||
            lower.contains("tidak ditemukan") ||
            lower.contains("not found") ||
            lower.contains("password salah") ||
            lower.contains("username salah") ||
            lower.contains("invalid") ||
            lower.contains("unauthorized")
        ) {
            return AccountRepository.GENERIC_LOGIN_ERROR
        }

        return if (msg.length <= 120) msg else AccountRepository.GENERIC_LOGIN_ERROR
    }

    fun consumeSuccessState() {
        if (_uiState.value is LoginUiState.Success) {
            _uiState.value = LoginUiState.Idle
        }
    }

    fun clearError() {
        if (_uiState.value is LoginUiState.Error) {
            _uiState.value = LoginUiState.Idle
        }
    }
}
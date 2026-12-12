package com.pusacoffee.pusatrack.data.repository

import android.content.Context
import android.util.Log
import com.pusacoffee.pusatrack.data.api.ApiResponse
import com.pusacoffee.pusatrack.data.api.RetrofitClient
import com.pusacoffee.pusatrack.data.model.CreateUserRequest
import com.pusacoffee.pusatrack.data.model.UpdateUserRequest
import com.pusacoffee.pusatrack.data.model.User
import com.pusacoffee.pusatrack.utils.DateFormatter
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for employee accounts & credentials (M1 Login & M12 Account Management L33-L39).
 */
object AccountRepository {

    private const val TAG = "AccountRepository"
    const val GENERIC_LOGIN_ERROR = "Username atau password salah."
    const val GENERIC_NETWORK_ERROR = "Tidak dapat terhubung ke server. Periksa koneksi Anda lalu coba lagi."

    private data class StoredAccount(
        val user: User,
        val password: String = ""
    )

    private val USERNAME_REGEX = Regex("^[a-z0-9_]+$")
    const val MIN_PASSWORD_LENGTH = 6

    private val accountsStore = mutableListOf<StoredAccount>()
    private val _users = MutableStateFlow<List<User>>(emptyList())
    val users: StateFlow<List<User>> = _users.asStateFlow()

    private var nextUserId = 1

    init {
        seedInitialAccounts()
    }

    fun formatLoginFailure(
        code: Int? = null,
        bodyMessage: String? = null,
        rawErrorBody: String? = null,
        throwable: Throwable? = null
    ): String {
        if (throwable is IOException || code == null) {
            return GENERIC_NETWORK_ERROR
        }
        return ApiResponse.parseError(
            code = code,
            bodyMessage = bodyMessage,
            rawErrorBody = rawErrorBody,
            fallback = GENERIC_LOGIN_ERROR,
            genericAuthMessage = true
        )
    }

    fun getAllUsers(): List<User> = _users.value

    fun getUserById(userId: Int): User? = _users.value.find { it.userId == userId }

    fun hasCachedPassword(userId: Int): Boolean =
        accountsStore.any { it.user.userId == userId && it.password.isNotEmpty() }

    private fun resolveApiService(context: Context? = null) =
        RetrofitClient.getInstance() ?: context?.let { RetrofitClient.getApiService(it) }

    private fun upsertLocalUser(user: User, password: String? = null) {
        val idx = accountsStore.indexOfFirst { it.user.userId == user.userId }
        if (idx >= 0) {
            val prev = accountsStore[idx]
            accountsStore[idx] = StoredAccount(
                user = user,
                password = password ?: prev.password
            )
        } else {
            accountsStore.add(StoredAccount(user = user, password = password.orEmpty()))
        }
        if (user.userId >= nextUserId) {
            nextUserId = user.userId + 1
        }
        publishUsers()
    }

    fun cacheAuthenticatedUser(user: User, password: String = "") {
        val normalized = user.copy(
            createdAtLabel = user.createdAtLabel.ifBlank { DateFormatter.formatDate() }
        )
        upsertLocalUser(normalized, password = password.ifEmpty { null })
    }

    suspend fun fetchUsersFromApi(context: Context? = null): RepoResult<List<User>> {
        val apiService = resolveApiService(context)
            ?: return RepoResult.Error("Koneksi API belum siap.")
        return try {
            val response = apiService.getUsers()
            val body = response.body()
            Log.d(
                TAG,
                "fetchUsersFromApi -> code=${response.code()} status=${body?.status} success=${body?.isSuccess} count=${body?.data?.size}"
            )
            if (response.isSuccessful && body?.isSuccess == true && body.data != null) {
                val existingPasswords = accountsStore.associate { it.user.userId to it.password }
                val existingLabels = accountsStore.associate { it.user.userId to it.user.createdAtLabel }
                accountsStore.clear()
                body.data.forEach { remoteUser ->
                    val normalized = remoteUser.copy(
                        createdAtLabel = remoteUser.createdAtLabel.ifBlank {
                            existingLabels[remoteUser.userId]?.ifBlank { null } ?: DateFormatter.formatDate()
                        }
                    )
                    accountsStore.add(
                        StoredAccount(
                            user = normalized,
                            password = existingPasswords[normalized.userId].orEmpty()
                        )
                    )
                    if (normalized.userId >= nextUserId) {
                        nextUserId = normalized.userId + 1
                    }
                }
                publishUsers()
                RepoResult.Success(_users.value)
            } else {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memuat daftar akun"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchUsersFromApi error: ${e.localizedMessage}", e)
            RepoResult.Error(GENERIC_NETWORK_ERROR)
        }
    }

    fun authenticate(username: String, password: String): User? {
        val cleanUsername = username.trim()
        val matched = accountsStore.find {
            it.user.username.equals(cleanUsername, ignoreCase = true)
        } ?: return null

        if (!matched.user.isActive || matched.password != password) {
            return null
        }
        return matched.user
    }

    fun verifyCurrentUserPassword(currentUserId: Int, password: String): Boolean {
        if (password.isEmpty()) return false
        val matched = accountsStore.find { it.user.userId == currentUserId } ?: return false
        return matched.user.isActive && matched.password == password
    }

    suspend fun createAccount(
        fullName: String,
        username: String,
        password: String,
        confirmPassword: String,
        context: Context? = null
    ): RepoResult<User> {
        val cleanName = fullName.trim()
        val cleanUsername = username.trim()

        if (cleanName.isEmpty()) {
            return RepoResult.Error("Nama lengkap wajib diisi.")
        }
        val usernameError = validateUsername(cleanUsername, excludeUserId = null)
        if (usernameError != null) return RepoResult.Error(usernameError)

        val passwordError = validatePasswordPair(password, confirmPassword)
        if (passwordError != null) return RepoResult.Error(passwordError)

        val apiService = resolveApiService(context)
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.createUser(
                CreateUserRequest(
                    fullName = cleanName,
                    username = cleanUsername,
                    password = password,
                    isActive = 1
                )
            )
            val body = response.body()
            Log.d(
                TAG,
                "createAccount -> code=${response.code()} status=${body?.status} success=${body?.isSuccess} data=${body?.data}"
            )
            if (response.isSuccessful && body?.isSuccess == true) {
                if (body.data != null) {
                    val created = body.data.copy(
                        createdAtLabel = body.data.createdAtLabel.ifBlank { DateFormatter.formatDate() }
                    )
                    upsertLocalUser(created, password = password)
                    RepoResult.Success(created)
                } else {
                    fetchUsersFromApi(context)
                    val synced = _users.value.find {
                        it.username.equals(cleanUsername, ignoreCase = true)
                    } ?: User(
                        userId = nextUserId++,
                        username = cleanUsername,
                        fullName = cleanName,
                        isActive = true,
                        createdAtLabel = DateFormatter.formatDate()
                    )
                    upsertLocalUser(synced, password = password)
                    RepoResult.Success(synced)
                }
            } else {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal menambahkan akun baru"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "createAccount error: ${e.localizedMessage}", e)
            RepoResult.Error(GENERIC_NETWORK_ERROR)
        }
    }

    suspend fun updateAccount(
        userId: Int,
        fullName: String,
        username: String,
        context: Context? = null
    ): RepoResult<User> {
        val cleanName = fullName.trim()
        val cleanUsername = username.trim()

        if (cleanName.isEmpty()) {
            return RepoResult.Error("Nama lengkap wajib diisi.")
        }
        val usernameError = validateUsername(cleanUsername, excludeUserId = userId)
        if (usernameError != null) return RepoResult.Error(usernameError)

        val apiService = resolveApiService(context)
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.updateUser(
                id = userId,
                request = UpdateUserRequest(
                    fullName = cleanName,
                    username = cleanUsername
                )
            )
            val body = response.body()
            if (response.isSuccessful && body?.isSuccess == true) {
                val existing = getUserById(userId)
                val updated = body.data?.copy(
                    createdAtLabel = body.data.createdAtLabel.ifBlank {
                        existing?.createdAtLabel ?: DateFormatter.formatDate()
                    }
                ) ?: existing?.copy(
                    fullName = cleanName,
                    username = cleanUsername
                ) ?: User(
                    userId = userId,
                    username = cleanUsername,
                    fullName = cleanName,
                    isActive = true,
                    createdAtLabel = DateFormatter.formatDate()
                )
                upsertLocalUser(updated)
                fetchUsersFromApi(context)
                RepoResult.Success(updated)
            } else {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal memperbarui data akun"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "updateAccount error: ${e.localizedMessage}", e)
            RepoResult.Error(GENERIC_NETWORK_ERROR)
        }
    }

    suspend fun resetPassword(
        targetUserId: Int,
        newPassword: String,
        confirmPassword: String,
        actingUserId: Int,
        actingUserPassword: String,
        context: Context? = null
    ): RepoResult<User> {
        val passwordError = validatePasswordPair(newPassword, confirmPassword)
        if (passwordError != null) return RepoResult.Error(passwordError)

        if (hasCachedPassword(actingUserId) &&
            !verifyCurrentUserPassword(actingUserId, actingUserPassword)
        ) {
            return RepoResult.Error("Password verifikasi akun aktif tidak sesuai.")
        }

        val apiService = resolveApiService(context)
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.updateUser(
                id = targetUserId,
                request = UpdateUserRequest(password = newPassword)
            )
            val body = response.body()
            Log.d(
                TAG,
                "resetPassword -> code=${response.code()} status=${body?.status} success=${body?.isSuccess} msg=${body?.message}"
            )
            if (response.isSuccessful && body?.isSuccess == true) {
                val existing = getUserById(targetUserId)
                val updated = body.data?.copy(
                    createdAtLabel = body.data.createdAtLabel.ifBlank {
                        existing?.createdAtLabel ?: DateFormatter.formatDate()
                    }
                ) ?: existing?.copy(
                    createdAtLabel = existing.createdAtLabel.ifBlank { DateFormatter.formatDate() }
                ) ?: User(
                    userId = targetUserId,
                    username = "",
                    fullName = "",
                    isActive = true,
                    createdAtLabel = DateFormatter.formatDate()
                )
                upsertLocalUser(updated, password = newPassword)
                RepoResult.Success(updated)
            } else {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal mereset password akun"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "resetPassword error: ${e.localizedMessage}", e)
            RepoResult.Error(GENERIC_NETWORK_ERROR)
        }
    }

    suspend fun deactivateAccount(
        targetUserId: Int,
        actingUserId: Int,
        actingUserPassword: String,
        context: Context? = null
    ): RepoResult<User> {
        if (targetUserId == actingUserId) {
            return RepoResult.Error("Tidak bisa menonaktifkan akun yang sedang dipakai.")
        }

        if (hasCachedPassword(actingUserId) &&
            !verifyCurrentUserPassword(actingUserId, actingUserPassword)
        ) {
            return RepoResult.Error("Password verifikasi akun aktif tidak sesuai.")
        }

        val apiService = resolveApiService(context)
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.updateUser(
                id = targetUserId,
                request = UpdateUserRequest(isActive = 0)
            )
            val body = response.body()
            Log.d(
                TAG,
                "deactivateAccount -> code=${response.code()} status=${body?.status} success=${body?.isSuccess} msg=${body?.message}"
            )
            if (response.isSuccessful && body?.isSuccess == true) {
                val existing = getUserById(targetUserId)
                val updated = (body.data ?: existing)?.copy(
                    isActive = false,
                    createdAtLabel = (body.data?.createdAtLabel ?: existing?.createdAtLabel)
                        .orEmpty()
                        .ifBlank { DateFormatter.formatDate() }
                ) ?: User(
                    userId = targetUserId,
                    username = "",
                    fullName = "",
                    isActive = false,
                    createdAtLabel = DateFormatter.formatDate()
                )
                upsertLocalUser(updated)
                fetchUsersFromApi(context)
                RepoResult.Success(updated)
            } else {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal menonaktifkan akun"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "deactivateAccount error: ${e.localizedMessage}", e)
            RepoResult.Error(GENERIC_NETWORK_ERROR)
        }
    }

    suspend fun reactivateAccount(
        targetUserId: Int,
        context: Context? = null
    ): RepoResult<User> {
        val apiService = resolveApiService(context)
            ?: return RepoResult.Error("Koneksi API belum siap.")

        return try {
            val response = apiService.updateUser(
                id = targetUserId,
                request = UpdateUserRequest(isActive = 1)
            )
            val body = response.body()
            Log.d(
                TAG,
                "reactivateAccount -> code=${response.code()} status=${body?.status} success=${body?.isSuccess} msg=${body?.message}"
            )
            if (response.isSuccessful && body?.isSuccess == true) {
                val existing = getUserById(targetUserId)
                val updated = (body.data ?: existing)?.copy(
                    isActive = true,
                    createdAtLabel = (body.data?.createdAtLabel ?: existing?.createdAtLabel)
                        .orEmpty()
                        .ifBlank { DateFormatter.formatDate() }
                ) ?: User(
                    userId = targetUserId,
                    username = "",
                    fullName = "",
                    isActive = true,
                    createdAtLabel = DateFormatter.formatDate()
                )
                upsertLocalUser(updated)
                fetchUsersFromApi(context)
                RepoResult.Success(updated)
            } else {
                val msg = ApiResponse.parseError(
                    code = response.code(),
                    bodyMessage = body?.message,
                    rawErrorBody = response.errorBody()?.string(),
                    fallback = "Gagal mengaktifkan kembali akun"
                )
                RepoResult.Error(msg)
            }
        } catch (e: Exception) {
            Log.e(TAG, "reactivateAccount error: ${e.localizedMessage}", e)
            RepoResult.Error(GENERIC_NETWORK_ERROR)
        }
    }

    fun validateUsername(username: String, excludeUserId: Int?): String? {
        if (username.isEmpty()) {
            return "Username wajib diisi."
        }
        if (username.contains(" ")) {
            return "Username tidak boleh mengandung spasi."
        }
        if (!USERNAME_REGEX.matches(username)) {
            return "Username hanya boleh huruf kecil, angka, atau garis bawah (_)."
        }
        val duplicate = accountsStore.any {
            it.user.userId != excludeUserId &&
                    it.user.username.equals(username, ignoreCase = true)
        }
        if (duplicate) {
            return "Username \"$username\" sudah digunakan oleh karyawan lain."
        }
        return null
    }

    fun validatePasswordPair(password: String, confirmPassword: String): String? {
        if (password.length < MIN_PASSWORD_LENGTH) {
            return "Password minimal $MIN_PASSWORD_LENGTH karakter."
        }
        if (password != confirmPassword) {
            return "Konfirmasi password tidak cocok."
        }
        return null
    }

    fun resetForTesting() {
        seedInitialAccounts()
    }

    private fun seedInitialAccounts() {
        accountsStore.clear()
        nextUserId = 1
        publishUsers()
    }

    private fun publishUsers() {
        _users.value = accountsStore.map { it.user }
        Log.d(TAG, "publishUsers count=${_users.value.size}")
    }
}
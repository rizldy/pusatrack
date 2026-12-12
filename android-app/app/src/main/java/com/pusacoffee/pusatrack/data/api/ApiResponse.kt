package com.pusacoffee.pusatrack.data.api

import com.google.gson.annotations.SerializedName

data class ApiResponse<T>(
    @SerializedName("status")
    val status: String = "",
    @SerializedName("message")
    val message: String? = null,
    @SerializedName("data")
    val data: T? = null,
    @SerializedName("meta")
    val meta: ApiMeta? = null,
    @SerializedName("errors")
    val errors: Map<String, String>? = null
) {
    val isSuccess: Boolean
        get() = status.equals("success", ignoreCase = true)

    companion object {
        fun parseError(
            code: Int,
            bodyMessage: String?,
            rawErrorBody: String?,
            fallback: String = "Terjadi kesalahan",
            genericAuthMessage: Boolean = false
        ): String {
            if (genericAuthMessage && code in listOf(400, 401, 403, 404, 422)) {
                return "Username atau password salah."
            }

            val candidate = bodyMessage?.trim().takeUnless { it.isNullOrEmpty() }
                ?: rawErrorBody?.trim().orEmpty()

            val looksLikeRawCode = candidate.isEmpty() ||
                    candidate.startsWith("<") ||
                    (candidate.startsWith("{") && candidate.contains("\"trace\"", ignoreCase = true)) ||
                    candidate.contains("<html>", ignoreCase = true) ||
                    candidate.contains("<!doctype", ignoreCase = true) ||
                    candidate.contains("SQLSTATE", ignoreCase = true) ||
                    candidate.contains("Cannot delete or update a parent row", ignoreCase = true) ||
                    candidate.contains("a foreign key constraint fails", ignoreCase = true) ||
                    candidate.contains("CodeIgniter\\", ignoreCase = true) ||
                    candidate.contains("Exception", ignoreCase = true) ||
                    candidate.contains("http://", ignoreCase = true) ||
                    candidate.contains("https://", ignoreCase = true)

            if (looksLikeRawCode) {
                return when (code) {
                    400, 409, 422 -> if (genericAuthMessage) {
                        "Username atau password salah."
                    } else {
                        "Data tidak dapat dihapus karena masih digunakan pada data lain."
                    }
                    401 -> if (genericAuthMessage) {
                        "Username atau password salah."
                    } else {
                        "Sesi berakhir. Silakan login ulang."
                    }
                    403 -> if (genericAuthMessage) {
                        "Username atau password salah."
                    } else {
                        "Anda tidak memiliki izin untuk melakukan aksi ini."
                    }
                    404 -> if (genericAuthMessage) {
                        "Username atau password salah."
                    } else {
                        "Data tidak ditemukan."
                    }
                    429 -> "Terlalu banyak percobaan. Silakan tunggu beberapa saat."
                    else -> "$fallback (Kode $code)"
                }
            }

            return if (candidate.length <= 160) candidate else "$fallback (Kode $code)"
        }
    }
}

data class ApiMeta(
    @SerializedName("page")
    val page: Int? = null,
    @SerializedName("per_page")
    val perPage: Int? = null,
    @SerializedName("total")
    val total: Int? = null
)
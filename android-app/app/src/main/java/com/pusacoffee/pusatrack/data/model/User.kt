package com.pusacoffee.pusatrack.data.model

import com.google.gson.annotations.SerializedName

data class User(
    @SerializedName("user_id")
    val userId: Int,
    @SerializedName("username")
    val username: String,
    @SerializedName("full_name")
    val fullName: String,
    @SerializedName("is_active")
    val isActive: Boolean = true,
    @SerializedName("created_at")
    val createdAtLabel: String = "1 Nov 2026"
)

data class LoginRequest(
    @SerializedName("username")
    val username: String,
    @SerializedName("password")
    val password: String
)

data class LoginResponseData(
    @SerializedName("user_id")
    val userId: Int,
    @SerializedName("username")
    val username: String,
    @SerializedName("full_name")
    val fullName: String,
    @SerializedName("is_active")
    val isActive: Int = 1,
    @SerializedName("token")
    val token: String
) {
    fun toUser(): User {
        return User(
            userId = userId,
            username = username,
            fullName = fullName,
            isActive = isActive == 1
        )
    }
}

data class CreateUserRequest(
    @SerializedName("full_name")
    val fullName: String,
    @SerializedName("username")
    val username: String,
    @SerializedName("password")
    val password: String,
    @SerializedName("is_active")
    val isActive: Int = 1
)

data class UpdateUserRequest(
    @SerializedName("full_name")
    val fullName: String? = null,
    @SerializedName("username")
    val username: String? = null,
    @SerializedName("password")
    val password: String? = null,
    @SerializedName("is_active")
    val isActive: Int? = null
)
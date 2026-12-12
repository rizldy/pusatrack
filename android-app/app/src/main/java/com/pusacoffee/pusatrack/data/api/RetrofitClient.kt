package com.pusacoffee.pusatrack.data.api

import android.content.Context
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.pusacoffee.pusatrack.BuildConfig
import com.pusacoffee.pusatrack.data.local.SessionManager
import com.pusacoffee.pusatrack.data.model.Ingredient
import com.pusacoffee.pusatrack.data.model.User
import java.lang.reflect.Type
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {

    @Volatile
    private var apiServiceInstance: ApiService? = null

    fun getApiService(context: Context): ApiService {
        return apiServiceInstance ?: synchronized(this) {
            apiServiceInstance ?: buildRetrofit(context.applicationContext)
                .create(ApiService::class.java)
                .also { apiServiceInstance = it }
        }
    }

    fun getInstance(): ApiService? = apiServiceInstance

    private fun buildRetrofit(context: Context): Retrofit {
        val sessionManager = SessionManager(context)
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(sessionManager))
            .addInterceptor(loggingInterceptor)
            .retryOnConnectionFailure(true)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        val gson = GsonBuilder()
            .serializeNulls()
            .registerTypeAdapter(
                Ingredient::class.java,
                IngredientJsonDeserializer()
            )
            .registerTypeAdapter(
                User::class.java,
                UserJsonDeserializer()
            )
            .create()

        return Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
    }

    private class UserJsonDeserializer : JsonDeserializer<User> {
        override fun deserialize(
            json: JsonElement,
            typeOfT: Type,
            context: JsonDeserializationContext
        ): User {
            val obj = if (json.isJsonObject) json.asJsonObject else null
            if (obj == null) {
                return User(
                    userId = 0,
                    username = "",
                    fullName = "",
                    isActive = true,
                    createdAtLabel = ""
                )
            }

            val userId = parseInt(obj.get("user_id") ?: obj.get("id"))
            val username = parseString(obj.get("username"))
            val fullName = parseString(obj.get("full_name") ?: obj.get("name"))
            val isActive = parseBooleanActive(obj.get("is_active") ?: obj.get("active"))
            val createdAt = parseString(obj.get("created_at") ?: obj.get("createdAtLabel"))

            return User(
                userId = userId,
                username = username,
                fullName = fullName,
                isActive = isActive,
                createdAtLabel = createdAt
            )
        }

        private fun parseInt(element: JsonElement?): Int {
            if (element == null || element.isJsonNull) return 0
            return try {
                when {
                    element.isJsonPrimitive && element.asJsonPrimitive.isNumber ->
                        element.asJsonPrimitive.asInt
                    element.isJsonPrimitive && element.asJsonPrimitive.isString ->
                        element.asJsonPrimitive.asString.trim().toIntOrNull() ?: 0
                    else -> 0
                }
            } catch (_: Exception) {
                0
            }
        }

        private fun parseString(element: JsonElement?): String {
            if (element == null || element.isJsonNull) return ""
            return try {
                if (element.isJsonPrimitive) element.asJsonPrimitive.asString.trim() else ""
            } catch (_: Exception) {
                ""
            }
        }

        private fun parseBooleanActive(element: JsonElement?): Boolean {
            if (element == null || element.isJsonNull) return true
            return try {
                when {
                    element.isJsonPrimitive && element.asJsonPrimitive.isBoolean ->
                        element.asJsonPrimitive.asBoolean
                    element.isJsonPrimitive && element.asJsonPrimitive.isNumber ->
                        element.asJsonPrimitive.asInt != 0
                    element.isJsonPrimitive && element.asJsonPrimitive.isString -> {
                        val raw = element.asJsonPrimitive.asString.trim().lowercase()
                        raw == "1" || raw == "true" || raw == "active" || raw == "aktif"
                    }
                    else -> true
                }
            } catch (_: Exception) {
                true
            }
        }
    }
}
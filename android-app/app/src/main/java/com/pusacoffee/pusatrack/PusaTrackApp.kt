package com.pusacoffee.pusatrack

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class PusaTrackApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // Lock Light Mode globally so Warm Boutique Coffee stays consistent even when system Dark Mode is enabled
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        com.pusacoffee.pusatrack.data.api.RetrofitClient.getApiService(this)
    }
}

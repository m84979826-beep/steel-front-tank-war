package com.example

import android.app.Application
import com.example.ads.RewardedAdManager

class SteelFrontApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        RewardedAdManager.initialize(this)
    }
}

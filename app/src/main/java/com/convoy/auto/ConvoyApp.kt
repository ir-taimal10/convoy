package com.convoy.auto

import android.app.Application
import com.convoy.auto.network.ConvoyRealtimeHub
import com.convoy.auto.ptt.PttAudioManager

class ConvoyApp : Application() {

    companion object {
        lateinit var instance: ConvoyApp
            private set
    }

    lateinit var hub: ConvoyRealtimeHub
        private set

    lateinit var audioManager: PttAudioManager
        private set

    lateinit var tileManager: com.convoy.auto.map.TileManager
        private set

    lateinit var locationTracker: com.convoy.auto.map.LocationTracker
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        // 0. Initialize Structured Diagnostics Logger & Car Connection Monitor
        com.convoy.auto.diagnostic.ConvoyLogger.init(this)
        com.convoy.auto.diagnostic.CarConnectionMonitor(this).start()

        hub = ConvoyRealtimeHub(this)
        audioManager = PttAudioManager(this, hub)
        tileManager = com.convoy.auto.map.TileManager(this)
        locationTracker = com.convoy.auto.map.LocationTracker(this, hub)

        // Start hub simulation / network services
        hub.start()

        // Auto-connect to real server by default
        hub.wsClient.connect()

        // Auto-start GPS location tracking if permission is granted
        val hasFineLoc = androidx.core.content.ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (hasFineLoc) {
            locationTracker.startTracking()
        }
    }
}


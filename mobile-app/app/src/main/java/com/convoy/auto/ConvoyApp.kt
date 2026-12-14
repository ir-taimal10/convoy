package com.convoy.auto

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.convoy.auto.diagnostic.ConvoyLogger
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

    @Volatile
    var isCarProjected: Boolean = false

    @Volatile
    private var activePhoneActivities: Int = 0

    fun onPhoneActivityCreated() {
        activePhoneActivities++
    }

    fun onPhoneActivityDestroyed() {
        if (activePhoneActivities > 0) {
            activePhoneActivities--
        }
    }

    fun hasActivePhoneActivity(): Boolean = activePhoneActivities > 0

    override fun onCreate() {
        super.onCreate()
        instance = this

        // 0. Initialize Structured Diagnostics Logger & Car Connection Monitor
        ConvoyLogger.init(this)
        com.convoy.auto.diagnostic.CarConnectionMonitor(this).start()

        hub = ConvoyRealtimeHub(this)
        audioManager = PttAudioManager(this, hub)
        tileManager = com.convoy.auto.map.TileManager(this)
        locationTracker = com.convoy.auto.map.LocationTracker(this, hub)

        if (BuildConfig.ENABLE_ALWAYS_TRACK) {
            startActiveSession("APP_CREATE_ALWAYS_TRACK")
        } else {
            ConvoyLogger.i(
                ConvoyLogger.SYS_FGS,
                "ON_DEMAND_TRACKING",
                "enable.always.track=false; waiting for foreground/car UI before connecting GPS/WebSocket"
            )
        }
    }

    /**
     * Starts real-time hub heartbeat, WebSocket connection, and GPS location reporting.
     */
    fun startActiveSession(reason: String) {
        hub.start()
        if (!hub.wsClient.isConnectedOrConnecting()) {
            hub.wsClient.connect()
        }

        val hasFineLoc = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFineLoc) {
            locationTracker.startTracking()
        }

        ConvoyLogger.i(
            ConvoyLogger.SYS_FGS,
            "SESSION_START",
            "Active session started ($reason, alwaysTrack=${BuildConfig.ENABLE_ALWAYS_TRACK})"
        )
    }

    /**
     * Stops GPS updates, PTT audio, hub loop, and disconnects WebSocket so peers immediately receive peer_left.
     */
    fun stopActiveSession(reason: String) {
        audioManager.stopAll()
        locationTracker.stopTracking()
        hub.stop()
        hub.wsClient.disconnect()
        ConvoyLogger.i(
            ConvoyLogger.SYS_FGS,
            "SESSION_STOP",
            "Active session stopped ($reason, alwaysTrack=${BuildConfig.ENABLE_ALWAYS_TRACK})"
        )
    }
}


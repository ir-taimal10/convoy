package com.convoy.auto.car.screens

import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.convoy.auto.ConvoyApp
import com.convoy.auto.R
import com.convoy.auto.map.CarSurfaceRenderer
import com.convoy.auto.network.ConvoyPeer
import com.convoy.auto.network.ConvoyRealtimeHub

/**
 * Main Android Auto Screen: Real-time Convoy Map + Ephemeral Push-to-Talk (PTT).
 * Uses NavigationTemplate with custom CarSurfaceRenderer to display peers and vehicle telemetry.
 */
class CarMapScreen(carContext: CarContext) : Screen(carContext),
    ConvoyRealtimeHub.HubListener,
    DefaultLifecycleObserver {

    private val hub = ConvoyApp.instance.hub
    private val audioManager = ConvoyApp.instance.audioManager
    private val surfaceRenderer = CarSurfaceRenderer(hub)

    private var currentPeerSpeakingName: String? = null

    init {
        lifecycle.addObserver(this)
        hub.addListener(this)

        audioManager.onPttStateChangeListener = { _, _ ->
            invalidate()
        }

        audioManager.onPeerVoiceActiveListener = { peerName, isActive ->
            currentPeerSpeakingName = if (isActive) peerName else null
            invalidate()
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_SCREEN,
            "SCREEN_CREATE",
            "CarMapScreen active on car display"
        )

        // Register surface callback with Android Auto
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceRenderer)
            com.convoy.auto.diagnostic.ConvoyLogger.i(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
                "CALLBACK_SET",
                "SurfaceCallback successfully registered with AppManager"
            )
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.e(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
                "CALLBACK_ERROR",
                "Error setting surface callback", e
            )
        }

        // Start GPS tracking on the real device
        try {
            (carContext.applicationContext as? com.convoy.auto.ConvoyApp)?.locationTracker?.startTracking()
            com.convoy.auto.diagnostic.ConvoyLogger.i(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_GPS,
                "TRACK_START",
                "GPS location tracking requested by CarMapScreen"
            )
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.e(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_GPS,
                "TRACK_ERROR",
                "Error starting location tracking", e
            )
        }

        // Auto-connect to real server if not already connected
        try {
            val app = carContext.applicationContext as? com.convoy.auto.ConvoyApp
            if (app != null && !app.hub.wsClient.isConnected()) {
                com.convoy.auto.diagnostic.ConvoyLogger.i(
                    com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                    "AUTO_CONNECT",
                    "Connecting WebSocket to ${app.hub.wsClient.serverUrl}"
                )
                app.hub.wsClient.connect()
            }
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.e(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                "CONNECT_ERROR",
                "Error connecting to convoy server", e
            )
        }
    }



    override fun onGetTemplate(): Template {
        val isTransmitting = audioManager.isTransmitting()

        // 1. ActionStrip (Top / Side bar in Android Auto)
        val actionStripBuilder = ActionStrip.Builder()

        // Push-to-Talk Action Button
        val pttIconRes = if (isTransmitting) R.drawable.ic_mic_active else R.drawable.ic_mic_ptt
        val pttIconColor = if (isTransmitting) CarColor.RED else CarColor.DEFAULT

        val pttAction = Action.Builder()
            .setTitle(
                if (isTransmitting) {
                    carContext.getString(R.string.action_ptt_transmitting)
                } else if (currentPeerSpeakingName != null) {
                    "📻 $currentPeerSpeakingName hablando"
                } else {
                    carContext.getString(R.string.action_ptt)
                }
            )
            .setIcon(
                CarIcon.Builder(IconCompat.createWithResource(carContext, pttIconRes))
                    .setTint(pttIconColor)
                    .build()
            )
            .setOnClickListener {
                com.convoy.auto.diagnostic.ConvoyLogger.i(
                    com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                    "BTN_CLICK",
                    "PTT button pressed on car display. Currently transmitting: $isTransmitting"
                )
                if (isTransmitting) {
                    audioManager.stopPttTransmission()
                } else {
                    audioManager.startPttTransmission()
                }
                invalidate()
            }
            .build()
        actionStripBuilder.addAction(pttAction)

        // Convoy Peers List Action
        val peersAction = Action.Builder()
            .setIcon(
                CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_group_peers))
                    .setTint(CarColor.GREEN)
                    .build()
            )
            .setTitle("${hub.getPeers().size} Amigos")
            .setOnClickListener {
                screenManager.push(PeersListScreen(carContext))
            }
            .build()
        actionStripBuilder.addAction(peersAction)

        // 2. Map ActionStrip (Floating map controls)
        val mapActionStripBuilder = ActionStrip.Builder()
        val centerMapAction = Action.Builder()
            .setIcon(
                CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_my_location))
                    .setTint(CarColor.BLUE)
                    .build()
            )
            .setOnClickListener {
                carContext.getCarService(AppManager::class.java).showToast(
                    "Centrando en tu vehículo",
                    androidx.car.app.CarToast.LENGTH_SHORT
                )
            }
            .build()
        mapActionStripBuilder.addAction(centerMapAction)

        // 3. Assemble NavigationTemplate
        return NavigationTemplate.Builder()
            .setActionStrip(actionStripBuilder.build())
            .setMapActionStrip(mapActionStripBuilder.build())
            .build()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_SCREEN,
            "SCREEN_DESTROY",
            "CarMapScreen being destroyed"
        )
        audioManager.stopPttTransmission()
        hub.removeListener(this)
        try {
            (carContext.applicationContext as? com.convoy.auto.ConvoyApp)?.locationTracker?.stopTracking()
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.e(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_GPS,
                "TRACK_STOP_ERR",
                "Error stopping location tracking", e
            )
        }
    }


    // Hub Callbacks
    override fun onPeersUpdated(peers: List<ConvoyPeer>) {
        invalidate()
    }

    override fun onPeerTransmissionStateChanged(peer: ConvoyPeer, isTalking: Boolean) {
        invalidate()
    }

    override fun onIncomingAudioPacket(packet: com.convoy.auto.ptt.PttAudioPacket) {}

    override fun onMyLocationUpdated(lat: Double, lng: Double, bearing: Float) {
        // Redraw is handled smoothly by CarSurfaceRenderer's render thread
    }
}

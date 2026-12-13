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

    init {
        lifecycle.addObserver(this)
        hub.addListener(this)

        audioManager.onPttStateChangeListener = { _, _ ->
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
        val isMuted = hub.isAudioMuted
        val peersCount = hub.getPeers().size

        val whiteTint = CarColor.createCustom(android.graphics.Color.WHITE, android.graphics.Color.WHITE)
        val cyanTint = CarColor.createCustom(android.graphics.Color.parseColor("#33CCFF"), android.graphics.Color.parseColor("#33CCFF"))
        val greenTint = CarColor.createCustom(android.graphics.Color.parseColor("#00D664"), android.graphics.Color.parseColor("#00D664"))
        val yellowTint = CarColor.createCustom(android.graphics.Color.parseColor("#FECA14"), android.graphics.Color.parseColor("#FECA14"))
        val coralTint = CarColor.createCustom(android.graphics.Color.parseColor("#FE5F55"), android.graphics.Color.parseColor("#FE5F55"))
        val pttCrimson = CarColor.createCustom(android.graphics.Color.parseColor("#991B1B"), android.graphics.Color.parseColor("#991B1B"))
        val pttCoral = CarColor.createCustom(android.graphics.Color.parseColor("#FE5F55"), android.graphics.Color.parseColor("#FE5F55"))

        val focusOnCoords: (Double, Double) -> Unit = { lat, lng ->
            surfaceRenderer.focusOn(lat, lng)
        }

        // 1. ActionStrip (4 circular Waze-style actions at top right)
        val actionStripBuilder = ActionStrip.Builder()

        // 1a. Menú Convoy (Conductor, Caja, Sala, Amigos, Sitios)
        actionStripBuilder.addAction(
            Action.Builder()
                .setIcon(
                    CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_menu))
                        .setTint(whiteTint)
                        .build()
                )
                .setOnClickListener {
                    screenManager.push(ConvoyMenuScreen(carContext, focusOnCoords))
                }
                .build()
        )

        // 1b. Sitios en ruta (Globos globales)
        actionStripBuilder.addAction(
            Action.Builder()
                .setIcon(
                    CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_place_pin))
                        .setTint(yellowTint)
                        .build()
                )
                .setOnClickListener {
                    screenManager.push(CarPlacesScreen(carContext, focusOnCoords))
                }
                .build()
        )

        // 1c. Silenciar / Activar radio PTT
        actionStripBuilder.addAction(
            Action.Builder()
                .setIcon(
                    CarIcon.Builder(
                        IconCompat.createWithResource(
                            carContext,
                            if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on
                        )
                    )
                        .setTint(if (isMuted) coralTint else greenTint)
                        .build()
                )
                .setOnClickListener {
                    val newMuted = !isMuted
                    hub.setAudioMuted(newMuted)
                    carContext.getCarService(AppManager::class.java).showToast(
                        if (newMuted) "Radio silenciada" else "Radio activa",
                        androidx.car.app.CarToast.LENGTH_SHORT
                    )
                    invalidate()
                }
                .build()
        )

        // 1d. Miembros del Convoy
        actionStripBuilder.addAction(
            Action.Builder()
                .setIcon(
                    CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_group_peers))
                        .setTint(if (peersCount > 0) cyanTint else whiteTint)
                        .build()
                )
                .setOnClickListener {
                    screenManager.push(PeersListScreen(carContext, focusOnCoords))
                }
                .build()
        )

        // 2. Map ActionStrip (Bottom-right controls: Primary Crimson PTT + Recenter + Pan)
        val mapActionStripBuilder = ActionStrip.Builder()

        val pttIconRes = if (isTransmitting) R.drawable.ic_mic_active else R.drawable.ic_mic_ptt
        val pttAction = Action.Builder()
            .setFlags(Action.FLAG_PRIMARY or Action.FLAG_IS_PERSISTENT)
            .setBackgroundColor(if (isTransmitting) pttCoral else pttCrimson)
            .setIcon(
                CarIcon.Builder(IconCompat.createWithResource(carContext, pttIconRes))
                    .setTint(whiteTint)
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
        mapActionStripBuilder.addAction(pttAction)

        val nextAction = com.convoy.auto.map.MapZoomLevel.nextActionFor(
            surfaceRenderer.getZoomLevel(),
            surfaceRenderer.isFollowing()
        )
        val centerMapAction = Action.Builder()
            .setIcon(
                CarIcon.Builder(IconCompat.createWithResource(carContext, nextAction.iconRes))
                    .setTint(cyanTint)
                    .build()
            )
            .setOnClickListener {
                val nextZoom = surfaceRenderer.cycleZoomOrRecenter()
                carContext.getCarService(AppManager::class.java).showToast(
                    nextZoom.toastLabel,
                    androidx.car.app.CarToast.LENGTH_SHORT
                )
                invalidate()
            }
            .build()
        mapActionStripBuilder.addAction(centerMapAction)

        mapActionStripBuilder.addAction(Action.PAN)

        // 3. Assemble NavigationTemplate
        return NavigationTemplate.Builder()
            .setActionStrip(actionStripBuilder.build())
            .setMapActionStrip(mapActionStripBuilder.build())
            .setPanModeListener { isInPanMode ->
                surfaceRenderer.setPanMode(isInPanMode)
            }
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

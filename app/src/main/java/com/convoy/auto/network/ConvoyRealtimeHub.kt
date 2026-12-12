package com.convoy.auto.network

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import com.convoy.auto.ptt.PttAudioPacket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.cos
import kotlin.math.sin

class ConvoyRealtimeHub(private val context: Context) {

    private val prefs = context.getSharedPreferences("convoy_settings", Context.MODE_PRIVATE)

    // Current user state - persistent unique ID and customizable name
    var myUserId: String = prefs.getString("user_id", null) ?: run {
        val newId = "driver_" + java.util.UUID.randomUUID().toString().take(6)
        prefs.edit().putString("user_id", newId).apply()
        newId
    }
    var myUserName: String = prefs.getString("user_name", null) ?: run {
        val defaultName = "Piloto " + (android.os.Build.MODEL ?: "Móvil")
        prefs.edit().putString("user_name", defaultName).apply()
        defaultName
    }
    var myLatitude: Double = 19.432608  // Default: Paseo de la Reforma / Central
    var myLongitude: Double = -99.133209
    var myBearing: Float = 45f
    var mySpeedKmH: Int = 0
    var isMyMicActive: Boolean = false

    fun saveUserName(newName: String) {
        myUserName = newName
        prefs.edit().putString("user_name", newName).apply()
    }

    // Convoy Peers
    private val peers = CopyOnWriteArrayList<ConvoyPeer>()

    // Listeners
    interface HubListener {
        fun onPeersUpdated(peers: List<ConvoyPeer>)
        fun onPeerTransmissionStateChanged(peer: ConvoyPeer, isTalking: Boolean)
        fun onIncomingAudioPacket(packet: PttAudioPacket)
        fun onMyLocationUpdated(lat: Double, lng: Double, bearing: Float)
    }

    private val listeners = CopyOnWriteArrayList<HubListener>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isSimulating = false

    init {
        // En modo real por defecto: solo amigos reales que se conecten vía WebSocket
    }

    fun addListener(listener: HubListener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
            listener.onPeersUpdated(peers)
        }
    }

    fun removeListener(listener: HubListener) {
        listeners.remove(listener)
    }

    fun getPeers(): List<ConvoyPeer> = peers.toList()

    fun start() {
        if (isSimulating) return
        isSimulating = true
        startBroadcastAndUiLoop()
    }

    fun stop() {
        isSimulating = false
    }

    val wsClient = ConvoyWebSocketClient(this, context)

    fun clearSimulatedPeers() {
        peers.clear()
        mainHandler.post {
            for (listener in listeners) {
                listener.onPeersUpdated(peers)
            }
        }
    }

    fun updateRealPeerLocation(id: String, name: String, lat: Double, lng: Double, bearing: Float, speed: Int) {
        val existing = peers.find { it.id == id }
        if (existing != null) {
            existing.latitude = lat
            existing.longitude = lng
            existing.bearing = bearing
            existing.speedKmH = speed
        } else {
            val colors = listOf("#00E676", "#FFAB00", "#E040FB", "#00B0FF", "#FF5252")
            val color = Color.parseColor(colors[peers.size % colors.size])
            val newPeer = ConvoyPeer(
                id = id,
                name = name,
                latitude = lat,
                longitude = lng,
                bearing = bearing,
                speedKmH = speed,
                color = color,
                vehicleType = "Amigo Real"
            )
            peers.add(newPeer)
        }
        mainHandler.post {
            for (listener in listeners) {
                listener.onPeersUpdated(peers)
            }
        }
    }

    private val peerTalkingTimeoutRunnables = java.util.concurrent.ConcurrentHashMap<String, Runnable>()

    fun onIncomingRealAudio(peerId: String, name: String, packet: PttAudioPacket) {
        val peer = peers.find { it.id == peerId }
        val wasTalking = peer?.isTalking == true

        // Cancel any pending idle timeout for this peer
        peerTalkingTimeoutRunnables.remove(peerId)?.let { mainHandler.removeCallbacks(it) }

        mainHandler.post {
            if (peer != null && !wasTalking && !packet.isEndOfTransmission) {
                peer.isTalking = true
                for (listener in listeners) {
                    listener.onPeerTransmissionStateChanged(peer, true)
                }
            }
            if (packet.audioData.isNotEmpty() || packet.isEndOfTransmission) {
                for (listener in listeners) {
                    listener.onIncomingAudioPacket(packet)
                }
            }
        }

        if (packet.isEndOfTransmission) {
            mainHandler.postDelayed({
                if (peer != null && peer.isTalking) {
                    peer.isTalking = false
                    for (listener in listeners) {
                        listener.onPeerTransmissionStateChanged(peer, false)
                    }
                }
            }, 350)
        } else {
            // Safety timeout in case an isEnd packet is lost over mobile data
            val timeoutRunnable = Runnable {
                if (peer != null && peer.isTalking) {
                    peer.isTalking = false
                    for (listener in listeners) {
                        listener.onPeerTransmissionStateChanged(peer, false)
                    }
                }
                peerTalkingTimeoutRunnables.remove(peerId)
            }
            peerTalkingTimeoutRunnables[peerId] = timeoutRunnable
            mainHandler.postDelayed(timeoutRunnable, 700)
        }
    }

    fun removePeer(peerId: String) {
        peers.removeAll { it.id == peerId }
        mainHandler.post {
            for (listener in listeners) {
                listener.onPeersUpdated(peers)
            }
        }
    }

    var hasRealGpsFix: Boolean = false

    fun onRealGpsUpdate(lat: Double, lng: Double, bearing: Float, speed: Int) {
        val isFirstFix = !hasRealGpsFix
        hasRealGpsFix = true

        myLatitude = lat
        myLongitude = lng
        if (bearing != 0f) myBearing = bearing
        mySpeedKmH = speed

        // Broadcast my real position to friends over WebSocket
        wsClient.sendMyLocation(lat, lng, myBearing, speed)

        mainHandler.post {
            for (listener in listeners) {
                listener.onMyLocationUpdated(lat, lng, myBearing)
                listener.onPeersUpdated(peers)
            }
        }
    }

    fun updateMyLocation(lat: Double, lng: Double, bearing: Float, speed: Int) {
        onRealGpsUpdate(lat, lng, bearing, speed)
    }

    /**
     * Broadcasts outgoing audio packet to all convoy peers.
     */
    fun broadcastAudioPacket(packet: PttAudioPacket) {
        wsClient.sendVoicePacket(packet)
    }

    /**
     * Keep-alive UI loop to refresh UI states and periodically emit telemetry heartbeat.
     */
    private fun startBroadcastAndUiLoop() {
        var tick = 0
        val runnable = object : Runnable {
            override fun run() {
                if (!isSimulating) return
                tick++

                // Notify UI listeners
                for (listener in listeners) {
                    listener.onMyLocationUpdated(myLatitude, myLongitude, myBearing)
                    listener.onPeersUpdated(peers)
                }

                // Every 3 seconds: send heartbeat telemetry if connected
                if (tick % 3 == 0 && hasRealGpsFix && wsClient.isConnected()) {
                    wsClient.sendMyLocation(myLatitude, myLongitude, myBearing, mySpeedKmH)
                }

                mainHandler.postDelayed(this, 1000)
            }
        }
        mainHandler.postDelayed(runnable, 1000)
    }
}



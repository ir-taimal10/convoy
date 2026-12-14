package com.convoy.auto.network

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import com.convoy.auto.cash.CashSummary
import com.convoy.auto.cash.ConvoyCashClient
import com.convoy.auto.map.FavoritePlace
import com.convoy.auto.map.PlaceCategory
import com.convoy.auto.map.VehicleAvatar
import com.convoy.auto.ptt.PttAudioPacket
import java.util.concurrent.CopyOnWriteArrayList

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
    var myPlate: String = prefs.getString("user_plate", "") ?: ""
    var myPin: String = prefs.getString("user_pin", "") ?: ""
    var myAvatarId: String = prefs.getString("user_avatar_id", VehicleAvatar.TRIANGLE.id) ?: VehicleAvatar.TRIANGLE.id
    var isAudioMuted: Boolean = prefs.getBoolean("audio_muted", false)
        private set
    var totalRoomParticipants: Int = 1

    var myLatitude: Double = 3.3655661
    var myLongitude: Double = -76.5206396
    var myBearing: Float = 0f
    var mySpeedKmH: Int = 0
    var isMyMicActive: Boolean = false

    fun saveUserName(newName: String) {
        myUserName = newName
        prefs.edit().putString("user_name", newName).apply()
    }

    fun saveDriverProfile(name: String, plate: String, pin: String, avatarId: String) {
        val cleanName = name.trim().ifEmpty { myUserName }
        val cleanPlate = plate.trim().uppercase()
        val cleanPin = pin.trim()
        val cleanAvatar = VehicleAvatar.fromId(avatarId).id

        val stableId = when {
            cleanPlate.isNotEmpty() -> "plate_${cleanPlate.replace(Regex("[^A-Z0-9]"), "")}"
            cleanPin.isNotEmpty() -> "pin_${cleanPin.replace(Regex("[^A-Za-z0-9]"), "")}"
            else -> myUserId
        }

        myUserName = cleanName
        myPlate = cleanPlate
        myPin = cleanPin
        myAvatarId = cleanAvatar
        myUserId = stableId

        prefs.edit()
            .putString("user_id", stableId)
            .putString("user_name", cleanName)
            .putString("user_plate", cleanPlate)
            .putString("user_pin", cleanPin)
            .putString("user_avatar_id", cleanAvatar)
            .apply()

        cashClient.emitLocalSummary()
    }

    fun saveAvatarId(avatarId: String) {
        myAvatarId = VehicleAvatar.fromId(avatarId).id
        prefs.edit().putString("user_avatar_id", myAvatarId).apply()
        if (wsClient.isConnected()) {
            wsClient.sendMyLocation(myLatitude, myLongitude, myBearing, mySpeedKmH)
        }
    }

    fun setAudioMuted(muted: Boolean) {
        isAudioMuted = muted
        prefs.edit().putBoolean("audio_muted", muted).apply()
    }

    fun getInitials(): String {
        val parts = myUserName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
            parts.size == 1 -> parts[0].uppercase()
            else -> "CR"
        }
    }

    // Convoy Peers & Global Favorite Places
    private val peers = CopyOnWriteArrayList<ConvoyPeer>()
    private val favoritePlaces = CopyOnWriteArrayList<FavoritePlace>()

    // Listeners
    interface HubListener {
        fun onPeersUpdated(peers: List<ConvoyPeer>)
        fun onPeerTransmissionStateChanged(peer: ConvoyPeer, isTalking: Boolean)
        fun onIncomingAudioPacket(packet: PttAudioPacket)
        fun onMyLocationUpdated(lat: Double, lng: Double, bearing: Float)
        fun onFavoritePlacesUpdated(places: List<FavoritePlace>) {}
        fun onRoomCountUpdated(count: Int) {}
        fun onCashSummaryUpdated(summary: CashSummary) {}
    }

    private val listeners = CopyOnWriteArrayList<HubListener>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isSimulating = false
    private var uiLoopRunnable: Runnable? = null

    init {
        // En modo real por defecto: solo amigos reales que se conecten vía WebSocket
    }

    fun addListener(listener: HubListener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
            listener.onPeersUpdated(peers)
            listener.onFavoritePlacesUpdated(favoritePlaces)
            listener.onRoomCountUpdated(totalRoomParticipants)
            listener.onCashSummaryUpdated(cashClient.getCurrentSummary())
        }
    }

    fun notifyCashSummaryUpdated(summary: CashSummary) {
        mainHandler.post {
            for (listener in listeners) {
                listener.onCashSummaryUpdated(summary)
            }
        }
    }

    fun removeListener(listener: HubListener) {
        listeners.remove(listener)
    }

    fun getPeers(): List<ConvoyPeer> = peers.toList()

    fun getFavoritePlaces(): List<FavoritePlace> = favoritePlaces.toList()

    fun replaceFavoritePlaces(places: List<FavoritePlace>) {
        favoritePlaces.clear()
        favoritePlaces.addAll(places)
        mainHandler.post {
            for (listener in listeners) {
                listener.onFavoritePlacesUpdated(favoritePlaces)
            }
        }
    }

    fun addOrUpdateFavoritePlace(place: FavoritePlace) {
        if (favoritePlaces.none { it.placeId == place.placeId }) {
            favoritePlaces.add(place)
            mainHandler.post {
                for (listener in listeners) {
                    listener.onFavoritePlacesUpdated(favoritePlaces)
                }
            }
        }
    }

    fun updateRoomCount(count: Int) {
        totalRoomParticipants = maxOf(1, count)
        mainHandler.post {
            for (listener in listeners) {
                listener.onRoomCountUpdated(totalRoomParticipants)
            }
        }
    }

    fun start() {
        if (isSimulating) return
        isSimulating = true
        startBroadcastAndUiLoop()
    }

    fun stop() {
        isSimulating = false
        uiLoopRunnable?.let { mainHandler.removeCallbacks(it) }
        uiLoopRunnable = null
    }

    val wsClient = ConvoyWebSocketClient(this, context)
    val cashClient = ConvoyCashClient(context, this)

    fun clearSimulatedPeers() {
        peers.clear()
        mainHandler.post {
            for (listener in listeners) {
                listener.onPeersUpdated(peers)
            }
        }
    }

    fun updateRealPeerLocation(
        id: String,
        name: String,
        lat: Double,
        lng: Double,
        bearing: Float,
        speed: Int,
        avatarId: String = "triangle",
        plate: String = ""
    ) {
        val existing = peers.find { it.id == id }
        if (existing != null) {
            existing.latitude = lat
            existing.longitude = lng
            existing.bearing = bearing
            existing.speedKmH = speed
            if (avatarId.isNotBlank()) existing.avatarId = avatarId
            if (plate.isNotBlank()) existing.plate = plate
        } else {
            val colors = listOf("#00D664", "#FECA14", "#33CCFF", "#F08000", "#9D4EDD")
            val color = Color.parseColor(colors[peers.size % colors.size])
            val newPeer = ConvoyPeer(
                id = id,
                name = name,
                latitude = lat,
                longitude = lng,
                bearing = bearing,
                speedKmH = speed,
                color = color,
                vehicleType = if (plate.isNotBlank()) plate else "Tractomula",
                avatarId = avatarId,
                plate = plate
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
        uiLoopRunnable?.let { mainHandler.removeCallbacks(it) }
        var tick = 0
        val runnable = object : Runnable {
            override fun run() {
                if (!isSimulating) {
                    uiLoopRunnable = null
                    return
                }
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
        uiLoopRunnable = runnable
        mainHandler.postDelayed(runnable, 1000)
    }
}



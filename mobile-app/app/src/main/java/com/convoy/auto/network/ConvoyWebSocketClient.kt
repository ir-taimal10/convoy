package com.convoy.auto.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.convoy.auto.BuildConfig
import com.convoy.auto.map.FavoritePlace
import com.convoy.auto.map.PlaceCategory
import com.convoy.auto.ptt.PttAudioPacket
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ConvoyWebSocketClient(
    private val hub: ConvoyRealtimeHub,
    private val context: Context? = null
) {
    companion object {
        private const val PREFS_NAME = "convoy_settings"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_ROOM_CODE = "room_code"
        private const val KEY_HAS_CUSTOM_SERVER = "has_custom_server_url"
        private const val DEFAULT_PORT = 8090

        fun normalizeServerUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isEmpty()) return BuildConfig.DEFAULT_SERVER_URL

            val schemeNormalized = trimmed
                .replace("^http://".toRegex(RegexOption.IGNORE_CASE), "ws://")
                .replace("^https://".toRegex(RegexOption.IGNORE_CASE), "wss://")

            val withScheme = if (
                schemeNormalized.startsWith("ws://", ignoreCase = true) ||
                schemeNormalized.startsWith("wss://", ignoreCase = true)
            ) {
                schemeNormalized
            } else {
                "ws://$schemeNormalized"
            }

            if (withScheme.startsWith("ws://", ignoreCase = true)) {
                val remainder = withScheme.substring(5)
                val slashIdx = remainder.indexOf('/')
                val authority = if (slashIdx >= 0) remainder.substring(0, slashIdx) else remainder
                val path = if (slashIdx >= 0) remainder.substring(slashIdx) else ""
                if (authority.isNotEmpty() && !authority.contains(':')) {
                    return "ws://$authority:$DEFAULT_PORT$path"
                }
            }
            return withScheme
        }
    }

    private val prefs = context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private var webSocket: WebSocket? = null
    @Volatile
    private var isConnected = false
    @Volatile
    private var isConnecting = false
    @Volatile
    private var shouldMaintainConnection = false
    private var reconnectRunnable: Runnable? = null
    private var networkReconnectRunnable: Runnable? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    var serverUrl: String = loadInitialServerUrl()
    var roomCode: String = prefs?.getString(KEY_ROOM_CODE, "GENERAL") ?: "GENERAL"
    var isRealModeEnabled: Boolean = true

    private fun loadInitialServerUrl(): String {
        val defaultUrl = normalizeServerUrl(BuildConfig.DEFAULT_SERVER_URL)
        val hasCustom = prefs?.getBoolean(KEY_HAS_CUSTOM_SERVER, false) == true
        if (!hasCustom) return defaultUrl
        val saved = prefs?.getString(KEY_SERVER_URL, null)
        return if (saved.isNullOrBlank()) defaultUrl else normalizeServerUrl(saved)
    }

    fun saveConnectionSettings(url: String, room: String, isCustomServer: Boolean = true) {
        val normalized = normalizeServerUrl(url)
        val cleanRoom = room.trim().ifEmpty { "GENERAL" }
        serverUrl = normalized
        roomCode = cleanRoom
        prefs?.edit()
            ?.putString(KEY_SERVER_URL, normalized)
            ?.putString(KEY_ROOM_CODE, cleanRoom)
            ?.putBoolean(KEY_HAS_CUSTOM_SERVER, isCustomServer)
            ?.apply()
    }

    fun switchRoom(room: String) {
        val cleanRoom = room.trim().ifEmpty { "GENERAL" }
        roomCode = cleanRoom
        prefs?.edit()?.putString(KEY_ROOM_CODE, cleanRoom)?.apply()
        connect(serverUrl, cleanRoom)
    }

    fun resetToDefaultServerUrl(): String {
        val defaultUrl = normalizeServerUrl(BuildConfig.DEFAULT_SERVER_URL)
        saveConnectionSettings(defaultUrl, roomCode, isCustomServer = false)
        return defaultUrl
    }

    init {
        // Automatically reconnect on network change (e.g., Wi-Fi -> 4G/5G mobile data during driving)
        try {
            val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && cm != null) {
                cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        com.convoy.auto.diagnostic.ConvoyLogger.i(
                            com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                            "NET_AVAIL",
                            "Network available (Wi-Fi/Cellular switch). Checking socket..."
                        )
                        networkReconnectRunnable?.let { mainHandler.removeCallbacks(it) }
                        val task = Runnable {
                            networkReconnectRunnable = null
                            if (!isConnected && isRealModeEnabled && shouldMaintainConnection) {
                                com.convoy.auto.diagnostic.ConvoyLogger.i(
                                    com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                                    "NET_RECONNECT",
                                    "Triggering reconnect following network switch"
                                )
                                connect(serverUrl, roomCode)
                            }
                        }
                        networkReconnectRunnable = task
                        mainHandler.postDelayed(task, 1000)
                    }

                    override fun onLost(network: Network) {
                        com.convoy.auto.diagnostic.ConvoyLogger.w(
                            com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                            "NET_LOST",
                            "Active network lost (e.g. Wi-Fi out of range)"
                        )
                        isConnected = false
                    }
                })
            }
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.w(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                "CALLBACK_ERR",
                "Could not register network callback: ${e.message}"
            )
        }
    }


    private fun cancelScheduledReconnects() {
        reconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        reconnectRunnable = null
        networkReconnectRunnable?.let { mainHandler.removeCallbacks(it) }
        networkReconnectRunnable = null
    }

    private fun closeActiveSocket() {
        try {
            val current = webSocket
            webSocket = null
            isConnected = false
            isConnecting = false
            current?.close(1000, "Normal closure")
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun isConnected(): Boolean = isConnected

    fun isConnectedOrConnecting(): Boolean = isConnected || isConnecting

    fun connect(url: String = serverUrl, room: String = roomCode) {
        shouldMaintainConnection = true
        cancelScheduledReconnects()
        closeActiveSocket()
        isConnecting = true

        serverUrl = normalizeServerUrl(url)
        roomCode = room.trim().ifEmpty { "GENERAL" }

        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
            "CONNECT_ATTEMPT",
            "Connecting to $serverUrl [Room: $roomCode]"
        )

        try {
            val request = Request.Builder().url(serverUrl).build()
            webSocket = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    if (!shouldMaintainConnection || ws !== webSocket) {
                        ws.close(1000, "Session closed")
                        return
                    }
                    isConnecting = false
                    isConnected = true
                    com.convoy.auto.diagnostic.ConvoyLogger.i(
                        com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                        "CONNECTED",
                        "Connected to $serverUrl [$roomCode]"
                    )

                    // Send Join Room Packet with Plate/PIN & Avatar
                    val join = JSONObject().apply {
                        put("type", "join")
                        put("room", roomCode)
                        put("userId", hub.myUserId)
                        put("name", hub.myUserName)
                        put("plate", hub.myPlate)
                        put("pin", hub.myPin)
                        put("avatarId", hub.myAvatarId)
                    }
                    ws.send(join.toString())

                    // Clear simulated peers when real friends connect
                    if (isRealModeEnabled) {
                        hub.clearSimulatedPeers()
                    }
                    hub.cashClient.onServerConnected()
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    if (ws !== webSocket) return
                    handleIncomingMessage(text)
                }

                override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                    if (ws !== webSocket) return
                    isConnecting = false
                    isConnected = false
                    com.convoy.auto.diagnostic.ConvoyLogger.w(
                        com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                        "CLOSING",
                        "Server closing socket: code=$code, reason=$reason"
                    )
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    if (ws === webSocket) {
                        isConnecting = false
                        isConnected = false
                    }
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    if (ws !== webSocket) return
                    isConnecting = false
                    isConnected = false
                    if (!shouldMaintainConnection) return
                    com.convoy.auto.diagnostic.ConvoyLogger.e(
                        com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                        "CONNECT_FAIL",
                        "Connection failed: ${t.message}. Reconnecting in 5s...", t
                    )
                    reconnectRunnable?.let { mainHandler.removeCallbacks(it) }
                    val retryTask = Runnable {
                        reconnectRunnable = null
                        if (!isConnected && isRealModeEnabled && shouldMaintainConnection) {
                            connect(serverUrl, roomCode)
                        }
                    }
                    reconnectRunnable = retryTask
                    mainHandler.postDelayed(retryTask, 5000)
                }
            })
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.e(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                "SOCKET_ERR",
                "Unexpected error creating WebSocket", e
            )
        }
    }


    fun disconnect() {
        shouldMaintainConnection = false
        cancelScheduledReconnects()
        closeActiveSocket()
    }

    fun sendMyLocation(lat: Double, lng: Double, bearing: Float, speed: Int) {
        if (!isConnected) return
        val json = JSONObject().apply {
            put("type", "location")
            put("room", roomCode)
            put("userId", hub.myUserId)
            put("name", hub.myUserName)
            put("plate", hub.myPlate)
            put("avatarId", hub.myAvatarId)
            put("lat", lat)
            put("lng", lng)
            put("bearing", bearing)
            put("speed", speed)
        }
        webSocket?.send(json.toString())
    }

    fun sendAddPlace(category: PlaceCategory, title: String, note: String, lat: Double, lng: Double) {
        val payload = JSONObject().apply {
            put("type", "add_place")
            put("category", category.id)
            put("title", title)
            put("note", note)
            put("lat", lat)
            put("lng", lng)
            put("createdBy", hub.myUserName)
        }
        if (isConnected) {
            webSocket?.send(payload.toString())
            return
        }
        val req = Request.Builder()
            .url("${getHttpBaseUrl()}/api/places")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (it.isSuccessful) {
                        val body = it.body?.string() ?: return
                        val placeJson = JSONObject(body).optJSONObject("place") ?: return
                        parseFavoritePlace(placeJson)?.let { p -> hub.addOrUpdateFavoritePlace(p) }
                    }
                }
            }
        })
    }

    data class ParticipantPageItem(
        val userId: String,
        val name: String,
        val plate: String,
        val avatarId: String,
        val speed: Int
    )

    data class ParticipantsPageResult(
        val room: String,
        val page: Int,
        val total: Int,
        val totalPages: Int,
        val participants: List<ParticipantPageItem>
    )

    fun fetchParticipantsPage(
        page: Int,
        limit: Int = 10,
        onResult: (ParticipantsPageResult?) -> Unit
    ) {
        val encodedRoom = URLEncoder.encode(roomCode, "UTF-8")
        val url = "${getHttpBaseUrl()}/api/rooms/$encodedRoom/participants?page=$page&limit=$limit"
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { onResult(null) }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (!it.isSuccessful) {
                        mainHandler.post { onResult(null) }
                        return
                    }
                    try {
                        val root = JSONObject(it.body?.string() ?: "{}")
                        val arr = root.optJSONArray("participants")
                        val items = mutableListOf<ParticipantPageItem>()
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val o = arr.getJSONObject(i)
                                items.add(
                                    ParticipantPageItem(
                                        userId = o.optString("userId"),
                                        name = o.optString("name", "Piloto"),
                                        plate = o.optString("plate", ""),
                                        avatarId = o.optString("avatarId", "triangle"),
                                        speed = o.optInt("speed", 0)
                                    )
                                )
                            }
                        }
                        val res = ParticipantsPageResult(
                            room = root.optString("room", roomCode),
                            page = root.optInt("page", page),
                            total = root.optInt("total", items.size),
                            totalPages = root.optInt("totalPages", 1),
                            participants = items
                        )
                        mainHandler.post { onResult(res) }
                    } catch (_: Exception) {
                        mainHandler.post { onResult(null) }
                    }
                }
            }
        })
    }

    fun getHttpBaseUrl(): String {
        return serverUrl
            .replace("^ws://".toRegex(RegexOption.IGNORE_CASE), "http://")
            .replace("^wss://".toRegex(RegexOption.IGNORE_CASE), "https://")
            .trimEnd('/')
    }

    private fun parseFavoritePlace(o: JSONObject): FavoritePlace? {
        val id = o.optString("placeId")
        if (id.isBlank()) return null
        return FavoritePlace(
            placeId = id,
            category = PlaceCategory.fromId(o.optString("category")),
            title = o.optString("title", "Sitio"),
            note = o.optString("note", ""),
            latitude = o.optDouble("lat", 0.0),
            longitude = o.optDouble("lng", 0.0),
            createdBy = o.optString("createdBy", "Conductor"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )
    }

    fun sendVoicePacket(packet: PttAudioPacket) {
        if (!isConnected) return
        val base64 = Base64.encodeToString(packet.audioData, Base64.NO_WRAP)
        val json = JSONObject().apply {
            put("type", "voice")
            put("room", roomCode)
            put("userId", hub.myUserId)
            put("name", hub.myUserName)
            put("packetId", packet.packetId)
            put("sampleRate", packet.sampleRate)
            put("audio", base64)
            put("isEnd", packet.isEndOfTransmission)
        }
        webSocket?.send(json.toString())
    }

    private fun handleIncomingMessage(text: String) {
        try {
            val json = JSONObject(text)
            val type = json.optString("type")

            when (type) {
                "room_sync" -> {
                    val totalInRoom = json.optInt("totalInRoom", 1)
                    hub.updateRoomCount(totalInRoom)

                    val peersArray = json.optJSONArray("peers") ?: return
                    for (i in 0 until peersArray.length()) {
                        val peerObj = peersArray.getJSONObject(i)
                        val peerId = peerObj.getString("userId")
                        if (peerId == hub.myUserId) continue

                        val name = peerObj.optString("name", "Piloto")
                        val lat = peerObj.optDouble("lat", 0.0)
                        val lng = peerObj.optDouble("lng", 0.0)
                        val bearing = peerObj.optDouble("bearing", 0.0).toFloat()
                        val speed = peerObj.optInt("speed", 0)
                        val avatarId = peerObj.optString("avatarId", "triangle")
                        val plate = peerObj.optString("plate", "")

                        if (lat != 0.0 || lng != 0.0) {
                            hub.updateRealPeerLocation(peerId, name, lat, lng, bearing, speed, avatarId, plate)
                        }
                    }
                    android.util.Log.i("ConvoyWS", "Room sync complete: loaded ${peersArray.length()} peers from server")
                }
                "places_sync" -> {
                    val arr = json.optJSONArray("places") ?: return
                    val list = mutableListOf<FavoritePlace>()
                    for (i in 0 until arr.length()) {
                        parseFavoritePlace(arr.getJSONObject(i))?.let { list.add(it) }
                    }
                    hub.replaceFavoritePlaces(list)
                }
                "place_added" -> {
                    val placeObj = json.optJSONObject("place") ?: return
                    parseFavoritePlace(placeObj)?.let { hub.addOrUpdateFavoritePlace(it) }
                }
                "cash_sync", "cash_updated" -> {
                    hub.cashClient.onServerCashPush(json)
                }
                "peer_joined" -> {
                    val peerId = json.optString("userId")
                    val name = json.optString("name", "Piloto")
                    val totalInRoom = json.optInt("totalInRoom", hub.getPeers().size + 1)
                    hub.updateRoomCount(totalInRoom)
                    android.util.Log.i("ConvoyWS", "Peer joined room: $name ($peerId)")
                }
                "location" -> {
                    val peerId = json.getString("userId")
                    if (peerId == hub.myUserId) return // Ignore self

                    val name = json.getString("name")
                    val lat = json.getDouble("lat")
                    val lng = json.getDouble("lng")
                    val bearing = json.optDouble("bearing", 0.0).toFloat()
                    val speed = json.optInt("speed", 0)
                    val avatarId = json.optString("avatarId", "triangle")
                    val plate = json.optString("plate", "")

                    hub.updateRealPeerLocation(peerId, name, lat, lng, bearing, speed, avatarId, plate)
                }
                "voice" -> {
                    val peerId = json.getString("userId")
                    if (peerId == hub.myUserId) return

                    val senderName = json.optString("name", "Piloto")
                    val packetId = json.optString("packetId", System.currentTimeMillis().toString())
                    val sampleRate = json.optInt("sampleRate", 16000)
                    val base64 = json.optString("audio", "")
                    val bytes = if (base64.isNotEmpty()) Base64.decode(base64, Base64.NO_WRAP) else ByteArray(0)
                    val isEnd = json.optBoolean("isEnd", false)

                    val packet = PttAudioPacket(
                        packetId = packetId,
                        senderId = peerId,
                        senderName = senderName,
                        timestamp = System.currentTimeMillis(),
                        sampleRate = sampleRate,
                        audioData = bytes,
                        isEndOfTransmission = isEnd
                    )
                    hub.onIncomingRealAudio(peerId, senderName, packet)
                }
                "peer_left" -> {
                    val peerId = json.getString("userId")
                    hub.removePeer(peerId)
                    val totalInRoom = json.optInt("totalInRoom", hub.getPeers().size + 1)
                    hub.updateRoomCount(totalInRoom)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

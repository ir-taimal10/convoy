package com.convoy.auto.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.convoy.auto.BuildConfig
import com.convoy.auto.ptt.PttAudioPacket
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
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
        .build()

    private var webSocket: WebSocket? = null
    private var isConnected = false
    private val mainHandler = Handler(Looper.getMainLooper())

    var serverUrl: String = loadInitialServerUrl()
    var roomCode: String = prefs?.getString(KEY_ROOM_CODE, "CONVOY-1") ?: "CONVOY-1"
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
        val cleanRoom = room.trim().ifEmpty { "CONVOY-1" }
        serverUrl = normalized
        roomCode = cleanRoom
        prefs?.edit()
            ?.putString(KEY_SERVER_URL, normalized)
            ?.putString(KEY_ROOM_CODE, cleanRoom)
            ?.putBoolean(KEY_HAS_CUSTOM_SERVER, isCustomServer)
            ?.apply()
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
                        mainHandler.postDelayed({
                            if (!isConnected && isRealModeEnabled) {
                                com.convoy.auto.diagnostic.ConvoyLogger.i(
                                    com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                                    "NET_RECONNECT",
                                    "Triggering reconnect following network switch"
                                )
                                connect(serverUrl, roomCode)
                            }
                        }, 1000)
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


    fun isConnected(): Boolean = isConnected

    fun connect(url: String = serverUrl, room: String = roomCode) {
        disconnect()

        serverUrl = normalizeServerUrl(url)
        roomCode = room.trim().ifEmpty { "CONVOY-1" }

        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
            "CONNECT_ATTEMPT",
            "Connecting to $serverUrl [Room: $roomCode]"
        )

        try {
            val request = Request.Builder().url(serverUrl).build()
            webSocket = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    isConnected = true
                    com.convoy.auto.diagnostic.ConvoyLogger.i(
                        com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                        "CONNECTED",
                        "Connected to $serverUrl [$roomCode]"
                    )

                    // Send Join Room Packet
                    val join = JSONObject().apply {
                        put("type", "join")
                        put("room", roomCode)
                        put("userId", hub.myUserId)
                        put("name", hub.myUserName)
                    }
                    ws.send(join.toString())

                    // Clear simulated peers when real friends connect
                    if (isRealModeEnabled) {
                        hub.clearSimulatedPeers()
                    }
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    handleIncomingMessage(text)
                }

                override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                    isConnected = false
                    com.convoy.auto.diagnostic.ConvoyLogger.w(
                        com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                        "CLOSING",
                        "Server closing socket: code=$code, reason=$reason"
                    )
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    isConnected = false
                    com.convoy.auto.diagnostic.ConvoyLogger.e(
                        com.convoy.auto.diagnostic.ConvoyLogger.SYS_NET,
                        "CONNECT_FAIL",
                        "Connection failed: ${t.message}. Reconnecting in 5s...", t
                    )
                    mainHandler.postDelayed({
                        if (!isConnected && isRealModeEnabled) {
                            connect(serverUrl, roomCode)
                        }
                    }, 5000)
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
        try {
            webSocket?.close(1000, "Normal closure")
            webSocket = null
            isConnected = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun sendMyLocation(lat: Double, lng: Double, bearing: Float, speed: Int) {
        if (!isConnected) return
        val json = JSONObject().apply {
            put("type", "location")
            put("room", roomCode)
            put("userId", hub.myUserId)
            put("name", hub.myUserName)
            put("lat", lat)
            put("lng", lng)
            put("bearing", bearing)
            put("speed", speed)
        }
        webSocket?.send(json.toString())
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

                        if (lat != 0.0 || lng != 0.0) {
                            hub.updateRealPeerLocation(peerId, name, lat, lng, bearing, speed)
                        }
                    }
                    android.util.Log.i("ConvoyWS", "Room sync complete: loaded ${peersArray.length()} peers from server")
                }
                "peer_joined" -> {
                    val peerId = json.optString("userId")
                    val name = json.optString("name", "Piloto")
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

                    hub.updateRealPeerLocation(peerId, name, lat, lng, bearing, speed)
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
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

package com.convoy.auto.phone

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.car.app.connection.CarConnection
import androidx.core.content.ContextCompat
import com.convoy.auto.BuildConfig
import com.convoy.auto.ConvoyApp
import com.convoy.auto.R
import com.convoy.auto.databinding.ActivityMainBinding
import com.convoy.auto.network.ConvoyPeer
import com.convoy.auto.network.ConvoyRealtimeHub
import com.convoy.auto.network.ConvoyWebSocketClient

class MainActivity : AppCompatActivity(), ConvoyRealtimeHub.HubListener {

    private lateinit var binding: ActivityMainBinding
    private val hub = ConvoyApp.instance.hub
    private val audioManager = ConvoyApp.instance.audioManager

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val recordGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true

        if (recordGranted && locationGranted) {
            Toast.makeText(this, "Permisos de micrófono y ubicación listos", Toast.LENGTH_SHORT).show()
            ConvoyApp.instance.locationTracker.startTracking()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 1. Bind live map view on the phone
        binding.mapView.bindHub(hub)
        hub.addListener(this)

        // 2. Start GPS Tracking if permission already granted or request
        if (hasPermissions()) {
            ConvoyApp.instance.locationTracker.startTracking()
        } else {
            requestRequiredPermissions()
        }

        // 3. Observe Android Auto connection state dynamically
        setupCarConnectionObserver()

        // 4. Setup Push-to-Talk touch listener & permissions
        setupPttTouchButton()
        setupPermissionsButton()

        // 5. Setup Convoy Room Connect
        binding.btnConnectRoom.setOnClickListener {
            showRoomConnectDialog()
        }
        binding.tvAudioState.text = "Convoy • Sala [${hub.wsClient.roomCode}] • ${hub.wsClient.serverUrl}"

        // 5. Listen to incoming PTT voice events
        audioManager.onPeerVoiceActiveListener = { peerName, isActive ->
            runOnUiThread {
                if (isActive) {
                    binding.tvAudioState.text = "📻 Recibiendo voz efímera de: $peerName"
                    binding.tvAudioState.setTextColor(ContextCompat.getColor(this, R.color.accent_ptt))
                } else {
                    val count = hub.getPeers().size
                    binding.tvAudioState.text = if (count > 0) "Convoy en línea • $count amigos en radio" else "Convoy en línea • Sala [${hub.wsClient.roomCode}]"
                    binding.tvAudioState.setTextColor(ContextCompat.getColor(this, R.color.white))
                }
            }
        }

    }

    private fun setupCarConnectionObserver() {
        val carConnection = CarConnection(this)
        carConnection.type.observe(this) { connectionType ->
            runOnUiThread {
                when (connectionType) {
                    CarConnection.CONNECTION_TYPE_NOT_CONNECTED -> {
                        binding.tvModeBadge.text = "📱 Modo Celular (Desconectado del vehículo)"
                        binding.tvModeBadge.setTextColor(ContextCompat.getColor(this, R.color.primary))
                    }
                    CarConnection.CONNECTION_TYPE_PROJECTION -> {
                        binding.tvModeBadge.text = "🚗 Conectado a Android Auto (Pantalla del coche activa)"
                        binding.tvModeBadge.setTextColor(ContextCompat.getColor(this, R.color.primary_dark))
                        com.convoy.auto.service.ConvoyForegroundService.start(this)
                    }
                    CarConnection.CONNECTION_TYPE_NATIVE -> {
                        binding.tvModeBadge.text = "🏎️ Android Automotive OS (Consola integrada)"
                        binding.tvModeBadge.setTextColor(ContextCompat.getColor(this, R.color.primary_dark))
                    }
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupPttTouchButton() {
        binding.btnPhonePtt.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    com.convoy.auto.diagnostic.ConvoyLogger.i(
                        com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                        "PHONE_DOWN",
                        "PTT button touched on phone display"
                    )
                    if (hasPermissions()) {
                        audioManager.startPttTransmission()
                        binding.btnPhonePtt.text = "¡Transmitiendo voz al convoy! (Suelta para enviar)"
                        binding.btnPhonePtt.setBackgroundColor(
                            ContextCompat.getColor(this, R.color.accent_ptt)
                        )
                    } else {
                        requestRequiredPermissions()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    com.convoy.auto.diagnostic.ConvoyLogger.i(
                        com.convoy.auto.diagnostic.ConvoyLogger.SYS_PTT,
                        "PHONE_UP",
                        "PTT button released on phone display"
                    )
                    if (audioManager.isTransmitting()) {
                        audioManager.stopPttTransmission()
                        binding.btnPhonePtt.text = "Mantén presionado para hablar (PTT)"
                        binding.btnPhonePtt.setBackgroundColor(
                            ContextCompat.getColor(this, R.color.accent_ptt_glow)
                        )
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun setupPermissionsButton() {
        binding.btnPermissions.setOnClickListener {
            requestRequiredPermissions()
        }
    }

    private fun hasPermissions(): Boolean {
        val mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
        val loc = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        return mic == PackageManager.PERMISSION_GRANTED && loc == PackageManager.PERMISSION_GRANTED
    }

    private fun requestRequiredPermissions() {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    private fun showRoomConnectDialog() {
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(50, 40, 50, 10)
        }

        val etName = android.widget.EditText(this).apply {
            hint = "Tu Nombre (ej. Ivan, Carlos, Sofia)"
            setText(hub.myUserName)
        }
        val etRoom = android.widget.EditText(this).apply {
            hint = "Código de Convoy (ej. CONVOY-1)"
            setText(hub.wsClient.roomCode)
        }
        val etServer = android.widget.EditText(this).apply {
            hint = "IP o URL (ej. 190.66.84.199 o wss://...)"
            setText(hub.wsClient.serverUrl)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }

        val btnDefaultServer = android.widget.Button(this).apply {
            text = "Usar default (${BuildConfig.DEFAULT_SERVER_URL})"
            textSize = 11f
            setOnClickListener {
                etServer.setText(BuildConfig.DEFAULT_SERVER_URL)
            }
        }

        layout.addView(android.widget.TextView(this).apply { text = "Tu Nombre de Piloto:" })
        layout.addView(etName)
        layout.addView(android.widget.TextView(this).apply { text = "Código de Sala Compartida:" })
        layout.addView(etRoom)
        layout.addView(android.widget.TextView(this).apply { text = "IP o URL del Servidor Relay:" })
        layout.addView(etServer)
        layout.addView(btnDefaultServer)

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("👥 Conectar con Amigos Reales")
            .setMessage("Ingresa solo la IP (usa puerto 8090 por defecto) o la URL completa ws:// / wss://. Se guarda automáticamente para el celular y Android Auto.")
            .setView(layout)
            .setPositiveButton("Conectar") { _, _ ->
                val name = etName.text.toString().trim().ifEmpty { "Piloto" }
                val room = etRoom.text.toString().trim().ifEmpty { "CONVOY-1" }
                val rawServer = etServer.text.toString().trim().ifEmpty { BuildConfig.DEFAULT_SERVER_URL }
                val normalizedServer = ConvoyWebSocketClient.normalizeServerUrl(rawServer)
                val isCustom = normalizedServer != ConvoyWebSocketClient.normalizeServerUrl(BuildConfig.DEFAULT_SERVER_URL)

                hub.saveUserName(name)
                hub.wsClient.saveConnectionSettings(normalizedServer, room, isCustomServer = isCustom)
                hub.wsClient.isRealModeEnabled = true
                hub.clearSimulatedPeers()
                hub.wsClient.connect(normalizedServer, room)

                binding.tvModeBadge.text = "🟢 Sala [$room] • $name"
                binding.tvAudioState.text = "Conectado a $normalizedServer [$room]"
                android.widget.Toast.makeText(this, "Guardado: $normalizedServer [$room]", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Modo Demo Simulado") { _, _ ->
                hub.wsClient.isRealModeEnabled = false
                hub.wsClient.disconnect()
                android.widget.Toast.makeText(this, "Modo de prueba simulado activo", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        hub.removeListener(this)
    }

    // Hub Callbacks
    override fun onPeersUpdated(peers: List<ConvoyPeer>) {
        runOnUiThread {
            binding.tvConvoyCount.text = "${peers.size} amigos cerca"
        }
    }

    override fun onPeerTransmissionStateChanged(peer: ConvoyPeer, isTalking: Boolean) {}

    override fun onIncomingAudioPacket(packet: com.convoy.auto.ptt.PttAudioPacket) {}

    override fun onMyLocationUpdated(lat: Double, lng: Double, bearing: Float) {
        runOnUiThread {
            binding.tvSpeed.text = "${hub.mySpeedKmH} km/h"
        }
    }
}

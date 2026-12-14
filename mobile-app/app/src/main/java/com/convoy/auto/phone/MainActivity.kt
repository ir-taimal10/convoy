package com.convoy.auto.phone

import android.Manifest
import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.car.app.connection.CarConnection
import androidx.core.content.ContextCompat
import com.convoy.auto.BuildConfig
import com.convoy.auto.ConvoyApp
import com.convoy.auto.R
import com.convoy.auto.cash.CashSheetsController
import com.convoy.auto.cash.CashSummary
import com.convoy.auto.cash.CopFormatter
import com.convoy.auto.databinding.ActivityMainBinding
import com.convoy.auto.map.ConvoyMapArtwork
import com.convoy.auto.map.FavoritePlace
import com.convoy.auto.map.PlaceCategory
import com.convoy.auto.map.VehicleAvatar
import com.convoy.auto.network.ConvoyPeer
import com.convoy.auto.network.ConvoyRealtimeHub
import com.convoy.auto.network.ConvoyWebSocketClient
import com.convoy.auto.ptt.PttAudioPacket

class MainActivity : AppCompatActivity(), ConvoyRealtimeHub.HubListener {

    private lateinit var binding: ActivityMainBinding
    private val hub = ConvoyApp.instance.hub
    private val audioManager = ConvoyApp.instance.audioManager
    private val cashSheetsController = CashSheetsController(this, hub) { openSideMenu() }
    private var zoomToast: Toast? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val recordGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true

        updatePermissionsButtonVisibility()
        if (recordGranted && locationGranted) {
            Toast.makeText(this, "Permisos de micrófono y ubicación listos", Toast.LENGTH_SHORT).show()
            ConvoyApp.instance.startActiveSession("PERMISSIONS_GRANTED")
        }
        com.convoy.auto.service.ConvoyForegroundService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ConvoyApp.instance.onPhoneActivityCreated()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 1. Bind live Waze-styled map view
        binding.mapView.bindHub(hub)
        binding.mapView.onMapLongPressListener = { lat, lng ->
            showAddFavoritePlaceDialog(lat, lng)
        }
        binding.mapView.onFavoritePlaceTappedListener = { place ->
            showPlaceDetailDialog(place)
        }
        binding.mapView.onEdgePeerTappedListener = { peer ->
            val distKm = haversineKm(hub.myLatitude, hub.myLongitude, peer.latitude, peer.longitude)
            Toast.makeText(this, "${peer.name} • ${String.format("%.1f km", distKm)}", Toast.LENGTH_SHORT).show()
        }
        binding.mapView.onFollowModeChangedListener = { following ->
            updateRecenterButtonIcon(binding.mapView.getZoomLevel(), following)
        }
        hub.addListener(this)

        // 2. Start Background Radio Keep-Alive & GPS Tracking
        com.convoy.auto.service.ConvoyForegroundService.start(this)
        ConvoyApp.instance.startActiveSession("PHONE_MAIN_CREATE")
        if (!hasPermissions()) {
            requestRequiredPermissions()
        }
        updatePermissionsButtonVisibility()

        // 3. Observe Android Auto connection state
        setupCarConnectionObserver()

        // 4. Setup Push-to-Talk & Map controls
        setupPttTouchButton()
        setupTopAndBottomControls()
        setupDrawerMenu()
        refreshDrawerProfile()
        refreshMuteIcon()
        refreshStatusPills()

        // 5. Listen to incoming PTT voice events
        audioManager.onPeerVoiceActiveListener = { _, _ -> }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.sideDrawer.visibility == View.VISIBLE) {
                    closeSideMenu()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun updateRecenterButtonIcon(
        currentLevel: com.convoy.auto.map.MapZoomLevel,
        isFollowing: Boolean = true
    ) {
        val nextAction = com.convoy.auto.map.MapZoomLevel.nextActionFor(currentLevel, isFollowing)
        binding.btnRecenter.setImageResource(nextAction.iconRes)
        binding.btnRecenter.contentDescription = nextAction.actionDescription
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val results = FloatArray(1)
        android.location.Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0] / 1000.0
    }

    private fun openSideMenu() {
        refreshDrawerProfile()
        binding.sideDrawer.visibility = View.VISIBLE
    }

    private fun closeSideMenu() {
        binding.sideDrawer.visibility = View.GONE
    }

    private fun setupTopAndBottomControls() {
        binding.btnDrawerMenu.setOnClickListener {
            openSideMenu()
        }
        binding.btnCloseDrawer.setOnClickListener {
            closeSideMenu()
        }
        binding.btnAudioChannels.setOnClickListener {
            showQuickActionsDialog()
        }
        binding.btnMuteAudio.setOnClickListener {
            hub.setAudioMuted(!hub.isAudioMuted)
            refreshMuteIcon()
            val msg = if (hub.isAudioMuted) "Radio silenciada" else "Radio activa"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
        binding.tvRoomCountBadge.setOnClickListener {
            showPaginatedParticipantsDialog(page = 1)
        }
        binding.btnRecenter.setOnClickListener {
            val level = binding.mapView.cycleRecenterOrZoom()
            updateRecenterButtonIcon(level, isFollowing = true)
            zoomToast?.cancel()
            zoomToast = Toast.makeText(this, level.toastLabel, Toast.LENGTH_SHORT).also { it.show() }
        }
        updateRecenterButtonIcon(binding.mapView.getZoomLevel(), binding.mapView.isFollowing())
        binding.btnPermissions.setOnClickListener {
            requestRequiredPermissions()
        }
    }

    private fun setupDrawerMenu() {
        binding.btnViewProfile.setOnClickListener {
            closeSideMenu()
            showSettingsDialog()
        }
        binding.menuSettings.setOnClickListener {
            closeSideMenu()
            showSettingsDialog()
        }
        binding.menuPowerOff.setOnClickListener {
            closeSideMenu()
            ConvoyApp.instance.stopActiveSession("USER_POWER_OFF")
            com.convoy.auto.service.ConvoyForegroundService.stop(this)
            finishAndRemoveTask()
        }

        binding.menuScheduleTrip.setOnClickListener {
            closeSideMenu()
            cashSheetsController.showScheduleTripSheet()
        }
        binding.menuRegisterIncome.setOnClickListener {
            closeSideMenu()
            cashSheetsController.showRegisterMovementSheet(isIncome = true)
        }
        binding.menuRegisterExpense.setOnClickListener {
            closeSideMenu()
            cashSheetsController.showRegisterMovementSheet(isIncome = false)
        }
        binding.menuMovements.setOnClickListener {
            closeSideMenu()
            cashSheetsController.showMovementsSheet()
        }
    }

    private fun setupCarConnectionObserver() {
        val carConnection = CarConnection(this)
        carConnection.type.observe(this) { connectionType ->
            if (connectionType == CarConnection.CONNECTION_TYPE_PROJECTION) {
                com.convoy.auto.service.ConvoyForegroundService.start(this)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupPttTouchButton() {
        binding.btnPhonePtt.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (hasPermissions()) {
                        audioManager.startPttTransmission()
                        binding.btnPhonePtt.backgroundTintList =
                            ContextCompat.getColorStateList(this, R.color.ptt_coral)
                    } else {
                        requestRequiredPermissions()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (audioManager.isTransmitting()) {
                        audioManager.stopPttTransmission()
                        binding.btnPhonePtt.backgroundTintList =
                            ContextCompat.getColorStateList(this, R.color.ptt_crimson)
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun refreshDrawerProfile() {
        binding.tvDrawerInitials.text = hub.getInitials()
        binding.tvDrawerName.text = hub.myUserName
        val idPart = when {
            hub.myPlate.isNotBlank() -> "Placa ${hub.myPlate}"
            hub.myPin.isNotBlank() -> "PIN ${hub.myPin}"
            else -> "Sin placa/PIN"
        }
        val avatarLabel = VehicleAvatar.fromId(hub.myAvatarId).displayName
        binding.tvDrawerPlate.text = "$idPart • $avatarLabel"
    }

    private fun refreshMuteIcon() {
        binding.btnMuteAudio.setImageResource(
            if (hub.isAudioMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on
        )
    }

    private fun refreshStatusPills() {
        binding.tvRoomCountBadge.text = hub.totalRoomParticipants.toString()
    }

    private fun updatePermissionsButtonVisibility() {
        binding.btnPermissions.visibility = if (hasPermissions()) View.GONE else View.VISIBLE
    }

    private fun hasPermissions(): Boolean {
        val mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
        val loc = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        return mic == PackageManager.PERMISSION_GRANTED && loc == PackageManager.PERMISSION_GRANTED
    }

    private fun requestRequiredPermissions() {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun showQuickActionsDialog() {
        val options = listOf(
            "📍  Marcar sitio de interés aquí" to { showAddFavoritePlaceDialog(hub.myLatitude, hub.myLongitude) },
            "🚛  Icono de vehículo (Avatar)" to { showVehicleAvatarPickerDialog(showBack = true, onBack = { showQuickActionsDialog() }) {} },
            "👥  Participantes en sala (${hub.totalRoomParticipants})" to { showPaginatedParticipantsDialog(1, showBack = true) },
            "⚙️  Ajustes de Perfil, Sala y Servidor" to { showSettingsDialog(showBack = true, onBack = { showQuickActionsDialog() }) }
        )

        WazeSheetHelper.show(this, title = "Convoy • Sala ${hub.wsClient.roomCode}") { dialog, body ->
            options.forEachIndexed { index, (label, action) ->
                val row = TextView(this).apply {
                    text = label
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    setPadding(
                        WazeSheetHelper.dp(this@MainActivity, 4),
                        WazeSheetHelper.dp(this@MainActivity, 16),
                        WazeSheetHelper.dp(this@MainActivity, 4),
                        WazeSheetHelper.dp(this@MainActivity, 16)
                    )
                    setOnClickListener {
                        dialog.dismiss()
                        action()
                    }
                }
                body.addView(row)
                if (index < options.lastIndex) {
                    body.addView(WazeSheetHelper.divider(this))
                }
            }
        }
    }

    private fun showVehicleAvatarPickerDialog(
        showBack: Boolean = true,
        onBack: (() -> Unit)? = null,
        onPicked: (VehicleAvatar) -> Unit
    ) {
        val currentAvatar = VehicleAvatar.fromId(hub.myAvatarId)
        WazeSheetHelper.show(this, title = "Icono de vehículo", showBack = showBack, onBack = onBack) { dialog, body ->
            VehicleAvatar.entries.forEachIndexed { index, avatar ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(
                        WazeSheetHelper.dp(this@MainActivity, 8),
                        WazeSheetHelper.dp(this@MainActivity, 12),
                        WazeSheetHelper.dp(this@MainActivity, 8),
                        WazeSheetHelper.dp(this@MainActivity, 12)
                    )
                    setBackgroundColor(
                        if (avatar == currentAvatar) Color.parseColor("#2A3544") else Color.TRANSPARENT
                    )
                }

                val preview = AvatarPreviewView(this, avatar).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        WazeSheetHelper.dp(this@MainActivity, 48),
                        WazeSheetHelper.dp(this@MainActivity, 48)
                    )
                }
                val textCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = WazeSheetHelper.dp(this@MainActivity, 16)
                    }
                }
                textCol.addView(TextView(this).apply {
                    text = avatar.displayName
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
                textCol.addView(TextView(this).apply {
                    text = avatar.subtitle
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
                    textSize = 12f
                })

                row.addView(preview)
                row.addView(textCol)
                row.setOnClickListener {
                    hub.saveAvatarId(avatar.id)
                    refreshDrawerProfile()
                    onPicked(avatar)
                    Toast.makeText(this, "Avatar: ${avatar.displayName}", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
                body.addView(row)
                if (index < VehicleAvatar.entries.lastIndex) {
                    body.addView(WazeSheetHelper.divider(this))
                }
            }
        }
    }

    private fun showAddFavoritePlaceDialog(lat: Double, lng: Double) {
        val categories = PlaceCategory.entries
        var selectedCategory = categories[0]

        WazeSheetHelper.show(this, title = "Marcar sitio de interés") { dialog, body ->
            body.addView(TextView(this).apply {
                text = "Visible en el mapa para todos • ${String.format("%.5f, %.5f", lat, lng)}"
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.waze_cyan))
                textSize = 12f
            })

            body.addView(WazeSheetHelper.label(this, "Categoría del globo"))
            val catRows = mutableListOf<LinearLayout>()
            fun refreshCategorySelection() {
                catRows.forEachIndexed { idx, row ->
                    val selected = categories[idx] == selectedCategory
                    row.setBackgroundColor(if (selected) Color.parseColor("#2A3544") else Color.TRANSPARENT)
                }
            }
            categories.forEach { cat ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(
                        WazeSheetHelper.dp(this@MainActivity, 12),
                        WazeSheetHelper.dp(this@MainActivity, 12),
                        WazeSheetHelper.dp(this@MainActivity, 12),
                        WazeSheetHelper.dp(this@MainActivity, 12)
                    )
                }
                val dot = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        WazeSheetHelper.dp(this@MainActivity, 14),
                        WazeSheetHelper.dp(this@MainActivity, 14)
                    )
                    background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_waze_circle)
                    backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor(cat.colorHex))
                }
                val tv = TextView(this).apply {
                    text = cat.displayName
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    setPadding(WazeSheetHelper.dp(this@MainActivity, 12), 0, 0, 0)
                }
                row.addView(dot)
                row.addView(tv)
                row.setOnClickListener {
                    selectedCategory = cat
                    refreshCategorySelection()
                }
                catRows.add(row)
                body.addView(row)
                body.addView(WazeSheetHelper.divider(this))
            }
            refreshCategorySelection()

            body.addView(WazeSheetHelper.label(this, "Nombre del sitio"))
            val etTitle = WazeSheetHelper.input(this, "Ej. Parador El Camino")
            body.addView(etTitle)

            body.addView(WazeSheetHelper.label(this, "Nota opcional"))
            val etNote = WazeSheetHelper.input(this, "Ej. Parqueadero amplio para tractomulas")
            body.addView(etNote)

            body.addView(WazeSheetHelper.pillButton(this, "Publicar globo para todos", R.color.waze_green) {
                val title = etTitle.text.toString().trim().ifEmpty { selectedCategory.displayName }
                val note = etNote.text.toString().trim()
                hub.wsClient.sendAddPlace(selectedCategory, title, note, lat, lng)
                Toast.makeText(this, "Sitio publicado: $title", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            })
        }
    }

    private fun showPlaceDetailDialog(place: FavoritePlace) {
        val distMeters = FloatArray(1)
        android.location.Location.distanceBetween(
            hub.myLatitude, hub.myLongitude,
            place.latitude, place.longitude,
            distMeters
        )
        val distLabel = if (distMeters[0] >= 1000f) {
            String.format("%.1f km", distMeters[0] / 1000f)
        } else {
            "${distMeters[0].toInt()} m"
        }

        WazeSheetHelper.show(this, title = place.title) { dialog, body ->
            body.addView(TextView(this).apply {
                text = place.category.displayName
                setTextColor(Color.parseColor(place.category.colorHex))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            body.addView(TextView(this).apply {
                text = "Distancia: $distLabel  •  Marcado por ${place.createdBy}"
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
                textSize = 13f
                setPadding(0, WazeSheetHelper.dp(this@MainActivity, 6), 0, WazeSheetHelper.dp(this@MainActivity, 10))
            })
            if (place.note.isNotBlank()) {
                body.addView(TextView(this).apply {
                    text = place.note
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    setPadding(0, 0, 0, WazeSheetHelper.dp(this@MainActivity, 12))
                })
            }
            body.addView(WazeSheetHelper.pillButton(this, "Cerrar", R.color.waze_slate, R.color.white) {
                dialog.dismiss()
            })
        }
    }

    private fun showPaginatedParticipantsDialog(page: Int, showBack: Boolean = false) {
        lateinit var loadingDialog: Dialog
        loadingDialog = WazeSheetHelper.show(
            this,
            title = "Participantes • ${hub.wsClient.roomCode}",
            showBack = showBack,
            onBack = { showQuickActionsDialog() }
        ) { _, body ->
            body.addView(TextView(this).apply {
                text = "Cargando página $page..."
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
                textSize = 14f
            })
        }

        hub.wsClient.fetchParticipantsPage(page = page, limit = 10) { result ->
            if (!loadingDialog.isShowing) return@fetchParticipantsPage
            loadingDialog.dismiss()

            if (result == null) {
                val localList = mutableListOf("${hub.myUserName} (Tú)")
                hub.getPeers().forEach { p ->
                    val tag = if (p.plate.isNotBlank()) " [${p.plate}]" else ""
                    localList.add("${p.name}$tag • ${p.speedKmH} km/h")
                }
                WazeSheetHelper.show(this, title = "Participantes (${localList.size})") { _, body ->
                    localList.forEachIndexed { idx, line ->
                        body.addView(TextView(this).apply {
                            text = line
                            setTextColor(Color.WHITE)
                            textSize = 15f
                            setPadding(0, WazeSheetHelper.dp(this@MainActivity, 12), 0, WazeSheetHelper.dp(this@MainActivity, 12))
                        })
                        if (idx < localList.lastIndex) body.addView(WazeSheetHelper.divider(this))
                    }
                }
                return@fetchParticipantsPage
            }

            WazeSheetHelper.show(
                this,
                title = "Sala ${result.room} (${result.total}) • Pág ${result.page}/${result.totalPages}",
                showBack = showBack,
                onBack = { showQuickActionsDialog() }
            ) { dialog, body ->
                if (result.participants.isEmpty()) {
                    body.addView(TextView(this).apply {
                        text = "No hay participantes conectados todavía."
                        setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
                        textSize = 14f
                    })
                } else {
                    result.participants.forEachIndexed { index, item ->
                        val num = (result.page - 1) * 10 + index + 1
                        val avatar = VehicleAvatar.fromId(item.avatarId)
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, WazeSheetHelper.dp(this@MainActivity, 10), 0, WazeSheetHelper.dp(this@MainActivity, 10))
                        }
                        row.addView(AvatarPreviewView(this, avatar).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                WazeSheetHelper.dp(this@MainActivity, 38),
                                WazeSheetHelper.dp(this@MainActivity, 38)
                            )
                        })
                        val col = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginStart = WazeSheetHelper.dp(this@MainActivity, 12)
                            }
                        }
                        val platePart = if (item.plate.isNotBlank()) " • ${item.plate}" else ""
                        col.addView(TextView(this).apply {
                            text = "$num. ${item.name}$platePart"
                            setTextColor(Color.WHITE)
                            textSize = 15f
                            setTypeface(typeface, android.graphics.Typeface.BOLD)
                        })
                        col.addView(TextView(this).apply {
                            text = "${avatar.displayName} • ${item.speed} km/h"
                            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
                            textSize = 12f
                        })
                        row.addView(col)
                        body.addView(row)
                        if (index < result.participants.lastIndex) {
                            body.addView(WazeSheetHelper.divider(this))
                        }
                    }
                }

                if (result.page > 1) {
                    body.addView(WazeSheetHelper.pillButton(this, "◀ Página anterior", R.color.waze_slate, R.color.white) {
                        dialog.dismiss()
                        showPaginatedParticipantsDialog(result.page - 1, showBack)
                    })
                }
                if (result.page < result.totalPages) {
                    body.addView(WazeSheetHelper.pillButton(this, "Siguiente página ▶") {
                        dialog.dismiss()
                        showPaginatedParticipantsDialog(result.page + 1, showBack)
                    })
                }
            }
        }
    }

    private fun showSettingsDialog(
        showBack: Boolean = true,
        onBack: (() -> Unit)? = { openSideMenu() }
    ) {
        var chosenAvatar = VehicleAvatar.fromId(hub.myAvatarId)

        WazeSheetHelper.show(this, title = "Ajustes", showBack = showBack, onBack = onBack) { dialog, body ->
            body.addView(WazeSheetHelper.label(this, "Nombre del conductor"))
            val etName = WazeSheetHelper.input(this, "Ej. Iván Ricardo", hub.myUserName)
            body.addView(etName)

            body.addView(WazeSheetHelper.label(this, "Placa del vehículo (o usa PIN abajo)"))
            val etPlate = WazeSheetHelper.input(this, "Ej. WXY123", hub.myPlate)
            body.addView(etPlate)

            body.addView(WazeSheetHelper.label(this, "PIN de conductor"))
            val etPin = WazeSheetHelper.input(this, "Ej. 4521", hub.myPin)
            body.addView(etPin)

            lateinit var btnPickAvatar: com.google.android.material.button.MaterialButton
            btnPickAvatar = WazeSheetHelper.pillButton(
                this,
                "Icono de vehículo: ${chosenAvatar.displayName}",
                R.color.waze_slate,
                R.color.waze_cyan
            ) {
                showVehicleAvatarPickerDialog(showBack = true) { picked ->
                    chosenAvatar = picked
                    btnPickAvatar.text = "Icono de vehículo: ${picked.displayName}"
                }
            }
            body.addView(btnPickAvatar)

            body.addView(WazeSheetHelper.label(this, "Sala de Convoy (GENERAL pública por defecto)"))
            val etRoom = WazeSheetHelper.input(this, "GENERAL o código privado", hub.wsClient.roomCode)
            body.addView(etRoom)

            body.addView(WazeSheetHelper.pillButton(this, "Sala Pública", R.color.waze_slate, R.color.white) {
                etRoom.setText("GENERAL")
            })
            body.addView(WazeSheetHelper.pillButton(this, "Crear Convoy Privado", R.color.waze_purple, R.color.white) {
                etRoom.setText("PRIV-" + (1000..9999).random())
            })

            val advancedContainer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }
            advancedContainer.addView(WazeSheetHelper.label(this, "URL / IP del servidor (Opción avanzada)"))
            val etServer = WazeSheetHelper.input(
                this,
                "IP o URL (ej. 190.66.84.199)",
                hub.wsClient.serverUrl,
                android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            )
            advancedContainer.addView(etServer)
            advancedContainer.addView(
                WazeSheetHelper.pillButton(this, "Usar default (${BuildConfig.DEFAULT_SERVER_URL})", R.color.waze_slate, R.color.waze_yellow) {
                    etServer.setText(BuildConfig.DEFAULT_SERVER_URL)
                }
            )

            body.addView(WazeSheetHelper.pillButton(this, "Opción avanzada: URL del server", R.color.waze_slate, R.color.text_secondary) {
                advancedContainer.visibility =
                    if (advancedContainer.visibility == View.GONE) View.VISIBLE else View.GONE
            })
            body.addView(advancedContainer)

            val powerManager = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            val isIgnoringBattery = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M ||
                (powerManager?.isIgnoringBatteryOptimizations(packageName) == true)
            if (!isIgnoringBattery) {
                body.addView(WazeSheetHelper.pillButton(
                    this,
                    "Permitir radio en segundo plano",
                    R.color.waze_slate,
                    R.color.waze_yellow
                ) {
                    try {
                        val intent = android.content.Intent(
                            android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            android.net.Uri.parse("package:$packageName")
                        )
                        startActivity(intent)
                    } catch (_: Exception) {
                        val fallback = android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        startActivity(fallback)
                    }
                })
            }

            body.addView(WazeSheetHelper.pillButton(this, "Guardar", R.color.waze_cyan, R.color.waze_elevated) {
                val name = etName.text.toString().trim().ifEmpty { "Piloto" }
                val plate = etPlate.text.toString().trim()
                val pin = etPin.text.toString().trim()
                val room = etRoom.text.toString().trim().ifEmpty { "GENERAL" }
                val rawServer = etServer.text.toString().trim().ifEmpty { BuildConfig.DEFAULT_SERVER_URL }
                val normalizedServer = ConvoyWebSocketClient.normalizeServerUrl(rawServer)
                val isCustom = normalizedServer != ConvoyWebSocketClient.normalizeServerUrl(BuildConfig.DEFAULT_SERVER_URL)

                hub.saveDriverProfile(name, plate, pin, chosenAvatar.id)
                hub.wsClient.saveConnectionSettings(normalizedServer, room, isCustomServer = isCustom)
                hub.wsClient.isRealModeEnabled = true
                hub.clearSimulatedPeers()
                hub.wsClient.connect(normalizedServer, room)

                refreshDrawerProfile()
                refreshStatusPills()
                Toast.makeText(this, "Conectado a [$room] como $name", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            })
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        hub.removeListener(this)
        ConvoyApp.instance.onPhoneActivityDestroyed()
        if (!BuildConfig.ENABLE_ALWAYS_TRACK &&
            isFinishing &&
            !isChangingConfigurations &&
            !ConvoyApp.instance.hasActivePhoneActivity() &&
            !ConvoyApp.instance.isCarProjected
        ) {
            ConvoyApp.instance.stopActiveSession("PHONE_MAIN_FINISHED")
            com.convoy.auto.service.ConvoyForegroundService.stop(this)
        }
    }

    // Hub Callbacks
    override fun onPeersUpdated(peers: List<ConvoyPeer>) {
        runOnUiThread {
            refreshStatusPills()
            binding.mapView.invalidate()
        }
    }

    override fun onRoomCountUpdated(count: Int) {
        runOnUiThread {
            binding.tvRoomCountBadge.text = count.toString()
        }
    }

    override fun onFavoritePlacesUpdated(places: List<FavoritePlace>) {
        runOnUiThread { binding.mapView.invalidate() }
    }

    override fun onCashSummaryUpdated(summary: CashSummary) {
        runOnUiThread {
            binding.tvCashOnBoard.text = CopFormatter.format(summary.cashOnBoard)
            val syncSuffix = if (summary.pendingSyncCount > 0) " • ${summary.pendingSyncCount} por sync" else ""
            val tripPrefix = summary.activeTrip?.let { "${it.routeLabel} • " } ?: ""
            binding.tvTripSpent.text = "${tripPrefix}Gastado en viaje: ${CopFormatter.format(summary.tripSpent)}$syncSuffix"
        }
    }

    override fun onPeerTransmissionStateChanged(peer: ConvoyPeer, isTalking: Boolean) {
        runOnUiThread { binding.mapView.invalidate() }
    }

    override fun onIncomingAudioPacket(packet: PttAudioPacket) {}

    override fun onMyLocationUpdated(lat: Double, lng: Double, bearing: Float) {
        runOnUiThread {
            binding.tvSpeed.text = "${hub.mySpeedKmH}"
            binding.mapView.invalidate()
        }
    }

    private class AvatarPreviewView(
        context: Context,
        private val avatar: VehicleAvatar
    ) : View(context) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            ConvoyMapArtwork.drawVehicleAvatar(
                canvas = canvas,
                cx = width / 2f,
                cy = height / 2f,
                bearing = 0f,
                avatar = avatar,
                isTalking = false,
                pulsePhase = 0f,
                scale = 1.15f,
                isSelf = false
            )
        }
    }
}

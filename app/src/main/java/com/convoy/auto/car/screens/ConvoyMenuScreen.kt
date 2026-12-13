package com.convoy.auto.car.screens

import android.graphics.Color
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.convoy.auto.ConvoyApp
import com.convoy.auto.R
import com.convoy.auto.cash.CashSummary
import com.convoy.auto.cash.CopFormatter
import com.convoy.auto.map.FavoritePlace
import com.convoy.auto.network.ConvoyPeer
import com.convoy.auto.network.ConvoyRealtimeHub
import com.convoy.auto.ptt.PttAudioPacket

class ConvoyMenuScreen(
    carContext: CarContext,
    private val onFocusLocation: ((Double, Double) -> Unit)? = null
) : Screen(carContext), ConvoyRealtimeHub.HubListener, DefaultLifecycleObserver {

    private val hub = ConvoyApp.instance.hub

    init {
        lifecycle.addObserver(this)
        hub.addListener(this)
    }

    override fun onGetTemplate(): Template {
        val summary = hub.cashClient.getCurrentSummary()
        val cyan = CarColor.createCustom(Color.parseColor("#33CCFF"), Color.parseColor("#33CCFF"))
        val green = CarColor.createCustom(Color.parseColor("#00D664"), Color.parseColor("#00D664"))
        val yellow = CarColor.createCustom(Color.parseColor("#FECA14"), Color.parseColor("#FECA14"))
        val coral = CarColor.createCustom(Color.parseColor("#FE5F55"), Color.parseColor("#FE5F55"))

        val driverLabel = if (hub.myPlate.isNotBlank()) {
            "${hub.myUserName} • ${hub.myPlate}"
        } else {
            hub.myUserName
        }
        val cashLine = "A bordo: ${CopFormatter.format(summary.cashOnBoard)} • Gasto: ${CopFormatter.format(summary.tripSpent)}"

        val listBuilder = ItemList.Builder()

        // 1. Conductor y caja (resumen seguro en conducción)
        val profileRowBuilder = Row.Builder()
            .setTitle(driverLabel)
            .addText(cashLine)
            .setImage(
                CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_convoy_car))
                    .setTint(cyan)
                    .build()
            )
        summary.activeTrip?.let { trip ->
            profileRowBuilder.addText("Viaje: ${trip.routeLabel}")
        }
        listBuilder.addItem(profileRowBuilder.build())

        // 2. Sala de radio actual
        listBuilder.addItem(
            Row.Builder()
                .setTitle("Sala: ${hub.wsClient.roomCode}")
                .addText("${hub.totalRoomParticipants} conectados • Toca para cambiar")
                .setImage(
                    CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_audio_music))
                        .setTint(cyan)
                        .build()
                )
                .setOnClickListener {
                    screenManager.push(CarRoomsScreen(carContext))
                }
                .build()
        )

        // 3. Miembros del Convoy
        listBuilder.addItem(
            Row.Builder()
                .setTitle("Miembros del Convoy (${hub.getPeers().size})")
                .addText("Ver vehículos, velocidad y distancia")
                .setImage(
                    CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_group_peers))
                        .setTint(green)
                        .build()
                )
                .setOnClickListener {
                    screenManager.push(PeersListScreen(carContext, onFocusLocation))
                }
                .build()
        )

        // 4. Sitios en ruta
        listBuilder.addItem(
            Row.Builder()
                .setTitle("Sitios en ruta (${hub.getFavoritePlaces().size})")
                .addText("Comederos, hoteles, talleres y montallantas")
                .setImage(
                    CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_place_pin))
                        .setTint(yellow)
                        .build()
                )
                .setOnClickListener {
                    screenManager.push(CarPlacesScreen(carContext, onFocusLocation))
                }
                .build()
        )

        // 5. Audio de radio PTT
        val isMuted = hub.isAudioMuted
        listBuilder.addItem(
            Row.Builder()
                .setTitle(if (isMuted) "Audio de radio: Silenciado" else "Audio de radio: Activo")
                .addText(if (isMuted) "Toca para escuchar la radio PTT" else "Toca para silenciar la radio")
                .setImage(
                    CarIcon.Builder(
                        IconCompat.createWithResource(
                            carContext,
                            if (isMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on
                        )
                    )
                        .setTint(if (isMuted) coral else green)
                        .build()
                )
                .setOnClickListener {
                    hub.setAudioMuted(!isMuted)
                    invalidate()
                }
                .build()
        )

        return ListTemplate.Builder()
            .setTitle("Convoy")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }

    override fun onCashSummaryUpdated(summary: CashSummary) {
        invalidate()
    }

    override fun onPeersUpdated(peers: List<ConvoyPeer>) {
        invalidate()
    }

    override fun onRoomCountUpdated(count: Int) {
        invalidate()
    }

    override fun onFavoritePlacesUpdated(places: List<FavoritePlace>) {
        invalidate()
    }

    override fun onPeerTransmissionStateChanged(peer: ConvoyPeer, isTalking: Boolean) {}
    override fun onIncomingAudioPacket(packet: PttAudioPacket) {}
    override fun onMyLocationUpdated(lat: Double, lng: Double, bearing: Float) {}

    override fun onDestroy(owner: LifecycleOwner) {
        hub.removeListener(this)
    }
}

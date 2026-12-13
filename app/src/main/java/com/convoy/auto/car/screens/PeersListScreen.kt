package com.convoy.auto.car.screens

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
import com.convoy.auto.network.ConvoyPeer
import com.convoy.auto.network.ConvoyRealtimeHub

class PeersListScreen(
    carContext: CarContext,
    private val onSelectPeer: ((Double, Double) -> Unit)? = null
) : Screen(carContext), ConvoyRealtimeHub.HubListener, DefaultLifecycleObserver {

    private val hub = ConvoyApp.instance.hub

    init {
        lifecycle.addObserver(this)
        hub.addListener(this)
    }

    override fun onGetTemplate(): Template {
        val listBuilder = ItemList.Builder()
            .setNoItemsMessage(carContext.getString(R.string.no_peers_connected))

        val peers = hub.getPeers()
            .sortedBy { it.distanceTo(hub.myLatitude, hub.myLongitude) }
            .take(6)

        for (peer in peers) {
            val distMeters = peer.distanceTo(hub.myLatitude, hub.myLongitude)

            val statusText = if (peer.isTalking) {
                "🔴 Transmitiendo por voz PTT"
            } else {
                "${peer.speedKmH} km/h • ${peer.vehicleType}"
            }

            val iconRes = if (peer.isTalking) R.drawable.ic_mic_active else R.drawable.ic_convoy_car
            val iconColor = if (peer.isTalking) CarColor.RED else CarColor.GREEN

            val row = Row.Builder()
                .setTitle(peer.name)
                .addText(statusText)
                .addText("Distancia: ${(distMeters / 1000f).let { String.format("%.1f km", it) }}")
                .setImage(
                    CarIcon.Builder(IconCompat.createWithResource(carContext, iconRes))
                        .setTint(iconColor)
                        .build()
                )
                .setOnClickListener {
                    onSelectPeer?.invoke(peer.latitude, peer.longitude)
                    screenManager.pop()
                }
                .build()

            listBuilder.addItem(row)
        }

        return ListTemplate.Builder()
            .setTitle(carContext.getString(R.string.title_peers_screen))
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }

    override fun onPeersUpdated(peers: List<ConvoyPeer>) {
        invalidate()
    }

    override fun onPeerTransmissionStateChanged(peer: ConvoyPeer, isTalking: Boolean) {
        invalidate()
    }

    override fun onIncomingAudioPacket(packet: com.convoy.auto.ptt.PttAudioPacket) {}

    override fun onMyLocationUpdated(lat: Double, lng: Double, bearing: Float) {}

    override fun onDestroy(owner: LifecycleOwner) {
        hub.removeListener(this)
    }
}

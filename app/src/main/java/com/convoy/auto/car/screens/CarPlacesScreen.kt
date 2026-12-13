package com.convoy.auto.car.screens

import android.graphics.Color
import android.location.Location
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
import com.convoy.auto.map.FavoritePlace
import com.convoy.auto.network.ConvoyPeer
import com.convoy.auto.network.ConvoyRealtimeHub
import com.convoy.auto.ptt.PttAudioPacket

class CarPlacesScreen(
    carContext: CarContext,
    private val onSelectPlace: ((Double, Double) -> Unit)? = null
) : Screen(carContext), ConvoyRealtimeHub.HubListener, DefaultLifecycleObserver {

    private val hub = ConvoyApp.instance.hub

    init {
        lifecycle.addObserver(this)
        hub.addListener(this)
    }

    override fun onGetTemplate(): Template {
        val listBuilder = ItemList.Builder()
            .setNoItemsMessage("No hay sitios registrados en el mapa.")

        val sortedPlaces = hub.getFavoritePlaces()
            .sortedBy { distanceMeters(hub.myLatitude, hub.myLongitude, it.latitude, it.longitude) }
            .take(6)

        for (place in sortedPlaces) {
            val distMeters = distanceMeters(hub.myLatitude, hub.myLongitude, place.latitude, place.longitude)
            val distText = if (distMeters < 1000f) {
                "${distMeters.toInt()} m"
            } else {
                String.format("%.1f km", distMeters / 1000f)
            }
            val categoryColor = Color.parseColor(place.category.colorHex)
            val detailLine = if (place.note.isNotBlank()) {
                "${place.category.displayName} • $distText • ${place.note}"
            } else {
                "${place.category.displayName} • $distText"
            }

            val row = Row.Builder()
                .setTitle(place.title.ifBlank { place.category.displayName })
                .addText(detailLine)
                .setImage(
                    CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_place_pin))
                        .setTint(CarColor.createCustom(categoryColor, categoryColor))
                        .build()
                )
                .setOnClickListener {
                    onSelectPlace?.invoke(place.latitude, place.longitude)
                    screenManager.pop()
                }
                .build()

            listBuilder.addItem(row)
        }

        return ListTemplate.Builder()
            .setTitle("Sitios en ruta")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }

    private fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, results)
        return results[0]
    }

    override fun onFavoritePlacesUpdated(places: List<FavoritePlace>) {
        invalidate()
    }

    override fun onPeersUpdated(peers: List<ConvoyPeer>) {}
    override fun onPeerTransmissionStateChanged(peer: ConvoyPeer, isTalking: Boolean) {}
    override fun onIncomingAudioPacket(packet: PttAudioPacket) {}
    override fun onMyLocationUpdated(lat: Double, lng: Double, bearing: Float) {}

    override fun onDestroy(owner: LifecycleOwner) {
        hub.removeListener(this)
    }
}

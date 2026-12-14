package com.convoy.auto.car.screens

import android.graphics.Color
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import com.convoy.auto.ConvoyApp
import com.convoy.auto.R

class CarRoomsScreen(carContext: CarContext) : Screen(carContext) {

    private val hub = ConvoyApp.instance.hub

    override fun onGetTemplate(): Template {
        val activeRoom = hub.wsClient.roomCode
        val candidateRooms = linkedSetOf(activeRoom, "GENERAL", "RUTA-SUR", "CARGA-1", "AUXILIO")
            .take(6)

        val listBuilder = ItemList.Builder()
        val cyan = CarColor.createCustom(Color.parseColor("#33CCFF"), Color.parseColor("#33CCFF"))
        val slate = CarColor.createCustom(Color.parseColor("#9CA3AF"), Color.parseColor("#9CA3AF"))

        for (room in candidateRooms) {
            val isActive = room.equals(activeRoom, ignoreCase = true)
            val subtitle = if (isActive) {
                "✓ Sala activa • ${hub.totalRoomParticipants} conectados"
            } else if (room == "GENERAL") {
                "Sala pública principal"
            } else {
                "Canal rápido de convoy"
            }

            val row = Row.Builder()
                .setTitle(room)
                .addText(subtitle)
                .setImage(
                    CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_audio_music))
                        .setTint(if (isActive) cyan else slate)
                        .build()
                )
                .setOnClickListener {
                    if (!isActive) {
                        hub.wsClient.switchRoom(room)
                        carContext.getCarService(AppManager::class.java).showToast(
                            "Cambiando a sala $room",
                            CarToast.LENGTH_SHORT
                        )
                    }
                    screenManager.pop()
                }
                .build()

            listBuilder.addItem(row)
        }

        return ListTemplate.Builder()
            .setTitle("Salas de Radio")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}

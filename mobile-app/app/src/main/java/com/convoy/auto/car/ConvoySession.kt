package com.convoy.auto.car

import android.content.Intent
import androidx.car.app.Screen
import androidx.car.app.Session
import com.convoy.auto.car.screens.CarMapScreen

class ConvoySession : Session() {

    override fun onCreateScreen(intent: Intent): Screen {
        return CarMapScreen(carContext)
    }
}

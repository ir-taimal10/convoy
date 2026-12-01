package com.convoy.auto.network

import android.graphics.Color

data class ConvoyPeer(
    val id: String,
    val name: String,
    var latitude: Double,
    var longitude: Double,
    var bearing: Float = 0f,
    var speedKmH: Int = 45,
    val color: Int = Color.parseColor("#00E676"),
    var isTalking: Boolean = false,
    var lastVoiceTimeMs: Long = 0L,
    val vehicleType: String = "Auto"
) {
    fun distanceTo(myLat: Double, myLng: Double): Float {
        val results = FloatArray(1)
        android.location.Location.distanceBetween(myLat, myLng, latitude, longitude, results)
        return results[0]
    }
}

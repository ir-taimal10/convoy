package com.convoy.auto.map

import androidx.annotation.DrawableRes
import com.convoy.auto.R

/**
 * 3-step zoom preset cycled by the recenter/zoom map control:
 * LOCAL (~4 blocks) -> CITY (~20 km) -> COUNTRY (full country).
 */
enum class MapZoomLevel(
    val phoneZoom: Int,
    val defaultPhoneScale: Float,
    val carZoom: Int,
    val toastLabel: String,
    val actionDescription: String,
    @DrawableRes val iconRes: Int
) {
    LOCAL(
        phoneZoom = 18,
        defaultPhoneScale = 1.0f,
        carZoom = 17,
        toastLabel = "Zoom local",
        actionDescription = "Centrar en zona local",
        iconRes = R.drawable.ic_my_location
    ),
    CITY(
        phoneZoom = 13,
        defaultPhoneScale = 1.0f,
        carZoom = 13,
        toastLabel = "Zoom ciudad (20 km)",
        actionDescription = "Ver ciudad completa",
        iconRes = R.drawable.ic_zoom_city
    ),
    COUNTRY(
        phoneZoom = 8,
        defaultPhoneScale = 1.0f,
        carZoom = 8,
        toastLabel = "Zoom país",
        actionDescription = "Ver mapa del país",
        iconRes = R.drawable.ic_zoom_country
    );

    fun next(): MapZoomLevel = when (this) {
        LOCAL -> CITY
        CITY -> COUNTRY
        COUNTRY -> LOCAL
    }

    companion object {
        fun nextActionFor(current: MapZoomLevel, isFollowing: Boolean): MapZoomLevel {
            return if (!isFollowing) LOCAL else current.next()
        }
    }
}

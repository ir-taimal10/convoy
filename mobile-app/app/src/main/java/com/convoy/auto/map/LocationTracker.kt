package com.convoy.auto.map

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.convoy.auto.network.ConvoyRealtimeHub
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * Tracks real device GPS location using FusedLocationProviderClient + LocationManager.
 * Automatically synchronizes with ConvoyRealtimeHub so map centers on the user's real city
 * and tracks movement continuously.
 */
class LocationTracker(
    private val context: Context,
    private val hub: ConvoyRealtimeHub
) {
    private var fusedClient: FusedLocationProviderClient? = null
    private var locationManager: LocationManager? = null
    private var isTracking = false

    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            processLocation(location)
        }
    }

    private val legacyListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            processLocation(location)
        }
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    @SuppressLint("MissingPermission")
    fun startTracking() {
        if (isTracking) return
        isTracking = true
        android.util.Log.i("LocationTracker", "startTracking initiated")

        try {
            fusedClient = LocationServices.getFusedLocationProviderClient(context)
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500)
                .setMinUpdateIntervalMillis(1000)
                .setMinUpdateDistanceMeters(0f) // update continuously even when stationary
                .build()

            fusedClient?.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())

            // Also get last known location immediately
            fusedClient?.lastLocation?.addOnSuccessListener { loc ->
                if (loc != null) {
                    android.util.Log.i("LocationTracker", "FusedClient got immediate lastLocation: ${loc.latitude}, ${loc.longitude}")
                    processLocation(loc)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Secondary fallback to platform LocationManager
        try {
            locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

            // Try getting immediate last known location from platform providers
            val lastGps = try { locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER) } catch (e: SecurityException) { null }
            val lastNet = try { locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) } catch (e: SecurityException) { null }
            val best = lastGps ?: lastNet
            if (best != null) {
                android.util.Log.i("LocationTracker", "Platform got immediate lastLocation: ${best.latitude}, ${best.longitude}")
                processLocation(best)
            }

            if (locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) {
                locationManager?.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1500L,
                    0f,
                    legacyListener,
                    Looper.getMainLooper()
                )
            }
            if (locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true) {
                locationManager?.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    1500L,
                    0f,
                    legacyListener,
                    Looper.getMainLooper()
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }


    fun stopTracking() {
        if (!isTracking) return
        isTracking = false
        try {
            fusedClient?.removeLocationUpdates(fusedCallback)
            locationManager?.removeUpdates(legacyListener)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private var lastLoggedTimeMs = 0L
    private var lastLoggedSpeed = -1

    private fun processLocation(loc: Location) {
        val speedKmH = (loc.speed * 3.6f).toInt()
        val bearing = if (loc.hasBearing()) loc.bearing else hub.myBearing
        val now = System.currentTimeMillis()

        // Log to structured diagnostic log periodically (every 5 seconds) or on significant speed change (> 10 km/h)
        if (now - lastLoggedTimeMs > 5000 || kotlin.math.abs(speedKmH - lastLoggedSpeed) >= 10) {
            lastLoggedTimeMs = now
            lastLoggedSpeed = speedKmH
            com.convoy.auto.diagnostic.ConvoyLogger.d(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_GPS,
                "FIX",
                "lat=${String.format(java.util.Locale.US, "%.5f", loc.latitude)}, lng=${String.format(java.util.Locale.US, "%.5f", loc.longitude)}, speed=$speedKmH km/h, prov=${loc.provider}"
            )
        }

        hub.onRealGpsUpdate(
            lat = loc.latitude,
            lng = loc.longitude,
            bearing = bearing,
            speed = speedKmH
        )
    }
}

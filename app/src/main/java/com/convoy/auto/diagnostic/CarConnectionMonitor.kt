package com.convoy.auto.diagnostic

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.car.app.connection.CarConnection

/**
 * Monitors the Android Auto projection connection state continuously.
 * Logs vehicle connection/disconnection events even when the phone is locked.
 */
class CarConnectionMonitor(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var carConnection: CarConnection? = null
    private var lastKnownType = -1

    fun start() {
        mainHandler.post {
            try {
                carConnection = CarConnection(context)
                carConnection?.type?.observeForever { connectionType ->
                    if (connectionType == lastKnownType) return@observeForever
                    lastKnownType = connectionType

                    when (connectionType) {
                        CarConnection.CONNECTION_TYPE_NOT_CONNECTED -> {
                            ConvoyLogger.i(
                                ConvoyLogger.SYS_AA,
                                "DISCONNECTED",
                                "Vehicle disconnected / Projection inactive"
                            )
                        }
                        CarConnection.CONNECTION_TYPE_PROJECTION -> {
                            ConvoyLogger.i(
                                ConvoyLogger.SYS_AA,
                                "CONNECTED",
                                "Android Auto projection ACTIVE (Phone projected to car console display)"
                            )
                            // Ensure foreground service is running to avoid Samsung MARs freeze
                            com.convoy.auto.service.ConvoyForegroundService.start(context)
                        }
                        CarConnection.CONNECTION_TYPE_NATIVE -> {
                            ConvoyLogger.i(
                                ConvoyLogger.SYS_AA,
                                "NATIVE_AAOS",
                                "Android Automotive OS native head unit connected"
                            )
                        }
                        else -> {
                            ConvoyLogger.i(
                                ConvoyLogger.SYS_AA,
                                "STATE_CHANGE",
                                "Connection type changed to: $connectionType"
                            )
                        }
                    }
                }
                ConvoyLogger.i(ConvoyLogger.SYS_AA, "MONITOR_INIT", "CarConnection observer registered")
            } catch (e: Exception) {
                ConvoyLogger.e(ConvoyLogger.SYS_AA, "INIT_ERROR", "Failed to observe CarConnection", e)
            }
        }
    }
}

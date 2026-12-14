package com.convoy.auto.car

import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator

/**
 * Entry-point Service for Android Auto.
 * Identified by action androidx.car.app.CarAppService in AndroidManifest.xml.
 */
class ConvoyCarAppService : CarAppService() {

    override fun onCreate() {
        super.onCreate()
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_CAR_SVC,
            "SVC_CREATE",
            "ConvoyCarAppService process started by Android Auto Host"
        )
    }

    override fun createHostValidator(): HostValidator {
        // Allows connection from Android Auto Desktop Head Unit (DHU),
        // Google Automotive OS emulators, and physical car head units.
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_CAR_SVC,
            "HOST_VALIDATE",
            "HostValidator returning ALLOW_ALL_HOSTS_VALIDATOR"
        )
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(): Session {
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_CAR_SVC,
            "SESSION_CREATE",
            "Creating ConvoySession and starting Foreground Keep-Alive"
        )
        (applicationContext as? com.convoy.auto.ConvoyApp)?.startActiveSession("CAR_SESSION_CREATE")
        com.convoy.auto.service.ConvoyForegroundService.start(applicationContext)
        return ConvoySession()
    }

    override fun onDestroy() {
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_CAR_SVC,
            "SVC_DESTROY",
            "ConvoyCarAppService being destroyed by Android Auto Host (keeping background radio active)"
        )
        super.onDestroy()
    }
}

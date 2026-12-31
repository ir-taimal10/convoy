package com.convoy.auto.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.convoy.auto.BuildConfig
import com.convoy.auto.ConvoyApp
import com.convoy.auto.R
import com.convoy.auto.diagnostic.ConvoyLogger
import com.convoy.auto.phone.MainActivity

/**
 * Foreground Service keeping Convoy radio WebSocket, PCM audio playback,
 * and GPS tracking alive when switching apps or locking the phone screen.
 */
class ConvoyForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "convoy_driving_channel"
        const val NOTIFICATION_ID = 7701
        private const val ACTION_START = "com.my.convoy.app.action.START_FOREGROUND"
        private const val ACTION_STOP = "com.my.convoy.app.action.STOP_FOREGROUND"

        fun start(context: Context) {
            try {
                val intent = Intent(context, ConvoyForegroundService::class.java).apply {
                    action = ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                ConvoyLogger.e(ConvoyLogger.SYS_FGS, "FGS_START_ERR", "Unable to start foreground service", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ConvoyForegroundService::class.java))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        acquireLocks()
    }

    private fun acquireLocks() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "ConvoyRadio:BackgroundRadioLock"
            ).apply {
                setReferenceCounted(false)
                acquire(8 * 60 * 60 * 1000L) // 8h driving shift safety cap
            }
            ConvoyLogger.i(ConvoyLogger.SYS_FGS, "WAKELOCK_ACQ", "Partial wake lock acquired")
        } catch (e: Exception) {
            ConvoyLogger.e(ConvoyLogger.SYS_FGS, "WAKELOCK_ERR", "Error acquiring WakeLock", e)
        }

        try {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wifiManager?.createWifiLock(mode, "ConvoyRadio:WifiKeepAlive")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (e: Exception) {
            ConvoyLogger.w(ConvoyLogger.SYS_FGS, "WIFILOCK_ERR", "WifiLock unavailable: ${e.message}")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            ConvoyLogger.i(ConvoyLogger.SYS_FGS, "SERVICE_STOP", "Stopping background radio service")
            (applicationContext as? ConvoyApp)?.stopActiveSession("NOTIFICATION_STOP")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildForegroundNotification()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val types = resolveAllowedServiceTypes()
                startForeground(NOTIFICATION_ID, notification, types)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            ConvoyLogger.i(ConvoyLogger.SYS_FGS, "FGS_ACTIVE", "Radio Foreground Service active")
        } catch (e: SecurityException) {
            // Fallback to mediaPlayback only if Android 14 rejects location/microphone from current state
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } catch (inner: Exception) {
                    ConvoyLogger.e(ConvoyLogger.SYS_FGS, "FGS_FALLBACK_ERR", "Foreground fallback failed", inner)
                }
            }
        }

        return if (BuildConfig.ENABLE_ALWAYS_TRACK) START_STICKY else START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (!BuildConfig.ENABLE_ALWAYS_TRACK) {
            ConvoyLogger.i(
                ConvoyLogger.SYS_FGS,
                "TASK_REMOVED",
                "App task removed with enable.always.track=false; stopping tracking & service"
            )
            (applicationContext as? ConvoyApp)?.stopActiveSession("TASK_REMOVED")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun resolveAllowedServiceTypes(): Int {
        var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }
        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        return types
    }

    private fun buildForegroundNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, ConvoyForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val roomCode = runCatching { ConvoyApp.instance.hub.wsClient.roomCode }.getOrDefault("GENERAL")

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Convoy activo")
            .setContentText("Radio PTT y GPS en segundo plano • Sala $roomCode")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(pendingIntent)
            .addAction(0, "Desconectar", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Convoy Radio en ruta",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantiene el radio PTT escuchando con la pantalla bloqueada o en otras apps"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!BuildConfig.ENABLE_ALWAYS_TRACK) {
            (applicationContext as? ConvoyApp)?.stopActiveSession("SERVICE_DESTROY")
        }
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {}
        try {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (_: Exception) {}
    }
}

package com.convoy.auto.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.convoy.auto.R
import com.convoy.auto.phone.MainActivity

/**
 * Foreground Service that keeps Convoy Auto alive and prioritized
 * while running in Android Auto with the phone screen locked.
 * 
 * Prevents Samsung One UI MARs (Memory & Application Resource System)
 * and Android Doze from throttling GPS (APP_OPS 600000ms pause)
 * or freezing the process during route drives.
 */
class ConvoyForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "convoy_driving_channel"
        const val NOTIFICATION_ID = 7701
        private const val ACTION_START = "com.convoy.auto.action.START_FOREGROUND"
        private const val ACTION_STOP = "com.convoy.auto.action.STOP_FOREGROUND"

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
                e.printStackTrace()
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, ConvoyForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "ConvoyAuto:DrivingKeepAlive"
            ).apply {
                acquire(4 * 60 * 60 * 1000L) // 4 hours max safety timeout
            }
            com.convoy.auto.diagnostic.ConvoyLogger.i(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_FGS,
                "WAKELOCK_ACQ",
                "Partial wake lock acquired (4hr safety cap)"
            )
        } catch (e: Exception) {
            com.convoy.auto.diagnostic.ConvoyLogger.e(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_FGS,
                "WAKELOCK_ERR",
                "Error acquiring WakeLock", e
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            com.convoy.auto.diagnostic.ConvoyLogger.i(
                com.convoy.auto.diagnostic.ConvoyLogger.SYS_FGS,
                "SERVICE_STOP",
                "ACTION_STOP received, removing foreground and stopping service"
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildForegroundNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_FGS,
            "FGS_ACTIVE",
            "Driving Foreground Service running with location|microphone types"
        )

        return START_STICKY
    }

    private fun buildForegroundNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🚗 Convoy Auto en Ruta")
            .setContentText("Sincronización GPS y radio PTT activos en Android Auto")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Convoy Auto - Servicio de Navegación",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantiene activa la conexión en Android Auto y evita cierres en segundo plano"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

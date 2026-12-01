package com.convoy.auto.diagnostic

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Structured Diagnostic Logger for Convoy Auto.
 * 
 * Provides:
 * 1. Unified Logcat tagging under [ConvoyDiag] for fast, noise-free filtering.
 * 2. Persistent file logging at /sdcard/Android/data/com.convoy.auto/files/logs/convoy_route_test.log
 *    so driving sessions can be analyzed after disconnecting from the vehicle even if logcat buffer rolled over.
 * 3. Structured tabular format:
 *    [TIMESTAMP] [SUBSYSTEM] [LEVEL] [EVENT] DETAILS
 */
object ConvoyLogger {

    private const val TAG = "ConvoyDiag"
    private const val MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024L // 5MB max log file

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private var logFile: File? = null
    private var writerThread: HandlerThread? = null
    private var writerHandler: Handler? = null

    // Subsystem Categories
    const val SYS_AA = "AA-PROJ"     // Android Auto connection / projection
    const val SYS_CAR_SVC = "CAR-SVC" // ConvoyCarAppService lifecycle
    const val SYS_SCREEN = "CAR-UI"   // CarMapScreen / Templates
    const val SYS_SURFACE = "CAR-MAP" // Surface renderer / Canvas
    const val SYS_PTT = "PTT-VOICE"   // AudioRecord, AudioFocus, PTT stream
    const val SYS_NET = "WS-RELAY"    // WebSocket client & network switches
    const val SYS_GPS = "GPS-LOC"     // GPS tracking & telemetry
    const val SYS_FGS = "KEEP-ALIVE"  // Foreground service & wakelock

    fun init(context: Context) {
        if (writerThread != null) return

        try {
            val logsDir = context.getExternalFilesDir("logs") ?: File(context.filesDir, "logs")
            if (!logsDir.exists()) logsDir.mkdirs()

            logFile = File(logsDir, "convoy_route_test.log")

            // Rotate if too big
            if (logFile?.exists() == true && (logFile?.length() ?: 0) > MAX_FILE_SIZE_BYTES) {
                val oldFile = File(logsDir, "convoy_route_test.log.old")
                if (oldFile.exists()) oldFile.delete()
                logFile?.renameTo(oldFile)
                logFile = File(logsDir, "convoy_route_test.log")
            }

            writerThread = HandlerThread("ConvoyLogWriter").apply { start() }
            writerHandler = Handler(writerThread!!.looper)

            log(SYS_FGS, "STARTUP", "INFO", "ConvoyLogger initialized. LogFile: ${logFile?.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize ConvoyLogger file writer", e)
        }
    }

    fun i(subsystem: String, event: String, details: String = "") {
        log(subsystem, event, "INFO", details)
    }

    fun d(subsystem: String, event: String, details: String = "") {
        log(subsystem, event, "DEBUG", details)
    }

    fun w(subsystem: String, event: String, details: String = "") {
        log(subsystem, event, "WARN", details)
    }

    fun e(subsystem: String, event: String, details: String = "", throwable: Throwable? = null) {
        val extra = if (throwable != null) {
            val stack = Log.getStackTraceString(throwable)
            if (details.isNotEmpty()) "$details | Exception: $stack" else "Exception: $stack"
        } else {
            details
        }
        log(subsystem, event, "ERROR", extra)
    }

    private fun log(subsystem: String, event: String, level: String, details: String) {
        val now = dateFormat.format(Date())
        val formattedLine = String.format(
            Locale.US,
            "[%s] [%-8s] [%-5s] [%-12s] %s",
            now, subsystem, level, event, details
        )

        // 1. Output to standard logcat
        when (level) {
            "ERROR" -> Log.e(TAG, "[$subsystem] [$event] $details")
            "WARN" -> Log.w(TAG, "[$subsystem] [$event] $details")
            "DEBUG" -> Log.d(TAG, "[$subsystem] [$event] $details")
            else -> Log.i(TAG, "[$subsystem] [$event] $details")
        }

        // 2. Asynchronously flush to persistent disk file
        writerHandler?.post {
            try {
                logFile?.let { file ->
                    FileWriter(file, true).use { fw ->
                        PrintWriter(fw).use { pw ->
                            pw.println(formattedLine)
                        }
                    }
                }
            } catch (ignored: Exception) {
            }
        }
    }

    fun getLogFilePath(): String = logFile?.absolutePath ?: "Unavailable"
}

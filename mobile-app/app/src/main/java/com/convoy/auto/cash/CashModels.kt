package com.convoy.auto.cash

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class CashTrip(
    val tripId: String,
    val driverId: String,
    val origin: String,
    val destination: String,
    val clientName: String = "",
    val freightTotal: Double = 0.0,
    val advanceAmount: Double = 0.0,
    val centralTransferAmount: Double = 0.0,
    val status: String = "ACTIVE",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val closedAt: Long? = null,
    val syncStatus: String = SYNCED
) {
    val routeLabel: String get() = "$origin → $destination"

    companion object {
        const val PENDING = "PENDING"
        const val SYNCED = "SYNCED"
    }
}

data class CashMovement(
    val movementId: String,
    val clientTempId: String,
    val tripId: String = "",
    val tripRoute: String = "",
    val driverId: String,
    val type: String, // INCOME | EXPENSE
    val category: String,
    val amount: Double,
    val description: String = "",
    val localReceiptPath: String = "",
    val receiptUrl: String = "",
    val createdBy: String = "DRIVER",
    val createdAt: Long = System.currentTimeMillis(),
    val syncStatus: String = CashTrip.SYNCED
)

data class CashSummary(
    val driverId: String,
    val cashOnBoard: Double = 0.0,
    val tripSpent: Double = 0.0,
    val activeTrip: CashTrip? = null,
    val pendingSyncCount: Int = 0
)

data class PagedMovements(
    val items: List<CashMovement>,
    val page: Int,
    val limit: Int,
    val total: Int,
    val totalPages: Int,
    val fromServer: Boolean = false
)

object CopFormatter {
    private val symbols = DecimalFormatSymbols(Locale("es", "CO")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val formatter = DecimalFormat("#,##0", symbols)
    private val dateFormat = SimpleDateFormat("dd MMM HH:mm", Locale("es", "CO"))

    fun format(amount: Double): String {
        val rounded = amount.roundToLong()
        val formatted = formatter.format(abs(rounded))
        return if (rounded < 0) "-$$formatted" else "$$formatted"
    }

    fun formatDate(timestampMs: Long): String {
        return dateFormat.format(Date(timestampMs))
    }

    fun parseAmount(raw: String): Double {
        val digitsOnly = raw.trim().replace(Regex("[^0-9]"), "")
        return digitsOnly.toDoubleOrNull() ?: 0.0
    }
}

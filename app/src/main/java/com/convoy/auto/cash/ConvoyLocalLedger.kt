package com.convoy.auto.cash

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class ConvoyLocalLedger(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    "convoy_cash_v1.db",
    null,
    1
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS trips (
                trip_id TEXT PRIMARY KEY,
                driver_id TEXT NOT NULL,
                origin TEXT NOT NULL,
                destination TEXT NOT NULL,
                client_name TEXT DEFAULT '',
                freight_total REAL DEFAULT 0,
                advance_amount REAL DEFAULT 0,
                central_transfer_amount REAL DEFAULT 0,
                status TEXT NOT NULL DEFAULT 'ACTIVE',
                notes TEXT DEFAULT '',
                created_at INTEGER NOT NULL,
                closed_at INTEGER,
                sync_status TEXT NOT NULL DEFAULT 'SYNCED'
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS movements (
                movement_id TEXT PRIMARY KEY,
                client_temp_id TEXT UNIQUE NOT NULL,
                trip_id TEXT DEFAULT '',
                trip_route TEXT DEFAULT '',
                driver_id TEXT NOT NULL,
                type TEXT NOT NULL,
                category TEXT NOT NULL,
                amount REAL NOT NULL,
                description TEXT DEFAULT '',
                local_receipt_path TEXT DEFAULT '',
                receipt_url TEXT DEFAULT '',
                created_by TEXT DEFAULT 'DRIVER',
                created_at INTEGER NOT NULL,
                sync_status TEXT NOT NULL DEFAULT 'SYNCED'
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_local_mov_driver ON movements(driver_id, created_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_local_trip_driver ON trips(driver_id, status)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    @Synchronized
    fun upsertTrip(trip: CashTrip) {
        val db = writableDatabase
        if (trip.status == "ACTIVE") {
            val closeValues = ContentValues().apply {
                put("status", "CLOSED")
                put("closed_at", System.currentTimeMillis())
            }
            db.update(
                "trips",
                closeValues,
                "driver_id = ? AND status = 'ACTIVE' AND trip_id != ?",
                arrayOf(trip.driverId, trip.tripId)
            )
        }
        val cv = ContentValues().apply {
            put("trip_id", trip.tripId)
            put("driver_id", trip.driverId)
            put("origin", trip.origin)
            put("destination", trip.destination)
            put("client_name", trip.clientName)
            put("freight_total", trip.freightTotal)
            put("advance_amount", trip.advanceAmount)
            put("central_transfer_amount", trip.centralTransferAmount)
            put("status", trip.status)
            put("notes", trip.notes)
            put("created_at", trip.createdAt)
            if (trip.closedAt != null) put("closed_at", trip.closedAt) else putNull("closed_at")
            put("sync_status", trip.syncStatus)
        }
        db.insertWithOnConflict("trips", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun upsertMovement(movement: CashMovement) {
        val db = writableDatabase
        val existingPath = findLocalReceiptPath(db, movement.clientTempId)
        val cv = ContentValues().apply {
            put("movement_id", movement.movementId)
            put("client_temp_id", movement.clientTempId)
            put("trip_id", movement.tripId)
            put("trip_route", movement.tripRoute)
            put("driver_id", movement.driverId)
            put("type", movement.type)
            put("category", movement.category)
            put("amount", movement.amount)
            put("description", movement.description)
            put("local_receipt_path", movement.localReceiptPath.ifEmpty { existingPath })
            put("receipt_url", movement.receiptUrl)
            put("created_by", movement.createdBy)
            put("created_at", movement.createdAt)
            put("sync_status", movement.syncStatus)
        }
        db.insertWithOnConflict("movements", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun findLocalReceiptPath(db: SQLiteDatabase, clientTempId: String): String {
        db.rawQuery(
            "SELECT local_receipt_path FROM movements WHERE client_temp_id = ? LIMIT 1",
            arrayOf(clientTempId)
        ).use { c ->
            return if (c.moveToFirst()) c.getString(0) ?: "" else ""
        }
    }

    @Synchronized
    fun getSummary(driverId: String): CashSummary {
        val db = readableDatabase
        var cashOnBoard = 0.0
        var totalExpense = 0.0

        db.rawQuery(
            """
            SELECT
                COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount ELSE 0 END), 0),
                COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE 0 END), 0)
            FROM movements WHERE driver_id = ?
            """.trimIndent(),
            arrayOf(driverId)
        ).use { c ->
            if (c.moveToFirst()) {
                val income = c.getDouble(0)
                totalExpense = c.getDouble(1)
                cashOnBoard = income - totalExpense
            }
        }

        val activeTrip = getActiveTrip(driverId)
        val tripSpent = if (activeTrip != null) {
            db.rawQuery(
                """
                SELECT COALESCE(SUM(amount), 0)
                FROM movements
                WHERE driver_id = ? AND trip_id = ? AND type = 'EXPENSE' AND category != 'Liquidación Central'
                """.trimIndent(),
                arrayOf(driverId, activeTrip.tripId)
            ).use { c ->
                if (c.moveToFirst()) c.getDouble(0) else 0.0
            }
        } else {
            totalExpense
        }

        val pendingMovs = countPending(db, "movements", driverId)
        val pendingTrips = countPending(db, "trips", driverId)

        return CashSummary(
            driverId = driverId,
            cashOnBoard = cashOnBoard,
            tripSpent = tripSpent,
            activeTrip = activeTrip,
            pendingSyncCount = pendingMovs + pendingTrips
        )
    }

    private fun countPending(db: SQLiteDatabase, table: String, driverId: String): Int {
        db.rawQuery(
            "SELECT COUNT(*) FROM $table WHERE driver_id = ? AND sync_status = ?",
            arrayOf(driverId, CashTrip.PENDING)
        ).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    @Synchronized
    fun getActiveTrip(driverId: String): CashTrip? {
        val db = readableDatabase
        db.rawQuery(
            "SELECT * FROM trips WHERE driver_id = ? AND status = 'ACTIVE' ORDER BY created_at DESC LIMIT 1",
            arrayOf(driverId)
        ).use { c ->
            return if (c.moveToFirst()) readTrip(c) else null
        }
    }

    @Synchronized
    fun getPendingTrips(driverId: String): List<CashTrip> {
        val db = readableDatabase
        val list = mutableListOf<CashTrip>()
        db.rawQuery(
            "SELECT * FROM trips WHERE driver_id = ? AND sync_status = ? ORDER BY created_at ASC",
            arrayOf(driverId, CashTrip.PENDING)
        ).use { c ->
            while (c.moveToNext()) list.add(readTrip(c))
        }
        return list
    }

    @Synchronized
    fun getPendingMovements(driverId: String): List<CashMovement> {
        val db = readableDatabase
        val list = mutableListOf<CashMovement>()
        db.rawQuery(
            "SELECT * FROM movements WHERE driver_id = ? AND sync_status = ? ORDER BY created_at ASC",
            arrayOf(driverId, CashTrip.PENDING)
        ).use { c ->
            while (c.moveToNext()) list.add(readMovement(c))
        }
        return list
    }

    @Synchronized
    fun markTripSynced(localTripId: String, serverTrip: CashTrip) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (localTripId != serverTrip.tripId) {
                db.delete("trips", "trip_id = ?", arrayOf(localTripId))
                val movUpdate = ContentValues().apply {
                    put("trip_id", serverTrip.tripId)
                    put("trip_route", serverTrip.routeLabel)
                }
                db.update("movements", movUpdate, "trip_id = ?", arrayOf(localTripId))
            }
            upsertTrip(serverTrip.copy(syncStatus = CashTrip.SYNCED))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun markMovementSynced(clientTempId: String, serverMovement: CashMovement) {
        val db = writableDatabase
        val existingPath = findLocalReceiptPath(db, clientTempId)
        db.delete("movements", "client_temp_id = ?", arrayOf(clientTempId))
        upsertMovement(
            serverMovement.copy(
                localReceiptPath = existingPath,
                syncStatus = CashTrip.SYNCED
            )
        )
    }

    @Synchronized
    fun replaceSyncedTrips(driverId: String, serverTrips: List<CashTrip>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("trips", "driver_id = ? AND sync_status = ?", arrayOf(driverId, CashTrip.SYNCED))
            for (t in serverTrips) {
                upsertTrip(t.copy(syncStatus = CashTrip.SYNCED))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun mergeSyncedMovements(driverId: String, serverMovements: List<CashMovement>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (m in serverMovements) {
                upsertMovement(m.copy(syncStatus = CashTrip.SYNCED))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun getMovementsPaginated(
        driverId: String,
        typeFilter: String = "ALL",
        page: Int = 1,
        limit: Int = 10
    ): PagedMovements {
        val db = readableDatabase
        val safeLimit = max(1, min(limit, 50))
        val upper = typeFilter.uppercase()
        val hasType = upper == "INCOME" || upper == "EXPENSE"

        val whereClause = if (hasType) "driver_id = ? AND type = ?" else "driver_id = ?"
        val args = if (hasType) arrayOf(driverId, upper) else arrayOf(driverId)

        val total = db.rawQuery("SELECT COUNT(*) FROM movements WHERE $whereClause", args).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        val totalPages = max(1, ceil(total / safeLimit.toDouble()).toInt())
        val clampedPage = max(1, min(page, totalPages))
        val offset = (clampedPage - 1) * safeLimit

        val items = mutableListOf<CashMovement>()
        db.rawQuery(
            """
            SELECT m.*, t.origin AS t_origin, t.destination AS t_dest
            FROM movements m
            LEFT JOIN trips t ON t.trip_id = m.trip_id
            WHERE ${if (hasType) "m.driver_id = ? AND m.type = ?" else "m.driver_id = ?"}
            ORDER BY m.created_at DESC
            LIMIT ? OFFSET ?
            """.trimIndent(),
            if (hasType) arrayOf(driverId, upper, safeLimit.toString(), offset.toString())
            else arrayOf(driverId, safeLimit.toString(), offset.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val base = readMovement(c)
                val orig = c.getString(c.getColumnIndexOrThrow("t_origin")) ?: ""
                val dest = c.getString(c.getColumnIndexOrThrow("t_dest")) ?: ""
                val resolvedRoute = base.tripRoute.ifEmpty {
                    if (orig.isNotEmpty() && dest.isNotEmpty()) "$orig → $dest" else ""
                }
                items.add(base.copy(tripRoute = resolvedRoute))
            }
        }

        return PagedMovements(
            items = items,
            page = clampedPage,
            limit = safeLimit,
            total = total,
            totalPages = totalPages,
            fromServer = false
        )
    }

    private fun readTrip(c: android.database.Cursor): CashTrip {
        val closedIdx = c.getColumnIndexOrThrow("closed_at")
        return CashTrip(
            tripId = c.getString(c.getColumnIndexOrThrow("trip_id")),
            driverId = c.getString(c.getColumnIndexOrThrow("driver_id")),
            origin = c.getString(c.getColumnIndexOrThrow("origin")),
            destination = c.getString(c.getColumnIndexOrThrow("destination")),
            clientName = c.getString(c.getColumnIndexOrThrow("client_name")) ?: "",
            freightTotal = c.getDouble(c.getColumnIndexOrThrow("freight_total")),
            advanceAmount = c.getDouble(c.getColumnIndexOrThrow("advance_amount")),
            centralTransferAmount = c.getDouble(c.getColumnIndexOrThrow("central_transfer_amount")),
            status = c.getString(c.getColumnIndexOrThrow("status")),
            notes = c.getString(c.getColumnIndexOrThrow("notes")) ?: "",
            createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
            closedAt = if (c.isNull(closedIdx)) null else c.getLong(closedIdx),
            syncStatus = c.getString(c.getColumnIndexOrThrow("sync_status")) ?: CashTrip.SYNCED
        )
    }

    private fun readMovement(c: android.database.Cursor): CashMovement {
        return CashMovement(
            movementId = c.getString(c.getColumnIndexOrThrow("movement_id")),
            clientTempId = c.getString(c.getColumnIndexOrThrow("client_temp_id")),
            tripId = c.getString(c.getColumnIndexOrThrow("trip_id")) ?: "",
            tripRoute = c.getString(c.getColumnIndexOrThrow("trip_route")) ?: "",
            driverId = c.getString(c.getColumnIndexOrThrow("driver_id")),
            type = c.getString(c.getColumnIndexOrThrow("type")),
            category = c.getString(c.getColumnIndexOrThrow("category")),
            amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
            description = c.getString(c.getColumnIndexOrThrow("description")) ?: "",
            localReceiptPath = c.getString(c.getColumnIndexOrThrow("local_receipt_path")) ?: "",
            receiptUrl = c.getString(c.getColumnIndexOrThrow("receipt_url")) ?: "",
            createdBy = c.getString(c.getColumnIndexOrThrow("created_by")) ?: "DRIVER",
            createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
            syncStatus = c.getString(c.getColumnIndexOrThrow("sync_status")) ?: CashTrip.SYNCED
        )
    }
}

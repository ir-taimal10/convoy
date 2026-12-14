package com.convoy.auto.cash

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import com.convoy.auto.network.ConvoyRealtimeHub
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ConvoyCashClient(
    private val context: Context,
    private val hub: ConvoyRealtimeHub
) {
    private val ledger = ConvoyLocalLedger(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val receiptsDir = File(context.filesDir, "receipts").apply { mkdirs() }

    @Volatile
    private var latestSummary: CashSummary = ledger.getSummary(hub.myUserId)

    fun getCurrentSummary(): CashSummary {
        val local = ledger.getSummary(hub.myUserId)
        return if (local.pendingSyncCount > 0 || latestSummary.driverId != hub.myUserId) {
            local
        } else {
            latestSummary.copy(
                cashOnBoard = if (local.cashOnBoard != 0.0 || latestSummary.cashOnBoard == 0.0) latestSummary.cashOnBoard else local.cashOnBoard,
                pendingSyncCount = local.pendingSyncCount
            )
        }
    }

    fun emitLocalSummary() {
        val summary = ledger.getSummary(hub.myUserId)
        latestSummary = summary
        hub.notifyCashSummaryUpdated(summary)
    }

    /**
     * Compresses an image from camera or gallery into persistent internal storage (max 1280px JPEG 80%).
     */
    fun persistCompressedReceiptFromUri(uri: Uri): String? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val maxDim = 1280
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val scaled = scaleBitmapIfNeeded(decoded, maxDim)
            val file = File(receiptsDir, "rcpt_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
            file.absolutePath
        } catch (e: Exception) {
            Log.e("ConvoyCash", "Failed to persist receipt image", e)
            null
        }
    }

    private fun scaleBitmapIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val nw = maxOf(1, (w * ratio).toInt())
        val nh = maxOf(1, (h * ratio).toInt())
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }

    fun scheduleTrip(
        origin: String,
        destination: String,
        clientName: String,
        freightTotal: Double,
        advanceAmount: Double,
        centralTransferAmount: Double,
        status: String,
        notes: String = "",
        onDone: (CashSummary) -> Unit
    ) {
        executor.execute {
            val driverId = hub.myUserId
            val now = System.currentTimeMillis()
            val localTripId = "loc_trip_${now}_${UUID.randomUUID().toString().take(5)}"

            val trip = CashTrip(
                tripId = localTripId,
                driverId = driverId,
                origin = origin.trim(),
                destination = destination.trim(),
                clientName = clientName.trim(),
                freightTotal = freightTotal,
                advanceAmount = advanceAmount,
                centralTransferAmount = centralTransferAmount,
                status = status,
                notes = notes.trim(),
                createdAt = now,
                syncStatus = CashTrip.PENDING
            )
            ledger.upsertTrip(trip)

            val summary = ledger.getSummary(driverId)
            latestSummary = summary
            hub.notifyCashSummaryUpdated(summary)
            mainHandler.post { onDone(summary) }

            flushPendingQueueInternal()
        }
    }

    fun recordMovement(
        type: String,
        category: String,
        amount: Double,
        description: String,
        localReceiptPath: String = "",
        onDone: (CashSummary) -> Unit
    ) {
        executor.execute {
            val driverId = hub.myUserId
            val now = System.currentTimeMillis()
            val activeTrip = ledger.getActiveTrip(driverId)
            val tempId = "mob_${now}_${UUID.randomUUID().toString().take(8)}"

            val mov = CashMovement(
                movementId = tempId,
                clientTempId = tempId,
                tripId = activeTrip?.tripId ?: "",
                tripRoute = activeTrip?.routeLabel ?: "",
                driverId = driverId,
                type = type.uppercase(),
                category = category.trim(),
                amount = amount,
                description = description.trim(),
                localReceiptPath = localReceiptPath,
                receiptUrl = "",
                createdBy = "DRIVER",
                createdAt = now,
                syncStatus = CashTrip.PENDING
            )
            ledger.upsertMovement(mov)

            val summary = ledger.getSummary(driverId)
            latestSummary = summary
            hub.notifyCashSummaryUpdated(summary)
            mainHandler.post { onDone(summary) }

            flushPendingQueueInternal()
        }
    }

    fun onServerConnected() {
        executor.execute {
            flushPendingQueueInternal()
            refreshDriverStateFromServer()
        }
    }

    fun onServerCashPush(json: JSONObject) {
        val targetDriver = json.optString("driverId", "")
        if (targetDriver.isNotEmpty() && targetDriver != hub.myUserId) return

        val summaryObj = json.optJSONObject("summary")
        executor.execute {
            if (summaryObj != null) {
                val parsed = parseSummary(summaryObj)
                parsed.activeTrip?.let { ledger.upsertTrip(it) }
                latestSummary = parsed
                hub.notifyCashSummaryUpdated(parsed)
            }
            refreshDriverStateFromServer()
        }
    }

    fun flushPendingQueue() {
        executor.execute { flushPendingQueueInternal() }
    }

    private fun flushPendingQueueInternal() {
        val baseUrl = getHttpBaseUrl()
        val driverId = hub.myUserId

        // 1. Sync pending trips
        for (trip in ledger.getPendingTrips(driverId)) {
            try {
                val bodyJson = JSONObject().apply {
                    put("driverId", driverId)
                    put("driverName", hub.myUserName)
                    put("origin", trip.origin)
                    put("destination", trip.destination)
                    put("clientName", trip.clientName)
                    put("freightTotal", trip.freightTotal)
                    put("advanceAmount", trip.advanceAmount)
                    put("centralTransferAmount", trip.centralTransferAmount)
                    put("status", trip.status)
                    put("notes", trip.notes)
                }
                val resp = postJson("$baseUrl/api/trips", bodyJson) ?: continue
                val tripJson = resp.optJSONObject("trip") ?: continue
                val serverTrip = parseTrip(tripJson)
                ledger.markTripSynced(trip.tripId, serverTrip)
            } catch (e: Exception) {
                Log.w("ConvoyCash", "Trip sync deferred (offline?): ${e.message}")
                return
            }
        }

        // 2. Sync pending movements (+ upload receipt image if present)
        for (mov in ledger.getPendingMovements(driverId)) {
            try {
                var uploadedFilename = ""
                if (mov.localReceiptPath.isNotEmpty()) {
                    val file = File(mov.localReceiptPath)
                    if (file.exists()) {
                        val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                        val rcptResp = postJson(
                            "$baseUrl/api/receipts",
                            JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("base64Data", b64)
                            }
                        )
                        uploadedFilename = rcptResp?.optString("receiptFilename", "") ?: ""
                    }
                }

                val movBody = JSONObject().apply {
                    put("clientTempId", mov.clientTempId)
                    if (mov.tripId.isNotEmpty() && !mov.tripId.startsWith("loc_trip_")) {
                        put("tripId", mov.tripId)
                    }
                    put("driverId", driverId)
                    put("driverName", hub.myUserName)
                    put("type", mov.type)
                    put("category", mov.category)
                    put("amount", mov.amount)
                    put("description", mov.description)
                    put("receiptFilename", uploadedFilename)
                    put("createdBy", "DRIVER")
                    put("createdAt", mov.createdAt)
                }
                val resp = postJson("$baseUrl/api/movements", movBody) ?: continue
                val serverMovJson = resp.optJSONObject("movement") ?: continue
                val serverMov = parseMovement(serverMovJson, baseUrl)
                ledger.markMovementSynced(mov.clientTempId, serverMov)
            } catch (e: Exception) {
                Log.w("ConvoyCash", "Movement sync deferred (offline?): ${e.message}")
                return
            }
        }
    }

    private fun refreshDriverStateFromServer() {
        val baseUrl = getHttpBaseUrl()
        val driverId = hub.myUserId
        val encodedId = URLEncoder.encode(driverId, "UTF-8")

        try {
            val tripsJson = getJson("$baseUrl/api/trips?driverId=$encodedId")
            val tripsArr = tripsJson?.optJSONArray("trips")
            if (tripsArr != null) {
                val parsedTrips = (0 until tripsArr.length()).map { parseTrip(tripsArr.getJSONObject(it)) }
                ledger.replaceSyncedTrips(driverId, parsedTrips)
            }

            val movJson = getJson("$baseUrl/api/movements?driverId=$encodedId&page=1&limit=30")
            val movArr = movJson?.optJSONArray("items")
            if (movArr != null) {
                val parsedMovs = (0 until movArr.length()).map { parseMovement(movArr.getJSONObject(it), baseUrl) }
                ledger.mergeSyncedMovements(driverId, parsedMovs)
            }

            val sumJson = getJson("$baseUrl/api/drivers/$encodedId/summary")
            if (sumJson != null) {
                val summary = parseSummary(sumJson).copy(
                    pendingSyncCount = ledger.getSummary(driverId).pendingSyncCount
                )
                latestSummary = summary
                hub.notifyCashSummaryUpdated(summary)
                return
            }
        } catch (e: Exception) {
            Log.w("ConvoyCash", "Server refresh skipped: ${e.message}")
        }

        emitLocalSummary()
    }

    fun fetchMovementsPage(
        typeFilter: String = "ALL",
        page: Int = 1,
        limit: Int = 10,
        onResult: (PagedMovements) -> Unit
    ) {
        executor.execute {
            val driverId = hub.myUserId
            val baseUrl = getHttpBaseUrl()
            val encodedId = URLEncoder.encode(driverId, "UTF-8")
            val encodedType = URLEncoder.encode(typeFilter, "UTF-8")

            try {
                flushPendingQueueInternal()
                val res = getJson("$baseUrl/api/movements?driverId=$encodedId&type=$encodedType&page=$page&limit=$limit")
                if (res != null) {
                    val arr = res.optJSONArray("items")
                    val items = mutableListOf<CashMovement>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            items.add(parseMovement(arr.getJSONObject(i), baseUrl))
                        }
                    }
                    ledger.mergeSyncedMovements(driverId, items)
                    val paged = PagedMovements(
                        items = items,
                        page = res.optInt("page", page),
                        limit = res.optInt("limit", limit),
                        total = res.optInt("total", items.size),
                        totalPages = res.optInt("totalPages", 1),
                        fromServer = true
                    )
                    mainHandler.post { onResult(paged) }
                    return@execute
                }
            } catch (e: Exception) {
                Log.w("ConvoyCash", "Offline fallback for movements page: ${e.message}")
            }

            val localPaged = ledger.getMovementsPaginated(driverId, typeFilter, page, limit)
            mainHandler.post { onResult(localPaged) }
        }
    }

    fun fetchFullReceiptUrl(relativeOrFullUrl: String): String {
        if (relativeOrFullUrl.isEmpty()) return ""
        if (relativeOrFullUrl.startsWith("http://") || relativeOrFullUrl.startsWith("https://")) {
            return relativeOrFullUrl
        }
        return "${getHttpBaseUrl()}$relativeOrFullUrl"
    }

    fun downloadReceiptBitmap(url: String, onLoaded: (Bitmap?) -> Unit) {
        executor.execute {
            try {
                val req = Request.Builder().url(fetchFullReceiptUrl(url)).get().build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        mainHandler.post { onLoaded(null) }
                        return@execute
                    }
                    val bytes = resp.body?.bytes()
                    val bmp = if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
                    mainHandler.post { onLoaded(bmp) }
                }
            } catch (_: Exception) {
                mainHandler.post { onLoaded(null) }
            }
        }
    }

    private fun getHttpBaseUrl(): String = hub.wsClient.getHttpBaseUrl()

    private fun postJson(url: String, json: JSONObject): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .post(json.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string() ?: "{}"
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: $body")
            }
            return JSONObject(body)
        }
    }

    private fun getJson(url: String): JSONObject? {
        val req = Request.Builder().url(url).get().build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            return JSONObject(body)
        }
    }

    private fun parseTrip(o: JSONObject): CashTrip {
        val closedVal = if (o.isNull("closedAt")) null else o.optLong("closedAt")
        return CashTrip(
            tripId = o.optString("tripId"),
            driverId = o.optString("driverId"),
            origin = o.optString("origin", ""),
            destination = o.optString("destination", ""),
            clientName = o.optString("clientName", ""),
            freightTotal = o.optDouble("freightTotal", 0.0),
            advanceAmount = o.optDouble("advanceAmount", 0.0),
            centralTransferAmount = o.optDouble("centralTransferAmount", 0.0),
            status = o.optString("status", "ACTIVE"),
            notes = o.optString("notes", ""),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            closedAt = closedVal,
            syncStatus = CashTrip.SYNCED
        )
    }

    private fun parseMovement(o: JSONObject, baseUrl: String): CashMovement {
        val relUrl = o.optString("receiptUrl", "")
        val fullUrl = when {
            relUrl.isEmpty() -> ""
            relUrl.startsWith("http") -> relUrl
            else -> "$baseUrl$relUrl"
        }
        return CashMovement(
            movementId = o.optString("movementId"),
            clientTempId = o.optString("clientTempId", o.optString("movementId")),
            tripId = o.optString("tripId", ""),
            tripRoute = o.optString("tripRoute", ""),
            driverId = o.optString("driverId"),
            type = o.optString("type", "EXPENSE"),
            category = o.optString("category", "Otros"),
            amount = o.optDouble("amount", 0.0),
            description = o.optString("description", ""),
            localReceiptPath = "",
            receiptUrl = fullUrl,
            createdBy = o.optString("createdBy", "DRIVER"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            syncStatus = CashTrip.SYNCED
        )
    }

    private fun parseSummary(o: JSONObject): CashSummary {
        val tripObj = o.optJSONObject("activeTrip")
        return CashSummary(
            driverId = o.optString("driverId", hub.myUserId),
            cashOnBoard = o.optDouble("cashOnBoard", 0.0),
            tripSpent = o.optDouble("tripSpent", 0.0),
            activeTrip = if (tripObj != null) parseTrip(tripObj) else null,
            pendingSyncCount = 0
        )
    }
}

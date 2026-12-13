package com.convoy.auto.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.view.Surface
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import com.convoy.auto.network.ConvoyPeer
import com.convoy.auto.network.ConvoyRealtimeHub
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos
import kotlin.math.sin

/**
 * Android Auto Surface Renderer for Navigation category.
 * Renders an automotive Waze/Google Maps style vector dark map,
 * displaying real-time vehicle positions, peer avatars, and PTT voice waves.
 */
class CarSurfaceRenderer(
    private val hub: ConvoyRealtimeHub
) : SurfaceCallback {

    private var surface: Surface? = null
    private var surfaceWidth: Int = 1280
    private var surfaceHeight: Int = 720
    private var visibleArea: Rect? = null

    private val isRendering = AtomicBoolean(false)
    private var renderThread: Thread? = null

    // Map viewport scale: pixels per degree
    private var zoomScale = 75000.0

    // Paints
    private val bgPaint = Paint().apply { color = Color.parseColor("#12161A") }
    private val gridLinePaint = Paint().apply {
        color = Color.parseColor("#1C232B")
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val highwayPaint = Paint().apply {
        color = Color.parseColor("#34424F")
        strokeWidth = 18f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arterialPaint = Paint().apply {
        color = Color.parseColor("#26313C")
        strokeWidth = 10f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val radarRingPaint = Paint().apply {
        color = Color.parseColor("#1A00E5FF")
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
    }
    private val userPinPaint = Paint().apply {
        color = Color.parseColor("#00E5FF")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val userHaloPaint = Paint().apply {
        color = Color.parseColor("#3300E5FF")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val headingConePaint = Paint().apply {
        color = Color.parseColor("#2200E5FF")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 24f
        isAntiAlias = true
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subTextPaint = Paint().apply {
        color = Color.parseColor("#B0BEC5")
        textSize = 18f
        isAntiAlias = true
    }
    private val badgeBgPaint = Paint().apply {
        color = Color.parseColor("#D9182026")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val voiceWavePaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        isAntiAlias = true
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        surface = surfaceContainer.surface
        surfaceWidth = if (surfaceContainer.width > 0) surfaceContainer.width else 1280
        surfaceHeight = if (surfaceContainer.height > 0) surfaceContainer.height else 720
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
            "SURFACE_AVAIL",
            "Surface available: ${surfaceWidth}x${surfaceHeight}, isValid=${surface?.isValid}"
        )
        startRenderLoop()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        this.visibleArea = visibleArea
        com.convoy.auto.diagnostic.ConvoyLogger.d(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
            "AREA_CHANGED",
            "Visible area: $visibleArea"
        )
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
            "SURFACE_DEST",
            "Surface destroyed by host"
        )
        stopRenderLoop()
        surface = null
    }

    private fun startRenderLoop() {
        if (isRendering.get()) return
        isRendering.set(true)
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
            "RENDER_START",
            "Starting ~30 FPS render loop"
        )

        renderThread = Thread {
            var pulsePhase = 0f
            while (isRendering.get()) {
                val currentSurface = surface
                if (currentSurface != null && currentSurface.isValid) {
                    var canvas: Canvas? = null
                    try {
                        canvas = currentSurface.lockCanvas(null)
                        if (canvas != null) {
                            pulsePhase = (pulsePhase + 0.08f) % (2f * Math.PI.toFloat())
                            renderMapScene(canvas, pulsePhase)
                        }
                    } catch (e: Exception) {
                        com.convoy.auto.diagnostic.ConvoyLogger.e(
                            com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
                            "RENDER_ERR",
                            "Error rendering frame", e
                        )
                    } finally {
                        if (canvas != null) {
                            try {
                                currentSurface.unlockCanvasAndPost(canvas)
                            } catch (e: Exception) {
                                // Surface released
                            }
                        }
                    }
                }
                try {
                    Thread.sleep(33) // ~30 FPS smooth automotive render
                } catch (e: InterruptedException) {
                    break
                }
            }
        }.apply { start() }
    }

    private fun stopRenderLoop() {
        isRendering.set(false)
        renderThread?.interrupt()
        renderThread = null
    }

    private fun renderMapScene(canvas: Canvas, pulsePhase: Float) {
        val centerX = surfaceWidth / 2f
        val centerY = surfaceHeight / 2f

        val myLat = hub.myLatitude
        val myLng = hub.myLongitude

        val tileManager = com.convoy.auto.ConvoyApp.instance.tileManager
        val zoom = com.convoy.auto.map.TileManager.DEFAULT_ZOOM
        val (centerGx, centerGy) = tileManager.latLngToPixel(myLat, myLng, zoom)

        val minGx = centerGx - centerX
        val minGy = centerGy - centerY
        val maxGx = centerGx + centerX
        val maxGy = centerGy + centerY

        val tileSize = com.convoy.auto.map.TileManager.TILE_SIZE
        val minTx = kotlin.math.floor(minGx / tileSize).toInt()
        val maxTx = kotlin.math.floor(maxGx / tileSize).toInt()
        val minTy = kotlin.math.floor(minGy / tileSize).toInt()
        val maxTy = kotlin.math.floor(maxGy / tileSize).toInt()

        // 1. Draw Real City Map Tiles
        var tilesDrawn = 0
        for (tx in minTx..maxTx) {
            for (ty in minTy..maxTy) {
                val tileX = (tx * tileSize - minGx).toFloat()
                val tileY = (ty * tileSize - minGy).toFloat()
                val tileBitmap = tileManager.getTile(com.convoy.auto.map.TileManager.TileCoord(tx, ty, zoom))
                if (tileBitmap != null) {
                    canvas.drawBitmap(tileBitmap, tileX, tileY, tileManager.darkTilePaint)
                    tilesDrawn++
                }
            }
        }

        // If tiles still loading, fallback to dark backdrop and grid
        if (tilesDrawn == 0) {
            canvas.drawRect(0f, 0f, surfaceWidth.toFloat(), surfaceHeight.toFloat(), bgPaint)
            drawRoadNetwork(canvas, centerX, centerY)
        }

        // 2. Radar Range Rings (500m, 1km, 2km)
        val ring1Radius = 140f
        val ring2Radius = 280f
        val ring3Radius = 420f
        canvas.drawCircle(centerX, centerY, ring1Radius, radarRingPaint)
        canvas.drawCircle(centerX, centerY, ring2Radius, radarRingPaint)
        canvas.drawCircle(centerX, centerY, ring3Radius, radarRingPaint)

        // 2b. Draw Global Favorite Places (Waze Balloons)
        for (place in hub.getFavoritePlaces()) {
            val (placeGx, placeGy) = tileManager.latLngToPixel(place.latitude, place.longitude, zoom)
            val px = (placeGx - minGx).toFloat()
            val py = (placeGy - minGy).toFloat()
            if (px in -100f..(surfaceWidth + 100f) && py in -100f..(surfaceHeight + 100f)) {
                ConvoyMapArtwork.drawFavoritePlacePin(
                    canvas = canvas,
                    px = px,
                    py = py,
                    category = place.category,
                    title = place.title,
                    scale = 0.9f,
                    showTitle = true
                )
            }
        }

        // 3. Draw Convoy Peers (Friends) using Real Geo Projection
        val peers = hub.getPeers()
        for (peer in peers) {
            val (peerGx, peerGy) = tileManager.latLngToPixel(peer.latitude, peer.longitude, zoom)
            val px = (peerGx - minGx).toFloat()
            val py = (peerGy - minGy).toFloat()

            drawPeerMarker(canvas, peer, px, py, pulsePhase)
        }

        // 5. Draw User's Vehicle (Center)
        drawUserVehicle(canvas, centerX, centerY, hub.myBearing, hub.isMyMicActive, pulsePhase)

        // 6. Draw Automotive HUD Stats (Top Left)
        drawHudOverlay(canvas, peers)
    }

    private fun drawRoadNetwork(canvas: Canvas, cx: Float, cy: Float) {
        // Draw arterial grid roads
        val step = 120f
        for (x in -6..6) {
            val lineX = cx + x * step
            canvas.drawLine(lineX, 0f, lineX, surfaceHeight.toFloat(), arterialPaint)
        }
        for (y in -5..5) {
            val lineY = cy + y * step
            canvas.drawLine(0f, lineY, surfaceWidth.toFloat(), lineY, arterialPaint)
        }

        // Diagonal Highway (representing major thoroughfare)
        canvas.drawLine(cx - 700f, cy + 400f, cx + 700f, cy - 400f, highwayPaint)
        canvas.drawLine(cx - 500f, cy - 350f, cx + 600f, cy + 300f, highwayPaint)
    }

    private fun drawUserVehicle(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        bearing: Float,
        isTalking: Boolean,
        pulsePhase: Float
    ) {
        ConvoyMapArtwork.drawVehicleAvatar(
            canvas = canvas,
            cx = cx,
            cy = cy,
            bearing = bearing,
            avatar = VehicleAvatar.fromId(hub.myAvatarId),
            isTalking = isTalking,
            pulsePhase = pulsePhase,
            scale = 1.0f,
            isSelf = true
        )

        // "Tú" Label badge
        val badgeW = 60f
        val badgeH = 26f
        canvas.drawRoundRect(
            cx - badgeW / 2, cy + 34f,
            cx + badgeW / 2, cy + 34f + badgeH,
            12f, 12f, badgeBgPaint
        )
        canvas.drawText("Tú", cx - 14f, cy + 54f, textPaint)
    }

    private fun drawPeerMarker(
        canvas: Canvas,
        peer: ConvoyPeer,
        px: Float,
        py: Float,
        pulsePhase: Float
    ) {
        ConvoyMapArtwork.drawVehicleAvatar(
            canvas = canvas,
            cx = px,
            cy = py,
            bearing = peer.bearing,
            avatar = VehicleAvatar.fromId(peer.avatarId),
            isTalking = peer.isTalking,
            pulsePhase = pulsePhase,
            scale = 0.9f,
            isSelf = false
        )

        // Name and Info Badge (styled like Waze convoy tags)
        val infoTitle = peer.name
        val infoSubtitle = "${peer.speedKmH} km/h"
        val badgeWidth = 200f
        val badgeHeight = 54f
        val badgeLeft = px - badgeWidth / 2
        val badgeTop = py - 84f

        canvas.drawRoundRect(
            badgeLeft, badgeTop,
            badgeLeft + badgeWidth, badgeTop + badgeHeight,
            16f, 16f, badgeBgPaint
        )

        // Indicator dot on badge
        val dotPaint = Paint().apply {
            color = if (peer.isTalking) Color.parseColor("#FF1744") else peer.color
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawCircle(badgeLeft + 20f, badgeTop + 27f, 6f, dotPaint)

        canvas.drawText(infoTitle, badgeLeft + 36f, badgeTop + 26f, textPaint)
        val subColor = if (peer.isTalking) "HABLANDO (PTT)" else infoSubtitle
        subTextPaint.color = if (peer.isTalking) Color.parseColor("#FF5252") else Color.parseColor("#90A4AE")
        canvas.drawText(subColor, badgeLeft + 36f, badgeTop + 46f, subTextPaint)
    }

    private fun drawHudOverlay(canvas: Canvas, peers: List<ConvoyPeer>) {
        val safeLeft = (visibleArea?.left?.toFloat() ?: 0f) + 24f
        val safeTop = maxOf(32f, (visibleArea?.top?.toFloat() ?: 0f) + 12f)
        val overlayLeft = safeLeft
        val overlayTop = safeTop
        val overlayW = 280f
        val overlayH = 76f

        canvas.drawRoundRect(
            overlayLeft, overlayTop,
            overlayLeft + overlayW, overlayTop + overlayH,
            18f, 18f, badgeBgPaint
        )

        // Convoy Status Title
        canvas.drawText("CONVOY ACTIVO", overlayLeft + 20f, overlayTop + 32f, textPaint)
        val peersTalking = peers.count { it.isTalking }
        val statusText = if (peersTalking > 0) {
            "🔴 Recibiendo voz de amigo"
        } else {
            "${peers.size} amigos conectados en ruta"
        }
        subTextPaint.color = if (peersTalking > 0) Color.parseColor("#FF5252") else Color.parseColor("#00E676")
        canvas.drawText(statusText, overlayLeft + 20f, overlayTop + 58f, subTextPaint)
    }
}

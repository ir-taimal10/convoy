package com.convoy.auto.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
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

    companion object {
        private const val MIN_ZOOM = 4
        private const val MAX_ZOOM = 19
    }

    private var surface: Surface? = null
    private var surfaceWidth: Int = 1280
    private var surfaceHeight: Int = 720
    private var visibleArea: Rect? = null
    private var stableArea: Rect? = null

    private val isRendering = AtomicBoolean(false)
    private var renderThread: Thread? = null

    @Volatile
    private var zoomLevel = MapZoomLevel.LOCAL

    @Volatile
    private var currentZoom = zoomLevel.carZoom

    @Volatile
    private var followMyVehicle = true

    @Volatile
    private var focusLat = hub.myLatitude

    @Volatile
    private var focusLng = hub.myLongitude

    @Volatile
    private var isInPanMode = false

    private var cumulativeScale = 1f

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
        color = Color.parseColor("#E6111317")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val badgeBorderPaint = Paint().apply {
        color = Color.parseColor("#2E3440")
        style = Paint.Style.STROKE
        strokeWidth = 2f
        isAntiAlias = true
    }
    private val speedValuePaint = Paint().apply {
        color = Color.WHITE
        textSize = 30f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val speedUnitPaint = Paint().apply {
        color = Color.parseColor("#9CA3AF")
        textSize = 14f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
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

    override fun onStableAreaChanged(stableArea: Rect) {
        this.stableArea = stableArea
        com.convoy.auto.diagnostic.ConvoyLogger.d(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
            "STABLE_AREA",
            "Stable area: $stableArea"
        )
    }

    fun getZoomLevel(): MapZoomLevel = zoomLevel

    fun isFollowing(): Boolean = followMyVehicle

    fun cycleZoomOrRecenter(): MapZoomLevel {
        zoomLevel = if (!followMyVehicle) MapZoomLevel.LOCAL else zoomLevel.next()
        followMyVehicle = true
        currentZoom = zoomLevel.carZoom
        cumulativeScale = 1f
        return zoomLevel
    }

    fun recenter() {
        zoomLevel = MapZoomLevel.LOCAL
        followMyVehicle = true
        currentZoom = zoomLevel.carZoom
        cumulativeScale = 1f
    }

    fun focusOn(lat: Double, lng: Double) {
        focusLat = lat
        focusLng = lng
        followMyVehicle = false
    }

    fun setPanMode(enabled: Boolean) {
        isInPanMode = enabled
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        val tileManager = com.convoy.auto.ConvoyApp.instance.tileManager
        val baseLat = if (followMyVehicle) hub.myLatitude else focusLat
        val baseLng = if (followMyVehicle) hub.myLongitude else focusLng
        val (gx, gy) = tileManager.latLngToPixel(baseLat, baseLng, currentZoom)
        val (newLat, newLng) = tileManager.pixelToLatLng(gx + distanceX, gy + distanceY, currentZoom)
        focusLat = newLat.coerceIn(-85.0, 85.0)
        focusLng = ((newLng + 540.0) % 360.0) - 180.0
        followMyVehicle = false
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        if (scaleFactor <= 0f) return
        cumulativeScale *= scaleFactor
        if (cumulativeScale >= 1.35f && currentZoom < MAX_ZOOM) {
            currentZoom++
            cumulativeScale = 1f
        } else if (cumulativeScale <= 0.72f && currentZoom > MIN_ZOOM) {
            currentZoom--
            cumulativeScale = 1f
        }
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        com.convoy.auto.diagnostic.ConvoyLogger.i(
            com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
            "SURFACE_DEST",
            "Surface destroyed by host"
        )
        surface = null
        stopRenderLoop()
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
                    } catch (e: IllegalArgumentException) {
                        // Host can invalidate/release the Surface concurrently right before onSurfaceDestroyed
                        if (!isRendering.get() || surface == null || !currentSurface.isValid) {
                            break
                        }
                    } catch (e: IllegalStateException) {
                        if (!isRendering.get() || surface == null || !currentSurface.isValid) {
                            break
                        }
                    } catch (e: Exception) {
                        if (isRendering.get() && surface != null) {
                            com.convoy.auto.diagnostic.ConvoyLogger.e(
                                com.convoy.auto.diagnostic.ConvoyLogger.SYS_SURFACE,
                                "RENDER_ERR",
                                "Error rendering frame", e
                            )
                        }
                    } finally {
                        if (canvas != null) {
                            try {
                                currentSurface.unlockCanvasAndPost(canvas)
                            } catch (_: Exception) {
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
        val camLat = if (followMyVehicle) myLat else focusLat
        val camLng = if (followMyVehicle) myLng else focusLng

        val tileManager = com.convoy.auto.ConvoyApp.instance.tileManager
        val zoom = currentZoom
        val (centerGx, centerGy) = tileManager.latLngToPixel(camLat, camLng, zoom)
        val (myGx, myGy) = tileManager.latLngToPixel(myLat, myLng, zoom)

        val minGx = centerGx - centerX
        val minGy = centerGy - centerY
        val maxGx = centerGx + centerX
        val maxGy = centerGy + centerY

        val tileSize = com.convoy.auto.map.TileManager.TILE_SIZE
        val minTx = kotlin.math.floor(minGx / tileSize).toInt()
        val maxTx = kotlin.math.floor(maxGx / tileSize).toInt()
        val minTy = kotlin.math.floor(minGy / tileSize).toInt()
        val maxTy = kotlin.math.floor(maxGy / tileSize).toInt()

        // 1. Draw Real City Map Tiles (with ancestor fallback during zoom transitions)
        var tilesDrawn = 0
        for (tx in minTx..maxTx) {
            for (ty in minTy..maxTy) {
                val tileX = (tx * tileSize - minGx).toFloat()
                val tileY = (ty * tileSize - minGy).toFloat()
                val match = tileManager.getTileOrFallback(com.convoy.auto.map.TileManager.TileCoord(tx, ty, zoom))
                if (match != null) {
                    if (match.srcRect == null) {
                        canvas.drawBitmap(match.bitmap, tileX, tileY, tileManager.darkTilePaint)
                    } else {
                        canvas.drawBitmap(
                            match.bitmap,
                            match.srcRect,
                            RectF(tileX, tileY, tileX + tileSize, tileY + tileSize),
                            tileManager.darkTilePaint
                        )
                    }
                    tilesDrawn++
                }
            }
        }

        // If tiles still loading, fallback to dark backdrop and grid
        if (tilesDrawn == 0) {
            canvas.drawRect(0f, 0f, surfaceWidth.toFloat(), surfaceHeight.toFloat(), bgPaint)
            drawRoadNetwork(canvas, centerX, centerY)
        }

        val myPx = (myGx - minGx).toFloat()
        val myPy = (myGy - minGy).toFloat()

        // 2. Radar Range Rings around user's vehicle
        canvas.drawCircle(myPx, myPy, 140f, radarRingPaint)
        canvas.drawCircle(myPx, myPy, 280f, radarRingPaint)
        canvas.drawCircle(myPx, myPy, 420f, radarRingPaint)

        // 2b. Draw Global Favorite Places (clean Waze balloons without overlapping labels)
        val places = hub.getFavoritePlaces()
        for (place in places) {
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
                    scale = 0.85f,
                    showTitle = false
                )
            }
        }

        // 3. Draw Convoy Peers (on-screen vehicles + outer map-border edge indicators when off-screen)
        // Map tiles fill the full Surface (0..surfaceWidth x 0..surfaceHeight), so anchor edge bars
        // to the Surface bounds directly — never visibleArea/stableArea which shift when ActionStrips toggle.
        val edgeLeft = 4f
        val edgeTop = 4f
        val edgeRight = surfaceWidth.toFloat() - 4f
        val edgeBottom = surfaceHeight.toFloat() - 4f

        val peers = hub.getPeers()
        for (peer in peers) {
            val (peerGx, peerGy) = tileManager.latLngToPixel(peer.latitude, peer.longitude, zoom)
            val px = (peerGx - minGx).toFloat()
            val py = (peerGy - minGy).toFloat()

            if (px in edgeLeft..edgeRight && py in edgeTop..edgeBottom) {
                drawPeerMarker(canvas, peer, px, py, pulsePhase)
            } else {
                val placement = ConvoyMapArtwork.computeEdgeIndicator(
                    px = px,
                    py = py,
                    originX = (edgeLeft + edgeRight) / 2f,
                    originY = (edgeTop + edgeBottom) / 2f,
                    boundsLeft = edgeLeft,
                    boundsTop = edgeTop,
                    boundsRight = edgeRight,
                    boundsBottom = edgeBottom,
                    barLength = 54f,
                    barThickness = 10f
                )
                if (placement != null) {
                    val avatarColor = Color.parseColor(VehicleAvatar.fromId(peer.avatarId).indicatorColorHex)
                    ConvoyMapArtwork.drawOffscreenPeerEdgeIndicator(
                        canvas = canvas,
                        placement = placement,
                        color = avatarColor,
                        isTalking = peer.isTalking,
                        pulsePhase = pulsePhase,
                        cornerRadius = 5f
                    )
                }
            }
        }

        // 5. Draw User's Vehicle at its real projected position
        drawUserVehicle(canvas, myPx, myPy, hub.myBearing, hub.isMyMicActive, pulsePhase)

        // 6. Draw Waze-style circular speedometer (Bottom Left)
        drawSpeedometer(canvas)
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

    private fun drawSpeedometer(canvas: Canvas) {
        val safeRect = stableArea ?: visibleArea
        val rightEdge = stableArea?.right?.toFloat()
            ?: ((visibleArea?.right?.toFloat() ?: surfaceWidth.toFloat()) - 110f)
        val safeBottom = safeRect?.bottom?.toFloat() ?: surfaceHeight.toFloat()
        val radius = 44f
        val cx = rightEdge - 14f - radius
        val cy = safeBottom - 16f - radius

        canvas.drawCircle(cx, cy, radius, badgeBgPaint)
        canvas.drawCircle(cx, cy, radius, badgeBorderPaint)
        canvas.drawText("${hub.mySpeedKmH}", cx, cy + 6f, speedValuePaint)
        canvas.drawText("km/h", cx, cy + 25f, speedUnitPaint)
    }
}

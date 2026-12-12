package com.convoy.auto.phone

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import com.convoy.auto.ConvoyApp
import com.convoy.auto.map.ConvoyMapArtwork
import com.convoy.auto.map.FavoritePlace
import com.convoy.auto.map.TileManager
import com.convoy.auto.map.VehicleAvatar
import com.convoy.auto.network.ConvoyPeer
import com.convoy.auto.network.ConvoyRealtimeHub
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sinh

/**
 * Custom Android View for Phone mode.
 * Waze Dark Night map with pinch-to-zoom, pan, recenter, 5 vehicle avatars,
 * and global favorite place balloons.
 */
class ConvoyMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var hub: ConvoyRealtimeHub? = null
    private var pulsePhase = 0f

    // Map camera state
    private var currentZoom = TileManager.DEFAULT_ZOOM
    private var pinchScale = 1.0f
    private var isFollowingUser = true
    private var cameraLat = 3.3655661
    private var cameraLng = -76.5206396

    // Callbacks for interactive map actions
    var onMapLongPressListener: ((lat: Double, lng: Double) -> Unit)? = null
    var onFavoritePlaceTappedListener: ((place: FavoritePlace) -> Unit)? = null
    var onFollowModeChangedListener: ((following: Boolean) -> Unit)? = null

    private val screenPlaces = mutableListOf<Triple<FavoritePlace, Float, Float>>()

    // Paints
    private val bgPaint = Paint().apply { color = Color.parseColor("#1C2B3B") }
    private val arterialPaint = Paint().apply {
        color = Color.parseColor("#2A3B4C")
        strokeWidth = 10f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val radarRingPaint = Paint().apply {
        color = Color.parseColor("#1A33CCFF")
        strokeWidth = 2f
        style = Paint.Style.STROKE
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 26f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9CA3AF")
        textSize = 20f
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E6202124")
        style = Paint.Style.FILL
    }
    private val badgeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2E3440")
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                pinchScale *= detector.scaleFactor
                if (pinchScale >= 1.85f && currentZoom < 19) {
                    currentZoom++
                    pinchScale /= 2f
                } else if (pinchScale <= 0.55f && currentZoom > 11) {
                    currentZoom--
                    pinchScale *= 2f
                }
                pinchScale = pinchScale.coerceIn(0.55f, 1.95f)
                invalidate()
                return true
            }
        }
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                if (scaleDetector.isInProgress) return false
                if (isFollowingUser) {
                    isFollowingUser = false
                    onFollowModeChangedListener?.invoke(false)
                }
                val tileManager = ConvoyApp.instance.tileManager
                val (gx, gy) = tileManager.latLngToPixel(cameraLat, cameraLng, currentZoom)
                val newGx = gx + (distanceX / pinchScale)
                val newGy = gy + (distanceY / pinchScale)
                val (newLat, newLng) = pixelToLatLng(newGx, newGy, currentZoom)
                cameraLat = newLat
                cameraLng = newLng
                invalidate()
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                val tapped = screenPlaces.lastOrNull { (_, px, py) ->
                    hypot((e.x - px).toDouble(), (e.y - (py - 30f)).toDouble()) <= 54.0
                }
                if (tapped != null) {
                    onFavoritePlaceTappedListener?.invoke(tapped.first)
                    return true
                }
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                val tileManager = ConvoyApp.instance.tileManager
                val (centerGx, centerGy) = tileManager.latLngToPixel(cameraLat, cameraLng, currentZoom)
                val targetGx = centerGx + (e.x - width / 2f) / pinchScale
                val targetGy = centerGy + (e.y - height / 2f) / pinchScale
                val (lat, lng) = pixelToLatLng(targetGx, targetGy, currentZoom)
                onMapLongPressListener?.invoke(lat, lng)
            }
        }
    )

    fun bindHub(hub: ConvoyRealtimeHub) {
        this.hub = hub
        cameraLat = hub.myLatitude
        cameraLng = hub.myLongitude
        invalidate()
    }

    fun recenterOnUser() {
        isFollowingUser = true
        pinchScale = 1.0f
        currentZoom = TileManager.DEFAULT_ZOOM
        hub?.let {
            cameraLat = it.myLatitude
            cameraLng = it.myLongitude
        }
        onFollowModeChangedListener?.invoke(true)
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val scaleHandled = scaleDetector.onTouchEvent(event)
        val gestureHandled = gestureDetector.onTouchEvent(event)
        return scaleHandled || gestureHandled || super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = hub ?: return

        if (isFollowingUser) {
            cameraLat = h.myLatitude
            cameraLng = h.myLongitude
        }

        pulsePhase = (pulsePhase + 0.08f) % (2f * Math.PI.toFloat())

        val cx = width / 2f
        val cy = height / 2f

        val tileManager = ConvoyApp.instance.tileManager
        val (centerGx, centerGy) = tileManager.latLngToPixel(cameraLat, cameraLng, currentZoom)

        val halfW = cx / pinchScale
        val halfH = cy / pinchScale
        val minGx = centerGx - halfW
        val minGy = centerGy - halfH
        val maxGx = centerGx + halfW
        val maxGy = centerGy + halfH

        val tileSize = TileManager.TILE_SIZE
        val minTx = floor(minGx / tileSize).toInt()
        val maxTx = floor(maxGx / tileSize).toInt()
        val minTy = floor(minGy / tileSize).toInt()
        val maxTy = floor(maxGy / tileSize).toInt()

        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 1. Draw Real World City Map Tiles with smooth pinch zoom
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(pinchScale, pinchScale)
        canvas.translate(-cx, -cy)

        val unscaledMinGx = centerGx - cx
        val unscaledMinGy = centerGy - cy
        var tilesDrawn = 0
        for (tx in minTx..maxTx) {
            for (ty in minTy..maxTy) {
                val tileX = (tx * tileSize - unscaledMinGx).toFloat()
                val tileY = (ty * tileSize - unscaledMinGy).toFloat()
                val tileBitmap = tileManager.getTile(TileManager.TileCoord(tx, ty, currentZoom)) {
                    postInvalidate()
                }
                if (tileBitmap != null) {
                    canvas.drawBitmap(tileBitmap, tileX, tileY, tileManager.darkTilePaint)
                    tilesDrawn++
                }
            }
        }

        if (tilesDrawn == 0) {
            val step = 130f
            for (x in -6..6) {
                val lx = cx + x * step
                canvas.drawLine(lx, -height.toFloat(), lx, height * 2f, arterialPaint)
            }
            for (y in -8..8) {
                val ly = cy + y * step
                canvas.drawLine(-width.toFloat(), ly, width * 2f, ly, arterialPaint)
            }
        }
        canvas.restore()

        fun geoToScreen(lat: Double, lng: Double): Pair<Float, Float> {
            val (gx, gy) = tileManager.latLngToPixel(lat, lng, currentZoom)
            val sx = cx + ((gx - centerGx) * pinchScale).toFloat()
            val sy = cy + ((gy - centerGy) * pinchScale).toFloat()
            return Pair(sx, sy)
        }

        // 2. Radar Range Rings around user
        val (userSx, userSy) = geoToScreen(h.myLatitude, h.myLongitude)
        canvas.drawCircle(userSx, userSy, 140f * pinchScale, radarRingPaint)
        canvas.drawCircle(userSx, userSy, 280f * pinchScale, radarRingPaint)

        // 3. Global Favorite Places (Balloons)
        screenPlaces.clear()
        for (place in h.getFavoritePlaces()) {
            val (px, py) = geoToScreen(place.latitude, place.longitude)
            if (px in -120f..(width + 120f) && py in -120f..(height + 120f)) {
                screenPlaces.add(Triple(place, px, py))
                ConvoyMapArtwork.drawFavoritePlacePin(
                    canvas = canvas,
                    px = px,
                    py = py,
                    category = place.category,
                    title = place.title,
                    scale = 1f,
                    showTitle = currentZoom >= 14
                )
            }
        }

        // 4. Convoy Peers (with chosen vehicle avatars)
        for (peer in h.getPeers()) {
            val (px, py) = geoToScreen(peer.latitude, peer.longitude)
            drawPeer(canvas, peer, px, py)
        }

        // 5. User Vehicle (with chosen avatar)
        ConvoyMapArtwork.drawVehicleAvatar(
            canvas = canvas,
            cx = userSx,
            cy = userSy,
            bearing = h.myBearing,
            avatar = VehicleAvatar.fromId(h.myAvatarId),
            isTalking = h.isMyMicActive,
            pulsePhase = pulsePhase,
            scale = 1.05f,
            isSelf = true
        )

        postInvalidateOnAnimation()
    }

    private fun drawPeer(canvas: Canvas, peer: ConvoyPeer, px: Float, py: Float) {
        ConvoyMapArtwork.drawVehicleAvatar(
            canvas = canvas,
            cx = px,
            cy = py,
            bearing = peer.bearing,
            avatar = VehicleAvatar.fromId(peer.avatarId),
            isTalking = peer.isTalking,
            pulsePhase = pulsePhase,
            scale = 0.95f,
            isSelf = false
        )

        val badgeW = 210f
        val badgeH = 56f
        val bx = px - badgeW / 2
        val by = py - 88f

        val rect = RectF(bx, by, bx + badgeW, by + badgeH)
        canvas.drawRoundRect(rect, 16f, 16f, badgeBgPaint)
        canvas.drawRoundRect(rect, 16f, 16f, badgeStrokePaint)

        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (peer.isTalking) Color.parseColor("#FE5F55") else peer.color
            style = Paint.Style.FILL
        }
        canvas.drawCircle(bx + 20f, by + 28f, 6.5f, dot)

        val shortName = if (peer.name.length > 14) peer.name.take(13) + "…" else peer.name
        canvas.drawText(shortName, bx + 36f, by + 26f, textPaint)

        subTextPaint.color = if (peer.isTalking) Color.parseColor("#FE5F55") else Color.parseColor("#9CA3AF")
        val sub = if (peer.isTalking) {
            "HABLANDO (PTT)"
        } else if (peer.plate.isNotBlank()) {
            "${peer.plate} • ${peer.speedKmH} km/h"
        } else {
            "${peer.speedKmH} km/h"
        }
        canvas.drawText(sub, bx + 36f, by + 46f, subTextPaint)
    }

    private fun pixelToLatLng(px: Double, py: Double, zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom.toDouble())
        val mapSize = n * TileManager.TILE_SIZE
        val lng = px / mapSize * 360.0 - 180.0
        val yNorm = PI * (1.0 - 2.0 * py / mapSize)
        val lat = Math.toDegrees(atan(sinh(yNorm)))
        return Pair(lat.coerceIn(-85.0, 85.0), ((lng + 540.0) % 360.0) - 180.0)
    }
}

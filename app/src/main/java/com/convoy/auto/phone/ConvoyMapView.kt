package com.convoy.auto.phone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.convoy.auto.network.ConvoyPeer
import com.convoy.auto.network.ConvoyRealtimeHub
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom Android View for Phone mode.
 * Renders the exact same dark Waze/Google Maps style vector canvas directly on the phone screen
 * when not connected to Android Auto.
 */
class ConvoyMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var hub: ConvoyRealtimeHub? = null
    private var zoomScale = 65000.0
    private var pulsePhase = 0f

    // Paints
    private val bgPaint = Paint().apply { color = Color.parseColor("#12161A") }
    private val arterialPaint = Paint().apply {
        color = Color.parseColor("#26313C")
        strokeWidth = 10f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val highwayPaint = Paint().apply {
        color = Color.parseColor("#34424F")
        strokeWidth = 18f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val radarRingPaint = Paint().apply {
        color = Color.parseColor("#1A00E5FF")
        strokeWidth = 2f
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
        textSize = 28f
        isAntiAlias = true
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subTextPaint = Paint().apply {
        color = Color.parseColor("#B0BEC5")
        textSize = 20f
        isAntiAlias = true
    }
    private val badgeBgPaint = Paint().apply {
        color = Color.parseColor("#E6182026")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val voiceWavePaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        isAntiAlias = true
    }

    fun bindHub(hub: ConvoyRealtimeHub) {
        this.hub = hub
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = hub ?: return

        pulsePhase = (pulsePhase + 0.08f) % (2f * Math.PI.toFloat())

        val cx = width / 2f
        val cy = height / 2f

        val tileManager = com.convoy.auto.ConvoyApp.instance.tileManager
        val zoom = com.convoy.auto.map.TileManager.DEFAULT_ZOOM
        val (centerGx, centerGy) = tileManager.latLngToPixel(h.myLatitude, h.myLongitude, zoom)

        val minGx = centerGx - cx
        val minGy = centerGy - cy
        val maxGx = centerGx + cx
        val maxGy = centerGy + cy

        val tileSize = com.convoy.auto.map.TileManager.TILE_SIZE
        val minTx = kotlin.math.floor(minGx / tileSize).toInt()
        val maxTx = kotlin.math.floor(maxGx / tileSize).toInt()
        val minTy = kotlin.math.floor(minGy / tileSize).toInt()
        val maxTy = kotlin.math.floor(maxGy / tileSize).toInt()

        // 1. Draw Real World City Map Tiles
        var tilesDrawn = 0
        for (tx in minTx..maxTx) {
            for (ty in minTy..maxTy) {
                val tileX = (tx * tileSize - minGx).toFloat()
                val tileY = (ty * tileSize - minGy).toFloat()
                val tileBitmap = tileManager.getTile(com.convoy.auto.map.TileManager.TileCoord(tx, ty, zoom)) {
                    postInvalidate()
                }
                if (tileBitmap != null) {
                    canvas.drawBitmap(tileBitmap, tileX, tileY, tileManager.darkTilePaint)
                    tilesDrawn++
                }
            }
        }

        // If tiles still loading, fallback to dark backdrop
        if (tilesDrawn == 0) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            val step = 130f
            for (x in -5..5) {
                val lx = cx + x * step
                canvas.drawLine(lx, 0f, lx, height.toFloat(), arterialPaint)
            }
            for (y in -7..7) {
                val ly = cy + y * step
                canvas.drawLine(0f, ly, width.toFloat(), ly, arterialPaint)
            }
        }

        // 2. Radar Range Rings
        canvas.drawCircle(cx, cy, 140f, radarRingPaint)
        canvas.drawCircle(cx, cy, 280f, radarRingPaint)
        canvas.drawCircle(cx, cy, 420f, radarRingPaint)

        // 3. Draw Convoy Peers using exact Geographic Projection
        val peers = h.getPeers()
        for (peer in peers) {
            val (peerGx, peerGy) = tileManager.latLngToPixel(peer.latitude, peer.longitude, zoom)
            val px = (peerGx - minGx).toFloat()
            val py = (peerGy - minGy).toFloat()

            drawPeer(canvas, peer, px, py)
        }

        // 5. Draw User Vehicle
        drawUser(canvas, cx, cy, h.myBearing, h.isMyMicActive)

        // Redraw for smooth 60fps motion
        postInvalidateOnAnimation()
    }

    private fun drawUser(canvas: Canvas, cx: Float, cy: Float, bearing: Float, isTalking: Boolean) {
        canvas.save()
        canvas.rotate(bearing, cx, cy)

        // Heading cone
        val conePath = Path().apply {
            moveTo(cx, cy)
            lineTo(cx - 70f, cy - 240f)
            lineTo(cx + 70f, cy - 240f)
            close()
        }
        canvas.drawPath(conePath, headingConePaint)

        if (isTalking) {
            val talkWave = 35f + (sin(pulsePhase.toDouble()) * 15f).toFloat()
            voiceWavePaint.color = Color.parseColor("#FF1744")
            canvas.drawCircle(cx, cy, talkWave, voiceWavePaint)
            canvas.drawCircle(cx, cy, talkWave + 20f, voiceWavePaint)
        } else {
            canvas.drawCircle(cx, cy, 32f, userHaloPaint)
        }

        // Arrow
        val arrow = Path().apply {
            moveTo(cx, cy - 24f)
            lineTo(cx + 18f, cy + 20f)
            lineTo(cx, cy + 9f)
            lineTo(cx - 18f, cy + 20f)
            close()
        }
        canvas.drawPath(arrow, userPinPaint)
        canvas.restore()

        // "Tú" Badge
        val badgeW = 70f
        val badgeH = 30f
        canvas.drawRoundRect(cx - badgeW / 2, cy + 34f, cx + badgeW / 2, cy + 34f + badgeH, 14f, 14f, badgeBgPaint)
        canvas.drawText("Tú", cx - 16f, cy + 56f, textPaint)
    }

    private fun drawPeer(canvas: Canvas, peer: ConvoyPeer, px: Float, py: Float) {
        if (peer.isTalking) {
            val wavePulse = 30f + (sin(pulsePhase.toDouble()) * 14f).toFloat()
            voiceWavePaint.color = Color.parseColor("#FF1744")
            canvas.drawCircle(px, py, wavePulse, voiceWavePaint)
            canvas.drawCircle(px, py, wavePulse + 18f, voiceWavePaint)
        }

        val peerPin = Paint().apply {
            color = peer.color
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawCircle(px, py, 16f, peerPin)

        val rad = Math.toRadians(peer.bearing.toDouble())
        val dirX = px + (sin(rad) * 22.0).toFloat()
        val dirY = py - (cos(rad) * 22.0).toFloat()
        peerPin.strokeWidth = 4f
        canvas.drawLine(px, py, dirX, dirY, peerPin)

        // Badge
        val badgeW = 220f
        val badgeH = 60f
        val bx = px - badgeW / 2
        val by = py - 76f

        canvas.drawRoundRect(bx, by, bx + badgeW, by + badgeH, 16f, 16f, badgeBgPaint)

        // Dot
        val dot = Paint().apply {
            color = if (peer.isTalking) Color.parseColor("#FF1744") else peer.color
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        canvas.drawCircle(bx + 22f, by + 30f, 7f, dot)

        canvas.drawText(peer.name, bx + 38f, by + 28f, textPaint)
        subTextPaint.color = if (peer.isTalking) Color.parseColor("#FF5252") else Color.parseColor("#90A4AE")
        canvas.drawText(if (peer.isTalking) "HABLANDO (PTT)" else "${peer.speedKmH} km/h • ${peer.vehicleType}", bx + 38f, by + 50f, subTextPaint)
    }
}

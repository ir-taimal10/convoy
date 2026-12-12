package com.convoy.auto.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.sin

enum class VehicleAvatar(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val cabColorHex: String,
    val trailerColorHex: String,
    val accentColorHex: String
) {
    TRIANGLE(
        id = "triangle",
        displayName = "Triángulo Convoy (Default)",
        subtitle = "Cursor direccional estilo Waze",
        cabColorHex = "#00D664",
        trailerColorHex = "#00D664",
        accentColorHex = "#33CCFF"
    ),
    TRUCK_RED(
        id = "truck_red",
        displayName = "Mula Clásica Americana",
        subtitle = "Cabezote rojo cromado + tráiler",
        cabColorHex = "#FE5F55",
        trailerColorHex = "#E2E8F0",
        accentColorHex = "#FECA14"
    ),
    TRUCK_CYAN(
        id = "truck_cyan",
        displayName = "Mula Cian Convoy",
        subtitle = "Tractocamión aerodinámico Waze",
        cabColorHex = "#33CCFF",
        trailerColorHex = "#F8FAFC",
        accentColorHex = "#0099FF"
    ),
    TRUCK_DARK(
        id = "truck_dark",
        displayName = "Mula Nocturna Ámbar",
        subtitle = "Cabezote oscuro + luces ámbar",
        cabColorHex = "#22262D",
        trailerColorHex = "#334155",
        accentColorHex = "#FECA14"
    ),
    TRUCK_ORANGE(
        id = "truck_orange",
        displayName = "Mula Carga Pesada",
        subtitle = "Tractor naranja líder de ruta",
        cabColorHex = "#F08000",
        trailerColorHex = "#FDE68A",
        accentColorHex = "#FFFFFF"
    );

    companion object {
        fun fromId(id: String?): VehicleAvatar {
            return entries.firstOrNull { it.id == id } ?: TRIANGLE
        }
    }
}

enum class PlaceCategory(
    val id: String,
    val displayName: String,
    val colorHex: String,
    val glyphColorHex: String
) {
    FOOD("FOOD", "Buen comedero", "#FECA14", "#1E293B"),
    HOTEL("HOTEL", "Buen hotel", "#9D4EDD", "#FFFFFF"),
    TIRE_SHOP("TIRE_SHOP", "Buen montallantas", "#33CCFF", "#1E293B"),
    WORKSHOP("WORKSHOP", "Buen taller", "#F08000", "#FFFFFF"),
    MEETING_POINT("MEETING_POINT", "Punto de encuentro", "#00D664", "#1E293B");

    companion object {
        fun fromId(id: String?): PlaceCategory {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MEETING_POINT
        }
    }
}

data class FavoritePlace(
    val placeId: String,
    val category: PlaceCategory,
    val title: String,
    val note: String,
    val latitude: Double,
    val longitude: Double,
    val createdBy: String,
    val createdAt: Long
)

/**
 * Shared Waze-styled vector renderer for vehicle avatars (triangle + 4 tractomulas)
 * and Waze-styled balloon pins for global favorite places.
 */
object ConvoyMapArtwork {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E6111317")
        style = Paint.Style.FILL
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun drawVehicleAvatar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        bearing: Float,
        avatar: VehicleAvatar,
        isTalking: Boolean,
        pulsePhase: Float,
        scale: Float = 1f,
        isSelf: Boolean = false
    ) {
        if (isTalking) {
            val waveR = (34f + sin(pulsePhase.toDouble()).toFloat() * 13f) * scale
            wavePaint.color = Color.parseColor("#FE5F55")
            canvas.drawCircle(cx, cy, waveR, wavePaint)
            canvas.drawCircle(cx, cy, waveR + 18f * scale, wavePaint)
        } else if (isSelf) {
            fillPaint.color = Color.parseColor("#2633CCFF")
            canvas.drawCircle(cx, cy, 34f * scale, fillPaint)
        }

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(bearing)
        canvas.scale(scale, scale)

        if (isSelf) {
            fillPaint.color = Color.parseColor("#1E33CCFF")
            val cone = Path().apply {
                moveTo(0f, 0f)
                lineTo(-65f, -220f)
                lineTo(65f, -220f)
                close()
            }
            canvas.drawPath(cone, fillPaint)
        }

        if (avatar == VehicleAvatar.TRIANGLE) {
            // Waze-style directional chevron with glowing outline
            fillPaint.color = Color.parseColor("#202124")
            canvas.drawCircle(0f, 0f, 22f, fillPaint)
            strokePaint.color = Color.parseColor(avatar.cabColorHex)
            strokePaint.strokeWidth = 3f
            canvas.drawCircle(0f, 0f, 22f, strokePaint)

            fillPaint.color = Color.parseColor(avatar.cabColorHex)
            val arrow = Path().apply {
                moveTo(0f, -15f)
                lineTo(13f, 12f)
                lineTo(0f, 6f)
                lineTo(-13f, 12f)
                close()
            }
            canvas.drawPath(arrow, fillPaint)
        } else {
            // Top-down Tractomula (trailer + articulated cab + windshield + lights)
            val cabColor = Color.parseColor(avatar.cabColorHex)
            val trailerColor = Color.parseColor(avatar.trailerColorHex)
            val accentColor = Color.parseColor(avatar.accentColorHex)

            // Subtle drop shadow
            fillPaint.color = Color.parseColor("#55000000")
            canvas.drawRoundRect(RectF(-13f, -31f, 15f, 34f), 6f, 6f, fillPaint)

            // Trailer (rear)
            fillPaint.color = trailerColor
            canvas.drawRoundRect(RectF(-12f, -3f, 12f, 31f), 4f, 4f, fillPaint)
            strokePaint.color = if (avatar == VehicleAvatar.TRUCK_DARK) accentColor else Color.parseColor("#1E293B")
            strokePaint.strokeWidth = 2f
            canvas.drawRoundRect(RectF(-12f, -3f, 12f, 31f), 4f, 4f, strokePaint)

            // Trailer center rib
            strokePaint.color = accentColor
            strokePaint.strokeWidth = 2f
            canvas.drawLine(0f, 1f, 0f, 27f, strokePaint)

            // Fifth-wheel / hitch gap
            fillPaint.color = Color.parseColor("#111317")
            canvas.drawRect(-6f, -6f, 6f, -2f, fillPaint)

            // Cab (front)
            fillPaint.color = cabColor
            canvas.drawRoundRect(RectF(-11f, -31f, 11f, -5f), 6f, 6f, fillPaint)
            strokePaint.color = if (avatar == VehicleAvatar.TRUCK_DARK) accentColor else Color.parseColor("#1E293B")
            strokePaint.strokeWidth = 2.2f
            canvas.drawRoundRect(RectF(-11f, -31f, 11f, -5f), 6f, 6f, strokePaint)

            // Windshield
            fillPaint.color = Color.parseColor("#111317")
            canvas.drawRoundRect(RectF(-8f, -26f, 8f, -19f), 2.5f, 2.5f, fillPaint)

            // Headlights
            fillPaint.color = Color.parseColor("#FECA14")
            canvas.drawCircle(-7f, -30f, 2.3f, fillPaint)
            canvas.drawCircle(7f, -30f, 2.3f, fillPaint)
        }

        canvas.restore()
    }

    fun drawFavoritePlacePin(
        canvas: Canvas,
        px: Float,
        py: Float,
        category: PlaceCategory,
        title: String,
        scale: Float = 1f,
        showTitle: Boolean = true
    ) {
        canvas.save()
        canvas.translate(px, py)
        canvas.scale(scale, scale)

        // Pin drop shadow
        fillPaint.color = Color.parseColor("#44000000")
        canvas.drawOval(RectF(-12f, -4f, 12f, 5f), fillPaint)

        // White Waze-style balloon teardrop (tip at 0,0)
        val pinPath = Path().apply {
            moveTo(0f, 0f)
            cubicTo(-10f, -14f, -22f, -24f, -22f, -37f)
            arcTo(RectF(-22f, -59f, 22f, -15f), 180f, 180f, false)
            cubicTo(22f, -24f, 10f, -14f, 0f, 0f)
            close()
        }
        fillPaint.color = Color.WHITE
        canvas.drawPath(pinPath, fillPaint)
        strokePaint.color = Color.parseColor("#1E293B")
        strokePaint.strokeWidth = 2.2f
        canvas.drawPath(pinPath, strokePaint)

        // Colored category circle inside balloon
        fillPaint.color = Color.parseColor(category.colorHex)
        canvas.drawCircle(0f, -37f, 15.5f, fillPaint)

        // Category flat vector glyph
        val glyphColor = Color.parseColor(category.glyphColorHex)
        strokePaint.color = glyphColor
        fillPaint.color = glyphColor
        strokePaint.strokeWidth = 2.4f

        when (category) {
            PlaceCategory.FOOD -> {
                // Fork + knife
                canvas.drawLine(-5f, -45f, -5f, -36f, strokePaint)
                canvas.drawLine(-2f, -45f, -2f, -36f, strokePaint)
                canvas.drawLine(-3.5f, -36f, -3.5f, -29f, strokePaint)
                canvas.drawLine(4f, -45f, 4f, -29f, strokePaint)
                canvas.drawLine(4f, -45f, 7f, -40f, strokePaint)
                canvas.drawLine(7f, -40f, 4f, -37f, strokePaint)
            }
            PlaceCategory.HOTEL -> {
                // Bed icon
                canvas.drawLine(-9f, -31f, -9f, -43f, strokePaint)
                canvas.drawLine(-9f, -35f, 9f, -35f, strokePaint)
                canvas.drawLine(9f, -35f, 9f, -31f, strokePaint)
                canvas.drawCircle(-4.5f, -39f, 2.2f, fillPaint)
                canvas.drawLine(-1f, -39f, 7f, -39f, strokePaint)
                canvas.drawLine(7f, -39f, 9f, -35f, strokePaint)
            }
            PlaceCategory.TIRE_SHOP -> {
                // Tire + hub
                strokePaint.strokeWidth = 4f
                canvas.drawCircle(0f, -37f, 7.5f, strokePaint)
                canvas.drawCircle(0f, -37f, 2.5f, fillPaint)
            }
            PlaceCategory.WORKSHOP -> {
                // Wrench
                strokePaint.strokeWidth = 3f
                canvas.drawLine(-6f, -31f, 5f, -42f, strokePaint)
                canvas.drawCircle(6f, -43f, 3.5f, strokePaint)
            }
            PlaceCategory.MEETING_POINT -> {
                // Rally flag
                canvas.drawLine(-5f, -29f, -5f, -45f, strokePaint)
                val flag = Path().apply {
                    moveTo(-5f, -45f)
                    lineTo(8f, -41f)
                    lineTo(-5f, -36f)
                    close()
                }
                canvas.drawPath(flag, fillPaint)
            }
        }

        canvas.restore()

        if (showTitle && title.isNotBlank()) {
            val shortTitle = if (title.length > 18) title.take(16) + "…" else title
            val tw = labelTextPaint.measureText(shortTitle)
            val bx1 = px - tw / 2f - 10f
            val bx2 = px + tw / 2f + 10f
            val by1 = py + 6f * scale
            val by2 = by1 + 28f
            canvas.drawRoundRect(RectF(bx1, by1, bx2, by2), 10f, 10f, labelBgPaint)
            canvas.drawText(shortTitle, px - tw / 2f, by1 + 21f, labelTextPaint)
        }
    }
}

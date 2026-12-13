package com.convoy.auto.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.asinh
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.tan

/**
 * Manages fetching and caching 100% free OpenStreetMap tiles
 * with an automotive dark mode ColorMatrix filter.
 * Zero API keys required and zero cost.
 */
class TileManager(private val context: Context) {

    companion object {
        const val TILE_SIZE = 256
        const val DEFAULT_ZOOM = 16
        // 100% Free OpenStreetMap public tiles (No API key required)
        private const val TILE_URL_TEMPLATE = "https://tile.openstreetmap.org/%d/%d/%d.png"
    }

    // Automotive Dark Mode Color Matrix Filter:
    // Transforms daylight OSM tiles into high-contrast dark night mode on the fly
    val darkTilePaint = Paint().apply {
        val colorMatrix = ColorMatrix(floatArrayOf(
            -0.75f, 0f, 0f, 0f, 210f,
            0f, -0.75f, 0f, 0f, 210f,
            0f, 0f, -0.75f, 0f, 225f,
            0f, 0f, 0f, 1f, 0f
        ))
        colorFilter = ColorMatrixColorFilter(colorMatrix)
        isFilterBitmap = true
    }

    private val executor = Executors.newFixedThreadPool(4)
    private val memoryCache: LruCache<String, Bitmap>
    private val diskCacheDir: File = File(context.cacheDir, "map_tiles_osm").apply { mkdirs() }
    private val inFlightRequests = ConcurrentHashMap.newKeySet<String>()

    init {
        val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
        val cacheSize = maxMemory / 8 // 1/8th of app memory for tile cache
        memoryCache = object : LruCache<String, Bitmap>(cacheSize) {
            override fun sizeOf(key: String, bitmap: Bitmap): Int {
                return bitmap.byteCount / 1024
            }
        }
    }

    data class TileCoord(val x: Int, val y: Int, val z: Int)

    fun getTile(coord: TileCoord, onTileLoaded: (() -> Unit)? = null): Bitmap? {
        val key = "${coord.z}_${coord.x}_${coord.y}"

        // 1. Check RAM memory cache
        memoryCache.get(key)?.let { return it }

        // 2. Check Disk cache or download asynchronously
        if (!inFlightRequests.contains(key)) {
            inFlightRequests.add(key)
            executor.execute {
                val diskFile = File(diskCacheDir, "$key.png")
                var bitmap: Bitmap? = null

                if (diskFile.exists() && diskFile.length() > 0) {
                    bitmap = BitmapFactory.decodeFile(diskFile.absolutePath)
                } else {
                    bitmap = downloadTile(coord, diskFile)
                }

                if (bitmap != null) {
                    memoryCache.put(key, bitmap)
                    onTileLoaded?.invoke()
                }
                inFlightRequests.remove(key)
            }
        }

        return null
    }

    private fun downloadTile(coord: TileCoord, diskFile: File): Bitmap? {
        try {
            val urlString = String.format(TILE_URL_TEMPLATE, coord.z, coord.x, coord.y)
            val connection = URL(urlString).openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", "ConvoyAuto/1.0 (Android Auto Navigation)")
            connection.connectTimeout = 6000
            connection.readTimeout = 6000

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.use { input ->
                    val bytes = input.readBytes()
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bitmap != null) {
                        try {
                            FileOutputStream(diskFile).use { it.write(bytes) }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                    return bitmap
                }
            }
        } catch (e: Exception) {
            // Offline or network error
        }
        return null
    }

    // Convert (lat, lng) to global Web Mercator pixel coordinates at zoom z
    fun latLngToPixel(lat: Double, lng: Double, zoom: Int = DEFAULT_ZOOM): Pair<Double, Double> {
        val n = 2.0.pow(zoom.toDouble())
        val x = (lng + 180.0) / 360.0 * n * TILE_SIZE
        val latRad = Math.toRadians(lat)
        val y = (1.0 - asinh(tan(latRad)) / PI) / 2.0 * n * TILE_SIZE
        return Pair(x, y)
    }

    // Convert global Web Mercator pixel coordinates at zoom z back to (lat, lng)
    fun pixelToLatLng(px: Double, py: Double, zoom: Int = DEFAULT_ZOOM): Pair<Double, Double> {
        val n = 2.0.pow(zoom.toDouble())
        val lng = (px / (n * TILE_SIZE)) * 360.0 - 180.0
        val latRad = kotlin.math.atan(kotlin.math.sinh(PI * (1.0 - 2.0 * py / (n * TILE_SIZE))))
        return Pair(Math.toDegrees(latRad), lng)
    }

    // Convert (lat, lng) to tile coordinate (tileX, tileY) at zoom z
    fun latLngToTileCoord(lat: Double, lng: Double, zoom: Int = DEFAULT_ZOOM): TileCoord {
        val n = 2.0.pow(zoom.toDouble())
        val x = floor((lng + 180.0) / 360.0 * n).toInt()
        val latRad = Math.toRadians(lat)
        val y = floor((1.0 - asinh(tan(latRad)) / PI) / 2.0 * n).toInt()
        return TileCoord(x, y, zoom)
    }
}

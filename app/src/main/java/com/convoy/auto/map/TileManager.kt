package com.convoy.auto.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.util.LruCache
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.tan

/**
 * Manages fetching and persistently caching 100% free OpenStreetMap tiles
 * with an automotive dark mode ColorMatrix filter, fast disk-priority loading,
 * bounded LRU disk eviction, and ancestor fallback for seamless multi-level zoom.
 */
class TileManager(private val context: Context) {

    companion object {
        const val TILE_SIZE = 256
        const val DEFAULT_ZOOM = 16
        private const val TILE_URL_TEMPLATE = "https://tile.openstreetmap.org/%d/%d/%d.png"
        private const val MAX_DISK_CACHE_BYTES = 150L * 1024L * 1024L
        private const val TRIM_TARGET_BYTES = 120L * 1024L * 1024L
        private const val FAILED_COOLDOWN_MS = 5_000L
        private const val MAX_ANCESTOR_DELTA = 5
    }

    data class TileBitmapMatch(
        val bitmap: Bitmap,
        val srcRect: Rect?
    )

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

    private val diskExecutor = Executors.newFixedThreadPool(3)
    private val networkExecutor = Executors.newFixedThreadPool(4)
    private val memoryCache: LruCache<String, Bitmap>
    private val diskCacheDir: File = File(context.filesDir, "map_tiles_osm").apply { mkdirs() }
    private val legacyCacheDir: File = File(context.cacheDir, "map_tiles_osm")
    private val inFlightRequests = ConcurrentHashMap.newKeySet<String>()
    private val failedTimestamps = ConcurrentHashMap<String, Long>()
    private val diskWriteCounter = AtomicInteger(0)
    private val decodeOptions = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.RGB_565
        inScaled = false
    }

    init {
        val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
        val cacheSize = maxMemory / 4
        memoryCache = object : LruCache<String, Bitmap>(cacheSize) {
            override fun sizeOf(key: String, bitmap: Bitmap): Int {
                return bitmap.byteCount / 1024
            }
        }
    }

    data class TileCoord(val x: Int, val y: Int, val z: Int)

    fun getTile(coord: TileCoord, onTileLoaded: (() -> Unit)? = null): Bitmap? {
        if (coord.z < 0 || coord.z > 19) return null
        val n = 1 shl coord.z
        if (coord.y < 0 || coord.y >= n) return null
        val wrappedX = ((coord.x % n) + n) % n
        val normCoord = TileCoord(wrappedX, coord.y, coord.z)
        val key = "${normCoord.z}_${normCoord.x}_${normCoord.y}"

        // 1. Check RAM memory cache
        memoryCache.get(key)?.let { return it }

        // 2. Check persistent disk cache first (fast pool) or schedule network download
        val diskFile = File(diskCacheDir, "$key.png")
        val legacyFile = File(legacyCacheDir, "$key.png")
        val cachedFile = when {
            diskFile.exists() && diskFile.length() > 0 -> diskFile
            legacyFile.exists() && legacyFile.length() > 0 -> legacyFile
            else -> null
        }

        if (cachedFile != null) {
            if (inFlightRequests.add(key)) {
                diskExecutor.execute {
                    try {
                        val bitmap = BitmapFactory.decodeFile(cachedFile.absolutePath, decodeOptions)
                        if (bitmap != null) {
                            cachedFile.setLastModified(System.currentTimeMillis())
                            if (cachedFile == legacyFile && !diskFile.exists()) {
                                cachedFile.copyTo(diskFile, overwrite = false)
                            }
                            memoryCache.put(key, bitmap)
                            onTileLoaded?.invoke()
                        }
                    } catch (_: Exception) {
                    } finally {
                        inFlightRequests.remove(key)
                    }
                }
            }
            return null
        }

        val lastFailed = failedTimestamps[key] ?: 0L
        if (System.currentTimeMillis() - lastFailed < FAILED_COOLDOWN_MS) {
            return null
        }

        if (inFlightRequests.add(key)) {
            networkExecutor.execute {
                try {
                    val bitmap = downloadTile(normCoord, diskFile)
                    if (bitmap != null) {
                        failedTimestamps.remove(key)
                        memoryCache.put(key, bitmap)
                        onTileLoaded?.invoke()
                        if (diskWriteCounter.incrementAndGet() % 80 == 0) {
                            trimDiskCacheIfNeeded()
                        }
                    } else {
                        failedTimestamps[key] = System.currentTimeMillis()
                    }
                } finally {
                    inFlightRequests.remove(key)
                }
            }
        }

        return null
    }

    /**
     * Returns either the exact tile bitmap or an in-memory ancestor sub-region
     * so zooming out/in remains smooth while new zoom-level tiles load asynchronously.
     */
    fun getTileOrFallback(coord: TileCoord, onTileLoaded: (() -> Unit)? = null): TileBitmapMatch? {
        getTile(coord, onTileLoaded)?.let { return TileBitmapMatch(it, null) }

        val n = 1 shl coord.z
        if (coord.y < 0 || coord.y >= n) return null
        val wrappedX = ((coord.x % n) + n) % n

        for (dz in 1..MAX_ANCESTOR_DELTA) {
            val parentZ = coord.z - dz
            if (parentZ < 0) break
            val px = wrappedX shr dz
            val py = coord.y shr dz
            val parentBitmap = memoryCache.get("${parentZ}_${px}_${py}") ?: continue
            val subSize = TILE_SIZE shr dz
            if (subSize <= 0) break
            val mask = (1 shl dz) - 1
            val left = (wrappedX and mask) * subSize
            val top = (coord.y and mask) * subSize
            return TileBitmapMatch(parentBitmap, Rect(left, top, left + subSize, top + subSize))
        }
        return null
    }

    private fun trimDiskCacheIfNeeded() {
        try {
            val files = diskCacheDir.listFiles() ?: return
            var totalBytes = files.sumOf { it.length() }
            if (totalBytes <= MAX_DISK_CACHE_BYTES) return

            val sortedByAge = files.sortedBy { it.lastModified() }
            for (file in sortedByAge) {
                if (totalBytes <= TRIM_TARGET_BYTES) break
                val size = file.length()
                if (file.delete()) {
                    totalBytes -= size
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun downloadTile(coord: TileCoord, diskFile: File): Bitmap? {
        try {
            val urlString = String.format(TILE_URL_TEMPLATE, coord.z, coord.x, coord.y)
            val connection = URL(urlString).openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", "ConvoyAuto/1.0 (+https://github.com/ir-taimal10/convoy)")
            connection.connectTimeout = 6000
            connection.readTimeout = 6000

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.use { input ->
                    val bytes = input.readBytes()
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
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

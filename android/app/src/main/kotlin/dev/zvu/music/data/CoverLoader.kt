package dev.zvu.music.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Single shared OkHttp client across API & cover art to avoid duplicating
 * TLS contexts, thread pools, and connection pools in RAM.
 */
object SharedHttp {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 2, TimeUnit.MINUTES))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
}

/**
 * Ultra-low-RAM cover art cache (max 6 MB, RGB_565 = half the memory of ARGB_8888).
 * Evicts cleanly on Android memory pressure via [trimMemory].
 */
object CoverLoader {
    private const val MAX_CACHE_BYTES = 6 * 1024 * 1024

    private val decodeOptions = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.RGB_565
        inDither = false
    }

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            value.width * value.height * 2 // RGB_565 = 2 bytes/pixel
    }

    fun getCached(url: String): ImageBitmap? = cache.get(url)

    fun trimMemory() {
        cache.evictAll()
    }

    suspend fun load(url: String): ImageBitmap? {
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).build()
                SharedHttp.client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val bytes = resp.body?.bytes() ?: return@runCatching null
                    val bmp: Bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                        ?: return@runCatching null
                    val image = bmp.asImageBitmap()
                    cache.put(url, image)
                    image
                }
            }.getOrNull()
        }
    }
}

package dev.zvu.music.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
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
 * Supports https://, file:// (saved local embedded covers), and content:// URIs.
 */
object CoverLoader {
    private const val MAX_CACHE_BYTES = 6 * 1024 * 1024

    private val decodeOptions = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.RGB_565
        inDither = false
    }

    private val cache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            value.width * value.height * 2
    }

    fun getCached(url: String): ImageBitmap? = cache.get(url)

    fun trimMemory() {
        cache.evictAll()
    }

    suspend fun loadBitmapRaw(context: Context, url: String, maxSizePx: Int = 600): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = when {
                    url.startsWith("file://") -> {
                        val path = Uri.parse(url).path ?: return@runCatching null
                        File(path).readBytes()
                    }
                    url.startsWith("content://") -> {
                        context.contentResolver.openInputStream(Uri.parse(url))?.use { it.readBytes() }
                            ?: return@runCatching null
                    }
                    else -> {
                        val req = Request.Builder().url(url).build()
                        SharedHttp.client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@runCatching null
                            resp.body?.bytes() ?: return@runCatching null
                        }
                    }
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > maxSizePx * 2 || bounds.outHeight / sample > maxSizePx * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inSampleSize = sample
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }.getOrNull()
        }

    suspend fun load(url: String): ImageBitmap? {
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val bmp: Bitmap = if (url.startsWith("file://")) {
                    val path = Uri.parse(url).path ?: return@runCatching null
                    BitmapFactory.decodeFile(path, decodeOptions) ?: return@runCatching null
                } else {
                    val req = Request.Builder().url(url).build()
                    SharedHttp.client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching null
                        val bytes = resp.body?.bytes() ?: return@runCatching null
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                            ?: return@runCatching null
                    }
                }
                val image = bmp.asImageBitmap()
                cache.put(url, image)
                image
            }.getOrNull()
        }
    }
}

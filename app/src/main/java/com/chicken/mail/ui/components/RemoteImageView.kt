package com.chicken.mail.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.chicken.mail.data.remote.SharedHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Memory-safe, security-bounded inline image loader for email bubbles:
 * - Supports https://, http://, data:image/<type>;base64,..., and app-private inline MIME image files
 * - Enforces 6 MB download cap and downsamples bitmaps to <= 1200px to prevent OOM
 * - Caches decoded bitmaps in a bounded 20 MB LruCache for smooth scrolling
 */
object RemoteImageCache {
    private const val MAX_CACHE_KB = 20 * 1024 // 20 MB
    private const val MAX_DOWNLOAD_BYTES = 6 * 1024 * 1024 // 6 MB
    private const val MAX_IMAGE_DIM = 1200

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    suspend fun load(source: String): Bitmap? = withContext(Dispatchers.IO) {
        val clean = source.trim()
        if (clean.isEmpty()) return@withContext null

        cache.get(clean)?.let { return@withContext it }

        val decoded = when {
            clean.startsWith("file://") -> loadLocalInlineFile(clean.removePrefix("file://"))
            clean.startsWith("data:image/", ignoreCase = true) -> decodeDataUri(clean)
            clean.startsWith("https://", true) || clean.startsWith("http://", true) -> loadRemoteUrl(clean)
            else -> null
        }

        if (decoded != null) {
            cache.put(clean, decoded)
        }
        decoded
    }

    private fun loadLocalInlineFile(path: String): Bitmap? = runCatching {
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() > MAX_DOWNLOAD_BYTES) return@runCatching null
        decodeSampledBitmap(file.readBytes(), MAX_IMAGE_DIM)
    }.getOrNull()

    private fun decodeDataUri(dataUri: String): Bitmap? = runCatching {
        val comma = dataUri.indexOf(',')
        if (comma < 0) return@runCatching null
        val meta = dataUri.substring(0, comma)
        if (!meta.contains("base64", ignoreCase = true)) return@runCatching null
        val raw = dataUri.substring(comma + 1)
        val bytes = Base64.decode(raw, Base64.DEFAULT)
        if (bytes.size > MAX_DOWNLOAD_BYTES) return@runCatching null
        decodeSampledBitmap(bytes, MAX_IMAGE_DIM)
    }.getOrNull()

    private fun loadRemoteUrl(url: String): Bitmap? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
            .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .get()
            .build()

        SharedHttpClient.instance.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body ?: return@runCatching null
            val bytes = readBoundedBytes(body.byteStream(), MAX_DOWNLOAD_BYTES) ?: return@runCatching null
            decodeSampledBitmap(bytes, MAX_IMAGE_DIM)
        }
    }.getOrNull()

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        stream.use { input ->
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
        }
        return out.toByteArray()
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }
}

@Composable
fun InlineRemoteImage(
    url: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        failed = false
        val loaded = RemoteImageCache.load(url)
        if (loaded != null) {
            bitmap = loaded.asImageBitmap()
        } else {
            failed = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when {
            bitmap != null -> {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = "Email image",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp, max = 360.dp)
                )
            }
            failed -> {
                Text(
                    text = if (url.startsWith("http", true)) "Tap to view image in browser" else "Unable to decode image",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
            else -> {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(18.dp)
                        .size(22.dp),
                    strokeWidth = 2.dp
                )
            }
        }
    }
}

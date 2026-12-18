package com.example.ui.common

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** In-memory cache of decoded posters, sized in KB. */
private val posterCache = object : LruCache<String, ImageBitmap>(16 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
        (value.width * value.height * 4) / 1024
}

/**
 * Loads an image from a URL with OkHttp and shows it. Shows nothing (the caller's
 * background stays visible) while loading or when the URL is empty or fails.
 */
@Composable
fun RemoteImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val state = produceState<ImageBitmap?>(initialValue = url?.let { posterCache.get(it) }, key1 = url) {
        if (url.isNullOrBlank()) {
            value = null
            return@produceState
        }
        val cached = posterCache.get(url)
        if (cached != null) {
            value = cached
            return@produceState
        }
        value = withContext(Dispatchers.IO) { load(url) }
    }
    val bitmap = state.value
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = modifier, contentScale = contentScale)
    }
}

private fun load(url: String): ImageBitmap? {
    return try {
        val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
        Http.client.newCall(request).execute().use { response ->
            val stream = response.body?.byteStream() ?: return null
            val decoded = BitmapFactory.decodeStream(stream)?.asImageBitmap()
            if (decoded != null) posterCache.put(url, decoded)
            decoded
        }
    } catch (e: Exception) {
        null
    }
}

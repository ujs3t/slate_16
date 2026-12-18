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
    val bitmap by produceState<ImageBitmap?>(initialValue = url?.let { posterCache.get(it) }, key1 = url) {
        if (url.isNullOrBlank()) {
            value = null
            return@produceState
        }
        posterCache.get(url)?.let {
            value = it
            return@produceState
        }
        value = withContext(Dispatchers.IO) { load(url) }
    }
    bitmap?.let { Image(bitmap = it, contentDescription = null, modifier = modifier, contentScale = contentScale) }
}

private fun load(url: String): ImageBitmap? = try {
    val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
    Http.client.newCall(request).execute().use { response ->
        val stream = response.body?.byteStream() ?: return null
        BitmapFactory.decodeStream(stream)?.asImageBitmap()?.also { posterCache.put(url, it) }
    }
} catch (e: Exception) {
    null
}

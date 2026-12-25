package com.marktime.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.marktime.core.image.ImagePipeline
import com.marktime.ui.theme.Marktime
import com.marktime.ui.theme.MonoSmall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bounded memory cache so scrolling the library doesn't re-decode the same clean originals. */
object ThumbCache {
    private val cache = object : android.util.LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, value: Bitmap) { cache.put(key, value) }
}

/**
 * Decode a CLEAN original for display. Thumbnails intentionally show the original (non-destructive):
 * the baked result lives in MediaStore and is re-rendered in Detail/Editor.
 */
@Composable
fun rememberUriThumbnail(uri: String?, maxSide: Int = 320, refreshKey: Int = 0): Bitmap? {
    val context = LocalContext.current
    val key = "$uri#$maxSide"
    var bitmap by remember(key) { mutableStateOf(ThumbCache.get(key)) }
    LaunchedEffect(key, refreshKey) {
        if (uri.isNullOrBlank()) return@LaunchedEffect
        if (bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching { ImagePipeline.decodeForDisplay(context, Uri.parse(uri), maxSide) }.getOrNull()
        }
        if (loaded != null) {
            bitmap = loaded
            ThumbCache.put(key, loaded)
        }
    }
    return bitmap
}

@Composable
fun UriThumbnail(
    uri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    maxSide: Int = 320,
    refreshKey: Int = 0,
    placeholder: (@Composable () -> Unit)? = null,
) {
    val c = Marktime.colors
    val bitmap = rememberUriThumbnail(uri, maxSide, refreshKey)
    Box(modifier = modifier.background(c.surfaceVariant), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            if (placeholder != null) placeholder() else Text("…", style = MonoSmall, color = c.onSurfaceVariant)
        }
    }
}

package com.smrutra.app

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

internal fun castPaths(guide: String, expression: String): List<String> {
    if (guide !in setOf("context", "recall") || !expression.matches(Regex("[a-z][a-z0-9_.]*"))) return emptyList()
    return listOf(expression, "neutral").distinct().map { "cast/$guide/$it.webp" }
}

private object CastCache {
    private val cache = object : LruCache<String, Bitmap>(2 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun load(assets: AssetManager, paths: List<String>, sample: Int): Bitmap? {
        for (path in paths) {
            val key = "$sample/$path"
            cache.get(key)?.let {
                android.util.Log.d("SmrutraCast", "Cache hit $path")
                return it
            }
            val started = android.os.SystemClock.elapsedRealtimeNanos()
            val decoded = try { assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } }
            catch (_: IOException) { null }
            if (decoded != null) {
                cache.put(key, decoded)
                val millis = (android.os.SystemClock.elapsedRealtimeNanos() - started) / 1_000_000.0
                android.util.Log.d("SmrutraCast", "Decoded $path, ${decoded.allocationByteCount} bytes in $millis ms")
                return decoded
            }
        }
        return null
    }
}

@Composable
internal fun CastPortrait(guide: Guide, preset: ExpressionPreset, reducedMotion: Boolean): String? =
    androidx.compose.runtime.key(guide.id) { CastPortraitForGuide(guide, preset, reducedMotion) }

@Composable
private fun CastPortraitForGuide(guide: Guide, preset: ExpressionPreset, reducedMotion: Boolean): String? {
    val assets = LocalContext.current.assets
    val sample = if (androidx.compose.ui.platform.LocalDensity.current.density <= 2.6f) 2 else 1
    val art by produceState<Bitmap?>(null, assets, sample, guide.id, preset.id) {
        value = withContext(Dispatchers.IO) { CastCache.load(assets, castPaths(guide.id, preset.id), sample) }
    }
    val bitmap = art
    if (bitmap == null) return null
    val image = androidx.compose.runtime.remember(bitmap) { bitmap.asImageBitmap() }
    val modifier = Modifier.size(72.dp)
    if (reducedMotion) Image(image, null, modifier)
    else androidx.compose.animation.Crossfade(image, modifier, label = "Guide pose") { frame ->
        Image(frame, null, Modifier.size(72.dp))
    }
    return if (guide.id == "context") "Jake" else "Rachel"
}
